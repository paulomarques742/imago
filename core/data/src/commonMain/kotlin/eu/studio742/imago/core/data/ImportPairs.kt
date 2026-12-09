package eu.studio742.imago.core.data

import eu.studio742.imago.core.model.isRawOriginal
import java.time.Duration
import java.time.Instant

/** One shot taken as RAW and JPEG: the indexes of both in the import. */
data class RawJpegPair(val raw: Int, val jpeg: Int)

/**
 * The RAW+JPEG pairs of an import: the same name but for the extension, in the same folder of the
 * source, written within a minute of each other. The time keeps apart two shots that share a name
 * because the camera's counter went round. A name with more than one RAW or more than one JPEG is
 * left alone: which goes with which cannot be told.
 */
fun rawJpegPairs(items: List<ImportItem>): List<RawJpegPair> {
    val byShot = items.withIndex().groupBy { (_, item) -> shotOf(item.file) }
    return byShot.values.mapNotNull { shot ->
        val raws = shot.filter { isRawOriginal(it.value.file.mimeType, it.value.file.fileName) }
        val jpegs = shot.filter { it.value.file.fileName.substringAfterLast('.', "").lowercase() in STACKED_WITH_RAW }
        val raw = raws.singleOrNull() ?: return@mapNotNull null
        val jpeg = jpegs.singleOrNull() ?: return@mapNotNull null
        if (!closeInTime(raw.value.file, jpeg.value.file)) return@mapNotNull null
        RawJpegPair(raw.index, jpeg.index)
    }
}

/** The folder and the name without extension, without case: cameras write `DSC01234.ARW` and `dsc01234.jpg` alike. */
private fun shotOf(file: ImportSourceFile): String {
    val folder = file.key.substringBeforeLast('/', "")
    return "$folder/${file.fileName.substringBeforeLast('.')}".lowercase()
}

private fun closeInTime(a: ImportSourceFile, b: ImportSourceFile): Boolean {
    val first = runCatching { Instant.parse(a.capturedAt) }.getOrNull() ?: return false
    val second = runCatching { Instant.parse(b.capturedAt) }.getOrNull() ?: return false
    return Duration.between(first, second).abs() <= SAME_SHOT
}

/** A burst on a slow card can take a while to write both files of a shot. */
private val SAME_SHOT: Duration = Duration.ofMinutes(1)

/** What cameras write beside a RAW: JPEG, and HEIF on the newer Canon, Sony and Fujifilm. */
private val STACKED_WITH_RAW = setOf("jpg", "jpeg", "heic", "heif", "hif")
