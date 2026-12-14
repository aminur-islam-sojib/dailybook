package app.daybook.lib

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * Periods for Statistics: a week (Saturday → Friday), a month, a year, or
 * any custom range of days. Port of src/lib/period.ts.
 */
enum class PeriodKind(val key: String, val unit: String) {
    WEEK("week", "week"), MONTH("month", "month"), YEAR("year", "year"), CUSTOM("custom", "range");

    companion object {
        fun of(key: String?): PeriodKind? = entries.firstOrNull { it.key == key }
    }
}

data class Period(val kind: PeriodKind, val range: DayRange)

/** A bar of the chart: its days, the short text under it and the long one read out. */
data class Bucket(val key: String, val range: DayRange, val label: String, val longLabel: String)

object Periods {
    fun daysIn(r: DayRange) = r.end - r.start + 1

    /** The week, month or year that contains `day` (CUSTOM is treated as MONTH). */
    fun around(kind: PeriodKind, day: Int): Period {
        if (kind == PeriodKind.WEEK) return Period(kind, Dates.weekRange(day))
        val d = Dates.fromEpochDay(day)
        return if (kind == PeriodKind.YEAR) Period(kind, Dates.yearRange(d.year))
        else Period(PeriodKind.MONTH, Dates.monthRange(d.year, d.month))
    }

    /** A custom range; the two days may come in either order. */
    fun custom(a: Int, b: Int) = Period(PeriodKind.CUSTOM, DayRange(min(a, b), max(a, b)))

    /** The period before (-1) or after (+1). A custom range moves by its own length. */
    fun shift(p: Period, by: Int): Period {
        val start = p.range.start
        return when (p.kind) {
            PeriodKind.WEEK -> around(PeriodKind.WEEK, start + 7 * by)
            PeriodKind.MONTH -> {
                val d = Dates.fromEpochDay(start)
                val (y, m) = Dates.addMonths(d.year, d.month, by)
                Period(PeriodKind.MONTH, Dates.monthRange(y, m))
            }
            PeriodKind.YEAR -> Period(PeriodKind.YEAR, Dates.yearRange(Dates.fromEpochDay(start).year + by))
            PeriodKind.CUSTOM -> {
                val len = daysIn(p.range)
                Period(PeriodKind.CUSTOM, DayRange(start + len * by, p.range.end + len * by))
            }
        }
    }

    fun contains(r: DayRange, day: Int) = day >= r.start && day <= r.end

    /** True when the next period would start in the future. */
    fun isLatest(p: Period, current: Int = Dates.today()) = shift(p, 1).range.start > current

    /**
     * What to compare a period with: a finished period with the whole one
     * before; one still going on with the same number of days at the start of
     * the one before ("1–10 Dec" with "1–10 Nov").
     */
    fun comparisonRange(p: Period, current: Int = Dates.today()): DayRange {
        val prev = shift(p, -1).range
        if (p.kind == PeriodKind.CUSTOM || !contains(p.range, current)) return prev
        val elapsed = current - p.range.start
        return DayRange(prev.start, min(prev.end, prev.start + elapsed))
    }

    /** Days of the period that have happened, or null if it hasn't started. */
    fun elapsedRange(p: Period, current: Int = Dates.today()): DayRange? =
        if (p.range.start > current) null else DayRange(p.range.start, min(p.range.end, current))

    /** "December 2026", "2026", "5 Dec – 11 Dec 2026" or the custom range. */
    fun title(p: Period): String {
        val s = Dates.fromEpochDay(p.range.start)
        return when (p.kind) {
            PeriodKind.MONTH -> "${Dates.MONTHS_LONG[s.month - 1]} ${s.year}"
            PeriodKind.YEAR -> s.year.toString()
            else -> Dates.formatRange(p.range)
        }
    }

