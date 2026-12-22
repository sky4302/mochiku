// KMK -->
package eu.kanade.presentation.components

import kotlin.math.roundToInt

internal enum class SelectorStyle { Navigation, Tabs }

internal data class CapsuleLayout(val keys: List<*>, val width: Int, val rtl: Boolean) {
    fun canDrag(style: SelectorStyle) =
        width > 0 && keys.isNotEmpty() && (style == SelectorStyle.Navigation || keys.size > 1)

    fun visibleIndex(selected: Int, motion: CapsuleMotion?): Int? =
        (motion?.index ?: selected).takeIf { it in keys.indices }

    fun bounds(start: Float, end: Float, gap: Float, inset: Float): Pair<Float, Float> {
        val step = (width + gap) / keys.size
        val left = minOf(start, end) * step + inset
        val right = (maxOf(start, end) + 1f) * step - gap - inset
        return if (rtl) (width - right) to (width - left) else left to right
    }
}

internal data class CapsuleMotion(val position: Float, val pulse: Boolean) {
    val index get() = position.roundToInt()
}

internal class CapsuleGesture(private val style: SelectorStyle) {
    private var active: CapsuleLayout? = null
    private var hovered: Int? = null

    fun start(layout: CapsuleLayout, x: Float): CapsuleMotion? {
        cancel()
        if (!layout.canDrag(style)) return null
        active = layout
        return move(layout, x)
    }

    fun move(layout: CapsuleLayout, x: Float): CapsuleMotion? {
        if (active != layout || !x.isFinite()) {
            cancel()
            return null
        }
        val logicalX = if (layout.rtl) layout.width - x else x
        val position = (logicalX / (layout.width.toFloat() / layout.keys.size) - 0.5f)
            .coerceIn(0f, layout.keys.lastIndex.toFloat())
        val index = position.roundToInt()
        val pulse = hovered != index
        hovered = index
        return CapsuleMotion(position, pulse)
    }

    fun release(layout: CapsuleLayout, selectedIndex: Int): Int? {
        val target = hovered.takeIf { active == layout }
        cancel()
        return target.takeUnless { style == SelectorStyle.Tabs && it == selectedIndex }
    }

    fun cancel() {
        active = null
        hovered = null
    }
}
// KMK <--
