package app.daybook.data

import androidx.test.core.app.ApplicationProvider
import app.daybook.lib.Dates
import app.daybook.ui.home.RecentItem
import app.daybook.ui.home.groupRecent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Same data and cases as src/db/queries.test.ts (made-up people). */
@RunWith(RobolectricTestRunner::class)
class QueriesTest {
    private lateinit var db: DayBookDb
    private lateinit var q: Queries
    private fun d(day: Int, month: Int = 12) = Dates.toEpochDay(2026, month, day)
    private val dec = Dates.monthRange(2026, 12)

    @Before fun open() {
        db = DayBookDb(ApplicationProvider.getApplicationContext(), name = null)
        q = Queries(db)
        db.write { s ->
            s.execSQL(
                "INSERT INTO categories (id, name, type, icon, color, position, created_at) VALUES " +
                    "(1, 'Food', 'EXPENSE', 'silverware-fork-knife', '#FF5A1F', 1, 0), " +
                    "(2, 'Transport', 'EXPENSE', 'bus', '#2F80ED', 2, 0), " +
                    "(3, 'Old', 'EXPENSE', 'bus', '#000000', 3, 0), " +
                    "(11, 'Salary', 'INCOME', 'cash', '#1FA37A', 1, 0)",
            )
            s.execSQL("UPDATE categories SET archived_at = 1 WHERE id = 3")
            s.execSQL("INSERT INTO people (id, name, created_at) VALUES (1, 'Sample Friend', 0), (2, 'Test Person', 0), (3, 'Settled', 0)")
            fun entry(amount: Long, currency: String, cat: Int, day: Int, note: String?, at: Long) = s.execSQL(
                "INSERT INTO entries (amount, currency, category_id, epoch_day, note, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(amount, currency, cat, day, note, at, at),
            )
            entry(47000, "BDT", 1, d(8), "Lunch", 3)
            entry(11000, "BDT", 2, d(7), null, 2)
            entry(5000, "BDT", 1, d(1), null, 1)
            entry(2000, "BDT", 3, d(2), null, 4) // archived category still counts
            entry(999, "USD", 1, d(8), null, 5) // other currency
            entry(7000, "BDT", 1, d(30, 11), null, 6) // November
            entry(2200000, "BDT", 11, d(8), null, 7) // income
            entry(100000, "BDT", 11, d(3, 11), null, 8) // November income
            fun loan(person: Int, dir: String, amount: Long, day: Int, at: Long) = s.execSQL(
                "INSERT INTO loan_entries (person_id, dir, amount, currency, epoch_day, created_at) VALUES (?, ?, ?, 'BDT', ?, ?)",
                arrayOf<Any?>(person, dir, amount, day, at),
            )
            loan(1, "GAVE", 300000, d(11, 11), 1) // November: lent ৳3,000
            loan(1, "GOT", 50000, d(5), 2) // December: paid back ৳500
            loan(2, "GAVE", 6000, d(10), 3) // December: lent ৳60
            loan(3, "GAVE", 1000, d(1), 4)
            loan(3, "GOT", 1000, d(2), 5) // settled
        }
    }

    @After fun close() = db.close()

    @Test fun totalsByCategorySumsOneMonthOneCurrencyOneTypeBiggestFirst() {
        val rows = q.totalsByCategory(CategoryType.EXPENSE, "BDT", dec)
        assertEquals(listOf("Food" to 52000L, "Transport" to 11000L, "Old" to 2000L), rows.map { it.name to it.total })
        assertFalse(rows[0].isEmoji)
        assertEquals(listOf(999L), q.totalsByCategory(CategoryType.EXPENSE, "USD", dec).map { it.total })
        assertEquals(listOf(2200000L), q.totalsByCategory(CategoryType.INCOME, "BDT", dec).map { it.total })
    }

    @Test fun periodSummaryCountsLoansAndCarriesOverEarlierMonths() {
        val s = q.periodSummary("BDT", dec)
        assertEquals(2200000L, s.totals.income)
        assertEquals(47000L + 11000 + 5000 + 2000, s.totals.expense)
        assertEquals(6000L + 1000, s.totals.lent)
        assertEquals(50000L + 1000, s.totals.gotBack)
        assertEquals(100000L - 7000 - 300000, s.carriedOver)
        val t = s.totals
        assertEquals(s.carriedOver + t.income - t.expense - t.lent + t.gotBack, s.balance)
        assertEquals(PeriodSummary(Totals(0, 0, 0, 0, 0), 0), q.periodSummary("BDT", Dates.monthRange(2026, 10)))
    }

    @Test fun recentEntriesListsSevenDaysNewestFirst() {
        val rows = q.recentEntries("BDT", d(8))
        // 8 Dec back to 2 Dec: 1 Dec is the eighth day, so it is left out.
        assertEquals(listOf(2200000L, 47000L, 11000L, 2000L), rows.map { it.amount })
        assertEquals(listOf("Food", "EXPENSE", "Lunch", "Cash"), rows[1].let { listOf(it.categoryName, it.type, it.note, it.accountName) })
        assertEquals(listOf(2000L, 5000L, 7000L), q.recentEntries("BDT", d(2)).map { it.amount })
    }

