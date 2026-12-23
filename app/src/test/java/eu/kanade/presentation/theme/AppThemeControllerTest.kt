// KMK -->
package eu.kanade.presentation.theme

import eu.kanade.domain.ui.AppThemeController
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.LocalTimeWindow
import eu.kanade.domain.ui.model.ThemeMode
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import java.time.LocalTime

class AppThemeControllerTest {
    private val preferences = UiPreferences(InMemoryPreferenceStore())
    private val mode = preferences.themeMode()
    private val hours = preferences.lightHours()
    private var time = LocalTime.of(6, 59)
    private val applied = mutableListOf<ThemeMode>()
    private val controller = AppThemeController(mode, hours, { time }) { applied.add(it) }

    @Test
    fun `a late launch and clock jumps always resolve the saved times`() {
        hours.set(LocalTimeWindow(LocalTime.of(21, 30), LocalTime.of(5, 15)))
        mode.set(ThemeMode.SCHEDULED)
        time = LocalTime.MIDNIGHT
        controller.refresh()
        time = LocalTime.of(5, 15)
        controller.refresh()
        time = LocalTime.of(5, 14)
        controller.refresh()
        hours.set(LocalTimeWindow(LocalTime.of(6, 0), LocalTime.of(18, 0)))
        controller.refresh()
        applied shouldBe listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.DARK)
        mode.get() shouldBe ThemeMode.SCHEDULED
        shouldThrow<IllegalArgumentException> { LocalTimeWindow(time, time) }
    }

    @Test
    fun `reader and export both settle before a single overdue change`() {
        mode.set(ThemeMode.SCHEDULED)
        controller.refresh()
        val reader = controller.deferScheduledChanges()
        val export = controller.deferScheduledChanges()
        time = LocalTime.NOON
        controller.refresh()
        reader.close()
        reader.close()
        applied shouldBe listOf(ThemeMode.DARK)
        export.close()
        applied shouldBe listOf(ThemeMode.DARK, ThemeMode.LIGHT)
    }

    @Test
    fun `closing a reader resolves the current time and never replays an obsolete transition`() {
        mode.set(ThemeMode.SCHEDULED)
        controller.refresh()
        controller.deferScheduledChanges().use {
            time = LocalTime.NOON
            controller.refresh()
            time = LocalTime.of(23, 45)
        }
        applied shouldBe listOf(ThemeMode.DARK)
        controller.deferScheduledChanges().use {
            mode.set(ThemeMode.LIGHT)
            controller.refresh()
            applied shouldBe listOf(ThemeMode.DARK, ThemeMode.LIGHT)
        }
        applied shouldBe listOf(ThemeMode.DARK, ThemeMode.LIGHT)
    }

    @Test
    fun `system remains default and manual modes override the schedule`() {
        controller.refresh()
        mode.set(ThemeMode.SCHEDULED)
        controller.refresh()
        time = LocalTime.of(7, 0)
        controller.refresh()
        controller.refresh()
        mode.set(ThemeMode.DARK)
        controller.refresh()
        time = LocalTime.of(19, 0)
        controller.refresh()
        mode.set(ThemeMode.LIGHT)
        controller.refresh()
        mode.set(ThemeMode.SYSTEM)
        controller.refresh()
        applied shouldBe listOf(ThemeMode.SYSTEM, ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.SYSTEM)
    }

    @Test
    fun `light hours include dawn and exclude the dark start even across midnight`() {
        val day = LocalTimeWindow(LocalTime.of(7, 0), LocalTime.of(19, 0))
        (LocalTime.of(6, 59) in day) shouldBe false
        (LocalTime.of(7, 0) in day) shouldBe true
        (LocalTime.of(18, 59) in day) shouldBe true
        (LocalTime.of(19, 0) in day) shouldBe false

        val reversed = LocalTimeWindow(LocalTime.of(21, 30), LocalTime.of(5, 15))
        (LocalTime.MIDNIGHT in reversed) shouldBe true
        (LocalTime.of(21, 30) in reversed) shouldBe true
        (LocalTime.of(5, 15) in reversed) shouldBe false
        (LocalTime.NOON in reversed) shouldBe false
    }
}
// KMK <--
