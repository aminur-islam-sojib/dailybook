package app.daybook.lib

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Same cases as the React Native app's src/lib/money.test.ts. */
class MoneyTest {
    private fun fmt(m: Long, c: String = "BDT") = Money.format(m, c)

    @Test fun formatsWholeTakaWithoutDecimals() {
        assertEquals("৳22,000", fmt(2200000))
        assertEquals("৳24,500", fmt(2450000))
        assertEquals("৳0", fmt(0))
        assertEquals("৳1,000,000,000", fmt(100000000000))
    }

    @Test fun showsPaisaWhenPresent() {
        assertEquals("৳0.50", fmt(50))
        assertEquals("৳123.45", fmt(12345))
        assertEquals("৳123.00", Money.format(12300, "BDT", alwaysDecimals = true))
    }

    @Test fun handlesSigns() {
        assertEquals("−৳500", fmt(-50000))
        assertEquals("+৳500", Money.format(50000, "BDT", Money.Sign.ALWAYS))
        assertEquals("৳0", Money.format(0, "BDT", Money.Sign.ALWAYS))
    }

    @Test fun respectsCurrencyDecimals() {
        assertEquals("¥1,500", fmt(1500, "JPY"))
        assertEquals("KWD1.500", fmt(1500, "KWD"))
        assertEquals("$1.99", fmt(199, "USD"))
        assertEquals("XYZ1.99", fmt(199, "XYZ"))
    }

    @Test fun parsesIntoMinorUnitsWithoutFloatErrors() {
        assertEquals(12000L, Money.parse("120", "BDT"))
        assertEquals(12050L, Money.parse("120.5", "BDT"))
        assertEquals(10L, Money.parse("0.1", "BDT"))
        assertEquals(5L, Money.parse(".05", "BDT"))
        assertEquals(12000L, Money.parse("120.", "BDT"))
        assertEquals(115L, Money.parse("1.15", "BDT"))
    }

    @Test fun rejectsBadInput() {
        for (bad in listOf("", ".", "1.234", "abc", "1,000", "99999999999999999999")) assertNull(bad, Money.parse(bad, "BDT"))
        assertNull(Money.parse("1.5", "JPY"))
    }

    @Test fun addsAndSubtracts() {
        assertEquals(16000L, Money.evaluate("120+40", "BDT"))
        assertEquals(14450L, Money.evaluate("120+40-15.5", "BDT"))
        assertEquals(7000L, Money.evaluate("100−30", "BDT"))
        assertEquals(30L, Money.evaluate("0.1+0.2", "BDT"))
        assertEquals(-1000L, Money.evaluate("10-20", "BDT"))
    }

    @Test fun nullWhileIncomplete() {
        for (bad in listOf("", "120+", "+120", "120++4")) assertNull(bad, Money.evaluate(bad, "BDT"))
    }

    @Test fun percentRoundsAndHandlesZero() {
        assertEquals(49, Money.percentOf(105500, 216500))
        assertEquals(0, Money.percentOf(1, 0))
        assertEquals(50, Money.percentOf(1, 2))
        assertEquals(3, Money.percentOf(5, 200)) // 2.5 rounds up, as in JavaScript
    }

    @Test fun minorToExpression() {
        assertEquals("120", Money.toExpression(12000, "BDT"))
        assertEquals("120.5", Money.toExpression(12050, "BDT"))
        assertEquals("0.05", Money.toExpression(5, "BDT"))
        assertEquals("1.234", Money.toExpression(1234, "KWD"))
        assertEquals("500", Money.toExpression(500, "JPY"))
        for (n in listOf(1L, 99L, 100L, 12345L, 999999999L)) assertEquals(n, Money.evaluate(Money.toExpression(n, "BDT"), "BDT"))
    }
}
