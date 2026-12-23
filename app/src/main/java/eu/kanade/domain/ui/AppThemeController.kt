// KMK -->
package eu.kanade.domain.ui

import eu.kanade.domain.ui.model.LocalTimeWindow
import eu.kanade.domain.ui.model.ThemeMode
import tachiyomi.core.common.preference.Preference
import java.time.LocalTime

/** Single main-thread writer for the applied appearance. The saved selection stays intact. */
internal class AppThemeController(
    private val mode: Preference<ThemeMode>,
    private val lightHours: Preference<LocalTimeWindow>,
    private val now: () -> LocalTime,
    private val applyMode: (ThemeMode) -> Unit,
) {
    private var applied: ThemeMode? = null
    private val deferrals = mutableSetOf<Any>()

    // Readers and exports can overlap. Resolve the current time when the last one ends.
    fun deferScheduledChanges(): AutoCloseable {
        val token = Any()
        deferrals.add(token)
        return AutoCloseable {
            if (deferrals.remove(token) && deferrals.isEmpty()) refresh()
        }
    }

    fun refresh() {
        val requested = mode.get()
        if (requested == ThemeMode.SCHEDULED && applied != null && deferrals.isNotEmpty()) return
        val effective = when (requested) {
            ThemeMode.SCHEDULED -> if (now() in lightHours.get()) ThemeMode.LIGHT else ThemeMode.DARK
            else -> requested
        }
        if (effective != applied) {
            applied = effective
            applyMode(effective)
        }
    }
}
// KMK <--
