import type { Account, Adjustment, Category, Entry, LoanEntry, Person, Transfer } from '@/db/schema';
import type { ThemeMode } from '@/storage/settings';

import { parseCoinPieBackup } from './coinpie';

/**
 * Daybook's own backup file: every row of every table, with ids, so a
 * restore gives back exactly the same data. Plain JSON, one file.
 */

/** 1: categories, entries, people, loans. 2 (Dec 2026): + accounts, transfers, adjustments. */
export const BACKUP_FORMAT = 2;

/** Account 1, which always exists. Format-1 backups put everything here. */
export const DEFAULT_CASH_ACCOUNT: Account = {
  id: 1,
  name: 'Cash',
  kind: 'CASH',
  icon: 'cash',
  color: '#1FA37A',
  position: 1,
  archivedAt: null,
  createdAt: 0,
};

export type BackupSettings = { mainCurrency?: string; themeMode?: ThemeMode; textScale?: number };

export type BackupData = {
  accounts: Account[];
  categories: Category[];
  entries: Entry[];
  people: Person[];
  loanEntries: LoanEntry[];
  transfers: Transfer[];
  adjustments: Adjustment[];
};

export type DaybookBackup = BackupData & {
  app: 'Daybook';
  format: number;
  /** ms since epoch */
  exportedAt: number;
  settings: BackupSettings;
};

export const TEXT_SCALES = [0.9, 1, 1.15, 1.3] as const;
const THEME_MODES: ThemeMode[] = ['system', 'light', 'dark'];

export function serializeBackup(b: DaybookBackup): string {
  return JSON.stringify(b);
}

/** "daybook-backup-2026-12-10-1542.json", in local time. */
export function backupFileName(at: Date): string {
  const p = (n: number) => String(n).padStart(2, '0');
  return `daybook-backup-${at.getFullYear()}-${p(at.getMonth() + 1)}-${p(at.getDate())}-${p(at.getHours())}${p(at.getMinutes())}.json`;
}

/**
 * A readable name for a folder picked on Android, from its content:// URI:
 * ".../tree/primary%3ADownload%2FDaybook" -> "Download/Daybook".
 */
export function folderLabel(uri: string): string {
  const tree = uri.split('/tree/')[1];
  if (!tree) return 'the folder you picked';
  let path = tree.split('/document/')[0] ?? '';
  try {
    path = decodeURIComponent(path);
  } catch {
    return 'the folder you picked';
  }
  const [volume, rest] = path.includes(':') ? [path.slice(0, path.indexOf(':')), path.slice(path.indexOf(':') + 1)] : ['', path];
  if (rest) return rest;
  return volume === 'primary' || volume === '' ? 'Phone storage' : volume;
}

export type BackupSummary = {
  entries: number;
  /** Active accounts. */
  accounts: number;
  transfers: number;
  categories: number;
  people: number;
  loans: number;
  firstDay: number | null;
  lastDay: number | null;
  currencies: string[];
};

export function summarizeBackup(b: BackupData): BackupSummary {
  let firstDay: number | null = null;
  let lastDay: number | null = null;
  const currencies = new Set<string>();
  for (const r of [...b.entries, ...b.loanEntries, ...b.transfers, ...b.adjustments]) {
    if (firstDay === null || r.epochDay < firstDay) firstDay = r.epochDay;
    if (lastDay === null || r.epochDay > lastDay) lastDay = r.epochDay;
    currencies.add(r.currency);
  }
  return {
    entries: b.entries.length,
    accounts: b.accounts.filter((a) => a.archivedAt === null).length,
    transfers: b.transfers.length,
    categories: b.categories.filter((c) => c.archivedAt === null).length,
    people: b.people.length,
    loans: b.loanEntries.length,
    firstDay,
    lastDay,
    currencies: [...currencies].sort(),
  };
}

export type ParseResult =
  | { ok: true; backup: DaybookBackup }
  /** coinPie: the file is a CoinPie backup, which has its own import screen. */
  | { ok: false; error: string; coinPie?: boolean };

