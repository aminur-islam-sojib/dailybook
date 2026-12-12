import { asc, count, desc, eq, sql } from 'drizzle-orm';

import { nameKey } from '@/lib/categoryIcons';

import { db } from './client';
import { type LoanEntry, loanEntries, type Person, people } from './schema';

/**
 * Lend & Borrow. Every record is money that moved between you and a person:
 *   GAVE: money left you (you lent, or you paid back what you borrowed)
 *   GOT:  money came to you (you borrowed, or they paid you back)
 * A person's balance is GAVE − GOT, per currency. Above zero they owe you;
 * below zero you owe them.
 */
export type LoanDir = 'GAVE' | 'GOT';

export type LoanInput = {
  personId: number;
  dir: LoanDir;
  amount: number;
  currency: string;
  epochDay: number;
  note: string | null;
  /** Which account the money left or came into. Left out: unchanged (new records: Cash). */
  accountId?: number;
};

/** A problem the user can fix (shown as-is). */
export class LoanError extends Error {}

export type CurrencyBalance = { currency: string; balance: number };

export type PersonRow = Person & {
  /** Non-zero balances only, biggest first. Empty = settled. */
  balances: CurrencyBalance[];
  records: number;
  lastDay: number | null;
};

const signed = sql<number>`coalesce(sum(case when ${loanEntries.dir} = 'GAVE' then ${loanEntries.amount} else -${loanEntries.amount} end), 0)`.mapWith(Number);

/** Everyone, with their balances: people with money still open first (latest activity first), then settled people. */
export function listPeople(): PersonRow[] {
  const all = db.select().from(people).orderBy(asc(people.name)).all();
  const sums = db
    .select({ personId: loanEntries.personId, currency: loanEntries.currency, balance: signed })
    .from(loanEntries)
    .groupBy(loanEntries.personId, loanEntries.currency)
    .all();
  const activity = db
    .select({ personId: loanEntries.personId, n: count(), last: sql<number>`max(${loanEntries.epochDay})`.mapWith(Number) })
    .from(loanEntries)
    .groupBy(loanEntries.personId)
    .all();
  const rows = all.map((p) => {
    const a = activity.find((x) => x.personId === p.id);
    return {
      ...p,
      balances: sums
        .filter((s) => s.personId === p.id && s.balance !== 0)
        .map(({ currency, balance }) => ({ currency, balance }))
        .sort((x, y) => Math.abs(y.balance) - Math.abs(x.balance)),
      records: a?.n ?? 0,
      lastDay: a?.last ?? null,
    };
  });
  const open = rows.filter((r) => r.balances.length > 0).sort((x, y) => (y.lastDay ?? 0) - (x.lastDay ?? 0) || x.id - y.id);
  const settled = rows.filter((r) => r.balances.length === 0);
  return [...open, ...settled];
}

/** What everyone owes you, and what you owe, in one currency. */
export function owedTotals(currency: string): { toGet: number; toGive: number } {
  const rows = db
    .select({ balance: signed })
    .from(loanEntries)
    .where(eq(loanEntries.currency, currency))
    .groupBy(loanEntries.personId)
    .all();
  return {
    toGet: rows.filter((r) => r.balance > 0).reduce((s, r) => s + r.balance, 0),
    toGive: rows.filter((r) => r.balance < 0).reduce((s, r) => s - r.balance, 0),
  };
}

export function getPerson(id: number): Person | undefined {
  return db.select().from(people).where(eq(people.id, id)).get();
}

/** One person's balance per currency (zero ones included, so a settled currency still shows). */
export function personBalances(personId: number): CurrencyBalance[] {
  return db
    .select({ currency: loanEntries.currency, balance: signed })
    .from(loanEntries)
    .where(eq(loanEntries.personId, personId))
    .groupBy(loanEntries.currency)
    .orderBy(desc(sql`abs(${signed})`))
    .all();
}

export type HistoryRow = LoanEntry & {
  /** The person's balance in this currency just after this record. */
  balanceAfter: number;
  /** In plain words, from your side: lent, paid you back, borrowed, you paid back. */
  kind: 'lent' | 'repaidToYou' | 'borrowed' | 'youRepaid';
};

/** Words for a record, from the balance just before it. */
export function kindOf(dir: LoanDir, balanceBefore: number): HistoryRow['kind'] {
  if (dir === 'GAVE') return balanceBefore < 0 ? 'youRepaid' : 'lent';
  return balanceBefore > 0 ? 'repaidToYou' : 'borrowed';
}

