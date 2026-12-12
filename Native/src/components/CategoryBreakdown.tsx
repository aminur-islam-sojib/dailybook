import { memo, useCallback, useMemo } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { Icon } from '@/components/Icon';
import { AppText } from '@/components/AppText';
import { CategoryIcon } from '@/components/CategoryIcon';
import { Donut, type DonutSlice } from '@/components/Donut';
import { Money } from '@/components/Money';
import { useLiveQuery } from '@/db/live';
import { totalsByCategory } from '@/db/queries';
import type { DayRange } from '@/lib/date';
import { formatMoney, percentOf } from '@/lib/money';
import { useTheme } from '@/theme/ThemeProvider';

/** The donut shows the 5 biggest categories; the rest share one grey slice. */
const MAX_SLICES = 5;

type Props = {
  type: 'EXPENSE' | 'INCOME';
  currency: string;
  range: DayRange;
  /** Words in the middle of the donut, e.g. "Spent in December". */
  label: string;
  emptyText: string;
  /** Tap a row or a donut slice to open that category (neither is a button without it). */
  onPressCategory?: (categoryId: number) => void;
};

/** Donut of the biggest categories, then every category with its share and total. */
export const CategoryBreakdown = memo(function CategoryBreakdown({ type, currency, range, label, emptyText, onPressCategory }: Props) {
  const t = useTheme();
  const load = useCallback(() => totalsByCategory(type, currency, range), [type, currency, range]);
  const rows = useLiveQuery(['entries', 'categories'], load);
  const total = rows.reduce((s, r) => s + r.total, 0);

  const slices = useMemo<DonutSlice[]>(() => {
    const top = rows.slice(0, MAX_SLICES).map((r) => ({ key: r.categoryId, value: r.total, color: r.color }));
    const rest = rows.slice(MAX_SLICES).reduce((s, r) => s + r.total, 0);
    return rest > 0 ? [...top, { key: 'other', value: rest, color: t.c.textFaint }] : top;
  }, [rows, t.c.textFaint]);

  const spoken = `${label}: ${formatMoney(total, currency)}. ` + rows.map((r) => `${r.name} ${percentOf(r.total, total)} percent`).join(', ');

  return (
    <View style={styles.panel}>
      <View style={styles.donut}>
        <Donut
          slices={slices}
          accessibilityLabel={spoken}
          // The grey "other" slice is several categories, so only real ones open.
          onPressSlice={onPressCategory ? (key) => typeof key === 'number' && onPressCategory(key) : undefined}
        >
          <AppText variant="small" color={t.c.textMuted} style={styles.center}>
            {label}
          </AppText>
          <Money minor={total} currency={currency} variant="amountXL" fit style={styles.center} />
        </Donut>
      </View>
      {rows.length === 0 ? (
        <AppText color={t.c.textMuted} style={styles.center}>
          {emptyText}
        </AppText>
      ) : (
        rows.map((r) => {
          const content = (
            <>
              <CategoryIcon icon={r.icon} isEmoji={r.isEmoji} color={r.color} size={44} />
              <View style={styles.grow}>
                <AppText variant="label" numberOfLines={1}>
                  {r.name}
                </AppText>
                <AppText variant="small" color={t.c.textMuted}>
                  {percentOf(r.total, total)}%
                </AppText>
              </View>
              <Money minor={r.total} currency={currency} variant="label" style={styles.bold} />
              {onPressCategory ? <Icon name="chevron-right" size={20} color={t.c.textFaint} /> : null}
            </>
          );
          return onPressCategory ? (
            <Pressable
              key={r.categoryId}
              onPress={() => onPressCategory(r.categoryId)}
              accessibilityRole="button"
              accessibilityLabel={`${r.name}, ${percentOf(r.total, total)} percent, ${formatMoney(r.total, currency)}`}
              accessibilityHint="Shows its entries"
              android_ripple={{ color: t.c.border }}
              style={styles.row}
            >
              {content}
            </Pressable>
          ) : (
            <View key={r.categoryId} style={styles.row}>
              {content}
            </View>
          );
        })
      )}
    </View>
  );
});

const styles = StyleSheet.create({
  panel: { gap: 14, paddingTop: 18 },
  donut: { alignItems: 'center', paddingVertical: 4 },
  center: { textAlign: 'center' },
  row: { flexDirection: 'row', alignItems: 'center', gap: 12, minHeight: 48 },
  grow: { flex: 1 },
  bold: { fontWeight: '700' },
});
