package app.daybook.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import app.daybook.lib.Money

/**
 * Entry writers and picker defaults. Port of src/db/entries.ts (plus the
 * pickerAccount / defaultAccountId helpers from src/db/accounts.ts).
 */
data class EntryInput(
    val categoryId: Long,
    /** Minor units, > 0. Whether it's income or expense comes from the category. */
    val amount: Long,
    val currency: String,
    val epochDay: Int,
    val note: String?,
    val accountId: Long = DayBookDb.CASH_ACCOUNT_ID,
)

object Entries {
    private fun clean(input: EntryInput): EntryInput {
        require(input.amount in 1..Money.MAX_SAFE) { "Amount must be more than zero" }
        val trimmed = input.note?.trim()
        return input.copy(note = if (trimmed.isNullOrEmpty()) null else trimmed)
    }

    fun add(db: DayBookDb, input: EntryInput, now: Long = System.currentTimeMillis()): Long {
        val c = clean(input)
        return db.write { d ->
            d.insertOrThrow("entries", null, ContentValues().apply {
                put("amount", c.amount)
                put("currency", c.currency)
                put("category_id", c.categoryId)
                put("account_id", c.accountId)
                put("epoch_day", c.epochDay)
                put("note", c.note)
                put("created_at", now)
                put("updated_at", now)
            })
        }
    }

    fun update(db: DayBookDb, id: Long, input: EntryInput, now: Long = System.currentTimeMillis()) {
        val c = clean(input)
        db.write { d ->
            d.update("entries", ContentValues().apply {
                put("amount", c.amount)
                put("currency", c.currency)
                put("category_id", c.categoryId)
                put("account_id", c.accountId)
                put("epoch_day", c.epochDay)
                put("note", c.note)
                put("updated_at", now)
            }, "id = ?", arrayOf(id.toString()))
        }
    }

    fun get(db: DayBookDb, id: Long): Entry? = db.query(
        "SELECT id, amount, currency, category_id, account_id, epoch_day, note, created_at, updated_at FROM entries WHERE id = ?",
        arrayOf(id),
    ) { it.toEntry() }.firstOrNull()

    /** Deletes an entry and returns it, so Undo can put it back. */
    fun delete(db: DayBookDb, id: Long): Entry? {
        val row = get(db, id) ?: return null
        db.write { d -> d.delete("entries", "id = ?", arrayOf(id.toString())) }
        return row
    }

    /** Puts back a deleted entry exactly as it was (same id, so nothing else changes). */
    fun restore(db: DayBookDb, row: Entry) {
        db.write { d ->
            d.insertWithOnConflict("entries", null, ContentValues().apply {
                put("id", row.id)
                put("amount", row.amount)
                put("currency", row.currency)
                put("category_id", row.categoryId)
                put("account_id", row.accountId)
                put("epoch_day", row.epochDay)
                put("note", row.note)
                put("created_at", row.createdAt)
                put("updated_at", row.updatedAt)
            }, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    /** Puts an edited entry back to how it was before the edit. */
    fun revert(db: DayBookDb, row: Entry) {
        db.write { d ->
            d.update("entries", ContentValues().apply {
                put("amount", row.amount)
                put("currency", row.currency)
                put("category_id", row.categoryId)
                put("account_id", row.accountId)
                put("epoch_day", row.epochDay)
                put("note", row.note)
                put("created_at", row.createdAt)
                put("updated_at", row.updatedAt)
            }, "id = ?", arrayOf(row.id.toString()))
        }
    }

    /** The category of the most recently added entry of this type, if still active. */
    fun lastUsedCategoryId(db: DayBookDb, type: String): Long? = db.query(
        "SELECT c.id FROM entries e JOIN categories c ON c.id = e.category_id " +
            "WHERE c.type = ? AND c.archived_at IS NULL ORDER BY e.created_at DESC, e.id DESC LIMIT 1",
        arrayOf(type),
    ) { it.getLong(0) }.firstOrNull()

    /** Active accounts for pickers, plus an archived `keepId` if editing an older record. */
    fun pickerAccounts(db: DayBookDb, keepId: Long? = null): List<Account> {
        val list = db.query(
            "SELECT id, name, kind, icon, color, position, archived_at, created_at FROM accounts " +
                "WHERE archived_at IS NULL ORDER BY position, id",
        ) { it.toAccount() }.toMutableList()
        if (keepId != null && list.none { it.id == keepId }) {
            db.query(
                "SELECT id, name, kind, icon, color, position, archived_at, created_at FROM accounts WHERE id = ?",
                arrayOf(keepId),
            ) { it.toAccount() }.firstOrNull()?.let { list += it }
        }
        return list
    }

    /**
     * The account a new record starts on: the one used last for the same kind of
     * record, then the one used last for anything, then the first active account.
     */
    fun defaultAccountId(db: DayBookDb, kind: String): Long {
        fun fromEntries(type: String?): Pair<Long, Long>? {
            val where = if (type != null) "a.archived_at IS NULL AND c.type = ?" else "a.archived_at IS NULL"
            val args: Array<Any?> = if (type != null) arrayOf(type) else emptyArray()
            return db.query(
                "SELECT e.account_id, e.created_at FROM entries e " +
                    "JOIN categories c ON c.id = e.category_id " +
                    "JOIN accounts a ON a.id = e.account_id " +
                    "WHERE $where ORDER BY e.created_at DESC, e.id DESC LIMIT 1",
                args,
            ) { it.getLong(0) to it.getLong(1) }.firstOrNull()
        }

        fun fromLoans(): Pair<Long, Long>? = db.query(
            "SELECT l.account_id, l.created_at FROM loan_entries l " +
                "JOIN accounts a ON a.id = l.account_id " +
                "WHERE a.archived_at IS NULL ORDER BY l.created_at DESC, l.id DESC LIMIT 1",
        ) { it.getLong(0) to it.getLong(1) }.firstOrNull()

        val same = if (kind == "LOAN") fromLoans() else fromEntries(kind)
        if (same != null) return same.first

        val e = fromEntries(null)
        val l = fromLoans()
        val latest = when {
            e != null && l != null -> if (l.second > e.second) l else e
            e != null -> e
            else -> l
        }
        if (latest != null) return latest.first

        return db.query("SELECT id FROM accounts WHERE archived_at IS NULL ORDER BY position, id LIMIT 1") {
            it.getLong(0)
        }.firstOrNull() ?: DayBookDb.CASH_ACCOUNT_ID
    }

    private fun Cursor.toEntry() = Entry(
        id = getLong(0),
        amount = getLong(1),
        currency = getString(2),
        categoryId = getLong(3),
        accountId = getLong(4),
        epochDay = getInt(5),
        note = if (isNull(6)) null else getString(6),
        createdAt = getLong(7),
        updatedAt = getLong(8),
    )

    private fun Cursor.toAccount() = Account(
        id = getLong(0),
        name = getString(1),
        kind = getString(2),
        icon = getString(3),
        color = getString(4),
        position = getLong(5),
        archivedAt = if (isNull(6)) null else getLong(6),
        createdAt = getLong(7),
    )
}
