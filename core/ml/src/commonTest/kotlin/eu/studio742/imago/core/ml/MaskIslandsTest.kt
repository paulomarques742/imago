package eu.studio742.imago.core.ml

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class MaskIslandsTest {
    /** A mask drawn as text: '#' is sure, '+' is a soft border, '.' is empty. */
    private fun mask(vararg rows: String): GeneratedMask {
        val width = rows[0].length
        val bytes = ByteArray(width * rows.size) { i ->
            when (rows[i / width][i % width]) {
                '#' -> 255.toByte()
                '+' -> 60
                else -> 0
            }
        }
        return GeneratedMask(MaskModel.SUBJECT, width, rows.size, bytes)
    }

    @Test
    fun separateRegionsAreSeparateIslandsLargestFirst() {
        val islands = MaskIslands.of(
            mask(
                "##....",
                "##...#",
                "......",
            ),
        )
        assertEquals(2, islands.count)
        assertEquals(0, islands.islandAt(0, 0))
        assertEquals(1, islands.islandAt(5, 1))
        assertEquals(MaskIslands.NONE, islands.islandAt(3, 2))
    }

    @Test
    fun diagonalNeighboursAreOneIsland() {
        val islands = MaskIslands.of(
            mask(
                "#..",
                ".#.",
                "..#",
            ),
        )
        assertEquals(1, islands.count)
    }

    @Test
    fun softBorderJoinsTheNearestIslandWithoutBridgingThem() {
        val islands = MaskIslands.of(mask("#+++#"))
        // The faint bridge does not join the two bodies; each side of it goes to the closer one.
        assertEquals(2, islands.count)
        assertEquals(islands.islandAt(0, 0), islands.islandAt(1, 0))
        assertEquals(islands.islandAt(4, 0), islands.islandAt(3, 0))
    }

    @Test
    fun aTapNearAnIslandFindsIt() {
        val islands = MaskIslands.of(
            mask(
                ".....",
                "....#",
            ),
        )
        assertEquals(MaskIslands.NONE, islands.islandAt(1, 0, reach = 2))
        assertEquals(0, islands.islandAt(3, 0, reach = 2))
    }

    @Test
    fun cropTakesTheRectangleAndClampsIt() {
        val image = RgbImage(3, 2, intArrayOf(1, 2, 3, 4, 5, 6))
        val cropped = image.crop(1, 0, 3, 2)
        assertEquals(2, cropped.width)
        assertArrayEquals(intArrayOf(2, 3, 5, 6), cropped.argb)
        assertEquals(1, image.crop(-5, -5, 1, 1).argb.single())
    }
}
