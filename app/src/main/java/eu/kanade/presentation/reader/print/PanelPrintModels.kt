package eu.kanade.presentation.reader.print

enum class PanelPrintStyle {
    GALLERY_MATTE,
    ZINE_EDITORIAL,
    CONTACT_SHEET,
}

enum class PanelPrintFinish {
    PURE_INK,
    WARM_PAPER,
    AUTO_TINT,
}

enum class PanelPrintRatio(
    val ratio: Float,
    val widthPx: Int,
    val heightPx: Int,
    val chipLabel: String,
) {
    FEED_4_5(4f / 5f, 1080, 1350, "4:5 Feed"),
    SQUARE_1_1(1f, 1080, 1080, "1:1 Square"),
    STORY_9_16(9f / 16f, 1080, 1920, "9:16 Story"),
}

data class PanelPrintMetadata(
    val mangaTitle: String,
    val author: String?,
    val chapterName: String,
    val pageLabel: String,
)

data class PanelCropState(
    val zoom: Float = MIN_ZOOM,
    val panXFraction: Float = 0f,
    val panYFraction: Float = 0f,
    val fillFrame: Boolean = false,
) {
    fun maxPanFraction(): Float {
        return ((zoom - 1f) * 0.48f + if (fillFrame) 0.25f else 0f).coerceAtLeast(0f)
    }

    fun withZoom(targetZoom: Float): PanelCropState {
        return clamped(targetZoom, panXFraction, panYFraction, fillFrame)
    }

    fun withPanDelta(dxFraction: Float, dyFraction: Float): PanelCropState {
        return clamped(zoom, panXFraction + dxFraction, panYFraction + dyFraction, fillFrame)
    }

    fun withFillFrame(fill: Boolean): PanelCropState {
        val nextZoom = if (fill && zoom < 1.25f) 1.25f else zoom
        return clamped(nextZoom, panXFraction, panYFraction, fill)
    }

    companion object {
        const val MIN_ZOOM = 1f
        const val MAX_ZOOM = 3f

        fun clamped(
            zoom: Float,
            panXFraction: Float,
            panYFraction: Float,
            fillFrame: Boolean,
        ): PanelCropState {
            val safeZoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
            val limit = ((safeZoom - 1f) * 0.48f + if (fillFrame) 0.25f else 0f).coerceAtLeast(0f)
            return PanelCropState(
                zoom = safeZoom,
                panXFraction = panXFraction.coerceIn(-limit, limit),
                panYFraction = panYFraction.coerceIn(-limit, limit),
                fillFrame = fillFrame,
            )
        }
    }
}

internal fun formatPrintReference(
    chapterName: String,
    pageLabel: String,
    hideChapter: Boolean,
): String {
    if (hideChapter) return "MOCHIKU ARCHIVE"
    val parts = listOf(chapterName.trim(), pageLabel.trim()).filter { it.isNotEmpty() }
    return if (parts.isEmpty()) "MOCHIKU PRINT" else parts.joinToString(" · ")
}

private val PRINT_SLUG_REGEX = Regex("[^a-z0-9]+")

internal fun buildPanelPrintFilename(
    mangaTitle: String,
    pageLabel: String,
    hideChapter: Boolean,
    timestampMs: Long,
): String {
    val rawTitle = mangaTitle.lowercase().replace(PRINT_SLUG_REGEX, "-").trim('-').take(24).trimEnd('-')
    val rawPage = if (hideChapter) {
        ""
    } else {
        pageLabel.lowercase().replace(PRINT_SLUG_REGEX, "-").trim('-').take(12).trimEnd('-')
    }
    return listOf("mochiku-print", rawTitle, rawPage, timestampMs.toString())
        .filter { it.isNotEmpty() }
        .joinToString("-")
}
