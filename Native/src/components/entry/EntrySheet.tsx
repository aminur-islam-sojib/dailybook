import * as Haptics from 'expo-haptics';
import { memo, useMemo, useRef, useState } from 'react';
import {
  Keyboard,
  Pressable,
  StyleSheet,
  useWindowDimensions,
  View,
} from 'react-native';

import { AccountChips } from '@/components/AccountChips';
import { Icon, type IconName } from '@/components/Icon';
import { AppText } from '@/components/AppText';
import { CategoryIcon } from '@/components/CategoryIcon';
import { IconButton } from '@/components/IconButton';
import { CurrencySign } from '@/components/Money';
import { showSnackbar } from '@/components/Snackbar';
import { defaultAccountId, pickerAccounts } from '@/db/accounts';
import { addEntry, deleteEntry, getEntry, lastUsedCategoryId, restoreEntry, revertEntry, updateEntry } from '@/db/entries';
import { activeCategories, getCategory } from '@/db/queries';
import type { Category, Entry } from '@/db/schema';
import { getCurrency } from '@/lib/currency';
import { formatDay, relativeDayLabel, today } from '@/lib/date';
import { pickDate } from '@/lib/pickDate';
import { hasOperator, MAX_EXPRESSION_LENGTH, normalizeAmountText } from '@/lib/keypad';
import { evaluateAmount, formatMoney, minorToExpression } from '@/lib/money';
import { useTheme } from '@/theme/ThemeProvider';

import { SheetTextInput } from './SheetTextInput';

type EntryType = 'EXPENSE' | 'INCOME';

export type EntrySheetRequest = { mode: 'add'; type: EntryType; currency: string } | { mode: 'edit'; id: number };

type Props = { request: EntrySheetRequest; onClose: () => void };

const NOTE_MAX = 200;

/** Everything the form starts with, worked out once when the sheet opens. */
function initialState(request: EntrySheetRequest) {
  if (request.mode === 'edit') {
    const entry = getEntry(request.id);
    const category = entry ? getCategory(entry.categoryId) : undefined;
    if (entry && category) {
      return {
        original: entry,
        type: category.type,
        currency: entry.currency,
        expr: minorToExpression(entry.amount, entry.currency),
        categoryId: entry.categoryId,
        accountId: entry.accountId,
        day: entry.epochDay,
        note: entry.note ?? '',
      };
    }
    return null; // deleted meanwhile
  }
  const type: EntryType = request.mode === 'add' ? request.type : 'EXPENSE';
  return {
    original: null as Entry | null,
    type,
    currency: request.mode === 'add' ? request.currency : 'BDT',
    expr: '',
    categoryId: lastUsedCategoryId(type) ?? activeCategories(type)[0]?.id ?? null,
    accountId: defaultAccountId(type),
    day: today(),
    note: '',
  };
}

/**
 * The Add / Edit entry sheet: amount (phone number keyboard), category, date,
 * note. The last-used category is preselected and the keyboard's ✓ key saves,
 * so a typical add is: open, type the amount, ✓.
 */
export const EntrySheet = memo(function EntrySheet({ request, onClose }: Props) {
  const [init] = useState(() => initialState(request));
  if (!init) return <MissingEntry onClose={onClose} />;
  return <EntryForm init={init} onClose={onClose} />;
});

function MissingEntry({ onClose }: { onClose: () => void }) {
  const t = useTheme();
  return (
    <View style={[styles.root, styles.missing]}>
      <AppText variant="heading">This entry no longer exists</AppText>
      <AppText color={t.c.textMuted}>It may have just been deleted.</AppText>
      <Pressable onPress={onClose} accessibilityRole="button" style={[styles.save, { borderRadius: t.radius.pill, backgroundColor: t.c.ink }]}>
        <AppText variant="heading" color={t.c.onInk}>
          Close
        </AppText>
      </Pressable>
    </View>
  );
}

