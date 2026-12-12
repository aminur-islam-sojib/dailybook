import { type Href, router } from 'expo-router';
import { Pressable, ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { Icon, type IconName } from '@/components/Icon';
import { AppText } from '@/components/AppText';
import { IconButton } from '@/components/IconButton';
import { useTheme } from '@/theme/ThemeProvider';

type Item = { icon: IconName; label: string; href?: Href };

const ITEMS: Item[] = [
  { icon: 'cash-multiple', label: 'Accounts', href: '/accounts' },
  { icon: 'shape-outline', label: 'Categories', href: '/categories' },
  { icon: 'chart-box-outline', label: 'Statistics', href: '/stats' },
  { icon: 'account-cash-outline', label: 'Lend & Borrow', href: '/loans' },
  { icon: 'cog-outline', label: 'Settings', href: '/settings' },
  { icon: 'cloud-upload-outline', label: 'Back up & restore', href: '/backup' },
  { icon: 'tray-arrow-down', label: 'Import CoinPie backup', href: '/import' },
  { icon: 'flask-outline', label: 'Developer lab', href: '/lab' },
];

export default function Menu() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  return (
    <View style={[styles.root, { backgroundColor: t.c.bg }]}>
      <View style={[styles.header, { paddingTop: insets.top + 12, paddingHorizontal: 20, paddingBottom: 8 }]}>
        <IconButton icon="arrow-left" label="Back" onPress={() => router.back()} />
        <AppText variant="heading" accessibilityRole="header">
          Menu
        </AppText>
      </View>
      <ScrollView contentContainerStyle={[styles.content, { paddingTop: 4, paddingBottom: insets.bottom + 24 }]}>
        <View style={[styles.list, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
          {ITEMS.map((item) => {
            const href = item.href;
            return (
              <Pressable
                key={item.label}
                disabled={!href}
                onPress={href ? () => router.push(href) : undefined}
                accessibilityRole="button"
                accessibilityState={{ disabled: !href }}
                android_ripple={{ color: t.c.border }}
                style={styles.item}
              >
                <Icon name={item.icon} size={24} color={href ? t.c.text : t.c.textFaint} />
                <AppText style={{ flex: 1 }} color={href ? t.c.text : t.c.textFaint}>
                  {item.label}
                </AppText>
                {href ? (
                  <Icon name="chevron-right" size={22} color={t.c.textFaint} />
                ) : (
                  <AppText variant="small" color={t.c.textFaint}>
                    Coming soon
                  </AppText>
                )}
              </Pressable>
            );
          })}
        </View>
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: { paddingHorizontal: 20, gap: 16 },
  header: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  list: { overflow: 'hidden', paddingVertical: 4 },
  item: { flexDirection: 'row', alignItems: 'center', gap: 14, paddingHorizontal: 18, height: 56 },
});
