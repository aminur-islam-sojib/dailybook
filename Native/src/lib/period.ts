/**
 * Periods for Statistics: a week (Saturday → Friday), a month, a year, or
 * any custom range of days. Pure functions, so they're easy to test.
 */
import {
  addMonths,
  type DayRange,
  type EpochDay,
  formatRange,
  fromEpochDay,
  MONTHS_LONG,
  MONTHS_SHORT,
  monthRange,
  today,
  toEpochDay,
  WEEKDAYS_SHORT,
  weekday,
  weekRange,
  yearRange,
} from './date';

export type PeriodKind = 'week' | 'month' | 'year' | 'custom';
export type Period = { kind: PeriodKind; range: DayRange };

export const daysIn = (r: DayRange) => r.end - r.start + 1;

/** The week, month or year that contains `day`. */
export function periodAround(kind: Exclude<PeriodKind, 'custom'>, day: EpochDay): Period {
  if (kind === 'week') return { kind, range: weekRange(day) };
  const { year, month } = fromEpochDay(day);
  return { kind, range: kind === 'month' ? monthRange(year, month) : yearRange(year) };
}

/** A custom range; the two days may come in either order. */
export function customPeriod(a: EpochDay, b: EpochDay): Period {
  return { kind: 'custom', range: { start: Math.min(a, b), end: Math.max(a, b) } };
}

/** The period before (-1) or after (+1). A custom range moves by its own length. */
export function shiftPeriod(p: Period, by: -1 | 1): Period {
  const { start } = p.range;
  switch (p.kind) {
    case 'week':
      return periodAround('week', start + 7 * by);
    case 'month': {
      const { year, month } = fromEpochDay(start);
      const m = addMonths(year, month, by);
      return { kind: 'month', range: monthRange(m.year, m.month) };
    }
    case 'year':
      return { kind: 'year', range: yearRange(fromEpochDay(start).year + by) };
    case 'custom': {
      const len = daysIn(p.range);
      return { kind: 'custom', range: { start: start + len * by, end: p.range.end + len * by } };
    }
  }
}

export const containsDay = (r: DayRange, day: EpochDay) => day >= r.start && day <= r.end;

/** True when the next period would start in the future (nothing to see there yet). */
export function isLatest(p: Period, current: EpochDay = today()): boolean {
  return shiftPeriod(p, 1).range.start > current;
}

/**
 * What to compare a period with. A finished period is compared with the whole
 * period before it. One still going on is compared with the same number of
 * days at the start of the period before ("1–10 Dec" with "1–10 Nov"), so a
 * half-finished month isn't measured against a whole one.
 */
export function comparisonRange(p: Period, current: EpochDay = today()): DayRange {
  const prev = shiftPeriod(p, -1).range;
  if (p.kind === 'custom' || !containsDay(p.range, current)) return prev;
  const elapsed = current - p.range.start; // 0 on the first day
  return { start: prev.start, end: Math.min(prev.end, prev.start + elapsed) };
}

/** Days of the period that have happened (all of it, unless it includes today). */
export function elapsedRange(p: Period, current: EpochDay = today()): DayRange | null {
  if (p.range.start > current) return null;
  return { start: p.range.start, end: Math.min(p.range.end, current) };
}

/** "December 2026", "2026", "5 – 11 Dec 2026" or the custom range. */
export function periodTitle(p: Period): string {
  const s = fromEpochDay(p.range.start);
  if (p.kind === 'month') return `${MONTHS_LONG[s.month - 1]} ${s.year}`;
  if (p.kind === 'year') return String(s.year);
  return formatRange(p.range);
}

/** "this week" / "last month" / "2025" style words for sentences like "vs last month". */
export function previousName(p: Period, current: EpochDay = today()): string {
  const isNow = containsDay(p.range, current);
  if (p.kind === 'custom') return `the ${daysIn(p.range)} days before`;
  const unit = p.kind;
  if (isNow) return `the same days last ${unit}`;
  return `the ${unit} before`;
}

/** Percentage change, rounded; null when there's nothing to compare with. */
export function percentChange(now: number, before: number): number | null {
  if (before === 0) return null;
  return Math.round(((now - before) / before) * 100);
}

