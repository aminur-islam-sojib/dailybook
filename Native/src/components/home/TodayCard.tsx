import { memo, useCallback } from 'react';
import { StyleSheet, View } from 'react-native';

import { AppText } from '@/components/AppText';
import { Money } from '@/components/Money';
import { useLiveQuery } from '@/db/live';
import { dayStats } from '@/db/queries';
import { formatDay } from '@/lib/date';
import { useTheme } from '@/theme/ThemeProvider';

type Props = { currency: string; day: number };

/** Today's spending and income, and how the spending compares with the week before. */
export const TodayCard = memo(function TodayCard({ currency, day }: Props) {
  const t = useTheme();
  const load = useCallback(() => dayStats(currency, day), [currency, day]);
  const s = useLiveQuery(['entries', 'categories'], load);

  const diff = s.expense - s.weekAverage;
  const muted = t.c.textMuted;

  return (
    <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
      <View style={styles.head}>
        <AppText variant="heading">Today</AppText>
        <AppText variant="small" color={muted}>
          {formatDay(day, day)}
          {s.count > 0 ? ` · ${s.count} ${s.count === 1 ? 'entry' : 'entries'}` : ''}
        </AppText>
      </View>

      <View style={styles.row}>
        <Stat label="Spent" dot={t.c.expense}>
          <Money minor={s.expense} currency={currency} variant="amount" fit />
        </Stat>
        <Stat label="Earned" dot={t.c.income}>
          <Money minor={s.income} currency={currency} variant="amount" fit />
        </Stat>
      </View>

      <View style={[styles.note, { borderTopColor: t.c.border }]}>
        <AppText variant="small" color={muted}>
          {s.weekAverage === 0 ? (
            s.count === 0 ? (
              'Nothing added yet today.'
            ) : (
              'No spending in the 7 days before today.'
            )
          ) : s.expense === 0 ? (
            <>
              Nothing spent yet. Your 7-day average is{' '}
              <Money minor={s.weekAverage} currency={currency} variant="small" color={muted} />
              /day
            </>
          ) : diff === 0 ? (
            'Right on your 7-day average.'
          ) : (
            <>
              <Money
                minor={Math.abs(diff)}
                currency={currency}
                variant="small"
                color={diff > 0 ? t.c.expense : t.c.income}
                style={styles.bold}
              />
              {diff > 0 ? ' more' : ' less'} than your 7-day average of{' '}
              <Money minor={s.weekAverage} currency={currency} variant="small" color={muted} />
              /day
            </>
          )}
        </AppText>
      </View>
    </View>
  );
});

function Stat({ label, dot, children }: { label: string; dot: string; children: React.ReactNode }) {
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
  head: {
    flexDirection: 'row',
    alignItems: 'baseline',
    justifyContent: 'space-between',
    gap: 8,
  },
  row: { flexDirection: 'row', gap: 8 },
  col: { flex: 1, gap: 4 },
  label: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  dot: { width: 8, height: 8, borderRadius: 4 },
  note: { borderTopWidth: StyleSheet.hairlineWidth, paddingTop: 10 },
  bold: { fontWeight: '700' },
});
