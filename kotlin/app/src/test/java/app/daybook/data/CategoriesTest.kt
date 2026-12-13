package app.daybook.data

import androidx.test.core.app.ApplicationProvider
import app.daybook.lib.Dates
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Category management, ordering, archive/restore, and undo. Port of src/db/categories.test.ts. */
@RunWith(RobolectricTestRunner::class)
class CategoriesTest {
    private lateinit var db: DayBookDb
    private val q get() = Queries(db)
    private val style = CategoryInput(name = "", icon = "bus", isEmoji = false, color = "#2F80ED")
    private val day = Dates.toEpochDay(2026, 12, 8)

    private fun names(type: String = CategoryType.EXPENSE) =
        Categories.list(db, type).first.map { it.category.name }

    @Before fun open() {
        db = DayBookDb(ApplicationProvider.getApplicationContext(), name = null)
        db.db.execSQL(
            """
            INSERT INTO categories (id, name, type, icon, color, position, created_at) VALUES
              (1, 'Food', 'EXPENSE', 'silverware-fork-knife', '#FF5A1F', 1, 0),
              (2, 'Transport', 'EXPENSE', 'bus', '#2F80ED', 2, 0),
              (3, 'Rent', 'EXPENSE', 'home', '#141210', 3, 0),
              (11, 'Salary', 'INCOME', 'cash', '#1FA37A', 1, 0);
            """.trimIndent(),
        )
    }

    @After fun close() = db.close()

    @Test fun createAndEditWithEmojiAndValidation() {
        val id = Categories.create(db, CategoryType.EXPENSE, style.copy(name = "  Tea  "), now = 5)
        assertEquals(listOf("Food", "Transport", "Rent", "Tea"), names())
        val last = Categories.list(db, CategoryType.EXPENSE).first.last().category
        assertEquals(id, last.id)
        assertEquals(4L, last.position)

        val eid = Categories.create(db, CategoryType.EXPENSE, CategoryInput("Coffee", "☕", true, "#A0522D"))
        assertTrue(q.getCategory(eid)!!.isEmoji)

        Categories.update(db, 2, CategoryInput("transport", "car", false, "#000000"))
        assertEquals("transport", q.getCategory(2)!!.name)

        // Imported long name can keep its name when only colour/icon changes
        val longName = "Mobile recharge & internet bills"
        db.db.execSQL("UPDATE categories SET name = '$longName' WHERE id = 3")
        Categories.update(db, 3, style.copy(name = longName))
        assertEquals(longName, q.getCategory(3)!!.name)
    }

    @Test fun rejectsDuplicatesAcrossUnicodeCaseAndBadInputs() {
        try {
            Categories.create(db, CategoryType.EXPENSE, style.copy(name = "food "))
            throw AssertionError("expected duplicate error")
        } catch (e: CategoryError) {
            assertEquals("Food", e.duplicateOf)
        }
        // Same name in INCOME is allowed
        Categories.create(db, CategoryType.INCOME, style.copy(name = "Food"))

        Categories.create(db, CategoryType.EXPENSE, style.copy(name = "Éducation"))
        try {
            Categories.create(db, CategoryType.EXPENSE, style.copy(name = "éDUCATION"))
            throw AssertionError("expected unicode duplicate")
        } catch (_: CategoryError) {
        }

        for (bad in listOf(
            style.copy(name = " "),
            style.copy(name = "x".repeat(31)),
            style.copy(name = "A", icon = ""),
            style.copy(name = "A", color = "red"),
        )) {
            try {
                Categories.create(db, CategoryType.EXPENSE, bad)
                throw AssertionError("expected validation error for $bad")
            } catch (_: CategoryError) {
            }
        }
    }

    @Test fun reorderAndMoveStopAtEnds() {
        assertTrue(Categories.move(db, 3, -1))
        assertEquals(listOf("Food", "Rent", "Transport"), names())
        assertFalse(Categories.move(db, 1, -1))
        assertFalse(Categories.move(db, 2, 1))
        assertEquals(listOf(1L, 2L, 3L), Categories.list(db, CategoryType.EXPENSE).first.map { it.category.position })

        Categories.reorder(db, CategoryType.EXPENSE, listOf(3, 1, 2))
        assertEquals(listOf("Rent", "Food", "Transport"), q.activeCategories(CategoryType.EXPENSE).map { it.name })
    }

    @Test fun archiveRestoreAndUndoPreserveEntriesAndOrder() {
        Entries.add(db, EntryInput(2, 12_000, "BDT", day, null))
        Categories.archive(db, 2, now = 99)

        assertEquals(listOf("Food", "Rent"), q.activeCategories(CategoryType.EXPENSE).map { it.name })
        val (_, archived) = Categories.list(db, CategoryType.EXPENSE)
        assertEquals(1, archived.size)
        assertEquals("Transport", archived[0].category.name)
        assertEquals(1L, archived[0].entryCount)

        // Entries in archived category still count in totals and recent
        val dec = Dates.monthRange(2026, 12)
        assertEquals(12_000L, q.periodSummary("BDT", dec).totals.expense)
        assertEquals(listOf("Transport"), q.recentEntries("BDT", day).map { it.categoryName })

        // Undo archive after reorder restores without duplicate positions
        Categories.move(db, 3, -1) // Rent, Food
        Categories.restore(db, 2, position = 2)
        assertEquals(listOf("Rent", "Transport", "Food"), names())
        assertEquals(listOf(1L, 2L, 3L), Categories.list(db, CategoryType.EXPENSE).first.map { it.category.position })
    }

    @Test fun updateAndRestoreFixesClashInOneTransaction() {
        Categories.archive(db, 1)
        Categories.create(db, CategoryType.EXPENSE, style.copy(name = "Food"))
        try {
            Categories.updateAndRestore(db, 1, style.copy(name = "food"))
            throw AssertionError("expected clash")
        } catch (_: CategoryError) {
        }
        // Unchanged on rollback
        val still = q.getCategory(1)!!
        assertEquals("Food", still.name)
        assertNotNull(still.archivedAt)

        Categories.updateAndRestore(db, 1, style.copy(name = "Old food"))
        val restored = q.getCategory(1)!!
        assertEquals("Old food", restored.name)
        assertNull(restored.archivedAt)
    }

    @Test fun keepsAtLeastOneActiveAndDeletesOnlyUnused() {
        try {
            Categories.archive(db, 11)
            throw AssertionError("expected error")
        } catch (_: CategoryError) {
        }
        try {
            Categories.delete(db, 11)
            throw AssertionError("expected error")
        } catch (_: CategoryError) {
        }

        Entries.add(db, EntryInput(1, 100, "BDT", day, null))
        try {
            Categories.delete(db, 1)
            throw AssertionError("expected used error")
        } catch (_: CategoryError) {
        }

        val removed = Categories.delete(db, 3)!!
        assertEquals(listOf("Food", "Transport"), names())
        Categories.undelete(db, removed)
        assertEquals(listOf("Food", "Transport", "Rent"), names())
    }
}
