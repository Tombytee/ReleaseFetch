package com.tombytee.releasefetch.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tombytee.releasefetch.R
import com.tombytee.releasefetch.domain.DeviceProfile
import com.tombytee.releasefetch.domain.DownloadItemState
import com.tombytee.releasefetch.ui.theme.LocalLiquidGlassColors
import com.tombytee.releasefetch.ui.theme.LocalReleaseColors
import com.tombytee.releasefetch.ui.theme.MonoFontFamily
import com.tombytee.releasefetch.ui.theme.liquidGlassSurface
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val ChipPillShape = RoundedCornerShape(999.dp)
private val IconBoxShape = RoundedCornerShape(12.dp)

@Composable
fun TopBrandBar(
    activeDownloadCountFlow: StateFlow<Int>,
    downloadsListFlow: StateFlow<List<DownloadItemState>>,
    onOpenDownloads: () -> Unit,
    onBrandClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCheckingUpdatesFlow: StateFlow<Boolean>? = null,
    onCheckUpdates: (() -> Unit)? = null,
    onOpenAboutDeveloper: (() -> Unit)? = null,
) {
    val glass = LocalLiquidGlassColors.current
    val colorScheme = MaterialTheme.colorScheme
    val pillGlowColor = remember(glass.isDark) {
        if (glass.isDark) Color.Black.copy(alpha = 0.72f) else Color.Black.copy(alpha = 0.14f)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (glass.isDark) 6.dp else 10.dp,
                shape = CircleShape,
                ambientColor = pillGlowColor,
                spotColor = pillGlowColor,
            )
            .liquidGlassSurface(
                shape = CircleShape,
                containerColor = glass.glassPillSurface,
                borderWidth = 1.dp,
                topSheen = true,
            )
            .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .clickable(onClick = onBrandClick)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                colorScheme.primary,
                                colorScheme.primary.copy(alpha = 0.78f),
                            ),
                        ),
                        shape = CircleShape,
                    )
                    .border(
                        width = 1.dp,
                        color = glass.specularRimStart,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = null,
                    tint = colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.app_tagline),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (onOpenAboutDeveloper != null) {
                IconButton(
                    onClick = onOpenAboutDeveloper,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("settings_button"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .liquidGlassSurface(
                                shape = CircleShape,
                                containerColor = glass.glassSurfaceSubtle,
                                borderWidth = 0.85.dp,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            tint = colorScheme.onSurface,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            DownloadsBadgeButton(
                activeDownloadCountFlow = activeDownloadCountFlow,
                downloadsListFlow = downloadsListFlow,
                onOpenDownloads = onOpenDownloads,
            )
        }
    }
}

@Composable
private fun DownloadsBadgeButton(
    activeDownloadCountFlow: StateFlow<Int>,
    downloadsListFlow: StateFlow<List<DownloadItemState>>,
    onOpenDownloads: () -> Unit,
) {
    val glass = LocalLiquidGlassColors.current
    val colorScheme = MaterialTheme.colorScheme
    val activeDownloadCount by activeDownloadCountFlow.collectAsStateWithLifecycle()
    val totalDownloadCount by remember(downloadsListFlow) {
        downloadsListFlow.map { it.size }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = downloadsListFlow.value.size)

    IconButton(
        onClick = onOpenDownloads,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("downloads_drawer_button"),
    ) {
        BadgedBox(
            badge = {
                if (activeDownloadCount > 0) {
                    Badge(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                    ) {
                        Text(activeDownloadCount.toString())
                    }
                } else if (totalDownloadCount > 0) {
                    Badge(
                        containerColor = colorScheme.tertiary,
                        contentColor = colorScheme.onTertiary,
                    ) {
                        Text(totalDownloadCount.toString())
                    }
                }
            },
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .liquidGlassSurface(
                        shape = CircleShape,
                        containerColor = if (activeDownloadCount > 0) {
                            colorScheme.primaryContainer.copy(alpha = 0.82f)
                        } else {
                            glass.glassSurfaceSubtle
                        },
                        borderWidth = 0.85.dp,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = stringResource(R.string.downloads_drawer_title),
                    tint = if (activeDownloadCount > 0) {
                        colorScheme.onPrimaryContainer
                    } else {
                        colorScheme.onSurface
                    },
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceSpecsBanner(
    deviceProfile: DeviceProfile,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val semanticColors = LocalReleaseColors.current
    val glass = LocalLiquidGlassColors.current
    val colorScheme = MaterialTheme.colorScheme
    val deviceDescription = stringResource(R.string.cd_device_chip)
    val cardShape = MaterialTheme.shapes.medium

    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = cardShape,
                containerColor = glass.glassSurface,
                borderWidth = 1.dp,
            )
            .clickable { expanded = !expanded }
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { contentDescription = deviceDescription }
            .testTag("device_profile_banner"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(IconBoxShape)
                    .background(semanticColors.recommendedContainer.copy(alpha = 0.82f))
                    .border(
                        width = 0.75.dp,
                        color = semanticColors.recommendedAccent.copy(alpha = 0.35f),
                        shape = IconBoxShape,
                    )
                    .padding(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhoneAndroid,
                    contentDescription = null,
                    tint = semanticColors.recommendedAccent,
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.this_device_title) + " • " + deviceProfile.deviceModel,
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = deviceProfile.summaryLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    color = colorScheme.onSurfaceVariant,
                )
            }

            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Collapse device specs" else "Expand device specs",
                tint = colorScheme.onSurfaceVariant,
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Memory,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Supported CPU ABIs (priority order):",
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurfaceVariant,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    deviceProfile.supportedAbis.forEachIndexed { idx, abi ->
                        val bgColor = if (idx == 0) {
                            semanticColors.recommendedContainer.copy(alpha = 0.85f)
                        } else {
                            glass.glassSurfaceSubtle
                        }
                        val textColor = if (idx == 0) {
                            semanticColors.onRecommendedContainer
                        } else {
                            colorScheme.onSurfaceVariant
                        }
                        val rimColor = if (idx == 0) {
                            semanticColors.recommendedAccent.copy(alpha = 0.42f)
                        } else {
                            glass.specularRimMid
                        }
                        Text(
                            text = if (idx == 0) "$abi (Primary)" else abi,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = textColor,
                            modifier = Modifier
                                .background(bgColor, ChipPillShape)
                                .border(0.75.dp, rimColor, ChipPillShape)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepoAnalyzerInputCard(
    urlInputFlow: StateFlow<String>,
    isLoadingFlow: StateFlow<Boolean>,
    onUrlInputChanged: (String) -> Unit,
    onPasteClicked: () -> Unit,
    onClearClicked: () -> Unit,
    onAnalyzeClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlassColors.current
    val colorScheme = MaterialTheme.colorScheme
    val cardShape = MaterialTheme.shapes.large
    val fieldShape = MaterialTheme.shapes.medium
    val labelText = stringResource(R.string.repo_input_label)
    val placeholderText = stringResource(R.string.repo_input_placeholder)
    val clearDesc = stringResource(R.string.action_clear)

    val textFieldState = rememberTextFieldState(initialText = urlInputFlow.value)
    val interactionSource = remember { MutableInteractionSource() }

    LaunchedEffect(textFieldState, onUrlInputChanged) {
        snapshotFlow { textFieldState.text.toString() }
            .distinctUntilChanged()
            .collect { typed ->
                onUrlInputChanged(typed)
            }
    }

    LaunchedEffect(urlInputFlow, textFieldState) {
        urlInputFlow.collect { externalValue ->
            if (textFieldState.text.toString() != externalValue) {
                textFieldState.setTextAndPlaceCursorAtEnd(externalValue)
            }
        }
    }

    val submitCurrentInput = remember(textFieldState, onUrlInputChanged, onAnalyzeClicked) {
        {
            onUrlInputChanged(textFieldState.text.toString())
            onAnalyzeClicked()
        }
    }

    val handleClear = remember(textFieldState, onClearClicked) {
        {
            textFieldState.setTextAndPlaceCursorAtEnd("")
            onClearClicked()
        }
    }

    val colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = glass.glassSurfaceSubtle,
        unfocusedContainerColor = glass.glassSurfaceSubtle,
        focusedBorderColor = colorScheme.primary,
        unfocusedBorderColor = colorScheme.outline.copy(alpha = 0.55f),
    )
    val textStyle = MaterialTheme.typography.bodyLarge.copy(
        color = colorScheme.onSurface,
    )
    val keyboardOptions = remember {
        KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Search,
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = cardShape,
                containerColor = glass.glassSurfaceElevated,
                borderWidth = 1.dp,
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BasicTextField(
            state = textFieldState,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(
                    minWidth = OutlinedTextFieldDefaults.MinWidth,
                    minHeight = OutlinedTextFieldDefaults.MinHeight,
                )
                .testTag("repo_url_input"),
            textStyle = textStyle,
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = KeyboardActionHandler {
                if (!isLoadingFlow.value) {
                    submitCurrentInput()
                }
            },
            cursorBrush = SolidColor(colorScheme.primary),
            interactionSource = interactionSource,
            decorator = { innerTextField ->
                val hasText by remember(textFieldState) {
                    derivedStateOf { textFieldState.text.isNotEmpty() }
                }
                val isLoading by isLoadingFlow.collectAsStateWithLifecycle()
                OutlinedTextFieldDefaults.DecorationBox(
                    value = textFieldState.text.toString(),
                    innerTextField = innerTextField,
                    enabled = true,
                    singleLine = true,
                    visualTransformation = VisualTransformation.None,
                    interactionSource = interactionSource,
                    label = {
                        Text(
                            text = labelText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    placeholder = {
                        Text(
                            text = placeholderText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = colorScheme.primary,
                        )
                    },
                    trailingIcon = {
                        if (hasText && !isLoading) {
                            IconButton(
                                onClick = handleClear,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("clear_url_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = clearDesc,
                                )
                            }
                        }
                    },
                    colors = colors,
                    container = {
                        OutlinedTextFieldDefaults.Container(
                            enabled = true,
                            isError = false,
                            interactionSource = interactionSource,
                            colors = colors,
                            shape = fieldShape,
                        )
                    },
                )
            },
        )

        RepoInputActionsRow(
            isLoadingFlow = isLoadingFlow,
            onPasteClicked = onPasteClicked,
            onAnalyzeClicked = submitCurrentInput,
        )
    }
}

@Composable
private fun RepoInputActionsRow(
    isLoadingFlow: StateFlow<Boolean>,
    onPasteClicked: () -> Unit,
    onAnalyzeClicked: () -> Unit,
) {
    val isLoading by isLoadingFlow.collectAsStateWithLifecycle()
    val glass = LocalLiquidGlassColors.current
    val colorScheme = MaterialTheme.colorScheme

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .defaultMinSize(minHeight = 40.dp)
                .liquidGlassSurface(
                    shape = ChipPillShape,
                    containerColor = glass.glassSurfaceSubtle,
                    borderWidth = 0.85.dp,
                )
                .clickable(
                    enabled = !isLoading,
                    role = Role.Button,
                    onClick = onPasteClicked,
                )
                .padding(horizontal = 14.dp, vertical = 9.dp)
                .testTag("paste_url_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.ContentPaste,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(R.string.action_paste),
                style = MaterialTheme.typography.labelLarge,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = onAnalyzeClicked,
            enabled = !isLoading,
            modifier = Modifier
                .height(48.dp)
                .testTag("analyze_button"),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
            shape = ChipPillShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
            ),
            elevation = ButtonDefaults.buttonElevation(
                defaultElevation = 3.dp,
                pressedElevation = 1.dp,
            ),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colorScheme.onPrimary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_analyzing),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    text = stringResource(R.string.action_analyze),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
