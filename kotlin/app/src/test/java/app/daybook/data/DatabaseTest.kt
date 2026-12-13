package app.daybook.data

import androidx.test.core.app.ApplicationProvider
import app.daybook.lib.DayRange
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The database on real SQLite (Robolectric). Same cases as src/db/backup.test.ts. */
@RunWith(RobolectricTestRunner::class)
class DatabaseTest {
    private lateinit var db: DayBookDb
    private val text = javaClass.classLoader!!.getResource("small-backup.json")!!.readText()

    @Before fun open() {
        db = DayBookDb(ApplicationProvider.getApplicationContext(), name = null) // in memory
    }

    @After fun close() = db.close()

    private fun backup() = (BackupFormat.parse(text) as BackupFormat.ParseResult.Ok).backup

    /** Every row of every table exactly as SQLite stores it. */
    private fun dump(): Map<String, List<List<String?>>> =
        listOf("accounts", "categories", "entries", "people", "loan_entries", "transfers", "adjustments").associateWith { table ->
            db.query("SELECT * FROM $table ORDER BY id") { c -> (0 until c.columnCount).map { c.getString(it) } }
        }

    @Test fun freshDatabaseHasCashAndTheStarterCategories() {
        db.seedIfEmpty(5)
        val accounts = BackupStore.read(db).accounts
        assertEquals(1, accounts.size)
        assertEquals("Cash", accounts[0].name)
        val q = Queries(db)
        assertEquals(listOf("Food", "Transport", "Rent", "Bills", "Shopping", "Health", "Mobile & Net", "Family", "Fun", "Education"),
            q.activeCategories(CategoryType.EXPENSE).map { it.name })
        assertEquals(listOf("Salary", "Business", "Freelance", "Gift", "Other"), q.activeCategories(CategoryType.INCOME).map { it.name })
        db.seedIfEmpty(6) // only once
        assertEquals(15L, db.longQuery("SELECT count(*) FROM categories"))
    }

    @Test fun restoreThenBackupGivesTheSameText() {
        db.seedIfEmpty()
        BackupStore.restore(db, backup().data)
        val again = BackupStore.create(db, backup().settings, now = backup().exportedAt)
        assertEquals(text, BackupFormat.serialize(again))
    }

    @Test fun wipeLeavesOnlyCash() {
        BackupStore.restore(db, backup().data)
        BackupStore.wipeAll(db, 777)
        val d = dump()
        assertEquals(listOf(listOf("1", "Cash", "CASH", "cash", "#1FA37A", "1", null, "777")), d["accounts"])
        assertTrue(d.filterKeys { it != "accounts" }.values.all { it.isEmpty() })
    }

    @Test fun aFailedRestoreChangesNothing() {
        BackupStore.restore(db, backup().data)
        val before = dump()
        val data = backup().data
        val broken = data.copy(entries = data.entries + data.entries[0].copy(id = 999, categoryId = 4242))
        try {
            BackupStore.restore(db, broken)
            throw AssertionError("should have failed")
        } catch (_: android.database.SQLException) {
        }
        assertEquals(before, dump())
    }

    @Test fun newRowsAfterARestoreGetFreshIds() {
        BackupStore.restore(db, backup().data)
        db.db.execSQL("INSERT INTO entries (amount, currency, category_id, epoch_day, created_at, updated_at) VALUES (1, 'BDT', 1, 1, 1, 1)")
        assertTrue(db.longQuery("SELECT max(id) FROM entries") > 12)
        // and it went to Cash by default
        assertEquals(1L, db.longQuery("SELECT account_id FROM entries ORDER BY id DESC LIMIT 1"))
    }

    @Test fun foreignKeysAreOn() {
        try {
            db.db.execSQL("INSERT INTO entries (amount, currency, category_id, epoch_day, created_at, updated_at) VALUES (1, 'BDT', 4242, 1, 1, 1)")
            throw AssertionError("should have failed")
        } catch (_: android.database.SQLException) {
        }
    }

