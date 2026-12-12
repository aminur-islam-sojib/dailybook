/// <reference types="node" />
import { readFileSync } from 'node:fs';
import { DatabaseSync } from 'node:sqlite';

import { beforeEach, describe, expect, it, vi } from 'vitest';

import { toEpochDay } from '@/lib/date';

import { createTestDatabase } from './testing/nodeSqlite';

let t = createTestDatabase();
vi.mock('./client', () => ({
  get db() {
    return t.db;
  },
}));
const a = await import('./accounts');
const q = await import('./queries');
const e = await import('./entries');
const l = await import('./loans');

const d = (day: number) => toEpochDay(2026, 12, day);
const DEC = { start: d(1), end: d(31) };
const balances = (upTo = d(31), currency = 'BDT') =>
  Object.fromEntries(q.accountBalances(currency, upTo).map((r) => [r.name, r.balance]));

let food: number;
let salary: number;
beforeEach(() => {
  t = createTestDatabase();
  t.raw.exec(`
    INSERT INTO categories (id, name, type, icon, color, position, created_at) VALUES
      (1, 'Food', 'EXPENSE', 'food', '#FF5A1F', 1, 1),
      (2, 'Salary', 'INCOME', 'cash', '#1FA37A', 1, 1);
  `);
  food = 1;
  salary = 2;
});

const bkash = () => a.createAccount({ name: 'bKash', kind: 'MOBILE', icon: 'cellphone', color: '#E2136E' }, 10);

describe('migration', () => {
  it('starts with Cash, and new rows land in it', () => {
    expect(a.listActiveAccounts()).toMatchObject([{ id: 1, name: 'Cash', kind: 'CASH' }]);
    e.addEntry({ categoryId: food, amount: 500, currency: 'BDT', epochDay: d(1), note: null });
    expect(e.getEntry(1)!.accountId).toBe(1);
  });

  it('moves rows made before accounts into Cash, keeping ids, like on the phone', () => {
    // A database as it was before migration 0001, with data, then upgraded the way
    // the app does it: foreign keys on, everything in one transaction.
    const raw = new DatabaseSync(':memory:');
    raw.exec('PRAGMA foreign_keys = ON');
    const run = (file: string) =>
      readFileSync(`drizzle/${file}`, 'utf8')
        .split('--> statement-breakpoint')
        .forEach((s) => raw.exec(s));
    run('0000_init.sql');
    raw.exec(`
      INSERT INTO categories (id, name, type, icon, color, position, created_at) VALUES (1, 'Food', 'EXPENSE', 'food', '#000000', 1, 1);
      INSERT INTO entries (id, amount, currency, category_id, epoch_day, note, created_at, updated_at) VALUES
        (4, 100, 'BDT', 1, 5, 'tea', 1, 2), (7, 200, 'USD', 1, 6, NULL, 3, 3), (9, 1, 'BDT', 1, 6, NULL, 4, 4);
      DELETE FROM entries WHERE id = 9;
      INSERT INTO people (id, name, created_at) VALUES (1, 'Rony', 1);
      INSERT INTO loan_entries (id, person_id, dir, amount, currency, epoch_day, created_at) VALUES (3, 1, 'GAVE', 50, 'BDT', 5, 1);
    `);
    raw.exec('BEGIN');
    run('0001_accounts.sql');
    raw.exec('COMMIT');

    expect(raw.prepare('SELECT id, name FROM accounts').all()).toEqual([{ id: 1, name: 'Cash' }]);
    expect(raw.prepare('SELECT id, amount, currency, account_id, note, updated_at FROM entries ORDER BY id').all()).toEqual([
      { id: 4, amount: 100, currency: 'BDT', account_id: 1, note: 'tea', updated_at: 2 },
      { id: 7, amount: 200, currency: 'USD', account_id: 1, note: null, updated_at: 3 },
    ]);
    expect(raw.prepare('SELECT id, account_id FROM loan_entries').all()).toEqual([{ id: 3, account_id: 1 }]);
    // The id counter survives: deleted id 9 is not handed out again.
    raw.exec(
      "INSERT INTO entries (amount, currency, category_id, epoch_day, created_at, updated_at) VALUES (1, 'BDT', 1, 1, 1, 1)",
    );
    expect(raw.prepare('SELECT max(id) AS id FROM entries').get()).toEqual({ id: 10 });
    expect(raw.prepare('PRAGMA foreign_key_check').all()).toEqual([]);
    expect(raw.prepare("SELECT name FROM sqlite_master WHERE name LIKE '__new%'").all()).toEqual([]);
  });
});

