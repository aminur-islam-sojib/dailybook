import { memo } from 'react';
import { Pressable } from 'react-native';

import { Icon, type IconName } from '@/components/Icon';
import { useTheme } from '@/theme/ThemeProvider';

type Props = {
  icon: IconName;
  label: string;
  onPress: () => void;
  size?: number;
  disabled?: boolean;
};

/** Round icon button (header menu, month arrows). 48 dp touch target. */
export const IconButton = memo(function IconButton({ icon, label, onPress, size = 48, disabled }: Props) {
  const t = useTheme();
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      onPress={onPress}
      disabled={disabled}
      hitSlop={4}
      android_ripple={{ color: t.c.border, borderless: true }}
      style={{
        width: size,
        height: size,
        borderRadius: size / 2,
        backgroundColor: t.c.surface,
        alignItems: 'center',
        justifyContent: 'center',
        opacity: disabled ? 0.4 : 1,
      }}
    >
      <Icon name={icon} size={22} color={t.c.text} />
    </Pressable>
  );
});
