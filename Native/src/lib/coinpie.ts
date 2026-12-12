/**
 * Reads backups exported by the CoinPie app (format version 2) and turns
 * them into rows for our database. Pure functions: no database access here,
 * so everything is unit-tested. src/db/importBackup.ts does the writing.
 */

export type CoinPieCategory = {
  id: number;
  name: string;
  type: 'EXPENSE' | 'INCOME';
  icon: string;
  emoji: boolean;
  color: number;
  position: number;
};
export type CoinPieEntry = { id: number; amount: number; categoryId: number; epochDay: number; createdAt: number; note?: string };
export type CoinPiePerson = { id: number; name: string; phone?: string; createdAt: number };
export type CoinPieLoan = { id: number; personId: number; dir: 'GAVE' | 'GOT'; amount: number; epochDay: number; createdAt: number; note?: string };

export type CoinPieBackup = {
  app: 'CoinPie';
  version: 2;
  exportedAt: number;
  categories: CoinPieCategory[];
  entries: CoinPieEntry[];
  people: CoinPiePerson[];
  loanEntries: CoinPieLoan[];
};

export type ParseResult = { ok: true; backup: CoinPieBackup } | { ok: false; error: string };

const isInt = (v: unknown): v is number => typeof v === 'number' && Number.isSafeInteger(v);
const isStr = (v: unknown): v is string => typeof v === 'string';
const isObj = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v);

/** Validates the file. Every problem gives a message a person can act on. */
export function parseCoinPieBackup(text: string): ParseResult {
  let data: unknown;
  try {
    data = JSON.parse(text);
  } catch {
    return { ok: false, error: "This file isn't a backup (it isn't valid JSON)." };
  }
  if (!isObj(data) || data.app !== 'CoinPie') {
    return { ok: false, error: "This file isn't a CoinPie backup." };
  }
  if (data.version !== 2) {
    return { ok: false, error: `This CoinPie backup uses format version ${String(data.version)}. Only version 2 is supported.` };
  }
  const { categories, entries, people = [], loanEntries = [] } = data;
  if (!Array.isArray(categories) || !Array.isArray(entries) || !Array.isArray(people) || !Array.isArray(loanEntries)) {
    return { ok: false, error: 'The backup is missing its categories or entries.' };
  }

  for (const c of categories) {
    if (!isObj(c) || !isInt(c.id) || !isStr(c.name) || (c.type !== 'EXPENSE' && c.type !== 'INCOME') || !isStr(c.icon) || !isInt(c.color)) {
      return { ok: false, error: 'A category in the backup is damaged.' };
    }
  }
  const categoryIds = new Set((categories as CoinPieCategory[]).map((c) => c.id));
  for (const e of entries) {
    if (!isObj(e) || !isInt(e.amount) || !isInt(e.categoryId) || !isInt(e.epochDay) || !isInt(e.createdAt)) {
      return { ok: false, error: 'An entry in the backup is damaged.' };
    }
    if (e.amount <= 0) return { ok: false, error: 'An entry in the backup has an amount of zero or less.' };
    if (!categoryIds.has(e.categoryId)) return { ok: false, error: 'An entry in the backup points to a category that is missing.' };
  }
  const personIds = new Set<number>();
  for (const p of people) {
    if (!isObj(p) || !isInt(p.id) || !isStr(p.name)) return { ok: false, error: 'A person in the backup is damaged.' };
    personIds.add(p.id);
  }
  for (const l of loanEntries) {
    if (!isObj(l) || !isInt(l.personId) || (l.dir !== 'GAVE' && l.dir !== 'GOT') || !isInt(l.amount) || !isInt(l.epochDay)) {
      return { ok: false, error: 'A loan record in the backup is damaged.' };
    }
    if (!personIds.has(l.personId)) return { ok: false, error: 'A loan record in the backup points to a person who is missing.' };
  }
  return { ok: true, backup: data as unknown as CoinPieBackup };
}

/** CoinPie icon keys → MaterialCommunityIcons names. */
export const COINPIE_ICONS: Record<string, string> = {
  restaurant: 'silverware-fork-knife',
  bus: 'bus',
  home: 'home',
  receipt: 'receipt',
  bag: 'shopping',
  hospital: 'medical-bag',
  wifi: 'wifi',
  family: 'account-group',
  movie: 'movie-open',
  school: 'school',
  payments: 'cash',
  store: 'storefront',
  laptop: 'laptop',
  gift: 'gift',
  savings: 'piggy-bank',
  grocery: 'cart',
  money: 'cash-multiple',
};
export const FALLBACK_ICON = 'tag';

/** Android ARGB integer → "#RRGGBB". */
function argbToHex(argb: number): string {
  return '#' + (argb & 0xffffff).toString(16).padStart(6, '0').toUpperCase();
}

const nameKey = (name: string) => name.trim().toLocaleLowerCase();

