package app.daybook.data

import androidx.test.core.app.ApplicationProvider
import app.daybook.lib.Dates
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Same cases as src/db/categories.test.ts. */
@RunWith(RobolectricTestRunner::class)
class CategoriesTest {
    private lateinit var db: DayBookDb
    private lateinit var c: Categories
    private lateinit var q: Queries
    private lateinit var e: Entries
    private val day = Dates.toEpochDay(2026, 12, 8)

    private fun style(name: String, icon: String = "bus", isEmoji: Boolean = false, color: String = "#2F80ED") =
        CategoryInput(name, icon, isEmoji, color)
    private fun names(type: String = CategoryType.EXPENSE) = c.list(type).active.map { it.category.name }
    private fun exec(sql: String) = db.write { it.execSQL(sql) }
    private fun entry(cat: Long, amount: Long, currency: String = "BDT") = e.add(EntryInput(cat, amount, currency, day, null))

    @Before fun open() {
        db = DayBookDb(ApplicationProvider.getApplicationContext(), name = null)
        c = Categories(db); q = Queries(db); e = Entries(db)
        exec(
            "INSERT INTO categories (id, name, type, icon, color, position, created_at) VALUES " +
                "(1, 'Food', 'EXPENSE', 'silverware-fork-knife', '#FF5A1F', 1, 0), " +
                "(2, 'Transport', 'EXPENSE', 'bus', '#2F80ED', 2, 0), " +
                "(3, 'Rent', 'EXPENSE', 'home', '#141210', 3, 0), " +
                "(11, 'Salary', 'INCOME', 'cash', '#1FA37A', 1, 0)",
        )
    }

    @After fun close() = db.close()

    // ─── Create and edit ───

    @Test fun addsACategoryAtTheEndOfItsList() {
        val id = c.create(CategoryType.EXPENSE, style("  Tea  "), now = 5)
        assertEquals(listOf("Food", "Transport", "Rent", "Tea"), names())
        val last = c.list(CategoryType.EXPENSE).active.last().category
        assertEquals(listOf<Any>(id, "Tea", 4L, 5L), listOf(last.id, last.name, last.position, last.createdAt))
    }

    @Test fun allowsEmojiIcons() {
        val id = c.create(CategoryType.EXPENSE, CategoryInput("Coffee", "☕", true, "#A0522D"))
        val got = q.getCategory(id)!!
        assertEquals("☕" to true, got.icon to got.isEmoji)
    }

    @Test fun refusesADuplicateNameOfTheSameTypeIgnoringCase() {
        assertThrows(CategoryError::class.java) { c.create(CategoryType.EXPENSE, style("food")) }
        c.create(CategoryType.INCOME, style("Food")) // other type is fine
    }

    @Test fun refusesBadNamesIconsAndColours() {
        assertThrows(CategoryError::class.java) { c.create(CategoryType.EXPENSE, style(" ")) }
        assertThrows(CategoryError::class.java) { c.create(CategoryType.EXPENSE, style("x".repeat(31))) }
        assertThrows(CategoryError::class.java) { c.create(CategoryType.EXPENSE, style("A", icon = "")) }
        assertThrows(CategoryError::class.java) { c.create(CategoryType.EXPENSE, style("A", color = "red")) }
    }

    @Test fun editsNameIconAndColour() {
        c.update(2, CategoryInput("transport", "car", false, "#000000"))
        val got = q.getCategory(2)!!
        assertEquals(listOf("transport", "car", "#000000", "EXPENSE"), listOf(got.name, got.icon, got.color, got.type))
        assertThrows(CategoryError::class.java) { c.update(2, style("Food")) }
    }

    // ─── Names ───

    @Test fun ignoresCaseInAnyAlphabet() {
        c.create(CategoryType.EXPENSE, style("Éducation"))
        assertThrows(CategoryError::class.java) { c.create(CategoryType.EXPENSE, style("éDUCATION")) }
        c.create(CategoryType.EXPENSE, style("Прочее"))
        assertThrows(CategoryError::class.java) { c.create(CategoryType.EXPENSE, style("прочее")) }
    }

    @Test fun tellsWhichNameIsTaken() {
        val err = assertThrows(CategoryError::class.java) { c.create(CategoryType.EXPENSE, style("food ")) }
        assertEquals("Food", err.duplicateOf)
    }

    @Test fun aLongImportedNameCanStay() {
        val long = "Mobile recharge & internet bills"
        exec("UPDATE categories SET name = '$long' WHERE id = 3")
        c.update(3, style(long))
        assertEquals(long to "bus", q.getCategory(3)!!.let { it.name to it.icon })
        assertThrows(CategoryError::class.java) { c.update(3, style("$long!")) }
    }

    // ─── Order ───

    @Test fun movesUpAndDownStoppingAtTheEnds() {
        assertTrue(c.move(3, -1))
        assertEquals(listOf("Food", "Rent", "Transport"), names())
        assertFalse(c.move(1, -1))
        assertFalse(c.move(2, 1))
        assertEquals(listOf(1L, 2L, 3L), c.list(CategoryType.EXPENSE).active.map { it.category.position })
    }

    @Test fun theAddSheetUsesTheSameOrder() {
        c.reorder(CategoryType.EXPENSE, listOf(3, 1, 2))
        assertEquals(listOf("Rent", "Food", "Transport"), q.activeCategories(CategoryType.EXPENSE).map { it.name })
    }

