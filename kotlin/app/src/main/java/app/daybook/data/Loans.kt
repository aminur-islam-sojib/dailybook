package app.daybook.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import app.daybook.lib.CategoryIcons
import app.daybook.lib.Money

/**
 * Lend & Borrow. Port of src/db/loans.ts. Every record is money that moved
 * between you and a person:
 *   GAVE: money left you (you lent, or you paid back what you borrowed)
 *   GOT:  money came to you (you borrowed, or they paid you back)
 * A person's balance is GAVE − GOT, per currency. Above zero they owe you;
 * below zero you owe them.
 */
data class LoanInput(
    val personId: Long,
    val dir: String,
    val amount: Long,
    val currency: String,
    val epochDay: Int,
    val note: String?,
    /** Which account the money left or came into. Null: unchanged (new records: Cash). */
    val accountId: Long? = null,
)

/** A problem the user can fix (shown as-is). */
class LoanError(message: String) : Exception(message)

data class CurrencyBalance(val currency: String, val balance: Long)

data class PersonRow(
    val person: Person,
    /** Non-zero balances only, biggest first. Empty = settled. */
    val balances: List<CurrencyBalance>,
    val records: Int,
    val lastDay: Int?,
) {
    val id get() = person.id
    val name get() = person.name
}

/** In plain words, from your side: lent, paid you back, borrowed, you paid back. */
enum class LoanKind { LENT, REPAID_TO_YOU, BORROWED, YOU_REPAID }

data class HistoryRow(
    val entry: LoanEntry,
    /** The person's balance in this currency just after this record. */
    val balanceAfter: Long,
    val kind: LoanKind,
)

/** A deleted person and all their records, kept for Undo. */
data class DeletedPerson(val person: Person, val records: List<LoanEntry>)

const val PERSON_NAME_MAX = 40

class Loans(private val db: DayBookDb) {

    /** Everyone, with their balances: people with money still open first (latest activity first), then settled people. */
    fun listPeople(): List<PersonRow> {
        val all = db.query("$SELECT_PERSON ORDER BY name", row = ::readPerson)
        val sums = db.query(
            "SELECT person_id, currency, $SIGNED FROM loan_entries GROUP BY person_id, currency",
        ) { Triple(it.getLong(0), it.getString(1), it.getLong(2)) }
        val activity = db.query(
            "SELECT person_id, count(*), max(epoch_day) FROM loan_entries GROUP BY person_id",
        ) { it.getLong(0) to (it.getInt(1) to it.getInt(2)) }.toMap()
        val rows = all.map { p ->
            val a = activity[p.id]
            PersonRow(
                p,
                sums.filter { it.first == p.id && it.third != 0L }
                    .map { CurrencyBalance(it.second, it.third) }
                    .sortedByDescending { Math.abs(it.balance) },
                a?.first ?: 0,
                a?.second,
            )
        }
        val open = rows.filter { it.balances.isNotEmpty() }
            .sortedWith(compareByDescending<PersonRow> { it.lastDay ?: 0 }.thenBy { it.id })
        return open + rows.filter { it.balances.isEmpty() }
    }

    /** What everyone owes you (toGet), and what you owe (toGive), in one currency. */
    fun owedTotals(currency: String): Pair<Long, Long> {
        val rows = db.query(
            "SELECT $SIGNED FROM loan_entries WHERE currency = ? GROUP BY person_id", arrayOf(currency),
        ) { it.getLong(0) }
        return rows.filter { it > 0 }.sum() to rows.filter { it < 0 }.sumOf { -it }
    }

    fun getPerson(id: Long): Person? = db.query("$SELECT_PERSON WHERE id = ?", arrayOf(id), ::readPerson).firstOrNull()

