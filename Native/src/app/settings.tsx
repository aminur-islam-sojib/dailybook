import Constants from 'expo-constants';
import { type Href, router } from 'expo-router';
import { type ReactNode, useCallback, useState } from 'react';
import { Pressable, ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { Icon, type IconName } from '@/components/Icon';
import { AppText } from '@/components/AppText';
import { CategoryIcon } from '@/components/CategoryIcon';
import { IconButton } from '@/components/IconButton';
import { CurrencySign, Money } from '@/components/Money';
import { readLastBackup } from '@/db/backup';
import { sqlite } from '@/db/client';
import { expoExecutor } from '@/db/executor';
import { useLiveQuery } from '@/db/live';
import { TEXT_SCALES } from '@/lib/backup';
import { currencies, getCurrency } from '@/lib/currency';
import { formatMoment } from '@/lib/date';
import { type ThemeMode, useSetting } from '@/storage/settings';
import { useTheme } from '@/theme/ThemeProvider';

const THEMES: { mode: ThemeMode; label: string; icon: IconName }[] = [
  { mode: 'system', label: 'System', icon: 'cellphone' },
  { mode: 'light', label: 'Light', icon: 'white-balance-sunny' },
  { mode: 'dark', label: 'Dark', icon: 'weather-night' },
];

const SIZE_NAMES: Record<number, string> = { 0.9: 'Small', 1: 'Normal', 1.15: 'Large', 1.3: 'Largest' };

const executor = expoExecutor(sqlite);

export default function Settings() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  return (
    <View style={[styles.root, { backgroundColor: t.c.bg }]}>
      <View style={[styles.header, { paddingTop: insets.top + 12, paddingHorizontal: 20, paddingBottom: 8 }]}>
        <IconButton icon="arrow-left" label="Back" onPress={() => router.back()} />
        <AppText variant="heading" accessibilityRole="header">
          Settings
        </AppText>
      </View>
      <ScrollView contentContainerStyle={[styles.content, { paddingTop: 4, paddingBottom: insets.bottom + 32 }]}>
        <Section title="Appearance">
          <ThemePicker />
          <Divider />
          <TextSizePicker />
        </Section>

        <Section title="Money">
          <CurrencyPicker />
        </Section>

        <Section title="Your data">
          <BackupRow />
          <Divider />
          <LinkRow icon="tray-arrow-down" title="Import CoinPie backup" detail="Bring in data from CoinPie" href="/import" />
        </Section>

        <View style={styles.about}>
          <AppText variant="small" color={t.c.textMuted}>
            DayBook {Constants.expoConfig?.version ?? ''}
          </AppText>
          <AppText variant="small" color={t.c.textFaint} style={{ textAlign: 'center' }}>
            Your data stays on this phone. Nothing is sent anywhere.
          </AppText>
        </View>
      </ScrollView>
    </View>
  );
}

function ThemePicker() {
  const t = useTheme();
  const [mode, setMode] = useSetting('themeMode');
  return (
    <View style={styles.block}>
      <AppText variant="label" style={styles.bold}>
        Theme
      </AppText>
      <View style={[styles.segments, { backgroundColor: t.c.surfaceSunken, borderRadius: t.radius.full }]} accessibilityRole="radiogroup">
        {THEMES.map((o) => {
          const on = o.mode === mode;
          return (
            <Pressable
              key={o.mode}
              onPress={() => setMode(o.mode)}
              accessibilityRole="radio"
              accessibilityState={{ checked: on }}
              accessibilityLabel={`${o.label} theme`}
              style={[styles.segment, { borderRadius: t.radius.full, backgroundColor: on ? t.c.ink : 'transparent' }]}
            >
              <Icon name={o.icon} size={18} color={on ? t.c.onInk : t.c.textMuted} />
              <AppText variant="label" color={on ? t.c.onInk : t.c.text}>
                {o.label}
              </AppText>
            </Pressable>
          );
        })}
      </View>
      {mode === 'system' ? (
        <AppText variant="small" color={t.c.textMuted}>
          Follows your phone: {t.dark ? 'dark' : 'light'} right now.
        </AppText>
      ) : null}
    </View>
  );
}

