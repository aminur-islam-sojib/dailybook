package app.daybook.lib

import org.junit.Assert.assertEquals
import org.junit.Test

/** Port of src/lib/donutHit.test.ts. */
class DonutHitTest {
    private val values = listOf(50L, 25L, 25L)
    private val r = 100f

    @Test fun findsSlicesClockwiseFromTwelve() {
        assertEquals(0, DonutHit.sliceIndexAt(values, 1f, -r, r, 30f))
        assertEquals(0, DonutHit.sliceIndexAt(values, r, 0f, r, 30f))
        assertEquals(1, DonutHit.sliceIndexAt(values, -5f, r, r, 30f))
        assertEquals(2, DonutHit.sliceIndexAt(values, -r, -5f, r, 30f))
    }

    @Test fun ignoresHoleOutsideAndEmptyChart() {
        assertEquals(-1, DonutHit.sliceIndexAt(values, 0f, 10f, r, 30f))
        assertEquals(-1, DonutHit.sliceIndexAt(values, 200f, 0f, r, 30f))
        assertEquals(-1, DonutHit.sliceIndexAt(listOf(0L, 0L), r, 0f, r, 30f))
    }
}