    @Test fun groupRecentGroupsByDayAndAddsUpSpending() {
        val days = groupRecent(q.recentEntries("BDT", d(8)), emptyList())
        assertEquals(listOf(d(8), d(7), d(2)), days.map { it.day })
        assertEquals(listOf(47000L, 11000L, 2000L), days.map { it.spent })
        // Newest added first within a day.
        assertEquals(listOf(2200000L, 47000L), days[0].items.map { (it as RecentItem.EntryItem).row.amount })
        // A transfer sorts above its fee entry (same moment).
        val fee = q.recentEntries("BDT", d(8))[1]
        val t = RecentTransfer(9, 100, fee.epochDay, fee.at, null, "Wallet", "Cash")
        val items = groupRecent(listOf(fee), listOf(t))[0].items
        assertTrue(items[0] is RecentItem.TransferItem)
    }

    @Test fun closingBalancesRunDayByDayAndEndAtTheMonthBalance() {
        val before = 100000L - 7000 - 300000
        val b = q.closingBalances("BDT", dec)
        assertEquals(before - 5000 - 1000, b[d(1)])
        assertEquals(before - 5000 - 1000 - 2000 + 1000, b[d(2)])
        assertFalse(b.containsKey(d(3)))
        assertEquals(q.periodSummary("BDT", dec).balance, b[d(10)])
    }

    @Test fun dayStatsSumsOneDayAndAveragesTheWeekBefore() {
        // 1–7 Dec: 11000 + 5000 + 2000; JavaScript Math.round(18000 / 7) = 2571
        assertEquals(DayStats(47000, 2200000, 2, 2571), q.dayStats("BDT", d(8)))
        assertEquals(DayStats(0, 0, 0, 0), q.dayStats("BDT", d(20)))
        val usd = q.dayStats("USD", d(8))
        assertEquals(999L to 1, usd.expense to usd.count)
    }

    @Test fun loanBalancesNetEachPersonBiggestFirstHidingSettledPeople() {
        assertEquals(listOf("Sample Friend" to 250000L, "Test Person" to 6000L), q.loanBalances("BDT").map { it.name to it.balance })
    }

    @Test fun currenciesInUsePutTheMainCurrencyFirst() {
        assertEquals(listOf("BDT", "USD"), q.currenciesInUse("BDT"))
        assertEquals(listOf("EUR", "BDT", "USD"), q.currenciesInUse("EUR"))
    }

    @Test fun activeCategoriesHideArchivedOnesAndBlockDuplicateNames() {
        assertEquals(listOf("Food", "Transport"), q.activeCategories(CategoryType.EXPENSE).map { it.name })
        fun add(name: String) = db.write { s ->
            s.execSQL("INSERT INTO categories (name, type, icon, color, position, created_at) VALUES ('$name','EXPENSE','x','#000000',9,1)")
        }
        assertThrows(Exception::class.java) { add("Food") }
        add("Old")
    }

    @Test fun hasAnyDataIsFalseOnlyForAnEmptyBook() {
        assertTrue(q.hasAnyData())
        db.write { s -> listOf("entries", "loan_entries").forEach { s.execSQL("DELETE FROM $it") } }
        assertFalse(q.hasAnyData())
    }

    @Test fun perDayTotalsAddUpToTheSameTotalsHomeShows() {
        val byDay = q.dailyTotals(CategoryType.EXPENSE, "BDT", dec)
        assertEquals(47000L, byDay[d(8)])
        val sum = byDay.values.sum()
        assertEquals(q.periodSummary("BDT", dec).totals.expense, sum)
        assertEquals(TypeTotal(sum, 4), q.typeTotal(CategoryType.EXPENSE, "BDT", dec))
        assertEquals(q.periodSummary("BDT", dec).totals.income, q.typeTotal(CategoryType.INCOME, "BDT", dec).total)
        assertEquals(sum, q.totalsByCategory(CategoryType.EXPENSE, "BDT", dec).sumOf { it.total })
    }

    @Test fun oneCategoryIncludingAnArchivedOne() {
        assertEquals(TypeTotal(52000, 2), q.typeTotal(CategoryType.EXPENSE, "BDT", dec, 1))
        assertEquals(TypeTotal(2000, 1), q.typeTotal(CategoryType.EXPENSE, "BDT", dec, 3))
        assertEquals(listOf(d(1), d(8)), q.dailyTotals(CategoryType.EXPENSE, "BDT", dec, 1).keys.sorted())
        assertEquals(listOf(47000L, 5000L), q.categoryEntries(1, "BDT", dec).map { it.amount })
        assertEquals(listOf(999L), q.categoryEntries(1, "USD", dec).map { it.amount })
    }
}
