/**
 * Pure logic for the amount keypad in the Add sheet. The keypad edits a
 * small expression string like "120+40.5"; money.evaluateAmount() turns it
 * into minor units.
 */
export type KeypadKey = '0' | '1' | '2' | '3' | '4' | '5' | '6' | '7' | '8' | '9' | '.' | '+' | '-' | 'back' | 'clear';

export const MAX_EXPRESSION_LENGTH = 24;
const MAX_DIGITS_PER_NUMBER = 10; // ৳99,99,99,999 is plenty

const isOperator = (ch: string | undefined) => ch === '+' || ch === '-';

/** The number currently being typed (after the last operator). */
function lastNumber(expr: string): string {
  const i = Math.max(expr.lastIndexOf('+'), expr.lastIndexOf('-'));
  return expr.slice(i + 1);
}

export function applyKey(expr: string, key: KeypadKey, decimals: number): string {
  if (key === 'clear') return '';
  if (key === 'back') return expr.slice(0, -1);

  const last = expr.at(-1);
  const current = lastNumber(expr);

  if (key === '+' || key === '-') {
    if (expr === '') return expr; // no leading operator
    if (isOperator(last)) return expr.slice(0, -1) + key; // swap operator
    if (last === '.') return expr.slice(0, -1) + key; // "12." + "+" -> "12+"
    return expr.length < MAX_EXPRESSION_LENGTH ? expr + key : expr;
  }

  if (expr.length >= MAX_EXPRESSION_LENGTH) return expr;

  if (key === '.') {
    if (decimals === 0 || current.includes('.')) return expr;
    return expr + (current === '' ? '0.' : '.');
  }

  // digit
  const [intPart = '', fracPart] = current.split('.');
  if (fracPart !== undefined) {
    return fracPart.length < decimals ? expr + key : expr;
  }
  if (intPart === '0') return expr.slice(0, -1) + key; // "0" + "5" -> "5"
  if (intPart.length >= MAX_DIGITS_PER_NUMBER) return expr;
  return expr + key;
}

/** True when the expression contains an operator, so the UI shows "= result". */
export function hasOperator(expr: string): boolean {
  return /[+-]/.test(expr);
}

const TYPED_KEYS = new Set<string>(['0', '1', '2', '3', '4', '5', '6', '7', '8', '9', '.', '+', '-']);

/**
 * Cleans what the phone keyboard put in the amount field, using the same
 * rules as the keypad: a comma counts as the decimal point, other characters
 * are dropped, at most `decimals` digits after the point, no leading zeros.
 */
export function normalizeAmountText(text: string, decimals: number): string {
  let expr = '';
  for (const raw of text.replace(/,/g, '.').replace(/[−–]/g, '-')) {
    if (TYPED_KEYS.has(raw)) expr = applyKey(expr, raw as KeypadKey, decimals);
  }
  return expr;
}
