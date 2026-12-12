import { useEffect, useSyncExternalStore } from 'react';
import { AccessibilityInfo, Platform, Pressable, StyleSheet, View } from 'react-native';
import Animated, { FadeInDown, FadeOutDown } from 'react-native-reanimated';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { useTheme } from '@/theme/ThemeProvider';

import { AppText } from './AppText';

/**
 * One message at a time at the bottom of the screen, with an optional Undo.
 * Call showSnackbar() from anywhere; <SnackbarHost /> lives in the root layout.
 */
type Snack = { id: number; message: string; actionLabel?: string; onAction?: () => void };

const HIDE_AFTER_MS = 5000;
/** With TalkBack on, reaching the Undo button takes longer. */
const HIDE_AFTER_MS_SCREEN_READER = 15000;
let screenReaderOn = false;
if (Platform.OS === 'android') {
  AccessibilityInfo.isScreenReaderEnabled()
    .then((on) => (screenReaderOn = on))
    .catch(() => {});
  AccessibilityInfo.addEventListener('screenReaderChanged', (on: boolean) => (screenReaderOn = on));
}
let current: Snack | null = null;
let nextId = 1;
const listeners = new Set<() => void>();
const emit = () => listeners.forEach((l) => l());

export function showSnackbar(message: string, action?: { label: string; onPress: () => void }) {
  current = { id: nextId++, message, actionLabel: action?.label, onAction: action?.onPress };
  emit();
  // A view that appears with its text already set isn't reliably read out, so say it.
  AccessibilityInfo.announceForAccessibility(action ? `${message}. ${action.label} available.` : message);
}

export function hideSnackbar() {
  current = null;
  emit();
}

const subscribe = (l: () => void) => {
  listeners.add(l);
  return () => listeners.delete(l);
};

/** Space to leave for the Home screen's bottom buttons. */
export const SNACKBAR_BOTTOM_OFFSET = 100;

export function SnackbarHost() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  const snack = useSyncExternalStore(subscribe, () => current);

  useEffect(() => {
    if (!snack) return;
    const timer = setTimeout(
      () => {
        if (current?.id === snack.id) hideSnackbar();
      },
      screenReaderOn ? HIDE_AFTER_MS_SCREEN_READER : HIDE_AFTER_MS,
    );
    return () => clearTimeout(timer);
  }, [snack]);

  if (!snack) return null;
  return (
    <View pointerEvents="box-none" style={[StyleSheet.absoluteFill, styles.wrap, { paddingBottom: insets.bottom + SNACKBAR_BOTTOM_OFFSET }]}>
      <Animated.View
        key={snack.id}
        entering={FadeInDown.duration(160)}
        exiting={FadeOutDown.duration(120)}
        style={[styles.bar, { backgroundColor: t.c.ink, borderRadius: t.radius.tile }]}
      >
        <AppText variant="label" color={t.c.onInk} style={styles.grow} numberOfLines={2}>
          {snack.message}
        </AppText>
        {snack.actionLabel ? (
          <Pressable
            accessibilityRole="button"
            hitSlop={8}
            onPress={() => {
              // Hide first: the action may show a new message (e.g. "Couldn't undo").
              hideSnackbar();
              snack.onAction?.();
            }}
            style={styles.action}
          >
            <AppText variant="label" color={t.c.primary} style={styles.bold}>
              {snack.actionLabel}
            </AppText>
          </Pressable>
        ) : null}
      </Animated.View>
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { justifyContent: 'flex-end', paddingHorizontal: 16 },
  bar: { flexDirection: 'row', alignItems: 'center', paddingLeft: 16, paddingRight: 8, minHeight: 52, gap: 8 },
  grow: { flex: 1, paddingVertical: 10 },
  action: { paddingHorizontal: 12, paddingVertical: 10 },
  bold: { fontWeight: '700' },
});
