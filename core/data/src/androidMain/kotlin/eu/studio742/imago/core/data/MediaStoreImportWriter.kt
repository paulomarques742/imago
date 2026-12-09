package eu.studio742.imago.core.data

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Writes an import into the device's photos through MediaStore, as the app's own files: no permission
 * is asked. Each file is pending — invisible to every gallery — until [publish].
 */
class MediaStoreImportWriter(private val resolver: ContentResolver) : DeviceMediaWriter {
    /** Device album ids are `<volume>:<bucket id>`, as the device library gives them. */
    override suspend fun folderOf(albumId: String): String? = withContext(Dispatchers.IO) {
        val volume = albumId.substringBefore(':', "")
        val bucket = albumId.substringAfter(':', "").takeIf { volume.isNotEmpty() && it.isNotEmpty() } ?: return@withContext null
        runCatching {
            resolver.query(
                MediaStore.Files.getContentUri(volume),
                arrayOf(MediaStore.MediaColumns.RELATIVE_PATH),
                "${MediaStore.MediaColumns.BUCKET_ID} = ?",
                arrayOf(bucket),
                null,
            )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull()?.takeIf(::isEditableDeviceFolder)
    }

    override fun create(folder: String, file: ImportSourceFile): String? {
        val video = file.mimeType.startsWith("video/") || file.fileName.substringAfterLast('.').lowercase() in VIDEO_EXTENSIONS
        val collection = if (video) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.fileName)
            // An octet stream is left for MediaStore to name from the extension, which it knows for
            // most RAW formats; a type it cannot place in this collection is refused below.
            if (file.mimeType.startsWith("image/") || file.mimeType.startsWith("video/")) {
                put(MediaStore.MediaColumns.MIME_TYPE, file.mimeType)
            }
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            runCatching { Instant.parse(file.capturedAt).toEpochMilli() }.getOrNull()?.let {
                put(MediaStore.MediaColumns.DATE_TAKEN, it)
            }
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        return try {
            resolver.insert(collection, values)?.toString()
        } catch (refused: IllegalArgumentException) {
            null
        }
    }

    override fun write(id: String): OutputStream =
        resolver.openOutputStream(Uri.parse(id), "w") ?: throw IOException("The import copy cannot be written.")

    override fun read(id: String): InputStream =
        resolver.openInputStream(Uri.parse(id)) ?: throw IOException("The import copy cannot be read.")

    override fun publish(id: String) {
        val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        if (resolver.update(Uri.parse(id), values, null, null) == 0) throw IOException("The import copy could not be shown.")
    }

    override fun delete(id: String) {
        resolver.delete(Uri.parse(id), null, null)
    }

    override fun usableSpace(): Long = Environment.getExternalStorageDirectory().usableSpace

    private companion object {
        val VIDEO_EXTENSIONS = setOf("mp4", "mov", "m4v", "avi", "mts", "m2ts", "3gp", "mkv", "webm", "insv")
    }
}
