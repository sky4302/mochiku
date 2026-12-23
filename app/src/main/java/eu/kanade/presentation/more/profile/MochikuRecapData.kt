package eu.kanade.presentation.more.profile

// KMK -->
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import tachiyomi.domain.history.model.MonthlyHistoryEntry
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.MangaCover
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private const val MAX_RECAP_ENTRIES = 10
private const val HOURS_IN_DAY = 24

enum class RecapRangeMode {
    MONTH,
    YEAR,
}

private data class HourlyTempoResult(
    val buckets: List<Long>,
    val peakHours: Set<Int>,
    val peakRangeLabel: String?,
)

enum class ReadingTimePersona(
    val badgeLabel: String,
    val tagline: String,
) {
    MIDNIGHT_READER("MIDNIGHT READER", "When everyone sleeps, your chapters begin."),
    DAWN_READER("DAWN READER", "Fresh pages before the day gets loud."),
    DAYLIGHT_BINGER("DAYLIGHT BINGER", "Turning panels between daylight hours."),
    NIGHTFALL_READER("NIGHTFALL READER", "Unwinding chapter after chapter after dark."),
}

data class TopRankedEntry(
    val rank: Int,
    val stat: MochikuMangaStat,
    val shareOfHero: Float,
)

private fun resolveReadingTimePersona(
    buckets: List<Long>,
    peakHours: Set<Int>,
): ReadingTimePersona? {
    val dominantHour = peakHours.maxByOrNull { hr -> buckets.getOrElse(hr) { 0L } } ?: return null
    return when (dominantHour) {
        23, in 0..4 -> ReadingTimePersona.MIDNIGHT_READER
        in 5..10 -> ReadingTimePersona.DAWN_READER
        in 11..16 -> ReadingTimePersona.DAYLIGHT_BINGER
        else -> ReadingTimePersona.NIGHTFALL_READER
    }
}

