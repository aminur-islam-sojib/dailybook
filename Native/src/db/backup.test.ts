import { describe, expect, it } from 'vitest';

import { parseDaybookBackup, serializeBackup } from '@/lib/backup';
import { buildImportRows } from '@/lib/coinpie';
import { sampleBackup } from '@/lib/testing/sampleBackup';

import { createBackup, readBackupData, readLastBackup, recordBackup, restoreBackup, wipeAllData } from './backup';
import { importRows } from './importBackup';
import { createTestDatabase } from './testing/nodeSqlite';

type T = ReturnType<typeof createTestDatabase>;

const TABLES = ['accounts', 'categories', 'entries', 'people', 'loan_entries', 'transfers', 'adjustments'] as const;

/** Every row of every table exactly as SQLite stores it. */
function dump(t: T) {
  return Object.fromEntries(TABLES.map((name) => [name, t.raw.prepare(`SELECT * FROM ${name} ORDER BY id`).all()]));
}

/** Varied data: imported rows plus the things the app itself creates. */
function fillWithData(t: T) {
  importRows(t.executor, buildImportRows(sampleBackup(), { mergeSameNamePeople: true, keepLoanCategoryEntries: true, currency: 'BDT' }), 'replace', 1);
  t.raw.exec(`
    UPDATE categories SET archived_at = 1700000000000 WHERE name = 'Mystery';
    INSERT INTO categories (name, type, icon, is_emoji, color, position, created_at) VALUES ('Mystery', 'EXPENSE', '🎁', 1, '#9B5DE5', 9, 5);
    INSERT INTO entries (amount, currency, category_id, epoch_day, note, created_at, updated_at)
      VALUES (12345, 'USD', 1, 20800, 'Taxi — "airport" ✈️ ৳', 200, 300);
    INSERT INTO entries (amount, currency, category_id, epoch_day, note, created_at, updated_at)
      VALUES (7, 'JPY', 1, -3, NULL, 201, 201);
    INSERT INTO people (name, phone, created_at) VALUES ('Tania', '+880 1711-000000', 40);
    INSERT INTO loan_entries (person_id, dir, amount, currency, epoch_day, note, created_at)
      VALUES ((SELECT id FROM people WHERE name = 'Tania'), 'GOT', 99, 'EUR', 20801, 'Settled up', 41);
    DELETE FROM entries WHERE id = 2;
    INSERT INTO accounts (id, name, kind, icon, color, position, created_at) VALUES (2, 'bKash', 'MOBILE', 'cellphone', '#E2136E', 2, 50);
    INSERT INTO accounts (id, name, kind, icon, color, position, archived_at, created_at) VALUES (3, 'Old bank', 'BANK', 'bank', '#2F80ED', 3, 60, 51);
    UPDATE entries SET account_id = 2 WHERE id % 3 = 0;
    UPDATE loan_entries SET account_id = 3 WHERE id = (SELECT MIN(id) FROM loan_entries);
    INSERT INTO entries (amount, currency, category_id, account_id, epoch_day, note, created_at, updated_at)
      VALUES (1850, 'BDT', 1, 2, 20802, 'Transfer fee: bKash → Cash', 70, 70);
    INSERT INTO transfers (from_account_id, to_account_id, amount, currency, epoch_day, note, fee_entry_id, created_at, updated_at)
      VALUES (2, 1, 100000, 'BDT', 20802, NULL, (SELECT MAX(id) FROM entries), 70, 70);
    INSERT INTO transfers (from_account_id, to_account_id, amount, currency, epoch_day, note, created_at, updated_at)
      VALUES (1, 3, 500, 'BDT', 20803, 'ATM', 71, 72);
    INSERT INTO adjustments (account_id, amount, currency, epoch_day, note, created_at) VALUES (2, -4200, 'BDT', 20804, NULL, 80);
  `);
}

