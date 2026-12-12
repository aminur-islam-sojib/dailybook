// Tests only: stands in for expo-sqlite, which needs a phone or browser.
// Tests build their database with ./nodeSqlite instead.
export function addDatabaseChangeListener() {
  return { remove() {} };
}
export function openDatabaseSync(): never {
  throw new Error('Use createTestDatabase() in tests');
}
export type SQLiteDatabase = unknown;