describe('accounts', () => {
  it('creates, renames and keeps names unique among active accounts', () => {
    const id = bkash();
    expect(a.listActiveAccounts().map((x) => [x.name, x.position])).toEqual([
      ['Cash', 1],
      ['bKash', 2],
    ]);
    expect(() => a.createAccount({ name: ' BKASH ', kind: 'MOBILE', icon: 'cellphone', color: '#000000' })).toThrow(
      /already have/,
    );
    expect(() => a.createAccount({ name: '  ', kind: 'OTHER', icon: 'cash', color: '#000000' })).toThrow(/name/);
    a.updateAccount(id, { name: 'bKash personal', kind: 'MOBILE', icon: 'cellphone', color: '#E2136E' });
    expect(a.listActiveAccounts()[1]!.name).toBe('bKash personal');
  });

  it('never removes Cash; archives used accounts; deletes unused ones', () => {
    expect(() => a.archiveAccount(1)).toThrow(/Cash/);
    expect(() => a.deleteAccount(1)).toThrow(/Cash/);

    const used = bkash();
    e.addEntry({ categoryId: food, amount: 100, currency: 'BDT', epochDay: d(2), note: null, accountId: used });
    expect(() => a.deleteAccount(used)).toThrow(/Archive/);
    a.archiveAccount(used, 99);
    expect(a.listActiveAccounts().map((x) => x.name)).toEqual(['Cash']);
    // Archived but still holding money: still listed, marked archived.
    expect(q.accountBalances('BDT', d(31))).toMatchObject([{ name: 'Cash' }, { name: 'bKash', archived: true, balance: -100 }]);
    a.restoreAccount(used);
    expect(a.listActiveAccounts().map((x) => x.name)).toEqual(['Cash', 'bKash']);

    const unused = a.createAccount({ name: 'Nagad', kind: 'MOBILE', icon: 'cellphone', color: '#F7931E' });
    const row = a.deleteAccount(unused)!;
    expect(a.listActiveAccounts().map((x) => x.name)).toEqual(['Cash', 'bKash']);
    a.undeleteAccount(row);
    expect(a.listActiveAccounts().map((x) => x.name)).toEqual(['Cash', 'bKash', 'Nagad']);
  });

  it('reorders', () => {
    const b = bkash();
    a.reorderAccounts([b, 1]);
    expect(a.listActiveAccounts().map((x) => x.name)).toEqual(['bKash', 'Cash']);
  });
});

