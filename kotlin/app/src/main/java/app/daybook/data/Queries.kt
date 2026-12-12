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

    /** Active categories of one type, in their order. */
    fun activeCategories(type: String): List<Category> = db.query(
        "SELECT id, name, type, icon, is_emoji, color, position, archived_at, created_at FROM categories " +
            "WHERE type = ? AND archived_at IS NULL ORDER BY position, id",
        arrayOf(type),
    ) {
        Category(it.getLong(0), it.getString(1), it.getString(2), it.getString(3), it.getLong(4) == 1L, it.getString(5), it.getLong(6), null, it.getLong(8))
    }

    fun entryCount(): Long = db.longQuery("SELECT count(*) FROM entries")
}
