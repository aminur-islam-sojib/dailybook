package app.daybook.data

import app.daybook.lib.Money
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDateTime

/**
 * DayBook's own backup file: every row of every table, with ids, so a
 * restore gives back exactly the same data. Plain JSON, one file. Same
 * format as the React Native app (src/lib/backup.ts): either app reads the
 * other's backups.
 */
object BackupFormat {
    /** 1: categories, entries, people, loans. 2 (Dec 2026): + accounts, transfers, adjustments. */
    const val FORMAT = 2

    val TEXT_SCALES = listOf(0.9, 1.0, 1.15, 1.3)
    val THEME_MODES = listOf("system", "light", "dark")

    private const val CURRENCY_MAX = 8
    private const val DAY_MIN = -100_000 // epoch days: about 1696 to 2243
    private const val DAY_MAX = 100_000

    data class Settings(val mainCurrency: String? = null, val themeMode: String? = null, val textScale: Double? = null)

    data class Backup(
        val format: Int,
        /** ms since epoch */
        val exportedAt: Long,
        val settings: Settings,
        val data: BackupData,
    )

    sealed interface ParseResult {
        data class Ok(val backup: Backup) : ParseResult
        /** coinPie: the file is a CoinPie backup, which has its own import screen. */
        data class Failed(val error: String, val coinPie: Boolean = false) : ParseResult
    }

    data class Summary(
        val entries: Int,
        /** Active accounts. */
        val accounts: Int,
        val transfers: Int,
        val categories: Int,
        val people: Int,
        val loans: Int,
        val firstDay: Int?,
        val lastDay: Int?,
        val currencies: List<String>,
    )

    fun summarize(b: BackupData): Summary {
        var first: Int? = null
        var last: Int? = null
        val currencies = sortedSetOf<String>()
        fun see(day: Int, currency: String) {
            if (first == null || day < first!!) first = day
            if (last == null || day > last!!) last = day
            currencies += currency
        }
        b.entries.forEach { see(it.epochDay, it.currency) }
        b.loanEntries.forEach { see(it.epochDay, it.currency) }
        b.transfers.forEach { see(it.epochDay, it.currency) }
        b.adjustments.forEach { see(it.epochDay, it.currency) }
        return Summary(
            entries = b.entries.size,
            accounts = b.accounts.count { it.archivedAt == null },
            transfers = b.transfers.size,
            categories = b.categories.count { it.archivedAt == null },
            people = b.people.size,
            loans = b.loanEntries.size,
            firstDay = first,
            lastDay = last,
            currencies = currencies.toList(),
        )
    }

    /** "daybook-backup-2026-12-10-1542.json", in local time. */
    fun fileName(at: LocalDateTime): String {
        fun p(n: Int) = n.toString().padStart(2, '0')
        return "daybook-backup-${at.year}-${p(at.monthValue)}-${p(at.dayOfMonth)}-${p(at.hour)}${p(at.minute)}.json"
    }

    /** A folder the person picked (a content:// tree uri), as they'd name it: "Download", "Documents/Money". */
    fun folderLabel(uri: String): String {
        val tree = uri.split("/tree/").getOrNull(1) ?: return "the folder you picked"
        val raw = tree.split("/document/")[0]
        val path = try {
            java.net.URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8")
        } catch (_: Exception) {
            return "the folder you picked"
        }
        val colon = path.indexOf(':')
        val volume = if (colon >= 0) path.substring(0, colon) else ""
        val rest = if (colon >= 0) path.substring(colon + 1) else path
        if (rest.isNotEmpty()) return rest
        return if (volume == "primary" || volume == "") "Phone storage" else volume
    }

    // ---- Writing ----

    fun serialize(b: Backup): String = toJson(b).toString()

