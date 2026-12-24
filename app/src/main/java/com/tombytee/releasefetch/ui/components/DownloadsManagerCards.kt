package com.tombytee.releasefetch.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tombytee.releasefetch.R
import com.tombytee.releasefetch.data.download.ApkSortOrder
import com.tombytee.releasefetch.data.download.ApkStorageSummary
import com.tombytee.releasefetch.data.download.ScannedApkFile
import com.tombytee.releasefetch.domain.AssetClassifier
import com.tombytee.releasefetch.domain.DownloadItemState
import com.tombytee.releasefetch.domain.DownloadStatus
import com.tombytee.releasefetch.ui.theme.LocalLiquidGlassColors
import com.tombytee.releasefetch.ui.theme.LocalReleaseColors
import com.tombytee.releasefetch.ui.theme.MonoFontFamily
import com.tombytee.releasefetch.ui.theme.liquidGlassSurface

@Composable
internal fun StorageOverviewCard(storageSummary: ApkStorageSummary) {
    val glass = LocalLiquidGlassColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = MaterialTheme.shapes.large,
                containerColor = glass.nestedCardSurface,
                borderWidth = 1.dp,
            )
            .padding(14.dp)
            .testTag("storage_overview_card"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(12.dp),
                )
                .border(0.75.dp, glass.specularRimStart, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Storage,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "APK Storage Overview",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "${storageSummary.totalCount} ${if (storageSummary.totalCount == 1) "APK" else "APKs"} • ${AssetClassifier.formatFileSize(storageSummary.totalBytes)} used",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = MonoFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun FolderAccessBannerCard(
    isRequired: Boolean,
    isLegacyKind: Boolean,
    onAction: () -> Unit,
) {
    val glass = LocalLiquidGlassColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = MaterialTheme.shapes.medium,
                containerColor = glass.nestedCardSurface,
                borderWidth = 1.dp,
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = if (isRequired) "Folder access needed" else "Link Downloads/ReleaseFetch",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (isLegacyKind) {
                    "Allow storage access to scan and manage APKs in Downloads/ReleaseFetch."
                } else {
                    "Grant folder access to include and manage APKs manually copied here."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FilledTonalButton(
            onClick = onAction,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("library_grant_access_button"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(if (isRequired) "Grant" else "Link")
        }
    }
}

@Composable
internal fun ActiveDownloadRow(
    item: DownloadItemState,
    onCancelDownload: (Long) -> Unit,
    onDismissRecord: (Long) -> Unit,
    onRetryDownload: ((Long) -> Unit)? = null,
) {
    val isActive = item.status == DownloadStatus.QUEUED ||
        item.status == DownloadStatus.RUNNING ||
        item.status == DownloadStatus.PAUSED
    val rowShape = MaterialTheme.shapes.medium
    val speedLabel = if (item.status == DownloadStatus.RUNNING) {
        AssetClassifier.formatTransferSpeed(item.bytesPerSecond)
    } else {
        ""
    }
    val sizeProgressText = when {
        item.status == DownloadStatus.FAILED && !item.errorMessage.isNullOrBlank() ->
            "${item.repoFullName} • ${item.errorMessage}"
        item.totalBytes > 0L ->
            "${AssetClassifier.formatFileSize(item.downloadedBytes)} / ${AssetClassifier.formatFileSize(item.totalBytes)}"
        item.downloadedBytes > 0L ->
            AssetClassifier.formatFileSize(item.downloadedBytes)
        else -> item.repoFullName
    }
    val metaLine = buildString {
        append(sizeProgressText)
        if (speedLabel.isNotBlank()) {
            append(" • ")
            append(speedLabel)
        }
    }
    val showStatusPill = item.status != DownloadStatus.RUNNING || item.isIndeterminate

    val glass = LocalLiquidGlassColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = rowShape,
                containerColor = if (item.status == DownloadStatus.FAILED) glass.errorGlassFill else glass.nestedCardSurface,
                borderWidth = 1.dp,
                rimColors = if (item.status == DownloadStatus.FAILED) {
                    listOf(glass.errorRim, glass.specularRimMid, glass.errorRim)
                } else {
                    null
                },
            )
            .padding(12.dp)
            .testTag("active_download_row_${item.assetId}"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DownloadProgressRing(
                item = item,
                size = 40.dp,
                strokeWidth = 3.5.dp,
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    color = if (item.status == DownloadStatus.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (showStatusPill) {
                TagPill(
                    text = when (item.status) {
                        DownloadStatus.QUEUED -> "Queued"
                        DownloadStatus.RUNNING -> "Live"
                        DownloadStatus.PAUSED -> "Paused"
                        DownloadStatus.FAILED -> "Failed"
                        DownloadStatus.SUCCESSFUL -> "Saved"
                        DownloadStatus.IDLE -> "Idle"
                    },
                    containerColor = if (item.status == DownloadStatus.FAILED) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = if (item.status == DownloadStatus.FAILED) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                )
            }

            if (isActive) {
                OutlinedButton(
                    onClick = { onCancelDownload(item.assetId) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("download_sheet_action_${item.assetId}"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.download_action_cancel),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.status == DownloadStatus.FAILED &&
                        onRetryDownload != null &&
                        !item.downloadUrl.isNullOrBlank()
                    ) {
                        IconButton(
                            onClick = { onRetryDownload(item.assetId) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("retry_failed_download_${item.assetId}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.action_retry),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = { onDismissRecord(item.assetId) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("download_sheet_action_${item.assetId}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss download item",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        if (isActive) {
            SmoothDownloadProgressBar(
                item = item,
                height = 6.dp,
            )
        }
    }
}

@Composable
internal fun CompletedOtherDownloadRow(
    item: DownloadItemState,
    onDismissRecord: (Long) -> Unit,
) {
    val semanticColors = LocalReleaseColors.current
    val rowShape = MaterialTheme.shapes.medium
    val glass = LocalLiquidGlassColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = rowShape,
                containerColor = glass.nestedCardSurface,
                borderWidth = 0.9.dp,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.fileName,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${item.repoFullName} • ${AssetClassifier.formatFileSize(item.totalBytes.takeIf { it > 0L } ?: item.downloadedBytes)}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TagPill(
            text = "Saved",
            containerColor = semanticColors.recommendedContainer,
            contentColor = semanticColors.onRecommendedContainer,
        )
        IconButton(
            onClick = { onDismissRecord(item.assetId) },
            modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Dismiss download item",
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
internal fun LibraryControlsHeader(
    totalApkCount: Int,
    filteredApks: List<ScannedApkFile>,
    searchQuery: String,
    sortOrder: ApkSortOrder,
    selectionMode: Boolean,
    selectedUris: Set<String>,
    onSearchQueryChanged: (String) -> Unit,
    onSortOrderSelected: (ApkSortOrder) -> Unit,
    onToggleSelectionMode: () -> Unit,
    onSelectAllToggle: () -> Unit,
    onDeleteSelectedClicked: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val countTitle = if (searchQuery.isNotBlank()) {
                "Downloaded APKs (${filteredApks.size} of $totalApkCount)"
            } else {
                "Downloaded APKs ($totalApkCount)"
            }
            Text(
                text = countTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            if (totalApkCount > 0) {
                TextButton(
                    onClick = onToggleSelectionMode,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("library_toggle_select_button"),
                ) {
                    Text(if (selectionMode) "Done" else "Select")
                }
            }
        }

        if (selectionMode) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                OutlinedButton(
                    onClick = onSelectAllToggle,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("library_select_all_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    val allSelected = filteredApks.isNotEmpty() &&
                        filteredApks.all { it.uriString in selectedUris }
                    Text(if (allSelected) "Deselect All" else "Select All")
                }

                Button(
                    onClick = onDeleteSelectedClicked,
                    enabled = selectedUris.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("library_bulk_delete_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Delete (${selectedUris.size})")
                }
            }
        }

        if (totalApkCount > 0 || searchQuery.isNotEmpty()) {
            val glass = LocalLiquidGlassColors.current
            val colorScheme = MaterialTheme.colorScheme
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("apk_search_input"),
                placeholder = { Text("Search APKs by filename…") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = colorScheme.primary,
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchQueryChanged("") },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear APK search",
                            )
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = glass.nestedCardSurface,
                    unfocusedContainerColor = glass.nestedCardSurface,
                    focusedBorderColor = colorScheme.primary,
                    unfocusedBorderColor = colorScheme.outline.copy(alpha = 0.5f),
                ),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ApkSortOrder.entries.forEach { order ->
                    val selected = sortOrder == order
                    FilterChip(
                        selected = selected,
                        onClick = { onSortOrderSelected(order) },
                        shape = RoundedCornerShape(999.dp),
                        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                            containerColor = glass.nestedCardSurface,
                            selectedContainerColor = colorScheme.primaryContainer,
                            labelColor = colorScheme.onSurface,
                            selectedLabelColor = colorScheme.onPrimaryContainer,
                        ),
                        border = androidx.compose.material3.FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = glass.specularRimMid,
                            selectedBorderColor = colorScheme.primary,
                            borderWidth = 0.85.dp,
                            selectedBorderWidth = 1.15.dp,
                        ),
                        label = {
                            Text(
                                text = order.label,
                                maxLines = 1,
                            )
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("apk_sort_${order.name.lowercase()}"),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ScannedApkCard(
    apk: ScannedApkFile,
    selectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelection: () -> Unit,
    onInstall: () -> Unit,
    onShare: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val glass = LocalLiquidGlassColors.current
    val cardShape = MaterialTheme.shapes.medium
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    } else {
        glass.nestedCardSurface
    }
    val rimColors = if (isSelected) {
        listOf(
            MaterialTheme.colorScheme.primary,
            glass.specularRimStart,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
        )
    } else {
        null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = cardShape,
                containerColor = containerColor,
                borderWidth = if (isSelected) 1.25.dp else 0.9.dp,
                rimColors = rimColors,
            )
            .combinedClickable(
                onClick = {
                    if (selectionMode) {
                        onToggleSelection()
                    }
                },
                onLongClick = onToggleSelection,
            )
            .padding(12.dp)
            .testTag("apk_library_card_${apk.displayName}"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelection() },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Android,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = apk.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${AssetClassifier.formatFileSize(apk.sizeBytes)} • ${AssetClassifier.formatModifiedDate(apk.lastModifiedMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (isSelected && !selectionMode) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (!selectionMode) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onInstall,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("library_install_${apk.displayName}"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.InstallMobile,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_install),
                        maxLines = 1,
                    )
                }

                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("library_share_${apk.displayName}"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Share",
                        maxLines = 1,
                    )
                }

                IconButton(
                    onClick = onRequestDelete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("library_delete_${apk.displayName}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete ${apk.displayName}",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
internal fun LibraryEmptyStateCard(
    isScanning: Boolean,
    onRefresh: () -> Unit,
) {
    val glass = LocalLiquidGlassColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = MaterialTheme.shapes.large,
                containerColor = glass.nestedCardSurface,
                borderWidth = 1.dp,
            )
            .padding(24.dp)
            .testTag("library_empty_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.FolderOpen,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(36.dp),
        )
        Text(
            text = "No APKs Found Yet",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "APKs downloaded through ReleaseFetch or placed inside Downloads/ReleaseFetch/ will appear here automatically.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = onRefresh,
            enabled = !isScanning,
            modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isScanning) "Scanning…" else "Rescan Folder")
        }
    }
}

@Composable
internal fun SearchNoMatchesCard(
    query: String,
    onClearSearch: () -> Unit,
) {
    val glass = LocalLiquidGlassColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = MaterialTheme.shapes.medium,
                containerColor = glass.nestedCardSurface,
                borderWidth = 1.dp,
            )
            .padding(20.dp)
            .testTag("library_search_empty"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "No APKs match “$query”",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        TextButton(
            onClick = onClearSearch,
            modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
            Text("Clear Search")
        }
    }
}

@Composable
internal fun ConfirmDeleteApksDialog(
    apks: List<ScannedApkFile>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val glass = LocalLiquidGlassColors.current
    val count = apks.size
    val title = if (count == 1) "Delete APK?" else "Delete $count APKs?"
    val previewNames = apks.take(3).joinToString("\n") { "• ${it.displayName}" }
    val remainder = if (count > 3) "\n• …and ${count - 3} more" else ""
    val body = "This will permanently remove the selected file${if (count == 1) "" else "s"} from Downloads/ReleaseFetch/:\n\n$previewNames$remainder"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = glass.dialogContainer,
        tonalElevation = 0.dp,
        shape = MaterialTheme.shapes.extraLarge,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_delete_apk_button"),
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text("Cancel")
            }
        },
    )
}
