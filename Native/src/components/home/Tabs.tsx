import { memo } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/AppText';
import { useTheme } from '@/theme/ThemeProvider';

type Props<K extends string> = { tabs: { key: K; label: string }[]; value: K; onChange: (k: K) => void };

function TabsInner<K extends string>({ tabs, value, onChange }: Props<K>) {
  const t = useTheme();
  return (
    <View style={[styles.row, { borderBottomColor: t.c.border }]} accessibilityRole="tablist">
      {tabs.map((tab) => {
        const active = tab.key === value;
        return (
          <Pressable
            key={tab.key}
            onPress={() => onChange(tab.key)}
            accessibilityRole="tab"
            accessibilityState={{ selected: active }}
            style={styles.tab}
          >
            <AppText variant="label" color={active ? t.c.text : t.c.textMuted} style={{ fontWeight: active ? '700' : '500' }}>
              {tab.label}
            </AppText>
            <View style={[styles.indicator, { backgroundColor: active ? t.c.primary : 'transparent' }]} />
          </Pressable>
        );
      })}
    </View>
  );
}

export const Tabs = memo(TabsInner) as typeof TabsInner;

const styles = StyleSheet.create({
  row: { flexDirection: 'row', borderBottomWidth: StyleSheet.hairlineWidth },
  tab: { flex: 1, alignItems: 'center', paddingTop: 12, gap: 10, minHeight: 48 },
  indicator: { height: 3, alignSelf: 'stretch', borderRadius: 2 },
});
