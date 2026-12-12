import { Pressable, StyleSheet, View } from 'react-native';

import { Icon } from '@/components/Icon';
import { useTheme } from '@/theme/ThemeProvider';

import { AppText } from './AppText';

/** A radio option with a title and a line of detail. */
export function ChoiceRow({ selected, title, detail, onPress }: { selected: boolean; title: string; detail: string; onPress: () => void }) {
  const t = useTheme();
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="radio"
      accessibilityState={{ checked: selected }}
      style={[
        styles.row,
        { backgroundColor: t.c.surface, borderRadius: t.radius.tile, borderWidth: 2, borderColor: selected ? t.c.primary : 'transparent' },
      ]}
    >
      <Icon name={selected ? 'radiobox-marked' : 'radiobox-blank'} size={22} color={selected ? t.c.primary : t.c.textFaint} />
      <View style={{ flex: 1, gap: 2 }}>
        <AppText variant="label" style={{ fontWeight: '700' }}>
          {title}
        </AppText>
        <AppText variant="small" color={t.c.textMuted}>
          {detail}
        </AppText>
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', gap: 12, padding: 14 },
});
