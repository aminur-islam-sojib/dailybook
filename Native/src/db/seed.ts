import { count } from 'drizzle-orm';

import type { Db } from './client';
import { categories } from './schema';

type SeedCategory = { name: string; icon: string; color: string };

/** Icon values are MaterialCommunityIcons names. */
const EXPENSE: SeedCategory[] = [
  { name: 'Food', icon: 'silverware-fork-knife', color: '#FF5A1F' },
  { name: 'Transport', icon: 'bus', color: '#2F80ED' },
  { name: 'Rent', icon: 'home', color: '#141210' },
  { name: 'Bills', icon: 'receipt', color: '#F2B705' },
  { name: 'Shopping', icon: 'shopping', color: '#E5484D' },
  { name: 'Health', icon: 'medical-bag', color: '#1FA37A' },
  { name: 'Mobile & Net', icon: 'wifi', color: '#12A4B7' },
  { name: 'Family', icon: 'account-group', color: '#A0522D' },
  { name: 'Fun', icon: 'movie-open', color: '#FF8A4C' },
  { name: 'Education', icon: 'school', color: '#6E655C' },
];

const INCOME: SeedCategory[] = [
  { name: 'Salary', icon: 'cash', color: '#1FA37A' },
  { name: 'Business', icon: 'storefront', color: '#FF5A1F' },
  { name: 'Freelance', icon: 'laptop', color: '#2F80ED' },
  { name: 'Gift', icon: 'gift', color: '#E5484D' },
  { name: 'Other', icon: 'piggy-bank', color: '#141210' },
];

/** Adds the starter categories on first launch only. */
export function seedIfEmpty(db: Db): void {
  const row = db.select({ n: count() }).from(categories).get();
  if ((row?.n ?? 0) > 0) return;
  const now = Date.now();
  db.transaction((tx) => {
    const rows = [
      ...EXPENSE.map((c, i) => ({ ...c, type: 'EXPENSE' as const, position: i + 1 })),
      ...INCOME.map((c, i) => ({ ...c, type: 'INCOME' as const, position: i + 1 })),
    ];
    tx.insert(categories).values(rows.map((r) => ({ ...r, isEmoji: false, createdAt: now }))).run();
  });
}
