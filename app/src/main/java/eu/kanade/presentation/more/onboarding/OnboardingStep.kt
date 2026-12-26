package eu.kanade.presentation.more.onboarding

import androidx.compose.runtime.Composable

// KMK -->
/**
 * A step rendered inside [OnboardingScreen] within `InfoScreen`'s outer vertically scrollable
 * container item. Implementations are measured with unbounded height (`Constraints.Infinity`) and
 * must not attach `Modifier.verticalScroll` or vertically scrollable lazy containers.
 */
// KMK <--
internal interface OnboardingStep {

    val isComplete: Boolean

    @Composable
    fun Content()
}
