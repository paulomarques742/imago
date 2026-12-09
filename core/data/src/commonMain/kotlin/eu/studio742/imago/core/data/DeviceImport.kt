package eu.studio742.imago.core.data

import eu.studio742.imago.core.model.DEVICE_ALBUM_NAME
import eu.studio742.imago.core.model.diagnostics.DiagnosticArea
import eu.studio742.imago.core.model.diagnostics.DiagnosticOperation
import eu.studio742.imago.core.model.diagnostics.LocalDiagnostics
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The device's own photo collections, as an import writes into them. */
interface DeviceMediaWriter {
    /** The folder of the device album [albumId] (`Pictures/Trip/`), or null when it no longer exists. */
    suspend fun folderOf(albumId: String): String?

    /**
     * A new entry for [file] in [folder], hidden from every gallery until [publish]. Its id; null when
     * the device does not take this kind of file there.
     */
    fun create(folder: String, file: ImportSourceFile): String?

    fun write(id: String): OutputStream

    fun read(id: String): InputStream

    /** Shows the entry to the galleries, the app's own included. */
    fun publish(id: String)

    fun delete(id: String)

    fun usableSpace(): Long
}

/**
 * Takes an import whose library is this device as far as it can in one pass: copies each file into
 * the device's photos, reads the copy back, and only when its SHA-1 is the one read at the source
 * shows it to the galleries. A file is settled by that comparison, as an upload is by the server's.
 *
 * A copy being written is hidden; a pass that finds one left by a killed process deletes it and
 * starts that file over, so a half-written photo is never shown.
 */
