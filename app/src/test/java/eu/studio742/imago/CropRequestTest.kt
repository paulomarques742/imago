package eu.studio742.imago

import eu.studio742.imago.core.model.CropRect
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CropRequestTest {
    private fun read(vararg extras: Pair<String, Any?>) = CropRequest.read(mapOf(*extras)::get)

    // What Fossify Contacts sends for a contact's photo.
    @Test
    fun aContactsPhotoIsASquareOfTheSizeAsked() {
        val request = read("crop" to "true", "aspectX" to 1, "aspectY" to 1, "outputX" to 512, "outputY" to 512, "scale" to "true")
        assertEquals(1f, request.ratio!!, 0f)
        assertEquals(512 to 512, cropOutputSize(1800, 1800, request, inResult = false))
        assertFalse(request.returnData)
        assertEquals(CropFormat.JPEG, request.format)
    }

    @Test
    fun extrasAreReadWhicheverTypeTheAppUsed() {
        val request = read("aspectX" to "3", "aspectY" to 2L, "return-data" to "TRUE", "outputFormat" to "png")
        assertEquals(1.5f, request.ratio!!, 0.0001f)
        assertTrue(request.returnData)
        assertEquals(CropFormat.PNG, request.format)
        assertTrue(read("return-data" to true).returnData)
    }

    @Test
    fun anOutputSizeAloneStillHoldsTheFrameToItsShape() {
        assertEquals(2f, read("outputX" to 200, "outputY" to 100).ratio!!, 0f)
    }

    @Test
    fun withNothingAskedTheFrameIsFreeAndTheCropKeepsItsPixels() {
        val request = read()
        assertNull(request.ratio)
        assertNull(read("aspectX" to 0, "aspectY" to 1).ratio)
        assertEquals(1234 to 987, cropOutputSize(1234, 987, request, inResult = false))
    }

    @Test
    fun oneOutputSideKeepsTheCropsShape() {
        assertEquals(300 to 200, cropOutputSize(1500, 1000, read("outputX" to 300), inResult = false))
    }

    @Test
    fun aBitmapInTheResultIsKeptSmallEnoughToCross() {
        val (width, height) = cropOutputSize(4000, 2000, read("return-data" to true), inResult = true)
        assertEquals(MAX_RETURN_DATA_SIDE, width)
        assertEquals(MAX_RETURN_DATA_SIDE / 2, height)
        assertEquals(96 to 96, cropOutputSize(800, 800, read("outputX" to 96, "outputY" to 96), inResult = true))
    }

    @Test
    fun thePhotoIsDecodedNoLargerThanTheOutputNeeds() {
        val square = CropRect(0.125f, 0f, 0.75f, 1f)
        // 3000 px of crop for 512 px of output: down to 750, a quarter, and no further.
        assertEquals(4, cropSampleSize(4000, 3000, square, read("outputX" to 512, "outputY" to 512)))
        // No output size: the crop's own pixels.
        assertEquals(1, cropSampleSize(4000, 3000, square, read()))
    }

    @Test
    fun aVeryLargePhotoIsNeverDecodedWhole() {
        val sample = cropSampleSize(10000, 8000, CropRect(), read())
        assertTrue((10000L / sample) * (8000L / sample) <= MAX_CROP_DECODE_PIXELS)
        assertEquals(2, sample)
    }

    @Test
    fun theCropInPixelsStaysInsideThePhoto() {
        assertArrayEquals(intArrayOf(100, 0, 600, 600), cropPixels(800, 600, CropRect(0.125f, 0f, 0.75f, 1f)))
        assertArrayEquals(intArrayOf(799, 599, 1, 1), cropPixels(800, 600, CropRect(1f, 1f, 0f, 0f)))
    }
}
