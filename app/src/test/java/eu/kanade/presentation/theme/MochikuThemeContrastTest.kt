package eu.kanade.presentation.theme

// KMK -->
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.presentation.components.resolveCapsuleNavHighlightColors
import eu.kanade.presentation.theme.colorscheme.MochikuColorScheme
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.base.delegate.ThemingDelegate
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test
import kotlin.math.abs
// KMK <--

class MochikuThemeContrastTest {

    @Test
    fun `visible AppTheme entries use unique titles and map DEFAULT and MOCHIKU to Monochrome XML`() {
        val visibleThemes = AppTheme.entries.filter { it.titleRes != null }
        visibleThemes.map { it.titleRes }.distinct().size shouldBe visibleThemes.size

        ThemingDelegate.getThemeResIds(AppTheme.DEFAULT, isAmoled = false).first() shouldBe
            R.style.Theme_Tachiyomi_Monochrome
        ThemingDelegate.getThemeResIds(AppTheme.MOCHIKU, isAmoled = false).first() shouldBe
            R.style.Theme_Tachiyomi_Monochrome
    }

    @Test
    fun `MochikuColorScheme preserves high contrast and card surface separation across Light, Dark, and AMOLED`() {
        val modes = listOf(
            MochikuColorScheme.getColorScheme(isDark = false, isAmoled = false, overrideDarkSurfaceContainers = true),
            MochikuColorScheme.getColorScheme(isDark = true, isAmoled = false, overrideDarkSurfaceContainers = true),
            MochikuColorScheme.getColorScheme(isDark = true, isAmoled = true, overrideDarkSurfaceContainers = true),
        )

        modes.forEach { scheme ->
            abs(scheme.onSurface.luminance() - scheme.surface.luminance()) shouldBeGreaterThan 0.5f
            abs(scheme.onPrimary.luminance() - scheme.primary.luminance()) shouldBeGreaterThan 0.5f
            abs(scheme.onPrimaryContainer.luminance() - scheme.primaryContainer.luminance()) shouldBeGreaterThan 0.4f
            scheme.surfaceContainerLow shouldNotBe scheme.background
        }

        modes[0].surface.luminance() shouldBeGreaterThan 0.5f
        (modes[1].surface.luminance() < 0.5f) shouldBe true
        (modes[2].surface.luminance() < 0.5f) shouldBe true
    }

    @Test
    fun `capsule nav highlight adapts from white glass in dark mode to accent tint in light mode`() {
        val darkColors = resolveCapsuleNavHighlightColors(
            isDarkSurface = true,
            lightAccentColor = Color(0xFF111113),
            isDragging = false,
        )
        darkColors.fill.red shouldBe 1f
        darkColors.fill.green shouldBe 1f
        darkColors.fill.blue shouldBe 1f

        val lightAccent = Color(0xFF2050A0)
        val lightColors = resolveCapsuleNavHighlightColors(
            isDarkSurface = false,
            lightAccentColor = lightAccent,
            isDragging = true,
        )
        lightColors.fill.red shouldBe lightAccent.red
        lightColors.fill.green shouldBe lightAccent.green
        lightColors.fill.blue shouldBe lightAccent.blue
    }
}