function EntryForm({ init, onClose }: { init: NonNullable<ReturnType<typeof initialState>>; onClose: () => void }) {
  const t = useTheme();
  const { original, currency } = init;
  const { decimals } = getCurrency(currency);

  const [type, setType] = useState<EntryType>(init.type);
  const [expr, setExpr] = useState(init.expr);
  const [categoryId, setCategoryId] = useState<number | null>(init.categoryId);
  const [accountId, setAccountId] = useState(init.accountId);
  // Once the user picks an account, switching Expense/Income doesn't change it.
  const accountPicked = useRef(false);
  const [accounts] = useState(() => pickerAccounts(original?.accountId));
  const [day, setDay] = useState(init.day);
  const [note, setNote] = useState(init.note);
  // Only focus() is used. (The sheet input's ref type differs between Android and web.)
  const amountInput = useRef<{ focus: () => void } | null>(null);

  const cats = useMemo(() => {
    const list: Category[] = activeCategories(type);
    // An edited entry may use a category that has since been archived: still show it.
    if (original && !list.some((c) => c.id === original.categoryId)) {
      const c = getCategory(original.categoryId);
      if (c && c.type === type) list.unshift(c);
    }
    return list;
  }, [type, original]);

  const value = evaluateAmount(expr, currency);
  const canSave = value !== null && value > 0 && categoryId !== null;
  const accent = type === 'EXPENSE' ? t.c.primary : t.c.income;
  const amountSize = t.type('amountXL').fontSize ?? 32;

  function switchType(next: EntryType) {
    if (next === type) return;
    setType(next);
    setCategoryId(lastUsedCategoryId(next) ?? activeCategories(next)[0]?.id ?? null);
    if (!original && !accountPicked.current) setAccountId(defaultAccountId(next));
  }

  function pickAccount(id: number) {
    accountPicked.current = true;
    setAccountId(id);
  }

  function close() {
    Keyboard.dismiss();
    onClose();
  }

  function save() {
    if (!canSave || value === null || categoryId === null) return;
    const input = { categoryId, accountId, amount: value, currency, epochDay: day, note };
    const now = today();
    if (original) {
      updateEntry(original.id, input);
      showSnackbar('Changes saved', { label: 'Undo', onPress: () => revertEntry(original) });
    } else {
      const id = addEntry(input);
      const what = type === 'EXPENSE' ? 'Expense' : 'Income';
      const when = day === now ? '' : ` for ${formatDay(day, now)}`;
      const where = accounts.length > 1 ? ` · ${accounts.find((a) => a.id === accountId)?.name ?? ''}` : '';
      showSnackbar(`${what} of ${formatMoney(value, currency)} saved${when}${where}`, {
        label: 'Undo',
        onPress: () => deleteEntry(id),
      });
    }
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success).catch(() => {});
    close();
  }

  function remove() {
    if (!original) return;
    const removed = deleteEntry(original.id);
    if (removed) showSnackbar('Entry deleted', { label: 'Undo', onPress: () => restoreEntry(removed) });
    close();
  }

  function chooseDate() {
    Keyboard.dismiss();
    pickDate(day, setDay);
  }

  return (
    <View style={styles.root}>
      <View style={styles.header}>
        <TypeSwitch value={type} onChange={switchType} />
        {original ? <IconButton icon="trash-can-outline" label="Delete entry" onPress={remove} /> : null}
      </View>

      <Pressable
        onPress={() => amountInput.current?.focus()}
        style={[styles.amount, { borderColor: accent, borderRadius: t.radius.input, backgroundColor: t.c.surface }]}
      >
        <View style={styles.amountRow}>
          <AppText variant="amountXL" color={expr ? t.c.text : t.c.textFaint}>
            <CurrencySign currency={currency} fontSize={amountSize} />
          </AppText>
          <SheetTextInput
            ref={amountInput as never}
            value={expr}
            onChangeText={(text) => setExpr(normalizeAmountText(text, decimals))}
            // New entries start typing straight away; edits open with the keyboard closed.
            autoFocus={!original}
            keyboardType="decimal-pad"
            inputMode="decimal"
            returnKeyType="done"
            submitBehavior="submit"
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
        {hasOperator(expr) && value !== null ? (
          <AppText variant="small" color={value > 0 ? t.c.textMuted : t.c.expense}>
            = {formatMoney(value, currency)}
            {value > 0 ? '' : '  (must be more than zero)'}
          </AppText>
        ) : null}
      </Pressable>

      <AccountChips
        accounts={accounts}
        selectedId={accountId}
        onSelect={pickAccount}
        label={type === 'EXPENSE' ? 'Paid from' : 'Received in'}
      />

      <CategoryGrid categories={cats} selectedId={categoryId} onSelect={setCategoryId} />

      <View style={styles.chips}>
        {/* Dark when the entry isn't for today, so a back-dated entry stands out. */}
        <Chip icon="calendar-blank-outline" label={relativeDayLabel(day)} active={day !== today()} onPress={chooseDate} />
        <View style={[styles.noteChip, { borderRadius: t.radius.full, backgroundColor: t.c.surface }]}>
          <Icon name="note-text-outline" size={18} color={t.c.textMuted} />
          <SheetTextInput
            value={note}
            onChangeText={setNote}
            placeholder="Add note"
            placeholderTextColor={t.c.textMuted}
            maxLength={NOTE_MAX}
            returnKeyType="done"
            accessibilityLabel="Note"
            selectionColor={accent}
            cursorColor={accent}
            style={[styles.noteInput, t.type('label'), { color: t.c.text }]}
          />
        </View>
      </View>


      <Pressable
        disabled={!canSave}
        onPress={save}
        accessibilityRole="button"
        accessibilityState={{ disabled: !canSave }}
        style={[styles.save, { borderRadius: t.radius.pill, backgroundColor: canSave ? accent : t.c.surfaceSunken }]}
      >
        <AppText variant="heading" color={canSave ? t.c.onPrimary : t.c.textFaint}>
          {original ? 'Save changes' : 'Save'}
        </AppText>
      </Pressable>
    </View>
  );
}

