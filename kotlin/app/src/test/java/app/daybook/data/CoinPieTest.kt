package app.daybook.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Same cases as src/lib/coinpie.test.ts, with made-up names. */
class CoinPieTest {
    private fun bad(text: String): String = when (val r = CoinPie.parse(text)) {
        is CoinPie.ParseResult.Ok -> "ok"
        is CoinPie.ParseResult.Failed -> r.error
    }

    @Test fun acceptsAValidBackup() {
        assertTrue(CoinPie.parse(CoinPieSample.TEXT) is CoinPie.ParseResult.Ok)
    }

    @Test fun explainsWhatIsWrong() {
        val s = CoinPieSample.TEXT
        assertTrue(bad("not json").contains("isn't valid JSON"))
        assertTrue(bad("""{"app":"Other"}""").contains("isn't a CoinPie backup"))
        assertTrue(bad(s.replace("\"version\":2", "\"version\":3")).contains("version 3"))
        assertTrue(bad(s.replace("\"categoryId\":11,", "\"categoryId\":999,")).contains("category that is missing"))
        assertTrue(bad(s.replace("\"personId\":1,\"dir\":\"GAVE\"", "\"personId\":999,\"dir\":\"GAVE\"")).contains("person who is missing"))
        assertTrue(bad(s.replace("\"amount\":2200000", "\"amount\":1.5")).contains("damaged"))
        assertTrue(bad(s.replace("\"amount\":1000,", "\"amount\":0,")).contains("zero or less"))
        assertTrue(bad("""{"app":"CoinPie","version":2}""").contains("missing its categories"))
        // A DayBook backup isn't one, and a CoinPie file is spotted by the DayBook reader too.
        val daybook = BackupFormat.parse(s)
        assertTrue((daybook as BackupFormat.ParseResult.Failed).coinPie)
        assertFalse((BackupFormat.parse(s.replace("\"categoryId\":11,", "\"categoryId\":999,")) as BackupFormat.ParseResult.Failed).coinPie)
    }

    @Test fun countsTotalsAndSpotsProblems() {
        val s = CoinPie.summarize(CoinPieSample.backup())
        assertEquals(listOf(5, 8, 3, 4), listOf(s.entries, s.categories, s.people, s.loans))
        assertEquals(20759, s.firstDay)
        assertEquals(20796, s.lastDay)
        assertEquals(2200000L, s.incomeTotal)
        assertEquals(12000L + 1000 + 200000 + 500, s.expenseTotal)
        assertEquals(listOf(CoinPie.DuplicateName("Sample Friend", 2)), s.duplicatePeople)
        assertEquals(1, s.loanCategoryCount)
        assertEquals(200000L, s.loanCategoryTotal)
    }

    @Test fun mapsIconsColoursEmojiAndNotes() {
        val rows = CoinPieSample.rows()
        val byKey = rows.categories.associateBy { it.key }
        assertEquals("silverware-fork-knife", byKey.getValue(1).icon)
        assertEquals("#FF5A1F", byKey.getValue(1).color)
        assertFalse(byKey.getValue(1).isEmoji)
        assertEquals("☕", byKey.getValue(21).icon)
        assertTrue(byKey.getValue(21).isEmoji)
        assertEquals("tag", byKey.getValue(22).icon)
        assertEquals("Lunch", rows.entries.first { it.createdAt == 101L }.note)
        assertNull(rows.entries.first { it.createdAt == 102L }.note)
        assertTrue(rows.entries.all { it.currency == "BDT" })
    }

    @Test fun mergesPeopleWithTheSameName() {
        val rows = CoinPieSample.rows()
        assertEquals(listOf("Sample Friend", "Test Person"), rows.people.map { it.name })
        assertEquals(3, rows.loans.count { it.personKey == rows.people[0].key })
        assertNull(rows.people[0].phone)
        assertEquals("0100", rows.people[1].phone)
    }

    @Test fun canKeepSameNamePeopleApart() {
        assertEquals(3, CoinPieSample.rows(CoinPieSample.OPTS.copy(mergeSameNamePeople = false)).people.size)
    }

    @Test fun canLeaveOutTheOldLoanCategory() {
        val rows = CoinPieSample.rows(CoinPieSample.OPTS.copy(keepLoanCategoryEntries = false))
        assertFalse(rows.categories.any { it.name == "Loan" })
        assertEquals(4, rows.entries.size)
    }

    @Test fun turnsAndroidColoursIntoHex() {
        assertEquals("#FF5A1F", CoinPie.argbToHex(4294924831))
        assertEquals("#000000", CoinPie.argbToHex(0))
        assertEquals("#FF5A1F", CoinPie.argbToHex(-42465)) // the same colour as a signed int
    }
}
