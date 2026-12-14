package app.daybook.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import app.daybook.lib.CategoryIcons
import app.daybook.lib.Money

/**
 * Accounts: where money sits (Cash, bKash, Bank…). Port of src/db/accounts.ts.
 * Balances are never stored; see Queries.accountBalances(). Moving your own
 * money between accounts is a transfer (not income or expense); "Set balance"
 * saves a correction.
 */

/** A problem the user can fix (shown as-is). */
class AccountError(message: String) : Exception(message)

data class AccountInput(val name: String, val kind: String, val icon: String, val color: String)

/** An account with how many records use it (Menu → Accounts). */
data class ManagedAccount(val account: Account, val records: Long) {
    val id get() = account.id
    val name get() = account.name
}

data class AccountLists(val active: List<ManagedAccount>, val archived: List<ManagedAccount>)

/** One line of the first-time setup: an account that exists, or a new one; what it holds now (null = leave it). */
data class SetupItem(val accountId: Long? = null, val input: AccountInput? = null, val balance: Long?)

data class SetupResult(val accountIds: List<Long>, val adjustmentIds: List<Long>)

const val ACCOUNT_NAME_MAX = 40

/** What each kind of account is called on screen. */
val KIND_LABEL = mapOf(
    AccountKind.CASH to "Cash in hand",
    AccountKind.MOBILE to "Mobile wallet",
    AccountKind.BANK to "Bank account",
    AccountKind.OTHER to "Other",
)

data class KindChoice(val kind: String, val label: String, val icon: String)

/** The kinds offered when making an account, each with the icon it starts with. */
val KINDS = listOf(
    KindChoice(AccountKind.CASH, "Cash", "cash"),
    KindChoice(AccountKind.MOBILE, "Mobile wallet", "cellphone"),
    KindChoice(AccountKind.BANK, "Bank", "bank"),
    KindChoice(AccountKind.OTHER, "Other", "piggy-bank"),
)

/** Icons that suit an account. */
val ACCOUNT_ICONS = listOf(
    "cash", "cash-multiple", "cellphone", "bank", "credit-card", "piggy-bank",
    "hand-coin", "briefcase", "storefront", "home", "shield-check", "gift",
)

/** The choices on "Set up your accounts" (common in Bangladesh; any can be renamed later). */
val ACCOUNT_PRESETS = listOf(
    AccountInput("bKash", AccountKind.MOBILE, "cellphone", "#E2136E"),
    AccountInput("Nagad", AccountKind.MOBILE, "cellphone", "#F15A22"),
    AccountInput("Rocket", AccountKind.MOBILE, "cellphone", "#8C3494"),
    AccountInput("Bank", AccountKind.BANK, "bank", "#2F80ED"),
    AccountInput("Card", AccountKind.OTHER, "credit-card", "#4A4540"),
)

class Accounts(private val db: DayBookDb) {
    private val queries = Queries(db)

    private fun clean(input: AccountInput): AccountInput {
        val name = input.name.trim().replace(Regex("\\s+"), " ")
        if (name.isEmpty()) throw AccountError("Give the account a name.")
        if (name.length > ACCOUNT_NAME_MAX) throw AccountError("Keep the name under $ACCOUNT_NAME_MAX letters.")
        return input.copy(name = name)
    }

    private fun assertNameFree(name: String, exceptId: Long? = null) {
        val key = CategoryIcons.nameKey(name)
        val clash = db.query("SELECT id, name FROM accounts WHERE archived_at IS NULL") { it.getLong(0) to it.getString(1) }
            .firstOrNull { (id, n) -> id != exceptId && CategoryIcons.nameKey(n) == key }
        if (clash != null) throw AccountError("You already have an account called \"${clash.second}\".")
    }

    private fun nextPosition(): Long = db.longQuery("SELECT coalesce(max(position), 0) FROM accounts WHERE archived_at IS NULL") + 1

    fun find(id: Long): Account? = queries.getAccount(id)

    private fun insert(d: SQLiteDatabase, input: AccountInput, now: Long): Long {
        val a = clean(input)
        assertNameFree(a.name)
        return d.insertOrThrow("accounts", null, ContentValues().apply {
            put("name", a.name); put("kind", a.kind); put("icon", a.icon); put("color", a.color)
            put("position", nextPosition()); put("created_at", now)
        })
    }

