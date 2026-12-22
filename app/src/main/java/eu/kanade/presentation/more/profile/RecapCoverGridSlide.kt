package eu.kanade.presentation.more.profile

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import eu.kanade.tachiyomi.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.pow

private const val GRID_COLS = 3
private const val GRID_ROWS = 4
private const val HERO_TILE_INDEX = 4 // Center tile (row 1, col 1)

private const val FULL_MASONRY_ROWS = 5
private const val FULL_MASONRY_COLS = 5
private const val FULL_HERO_ROW = 2
private const val FULL_HERO_COL = 2

private val WaterfallGlideEasing = Easing { t -> 1f - (1f - t).toDouble().pow(2.2).toFloat() }
private val SpotlightUnrotateEasing = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)

/** Builds all 12 tiles for the tilted cover grid with hero #1 reserved for [HERO_TILE_INDEX]. */
internal fun buildCoverGridTiles(data: MochikuRecapData): List<MochikuMangaStat> {
    val hero = data.heroManga ?: return emptyList()
    val surroundPool = data.topMangaList.drop(1).ifEmpty { listOf(hero) }
    var surroundCursor = 0
    return List(GRID_COLS * GRID_ROWS) { tileIdx ->
        if (tileIdx == HERO_TILE_INDEX) {
            hero
        } else {
            surroundPool[surroundCursor++ % surroundPool.size]
        }
    }
}

private fun buildFullBleedMasonryTiles(baseTiles: List<MochikuMangaStat>): List<MochikuMangaStat> {
    if (baseTiles.isEmpty()) return emptyList()
    val hero = baseTiles[HERO_TILE_INDEX]
    val runners = baseTiles.filterIndexed { index, _ -> index != HERO_TILE_INDEX }.ifEmpty { listOf(hero) }
    val heroCellIdx = FULL_HERO_ROW * FULL_MASONRY_COLS + FULL_HERO_COL
    var cursor = 0
    return List(FULL_MASONRY_ROWS * FULL_MASONRY_COLS) { idx ->
        if (idx == heroCellIdx) hero else runners[cursor++ % runners.size]
    }
}

/**
 * Full-screen -20deg brick-masonry cover wall with staggered waterfall entrance and opposing row
 * parallax that glides straight into the centered #1 hero spotlight.
 */
