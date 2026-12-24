package com.tombytee.releasefetch.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tombytee.releasefetch.ui.theme.GlassAtmosphereBackdrop
import com.tombytee.releasefetch.ui.theme.LocalLiquidGlassColors
import com.tombytee.releasefetch.ui.theme.liquidGlassSurface
import com.tombytee.releasefetch.BuildConfig
import com.tombytee.releasefetch.R
import com.tombytee.releasefetch.data.download.ApkInstallHelper
import com.tombytee.releasefetch.data.download.ApkInstallPreparation
import com.tombytee.releasefetch.data.download.FolderAccessState
import com.tombytee.releasefetch.data.download.FolderPermissionKind
import com.tombytee.releasefetch.data.download.PlatformReleaseFetchApkScanner
import com.tombytee.releasefetch.data.download.ScannedApkFile
import com.tombytee.releasefetch.data.local.SavedRepoEntity
import com.tombytee.releasefetch.data.update.AppUpdateManager
import com.tombytee.releasefetch.data.update.AppUpdateUiState
import com.tombytee.releasefetch.data.update.ManualUpdateCheckResult
import com.tombytee.releasefetch.domain.ClassifiedAsset
import com.tombytee.releasefetch.domain.DownloadItemState
import com.tombytee.releasefetch.domain.PlatformCategory
import com.tombytee.releasefetch.ui.components.AboutDeveloperBottomSheet
import com.tombytee.releasefetch.ui.components.DashboardListRow
import com.tombytee.releasefetch.ui.components.DeviceSpecsBanner
import com.tombytee.releasefetch.ui.components.DownloadsManagerSheet
import com.tombytee.releasefetch.ui.components.ErrorAnalysisCard
import com.tombytee.releasefetch.ui.components.LoadingAnalysisCard
import com.tombytee.releasefetch.ui.components.NoReleasesStateCard
import com.tombytee.releasefetch.ui.components.RepoAnalyzerInputCard
import com.tombytee.releasefetch.ui.components.SettingsDialog
import com.tombytee.releasefetch.ui.components.TopBrandBar
import com.tombytee.releasefetch.ui.components.buildDashboardRows
import com.tombytee.releasefetch.ui.components.releaseDashboardItems
import com.tombytee.releasefetch.ui.components.savedReposItems
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
fun ReleaseFetchScreen(
    viewModel: ReleaseAnalyzerViewModel,
    modifier: Modifier = Modifier,
    appUpdateManager: AppUpdateManager? = null,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var showDownloadsSheet by rememberSaveable { mutableStateOf(false) }
    var showAboutDeveloperSheet by rememberSaveable { mutableStateOf(false) }
    var showSettingsDialog by rememberSaveable { mutableStateOf(false) }
    var manualUpdateDialogResult by remember { mutableStateOf<ManualUpdateCheckResult?>(null) }
    var promptedNotificationPermission by rememberSaveable { mutableStateOf(false) }

    var pendingInstallAssetId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingInstallUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDownloadAsset by remember { mutableStateOf<Pair<ClassifiedAsset, String>?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Download notifications are disabled. You can track progress in the Downloads panel.")
            }
        }
    }

    val legacyWritePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        val pending = pendingDownloadAsset
        pendingDownloadAsset = null
        if (pending != null) {
            viewModel.downloadAsset(pending.first, pending.second)
        }
        viewModel.refreshDownloadedApkStates()
    }

    val legacyFolderScanPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshDownloadedApkStates()
        if (!granted) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.folder_access_denied_snackbar),
                )
            }
        }
    }

    val safFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.onSafFolderPicked(treeUri)
        }
    }

    val recoverableDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        viewModel.onRecoverableDeleteFinished(granted = result.resultCode == Activity.RESULT_OK)
    }

    val launchInstallFromPrep: (Long, ApkInstallPreparation, Boolean) -> Unit =
        remember(context, viewModel, snackbarHostState, coroutineScope) {
            { assetId, prep, fromSettingsReturn ->
                when (prep) {
                    is ApkInstallPreparation.Ready -> {
                        pendingInstallAssetId = null
                        runCatching { context.startActivity(prep.intent) }
                            .onFailure {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.install_apk_error_snackbar),
                                    )
                                }
                            }
                    }

                    is ApkInstallPreparation.PermissionRequired -> {
                        if (fromSettingsReturn) {
                            pendingInstallAssetId = null
                            val fileName = viewModel.downloadsByAssetId.value[assetId]?.fileName
                            val msg = if (!fileName.isNullOrBlank()) {
                                context.getString(R.string.install_permission_required_snackbar, fileName)
                            } else {
                                context.getString(R.string.install_permission_required_default)
                            }
                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    }

                    is ApkInstallPreparation.FileUnavailable -> {
                        pendingInstallAssetId = null
                        viewModel.dismissDownloadRecord(assetId)
                        coroutineScope.launch { snackbarHostState.showSnackbar(prep.message) }
                    }
                }
            }
        }

    val launchLibraryInstallFromPrep: (ApkInstallPreparation, Boolean) -> Unit =
        remember(context, viewModel, snackbarHostState, coroutineScope) {
            { prep, fromSettingsReturn ->
                when (prep) {
                    is ApkInstallPreparation.Ready -> {
                        pendingInstallUriString = null
                        runCatching { context.startActivity(prep.intent) }
                            .onFailure {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.install_apk_error_snackbar),
                                    )
                                }
                            }
                    }

                    is ApkInstallPreparation.PermissionRequired -> {
                        if (fromSettingsReturn) {
                            pendingInstallUriString = null
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.install_permission_required_default),
                                )
                            }
                        }
                    }

                    is ApkInstallPreparation.FileUnavailable -> {
                        pendingInstallUriString = null
                        viewModel.refreshApkLibrary()
                        coroutineScope.launch { snackbarHostState.showSnackbar(prep.message) }
                    }
                }
            }
        }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        val assetIdToResume = pendingInstallAssetId
        val uriToResume = pendingInstallUriString
        pendingInstallAssetId = null
        pendingInstallUriString = null
        if (assetIdToResume != null) {
            val prep = viewModel.prepareApkInstall(assetIdToResume, context)
            launchInstallFromPrep(assetIdToResume, prep, true)
        } else if (uriToResume != null) {
            val prep = viewModel.prepareApkInstallForUri(uriToResume, context)
            launchLibraryInstallFromPrep(prep, true)
        }
    }

    val onInstallApk: (Long) -> Unit =
        remember(context, viewModel, unknownSourcesLauncher, launchInstallFromPrep, snackbarHostState, coroutineScope) {
            { assetId ->
                when (val prep = viewModel.prepareApkInstall(assetId, context)) {
                    is ApkInstallPreparation.PermissionRequired -> {
                        pendingInstallAssetId = assetId
                        pendingInstallUriString = null
                        val launched = runCatching {
                            unknownSourcesLauncher.launch(prep.settingsIntent)
                        }.isSuccess
                        if (!launched) {
                            pendingInstallAssetId = null
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.install_permission_required_default),
                                )
                            }
                        }
                    }

                    else -> launchInstallFromPrep(assetId, prep, false)
                }
            }
        }

    val onInstallLibraryApk: (ScannedApkFile) -> Unit =
        remember(context, viewModel, unknownSourcesLauncher, launchLibraryInstallFromPrep, snackbarHostState, coroutineScope) {
            { apk ->
                when (val prep = viewModel.prepareScannedApkInstall(apk, context)) {
                    is ApkInstallPreparation.PermissionRequired -> {
                        pendingInstallUriString = apk.uriString
                        pendingInstallAssetId = null
                        val launched = runCatching {
                            unknownSourcesLauncher.launch(prep.settingsIntent)
                        }.isSuccess
                        if (!launched) {
                            pendingInstallUriString = null
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.install_permission_required_default),
                                )
                            }
                        }
                    }

                    else -> launchLibraryInstallFromPrep(prep, false)
                }
            }
        }

    val onShareLibraryApk: (ScannedApkFile) -> Unit =
        remember(context, viewModel, snackbarHostState, coroutineScope) {
            { apk ->
                val shareIntent = viewModel.createScannedApkShareIntent(apk, context)
                if (shareIntent != null) {
                    val launched = runCatching { context.startActivity(shareIntent) }.isSuccess
                    if (!launched) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("No app available to share ${apk.displayName}.")
                        }
                    }
                } else {
                    viewModel.refreshApkLibrary()
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("APK file is no longer available in Downloads/ReleaseFetch/.")
                    }
                }
            }
        }

    // Single SnapshotStateMap collector so fast flings allocate zero per-card Flow observers
    val downloadsSnapshotMap = remember { mutableStateMapOf<Long, DownloadItemState>() }
    LaunchedEffect(viewModel) {
        viewModel.downloadsByAssetId.collect { latest ->
            val removedKeys = downloadsSnapshotMap.keys.filter { it !in latest }
            for (key in removedKeys) {
                downloadsSnapshotMap.remove(key)
            }
            for ((assetId, itemState) in latest) {
                if (downloadsSnapshotMap[assetId] != itemState) {
                    downloadsSnapshotMap[assetId] = itemState
                }
            }
        }
    }
    val downloadLookup = remember(downloadsSnapshotMap) {
        { assetId: Long -> downloadsSnapshotMap[assetId] }
    }

    val apkExistsSnapshotMap = remember { mutableStateMapOf<Long, Boolean>() }
    LaunchedEffect(viewModel) {
        viewModel.apkExistsByAssetId.collect { latest ->
            val removedKeys = apkExistsSnapshotMap.keys.filter { it !in latest }
            for (key in removedKeys) {
                apkExistsSnapshotMap.remove(key)
            }
            for ((assetId, exists) in latest) {
                if (apkExistsSnapshotMap[assetId] != exists) {
                    apkExistsSnapshotMap[assetId] = exists
                }
            }
        }
    }
    val apkExistsLookup = remember(apkExistsSnapshotMap) {
        { assetId: Long -> apkExistsSnapshotMap[assetId] }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDownloadedApkStates()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(appUpdateManager) {
        appUpdateManager?.manualCheckResults?.collect { result ->
            showSettingsDialog = false
            manualUpdateDialogResult = result
        }
    }

    LaunchedEffect(appUpdateManager) {
        appUpdateManager?.uiState?.collect { state ->
            if (state is AppUpdateUiState.UpdateRequired) {
                showSettingsDialog = false
                manualUpdateDialogResult = null
            }
        }
    }

    val onPasteClicked = remember(clipboardManager, coroutineScope, snackbarHostState, viewModel) {
        {
            val pastedText = clipboardManager.getText()?.text?.trim()
            if (!pastedText.isNullOrBlank()) {
                viewModel.onUrlInputChanged(pastedText)
            } else {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Clipboard is empty. Copy a GitHub repository link first.")
                }
            }
            Unit
        }
    }

    val onAnalyzeClicked = remember(keyboardController, viewModel) {
        {
            keyboardController?.hide()
            viewModel.analyzeCurrentInput()
        }
    }

    val onRepoSelected = remember(keyboardController, viewModel) {
        { repoFullName: String ->
            keyboardController?.hide()
            viewModel.analyzeRepository(repoFullName)
        }
    }

    val onDownloadAsset = remember(context, viewModel, notificationPermissionLauncher, legacyWritePermissionLauncher) {
        { asset: ClassifiedAsset, repoFullName: String ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !promptedNotificationPermission &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                promptedNotificationPermission = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                pendingDownloadAsset = asset to repoFullName
                legacyWritePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                viewModel.downloadAsset(asset, repoFullName)
            }
        }
    }

    val folderAccessState by viewModel.folderAccessState.collectAsStateWithLifecycle()
    val folderBannerDismissed by viewModel.folderBannerDismissed.collectAsStateWithLifecycle()

    val onGrantFolderAccess = remember(
        context,
        folderAccessState,
        legacyFolderScanPermissionLauncher,
        safFolderPickerLauncher,
    ) {
        {
            when ((folderAccessState as? FolderAccessState.PermissionRequired)?.kind) {
                FolderPermissionKind.LEGACY_STORAGE -> {
                    legacyFolderScanPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }

                FolderPermissionKind.SCOPED_SAF_FOLDER -> {
                    safFolderPickerLauncher.launch(
                        PlatformReleaseFetchApkScanner.buildInitialDownloadsReleaseFetchUri(context),
                    )
                }

                null -> Unit
            }
        }
    }

    val glass = LocalLiquidGlassColors.current

    // Exclude IME insets so keyboard opening/closing animation does not relayout the entire LazyColumn
    Box(modifier = modifier.fillMaxSize()) {
        GlassAtmosphereBackdrop()

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    androidx.compose.material3.Snackbar(
                        snackbarData = data,
                        shape = MaterialTheme.shapes.medium,
                        containerColor = glass.dialogContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        actionColor = MaterialTheme.colorScheme.primary,
                    )
                }
            },
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
            val isExpandedLayout = maxWidth >= 840.dp
            val onCopyReleaseNotes = remember(clipboardManager, coroutineScope, snackbarHostState) {
                { notes: String ->
                    clipboardManager.setText(AnnotatedString(notes))
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Release notes copied to clipboard.")
                    }
                    Unit
                }
            }
            val onOpenReleaseOnGitHub = remember(context, coroutineScope, snackbarHostState) {
                { url: String ->
                    val opened = runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    }.isSuccess
                    if (!opened) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("No browser app found to open GitHub release.")
                        }
                    }
                    Unit
                }
            }
            ReleaseFetchLayout(
                isExpandedLayout = isExpandedLayout,
                viewModel = viewModel,
                appUpdateManager = appUpdateManager,
                downloadLookup = downloadLookup,
                apkExistsLookup = apkExistsLookup,
                folderAccessState = folderAccessState,
                folderBannerDismissed = folderBannerDismissed,
                onGrantFolderAccess = onGrantFolderAccess,
                onDismissFolderAccess = viewModel::dismissFolderAccessPrompt,
                onOpenDownloads = { showDownloadsSheet = true },
                onOpenAboutDeveloper = { showSettingsDialog = true },
                onPasteClicked = onPasteClicked,
                onAnalyzeClicked = onAnalyzeClicked,
                onRepoSelected = onRepoSelected,
                onDownloadAsset = onDownloadAsset,
                onInstallApk = onInstallApk,
                onCopyReleaseNotes = onCopyReleaseNotes,
                onOpenReleaseOnGitHub = onOpenReleaseOnGitHub,
            )
            }
        }
    }

    if (showDownloadsSheet) {
        LaunchedEffect(showDownloadsSheet) {
            viewModel.refreshApkLibrary()
        }
        val activeDownloads by viewModel.activeDownloadsList.collectAsStateWithLifecycle()
        val failedDownloads by viewModel.failedDownloadsList.collectAsStateWithLifecycle()
        val completedNonApkDownloads by viewModel.completedNonApkDownloads.collectAsStateWithLifecycle()
        val libraryApks by viewModel.libraryApks.collectAsStateWithLifecycle()
        val filteredLibraryApks by viewModel.filteredLibraryApks.collectAsStateWithLifecycle()
        val storageSummary by viewModel.storageSummary.collectAsStateWithLifecycle()
        val apkSearchQuery by viewModel.apkSearchQuery.collectAsStateWithLifecycle()
        val apkSortOrder by viewModel.apkSortOrder.collectAsStateWithLifecycle()
        val isScanningLibrary by viewModel.isScanningLibrary.collectAsStateWithLifecycle()
        val hasSafGrant by viewModel.libraryHasSafGrant.collectAsStateWithLifecycle()

        DownloadsManagerSheet(
            activeDownloads = activeDownloads,
            failedDownloads = failedDownloads,
            completedNonApkDownloads = completedNonApkDownloads,
            libraryApks = libraryApks,
            filteredLibraryApks = filteredLibraryApks,
            storageSummary = storageSummary,
            searchQuery = apkSearchQuery,
            sortOrder = apkSortOrder,
            isScanningLibrary = isScanningLibrary,
            folderAccessState = folderAccessState,
            hasSafGrant = hasSafGrant,
            onDismissSheet = { showDownloadsSheet = false },
            onOpenSystemDownloads = {
                showDownloadsSheet = false
                viewModel.openSystemDownloads()
            },
            onRefreshLibrary = viewModel::refreshApkLibrary,
            onGrantFolderAccess = onGrantFolderAccess,
            onGrantSafFolderAccess = {
                safFolderPickerLauncher.launch(
                    PlatformReleaseFetchApkScanner.buildInitialDownloadsReleaseFetchUri(context),
                )
            },
            onSearchQueryChanged = viewModel::onApkSearchQueryChanged,
            onSortOrderSelected = viewModel::onApkSortOrderSelected,
            onCancelDownload = viewModel::cancelDownload,
            onDismissRecord = viewModel::dismissDownloadRecord,
            onRetryDownload = viewModel::retryDownload,
            onClearFailedDownloads = viewModel::clearFailedDownloads,
            onClearCompletedNonApk = viewModel::clearCompletedNonApkDownloads,
            onInstallApk = onInstallLibraryApk,
            onShareApk = onShareLibraryApk,
            onConfirmDeleteApks = { apksToDelete ->
                viewModel.deleteScannedApks(apksToDelete) { intentSender ->
                    recoverableDeleteLauncher.launch(
                        IntentSenderRequest.Builder(intentSender).build(),
                    )
                }
            },
        )
    }

    if (showSettingsDialog) {
        SettingsDialog(
            appUpdateManager = appUpdateManager,
            onDismiss = { showSettingsDialog = false },
            onOpenAboutDeveloper = {
                showSettingsDialog = false
                showAboutDeveloperSheet = true
            },
            onCheckUpdates = {
                if (appUpdateManager != null) {
                    appUpdateManager.checkForUpdatesManually()
                } else {
                    showSettingsDialog = false
                    manualUpdateDialogResult = ManualUpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                }
            },
        )
    }

    val updateResult = manualUpdateDialogResult
    if (updateResult != null) {
        AlertDialog(
            onDismissRequest = { manualUpdateDialogResult = null },
            containerColor = glass.dialogContainer,
            tonalElevation = 0.dp,
            shape = MaterialTheme.shapes.extraLarge,
            icon = {
                Icon(
                    imageVector = when (updateResult) {
                        is ManualUpdateCheckResult.UpToDate -> Icons.Filled.CheckCircle
                        is ManualUpdateCheckResult.Error -> Icons.Filled.ErrorOutline
                    },
                    contentDescription = null,
                    tint = when (updateResult) {
                        is ManualUpdateCheckResult.UpToDate -> MaterialTheme.colorScheme.primary
                        is ManualUpdateCheckResult.Error -> MaterialTheme.colorScheme.error
                    },
                )
            },
            title = {
                Text(
                    text = when (updateResult) {
                        is ManualUpdateCheckResult.UpToDate -> "You're Up to Date!"
                        is ManualUpdateCheckResult.Error -> "Update Check Failed"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                )
            },
            text = {
                Text(
                    text = when (updateResult) {
                        is ManualUpdateCheckResult.UpToDate ->
                            "You're running the latest version of ReleaseFetch (v${updateResult.versionName})."
                        is ManualUpdateCheckResult.Error -> updateResult.message
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                when (updateResult) {
                    is ManualUpdateCheckResult.UpToDate -> {
                        Button(
                            onClick = { manualUpdateDialogResult = null },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("update_result_ok_button"),
                        ) {
                            Text("OK")
                        }
                    }

                    is ManualUpdateCheckResult.Error -> {
                        Button(
                            onClick = {
                                manualUpdateDialogResult = null
                                appUpdateManager?.checkForUpdatesManually()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("update_result_retry_button"),
                        ) {
                            Text("Retry")
                        }
                    }
                }
            },
            dismissButton = if (updateResult is ManualUpdateCheckResult.Error) {
                {
                    TextButton(
                        onClick = { manualUpdateDialogResult = null },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("update_result_dismiss_button"),
                    ) {
                        Text("Dismiss")
                    }
                }
            } else {
                null
            },
        )
    }

    if (showAboutDeveloperSheet) {
        AboutDeveloperBottomSheet(
            onDismissSheet = { showAboutDeveloperSheet = false },
            onOpenUrlError = { message ->
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(message)
                }
            },
        )
    }
}

@Composable
private fun ReleaseFetchLayout(
    isExpandedLayout: Boolean,
    viewModel: ReleaseAnalyzerViewModel,
    appUpdateManager: AppUpdateManager?,
    downloadLookup: (Long) -> DownloadItemState?,
    apkExistsLookup: (Long) -> Boolean?,
    folderAccessState: FolderAccessState,
    folderBannerDismissed: Boolean,
    onGrantFolderAccess: () -> Unit,
    onDismissFolderAccess: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenAboutDeveloper: () -> Unit,
    onPasteClicked: () -> Unit,
    onAnalyzeClicked: () -> Unit,
    onRepoSelected: (String) -> Unit,
    onDownloadAsset: (ClassifiedAsset, String) -> Unit,
    onInstallApk: (Long) -> Unit,
    onCopyReleaseNotes: (String) -> Unit,
    onOpenReleaseOnGitHub: (String) -> Unit,
) {
    val analysisState by viewModel.analysisState.collectAsStateWithLifecycle()
    val pinnedRepoNames by viewModel.pinnedRepoNames.collectAsStateWithLifecycle()

    if (!isExpandedLayout && analysisState !is AnalysisState.Idle) {
        BackHandler {
            viewModel.resetToHome()
        }
    }

    val readyState = analysisState as? AnalysisState.Ready
    val folderPermissionPromptKind = remember(readyState, folderAccessState, folderBannerDismissed) {
        val hasApkAssets = readyState?.activeRelease?.assets?.any {
            ApkInstallHelper.isApkFileName(it.name)
        } == true
        if (!folderBannerDismissed &&
            hasApkAssets &&
            folderAccessState is FolderAccessState.PermissionRequired
        ) {
            folderAccessState.kind
        } else {
            null
        }
    }
    val hasMoreAssetsToReveal = readyState?.hasMoreAssetsToReveal == true
    val dashboardRows = remember(
        readyState?.activeRelease,
        readyState?.selectedPlatform,
        readyState?.visibleAssetLimit,
        readyState?.assetSearchQuery,
    ) {
        if (readyState == null) {
            emptyList()
        } else {
            buildDashboardRows(
                release = readyState.activeRelease,
                selectedPlatform = readyState.selectedPlatform,
                visibleAssetLimit = readyState.visibleAssetLimit,
                assetSearchQuery = readyState.assetSearchQuery,
            )
        }
    }

    if (isExpandedLayout) {
        val leftListState = rememberLazyListState()
        val rightListState = rememberLazyListState()
        val pinnedRepos by viewModel.pinnedRepos.collectAsStateWithLifecycle()
        val recentRepos by viewModel.recentRepos.collectAsStateWithLifecycle()

        RevealMoreAssetsOnApproach(
            listState = rightListState,
            enabled = hasMoreAssetsToReveal,
            onRevealMore = viewModel::revealMoreAssets,
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column(
                modifier = Modifier
                    .width(380.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                TopBrandBar(
                    activeDownloadCountFlow = viewModel.activeDownloadCount,
                    downloadsListFlow = viewModel.downloadsList,
                    onOpenDownloads = onOpenDownloads,
                    onBrandClick = viewModel::resetToHome,
                    isCheckingUpdatesFlow = appUpdateManager?.isCheckingManual,
                    onCheckUpdates = appUpdateManager?.let { manager -> manager::checkForUpdatesManually },
                    onOpenAboutDeveloper = onOpenAboutDeveloper,
                )
                LazyColumn(
                    state = leftListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    item(key = "device_banner", contentType = "device_banner") {
                        DeviceSpecsBanner(deviceProfile = viewModel.deviceProfile)
                    }
                    item(key = "input_card", contentType = "input_card") {
                        RepoAnalyzerInputCard(
                            urlInputFlow = viewModel.urlInput,
                            isLoadingFlow = viewModel.isAnalyzing,
                            onUrlInputChanged = viewModel::onUrlInputChanged,
                            onPasteClicked = onPasteClicked,
                            onClearClicked = viewModel::clearInput,
                            onAnalyzeClicked = onAnalyzeClicked,
                        )
                    }
                    savedReposItems(
                        pinnedRepos = pinnedRepos,
                        recentRepos = recentRepos,
                        onRepoSelected = onRepoSelected,
                        onTogglePin = viewModel::togglePin,
                        onRemoveRepo = viewModel::removeSavedRepo,
                        onClearRecent = viewModel::clearRecentHistory,
                    )
                    item(key = "ime_bottom_spacer_left", contentType = "spacer") {
                        Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.ime))
                    }
                }
            }

            LazyColumn(
                state = rightListState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("main_release_list"),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                analysisResultItems(
                    analysisState = analysisState,
                    pinnedRepoNames = pinnedRepoNames,
                    dashboardRows = dashboardRows,
                    downloadLookup = downloadLookup,
                    apkExistsLookup = apkExistsLookup,
                    folderPermissionPromptKind = folderPermissionPromptKind,
                    onGrantFolderAccess = onGrantFolderAccess,
                    onDismissFolderAccess = onDismissFolderAccess,
                    onSelectReleaseIndex = viewModel::selectReleaseVersion,
                    onSelectPlatform = viewModel::selectPlatform,
                    onToggleReleaseNotes = viewModel::toggleReleaseNotes,
                    onTogglePin = viewModel::togglePin,
                    onDownloadAsset = onDownloadAsset,
                    onOpenSystemDownloads = viewModel::openSystemDownloads,
                    onRetry = viewModel::analyzeRepository,
                    onBackToHome = viewModel::resetToHome,
                    onLoadMoreReleases = viewModel::loadMoreReleases,
                    onRevealMoreAssets = viewModel::revealMoreAssets,
                    onCancelDownload = viewModel::cancelDownload,
                    onInstallApk = onInstallApk,
                    onAssetSearchQueryChanged = viewModel::onAssetSearchQueryChanged,
                    onCopyReleaseNotes = onCopyReleaseNotes,
                    onOpenReleaseOnGitHub = onOpenReleaseOnGitHub,
                    showExpandedPlaceholder = true,
                )
            }
        }
    } else {
        val listState = rememberLazyListState()
        val pinnedRepos: List<SavedRepoEntity>
        val recentRepos: List<SavedRepoEntity>
        if (analysisState is AnalysisState.Idle) {
            pinnedRepos = viewModel.pinnedRepos.collectAsStateWithLifecycle().value
            recentRepos = viewModel.recentRepos.collectAsStateWithLifecycle().value
        } else {
            pinnedRepos = emptyList()
            recentRepos = emptyList()
        }

        RevealMoreAssetsOnApproach(
            listState = listState,
            enabled = hasMoreAssetsToReveal,
            onRevealMore = viewModel::revealMoreAssets,
        )

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 640.dp),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("main_release_list"),
                    contentPadding = PaddingValues(start = 16.dp, top = 86.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item(key = "device_banner", contentType = "device_banner") {
                        DeviceSpecsBanner(deviceProfile = viewModel.deviceProfile)
                    }
                    item(key = "input_card", contentType = "input_card") {
                        RepoAnalyzerInputCard(
                            urlInputFlow = viewModel.urlInput,
                            isLoadingFlow = viewModel.isAnalyzing,
                            onUrlInputChanged = viewModel::onUrlInputChanged,
                            onPasteClicked = onPasteClicked,
                            onClearClicked = viewModel::clearInput,
                            onAnalyzeClicked = onAnalyzeClicked,
                        )
                    }

                    if (analysisState is AnalysisState.Idle) {
                        savedReposItems(
                            pinnedRepos = pinnedRepos,
                            recentRepos = recentRepos,
                            onRepoSelected = onRepoSelected,
                            onTogglePin = viewModel::togglePin,
                            onRemoveRepo = viewModel::removeSavedRepo,
                            onClearRecent = viewModel::clearRecentHistory,
                        )
                    } else {
                        analysisResultItems(
                            analysisState = analysisState,
                            pinnedRepoNames = pinnedRepoNames,
                            dashboardRows = dashboardRows,
                            downloadLookup = downloadLookup,
                            apkExistsLookup = apkExistsLookup,
                            folderPermissionPromptKind = folderPermissionPromptKind,
                            onGrantFolderAccess = onGrantFolderAccess,
                            onDismissFolderAccess = onDismissFolderAccess,
                            onSelectReleaseIndex = viewModel::selectReleaseVersion,
                            onSelectPlatform = viewModel::selectPlatform,
                            onToggleReleaseNotes = viewModel::toggleReleaseNotes,
                            onTogglePin = viewModel::togglePin,
                            onDownloadAsset = onDownloadAsset,
                            onOpenSystemDownloads = viewModel::openSystemDownloads,
                            onRetry = viewModel::analyzeRepository,
                            onBackToHome = viewModel::resetToHome,
                            onLoadMoreReleases = viewModel::loadMoreReleases,
                            onRevealMoreAssets = viewModel::revealMoreAssets,
                            onCancelDownload = viewModel::cancelDownload,
                            onInstallApk = onInstallApk,
                            onAssetSearchQueryChanged = viewModel::onAssetSearchQueryChanged,
                            onCopyReleaseNotes = onCopyReleaseNotes,
                            onOpenReleaseOnGitHub = onOpenReleaseOnGitHub,
                            showExpandedPlaceholder = false,
                        )
                    }

                    item(key = "bottom_spacer", contentType = "spacer") {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                    item(key = "ime_bottom_spacer", contentType = "spacer") {
                        Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.ime))
                    }
                }

                TopBrandBar(
                    activeDownloadCountFlow = viewModel.activeDownloadCount,
                    downloadsListFlow = viewModel.downloadsList,
                    onOpenDownloads = onOpenDownloads,
                    onBrandClick = viewModel::resetToHome,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    isCheckingUpdatesFlow = appUpdateManager?.isCheckingManual,
                    onCheckUpdates = appUpdateManager?.let { manager -> manager::checkForUpdatesManually },
                    onOpenAboutDeveloper = onOpenAboutDeveloper,
                )
            }
        }
    }
}