    /** "the same days last month" / "the week before" / "the 7 days before". */
    fun previousName(p: Period, current: Int = Dates.today()): String {
        if (p.kind == PeriodKind.CUSTOM) return "the ${daysIn(p.range)} days before"
        return if (contains(p.range, current)) "the same days last ${p.kind.unit}" else "the ${p.kind.unit} before"
    }

    /** Percentage change, rounded like JavaScript's Math.round; null when there's nothing to compare with. */
    fun percentChange(now: Long, before: Long): Int? {
        if (before == 0L) return null
        return Math.floor((now - before).toDouble() / before * 100 + 0.5).toInt()
    }

    private fun dayLong(d: Int): String {
        val x = Dates.fromEpochDay(d)
        return "${Dates.WEEKDAYS_SHORT[Dates.weekday(d)]}, ${x.day} ${Dates.MONTHS_SHORT[x.month - 1]} ${x.year}"
    }

    private fun dayBuckets(r: DayRange, label: (Int, Int) -> String): List<Bucket> =
        (r.start..r.end).mapIndexed { i, d -> Bucket("d$d", DayRange(d, d), label(d, i), dayLong(d)) }

    private fun monthBuckets(r: DayRange): List<Bucket> {
        val out = mutableListOf<Bucket>()
        var (year, month) = Dates.fromEpochDay(r.start).let { it.year to it.month }
        while (true) {
            val m = Dates.monthRange(year, month)
            val start = max(m.start, r.start)
            val end = min(m.end, r.end)
            if (start > r.end) break
            out += Bucket("m$year-$month", DayRange(start, end), Dates.MONTHS_SHORT[month - 1].take(1), "${Dates.MONTHS_LONG[month - 1]} $year")
            Dates.addMonths(year, month, 1).let { year = it.first; month = it.second }
        }
        return out
    }

    private fun weekBuckets(r: DayRange): List<Bucket> {
        val out = mutableListOf<Bucket>()
        var start = Dates.weekRange(r.start).start
        while (start <= r.end) {
            val range = DayRange(max(start, r.start), min(start + 6, r.end))
            val d = Dates.fromEpochDay(range.start)
            out += Bucket("w$start", range, if (out.size % 2 == 0) "${d.day}/${d.month}" else "", Dates.formatRange(range))
            start += 7
        }
        return out
    }

    /** The bars: 7 days for a week, each day for a month, 12 months for a year; custom picks days, weeks or months. */
    fun buckets(p: Period): List<Bucket> {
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

    /** Adds up per-day totals into the buckets. */
    fun fill(buckets: List<Bucket>, byDay: Map<Int, Long>): List<Long> =
        buckets.map { b -> (b.range.start..b.range.end).sumOf { byDay[it] ?: 0L } }

    /** Route arguments for a period, and back (bad values give `fallback`). */
    fun toArgs(p: Period): Map<String, String> =
        mapOf("kind" to p.kind.key, "start" to p.range.start.toString(), "end" to p.range.end.toString())

    fun fromArgs(args: Map<String, String>, fallback: Period): Period {
        val start = args["start"]?.toIntOrNull() ?: return fallback
        val end = args["end"]?.toIntOrNull() ?: return fallback
        return when (val kind = PeriodKind.of(args["kind"])) {
            PeriodKind.WEEK, PeriodKind.MONTH, PeriodKind.YEAR -> around(kind, start)
            PeriodKind.CUSTOM -> custom(start, end)
            null -> fallback
        }
    }

    /** The first day of the month of `day`. */
    fun monthStart(day: Int): Int = Dates.fromEpochDay(day).let { Dates.toEpochDay(it.year, it.month, 1) }

    /** Average per started bar, rounded to whole units of the currency (JavaScript rounding). */
    fun averagePerBar(total: Long, started: Int, decimals: Int): Long? {
        if (started <= 0) return null
        var whole = 1L
        repeat(decimals) { whole *= 10 }
        return Math.floor(total.toDouble() / started / whole + 0.5).roundToLong() * whole
    }
}
