// KMK -->
package eu.kanade.presentation.more.profile

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.LocalDate

class RankLadderTest {

    private val decDate = LocalDate.of(2026, 12, 23)

    @Test
    fun `monthly rank boundaries evaluate every threshold and threshold minus one accurately`() {
        val expectedBoundaries = listOf(
            0 to (RankTier.UNRANKED to "Unranked"),
            1 to (RankTier.E to "Adventurer"),
            9 to (RankTier.E to "Adventurer"),
            10 to (RankTier.D to "Explorer"),
            24 to (RankTier.D to "Explorer"),
            25 to (RankTier.C to "Enthusiast"),
            49 to (RankTier.C to "Enthusiast"),
            50 to (RankTier.B to "Dedicated Reader"),
            99 to (RankTier.B to "Dedicated Reader"),
            100 to (RankTier.A to "Elite Reader"),
            199 to (RankTier.A to "Elite Reader"),
            200 to (RankTier.S to "Otaku"),
            349 to (RankTier.S to "Otaku"),
            350 to (RankTier.SS to "High Otaku"),
            499 to (RankTier.SS to "High Otaku"),
            500 to (RankTier.SSS to "Legendary Otaku"),
            749 to (RankTier.SSS to "Legendary Otaku"),
            750 to (RankTier.EX to "Beyond the Pages"),
            1_200 to (RankTier.EX to "Beyond the Pages"),
        )

        expectedBoundaries.forEach { (chapters, expected) ->
            val result = RankLadder.evaluate(RecapRangeMode.MONTH, chapters, decDate)
            result.tier shouldBe expected.first
            result.title shouldBe expected.second
        }
    }

    @Test
    fun `annual rank boundaries evaluate every threshold and threshold minus one accurately`() {
        val expectedBoundaries = listOf(
            0 to (RankTier.UNRANKED to "Unranked"),
            1 to (RankTier.E to "New Adventurer"),
            99 to (RankTier.E to "New Adventurer"),
            100 to (RankTier.D to "Page Seeker"),
            249 to (RankTier.D to "Page Seeker"),
            250 to (RankTier.C to "Story Explorer"),
            499 to (RankTier.C to "Story Explorer"),
            500 to (RankTier.B to "Seasoned Reader"),
            999 to (RankTier.B to "Seasoned Reader"),
            1_000 to (RankTier.A to "Elite Collector"),
            1_999 to (RankTier.A to "Elite Collector"),
            2_000 to (RankTier.S to "Otaku"),
            3_499 to (RankTier.S to "Otaku"),
            3_500 to (RankTier.SS to "Grand Otaku"),
            4_999 to (RankTier.SS to "Grand Otaku"),
            5_000 to (RankTier.SSS to "Otaku Sovereign"),
            7_499 to (RankTier.SSS to "Otaku Sovereign"),
            7_500 to (RankTier.EX to "Eternal Reader"),
            12_000 to (RankTier.EX to "Eternal Reader"),
        )

        expectedBoundaries.forEach { (chapters, expected) ->
            val result = RankLadder.evaluate(RecapRangeMode.YEAR, chapters, decDate)
            result.tier shouldBe expected.first
            result.title shouldBe expected.second
        }
    }

    @Test
    fun `same chapter count produces independent monthly and annual ranks and next-tier progress`() {
        val month = RankLadder.evaluate(RecapRangeMode.MONTH, 275, decDate)
        month.tier shouldBe RankTier.S
        month.nextTier?.tier shouldBe RankTier.SS
        month.chaptersRemaining shouldBe 75
        month.progressFraction shouldBe 0.5f
        month.shortPeriodBadge shouldBe "DEC 2026"
        month.idBadgeText shouldBe "S · DEC 2026"

        val year = RankLadder.evaluate(RecapRangeMode.YEAR, 275, decDate)
        year.tier shouldBe RankTier.C
        year.title shouldBe "Story Explorer"
        year.nextTier?.tier shouldBe RankTier.B
        year.chaptersRemaining shouldBe 225
        year.progressFraction shouldBe 0.1f
        year.shortPeriodBadge shouldBe "2026"
        year.idBadgeText shouldBe "C · 2026"

        val maxMonth = RankLadder.evaluate(RecapRangeMode.MONTH, 900, decDate)
        maxMonth.tier shouldBe RankTier.EX
        maxMonth.nextTier shouldBe null
        maxMonth.chaptersRemaining shouldBe 0
        maxMonth.progressFraction shouldBe 1f
    }

    @Test
    fun `negative or zero chapters stay unranked toward E-rank without overflowing`() {
        val zero = RankLadder.evaluate(RecapRangeMode.MONTH, 0, decDate)
        zero.tier shouldBe RankTier.UNRANKED
        zero.nextTier?.tier shouldBe RankTier.E
        zero.chaptersRemaining shouldBe 1
        zero.progressFraction shouldBe 0f

        val negative = RankLadder.evaluate(RecapRangeMode.YEAR, -5, decDate)
        negative.tier shouldBe RankTier.UNRANKED
        negative.chaptersRead shouldBe 0
        negative.nextTier?.tier shouldBe RankTier.E
        negative.chaptersRemaining shouldBe 1
        negative.progressFraction shouldBe 0f
    }
}
// KMK <--
