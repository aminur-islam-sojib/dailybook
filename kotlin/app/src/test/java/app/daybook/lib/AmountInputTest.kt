package app.daybook.lib

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Port of src/lib/keypad.test.ts. */
class AmountInputTest {
    private fun type(keys: List<String>, decimals: Int = 2): String =
        keys.fold("") { acc, k -> AmountInput.applyKey(acc, k, decimals) }

    @Test fun typesNumbers() {
        assertEquals("120", type(listOf("1", "2", "0")))
    }

    @Test fun replacesLeadingZero() {
        assertEquals("5", type(listOf("0", "5")))
        assertEquals("0", type(listOf("0", "0")))
    }

    @Test fun limitsDecimals() {
        assertEquals("1.25", type(listOf("1", ".", "2", "5", "9")))
        assertEquals("15", type(listOf("1", ".", "5"), decimals = 0))
        assertEquals("0.5", type(listOf(".", "5")))
        assertEquals("1.2", type(listOf("1", ".", ".", "2")))
    }

    @Test fun handlesOperators() {
        assertEquals("", type(listOf("+")))
        assertEquals("120+40", type(listOf("1", "2", "0", "+", "4", "0")))
        assertEquals("1-", type(listOf("1", "+", "-")))
        assertEquals("1+", type(listOf("1", ".", "+")))
        assertEquals("1+0.5", type(listOf("1", "+", ".", "5")))
        assertEquals("1.5+2.25", type(listOf("1", ".", "5", "+", "2", ".", "2", "5")))
        assertTrue(AmountInput.hasOperator("1+2"))
        assertFalse(AmountInput.hasOperator("123.45"))
    }

    @Test fun deletesAndClears() {
        assertEquals("1", type(listOf("1", "2", "back")))
        assertEquals("", type(listOf("back")))
        assertEquals("", type(listOf("1", "+", "2", "clear")))
    }

    @Test fun capsLength() {
        assertEquals("9999999999", type(List(30) { "9" }))
    }

    @Test fun normalizePhoneKeyboardText() {
        assertEquals("250", AmountInput.normalize("250", 2))
        assertEquals("120.5", AmountInput.normalize("120.5", 2))
        assertEquals("120+30", AmountInput.normalize("120+30", 2))
        assertEquals("12.5", AmountInput.normalize("12,5", 2))
        assertEquals("123", AmountInput.normalize(" 1 2a3৳", 2))
        assertEquals("1.23", AmountInput.normalize("1.2345", 2))
        assertEquals("7", AmountInput.normalize("007", 2))
        assertEquals("5", AmountInput.normalize("+5", 2))
        assertEquals("15", AmountInput.normalize("1.5", 0))
        assertEquals("1.2", AmountInput.normalize("1..2", 2))
    }
}
