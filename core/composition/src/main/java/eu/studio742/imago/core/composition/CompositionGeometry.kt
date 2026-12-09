package eu.studio742.imago.core.composition

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

fun CompositionElement.crossedBoundaries(): Set<Int> {
    if (this is CompositionElement.Video) return emptySet()
    val start = transform.bounds.x
    val end = transform.bounds.right
    if (end <= start) return emptySet()
    return (1 until end.toInt() + 1).filterTo(mutableSetOf()) { boundary ->
        start < boundary && end > boundary
    }
}

fun CompositionProject.canReorderPage(pageIndex: Int): Boolean =
    pageIndex in pages.indices && elements.none { pageIndex in it.crossedBoundaries() || pageIndex + 1 in it.crossedBoundaries() } &&
        layouts.none { it.crossesBoundary(pageIndex, format.aspectRatio) || it.crossesBoundary(pageIndex + 1, format.aspectRatio) }

data class PageSlice(val sourceLeft: Float, val sourceRight: Float)

fun pageSlice(pageIndex: Int): PageSlice = PageSlice(pageIndex.toFloat(), pageIndex + 1f)

fun NormalizedRect.intersectionWithPage(pageIndex: Int): NormalizedRect? {
    val left = max(x, pageIndex.toFloat())
    val right = min(this.right, pageIndex + 1f)
    val top = max(y, 0f)
    val bottom = min(this.bottom, 1f)
    if (right <= left || bottom <= top) return null
    return NormalizedRect(left - pageIndex, top, right - left, bottom - top)
}

fun snapCoordinate(value: Float, candidates: Iterable<Float>, threshold: Float = 0.012f): Float =
    candidates.minByOrNull { abs(value - it) }?.takeIf { abs(value - it) <= threshold } ?: value

/** No element can get smaller than this, as a fraction of the page. */
const val MIN_ELEMENT_SIZE = .05f

/** The maximum background blur. */
const val MAX_BACKGROUND_BLUR = 48f

/**
 * How much the image is reduced to simulate a blur of radius [radius].
 *
 * It lives here, and not in the interface, because it is the only thing that makes the preview and
 * the exported file agree. The exporter always reduced by 1/24 and ignored the radius, so changing
 * the blur had no effect at all on the output.
 */
fun backgroundBlurDivisor(radius: Float): Int {
    if (!radius.isFinite()) return 1
    return Math.round(radius.coerceIn(0f, MAX_BACKGROUND_BLUR) / 2f).coerceAtLeast(1)
}

/** A continuous element can span the whole project, and the maximum is [MAX_COMPOSITION_PAGES]. */
const val MAX_ELEMENT_SIZE = MAX_COMPOSITION_PAGES.toFloat()

/**
 * Fits the rectangle on the canvas, never throwing.
 *
 * The order matters and is the reason this function exists: **size first, only then position**.
 * The previous code limited the width against `pages.size - x`, which inverts the range as soon as
 * the element nears the edge — and `coerceIn` with the minimum above the maximum throws
 * `IllegalArgumentException`. A drawing made at the page's footer is born with `y ≈ .98`, so a
 * single tap on "+ size" was enough to kill the app. Limiting the size first always leaves
 * `pageCount - width` and `1 - height` non-negative, and the position fits by construction.
 */
fun NormalizedRect.clampedToCanvas(pageCount: Int, minSize: Float = MIN_ELEMENT_SIZE): NormalizedRect {
    val pages = pageCount.coerceAtLeast(1).toFloat()
    val safeMin = minSize.coerceIn(.001f, 1f)
    val clampedWidth = width.orFallback(safeMin).coerceIn(safeMin, pages)
    val clampedHeight = height.orFallback(safeMin).coerceIn(safeMin, 1f)
    return NormalizedRect(
        x = x.orFallback(0f).coerceIn(0f, pages - clampedWidth),
        y = y.orFallback(0f).coerceIn(0f, 1f - clampedHeight),
        width = clampedWidth,
        height = clampedHeight,
    )
}

/**
 * Fits an initial placement within one page. Interactive editing uses [editableBounds] instead.
 */
