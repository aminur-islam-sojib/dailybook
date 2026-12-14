package app.daybook.data

import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Same cases as src/db/entries.test.ts, plus transfers' delete and Undo. */
@RunWith(RobolectricTestRunner::class)
class EntriesTest {
    private lateinit var db: DayBookDb
    private lateinit var e: Entries

    private fun input(categoryId: Long, amount: Long, note: String? = null, epochDay: Int = 20000) =
        EntryInput(categoryId, amount, "BDT", epochDay, note)

    @Before fun open() {
        db = DayBookDb(ApplicationProvider.getApplicationContext(), name = null)
        e = Entries(db)
        db.write { d ->
            d.execSQL(
                "INSERT INTO categories (id, name, type, icon, color, position, created_at) VALUES " +
                    "(1, 'Food', 'EXPENSE', 'silverware-fork-knife', '#FF5A1F', 1, 0), " +
                    "(2, 'Transport', 'EXPENSE', 'bus', '#2F80ED', 2, 0), " +
                    "(3, 'Old', 'EXPENSE', 'bus', '#000000', 3, 0), " +
                    "(11, 'Salary', 'INCOME', 'cash', '#1FA37A', 1, 0)",
            )
        }
    }

    @After fun close() = db.close()

    @Test fun addsReadsAndUpdatesAnEntry() {
        val id = e.add(input(1, 12000, "  lunch "), now = 100)
        val a = e.get(id)!!
        assertEquals(listOf(12000L, "lunch", 100L, 100L), listOf(a.amount, a.note, a.createdAt, a.updatedAt))
        e.update(id, input(2, 5000, "   "), now = 200)
        val b = e.get(id)!!
        assertEquals(listOf(2L, 5000L, null, 100L, 200L), listOf(b.categoryId, b.amount, b.note, b.createdAt, b.updatedAt))
    }

    @Test fun refusesAZeroOrNegativeAmount() {
        assertThrows(IllegalArgumentException::class.java) { e.add(input(1, 0)) }
        assertThrows(IllegalArgumentException::class.java) { e.add(input(1, -5)) }
    }

    @Test fun refusesACategoryThatDoesNotExist() {
        assertThrows(Exception::class.java) { e.add(input(999, 100)) }
    }

    @Test fun deleteThenRestoreGivesBackTheSameRow() {
        val id = e.add(input(1, 777, "tea"), now = 50)
        val before = e.get(id)
        val removed = e.delete(id)
        assertEquals(before, removed)
        assertNull(e.get(id))
        e.restore(removed!!)
        assertEquals(before, e.get(id))
    }

    @Test fun revertUndoesAnEdit() {
        val id = e.add(input(1, 777), now = 50)
        val before = e.get(id)!!
        e.update(id, EntryInput(2, 1, "BDT", 1, "x"), now = 60)
        e.revert(before)
        assertEquals(before, e.get(id))
    }

    @Test fun remembersTheLastUsedCategoryPerTypeSkippingArchivedOnes() {
        assertNull(e.lastUsedCategoryId(CategoryType.EXPENSE))
        e.add(input(2, 100), now = 10)
        e.add(input(11, 100), now = 20)
        assertEquals(2L, e.lastUsedCategoryId(CategoryType.EXPENSE))
        assertEquals(11L, e.lastUsedCategoryId(CategoryType.INCOME))
        e.add(input(3, 100), now = 30)
        assertEquals(3L, e.lastUsedCategoryId(CategoryType.EXPENSE))
        db.write { it.execSQL("UPDATE categories SET archived_at = 1 WHERE id = 3") }
        assertEquals(2L, e.lastUsedCategoryId(CategoryType.EXPENSE))
    }

    @Test fun usesTheNewestEntryByWhenItWasAddedNotByItsDate() {
        e.add(input(1, 100, epochDay = 30000), now = 10)
        e.add(input(2, 100, epochDay = 10), now = 20) // back-dated, but added later
        assertEquals(2L, e.lastUsedCategoryId(CategoryType.EXPENSE))
    }

    @Test fun deletingATransferTakesItsFeeAndUndoPutsBothBack() {
        db.write { d ->
            d.execSQL("INSERT INTO accounts (id, name, kind, icon, color, position, created_at) VALUES (2, 'Wallet', 'MOBILE', 'cellphone', '#E2136E', 2, 0)")
        }
        val fee = e.add(input(1, 1850, "Fee"), now = 70)
        db.write { d ->
            d.execSQL(
                "INSERT INTO transfers (id, from_account_id, to_account_id, amount, currency, epoch_day, note, fee_entry_id, created_at, updated_at) " +
                    "VALUES (5, 2, 1, 100000, 'BDT', 20000, NULL, $fee, 70, 70)",
            )
        }
        val transfers = Transfers(db)
        val before = transfers.get(5)!!
        val feeRow = e.get(fee)
        val saved = transfers.delete(5)!!
        assertNull(transfers.get(5))
        assertNull(e.get(fee))
        assertEquals(feeRow, saved.fee)
        transfers.restore(saved)
        assertEquals(before, transfers.get(5))
        assertEquals(feeRow, e.get(fee))
    }

    @Test fun oneChangeSignalPerWrite() {
        val start = db.changes.value
        db.write { d -> e.add(input(1, 5)); d.execSQL("UPDATE entries SET note = 'x'") }
        assertEquals(start + 1, db.changes.value)
    }
}
