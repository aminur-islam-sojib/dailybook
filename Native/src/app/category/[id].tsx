import { router, useLocalSearchParams } from 'expo-router';
import { useCallback, useMemo, useState } from 'react';
import { Pressable, ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { AppText } from '@/components/AppText';
import { CategoryIcon } from '@/components/CategoryIcon';
import { CurrencyChips, useCurrencyChoice } from '@/components/CurrencyChips';
import { IconButton } from '@/components/IconButton';
import { Money } from '@/components/Money';
import { PeriodPicker } from '@/components/stats/PeriodPicker';
import { TrendCard } from '@/components/stats/TrendCard';
import { useLiveQuery } from '@/db/live';
import { categoryEntries, getCategory } from '@/db/queries';
import { relativeDayLabel, today } from '@/lib/date';
import { formatMoney } from '@/lib/money';
import { type Period, periodAround, periodFromParams, periodTitle } from '@/lib/period';
import { useTheme } from '@/theme/ThemeProvider';

/** One category's entries for a period, with its total, trend and bars. */
export default function CategoryDetailScreen() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  const params = useLocalSearchParams<{ id: string; kind?: string; start?: string; end?: string; currency?: string }>();
  const id = Number(params.id);
  const [period, setPeriod] = useState<Period>(() => periodFromParams(params, periodAround('month', today())));
  const { currency, currencies, setCurrency } = useCurrencyChoice(params.currency);

  const loadCategory = useCallback(() => (Number.isInteger(id) ? getCategory(id) : undefined), [id]);
  const category = useLiveQuery(['categories'], loadCategory);
  const loadEntries = useCallback(() => (Number.isInteger(id) ? categoryEntries(id, currency, period.range) : []), [id, currency, period.range]);
  const rows = useLiveQuery(['entries'], loadEntries);

  const days = useMemo(() => {
    const groups: { day: number; total: number; items: typeof rows }[] = [];
    for (const r of rows) {
      let g = groups.at(-1);
      if (!g || g.day !== r.epochDay) groups.push((g = { day: r.epochDay, total: 0, items: [] }));
      g.items.push(r);
      g.total += r.amount;
    }
    return groups;
  }, [rows]);

  if (!category) {
    return (
      <View style={[styles.root, styles.center, { backgroundColor: t.c.bg }]}>
        <AppText variant="heading">This category no longer exists</AppText>
        <Pressable onPress={() => router.back()} accessibilityRole="button" style={[styles.pill, { backgroundColor: t.c.ink, borderRadius: t.radius.pill }]}>
          <AppText variant="heading" color={t.c.onInk}>
            Go back
          </AppText>
        </Pressable>
      </View>
    );
  }

  const isExpense = category.type === 'EXPENSE';

  return (
    <View style={[styles.root, { backgroundColor: t.c.bg }]}>
      <View style={[styles.header, { paddingTop: insets.top + 12, paddingHorizontal: 20, paddingBottom: 8 }]}>
        <IconButton icon="arrow-left" label="Back" onPress={() => router.back()} />
        <CategoryIcon icon={category.icon} isEmoji={category.isEmoji} color={category.color} size={40} />
        <View style={styles.grow}>
          <AppText variant="heading" accessibilityRole="header" numberOfLines={1}>
            {category.name}
          </AppText>
          <AppText variant="small" color={t.c.textMuted}>
            {isExpense ? 'Expense' : 'Income'}
            {category.archivedAt !== null ? ' · archived' : ''}
          </AppText>
        </View>
        <IconButton
          icon="pencil-outline"
          label={`Edit ${category.name}`}
          onPress={() => router.push({ pathname: '/category-edit', params: { id: String(category.id) } })}
        />
      </View>
      <ScrollView contentContainerStyle={[styles.content, { paddingTop: 4, paddingBottom: insets.bottom + 32 }]}>
        <PeriodPicker period={period} onChange={setPeriod} />
        <CurrencyChips currencies={currencies} value={currency} onChange={setCurrency} />

        <TrendCard
          type={category.type}
          currency={currency}
          period={period}
          categoryId={category.id}
          color={category.color}
          title={`${isExpense ? 'Spent' : 'Received'} · ${periodTitle(period)}`}
        />

        <View style={styles.list}>
          {days.length === 0 ? (
            <AppText color={t.c.textMuted} style={styles.centerText}>
              No {category.name} entries in this period.
            </AppText>
          ) : (
            days.map((g) => (
              <View key={g.day} style={[styles.dayCard, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
                <View style={styles.dayHead} accessible accessibilityLabel={`${relativeDayLabel(g.day)}, ${formatMoney(g.total, currency)}`}>
                  <AppText variant="label" style={styles.bold}>
                    {relativeDayLabel(g.day)}
                  </AppText>
                  <Money minor={g.total} currency={currency} variant="label" color={t.c.textMuted} />
                </View>
                {g.items.map((e) => (
                  <View key={e.id} style={[styles.entry, { borderTopColor: t.c.border }]}>
                    <AppText numberOfLines={2} style={styles.grow} color={e.note ? t.c.text : t.c.textMuted}>
                      {e.note || 'No note'}
                    </AppText>
                    <Money minor={e.amount} currency={currency} variant="label" style={styles.bold} />
                  </View>
                ))}
              </View>
            ))
          )}
          {rows.length === 500 ? (
            <AppText variant="small" color={t.c.textMuted} style={styles.centerText}>
              Showing the latest 500 entries. Pick a shorter period to see the rest.
            </AppText>
          ) : null}
        </View>
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  center: { alignItems: 'center', justifyContent: 'center', gap: 16, padding: 20 },
  pill: { alignSelf: 'stretch', height: 56, alignItems: 'center', justifyContent: 'center' },
  content: { paddingHorizontal: 20, gap: 16 },
  header: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  grow: { flex: 1 },
  bold: { fontWeight: '700' },
  list: { gap: 12 },
  centerText: { textAlign: 'center' },
  dayCard: { paddingHorizontal: 18, paddingVertical: 12 },
  dayHead: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', paddingBottom: 8 },
  entry: { flexDirection: 'row', alignItems: 'center', gap: 12, paddingVertical: 10, borderTopWidth: StyleSheet.hairlineWidth },
});
