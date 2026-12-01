package eu.kanade.tachiyomi.ui.library

import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.jupiter.api.Test
import tachiyomi.domain.library.model.LibraryManga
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
}
