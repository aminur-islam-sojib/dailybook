import { router } from 'expo-router';
import { memo } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/AppText';
import { Icon, type IconName } from '@/components/Icon';
import { Logo } from '@/components/Logo';
import { withAlpha } from '@/lib/color';
import { useTheme } from '@/theme/ThemeProvider';

const FEATURES: { icon: IconName; title: string; detail: string }[] = [
  { icon: 'lightning-bolt', title: 'Add in seconds', detail: 'Type the amount, tap a category, done.' },
  { icon: 'chart-donut', title: 'See where it goes', detail: 'Monthly totals, categories and charts.' },
  { icon: 'account-cash-outline', title: 'Lend & borrow', detail: 'Know who owes you, and whom you owe.' },
  { icon: 'shield-lock-outline', title: 'Yours alone', detail: 'Stays on this phone. Works offline.' },
];

/** First launch: nothing recorded yet. Daybook's own welcome. */
export const WelcomeCard = memo(function WelcomeCard() {
  const t = useTheme();
  return (
    <View style={styles.root}>
      <View style={styles.hero}>
        <Logo size={88} />
        <AppText variant="title" accessibilityRole="header" style={styles.center}>
          Welcome to Day<AppText variant="title" color={t.c.primary}>Book</AppText>
        </AppText>
        <AppText color={t.c.textMuted} style={styles.center}>
          Your money, day by day.
        </AppText>
      </View>

      <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
        {FEATURES.map((f) => (
          <View key={f.title} style={styles.feature}>
            <View style={[styles.badge, { backgroundColor: withAlpha(t.c.primary, 0.14), borderRadius: t.radius.tile }]}>
              <Icon name={f.icon} size={22} color={t.c.primary} />
            </View>
            <View style={styles.grow}>
              <AppText variant="label" style={styles.bold}>
                {f.title}
              </AppText>
              <AppText variant="small" color={t.c.textMuted}>
                {f.detail}
              </AppText>
            </View>
          </View>
        ))}
      </View>

      <View style={styles.start}>
        <AppText variant="label" color={t.c.text} style={[styles.center, styles.bold]}>
          Start with Income or Expenses below
        </AppText>
        <Icon name="arrow-down" size={22} color={t.c.primary} />
      </View>

      <Pressable onPress={() => router.push('/backup')} accessibilityRole="button" hitSlop={8} style={styles.restore}>
        <AppText variant="small" color={t.c.textMuted} style={{ textDecorationLine: 'underline' }}>
          New phone? Restore a DayBook backup
        </AppText>
      </Pressable>
    </View>
  );
});

const styles = StyleSheet.create({
  root: { gap: 20, paddingTop: 8 },
  hero: { alignItems: 'center', gap: 8 },
  center: { textAlign: 'center' },
  card: { paddingVertical: 8, paddingHorizontal: 16 },
  feature: { flexDirection: 'row', alignItems: 'center', gap: 14, paddingVertical: 10 },
  badge: { width: 44, height: 44, alignItems: 'center', justifyContent: 'center' },
  grow: { flex: 1 },
  bold: { fontWeight: '700' },
  start: { alignItems: 'center', gap: 4 },
  restore: { alignSelf: 'center', padding: 8, minHeight: 44, justifyContent: 'center' },
});
