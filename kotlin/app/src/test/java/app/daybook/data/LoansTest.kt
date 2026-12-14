package app.daybook.data

import androidx.test.core.app.ApplicationProvider
import app.daybook.lib.DayRange
import app.daybook.lib.Dates
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Same cases as src/db/loans.test.ts, with made-up names. */
@RunWith(RobolectricTestRunner::class)
class LoansTest {
    private lateinit var db: DayBookDb
    private lateinit var l: Loans
    private lateinit var q: Queries
    private val day = Dates.toEpochDay(2026, 12, 10)
    private val BDT = "BDT"

    private fun loan(person: Long, dir: String, amount: Long, d: Int = day, currency: String = BDT, note: String? = null, now: Long = System.currentTimeMillis()) =
        l.addLoan(LoanInput(person, dir, amount, currency, d, note), now)

    @Before fun open() {
        db = DayBookDb(ApplicationProvider.getApplicationContext(), name = null)
        l = Loans(db); q = Queries(db)
    }

    @After fun close() = db.close()

    @Test fun openPeopleFirstThenSettled() {
        val a = l.createPerson("Alpha Person")
        l.createPerson("Beta Person")
        val c = l.createPerson("Gamma Person")
        loan(a, LoanDir.GAVE, 500, day - 5)
        loan(a, LoanDir.GOT, 500, day - 4)
        loan(c, LoanDir.GOT, 900, day)
        val list = l.listPeople()
        assertEquals(listOf("Gamma Person", "Alpha Person", "Beta Person"), list.map { it.name })
        assertEquals(listOf(CurrencyBalance(BDT, -900)), list[0].balances)
        assertEquals(emptyList<CurrencyBalance>(), list[1].balances) // settled
        assertEquals(0, list[2].records)
        assertNull(list[2].lastDay)
        assertEquals(0L to 900L, l.owedTotals(BDT))
    }

    @Test fun keepsCurrenciesApart() {
        val a = l.createPerson("Alpha Person")
        loan(a, LoanDir.GAVE, 250000)
        loan(a, LoanDir.GAVE, 2000, currency = "USD")
        assertEquals(listOf(CurrencyBalance(BDT, 250000), CurrencyBalance("USD", 2000)), l.listPeople()[0].balances)
        assertEquals(2000L to 0L, l.owedTotals("USD"))
        assertEquals(250000L, q.loanBalances(BDT).single().balance)
    }

    @Test fun namesAreUniqueIgnoringCaseAndSpaces() {
        l.createPerson("Sample Friend")
        assertThrows(LoanError::class.java) { l.createPerson(" sample friend ") }
        assertThrows(LoanError::class.java) { l.createPerson("  ") }
        assertThrows(LoanError::class.java) { l.createPerson("x".repeat(PERSON_NAME_MAX + 1)) }
        val id = l.createPerson("Test Person", " 0100 ")
        assertEquals("Test Person", l.getPerson(id)?.name)
        assertEquals("0100", l.getPerson(id)?.phone)
        assertThrows(LoanError::class.java) { l.updatePerson(id, "SAMPLE FRIEND", null) }
        l.updatePerson(id, "test person", "") // own name, other case: fine
        assertEquals(id, l.findPersonByName("TEST PERSON")?.id)
        assertNull(l.getPerson(id)?.phone)
    }

    @Test fun historyNamesEachRecordAndKeepsARunningBalance() {
        val a = l.createPerson("Alpha Person")
        loan(a, LoanDir.GAVE, 1000, day - 3, now = 1) // you lent 1000          -> +1000
        loan(a, LoanDir.GOT, 400, day - 2, now = 2) //   they paid back 400      -> +600
        loan(a, LoanDir.GOT, 1000, day - 1, now = 3) //  paid back 600, rest borrowed -> -400
        loan(a, LoanDir.GAVE, 400, day, now = 4) //      you paid back 400       -> 0
        val h = l.personHistory(a)
        assertEquals(
            listOf(LoanKind.YOU_REPAID to 0L, LoanKind.REPAID_TO_YOU to -400L, LoanKind.REPAID_TO_YOU to 600L, LoanKind.LENT to 1000L),
            h.map { it.kind to it.balanceAfter },
        )
        assertEquals(LoanKind.BORROWED, Loans.kindOf(LoanDir.GOT, 0))
    }

    @Test fun addEditDeleteAndUndo() {
        val a = l.createPerson("Alpha Person")
        val id = loan(a, LoanDir.GAVE, 1000, note = "  lunch  ")
        val before = l.getLoan(id)!!
        assertEquals("lunch", before.note)
        l.updateLoan(id, LoanInput(a, LoanDir.GAVE, 1500, BDT, day, ""))
        assertEquals(1500L, l.getLoan(id)?.amount)
        assertNull(l.getLoan(id)?.note)
        l.revertLoan(before)
        assertEquals(before, l.getLoan(id))
        val removed = l.deleteLoan(id)!!
        assertNull(l.getLoan(id))
        l.restoreLoan(removed)
        assertEquals(before, l.getLoan(id))
    }

    @Test fun refusesAZeroAmountOrAMissingPerson() {
        val a = l.createPerson("Alpha Person")
        assertThrows(LoanError::class.java) { loan(a, LoanDir.GAVE, 0) }
        assertThrows(LoanError::class.java) { loan(999, LoanDir.GAVE, 5) }
    }

    @Test fun settleUpBringsOneCurrencyToZeroEitherWay() {
        val a = l.createPerson("Alpha Person")
        loan(a, LoanDir.GAVE, 250000, day - 9)
        loan(a, LoanDir.GOT, 3000, day - 9, currency = "USD")
        val id = l.settleUp(a, BDT, day)!!
        val r = l.getLoan(id)!!
        assertEquals(LoanDir.GOT, r.dir); assertEquals(250000L, r.amount); assertEquals("Settled up", r.note)
        assertEquals(0L, l.personBalances(a).first { it.currency == BDT }.balance)
        assertNull(l.settleUp(a, BDT, day))
        val usd = l.getLoan(l.settleUp(a, "USD", day)!!)!!
        assertEquals(LoanDir.GAVE, usd.dir)
        assertEquals(emptyList<CurrencyBalance>(), l.listPeople()[0].balances)
    }

    @Test fun deletingAPersonRemovesTheirRecordsAndUndoBringsAllBack() {
        val a = l.createPerson("Alpha Person")
        loan(a, LoanDir.GAVE, 1000)
        val saved = l.deletePerson(a)!!
        assertEquals(1, saved.records.size)
        assertEquals(emptyList<PersonRow>(), l.listPeople())
        assertEquals(0L, l.owedTotals(BDT).first)
        l.undeletePerson(saved)
        val p = l.listPeople().single()
        assertEquals("Alpha Person", p.name)
        assertEquals(listOf(CurrencyBalance(BDT, 1000)), p.balances)
    }

    @Test fun restoringARecordOfADeletedPersonDoesNothing() {
        val a = l.createPerson("Alpha Person")
        val id = loan(a, LoanDir.GAVE, 1000)
        val row = l.deleteLoan(id)!!
        l.deletePerson(a)
        l.restoreLoan(row)
        assertNull(l.getLoan(id))
    }

    @Test fun loansMoveHomesBalanceButNeverItsExpenses() {
        val a = l.createPerson("Alpha Person")
        loan(a, LoanDir.GAVE, 1000)
        val s = q.periodSummary(BDT, DayRange(day, day))
        assertEquals(0L, s.totals.expense)
        assertEquals(1000L, s.totals.lent)
        assertEquals(-1000L, s.balance)
    }
}
