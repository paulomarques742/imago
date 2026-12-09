package eu.studio742.imago.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which files of a card are the RAW and the JPEG of one shot. */
class ImportPairsTest {
    private fun item(key: String, at: String = "2026-11-30T09:00:00Z") =
        ImportItem(ImportSourceFile(key, key.substringAfterLast('/'), "application/octet-stream", 1, at, at))

    @Test fun theSameNameInTheSameFolderIsAPair() {
        val items = listOf(item("DCIM/100MSDCF/DSC01234.JPG"), item("DCIM/100MSDCF/DSC01234.ARW"), item("DCIM/100MSDCF/DSC01235.JPG"))
        assertEquals(listOf(RawJpegPair(raw = 1, jpeg = 0)), rawJpegPairs(items))
    }

    @Test fun caseDoesNotMatterAndHeifCountsAsTheJpeg() {
        val items = listOf(item("DCIM/IMG_0001.cr3"), item("DCIM/img_0001.HIF"))
        assertEquals(listOf(RawJpegPair(raw = 0, jpeg = 1)), rawJpegPairs(items))
    }

    @Test fun anotherFolderOrAnotherDayIsAnotherShot() {
        assertTrue(rawJpegPairs(listOf(item("DCIM/100/DSC0001.ARW"), item("DCIM/101/DSC0001.JPG"))).isEmpty())
        // The counter went round: the same name, months apart.
        assertTrue(rawJpegPairs(listOf(item("DCIM/DSC0001.ARW"), item("DCIM/DSC0001.JPG", "2027-03-01T10:00:00Z"))).isEmpty())
    }

    @Test fun aFewSecondsApartIsStillTheSameShot() {
        val items = listOf(item("DCIM/DSC0001.ARW", "2026-11-30T09:00:00Z"), item("DCIM/DSC0001.JPG", "2026-11-30T09:00:04Z"))
        assertEquals(1, rawJpegPairs(items).size)
    }

    @Test fun twoRawsOfTheSameNameAreLeftAlone() {
        val items = listOf(item("DCIM/DSC0001.ARW"), item("DCIM/DSC0001.DNG"), item("DCIM/DSC0001.JPG"))
        assertTrue(rawJpegPairs(items).isEmpty())
    }
}
