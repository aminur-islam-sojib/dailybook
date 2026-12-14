package app.daybook.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import app.daybook.lib.Money

/** What the Add/Edit sheet saves. */
data class EntryInput(
    val categoryId: Long,
    /** Minor units, > 0. Whether it's income or expense comes from the category. */
    val amount: Long,
    val currency: String,
    val epochDay: Int,
    val note: String?,
    /** Where the money came from or went to. Null: the account stays as it is (new entries: Cash). */
    val accountId: Long? = null,
)

/** Adding, editing and deleting entries, with what Undo needs. Port of src/db/entries.ts. */
class Entries(private val db: DayBookDb) {

    private fun clean(input: EntryInput): EntryInput {
        require(input.amount in 1..Money.MAX_SAFE) { "Amount must be more than zero" }
        val note = input.note?.trim().orEmpty()
        return input.copy(note = note.ifEmpty { null })
    }

    private fun values(i: EntryInput) = ContentValues().apply {
        put("category_id", i.categoryId)
        put("amount", i.amount)
        put("currency", i.currency)
        put("epoch_day", i.epochDay)
        put("note", i.note)
        if (i.accountId != null) put("account_id", i.accountId)
    }

    fun add(input: EntryInput, now: Long = System.currentTimeMillis()): Long {
        val i = clean(input)
        return db.write { d ->
            d.insertOrThrow("entries", null, values(i).apply { put("created_at", now); put("updated_at", now) })
        }
    }

    fun update(id: Long, input: EntryInput, now: Long = System.currentTimeMillis()) {
        val i = clean(input)
        db.write { d -> d.update("entries", values(i).apply { put("updated_at", now) }, "id = ?", arrayOf(id.toString())) }
    }

    fun get(id: Long): Entry? = db.query("$SELECT WHERE id = ?", arrayOf(id), ::readEntry).firstOrNull()

    /** Deletes an entry and returns it, so Undo can put it back. */
    fun delete(id: Long): Entry? = db.write { d ->
        val row = get(id) ?: return@write null
        d.delete("entries", "id = ?", arrayOf(id.toString()))
        row
    }

    /** Puts back a deleted entry exactly as it was (same id, so nothing else changes). */
    fun restore(row: Entry) {
        db.write { d -> insertKeepingId(d, row) }
    }

    /** Puts an edited entry back to how it was before the edit. */
    fun revert(row: Entry) {
        db.write { d -> d.update("entries", allValues(row), "id = ?", arrayOf(row.id.toString())) }
    }

    /** The category of the most recently added entry of this type, if still active. */
    fun lastUsedCategoryId(type: String): Long? = db.query(
        "SELECT c.id FROM entries e JOIN categories c ON c.id = e.category_id " +
            "WHERE c.type = ? AND c.archived_at IS NULL ORDER BY e.created_at DESC, e.id DESC LIMIT 1",
        arrayOf(type),
    ) { it.getLong(0) }.firstOrNull()

    companion object {
        const val SELECT =
            "SELECT id, amount, currency, category_id, account_id, epoch_day, note, created_at, updated_at FROM entries"

        fun readEntry(c: Cursor) = Entry(
            c.getLong(0), c.getLong(1), c.getString(2), c.getLong(3), c.getLong(4), c.getInt(5),
            if (c.isNull(6)) null else c.getString(6), c.getLong(7), c.getLong(8),
        )

        internal fun allValues(e: Entry) = ContentValues().apply {
            put("amount", e.amount); put("currency", e.currency); put("category_id", e.categoryId)
            put("account_id", e.accountId); put("epoch_day", e.epochDay); put("note", e.note)
            put("created_at", e.createdAt); put("updated_at", e.updatedAt)
        }

        /** Insert with the same id; does nothing if that id is taken again. */
        internal fun insertKeepingId(d: SQLiteDatabase, e: Entry) {
            d.insertWithOnConflict("entries", null, allValues(e).apply { put("id", e.id) }, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }
}