describe('picking an account', () => {
  it('starts on the account last used for the same kind of record', () => {
    expect(a.defaultAccountId('EXPENSE')).toBe(1); // nothing yet: Cash
    const b = bkash();
    const bank = a.createAccount({ name: 'Bank', kind: 'BANK', icon: 'bank', color: '#2F80ED' });
    e.addEntry({ categoryId: salary, amount: 100, currency: 'BDT', epochDay: d(1), note: null, accountId: bank }, 1);
    e.addEntry({ categoryId: food, amount: 100, currency: 'BDT', epochDay: d(1), note: null, accountId: b }, 2);
    expect(a.defaultAccountId('INCOME')).toBe(bank);
    expect(a.defaultAccountId('EXPENSE')).toBe(b);
    // No loans yet: the last account used for anything.
    expect(a.defaultAccountId('LOAN')).toBe(b);
    l.createPerson('Rony');
    l.addLoan({ personId: 1, dir: 'GAVE', amount: 5, currency: 'BDT', epochDay: d(1), note: null, accountId: bank }, 3);
    expect(a.defaultAccountId('LOAN')).toBe(bank);
    // An archived account is never the default.
    a.archiveAccount(bank);
    expect(a.defaultAccountId('INCOME')).toBe(b);
    expect(a.defaultAccountId('LOAN')).toBe(b);
  });

  it('names the account in Recent once there is more than one', () => {
    expect(q.hasSeveralAccounts()).toBe(false);
    const b = bkash();
    e.addEntry({ categoryId: food, amount: 100, currency: 'BDT', epochDay: d(5), note: null, accountId: b });
    expect(q.hasSeveralAccounts()).toBe(true);
    expect(q.recentEntries('BDT', d(5))).toMatchObject([{ accountName: 'bKash' }]);
  });

  it('lists active accounts, plus an archived one being edited', () => {
    const b = bkash();
    a.archiveAccount(b);
    expect(a.pickerAccounts().map((x) => x.name)).toEqual(['Cash']);
    expect(a.pickerAccounts(b).map((x) => x.name)).toEqual(['Cash', 'bKash']);
    expect(a.pickerAccounts(1).map((x) => x.name)).toEqual(['Cash']);
  });
});

describe('balances', () => {
  it('adds income, expenses, loans, transfers and corrections per account', () => {
    const b = bkash();
    e.addEntry({ categoryId: salary, amount: 5000000, currency: 'BDT', epochDay: d(1), note: null, accountId: b });
    e.addEntry({ categoryId: food, amount: 20000, currency: 'BDT', epochDay: d(2), note: null });
    l.createPerson('Rony');
    l.addLoan({ personId: 1, dir: 'GAVE', amount: 50000, currency: 'BDT', epochDay: d(3), note: null, accountId: b });
    a.addTransfer({ fromAccountId: b, toAccountId: 1, amount: 1000000, currency: 'BDT', epochDay: d(4), note: null, fee: 18500 });
    a.setBalance(1, 'BDT', 1000000, d(5)); // Cash really holds ৳10,000

    expect(balances(d(3))).toEqual({ Cash: -20000, bKash: 5000000 - 50000 });
    expect(balances()).toEqual({ Cash: 1000000, bKash: 5000000 - 50000 - 1000000 - 18500 });
    // Other currencies are separate.
    expect(balances(d(31), 'USD')).toEqual({ Cash: 0, bKash: 0 });

    // All accounts together = the Home balance, every day.
    const total = Object.values(balances()).reduce((s, x) => s + x, 0);
    expect(q.periodSummary('BDT', DEC).balance).toBe(total);
    expect(q.closingBalances('BDT', DEC).get(d(5))).toBe(total);
  });

  it('counts corrections in the balance but not as income or expense', () => {
    a.setBalance(1, 'BDT', 300000, d(1));
    const s = q.periodSummary('BDT', DEC);
    expect(s).toMatchObject({ income: 0, expense: 0, adjusted: 300000, balance: 300000 });
    expect(q.periodSummary('BDT', { start: d(2), end: d(31) }).carriedOver).toBe(300000);
    expect(q.hasAnyData()).toBe(true);
    expect(q.currenciesInUse('USD')).toEqual(['USD', 'BDT']);
  });
});

