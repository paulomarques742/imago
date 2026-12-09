package eu.studio742.imago.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportSourceFilesTest {
    /** A card as a Sony camera leaves it: photos in DCIM, videos and their thumbnails under PRIVATE. */
    private val card = mapOf(
        "root" to listOf(dir("DCIM"), dir("PRIVATE"), dir(".Trashes"), file("root/notes.txt", "text/plain", 10, 1)),
        "DCIM" to listOf(dir("100MSDCF")),
        "100MSDCF" to listOf(
            file("100MSDCF/DSC00002.ARW", "application/octet-stream", 50, 2_000),
            file("100MSDCF/DSC00002.JPG", "image/jpeg", 20, 2_000),
            file("100MSDCF/DSC00001.JPG", "image/jpeg", 20, 1_000),
            file("100MSDCF/._DSC00001.JPG", "image/jpeg", 4, 1_000),
            file("100MSDCF/EMPTY.JPG", "image/jpeg", 0, 1_000),
        ),
        "PRIVATE" to listOf(dir("M4ROOT")),
        "M4ROOT" to listOf(dir("CLIP"), dir("THMBNL"), dir("BROKEN")),
        "CLIP" to listOf(file("CLIP/C0001.MP4", null, 900, 3_000), file("CLIP/C0001M01.XML", "text/xml", 3, 3_000)),
        "THMBNL" to listOf(file("THMBNL/C0001T01.JPG", "image/jpeg", 5, 3_000)),
        ".Trashes" to listOf(file(".Trashes/old.JPG", "image/jpeg", 5, 1)),
    )

    @Test fun findsThePhotosAndVideosOfACardOldestFirst() {
        val files = walkImportSource("root") { folder ->
            if (folder == "BROKEN") throw IllegalStateException("unreadable folder")
            card[folder].orEmpty()
        }

        assertEquals(
            listOf("100MSDCF/DSC00001.JPG", "100MSDCF/DSC00002.ARW", "100MSDCF/DSC00002.JPG", "CLIP/C0001.MP4"),
            files.map { it.key },
        )
        val raw = files[1]
        assertEquals("DSC00002.ARW", raw.fileName)
        assertEquals("application/octet-stream", raw.mimeType)
        assertEquals(50, raw.size)
        assertEquals("1970-01-01T00:00:02Z", raw.capturedAt)
        assertEquals(raw.capturedAt, raw.modifiedAt)
        // A video the provider gave no type: the extension is enough, and Immich decides by it too.
        assertEquals("application/octet-stream", files[3].mimeType)
    }

    @Test fun theCountGrowsWithEachPhotoOrVideoFound() {
        val counts = mutableListOf<Int>()
        walkImportSource("root", onFound = { counts += it }) { folder -> card[folder].orEmpty() }

        assertEquals(listOf(1, 2, 3, 4), counts)
    }

    @Test fun aFolderSeenTwiceIsWalkedOnce() {
        var visits = 0
        walkImportSource("root") { folder ->
            visits++
            if (folder == "root") listOf(dir("a"), dir("a")) else emptyList()
        }

        assertEquals(2, visits)
    }

    @Test fun whatCountsAsAPhotoOrAVideo() {
        assertTrue(isImportable("IMG_0001.HEIC", null))
        assertTrue(isImportable("DSCF0001.RAF", "application/octet-stream"))
        assertTrue(isImportable("anything", "video/mp4"))
        assertTrue(isImportable("P1000001.RW2", null))
        assertFalse(isImportable("C0001M01.XML", "text/xml"))
        assertFalse(isImportable("DSC00001.ARW.xmp", null))
        assertFalse(isImportable("GOPR0001.THM", null))
    }

    private fun dir(name: String) = SourceEntry(name, name.substringAfterLast('/'), "vnd.android.document/directory", 0, 0, isDirectory = true)

    private fun file(key: String, mime: String?, size: Long, modified: Long) =
        SourceEntry(key, key.substringAfterLast('/'), mime, size, modified, isDirectory = false)
}
