package eu.kanade.presentation.more.stats.components

// KMK -->
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.request.ImageRequest
import eu.kanade.presentation.components.ExportCover
import eu.kanade.presentation.components.forExport
import eu.kanade.presentation.components.mochikuCardBorderStroke
import eu.kanade.presentation.more.profile.ID_CARD_ASPECT
import eu.kanade.presentation.more.profile.MochikuIdCardBackContent
import eu.kanade.presentation.more.profile.MochikuIdCardFrontContent
import eu.kanade.presentation.more.profile.MochikuMangaStat
import eu.kanade.presentation.more.profile.PassportReceipt
import eu.kanade.presentation.more.profile.PassportShare
import eu.kanade.presentation.more.profile.PassportSnapshot
import eu.kanade.presentation.more.profile.ReaderProfile
import eu.kanade.presentation.more.profile.ReceiptItems
import eu.kanade.presentation.more.profile.SharePrivacy
import eu.kanade.presentation.more.profile.computeRecapStats
import eu.kanade.presentation.more.profile.mochikuDotColor
import eu.kanade.presentation.more.profile.mochikuDotMatrix
import eu.kanade.presentation.more.profile.rememberRankTierPalette
import eu.kanade.presentation.more.profile.thermalPaper
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import tachiyomi.domain.history.model.PassportStamp
import tachiyomi.domain.history.model.StampState
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

