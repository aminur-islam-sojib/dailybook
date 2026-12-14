package app.daybook.data

import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Same cases as src/db/importBackup.test.ts, plus the CoinPie cases from
 * src/db/backup.test.ts and src/db/loans.test.ts. Made-up names.
 */
@RunWith(RobolectricTestRunner::class)
class CoinPieImportTest {
    private lateinit var db: DayBookDb
    private val opts = CoinPieSample.OPTS

    @Before fun open() {
        db = DayBookDb(ApplicationProvider.getApplicationContext(), name = null)
    }

    @After fun close() = db.close()

    private fun count(table: String) = db.longQuery("SELECT COUNT(*) FROM $table")
    private fun n(sql: String) = db.longQuery(sql)
    private fun exec(sql: String) = db.write { it.execSQL(sql) }

    private fun seedStarterCategories() = db.write {
        it.execSQL(
            """INSERT INTO categories (name, type, icon, color, position, created_at) VALUES
              ('Food', 'EXPENSE', 'silverware-fork-knife', '#FF5A1F', 1, 1),
              ('Rent', 'EXPENSE', 'home', '#141210', 2, 1),
              ('Salary', 'INCOME', 'cash', '#1FA37A', 1, 1)""",
        )
        it.execSQL("INSERT INTO entries (amount, currency, category_id, epoch_day, created_at, updated_at) VALUES (999, 'BDT', 1, 20000, 5, 5)")
    }

    private fun run(rows: CoinPie.Rows, mode: ImportMode, now: Long) = CoinPieImport.run(db, rows, mode, now)

    @Test fun replaceWipesExistingDataAndImportsEverything() {
        seedStarterCategories()
        val r = run(CoinPieSample.rows(), ImportMode.REPLACE, 1)
        assertEquals(ImportResult(categoriesAdded = 8, categoriesMatched = 0, entriesAdded = 5, peopleAdded = 2, loansAdded = 4, duplicatesSkipped = 0), r)
        assertEquals(8, count("categories"))
        assertEquals(5, count("entries"))
        // Gift exists as both an expense and an income category.
        assertEquals(2, n("SELECT COUNT(*) FROM categories WHERE name = 'Gift'"))
    }

    @Test fun mergeReusesMatchingCategoriesAndKeepsExistingEntries() {
        seedStarterCategories()
        val r = run(CoinPieSample.rows(), ImportMode.MERGE, 1)
        assertEquals(2, r.categoriesMatched) // Food, Salary
        assertEquals(6, r.categoriesAdded)
        assertEquals(6, count("entries"))
        // New categories go after the existing ones.
        assertTrue(n("SELECT position FROM categories WHERE name = 'Transport'") > 2)
    }

    @Test fun mergeTwiceAddsNothingTheSecondTime() {
        val rows = CoinPieSample.rows()
        run(rows, ImportMode.MERGE, 1)
        val again = run(rows, ImportMode.MERGE, 2)
        assertEquals(ImportResult(0, again.categoriesMatched, 0, 0, 0, 9), again)
        assertEquals(5, count("entries"))
        assertEquals(4, count("loan_entries"))
    }

    @Test fun mergeAfterArchivingACategoryKeepsItArchivedAndGivesItTheEntries() {
        val rows = CoinPieSample.rows()
        run(rows, ImportMode.MERGE, 1)
        exec("UPDATE categories SET archived_at = 7 WHERE name = 'Transport'")
        val again = run(rows, ImportMode.MERGE, 2)
        assertEquals(0, again.categoriesAdded)
        assertEquals(0, again.entriesAdded)
        assertEquals(0, n("SELECT COUNT(*) FROM categories WHERE name = 'Transport' AND archived_at IS NULL"))

        // A newer backup with another Transport entry adds it to the archived category, not a new copy.
        val base = CoinPieSample.rows()
        val newer = base.copy(entries = base.entries + base.entries.first { it.amount == 1000L }.copy(createdAt = 999))
        val r = run(newer, ImportMode.MERGE, 3)
        assertEquals(0, r.categoriesAdded)
        assertEquals(1, r.entriesAdded)
        assertEquals(2, n("SELECT COUNT(*) FROM entries JOIN categories c ON c.id = category_id WHERE c.name = 'Transport'"))
        assertEquals(1, n("SELECT COUNT(*) FROM categories WHERE name = 'Transport'"))
    }

    @Test fun mergeAfterRenamingACategoryDoesNotBringBackAnEmptyCopy() {
        val rows = CoinPieSample.rows()
        run(rows, ImportMode.MERGE, 1)
        exec("UPDATE categories SET name = 'Travel' WHERE name = 'Transport'")
        assertEquals(0, run(rows, ImportMode.MERGE, 2).categoriesAdded)
        assertEquals(0, n("SELECT COUNT(*) FROM categories WHERE name = 'Transport'"))
    }

