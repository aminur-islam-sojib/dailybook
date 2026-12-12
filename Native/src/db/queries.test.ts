import { beforeAll, describe, expect, it, vi } from 'vitest';

import { monthRange, toEpochDay } from '@/lib/date';

import { createTestDatabase } from './testing/nodeSqlite';

const t = createTestDatabase();
vi.mock('./client', () => ({ db: t.db }));
const q = await import('./queries');

const d = (day: number, month = 12) => toEpochDay(2026, month, day);

beforeAll(() => {
  const now = Date.now();
  t.raw.exec(`
    INSERT INTO categories (id, name, type, icon, color, position, created_at) VALUES
      (1, 'Food', 'EXPENSE', 'silverware-fork-knife', '#FF5A1F', 1, ${now}),
      (2, 'Transport', 'EXPENSE', 'bus', '#2F80ED', 2, ${now}),
      (3, 'Old', 'EXPENSE', 'bus', '#000000', 3, ${now}),
      (11, 'Salary', 'INCOME', 'cash', '#1FA37A', 1, ${now});
    UPDATE categories SET archived_at = ${now} WHERE id = 3;
    INSERT INTO people (id, name, created_at) VALUES (1, 'Rony', ${now}), (2, 'Nafis', ${now}), (3, 'Settled', ${now});
  `);
  const ins = t.raw.prepare(
    'INSERT INTO entries (amount, currency, category_id, epoch_day, note, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)',
  );
  ins.run(47000, 'BDT', 1, d(8), 'Lunch', 3, 3);
  ins.run(11000, 'BDT', 2, d(7), null, 2, 2);
  ins.run(5000, 'BDT', 1, d(1), null, 1, 1);
  ins.run(2000, 'BDT', 3, d(2), null, 4, 4); // archived category still counts
  ins.run(999, 'USD', 1, d(8), null, 5, 5); // other currency
  ins.run(7000, 'BDT', 1, d(30, 11), null, 6, 6); // November
  ins.run(2200000, 'BDT', 11, d(8), null, 7, 7); // income
  ins.run(100000, 'BDT', 11, d(3, 11), null, 8, 8); // November income
  const loan = t.raw.prepare(
    'INSERT INTO loan_entries (person_id, dir, amount, currency, epoch_day, created_at) VALUES (?, ?, ?, ?, ?, ?)',
  );
  loan.run(1, 'GAVE', 300000, 'BDT', d(11, 11), 1); // November: lent ৳3,000
  loan.run(1, 'GOT', 50000, 'BDT', d(5), 2); // December: paid back ৳500
  loan.run(2, 'GAVE', 6000, 'BDT', d(10), 3); // December: lent ৳60
  loan.run(3, 'GAVE', 1000, 'BDT', d(1), 4);
  loan.run(3, 'GOT', 1000, 'BDT', d(2), 5); // settled
});

describe('totalsByCategory', () => {
  it('sums one month, one currency, one type, biggest first', () => {
    const rows = q.totalsByCategory('EXPENSE', 'BDT', monthRange(2026, 12));
    expect(rows.map((r) => [r.name, r.total])).toEqual([
      ['Food', 52000],
      ['Transport', 11000],
      ['Old', 2000],
    ]);
    expect(rows[0]!.isEmoji).toBe(false);
  });
  it('keeps currencies separate and handles income', () => {
    expect(q.totalsByCategory('EXPENSE', 'USD', monthRange(2026, 12)).map((r) => r.total)).toEqual([999]);
    expect(q.totalsByCategory('INCOME', 'BDT', monthRange(2026, 12)).map((r) => r.total)).toEqual([2200000]);
  });
});

describe('periodSummary', () => {
  it('counts loans in the balance and carries over earlier months', () => {
    const s = q.periodSummary('BDT', monthRange(2026, 12));
    expect(s.income).toBe(2200000);
    expect(s.expense).toBe(47000 + 11000 + 5000 + 2000);
    expect(s.lent).toBe(6000 + 1000);
    expect(s.gotBack).toBe(50000 + 1000);
    // November: +100000 income − 7000 expense − 300000 lent
    expect(s.carriedOver).toBe(100000 - 7000 - 300000);
    expect(s.balance).toBe(s.carriedOver + s.income - s.expense - s.lent + s.gotBack);
  });
  it('is all zero for an empty month', () => {
    expect(q.periodSummary('BDT', monthRange(2026, 10))).toEqual({
      income: 0, expense: 0, lent: 0, gotBack: 0, adjusted: 0, carriedOver: 0, balance: 0,
    });
  });
});

