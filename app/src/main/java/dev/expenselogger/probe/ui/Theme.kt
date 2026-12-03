package dev.expenselogger.probe.ui

import androidx.compose.foundation.isSystemInDarkTheme
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.platform.LocalContext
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
 * App design tokens on top of Material You. Neutral and accent colours come from the
 * Material colour scheme (the phone's wallpaper on Android 12+), so the app feels native.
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

/** Fallback scheme (indigo seed) for phones without dynamic colour, and for screenshot tests. */
val LightScheme = lightColorScheme(
    primary = Color(0xFF4A56B9), onPrimary = Color.White,
    primaryContainer = Color(0xFFDFE0FF), onPrimaryContainer = Color(0xFF00105C),
    secondary = Color(0xFF5B5D72), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E0F9), onSecondaryContainer = Color(0xFF181A2C),
    tertiary = Color(0xFF77536D), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFD7F1), onTertiaryContainer = Color(0xFF2D1228),
    error = Color(0xFFBA1A1A), onError = Color.White, errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFBF8FF), onBackground = Color(0xFF1B1B21),
    surface = Color(0xFFFBF8FF), onSurface = Color(0xFF1B1B21),
    surfaceVariant = Color(0xFFE3E1EC), onSurfaceVariant = Color(0xFF46464F),
    outline = Color(0xFF767680), outlineVariant = Color(0xFFC7C5D0),
    inverseSurface = Color(0xFF303036), inverseOnSurface = Color(0xFFF2EFF7), inversePrimary = Color(0xFFBCC2FF),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF5F2FA), surfaceContainer = Color(0xFFEFEDF4),
    surfaceContainerHigh = Color(0xFFE9E7EF), surfaceContainerHighest = Color(0xFFE4E1E9),
)
val DarkScheme = darkColorScheme(
    primary = Color(0xFFBCC2FF), onPrimary = Color(0xFF1A2678),
    primaryContainer = Color(0xFF323E9F), onPrimaryContainer = Color(0xFFDFE0FF),
    secondary = Color(0xFFC4C4DD), onSecondary = Color(0xFF2D2F42),
    secondaryContainer = Color(0xFF434659), onSecondaryContainer = Color(0xFFE0E0F9),
    tertiary = Color(0xFFE6BAD7), onTertiary = Color(0xFF44263D),
    tertiaryContainer = Color(0xFF5D3C55), onTertiaryContainer = Color(0xFFFFD7F1),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005), errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF131318), onBackground = Color(0xFFE4E1E9),
    surface = Color(0xFF131318), onSurface = Color(0xFFE4E1E9),
    surfaceVariant = Color(0xFF46464F), onSurfaceVariant = Color(0xFFC7C5D0),
    outline = Color(0xFF90909A), outlineVariant = Color(0xFF46464F),
    inverseSurface = Color(0xFFE4E1E9), inverseOnSurface = Color(0xFF303036), inversePrimary = Color(0xFF4A56B9),
    surfaceContainerLowest = Color(0xFF0E0E13), surfaceContainerLow = Color(0xFF1B1B21), surfaceContainer = Color(0xFF1F1F25),
    surfaceContainerHigh = Color(0xFF2A292F), surfaceContainerHighest = Color(0xFF34343A),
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

// Material 3 type scale, with one change: the big number gets tight tracking and medium weight.
private val AppTypography = Typography().let { t ->
    t.copy(
        displayLarge = t.displayLarge.copy(fontWeight = FontWeight.Medium, letterSpacing = (-2).sp),
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.Medium),
    )
}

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
 * Material You, Expressive variant: wallpaper-based colours on Android 12+ ([dynamic]); the indigo fallback
 * scheme otherwise (and in screenshot tests, which pass dynamic = false).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTheme(dark: Boolean = isSystemInDarkTheme(), dynamic: Boolean = true, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val scheme = when {
        dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> DarkScheme
        else -> LightScheme
    }
    val c = appColors(scheme, if (dark) DarkStatus else LightStatus)
    androidx.compose.runtime.CompositionLocalProvider(LocalAppColors provides c, LocalDark provides dark) {
        // Material 3 Expressive (as in Android 16+): springy motion, shape-morphing buttons.
        MaterialExpressiveTheme(
            colorScheme = scheme, motionScheme = MotionScheme.expressive(), typography = AppTypography, content = content,
        )
    }
}
