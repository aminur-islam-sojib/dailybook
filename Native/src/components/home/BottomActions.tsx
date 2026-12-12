import { memo } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { Icon } from '@/components/Icon';
import { AppText } from '@/components/AppText';
import { useTheme } from '@/theme/ThemeProvider';

type Props = { onIncome: () => void; onExpense: () => void };

export const BOTTOM_ACTIONS_HEIGHT = 92;

/** The two big buttons, always within thumb reach. */
export const BottomActions = memo(function BottomActions({ onIncome, onExpense }: Props) {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  return (
    <View style={[styles.bar, { paddingBottom: insets.bottom + 12, backgroundColor: t.c.bg }]}>
      <Pressable
        onPress={onIncome}
        accessibilityRole="button"
        accessibilityLabel="Add income"
        android_ripple={{ color: t.c.textMuted }}
        style={[styles.btn, { backgroundColor: t.c.ink, borderRadius: t.radius.pill }]}
      >
        <Icon name="plus" size={22} color={t.c.onInk} />
        <AppText variant="heading" color={t.c.onInk}>
          Income
        </AppText>
      </Pressable>
      <Pressable
        onPress={onExpense}
        accessibilityRole="button"
        accessibilityLabel="Add expense"
        android_ripple={{ color: t.c.onPrimary }}
        style={[styles.btn, { backgroundColor: t.c.primary, borderRadius: t.radius.pill }]}
      >
        <Icon name="minus" size={22} color={t.c.onPrimary} />
        <AppText variant="heading" color={t.c.onPrimary}>
          Expenses
        </AppText>
      </Pressable>
    </View>
  );
});

const styles = StyleSheet.create({
  bar: { position: 'absolute', left: 0, right: 0, bottom: 0, flexDirection: 'row', gap: 12, paddingHorizontal: 20, paddingTop: 12 },
  btn: { flex: 1, height: 60, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 8, overflow: 'hidden' },
});
