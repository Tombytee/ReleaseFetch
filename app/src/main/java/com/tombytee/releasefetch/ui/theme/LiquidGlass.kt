package com.tombytee.releasefetch.ui.theme

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Calm, neutral Apple-inspired atmospheric backdrop:
 * - Dark mode renders a refined elevated charcoal vertical gradient so cards, sheets, and dialogs
 *   maintain unmistakable depth without harsh pitch-black collapse.
 * - Light mode renders a crisp neutral silver-white canvas with soft ambient highlights
 *   (hardware-blurred on API 31+, smooth radial gradients on API 24-30).
 */
@Composable
fun GlassAtmosphereBackdrop(
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlassColors.current
    val baseGradient = remember(glass) {
        Brush.verticalGradient(
            colors = listOf(
                glass.backdropStart,
                glass.backdropMid,
                glass.backdropEnd,
            ),
        )
    }

    if (glass.isDark) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(baseGradient),
        )
        return
    }

    val driftTransition = rememberInfiniteTransition(label = "glass_backdrop_drift")
    val driftProgress by driftTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orb_drift",
    )

    val orbModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier
            .fillMaxSize()
            .blur(radius = 72.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
    } else {
        Modifier.fillMaxSize()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseGradient),
    ) {
        Canvas(modifier = orbModifier) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val topCenter = Offset(
                x = w * (0.20f + 0.08f * driftProgress),
                y = h * (0.12f + 0.04f * driftProgress),
            )
            val topRadius = w.coerceAtLeast(h) * 0.56f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glass.orbSilverMist,
                        glass.orbSilverMist.copy(alpha = glass.orbSilverMist.alpha * 0.35f),
                        Color.Transparent,
                    ),
                    center = topCenter,
                    radius = topRadius,
                ),
                radius = topRadius,
                center = topCenter,
            )

            val rightCenter = Offset(
                x = w * (0.85f - 0.09f * driftProgress),
                y = h * (0.30f - 0.05f * driftProgress),
            )
            val rightRadius = w.coerceAtLeast(h) * 0.52f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glass.orbCobalt,
                        glass.orbCobalt.copy(alpha = glass.orbCobalt.alpha * 0.35f),
                        Color.Transparent,
                    ),
                    center = rightCenter,
                    radius = rightRadius,
                ),
                radius = rightRadius,
                center = rightCenter,
            )

            val lowerCenter = Offset(
                x = w * (0.48f + 0.12f * driftProgress),
                y = h * (0.82f - 0.06f * driftProgress),
            )
            val lowerRadius = w.coerceAtLeast(h) * 0.62f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glass.orbIceAccent,
                        Color.Transparent,
                    ),
                    center = lowerCenter,
                    radius = lowerRadius,
                ),
                radius = lowerRadius,
                center = lowerCenter,
            )
        }
    }
}

/**
 * Apple-style Liquid Glass container surface:
 * translucent smoked-obsidian / white-mist fill, delicate top inner sheen + corner catchlight,
 * multi-stop asymmetric specular hairline rim (bright top-left → crystal mid → soft bottom-right bounce),
 * top-edge bevel reflection, and optional GPU-friendly silver shimmer sweep.
 */
fun Modifier.liquidGlassSurface(
    shape: Shape,
    containerColor: Color? = null,
    backgroundBrush: Brush? = null,
    borderWidth: Dp = 1.dp,
    rimColors: List<Color>? = null,
    topSheen: Boolean = true,
    shimmer: Boolean = false,
): Modifier = composed {
    val glass = LocalLiquidGlassColors.current
    val fill = containerColor ?: glass.glassSurface

    val shimmerPhase = if (shimmer) {
        val transition = rememberInfiniteTransition(label = "glass_specular_shimmer")
        val phase by transition.animateFloat(
            initialValue = -0.6f,
            targetValue = 1.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, delayMillis = 1800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "glass_shimmer_phase",
        )
        phase
    } else {
        Float.NEGATIVE_INFINITY
    }

    val baseBgModifier = if (backgroundBrush != null) {
        Modifier.background(backgroundBrush, shape)
    } else {
        Modifier.background(fill, shape)
    }

    this
        .clip(shape)
        .then(baseBgModifier)
        .drawWithCache {
            val w = size.width
            val h = size.height
            val outline = shape.createOutline(size, layoutDirection, this)
            val strokePx = (borderWidth.toPx() * 1.6f).coerceAtLeast(1.5f)

            val sheenBrush = if (topSheen && h > 0f) {
                Brush.verticalGradient(
                    colors = listOf(
                        glass.topSheenColor,
                        Color.Transparent,
                    ),
                    startY = 0f,
                    endY = (h * 0.36f).coerceAtLeast(20f),
                )
            } else {
                null
            }

            // Subtle curved top-left lens reflection behind content
            val cornerGlowBrush = if (topSheen && w > 0f && h > 0f) {
                Brush.radialGradient(
                    colors = listOf(
                        glass.topSheenColor.copy(alpha = glass.topSheenColor.alpha * 0.72f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.10f, 0f),
                    radius = (w.coerceAtLeast(h) * 0.58f).coerceAtLeast(36f),
                )
            } else {
                null
            }

            // Apple-style asymmetric 4-stop specular hairline border
            val rimBrush = if (rimColors != null) {
                Brush.linearGradient(
                    colors = rimColors,
                    start = Offset.Zero,
                    end = Offset(w, h),
                )
            } else {
                val quietMid = glass.specularRimMid.copy(alpha = glass.specularRimMid.alpha * 0.55f)
                Brush.linearGradient(
                    0.0f to glass.specularRimStart,
                    0.28f to glass.specularRimMid,
                    0.62f to quietMid,
                    1.0f to glass.specularRimEnd,
                    start = Offset.Zero,
                    end = Offset(w, h),
                )
            }

            // Delicate top-edge optical bevel catchlight layered over the rim
            val topBevelBrush = if (topSheen && rimColors == null && h > 0f) {
                Brush.verticalGradient(
                    colors = listOf(
                        glass.innerBevelHighlight,
                        Color.Transparent,
                    ),
                    startY = 0f,
                    endY = (h * 0.44f).coerceAtLeast(18f),
                )
            } else {
                null
            }

            onDrawWithContent {
                if (cornerGlowBrush != null) {
                    drawRect(brush = cornerGlowBrush)
                }
                if (sheenBrush != null) {
                    drawRect(brush = sheenBrush)
                }
                if (shimmer && shimmerPhase.isFinite()) {
                    val span = w * 0.45f
                    val startX = (shimmerPhase * (w + span)) - span
                    val endX = startX + span
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                glass.shimmerHighlight,
                                Color.Transparent,
                            ),
                            start = Offset(startX, 0f),
                            end = Offset(endX, h),
                        ),
                    )
                }
                drawContent()
                drawOutline(
                    outline = outline,
                    brush = rimBrush,
                    style = Stroke(width = strokePx),
                )
                if (topBevelBrush != null) {
                    drawOutline(
                        outline = outline,
                        brush = topBevelBrush,
                        style = Stroke(width = (strokePx * 0.9f).coerceAtLeast(1f)),
                    )
                }
            }
        }
}
