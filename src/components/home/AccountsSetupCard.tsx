import { router } from 'expo-router';
import { memo } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/AppText';
import { Icon } from '@/components/Icon';
import { useLiveQuery } from '@/db/live';
import { hasSeveralAccounts } from '@/db/queries';
import { withAlpha } from '@/lib/color';
import { useSetting } from '@/storage/settings';
import { useTheme } from '@/theme/ThemeProvider';

/**
 * Once, on Home: "Where do you keep money?" Gone after setup, after "Not
 * now", or as soon as a second account exists.
 */
export const AccountsSetupCard = memo(function AccountsSetupCard() {
  const t = useTheme();
  const [dismissed, setDismissed] = useSetting('accountsSetupDismissed');
  const several = useLiveQuery(['accounts'], hasSeveralAccounts);
  if (dismissed || several) return null;

  return (
    <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
      <View style={styles.top}>
        <View style={[styles.badge, { backgroundColor: withAlpha(t.c.primary, 0.14), borderRadius: t.radius.tile }]}>
          <Icon name="cash-multiple" size={24} color={t.c.primary} />
        </View>
        <View style={styles.grow}>
          <AppText variant="label" style={styles.bold}>
            Keep money in bKash or a bank too?
          </AppText>
          <AppText variant="small" color={t.c.textMuted}>
            Add your accounts to see how much is in each. Takes a minute.
          </AppText>
        </View>
      </View>
      <View style={styles.buttons}>
        <Pressable
          onPress={() => setDismissed(true)}
          accessibilityRole="button"
          style={[styles.button, { backgroundColor: t.c.bg, borderRadius: t.radius.pill }]}
        >
          <AppText variant="label">Not now</AppText>
        </Pressable>
        <Pressable
          onPress={() => router.push('/accounts-setup')}
          accessibilityRole="button"
          style={[styles.button, { backgroundColor: t.c.ink, borderRadius: t.radius.pill }]}
        >
          <AppText variant="label" color={t.c.onInk} style={styles.bold}>
            Set up accounts
          </AppText>
        </Pressable>
      </View>
    </View>
  );
});

const styles = StyleSheet.create({
  card: { padding: 16, gap: 14 },
  top: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  badge: { width: 44, height: 44, alignItems: 'center', justifyContent: 'center' },
  grow: { flex: 1 },
  bold: { fontWeight: '700' },
  buttons: { flexDirection: 'row', gap: 10 },
  button: { flex: 1, height: 46, alignItems: 'center', justifyContent: 'center' },
});
