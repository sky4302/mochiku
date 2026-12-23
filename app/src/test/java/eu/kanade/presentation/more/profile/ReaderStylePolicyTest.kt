// KMK -->
package eu.kanade.presentation.more.profile

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.history.model.MonthlyHistoryEntry
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime

class ReaderStylePolicyTest {

    private val utc = ZoneOffset.UTC
    private val dec23 = LocalDate.of(2026, 12, 23)

    @Test
    fun `fewer than 5 chapters returns null style`() {
        val entries = (1..4).map { idx -> entry(idx.toLong(), "Series $idx", 2026, 12, 10) }
        ReaderStylePolicy.evaluate(entries, RecapRangeMode.MONTH, dec23, utc) shouldBe null
    }

    @Test
    fun `weekend warrior wins when 60 percent or more land on weekend days`() {
        // 2026-12-05 (Sat), 2026-12-06 (Sun), 2026-12-12 (Sat), 2026-12-13 (Sun) -> 8 weekend, 2 weekday
        val entries = listOf(
            entry(1, "A", 2026, 12, 5),
            entry(1, "A", 2026, 12, 5),
            entry(1, "A", 2026, 12, 6),
            entry(2, "B", 2026, 12, 6),
            entry(2, "B", 2026, 12, 12),
            entry(2, "B", 2026, 12, 12),
            entry(3, "C", 2026, 12, 13),
            entry(3, "C", 2026, 12, 13),
            entry(4, "D", 2026, 12, 8),
            entry(4, "D", 2026, 12, 9),
        )
        val result = ReaderStylePolicy.evaluate(entries, RecapRangeMode.MONTH, dec23, utc)!!
        result.style shouldBe ReaderStyle.WEEKEND_WARRIOR
        result.badgeLabel shouldBe "WEEKEND WARRIOR"
        result.weekendSharePct shouldBe 80
        result.activeDays shouldBe 6
    }

    @Test
    fun `binge sprinter classifies heavy single weekday spike`() {
        // 20 chapters on Tue Dec 8 + 5 on Wed Dec 9 + 5 on Thu Dec 10 (total 30, peak day 67%, 0% weekend)
        val entries = List(20) { entry(1, "A", 2026, 12, 8) } +
            List(5) { entry(2, "B", 2026, 12, 9) } +
            List(5) { entry(3, "C", 2026, 12, 10) }

        val result = ReaderStylePolicy.evaluate(entries, RecapRangeMode.MONTH, dec23, utc)!!
        result.style shouldBe ReaderStyle.BINGE_SPRINTER
        result.badgeLabel shouldBe "BINGE SPRINTER"
    }

    @Test
    fun `daily devotee classifies consistent reading across half or more of elapsed days`() {
        // 14 distinct weekdays in Dec 1..23 (skipping weekends), 1 ch each -> 14 / 23 >= 50%
        val weekdays = listOf(1, 2, 3, 4, 7, 8, 9, 10, 11, 14, 15, 16, 17, 18)
        val entries = weekdays.mapIndexed { idx, day -> entry(idx.toLong(), "S$idx", 2026, 12, day) }

        val result = ReaderStylePolicy.evaluate(entries, RecapRangeMode.MONTH, dec23, utc)!!
        result.style shouldBe ReaderStyle.DAILY_DEVOTEE
        result.activeDays shouldBe 14
    }

    @Test
    fun `explorer classifies broad series sampling without single dominant title`() {
        // 10 distinct series across 5 weekdays (not weekend, not binge spike, < 12 active days)
        val days = listOf(1, 2, 3, 8, 9)
        val entries = (1..10).map { idx -> entry(idx.toLong(), "Series $idx", 2026, 12, days[idx % days.size]) }

        val result = ReaderStylePolicy.evaluate(entries, RecapRangeMode.MONTH, dec23, utc)!!
        result.style shouldBe ReaderStyle.EXPLORER
        result.distinctSeries shouldBe 10
    }

    @Test
    fun `loyalist classifies heavy focus on one series`() {
        // 12 chapters: 9 on Series 1 (75%) across 4 weekdays, 3 across others
        val entries = listOf(
            entry(1, "Fav", 2026, 12, 1),
            entry(1, "Fav", 2026, 12, 1),
            entry(1, "Fav", 2026, 12, 2),
            entry(1, "Fav", 2026, 12, 2),
            entry(1, "Fav", 2026, 12, 3),
            entry(1, "Fav", 2026, 12, 3),
            entry(1, "Fav", 2026, 12, 4),
            entry(1, "Fav", 2026, 12, 4),
            entry(1, "Fav", 2026, 12, 4),
            entry(2, "Other A", 2026, 12, 8),
            entry(3, "Other B", 2026, 12, 9),
            entry(4, "Other C", 2026, 12, 10),
        )
        val result = ReaderStylePolicy.evaluate(entries, RecapRangeMode.MONTH, dec23, utc)!!
        result.style shouldBe ReaderStyle.LOYALIST
        result.badgeLabel shouldBe "THE LOYALIST"
    }

    @Test
    fun `balanced reader is fallback for varied weekday habit below other thresholds`() {
        val entries = listOf(
            entry(1, "A", 2026, 12, 1),
            entry(1, "A", 2026, 12, 1),
            entry(2, "B", 2026, 12, 2),
            entry(2, "B", 2026, 12, 2),
            entry(3, "C", 2026, 12, 3),
            entry(3, "C", 2026, 12, 3),
            entry(4, "D", 2026, 12, 8),
            entry(5, "E", 2026, 12, 9),
        )
        val result = ReaderStylePolicy.evaluate(entries, RecapRangeMode.MONTH, dec23, utc)!!
        result.style shouldBe ReaderStyle.BALANCED_READER
    }

    private fun entry(
        mangaId: Long,
        title: String,
        year: Int,
        month: Int,
        day: Int,
    ): MonthlyHistoryEntry {
        val ms = ZonedDateTime.of(year, month, day, 14, 0, 0, 0, utc).toInstant().toEpochMilli()
        return MonthlyHistoryEntry(
            mangaId = mangaId,
            title = title,
            author = null,
            artist = null,
            thumbnailUrl = null,
            sourceId = 1L,
            isFavorite = true,
            coverLastModified = 0L,
            readAtMs = ms,
            readDurationMs = 60_000L,
        )
    }
}
// KMK <--
