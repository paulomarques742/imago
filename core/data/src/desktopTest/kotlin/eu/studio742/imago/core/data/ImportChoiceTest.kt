package eu.studio742.imago.core.data

import eu.studio742.imago.core.immich.ImmichApi
import eu.studio742.imago.core.immich.ImmichApiException
import eu.studio742.imago.core.immich.ImmichChecksumQuery
import eu.studio742.imago.core.immich.ImmichOriginalUpload
import eu.studio742.imago.core.immich.ImmichUploadCheck
import eu.studio742.imago.core.immich.ImmichUploadRejection
import eu.studio742.imago.core.immich.ImmichUploadResult
import eu.studio742.imago.core.immich.OkHttpImmichApi
import eu.studio742.imago.core.model.AlbumAddition
import eu.studio742.imago.core.model.ImmichAlbum
import eu.studio742.imago.core.model.ImmichConnection
import eu.studio742.imago.core.model.ServerVersion
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** What happens before an import starts — the marks of the choice — and the album it fills. */
class ImportChoiceTest {
    private lateinit var root: File
    private val server = Server()
    private lateinit var configuration: EncryptedConfigurationRepository
    private lateinit var libraryId: String

    @Before fun setUp() = runBlocking {
        root = Files.createTempDirectory("imago-import-choice").toFile()
        val values = mutableMapOf<String, String>()
        configuration = EncryptedConfigurationRepository(
            object : SecurePreferences {
                override fun getString(key: String) = values[key]
                override fun write(changes: Map<String, String?>): Boolean {
                    changes.forEach { (key, value) -> if (value == null) values.remove(key) else values[key] = value }
                    return true
                }
            },
            server,
        )
        configuration.saveLibrary(null, "Home", "https://home.invalid", "key")
        libraryId = configuration.libraries.value.last().id
    }

    @After fun tearDown() {
        root.deleteRecursively()
    }

    @Test fun theScanMarksWhatTheServerHasInBatches() = runBlocking {
        val card = Card((1..60).map { "f$it.jpg" to "content $it" })
        server.has(sha1("content 2"))
        server.has(sha1("content 3"), trashed = true)
        val batches = mutableListOf<Map<String, ScannedFile>>()

        ImportScanner(configuration, server).scan(libraryId, card, card.files) { batches += it }

        assertEquals(listOf(50, 10), batches.map { it.size })
        val all = batches.reduce { a, b -> a + b }
        assertTrue(all.getValue("f2.jpg").onServer)
        // In the trash is not on the server for the choice: it is not in the library.
        assertEquals(false, all.getValue("f3.jpg").onServer)
        assertEquals(sha1("content 1"), all.getValue("f1.jpg").sha1)
    }

    @Test fun withoutNetworkTheScanStopsQuietly() = runBlocking {
        val card = Card(listOf("a.jpg" to "alpha"))
        server.offline = true
        val batches = mutableListOf<Map<String, ScannedFile>>()

        ImportScanner(configuration, server).scan(libraryId, card, card.files) { batches += it }

        assertTrue(batches.isEmpty())
    }

    @Test fun whatAScanReadIsNotReadAgainWhenSentFromTheSource() = runBlocking {
        val card = Card(listOf("a.jpg" to "alpha", "b.jpg" to "bravo"))
        val scanned = mutableMapOf<String, ScannedFile>()
        ImportScanner(configuration, server).scan(libraryId, card, card.files) { scanned += it }

        val queue = ImportQueue.begin(root, libraryId, card.id, ImportMode.DIRECT, ImportDestination.Library, card.files, scanned)
        val run = MediaImporter(configuration, server, { Long.MAX_VALUE }, { null }).run(queue, card)

        assertTrue(run is ImportRun.Finished)
        // Once for the marks, once for the upload; never a third time for the SHA-1.
        assertEquals(mapOf("a.jpg" to 2, "b.jpg" to 2), card.reads)
    }

    @Test fun earlierImportsMarkTheSameFilesAtOnce() = runBlocking {
        val card = Card(listOf("a.jpg" to "alpha", "b.jpg" to "bravo"))
        val first = ImportQueue.begin(root, libraryId, card.id, ImportMode.DIRECT, ImportDestination.Library, card.files.take(1))
        MediaImporter(configuration, server, { Long.MAX_VALUE }, { null }).run(first, card)
        val history = ImportHistory(root)

        // While the first import is still open, and after its summary is closed.
        assertEquals(setOf("a.jpg"), history.knownOnServer(libraryId, card.id, card.files))
        history.archive(first)
        assertTrue(!first.directory.exists())
        assertEquals(setOf("a.jpg"), history.knownOnServer(libraryId, card.id, card.files))

        // Another card with a file of the same name is another file.
        assertEquals(emptySet<String>(), history.knownOnServer(libraryId, "other-card", card.files))
        // The same name with another size is another file too: the card was formatted and reused.
        val reused = listOf(card.files[0].copy(size = 99))
        assertEquals(emptySet<String>(), history.knownOnServer(libraryId, card.id, reused))
        // In another library — the device, or another server — it is not there.
        assertEquals(emptySet<String>(), history.knownOnServer("device", card.id, card.files))
    }

