package eu.kanade.presentation.reader.print

import androidx.compose.ui.unit.IntSize
import eu.kanade.presentation.components.ExportSnapshot
import eu.kanade.presentation.components.exportSlug
import kotlin.math.roundToInt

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
    FEED_4_5(4f / 5f, 1440, 1800, "4:5 Feed"),
    SQUARE_1_1(1f, 1440, 1440, "1:1 Square"),
    STORY_9_16(9f / 16f, 1440, 2560, "9:16 Story"),
}

data class PanelPrintMetadata(
    val mangaTitle: String,
    val author: String?,
    val chapterName: String,
    val pageLabel: String,
)

data class CropBounds(
    val baseWidthRatio: Float,
    val baseHeightRatio: Float,
    val maxPanXFraction: Float,
    val maxPanYFraction: Float,
)

data class ChapterWindowSpec(
    val imageWidth: Int,
    val imageHeight: Int,
    val windowStartY: Int,
    val windowHeight: Int,
    val isWindowedChapter: Boolean,
) {
    val windowEndY: Int
        get() = (windowStartY + windowHeight).coerceAtMost(imageHeight)

    val sliceAspect: Float
        get() = if (imageWidth > 0 && windowHeight > 0) {
            imageWidth.toFloat() / windowHeight.toFloat()
        } else {
            1f
        }

    val startFraction: Float
        get() {
            val maxStart = (imageHeight - windowHeight).coerceAtLeast(0)
            return if (maxStart == 0) 0f else (windowStartY.toFloat() / maxStart.toFloat()).coerceIn(0f, 1f)
        }

    fun withStartFraction(fraction: Float): ChapterWindowSpec {
        if (!isWindowedChapter) return this
        val maxStart = (imageHeight - windowHeight).coerceAtLeast(0)
        val nextStart = (fraction.coerceIn(0f, 1f) * maxStart).roundToInt().coerceIn(0, maxStart)
        return copy(windowStartY = nextStart)
    }
}