    fun toJson(b: Backup): JsonObject = buildJsonObject {
        put("app", "Daybook")
        put("format", FORMAT)
        put("exportedAt", b.exportedAt)
        put("settings", buildJsonObject {
            b.settings.mainCurrency?.let { put("mainCurrency", it) }
            b.settings.themeMode?.let { put("themeMode", it) }
            b.settings.textScale?.let { put("textScale", jsNumber(it)) }
        })
        val d = b.data
        put("accounts", buildJsonArray {
            d.accounts.forEach { a ->
                add(buildJsonObject {
                    put("id", a.id); put("name", a.name); put("kind", a.kind); put("icon", a.icon)
                    put("color", a.color); put("position", a.position); put("archivedAt", a.archivedAt); put("createdAt", a.createdAt)
                })
            }
        })
        put("categories", buildJsonArray {
            d.categories.forEach { c ->
                add(buildJsonObject {
                    put("id", c.id); put("name", c.name); put("type", c.type); put("icon", c.icon); put("isEmoji", c.isEmoji)
                    put("color", c.color); put("position", c.position); put("archivedAt", c.archivedAt); put("createdAt", c.createdAt)
                })
            }
        })
        put("entries", buildJsonArray {
            d.entries.forEach { e ->
                add(buildJsonObject {
                    put("id", e.id); put("amount", e.amount); put("currency", e.currency); put("categoryId", e.categoryId)
                    put("accountId", e.accountId); put("epochDay", e.epochDay); put("note", e.note)
                    put("createdAt", e.createdAt); put("updatedAt", e.updatedAt)
                })
            }
        })
        put("people", buildJsonArray {
            d.people.forEach { p ->
                add(buildJsonObject { put("id", p.id); put("name", p.name); put("phone", p.phone); put("createdAt", p.createdAt) })
            }
        })
        put("loanEntries", buildJsonArray {
            d.loanEntries.forEach { l ->
                add(buildJsonObject {
                    put("id", l.id); put("personId", l.personId); put("dir", l.dir); put("amount", l.amount)
                    put("currency", l.currency); put("accountId", l.accountId); put("epochDay", l.epochDay)
                    put("note", l.note); put("createdAt", l.createdAt)
                })
            }
        })
        put("transfers", buildJsonArray {
            d.transfers.forEach { t ->
                add(buildJsonObject {
                    put("id", t.id); put("fromAccountId", t.fromAccountId); put("toAccountId", t.toAccountId)
                    put("amount", t.amount); put("currency", t.currency); put("epochDay", t.epochDay); put("note", t.note)
                    put("feeEntryId", t.feeEntryId); put("createdAt", t.createdAt); put("updatedAt", t.updatedAt)
                })
            }
        })
        put("adjustments", buildJsonArray {
            d.adjustments.forEach { a ->
                add(buildJsonObject {
                    put("id", a.id); put("accountId", a.accountId); put("amount", a.amount); put("currency", a.currency)
                    put("epochDay", a.epochDay); put("note", a.note); put("createdAt", a.createdAt)
                })
            }
        })
    }

    /** 1.0 is written "1", as JavaScript does. */
    private fun jsNumber(v: Double): JsonPrimitive =
        if (v == Math.floor(v) && Math.abs(v) < 1e15) JsonPrimitive(v.toLong()) else JsonPrimitive(v)

    // ---- Reading ----

    private class Invalid(message: String) : Exception(message)

    /** What JavaScript's JSON.parse + typeof would say a value is, for the checks below. */
    private class Field(private val where: String) {
        private fun fail(key: String, what: String): Nothing = throw Invalid("$where: $key $what.")

        fun int(o: JsonObject, key: String): Long = safeInt(o[key]) ?: fail(key, "is not a whole number")

        fun optInt(o: JsonObject, key: String): Long? {
            val v = o[key]
            if (v == null || v is JsonNull) return null
            return safeInt(v) ?: fail(key, "is not a whole number")
        }

        fun str(o: JsonObject, key: String, max: Int = 500): String {
            val v = string(o[key])
            if (v == null || v.isEmpty() || v.length > max) fail(key, "is missing")
            return v
        }

        fun optStr(o: JsonObject, key: String, max: Int = 5000): String? {
            val v = o[key]
            if (v == null || v is JsonNull) return null
            val s = string(v)
            if (s == null || s.length > max) fail(key, "is not text")
            return s
        }

        fun oneOf(o: JsonObject, key: String, options: List<String>): String {
            val v = string(o[key])
            if (v == null || v !in options) fail(key, "should be ${options.joinToString(" or ")}")
            return v
        }

        fun bool(o: JsonObject, key: String): Boolean {
            val v = o[key]
            if (v !is JsonPrimitive || v.isString) fail(key, "should be true or false")
            return when (v.content) {
                "true" -> true
                "false" -> false
                else -> fail(key, "should be true or false")
            }
        }
    }

    private fun string(v: JsonElement?): String? = if (v is JsonPrimitive && v.isString) v.content else null

    /** A JSON number that is a whole number JavaScript holds exactly (Number.isSafeInteger). */
    internal fun safeInt(v: JsonElement?): Long? {
        val d = number(v) ?: return null
        val asLong = (v as JsonPrimitive).content.toLongOrNull()
        if (asLong != null) return if (Math.abs(asLong) <= Money.MAX_SAFE) asLong else null
        if (d != Math.floor(d) || Math.abs(d) > Money.MAX_SAFE.toDouble()) return null
        return d.toLong()
    }

