import { router } from 'expo-router';
import { useCallback, useState } from 'react';
import { Pressable, ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { Icon } from '@/components/Icon';
import { AppText } from '@/components/AppText';
import { CategoryIcon } from '@/components/CategoryIcon';
import { Tabs } from '@/components/home/Tabs';
import { IconButton } from '@/components/IconButton';
import { showSnackbar } from '@/components/Snackbar';
import { CategoryError, type CategoryRow, type CategoryType, listCategories, moveCategory, restoreCategory } from '@/db/categories';
import { useLiveQuery } from '@/db/live';
import { useTheme } from '@/theme/ThemeProvider';

const TYPE_TABS: { key: CategoryType; label: string }[] = [
  { key: 'EXPENSE', label: 'Expense' },
  { key: 'INCOME', label: 'Income' },
];

const entriesLabel = (n: number) => (n === 0 ? 'Not used yet' : n === 1 ? '1 entry' : `${n} entries`);

export default function CategoriesScreen() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  const [type, setType] = useState<CategoryType>('EXPENSE');
  const [reordering, setReordering] = useState(false);
  const [showArchived, setShowArchived] = useState(false);

  const load = useCallback(() => listCategories(type), [type]);
  const { active, archived } = useLiveQuery(['categories', 'entries'], load);

  function restore(c: CategoryRow) {
    try {
      restoreCategory(c.id);
      showSnackbar(`${c.name} is back in the list`);
    } catch (e) {
      // Short enough for the two-line snackbar on a small phone.
      showSnackbar(
        e instanceof CategoryError && e.duplicateOf
          ? `"${e.duplicateOf}" is in use. Open the archived one to rename it.`
          : e instanceof CategoryError
            ? e.message
            : "Couldn't restore it.",
      );
    }
  }

  return (
    <View style={[styles.root, { backgroundColor: t.c.bg }]}>
      <View style={[styles.header, { paddingTop: insets.top + 12, paddingHorizontal: 20, paddingBottom: 8 }]}>
        <IconButton icon="arrow-left" label="Back" onPress={() => router.back()} />
        <AppText variant="heading" accessibilityRole="header" style={styles.grow}>
          Categories
        </AppText>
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
      </View>
      <ScrollView contentContainerStyle={[styles.content, { paddingTop: 4, paddingBottom: insets.bottom + 110 }]}>
        <Tabs
          tabs={TYPE_TABS}
          value={type}
          onChange={(k) => {
            setType(k);
            setShowArchived(false);
          }}
        />

        <AppText variant="small" color={t.c.textMuted}>
          {reordering
            ? 'Move categories up or down. The Add sheet shows them in this order.'
            : 'Tap a category to change its name, icon or colour.'}
        </AppText>

        <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
          {active.map((c, i) => {
            const divider = i > 0 && { borderTopWidth: StyleSheet.hairlineWidth, borderTopColor: t.c.border };
            const info = (
              <>
                <CategoryIcon icon={c.icon} isEmoji={c.isEmoji} color={c.color} size={40} />
                <View style={styles.grow}>
                  <AppText variant="label" numberOfLines={1} style={styles.bold}>
                    {c.name}
                  </AppText>
                  <AppText variant="small" color={t.c.textMuted}>
                    {entriesLabel(c.entryCount)}
                  </AppText>
                </View>
              </>
            );
            // Reorder mode: a plain row, so the arrow buttons are separate
            // buttons (inside a labelled button TalkBack would read the row as one item).
            if (reordering) {
              return (
                <View key={c.id} style={[styles.row, divider]}>
                  {info}
                  <View style={styles.arrows}>
                    <IconButton icon="arrow-up" label={`Move ${c.name} up`} size={40} disabled={i === 0} onPress={() => moveCategory(c.id, -1)} />
                    <IconButton
                      icon="arrow-down"
                      label={`Move ${c.name} down`}
                      size={40}
                      disabled={i === active.length - 1}
                      onPress={() => moveCategory(c.id, 1)}
                    />
                  </View>
                </View>
              );
            }
            return (
              <Pressable
                key={c.id}
                onPress={() => router.push({ pathname: '/category/[id]', params: { id: String(c.id) } })}
                accessibilityRole="button"
                accessibilityLabel={`${c.name}, ${entriesLabel(c.entryCount)}`}
                android_ripple={{ color: t.c.border }}
                style={[styles.row, divider]}
              >
                {info}
                <Icon name="chevron-right" size={22} color={t.c.textFaint} />
              </Pressable>
            );
          })}
        </View>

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
                  Hidden from the Add sheet. Old entries still show them.
                </AppText>
                {archived.map((c) => (
                  <View key={c.id} style={[styles.row, { borderTopWidth: StyleSheet.hairlineWidth, borderTopColor: t.c.border }]}>
                    <View style={styles.faded}>
                      <CategoryIcon icon={c.icon} isEmoji={c.isEmoji} color={c.color} size={40} />
                    </View>
                    <Pressable
                      style={styles.grow}
                      onPress={() => router.push({ pathname: '/category/[id]', params: { id: String(c.id) } })}
                      accessibilityRole="button"
                      accessibilityLabel={`${c.name}, archived, ${entriesLabel(c.entryCount)}`}
                    >
                      <AppText variant="label" numberOfLines={1}>
                        {c.name}
                      </AppText>
                      <AppText variant="small" color={t.c.textMuted}>
                        {entriesLabel(c.entryCount)}
                      </AppText>
                    </Pressable>
                    <Pressable
                      onPress={() => restore(c)}
                      accessibilityRole="button"
                      accessibilityLabel={`Restore ${c.name}`}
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
            onPress={() => router.push({ pathname: '/category-edit', params: { type } })}
            accessibilityRole="button"
            style={[styles.addBtn, { backgroundColor: t.c.ink, borderRadius: t.radius.pill }]}
          >
            <Icon name="plus" size={22} color={t.c.onInk} />
            <AppText variant="label" color={t.c.onInk} style={styles.bold}>
              New {type === 'EXPENSE' ? 'expense' : 'income'} category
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
  arrows: { flexDirection: 'row', gap: 6 },
  archivedWrap: { gap: 8 },
  archivedHeader: { flexDirection: 'row', alignItems: 'center', gap: 8, paddingVertical: 8 },
  archivedNote: { paddingHorizontal: 16, paddingTop: 12, paddingBottom: 4 },
  faded: { opacity: 0.55 },
  restoreBtn: { borderWidth: 1, paddingHorizontal: 14, height: 36, justifyContent: 'center' },
  bottom: { position: 'absolute', left: 0, right: 0, bottom: 0, paddingHorizontal: 20 },
  addBtn: { height: 56, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 8 },
});
