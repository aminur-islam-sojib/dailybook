import MaterialCommunityIcons from '@expo/vector-icons/MaterialCommunityIcons';
import * as Haptics from 'expo-haptics';
import { memo } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import type { KeypadKey } from '@/lib/keypad';
import { useTheme } from '@/theme/ThemeProvider';

import { AppText } from './AppText';

const ROWS: KeypadKey[][] = [
  ['1', '2', '3', 'back'],
  ['4', '5', '6', '+'],
  ['7', '8', '9', '-'],
  ['.', '0', 'clear'],
];

const LABEL: Partial<Record<KeypadKey, string>> = { '-': '−', clear: 'C' };

/**
 * Our own number pad: appears instantly with the sheet (the system keyboard
 * is slow to open on low-end phones and shifts the layout).
 */
export const Keypad = memo(function Keypad({ onKey }: { onKey: (k: KeypadKey) => void }) {
  const t = useTheme();
  return (
    <View style={styles.grid}>
      {ROWS.map((row, r) => (
        <View key={r} style={styles.row}>
          {row.map((key) => {
            const wide = key === 'clear';
            const op = key === '+' || key === '-' || key === 'back' || key === 'clear';
            return (
              <Pressable
                key={key}
                accessibilityRole="button"
                accessibilityLabel={key === 'back' ? 'Delete' : key === 'clear' ? 'Clear' : key === '-' ? 'Minus' : key}
                onPress={() => {
                  Haptics.selectionAsync().catch(() => {});
                  onKey(key);
                }}
                onLongPress={key === 'back' ? () => onKey('clear') : undefined}
                android_ripple={{ color: t.c.border }}
                style={[
                  styles.key,
                  { flex: wide ? 2 : 1, borderRadius: t.radius.tile, backgroundColor: op ? t.c.surfaceSunken : t.c.surface },
                ]}
              >
                {key === 'back' ? (
                  <MaterialCommunityIcons name="backspace-outline" size={24} color={t.c.text} />
                ) : (
                  <AppText variant="heading">{LABEL[key] ?? key}</AppText>
                )}
              </Pressable>
            );
          })}
        </View>
      ))}
    </View>
  );
});

const styles = StyleSheet.create({
  grid: { gap: 8 },
  row: { flexDirection: 'row', gap: 8 },
  key: { height: 52, alignItems: 'center', justifyContent: 'center', overflow: 'hidden' },
});