fun NormalizedRect.confinedToPage(pageIndex: Int, minSize: Float = MIN_ELEMENT_SIZE): NormalizedRect {
    val page = pageIndex.coerceAtLeast(0).toFloat()
    val safeMin = minSize.coerceIn(.001f, 1f)
    val clampedWidth = width.orFallback(safeMin).coerceIn(safeMin, 1f)
    val clampedHeight = height.orFallback(safeMin).coerceIn(safeMin, 1f)
    return NormalizedRect(
        x = x.orFallback(page).coerceIn(page, page + 1f - clampedWidth),
        y = y.orFallback(0f).coerceIn(0f, 1f - clampedHeight),
        width = clampedWidth,
        height = clampedHeight,
    )
}

/** How much of a shape has to stay on the canvas when it is pushed off the edge, per dimension. */
const val MIN_VISIBLE_SHAPE_FRACTION = .25f

/**
 * The same fit, but the rectangle may hang off the canvas — a shape cropped by the page's edge is a
 * design choice. A quarter of each dimension stays on it, so the element is never lost past the
 * edge with nothing left to grab. The size is limited first, like in [clampedToCanvas].
 */
fun NormalizedRect.clampedWithBleed(pageCount: Int, minSize: Float = MIN_ELEMENT_SIZE): NormalizedRect {
    val pages = pageCount.coerceAtLeast(1).toFloat()
    val safeMin = minSize.coerceIn(.001f, 1f)
    val clampedWidth = width.orFallback(safeMin).coerceIn(safeMin, pages)
    val clampedHeight = height.orFallback(safeMin).coerceIn(safeMin, 1f)
    val keepX = clampedWidth * MIN_VISIBLE_SHAPE_FRACTION
    val keepY = clampedHeight * MIN_VISIBLE_SHAPE_FRACTION
    return NormalizedRect(
        x = x.orFallback(0f).coerceIn(keepX - clampedWidth, pages - keepX),
        y = y.orFallback(0f).coerceIn(keepY - clampedHeight, 1f - keepY),
        width = clampedWidth,
        height = clampedHeight,
    )
}

/** Editing preserves finite positions outside the page while retaining the existing size limits. */
fun CompositionElement.editableBounds(bounds: NormalizedRect, pageCount: Int): NormalizedRect = NormalizedRect(
    x = bounds.x.orFallback(transform.bounds.x),
    y = bounds.y.orFallback(transform.bounds.y),
    width = bounds.width.orFallback(MIN_ELEMENT_SIZE).coerceIn(MIN_ELEMENT_SIZE,
        if (this is CompositionElement.Video) 1f else pageCount.coerceAtLeast(1).toFloat()),
    height = bounds.height.orFallback(MIN_ELEMENT_SIZE).coerceIn(MIN_ELEMENT_SIZE, 1f),
)

fun CompositionElement.repeatOriginPage(): Int = transform.repeatOriginPage
    ?: kotlin.math.floor(transform.bounds.x).toInt()

/** The placement for a particular repeat; crossing a page boundary must not wrap its local offset. */
fun CompositionElement.boundsOnPage(pageIndex: Int): NormalizedRect = if (repeatOnPages.isEmpty()) transform.bounds
    else transform.bounds.copy(x = pageIndex + transform.bounds.x - repeatOriginPage())

/** Axis-aligned coverage after rotation, in the page's anisotropic coordinate space. */
fun CompositionElement.visualBounds(bounds: NormalizedRect = transform.bounds, aspect: Float): NormalizedRect {
    val angle = Math.toRadians(transform.rotationDegrees.toDouble())
    val width = (abs(cos(angle)) * bounds.width + abs(sin(angle)) * bounds.height / aspect).toFloat()
    val height = (abs(sin(angle)) * bounds.width * aspect + abs(cos(angle)) * bounds.height).toFloat()
    return NormalizedRect(bounds.x + (bounds.width - width) / 2f, bounds.y + (bounds.height - height) / 2f,
        width.coerceAtLeast(.0001f), height.coerceAtLeast(.0001f))
}

