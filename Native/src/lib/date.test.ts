import { describe, expect, it } from 'vitest';
import {
  addMonths, formatDay, formatMoment, formatRange, fromEpochDay, monthRange, relativeDayLabel,
  toEpochDay, today, weekday, weekRange, yearRange, monthGrid, weekdayHeaders,
} from './date';

describe('epoch days', () => {
  it('matches the values in the CoinPie backup', () => {
    expect(toEpochDay(2026, 12, 8)).toBe(20795);
    expect(toEpochDay(2026, 11, 2)).toBe(20759);
    expect(fromEpochDay(20795)).toEqual({ year: 2026, month: 12, day: 8 });
  });
  it('round-trips across leap days and years', () => {
    for (const [y, m, d] of [[2024, 2, 29], [2000, 1, 1], [1970, 1, 1], [2027, 12, 31]] as const) {
      expect(fromEpochDay(toEpochDay(y, m, d))).toEqual({ year: y, month: m, day: d });
    }
  });
  it('uses the local calendar date for today', () => {
    expect(today(new Date(2026, 11, 8, 23, 59))).toBe(20795);
    expect(today(new Date(2026, 11, 8, 0, 1))).toBe(20795);
  });
});

describe('weekday and weeks (Saturday start)', () => {
  it('knows the day of the week', () => {
    expect(weekday(0)).toBe(4); // Thu 1 Jan 1970
    expect(weekday(20795)).toBe(2); // Tue 8 Dec 2026
  });
  it('runs Saturday to Friday', () => {
    const w = weekRange(20795);
    expect(fromEpochDay(w.start)).toEqual({ year: 2026, month: 12, day: 5 });
    expect(weekday(w.start)).toBe(6);
    expect(fromEpochDay(w.end)).toEqual({ year: 2026, month: 12, day: 11 });
  });
  it('a Saturday starts its own week, a Friday ends it', () => {
    const sat = toEpochDay(2026, 12, 5);
    expect(weekRange(sat).start).toBe(sat);
    const fri = toEpochDay(2026, 12, 11);
    expect(weekRange(fri).end).toBe(fri);
  });
});

describe('month and year ranges', () => {
  it('covers whole months including February in leap years', () => {
    const feb = monthRange(2028, 2);
    expect(feb.end - feb.start + 1).toBe(29);
    const dec = monthRange(2026, 12);
    expect(fromEpochDay(dec.start).day).toBe(1);
    expect(fromEpochDay(dec.end).day).toBe(31);
    expect(yearRange(2026).end - yearRange(2026).start + 1).toBe(365);
  });
  it('steps months across year boundaries', () => {
    expect(addMonths(2026, 12, 1)).toEqual({ year: 2027, month: 1 });
    expect(addMonths(2026, 1, -1)).toEqual({ year: 2025, month: 12 });
    expect(addMonths(2026, 6, -18)).toEqual({ year: 2024, month: 12 });
  });
});

describe('labels', () => {
  const now = toEpochDay(2026, 12, 10);
  it('formats days', () => {
    expect(formatDay(20795, now)).toBe('Tue, 8 Dec');
    expect(formatDay(toEpochDay(2025, 12, 8), now)).toBe('Mon, 8 Dec 2025');
    expect(relativeDayLabel(now, now)).toBe('Today');
    expect(relativeDayLabel(now - 1, now)).toBe('Yesterday');
  });
  it('formats ranges', () => {
    expect(formatRange(weekRange(20795))).toBe('5 Dec – 11 Dec 2026');
    expect(formatRange({ start: toEpochDay(2026, 12, 26), end: toEpochDay(2027, 1, 1) })).toBe('26 Dec 2026 – 1 Jan 2027');
  });
});

describe('calendar grid (Saturday start)', () => {
  it('starts December 2026 on its Tuesday the 1st, in the 4th column', () => {
    const g = monthGrid(2026, 12);
    expect(weekdayHeaders()).toEqual(['Sat', 'Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri']);
    expect(g[0]).toEqual([null, null, null, toEpochDay(2026, 12, 1), toEpochDay(2026, 12, 2), toEpochDay(2026, 12, 3), toEpochDay(2026, 12, 4)]);
    expect(g.flat().filter((d) => d !== null)).toHaveLength(31);
    expect(g.every((w) => w.length === 7)).toBe(true);
    expect(g.at(-1)!.at(-1)).toBeNull(); // 31 Dec is a Thursday
  });

  it('has no empty first row when the month starts on a Saturday', () => {
    // 1 August 2026 is a Saturday
    expect(monthGrid(2026, 8)[0]![0]).toBe(toEpochDay(2026, 8, 1));
  });
});

describe('formatMoment', () => {
  const now = new Date(2026, 11, 10, 18, 0);
  it('says today, yesterday or the day, with a 12-hour time', () => {
    expect(formatMoment(new Date(2026, 11, 10, 15, 42).getTime(), now)).toBe('Today, 3:42 PM');
    expect(formatMoment(new Date(2026, 11, 9, 0, 5).getTime(), now)).toBe('Yesterday, 12:05 AM');
    expect(formatMoment(new Date(2026, 11, 8, 12, 0).getTime(), now)).toBe('Tue, 8 Dec, 12:00 PM');
  });
});
