package eu.kanade.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class GroupCardPosition {
    Single,
    Top,
    Middle,
    Bottom,
}

/** Resolves perimeter card corners for an item inside a preference group, accounting for disabled rows. */
fun resolveGroupCardPosition(
    index: Int,
    enabledFlags: List<Boolean>,
): GroupCardPosition {
    val firstEnabled = enabledFlags.indexOfFirst { it }
    val lastEnabled = enabledFlags.indexOfLast { it }
    return when {
        firstEnabled == -1 || firstEnabled == lastEnabled -> GroupCardPosition.Single
        index <= firstEnabled -> GroupCardPosition.Top
        index >= lastEnabled -> GroupCardPosition.Bottom
        else -> GroupCardPosition.Middle
    }
}

/** Resolves perimeter card corners for any contiguous section item given whether neighbors share the same card group. */
fun resolveContiguousGroupCardPosition(
    hasPreviousInGroup: Boolean,
    hasNextInGroup: Boolean,
): GroupCardPosition = when {
    !hasPreviousInGroup && !hasNextInGroup -> GroupCardPosition.Single
    !hasPreviousInGroup -> GroupCardPosition.Top
    !hasNextInGroup -> GroupCardPosition.Bottom
    else -> GroupCardPosition.Middle
}

/**
 * Computes per-index [GroupCardPosition] for a list containing section headers and optional collapsed/hidden items.
 * Headers and invisible items map to `null`; consecutive visible non-header items share a continuous card perimeter.
 */
fun <T> resolveSectionCardPositions(
    items: List<T>,
    isHeader: (T) -> Boolean,
    isVisible: (T) -> Boolean = { true },
): List<GroupCardPosition?> {
    val result = MutableList<GroupCardPosition?>(items.size) { null }
    val activeIndices = ArrayList<Int>()
    fun flushGroup() {
        for (k in activeIndices.indices) {
            result[activeIndices[k]] = resolveContiguousGroupCardPosition(
                hasPreviousInGroup = k > 0,
                hasNextInGroup = k < activeIndices.lastIndex,
            )
        }
        activeIndices.clear()
    }
    for (i in items.indices) {
        val item = items[i]
        when {
            isHeader(item) -> flushGroup()
            isVisible(item) -> activeIndices.add(i)
        }
    }
    flushGroup()
    return result
}

@Composable
fun mochikuFilterChipColors(): SelectableChipColors {
    val colorScheme = MaterialTheme.colorScheme
    return FilterChipDefaults.filterChipColors(
        containerColor = colorScheme.surfaceContainerLow,
        labelColor = colorScheme.onSurfaceVariant,
        iconColor = colorScheme.onSurfaceVariant,
        selectedContainerColor = colorScheme.primary,
        selectedLabelColor = colorScheme.onPrimary,
        selectedLeadingIconColor = colorScheme.onPrimary,
        selectedTrailingIconColor = colorScheme.onPrimary,
    )
}

@Composable
fun mochikuCardBorderStroke(): BorderStroke =
    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

@Composable
fun MochikuCircleIconBadge(
    icon: Any?,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    badgeSize: Dp = 40.dp,
    iconSize: Dp = 20.dp,
) {
    if (icon == null) return
    Box(
        modifier = modifier
            .size(badgeSize)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        when (icon) {
            is ImageVector -> Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(iconSize),
            )
            is Painter -> Icon(
                painter = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
fun MochikuPillCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    cornerRadius: Dp = 22.dp,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val border = mochikuCardBorderStroke()
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = containerColor,
            border = border,
            content = content,
        )
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = containerColor,
            border = border,
            content = content,
        )
    }
}