describe('recentEntries', () => {
  it('lists the 7 days ending on a day, newest first, with category details', () => {
    const rows = q.recentEntries('BDT', d(8));
    // 8 Dec back to 2 Dec: 1 Dec is the eighth day, so it is left out.
    expect(rows.map((r) => r.amount)).toEqual([2200000, 47000, 11000, 2000]);
    expect(rows[1]).toMatchObject({ categoryName: 'Food', type: 'EXPENSE', note: 'Lunch' });
  });
  it('crosses into the previous month', () => {
    expect(q.recentEntries('BDT', d(2)).map((r) => r.amount)).toEqual([2000, 5000, 7000]);
  });
});

describe('closingBalances', () => {
  it('runs the balance day by day, loans included, and ends at the month balance', () => {
    const before = 100000 - 7000 - 300000; // November
    const b = q.closingBalances('BDT', monthRange(2026, 12));
    expect(b.get(d(1))).toBe(before - 5000 - 1000);
    expect(b.get(d(2))).toBe(before - 5000 - 1000 - 2000 + 1000);
    expect(b.has(d(3))).toBe(false);
    expect(b.get(d(10))).toBe(q.periodSummary('BDT', monthRange(2026, 12)).balance);
  });
});

describe('dayStats', () => {
  it("sums one day and averages the week before's spending", () => {
    expect(q.dayStats('BDT', d(8))).toEqual({
      expense: 47000,
      income: 2200000,
      count: 2,
      // 1–7 Dec: 11000 + 5000 + 2000
      weekAverage: Math.round(18000 / 7),
    });
  });
  it('is zero for an empty day and keeps currencies apart', () => {
    expect(q.dayStats('BDT', d(20))).toEqual({ expense: 0, income: 0, count: 0, weekAverage: 0 });
    expect(q.dayStats('USD', d(8))).toMatchObject({ expense: 999, count: 1 });
  });
});

describe('loanBalances', () => {
  it('nets each person, biggest first, hiding settled people', () => {
    expect(q.loanBalances('BDT').map((r) => [r.name, r.balance])).toEqual([
      ['Rony', 250000],
      ['Nafis', 6000],
    ]);
  });
});

describe('currenciesInUse', () => {
  it('puts the main currency first', () => {
    expect(q.currenciesInUse('BDT')).toEqual(['BDT', 'USD']);
    expect(q.currenciesInUse('EUR')).toEqual(['EUR', 'BDT', 'USD']);
  });
});

describe('activeCategories', () => {
  it('hides archived categories and keeps order', () => {
    expect(q.activeCategories('EXPENSE').map((r) => r.name)).toEqual(['Food', 'Transport']);
  });
  it('blocks duplicate active names but allows reusing an archived name', () => {
    const add = (name: string) =>
      t.raw.exec(`INSERT INTO categories (name, type, icon, color, position, created_at) VALUES ('${name}','EXPENSE','x','#000000',9,1)`);
    expect(() => add('Food')).toThrow(/UNIQUE/);
    add('Old');
  });
});

describe('statistics', () => {
  const dec = monthRange(2026, 12);

  it('per-day totals add up to the same totals Home shows', () => {
    const byDay = q.dailyTotals('EXPENSE', 'BDT', dec);
    expect(byDay.get(d(8))).toBe(47000);
    const sum = [...byDay.values()].reduce((a, b) => a + b, 0);
    expect(sum).toBe(q.periodSummary('BDT', dec).expense);
    expect(q.typeTotal('EXPENSE', 'BDT', dec)).toEqual({ total: q.periodSummary('BDT', dec).expense, count: 4 });
    expect(q.typeTotal('INCOME', 'BDT', dec).total).toBe(q.periodSummary('BDT', dec).income);
    const byCategory = q.totalsByCategory('EXPENSE', 'BDT', dec).reduce((a, r) => a + r.total, 0);
    expect(byCategory).toBe(sum);
  });

  it('one category, including an archived one', () => {
    expect(q.typeTotal('EXPENSE', 'BDT', dec, 1)).toEqual({ total: 52000, count: 2 });
    expect(q.typeTotal('EXPENSE', 'BDT', dec, 3)).toEqual({ total: 2000, count: 1 });
    expect([...q.dailyTotals('EXPENSE', 'BDT', dec, 1).keys()].sort()).toEqual([d(1), d(8)]);
    expect(q.categoryEntries(1, 'BDT', dec).map((e) => e.amount)).toEqual([47000, 5000]);
    expect(q.categoryEntries(1, 'USD', dec).map((e) => e.amount)).toEqual([999]);
  });
});
