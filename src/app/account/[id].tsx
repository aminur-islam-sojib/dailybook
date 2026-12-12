import { router, useLocalSearchParams } from 'expo-router';
import { useCallback, useMemo, useState } from 'react';
import { Pressable, ScrollView, StyleSheet, TextInput, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { AppText } from '@/components/AppText';
import { CategoryIcon } from '@/components/CategoryIcon';
import { CurrencyChips, useCurrencyChoice } from '@/components/CurrencyChips';
import { Icon, type IconName, safeIconName } from '@/components/Icon';
import { IconButton } from '@/components/IconButton';
import { CurrencySign, Money } from '@/components/Money';
import { showSnackbar } from '@/components/Snackbar';
import { PeriodPicker } from '@/components/stats/PeriodPicker';
import { deleteAdjustment, findAccount, listActiveAccounts, restoreAdjustment, setBalance } from '@/db/accounts';
import { type TableName, useLiveQuery } from '@/db/live';
import { type AccountActivityRow, accountActivity, accountBalance } from '@/db/queries';
import { KIND_LABEL } from '@/lib/accountKinds';
import { getCurrency } from '@/lib/currency';
import { relativeDayLabel, today } from '@/lib/date';
import { normalizeAmountText } from '@/lib/keypad';
import { formatMoney, parseAmount } from '@/lib/money';
import { type Period, periodAround, periodFromParams, periodTitle } from '@/lib/period';
import { useTheme } from '@/theme/ThemeProvider';

const LIMIT = 500;
const MONEY_TABLES: TableName[] = ['entries', 'categories', 'loan_entries', 'transfers', 'adjustments', 'accounts', 'people'];

const twoActiveAccounts = () => listActiveAccounts().length > 1;

/** Transfers and loans open their own edit screens. */
function openRow(r: AccountActivityRow) {
  if (r.kind === 'transfer-in' || r.kind === 'transfer-out') router.push({ pathname: '/transfer', params: { id: String(r.id) } });
  else if (r.kind === 'loan') router.push({ pathname: '/loan-edit', params: { id: String(r.id) } });
}

/** One account: its balance, what came in and went out in a period, and Set balance. */
export default function AccountScreen() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  const params = useLocalSearchParams<{ id: string; kind?: string; start?: string; end?: string; currency?: string }>();
  const id = Number(params.id);
  const [period, setPeriod] = useState<Period>(() => periodFromParams(params, periodAround('month', today())));
  const { currency, currencies, setCurrency } = useCurrencyChoice(params.currency);
  const { start, end } = period.range;

  const loadAccount = useCallback(() => (Number.isInteger(id) ? findAccount(id) : undefined), [id]);
  const account = useLiveQuery(['accounts'], loadAccount);

  const loadMoney = useCallback(() => {
    if (!Number.isInteger(id)) return null;
    const todayDay = today();
    return {
      rows: accountActivity(id, currency, period.range, LIMIT),
      opening: accountBalance(id, currency, start - 1),
      closing: accountBalance(id, currency, end),
      now: accountBalance(id, currency, todayDay),
    };
  }, [id, currency, period.range, start, end]);
  const money = useLiveQuery(MONEY_TABLES, loadMoney);

  // Days newest first, each with the balance at its end (worked back from the period's closing balance).
  const days = useMemo(() => {
    if (!money) return [];
    const groups: { day: number; closing: number; items: AccountActivityRow[] }[] = [];
    let running = money.closing;
    for (const r of money.rows) {
      let g = groups.at(-1);
      if (!g || g.day !== r.epochDay) groups.push((g = { day: r.epochDay, closing: running, items: [] }));
      g.items.push(r);
      running -= r.amount;
    }
    return groups;
  }, [money]);

  // Corrections aren't money in or out (they fix the count), so they get their own line.
  let moneyIn = 0;
  let moneyOut = 0;
  let corrected = 0;
  for (const r of money?.rows ?? []) {
    if (r.kind === 'correction') corrected += r.amount;
    else if (r.amount > 0) moneyIn += r.amount;
    else moneyOut -= r.amount;
  }

  const [editing, setEditing] = useState(false);
  const canMove = useLiveQuery(['accounts'], twoActiveAccounts);

  if (!account || !money) {
    return (
      <View style={[styles.root, styles.center, { backgroundColor: t.c.bg }]}>
        <AppText variant="heading">This account no longer exists</AppText>
        <Pressable
          onPress={() => router.back()}
          accessibilityRole="button"
          style={[styles.pill, { backgroundColor: t.c.ink, borderRadius: t.radius.pill }]}
        >
          <AppText variant="heading" color={t.c.onInk}>
            Go back
          </AppText>
        </Pressable>
      </View>
    );
  }

  const archived = account.archivedAt !== null;

  const removeCorrection = (rowId: number) => {
    const removed = deleteAdjustment(rowId);
    if (removed) showSnackbar('Correction deleted', { label: 'Undo', onPress: () => restoreAdjustment(removed) });
  };

  return (
    <View style={[styles.root, { backgroundColor: t.c.bg }]}>
      <View style={[styles.header, { paddingTop: insets.top + 12, paddingHorizontal: 20, paddingBottom: 8 }]}>
        <IconButton icon="arrow-left" label="Back" onPress={() => router.back()} />
        <View style={[styles.badge, { backgroundColor: account.color + '22', borderRadius: t.radius.full }]}>
          <Icon name={safeIconName(account.icon)} size={22} color={account.color} />
        </View>
        <View style={styles.grow}>
          <AppText variant="heading" accessibilityRole="header" numberOfLines={1}>
            {account.name}
          </AppText>
          <AppText variant="small" color={t.c.textMuted}>
            {KIND_LABEL[account.kind]}
            {archived ? ' · archived' : ''}
          </AppText>
        </View>
        <IconButton
          icon="pencil-outline"
          label={`Edit ${account.name}`}
          onPress={() => router.push({ pathname: '/account-edit', params: { id: String(account.id) } })}
        />
      </View>

      <ScrollView
        keyboardShouldPersistTaps="handled"
        contentContainerStyle={[styles.content, { paddingTop: 4, paddingBottom: insets.bottom + 32 }]}
      >
        <PeriodPicker period={period} onChange={setPeriod} />
        <CurrencyChips currencies={currencies} value={currency} onChange={setCurrency} />

        <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
          <AppText variant="small" color={t.c.textMuted}>
            Balance at the end of {periodTitle(period)}
          </AppText>
          <Money
            minor={money.closing}
            currency={currency}
            variant="amountXL"
            fit
            color={money.closing < 0 ? t.c.expense : t.c.text}
          />
          <View style={styles.stats}>
            <Stat label="Money in" dot={t.c.income} minor={moneyIn} currency={currency} />
            <Stat label="Money out" dot={t.c.expense} minor={moneyOut} currency={currency} />
          </View>
          <AppText variant="small" color={t.c.textMuted}>
            Started the period with <Money minor={money.opening} currency={currency} variant="small" color={t.c.textMuted} />
          </AppText>
          {corrected !== 0 ? (
            <AppText variant="small" color={t.c.textMuted}>
              Balance corrections:{' '}
              <Money minor={corrected} currency={currency} variant="small" sign="always" color={t.c.textMuted} />
            </AppText>
          ) : null}
          {!archived && !editing ? (
            <View style={styles.actions}>
              {canMove ? (
                <Pressable
                  onPress={() => router.push({ pathname: '/transfer', params: { from: String(account.id), currency } })}
                  accessibilityRole="button"
                  style={[styles.outline, { borderColor: t.c.border, borderRadius: t.radius.full }]}
                >
                  <Icon name="swap-vertical" size={18} color={t.c.text} />
                  <AppText variant="label">Move money</AppText>
                </Pressable>
              ) : null}
              <Pressable
                onPress={() => setEditing(true)}
                accessibilityRole="button"
                style={[styles.outline, { borderColor: t.c.border, borderRadius: t.radius.full }]}
              >
                <Icon name="scale-balance" size={18} color={t.c.text} />
                <AppText variant="label">Set balance</AppText>
              </Pressable>
            </View>
          ) : null}
        </View>

        {editing ? (
          <SetBalancePanel
            accountId={account.id}
            accountName={account.name}
            currency={currency}
            now={money.now}
            onDone={() => setEditing(false)}
          />
        ) : null}

        <View style={styles.list}>
          {days.length === 0 ? (
            <AppText color={t.c.textMuted} style={styles.centerText}>
              Nothing went in or out of {account.name} in this period.
            </AppText>
          ) : (
            days.map((g) => (
              <View key={g.day} style={[styles.dayCard, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
                <View
                  style={styles.dayHead}
                  accessible
                  accessibilityLabel={`${relativeDayLabel(g.day)}, balance ${formatMoney(g.closing, currency)}`}
                >
                  <AppText variant="label" style={styles.bold}>
                    {relativeDayLabel(g.day)}
                  </AppText>
                  <AppText variant="small" color={t.c.textMuted}>
                    Balance <Money minor={g.closing} currency={currency} variant="small" color={t.c.textMuted} />
                  </AppText>
                </View>
                {g.items.map((r) => (
                  <ActivityRow key={`${r.kind}-${r.id}`} row={r} currency={currency} onDeleteCorrection={removeCorrection} />
                ))}
              </View>
            ))
          )}
          {money.rows.length === LIMIT ? (
            <AppText variant="small" color={t.c.textMuted} style={styles.centerText}>
              Showing the latest {LIMIT} records. Pick a shorter period to see the rest.
            </AppText>
          ) : null}
        </View>
      </ScrollView>
    </View>
  );
}

function Stat({ label, dot, minor, currency }: { label: string; dot: string; minor: number; currency: string }) {
  const t = useTheme();
  return (
    <View style={styles.stat}>
      <View style={styles.statLabel}>
        <View style={[styles.dot, { backgroundColor: dot }]} />
        <AppText variant="small" color={t.c.textMuted}>
          {label}
        </AppText>
      </View>
      <Money minor={minor} currency={currency} variant="label" style={styles.bold} fit />
    </View>
  );
}

/** What one row shows: icon, title and the line under it. */
function describe(r: AccountActivityRow): { icon: IconName | null; title: string; detail: string | null } {
  switch (r.kind) {
    case 'entry':
      return { icon: null, title: r.title ?? '', detail: r.note };
    case 'loan':
      return { icon: 'account-cash-outline', title: `${r.dir === 'GAVE' ? 'Given to' : 'Got from'} ${r.title}`, detail: r.note };
    case 'transfer-out':
      return { icon: 'arrow-top-right', title: `To ${r.title}`, detail: r.note };
    case 'transfer-in':
      return { icon: 'arrow-bottom-left', title: `From ${r.title}`, detail: r.note };
    case 'correction':
      return { icon: 'scale-balance', title: 'Correction', detail: r.note ?? 'From Set balance' };
  }
}

function ActivityRow({
  row,
  currency,
  onDeleteCorrection,
}: {
  row: AccountActivityRow;
  currency: string;
  onDeleteCorrection: (id: number) => void;
}) {
  const t = useTheme();
  const d = describe(row);
  const tint = row.color ?? t.c.textMuted;
  const opens = row.kind === 'transfer-in' || row.kind === 'transfer-out' || row.kind === 'loan';
  return (
    <Pressable
      disabled={!opens}
      onPress={() => openRow(row)}
      accessibilityRole={opens ? 'button' : undefined}
      style={({ pressed }) => [styles.entry, { borderTopColor: t.c.border, opacity: pressed ? 0.6 : 1 }]}
    >
      {d.icon === null ? (
        <CategoryIcon icon={row.icon ?? 'shape-outline'} isEmoji={row.isEmoji} color={tint} size={36} />
      ) : (
        <View style={[styles.rowIcon, { backgroundColor: tint + '22', borderRadius: t.radius.full }]}>
          <Icon name={d.icon} size={18} color={tint} />
        </View>
      )}
      <View style={styles.grow}>
        <AppText variant="label" numberOfLines={1}>
          {d.title}
        </AppText>
        {d.detail ? (
          <AppText variant="small" color={t.c.textMuted} numberOfLines={2}>
            {d.detail}
          </AppText>
        ) : null}
      </View>
      <Money
        minor={row.amount}
        currency={currency}
        variant="label"
        sign="always"
        style={styles.bold}
        color={row.amount < 0 ? t.c.text : t.c.income}
      />
      {row.kind === 'correction' ? (
        <IconButton icon="delete-outline" label="Delete correction" size={36} onPress={() => onDeleteCorrection(row.id)} />
      ) : null}
    </Pressable>
  );
}

/** "How much is really in bKash?" Saves the difference as a correction (not income or expense). */
function SetBalancePanel({
  accountId,
  accountName,
  currency,
  now,
  onDone,
}: {
  accountId: number;
  accountName: string;
  currency: string;
  now: number;
  onDone: () => void;
}) {
  const t = useTheme();
  const { decimals } = getCurrency(currency);
  const [text, setText] = useState('');
  const [error, setError] = useState<string | null>(null);

  const save = () => {
    const target = parseAmount(text, currency);
    if (target === null) {
      setError('Enter the amount you have now.');
      return;
    }
    const saved = setBalance(accountId, currency, target, today());
    onDone();
    if (!saved) {
      showSnackbar(`${accountName} already has ${formatMoney(target, currency)}`);
      return;
    }
    showSnackbar(`${accountName} set to ${formatMoney(target, currency)}`, {
      label: 'Undo',
      onPress: () => deleteAdjustment(saved.id),
    });
  };

  return (
    <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
      <AppText variant="heading">Set balance</AppText>
      <AppText variant="small" color={t.c.textMuted}>
        DayBook says {accountName} has {formatMoney(now, currency)} today. Enter what you really have; the difference is saved as
        a correction, not as income or expense.
      </AppText>
      <View style={[styles.inputRow, { borderColor: error ? t.c.expense : t.c.border, borderRadius: t.radius.card }]}>
        <AppText variant="amount">
          <CurrencySign currency={currency} fontSize={t.type('amount').fontSize ?? 24} />
        </AppText>
        <TextInput
          value={text}
          onChangeText={(v) => {
            setText(normalizeAmountText(v, decimals));
            setError(null);
          }}
          autoFocus
          keyboardType="decimal-pad"
          inputMode="decimal"
          returnKeyType="done"
          onSubmitEditing={save}
          placeholder={(now / 10 ** decimals).toFixed(decimals)}
          placeholderTextColor={t.c.textFaint}
          selectionColor={t.c.primary}
          cursorColor={t.c.primary}
          accessibilityLabel={`New balance of ${accountName}`}
          style={[styles.input, t.type('amount'), { color: t.c.text }]}
        />
      </View>
      {error ? (
        <AppText variant="small" color={t.c.expense}>
          {error}
        </AppText>
      ) : null}
      <View style={styles.buttons}>
        <Pressable
          onPress={onDone}
          accessibilityRole="button"
          style={[styles.button, { backgroundColor: t.c.bg, borderRadius: t.radius.pill }]}
        >
          <AppText variant="label">Cancel</AppText>
        </Pressable>
        <Pressable
          onPress={save}
          accessibilityRole="button"
          style={[styles.button, { backgroundColor: t.c.ink, borderRadius: t.radius.pill }]}
        >
          <AppText variant="label" color={t.c.onInk}>
            Save
          </AppText>
        </Pressable>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  center: { alignItems: 'center', justifyContent: 'center', gap: 16, padding: 20 },
  pill: { alignSelf: 'stretch', height: 56, alignItems: 'center', justifyContent: 'center' },
  content: { paddingHorizontal: 20, gap: 16 },
  header: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  badge: { width: 40, height: 40, alignItems: 'center', justifyContent: 'center' },
  grow: { flex: 1 },
  bold: { fontWeight: '700' },
  card: { padding: 18, gap: 10 },
  stats: { flexDirection: 'row', gap: 12 },
  stat: { flex: 1, gap: 4 },
  statLabel: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  dot: { width: 8, height: 8, borderRadius: 4 },
  actions: { flexDirection: 'row', gap: 8, marginTop: 4 },
  outline: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
    height: 44,
    borderWidth: 1,
  },
  list: { gap: 12 },
  centerText: { textAlign: 'center' },
  dayCard: { paddingHorizontal: 18, paddingVertical: 12 },
  dayHead: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', paddingBottom: 8 },
  entry: { flexDirection: 'row', alignItems: 'center', gap: 12, paddingVertical: 10, borderTopWidth: StyleSheet.hairlineWidth },
  rowIcon: { width: 36, height: 36, alignItems: 'center', justifyContent: 'center' },
  inputRow: { flexDirection: 'row', alignItems: 'center', gap: 6, borderWidth: 1, paddingHorizontal: 14, height: 60 },
  input: { flex: 1, minWidth: 0, padding: 0, minHeight: 44, outlineWidth: 0 },
  buttons: { flexDirection: 'row', gap: 10 },
  button: { flex: 1, height: 48, alignItems: 'center', justifyContent: 'center' },
});
