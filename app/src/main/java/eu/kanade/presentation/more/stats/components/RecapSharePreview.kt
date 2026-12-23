package eu.kanade.presentation.more.stats.components

// KMK -->
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.ExportCovers
import eu.kanade.presentation.components.ExportSnapshot
import eu.kanade.presentation.components.LocalExportCovers
import eu.kanade.presentation.components.Studio
import eu.kanade.presentation.components.StudioScaffold
import eu.kanade.presentation.components.mochikuCardBorderStroke
import eu.kanade.presentation.components.mochikuFilterChipColors
import eu.kanade.presentation.components.recordHighResExport
import eu.kanade.presentation.components.rememberHighResExportController
import eu.kanade.presentation.more.profile.PassportSnapshot
import eu.kanade.presentation.more.profile.SharePrivacy
import kotlinx.coroutines.launch
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
// KMK <--

internal const val PAGE_TOP_FIVE = 0
internal const val PAGE_TEMPO = 1
internal const val PAGE_RECEIPT = 2
internal const val PAGE_READER_ID = 3
internal const val PAGE_BARCODE = 4
internal const val PAGE_STAMPS = 5
internal const val PAGE_OTAKU_RANK = 6
private const val PAGE_COUNT = 7

private const val STORY_EXPORT_WIDTH_PX = 1080
private const val STORY_EXPORT_HEIGHT_PX = 1920

// KMK -->
internal fun recapExportSnapshot(page: Int, hideDetails: Boolean, imageReady: Boolean): ExportSnapshot? {
    if (page == PAGE_READER_ID && !hideDetails && !imageReady) return null
    return ExportSnapshot(IntSize(STORY_EXPORT_WIDTH_PX, STORY_EXPORT_HEIGHT_PX), "Recaps", "mochiku-recap", "recap")
}

@Composable
fun RecapSharePreviewDialog(
    snapshot: PassportSnapshot,
    initialPage: Int = PAGE_RECEIPT,
    onDismissRequest: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme

    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, PAGE_COUNT - 1),
        pageCount = { PAGE_COUNT },
    )

    var hideDetails by remember { mutableStateOf(false) }
    val data = remember(snapshot, hideDetails) {
        snapshot.share(if (hideDetails) SharePrivacy.Hidden else SharePrivacy.Visible)
    }
    var isReaderIdImageReady by remember(data.profile.photoPath, hideDetails) { mutableStateOf(data.profile.photoPath == null) }

    val exportController = rememberHighResExportController()

    val cardLabels = listOf(
        stringResource(KMR.strings.recap_share_card_top5),
        stringResource(KMR.strings.recap_share_card_tempo),
        stringResource(KMR.strings.recap_share_card_receipt),
        stringResource(KMR.strings.recap_share_card_id),
        stringResource(KMR.strings.recap_share_card_barcode),
        stringResource(KMR.strings.recap_share_card_stamps),
        stringResource(KMR.strings.recap_share_card_rank),
    )
    val currentPageLabel = cardLabels.getOrElse(pagerState.currentPage) { cardLabels.first() }
    val covers = remember { ExportCovers() }
    val page = pagerState.currentPage
    val imageReady = page != PAGE_READER_ID || hideDetails || isReaderIdImageReady
    val exportSnapshot = remember(data, page, hideDetails, imageReady, pagerState.isScrollInProgress) {
        if (pagerState.isScrollInProgress) {
            null
        } else {
            recapExportSnapshot(
                page = page,
                hideDetails = hideDetails,
                imageReady = imageReady,
            )
        }
    }
    val preview = if (page == PAGE_TOP_FIVE) covers.readyPreview(exportSnapshot) else exportSnapshot
    StudioScaffold(
        studio = Studio.Recap,
        onDismissRequest = onDismissRequest,
        preview = preview,
        capture = exportController::captureBitmap,
        headerActions = {
            Surface(
                shape = RoundedCornerShape(50),
                color = colors.surfaceContainer,
                border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.5f)),
            ) {
                Text(
                    text = currentPageLabel,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        },
    ) { busy ->
        // Card switcher chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            cardLabels.forEachIndexed { idx, label ->
                val selected = pagerState.currentPage == idx
                FilterChip(
                    selected = selected,
                    enabled = !busy,
                    onClick = { scope.launch { pagerState.animateScrollToPage(idx) } },
                    colors = mochikuFilterChipColors(),
                    border = if (selected) null else mochikuCardBorderStroke(),
                    shape = CircleShape,
                    label = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // 9:16 Story Card Pager
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !busy,
            beyondViewportPageCount = 2,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { page ->
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                val fittedWidth = min(maxWidth, maxHeight * (9f / 16f))
                Box(
                    modifier = Modifier
                        .width(fittedWidth)
                        .aspectRatio(9f / 16f)
                        .clip(RoundedCornerShape(18.dp))
                        .border(
                            1.dp,
                            colors.outlineVariant.copy(alpha = 0.45f),
                            RoundedCornerShape(18.dp),
                        ),
                ) {
                    val exportModifier = if (page == pagerState.currentPage) {
                        Modifier.fillMaxSize().recordHighResExport(exportController, preview)
                    } else {
                        Modifier.fillMaxSize()
                    }
                    Box(modifier = exportModifier) {
                        when (page) {
                            PAGE_TOP_FIVE -> CompositionLocalProvider(LocalExportCovers provides covers) {
                                TopFiveShareCard(data = data)
                            }
                            PAGE_TEMPO -> TempoShareCard(data = data)
                            PAGE_RECEIPT -> ReceiptShareCard(data = data)
                            PAGE_READER_ID -> ReaderIdShareCard(
                                data = data,
                                onImageReadyChanged = { isReaderIdImageReady = it },
                            )
                            PAGE_BARCODE -> BarcodeShareCard(data = data)
                            PAGE_STAMPS -> StampsShareCard(data = data)
                            else -> OtakuRankShareCard(data = data)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Privacy Switch Row
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surfaceContainer,
            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(KMR.strings.recap_share_hide_details),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                )
                Switch(
                    checked = hideDetails,
                    enabled = !busy,
                    onCheckedChange = { hideDetails = it },
                )
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}
// KMK <--
