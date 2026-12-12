import { memo, useCallback, useMemo, useState } from 'react';
import { StyleSheet, View } from 'react-native';

import { Icon } from '@/components/Icon';
import { AppText } from '@/components/AppText';
import { Money } from '@/components/Money';
import { useLiveQuery } from '@/db/live';
import { dailyTotals, typeTotal } from '@/db/queries';
import { getCurrency } from '@/lib/currency';
import { formatRange, today } from '@/lib/date';
import { formatMoney } from '@/lib/money';
import { bucketsFor, comparisonRange, fillBuckets, percentChange, type Period, previousName } from '@/lib/period';
import { useTheme } from '@/theme/ThemeProvider';

import { BarChart } from './BarChart';

type Props = {
  type: 'EXPENSE' | 'INCOME';
  currency: string;
  period: Period;
  /** Only this category (the category detail screen). */
  categoryId?: number;
  color: string;
  title: string;
};

const UNIT = { d: 'day', w: 'week', m: 'month' } as const;

/** Total for the period, how it compares with the one before, the average and the bars. */
export const TrendCard = memo(function TrendCard({ type, currency, period, categoryId, color, title }: Props) {
  const t = useTheme();
  const now = today();
  const buckets = useMemo(() => bucketsFor(period), [period]);
  const before = useMemo(() => comparisonRange(period, now), [period, now]);

  const load = useCallback(
    () => ({
      byDay: dailyTotals(type, currency, period.range, categoryId),
      current: typeTotal(type, currency, period.range, categoryId),
      previous: typeTotal(type, currency, before, categoryId).total,
    }),
    [type, currency, period.range, before, categoryId],
  );
  const { byDay, current, previous } = useLiveQuery(['entries', 'categories'], load);
  const values = useMemo(() => fillBuckets(buckets, byDay), [buckets, byDay]);

  // Selection belongs to one period: picking another period clears it.
  const [picked, setPicked] = useState<{ key: string; index: number } | null>(null);
  const periodKey = `${period.kind}:${period.range.start}:${period.range.end}`;
  const selected = picked?.key === periodKey ? picked.index : null;

  // Average per bar over the bars that have started (a running month isn't diluted by days to come).
  const started = buckets.filter((b) => b.range.start <= now).length;
  // Rounded to whole taka (or dollars…): "about ৳613 a day", not ৳612.83.
  const whole = 10 ** getCurrency(currency).decimals;
  const average = started > 0 ? Math.round(current.total / started / whole) * whole : null;
  const unit = UNIT[(buckets[0]?.key.charAt(0) ?? 'd') as keyof typeof UNIT];

  const change = percentChange(current.total, previous);
  const up = current.total > previous;
  const good = type === 'INCOME' ? up : !up;
  const changeColor = current.total === previous || previous === 0 ? t.c.textMuted : good ? t.c.income : t.c.expense;
  const versus = previousName(period, now);
  let changeText: string | null;
  if (change !== null) {
    changeText = change === 0 ? `Same as ${versus}` : `${Math.abs(change)}% ${up ? 'more' : 'less'} than ${versus}`;
  } else {
    changeText = current.total > 0 ? `Nothing in ${versus}` : null;
  }

  return (
    <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
      <View style={styles.head}>
        <AppText variant="small" color={t.c.textMuted}>
          {title}
        </AppText>
        <Money minor={current.total} currency={currency} variant="amountXL" fit />
        <AppText variant="small" color={t.c.textMuted}>
          {current.count === 1 ? '1 entry' : `${current.count} entries`}
          {average !== null && current.total > 0 ? ` · about ${formatMoney(average, currency)} a ${unit}` : ''}
        </AppText>
      </View>
      {changeText ? (
        <View
          style={styles.change}
          accessible
          accessibilityLabel={`${changeText}, ${formatRange(before)}: ${formatMoney(previous, currency)}`}
        >
          {change !== null && change !== 0 ? (
            <Icon name={up ? 'arrow-up' : 'arrow-down'} size={16} color={changeColor} />
          ) : null}
          <AppText variant="small" color={changeColor} style={styles.grow}>
            {changeText}
            {previous > 0 ? (
              <AppText variant="small" color={t.c.textMuted}>
                {' '}({formatMoney(previous, currency)})
              </AppText>
            ) : null}
          </AppText>
        </View>
      ) : null}
      <BarChart
        buckets={buckets}
        values={values}
        currency={currency}
        color={color}
        average={average}
        selected={selected}
        onSelect={(i) => setPicked(i === null ? null : { key: periodKey, index: i })}
      />
    </View>
  );
});

const styles = StyleSheet.create({
  card: { padding: 18, gap: 14 },
  head: { gap: 2 },
  change: { flexDirection: 'row', alignItems: 'center', gap: 4 },
  grow: { flex: 1 },
});