    @Test fun totalsAndBalances() {
        BackupStore.restore(db, backup().data)
        val q = Queries(db)
        // December 2026 in BDT: salary 900, fee 18.50 expense, lent 1, correction −25.
        val dec = q.periodSummary("BDT", DayRange(20788, 20818))
        assertEquals(Totals(income = 90000, expense = 1850, lent = 100, gotBack = 0, adjusted = -2500), dec.totals)
        assertEquals(0L, dec.carriedOver)
        assertEquals(90000L - 1850 - 100 - 2500, dec.balance)
        // Carried over into the next period.
        val later = q.periodSummary("BDT", DayRange(20792, 20818))
        assertEquals(90000L - 1850, later.carriedOver)
        assertEquals(dec.balance, later.balance)
        // Accounts: transfer of 1,000 from bKash to Cash; fee is a bKash expense.
        val accounts = q.accountBalances("BDT", 20818)
        assertEquals(listOf("Cash" to 100000L - 100, "bKash" to 90000L - 1850 - 100000 - 2500), accounts.map { it.name to it.balance })
        assertEquals(dec.balance, accounts.sumOf { it.balance })
        // Before the transfer day only the salary is in bKash.
        assertEquals(listOf(0L, 90000L), q.accountBalances("BDT", 20790).map { it.balance })
        assertEquals(listOf("BDT", "USD"), q.currenciesInUse("BDT"))
        assertEquals(listOf("USD", "BDT"), q.currenciesInUse("USD"))
        assertEquals(500L, q.periodSummary("USD", DayRange(20788, 20818)).totals.expense)
    }

    @Test fun archivedAccountsShowOnlyWhileTheyHoldMoney() {
        val data = backup().data
        val archived = data.copy(accounts = data.accounts.map { if (it.id == 2L) it.copy(archivedAt = 50) else it })
        BackupStore.restore(db, archived)
        val q = Queries(db)
        assertEquals(listOf(false, true), q.accountBalances("BDT", 20818).map { it.archived })
        assertEquals(listOf("Cash"), q.accountBalances("BDT", 20700).map { it.name })
    }

    @Test fun homeQueriesMatchBackup() {
        val q = Queries(db)
        assertFalse(q.hasAnyData())
        assertFalse(q.hasSeveralAccounts())

        BackupStore.restore(db, backup().data)
        assertTrue(q.hasAnyData())
        assertTrue(q.hasSeveralAccounts())

        val dec = DayRange(20788, 20818)
        val expCats = q.totalsByCategory(CategoryType.EXPENSE, "BDT", dec)
        assertEquals(listOf("Food" to 1850L), expCats.map { it.name to it.total })
        val incCats = q.totalsByCategory(CategoryType.INCOME, "BDT", dec)
        assertEquals(listOf("Salary" to 90000L), incCats.map { it.name to it.total })

        val recent = q.recentEntries("BDT", 20795)
        assertEquals(listOf(1850L, 90000L), recent.map { it.amount })
        val moves = q.recentTransfers("BDT", 20795)
        assertEquals(listOf("bKash" to "Cash"), moves.map { it.fromName to it.toName })

        val closing = q.closingBalances("BDT", dec)
        assertEquals(90000L, closing[20790])
        assertEquals(90000L - 1850L, closing[20791])
        assertEquals(90000L - 1850L - 2500L, closing[20792])
        assertEquals(q.periodSummary("BDT", dec).balance, closing[20799])

        // Day 20791 has expense 1850; day 20790 had no expense (only 90000 income).
        val stats = q.dayStats("BDT", 20791)
        assertEquals(DayStats(expense = 1850L, income = 0L, count = 1L, weekAverage = 0L), stats)
        // Day 20792 has 0 today and 1850 over the 7 days before -> round(1850 / 7) = 264.
        assertEquals(264L, q.dayStats("BDT", 20792).weekAverage)

        assertEquals(listOf("Sample Friend" to 100L), q.loanBalances("BDT").map { it.name to it.balance })

        // Statistics queries match Home's summary
        val byDay = q.dailyTotals(CategoryType.EXPENSE, "BDT", dec)
        assertEquals(1850L, byDay.values.sum())
        assertEquals(TypeTotal(1850L, 1L), q.typeTotal(CategoryType.EXPENSE, "BDT", dec))
        assertEquals(90000L, q.typeTotal(CategoryType.INCOME, "BDT", dec).total)
        assertEquals(listOf(1850L), q.categoryEntries(1L, "BDT", dec).map { it.amount })
    }
}