describe('account page', () => {
  it('lists everything that moved money in or out of one account, newest first', () => {
    const b = bkash();
    e.addEntry({ categoryId: salary, amount: 500000, currency: 'BDT', epochDay: d(1), note: 'Dec', accountId: b }, 1);
    e.addEntry({ categoryId: food, amount: 300, currency: 'BDT', epochDay: d(2), note: null, accountId: b }, 2);
    e.addEntry({ categoryId: food, amount: 999, currency: 'BDT', epochDay: d(2), note: null }, 3); // Cash: not listed
    e.addEntry({ categoryId: food, amount: 777, currency: 'USD', epochDay: d(2), note: null, accountId: b }, 4); // USD: not listed
    l.createPerson('Rony');
    l.addLoan({ personId: 1, dir: 'GAVE', amount: 1000, currency: 'BDT', epochDay: d(3), note: null, accountId: b }, 5);
    a.addTransfer({ fromAccountId: b, toAccountId: 1, amount: 20000, currency: 'BDT', epochDay: d(4), note: 'ATM', fee: 370 }, 6);
    a.addTransfer({ fromAccountId: 1, toAccountId: b, amount: 5000, currency: 'BDT', epochDay: d(5), note: null, fee: 0 }, 7);
    a.setBalance(b, 'BDT', 480000, d(6), 8);
    e.addEntry({ categoryId: food, amount: 1, currency: 'BDT', epochDay: d(20), note: null, accountId: b }, 9); // outside the range

    const rows = q.accountActivity(b, 'BDT', { start: d(1), end: d(10) });
    expect(rows.map((r) => [r.kind, r.amount, r.title])).toEqual([
      ['correction', 480000 - (500000 - 300 - 1000 - 20000 - 370 + 5000), null],
      ['transfer-in', 5000, 'Cash'],
      ['transfer-out', -20000, 'Cash'],
      ['entry', -370, 'Fees & charges'],
      ['loan', -1000, 'Rony'],
      ['entry', -300, 'Food'],
      ['entry', 500000, 'Salary'],
    ]);
    expect(rows.find((r) => r.kind === 'loan')).toMatchObject({ dir: 'GAVE', icon: null, isEmoji: false });
    expect(rows.find((r) => r.kind === 'transfer-out')).toMatchObject({ note: 'ATM', icon: 'cash', color: '#1FA37A' });
    // The rows add up to the change in balance over the period.
    const sum = rows.reduce((s, r) => s + r.amount, 0);
    expect(q.accountBalance(b, 'BDT', d(10)) - q.accountBalance(b, 'BDT', d(0))).toBe(sum);
  });
});

