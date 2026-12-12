import { and, asc, between, count, desc, eq, isNull, like, lt, sql } from 'drizzle-orm';

import type { DayRange } from '@/lib/date';

import { db } from './client';
import { accounts, adjustments, categories, entries, loanEntries, people } from './schema';

const sumAmount = sql<number>`coalesce(sum(${entries.amount}), 0)`.mapWith(Number);

/** Expense or income totals per category for a period, biggest first. */
export function totalsByCategory(type: 'EXPENSE' | 'INCOME', currency: string, range: DayRange) {
  return db
    .select({
      categoryId: categories.id,
      name: categories.name,
      icon: categories.icon,
      isEmoji: categories.isEmoji,
      color: categories.color,
      total: sumAmount,
    })
    .from(entries)
    .innerJoin(categories, eq(entries.categoryId, categories.id))
    .where(and(eq(entries.currency, currency), between(entries.epochDay, range.start, range.end), eq(categories.type, type)))
    .groupBy(categories.id)
    .orderBy(desc(sumAmount))
    .all();
}

const sumLoan = sql<number>`coalesce(sum(${loanEntries.amount}), 0)`.mapWith(Number);

export type Totals = {
  income: number;
  expense: number;
  lent: number;
  gotBack: number;
  /** "Set balance" corrections and starting balances (signed). */
  adjusted: number;
};

/** Which days a total covers: a period (both ends included) or everything before a day. */
type Days = { start: number; end: number } | { before: number };
const onDays = (col: typeof entries.epochDay | typeof loanEntries.epochDay | typeof adjustments.epochDay, d: Days) =>
  'before' in d ? lt(col, d.before) : between(col, d.start, d.end);

/** Income, expenses, loan money and corrections for one currency. Transfers cancel out, so they aren't here. */
function totals(currency: string, days: Days): Totals {
  const byType = db
    .select({ type: categories.type, total: sumAmount })
    .from(entries)
    .innerJoin(categories, eq(entries.categoryId, categories.id))
    .where(and(eq(entries.currency, currency), onDays(entries.epochDay, days)))
    .groupBy(categories.type)
    .all();
  const byDir = db
    .select({ dir: loanEntries.dir, total: sumLoan })
    .from(loanEntries)
    .where(and(eq(loanEntries.currency, currency), onDays(loanEntries.epochDay, days)))
    .groupBy(loanEntries.dir)
    .all();
  const adjusted = db
    .select({ total: sql<number>`coalesce(sum(${adjustments.amount}), 0)`.mapWith(Number) })
    .from(adjustments)
    .where(and(eq(adjustments.currency, currency), onDays(adjustments.epochDay, days)))
    .get();
  return {
    income: byType.find((r) => r.type === 'INCOME')?.total ?? 0,
    expense: byType.find((r) => r.type === 'EXPENSE')?.total ?? 0,
    lent: byDir.find((r) => r.dir === 'GAVE')?.total ?? 0,
    gotBack: byDir.find((r) => r.dir === 'GOT')?.total ?? 0,
    adjusted: adjusted?.total ?? 0,
  };
}

/**
 * Loans count in the balance (decided 10 Dec 2026): money you lend leaves your
 * pocket, money paid back (or borrowed) comes in. Loans are never expenses.
 * Balance corrections count too (decided 12 Dec 2026), but never as income or expense.
 */
export const netOf = (t: Totals) => t.income - t.expense - t.lent + t.gotBack + t.adjusted;

export type PeriodSummary = Totals & { carriedOver: number; balance: number };

export function periodSummary(currency: string, range: DayRange): PeriodSummary {
  const inPeriod = totals(currency, range);
  const carriedOver = netOf(totals(currency, { before: range.start }));
  return { ...inPeriod, carriedOver, balance: carriedOver + netOf(inPeriod) };
}

/** Entries of one type (and optionally one category) in a period, for one currency. */
function typeFilter(type: 'EXPENSE' | 'INCOME', currency: string, range: DayRange, categoryId?: number) {
  return and(
    eq(entries.currency, currency),
    between(entries.epochDay, range.start, range.end),
    eq(categories.type, type),
    categoryId === undefined ? undefined : eq(entries.categoryId, categoryId),
  );
}

