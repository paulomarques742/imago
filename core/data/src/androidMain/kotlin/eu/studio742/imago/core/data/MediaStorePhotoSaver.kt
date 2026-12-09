package eu.studio742.imago.core.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import eu.studio742.imago.core.model.AssetReference
import eu.studio742.imago.core.model.DEVICE_LIBRARY_ID
import java.io.File
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Saves into the gallery's IMAGO album, as the app's own file: no permission is asked. The entry is in the
 * primary volume's collection, the one the device library reads, so its id is the one the library gives it.
 */
class MediaStorePhotoSaver @Inject constructor(@ApplicationContext private val context: Context) : DevicePhotoSaver {
    override suspend fun save(file: File, fileName: String, mimeType: String, createdAt: String, nearAssetId: String?): SavedMedia =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, DEVICE_IMPORT_FOLDER)
                runCatching { Instant.parse(createdAt).toEpochMilli() }.getOrNull()?.let { put(MediaStore.MediaColumns.DATE_TAKEN, it) }
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = resolver.insert(collection, values) ?: throw IOException("The gallery refused the photo.")
            try {
                checkNotNull(resolver.openOutputStream(uri, "w")) { "The photo cannot be written." }.use { output ->
                    file.inputStream().buffered().use { it.copyTo(output) }
                }
                resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            } catch (error: Exception) {
                resolver.delete(uri, null, null)
                throw error
            }
            SavedMedia(AssetReference(DEVICE_LIBRARY_ID, uri.toString()).encode(), stamp(uri, file), fileName, file.length())
        }

    /** The device library's checksum for the entry: its size and modification time, as MediaStore keeps them. */
    private fun stamp(uri: Uri, file: File): String {
        val (size, modified) = context.contentResolver.query(
            uri,
            arrayOf(MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED),
            null,
            null,
            null,
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) to cursor.getLong(1) else null }
            ?: (file.length() to file.lastModified() / 1000)
        return "local:$size:$modified"
    }
}
