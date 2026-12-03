package dev.expenselogger.probe.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntOffset

/**
 * Screen transitions, using the theme's Expressive motion (springs):
 *  - [sharedAxisX]: going deeper (Review, a Settings sub-page) slides in from the right; back
 *    slides the other way. Only a third of the width moves, with a fade, so it stays calm.
 *  - [fadeThrough]: switching between unrelated destinations (bottom-bar tabs).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun sharedAxisX(): (forward: Boolean) -> ContentTransform {
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val fadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    return { forward ->
        (slideInHorizontally(spatial) { w -> if (forward) w / 3 else -w / 3 } + fadeIn(fadeInSpec)) togetherWith
            (slideOutHorizontally(spatial) { w -> if (forward) -w / 3 else w / 3 } + fadeOut(fadeOutSpec))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun fadeThrough(): ContentTransform {
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val fast = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    return (fadeIn(effects) + scaleIn(effects, initialScale = 0.96f)) togetherWith fadeOut(fast)
}