    fun create(input: AccountInput, now: Long = System.currentTimeMillis()): Long = db.write { d -> insert(d, input, now) }

    /** Name, kind, icon and colour can change; records keep pointing at the account. */
    fun update(id: Long, input: AccountInput) {
        val a = clean(input)
        db.write { d ->
            val current = find(id) ?: throw AccountError("This account no longer exists.")
            if (current.archivedAt == null && CategoryIcons.nameKey(a.name) != CategoryIcons.nameKey(current.name)) assertNameFree(a.name, id)
            d.update("accounts", ContentValues().apply {
                put("name", a.name); put("kind", a.kind); put("icon", a.icon); put("color", a.color)
            }, "id = ?", arrayOf(id.toString()))
        }
    }

    /** Hides an account from pickers. Its records keep it, so history still shows its name. Cash stays. */
    fun archive(id: Long, now: Long = System.currentTimeMillis()) {
        if (id == DayBookDb.CASH_ACCOUNT_ID) throw AccountError(CASH_STAYS)
        db.write { d ->
            d.update("accounts", ContentValues().apply { put("archived_at", now) }, "id = ? AND archived_at IS NULL", arrayOf(id.toString()))
        }
    }

    /** Brings an archived account back, at the end of the list. */
    fun restore(id: Long) {
        db.write { d ->
            val current = find(id)
            if (current == null || current.archivedAt == null) return@write
            assertNameFree(current.name)
            d.update("accounts", ContentValues().apply { putNull("archived_at"); put("position", nextPosition()) }, "id = ?", arrayOf(id.toString()))
        }
    }

    /** Saves the order the user put the accounts in. */
    fun reorder(orderedIds: List<Long>) {
        db.write { d ->
            orderedIds.forEachIndexed { i, id ->
                d.update("accounts", ContentValues().apply { put("position", i + 1) }, "id = ?", arrayOf(id.toString()))
            }
        }
    }

    /** Moves an active account one place up (-1) or down (+1). False at either end. */
    fun move(id: Long, direction: Int): Boolean {
        val ids = queries.listActiveAccounts().map { it.id }.toMutableList()
        val from = ids.indexOf(id)
        val to = from + direction
        if (from < 0 || to < 0 || to >= ids.size) return false
        ids[from] = ids[to].also { ids[to] = ids[from] }
        reorder(ids)
        return true
    }

    /** Menu → Accounts: active ones in order, archived ones after, each with how many records use it. */
    fun list(): AccountLists {
        val all = db.query(
            "SELECT a.id, a.name, a.kind, a.icon, a.color, a.position, a.archived_at, a.created_at, " +
                "(SELECT count(*) FROM entries WHERE account_id = a.id) + (SELECT count(*) FROM loan_entries WHERE account_id = a.id) " +
                "+ (SELECT count(*) FROM transfers WHERE from_account_id = a.id OR to_account_id = a.id) " +
                "+ (SELECT count(*) FROM adjustments WHERE account_id = a.id) " +
                "FROM accounts a ORDER BY a.archived_at IS NOT NULL, a.position, a.id",
        ) { ManagedAccount(readAccount(it), it.getLong(8)) }
        return AccountLists(all.filter { it.account.archivedAt == null }, all.filter { it.account.archivedAt != null })
    }

    /** How many records use an account (entries, loans, transfers, corrections). */
    fun recordCountFor(id: Long): Long = db.longQuery(
        "SELECT (SELECT count(*) FROM entries WHERE account_id = ?1) + (SELECT count(*) FROM loan_entries WHERE account_id = ?1) " +
            "+ (SELECT count(*) FROM transfers WHERE from_account_id = ?1 OR to_account_id = ?1) " +
            "+ (SELECT count(*) FROM adjustments WHERE account_id = ?1)",
        id,
    )

    /** Deletes an unused account for good (used ones are archived instead). Returns it, so Undo can put it back. */
    fun delete(id: Long): Account? {
        if (id == DayBookDb.CASH_ACCOUNT_ID) throw AccountError(CASH_STAYS)
        if (recordCountFor(id) > 0) throw AccountError("This account has records. Archive it instead, so they keep it.")
        return db.write { d ->
            val row = find(id) ?: return@write null
            d.delete("accounts", "id = ?", arrayOf(id.toString()))
            row
        }
    }

