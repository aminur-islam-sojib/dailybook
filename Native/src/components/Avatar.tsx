import { memo } from 'react';
import { StyleSheet, View } from 'react-native';

import { AppText } from '@/components/AppText';
import { useTheme } from '@/theme/ThemeProvider';

/** A round badge with the first letter of a person's name. */
export const Avatar = memo(function Avatar({ name, size = 40, color }: { name: string; size?: number; color?: string }) {
  const t = useTheme();
  return (
    <View
      importantForAccessibility="no-hide-descendants"
      style={[styles.avatar, { width: size, height: size, borderRadius: size / 2, backgroundColor: color ?? t.c.ink }]}
    >
      <AppText variant={size >= 40 ? 'heading' : 'small'} color={color ? '#FFFFFF' : t.c.onInk} style={styles.bold}>
        {name.trim().charAt(0).toUpperCase() || '?'}
      </AppText>
    </View>
  );
});

const styles = StyleSheet.create({
  avatar: { alignItems: 'center', justifyContent: 'center' },
  bold: { fontWeight: '700' },
});
