package app.daybook.lib

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Same cases as src/lib/period.test.ts. */
class PeriodTest {
    private fun d(y: Int, m: Int, day: Int) = Dates.toEpochDay(y, m, day)
    private val thu10Dec = d(2026, 12, 10)
    private fun r(a: Int, b: Int) = DayRange(a, b)

    @Test fun weeksRunSaturdayToFriday() {
        val w = Periods.around(PeriodKind.WEEK, thu10Dec)
        assertEquals(6, Dates.weekday(w.range.start))
        assertEquals(r(d(2026, 12, 5), d(2026, 12, 11)), w.range)
        assertEquals("5 Dec – 11 Dec 2026", Periods.title(w))
    }

    @Test fun monthsAndYears() {
        assertEquals("December 2026", Periods.title(Periods.around(PeriodKind.MONTH, thu10Dec)))
        assertEquals("2026", Periods.title(Periods.around(PeriodKind.YEAR, thu10Dec)))
        assertEquals(366, Periods.daysIn(Periods.around(PeriodKind.YEAR, d(2024, 5, 1)).range))
    }

    @Test fun movesBackAndForwardAcrossYearEnds() {
        val jan = Periods.around(PeriodKind.MONTH, d(2027, 1, 15))
        assertEquals(r(d(2026, 12, 1), d(2026, 12, 31)), Periods.shift(jan, -1).range)
        assertEquals(d(2026, 12, 26), Periods.around(PeriodKind.WEEK, d(2027, 1, 1)).range.start)
        assertEquals(d(2026, 12, 19), Periods.shift(Periods.around(PeriodKind.WEEK, d(2027, 1, 1)), -1).range.start)
        assertEquals(d(2027, 1, 1), Periods.shift(Periods.around(PeriodKind.YEAR, thu10Dec), 1).range.start)
        val c = Periods.custom(d(2026, 12, 10), d(2026, 12, 1))
        assertEquals(r(d(2026, 12, 1), d(2026, 12, 10)), c.range)
        assertEquals(r(d(2026, 11, 21), d(2026, 11, 30)), Periods.shift(c, -1).range)
    }

    @Test fun knowsWhenTheNextPeriodIsInTheFuture() {
        assertTrue(Periods.isLatest(Periods.around(PeriodKind.MONTH, thu10Dec), thu10Dec))
        assertFalse(Periods.isLatest(Periods.around(PeriodKind.MONTH, d(2026, 11, 3)), thu10Dec))
        assertFalse(Periods.isLatest(Periods.around(PeriodKind.WEEK, d(2026, 12, 4)), thu10Dec))
    }

    @Test fun comparesARunningPeriodWithTheSameDaysLastTime() {
        val dec = Periods.around(PeriodKind.MONTH, thu10Dec)
        assertEquals(r(d(2026, 11, 1), d(2026, 11, 10)), Periods.comparisonRange(dec, thu10Dec))
        assertEquals(r(d(2027, 2, 1), d(2027, 2, 28)), Periods.comparisonRange(Periods.around(PeriodKind.MONTH, d(2027, 3, 31)), d(2027, 3, 31)))
        assertEquals(r(d(2026, 10, 1), d(2026, 10, 31)), Periods.comparisonRange(Periods.around(PeriodKind.MONTH, d(2026, 11, 5)), thu10Dec))
        assertEquals(r(d(2026, 11, 24), d(2026, 11, 30)), Periods.comparisonRange(Periods.custom(d(2026, 12, 1), d(2026, 12, 7)), thu10Dec))
    }

    @Test fun countsTheDaysThatHaveHappened() {
        assertEquals(r(d(2026, 12, 1), thu10Dec), Periods.elapsedRange(Periods.around(PeriodKind.MONTH, thu10Dec), thu10Dec))
        assertNull(Periods.elapsedRange(Periods.around(PeriodKind.MONTH, d(2027, 1, 1)), thu10Dec))
    }

    @Test fun percentChange() {
        assertEquals(50, Periods.percentChange(150, 100))
        assertEquals(-50, Periods.percentChange(50, 100))
        assertNull(Periods.percentChange(10, 0))
        assertEquals(-12, Periods.percentChange(88, 100)) // -12.0
        assertEquals(-12, Periods.percentChange(875, 1000)) // -12.5 rounds up, as in JavaScript
    }

    @Test fun weekMonthAndYearBars() {
        val w = Periods.buckets(Periods.around(PeriodKind.WEEK, thu10Dec))
        assertEquals(listOf("S", "S", "M", "T", "W", "T", "F"), w.map { it.label })
        assertEquals("Sat, 5 Dec 2026", w[0].longLabel)
        assertEquals(28, Periods.buckets(Periods.around(PeriodKind.MONTH, d(2027, 2, 1))).size)
        val y = Periods.buckets(Periods.around(PeriodKind.YEAR, thu10Dec))
        assertEquals(12, y.size)
        assertEquals("December 2026", y[11].longLabel)
    }

    @Test fun customRangesPickDaysWeeksOrMonths() {
        assertEquals(20, Periods.buckets(Periods.custom(d(2026, 12, 1), d(2026, 12, 20))).size)
        val weeks = Periods.buckets(Periods.custom(d(2026, 10, 1), d(2026, 12, 10)))
        assertTrue(weeks.size > 9)
        assertEquals(d(2026, 10, 1), weeks[0].range.start)
        assertEquals(d(2026, 12, 10), weeks.last().range.end)
        val months = Periods.buckets(Periods.custom(d(2025, 3, 15), d(2026, 12, 10)))
        assertEquals(22, months.size)
        assertEquals(d(2025, 3, 15), months[0].range.start)
    }

    @Test fun everyDayIsInExactlyOneBar() {
        listOf(
            Periods.around(PeriodKind.WEEK, thu10Dec),
            Periods.around(PeriodKind.MONTH, thu10Dec),
            Periods.around(PeriodKind.YEAR, thu10Dec),
            Periods.custom(d(2026, 9, 3), d(2026, 12, 10)),
            Periods.custom(d(2024, 1, 1), d(2026, 12, 10)),
        ).forEach { p ->
            val byDay = (p.range.start..p.range.end).associateWith { 1L }
            assertEquals(Periods.daysIn(p.range).toLong(), Periods.fill(Periods.buckets(p), byDay).sum())
        }
    }

    @Test fun roundTripsThroughRouteArgs() {
        val p = Periods.around(PeriodKind.WEEK, thu10Dec)
        assertEquals(p, Periods.fromArgs(Periods.toArgs(p), Periods.around(PeriodKind.MONTH, 0)))
        val c = Periods.custom(d(2026, 1, 1), d(2026, 2, 1))
        assertEquals(c, Periods.fromArgs(Periods.toArgs(c), p))
        assertEquals(p, Periods.fromArgs(mapOf("kind" to "nope", "start" to "x"), p))
        val m = Periods.fromArgs(mapOf("kind" to "month", "start" to thu10Dec.toString(), "end" to "0"), p)
        assertEquals(1, Dates.fromEpochDay(m.range.start).day)
    }

    @Test fun averagePerBarRoundsToWholeUnits() {
        assertEquals(61300L, Periods.averagePerBar(612_83L * 10, 10, 2)) // ৳612.83 → ৳613
        assertEquals(5L, Periods.averagePerBar(45, 10, 0)) // 4.5 → 5
        assertNull(Periods.averagePerBar(100, 0, 2))
    }
}
