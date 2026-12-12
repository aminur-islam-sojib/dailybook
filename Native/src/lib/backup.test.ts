import { describe, expect, it } from 'vitest';

import {
  backupFileName,
  type DaybookBackup,
  DEFAULT_CASH_ACCOUNT,
  folderLabel,
  parseDaybookBackup,
  serializeBackup,
  summarizeBackup,
} from './backup';
import { sampleBackup } from './testing/sampleBackup';

function small(): DaybookBackup {
  return {
    app: 'Daybook',
    format: 2,
    exportedAt: 1796870387810,
    settings: { mainCurrency: 'USD', themeMode: 'light', textScale: 1 },
    accounts: [
      { ...DEFAULT_CASH_ACCOUNT, createdAt: 1 },
      { id: 2, name: 'bKash', kind: 'MOBILE', icon: 'cellphone', color: '#E2136E', position: 2, archivedAt: null, createdAt: 2 },
    ],
    categories: [
      { id: 1, name: 'Food', type: 'EXPENSE', icon: 'food', isEmoji: false, color: '#FF5A1F', position: 1, archivedAt: null, createdAt: 1 },
      { id: 2, name: 'Food', type: 'EXPENSE', icon: '🍔', isEmoji: true, color: '#FF5A1F', position: 2, archivedAt: 9, createdAt: 2 },
      { id: 3, name: 'Salary', type: 'INCOME', icon: 'cash', isEmoji: false, color: '#1FA37A', position: 1, archivedAt: null, createdAt: 3 },
    ],
    entries: [
      { id: 10, amount: 500, currency: 'USD', categoryId: 1, accountId: 1, epochDay: 20797, note: null, createdAt: 1, updatedAt: 1 },
      { id: 11, amount: 90000, currency: 'BDT', categoryId: 3, accountId: 2, epochDay: 20790, note: 'Dec', createdAt: 2, updatedAt: 2 },
      { id: 12, amount: 1850, currency: 'BDT', categoryId: 1, accountId: 2, epochDay: 20791, note: 'Fee', createdAt: 3, updatedAt: 3 },
    ],
    people: [{ id: 4, name: 'Rony', phone: null, createdAt: 1 }],
    loanEntries: [{ id: 7, personId: 4, dir: 'GAVE', amount: 100, currency: 'BDT', accountId: 1, epochDay: 20799, note: null, createdAt: 1 }],
    transfers: [
      {
        id: 5,
        fromAccountId: 2,
        toAccountId: 1,
        amount: 100000,
        currency: 'BDT',
        epochDay: 20791,
        note: null,
        feeEntryId: 12,
        createdAt: 3,
        updatedAt: 3,
      },
    ],
    adjustments: [{ id: 6, accountId: 2, amount: -2500, currency: 'BDT', epochDay: 20792, note: null, createdAt: 4 }],
  };
}

const parse = (b: unknown) => parseDaybookBackup(JSON.stringify(b));
const errorOf = (b: unknown) => {
  const r = parse(b);
  return r.ok ? null : r.error;
};