data class PanelCropState(
    val zoom: Float = MIN_ZOOM,
    val panXFraction: Float = 0f,
    val panYFraction: Float = 0f,
    val fillFrame: Boolean = false,
) {
    fun withZoom(
        targetZoom: Float,
        sliceAspect: Float,
        frameAspect: Float,
    ): PanelCropState {
        val safeTarget = targetZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val scaleDelta = if (zoom > 0f) safeTarget / zoom else 1f
        return clamped(
            zoom = safeTarget,
            panXFraction = panXFraction * scaleDelta,
            panYFraction = panYFraction * scaleDelta,
            fillFrame = fillFrame,
            sliceAspect = sliceAspect,
            frameAspect = frameAspect,
        )
    }

    fun withPanDelta(
        dxFraction: Float,
        dyFraction: Float,
        sliceAspect: Float,
        frameAspect: Float,
    ): PanelCropState {
        return clamped(
            zoom = zoom,
            panXFraction = panXFraction + dxFraction,
            panYFraction = panYFraction + dyFraction,
            fillFrame = fillFrame,
            sliceAspect = sliceAspect,
            frameAspect = frameAspect,
        )
    }

    fun withFillFrame(
        fill: Boolean,
        sliceAspect: Float,
        frameAspect: Float,
    ): PanelCropState {
        return clamped(
            zoom = zoom,
            panXFraction = panXFraction,
            panYFraction = panYFraction,
            fillFrame = fill,
            sliceAspect = sliceAspect,
            frameAspect = frameAspect,
        )
    }

    fun applyGestureTransform(
        panDxFraction: Float,
        panDyFraction: Float,
        zoomChange: Float,
        focalXFromCenter: Float,
        focalYFromCenter: Float,
        sliceAspect: Float,
        frameAspect: Float,
    ): PanelCropState {
        val safeFactor = if (zoomChange.isFinite() && zoomChange > 0f) zoomChange else 1f
        val safeZoom = (zoom * safeFactor).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val scaleDelta = if (zoom > 0f) safeZoom / zoom else 1f
        val safeFocalX = if (focalXFromCenter.isFinite()) focalXFromCenter else 0f
        val safeFocalY = if (focalYFromCenter.isFinite()) focalYFromCenter else 0f
        val safeDx = if (panDxFraction.isFinite()) panDxFraction else 0f
        val safeDy = if (panDyFraction.isFinite()) panDyFraction else 0f

        val nextPanX = (panXFraction - safeFocalX) * scaleDelta + safeFocalX + safeDx
        val nextPanY = (panYFraction - safeFocalY) * scaleDelta + safeFocalY + safeDy
        return clamped(
            zoom = safeZoom,
            panXFraction = nextPanX,
            panYFraction = nextPanY,
            fillFrame = fillFrame,
            sliceAspect = sliceAspect,
            frameAspect = frameAspect,
        )
    }

    fun withVerticalScrollFraction(
        topToBottomFraction: Float,
        sliceAspect: Float,
        frameAspect: Float,
    ): PanelCropState {
        val bounds = computeCropBounds(sliceAspect, frameAspect, zoom, fillFrame)
        val clampedScroll = topToBottomFraction.coerceIn(0f, 1f)
        val targetPanY = (1f - 2f * clampedScroll) * bounds.maxPanYFraction
        return clamped(
            zoom = zoom,
            panXFraction = panXFraction,
            panYFraction = targetPanY,
            fillFrame = fillFrame,
            sliceAspect = sliceAspect,
            frameAspect = frameAspect,
        )
    }

    fun verticalScrollFraction(sliceAspect: Float, frameAspect: Float): Float {
        val bounds = computeCropBounds(sliceAspect, frameAspect, zoom, fillFrame)
        if (bounds.maxPanYFraction <= 0.0001f) return 0.5f
        return ((1f - panYFraction / bounds.maxPanYFraction) * 0.5f).coerceIn(0f, 1f)
    }

    fun clampedToBounds(sliceAspect: Float, frameAspect: Float): PanelCropState {
        return clamped(zoom, panXFraction, panYFraction, fillFrame, sliceAspect, frameAspect)
    }

    companion object {
        const val MIN_ZOOM = 1f
        const val MAX_ZOOM = 8f
        const val LONG_STRIP_ASPECT_THRESHOLD = 2.2f
        const val MAX_GPU_TILE_HEIGHT_PX = 2048
        const val MIN_WINDOW_HEIGHT_PX = 2800
        const val MAX_WINDOW_HEIGHT_PX = 4096
        const val MAX_FULL_STRIP_HEIGHT_PX = 6144
        const val MAX_ARTWORK_WIDTH_PX = 2048
        const val EXPORT_MAX_ARTWORK_WIDTH_PX = 4096

        fun clamped(
            zoom: Float,
            panXFraction: Float,
            panYFraction: Float,
            fillFrame: Boolean,
            sliceAspect: Float = 1f,
            frameAspect: Float = 1f,
        ): PanelCropState {
            val safeZoom = (if (zoom.isFinite()) zoom else MIN_ZOOM).coerceIn(MIN_ZOOM, MAX_ZOOM)
            val bounds = computeCropBounds(
                imageAspect = sliceAspect,
                frameAspect = frameAspect,
                zoom = safeZoom,
                fillFrame = fillFrame,
            )
            val safePanX = if (panXFraction.isFinite()) panXFraction else 0f
            val safePanY = if (panYFraction.isFinite()) panYFraction else 0f
            return PanelCropState(
                zoom = safeZoom,
                panXFraction = safePanX.coerceIn(-bounds.maxPanXFraction, bounds.maxPanXFraction),
                panYFraction = safePanY.coerceIn(-bounds.maxPanYFraction, bounds.maxPanYFraction),
                fillFrame = fillFrame,
            )
        }
    }
}

internal fun isLongStripImage(width: Int, height: Int): Boolean {
    return width > 0 && height > 0 && height.toFloat() / width.toFloat() >= PanelCropState.LONG_STRIP_ASPECT_THRESHOLD
}