/** Paint may extend beyond the manipulation frame; culling must keep thick outside outlines visible. */
fun CompositionElement.paintedBounds(bounds: NormalizedRect = transform.bounds, aspect: Float): NormalizedRect {
    val frame = when (this) {
        is CompositionElement.Photo -> frame
        is CompositionElement.Video -> frame
        is CompositionElement.MediaPlaceholder -> frame
        else -> null
    }
    val extent = when (this) {
        is CompositionElement.Shape -> strokeWidth.coerceAtLeast(0f) *
            if (kind == ShapeKind.LINE || kind == ShapeKind.ARROW) .5f else 1f
        else -> frame?.let {
            val paper = it.decorationInsets()
            maxOf(it.borderWidth, maxOf(paper.left, paper.top, paper.right, paper.bottom) + it.shadowRadius * 3f)
        }?.let { frameExtent -> if (this is CompositionElement.Photo) maxOf(frameExtent, sticker.extent) else frameExtent } ?: 0f
    }
    val paddingX = extent / 1080f
    val paddingY = paddingX * aspect
    return visualBounds(bounds.copy(x = bounds.x - paddingX, y = bounds.y - paddingY,
        width = bounds.width + paddingX * 2f, height = bounds.height + paddingY * 2f), aspect)
}

enum class ResizeCorner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

/** Resizes around the opposite corner in physical page space, including rotated artwork and groups. */
fun List<CompositionElement>.resizedSelectionFromCorner(
    corner: ResizeCorner, dx: Float, dy: Float, pageCount: Int, aspect: Float,
): List<CompositionElement> {
    if (isEmpty()) return this
    if (size == 1) {
        val element = single()
        val before = element.transform.bounds
        if (element is CompositionElement.Text) {
            val sx = if (corner == ResizeCorner.TOP_LEFT || corner == ResizeCorner.BOTTOM_LEFT) -1f else 1f
            val sy = if (corner == ResizeCorner.TOP_LEFT || corner == ResizeCorner.TOP_RIGHT) -1f else 1f
            val w = before.width * aspect
            val h = before.height
            val minimum = maxOf(MIN_ELEMENT_SIZE / before.width, MIN_ELEMENT_SIZE / before.height)
            val maximum = minOf(pageCount / before.width, 1f / before.height)
            val ratio = (1f + (dx * aspect * sx * w + dy * sy * h) / (w * w + h * h))
                .coerceIn(minimum.coerceAtMost(maximum), maximum)
            return listOf(element.scaledTypography(ratio).copy(transform = element.transform.withAnchoredTextBounds(
                before.width * ratio, before.height * ratio, if (sx < 0f) 1f else 0f,
                if (sy < 0f) 1f else 0f, aspect)))
        }
        val resized = before.resizedFrom(corner, dx, dy,
            maxWidth = if (element is CompositionElement.Video) 1f else pageCount.toFloat(), maxHeight = 1f)
        val localX = resized.x + resized.width / 2f - before.x - before.width / 2f
        val localY = resized.y + resized.height / 2f - before.y - before.height / 2f
        val (turnedX, turnedY) = rotateVector(localX * aspect, localY, element.transform.rotationDegrees)
        val anchored = resized.copy(x = resized.x + turnedX / aspect - localX, y = resized.y + turnedY - localY)
        return listOf(element.withTransform(element.transform.copy(bounds = element.editableBounds(anchored, pageCount))))
    }
    val box = map { it.transform.bounds }.boundingBox()!!
    val target = box.resizedFrom(corner, dx, dy, maxWidth = Float.MAX_VALUE, maxHeight = Float.MAX_VALUE)
    val minX = maxOf { MIN_ELEMENT_SIZE / it.transform.bounds.width }
    val minY = maxOf { MIN_ELEMENT_SIZE / it.transform.bounds.height }
    val maxX = minOf { (if (it is CompositionElement.Video) 1f else pageCount.toFloat()) / it.transform.bounds.width }
    val maxY = minOf { 1f / it.transform.bounds.height }
    val width = box.width * (target.width / box.width).coerceIn(minX, maxX)
    val height = box.height * (target.height / box.height).coerceIn(minY, maxY)
    val left = corner == ResizeCorner.TOP_LEFT || corner == ResizeCorner.BOTTOM_LEFT
    val top = corner == ResizeCorner.TOP_LEFT || corner == ResizeCorner.TOP_RIGHT
    val limited = NormalizedRect(if (left) box.right - width else box.x,
        if (top) box.bottom - height else box.y, width, height)
    return map { element ->
        val resized = element.withTransform(element.transform.copy(
            bounds = element.editableBounds(element.transform.bounds.mappedBetween(box, limited), pageCount)))
        if (resized is CompositionElement.Text) resized.scaledTypography(limited.width / box.width) else resized
    }
}