    @Test fun aNewAlbumIsCreatedOnceAndFilledAsFilesArrive() = runBlocking {
        val card = Card(listOf("a.jpg" to "alpha", "b.jpg" to "bravo"))
        server.has(sha1("bravo"))
        val queue = ImportQueue.begin(root, libraryId, card.id, ImportMode.DIRECT, ImportDestination.NewAlbum("Azores 2026"), card.files)

        importer().run(queue, card)
        // A second pass adds nothing twice and creates nothing again.
        importer().run(checkNotNull(ImportQueue.open(queue.directory)), card)

        assertEquals(listOf("create Azores 2026 [asset-a.jpg, existing-${sha1("bravo")}]"), server.albumCalls)
        assertEquals(ImportDestination.NewAlbum("Azores 2026", "album-1"), checkNotNull(ImportQueue.open(queue.directory)).batch.destination)
    }

    @Test fun withoutAlbumPermissionTheFilesStayInTheLibraryAndTheSummarySaysSo() = runBlocking {
        val card = Card(listOf("a.jpg" to "alpha"))
        server.albumFailure = ImmichApiException.MissingPermission(listOf("albumAsset.create"))
        val queue = ImportQueue.begin(root, libraryId, card.id, ImportMode.DIRECT, ImportDestination.Album("album-9"), card.files)

        val run = importer().run(queue, card)

        assertTrue(run is ImportRun.Finished)
        assertTrue(run.summary.safeToFormat)
        assertEquals(ImportAlbumProblem.MISSING_PERMISSION, run.summary.albumProblem)
    }

    @Test fun anAlbumDeletedOnTheServerIsNotAskedAgain() = runBlocking {
        val card = Card(listOf("a.jpg" to "alpha"))
        server.albumFailure = ImmichApiException.Server(400, "album not found")
        val queue = ImportQueue.begin(root, libraryId, card.id, ImportMode.DIRECT, ImportDestination.Album("gone"), card.files)

        importer().run(queue, card)
        server.albumFailure = null
        server.albumCalls.clear()
        val again = importer().run(queue, card)

        assertEquals(ImportAlbumProblem.ALBUM_GONE, again.summary.albumProblem)
        assertTrue(server.albumCalls.isEmpty())
    }

    @Test fun whenTheAlbumComesBackOnlineItIsFilledOnTheNextPass() = runBlocking {
        val card = Card(listOf("a.jpg" to "alpha"))
        server.albumFailure = ImmichApiException.Connection(IOException("offline"))
        val queue = ImportQueue.begin(root, libraryId, card.id, ImportMode.DIRECT, ImportDestination.Album("album-9"), card.files)

        val first = importer().run(queue, card)
        assertNull(first.summary.albumProblem)
        server.albumFailure = null
        importer().run(queue, card)

        assertEquals(listOf("add album-9 [asset-a.jpg]"), server.albumCalls)
        assertTrue(queue.items.all { it.inAlbum })
    }

    private fun importer() = MediaImporter(configuration, server, { Long.MAX_VALUE }, { null })

    private class Card(contents: List<Pair<String, String>>, override val id: String = "card-1") : ImportSource {
        private val byKey = contents.toMap()
        val files = contents.map { (name, content) ->
            ImportSourceFile(name, name, "image/jpeg", content.length.toLong(), "2026-11-30T09:00:00Z", "2026-11-30T09:00:00Z")
        }
        val reads = mutableMapOf<String, Int>()

        override suspend fun isAvailable() = true
        override suspend fun list() = files
        override fun open(file: ImportSourceFile): InputStream {
            reads.merge(file.key, 1, Int::plus)
            return byKey.getValue(file.key).byteInputStream()
        }
    }

    private class Server : ImmichApi by OkHttpImmichApi() {
        private val assets = mutableMapOf<String, Pair<String, Boolean>>()
        var offline = false
        val albumCalls = mutableListOf<String>()
        var albumFailure: Exception? = null

        fun has(sha1: String, trashed: Boolean = false) {
            assets[sha1] = "existing-$sha1" to trashed
        }

        override suspend fun validateConnection(connection: ImmichConnection) = ServerVersion(3, 1, 0)
        override suspend fun currentUserId(connection: ImmichConnection) = "user"
        override suspend fun keyPermissions(connection: ImmichConnection) = setOf("all")

        override suspend fun checkBulkUpload(connection: ImmichConnection, files: List<ImmichChecksumQuery>): List<ImmichUploadCheck> {
            if (offline) throw ImmichApiException.Connection(IOException("offline"))
            return files.map { query ->
                assets[query.sha1Hex]?.let { (id, trashed) -> ImmichUploadCheck(query.id, false, ImmichUploadRejection.DUPLICATE, id, trashed) }
                    ?: ImmichUploadCheck(query.id, accepted = true)
            }
        }

        override suspend fun uploadOriginal(connection: ImmichConnection, original: ImmichOriginalUpload): ImmichUploadResult {
            val bytes = original.open().use { it.readBytes() }
            val id = "asset-${original.fileName}"
            assets[sha1(bytes)] = id to false
            return ImmichUploadResult(id, "created")
        }

        override suspend fun createAlbum(connection: ImmichConnection, name: String, assetIds: List<String>): ImmichAlbum {
            albumFailure?.let { throw it }
            albumCalls += "create $name $assetIds"
            return ImmichAlbum("album-1", name, "", null, assetIds.size, null, null, shared = false)
        }

        override suspend fun addToAlbum(connection: ImmichConnection, albumId: String, assetIds: List<String>): AlbumAddition {
            albumFailure?.let { throw it }
            albumCalls += "add $albumId $assetIds"
            return AlbumAddition(assetIds.size, 0, 0)
        }
    }

    private companion object {
        fun sha1(text: String) = sha1(text.toByteArray())
        fun sha1(bytes: ByteArray) = MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
