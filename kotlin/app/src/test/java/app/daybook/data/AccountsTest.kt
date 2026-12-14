package app.daybook.data

import androidx.test.core.app.ApplicationProvider
import app.daybook.lib.DayRange
import app.daybook.lib.Dates
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Same cases as src/db/accounts.test.ts (all but the Drizzle migration), with made-up names. */
@RunWith(RobolectricTestRunner::class)
class AccountsTest {
    private lateinit var db: DayBookDb
    private lateinit var a: Accounts
    private lateinit var tr: Transfers
    private lateinit var q: Queries
    private lateinit var e: Entries
    private lateinit var l: Loans
    private val food = 1L
    private val salary = 2L
    private fun d(day: Int) = Dates.toEpochDay(2026, 12, day)
    private val dec get() = DayRange(d(1), d(31))

    private fun balances(upTo: Int = d(31), currency: String = "BDT") =
        q.accountBalances(currency, upTo).associate { it.name to it.balance }
    private fun entry(cat: Long, amount: Long, day: Int, account: Long? = null, currency: String = "BDT", note: String? = null, now: Long = System.currentTimeMillis()) =
        e.add(EntryInput(cat, amount, currency, day, note, account), now)
    private fun move(from: Long, to: Long, amount: Long, day: Int, fee: Long = 0, note: String? = null, currency: String = "BDT", now: Long = System.currentTimeMillis()) =
        tr.add(TransferInput(from, to, amount, currency, day, note, fee), now)
    private fun bkash() = a.create(AccountInput("bKash", AccountKind.MOBILE, "cellphone", "#E2136E"), 10)
    private fun bank(now: Long = 11) = a.create(AccountInput("Bank", AccountKind.BANK, "bank", "#2F80ED"), now)
    private fun names() = q.listActiveAccounts().map { it.name }
    private fun count(table: String) = db.longQuery("SELECT count(*) FROM $table")

    @Before fun open() {
        db = DayBookDb(ApplicationProvider.getApplicationContext(), name = null)
        a = Accounts(db); tr = Transfers(db); q = Queries(db); e = Entries(db); l = Loans(db)
        db.write {
            it.execSQL(
                "INSERT INTO categories (id, name, type, icon, color, position, created_at) VALUES " +
                    "(1, 'Food', 'EXPENSE', 'food', '#FF5A1F', 1, 1), (2, 'Salary', 'INCOME', 'cash', '#1FA37A', 1, 1)",
            )
        }
    }

    @After fun close() = db.close()

    @Test fun startsWithCashAndNewRowsLandInIt() {
        assertEquals(listOf("Cash"), names())
        val id = entry(food, 500, d(1))
        assertEquals(1L, e.get(id)!!.accountId)
    }

    @Test fun createsRenamesAndKeepsNamesUnique() {
        val id = bkash()
        assertEquals(listOf("Cash" to 1L, "bKash" to 2L), q.listActiveAccounts().map { it.name to it.position })
        val dup = assertThrows(AccountError::class.java) { a.create(AccountInput(" BKASH ", AccountKind.MOBILE, "cellphone", "#000000")) }
        assertTrue(dup.message!!.contains("already have"))
        assertThrows(AccountError::class.java) { a.create(AccountInput("  ", AccountKind.OTHER, "cash", "#000000")) }
        a.update(id, AccountInput("bKash personal", AccountKind.MOBILE, "cellphone", "#E2136E"))
        assertEquals("bKash personal", q.listActiveAccounts()[1].name)
    }

    @Test fun neverRemovesCashArchivesUsedDeletesUnused() {
        assertThrows(AccountError::class.java) { a.archive(1) }
        assertThrows(AccountError::class.java) { a.delete(1) }
        val used = bkash()
        entry(food, 100, d(2), used)
        assertTrue(assertThrows(AccountError::class.java) { a.delete(used) }.message!!.contains("Archive"))
        a.archive(used, 99)
        assertEquals(listOf("Cash"), names())
        val listed = q.accountBalances("BDT", d(31))
        assertEquals(listOf("Cash", "bKash"), listed.map { it.name })
        assertTrue(listed[1].archived); assertEquals(-100L, listed[1].balance)
        a.restore(used)
        assertEquals(listOf("Cash", "bKash"), names())

        val unused = a.create(AccountInput("Nagad", AccountKind.MOBILE, "cellphone", "#F7931E"))
        val row = a.delete(unused)!!
        assertEquals(listOf("Cash", "bKash"), names())
        a.undelete(row)
        assertEquals(listOf("Cash", "bKash", "Nagad"), names())
    }

