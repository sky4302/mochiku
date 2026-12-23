package eu.kanade.presentation.components

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.core.graphics.scale
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import eu.kanade.tachiyomi.data.saver.Image
import eu.kanade.tachiyomi.data.saver.ImageSaver
import eu.kanade.tachiyomi.data.saver.Location
import eu.kanade.tachiyomi.util.storage.getUriCompat
import eu.kanade.tachiyomi.util.system.toShareIntent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import uy.kohesive.injekt.injectLazy
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

// KMK -->
// A successful image callback can precede the last crossfade frame.
internal fun ImageRequest.Builder.forExport(): ImageRequest.Builder = allowHardware(false).crossfade(false)

internal class ExportCovers {
    private val pending = mutableStateMapOf<Any, Unit>()

    // Each visible request owns its completion, including disposal and failed loads.
    fun loading(): () -> Unit {
        val token = Any()
        pending[token] = Unit
        return { pending.remove(token) }
    }

    fun readyPreview(preview: ExportSnapshot?): ExportSnapshot? = preview.takeIf { pending.isEmpty() }
}

internal val LocalExportCovers = staticCompositionLocalOf<ExportCovers?> { null }

@Composable
internal fun ExportCover(
    request: ImageRequest,
    title: String,
    onSuccess: ((AsyncImagePainter.State.Success) -> Unit)? = null,
    error: (@Composable () -> Unit)? = null,
) {
    val covers = LocalExportCovers.current
    var settled by remember(request) { mutableStateOf(false) }
    var isError by remember(request) { mutableStateOf(false) }
    DisposableEffect(covers, request, settled) {
        val finish = if (settled) null else covers?.loading()
        onDispose { finish?.invoke() }
    }
    if (isError && error != null) {
        error()
    } else {
        AsyncImage(
            model = request,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.High,
            modifier = Modifier.fillMaxSize(),
            onLoading = {
                settled = false
                isError = false
            },
            onSuccess = { result ->
                settled = true
                isError = false
                onSuccess?.invoke(result)
            },
            onError = {
                settled = true
                isError = true
            },
        )
    }
}

internal class PendingHighResCapture(
    val snapshot: ExportSnapshot,
    val recorded: CompletableDeferred<Unit> = CompletableDeferred(),
)

internal class HighResExportController(
    val exportLayer: GraphicsLayer,
) {
    var pendingCapture by mutableStateOf<PendingHighResCapture?>(null)
        private set

    suspend fun captureBitmap(snapshot: ExportSnapshot): Bitmap {
        val targetSize = snapshot.size
        val request = PendingHighResCapture(snapshot)
        pendingCapture = request
        try {
            withTimeout(5_000L) { request.recorded.await() }
        } finally {
            if (pendingCapture === request) {
                pendingCapture = null
            }
        }

        val raw = exportLayer.toImageBitmap().asAndroidBitmap()
        return withContext(Dispatchers.Default) {
            val software = checkNotNull(raw.softwareBitmap()) { "Cannot copy export bitmap" }
            if (software.width == targetSize.width && software.height == targetSize.height) {
                software
            } else {
                software.scale(targetSize.width, targetSize.height)
            }
        }
    }
}

@Composable
internal fun rememberHighResExportController(): HighResExportController {
    val exportLayer = rememberGraphicsLayer()
    return remember(exportLayer) { HighResExportController(exportLayer) }
}

internal fun Modifier.recordHighResExport(
    controller: HighResExportController,
    preview: ExportSnapshot?,
): Modifier = drawWithContent {
    this@drawWithContent.drawContent()
    val request = controller.pendingCapture
    if (request != null && !request.recorded.isCompleted) {
        if (request.snapshot !== preview) {
            request.recorded.cancel()
            return@drawWithContent
        }
        // Capture preview bounds BEFORE exportLayer.record mutates drawContext.size to targetSize.
        val targetSize = request.snapshot.size
        val sx = targetSize.width / size.width.coerceAtLeast(1f)
        val sy = targetSize.height / size.height.coerceAtLeast(1f)
        controller.exportLayer.record(size = targetSize) {
            scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                this@drawWithContent.drawContent()
            }
        }
        request.recorded.complete(Unit)
    }
}

internal class AndroidExportOutput(
    private val context: Context,
    private val onSaved: () -> Unit,
) : ExportOutput<Bitmap> {
    private val saver: ImageSaver by injectLazy()

    override suspend fun save(image: Bitmap, folder: String, name: String) {
        withContext(Dispatchers.IO) {
            val png = ByteArrayOutputStream().use { stream ->
                check(image.compress(Bitmap.CompressFormat.PNG, 100, stream))
                stream.toByteArray()
            }
            ensureActive()
            saver.save(
                Image.Page(
                    inputStream = { ByteArrayInputStream(png) },
                    name = name,
                    location = Location.Pictures.create(folder),
                ),
            )
        }
        onSaved()
    }

    override suspend fun share(image: Bitmap, name: String) {
        val uri = withContext(Dispatchers.IO) {
            val shareDir = File(context.cacheDir, "share").apply { mkdirs() }
            val cutoff = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(24)
            shareDir.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < cutoff) file.delete()
            }
            val outFile = File(shareDir, "$name.png")
            try {
                FileOutputStream(outFile).use { stream ->
                    check(image.compress(Bitmap.CompressFormat.PNG, 100, stream))
                }
                outFile.getUriCompat(context)
            } catch (e: Exception) {
                outFile.delete()
                throw e
            }
        }
        context.startActivity(uri.toShareIntent(context, type = "image/png"))
    }
}

internal fun Bitmap.softwareBitmap(): Bitmap? =
    if (config == Bitmap.Config.HARDWARE) copy(Bitmap.Config.ARGB_8888, false) else this

internal fun Bitmap.studioPalette(strength: Float): Pair<Color, Color>? {
    val safeBitmap = softwareBitmap() ?: return null
    val palette = Palette.from(safeBitmap).generate()
    val primary = palette.vibrantSwatch?.rgb ?: palette.dominantSwatch?.rgb ?: return null
    val secondary = palette.mutedSwatch?.rgb
        ?: palette.darkVibrantSwatch?.rgb
        ?: palette.lightMutedSwatch?.rgb
        ?: primary

    fun tint(color: Color) = Color(
        red = (color.red * strength).coerceIn(0.05f, strength),
        green = (color.green * strength).coerceIn(0.05f, strength),
        blue = (color.blue * strength).coerceIn(0.05f, strength),
        alpha = 1f,
    )
    return tint(Color(primary)) to tint(Color(secondary))
}
// KMK <--