class Invalid extends Error {}

type Obj = Record<string, unknown>;

function field(where: string) {
  const fail = (key: string, what: string): never => {
    throw new Invalid(`${where}: ${key} ${what}.`);
  };
  return {
    int(o: Obj, key: string): number {
      const v = o[key];
      if (typeof v !== 'number' || !Number.isSafeInteger(v)) fail(key, 'is not a whole number');
      return v as number;
    },
    optInt(o: Obj, key: string): number | null {
      const v = o[key];
      if (v === null || v === undefined) return null;
      if (typeof v !== 'number' || !Number.isSafeInteger(v)) fail(key, 'is not a whole number');
      return v as number;
    },
    str(o: Obj, key: string, max = 500): string {
      const v = o[key];
      if (typeof v !== 'string' || v.length === 0 || v.length > max) fail(key, 'is missing');
      return v as string;
    },
    optStr(o: Obj, key: string, max = 5000): string | null {
      const v = o[key];
      if (v === null || v === undefined) return null;
      if (typeof v !== 'string' || v.length > max) fail(key, 'is not text');
      return v as string;
    },
    oneOf<T extends string>(o: Obj, key: string, options: readonly T[]): T {
      const v = o[key];
      if (!options.includes(v as T)) fail(key, `should be ${options.join(' or ')}`);
      return v as T;
    },
    bool(o: Obj, key: string): boolean {
      const v = o[key];
      if (typeof v !== 'boolean') fail(key, 'should be true or false');
      return v as boolean;
    },
  };
}

function rows<T>(
  root: Obj,
  key: string,
  label: string,
  read: (o: Obj, f: ReturnType<typeof field>) => T & { id: number },
  /** Used when the list isn't in the file (older formats). */
  missing?: T[],
): T[] {
  const list = root[key];
  if (list === undefined && missing) return missing;
  if (!Array.isArray(list)) throw new Invalid(`The file has no ${key} list.`);
  const ids = new Set<number>();
  return list.map((raw, i) => {
    const where = `${label} ${i + 1}`;
    if (typeof raw !== 'object' || raw === null) throw new Invalid(`${where} is not a record.`);
    const row = read(raw as Obj, field(where));
    if (row.id <= 0) throw new Invalid(`${where}: id should be above 0.`);
    if (ids.has(row.id)) throw new Invalid(`${where}: id ${row.id} is used twice.`);
    ids.add(row.id);
    return row;
  });
}

const CURRENCY_MAX = 8;
const DAY_MIN = -100_000; // epoch days: about 1696 to 2243
const DAY_MAX = 100_000;

function day(f: ReturnType<typeof field>, o: Obj): number {
  const d = f.int(o, 'epochDay');
  if (d < DAY_MIN || d > DAY_MAX) throw new Invalid('A date is out of range.');
  return d;
}

function amount(f: ReturnType<typeof field>, o: Obj): number {
  const a = f.int(o, 'amount');
  if (a <= 0) throw new Invalid('An amount is zero or below.');
  return a;
}

/** Format 1 had no accounts: every row belongs to Cash. */
function accountOf(f: ReturnType<typeof field>, o: Obj, format: number): number {
  return format < 2 ? DEFAULT_CASH_ACCOUNT.id : f.int(o, 'accountId');
}

