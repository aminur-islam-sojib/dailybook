import { type ComponentRef, memo, type ReactNode, useEffect, useRef } from 'react';
import { type GestureResponderEvent, Pressable, StyleSheet, View } from 'react-native';
import Animated, { Easing, type SharedValue, useAnimatedProps, useSharedValue, withTiming } from 'react-native-reanimated';
import Svg, { Circle } from 'react-native-svg';

import { sliceIndexAt } from '@/lib/donutHit';
import { useTheme } from '@/theme/ThemeProvider';

export type DonutSlice = { key: string | number; value: number; color: string };

type Props = {
  slices: DonutSlice[];
  size?: number;
  thickness?: number;
  /** Shown in the hole, e.g. the total. */
  children?: ReactNode;
  accessibilityLabel?: string;
  /** Tap a slice of the ring to get its key. */
  onPressSlice?: (key: DonutSlice['key']) => void;
};

const AnimatedCircle = Animated.createAnimatedComponent(Circle);

/**
 * Ring chart drawn with plain SVG circles: no chart library. When its numbers
 * change it sweeps round from 12 o'clock (on the UI thread, so it stays
 * smooth on slow phones).
 */
export const Donut = memo(function Donut({ slices, size = 232, thickness = 34, children, accessibilityLabel, onPressSlice }: Props) {
  const t = useTheme();
  const r = (size - thickness) / 2;
  const circumference = 2 * Math.PI * r;
  const total = slices.reduce((s, x) => s + x.value, 0);
  const gap = slices.length > 1 ? 3 : 0; // px of background between slices
  const center = size / 2;

  // Replay the sweep whenever the slices change (another month, a new entry).
  const signature = slices.map((s) => `${s.key}:${s.value}`).join('|');
  const progress = useSharedValue(0);
  useEffect(() => {
    progress.value = 0;
    progress.value = withTiming(1, { duration: 750, easing: Easing.out(Easing.cubic) });
  }, [progress, signature]);

  // The touch is measured against the whole chart on screen: locationX/Y would be
  // relative to whichever inner element was hit (and the ring's SVG is rotated).
  const box = useRef<ComponentRef<typeof View>>(null);
  const onPress = (e: GestureResponderEvent) => {
    const { pageX, pageY } = e.nativeEvent;
    box.current?.measure((_x, _y, _w, _h, left, top) => {
      const i = sliceIndexAt(slices.map((s) => s.value), pageX - left - center, pageY - top - center, r, thickness);
      if (i >= 0) onPressSlice?.(slices[i]!.key);
    });
  };

  let offset = 0;
  return (
    <Pressable
      ref={box}
      onPress={onPressSlice ? onPress : undefined}
      disabled={!onPressSlice}
      style={{ width: size, height: size }}
      accessible
      accessibilityLabel={accessibilityLabel}
    >
      {/* Rotated so the first slice starts at 12 o'clock. A View transform works the
          same on Android and web (SVG's own rotation prints a warning on web). */}
      <Svg width={size} height={size} style={styles.rotate}>
        {total === 0
          ? <Circle cx={center} cy={center} r={r} fill="none" stroke={t.c.surfaceSunken} strokeWidth={thickness} />
          : slices.map((s) => {
              const length = (s.value / total) * circumference;
              const el = (
                <Slice
                  key={s.key}
                  center={center}
                  r={r}
                  color={s.color}
                  thickness={thickness}
                  start={offset}
                  dash={Math.max(length - gap, 0.5)}
                  circumference={circumference}
                  progress={progress}
                />
              );
              offset += length;
              return el;
            })}
      </Svg>
      <View pointerEvents="none" style={[StyleSheet.absoluteFill, styles.hole, { padding: thickness + 8 }]}>
        {children}
      </View>
    </Pressable>
  );
});

/** One slice: its start and length both grow with progress, so the ring fills clockwise. */
function Slice(props: {
  center: number;
  r: number;
  color: string;
  thickness: number;
  start: number;
  dash: number;
  circumference: number;
  progress: SharedValue<number>;
}) {
  const { center, r, color, thickness, start, dash, circumference, progress } = props;
  const animatedProps = useAnimatedProps(() => ({
    strokeDasharray: [Math.max(dash * progress.value, 0.01), circumference],
    strokeDashoffset: -start * progress.value,
  }));
  return (
    <AnimatedCircle
      cx={center}
      cy={center}
      r={r}
      fill="none"
      stroke={color}
      strokeWidth={thickness}
      animatedProps={animatedProps}
    />
  );
}

const styles = StyleSheet.create({
  rotate: { transform: [{ rotate: '-90deg' }] },
  hole: { alignItems: 'center', justifyContent: 'center' },
});
