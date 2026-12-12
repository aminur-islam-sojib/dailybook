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
import { AppText } from '@/components/AppText';
import { Icon } from '@/components/Icon';
import { IconButton } from '@/components/IconButton';
import { CurrencySign } from '@/components/Money';
import { showSnackbar } from '@/components/Snackbar';
import {
  AccountError,
  addTransfer,
  defaultTransferPair,
  deleteTransfer,
  FEES_CATEGORY,
  getTransfer,
  pickerAccounts,
  restoreTransfer,
  type TransferInput,
  type TransferWithFee,
  updateTransfer,
} from '@/db/accounts';
import { type TableName, useLiveQuery } from '@/db/live';
import { accountBalance } from '@/db/queries';
import { getCurrency } from '@/lib/currency';
import { formatDay, today } from '@/lib/date';
import { MAX_EXPRESSION_LENGTH, normalizeAmountText } from '@/lib/keypad';
import { evaluateAmount, formatMoney, minorToExpression } from '@/lib/money';
import { pickDate } from '@/lib/pickDate';
import { useSetting } from '@/storage/settings';
import { useTheme } from '@/theme/ThemeProvider';

type Params = { id?: string; from?: string; currency?: string };

const BALANCE_TABLES: TableName[] = ['entries', 'categories', 'loan_entries', 'transfers', 'adjustments', 'accounts'];

/** Start values, worked out once from the route params. */
function initial(params: Params, mainCurrency: string) {
  const original = params.id ? getTransfer(Number(params.id)) : undefined;
  if (original) {
    return {
      original,
      from: original.fromAccountId,
      to: original.toAccountId,
      currency: original.currency,
      expr: minorToExpression(original.amount, original.currency),
      feeExpr: original.fee > 0 ? minorToExpression(original.fee, original.currency) : '',
      day: original.epochDay,
      note: original.note ?? '',
    };
  }
  const pair = defaultTransferPair(params.from ? Number(params.from) : undefined);
  return {
    original: undefined,
    from: pair?.from ?? null,
    to: pair?.to ?? null,
    currency: params.currency ?? mainCurrency,
    expr: '',
    feeExpr: '',
    day: today(),
    note: '',
  };
}

/** What the original transfer did to one account (taken out before showing the new balance). */
function effectOf(tr: TransferWithFee | undefined, accountId: number, currency: string, upTo: number): number {
  if (!tr || tr.currency !== currency || tr.epochDay > upTo) return 0;
  return (tr.toAccountId === accountId ? tr.amount : 0) - (tr.fromAccountId === accountId ? tr.amount + tr.fee : 0);
}

