package eu.kanade.presentation.reader.print

import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.floats.shouldBeWithinPercentageOf
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class PanelPrintModelsTest {

    @Test
    fun `PanelCropState clamps zoom up to 8x and keeps Fit bounds tight when unzoomed`() {
        val sliceAspect = 2f / 3f
        val frameAspect = 4f / 5f
        val base = PanelCropState()

        val pannedWhileFit = base.withPanDelta(
            dxFraction = 0.5f,
            dyFraction = -0.4f,
            sliceAspect = sliceAspect,
            frameAspect = frameAspect,
        )
        pannedWhileFit.panXFraction shouldBe 0f
        pannedWhileFit.panYFraction shouldBe 0f

        val overZoomed = base.withZoom(15f, sliceAspect, frameAspect)
        overZoomed.zoom shouldBe PanelCropState.MAX_ZOOM

        val underZoomed = base.withZoom(0.2f, sliceAspect, frameAspect)
        underZoomed.zoom shouldBe PanelCropState.MIN_ZOOM
    }

    @Test
    fun `computeChapterWindow keeps 1-page full chapter strip inside GPU-safe window centered on anchor`() {
        val window = computeChapterWindow(
            imageWidth = 800,
            imageHeight = 80_000,
            focusYFraction = 0.62f,
        )
        window.isWindowedChapter.shouldBeTrue()
        window.windowHeight shouldBe 3200
        window.windowStartY shouldBe 48_000
        window.windowEndY shouldBe 51_200

        val crop = initialCropForSlice(window, focusYFraction = 0.62f, frameAspect = 0.8f)
        crop.fillFrame.shouldBeTrue()
        crop.zoom shouldBe 1f
        crop.panYFraction.shouldBeWithinPercentageOf(0f, 0.5)

        val tileRanges = buildSliceTileRanges(window.windowStartY, window.windowEndY)
        tileRanges.size shouldBe 2
        tileRanges.forEach { range ->
            (range.last - range.first + 1) shouldBeLessThanOrEqual PanelCropState.MAX_GPU_TILE_HEIGHT_PX
        }
    }

    @Test
    fun `initialCropForSlice opens medium tall webtoon in top-anchored width fit and covers full scroll range`() {
        val window = computeChapterWindow(
            imageWidth = 800,
            imageHeight = 6_000,
            focusYFraction = 0f,
        )
        window.isWindowedChapter.shouldBeFalse()

        val frameAspect = 0.8f // sliceAspect = 800/6000 = 0.1333 -> baseHeightRatio = 6.0 -> maxPanY = 2.5
        val bounds = computeCropBounds(window.sliceAspect, frameAspect, zoom = 1f, fillFrame = true)
        bounds.maxPanYFraction.shouldBeWithinPercentageOf(2.5f, 0.1)

        val initial = initialCropForSlice(window, focusYFraction = 0f, frameAspect = frameAspect)
        initial.fillFrame.shouldBeTrue()
        initial.panYFraction.shouldBeWithinPercentageOf(2.5f, 0.1)
        initial.verticalScrollFraction(window.sliceAspect, frameAspect).shouldBeWithinPercentageOf(0f, 0.1)

        val bottom = initial.withVerticalScrollFraction(1f, window.sliceAspect, frameAspect)
        bottom.panYFraction.shouldBeWithinPercentageOf(-2.5f, 0.1)
    }

    @Test
    fun `stepChapterWindow maintains world Y continuity across 50 percent overlap steps`() {
        val frameAspect = 0.8f
        val startWindow = computeChapterWindow(imageWidth = 800, imageHeight = 80_000, focusYFraction = 0.4f)
        val startCrop = initialCropForSlice(startWindow, focusYFraction = 0.4f, frameAspect = frameAspect)
            .withVerticalScrollFraction(0.85f, startWindow.sliceAspect, frameAspect)

        val beforeWorldY = viewportCenterWorldY(startWindow, startCrop, frameAspect)
        val (nextWindow, nextCrop) = stepChapterWindow(startWindow, startCrop, frameAspect, stepDirection = 1)

        nextWindow.windowStartY shouldBe startWindow.windowStartY + 1600
        val afterWorldY = viewportCenterWorldY(nextWindow, nextCrop, frameAspect)
        kotlin.math.abs(afterWorldY - beforeWorldY) shouldBeLessThanOrEqual 2
    }

    @Test
    fun `applyGestureTransform keeps pinch focal point fixed under centroid`() {
        val sliceAspect = 2f / 3f
        val frameAspect = 4f / 5f
        val start = PanelCropState(zoom = 1f, panXFraction = 0f, panYFraction = 0f, fillFrame = false)

        val zoomed = start.applyGestureTransform(
            panDxFraction = 0f,
            panDyFraction = 0f,
            zoomChange = 2f,
            focalXFromCenter = 0.25f,
            focalYFromCenter = 0.15f,
            sliceAspect = sliceAspect,
            frameAspect = frameAspect,
        )
        zoomed.zoom.shouldBeWithinPercentageOf(2f, 0.01)
        zoomed.panXFraction.shouldBeWithinPercentageOf(-0.25f, 0.5)
        zoomed.panYFraction.shouldBeWithinPercentageOf(-0.15f, 0.5)
    }

    @Test
    fun `formatPrintReference hides chapter details when spoiler guard active`() {
        formatPrintReference("Ch. 79", "P. 14", hideChapter = false) shouldBe "Ch. 79 · P. 14"
        formatPrintReference("Ch. 79", "", hideChapter = false) shouldBe "Ch. 79"
        formatPrintReference("", "", hideChapter = false) shouldBe "MOCHIKU PRINT"
        formatPrintReference("Ch. 79", "P. 14", hideChapter = true) shouldBe "MOCHIKU ARCHIVE"
    }

    @Test
    fun `buildPanelPrintFilename omits spoiler chapter info when hidden and handles cjk safely`() {
        buildPanelPrintFilename(
            mangaTitle = "Witch Hat Atelier",
            pageLabel = "P. 14",
            hideChapter = false,
            timestampMs = 1000L,
        ) shouldBe "mochiku-print-witch-hat-atelier-p-14-1000"

        buildPanelPrintFilename(
            mangaTitle = "Witch Hat Atelier",
            pageLabel = "P. 14-15",
            hideChapter = true,
            timestampMs = 1000L,
        ) shouldBe "mochiku-print-witch-hat-atelier-1000"

        buildPanelPrintFilename(
            mangaTitle = "とんがり帽子のアトリエ",
            pageLabel = "P. 1",
            hideChapter = true,
            timestampMs = 55L,
        ) shouldBe "mochiku-print-55"
    }

    @Test
    fun `PanelPrintRatio targets high-resolution 1440px export dimensions`() {
        PanelPrintRatio.FEED_4_5.widthPx shouldBe 1440
        PanelPrintRatio.FEED_4_5.heightPx shouldBe 1800
        PanelPrintRatio.SQUARE_1_1.widthPx shouldBe 1440
        PanelPrintRatio.SQUARE_1_1.heightPx shouldBe 1440
        PanelPrintRatio.STORY_9_16.widthPx shouldBe 1440
        PanelPrintRatio.STORY_9_16.heightPx shouldBe 2560
    }
}
