import { formatMoney } from './money';

type Balance = { currency: string; balance: number };
export type LoanKind = 'lent' | 'repaidToYou' | 'borrowed' | 'youRepaid';

/** "Owes you ৳2,500 + $20", "You owe ৳500", both joined with " · ", or "Settled". */
export function balanceWords(p: { balances: Balance[] }): string {
  const open = p.balances.filter((b) => b.balance !== 0);
  if (open.length === 0) return 'Settled';
  const theyOwe = open.filter((b) => b.balance > 0).map((b) => formatMoney(b.balance, b.currency));
  const youOwe = open.filter((b) => b.balance < 0).map((b) => formatMoney(-b.balance, b.currency));
  return [theyOwe.length ? `Owes you ${theyOwe.join(' + ')}` : '', youOwe.length ? `You owe ${youOwe.join(' + ')}` : '']
    .filter(Boolean)
    .join(' · ');
}

/** What a record was, from your side. */
export function kindWords(kind: LoanKind, name: string): string {
  switch (kind) {
    case 'lent':
      return `You lent ${name}`;
    case 'repaidToYou':
      return `${name} paid you back`;
    case 'borrowed':
      return `You borrowed from ${name}`;
    case 'youRepaid':
      return `You paid ${name} back`;
  }
}

/** One person's balance in one currency, as a headline. */
export function balanceHeadline(name: string, balance: number, currency: string): string {
  if (balance === 0) return `You and ${name} are even`;
  return balance > 0 ? `${name} owes you ${formatMoney(balance, currency)}` : `You owe ${name} ${formatMoney(-balance, currency)}`;
}