function TypeSwitch({ value, onChange }: { value: EntryType; onChange: (v: EntryType) => void }) {
  const t = useTheme();
  const options: { key: EntryType; label: string; color: string }[] = [
    { key: 'EXPENSE', label: 'Expense', color: t.c.primary },
    { key: 'INCOME', label: 'Income', color: t.c.income },
  ];
  return (
    <View style={[styles.switch, { backgroundColor: t.c.surfaceSunken, borderRadius: t.radius.full }]} accessibilityRole="radiogroup">
      {options.map((o) => {
        const on = o.key === value;
        return (
          <Pressable
            key={o.key}
            onPress={() => onChange(o.key)}
            accessibilityRole="radio"
            accessibilityState={{ checked: on }}
            style={[styles.switchItem, { borderRadius: t.radius.full, backgroundColor: on ? o.color : 'transparent' }]}
          >
            <AppText variant="label" color={on ? t.c.onPrimary : t.c.textMuted} style={styles.bold}>
              {o.label}
            </AppText>
          </Pressable>
        );
      })}
    </View>
  );
}

const COLUMNS = 4;

/** Every category in a grid of 4 columns, as tall as it needs to be. */
function CategoryGrid({
  categories,
  selectedId,
  onSelect,
}: {
  categories: Category[];
  selectedId: number | null;
  onSelect: (id: number) => void;
}) {
  const t = useTheme();
  const { width } = useWindowDimensions();
  const cellWidth = Math.floor((Math.min(width, 520) - 40 + 8) / COLUMNS);

  if (categories.length === 0) {
    return (
      <AppText variant="small" color={t.c.textMuted}>
        No categories of this type yet.
      </AppText>
    );
  }
  return (
    <View style={styles.grid} accessibilityRole="radiogroup">
      {categories.map((c) => {
        const selected = c.id === selectedId;
        return (
          <Pressable
            key={c.id}
            onPress={() => onSelect(c.id)}
            accessibilityRole="radio"
            accessibilityState={{ checked: selected }}
            accessibilityLabel={c.name}
            style={[styles.cat, { width: cellWidth }, selected && { backgroundColor: t.c.surfaceSunken, borderRadius: t.radius.tile }]}
          >
            <View style={[styles.ring, { borderColor: selected ? c.color : 'transparent', borderRadius: t.radius.tile + 3 }]}>
              <CategoryIcon icon={c.icon} isEmoji={c.isEmoji} color={c.color} size={38} />
            </View>
            <AppText variant="small" numberOfLines={1} style={selected ? styles.bold : null}>
              {c.name}
            </AppText>
          </Pressable>
        );
      })}
    </View>
  );
}

function Chip({
  icon,
  label,
  active,
  muted,
  grow,
  onPress,
}: {
  icon: IconName;
  label: string;
  active: boolean;
  muted?: boolean;
  grow?: boolean;
  onPress: () => void;
}) {
  const t = useTheme();
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="button"
      style={[
        styles.chip,
        grow && styles.grow,
        { borderRadius: t.radius.full, backgroundColor: active ? t.c.ink : t.c.surface },
      ]}
    >
      <Icon name={icon} size={18} color={active ? t.c.onInk : t.c.textMuted} />
      <AppText variant="label" numberOfLines={1} style={styles.shrink} color={active ? t.c.onInk : muted ? t.c.textMuted : t.c.text}>
        {label}
      </AppText>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  root: { paddingHorizontal: 20, paddingTop: 4, gap: 12 },
  header: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  switch: { flexDirection: 'row', padding: 4 },
  switchItem: { paddingHorizontal: 18, height: 38, justifyContent: 'center' },
  bold: { fontWeight: '700' },
  amount: { borderWidth: 2, paddingHorizontal: 18, paddingVertical: 8, minHeight: 66, justifyContent: 'center' },
  grid: { flexDirection: 'row', flexWrap: 'wrap', marginHorizontal: -4 },
  cat: { alignItems: 'center', justifyContent: 'center', gap: 2, paddingHorizontal: 2, paddingVertical: 4 },
  ring: { borderWidth: 2, padding: 1 },
  chips: { flexDirection: 'row', gap: 8 },
  chip: { flexDirection: 'row', alignItems: 'center', gap: 6, paddingHorizontal: 14, height: 38 },
  grow: { flex: 1 },
  shrink: { flexShrink: 1 },
  amountRow: { flexDirection: 'row', alignItems: 'center' },
  // minWidth 0 lets the inputs shrink to their row (a browser input is ~20 characters wide by default).
  amountInput: { flex: 1, minWidth: 0, padding: 0, marginLeft: 2, minHeight: 44, outlineWidth: 0 },
  noteChip: { flex: 1, flexDirection: 'row', alignItems: 'center', gap: 6, paddingLeft: 14, paddingRight: 8, height: 38 },
  noteInput: { flex: 1, minWidth: 0, padding: 0, height: 38, outlineWidth: 0 },
  save: { height: 54, alignItems: 'center', justifyContent: 'center' },
  missing: { paddingVertical: 16 },
});
