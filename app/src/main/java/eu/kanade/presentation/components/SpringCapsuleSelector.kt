// KMK -->
package eu.kanade.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.launch

internal enum class CapsuleStyle { Navigation, ContinueReading }

@Composable
internal fun FrostedCapsule(
    hazeState: HazeState?,
    style: CapsuleStyle,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val navigation = style == CapsuleStyle.Navigation
    val colorScheme = MaterialTheme.colorScheme
    val isDarkSurface = colorScheme.surface.luminance() < 0.5f
    val containerColor = colorScheme.surfaceContainer.copy(alpha = if (isDarkSurface) 0.70f else 0.84f)
    val shape = RoundedCornerShape(50)
    val surface = modifier
        .fillMaxWidth()
        .height(if (navigation) 58.dp else 50.dp)
        .shadow(
            elevation = if (navigation) 10.dp else 8.dp,
            shape = shape,
            spotColor = colorScheme.scrim.copy(alpha = if (navigation) 0.35f else 0.30f),
            ambientColor = colorScheme.scrim.copy(alpha = if (navigation) 0.20f else 0.18f),
        )
        .clip(shape)
        .then(
            if (hazeState != null) {
                Modifier.hazeEffect(
                    state = hazeState,
                    style = HazeStyle(
                        backgroundColor = Color.Transparent,
                        tint = HazeDefaults.tint(containerColor),
                        blurRadius = 24.dp,
                    ),
                )
            } else {
                Modifier
            },
        )
    val color = if (hazeState != null) Color.Transparent else containerColor
    val border = BorderStroke(
        1.dp,
        Brush.verticalGradient(
            listOf(
                if (isDarkSurface) Color.White.copy(alpha = 0.22f) else colorScheme.outlineVariant.copy(alpha = 0.55f),
                colorScheme.outlineVariant.copy(alpha = if (isDarkSurface) 0.35f else 0.45f),
            ),
        ),
    )
    if (onClick == null) {
        Surface(modifier = surface, shape = shape, color = color, border = border, content = content)
    } else {
        Surface(onClick = onClick, modifier = surface, shape = shape, color = color, border = border, content = content)
    }
}

private val TabSlotGap = 4.dp

@Composable
internal fun <T> SpringCapsuleSelector(
    items: List<T>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    style: SelectorStyle,
    content: @Composable (item: T, index: Int, selected: Boolean) -> Unit,
) {
    if (items.isEmpty()) return
    val navigation = style == SelectorStyle.Navigation
    val haptic = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentSelection by rememberUpdatedState(selectedIndex)
    val currentSelect by rememberUpdatedState(onSelect)
    var width by remember { mutableIntStateOf(0) }
    val layout = CapsuleLayout(items.toList(), width, rtl)
    var motion by remember(layout, style) { mutableStateOf<CapsuleMotion?>(null) }
    val visualIndex = layout.visibleIndex(selectedIndex, motion)
    val padding = if (navigation) {
        Modifier.fillMaxSize().padding(horizontal = 6.dp)
    } else {
        Modifier.fillMaxWidth().padding(4.dp)
    }

    fun pulse() = haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

    Row(
        modifier = padding
            .onSizeChanged { width = it.width }
            .pointerInput(layout, style, haptic) {
                if (!layout.canDrag(style)) return@pointerInput
                val gesture = CapsuleGesture(style)
                // Measurement can change before Compose restarts this pointer handler.
                fun measuredLayout() = if (layout.width == width) layout else layout.copy(width = width)

                fun preview(next: CapsuleMotion?) {
                    motion = next
                    if (next?.pulse == true) pulse()
                }
                try {
                    detectHorizontalDragGestures(
                        onDragStart = { preview(gesture.start(layout, it.x)) },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            preview(gesture.move(measuredLayout(), change.position.x))
                        },
                        onDragEnd = {
                            motion = null
                            gesture.release(measuredLayout(), currentSelection)?.let(currentSelect)
                        },
                        onDragCancel = {
                            gesture.cancel()
                            motion = null
                        },
                    )
                } finally {
                    motion = null
                }
            }
            .capsuleHighlight(layout, visualIndex, motion?.position, navigation),
        horizontalArrangement = Arrangement.spacedBy(if (navigation) 0.dp else TabSlotGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, item ->
            val selected = visualIndex == index
            val scale by animateFloatAsState(
                targetValue = when {
                    !selected -> 1f
                    navigation -> if (motion != null) 1.18f else 1.08f
                    motion != null -> 1.05f
                    else -> 1f
                },
                animationSpec = spring(dampingRatio = 0.7f, stiffness = 600f),
                label = "capsuleScale",
            )
            val scaling = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            val click = {
                pulse()
                currentSelect(index)
            }
            val action = if (navigation) {
                val source = remember { MutableInteractionSource() }
                Modifier.fillMaxHeight().clip(CircleShape).then(scaling)
                    .pressBounce(source)
                    .clickable(interactionSource = source, indication = null, onClick = click)
            } else {
                Modifier.clip(CircleShape).clickable(onClick = click).then(scaling)
            }
            Box(modifier = Modifier.weight(1f).then(action), contentAlignment = Alignment.Center) {
                content(item, index, selected)
            }
        }
    }
}

