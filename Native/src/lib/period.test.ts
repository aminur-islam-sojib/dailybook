import { describe, expect, it } from 'vitest';

import { fromEpochDay, toEpochDay, weekday } from './date';
import {
  bucketsFor,
  comparisonRange,
  customPeriod,
  daysIn,
  elapsedRange,
  fillBuckets,
  isLatest,
  percentChange,
  periodAround,
  periodFromParams,
  periodTitle,
  periodToParams,
  shiftPeriod,
} from './period';

const d = toEpochDay;
const thu10Dec = d(2026, 12, 10);

describe('periods', () => {
  it('weeks run Saturday to Friday', () => {
    const w = periodAround('week', thu10Dec);
    expect(weekday(w.range.start)).toBe(6);
    expect(w.range).toEqual({ start: d(2026, 12, 5), end: d(2026, 12, 11) });
    expect(periodTitle(w)).toBe('5 Dec – 11 Dec 2026');
  });

  it('months and years', () => {
    expect(periodTitle(periodAround('month', thu10Dec))).toBe('December 2026');
    expect(periodTitle(periodAround('year', thu10Dec))).toBe('2026');
    expect(daysIn(periodAround('year', d(2024, 5, 1)).range)).toBe(366);
  });

  it('moves back and forward, across year ends', () => {
    const jan = periodAround('month', d(2027, 1, 15));
    expect(shiftPeriod(jan, -1).range).toEqual({ start: d(2026, 12, 1), end: d(2026, 12, 31) });
    expect(periodAround('week', d(2027, 1, 1)).range.start).toBe(d(2026, 12, 26));
    expect(shiftPeriod(periodAround('week', d(2027, 1, 1)), -1).range.start).toBe(d(2026, 12, 19));
    expect(shiftPeriod(periodAround('year', thu10Dec), 1).range.start).toBe(d(2027, 1, 1));
    const c = customPeriod(d(2026, 12, 10), d(2026, 12, 1)); // either order
    expect(c.range).toEqual({ start: d(2026, 12, 1), end: d(2026, 12, 10) });
    expect(shiftPeriod(c, -1).range).toEqual({ start: d(2026, 11, 21), end: d(2026, 11, 30) });
  });

  it('knows when the next period is still in the future', () => {
    expect(isLatest(periodAround('month', thu10Dec), thu10Dec)).toBe(true);
    expect(isLatest(periodAround('month', d(2026, 11, 3)), thu10Dec)).toBe(false);
    expect(isLatest(periodAround('week', d(2026, 12, 4)), thu10Dec)).toBe(false); // this week has started
  });

  it('compares a running period with the same days last time', () => {
    const dec = periodAround('month', thu10Dec);
    expect(comparisonRange(dec, thu10Dec)).toEqual({ start: d(2026, 11, 1), end: d(2026, 11, 10) });
    // 31 March vs February: stops at the end of February
    expect(comparisonRange(periodAround('month', d(2027, 3, 31)), d(2027, 3, 31))).toEqual({ start: d(2027, 2, 1), end: d(2027, 2, 28) });
    // a finished month is compared with the whole month before
    expect(comparisonRange(periodAround('month', d(2026, 11, 5)), thu10Dec)).toEqual({ start: d(2026, 10, 1), end: d(2026, 10, 31) });
    // custom: the same number of days just before
    expect(comparisonRange(customPeriod(d(2026, 12, 1), d(2026, 12, 7)), thu10Dec)).toEqual({ start: d(2026, 11, 24), end: d(2026, 11, 30) });
  });

  it('counts the days that have happened', () => {
    expect(elapsedRange(periodAround('month', thu10Dec), thu10Dec)).toEqual({ start: d(2026, 12, 1), end: thu10Dec });
    expect(elapsedRange(periodAround('month', d(2027, 1, 1)), thu10Dec)).toBeNull();
  });

  it('percent change', () => {
    expect(percentChange(150, 100)).toBe(50);
    expect(percentChange(50, 100)).toBe(-50);
    expect(percentChange(10, 0)).toBeNull();
  });
});

describe('bars', () => {
  it('week: 7 days; month: every day; year: 12 months', () => {
    const w = bucketsFor(periodAround('week', thu10Dec));
    expect(w.map((b) => b.label)).toEqual(['S', 'S', 'M', 'T', 'W', 'T', 'F']);
    expect(w[0]!.longLabel).toBe('Sat, 5 Dec 2026');
    expect(bucketsFor(periodAround('month', d(2027, 2, 1)))).toHaveLength(28);
    const y = bucketsFor(periodAround('year', thu10Dec));
    expect(y).toHaveLength(12);
    expect(y[11]!.longLabel).toBe('December 2026');
  });

  it('custom ranges pick days, weeks or months', () => {
    expect(bucketsFor(customPeriod(d(2026, 12, 1), d(2026, 12, 20)))).toHaveLength(20);
    const weeks = bucketsFor(customPeriod(d(2026, 10, 1), d(2026, 12, 10)));
    expect(weeks.length).toBeGreaterThan(9);
    expect(weeks[0]!.range.start).toBe(d(2026, 10, 1)); // clipped to the range
    expect(weeks.at(-1)!.range.end).toBe(d(2026, 12, 10));
    const months = bucketsFor(customPeriod(d(2025, 3, 15), d(2026, 12, 10)));
    expect(months).toHaveLength(22);
    expect(months[0]!.range.start).toBe(d(2025, 3, 15));
  });

  it('every day of the period is in exactly one bar, so the bars add up to the total', () => {
    for (const p of [
      periodAround('week', thu10Dec),
      periodAround('month', thu10Dec),
      periodAround('year', thu10Dec),
      customPeriod(d(2026, 9, 3), d(2026, 12, 10)),
      customPeriod(d(2024, 1, 1), d(2026, 12, 10)),
    ]) {
      const byDay = new Map<number, number>();
      for (let x = p.range.start; x <= p.range.end; x++) byDay.set(x, 1);
      const sum = fillBuckets(bucketsFor(p), byDay).reduce((a, b) => a + b, 0);
      expect(sum).toBe(daysIn(p.range));
    }
  });

  it('round-trips through route params', () => {
    const p = periodAround('week', thu10Dec);
    expect(periodFromParams(periodToParams(p), periodAround('month', 0))).toEqual(p);
    const c = customPeriod(d(2026, 1, 1), d(2026, 2, 1));
    expect(periodFromParams(periodToParams(c), p)).toEqual(c);
    expect(periodFromParams({ kind: 'nope', start: 'x' }, p)).toEqual(p);
    expect(fromEpochDay(periodFromParams({ kind: 'month', start: String(thu10Dec), end: '0' }, p).range.start).day).toBe(1);
  });
});
