package app.daybook.lib

import org.junit.Assert.assertEquals
import org.junit.Test

/** Same cases as src/lib/keypad.test.ts and src/lib/donutHit.test.ts. */
class KeypadTest {
    private fun type(keys: List<String>, decimals: Int = 2) = keys.fold("") { e, k -> Keypad.applyKey(e, k, decimals) }
    private fun type(keys: String, decimals: Int = 2) = type(keys.map { it.toString() }, decimals)

    @Test fun typesNumbers() = assertEquals("120", type("120"))

    @Test fun replacesALeadingZero() {
        assertEquals("5", type("05"))
        assertEquals("0", type("00"))
    }

    @Test fun limitsDecimalsToTheCurrency() {
        assertEquals("1.25", type("1.259"))
        assertEquals("15", type("1.5", 0))
        assertEquals("0.5", type(".5"))
        assertEquals("1.2", type("1..2"))
    }

    @Test fun handlesOperators() {
        assertEquals("", type("+"))
        assertEquals("120+40", type("120+40"))
        assertEquals("1-", type("1+-"))
        assertEquals("1+", type("1.+"))
        assertEquals("1+0.5", type("1+.5"))
        assertEquals("1.5+2.25", type("1.5+2.25"))
    }

    @Test fun deletesAndClears() {
        assertEquals("1", type(listOf("1", "2", Keypad.BACK)))
        assertEquals("", type(listOf(Keypad.BACK)))
        assertEquals("", type(listOf("1", "+", "2", Keypad.CLEAR)))
    }

    @Test fun capsLength() = assertEquals("9999999999", type("9".repeat(30)))

    @Test fun normalizeKeepsNormalAmounts() {
        assertEquals("250", Keypad.normalize("250", 2))
        assertEquals("120.5", Keypad.normalize("120.5", 2))
        assertEquals("120+30", Keypad.normalize("120+30", 2))
    }

    @Test fun normalizeTreatsACommaAsTheDecimalPoint() {
        assertEquals("12.5", Keypad.normalize("12,5", 2))
        assertEquals("123", Keypad.normalize(" 1 2a3৳", 2))
    }

    @Test fun normalizeAppliesTheKeypadRules() {
        assertEquals("1.23", Keypad.normalize("1.2345", 2))
        assertEquals("7", Keypad.normalize("007", 2))
        assertEquals("5", Keypad.normalize("+5", 2))
        assertEquals("15", Keypad.normalize("1.5", 0))
        assertEquals("1.2", Keypad.normalize("1..2", 2))
    }

    private val values = listOf(50L, 25L, 25L) // top-right half, bottom-left quarter, top-left quarter
    private val r = 100.0

    @Test fun donutFindsSlicesClockwiseFromTwelve() {
        assertEquals(0, sliceIndexAt(values, 1.0, -r, r, 30.0))
        assertEquals(0, sliceIndexAt(values, r, 0.0, r, 30.0))
        assertEquals(1, sliceIndexAt(values, -5.0, r, r, 30.0))
        assertEquals(2, sliceIndexAt(values, -r, -5.0, r, 30.0))
    }

    @Test fun donutIgnoresTheHoleTheOutsideAndAnEmptyChart() {
        assertEquals(-1, sliceIndexAt(values, 0.0, 10.0, r, 30.0))
        assertEquals(-1, sliceIndexAt(values, 200.0, 0.0, r, 30.0))
        assertEquals(-1, sliceIndexAt(listOf(0L, 0L), r, 0.0, r, 30.0))
    }
}
