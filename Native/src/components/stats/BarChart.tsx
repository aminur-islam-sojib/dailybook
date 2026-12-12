import { memo, useEffect, useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';
import Animated, { Easing, FadeIn, useAnimatedStyle, useSharedValue, withDelay, withTiming } from 'react-native-reanimated';

import { AppText } from '@/components/AppText';
import { withAlpha } from '@/lib/color';
import { formatMoney } from '@/lib/money';
import type { Bucket } from '@/lib/period';
import { useTheme } from '@/theme/ThemeProvider';

type Props = {
  buckets: Bucket[];
  values: number[];
  currency: string;
  color: string;
  /** Average per bar, drawn as a thin line (null to leave it out). */
  average: number | null;
  selected: number | null;
  onSelect: (index: number | null) => void;
  height?: number;
};

/**
 * Simple bars drawn with plain views (no chart library: light and fast on
 * the Y11). Tap a bar to see its amount; tap it again to clear.
 */
export const BarChart = memo(function BarChart({ buckets, values, currency, color, average, selected, onSelect, height = 140 }: Props) {
  const t = useTheme();
  const max = Math.max(0, ...values);
  const scale = max > 0 ? height / max : 0;
  const gap = buckets.length > 20 ? 2 : buckets.length > 10 ? 4 : 8;
  const [width, setWidth] = useState(0);
  const n = buckets.length;
  const colWidth = n > 0 ? (width - gap * (n - 1)) / n : 0;
  // Bars rise one after another, left to right, over about half a second.
  const staggerMs = n > 0 ? Math.max(8, Math.round(300 / n)) : 0;

  // The line above the chart: the picked bar, or the biggest one.
  const top = selected ?? (max > 0 ? values.indexOf(max) : null);
  const caption =
    top === null
      ? 'Nothing here yet'
      : `${selected === null ? 'Highest: ' : ''}${buckets[top]!.longLabel} · ${formatMoney(values[top]!, currency)}`;

  return (
    <View style={styles.wrap}>
      <AppText variant="small" color={selected === null ? t.c.textMuted : t.c.text} numberOfLines={1} style={selected === null ? null : styles.bold}>
        {caption}
      </AppText>
      <View style={[styles.plot, { height, gap }]}>
        {average !== null && max > 0 ? (
          <Animated.View
            key={`avg-${Math.round(average)}`}
            entering={FadeIn.delay(450).duration(300)}
            pointerEvents="none"
            style={[styles.avg, { bottom: Math.min(height, average * scale), borderTopColor: t.c.textMuted }]}>
            <AppText variant="small" color={t.c.textMuted} style={[styles.avgLabel, { backgroundColor: t.c.surface }]}>
              avg
            </AppText>
          </Animated.View>
        ) : null}
        {buckets.map((b, i) => {
          const v = values[i] ?? 0;
          const on = selected === i;
          const faded = selected !== null && !on;
          return (
            <Pressable
              key={b.key}
              onPress={() => onSelect(on ? null : i)}
              accessibilityRole="button"
              accessibilityLabel={`${b.longLabel}: ${formatMoney(v, currency)}`}
              accessibilityState={{ selected: on }}
              style={[styles.col, { height }]}
            >
              <Bar
                height={v > 0 ? Math.max(3, v * scale) : 2}
                color={v > 0 ? (faded ? withAlpha(color, 0.3) : color) : t.c.border}
                delay={Math.min(i * staggerMs, 360)}
              />
            </Pressable>
          );
        })}
      </View>
      {/* Labels sit centred under their bar but may be wider than it ("15" under a thin day bar). */}
      <View style={styles.labels} onLayout={(e) => setWidth(e.nativeEvent.layout.width)} importantForAccessibility="no-hide-descendants">
        {width > 0
          ? buckets.map((b, i) =>
              b.label ? (
                <AppText
                  key={b.key}
                  variant="small"
                  color={t.c.textMuted}
                  numberOfLines={1}
                  style={[styles.label, { left: i * (colWidth + gap) + colWidth / 2 - LABEL_WIDTH / 2 }]}
                >
                  {b.label}
                </AppText>
              ) : null,
            )
          : null}
      </View>
    </View>
  );
});

/**
 * One bar. A new bar grows up from the baseline; when the numbers change, it
 * slides from its old height to the new one. Runs on the UI thread, so it
 * stays smooth on slow phones.
 */
const Bar = memo(function Bar({ height, color, delay }: { height: number; color: string; delay: number }) {
  const h = useSharedValue(0);
  useEffect(() => {
    h.value = withDelay(delay, withTiming(height, { duration: 520, easing: Easing.out(Easing.cubic) }));
  }, [h, height, delay]);
  const style = useAnimatedStyle(() => ({ height: h.value }));
  return <Animated.View style={[styles.bar, { backgroundColor: color }, style]} />;
});

const LABEL_WIDTH = 40;

const styles = StyleSheet.create({
  wrap: { gap: 10 },
  bold: { fontWeight: '700' },
  plot: { flexDirection: 'row', alignItems: 'flex-end' },
  col: { flex: 1, justifyContent: 'flex-end', alignItems: 'center' },
  bar: { alignSelf: 'stretch', borderTopLeftRadius: 4, borderTopRightRadius: 4 },
  avg: { position: 'absolute', left: 0, right: 0, borderTopWidth: StyleSheet.hairlineWidth * 2, zIndex: 1 },
  avgLabel: { position: 'absolute', right: 0, top: -9, fontSize: 11, lineHeight: 16, paddingHorizontal: 4 },
  labels: { height: 18 },
  label: { position: 'absolute', top: 0, width: LABEL_WIDTH, textAlign: 'center', fontSize: 11 },
});
