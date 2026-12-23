// KMK -->
package eu.kanade.tachiyomi.ui.reader

import eu.kanade.domain.ui.model.LocalTimeWindow
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

internal data class BedtimeConfig(
    val enabled: Boolean,
    val bedtime: LocalTime,
    val morningReset: LocalTime,
    val earlyReminderMinutes: Int,
    val snoozeMinutes: Int,
    val finishCurrentChapterEnabled: Boolean,
    val maxGraceMinutes: Int,
    val pauseAutoScroll: Boolean,
    val vibration: Boolean,
) {
    val isValidSchedule: Boolean
        get() = bedtime != morningReset
}

internal data class NightReminderRecord(
    val nightId: LocalDate,
    val earlyShown: Boolean = false,
    val skipped: Boolean = false,
    val graceUsed: Boolean = false,
    val snoozeCount: Int = 0,
    val snoozeStartedElapsedMs: Long? = null,
    val snoozeUntilElapsedMs: Long? = null,
) {
    fun isSnoozeActive(elapsedMs: Long): Boolean {
        val start = snoozeStartedElapsedMs ?: return false
        val end = snoozeUntilElapsedMs ?: return false
        return elapsedMs in start until end
    }

    fun hasSnoozeExpired(elapsedMs: Long): Boolean {
        val start = snoozeStartedElapsedMs ?: return false
        val end = snoozeUntilElapsedMs ?: return false
        return elapsedMs >= end || elapsedMs < start
    }

    fun encode(): String = listOf(
        nightId.toString(),
        earlyShown.toString(),
        skipped.toString(),
        graceUsed.toString(),
        snoozeCount.toString(),
        snoozeStartedElapsedMs?.toString().orEmpty(),
        snoozeUntilElapsedMs?.toString().orEmpty(),
    ).joinToString("|")

    companion object {
        fun decodeOrNull(raw: String): NightReminderRecord? {
            if (raw.isBlank()) return null
            val parts = raw.split('|')
            if (parts.size != 7) return null
            return try {
                NightReminderRecord(
                    nightId = LocalDate.parse(parts[0]),
                    earlyShown = parts[1].toBooleanStrict(),
                    skipped = parts[2].toBooleanStrict(),
                    graceUsed = parts[3].toBooleanStrict(),
                    snoozeCount = parts[4].toInt().coerceAtLeast(0),
                    snoozeStartedElapsedMs = parts[5].takeIf { it.isNotEmpty() }?.toLong(),
                    snoozeUntilElapsedMs = parts[6].takeIf { it.isNotEmpty() }?.toLong(),
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

internal sealed interface NightContext {
    data class Idle(val nextWakeAt: LocalDateTime) : NightContext
    data class InEarlyWindow(
        val nightId: LocalDate,
        val minutesUntilBedtime: Int,
        val bedtimeAt: LocalDateTime,
    ) : NightContext

    data class InNightWindow(
        val nightId: LocalDate,
        val resetAt: LocalDateTime,
    ) : NightContext
}

internal object BedtimePolicy {

    fun resolveNightContext(
        now: LocalDateTime,
        bedtime: LocalTime,
        morningReset: LocalTime,
        earlyMinutes: Int,
    ): NightContext? {
        if (bedtime == morningReset) return null
        val time = now.toLocalTime()
        val window = LocalTimeWindow(bedtime, morningReset)
        if (time in window) {
            val nightId = if (bedtime > morningReset && time < morningReset) {
                now.toLocalDate().minusDays(1)
            } else {
                now.toLocalDate()
            }
            val resetDate = if (time < morningReset) {
                now.toLocalDate()
            } else {
                now.toLocalDate().plusDays(1)
            }
            return NightContext.InNightWindow(
                nightId = nightId,
                resetAt = LocalDateTime.of(resetDate, morningReset),
            )
        }

        val nextBedtimeDate = if (time < bedtime) now.toLocalDate() else now.toLocalDate().plusDays(1)
        val nextBedtimeAt = LocalDateTime.of(nextBedtimeDate, bedtime)
        val safeEarlyMinutes = earlyMinutes.coerceAtLeast(0)
        if (safeEarlyMinutes > 0) {
            val earlyStartAt = nextBedtimeAt.minusMinutes(safeEarlyMinutes.toLong())
            if (!now.isBefore(earlyStartAt) && now.isBefore(nextBedtimeAt)) {
                val remainingMs = Duration.between(now, nextBedtimeAt).toMillis().coerceAtLeast(1L)
                val minutesUntil = ((remainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                return NightContext.InEarlyWindow(
                    nightId = nextBedtimeDate,
                    minutesUntilBedtime = minutesUntil,
                    bedtimeAt = nextBedtimeAt,
                )
            }
            return NightContext.Idle(nextWakeAt = earlyStartAt)
        }
        return NightContext.Idle(nextWakeAt = nextBedtimeAt)
    }

    fun resolveModalKind(
        openedInsideNightWindow: Boolean,
        wasMonitoringBeforeBedtime: Boolean,
        record: NightReminderRecord,
        fromGraceCompletion: Boolean,
    ): BedtimeModalKind = when {
        fromGraceCompletion -> BedtimeModalKind.ChapterComplete
        record.snoozeCount >= 2 -> BedtimeModalKind.ExtendedTwice
        openedInsideNightWindow &&
            !wasMonitoringBeforeBedtime &&
            record.snoozeCount == 0 &&
            !record.graceUsed -> BedtimeModalKind.LateEntry
        else -> BedtimeModalKind.Standard
    }
}
// KMK <--
