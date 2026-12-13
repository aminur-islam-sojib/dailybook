package app.daybook.lib

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Port of src/lib/period.test.ts. */
class PeriodsTest {
    private val thu10Dec = Dates.toEpochDay(2026, 12, 10)

    @Test fun weeksRunSaturdayToFriday() {
        val w = Periods.periodAround(PeriodKind.WEEK, thu10Dec)
        assertEquals(6, Dates.weekday(w.range.start))
        assertEquals(DayRange(Dates.toEpochDay(2026, 12, 5), Dates.toEpochDay(2026, 12, 11)), w.range)
        assertEquals("5 Dec – 11 Dec 2026", Periods.periodTitle(w))
    }

    @Test fun monthsAndYears() {
        assertEquals("December 2026", Periods.periodTitle(Periods.periodAround(PeriodKind.MONTH, thu10Dec)))
        assertEquals("2026", Periods.periodTitle(Periods.periodAround(PeriodKind.YEAR, thu10Dec)))
        assertEquals(366, Periods.daysIn(Periods.periodAround(PeriodKind.YEAR, Dates.toEpochDay(2024, 5, 1)).range))
    }

    @Test fun shiftsAcrossYearEndsAndCustomRanges() {
        val jan = Periods.periodAround(PeriodKind.MONTH, Dates.toEpochDay(2027, 1, 15))
        assertEquals(
            DayRange(Dates.toEpochDay(2026, 12, 1), Dates.toEpochDay(2026, 12, 31)),
            Periods.shiftPeriod(jan, -1).range,
        )
        val wNewYear = Periods.periodAround(PeriodKind.WEEK, Dates.toEpochDay(2027, 1, 1))
        assertEquals(Dates.toEpochDay(2026, 12, 26), wNewYear.range.start)
        assertEquals(Dates.toEpochDay(2026, 12, 19), Periods.shiftPeriod(wNewYear, -1).range.start)
        assertEquals(Dates.toEpochDay(2027, 1, 1), Periods.shiftPeriod(Periods.periodAround(PeriodKind.YEAR, thu10Dec), 1).range.start)

        val c = Periods.customPeriod(Dates.toEpochDay(2026, 12, 10), Dates.toEpochDay(2026, 12, 1))
        assertEquals(DayRange(Dates.toEpochDay(2026, 12, 1), Dates.toEpochDay(2026, 12, 10)), c.range)
        assertEquals(
            DayRange(Dates.toEpochDay(2026, 11, 21), Dates.toEpochDay(2026, 11, 30)),
            Periods.shiftPeriod(c, -1).range,
        )
    }

    @Test fun knowsWhenNextPeriodIsFuture() {
        assertTrue(Periods.isLatest(Periods.periodAround(PeriodKind.MONTH, thu10Dec), thu10Dec))
        assertFalse(Periods.isLatest(Periods.periodAround(PeriodKind.MONTH, Dates.toEpochDay(2026, 11, 3)), thu10Dec))
        assertFalse(Periods.isLatest(Periods.periodAround(PeriodKind.WEEK, Dates.toEpochDay(2026, 12, 4)), thu10Dec))
    }

    @Test fun comparisonRangeHandlesRunningFinishedAndCustom() {
        val dec = Periods.periodAround(PeriodKind.MONTH, thu10Dec)
        assertEquals(DayRange(Dates.toEpochDay(2026, 11, 1), Dates.toEpochDay(2026, 11, 10)), Periods.comparisonRange(dec, thu10Dec))
        assertEquals(
            DayRange(Dates.toEpochDay(2027, 2, 1), Dates.toEpochDay(2027, 2, 28)),
            Periods.comparisonRange(Periods.periodAround(PeriodKind.MONTH, Dates.toEpochDay(2027, 3, 31)), Dates.toEpochDay(2027, 3, 31)),
        )
        assertEquals(
            DayRange(Dates.toEpochDay(2026, 10, 1), Dates.toEpochDay(2026, 10, 31)),
            Periods.comparisonRange(Periods.periodAround(PeriodKind.MONTH, Dates.toEpochDay(2026, 11, 5)), thu10Dec),
        )
        assertEquals(
            DayRange(Dates.toEpochDay(2026, 11, 24), Dates.toEpochDay(2026, 11, 30)),
            Periods.comparisonRange(Periods.customPeriod(Dates.toEpochDay(2026, 12, 1), Dates.toEpochDay(2026, 12, 7)), thu10Dec),
        )
    }

    @Test fun elapsedRangeAndPercentChange() {
        assertEquals(
            DayRange(Dates.toEpochDay(2026, 12, 1), thu10Dec),
            Periods.elapsedRange(Periods.periodAround(PeriodKind.MONTH, thu10Dec), thu10Dec),
        )
        assertNull(Periods.elapsedRange(Periods.periodAround(PeriodKind.MONTH, Dates.toEpochDay(2027, 1, 1)), thu10Dec))
        assertEquals(50, Periods.percentChange(150, 100))
        assertEquals(-50, Periods.percentChange(50, 100))
        assertNull(Periods.percentChange(10, 0))
    }

    @Test fun bucketsForWeekMonthYearCustomAndFillSum() {
        val w = Periods.bucketsFor(Periods.periodAround(PeriodKind.WEEK, thu10Dec))
        assertEquals(listOf("S", "S", "M", "T", "W", "T", "F"), w.map { it.label })
        assertEquals("Sat, 5 Dec 2026", w[0].longLabel)
        assertEquals(28, Periods.bucketsFor(Periods.periodAround(PeriodKind.MONTH, Dates.toEpochDay(2027, 2, 1))).size)
        val y = Periods.bucketsFor(Periods.periodAround(PeriodKind.YEAR, thu10Dec))
        assertEquals(12, y.size)
        assertEquals("December 2026", y[11].longLabel)

        assertEquals(20, Periods.bucketsFor(Periods.customPeriod(Dates.toEpochDay(2026, 12, 1), Dates.toEpochDay(2026, 12, 20))).size)
        val weeks = Periods.bucketsFor(Periods.customPeriod(Dates.toEpochDay(2026, 10, 1), thu10Dec))
        assertTrue(weeks.size > 9)
        assertEquals(Dates.toEpochDay(2026, 10, 1), weeks.first().range.start)
        assertEquals(thu10Dec, weeks.last().range.end)
        val months = Periods.bucketsFor(Periods.customPeriod(Dates.toEpochDay(2025, 3, 15), thu10Dec))
        assertEquals(22, months.size)
        assertEquals(Dates.toEpochDay(2025, 3, 15), months.first().range.start)

        for (p in listOf(
            Periods.periodAround(PeriodKind.WEEK, thu10Dec),
            Periods.periodAround(PeriodKind.MONTH, thu10Dec),
            Periods.periodAround(PeriodKind.YEAR, thu10Dec),
            Periods.customPeriod(Dates.toEpochDay(2026, 9, 3), thu10Dec),
            Periods.customPeriod(Dates.toEpochDay(2024, 1, 1), thu10Dec),
        )) {
            val byDay = (p.range.start..p.range.end).associateWith { 1L }
            val sum = Periods.fillBuckets(Periods.bucketsFor(p), byDay).sum()
            assertEquals(Periods.daysIn(p.range).toLong(), sum)
        }
    }
}
