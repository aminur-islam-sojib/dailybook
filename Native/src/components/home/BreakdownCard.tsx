import { router } from 'expo-router';
import { memo, useCallback, useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { Icon } from '@/components/Icon';
import { AppText } from '@/components/AppText';
import { CategoryBreakdown } from '@/components/CategoryBreakdown';
import { Money } from '@/components/Money';
import { useLiveQuery } from '@/db/live';
import { loanBalances } from '@/db/queries';
import type { DayRange } from '@/lib/date';
import { formatMoney } from '@/lib/money';
import { periodToParams } from '@/lib/period';
import { useTheme } from '@/theme/ThemeProvider';

import { Tabs } from './Tabs';

type Tab = 'EXPENSE' | 'INCOME' | 'LOANS';
const TABS: { key: Tab; label: string }[] = [
  { key: 'EXPENSE', label: 'Expenses' },
  { key: 'INCOME', label: 'Income' },
  { key: 'LOANS', label: 'Loans' },
];

type Props = { currency: string; range: DayRange; monthName: string };

export const BreakdownCard = memo(function BreakdownCard({ currency, range, monthName }: Props) {
  const t = useTheme();
  const [tab, setTab] = useState<Tab>('EXPENSE');
  return (
    <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
      <Tabs tabs={TABS} value={tab} onChange={setTab} />
      {tab === 'LOANS' ? (
        <LoansPanel currency={currency} />
      ) : (
        <CategoryBreakdown
          type={tab}
          currency={currency}
          range={range}
          label={tab === 'EXPENSE' ? `Spent in ${monthName}` : `Income in ${monthName}`}
          emptyText={tab === 'EXPENSE' ? `No expenses in ${monthName}.` : `No income in ${monthName}.`}
          onPressCategory={(id) =>
            router.push({ pathname: '/category/[id]', params: { id: String(id), currency, ...periodToParams({ kind: 'month', range }) } })
          }
        />
      )}
    </View>
  );
});

function LoansPanel({ currency }: { currency: string }) {
  const t = useTheme();
  const load = useCallback(() => loanBalances(currency), [currency]);
  const rows = useLiveQuery(['loan_entries', 'people'], load);
  const get = rows.filter((r) => r.balance > 0).reduce((s, r) => s + r.balance, 0);
  const give = rows.filter((r) => r.balance < 0).reduce((s, r) => s - r.balance, 0);

  return (
    <View style={styles.panel}>
      <View style={styles.loanTotals}>
        <View style={styles.grow}>
          <AppText variant="small" color={t.c.textMuted}>
            You&apos;ll get
          </AppText>
          <Money minor={get} currency={currency} variant="amount" color={t.c.income} fit />
        </View>
        <View style={styles.grow}>
          <AppText variant="small" color={t.c.textMuted}>
            You&apos;ll give
          </AppText>
          <Money minor={give} currency={currency} variant="amount" color={t.c.expense} fit />
        </View>
      </View>
      {rows.length === 0 ? (
        <AppText color={t.c.textMuted}>No open loans.</AppText>
      ) : (
        rows.map((r) => {
          const owesYou = r.balance > 0;
          const color = owesYou ? t.c.income : t.c.expense;
          return (
            <Pressable
              key={r.personId}
              onPress={() => router.push({ pathname: '/loans/[id]', params: { id: String(r.personId) } })}
              accessibilityRole="button"
              accessibilityLabel={`${r.name}, ${owesYou ? 'owes you' : 'you owe'} ${formatMoney(Math.abs(r.balance), currency)}`}
              android_ripple={{ color: t.c.border }}
              style={styles.row}
            >
              <View style={[styles.avatar, { backgroundColor: color }]}>
                <AppText variant="heading" color="#FFFFFF">
                  {r.name.trim().charAt(0).toUpperCase() || '?'}
                </AppText>
              </View>
              <View style={styles.grow}>
                <AppText variant="label" numberOfLines={1}>
                  {r.name}
                </AppText>
                <AppText variant="small" color={t.c.textMuted}>
                  {owesYou ? 'Owes you' : 'You owe'}
                </AppText>
              </View>
              <Money minor={Math.abs(r.balance)} currency={currency} variant="label" color={color} style={styles.bold} />
              <Icon name="chevron-right" size={20} color={t.c.textFaint} />
            </Pressable>
          );
        })
      )}
      <Pressable
        onPress={() => router.push('/loans')}
        accessibilityRole="button"
        style={[styles.seeAll, { borderColor: t.c.border, borderRadius: t.radius.pill }]}
      >
        <AppText variant="label" style={styles.bold}>
          {rows.length === 0 ? 'Lend & Borrow' : 'See everyone'}
        </AppText>
        <Icon name="chevron-right" size={20} color={t.c.text} />
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  card: { paddingHorizontal: 18, paddingBottom: 18 },
  panel: { gap: 14, paddingTop: 18 },
  row: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  grow: { flex: 1 },
  bold: { fontWeight: '700' },
  loanTotals: { flexDirection: 'row', gap: 12 },
  seeAll: { flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 4, height: 48, borderWidth: 1.5 },
  avatar: { width: 44, height: 44, borderRadius: 22, alignItems: 'center', justifyContent: 'center' },
});