function TextSizePicker() {
  const t = useTheme();
  const [scale, setScale] = useSetting('textScale');
  const [currency] = useSetting('mainCurrency');
  return (
    <View style={styles.block}>
      <View style={styles.rowBetween}>
        <AppText variant="label" style={styles.bold}>
          Text size
        </AppText>
        <AppText variant="small" color={t.c.textMuted}>
          {SIZE_NAMES[scale] ?? `${scale}×`}
        </AppText>
      </View>
      <View style={styles.sizes} accessibilityRole="radiogroup">
        {TEXT_SCALES.map((s) => {
          const on = s === scale;
          return (
            <Pressable
              key={s}
              onPress={() => setScale(s)}
              accessibilityRole="radio"
              accessibilityState={{ checked: on }}
              accessibilityLabel={`${SIZE_NAMES[s]} text`}
              style={[
                styles.size,
                {
                  borderRadius: t.radius.tile,
                  backgroundColor: on ? t.c.ink : t.c.surfaceSunken,
                },
              ]}
            >
              {/* Fixed sizes: the buttons show the choice, not the current setting. */}
              <AppText color={on ? t.c.onInk : t.c.text} style={{ fontSize: Math.round(18 * s), lineHeight: Math.round(24 * s), fontWeight: '700' }} allowFontScaling={false}>
                A
              </AppText>
            </Pressable>
          );
        })}
      </View>
      {/* Preview: a list row drawn with the real text styles. */}
      <View style={[styles.preview, { backgroundColor: t.c.bg, borderRadius: t.radius.tile }]} accessibilityLabel="Text size preview">
        <CategoryIcon icon="silverware-fork-knife" isEmoji={false} color="#FF5A1F" size={40} />
        <View style={{ flex: 1 }}>
          <AppText variant="body" numberOfLines={1}>
            Food
          </AppText>
          <AppText variant="small" color={t.c.textMuted} numberOfLines={1}>
            Lunch with Rony
          </AppText>
        </View>
        <Money minor={12000} currency={currency} variant="label" />
      </View>
    </View>
  );
}

function CurrencyPicker() {
  const t = useTheme();
  const [main, setMain] = useSetting('mainCurrency');
  const [open, setOpen] = useState(false);
  const cur = getCurrency(main);
  return (
    <View>
      <Pressable
        onPress={() => setOpen((o) => !o)}
        accessibilityRole="button"
        accessibilityState={{ expanded: open }}
        accessibilityHint="Shows all currencies"
        android_ripple={{ color: t.c.border }}
        style={styles.linkRow}
      >
        <View style={[styles.symbol, { backgroundColor: t.c.surfaceSunken, borderRadius: t.radius.tile }]}>
          <AppText variant="label" style={styles.bold} numberOfLines={1} adjustsFontSizeToFit>
            <CurrencySign currency={cur.code} fontSize={t.type('heading').fontSize ?? 18} />
          </AppText>
        </View>
        <View style={{ flex: 1, gap: 2 }}>
          <AppText variant="label" style={styles.bold}>
            Main currency
          </AppText>
          <AppText variant="small" color={t.c.textMuted}>
            {cur.code} · {cur.name}
          </AppText>
        </View>
        <Icon name={open ? 'chevron-up' : 'chevron-down'} size={22} color={t.c.textFaint} />
      </Pressable>
      {open ? (
        <View style={styles.currencyList}>
          <AppText variant="small" color={t.c.textMuted} style={{ paddingHorizontal: 18, paddingBottom: 6 }}>
            New entries start in this currency, and Home shows it first. Amounts you already saved keep their own currency.
          </AppText>
          {currencies.map((c) => {
            const on = c.code === main;
            return (
              <Pressable
                key={c.code}
                onPress={() => {
                  setMain(c.code);
                  setOpen(false);
                }}
                accessibilityRole="radio"
                accessibilityState={{ checked: on }}
                accessibilityLabel={`${c.name}, ${c.code}`}
                android_ripple={{ color: t.c.border }}
                style={styles.currencyRow}
              >
                <AppText variant="label" style={[styles.bold, { width: 44 }]} numberOfLines={1}>
                  <CurrencySign currency={c.code} fontSize={t.type('label').fontSize ?? 15} />
                </AppText>
                <AppText variant="label" style={{ flex: 1 }} numberOfLines={1}>
                  {c.name}
                </AppText>
                <AppText variant="small" color={t.c.textMuted}>
                  {c.code}
                </AppText>
                <Icon name={on ? 'radiobox-marked' : 'radiobox-blank'} size={20} color={on ? t.c.primary : t.c.textFaint} />
              </Pressable>
            );
          })}
        </View>
      ) : null}
    </View>
  );
}

