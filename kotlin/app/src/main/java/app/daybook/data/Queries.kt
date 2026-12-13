package app.daybook.data

import app.daybook.lib.DayRange
import kotlin.math.roundToLong

/** Totals and balances. Same SQL as src/db/queries.ts. */
data class Totals(
    val income: Long,
    val expense: Long,
    val lent: Long,
    val gotBack: Long,
    /** "Set balance" corrections and starting balances (signed). */
    val adjusted: Long,
) {
    /**
     * Loans count in the balance: money you lend leaves your pocket, money
     * paid back (or borrowed) comes in. Corrections count too, but never as
     * income or expense. Transfers cancel out.
     */
    val net: Long get() = income - expense - lent + gotBack + adjusted
}

data class PeriodSummary(val totals: Totals, val carriedOver: Long) {
    val balance: Long get() = carriedOver + totals.net
}

data class CategoryTotal(
    val categoryId: Long,
    val name: String,
    val icon: String,
    val isEmoji: Boolean,
    val color: String,
    val total: Long,
)

data class DayStats(
    val expense: Long,
    val income: Long,
    /** Entries made on the day. */
    val count: Long,
    /** Average spent per day over the 7 days before it (0 when nothing was spent). */
    val weekAverage: Long,
)

data class RecentEntryRow(
    val id: Long,
    val amount: Long,
    val epochDay: Int,
    val note: String?,
    val categoryName: String,
    val type: String,
    val icon: String,
    val isEmoji: Boolean,
    val color: String,
    val accountName: String,
    val at: Long,
)

data class RecentTransferRow(
    val id: Long,
    val amount: Long,
    val epochDay: Int,
    val at: Long,
    val note: String?,
    val fromName: String,
    val toName: String,
)

data class LoanBalanceRow(
    val personId: Long,
    val name: String,
    val balance: Long,
)

data class TypeTotal(
    val total: Long,
    val count: Long,
)

data class CategoryEntryRow(
    val id: Long,
    val amount: Long,
    val epochDay: Int,
    val note: String?,
)

data class AccountBalance(
    val id: Long,
    val name: String,
    val kind: String,
    val icon: String,
    val color: String,
    val archived: Boolean,
    val balance: Long,
)

class Queries(private val db: DayBookDb) {

    companion object {
        const val RECENT_DAYS = 7
    }

    /** Which days a total covers: a period (both ends included), or everything before a day. */
    private sealed interface Days {
        data class In(val range: DayRange) : Days
        data class Before(val day: Int) : Days
    }

    private fun Days.sql(col: String): Pair<String, Array<Any?>> = when (this) {
        is Days.In -> "$col BETWEEN ? AND ?" to arrayOf(range.start, range.end)
        is Days.Before -> "$col < ?" to arrayOf(day)
    }

    private fun totals(currency: String, days: Days): Totals {
        val (eDays, eArgs) = days.sql("e.epoch_day")
        val byType = db.query(
            "SELECT c.type, coalesce(sum(e.amount), 0) FROM entries e JOIN categories c ON c.id = e.category_id " +
                "WHERE e.currency = ? AND $eDays GROUP BY c.type",
            arrayOf(currency, *eArgs),
        ) { it.getString(0) to it.getLong(1) }.toMap()
        val (lDays, lArgs) = days.sql("epoch_day")
        val byDir = db.query(
            "SELECT dir, coalesce(sum(amount), 0) FROM loan_entries WHERE currency = ? AND $lDays GROUP BY dir",
            arrayOf(currency, *lArgs),
        ) { it.getString(0) to it.getLong(1) }.toMap()
        val adjusted = db.query(
            "SELECT coalesce(sum(amount), 0) FROM adjustments WHERE currency = ? AND $lDays",
            arrayOf(currency, *lArgs),
        ) { it.getLong(0) }.first()
        return Totals(
            income = byType[CategoryType.INCOME] ?: 0,
            expense = byType[CategoryType.EXPENSE] ?: 0,
            lent = byDir[LoanDir.GAVE] ?: 0,
            gotBack = byDir[LoanDir.GOT] ?: 0,
            adjusted = adjusted,
        )
    }

    fun periodSummary(currency: String, range: DayRange): PeriodSummary =
        PeriodSummary(totals(currency, Days.In(range)), totals(currency, Days.Before(range.start)).net)

