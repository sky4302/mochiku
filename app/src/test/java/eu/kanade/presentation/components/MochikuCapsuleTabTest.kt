package eu.kanade.presentation.components

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class MochikuCapsuleTabTest {

    @Test
    fun `zero width or empty tabs return null drag slot and zero hovered slot`() {
        computeCapsuleDragSlotFloat(pointerX = 50f, rowWidthPx = 0f, tabCount = 3) shouldBe null
        computeCapsuleDragSlotFloat(pointerX = 50f, rowWidthPx = 300f, tabCount = 0) shouldBe null
        resolveCapsuleHoveredSlot(pointerX = 50f, rowWidthPx = 0f, tabCount = 3) shouldBe 0
        resolveCapsuleHoveredSlot(pointerX = 50f, rowWidthPx = 300f, tabCount = 0) shouldBe 0
        resolveCapsuleTabIndex(dragSlotFloat = null, tabCount = 3) shouldBe null
        resolveCapsuleTabIndex(dragSlotFloat = 1f, tabCount = 0) shouldBe null
    }

    @Test
    fun `drag slot and hovered slot clamp cleanly across left and right bounds`() {
        val width = 300f
        computeCapsuleDragSlotFloat(-40f, width, 3) shouldBe 0f
        computeCapsuleDragSlotFloat(400f, width, 3) shouldBe 2f
        resolveCapsuleHoveredSlot(-40f, width, 3) shouldBe 0
        resolveCapsuleHoveredSlot(400f, width, 3) shouldBe 2
        resolveCapsuleTabIndex(-2f, 3) shouldBe 0
        resolveCapsuleTabIndex(5f, 3) shouldBe 2
    }

    @Test
    fun `slot midpoints map accurately across 3 and 4 tab capsule rows`() {
        val browseWidth = 300f
        resolveCapsuleTabIndex(computeCapsuleDragSlotFloat(50f, browseWidth, 3), 3) shouldBe 0
        resolveCapsuleTabIndex(computeCapsuleDragSlotFloat(150f, browseWidth, 3), 3) shouldBe 1
        resolveCapsuleTabIndex(computeCapsuleDragSlotFloat(250f, browseWidth, 3), 3) shouldBe 2
        resolveCapsuleHoveredSlot(50f, browseWidth, 3) shouldBe 0
        resolveCapsuleHoveredSlot(150f, browseWidth, 3) shouldBe 1
        resolveCapsuleHoveredSlot(250f, browseWidth, 3) shouldBe 2

        val dialogWidth = 400f
        resolveCapsuleTabIndex(computeCapsuleDragSlotFloat(50f, dialogWidth, 4), 4) shouldBe 0
        resolveCapsuleTabIndex(computeCapsuleDragSlotFloat(150f, dialogWidth, 4), 4) shouldBe 1
        resolveCapsuleTabIndex(computeCapsuleDragSlotFloat(250f, dialogWidth, 4), 4) shouldBe 2
        resolveCapsuleTabIndex(computeCapsuleDragSlotFloat(350f, dialogWidth, 4), 4) shouldBe 3
    }

    @Test
    fun `rtl mirrors drag slot and hovered index from right to left`() {
        val width = 300f
        resolveCapsuleHoveredSlot(280f, width, 3, isRtl = true) shouldBe 0
        resolveCapsuleHoveredSlot(150f, width, 3, isRtl = true) shouldBe 1
        resolveCapsuleHoveredSlot(20f, width, 3, isRtl = true) shouldBe 2
        resolveCapsuleTabIndex(computeCapsuleDragSlotFloat(280f, width, 3, isRtl = true), 3) shouldBe 0
        resolveCapsuleTabIndex(computeCapsuleDragSlotFloat(20f, width, 3, isRtl = true), 3) shouldBe 2
    }
}