@Composable
fun TopFiveShareCard(
    data: PassportShare,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val topFive = data.topFive

    StoryCardShell(
        monthLabel = data.monthLabel,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val rankPalette = rememberRankTierPalette(data.rankProgress.tier)
            val numberFormat = remember { NumberFormat.getIntegerInstance() }
            val formattedChapters = remember(data.receipt.chaptersRead) {
                numberFormat.format(data.receipt.chaptersRead)
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = colorScheme.surfaceContainer,
                border = mochikuCardBorderStroke(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(rankPalette.accent),
                    )
                    Text(
                        text = "$formattedChapters ch · ${data.rankProgress.tier.code}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = "${data.profile.username}'s Top 5",
                fontSize = 19.sp,
                fontWeight = FontWeight.Black,
                color = colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (topFive.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colorScheme.surfaceContainer,
                    border = mochikuCardBorderStroke(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Read chapters to build your Top 5 card.",
                        fontSize = 12.sp,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            } else {
                topFive.forEach { entry ->
                    val row = entry.stat
                    val isFirst = entry.rank == 1
                    val ratio = entry.shareOfHero
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isFirst) colorScheme.surfaceContainerHigh else colorScheme.surfaceContainer,
                        border = if (isFirst) {
                            BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.6f))
                        } else {
                            mochikuCardBorderStroke()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 9.dp, vertical = if (isFirst) 8.dp else 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "#${entry.rank}",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                fontSize = if (isFirst) 13.sp else 11.sp,
                                color = if (isFirst) colorScheme.primary else colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(20.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .width(if (isFirst) 30.dp else 24.dp)
                                    .height(if (isFirst) 42.dp else 33.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(colorScheme.surfaceContainerHighest),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (row.cover != null) {
                                    val req = remember(row.cover) {
                                        ImageRequest.Builder(context)
                                            .data(row.cover)
                                            .size(240, 340)
                                            // KMK -->
                                            .forExport()
                                            // KMK <--
                                            .build()
                                    }
                                    // KMK -->
                                    ExportCover(
                                        request = req,
                                        title = row.title,
                                        error = {
                                            Icon(
                                                imageVector = Icons.Outlined.Book,
                                                contentDescription = null,
                                                tint = colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(13.dp),
                                            )
                                        },
                                    )
                                    // KMK <--
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.Book,
                                        contentDescription = null,
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = row.title,
                                        fontSize = if (isFirst) 11.5.sp else 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isFirst) colorScheme.primary else colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 6.dp),
                                    )
                                    Text(
                                        text = "${row.chaptersRead} ch",
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.5.sp,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(colorScheme.surfaceContainerHighest),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(ratio)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(50))
                                            .background(
                                                if (isFirst) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TempoShareCard(
    data: PassportShare,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val buckets = remember(data.hourlyBuckets) {
        if (data.hourlyBuckets.size == 24) data.hourlyBuckets else List(24) { 0L }
    }
    val maxWeight = buckets.maxOrNull()?.coerceAtLeast(1L) ?: 1L

    StoryCardShell(
        monthLabel = data.monthLabel,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            data.favoriteWeekday?.let { day ->
                Text(
                    text = "PEAK DAY · ${day.uppercase(Locale.ENGLISH)}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = data.peakRangeLabel?.replace(" - ", " – ") ?: "No peak hour yet",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Default,
                    fontFeatureSettings = "tnum",
                    letterSpacing = if (data.peakRangeLabel != null) (-0.4).sp else 0.sp,
                ),
                color = if (data.peakRangeLabel != null) colorScheme.onBackground else colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surfaceContainer,
                border = mochikuCardBorderStroke(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(74.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        for (hr in 0 until 24) {
                            val value = buckets[hr]
                            val isPeak = hr in data.hourlyPeakHours
                            val barH = if (value <= 0L) 3.dp else (6f + 64f * (value.toFloat() / maxWeight.toFloat())).dp
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(barH)
                                    .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                                    .background(if (isPeak) colorScheme.primary else colorScheme.surfaceContainerHighest),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        listOf("00", "06", "12", "18", "23").forEach { lbl ->
                            Text(lbl, fontFamily = FontFamily.Monospace, fontSize = 8.sp, color = colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            if (data.personaBadge != null || data.readerStyle != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colorScheme.surfaceContainer,
                    border = mochikuCardBorderStroke(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        data.personaBadge?.let { badge ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f, fill = false),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(colorScheme.primary),
                                )
                                Text(
                                    text = badge.lowercase(Locale.ENGLISH).replaceFirstChar { it.uppercase(Locale.ENGLISH) },
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (data.personaBadge != null && data.readerStyle != null) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(12.dp)
                                    .background(colorScheme.outlineVariant),
                            )
                        }
                        data.readerStyle?.let { style ->
                            Text(
                                text = style.badgeLabel
                                    .lowercase(Locale.ENGLISH)
                                    .replaceFirstChar { it.uppercase(Locale.ENGLISH) },
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                }
            }

            if (data.peakSharePct > 0) {
                Text(
                    text = "${data.peakSharePct}% of reading happened here",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onBackground,
                )
            }

            StorySummaryStrip(data.receipt)
        }
    }
}

@Composable
fun ReceiptShareCard(
    data: PassportShare,
    modifier: Modifier = Modifier,
) {
    StoryCardShell(
        monthLabel = data.monthLabel,
        modifier = modifier,
    ) {
        MochikuThermalReceiptPaper(
            receipt = data.receipt,
            modifier = Modifier.fillMaxWidth(0.92f),
        )
    }
}

@Composable
fun ReaderIdShareCard(
    data: PassportShare,
    modifier: Modifier = Modifier,
    onImageReadyChanged: (Boolean) -> Unit = {},
) {
    val avatarPath = data.profile.photoPath
    var avatarLoaded by remember(avatarPath) { mutableStateOf(avatarPath == null) }

    LaunchedEffect(avatarPath, avatarLoaded) {
        onImageReadyChanged(avatarLoaded)
    }

    StoryCardShell(
        monthLabel = data.monthLabel,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ID_CARD_ASPECT)
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        RoundedCornerShape(22.dp),
                    ),
            ) {
                MochikuIdCardFrontContent(
                    username = data.profile.username,
                    photoPath = avatarPath,
                    cardNumber = data.profile.cardNumber,
                    joinedDate = data.profile.joinedDate,
                    onEditProfileClick = null,
                    hintText = "MOCHIKU PASSPORT",
                    disableHardwareBitmap = true,
                    onAvatarSettled = { avatarLoaded = true },
                    recentStamps = data.unlockedStamps,
                    rankBadge = data.rankProgress.idBadgeText,
                    rankTier = data.rankProgress.tier,
                )
            }

            StorySummaryStrip(data.receipt)
        }
    }
}

@Composable
fun BarcodeShareCard(
    data: PassportShare,
    modifier: Modifier = Modifier,
) {
    StoryCardShell(
        monthLabel = data.monthLabel,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ID_CARD_ASPECT)
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        RoundedCornerShape(22.dp),
                    ),
            ) {
                MochikuIdCardBackContent(
                    barcode = data.barcode,
                    username = data.profile.username,
                    isScanning = false,
                    isVerified = false,
                    statusText = "${data.receipt.chaptersRead} CHAPTERS VERIFIED",
                )
            }

            StorySummaryStrip(data.receipt)
        }
    }
}

@Composable
fun StampsShareCard(
    data: PassportShare,
    modifier: Modifier = Modifier,
) {
    val earnedStamps = data.unlockedStamps
    val colorScheme = MaterialTheme.colorScheme

    StoryCardShell(
        monthLabel = data.monthLabel,
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${data.profile.username.uppercase()}'S STAMPS",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${earnedStamps.size} / ${PassportStamp.entries.size} MILESTONES",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colorScheme.onSurface,
                    )
                }

                if (earnedStamps.isEmpty()) {
                    Text(
                        text = stringResource(KMR.strings.recap_share_stamps_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 28.dp),
                    )
                } else {
                    val badgeSize = if (earnedStamps.size > 9) 68.dp else 84.dp
                    val rowSpacing = if (earnedStamps.size > 9) 8.dp else 10.dp
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(rowSpacing),
                    ) {
                        earnedStamps.chunked(3).forEach { rowStamps ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                rowStamps.forEach { state ->
                                    PassportStampBadge(
                                        state = state,
                                        size = badgeSize,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OtakuRankShareCard(
    data: PassportShare,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val rank = data.rankProgress
    val palette = rememberRankTierPalette(rank.tier)
    val numberFormat = remember { NumberFormat.getIntegerInstance() }
    val chaptersFormatted = remember(rank.chaptersRead) { numberFormat.format(rank.chaptersRead) }

    StoryCardShell(
        monthLabel = data.monthLabel,
        modifier = modifier,
    ) {
        val hairline = colorScheme.onBackground.copy(alpha = 0.14f)
        val next = rank.nextTier
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = data.profile.username,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = data.profile.cardNumber,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                HorizontalDivider(color = hairline, thickness = 1.dp)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = rank.tier.code,
                    fontSize = 78.sp,
                    lineHeight = 78.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Serif,
                    color = palette.accent,
                    maxLines = 1,
                )
                Text(
                    text = rank.title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalDivider(color = hairline, thickness = 1.dp)
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = chaptersFormatted,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = colorScheme.onBackground,
                    )
                    Text(
                        text = if (rank.chaptersRead == 1) "chapter read" else "chapters read",
                        fontSize = 12.sp,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
                LinearProgressIndicator(
                    progress = { rank.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(50)),
                    color = palette.accent,
                    trackColor = hairline,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = numberFormat.format(rank.currentTierMin),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (next != null) {
                            "${numberFormat.format(next.minChapters)} · ${next.tier.code}"
                        } else {
                            stringResource(KMR.strings.otaku_rank_max_reached)
                        },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
                data.readerStyle?.let { style ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(colorScheme.primary),
                        )
                        Text(
                            text = "${
                                style.badgeLabel
                                    .lowercase(Locale.ENGLISH)
                                    .replaceFirstChar { it.uppercase(Locale.ENGLISH) }
                            } · ${style.statsLine}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StoryCardShell(
    monthLabel: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val backgroundColor = colorScheme.background
    val dotColor = mochikuDotColor(surfaceColor = backgroundColor, onBackgroundColor = colorScheme.onBackground)
    val labelColor = colorScheme.onSurfaceVariant

    Column(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(9f / 16f)
            .background(backgroundColor)
            .mochikuDotMatrix(dotColor = dotColor, spacing = 28.dp, radius = 1.3.dp)
            .padding(horizontal = 20.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = monthLabel.uppercase(),
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
            color = labelColor,
        )

        Spacer(Modifier.weight(1f))
        content()
        Spacer(Modifier.weight(1f))

        Text(
            text = "餅ク Mochiku",
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = labelColor,
        )
    }
}

@Composable
private fun StorySummaryStrip(receipt: PassportReceipt) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            StoryStatMetric(value = receipt.durationFormatted, label = "TIME")
            StoryStatMetric(value = receipt.chaptersRead.toString(), label = "CHAPTERS")
            StoryStatMetric(value = receipt.libraryCount.toString(), label = "TITLES")
        }
    }
}

@Composable
private fun StoryStatMetric(value: String, label: String) {
    val colorScheme = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = colorScheme.onSurface,
        )
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            letterSpacing = 1.sp,
            color = colorScheme.onSurfaceVariant,
        )
    }
}

/** Shared vintage serrated thermal receipt card reused by both the Stats dialog and 9:16 Share Card. */
@Composable
internal fun MochikuThermalReceiptPaper(
    receipt: PassportReceipt,
    modifier: Modifier = Modifier,
    footerContent: @Composable ColumnScope.() -> Unit = {},
) {
    Box(
        modifier = modifier
            .thermalPaper(detailed = false)
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 28.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "MOCHIKU MANGA MART",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                color = Color.Black,
            )
            Text(
                text = "餅ク · FRESH STORIES DAILY",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = Color(0xFF555555),
            )
            Text(
                text = "--------------------------------------",
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF888888),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("READER: ${receipt.username}", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = Color.Black)
                Text("TXN: #${receipt.cardNumberSuffix}", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = Color.Black)
            }
            Text(
                text = "--------------------------------------",
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF888888),
            )

            ReceiptItems(receipt, detailed = false)

            Text(
                text = "--------------------------------------",
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF888888),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("TOTAL CHAPTERS:", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Color.Black)
                Text("${receipt.chaptersRead}", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = Color.Black)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("READ DURATION:", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Color.Black)
                Text(receipt.durationFormatted, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = Color.Black)
            }
            Text(
                text = "--------------------------------------",
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF888888),
            )
            Text(
                text = "END OF LINE",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                fontSize = 12.sp,
                color = Color.Black,
            )
            Text(
                text = "||||||| | ||||| |||| | ||||||||",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
            )

            footerContent()
        }
    }
}

