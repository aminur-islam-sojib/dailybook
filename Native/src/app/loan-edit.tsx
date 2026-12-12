import { router, useLocalSearchParams } from 'expo-router';
import { useCallback, useRef, useState } from 'react';
import {
  AccessibilityInfo,
  Keyboard,
  KeyboardAvoidingView,
  Pressable,
  ScrollView,
  StyleSheet,
  TextInput,
  type TextInputInstance,
  View,
} from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { AccountChips } from '@/components/AccountChips';
import { Icon } from '@/components/Icon';
import { AppText } from '@/components/AppText';
import { Avatar } from '@/components/Avatar';
import { Tabs } from '@/components/home/Tabs';
import { IconButton } from '@/components/IconButton';
import { CurrencySign } from '@/components/Money';
import { showSnackbar } from '@/components/Snackbar';
import { defaultAccountId, pickerAccounts } from '@/db/accounts';
import { useLiveQuery } from '@/db/live';
import {
  addLoan,
  createPerson,
  deleteLoan,
  findPersonByName,
  getLoan,
  getPerson,
  listPeople,
  LoanError,
  type LoanDir,
  personBalances,
  restoreLoan,
  revertLoan,
  updateLoan,
} from '@/db/loans';
import { getCurrency } from '@/lib/currency';
import { formatDay, today } from '@/lib/date';
import { MAX_EXPRESSION_LENGTH, normalizeAmountText } from '@/lib/keypad';
import { evaluateAmount, formatMoney, minorToExpression } from '@/lib/money';
import { pickDate } from '@/lib/pickDate';
import { useSetting } from '@/storage/settings';
import { useTheme } from '@/theme/ThemeProvider';

type Params = { id?: string; personId?: string; dir?: string; currency?: string; amount?: string };

const DIRS: { key: LoanDir; label: string }[] = [
  { key: 'GAVE', label: 'I gave' },
  { key: 'GOT', label: 'I got' },
];

/** Start values, worked out once from the route params. */
function initial(params: Params, mainCurrency: string) {
  const original = params.id ? getLoan(Number(params.id)) : undefined;
  if (original) {
    return {
      original,
      personId: original.personId as number | null,
      dir: original.dir,
      currency: original.currency,
      expr: minorToExpression(original.amount, original.currency),
      accountId: original.accountId,
      day: original.epochDay,
      note: original.note ?? '',
    };
  }
  const personId = params.personId && getPerson(Number(params.personId)) ? Number(params.personId) : null;
  const currency = params.currency ?? mainCurrency;
  const amount = Number(params.amount);
  return {
    original: undefined,
    personId,
    dir: (params.dir === 'GOT' ? 'GOT' : 'GAVE') as LoanDir,
    currency,
    expr: Number.isSafeInteger(amount) && amount > 0 ? minorToExpression(amount, currency) : '',
    accountId: defaultAccountId('LOAN'),
    day: today(),
    note: '',
  };
}

/** What this record does to the balance, in words ("Rony will owe you ৳1,500"). */
function afterText(name: string, balance: number, currency: string): string {
  if (balance === 0) return `You and ${name} will be even.`;
  return balance > 0
    ? `${name} will owe you ${formatMoney(balance, currency)}.`
    : `You will owe ${name} ${formatMoney(-balance, currency)}.`;
}