    fun undelete(row: Account) {
        db.write { d -> d.insertWithOnConflict("accounts", null, accountValues(row).apply { put("id", row.id) }, SQLiteDatabase.CONFLICT_IGNORE) }
    }

    // ─── First-time setup ──────────────────────────────────────────────────

    /**
     * Creates the ticked accounts and records what each holds now, all at once.
     * The amounts are saved as corrections on `epochDay` (like Set balance), so
     * they change the balance but aren't income.
     */
    fun setUp(items: List<SetupItem>, currency: String, epochDay: Int, now: Long = System.currentTimeMillis()): SetupResult = db.write { d ->
        val accountIds = mutableListOf<Long>()
        val adjustmentIds = mutableListOf<Long>()
        for (item in items) {
            if (item.balance != null && item.balance !in 0..Money.MAX_SAFE) throw AccountError("Type what each account holds now.")
            val id = item.accountId ?: run {
                val input = item.input ?: return@run null
                insert(d, input, now).also { accountIds += it }
            } ?: continue
            if (item.accountId != null && find(id) == null) throw AccountError("This account no longer exists.")
            if (item.balance == null) continue
            val diff = item.balance - queries.accountBalance(id, currency, epochDay)
            if (diff == 0L) continue
            adjustmentIds += d.insertOrThrow("adjustments", null, ContentValues().apply {
                put("account_id", id); put("amount", diff); put("currency", currency); put("epoch_day", epochDay)
                put("note", "Starting balance"); put("created_at", now)
            })
        }
        SetupResult(accountIds, adjustmentIds)
    }

    /** Undo for setUp: removes what it added. */
    fun undoSetUp(result: SetupResult) {
        db.write { d ->
            result.adjustmentIds.forEach { d.delete("adjustments", "id = ?", arrayOf(it.toString())) }
            result.accountIds.forEach { if (recordCountFor(it) == 0L) d.delete("accounts", "id = ?", arrayOf(it.toString())) }
        }
    }

    // ─── Balance corrections ───────────────────────────────────────────────

    /**
     * "Set balance": makes the account hold `target` at the end of `epochDay` by
     * saving the difference as a correction (not income or expense). Returns the
     * correction, or null when the balance was already right.
     */
    fun setBalance(accountId: Long, currency: String, target: Long, epochDay: Int, now: Long = System.currentTimeMillis()): Adjustment? {
        if (Math.abs(target) > Money.MAX_SAFE) throw AccountError("Type the amount the account holds.")
        find(accountId) ?: throw AccountError("Pick an account.")
        val diff = target - queries.accountBalance(accountId, currency, epochDay)
        if (diff == 0L) return null
        val id = db.write { d ->
            d.insertOrThrow("adjustments", null, ContentValues().apply {
                put("account_id", accountId); put("amount", diff); put("currency", currency); put("epoch_day", epochDay)
                putNull("note"); put("created_at", now)
            })
        }
        return Adjustment(id, accountId, diff, currency, epochDay, null, now)
    }

    fun deleteAdjustment(id: Long): Adjustment? = db.write { d ->
        val row = db.query("SELECT id, account_id, amount, currency, epoch_day, note, created_at FROM adjustments WHERE id = ?", arrayOf(id)) {
            Adjustment(it.getLong(0), it.getLong(1), it.getLong(2), it.getString(3), it.getInt(4), if (it.isNull(5)) null else it.getString(5), it.getLong(6))
        }.firstOrNull() ?: return@write null
        d.delete("adjustments", "id = ?", arrayOf(id.toString()))
        row
    }

