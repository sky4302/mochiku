// KMK -->
package eu.kanade.presentation.more.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import java.text.NumberFormat
import java.util.Locale

internal data class RankTierPalette(
    val accent: Color,
    val border: Color,
    val container: Color,
)

@Composable
internal fun rememberRankTierPalette(tier: RankTier): RankTierPalette {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background.luminance() < 0.5f
    return remember(tier, isDark, colorScheme.primary, colorScheme.outlineVariant) {
        when (tier) {
            RankTier.UNRANKED -> RankTierPalette(
                accent = if (isDark) Color(0xFF9CA3AF) else Color(0xFF4B5563),
                border = colorScheme.outlineVariant,
                container = colorScheme.surfaceContainerHighest,
            )
            RankTier.E -> RankTierPalette(
                accent = if (isDark) Color(0xFFB4BDC9) else Color(0xFF475569),
                border = if (isDark) Color(0xFF64748B) else Color(0xFF64748B),
                container = Color(0xFF64748B).copy(alpha = if (isDark) 0.18f else 0.12f),
            )
            RankTier.D -> RankTierPalette(
                accent = if (isDark) Color(0xFFFB923C) else Color(0xFFC2410C),
                border = if (isDark) Color(0xFFF97316) else Color(0xFFEA580C),
                container = Color(0xFFF97316).copy(alpha = if (isDark) 0.18f else 0.12f),
            )
            RankTier.C -> RankTierPalette(
                accent = if (isDark) Color(0xFF34D399) else Color(0xFF047857),
                border = if (isDark) Color(0xFF10B981) else Color(0xFF059669),
                container = Color(0xFF10B981).copy(alpha = if (isDark) 0.18f else 0.12f),
            )
            RankTier.B -> RankTierPalette(
                accent = if (isDark) Color(0xFF60A5FA) else Color(0xFF1D4ED8),
                border = if (isDark) Color(0xFF3B82F6) else Color(0xFF2563EB),
                container = Color(0xFF3B82F6).copy(alpha = if (isDark) 0.18f else 0.12f),
            )
            RankTier.A -> RankTierPalette(
                accent = if (isDark) Color(0xFFA78BFA) else Color(0xFF6D28D9),
                border = if (isDark) Color(0xFF8B5CF6) else Color(0xFF7C3AED),
                container = Color(0xFF8B5CF6).copy(alpha = if (isDark) 0.18f else 0.12f),
            )
            RankTier.S -> RankTierPalette(
                accent = if (isDark) Color(0xFFFACC15) else Color(0xFFA16207),
                border = if (isDark) Color(0xFFEAB308) else Color(0xFFCA8A04),
                container = Color(0xFFEAB308).copy(alpha = if (isDark) 0.18f else 0.14f),
            )
            RankTier.SS -> RankTierPalette(
                accent = if (isDark) Color(0xFFF87171) else Color(0xFFB91C1C),
                border = if (isDark) Color(0xFFEF4444) else Color(0xFFDC2626),
                container = Color(0xFFEF4444).copy(alpha = if (isDark) 0.18f else 0.12f),
            )
            RankTier.SSS -> RankTierPalette(
                accent = if (isDark) Color(0xFFE879F9) else Color(0xFF9333EA),
                border = if (isDark) Color(0xFFD946EF) else Color(0xFFA855F7),
                container = Color(0xFFA855F7).copy(alpha = if (isDark) 0.20f else 0.12f),
            )
            RankTier.EX -> RankTierPalette(
                accent = if (isDark) Color(0xFFE2E8F0) else Color(0xFF1E293B),
                border = if (isDark) Color(0xFFCBD5E1) else Color(0xFF334155),
                container = Color(0xFF64748B).copy(alpha = if (isDark) 0.24f else 0.14f),
            )
        }
    }
}

@Composable
internal fun RankCrest(
    tier: RankTier,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    fontSize: TextUnit = 16.sp,
) {
    val palette = rememberRankTierPalette(tier)
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier
            .height(size)
            .widthIn(min = size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = tier.code,
            color = palette.accent,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Serif,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(2.dp)
                .background(palette.accent),
        )
    }
}