internal fun computeCropBounds(
    imageAspect: Float,
    frameAspect: Float,
    zoom: Float,
    fillFrame: Boolean,
): CropBounds {
    val safeImg = if (imageAspect.isFinite() && imageAspect > 0f) imageAspect else 1f
    val safeFrame = if (frameAspect.isFinite() && frameAspect > 0f) frameAspect else 1f
    val safeZoom = (if (zoom.isFinite()) zoom else PanelCropState.MIN_ZOOM)
        .coerceIn(PanelCropState.MIN_ZOOM, PanelCropState.MAX_ZOOM)

    val (wRatio, hRatio) = if (fillFrame) {
        if (safeImg > safeFrame) {
            (safeImg / safeFrame) to 1f
        } else {
            1f to (safeFrame / safeImg)
        }
    } else {
        if (safeImg > safeFrame) {
            1f to (safeFrame / safeImg)
        } else {
            (safeImg / safeFrame) to 1f
        }
    }
    return CropBounds(
        baseWidthRatio = wRatio,
        baseHeightRatio = hRatio,
        maxPanXFraction = ((wRatio * safeZoom - 1f) / 2f).coerceAtLeast(0f),
        maxPanYFraction = ((hRatio * safeZoom - 1f) / 2f).coerceAtLeast(0f),
    )
}

internal fun computeChapterWindow(
    imageWidth: Int,
    imageHeight: Int,
    focusYFraction: Float = 0f,
): ChapterWindowSpec {
    if (imageWidth <= 0 || imageHeight <= 0) {
        return ChapterWindowSpec(
            imageWidth = 1,
            imageHeight = 1,
            windowStartY = 0,
            windowHeight = 1,
            isWindowedChapter = false,
        )
    }

    val isWindowed = isLongStripImage(imageWidth, imageHeight) &&
        imageHeight > PanelCropState.MAX_FULL_STRIP_HEIGHT_PX
    if (!isWindowed) {
        return ChapterWindowSpec(
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            windowStartY = 0,
            windowHeight = imageHeight,
            isWindowedChapter = false,
        )
    }

    val targetWindowH = (imageWidth * 4)
        .coerceIn(PanelCropState.MIN_WINDOW_HEIGHT_PX, PanelCropState.MAX_WINDOW_HEIGHT_PX)
        .coerceAtMost(imageHeight)
    val maxStart = (imageHeight - targetWindowH).coerceAtLeast(0)
    val clampedFocus = focusYFraction.coerceIn(0f, 1f)
    val targetCenterY = clampedFocus * imageHeight
    val startY = (targetCenterY - targetWindowH / 2f).roundToInt().coerceIn(0, maxStart)

    return ChapterWindowSpec(
        imageWidth = imageWidth,
        imageHeight = imageHeight,
        windowStartY = startY,
        windowHeight = targetWindowH,
        isWindowedChapter = true,
    )
}

internal fun initialCropForSlice(
    windowSpec: ChapterWindowSpec,
    focusYFraction: Float,
    frameAspect: Float,
): PanelCropState {
    if (!isLongStripImage(windowSpec.imageWidth, windowSpec.imageHeight)) {
        return PanelCropState(zoom = PanelCropState.MIN_ZOOM, panXFraction = 0f, panYFraction = 0f, fillFrame = false)
    }

    val targetWorldY = focusYFraction.coerceIn(0f, 1f) * windowSpec.imageHeight
    val localFocus = ((targetWorldY - windowSpec.windowStartY) / windowSpec.windowHeight.coerceAtLeast(1).toFloat())
        .coerceIn(0f, 1f)
    val bounds = computeCropBounds(
        imageAspect = windowSpec.sliceAspect,
        frameAspect = frameAspect,
        zoom = PanelCropState.MIN_ZOOM,
        fillFrame = true,
    )
    val desiredPanY = (0.5f - localFocus) * bounds.baseHeightRatio
    return PanelCropState.clamped(
        zoom = PanelCropState.MIN_ZOOM,
        panXFraction = 0f,
        panYFraction = desiredPanY,
        fillFrame = true,
        sliceAspect = windowSpec.sliceAspect,
        frameAspect = frameAspect,
    )
}