/**
 * Resizes from a corner, keeping the opposite corner still.
 *
 * [dx] and [dy] are offsets **already converted to the element's frame of reference** — the caller
 * counter-rotates the screen vector with [rotateVector] before dividing by the page size.
 */
fun NormalizedRect.resizedFrom(
    corner: ResizeCorner,
    dx: Float,
    dy: Float,
    minSize: Float = MIN_ELEMENT_SIZE,
    maxWidth: Float = MAX_ELEMENT_SIZE,
    maxHeight: Float = MAX_ELEMENT_SIZE,
): NormalizedRect {
    val movesLeftEdge = corner == ResizeCorner.TOP_LEFT || corner == ResizeCorner.BOTTOM_LEFT
    val movesTopEdge = corner == ResizeCorner.TOP_LEFT || corner == ResizeCorner.TOP_RIGHT
    val safeMin = minSize.coerceIn(.001f, 1f)
    // The delta is clamped before touching the rectangle. Without this, the dragged edge passes over
    // the anchor, the width goes negative and NormalizedRect's `require` throws.
    val stepX = dx.orFallback(0f).let { if (movesLeftEdge) it.coerceIn(width - maxWidth, width - safeMin)
        else it.coerceIn(safeMin - width, maxWidth - width) }
    val stepY = dy.orFallback(0f).let { if (movesTopEdge) it.coerceIn(height - maxHeight, height - safeMin)
        else it.coerceIn(safeMin - height, maxHeight - height) }
    return NormalizedRect(
        x = if (movesLeftEdge) x + stepX else x,
        y = if (movesTopEdge) y + stepY else y,
        width = if (movesLeftEdge) width - stepX else width + stepX,
        height = if (movesTopEdge) height - stepY else height + stepY,
    )
}

/** Scales around the centre, for the two-finger pinch. The element's centre does not move. */
fun NormalizedRect.scaledAboutCentre(
    factor: Float,
    minSize: Float = MIN_ELEMENT_SIZE,
    maxSize: Float = MAX_ELEMENT_SIZE,
    maxWidth: Float = maxSize,
    maxHeight: Float = maxSize,
): NormalizedRect {
    val safeFactor = if (factor.isFinite() && factor > 0f) factor else 1f
    val safeMin = minSize.coerceIn(.001f, 1f)
    val minimum = maxOf(safeMin / width, safeMin / height)
    val maximum = minOf(maxWidth.coerceAtLeast(safeMin) / width, maxHeight.coerceAtLeast(safeMin) / height)
    val ratio = safeFactor.coerceIn(minimum.coerceAtMost(maximum), maximum)
    val scaledWidth = width * ratio
    val scaledHeight = height * ratio
    return NormalizedRect(
        x = x + (width - scaledWidth) / 2f,
        y = y + (height - scaledHeight) / 2f,
        width = scaledWidth,
        height = scaledHeight,
    )
}

/**
 * Rotates a vector.
 *
 * It only makes sense in **pixels**: the normalised space is anisotropic (width 1 is the page's
 * width, height 1 is its height), so rotating inside it would distort the gesture on a 9:16 format.
 * The caller rotates the finger's offset in pixels and only then divides by the page size.
 */
fun rotateVector(dx: Float, dy: Float, degrees: Float): Pair<Float, Float> {
    val radians = Math.toRadians(degrees.toDouble())
    val cosine = cos(radians).toFloat()
    val sine = sin(radians).toFloat()
    return dx * cosine - dy * sine to dx * sine + dy * cosine
}

