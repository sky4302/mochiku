package eu.kanade.presentation.more.stats.components

import eu.kanade.presentation.more.profile.MochikuMangaStat
import eu.kanade.presentation.more.profile.computeRecapStats
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.history.model.MonthlyHistoryEntry
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.Manga
import java.time.LocalDate
import java.time.ZoneOffset

class MangaGridModelsTest {

    @Test
    fun `seedGridSlots deduplicates candidates and caps at nine`() {
        val candidates = (1L..12L).map { id ->
            MochikuMangaStat(
                mangaId = if (id == 2L) 1L else id,
                title = "Series $id",
                author = "Author $id",
                cover = null,
                chaptersRead = (20 - id).toInt(),
                durationMs = 0L,
            )
        }

        val slots = seedGridSlots(candidates)
        slots shouldHaveSize 9
        slots.map { it.mangaId }.distinct() shouldHaveSize 9
        slots.first().mangaId shouldBe 1L
    }

    @Test
    fun `computeRecapStats pads gridSeedCandidates from library without duplicates`() {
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
                readAtMs = 1_000L,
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

        val recap = computeRecapStats(
            entries = entries,
            libraryMangaList = library,
            allTimeDurationMs = 60_000L,
            now = LocalDate.of(2026, 12, 4),
            zoneId = ZoneOffset.UTC,
            coverProvider = { null },
        )

        recap.gridSeedCandidates shouldHaveSize 9
        recap.gridSeedCandidates.first().mangaId shouldBe 1L
        recap.gridSeedCandidates.map { it.mangaId }.distinct() shouldHaveSize 9
        // Highest unread/read library items padded after id 1 (11 down to 4)
        recap.gridSeedCandidates[1].mangaId shouldBe 11L
    }

    @Test
    fun `swapGridSlots and replaceGridSlot handle valid and invalid indices`() {
        val initial = (1L..4L).map { id ->
            MangaGridSlot(mangaId = id, title = "Series $id", author = null, cover = null)
        }

        val swapped = swapGridSlots(initial, fromIndex = 0, toIndex = 3)
        swapped.map { it.mangaId } shouldBe listOf(4L, 2L, 3L, 1L)

        swapGridSlots(initial, fromIndex = -1, toIndex = 2) shouldBe initial
        swapGridSlots(initial, fromIndex = 1, toIndex = 1) shouldBe initial

        val replacement = MangaGridSlot(mangaId = 99L, title = "New", author = "A", cover = null)
        replaceGridSlot(initial, index = 2, replacement = replacement)[2].mangaId shouldBe 99L
        replaceGridSlot(initial, index = 8, replacement = replacement) shouldBe initial
    }

    @Test
    fun `resolveEffectiveRatioForLayout upgrades square to feed only for Archivist Index`() {
        resolveEffectiveRatioForLayout(
            GridLayoutMode.ARCHIVIST_INDEX,
            GridAspectRatio.SQUARE_1_1,
        ) shouldBe GridAspectRatio.FEED_4_5

        resolveEffectiveRatioForLayout(
            GridLayoutMode.ARCHIVIST_INDEX,
            GridAspectRatio.STORY_9_16,
        ) shouldBe GridAspectRatio.STORY_9_16

        resolveEffectiveRatioForLayout(
            GridLayoutMode.CLASSIC_3X3,
            GridAspectRatio.SQUARE_1_1,
        ) shouldBe GridAspectRatio.SQUARE_1_1
    }

    @Test
    fun `buildGridFilename handles ascii and empty cjk slugs safely`() {
        buildGridFilename("MY TOP 9 MANGA!", 12345L) shouldBe "mochiku-3x3-my-top-9-manga-12345"
        buildGridFilename("漫画ベスト９", 12345L) shouldBe "mochiku-3x3-12345"
        buildGridFilename("   ", 99L) shouldBe "mochiku-3x3-99"
    }

    @Test
    fun `GridAspectRatio uses high-resolution 1440px export targets`() {
        GridAspectRatio.SQUARE_1_1.widthPx shouldBe 1440
        GridAspectRatio.SQUARE_1_1.heightPx shouldBe 1440
        GridAspectRatio.FEED_4_5.widthPx shouldBe 1440
        GridAspectRatio.FEED_4_5.heightPx shouldBe 1800
        GridAspectRatio.STORY_9_16.widthPx shouldBe 1440
        GridAspectRatio.STORY_9_16.heightPx shouldBe 2560
    }
}
