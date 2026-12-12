import { beforeEach, describe, expect, it, vi } from 'vitest';

import { buildImportRows } from '@/lib/coinpie';
import { toEpochDay } from '@/lib/date';
import { sampleBackup } from '@/lib/testing/sampleBackup';

import { createTestDatabase } from './testing/nodeSqlite';

const t = createTestDatabase();
vi.mock('./client', () => ({ db: t.db }));
const l = await import('./loans');
const q = await import('./queries');
const { importRows } = await import('./importBackup');

const day = toEpochDay(2026, 12, 10);
const BDT = 'BDT';

beforeEach(() => {
  t.raw.exec('DELETE FROM loan_entries; DELETE FROM people; DELETE FROM entries; DELETE FROM categories;');
});

describe('people and balances', () => {
  it('two Ronys from a backup become one person with one balance', () => {
    const rows = buildImportRows(sampleBackup(), { mergeSameNamePeople: true, keepLoanCategoryEntries: true, currency: BDT });
    importRows(t.executor, rows, 'replace', 1);
    const list = l.listPeople();
    const rony = list.filter((p) => p.name.toLowerCase() === 'rony');
    expect(rony).toHaveLength(1);
    // The sample lends Rony 1,000 + 2,000 and gets 500 back, like the real backup.
    const loans = t.raw.prepare('SELECT dir, amount FROM loan_entries WHERE person_id = ?').all(rony[0]!.id) as { dir: string; amount: number }[];
    const expected = loans.reduce((s, r) => s + (r.dir === 'GAVE' ? r.amount : -r.amount), 0);
    expect(rony[0]!.balances).toEqual([{ currency: BDT, balance: expected }]);
    expect(q.loanBalances(BDT).find((b) => b.personId === rony[0]!.id)?.balance).toBe(expected);
  });

  it('open people come first, settled ones after', () => {
    const a = l.createPerson('Anik');
    const b = l.createPerson('Bithi');
    const c = l.createPerson('Chandni');
    l.addLoan({ personId: a, dir: 'GAVE', amount: 500, currency: BDT, epochDay: day - 5, note: null });
    l.addLoan({ personId: a, dir: 'GOT', amount: 500, currency: BDT, epochDay: day - 4, note: null });
    l.addLoan({ personId: c, dir: 'GOT', amount: 900, currency: BDT, epochDay: day, note: null });
    const list = l.listPeople();
    expect(list.map((p) => p.name)).toEqual(['Chandni', 'Anik', 'Bithi']);
    expect(list[0]!.balances).toEqual([{ currency: BDT, balance: -900 }]);
    expect(list[1]!.balances).toEqual([]); // settled
    expect(list[2]).toMatchObject({ records: 0, lastDay: null });
    expect(l.owedTotals(BDT)).toEqual({ toGet: 0, toGive: 900 });
    void b;
  });

  it('keeps currencies apart', () => {
    const a = l.createPerson('Anik');
    l.addLoan({ personId: a, dir: 'GAVE', amount: 250000, currency: BDT, epochDay: day, note: null });
    l.addLoan({ personId: a, dir: 'GAVE', amount: 2000, currency: 'USD', epochDay: day, note: null });
    expect(l.listPeople()[0]!.balances).toEqual([
      { currency: BDT, balance: 250000 },
      { currency: 'USD', balance: 2000 },
    ]);
    expect(l.owedTotals('USD')).toEqual({ toGet: 2000, toGive: 0 });
  });

  it('names are unique, ignoring case and spaces', () => {
    l.createPerson('Rony');
    expect(() => l.createPerson(' rony ')).toThrow(l.LoanError);
    expect(() => l.createPerson('  ')).toThrow(l.LoanError);
    const id = l.createPerson('Nafis', ' 017 ');
    expect(l.getPerson(id)).toMatchObject({ name: 'Nafis', phone: '017' });
    expect(() => l.updatePerson(id, 'RONY', null)).toThrow(l.LoanError);
    l.updatePerson(id, 'nafis', null); // own name, other case: fine
    expect(l.findPersonByName('NAFIS')?.id).toBe(id);
  });
});

