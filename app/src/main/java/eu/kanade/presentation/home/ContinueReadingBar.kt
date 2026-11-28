package eu.kanade.presentation.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeEffect
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.ui.home.ContinueReadingBarState
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.history.model.ContinueReadingItem
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.domain.manga.model.MangaCover as DomainMangaCover

/**
 * Floating capsule bar positioned above the bottom navigation pill to jump directly back into the
 * most recently read series or swipe away for the current reading session.
 */
@Composable
fun ContinueReadingBar(
    state: ContinueReadingBarState,
    visible: Boolean,
    onBarClick: (ContinueReadingItem) -> Unit,
    onResumeClick: (ContinueReadingItem) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
) {
    var lastItem by remember { mutableStateOf<ContinueReadingItem?>(null) }
    if (state is ContinueReadingBarState.Visible) {
        lastItem = state.item
    }

    val shouldShow = visible && state is ContinueReadingBarState.Visible && lastItem != null

    AnimatedVisibility(
        visible = shouldShow,
        enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
        modifier = modifier,
    ) {
        val item = lastItem ?: return@AnimatedVisibility
        key(item.mangaId, item.chapter.id, item.lastReadAt) {
            ContinueReadingCapsule(
                item = item,
                onBarClick = { onBarClick(item) },
                onResumeClick = { onResumeClick(item) },
                onDismiss = onDismiss,
                hazeState = hazeState,
            )
        }
    }
}

@Composable
private fun ContinueReadingCapsule(
    item: ContinueReadingItem,
    onBarClick: () -> Unit,
    onResumeClick: () -> Unit,
    onDismiss: () -> Unit,
    hazeState: HazeState? = null,
) {
    val haptic = LocalHapticFeedback.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { target ->
            if (target == SwipeToDismissBoxValue.StartToEnd || target == SwipeToDismissBoxValue.EndToStart) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onDismiss()
                true
            } else {
                false
            }
        },
        positionalThreshold = { totalDistance -> totalDistance * 0.25f },
    )

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {},
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 8.dp),
    ) {
        ContinueReadingCapsuleSurface(
            item = item,
            onBarClick = onBarClick,
            onResumeClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onResumeClick()
            },
            hazeState = hazeState,
        )
    }
}

@Composable
private fun ContinueReadingCapsuleSurface(
    item: ContinueReadingItem,
    onBarClick: () -> Unit,
    onResumeClick: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDarkSurface = colorScheme.surface.luminance() < 0.5f
    val containerColor = colorScheme.surfaceContainer.copy(alpha = if (isDarkSurface) 0.70f else 0.84f)
    val pageNumber = (item.chapter.lastPageRead + 1).coerceAtLeast(1L)
    val subtitle = if (item.chapter.isRecognizedNumber) {
        stringResource(
            KMR.strings.continue_reading_chapter_page,
            formatChapterNumber(item.chapter.chapterNumber),
            pageNumber,
        )
    } else {
        stringResource(
            KMR.strings.continue_reading_chapter_name_page,
            item.chapter.name,
            pageNumber,
        )
    }

    Surface(
        onClick = onBarClick,
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(50),
                spotColor = colorScheme.scrim.copy(alpha = 0.30f),
                ambientColor = colorScheme.scrim.copy(alpha = 0.18f),
            )
            .clip(RoundedCornerShape(50))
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
            ),
        shape = RoundedCornerShape(50),
        color = if (hazeState != null) Color.Transparent else containerColor,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    if (isDarkSurface) {
                        Color.White.copy(alpha = 0.22f)
                    } else {
                        colorScheme.outlineVariant.copy(alpha = 0.55f)
                    },
                    colorScheme.outlineVariant.copy(alpha = if (isDarkSurface) 0.35f else 0.45f),
                ),
            ),
        ),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MangaCover.Square(
                data = item.coverData,
                shape = CircleShape,
                modifier = Modifier.size(34.dp),
                size = MangaCover.Size.Normal,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
            ) {
                Text(
                    text = item.mangaTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Surface(
                onClick = onResumeClick,
                modifier = Modifier.size(34.dp),
                shape = CircleShape,
                color = if (isDarkSurface) colorScheme.onSurface.copy(alpha = 0.14f) else colorScheme.primary,
                contentColor = if (isDarkSurface) Color.White else colorScheme.onPrimary,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isDarkSurface) {
                        Color.White.copy(alpha = 0.18f)
                    } else {
                        colorScheme.primary.copy(alpha = 0.25f)
                    },
                ),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(KMR.strings.action_resume_reading),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun ContinueReadingBarPreview() {
    TachiyomiPreviewTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.padding(24.dp)) {
                ContinueReadingCapsuleSurface(
                    item = ContinueReadingItem(
                        mangaId = 1L,
                        mangaTitle = "Chainsaw Man",
                        coverData = DomainMangaCover(
                            mangaId = 1L,
                            sourceId = 1L,
                            isMangaFavorite = true,
                            ogUrl = null,
                            lastModified = 0L,
                        ),
                        chapter = Chapter.create().copy(
                            id = 10L,
                            mangaId = 1L,
                            chapterNumber = 142.0,
                            lastPageRead = 14L,
                        ),
                        lastReadAt = 1_000L,
                    ),
                    onBarClick = {},
                    onResumeClick = {},
                )
            }
        }
    }
}
