import type { AccountKind } from '@/db/schema';

/** What each kind of account is called on screen. */
export const KIND_LABEL: Record<AccountKind, string> = {
  CASH: 'Cash in hand',
  MOBILE: 'Mobile wallet',
  BANK: 'Bank account',
  OTHER: 'Other',
};

/** The kinds offered when making an account, each with the icon it starts with. */
export const KINDS: { kind: AccountKind; label: string; icon: string }[] = [
  { kind: 'CASH', label: 'Cash', icon: 'cash' },
  { kind: 'MOBILE', label: 'Mobile wallet', icon: 'cellphone' },
  { kind: 'BANK', label: 'Bank', icon: 'bank' },
  { kind: 'OTHER', label: 'Other', icon: 'piggy-bank' },
];

/** Icons that suit an account. */
export const ACCOUNT_ICONS = [
  'cash',
  'cash-multiple',
  'cellphone',
  'bank',
  'credit-card',
  'piggy-bank',
  'hand-coin',
  'briefcase',
  'storefront',
  'home',
  'shield-check',
  'gift',
] as const;
