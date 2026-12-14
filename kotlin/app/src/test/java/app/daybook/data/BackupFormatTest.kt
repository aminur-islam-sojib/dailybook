package app.daybook.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDateTime

/**
 * Same cases as the React Native app's src/lib/backup.test.ts, on a made-up
 * backup (src/test/resources/small-backup.json). Never real data.
 */
class BackupFormatTest {
    private val text = javaClass.classLoader!!.getResource("small-backup.json")!!.readText()
    private val json: JsonObject get() = Json.parseToJsonElement(text) as JsonObject

    private fun ok(t: String): BackupFormat.Backup = when (val r = BackupFormat.parse(t)) {
        is BackupFormat.ParseResult.Ok -> r.backup
        is BackupFormat.ParseResult.Failed -> throw AssertionError(r.error)
    }

    private fun errorOf(o: JsonElement): String = when (val r = BackupFormat.parse(o.toString())) {
        is BackupFormat.ParseResult.Ok -> throw AssertionError("expected an error")
        is BackupFormat.ParseResult.Failed -> r.error
    }

    // Small helpers to change one value in the JSON tree.
    private fun JsonObject.with(key: String, v: JsonElement?): JsonObject =
        JsonObject(if (v == null) this - key else this + (key to v))

    private fun JsonObject.editRow(list: String, i: Int, key: String, v: JsonElement?): JsonObject {
        val rows = (this[list] as JsonArray).toMutableList()
        rows[i] = (rows[i] as JsonObject).with(key, v)
        return with(list, JsonArray(rows))
    }

    private fun JsonObject.mapRows(list: String, f: (JsonObject) -> JsonObject): JsonObject =
        with(list, JsonArray((this[list] as JsonArray).map { f(it as JsonObject) }))

    private fun n(v: Long) = JsonPrimitive(v)

    @Test fun writesBackExactlyWhatTheReactNativeAppWrote() {
        // Same text, character for character: either app reads the other's files.
        assertEquals(text, BackupFormat.serialize(ok(text)))
    }

    @Test fun readsTheRows() {
        val b = ok(text)
        assertEquals(1796870387810L, b.exportedAt)
        assertEquals(BackupFormat.Settings("USD", "light", 1.15), b.settings)
        assertEquals(2, b.data.accounts.size)
        assertEquals(Category(2, "Food", "EXPENSE", "🍔", true, "#FF5A1F", 2, 9, 2), b.data.categories[1])
        assertEquals(Transfer(5, 2, 1, 100000, "BDT", 20791, null, 12, 3, 3), b.data.transfers[0])
        assertEquals(-2500L, b.data.adjustments[0].amount)
        assertEquals("Dec — \"bonus\" ✈️ ৳", b.data.entries[1].note)
    }

    @Test fun rejectsFilesThatAreNotDayBookBackups() {
        for (t in listOf("not json", "[1,2]", """{"app":"Other"}""", "")) {
            assertTrue(t, BackupFormat.parse(t) is BackupFormat.ParseResult.Failed)
        }
    }

    @Test fun spotsACoinPieBackup() {
        val r = BackupFormat.parse("""{"app":"CoinPie","version":2,"categories":[],"entries":[]}""")
        assertEquals(true, (r as BackupFormat.ParseResult.Failed).coinPie)
    }

    @Test fun refusesANewerFormat() {
        assertTrue(errorOf(json.with("format", n(3))).contains("newer version"))
        assertTrue(errorOf(json.with("format", JsonPrimitive(1.5))).contains("newer version"))
    }

    @Test fun readsAFormat1FileIntoCash() {
        var old = json.with("format", n(1)).with("accounts", null).with("transfers", null).with("adjustments", null)
        old = old.mapRows("entries") { it.with("accountId", null) }.mapRows("loanEntries") { it.with("accountId", null) }
        val b = ok(old.toString())
        assertEquals(2, b.format)
        assertEquals(listOf(DayBookDb.CASH.copy(createdAt = 1796870387810)), b.data.accounts)
        assertTrue(b.data.entries.all { it.accountId == 1L })
        assertEquals(1L, b.data.loanEntries[0].accountId)
        assertEquals(emptyList<Transfer>(), b.data.transfers)
        assertEquals(emptyList<Adjustment>(), b.data.adjustments)
    }