internal fun stepChapterWindow(
    windowSpec: ChapterWindowSpec,
    crop: PanelCropState,
    frameAspect: Float,
    stepDirection: Int,
): Pair<ChapterWindowSpec, PanelCropState> {
    if (!windowSpec.isWindowedChapter || stepDirection == 0) return windowSpec to crop

    val sliceAspect = windowSpec.sliceAspect
    val oldBounds = computeCropBounds(sliceAspect, frameAspect, crop.zoom, crop.fillFrame)
    val effectiveScaleY = (oldBounds.baseHeightRatio * crop.zoom).coerceAtLeast(0.0001f)
    val oldCenterInSlice = 0.5f - crop.panYFraction / effectiveScaleY
    val worldCenterY = windowSpec.windowStartY + oldCenterInSlice * windowSpec.windowHeight

    val stepPx = (windowSpec.windowHeight * 0.5f).roundToInt().coerceAtLeast(1)
    val maxStart = (windowSpec.imageHeight - windowSpec.windowHeight).coerceAtLeast(0)
    val nextStartY = (windowSpec.windowStartY + stepDirection * stepPx).coerceIn(0, maxStart)
    if (nextStartY == windowSpec.windowStartY) return windowSpec to crop

    val nextWindow = windowSpec.copy(windowStartY = nextStartY)
    val newBounds = computeCropBounds(nextWindow.sliceAspect, frameAspect, crop.zoom, crop.fillFrame)
    val newLocalFocus = ((worldCenterY - nextStartY) / nextWindow.windowHeight.coerceAtLeast(1).toFloat())
        .coerceIn(0f, 1f)
    val preservedPanY = (0.5f - newLocalFocus) * newBounds.baseHeightRatio * crop.zoom
    val nextCrop = PanelCropState.clamped(
        zoom = crop.zoom,
        panXFraction = crop.panXFraction,
        panYFraction = preservedPanY,
        fillFrame = crop.fillFrame,
        sliceAspect = nextWindow.sliceAspect,
        frameAspect = frameAspect,
    )
    return nextWindow to nextCrop
}

internal fun viewportCenterWorldY(
    windowSpec: ChapterWindowSpec,
    crop: PanelCropState,
    frameAspect: Float,
): Int {
    val bounds = computeCropBounds(windowSpec.sliceAspect, frameAspect, crop.zoom, crop.fillFrame)
    val effectiveScaleY = (bounds.baseHeightRatio * crop.zoom).coerceAtLeast(0.0001f)
    val centerInSlice = (0.5f - crop.panYFraction / effectiveScaleY).coerceIn(0f, 1f)
    return (windowSpec.windowStartY + centerInSlice * windowSpec.windowHeight)
        .roundToInt()
        .coerceIn(0, windowSpec.imageHeight.coerceAtLeast(1))
}

internal fun calculateArtworkSampleSize(
    imageWidth: Int,
    maxWidthPx: Int = PanelCropState.MAX_ARTWORK_WIDTH_PX,
    multiplier: Int = 1,
): Int {
    if (imageWidth <= 0) return multiplier.coerceAtLeast(1)
    var sample = 1
    while (imageWidth / (sample * 2) >= maxWidthPx && imageWidth / sample > maxWidthPx * 2) {
        sample *= 2
    }
    if (imageWidth / sample > maxWidthPx) {
        sample *= 2
    }
    return (sample * multiplier.coerceAtLeast(1)).coerceAtLeast(1)
}

internal fun buildSliceTileRanges(
    windowStartY: Int,
    windowEndY: Int,
    maxTileHeightPx: Int = PanelCropState.MAX_GPU_TILE_HEIGHT_PX,
): List<IntRange> {
    if (windowEndY <= windowStartY || maxTileHeightPx <= 0) return emptyList()
    val ranges = mutableListOf<IntRange>()
    var cursor = windowStartY
    while (cursor < windowEndY) {
        val nextEnd = (cursor + maxTileHeightPx).coerceAtMost(windowEndY)
        ranges += cursor until nextEnd
        cursor = nextEnd
    }
    return ranges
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

// KMK -->
internal fun printExportSnapshot(
    mangaTitle: String,
    pageLabel: String,
    hideChapter: Boolean,
    ratio: PanelPrintRatio,
): ExportSnapshot {
    val title = exportSlug(mangaTitle, 24)
    val page = if (hideChapter) "" else exportSlug(pageLabel, 12)
    val prefix = listOf("mochiku-print", title, page).filter { it.isNotEmpty() }.joinToString("-")
    return ExportSnapshot(IntSize(ratio.widthPx, ratio.heightPx), "Prints", prefix)
}
// KMK <--
