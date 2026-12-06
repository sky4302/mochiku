package eu.kanade.presentation.more.profile

import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import io.kotest.matchers.floats.shouldBeWithinPercentageOf
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class MochikuStoryRecapTextTest {

    @Test
    fun `resolveCounterLineHeight scales fontSize proportionally when lineHeight is omitted`() {
        val lh24 = resolveCounterLineHeight(24.sp)
        val lh32 = resolveCounterLineHeight(32.sp)
        val lh46 = resolveCounterLineHeight(46.sp)
        val lh48 = resolveCounterLineHeight(48.sp)

        lh24.isSp shouldBe true
        lh24.value.shouldBeWithinPercentageOf(27.6f, 0.01)

        lh32.isSp shouldBe true
        lh32.value.shouldBeWithinPercentageOf(36.8f, 0.01)

        lh46.isSp shouldBe true
        lh46.value.shouldBeWithinPercentageOf(52.9f, 0.01)

        lh48.isSp shouldBe true
        lh48.value.shouldBeWithinPercentageOf(55.2f, 0.01)
    }

    @Test
    fun `resolveCounterLineHeight preserves explicit lineHeight and unspecified fontSize`() {
        resolveCounterLineHeight(fontSize = 48.sp, lineHeight = 54.sp) shouldBe 54.sp
        resolveCounterLineHeight(fontSize = TextUnit.Unspecified) shouldBe TextUnit.Unspecified
    }
}
