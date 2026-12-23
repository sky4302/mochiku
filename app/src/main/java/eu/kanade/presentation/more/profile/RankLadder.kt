// KMK -->
package eu.kanade.presentation.more.profile

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Ordered Otaku Rank tiers from Unranked up to EX. */
enum class RankTier(val code: String) {
    UNRANKED("—"),
    E("E"),
    D("D"),
    C("C"),
    B("B"),
    A("A"),
    S("S"),
    SS("SS"),
    SSS("SSS"),
    EX("EX"),
    ;

    val isUnranked: Boolean
        get() = this == UNRANKED

    val shortLabel: String
        get() = if (isUnranked) "UNRANKED" else "$code-RANK"
}

/** Minimum chapter threshold and period-specific title for one tier on a [RankLadder]. */
data class RankTierSpec(
    val tier: RankTier,
    val minChapters: Int,
    val title: String,
)

/** Immutable rank evaluation for a single recap snapshot and share projection. */
data class RankProgress(
    val rangeMode: RecapRangeMode,
    val tier: RankTier,
    val title: String,
    val chaptersRead: Int,
    val currentTierMin: Int,
    val nextTier: RankTierSpec?,
    val chaptersRemaining: Int,
    val progressFraction: Float,
    val periodLabel: String,
    val shortPeriodBadge: String,
    val ladder: ImmutableList<RankTierSpec>,
) {
    val shortRankLabel: String
        get() = tier.shortLabel

    val rankLabel: String
        get() = if (tier.isUnranked) "UNRANKED" else "${tier.code}-RANK · ${title.uppercase(Locale.ENGLISH)}"

    val idBadgeText: String
        get() = "${tier.code} · $shortPeriodBadge"
}

/** Pure monthly and annual chapter-only Otaku Rank thresholds. */
object RankLadder {

    val monthlyTiers: ImmutableList<RankTierSpec> = persistentListOf(
        RankTierSpec(RankTier.EX, 750, "Beyond the Pages"),
        RankTierSpec(RankTier.SSS, 500, "Legendary Otaku"),
        RankTierSpec(RankTier.SS, 350, "High Otaku"),
        RankTierSpec(RankTier.S, 200, "Otaku"),
        RankTierSpec(RankTier.A, 100, "Elite Reader"),
        RankTierSpec(RankTier.B, 50, "Dedicated Reader"),
        RankTierSpec(RankTier.C, 25, "Enthusiast"),
        RankTierSpec(RankTier.D, 10, "Explorer"),
        RankTierSpec(RankTier.E, 1, "Adventurer"),
    )

    val annualTiers: ImmutableList<RankTierSpec> = persistentListOf(
        RankTierSpec(RankTier.EX, 7_500, "Eternal Reader"),
        RankTierSpec(RankTier.SSS, 5_000, "Otaku Sovereign"),
        RankTierSpec(RankTier.SS, 3_500, "Grand Otaku"),
        RankTierSpec(RankTier.S, 2_000, "Otaku"),
        RankTierSpec(RankTier.A, 1_000, "Elite Collector"),
        RankTierSpec(RankTier.B, 500, "Seasoned Reader"),
        RankTierSpec(RankTier.C, 250, "Story Explorer"),
        RankTierSpec(RankTier.D, 100, "Page Seeker"),
        RankTierSpec(RankTier.E, 1, "New Adventurer"),
    )

    fun tiersFor(rangeMode: RecapRangeMode): ImmutableList<RankTierSpec> = when (rangeMode) {
        RecapRangeMode.MONTH -> monthlyTiers
        RecapRangeMode.YEAR -> annualTiers
    }

    fun evaluate(
        rangeMode: RecapRangeMode,
        chaptersRead: Int,
        date: LocalDate = LocalDate.now(),
    ): RankProgress {
        val safeChapters = chaptersRead.coerceAtLeast(0)
        val descending = tiersFor(rangeMode)
        val ascending = descending.asReversed()
        val isYear = rangeMode == RecapRangeMode.YEAR
        val monthFull = date.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        val monthShort = date.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).uppercase(Locale.ENGLISH)
        val periodLabel = if (isYear) "${date.year} Annual" else "$monthFull ${date.year}"
        val shortPeriodBadge = if (isYear) date.year.toString() else "$monthShort ${date.year}"

        var currentIndex = -1
        for (idx in ascending.indices) {
            if (safeChapters >= ascending[idx].minChapters) {
                currentIndex = idx
            }
        }

        if (currentIndex < 0) {
            val firstTier = ascending.first()
            return RankProgress(
                rangeMode = rangeMode,
                tier = RankTier.UNRANKED,
                title = "Unranked",
                chaptersRead = safeChapters,
                currentTierMin = 0,
                nextTier = firstTier,
                chaptersRemaining = (firstTier.minChapters - safeChapters).coerceAtLeast(1),
                progressFraction = 0f,
                periodLabel = periodLabel,
                shortPeriodBadge = shortPeriodBadge,
                ladder = descending,
            )
        }

        val current = ascending[currentIndex]
        val next = ascending.getOrNull(currentIndex + 1)
        val remaining = next?.let { (it.minChapters - safeChapters).coerceAtLeast(0) } ?: 0
        val fraction = if (next == null) {
            1f
        } else {
            val span = (next.minChapters - current.minChapters).coerceAtLeast(1)
            ((safeChapters - current.minChapters).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        }

        return RankProgress(
            rangeMode = rangeMode,
            tier = current.tier,
            title = current.title,
            chaptersRead = safeChapters,
            currentTierMin = current.minChapters,
            nextTier = next,
            chaptersRemaining = remaining,
            progressFraction = fraction,
            periodLabel = periodLabel,
            shortPeriodBadge = shortPeriodBadge,
            ladder = descending,
        )
    }
}
// KMK <--
