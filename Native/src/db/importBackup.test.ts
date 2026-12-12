import { describe, expect, it } from 'vitest';

import { buildImportRows } from '@/lib/coinpie';
import { sampleBackup } from '@/lib/testing/sampleBackup';

import { importRows } from './importBackup';
import { createTestDatabase } from './testing/nodeSqlite';

const opts = { mergeSameNamePeople: true, keepLoanCategoryEntries: true, currency: 'BDT' };
const count = (t: ReturnType<typeof createTestDatabase>, table: string) =>
  (t.raw.prepare(`SELECT COUNT(*) AS n FROM ${table}`).get() as { n: number }).n;

function seedStarterCategories(t: ReturnType<typeof createTestDatabase>) {
  t.raw.exec(`
    INSERT INTO categories (name, type, icon, color, position, created_at) VALUES
      ('Food', 'EXPENSE', 'silverware-fork-knife', '#FF5A1F', 1, 1),
      ('Rent', 'EXPENSE', 'home', '#141210', 2, 1),
      ('Salary', 'INCOME', 'cash', '#1FA37A', 1, 1);
    INSERT INTO entries (amount, currency, category_id, epoch_day, created_at, updated_at) VALUES (999, 'BDT', 1, 20000, 5, 5);
  `);
}

describe('importRows', () => {
  it('replace: wipes existing data and imports everything', () => {
    const t = createTestDatabase();
    seedStarterCategories(t);
    const r = importRows(t.executor, buildImportRows(sampleBackup(), opts), 'replace', 1);
    expect(r).toMatchObject({ categoriesAdded: 8, entriesAdded: 5, peopleAdded: 2, loansAdded: 4, duplicatesSkipped: 0 });
    expect(count(t, 'categories')).toBe(8);
    expect(count(t, 'entries')).toBe(5);
    // Gift exists as both an expense and an income category.
    expect(t.raw.prepare("SELECT COUNT(*) AS n FROM categories WHERE name = 'Gift'").get()).toEqual({ n: 2 });
  });

  it('merge: reuses matching categories and keeps existing entries', () => {
    const t = createTestDatabase();
    seedStarterCategories(t);
    const r = importRows(t.executor, buildImportRows(sampleBackup(), opts), 'merge', 1);
    expect(r.categoriesMatched).toBe(2); // Food, Salary
    expect(r.categoriesAdded).toBe(6);
    expect(count(t, 'entries')).toBe(6);
    // New categories go after the existing ones.
    const transport = t.raw.prepare("SELECT position FROM categories WHERE name = 'Transport'").get() as { position: number };
    expect(transport.position).toBeGreaterThan(2);
  });

  it('merge twice: the second import adds nothing', () => {
    const t = createTestDatabase();
    const rows = buildImportRows(sampleBackup(), opts);
    importRows(t.executor, rows, 'merge', 1);
    const again = importRows(t.executor, rows, 'merge', 2);
    expect(again).toMatchObject({ entriesAdded: 0, loansAdded: 0, peopleAdded: 0, categoriesAdded: 0, duplicatesSkipped: 9 });
    expect(count(t, 'entries')).toBe(5);
    expect(count(t, 'loan_entries')).toBe(4);
  });

  it('merge after archiving a category: it stays archived and gets its entries', () => {
    const t = createTestDatabase();
    const rows = buildImportRows(sampleBackup(), opts);
    importRows(t.executor, rows, 'merge', 1);
    t.raw.exec("UPDATE categories SET archived_at = 7 WHERE name = 'Transport'");
    const again = importRows(t.executor, rows, 'merge', 2);
    expect(again).toMatchObject({ categoriesAdded: 0, entriesAdded: 0 });
    expect(t.raw.prepare("SELECT COUNT(*) AS n FROM categories WHERE name = 'Transport' AND archived_at IS NULL").get()).toEqual({ n: 0 });

    // A newer backup with another Transport entry adds it to the archived category, not a new copy.
    const newer = buildImportRows(sampleBackup(), opts);
    newer.entries.push({ ...newer.entries.find((x) => x.amount === 1000)!, createdAt: 999 });
    const r = importRows(t.executor, newer, 'merge', 3);
    expect(r).toMatchObject({ categoriesAdded: 0, entriesAdded: 1 });
    expect(
      t.raw.prepare("SELECT COUNT(*) AS n FROM entries JOIN categories c ON c.id = category_id WHERE c.name = 'Transport'").get(),
    ).toEqual({ n: 2 });
    expect(t.raw.prepare("SELECT COUNT(*) AS n FROM categories WHERE name = 'Transport'").get()).toEqual({ n: 1 });
  });

  it('merge after renaming a category does not bring back an empty copy', () => {
    const t = createTestDatabase();
    const rows = buildImportRows(sampleBackup(), opts);
    importRows(t.executor, rows, 'merge', 1);
    t.raw.exec("UPDATE categories SET name = 'Travel' WHERE name = 'Transport'");
    const again = importRows(t.executor, rows, 'merge', 2);
    expect(again.categoriesAdded).toBe(0);
    expect(t.raw.prepare("SELECT COUNT(*) AS n FROM categories WHERE name = 'Transport'").get()).toEqual({ n: 0 });
  });

  it('counts only categories that were already there as matched', () => {
    const t = createTestDatabase();
    const rows = buildImportRows(sampleBackup(), opts);
    rows.categories.push({ ...rows.categories.find((x) => x.name === 'Transport')!, key: 9998, name: 'transport' });
    const r = importRows(t.executor, rows, 'replace', 1);
    expect(r.categoriesMatched).toBe(0);
  });

  it('matches category names ignoring case in any alphabet', () => {
    const t = createTestDatabase();
    t.raw.exec(`INSERT INTO categories (name, type, icon, color, position, created_at) VALUES ('TRANSPORT', 'EXPENSE', 'bus', '#2F80ED', 1, 1), ('ÉDUCATION', 'EXPENSE', 'school', '#6E655C', 2, 1)`);
    const rows = buildImportRows(sampleBackup(), opts);
    rows.categories.push({ ...rows.categories[0]!, key: 9999, name: 'éducation' });
    const r = importRows(t.executor, rows, 'merge', 1);
    expect(t.raw.prepare("SELECT COUNT(*) AS n FROM categories WHERE lower(name) = 'transport'").get()).toEqual({ n: 1 });
    expect(t.raw.prepare("SELECT COUNT(*) AS n FROM categories WHERE name LIKE '%DUCATION' OR name LIKE '%ducation'").get()).toEqual({ n: 1 });
    expect(r.categoriesMatched).toBeGreaterThanOrEqual(2);
  });

  it('gives Rony one balance after merging the two Ronys', () => {
    const t = createTestDatabase();
    importRows(t.executor, buildImportRows(sampleBackup(), opts), 'replace', 1);
    const rows = t.raw
      .prepare(
        "SELECT p.name, SUM(CASE WHEN dir = 'GAVE' THEN amount ELSE -amount END) AS balance FROM loan_entries l JOIN people p ON p.id = l.person_id GROUP BY p.id ORDER BY p.id",
      )
      .all();
    expect(rows).toEqual([
      { name: 'Rony', balance: 250000 },
      { name: 'Nafis', balance: 6000 },
    ]);
  });

  it('saves nothing if something fails part-way', () => {
    const t = createTestDatabase();
    seedStarterCategories(t);
    const rows = buildImportRows(sampleBackup(), opts);
    rows.entries.push({ ...rows.entries[0]!, categoryKey: 12345, createdAt: 999 }); // no such category
    expect(() => importRows(t.executor, rows, 'replace', 1)).toThrow();
    expect(count(t, 'entries')).toBe(1); // the original entry is still there
    expect(count(t, 'categories')).toBe(3);
  });

  it('records the import in meta', () => {
    const t = createTestDatabase();
    importRows(t.executor, buildImportRows(sampleBackup(), opts), 'replace', 42);
    const meta = t.raw.prepare("SELECT value FROM meta WHERE key = 'last_import'").get() as { value: string };
    expect(JSON.parse(meta.value)).toMatchObject({ at: 42, mode: 'replace', entriesAdded: 5 });
  });
});
