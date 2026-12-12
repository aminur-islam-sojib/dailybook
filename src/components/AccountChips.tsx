import { memo } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/AppText';
import { Icon, safeIconName } from '@/components/Icon';
import type { Account } from '@/db/schema';
import { useTheme } from '@/theme/ThemeProvider';

type Props = {
  accounts: Account[];
  selectedId: number;
  onSelect: (id: number) => void;
  /** Spoken before the choices, e.g. "Paid from". */
  label: string;
};

/**
 * "Cash · bKash · Bank" as one row of chips (wrapping when there are many).
 * Nothing at all while there is only one account, so people who don't use
 * accounts never see an extra control.
 */
export const AccountChips = memo(function AccountChips({ accounts, selectedId, onSelect, label }: Props) {
  const t = useTheme();
  if (accounts.length < 2) return null;
  return (
    <View style={styles.row} accessibilityRole="radiogroup" accessibilityLabel={label}>
      {accounts.map((a) => {
        const on = a.id === selectedId;
        return (
          <Pressable
            key={a.id}
            onPress={() => onSelect(a.id)}
            accessibilityRole="radio"
            accessibilityState={{ checked: on }}
            accessibilityLabel={a.name}
            style={[styles.chip, { borderRadius: t.radius.full, backgroundColor: on ? t.c.ink : t.c.surface }]}
          >
            <Icon name={safeIconName(a.icon)} size={18} color={on ? t.c.onInk : a.color} />
            <AppText variant="label" numberOfLines={1} color={on ? t.c.onInk : t.c.text} style={styles.name}>
              {a.name}
            </AppText>
          </Pressable>
        );
      })}
    </View>
  );
});

const styles = StyleSheet.create({
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  chip: { flexDirection: 'row', alignItems: 'center', gap: 6, paddingHorizontal: 14, height: 38, maxWidth: '100%' },
  name: { flexShrink: 1 },
});
