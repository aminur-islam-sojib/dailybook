import { router } from 'expo-router';
import { useCallback } from 'react';
import { Pressable, ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { Icon } from '@/components/Icon';
import { AppText } from '@/components/AppText';
import { Avatar } from '@/components/Avatar';
import { CurrencyChips, useCurrencyChoice } from '@/components/CurrencyChips';
import { IconButton } from '@/components/IconButton';
import { Money } from '@/components/Money';
import { useLiveQuery } from '@/db/live';
import { listPeople, owedTotals, type PersonRow } from '@/db/loans';
import { relativeDayLabel } from '@/lib/date';
import { balanceWords } from '@/lib/loanWords';
import { formatMoney } from '@/lib/money';
import { useTheme } from '@/theme/ThemeProvider';

export default function LoansScreen() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  const { currency, currencies, setCurrency } = useCurrencyChoice();
  const people = useLiveQuery(['people', 'loan_entries'], listPeople);
  const loadTotals = useCallback(() => owedTotals(currency), [currency]);
  const totals = useLiveQuery(['loan_entries'], loadTotals);

  const open = people.filter((p) => p.balances.length > 0);
  const settled = people.filter((p) => p.balances.length === 0);

  return (
    <View style={[styles.root, { backgroundColor: t.c.bg }]}>
      <View style={[styles.header, { paddingTop: insets.top + 12, paddingHorizontal: 20, paddingBottom: 8 }]}>
        <IconButton icon="arrow-left" label="Back" onPress={() => router.back()} />
        <AppText variant="heading" accessibilityRole="header">
          Lend & Borrow
        </AppText>
      </View>
      <ScrollView contentContainerStyle={[styles.content, { paddingTop: 4, paddingBottom: insets.bottom + 110 }]}>
        <CurrencyChips currencies={currencies} value={currency} onChange={setCurrency} />

        <View style={[styles.totals, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
          <View style={styles.grow} accessible accessibilityLabel={`You'll get ${formatMoney(totals.toGet, currency)}`}>
            <AppText variant="small" color={t.c.textMuted}>
              You&apos;ll get
            </AppText>
            <Money minor={totals.toGet} currency={currency} variant="amount" color={t.c.income} fit />
          </View>
          <View style={[styles.divider, { backgroundColor: t.c.border }]} />
          <View style={styles.grow} accessible accessibilityLabel={`You'll give ${formatMoney(totals.toGive, currency)}`}>
            <AppText variant="small" color={t.c.textMuted}>
              You&apos;ll give
            </AppText>
            <Money minor={totals.toGive} currency={currency} variant="amount" color={t.c.expense} fit />
          </View>
        </View>

        {people.length === 0 ? (
          <View style={[styles.empty, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
            <Icon name="account-cash-outline" size={40} color={t.c.textMuted} />
            <AppText variant="label" style={styles.bold}>
              No loans yet
            </AppText>
            <AppText variant="small" color={t.c.textMuted} style={styles.centerText}>
              When you lend money to someone, or borrow it, note it here. DayBook keeps a running balance with each person.
            </AppText>
          </View>
        ) : null}

        {open.length > 0 ? <PeopleCard title="Open" rows={open} /> : null}
        {settled.length > 0 ? <PeopleCard title="Settled" rows={settled} muted /> : null}
      </ScrollView>

      <View style={[styles.bottom, { paddingBottom: insets.bottom + 16 }]}>
        <Pressable
          onPress={() => router.push({ pathname: '/loan-edit', params: { dir: 'GAVE', currency } })}
          accessibilityRole="button"
          style={[styles.action, { backgroundColor: t.c.ink, borderRadius: t.radius.pill }]}
        >
          <Icon name="arrow-top-right" size={20} color={t.c.onInk} />
          <AppText variant="label" color={t.c.onInk} style={styles.bold}>
            I gave
          </AppText>
        </Pressable>
        <Pressable
          onPress={() => router.push({ pathname: '/loan-edit', params: { dir: 'GOT', currency } })}
          accessibilityRole="button"
          style={[styles.action, { backgroundColor: t.c.ink, borderRadius: t.radius.pill }]}
        >
          <Icon name="arrow-bottom-left" size={20} color={t.c.onInk} />
          <AppText variant="label" color={t.c.onInk} style={styles.bold}>
            I got
          </AppText>
        </Pressable>
      </View>
    </View>
  );
}

function PeopleCard({ title, rows, muted }: { title: string; rows: PersonRow[]; muted?: boolean }) {
  const t = useTheme();
  return (
    <View style={styles.group}>
      <AppText variant="label" color={t.c.textMuted} accessibilityRole="header">
        {title}
      </AppText>
      <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
        {rows.map((p, i) => {
          const main = p.balances[0];
          const color = !main ? t.c.textMuted : main.balance > 0 ? t.c.income : t.c.expense;
          const words = balanceWords(p);
          return (
            <Pressable
              key={p.id}
              onPress={() => router.push({ pathname: '/loans/[id]', params: { id: String(p.id) } })}
              accessibilityRole="button"
              accessibilityLabel={`${p.name}, ${words}`}
              android_ripple={{ color: t.c.border }}
              style={[styles.row, i > 0 && { borderTopWidth: StyleSheet.hairlineWidth, borderTopColor: t.c.border }]}
            >
              <Avatar name={p.name} size={44} color={muted ? t.c.textFaint : color} />
              <View style={styles.grow}>
                <AppText variant="label" numberOfLines={1} style={styles.bold}>
                  {p.name}
                </AppText>
                <AppText variant="small" color={t.c.textMuted} numberOfLines={1}>
                  {p.lastDay !== null ? `Last: ${relativeDayLabel(p.lastDay)}` : 'No records yet'}
                </AppText>
              </View>
              <View style={styles.amounts}>
                {main ? (
                  p.balances.map((b) => (
                    <Money key={b.currency} minor={Math.abs(b.balance)} currency={b.currency} variant="label" color={b.balance > 0 ? t.c.income : t.c.expense} style={styles.bold} />
                  ))
                ) : (
                  <Icon name="check-circle-outline" size={22} color={t.c.textMuted} />
                )}
                {main ? (
                  <AppText variant="small" color={t.c.textMuted}>
                    {p.balances.every((b) => b.balance > 0) ? 'owes you' : p.balances.every((b) => b.balance < 0) ? 'you owe' : 'both ways'}
                  </AppText>
                ) : null}
              </View>
              <Icon name="chevron-right" size={20} color={t.c.textFaint} />
            </Pressable>
          );
        })}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: { paddingHorizontal: 20, gap: 16 },
  header: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  grow: { flex: 1 },
  bold: { fontWeight: '700' },
  centerText: { textAlign: 'center' },
  totals: { flexDirection: 'row', alignItems: 'center', padding: 18, gap: 16 },
  divider: { width: StyleSheet.hairlineWidth, alignSelf: 'stretch' },
  empty: { alignItems: 'center', gap: 8, padding: 24 },
  group: { gap: 8 },
  card: { paddingHorizontal: 16 },
  row: { flexDirection: 'row', alignItems: 'center', gap: 12, paddingVertical: 12, minHeight: 64 },
  amounts: { alignItems: 'flex-end' },
  bottom: { position: 'absolute', left: 0, right: 0, bottom: 0, flexDirection: 'row', gap: 12, paddingHorizontal: 20 },
  action: { flex: 1, height: 56, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 8 },
});