/** Total per day (days with nothing are left out), for the Statistics bars. */
export function dailyTotals(
  type: 'EXPENSE' | 'INCOME',
  currency: string,
  range: DayRange,
  categoryId?: number,
): Map<number, number> {
  const rows = db
    .select({ day: entries.epochDay, total: sumAmount })
    .from(entries)
    .innerJoin(categories, eq(entries.categoryId, categories.id))
    .where(typeFilter(type, currency, range, categoryId))
    .groupBy(entries.epochDay)
    .all();
  return new Map(rows.map((r) => [r.day, r.total]));
}

/** One total and how many entries make it up. */
export function typeTotal(type: 'EXPENSE' | 'INCOME', currency: string, range: DayRange, categoryId?: number) {
  const row = db
    .select({ total: sumAmount, n: count() })
    .from(entries)
    .innerJoin(categories, eq(entries.categoryId, categories.id))
    .where(typeFilter(type, currency, range, categoryId))
    .get();
  return { total: row?.total ?? 0, count: row?.n ?? 0 };
}

/** Every entry of a category in a period, newest first (for the category detail screen). */
export function categoryEntries(categoryId: number, currency: string, range: DayRange, limit = 500) {
  return db
    .select({ id: entries.id, amount: entries.amount, epochDay: entries.epochDay, note: entries.note })
    .from(entries)
    .where(
      and(eq(entries.categoryId, categoryId), eq(entries.currency, currency), between(entries.epochDay, range.start, range.end)),
    )
    .orderBy(desc(entries.epochDay), desc(entries.createdAt))
    .limit(limit)
    .all();
}

/** Recent entries in a period, newest first, with their category. */
/** How many days the Home "Recent" list covers. */
export const RECENT_DAYS = 7;

/** Every entry of the RECENT_DAYS days ending on `end`, newest first, with its category. */
export function recentEntries(currency: string, end: number, days = RECENT_DAYS) {
  return db
    .select({
      id: entries.id,
      amount: entries.amount,
      epochDay: entries.epochDay,
      note: entries.note,
      categoryName: categories.name,
      type: categories.type,
      icon: categories.icon,
      isEmoji: categories.isEmoji,
      color: categories.color,
      accountName: accounts.name,
      at: entries.createdAt,
    })
    .from(entries)
    .innerJoin(categories, eq(entries.categoryId, categories.id))
    .innerJoin(accounts, eq(entries.accountId, accounts.id))
    .where(and(eq(entries.currency, currency), between(entries.epochDay, end - days + 1, end)))
    .orderBy(desc(entries.epochDay), desc(entries.createdAt))
    .all();
}

export type RecentTransfer = {
  id: number;
  amount: number;
  epochDay: number;
  at: number;
  note: string | null;
  fromName: string;
  toName: string;
};

/** Transfers in the same days as recentEntries: shown in Recent as neutral rows (they don't change the total). */
export function recentTransfers(currency: string, end: number, days = RECENT_DAYS): RecentTransfer[] {
  return db.all<RecentTransfer>(sql`
    SELECT t.id, t.amount, t.epoch_day AS epochDay, t.created_at AS at, t.note, fa.name AS fromName, ta.name AS toName
    FROM transfers t
    JOIN accounts fa ON fa.id = t.from_account_id
    JOIN accounts ta ON ta.id = t.to_account_id
    WHERE t.currency = ${currency} AND t.epoch_day BETWEEN ${end - days + 1} AND ${end}
    ORDER BY t.epoch_day DESC, t.created_at DESC, t.id DESC
  `);
}

/**
 * The balance at the end of each day from `start` to `end`: everything before
 * `start` (loans and corrections included, like the Home balance) plus each day's net, added up
 * day by day. Days with no money movement are left out of the map.
 */
