package eu.studio742.imago.core.data

import eu.studio742.imago.core.immich.ImmichApi
import eu.studio742.imago.core.immich.ImmichChecksumQuery
import eu.studio742.imago.core.immich.ImmichUploadRejection
import eu.studio742.imago.core.model.diagnostics.DiagnosticArea
import eu.studio742.imago.core.model.diagnostics.DiagnosticOperation
import eu.studio742.imago.core.model.diagnostics.LocalDiagnostics
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What reading a file before the import found: its SHA-1, and whether the server has it. */
data class ScannedFile(val sha1: String, val onServer: Boolean)

/**
 * Reads the files of a source while the person chooses, for the mark of what the server already
 * has. Only the SHA-1 says it for sure, and only reading the whole file gives it; on a large card
 * that takes minutes, so the choice opens at once and the marks come in as the reading goes.
 */
class ImportScanner @Inject constructor(
    private val configuration: ConfigurationRepository,
    private val api: ImmichApi,
) {
    /**
     * Reads [files] in order and asks the server about them in batches, handing each batch's answers
     * to [onChecked], by key. It ends early, without an error, if the network or the server fails:
     * the import itself asks again. Cancelling the coroutine stops it between two reads.
     */
    suspend fun scan(
        libraryId: String,
        source: ImportSource,
        files: List<ImportSourceFile>,
        onChecked: suspend (Map<String, ScannedFile>) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val connection = configuration.source(libraryId).takeIf { it.isConnected && !it.isDevice }?.connection() ?: return@withContext
        val batch = mutableListOf<Pair<ImportSourceFile, String>>()
        var batchBytes = 0L
        suspend fun flush(): Boolean {
            if (batch.isEmpty()) return true
            val answers = try {
                api.checkBulkUpload(connection, batch.map { (file, sha1) -> ImmichChecksumQuery(file.key, sha1) }).associateBy { it.id }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                return false
            }
            onChecked(
                batch.associate { (file, sha1) ->
                    val answer = answers[file.key]
                    file.key to ScannedFile(sha1, onServer = answer?.rejection == ImmichUploadRejection.DUPLICATE && !answer.isTrashed)
                },
            )
            batch.clear()
            batchBytes = 0
            return true
        }
        for (file in files) {
            currentCoroutineContext().ensureActive()
            val sha1 = try {
                source.open(file).use { sha1Of(it).first }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // One unreadable file leaves only its own mark out; the import says what is wrong with it.
                LocalDiagnostics.failure(DiagnosticArea.IMPORT, error, DiagnosticOperation.IMPORT_HASH)
                if (!source.isAvailable()) break
                continue
            }
            batch += file to sha1
            batchBytes += file.size
            if (batch.size >= SCAN_BATCH_FILES || batchBytes >= SCAN_BATCH_BYTES) {
                if (!flush()) return@withContext
            }
        }
        flush()
    }

    private companion object {
        /** Small enough that the marks appear soon on a slow card, large enough to ask the server little. */
        const val SCAN_BATCH_FILES = 50
        const val SCAN_BATCH_BYTES = 500L * 1000 * 1000
    }
}

/** The SHA-1 of what [input] gives, in lowercase hexadecimal, and how many bytes it gave. */
internal fun sha1Of(input: java.io.InputStream): Pair<String, Long> {
    val digest = MessageDigest.getInstance("SHA-1")
    val buffer = ByteArray(256 * 1024)
    var size = 0L
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        digest.update(buffer, 0, count)
        size += count
    }
    return digest.digest().joinToString("") { "%02x".format(it) } to size
}

/**
 * Which files of each source are already in each library, as earlier imports left them. It is what
 * the choice shows at once, before any file is read: the same file, at the same size and date, that
 * an import of this source into this library confirmed. Imported to the device is not on a server.
 */
class ImportHistory(private val root: File) {
    /** The keys of [files] that an earlier import of [sourceId] put in [libraryId]. */
    fun knownOnServer(libraryId: String, sourceId: String, files: List<ImportSourceFile>): Set<String> {
        val known = fingerprints(libraryId, sourceId)
        return files.filter { Fingerprint(it.key, it.size, it.modifiedAt) in known }.map { it.key }.toSet()
    }

    /**
     * Keeps what [queue] put on the server in the history of its source, and then removes the import:
     * the summary was seen and closed.
     */
    fun archive(queue: ImportQueue) {
        val libraryId = queue.batch.libraryId
        val sourceId = queue.batch.sourceId
        val confirmed = queue.items.filter { it.state.isOnServer }.map { Fingerprint(it.file.key, it.file.size, it.file.modifiedAt) }
        if (confirmed.isNotEmpty()) {
            val file = historyFile(libraryId, sourceId)
            val record = SourceHistory(sourceId, (read(file)?.files.orEmpty() + confirmed).distinct())
            file.parentFile?.mkdirs()
            val temporary = File(file.parentFile, "${file.name}.tmp")
            temporary.writeText(json.encodeToString(SourceHistory.serializer(), record))
            java.nio.file.Files.move(
                temporary.toPath(), file.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE,
            )
        }
        queue.discard()
    }

    private fun fingerprints(libraryId: String, sourceId: String): Set<Fingerprint> {
        val archived = read(historyFile(libraryId, sourceId))?.files.orEmpty()
        // Imports not yet closed count too: the summary may still be open, or never opened.
        val open = root.listFiles().orEmpty()
            .mapNotNull { ImportQueue.open(it) }
            .filter { it.batch.libraryId == libraryId && it.batch.sourceId == sourceId }
            .flatMap { queue -> queue.items.filter { it.state.isOnServer }.map { Fingerprint(it.file.key, it.file.size, it.file.modifiedAt) } }
        return (archived + open).toSet()
    }

    private fun historyFile(libraryId: String, sourceId: String): File {
        val name = MessageDigest.getInstance("SHA-1").digest("$libraryId/$sourceId".toByteArray()).joinToString("") { "%02x".format(it) }
        return File(File(root, HISTORY), "$name.json")
    }

    private fun read(file: File): SourceHistory? =
        file.takeIf { it.isFile }?.let { runCatching { json.decodeFromString(SourceHistory.serializer(), it.readText()) }.getOrNull() }

    @Serializable
    private data class Fingerprint(val key: String, val size: Long, val modifiedAt: String)

    @Serializable
    private data class SourceHistory(val sourceId: String, val files: List<Fingerprint>)

    private companion object {
        /** Beside the imports' folders; a name no import folder takes, since those are ids. */
        const val HISTORY = ".history"
        val json = Json { ignoreUnknownKeys = true }
    }
}
