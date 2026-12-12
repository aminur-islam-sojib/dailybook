import { router } from 'expo-router';
import { useCallback, useState } from 'react';
import { Pressable, ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { AppText } from '@/components/AppText';
import { Icon, safeIconName } from '@/components/Icon';
import { IconButton } from '@/components/IconButton';
import { Money } from '@/components/Money';
import { showSnackbar } from '@/components/Snackbar';
import { AccountError, listAccounts, type ManagedAccount, moveAccount, restoreAccount } from '@/db/accounts';
import { type TableName, useLiveQuery } from '@/db/live';
import { accountBalances } from '@/db/queries';
import { KIND_LABEL } from '@/lib/accountKinds';
import { today } from '@/lib/date';
import { useSetting } from '@/storage/settings';
import { useTheme } from '@/theme/ThemeProvider';

const TABLES: TableName[] = ['accounts', 'entries', 'categories', 'loan_entries', 'transfers', 'adjustments'];
const recordsLabel = (n: number) => (n === 0 ? 'Not used yet' : n === 1 ? '1 record' : `${n} records`);

/** Menu → Accounts: the places money sits. Add, reorder, archive. */
export default function AccountsScreen() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  const [mainCurrency] = useSetting('mainCurrency');
  const [reordering, setReordering] = useState(false);
  const [showArchived, setShowArchived] = useState(false);

  const load = useCallback(() => {
    const balances = new Map(accountBalances(mainCurrency, today()).map((b) => [b.id, b.balance]));
    return { ...listAccounts(), balances };
  }, [mainCurrency]);
  const { active, archived, balances } = useLiveQuery(TABLES, load);

  function restore(a: ManagedAccount) {
    try {
      restoreAccount(a.id);
      showSnackbar(`${a.name} is back`);
    } catch (e) {
      showSnackbar(e instanceof AccountError ? e.message : "Couldn't restore it.");
    }
  }

  const open = (a: ManagedAccount) =>
    router.push({ pathname: '/account/[id]', params: { id: String(a.id), currency: mainCurrency } });

  const balanceOf = (a: ManagedAccount) => {
    const b = balances.get(a.id) ?? 0;
    return <Money minor={b} currency={mainCurrency} variant="label" style={styles.bold} color={b < 0 ? t.c.expense : t.c.text} />;
  };

  return (
    <View style={[styles.root, { backgroundColor: t.c.bg }]}>
      <View style={[styles.header, { paddingTop: insets.top + 12, paddingHorizontal: 20, paddingBottom: 8 }]}>
        <IconButton icon="arrow-left" label="Back" onPress={() => router.back()} />
        <AppText variant="heading" accessibilityRole="header" style={styles.grow}>
          Accounts
        </AppText>
        {active.length > 1 ? (
          <Pressable
            onPress={() => setReordering((r) => !r)}
            accessibilityRole="button"
            accessibilityState={{ selected: reordering }}
            style={[styles.reorderBtn, { borderRadius: t.radius.full, backgroundColor: reordering ? t.c.ink : t.c.surface }]}
          >
            <Icon name={reordering ? 'check' : 'swap-vertical'} size={18} color={reordering ? t.c.onInk : t.c.text} />
            <AppText variant="label" color={reordering ? t.c.onInk : t.c.text} style={styles.bold}>
              {reordering ? 'Done' : 'Reorder'}
            </AppText>
          </Pressable>
        ) : null}
      </View>
      <ScrollView contentContainerStyle={[styles.content, { paddingTop: 4, paddingBottom: insets.bottom + 110 }]}>
        <AppText variant="small" color={t.c.textMuted}>
          {reordering
            ? 'Move accounts up or down. The Add sheet and Home show them in this order.'
            : 'Where your money sits. Tap one to see its history; the pencil there changes its name, icon or colour.'}
        </AppText>

        <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
          {active.map((a, i) => {
            const divider = i > 0 && { borderTopWidth: StyleSheet.hairlineWidth, borderTopColor: t.c.border };
            const info = (
              <>
                <View style={[styles.badge, { backgroundColor: a.color + '22', borderRadius: t.radius.full }]}>
                  <Icon name={safeIconName(a.icon)} size={22} color={a.color} />
                </View>
                <View style={styles.grow}>
                  <AppText variant="label" numberOfLines={1} style={styles.bold}>
                    {a.name}
                  </AppText>
                  <AppText variant="small" color={t.c.textMuted}>
                    {KIND_LABEL[a.kind]} · {recordsLabel(a.records)}
                  </AppText>
                </View>
              </>
            );
            if (reordering) {
              return (
                <View key={a.id} style={[styles.row, divider]}>
                  {info}
                  <View style={styles.arrows}>
                    <IconButton
                      icon="arrow-up"
                      label={`Move ${a.name} up`}
                      size={40}
                      disabled={i === 0}
                      onPress={() => moveAccount(a.id, -1)}
                    />
                    <IconButton
                      icon="arrow-down"
                      label={`Move ${a.name} down`}
                      size={40}
                      disabled={i === active.length - 1}
                      onPress={() => moveAccount(a.id, 1)}
                    />
                  </View>
                </View>
              );
            }
            return (
              <Pressable
                key={a.id}
                onPress={() => open(a)}
                accessibilityRole="button"
                accessibilityLabel={`${a.name}, ${KIND_LABEL[a.kind]}, ${recordsLabel(a.records)}`}
                android_ripple={{ color: t.c.border }}
                style={[styles.row, divider]}
              >
                {info}
                {balanceOf(a)}
                <Icon name="chevron-right" size={22} color={t.c.textFaint} />
              </Pressable>
            );
          })}
        </View>

        {active.length === 1 && archived.length === 0 && !reordering ? (
          <Pressable
            onPress={() => router.push('/accounts-setup')}
            accessibilityRole="button"
            style={[styles.setup, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}
          >
            <Icon name="cash-multiple" size={24} color={t.c.primary} />
            <View style={styles.grow}>
              <AppText variant="label" style={styles.bold}>
                Quick setup
              </AppText>
              <AppText variant="small" color={t.c.textMuted}>
                Tick bKash, Nagad, Bank… and type what each holds now.
              </AppText>
            </View>
            <Icon name="chevron-right" size={22} color={t.c.textFaint} />
          </Pressable>
        ) : null}

        {archived.length > 0 && !reordering ? (
          <View style={styles.archivedWrap}>
            <Pressable
              onPress={() => setShowArchived((v) => !v)}
              accessibilityRole="button"
              accessibilityState={{ expanded: showArchived }}
              style={styles.archivedHeader}
            >
              <Icon name="archive-outline" size={20} color={t.c.textMuted} />
              <AppText variant="label" color={t.c.textMuted} style={styles.grow}>
                Archived ({archived.length})
              </AppText>
              <Icon name={showArchived ? 'chevron-up' : 'chevron-down'} size={22} color={t.c.textMuted} />
            </Pressable>
            {showArchived ? (
              <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
                <AppText variant="small" color={t.c.textMuted} style={styles.archivedNote}>
                  Hidden from the Add sheet. Old records still show them.
                </AppText>
                {archived.map((a) => (
                  <View key={a.id} style={[styles.row, { borderTopWidth: StyleSheet.hairlineWidth, borderTopColor: t.c.border }]}>
                    <Pressable
                      style={[styles.grow, styles.rowInner]}
                      onPress={() => open(a)}
                      accessibilityRole="button"
                      accessibilityLabel={`${a.name}, archived, ${recordsLabel(a.records)}`}
                    >
                      <View
                        style={[styles.badge, styles.faded, { backgroundColor: a.color + '22', borderRadius: t.radius.full }]}
                      >
                        <Icon name={safeIconName(a.icon)} size={22} color={a.color} />
                      </View>
                      <View style={styles.grow}>
                        <AppText variant="label" numberOfLines={1}>
                          {a.name}
                        </AppText>
                        <AppText variant="small" color={t.c.textMuted}>
                          {recordsLabel(a.records)}
                        </AppText>
                      </View>
                      {balanceOf(a)}
                    </Pressable>
                    <Pressable
                      onPress={() => restore(a)}
                      accessibilityRole="button"
                      accessibilityLabel={`Restore ${a.name}`}
                      style={[styles.restoreBtn, { borderRadius: t.radius.full, borderColor: t.c.border }]}
                    >
                      <AppText variant="small" style={styles.bold}>
                        Restore
                      </AppText>
                    </Pressable>
                  </View>
                ))}
              </View>
            ) : null}
          </View>
        ) : null}
      </ScrollView>

      {!reordering ? (
        <View style={[styles.bottom, { paddingBottom: insets.bottom + 16 }]} pointerEvents="box-none">
          <Pressable
            onPress={() => router.push('/account-edit')}
            accessibilityRole="button"
            style={[styles.addBtn, { backgroundColor: t.c.ink, borderRadius: t.radius.pill }]}
          >
            <Icon name="plus" size={22} color={t.c.onInk} />
            <AppText variant="label" color={t.c.onInk} style={styles.bold}>
              New account
            </AppText>
          </Pressable>
        </View>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: { paddingHorizontal: 20, gap: 14 },
  header: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  grow: { flex: 1 },
  bold: { fontWeight: '700' },
  reorderBtn: { flexDirection: 'row', alignItems: 'center', gap: 6, paddingHorizontal: 14, height: 40 },
  card: { overflow: 'hidden' },
  row: { flexDirection: 'row', alignItems: 'center', gap: 12, paddingHorizontal: 16, minHeight: 64, paddingVertical: 8 },
  rowInner: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  badge: { width: 40, height: 40, alignItems: 'center', justifyContent: 'center' },
  arrows: { flexDirection: 'row', gap: 6 },
  setup: { flexDirection: 'row', alignItems: 'center', gap: 12, padding: 16 },
  archivedWrap: { gap: 8 },
  archivedHeader: { flexDirection: 'row', alignItems: 'center', gap: 8, paddingVertical: 8 },
  archivedNote: { paddingHorizontal: 16, paddingTop: 12, paddingBottom: 4 },
  faded: { opacity: 0.55 },
  restoreBtn: { borderWidth: 1, paddingHorizontal: 14, height: 36, justifyContent: 'center' },
  bottom: { position: 'absolute', left: 0, right: 0, bottom: 0, paddingHorizontal: 20 },
  addBtn: { height: 56, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 8 },
});