@Composable
fun Modifier.mochikuGroupedCardContainer(
    position: GroupCardPosition,
    cornerRadius: Dp = 20.dp,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
): Modifier {
    val shape = when (position) {
        GroupCardPosition.Single -> RoundedCornerShape(cornerRadius)
        GroupCardPosition.Top -> RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius)
        GroupCardPosition.Middle -> RectangleShape
        GroupCardPosition.Bottom -> RoundedCornerShape(bottomStart = cornerRadius, bottomEnd = cornerRadius)
    }

    return this
        .clip(shape)
        .background(containerColor)
        .drawWithCache {
            val r = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
            val strokePx = 1.dp.toPx()
            val half = strokePx / 2f
            val left = half
            val top = half
            val right = size.width - half
            val bottom = size.height - half

            val perimeterPath = when (position) {
                GroupCardPosition.Single, GroupCardPosition.Middle -> null
                GroupCardPosition.Top -> Path().apply {
                    moveTo(left, size.height)
                    lineTo(left, top + r)
                    arcTo(Rect(left, top, left + 2f * r, top + 2f * r), 180f, 90f, false)
                    lineTo(right - r, top)
                    arcTo(Rect(right - 2f * r, top, right, top + 2f * r), 270f, 90f, false)
                    lineTo(right, size.height)
                }
                GroupCardPosition.Bottom -> Path().apply {
                    moveTo(left, 0f)
                    lineTo(left, bottom - r)
                    arcTo(Rect(left, bottom - 2f * r, left + 2f * r, bottom), 180f, -90f, false)
                    lineTo(right - r, bottom)
                    arcTo(Rect(right - 2f * r, bottom - 2f * r, right, bottom), 90f, -90f, false)
                    lineTo(right, 0f)
                }
            }

            onDrawWithContent {
                drawContent()
                when (position) {
                    GroupCardPosition.Single -> {
                        drawRoundRect(
                            color = borderColor,
                            topLeft = Offset(left, top),
                            size = Size(size.width - strokePx, size.height - strokePx),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = strokePx),
                        )
                    }
                    GroupCardPosition.Middle -> {
                        drawLine(borderColor, Offset(left, 0f), Offset(left, size.height), strokeWidth = strokePx)
                        drawLine(borderColor, Offset(right, 0f), Offset(right, size.height), strokeWidth = strokePx)
                    }
                    GroupCardPosition.Top, GroupCardPosition.Bottom -> {
                        perimeterPath?.let { drawPath(it, color = borderColor, style = Stroke(width = strokePx)) }
                    }
                }
            }
        }
}

private val TabHighlightLead = spring<Float>(dampingRatio = 0.82f, stiffness = 700f)
private val TabHighlightTrail = spring<Float>(dampingRatio = 0.82f, stiffness = 320f)
private val TabSlotGap = 4.dp

/** Maps horizontal pointer coordinate [pointerX] inside a uniform-slot capsule row to a clamped float slot index. */
internal fun computeCapsuleDragSlotFloat(
    pointerX: Float,
    rowWidthPx: Float,
    tabCount: Int,
    isRtl: Boolean = false,
): Float? {
    if (rowWidthPx <= 0f || tabCount <= 0) return null
    val effectiveX = if (isRtl) rowWidthPx - pointerX else pointerX
    val slotWidth = rowWidthPx / tabCount
    return (effectiveX / slotWidth - 0.5f).coerceIn(0f, (tabCount - 1).toFloat())
}

/** Maps horizontal pointer coordinate [pointerX] inside a uniform-slot capsule row to the hovered tab index. */
internal fun resolveCapsuleHoveredSlot(
    pointerX: Float,
    rowWidthPx: Float,
    tabCount: Int,
    isRtl: Boolean = false,
): Int {
    if (rowWidthPx <= 0f || tabCount <= 0) return 0
    val effectiveX = if (isRtl) rowWidthPx - pointerX else pointerX
    val slotWidth = rowWidthPx / tabCount
    return (effectiveX / slotWidth).toInt().coerceIn(0, tabCount - 1)
}

/** Resolves a drag slot float back to a clamped discrete tab index for release commit and preview highlighting. */
internal fun resolveCapsuleTabIndex(
    dragSlotFloat: Float?,
    tabCount: Int,
): Int? {
    if (dragSlotFloat == null || tabCount <= 0) return null
    return dragSlotFloat.roundToInt().coerceIn(0, tabCount - 1)
}