private val HighlightLead = spring<Float>(dampingRatio = 0.82f, stiffness = 700f)
private val HighlightTrail = spring<Float>(dampingRatio = 0.82f, stiffness = 320f)
private val NavHighlightInset = 6.dp
private val NavHighlightGap = 4.dp

internal data class CapsuleNavHighlightColors(
    val fill: Color,
    val borderTop: Color,
    val borderBottom: Color,
)

internal fun resolveCapsuleNavHighlightColors(
    isDarkSurface: Boolean,
    lightAccentColor: Color,
    isDragging: Boolean,
    alpha: Float = 1f,
): CapsuleNavHighlightColors = if (isDarkSurface) {
    CapsuleNavHighlightColors(
        fill = Color.White.copy(alpha = (if (isDragging) 0.18f else 0.13f) * alpha),
        borderTop = Color.White.copy(alpha = (if (isDragging) 0.45f else 0.32f) * alpha),
        borderBottom = Color.White.copy(alpha = 0.10f * alpha),
    )
} else {
    CapsuleNavHighlightColors(
        fill = lightAccentColor.copy(alpha = (if (isDragging) 0.18f else 0.12f) * alpha),
        borderTop = lightAccentColor.copy(alpha = (if (isDragging) 0.40f else 0.26f) * alpha),
        borderBottom = lightAccentColor.copy(alpha = 0.12f * alpha),
    )
}

@Composable
private fun Modifier.capsuleHighlight(
    layout: CapsuleLayout,
    selectedIndex: Int?,
    dragIndex: Float?,
    navigation: Boolean,
): Modifier {
    val scheme = MaterialTheme.colorScheme
    val isDarkSurface = scheme.surface.luminance() < 0.5f
    val initial = selectedIndex?.toFloat() ?: 0f
    val start = remember { Animatable(initial) }
    val end = remember { Animatable(initial) }
    val shown = remember { Animatable(if (selectedIndex != null) 1f else 0f) }
    val fade = if (navigation) 200 else 180
    val dragInsetBoost by animateFloatAsState(
        targetValue = if (navigation && dragIndex != null) 3.5f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 500f),
        label = "dragInsetBoost",
    )

    LaunchedEffect(selectedIndex, dragIndex) {
        if (dragIndex != null) {
            shown.snapTo(1f)
            start.snapTo(dragIndex)
            end.snapTo(dragIndex)
            return@LaunchedEffect
        }
        if (selectedIndex == null) {
            shown.animateTo(0f, tween(fade))
            return@LaunchedEffect
        }
        val target = selectedIndex.toFloat()
        if (shown.value == 0f) {
            start.snapTo(target)
            end.snapTo(target)
        }
        launch { shown.animateTo(1f, tween(fade)) }
        val movingForward = target > (start.value + end.value) / 2f
        launch { start.animateTo(target, if (movingForward) HighlightTrail else HighlightLead) }
        end.animateTo(target, if (movingForward) HighlightLead else HighlightTrail)
    }

    return drawBehind {
        val alpha = shown.value
        if (alpha <= 0f || layout.width <= 0) return@drawBehind
        val (left, right) = layout.bounds(
            start.value,
            end.value,
            gap = if (navigation) 0f else TabSlotGap.toPx(),
            inset = if (navigation) NavHighlightGap.toPx() / 2f else 0f,
        )
        val inset = if (navigation) (NavHighlightInset - dragInsetBoost.dp).coerceAtLeast(2.dp).toPx() else 0f
        val height = size.height - inset * 2f
        if (height <= 0f || right <= left) return@drawBehind
        val radius = CornerRadius(height / 2f)
        val rectTopLeft = Offset(left, inset)
        val rectSize = Size(right - left, height)
        if (!navigation) {
            drawRoundRect(
                color = scheme.primary.copy(alpha = scheme.primary.alpha * alpha),
                topLeft = rectTopLeft,
                size = rectSize,
                cornerRadius = radius,
            )
            if (dragIndex != null) {
                drawRoundRect(
                    color = scheme.onPrimary.copy(alpha = 0.28f * alpha),
                    topLeft = rectTopLeft,
                    size = rectSize,
                    cornerRadius = radius,
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
            return@drawBehind
        }
        val isDragging = dragIndex != null
        val highlightColors = resolveCapsuleNavHighlightColors(
            isDarkSurface = isDarkSurface,
            lightAccentColor = scheme.primary,
            isDragging = isDragging,
            alpha = alpha,
        )
        drawRoundRect(
            color = highlightColors.fill,
            topLeft = rectTopLeft,
            size = rectSize,
            cornerRadius = radius,
        )

        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    highlightColors.borderTop,
                    highlightColors.borderBottom,
                ),
                startY = inset,
                endY = inset + height,
            ),
            topLeft = rectTopLeft,
            size = rectSize,
            cornerRadius = radius,
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

@Composable
private fun Modifier.pressBounce(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.86f,
): Modifier {
    val scale = remember { Animatable(1f) }
    LaunchedEffect(interactionSource, pressedScale) {
        var pressed = 0
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    pressed++
                    launch { scale.animateTo(pressedScale, spring(dampingRatio = 1f, stiffness = 1600f)) }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    pressed = (pressed - 1).coerceAtLeast(0)
                    if (pressed == 0) {
                        launch {
                            if (scale.value > pressedScale + 0.03f) scale.animateTo(pressedScale, tween(70))
                            scale.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = 520f))
                        }
                    }
                }
            }
        }
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}
// KMK <--