    /** One person's balance per currency (zero ones included, so a settled currency still shows). */
    fun personBalances(personId: Long): List<CurrencyBalance> = db.query(
        "SELECT currency, $SIGNED AS b FROM loan_entries WHERE person_id = ? GROUP BY currency ORDER BY abs(b) DESC",
        arrayOf(personId),
    ) { CurrencyBalance(it.getString(0), it.getLong(1)) }

    /** A person's records, newest first, each with the running balance after it. */
    fun personHistory(personId: Long): List<HistoryRow> {
        val rows = db.query(
            "$SELECT_LOAN WHERE person_id = ? ORDER BY epoch_day, created_at, id", arrayOf(personId), ::readLoan,
        )
        val running = HashMap<String, Long>()
        return rows.map { r ->
            val before = running[r.currency] ?: 0L
            val after = before + if (r.dir == LoanDir.GAVE) r.amount else -r.amount
            running[r.currency] = after
            HistoryRow(r, after, kindOf(r.dir, before))
        }.reversed()
    }

    /** Finds a person by name, ignoring case and outer spaces. */
    fun findPersonByName(name: String): Person? {
        val key = CategoryIcons.nameKey(name)
        return db.query(SELECT_PERSON, row = ::readPerson).firstOrNull { CategoryIcons.nameKey(it.name) == key }
    }

    private fun cleanPerson(name: String, phone: String?): Pair<String, String?> {
        val n = name.trim()
        if (n.isEmpty()) throw LoanError("Type a name.")
        if (n.length > PERSON_NAME_MAX) throw LoanError("Keep the name under $PERSON_NAME_MAX characters.")
        val ph = phone?.trim().orEmpty()
        return n to ph.ifEmpty { null }
    }

    /** Adds a person; names must be unique (ignoring case), so one person never splits into two. */
    fun createPerson(name: String, phone: String? = null, now: Long = System.currentTimeMillis()): Long {
        val (n, ph) = cleanPerson(name, phone)
        findPersonByName(n)?.let { throw LoanError("\"${it.name}\" is already in your list.") }
        return db.write { d ->
            d.insertOrThrow("people", null, ContentValues().apply { put("name", n); put("phone", ph); put("created_at", now) })
        }
    }

    fun updatePerson(id: Long, name: String, phone: String?) {
        getPerson(id) ?: throw LoanError("This person is no longer in your list.")
        val (n, ph) = cleanPerson(name, phone)
        val clash = findPersonByName(n)
        if (clash != null && clash.id != id) throw LoanError("\"${clash.name}\" is already in your list.")
        db.write { d -> d.update("people", ContentValues().apply { put("name", n); put("phone", ph) }, "id = ?", arrayOf(id.toString())) }
    }

    /** Deletes a person and all their records. Returns them, so Undo can put everything back. */
    fun deletePerson(id: Long): DeletedPerson? = db.write { d ->
        val person = getPerson(id) ?: return@write null
        val records = db.query("$SELECT_LOAN WHERE person_id = ? ORDER BY id", arrayOf(id), ::readLoan)
        d.delete("loan_entries", "person_id = ?", arrayOf(id.toString()))
        d.delete("people", "id = ?", arrayOf(id.toString()))
        DeletedPerson(person, records)
    }

    fun undeletePerson(saved: DeletedPerson) {
        db.write { d ->
            val p = saved.person
            d.insertWithOnConflict("people", null, ContentValues().apply {
                put("id", p.id); put("name", p.name); put("phone", p.phone); put("created_at", p.createdAt)
            }, SQLiteDatabase.CONFLICT_IGNORE)
            saved.records.forEach { insertKeepingId(d, it) }
        }
    }

    private fun clean(input: LoanInput): LoanInput {
        if (input.amount !in 1..Money.MAX_SAFE) throw LoanError("Type an amount more than zero.")
        if (getPerson(input.personId) == null) throw LoanError("Pick a person.")
        val note = input.note?.trim().orEmpty()
        return input.copy(note = note.ifEmpty { null })
    }

