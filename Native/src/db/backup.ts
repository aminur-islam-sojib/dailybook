import { type BackupData, BACKUP_FORMAT, type BackupSettings, type DaybookBackup, DEFAULT_CASH_ACCOUNT } from '@/lib/backup';

import type { SqlExecutor } from './executor';

/**
 * DayBook backup and restore. Works on raw SQL through SqlExecutor so the
 * tests run the exact code the phone runs.
 */

type AccountRow = {
  id: number;
  name: string;
  kind: 'CASH' | 'MOBILE' | 'BANK' | 'OTHER';
  icon: string;
  color: string;
  position: number;
  archived_at: number | null;
  created_at: number;
};
type TransferRow = {
  id: number;
  from_account_id: number;
  to_account_id: number;
  amount: number;
  currency: string;
  epoch_day: number;
  note: string | null;
  fee_entry_id: number | null;
  created_at: number;
  updated_at: number;
};
type AdjustmentRow = {
  id: number;
  account_id: number;
  amount: number;
  currency: string;
  epoch_day: number;
  note: string | null;
  created_at: number;
};
type CategoryRow = {
  id: number;
  name: string;
  type: 'EXPENSE' | 'INCOME';
  icon: string;
  is_emoji: number;
  color: string;
  position: number;
  archived_at: number | null;
  created_at: number;
};
type EntryRow = {
  id: number;
  amount: number;
  currency: string;
  category_id: number;
  account_id: number;
  epoch_day: number;
  note: string | null;
  created_at: number;
  updated_at: number;
};
type PersonRow = { id: number; name: string; phone: string | null; created_at: number };
type LoanRow = {
  id: number;
  person_id: number;
  dir: 'GAVE' | 'GOT';
  amount: number;
  currency: string;
  account_id: number;
  epoch_day: number;
  note: string | null;
  created_at: number;
};

/** Every row of every data table, ordered by id. */
export function readBackupData(sql: SqlExecutor): BackupData {
  return {
    accounts: sql.all<AccountRow>('SELECT * FROM accounts ORDER BY id').map((r) => ({
      id: r.id,
      name: r.name,
      kind: r.kind,
      icon: r.icon,
      color: r.color,
      position: r.position,
      archivedAt: r.archived_at,
      createdAt: r.created_at,
    })),
    categories: sql.all<CategoryRow>('SELECT * FROM categories ORDER BY id').map((r) => ({
      id: r.id,
      name: r.name,
      type: r.type,
      icon: r.icon,
      isEmoji: r.is_emoji === 1,
      color: r.color,
      position: r.position,
      archivedAt: r.archived_at,
      createdAt: r.created_at,
    })),
    entries: sql.all<EntryRow>('SELECT * FROM entries ORDER BY id').map((r) => ({
      id: r.id,
      amount: r.amount,
      currency: r.currency,
      categoryId: r.category_id,
      accountId: r.account_id,
      epochDay: r.epoch_day,
      note: r.note,
      createdAt: r.created_at,
      updatedAt: r.updated_at,
    })),
    people: sql.all<PersonRow>('SELECT * FROM people ORDER BY id').map((r) => ({
      id: r.id,
      name: r.name,
      phone: r.phone,
      createdAt: r.created_at,
    })),
    loanEntries: sql.all<LoanRow>('SELECT * FROM loan_entries ORDER BY id').map((r) => ({
      id: r.id,
      personId: r.person_id,
      dir: r.dir,
      amount: r.amount,
      currency: r.currency,
      accountId: r.account_id,
      epochDay: r.epoch_day,
      note: r.note,
      createdAt: r.created_at,
    })),
    transfers: sql.all<TransferRow>('SELECT * FROM transfers ORDER BY id').map((r) => ({
      id: r.id,
      fromAccountId: r.from_account_id,
      toAccountId: r.to_account_id,
      amount: r.amount,
      currency: r.currency,
      epochDay: r.epoch_day,
      note: r.note,
      feeEntryId: r.fee_entry_id,
      createdAt: r.created_at,
      updatedAt: r.updated_at,
    })),
    adjustments: sql.all<AdjustmentRow>('SELECT * FROM adjustments ORDER BY id').map((r) => ({
      id: r.id,
      accountId: r.account_id,
      amount: r.amount,
      currency: r.currency,
      epochDay: r.epoch_day,
      note: r.note,
      createdAt: r.created_at,
    })),
  };
}

