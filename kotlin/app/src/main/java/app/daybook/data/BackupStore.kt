package app.daybook.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The last backup saved: when, the file's name, the folder's label and how many entries it held. */
data class LastBackup(val at: Long, val fileName: String, val folder: String, val entries: Int)

/** Backup and restore against the database. Port of src/db/backup.ts. */
object BackupStore {

    private fun Cursor.longOrNull(i: Int): Long? = if (isNull(i)) null else getLong(i)
    private fun Cursor.stringOrNull(i: Int): String? = if (isNull(i)) null else getString(i)

    /** Every row of every data table, ordered by id. */
    fun read(db: DayBookDb): BackupData = BackupData(
        accounts = db.query("SELECT id, name, kind, icon, color, position, archived_at, created_at FROM accounts ORDER BY id") {
            Account(it.getLong(0), it.getString(1), it.getString(2), it.getString(3), it.getString(4), it.getLong(5), it.longOrNull(6), it.getLong(7))
        },
        categories = db.query("SELECT id, name, type, icon, is_emoji, color, position, archived_at, created_at FROM categories ORDER BY id") {
            Category(
                it.getLong(0), it.getString(1), it.getString(2), it.getString(3), it.getLong(4) == 1L,
                it.getString(5), it.getLong(6), it.longOrNull(7), it.getLong(8),
            )
        },
        entries = db.query("SELECT id, amount, currency, category_id, account_id, epoch_day, note, created_at, updated_at FROM entries ORDER BY id") {
            Entry(it.getLong(0), it.getLong(1), it.getString(2), it.getLong(3), it.getLong(4), it.getInt(5), it.stringOrNull(6), it.getLong(7), it.getLong(8))
        },
        people = db.query("SELECT id, name, phone, created_at FROM people ORDER BY id") {
            Person(it.getLong(0), it.getString(1), it.stringOrNull(2), it.getLong(3))
        },
        loanEntries = db.query("SELECT id, person_id, dir, amount, currency, account_id, epoch_day, note, created_at FROM loan_entries ORDER BY id") {
            LoanEntry(it.getLong(0), it.getLong(1), it.getString(2), it.getLong(3), it.getString(4), it.getLong(5), it.getInt(6), it.stringOrNull(7), it.getLong(8))
        },
        transfers = db.query(
            "SELECT id, from_account_id, to_account_id, amount, currency, epoch_day, note, fee_entry_id, created_at, updated_at FROM transfers ORDER BY id",
        ) {
            Transfer(
                it.getLong(0), it.getLong(1), it.getLong(2), it.getLong(3), it.getString(4), it.getInt(5),
                it.stringOrNull(6), it.longOrNull(7), it.getLong(8), it.getLong(9),
            )
        },
        adjustments = db.query("SELECT id, account_id, amount, currency, epoch_day, note, created_at FROM adjustments ORDER BY id") {
            Adjustment(it.getLong(0), it.getLong(1), it.getLong(2), it.getString(3), it.getInt(4), it.stringOrNull(5), it.getLong(6))
        },
    )

    fun create(db: DayBookDb, settings: BackupFormat.Settings, now: Long = System.currentTimeMillis()) =
        BackupFormat.Backup(BackupFormat.FORMAT, now, settings, read(db))

    private fun deleteAll(d: SQLiteDatabase) {
        // Children first, for the foreign keys.
        for (table in listOf("transfers", "adjustments", "loan_entries", "entries", "people", "categories", "accounts")) {
            d.execSQL("DELETE FROM $table")
        }
    }

    /** Deletes everything. A fresh Cash account is made again. */
    fun wipeAll(db: DayBookDb, now: Long = System.currentTimeMillis()) {
        db.write { d ->
            deleteAll(d)
            DayBookDb.insertCash(d, now)
        }
    }

    /**
     * Replaces all data with the backup's, keeping every id, in one
     * transaction: if anything fails, nothing changes. Settings are not
     * touched here; the screen applies them.
     */
    fun restore(db: DayBookDb, b: BackupData) {
        db.write { d ->
            deleteAll(d)
            for (a in b.accounts) DayBookDb.insertAccount(d, a)
            for (c in b.categories) {
                d.insertOrThrow("categories", null, ContentValues().apply {
                    put("id", c.id); put("name", c.name); put("type", c.type); put("icon", c.icon)
                    put("is_emoji", if (c.isEmoji) 1 else 0); put("color", c.color); put("position", c.position)
                    put("archived_at", c.archivedAt); put("created_at", c.createdAt)
                })
            }
            for (p in b.people) {
                d.insertOrThrow("people", null, ContentValues().apply {
                    put("id", p.id); put("name", p.name); put("phone", p.phone); put("created_at", p.createdAt)
                })
            }
            for (e in b.entries) {
                d.insertOrThrow("entries", null, ContentValues().apply {
                    put("id", e.id); put("amount", e.amount); put("currency", e.currency); put("category_id", e.categoryId)
                    put("account_id", e.accountId); put("epoch_day", e.epochDay); put("note", e.note)
                    put("created_at", e.createdAt); put("updated_at", e.updatedAt)
                })
            }
            for (l in b.loanEntries) {
                d.insertOrThrow("loan_entries", null, ContentValues().apply {
                    put("id", l.id); put("person_id", l.personId); put("dir", l.dir); put("amount", l.amount)
                    put("currency", l.currency); put("account_id", l.accountId); put("epoch_day", l.epochDay)
                    put("note", l.note); put("created_at", l.createdAt)
                })
            }
            for (t in b.transfers) {
                d.insertOrThrow("transfers", null, ContentValues().apply {
                    put("id", t.id); put("from_account_id", t.fromAccountId); put("to_account_id", t.toAccountId)
                    put("amount", t.amount); put("currency", t.currency); put("epoch_day", t.epochDay); put("note", t.note)
                    put("fee_entry_id", t.feeEntryId); put("created_at", t.createdAt); put("updated_at", t.updatedAt)
                })
            }
            for (a in b.adjustments) {
                d.insertOrThrow("adjustments", null, ContentValues().apply {
                    put("id", a.id); put("account_id", a.accountId); put("amount", a.amount); put("currency", a.currency)
                    put("epoch_day", a.epochDay); put("note", a.note); put("created_at", a.createdAt)
                })
            }
        }
    }

    fun recordBackup(db: DayBookDb, info: LastBackup) {
        val json = buildJsonObject {
            put("at", info.at); put("fileName", info.fileName); put("folder", info.folder); put("entries", info.entries)
        }
        db.write { it.execSQL("INSERT OR REPLACE INTO meta (key, value) VALUES ('last_backup', ?)", arrayOf(json.toString())) }
    }

    fun readLastBackup(db: DayBookDb): LastBackup? {
        val raw = db.query("SELECT value FROM meta WHERE key = 'last_backup'") { it.getString(0) }.firstOrNull() ?: return null
        return try {
            val o = Json.parseToJsonElement(raw) as JsonObject
            fun p(k: String) = o[k] as JsonPrimitive
            LastBackup(p("at").content.toDouble().toLong(), p("fileName").content, p("folder").content, p("entries").content.toDouble().toInt())
        } catch (_: Exception) {
            null
        }
    }
}
