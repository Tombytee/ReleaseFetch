package com.tombytee.releasefetch.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.PhoneIphone
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tombytee.releasefetch.R
import com.tombytee.releasefetch.data.download.ApkInstallHelper
import com.tombytee.releasefetch.data.download.FolderPermissionKind
import com.tombytee.releasefetch.domain.ClassifiedAsset
import com.tombytee.releasefetch.domain.ClassifiedRelease
import com.tombytee.releasefetch.domain.DownloadItemState
import com.tombytee.releasefetch.domain.DownloadStatus
import com.tombytee.releasefetch.domain.PlatformCategory
import com.tombytee.releasefetch.domain.ReleaseVersionSummary
import com.tombytee.releasefetch.ui.AnalysisState
import com.tombytee.releasefetch.ui.theme.LocalLiquidGlassColors
import com.tombytee.releasefetch.ui.theme.LocalReleaseColors
import com.tombytee.releasefetch.ui.theme.MonoFontFamily
import com.tombytee.releasefetch.ui.theme.liquidGlassSurface
import kotlinx.coroutines.flow.distinctUntilChanged

private val PillShape = RoundedCornerShape(999.dp)
private val VerifiedBadgeShape = RoundedCornerShape(999.dp)
private val AssetIconShape = RoundedCornerShape(12.dp)

@Immutable
sealed interface DashboardListRow {
    val key: String
    val contentType: String

    @Immutable
    data class PlatformHeader(
        val platform: PlatformCategory,
        val count: Int,
        override val key: String,
    ) : DashboardListRow {
        override val contentType: String = "platform_section_header"
    }

    @Immutable
    data class AssetItem(
        val asset: ClassifiedAsset,
        override val key: String,
        override val contentType: String,
    ) : DashboardListRow
}

private fun ClassifiedAsset.matchesSearchQuery(trimmedQuery: String): Boolean {
    if (trimmedQuery.isEmpty()) return true
    return name.contains(trimmedQuery, ignoreCase = true) ||
        archLabel?.contains(trimmedQuery, ignoreCase = true) == true ||
        fileExtension.contains(trimmedQuery, ignoreCase = true)
}

fun buildDashboardRows(
    release: ClassifiedRelease,
    selectedPlatform: PlatformCategory,
    visibleAssetLimit: Int,
    assetSearchQuery: String = "",
): List<DashboardListRow> {
    if (release.assets.isEmpty() || visibleAssetLimit <= 0) return emptyList()
    val trimmedQuery = assetSearchQuery.trim()
    val rows = ArrayList<DashboardListRow>(visibleAssetLimit + release.groupedAssets.size)
    if (selectedPlatform == PlatformCategory.ALL) {
        var remaining = visibleAssetLimit
        for ((platform, assetsInPlatform) in release.groupedAssets) {
            if (remaining <= 0) break
            val matching = if (trimmedQuery.isEmpty()) {
                assetsInPlatform
            } else {
                assetsInPlatform.filter { it.matchesSearchQuery(trimmedQuery) }
            }
            val countToTake = matching.size.coerceAtMost(remaining)
            if (countToTake <= 0) continue
            remaining -= countToTake
            rows += DashboardListRow.PlatformHeader(
                platform = platform,
                count = matching.size,
                key = "section_${release.id}_${platform.name}",
            )
            for (i in 0 until countToTake) {
                val asset = matching[i]
                rows += DashboardListRow.AssetItem(
                    asset = asset,
                    key = "asset_${release.id}_${asset.id}",
                    contentType = assetContentType(asset),
                )
            }
        }
    } else {
        val baseAssets = release.groupedAssets[selectedPlatform].orEmpty()
        val filteredAssets = if (trimmedQuery.isEmpty()) {
            baseAssets
        } else {
            baseAssets.filter { it.matchesSearchQuery(trimmedQuery) }
        }
        val countToTake = filteredAssets.size.coerceAtMost(visibleAssetLimit)
        for (i in 0 until countToTake) {
            val asset = filteredAssets[i]
            rows += DashboardListRow.AssetItem(
                asset = asset,
                key = "asset_${release.id}_${asset.id}",
                contentType = assetContentType(asset),
            )
        }
    }
    return rows
}

