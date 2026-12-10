package com.tombytee.releasefetch.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tombytee.releasefetch.domain.DownloadItemState
import com.tombytee.releasefetch.domain.DownloadStatus
import com.tombytee.releasefetch.ui.theme.MonoFontFamily

@Composable
internal fun DownloadProgressRing(
    item: DownloadItemState,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    strokeWidth: Dp = 3.5.dp,
    showCenterLabel: Boolean = true,
) {
    val isQueuedOrIndeterminate = item.status == DownloadStatus.QUEUED ||
        (item.status == DownloadStatus.RUNNING &&
            (item.isIndeterminate || (item.progressPercent == 0 && item.downloadedBytes == 0L)))
    val isFailed = item.status == DownloadStatus.FAILED
    val isPaused = item.status == DownloadStatus.PAUSED
    val targetProgress = (item.progressPercent / 100f).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "download_ring_progress",
    )

    val ringColor = when {
        isFailed -> MaterialTheme.colorScheme.error
        isPaused -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }
    val trackColor = when {
        isFailed -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
        isPaused -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
    }

    val accessibilityLabel = when {
        isFailed -> "Download failed"
        isPaused -> "Download paused at ${item.progressPercent}%"
        item.status == DownloadStatus.QUEUED -> "Download queued"
        item.isIndeterminate -> "Downloading"
        else -> "Downloading ${item.progressPercent}%"
    }

    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = accessibilityLabel },
        contentAlignment = Alignment.Center,
    ) {
        if (isFailed) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(size * 0.52f),
                )
            }
        } else if (isQueuedOrIndeterminate) {
            val pulseTransition = rememberInfiniteTransition(label = "ring_indeterminate_pulse")
            val pulseScale by pulseTransition.animateFloat(
                initialValue = 0.90f,
                targetValue = 1.04f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "ring_icon_pulse",
            )

            CircularProgressIndicator(
                modifier = Modifier.fillMaxSize(),
                color = ringColor,
                trackColor = trackColor,
                strokeWidth = strokeWidth,
                strokeCap = StrokeCap.Round,
            )

            if (showCenterLabel) {
                Icon(
                    imageVector = if (item.status == DownloadStatus.QUEUED) {
                        Icons.Filled.Schedule
                    } else {
                        Icons.Filled.Download
                    },
                    contentDescription = null,
                    tint = ringColor,
                    modifier = Modifier
                        .size(size * 0.42f)
                        .graphicsLayer {
                            scaleX = pulseScale
                            scaleY = pulseScale
                        },
                )
            }
        } else {
            CircularProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxSize(),
                color = ringColor,
                trackColor = trackColor,
                strokeWidth = strokeWidth,
                strokeCap = StrokeCap.Round,
            )

            if (showCenterLabel) {
                if (isPaused) {
                    Icon(
                        imageVector = Icons.Filled.Pause,
                        contentDescription = null,
                        tint = ringColor,
                        modifier = Modifier.size(size * 0.42f),
                    )
                } else {
                    Text(
                        text = "${item.progressPercent}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (size >= 40.dp) 10.sp else 8.sp,
                            lineHeight = 11.sp,
                        ),
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = ringColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SmoothDownloadProgressBar(
    item: DownloadItemState,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
) {
    val isIndeterminateState = item.isIndeterminate ||
        (item.progressPercent == 0 &&
            (item.status == DownloadStatus.QUEUED ||
                (item.status == DownloadStatus.RUNNING && item.downloadedBytes == 0L)))

    AnimatedContent(
        targetState = isIndeterminateState,
        transitionSpec = {
            fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
        },
        label = "download_progress_mode",
        modifier = modifier.fillMaxWidth(),
    ) { indeterminate ->
        if (indeterminate) {
            FluidIndeterminateProgressBar(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height),
            )
        } else {
            val targetProgress = (item.progressPercent / 100f).coerceIn(0f, 1f)
            val animatedProgress by animateFloatAsState(
                targetValue = targetProgress,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "download_linear_progress",
            )
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .clip(RoundedCornerShape(999.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                strokeCap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun FluidIndeterminateProgressBar(
    modifier: Modifier = Modifier,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    val glowHighlight = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.85f)

    val transition = rememberInfiniteTransition(label = "fluid_indeterminate_bar")
    val phase by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "indeterminate_sweep_phase",
    )
    val secondaryPhase by transition.animateFloat(
        initialValue = -0.55f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "indeterminate_trailing_phase",
    )

    Canvas(
        modifier = modifier.clip(RoundedCornerShape(999.dp)),
    ) {
        val barHeight = size.height
        val cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f)

        // Base track
        drawRoundRect(
            color = trackColor,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = cornerRadius,
        )

        // Subtle trailing capsule
        val trailingWidth = size.width * 0.22f
        val trailingCenter = secondaryPhase * size.width
        val trailingLeft = (trailingCenter - trailingWidth / 2f).coerceIn(0f, size.width)
        val trailingRight = (trailingCenter + trailingWidth / 2f).coerceIn(0f, size.width)
        if (trailingRight > trailingLeft) {
            drawRoundRect(
                color = primaryColor.copy(alpha = 0.35f),
                topLeft = Offset(trailingLeft, 0f),
                size = Size(trailingRight - trailingLeft, barHeight),
                cornerRadius = cornerRadius,
            )
        }

        // Primary fluid capsule with soft gradient edges
        val primaryWidth = size.width * 0.38f
        val primaryCenter = phase * size.width
        val rawLeft = primaryCenter - primaryWidth / 2f
        val rawRight = primaryCenter + primaryWidth / 2f
        val drawLeft = rawLeft.coerceIn(0f, size.width)
        val drawRight = rawRight.coerceIn(0f, size.width)
        if (drawRight > drawLeft) {
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.55f),
                        primaryColor,
                        glowHighlight,
                        primaryColor.copy(alpha = 0.7f),
                    ),
                    startX = rawLeft,
                    endX = rawRight,
                ),
                topLeft = Offset(drawLeft, 0f),
                size = Size(drawRight - drawLeft, barHeight),
                cornerRadius = cornerRadius,
            )
        }
    }
}
