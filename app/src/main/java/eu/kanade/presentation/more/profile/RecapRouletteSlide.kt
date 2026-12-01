package eu.kanade.presentation.more.profile

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private const val ROULETTE_SLOT_COUNT = 12
private const val CASCADE_STRIP_SIZE = 16
private const val CASCADE_WINNER_INDEX = 2
private const val ROULETTE_TRAVEL_SLOTS = 9f
private val RouletteSpinEasing = Easing { t -> 1f - (1f - t).toDouble().pow(3.6).toFloat() }

/** Builds the roulette cover strip with #1 reserved for landing slot 0 when multiple series exist. */
internal fun buildRouletteSlots(
    data: MochikuRecapData,
    slotCount: Int = ROULETTE_SLOT_COUNT,
): List<MochikuMangaStat> {
    val hero = data.topMangaList.firstOrNull() ?: return emptyList()
    val runners = data.topMangaList.drop(1).ifEmpty { listOf(hero) }
    return List(slotCount) { idx ->
        if (idx == 0) hero else runners[(idx - 1) % runners.size]
    }
}

private fun buildVisualCascadeSlots(baseSlots: List<MochikuMangaStat>): List<MochikuMangaStat> {
    if (baseSlots.isEmpty()) return emptyList()
    val hero = baseSlots[0]
    val runners = baseSlots.drop(1).ifEmpty { listOf(hero) }
    var cursor = 0
    return List(CASCADE_STRIP_SIZE) { idx ->
        if (idx == CASCADE_WINNER_INDEX) hero else runners[cursor++ % runners.size]
    }
}

/** Masked bottom-up kinetic line reveal used for staggered typography beats. */
@Composable
private fun MaskedLineReveal(
    delayMs: Int,
    content: @Composable () -> Unit,
) {
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        reveal.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 580, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)),
        )
    }
    Box(modifier = Modifier.clipToBounds()) {
        Box(
            modifier = Modifier.graphicsLayer {
                val t = reveal.value
                alpha = t.coerceIn(0f, 1f)
                translationY = (1f - t) * size.height * 1.05f
                val s = 0.96f + 0.04f * t
                scaleX = s
                scaleY = s
            },
        ) {
            content()
        }
    }
}

/**
 * Full-screen edge-to-edge circular cover cascade roulette that decelerates onto the #1 series.
 */
