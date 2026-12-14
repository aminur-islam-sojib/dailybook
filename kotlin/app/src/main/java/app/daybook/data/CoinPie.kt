package app.daybook.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Reads backups exported by the CoinPie app (format version 2) and turns
 * them into rows for our database. Pure functions: no database access here.
 * [CoinPieImport] does the writing. Port of src/lib/coinpie.ts.
 */
object CoinPie {

    data class Category(val id: Long, val name: String, val type: String, val icon: String, val emoji: Boolean, val color: Long, val position: Long)
    data class Entry(val amount: Long, val categoryId: Long, val epochDay: Int, val createdAt: Long, val note: String?)
    data class Person(val id: Long, val name: String, val phone: String?, val createdAt: Long)
    data class Loan(val personId: Long, val dir: String, val amount: Long, val epochDay: Int, val createdAt: Long, val note: String?)

    data class Backup(
        val exportedAt: Long,
        val categories: List<Category>,
        val entries: List<Entry>,
        val people: List<Person>,
        val loanEntries: List<Loan>,
    )

    sealed interface ParseResult {
        data class Ok(val backup: Backup) : ParseResult
        data class Failed(val error: String) : ParseResult
    }

    private class Bad(message: String) : Exception(message)

    private fun str(v: JsonElement?): String? = if (v is JsonPrimitive && v.isString) v.content else null
    private fun int(v: JsonElement?): Long? = BackupFormat.safeInt(v)

    /** Optional text that the app trims later; anything that isn't text counts as none. */
    private fun optText(v: JsonElement?): String? = str(v)

    /** JavaScript truthiness, for CoinPie's unchecked `emoji` flag. */
    private fun truthy(v: JsonElement?): Boolean = when {
        v == null || v is JsonNull -> false
        v is JsonPrimitive && v.isString -> v.content.isNotEmpty()
        v is JsonPrimitive -> v.content != "false" && v.content.toDoubleOrNull().let { it == null || (it != 0.0 && !it.isNaN()) }
        else -> true
    }

    /** What JavaScript's String(x) prints for a version number. */
    private fun jsString(v: JsonElement?): String = when (v) {
        null -> "undefined"
        is JsonNull -> "null"
        is JsonPrimitive -> v.content
        is JsonArray -> v.joinToString(",") { if (it is JsonPrimitive && it !is JsonNull) it.content else "" }
        is JsonObject -> "[object Object]"
    }

