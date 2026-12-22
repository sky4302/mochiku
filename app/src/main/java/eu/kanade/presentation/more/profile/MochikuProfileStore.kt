package eu.kanade.presentation.more.profile

// KMK -->
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import tachiyomi.core.common.preference.PreferenceStore
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

data class ReaderProfile(
    val username: String,
    val photoPath: String?,
    val cardNumber: String,
    val joinedDate: String,
) {
    fun edit() = ProfileDraft(username, photoPath)
}

data class ProfileDraft internal constructor(
    val username: String,
    val photo: String?,
    internal val photoChanged: Boolean = false,
) {
    fun rename(name: String) = copy(username = name)
    fun setPhoto(source: String?) = copy(photo = source, photoChanged = true)
}

interface ProfilePhotos {
    fun exists(path: String): Boolean
    suspend fun copy(source: String): String?
    fun delete(path: String)
}

class MochikuProfileStore(
    preferences: PreferenceStore,
    clock: Clock,
    private val photos: ProfilePhotos,
) {
    private val name = preferences.getString("username")
    private val photo = preferences.getString("photo_path")
    private val number = preferences.getString("card_number")
    private val joined = preferences.getString("joined_date")
    private val edits = Mutex()
    private val current = MutableStateFlow(
        ReaderProfile(
            username = name.get().ifBlank { "Sky" },
            photoPath = photo.get().takeIf { it.isNotBlank() && photos.exists(it) },
            cardNumber = number.get().ifBlank {
                Random.nextLong(10_000_000_000L, 100_000_000_000L).toString().also(number::set)
            },
            joinedDate = joined.get().ifBlank {
                LocalDate.now(clock).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)).also(joined::set)
            },
        ),
    )
    val profile = current.asStateFlow()

    suspend fun save(draft: ProfileDraft): Boolean = edits.withLock {
        val old = current.value
        val path = when {
            !draft.photoChanged -> old.photoPath
            draft.photo == null -> null
            else -> try {
                photos.copy(draft.photo) ?: return false
            } catch (_: IOException) {
                return false
            } catch (_: SecurityException) {
                return false
            }
        }
        val updated = old.copy(username = draft.username.trim().ifBlank { "Sky" }, photoPath = path)
        name.set(updated.username)
        if (path == null) photo.delete() else photo.set(path)
        current.value = updated
        if (old.photoPath != null && old.photoPath != path) photos.delete(old.photoPath)
        true
    }
}

internal class AndroidProfilePhotos(private val context: Context) : ProfilePhotos {
    override fun exists(path: String) = File(path).isFile

    override suspend fun copy(source: String): String? = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(Uri.parse(source)) ?: return@withContext null
        input.use {
            val file = File.createTempFile("mochiku_avatar_", ".jpg", context.filesDir)
            var complete = false
            try {
                val size = file.outputStream().use { output -> input.copyTo(output) }
                complete = size > 0 && canDecode(file)
                file.absolutePath.takeIf { complete }
            } finally {
                if (!complete) file.delete()
            }
        }
    }

    private fun canDecode(file: File): Boolean {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return false
        options.inJustDecodeBounds = false
        options.inSampleSize = (maxOf(options.outWidth, options.outHeight) / 128).coerceAtLeast(1)
        val image = BitmapFactory.decodeFile(file.path, options) ?: return false
        image.recycle()
        return true
    }

    override fun delete(path: String) {
        val file = File(path)
        if (file.parentFile == context.filesDir && file.name.startsWith("mochiku_avatar_")) file.delete()
    }
}
// KMK <--