/** A person's records, newest first, each with the running balance after it. */
export function personHistory(personId: number): HistoryRow[] {
  const rows = db
    .select()
    .from(loanEntries)
    .where(eq(loanEntries.personId, personId))
    .orderBy(asc(loanEntries.epochDay), asc(loanEntries.createdAt), asc(loanEntries.id))
    .all();
  const running = new Map<string, number>();
  const out = rows.map((r) => {
    const before = running.get(r.currency) ?? 0;
    const after = before + (r.dir === 'GAVE' ? r.amount : -r.amount);
    running.set(r.currency, after);
    return { ...r, balanceAfter: after, kind: kindOf(r.dir, before) };
  });
  return out.reverse();
}

export const PERSON_NAME_MAX = 40;

/** Finds a person by name, ignoring case and outer spaces. */
export function findPersonByName(name: string): Person | undefined {
  const key = nameKey(name);
  return db
    .select()
    .from(people)
    .all()
    .find((p) => nameKey(p.name) === key);
}

function cleanPerson(name: string, phone?: string | null): { name: string; phone: string | null } {
  const n = name.trim();
  if (!n) throw new LoanError('Type a name.');
  if (n.length > PERSON_NAME_MAX) throw new LoanError(`Keep the name under ${PERSON_NAME_MAX} characters.`);
  const ph = phone?.trim() ?? '';
  return { name: n, phone: ph === '' ? null : ph };
}

/** Adds a person; names must be unique (ignoring case), so one person never splits into two. */
export function createPerson(name: string, phone: string | null = null, now: number = Date.now()): number {
  const p = cleanPerson(name, phone);
  const clash = findPersonByName(p.name);
  if (clash) throw new LoanError(`"${clash.name}" is already in your list.`);
  return db.insert(people).values({ ...p, createdAt: now }).returning({ id: people.id }).get().id;
}

export function updatePerson(id: number, name: string, phone: string | null): void {
  const current = getPerson(id);
  if (!current) throw new LoanError('This person is no longer in your list.');
  const p = cleanPerson(name, phone);
  const clash = findPersonByName(p.name);
  if (clash && clash.id !== id) throw new LoanError(`"${clash.name}" is already in your list.`);
  db.update(people).set(p).where(eq(people.id, id)).run();
}

/** Deletes a person and all their records. Returns them, so Undo can put everything back. */
export function deletePerson(id: number): { person: Person; records: LoanEntry[] } | undefined {
  return db.transaction((tx) => {
    const person = tx.select().from(people).where(eq(people.id, id)).get();
    if (!person) return undefined;
    const records = tx.delete(loanEntries).where(eq(loanEntries.personId, id)).returning().all();
    tx.delete(people).where(eq(people.id, id)).run();
    return { person, records };
  });
}

export function undeletePerson(saved: { person: Person; records: LoanEntry[] }): void {
  db.transaction((tx) => {
    tx.insert(people).values(saved.person).onConflictDoNothing().run();
    for (const r of saved.records) tx.insert(loanEntries).values(r).onConflictDoNothing().run();
  });
}

function cleanLoan(input: LoanInput): LoanInput {
  if (!Number.isSafeInteger(input.amount) || input.amount <= 0) throw new LoanError('Type an amount more than zero.');
  if (!getPerson(input.personId)) throw new LoanError('Pick a person.');
  const note = input.note?.trim() ?? '';
  return { ...input, note: note === '' ? null : note };
}

export function addLoan(input: LoanInput, now: number = Date.now()): number {
  return db
    .insert(loanEntries)
    .values({ ...cleanLoan(input), createdAt: now })
    .returning({ id: loanEntries.id })
    .get().id;
}

export function getLoan(id: number): LoanEntry | undefined {
  return db.select().from(loanEntries).where(eq(loanEntries.id, id)).get();
}

export function updateLoan(id: number, input: LoanInput): void {
  db.update(loanEntries).set(cleanLoan(input)).where(eq(loanEntries.id, id)).run();
}

/** Puts an edited record back to how it was (Undo after an edit). */
export function revertLoan(row: LoanEntry): void {
  const { id, ...rest } = row;
  db.update(loanEntries).set(rest).where(eq(loanEntries.id, id)).run();
}

export function deleteLoan(id: number): LoanEntry | undefined {
  return db.delete(loanEntries).where(eq(loanEntries.id, id)).returning().get();
}

export function restoreLoan(row: LoanEntry): void {
  // Only if the person is still there (they may have been deleted meanwhile).
  if (getPerson(row.personId)) db.insert(loanEntries).values(row).onConflictDoNothing().run();
}

/**
 * Settles one currency with a person: records the payment that brings the
 * balance to zero (they pay you, or you pay them). Returns the new record's
 * id, or null if there was nothing to settle.
 */
export function settleUp(personId: number, currency: string, epochDay: number, now: number = Date.now()): number | null {
  const balance = personBalances(personId).find((b) => b.currency === currency)?.balance ?? 0;
  if (balance === 0) return null;
  return addLoan(
    { personId, currency, epochDay, dir: balance > 0 ? 'GOT' : 'GAVE', amount: Math.abs(balance), note: 'Settled up' },
    now,
  );
}
