package eu.kanade.presentation.more.stats.components

import eu.kanade.presentation.more.profile.MochikuMangaStat
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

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
    fun `GridAspectRatio uses high-resolution 1440px export targets`() {
        GridAspectRatio.SQUARE_1_1.widthPx shouldBe 1440
        GridAspectRatio.SQUARE_1_1.heightPx shouldBe 1440
        GridAspectRatio.FEED_4_5.widthPx shouldBe 1440
        GridAspectRatio.FEED_4_5.heightPx shouldBe 1800
        GridAspectRatio.STORY_9_16.widthPx shouldBe 1440
        GridAspectRatio.STORY_9_16.heightPx shouldBe 2560
    }
}
