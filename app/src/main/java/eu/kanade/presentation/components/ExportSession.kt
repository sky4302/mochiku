package eu.kanade.presentation.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// KMK -->
internal enum class ExportAction { Save, Share }

// Identity ties a capture to a single revision of the editor, even when filenames match.
internal class ExportSnapshot(
    val size: IntSize,
    val folder: String,
    val prefix: String,
    val sharePrefix: String = prefix,
)

internal interface ExportOutput<T> {
    suspend fun save(image: T, folder: String, name: String)
    suspend fun share(image: T, name: String)
}

internal class ExportSession<T>(
    private val scope: CoroutineScope,
    private val preview: () -> ExportSnapshot?,
    private val requestWriteAccess: suspend () -> Boolean,
    private val capture: suspend (ExportSnapshot) -> T,
    private val output: ExportOutput<T>,
    private val now: () -> Long = System::currentTimeMillis,
    private val deferThemeChanges: () -> AutoCloseable? = { null },
    private val onFailure: (Exception) -> Unit = { throw it },
) {
    var active by mutableStateOf<ExportAction?>(null)
        private set

    val enabled: Boolean
        get() = active == null && preview() != null && scope.isActive

    fun save() = start(ExportAction.Save)

    fun share() = start(ExportAction.Share)

    // UI callbacks run on the composition thread. Claim the action before the first suspension.
    private fun start(action: ExportAction) {
        if (active != null || !scope.isActive) return
        val snapshot = preview() ?: return
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val themeHold = deferThemeChanges()
            active = action
            try {
                if (action == ExportAction.Save && !requestWriteAccess()) return@launch
                if (preview() !== snapshot) return@launch
                val image = capture(snapshot)
                ensureActive()
                if (preview() !== snapshot) return@launch
                val timestamp = now()
                when (action) {
                    ExportAction.Save -> output.save(image, snapshot.folder, "${snapshot.prefix}-$timestamp")
                    ExportAction.Share -> output.share(image, "${snapshot.sharePrefix}-$timestamp")
                }
            } catch (e: TimeoutCancellationException) {
                ensureActive()
                onFailure(e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onFailure(e)
            } finally {
                active = null
                themeHold?.close()
            }
        }
    }
}

private val unsafeFilenameChars = Regex("[^a-z0-9]+")

internal fun exportSlug(text: String, limit: Int): String =
    text.lowercase().replace(unsafeFilenameChars, "-").trim('-').take(limit).trimEnd('-')
// KMK <--
