import { router } from 'expo-router';
import { memo, useCallback, useMemo } from 'react';
import { StyleSheet, View } from 'react-native';
// The gesture library's Pressable knows when a swipe started, so a swipe never also counts as a tap.
import { Pressable } from 'react-native-gesture-handler';
import Swipeable from 'react-native-gesture-handler/ReanimatedSwipeable';

import { Icon } from '@/components/Icon';
import { AppText } from '@/components/AppText';
import { CategoryIcon } from '@/components/CategoryIcon';
import { Money } from '@/components/Money';
import { showSnackbar } from '@/components/Snackbar';
import { deleteTransfer, restoreTransfer } from '@/db/accounts';
import { deleteEntry, restoreEntry } from '@/db/entries';
import { useLiveQuery } from '@/db/live';
import {
  closingBalances,
  hasSeveralAccounts,
  RECENT_DAYS,
  recentEntries,
  type RecentTransfer,
  recentTransfers,
} from '@/db/queries';
import { relativeDayLabel } from '@/lib/date';
import { useTheme } from '@/theme/ThemeProvider';

/** `end`: the last day shown (today, or the last day of a past month being viewed). */
type Props = {
  currency: string;
  end: number;
  today: number;
  onEdit: (id: number) => void;
};

type Row = ReturnType<typeof recentEntries>[number];
type Item = { kind: 'entry'; row: Row } | { kind: 'transfer'; row: RecentTransfer };
type Day = { day: number; spent: number; items: Item[] };

/** Newest first; a transfer sorts above its fee (same moment). */
function byTime(a: Item, b: Item) {
  return (
    b.row.epochDay - a.row.epochDay || b.row.at - a.row.at || (a.kind === 'transfer' ? -1 : 0) - (b.kind === 'transfer' ? -1 : 0)
  );
}

function removeTransferWithUndo(id: number) {
  const removed = deleteTransfer(id);
  if (removed) showSnackbar('Transfer deleted', { label: 'Undo', onPress: () => restoreTransfer(removed) });
}

function removeWithUndo(id: number) {
  const removed = deleteEntry(id);
  if (removed)
    showSnackbar('Entry deleted', {
      label: 'Undo',
      onPress: () => restoreEntry(removed),
    });
}

/** The last 7 days' entries, grouped by day, each day with what was spent and the balance at its end. Tap to edit, swipe left to delete. */
export const RecentList = memo(function RecentList({ currency, end, today, onEdit }: Props) {
  const t = useTheme();
  const load = useCallback(() => recentEntries(currency, end), [currency, end]);
  const rows = useLiveQuery(['entries', 'categories', 'accounts'], load);
  const loadTransfers = useCallback(() => recentTransfers(currency, end), [currency, end]);
  const moves = useLiveQuery(['transfers', 'accounts'], loadTransfers);
  const showAccount = useLiveQuery(['accounts'], hasSeveralAccounts);
  const loadBalances = useCallback(() => closingBalances(currency, { start: end - RECENT_DAYS + 1, end }), [currency, end]);
  const balances = useLiveQuery(['entries', 'categories', 'loan_entries', 'adjustments'], loadBalances);

  const days = useMemo(() => {
    const items: Item[] = [
      ...rows.map((row) => ({ kind: 'entry' as const, row })),
      ...moves.map((row) => ({ kind: 'transfer' as const, row })),
    ].sort(byTime);
    const groups: Day[] = [];
    for (const it of items) {
      let g = groups.at(-1);
      if (!g || g.day !== it.row.epochDay) groups.push((g = { day: it.row.epochDay, spent: 0, items: [] }));
      g.items.push(it);
      if (it.kind === 'entry' && it.row.type === 'EXPENSE') g.spent += it.row.amount;
    }
    return groups;
  }, [rows, moves]);

  if (days.length === 0) return null;

  return (
    <View style={styles.wrap}>
      <View style={styles.title}>
        <AppText variant="heading">Recent</AppText>
        <AppText variant="small" color={t.c.textMuted}>
          Last {RECENT_DAYS} days
        </AppText>
      </View>
      {days.map((g) => (
        <View key={g.day} style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
          <View style={[styles.dayRow, { borderBottomColor: t.c.border }]}>
            <AppText variant="label" style={styles.grow}>
              {relativeDayLabel(g.day, today)}
            </AppText>
            <View style={styles.dayTotals}>
              <AppText variant="small" color={t.c.textMuted}>
                Spent <Money minor={g.spent} currency={currency} variant="small" color={t.c.expense} style={styles.bold} />
              </AppText>
              <AppText variant="small" color={t.c.textMuted}>
                Balance{' '}
                <Money
                  minor={balances.get(g.day) ?? 0}
                  currency={currency}
                  variant="small"
                  color={t.c.text}
                  style={styles.bold}
                />
              </AppText>
            </View>
          </View>
          {g.items.map((it) =>
            it.kind === 'entry' ? (
              <EntryRow key={`e${it.row.id}`} row={it.row} currency={currency} showAccount={showAccount} onEdit={onEdit} />
            ) : (
              <TransferRow key={`t${it.row.id}`} row={it.row} currency={currency} />
            ),
          )}
        </View>
      ))}
    </View>
  );
});

