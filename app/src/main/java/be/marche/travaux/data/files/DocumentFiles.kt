package be.marche.travaux.data.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import be.marche.travaux.data.remote.dto.InterventionDocument
import be.marche.travaux.data.repository.Upload
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/** Why a chosen file is not sent. */
sealed interface PickedFile {
    data class Ready(val upload: Upload) : PickedFile
    data object TooLarge : PickedFile
    data object WrongType : PickedFile
    data object Unreadable : PickedFile
}

/**
 * The files of the phone: those chosen to be sent, the photos taken with the camera and the documents
 * downloaded to be opened in another app. All are in the cache, shared through the FileProvider.
 */
@Singleton
class DocumentFiles @Inject constructor(@ApplicationContext private val context: Context) {

    private val authority = "${context.packageName}.files"
    private val downloads get() = File(context.cacheDir, DOWNLOADS)
    private val photos get() = File(context.cacheDir, PHOTOS)

    /**
     * Read in memory: the server accepts up to 7 MB. Photos are made smaller first, and HEIC photos
     * turned into JPEG: see [PhotoShrinker].
     */
    suspend fun read(uri: Uri): PickedFile = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var name: String? = null
            var size: Long? = null
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        name = cursor.getString(0)
                        size = if (cursor.isNull(1)) null else cursor.getLong(1)
                    }
                }
            val type = resolver.getType(uri)
            val isImage = type in PhotoShrinker.IMAGE_TYPES
            val limit = if (isImage) PhotoShrinker.MAX_READ else InterventionDocument.MAX_BYTES
            val fileName = name ?: uri.lastPathSegment ?: "document"
            when {
                // Unknown types are left to the server, which reads the content.
                type != null && type !in InterventionDocument.ACCEPTED_TYPES && !isImage -> PickedFile.WrongType
                (size ?: 0) > limit -> PickedFile.TooLarge
                else -> {
                    val bytes = resolver.openInputStream(uri)?.use { it.readAtMost(limit) }
                    when {
                        bytes == null -> PickedFile.Unreadable
                        bytes.size > limit -> PickedFile.TooLarge
                        PhotoShrinker.shouldShrink(type, bytes.size.toLong()) -> shrunk(fileName, type, bytes)
                        else -> ready(Upload(fileName, type, bytes))
                    }
                }
            }
        }.getOrDefault(PickedFile.Unreadable)
    }

    /** The original is sent when it is smaller, or when it cannot be decoded but the server accepts it. */
    private fun shrunk(name: String, type: String?, bytes: ByteArray): PickedFile {
        val jpeg = PhotoShrinker.shrink(bytes)
        val original = Upload(name, type, bytes)
        val acceptedAsIs = type in InterventionDocument.ACCEPTED_TYPES
        return when {
            jpeg != null && (!acceptedAsIs || jpeg.size < bytes.size) ->
                ready(Upload(PhotoShrinker.jpegName(name), "image/jpeg", jpeg))
            acceptedAsIs -> ready(original)
            else -> PickedFile.Unreadable
        }
    }

    private fun ready(upload: Upload): PickedFile =
        if (upload.bytes.size > InterventionDocument.MAX_BYTES) PickedFile.TooLarge else PickedFile.Ready(upload)

    /** Where the camera app writes the next photo. Older photos are removed. */
    fun newPhoto(): Uri {
        photos.deleteRecursively()
        photos.mkdirs()
        val name = "photo-${LocalDateTime.now().format(PHOTO_NAME)}.jpg"
        return FileProvider.getUriForFile(context, authority, File(photos, name))
    }

    /** The file a downloaded document is written to, emptied of the previous ones. */
    fun downloadTarget(document: InterventionDocument): File {
        downloads.deleteRecursively()
        val name = document.originalName.replace(UNSAFE, "_").trim('.', ' ').ifEmpty { "document" }
        return File(File(downloads, document.id.toString()), name)
    }

    fun shareable(file: File): Uri = FileProvider.getUriForFile(context, authority, file)

    private fun java.io.InputStream.readAtMost(max: Long): ByteArray {
        // One byte more than allowed is enough to know the file is too large.
        val buffer = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(DEFAULT_BUFFER_SIZE)
        while (buffer.size() <= max) {
            val read = read(chunk)
            if (read < 0) break
            buffer.write(chunk, 0, read)
        }
        return buffer.toByteArray()
    }

    private companion object {
        const val DOWNLOADS = "documents"
        const val PHOTOS = "photos"
        val PHOTO_NAME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")
        val UNSAFE = Regex("[/\\\\:*?\"<>|\\p{Cntrl}]")
    }
}