/** Move money between your own accounts (cash-out, cash-in, ATM). Not income or expense; a fee is an expense. */
export default function TransferScreen() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  const params = useLocalSearchParams<Params>();
  const [mainCurrency] = useSetting('mainCurrency');
  const [init] = useState(() => initial(params, mainCurrency));
  const { original, currency } = init;
  const notFound = params.id !== undefined && !original;

  const [accounts] = useState(() => pickerAccounts(original?.fromAccountId, original?.toAccountId));
  const [from, setFrom] = useState(init.from);
  const [to, setTo] = useState(init.to);
  const [expr, setExpr] = useState(init.expr);
  const [feeExpr, setFeeExpr] = useState(init.feeExpr);
  const [day, setDay] = useState(init.day);
  const [note, setNote] = useState(init.note);
  const [error, setError] = useState<string | null>(null);
  const amountInput = useRef<TextInputInstance>(null);
  const { decimals } = getCurrency(currency);

  const amount = evaluateAmount(expr, currency);
  const fee = feeExpr === '' ? 0 : evaluateAmount(feeExpr, currency);
  const name = (id: number | null) => accounts.find((a) => a.id === id)?.name ?? '';

  // Balances after this transfer, as of today (or its day, if that's later).
  const loadBalances = useCallback(() => {
    if (from === null || to === null) return null;
    const upTo = Math.max(day, today());
    const before = (id: number) => accountBalance(id, currency, upTo) - effectOf(original, id, currency, upTo);
    return { from: before(from), to: before(to) };
  }, [from, to, day, currency, original]);
  const balances = useLiveQuery(BALANCE_TABLES, loadBalances);

  // Picking the account already on the other side swaps the two.
  function pickFrom(id: number) {
    if (id === to) setTo(from);
    setFrom(id);
    setError(null);
  }
  function pickTo(id: number) {
    if (id === from) setFrom(to);
    setTo(id);
    setError(null);
  }

  function fail(message: string) {
    setError(message);
    AccessibilityInfo.announceForAccessibility(message);
  }

  function save() {
    if (from === null || to === null) return fail('Pick both accounts.');
    if (amount === null || amount <= 0) return fail('Type an amount more than zero.');
    if (fee === null) return fail('The fee isn’t a valid amount.');
    const input: TransferInput = { fromAccountId: from, toAccountId: to, amount, currency, epochDay: day, note, fee };
    try {
      if (original) {
        updateTransfer(original.id, input);
        const old: TransferInput = {
          fromAccountId: original.fromAccountId,
          toAccountId: original.toAccountId,
          amount: original.amount,
          currency: original.currency,
          epochDay: original.epochDay,
          note: original.note,
          fee: original.fee,
        };
        showSnackbar('Changes saved', { label: 'Undo', onPress: () => updateTransfer(original.id, old) });
      } else {
        const id = addTransfer(input);
        showSnackbar(`Moved ${formatMoney(amount, currency)} from ${name(from)} to ${name(to)}`, {
          label: 'Undo',
          onPress: () => {
            deleteTransfer(id);
          },
        });
      }
      Keyboard.dismiss();
      router.back();
    } catch (e) {
      fail(e instanceof AccountError ? e.message : "Couldn't save it.");
    }
  }

  function remove() {
    if (!original) return;
    const removed = deleteTransfer(original.id);
    if (removed) showSnackbar('Transfer deleted', { label: 'Undo', onPress: () => restoreTransfer(removed) });
    router.back();
  }

  if (notFound || from === null || to === null) {
    return (
      <View style={[styles.root, styles.center, { backgroundColor: t.c.bg }]}>
        <AppText variant="heading" style={styles.centerText}>
          {notFound ? 'This transfer no longer exists' : 'Add a second account first'}
        </AppText>
        {notFound ? null : (
          <AppText color={t.c.textMuted} style={styles.centerText}>
            A transfer moves money between two of your accounts, like bKash and Cash.
          </AppText>
        )}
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

  const amountSize = t.type('amountXL').fontSize ?? 32;
  const feeSize = t.type('amount').fontSize ?? 20;
  const ok = amount !== null && amount > 0;
  const afterFrom = balances && ok ? balances.from - amount - (fee ?? 0) : null;
  const afterTo = balances && ok ? balances.to + amount : null;

  return (
    <KeyboardAvoidingView
      behavior="padding"
      keyboardVerticalOffset={-insets.bottom}
      style={[styles.root, { backgroundColor: t.c.bg }]}
    >
      <View style={[styles.header, { paddingTop: insets.top + 12, paddingHorizontal: 20, paddingBottom: 8 }]}>
        <IconButton icon="arrow-left" label="Back" onPress={() => router.back()} />
        <AppText variant="heading" accessibilityRole="header" style={styles.grow}>
          {original ? 'Edit transfer' : 'Move money'}
        </AppText>
        {original ? <IconButton icon="trash-can-outline" label="Delete transfer" onPress={remove} /> : null}
      </View>
      <ScrollView
        style={styles.root}
        keyboardShouldPersistTaps="handled"
        contentContainerStyle={[styles.content, { paddingTop: 4, paddingBottom: 24 }]}
      >
        <AppText variant="small" color={t.c.textMuted}>
          Money moving between your own accounts (cash-out, cash-in, ATM) isn’t income or expense.
        </AppText>

        <Pressable
          onPress={() => amountInput.current?.focus()}
          style={[styles.amount, { borderColor: t.c.ink, borderRadius: t.radius.input, backgroundColor: t.c.surface }]}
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
              autoFocus={!original}
              keyboardType="decimal-pad"
              inputMode="decimal"
              returnKeyType="done"
              placeholder="0"
              placeholderTextColor={t.c.textFaint}
              selectionColor={t.c.primary}
              cursorColor={t.c.primary}
              accessibilityLabel="Amount"
              maxLength={MAX_EXPRESSION_LENGTH}
              style={[styles.amountInput, t.type('amountXL'), { color: t.c.text }]}
            />
          </View>
        </Pressable>

        <View style={styles.section}>
          <AppText variant="label" color={t.c.textMuted}>
            From
          </AppText>
          <AccountChips accounts={accounts} selectedId={from} onSelect={pickFrom} label="From" />
        </View>

        <View style={styles.swapRow}>
          <View style={[styles.line, { backgroundColor: t.c.border }]} />
          <IconButton
            icon="swap-vertical"
            label="Swap the two accounts"
            size={40}
            onPress={() => {
              setFrom(to);
              setTo(from);
            }}
          />
          <View style={[styles.line, { backgroundColor: t.c.border }]} />
        </View>

        <View style={styles.section}>
          <AppText variant="label" color={t.c.textMuted}>
            To
          </AppText>
          <AccountChips accounts={accounts} selectedId={to} onSelect={pickTo} label="To" />
        </View>

        <View style={styles.section}>
          <AppText variant="label" color={t.c.textMuted}>
            Fee (if any)
          </AppText>
          <View
            style={[
              styles.feeBox,
              {
                backgroundColor: t.c.surface,
                borderRadius: t.radius.tile,
                borderColor: fee === null ? t.c.expense : 'transparent',
              },
            ]}
          >
            <AppText variant="amount" color={feeExpr ? t.c.text : t.c.textFaint}>
              <CurrencySign currency={currency} fontSize={feeSize} />
            </AppText>
            <TextInput
              value={feeExpr}
              onChangeText={(text) => {
                setFeeExpr(normalizeAmountText(text, decimals));
                setError(null);
              }}
              keyboardType="decimal-pad"
              inputMode="decimal"
              placeholder="0"
              placeholderTextColor={t.c.textFaint}
              selectionColor={t.c.primary}
              cursorColor={t.c.primary}
              accessibilityLabel="Fee"
              maxLength={MAX_EXPRESSION_LENGTH}
              style={[styles.feeInput, t.type('amount'), { color: t.c.text }]}
            />
          </View>
          <AppText variant="small" color={t.c.textMuted}>
            A fee is saved as an expense in “{FEES_CATEGORY.name}”, paid from {name(from)}.
          </AppText>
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
              placeholder="Note (e.g. ATM)"
              placeholderTextColor={t.c.textFaint}
              accessibilityLabel="Note"
              maxLength={120}
              style={[styles.noteInput, t.type('small'), { color: t.c.text }]}
            />
          </View>
        </View>

        {afterFrom !== null && afterTo !== null ? (
          <View style={[styles.after, { backgroundColor: t.c.surfaceSunken, borderRadius: t.radius.tile }]}>
            <Icon name="scale-balance" size={18} color={t.c.textMuted} />
            <View style={styles.grow}>
              <AppText variant="small">
                {name(from)} will have{' '}
                <AppText variant="small" style={styles.bold} color={afterFrom < 0 ? t.c.expense : t.c.text}>
                  {formatMoney(afterFrom, currency)}
                </AppText>
              </AppText>
              <AppText variant="small">
                {name(to)} will have{' '}
                <AppText variant="small" style={styles.bold} color={afterTo < 0 ? t.c.expense : t.c.text}>
                  {formatMoney(afterTo, currency)}
                </AppText>
              </AppText>
            </View>
          </View>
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
            {original ? 'Save changes' : 'Move money'}
          </AppText>
        </Pressable>
      </View>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  center: { alignItems: 'center', justifyContent: 'center', gap: 16, padding: 20 },
  centerText: { textAlign: 'center' },
  full: { alignSelf: 'stretch' },
  content: { paddingHorizontal: 20, gap: 16 },
  header: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  grow: { flex: 1 },
  bold: { fontWeight: '700' },
  amount: { borderWidth: 2, paddingHorizontal: 18, paddingVertical: 10 },
  amountRow: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  amountInput: { flex: 1, minWidth: 0, padding: 0, outlineWidth: 0 },
  section: { gap: 8 },
  swapRow: { flexDirection: 'row', alignItems: 'center', gap: 12, marginVertical: -8 },
  line: { flex: 1, height: StyleSheet.hairlineWidth },
  feeBox: { flexDirection: 'row', alignItems: 'center', gap: 6, paddingHorizontal: 14, height: 52, borderWidth: 1 },
  feeInput: { flex: 1, minWidth: 0, padding: 0, minHeight: 44, outlineWidth: 0 },
  row: { flexDirection: 'row', gap: 8, alignItems: 'center' },
  chip: { flexDirection: 'row', alignItems: 'center', gap: 6, paddingHorizontal: 14, height: 44, alignSelf: 'flex-start' },
  noteBox: { flex: 1, flexDirection: 'row', alignItems: 'center', gap: 6, paddingHorizontal: 14, height: 44 },
  noteInput: { flex: 1, minWidth: 0, padding: 0, outlineWidth: 0 },
  after: { flexDirection: 'row', alignItems: 'center', gap: 8, padding: 12 },
  bottom: { paddingHorizontal: 20, paddingTop: 10, gap: 8, borderTopWidth: StyleSheet.hairlineWidth },
  save: { height: 56, alignItems: 'center', justifyContent: 'center' },
});
