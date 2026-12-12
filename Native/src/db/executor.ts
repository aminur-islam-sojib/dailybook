import type { SQLiteDatabase } from 'expo-sqlite';

export type SqlValue = string | number | null;

/**
 * The few raw SQL operations bulk writers (backup import, later export and
 * restore) need. The app uses expo-sqlite; tests use Node's built-in SQLite
 * through the same interface, so the exact same code is tested.
 */
export interface SqlExecutor {
  run(sql: string, params?: SqlValue[]): { lastInsertRowId: number };
  all<T>(sql: string, params?: SqlValue[]): T[];
  /** Runs fn in one transaction: everything is saved, or nothing is. */
  transaction(fn: () => void): void;
}

export function expoExecutor(db: SQLiteDatabase): SqlExecutor {
  return {
    run: (sql, params = []) => ({ lastInsertRowId: db.runSync(sql, params).lastInsertRowId }),
    all: <T,>(sql: string, params: SqlValue[] = []) => db.getAllSync<T>(sql, params),
    transaction: (fn) => db.withTransactionSync(fn),
  };
}