    /** Currencies that have any data, main currency first. */
    fun currenciesInUse(main: String): List<String> {
        val rows = db.query(
            "SELECT currency FROM entries UNION SELECT currency FROM loan_entries " +
                "UNION SELECT currency FROM transfers UNION SELECT currency FROM adjustments",
        ) { it.getString(0) }
        return listOf(main) + rows.filter { it != main }.sorted()
    }

    /**
     * Every account's balance in one currency at the end of `upTo`. Archived
     * accounts are listed only while they still hold money.
     */
    fun accountBalances(currency: String, upTo: Int): List<AccountBalance> = db.query(
        """
        SELECT a.id, a.name, a.kind, a.icon, a.color, a.archived_at IS NOT NULL AS archived, coalesce(m.balance, 0) AS balance
        FROM accounts a
        LEFT JOIN (
          SELECT account_id, sum(v) AS balance FROM (
            SELECT e.account_id, CASE c.type WHEN 'INCOME' THEN e.amount ELSE -e.amount END AS v
              FROM entries e JOIN categories c ON c.id = e.category_id
              WHERE e.currency = ?1 AND e.epoch_day <= ?2
            UNION ALL SELECT account_id, CASE dir WHEN 'GOT' THEN amount ELSE -amount END
              FROM loan_entries WHERE currency = ?1 AND epoch_day <= ?2
            UNION ALL SELECT from_account_id, -amount FROM transfers WHERE currency = ?1 AND epoch_day <= ?2
            UNION ALL SELECT to_account_id, amount FROM transfers WHERE currency = ?1 AND epoch_day <= ?2
            UNION ALL SELECT account_id, amount FROM adjustments WHERE currency = ?1 AND epoch_day <= ?2
          ) GROUP BY account_id
        ) m ON m.account_id = a.id
        WHERE a.archived_at IS NULL OR coalesce(m.balance, 0) <> 0
        ORDER BY a.archived_at IS NOT NULL, a.position, a.id
        """.trimIndent(),
        arrayOf(currency, upTo),
    ) {
        AccountBalance(it.getLong(0), it.getString(1), it.getString(2), it.getString(3), it.getString(4), it.getInt(5) == 1, it.getLong(6))
    }

    /** Active categories of one type, in their order. */
    fun activeCategories(type: String): List<Category> = db.query(
        "SELECT id, name, type, icon, is_emoji, color, position, archived_at, created_at FROM categories " +
            "WHERE type = ? AND archived_at IS NULL ORDER BY position, id",
        arrayOf(type),
    ) {
        Category(
            it.getLong(0), it.getString(1), it.getString(2), it.getString(3),
            it.getLong(4) == 1L, it.getString(5), it.getLong(6),
            if (it.isNull(7)) null else it.getLong(7), it.getLong(8),
        )
    }

    fun getCategory(id: Long): Category? = db.query(
        "SELECT id, name, type, icon, is_emoji, color, position, archived_at, created_at FROM categories WHERE id = ?",
        arrayOf(id),
    ) {
        Category(
            it.getLong(0), it.getString(1), it.getString(2), it.getString(3),
            it.getLong(4) == 1L, it.getString(5), it.getLong(6),
            if (it.isNull(7)) null else it.getLong(7), it.getLong(8),
        )
    }.firstOrNull()

    /** Expense or income totals per category for a period, biggest first. */
    fun totalsByCategory(type: String, currency: String, range: DayRange): List<CategoryTotal> = db.query(
        "SELECT c.id, c.name, c.icon, c.is_emoji, c.color, coalesce(sum(e.amount), 0) AS total " +
            "FROM entries e JOIN categories c ON c.id = e.category_id " +
            "WHERE e.currency = ? AND e.epoch_day BETWEEN ? AND ? AND c.type = ? " +
            "GROUP BY c.id ORDER BY total DESC",
        arrayOf(currency, range.start, range.end, type),
    ) {
        CategoryTotal(
            categoryId = it.getLong(0),
            name = it.getString(1),
            icon = it.getString(2),
            isEmoji = it.getLong(3) == 1L,
            color = it.getString(4),
            total = it.getLong(5),
        )
    }

    /** True once anything is recorded (entry, loan, transfer or adjustment), in any currency. */
    fun hasAnyData(): Boolean = db.longQuery(
        "SELECT EXISTS (SELECT 1 FROM entries) OR EXISTS (SELECT 1 FROM loan_entries) " +
            "OR EXISTS (SELECT 1 FROM transfers) OR EXISTS (SELECT 1 FROM adjustments)",
    ) == 1L

