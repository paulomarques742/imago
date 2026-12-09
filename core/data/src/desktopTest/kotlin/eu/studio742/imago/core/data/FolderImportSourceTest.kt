package eu.studio742.imago.core.data

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** A card or a folder of the computer, found again by its id after the app restarts. */
class FolderImportSourceTest {
    private lateinit var card: File

    @Before fun setUp() {
        card = Files.createTempDirectory("imago-card").toFile()
        File(card, "DCIM/100MSDCF").mkdirs()
        File(card, "DCIM/100MSDCF/DSC0001.JPG").writeText("jpeg")
        File(card, "DCIM/100MSDCF/DSC0001.ARW").writeText("raw")
        File(card, "notes.txt").writeText("not a photo")
    }

    @After fun tearDown() {
        card.deleteRecursively()
    }

    @Test fun listsThePhotosByTheirPathInsideTheFolder() = runBlocking {
        val files = FolderImportSource(card).list()

        assertEquals(setOf("DCIM/100MSDCF/DSC0001.JPG", "DCIM/100MSDCF/DSC0001.ARW"), files.map { it.key }.toSet())
        val jpeg = files.single { it.fileName == "DSC0001.JPG" }
        assertEquals("image/jpeg", jpeg.mimeType)
        assertEquals("jpeg", FolderImportSource(card).open(jpeg).use { it.readBytes().decodeToString() })
    }

    @Test fun theIdFindsTheSameFolderAgainAndNothingOnceItIsGone() = runBlocking {
        val id = FolderImportSource(card).id
        if (System.getProperty("os.name").startsWith("Windows")) assertTrue(id, id.startsWith("volume:"))

        val again = FolderImportSource.fromId(id)
        assertNotNull(again)
        assertEquals(2, again!!.list().size)

        card.deleteRecursively()
        assertNull(FolderImportSource.fromId(id))
    }

    @Test fun onlyPhotosThatAreCheapToDecodeGetATile() = runBlocking {
        val source = FolderImportSource(card)
        val files = source.list()
        assertNotNull(source.thumbnailModel(files.single { it.fileName.endsWith("JPG") }))
        assertNull(source.thumbnailModel(files.single { it.fileName.endsWith("ARW") }))
    }
}
