package eu.studio742.imago.core.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** An import into the device's own photos: nothing is shown until it is whole and the same as at the source. */
class DeviceImporterTest {
    private lateinit var root: File
    private val device = Device()

    @Before fun setUp() {
        root = Files.createTempDirectory("imago-device-import").toFile()
    }

    @After fun tearDown() {
        root.deleteRecursively()
    }

    private fun begin(card: Card, destination: ImportDestination = ImportDestination.Library) =
        ImportQueue.begin(root, "device", card.id, ImportMode.DIRECT, destination, card.files)

    @Test fun filesAreCopiedCheckedAndThenShownInTheAppFolder() = runBlocking {
        val card = Card(listOf("a.jpg" to "alpha", "b.mp4" to "bravo"))
        val queue = begin(card)

        val run = DeviceImporter(device).run(queue, card)

        assertTrue(run is ImportRun.Finished)
        assertTrue(run.summary.safeToFormat)
        assertEquals(listOf("Pictures/IMAGO/a.jpg", "Pictures/IMAGO/b.mp4"), device.published())
        assertEquals("bravo", device.contentOf("Pictures/IMAGO/b.mp4"))
    }

    @Test fun aCopyThatReadsBackDifferentlyIsNeverShownAndIsTriedAgain() = runBlocking {
        val card = Card(listOf("a.jpg" to "alpha"))
        device.corruptNextWrite = true
        val queue = begin(card)

        val first = DeviceImporter(device).run(queue, card)
        assertTrue(first is ImportRun.Unfinished)
        assertEquals(ImportState.FAILED_RETRYING, queue.items.single().state)
        assertTrue(device.published().isEmpty())
        assertTrue("The bad copy is deleted", device.entries.isEmpty())

        val second = DeviceImporter(device).run(queue, card)
        assertTrue(second is ImportRun.Finished)
        assertEquals(listOf("Pictures/IMAGO/a.jpg"), device.published())
    }

    @Test fun aCopyLeftHalfWrittenByAKilledProcessIsDeletedAndMadeAgain() = runBlocking {
        val card = Card(listOf("a.jpg" to "alpha"))
        val queue = begin(card)
        val leftover = checkNotNull(device.create("Pictures/IMAGO/", card.files.single()))
        device.write(leftover).use { it.write("alp".toByteArray()) }
        queue.update(0) { it.copy(state = ImportState.UPLOADING, assetId = leftover) }

        val run = DeviceImporter(device).run(queue, card)

        assertTrue(run is ImportRun.Finished)
        assertTrue(leftover !in device.entries)
        assertEquals(listOf("Pictures/IMAGO/a.jpg"), device.published())
        assertEquals("alpha", device.contentOf("Pictures/IMAGO/a.jpg"))
    }

    @Test fun unpluggedHalfwayTheRestWaitsAndNothingHalfIsShown() = runBlocking {
        val card = Card(listOf("a.jpg" to "alpha", "b.jpg" to "bravo", "c.jpg" to "charlie"), unplugWhenReading = "b.jpg")
        val queue = begin(card)

        val run = DeviceImporter(device).run(queue, card)

        assertTrue(run is ImportRun.Unfinished)
        assertEquals(listOf(ImportState.CONFIRMED, ImportState.WAITING_SOURCE, ImportState.WAITING_SOURCE), queue.items.map { it.state })
        assertEquals(listOf("Pictures/IMAGO/a.jpg"), device.published())
        assertEquals(1, device.entries.size)

        card.plugged = true
        assertTrue(DeviceImporter(device).run(queue, card) is ImportRun.Finished)
        assertEquals(3, device.published().size)
    }

    @Test fun withoutSpaceItStopsBeforeFillingTheDevice() = runBlocking {
        val card = Card(listOf("a.jpg" to "alpha"))
        device.space = 100
        val queue = begin(card)

        val run = DeviceImporter(device).run(queue, card)

        assertTrue(run is ImportRun.Unfinished && run.outOfSpace)
        assertEquals(ImportState.PENDING, queue.items.single().state)
        assertTrue(device.entries.isEmpty())
    }

    @Test fun aNewAlbumIsAFolderOfItsNameAndAGoneAlbumFallsBackToTheAppFolder() = runBlocking {
        val card = Card(listOf("a.jpg" to "alpha"))
        DeviceImporter(device).run(begin(card, ImportDestination.NewAlbum("Azores 2026")), card)
        assertEquals(listOf("Pictures/Azores 2026/a.jpg"), device.published())

        val other = Card(listOf("b.jpg" to "bravo"), id = "card-2")
        val queue = begin(other, ImportDestination.Album("gone"))
        val run = DeviceImporter(device).run(queue, other)
        assertEquals(ImportAlbumProblem.ALBUM_GONE, run.summary.albumProblem)
        assertTrue("Pictures/IMAGO/b.jpg" in device.published())

        device.folders["external:42"] = "Pictures/Trip/"
        val third = Card(listOf("c.jpg" to "charlie"), id = "card-3")
        DeviceImporter(device).run(begin(third, ImportDestination.Album("external:42")), third)
        assertTrue("Pictures/Trip/c.jpg" in device.published())
    }