function BackupRow() {
  // Old after 30 days. Worked out when the data loads, not on every render.
  const load = useCallback(() => {
    const last = readLastBackup(executor);
    return last ? { ...last, old: Date.now() - last.at > 30 * 86_400_000 } : null;
  }, []);
  const last = useLiveQuery(['meta'], load);
  return (
    <LinkRow
      icon="cloud-upload-outline"
      title="Back up & restore"
      detail={last ? `Last backup: ${formatMoment(last.at)}` : 'Not backed up yet'}
      warn={!last || last.old}
      href="/backup"
    />
  );
}

function LinkRow({ icon, title, detail, href, warn }: { icon: IconName; title: string; detail: string; href: Href; warn?: boolean }) {
  const t = useTheme();
  return (
    <Pressable onPress={() => router.push(href)} accessibilityRole="button" android_ripple={{ color: t.c.border }} style={styles.linkRow}>
      <View style={[styles.symbol, { backgroundColor: t.c.surfaceSunken, borderRadius: t.radius.tile }]}>
        <Icon name={icon} size={22} color={t.c.text} />
      </View>
      <View style={{ flex: 1, gap: 2 }}>
        <AppText variant="label" style={styles.bold}>
          {title}
        </AppText>
        <AppText variant="small" color={warn ? t.c.expense : t.c.textMuted}>
          {detail}
        </AppText>
      </View>
      <Icon name="chevron-right" size={22} color={t.c.textFaint} />
    </Pressable>
  );
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  const t = useTheme();
  return (
    <View style={{ gap: 8 }}>
      <AppText variant="small" color={t.c.textMuted} style={styles.sectionTitle} accessibilityRole="header">
        {title.toUpperCase()}
      </AppText>
      <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>{children}</View>
    </View>
  );
}

function Divider() {
  const t = useTheme();
  return <View style={{ height: StyleSheet.hairlineWidth, backgroundColor: t.c.border, marginHorizontal: 18 }} />;
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: { paddingHorizontal: 20, gap: 20 },
  header: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  sectionTitle: { letterSpacing: 0.8, paddingHorizontal: 4 },
  card: { overflow: 'hidden', paddingVertical: 4 },
  block: { padding: 18, gap: 12 },
  bold: { fontWeight: '700' },
  rowBetween: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  segments: { flexDirection: 'row', padding: 4, gap: 4 },
  segment: { flex: 1, minHeight: 44, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 6 },
  sizes: { flexDirection: 'row', gap: 8 },
  size: { flex: 1, height: 52, alignItems: 'center', justifyContent: 'center' },
  preview: { flexDirection: 'row', alignItems: 'center', gap: 12, padding: 12 },
  linkRow: { flexDirection: 'row', alignItems: 'center', gap: 14, paddingHorizontal: 18, minHeight: 68, paddingVertical: 10 },
  symbol: { width: 40, height: 40, alignItems: 'center', justifyContent: 'center', paddingHorizontal: 4 },
  currencyList: { paddingBottom: 8 },
  currencyRow: { flexDirection: 'row', alignItems: 'center', gap: 10, paddingHorizontal: 18, minHeight: 48 },
  about: { alignItems: 'center', gap: 4, paddingTop: 4 },
});
