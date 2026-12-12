import { memo, useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/AppText';
import { IconButton } from '@/components/IconButton';
import { addMonths, fromEpochDay, MONTHS_LONG, monthGrid, today, weekdayHeaders } from '@/lib/date';
import { useTheme } from '@/theme/ThemeProvider';

type Props = {
  value: number;
  onChange: (day: number) => void;
  /** Total height to fill; day cells shrink when a month needs 6 rows. */
  height: number;
};

const HEADERS = weekdayHeaders();

/** Month calendar (weeks start Saturday). Fits where the keypad sits. */
export const DayPicker = memo(function DayPicker({ value, onChange, height }: Props) {
  const t = useTheme();
  const start = fromEpochDay(value);
  const [ym, setYm] = useState({ year: start.year, month: start.month });
  const now = today();
  const weeks = monthGrid(ym.year, ym.month);
  const cellHeight = Math.min(36, Math.floor((height - 66) / weeks.length));

  return (
    <View style={[styles.root, { height }]}>
      <View style={styles.header}>
        <IconButton icon="chevron-left" label="Previous month" size={40} onPress={() => setYm((p) => addMonths(p.year, p.month, -1))} />
        <AppText variant="label" style={styles.bold}>
          {MONTHS_LONG[ym.month - 1]} {ym.year}
        </AppText>
        <IconButton icon="chevron-right" label="Next month" size={40} onPress={() => setYm((p) => addMonths(p.year, p.month, 1))} />
      </View>
      <View style={styles.week}>
        {HEADERS.map((h) => (
          <AppText key={h} variant="small" color={t.c.textMuted} style={styles.cellText}>
            {h}
          </AppText>
        ))}
      </View>
      {weeks.map((week, i) => (
        <View key={i} style={styles.week}>
          {week.map((d, j) => {
            if (d === null) return <View key={j} style={[styles.cell, { height: cellHeight }]} />;
            const selected = d === value;
            const isToday = d === now;
            return (
              <Pressable
                key={j}
                onPress={() => onChange(d)}
                accessibilityRole="button"
                accessibilityState={{ selected }}
                accessibilityLabel={`${fromEpochDay(d).day} ${MONTHS_LONG[ym.month - 1]}`}
                style={[styles.cell, { height: cellHeight }]}
              >
                <View
                  style={[
                    styles.dot,
                    { width: cellHeight, height: cellHeight, borderRadius: cellHeight / 2 },
                    selected && { backgroundColor: t.c.primary },
                    !selected && isToday && { borderWidth: 1.5, borderColor: t.c.primary },
                  ]}
                >
                  <AppText variant="label" color={selected ? t.c.onPrimary : d > now ? t.c.textFaint : t.c.text}>
                    {fromEpochDay(d).day}
                  </AppText>
                </View>
              </Pressable>
            );
          })}
        </View>
      ))}
    </View>
  );
});

const styles = StyleSheet.create({
  root: { gap: 2 },
  header: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginBottom: 2 },
  bold: { fontWeight: '700' },
  week: { flexDirection: 'row' },
  cell: { flex: 1, alignItems: 'center', justifyContent: 'center' },
  dot: { alignItems: 'center', justifyContent: 'center' },
  cellText: { flex: 1, textAlign: 'center' },
});
