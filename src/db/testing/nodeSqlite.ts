/// <reference types="node" />
/**
 * Test helper: an in-memory database from Node's built-in SQLite, shaped like
 * the parts of expo-sqlite that Drizzle and our importer use. Lets tests run
 * the app's real query code synchronously, exactly as on the phone.
 */
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { DatabaseSync, type SQLInputValue } from 'node:sqlite';

import { drizzle } from 'drizzle-orm/expo-sqlite';
import type { SQLiteDatabase } from 'expo-sqlite';

import type { SqlExecutor, SqlValue } from '../executor';
import * as schema from '../schema';

export function createTestDatabase() {
  const raw = new DatabaseSync(':memory:');
  raw.exec('PRAGMA foreign_keys = ON');
  // Every migration in journal order, exactly what the phone runs.
  const dir = path.join(import.meta.dirname, '../../../drizzle');
  const journal = JSON.parse(readFileSync(path.join(dir, 'meta/_journal.json'), 'utf8')) as { entries: { tag: string }[] };
  for (const { tag } of journal.entries) {
    const migration = readFileSync(path.join(dir, `${tag}.sql`), 'utf8');
    for (const stmt of migration.split('--> statement-breakpoint')) raw.exec(stmt);
  }

  const toParams = (params: unknown) => ((params ?? []) as SQLInputValue[]).map((p) => (typeof p === 'boolean' ? Number(p) : p));

  const fakeExpo = {
    prepareSync(sql: string) {
      const stmt = raw.prepare(sql);
      return {
        executeSync(params: unknown) {
          const p = toParams(params);
          if (stmt.columns().length === 0) {
            const r = stmt.run(...p);
            return { changes: Number(r.changes), lastInsertRowId: Number(r.lastInsertRowid), getAllSync: () => [], getFirstSync: () => null };
          }
          const rows = stmt.all(...p);
          return { changes: 0, lastInsertRowId: 0, getAllSync: () => rows, getFirstSync: () => rows[0] ?? null };
        },
        executeForRawResultSync(params: unknown) {
          stmt.setReturnArrays(true);
          const rows = stmt.all(...toParams(params));
          stmt.setReturnArrays(false);
          return { getAllSync: () => rows };
        },
        finalizeSync() {},
      };
    },
  } as unknown as SQLiteDatabase;

  const db = drizzle(fakeExpo, { schema });

  const executor: SqlExecutor = {
    run: (sql, params: SqlValue[] = []) => ({ lastInsertRowId: Number(raw.prepare(sql).run(...params).lastInsertRowid) }),
    all: <T,>(sql: string, params: SqlValue[] = []) => raw.prepare(sql).all(...params) as T[],
    transaction: (fn) => {
      raw.exec('BEGIN');
      try {
        fn();
        raw.exec('COMMIT');
      } catch (e) {
        raw.exec('ROLLBACK');
        throw e;
      }
    },
  };

  return { raw, db, executor };
}
