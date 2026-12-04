package eu.kanade.presentation.more.stats.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.presentation.components.mochikuCardBorderStroke
import eu.kanade.presentation.components.mochikuFilterChipColors
import eu.kanade.presentation.components.recordHighResExport
import eu.kanade.presentation.components.rememberHighResExportController
import eu.kanade.presentation.components.saveBitmapToPicturesSubfolder
import eu.kanade.presentation.components.shareBitmapPng
import eu.kanade.tachiyomi.util.system.toast
import exh.log.xLogE
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

internal const val PAGE_TOP_FIVE = 0
internal const val PAGE_TEMPO = 1
internal const val PAGE_RECEIPT = 2
internal const val PAGE_READER_ID = 3
internal const val PAGE_BARCODE = 4
internal const val PAGE_STAMPS = 5
private const val PAGE_COUNT = 6

private const val STORY_EXPORT_WIDTH_PX = 1080
private const val STORY_EXPORT_HEIGHT_PX = 1920

@Composable
fun RecapSharePreviewDialog(
    data: RecapShareData,
    initialPage: Int = PAGE_RECEIPT,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme

    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, PAGE_COUNT - 1),
        pageCount = { PAGE_COUNT },
    )

    var hideDetails by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var isReaderIdImageReady by remember(data.photoPath) { mutableStateOf(data.photoPath == null) }

    val exportController = rememberHighResExportController()

    val isCurrentPageReady = when (pagerState.currentPage) {
        PAGE_READER_ID -> hideDetails || isReaderIdImageReady
        else -> true
    }

    val cardLabels = listOf(
        stringResource(KMR.strings.recap_share_card_top5),
        stringResource(KMR.strings.recap_share_card_tempo),
        stringResource(KMR.strings.recap_share_card_receipt),
        stringResource(KMR.strings.recap_share_card_id),
        stringResource(KMR.strings.recap_share_card_barcode),
        stringResource(KMR.strings.recap_share_card_stamps),
    )
    val currentPageLabel = cardLabels.getOrElse(pagerState.currentPage) { cardLabels.first() }

    val performSave: () -> Unit = {
        if (!isExporting && isCurrentPageReady) {
            isExporting = true
            scope.launch {
                try {
                    val bitmap = exportController.captureBitmap(STORY_EXPORT_WIDTH_PX, STORY_EXPORT_HEIGHT_PX)
                    saveBitmapToPicturesSubfolder(
                        bitmap = bitmap,
                        fileName = "mochiku-recap-${System.currentTimeMillis()}",
                        subfolder = "Recaps",
                    )
                    context.toast(KMR.strings.recap_saved_gallery)
                } catch (e: Exception) {
                    xLogE("Failed to save recap card", e)
                    context.toast(KMR.strings.recap_share_failed)
                } finally {
                    isExporting = false
                }
            }
        }
    }

    val savePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) performSave()
    }

    val onSaveClick: () -> Unit = {
        val needsLegacyStoragePermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_DENIED
        if (needsLegacyStoragePermission) {
            savePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            performSave()
        }
    }

    val onShareClick: () -> Unit = {
        if (!isExporting && isCurrentPageReady) {
            isExporting = true
            scope.launch {
                try {
                    val bitmap = exportController.captureBitmap(STORY_EXPORT_WIDTH_PX, STORY_EXPORT_HEIGHT_PX)
                    shareBitmapPng(
                        context = context,
                        bitmap = bitmap,
                        fileName = "recap-${System.currentTimeMillis()}",
                    )
                } catch (e: Exception) {
                    xLogE("Failed to share recap card", e)
                    context.toast(KMR.strings.recap_share_failed)
                } finally {
                    isExporting = false
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = colors.background,
            contentColor = colors.onBackground,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(onClick = onDismissRequest) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(MR.strings.action_close),
                            )
                        }
                        Text(
                            text = stringResource(KMR.strings.recap_share_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }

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
                }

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
                                Modifier.fillMaxSize().recordHighResExport(exportController)
                            } else {
                                Modifier.fillMaxSize()
                            }
                            Box(modifier = exportModifier) {
                                when (page) {
                                    PAGE_TOP_FIVE -> TopFiveShareCard(data = data, hideDetails = hideDetails)
                                    PAGE_TEMPO -> TempoShareCard(data = data, hideDetails = hideDetails)
                                    PAGE_RECEIPT -> ReceiptShareCard(data = data, hideDetails = hideDetails)
                                    PAGE_READER_ID -> ReaderIdShareCard(
                                        data = data,
                                        hideDetails = hideDetails,
                                        onImageReadyChanged = { isReaderIdImageReady = it },
                                    )
                                    PAGE_BARCODE -> BarcodeShareCard(data = data, hideDetails = hideDetails)
                                    else -> StampsShareCard(data = data, hideDetails = hideDetails)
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
                            onCheckedChange = { hideDetails = it },
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onSaveClick,
                        enabled = isCurrentPageReady && !isExporting,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Save,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(KMR.strings.recap_save_png),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }

                    Button(
                        onClick = onShareClick,
                        enabled = isCurrentPageReady && !isExporting,
                        modifier = Modifier
                            .weight(1.25f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        if (isExporting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colors.onPrimary,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (!isCurrentPageReady) {
                                stringResource(KMR.strings.recap_share_loading_images)
                            } else {
                                stringResource(KMR.strings.action_share_recap)
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}