    fun restoreAdjustment(row: Adjustment) {
        db.write { d ->
            d.insertWithOnConflict("adjustments", null, ContentValues().apply {
                put("id", row.id); put("account_id", row.accountId); put("amount", row.amount); put("currency", row.currency)
                put("epoch_day", row.epochDay); put("note", row.note); put("created_at", row.createdAt)
            }, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    companion object {
        const val CASH_STAYS = "Cash is always there. You can rename it, but not remove it."

        private fun readAccount(c: Cursor) = Account(
            c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getLong(5),
            if (c.isNull(6)) null else c.getLong(6), c.getLong(7),
        )

        private fun accountValues(a: Account) = ContentValues().apply {
            put("name", a.name); put("kind", a.kind); put("icon", a.icon); put("color", a.color)
            put("position", a.position); put("archived_at", a.archivedAt); put("created_at", a.createdAt)
        }
    }
}

// ─── Transfers ──────────────────────────────────────────────────────────────

data class TransferInput(
    val fromAccountId: Long,
    val toAccountId: Long,
    /** Minor units, > 0. */
    val amount: Long,
    val currency: String,
    val epochDay: Int,
    val note: String?,
    /** Minor units; 0 = no fee. Saved as an expense from the source account. */
    val fee: Long,
)

data class TransferWithFee(val transfer: Transfer, val fee: Long) {
    val id get() = transfer.id
    fun toInput() = TransferInput(transfer.fromAccountId, transfer.toAccountId, transfer.amount, transfer.currency, transfer.epochDay, transfer.note, fee)
}

/** A deleted transfer and its fee entry, kept for Undo. */
data class DeletedTransfer(val transfer: Transfer, val fee: Entry?)

/** Where transfer fees go. Made the first time it's needed. */
object FeesCategory {
    const val NAME = "Fees & charges"
    const val ICON = "percent"
    const val COLOR = "#7A6FF0"
}

/** Moving your own money between accounts, with an optional fee. */
class Transfers(private val db: DayBookDb) {
    private val queries = Queries(db)

    fun get(id: Long): Transfer? = db.query(
        "SELECT id, from_account_id, to_account_id, amount, currency, epoch_day, note, fee_entry_id, created_at, updated_at " +
            "FROM transfers WHERE id = ?",
        arrayOf(id),
    ) {
        Transfer(
            it.getLong(0), it.getLong(1), it.getLong(2), it.getLong(3), it.getString(4), it.getInt(5),
            if (it.isNull(6)) null else it.getString(6), if (it.isNull(7)) null else it.getLong(7), it.getLong(8), it.getLong(9),
        )
    }.firstOrNull()

    /** A transfer with its fee's amount (0 when it has none). */
    fun getWithFee(id: Long): TransferWithFee? {
        val t = get(id) ?: return null
        val fee = t.feeEntryId?.let { db.longQuery("SELECT amount FROM entries WHERE id = ?", it) } ?: 0L
        return TransferWithFee(t, fee)
    }

    private fun clean(input: TransferInput): TransferInput {
        if (input.amount !in 1..Money.MAX_SAFE) throw AccountError("Type an amount more than zero.")
        if (input.fee !in 0..Money.MAX_SAFE) throw AccountError("The fee can’t be below zero.")
        if (input.fromAccountId == input.toAccountId) throw AccountError("Pick two different accounts.")
        if (queries.getAccount(input.fromAccountId) == null || queries.getAccount(input.toAccountId) == null) throw AccountError("Pick both accounts.")
        val note = input.note?.trim().orEmpty()
        return input.copy(note = note.ifEmpty { null })
    }

    private fun feesCategoryId(d: SQLiteDatabase, now: Long): Long {
        val key = CategoryIcons.nameKey(FeesCategory.NAME)
        db.query("SELECT id, name FROM categories WHERE type = 'EXPENSE' AND archived_at IS NULL") { it.getLong(0) to it.getString(1) }
            .firstOrNull { CategoryIcons.nameKey(it.second) == key }?.let { return it.first }
        val position = db.longQuery("SELECT coalesce(max(position), 0) FROM categories WHERE type = 'EXPENSE' AND archived_at IS NULL") + 1
        return d.insertOrThrow("categories", null, ContentValues().apply {
            put("name", FeesCategory.NAME); put("type", CategoryType.EXPENSE); put("icon", FeesCategory.ICON); put("is_emoji", 0)
            put("color", FeesCategory.COLOR); put("position", position); put("created_at", now)
        })
    }

    private fun feeNote(t: TransferInput): String {
        fun name(id: Long) = queries.getAccount(id)?.name ?: "?"
        return "Transfer fee: ${name(t.fromAccountId)} → ${name(t.toAccountId)}"
    }

    private fun feeValues(t: TransferInput, now: Long) = ContentValues().apply {
        put("amount", t.fee); put("currency", t.currency); put("account_id", t.fromAccountId); put("epoch_day", t.epochDay)
        put("note", feeNote(t)); put("updated_at", now)
    }

    private fun values(t: TransferInput, feeEntryId: Long?, now: Long) = ContentValues().apply {
        put("from_account_id", t.fromAccountId); put("to_account_id", t.toAccountId); put("amount", t.amount)
        put("currency", t.currency); put("epoch_day", t.epochDay); put("note", t.note); put("fee_entry_id", feeEntryId)
        put("updated_at", now)
    }

    fun add(input: TransferInput, now: Long = System.currentTimeMillis()): Long = db.write { d ->
        val t = clean(input)
        val feeEntryId = if (t.fee > 0) {
            d.insertOrThrow("entries", null, feeValues(t, now).apply { put("category_id", feesCategoryId(d, now)); put("created_at", now) })
        } else null
        d.insertOrThrow("transfers", null, values(t, feeEntryId, now).apply { put("created_at", now) })
    }

    /** Saves an edited transfer; its fee entry follows (made, changed or removed). */
    fun update(id: Long, input: TransferInput, now: Long = System.currentTimeMillis()) {
        db.write { d ->
            val current = get(id) ?: throw AccountError("This transfer no longer exists.")
            val t = clean(input)
            var feeEntryId = current.feeEntryId
            if (t.fee > 0) {
                if (feeEntryId != null) d.update("entries", feeValues(t, now), "id = ?", arrayOf(feeEntryId.toString()))
                else feeEntryId = d.insertOrThrow("entries", null, feeValues(t, now).apply {
                    put("category_id", feesCategoryId(d, now)); put("created_at", now)
                })
            }
            d.update("transfers", values(t, if (t.fee > 0) feeEntryId else null, now), "id = ?", arrayOf(id.toString()))
            if (t.fee == 0L && current.feeEntryId != null) d.delete("entries", "id = ?", arrayOf(current.feeEntryId.toString()))
        }
    }

    /**
     * Where a new transfer starts: `from` if given, otherwise the last transfer's
     * accounts (people repeat the same move, e.g. bKash → Cash), otherwise the
     * second account → the first. Archived accounts are skipped. Null with fewer
     * than two active accounts.
     */
    fun defaultPair(from: Long? = null): Pair<Long, Long>? {
        val active = queries.listActiveAccounts().map { it.id }
        if (active.size < 2) return null
        val last = db.query("SELECT from_account_id, to_account_id FROM transfers ORDER BY created_at DESC, id DESC LIMIT 1") {
            it.getLong(0) to it.getLong(1)
        }.firstOrNull()
        if (from != null && from in active) {
            val to = if (last != null && last.first == from && last.second in active) last.second else active.first { it != from }
            return from to to
        }
        if (last != null && last.first in active && last.second in active) return last
        return active[1] to active[0]
    }

    /** Deletes a transfer and its fee. Returns both, so Undo can put them back. */
    fun delete(id: Long): DeletedTransfer? = db.write { d ->
        val t = get(id) ?: return@write null
        d.delete("transfers", "id = ?", arrayOf(id.toString()))
        val fee = t.feeEntryId?.let { feeId ->
            db.query("${Entries.SELECT} WHERE id = ?", arrayOf(feeId), Entries::readEntry).firstOrNull()
                ?.also { d.delete("entries", "id = ?", arrayOf(feeId.toString())) }
        }
        DeletedTransfer(t, fee)
    }

    fun restore(saved: DeletedTransfer) {
        db.write { d ->
            saved.fee?.let { Entries.insertKeepingId(d, it) }
            val t = saved.transfer
            d.insertWithOnConflict("transfers", null, ContentValues().apply {
                put("id", t.id); put("from_account_id", t.fromAccountId); put("to_account_id", t.toAccountId)
                put("amount", t.amount); put("currency", t.currency); put("epoch_day", t.epochDay); put("note", t.note)
                put("fee_entry_id", if (saved.fee != null) t.feeEntryId else null)
                put("created_at", t.createdAt); put("updated_at", t.updatedAt)
            }, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }
}