describe('backup and restore', () => {
  it('export -> wipe -> restore gives identical data', () => {
    const t = createTestDatabase();
    fillWithData(t);
    const before = dump(t);

    const text = serializeBackup(createBackup(t.executor, { mainCurrency: 'BDT', themeMode: 'dark', textScale: 1.15 }, 1234));
    wipeAllData(t.executor, 777);
    expect(dump(t)).toEqual({
      accounts: [{ id: 1, name: 'Cash', kind: 'CASH', icon: 'cash', color: '#1FA37A', position: 1, archived_at: null, created_at: 777 }],
      categories: [],
      entries: [],
      people: [],
      loan_entries: [],
      transfers: [],
      adjustments: [],
    });

    const parsed = parseDaybookBackup(text);
    if (!parsed.ok) throw new Error(parsed.error);
    restoreBackup(t.executor, parsed.backup);

    expect(dump(t)).toEqual(before);
    expect(parsed.backup.settings).toEqual({ mainCurrency: 'BDT', themeMode: 'dark', textScale: 1.15 });
    expect(parsed.backup.exportedAt).toBe(1234);
  });

  it('restores into a fresh database (a new phone) with the same ids', () => {
    const a = createTestDatabase();
    fillWithData(a);
    const text = serializeBackup(createBackup(a.executor, {}));

    const b = createTestDatabase();
    b.raw.exec("INSERT INTO categories (name, type, icon, color, position, created_at) VALUES ('Food', 'EXPENSE', 'x', '#000000', 1, 1)");
    const parsed = parseDaybookBackup(text);
    if (!parsed.ok) throw new Error(parsed.error);
    restoreBackup(b.executor, parsed.backup);
    expect(dump(b)).toEqual(dump(a));
    expect(readBackupData(b.executor)).toEqual(readBackupData(a.executor));
  });

  it('new rows after a restore get fresh ids', () => {
    const t = createTestDatabase();
    fillWithData(t);
    const backup = createBackup(t.executor, {});
    wipeAllData(t.executor);
    restoreBackup(t.executor, backup);
    const maxId = Math.max(...backup.entries.map((e) => e.id));
    t.raw.exec("INSERT INTO entries (amount, currency, category_id, epoch_day, created_at, updated_at) VALUES (1, 'BDT', 1, 1, 1, 1)");
    const last = t.raw.prepare('SELECT MAX(id) AS id FROM entries').get() as { id: number };
    expect(last.id).toBeGreaterThan(maxId);
  });

  it('a failed restore changes nothing', () => {
    const t = createTestDatabase();
    fillWithData(t);
    const before = dump(t);
    const broken = createBackup(t.executor, {});
    broken.entries.push({ ...broken.entries[0]!, id: 999, categoryId: 4242 }); // no such category
    expect(() => restoreBackup(t.executor, broken)).toThrow();
    expect(dump(t)).toEqual(before);
  });

  it('restores a format-1 file (before accounts) with everything in Cash', () => {
    const t = createTestDatabase();
    fillWithData(t);
    const { accounts: _a, transfers: _t, adjustments: _j, ...v1 } = createBackup(t.executor, {}, 5);
    const old = {
      ...v1,
      format: 1,
      entries: v1.entries.filter((e) => e.note?.startsWith('Transfer fee') !== true).map(({ accountId: _x, ...e }) => e),
      loanEntries: v1.loanEntries.map(({ accountId: _x, ...l }) => l),
    };
    const parsed = parseDaybookBackup(JSON.stringify(old));
    if (!parsed.ok) throw new Error(parsed.error);
    restoreBackup(t.executor, parsed.backup);
    expect(t.raw.prepare('SELECT id, name FROM accounts').all()).toEqual([{ id: 1, name: 'Cash' }]);
    expect(t.raw.prepare('SELECT DISTINCT account_id FROM entries UNION SELECT DISTINCT account_id FROM loan_entries').all()).toEqual([
      { account_id: 1 },
    ]);
    expect(t.raw.prepare('SELECT count(*) AS n FROM transfers').get()).toEqual({ n: 0 });
  });

  it('a CoinPie replace-import clears transfers and corrections but keeps the accounts', () => {
    const t = createTestDatabase();
    fillWithData(t);
    importRows(t.executor, buildImportRows(sampleBackup(), { mergeSameNamePeople: true, keepLoanCategoryEntries: true, currency: 'BDT' }), 'replace', 1);
    expect(t.raw.prepare('SELECT count(*) AS n FROM transfers').get()).toEqual({ n: 0 });
    expect(t.raw.prepare('SELECT count(*) AS n FROM adjustments').get()).toEqual({ n: 0 });
    expect(t.raw.prepare('SELECT count(*) AS n FROM accounts').get()).toEqual({ n: 3 });
    expect(t.raw.prepare('SELECT DISTINCT account_id FROM entries').all()).toEqual([{ account_id: 1 }]);
  });

  it('remembers the last backup', () => {
    const t = createTestDatabase();
    expect(readLastBackup(t.executor)).toBeNull();
    recordBackup(t.executor, { at: 5, fileName: 'a.json', folder: 'Download', entries: 3 });
    recordBackup(t.executor, { at: 6, fileName: 'b.json', folder: 'Download', entries: 4 });
    expect(readLastBackup(t.executor)).toEqual({ at: 6, fileName: 'b.json', folder: 'Download', entries: 4 });
  });
});