@Composable
private fun RevealMoreAssetsOnApproach(
    listState: LazyListState,
    enabled: Boolean,
    onRevealMore: () -> Unit,
) {
    LaunchedEffect(listState, enabled) {
        if (!enabled) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible >= (info.totalItemsCount - 4).coerceAtLeast(0)
        }
            .distinctUntilChanged()
            .collect { nearEnd ->
                if (nearEnd) {
                    onRevealMore()
                }
            }
    }
}

private fun LazyListScope.analysisResultItems(
    analysisState: AnalysisState,
    pinnedRepoNames: Set<String>,
    dashboardRows: List<DashboardListRow>,
    downloadLookup: (Long) -> DownloadItemState?,
    apkExistsLookup: (Long) -> Boolean?,
    folderPermissionPromptKind: FolderPermissionKind?,
    onGrantFolderAccess: () -> Unit,
    onDismissFolderAccess: () -> Unit,
    onSelectReleaseIndex: (Int) -> Unit,
    onSelectPlatform: (PlatformCategory) -> Unit,
    onToggleReleaseNotes: () -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onDownloadAsset: (ClassifiedAsset, String) -> Unit,
    onOpenSystemDownloads: () -> Unit,
    onRetry: (String) -> Unit,
    onBackToHome: () -> Unit,
    onLoadMoreReleases: () -> Unit,
    onRevealMoreAssets: () -> Unit,
    onCancelDownload: (Long) -> Unit,
    onInstallApk: (Long) -> Unit,
    onAssetSearchQueryChanged: (String) -> Unit,
    onCopyReleaseNotes: (String) -> Unit,
    onOpenReleaseOnGitHub: (String) -> Unit,
    showExpandedPlaceholder: Boolean,
) {
    when (analysisState) {
        is AnalysisState.Idle -> {
            if (showExpandedPlaceholder) {
                item(key = "expanded_placeholder", contentType = "placeholder") {
                    val shape = MaterialTheme.shapes.large
                    val glass = LocalLiquidGlassColors.current
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                shape = shape,
                                containerColor = glass.glassSurface,
                                borderWidth = 1.dp,
                            )
                            .padding(32.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Paste a GitHub repository link to inspect its releases",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(
                            text = "ReleaseFetch automatically strips out source trees, highlights the best APK for your device's CPU architecture, and groups every Windows, macOS, Linux, iOS, and Android download.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        is AnalysisState.Loading -> {
            item(key = "loading_card", contentType = "loading") {
                LoadingAnalysisCard(repoFullName = analysisState.repoFullName)
            }
        }

        is AnalysisState.NoReleases -> {
            item(key = "no_releases_card", contentType = "no_releases") {
                NoReleasesStateCard(
                    canonicalFullName = analysisState.canonicalFullName,
                    ownerAvatarUrl = analysisState.ownerAvatarUrl,
                    onAnalyzeAnother = onBackToHome,
                )
            }
        }

        is AnalysisState.Error -> {
            item(key = "error_card", contentType = "error") {
                ErrorAnalysisCard(
                    message = analysisState.message,
                    onRetry = { onRetry(analysisState.attemptedInput) },
                    onBack = onBackToHome,
                )
            }
        }

        is AnalysisState.Ready -> {
            val fullName = analysisState.repository.canonicalFullName
            val isPinned = fullName in pinnedRepoNames
            releaseDashboardItems(
                state = analysisState,
                repoFullName = fullName,
                isPinned = isPinned,
                dashboardRows = dashboardRows,
                downloadLookup = downloadLookup,
                apkExistsLookup = apkExistsLookup,
                folderPermissionPromptKind = folderPermissionPromptKind,
                onGrantFolderAccess = onGrantFolderAccess,
                onDismissFolderAccess = onDismissFolderAccess,
                onSelectReleaseIndex = onSelectReleaseIndex,
                onSelectPlatform = onSelectPlatform,
                onToggleReleaseNotes = onToggleReleaseNotes,
                onTogglePin = onTogglePin,
                onDownloadAsset = onDownloadAsset,
                onOpenSystemDownloads = onOpenSystemDownloads,
                onLoadMoreReleases = onLoadMoreReleases,
                onRevealMoreAssets = onRevealMoreAssets,
                onCancelDownload = onCancelDownload,
                onInstallApk = onInstallApk,
                onAssetSearchQueryChanged = onAssetSearchQueryChanged,
                onCopyReleaseNotes = onCopyReleaseNotes,
                onOpenReleaseOnGitHub = onOpenReleaseOnGitHub,
            )
        }
    }
}