    @Test fun reorders() {
        val b = bkash()
        a.reorder(listOf(b, 1))
        assertEquals(listOf("bKash", "Cash"), names())
    }

    @Test fun startsOnTheAccountLastUsedForTheSameKind() {
        assertEquals(1L, q.defaultAccountId("EXPENSE"))
        val b = bkash()
        val bk = bank()
        entry(salary, 100, d(1), bk, now = 1)
        entry(food, 100, d(1), b, now = 2)
        assertEquals(bk, q.defaultAccountId("INCOME"))
        assertEquals(b, q.defaultAccountId("EXPENSE"))
        assertEquals(b, q.defaultAccountId("LOAN"))
        val p = l.createPerson("Test Person")
        l.addLoan(LoanInput(p, LoanDir.GAVE, 5, "BDT", d(1), null, bk), 3)
        assertEquals(bk, q.defaultAccountId("LOAN"))
        a.archive(bk)
        assertEquals(b, q.defaultAccountId("INCOME"))
        assertEquals(b, q.defaultAccountId("LOAN"))
    }

    @Test fun namesTheAccountInRecentOnceThereIsMoreThanOne() {
        assertFalse(q.hasSeveralAccounts())
        val b = bkash()
        entry(food, 100, d(5), b)
        assertTrue(q.hasSeveralAccounts())
        assertEquals("bKash", q.recentEntries("BDT", d(5)).single().accountName)
    }

    @Test fun pickerListsActivePlusAnArchivedOneBeingEdited() {
        val b = bkash()
        a.archive(b)
        assertEquals(listOf("Cash"), q.pickerAccounts().map { it.name })
        assertEquals(listOf("Cash", "bKash"), q.pickerAccounts(b).map { it.name })
        assertEquals(listOf("Cash"), q.pickerAccounts(1).map { it.name })
    }

    @Test fun balancesAddEverythingPerAccount() {
        val b = bkash()
        entry(salary, 5_000_000, d(1), b)
        entry(food, 20_000, d(2))
        val p = l.createPerson("Test Person")
        l.addLoan(LoanInput(p, LoanDir.GAVE, 50_000, "BDT", d(3), null, b))
        move(b, 1, 1_000_000, d(4), fee = 18_500)
        a.setBalance(1, "BDT", 1_000_000, d(5))

        assertEquals(mapOf("Cash" to -20_000L, "bKash" to 5_000_000L - 50_000), balances(d(3)))
        assertEquals(mapOf("Cash" to 1_000_000L, "bKash" to 5_000_000L - 50_000 - 1_000_000 - 18_500), balances())
        assertEquals(mapOf("Cash" to 0L, "bKash" to 0L), balances(d(31), "USD"))
        val total = balances().values.sum()
        assertEquals(total, q.periodSummary("BDT", dec).balance)
        assertEquals(total, q.closingBalances("BDT", dec)[d(5)])
    }

    @Test fun correctionsCountInTheBalanceButNotAsIncomeOrExpense() {
        a.setBalance(1, "BDT", 300_000, d(1))
        val s = q.periodSummary("BDT", dec)
        assertEquals(0L, s.totals.income); assertEquals(0L, s.totals.expense)
        assertEquals(300_000L, s.totals.adjusted); assertEquals(300_000L, s.balance)
        assertEquals(300_000L, q.periodSummary("BDT", DayRange(d(2), d(31))).carriedOver)
        assertTrue(q.hasAnyData())
        assertEquals(listOf("USD", "BDT"), q.currenciesInUse("USD"))
    }