export function closingBalances(currency: string, range: DayRange): Map<number, number> {
  let running = netOf(totals(currency, { before: range.start }));
  const net = new Map<number, number>();
  const add = (day: number, amount: number) => net.set(day, (net.get(day) ?? 0) + amount);
  db.select({
    day: entries.epochDay,
    total:
      sql<number>`coalesce(sum(case when ${categories.type} = 'INCOME' then ${entries.amount} else -${entries.amount} end), 0)`.mapWith(
        Number,
      ),
  })
    .from(entries)
    .innerJoin(categories, eq(entries.categoryId, categories.id))
    .where(and(eq(entries.currency, currency), between(entries.epochDay, range.start, range.end)))
    .groupBy(entries.epochDay)
    .all()
    .forEach((r) => add(r.day, r.total));
  db.select({
    day: loanEntries.epochDay,
    total:
      sql<number>`coalesce(sum(case when ${loanEntries.dir} = 'GOT' then ${loanEntries.amount} else -${loanEntries.amount} end), 0)`.mapWith(
        Number,
      ),
  })
    .from(loanEntries)
    .where(and(eq(loanEntries.currency, currency), between(loanEntries.epochDay, range.start, range.end)))
    .groupBy(loanEntries.epochDay)
    .all()
    .forEach((r) => add(r.day, r.total));

  db.select({ day: adjustments.epochDay, total: sql<number>`coalesce(sum(${adjustments.amount}), 0)`.mapWith(Number) })
    .from(adjustments)
    .where(and(eq(adjustments.currency, currency), between(adjustments.epochDay, range.start, range.end)))
    .groupBy(adjustments.epochDay)
    .all()
    .forEach((r) => add(r.day, r.total));

  const out = new Map<number, number>();
  for (const day of [...net.keys()].sort((a, b) => a - b)) out.set(day, (running += net.get(day)!));
  return out;
}

export type DayStats = {
  expense: number;
  income: number;
  /** Entries made on the day. */
  count: number;
  /** Average spent per day over the 7 days before it (0 when nothing was spent). */
  weekAverage: number;
};

/** One day's totals and the week before it, in a single pass over 8 days of entries. */
export function dayStats(currency: string, day: number): DayStats {
  const onDay = sql`${entries.epochDay} = ${day}`;
  const isExpense = sql`${categories.type} = 'EXPENSE'`;
  const sumIf = (cond: ReturnType<typeof sql>) =>
    sql<number>`coalesce(sum(case when ${cond} then ${entries.amount} end), 0)`.mapWith(Number);
  const row = db
    .select({
      expense: sumIf(sql`${onDay} and ${isExpense}`),
      income: sumIf(sql`${onDay} and ${categories.type} = 'INCOME'`),
      count: sql<number>`count(case when ${onDay} then 1 end)`.mapWith(Number),
      before: sumIf(sql`${entries.epochDay} < ${day} and ${isExpense}`),
    })
    .from(entries)
    .innerJoin(categories, eq(entries.categoryId, categories.id))
    .where(and(eq(entries.currency, currency), between(entries.epochDay, day - 7, day)))
    .get();
  return {
    expense: row?.expense ?? 0,
    income: row?.income ?? 0,
    count: row?.count ?? 0,
    weekAverage: Math.round((row?.before ?? 0) / 7),
  };
}

/** Each person's balance (all time). Positive: they owe you. Negative: you owe them. Settled people are left out. */
export function loanBalances(currency: string) {
  const balance =
    sql<number>`coalesce(sum(case when ${loanEntries.dir} = 'GAVE' then ${loanEntries.amount} else -${loanEntries.amount} end), 0)`.mapWith(
      Number,
    );
  return db
    .select({ personId: people.id, name: people.name, balance })
    .from(loanEntries)
    .innerJoin(people, eq(loanEntries.personId, people.id))
    .where(eq(loanEntries.currency, currency))
    .groupBy(people.id)
    .having(sql`${balance} <> 0`)
    .orderBy(desc(sql`abs(${balance})`))
    .all();
}

/** Currencies that have any data, main currency first. */
export function currenciesInUse(main: string): string[] {
  const rows = db.all<{ currency: string }>(
    sql`SELECT currency FROM entries UNION SELECT currency FROM loan_entries UNION SELECT currency FROM transfers UNION SELECT currency FROM adjustments`,
  );
  const list = rows.map((r) => r.currency).filter((c) => c !== main);
  return [main, ...list.sort()];
}

