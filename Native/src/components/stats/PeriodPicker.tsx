import { memo } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { Icon } from '@/components/Icon';
import { AppText } from '@/components/AppText';
import { Tabs } from '@/components/home/Tabs';
import { IconButton } from '@/components/IconButton';
import { formatDay, today } from '@/lib/date';
import { pickDate } from '@/lib/pickDate';
import { customPeriod, isLatest, monthStart, type Period, type PeriodKind, periodAround, periodTitle, shiftPeriod } from '@/lib/period';
import { useTheme } from '@/theme/ThemeProvider';

const KINDS: { key: PeriodKind; label: string }[] = [
  { key: 'week', label: 'Week' },
  { key: 'month', label: 'Month' },
  { key: 'year', label: 'Year' },
  { key: 'custom', label: 'Custom' },
];

const UNIT: Record<PeriodKind, string> = { week: 'week', month: 'month', year: 'year', custom: 'range' };

type Props = { period: Period; onChange: (p: Period) => void };

/** Week / Month / Year / Custom, then ‹ title › (or From / To days for Custom). */
export const PeriodPicker = memo(function PeriodPicker({ period, onChange }: Props) {
  const t = useTheme();
  const now = today();
  const latest = isLatest(period, now);
  const unit = UNIT[period.kind];

  function changeKind(kind: PeriodKind) {
    if (kind === period.kind) return;
    // Keep looking at the same time: the new period contains the old one's last day (or today).
    const anchor = Math.min(period.range.end, now);
    onChange(kind === 'custom' ? customPeriod(monthStart(anchor), anchor) : periodAround(kind, anchor));
  }

  return (
    <View style={styles.wrap}>
      <Tabs tabs={KINDS} value={period.kind} onChange={changeKind} />
      <View style={styles.row}>
        <IconButton icon="chevron-left" label={`Previous ${unit}`} onPress={() => onChange(shiftPeriod(period, -1))} />
        {period.kind === 'custom' ? (
          <View style={styles.days}>
            <DayChip
              label="From"
              day={period.range.start}
              onPress={() => pickDate(period.range.start, (d) => onChange(customPeriod(d, Math.max(d, period.range.end))))}
            />
            <DayChip
              label="To"
              day={period.range.end}
              onPress={() => pickDate(Math.min(period.range.end, now), (d) => onChange(customPeriod(Math.min(d, period.range.start), d)))}
            />
          </View>
        ) : (
          <Pressable
            onPress={() => onChange(periodAround(period.kind as Exclude<PeriodKind, 'custom'>, now))}
            disabled={latest}
            accessibilityRole="button"
            accessibilityLabel={latest ? periodTitle(period) : `${periodTitle(period)}. Back to this ${unit}`}
            style={styles.title}
          >
            <AppText variant="heading" numberOfLines={1}>
              {periodTitle(period)}
            </AppText>
            {!latest ? (
              <AppText variant="small" color={t.c.primary}>
                Back to this {unit}
              </AppText>
            ) : null}
          </Pressable>
        )}
        <IconButton icon="chevron-right" label={`Next ${unit}`} disabled={latest} onPress={() => onChange(shiftPeriod(period, 1))} />
      </View>
    </View>
  );
});

function DayChip({ label, day, onPress }: { label: string; day: number; onPress: () => void }) {
  const t = useTheme();
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="button"
      accessibilityLabel={`${label} ${formatDay(day)}. Change`}
      style={[styles.chip, { backgroundColor: t.c.surface, borderRadius: t.radius.tile }]}
    >
      <AppText variant="small" color={t.c.textMuted}>
        {label}
      </AppText>
      <View style={styles.chipValue}>
        <AppText variant="label" numberOfLines={1} style={styles.bold}>
          {formatDay(day)}
        </AppText>
        <Icon name="calendar-blank-outline" size={16} color={t.c.textMuted} />
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  wrap: { gap: 12 },
  row: { flexDirection: 'row', alignItems: 'center', gap: 8 },
  title: { flex: 1, alignItems: 'center', justifyContent: 'center', minHeight: 48 },
  days: { flex: 1, flexDirection: 'row', gap: 8 },
  chip: { flex: 1, paddingHorizontal: 12, paddingVertical: 6, minHeight: 48, justifyContent: 'center' },
  chipValue: { flexDirection: 'row', alignItems: 'center', gap: 4 },
  bold: { fontWeight: '700' },
});
