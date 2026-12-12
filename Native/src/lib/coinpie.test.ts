import { describe, expect, it } from 'vitest';

import { buildImportRows, parseCoinPieBackup, summarizeBackup } from './coinpie';
import { sampleBackup } from './testing/sampleBackup';

describe('parseCoinPieBackup', () => {
  it('accepts a valid backup', () => {
    const r = parseCoinPieBackup(JSON.stringify(sampleBackup()));
    expect(r.ok).toBe(true);
  });
  it('explains what is wrong', () => {
    const bad = (v: unknown) => {
      const r = parseCoinPieBackup(typeof v === 'string' ? v : JSON.stringify(v));
      return r.ok ? 'ok' : r.error;
    };
    expect(bad('not json')).toMatch(/isn't valid JSON/);
    expect(bad({ app: 'Other' })).toMatch(/isn't a CoinPie backup/);
    expect(bad({ ...sampleBackup(), version: 3 })).toMatch(/version 3/);
    const b = sampleBackup();
    b.entries[0]!.categoryId = 999;
    expect(bad(b)).toMatch(/category that is missing/);
    const c = sampleBackup();
    c.loanEntries[0]!.personId = 999;
    expect(bad(c)).toMatch(/person who is missing/);
    const e = sampleBackup();
    e.entries[0]!.amount = 1.5;
    expect(bad(e)).toMatch(/damaged/);
  });
});

describe('summarizeBackup', () => {
  it('counts, totals and spots problems', () => {
    const s = summarizeBackup(sampleBackup());
    expect(s).toMatchObject({ entries: 5, categories: 8, people: 3, loans: 4, firstDay: 20759, lastDay: 20796 });
    expect(s.incomeTotal).toBe(2200000);
    expect(s.expenseTotal).toBe(12000 + 1000 + 200000 + 500);
    expect(s.duplicatePeople).toEqual([{ name: 'Rony', count: 2 }]);
    expect(s.loanCategoryEntries).toEqual({ count: 1, total: 200000 });
  });
});

describe('buildImportRows', () => {
  const opts = { mergeSameNamePeople: true, keepLoanCategoryEntries: true, currency: 'BDT' };

  it('maps icons, colours, emoji and notes', () => {
    const rows = buildImportRows(sampleBackup(), opts);
    const byKey = new Map(rows.categories.map((c) => [c.key, c]));
    expect(byKey.get(1)).toMatchObject({ icon: 'silverware-fork-knife', color: '#FF5A1F', isEmoji: false });
    expect(byKey.get(21)).toMatchObject({ icon: '☕', isEmoji: true });
    expect(byKey.get(22)!.icon).toBe('tag');
    expect(rows.entries.find((e) => e.createdAt === 101)!.note).toBe('Lunch');
    expect(rows.entries.find((e) => e.createdAt === 102)!.note).toBeNull();
    expect(rows.entries.every((e) => e.currency === 'BDT')).toBe(true);
  });

  it('merges people with the same name', () => {
    const rows = buildImportRows(sampleBackup(), opts);
    expect(rows.people.map((p) => p.name)).toEqual(['Rony', 'Nafis']);
    const ronyKey = rows.people[0]!.key;
    expect(rows.loans.filter((l) => l.personKey === ronyKey)).toHaveLength(3);
  });

  it('can keep same-name people apart', () => {
    const rows = buildImportRows(sampleBackup(), { ...opts, mergeSameNamePeople: false });
    expect(rows.people).toHaveLength(3);
  });

  it('can leave out the old Loan category', () => {
    const rows = buildImportRows(sampleBackup(), { ...opts, keepLoanCategoryEntries: false });
    expect(rows.categories.some((c) => c.name === 'Loan')).toBe(false);
    expect(rows.entries).toHaveLength(4);
  });
});
