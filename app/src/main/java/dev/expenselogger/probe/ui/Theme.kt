package dev.expenselogger.probe.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * App design tokens on top of the Material colour scheme ("calm & solid" palette below).
 * Status colours (good / warning / critical) are fixed: their meaning must not change with
 * the wallpaper, and they always come with an icon or label.
 */
@Immutable
data class AppColors(
    /** Screen background (M3 surface). */
    val background: Color,
    /** Cards and sheets (M3 surfaceContainerLow). */
    val surface: Color,
    /** Slightly stronger fill: chips, input wells, tracks (M3 surfaceContainerHighest). */
    val surface2: Color,
    val ink: Color,
    val ink2: Color,
    val ink3: Color,
    /** Dividers (M3 outlineVariant). */
    val line: Color,
    val primary: Color,
    val onPrimary: Color,
    /** Soft accent fill (M3 primaryContainer). */
    val primarySoft: Color,
    val good: Color,
    val goodText: Color,
    val goodSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val critical: Color,
    val criticalText: Color,
    val criticalSoft: Color,
)

private data class StatusColors(
    val good: Color, val goodText: Color, val goodSoft: Color,
    val warning: Color, val warningSoft: Color,
    val critical: Color, val criticalText: Color, val criticalSoft: Color,
)

private val LightStatus = StatusColors(
    good = Color(0xFF2E9E6B), goodText = Color(0xFF1F7A50), goodSoft = Color(0xFFE3F4EA),
    warning = Color(0xFFE2A100), warningSoft = Color(0xFFFFF3D1),
    critical = Color(0xFFD93F3F), criticalText = Color(0xFFBA2F2F), criticalSoft = Color(0xFFFCE8E7),
)
private val DarkStatus = StatusColors(
    good = Color(0xFF4CB782), goodText = Color(0xFF6FCF9C), goodSoft = Color(0xFF173225),
    warning = Color(0xFFF2C94C), warningSoft = Color(0xFF342D14),
    critical = Color(0xFFEB5757), criticalText = Color(0xFFFF8A80), criticalSoft = Color(0xFF3B1A1A),
)

// "Calm & solid": warm paper background, white cards, near-black for the main action and
// selection. Colour is kept for status (good / close / over) and categories, so it stands out.
// Fixed on purpose: no wallpaper colours, the look depends on this palette.
val LightScheme = lightColorScheme(
    primary = Color(0xFF16150F), onPrimary = Color.White,
    primaryContainer = Color(0xFFE9E5DA), onPrimaryContainer = Color(0xFF16150F),
    secondary = Color(0xFF8A6A45), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE9E5DA), onSecondaryContainer = Color(0xFF16150F),
    tertiary = Color(0xFF4F7489), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCE8EE), onTertiaryContainer = Color(0xFF10232D),
    error = Color(0xFFBA2F2F), onError = Color.White, errorContainer = Color(0xFFFCE8E7), onErrorContainer = Color(0xFF4A0B0B),
    background = Color(0xFFF4F2EC), onBackground = Color(0xFF16150F),
    surface = Color(0xFFF4F2EC), onSurface = Color(0xFF16150F),
    surfaceVariant = Color(0xFFE9E5DA), onSurfaceVariant = Color(0xFF5F5C4F),
    outline = Color(0xFF8C897C), outlineVariant = Color(0xFFE3DFD3),
    inverseSurface = Color(0xFF2A2924), inverseOnSurface = Color(0xFFF4F2EC), inversePrimary = Color(0xFFF2F0EA),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color(0xFFF4F2EC),
    surfaceContainerHigh = Color(0xFFF7F5F0), surfaceContainerHighest = Color(0xFFE9E5DA),
)
val DarkScheme = darkColorScheme(
    primary = Color(0xFFF2F0EA), onPrimary = Color(0xFF16150F),
    primaryContainer = Color(0xFF2F2D28), onPrimaryContainer = Color(0xFFF2F0EA),
    secondary = Color(0xFFCDAE86), onSecondary = Color(0xFF2B1F10),
    secondaryContainer = Color(0xFF2F2D28), onSecondaryContainer = Color(0xFFF2F0EA),
    tertiary = Color(0xFF93B6C8), onTertiary = Color(0xFF0E2430),
    tertiaryContainer = Color(0xFF223640), onTertiaryContainer = Color(0xFFDCE8EE),
    error = Color(0xFFFF8A80), onError = Color(0xFF3B0A0A), errorContainer = Color(0xFF3B1A1A), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF121110), onBackground = Color(0xFFF2F0EA),
    surface = Color(0xFF121110), onSurface = Color(0xFFF2F0EA),
    surfaceVariant = Color(0xFF2F2D28), onSurfaceVariant = Color(0xFFB3AFA2),
    outline = Color(0xFF858174), outlineVariant = Color(0xFF2E2C27),
    inverseSurface = Color(0xFFF2F0EA), inverseOnSurface = Color(0xFF16150F), inversePrimary = Color(0xFF16150F),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFF0C0B0A), surfaceContainerLow = Color(0xFF1D1C19), surfaceContainer = Color(0xFF121110),
    surfaceContainerHigh = Color(0xFF24231F), surfaceContainerHighest = Color(0xFF2F2D28),
)

