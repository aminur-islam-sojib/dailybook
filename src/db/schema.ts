import { sql } from 'drizzle-orm';
import { index, integer, sqliteTable, text, uniqueIndex } from 'drizzle-orm/sqlite-core';

/**
 * Mirrors the CoinPie v2 backup so imports are a straight copy, plus a
 * currency and an account on every money row. Amounts are whole minor units (paisa for BDT).
 * Dates are epoch days (see src/lib/date.ts). Timestamps are ms since epoch.
 */

export const categories = sqliteTable(
  'categories',
  {
    id: integer('id').primaryKey({ autoIncrement: true }),
    name: text('name').notNull(),
    type: text('type', { enum: ['EXPENSE', 'INCOME'] }).notNull(),
    /** Icon key from our icon set, or the emoji itself when isEmoji. */
    icon: text('icon').notNull(),
    isEmoji: integer('is_emoji', { mode: 'boolean' }).notNull().default(false),
    /** "#RRGGBB" */
    color: text('color').notNull(),
    position: integer('position').notNull(),
    /** Archived instead of deleted, so old entries keep their name and icon. */
    archivedAt: integer('archived_at'),
    createdAt: integer('created_at').notNull(),
  },
  (t) => [
    // No two active categories of the same type with the same name.
    uniqueIndex('categories_active_name').on(t.type, t.name).where(sql`archived_at IS NULL`),
  ],
);

/** Where money sits: Cash, bKash, Bank… Account 1 (Cash) always exists. */
export const accounts = sqliteTable(
  'accounts',
  {
    id: integer('id').primaryKey({ autoIncrement: true }),
    name: text('name').notNull(),
    kind: text('kind', { enum: ['CASH', 'MOBILE', 'BANK', 'OTHER'] }).notNull(),
    icon: text('icon').notNull(),
    /** "#RRGGBB" */
    color: text('color').notNull(),
    position: integer('position').notNull(),
    archivedAt: integer('archived_at'),
    createdAt: integer('created_at').notNull(),
  },
  (t) => [uniqueIndex('accounts_active_name').on(t.name).where(sql`archived_at IS NULL`)],
);

/** The account every row gets when none is given (made by migration 0001). */
export const CASH_ACCOUNT_ID = 1;

export const entries = sqliteTable(
  'entries',
  {
    id: integer('id').primaryKey({ autoIncrement: true }),
    amount: integer('amount').notNull(),
    currency: text('currency').notNull().default('BDT'),
    categoryId: integer('category_id')
      .notNull()
      .references(() => categories.id),
    accountId: integer('account_id')
      .notNull()
      .default(CASH_ACCOUNT_ID)
      .references(() => accounts.id),
    epochDay: integer('epoch_day').notNull(),
    note: text('note'),
    createdAt: integer('created_at').notNull(),
    updatedAt: integer('updated_at').notNull(),
  },
  (t) => [
    index('entries_day').on(t.currency, t.epochDay),
    index('entries_category_day').on(t.categoryId, t.epochDay),
    index('entries_account_day').on(t.accountId, t.epochDay),
  ],
);

export const people = sqliteTable('people', {
  id: integer('id').primaryKey({ autoIncrement: true }),
  name: text('name').notNull(),
  phone: text('phone'),
  createdAt: integer('created_at').notNull(),
});

export const loanEntries = sqliteTable(
  'loan_entries',
  {
    id: integer('id').primaryKey({ autoIncrement: true }),
    personId: integer('person_id')
      .notNull()
      .references(() => people.id),
    /** GAVE = you lent / repaid; GOT = you borrowed / were repaid. */
    dir: text('dir', { enum: ['GAVE', 'GOT'] }).notNull(),
    amount: integer('amount').notNull(),
    currency: text('currency').notNull().default('BDT'),
    accountId: integer('account_id')
      .notNull()
      .default(CASH_ACCOUNT_ID)
      .references(() => accounts.id),
    epochDay: integer('epoch_day').notNull(),
    note: text('note'),
    createdAt: integer('created_at').notNull(),
  },
  (t) => [
    index('loan_entries_person').on(t.personId),
    index('loan_entries_day').on(t.currency, t.epochDay),
    index('loan_entries_account_day').on(t.accountId, t.epochDay),
  ],
);

/** Your own money moving between accounts (cash-in, cash-out, ATM). Not income or expense. */
export const transfers = sqliteTable(
  'transfers',
  {
    id: integer('id').primaryKey({ autoIncrement: true }),
    fromAccountId: integer('from_account_id')
      .notNull()
      .references(() => accounts.id),
    toAccountId: integer('to_account_id')
      .notNull()
      .references(() => accounts.id),
    amount: integer('amount').notNull(),
    currency: text('currency').notNull(),
    epochDay: integer('epoch_day').notNull(),
    note: text('note'),
    /** The fee, saved as an expense entry from the source account. */
    feeEntryId: integer('fee_entry_id').references(() => entries.id, { onDelete: 'set null' }),
    createdAt: integer('created_at').notNull(),
    updatedAt: integer('updated_at').notNull(),
  },
  (t) => [
    index('transfers_day').on(t.currency, t.epochDay),
    index('transfers_from').on(t.fromAccountId, t.epochDay),
    index('transfers_to').on(t.toAccountId, t.epochDay),
  ],
);

/** Starting balances and "Set balance" corrections. Signed; never income or expense. */
export const adjustments = sqliteTable(
  'adjustments',
  {
    id: integer('id').primaryKey({ autoIncrement: true }),
    accountId: integer('account_id')
      .notNull()
      .references(() => accounts.id),
    amount: integer('amount').notNull(),
    currency: text('currency').notNull(),
    epochDay: integer('epoch_day').notNull(),
    note: text('note'),
    createdAt: integer('created_at').notNull(),
  },
  (t) => [index('adjustments_day').on(t.currency, t.epochDay), index('adjustments_account').on(t.accountId, t.epochDay)],
);

export const meta = sqliteTable('meta', {
  key: text('key').primaryKey(),
  value: text('value').notNull(),
});

export type Account = typeof accounts.$inferSelect;
export type AccountKind = Account['kind'];
export type Transfer = typeof transfers.$inferSelect;
export type Adjustment = typeof adjustments.$inferSelect;
export type Category = typeof categories.$inferSelect;
export type Entry = typeof entries.$inferSelect;
export type Person = typeof people.$inferSelect;
export type LoanEntry = typeof loanEntries.$inferSelect;
