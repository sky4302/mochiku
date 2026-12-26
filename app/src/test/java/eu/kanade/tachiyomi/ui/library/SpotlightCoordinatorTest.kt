package eu.kanade.tachiyomi.ui.library

import android.util.Log
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.library.service.LibraryPreferences.LibrarySpotlightFeedType
import tachiyomi.domain.library.service.LibraryPreferences.LibrarySpotlightMode
import tachiyomi.domain.manga.interactor.GetCustomMangaInfo
import tachiyomi.domain.manga.model.CustomMangaInfo
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.repository.CustomMangaRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingletonFactory
import uy.kohesive.injekt.api.get

@OptIn(ExperimentalCoroutinesApi::class)
class SpotlightCoordinatorTest {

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

    @BeforeEach
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.getStackTraceString(any()) } returns ""
        every { Log.println(any(), any(), any()) } returns 0
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(Log::class)
    }

    @Test
    fun `offline library picks rank recent unread items, respect mood override, and error when caught up`() =
        runTest(UnconfinedTestDispatcher()) {
            val dayMs = 24L * 60L * 60L * 1000L
            val initialNowMs = 1_796_140_000_000L
            val h = createHarness(
                initialFavorites = listOf(
                    libraryEntry(1L, "Old Action", listOf("Action"), readCount = 200L, totalChapters = 200L, lastRead = initialNowMs - 180L * dayMs),
                    libraryEntry(2L, "Recent Romance", listOf("Regression", "Romance"), readCount = 3L, totalChapters = 20L, lastRead = initialNowMs - 1L * dayMs),
                    libraryEntry(3L, "Mid Slice", listOf("Romance", "  ", " action "), readCount = 2L, totalChapters = 30L, lastRead = initialNowMs - 14L * dayMs),
                    libraryEntry(4L, "Sci-Fi Hidden Gem", listOf("Sci-Fi", "Action"), readCount = 0L, totalChapters = 10L),
                ),
                nowMs = initialNowMs,
                epochDay = 20261201L,
            )

            h.coordinator.state.value.uiState shouldBe LibrarySpotlightUiState.Hidden

            h.coordinator.dispatch(SpotlightAction.Settings.SetMode(LibrarySpotlightMode.LIBRARY_PICKS))

            val autoState = h.coordinator.state.value
            autoState.availableTasteGenres shouldContainExactly listOf("Romance", "Action", "Regression", "Sci-Fi")
            val autoData = autoState.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Ready>().data
            autoData.matchedGenre shouldBe "Romance"
            autoData.shelfTitle shouldBe "Unread Picks in Library"
            autoData.heroes.none { it.manga.id == 1L } shouldBe true

            h.coordinator.dispatch(SpotlightAction.SetMoodGenre("Sci-Fi"))
            val moodData = h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Ready>().data
            moodData.matchedGenre shouldBe "Sci-Fi"
            moodData.shelfTitle shouldBe "Unread Picks · Sci-Fi"
            moodData.heroes.first().manga.id shouldBe 4L

            h.epochDay += 1L
            h.coordinator.dispatch(SpotlightAction.Refresh)
            val refreshedData = h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Ready>().data
            refreshedData.heroes.first().manga.id shouldBe 4L

            h.libraryPort.setFavorites(
                listOf(libraryEntry(1L, "All Read", listOf("Action"), readCount = 10L, totalChapters = 10L)),
            )
            val errorState = h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Error>()
            errorState.sourceName shouldBe "Your Library"
        }

    @Test
    fun `extension spotlight matches exact before partial genre filters and falls back to popular`() =
        runTest(UnconfinedTestDispatcher()) {
            val triAction = TestTriState("Action")
            val triDrama = TestTriState("Drama")
            val sort = TestSort("Sort By", arrayOf("Latest", "Most Popular", "Title"))
            val partialSource = FakeSpotlightSource(
                id = 101L,
                name = "ExactPreferred",
                filtersProvider = { FilterList(TestGroup("Genres", listOf(triDrama, TestCheckBox("Action & Adventure"), triAction)), sort) },
            )
            val smallSearchSource = FakeSpotlightSource(
                id = 102L,
                name = "SmallSearch",
                searchResultCount = 2,
                filtersProvider = { FilterList(TestCheckBox("Fantasy")) },
            )
            val nonGenreSelect = TestSelect("Language", arrayOf("All", "Fantasy"))
            val nonGenreSource = FakeSpotlightSource(
                id = 103L,
                name = "NonGenreSelect",
                filtersProvider = { FilterList(nonGenreSelect) },
            )

            val h = createHarness(
                sources = listOf(partialSource, smallSearchSource, nonGenreSource),
                initialFavorites = listOf(libraryEntry(1L, "Fav", listOf("Fantasy", "Action"), readCount = 10L, totalChapters = 20L)),
            )

            h.coordinator.dispatch(SpotlightAction.Settings.SelectSource(101L))
            val firstReady = h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Ready>().data
            firstReady.matchedGenre shouldBe "Action"
            triAction.state shouldBe Filter.TriState.STATE_INCLUDE
            triDrama.state shouldBe Filter.TriState.STATE_IGNORE
            sort.state shouldBe Filter.Sort.Selection(index = 1, ascending = false)
            partialSource.searchCalls shouldBe 1

            h.coordinator.dispatch(SpotlightAction.Settings.SelectSource(102L))
            val fallbackReady = h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Ready>().data
            fallbackReady.matchedGenre shouldBe null
            fallbackReady.shelfTitle shouldBe "Popular on SmallSearch"
            smallSearchSource.searchCalls shouldBe 1
            smallSearchSource.popularCalls shouldBe 1

            h.coordinator.dispatch(SpotlightAction.Settings.SelectSource(103L))
            val nonGenreReady = h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Ready>().data
            nonGenreReady.matchedGenre shouldBe null
            nonGenreSelect.state shouldBe 0
            nonGenreSource.searchCalls shouldBe 0
            nonGenreSource.popularCalls shouldBe 1
        }

    @Test
    fun `extension cache separates mood override, auto taste, and latest keys cleanly across instances`() =
        runTest(UnconfinedTestDispatcher()) {
            val noLatestSource = FakeSpotlightSource(
                id = 201L,
                name = "NoLatestSource",
                supportsLatest = false,
                filtersProvider = { FilterList(TestCheckBox("Sci-Fi")) },
            )
            val latestSource = FakeSpotlightSource(
                id = 202L,
                name = "LatestSource",
                supportsLatest = true,
                filtersProvider = { FilterList(TestCheckBox("Sci-Fi")) },
            )
            val h1 = createHarness(
                sources = listOf(noLatestSource, latestSource),
                initialFavorites = listOf(libraryEntry(10L, "Drama Fav", listOf("Drama"), readCount = 5L, totalChapters = 10L)),
            )

            // Mood override -> searches Sci-Fi once
            h1.coordinator.dispatch(SpotlightAction.Settings.SelectSource(201L))
            h1.coordinator.dispatch(SpotlightAction.SetMoodGenre("Sci-Fi"))
            val moodData = h1.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Ready>().data
            moodData.shelfTitle shouldBe "Best Picks · Sci-Fi"
            noLatestSource.searchCalls shouldBe 1

            // Clearing mood back to Auto Taste must NOT leak cached Sci-Fi shelf
            h1.coordinator.dispatch(SpotlightAction.SetMoodGenre(null))
            val autoData = h1.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Ready>().data
            autoData.shelfTitle shouldBe "Popular on NoLatestSource"
            noLatestSource.popularCalls shouldBe 1

            // Toggling LATEST when supportsLatest == false reuses the normalized cache key without extra fetches
            h1.coordinator.dispatch(SpotlightAction.SetFeedType(LibrarySpotlightFeedType.LATEST))
            h1.coordinator.dispatch(SpotlightAction.SetFeedType(LibrarySpotlightFeedType.TASTE_POPULAR))
            h1.coordinator.dispatch(SpotlightAction.SetFeedType(LibrarySpotlightFeedType.LATEST))
            noLatestSource.popularCalls shouldBe 1

            // Switching to a source that supportsLatest hits getLatestUpdates and expires cleanly after TTL
            h1.coordinator.dispatch(SpotlightAction.Settings.SelectSource(202L))
            val latestData = h1.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Ready>().data
            latestData.shelfTitle shouldBe "Latest on LatestSource"
            latestData.heroes.first().badgeText shouldBe "#1 LATEST"
            latestSource.latestCalls shouldBe 1

            // Independent coordinator instance owns an isolated cache
            val h2 = createHarness(sources = listOf(latestSource), initialFavorites = emptyList())
            h2.preferences.librarySpotlightFeedType().set(LibrarySpotlightFeedType.LATEST)
            h2.coordinator.dispatch(SpotlightAction.Settings.SelectSource(202L))
            latestSource.latestCalls shouldBe 2

            // Advancing clock past 16h TTL triggers fresh fetch on h1
            h1.nowMs += 17L * 60L * 60L * 1000L
            h1.coordinator.dispatch(SpotlightAction.SetFeedType(LibrarySpotlightFeedType.TASTE_POPULAR))
            h1.coordinator.dispatch(SpotlightAction.SetFeedType(LibrarySpotlightFeedType.LATEST))
            latestSource.latestCalls shouldBe 3
        }

    @Test
    fun `toggleFavorite uses live favoriteIds so cached favorites can be unfavorited and re-favorited repeatedly`() =
        runTest(UnconfinedTestDispatcher()) {
            val source = FakeSpotlightSource(id = 301L, name = "FavSource", pageSize = 8)
            val preFavorited = libraryEntry(
                id = 6L,
                title = "Popular 6",
                genres = listOf("Action"),
                readCount = 1L,
                totalChapters = 10L,
                favorite = true,
            )
            val h = createHarness(
                sources = listOf(source),
                initialFavorites = listOf(preFavorited),
                defaultCategoryId = 7L,
            )

            h.coordinator.dispatch(SpotlightAction.Settings.SelectSource(301L))
            val readyInitial = h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Ready>().data
            val stalePickSnapshot = readyInitial.picks.first { it.manga.id == 6L }
            stalePickSnapshot.manga.favorite shouldBe true
            stalePickSnapshot.badgeText shouldBe "SAVED"

            // Unfavorite via stale cached Manga instance
            h.coordinator.dispatch(SpotlightAction.ToggleFavorite(stalePickSnapshot.manga))
            h.coordinator.state.value.favoriteIds shouldNotContain 6L
            val afterUnfav = h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Ready>().data
            afterUnfav.picks.first { it.manga.id == 6L }.badgeText shouldBe ""

            // Re-favorite again using the exact same stale Manga object (manga.favorite is still true)
            h.coordinator.dispatch(SpotlightAction.ToggleFavorite(stalePickSnapshot.manga))
            h.coordinator.state.value.favoriteIds shouldContain 6L
            h.libraryPort.lastSetFavorite shouldBe Triple(6L, true, 7L)
            val afterReFav = h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Ready>().data
            afterReFav.picks.first { it.manga.id == 6L }.badgeText shouldBe "SAVED"
        }

    @Test
    fun `refresh preserves prior cached feed in error state and survives concurrent source emissions`() =
        runTest(UnconfinedTestDispatcher()) {
            val gate = CompletableDeferred<Unit>()
            val source = FakeSpotlightSource(id = 401L, name = "FlakySource")
            val h = createHarness(sources = listOf(source))

            h.coordinator.dispatch(SpotlightAction.Settings.SelectSource(401L))
            val initialReady = h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Ready>().data
            source.popularCalls shouldBe 1

            // Arm suspended failure for next fetch
            source.nextPopularGate = gate
            source.throwNextPopular = IllegalStateException("Network timeout")
            h.coordinator.dispatch(SpotlightAction.Refresh)

            val loadingState = h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Loading>()
            loadingState.previous shouldBe initialReady

            // Unrelated pin toggle during refresh must apply immediately without dropping refresh
            h.coordinator.dispatch(SpotlightAction.Settings.TogglePinnedSource(401L))
            h.coordinator.state.value.pinnedBarSourceIds shouldContain 401L

            gate.complete(Unit)

            val errorState = h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Error>()
            errorState.message shouldBe "Network timeout"
            errorState.cached shouldBe initialReady
            source.popularCalls shouldBe 2
        }

    @Test
    fun `enrichManga deduplicates in-flight calls, survives loading or error transitions, and resets on refresh`() =
        runTest(UnconfinedTestDispatcher()) {
            val enrichGate = CompletableDeferred<Unit>()
            val source = FakeSpotlightSource(id = 501L, name = "EnrichSource")
            source.enrichGate = enrichGate
            source.enrichedGenres = "Action, Mystery"
            source.enrichedDescription = "Full synopsis text"
            val h = createHarness(sources = listOf(source))

            h.coordinator.dispatch(SpotlightAction.Settings.SelectSource(501L))
            val initialHero = h.coordinator.state.value.uiState
                .shouldBeInstanceOf<LibrarySpotlightUiState.Ready>()
                .data.heroes.first().manga
            initialHero.description shouldBe null

            // Two rapid dispatches should enqueue only one getMangaUpdate call
            h.coordinator.dispatch(SpotlightAction.EnrichManga(initialHero))
            h.coordinator.dispatch(SpotlightAction.EnrichManga(initialHero))
            source.updateCalls shouldBe 1
            h.coordinator.state.value.enrichingMangaIds shouldContain initialHero.id

            enrichGate.complete(Unit)

            h.coordinator.state.value.enrichingMangaIds.shouldBeEmpty()
            val updatedHero = h.coordinator.state.value.uiState
                .shouldBeInstanceOf<LibrarySpotlightUiState.Ready>()
                .data.heroes.first()
            updatedHero.manga.description shouldBe "Full synopsis text"
            updatedHero.subLabel shouldBe "Action, Mystery"

            // Refresh clears attempted cache and enriched map for that source so subsequent enrichment can run anew
            h.coordinator.dispatch(SpotlightAction.Refresh)
            val refreshedHero = h.coordinator.state.value.uiState
                .shouldBeInstanceOf<LibrarySpotlightUiState.Ready>()
                .data.heroes.first().manga
            val secondGate = CompletableDeferred<Unit>()
            source.enrichGate = secondGate
            source.enrichedDescription = "Updated synopsis"
            h.coordinator.dispatch(SpotlightAction.EnrichManga(refreshedHero))
            source.updateCalls shouldBe 2
            secondGate.complete(Unit)
            val reEnrichedHero = h.coordinator.state.value.uiState
                .shouldBeInstanceOf<LibrarySpotlightUiState.Ready>()
                .data.heroes.first()
            reEnrichedHero.manga.description shouldBe "Updated synopsis"
        }

    @Test
    fun `settings controller manages mode promotion, initialization gating, and bar pins in isolation`() =
        runTest(UnconfinedTestDispatcher()) {
            val preferenceStore = FakePreferenceStore()
            val libraryPrefs = LibraryPreferences(preferenceStore)
            val sourceCatalog = FakeSpotlightSourceCatalog(
                initialized = false,
                sources = listOf(FakeSpotlightSource(id = 601L, name = "Alpha")),
            )
            val settingsController = SpotlightSettingsController(
                scope = backgroundScope,
                libraryPreferences = libraryPrefs,
                sourceCatalog = sourceCatalog,
            )

            settingsController.state.value.isSourcesInitialized shouldBe false
            settingsController.state.value.sources.shouldBeEmpty()
            settingsController.state.value.mode shouldBe LibrarySpotlightMode.OFF

            sourceCatalog.setInitialized(true)
            settingsController.state.value.isSourcesInitialized shouldBe true
            settingsController.state.value.sources.map { it.id } shouldContainExactly listOf(601L)

            settingsController.dispatch(SpotlightAction.Settings.TogglePinnedSource(601L))
            settingsController.state.value.pinnedBarSourceIds shouldContainExactly setOf(601L)
            settingsController.dispatch(SpotlightAction.Settings.TogglePinnedSource(601L))
            settingsController.state.value.pinnedBarSourceIds.shouldBeEmpty()

            settingsController.dispatch(SpotlightAction.Settings.SelectSource(601L))
            settingsController.state.value.sourceId shouldBe 601L
            settingsController.state.value.mode shouldBe LibrarySpotlightMode.EXTENSION_SPOTLIGHT

            settingsController.dispatch(SpotlightAction.Settings.SetMode(LibrarySpotlightMode.OFF))
            settingsController.state.value.mode shouldBe LibrarySpotlightMode.OFF
        }

    @Test
    fun `extension Error and internal CancellationException in spotlight fetch emit Error without hanging`() =
        runTest(UnconfinedTestDispatcher()) {
            val errorSource = FakeSpotlightSource(id = 701L, name = "ErrorSource").apply {
                throwNextPopular = NotImplementedError("TODO popular")
            }
            val timeoutSource = FakeSpotlightSource(id = 702L, name = "TimeoutSource").apply {
                throwNextPopular = CancellationException("Source timed out")
            }
            val healthySource = FakeSpotlightSource(id = 703L, name = "HealthySource")
            val h = createHarness(sources = listOf(errorSource, timeoutSource, healthySource))

            h.coordinator.dispatch(SpotlightAction.Settings.SelectSource(701L))
            val errorState = h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Error>()
            errorState.message shouldBe "TODO popular"
            verify { Log.println(Log.ERROR, any(), match { it.startsWith("Spotlight failed in ErrorSource") }) }

            h.coordinator.dispatch(SpotlightAction.Settings.SelectSource(702L))
            val timeoutState = h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Error>()
            timeoutState.message shouldBe "Source timed out"

            // Coordinator remains healthy after both extension faults
            h.coordinator.dispatch(SpotlightAction.Settings.SelectSource(703L))
            h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Ready>()
                .data.sourceId shouldBe 703L
        }

    @Test
    fun `optional filter, genre search, and enrichment extension faults degrade gracefully while outer cancel skips Error`() =
        runTest(UnconfinedTestDispatcher()) {
            val brokenFilterSource = FakeSpotlightSource(
                id = 801L,
                name = "BrokenFilters",
                filtersProvider = { throw NotImplementedError("TODO filters") },
            )
            val faultEnrichSource = FakeSpotlightSource(
                id = 802L,
                name = "FaultEnrich",
                filtersProvider = { FilterList(TestCheckBox("Action")) },
            ).apply {
                throwNextSearch = NotImplementedError("TODO genre search")
                throwNextUpdate = NotImplementedError("TODO update")
            }
            val gate = CompletableDeferred<Unit>()
            val slowSource = FakeSpotlightSource(id = 803L, name = "SlowSource").apply {
                nextPopularGate = gate
            }
            val fastSource = FakeSpotlightSource(id = 804L, name = "FastSource")
            val h = createHarness(
                sources = listOf(brokenFilterSource, faultEnrichSource, slowSource, fastSource),
                initialFavorites = listOf(libraryEntry(1L, "Fav", listOf("Action"), readCount = 1L, totalChapters = 5L)),
            )

            // Broken getFilterList() falls back to popular picks without crashing
            h.coordinator.dispatch(SpotlightAction.Settings.SelectSource(801L))
            h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Ready>()
                .data.shelfTitle shouldBe "Popular on BrokenFilters"
            verify { Log.println(Log.ERROR, any(), match { it.startsWith("Failed to get the filters of BrokenFilters") }) }

            // Broken genre search falls back to popular, and broken enrichment clears in-flight state without crashing
            h.coordinator.dispatch(SpotlightAction.Settings.SelectSource(802L))
            val readyData = h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Ready>().data
            faultEnrichSource.searchCalls shouldBe 1
            faultEnrichSource.popularCalls shouldBe 1
            verify {
                Log.println(Log.ERROR, any(), match { it.startsWith("Spotlight genre search failed in FaultEnrich") })
            }

            val targetManga = readyData.heroes.first { it.manga.source == faultEnrichSource.id }.manga
            h.coordinator.dispatch(SpotlightAction.EnrichManga(targetManga))
            faultEnrichSource.updateCalls shouldBe 1
            h.coordinator.state.value.enrichingMangaIds.shouldBeEmpty()
            verify {
                Log.println(
                    Log.ERROR,
                    any(),
                    match { it.startsWith("Spotlight manga enrichment failed in FaultEnrich") },
                )
            }

            // Genuine outer cancellation (switching sources mid-fetch) must not flash an Error state
            val observedStates = mutableListOf<LibrarySpotlightUiState>()
            val recorder = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                h.coordinator.state.collect { observedStates += it.uiState }
            }
            h.coordinator.dispatch(SpotlightAction.Settings.SelectSource(803L))
            h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Loading>()
            h.coordinator.dispatch(SpotlightAction.Settings.SelectSource(804L))
            h.coordinator.state.value.uiState.shouldBeInstanceOf<LibrarySpotlightUiState.Ready>()
                .data.sourceId shouldBe 804L
            observedStates.filterIsInstance<LibrarySpotlightUiState.Error>().shouldBeEmpty()
            recorder.cancel()
        }

    private fun TestScope.createHarness(
        sources: List<FakeSpotlightSource> = emptyList(),
        initialFavorites: List<LibraryManga> = emptyList(),
        nowMs: Long = 1_796_140_000_000L,
        epochDay: Long = 20261201L,
        defaultCategoryId: Long = -1L,
    ): Harness {
        val preferenceStore = FakePreferenceStore()
        val libraryPreferences = LibraryPreferences(preferenceStore)
        libraryPreferences.defaultCategory().set(defaultCategoryId.toInt())
        val sourceCatalog = FakeSpotlightSourceCatalog(initialized = true, sources = sources)
        val libraryPort = FakeSpotlightLibraryPort(initialFavorites)
        val harness = Harness(
            preferences = libraryPreferences,
            sourceCatalog = sourceCatalog,
            libraryPort = libraryPort,
            nowMs = nowMs,
            epochDay = epochDay,
            scope = backgroundScope,
            dispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        return harness
    }

    private class Harness(
        val preferences: LibraryPreferences,
        val sourceCatalog: FakeSpotlightSourceCatalog,
        val libraryPort: FakeSpotlightLibraryPort,
        var nowMs: Long,
        var epochDay: Long,
        scope: CoroutineScope,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher,
    ) {
        val settingsController = SpotlightSettingsController(
            scope = scope,
            libraryPreferences = preferences,
            sourceCatalog = sourceCatalog,
        )
        val coordinator = SpotlightCoordinator(
            scope = scope,
            settingsController = settingsController,
            libraryPreferences = preferences,
            sourceCatalog = sourceCatalog,
            libraryPort = libraryPort,
            ioDispatcher = dispatcher,
            nowMs = { nowMs },
            todayEpochDay = { epochDay },
        )
    }

    private class FakePreferenceStore : PreferenceStore {
        private val flows = mutableMapOf<String, MutableStateFlow<Any?>>()

        @Suppress("UNCHECKED_CAST")
        private fun <T> createPref(key: String, defaultValue: T): Preference<T> {
            val flow = flows.getOrPut(key) { MutableStateFlow(defaultValue) } as MutableStateFlow<T>
            return object : Preference<T> {
                override fun key(): String = key
                override fun get(): T = flow.value
                override fun set(value: T) {
                    flow.value = value
                }
                override fun isSet(): Boolean = flow.value != defaultValue
                override fun delete() {
                    flow.value = defaultValue
                }
                override fun defaultValue(): T = defaultValue
                override fun changes(): Flow<T> = flow
                override fun stateIn(scope: CoroutineScope): StateFlow<T> =
                    flow.stateIn(scope, SharingStarted.Eagerly, flow.value)
            }
        }

        override fun getString(key: String, defaultValue: String) = createPref(key, defaultValue)
        override fun getLong(key: String, defaultValue: Long) = createPref(key, defaultValue)
        override fun getInt(key: String, defaultValue: Int) = createPref(key, defaultValue)
        override fun getFloat(key: String, defaultValue: Float) = createPref(key, defaultValue)
        override fun getBoolean(key: String, defaultValue: Boolean) = createPref(key, defaultValue)
        override fun getStringSet(key: String, defaultValue: Set<String>) = createPref(key, defaultValue)
        override fun <T> getObjectFromString(
            key: String,
            defaultValue: T,
            serializer: (T) -> String,
            deserializer: (String) -> T,
        ) = createPref(key, defaultValue)

        override fun <T> getObjectFromInt(
            key: String,
            defaultValue: T,
            serializer: (T) -> Int,
            deserializer: (Int) -> T,
        ) = createPref(key, defaultValue)

        override fun getAll(): Map<String, *> = flows.mapValues { it.value.value }
    }

    private class FakeSpotlightSourceCatalog(
        initialized: Boolean,
        private val sources: List<CatalogueSource>,
    ) : SpotlightSourceCatalog {
        private val initializedFlow = MutableStateFlow(initialized)

        fun setInitialized(value: Boolean) {
            initializedFlow.value = value
        }

        override fun observeSources(): Flow<SpotlightSourceSnapshot> {
            return initializedFlow.map { isInit ->
                if (!isInit) {
                    SpotlightSourceSnapshot(isInitialized = false)
                } else {
                    SpotlightSourceSnapshot(
                        isInitialized = true,
                        sources = sources.map { SpotlightSourceOption(it.id, it.name, it.lang) }
                            .toList()
                            .let { kotlinx.collections.immutable.persistentListOf(*it.toTypedArray()) },
                    )
                }
            }
        }

        override fun getCatalogueSource(sourceId: Long): CatalogueSource? =
            sources.firstOrNull { it.id == sourceId }
    }

    private class FakeSpotlightLibraryPort(
        initialFavorites: List<LibraryManga>,
    ) : SpotlightLibraryPort {
        private val favoritesFlow = MutableStateFlow(initialFavorites)
        var lastSetFavorite: Triple<Long, Boolean, Long>? = null

        fun setFavorites(items: List<LibraryManga>) {
            favoritesFlow.value = items
        }

        override fun observeFavorites(): Flow<List<LibraryManga>> = favoritesFlow

        override suspend fun localizeManga(mangas: List<Manga>): List<Manga> {
            val byUrl = favoritesFlow.value.associate { it.manga.url to it.manga }
            return mangas.mapIndexed { idx, manga ->
                byUrl[manga.url] ?: manga.copy(id = idx.toLong() + 1L)
            }
        }

        override suspend fun setFavorite(mangaId: Long, favorite: Boolean, defaultCategoryId: Long) {
            lastSetFavorite = Triple(mangaId, favorite, defaultCategoryId)
            val current = favoritesFlow.value.toMutableList()
            if (!favorite) {
                current.removeAll { it.manga.id == mangaId }
            } else if (current.none { it.manga.id == mangaId }) {
                current.add(
                    LibraryManga(
                        manga = Manga.create().copy(
                            id = mangaId,
                            url = "/Popular/$mangaId",
                            ogTitle = "Manga $mangaId",
                            favorite = true,
                        ),
                        categories = if (defaultCategoryId > 0L) listOf(defaultCategoryId) else listOf(0L),
                        totalChapters = 5L,
                        readCount = 0L,
                        bookmarkCount = 0L,
                        bookmarkReadCount = 0L,
                        chapterFlags = 0L,
                        latestUpload = 0L,
                        chapterFetchedAt = 0L,
                        lastRead = 0L,
                    ),
                )
            }
            favoritesFlow.value = current
        }
    }

    private class FakeSpotlightSource(
        override val id: Long,
        override val name: String,
        override val supportsLatest: Boolean = true,
        private val pageSize: Int = 6,
        private val searchResultCount: Int = 6,
        private val filtersProvider: () -> FilterList = { FilterList() },
    ) : CatalogueSource {
        override val lang: String = "en"
        var popularCalls = 0
        var latestCalls = 0
        var searchCalls = 0
        var updateCalls = 0
        var nextPopularGate: CompletableDeferred<Unit>? = null
        var throwNextPopular: Throwable? = null
        var throwNextSearch: Throwable? = null
        var throwNextUpdate: Throwable? = null
        var enrichGate: CompletableDeferred<Unit>? = null
        var enrichedGenres: String? = null
        var enrichedDescription: String? = null

        override fun getFilterList(): FilterList = filtersProvider()

        override suspend fun getPopularManga(page: Int): MangasPage {
            popularCalls++
            val gate = nextPopularGate
            nextPopularGate = null
            gate?.await()
            val error = throwNextPopular
            throwNextPopular = null
            if (error != null) throw error
            return MangasPage(fakePage("Popular", pageSize), hasNextPage = false)
        }

        override suspend fun getLatestUpdates(page: Int): MangasPage {
            latestCalls++
            return MangasPage(fakePage("Latest", pageSize), hasNextPage = false)
        }

        override suspend fun getSearchManga(page: Int, query: String, filters: FilterList): MangasPage {
            searchCalls++
            val error = throwNextSearch
            throwNextSearch = null
            if (error != null) throw error
            return MangasPage(fakePage("Search", searchResultCount), hasNextPage = false)
        }

        override suspend fun getMangaUpdate(
            manga: SManga,
            chapters: List<SChapter>,
            fetchDetails: Boolean,
            fetchChapters: Boolean,
        ): SMangaUpdate {
            updateCalls++
            enrichGate?.await()
            val error = throwNextUpdate
            throwNextUpdate = null
            if (error != null) throw error
            val updated = SManga.create().apply {
                url = manga.url
                title = manga.title
                genre = enrichedGenres
                description = enrichedDescription
                initialized = true
            }
            return SMangaUpdate(updated, chapters)
        }

        private fun fakePage(prefix: String, count: Int): List<SManga> = (1..count).map { idx ->
            SManga.create().apply {
                url = "/$prefix/$idx"
                title = "$prefix $idx"
            }
        }
    }

    private class TestTriState(name: String) : Filter.TriState(name)
    private class TestCheckBox(name: String) : Filter.CheckBox(name)
    private class TestSelect(name: String, values: Array<String>) : Filter.Select<String>(name, values)
    private class TestGroup(name: String, items: List<Filter<*>>) : Filter.Group<Filter<*>>(name, items)
    private class TestSort(name: String, values: Array<String>) : Filter.Sort(name, values)

    private fun libraryEntry(
        id: Long,
        title: String,
        genres: List<String>?,
        readCount: Long,
        totalChapters: Long,
        lastRead: Long = 0L,
        favorite: Boolean = false,
    ): LibraryManga {
        val manga = Manga.create().copy(
            id = id,
            source = 1L,
            url = "/Popular/$id",
            ogTitle = title,
            ogGenre = genres,
            favorite = favorite,
        )
        return LibraryManga(
            manga = manga,
            categories = listOf(0L),
            totalChapters = totalChapters,
            readCount = readCount,
            bookmarkCount = 0L,
            bookmarkReadCount = 0L,
            chapterFlags = 0L,
            latestUpload = 0L,
            chapterFetchedAt = 0L,
            lastRead = lastRead,
        )
    }
}
