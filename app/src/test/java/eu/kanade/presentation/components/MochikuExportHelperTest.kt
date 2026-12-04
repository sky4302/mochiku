package eu.kanade.presentation.components

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import io.kotest.matchers.floats.shouldBeWithinPercentageOf
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class MochikuExportHelperTest {

    @Test
    fun `calculateHighResExportScale maps preview size to target PNG dimensions`() {
        val (sx, sy) = calculateHighResExportScale(
            previewSize = Size(800f, 1000f),
            targetSize = IntSize(1440, 1800),
        )
        sx.shouldBeWithinPercentageOf(1.8f, 0.01)
        sy.shouldBeWithinPercentageOf(1.8f, 0.01)

        val (storySx, storySy) = calculateHighResExportScale(
            previewSize = Size(540f, 960f),
            targetSize = IntSize(1080, 1920),
        )
        storySx shouldBe 2f
        storySy shouldBe 2f
    }

    @Test
    fun `calculateHighResExportScale guards degenerate preview dimensions`() {
        val (sx, sy) = calculateHighResExportScale(
            previewSize = Size.Zero,
            targetSize = IntSize(1440, 1800),
        )
        sx shouldBe 1440f
        sy shouldBe 1800f
    }
}
