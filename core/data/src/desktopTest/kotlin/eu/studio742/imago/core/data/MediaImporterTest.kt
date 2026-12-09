package eu.studio742.imago.core.data

import eu.studio742.imago.core.immich.ImmichApi
import eu.studio742.imago.core.immich.ImmichApiException
import eu.studio742.imago.core.immich.ImmichChecksumQuery
import eu.studio742.imago.core.immich.ImmichOriginalUpload
import eu.studio742.imago.core.immich.ImmichUploadCheck
import eu.studio742.imago.core.immich.ImmichUploadRejection
import eu.studio742.imago.core.immich.ImmichUploadResult
import eu.studio742.imago.core.immich.OkHttpImmichApi
import eu.studio742.imago.core.model.ImmichConnection
import eu.studio742.imago.core.model.ServerVersion
import eu.studio742.imago.core.model.diagnostics.DiagnosticAccess
import eu.studio742.imago.core.model.diagnostics.DiagnosticStore
import eu.studio742.imago.core.model.diagnostics.LocalDiagnostics
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MediaImporterTest {
    private lateinit var root: File
    private val server = FakeServer()
    private var freeSpace = Long.MAX_VALUE

    @Before fun setUp() {
        root = Files.createTempDirectory("imago-import").toFile()
    }

    @After fun tearDown() {
        root.deleteRecursively()
    }

    @Test fun sendsWhatIsNewConfirmsItAndLeavesWhatTheServerAlreadyHas() = runBlocking {
        val card = FakeCard("a.ARW" to "alpha", "b.JPG" to "bravo", "c.MP4" to "charlie")
        server.has(sha1("bravo"), "existing-b")

        val run = importer().run(queue(card, ImportMode.DIRECT), card)

        assertTrue(run is ImportRun.Finished)
        assertEquals(2, run.summary.count(ImportState.CONFIRMED))
        assertEquals(1, run.summary.count(ImportState.ALREADY_ON_SERVER))
        assertTrue(run.summary.safeToFormat)
        assertEquals(listOf("a.ARW", "c.MP4"), server.uploads.map { it.fileName })
        val first = server.uploads.first()
        assertEquals(sha1("alpha"), first.sha1Hex)
        assertEquals("2026-11-30T09:00:00Z", first.fileCreatedAt)
        assertEquals("2026-11-30T09:00:01Z", first.fileModifiedAt)
    }

    @Test fun copyingFirstSaysItIsCopyingAndThenSendingFileByFile() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha", "b.jpg" to "bravo")
        val queue = queue(card, ImportMode.COPY_FIRST)
        val steps = mutableListOf<ImportActivity>()
        // What the screen sees while a file is on its way: it opens the import afresh from disk.
        val seenWhileSending = mutableListOf<ImportActivity?>()
        server.failUpload = { seenWhileSending += ImportQueue.open(queue.directory)?.summary?.activity }

        val run = importer().run(queue, card) { summary -> summary.activity?.let { steps += it } }

        assertTrue(run is ImportRun.Finished)
        val started = steps.filter { it.fileBytes == 0L && it.done < it.total }
        assertEquals(
            listOf(ImportPhase.COPYING to 0, ImportPhase.COPYING to 1, ImportPhase.SENDING to 0, ImportPhase.SENDING to 1),
            started.filter { it.phase == ImportPhase.COPYING || it.phase == ImportPhase.SENDING }.map { it.phase to it.done },
        )
        assertTrue(steps.indexOfFirst { it.phase == ImportPhase.SENDING } > steps.indexOfLast { it.phase == ImportPhase.COPYING })
        assertTrue(steps.any { it.phase == ImportPhase.CONFIRMING })
        assertEquals(listOf(ImportPhase.SENDING, ImportPhase.SENDING), seenWhileSending.map { it?.phase })
        assertEquals(listOf(0, 1), seenWhileSending.map { it?.done })
        // Once the pass is over, nothing says it is still running.
        assertEquals(null, queue.summary.activity)
        assertEquals(null, ImportQueue.open(queue.directory)?.summary?.activity)
    }

    @Test fun sendingDirectlySaysItIsReadingTheSourceFirst() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha")
        val steps = mutableListOf<ImportPhase>()

        importer().run(queue(card, ImportMode.DIRECT), card) { summary -> summary.activity?.let { steps += it.phase } }

        assertEquals(ImportPhase.READING, steps.first())
        assertFalse(ImportPhase.COPYING in steps)
        assertTrue(ImportPhase.SENDING in steps)
    }

    @Test fun aReportLeftByAKilledProcessIsNotShownAsRunning() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha")
        val queue = queue(card, ImportMode.DIRECT)
        queue.report(ImportActivity(ImportPhase.SENDING, 0, 1))
        assertEquals(ImportPhase.SENDING, ImportQueue.open(queue.directory)?.summary?.activity?.phase)

        File(queue.directory, "activity.json").setLastModified(System.currentTimeMillis() - 10 * 60_000L)

        assertEquals(null, ImportQueue.open(queue.directory)?.summary?.activity)
    }

    @Test fun aPausedImportShowsNoStep() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha")
        val queue = queue(card, ImportMode.DIRECT)
        queue.report(ImportActivity(ImportPhase.SENDING, 0, 1))
        queue.pause()

        assertEquals(null, ImportQueue.open(queue.directory)?.summary?.activity)
    }

    @Test fun theStepCountsTheFileAtHandAndHowFarIntoIt() {
        assertEquals(0.5f, ImportActivity(ImportPhase.SENDING, 1, 2).fraction)
        assertEquals(0.75f, ImportActivity(ImportPhase.SENDING, 1, 2, fileBytes = 50, fileSize = 100).fraction)
        assertEquals(null, ImportActivity(ImportPhase.CHECKING).fraction)
    }

    @Test fun aFileThatArrivedJustBeforeTheProcessDiedIsConfirmedAndNotSentAgain() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha", "b.jpg" to "bravo")
        val queue = queue(card, ImportMode.DIRECT)
        // The server got "a" but the process died before the manifest said so.
        queue.update(0) { it.copy(state = ImportState.UPLOADING, sha1 = sha1("alpha")) }
        server.has(sha1("alpha"), "sent-before")

        val reopened = checkNotNull(ImportQueue.open(queue.directory))
        val run = importer().run(reopened, card)

        assertTrue(run is ImportRun.Finished)
        assertEquals(ImportState.CONFIRMED, reopened.items[0].state)
        assertEquals("sent-before", reopened.items[0].assetId)
        assertEquals(listOf("b.jpg"), server.uploads.map { it.fileName })
    }

    @Test fun whenTheNetworkFallsTheNextPassSendsOnlyWhatIsLeft() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha", "b.jpg" to "bravo", "c.jpg" to "charlie")
        server.failUpload = { name -> if (name == "b.jpg") throw ImmichApiException.Connection(IOException("offline")) }
        val queue = queue(card, ImportMode.DIRECT)

        val interrupted = importer().run(queue, card)

        assertTrue(interrupted is ImportRun.Unfinished)
        assertNotNull((interrupted as ImportRun.Unfinished).cause)
        assertEquals(ImportState.FAILED_RETRYING, queue.items[1].state)
        assertFalse(interrupted.summary.safeToFormat)

        server.failUpload = {}
        server.uploads.clear()
        val reopened = checkNotNull(ImportQueue.open(queue.directory))
        val resumed = importer().run(reopened, card)

        assertTrue(resumed is ImportRun.Finished)
        assertEquals(3, resumed.summary.count(ImportState.CONFIRMED))
        assertEquals(listOf("b.jpg", "c.jpg"), server.uploads.map { it.fileName })
    }

    @Test fun aCopyStaysOnTheDeviceUntilTheServerConfirmsTheFile() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha")
        // The server answers the upload but does not keep the file.
        server.loseUploads = true
        val queue = queue(card, ImportMode.COPY_FIRST)

        val run = importer().run(queue, card)

        assertTrue(run is ImportRun.Unfinished)
        assertEquals(ImportState.FAILED_RETRYING, queue.items[0].state)
        val copy = checkNotNull(queue.copyOf(queue.items[0]))
        assertTrue(copy.isFile)

        server.loseUploads = false
        val resumed = importer().run(queue, null)

        assertTrue(resumed is ImportRun.Finished)
        assertEquals(ImportState.CONFIRMED, queue.items[0].state)
        assertFalse(copy.exists())
    }

    @Test fun withCopiesTheCardCanBeUnpluggedBeforeTheUpload() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha", "b.jpg" to "bravo")
        server.offline = true
        val queue = queue(card, ImportMode.COPY_FIRST)

        val offline = importer().run(queue, card)
        assertTrue(offline is ImportRun.Unfinished)
        assertTrue(queue.items.all { it.state == ImportState.HASHED && queue.copyOf(it)!!.isFile })

        server.offline = false
        val run = importer().run(queue, source = null)

        assertTrue(run is ImportRun.Finished)
        assertEquals(listOf("a.jpg", "b.jpg"), server.uploads.map { it.fileName })
        assertEquals(listOf("alpha", "bravo"), server.uploads.map { it.content })
    }

    @Test fun aCardUnpluggedHalfwayLeavesTheRestWaitingAndPluggingItBackFinishes() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha", "b.jpg" to "bravo", "c.jpg" to "charlie")
        card.unplugWhenReading = "b.jpg"
        val queue = queue(card, ImportMode.DIRECT)

        val run = importer().run(queue, card)

        assertTrue(run is ImportRun.Unfinished)
        // "a" was read but not sent yet: without a copy it needs the card too.
        assertTrue(queue.items.all { it.state == ImportState.WAITING_SOURCE })
        assertTrue(server.uploads.isEmpty())

        card.plugged = true
        val resumed = importer().run(queue, card)

        assertTrue(resumed is ImportRun.Finished)
        assertEquals(listOf("a.jpg", "b.jpg", "c.jpg"), server.uploads.map { it.fileName })
    }

    @Test fun anotherCardIsNotTakenForTheOneTheImportCameFrom() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha")
        val queue = queue(card, ImportMode.DIRECT)

        val run = importer().run(queue, FakeCard("a.jpg" to "other", id = "another-card"))

        assertTrue(run is ImportRun.Unfinished)
        assertEquals(ImportState.WAITING_SOURCE, queue.items[0].state)
        assertTrue(server.uploads.isEmpty())
    }

    @Test fun oneUnreadableFileDoesNotStopTheOthers() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha", "b.jpg" to "bravo")
        card.unreadable += "a.jpg"
        val queue = queue(card, ImportMode.COPY_FIRST)

        val run = importer().run(queue, card)

        assertTrue(run is ImportRun.Unfinished)
        assertEquals(listOf(ImportState.FAILED_RETRYING, ImportState.CONFIRMED), queue.items.map { it.state })
    }

    @Test fun aFileInTheServerTrashWaitsForThePersonAndIsNotSafeToFormat() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha")
        server.has(sha1("alpha"), "trashed-a", trashed = true)
        val queue = queue(card, ImportMode.COPY_FIRST)

        val run = importer().run(queue, card)

        assertTrue(run is ImportRun.Unfinished)
        assertEquals(ImportState.IN_SERVER_TRASH, queue.items[0].state)
        assertFalse(run.summary.safeToFormat)
        assertTrue(queue.copyOf(queue.items[0])!!.isFile)

        server.has(sha1("alpha"), "trashed-a", trashed = false)
        val restored = importer().run(queue, null)

        assertTrue(restored is ImportRun.Finished)
        assertEquals(ImportState.ALREADY_ON_SERVER, queue.items[0].state)
        assertTrue(server.uploads.isEmpty())
    }

    @Test fun aFormatTheServerRefusesIsSettledButTheCardIsNotSafeToFormat() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha", "b.xyz" to "bravo")
        server.unsupported += sha1("bravo")

        val run = importer().run(queue(card, ImportMode.DIRECT), card)

        assertTrue(run is ImportRun.Finished)
        assertEquals(1, run.summary.count(ImportState.UNSUPPORTED))
        assertFalse(run.summary.safeToFormat)
    }

    @Test fun aFileTooLargeForTheAddressWaitsAndTheOthersGo() = runBlocking {
        val card = FakeCard("big.mp4" to "big video", "a.jpg" to "alpha")
        server.tooLargeFor = { 5 }

        val run = importer().run(queue(card, ImportMode.DIRECT), card)

        assertTrue(run is ImportRun.Unfinished)
        assertEquals(1, run.summary.count(ImportState.WAITING_DIRECT_ROUTE))
        assertEquals(1, run.summary.count(ImportState.CONFIRMED))
    }

    @Test fun behindCloudflareALargeFileWaitsWithoutBeingSent() = runBlocking {
        val card = FakeCard("big.mp4" to "a long video", "a.jpg" to "alpha")
        limits[TUNNEL] = 5
        val queue = queue(card, ImportMode.DIRECT)

        val run = importer().run(queue, card)

        assertTrue(run is ImportRun.Unfinished)
        assertEquals(ImportState.WAITING_DIRECT_ROUTE, queue.items[0].state)
        // Nothing of it went up to be refused: the tunnel was known to limit it.
        assertEquals(listOf("a.jpg"), server.uploads.map { it.fileName })
        assertFalse(run.summary.safeToFormat)
    }

    @Test fun aLargeFileGoesThroughTheHomeAddressWhenItAnswers() = runBlocking {
        val card = FakeCard("big.mp4" to "a long video", "a.jpg" to "alpha")
        limits[TUNNEL] = 5
        val queue = queue(card, ImportMode.DIRECT)
        importer().run(queue, card)
        assertEquals(ImportState.WAITING_DIRECT_ROUTE, queue.items[0].state)

        // Back home: the home address answers.
        server.reachable += HOME
        val run = importer().run(queue, card)

        assertTrue(run is ImportRun.Finished)
        assertTrue(run.summary.safeToFormat)
        assertEquals(listOf("a.jpg" to TUNNEL, "big.mp4" to HOME), server.uploads.map { it.fileName to it.address })
    }

    @Test fun theRawAndTheJpegOfAShotAreStackedWithTheRawOnTop() = runBlocking {
        val card = FakeCard("DSC0001.JPG" to "jpeg", "DSC0001.ARW" to "raw", "DSC0002.JPG" to "alone")

        val run = importer().run(queue(card, ImportMode.DIRECT), card)

        assertTrue(run is ImportRun.Finished)
        assertEquals(listOf(listOf("asset-DSC0001.ARW", "asset-DSC0001.JPG")), server.stacks)
        assertEquals(null, run.summary.stackProblem)
    }

    @Test fun aPairWithTheRawWaitingIsStackedWhenTheRawArrives() = runBlocking {
        val card = FakeCard("DSC0001.ARW" to "a large raw", "DSC0001.JPG" to "jpeg")
        limits[TUNNEL] = 5
        val queue = queue(card, ImportMode.DIRECT)

        importer().run(queue, card)
        assertTrue("Not stacked while the RAW waits", server.stacks.isEmpty())

        server.reachable += HOME
        val run = importer().run(queue, card)

        assertTrue(run is ImportRun.Finished)
        assertEquals(listOf(listOf("asset-DSC0001.ARW", "asset-DSC0001.JPG")), server.stacks)
        // A further pass does not stack them again.
        importer().run(queue, card)
        assertEquals(1, server.stacks.size)
    }

    @Test fun withoutThePermissionToStackTheFilesAreSentAndTheSummarySaysSo() = runBlocking {
        val card = FakeCard("DSC0001.ARW" to "raw", "DSC0001.JPG" to "jpeg")
        server.stackError = ImmichApiException.MissingPermission(listOf("stack.create"))

        val run = importer().run(queue(card, ImportMode.DIRECT), card)

        assertTrue(run is ImportRun.Finished)
        assertTrue(run.summary.safeToFormat)
        assertEquals(ImportStackProblem.MISSING_PERMISSION, run.summary.stackProblem)
    }

    @Test fun filesFoundInTheTrashComeBackWhenThePersonAsksAndEnterTheAlbum() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha", "b.jpg" to "bravo")
        server.has(sha1("alpha"), "trashed-a", trashed = true)
        val queue = queue(card, ImportMode.DIRECT)
        val first = importer().run(queue, card)
        assertEquals(1, first.summary.count(ImportState.IN_SERVER_TRASH))
        assertFalse(first.summary.safeToFormat)

        assertEquals(1, importer().restoreTrashed(queue))

        assertEquals(listOf("trashed-a"), server.restored)
        assertEquals(ImportState.ALREADY_ON_SERVER, queue.items[0].state)
        val second = importer().run(queue, card)
        assertTrue(second is ImportRun.Finished)
        assertTrue(second.summary.safeToFormat)
    }

    @Test fun aPausedImportSaysSoUntilItIsResumed() = runBlocking {
        val queue = queue(FakeCard("a.jpg" to "alpha"), ImportMode.DIRECT)

        queue.pause()
        assertTrue(checkNotNull(ImportQueue.open(queue.directory)).summary.paused)

        queue.resume()
        assertFalse(checkNotNull(ImportQueue.open(queue.directory)).summary.paused)
    }

    @Test fun anAddressThatAnswers413IsNotTriedAgainForThatFile() = runBlocking {
        val card = FakeCard("big.mp4" to "a long video")
        // A proxy that is not Cloudflare, with a limit nobody knew about.
        server.tooLargeFor = { address -> 5L.takeIf { address == TUNNEL } }
        val queue = queue(card, ImportMode.DIRECT)

        importer().run(queue, card)

        assertEquals(ImportState.WAITING_DIRECT_ROUTE, queue.items[0].state)
        assertEquals(listOf(TUNNEL), queue.items[0].refusedBy)

        // The next pass, still away: the tunnel is not asked again.
        server.tooLargeFor = { error("the tunnel was asked again") }
        importer().run(checkNotNull(ImportQueue.open(queue.directory)), card)

        // The person raised the proxy's limit and asks to try again.
        server.tooLargeFor = { null }
        val reopened = checkNotNull(ImportQueue.open(queue.directory))
        reopened.forgetRefusals()
        val run = importer().run(reopened, card)

        assertTrue(run is ImportRun.Finished)
    }

    @Test fun refusedAsTooLargeTheFileTriesTheNextAddressInTheSamePass() = runBlocking {
        val card = FakeCard("big.mp4" to "a long video")
        server.tooLargeFor = { address -> 5L.takeIf { address == TUNNEL } }
        server.reachable += HOME

        val run = importer().run(queue(card, ImportMode.DIRECT), card)

        assertTrue(run is ImportRun.Finished)
        assertEquals(listOf(HOME), server.uploads.map { it.address })
    }

    @Test fun aServerRefusingOneFileDoesNotStopTheOthers() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha", "b.jpg" to "bravo")
        server.failUpload = { name -> if (name == "a.jpg") throw ImmichApiException.Server(400, "bad file") }
        val queue = queue(card, ImportMode.DIRECT)

        val run = importer().run(queue, card)

        assertTrue(run is ImportRun.Unfinished)
        assertEquals(listOf(ImportState.FAILED_RETRYING, ImportState.CONFIRMED), queue.items.map { it.state })
    }

    @Test fun withoutSpaceNothingIsCopiedAndTheImportSaysWhy() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha")
        freeSpace = 1024
        val queue = queue(card, ImportMode.COPY_FIRST)

        val run = importer().run(queue, card)

        assertTrue((run as ImportRun.Unfinished).outOfSpace)
        assertEquals(ImportState.PENDING, queue.items[0].state)
    }

    @Test fun aFileThatChangesWhileItIsSentIsReadAgain() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha")
        card.changeOnSecondRead["a.jpg"] = "ALPHA"
        val queue = queue(card, ImportMode.DIRECT)

        importer().run(queue, card)

        assertEquals(ImportState.PENDING, queue.items[0].state)
        assertEquals(null, queue.items[0].sha1)
    }

    @Test fun aRejectedKeyStopsAndKeepsEveryFile() = runBlocking {
        val card = FakeCard("a.jpg" to "alpha", "b.jpg" to "bravo")
        server.failUpload = { throw ImmichApiException.Authentication() }
        val queue = queue(card, ImportMode.COPY_FIRST)

        val run = importer().run(queue, card)

        assertTrue(run is ImportRun.Stopped)
        assertTrue(queue.items.all { it.state == ImportState.HASHED && queue.copyOf(it)!!.isFile })
    }

    @Test fun aFailedReadIsInTheReportWithoutTheFileName() = runBlocking {
        val directory = Files.createTempDirectory("import-diagnostics").toFile()
        val store = DiagnosticStore(directory)
        LocalDiagnostics.start(store, emptyMap())
        try {
            val card = FakeCard("holiday-in-lisbon.jpg" to "alpha")
            card.unreadable += "holiday-in-lisbon.jpg"

            importer().run(queue(card, ImportMode.DIRECT), card)

            val report = store.report(emptyMap(), "", DiagnosticAccess.UNKNOWN, emptyList()).readText()
            assertTrue(report, report.contains("IMPORT IMPORT_READ"))
            assertFalse(report, report.contains("holiday"))
            assertFalse(report, report.contains("lisbon"))
        } finally {
            LocalDiagnostics.stop()
            directory.deleteRecursively()
        }
    }

    // --- The fakes ---

    private val limits = mutableMapOf<String, Long>()

    private suspend fun importer(): MediaImporter = MediaImporter(configuration(), server, { freeSpace }, { limits[it] })

    private var config: EncryptedConfigurationRepository? = null
    private var libraryId = ""

    private suspend fun configuration(): EncryptedConfigurationRepository {
        config?.let { return it }
        val values = mutableMapOf<String, String>()
        val preferences = object : SecurePreferences {
            override fun getString(key: String) = values[key]
            override fun write(changes: Map<String, String?>): Boolean {
                changes.forEach { (key, value) -> if (value == null) values.remove(key) else values[key] = value }
                return true
            }
        }
        return EncryptedConfigurationRepository(preferences, server).also {
            // The same account through two addresses: the home network first, as the person ordered
            // them, and the tunnel in use because the phone is away.
            it.saveLibrary(null, "Home", HOME, "key")
            it.saveLibrary(null, "Home", TUNNEL, "key")
            libraryId = it.libraries.value.last().id
            config = it
        }
    }

    private suspend fun queue(card: FakeCard, mode: ImportMode): ImportQueue {
        configuration()
        return ImportQueue.create(File(root, "import-${System.nanoTime()}"), ImportBatch(libraryId, card.id, mode, card.files.map { ImportItem(it) }))
    }

    private class Sent(val fileName: String, val sha1Hex: String, val fileCreatedAt: String, val fileModifiedAt: String, val content: String, val address: String)

    private class FakeServer : ImmichApi by OkHttpImmichApi() {
        private val assets = mutableMapOf<String, Pair<String, Boolean>>()
        val uploads = mutableListOf<Sent>()
        var failUpload: (String) -> Unit = {}
        var tooLargeFor: (String) -> Long? = { null }
        val reachable = mutableSetOf<String>()

        override suspend fun ping(serverUrl: String, timeoutMillis: Long) = serverUrl in reachable
        var loseUploads = false
        var offline = false
        val unsupported = mutableSetOf<String>()

        fun has(sha1: String, assetId: String, trashed: Boolean = false) {
            assets[sha1] = assetId to trashed
        }

        override suspend fun validateConnection(connection: ImmichConnection) = ServerVersion(3, 1, 0)
        override suspend fun currentUserId(connection: ImmichConnection) = "user"
        override suspend fun keyPermissions(connection: ImmichConnection) = setOf("all")

        override suspend fun checkBulkUpload(connection: ImmichConnection, files: List<ImmichChecksumQuery>): List<ImmichUploadCheck> {
            if (offline) throw ImmichApiException.Connection(IOException("offline"))
            return files.map { query ->
                val existing = assets[query.sha1Hex]
                when {
                    query.sha1Hex in unsupported -> ImmichUploadCheck(query.id, false, ImmichUploadRejection.UNSUPPORTED_FORMAT)
                    existing != null -> ImmichUploadCheck(query.id, false, ImmichUploadRejection.DUPLICATE, existing.first, existing.second)
                    else -> ImmichUploadCheck(query.id, accepted = true)
                }
            }
        }

        val restored = mutableListOf<String>()

        override suspend fun restoreFromTrash(connection: ImmichConnection, assetIds: List<String>) {
            restored += assetIds
            assets.replaceAll { _, (id, trashed) -> id to (trashed && id !in assetIds) }
        }

        val stacks = mutableListOf<List<String>>()
        var stackError: Exception? = null

        override suspend fun createStack(connection: ImmichConnection, assetIds: List<String>): eu.studio742.imago.core.model.ImmichStack {
            stackError?.let { throw it }
            stacks += assetIds
            return eu.studio742.imago.core.model.ImmichStack("stack-${stacks.size}", assetIds.first(), emptyList())
        }

        override suspend fun uploadOriginal(connection: ImmichConnection, original: ImmichOriginalUpload): ImmichUploadResult {
            if (offline) throw ImmichApiException.Connection(IOException("offline"))
            failUpload(original.fileName)
            tooLargeFor(connection.serverUrl)?.let { limit -> if (original.length > limit) throw ImmichApiException.Server(413, "") }
            val content = original.open().use { it.readBytes() }
            uploads += Sent(original.fileName, original.sha1Hex, original.fileCreatedAt, original.fileModifiedAt, String(content), connection.serverUrl)
            val id = "asset-${original.fileName}"
            if (!loseUploads) assets[sha1(content)] = id to false
            return ImmichUploadResult(id, "created")
        }
    }

    private class FakeCard(vararg files: Pair<String, String>, override val id: String = "card-1") : ImportSource {
        private val contents = files.toMap()
        val files = files.map { (name, content) ->
            ImportSourceFile(name, name, "image/jpeg", content.length.toLong(), "2026-11-30T09:00:00Z", "2026-11-30T09:00:01Z")
        }
        var plugged = true
        var unplugWhenReading: String? = null
        val unreadable = mutableSetOf<String>()
        val changeOnSecondRead = mutableMapOf<String, String>()
        private val reads = mutableMapOf<String, Int>()

        override suspend fun isAvailable() = plugged
        override suspend fun list() = files

        override fun open(file: ImportSourceFile): InputStream {
            if (!plugged) throw IOException("card removed")
            if (file.key == unplugWhenReading) {
                plugged = false
                unplugWhenReading = null
                throw IOException("card removed")
            }
            if (file.key in unreadable) throw IOException("cannot read ${file.key}")
            val count = reads.merge(file.key, 1, Int::plus)!!
            val content = if (count >= 2) changeOnSecondRead[file.key] ?: contents.getValue(file.key) else contents.getValue(file.key)
            return content.byteInputStream()
        }
    }

    private companion object {
        const val HOME = "https://home.invalid"
        const val TUNNEL = "https://tunnel.invalid"

        fun sha1(text: String) = sha1(text.toByteArray())
        fun sha1(bytes: ByteArray) = MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
