package eu.kanade.presentation.more.stats.components

import eu.kanade.presentation.more.profile.MochikuMangaStat
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.MangaCover

internal const val MANGA_GRID_SLOT_COUNT = 9

enum class GridLayoutMode {
    CLASSIC_3X3,
    ARCHIVIST_INDEX,
    HERO_1_PLUS_8,
}

enum class GridFinish {
    INK_DARK,
    PAPER_CREAM,
    COVER_PALETTE,
}

enum class GridAspectRatio(
    val ratio: Float,
    val widthPx: Int,
    val heightPx: Int,
    val label: String,
    val chipLabel: String,
) {
    SQUARE_1_1(1f, 1080, 1080, "1:1", "1:1 Square"),
    FEED_4_5(4f / 5f, 1080, 1350, "4:5", "4:5 Feed"),
    STORY_9_16(9f / 16f, 1080, 1920, "9:16", "9:16 Story"),
}

data class MangaGridSlot(
    val mangaId: Long,
    val title: String,
    val author: String?,
    val cover: MangaCover?,
)

internal fun seedGridSlots(candidates: List<MochikuMangaStat>): List<MangaGridSlot> {
    return candidates
        .asSequence()
        .distinctBy { it.mangaId }
        .take(MANGA_GRID_SLOT_COUNT)
        .map { stat ->
            MangaGridSlot(
                mangaId = stat.mangaId,
                title = stat.title,
                author = stat.author,
                cover = stat.cover,
            )
        }
        .toList()
}

internal fun LibraryManga.toGridSlot(): MangaGridSlot {
    return MangaGridSlot(
        mangaId = manga.id,
        title = manga.title.ifBlank { "Manga #${manga.id}" },
        author = manga.author?.takeIf { it.isNotBlank() }
            ?: manga.artist?.takeIf { it.isNotBlank() },
        cover = MangaCover(
            mangaId = manga.id,
            sourceId = manga.source,
            isMangaFavorite = manga.favorite,
            ogUrl = manga.thumbnailUrl,
            lastModified = manga.coverLastModified,
        ),
    )
}

internal fun swapGridSlots(
    slots: List<MangaGridSlot>,
    fromIndex: Int,
    toIndex: Int,
): List<MangaGridSlot> {
    if (fromIndex !in slots.indices || toIndex !in slots.indices || fromIndex == toIndex) {
        return slots
    }
    return slots.toMutableList().apply {
        val temp = this[fromIndex]
        this[fromIndex] = this[toIndex]
        this[toIndex] = temp
    }
}

internal fun replaceGridSlot(
    slots: List<MangaGridSlot>,
    index: Int,
    replacement: MangaGridSlot,
): List<MangaGridSlot> {
    if (index !in slots.indices) return slots
    return slots.toMutableList().apply {
        this[index] = replacement
    }
}

internal fun resolveEffectiveRatioForLayout(
    layout: GridLayoutMode,
    currentRatio: GridAspectRatio,
): GridAspectRatio {
    return if (layout == GridLayoutMode.ARCHIVIST_INDEX && currentRatio == GridAspectRatio.SQUARE_1_1) {
        GridAspectRatio.FEED_4_5
    } else {
        currentRatio
    }
}

private val FILENAME_UNSAFE_REGEX = Regex("[^a-z0-9]+")

internal fun buildGridFilename(title: String, timestampMs: Long): String {
    val slug = title
        .lowercase()
        .replace(FILENAME_UNSAFE_REGEX, "-")
        .trim('-')
        .take(28)
        .trimEnd('-')
    return if (slug.isEmpty()) {
        "mochiku-3x3-$timestampMs"
    } else {
        "mochiku-3x3-$slug-$timestampMs"
    }
}