/** Normalises to `0..360`, so rotation stops accumulating without limit. */
fun normalizeDegrees(degrees: Float): Float {
    if (!degrees.isFinite()) return 0f
    return ((degrees % 360f) + 360f) % 360f
}

/**
 * Snaps the rotation: first to the four cardinal angles, then to multiples of 15°.
 *
 * The tolerance for the cardinals is larger because straightening an element is the most requested
 * gesture and the hardest to hit by hand.
 */
fun snapRotation(
    degrees: Float,
    fineStep: Float = 15f,
    fineTolerance: Float = 3f,
    cardinalTolerance: Float = 5f,
): Float {
    val normalized = normalizeDegrees(degrees)
    listOf(0f, 90f, 180f, 270f).firstOrNull { angleDistance(normalized, it) <= cardinalTolerance }
        ?.let { return it }
    val step = fineStep.takeIf { it > 0f } ?: return normalized
    val nearest = normalizeDegrees(Math.round(normalized / step) * step)
    return if (angleDistance(normalized, nearest) <= fineTolerance) nearest else normalized
}

/** Angular distance along the shortest path — 359° and 1° are 2° apart, not 358°. */
fun angleDistance(first: Float, second: Float): Float {
    val delta = abs(normalizeDegrees(first) - normalizeDegrees(second))
    return min(delta, 360f - delta)
}

private fun Float.orFallback(fallback: Float): Float = if (isFinite()) this else fallback

/**
 * The rectangle that covers all of these.
 *
 * It is the frame of a multiple selection: what the handles show and what block gestures measure.
 */
fun Iterable<NormalizedRect>.boundingBox(): NormalizedRect? {
    val all = toList().ifEmpty { return null }
    val left = all.minOf { it.x }
    val top = all.minOf { it.y }
    return NormalizedRect(
        x = left,
        y = top,
        width = (all.maxOf { it.right } - left).coerceAtLeast(MIN_ELEMENT_SIZE),
        height = (all.maxOf { it.bottom } - top).coerceAtLeast(MIN_ELEMENT_SIZE),
    )
}

/**
 * Takes this rectangle from [box] to [target], keeping the place it had inside it.
 *
 * It is what makes a multiple selection resize as a block: the relative position and the size scale
 * by the same ratio, so two cards side by side stay side by side.
 */
fun NormalizedRect.mappedBetween(
    box: NormalizedRect,
    target: NormalizedRect,
    minSize: Float = MIN_ELEMENT_SIZE,
): NormalizedRect {
    val scaleX = (target.width / box.width).orFallback(1f)
    val scaleY = (target.height / box.height).orFallback(1f)
    return NormalizedRect(
        x = target.x + (x - box.x) * scaleX,
        y = target.y + (y - box.y) * scaleY,
        width = (width * scaleX).orFallback(minSize).coerceAtLeast(minSize),
        height = (height * scaleY).orFallback(minSize).coerceAtLeast(minSize),
    )
}

/**
 * Makes this rectangle orbit a centre, without changing size.
 *
 * [aspect] is the page's width divided by its height. Without it the calculation ran in the
 * normalised space, which is not square: on a 9:16 format a quarter turn tilted the arrangement
 * instead of rotating it. The element's own rotation is up to the caller — this only handles the place.
 */
fun NormalizedRect.orbited(
    centreX: Float,
    centreY: Float,
    degrees: Float,
    aspect: Float,
): NormalizedRect {
    val safeAspect = if (aspect.isFinite() && aspect > 0f) aspect else 1f
    val radians = Math.toRadians(degrees.toDouble())
    val cosine = cos(radians).toFloat()
    val sine = sin(radians).toFloat()
    val offsetX = x + width / 2f - centreX
    val offsetY = y + height / 2f - centreY
    val turnedX = offsetX * cosine - offsetY * sine / safeAspect
    val turnedY = offsetX * sine * safeAspect + offsetY * cosine
    return NormalizedRect(
        x = centreX + turnedX - width / 2f,
        y = centreY + turnedY - height / 2f,
        width = width,
        height = height,
    )
}