describe('history', () => {
  it('names each record from your side and keeps a running balance', () => {
    const a = l.createPerson('Anik');
    const add = (dir: 'GAVE' | 'GOT', amount: number, d: number) => l.addLoan({ personId: a, dir, amount, currency: BDT, epochDay: d, note: null }, d);
    add('GAVE', 1000, day - 3); // you lent 1000        -> +1000
    add('GOT', 400, day - 2); //   they paid back 400    -> +600
    add('GOT', 1000, day - 1); //  paid back 600, rest borrowed -> -400
    add('GAVE', 400, day); //      you paid back 400     -> 0
    const h = l.personHistory(a);
    expect(h.map((r) => [r.kind, r.balanceAfter])).toEqual([
      ['youRepaid', 0],
      ['repaidToYou', -400],
      ['repaidToYou', 600],
      ['lent', 1000],
    ]);
    expect(l.kindOf('GOT', 0)).toBe('borrowed');
  });
});

describe('records', () => {
  it('add, edit, delete and undo', () => {
    const a = l.createPerson('Anik');
    const id = l.addLoan({ personId: a, dir: 'GAVE', amount: 1000, currency: BDT, epochDay: day, note: '  lunch  ' });
    expect(l.getLoan(id)).toMatchObject({ note: 'lunch', amount: 1000 });
    const before = l.getLoan(id)!;
    l.updateLoan(id, { personId: a, dir: 'GAVE', amount: 1500, currency: BDT, epochDay: day, note: '' });
    expect(l.getLoan(id)).toMatchObject({ amount: 1500, note: null });
    l.revertLoan(before);
    expect(l.getLoan(id)).toEqual(before);
    const removed = l.deleteLoan(id)!;
    expect(l.getLoan(id)).toBeUndefined();
    l.restoreLoan(removed);
    expect(l.getLoan(id)).toEqual(before);
  });

  it('refuses a zero amount or a missing person', () => {
    const a = l.createPerson('Anik');
    expect(() => l.addLoan({ personId: a, dir: 'GAVE', amount: 0, currency: BDT, epochDay: day, note: null })).toThrow(l.LoanError);
    expect(() => l.addLoan({ personId: 999, dir: 'GAVE', amount: 5, currency: BDT, epochDay: day, note: null })).toThrow(l.LoanError);
  });

  it('settle up brings one currency to zero, either way', () => {
    const a = l.createPerson('Anik');
    l.addLoan({ personId: a, dir: 'GAVE', amount: 250000, currency: BDT, epochDay: day - 9, note: null });
    l.addLoan({ personId: a, dir: 'GOT', amount: 3000, currency: 'USD', epochDay: day - 9, note: null });
    const id = l.settleUp(a, BDT, day)!;
    expect(l.getLoan(id)).toMatchObject({ dir: 'GOT', amount: 250000, note: 'Settled up' });
    expect(l.personBalances(a).find((b) => b.currency === BDT)?.balance).toBe(0);
    expect(l.settleUp(a, BDT, day)).toBeNull();
    l.settleUp(a, 'USD', day);
    expect(l.listPeople()[0]!.balances).toEqual([]);
  });

  it('deleting a person removes their records; undo brings all back', () => {
    const a = l.createPerson('Anik');
    l.addLoan({ personId: a, dir: 'GAVE', amount: 1000, currency: BDT, epochDay: day, note: null });
    const saved = l.deletePerson(a)!;
    expect(l.listPeople()).toEqual([]);
    expect(l.owedTotals(BDT).toGet).toBe(0);
    l.undeletePerson(saved);
    expect(l.listPeople()[0]).toMatchObject({ name: 'Anik', balances: [{ currency: BDT, balance: 1000 }] });
  });

  it('loans move Home\'s balance but never its expenses', () => {
    const a = l.createPerson('Anik');
    l.addLoan({ personId: a, dir: 'GAVE', amount: 1000, currency: BDT, epochDay: day, note: null });
    const s = q.periodSummary(BDT, { start: day, end: day });
    expect(s).toMatchObject({ expense: 0, lent: 1000, balance: -1000 });
  });
});
