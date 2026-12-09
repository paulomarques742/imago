package eu.studio742.imago.core.data

import eu.studio742.imago.core.model.AssetReference
import eu.studio742.imago.core.model.LibrarySource
import java.io.File
import java.security.MessageDigest
import java.util.Base64

/** A file the app made and kept among the person's photos, as a composition refers to it. */
data class SavedMedia(
    /** The routed id ([AssetReference.encode]) of the new photo. */
    val assetId: String,
    /** As its library computes it: Immich's SHA-1 in Base64, or the device library's `local:` stamp. */
    val checksum: String,
    val fileName: String,
    val sizeBytes: Long,
)

/** Keeps a file the app made among this device's photos: the gallery on Android, a library folder on desktop. */
interface DevicePhotoSaver {
    /**
     * Saves [file] as a new photo. [nearAssetId] is the device photo it was made from, when it was made from
     * one: on desktop it goes into that photo's folder.
     */
    suspend fun save(file: File, fileName: String, mimeType: String, createdAt: String, nearAssetId: String?): SavedMedia
}

/**
 * The Immich library a sticker cut from [sourceAssetId] goes to, or null for the device: the photo's own
 * library when it is a server; otherwise the last library an export went to, or the first one connected.
 */
fun stickerLibrary(libraries: List<LibrarySource>, sourceAssetId: String, lastExportLibraryId: String?): String? {
    val servers = libraries.filter { !it.isDevice && !it.isUnified && it.isConnected }
    val origin = runCatching { AssetReference.parse(sourceAssetId).libraryId }.getOrNull()
    return origin?.takeIf { id -> servers.any { it.id == id } }
        ?: lastExportLibraryId?.takeIf { id -> servers.any { it.id == id } }
        ?: servers.firstOrNull()?.id
}

/** The file's SHA-1 in Base64, as Immich gives a photo's checksum. */
fun sha1Base64(file: File): String {
    val digest = MessageDigest.getInstance("SHA-1")
    file.inputStream().buffered().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return Base64.getEncoder().encodeToString(digest.digest())
}
