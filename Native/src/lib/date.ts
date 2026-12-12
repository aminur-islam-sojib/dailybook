/**
 * Dates are stored as "epoch days": whole days since 1 Jan 1970 in the
 * user's local calendar (not UTC instants). A day is just an integer, so
 * months and weeks are simple BETWEEN ranges and there are no time-zone bugs.
 */
export type EpochDay = number;
export type DayRange = { start: EpochDay; end: EpochDay }; // both inclusive

const MS_PER_DAY = 86_400_000;
export const MONTHS_SHORT = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
export const MONTHS_LONG = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];
export const WEEKDAYS_SHORT = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];

/** Weeks start on Saturday (decided 10 Dec 2026). 0 = Sunday … 6 = Saturday. */
export const WEEK_START = 6;

export function toEpochDay(year: number, month: number, day: number): EpochDay {
  // month is 1–12
  return Math.floor(Date.UTC(year, month - 1, day) / MS_PER_DAY);
}

export function fromEpochDay(d: EpochDay): { year: number; month: number; day: number } {
  const date = new Date(d * MS_PER_DAY);
  return { year: date.getUTCFullYear(), month: date.getUTCMonth() + 1, day: date.getUTCDate() };
}

/** Today's epoch day in the phone's local time zone. */
export function today(now: Date = new Date()): EpochDay {
  return toEpochDay(now.getFullYear(), now.getMonth() + 1, now.getDate());
}

/** 0 = Sunday … 6 = Saturday. 1 Jan 1970 was a Thursday. */
export function weekday(d: EpochDay): number {
  return (((d + 4) % 7) + 7) % 7;
}

export function daysInMonth(year: number, month: number): number {
  return new Date(Date.UTC(year, month, 0)).getUTCDate();
}

export function monthRange(year: number, month: number): DayRange {
  return { start: toEpochDay(year, month, 1), end: toEpochDay(year, month, daysInMonth(year, month)) };
}

export function yearRange(year: number): DayRange {
  return { start: toEpochDay(year, 1, 1), end: toEpochDay(year, 12, 31) };
}

/** The Saturday → Friday week that contains d. */
export function weekRange(d: EpochDay, weekStart: number = WEEK_START): DayRange {
  const start = d - ((weekday(d) - weekStart + 7) % 7);
  return { start, end: start + 6 };
}

export function addMonths(year: number, month: number, delta: number): { year: number; month: number } {
  const index = year * 12 + (month - 1) + delta;
  return { year: Math.floor(index / 12), month: (((index % 12) + 12) % 12) + 1 };
}

/** "Tue, 8 Dec" — adds the year when it isn't the current one. */
export function formatDay(d: EpochDay, current: EpochDay = today()): string {
  const { year, month, day } = fromEpochDay(d);
  const base = `${WEEKDAYS_SHORT[weekday(d)]}, ${day} ${MONTHS_SHORT[month - 1]}`;
  return year === fromEpochDay(current).year ? base : `${base} ${year}`;
}

/** "Today", "Yesterday" or formatDay(). */
export function relativeDayLabel(d: EpochDay, current: EpochDay = today()): string {
  if (d === current) return 'Today';
  if (d === current - 1) return 'Yesterday';
  return formatDay(d, current);
}

/** "5 Dec – 11 Dec 2026", "28 Nov – 4 Dec 2026", "27 Dec 2026 – 2 Jan 2027". */
export function formatRange({ start, end }: DayRange): string {
  const a = fromEpochDay(start);
  const b = fromEpochDay(end);
  const left = `${a.day} ${MONTHS_SHORT[a.month - 1]}${a.year !== b.year ? ` ${a.year}` : ''}`;
  return `${left} – ${b.day} ${MONTHS_SHORT[b.month - 1]} ${b.year}`;
}

/**
 * Calendar page for a month: weeks of 7 cells starting on the week-start day
 * (Saturday). Cells outside the month are null.
 */
export function monthGrid(year: number, month: number, weekStart: number = WEEK_START): (EpochDay | null)[][] {
  const { start, end } = monthRange(year, month);
  const lead = (weekday(start) - weekStart + 7) % 7;
  const cells: (EpochDay | null)[] = Array.from({ length: lead }, () => null);
  for (let d = start; d <= end; d++) cells.push(d);
  while (cells.length % 7 !== 0) cells.push(null);
  const weeks: (EpochDay | null)[][] = [];
  for (let i = 0; i < cells.length; i += 7) weeks.push(cells.slice(i, i + 7));
  return weeks;
}

/** Weekday names in calendar order, starting on the week-start day. */
export function weekdayHeaders(weekStart: number = WEEK_START): string[] {
  return Array.from({ length: 7 }, (_, i) => WEEKDAYS_SHORT[(weekStart + i) % 7]!);
}

/** "Today, 3:42 PM", "Yesterday, 9:05 AM", "Tue, 8 Dec, 11:30 PM" (local time). */
export function formatMoment(ms: number, now: Date = new Date()): string {
  const at = new Date(ms);
  const h = at.getHours();
  const time = `${h % 12 === 0 ? 12 : h % 12}:${String(at.getMinutes()).padStart(2, '0')} ${h < 12 ? 'AM' : 'PM'}`;
  return `${relativeDayLabel(today(at), today(now))}, ${time}`;
}