describe('transfers', () => {
  it('moves money without touching income or expense; the fee is an expense from the source', () => {
    const b = bkash();
    const id = a.addTransfer(
      { fromAccountId: b, toAccountId: 1, amount: 500000, currency: 'BDT', epochDay: d(6), note: ' cash out ', fee: 9250 },
      7,
    );
    const tr = a.getTransfer(id)!;
    expect(tr).toMatchObject({ amount: 500000, fee: 9250, note: 'cash out' });
    const fee = e.getEntry(tr.feeEntryId!)!;
    expect(fee).toMatchObject({ amount: 9250, accountId: b, epochDay: d(6), note: 'Transfer fee: bKash → Cash' });
    expect(q.getCategory(fee.categoryId)).toMatchObject({ name: 'Fees & charges', type: 'EXPENSE' });
    expect(q.periodSummary('BDT', DEC)).toMatchObject({ income: 0, expense: 9250 });
    expect(balances()).toEqual({ Cash: 500000, bKash: -509250 });

    // A second fee reuses the same category.
    a.addTransfer({ fromAccountId: 1, toAccountId: b, amount: 100, currency: 'BDT', epochDay: d(7), note: null, fee: 1 });
    expect(q.activeCategories('EXPENSE').filter((c) => c.name === 'Fees & charges')).toHaveLength(1);
  });

  it('keeps the fee in step when the transfer is edited', () => {
    const b = bkash();
    const base = { fromAccountId: b, toAccountId: 1, amount: 500000, currency: 'BDT', epochDay: d(6), note: null };
    const id = a.addTransfer({ ...base, fee: 0 });
    expect(a.getTransfer(id)).toMatchObject({ feeEntryId: null, fee: 0 });

    a.updateTransfer(id, { ...base, fee: 5000 });
    const feeId = a.getTransfer(id)!.feeEntryId!;
    expect(a.getTransfer(id)!.fee).toBe(5000);

    a.updateTransfer(id, { ...base, fromAccountId: 1, toAccountId: b, epochDay: d(8), fee: 6000 });
    expect(a.getTransfer(id)!.feeEntryId).toBe(feeId);
    expect(e.getEntry(feeId)).toMatchObject({ amount: 6000, accountId: 1, epochDay: d(8), note: 'Transfer fee: Cash → bKash' });

    a.updateTransfer(id, { ...base, fee: 0 });
    expect(a.getTransfer(id)!.feeEntryId).toBeNull();
    expect(e.getEntry(feeId)).toBeUndefined();
  });

  it('deletes with its fee, and Undo brings both back', () => {
    const b = bkash();
    const id = a.addTransfer({
      fromAccountId: b,
      toAccountId: 1,
      amount: 1000,
      currency: 'BDT',
      epochDay: d(6),
      note: null,
      fee: 20,
    });
    const before = balances();
    const saved = a.deleteTransfer(id)!;
    expect(balances()).toEqual({ Cash: 0, bKash: 0 });
    a.restoreTransfer(saved);
    expect(balances()).toEqual(before);
    expect(a.getTransfer(id)!.fee).toBe(20);
  });

  it('deleting just the fee entry leaves the transfer without a fee', () => {
    const b = bkash();
    const id = a.addTransfer({
      fromAccountId: b,
      toAccountId: 1,
      amount: 1000,
      currency: 'BDT',
      epochDay: d(6),
      note: null,
      fee: 20,
    });
    e.deleteEntry(a.getTransfer(id)!.feeEntryId!);
    expect(a.getTransfer(id)).toMatchObject({ feeEntryId: null, fee: 0 });
  });

  it('starts a new transfer on the last pair used, or on the account it was opened from', () => {
    expect(a.defaultTransferPair()).toBeNull(); // only Cash
    const b = bkash();
    const bank = a.createAccount({ name: 'Bank', kind: 'BANK', icon: 'bank', color: '#2F80ED' }, 11);
    expect(a.defaultTransferPair()).toEqual({ from: b, to: 1 }); // second → first
    a.addTransfer({ fromAccountId: bank, toAccountId: b, amount: 100, currency: 'BDT', epochDay: d(6), note: null, fee: 0 }, 20);
    expect(a.defaultTransferPair()).toEqual({ from: bank, to: b });
    expect(a.defaultTransferPair(bank)).toEqual({ from: bank, to: b });
    expect(a.defaultTransferPair(1)).toEqual({ from: 1, to: b }); // first other account
    a.archiveAccount(bank);
    expect(a.defaultTransferPair()).toEqual({ from: b, to: 1 });
    expect(a.defaultTransferPair(bank)).toEqual({ from: b, to: 1 }); // archived: ignored
  });

  it('lists recent transfers with both account names', () => {
    const b = bkash();
    a.addTransfer({ fromAccountId: b, toAccountId: 1, amount: 1000, currency: 'BDT', epochDay: d(6), note: 'ATM', fee: 0 }, 7);
    a.addTransfer({ fromAccountId: b, toAccountId: 1, amount: 50, currency: 'USD', epochDay: d(6), note: null, fee: 0 }, 8);
    a.addTransfer({ fromAccountId: 1, toAccountId: b, amount: 9, currency: 'BDT', epochDay: d(1), note: null, fee: 0 }, 9);
    expect(q.recentTransfers('BDT', d(8))).toEqual([
      // 2–8 Dec
      { id: 1, amount: 1000, epochDay: d(6), at: 7, note: 'ATM', fromName: 'bKash', toName: 'Cash' },
    ]);
  });

  it('refuses nonsense', () => {
    const b = bkash();
    const ok = { fromAccountId: b, toAccountId: 1, amount: 1000, currency: 'BDT', epochDay: d(6), note: null, fee: 0 };
    expect(() => a.addTransfer({ ...ok, toAccountId: b })).toThrow(/different/);
    expect(() => a.addTransfer({ ...ok, amount: 0 })).toThrow(/more than zero/);
    expect(() => a.addTransfer({ ...ok, fee: -1 })).toThrow(/fee/);
    expect(() => a.addTransfer({ ...ok, toAccountId: 99 })).toThrow(/both accounts/);
    expect(t.raw.prepare('SELECT count(*) AS n FROM transfers').get()).toEqual({ n: 0 });
  });
});

