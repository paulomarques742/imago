package eu.studio742.imago.core.data

import eu.studio742.imago.core.immich.ImmichApi
import eu.studio742.imago.core.immich.ImmichApiException
import eu.studio742.imago.core.immich.ImmichChecksumQuery
import eu.studio742.imago.core.immich.ImmichHttp
import eu.studio742.imago.core.immich.ImmichOriginalUpload
import eu.studio742.imago.core.immich.ImmichUploadCheck
import eu.studio742.imago.core.immich.ImmichUploadRejection
import eu.studio742.imago.core.model.ImmichConnection
import eu.studio742.imago.core.model.LibrarySource
import eu.studio742.imago.core.model.UserMessage
import eu.studio742.imago.core.model.UserMessageException
import eu.studio742.imago.core.model.diagnostics.DiagnosticArea
import eu.studio742.imago.core.model.diagnostics.DiagnosticOperation
import eu.studio742.imago.core.model.diagnostics.LocalDiagnostics
import eu.studio742.imago.core.model.messageName
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** How a pass through an import ended. */
sealed interface ImportRun {
    val summary: ImportSummary

    /** Every file is settled: on the server, or refused as a format. */
    data class Finished(override val summary: ImportSummary) : ImportRun

    /**
     * Files remain, and a later pass may take them: the source was unplugged, a file is waiting for
     * another address, the device ran out of space, or [cause] — the network or the server — failed.
     */
    data class Unfinished(
        override val summary: ImportSummary,
        val cause: Throwable? = null,
        val outOfSpace: Boolean = false,
    ) : ImportRun

    /** Trying again changes nothing until the person acts: the key, a permission, the library. */
    data class Stopped(override val summary: ImportSummary, val cause: Throwable) : ImportRun
}

/**
 * Takes an [ImportQueue] as far as it can go in one pass: reads or copies each file and its SHA-1,
 * asks the server which ones it already has, sends the others, and asks again to confirm that each
 * one arrived. A file is only settled by the server's word.
 *
 * One pass at a time per queue: the caller (the background job) guarantees it.
 */
