package eu.kanade.presentation.components

// KMK -->
import eu.kanade.domain.ui.AppThemeController
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.ThemeMode
import eu.kanade.presentation.more.stats.components.GridAspectRatio
import eu.kanade.presentation.more.stats.components.PAGE_READER_ID
import eu.kanade.presentation.more.stats.components.gridExportSnapshot
import eu.kanade.presentation.more.stats.components.recapExportSnapshot
import eu.kanade.presentation.reader.print.PanelArtwork
import eu.kanade.presentation.reader.print.PanelPrintRatio
import eu.kanade.presentation.reader.print.printExportSnapshot
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import java.time.LocalTime
// KMK <--

// KMK -->
class ExportSessionTest {

    private class Gallery : ExportOutput<String> {
        var full = false
        val pictures = mutableMapOf<String, String>()
        val shares = mutableMapOf<String, String>()

        override suspend fun save(image: String, folder: String, name: String) {
            check(!full) { "No space" }
            pictures["$folder/$name"] = image
        }

        override suspend fun share(image: String, name: String) {
            shares[name] = image
        }
    }

    @Test
    fun `an export keeps its original appearance until delivery or permission denial`() = runTest {
        val ui = UiPreferences(InMemoryPreferenceStore())
        val mode = ui.themeMode().apply { set(ThemeMode.SCHEDULED) }
        var time = LocalTime.NOON
        var applied = ThemeMode.SYSTEM
        val controller = AppThemeController(mode, ui.lightHours(), { time }) { applied = it }
        controller.refresh()
        val gallery = Gallery()
        val preview = gridExportSnapshot("Favorites", GridAspectRatio.SQUARE_1_1)
        val permission = CompletableDeferred<Boolean>()
        val session = ExportSession(
            scope = this,
            preview = { preview },
            requestWriteAccess = { permission.await() },
            capture = {
                time = LocalTime.of(19, 0)
                controller.refresh()
                applied.name
            },
            output = gallery,
            deferThemeChanges = controller::deferScheduledChanges,
        )

        session.share()
        testScheduler.advanceUntilIdle()
        gallery.shares.values.single() shouldBe "LIGHT"
        applied shouldBe ThemeMode.DARK

        session.save()
        time = LocalTime.of(7, 0)
        controller.refresh()
        applied shouldBe ThemeMode.DARK
        permission.complete(false)
        testScheduler.advanceUntilIdle()
        applied shouldBe ThemeMode.LIGHT
        gallery.pictures.isEmpty() shouldBe true
    }

    @Test
    fun `save delivers the selected preview and its dimensions under the same name`() = runTest {
        val gallery = Gallery()
        val preview = gridExportSnapshot("Favorites", GridAspectRatio.FEED_4_5)
        val session = ExportSession(
            scope = this,
            preview = { preview },
            requestWriteAccess = { true },
            capture = { "favorites " + it.size.width + "x" + it.size.height },
            output = gallery,
            now = { 42L },
        )

        session.save()
        testScheduler.advanceUntilIdle()

        gallery.pictures shouldBe mapOf("Grids/mochiku-3x3-favorites-42" to "favorites 1440x1800")
        session.enabled shouldBe true
    }

    @Test
    fun `pending save blocks duplicate actions and denial leaves Share available without permission`() = runTest {
        val grant = CompletableDeferred<Boolean>()
        val gallery = Gallery()
        val preview = gridExportSnapshot("My top 9 manga!", GridAspectRatio.SQUARE_1_1)
        val session = ExportSession(
            scope = this,
            preview = { preview },
            requestWriteAccess = { grant.await() },
            capture = { "grid" },
            output = gallery,
            now = { 12345L },
        )

        session.save()
        session.save()
        session.share()
        session.active shouldBe ExportAction.Save
        session.enabled shouldBe false
        grant.complete(false)
        testScheduler.advanceUntilIdle()

        gallery.pictures.isEmpty() shouldBe true
        gallery.shares.isEmpty() shouldBe true
        session.share()
        testScheduler.advanceUntilIdle()
        gallery.shares shouldBe mapOf("mochiku-3x3-my-top-9-manga-12345" to "grid")
    }

