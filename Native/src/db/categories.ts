import { and, asc, count, eq, isNotNull, isNull, max, sql } from 'drizzle-orm';

import { categoryNameProblem, nameKey } from '@/lib/categoryIcons';

import { db } from './client';
import { categories, type Category, entries } from './schema';

export type CategoryType = 'EXPENSE' | 'INCOME';

/** What the category editor saves. */
export type CategoryInput = { name: string; icon: string; isEmoji: boolean; color: string };

/** A problem the user can fix (shown as-is in the editor). `duplicateOf` is set when the name is taken. */
export class CategoryError extends Error {
  constructor(
    message: string,
    readonly duplicateOf?: string,
  ) {
    super(message);
  }
}

/** db itself, or the handle inside db.transaction(). */
type Q = typeof db | Parameters<Parameters<typeof db.transaction>[0]>[0];

export type CategoryRow = Category & { entryCount: number };

// Table names written out: inside a correlated subquery Drizzle drops the
// table prefix, so "id" would wrongly mean the entry's own id.
const usage = sql<number>`(select count(*) from "entries" as "e" where "e"."category_id" = "categories"."id")`.mapWith(Number);

/** Active categories in the user's order, then archived ones (newest archived first), each with its entry count. */
export function listCategories(type: CategoryType): { active: CategoryRow[]; archived: CategoryRow[] } {
  const rows = db
    .select({ category: categories, entryCount: usage })
    .from(categories)
    .where(eq(categories.type, type))
    .orderBy(asc(categories.position), asc(categories.id))
    .all()
    .map((r) => ({ ...r.category, entryCount: r.entryCount }));
  return {
    active: rows.filter((c) => c.archivedAt === null),
    archived: rows.filter((c) => c.archivedAt !== null).sort((a, b) => (b.archivedAt ?? 0) - (a.archivedAt ?? 0)),
  };
}

export function entryCountFor(id: number): number {
  return db.select({ n: count() }).from(entries).where(eq(entries.categoryId, id)).get()?.n ?? 0;
}