describe('parseDaybookBackup', () => {
  it('reads back what was written', () => {
    const r = parseDaybookBackup(serializeBackup(small()));
    expect(r).toEqual({ ok: true, backup: small() });
  });

  it('drops unknown fields', () => {
    const b = small() as DaybookBackup & { extra?: number };
    (b.entries[0] as unknown as Record<string, unknown>).hack = 'x';
    const r = parse(b);
    expect(r.ok && Object.keys(r.backup.entries[0]!)).not.toContain('hack');
  });

  it('rejects files that are not Daybook backups', () => {
    expect(parseDaybookBackup('not json')).toMatchObject({ ok: false });
    expect(parseDaybookBackup('[1,2]')).toMatchObject({ ok: false });
    expect(parse({ app: 'Other' })).toMatchObject({ ok: false });
  });

  it('spots a CoinPie backup', () => {
    expect(parse(sampleBackup())).toMatchObject({ ok: false, coinPie: true });
  });

  it('refuses a newer format', () => {
    expect(errorOf({ ...small(), format: 3 })).toMatch(/newer version/);
  });

  it('reads a format-1 file (before accounts) into Cash', () => {
    const { accounts: _a, transfers: _t, adjustments: _j, ...v1 } = small();
    const old = {
      ...v1,
      format: 1,
      entries: v1.entries.map(({ accountId: _x, ...e }) => e),
      loanEntries: v1.loanEntries.map(({ accountId: _x, ...l }) => l),
    };
    const r = parse(old);
    expect(r.ok).toBe(true);
    if (!r.ok) return;
    expect(r.backup.format).toBe(2);
    expect(r.backup.accounts).toEqual([{ ...DEFAULT_CASH_ACCOUNT, createdAt: v1.exportedAt }]);
    expect(r.backup.entries.every((e) => e.accountId === 1)).toBe(true);
    expect(r.backup.loanEntries[0]!.accountId).toBe(1);
    expect(r.backup.transfers).toEqual([]);
    expect(r.backup.adjustments).toEqual([]);
  });

  it('checks accounts, transfers and corrections', () => {
    const noCash = small();
    noCash.accounts = noCash.accounts.filter((a) => a.id !== 1);
    expect(errorOf(noCash)).toMatch(/Cash/);

    const badAccount = small();
    badAccount.entries[0]!.accountId = 9;
    expect(errorOf(badAccount)).toMatch(/account 9/);

    const toItself = small();
    toItself.transfers[0]!.toAccountId = 2;
    expect(errorOf(toItself)).toMatch(/to itself/);

    const badFee = small();
    badFee.transfers[0]!.feeEntryId = 99;
    expect(errorOf(badFee)).toMatch(/fee/);

    const zero = small();
    zero.adjustments[0]!.amount = 0;
    expect(errorOf(zero)).toMatch(/zero/);

    const twoBkash = small();
    twoBkash.accounts.push({ ...twoBkash.accounts[1]!, id: 3 });
    expect(errorOf(twoBkash)).toMatch(/both called "bKash"/);

    const v2WithoutAccounts = small() as Partial<DaybookBackup>;
    delete v2WithoutAccounts.accounts;
    expect(errorOf(v2WithoutAccounts)).toMatch(/no accounts list/);
  });

  it('names the broken row', () => {
    const b = small();
    (b.entries[1] as unknown as Record<string, unknown>).amount = '9';
    expect(errorOf(b)).toMatch(/Entry 2: amount/);
  });

  it('catches duplicate ids, missing links and clashing names', () => {
    const dupId = small();
    dupId.entries[1]!.id = 10;
    expect(errorOf(dupId)).toMatch(/used twice/);

    const noCat = small();
    noCat.entries[0]!.categoryId = 99;
    expect(errorOf(noCat)).toMatch(/category 99/);

    const noPerson = small();
    noPerson.loanEntries[0]!.personId = 99;
    expect(errorOf(noPerson)).toMatch(/person 99/);

    const clash = small();
    clash.categories[1]!.archivedAt = null;
    expect(errorOf(clash)).toMatch(/both called "Food"/);
  });

  it('keeps the data when settings are odd', () => {
    const r = parse({ ...small(), settings: { mainCurrency: 5, themeMode: 'pink', textScale: 3 } });
    expect(r.ok && r.backup.settings).toEqual({});
    const none = parse({ ...small(), settings: undefined });
    expect(none.ok && none.backup.settings).toEqual({});
  });
});

describe('helpers', () => {
  it('summarizes', () => {
    expect(summarizeBackup(small())).toEqual({
      entries: 3,
      accounts: 2,
      transfers: 1,
      categories: 2,
      people: 1,
      loans: 1,
      firstDay: 20790,
      lastDay: 20799,
      currencies: ['BDT', 'USD'],
    });
  });

  it('names files by local date and time', () => {
    expect(backupFileName(new Date(2026, 11, 10, 9, 5))).toBe('daybook-backup-2026-12-10-0905.json');
  });

  it('labels Android folders', () => {
    expect(folderLabel('content://com.android.externalstorage.documents/tree/primary%3ADownload%2FDaybook')).toBe('Download/Daybook');
    expect(folderLabel('content://com.android.externalstorage.documents/tree/primary%3A')).toBe('Phone storage');
    expect(folderLabel('content://com.android.externalstorage.documents/tree/1A2B-3C4D%3ABackups')).toBe('Backups');
    expect(folderLabel('file:///x')).toBe('the folder you picked');
  });
});
