package eu.kanade.presentation.reader.print

import io.kotest.matchers.floats.shouldBeWithinPercentageOf
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class PanelPrintModelsTest {

    @Test
    fun `PanelCropState clamps zoom and zeroes pan when unzoomed Fit Page`() {
        val base = PanelCropState()
        base.maxPanFraction() shouldBe 0f

        val pannedWhileFit = base.withPanDelta(dxFraction = 0.5f, dyFraction = -0.4f)
        pannedWhileFit.panXFraction shouldBe 0f
        pannedWhileFit.panYFraction shouldBe 0f

        val overZoomed = base.withZoom(5f)
        overZoomed.zoom shouldBe PanelCropState.MAX_ZOOM

        val underZoomed = base.withZoom(0.2f)
        underZoomed.zoom shouldBe PanelCropState.MIN_ZOOM
    }

    @Test
    fun `PanelCropState allows bounded panning when fillFrame or zoomed`() {
        val filled = PanelCropState().withFillFrame(true)
        filled.fillFrame shouldBe true
        filled.zoom.shouldBeWithinPercentageOf(1.25f, 0.01)

        val limit = filled.maxPanFraction()
        val panned = filled.withPanDelta(dxFraction = 10f, dyFraction = -10f)
        panned.panXFraction.shouldBeWithinPercentageOf(limit, 0.01)
        panned.panYFraction.shouldBeWithinPercentageOf(-limit, 0.01)

        // Zooming back down to 1.0f fit re-clamps existing pan offsets safely
        val reset = panned.copy(fillFrame = false).withZoom(1f)
        reset.panXFraction shouldBe 0f
        reset.panYFraction shouldBe 0f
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
}