    @Test fun accountPageListsEverythingNewestFirst() {
        val b = bkash()
        entry(salary, 500_000, d(1), b, note = "Dec", now = 1)
        entry(food, 300, d(2), b, now = 2)
        entry(food, 999, d(2), now = 3) // Cash: not listed
        entry(food, 777, d(2), b, currency = "USD", now = 4) // USD: not listed
        val p = l.createPerson("Test Person")
        l.addLoan(LoanInput(p, LoanDir.GAVE, 1000, "BDT", d(3), null, b), 5)
        move(b, 1, 20_000, d(4), fee = 370, note = "ATM", now = 6)
        move(1, b, 5000, d(5), now = 7)
        a.setBalance(b, "BDT", 480_000, d(6), 8)
        entry(food, 1, d(20), b, now = 9) // outside the range

        val rows = q.accountActivity(b, "BDT", DayRange(d(1), d(10)))
        assertEquals(
            listOf(
                Triple("correction", 480_000L - (500_000 - 300 - 1000 - 20_000 - 370 + 5000), null),
                Triple("transfer-in", 5000L, "Cash"),
                Triple("transfer-out", -20_000L, "Cash"),
                Triple("entry", -370L, "Fees & charges"),
                Triple("loan", -1000L, "Test Person"),
                Triple("entry", -300L, "Food"),
                Triple("entry", 500_000L, "Salary"),
            ),
            rows.map { Triple(it.kind, it.amount, it.title) },
        )
        val loan = rows.first { it.kind == "loan" }
        assertEquals("GAVE", loan.dir); assertNull(loan.icon); assertFalse(loan.isEmoji)
        val out = rows.first { it.kind == "transfer-out" }
        assertEquals("ATM", out.note); assertEquals("cash", out.icon); assertEquals("#1FA37A", out.color)
        assertEquals(q.accountBalance(b, "BDT", d(10)) - q.accountBalance(b, "BDT", d(0)), rows.sumOf { it.amount })
    }

    @Test fun transferFeeIsAnExpenseFromTheSource() {
        val b = bkash()
        val id = move(b, 1, 500_000, d(6), fee = 9250, note = " cash out ", now = 7)
        val t = tr.getWithFee(id)!!
        assertEquals(500_000L, t.transfer.amount); assertEquals(9250L, t.fee); assertEquals("cash out", t.transfer.note)
        val fee = e.get(t.transfer.feeEntryId!!)!!
        assertEquals(9250L, fee.amount); assertEquals(b, fee.accountId); assertEquals(d(6), fee.epochDay)
        assertEquals("Transfer fee: bKash → Cash", fee.note)
        val cat = q.getCategory(fee.categoryId)!!
        assertEquals("Fees & charges", cat.name); assertEquals("EXPENSE", cat.type)
        val s = q.periodSummary("BDT", dec)
        assertEquals(0L, s.totals.income); assertEquals(9250L, s.totals.expense)
        assertEquals(mapOf("Cash" to 500_000L, "bKash" to -509_250L), balances())
        move(1, b, 100, d(7), fee = 1)
        assertEquals(1, q.activeCategories("EXPENSE").count { it.name == "Fees & charges" })
    }

    @Test fun keepsTheFeeInStepWhenEdited() {
        val b = bkash()
        val base = TransferInput(b, 1, 500_000, "BDT", d(6), null, 0)
        val id = tr.add(base)
        assertNull(tr.getWithFee(id)!!.transfer.feeEntryId)
        tr.update(id, base.copy(fee = 5000))
        val feeId = tr.getWithFee(id)!!.transfer.feeEntryId!!
        assertEquals(5000L, tr.getWithFee(id)!!.fee)
        tr.update(id, base.copy(fromAccountId = 1, toAccountId = b, epochDay = d(8), fee = 6000))
        assertEquals(feeId, tr.getWithFee(id)!!.transfer.feeEntryId)
        val fee = e.get(feeId)!!
        assertEquals(6000L, fee.amount); assertEquals(1L, fee.accountId); assertEquals(d(8), fee.epochDay)
        assertEquals("Transfer fee: Cash → bKash", fee.note)
        tr.update(id, base)
        assertNull(tr.getWithFee(id)!!.transfer.feeEntryId)
        assertNull(e.get(feeId))
    }

    @Test fun deletesWithItsFeeAndUndoBringsBothBack() {
        val b = bkash()
        val id = move(b, 1, 1000, d(6), fee = 20)
        val before = balances()
        val saved = tr.delete(id)!!
        assertEquals(mapOf("Cash" to 0L, "bKash" to 0L), balances())
        tr.restore(saved)
        assertEquals(before, balances())
        assertEquals(20L, tr.getWithFee(id)!!.fee)
    }

    @Test fun deletingJustTheFeeEntryLeavesTheTransferWithoutAFee() {
        val b = bkash()
        val id = move(b, 1, 1000, d(6), fee = 20)
        e.delete(tr.get(id)!!.feeEntryId!!)
        val t = tr.getWithFee(id)!!
        assertNull(t.transfer.feeEntryId); assertEquals(0L, t.fee)
    }

    @Test fun startsANewTransferOnTheLastPairOrTheAccountItWasOpenedFrom() {
        assertNull(tr.defaultPair())
        val b = bkash()
        val bk = bank()
        assertEquals(b to 1L, tr.defaultPair())
        move(bk, b, 100, d(6), now = 20)
        assertEquals(bk to b, tr.defaultPair())
        assertEquals(bk to b, tr.defaultPair(bk))
        assertEquals(1L to b, tr.defaultPair(1))
        a.archive(bk)
        assertEquals(b to 1L, tr.defaultPair())
        assertEquals(b to 1L, tr.defaultPair(bk))
    }

