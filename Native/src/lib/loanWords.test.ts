import { describe, expect, it } from 'vitest';

import { balanceHeadline, balanceWords, kindWords } from './loanWords';

describe('loan words', () => {
  it('describes balances in any mix of currencies', () => {
    expect(balanceWords({ balances: [] })).toBe('Settled');
    expect(balanceWords({ balances: [{ currency: 'BDT', balance: 0 }] })).toBe('Settled');
    expect(balanceWords({ balances: [{ currency: 'BDT', balance: 250000 }, { currency: 'USD', balance: 2000 }] })).toBe('Owes you ৳2,500 + $20');
    expect(balanceWords({ balances: [{ currency: 'BDT', balance: 250000 }, { currency: 'USD', balance: -2000 }] })).toBe('Owes you ৳2,500 · You owe $20');
  });

  it('headlines and record words', () => {
    expect(balanceHeadline('Rony', 250000, 'BDT')).toBe('Rony owes you ৳2,500');
    expect(balanceHeadline('Rony', -6000, 'BDT')).toBe('You owe Rony ৳60');
    expect(balanceHeadline('Rony', 0, 'BDT')).toBe('You and Rony are even');
    expect(kindWords('repaidToYou', 'Rony')).toBe('Rony paid you back');
    expect(kindWords('youRepaid', 'Rony')).toBe('You paid Rony back');
  });
});
