import { router } from 'expo-router';
import { useState } from 'react';
import { AccessibilityInfo, KeyboardAvoidingView, Pressable, ScrollView, StyleSheet, TextInput, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { AppText } from '@/components/AppText';
import { Icon, safeIconName } from '@/components/Icon';
import { IconButton } from '@/components/IconButton';
import { CurrencySign } from '@/components/Money';
import { showSnackbar } from '@/components/Snackbar';
import { ACCOUNT_PRESETS, AccountError, listActiveAccounts, type SetupItem, setUpAccounts, undoSetUp } from '@/db/accounts';
import { accountBalance } from '@/db/queries';
import { getCurrency } from '@/lib/currency';
import { today } from '@/lib/date';
import { normalizeAmountText } from '@/lib/keypad';
import { formatMoney, parseAmount } from '@/lib/money';
import { setSetting, useSetting } from '@/storage/settings';
import { useTheme } from '@/theme/ThemeProvider';

type Line = {
  key: string;
  accountId?: number;
  name: string;
  icon: string;
  color: string;
  preset?: (typeof ACCOUNT_PRESETS)[number];
};

/** One screen to say where money is kept and how much is in each place right now. */
export default function AccountsSetupScreen() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  const [mainCurrency] = useSetting('mainCurrency');
  const currency = mainCurrency;
  const { decimals } = getCurrency(currency);

  // Existing accounts first (usually just Cash), then the presets not yet made.
  const [lines] = useState<Line[]>(() => {
    const existing = listActiveAccounts();
    const taken = new Set(existing.map((a) => a.name.trim().toLowerCase()));
    return [
      ...existing.map((a) => ({ key: `a${a.id}`, accountId: a.id, name: a.name, icon: a.icon, color: a.color })),
      ...ACCOUNT_PRESETS.filter((p) => !taken.has(p.name.toLowerCase())).map((p) => ({
        key: p.name,
        name: p.name,
        icon: p.icon,
        color: p.color,
        preset: p,
      })),
    ];
  });
  const [now] = useState(
    () => new Map(lines.filter((l) => l.accountId).map((l) => [l.key, accountBalance(l.accountId!, currency, today())])),
  );
  const [ticked, setTicked] = useState<Set<string>>(() => new Set(lines.filter((l) => l.accountId).map((l) => l.key)));
  const [amounts, setAmounts] = useState<Record<string, string>>({});
  const [error, setError] = useState<string | null>(null);

  function fail(message: string) {
    setError(message);
    AccessibilityInfo.announceForAccessibility(message);
  }

  function toggle(l: Line) {
    if (l.accountId) return; // existing accounts stay
    setTicked((prev) => {
      const next = new Set(prev);
      if (next.has(l.key)) next.delete(l.key);
      else next.add(l.key);
      return next;
    });
    setError(null);
  }

  function save() {
    const items: SetupItem[] = [];
    for (const l of lines) {
      if (!ticked.has(l.key)) continue;
      const text = amounts[l.key]?.trim() ?? '';
      const balance = text === '' ? null : parseAmount(text, currency);
      if (text !== '' && balance === null) return fail(`The amount for ${l.name} isn’t a valid number.`);
      items.push(l.accountId ? { accountId: l.accountId, balance } : { input: l.preset, balance });
    }
    if (!items.some((i) => i.input) && !items.some((i) => i.balance !== null)) return fail('Tick an account or type an amount.');
    try {
      const result = setUpAccounts(items, currency, today());
      setSetting('accountsSetupDismissed', true);
      const added = result.accountIds.length;
      showSnackbar(added > 0 ? `${added} account${added === 1 ? '' : 's'} added` : 'Balances saved', {
        label: 'Undo',
        onPress: () => undoSetUp(result),
      });
      router.back();
    } catch (e) {
      fail(e instanceof AccountError ? e.message : "Couldn't save it.");
    }
  }

  const signSize = t.type('label').fontSize ?? 15;

  return (
    <KeyboardAvoidingView
      behavior="padding"
      keyboardVerticalOffset={-insets.bottom}
      style={[styles.root, { backgroundColor: t.c.bg }]}
    >
      <View style={[styles.header, { paddingTop: insets.top + 12, paddingHorizontal: 20, paddingBottom: 8 }]}>
        <IconButton icon="arrow-left" label="Back" onPress={() => router.back()} />
        <AppText variant="heading" accessibilityRole="header">
          Set up your accounts
        </AppText>
      </View>
      <ScrollView
        style={styles.root}
        keyboardShouldPersistTaps="handled"
        contentContainerStyle={[styles.content, { paddingTop: 4, paddingBottom: 24 }]}
      >
        <AppText variant="small" color={t.c.textMuted}>
          Tick where you keep money and type what each holds right now. These amounts start each account’s balance; they aren’t
          income. Leave one empty to start it at its current amount.
        </AppText>

        <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
          {lines.map((l, i) => {
            const on = ticked.has(l.key);
            const current = now.get(l.key);
            return (
              <View
                key={l.key}
                style={[styles.row, i > 0 && { borderTopWidth: StyleSheet.hairlineWidth, borderTopColor: t.c.border }]}
              >
                <Pressable
                  onPress={() => toggle(l)}
                  disabled={!!l.accountId}
                  accessibilityRole="checkbox"
                  accessibilityState={{ checked: on, disabled: !!l.accountId }}
                  accessibilityLabel={l.name}
                  style={styles.pick}
                >
                  <Icon
                    name={on ? 'check-circle' : 'radiobox-blank'}
                    size={24}
                    color={on ? (l.accountId ? t.c.textFaint : t.c.primary) : t.c.textFaint}
                  />
                  <View style={[styles.badge, { backgroundColor: l.color + '22', borderRadius: t.radius.full }]}>
                    <Icon name={safeIconName(l.icon)} size={20} color={l.color} />
                  </View>
                  <View style={styles.grow}>
                    <AppText variant="label" numberOfLines={1} style={styles.bold}>
                      {l.name}
                    </AppText>
                    {current !== undefined ? (
                      <AppText variant="small" color={t.c.textMuted} numberOfLines={1}>
                        Now {formatMoney(current, currency)}
                      </AppText>
                    ) : null}
                  </View>
                </Pressable>
                {on ? (
                  <View style={[styles.amountBox, { backgroundColor: t.c.bg, borderRadius: t.radius.tile }]}>
                    <AppText variant="label" color={t.c.textMuted}>
                      <CurrencySign currency={currency} fontSize={signSize} />
                    </AppText>
                    <TextInput
                      value={amounts[l.key] ?? ''}
                      onChangeText={(v) => {
                        setAmounts((p) => ({ ...p, [l.key]: normalizeAmountText(v, decimals) }));
                        setError(null);
                      }}
                      keyboardType="decimal-pad"
                      inputMode="decimal"
                      placeholder={current !== undefined ? (current / 10 ** decimals).toFixed(0) : '0'}
                      placeholderTextColor={t.c.textFaint}
                      accessibilityLabel={`What ${l.name} holds now`}
                      style={[styles.amountInput, t.type('label'), { color: t.c.text }]}
                    />
                  </View>
                ) : null}
              </View>
            );
          })}
        </View>

        <Pressable onPress={() => router.push('/account-edit')} accessibilityRole="button" style={styles.other}>
          <Icon name="plus" size={20} color={t.c.primary} />
          <AppText variant="label" color={t.c.primary} style={styles.bold}>
            Another account (e.g. your bank’s name)
          </AppText>
        </Pressable>
      </ScrollView>

      <View style={[styles.bottom, { paddingBottom: insets.bottom + 16, backgroundColor: t.c.bg, borderTopColor: t.c.border }]}>
        {error ? (
          <AppText variant="label" color={t.c.expense}>
            {error}
          </AppText>
        ) : null}
        <Pressable
          onPress={save}
          accessibilityRole="button"
          style={[styles.save, { backgroundColor: t.c.ink, borderRadius: t.radius.pill }]}
        >
          <AppText variant="heading" color={t.c.onInk}>
            Save
          </AppText>
        </Pressable>
      </View>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: { paddingHorizontal: 20, gap: 14 },
  header: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  grow: { flex: 1 },
  bold: { fontWeight: '700' },
  card: { overflow: 'hidden' },
  row: { flexDirection: 'row', alignItems: 'center', gap: 8, paddingHorizontal: 14, minHeight: 64, paddingVertical: 8 },
  pick: { flex: 1, flexDirection: 'row', alignItems: 'center', gap: 10, minHeight: 48 },
  badge: { width: 36, height: 36, alignItems: 'center', justifyContent: 'center' },
  amountBox: { flexDirection: 'row', alignItems: 'center', gap: 4, paddingHorizontal: 10, height: 44, width: 118 },
  amountInput: { flex: 1, minWidth: 0, padding: 0, outlineWidth: 0, textAlign: 'right' },
  other: { flexDirection: 'row', alignItems: 'center', gap: 8, paddingVertical: 10 },
  bottom: { paddingHorizontal: 20, paddingTop: 10, gap: 8, borderTopWidth: StyleSheet.hairlineWidth },
  save: { height: 56, alignItems: 'center', justifyContent: 'center' },
});
