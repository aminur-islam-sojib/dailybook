package app.daybook.lib

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class PeriodKind { WEEK, MONTH, YEAR, CUSTOM }

data class Period(val kind: PeriodKind, val range: DayRange)

data class Bucket(
    val key: String,
    val range: DayRange,
    /** Short text under the bar ("" to leave it blank). */
    val label: String,
    /** What TalkBack reads and the chart shows when the bar is picked. */
    val longLabel: String,
)

/**
 * Periods for Statistics: a week (Saturday → Friday), a month, a year, or
 * any custom range of days. Port of src/lib/period.ts.
 */
object Periods {
    fun daysIn(r: DayRange): Int = r.end - r.start + 1

    fun periodAround(kind: PeriodKind, day: Int): Period {
        require(kind != PeriodKind.CUSTOM)
        if (kind == PeriodKind.WEEK) return Period(kind, Dates.weekRange(day))
        val ymd = Dates.fromEpochDay(day)
        val range = if (kind == PeriodKind.MONTH) Dates.monthRange(ymd.year, ymd.month) else Dates.yearRange(ymd.year)
        return Period(kind, range)
    }

    fun customPeriod(a: Int, b: Int): Period = Period(PeriodKind.CUSTOM, DayRange(min(a, b), max(a, b)))

    fun shiftPeriod(p: Period, by: Int): Period {
        val start = p.range.start
        return when (p.kind) {
            PeriodKind.WEEK -> periodAround(PeriodKind.WEEK, start + 7 * by)
            PeriodKind.MONTH -> {
                val ymd = Dates.fromEpochDay(start)
                val (y, m) = Dates.addMonths(ymd.year, ymd.month, by)
                Period(PeriodKind.MONTH, Dates.monthRange(y, m))
            }
            PeriodKind.YEAR -> Period(PeriodKind.YEAR, Dates.yearRange(Dates.fromEpochDay(start).year + by))
            PeriodKind.CUSTOM -> {
                val len = daysIn(p.range)
                Period(PeriodKind.CUSTOM, DayRange(start + len * by, p.range.end + len * by))
            }
        }
    }

    fun containsDay(r: DayRange, day: Int): Boolean = day in r.start..r.end

    /** True when the next period would start in the future. */
    fun isLatest(p: Period, current: Int = Dates.today()): Boolean = shiftPeriod(p, 1).range.start > current

    /**
     * What to compare a period with: a finished period is compared with the
     * whole period before it; a running period with the same elapsed days.
     */
    fun comparisonRange(p: Period, current: Int = Dates.today()): DayRange {
        val prev = shiftPeriod(p, -1).range
        if (p.kind == PeriodKind.CUSTOM || !containsDay(p.range, current)) return prev
        val elapsed = current - p.range.start
        return DayRange(prev.start, min(prev.end, prev.start + elapsed))
    }

    fun elapsedRange(p: Period, current: Int = Dates.today()): DayRange? {
        if (p.range.start > current) return null
        return DayRange(p.range.start, min(p.range.end, current))
    }

    fun periodTitle(p: Period): String {
        val s = Dates.fromEpochDay(p.range.start)
        return when (p.kind) {
            PeriodKind.MONTH -> "${Dates.MONTHS_LONG[s.month - 1]} ${s.year}"
            PeriodKind.YEAR -> s.year.toString()
            else -> Dates.formatRange(p.range)
        }
    }

    fun previousName(p: Period, current: Int = Dates.today()): String {
        val isNow = containsDay(p.range, current)
        if (p.kind == PeriodKind.CUSTOM) return "the ${daysIn(p.range)} days before"
        val unit = when (p.kind) {
            PeriodKind.WEEK -> "week"
            PeriodKind.MONTH -> "month"
            PeriodKind.YEAR -> "year"
            PeriodKind.CUSTOM -> "range"
        }
        return if (isNow) "the same days last $unit" else "the $unit before"
    }

    fun percentChange(now: Long, before: Long): Int? {
        if (before == 0L) return null
        return (((now - before).toDouble() / before.toDouble()) * 100.0).roundToInt()
    }

    private fun dayLong(d: Int): String {
        val ymd = Dates.fromEpochDay(d)
        return "${Dates.WEEKDAYS_SHORT[Dates.weekday(d)]}, ${ymd.day} ${Dates.MONTHS_SHORT[ymd.month - 1]} ${ymd.year}"
    }

    private fun dayBuckets(r: DayRange, label: (Int, Int) -> String): List<Bucket> {
        val out = ArrayList<Bucket>(r.end - r.start + 1)
        var d = r.start
        var i = 0
        while (d <= r.end) {
            out += Bucket("d$d", DayRange(d, d), label(d, i), dayLong(d))
            d++
            i++
        }
        return out
    }

    private fun monthBuckets(r: DayRange): List<Bucket> {
        val out = mutableListOf<Bucket>()
        var (year, month) = Dates.fromEpochDay(r.start).let { it.year to it.month }
        while (true) {
            val m = Dates.monthRange(year, month)
            val start = max(m.start, r.start)
            val end = min(m.end, r.end)
            if (start > r.end) break
            out += Bucket(
                key = "m$year-$month",
                range = DayRange(start, end),
                label = Dates.MONTHS_SHORT[month - 1].take(1),
                longLabel = "${Dates.MONTHS_LONG[month - 1]} $year",
            )
            val next = Dates.addMonths(year, month, 1)
            year = next.first
            month = next.second
        }
        return out
    }

    private fun weekBuckets(r: DayRange): List<Bucket> {
        val out = mutableListOf<Bucket>()
        var start = Dates.weekRange(r.start).start
        while (start <= r.end) {
            val range = DayRange(max(start, r.start), min(start + 6, r.end))
            val ymd = Dates.fromEpochDay(range.start)
            val label = if (out.size % 2 == 0) "${ymd.day}/${ymd.month}" else ""
            out += Bucket("w$start", range, label, Dates.formatRange(range))
            start += 7
        }
        return out
    }

    fun bucketsFor(p: Period): List<Bucket> {
        val r = p.range
        return when (p.kind) {
            PeriodKind.WEEK -> dayBuckets(r) { d, _ -> Dates.WEEKDAYS_SHORT[Dates.weekday(d)].take(1) }
            PeriodKind.MONTH -> dayBuckets(r) { d, i -> if (i % 7 == 0) Dates.fromEpochDay(d).day.toString() else "" }
            PeriodKind.YEAR -> monthBuckets(r)
            PeriodKind.CUSTOM -> {
                val n = daysIn(r)
                when {
                    n <= 31 -> {
                        val step = if (n <= 10) 1 else 7
                        dayBuckets(r) { d, i -> if (i % step == 0) Dates.fromEpochDay(d).day.toString() else "" }
                    }
                    n <= 26 * 7 -> weekBuckets(r)
                    else -> monthBuckets(r)
                }
            }
        }
    }

    fun fillBuckets(buckets: List<Bucket>, byDay: Map<Int, Long>): List<Long> = buckets.map { b ->
        var sum = 0L
        for (d in b.range.start..b.range.end) sum += byDay[d] ?: 0L
        sum
    }

    fun monthStart(day: Int): Int {
        val ymd = Dates.fromEpochDay(day)
        return Dates.toEpochDay(ymd.year, ymd.month, 1)
    }
}