const EntryRow = memo(function EntryRow({
  row: r,
  currency,
  showAccount,
  onEdit,
}: {
  row: Row;
  currency: string;
  showAccount: boolean;
  onEdit: (id: number) => void;
}) {
  const t = useTheme();
  const income = r.type === 'INCOME';
  // "bKash · Lunch with Rony": where the money went, then the note.
  const detail = [showAccount ? r.accountName : null, r.note].filter(Boolean).join(' · ');
  return (
    <Swipeable
      friction={1.5}
      rightThreshold={80}
      overshootRight={false}
      onSwipeableOpen={() => removeWithUndo(r.id)}
      renderRightActions={() => (
        <View style={[styles.deleteAction, { backgroundColor: t.c.expense, borderRadius: t.radius.tile }]}>
          <Icon name="trash-can-outline" size={22} color={t.c.onPrimary} />
          <AppText variant="small" color={t.c.onPrimary} style={styles.bold}>
            Delete
          </AppText>
        </View>
      )}
    >
      <Pressable
        onPress={() => onEdit(r.id)}
        accessibilityRole="button"
        accessibilityHint="Opens the entry to edit it. Swipe left to delete."
        accessibilityActions={[{ name: 'delete', label: 'Delete' }]}
        onAccessibilityAction={(e) => {
          if (e.nativeEvent.actionName === 'delete') removeWithUndo(r.id);
        }}
        android_ripple={{ color: t.c.border }}
        style={[styles.row, { backgroundColor: t.c.surface }]}
      >
        <CategoryIcon icon={r.icon} isEmoji={r.isEmoji} color={r.color} size={40} />
        <View style={styles.grow}>
          <AppText variant="label" numberOfLines={1}>
            {r.categoryName}
          </AppText>
          {detail ? (
            <AppText variant="small" color={t.c.textMuted} numberOfLines={1}>
              {detail}
            </AppText>
          ) : null}
        </View>
        <Money
          minor={income ? r.amount : -r.amount}
          currency={currency}
          variant="label"
          sign="always"
          color={income ? t.c.income : t.c.text}
          style={styles.bold}
        />
      </Pressable>
    </Swipeable>
  );
});

/** "bKash → Cash": grey, no sign, because it doesn't change the total. */
const TransferRow = memo(function TransferRow({ row: r, currency }: { row: RecentTransfer; currency: string }) {
  const t = useTheme();
  return (
    <Swipeable
      friction={1.5}
      rightThreshold={80}
      overshootRight={false}
      onSwipeableOpen={() => removeTransferWithUndo(r.id)}
      renderRightActions={() => (
        <View style={[styles.deleteAction, { backgroundColor: t.c.expense, borderRadius: t.radius.tile }]}>
          <Icon name="trash-can-outline" size={22} color={t.c.onPrimary} />
          <AppText variant="small" color={t.c.onPrimary} style={styles.bold}>
            Delete
          </AppText>
        </View>
      )}
    >
      <Pressable
        onPress={() => router.push({ pathname: '/transfer', params: { id: String(r.id) } })}
        accessibilityRole="button"
        accessibilityLabel={`Transfer, ${r.fromName} to ${r.toName}`}
        accessibilityHint="Opens the transfer to edit it. Swipe left to delete."
        accessibilityActions={[{ name: 'delete', label: 'Delete' }]}
        onAccessibilityAction={(e) => {
          if (e.nativeEvent.actionName === 'delete') removeTransferWithUndo(r.id);
        }}
        android_ripple={{ color: t.c.border }}
        style={[styles.row, { backgroundColor: t.c.surface }]}
      >
        <View style={[styles.moveIcon, { backgroundColor: t.c.surfaceSunken, borderRadius: t.radius.tile }]}>
          <Icon name="swap-vertical" size={22} color={t.c.textMuted} />
        </View>
        <View style={styles.grow}>
          <AppText variant="label" numberOfLines={1}>
            {r.fromName} → {r.toName}
          </AppText>
          <AppText variant="small" color={t.c.textMuted} numberOfLines={1}>
            {r.note ? `Transfer · ${r.note}` : 'Transfer'}
          </AppText>
        </View>
        <Money minor={r.amount} currency={currency} variant="label" color={t.c.textMuted} style={styles.bold} />
      </Pressable>
    </Swipeable>
  );
});

const styles = StyleSheet.create({
  wrap: { gap: 10 },
  card: { padding: 16, gap: 6, overflow: 'hidden' },
  title: {
    flexDirection: 'row',
    alignItems: 'baseline',
    justifyContent: 'space-between',
  },
  dayRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    paddingBottom: 8,
    marginBottom: 2,
    borderBottomWidth: StyleSheet.hairlineWidth,
  },
  dayTotals: { alignItems: 'flex-end' },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
    paddingVertical: 4,
  },
  deleteAction: {
    width: 96,
    marginLeft: 8,
    alignItems: 'center',
    justifyContent: 'center',
    gap: 2,
  },
  grow: { flex: 1 },
  bold: { fontWeight: '700' },
  moveIcon: { width: 40, height: 40, alignItems: 'center', justifyContent: 'center' },
});