    // ─── Archive, restore, delete ───

    @Test fun archivedCategoriesKeepTheirEntriesInHistoryAndTotals() {
        entry(2, 12000)
        c.archive(2, now = 99)
        assertEquals(listOf("Food", "Rent"), q.activeCategories(CategoryType.EXPENSE).map { it.name })
        val archived = c.list(CategoryType.EXPENSE).archived.single()
        assertEquals(listOf<Any?>(2L, "Transport", 99L, 1L), listOf(archived.category.id, archived.category.name, archived.category.archivedAt, archived.entryCount))
        val range = Dates.monthRange(2026, 12)
        assertEquals("Transport", q.recentEntries("BDT", day).single().categoryName)
        assertEquals("Transport" to 12000L, q.totalsByCategory(CategoryType.EXPENSE, "BDT", range).single().let { it.name to it.total })
        assertEquals(12000L, q.periodSummary("BDT", range).totals.expense)
    }

    @Test fun restoresToTheEndOfTheList() {
        c.archive(1)
        c.restore(1)
        assertEquals(listOf("Transport", "Rent", "Food"), names())
    }

    @Test fun undoOfAnArchivePutsItBackInItsOldPlace() {
        c.archive(2)
        c.restore(2, 2)
        assertEquals(listOf("Food", "Transport", "Rent"), names())
    }

    @Test fun undoAfterAReorderKeepsPlacesUnique() {
        c.archive(2)
        c.move(3, -1)
        c.restore(2, 2)
        assertEquals(listOf("Rent", "Transport", "Food"), names())
        assertEquals(listOf(1L, 2L, 3L), c.list(CategoryType.EXPENSE).active.map { it.category.position })
        assertEquals(listOf("Rent", "Transport", "Food"), q.activeCategories(CategoryType.EXPENSE).map { it.name })
    }

    @Test fun undoGoesBackToTheRightPlaceWithGaps() {
        c.create(CategoryType.EXPENSE, style("Fun"))
        c.archive(1)
        c.archive(3)
        c.restore(3, 3)
        assertEquals(listOf("Transport", "Rent", "Fun"), names())
        val removed = c.delete(c.list(CategoryType.EXPENSE).active.first { it.category.name == "Rent" }.category.id)!!
        c.undelete(removed)
        assertEquals(listOf("Transport", "Rent", "Fun"), names())
    }

    @Test fun anOldCaseOnlyClashDoesNotBlockAColourChange() {
        exec("UPDATE categories SET name = 'Éducation' WHERE id = 2")
        exec("UPDATE categories SET name = 'éducation' WHERE id = 3")
        c.update(2, style("Éducation", color = "#1FA37A"))
    }

    @Test fun restoringFromTheEditorSavesANewNameFirst() {
        c.archive(1)
        c.create(CategoryType.EXPENSE, style("Food"))
        assertThrows(CategoryError::class.java) { c.updateAndRestore(1, style("food")) }
        val unchanged = q.getCategory(1)!!
        assertEquals("Food" to "silverware-fork-knife", unchanged.name to unchanged.icon)
        assertNotNull(unchanged.archivedAt)
        c.updateAndRestore(1, style("Old food"))
        val back = q.getCategory(1)!!
        assertEquals(listOf<Any?>("Old food", "bus", null), listOf(back.name, back.icon, back.archivedAt))
    }

    @Test fun willNotRestoreOverAnActiveCategoryWithTheSameName() {
        c.archive(1)
        c.create(CategoryType.EXPENSE, style("Food"))
        assertThrows(CategoryError::class.java) { c.restore(1) }
        c.update(1, style("Old food"))
        c.restore(1)
        assertTrue("Old food" in names())
    }

    @Test fun undoOfADeleteAfterAReorderAndATakenName() {
        val removed = c.delete(2)!!
        c.move(3, -1)
        c.undelete(removed)
        assertEquals(listOf("Rent", "Transport", "Food"), names())
        assertEquals(listOf(1L, 2L, 3L), c.list(CategoryType.EXPENSE).active.map { it.category.position })
        val again = c.delete(2)!!
        c.create(CategoryType.EXPENSE, style("TRANSPORT"))
        c.undelete(again)
        assertEquals(listOf("Transport"), c.list(CategoryType.EXPENSE).archived.map { it.category.name })
    }

    @Test fun keepsAtLeastOneActiveCategoryOfEachType() {
        assertThrows(CategoryError::class.java) { c.archive(11) }
        assertThrows(CategoryError::class.java) { c.delete(11) }
    }

    @Test fun deletesOnlyUnusedCategoriesAndUndoPutsThemBack() {
        entry(1, 100)
        assertThrows(CategoryError::class.java) { c.delete(1) }
        val removed = c.delete(3)!!
        assertEquals(listOf("Food", "Transport"), names())
        c.undelete(removed)
        assertEquals(listOf("Food", "Transport", "Rent"), names())
        assertEquals(removed, q.getCategory(3))
    }

    @Test fun countsEntriesPerCategory() {
        entry(1, 100)
        entry(1, 200, "USD")
        assertEquals(listOf(2L, 0L, 0L), c.list(CategoryType.EXPENSE).active.map { it.entryCount })
        assertEquals(2L, c.entryCountFor(1))
    }
}
