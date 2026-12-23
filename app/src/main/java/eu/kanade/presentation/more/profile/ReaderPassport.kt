package eu.kanade.presentation.more.profile

// KMK -->
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.history.model.MonthlyHistoryEntry
import tachiyomi.domain.history.model.StampState
import tachiyomi.domain.library.model.LibraryManga
import java.time.Clock
import java.time.LocalDate

data class ReadingFacts(
    val entries: List<MonthlyHistoryEntry>,
    val library: List<LibraryManga>,
    val lifetimeMs: Long,
)

fun interface PassportReadingSource {
    suspend fun read(startMs: Long, endExclusiveMs: Long): ReadingFacts
}

sealed interface PassportPage {
    val range: RecapRangeMode

    data class Loading(override val range: RecapRangeMode) : PassportPage
    data class Failed(override val range: RecapRangeMode) : PassportPage
    data class Ready(val snapshot: PassportSnapshot) : PassportPage {
        override val range = snapshot.data.rangeMode
    }
}

class ReaderPassport(
    private val scope: CoroutineScope,
    private val source: PassportReadingSource,
    private val profiles: MochikuProfileStore,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val stamps: Flow<List<StampState>> = flowOf(emptyList()),
) {
    private val current = MutableStateFlow<PassportPage>(PassportPage.Loading(RecapRangeMode.MONTH))
    val page = current.asStateFlow()
    private var loadingJob: Job? = null

    val profile = profiles.profile

    suspend fun saveProfile(draft: ProfileDraft) = profiles.save(draft)

    fun retry() = recap(current.value.range)

    fun recap(range: RecapRangeMode = RecapRangeMode.MONTH) {
        loadingJob?.cancel()
        current.value = PassportPage.Loading(range)
        loadingJob = scope.launch {
            val date = LocalDate.now(clock)
            val annual = range == RecapRangeMode.YEAR
            val start = if (annual) date.withDayOfYear(1) else date.withDayOfMonth(1)
            val end = if (annual) start.plusYears(1) else start.plusMonths(1)
            val data = try {
                withContext(dispatcher) {
                    val facts = source.read(
                        start.atStartOfDay(clock.zone).toInstant().toEpochMilli(),
                        end.atStartOfDay(clock.zone).toInstant().toEpochMilli(),
                    )
                    computeRecapStats(facts.entries, facts.library, facts.lifetimeMs, range, date, clock.zone)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ensureActive()
                current.value = PassportPage.Failed(range)
                return@launch
            }
            ensureActive()
            combine(profiles.profile, stamps) { profile, earned ->
                PassportSnapshot(profile, data, earned)
            }.collect { snapshot ->
                ensureActive()
                current.value = PassportPage.Ready(snapshot)
            }
        }
    }
}

enum class SharePrivacy { Visible, Hidden }

data class PassportBarcode(val payload: String, val label: String)

class PassportSnapshot internal constructor(
    val profile: ReaderProfile,
    val data: MochikuRecapData,
    stamps: List<StampState>,
) {
    val unlockedStamps = stamps.filter { it.isUnlocked }.toImmutableList()
    private val code = data.yearMonthCode
    val barcode = PassportBarcode(
        "MFY$code ${profile.cardNumber}",
        "MFY $code  ${profile.cardNumber.takeLast(8).chunked(4).joinToString(" ")}",
    )
    val receipt = PassportReceipt(
        username = profile.username,
        cardNumberSuffix = profile.cardNumber.takeLast(4),
        authors = data.topAuthorList,
        manga = data.topMangaList,
        chaptersRead = data.monthChaptersRead,
        durationFormatted = data.monthDurationFormatted,
        periodNoun = data.periodNoun,
        libraryCount = data.libraryCount,
    )

    fun share(privacy: SharePrivacy): PassportShare {
        val hidden = privacy == SharePrivacy.Hidden
        val reader = if (hidden) profile.copy(username = "Reader", photoPath = null, cardNumber = "••••••••••") else profile
        val series = if (hidden) {
            receipt.manga.mapIndexed { index, row ->
                row.copy(mangaId = 0, title = "Series ${index + 1}", author = null, cover = null)
            }.toImmutableList()
        } else {
            receipt.manga
        }
        return PassportShare(
            profile = reader,
            barcode = if (hidden) PassportBarcode("MKU-$code-MASKED", "MKU-$code-••••") else barcode,
            receipt = receipt.compact(reader, hidden, series),
            topFive = data.topFive.mapIndexed { index, entry -> entry.copy(stat = series[index]) }.toImmutableList(),
            monthLabel = data.periodLabel,
            unlockedStamps = unlockedStamps,
            rankProgress = data.rankProgress,
            rankLabel = data.rankProgress.rankLabel,
            favoriteWeekday = data.favoriteWeekday,
            peakRangeLabel = data.hourlyPeakRangeLabel,
            peakSharePct = data.peakSharePct,
            personaBadge = data.persona?.badgeLabel,
            readerStyle = data.readerStyle,
            hourlyBuckets = data.hourlyBuckets,
            hourlyPeakHours = data.hourlyPeakHours,
        )
    }
}

data class PassportReceipt(
    val username: String,
    val cardNumberSuffix: String,
    val authors: List<MochikuAuthorStat>,
    val manga: List<MochikuMangaStat>,
    val chaptersRead: Int,
    val durationFormatted: String,
    val periodNoun: String,
    val libraryCount: Int,
) {
    internal fun compact(reader: ReaderProfile, hidden: Boolean, series: List<MochikuMangaStat>) = copy(
        username = reader.username,
        cardNumberSuffix = reader.cardNumber.takeLast(4),
        authors = authors.take(4).mapIndexed { index, row ->
            if (hidden) row.copy(author = "Author ${index + 1}", topMangaTitle = null) else row
        }.toImmutableList(),
        manga = series.take(if (authors.isEmpty()) 8 else 5).toImmutableList(),
    )
}

// Share cards can only access the chosen projection, never the original snapshot.
class PassportShare internal constructor(
    val profile: ReaderProfile,
    val barcode: PassportBarcode,
    val receipt: PassportReceipt,
    val topFive: List<TopRankedEntry>,
    val monthLabel: String,
    val unlockedStamps: List<StampState>,
    val rankProgress: RankProgress,
    val rankLabel: String,
    val favoriteWeekday: String?,
    val peakRangeLabel: String?,
    val peakSharePct: Int,
    val personaBadge: String?,
    val readerStyle: ReaderStyleResult?,
    val hourlyBuckets: List<Long>,
    val hourlyPeakHours: Set<Int>,
)
// KMK <--