private fun assetContentType(asset: ClassifiedAsset): String {
    val hasArch = asset.archLabel != null
    val hasWarning = asset.platform == PlatformCategory.ANDROID &&
        !asset.isCompatibleWithDevice &&
        asset.compatibilityNote != null
    val hasAab = !hasWarning && asset.compatibilityNote != null && asset.fileExtension == "aab"
    return when {
        asset.isRecommendedForDevice && hasArch -> "asset_rec_arch"
        asset.isRecommendedForDevice -> "asset_rec"
        hasWarning && hasArch -> "asset_warn_arch"
        hasWarning -> "asset_warn"
        hasAab -> "asset_aab"
        hasArch -> "asset_plain_arch"
        else -> "asset_plain"
    }
}

fun LazyListScope.releaseDashboardItems(
    state: AnalysisState.Ready,
    repoFullName: String,
    isPinned: Boolean,
    dashboardRows: List<DashboardListRow>,
    downloadLookup: (Long) -> DownloadItemState?,
    apkExistsLookup: (Long) -> Boolean? = { null },
    folderPermissionPromptKind: FolderPermissionKind? = null,
    onGrantFolderAccess: () -> Unit = {},
    onDismissFolderAccess: () -> Unit = {},
    onSelectReleaseIndex: (Int) -> Unit,
    onSelectPlatform: (PlatformCategory) -> Unit,
    onToggleReleaseNotes: () -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onDownloadAsset: (ClassifiedAsset, String) -> Unit,
    onOpenSystemDownloads: () -> Unit,
    onLoadMoreReleases: () -> Unit,
    onRevealMoreAssets: () -> Unit,
    onCancelDownload: (Long) -> Unit,
    onInstallApk: (Long) -> Unit = {},
    onAssetSearchQueryChanged: (String) -> Unit = {},
    onCopyReleaseNotes: (String) -> Unit = {},
    onOpenReleaseOnGitHub: (String) -> Unit = {},
) {
    val repository = state.repository
    val release = state.activeRelease

    item(key = "release_header", contentType = "release_header") {
        RepoReleaseHeaderCard(
            canonicalFullName = repository.canonicalFullName,
            owner = repository.identifier.owner,
            avatarUrl = repository.ownerAvatarUrl,
            currentRelease = release,
            versionSummaries = repository.versionSummaries,
            selectedIndex = state.selectedReleaseIndex,
            hasMoreReleases = repository.hasMoreReleases,
            isLoadingMoreReleases = state.isLoadingMoreReleases,
            isPinned = isPinned,
            showReleaseNotes = state.showReleaseNotes,
            onSelectReleaseIndex = onSelectReleaseIndex,
            onLoadMoreReleases = onLoadMoreReleases,
            onTogglePin = { onTogglePin(repoFullName, isPinned) },
            onToggleReleaseNotes = onToggleReleaseNotes,
            onCopyReleaseNotes = { onCopyReleaseNotes(release.releaseNotes) },
            onOpenReleaseOnGitHub = {
                val encodedTag = android.net.Uri.encode(release.tagName)
                onOpenReleaseOnGitHub("${repository.identifier.htmlUrl}/releases/tag/$encodedTag")
            },
        )
    }

    if (folderPermissionPromptKind != null) {
        item(key = "folder_access_prompt", contentType = "folder_access_prompt") {
            FolderAccessPermissionCard(
                kind = folderPermissionPromptKind,
                onGrantAccess = onGrantFolderAccess,
                onDismiss = onDismissFolderAccess,
            )
        }
    }

    release.recommendedAsset?.let { recommended ->
        item(key = "recommended_${release.id}_${recommended.id}", contentType = "recommended_card") {
            RecommendedDeviceAssetCard(
                asset = recommended,
                repoFullName = repoFullName,
                downloadLookup = downloadLookup,
                apkExistsLookup = apkExistsLookup,
                onDownloadAsset = onDownloadAsset,
                onOpenSystemDownloads = onOpenSystemDownloads,
                onCancelDownload = onCancelDownload,
                onInstallApk = onInstallApk,
            )
        }
    }

    if (release.assets.isEmpty()) {
        item(key = "empty_assets_${release.id}", contentType = "empty_assets") {
            val emptyShape = MaterialTheme.shapes.medium
            val glass = LocalLiquidGlassColors.current
            Text(
                text = stringResource(R.string.no_assets_in_release),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassSurface(
                        shape = emptyShape,
                        containerColor = glass.glassSurface,
                        borderWidth = 1.dp,
                    )
                    .padding(16.dp),
            )
        }
        return
    }

    item(key = "platform_filter", contentType = "platform_filter") {
        PlatformFilterBar(
            release = release,
            selectedPlatform = state.selectedPlatform,
            onSelectPlatform = onSelectPlatform,
        )
    }

    if (release.assets.size >= 4 || state.assetSearchQuery.isNotEmpty()) {
        item(key = "asset_search_bar", contentType = "asset_search_bar") {
            ReleaseAssetSearchBar(
                query = state.assetSearchQuery,
                onQueryChanged = onAssetSearchQueryChanged,
            )
        }
    }

    if (dashboardRows.isEmpty() && state.assetSearchQuery.isNotBlank()) {
        item(key = "empty_asset_search", contentType = "empty_asset_search") {
            EmptyReleaseAssetSearchCard(
                query = state.assetSearchQuery,
                onClearSearch = { onAssetSearchQueryChanged("") },
            )
        }
    } else {
        items(
            items = dashboardRows,
            key = { it.key },
            contentType = { it.contentType },
        ) { row ->
            when (row) {
                is DashboardListRow.PlatformHeader -> {
                    PlatformSectionHeader(
                        platform = row.platform,
                        count = row.count,
                    )
                }

                is DashboardListRow.AssetItem -> {
                    AssetDownloadCard(
                        asset = row.asset,
                        repoFullName = repoFullName,
                        downloadLookup = downloadLookup,
                        apkExistsLookup = apkExistsLookup,
                        onDownloadAsset = onDownloadAsset,
                        onOpenSystemDownloads = onOpenSystemDownloads,
                        onCancelDownload = onCancelDownload,
                        onInstallApk = onInstallApk,
                    )
                }
            }
        }
    }

    if (state.hasMoreAssetsToReveal) {
        item(
            key = "load_more_assets_${release.id}_${state.selectedPlatform.name}",
            contentType = "asset_load_more",
        ) {
            OutlinedButton(
                onClick = onRevealMoreAssets,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("load_more_assets_button"),
            ) {
                Text("Show more assets")
            }
        }
    }
}

