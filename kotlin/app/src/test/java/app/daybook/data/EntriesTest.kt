package app.daybook.data

import android.database.SQLException
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Entry CRUD, undo helpers, and last-used defaults. Port of src/db/entries.test.ts. */
@RunWith(RobolectricTestRunner::class)
class EntriesTest {
    private lateinit var db: DayBookDb

    @Before fun open() {
        db = DayBookDb(ApplicationProvider.getApplicationContext(), name = null)
        db.db.execSQL(
            """
            INSERT INTO categories (id, name, type, icon, color, position, created_at) VALUES
              (1, 'Food', 'EXPENSE', 'silverware-fork-knife', '#FF5A1F', 1, 0),
              (2, 'Transport', 'EXPENSE', 'bus', '#2F80ED', 2, 0),
              (3, 'Old', 'EXPENSE', 'bus', '#000000', 3, 0),
              (11, 'Salary', 'INCOME', 'cash', '#1FA37A', 1, 0);
            """.trimIndent(),
        )
    }

    @After fun close() = db.close()

    private fun base(categoryId: Long, amount: Long, note: String? = null, epochDay: Int = 20_000) =
        EntryInput(categoryId = categoryId, amount = amount, currency = "BDT", epochDay = epochDay, note = note)

    @Test fun addsReadsAndUpdatesEntry() {
        val id = Entries.add(db, base(1, 12_000, "  lunch "), now = 100)
        val first = Entries.get(db, id)!!
        assertEquals(12_000L, first.amount)
        assertEquals("lunch", first.note)
        assertEquals(100L, first.createdAt)
        assertEquals(100L, first.updatedAt)

        Entries.update(db, id, base(2, 5_000, "   "), now = 200)
        val updated = Entries.get(db, id)!!
        assertEquals(2L, updated.categoryId)
        assertEquals(5_000L, updated.amount)
        assertNull(updated.note)
        assertEquals(100L, updated.createdAt)
        assertEquals(200L, updated.updatedAt)
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesZeroAmount() {
        Entries.add(db, base(1, 0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesNegativeAmount() {
        Entries.add(db, base(1, -5))
    }

    @Test(expected = SQLException::class)
    fun refusesMissingCategory() {
        Entries.add(db, base(999, 100))
    }

    @Test fun deleteThenRestoreGivesSameRow() {
        val id = Entries.add(db, base(1, 777, "tea"), now = 50)
        val before = Entries.get(db, id)!!
        val removed = Entries.delete(db, id)
        assertEquals(before, removed)
        assertNull(Entries.get(db, id))
        Entries.restore(db, removed!!)
        assertEquals(before, Entries.get(db, id))
    }

    @Test fun revertUndoesEdit() {
        val id = Entries.add(db, base(1, 777), now = 50)
        val before = Entries.get(db, id)!!
        Entries.update(db, id, base(2, 1, "x", epochDay = 1), now = 60)
        Entries.revert(db, before)
        assertEquals(before, Entries.get(db, id))
    }

    @Test fun remembersLastUsedCategoryPerTypeSkippingArchived() {
        assertNull(Entries.lastUsedCategoryId(db, CategoryType.EXPENSE))
        Entries.add(db, base(2, 100), now = 10)
        Entries.add(db, base(11, 100), now = 20)
        assertEquals(2L, Entries.lastUsedCategoryId(db, CategoryType.EXPENSE))
        assertEquals(11L, Entries.lastUsedCategoryId(db, CategoryType.INCOME))

        Entries.add(db, base(3, 100), now = 30)
        assertEquals(3L, Entries.lastUsedCategoryId(db, CategoryType.EXPENSE))
        db.db.execSQL("UPDATE categories SET archived_at = 1 WHERE id = 3")
        assertEquals(2L, Entries.lastUsedCategoryId(db, CategoryType.EXPENSE))
    }

    @Test fun usesNewestEntryByCreationTimeNotDate() {
        Entries.add(db, base(1, 100, epochDay = 30_000), now = 10)
        Entries.add(db, base(2, 100, epochDay = 10), now = 20)
        assertEquals(2L, Entries.lastUsedCategoryId(db, CategoryType.EXPENSE))
    }

    @Test fun defaultAccountFollowsLastUsedPerTypeAndKeepsArchivedWhenEditing() {
        db.db.execSQL(
            "INSERT INTO accounts (id, name, kind, icon, color, position, created_at) VALUES " +
                "(2, 'bKash', 'MOBILE', 'cellphone', '#D6336C', 2, 0), " +
                "(3, 'Bank', 'BANK', 'bank', '#2F80ED', 3, 0)",
        )
        Entries.add(db, base(1, 500).copy(accountId = 2), now = 10)
        Entries.add(db, base(11, 5000).copy(accountId = 3), now = 20)
        assertEquals(2L, Entries.defaultAccountId(db, CategoryType.EXPENSE))
        assertEquals(3L, Entries.defaultAccountId(db, CategoryType.INCOME))

        db.db.execSQL("UPDATE accounts SET archived_at = 1 WHERE id = 2")
        // Archived bKash is no longer picked by default, but stays in picker when editing its record.
        assertEquals(3L, Entries.defaultAccountId(db, CategoryType.EXPENSE))
        assertEquals(listOf(1L, 3L), Entries.pickerAccounts(db).map { it.id })
        assertEquals(listOf(1L, 3L, 2L), Entries.pickerAccounts(db, keepId = 2L).map { it.id })
    }
}
