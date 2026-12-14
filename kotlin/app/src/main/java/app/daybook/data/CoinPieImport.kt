package app.daybook.data

import android.content.ContentValues
import app.daybook.lib.CategoryIcons
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** How a CoinPie import treats what DayBook already holds. */
enum class ImportMode(val key: String) { REPLACE("replace"), MERGE("merge") }

data class ImportResult(
    val categoriesAdded: Int = 0,
    val categoriesMatched: Int = 0,
    val entriesAdded: Int = 0,
    val peopleAdded: Int = 0,
    val loansAdded: Int = 0,
    /** Rows already in the database (same amount, day and creation time), skipped. */
    val duplicatesSkipped: Int = 0,
)

/**
 * Writes prepared CoinPie rows in one transaction. Port of
 * src/db/importBackup.ts.
 *
 * REPLACE deletes all entries, categories, people, loans, transfers and
 * balance corrections first (accounts stay). Imported rows go into Cash:
 * CoinPie has no accounts.
 *
 * MERGE keeps existing data and skips rows already imported, so importing
 * the same backup twice adds nothing. A backup category goes to the category
 * with the same type and name (ignoring case): an active one if there is
 * one, else an archived one, so archiving a category doesn't make it come
 * back. A category with no match is only added when a new entry needs it (or
 * it has no entries in the backup at all), so renaming one doesn't bring back
 * an empty copy. People with the same name are reused.
 */
object CoinPieImport {

    fun run(db: DayBookDb, rows: CoinPie.Rows, mode: ImportMode, now: Long = System.currentTimeMillis()): ImportResult = db.write { d ->
        var categoriesAdded = 0
        var categoriesMatched = 0
        var entriesAdded = 0
        var peopleAdded = 0
        var loansAdded = 0
        var duplicates = 0

        if (mode == ImportMode.REPLACE) {
            // Accounts stay; everything recorded in them goes.
            for (table in listOf("transfers", "adjustments", "loan_entries", "entries", "people", "categories")) d.execSQL("DELETE FROM $table")
        }

        // Entries already in the database (or twice in the backup) are skipped.
        fun entryKey(amount: Long, day: Int, createdAt: Long) = "$amount:$day:$createdAt"
        val seen = db.query("SELECT amount, epoch_day, created_at FROM entries") { entryKey(it.getLong(0), it.getInt(1), it.getLong(2)) }.toHashSet()
        val fresh = rows.entries.filter { seen.add(entryKey(it.amount, it.epochDay, it.createdAt)) }
        duplicates += rows.entries.size - fresh.size
        val neededKeys = fresh.mapTo(HashSet()) { it.categoryKey }
        val usedInBackup = rows.entries.mapTo(HashSet()) { it.categoryKey }

        // Categories: match by type + name, preferring an active one, then the most recently archived.
        val catByName = HashMap<String, Long>()
        db.query("SELECT id, type, name FROM categories ORDER BY archived_at IS NULL, archived_at, id") {
            Triple(it.getLong(0), it.getString(1), it.getString(2))
        }.forEach { (id, type, name) -> catByName["$type:${CategoryIcons.nameKey(name)}"] = id } // later rows win
        val maxPos = HashMap<String, Long>()
        db.query("SELECT type, MAX(position) FROM categories WHERE archived_at IS NULL GROUP BY type") { it.getString(0) to it.getLong(1) }
            .forEach { (type, pos) -> maxPos[type] = pos }
        val catId = HashMap<Long, Long>()
        val addedHere = HashSet<Long>() // so "matched yours" counts only categories that were there before
        for (c in rows.categories.sortedBy { it.position }) {
            val k = "${c.type}:${CategoryIcons.nameKey(c.name)}"
            val found = catByName[k]
            if (found != null) {
                catId[c.key] = found
                if (found !in addedHere) categoriesMatched++
                continue
            }
            if (mode == ImportMode.MERGE && c.key !in neededKeys && c.key in usedInBackup) continue
            val position = (maxPos[c.type] ?: 0) + 1
            maxPos[c.type] = position
            val id = d.insertOrThrow("categories", null, ContentValues().apply {
                put("name", c.name); put("type", c.type); put("icon", c.icon); put("is_emoji", if (c.isEmoji) 1 else 0)
                put("color", c.color); put("position", position); put("created_at", now)
            })
            catId[c.key] = id
            catByName[k] = id
            addedHere += id
            categoriesAdded++
        }

        for (e in fresh) {
            val category = catId[e.categoryKey] ?: throw IllegalStateException("An entry points to a category that is missing.")
            d.insertOrThrow("entries", null, ContentValues().apply {
                put("amount", e.amount); put("currency", e.currency); put("category_id", category); put("epoch_day", e.epochDay)
                put("note", e.note); put("created_at", e.createdAt); put("updated_at", e.createdAt)
            })
            entriesAdded++
        }

        // People: reuse an existing person with the same name when the rows were merged by name.
        val existingPeople = HashMap<String, Long>()
        db.query("SELECT id, name FROM people") { it.getLong(0) to it.getString(1) }
            .forEach { (id, name) -> existingPeople[name.trim().lowercase()] = id }
        val personId = HashMap<String, Long>()
        for (p in rows.people) {
            val reuse = if (p.key.startsWith("name:")) existingPeople[p.name.lowercase()] else null
            if (reuse != null) {
                personId[p.key] = reuse
                continue
            }
            personId[p.key] = d.insertOrThrow("people", null, ContentValues().apply {
                put("name", p.name); put("phone", p.phone); put("created_at", p.createdAt)
            })
            peopleAdded++
        }

        fun loanKey(person: Long, amount: Long, createdAt: Long) = "$person:$amount:$createdAt"
        val existingLoans = db.query("SELECT person_id, amount, created_at FROM loan_entries") {
            loanKey(it.getLong(0), it.getLong(1), it.getLong(2))
        }.toHashSet()
        for (l in rows.loans) {
            val pid = personId.getValue(l.personKey)
            if (!existingLoans.add(loanKey(pid, l.amount, l.createdAt))) {
                duplicates++
                continue
            }
            d.insertOrThrow("loan_entries", null, ContentValues().apply {
                put("person_id", pid); put("dir", l.dir); put("amount", l.amount); put("currency", l.currency)
                put("epoch_day", l.epochDay); put("note", l.note); put("created_at", l.createdAt)
            })
            loansAdded++
        }

        val result = ImportResult(categoriesAdded, categoriesMatched, entriesAdded, peopleAdded, loansAdded, duplicates)
        val info = buildJsonObject {
            put("at", now); put("mode", mode.key)
            put("categoriesAdded", result.categoriesAdded); put("categoriesMatched", result.categoriesMatched)
            put("entriesAdded", result.entriesAdded); put("peopleAdded", result.peopleAdded)
            put("loansAdded", result.loansAdded); put("duplicatesSkipped", result.duplicatesSkipped)
        }
        d.execSQL("INSERT OR REPLACE INTO meta (key, value) VALUES ('last_import', ?)", arrayOf(info.toString()))
        result
    }
}
