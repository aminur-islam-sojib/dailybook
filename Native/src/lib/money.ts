import { getCurrency } from './currency';

const MINUS = '−'; // typographic minus, same width as "+"

function groupThousands(digits: string): string {
  return digits.replace(/\B(?=(\d{3})+(?!\d))/g, ',');
}

export type FormatOptions = { sign?: 'auto' | 'always'; showDecimals?: 'auto' | 'always' };

/** Pieces of a formatted amount, so the UI can draw the currency symbol separately. */
export type MoneyParts = { sign: '' | '+' | '\u2212'; symbol: string; number: string };

export function formatMoneyParts(minor: number, currencyCode: string, opts: FormatOptions = {}): MoneyParts {
  if (!Number.isSafeInteger(minor)) throw new RangeError(`Not a whole minor-unit amount: ${minor}`);
  const { symbol, decimals } = getCurrency(currencyCode);
  const abs = Math.abs(minor);
  const factor = 10 ** decimals;
  const whole = Math.floor(abs / factor);
  const frac = abs % factor;

  let number = groupThousands(String(whole));
  if (decimals > 0 && (frac !== 0 || opts.showDecimals === 'always')) {
    number += '.' + String(frac).padStart(decimals, '0');
  }
  const sign = minor < 0 ? MINUS : opts.sign === 'always' && minor > 0 ? '+' : '';
  return { sign, symbol, number };
}

/**
 * Format minor units for display: 2200000 BDT -> "৳22,000", 50 BDT -> "৳0.50".
 * Whole amounts hide ".00" (as in the reference design).
 */
export function formatMoney(minor: number, currencyCode: string, opts: FormatOptions = {}): string {
  const { sign, symbol, number } = formatMoneyParts(minor, currencyCode, opts);
  return sign + symbol + number;
}

/**
 * Parse one typed number ("120", "120.5", ".5") into minor units without
 * floating point. Returns null if it isn't a valid amount for the currency.
 */
export function parseAmount(input: string, currencyCode: string): number | null {
  const { decimals } = getCurrency(currencyCode);
  const m = /^(\d*)(?:\.(\d*))?$/.exec(input.trim());
  if (!m) return null;
  const intPart = m[1] ?? '';
  const fracPart = m[2] ?? '';
  if (intPart === '' && fracPart === '') return null;
  if (fracPart.length > decimals) return null;
  const minor = Number(intPart || '0') * 10 ** decimals + Number(fracPart.padEnd(decimals, '0') || '0');
  return Number.isSafeInteger(minor) ? minor : null;
}

/**
 * Evaluate the keypad expression, e.g. "120+40-15.5". Only + and − between
 * plain numbers. Returns minor units, or null while the expression is
 * incomplete or invalid (e.g. "120+").
 */
export function evaluateAmount(expr: string, currencyCode: string): number | null {
  const cleaned = expr.replace(/\s+/g, '').replace(/−/g, '-');
  if (cleaned === '') return null;
  const parts: string[] = [];
  let current = '';
  for (const ch of cleaned) {
    if (ch === '+' || ch === '-') {
      if (current) parts.push(current);
      parts.push(ch);
      current = '';
    } else {
      current += ch;
    }
  }
  if (current) parts.push(current);
  let total = 0;
  let sign = 1;
  let expectNumber = true;
  for (const part of parts) {
    if (part === '+' || part === '-') {
      if (expectNumber) return null;
      sign = part === '+' ? 1 : -1;
      expectNumber = true;
    } else {
      if (!expectNumber) return null;
      const v = parseAmount(part, currencyCode);
      if (v === null) return null;
      total += sign * v;
      expectNumber = false;
    }
  }
  if (expectNumber) return null;
  return Number.isSafeInteger(total) ? total : null;
}

/** Whole-number percentage of part in total, 0 when total is 0. */
export function percentOf(part: number, total: number): number {
  return total === 0 ? 0 : Math.round((part / total) * 100);
}

/** Minor units back to what the keypad would type: 12050 BDT → "120.5", 12000 → "120". */
export function minorToExpression(minor: number, currencyCode: string): string {
  const { decimals } = getCurrency(currencyCode);
  const abs = Math.abs(Math.trunc(minor));
  if (decimals === 0) return String(abs);
  const unit = 10 ** decimals;
  const frac = String(abs % unit).padStart(decimals, '0').replace(/0+$/, '');
  return `${Math.floor(abs / unit)}${frac ? `.${frac}` : ''}`;
}