    @Test fun checksAccountsTransfersAndCorrections() {
        val noCash = json.with("accounts", JsonArray((json["accounts"] as JsonArray).drop(1)))
        assertTrue(errorOf(noCash).contains("Cash"))
        assertTrue(errorOf(json.editRow("entries", 0, "accountId", n(9))).contains("account 9"))
        assertTrue(errorOf(json.editRow("transfers", 0, "toAccountId", n(2))).contains("to itself"))
        assertTrue(errorOf(json.editRow("transfers", 0, "feeEntryId", n(99))).contains("fee"))
        assertTrue(errorOf(json.editRow("adjustments", 0, "amount", n(0))).contains("zero"))
        val accounts = json["accounts"] as JsonArray
        val twoBkash = json.with("accounts", JsonArray(accounts + (accounts[1] as JsonObject).with("id", n(3))))
        assertTrue(errorOf(twoBkash).contains("both called \"bKash\""))
        assertTrue(errorOf(json.with("accounts", null)).contains("no accounts list"))
    }

    @Test fun namesTheBrokenRow() {
        assertEquals(
            "This backup is damaged and can't be restored. Entry 2: amount is not a whole number.",
            errorOf(json.editRow("entries", 1, "amount", JsonPrimitive("9"))),
        )
        assertTrue(errorOf(json.editRow("entries", 1, "amount", JsonPrimitive(1.5))).contains("Entry 2: amount"))
        assertTrue(errorOf(json.editRow("entries", 1, "amount", JsonPrimitive(-5))).contains("zero or below"))
        assertTrue(errorOf(json.editRow("entries", 1, "epochDay", n(100001))).contains("out of range"))
        assertTrue(errorOf(json.editRow("entries", 1, "currency", JsonPrimitive("TOOLONGCODE"))).contains("currency is missing"))
        assertTrue(errorOf(json.editRow("categories", 0, "isEmoji", n(1))).contains("true or false"))
        assertTrue(errorOf(json.editRow("accounts", 1, "kind", JsonPrimitive("WALLET"))).contains("CASH or MOBILE or BANK or OTHER"))
    }

    @Test fun acceptsWholeNumbersWrittenAsFloats() {
        // JavaScript reads 500.0 and 5e2 as 500.
        val t = text.replace("\"amount\":500,", "\"amount\":5e2,")
        assertEquals(500L, ok(t).data.entries[0].amount)
    }

    @Test fun catchesDuplicateIdsMissingLinksAndClashingNames() {
        assertTrue(errorOf(json.editRow("entries", 1, "id", n(10))).contains("used twice"))
        assertTrue(errorOf(json.editRow("entries", 0, "categoryId", n(99))).contains("category 99"))
        assertTrue(errorOf(json.editRow("loanEntries", 0, "personId", n(99))).contains("person 99"))
        assertTrue(errorOf(json.editRow("categories", 1, "archivedAt", JsonNull)).contains("both called \"Food\""))
        assertTrue(errorOf(json.editRow("people", 0, "id", n(0))).contains("id should be above 0"))
    }

    @Test fun keepsTheDataWhenSettingsAreOdd() {
        val odd = Json.parseToJsonElement("""{"mainCurrency":5,"themeMode":"pink","textScale":3}""")
        assertEquals(BackupFormat.Settings(), ok(json.with("settings", odd).toString()).settings)
        assertEquals(BackupFormat.Settings(), ok(json.with("settings", null).toString()).settings)
        val one = Json.parseToJsonElement("""{"textScale":1}""")
        assertEquals(1.0, ok(json.with("settings", one).toString()).settings.textScale)
    }

    @Test fun summarizes() {
        assertEquals(
            BackupFormat.Summary(
                entries = 3, accounts = 2, transfers = 1, categories = 2, people = 1, loans = 1,
                firstDay = 20790, lastDay = 20799, currencies = listOf("BDT", "USD"),
            ),
            BackupFormat.summarize(ok(text).data),
        )
    }

    @Test fun namesFilesByLocalDateAndTime() {
        assertEquals("daybook-backup-2026-12-10-0905.json", BackupFormat.fileName(LocalDateTime.of(2026, 12, 10, 9, 5)))
    }

    @Test fun textScaleOneIsWrittenAsOne() {
        val b = ok(text)
        val out = BackupFormat.serialize(b.copy(settings = b.settings.copy(textScale = 1.0)))
        assertTrue(out.contains("\"textScale\":1}"))
        if (out.contains("1.0")) fail(out)
    }

    @Test fun labelsAndroidFolders() {
        assertEquals("Download/Daybook", BackupFormat.folderLabel("content://com.android.externalstorage.documents/tree/primary%3ADownload%2FDaybook"))
        assertEquals("Phone storage", BackupFormat.folderLabel("content://com.android.externalstorage.documents/tree/primary%3A"))
        assertEquals("Backups", BackupFormat.folderLabel("content://com.android.externalstorage.documents/tree/1A2B-3C4D%3ABackups"))
        assertEquals("the folder you picked", BackupFormat.folderLabel("file:///x"))
        assertEquals("Download", BackupFormat.folderLabel("content://com.android.externalstorage.documents/tree/primary%3ADownload/document/primary%3ADownload%2Fa.json"))
    }
}