    /** More than one account (archived ones count: old records still name them). */
    fun hasSeveralAccounts(): Boolean = db.longQuery("SELECT count(*) FROM accounts") > 1L

    /** One day's totals and the 7 days before it, in a single pass over 8 days of entries. */
    fun dayStats(currency: String, day: Int): DayStats {
        val row = db.query(
            """
            SELECT
              coalesce(sum(CASE WHEN e.epoch_day = ?2 AND c.type = 'EXPENSE' THEN e.amount END), 0),
              coalesce(sum(CASE WHEN e.epoch_day = ?2 AND c.type = 'INCOME' THEN e.amount END), 0),
              count(CASE WHEN e.epoch_day = ?2 THEN 1 END),
              coalesce(sum(CASE WHEN e.epoch_day < ?2 AND c.type = 'EXPENSE' THEN e.amount END), 0)
            FROM entries e JOIN categories c ON c.id = e.category_id
            WHERE e.currency = ?1 AND e.epoch_day BETWEEN ?3 AND ?2
            """.trimIndent(),
            arrayOf(currency, day, day - 7),
        ) {
            DayStats(
                expense = it.getLong(0),
                income = it.getLong(1),
                count = it.getLong(2),
                weekAverage = (it.getLong(3) / 7.0).roundToLong(),
            )
        }.firstOrNull()
        return row ?: DayStats(0, 0, 0, 0)
    }

    /** Every entry of the `days` days ending on `end`, newest first, with its category and account. */
    fun recentEntries(currency: String, end: Int, days: Int = RECENT_DAYS): List<RecentEntryRow> = db.query(
        """
        SELECT e.id, e.amount, e.epoch_day, e.note, c.name, c.type, c.icon, c.is_emoji, c.color, a.name, e.created_at
        FROM entries e
        JOIN categories c ON c.id = e.category_id
        JOIN accounts a ON a.id = e.account_id
        WHERE e.currency = ? AND e.epoch_day BETWEEN ? AND ?
        ORDER BY e.epoch_day DESC, e.created_at DESC
        """.trimIndent(),
        arrayOf(currency, end - days + 1, end),
    ) {
        RecentEntryRow(
            id = it.getLong(0),
            amount = it.getLong(1),
            epochDay = it.getInt(2),
            note = if (it.isNull(3)) null else it.getString(3),
            categoryName = it.getString(4),
            type = it.getString(5),
            icon = it.getString(6),
            isEmoji = it.getLong(7) == 1L,
            color = it.getString(8),
            accountName = it.getString(9),
            at = it.getLong(10),
        )
    }

    /** Transfers in the same days as recentEntries: shown in Recent as neutral rows. */
    fun recentTransfers(currency: String, end: Int, days: Int = RECENT_DAYS): List<RecentTransferRow> = db.query(
        """
        SELECT t.id, t.amount, t.epoch_day, t.created_at, t.note, fa.name, ta.name
        FROM transfers t
        JOIN accounts fa ON fa.id = t.from_account_id
        JOIN accounts ta ON ta.id = t.to_account_id
        WHERE t.currency = ? AND t.epoch_day BETWEEN ? AND ?
        ORDER BY t.epoch_day DESC, t.created_at DESC, t.id DESC
        """.trimIndent(),
        arrayOf(currency, end - days + 1, end),
    ) {
        RecentTransferRow(
            id = it.getLong(0),
            amount = it.getLong(1),
            epochDay = it.getInt(2),
            at = it.getLong(3),
            note = if (it.isNull(4)) null else it.getString(4),
            fromName = it.getString(5),
            toName = it.getString(6),
        )
    }

