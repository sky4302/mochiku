package eu.kanade.presentation.library.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.mochikuCardBorderStroke
import eu.kanade.presentation.components.mochikuFilterChipColors
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.tachiyomi.ui.library.LibrarySpotlightData
import eu.kanade.tachiyomi.ui.library.LibrarySpotlightUiState
import eu.kanade.tachiyomi.ui.library.SpotlightCoordinatorState
import eu.kanade.tachiyomi.ui.library.SpotlightMangaItem
import eu.kanade.tachiyomi.ui.library.SpotlightSourceOption
import eu.kanade.tachiyomi.ui.library.buildVisibleSpotlightChips
import eu.kanade.tachiyomi.ui.library.statusLabel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.delay
import tachiyomi.domain.library.service.LibraryPreferences.LibrarySpotlightFeedType
import tachiyomi.domain.library.service.LibraryPreferences.LibrarySpotlightMode
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover

private const val MAX_INLINE_SOURCES = 4

@Composable
fun LibrarySpotlightHeader(
    spotlight: SpotlightCoordinatorState,
    onSelectMode: (LibrarySpotlightMode) -> Unit,
    onSelectSource: (Long) -> Unit,
    onToggleBarSource: (Long) -> Unit,
    onOpenSource: (Long) -> Unit,
    onRefresh: () -> Unit,
    onClickManga: (Manga) -> Unit,
    onClickRead: (Manga) -> Unit,
    onToggleFavorite: (Manga) -> Unit,
    onHeroFocused: (Manga) -> Unit,
    modifier: Modifier = Modifier,
    onSelectFeedType: (LibrarySpotlightFeedType) -> Unit = {},
    onSelectMoodGenre: (String?) -> Unit = {},
) {
    LibrarySpotlightHeader(
        spotlightState = spotlight.uiState,
        spotlightMode = spotlight.mode,
        sources = spotlight.sources,
        selectedSourceId = spotlight.sourceId,
        pinnedBarSourceIds = spotlight.pinnedBarSourceIds,
        favoriteIds = spotlight.favoriteIds,
        onSelectMode = onSelectMode,
        onSelectSource = onSelectSource,
        onToggleBarSource = onToggleBarSource,
        onOpenSource = onOpenSource,
        onRefresh = onRefresh,
        onClickManga = onClickManga,
        onClickRead = onClickRead,
        onToggleFavorite = onToggleFavorite,
        onHeroFocused = onHeroFocused,
        modifier = modifier,
        feedType = spotlight.feedType,
        availableTasteGenres = spotlight.availableTasteGenres,
        selectedMoodGenre = spotlight.selectedMoodGenre,
        onSelectFeedType = onSelectFeedType,
        onSelectMoodGenre = onSelectMoodGenre,
    )
}

