package app.daybook.data

/**
 * One class per table row. Amounts are whole minor units, days are epoch
 * days (see lib/Dates.kt), timestamps are ms since epoch. Same fields as the
 * React Native app's schema.ts.
 */

object AccountKind {
    const val CASH = "CASH"
    const val MOBILE = "MOBILE"
    const val BANK = "BANK"
    const val OTHER = "OTHER"
    val all = listOf(CASH, MOBILE, BANK, OTHER)
}

object CategoryType {
    const val EXPENSE = "EXPENSE"
    const val INCOME = "INCOME"
    val all = listOf(EXPENSE, INCOME)
}

object LoanDir {
    /** You lent, or paid back. */
    const val GAVE = "GAVE"
    /** You borrowed, or were paid back. */
    const val GOT = "GOT"
    val all = listOf(GAVE, GOT)
}

data class Account(
    val id: Long,
    val name: String,
    val kind: String,
    val icon: String,
    /** "#RRGGBB" */
    val color: String,
    val position: Long,
    val archivedAt: Long?,
    val createdAt: Long,
)

data class Category(
    val id: Long,
    val name: String,
    val type: String,
    /** Icon name from the icon font, or the emoji itself when isEmoji. */
    val icon: String,
    val isEmoji: Boolean,
    val color: String,
    val position: Long,
    /** Archived instead of deleted, so old entries keep their name and icon. */
    val archivedAt: Long?,
    val createdAt: Long,
)

data class Entry(
    val id: Long,
    val amount: Long,
    val currency: String,
    val categoryId: Long,
    val accountId: Long,
    val epochDay: Int,
    val note: String?,
    val createdAt: Long,
    val updatedAt: Long,
)

data class Person(
    val id: Long,
    val name: String,
    val phone: String?,
    val createdAt: Long,
)

data class LoanEntry(
    val id: Long,
    val personId: Long,
    val dir: String,
    val amount: Long,
    val currency: String,
    val accountId: Long,
    val epochDay: Int,
    val note: String?,
    val createdAt: Long,
)

/** Your own money moving between accounts. Not income or expense. */
data class Transfer(
    val id: Long,
    val fromAccountId: Long,
    val toAccountId: Long,
    val amount: Long,
    val currency: String,
    val epochDay: Int,
    val note: String?,
    /** The fee, saved as an expense entry from the source account. */
    val feeEntryId: Long?,
    val createdAt: Long,
    val updatedAt: Long,
)

/** Starting balances and "Set balance" corrections. Signed; never income or expense. */
data class Adjustment(
    val id: Long,
    val accountId: Long,
    val amount: Long,
    val currency: String,
    val epochDay: Int,
    val note: String?,
    val createdAt: Long,
)

/** Every row of every data table. */
data class BackupData(
    val accounts: List<Account>,
    val categories: List<Category>,
    val entries: List<Entry>,
    val people: List<Person>,
    val loanEntries: List<LoanEntry>,
    val transfers: List<Transfer>,
    val adjustments: List<Adjustment>,
)