    private fun values(i: LoanInput) = ContentValues().apply {
        put("person_id", i.personId); put("dir", i.dir); put("amount", i.amount); put("currency", i.currency)
        put("epoch_day", i.epochDay); put("note", i.note)
        if (i.accountId != null) put("account_id", i.accountId)
    }

    fun addLoan(input: LoanInput, now: Long = System.currentTimeMillis()): Long {
        val i = clean(input)
        return db.write { d -> d.insertOrThrow("loan_entries", null, values(i).apply { put("created_at", now) }) }
    }

    fun getLoan(id: Long): LoanEntry? = db.query("$SELECT_LOAN WHERE id = ?", arrayOf(id), ::readLoan).firstOrNull()

    fun updateLoan(id: Long, input: LoanInput) {
        val i = clean(input)
        db.write { d -> d.update("loan_entries", values(i), "id = ?", arrayOf(id.toString())) }
    }

    /** Puts an edited record back to how it was (Undo after an edit). */
    fun revertLoan(row: LoanEntry) {
        db.write { d -> d.update("loan_entries", allValues(row), "id = ?", arrayOf(row.id.toString())) }
    }

    fun deleteLoan(id: Long): LoanEntry? = db.write { d ->
        val row = getLoan(id) ?: return@write null
        d.delete("loan_entries", "id = ?", arrayOf(id.toString()))
        row
    }

    fun restoreLoan(row: LoanEntry) {
        // Only if the person is still there (they may have been deleted meanwhile).
        if (getPerson(row.personId) != null) db.write { d -> insertKeepingId(d, row) }
    }

    /**
     * Settles one currency with a person: records the payment that brings the
     * balance to zero (they pay you, or you pay them). Returns the new record's
     * id, or null if there was nothing to settle.
     */
    fun settleUp(personId: Long, currency: String, epochDay: Int, now: Long = System.currentTimeMillis()): Long? {
        val balance = personBalances(personId).firstOrNull { it.currency == currency }?.balance ?: 0L
        if (balance == 0L) return null
        return addLoan(
            LoanInput(personId, if (balance > 0) LoanDir.GOT else LoanDir.GAVE, Math.abs(balance), currency, epochDay, "Settled up"),
            now,
        )
    }

    companion object {
        private const val SIGNED = "coalesce(sum(CASE WHEN dir = 'GAVE' THEN amount ELSE -amount END), 0)"
        private const val SELECT_PERSON = "SELECT id, name, phone, created_at FROM people"
        private const val SELECT_LOAN =
            "SELECT id, person_id, dir, amount, currency, account_id, epoch_day, note, created_at FROM loan_entries"

        /** Words for a record, from the balance just before it. */
        fun kindOf(dir: String, balanceBefore: Long): LoanKind =
            if (dir == LoanDir.GAVE) (if (balanceBefore < 0) LoanKind.YOU_REPAID else LoanKind.LENT)
            else (if (balanceBefore > 0) LoanKind.REPAID_TO_YOU else LoanKind.BORROWED)

        private fun readPerson(c: Cursor) = Person(c.getLong(0), c.getString(1), if (c.isNull(2)) null else c.getString(2), c.getLong(3))

        private fun readLoan(c: Cursor) = LoanEntry(
            c.getLong(0), c.getLong(1), c.getString(2), c.getLong(3), c.getString(4), c.getLong(5), c.getInt(6),
            if (c.isNull(7)) null else c.getString(7), c.getLong(8),
        )

        private fun allValues(r: LoanEntry) = ContentValues().apply {
            put("person_id", r.personId); put("dir", r.dir); put("amount", r.amount); put("currency", r.currency)
            put("account_id", r.accountId); put("epoch_day", r.epochDay); put("note", r.note); put("created_at", r.createdAt)
        }

        private fun insertKeepingId(d: SQLiteDatabase, r: LoanEntry) {
            d.insertWithOnConflict("loan_entries", null, allValues(r).apply { put("id", r.id) }, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }
}