export type Bucket = {
  key: string;
  range: DayRange;
  /** Short text under the bar ("" to leave it blank). */
  label: string;
  /** What TalkBack reads and the chart shows when the bar is picked. */
  longLabel: string;
};

const dayLong = (d: EpochDay) => {
  const { year, month, day } = fromEpochDay(d);
  return `${WEEKDAYS_SHORT[weekday(d)]}, ${day} ${MONTHS_SHORT[month - 1]} ${year}`;
};

function dayBuckets(r: DayRange, label: (d: EpochDay, i: number) => string): Bucket[] {
  const out: Bucket[] = [];
  for (let d = r.start, i = 0; d <= r.end; d++, i++) {
    out.push({ key: `d${d}`, range: { start: d, end: d }, label: label(d, i), longLabel: dayLong(d) });
  }
  return out;
}

function monthBuckets(r: DayRange): Bucket[] {
  const out: Bucket[] = [];
  let { year, month } = fromEpochDay(r.start);
  for (;;) {
    const m = monthRange(year, month);
    const start = Math.max(m.start, r.start);
    const end = Math.min(m.end, r.end);
    if (start > r.end) break;
    out.push({ key: `m${year}-${month}`, range: { start, end }, label: MONTHS_SHORT[month - 1]!.charAt(0), longLabel: `${MONTHS_LONG[month - 1]} ${year}` });
    ({ year, month } = addMonths(year, month, 1));
  }
  return out;
}

function weekBuckets(r: DayRange): Bucket[] {
  const out: Bucket[] = [];
  for (let start = weekRange(r.start).start; start <= r.end; start += 7) {
    const range = { start: Math.max(start, r.start), end: Math.min(start + 6, r.end) };
    const { day, month } = fromEpochDay(range.start);
    out.push({ key: `w${start}`, range, label: out.length % 2 === 0 ? `${day}/${month}` : '', longLabel: formatRange(range) });
  }
  return out;
}

/**
 * The bars for a period: 7 days for a week, each day for a month, 12 months
 * for a year. A custom range uses days (up to 31), weeks (up to 26) or months.
 */
export function bucketsFor(p: Period): Bucket[] {
  const r = p.range;
  switch (p.kind) {
    case 'week':
      return dayBuckets(r, (d) => WEEKDAYS_SHORT[weekday(d)]!.charAt(0));
    case 'month':
      return dayBuckets(r, (d, i) => (i % 7 === 0 ? String(fromEpochDay(d).day) : ''));
    case 'year':
      return monthBuckets(r);
    case 'custom': {
      const n = daysIn(r);
      if (n <= 31) {
        const step = n <= 10 ? 1 : 7;
        return dayBuckets(r, (d, i) => (i % step === 0 ? String(fromEpochDay(d).day) : ''));
      }
      if (n <= 26 * 7) return weekBuckets(r);
      return monthBuckets(r);
    }
  }
}

/** Adds up per-day totals into the buckets. */
export function fillBuckets(buckets: Bucket[], byDay: Map<EpochDay, number>): number[] {
  return buckets.map((b) => {
    let sum = 0;
    for (let d = b.range.start; d <= b.range.end; d++) sum += byDay.get(d) ?? 0;
    return sum;
  });
}

/** Route params for a period, and back (bad values give `fallback`). */
export function periodToParams(p: Period): { kind: PeriodKind; start: string; end: string } {
  return { kind: p.kind, start: String(p.range.start), end: String(p.range.end) };
}

export function periodFromParams(params: { kind?: string; start?: string; end?: string }, fallback: Period): Period {
  const start = Number(params.start);
  const end = Number(params.end);
  if (!Number.isInteger(start) || !Number.isInteger(end)) return fallback;
  if (params.kind === 'week' || params.kind === 'month' || params.kind === 'year') return periodAround(params.kind, start);
  if (params.kind === 'custom') return customPeriod(start, end);
  return fallback;
}

/** For tests and the custom picker default: the first day of the month of `day`. */
export const monthStart = (day: EpochDay) => {
  const { year, month } = fromEpochDay(day);
  return toEpochDay(year, month, 1);
};
