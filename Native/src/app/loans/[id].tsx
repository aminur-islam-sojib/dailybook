import { router, useLocalSearchParams } from 'expo-router';
import { useCallback, useState } from 'react';
import { AccessibilityInfo, KeyboardAvoidingView, Linking, Pressable, ScrollView, StyleSheet, TextInput, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { Icon } from '@/components/Icon';
import { AppText } from '@/components/AppText';
import { Avatar } from '@/components/Avatar';
import { IconButton } from '@/components/IconButton';
import { Money } from '@/components/Money';
import { showSnackbar } from '@/components/Snackbar';
import { useLiveQuery } from '@/db/live';
import {
  deleteLoan,
  deletePerson,
  getPerson,
  LoanError,
  PERSON_NAME_MAX,
  personBalances,
  personHistory,
  settleUp,
  undeletePerson,
  updatePerson,
} from '@/db/loans';
import { getCurrency } from '@/lib/currency';
import { relativeDayLabel, today } from '@/lib/date';
import { balanceHeadline, kindWords } from '@/lib/loanWords';
import { formatMoney } from '@/lib/money';
import { useSetting } from '@/storage/settings';
import { useTheme } from '@/theme/ThemeProvider';

/** One person: balance per currency, settle up, record a repayment, and every record with the running balance. */
export default function PersonScreen() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  const params = useLocalSearchParams<{ id: string }>();
  const id = Number(params.id);
  const [mainCurrency] = useSetting('mainCurrency');

  const loadPerson = useCallback(() => (Number.isInteger(id) ? getPerson(id) : undefined), [id]);
  const person = useLiveQuery(['people'], loadPerson);
  const loadBalances = useCallback(() => (Number.isInteger(id) ? personBalances(id) : []), [id]);
  const balances = useLiveQuery(['loan_entries'], loadBalances);
  const loadHistory = useCallback(() => (Number.isInteger(id) ? personHistory(id) : []), [id]);
  const history = useLiveQuery(['loan_entries'], loadHistory);

  const [editing, setEditing] = useState(false);
  const [name, setName] = useState('');
  const [phone, setPhone] = useState('');
  const [error, setError] = useState<string | null>(null);

  if (!person) {
    return (
      <View style={[styles.root, styles.center, { backgroundColor: t.c.bg }]}>
        <AppText variant="heading">This person is no longer in your list</AppText>
        <Pressable onPress={() => router.back()} accessibilityRole="button" style={[styles.pill, styles.full, { backgroundColor: t.c.ink, borderRadius: t.radius.pill }]}>
          <AppText variant="heading" color={t.c.onInk}>
            Go back
          </AppText>
        </Pressable>
      </View>
    );
  }

  // Currencies with a record; the main one first when there are none.
  const shown = balances.length > 0 ? balances : [{ currency: mainCurrency, balance: 0 }];

  function startEdit() {
    setName(person!.name);
    setPhone(person!.phone ?? '');
    setError(null);
    setEditing(true);
  }

  function saveEdit() {
    try {
      updatePerson(person!.id, name, phone);
      setEditing(false);
    } catch (e) {
      const message = e instanceof LoanError ? e.message : "Couldn't save.";
      setError(message);
      AccessibilityInfo.announceForAccessibility(message);
    }
  }

  function remove() {
    const saved = deletePerson(person!.id);
    if (saved) {
      const n = saved.records.length;
      showSnackbar(`${saved.person.name} deleted${n ? ` with ${n === 1 ? '1 record' : `${n} records`}` : ''}`, {
        label: 'Undo',
        onPress: () => undeletePerson(saved),
      });
    }
    router.back();
  }

  function settle(currency: string, balance: number) {
    const recordId = settleUp(person!.id, currency, today());
    if (recordId !== null) {
      showSnackbar(
        balance > 0 ? `${person!.name} paid you ${formatMoney(balance, currency)}. All settled.` : `You paid ${person!.name} ${formatMoney(-balance, currency)}. All settled.`,
        { label: 'Undo', onPress: () => deleteLoan(recordId) },
      );
    }
  }

  return (
    <KeyboardAvoidingView behavior="padding" keyboardVerticalOffset={-insets.bottom} style={[styles.root, { backgroundColor: t.c.bg }]}>
      <View style={[styles.header, { paddingTop: insets.top + 12, paddingHorizontal: 20, paddingBottom: 8 }]}>
        <IconButton icon="arrow-left" label="Back" onPress={() => router.back()} />
        <Avatar name={person.name} />
        <View style={styles.grow}>
          <AppText variant="heading" accessibilityRole="header" numberOfLines={1}>
            {person.name}
          </AppText>
          {person.phone ? (
            <Pressable onPress={() => Linking.openURL(`tel:${person.phone}`)} accessibilityRole="link" accessibilityLabel={`Call ${person.phone}`} hitSlop={8}>
              <AppText variant="small" color={t.c.primary}>
                {person.phone}
              </AppText>
            </Pressable>
          ) : null}
        </View>
        {!editing ? <IconButton icon="pencil-outline" label={`Edit ${person.name}`} onPress={startEdit} /> : null}
      </View>
      <ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={[styles.content, { paddingTop: 4, paddingBottom: insets.bottom + 110 }]}>
        {editing ? (
          <View style={[styles.card, styles.gap, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
            <TextInput
              value={name}
              onChangeText={(v) => {
                setName(v);
                setError(null);
              }}
              autoFocus
              maxLength={PERSON_NAME_MAX}
              placeholder="Name"
              placeholderTextColor={t.c.textFaint}
              accessibilityLabel="Name"
              style={[styles.input, t.type('body'), { color: t.c.text, backgroundColor: t.c.bg, borderRadius: t.radius.tile }]}
            />
            <TextInput
              value={phone}
              onChangeText={setPhone}
              keyboardType="phone-pad"
              placeholder="Phone (optional)"
              placeholderTextColor={t.c.textFaint}
              accessibilityLabel="Phone"
              style={[styles.input, t.type('body'), { color: t.c.text, backgroundColor: t.c.bg, borderRadius: t.radius.tile }]}
            />
            {error ? (
              <AppText variant="label" color={t.c.expense}>
                {error}
              </AppText>
            ) : null}
            <View style={styles.row}>
              <Pressable onPress={() => setEditing(false)} accessibilityRole="button" style={[styles.btn, styles.grow, { borderColor: t.c.border, borderRadius: t.radius.pill }]}>
                <AppText variant="label" style={styles.bold}>
                  Cancel
                </AppText>
              </Pressable>
              <Pressable onPress={saveEdit} accessibilityRole="button" style={[styles.btn, styles.grow, { backgroundColor: t.c.ink, borderColor: t.c.ink, borderRadius: t.radius.pill }]}>
                <AppText variant="label" color={t.c.onInk} style={styles.bold}>
                  Save
                </AppText>
              </Pressable>
            </View>
            <Pressable onPress={remove} accessibilityRole="button" style={[styles.btn, { borderColor: t.c.expense, borderRadius: t.radius.pill }]}>
              <Icon name="trash-can-outline" size={18} color={t.c.expense} />
              <AppText variant="label" color={t.c.expense} style={styles.bold}>
                {history.length ? `Delete ${person.name} and ${history.length === 1 ? '1 record' : `${history.length} records`}` : `Delete ${person.name}`}
              </AppText>
            </Pressable>
          </View>
        ) : null}

        {shown.map((b) => {
          const color = b.balance > 0 ? t.c.income : b.balance < 0 ? t.c.expense : t.c.textMuted;
          const repayDir = b.balance > 0 ? 'GOT' : 'GAVE';
          return (
            <View key={b.currency} style={[styles.card, styles.gap, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
              <View accessible accessibilityLabel={balanceHeadline(person.name, b.balance, b.currency)}>
                <AppText variant="small" color={t.c.textMuted}>
                  {b.balance > 0 ? `${person.name} owes you` : b.balance < 0 ? `You owe ${person.name}` : `You and ${person.name} are even`}
                  {shown.length > 1 ? ` · ${getCurrency(b.currency).code}` : ''}
                </AppText>
                <Money minor={Math.abs(b.balance)} currency={b.currency} variant="amountXL" color={color} fit />
              </View>
              {b.balance !== 0 ? (
                <View style={styles.row}>
                  <Pressable
                    onPress={() => settle(b.currency, b.balance)}
                    accessibilityRole="button"
                    accessibilityHint={`Records ${formatMoney(Math.abs(b.balance), b.currency)} ${b.balance > 0 ? 'paid to you' : 'paid by you'} today`}
                    style={[styles.btn, styles.grow, { backgroundColor: t.c.ink, borderColor: t.c.ink, borderRadius: t.radius.pill }]}
                  >
                    <Icon name="check-all" size={18} color={t.c.onInk} />
                    <AppText variant="label" color={t.c.onInk} style={styles.bold}>
                      Settle up
                    </AppText>
                  </Pressable>
                  <Pressable
                    onPress={() => router.push({ pathname: '/loan-edit', params: { personId: String(person.id), dir: repayDir, currency: b.currency } })}
                    accessibilityRole="button"
                    style={[styles.btn, styles.grow, { borderColor: t.c.border, borderRadius: t.radius.pill }]}
                  >
                    <AppText variant="label" style={styles.bold}>
                      Part payment
                    </AppText>
                  </Pressable>
                </View>
              ) : null}
            </View>
          );
        })}

        <View style={styles.gap}>
          <AppText variant="label" color={t.c.textMuted} accessibilityRole="header">
            History
          </AppText>
          {history.length === 0 ? (
            <AppText color={t.c.textMuted}>No records yet. Use the buttons below when money changes hands.</AppText>
          ) : (
            <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
              {history.map((r, i) => {
                const out = r.dir === 'GAVE';
                const words = kindWords(r.kind, person.name);
                return (
                  <Pressable
                    key={r.id}
                    onPress={() => router.push({ pathname: '/loan-edit', params: { id: String(r.id) } })}
                    accessibilityRole="button"
                    accessibilityLabel={`${words}, ${formatMoney(r.amount, r.currency)}, ${relativeDayLabel(r.epochDay)}${r.note ? `, ${r.note}` : ''}. ${balanceHeadline(person.name, r.balanceAfter, r.currency)} after this.`}
                    accessibilityHint="Edit"
                    android_ripple={{ color: t.c.border }}
                    style={[styles.record, i > 0 && { borderTopWidth: StyleSheet.hairlineWidth, borderTopColor: t.c.border }]}
                  >
                    <View style={[styles.arrow, { backgroundColor: t.c.surfaceSunken }]}>
                      <Icon name={out ? 'arrow-top-right' : 'arrow-bottom-left'} size={20} color={out ? t.c.expense : t.c.income} />
                    </View>
                    <View style={styles.grow}>
                      <AppText variant="label" numberOfLines={1}>
                        {words}
                      </AppText>
                      <AppText variant="small" color={t.c.textMuted} numberOfLines={1}>
                        {relativeDayLabel(r.epochDay)}
                        {r.note ? ` · ${r.note}` : ''}
                      </AppText>
                    </View>
                    <View style={styles.amounts}>
                      <Money minor={r.amount} currency={r.currency} variant="label" color={out ? t.c.expense : t.c.income} style={styles.bold} />
                      <AppText variant="small" color={t.c.textMuted}>
                        {r.balanceAfter === 0 ? 'even' : `bal. ${formatMoney(Math.abs(r.balanceAfter), r.currency)}`}
                      </AppText>
                    </View>
                  </Pressable>
                );
              })}
            </View>
          )}
        </View>
      </ScrollView>

      <View style={[styles.bottom, { paddingBottom: insets.bottom + 16 }]}>
        <Pressable
          onPress={() => router.push({ pathname: '/loan-edit', params: { personId: String(person.id), dir: 'GAVE', currency: shown[0]!.currency } })}
          accessibilityRole="button"
          accessibilityLabel={`I gave ${person.name} money`}
          style={[styles.action, { backgroundColor: t.c.ink, borderRadius: t.radius.pill }]}
        >
          <Icon name="arrow-top-right" size={20} color={t.c.onInk} />
          <AppText variant="label" color={t.c.onInk} style={styles.bold}>
            I gave
          </AppText>
        </Pressable>
        <Pressable
          onPress={() => router.push({ pathname: '/loan-edit', params: { personId: String(person.id), dir: 'GOT', currency: shown[0]!.currency } })}
          accessibilityRole="button"
          accessibilityLabel={`I got money from ${person.name}`}
          style={[styles.action, { backgroundColor: t.c.ink, borderRadius: t.radius.pill }]}
        >
          <Icon name="arrow-bottom-left" size={20} color={t.c.onInk} />
          <AppText variant="label" color={t.c.onInk} style={styles.bold}>
            I got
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
  pill: { height: 56, alignItems: 'center', justifyContent: 'center' },
  content: { paddingHorizontal: 20, gap: 16 },
  header: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  grow: { flex: 1 },
  bold: { fontWeight: '700' },
  card: { padding: 16 },
  gap: { gap: 12 },
  row: { flexDirection: 'row', gap: 10 },
  input: { height: 52, paddingHorizontal: 16 },
  btn: { flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 6, height: 48, borderWidth: 1.5, paddingHorizontal: 12 },
  record: { flexDirection: 'row', alignItems: 'center', gap: 12, paddingVertical: 12, minHeight: 60 },
  arrow: { width: 40, height: 40, borderRadius: 20, alignItems: 'center', justifyContent: 'center' },
  amounts: { alignItems: 'flex-end' },
  bottom: { position: 'absolute', left: 0, right: 0, bottom: 0, flexDirection: 'row', gap: 12, paddingHorizontal: 20 },
  action: { flex: 1, height: 56, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 8 },
});
