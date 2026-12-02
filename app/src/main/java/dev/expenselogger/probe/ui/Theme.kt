package dev.expenselogger.probe.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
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
 * App design tokens. A calm neutral base, one blue for actions and data, and reserved
 * status colours (good / warning / critical) that always come with an icon or label.
 * Fixed brand colours (no wallpaper-based dynamic colour) so the app looks the same every day.
 */
@Immutable
data class AppColors(
    val background: Color,
    val surface: Color,
    /** Slightly raised fill: chips, input wells, list separators. */
    val surface2: Color,
    val ink: Color,
    val ink2: Color,
    val ink3: Color,
    val line: Color,
    val primary: Color,
    val onPrimary: Color,
    /** Soft primary fill for selected chips and highlights. */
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

// Linear-style palette: near-monochrome, hairline borders, one indigo accent.
// Colour only carries meaning (accent = action, green = fine, red = over).
val LightAppColors = AppColors(
    background = Color(0xFFFBFBFC), surface = Color(0xFFFFFFFF), surface2 = Color(0xFFF3F3F5),
    ink = Color(0xFF0F1011), ink2 = Color(0xFF5F636B), ink3 = Color(0xFF9A9DA4), line = Color(0xFFE6E6EA),
    primary = Color(0xFF5E6AD2), onPrimary = Color.White, primarySoft = Color(0xFFEEF0FD),
    good = Color(0xFF2E9E6B), goodText = Color(0xFF1F7A50), goodSoft = Color(0xFFE8F5EE),
    warning = Color(0xFFE2A100), warningSoft = Color(0xFFFFF6DB),
    critical = Color(0xFFD93F3F), criticalText = Color(0xFFC93636), criticalSoft = Color(0xFFFCEBEB),
)

val DarkAppColors = AppColors(
    background = Color(0xFF08090A), surface = Color(0xFF0F1011), surface2 = Color(0xFF18191B),
    ink = Color(0xFFF7F8F8), ink2 = Color(0xFF8A8F98), ink3 = Color(0xFF62666D), line = Color(0xFF232427),
    primary = Color(0xFF5E6AD2), onPrimary = Color.White, primarySoft = Color(0xFF1C1D33),
    good = Color(0xFF4CB782), goodText = Color(0xFF4CB782), goodSoft = Color(0xFF13241B),
    warning = Color(0xFFF2C94C), warningSoft = Color(0xFF2A2615),
    critical = Color(0xFFEB5757), criticalText = Color(0xFFEB5757), criticalSoft = Color(0xFF2D1718),
)

val LocalAppColors = staticCompositionLocalOf { LightAppColors }

/** Shorthand inside composables: `C.ink`, `C.primary`… */
val C: AppColors
    @Composable get() = LocalAppColors.current

private val AppTypography = Typography(
    // The one big number per screen. Tight tracking, medium weight (Linear-style restraint).
    displayLarge = TextStyle(fontSize = 64.sp, lineHeight = 68.sp, fontWeight = FontWeight.Medium, letterSpacing = (-2).sp),
    displaySmall = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.8).sp),
    headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(14.dp),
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

@Composable
fun AppTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (dark) DarkAppColors else LightAppColors
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.primary, onPrimary = c.onPrimary, primaryContainer = c.primarySoft, onPrimaryContainer = c.ink,
            background = c.background, onBackground = c.ink, surface = c.surface, onSurface = c.ink,
            surfaceVariant = c.surface2, onSurfaceVariant = c.ink2, outline = c.ink3, outlineVariant = c.line,
            surfaceContainer = c.surface, surfaceContainerLow = c.surface, surfaceContainerHigh = c.surface2,
            surfaceContainerLowest = c.background, surfaceContainerHighest = c.surface2,
            secondaryContainer = c.primarySoft, onSecondaryContainer = c.ink, error = c.critical,
        )
    } else {
        lightColorScheme(
            primary = c.primary, onPrimary = c.onPrimary, primaryContainer = c.primarySoft, onPrimaryContainer = c.ink,
            background = c.background, onBackground = c.ink, surface = c.surface, onSurface = c.ink,
            surfaceVariant = c.surface2, onSurfaceVariant = c.ink2, outline = c.ink3, outlineVariant = c.line,
            surfaceContainer = c.surface, surfaceContainerLow = c.surface, surfaceContainerHigh = c.surface2,
            surfaceContainerLowest = c.background, surfaceContainerHighest = c.surface2,
            secondaryContainer = c.primarySoft, onSecondaryContainer = c.ink, error = c.critical,
        )
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalAppColors provides c, LocalDark provides dark) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
    }
}