    /** typeof v === 'number' (and finite: JSON has no NaN or Infinity). */
    private fun number(v: JsonElement?): Double? {
        if (v !is JsonPrimitive || v.isString || v is JsonNull) return null
        if (v.content == "true" || v.content == "false") return null
        return v.content.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    private fun <T> rows(
        root: JsonObject,
        key: String,
        label: String,
        missing: List<T>? = null,
        read: (JsonObject, Field) -> T,
        id: (T) -> Long,
    ): List<T> {
        val list = root[key]
        if (list == null && missing != null) return missing
        if (list !is JsonArray) throw Invalid("The file has no $key list.")
        val ids = HashSet<Long>()
        return list.mapIndexed { i, raw ->
            val where = "$label ${i + 1}"
            if (raw !is JsonObject) throw Invalid("$where is not a record.")
            val row = read(raw, Field(where))
            val rowId = id(row)
            if (rowId <= 0) throw Invalid("$where: id should be above 0.")
            if (!ids.add(rowId)) throw Invalid("$where: id $rowId is used twice.")
            row
        }
    }

    private fun day(f: Field, o: JsonObject): Int {
        val d = f.int(o, "epochDay")
        if (d < DAY_MIN || d > DAY_MAX) throw Invalid("A date is out of range.")
        return d.toInt()
    }

    private fun amount(f: Field, o: JsonObject): Long {
        val a = f.int(o, "amount")
        if (a <= 0) throw Invalid("An amount is zero or below.")
        return a
    }

    /** Format 1 had no accounts: every row belongs to Cash. */
    private fun accountOf(f: Field, o: JsonObject, format: Int): Long =
        if (format < 2) DayBookDb.CASH_ACCOUNT_ID else f.int(o, "accountId")

    private val json = Json

    /** Checks every row, so a restore never stops half way on bad data. */
    fun parse(text: String): ParseResult {
        val root = try {
            json.parseToJsonElement(text)
        } catch (_: Exception) {
            return ParseResult.Failed("This file isn't a DayBook backup (it isn't JSON).")
        }
        if (root !is JsonObject) return ParseResult.Failed("This file isn't a DayBook backup.")
        if (string(root["app"]) != "Daybook") {
            if (CoinPie.parse(text) is CoinPie.ParseResult.Ok) {
                return ParseResult.Failed("This is a CoinPie backup. Use Import CoinPie backup to bring it in.", coinPie = true)
            }
            return ParseResult.Failed("This file isn't a DayBook backup.")
        }
        val formatNumber = number(root["format"])
        if (formatNumber == null || formatNumber != Math.floor(formatNumber) || formatNumber < 1 || formatNumber > FORMAT) {
            return ParseResult.Failed("This backup was made by a newer version of DayBook. Update the app, then try again.")
        }
        val format = formatNumber.toInt()
        val exportedAt = number(root["exportedAt"])?.toLong() ?: 0L

        return try {
            val accounts = rows(
                root, "accounts", "Account",
                missing = if (format < 2) listOf(DayBookDb.CASH.copy(createdAt = exportedAt)) else null,
                read = { r, f ->
                    Account(
                        id = f.int(r, "id"),
                        name = f.str(r, "name", 200),
                        kind = f.oneOf(r, "kind", AccountKind.all),
                        icon = f.str(r, "icon", 100),
                        color = f.str(r, "color", 20),
                        position = f.int(r, "position"),
                        archivedAt = f.optInt(r, "archivedAt"),
                        createdAt = f.int(r, "createdAt"),
                    )
                },
                id = { it.id },
            )
            val categories = rows(root, "categories", "Category", read = { r, f ->
                Category(
                    id = f.int(r, "id"),
                    name = f.str(r, "name", 200),
                    type = f.oneOf(r, "type", CategoryType.all),
                    icon = f.str(r, "icon", 100),
                    isEmoji = f.bool(r, "isEmoji"),
                    color = f.str(r, "color", 20),
                    position = f.int(r, "position"),
                    archivedAt = f.optInt(r, "archivedAt"),
                    createdAt = f.int(r, "createdAt"),
                )
            }, id = { it.id })
            val entries = rows(root, "entries", "Entry", read = { r, f ->
                Entry(
                    id = f.int(r, "id"),
                    amount = amount(f, r),
                    currency = f.str(r, "currency", CURRENCY_MAX),
                    categoryId = f.int(r, "categoryId"),
                    accountId = accountOf(f, r, format),
                    epochDay = day(f, r),
                    note = f.optStr(r, "note"),
                    createdAt = f.int(r, "createdAt"),
                    updatedAt = f.int(r, "updatedAt"),
                )
            }, id = { it.id })
            val people = rows(root, "people", "Person", read = { r, f ->
                Person(
                    id = f.int(r, "id"),
                    name = f.str(r, "name", 200),
                    phone = f.optStr(r, "phone", 100),
                    createdAt = f.int(r, "createdAt"),
                )
            }, id = { it.id })
            val loanEntries = rows(root, "loanEntries", "Loan record", read = { r, f ->
                LoanEntry(
                    id = f.int(r, "id"),
                    personId = f.int(r, "personId"),
                    dir = f.oneOf(r, "dir", LoanDir.all),
                    amount = amount(f, r),
                    currency = f.str(r, "currency", CURRENCY_MAX),
                    accountId = accountOf(f, r, format),
                    epochDay = day(f, r),
                    note = f.optStr(r, "note"),
                    createdAt = f.int(r, "createdAt"),
                )
            }, id = { it.id })
            val transfers = rows(
                root, "transfers", "Transfer",
                missing = if (format < 2) emptyList() else null,
                read = { r, f ->
                    Transfer(
                        id = f.int(r, "id"),
                        fromAccountId = f.int(r, "fromAccountId"),
                        toAccountId = f.int(r, "toAccountId"),
                        amount = amount(f, r),
                        currency = f.str(r, "currency", CURRENCY_MAX),
                        epochDay = day(f, r),
                        note = f.optStr(r, "note"),
                        feeEntryId = f.optInt(r, "feeEntryId"),
                        createdAt = f.int(r, "createdAt"),
                        updatedAt = f.int(r, "updatedAt"),
                    )
                },
                id = { it.id },
            )
            val adjustments = rows(
                root, "adjustments", "Balance correction",
                missing = if (format < 2) emptyList() else null,
                read = { r, f ->
                    val a = f.int(r, "amount")
                    if (a == 0L) throw Invalid("A balance correction is zero.")
                    Adjustment(
                        id = f.int(r, "id"),
                        accountId = f.int(r, "accountId"),
                        amount = a,
                        currency = f.str(r, "currency", CURRENCY_MAX),
                        epochDay = day(f, r),
                        note = f.optStr(r, "note"),
                        createdAt = f.int(r, "createdAt"),
                    )
                },
                id = { it.id },
            )

            // References and the one-active-name rules, checked here so the
            // database never rejects a restore half way.
            val accountIds = accounts.map { it.id }.toSet()
            if (DayBookDb.CASH_ACCOUNT_ID !in accountIds) throw Invalid("Account 1 (Cash) is missing.")
            val noAccount = (entries.map { it.accountId } + loanEntries.map { it.accountId } + adjustments.map { it.accountId })
                .firstOrNull { it !in accountIds }
            if (noAccount != null) throw Invalid("A record points to account $noAccount, which isn't in the file.")
            val entryIds = entries.map { it.id }.toSet()
            val feeEntries = HashSet<Long>()
            for (t in transfers) {
                if (t.fromAccountId !in accountIds || t.toAccountId !in accountIds) {
                    throw Invalid("A transfer points to an account that isn't in the file.")
                }
                if (t.fromAccountId == t.toAccountId) throw Invalid("A transfer goes from an account to itself.")
                val fee = t.feeEntryId
                if (fee != null) {
                    if (fee !in entryIds || !feeEntries.add(fee)) throw Invalid("A transfer fee points to a wrong entry.")
                }
            }
            val activeAccounts = HashSet<String>()
            for (a in accounts) {
                if (a.archivedAt != null) continue
                if (!activeAccounts.add(a.name)) throw Invalid("Two accounts are both called \"${a.name}\".")
            }
            val catIds = categories.map { it.id }.toSet()
            entries.firstOrNull { it.categoryId !in catIds }?.let {
                throw Invalid("An entry points to category ${it.categoryId}, which isn't in the file.")
            }
            val personIds = people.map { it.id }.toSet()
            loanEntries.firstOrNull { it.personId !in personIds }?.let {
                throw Invalid("A loan record points to person ${it.personId}, who isn't in the file.")
            }
            val active = HashSet<String>()
            for (c in categories) {
                if (c.archivedAt != null) continue
                if (!active.add("${c.type}:${c.name}")) throw Invalid("Two categories are both called \"${c.name}\".")
            }

            ParseResult.Ok(
                Backup(
                    format = FORMAT,
                    exportedAt = exportedAt,
                    settings = readSettings(root["settings"]),
                    data = BackupData(accounts, categories, entries, people, loanEntries, transfers, adjustments),
                ),
            )
        } catch (e: Invalid) {
            ParseResult.Failed("This backup is damaged and can't be restored. ${e.message}")
        }
    }

    /** Unknown or odd settings are dropped, not fatal: the data matters more. */
    private fun readSettings(raw: JsonElement?): Settings {
        if (raw !is JsonObject) return Settings()
        val currency = string(raw["mainCurrency"])?.takeIf { it.isNotEmpty() && it.length <= CURRENCY_MAX }
        val theme = string(raw["themeMode"])?.takeIf { it in THEME_MODES }
        val scale = number(raw["textScale"])?.takeIf { it in TEXT_SCALES }
        return Settings(currency, theme, scale)
    }
}
