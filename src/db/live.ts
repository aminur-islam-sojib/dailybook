import { addDatabaseChangeListener } from 'expo-sqlite';
import { useCallback, useMemo, useSyncExternalStore } from 'react';

import { sqlite } from './client';

/**
 * Live queries.
 *
 * Why not Drizzle's own useLiveQuery (spike S2, decided by reading its source
 * in drizzle-orm 0.45): it only watches the query's FROM table, so a join
 * with categories doesn't refresh when a category changes; it re-runs once
 * per changed row (an import of 1,000 rows = 1,000 re-queries); and it runs
 * asynchronously, so the first render is always empty.
 *
 * This hook runs the query synchronously during render (screens show real
 * data on their first frame), lists the tables it depends on explicitly, and
 * batches change events so a bulk write causes one re-run per screen.
 */

export type TableName = 'accounts' | 'categories' | 'entries' | 'people' | 'loan_entries' | 'transfers' | 'adjustments' | 'meta';

type Listener = () => void;
const listeners = new Map<string, Set<Listener>>();
/** Bumped once per batch of changes to a table. */
const versions = new Map<string, number>();
const pending = new Set<string>();
let flushScheduled = false;
let started = false;

function flush() {
  flushScheduled = false;
  const toNotify = new Set<Listener>();
  for (const table of pending) {
    versions.set(table, (versions.get(table) ?? 0) + 1);
    listeners.get(table)?.forEach((l) => toNotify.add(l));
  }
  pending.clear();
  toNotify.forEach((l) => l());
}

function startListening() {
  if (started) return;
  started = true;
  addDatabaseChangeListener((event) => {
    if (event.databaseFilePath && event.databaseFilePath !== sqlite.databasePath) return;
    pending.add(event.tableName);
    if (!flushScheduled) {
      flushScheduled = true;
      setTimeout(flush, 0);
    }
  });
}

export function subscribeTables(tables: readonly string[], listener: Listener): () => void {
  startListening();
  for (const t of tables) {
    let set = listeners.get(t);
    if (!set) listeners.set(t, (set = new Set()));
    set.add(listener);
  }
  return () => tables.forEach((t) => listeners.get(t)?.delete(listener));
}

/**
 * const load = useCallback(() => totalsByCategory('EXPENSE', currency, range), [currency, range]);
 * const totals = useLiveQuery(['entries', 'categories'], load);
 *
 * `run` must be synchronous (Drizzle's `.all()` / `.get()` on this driver)
 * and memoised with useCallback; it re-runs when its inputs change or when
 * one of the listed tables changes. Keep these queries small: aggregates
 * with indexes, not whole tables.
 */
export function useLiveQuery<T>(tables: readonly TableName[], run: () => T): T {
  const key = tables.join(',');
  const subscribe = useCallback((onChange: () => void) => subscribeTables(key.split(','), onChange), [key]);
  // A string of per-table versions: changes whenever any listed table changes.
  // useSyncExternalStore also catches writes that land before it subscribes.
  const snapshot = useSyncExternalStore(subscribe, () =>
    key
      .split(',')
      .map((t) => versions.get(t) ?? 0)
      .join('|'),
  );
  return useMemo(() => {
    void snapshot; // re-run when the tables change
    return run();
  }, [run, snapshot]);
}