@Composable
private fun Modifier.capsuleTabHighlight(
    selectedIndex: Int,
    tabCount: Int,
    dragIndex: Float?,
    pillColor: Color,
    dragRimColor: Color,
): Modifier {
    val safeInitial = if (selectedIndex in 0 until tabCount) selectedIndex.toFloat() else 0f
    val start = remember { Animatable(safeInitial) }
    val end = remember { Animatable(safeInitial) }
    val shown = remember { Animatable(if (selectedIndex in 0 until tabCount) 1f else 0f) }

    LaunchedEffect(selectedIndex, tabCount, dragIndex) {
        if (dragIndex != null) {
            val clamped = dragIndex.coerceIn(0f, (tabCount - 1).coerceAtLeast(0).toFloat())
            shown.snapTo(1f)
            start.snapTo(clamped)
            end.snapTo(clamped)
            return@LaunchedEffect
        }
        if (selectedIndex !in 0 until tabCount) {
            shown.animateTo(0f, tween(180))
            return@LaunchedEffect
        }
        val target = selectedIndex.toFloat()
        if (shown.value == 0f) {
            start.snapTo(target)
            end.snapTo(target)
        }
        launch { shown.animateTo(1f, tween(180)) }
        val movingRight = target > (start.value + end.value) / 2f
        launch { start.animateTo(target, if (movingRight) TabHighlightTrail else TabHighlightLead) }
        end.animateTo(target, if (movingRight) TabHighlightLead else TabHighlightTrail)
    }

    return drawBehind {
        val alpha = shown.value
        if (alpha <= 0f || tabCount <= 0) return@drawBehind
        val gap = TabSlotGap.toPx()
        val slotWidth = ((size.width - gap * (tabCount - 1)).coerceAtLeast(0f)) / tabCount
        val step = slotWidth + gap
        val lo = minOf(start.value, end.value)
        val hi = maxOf(start.value, end.value)
        val logicalLeft = lo * step
        val logicalRight = hi * step + slotWidth
        val (left, right) = if (layoutDirection == LayoutDirection.Rtl) {
            (size.width - logicalRight) to (size.width - logicalLeft)
        } else {
            logicalLeft to logicalRight
        }
        val radius = CornerRadius(size.height / 2f)
        val rectTopLeft = Offset(left, 0f)
        val rectSize = Size((right - left).coerceAtLeast(0f), size.height)

        drawRoundRect(
            color = pillColor.copy(alpha = pillColor.alpha * alpha),
            topLeft = rectTopLeft,
            size = rectSize,
            cornerRadius = radius,
        )
        if (dragIndex != null) {
            drawRoundRect(
                color = dragRimColor.copy(alpha = 0.28f * alpha),
                topLeft = rectTopLeft,
                size = rectSize,
                cornerRadius = radius,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }
}

/** Shared capsule segmented tab strip used in sheet dialogs and top-level tabbed views. */
@Composable
fun MochikuCapsuleTabRow(
    tabTitles: List<String>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    badgeCounts: List<Int?>? = null,
) {
    if (tabTitles.isEmpty()) return

    val colorScheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val tabCount = tabTitles.size
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)

    var rowWidthPx by remember { mutableFloatStateOf(0f) }
    var dragSlotFloat by remember { mutableStateOf<Float?>(null) }
    var lastHapticSlot by remember { mutableIntStateOf(selectedIndex) }
    val activeDragSlot = resolveCapsuleTabIndex(dragSlotFloat, tabCount)
    val visualSelectedIndex = activeDragSlot ?: selectedIndex

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = colorScheme.surfaceContainerLow,
        border = mochikuCardBorderStroke(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .onSizeChanged { rowWidthPx = it.width.toFloat() }
                .pointerInput(tabCount, isRtl) {
                    if (tabCount <= 1) return@pointerInput
                    fun updateSlideFromX(pointerX: Float, forceHaptic: Boolean = false) {
                        val nextDrag = computeCapsuleDragSlotFloat(pointerX, rowWidthPx, tabCount, isRtl) ?: return
                        dragSlotFloat = nextDrag
                        val hoveredSlot = resolveCapsuleHoveredSlot(pointerX, rowWidthPx, tabCount, isRtl)
                        if (forceHaptic || hoveredSlot != lastHapticSlot) {
                            lastHapticSlot = hoveredSlot
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            updateSlideFromX(offset.x, forceHaptic = true)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            updateSlideFromX(change.position.x)
                        },
                        onDragEnd = {
                            val target = resolveCapsuleTabIndex(dragSlotFloat, tabCount)
                            dragSlotFloat = null
                            if (target != null && target != currentSelectedIndex) {
                                currentOnTabSelected(target)
                            }
                        },
                        onDragCancel = {
                            dragSlotFloat = null
                        },
                    )
                }
                .capsuleTabHighlight(
                    selectedIndex = selectedIndex,
                    tabCount = tabCount,
                    dragIndex = dragSlotFloat,
                    pillColor = colorScheme.primary,
                    dragRimColor = colorScheme.onPrimary,
                ),
            horizontalArrangement = Arrangement.spacedBy(TabSlotGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabTitles.forEachIndexed { index, title ->
                val selected = index == visualSelectedIndex
                val fg by animateColorAsState(
                    targetValue = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                    label = "capsuleTabFg",
                )
                val labelScale by animateFloatAsState(
                    targetValue = if (selected && dragSlotFloat != null) 1.05f else 1f,
                    animationSpec = spring(dampingRatio = 0.7f, stiffness = 600f),
                    label = "capsuleTabScale",
                )
                val badge = badgeCounts?.getOrNull(index)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnTabSelected(index)
                        }
                        .graphicsLayer {
                            scaleX = labelScale
                            scaleY = labelScale
                        }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        color = fg,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (badge != null) {
                        Text(
                            text = badge.toString(),
                            color = if (selected) colorScheme.primary else colorScheme.onSurface,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (selected) colorScheme.onPrimary else colorScheme.surfaceContainerHigh,
                                )
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MochikuSectionHeaderText(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}
