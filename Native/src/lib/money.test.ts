import { describe, expect, it } from 'vitest';
import { evaluateAmount, formatMoney, minorToExpression, parseAmount, percentOf } from './money';

describe('formatMoney', () => {
  it('formats whole taka without decimals, grouped by thousands', () => {
    expect(formatMoney(2200000, 'BDT')).toBe('৳22,000');
    expect(formatMoney(2450000, 'BDT')).toBe('৳24,500');
    expect(formatMoney(0, 'BDT')).toBe('৳0');
    expect(formatMoney(100000000000, 'BDT')).toBe('৳1,000,000,000');
  });
  it('shows paisa when present', () => {
    expect(formatMoney(50, 'BDT')).toBe('৳0.50');
    expect(formatMoney(12345, 'BDT')).toBe('৳123.45');
    expect(formatMoney(12300, 'BDT', { showDecimals: 'always' })).toBe('৳123.00');
  });
  it('handles signs', () => {
    expect(formatMoney(-50000, 'BDT')).toBe('−৳500');
    expect(formatMoney(50000, 'BDT', { sign: 'always' })).toBe('+৳500');
  });
  it('respects currency decimals', () => {
    expect(formatMoney(1500, 'JPY')).toBe('¥1,500');
    expect(formatMoney(1500, 'KWD')).toBe('KWD1.500');
    expect(formatMoney(199, 'USD')).toBe('$1.99');
  });
  it('rejects non-integers', () => {
    expect(() => formatMoney(1.5, 'BDT')).toThrow();
  });
});

describe('parseAmount', () => {
  it('parses into minor units without float errors', () => {
    expect(parseAmount('120', 'BDT')).toBe(12000);
    expect(parseAmount('120.5', 'BDT')).toBe(12050);
    expect(parseAmount('0.1', 'BDT')).toBe(10);
    expect(parseAmount('.05', 'BDT')).toBe(5);
    expect(parseAmount('120.', 'BDT')).toBe(12000);
    expect(parseAmount('1.15', 'BDT')).toBe(115); // 1.15*100 is 114.999… in floats
  });
  it('rejects bad input', () => {
    expect(parseAmount('', 'BDT')).toBeNull();
    expect(parseAmount('.', 'BDT')).toBeNull();
    expect(parseAmount('1.234', 'BDT')).toBeNull();
    expect(parseAmount('1.5', 'JPY')).toBeNull();
    expect(parseAmount('abc', 'BDT')).toBeNull();
    expect(parseAmount('1,000', 'BDT')).toBeNull();
  });
});

describe('evaluateAmount', () => {
  it('adds and subtracts', () => {
    expect(evaluateAmount('120+40', 'BDT')).toBe(16000);
    expect(evaluateAmount('120+40-15.5', 'BDT')).toBe(14450);
    expect(evaluateAmount('100−30', 'BDT')).toBe(7000);
    expect(evaluateAmount('0.1+0.2', 'BDT')).toBe(30);
  });
  it('returns null while incomplete', () => {
    expect(evaluateAmount('', 'BDT')).toBeNull();
    expect(evaluateAmount('120+', 'BDT')).toBeNull();
    expect(evaluateAmount('+120', 'BDT')).toBeNull();
    expect(evaluateAmount('120++4', 'BDT')).toBeNull();
  });
  it('can go negative (the UI blocks saving it)', () => {
    expect(evaluateAmount('10-20', 'BDT')).toBe(-1000);
  });
});

describe('percentOf', () => {
  it('rounds and handles zero', () => {
    expect(percentOf(105500, 216500)).toBe(49);
    expect(percentOf(1, 0)).toBe(0);
  });
});

describe('minorToExpression', () => {
  it('turns stored amounts back into keypad text', () => {
    expect(minorToExpression(12000, 'BDT')).toBe('120');
    expect(minorToExpression(12050, 'BDT')).toBe('120.5');
    expect(minorToExpression(5, 'BDT')).toBe('0.05');
    expect(minorToExpression(1234, 'KWD')).toBe('1.234');
    expect(minorToExpression(500, 'JPY')).toBe('500');
  });

  it('round-trips through evaluateAmount', () => {
    for (const n of [1, 99, 100, 12345, 999999999]) expect(evaluateAmount(minorToExpression(n, 'BDT'), 'BDT')).toBe(n);
  });
});
