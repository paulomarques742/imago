package eu.studio742.imago.core.ml

import kotlin.math.roundToInt

/**
 * The largest hole filled and the largest speck cleared by [cleanMask], as a fraction of the image. Small
 * enough to leave a real gap alone — between an arm and the body, through a ring — and large enough for the
 * pinholes and crumbs a 320-pixel model leaves when it is stretched over a photo. Not measured on a set of
 * photos yet: tuned by eye.
 */
const val MASK_CLEANUP_FRACTION = 0.0005f

/**
 * Cleans a cut's alpha in place: fills the holes inside it and clears the specks outside it, both up to
 * [maxFraction] of the image. The largest island always stays, however small. The edge itself is not
 * smoothed: that would eat hair and fingers.
 *
 * A hole is a region below half that does not reach the image's border; a speck is an island, with its
 * soft rim, that is not the largest.
 */
fun cleanMask(alpha: FloatArray, width: Int, height: Int, maxFraction: Float = MASK_CLEANUP_FRACTION) {
    require(alpha.size == width * height) { "The alpha does not match ${width}x$height" }
    val limit = (maxFraction * width * height).roundToInt()
    if (limit <= 0) return
    clearSpecks(alpha, width, height, limit)
    fillHoles(alpha, width, height, limit)
}

private fun clearSpecks(alpha: FloatArray, width: Int, height: Int, limit: Int) {
    val bytes = ByteArray(alpha.size) { (alpha[it].coerceIn(0f, 1f) * 255f).roundToInt().toByte() }
    val islands = MaskIslands.of(GeneratedMask(MaskModel.SUBJECT, width, height, bytes))
    if (islands.count <= 1) return
    val areas = IntArray(islands.count)
    for (label in islands.labels) if (label != MaskIslands.NONE) areas[label]++
    // Island 0 is the largest and is never a speck.
    for (index in alpha.indices) {
        val label = islands.labels[index]
        if (label > 0 && areas[label] <= limit) alpha[index] = 0f
    }
}

private fun fillHoles(alpha: FloatArray, width: Int, height: Int, limit: Int) {
    val seen = BooleanArray(alpha.size)
    val queue = IntArray(alpha.size)
    for (start in alpha.indices) {
        if (seen[start] || alpha[start] >= MaskIslands.CORE) continue
        // One region below half, 4-connected so a diagonal pair of pixels does not leak a hole outside.
        var head = 0
        var tail = 0
        var touchesBorder = false
        seen[start] = true
        queue[tail++] = start
        while (head < tail) {
            val pixel = queue[head++]
            val x = pixel % width
            val y = pixel / width
            if (x == 0 || y == 0 || x == width - 1 || y == height - 1) touchesBorder = true
            fun visit(next: Int) {
                if (!seen[next] && alpha[next] < MaskIslands.CORE) {
                    seen[next] = true
                    queue[tail++] = next
                }
            }
            if (x > 0) visit(pixel - 1)
            if (x < width - 1) visit(pixel + 1)
            if (y > 0) visit(pixel - width)
            if (y < height - 1) visit(pixel + width)
        }
        if (!touchesBorder && tail <= limit) for (i in 0 until tail) alpha[queue[i]] = 1f
    }
}
