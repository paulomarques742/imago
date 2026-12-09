package eu.studio742.imago.feature.composer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

/** How far in the cut-out screen lets one go: past this a 2048-pixel photo is all blocks. */
const val CUTOUT_MAX_ZOOM = 8f

/**
 * The cut-out screen's view of the photo: how much it is enlarged, and which point of it sits at the middle of
 * the view, as fractions of the photo. Keeping the middle and not an offset in pixels means turning the phone
 * or resizing the window keeps looking at the same place.
 *
 * [view] is the space the photo is shown in and [fitted] the photo's size fitted into it, at zoom 1.
 */
class CutoutViewport {
    var zoom by mutableStateOf(1f)
        private set
    var focusX by mutableStateOf(.5f)
        private set
    var focusY by mutableStateOf(.5f)
        private set

    val zoomed: Boolean get() = zoom > 1f

    /** Where the photo's top left corner is drawn, in the view. */
    fun origin(view: Size, fitted: Size): Offset =
        Offset(view.width / 2f - focusX * fitted.width * zoom, view.height / 2f - focusY * fitted.height * zoom)

    /** A point of the view as fractions of the photo. */
    fun toPhoto(point: Offset, view: Size, fitted: Size): Offset {
        val origin = origin(view, fitted)
        return Offset((point.x - origin.x) / (fitted.width * zoom), (point.y - origin.y) / (fitted.height * zoom))
    }

    /**
     * Enlarges by [zoomBy] around [centroid], keeping the point of the photo under it there, then moves by [pan],
     * both in view pixels. The photo never leaves a gap at an edge it could cover.
     */
    fun transform(view: Size, fitted: Size, centroid: Offset, zoomBy: Float, pan: Offset) {
        val under = toPhoto(centroid, view, fitted)
        val next = (zoom * zoomBy).coerceIn(1f, CUTOUT_MAX_ZOOM)
        // Where the corner has to be for the same point to stay under the fingers, then where they moved to.
        val originX = centroid.x - under.x * fitted.width * next + pan.x
        val originY = centroid.y - under.y * fitted.height * next + pan.y
        zoom = next
        focusX = clampFocus((view.width / 2f - originX) / (fitted.width * next), view.width, fitted.width * next)
        focusY = clampFocus((view.height / 2f - originY) / (fitted.height * next), view.height, fitted.height * next)
    }

    fun reset() {
        zoom = 1f
        focusX = .5f
        focusY = .5f
    }

    /** Centred when the photo is narrower than the view; otherwise no further than its edges. */
    private fun clampFocus(focus: Float, view: Float, shown: Float): Float {
        if (shown <= view) return .5f
        val half = view / (2f * shown)
        return focus.coerceIn(half, 1f - half)
    }
}