export function activeCategories(type: 'EXPENSE' | 'INCOME') {
  return db
    .select()
    .from(categories)
    .where(and(eq(categories.type, type), isNull(categories.archivedAt)))
    .orderBy(asc(categories.position), asc(categories.id))
    .all();
}

/** True once anything is recorded (entry, loan, transfer or balance), in any currency. */
export function hasAnyData(): boolean {
  return (
    db.all<{ x: number }>(
      sql`SELECT 1 AS x WHERE EXISTS (SELECT 1 FROM entries) OR EXISTS (SELECT 1 FROM loan_entries)
          OR EXISTS (SELECT 1 FROM transfers) OR EXISTS (SELECT 1 FROM adjustments)`,
    ).length > 0
  );
}

/** More than one account (archived ones count: old records still name them). Lists show account names only then. */
export function hasSeveralAccounts(): boolean {
  return (db.select({ n: count() }).from(accounts).get()?.n ?? 0) > 1;
}

export type AccountBalance = {
  id: number;
  name: string;
  kind: 'CASH' | 'MOBILE' | 'BANK' | 'OTHER';
  icon: string;
  color: string;
  archived: boolean;
  balance: number;
};

/**
 * Every account's balance in one currency at the end of `upTo`: income − expense
 * − lent + got back + transfers in − transfers out + corrections. One pass over
 * the indexed tables. Archived accounts are listed only while they still hold money.
 */
export function accountBalances(currency: string, upTo: number): AccountBalance[] {
  const rows = db.all<Omit<AccountBalance, 'archived'> & { archived: number }>(sql`
    SELECT a.id, a.name, a.kind, a.icon, a.color, a.archived_at IS NOT NULL AS archived, coalesce(m.balance, 0) AS balance
    FROM accounts a
    LEFT JOIN (
      SELECT account_id, sum(v) AS balance FROM (
        SELECT e.account_id, CASE c.type WHEN 'INCOME' THEN e.amount ELSE -e.amount END AS v
          FROM entries e JOIN categories c ON c.id = e.category_id
          WHERE e.currency = ${currency} AND e.epoch_day <= ${upTo}
        UNION ALL SELECT account_id, CASE dir WHEN 'GOT' THEN amount ELSE -amount END
          FROM loan_entries WHERE currency = ${currency} AND epoch_day <= ${upTo}
        UNION ALL SELECT from_account_id, -amount FROM transfers WHERE currency = ${currency} AND epoch_day <= ${upTo}
        UNION ALL SELECT to_account_id, amount FROM transfers WHERE currency = ${currency} AND epoch_day <= ${upTo}
        UNION ALL SELECT account_id, amount FROM adjustments WHERE currency = ${currency} AND epoch_day <= ${upTo}
      ) GROUP BY account_id
    ) m ON m.account_id = a.id
    WHERE a.archived_at IS NULL OR coalesce(m.balance, 0) <> 0
    ORDER BY a.archived_at IS NOT NULL, a.position, a.id
  `);
  return rows.map((r) => ({ ...r, archived: r.archived === 1 }));
}

export function entryCount(): number {
  return db.select({ n: count() }).from(entries).get()?.n ?? 0;
}

export function getCategory(id: number) {
  return db.select().from(categories).where(eq(categories.id, id)).get();
}

/* ---- Developer lab helpers (spikes S2/S3). Test rows are marked by note. ---- */

export const TEST_NOTE = '__lab_test__';

export function insertTestEntries(n: number, around: number): number {
  const cats = db.select({ id: categories.id }).from(categories).all();
  if (cats.length === 0) return 0;
  const now = Date.now();
  const rows = Array.from({ length: n }, (_, i) => ({
    amount: 1000 + ((i * 7919) % 50000),
    currency: 'BDT',
    categoryId: cats[i % cats.length]!.id,
    epochDay: around - (i % 365),
    note: TEST_NOTE,
    createdAt: now,
    updatedAt: now,
  }));
  db.transaction((tx) => {
    // SQLite limits variables per statement, so insert in chunks.
    for (let i = 0; i < rows.length; i += 500)
      tx.insert(entries)
        .values(rows.slice(i, i + 500))
        .run();
  });
  return n;
}

