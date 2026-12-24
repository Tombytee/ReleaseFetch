package com.tombytee.releasefetch.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Light palette — Clean Apple Settings / App Store Neutral + System Blue
val LightPrimary = Color(0xFF007AFF)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFE5F1FF)
val LightOnPrimaryContainer = Color(0xFF004999)

val LightSecondary = Color(0xFF5C5C66)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFEBEBF0)
val LightOnSecondaryContainer = Color(0xFF1C1C1E)

val LightTertiary = Color(0xFF248A3D)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightTertiaryContainer = Color(0xFFDDF5E3)
val LightOnTertiaryContainer = Color(0xFF115221)

val LightBackground = Color(0xFFF2F2F7)
val LightOnBackground = Color(0xFF111114)
val LightSurface = Color(0xFFFFFFFF)
val LightOnSurface = Color(0xFF111114)
val LightSurfaceVariant = Color(0xFFE9E9EE)
val LightOnSurfaceVariant = Color(0xFF63636A)
val LightOutline = Color(0xFFC6C6CC)
val LightOutlineVariant = Color(0xFFDFDFE5)
val LightError = Color(0xFFFF3B30)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFFFE5E3)
val LightOnErrorContainer = Color(0xFF8A130D)

// Dark palette — Elevated Apple Charcoal (iOS/macOS style) + System Blue (never dead pitch-black)
val DarkPrimary = Color(0xFF0A84FF)
val DarkOnPrimary = Color(0xFFFFFFFF)
val DarkPrimaryContainer = Color(0xFF16324F)
val DarkOnPrimaryContainer = Color(0xFF9CD0FF)

val DarkSecondary = Color(0xFF98989F)
val DarkOnSecondary = Color(0xFF1C1C1E)
val DarkSecondaryContainer = Color(0xFF2A2A2F)
val DarkOnSecondaryContainer = Color(0xFFEBEBF0)

val DarkTertiary = Color(0xFF30D158)
val DarkOnTertiary = Color(0xFF04290E)
val DarkTertiaryContainer = Color(0xFF13381E)
val DarkOnTertiaryContainer = Color(0xFF9DF2B0)

val DarkBackground = Color(0xFF111114)
val DarkOnBackground = Color(0xFFF5F5F7)
val DarkSurface = Color(0xFF1C1C1F)
val DarkOnSurface = Color(0xFFF5F5F7)
val DarkSurfaceVariant = Color(0xFF2A2A2F)
val DarkOnSurfaceVariant = Color(0xFF98989F)
val DarkOutline = Color(0xFF48484E)
val DarkOutlineVariant = Color(0xFF313136)
val DarkError = Color(0xFFFF453A)
val DarkOnError = Color(0xFF450A06)
val DarkErrorContainer = Color(0xFF4A1816)
val DarkOnErrorContainer = Color(0xFFFFB4AE)

@Immutable
data class ReleaseSemanticColors(
    val recommendedAccent: Color,
    val recommendedContainer: Color,
    val onRecommendedContainer: Color,
    val warningAccent: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val androidBadge: Color,
    val windowsBadge: Color,
    val macosBadge: Color,
    val linuxBadge: Color,
    val iosBadge: Color,
    val otherBadge: Color,
    val heroGradientStart: Color,
    val heroGradientEnd: Color,
)

val LightReleaseSemanticColors = ReleaseSemanticColors(
    recommendedAccent = Color(0xFF248A3D),
    recommendedContainer = Color(0xFFDDF5E3),
    onRecommendedContainer = Color(0xFF115221),
    warningAccent = Color(0xFFFF9500),
    warningContainer = Color(0xFFFFF3DC),
    onWarningContainer = Color(0xFF7A4400),
    androidBadge = Color(0xFF28A745),
    windowsBadge = Color(0xFF007AFF),
    macosBadge = Color(0xFF3A3A3C),
    linuxBadge = Color(0xFFE86C00),
    iosBadge = Color(0xFF5856D6),
    otherBadge = Color(0xFF6E6E73),
    heroGradientStart = Color(0xFFFFFFFF),
    heroGradientEnd = Color(0xFFEFFAF2),
)

val DarkReleaseSemanticColors = ReleaseSemanticColors(
    recommendedAccent = Color(0xFF30D158),
    recommendedContainer = Color(0xFF13331C),
    onRecommendedContainer = Color(0xFFA0F0B4),
    warningAccent = Color(0xFFFF9F0A),
    warningContainer = Color(0xFF3A280D),
    onWarningContainer = Color(0xFFFFD89A),
    androidBadge = Color(0xFF30D158),
    windowsBadge = Color(0xFF64B5FF),
    macosBadge = Color(0xFFE5E5EA),
    linuxBadge = Color(0xFFFFA94D),
    iosBadge = Color(0xFFB5B2FF),
    otherBadge = Color(0xFF98989F),
    heroGradientStart = Color(0xFF202025),
    heroGradientEnd = Color(0xFF162C1E),
)

