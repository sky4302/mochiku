// KMK -->
package eu.kanade.presentation.more.profile

import tachiyomi.domain.history.model.MonthlyHistoryEntry
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

/** Reading-pattern styles derived purely from verifiable local reading history. */
enum class ReaderStyle(val badgeLabel: String) {
    WEEKEND_WARRIOR("WEEKEND WARRIOR"),
    BINGE_SPRINTER("BINGE SPRINTER"),
    DAILY_DEVOTEE("DAILY DEVOTEE"),
    EXPLORER("THE EXPLORER"),
    LOYALIST("THE LOYALIST"),
    BALANCED_READER("BALANCED READER"),
}

/** Privacy-safe reading style summary carried on recap snapshots and share projections. */
data class ReaderStyleResult(
    val style: ReaderStyle,
    val badgeLabel: String,
    val tagline: String,
    val activeDays: Int,
    val distinctSeries: Int,
    val weekendSharePct: Int,
) {
    val statsLine: String
        get() {
            val daysLabel = if (activeDays == 1) "1 active day" else "$activeDays active days"
            val seriesLabel = if (distinctSeries == 1) "1 series" else "$distinctSeries series"
            return "$daysLabel · $seriesLabel"
        }
}

/** Normalizes titles for grouping migrated or duplicate-source entries of the same series. */
internal fun normalizeSeriesKey(title: String, fallbackMangaId: Long): String {
    val normalized = title.trim().lowercase(Locale.ROOT).replace(WHITESPACE_REGEX, " ")
    return normalized.ifEmpty { "id:$fallbackMangaId" }
}

private val WHITESPACE_REGEX = Regex("\\s+")

/** Pure classifier separating how a reader reads from volume rank and clock-hour tempo. */
internal object ReaderStylePolicy {

    private const val MIN_CHAPTERS_FOR_STYLE = 5

    fun evaluate(
        entries: List<MonthlyHistoryEntry>,
        rangeMode: RecapRangeMode,
        now: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): ReaderStyleResult? {
        val totalChapters = entries.size
        if (totalChapters < MIN_CHAPTERS_FOR_STYLE) return null

        val distinctSeries = entries
            .map { normalizeSeriesKey(it.title, it.mangaId) }
            .distinct()
            .size
        val maxSeriesChapters = entries
            .groupingBy { normalizeSeriesKey(it.title, it.mangaId) }
            .eachCount()
            .values
            .maxOrNull()
            ?: 0
        val topSeriesShare = maxSeriesChapters.toFloat() / totalChapters.toFloat()

        val dated = entries
            .filter { it.readAtMs > 0L }
            .map { Instant.ofEpochMilli(it.readAtMs).atZone(zoneId).toLocalDate() }
        val activeDates = dated.toSet()
        val activeDays = activeDates.size
        val weekendDays = activeDates.count {
            it.dayOfWeek == DayOfWeek.SATURDAY || it.dayOfWeek == DayOfWeek.SUNDAY
        }
        val weekendChapters = dated.count {
            it.dayOfWeek == DayOfWeek.SATURDAY || it.dayOfWeek == DayOfWeek.SUNDAY
        }
        val weekendShare = if (dated.isNotEmpty()) weekendChapters.toFloat() / dated.size.toFloat() else 0f
        val weekendSharePct = (weekendShare * 100f).roundToInt().coerceIn(0, 100)

        val maxDayChapters = dated.groupingBy { it }.eachCount().values.maxOrNull() ?: 0
        val maxDayShare = if (dated.isNotEmpty()) maxDayChapters.toFloat() / dated.size.toFloat() else 0f

        val elapsedDays = (if (rangeMode == RecapRangeMode.YEAR) now.dayOfYear else now.dayOfMonth).coerceAtLeast(1)
        val dailyMinDays = if (rangeMode == RecapRangeMode.YEAR) {
            maxOf(60, (elapsedDays * 0.5).toInt())
        } else {
            maxOf(8, (elapsedDays * 0.5).toInt())
        }
        val explorerMinSeries = if (rangeMode == RecapRangeMode.YEAR) 25 else 8

        val style = when {
            weekendDays >= 2 && weekendShare >= 0.60f -> ReaderStyle.WEEKEND_WARRIOR
            maxDayChapters >= 20 && maxDayShare >= 0.40f -> ReaderStyle.BINGE_SPRINTER
            activeDays >= dailyMinDays && (activeDays.toFloat() / elapsedDays.toFloat()) >= 0.50f ->
                ReaderStyle.DAILY_DEVOTEE
            distinctSeries >= explorerMinSeries && topSeriesShare <= 0.35f -> ReaderStyle.EXPLORER
            totalChapters >= 10 && topSeriesShare >= 0.60f -> ReaderStyle.LOYALIST
            else -> ReaderStyle.BALANCED_READER
        }

        val tagline = when (style) {
            ReaderStyle.WEEKEND_WARRIOR -> "$weekendSharePct% of your reading lands on weekends."
            ReaderStyle.BINGE_SPRINTER -> "Peak day hit $maxDayChapters chapters in one burst."
            ReaderStyle.DAILY_DEVOTEE -> "Showed up on $activeDays days this period."
            ReaderStyle.EXPLORER -> "Sampled $distinctSeries different series this period."
            ReaderStyle.LOYALIST -> "Deep focus on your top favorite series."
            ReaderStyle.BALANCED_READER -> "A steady mix of series and reading days."
        }

        return ReaderStyleResult(
            style = style,
            badgeLabel = style.badgeLabel,
            tagline = tagline,
            activeDays = activeDays,
            distinctSeries = distinctSeries,
            weekendSharePct = weekendSharePct,
        )
    }
}
// KMK <--