    /**
     * The balance at the end of each day from `range.start` to `range.end`:
     * everything before `range.start` plus each day's net, added up day by day.
     * Days with no money movement are left out of the map.
     */
    fun closingBalances(currency: String, range: DayRange): Map<Int, Long> {
        var running = totals(currency, Days.Before(range.start)).net
        val net = HashMap<Int, Long>()
        fun add(day: Int, amount: Long) {
            net[day] = (net[day] ?: 0L) + amount
        }
        db.query(
            "SELECT e.epoch_day, coalesce(sum(CASE WHEN c.type = 'INCOME' THEN e.amount ELSE -e.amount END), 0) " +
                "FROM entries e JOIN categories c ON c.id = e.category_id " +
                "WHERE e.currency = ? AND e.epoch_day BETWEEN ? AND ? GROUP BY e.epoch_day",
            arrayOf(currency, range.start, range.end),
        ) { it.getInt(0) to it.getLong(1) }.forEach { add(it.first, it.second) }

        db.query(
            "SELECT epoch_day, coalesce(sum(CASE WHEN dir = 'GOT' THEN amount ELSE -amount END), 0) " +
                "FROM loan_entries WHERE currency = ? AND epoch_day BETWEEN ? AND ? GROUP BY epoch_day",
            arrayOf(currency, range.start, range.end),
        ) { it.getInt(0) to it.getLong(1) }.forEach { add(it.first, it.second) }

        db.query(
            "SELECT epoch_day, coalesce(sum(amount), 0) FROM adjustments " +
                "WHERE currency = ? AND epoch_day BETWEEN ? AND ? GROUP BY epoch_day",
            arrayOf(currency, range.start, range.end),
        ) { it.getInt(0) to it.getLong(1) }.forEach { add(it.first, it.second) }

        val out = LinkedHashMap<Int, Long>(net.size)
        for (day in net.keys.sorted()) {
            running += net.getValue(day)
            out[day] = running
        }
        return out
    }

    /** Each person's balance (all time). Positive: they owe you. Negative: you owe them. */
    fun loanBalances(currency: String): List<LoanBalanceRow> = db.query(
        """
        SELECT p.id, p.name, coalesce(sum(CASE WHEN l.dir = 'GAVE' THEN l.amount ELSE -l.amount END), 0) AS bal
        FROM loan_entries l
        JOIN people p ON p.id = l.person_id
        WHERE l.currency = ?
        GROUP BY p.id
        HAVING bal <> 0
        ORDER BY abs(bal) DESC
        """.trimIndent(),
        arrayOf(currency),
    ) {
        LoanBalanceRow(it.getLong(0), it.getString(1), it.getLong(2))
    }

    /** Total per day (days with nothing are left out), for the Statistics bars. */
    fun dailyTotals(type: String, currency: String, range: DayRange, categoryId: Long? = null): Map<Int, Long> {
        val catFilter = if (categoryId != null) " AND e.category_id = ?" else ""
        val args: Array<Any?> = if (categoryId != null) {
            arrayOf(currency, range.start, range.end, type, categoryId)
        } else {
            arrayOf(currency, range.start, range.end, type)
        }
        return db.query(
            "SELECT e.epoch_day, coalesce(sum(e.amount), 0) FROM entries e " +
                "JOIN categories c ON c.id = e.category_id " +
                "WHERE e.currency = ? AND e.epoch_day BETWEEN ? AND ? AND c.type = ?$catFilter " +
                "GROUP BY e.epoch_day",
            args,
        ) { it.getInt(0) to it.getLong(1) }.toMap()
    }

    /** One total and how many entries make it up. */
    fun typeTotal(type: String, currency: String, range: DayRange, categoryId: Long? = null): TypeTotal {
        val catFilter = if (categoryId != null) " AND e.category_id = ?" else ""
        val args: Array<Any?> = if (categoryId != null) {
            arrayOf(currency, range.start, range.end, type, categoryId)
        } else {
            arrayOf(currency, range.start, range.end, type)
        }
        return db.query(
            "SELECT coalesce(sum(e.amount), 0), count(*) FROM entries e " +
                "JOIN categories c ON c.id = e.category_id " +
                "WHERE e.currency = ? AND e.epoch_day BETWEEN ? AND ? AND c.type = ?$catFilter",
            args,
        ) { TypeTotal(it.getLong(0), it.getLong(1)) }.firstOrNull() ?: TypeTotal(0, 0)
    }

    /** Every entry of a category in a period, newest first (for Category Detail). */
    fun categoryEntries(categoryId: Long, currency: String, range: DayRange, limit: Int = 500): List<CategoryEntryRow> = db.query(
        "SELECT id, amount, epoch_day, note FROM entries " +
            "WHERE category_id = ? AND currency = ? AND epoch_day BETWEEN ? AND ? " +
            "ORDER BY epoch_day DESC, created_at DESC LIMIT ?",
        arrayOf(categoryId, currency, range.start, range.end, limit),
    ) {
        CategoryEntryRow(it.getLong(0), it.getLong(1), it.getInt(2), if (it.isNull(3)) null else it.getString(3))
    }

    fun entryCount(): Long = db.longQuery("SELECT count(*) FROM entries")
}
