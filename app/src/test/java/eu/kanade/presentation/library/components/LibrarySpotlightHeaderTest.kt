package eu.kanade.presentation.library.components

import eu.kanade.tachiyomi.ui.library.SpotlightSourceOption
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import org.junit.jupiter.api.Test

class LibrarySpotlightHeaderTest {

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

        buildVisibleSpotlightChips(sources, selectedSourceId = -1L, pinnedBarIds = setOf(999L), limit = 3)
            .map { it.id } shouldContainExactly listOf(1L, 2L, 3L)

        buildVisibleSpotlightChips(emptyList(), selectedSourceId = 1L, limit = 4).shouldBeEmpty()
    }
}
