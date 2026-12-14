package app.daybook.data

import app.daybook.lib.DayRange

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

data class AccountBalance(
    val id: Long,
    val name: String,
    val kind: String,
    val icon: String,
    val color: String,
    val archived: Boolean,
    val balance: Long,
)

/** A row on an account's page: anything that moved money in or out of it. */
data class AccountActivityRow(
    /** entry, loan, transfer-out, transfer-in or correction. */
    val kind: String,
    val id: Long,
    val epochDay: Int,
    /** Signed for this account: + came in, − went out. */
    val amount: Long,
    /** Category name, person, the other account, or null for a correction. */
    val title: String?,
    val note: String?,
    /** Category or other-account icon and colour; null for loans and corrections. */
    val icon: String?,
    val isEmoji: Boolean,
    val color: String?,
    /** GAVE / GOT for loans. */
    val dir: String?,
)

data class CategoryTotal(
    val categoryId: Long,
    val name: String,
    val icon: String,
    val isEmoji: Boolean,
    val color: String,
    val total: Long,
)

/** A row of Home's Recent list. `at` is when it was added (ms). */
data class RecentEntry(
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

data class RecentTransfer(
    val id: Long,
    val amount: Long,
    val epochDay: Int,
    val at: Long,
    val note: String?,
    val fromName: String,
    val toName: String,
)

data class DayStats(
    val expense: Long,
    val income: Long,
    /** Entries made on the day. */
    val count: Int,
    /** Average spent per day over the 7 days before it (0 when nothing was spent). */
    val weekAverage: Long,
)

/** Positive: they owe you. Negative: you owe them. */
data class LoanBalance(val personId: Long, val name: String, val balance: Long)

/** A sum and how many entries make it up. */
data class TypeTotal(val total: Long, val count: Int)

/** An entry on the category detail screen. */
data class CategoryEntry(val id: Long, val amount: Long, val epochDay: Int, val note: String?)

/** How many days the Home "Recent" list covers. */
const val RECENT_DAYS = 7

class Queries(private val db: DayBookDb) {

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

    /** One account's balance at the end of a day (0 for an archived account that holds nothing). */
    fun accountBalance(accountId: Long, currency: String, upTo: Int): Long =
        accountBalances(currency, upTo).firstOrNull { it.id == accountId }?.balance ?: 0L

    /** Everything that moved money in or out of one account in a period, newest first (at most `limit` rows). */
    fun accountActivity(accountId: Long, currency: String, range: DayRange, limit: Int = 500): List<AccountActivityRow> = db.query(
        """
        SELECT * FROM (
          SELECT 'entry' AS kind, e.id, e.epoch_day AS day, e.created_at AS at,
                 CASE c.type WHEN 'INCOME' THEN e.amount ELSE -e.amount END AS amount,
                 c.name AS title, e.note, c.icon, c.is_emoji, c.color, NULL AS dir, 0 AS rank
            FROM entries e JOIN categories c ON c.id = e.category_id
            WHERE e.account_id = ?1 AND e.currency = ?2 AND e.epoch_day BETWEEN ?3 AND ?4
          UNION ALL
          SELECT 'loan', l.id, l.epoch_day, l.created_at, CASE l.dir WHEN 'GOT' THEN l.amount ELSE -l.amount END,
                 p.name, l.note, NULL, 0, NULL, l.dir, 1
            FROM loan_entries l JOIN people p ON p.id = l.person_id
            WHERE l.account_id = ?1 AND l.currency = ?2 AND l.epoch_day BETWEEN ?3 AND ?4
          UNION ALL
          SELECT 'transfer-out', t.id, t.epoch_day, t.created_at, -t.amount, a.name, t.note, a.icon, 0, a.color, NULL, 2
            FROM transfers t JOIN accounts a ON a.id = t.to_account_id
            WHERE t.from_account_id = ?1 AND t.currency = ?2 AND t.epoch_day BETWEEN ?3 AND ?4
          UNION ALL
          SELECT 'transfer-in', t.id, t.epoch_day, t.created_at, t.amount, a.name, t.note, a.icon, 0, a.color, NULL, 2
            FROM transfers t JOIN accounts a ON a.id = t.from_account_id
            WHERE t.to_account_id = ?1 AND t.currency = ?2 AND t.epoch_day BETWEEN ?3 AND ?4
          UNION ALL
          SELECT 'correction', j.id, j.epoch_day, j.created_at, j.amount, NULL, j.note, NULL, 0, NULL, NULL, 3
            FROM adjustments j
            WHERE j.account_id = ?1 AND j.currency = ?2 AND j.epoch_day BETWEEN ?3 AND ?4
        )
        ORDER BY day DESC, at DESC, rank DESC, id DESC
        LIMIT ?5
        """.trimIndent(),
        // A transfer and its fee share a timestamp; rank keeps the transfer above its fee.
        arrayOf(accountId, currency, range.start, range.end, limit),
    ) {
        fun str(i: Int) = if (it.isNull(i)) null else it.getString(i)
        AccountActivityRow(
            it.getString(0), it.getLong(1), it.getInt(2), it.getLong(4), str(5), str(6), str(7), it.getInt(8) == 1, str(9), str(10),
        )
    }

    /** Active categories of one type, in their order. */
    fun activeCategories(type: String): List<Category> = db.query(
        "SELECT id, name, type, icon, is_emoji, color, position, archived_at, created_at FROM categories " +
            "WHERE type = ? AND archived_at IS NULL ORDER BY position, id",
        arrayOf(type),
    ) {
        Category(it.getLong(0), it.getString(1), it.getString(2), it.getString(3), it.getLong(4) == 1L, it.getString(5), it.getLong(6), null, it.getLong(8))
    }

    /** Expense or income totals per category for a period, biggest first. */
    fun totalsByCategory(type: String, currency: String, range: DayRange): List<CategoryTotal> = db.query(
        "SELECT c.id, c.name, c.icon, c.is_emoji, c.color, coalesce(sum(e.amount), 0) AS total " +
            "FROM entries e JOIN categories c ON c.id = e.category_id " +
            "WHERE e.currency = ? AND e.epoch_day BETWEEN ? AND ? AND c.type = ? " +
            "GROUP BY c.id ORDER BY total DESC, c.id",
        arrayOf(currency, range.start, range.end, type),
    ) { CategoryTotal(it.getLong(0), it.getString(1), it.getString(2), it.getLong(3) == 1L, it.getString(4), it.getLong(5)) }

    /** Every entry of the RECENT_DAYS days ending on `end`, newest first, with its category. */
    fun recentEntries(currency: String, end: Int, days: Int = RECENT_DAYS): List<RecentEntry> = db.query(
        "SELECT e.id, e.amount, e.epoch_day, e.note, c.name, c.type, c.icon, c.is_emoji, c.color, a.name, e.created_at " +
            "FROM entries e JOIN categories c ON c.id = e.category_id JOIN accounts a ON a.id = e.account_id " +
            "WHERE e.currency = ? AND e.epoch_day BETWEEN ? AND ? ORDER BY e.epoch_day DESC, e.created_at DESC",
        arrayOf(currency, end - days + 1, end),
    ) {
        RecentEntry(
            it.getLong(0), it.getLong(1), it.getInt(2), if (it.isNull(3)) null else it.getString(3), it.getString(4),
            it.getString(5), it.getString(6), it.getLong(7) == 1L, it.getString(8), it.getString(9), it.getLong(10),
        )
    }

    /** Transfers in the same days as recentEntries: neutral rows (they don't change the total). */
    fun recentTransfers(currency: String, end: Int, days: Int = RECENT_DAYS): List<RecentTransfer> = db.query(
        "SELECT t.id, t.amount, t.epoch_day, t.created_at, t.note, fa.name, ta.name FROM transfers t " +
            "JOIN accounts fa ON fa.id = t.from_account_id JOIN accounts ta ON ta.id = t.to_account_id " +
            "WHERE t.currency = ? AND t.epoch_day BETWEEN ? AND ? ORDER BY t.epoch_day DESC, t.created_at DESC, t.id DESC",
        arrayOf(currency, end - days + 1, end),
    ) {
        RecentTransfer(it.getLong(0), it.getLong(1), it.getInt(2), it.getLong(3), if (it.isNull(4)) null else it.getString(4), it.getString(5), it.getString(6))
    }

    /**
     * The balance at the end of each day from start to end: everything before
     * start (loans and corrections included) plus each day's net, added up day
     * by day. Days with no money movement are left out.
     */
    fun closingBalances(currency: String, range: DayRange): Map<Int, Long> {
        var running = totals(currency, Days.Before(range.start)).net
        val net = sortedMapOf<Int, Long>()
        fun add(sql: String) = db.query(sql, arrayOf(currency, range.start, range.end)) { it.getInt(0) to it.getLong(1) }
            .forEach { (day, v) -> net[day] = (net[day] ?: 0L) + v }
        add(
            "SELECT e.epoch_day, coalesce(sum(CASE WHEN c.type = 'INCOME' THEN e.amount ELSE -e.amount END), 0) " +
                "FROM entries e JOIN categories c ON c.id = e.category_id " +
                "WHERE e.currency = ? AND e.epoch_day BETWEEN ? AND ? GROUP BY e.epoch_day",
        )
        add(
            "SELECT epoch_day, coalesce(sum(CASE WHEN dir = 'GOT' THEN amount ELSE -amount END), 0) " +
                "FROM loan_entries WHERE currency = ? AND epoch_day BETWEEN ? AND ? GROUP BY epoch_day",
        )
        add("SELECT epoch_day, coalesce(sum(amount), 0) FROM adjustments WHERE currency = ? AND epoch_day BETWEEN ? AND ? GROUP BY epoch_day")
        val out = LinkedHashMap<Int, Long>()
        for ((day, v) in net) {
            running += v
            out[day] = running
        }
        return out
    }

    /** One day's totals and the week before it, in one pass over 8 days of entries. */
    fun dayStats(currency: String, day: Int): DayStats = db.query(
        "SELECT coalesce(sum(CASE WHEN e.epoch_day = ?2 AND c.type = 'EXPENSE' THEN e.amount END), 0), " +
            "coalesce(sum(CASE WHEN e.epoch_day = ?2 AND c.type = 'INCOME' THEN e.amount END), 0), " +
            "count(CASE WHEN e.epoch_day = ?2 THEN 1 END), " +
            "coalesce(sum(CASE WHEN e.epoch_day < ?2 AND c.type = 'EXPENSE' THEN e.amount END), 0) " +
            "FROM entries e JOIN categories c ON c.id = e.category_id " +
            "WHERE e.currency = ?1 AND e.epoch_day BETWEEN ?3 AND ?2",
        arrayOf(currency, day, day - 7),
    ) {
        // Math.round in JavaScript: halves round up.
        DayStats(it.getLong(0), it.getLong(1), it.getInt(2), Math.floorDiv(it.getLong(3) * 2 + 7, 14L))
    }.first()

    /** Each person's balance (all time), biggest first. Settled people are left out. */
    fun loanBalances(currency: String): List<LoanBalance> = db.query(
        "SELECT p.id, p.name, sum(CASE WHEN l.dir = 'GAVE' THEN l.amount ELSE -l.amount END) AS balance " +
            "FROM loan_entries l JOIN people p ON p.id = l.person_id WHERE l.currency = ? " +
            "GROUP BY p.id HAVING balance <> 0 ORDER BY abs(balance) DESC, p.id",
        arrayOf(currency),
    ) { LoanBalance(it.getLong(0), it.getString(1), it.getLong(2)) }

    /** True once anything is recorded (entry, loan, transfer or balance), in any currency. */
    fun hasAnyData(): Boolean = db.longQuery(
        "SELECT EXISTS (SELECT 1 FROM entries) OR EXISTS (SELECT 1 FROM loan_entries) " +
            "OR EXISTS (SELECT 1 FROM transfers) OR EXISTS (SELECT 1 FROM adjustments)",
    ) == 1L

    /** More than one account (archived ones count: old records still name them). */
    fun hasSeveralAccounts(): Boolean = db.longQuery("SELECT count(*) FROM accounts") > 1

    fun getCategory(id: Long): Category? = db.query(
        "SELECT id, name, type, icon, is_emoji, color, position, archived_at, created_at FROM categories WHERE id = ?",
        arrayOf(id),
    ) {
        Category(it.getLong(0), it.getString(1), it.getString(2), it.getString(3), it.getLong(4) == 1L, it.getString(5),
            it.getLong(6), if (it.isNull(7)) null else it.getLong(7), it.getLong(8))
    }.firstOrNull()

    private fun readAccount(c: android.database.Cursor) = Account(
        c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getLong(5),
        if (c.isNull(6)) null else c.getLong(6), c.getLong(7),
    )

    private val accountCols = "SELECT id, name, kind, icon, color, position, archived_at, created_at FROM accounts"

    fun listActiveAccounts(): List<Account> = db.query("$accountCols WHERE archived_at IS NULL ORDER BY position, id", emptyArray(), ::readAccount)

    fun getAccount(id: Long): Account? = db.query("$accountCols WHERE id = ?", arrayOf(id), ::readAccount).firstOrNull()

    /** The accounts a picker shows: the active ones, plus any of keepIds that are archived (an old record being edited). */
    fun pickerAccounts(vararg keepIds: Long?): List<Account> {
        val list = listActiveAccounts().toMutableList()
        for (keep in keepIds) {
            if (keep == null || list.any { it.id == keep }) continue
            getAccount(keep)?.let { list += it }
        }
        return list
    }

    /**
     * The account a new record starts on: the one used last for the same kind
     * of record, then the one used last for anything, then the first account.
     * Archived accounts are skipped. kind: EXPENSE, INCOME or LOAN.
     */
    fun defaultAccountId(kind: String): Long {
        fun fromEntries(type: String?): Pair<Long, Long>? = db.query(
            "SELECT e.account_id, e.created_at FROM entries e JOIN categories c ON c.id = e.category_id " +
                "JOIN accounts a ON a.id = e.account_id WHERE a.archived_at IS NULL" +
                (if (type != null) " AND c.type = ?" else "") + " ORDER BY e.created_at DESC, e.id DESC LIMIT 1",
            if (type != null) arrayOf(type) else emptyArray(),
        ) { it.getLong(0) to it.getLong(1) }.firstOrNull()
        fun fromLoans(): Pair<Long, Long>? = db.query(
            "SELECT l.account_id, l.created_at FROM loan_entries l JOIN accounts a ON a.id = l.account_id " +
                "WHERE a.archived_at IS NULL ORDER BY l.created_at DESC, l.id DESC LIMIT 1",
        ) { it.getLong(0) to it.getLong(1) }.firstOrNull()
        val same = if (kind == "LOAN") fromLoans() else fromEntries(kind)
        if (same != null) return same.first
        val e = fromEntries(null)
        val l = fromLoans()
        val latest = if (e != null && l != null) (if (l.second > e.second) l else e) else e ?: l
        return latest?.first ?: listActiveAccounts().firstOrNull()?.id ?: DayBookDb.CASH_ACCOUNT_ID
    }

    fun entryCount(): Long = db.longQuery("SELECT count(*) FROM entries")

    // ─── Statistics ───────────────────────────────────────────────────────

    private fun typeFilter(categoryId: Long?) =
        "FROM entries e JOIN categories c ON c.id = e.category_id " +
            "WHERE c.type = ? AND e.currency = ? AND e.epoch_day BETWEEN ? AND ?" + if (categoryId != null) " AND e.category_id = ?" else ""

    private fun typeArgs(type: String, currency: String, range: DayRange, categoryId: Long?): Array<Any?> =
        if (categoryId != null) arrayOf(type, currency, range.start, range.end, categoryId) else arrayOf(type, currency, range.start, range.end)

    /** Expense or income per day (only days that have some), optionally for one category. */
    fun dailyTotals(type: String, currency: String, range: DayRange, categoryId: Long? = null): Map<Int, Long> = db.query(
        "SELECT e.epoch_day, sum(e.amount) ${typeFilter(categoryId)} GROUP BY e.epoch_day",
        typeArgs(type, currency, range, categoryId),
    ) { it.getInt(0) to it.getLong(1) }.toMap()

    /** One total and how many entries make it up. */
    fun typeTotal(type: String, currency: String, range: DayRange, categoryId: Long? = null): TypeTotal = db.query(
        "SELECT coalesce(sum(e.amount), 0), count(*) ${typeFilter(categoryId)}",
        typeArgs(type, currency, range, categoryId),
    ) { TypeTotal(it.getLong(0), it.getInt(1)) }.first()

    /** Every entry of a category in a period, newest first (at most `limit`). */
    fun categoryEntries(categoryId: Long, currency: String, range: DayRange, limit: Int = 500): List<CategoryEntry> = db.query(
        "SELECT id, amount, epoch_day, note FROM entries WHERE category_id = ? AND currency = ? AND epoch_day BETWEEN ? AND ? " +
            "ORDER BY epoch_day DESC, created_at DESC LIMIT $limit",
        arrayOf(categoryId, currency, range.start, range.end),
    ) { CategoryEntry(it.getLong(0), it.getLong(1), it.getInt(2), if (it.isNull(3)) null else it.getString(3)) }
}
