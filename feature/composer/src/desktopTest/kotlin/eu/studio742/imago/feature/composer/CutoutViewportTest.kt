package eu.studio742.imago.feature.composer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CutoutViewportTest {
    private val view = Size(400f, 600f)
    // A landscape photo fitted to the width, with room above and below.
    private val fitted = Size(400f, 200f)

    @Test
    fun atFirstThePhotoIsCentredAndWhole() {
        val viewport = CutoutViewport()
        assertEquals(Offset(0f, 200f), viewport.origin(view, fitted))
        assertEquals(Offset(.5f, .5f), viewport.toPhoto(Offset(200f, 300f), view, fitted))
        assertFalse(viewport.zoomed)
    }

    @Test
    fun pinchingKeepsThePointUnderTheFingers() {
        val viewport = CutoutViewport()
        // Four times: the photo then covers the view both ways, so nothing has to be pulled back.
        val fingers = Offset(250f, 320f)
        val before = viewport.toPhoto(fingers, view, fitted)
        viewport.transform(view, fitted, fingers, zoomBy = 4f, pan = Offset.Zero)
        assertEquals(4f, viewport.zoom, 0f)
        val after = viewport.toPhoto(fingers, view, fitted)
        assertEquals(before.x, after.x, 1e-4f)
        assertEquals(before.y, after.y, 1e-4f)
        assertTrue(viewport.zoomed)
    }

    @Test
    fun theZoomStaysBetweenWholeAndEightTimes() {
        val viewport = CutoutViewport()
        viewport.transform(view, fitted, Offset(200f, 300f), zoomBy = .2f, pan = Offset.Zero)
        assertEquals(1f, viewport.zoom, 0f)
        viewport.transform(view, fitted, Offset(200f, 300f), zoomBy = 50f, pan = Offset.Zero)
        assertEquals(CUTOUT_MAX_ZOOM, viewport.zoom, 0f)
    }

    @Test
    fun movingStopsAtThePhotosEdgesAndStaysCentredWhereItIsSmaller() {
        val viewport = CutoutViewport()
        viewport.transform(view, fitted, Offset(200f, 300f), zoomBy = 2f, pan = Offset(5000f, 5000f))
        // 800 wide in a 400 view: the left edge stops at the view's; 400 tall in 600: still centred.
        assertEquals(0f, viewport.origin(view, fitted).x, 1e-3f)
        assertEquals(100f, viewport.origin(view, fitted).y, 1e-3f)
        viewport.reset()
        assertEquals(Offset(0f, 200f), viewport.origin(view, fitted))
    }
}