function clean(input: CategoryInput, previousName?: string): CategoryInput {
  const problem = categoryNameProblem(input.name, previousName);
  if (problem) throw new CategoryError(problem);
  if (!input.icon) throw new CategoryError('Pick an icon or emoji.');
  if (!/^#[0-9A-Fa-f]{6}$/.test(input.color)) throw new CategoryError('Pick a colour.');
  return { ...input, name: input.name.trim() };
}

/** Active categories of a type may not share a name (compared with nameKey, so case doesn't count). */
function assertNameFree(q: Q, type: CategoryType, name: string, exceptId?: number) {
  const key = nameKey(name);
  const clash = q
    .select({ id: categories.id, name: categories.name })
    .from(categories)
    .where(and(eq(categories.type, type), isNull(categories.archivedAt)))
    .all()
    .find((c) => c.id !== exceptId && nameKey(c.name) === key);
  if (clash) {
    throw new CategoryError(
      `You already have a${type === 'EXPENSE' ? 'n expense' : 'n income'} category called "${clash.name}".`,
      clash.name,
    );
  }
}

function renumber(q: Q, type: CategoryType, orderedIds: number[]) {
  orderedIds.forEach((id, i) => {
    q.update(categories)
      .set({ position: i + 1 })
      .where(and(eq(categories.id, id), eq(categories.type, type)))
      .run();
  });
}

/**
 * Puts an active category back where its saved `position` was: before the
 * first other active category whose position is at least that (positions
 * can have gaps after archiving or deleting), then numbers the list 1..N so
 * no two share a place even if the list changed meanwhile.
 */
function placeAt(q: Q, type: CategoryType, id: number, position: number) {
  const rows = q
    .select({ id: categories.id, position: categories.position })
    .from(categories)
    .where(and(eq(categories.type, type), isNull(categories.archivedAt)))
    .orderBy(asc(categories.position), asc(categories.id))
    .all()
    .filter((r) => r.id !== id);
  const at = rows.filter((r) => r.position < position).length;
  const ids = rows.map((r) => r.id);
  ids.splice(at, 0, id);
  renumber(q, type, ids);
}

function nextPosition(q: Q, type: CategoryType): number {
  const row = q
    .select({ p: max(categories.position) })
    .from(categories)
    .where(and(eq(categories.type, type), isNull(categories.archivedAt)))
    .get();
  return (row?.p ?? 0) + 1;
}

export function createCategory(type: CategoryType, input: CategoryInput, now: number = Date.now()): number {
  const c = clean(input);
  assertNameFree(db, type, c.name);
  return db
    .insert(categories)
    .values({ ...c, type, position: nextPosition(db, type), createdAt: now })
    .returning({ id: categories.id })
    .get().id;
}

/** Name, icon and colour can change. The type can't: entries depend on it. */
export function updateCategory(id: number, input: CategoryInput): void {
  update(db, id, input);
}

function update(q: Q, id: number, input: CategoryInput) {
  const current = q.select().from(categories).where(eq(categories.id, id)).get();
  if (!current) throw new CategoryError('This category no longer exists.');
  const c = clean(input, current.name);
  // Only check when the name really changes, so an old clash doesn't block a colour change.
  if (current.archivedAt === null && nameKey(c.name) !== nameKey(current.name)) assertNameFree(q, current.type, c.name, id);
  q.update(categories).set(c).where(eq(categories.id, id)).run();
}

/**
 * Hides a category from the Add sheet. Its entries keep it, so history,
 * totals and charts still show its name, icon and colour.
 */
export function archiveCategory(id: number, now: number = Date.now()): void {
  const current = db.select().from(categories).where(eq(categories.id, id)).get();
  if (!current || current.archivedAt !== null) return;
  const active = db
    .select({ n: count() })
    .from(categories)
    .where(and(eq(categories.type, current.type), isNull(categories.archivedAt)))
    .get()?.n ?? 0;
  if (active <= 1) throw new CategoryError('Keep at least one category, or there would be nothing to pick when adding.');
  db.update(categories).set({ archivedAt: now }).where(eq(categories.id, id)).run();
}

/**
 * Brings an archived category back: at the end of the list, or at `position`
 * (Undo right after archiving uses its old place; the others move down).
 */
export function restoreCategory(id: number, position?: number): void {
  db.transaction((tx) => restore(tx, id, position));
}

function restore(q: Q, id: number, position?: number) {
  const current = q.select().from(categories).where(eq(categories.id, id)).get();
  if (!current || current.archivedAt === null) return;
  assertNameFree(q, current.type, current.name);
  q.update(categories)
    .set({ archivedAt: null, position: nextPosition(q, current.type) })
    .where(eq(categories.id, id))
    .run();
  if (position !== undefined) placeAt(q, current.type, id, position);
}

/**
 * Restore from the editor: saves what was changed on the form first, so a
 * new name can fix a clash with an active category. All or nothing.
 */
export function updateAndRestoreCategory(id: number, input: CategoryInput): void {
  db.transaction((tx) => {
    update(tx, id, input);
    restore(tx, id);
  });
}

/** Deletes a category for good. Only allowed when no entry uses it (otherwise archive it). */
export function deleteCategory(id: number): Category | undefined {
  if (entryCountFor(id) > 0) throw new CategoryError('This category has entries. Archive it instead, so they keep it.');
  const current = db.select().from(categories).where(eq(categories.id, id)).get();
  if (current && current.archivedAt === null) {
    const active = db
      .select({ n: count() })
      .from(categories)
      .where(and(eq(categories.type, current.type), isNull(categories.archivedAt)))
      .get()?.n ?? 0;
    if (active <= 1) throw new CategoryError('Keep at least one category, or there would be nothing to pick when adding.');
  }
  return db.delete(categories).where(eq(categories.id, id)).returning().get();
}

/**
 * Undo for deleteCategory: puts the row back as it was, in its old place.
 * If an active category took its name meanwhile, it comes back archived
 * rather than not at all.
 */
export function undeleteCategory(row: Category): void {
  db.transaction((tx) => {
    let archivedAt = row.archivedAt;
    if (archivedAt === null) {
      try {
        assertNameFree(tx, row.type, row.name);
      } catch {
        archivedAt = Date.now();
      }
    }
    const inserted = tx.insert(categories).values({ ...row, archivedAt }).onConflictDoNothing().returning({ id: categories.id }).get();
    if (inserted && archivedAt === null) placeAt(tx, row.type, row.id, row.position);
  });
}

/** Saves a new order for the active categories of a type (ids listed top to bottom). */
export function reorderCategories(type: CategoryType, orderedIds: number[]): void {
  db.transaction((tx) => renumber(tx, type, orderedIds));
}

/** Moves one category up (-1) or down (+1) in the active list. Returns false at either end. */
export function moveCategory(id: number, direction: -1 | 1): boolean {
  const current = db.select().from(categories).where(eq(categories.id, id)).get();
  if (!current || current.archivedAt !== null) return false;
  const ids = listCategories(current.type).active.map((c) => c.id);
  const from = ids.indexOf(id);
  const to = from + direction;
  if (from < 0 || to < 0 || to >= ids.length) return false;
  [ids[from], ids[to]] = [ids[to]!, ids[from]!];
  reorderCategories(current.type, ids);
  return true;
}

/** True if there is any archived category of this type (for the "Archived" section). */
export function hasArchived(type: CategoryType): boolean {
  return !!db
    .select({ id: categories.id })
    .from(categories)
    .where(and(eq(categories.type, type), isNotNull(categories.archivedAt)))
    .get();
}
