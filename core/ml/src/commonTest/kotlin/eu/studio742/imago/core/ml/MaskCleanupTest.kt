package eu.studio742.imago.core.ml

import org.junit.Assert.assertEquals
import org.junit.Test

class MaskCleanupTest {
    /** A 20 × 20 alpha with a 10 × 10 square in the middle, and [extra] painted on top. */
    private fun square(extra: (FloatArray) -> Unit = {}): FloatArray {
        val alpha = FloatArray(400) { i -> if (i % 20 in 5 until 15 && i / 20 in 5 until 15) 1f else 0f }
        extra(alpha)
        return alpha
    }

    @Test
    fun aPinholeInsideIsFilled() {
        val alpha = square { it[10 * 20 + 10] = 0f }
        cleanMask(alpha, 20, 20, maxFraction = 0.01f)
        assertEquals(1f, alpha[10 * 20 + 10], 0f)
    }

    @Test
    fun aHoleLargerThanTheLimitStays() {
        val alpha = square { a -> for (y in 8 until 12) for (x in 8 until 12) a[y * 20 + x] = 0f }
        cleanMask(alpha, 20, 20, maxFraction = 0.01f)
        assertEquals(0f, alpha[10 * 20 + 10], 0f)
    }

    @Test
    fun theBackgroundAroundIsNotAHole() {
        val alpha = square()
        cleanMask(alpha, 20, 20, maxFraction = 1f)
        assertEquals(0f, alpha[0], 0f)
    }

    @Test
    fun aSpeckOutsideIsClearedWithItsRim() {
        val alpha = square { it[1 * 20 + 1] = 1f; it[1 * 20 + 2] = 0.3f }
        cleanMask(alpha, 20, 20, maxFraction = 0.01f)
        assertEquals(0f, alpha[1 * 20 + 1], 0f)
        assertEquals(0f, alpha[1 * 20 + 2], 0f)
        assertEquals(1f, alpha[10 * 20 + 10], 0f)
    }

    @Test
    fun theLargestIslandStaysHoweverSmall() {
        val alpha = FloatArray(400).also { it[50] = 1f }
        cleanMask(alpha, 20, 20, maxFraction = 0.5f)
        assertEquals(1f, alpha[50], 0f)
    }
}
