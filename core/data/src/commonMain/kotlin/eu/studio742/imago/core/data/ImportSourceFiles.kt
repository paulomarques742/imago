package eu.studio742.imago.core.data

import eu.studio742.imago.core.model.isRawOriginal
import java.time.Instant

/** One entry of a folder at the source, as each kind of source lists it. */
internal data class SourceEntry(
    val key: String,
    val name: String,
    val mimeType: String?,
    val size: Long,
    val lastModifiedMillis: Long,
    val isDirectory: Boolean,
)

/**
 * Every photo and video under [rootKey], oldest first. [children] lists one folder; a folder that
 * cannot be read is skipped, not the whole walk.
 */
internal fun walkImportSource(
    rootKey: String,
    onFound: (Int) -> Unit = {},
    children: (String) -> List<SourceEntry>,
): List<ImportSourceFile> {
    val found = mutableListOf<ImportSourceFile>()
    val folders = ArrayDeque(listOf(rootKey))
    val seen = mutableSetOf<String>()
    while (folders.isNotEmpty()) {
        val folder = folders.removeFirst()
        if (!seen.add(folder)) continue
        for (entry in runCatching { children(folder) }.getOrDefault(emptyList())) {
            when {
                entry.name.startsWith('.') -> Unit
                entry.isDirectory -> if (!entry.name.equals(SONY_THUMBNAILS, ignoreCase = true)) folders += entry.key
                isImportable(entry.name, entry.mimeType) && entry.size > 0 -> {
                    found += entry.toImportFile()
                    onFound(found.size)
                }
            }
        }
    }
    return found.sortedWith(compareBy<ImportSourceFile> { it.modifiedAt }.thenBy { it.fileName })
}

/** A photo or a video Immich may take; the server has the last word, in the upload check. */
internal fun isImportable(name: String, mimeType: String?): Boolean {
    val mime = mimeType?.lowercase().orEmpty()
    if (mime.startsWith("image/") || mime.startsWith("video/")) return true
    val extension = name.substringAfterLast('.', "").lowercase()
    return extension in IMAGE_EXTENSIONS || extension in VIDEO_EXTENSIONS || isRawOriginal(mimeType, name)
}

private fun SourceEntry.toImportFile(): ImportSourceFile {
    // The file's own time, which cameras set when they write it. Immich reads the photo's metadata
    // after the upload and takes the capture date from there when it has one.
    val time = Instant.ofEpochMilli(lastModifiedMillis).toString()
    return ImportSourceFile(
        key = key,
        fileName = name,
        mimeType = mimeType?.takeIf { it.contains('/') && it != OCTET_STREAM } ?: OCTET_STREAM,
        size = size,
        capturedAt = time,
        modifiedAt = time,
    )
}

/** Immich decides an octet stream by its extension. */
private const val OCTET_STREAM = "application/octet-stream"

/** Sony cameras keep a small JPEG of each video here; it is not a photo anyone took. */
private const val SONY_THUMBNAILS = "THMBNL"

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "heic", "heif", "hif", "tif", "tiff", "webp", "gif", "avif", "jxl")
private val VIDEO_EXTENSIONS = setOf("mp4", "mov", "m4v", "avi", "mts", "m2ts", "3gp", "mkv", "webm", "insv")