    @Test fun listsRecentTransfersWithBothNames() {
        val b = bkash()
        val id = move(b, 1, 1000, d(6), note = "ATM", now = 7)
        move(b, 1, 50, d(6), currency = "USD", now = 8)
        move(1, b, 9, d(1), now = 9)
        assertEquals(listOf(RecentTransfer(id, 1000, d(6), 7, "ATM", "bKash", "Cash")), q.recentTransfers("BDT", d(8)))
    }

    @Test fun refusesNonsense() {
        val b = bkash()
        val ok = TransferInput(b, 1, 1000, "BDT", d(6), null, 0)
        assertTrue(assertThrows(AccountError::class.java) { tr.add(ok.copy(toAccountId = b)) }.message!!.contains("different"))
        assertTrue(assertThrows(AccountError::class.java) { tr.add(ok.copy(amount = 0)) }.message!!.contains("more than zero"))
        assertTrue(assertThrows(AccountError::class.java) { tr.add(ok.copy(fee = -1)) }.message!!.contains("fee"))
        assertTrue(assertThrows(AccountError::class.java) { tr.add(ok.copy(toAccountId = 99)) }.message!!.contains("both accounts"))
        assertEquals(0L, count("transfers"))
    }

    @Test fun menuListsAccountsWithRecordCounts() {
        val b = bkash()
        val bk = bank()
        entry(food, 100, d(2), b)
        move(b, 1, 5, d(2))
        a.archive(bk)
        val lists = a.list()
        assertEquals(listOf("Cash" to 1L, "bKash" to 2L), lists.active.map { it.name to it.records })
        assertEquals(listOf("Bank"), lists.archived.map { it.name })
    }

    @Test fun movesAnAccountUpOrDown() {
        val b = bkash()
        assertTrue(a.move(b, -1))
        assertEquals(listOf("bKash", "Cash"), names())
        assertFalse(a.move(b, -1))
        assertFalse(a.move(1, 1))
    }

    @Test fun setUpCreatesTickedAccountsWithStartingBalancesAndUndoRemovesThem() {
        entry(food, 300, d(2)) // Cash: −300
        val result = a.setUp(
            listOf(SetupItem(accountId = 1, balance = 2000), SetupItem(input = ACCOUNT_PRESETS[0], balance = 5000), SetupItem(input = ACCOUNT_PRESETS[3], balance = null)),
            "BDT", d(10), 50,
        )
        assertEquals(2, result.accountIds.size)
        assertEquals(mapOf("Cash" to 2000L, "bKash" to 5000L, "Bank" to 0L), balances())
        val s = q.periodSummary("BDT", dec)
        assertEquals(0L, s.totals.income); assertEquals(300L, s.totals.expense); assertEquals(7300L, s.totals.adjusted)
        a.undoSetUp(result)
        assertEquals(mapOf("Cash" to -300L), balances())
    }

    @Test fun setUpSavesNothingIfOneNameClashes() {
        bkash()
        assertThrows(AccountError::class.java) {
            a.setUp(listOf(SetupItem(input = ACCOUNT_PRESETS[3], balance = 10), SetupItem(input = ACCOUNT_PRESETS[0], balance = 10)), "BDT", d(10))
        }
        assertEquals(listOf("Cash", "bKash"), names())
        assertEquals(0L, count("adjustments"))
    }

    @Test fun setBalanceSavesOnlyTheDifference() {
        val b = bkash()
        entry(salary, 100_000, d(1), b)
        assertNull(a.setBalance(b, "BDT", 100_000, d(2)))
        val fix = a.setBalance(b, "BDT", 95_000, d(2), 3)!!
        assertEquals(Adjustment(fix.id, b, -5000, "BDT", d(2), null, 3), fix)
        assertEquals(95_000L, balances()["bKash"])
        entry(food, 1000, d(3), b)
        assertEquals(94_000L, balances()["bKash"])
        a.setBalance(b, "BDT", -2000, d(4))
        assertEquals(-2000L, balances()["bKash"])
        val removed = a.deleteAdjustment(fix.id)!!
        assertEquals(100_000L, balances(d(2))["bKash"])
        a.restoreAdjustment(removed)
        assertEquals(95_000L, balances(d(2))["bKash"])
    }
}