@Composable
fun LibrarySpotlightHeader(
    spotlightState: LibrarySpotlightUiState,
    spotlightMode: LibrarySpotlightMode,
    sources: ImmutableList<SpotlightSourceOption>,
    selectedSourceId: Long,
    favoriteIds: Set<Long>,
    onSelectMode: (LibrarySpotlightMode) -> Unit,
    onSelectSource: (Long) -> Unit,
    onRefresh: () -> Unit,
    onClickManga: (Manga) -> Unit,
    onClickRead: (Manga) -> Unit,
    onToggleFavorite: (Manga) -> Unit,
    onHeroFocused: (Manga) -> Unit,
    modifier: Modifier = Modifier,
    pinnedBarSourceIds: Set<Long> = emptySet(),
    onToggleBarSource: (Long) -> Unit = {},
    onOpenSource: (Long) -> Unit = {},
    feedType: LibrarySpotlightFeedType = LibrarySpotlightFeedType.TASTE_POPULAR,
    availableTasteGenres: List<String> = emptyList(),
    selectedMoodGenre: String? = null,
    onSelectFeedType: (LibrarySpotlightFeedType) -> Unit = {},
    onSelectMoodGenre: (String?) -> Unit = {},
) {
    if (spotlightState is LibrarySpotlightUiState.Hidden || spotlightMode == LibrarySpotlightMode.OFF) {
        return
    }

    val haptic = LocalHapticFeedback.current
    var showMoreSourcesDialog by remember { mutableStateOf(false) }
    var showQuickSettingsDialog by remember { mutableStateOf(false) }
    var previewMangaId by remember { mutableStateOf<Long?>(null) }

    val readyData = when (spotlightState) {
        is LibrarySpotlightUiState.Ready -> spotlightState.data
        is LibrarySpotlightUiState.Loading -> spotlightState.previous
        is LibrarySpotlightUiState.Error -> spotlightState.cached
        LibrarySpotlightUiState.Hidden -> null
    }
    val previewItem = remember(previewMangaId, readyData) {
        previewMangaId?.let { id ->
            (readyData?.heroes.orEmpty() + readyData?.picks.orEmpty()).firstOrNull { it.manga.id == id }
        }
    }
    val onLongClickItem: (SpotlightMangaItem) -> Unit = { item ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        previewMangaId = item.manga.id
        if (item.manga.genre.isNullOrEmpty() || item.manga.description.isNullOrBlank()) {
            onHeroFocused(item.manga)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SpotlightControlBar(
            spotlightMode = spotlightMode,
            sources = sources,
            selectedSourceId = selectedSourceId,
            pinnedBarSourceIds = pinnedBarSourceIds,
            onSelectMode = onSelectMode,
            onSelectSource = onSelectSource,
            onOpenMoreSources = { showMoreSourcesDialog = true },
            onRefresh = onRefresh,
            onOpenSettings = { showQuickSettingsDialog = true },
        )

        when (spotlightState) {
            LibrarySpotlightUiState.Hidden -> Unit
            is LibrarySpotlightUiState.Loading -> {
                if (spotlightState.previous != null) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        SpotlightDataBody(
                            data = spotlightState.previous,
                            favoriteIds = favoriteIds,
                            onOpenSource = onOpenSource,
                            onClickManga = onClickManga,
                            onClickRead = onClickRead,
                            onToggleFavorite = onToggleFavorite,
                            onHeroFocused = onHeroFocused,
                            onLongClickManga = onLongClickItem,
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .align(Alignment.TopCenter),
                        )
                    }
                } else {
                    SpotlightLoadingCard(sourceName = spotlightState.sourceName)
                }
            }
            is LibrarySpotlightUiState.Error -> {
                if (spotlightState.cached != null) {
                    SpotlightCachedErrorBanner(
                        message = spotlightState.message,
                        onRetry = onRefresh,
                    )
                    SpotlightDataBody(
                        data = spotlightState.cached,
                        favoriteIds = favoriteIds,
                        onOpenSource = onOpenSource,
                        onClickManga = onClickManga,
                        onClickRead = onClickRead,
                        onToggleFavorite = onToggleFavorite,
                        onHeroFocused = onHeroFocused,
                        onLongClickManga = onLongClickItem,
                    )
                } else {
                    SpotlightErrorCard(
                        sourceName = spotlightState.sourceName,
                        message = spotlightState.message,
                        onRetry = onRefresh,
                        onOpenSettings = { showQuickSettingsDialog = true },
                    )
                }
            }
            is LibrarySpotlightUiState.Ready -> {
                SpotlightDataBody(
                    data = spotlightState.data,
                    favoriteIds = favoriteIds,
                    onOpenSource = onOpenSource,
                    onClickManga = onClickManga,
                    onClickRead = onClickRead,
                    onToggleFavorite = onToggleFavorite,
                    onHeroFocused = onHeroFocused,
                    onLongClickManga = onLongClickItem,
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        )
    }

    if (showMoreSourcesDialog && sources.isNotEmpty()) {
        SpotlightSourcePickerDialog(
            sources = sources,
            selectedSourceId = selectedSourceId,
            pinnedBarSourceIds = pinnedBarSourceIds,
            onToggleBarSource = onToggleBarSource,
            onSelectSource = { sourceId ->
                showMoreSourcesDialog = false
                onSelectSource(sourceId)
            },
            onDismiss = { showMoreSourcesDialog = false },
        )
    }

    if (showQuickSettingsDialog) {
        SpotlightQuickSettingsDialog(
            spotlightMode = spotlightMode,
            feedType = feedType,
            sources = sources,
            selectedSourceId = selectedSourceId,
            pinnedBarSourceIds = pinnedBarSourceIds,
            availableTasteGenres = availableTasteGenres,
            selectedMoodGenre = selectedMoodGenre,
            onSelectMode = { mode ->
                onSelectMode(mode)
                if (mode == LibrarySpotlightMode.OFF) {
                    showQuickSettingsDialog = false
                }
            },
            onSelectFeedType = onSelectFeedType,
            onSelectMoodGenre = onSelectMoodGenre,
            onSelectSource = onSelectSource,
            onOpenFullPicker = {
                showQuickSettingsDialog = false
                showMoreSourcesDialog = true
            },
            onDismiss = { showQuickSettingsDialog = false },
        )
    }

    if (previewItem != null) {
        SpotlightPreviewDialog(
            item = previewItem,
            isFavorite = previewItem.manga.id in favoriteIds || previewItem.manga.favorite,
            onClickRead = {
                previewMangaId = null
                onClickRead(previewItem.manga)
            },
            onToggleFavorite = { onToggleFavorite(previewItem.manga) },
            onOpenDetails = {
                previewMangaId = null
                onClickManga(previewItem.manga)
            },
            onDismiss = { previewMangaId = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpotlightModeAndSourceControls(
    spotlightMode: LibrarySpotlightMode,
    sources: ImmutableList<SpotlightSourceOption>,
    selectedSourceId: Long,
    onSelectMode: (LibrarySpotlightMode) -> Unit,
    onSelectSource: (Long) -> Unit,
    onOpenFullPicker: () -> Unit,
    modifier: Modifier = Modifier,
    pinnedBarSourceIds: Set<Long> = emptySet(),
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(
                LibrarySpotlightMode.OFF to "Off",
                LibrarySpotlightMode.LIBRARY_PICKS to "Library Picks",
                LibrarySpotlightMode.EXTENSION_SPOTLIGHT to "Extension Spotlight",
            ).forEach { (mode, label) ->
                val isSelected = spotlightMode == mode
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectMode(mode) },
                    colors = mochikuFilterChipColors(),
                    border = if (isSelected) null else mochikuCardBorderStroke(),
                    shape = CircleShape,
                    leadingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else {
                        null
                    },
                    label = { Text(label) },
                )
            }
        }

        val description = when (spotlightMode) {
            LibrarySpotlightMode.OFF -> "Classic library view with no spotlight banner."
            LibrarySpotlightMode.LIBRARY_PICKS ->
                "Shows unread highlights from your library matched to your taste (offline)."
            LibrarySpotlightMode.EXTENSION_SPOTLIGHT ->
                "Shows taste-matched picks from an installed extension above your library."
        }
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (spotlightMode == LibrarySpotlightMode.EXTENSION_SPOTLIGHT) {
            val activeSourceId = remember(sources, selectedSourceId) {
                sources.firstOrNull { it.id == selectedSourceId }?.id ?: sources.firstOrNull()?.id ?: -1L
            }
            val visibleChips = remember(sources, activeSourceId, pinnedBarSourceIds) {
                buildVisibleSpotlightChips(sources, activeSourceId, pinnedBarSourceIds, MAX_INLINE_SOURCES)
            }

            if (visibleChips.isEmpty()) {
                Text(
                    text = "No enabled online extensions found. Install or enable one in Browse.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    visibleChips.forEach { source ->
                        val isSelected = source.id == activeSourceId
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectSource(source.id) },
                            colors = mochikuFilterChipColors(),
                            border = if (isSelected) null else mochikuCardBorderStroke(),
                            shape = CircleShape,
                            label = {
                                Text(
                                    text = source.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                    if (sources.isNotEmpty()) {
                        FilterChip(
                            selected = false,
                            onClick = onOpenFullPicker,
                            colors = mochikuFilterChipColors(),
                            border = mochikuCardBorderStroke(),
                            shape = CircleShape,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text("Manage (${sources.size})") },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotlightControlBar(
    spotlightMode: LibrarySpotlightMode,
    sources: ImmutableList<SpotlightSourceOption>,
    selectedSourceId: Long,
    pinnedBarSourceIds: Set<Long>,
    onSelectMode: (LibrarySpotlightMode) -> Unit,
    onSelectSource: (Long) -> Unit,
    onOpenMoreSources: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val activeBarSourceId = if (spotlightMode == LibrarySpotlightMode.EXTENSION_SPOTLIGHT) selectedSourceId else -1L
        val inlineSources = remember(sources, activeBarSourceId, pinnedBarSourceIds) {
            buildVisibleSpotlightChips(sources, activeBarSourceId, pinnedBarSourceIds, MAX_INLINE_SOURCES)
        }
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item(key = "mode_library_picks") {
                val isLibraryPicks = spotlightMode == LibrarySpotlightMode.LIBRARY_PICKS
                FilterChip(
                    selected = isLibraryPicks,
                    onClick = { onSelectMode(LibrarySpotlightMode.LIBRARY_PICKS) },
                    colors = mochikuFilterChipColors(),
                    border = if (isLibraryPicks) null else mochikuCardBorderStroke(),
                    shape = CircleShape,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Bookmark,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                    },
                    label = {
                        Text(
                            text = "Library Picks",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
            items(inlineSources, key = { it.id }) { source ->
                val isSelected = spotlightMode == LibrarySpotlightMode.EXTENSION_SPOTLIGHT && source.id == selectedSourceId
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectSource(source.id) },
                    colors = mochikuFilterChipColors(),
                    border = if (isSelected) null else mochikuCardBorderStroke(),
                    shape = CircleShape,
                    label = {
                        Text(
                            text = source.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
            if (sources.isNotEmpty()) {
                item(key = "more_sources") {
                    FilterChip(
                        selected = false,
                        onClick = onOpenMoreSources,
                        colors = mochikuFilterChipColors(),
                        border = mochikuCardBorderStroke(),
                        shape = CircleShape,
                        label = { Text("More...") },
                    )
                }
            }
        }

        IconButton(
            onClick = onRefresh,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = "Refresh spotlight",
                modifier = Modifier.size(19.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = "Spotlight settings",
                modifier = Modifier.size(19.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SpotlightDataBody(
    data: LibrarySpotlightData,
    favoriteIds: Set<Long>,
    onOpenSource: (Long) -> Unit,
    onClickManga: (Manga) -> Unit,
    onClickRead: (Manga) -> Unit,
    onToggleFavorite: (Manga) -> Unit,
    onHeroFocused: (Manga) -> Unit,
    onLongClickManga: (SpotlightMangaItem) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (data.heroes.isNotEmpty()) {
            SpotlightHeroCarousel(
                heroes = data.heroes,
                favoriteIds = favoriteIds,
                onClickManga = onClickManga,
                onLongClickManga = onLongClickManga,
                onClickRead = onClickRead,
                onToggleFavorite = onToggleFavorite,
                onHeroFocused = onHeroFocused,
            )
        }

        if (data.picks.isNotEmpty()) {
            SpotlightPicksShelf(
                data = data,
                favoriteIds = favoriteIds,
                onOpenSource = onOpenSource,
                onClickManga = onClickManga,
                onLongClickManga = onLongClickManga,
            )
        }
    }
}

@Composable
private fun SpotlightHeroCarousel(
    heroes: ImmutableList<SpotlightMangaItem>,
    favoriteIds: Set<Long>,
    onClickManga: (Manga) -> Unit,
    onLongClickManga: (SpotlightMangaItem) -> Unit,
    onClickRead: (Manga) -> Unit,
    onToggleFavorite: (Manga) -> Unit,
    onHeroFocused: (Manga) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { heroes.size })

    LaunchedEffect(pagerState.currentPage, heroes) {
        val current = heroes.getOrNull(pagerState.currentPage)
        if (current != null && current.manga.genre.isNullOrEmpty()) {
            onHeroFocused(current.manga)
        }
    }

    HorizontalPager(
        state = pagerState,
        contentPadding = PaddingValues(horizontal = 16.dp),
        pageSpacing = 12.dp,
        modifier = Modifier.fillMaxWidth(),
    ) { page ->
        val item = heroes[page]
        val isFavorite = item.manga.id in favoriteIds || item.manga.favorite
        SpotlightHeroCard(
            item = item,
            pageIndex = page,
            totalPages = heroes.size,
            isFavorite = isFavorite,
            onClick = { onClickManga(item.manga) },
            onLongClick = { onLongClickManga(item) },
            onClickRead = { onClickRead(item.manga) },
            onToggleFavorite = { onToggleFavorite(item.manga) },
        )
    }
}

@Composable
private fun SpotlightHeroCard(
    item: SpotlightMangaItem,
    pageIndex: Int,
    totalPages: Int,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onClickRead: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val cardShape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(312.dp)
            .clip(cardShape)
            .border(mochikuCardBorderStroke(), cardShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        MangaCover.Book(
            data = item.manga.asMangaCover(),
            modifier = Modifier.fillMaxSize(),
            contentDescription = item.manga.title,
            shape = cardShape,
            scale = ContentScale.Crop,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.25f),
                        0.32f to Color.Transparent,
                        0.58f to Color.Black.copy(alpha = 0.56f),
                        0.82f to Color.Black.copy(alpha = 0.86f),
                        1.0f to Color.Black.copy(alpha = 0.94f),
                    ),
                ),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.58f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
            ) {
                Text(
                    text = item.badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            if (totalPages > 1) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(totalPages) { dotIdx ->
                            Box(
                                modifier = Modifier
                                    .size(if (dotIdx == pageIndex) 7.dp else 5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (dotIdx == pageIndex) {
                                            Color.White
                                        } else {
                                            Color.White.copy(alpha = 0.38f)
                                        },
                                    ),
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = item.manga.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.subLabel.isNotBlank()) {
                    Text(
                        text = item.subLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onClickRead,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Read Now",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }

                OutlinedButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isFavorite) {
                            Color.White.copy(alpha = 0.18f)
                        } else {
                            Color.Black.copy(alpha = 0.48f)
                        },
                        contentColor = Color.White,
                    ),
                    border = BorderStroke(
                        width = 1.dp,
                        color = Color.White.copy(alpha = if (isFavorite) 0.75f else 0.35f),
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Check else Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isFavorite) "In Library" else "Favorite",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SpotlightPicksShelf(
    data: LibrarySpotlightData,
    favoriteIds: Set<Long>,
    onOpenSource: (Long) -> Unit,
    onClickManga: (Manga) -> Unit,
    onLongClickManga: (SpotlightMangaItem) -> Unit,
) {
    val subLabelColor = if (data.isTasteMatched) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = data.shelfTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (data.isTasteMatched) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = "Taste Match",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            if (data.mode == LibrarySpotlightMode.EXTENSION_SPOTLIGHT && data.sourceId > 0L) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    onClick = { onOpenSource(data.sourceId) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = mochikuCardBorderStroke(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = data.sourceName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = "Open ${data.sourceName}",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        val rows = data.picks.take(6).chunked(3)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowItems.forEach { pick ->
                        val isSaved = pick.manga.id in favoriteIds || pick.manga.favorite
                        SpotlightPickCard(
                            item = pick,
                            isSaved = isSaved,
                            subLabelColor = subLabelColor,
                            onClick = { onClickManga(pick.manga) },
                            onLongClick = { onLongClickManga(pick) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(3 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotlightPickCard(
    item: SpotlightMangaItem,
    isSaved: Boolean,
    subLabelColor: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val coverShape = RoundedCornerShape(12.dp)
    val badge = when {
        isSaved && item.badgeText.isEmpty() -> "SAVED"
        else -> item.badgeText
    }
    Column(
        modifier = modifier
            .clip(coverShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(MangaCover.Book.ratio)
                .clip(coverShape)
                .border(mochikuCardBorderStroke(), coverShape),
        ) {
            MangaCover.Book(
                data = item.manga.asMangaCover(),
                modifier = Modifier.fillMaxSize(),
                contentDescription = item.manga.title,
                shape = coverShape,
                scale = ContentScale.Crop,
            )
            if (badge.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
        Text(
            text = item.manga.title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = item.subLabel,
            style = MaterialTheme.typography.labelSmall,
            color = subLabelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SpotlightLoadingCard(sourceName: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(220.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = mochikuCardBorderStroke(),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Loading spotlight from $sourceName…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SpotlightCachedErrorBanner(
    message: String,
    onRetry: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = mochikuCardBorderStroke(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Showing cached picks ($message)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) {
                Text("Retry")
            }
        }
    }
}

@Composable
private fun SpotlightErrorCard(
    sourceName: String,
    message: String,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = mochikuCardBorderStroke(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Couldn't load spotlight from $sourceName",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onRetry) {
                    Text("Retry")
                }
                OutlinedButton(onClick = onOpenSettings) {
                    Text("Spotlight Settings")
                }
            }
        }
    }
}

@Composable
internal fun SpotlightSourcePickerDialog(
    sources: ImmutableList<SpotlightSourceOption>,
    selectedSourceId: Long,
    onSelectSource: (Long) -> Unit,
    onDismiss: () -> Unit,
    pinnedBarSourceIds: Set<Long> = emptySet(),
    onToggleBarSource: ((Long) -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Spotlight Extensions") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (onToggleBarSource != null) {
                    Text(
                        text = "Tap an extension to load it, or pin it to your quick-switch bar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(sources, key = { it.id }) { source ->
                        val isSelected = source.id == selectedSourceId
                        val isPinnedBar = source.id in pinnedBarSourceIds
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectSource(source.id) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = mochikuCardBorderStroke(),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = source.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                    Text(
                                        text = source.lang.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                if (onToggleBarSource != null) {
                                    IconButton(
                                        onClick = { onToggleBarSource(source.id) },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isPinnedBar) {
                                                Icons.Filled.PushPin
                                            } else {
                                                Icons.Outlined.PushPin
                                            },
                                            contentDescription = if (isPinnedBar) {
                                                "Remove ${source.name} from bar"
                                            } else {
                                                "Pin ${source.name} to bar"
                                            },
                                            tint = if (isPinnedBar) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpotlightQuickSettingsDialog(
    spotlightMode: LibrarySpotlightMode,
    feedType: LibrarySpotlightFeedType,
    sources: ImmutableList<SpotlightSourceOption>,
    selectedSourceId: Long,
    pinnedBarSourceIds: Set<Long>,
    availableTasteGenres: List<String>,
    selectedMoodGenre: String?,
    onSelectMode: (LibrarySpotlightMode) -> Unit,
    onSelectFeedType: (LibrarySpotlightFeedType) -> Unit,
    onSelectMoodGenre: (String?) -> Unit,
    onSelectSource: (Long) -> Unit,
    onOpenFullPicker: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Library Spotlight") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SpotlightModeAndSourceControls(
                    spotlightMode = spotlightMode,
                    sources = sources,
                    selectedSourceId = selectedSourceId,
                    pinnedBarSourceIds = pinnedBarSourceIds,
                    onSelectMode = onSelectMode,
                    onSelectSource = onSelectSource,
                    onOpenFullPicker = onOpenFullPicker,
                )

                if (spotlightMode == LibrarySpotlightMode.EXTENSION_SPOTLIGHT) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Text(
                        text = "Feed",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(
                            LibrarySpotlightFeedType.TASTE_POPULAR to "Taste Popular",
                            LibrarySpotlightFeedType.LATEST to "Latest",
                        ).forEach { (option, label) ->
                            SpotlightChoiceChip(
                                label = label,
                                selected = feedType == option,
                                onClick = { onSelectFeedType(option) },
                            )
                        }
                    }
                }

                if (spotlightMode != LibrarySpotlightMode.OFF && availableTasteGenres.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Text(
                        text = "Taste Mood",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SpotlightChoiceChip(
                            label = "Auto Taste",
                            selected = selectedMoodGenre == null,
                            onClick = { onSelectMoodGenre(null) },
                        )
                        availableTasteGenres.forEach { genre ->
                            SpotlightChoiceChip(
                                label = genre,
                                selected = selectedMoodGenre.equals(genre, ignoreCase = true),
                                onClick = { onSelectMoodGenre(genre) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        },
    )
}

@Composable
private fun SpotlightChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        colors = mochikuFilterChipColors(),
        border = if (selected) null else mochikuCardBorderStroke(),
        shape = CircleShape,
        leadingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            null
        },
        label = {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpotlightPreviewDialog(
    item: SpotlightMangaItem,
    isFavorite: Boolean,
    onClickRead: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenDetails: () -> Unit,
    onDismiss: () -> Unit,
) {
    val manga = item.manga
    var isWaitingForDetails by remember(manga.id) {
        mutableStateOf(manga.description.isNullOrBlank() && manga.source > 0L)
    }
    LaunchedEffect(manga.id, manga.description) {
        if (!manga.description.isNullOrBlank()) {
            isWaitingForDetails = false
        } else if (isWaitingForDetails) {
            delay(3000)
            isWaitingForDetails = false
        }
    }

    val credits = remember(manga.author, manga.artist) {
        listOfNotNull(
            manga.author?.trim()?.takeIf { it.isNotEmpty() },
            manga.artist?.trim()?.takeIf { it.isNotEmpty() && !it.equals(manga.author?.trim(), ignoreCase = true) },
        ).joinToString(" • ")
    }
    val metaLine = remember(manga.status, item.badgeText, item.subLabel) {
        listOfNotNull(
            statusLabel(manga.status),
            item.badgeText.takeIf { it.isNotBlank() },
            item.subLabel.takeIf { it.isNotBlank() },
        ).distinct().joinToString(" · ")
    }
    val genres = remember(manga.genre) {
        manga.genre.orEmpty()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(5)
    }
    val synopsis = manga.description?.trim()?.takeIf { it.isNotEmpty() }

    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    val coverShape = RoundedCornerShape(10.dp)
                    MangaCover.Book(
                        data = manga.asMangaCover(),
                        modifier = Modifier
                            .width(86.dp)
                            .aspectRatio(MangaCover.Book.ratio)
                            .clip(coverShape)
                            .border(mochikuCardBorderStroke(), coverShape),
                        contentDescription = manga.title,
                        shape = coverShape,
                        scale = ContentScale.Crop,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = manga.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (credits.isNotEmpty()) {
                            Text(
                                text = credits,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (metaLine.isNotEmpty()) {
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (genres.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        genres.forEach { genre ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = mochikuCardBorderStroke(),
                            ) {
                                Text(
                                    text = genre,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 176.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = synopsis ?: if (isWaitingForDetails) {
                            "Fetching synopsis…"
                        } else {
                            "No synopsis available."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (synopsis != null) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onClickRead,
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Read Now",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    OutlinedButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        border = mochikuCardBorderStroke(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Check else Icons.Outlined.Bookmark,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isFavorite) "In Library" else "Favorite",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenDetails) {
                Text("Open Details")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}
