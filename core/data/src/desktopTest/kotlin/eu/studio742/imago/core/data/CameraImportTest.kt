package eu.studio742.imago.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A camera read over a cable is the same source on every connection, and its serial number is not kept. */
class CameraImportTest {
    @Test fun theSameCameraHasTheSameIdOnEveryConnection() {
        assertEquals(cameraSourceId(0x054c, 0x0e78, "0123456789"), cameraSourceId(0x054c, 0x0e78, " 0123456789 "))
    }

    @Test fun anotherCameraOfTheSameModelIsAnotherSource() {
        assertNotEquals(cameraSourceId(0x054c, 0x0e78, "0123456789"), cameraSourceId(0x054c, 0x0e78, "9876543210"))
    }

    @Test fun theSerialNumberIsNotKeptInTheId() {
        val id = cameraSourceId(0x054c, 0x0e78, "0123456789")
        assertFalse(id.contains("0123456789"))
    }

    @Test fun theModelIsReadBackToFindTheCameraAmongThosePluggedIn() {
        assertEquals(0x054c to 0x0e78, cameraModelOf(cameraSourceId(0x054c, 0x0e78, "0123456789")))
        assertEquals(0x04a9 to 0x32b4, cameraModelOf(cameraSourceId(0x04a9, 0x32b4, null)))
        assertNull(cameraModelOf("tree:com.android.externalstorage.documents/1234-5678:DCIM"))
    }

    @Test fun twoPreviewsOfTheSameFileAreTheSameRequest() {
        assertEquals(CameraThumbnail("camera:a", "0001/DCIM/a.jpg") { null }, CameraThumbnail("camera:a", "0001/DCIM/a.jpg") { ByteArray(1) })
        assertNotEquals(CameraThumbnail("camera:a", "0001/DCIM/a.jpg") { null }, CameraThumbnail("camera:b", "0001/DCIM/a.jpg") { null })
    }
}
