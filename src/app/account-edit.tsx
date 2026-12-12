import { router, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { AccessibilityInfo, KeyboardAvoidingView, Pressable, ScrollView, StyleSheet, TextInput, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { AppText } from '@/components/AppText';
import { Icon, safeIconName } from '@/components/Icon';
import { IconButton } from '@/components/IconButton';
import { showSnackbar } from '@/components/Snackbar';
import {
  AccountError,
  archiveAccount,
  createAccount,
  deleteAccount,
  findAccount,
  recordCountFor,
  restoreAccount,
  undeleteAccount,
  updateAccount,
} from '@/db/accounts';
import { accountBalance } from '@/db/queries';
import { type Account, type AccountKind, CASH_ACCOUNT_ID } from '@/db/schema';
import { ACCOUNT_ICONS, KIND_LABEL, KINDS } from '@/lib/accountKinds';
import { readableOn } from '@/lib/color';
import { today } from '@/lib/date';
import { formatMoney } from '@/lib/money';
import { useSetting } from '@/storage/settings';
import { categoryColorNames, categoryColors } from '@/theme/tokens';
import { useTheme } from '@/theme/ThemeProvider';

const NAME_MAX = 40;

function initial(id?: string) {
  const existing: Account | undefined = id ? findAccount(Number(id)) : undefined;
  if (existing) return { existing, name: existing.name, kind: existing.kind, icon: existing.icon, color: existing.color };
  return { existing: undefined, name: '', kind: 'MOBILE' as AccountKind, icon: 'cellphone', color: '#2F80ED' };
}

/** New account, or change one's name, kind, icon and colour; archive or delete it. */
export default function AccountEditScreen() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  const params = useLocalSearchParams<{ id?: string }>();
  const [mainCurrency] = useSetting('mainCurrency');
  const [init] = useState(() => initial(params.id));
  const { existing } = init;
  const notFound = params.id !== undefined && !existing;
  const [usedBy] = useState(() => (existing ? recordCountFor(existing.id) : 0));
  const [holds] = useState(() => (existing ? accountBalance(existing.id, mainCurrency, today()) : 0));

  const [name, setName] = useState(init.name);
  const [kind, setKind] = useState<AccountKind>(init.kind);
  const [icon, setIcon] = useState(init.icon);
  const [color, setColor] = useState(init.color);
  const [iconPicked, setIconPicked] = useState(!!existing);
  const [error, setError] = useState<string | null>(null);

  const colors = (categoryColors as readonly string[]).some((c) => c.toLowerCase() === init.color.toLowerCase())
    ? [...categoryColors]
    : [init.color, ...categoryColors];
  const icons: string[] = ACCOUNT_ICONS.includes(init.icon as (typeof ACCOUNT_ICONS)[number])
    ? [...ACCOUNT_ICONS]
    : [init.icon, ...ACCOUNT_ICONS];
  const isCash = existing?.id === CASH_ACCOUNT_ID;
  const archived = existing?.archivedAt != null;

  function fail(message: string) {
    setError(message);
    AccessibilityInfo.announceForAccessibility(message);
  }

  function save() {
    const input = { name, kind, icon, color };
    try {
      if (existing) updateAccount(existing.id, input);
      else createAccount(input);
      showSnackbar(existing ? 'Account saved' : `${name.trim()} added`);
      router.back();
    } catch (e) {
      fail(e instanceof AccountError ? e.message : "Couldn't save the account.");
    }
  }

  function archiveOrDelete() {
    if (!existing) return;
    try {
      if (usedBy > 0) {
        archiveAccount(existing.id);
        showSnackbar(`${existing.name} archived`, {
          label: 'Undo',
          onPress: () => {
            try {
              restoreAccount(existing.id);
            } catch {
              showSnackbar(`Couldn't undo: "${existing.name}" is in use again.`);
            }
          },
        });
      } else {
        const removed = deleteAccount(existing.id);
        if (removed) showSnackbar(`${existing.name} deleted`, { label: 'Undo', onPress: () => undeleteAccount(removed) });
        // This screen opens from the account's page, which can't show a deleted account: close both.
        router.dismiss(2);
        return;
      }
      router.back();
    } catch (e) {
      fail(e instanceof AccountError ? e.message : "Couldn't do that.");
    }
  }

  function restore() {
    if (!existing) return;
    try {
      updateAccount(existing.id, { name, kind, icon, color });
      restoreAccount(existing.id);
      showSnackbar(`${name.trim()} is back`);
      router.back();
    } catch (e) {
      fail(e instanceof AccountError ? `${e.message} Change the name above, then tap Restore.` : "Couldn't restore it.");
    }
  }

  if (notFound) {
    return (
      <View style={[styles.root, styles.center, { backgroundColor: t.c.bg }]}>
        <AppText variant="heading">This account no longer exists</AppText>
        <Pressable
          onPress={() => router.back()}
          accessibilityRole="button"
          style={[styles.save, styles.full, { backgroundColor: t.c.ink, borderRadius: t.radius.pill }]}
        >
          <AppText variant="heading" color={t.c.onInk}>
            Go back
          </AppText>
        </Pressable>
      </View>
    );
  }

  return (
    <KeyboardAvoidingView
      behavior="padding"
      keyboardVerticalOffset={-insets.bottom}
      style={[styles.root, { backgroundColor: t.c.bg }]}
    >
      <View style={[styles.header, { paddingTop: insets.top + 12, paddingHorizontal: 20, paddingBottom: 8 }]}>
        <IconButton icon="arrow-left" label="Back" onPress={() => router.back()} />
        <AppText variant="heading" accessibilityRole="header">
          {existing ? 'Edit account' : 'New account'}
        </AppText>
      </View>
      <ScrollView
        style={styles.root}
        keyboardShouldPersistTaps="handled"
        contentContainerStyle={[styles.content, { paddingTop: 4, paddingBottom: 24 }]}
      >
        <View style={[styles.preview, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
          <View style={[styles.bigBadge, { backgroundColor: color + '22', borderRadius: t.radius.full }]}>
            <Icon name={safeIconName(icon)} size={30} color={color} />
          </View>
          <View style={styles.grow}>
            <AppText variant="heading" numberOfLines={1} color={name.trim() ? t.c.text : t.c.textFaint}>
              {name.trim() || 'Account name'}
            </AppText>
            <AppText variant="small" color={t.c.textMuted}>
              {KIND_LABEL[kind]}
              {existing ? ` · ${usedBy === 1 ? '1 record' : `${usedBy} records`}` : ''}
              {archived ? ' · archived' : ''}
            </AppText>
          </View>
        </View>

        <View style={styles.section}>
          <AppText variant="label" color={t.c.textMuted}>
            Name
          </AppText>
          <TextInput
            value={name}
            onChangeText={(v) => {
              setName(v);
              setError(null);
            }}
            autoFocus={!existing}
            maxLength={Math.max(NAME_MAX, init.name.length)}
            placeholder="e.g. bKash, Nagad, DBBL"
            placeholderTextColor={t.c.textFaint}
            returnKeyType="done"
            accessibilityLabel="Account name"
            style={[styles.input, t.type('body'), { color: t.c.text, backgroundColor: t.c.surface, borderRadius: t.radius.tile }]}
          />
        </View>

        <View style={styles.section}>
          <AppText variant="label" color={t.c.textMuted}>
            Kind
          </AppText>
          <View style={styles.chips} accessibilityRole="radiogroup" accessibilityLabel="Kind">
            {KINDS.map((k) => {
              const on = k.kind === kind;
              return (
                <Pressable
                  key={k.kind}
                  onPress={() => {
                    setKind(k.kind);
                    if (!iconPicked) setIcon(k.icon);
                  }}
                  accessibilityRole="radio"
                  accessibilityState={{ checked: on }}
                  accessibilityLabel={k.label}
                  style={[styles.chip, { borderRadius: t.radius.full, backgroundColor: on ? t.c.ink : t.c.surface }]}
                >
                  <Icon name={safeIconName(k.icon)} size={18} color={on ? t.c.onInk : t.c.text} />
                  <AppText variant="label" color={on ? t.c.onInk : t.c.text}>
                    {k.label}
                  </AppText>
                </Pressable>
              );
            })}
          </View>
        </View>

        <View style={styles.section}>
          <AppText variant="label" color={t.c.textMuted}>
            Icon
          </AppText>
          <View style={styles.chips} accessibilityRole="radiogroup" accessibilityLabel="Icon">
            {icons.map((i) => {
              const on = i === icon;
              return (
                <Pressable
                  key={i}
                  onPress={() => {
                    setIcon(i);
                    setIconPicked(true);
                  }}
                  accessibilityRole="radio"
                  accessibilityState={{ checked: on }}
                  accessibilityLabel={i.replace(/-/g, ' ')}
                  style={[
                    styles.iconCell,
                    {
                      borderRadius: t.radius.tile,
                      backgroundColor: on ? color : t.c.surface,
                      borderColor: on ? t.c.text : 'transparent',
                    },
                  ]}
                >
                  <Icon name={safeIconName(i)} size={24} color={on ? readableOn(color) : t.c.text} />
                </Pressable>
              );
            })}
          </View>
        </View>

        <View style={styles.section}>
          <AppText variant="label" color={t.c.textMuted}>
            Colour
          </AppText>
          <View style={styles.chips} accessibilityRole="radiogroup" accessibilityLabel="Colour">
            {colors.map((c) => {
              const on = c.toLowerCase() === color.toLowerCase();
              return (
                <Pressable
                  key={c}
                  onPress={() => setColor(c)}
                  accessibilityRole="radio"
                  accessibilityState={{ checked: on }}
                  accessibilityLabel={categoryColorNames[c as keyof typeof categoryColorNames] ?? 'Current colour'}
                  style={[styles.swatchRing, { borderColor: on ? t.c.text : 'transparent' }]}
                >
                  <View style={[styles.swatch, { backgroundColor: c, borderColor: t.c.textFaint }]}>
                    {on ? <Icon name="check" size={18} color={readableOn(c)} /> : null}
                  </View>
                </Pressable>
              );
            })}
          </View>
        </View>

        {existing && !isCash ? (
          <View style={[styles.danger, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
            {archived ? (
              <>
                <AppText variant="small" color={t.c.textMuted}>
                  Archived: hidden from the Add sheet. Its records still show it.
                </AppText>
                <Pressable
                  onPress={restore}
                  accessibilityRole="button"
                  style={[styles.dangerBtn, { borderColor: t.c.border, borderRadius: t.radius.pill }]}
                >
                  <Icon name="archive-arrow-up-outline" size={20} color={t.c.text} />
                  <AppText variant="label" style={styles.bold}>
                    Restore account
                  </AppText>
                </Pressable>
              </>
            ) : (
              <>
                <AppText variant="small" color={t.c.textMuted}>
                  {usedBy > 0
                    ? `Archiving hides it from the Add sheet; its ${usedBy === 1 ? 'record keeps' : 'records keep'} it.` +
                      (holds !== 0
                        ? ` It still holds ${formatMoney(holds, mainCurrency)}, which keeps counting in your balance: move it to another account, or Set balance to 0, first.`
                        : '')
                    : 'Not used by any record, so it can be deleted.'}
                </AppText>
                <Pressable
                  onPress={archiveOrDelete}
                  accessibilityRole="button"
                  style={[styles.dangerBtn, { borderColor: t.c.border, borderRadius: t.radius.pill }]}
                >
                  <Icon name={usedBy > 0 ? 'archive-outline' : 'trash-can-outline'} size={20} color={t.c.expense} />
                  <AppText variant="label" color={t.c.expense} style={styles.bold}>
                    {usedBy > 0 ? 'Archive account' : 'Delete account'}
                  </AppText>
                </Pressable>
              </>
            )}
          </View>
        ) : null}
        {isCash ? (
          <AppText variant="small" color={t.c.textMuted}>
            Cash is always there: you can rename it, but not remove it.
          </AppText>
        ) : null}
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
            {existing ? 'Save changes' : 'Add account'}
          </AppText>
        </Pressable>
      </View>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  center: { alignItems: 'center', justifyContent: 'center', gap: 16, padding: 20 },
  full: { alignSelf: 'stretch' },
  content: { paddingHorizontal: 20, gap: 18 },
  header: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  grow: { flex: 1 },
  bold: { fontWeight: '700' },
  preview: { flexDirection: 'row', alignItems: 'center', gap: 14, padding: 16 },
  bigBadge: { width: 56, height: 56, alignItems: 'center', justifyContent: 'center' },
  section: { gap: 8 },
  input: { height: 52, paddingHorizontal: 16 },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  chip: { flexDirection: 'row', alignItems: 'center', gap: 6, paddingHorizontal: 14, height: 40 },
  iconCell: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center', borderWidth: 2 },
  swatchRing: { width: 46, height: 46, borderRadius: 23, borderWidth: 2, alignItems: 'center', justifyContent: 'center' },
  swatch: {
    width: 36,
    height: 36,
    borderRadius: 18,
    borderWidth: StyleSheet.hairlineWidth,
    alignItems: 'center',
    justifyContent: 'center',
  },
  danger: { padding: 16, gap: 12 },
  dangerBtn: { flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 8, height: 48, borderWidth: 1 },
  bottom: { paddingHorizontal: 20, paddingTop: 10, gap: 8, borderTopWidth: StyleSheet.hairlineWidth },
  save: { height: 56, alignItems: 'center', justifyContent: 'center' },
});