    @Test fun aKindOfFileTheDeviceRefusesIsSettledAsUnsupported() = runBlocking {
        val card = Card(listOf("a.xyz" to "alpha", "b.jpg" to "bravo"))
        val queue = begin(card)

        val run = DeviceImporter(device).run(queue, card)

        assertTrue(run is ImportRun.Finished)
        assertEquals(ImportState.UNSUPPORTED, queue.items[0].state)
        assertTrue(!run.summary.safeToFormat)
    }

    @Test fun theRawAndTheJpegOfAShotAreStackedOnTheDeviceWithTheRawOnTop() = runBlocking {
        val card = Card(listOf("DSC0001.JPG" to "jpeg", "DSC0001.ARW" to "raw", "DSC0002.JPG" to "alone"))
        val stacks = mutableListOf<List<String>>()
        val queue = begin(card)

        DeviceImporter(device) { stacks += it }.run(queue, card)

        val raw = queue.items.single { it.file.fileName == "DSC0001.ARW" }.assetId
        val jpeg = queue.items.single { it.file.fileName == "DSC0001.JPG" }.assetId
        assertEquals(listOf(listOf(raw, jpeg)), stacks)

        // A further pass does not stack them again.
        DeviceImporter(device) { stacks += it }.run(queue, card)
        assertEquals(1, stacks.size)
    }

    @Test fun aPairWithOneFileWaitingIsStackedOnThePassThatBringsIt() = runBlocking {
        val card = Card(listOf("DSC0001.JPG" to "jpeg", "DSC0001.ARW" to "raw"), unplugWhenReading = "DSC0001.ARW")
        val stacks = mutableListOf<List<String>>()
        val queue = begin(card)

        DeviceImporter(device) { stacks += it }.run(queue, card)
        assertTrue(stacks.isEmpty())

        card.plugged = true
        DeviceImporter(device) { stacks += it }.run(queue, card)
        assertEquals(1, stacks.size)
    }

    @Test fun aStackThatFailsLeavesThePhotosInAndSaysSo() = runBlocking {
        val card = Card(listOf("DSC0001.ARW" to "raw", "DSC0001.JPG" to "jpeg"))

        val run = DeviceImporter(device) { throw IllegalStateException("no catalogue") }.run(begin(card), card)

        assertTrue(run is ImportRun.Finished)
        assertTrue(run.summary.safeToFormat)
        assertEquals(ImportStackProblem.FAILED, run.summary.stackProblem)
    }

    private class Card(
        contents: List<Pair<String, String>>,
        override val id: String = "card-1",
        private var unplugWhenReading: String? = null,
    ) : ImportSource {
        private val byKey = contents.toMap()
        var plugged = true
        val files = contents.map { (name, content) ->
            ImportSourceFile(name, name, "image/jpeg", content.length.toLong(), "2026-11-30T09:00:00Z", "2026-11-30T09:00:00Z")
        }

        override suspend fun isAvailable() = plugged
        override suspend fun list() = files
        override fun open(file: ImportSourceFile): InputStream {
            if (!plugged) throw IOException("unplugged")
            if (file.key == unplugWhenReading) {
                unplugWhenReading = null
                plugged = false
                throw IOException("unplugged")
            }
            return byKey.getValue(file.key).byteInputStream()
        }
    }

    private class Device : DeviceMediaWriter {
        class Entry(val path: String, var bytes: ByteArray = ByteArray(0), var published: Boolean = false)

        val entries = linkedMapOf<String, Entry>()
        val folders = mutableMapOf<String, String>()
        var space = Long.MAX_VALUE
        var corruptNextWrite = false
        private var next = 0

        fun published() = entries.values.filter { it.published }.map { it.path }
        fun contentOf(path: String) = entries.values.single { it.path == path }.bytes.decodeToString()

        override suspend fun folderOf(albumId: String) = folders[albumId]

        override fun create(folder: String, file: ImportSourceFile): String? {
            if (file.fileName.endsWith(".xyz")) return null
            return "entry-${next++}".also { entries[it] = Entry(folder + file.fileName) }
        }

        override fun write(id: String): OutputStream = object : ByteArrayOutputStream() {
            override fun close() {
                val written = toByteArray()
                if (corruptNextWrite && written.isNotEmpty()) {
                    corruptNextWrite = false
                    written[0] = (written[0] + 1).toByte()
                }
                entries.getValue(id).bytes = written
            }
        }

        override fun read(id: String): InputStream = ByteArrayInputStream(entries.getValue(id).bytes)
        override fun publish(id: String) { entries.getValue(id).published = true }
        override fun delete(id: String) { entries.remove(id) }
        override fun usableSpace() = space
    }
}