    @Test
    fun `a changed or unavailable preview cannot complete a pending save`() = runTest {
        val grant = CompletableDeferred<Boolean>()
        val gallery = Gallery()
        var preview: ExportSnapshot? = null
        val session = ExportSession(
            scope = this,
            preview = { preview },
            requestWriteAccess = { grant.await() },
            capture = { "current art" },
            output = gallery,
            now = { 55L },
        )

        session.enabled shouldBe false
        session.share()
        preview = gridExportSnapshot("first", GridAspectRatio.FEED_4_5)
        session.save()
        preview = gridExportSnapshot("漫画ベスト９", GridAspectRatio.STORY_9_16)
        grant.complete(true)
        testScheduler.advanceUntilIdle()
        gallery.pictures.isEmpty() shouldBe true
        gallery.shares.isEmpty() shouldBe true

        session.save()
        testScheduler.advanceUntilIdle()
        gallery.pictures shouldBe mapOf("Grids/mochiku-3x3-55" to "current art")
    }

    @Test
    fun `Reader ID requires its avatar unless masked and a privacy change discards an in-flight capture`() = runTest {
        val gallery = Gallery()
        var frame = CompletableDeferred<String>()
        var preview = recapExportSnapshot(PAGE_READER_ID, hideDetails = false, imageReady = false)
        val session = ExportSession(
            scope = this,
            preview = { preview },
            requestWriteAccess = { true },
            capture = { frame.await() + " " + it.size.width + "x" + it.size.height },
            output = gallery,
            now = { 99L },
        )
        session.enabled shouldBe false
        preview = recapExportSnapshot(PAGE_READER_ID, hideDetails = false, imageReady = true)
        session.share()
        preview = recapExportSnapshot(PAGE_READER_ID, hideDetails = true, imageReady = false)
        frame.complete("visible")
        testScheduler.advanceUntilIdle()
        gallery.shares.isEmpty() shouldBe true
        session.enabled shouldBe true
        frame = CompletableDeferred("masked")
        session.share()
        session.save()
        testScheduler.advanceUntilIdle()
        gallery.shares shouldBe mapOf("recap-99" to "masked 1080x1920")
        gallery.pictures shouldBe mapOf("Recaps/mochiku-recap-99" to "masked 1080x1920")
    }

    @Test
    fun `Print restores artwork after cancellation and retries with the selected privacy and size`() = runTest {
        val artwork = PanelArtwork<String>()
        artwork.preview = "draft"
        val gallery = Gallery()
        var preview = printExportSnapshot("Witch Hat Atelier", "P. 14-15", true, PanelPrintRatio.FEED_4_5)
        var frame = CompletableDeferred<Unit>()
        val session = ExportSession(
            scope = this,
            preview = { preview },
            requestWriteAccess = { true },
            capture = { target ->
                artwork.capture("full") {
                    frame.await()
                    artwork.displayed + " " + target.size.width + "x" + target.size.height
                }
            },
            output = gallery,
            now = { 1000L },
        )

        session.save()
        artwork.displayed shouldBe "full"
        artwork.preview = "new preview"
        frame.cancel()
        testScheduler.advanceUntilIdle()
        session.active shouldBe null
        artwork.displayed shouldBe "new preview"
        gallery.pictures.isEmpty() shouldBe true

        frame = CompletableDeferred(Unit)
        session.save()
        preview = printExportSnapshot("Witch Hat Atelier", "P. 14", false, PanelPrintRatio.SQUARE_1_1)
        session.share()
        testScheduler.advanceUntilIdle()
        artwork.displayed shouldBe "new preview"
        gallery.pictures shouldBe mapOf("Prints/mochiku-print-witch-hat-atelier-1000" to "full 1440x1800")
        gallery.shares shouldBe mapOf("mochiku-print-witch-hat-atelier-p-14-1000" to "full 1440x1440")
    }