private val SampleSnapshot = PassportSnapshot(
    profile = ReaderProfile("Fify", null, "61280033952", "10 Nov 2026"),
    data = computeRecapStats(
        entries = emptyList(),
        libraryMangaList = emptyList(),
        allTimeDurationMs = 0,
        now = LocalDate.of(2026, 11, 10),
    ).copy(
        monthChaptersRead = 42,
        monthDurationFormatted = "6h 18m",
        libraryCount = 128,
        topMangaList = listOf(
            MochikuMangaStat(1, "One Piece", null, null, 15, 7_800_000),
            MochikuMangaStat(2, "Sakamoto Days", null, null, 12, 6_300_000),
            MochikuMangaStat(3, "Kagurabachi", null, null, 9, 4_320_000),
        ),
    ),
    stamps = listOf(
        StampState(PassportStamp.FIRST_PAGE, 1, 1, unlockedAt = 1_794_300_000_000L, isSeen = true),
        StampState(PassportStamp.BOOKWORM_100, 100, 100, unlockedAt = 1_794_310_000_000L, isSeen = true),
        StampState(PassportStamp.STREAK_7, 7, 7, unlockedAt = 1_794_320_000_000L, isSeen = true),
    ),
)

@PreviewLightDark
@Composable
private fun ReceiptShareCardPreview() {
    TachiyomiPreviewTheme {
        ReceiptShareCard(data = SampleSnapshot.share(SharePrivacy.Visible))
    }
}

@PreviewLightDark
@Composable
private fun ReaderIdShareCardPreview() {
    TachiyomiPreviewTheme {
        ReaderIdShareCard(data = SampleSnapshot.share(SharePrivacy.Visible))
    }
}

@PreviewLightDark
@Composable
private fun BarcodeShareCardPreview() {
    TachiyomiPreviewTheme {
        BarcodeShareCard(data = SampleSnapshot.share(SharePrivacy.Hidden))
    }
}

@PreviewLightDark
@Composable
private fun StampsShareCardPreview() {
    TachiyomiPreviewTheme {
        StampsShareCard(data = SampleSnapshot.share(SharePrivacy.Visible))
    }
}

@PreviewLightDark
@Composable
private fun OtakuRankShareCardPreview() {
    TachiyomiPreviewTheme {
        OtakuRankShareCard(data = SampleSnapshot.share(SharePrivacy.Visible))
    }
}
// KMK <--