class MediaImporter internal constructor(
    private val configuration: ConfigurationRepository,
    private val api: ImmichApi,
    private val usableSpace: (File) -> Long,
    /** The largest file an address takes, when something in front of it limits that. */
    private val uploadLimit: (String) -> Long?,
) {
    @Inject constructor(configuration: ConfigurationRepository, api: ImmichApi) :
        this(configuration, api, { it.usableSpace }, ::importUploadLimit)

    suspend fun run(
        queue: ImportQueue,
        source: ImportSource?,
        onProgress: suspend (ImportSummary) -> Unit = {},
    ): ImportRun = withContext(Dispatchers.IO) {
        val library = configuration.source(queue.batch.libraryId)
        if (library.isDevice || !library.isConnected || library.serverUrl == null) {
            return@withContext ImportRun.Stopped(
                queue.summary,
                UserMessageException(UserMessage.LIBRARY_DISCONNECTED, listOf(library.messageName())),
            )
        }
        val pass = Pass(queue, source?.takeIf { it.id == queue.batch.sourceId && it.isAvailable() }, library, onProgress)
        pass.run()
    }

    /**
     * Takes out of the server's trash the files this import found there, the person having asked. They
     * are on the server again, as files it already had; the next pass puts them in the album and stacks.
     * Throws when the server does not do it, so the screen can say so.
     */
    suspend fun restoreTrashed(queue: ImportQueue): Int = withContext(Dispatchers.IO) {
        val trashed = queue.items.withIndex().filter { it.value.state == ImportState.IN_SERVER_TRASH && it.value.assetId != null }
        if (trashed.isEmpty()) return@withContext 0
        val library = configuration.source(queue.batch.libraryId)
        if (library.isDevice || !library.isConnected || library.serverUrl == null) {
            throw UserMessageException(UserMessage.LIBRARY_DISCONNECTED, listOf(library.messageName()))
        }
        try {
            api.restoreFromTrash(library.connection(), trashed.map { it.value.assetId!! })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            LocalDiagnostics.failure(DiagnosticArea.IMPORT, error, DiagnosticOperation.IMPORT_RESTORE)
            throw error
        }
        trashed.forEach { (index, _) -> queue.update(index) { it.copy(state = ImportState.ALREADY_ON_SERVER) } }
        trashed.size
    }

    private inner class Pass(
        val queue: ImportQueue,
        var source: ImportSource?,
        val library: LibrarySource,
        val onProgress: suspend (ImportSummary) -> Unit,
    ) {
        val connection: ImmichConnection = library.connection()
        var outOfSpace = false

        /** Whether each other address of the library answered, asked once per pass. */
        private val probes = mutableMapOf<String, Boolean>()

        private suspend fun ping(address: String): Boolean = runCatching { api.ping(address) }.getOrDefault(false)

        suspend fun run(): ImportRun = try {
            steps()
        } finally {
            queue.report(null)
        }

        private suspend fun step(activity: ImportActivity) {
            queue.report(activity)
            onProgress(queue.summary)
        }

        private suspend fun steps(): ImportRun {
            try {
                // A file an earlier pass was sending may have arrived: the server is asked first, so
                // it counts as sent by this import and not as one the server already had.
                queue.items.forEachIndexed { index, item ->
                    if (item.state == ImportState.UPLOADING) queue.update(index) { it.copy(state = ImportState.SENT) }
                }
                confirm()
                revive()
                do {
                    outOfSpace = false
                    val settledBefore = settled()
                    prepare()
                    check(ImportState.HASHED, ImportState.IN_SERVER_TRASH)
                    upload()
                    confirm()
                    // In COPY_FIRST, files that did not fit get another go once the sent ones freed their copies.
                    val freed = settled() > settledBefore
                } while (outOfSpace && freed && queue.items.any { it.state == ImportState.PENDING })
                fillAlbum()
                stackPairs()
            } catch (stop: Stop) {
                return when (stop.retry) {
                    true -> ImportRun.Unfinished(queue.summary, stop.cause, outOfSpace)
                    false -> ImportRun.Stopped(queue.summary, stop.cause)
                }
            }
            val summary = queue.summary
            return if (summary.unsettled == 0) ImportRun.Finished(summary) else ImportRun.Unfinished(summary, outOfSpace = outOfSpace)
        }

        private fun settled() = queue.items.count { it.state.isSettled }

        /** What an earlier pass left waiting starts over from what is known about it. */
        private fun revive() {
            queue.items.forEachIndexed { index, item ->
                val copy = queue.copyOf(item)
                val lostCopy = copy != null && !copy.isFile
                val back = when {
                    item.state.isSettled || item.state == ImportState.IN_SERVER_TRASH -> null
                    lostCopy || item.sha1 == null -> ImportState.PENDING
                    // A file that was being sent or waiting to be confirmed is asked about again.
                    else -> ImportState.HASHED
                }
                if (back != null && (back != item.state || lostCopy)) {
                    queue.update(index) { if (lostCopy) it.copy(state = back, localCopy = null, sha1 = null) else it.copy(state = back) }
                }
            }
        }

        /** Copies or reads each new file, for its SHA-1. */
        private suspend fun prepare() {
            val total = queue.items.count { it.state == ImportState.PENDING }
            if (total == 0 || source == null) {
                markWaitingSource()
                return
            }
            val phase = if (queue.batch.mode == ImportMode.COPY_FIRST) ImportPhase.COPYING else ImportPhase.READING
            var done = 0
            for (index in queue.items.indices) {
                val item = queue.items[index]
                if (item.state != ImportState.PENDING) continue
                val at = ImportActivity(phase, done, total, fileSize = item.file.size)
                step(at)
                done++
                val onBytes: (Long) -> Unit = { bytes -> queue.report(at.copy(fileBytes = bytes)) }
                val from = source
                if (from == null) {
                    queue.update(index) { it.copy(state = ImportState.WAITING_SOURCE) }
                    continue
                }
                if (queue.batch.mode == ImportMode.COPY_FIRST && usableSpace(queue.directory) < item.file.size + SPACE_RESERVE) {
                    outOfSpace = true
                    return
                }
                val read = try {
                    if (queue.batch.mode == ImportMode.COPY_FIRST) copy(from, index, item, onBytes) else hash(from, item, onBytes)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    if (readFailure(error)?.fromSource == true) {
                        LocalDiagnostics.failure(DiagnosticArea.IMPORT, error, DiagnosticOperation.IMPORT_READ)
                        sourceFailed(index, from)
                        continue
                    }
                    // Reading went well, so it was the device: writing the copy failed.
                    LocalDiagnostics.failure(DiagnosticArea.IMPORT, error, DiagnosticOperation.IMPORT_COPY)
                    outOfSpace = true
                    return
                }
                queue.update(index) {
                    it.copy(state = ImportState.HASHED, sha1 = read.sha1, localCopy = read.localCopy, file = it.file.copy(size = read.size))
                }
            }
            step(ImportActivity(phase, done, total))
        }

        /** With the source gone, what still needs reading waits for it. */
        private fun markWaitingSource() {
            if (source != null) return
            queue.items.forEachIndexed { index, item ->
                if (item.state == ImportState.PENDING) queue.update(index) { it.copy(state = ImportState.WAITING_SOURCE) }
            }
        }

        private fun copy(from: ImportSource, index: Int, item: ImportItem, onBytes: (Long) -> Unit): Read {
            val name = "item-$index"
            val partial = File(queue.copies, "$name.part")
            val digest = MessageDigest.getInstance("SHA-1")
            var size = 0L
            openSource(from, item).use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        size += count
                        onBytes(size)
                    }
                }
            }
            val copy = File(queue.copies, name)
            copy.delete()
            if (!partial.renameTo(copy)) throw IOException("Could not keep the import copy.")
            return Read(digest.hex(), size, name)
        }

        private fun hash(from: ImportSource, item: ImportItem, onBytes: (Long) -> Unit): Read {
            val digest = MessageDigest.getInstance("SHA-1")
            var size = 0L
            openSource(from, item).use { input ->
                val buffer = ByteArray(BUFFER)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                    size += count
                    onBytes(size)
                }
            }
            return Read(digest.hex(), size, null)
        }

        /** Asks the server about every file in [states], and settles what it already has. */
        private suspend fun check(vararg states: ImportState) {
            val asked = queue.items.withIndex().filter { it.value.state in states && it.value.sha1 != null }
            if (asked.isEmpty()) return
            step(ImportActivity(ImportPhase.CHECKING))
            for (chunk in asked.chunked(CHECK_CHUNK)) {
                val answers = server(DiagnosticOperation.IMPORT_CHECK) {
                    api.checkBulkUpload(connection, chunk.map { ImmichChecksumQuery(it.index.toString(), it.value.sha1!!) })
                }.associateBy { it.id }
                for ((index, _) in chunk) {
                    val answer = answers[index.toString()] ?: continue
                    queue.update(index) { settleByCheck(it, answer) }
                }
            }
            onProgress(queue.summary)
        }

        private fun settleByCheck(item: ImportItem, answer: ImmichUploadCheck): ImportItem = when {
            answer.accepted -> item.copy(state = ImportState.HASHED)
            answer.rejection == ImmichUploadRejection.DUPLICATE && answer.isTrashed ->
                item.copy(state = ImportState.IN_SERVER_TRASH, assetId = answer.existingAssetId)
            answer.rejection == ImmichUploadRejection.DUPLICATE ->
                item.copy(state = ImportState.ALREADY_ON_SERVER, assetId = answer.existingAssetId)
            answer.rejection == ImmichUploadRejection.UNSUPPORTED_FORMAT -> item.copy(state = ImportState.UNSUPPORTED)
            // A reason this version does not know: nothing is assumed, it is asked again next time.
            else -> item.copy(state = ImportState.FAILED_RETRYING, attempts = item.attempts + 1)
        }

        private suspend fun upload() {
            val total = queue.items.count { it.state == ImportState.HASHED }
            if (total == 0) return
            var done = 0
            var confirmed = System.currentTimeMillis()
            for (index in queue.items.indices) {
                val item = queue.items[index]
                if (item.state != ImportState.HASHED) continue
                val at = ImportActivity(ImportPhase.SENDING, done, total, fileSize = item.file.size)
                step(at)
                done++
                // Only the server's word counts a file as on it: asked now and then, and not only at
                // the end, the count of what is there moves while the rest is sent.
                if (System.currentTimeMillis() - confirmed >= CONFIRM_EVERY_MS) {
                    confirm(report = false)
                    confirmed = System.currentTimeMillis()
                    step(at)
                }
                val copy = queue.copyOf(item)
                val from = source
                if (copy == null && from == null) {
                    queue.update(index) { it.copy(state = ImportState.WAITING_SOURCE) }
                    continue
                }
                while (true) {
                    val address = route(queue.items[index])
                    if (address == null) {
                        queue.update(index) { it.copy(state = ImportState.WAITING_DIRECT_ROUTE) }
                        break
                    }
                    // Refused as too large: the next address of the library may take it.
                    if (!send(index, address, copy, from) { bytes -> queue.report(at.copy(fileBytes = bytes)) }) break
                }
            }
            step(ImportActivity(ImportPhase.SENDING, done, total))
        }

        /** Sends the file at [index] through [address]; true when that address refused it as too large. */
        private suspend fun send(index: Int, address: String, copy: File?, from: ImportSource?, onBytes: (Long) -> Unit): Boolean {
            val item = queue.items[index]
            queue.update(index) { it.copy(state = ImportState.UPLOADING) }
            var sent: VerifyingStream? = null
            val original = ImmichOriginalUpload(
                fileName = item.file.fileName,
                mimeType = item.file.mimeType,
                length = item.file.size,
                sha1Hex = item.sha1!!,
                fileCreatedAt = item.file.capturedAt,
                fileModifiedAt = item.file.modifiedAt,
                open = {
                    val input = if (copy != null) ReadStream(copy.inputStream(), fromSource = false) else openSource(from!!, item)
                    VerifyingStream(input, onBytes).also { sent = it }
                },
            )
            val result = try {
                api.uploadOriginal(connectionTo(address), original)
            } catch (cancelled: CancellationException) {
                queue.update(index) { it.copy(state = ImportState.HASHED) }
                throw cancelled
            } catch (error: Exception) {
                when (readFailure(error)?.fromSource) {
                    true -> {
                        LocalDiagnostics.failure(DiagnosticArea.IMPORT, error, DiagnosticOperation.IMPORT_READ)
                        sourceFailed(index, from!!)
                    }
                    false -> {
                        // The device's own copy could not be read: it is made again from the source.
                        LocalDiagnostics.failure(DiagnosticArea.IMPORT, error, DiagnosticOperation.IMPORT_COPY)
                        copy?.delete()
                        queue.update(index) { it.copy(state = ImportState.FAILED_RETRYING, attempts = it.attempts + 1) }
                    }
                    null -> return failedUpload(index, address, error)
                }
                return false
            }
            val stream = sent
            if (stream != null && stream.size == item.file.size && stream.sha1() != item.sha1) {
                // The bytes sent are not the ones read before: the file changed at the source, or
                // the copy did. It is read again from the start; the server asked by checksum later.
                LocalDiagnostics.failure(DiagnosticArea.IMPORT, IOException("Import content changed while uploading."), DiagnosticOperation.IMPORT_UPLOAD)
                copy?.delete()
                queue.update(index) { it.copy(state = ImportState.PENDING, sha1 = null, localCopy = null, attempts = it.attempts + 1) }
                return false
            }
            queue.update(index) { it.copy(state = ImportState.SENT, assetId = result.assetId) }
            return false
        }

        /**
         * The address to send [item] through: the one in use if it can take the file, or else the
         * first other address of the library, in the person's order, that answers and can. Null when
         * none can now — the file waits for the home network or a VPN.
         */
        private suspend fun route(item: ImportItem): String? {
            val active = library.serverUrl ?: return null
            val others = library.serverUrls.filter { it != active }
            return (listOf(active) + others).firstOrNull { address ->
                address !in item.refusedBy &&
                    (address == active || probes.getOrPut(address) { ping(address) }) &&
                    uploadLimit(address)?.let { item.file.size <= it } != false
            }
        }

        private fun connectionTo(address: String) =
            if (address == connection.serverUrl) connection else connection.copy(serverUrl = address)

        /** Returns true when [address] refused the file as too large. */
        private fun failedUpload(index: Int, address: String, error: Exception): Boolean {
            when {
                error is ImmichApiException.Server && error.status == PAYLOAD_TOO_LARGE -> {
                    queue.update(index) { it.copy(state = ImportState.WAITING_DIRECT_ROUTE, refusedBy = it.refusedBy + address) }
                    return true
                }
                error is ImmichApiException.Connection || (error is ImmichApiException.Server && error.status >= 500) -> {
                    queue.update(index) { it.copy(state = ImportState.FAILED_RETRYING, attempts = it.attempts + 1) }
                    throw Stop(error, retry = true)
                }
                // A 4xx about this file: the others go on. 401 and 403 are not this class; they stop below.
                error is ImmichApiException.Server -> {
                    LocalDiagnostics.failure(DiagnosticArea.IMPORT, error, DiagnosticOperation.IMPORT_UPLOAD)
                    queue.update(index) { it.copy(state = ImportState.FAILED_RETRYING, attempts = it.attempts + 1) }
                }
                error is ImmichApiException || error is UserMessageException -> {
                    queue.update(index) { it.copy(state = ImportState.HASHED) }
                    throw Stop(error, retry = false)
                }
                else -> {
                    LocalDiagnostics.failure(DiagnosticArea.IMPORT, error, DiagnosticOperation.IMPORT_UPLOAD)
                    queue.update(index) { it.copy(state = ImportState.FAILED_RETRYING, attempts = it.attempts + 1) }
                }
            }
            return false
        }

        /**
         * Asks the server, by checksum, for every file sent; only its word settles them. [report] is
         * false while sending, when the screen keeps showing the sending.
         */
        private suspend fun confirm(report: Boolean = true) {
            val sent = queue.items.withIndex().filter { it.value.state == ImportState.SENT }
            if (sent.isEmpty()) return
            if (report) step(ImportActivity(ImportPhase.CONFIRMING))
            for (chunk in sent.chunked(CHECK_CHUNK)) {
                val answers = server(DiagnosticOperation.IMPORT_CONFIRM) {
                    api.checkBulkUpload(connection, chunk.map { ImmichChecksumQuery(it.index.toString(), it.value.sha1!!) })
                }.associateBy { it.id }
                for ((index, _) in chunk) {
                    val answer = answers[index.toString()] ?: continue
                    queue.update(index) { item ->
                        when {
                            answer.rejection == ImmichUploadRejection.DUPLICATE ->
                                item.copy(state = ImportState.CONFIRMED, assetId = answer.existingAssetId ?: item.assetId)
                            // The server said it took the file and does not have it: send it again.
                            else -> item.copy(state = ImportState.FAILED_RETRYING, attempts = item.attempts + 1)
                        }
                    }
                }
            }
            onProgress(queue.summary)
        }

        /**
         * Puts in the import's album every file the server has and the album does not yet, creating
         * the album with the first ones. Failing here never fails the import: the files are in the
         * library, and the summary says what the album is missing and why.
         */
        private suspend fun fillAlbum() {
            val destination = queue.batch.destination
            if (destination == ImportDestination.Library || queue.batch.albumProblem == ImportAlbumProblem.ALBUM_GONE) return
            val waiting = queue.items.withIndex().filter { it.value.state.isOnServer && it.value.assetId != null && !it.value.inAlbum }
            if (waiting.isEmpty()) return
            step(ImportActivity(ImportPhase.FINISHING))
            try {
                for (chunk in waiting.chunked(ALBUM_CHUNK)) {
                    val ids = chunk.map { it.value.assetId!! }
                    when (val current = queue.batch.destination) {
                        is ImportDestination.NewAlbum -> if (current.albumId == null) {
                            val album = api.createAlbum(connection, current.name, ids)
                            queue.updateBatch { it.copy(destination = current.copy(albumId = album.id)) }
                        } else {
                            api.addToAlbum(connection, current.albumId, ids)
                        }
                        is ImportDestination.Album -> api.addToAlbum(connection, current.albumId, ids)
                        ImportDestination.Library -> return
                    }
                    val done = chunk.map { it.index }.toSet()
                    queue.updateBatch { batch ->
                        batch.copy(
                            items = batch.items.mapIndexed { i, item -> if (i in done) item.copy(inAlbum = true) else item },
                            albumProblem = null,
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: ImmichApiException.Connection) {
                // The album is filled on the next pass; nothing to say yet.
                return
            } catch (error: Exception) {
                LocalDiagnostics.failure(DiagnosticArea.IMPORT, error, DiagnosticOperation.IMPORT_ALBUM)
                val problem = when {
                    error is ImmichApiException.MissingPermission -> ImportAlbumProblem.MISSING_PERMISSION
                    // Deleted on the server since it was chosen: asking again changes nothing.
                    error is ImmichApiException.Server && error.status in setOf(400, 404) -> ImportAlbumProblem.ALBUM_GONE
                    else -> ImportAlbumProblem.FAILED
                }
                queue.updateBatch { it.copy(albumProblem = problem) }
            }
        }

        /**
         * Stacks each RAW with its JPEG once both are on the server, the RAW on top: it is the original
         * that is edited. A pair with one file still waiting is stacked on the pass that brings it. One
         * already in a stack goes in through that stack's cover ([ImmichApi.createStack]). Failing here
         * never fails the import: the files are on the server, and the summary says what is missing.
         */
        private suspend fun stackPairs() {
            if (queue.batch.stackProblem == ImportStackProblem.MISSING_PERMISSION) return
            val ready = rawJpegPairs(queue.items).filter { pair ->
                val raw = queue.items[pair.raw]
                val jpeg = queue.items[pair.jpeg]
                !(raw.stacked && jpeg.stacked) && raw.state.isOnServer && jpeg.state.isOnServer && raw.assetId != null && jpeg.assetId != null
            }
            if (ready.isNotEmpty()) step(ImportActivity(ImportPhase.FINISHING))
            var failed = false
            for (pair in ready) {
                try {
                    api.createStack(connection, listOf(queue.items[pair.raw].assetId!!, queue.items[pair.jpeg].assetId!!))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (together: IllegalArgumentException) {
                    // Both were already in the same stack, from an earlier import or by hand.
                } catch (error: ImmichApiException.Connection) {
                    // Stacked on the next pass; nothing to say yet.
                    return
                } catch (error: Exception) {
                    LocalDiagnostics.failure(DiagnosticArea.IMPORT, error, DiagnosticOperation.IMPORT_STACK)
                    if (error is ImmichApiException.MissingPermission) {
                        queue.updateBatch { it.copy(stackProblem = ImportStackProblem.MISSING_PERMISSION) }
                        return
                    }
                    failed = true
                    continue
                }
                queue.update(pair.raw) { it.copy(stacked = true) }
                queue.update(pair.jpeg) { it.copy(stacked = true) }
            }
            val problem = if (failed) ImportStackProblem.FAILED else null
            if (queue.batch.stackProblem != problem) queue.updateBatch { it.copy(stackProblem = problem) }
        }

        private suspend fun <T> server(operation: DiagnosticOperation, block: suspend () -> T): T = try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: ImmichApiException.Connection) {
            throw Stop(error, retry = true)
        } catch (error: ImmichApiException.Server) {
            if (error.status >= 500) throw Stop(error, retry = true)
            LocalDiagnostics.failure(DiagnosticArea.IMPORT, error, operation)
            throw Stop(error, retry = false)
        } catch (error: Exception) {
            throw Stop(error, retry = false)
        }

        /**
         * Reading the file at [index] from the source failed. If the source is gone, every file that
         * still needs it waits for it; if not, only this file is unreadable, and tried again later.
         */
        private suspend fun sourceFailed(index: Int, from: ImportSource) {
            if (runCatching { from.isAvailable() }.getOrDefault(false)) {
                queue.update(index) { it.copy(state = ImportState.FAILED_RETRYING, attempts = it.attempts + 1) }
            } else {
                loseSource()
            }
        }

        private fun loseSource() {
            source = null
            queue.items.forEachIndexed { index, item ->
                val needsSource = item.state == ImportState.PENDING ||
                    (item.state == ImportState.HASHED && queue.copyOf(item) == null)
                if (needsSource) queue.update(index) { it.copy(state = ImportState.WAITING_SOURCE) }
            }
        }
    }

    private fun openSource(from: ImportSource, item: ImportItem): InputStream {
        val input = try {
            from.open(item.file)
        } catch (error: IOException) {
            throw ReadException(error, fromSource = true)
        }
        return ReadStream(input, fromSource = true)
    }

    private fun readFailure(error: Throwable): ReadException? = error.causes().filterIsInstance<ReadException>().firstOrNull()

    private class Read(val sha1: String, val size: Long, val localCopy: String?)

    private class Stop(override val cause: Throwable, val retry: Boolean) : Exception(cause)

    /**
     * A failure reading the file — at the source, or the device's copy — told apart from a failure of
     * the network the bytes go to: the upload wraps both in the same connection error.
     */
    private class ReadException(cause: IOException, val fromSource: Boolean) : IOException(cause)

    private class ReadStream(input: InputStream, private val fromSource: Boolean) : FilterInputStream(input) {
        override fun read(): Int = guard { super.read() }
        override fun read(b: ByteArray, off: Int, len: Int): Int = guard { super.read(b, off, len) }
        private inline fun <T> guard(block: () -> T): T = try {
            block()
        } catch (error: IOException) {
            throw ReadException(error, fromSource)
        }
    }

    /** Counts and hashes what the upload actually read. */
    private class VerifyingStream(input: InputStream, private val onBytes: (Long) -> Unit) : FilterInputStream(input) {
        private val digest = MessageDigest.getInstance("SHA-1")
        var size = 0L
            private set

        override fun read(): Int = super.read().also { if (it >= 0) { digest.update(it.toByte()); size++; onBytes(size) } }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { count ->
            if (count > 0) { digest.update(b, off, count); size += count; onBytes(size) }
        }
        override fun skip(n: Long): Long = throw IOException("An upload does not skip bytes.")

        fun sha1(): String = digest.hex()
    }

    private companion object {
        const val BUFFER = 256 * 1024
        const val CHECK_CHUNK = 500
        const val ALBUM_CHUNK = 500
        const val PAYLOAD_TOO_LARGE = 413

        /** How often, while sending, the server is asked to confirm what it already took. */
        const val CONFIRM_EVERY_MS = 5_000L

        /** Left free on the device beyond each copy, so an import never fills it. */
        const val SPACE_RESERVE = 512L * 1024 * 1024
    }
}

private fun MessageDigest.hex(): String = digest().joinToString("") { "%02x".format(it) }

private fun Throwable.causes(): Sequence<Throwable> = generateSequence(this) { current -> current.cause?.takeIf { it !== current } }

/**
 * The largest file [address] takes, when something in front of it (a Cloudflare tunnel) limits
 * that, as the app's own requests found; null when nothing limits it, or it is not known yet.
 */
fun importUploadLimit(address: String): Long? = ImmichHttp.uploadLimits.limitFor(address)
