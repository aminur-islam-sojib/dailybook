import { memo } from 'react';
import { StyleSheet, View } from 'react-native';

import { AppText } from '@/components/AppText';
import { Money } from '@/components/Money';
import type { PeriodSummary } from '@/db/queries';
import { useTheme } from '@/theme/ThemeProvider';

type Props = {
  summary: PeriodSummary;
  currency: string;
  previousMonthName: string;
};

/** Income · Expense · Balance, plus what the balance includes. */
export const SummaryCard = memo(function SummaryCard({ summary, currency, previousMonthName }: Props) {
  const t = useTheme();
  const m = (minor: number) => <Money minor={minor} currency={currency} variant="small" color={t.c.textMuted} />;
  const showCarry = summary.carriedOver !== 0;
  const showLent = summary.lent > 0;
  const showGot = summary.gotBack > 0;
  const showAdjusted = summary.adjusted !== 0;

  return (
    <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
      <View style={styles.row}>
        <Column label="Income" dot={t.c.income}>
          <Money minor={summary.income} currency={currency} variant="amount" fit />
        </Column>
        <Column label="Expense" dot={t.c.expense}>
          <Money minor={summary.expense} currency={currency} variant="amount" fit />
        </Column>
        <Column label="Balance" dot={t.c.ink}>
          <Money minor={summary.balance} currency={currency} variant="amount" fit />
        </Column>
      </View>
      {showCarry || showLent || showGot || showAdjusted ? (
        <View style={[styles.notes, { borderTopColor: t.c.border }]}>
          {showCarry ? (
            <AppText variant="small" color={t.c.textMuted}>
              Includes {m(summary.carriedOver)} carried over from {previousMonthName}
            </AppText>
          ) : null}
          {showLent || showGot ? (
            <AppText variant="small" color={t.c.textMuted}>
              Loans this month: {showLent ? <>{m(summary.lent)} lent</> : null}
              {showLent && showGot ? ', ' : null}
              {showGot ? <>{m(summary.gotBack)} paid back</> : null}
            </AppText>
          ) : null}
          {showAdjusted ? (
            <AppText variant="small" color={t.c.textMuted}>
              Balance corrections this month:{' '}
              <Money minor={summary.adjusted} currency={currency} variant="small" sign="always" color={t.c.textMuted} />
            </AppText>
          ) : null}
        </View>
      ) : null}
    </View>
  );
});

function Column({ label, dot, children }: { label: string; dot: string; children: React.ReactNode }) {
  const t = useTheme();
  return (
    <View style={styles.col}>
      <View style={styles.label}>
        <View style={[styles.dot, { backgroundColor: dot }]} />
        <AppText variant="small" color={t.c.textMuted}>
          {label}
        </AppText>
      </View>
      {children}
    </View>
  );
}

const styles = StyleSheet.create({
  card: { padding: 18, gap: 12 },
  row: { flexDirection: 'row', gap: 8 },
  col: { flex: 1, gap: 4 },
  label: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  dot: { width: 8, height: 8, borderRadius: 4 },
  notes: { borderTopWidth: StyleSheet.hairlineWidth, paddingTop: 10, gap: 2 },
});
