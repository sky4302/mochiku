// KMK -->
package eu.kanade.presentation.components

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class MochikuCapsuleTabTest {
    private val row = CapsuleLayout(listOf("a", "b", "c"), 300, false)
    private val nav = CapsuleGesture(SelectorStyle.Navigation)

    @Test
    fun `missing selection stays hidden unless the user previews a valid slot`() {
        row.visibleIndex(-1, null) shouldBe null
        row.visibleIndex(3, null) shouldBe null
        row.visibleIndex(-1, nav.start(row, 150f)) shouldBe 1
        row.visibleIndex(2, null) shouldBe 2
    }

    @Test
    fun `mirrored drag previews and commits the visible slot once`() {
        for (rtl in listOf(false, true)) {
            for (count in 3..4) {
                val layout = CapsuleLayout((1..count).toList(), count * 100, rtl)
                repeat(count) { index ->
                    val x = index * 100 + 50f
                    val preview = nav.start(layout, if (rtl) layout.width - x else x)
                    preview?.position shouldBe index.toFloat()
                    nav.release(layout, -1) shouldBe index
                    nav.release(layout, -1) shouldBe null
                }
            }
        }
    }

    @Test
    fun `empty unmeasured and single text rows ignore drag`() {
        nav.start(row.copy(width = 0), 50f) shouldBe null
        nav.start(row.copy(keys = emptyList<String>()), 50f) shouldBe null
        CapsuleGesture(SelectorStyle.Tabs).start(row.copy(keys = listOf("a")), 50f) shouldBe null
        nav.release(row, 0) shouldBe null
    }

    @Test
    fun `pulse on start and crossings only and clamp outside row`() {
        val first = nav.start(row, -40f)
        first shouldBe CapsuleMotion(0f, true)
        nav.move(row, 75f) shouldBe CapsuleMotion(0.25f, false)
        nav.move(row, 100f) shouldBe CapsuleMotion(0.5f, true)
        nav.move(row, 400f) shouldBe CapsuleMotion(2f, true)
        first?.position shouldBe 0f
        nav.release(row, 0) shouldBe 2
    }

    @Test
    fun `only navigation reselects on release`() {
        val tabs = CapsuleGesture(SelectorStyle.Tabs)
        for (gesture in listOf(nav, tabs)) {
            gesture.start(row, 150f)
            gesture.release(row, 1) shouldBe if (gesture === nav) 1 else null
        }
        tabs.start(row, 150f)
        tabs.release(row, 0) shouldBe 1
    }

    @Test
    fun `cancel and layout changes invalidate the entire gesture`() {
        nav.start(row, 50f)
        nav.cancel()
        nav.release(row, 1) shouldBe null
        for (changed in listOf(row.copy(width = 200), row.copy(rtl = true), row.copy(keys = row.keys.reversed()))) {
            nav.start(row, 50f)
            nav.release(changed, 1) shouldBe null
            nav.start(row, 50f)
            nav.move(changed, 150f) shouldBe null
            nav.move(row, 150f) shouldBe null
            nav.release(row, 1) shouldBe null
        }
    }

    @Test
    fun `mirrored spring bounds include spacing and edge inset`() {
        row.bounds(0f, 1f, gap = 6f, inset = 2f) shouldBe (2f to 196f)
        row.copy(rtl = true).bounds(0f, 1f, gap = 6f, inset = 2f) shouldBe (104f to 298f)
    }
}
// KMK <--