/** Categories CoinPie used for lending, which our Lend & Borrow feature replaces. */
export const isLoanCategory = (c: Pick<CoinPieCategory, 'name' | 'type'>) => c.type === 'EXPENSE' && nameKey(c.name) === 'loan';

export type BackupSummary = {
  entries: number;
  categories: number;
  people: number;
  loans: number;
  firstDay: number | null;
  lastDay: number | null;
  incomeTotal: number;
  expenseTotal: number;
  /** Names that appear on more than one person, e.g. two "Rony". */
  duplicatePeople: { name: string; count: number }[];
  /** Entries filed under a "Loan" expense category. */
  loanCategoryEntries: { count: number; total: number };
};

export function summarizeBackup(b: CoinPieBackup): BackupSummary {
  const byId = new Map(b.categories.map((c) => [c.id, c]));
  let incomeTotal = 0;
  let expenseTotal = 0;
  let firstDay: number | null = null;
  let lastDay: number | null = null;
  const loanCat = { count: 0, total: 0 };
  for (const e of b.entries) {
    const c = byId.get(e.categoryId);
    if (c?.type === 'INCOME') incomeTotal += e.amount;
    else expenseTotal += e.amount;
    if (c && isLoanCategory(c)) {
      loanCat.count++;
      loanCat.total += e.amount;
    }
    firstDay = firstDay === null ? e.epochDay : Math.min(firstDay, e.epochDay);
    lastDay = lastDay === null ? e.epochDay : Math.max(lastDay, e.epochDay);
  }
  const names = new Map<string, { name: string; count: number }>();
  for (const p of b.people) {
    const k = nameKey(p.name);
    const cur = names.get(k);
    if (cur) cur.count++;
    else names.set(k, { name: p.name.trim(), count: 1 });
  }
  return {
    entries: b.entries.length,
    categories: b.categories.length,
    people: b.people.length,
    loans: b.loanEntries.length,
    firstDay,
    lastDay,
    incomeTotal,
    expenseTotal,
    duplicatePeople: [...names.values()].filter((n) => n.count > 1),
    loanCategoryEntries: loanCat,
  };
}

export type ImportOptions = {
  /** Merge people whose names match (ignoring case and spaces). */
  mergeSameNamePeople: boolean;
  /** Keep entries in a "Loan" expense category as expenses (otherwise leave them out). */
  keepLoanCategoryEntries: boolean;
  /** CoinPie has no currencies; everything is imported in this one. */
  currency: string;
};

/** Rows ready to insert. `key` fields link rows together before database ids exist. */
export type ImportRows = {
  categories: { key: number; name: string; type: 'EXPENSE' | 'INCOME'; icon: string; isEmoji: boolean; color: string; position: number }[];
  entries: { categoryKey: number; amount: number; currency: string; epochDay: number; note: string | null; createdAt: number }[];
  people: { key: string; name: string; phone: string | null; createdAt: number }[];
  loans: { personKey: string; dir: 'GAVE' | 'GOT'; amount: number; currency: string; epochDay: number; note: string | null; createdAt: number }[];
};

export function buildImportRows(b: CoinPieBackup, opts: ImportOptions): ImportRows {
  const dropped = new Set(opts.keepLoanCategoryEntries ? [] : b.categories.filter(isLoanCategory).map((c) => c.id));

  const categories = b.categories
    .filter((c) => !dropped.has(c.id))
    .map((c) => ({
      key: c.id,
      name: c.name.trim(),
      type: c.type,
      icon: c.emoji ? c.icon : (COINPIE_ICONS[c.icon] ?? FALLBACK_ICON),
      isEmoji: c.emoji,
      color: argbToHex(c.color),
      position: c.position,
    }));

  const entries = b.entries
    .filter((e) => !dropped.has(e.categoryId))
    .map((e) => ({
      categoryKey: e.categoryId,
      amount: e.amount,
      currency: opts.currency,
      epochDay: e.epochDay,
      note: e.note?.trim() ? e.note.trim() : null,
      createdAt: e.createdAt,
    }));

  // People: one key per person, or one per name when merging.
  const personKey = new Map<number, string>();
  const people: ImportRows['people'] = [];
  const seen = new Set<string>();
  for (const p of [...b.people].sort((a, z) => a.createdAt - z.createdAt)) {
    const key = opts.mergeSameNamePeople ? `name:${nameKey(p.name)}` : `id:${p.id}`;
    personKey.set(p.id, key);
    if (seen.has(key)) continue;
    seen.add(key);
    people.push({ key, name: p.name.trim(), phone: p.phone?.trim() ? p.phone.trim() : null, createdAt: p.createdAt });
  }

  const loans = b.loanEntries.map((l) => ({
    personKey: personKey.get(l.personId)!,
    dir: l.dir,
    amount: l.amount,
    currency: opts.currency,
    epochDay: l.epochDay,
    note: l.note?.trim() ? l.note.trim() : null,
    createdAt: l.createdAt,
  }));

  return { categories, entries, people, loans };
}
