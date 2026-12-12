import { createMMKV } from 'react-native-mmkv';
import { useCallback, useMemo, useSyncExternalStore } from 'react';

import { DEFAULT_CURRENCY } from '@/lib/currency';

/**
 * Small user settings, read synchronously at startup (no wrong-theme flash).
 * Real data lives in SQLite, never here.
 */
export const storage = createMMKV({ id: 'settings' });

export type ThemeMode = 'system' | 'light' | 'dark';

export type Settings = {
  themeMode: ThemeMode;
  /** Multiplies every font size: 0.9 / 1 / 1.15 / 1.3 */
  textScale: number;
  mainCurrency: string;
  /** Android folder (content:// uri) the last backup went to; null until one is picked. */
  backupFolder: string | null;
  /** "Not now" on Home's "Set up your accounts" card. */
  accountsSetupDismissed: boolean;
};

const DEFAULTS: Settings = {
  themeMode: 'system',
  textScale: 1,
  mainCurrency: DEFAULT_CURRENCY,
  backupFolder: null,
  accountsSetupDismissed: false,
};

function parse<K extends keyof Settings>(key: K, raw: string | undefined): Settings[K] {
  if (raw === undefined) return DEFAULTS[key];
  try {
    return JSON.parse(raw) as Settings[K];
  } catch {
    return DEFAULTS[key];
  }
}

export function getSetting<K extends keyof Settings>(key: K): Settings[K] {
  return parse(key, storage.getString(key));
}

export function setSetting<K extends keyof Settings>(key: K, value: Settings[K]): void {
  storage.set(key, JSON.stringify(value));
}

export function useSetting<K extends keyof Settings>(key: K): [Settings[K], (v: Settings[K]) => void] {
  const subscribe = useCallback(
    (onChange: () => void) => {
      const l = storage.addOnValueChangedListener((changed) => {
        if (changed === key) onChange();
      });
      return () => l.remove();
    },
    [key],
  );
  const raw = useSyncExternalStore(subscribe, () => storage.getString(key));
  const value = useMemo(() => parse(key, raw), [key, raw]);
  const set = useCallback((v: Settings[K]) => setSetting(key, v), [key]);
  return [value, set];
}
