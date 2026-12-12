package app.daybook.lib

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Same cases as the React Native app's src/lib/date.test.ts. */
class DatesTest {
    private val d = Dates

    @Test fun epochDaysMatchTheBackups() {
        assertEquals(20795, d.toEpochDay(2026, 12, 8))
        assertEquals(20759, d.toEpochDay(2026, 11, 2))
        assertEquals(YearMonthDay(2026, 12, 8), d.fromEpochDay(20795))
        for ((y, m, day) in listOf(Triple(2024, 2, 29), Triple(2000, 1, 1), Triple(1970, 1, 1), Triple(2027, 12, 31))) {
            assertEquals(YearMonthDay(y, m, day), d.fromEpochDay(d.toEpochDay(y, m, day)))
        }
        assertEquals(d.toEpochDay(2027, 1, 1), d.toEpochDay(2026, 13, 1)) // rolls over like Date.UTC
        assertEquals(d.toEpochDay(2026, 11, 30), d.toEpochDay(2026, 12, 0))
    }

    @Test fun usesTheLocalCalendarDate() {
        val dhaka = ZoneId.of("Asia/Dhaka")
        val late = LocalDateTime.of(2026, 12, 8, 23, 59).atZone(dhaka).toInstant().toEpochMilli()
        val early = LocalDateTime.of(2026, 12, 8, 0, 1).atZone(dhaka).toInstant().toEpochMilli()
        assertEquals(20795, d.dayOf(late, dhaka))
        assertEquals(20795, d.dayOf(early, dhaka))
    }

    @Test fun weeksRunSaturdayToFriday() {
        assertEquals(4, d.weekday(0))
        assertEquals(2, d.weekday(20795))
        assertEquals(3, d.weekday(-1)) // Wed 31 Dec 1969: works before 1970 too
    }

    @Test fun weekRange() {
        val w = d.weekRange(20795)
        assertEquals(YearMonthDay(2026, 12, 5), d.fromEpochDay(w.start))
        assertEquals(6, d.weekday(w.start))
        assertEquals(YearMonthDay(2026, 12, 11), d.fromEpochDay(w.end))
        val sat = d.toEpochDay(2026, 12, 5)
        assertEquals(sat, d.weekRange(sat).start)
        val fri = d.toEpochDay(2026, 12, 11)
        assertEquals(fri, d.weekRange(fri).end)
    }

    @Test fun monthAndYearRanges() {
        val feb = d.monthRange(2028, 2)
        assertEquals(29, feb.end - feb.start + 1)
        val dec = d.monthRange(2026, 12)
        assertEquals(1, d.fromEpochDay(dec.start).day)
        assertEquals(31, d.fromEpochDay(dec.end).day)
        assertEquals(365, d.yearRange(2026).end - d.yearRange(2026).start + 1)
        assertEquals(Pair(2027, 1), d.addMonths(2026, 12, 1))
        assertEquals(Pair(2025, 12), d.addMonths(2026, 1, -1))
        assertEquals(Pair(2024, 12), d.addMonths(2026, 6, -18))
    }

    @Test fun labels() {
        val now = d.toEpochDay(2026, 12, 10)
        assertEquals("Tue, 8 Dec", d.formatDay(20795, now))
        assertEquals("Mon, 8 Dec 2025", d.formatDay(d.toEpochDay(2025, 12, 8), now))
        assertEquals("Today", d.relativeDayLabel(now, now))
        assertEquals("Yesterday", d.relativeDayLabel(now - 1, now))
        assertEquals("5 Dec – 11 Dec 2026", d.formatRange(d.weekRange(20795)))
        assertEquals("26 Dec 2026 – 1 Jan 2027", d.formatRange(DayRange(d.toEpochDay(2026, 12, 26), d.toEpochDay(2027, 1, 1))))
    }

    @Test fun calendarGrid() {
        val g = d.monthGrid(2026, 12)
        assertEquals(listOf("Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri"), d.weekdayHeaders())
        assertEquals(listOf(null, null, null) + (1..4).map { d.toEpochDay(2026, 12, it) }, g[0])
        assertEquals(31, g.flatten().count { it != null })
        assertEquals(true, g.all { it.size == 7 })
        assertNull(g.last().last())
        assertEquals(d.toEpochDay(2026, 8, 1), d.monthGrid(2026, 8)[0][0])
    }

    @Test fun formatMoment() {
        val z = ZoneId.of("Asia/Dhaka")
        fun at(day: Int, h: Int, m: Int) = LocalDateTime.of(2026, 12, day, h, m).atZone(z).toInstant().toEpochMilli()
        val now = at(10, 18, 0)
        assertEquals("Today, 3:42 PM", d.formatMoment(at(10, 15, 42), now, z))
        assertEquals("Yesterday, 12:05 AM", d.formatMoment(at(9, 0, 5), now, z))
        assertEquals("Tue, 8 Dec, 12:00 PM", d.formatMoment(at(8, 12, 0), now, z))
    }
}
