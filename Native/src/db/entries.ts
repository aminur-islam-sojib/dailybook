import { and, desc, eq, isNull } from 'drizzle-orm';

import { db } from './client';
import { categories, type Entry, entries } from './schema';

/** What the Add/Edit sheet saves. */
export type EntryInput = {
  categoryId: number;
  /** Minor units, > 0. Whether it's income or expense comes from the category. */
  amount: number;
  currency: string;
  epochDay: number;
  note: string | null;
  /** Where the money came from or went to. Left out: the account stays as it is (new entries: Cash). */
  accountId?: number;
};

function clean(input: EntryInput): EntryInput {
  if (!Number.isSafeInteger(input.amount) || input.amount <= 0) throw new Error('Amount must be more than zero');
  const note = input.note?.trim() ?? '';
  return { ...input, note: note === '' ? null : note };
}

export function addEntry(input: EntryInput, now: number = Date.now()): number {
  const row = db
    .insert(entries)
    .values({ ...clean(input), createdAt: now, updatedAt: now })
    .returning({ id: entries.id })
    .get();
  return row.id;
}

export function updateEntry(id: number, input: EntryInput, now: number = Date.now()): void {
  db.update(entries)
    .set({ ...clean(input), updatedAt: now })
    .where(eq(entries.id, id))
    .run();
}

export function getEntry(id: number): Entry | undefined {
  return db.select().from(entries).where(eq(entries.id, id)).get();
}

/** Deletes an entry and returns it, so Undo can put it back. */
export function deleteEntry(id: number): Entry | undefined {
  return db.delete(entries).where(eq(entries.id, id)).returning().get();
}

/** Puts back a deleted entry exactly as it was (same id, so nothing else changes). */
export function restoreEntry(row: Entry): void {
  db.insert(entries).values(row).onConflictDoNothing().run();
}

/** Puts an edited entry back to how it was before the edit. */
export function revertEntry(row: Entry): void {
  const { id, ...rest } = row;
  db.update(entries).set(rest).where(eq(entries.id, id)).run();
}

/** The category of the most recently added entry of this type, if still active. */
export function lastUsedCategoryId(type: 'EXPENSE' | 'INCOME'): number | null {
  const row = db
    .select({ id: categories.id })
    .from(entries)
    .innerJoin(categories, eq(entries.categoryId, categories.id))
    .where(and(eq(categories.type, type), isNull(categories.archivedAt)))
    .orderBy(desc(entries.createdAt), desc(entries.id))
    .limit(1)
    .get();
  return row?.id ?? null;
}
