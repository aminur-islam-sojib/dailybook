import { beforeEach, describe, expect, it, vi } from 'vitest';

import { createTestDatabase } from './testing/nodeSqlite';

const t = createTestDatabase();
vi.mock('./client', () => ({ db: t.db }));
const e = await import('./entries');

const base = { currency: 'BDT', epochDay: 20000, note: null };

beforeEach(() => {
  t.raw.exec(`
    DELETE FROM entries; DELETE FROM categories;
    INSERT INTO categories (id, name, type, icon, color, position, created_at) VALUES
      (1, 'Food', 'EXPENSE', 'silverware-fork-knife', '#FF5A1F', 1, 0),
      (2, 'Transport', 'EXPENSE', 'bus', '#2F80ED', 2, 0),
      (3, 'Old', 'EXPENSE', 'bus', '#000000', 3, 0),
      (11, 'Salary', 'INCOME', 'cash', '#1FA37A', 1, 0);
  `);
});

describe('entries', () => {
  it('adds, reads and updates an entry', () => {
    const id = e.addEntry({ ...base, categoryId: 1, amount: 12000, note: '  lunch ' }, 100);
    expect(e.getEntry(id)).toMatchObject({ amount: 12000, note: 'lunch', createdAt: 100, updatedAt: 100 });

    e.updateEntry(id, { ...base, categoryId: 2, amount: 5000, note: '   ' }, 200);
    expect(e.getEntry(id)).toMatchObject({ categoryId: 2, amount: 5000, note: null, createdAt: 100, updatedAt: 200 });
  });

  it('refuses a zero, negative or fractional amount', () => {
    expect(() => e.addEntry({ ...base, categoryId: 1, amount: 0 })).toThrow();
    expect(() => e.addEntry({ ...base, categoryId: 1, amount: -5 })).toThrow();
    expect(() => e.addEntry({ ...base, categoryId: 1, amount: 1.5 })).toThrow();
  });

  it('refuses a category that does not exist', () => {
    expect(() => e.addEntry({ ...base, categoryId: 999, amount: 100 })).toThrow();
  });

  it('delete then restore gives back the same row', () => {
    const id = e.addEntry({ ...base, categoryId: 1, amount: 777, note: 'tea' }, 50);
    const before = e.getEntry(id);
    const removed = e.deleteEntry(id);
    expect(removed).toEqual(before);
    expect(e.getEntry(id)).toBeUndefined();
    e.restoreEntry(removed!);
    expect(e.getEntry(id)).toEqual(before);
  });

  it('revert undoes an edit', () => {
    const id = e.addEntry({ ...base, categoryId: 1, amount: 777 }, 50);
    const before = e.getEntry(id)!;
    e.updateEntry(id, { ...base, categoryId: 2, amount: 1, epochDay: 1, note: 'x' }, 60);
    e.revertEntry(before);
    expect(e.getEntry(id)).toEqual(before);
  });

  it('remembers the last used category per type, skipping archived ones', () => {
    expect(e.lastUsedCategoryId('EXPENSE')).toBeNull();
    e.addEntry({ ...base, categoryId: 2, amount: 100 }, 10);
    e.addEntry({ ...base, categoryId: 11, amount: 100 }, 20);
    expect(e.lastUsedCategoryId('EXPENSE')).toBe(2);
    expect(e.lastUsedCategoryId('INCOME')).toBe(11);

    e.addEntry({ ...base, categoryId: 3, amount: 100 }, 30);
    expect(e.lastUsedCategoryId('EXPENSE')).toBe(3);
    t.raw.exec('UPDATE categories SET archived_at = 1 WHERE id = 3');
    expect(e.lastUsedCategoryId('EXPENSE')).toBe(2);
  });

  it('uses the newest entry by when it was added, not by its date', () => {
    e.addEntry({ ...base, categoryId: 1, amount: 100, epochDay: 30000 }, 10);
    e.addEntry({ ...base, categoryId: 2, amount: 100, epochDay: 10 }, 20); // back-dated, but added later
    expect(e.lastUsedCategoryId('EXPENSE')).toBe(2);
  });
});