    @Test fun countsOnlyCategoriesThatWereAlreadyThereAsMatched() {
        val base = CoinPieSample.rows()
        val rows = base.copy(categories = base.categories + base.categories.first { it.name == "Transport" }.copy(key = 9998, name = "transport"))
        assertEquals(0, run(rows, ImportMode.REPLACE, 1).categoriesMatched)
    }

    @Test fun matchesCategoryNamesIgnoringCaseInAnyAlphabet() {
        exec(
            "INSERT INTO categories (name, type, icon, color, position, created_at) VALUES " +
                "('TRANSPORT', 'EXPENSE', 'bus', '#2F80ED', 1, 1), ('ÉDUCATION', 'EXPENSE', 'school', '#6E655C', 2, 1)",
        )
        val base = CoinPieSample.rows()
        val rows = base.copy(categories = base.categories + base.categories[0].copy(key = 9999, name = "éducation"))
        val r = run(rows, ImportMode.MERGE, 1)
        assertEquals(1, n("SELECT COUNT(*) FROM categories WHERE lower(name) = 'transport'"))
        assertEquals(1, n("SELECT COUNT(*) FROM categories WHERE name LIKE '%DUCATION' OR name LIKE '%ducation'"))
        assertTrue(r.categoriesMatched >= 2)
    }

    @Test fun givesTheMergedFriendOneBalance() {
        run(CoinPieSample.rows(), ImportMode.REPLACE, 1)
        val rows = db.query(
            "SELECT p.name, SUM(CASE WHEN dir = 'GAVE' THEN amount ELSE -amount END) FROM loan_entries l JOIN people p ON p.id = l.person_id GROUP BY p.id ORDER BY p.id",
        ) { it.getString(0) to it.getLong(1) }
        assertEquals(listOf("Sample Friend" to 250000L, "Test Person" to 6000L), rows)
    }

    @Test fun twoSameNamePeopleBecomeOnePersonInLendAndBorrow() {
        run(CoinPieSample.rows(), ImportMode.REPLACE, 1)
        val loans = Loans(db)
        val friend = loans.listPeople().filter { it.person.name.lowercase() == "sample friend" }
        assertEquals(1, friend.size)
        // The sample lends 1,000 + 2,000 and gets 500 back.
        assertEquals(listOf(CurrencyBalance("BDT", 250000)), friend[0].balances)
        assertEquals(Pair(256000L, 0L), loans.owedTotals("BDT"))
    }

    @Test fun savesNothingIfSomethingFailsPartWay() {
        seedStarterCategories()
        val base = CoinPieSample.rows()
        val rows = base.copy(entries = base.entries + base.entries[0].copy(categoryKey = 12345, createdAt = 999)) // no such category
        assertThrows(Exception::class.java) { run(rows, ImportMode.REPLACE, 1) }
        assertEquals(1, count("entries")) // the original entry is still there
        assertEquals(3, count("categories"))
    }

    @Test fun recordsTheImportInMeta() {
        run(CoinPieSample.rows(), ImportMode.REPLACE, 42)
        val meta = db.query("SELECT value FROM meta WHERE key = 'last_import'") { it.getString(0) }.single()
        assertTrue(meta, meta.startsWith("""{"at":42,"mode":"replace","categoriesAdded":8,"categoriesMatched":0,"entriesAdded":5,"""))
    }

    @Test fun aReplaceImportClearsTransfersAndCorrectionsButKeepsTheAccounts() {
        val accounts = Accounts(db)
        val wallet = accounts.create(AccountInput("Wallet", AccountKind.MOBILE, "cellphone", "#E2136E"))
        accounts.create(AccountInput("Bank", AccountKind.BANK, "bank", "#2F80ED"))
        val c = Categories(db).create(CategoryType.EXPENSE, CategoryInput("Food", "food", false, "#FF5A1F"))
        Entries(db).add(EntryInput(c, 5000, "BDT", 20000, null, wallet))
        Transfers(db).add(TransferInput(wallet, DayBookDb.CASH_ACCOUNT_ID, 1000, "BDT", 20000, null, 50))
        accounts.setBalance(wallet, "BDT", 9000, 20000)
        run(CoinPieSample.rows(), ImportMode.REPLACE, 1)
        assertEquals(0, count("transfers"))
        assertEquals(0, count("adjustments"))
        assertEquals(3, count("accounts"))
        assertEquals(listOf(DayBookDb.CASH_ACCOUNT_ID), db.query("SELECT DISTINCT account_id FROM entries") { it.getLong(0) })
    }

    @Test fun remembersTheLastBackup() {
        assertNull(BackupStore.readLastBackup(db))
        BackupStore.recordBackup(db, LastBackup(5, "a.json", "Download", 3))
        BackupStore.recordBackup(db, LastBackup(6, "b.json", "Download", 4))
        assertEquals(LastBackup(6, "b.json", "Download", 4), BackupStore.readLastBackup(db))
        assertEquals(
            """{"at":6,"fileName":"b.json","folder":"Download","entries":4}""",
            db.query("SELECT value FROM meta WHERE key = 'last_backup'") { it.getString(0) }.single(),
        )
    }
}