/** Checks every row, so a restore never stops half way on bad data. */
export function parseDaybookBackup(text: string): ParseResult {
  let root: unknown;
  try {
    root = JSON.parse(text);
  } catch {
    return { ok: false, error: "This file isn't a DayBook backup (it isn't JSON)." };
  }
  if (typeof root !== 'object' || root === null || Array.isArray(root)) {
    return { ok: false, error: "This file isn't a DayBook backup." };
  }
  const o = root as Obj;
  if (o.app !== 'Daybook') {
    if (parseCoinPieBackup(text).ok) {
      return { ok: false, coinPie: true, error: 'This is a CoinPie backup. Use Import CoinPie backup to bring it in.' };
    }
    return { ok: false, error: "This file isn't a DayBook backup." };
  }
  if (typeof o.format !== 'number' || !Number.isInteger(o.format) || o.format < 1 || o.format > BACKUP_FORMAT) {
    return { ok: false, error: 'This backup was made by a newer version of DayBook. Update the app, then try again.' };
  }

  const format = o.format;
  const exportedAt = typeof o.exportedAt === 'number' && Number.isFinite(o.exportedAt) ? o.exportedAt : 0;
  try {
    const accounts = rows<Account>(
      o,
      'accounts',
      'Account',
      (r, f) => ({
        id: f.int(r, 'id'),
        name: f.str(r, 'name', 200),
        kind: f.oneOf(r, 'kind', ['CASH', 'MOBILE', 'BANK', 'OTHER'] as const),
        icon: f.str(r, 'icon', 100),
        color: f.str(r, 'color', 20),
        position: f.int(r, 'position'),
        archivedAt: f.optInt(r, 'archivedAt'),
        createdAt: f.int(r, 'createdAt'),
      }),
      format < 2 ? [{ ...DEFAULT_CASH_ACCOUNT, createdAt: exportedAt }] : undefined,
    );
    const categories = rows<Category>(o, 'categories', 'Category', (r, f) => ({
      id: f.int(r, 'id'),
      name: f.str(r, 'name', 200),
      type: f.oneOf(r, 'type', ['EXPENSE', 'INCOME'] as const),
      icon: f.str(r, 'icon', 100),
      isEmoji: f.bool(r, 'isEmoji'),
      color: f.str(r, 'color', 20),
      position: f.int(r, 'position'),
      archivedAt: f.optInt(r, 'archivedAt'),
      createdAt: f.int(r, 'createdAt'),
    }));
    const entries = rows<Entry>(o, 'entries', 'Entry', (r, f) => ({
      id: f.int(r, 'id'),
      amount: amount(f, r),
      currency: f.str(r, 'currency', CURRENCY_MAX),
      categoryId: f.int(r, 'categoryId'),
      accountId: accountOf(f, r, format),
      epochDay: day(f, r),
      note: f.optStr(r, 'note'),
      createdAt: f.int(r, 'createdAt'),
      updatedAt: f.int(r, 'updatedAt'),
    }));
    const people = rows<Person>(o, 'people', 'Person', (r, f) => ({
      id: f.int(r, 'id'),
      name: f.str(r, 'name', 200),
      phone: f.optStr(r, 'phone', 100),
      createdAt: f.int(r, 'createdAt'),
    }));
    const loanEntries = rows<LoanEntry>(o, 'loanEntries', 'Loan record', (r, f) => ({
      id: f.int(r, 'id'),
      personId: f.int(r, 'personId'),
      dir: f.oneOf(r, 'dir', ['GAVE', 'GOT'] as const),
      amount: amount(f, r),
      currency: f.str(r, 'currency', CURRENCY_MAX),
      accountId: accountOf(f, r, format),
      epochDay: day(f, r),
      note: f.optStr(r, 'note'),
      createdAt: f.int(r, 'createdAt'),
    }));
    const transfers = rows<Transfer>(
      o,
      'transfers',
      'Transfer',
      (r, f) => ({
        id: f.int(r, 'id'),
        fromAccountId: f.int(r, 'fromAccountId'),
        toAccountId: f.int(r, 'toAccountId'),
        amount: amount(f, r),
        currency: f.str(r, 'currency', CURRENCY_MAX),
        epochDay: day(f, r),
        note: f.optStr(r, 'note'),
        feeEntryId: f.optInt(r, 'feeEntryId'),
        createdAt: f.int(r, 'createdAt'),
        updatedAt: f.int(r, 'updatedAt'),
      }),
      format < 2 ? [] : undefined,
    );
    const adjustments = rows<Adjustment>(
      o,
      'adjustments',
      'Balance correction',
      (r, f) => {
        const a = f.int(r, 'amount');
        if (a === 0) throw new Invalid('A balance correction is zero.');
        return {
          id: f.int(r, 'id'),
          accountId: f.int(r, 'accountId'),
          amount: a,
          currency: f.str(r, 'currency', CURRENCY_MAX),
          epochDay: day(f, r),
          note: f.optStr(r, 'note'),
          createdAt: f.int(r, 'createdAt'),
        };
      },
      format < 2 ? [] : undefined,
    );

    // References and the one-active-name rules, checked here so the
    // database never rejects a restore half way.
    const accountIds = new Set(accounts.map((a) => a.id));
    if (!accountIds.has(DEFAULT_CASH_ACCOUNT.id)) throw new Invalid('Account 1 (Cash) is missing.');
    const noAccount = [...entries, ...loanEntries, ...adjustments].find((r) => !accountIds.has(r.accountId));
    if (noAccount) throw new Invalid(`A record points to account ${noAccount.accountId}, which isn't in the file.`);
    const entryIds = new Set(entries.map((e) => e.id));
    const feeEntries = new Set<number>();
    for (const t of transfers) {
      if (!accountIds.has(t.fromAccountId) || !accountIds.has(t.toAccountId)) throw new Invalid('A transfer points to an account that isn\'t in the file.');
      if (t.fromAccountId === t.toAccountId) throw new Invalid('A transfer goes from an account to itself.');
      if (t.feeEntryId !== null) {
        if (!entryIds.has(t.feeEntryId) || feeEntries.has(t.feeEntryId)) throw new Invalid('A transfer fee points to a wrong entry.');
        feeEntries.add(t.feeEntryId);
      }
    }
    const activeAccounts = new Set<string>();
    for (const a of accounts) {
      if (a.archivedAt !== null) continue;
      if (activeAccounts.has(a.name)) throw new Invalid(`Two accounts are both called "${a.name}".`);
      activeAccounts.add(a.name);
    }
    const catIds = new Set(categories.map((c) => c.id));
    const badEntry = entries.find((e) => !catIds.has(e.categoryId));
    if (badEntry) throw new Invalid(`An entry points to category ${badEntry.categoryId}, which isn't in the file.`);
    const personIds = new Set(people.map((p) => p.id));
    const badLoan = loanEntries.find((l) => !personIds.has(l.personId));
    if (badLoan) throw new Invalid(`A loan record points to person ${badLoan.personId}, who isn't in the file.`);
    const active = new Set<string>();
    for (const c of categories) {
      if (c.archivedAt !== null) continue;
      const k = `${c.type}:${c.name}`;
      if (active.has(k)) throw new Invalid(`Two categories are both called "${c.name}".`);
      active.add(k);
    }

    return {
      ok: true,
      backup: {
        app: 'Daybook',
        format: BACKUP_FORMAT,
        exportedAt,
        settings: readSettings(o.settings),
        accounts,
        categories,
        entries,
        people,
        loanEntries,
        transfers,
        adjustments,
      },
    };
  } catch (e) {
    if (e instanceof Invalid) return { ok: false, error: `This backup is damaged and can't be restored. ${e.message}` };
    throw e;
  }
}

/** Unknown or odd settings are dropped, not fatal: the data matters more. */
function readSettings(raw: unknown): BackupSettings {
  if (typeof raw !== 'object' || raw === null) return {};
  const s = raw as Obj;
  const out: BackupSettings = {};
  if (typeof s.mainCurrency === 'string' && s.mainCurrency.length > 0 && s.mainCurrency.length <= CURRENCY_MAX) out.mainCurrency = s.mainCurrency;
  if (THEME_MODES.includes(s.themeMode as ThemeMode)) out.themeMode = s.themeMode as ThemeMode;
  if (TEXT_SCALES.includes(s.textScale as (typeof TEXT_SCALES)[number])) out.textScale = s.textScale as number;
  return out;
}
