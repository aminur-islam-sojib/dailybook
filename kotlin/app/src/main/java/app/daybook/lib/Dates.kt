package app.daybook.lib

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Dates are stored as "epoch days": whole days since 1 Jan 1970 in the
 * user's local calendar (not UTC instants). Port of src/lib/date.ts.
 */
data class DayRange(val start: Int, val end: Int) // both inclusive

data class YearMonthDay(val year: Int, val month: Int, val day: Int)

object Dates {
    val MONTHS_SHORT = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val MONTHS_LONG = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
    )
    val WEEKDAYS_SHORT = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

    /** Weeks start on Saturday. 0 = Sunday … 6 = Saturday. */
    const val WEEK_START = 6

    /** month is 1–12. Out-of-range months and days roll over, like Date.UTC. */
    fun toEpochDay(year: Int, month: Int, day: Int): Int =
        LocalDate.of(year, 1, 1).plusMonths((month - 1).toLong()).plusDays((day - 1).toLong()).toEpochDay().toInt()

    fun fromEpochDay(d: Int): YearMonthDay {
        val date = LocalDate.ofEpochDay(d.toLong())
        return YearMonthDay(date.year, date.monthValue, date.dayOfMonth)
    }

    /** Today's epoch day in the phone's local time zone. */
    fun today(zone: ZoneId = ZoneId.systemDefault()): Int = LocalDate.now(zone).toEpochDay().toInt()

    /** The local day a moment (ms since epoch) falls on. */
    fun dayOf(ms: Long, zone: ZoneId = ZoneId.systemDefault()): Int =
        Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay().toInt()

    /** 0 = Sunday … 6 = Saturday. 1 Jan 1970 was a Thursday. */
    fun weekday(d: Int): Int = (((d + 4) % 7) + 7) % 7

    fun daysInMonth(year: Int, month: Int): Int = LocalDate.of(year, month, 1).lengthOfMonth()

    fun monthRange(year: Int, month: Int) = DayRange(toEpochDay(year, month, 1), toEpochDay(year, month, daysInMonth(year, month)))

    fun yearRange(year: Int) = DayRange(toEpochDay(year, 1, 1), toEpochDay(year, 12, 31))

    /** The Saturday → Friday week that contains d. */
    fun weekRange(d: Int, weekStart: Int = WEEK_START): DayRange {
        val start = d - ((weekday(d) - weekStart + 7) % 7)
        return DayRange(start, start + 6)
    }

    fun addMonths(year: Int, month: Int, delta: Int): Pair<Int, Int> {
        val index = year * 12 + (month - 1) + delta
        return Pair(Math.floorDiv(index, 12), Math.floorMod(index, 12) + 1)
    }

    /** "Tue, 8 Dec" — adds the year when it isn't the current one. */
    fun formatDay(d: Int, current: Int = today()): String {
        val (year, month, day) = fromEpochDay(d)
        val base = "${WEEKDAYS_SHORT[weekday(d)]}, $day ${MONTHS_SHORT[month - 1]}"
        return if (year == fromEpochDay(current).year) base else "$base $year"
    }

    /** "Today", "Yesterday" or formatDay(). */
    fun relativeDayLabel(d: Int, current: Int = today()): String = when (d) {
        current -> "Today"
        current - 1 -> "Yesterday"
        else -> formatDay(d, current)
    }

    /** "5 Dec – 11 Dec 2026", "27 Dec 2026 – 2 Jan 2027". */
    fun formatRange(r: DayRange): String {
        val a = fromEpochDay(r.start)
        val b = fromEpochDay(r.end)
        val left = "${a.day} ${MONTHS_SHORT[a.month - 1]}${if (a.year != b.year) " ${a.year}" else ""}"
        return "$left – ${b.day} ${MONTHS_SHORT[b.month - 1]} ${b.year}"
    }

    /** Calendar page for a month: weeks of 7 cells starting on the week-start day. Cells outside the month are null. */
    fun monthGrid(year: Int, month: Int, weekStart: Int = WEEK_START): List<List<Int?>> {
        val r = monthRange(year, month)
        val lead = (weekday(r.start) - weekStart + 7) % 7
        val cells = MutableList<Int?>(lead) { null }
        for (d in r.start..r.end) cells += d
        while (cells.size % 7 != 0) cells += null
        return cells.chunked(7)
    }

    /** Weekday names in calendar order, starting on the week-start day. */
    fun weekdayHeaders(weekStart: Int = WEEK_START): List<String> = List(7) { WEEKDAYS_SHORT[(weekStart + it) % 7] }

    /** "Today, 3:42 PM", "Yesterday, 9:05 AM", "Tue, 8 Dec, 11:30 PM" (local time). */
    fun formatMoment(ms: Long, nowMs: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
        val at = Instant.ofEpochMilli(ms).atZone(zone)
        val h = at.hour
        val time = "${if (h % 12 == 0) 12 else h % 12}:${at.minute.toString().padStart(2, '0')} ${if (h < 12) "AM" else "PM"}"
        return "${relativeDayLabel(dayOf(ms, zone), dayOf(nowMs, zone))}, $time"
    }
}