    /** Checks the file. Every problem gives a message a person can act on. */
    fun parse(text: String): ParseResult {
        val data = try {
            Json.parseToJsonElement(text)
        } catch (_: Exception) {
            return ParseResult.Failed("This file isn't a backup (it isn't valid JSON).")
        }
        if (data !is JsonObject || str(data["app"]) != "CoinPie") {
            return ParseResult.Failed("This file isn't a CoinPie backup.")
        }
        if (int(data["version"]) != 2L) {
            return ParseResult.Failed("This CoinPie backup uses format version ${jsString(data["version"])}. Only version 2 is supported.")
        }
        val categories = data["categories"]
        val entries = data["entries"]
        val people = data["people"] ?: JsonArray(emptyList())
        val loanEntries = data["loanEntries"] ?: JsonArray(emptyList())
        if (categories !is JsonArray || entries !is JsonArray || people !is JsonArray || loanEntries !is JsonArray) {
            return ParseResult.Failed("The backup is missing its categories or entries.")
        }
        return try {
            val cats = categories.map { c ->
                if (c !is JsonObject) throw Bad("A category in the backup is damaged.")
                val id = int(c["id"])
                val name = str(c["name"])
                val type = str(c["type"])
                val icon = str(c["icon"])
                val color = int(c["color"])
                if (id == null || name == null || (type != "EXPENSE" && type != "INCOME") || icon == null || color == null) {
                    throw Bad("A category in the backup is damaged.")
                }
                Category(id, name, type, icon, truthy(c["emoji"]), color, int(c["position"]) ?: 0)
            }
            val categoryIds = cats.mapTo(HashSet()) { it.id }
            val ents = entries.map { e ->
                if (e !is JsonObject) throw Bad("An entry in the backup is damaged.")
                val amount = int(e["amount"])
                val categoryId = int(e["categoryId"])
                val day = int(e["epochDay"])
                val createdAt = int(e["createdAt"])
                if (amount == null || categoryId == null || day == null || createdAt == null) throw Bad("An entry in the backup is damaged.")
                if (amount <= 0) throw Bad("An entry in the backup has an amount of zero or less.")
                if (categoryId !in categoryIds) throw Bad("An entry in the backup points to a category that is missing.")
                Entry(amount, categoryId, day.toInt(), createdAt, optText(e["note"]))
            }
            val ppl = people.map { p ->
                if (p !is JsonObject) throw Bad("A person in the backup is damaged.")
                val id = int(p["id"])
                val name = str(p["name"])
                if (id == null || name == null) throw Bad("A person in the backup is damaged.")
                Person(id, name, optText(p["phone"]), int(p["createdAt"]) ?: 0)
            }
            val personIds = ppl.mapTo(HashSet()) { it.id }
            val loans = loanEntries.map { l ->
                if (l !is JsonObject) throw Bad("A loan record in the backup is damaged.")
                val personId = int(l["personId"])
                val dir = str(l["dir"])
                val amount = int(l["amount"])
                val day = int(l["epochDay"])
                if (personId == null || (dir != "GAVE" && dir != "GOT") || amount == null || day == null) {
                    throw Bad("A loan record in the backup is damaged.")
                }
                if (personId !in personIds) throw Bad("A loan record in the backup points to a person who is missing.")
                Loan(personId, dir, amount, day.toInt(), int(l["createdAt"]) ?: 0, optText(l["note"]))
            }
            ParseResult.Ok(Backup(int(data["exportedAt"]) ?: 0, cats, ents, ppl, loans))
        } catch (e: Bad) {
            ParseResult.Failed(e.message ?: "The backup is damaged.")
        }
    }

    /** CoinPie icon keys → our icon names. */
    val ICONS = mapOf(
        "restaurant" to "silverware-fork-knife",
        "bus" to "bus",
        "home" to "home",
        "receipt" to "receipt",
        "bag" to "shopping",
        "hospital" to "medical-bag",
        "wifi" to "wifi",
        "family" to "account-group",
        "movie" to "movie-open",
        "school" to "school",
        "payments" to "cash",
        "store" to "storefront",
        "laptop" to "laptop",
        "gift" to "gift",
        "savings" to "piggy-bank",
        "grocery" to "cart",
        "money" to "cash-multiple",
    )
    const val FALLBACK_ICON = "tag"

    /** Android ARGB integer → "#RRGGBB". */
    fun argbToHex(argb: Long): String = "#" + (argb and 0xffffff).toString(16).padStart(6, '0').uppercase()

    private fun nameKey(name: String) = name.trim().lowercase()

    /** Categories CoinPie used for lending, which Lend & Borrow replaces. */
    fun isLoanCategory(c: Category) = c.type == CategoryType.EXPENSE && nameKey(c.name) == "loan"

    data class DuplicateName(val name: String, val count: Int)

    data class Summary(
        val entries: Int,
        val categories: Int,
        val people: Int,
        val loans: Int,
        val firstDay: Int?,
        val lastDay: Int?,
        val incomeTotal: Long,
        val expenseTotal: Long,
        /** Names that appear on more than one person. */
        val duplicatePeople: List<DuplicateName>,
        /** Entries filed under a "Loan" expense category: count and total. */
        val loanCategoryCount: Int,
        val loanCategoryTotal: Long,
    )