describe('Menu → Accounts', () => {
  it('lists active accounts in order with their record counts, archived ones apart', () => {
    const b = bkash();
    const bank = a.createAccount({ name: 'Bank', kind: 'BANK', icon: 'bank', color: '#2F80ED' }, 11);
    e.addEntry({ amount: 100, currency: 'BDT', categoryId: food, accountId: b, epochDay: d(2), note: null });
    a.addTransfer({ fromAccountId: b, toAccountId: 1, amount: 5, currency: 'BDT', epochDay: d(2), note: null, fee: 0 });
    a.archiveAccount(bank);
    const { active, archived } = a.listAccounts();
    expect(active.map((x) => [x.name, x.records])).toEqual([
      ['Cash', 1],
      ['bKash', 2],
    ]);
    expect(archived.map((x) => x.name)).toEqual(['Bank']);
  });

  it('moves an account up or down', () => {
    const b = bkash();
    expect(a.moveAccount(b, -1)).toBe(true);
    expect(a.listActiveAccounts().map((x) => x.name)).toEqual(['bKash', 'Cash']);
    expect(a.moveAccount(b, -1)).toBe(false);
    expect(a.moveAccount(1, 1)).toBe(false);
  });
});

describe('first-time setup', () => {
  it('creates the ticked accounts with what they hold now, as corrections; Undo removes them', () => {
    e.addEntry({ amount: 300, currency: 'BDT', categoryId: food, epochDay: d(2), note: null }); // Cash: −300
    const [bk, , , bank] = a.ACCOUNT_PRESETS;
    const result = a.setUpAccounts(
      [
        { accountId: 1, balance: 2000 },
        { input: bk!, balance: 5000 },
        { input: bank!, balance: null },
      ],
      'BDT',
      d(10),
      50,
    );
    expect(result.accountIds).toHaveLength(2);
    expect(balances()).toEqual({ Cash: 2000, bKash: 5000, Bank: 0 });
    expect(q.periodSummary('BDT', DEC)).toMatchObject({ income: 0, expense: 300, adjusted: 7300 });

    a.undoSetUp(result);
    expect(balances()).toEqual({ Cash: -300 });
  });

  it('saves nothing if one name clashes', () => {
    bkash();
    expect(() =>
      a.setUpAccounts(
        [
          { input: a.ACCOUNT_PRESETS[3]!, balance: 10 },
          { input: a.ACCOUNT_PRESETS[0]!, balance: 10 },
        ],
        'BDT',
        d(10),
      ),
    ).toThrow(/already have/);
    expect(a.listActiveAccounts().map((x) => x.name)).toEqual(['Cash', 'bKash']);
    expect(t.raw.prepare('SELECT count(*) AS n FROM adjustments').get()).toEqual({ n: 0 });
  });
});

describe('set balance', () => {
  it('saves only the difference, on that day', () => {
    const b = bkash();
    e.addEntry({ categoryId: salary, amount: 100000, currency: 'BDT', epochDay: d(1), note: null, accountId: b });
    expect(a.setBalance(b, 'BDT', 100000, d(2))).toBeNull();
    const fix = a.setBalance(b, 'BDT', 95000, d(2), 3)!;
    expect(fix).toMatchObject({ accountId: b, amount: -5000, epochDay: d(2), createdAt: 3 });
    expect(balances()).toMatchObject({ bKash: 95000 });
    // A later entry still counts on top.
    e.addEntry({ categoryId: food, amount: 1000, currency: 'BDT', epochDay: d(3), note: null, accountId: b });
    expect(balances()).toMatchObject({ bKash: 94000 });
    // Negative balances are allowed (overdraft, credit card).
    a.setBalance(b, 'BDT', -2000, d(4));
    expect(balances()).toMatchObject({ bKash: -2000 });

    const removed = a.deleteAdjustment(fix.id)!;
    expect(balances(d(2))).toMatchObject({ bKash: 100000 });
    a.restoreAdjustment(removed);
    expect(balances(d(2))).toMatchObject({ bKash: 95000 });
  });
});