private fun appColors(s: ColorScheme, st: StatusColors) = AppColors(
    background = s.surface, surface = s.surfaceContainerLow, surface2 = s.surfaceContainerHighest,
    ink = s.onSurface, ink2 = s.onSurfaceVariant, ink3 = s.outline, line = s.outlineVariant,
    primary = s.primary, onPrimary = s.onPrimary, primarySoft = s.primaryContainer,
    good = st.good, goodText = st.goodText, goodSoft = st.goodSoft,
    warning = st.warning, warningSoft = st.warningSoft,
    critical = st.critical, criticalText = st.criticalText, criticalSoft = st.criticalSoft,
)

val LocalAppColors = staticCompositionLocalOf { appColors(LightScheme, LightStatus) }

/** Shorthand inside composables: `C.ink`, `C.primary`… */
val C: AppColors
    @Composable get() = LocalAppColors.current

// System font, set heavier than Material's defaults: titles and labels semibold, numbers bold
// with tight tracking. Weight, not colour, separates headings from body.
private val AppTypography = Typography().let { t ->
    val semi = FontWeight.SemiBold
    t.copy(
        displayLarge = t.displayLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-2.5).sp),
        displayMedium = t.displayMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1.5).sp),
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        titleLarge = t.titleLarge.copy(fontWeight = semi),
        titleMedium = t.titleMedium.copy(fontWeight = semi),
        titleSmall = t.titleSmall.copy(fontWeight = semi),
        labelLarge = t.labelLarge.copy(fontWeight = semi),
        labelMedium = t.labelMedium.copy(fontWeight = semi),
    )
}

/** Softer, rounder-than-default corners: cards 22dp, hero cards 26dp. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp), small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(22.dp), extraLarge = RoundedCornerShape(26.dp),
)

/** Tabular figures for amounts in lists, so columns of numbers line up. */
val Tnum = TextStyle(fontFeatureSettings = "tnum")

/** True inside a dark [AppTheme]. */
val LocalDark = staticCompositionLocalOf { false }

// Category hues: validated categorical slots (blue, orange, aqua, magenta), assigned by
// category (never by rank) to the four most common spends. Red, yellow and green are left
// out because they mean status here (over / near / fine). Everything else is neutral grey.
private val CategoryLight = mapOf(
    "food" to Color(0xFFF47230), "shopping" to Color(0xFFEE7FAC),
    "transport" to Color(0xFF257DE0), "groceries" to Color(0xFF00B894),
)
private val CategoryDark = mapOf(
    "food" to Color(0xFFE76624), "shopping" to Color(0xFFE24D8B),
    "transport" to Color(0xFF338CED), "groceries" to Color(0xFF00A888),
)

/** Colour of a category; neutral for the rest and for uncategorised. */
@Composable
fun categoryColor(id: String?): Color =
    (if (LocalDark.current) CategoryDark else CategoryLight)[id] ?: if (id == null) C.surface2 else C.ink3

/**
 * The app theme ("calm & solid"), light or dark. Material components underneath, with the
 * app's own fixed palette, type and shapes, and calm (non-bouncy) motion.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val scheme = if (dark) DarkScheme else LightScheme
    val c = appColors(scheme, if (dark) DarkStatus else LightStatus)
    androidx.compose.runtime.CompositionLocalProvider(LocalAppColors provides c, LocalDark provides dark) {
        MaterialExpressiveTheme(
            colorScheme = scheme, motionScheme = MotionScheme.standard(), typography = AppTypography,
            shapes = AppShapes, content = content,
        )
    }
}
