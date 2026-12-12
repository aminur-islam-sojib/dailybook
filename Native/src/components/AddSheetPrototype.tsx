import { useCallback, useMemo, useState } from 'react';
import { type LayoutChangeEvent, Pressable, StyleSheet, View } from 'react-native';

import { activeCategories } from '@/db/queries';
import { getCurrency } from '@/lib/currency';
import { applyKey, hasOperator, type KeypadKey } from '@/lib/keypad';
import { evaluateAmount, formatMoney } from '@/lib/money';
import { useTheme } from '@/theme/ThemeProvider';

import { AppText } from './AppText';
import { CategoryIcon } from './CategoryIcon';
import { Keypad } from './Keypad';
import { CurrencySign } from './Money';

/**
 * Stand-in for the Add expense sheet, used by spike S1 to compare the two
 * bottom sheet libraries with realistic content. Phase 2 grows this into the
 * real sheet.
 */
type Props = {
  type?: 'EXPENSE' | 'INCOME';
  /** Shows a note that saving isn't built yet. */
  preview?: boolean;
  onLayout?: (e: LayoutChangeEvent) => void;
  onDone: () => void;
};

export function AddSheetPrototype({ type = 'EXPENSE', preview, onLayout, onDone }: Props) {
  const t = useTheme();
  const currency = 'BDT';
  const { decimals } = getCurrency(currency);
  const [expr, setExpr] = useState('');
  const [categoryId, setCategoryId] = useState<number | null>(null);
  const cats = useMemo(() => activeCategories(type).slice(0, 8), [type]);

  const onKey = useCallback((k: KeypadKey) => setExpr((e) => applyKey(e, k, decimals)), [decimals]);
  const value = evaluateAmount(expr, currency);
  const canSave = value !== null && value > 0 && categoryId !== null;

  return (
    <View style={[styles.root, { backgroundColor: t.c.bg }]} onLayout={onLayout}>
      <View>
        <AppText variant="title">{type === 'EXPENSE' ? 'Add expense' : 'Add income'}</AppText>
        {preview ? (
          <AppText variant="small" color={t.c.textMuted}>
            Preview: saving arrives in the next update.
          </AppText>
        ) : null}
      </View>

      <View style={[styles.amount, { borderColor: type === 'EXPENSE' ? t.c.primary : t.c.ink, borderRadius: t.radius.input, backgroundColor: t.c.surface }]}>
        <AppText variant="amountXL" color={expr ? t.c.text : t.c.textFaint} numberOfLines={1} adjustsFontSizeToFit>
          <CurrencySign currency={currency} fontSize={t.type('amountXL').fontSize ?? 32} />
          {expr.replace(/-/g, '−') || '0'}
        </AppText>
        {hasOperator(expr) && value !== null ? (
          <AppText variant="small" color={t.c.textMuted}>
            = {formatMoney(value, currency)}
          </AppText>
        ) : null}
      </View>

      <View style={styles.cats}>
        {cats.map((c) => {
          const selected = c.id === categoryId;
          return (
            <Pressable
              key={c.id}
              onPress={() => setCategoryId(c.id)}
              style={[styles.cat, selected && { backgroundColor: t.c.surfaceSunken, borderRadius: t.radius.tile }]}
              accessibilityState={{ selected }}
            >
              <CategoryIcon icon={c.icon} isEmoji={c.isEmoji} color={c.color} size={44} />
              <AppText variant="small" numberOfLines={1}>
                {c.name}
              </AppText>
            </Pressable>
          );
        })}
      </View>

      <Keypad onKey={onKey} />

      <Pressable
        disabled={!canSave}
        onPress={onDone}
        style={[styles.save, { borderRadius: t.radius.pill, backgroundColor: canSave ? t.c.primary : t.c.surfaceSunken }]}
      >
        <AppText variant="heading" color={canSave ? t.c.onPrimary : t.c.textFaint}>
          Save
        </AppText>
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  root: { padding: 20, gap: 16 },
  amount: { borderWidth: 2, paddingHorizontal: 20, paddingVertical: 12, minHeight: 72, justifyContent: 'center' },
  cats: { flexDirection: 'row', flexWrap: 'wrap' },
  cat: { width: '25%', alignItems: 'center', gap: 4, paddingVertical: 6 },
  save: { height: 56, alignItems: 'center', justifyContent: 'center' },
});
