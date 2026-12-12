import { memo } from 'react';
import { type StyleProp, Text, type TextStyle } from 'react-native';

import { glyphChar, ICON_FONT_FAMILY, type IconName } from '@/components/Icon';
import { getCurrency } from '@/lib/currency';
import { formatMoney, formatMoneyParts } from '@/lib/money';
import { useTheme } from '@/theme/ThemeProvider';
import type { TypeVariant } from '@/theme/tokens';

/**
 * Currency signs drawn from the icon font, so they match the digits' weight
 * on every phone (many system fonts draw ৳ thin or borrow it from another
 * font). Currencies not listed use their text symbol.
 */
const GLYPHS: Record<string, IconName> = {
  BDT: 'currency-bdt',
  USD: 'currency-usd',
  EUR: 'currency-eur',
  GBP: 'currency-gbp',
  INR: 'currency-inr',
  JPY: 'currency-jpy',
  KRW: 'currency-krw',
  CNY: 'currency-cny',
  THB: 'currency-thb',
};

type Props = {
  minor: number;
  currency: string;
  variant?: TypeVariant;
  color?: string;
  sign?: 'auto' | 'always';
  style?: StyleProp<TextStyle>;
  /** Shrink to fit one line instead of wrapping (for tight columns). */
  fit?: boolean;
};

export const Money = memo(function Money({ minor, currency, variant = 'body', color, sign, style, fit }: Props) {
  const t = useTheme();
  const base = t.type(variant);
  const parts = formatMoneyParts(minor, currency, { sign });
  const glyphName = GLYPHS[currency];
  const fontSize = base.fontSize ?? 16;

  return (
    <Text
      style={[base, color ? { color } : null, style]}
      numberOfLines={fit ? 1 : undefined}
      adjustsFontSizeToFit={fit}
      accessibilityLabel={formatMoney(minor, currency, { sign })}
    >
      {parts.sign}
      {glyphName ? <CurrencySign currency={currency} fontSize={fontSize} /> : parts.symbol}
      {parts.number}
    </Text>
  );
});

/**
 * The currency sign alone, to nest inside a Text (e.g. the amount being typed).
 * Uses the icon-font glyph when there is one, else the text symbol.
 */
export function CurrencySign({ currency, fontSize }: { currency: string; fontSize: number }) {
  const glyphName = GLYPHS[currency];
  if (!glyphName) return <>{getCurrency(currency).symbol}</>;
  return (
    <Text style={{ fontFamily: ICON_FONT_FAMILY, fontSize: Math.round(fontSize * 0.92), fontWeight: 'normal' }}>
      {glyphChar(glyphName)}
    </Text>
  );
}