export function deleteTestEntries(): void {
  db.delete(entries).where(like(entries.note, TEST_NOTE)).run();
}

export type AccountActivityRow = {
  kind: 'entry' | 'loan' | 'transfer-out' | 'transfer-in' | 'correction';
  id: number;
  epochDay: number;
  /** Signed for this account: + came in, − went out. */
  amount: number;
  /** Category name, person, the other account, or null for a correction. */
  title: string | null;
  note: string | null;
  /** Category or other-account icon and colour; null for loans and corrections. */
  icon: string | null;
  isEmoji: boolean;
  color: string | null;
  /** GAVE / GOT for loans. */
  dir: 'GAVE' | 'GOT' | null;
};

/** Everything that moved money in or out of one account in a period, newest first (at most 500 rows). */
export function accountActivity(accountId: number, currency: string, range: DayRange, limit = 500): AccountActivityRow[] {
  const { start, end } = range;
  const rows = db.all<Omit<AccountActivityRow, 'isEmoji'> & { isEmoji: number }>(sql`
    SELECT * FROM (
      SELECT 'entry' AS kind, e.id, e.epoch_day AS epochDay, e.created_at AS at,
             CASE c.type WHEN 'INCOME' THEN e.amount ELSE -e.amount END AS amount,
             c.name AS title, e.note, c.icon, c.is_emoji AS isEmoji, c.color, NULL AS dir, 0 AS rank
        FROM entries e JOIN categories c ON c.id = e.category_id
        WHERE e.account_id = ${accountId} AND e.currency = ${currency} AND e.epoch_day BETWEEN ${start} AND ${end}
      UNION ALL
      SELECT 'loan', l.id, l.epoch_day, l.created_at, CASE l.dir WHEN 'GOT' THEN l.amount ELSE -l.amount END,
             p.name, l.note, NULL, 0, NULL, l.dir, 1
        FROM loan_entries l JOIN people p ON p.id = l.person_id
        WHERE l.account_id = ${accountId} AND l.currency = ${currency} AND l.epoch_day BETWEEN ${start} AND ${end}
      UNION ALL
      SELECT 'transfer-out', t.id, t.epoch_day, t.created_at, -t.amount, a.name, t.note, a.icon, 0, a.color, NULL, 2
        FROM transfers t JOIN accounts a ON a.id = t.to_account_id
        WHERE t.from_account_id = ${accountId} AND t.currency = ${currency} AND t.epoch_day BETWEEN ${start} AND ${end}
      UNION ALL
      SELECT 'transfer-in', t.id, t.epoch_day, t.created_at, t.amount, a.name, t.note, a.icon, 0, a.color, NULL, 2
        FROM transfers t JOIN accounts a ON a.id = t.from_account_id
        WHERE t.to_account_id = ${accountId} AND t.currency = ${currency} AND t.epoch_day BETWEEN ${start} AND ${end}
      UNION ALL
      SELECT 'correction', j.id, j.epoch_day, j.created_at, j.amount, NULL, j.note, NULL, 0, NULL, NULL, 3
        FROM adjustments j
        WHERE j.account_id = ${accountId} AND j.currency = ${currency} AND j.epoch_day BETWEEN ${start} AND ${end}
    )
    ORDER BY epochDay DESC, at DESC, rank DESC, id DESC
    LIMIT ${limit}
  `);
  // A transfer and its fee share a timestamp; rank keeps the transfer above its fee.
  return rows.map(({ at: _at, rank: _rank, ...r }: (typeof rows)[number] & { at?: number; rank?: number }) => ({
    ...r,
    isEmoji: r.isEmoji === 1,
  }));
}

/** One account's balance at the end of a day (0 for an archived account that holds nothing). */
export function accountBalance(accountId: number, currency: string, upTo: number): number {
  return accountBalances(currency, upTo).find((a) => a.id === accountId)?.balance ?? 0;
}
