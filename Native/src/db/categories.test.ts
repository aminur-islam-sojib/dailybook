import { beforeEach, describe, expect, it, vi } from 'vitest';

import { monthRange, toEpochDay } from '@/lib/date';

import { createTestDatabase } from './testing/nodeSqlite';

const t = createTestDatabase();
vi.mock('./client', () => ({ db: t.db }));
const c = await import('./categories');
const q = await import('./queries');
const e = await import('./entries');

const style = { icon: 'bus', isEmoji: false, color: '#2F80ED' };
const day = toEpochDay(2026, 12, 8);
const names = (type: 'EXPENSE' | 'INCOME' = 'EXPENSE') => c.listCategories(type).active.map((x) => x.name);

beforeEach(() => {
  t.raw.exec(`
    DELETE FROM entries; DELETE FROM categories;
    INSERT INTO categories (id, name, type, icon, color, position, created_at) VALUES
      (1, 'Food', 'EXPENSE', 'silverware-fork-knife', '#FF5A1F', 1, 0),
      (2, 'Transport', 'EXPENSE', 'bus', '#2F80ED', 2, 0),
      (3, 'Rent', 'EXPENSE', 'home', '#141210', 3, 0),
      (11, 'Salary', 'INCOME', 'cash', '#1FA37A', 1, 0);
  `);
});

describe('create and edit', () => {
  it('adds a category at the end of its list', () => {
    const id = c.createCategory('EXPENSE', { ...style, name: '  Tea  ' }, 5);
    expect(names()).toEqual(['Food', 'Transport', 'Rent', 'Tea']);
    expect(c.listCategories('EXPENSE').active.at(-1)).toMatchObject({ id, name: 'Tea', position: 4, createdAt: 5 });
  });

  it('allows emoji icons', () => {
    const id = c.createCategory('EXPENSE', { name: 'Coffee', icon: '☕', isEmoji: true, color: '#A0522D' });
    expect(q.getCategory(id)).toMatchObject({ icon: '☕', isEmoji: true });
  });

  it('refuses a duplicate name of the same type, ignoring case', () => {
    expect(() => c.createCategory('EXPENSE', { ...style, name: 'food' })).toThrow(c.CategoryError);
    expect(() => c.createCategory('INCOME', { ...style, name: 'Food' })).not.toThrow(); // other type is fine
  });

  it('refuses empty or overly long names, missing icons and bad colours', () => {
    expect(() => c.createCategory('EXPENSE', { ...style, name: ' ' })).toThrow(c.CategoryError);
    expect(() => c.createCategory('EXPENSE', { ...style, name: 'x'.repeat(31) })).toThrow(c.CategoryError);
    expect(() => c.createCategory('EXPENSE', { ...style, name: 'A', icon: '' })).toThrow(c.CategoryError);
    expect(() => c.createCategory('EXPENSE', { ...style, name: 'A', color: 'red' })).toThrow(c.CategoryError);
  });

  it('edits name, icon and colour; renaming to its own name in a new case is fine', () => {
    c.updateCategory(2, { name: 'transport', icon: 'car', isEmoji: false, color: '#000000' });
    expect(q.getCategory(2)).toMatchObject({ name: 'transport', icon: 'car', color: '#000000', type: 'EXPENSE' });
    expect(() => c.updateCategory(2, { ...style, name: 'Food' })).toThrow(c.CategoryError);
  });
});

describe('names', () => {
  it('ignores case in any alphabet, not just A-Z', () => {
    c.createCategory('EXPENSE', { ...style, name: 'Éducation' });
    expect(() => c.createCategory('EXPENSE', { ...style, name: 'éDUCATION' })).toThrow(c.CategoryError);
    c.createCategory('EXPENSE', { ...style, name: 'Прочее' });
    expect(() => c.createCategory('EXPENSE', { ...style, name: 'прочее' })).toThrow(c.CategoryError);
  });

  it('tells which name is taken', () => {
    try {
      c.createCategory('EXPENSE', { ...style, name: 'food ' });
      expect.unreachable();
    } catch (err) {
      expect((err as InstanceType<typeof c.CategoryError>).duplicateOf).toBe('Food');
    }
  });

  it('an imported name longer than allowed can stay when only the colour or icon changes', () => {
    const long = 'Mobile recharge & internet bills';
    t.raw.exec(`UPDATE categories SET name = '${long}' WHERE id = 3`);
    c.updateCategory(3, { ...style, name: long });
    expect(q.getCategory(3)).toMatchObject({ name: long, icon: 'bus' });
    expect(() => c.updateCategory(3, { ...style, name: long + '!' })).toThrow(c.CategoryError);
  });
});

describe('order', () => {
  it('moves categories up and down, stopping at the ends', () => {
    expect(c.moveCategory(3, -1)).toBe(true);
    expect(names()).toEqual(['Food', 'Rent', 'Transport']);
    expect(c.moveCategory(1, -1)).toBe(false);
    expect(c.moveCategory(2, 1)).toBe(false);
    expect(c.listCategories('EXPENSE').active.map((x) => x.position)).toEqual([1, 2, 3]);
  });

  it('the Add sheet uses the same order', () => {
    c.reorderCategories('EXPENSE', [3, 1, 2]);
    expect(q.activeCategories('EXPENSE').map((x) => x.name)).toEqual(['Rent', 'Food', 'Transport']);
  });
});

