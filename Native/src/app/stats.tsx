import { router, useLocalSearchParams } from 'expo-router';
import { useCallback, useState } from 'react';
import { ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { AppText } from '@/components/AppText';
import { CategoryBreakdown } from '@/components/CategoryBreakdown';
import { CurrencyChips, useCurrencyChoice } from '@/components/CurrencyChips';
import { Tabs } from '@/components/home/Tabs';
import { IconButton } from '@/components/IconButton';
import { Money } from '@/components/Money';
import { PeriodPicker } from '@/components/stats/PeriodPicker';
import { TrendCard } from '@/components/stats/TrendCard';
import { useLiveQuery } from '@/db/live';
import { typeTotal } from '@/db/queries';
import { today } from '@/lib/date';
import { type Period, periodAround, periodFromParams, periodTitle, periodToParams } from '@/lib/period';
import { useTheme } from '@/theme/ThemeProvider';

type Kind = 'EXPENSE' | 'INCOME';
const TYPE_TABS: { key: Kind; label: string }[] = [
  { key: 'EXPENSE', label: 'Expenses' },
  { key: 'INCOME', label: 'Income' },
];

export default function StatsScreen() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  const params = useLocalSearchParams<{ kind?: string; start?: string; end?: string; currency?: string }>();
  const [period, setPeriod] = useState<Period>(() => periodFromParams(params, periodAround('month', today())));
  const [type, setType] = useState<Kind>('EXPENSE');
  const { currency, currencies, setCurrency } = useCurrencyChoice(params.currency);

  // Same sums as Home's summary card (entries only; loans have their own screen).
  const loadTotals = useCallback(
    () => ({ income: typeTotal('INCOME', currency, period.range).total, expense: typeTotal('EXPENSE', currency, period.range).total }),
    [currency, period.range],
  );
  const totals = useLiveQuery(['entries', 'categories'], loadTotals);
  const left = totals.income - totals.expense;
  const title = periodTitle(period);

  return (
    <View style={[styles.root, { backgroundColor: t.c.bg }]}>
      <View style={[styles.header, { paddingTop: insets.top + 12, paddingHorizontal: 20, paddingBottom: 8 }]}>
        <IconButton icon="arrow-left" label="Back" onPress={() => router.back()} />
        <AppText variant="heading" accessibilityRole="header">
          Statistics
        </AppText>
      </View>
      <ScrollView contentContainerStyle={[styles.content, { paddingTop: 4, paddingBottom: insets.bottom + 32 }]}>
        <PeriodPicker period={period} onChange={setPeriod} />
        <CurrencyChips currencies={currencies} value={currency} onChange={setCurrency} />

        <View style={[styles.summary, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
          <Figure label="Income" minor={totals.income} currency={currency} color={t.c.income} />
          <View style={[styles.divider, { backgroundColor: t.c.border }]} />
          <Figure label="Expenses" minor={totals.expense} currency={currency} color={t.c.expense} />
          <View style={[styles.divider, { backgroundColor: t.c.border }]} />
          <Figure label={left < 0 ? 'Overspent' : 'Left over'} minor={Math.abs(left)} currency={currency} color={t.c.text} />
        </View>

        <Tabs tabs={TYPE_TABS} value={type} onChange={setType} />

        <TrendCard
          type={type}
          currency={currency}
          period={period}
          color={type === 'EXPENSE' ? t.c.expense : t.c.income}
          title={type === 'EXPENSE' ? `Spent · ${title}` : `Income · ${title}`}
        />

        <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
          <AppText variant="label" style={styles.bold}>
            By category
          </AppText>
          <CategoryBreakdown
            type={type}
            currency={currency}
            range={period.range}
            label={type === 'EXPENSE' ? 'Spent' : 'Income'}
            emptyText={type === 'EXPENSE' ? 'No expenses in this period.' : 'No income in this period.'}
            onPressCategory={(id) =>
              router.push({ pathname: '/category/[id]', params: { id: String(id), currency, ...periodToParams(period) } })
            }
          />
        </View>
      </ScrollView>
    </View>
  );
}

function Figure({ label, minor, currency, color }: { label: string; minor: number; currency: string; color: string }) {
  const t = useTheme();
  return (
    <View style={styles.figure}>
      <AppText variant="small" color={t.c.textMuted} numberOfLines={1}>
        {label}
      </AppText>
      <Money minor={minor} currency={currency} variant="label" color={color} fit style={styles.bold} />
    </View>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: { paddingHorizontal: 20, gap: 16 },
  header: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  bold: { fontWeight: '700' },
  summary: { flexDirection: 'row', alignItems: 'center', paddingVertical: 14, paddingHorizontal: 12 },
  figure: { flex: 1, alignItems: 'center', gap: 2, paddingHorizontal: 4 },
  divider: { width: StyleSheet.hairlineWidth, alignSelf: 'stretch' },
  card: { paddingHorizontal: 18, paddingTop: 18, paddingBottom: 18 },
});