    @Test
    fun `a draw timeout reports failure and releases the studio for retry`() = runTest {
        var stalled = true
        val gallery = Gallery()
        val failures = mutableListOf<Exception>()
        val preview = printExportSnapshot("とんがり帽子のアトリエ", "P. 1", true, PanelPrintRatio.STORY_9_16)
        val session = ExportSession(
            scope = this,
            preview = { preview },
            requestWriteAccess = { true },
            capture = { target ->
                if (stalled) withTimeout(5_000L) { awaitCancellation() }
                "print " + target.size.width + "x" + target.size.height
            },
            output = gallery,
            now = { 55L },
            onFailure = { failures.add(it) },
        )

        session.save()
        testScheduler.advanceUntilIdle()
        failures.single()::class shouldBe TimeoutCancellationException::class
        gallery.pictures.isEmpty() shouldBe true
        session.enabled shouldBe true
        stalled = false
        session.save()
        testScheduler.advanceUntilIdle()
        gallery.pictures shouldBe mapOf("Prints/mochiku-print-55" to "print 1440x2560")
    }

    @Test
    fun `capture and destination failures can be retried without a partial result`() = runTest {
        val gallery = Gallery()
        val failures = mutableListOf<String?>()
        val preview = gridExportSnapshot("   ", GridAspectRatio.SQUARE_1_1)
        var loaded = false
        val session = ExportSession(
            scope = this,
            preview = { preview },
            requestWriteAccess = { true },
            capture = {
                check(loaded) { "Missing artwork" }
                "cover"
            },
            output = gallery,
            now = { 99L },
            onFailure = { failures.add(it.message) },
        )

        session.save()
        testScheduler.advanceUntilIdle()
        failures shouldBe listOf("Missing artwork")
        session.enabled shouldBe true
        loaded = true
        gallery.full = true
        session.save()
        testScheduler.advanceUntilIdle()
        failures shouldBe listOf("Missing artwork", "No space")
        gallery.pictures.isEmpty() shouldBe true

        gallery.full = false
        session.save()
        testScheduler.advanceUntilIdle()
        gallery.pictures shouldBe mapOf("Grids/mochiku-3x3-99" to "cover")
    }

    @Test
    fun `cancellation during a non-suspending capture prevents publication`() = runTest {
        val gallery = Gallery()
        val preview = gridExportSnapshot("Favorites", GridAspectRatio.SQUARE_1_1)
        val session = ExportSession(
            scope = this,
            preview = { preview },
            requestWriteAccess = { true },
            capture = {
                currentCoroutineContext().cancel()
                "captured after dismissal"
            },
            output = gallery,
        )
        session.save()
        testScheduler.advanceUntilIdle()
        gallery.pictures.isEmpty() shouldBe true
        session.active shouldBe null
    }

    @Test
    fun `a replacement cover must settle even when an obsolete request finishes late`() = runTest {
        val gallery = Gallery()
        val preview = gridExportSnapshot("Favorites", GridAspectRatio.SQUARE_1_1)
        val covers = ExportCovers()
        val session = ExportSession(
            scope = this,
            preview = { covers.readyPreview(preview) },
            requestWriteAccess = { true },
            capture = { "settled grid" },
            output = gallery,
            now = { 88L },
        )
        val first = covers.loading()
        val second = covers.loading()
        session.enabled shouldBe false
        session.save()
        first()
        val replacement = covers.loading()
        second()
        first()
        session.share()
        session.enabled shouldBe false
        gallery.pictures.isEmpty() shouldBe true
        gallery.shares.isEmpty() shouldBe true

        replacement()
        session.save()
        testScheduler.advanceUntilIdle()
        gallery.pictures shouldBe mapOf("Grids/mochiku-3x3-favorites-88" to "settled grid")
    }
}
// KMK <--