describe('archive, restore, delete', () => {
  it('archived categories leave the Add sheet but keep their entries in history and totals', () => {
    e.addEntry({ categoryId: 2, amount: 12000, currency: 'BDT', epochDay: day, note: null });
    c.archiveCategory(2, 99);

    expect(q.activeCategories('EXPENSE').map((x) => x.name)).toEqual(['Food', 'Rent']);
    const lists = c.listCategories('EXPENSE');
    expect(lists.archived).toMatchObject([{ id: 2, name: 'Transport', archivedAt: 99, entryCount: 1 }]);

    const range = monthRange(2026, 12);
    expect(q.recentEntries('BDT', day)).toMatchObject([{ categoryName: 'Transport', icon: 'bus', color: '#2F80ED' }]);
    expect(q.totalsByCategory('EXPENSE', 'BDT', range)).toMatchObject([{ name: 'Transport', total: 12000 }]);
    expect(q.periodSummary('BDT', range).expense).toBe(12000);
  });

  it('restores to the end of the list', () => {
    c.archiveCategory(1);
    c.restoreCategory(1);
    expect(names()).toEqual(['Transport', 'Rent', 'Food']);
  });

  it('undo of an archive puts it back in its old place', () => {
    c.archiveCategory(2);
    c.restoreCategory(2, 2);
    expect(names()).toEqual(['Food', 'Transport', 'Rent']);
  });

  it('undo after the list was reordered puts it back without sharing a place', () => {
    c.archiveCategory(2); // Food, Rent
    c.moveCategory(3, -1); // Rent, Food
    c.restoreCategory(2, 2);
    expect(names()).toEqual(['Rent', 'Transport', 'Food']);
    expect(c.listCategories('EXPENSE').active.map((x) => x.position)).toEqual([1, 2, 3]);
    expect(q.activeCategories('EXPENSE').map((x) => x.name)).toEqual(['Rent', 'Transport', 'Food']);
  });

  it('undo goes back to the right place when earlier archives left gaps', () => {
    c.createCategory('EXPENSE', { ...style, name: 'Fun' }); // Food1 Transport2 Rent3 Fun4
    c.archiveCategory(1); // gap at 1
    c.archiveCategory(3);
    c.restoreCategory(3, 3);
    expect(names()).toEqual(['Transport', 'Rent', 'Fun']);
    const removed = c.deleteCategory(c.listCategories('EXPENSE').active.find((x) => x.name === 'Rent')!.id)!;
    c.undeleteCategory(removed);
    expect(names()).toEqual(['Transport', 'Rent', 'Fun']);
  });

  it('an old case-only clash does not block changing the colour', () => {
    t.raw.exec("UPDATE categories SET name = 'Éducation' WHERE id = 2; UPDATE categories SET name = 'éducation' WHERE id = 3");
    expect(() => c.updateCategory(2, { ...style, name: 'Éducation', color: '#1FA37A' })).not.toThrow();
  });

  it('restoring from the editor saves a new name first, so a clash can be fixed in one go', () => {
    c.archiveCategory(1);
    c.createCategory('EXPENSE', { ...style, name: 'Food' });
    expect(() => c.updateAndRestoreCategory(1, { ...style, name: 'food' })).toThrow(c.CategoryError);
    expect(q.getCategory(1)).toMatchObject({ name: 'Food', icon: 'silverware-fork-knife' }); // nothing saved
    expect(q.getCategory(1)?.archivedAt).not.toBeNull();
    c.updateAndRestoreCategory(1, { ...style, name: 'Old food' });
    expect(q.getCategory(1)).toMatchObject({ name: 'Old food', icon: 'bus', archivedAt: null });
  });

  it('will not restore over an active category with the same name', () => {
    c.archiveCategory(1);
    c.createCategory('EXPENSE', { ...style, name: 'Food' });
    expect(() => c.restoreCategory(1)).toThrow(c.CategoryError);
    // renaming the archived one first makes it possible
    c.updateCategory(1, { ...style, name: 'Old food' });
    c.restoreCategory(1);
    expect(names()).toContain('Old food');
  });

  it('undo of a delete after a reorder keeps places unique; a taken name brings it back archived', () => {
    const removed = c.deleteCategory(2)!;
    c.moveCategory(3, -1); // Rent, Food
    c.undeleteCategory(removed);
    expect(names()).toEqual(['Rent', 'Transport', 'Food']);
    expect(c.listCategories('EXPENSE').active.map((x) => x.position)).toEqual([1, 2, 3]);

    const again = c.deleteCategory(2)!;
    c.createCategory('EXPENSE', { ...style, name: 'TRANSPORT' });
    c.undeleteCategory(again);
    expect(c.listCategories('EXPENSE').archived.map((x) => x.name)).toEqual(['Transport']);
  });

  it('keeps at least one active category of each type', () => {
    expect(() => c.archiveCategory(11)).toThrow(c.CategoryError);
    expect(() => c.deleteCategory(11)).toThrow(c.CategoryError);
  });

  it('deletes only unused categories, and undo puts them back', () => {
    e.addEntry({ categoryId: 1, amount: 100, currency: 'BDT', epochDay: day, note: null });
    expect(() => c.deleteCategory(1)).toThrow(c.CategoryError);

    const removed = c.deleteCategory(3)!;
    expect(names()).toEqual(['Food', 'Transport']);
    c.undeleteCategory(removed);
    expect(names()).toEqual(['Food', 'Transport', 'Rent']);
    expect(q.getCategory(3)).toEqual(removed);
  });

  it('counts entries per category', () => {
    e.addEntry({ categoryId: 1, amount: 100, currency: 'BDT', epochDay: day, note: null });
    e.addEntry({ categoryId: 1, amount: 200, currency: 'USD', epochDay: day, note: null });
    expect(c.listCategories('EXPENSE').active.map((x) => x.entryCount)).toEqual([2, 0, 0]);
    expect(c.entryCountFor(1)).toBe(2);
  });
});