@Immutable
data class LiquidGlassColors(
    val isDark: Boolean,
    val backdropStart: Color,
    val backdropMid: Color,
    val backdropEnd: Color,
    val orbCobalt: Color,
    val orbSilverMist: Color,
    val orbIceAccent: Color,
    /** Level 1: Primary card surface resting over the app background. */
    val glassSurface: Color,
    /** Level 2: Elevated focal cards (input card, bottom action panel). */
    val glassSurfaceElevated: Color,
    /** Recessed input wells, secondary chips, segmented inactive tracks. */
    val glassSurfaceSubtle: Color,
    /** Floating top header pill bar. */
    val glassPillSurface: Color,
    /** Level 3a: Modal bottom sheet background (distinct from main background). */
    val glassSheetContainer: Color,
    /** Level 3b: AlertDialog / Snackbar surface (pops clearly above dimmed scrim). */
    val dialogContainer: Color,
    /** Level 4: Grouped cards nested inside a dialog or bottom sheet. */
    val nestedCardSurface: Color,
    /** Dimmed overlay behind sheets and dialogs. */
    val scrimColor: Color,
    val specularRimStart: Color,
    val specularRimMid: Color,
    val specularRimEnd: Color,
    val innerBevelHighlight: Color,
    val topSheenColor: Color,
    val shimmerHighlight: Color,
    val recommendedGlassStart: Color,
    val recommendedGlassEnd: Color,
    val recommendedRimStart: Color,
    val recommendedRimEnd: Color,
    val errorGlassFill: Color,
    val errorRim: Color,
)

val LightLiquidGlassColors = LiquidGlassColors(
    isDark = false,
    backdropStart = Color(0xFFF5F5F9),
    backdropMid = Color(0xFFF2F2F7),
    backdropEnd = Color(0xFFECECF2),
    orbCobalt = Color(0xFFDFDFE7).copy(alpha = 0.24f),
    orbSilverMist = Color(0xFFFFFFFF).copy(alpha = 0.85f),
    orbIceAccent = Color(0xFFE7E7EE).copy(alpha = 0.28f),
    glassSurface = Color(0xFFFFFFFF).copy(alpha = 0.94f),
    glassSurfaceElevated = Color(0xFFFFFFFF).copy(alpha = 0.98f),
    glassSurfaceSubtle = Color(0xFFEEEEF3),
    glassPillSurface = Color(0xFFFFFFFF).copy(alpha = 0.90f),
    glassSheetContainer = Color(0xFFF2F2F7),
    dialogContainer = Color(0xFFFFFFFF),
    nestedCardSurface = Color(0xFFFFFFFF),
    scrimColor = Color(0xFF000000).copy(alpha = 0.30f),
    specularRimStart = Color(0xFFFFFFFF).copy(alpha = 0.95f),
    specularRimMid = Color(0xFF000000).copy(alpha = 0.07f),
    specularRimEnd = Color(0xFF000000).copy(alpha = 0.11f),
    innerBevelHighlight = Color(0xFFFFFFFF).copy(alpha = 0.82f),
    topSheenColor = Color(0xFFFFFFFF).copy(alpha = 0.45f),
    shimmerHighlight = Color(0xFFFFFFFF).copy(alpha = 0.42f),
    recommendedGlassStart = Color(0xFFFFFFFF),
    recommendedGlassEnd = Color(0xFFEBF9EE),
    recommendedRimStart = Color(0xFFFFFFFF).copy(alpha = 0.92f),
    recommendedRimEnd = Color(0xFF248A3D).copy(alpha = 0.36f),
    errorGlassFill = Color(0xFFFFECEA),
    errorRim = Color(0xFFFF3B30).copy(alpha = 0.36f),
)

val DarkLiquidGlassColors = LiquidGlassColors(
    isDark = true,
    backdropStart = Color(0xFF141418),
    backdropMid = Color(0xFF111114),
    backdropEnd = Color(0xFF0E0E11),
    orbCobalt = Color.Transparent,
    orbSilverMist = Color.Transparent,
    orbIceAccent = Color.Transparent,
    glassSurface = Color(0xFF1C1C20),
    glassSurfaceElevated = Color(0xFF222227),
    glassSurfaceSubtle = Color(0xFF2A2A30),
    glassPillSurface = Color(0xFF202025).copy(alpha = 0.92f),
    glassSheetContainer = Color(0xFF1E1E23),
    dialogContainer = Color(0xFF242429),
    nestedCardSurface = Color(0xFF303037),
    scrimColor = Color(0xFF000000).copy(alpha = 0.56f),
    specularRimStart = Color(0xFFFFFFFF).copy(alpha = 0.24f),
    specularRimMid = Color(0xFFFFFFFF).copy(alpha = 0.08f),
    specularRimEnd = Color(0xFFFFFFFF).copy(alpha = 0.14f),
    innerBevelHighlight = Color(0xFFFFFFFF).copy(alpha = 0.14f),
    topSheenColor = Color(0xFFFFFFFF).copy(alpha = 0.045f),
    shimmerHighlight = Color(0xFFFFFFFF).copy(alpha = 0.10f),
    recommendedGlassStart = Color(0xFF26282E),
    recommendedGlassEnd = Color(0xFF193223),
    recommendedRimStart = Color(0xFFFFFFFF).copy(alpha = 0.26f),
    recommendedRimEnd = Color(0xFF30D158).copy(alpha = 0.42f),
    errorGlassFill = Color(0xFF331817),
    errorRim = Color(0xFFFF453A).copy(alpha = 0.44f),
)

val LocalReleaseColors = staticCompositionLocalOf { LightReleaseSemanticColors }
val LocalLiquidGlassColors = staticCompositionLocalOf { LightLiquidGlassColors }