export function createBackup(sql: SqlExecutor, settings: BackupSettings, now: number = Date.now()): DaybookBackup {
  return { app: 'Daybook', format: BACKUP_FORMAT, exportedAt: now, settings, ...readBackupData(sql) };
}

function deleteAll(sql: SqlExecutor) {
  // Children first, for the foreign keys. "WHERE 1" makes SQLite report every
  // deleted row, so open screens refresh.
  sql.run('DELETE FROM transfers WHERE 1');
  sql.run('DELETE FROM adjustments WHERE 1');
  sql.run('DELETE FROM loan_entries WHERE 1');
  sql.run('DELETE FROM entries WHERE 1');
  sql.run('DELETE FROM people WHERE 1');
  sql.run('DELETE FROM categories WHERE 1');
  sql.run('DELETE FROM accounts WHERE 1');
}

function insertAccount(sql: SqlExecutor, a: BackupData['accounts'][number]) {
  sql.run('INSERT INTO accounts (id, name, kind, icon, color, position, archived_at, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)', [
    a.id,
    a.name,
    a.kind,
    a.icon,
    a.color,
    a.position,
    a.archivedAt,
    a.createdAt,
  ]);
}

/** Deletes everything: categories, entries, people, loans, accounts, transfers. A fresh Cash account is made again. */
export function wipeAllData(sql: SqlExecutor, now: number = Date.now()): void {
  sql.transaction(() => {
    deleteAll(sql);
    insertAccount(sql, { ...DEFAULT_CASH_ACCOUNT, createdAt: now });
  });
}

/**
 * Replaces all data with the backup's, keeping every id, in one
 * transaction: if anything fails, nothing changes. Settings are not touched
 * here; the screen applies them.
 */
export function restoreBackup(sql: SqlExecutor, b: BackupData): void {
  sql.transaction(() => {
    deleteAll(sql);
    for (const a of b.accounts) insertAccount(sql, a);
    for (const c of b.categories) {
      sql.run(
        'INSERT INTO categories (id, name, type, icon, is_emoji, color, position, archived_at, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)',
        [c.id, c.name, c.type, c.icon, c.isEmoji ? 1 : 0, c.color, c.position, c.archivedAt, c.createdAt],
      );
    }
    for (const p of b.people) {
      sql.run('INSERT INTO people (id, name, phone, created_at) VALUES (?, ?, ?, ?)', [p.id, p.name, p.phone, p.createdAt]);
    }
    for (const e of b.entries) {
      sql.run(
        'INSERT INTO entries (id, amount, currency, category_id, account_id, epoch_day, note, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)',
        [e.id, e.amount, e.currency, e.categoryId, e.accountId, e.epochDay, e.note, e.createdAt, e.updatedAt],
      );
    }
    for (const l of b.loanEntries) {
      sql.run(
        'INSERT INTO loan_entries (id, person_id, dir, amount, currency, account_id, epoch_day, note, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)',
        [l.id, l.personId, l.dir, l.amount, l.currency, l.accountId, l.epochDay, l.note, l.createdAt],
      );
    }
    for (const t of b.transfers) {
      sql.run(
        'INSERT INTO transfers (id, from_account_id, to_account_id, amount, currency, epoch_day, note, fee_entry_id, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)',
        [t.id, t.fromAccountId, t.toAccountId, t.amount, t.currency, t.epochDay, t.note, t.feeEntryId, t.createdAt, t.updatedAt],
      );
    }
    for (const a of b.adjustments) {
      sql.run('INSERT INTO adjustments (id, account_id, amount, currency, epoch_day, note, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)', [
        a.id,
        a.accountId,
        a.amount,
        a.currency,
        a.epochDay,
        a.note,
        a.createdAt,
      ]);
    }
  });
}

export type LastBackup = { at: number; fileName: string; folder: string; entries: number };

export function recordBackup(sql: SqlExecutor, info: LastBackup): void {
  sql.run("INSERT INTO meta (key, value) VALUES ('last_backup', ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value", [
    JSON.stringify(info),
  ]);
}

export function readLastBackup(sql: SqlExecutor): LastBackup | null {
  const row = sql.all<{ value: string }>("SELECT value FROM meta WHERE key = 'last_backup'")[0];
  if (!row) return null;
  try {
    return JSON.parse(row.value) as LastBackup;
  } catch {
    return null;
  }
}