@Composable
internal fun RecapRouletteSlide(data: MochikuRecapData) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val hero = data.heroManga

    val spinProgress = remember(hero?.mangaId) { Animatable(0f) }
    val ripple1 = remember(hero?.mangaId) { Animatable(0f) }
    val ripple2 = remember(hero?.mangaId) { Animatable(0f) }
    var isLocked by remember(hero?.mangaId) { mutableStateOf(hero == null) }

    LaunchedEffect(hero?.mangaId) {
        if (hero == null) return@LaunchedEffect
        isLocked = false
        spinProgress.snapTo(0f)
        ripple1.snapTo(0f)
        ripple2.snapTo(0f)
        delay(280)
        val tickJob = launch {
            snapshotFlow { ((1f - spinProgress.value) * ROULETTE_TRAVEL_SLOTS).toInt() }
                .distinctUntilChanged()
                .collect { remainingSlot ->
                    if (remainingSlot in 1..2 && !isLocked) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
        }
        spinProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 3050, easing = RouletteSpinEasing),
        )
        tickJob.cancel()
        isLocked = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        launch {
            ripple1.animateTo(1f, tween(durationMillis = 900, easing = FastOutSlowInEasing))
        }
        launch {
            delay(180)
            ripple2.animateTo(1f, tween(durationMillis = 900, easing = FastOutSlowInEasing))
        }
    }

    val heroLockScale by animateFloatAsState(
        targetValue = if (isLocked) 1.13f else 0.98f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 290f),
        label = "rouletteHeroScale",
    )
    val neighborAlpha by animateFloatAsState(
        targetValue = if (isLocked) 0.58f else 0.88f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "rouletteNeighborAlpha",
    )
    val neighborScale by animateFloatAsState(
        targetValue = if (isLocked) 0.90f else 0.94f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "rouletteNeighborScale",
    )
    val badgeScale by animateFloatAsState(
        targetValue = if (isLocked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 420f),
        label = "rouletteBadgeScale",
    )
    val heroRevealProgress by animateFloatAsState(
        targetValue = if (isLocked) 1f else 0f,
        animationSpec = tween(durationMillis = 480, delayMillis = 60, easing = FastOutSlowInEasing),
        label = "rouletteHeroReveal",
    )

    val roulettePool = remember(data.topMangaList) {
        buildVisualCascadeSlots(buildRouletteSlots(data))
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Right half: Full-height edge-to-edge spinning cascade reel
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxWidth(0.50f)
                .fillMaxHeight()
                .clipToBounds(),
            contentAlignment = Alignment.Center,
        ) {
            if (roulettePool.isEmpty() || hero == null) {
                Box(
                    modifier = Modifier
                        .size(118.dp)
                        .clip(CircleShape)
                        .background(colorScheme.surfaceContainerHighest)
                        .border(1.5.dp, colorScheme.outlineVariant.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CollectionsBookmark,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(38.dp),
                    )
                }
            } else {
                val stepPx = with(density) { 140.dp.toPx() }
                val waveAmpPx = with(density) { 14.dp.toPx() }
                val baseRestOffsetPx = with(density) { (-12).dp.toPx() }
                val overshootOffsetPx = if (!isLocked && spinProgress.value > 0.88f) {
                    val tail = ((spinProgress.value - 0.88f) / 0.12f).coerceIn(0f, 1f)
                    sin(tail * PI).toFloat() * stepPx * 0.11f
                } else {
                    0f
                }

                roulettePool.forEachIndexed { index, item ->
                    val isWinner = index == CASCADE_WINNER_INDEX
                    val itemOffsetYPx =
                        (index - CASCADE_WINNER_INDEX - (1f - spinProgress.value) * ROULETTE_TRAVEL_SLOTS) * stepPx +
                            baseRestOffsetPx + overshootOffsetPx
                    val cascadeXPx = sin((itemOffsetYPx / stepPx) * 1.15f + 0.4f) * waveAmpPx +
                        with(density) { (if (isWinner) -4 else 6).dp.toPx() }
                    val itemAlpha = if (isWinner) 1f else neighborAlpha
                    val itemScale = if (isWinner) heroLockScale else neighborScale

                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                translationX = cascadeXPx
                                translationY = itemOffsetYPx
                                scaleX = itemScale
                                scaleY = itemScale
                                alpha = itemAlpha
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        // Ripple rings centered tightly behind the locked winner circle
                        if (isWinner && isLocked) {
                            listOf(ripple1.value, ripple2.value).forEach { r ->
                                if (r in 0.01f..0.99f) {
                                    Box(
                                        modifier = Modifier
                                            .size(126.dp)
                                            .graphicsLayer {
                                                val s = 1f + r * 0.85f
                                                scaleX = s
                                                scaleY = s
                                                alpha = (1f - r) * 0.45f
                                            }
                                            .border(1.5.dp, colorScheme.onBackground, CircleShape),
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(118.dp)
                                .clip(CircleShape)
                                .background(colorScheme.surfaceContainerHighest)
                                .border(
                                    width = if (isWinner && isLocked) 3.dp else 1.5.dp,
                                    color = if (isWinner && isLocked) {
                                        colorScheme.primary
                                    } else {
                                        colorScheme.outlineVariant.copy(alpha = 0.5f)
                                    },
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (item.cover != null) {
                                val req = remember(item.cover) {
                                    ImageRequest.Builder(context).data(item.cover).size(260).build()
                                }
                                AsyncImage(
                                    model = req,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Book,
                                    contentDescription = null,
                                    tint = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }

                        if (isWinner && badgeScale > 0.01f) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colorScheme.primary,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .graphicsLayer {
                                        scaleX = badgeScale
                                        scaleY = badgeScale
                                        rotationZ = 8f
                                        translationX = 8f
                                        translationY = -6f
                                    },
                            ) {
                                Text(
                                    text = "${hero.chaptersRead} ch",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Black,
                                    color = colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Left half: Counter + staggered "Again / And again." + author + #1 manhwa grouped underneath
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(0.52f)
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(start = 24.dp, end = 8.dp, top = 84.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        ) {
            if (hero != null) {
                PptxBuildIn(index = 0, stepDelayMs = 80) {
                    Column {
                        Text(
                            text = "${(spinProgress.value * hero.chaptersRead).roundToInt()}",
                            fontSize = 62.sp,
                            lineHeight = 60.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-2).sp,
                            color = colorScheme.onBackground,
                        )
                        Text(
                            text = if (hero.chaptersRead == 1) "chapter" else "chapters",
                            fontSize = 23.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colorScheme.onBackground.copy(alpha = 0.85f),
                        )
                    }
                }
            }

            Column {
                MaskedLineReveal(delayMs = 260) {
                    Text(
                        text = "Again",
                        fontSize = 32.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.5).sp,
                        color = colorScheme.onBackground,
                    )
                }
                MaskedLineReveal(delayMs = 620) {
                    Text(
                        text = "And again.",
                        fontSize = 32.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.5).sp,
                        color = colorScheme.onBackground,
                    )
                }

                Spacer(Modifier.height(12.dp))

                PptxBuildIn(index = 1, stepDelayMs = 980) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = if (data.topAuthor != null) "this author & series.." else "this series..",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onBackground.copy(alpha = 0.72f),
                        )
                        if (data.topAuthor != null) {
                            Text(
                                text = data.topAuthor,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colorScheme.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (hero != null) {
                    Spacer(Modifier.height(16.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.graphicsLayer {
                            alpha = heroRevealProgress
                            translationY = (1f - heroRevealProgress) * 14.dp.toPx()
                        },
                    ) {
                        HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.65f))
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "MOST REVISITED THIS ${data.periodNoun.uppercase()}",
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.3.sp,
                            color = colorScheme.onBackground.copy(alpha = 0.6f),
                        )
                        Text(
                            text = hero.title,
                            fontSize = 19.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Black,
                            color = colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${hero.chaptersRead}x Chapters · ${hero.durationFormatted}",
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.primary,
                        )
                    }
                } else {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "Read a series this ${data.periodNoun} to crown your top pick.",
                        fontSize = 14.sp,
                        color = colorScheme.onBackground.copy(alpha = 0.65f),
                    )
                }
            }
        }
    }
}
