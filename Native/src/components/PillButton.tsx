import { ActivityIndicator, Pressable, StyleSheet } from 'react-native';

import { Icon, type IconName } from '@/components/Icon';
import { useTheme } from '@/theme/ThemeProvider';

import { AppText } from './AppText';

type Props = {
  label: string;
  icon: IconName;
  onPress: () => void;
  /** ink: the main action. outline: a second choice. danger: deletes things. */
  tone?: 'ink' | 'outline' | 'danger';
  disabled?: boolean;
  /** Shows a spinner and ignores taps. */
  busy?: boolean;
};

/** Full-width 56 dp pill, like the Save buttons. */
export function PillButton({ label, icon, onPress, tone = 'ink', disabled, busy }: Props) {
  const t = useTheme();
  const bg = tone === 'ink' ? t.c.ink : tone === 'danger' ? t.c.expense : 'transparent';
  const fg = tone === 'ink' ? t.c.onInk : tone === 'danger' ? t.c.onPrimary : t.c.text;
  return (
    <Pressable
      onPress={onPress}
      disabled={disabled || busy}
      accessibilityRole="button"
      accessibilityState={{ disabled: !!disabled, busy: !!busy }}
      style={[
        styles.pill,
        {
          backgroundColor: bg,
          borderRadius: t.radius.pill,
          borderWidth: tone === 'outline' ? 1.5 : 0,
          borderColor: t.c.text,
          opacity: disabled ? 0.4 : 1,
        },
      ]}
    >
      {busy ? <ActivityIndicator color={fg} /> : <Icon name={icon} size={20} color={fg} />}
      <AppText variant="label" color={fg} style={{ fontWeight: '700' }}>
        {label}
      </AppText>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  pill: { minHeight: 56, paddingHorizontal: 20, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 8, alignSelf: 'stretch' },
});