    fun summarize(b: Backup): Summary {
        val byId = b.categories.associateBy { it.id }
        var income = 0L
        var expense = 0L
        var first: Int? = null
        var last: Int? = null
        var loanCount = 0
        var loanTotal = 0L
        for (e in b.entries) {
            val c = byId[e.categoryId]
            if (c?.type == CategoryType.INCOME) income += e.amount else expense += e.amount
            if (c != null && isLoanCategory(c)) {
                loanCount++
                loanTotal += e.amount
            }
            first = if (first == null) e.epochDay else minOf(first, e.epochDay)
            last = if (last == null) e.epochDay else maxOf(last, e.epochDay)
        }
        val names = LinkedHashMap<String, DuplicateName>()
        for (p in b.people) {
            val k = nameKey(p.name)
            val cur = names[k]
            names[k] = if (cur != null) cur.copy(count = cur.count + 1) else DuplicateName(p.name.trim(), 1)
        }
        return Summary(
            entries = b.entries.size,
            categories = b.categories.size,
            people = b.people.size,
            loans = b.loanEntries.size,
            firstDay = first,
            lastDay = last,
            incomeTotal = income,
            expenseTotal = expense,
            duplicatePeople = names.values.filter { it.count > 1 },
            loanCategoryCount = loanCount,
            loanCategoryTotal = loanTotal,
        )
    }

    data class Options(
        /** Merge people whose names match (ignoring case and spaces). */
        val mergeSameNamePeople: Boolean,
        /** Keep entries in a "Loan" expense category as expenses (otherwise leave them out). */
        val keepLoanCategoryEntries: Boolean,
        /** CoinPie has no currencies; everything comes in as this one. */
        val currency: String,
    )

    /** Rows ready to insert. `key` fields link rows before database ids exist. */
    data class Rows(
        val categories: List<CategoryRow>,
        val entries: List<EntryRow>,
        val people: List<PersonRow>,
        val loans: List<LoanRow>,
    )
    data class CategoryRow(val key: Long, val name: String, val type: String, val icon: String, val isEmoji: Boolean, val color: String, val position: Long)
    data class EntryRow(val categoryKey: Long, val amount: Long, val currency: String, val epochDay: Int, val note: String?, val createdAt: Long)
    data class PersonRow(val key: String, val name: String, val phone: String?, val createdAt: Long)
    data class LoanRow(val personKey: String, val dir: String, val amount: Long, val currency: String, val epochDay: Int, val note: String?, val createdAt: Long)

    private fun clean(s: String?): String? = s?.trim()?.takeIf { it.isNotEmpty() }

    fun buildRows(b: Backup, opts: Options): Rows {
        val dropped = if (opts.keepLoanCategoryEntries) emptySet() else b.categories.filter(::isLoanCategory).mapTo(HashSet()) { it.id }

        val categories = b.categories.filter { it.id !in dropped }.map { c ->
            CategoryRow(
                key = c.id,
                name = c.name.trim(),
                type = c.type,
                icon = if (c.emoji) c.icon else ICONS[c.icon] ?: FALLBACK_ICON,
                isEmoji = c.emoji,
                color = argbToHex(c.color),
                position = c.position,
            )
        }
        val entries = b.entries.filter { it.categoryId !in dropped }.map { e ->
            EntryRow(e.categoryId, e.amount, opts.currency, e.epochDay, clean(e.note), e.createdAt)
        }

        // People: one key per person, or one per name when merging.
        val personKey = HashMap<Long, String>()
        val people = ArrayList<PersonRow>()
        val seen = HashSet<String>()
        for (p in b.people.sortedBy { it.createdAt }) {
            val key = if (opts.mergeSameNamePeople) "name:${nameKey(p.name)}" else "id:${p.id}"
            personKey[p.id] = key
            if (!seen.add(key)) continue
            people += PersonRow(key, p.name.trim(), clean(p.phone), p.createdAt)
        }
        val loans = b.loanEntries.map { l ->
            LoanRow(personKey.getValue(l.personId), l.dir, l.amount, opts.currency, l.epochDay, clean(l.note), l.createdAt)
        }
        return Rows(categories, entries, people, loans)
    }
}
