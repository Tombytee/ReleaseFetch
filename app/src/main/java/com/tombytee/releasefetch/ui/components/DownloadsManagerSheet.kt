package com.tombytee.releasefetch.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tombytee.releasefetch.R
import com.tombytee.releasefetch.data.download.ApkSortOrder
import com.tombytee.releasefetch.data.download.ApkStorageSummary
import com.tombytee.releasefetch.data.download.FolderAccessState
import com.tombytee.releasefetch.data.download.FolderPermissionKind
import com.tombytee.releasefetch.data.download.ScannedApkFile
import com.tombytee.releasefetch.domain.DownloadItemState
import com.tombytee.releasefetch.ui.theme.LocalLiquidGlassColors
import com.tombytee.releasefetch.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsManagerSheet(
    activeDownloads: List<DownloadItemState>,
    failedDownloads: List<DownloadItemState> = emptyList(),
    completedNonApkDownloads: List<DownloadItemState>,
    libraryApks: List<ScannedApkFile>,
    filteredLibraryApks: List<ScannedApkFile>,
    storageSummary: ApkStorageSummary,
    searchQuery: String,
    sortOrder: ApkSortOrder,
    isScanningLibrary: Boolean,
    folderAccessState: FolderAccessState,
    hasSafGrant: Boolean,
    onDismissSheet: () -> Unit,
    onOpenSystemDownloads: () -> Unit,
    onRefreshLibrary: () -> Unit,
    onGrantFolderAccess: () -> Unit,
    onGrantSafFolderAccess: () -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onSortOrderSelected: (ApkSortOrder) -> Unit,
    onCancelDownload: (Long) -> Unit,
    onDismissRecord: (Long) -> Unit,
    onRetryDownload: (Long) -> Unit = {},
    onClearFailedDownloads: () -> Unit = {},
    onClearCompletedNonApk: () -> Unit = {},
    onInstallApk: (ScannedApkFile) -> Unit,
    onShareApk: (ScannedApkFile) -> Unit,
    onConfirmDeleteApks: (List<ScannedApkFile>) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectionMode by remember { mutableStateOf(false) }
    var selectedUris by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDeleteApks by remember { mutableStateOf<List<ScannedApkFile>?>(null) }

    // Prune selected URIs if underlying scanned APKs change (e.g., deleted on disk)
    LaunchedEffect(libraryApks) {
        if (selectedUris.isNotEmpty()) {
            val validUris = libraryApks.mapTo(HashSet(libraryApks.size)) { it.uriString }
            val pruned = selectedUris.intersect(validUris)
            if (pruned != selectedUris) {
                selectedUris = pruned
                if (pruned.isEmpty()) {
                    selectionMode = false
                }
            }
        }
    }

    val glass = LocalLiquidGlassColors.current
    ModalBottomSheet(
        onDismissRequest = onDismissSheet,
        sheetState = sheetState,
        containerColor = glass.glassSheetContainer,
        scrimColor = glass.scrimColor,
        tonalElevation = 0.dp,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val adaptiveMaxHeight = if (constraints.hasBoundedHeight) {
                (maxHeight * 0.90f).coerceAtLeast(320.dp)
            } else {
                680.dp
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = adaptiveMaxHeight)
                    .navigationBarsPadding()
                    .imePadding()
                    .testTag("downloads_manager_sheet"),
            ) {
                // Fixed Top Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.downloads_drawer_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.downloads_folder_label),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = onRefreshLibrary,
                            enabled = !isScanningLibrary,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("library_refresh_button"),
                        ) {
                            if (isScanningLibrary) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.action_refresh_library),
                                )
                            }
                        }

                        FilledTonalButton(
                            onClick = onOpenSystemDownloads,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_downloads_folder_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_open_downloads),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                HorizontalDivider(color = glass.specularRimMid)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // 1. Storage Overview Card
                    item(key = "storage_overview", contentType = "storage_overview") {
                        StorageOverviewCard(storageSummary = storageSummary)
                    }

                    // 2. Folder Access Banner (when legacy permission is missing or SAF folder link is helpful on Q+)
                    val requiresLegacyOrBlocked = folderAccessState is FolderAccessState.PermissionRequired
                    val offerOptionalSafLink = !requiresLegacyOrBlocked &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        !hasSafGrant
                    if (requiresLegacyOrBlocked || offerOptionalSafLink) {
                        item(key = "library_access_banner", contentType = "access_banner") {
                            FolderAccessBannerCard(
                                isRequired = requiresLegacyOrBlocked,
                                isLegacyKind = (folderAccessState as? FolderAccessState.PermissionRequired)?.kind == FolderPermissionKind.LEGACY_STORAGE,
                                onAction = {
                                    if (requiresLegacyOrBlocked) {
                                        onGrantFolderAccess()
                                    } else {
                                        onGrantSafFolderAccess()
                                    }
                                },
                            )
                        }
                    }

                    // 3. Active Downloads Section
                    if (activeDownloads.isNotEmpty()) {
                        item(key = "active_header", contentType = "section_header") {
                            Text(
                                text = "Active Downloads (${activeDownloads.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        items(
                            items = activeDownloads,
                            key = { "active_${it.assetId}" },
                            contentType = { "active_download" },
                        ) { item ->
                            ActiveDownloadRow(
                                item = item,
                                onCancelDownload = onCancelDownload,
                                onDismissRecord = onDismissRecord,
                            )
                        }
                    }

                    // 4. Failed Downloads Section (kept separate so Active count stays accurate)
                    if (failedDownloads.isNotEmpty()) {
                        item(key = "failed_header", contentType = "section_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Failed Downloads (${failedDownloads.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                TextButton(
                                    onClick = onClearFailedDownloads,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("clear_failed_downloads_button"),
                                ) {
                                    Text("Clear All")
                                }
                            }
                        }
                        items(
                            items = failedDownloads,
                            key = { "failed_${it.assetId}" },
                            contentType = { "failed_download" },
                        ) { item ->
                            ActiveDownloadRow(
                                item = item,
                                onCancelDownload = onCancelDownload,
                                onDismissRecord = onDismissRecord,
                                onRetryDownload = onRetryDownload,
                            )
                        }
                    }

                    // 5. Other Session Non-APK Downloads (if any)
                    if (completedNonApkDownloads.isNotEmpty()) {
                        item(key = "non_apk_header", contentType = "section_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Other Completed Downloads",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                TextButton(
                                    onClick = onClearCompletedNonApk,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("clear_other_downloads_button"),
                                ) {
                                    Text("Clear")
                                }
                            }
                        }
                        items(
                            items = completedNonApkDownloads,
                            key = { "other_${it.assetId}" },
                            contentType = { "non_apk_download" },
                        ) { item ->
                            CompletedOtherDownloadRow(
                                item = item,
                                onDismissRecord = onDismissRecord,
                            )
                        }
                    }

                    // 6. Downloaded APK Library Header & Management Toolbar
                    item(key = "library_controls", contentType = "library_controls") {
                        LibraryControlsHeader(
                            totalApkCount = libraryApks.size,
                            filteredApks = filteredLibraryApks,
                            searchQuery = searchQuery,
                            sortOrder = sortOrder,
                            selectionMode = selectionMode,
                            selectedUris = selectedUris,
                            onSearchQueryChanged = onSearchQueryChanged,
                            onSortOrderSelected = onSortOrderSelected,
                            onToggleSelectionMode = {
                                selectionMode = !selectionMode
                                if (!selectionMode) {
                                    selectedUris = emptySet()
                                }
                            },
                            onSelectAllToggle = {
                                val allFilteredUris = filteredLibraryApks.mapTo(HashSet(filteredLibraryApks.size)) { it.uriString }
                                selectedUris = if (allFilteredUris.isNotEmpty() && selectedUris.containsAll(allFilteredUris)) {
                                    selectedUris - allFilteredUris
                                } else {
                                    selectedUris + allFilteredUris
                                }
                            },
                            onDeleteSelectedClicked = {
                                val targets = libraryApks.filter { it.uriString in selectedUris }
                                if (targets.isNotEmpty()) {
                                    pendingDeleteApks = targets
                                }
                            },
                        )
                    }

                    // 7. APK Library Items or Empty States
                    if (libraryApks.isEmpty()) {
                        item(key = "library_empty", contentType = "empty_state") {
                            LibraryEmptyStateCard(
                                isScanning = isScanningLibrary,
                                onRefresh = onRefreshLibrary,
                            )
                        }
                    } else if (filteredLibraryApks.isEmpty()) {
                        item(key = "library_no_matches", contentType = "empty_search") {
                            SearchNoMatchesCard(
                                query = searchQuery,
                                onClearSearch = { onSearchQueryChanged("") },
                            )
                        }
                    } else {
                        items(
                            items = filteredLibraryApks,
                            key = { it.uriString },
                            contentType = { "apk_library_item" },
                        ) { apk ->
                            val isSelected = apk.uriString in selectedUris
                            ScannedApkCard(
                                apk = apk,
                                selectionMode = selectionMode,
                                isSelected = isSelected,
                                onToggleSelection = {
                                    if (!selectionMode) {
                                        selectionMode = true
                                    }
                                    selectedUris = if (isSelected) {
                                        val next = selectedUris - apk.uriString
                                        if (next.isEmpty()) selectionMode = false
                                        next
                                    } else {
                                        selectedUris + apk.uriString
                                    }
                                },
                                onInstall = { onInstallApk(apk) },
                                onShare = { onShareApk(apk) },
                                onRequestDelete = { pendingDeleteApks = listOf(apk) },
                            )
                        }
                    }

                    item(key = "sheet_bottom_spacer", contentType = "spacer") {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }

    val targetsToDelete = pendingDeleteApks
    if (targetsToDelete != null) {
        ConfirmDeleteApksDialog(
            apks = targetsToDelete,
            onConfirm = {
                val confirmed = targetsToDelete
                pendingDeleteApks = null
                selectionMode = false
                selectedUris = emptySet()
                onConfirmDeleteApks(confirmed)
            },
            onDismiss = { pendingDeleteApks = null },
        )
    }
}