@Composable
internal fun RankPeriodPill(
    badgeText: String,
    tier: RankTier,
    modifier: Modifier = Modifier,
) {
    val palette = rememberRankTierPalette(tier)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(palette.accent),
            )
            Text(
                text = badgeText,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
internal fun OtakuRankSummaryCard(
    rankProgress: RankProgress,
    onViewAllRanks: () -> Unit,
    modifier: Modifier = Modifier,
    readerStyle: ReaderStyleResult? = null,
) {
    val palette = rememberRankTierPalette(rankProgress.tier)
    val numberFormat = remember { NumberFormat.getIntegerInstance() }
    val chaptersFormatted = remember(rankProgress.chaptersRead) {
        numberFormat.format(rankProgress.chaptersRead)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(KMR.strings.otaku_rank_header),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = rankProgress.periodLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                RankCrest(
                    tier = rankProgress.tier,
                    size = 52.dp,
                    fontSize = 20.sp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = rankProgress.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = pluralStringResource(
                            KMR.plurals.otaku_rank_chapters_recorded,
                            rankProgress.chaptersRead,
                            chaptersFormatted,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val next = rankProgress.nextTier
            if (next != null) {
                val nextMinFormatted = remember(next.minChapters) { numberFormat.format(next.minChapters) }
                val remainingFormatted = remember(rankProgress.chaptersRemaining) {
                    numberFormat.format(rankProgress.chaptersRemaining)
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(KMR.strings.otaku_rank_next, next.tier.code, next.title),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "$chaptersFormatted / $nextMinFormatted",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { rankProgress.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(50)),
                        color = palette.accent,
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                    )
                    Text(
                        text = pluralStringResource(
                            KMR.plurals.otaku_rank_chapters_to_next,
                            rankProgress.chaptersRemaining,
                            remainingFormatted,
                            next.tier.code,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(KMR.strings.otaku_rank_max_reached),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accent,
                        )
                        Text(
                            text = "$chaptersFormatted ch",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { 1f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(50)),
                        color = palette.accent,
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            if (readerStyle != null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                            Text(
                                text = readerStyle.badgeLabel
                                    .lowercase(Locale.ENGLISH)
                                    .replaceFirstChar { it.uppercase(Locale.ENGLISH) },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = readerStyle.statsLine,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Text(
                        text = readerStyle.tagline,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Text(
                    text = stringResource(KMR.strings.reader_style_min_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(KMR.strings.otaku_rank_history_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onViewAllRanks,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                ) {
                    Text(
                        text = "${stringResource(KMR.strings.otaku_rank_view_all)} →",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
internal fun OtakuRankLadderDialog(
    initialRangeMode: RecapRangeMode,
    activeRankProgress: RankProgress,
    onDismissRequest: () -> Unit,
) {
    var selectedRange by remember(initialRangeMode) { mutableStateOf(initialRangeMode) }
    val ladder = remember(selectedRange) { RankLadder.tiersFor(selectedRange) }
    val numberFormat = remember { NumberFormat.getIntegerInstance() }

    Dialog(onDismissRequest = onDismissRequest) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(
                                if (selectedRange == RecapRangeMode.YEAR) {
                                    KMR.strings.otaku_rank_annual_title
                                } else {
                                    KMR.strings.otaku_rank_monthly_title
                                },
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(KMR.strings.otaku_rank_ladder_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        modifier = Modifier
                            .wrapContentWidth()
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                RoundedCornerShape(50),
                            )
                            .padding(2.dp),
                    ) {
                        listOf(RecapRangeMode.MONTH to "M", RecapRangeMode.YEAR to "Y").forEach { (mode, label) ->
                            val selected = selectedRange == mode
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                    .clickable { selectedRange = mode }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ladder.forEach { spec ->
                        val isCurrent = selectedRange == activeRankProgress.rangeMode &&
                            spec.tier == activeRankProgress.tier
                        val palette = rememberRankTierPalette(spec.tier)
                        val minFormatted = remember(spec.minChapters) { numberFormat.format(spec.minChapters) }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            border = BorderStroke(
                                if (isCurrent) 1.5.dp else 1.dp,
                                if (isCurrent) palette.border else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                RankCrest(
                                    tier = spec.tier,
                                    size = 32.dp,
                                    fontSize = 11.sp,
                                )
                                Text(
                                    text = if (isCurrent) {
                                        "${spec.title} · ${stringResource(KMR.strings.otaku_rank_current_badge)}"
                                    } else {
                                        spec.title
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = stringResource(KMR.strings.otaku_rank_threshold_plus, minFormatted),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(KMR.strings.otaku_rank_ladder_footnote),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(onClick = onDismissRequest) {
                        Text(stringResource(MR.strings.action_close))
                    }
                }
            }
        }
    }
}
// KMK <--