@Composable
internal fun RecapCoverGridSlide(data: MochikuRecapData) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val hero = data.heroManga

    val entryClock = remember(hero?.mangaId) { Animatable(0f) }
    val glideProgress = remember(hero?.mangaId) { Animatable(0f) }
    val revealProgress = remember(hero?.mangaId) { Animatable(0f) }
    var spotlightReady by remember(hero?.mangaId) { mutableStateOf(hero == null) }

    LaunchedEffect(hero?.mangaId) {
        if (hero == null) return@LaunchedEffect
        spotlightReady = false
        entryClock.snapTo(0f)
        glideProgress.snapTo(0f)
        revealProgress.snapTo(0f)

        // Phase 0: Staggered waterfall tile entrance + continuous opposing-row diagonal glide
        launch {
            entryClock.animateTo(800f, tween(durationMillis = 800, easing = LinearEasing))
        }
        launch {
            glideProgress.animateTo(1f, tween(durationMillis = 1700, easing = WaterfallGlideEasing))
        }
        // Phase 1: Overlap smoothly straight into un-rotation & hero lock (no hard mid-way stop)
        delay(1500)
        revealProgress.animateTo(1f, tween(durationMillis = 850, easing = SpotlightUnrotateEasing))
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        spotlightReady = true
    }

    val masonryTiles = remember(data.topMangaList, hero?.mangaId) {
        // KMK -->
        buildFullBleedMasonryTiles(data.coverGridTiles)
        // KMK <--
    }

    if (hero == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(horizontal = 24.dp, vertical = 72.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(180.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(colorScheme.surfaceContainer)
                        .border(1.5.dp, colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            painter = painterResource(R.drawable.komikku),
                            contentDescription = "Mochiku Logo",
                            modifier = Modifier.size(64.dp).clip(CircleShape),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Mochiku Manga",
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onBackground,
                        )
                    }
                }
                Text(
                    text = "Every panel, every story, devoured.",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onBackground.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    val revealT = revealProgress.value
    val glideT = glideProgress.value
    val surroundAlpha = (1f - revealT * 1.15f).coerceIn(0f, 1f)
    val sweepXMaxPx = with(density) { 140.dp.toPx() }
    val sweepYMaxPx = with(density) { 110.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        // Full-bleed oversized brick masonry grid centered on (FULL_HERO_ROW, FULL_HERO_COL)
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .wrapContentSize(unbounded = true, align = Alignment.Center)
                .graphicsLayer {
                    rotationZ = -20f * (1f - revealT)
                    translationX = (-sweepXMaxPx * (1f - glideT)) * (1f - revealT * 0.4f)
                    translationY = (sweepYMaxPx * (1f - glideT)) * (1f - revealT * 0.4f)
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                for (row in 0 until FULL_MASONRY_ROWS) {
                    val baseBrickDp = when {
                        row == FULL_HERO_ROW -> 0f
                        row % 2 == 1 -> 44f
                        else -> -40f
                    }
                    val parallaxDeltaDp = (if (row % 2 == 1) 36f else -24f) * (1f - glideT) * surroundAlpha
                    val rowOffsetPx = with(density) { (baseBrickDp + parallaxDeltaDp).dp.toPx() }

                    Row(
                        modifier = Modifier.graphicsLayer { translationX = rowOffsetPx },
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (col in 0 until FULL_MASONRY_COLS) {
                            val tileIdx = row * FULL_MASONRY_COLS + col
                            val isHeroTile = row == FULL_HERO_ROW && col == FULL_HERO_COL
                            val tileStat = masonryTiles.getOrNull(tileIdx)
                            val waveDelayMs = (row + col) * 50f
                            val rawEnter = ((entryClock.value - waveDelayMs) / 380f).coerceIn(0f, 1f)
                            val enterT = FastOutSlowInEasing.transform(rawEnter)

                            val tileAlpha = if (isHeroTile) {
                                maxOf(enterT, revealT)
                            } else {
                                enterT * surroundAlpha
                            }
                            val tileScale = if (isHeroTile) {
                                (0.88f + 0.12f * enterT) + 0.26f * revealT
                            } else {
                                (0.86f + 0.14f * enterT) * (1f - 0.12f * revealT)
                            }

                            Box(
                                modifier = Modifier
                                    .size(width = 160.dp, height = 144.dp)
                                    .graphicsLayer {
                                        alpha = tileAlpha
                                        scaleX = tileScale
                                        scaleY = tileScale
                                    }
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(
                                        if (isHeroTile) {
                                            colorScheme.surfaceContainer
                                        } else {
                                            colorScheme.surfaceContainer.copy(alpha = 0.55f)
                                        },
                                    )
                                    .border(
                                        width = if (isHeroTile && spotlightReady) 2.dp else 1.5.dp,
                                        color = if (isHeroTile && spotlightReady) {
                                            colorScheme.primary.copy(alpha = 0.85f)
                                        } else {
                                            colorScheme.outlineVariant.copy(alpha = 0.45f)
                                        },
                                        shape = RoundedCornerShape(26.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (tileStat?.cover != null) {
                                    val req = remember(tileStat.cover) {
                                        ImageRequest.Builder(context).data(tileStat.cover).size(260).build()
                                    }
                                    AsyncImage(
                                        model = req,
                                        contentDescription = tileStat.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else if (isHeroTile) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoStories,
                                        contentDescription = null,
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(38.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Intro caption before spotlight settles
        val introAlpha = ((entryClock.value / 260f).coerceIn(0f, 1f) * (1f - revealT * 1.5f)).coerceIn(0f, 1f)
        if (!spotlightReady && introAlpha > 0.01f) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surface.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(start = 24.dp, end = 24.dp, bottom = 36.dp)
                    .graphicsLayer {
                        alpha = introAlpha
                        translationY = revealT * 14.dp.toPx()
                    },
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        text = "hmm, you might recognize this...",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colorScheme.onSurface.copy(alpha = 0.72f),
                    )
                    Text(
                        text = "Which one...",
                        fontSize = 24.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.Black,
                        color = colorScheme.onSurface,
                    )
                }
            }
        }

        if (spotlightReady) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(top = 74.dp),
            ) {
                PptxBuildIn(index = 0, stepDelayMs = 40) {
                    Text(
                        text = "Turn the page..",
                        fontSize = 26.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Black,
                        color = colorScheme.onBackground,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(horizontal = 24.dp, vertical = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PptxBuildIn(index = 0, stepDelayMs = 50) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = hero.title,
                            fontSize = 22.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.Black,
                            color = colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        hero.author?.takeIf { it.isNotBlank() }?.let { author ->
                            Text(
                                text = "by $author",
                                fontSize = 12.sp,
                                color = colorScheme.onBackground.copy(alpha = 0.72f),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        RollingCounterText(
                            targetValue = hero.chaptersRead,
                            suffix = " Chapters!",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Black,
                            color = colorScheme.primary,
                        )
                        Text(
                            text = "Your favorite manga this ${data.periodNoun} · ${hero.durationFormatted}",
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colorScheme.onBackground.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
