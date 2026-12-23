package eu.kanade.presentation.more.profile

// KMK -->
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.history.model.MonthlyHistoryEntry
import tachiyomi.domain.history.model.PassportStamp
import tachiyomi.domain.history.model.StampState
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetCustomMangaInfo
import tachiyomi.domain.manga.model.CustomMangaInfo
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.repository.CustomMangaRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingletonFactory
import uy.kohesive.injekt.api.get
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class ReaderPassportTest {
    companion object {
        @JvmStatic
        @BeforeAll
        fun registerDomainTestFactories() {
            if (runCatching { Injekt.get<GetCustomMangaInfo>() }.isFailure) {
                Injekt.addSingletonFactory {
                    GetCustomMangaInfo(
                        object : CustomMangaRepository {
                            override fun get(mangaId: Long): CustomMangaInfo? = null
                            override fun set(mangaInfo: CustomMangaInfo) = Unit
                        },
                    )
                }
            }
        }
    }

    private val clock = Clock.fixed(Instant.parse("2026-12-31T16:01:00Z"), ZoneId.of("Asia/Kuala_Lumpur"))

    @Test
    fun `one local period drives the read and both barcode formats across new year`() = runTest {
        val passport = ReaderPassport(
            scope = backgroundScope,
            source = PassportReadingSource { start, end ->
                start shouldBe Instant.parse("2026-12-31T16:00:00Z").toEpochMilli()
                end shouldBe Instant.parse("2027-01-31T16:00:00Z").toEpochMilli()
                ReadingFacts(emptyList(), emptyList(), 0)
            },
            profiles = MochikuProfileStore(InMemoryPreferenceStore(), clock, MemoryPhotos()),
            clock = clock,
            dispatcher = StandardTestDispatcher(testScheduler),
        )
        passport.recap()
        runCurrent()
        val snapshot = (passport.page.value as PassportPage.Ready).snapshot
        snapshot.data.monthName shouldBe "January"
        snapshot.barcode.payload shouldBe "MFY2027-01 ${snapshot.profile.cardNumber}"
        snapshot.share(SharePrivacy.Hidden).barcode.payload shouldBe "MKU-2027-01-MASKED"
    }

    @Test
    fun `switching periods clears stale figures and failed year retries as real empty history`() = runTest {
        val slow = CompletableDeferred<ReadingFacts>()
        var unavailable = false
        val passport = ReaderPassport(
            backgroundScope,
            PassportReadingSource { _, end ->
                if (end < Instant.parse("2027-06-01T00:00:00Z").toEpochMilli()) {
                    slow.await()
                } else {
                    if (unavailable) throw IOException("offline")
                    ReadingFacts(emptyList(), emptyList(), 0)
                }
            },
            MochikuProfileStore(InMemoryPreferenceStore(), clock, MemoryPhotos()),
            clock,
            StandardTestDispatcher(testScheduler),
        )
        passport.recap()
        runCurrent()
        passport.recap(RecapRangeMode.YEAR)
        runCurrent()
        val year = passport.ready()
        year.barcode.payload shouldBe "MFY2027 ${year.profile.cardNumber}"
        year.data.monthChaptersRead shouldBe 0
        slow.complete(ReadingFacts(emptyList(), emptyList(), 30_000))
        runCurrent()
        passport.ready() shouldBe year
        unavailable = true
        passport.retry()
        passport.page.value shouldBe PassportPage.Loading(RecapRangeMode.YEAR)
        runCurrent()
        passport.page.value shouldBe PassportPage.Failed(RecapRangeMode.YEAR)
        unavailable = false
        passport.retry()
        runCurrent()
        passport.ready().data.isYearMode shouldBe true
    }

    private fun ReaderPassport.ready() = (page.value as PassportPage.Ready).snapshot

    @Test
    fun `draft cancellation and failed avatar copy preserve identity and later saves survive reopening`() = runTest {
        val preferences = SavedPreferences()
        val photos = MemoryPhotos()
        val store = MochikuProfileStore(preferences, clock, photos)
        val original = store.profile.value
        original.joinedDate shouldBe "1 Jan 2027"
        original.cardNumber.length shouldBe 11
        val draft = original.edit().rename("  Mika  ").setPhoto("content://portrait")
        store.profile.value shouldBe original
        store.save(draft) shouldBe true
        val saved = store.profile.value
        saved.username shouldBe "Mika"
        saved.photoPath shouldBe "portrait.jpg"
        saved.edit().setPhoto(null)
        store.profile.value shouldBe saved
        store.save(saved.edit().rename("Lost").setPhoto("content://bad")) shouldBe false
        val reopened = MochikuProfileStore(preferences, clock, photos)
        reopened.profile.value shouldBe saved
        reopened.save(saved.edit().rename("  ").setPhoto(null)) shouldBe true
        reopened.profile.value shouldBe original
    }

    private class SavedPreferences : PreferenceStore by InMemoryPreferenceStore() {
        private val values = mutableMapOf<String, Preference<String>>()
        override fun getString(key: String, defaultValue: String) =
            values.getOrPut(key) { InMemoryPreferenceStore.InMemoryPreference(key, null, defaultValue) }
    }

    private class MemoryPhotos : ProfilePhotos {
        private val paths = mutableSetOf<String>()
        override fun exists(path: String) = path in paths
        override suspend fun copy(source: String): String? {
            if (source != "content://portrait") return null
            return "portrait.jpg".also { paths.add(it) }
        }
        override fun delete(path: String) {
            paths.remove(path)
        }
    }

    @Test
    fun `Story and all six cards share one reading while edits and privacy change only the projection`() = runTest {
        val profiles = MochikuProfileStore(SavedPreferences(), clock, MemoryPhotos())
        profiles.save(profiles.profile.value.edit().rename("Mika").setPhoto("content://portrait"))
        val stamps = MutableStateFlow<List<StampState>>(emptyList())
        var available = true
        val passport = ReaderPassport(
            backgroundScope,
            PassportReadingSource { start, _ ->
                if (!available) throw IOException("closed")
                val entries = (1L..6L).flatMap { id ->
                    List(if (id == 1L) 15 else 1) {
                        MonthlyHistoryEntry(id, "Private $id", "AuthorName $id", null, "image", 1, false, 0, start, 60_000)
                    }
                }
                ReadingFacts(entries, emptyList(), 1_200_000)
            },
            profiles,
            clock,
            StandardTestDispatcher(testScheduler),
            stamps,
        )
        passport.recap()
        runCurrent()
        available = false
        val snapshot = passport.ready()
        passport.saveProfile(passport.profile.value.edit().rename("New"))
        stamps.value = listOf(StampState(PassportStamp.FIRST_PAGE, 1, 1, unlockedAt = 1L, isSeen = true))
        runCurrent()
        passport.ready().profile.username shouldBe "New"
        passport.ready().unlockedStamps.size shouldBe 1
        snapshot.unlockedStamps.size shouldBe 0
        val visible = snapshot.share(SharePrivacy.Visible)
        val hidden = snapshot.share(SharePrivacy.Hidden)
        visible.profile.username shouldBe "Mika"
        visible.barcode shouldBe snapshot.barcode
        visible.rankLabel shouldBe "D-RANK · EXPLORER"
        visible.rankProgress.tier shouldBe RankTier.D
        visible.rankProgress.chaptersRead shouldBe 20
        visible.topFive shouldBe snapshot.data.topFive
        hidden.rankLabel shouldBe "D-RANK · EXPLORER"
        hidden.rankProgress.tier shouldBe RankTier.D
        hidden.rankProgress.chaptersRead shouldBe 20
        hidden.topFive.map { it.shareOfHero } shouldBe listOf(1f, .08f, .08f, .08f, .08f)
        snapshot.receipt.manga.size shouldBe 6
        visible.receipt.authors.size shouldBe 4
        visible.receipt.manga.size shouldBe 5
        hidden.receipt.chaptersRead shouldBe 20
        hidden.receipt.cardNumberSuffix shouldBe "••••"
        hidden.profile.photoPath shouldBe null
        hidden.profile.username shouldBe "Reader"
        hidden.profile.cardNumber shouldBe "••••••••••"
        hidden.barcode.label shouldBe "MKU-2027-01-••••"
        hidden.topFive.first().stat.title shouldBe "Series 1"
        hidden.receipt.manga.all { it.cover == null && it.author == null } shouldBe true
        hidden.receipt.authors.first().author shouldBe "Author 1"
        hidden.receipt.authors.first().topMangaTitle shouldBe null
        snapshot.share(SharePrivacy.Visible).receipt.manga.first().title shouldBe "Private 1"
    }

    private fun TestScope.loadReading(
        entries: List<MonthlyHistoryEntry>,
        allTimeDurationMs: Long = 0,
        rangeMode: RecapRangeMode = RecapRangeMode.MONTH,
    ) = loadSnapshot(entries, allTimeDurationMs, rangeMode).data

    private fun TestScope.loadSnapshot(
        entries: List<MonthlyHistoryEntry>,
        allTimeDurationMs: Long = 0,
        rangeMode: RecapRangeMode = RecapRangeMode.MONTH,
        library: List<LibraryManga> = emptyList(),
    ): PassportSnapshot {
        val fixed = Clock.fixed(Instant.parse("2026-11-20T00:00:00Z"), utc)
        val passport = ReaderPassport(
            backgroundScope,
            PassportReadingSource { start, end ->
                ReadingFacts(entries.filter { it.readAtMs >= start && it.readAtMs < end }, library, allTimeDurationMs)
            },
            MochikuProfileStore(SavedPreferences(), fixed, MemoryPhotos()),
            fixed,
            StandardTestDispatcher(testScheduler),
        )
        passport.recap(rangeMode)
        runCurrent()
        return passport.ready()
    }

    private val utc = ZoneOffset.UTC

    private fun epochMs(year: Int, month: Int, day: Int, hour: Int = 12): Long {
        return ZonedDateTime.of(year, month, day, hour, 0, 0, 0, utc).toInstant().toEpochMilli()
    }

    private fun entry(
        mangaId: Long,
        title: String,
        author: String?,
        readAtMs: Long,
        durationMinutes: Long,
    ): MonthlyHistoryEntry {
        return MonthlyHistoryEntry(
            mangaId = mangaId,
            title = title,
            author = author,
            artist = null,
            thumbnailUrl = null,
            sourceId = 1L,
            isFavorite = false,
            coverLastModified = 0L,
            readAtMs = readAtMs,
            readDurationMs = durationMinutes * 60_000L,
        )
    }

    @Test
    fun `aggregates multiple chapters per manga, authors, and favorite weekday comparison`() = runTest {
        // 2026-11-14 is Saturday, 2026-11-13 is Friday
        val satMs = epochMs(2026, 11, 14, 21)
        val friMs = epochMs(2026, 11, 13, 20)

        val entries = listOf(
            entry(1L, "Kagurabachi", "Takeru Hokazono", satMs, 30L),
            entry(1L, "Kagurabachi", "Takeru Hokazono", satMs + 1000L, 30L),
            entry(1L, "Kagurabachi", "Takeru Hokazono", satMs + 2000L, 30L),
            entry(1L, "Kagurabachi", "Takeru Hokazono", satMs + 3000L, 30L),
            entry(2L, "Sakamoto Days", "Yuto Suzuki", friMs, 40L),
            entry(2L, "Sakamoto Days", "Yuto Suzuki", friMs + 1000L, 40L),
        )

        val recap = loadReading(
            entries = entries,
            allTimeDurationMs = 300L * 60_000L,
        )

        recap.hasReadThisMonth shouldBe true
        recap.monthName shouldBe "November"
        recap.monthChaptersRead shouldBe 6
        recap.monthDurationFormatted shouldBe "3h 20m"
        recap.allTimeDurationFormatted shouldBe "5h 0m"

        recap.heroManga?.title shouldBe "Kagurabachi"
        recap.heroManga?.chaptersRead shouldBe 4
        recap.heroManga?.durationFormatted shouldBe "2h 0m"

        recap.topAuthor shouldBe "Takeru Hokazono"
        recap.topAuthorCount shouldBe 4
        recap.topAuthorList shouldHaveSize 2

        // Saturday = 120 min vs Friday = 80 min -> 50% more than 2nd
        recap.favoriteWeekday shouldBe "Saturday"
        recap.favoriteWeekdayMinutes shouldBe 120L
        recap.secondWeekdayMinutes shouldBe 80L
        recap.percentMoreThanSecondDay shouldBe 50
    }

    @Test
    fun `caps top manga and authors at 10 and preserves long CJK titles`() = runTest {
        val satMs = epochMs(2026, 11, 14, 15)
        val longJapaneseTitle = "とても長い日本語の漫画タイトルで省略記号が正しく機能するか確認するシリーズ"

        val entries = (1L..12L).flatMap { id ->
            val count = (13 - id).toInt()
            val title = if (id == 1L) longJapaneseTitle else "Series $id"
            List(count) {
                entry(id, title, "Author $id", satMs, 10L)
            }
        }

        val recap = loadReading(
            entries = entries,
            allTimeDurationMs = 0L,
        )

        recap.topMangaList shouldHaveSize 10
        recap.topAuthorList shouldHaveSize 10
        recap.heroManga?.title shouldBe longJapaneseTitle
        recap.heroManga?.chaptersRead shouldBe 12
        // Single active weekday -> percentMoreThanSecondDay is null
        recap.favoriteWeekday shouldBe "Saturday"
        recap.percentMoreThanSecondDay shouldBe null
    }

    @Test
    fun `empty monthly entries produce clean empty defaults`() = runTest {
        val recap = loadReading(
            entries = emptyList(),
            allTimeDurationMs = 45L * 60_000L,
        )

        recap.hasReadThisMonth shouldBe false
        recap.monthChaptersRead shouldBe 0
        recap.monthDurationFormatted shouldBe "0m"
        recap.allTimeDurationFormatted shouldBe "45m"
        recap.topMangaList shouldHaveSize 0
        recap.topAuthorList shouldHaveSize 0
        recap.heroManga shouldBe null
        recap.persona shouldBe null
        recap.topAuthor shouldBe null
        recap.favoriteWeekday shouldBe null
        recap.percentMoreThanSecondDay shouldBe null
        recap.coverGridTiles shouldHaveSize 0
        recap.topFive shouldHaveSize 0
    }

    @Test
    fun `cover grid fills all 12 tiles and keeps hero exclusive when multiple series exist`() = runTest {
        val satMs = epochMs(2026, 11, 14, 15)
        val entries = (1L..10L).flatMap { id ->
            val count = (11 - id).toInt()
            List(count) { entry(id, "Series $id", "Author $id", satMs, 10L) }
        }
        val recap = loadReading(
            entries = entries,
            allTimeDurationMs = 0L,
        )

        val gridTiles = recap.coverGridTiles
        gridTiles shouldHaveSize 12
        gridTiles[4].mangaId shouldBe 1L
        gridTiles.filterIndexed { index, _ -> index != 4 }.none { it.mangaId == 1L } shouldBe true
    }

    @Test
    fun `cover grid and top five fall back cleanly when only one series was read`() = runTest {
        val satMs = epochMs(2026, 11, 14, 15)
        val entries = listOf(entry(9L, "Solo Series", "Solo Author", satMs, 25L))
        val recap = loadReading(
            entries = entries,
            allTimeDurationMs = 0L,
        )

        val gridTiles = recap.coverGridTiles
        gridTiles shouldHaveSize 12
        gridTiles.all { it.mangaId == 9L } shouldBe true

        val topFive = recap.topFive
        topFive shouldHaveSize 1
        topFive[0].rank shouldBe 1
        topFive[0].shareOfHero shouldBe 1f
    }

    @Test
    fun `reading persona, peak share, and top five ranking map accurately`() = runTest {
        val reads = listOf(
            entry(1, "A", null, epochMs(2026, 11, 5, 22), 20),
            entry(1, "A", null, epochMs(2026, 11, 5, 23), 50),
            entry(1, "A", null, epochMs(2026, 11, 6, 0), 30),
            entry(2, "B", null, epochMs(2026, 11, 7, 12), 60),
            entry(2, "B", null, epochMs(2026, 11, 7, 16), 40),
        )
        val data = loadReading(reads)
        data.persona shouldBe ReadingTimePersona.MIDNIGHT_READER
        data.peakSharePct shouldBe 50
        val ranked = loadReading(
            (1L..7L).flatMap { id ->
                List((20 - id * 2).toInt()) { entry(id, "Series $id", null, epochMs(2026, 11, 14), 1) }
            },
        ).topFive
        ranked.map { it.rank } shouldBe listOf(1, 2, 3, 4, 5)
        ranked.first().shareOfHero shouldBe 1f
        ranked.last().shareOfHero shouldBe 0.5555556f
    }

    @Test
    fun `year mode sets annual period metadata and aggregates multi-month entries`() = runTest {
        val janMs = epochMs(2026, 1, 10, 14)
        val novMs = epochMs(2026, 11, 20, 15)
        val entries = listOf(
            entry(1L, "Series A", "Author A", janMs, 30L),
            entry(2L, "Series B", "Author B", novMs, 45L),
        )

        val recap = loadReading(
            entries = entries,
            allTimeDurationMs = 90L * 60_000L,
            rangeMode = RecapRangeMode.YEAR,
        )

        recap.isYearMode shouldBe true
        recap.periodDisplayTitle shouldBe "2026"
        recap.periodNoun shouldBe "year"
        recap.monthChaptersRead shouldBe 2
        recap.monthDurationFormatted shouldBe "1h 15m"
    }

    @Test
    fun `hourly tempo detects midnight wrapping peak and falls back cleanly on zero durations`() = runTest {
        val entries = listOf(
            entry(1L, "Series A", null, epochMs(2026, 11, 14, 22), 20L),
            entry(1L, "Series A", null, epochMs(2026, 11, 14, 23), 50L),
            entry(1L, "Series A", null, epochMs(2026, 11, 15, 0), 30L),
            entry(2L, "Series B", null, epochMs(2026, 11, 15, 9), 15L),
        )
        val tempo = loadReading(entries)
        tempo.hourlyBuckets shouldHaveSize 24
        tempo.hourlyPeakHours shouldBe setOf(22, 23, 0)
        tempo.hourlyPeakRangeLabel shouldBe "22:00 - 01:00"

        val zeroDurationEntries = listOf(
            entry(1L, "Series A", null, epochMs(2026, 11, 14, 14), 0L),
            entry(1L, "Series A", null, epochMs(2026, 11, 14, 14) + 1000L, 0L),
        )
        val countFallbackTempo = loadReading(zeroDurationEntries)
        countFallbackTempo.hourlyBuckets[14] shouldBe 2L
        countFallbackTempo.hourlyPeakHours shouldBe setOf(14)
        countFallbackTempo.hourlyPeakRangeLabel shouldBe "14:00 - 15:00"

        val emptyTempo = loadReading(emptyList())
        emptyTempo.hourlyBuckets.all { it == 0L } shouldBe true
        emptyTempo.hourlyPeakHours shouldBe emptySet()
        emptyTempo.hourlyPeakRangeLabel shouldBe null
    }

    @Test
    fun `rank thresholds stay independent of recap targets and compact receipts allow eight titles without authors`() = runTest {
        val entries = List(25) { idx -> entry(idx.toLong(), "Title $idx", null, epochMs(2026, 11, 14), 1) }
        loadReading(entries.take(0)).rankProgress.tier shouldBe RankTier.UNRANKED
        loadReading(entries.take(9)).rankProgress.tier shouldBe RankTier.E
        loadReading(entries.take(10)).rankProgress.tier shouldBe RankTier.D
        loadReading(entries.take(24)).rankProgress.tier shouldBe RankTier.D
        loadReading(entries.take(25)).rankProgress.tier shouldBe RankTier.C

        // Same 25 chapters in Year mode is E-Rank while annual recap target stays 100
        val full = loadReading(entries, rangeMode = RecapRangeMode.YEAR)
        full.rankProgress.tier shouldBe RankTier.E
        full.rankProgress.title shouldBe "New Adventurer"
        full.chapterTarget shouldBe 100
        full.currentDay shouldBe 324
        full.totalDays shouldBe 365

        val month = loadSnapshot(entries)
        month.data.rankProgress.tier shouldBe RankTier.C
        month.data.chapterTarget shouldBe 10
        month.data.currentDay shouldBe 20
        month.data.totalDays shouldBe 30
        month.share(SharePrivacy.Visible).receipt.manga.size shouldBe 8
    }

    @Test
    fun `period switching, history deletion, reread movement, and leap year keep rank progress accurate`() = runTest {
        // 2024 is a leap year (Feb has 29 days, year has 366 days)
        val leapClock = Clock.fixed(Instant.parse("2024-02-29T12:00:00Z"), utc)
        var entries = List(30) { idx ->
            entry(idx.toLong(), "Series $idx", null, Instant.parse("2024-02-15T12:00:00Z").toEpochMilli(), 1)
        }
        val passport = ReaderPassport(
            backgroundScope,
            PassportReadingSource { start, end ->
                ReadingFacts(entries.filter { it.readAtMs >= start && it.readAtMs < end }, emptyList(), 0)
            },
            MochikuProfileStore(SavedPreferences(), leapClock, MemoryPhotos()),
            leapClock,
            StandardTestDispatcher(testScheduler),
        )

        passport.recap(RecapRangeMode.MONTH)
        runCurrent()
        val febSnapshot = passport.ready()
        febSnapshot.data.totalDays shouldBe 29
        febSnapshot.data.rankProgress.tier shouldBe RankTier.C
        febSnapshot.data.rankProgress.idBadgeText shouldBe "C · FEB 2024"

        // Switching to YEAR updates rank to E (30 < 100), without altering the held Feb snapshot
        passport.recap(RecapRangeMode.YEAR)
        runCurrent()
        val yearSnapshot = passport.ready()
        yearSnapshot.data.totalDays shouldBe 366
        yearSnapshot.data.rankProgress.tier shouldBe RankTier.E
        febSnapshot.data.rankProgress.tier shouldBe RankTier.C

        // History deletion removes 25 chapters -> Month drops from C (30) to E (5)
        entries = entries.take(5)
        passport.recap(RecapRangeMode.MONTH)
        runCurrent()
        passport.ready().data.rankProgress.tier shouldBe RankTier.E

        // Rereading chapters moves timestamps out of Feb 2024 into Mar 2024 -> Feb becomes Unranked
        val marMs = Instant.parse("2024-03-02T12:00:00Z").toEpochMilli()
        entries = entries.map { it.copy(readAtMs = marMs) }
        passport.recap(RecapRangeMode.MONTH)
        runCurrent()
        passport.ready().data.rankProgress.tier shouldBe RankTier.UNRANKED
    }

    @Test
    fun `the grid follows read titles with distinct library entries`() = runTest {
        val entries = listOf(
            MonthlyHistoryEntry(
                mangaId = 1L,
                title = "Read One",
                author = "Auth 1",
                artist = null,
                thumbnailUrl = null,
                sourceId = 1L,
                isFavorite = false,
                coverLastModified = 0L,
                readAtMs = epochMs(2026, 11, 14),
                readDurationMs = 60_000L,
            ),
        )
        val library = (1L..11L).map { id ->
            LibraryManga(
                manga = Manga.create().copy(
                    id = id,
                    source = 1L,
                    ogTitle = "Library $id",
                ),
                categories = listOf(0L),
                totalChapters = 20L,
                readCount = id,
                bookmarkCount = 0L,
                bookmarkReadCount = 0L,
                chapterFlags = 0L,
                latestUpload = 0L,
                chapterFetchedAt = 0L,
                lastRead = id * 10L,
            )
        }

        val recap = loadSnapshot(entries, 60_000L, library = library).data

        recap.gridSeedCandidates shouldHaveSize 9
        recap.gridSeedCandidates.first().mangaId shouldBe 1L
        recap.gridSeedCandidates.map { it.mangaId }.distinct() shouldHaveSize 9
        // Highest unread/read library items padded after id 1 (11 down to 4)
        recap.gridSeedCandidates[1].mangaId shouldBe 11L
    }

    @Test
    fun `returning to More rereads the month but leaves an open Story unchanged`() = runTest {
        var entries = emptyList<MonthlyHistoryEntry>()
        val passport = ReaderPassport(
            backgroundScope,
            PassportReadingSource { _, _ -> ReadingFacts(entries, emptyList(), 0) },
            MochikuProfileStore(SavedPreferences(), clock, MemoryPhotos()),
            clock,
            StandardTestDispatcher(testScheduler),
        )
        passport.recap()
        runCurrent()
        val story = passport.ready()
        entries = listOf(entry(1, "New read", null, clock.millis(), 1))
        passport.recap()
        runCurrent()
        passport.ready().data.monthChaptersRead shouldBe 1
        story.share(SharePrivacy.Visible).receipt.chaptersRead shouldBe 0
    }

    @Test
    fun `top five deduplicates same-title entries preferring favorite cover while keeping total chapter count`() = runTest {
        val favLibrary = listOf(
            LibraryManga(
                manga = Manga.create().copy(
                    id = 20L,
                    source = 2L,
                    ogTitle = "Judge Lee Han Young",
                    favorite = true,
                    ogThumbnailUrl = "https://alive.example/cover.jpg",
                ),
                categories = listOf(0L),
                totalChapters = 200L,
                readCount = 188L,
                bookmarkCount = 0L,
                bookmarkReadCount = 0L,
                chapterFlags = 0L,
                latestUpload = 0L,
                chapterFetchedAt = 0L,
                lastRead = 100L,
            ),
        )
        val entries = List(5) {
            entry(10L, "  Judge Lee Han Young ", null, epochMs(2026, 11, 14), 1)
        } + List(5) {
            entry(20L, "Judge Lee Han Young", null, epochMs(2026, 11, 15), 1)
        } + List(3) {
            entry(30L, "Other Series", null, epochMs(2026, 11, 16), 1)
        }

        val snapshot = loadSnapshot(entries, library = favLibrary)
        // Total chapter count stays raw history count (5 + 5 + 3 = 13)
        snapshot.data.monthChaptersRead shouldBe 13
        // Top 5 collapses the two same-title copies into 1 row, using the favorite copy & max count (5)
        snapshot.data.topFive.map { it.stat.title } shouldBe listOf("Judge Lee Han Young", "Other Series")
        snapshot.data.topFive.first().stat.mangaId shouldBe 20L
        snapshot.data.topFive.first().stat.chaptersRead shouldBe 5
        snapshot.data.topFive.first().stat.cover?.url shouldBe "https://alive.example/cover.jpg"
        snapshot.data.topFive.first().stat.cover?.isMangaFavorite shouldBe true

        // Hidden share preserves readerStyle & shortRankLabel without leaking titles
        val hidden = snapshot.share(SharePrivacy.Hidden)
        hidden.rankProgress.shortRankLabel shouldBe "D-RANK"
        hidden.readerStyle?.style shouldBe snapshot.data.readerStyle?.style
        hidden.topFive.map { it.stat.title } shouldBe listOf("Series 1", "Series 2")
    }
}
// KMK <--
