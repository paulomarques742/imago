package eu.studio742.imago.core.ml

/**
 * A generated mask split into separate islands — two people, a person and a dog — so a tap can keep one
 * and drop the rest.
 *
 * Islands are the 8-connected regions where the mask is at least [CORE] sure. The soft border around them,
 * where the model hesitated, is not connected to anything at that level; each of its pixels joins the island
 * nearest to it, so dropping an island takes its fringe with it instead of leaving a halo behind.
 *
 * [labels] holds, per pixel of the mask, the island's index or [NONE] where the mask is empty.
 */
class MaskIslands private constructor(
    val width: Int,
    val height: Int,
    val labels: IntArray,
    /** How many islands there are; they are numbered from 0, largest first. */
    val count: Int,
) {
    /**
     * The island under (x, y) in mask pixels, or the nearest one within [reach] pixels; [NONE] when there is
     * none that close. A finger is wider than a thin island, and missing by a pixel should not miss.
     */
    fun islandAt(x: Int, y: Int, reach: Int = 0): Int {
        if (x in 0 until width && y in 0 until height && labels[y * width + x] != NONE) return labels[y * width + x]
        var best = NONE
        var bestDistance = Int.MAX_VALUE
        for (dy in -reach..reach) for (dx in -reach..reach) {
            val px = x + dx
            val py = y + dy
            if (px !in 0 until width || py !in 0 until height) continue
            val label = labels[py * width + px]
            val distance = dx * dx + dy * dy
            if (label != NONE && distance <= reach * reach && distance < bestDistance) {
                best = label
                bestDistance = distance
            }
        }
        return best
    }

    companion object {
        const val NONE = -1

        /** The weight from which a pixel belongs to an island's body rather than its border. */
        const val CORE = 0.5f

        fun of(mask: GeneratedMask): MaskIslands {
            val width = mask.width
            val height = mask.height
            val size = width * height
            val core = (CORE * 255).toInt()
            val raw = IntArray(size) { NONE }
            val areas = mutableListOf<Int>()
            val queue = IntArray(size)
            for (start in 0 until size) {
                if (raw[start] != NONE || (mask.weights[start].toInt() and 0xff) < core) continue
                val label = areas.size
                var head = 0
                var tail = 0
                raw[start] = label
                queue[tail++] = start
                while (head < tail) {
                    val pixel = queue[head++]
                    val px = pixel % width
                    val py = pixel / width
                    for (dy in -1..1) for (dx in -1..1) {
                        val nx = px + dx
                        val ny = py + dy
                        if (nx !in 0 until width || ny !in 0 until height) continue
                        val next = ny * width + nx
                        if (raw[next] == NONE && (mask.weights[next].toInt() and 0xff) >= core) {
                            raw[next] = label
                            queue[tail++] = next
                        }
                    }
                }
                areas += tail
            }
            // Largest first, so island 0 is the one a person most likely meant.
            val order = areas.indices.sortedByDescending { areas[it] }
            val rank = IntArray(areas.size).also { ranks -> order.forEachIndexed { position, label -> ranks[label] = position } }
            for (i in 0 until size) if (raw[i] != NONE) raw[i] = rank[raw[i]]
            growIntoBorder(mask, raw, width, height, queue)
            return MaskIslands(width, height, raw, areas.size)
        }

        /** Hands every non-empty pixel still without an island to the nearest one, breadth first from all of them. */
        private fun growIntoBorder(mask: GeneratedMask, labels: IntArray, width: Int, height: Int, queue: IntArray) {
            var head = 0
            var tail = 0
            for (i in labels.indices) if (labels[i] != NONE) queue[tail++] = i
            while (head < tail) {
                val pixel = queue[head++]
                val px = pixel % width
                val py = pixel / width
                for (dy in -1..1) for (dx in -1..1) {
                    val nx = px + dx
                    val ny = py + dy
                    if (nx !in 0 until width || ny !in 0 until height) continue
                    val next = ny * width + nx
                    if (labels[next] == NONE && mask.weights[next].toInt() != 0) {
                        labels[next] = labels[pixel]
                        queue[tail++] = next
                    }
                }
            }
        }
    }
}

/** The part of this image inside the rectangle, in pixels; the rectangle is clamped to the image. */
fun RgbImage.crop(left: Int, top: Int, right: Int, bottom: Int): RgbImage {
    val x0 = left.coerceIn(0, width - 1)
    val y0 = top.coerceIn(0, height - 1)
    val x1 = right.coerceIn(x0 + 1, width)
    val y1 = bottom.coerceIn(y0 + 1, height)
    val w = x1 - x0
    val h = y1 - y0
    val out = IntArray(w * h)
    for (row in 0 until h) argb.copyInto(out, row * w, (y0 + row) * width + x0, (y0 + row) * width + x1)
    return RgbImage(w, h, out)
}