@Composable
private fun FolderAccessPermissionCard(
    kind: FolderPermissionKind,
    onGrantAccess: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalLiquidGlassColors.current
    val cardShape = MaterialTheme.shapes.large
    val bodyRes = when (kind) {
        FolderPermissionKind.SCOPED_SAF_FOLDER -> R.string.folder_access_prompt_scoped_body
        FolderPermissionKind.LEGACY_STORAGE -> R.string.folder_access_prompt_legacy_body
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = cardShape,
                containerColor = glass.glassSurfaceElevated,
                borderWidth = 1.dp,
            )
            .padding(16.dp)
            .testTag("folder_access_prompt_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.FolderOpen,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = stringResource(R.string.folder_access_prompt_title),
                style = MaterialTheme.typography.titleSmall,
                color = colorScheme.onSurface,
            )
        }

        Text(
            text = stringResource(bodyRes),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("dismiss_folder_access_button"),
            ) {
                Text(stringResource(R.string.folder_access_dismiss_action))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onGrantAccess,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("grant_folder_access_button"),
            ) {
                Text(stringResource(R.string.folder_access_grant_action))
            }
        }
    }
}

@Composable
private fun RepoReleaseHeaderCard(
    canonicalFullName: String,
    owner: String,
    avatarUrl: String?,
    currentRelease: ClassifiedRelease,
    versionSummaries: List<ReleaseVersionSummary>,
    selectedIndex: Int,
    hasMoreReleases: Boolean,
    isLoadingMoreReleases: Boolean,
    isPinned: Boolean,
    showReleaseNotes: Boolean,
    onSelectReleaseIndex: (Int) -> Unit,
    onLoadMoreReleases: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleReleaseNotes: () -> Unit,
    onCopyReleaseNotes: () -> Unit,
    onOpenReleaseOnGitHub: () -> Unit,
) {
    var versionSheetOpen by remember { mutableStateOf(false) }
    val glass = LocalLiquidGlassColors.current
    val cardShape = MaterialTheme.shapes.large
    val canSwitchVersions = versionSummaries.size > 1 || hasMoreReleases

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = cardShape,
                containerColor = glass.glassSurfaceElevated,
                borderWidth = 1.dp,
            )
            .padding(16.dp)
            .testTag("release_header_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RepoAvatar(avatarUrl = avatarUrl, ownerName = owner, sizeDp = 44)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = canonicalFullName,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Published ${currentRelease.publishedDateLabel} • ${currentRelease.assets.size} file${if (currentRelease.assets.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            IconButton(
                onClick = onOpenReleaseOnGitHub,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("open_release_github_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Open release on GitHub",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            IconButton(
                onClick = onTogglePin,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("pin_current_repo_button"),
            ) {
                Icon(
                    imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (isPinned) {
                        stringResource(R.string.action_unpin)
                    } else {
                        stringResource(R.string.action_pin)
                    },
                    tint = if (isPinned) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = { if (canSwitchVersions) versionSheetOpen = true },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("version_switcher_button"),
                shape = MaterialTheme.shapes.small,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = currentRelease.tagName,
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = MonoFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (canSwitchVersions) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = stringResource(R.string.version_switcher_label),
                    )
                }
            }

            if (currentRelease.isLatest) {
                TagPill(
                    text = stringResource(R.string.latest_badge),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            } else if (currentRelease.isPrerelease) {
                TagPill(
                    text = stringResource(R.string.prerelease_badge),
                    containerColor = LocalReleaseColors.current.warningContainer,
                    contentColor = LocalReleaseColors.current.onWarningContainer,
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            if (currentRelease.releaseNotes.isNotBlank()) {
                TextButton(
                    onClick = onToggleReleaseNotes,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Description,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (showReleaseNotes) {
                            stringResource(R.string.release_notes_hide)
                        } else {
                            stringResource(R.string.release_notes_show)
                        },
                    )
                }
            }
        }

        if (showReleaseNotes && currentRelease.releaseNotes.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassSurface(
                        shape = MaterialTheme.shapes.medium,
                        containerColor = glass.glassSurfaceSubtle,
                        borderWidth = 0.85.dp,
                        topSheen = false,
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.release_notes_show),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = onCopyReleaseNotes,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("copy_release_notes_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Copy",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                MarkdownText(
                    markdown = currentRelease.releaseNotes,
                    isCompact = true,
                )
            }
        }
    }

    if (versionSheetOpen && canSwitchVersions) {
        VersionPickerSheet(
            versionSummaries = versionSummaries,
            selectedIndex = selectedIndex,
            hasMoreReleases = hasMoreReleases,
            isLoadingMoreReleases = isLoadingMoreReleases,
            onDismiss = { versionSheetOpen = false },
            onSelectReleaseIndex = { idx ->
                versionSheetOpen = false
                onSelectReleaseIndex(idx)
            },
            onLoadMoreReleases = onLoadMoreReleases,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VersionPickerSheet(
    versionSummaries: List<ReleaseVersionSummary>,
    selectedIndex: Int,
    hasMoreReleases: Boolean,
    isLoadingMoreReleases: Boolean,
    onDismiss: () -> Unit,
    onSelectReleaseIndex: (Int) -> Unit,
    onLoadMoreReleases: () -> Unit,
) {
    val sheetListState = rememberLazyListState()
    val semanticColors = LocalReleaseColors.current
    val hasMoreState = rememberUpdatedState(hasMoreReleases)
    val isLoadingMoreState = rememberUpdatedState(isLoadingMoreReleases)
    val loadedVersionCountState = rememberUpdatedState(versionSummaries.size)
    val onLoadMoreState = rememberUpdatedState(onLoadMoreReleases)

    // Keep single observer coroutine active across 5-release page increments;
    // wait until LazyColumn layout catches up to loadedVersionCount so pages never cascade.
    LaunchedEffect(sheetListState) {
        snapshotFlow {
            val expectedCount = loadedVersionCountState.value + 1
            if (!hasMoreState.value || isLoadingMoreState.value) {
                false
            } else {
                val info = sheetListState.layoutInfo
                val total = info.totalItemsCount
                if (total < expectedCount) {
                    false
                } else {
                    val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                    total > 0 && lastVisible >= (total - 2).coerceAtLeast(0)
                }
            }
        }
            .distinctUntilChanged()
            .collect { shouldLoadMore ->
                if (shouldLoadMore) {
                    onLoadMoreState.value.invoke()
                }
            }
    }

    val glass = LocalLiquidGlassColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = glass.glassSheetContainer,
        scrimColor = glass.scrimColor,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.version_switcher_label),
                style = MaterialTheme.typography.titleLarge,
            )

            LazyColumn(
                state = sheetListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .testTag("version_picker_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(
                    items = versionSummaries,
                    key = { _, item -> "version_${item.id}" },
                    contentType = { _, _ -> "version_row" },
                ) { idx, item ->
                    val isSelected = idx == selectedIndex
                    val rowShape = MaterialTheme.shapes.medium
                    val bgColor = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                    } else {
                        glass.nestedCardSurface
                    }
                    val rimColors = if (isSelected) {
                        listOf(
                            MaterialTheme.colorScheme.primary,
                            glass.specularRimStart,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                        )
                    } else {
                        null
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                shape = rowShape,
                                containerColor = bgColor,
                                borderWidth = if (isSelected) 1.25.dp else 0.85.dp,
                                rimColors = rimColors,
                            )
                            .clickable { onSelectReleaseIndex(idx) }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("version_option_${item.tagName}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = item.tagName,
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = MonoFontFamily,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (item.isLatest) {
                            TagPill(
                                text = stringResource(R.string.latest_badge),
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        } else if (item.isPrerelease) {
                            TagPill(
                                text = stringResource(R.string.prerelease_badge),
                                containerColor = semanticColors.warningContainer,
                                contentColor = semanticColors.onWarningContainer,
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                if (hasMoreReleases || isLoadingMoreReleases) {
                    item(key = "load_older_releases_footer", contentType = "version_load_more") {
                        OutlinedButton(
                            onClick = onLoadMoreReleases,
                            enabled = !isLoadingMoreReleases,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("load_older_releases_button"),
                        ) {
                            if (isLoadingMoreReleases) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Loading older releases…")
                            } else {
                                Text("Load older releases…")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendedDeviceAssetCard(
    asset: ClassifiedAsset,
    repoFullName: String,
    downloadLookup: (Long) -> DownloadItemState?,
    apkExistsLookup: (Long) -> Boolean?,
    onDownloadAsset: (ClassifiedAsset, String) -> Unit,
    onOpenSystemDownloads: () -> Unit,
    onCancelDownload: (Long) -> Unit,
    onInstallApk: (Long) -> Unit,
) {
    val semanticColors = LocalReleaseColors.current
    val glass = LocalLiquidGlassColors.current
    val cardShape = MaterialTheme.shapes.large
    val heroBrush = remember(glass) {
        Brush.linearGradient(
            colors = listOf(
                glass.recommendedGlassStart,
                glass.recommendedGlassEnd,
            ),
        )
    }
    val onDownload = remember(asset, repoFullName, onDownloadAsset) {
        { onDownloadAsset(asset, repoFullName) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = cardShape,
                backgroundBrush = heroBrush,
                borderWidth = 1.25.dp,
                rimColors = listOf(
                    glass.recommendedRimStart,
                    semanticColors.recommendedAccent.copy(alpha = 0.48f),
                    glass.recommendedRimEnd,
                ),
                shimmer = true,
            )
            .padding(18.dp)
            .testTag("recommended_asset_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .background(semanticColors.recommendedAccent, VerifiedBadgeShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Verified,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = stringResource(R.string.recommended_badge),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }

            asset.archLabel?.let { arch ->
                TagPill(
                    text = arch,
                    containerColor = glass.glassSurfaceElevated,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        Text(
            text = asset.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )

        asset.compatibilityNote?.let { note ->
            Text(
                text = note,
                style = MaterialTheme.typography.bodyMedium,
                color = semanticColors.onRecommendedContainer,
            )
        }

        AssetDownloadFooter(
            assetId = asset.id,
            isApkAsset = ApkInstallHelper.isApkFileName(asset.name),
            metaLabel = asset.recommendedMetaLabel,
            isPrimarySpotlight = true,
            downloadLookup = downloadLookup,
            apkExistsLookup = apkExistsLookup,
            onDownload = onDownload,
            onOpenSystemDownloads = onOpenSystemDownloads,
            onCancelDownload = onCancelDownload,
            onInstallApk = onInstallApk,
        )
    }
}

@Composable
private fun ReleaseAssetSearchBar(
    query: String,
    onQueryChanged: (String) -> Unit,
) {
    val glass = LocalLiquidGlassColors.current
    val colorScheme = MaterialTheme.colorScheme
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChanged,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("release_asset_search_input"),
        placeholder = { Text("Filter release files by name or ABI…") },
        leadingIcon = {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = colorScheme.primary,
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChanged("") },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("clear_asset_search_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Clear asset filter",
                    )
                }
            }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = glass.glassSurface,
            unfocusedContainerColor = glass.glassSurface,
            focusedBorderColor = colorScheme.primary,
            unfocusedBorderColor = colorScheme.outline.copy(alpha = 0.5f),
        ),
    )
}

@Composable
private fun EmptyReleaseAssetSearchCard(
    query: String,
    onClearSearch: () -> Unit,
) {
    val glass = LocalLiquidGlassColors.current
    val cardShape = MaterialTheme.shapes.medium
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = cardShape,
                containerColor = glass.glassSurface,
                borderWidth = 1.dp,
            )
            .padding(20.dp)
            .testTag("empty_asset_search_card"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "No release files match “${query.trim()}”",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        TextButton(
            onClick = onClearSearch,
            modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
            Text("Clear Filter")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlatformFilterBar(
    release: ClassifiedRelease,
    selectedPlatform: PlatformCategory,
    onSelectPlatform: (PlatformCategory) -> Unit,
) {
    val glass = LocalLiquidGlassColors.current
    val colorScheme = MaterialTheme.colorScheme
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        release.availableCategories.forEach { category ->
            val count = release.platformCounts[category] ?: 0
            val isSelected = selectedPlatform == category
            FilterChip(
                selected = isSelected,
                onClick = { onSelectPlatform(category) },
                shape = PillShape,
                colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                    containerColor = glass.glassSurface,
                    selectedContainerColor = colorScheme.primaryContainer.copy(alpha = 0.85f),
                    labelColor = colorScheme.onSurface,
                    selectedLabelColor = colorScheme.onPrimaryContainer,
                    iconColor = colorScheme.onSurfaceVariant,
                    selectedLeadingIconColor = colorScheme.primary,
                ),
                border = androidx.compose.material3.FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = glass.specularRimMid,
                    selectedBorderColor = colorScheme.primary,
                    borderWidth = 0.85.dp,
                    selectedBorderWidth = 1.15.dp,
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("platform_chip_${category.name}"),
                leadingIcon = if (category != PlatformCategory.ALL) {
                    {
                        Icon(
                            imageVector = platformIcon(category),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                } else {
                    null
                },
                label = {
                    Text("${category.displayName} ($count)")
                },
            )
        }
    }
}

@Composable
private fun PlatformSectionHeader(
    platform: PlatformCategory,
    count: Int,
) {
    val badgeColor = platformAccentColor(platform)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = platformIcon(platform),
            contentDescription = null,
            tint = badgeColor,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = "${platform.displayName} Downloads",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "($count)",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = MonoFontFamily,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AssetDownloadCard(
    asset: ClassifiedAsset,
    repoFullName: String,
    downloadLookup: (Long) -> DownloadItemState?,
    apkExistsLookup: (Long) -> Boolean?,
    onDownloadAsset: (ClassifiedAsset, String) -> Unit,
    onOpenSystemDownloads: () -> Unit,
    onCancelDownload: (Long) -> Unit,
    onInstallApk: (Long) -> Unit,
) {
    val semanticColors = LocalReleaseColors.current
    val glass = LocalLiquidGlassColors.current
    val colorScheme = MaterialTheme.colorScheme
    val accent = platformAccentColor(asset.platform)
    val cardShape = MaterialTheme.shapes.medium
    val rimColors = remember(asset.isRecommendedForDevice, semanticColors, glass) {
        if (asset.isRecommendedForDevice) {
            listOf(
                glass.recommendedRimStart,
                semanticColors.recommendedAccent.copy(alpha = 0.65f),
                glass.recommendedRimEnd,
            )
        } else {
            null
        }
    }
    val iconBgColor = remember(accent) { accent.copy(alpha = 0.14f) }
    val onDownload = remember(asset, repoFullName, onDownloadAsset) {
        { onDownloadAsset(asset, repoFullName) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = cardShape,
                containerColor = glass.glassSurface,
                borderWidth = if (asset.isRecommendedForDevice) 1.15.dp else 0.9.dp,
                rimColors = rimColors,
            )
            .padding(14.dp)
            .testTag("asset_card_${asset.name}"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .background(iconBgColor, AssetIconShape)
                    .padding(8.dp),
            ) {
                Icon(
                    imageVector = platformIcon(asset.platform),
                    contentDescription = asset.platform.displayName,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = asset.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurface,
                )

                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TagPill(
                        text = asset.extensionBadgeLabel,
                        containerColor = colorScheme.surfaceVariant,
                        contentColor = colorScheme.onSurfaceVariant,
                    )

                    asset.archLabel?.let { arch ->
                        TagPill(
                            text = arch,
                            containerColor = colorScheme.secondaryContainer,
                            contentColor = colorScheme.onSecondaryContainer,
                        )
                    }

                    if (asset.isRecommendedForDevice) {
                        TagPill(
                            text = "Recommended",
                            containerColor = semanticColors.recommendedContainer,
                            contentColor = semanticColors.onRecommendedContainer,
                        )
                    }
                }

                if (asset.platform == PlatformCategory.ANDROID && !asset.isCompatibleWithDevice && asset.compatibilityNote != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = semanticColors.warningAccent,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = asset.compatibilityNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = semanticColors.warningAccent,
                        )
                    }
                } else if (asset.compatibilityNote != null && asset.fileExtension == "aab") {
                    Text(
                        text = asset.compatibilityNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        AssetDownloadFooter(
            assetId = asset.id,
            isApkAsset = ApkInstallHelper.isApkFileName(asset.name),
            metaLabel = asset.metaLabel,
            isPrimarySpotlight = false,
            downloadLookup = downloadLookup,
            apkExistsLookup = apkExistsLookup,
            onDownload = onDownload,
            onOpenSystemDownloads = onOpenSystemDownloads,
            onCancelDownload = onCancelDownload,
            onInstallApk = onInstallApk,
        )
    }
}

/**
 * Reads from a SnapshotStateMap per assetId so fast flings register zero Flow/Lifecycle observers
 * and download ticks only recompose the single matching asset footer.
 */
@Composable
private fun AssetDownloadFooter(
    assetId: Long,
    isApkAsset: Boolean,
    metaLabel: String,
    isPrimarySpotlight: Boolean,
    downloadLookup: (Long) -> DownloadItemState?,
    apkExistsLookup: (Long) -> Boolean?,
    onDownload: () -> Unit,
    onOpenSystemDownloads: () -> Unit,
    onCancelDownload: (Long) -> Unit,
    onInstallApk: (Long) -> Unit,
) {
    val downloadState = downloadLookup(assetId)
    val apkExists = apkExistsLookup(assetId)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = metaLabel,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            AssetDownloadActionButton(
                assetId = assetId,
                isApkAsset = isApkAsset,
                downloadState = downloadState,
                apkExists = apkExists,
                isPrimarySpotlight = isPrimarySpotlight,
                onDownload = onDownload,
                onOpenSystemDownloads = onOpenSystemDownloads,
                onCancelDownload = onCancelDownload,
                onInstallApk = onInstallApk,
            )
        }

        DownloadProgressBarIfRunning(downloadState)
    }
}

@Composable
private fun AssetDownloadActionButton(
    assetId: Long,
    isApkAsset: Boolean,
    downloadState: DownloadItemState?,
    apkExists: Boolean?,
    isPrimarySpotlight: Boolean,
    onDownload: () -> Unit,
    onOpenSystemDownloads: () -> Unit,
    onCancelDownload: (Long) -> Unit,
    onInstallApk: (Long) -> Unit,
) {
    val semanticColors = LocalReleaseColors.current
    val colorScheme = MaterialTheme.colorScheme
    val status = downloadState?.status
    if (status == DownloadStatus.QUEUED ||
        status == DownloadStatus.RUNNING ||
        status == DownloadStatus.PAUSED
    ) {
        val progressText = when {
            status == DownloadStatus.QUEUED -> "Queued"
            downloadState.isIndeterminate -> "…"
            else -> "${downloadState.progressPercent}%"
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LightweightTonalPillButton(
                onClick = onOpenSystemDownloads,
                containerColor = colorScheme.secondaryContainer,
            ) {
                DownloadProgressRing(
                    item = downloadState,
                    size = 18.dp,
                    strokeWidth = 2.2.dp,
                    showCenterLabel = false,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = progressText,
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = MonoFontFamily,
                    color = colorScheme.onSecondaryContainer,
                )
            }
            IconButton(
                onClick = { onCancelDownload(assetId) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("cancel_download_$assetId"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.download_action_cancel),
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        return
    }

    val isApkAvailable = isApkAsset && (apkExists ?: (status == DownloadStatus.SUCCESSFUL))
    if (isApkAvailable) {
        LightweightTonalPillButton(
            onClick = { onInstallApk(assetId) },
            containerColor = semanticColors.recommendedContainer,
            modifier = Modifier.testTag("install_apk_$assetId"),
        ) {
            Icon(
                imageVector = Icons.Filled.InstallMobile,
                contentDescription = null,
                tint = semanticColors.onRecommendedContainer,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.action_install),
                style = MaterialTheme.typography.labelLarge,
                color = semanticColors.onRecommendedContainer,
            )
        }
    } else if (!isApkAsset && status == DownloadStatus.SUCCESSFUL) {
        LightweightTonalPillButton(
            onClick = onOpenSystemDownloads,
            containerColor = semanticColors.recommendedContainer,
            modifier = Modifier.testTag("open_download_$assetId"),
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = semanticColors.onRecommendedContainer,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.action_open),
                style = MaterialTheme.typography.labelLarge,
                color = semanticColors.onRecommendedContainer,
            )
        }
    } else {
        val label = if (status == DownloadStatus.FAILED) {
            stringResource(R.string.action_retry)
        } else {
            stringResource(R.string.action_download)
        }
        if (isPrimarySpotlight) {
            Button(
                onClick = onDownload,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("download_recommended_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = semanticColors.recommendedAccent,
                    contentColor = Color.White,
                ),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(label, fontWeight = FontWeight.SemiBold)
            }
        } else {
            LightweightTonalPillButton(
                onClick = onDownload,
                containerColor = colorScheme.secondaryContainer,
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = null,
                    tint = colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun LightweightTonalPillButton(
    onClick: () -> Unit,
    containerColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val glass = LocalLiquidGlassColors.current
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = 40.dp)
            .clip(CircleShape)
            .background(containerColor.copy(alpha = 0.86f))
            .border(0.75.dp, glass.specularRimStart, CircleShape)
            .clickable(
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        content = content,
    )
}

@Composable
private fun DownloadProgressBarIfRunning(downloadState: DownloadItemState?) {
    if (downloadState == null) return
    if (downloadState.status == DownloadStatus.QUEUED ||
        downloadState.status == DownloadStatus.RUNNING ||
        downloadState.status == DownloadStatus.PAUSED
    ) {
        SmoothDownloadProgressBar(
            item = downloadState,
            height = 6.dp,
        )
    }
}

@Composable
fun TagPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = MonoFontFamily,
        color = contentColor,
        modifier = Modifier
            .background(containerColor, PillShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun platformAccentColor(platform: PlatformCategory): Color {
    val colors = LocalReleaseColors.current
    return when (platform) {
        PlatformCategory.ANDROID -> colors.androidBadge
        PlatformCategory.WINDOWS -> colors.windowsBadge
        PlatformCategory.MACOS -> colors.macosBadge
        PlatformCategory.LINUX -> colors.linuxBadge
        PlatformCategory.IOS -> colors.iosBadge
        PlatformCategory.OTHER, PlatformCategory.ALL -> colors.otherBadge
    }
}

private fun platformIcon(platform: PlatformCategory): ImageVector = when (platform) {
    PlatformCategory.ANDROID -> Icons.Filled.Android
    PlatformCategory.WINDOWS -> Icons.Filled.Computer
    PlatformCategory.MACOS -> Icons.Filled.LaptopMac
    PlatformCategory.LINUX -> Icons.Filled.Terminal
    PlatformCategory.IOS -> Icons.Filled.PhoneIphone
    PlatformCategory.OTHER, PlatformCategory.ALL -> Icons.Filled.FolderZip
}