class DeviceImporter(
    private val writer: DeviceMediaWriter,
    /**
     * Stacks each group of the device's photos, the first on top: the device library's own stacks,
     * which only IMAGO shows. Null where there are none.
     */
    private val stacker: (suspend (List<List<String>>) -> Unit)? = null,
) {
    suspend fun run(
        queue: ImportQueue,
        source: ImportSource?,
        onProgress: suspend (ImportSummary) -> Unit = {},
    ): ImportRun = withContext(Dispatchers.IO) {
        try {
            pass(queue, source, onProgress)
        } finally {
            queue.report(null)
        }
    }

    private suspend fun pass(
        queue: ImportQueue,
        source: ImportSource?,
        onProgress: suspend (ImportSummary) -> Unit,
    ): ImportRun {
        var from = source?.takeIf { it.id == queue.batch.sourceId && it.isAvailable() }
        queue.items.forEachIndexed { index, item ->
            if (item.state.isSettled) return@forEachIndexed
            item.assetId?.let { runCatching { writer.delete(it) } }
            if (item.state != ImportState.PENDING || item.assetId != null) {
                queue.update(index) { it.copy(state = ImportState.PENDING, assetId = null) }
            }
        }
        val folder = folder(queue)
        var outOfSpace = false
        val total = queue.items.count { it.state == ImportState.PENDING }
        var done = 0
        for (index in queue.items.indices) {
            val item = queue.items[index]
            if (item.state != ImportState.PENDING) continue
            val at = ImportActivity(ImportPhase.COPYING, done, total, fileSize = item.file.size)
            if (from != null) {
                queue.report(at)
                onProgress(queue.summary)
            }
            done++
            val reading = from
            if (reading == null) {
                queue.update(index) { it.copy(state = ImportState.WAITING_SOURCE) }
                continue
            }
            if (writer.usableSpace() < item.file.size + SPACE_RESERVE) {
                outOfSpace = true
                break
            }
            val id = writer.create(folder, item.file)
            if (id == null) {
                queue.update(index) { it.copy(state = ImportState.UNSUPPORTED) }
                continue
            }
            // Kept before a byte is written: a process killed from here on leaves an entry to delete.
            queue.update(index) { it.copy(state = ImportState.UPLOADING, assetId = id) }
            val copied = try {
                copy(reading, item.file, id) { bytes -> queue.report(at.copy(fileBytes = bytes)) }
            } catch (cancelled: CancellationException) {
                runCatching { writer.delete(id) }
                queue.update(index) { it.copy(state = ImportState.PENDING, assetId = null) }
                throw cancelled
            } catch (error: Exception) {
                runCatching { writer.delete(id) }
                if (error is SourceReadException) {
                    LocalDiagnostics.failure(DiagnosticArea.IMPORT, error, DiagnosticOperation.IMPORT_READ)
                    if (runCatching { reading.isAvailable() }.getOrDefault(false)) {
                        queue.update(index) { it.copy(state = ImportState.FAILED_RETRYING, assetId = null, attempts = it.attempts + 1) }
                    } else {
                        from = null
                        queue.update(index) { it.copy(state = ImportState.WAITING_SOURCE, assetId = null) }
                    }
                    continue
                }
                // The source read well, so it was the device: most often, it filled up.
                LocalDiagnostics.failure(DiagnosticArea.IMPORT, error, DiagnosticOperation.IMPORT_COPY)
                queue.update(index) { it.copy(state = ImportState.PENDING, assetId = null) }
                outOfSpace = true
                break
            }
            val verified = try {
                writer.read(id).use { sha1Of(it) } == copied
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                LocalDiagnostics.failure(DiagnosticArea.IMPORT, error, DiagnosticOperation.IMPORT_CONFIRM)
                false
            }
            if (!verified) {
                runCatching { writer.delete(id) }
                queue.update(index) { it.copy(state = ImportState.FAILED_RETRYING, assetId = null, attempts = it.attempts + 1) }
                continue
            }
            try {
                writer.publish(id)
            } catch (error: Exception) {
                LocalDiagnostics.failure(DiagnosticArea.IMPORT, error, DiagnosticOperation.IMPORT_CONFIRM)
                runCatching { writer.delete(id) }
                queue.update(index) { it.copy(state = ImportState.FAILED_RETRYING, assetId = null, attempts = it.attempts + 1) }
                continue
            }
            queue.update(index) {
                it.copy(state = ImportState.CONFIRMED, sha1 = copied.first, file = it.file.copy(size = copied.second))
            }
            onProgress(queue.summary)
        }
        // What the source was missing for waits for it too, now that it is known to be gone.
        if (from == null) {
            queue.items.forEachIndexed { index, item ->
                if (item.state == ImportState.PENDING) queue.update(index) { it.copy(state = ImportState.WAITING_SOURCE) }
            }
        }
        stackPairs(queue)
        val summary = queue.summary
        return if (summary.unsettled == 0) ImportRun.Finished(summary) else ImportRun.Unfinished(summary, outOfSpace = outOfSpace)
    }

    /**
     * Stacks each RAW with its JPEG once both are in the device's photos, the RAW on top, as an import
     * to a server does. A pair with one file still waiting is stacked on the pass that brings it.
     * Failing never fails the import: the files are in the device's photos.
     */
    private suspend fun stackPairs(queue: ImportQueue) {
        val stack = stacker ?: return
        val ready = rawJpegPairs(queue.items).filter { pair ->
            val raw = queue.items[pair.raw]
            val jpeg = queue.items[pair.jpeg]
            !(raw.stacked && jpeg.stacked) && raw.state == ImportState.CONFIRMED && jpeg.state == ImportState.CONFIRMED &&
                raw.assetId != null && jpeg.assetId != null
        }
        if (ready.isEmpty()) return
        val problem = try {
            stack(ready.map { listOf(queue.items[it.raw].assetId!!, queue.items[it.jpeg].assetId!!) })
            ready.forEach { pair ->
                queue.update(pair.raw) { it.copy(stacked = true) }
                queue.update(pair.jpeg) { it.copy(stacked = true) }
            }
            null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            LocalDiagnostics.failure(DiagnosticArea.IMPORT, error, DiagnosticOperation.IMPORT_STACK)
            ImportStackProblem.FAILED
        }
        if (queue.batch.stackProblem != problem) queue.updateBatch { it.copy(stackProblem = problem) }
    }

    /**
     * Where this import's files go: the chosen album's folder, a new one with the album's name, or the
     * app's own folder. An album deleted since it was chosen sends them to the app's folder, and the
     * summary says so.
     */
    private suspend fun folder(queue: ImportQueue): String = when (val destination = queue.batch.destination) {
        ImportDestination.Library -> DEVICE_IMPORT_FOLDER
        is ImportDestination.NewAlbum -> deviceAlbumFolder(destination.name) ?: DEVICE_IMPORT_FOLDER
        is ImportDestination.Album -> writer.folderOf(destination.albumId) ?: run {
            if (queue.batch.albumProblem != ImportAlbumProblem.ALBUM_GONE) {
                queue.updateBatch { it.copy(albumProblem = ImportAlbumProblem.ALBUM_GONE) }
            }
            DEVICE_IMPORT_FOLDER
        }
    }

    /** Copies [file] into the entry [id]; the SHA-1 and size of what the source gave. */
    private fun copy(from: ImportSource, file: ImportSourceFile, id: String, onBytes: (Long) -> Unit): Pair<String, Long> {
        val digest = MessageDigest.getInstance("SHA-1")
        var size = 0L
        val input = try {
            from.open(file)
        } catch (error: IOException) {
            throw SourceReadException(error)
        }
        input.use {
            writer.write(id).use { output ->
                val buffer = ByteArray(BUFFER)
                while (true) {
                    val count = try {
                        input.read(buffer)
                    } catch (error: IOException) {
                        throw SourceReadException(error)
                    }
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                    output.write(buffer, 0, count)
                    size += count
                    onBytes(size)
                }
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) } to size
    }

    private class SourceReadException(cause: IOException) : IOException(cause)

    private companion object {
        const val BUFFER = 256 * 1024

        /** Left free on the device beyond each file, so an import never fills it. */
        const val SPACE_RESERVE = 512L * 1024 * 1024
    }
}

/** Where an import to the device goes when no album is chosen: the app's own folder, beside its exports. */
const val DEVICE_IMPORT_FOLDER = "Pictures/$DEVICE_ALBUM_NAME/"