private fun computePeakSharePercent(
    buckets: List<Long>,
    peakHours: Set<Int>,
): Int {
    if (peakHours.isEmpty()) return 0
    val total = buckets.sumOf { it.coerceAtLeast(0L) }
    if (total <= 0L) return 0
    val peakSum = peakHours.sumOf { hr -> buckets.getOrElse(hr) { 0L }.coerceAtLeast(0L) }
    return ((peakSum.toDouble() / total.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
}

private fun buildTopFiveEntries(topMangaList: List<MochikuMangaStat>): List<TopRankedEntry> {
    val sliced = topMangaList.take(5)
    val hero = sliced.firstOrNull() ?: return emptyList()
    val useDurationRatio = hero.chaptersRead <= 0 && hero.durationMs > 0L
    val heroWeight = if (useDurationRatio) hero.durationMs.toFloat() else hero.chaptersRead.coerceAtLeast(1).toFloat()
    return sliced.mapIndexed { idx, stat ->
        val weight = if (useDurationRatio) stat.durationMs.toFloat() else stat.chaptersRead.toFloat()
        val ratio = (weight / heroWeight).coerceIn(0.08f, 1f)
        TopRankedEntry(
            rank = idx + 1,
            stat = stat,
            shareOfHero = if (idx == 0) 1f else ratio,
        )
    }
}

internal fun formatDurationMs(durationMs: Long, showSubMinuteLabel: Boolean = false): String {
    val safeMs = durationMs.coerceAtLeast(0L)
    val hours = safeMs / (1000L * 60L * 60L)
    val minutes = (safeMs / (1000L * 60L)) % 60L
    return when {
        hours > 0L -> "${hours}h ${minutes}m"
        minutes > 0L -> "${minutes}m"
        showSubMinuteLabel -> "< 1m"
        else -> "0m"
    }
}

data class MochikuMangaStat(
    val mangaId: Long,
    val title: String,
    val author: String?,
    val cover: MangaCover?,
    val chaptersRead: Int,
    val durationMs: Long,
) {
    val durationFormatted: String
        get() = formatDurationMs(durationMs, showSubMinuteLabel = true)

    val hoursFloat: Float
        get() = durationMs / (1000f * 60f * 60f)
}

data class MochikuAuthorStat(
    val author: String,
    val chaptersRead: Int,
    val durationMs: Long,
    val topMangaTitle: String?,
) {
    val durationFormatted: String
        get() = formatDurationMs(durationMs, showSubMinuteLabel = true)
}

data class MochikuRecapData(
    val date: LocalDate,
    val allTimeDurationFormatted: String,
    val allTimeDurationMs: Long,
    val monthDurationFormatted: String,
    val monthDurationMs: Long,
    val monthChaptersRead: Int,
    val allTimeChaptersRead: Int,
    val libraryCount: Int,
    val topMangaList: List<MochikuMangaStat>,
    val topAuthorList: List<MochikuAuthorStat>,
    val heroManga: MochikuMangaStat?,
    val topAuthor: String?,
    val topAuthorCount: Int,
    val favoriteWeekday: String?,
    val favoriteWeekdayMinutes: Long,
    val secondWeekdayMinutes: Long,
    val percentMoreThanSecondDay: Int?,
    val hasReadThisMonth: Boolean,
    val rangeMode: RecapRangeMode = RecapRangeMode.MONTH,
    val hourlyBuckets: List<Long> = List(HOURS_IN_DAY) { 0L },
    val hourlyPeakHours: Set<Int> = emptySet(),
    val hourlyPeakRangeLabel: String? = null,
    val gridSeedCandidates: List<MochikuMangaStat> = emptyList(),
    val readerStyle: ReaderStyleResult? = null,
) {
    val monthName = date.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    val year = date.year
    val yearMonthCode = if (isYearMode) year.toString() else YearMonth.from(date).toString()
    val periodLabel = if (isYearMode) "$year Annual" else "$monthName $year"
    val currentDay = if (isYearMode) date.dayOfYear else date.dayOfMonth
    val totalDays = if (isYearMode) date.lengthOfYear() else date.lengthOfMonth()
    val chapterTarget = if (isYearMode) 100 else 10
    val rankProgress = RankLadder.evaluate(rangeMode, monthChaptersRead, date)
    val coverGridTiles = buildCoverGridTiles(this).toImmutableList()
    val topFive = buildTopFiveEntries(topMangaList).toImmutableList()
    val persona = resolveReadingTimePersona(hourlyBuckets, hourlyPeakHours)
    val peakSharePct = computePeakSharePercent(hourlyBuckets, hourlyPeakHours)

    val isYearMode: Boolean
        get() = rangeMode == RecapRangeMode.YEAR

    val periodDisplayTitle: String
        get() = if (isYearMode) year.toString() else monthName

    val periodNoun: String
        get() = if (isYearMode) "year" else "month"
}

/** Computes 24-hour reading distribution and the highest-activity wrapping window from history entries. */
private fun computeHourlyTempo(
    entries: List<MonthlyHistoryEntry>,
    zoneId: ZoneId = ZoneId.systemDefault(),
): HourlyTempoResult {
    val hourlyDurationMs = LongArray(HOURS_IN_DAY)
    val hourlyCounts = LongArray(HOURS_IN_DAY)
    for (entry in entries) {
        if (entry.readAtMs <= 0L) continue
        val hour = Instant.ofEpochMilli(entry.readAtMs).atZone(zoneId).hour.coerceIn(0, HOURS_IN_DAY - 1)
        hourlyDurationMs[hour] += entry.readDurationMs.coerceAtLeast(0L)
        hourlyCounts[hour] += 1L
    }

    val weights = if (hourlyDurationMs.any { it > 0L }) {
        hourlyDurationMs.toList()
    } else {
        hourlyCounts.toList()
    }
    if (weights.all { it <= 0L }) {
        return HourlyTempoResult(
            buckets = weights,
            peakHours = emptySet(),
            peakRangeLabel = null,
        )
    }

    var bestStart = 0
    var bestWindowSum = -1L
    var bestStartWeight = -1L
    var bestWindowMax = -1L
    for (start in 0 until HOURS_IN_DAY) {
        val w0 = weights[start]
        val w1 = weights[(start + 1) % HOURS_IN_DAY]
        val w2 = weights[(start + 2) % HOURS_IN_DAY]
        val sum = w0 + w1 + w2
        val winMax = maxOf(w0, w1, w2)
        val isBetter = sum > bestWindowSum ||
            (sum == bestWindowSum && w0 > bestStartWeight) ||
            (sum == bestWindowSum && w0 == bestStartWeight && winMax > bestWindowMax)
        if (isBetter) {
            bestStart = start
            bestWindowSum = sum
            bestStartWeight = w0
            bestWindowMax = winMax
        }
    }

    val activeOffsets = (0..2).filter { offset -> weights[(bestStart + offset) % HOURS_IN_DAY] > 0L }
    val labelStart = (bestStart + activeOffsets.first()) % HOURS_IN_DAY
    val labelEnd = (bestStart + activeOffsets.last() + 1) % HOURS_IN_DAY
    val peakHours = activeOffsets.map { (bestStart + it) % HOURS_IN_DAY }.toSet()
    val peakRangeLabel = String.format(Locale.US, "%02d:00 - %02d:00", labelStart, labelEnd)

    return HourlyTempoResult(
        buckets = weights,
        peakHours = peakHours,
        peakRangeLabel = peakRangeLabel,
    )
}

/** Pure aggregator for monthly or annual recap statistics including 24-hour reading tempo. */
internal fun computeRecapStats(
    entries: List<MonthlyHistoryEntry>,
    libraryMangaList: List<LibraryManga>,
    allTimeDurationMs: Long,
    rangeMode: RecapRangeMode = RecapRangeMode.MONTH,
    now: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),

): MochikuRecapData {
    val libraryCount = libraryMangaList.size
    val allTimeChaptersRead = libraryMangaList.sumOf { it.readCount }.toInt()

    val monthDurationMs = entries.sumOf { it.readDurationMs.coerceAtLeast(0L) }
    val monthChaptersRead = entries.size

    val libraryMap = libraryMangaList.associateBy { it.id }
    val favoriteLibraryByTitle = libraryMangaList
        .filter { it.manga.favorite && it.manga.title.isNotBlank() }
        .groupBy { normalizeSeriesKey(it.manga.title, it.id) }
        .mapValues { (_, list) -> list.maxByOrNull { it.readCount }!! }

    data class MangaCandidate(
        val stat: MochikuMangaStat,
        val isDirectLibraryEntry: Boolean,
        val isFavorite: Boolean,
    )

    val rawMangaCandidates = entries.groupBy { it.mangaId }.map { (mangaId, histories) ->
        val first = histories.first()
        val directLibManga = libraryMap[mangaId]
        val resolvedTitle = directLibManga?.manga?.title?.takeIf { it.isNotBlank() }
            ?: first.title.ifBlank { "Manga #$mangaId" }
        val libManga = directLibManga
            ?: favoriteLibraryByTitle[normalizeSeriesKey(resolvedTitle, mangaId)]
        val coverSource = if (libManga != null && (directLibManga != null || !first.isFavorite || first.thumbnailUrl.isNullOrBlank())) {
            MangaCover(
                mangaId = libManga.manga.id,
                sourceId = libManga.manga.source,
                isMangaFavorite = libManga.manga.favorite,
                ogUrl = libManga.manga.thumbnailUrl ?: first.thumbnailUrl,
                lastModified = libManga.manga.coverLastModified,
            )
        } else {
            MangaCover(
                mangaId = first.mangaId,
                sourceId = first.sourceId,
                isMangaFavorite = first.isFavorite,
                ogUrl = first.thumbnailUrl,
                lastModified = first.coverLastModified,
            )
        }
        MangaCandidate(
            stat = MochikuMangaStat(
                mangaId = mangaId,
                title = resolvedTitle,
                author = libManga?.manga?.author?.takeIf { it.isNotBlank() }
                    ?: libManga?.manga?.artist?.takeIf { it.isNotBlank() }
                    ?: first.author?.takeIf { it.isNotBlank() }
                    ?: first.artist?.takeIf { it.isNotBlank() },
                cover = coverSource,
                chaptersRead = histories.size,
                durationMs = histories.sumOf { it.readDurationMs.coerceAtLeast(0L) },
            ),
            isDirectLibraryEntry = directLibManga != null,
            isFavorite = directLibManga?.manga?.favorite == true || first.isFavorite,
        )
    }

    // Consolidate duplicate/migrated same-title entries without double-counting chapters.
    val mangaById = rawMangaCandidates
        .groupBy { normalizeSeriesKey(it.stat.title, it.stat.mangaId) }
        .values
        .map { group ->
            val preferred = group.sortedWith(
                compareByDescending<MangaCandidate> { it.isDirectLibraryEntry }
                    .thenByDescending { it.isFavorite }
                    .thenByDescending { it.stat.chaptersRead }
                    .thenByDescending { it.stat.durationMs }
                    .thenByDescending { !it.stat.cover?.url.isNullOrBlank() },
            ).first()
            val bestCover = preferred.stat.cover?.takeIf { !it.url.isNullOrBlank() }
                ?: group.firstNotNullOfOrNull { it.stat.cover?.takeIf { c -> !c.url.isNullOrBlank() } }
                ?: preferred.stat.cover
            preferred.stat.copy(
                chaptersRead = group.maxOf { it.stat.chaptersRead },
                durationMs = group.maxOf { it.stat.durationMs },
                cover = bestCover,
            )
        }
        .sortedWith(
            compareByDescending<MochikuMangaStat> { it.chaptersRead }
                .thenByDescending { it.durationMs },
        )

    val topMangaList = mangaById.take(MAX_RECAP_ENTRIES)
    val heroManga = topMangaList.firstOrNull()
    val seenGridIds = topMangaList.map { it.mangaId }.toMutableSet()
    val libraryGridPadding = if (topMangaList.size >= 9) {
        emptyList()
    } else {
        libraryMangaList
            .asSequence()
            .filter { seenGridIds.add(it.manga.id) }
            .sortedWith(
                compareByDescending<LibraryManga> { it.readCount }
                    .thenByDescending { it.lastRead }
                    .thenBy { it.manga.id },
            )
            .take(9 - topMangaList.size)
            .map { lib ->
                MochikuMangaStat(
                    mangaId = lib.manga.id,
                    title = lib.manga.title.ifBlank { "Manga #${lib.manga.id}" },
                    author = lib.manga.author?.takeIf { it.isNotBlank() }
                        ?: lib.manga.artist?.takeIf { it.isNotBlank() },
                    cover = MangaCover(
                        mangaId = lib.manga.id,
                        sourceId = lib.manga.source,
                        isMangaFavorite = lib.manga.favorite,
                        ogUrl = lib.manga.thumbnailUrl,
                        lastModified = lib.manga.coverLastModified,
                    ),
                    chaptersRead = lib.readCount.toInt(),
                    durationMs = 0L,
                )
            }
            .toList()
    }
    val gridSeedCandidates = (topMangaList + libraryGridPadding).take(9)

    val topAuthorList = mangaById
        .filter { !it.author.isNullOrBlank() }
        .groupBy { it.author!! }
        .map { (authorName, seriesList) ->
            val topSeries = seriesList.maxByOrNull { it.chaptersRead }
            MochikuAuthorStat(
                author = authorName,
                chaptersRead = seriesList.sumOf { it.chaptersRead },
                durationMs = seriesList.sumOf { it.durationMs },
                topMangaTitle = topSeries?.title,
            )
        }
        .sortedWith(
            compareByDescending<MochikuAuthorStat> { it.chaptersRead }
                .thenByDescending { it.durationMs },
        )
        .take(MAX_RECAP_ENTRIES)

    val topAuthorEntry = topAuthorList.firstOrNull()

    val weekdayBuckets = entries
        .filter { it.readAtMs > 0L }
        .groupBy { entry ->
            Instant.ofEpochMilli(entry.readAtMs).atZone(zoneId).dayOfWeek
        }
        .map { (dayOfWeek, dayEntries) ->
            Triple(
                dayOfWeek,
                dayEntries.sumOf { it.readDurationMs.coerceAtLeast(0L) },
                dayEntries.size,
            )
        }
        .sortedWith(
            compareByDescending<Triple<java.time.DayOfWeek, Long, Int>> { it.second }
                .thenByDescending { it.third },
        )

    val topDay = weekdayBuckets.firstOrNull()
    val secondDay = weekdayBuckets.getOrNull(1)
    val topDayDurationMs = topDay?.second ?: 0L
    val secondDayDurationMs = secondDay?.second ?: 0L
    val percentMoreThanSecondDay = if (topDay != null && secondDay != null && secondDayDurationMs > 0L) {
        (((topDayDurationMs - secondDayDurationMs).toDouble() / secondDayDurationMs.toDouble()) * 100.0)
            .roundToInt()
            .coerceAtLeast(0)
    } else {
        null
    }

    val hourlyTempo = computeHourlyTempo(entries = entries, zoneId = zoneId)
    val readerStyle = ReaderStylePolicy.evaluate(
        entries = entries,
        rangeMode = rangeMode,
        now = now,
        zoneId = zoneId,
    )

    return MochikuRecapData(
        date = now,
        allTimeDurationFormatted = formatDurationMs(allTimeDurationMs),
        allTimeDurationMs = allTimeDurationMs,
        monthDurationFormatted = formatDurationMs(monthDurationMs),
        monthDurationMs = monthDurationMs,
        monthChaptersRead = monthChaptersRead,
        allTimeChaptersRead = allTimeChaptersRead,
        libraryCount = libraryCount,
        topMangaList = topMangaList.toImmutableList(),
        topAuthorList = topAuthorList.toImmutableList(),
        heroManga = heroManga,
        topAuthor = topAuthorEntry?.author,
        topAuthorCount = topAuthorEntry?.chaptersRead ?: 0,
        favoriteWeekday = topDay?.first?.getDisplayName(TextStyle.FULL, Locale.ENGLISH),
        favoriteWeekdayMinutes = topDayDurationMs / 60_000L,
        secondWeekdayMinutes = secondDayDurationMs / 60_000L,
        percentMoreThanSecondDay = percentMoreThanSecondDay,
        hasReadThisMonth = topMangaList.isNotEmpty(),
        rangeMode = rangeMode,
        hourlyBuckets = hourlyTempo.buckets.toImmutableList(),
        hourlyPeakHours = hourlyTempo.peakHours.toImmutableSet(),
        hourlyPeakRangeLabel = hourlyTempo.peakRangeLabel,
        gridSeedCandidates = gridSeedCandidates.toImmutableList(),
        readerStyle = readerStyle,
    )
}
// KMK <--
