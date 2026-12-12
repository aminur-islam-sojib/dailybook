import { memo } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/AppText';
import { IconButton } from '@/components/IconButton';
import { MONTHS_LONG } from '@/lib/date';
import { useTheme } from '@/theme/ThemeProvider';

type Props = {
  year: number;
  month: number;
  isCurrent: boolean;
  onPrev: () => void;
  onNext: () => void;
  onToday: () => void;
};

/** ‹ December 2026 ›  — tap the title to jump back to this month. */
export const PeriodSwitcher = memo(function PeriodSwitcher({ year, month, isCurrent, onPrev, onNext, onToday }: Props) {
  const t = useTheme();
  return (
    <View style={styles.row}>
      <IconButton icon="chevron-left" label="Previous month" onPress={onPrev} />
      <Pressable
        onPress={onToday}
        disabled={isCurrent}
        accessibilityRole="button"
        accessibilityLabel={isCurrent ? `${MONTHS_LONG[month - 1]} ${year}` : 'Back to this month'}
        style={styles.title}
      >
        <AppText variant="heading">
          {MONTHS_LONG[month - 1]} {year}
        </AppText>
        {!isCurrent ? (
          <AppText variant="small" color={t.c.primary}>
            Back to this month
          </AppText>
        ) : null}
      </Pressable>
      <IconButton icon="chevron-right" label="Next month" onPress={onNext} />
    </View>
  );
});

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  title: { flex: 1, alignItems: 'center', minHeight: 48, justifyContent: 'center' },
});