export default function LoanEditScreen() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  const params = useLocalSearchParams<Params>();
  const [mainCurrency] = useSetting('mainCurrency');
  const [init] = useState(() => initial(params, mainCurrency));
  const { original } = init;
  const notFound = params.id !== undefined && !original;

  const [personId, setPersonId] = useState<number | null>(init.personId);
  const [dir, setDir] = useState<LoanDir>(init.dir);
  const [expr, setExpr] = useState(init.expr);
  const [day, setDay] = useState(init.day);
  const [note, setNote] = useState(init.note);
  const [accountId, setAccountId] = useState(init.accountId);
  const [accounts] = useState(() => pickerAccounts(init.original?.accountId));
  const [query, setQuery] = useState('');
  const [error, setError] = useState<string | null>(null);
  const amountInput = useRef<TextInputInstance>(null);
  const currency = init.currency;
  const { decimals } = getCurrency(currency);

  const people = useLiveQuery(['people', 'loan_entries'], listPeople);
  const person = people.find((p) => p.id === personId);

  // The balance before this record (an edited record's own effect taken out).
  const loadBalance = useCallback(() => (personId === null ? 0 : (personBalances(personId).find((b) => b.currency === currency)?.balance ?? 0)), [personId, currency]);
  const current = useLiveQuery(['loan_entries'], loadBalance);
  const own = original && original.personId === personId && original.currency === currency ? (original.dir === 'GAVE' ? original.amount : -original.amount) : 0;
  const before = current - own;

  const value = evaluateAmount(expr, currency);
  const after = value === null || value <= 0 ? null : before + (dir === 'GAVE' ? value : -value);
  // A repayment fills in the full amount when the balance runs the other way.
  const repays = (dir === 'GOT' && before > 0) || (dir === 'GAVE' && before < 0);

  function fail(message: string) {
    setError(message);
    AccessibilityInfo.announceForAccessibility(message);
  }

  function choosePerson(id: number) {
    setPersonId(id);
    setQuery('');
    setError(null);
  }

  function addTypedPerson() {
    try {
      const existing = findPersonByName(query);
      choosePerson(existing ? existing.id : createPerson(query));
    } catch (e) {
      fail(e instanceof LoanError ? e.message : "Couldn't add that person.");
    }
  }

  function save() {
    if (personId === null || !person) return fail('Pick who it was with.');
    if (value === null || value <= 0) return fail('Type an amount more than zero.');
    const input = { personId, dir, accountId, amount: value, currency, epochDay: day, note };
    try {
      if (original) {
        updateLoan(original.id, input);
        showSnackbar('Changes saved', { label: 'Undo', onPress: () => revertLoan(original) });
      } else {
        const id = addLoan(input);
        const words = dir === 'GAVE' ? `You gave ${person.name}` : `${person.name} gave you`;
        showSnackbar(`${words} ${formatMoney(value, currency)}`, {
          label: 'Undo',
          onPress: () => {
            deleteLoan(id);
          },
        });
      }
      Keyboard.dismiss();
      router.back();
    } catch (e) {
      fail(e instanceof LoanError ? e.message : "Couldn't save it.");
    }
  }

  function remove() {
    if (!original) return;
    const removed = deleteLoan(original.id);
    if (removed) showSnackbar('Record deleted', { label: 'Undo', onPress: () => restoreLoan(removed) });
    router.back();
  }

  if (notFound) {
    return (
      <View style={[styles.root, styles.center, { backgroundColor: t.c.bg }]}>
        <AppText variant="heading">This record no longer exists</AppText>
        <Pressable onPress={() => router.back()} accessibilityRole="button" style={[styles.save, styles.full, { backgroundColor: t.c.ink, borderRadius: t.radius.pill }]}>
          <AppText variant="heading" color={t.c.onInk}>
            Go back
          </AppText>
        </Pressable>
      </View>
    );
  }

  const q = query.trim().toLowerCase();
  const matches = q ? people.filter((p) => p.name.toLowerCase().includes(q)) : people;
  const exact = q ? people.some((p) => p.name.trim().toLowerCase() === q) : true;
  const amountSize = t.type('amountXL').fontSize ?? 32;
  const accent = dir === 'GAVE' ? t.c.expense : t.c.income;

  return (
    <KeyboardAvoidingView behavior="padding" keyboardVerticalOffset={-insets.bottom} style={[styles.root, { backgroundColor: t.c.bg }]}>
      <View style={[styles.header, { paddingTop: insets.top + 12, paddingHorizontal: 20, paddingBottom: 8 }]}>
        <IconButton icon="arrow-left" label="Back" onPress={() => router.back()} />
        <AppText variant="heading" accessibilityRole="header" style={styles.grow}>
          {original ? 'Edit record' : 'Lend or borrow'}
        </AppText>
        {original ? <IconButton icon="trash-can-outline" label="Delete record" onPress={remove} /> : null}
      </View>
      <ScrollView
        style={styles.root}
        keyboardShouldPersistTaps="handled"
        contentContainerStyle={[styles.content, { paddingTop: 4, paddingBottom: 24 }]}
      >
        <Tabs tabs={DIRS} value={dir} onChange={setDir} />
        <AppText variant="small" color={t.c.textMuted}>
          {dir === 'GAVE'
            ? 'Money that left you: you lent it, or paid back what you borrowed.'
            : 'Money that came to you: you borrowed it, or were paid back.'}
        </AppText>

        <Pressable
          onPress={() => amountInput.current?.focus()}
          style={[styles.amount, { borderColor: accent, borderRadius: t.radius.input, backgroundColor: t.c.surface }]}
        >
          <View style={styles.amountRow}>
            <AppText variant="amountXL" color={expr ? t.c.text : t.c.textFaint}>
              <CurrencySign currency={currency} fontSize={amountSize} />
            </AppText>
            <TextInput
              ref={amountInput}
              value={expr}
              onChangeText={(text) => {
                setExpr(normalizeAmountText(text, decimals));
                setError(null);
              }}
              autoFocus={!original && init.personId !== null && !init.expr}
              keyboardType="decimal-pad"
              inputMode="decimal"
              returnKeyType="done"
              submitBehavior="blurAndSubmit"
              onSubmitEditing={save}
              placeholder="0"
              placeholderTextColor={t.c.textFaint}
              selectionColor={accent}
              cursorColor={accent}
              accessibilityLabel="Amount"
              maxLength={MAX_EXPRESSION_LENGTH}
              style={[styles.amountInput, t.type('amountXL'), { color: t.c.text }]}
            />
          </View>
        </Pressable>

        {person && repays && before !== 0 ? (
          <Pressable
            onPress={() => setExpr(minorToExpression(Math.abs(before), currency))}
            accessibilityRole="button"
            style={[styles.chip, { backgroundColor: t.c.surface, borderRadius: t.radius.full }]}
          >
            <Icon name="check-all" size={18} color={t.c.text} />
            <AppText variant="small">Full amount {formatMoney(Math.abs(before), currency)}</AppText>
          </Pressable>
        ) : null}

        <AccountChips
          accounts={accounts}
          selectedId={accountId}
          onSelect={setAccountId}
          label={dir === 'GAVE' ? 'Paid from' : 'Received in'}
        />

        {/* Who */}
        <View style={styles.section}>
          <AppText variant="label" color={t.c.textMuted}>
            {dir === 'GAVE' ? 'Given to' : 'Got from'}
          </AppText>
          {person ? (
            <View style={[styles.personCard, { backgroundColor: t.c.surface, borderRadius: t.radius.tile }]}>
              <Avatar name={person.name} />
              <View style={styles.grow}>
                <AppText variant="label" style={styles.bold} numberOfLines={1}>
                  {person.name}
                </AppText>
                <AppText variant="small" color={t.c.textMuted}>
                  {before === 0 ? 'Even right now' : before > 0 ? `Owes you ${formatMoney(before, currency)}` : `You owe ${formatMoney(-before, currency)}`}
                </AppText>
              </View>
              {!original ? (
                <Pressable onPress={() => setPersonId(null)} accessibilityRole="button" accessibilityLabel="Change person" hitSlop={8} style={styles.change}>
                  <AppText variant="small" color={t.c.primary} style={styles.bold}>
                    Change
                  </AppText>
                </Pressable>
              ) : null}
            </View>
          ) : (
            <>
              <TextInput
                value={query}
                onChangeText={(v) => {
                  setQuery(v);
                  setError(null);
                }}
                autoFocus={!original && init.personId === null}
                placeholder="Name (e.g. Rony)"
                placeholderTextColor={t.c.textFaint}
                accessibilityLabel="Person's name"
                returnKeyType="done"
                onSubmitEditing={() => {
                  // Enter picks the person with exactly that name, or adds them.
                  const same = people.find((p) => p.name.trim().toLowerCase() === q);
                  if (same) choosePerson(same.id);
                  else if (q) addTypedPerson();
                }}
                style={[styles.input, t.type('body'), { color: t.c.text, backgroundColor: t.c.surface, borderRadius: t.radius.tile }]}
              />
              <View style={styles.people}>
                {matches.slice(0, 12).map((p) => (
                  <Pressable
                    key={p.id}
                    onPress={() => choosePerson(p.id)}
                    accessibilityRole="button"
                    style={[styles.personChip, { backgroundColor: t.c.surface, borderRadius: t.radius.full }]}
                  >
                    <Avatar name={p.name} size={28} />
                    <AppText variant="small" numberOfLines={1} style={styles.chipName}>
                      {p.name}
                    </AppText>
                  </Pressable>
                ))}
                {q && !exact ? (
                  <Pressable
                    onPress={addTypedPerson}
                    accessibilityRole="button"
                    style={[styles.personChip, { backgroundColor: t.c.ink, borderRadius: t.radius.full }]}
                  >
                    <Icon name="account-plus-outline" size={20} color={t.c.onInk} />
                    <AppText variant="small" color={t.c.onInk} numberOfLines={1} style={styles.chipName}>
                      Add “{query.trim()}”
                    </AppText>
                  </Pressable>
                ) : null}
              </View>
              {people.length === 0 && !q ? (
                <AppText variant="small" color={t.c.textMuted}>
                  Type a name to add the first person.
                </AppText>
              ) : null}
            </>
          )}
        </View>

        <View style={styles.row}>
          <Pressable
            onPress={() => {
              Keyboard.dismiss();
              pickDate(day, setDay);
            }}
            accessibilityRole="button"
            accessibilityLabel={`Date: ${formatDay(day)}. Change`}
            style={[styles.chip, { backgroundColor: day !== today() ? t.c.ink : t.c.surface, borderRadius: t.radius.full }]}
          >
            <Icon name="calendar-blank-outline" size={18} color={day !== today() ? t.c.onInk : t.c.text} />
            <AppText variant="small" color={day !== today() ? t.c.onInk : t.c.text}>
              {day === today() ? 'Today' : formatDay(day)}
            </AppText>
          </Pressable>
          <View style={[styles.noteBox, { backgroundColor: t.c.surface, borderRadius: t.radius.full }]}>
            <Icon name="note-text-outline" size={18} color={t.c.textMuted} />
            <TextInput
              value={note}
              onChangeText={setNote}
              placeholder="Note"
              placeholderTextColor={t.c.textFaint}
              accessibilityLabel="Note"
              maxLength={120}
              style={[styles.noteInput, t.type('small'), { color: t.c.text }]}
            />
          </View>
        </View>

        {person && after !== null ? (
          <View style={[styles.after, { backgroundColor: t.c.surfaceSunken, borderRadius: t.radius.tile }]}>
            <Icon name="scale-balance" size={18} color={t.c.textMuted} />
            <AppText variant="small" style={styles.grow}>
              {afterText(person.name, after, currency)}
            </AppText>
          </View>
        ) : null}
      </ScrollView>

      <View style={[styles.bottom, { paddingBottom: insets.bottom + 16, backgroundColor: t.c.bg, borderTopColor: t.c.border }]}>
        {error ? (
          <AppText variant="label" color={t.c.expense}>
            {error}
          </AppText>
        ) : null}
        <Pressable onPress={save} accessibilityRole="button" style={[styles.save, { backgroundColor: t.c.ink, borderRadius: t.radius.pill }]}>
          <AppText variant="heading" color={t.c.onInk}>
            {original ? 'Save changes' : 'Save'}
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
  content: { paddingHorizontal: 20, gap: 16 },
  header: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  grow: { flex: 1 },
  bold: { fontWeight: '700' },
  amount: { borderWidth: 2, paddingHorizontal: 18, paddingVertical: 10 },
  amountRow: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  amountInput: { flex: 1, minWidth: 0, padding: 0, outlineWidth: 0 },
  section: { gap: 10 },
  input: { height: 52, paddingHorizontal: 16 },
  people: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  personChip: { flexDirection: 'row', alignItems: 'center', gap: 8, paddingLeft: 6, paddingRight: 14, height: 40, maxWidth: '100%' },
  chipName: { flexShrink: 1 },
  personCard: { flexDirection: 'row', alignItems: 'center', gap: 12, padding: 12 },
  change: { paddingHorizontal: 8, paddingVertical: 12 },
  row: { flexDirection: 'row', gap: 8, alignItems: 'center' },
  chip: { flexDirection: 'row', alignItems: 'center', gap: 6, paddingHorizontal: 14, height: 44, alignSelf: 'flex-start' },
  noteBox: { flex: 1, flexDirection: 'row', alignItems: 'center', gap: 6, paddingHorizontal: 14, height: 44 },
  noteInput: { flex: 1, minWidth: 0, padding: 0, outlineWidth: 0 },
  after: { flexDirection: 'row', alignItems: 'center', gap: 8, padding: 12 },
  bottom: { paddingHorizontal: 20, paddingTop: 10, gap: 8, borderTopWidth: StyleSheet.hairlineWidth },
  save: { height: 56, alignItems: 'center', justifyContent: 'center' },
});
