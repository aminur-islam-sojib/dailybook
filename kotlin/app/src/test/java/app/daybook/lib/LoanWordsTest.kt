package app.daybook.lib

import app.daybook.data.CurrencyBalance
import app.daybook.data.LoanKind
import org.junit.Assert.assertEquals
import org.junit.Test

/** Same cases as src/lib/loanWords.test.ts, with a made-up name. */
class LoanWordsTest {
    @Test fun describesBalancesInAnyMixOfCurrencies() {
        assertEquals("Settled", LoanWords.balanceWords(emptyList()))
        assertEquals("Settled", LoanWords.balanceWords(listOf(CurrencyBalance("BDT", 0))))
        assertEquals("Owes you ৳2,500 + $20", LoanWords.balanceWords(listOf(CurrencyBalance("BDT", 250000), CurrencyBalance("USD", 2000))))
        assertEquals("Owes you ৳2,500 · You owe $20", LoanWords.balanceWords(listOf(CurrencyBalance("BDT", 250000), CurrencyBalance("USD", -2000))))
    }

    @Test fun headlinesAndRecordWords() {
        val n = "Test Person"
        assertEquals("Test Person owes you ৳2,500", LoanWords.balanceHeadline(n, 250000, "BDT"))
        assertEquals("You owe Test Person ৳60", LoanWords.balanceHeadline(n, -6000, "BDT"))
        assertEquals("You and Test Person are even", LoanWords.balanceHeadline(n, 0, "BDT"))
        assertEquals("Test Person paid you back", LoanWords.kindWords(LoanKind.REPAID_TO_YOU, n))
        assertEquals("You paid Test Person back", LoanWords.kindWords(LoanKind.YOU_REPAID, n))
        assertEquals("You lent Test Person", LoanWords.kindWords(LoanKind.LENT, n))
        assertEquals("You borrowed from Test Person", LoanWords.kindWords(LoanKind.BORROWED, n))
    }
}
