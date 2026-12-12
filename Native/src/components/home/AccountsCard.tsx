import { router } from 'expo-router';
import { memo, useCallback } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/AppText';
import { Icon, safeIconName } from '@/components/Icon';
import { Money } from '@/components/Money';
import { type TableName, useLiveQuery } from '@/db/live';
import { accountBalances } from '@/db/queries';
import type { DayRange } from '@/lib/date';
import { formatMoney } from '@/lib/money';
import { periodToParams } from '@/lib/period';
import { useTheme } from '@/theme/ThemeProvider';

type Props = {
  currency: string;
  /** The month on Home; balances are at its last day, so they add up to the Balance above. */
  range: DayRange;
};

const TABLES: TableName[] = ['entries', 'categories', 'loan_entries', 'transfers', 'adjustments', 'accounts'];

/** "Where your money is": each account's balance. Hidden while there is only Cash. */
export const AccountsCard = memo(function AccountsCard({ currency, range }: Props) {
  const t = useTheme();
  const load = useCallback(() => accountBalances(currency, range.end), [currency, range.end]);
  const accounts = useLiveQuery(TABLES, load);
  if (accounts.length < 2) return null;
  const total = accounts.reduce((s, a) => s + a.balance, 0);

  return (
    <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
      <View style={styles.head}>
        <AppText variant="heading" accessibilityRole="header">
          Where your money is
        </AppText>
        <Money minor={total} currency={currency} variant="label" color={t.c.textMuted} />
      </View>
      {accounts.map((a) => (
        <Pressable
          key={a.id}
          onPress={() =>
            router.push({
              pathname: '/account/[id]',
              params: { id: String(a.id), currency, ...periodToParams({ kind: 'month', range }) },
            })
          }
          accessibilityRole="button"
          accessibilityLabel={`${a.name}${a.archived ? ', archived' : ''}, ${formatMoney(a.balance, currency)}`}
          style={({ pressed }) => [styles.row, { borderTopColor: t.c.border, opacity: pressed ? 0.6 : 1 }]}
        >
          <View style={[styles.icon, { backgroundColor: a.color + '22', borderRadius: t.radius.full }]}>
            <Icon name={safeIconName(a.icon)} size={20} color={a.color} />
          </View>
          <View style={styles.grow}>
            <AppText variant="label" numberOfLines={1}>
              {a.name}
            </AppText>
            {a.archived ? (
              <AppText variant="small" color={t.c.textMuted}>
                Archived
              </AppText>
            ) : null}
          </View>
          <Money
            minor={a.balance}
            currency={currency}
            variant="label"
            style={styles.bold}
            color={a.balance < 0 ? t.c.expense : t.c.text}
          />
          <Icon name="chevron-right" size={20} color={t.c.textFaint} />
        </Pressable>
      ))}
      {accounts.filter((a) => !a.archived).length > 1 ? (
        <Pressable
          onPress={() => router.push({ pathname: '/transfer', params: { currency } })}
          accessibilityRole="button"
          style={({ pressed }) => [
            styles.move,
            { borderColor: t.c.border, borderRadius: t.radius.full, opacity: pressed ? 0.6 : 1 },
          ]}
        >
          <Icon name="swap-vertical" size={18} color={t.c.text} />
          <AppText variant="label">Move money</AppText>
        </Pressable>
      ) : null}
    </View>
  );
});

const styles = StyleSheet.create({
  card: { paddingHorizontal: 18, paddingTop: 16, paddingBottom: 14 },
  head: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', paddingBottom: 8 },
  row: { flexDirection: 'row', alignItems: 'center', gap: 12, minHeight: 56, borderTopWidth: StyleSheet.hairlineWidth },
  icon: { width: 36, height: 36, alignItems: 'center', justifyContent: 'center' },
  grow: { flex: 1 },
  bold: { fontWeight: '700' },
  move: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
    height: 44,
    borderWidth: 1,
    marginTop: 6,
  },
});
