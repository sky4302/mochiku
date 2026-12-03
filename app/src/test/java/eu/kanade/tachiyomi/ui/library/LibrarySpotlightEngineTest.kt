package eu.kanade.tachiyomi.ui.library

import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.SManga
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.library.service.LibraryPreferences.LibrarySpotlightFeedType
import tachiyomi.domain.library.service.LibraryPreferences.LibrarySpotlightMode
import tachiyomi.domain.manga.model.Manga

class LibrarySpotlightEngineTest {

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
    ): LibraryManga {
        val manga = Manga.create().copy(
            id = id,
            ogTitle = title,
            ogGenre = genres,
            favorite = false,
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

    @Test
    fun `computeLibraryTasteGenresFromManga weights actively read series higher than unread bookmarks`() {
        val items = listOf(
            // 1 + 12 = 13 weight for Fantasy, Action (when lastRead == 0)
            libraryEntry(1L, "Frieren", listOf("Fantasy", "Action"), readCount = 45L, totalChapters = 60L),
            // 1 + 0 = 1 weight for Romance, Comedy (2 bookmarks -> weight 2)
            libraryEntry(2L, "Unread RomCom A", listOf("Romance", "Comedy"), readCount = 0L, totalChapters = 10L),
            libraryEntry(3L, "Unread RomCom B", listOf("Romance"), readCount = 0L, totalChapters = 10L),
            // Edge whitespace / empty genres
            libraryEntry(4L, "No Genre", listOf("  ", " action "), readCount = 5L, totalChapters = 10L),
        )

        val top = computeLibraryTasteGenresFromManga(items)
        // Action = 13 + 6 = 19, Fantasy = 13, Romance = 2, Comedy = 1
        top shouldContainExactly listOf("Action", "Fantasy", "Romance", "Comedy")
        computeLibraryTasteGenresFromManga(emptyList()).shouldBeEmpty()
    }

    @Test
    fun `computeLibraryTasteGenresFromManga prioritizes recent reads over stale high readCount`() {
        val nowMs = 1_796_140_000_000L
        val dayMs = 24L * 60L * 60L * 1000L
        val items = listOf(
            // Read 180 days ago with 200 chapters -> 1 + 12 + 0 = 13
            libraryEntry(1L, "Old Completed Action", listOf("Action"), readCount = 200L, totalChapters = 200L, lastRead = nowMs - 180L * dayMs),
            // Read today with 3 chapters -> 1 + 3 + 18 = 22
            libraryEntry(2L, "New Regression", listOf("Regression", "Romance"), readCount = 3L, totalChapters = 20L, lastRead = nowMs - 1L * dayMs),
            // Read 14 days ago with 2 chapters -> 1 + 2 + 10 = 13
            libraryEntry(3L, "Mid Slice", listOf("Romance"), readCount = 2L, totalChapters = 30L, lastRead = nowMs - 14L * dayMs),
        )

        val top = computeLibraryTasteGenresFromManga(items, nowMs = nowMs)
        // Romance = 22 + 13 = 35, Regression = 22, Action = 13
        top shouldContainExactly listOf("Romance", "Regression", "Action")
    }

    @Test
    fun `applyTasteGenreFilter matches nested TriState CheckBox and Select filters cleanly`() {
        val triAction = TestTriState("Action")
        val triDrama = TestTriState("Drama")
        val sort = TestSort("Sort By", arrayOf("Latest", "Most Popular", "Title"))
        val filters = FilterList(
            TestGroup("Genres", listOf(triDrama, triAction)),
            sort,
        )

        val matched = applyTasteGenreFilter(filters, listOf("Fantasy", "action"))
        matched shouldBe "action"
        triAction.state shouldBe Filter.TriState.STATE_INCLUDE
        triDrama.state shouldBe Filter.TriState.STATE_IGNORE
        sort.state shouldBe Filter.Sort.Selection(index = 1, ascending = false)

        // CheckBox + Select fallback
        val checkRomance = TestCheckBox("Romance")
        val selectGenre = TestSelect("Genre", arrayOf("All", "Comedy", "Fantasy"))
        val secondFilters = FilterList(selectGenre, checkRomance)
        applyTasteGenreFilter(secondFilters, listOf("Fantasy")) shouldBe "Fantasy"
        selectGenre.state shouldBe 2
        checkRomance.state shouldBe false

        // Non-genre dropdown must not match blindly
        val langSelect = TestSelect("Language", arrayOf("All", "Action"))
        applyTasteGenreFilter(FilterList(langSelect), listOf("Action")) shouldBe null
        langSelect.state shouldBe 0
    }

    @Test
    fun `buildOfflineLibrarySpotlightFromManga filters out caught up series and favors taste matches`() {
        val items = listOf(
            libraryEntry(1L, "Caught Up Top", listOf("Fantasy", "Action"), readCount = 50L, totalChapters = 50L),
            libraryEntry(2L, "Slice Unread", listOf("Slice of Life"), readCount = 1L, totalChapters = 15L),
            libraryEntry(3L, "Fantasy Unstarted", listOf("Fantasy", "Action"), readCount = 0L, totalChapters = 20L),
            libraryEntry(4L, "Fantasy Ongoing", listOf("Fantasy"), readCount = 12L, totalChapters = 30L),
        )

        val spotlight = buildOfflineLibrarySpotlightFromManga(items, daySeed = 20261201L)
        spotlight shouldNotBe null
        // Caught-up item #1 must not appear; Fantasy Unstarted (#3) should rank in heroes
        spotlight!!.heroes.none { it.manga.id == 1L } shouldBe true
        spotlight.heroes.first().manga.id shouldBe 3L
        spotlight.matchedGenre shouldBe "Fantasy"

        // Empty or all-read library yields clean null
        buildOfflineLibrarySpotlightFromManga(listOf(items.first())) shouldBe null
        buildOfflineLibrarySpotlightFromManga(emptyList()) shouldBe null
    }

    @Test
    fun `applyTasteGenreFilter supports partial match only after exact match misses`() {
        val sciFi = TestCheckBox("Action & Adventure")
        val fantasy = TestCheckBox("Fantasy")
        val filters = FilterList(sciFi, fantasy)

        applyTasteGenreFilter(filters, listOf("Action", "Fantasy")) shouldBe "Fantasy"
        fantasy.state shouldBe true
        sciFi.state shouldBe false

        val filtersPartialOnly = FilterList(TestCheckBox("Dark Fantasy"))
        applyTasteGenreFilter(filtersPartialOnly, listOf("Fantasy")) shouldBe "Fantasy"
    }

    @Test
    fun `buildVisibleSpotlightChips promotes selected source and honors pinned bar set`() {
        val sources = (1L..6L).map { SpotlightSourceOption(id = it, name = "Source $it", lang = "en") }

        buildVisibleSpotlightChips(sources, selectedSourceId = 2L, limit = 4)
            .map { it.id } shouldContainExactly listOf(1L, 2L, 3L, 4L)

        buildVisibleSpotlightChips(sources, selectedSourceId = 6L, limit = 4)
            .map { it.id } shouldContainExactly listOf(6L, 1L, 2L, 3L)

        buildVisibleSpotlightChips(sources, selectedSourceId = 3L, pinnedBarIds = setOf(3L, 5L), limit = 4)
            .map { it.id } shouldContainExactly listOf(3L, 5L)

        buildVisibleSpotlightChips(sources, selectedSourceId = 1L, pinnedBarIds = setOf(3L, 5L), limit = 4)
            .map { it.id } shouldContainExactly listOf(1L, 3L, 5L)

        // Stale pinned IDs fall back cleanly to default head
        buildVisibleSpotlightChips(sources, selectedSourceId = -1L, pinnedBarIds = setOf(999L), limit = 3)
            .map { it.id } shouldContainExactly listOf(1L, 2L, 3L)

        buildVisibleSpotlightChips(emptyList(), selectedSourceId = 1L, limit = 4).shouldBeEmpty()
    }

    @Test
    fun `applyHeroDetails updates matching hero subLabel without touching unrelated items`() {
        val hero1 = Manga.create().copy(id = 10L, ogTitle = "Hero One", ogGenre = null)
        val hero2 = Manga.create().copy(id = 20L, ogTitle = "Hero Two", ogGenre = listOf("Drama"))
        val data = LibrarySpotlightData(
            mode = LibrarySpotlightMode.EXTENSION_SPOTLIGHT,
            sourceId = 99L,
            sourceName = "TestSource",
            matchedGenre = "Fantasy",
            shelfTitle = "Best Picks · Fantasy",
            heroes = persistentListOf(
                SpotlightMangaItem(hero1, "#1 FANTASY", "TestSource"),
                SpotlightMangaItem(hero2, "#2 FANTASY", "Drama"),
            ),
            picks = persistentListOf(),
            isTasteMatched = true,
            fetchedAtMs = 1L,
        )

        val enrichedHero1 = hero1.copy(ogGenre = listOf("Fantasy", "Romance", "Isekai", "Extra"))
        val updated = LibrarySpotlightEngine.applyHeroDetails(data, enrichedHero1)

        updated.heroes[0].subLabel shouldBe "Fantasy, Romance, Isekai"
        updated.heroes[1].subLabel shouldBe "Drama"
    }

    @Test
    fun `applyItemDetails updates matching hero and pick descriptions and subLabels`() {
        val hero = Manga.create().copy(id = 10L, ogTitle = "Hero", ogGenre = null, ogDescription = null)
        val pick = Manga.create().copy(id = 20L, ogTitle = "Pick", ogGenre = null, ogDescription = null)
        val unrelated = Manga.create().copy(id = 30L, ogTitle = "Other", ogGenre = listOf("Comedy"), ogDescription = "Keep")
        val data = LibrarySpotlightData(
            mode = LibrarySpotlightMode.EXTENSION_SPOTLIGHT,
            sourceId = 99L,
            sourceName = "TestSource",
            matchedGenre = "Fantasy",
            shelfTitle = "Top Picks · Fantasy",
            heroes = persistentListOf(
                SpotlightMangaItem(hero, "#1 FANTASY", "TestSource"),
            ),
            picks = persistentListOf(
                SpotlightMangaItem(pick, "2", "TestSource"),
                SpotlightMangaItem(unrelated, "3", "Comedy"),
            ),
            isTasteMatched = true,
            fetchedAtMs = 1L,
        )

        val enrichedHero = hero.copy(ogGenre = listOf("Fantasy", "Adventure"), ogDescription = "Hero synopsis")
        val afterHero = LibrarySpotlightEngine.applyItemDetails(data, enrichedHero)
        afterHero.heroes[0].manga.description shouldBe "Hero synopsis"
        afterHero.heroes[0].subLabel shouldBe "Fantasy, Adventure"
        afterHero.picks[0].manga.description shouldBe null

        val enrichedPick = pick.copy(ogGenre = listOf("Action", "Mystery"), ogDescription = "Pick synopsis")
        val afterPick = LibrarySpotlightEngine.applyItemDetails(afterHero, enrichedPick)
        afterPick.picks[0].manga.description shouldBe "Pick synopsis"
        afterPick.picks[0].subLabel shouldBe "Action, Mystery"
        afterPick.picks[1].manga.description shouldBe "Keep"
        afterPick.picks[1].subLabel shouldBe "Comedy"

        val offlineData = data.copy(
            mode = LibrarySpotlightMode.LIBRARY_PICKS,
            picks = persistentListOf(SpotlightMangaItem(pick, "3 UNREAD", "3 unread")),
        )
        val afterOfflinePick = LibrarySpotlightEngine.applyItemDetails(offlineData, enrichedPick)
        afterOfflinePick.picks[0].manga.description shouldBe "Pick synopsis"
        afterOfflinePick.picks[0].subLabel shouldBe "3 unread"
    }

    @Test
    fun `buildOfflineLibrarySpotlightFromManga with moodOverride prioritizes requested genre`() {
        val items = listOf(
            testLibraryManga(id = 1L, title = "Romance Top 1", genres = listOf("Romance"), unread = 5L),
            testLibraryManga(id = 2L, title = "Romance Top 2", genres = listOf("Romance"), unread = 4L),
            testLibraryManga(id = 3L, title = "Sci-Fi Hidden Gem", genres = listOf("Sci-Fi", "Action"), unread = 2L),
        )

        val autoData = buildOfflineLibrarySpotlightFromManga(items)
        autoData!!.matchedGenre shouldBe "Romance"

        val moodData = buildOfflineLibrarySpotlightFromManga(items, moodOverride = "Sci-Fi")
        moodData shouldNotBe null
        moodData!!.matchedGenre shouldBe "Sci-Fi"
        moodData.shelfTitle shouldBe "Unread Picks · Sci-Fi"
        moodData.isTasteMatched shouldBe true
        moodData.heroes.first().manga.id shouldBe 3L
    }

    @Test
    fun `loadExtensionSpotlightFromSource separates feedType and moodOverride caches`(): Unit = runBlocking {
        class TestGenreCheckBox(name: String) : Filter.CheckBox(name)
        class TestGenreGroup(genres: List<Filter.CheckBox>) : Filter.Group<Filter.CheckBox>("Genres", genres)

        class FakeSpotlightSource(override val id: Long) : CatalogueSource {
            override val name: String = "FakeSource"
            override val lang: String = "en"
            override val supportsLatest: Boolean = true
            var popularCalls = 0
            var latestCalls = 0
            var searchCalls = 0

            override fun getFilterList(): FilterList = FilterList(
                TestGenreGroup(listOf(TestGenreCheckBox("Sci-Fi"))),
            )

            override suspend fun getPopularManga(page: Int): MangasPage {
                popularCalls++
                return MangasPage(fakePage("Popular"), hasNextPage = false)
            }

            override suspend fun getLatestUpdates(page: Int): MangasPage {
                latestCalls++
                return MangasPage(fakePage("Latest"), hasNextPage = false)
            }

            override suspend fun getSearchManga(page: Int, query: String, filters: FilterList): MangasPage {
                searchCalls++
                return MangasPage(fakePage("Search"), hasNextPage = false)
            }

            private fun fakePage(prefix: String): List<SManga> = (1..6).map { idx ->
                SManga.create().apply {
                    url = "/$prefix/$idx"
                    title = "$prefix $idx"
                }
            }
        }

        val sourceId = 99_421L
        val source = FakeSpotlightSource(sourceId)
        val dramaFavorites = listOf(
            testLibraryManga(id = 10L, title = "Drama Fav", genres = listOf("Drama"), unread = 3L),
        )

        val moodData = LibrarySpotlightEngine.loadExtensionSpotlightFromSource(
            source = source,
            favorites = dramaFavorites,
            feedType = LibrarySpotlightFeedType.TASTE_POPULAR,
            moodOverride = "Sci-Fi",
            forceRefresh = true,
        )
        moodData.matchedGenre shouldBe "Sci-Fi"
        moodData.shelfTitle shouldBe "Best Picks · Sci-Fi"
        moodData.heroes.first().manga.title shouldBe "Search 1"
        source.searchCalls shouldBe 1

        // Second request with identical key hits cache instead of re-fetching
        LibrarySpotlightEngine.loadExtensionSpotlightFromSource(
            source = source,
            favorites = dramaFavorites,
            feedType = LibrarySpotlightFeedType.TASTE_POPULAR,
            moodOverride = "Sci-Fi",
        )
        source.searchCalls shouldBe 1

        val latestData = LibrarySpotlightEngine.loadExtensionSpotlightFromSource(
            source = source,
            favorites = dramaFavorites,
            feedType = LibrarySpotlightFeedType.LATEST,
        )
        latestData.shelfTitle shouldBe "Latest on FakeSource"
        latestData.heroes.first().manga.title shouldBe "Latest 1"
        latestData.heroes.first().badgeText shouldBe "#1 LATEST"
        source.latestCalls shouldBe 1

        val popularData = LibrarySpotlightEngine.loadExtensionSpotlightFromSource(
            source = source,
            favorites = dramaFavorites,
            feedType = LibrarySpotlightFeedType.TASTE_POPULAR,
            moodOverride = null,
        )
        popularData.shelfTitle shouldBe "Popular on FakeSource"
        popularData.heroes.first().manga.title shouldBe "Popular 1"
        source.popularCalls shouldBe 1
    }

    private fun testLibraryManga(
        id: Long,
        title: String,
        genres: List<String>,
        unread: Long,
    ): LibraryManga = LibraryManga(
        manga = Manga.create().copy(
            id = id,
            source = 1L,
            ogTitle = title,
            ogGenre = genres,
        ),
        categories = listOf(0L),
        totalChapters = unread + 1L,
        readCount = 1L,
        bookmarkCount = 0L,
        bookmarkReadCount = 0L,
        chapterFlags = 0L,
        latestUpload = 0L,
        chapterFetchedAt = 0L,
        lastRead = 0L,
    )
}
