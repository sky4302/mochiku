// KMK -->
package eu.kanade.domain.ui.model

import java.time.LocalTime

/** A repeating local interval including its start and excluding its end. */
internal data class LocalTimeWindow(val start: LocalTime, val end: LocalTime) {
    init {
        require(start != end)
    }

    operator fun contains(time: LocalTime): Boolean = if (start < end) {
        time >= start && time < end
    } else {
        time >= start || time < end
    }
}
// KMK <--
