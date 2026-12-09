package eu.studio742.imago.core.data

import eu.studio742.imago.core.model.AssetReference
import eu.studio742.imago.core.model.DEVICE_LIBRARY_ID
import eu.studio742.imago.core.model.LibrarySource
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StickerStorageTest {
    private val device = LibrarySource(DEVICE_LIBRARY_ID, "Device")
    private val home = LibrarySource("home", "Home", listOf("https://home.invalid"), apiKey = "k")
    private val work = LibrarySource("work", "Work", listOf("https://work.invalid"), apiKey = "k")
    private val noKey = LibrarySource("nokey", "No key", listOf("https://nokey.invalid"))

    private fun from(library: String) = AssetReference(library, "42").encode()

    @Test
    fun aServerPhotosStickerGoesBackToItsServer() {
        assertEquals("work", stickerLibrary(listOf(device, home, work), from("work"), lastExportLibraryId = "home"))
    }

    @Test
    fun aDevicePhotosStickerGoesToTheLastExportsServerOrTheFirst() {
        assertEquals("work", stickerLibrary(listOf(device, home, work), from(DEVICE_LIBRARY_ID), lastExportLibraryId = "work"))
        assertEquals("home", stickerLibrary(listOf(device, home, work), from(DEVICE_LIBRARY_ID), lastExportLibraryId = null))
    }

    @Test
    fun withoutAConnectedServerItStaysOnTheDevice() {
        assertNull(stickerLibrary(listOf(device), from(DEVICE_LIBRARY_ID), null))
        assertNull(stickerLibrary(listOf(device, noKey), from("nokey"), "nokey"))
    }

    @Test
    fun theChecksumIsImmichsSha1InBase64() {
        val file = File.createTempFile("sticker", ".png").apply { writeText("abc"); deleteOnExit() }
        assertEquals("qZk+NkcGgWq6PiVxeFDCbJzQ2J0=", sha1Base64(file))
    }

    @Test
    fun onDesktopItGoesBesideItsPhotoOrIntoTheFirstFolder() {
        val first = Files.createTempDirectory("library-a")
        val second = Files.createTempDirectory("library-b")
        val inner = Files.createDirectories(second.resolve("trip"))
        val photo = Files.createFile(inner.resolve("beach.jpg"))
        val roots = listOf(first, second)
        val near = AssetReference(DEVICE_LIBRARY_ID, photo.toUri().toString()).encode()
        assertEquals(inner, FolderPhotoSaver.targetFolder(roots, near))
        assertEquals(first, FolderPhotoSaver.targetFolder(roots, null))
        assertEquals(first, FolderPhotoSaver.targetFolder(roots, from("home")))
        assertNull(FolderPhotoSaver.targetFolder(emptyList(), near))
    }
}
