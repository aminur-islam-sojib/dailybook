import { router, useLocalSearchParams } from 'expo-router';
import { useRef, useState } from 'react';
import {
  AccessibilityInfo,
  KeyboardAvoidingView,
  Pressable,
  ScrollView,
  type ScrollViewInstance,
  StyleSheet,
  TextInput,
  useWindowDimensions,
  View,
} from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { Icon, type IconName } from '@/components/Icon';
import { AppText } from '@/components/AppText';
import { CategoryIcon } from '@/components/CategoryIcon';
import { Tabs } from '@/components/home/Tabs';
import { IconButton } from '@/components/IconButton';
import { showSnackbar } from '@/components/Snackbar';
import {
  archiveCategory,
  CategoryError,
  type CategoryType,
  createCategory,
  deleteCategory,
  entryCountFor,
  restoreCategory,
  undeleteCategory,
  updateAndRestoreCategory,
  updateCategory,
} from '@/db/categories';
import { getCategory } from '@/db/queries';
import type { Category } from '@/db/schema';
import { CATEGORY_NAME_MAX, EMOJI_CHOICES, firstEmoji, searchIcons } from '@/lib/categoryIcons';
import { readableOn } from '@/lib/color';
import { categoryColorNames, categoryColors } from '@/theme/tokens';
import { useTheme } from '@/theme/ThemeProvider';

type IconTab = 'icons' | 'emoji';

/** Form start values, worked out once from the route params. */
function initial(params: { id?: string; type?: string }) {
  const id = params.id ? Number(params.id) : NaN;
  const existing: Category | undefined = Number.isInteger(id) ? getCategory(id) : undefined;
  if (existing) {
    return { existing, type: existing.type, name: existing.name, icon: existing.icon, isEmoji: existing.isEmoji, color: existing.color };
  }
  const type: CategoryType = params.type === 'INCOME' ? 'INCOME' : 'EXPENSE';
  return { existing: undefined, type, name: '', icon: 'tag', isEmoji: false, color: categoryColors[0] as string };
}

export default function CategoryEditScreen() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  const { width } = useWindowDimensions();
  const params = useLocalSearchParams<{ id?: string; type?: string }>();
  const [init] = useState(() => initial(params));
  const { existing } = init;
  const [usedBy] = useState(() => (existing ? entryCountFor(existing.id) : 0));
  const notFound = params.id !== undefined && !existing;

  const [type, setType] = useState<CategoryType>(init.type);
  const [name, setName] = useState(init.name);
  const [icon, setIcon] = useState(init.icon);
  const [isEmoji, setIsEmoji] = useState(init.isEmoji);
  const [color, setColor] = useState(init.color);
  const [tab, setTab] = useState<IconTab>(init.isEmoji ? 'emoji' : 'icons');
  const [search, setSearch] = useState('');
  const [emojiText, setEmojiText] = useState('');
  const [error, setError] = useState<string | null>(null);
  const scroller = useRef<ScrollViewInstance>(null);
  const iconSectionY = useRef(0);

  // Grid cell size: 6 per row on a phone, never tiny or huge.
  const contentWidth = Math.min(width, 560) - 40;
  const cell = Math.floor((contentWidth - 5 * 8) / 6);
  const colors = categoryColors.includes(init.color as (typeof categoryColors)[number])
    ? [...categoryColors]
    : [init.color, ...categoryColors]; // keep an imported colour that isn't in our palette

  /** Shows the problem above the Save button and reads it out to TalkBack users. */
  function fail(message: string) {
    setError(message);
    AccessibilityInfo.announceForAccessibility(message);
  }

  /** Keeps the search box and its results above the keyboard. */
  function showIconSection() {
    scroller.current?.scrollTo({ y: Math.max(0, iconSectionY.current - 8), animated: true });
  }

  function chooseIcon(next: string, emoji: boolean) {
    setIcon(next);
    setIsEmoji(emoji);
    setError(null);
  }

  function save() {
    const input = { name, icon, isEmoji, color };
    try {
      if (existing) updateCategory(existing.id, input);
      else createCategory(type, input);
      showSnackbar(existing ? 'Category saved' : `${name.trim()} added`);
      router.back();
    } catch (e) {
      fail(e instanceof CategoryError ? e.message : "Couldn't save the category.");
    }
  }

  function archiveOrDelete() {
    if (!existing) return;
    try {
      if (usedBy > 0) {
        archiveCategory(existing.id);
        showSnackbar(`${existing.name} archived`, {
          label: 'Undo',
          onPress: () => {
            try {
              restoreCategory(existing.id, existing.position);
            } catch {
              // A new category took the name meanwhile; it stays in Archived.
              showSnackbar(`Couldn't undo: "${existing.name}" is in use again.`);
            }
          },
        });
      } else {
        const removed = deleteCategory(existing.id);
        if (removed) showSnackbar(`${existing.name} deleted`, { label: 'Undo', onPress: () => undeleteCategory(removed) });
      }
      router.back();
    } catch (e) {
      fail(e instanceof CategoryError ? e.message : "Couldn't do that.");
    }
  }

  function restore() {
    if (!existing) return;
    try {
      // Saves what was changed here too, so a new name can fix a clash.
      updateAndRestoreCategory(existing.id, { name, icon, isEmoji, color });
      showSnackbar(`${name.trim()} is back in the list`);
      router.back();
    } catch (e) {
      fail(
        e instanceof CategoryError
          ? e.duplicateOf
            ? `"${e.duplicateOf}" is already in use. Change the name above, then tap Restore.`
            : e.message
          : "Couldn't restore it.",
      );
    }
  }

  if (notFound) {
    return (
      <View style={[styles.root, styles.center, { backgroundColor: t.c.bg }]}>
        <AppText variant="heading">This category no longer exists</AppText>
        <Pressable onPress={() => router.back()} accessibilityRole="button" style={[styles.save, styles.full, { backgroundColor: t.c.ink, borderRadius: t.radius.pill }]}>
          <AppText variant="heading" color={t.c.onInk}>
            Go back
          </AppText>
        </Pressable>
      </View>
    );
  }

  const icons = searchIcons(search);
  const archived = existing?.archivedAt != null;

  return (
    // The keyboard pushes the Save bar up and shrinks the scroll area, so nothing being typed is hidden.
    // The offset stops the nav-bar height being counted twice (the bar below already pads for it).
    <KeyboardAvoidingView behavior="padding" keyboardVerticalOffset={-insets.bottom} style={[styles.root, { backgroundColor: t.c.bg }]}>
      <View style={[styles.header, { paddingTop: insets.top + 12, paddingHorizontal: 20, paddingBottom: 8 }]}>
        <IconButton icon="arrow-left" label="Back" onPress={() => router.back()} />
        <AppText variant="heading" accessibilityRole="header">
          {existing ? 'Edit category' : 'New category'}
        </AppText>
      </View>
      <ScrollView
        ref={scroller}
        style={styles.root}
        keyboardShouldPersistTaps="handled"
        contentContainerStyle={[styles.content, { paddingTop: 4, paddingBottom: 24 }]}
      >
        {/* Live preview, as it will look in lists and the Add sheet. */}
        <View style={[styles.preview, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
          <CategoryIcon icon={icon} isEmoji={isEmoji} color={color} size={64} />
          <View style={styles.grow}>
            <AppText variant="heading" numberOfLines={1} color={name.trim() ? t.c.text : t.c.textFaint}>
              {name.trim() || 'Category name'}
            </AppText>
            <AppText variant="small" color={t.c.textMuted}>
              {type === 'EXPENSE' ? 'Expense' : 'Income'}
              {existing ? ` · ${usedBy === 1 ? '1 entry' : `${usedBy} entries`}` : ''}
              {archived ? ' · archived' : ''}
            </AppText>
          </View>
        </View>

        {!existing ? (
          <Tabs
            tabs={[
              { key: 'EXPENSE' as CategoryType, label: 'Expense' },
              { key: 'INCOME' as CategoryType, label: 'Income' },
            ]}
            value={type}
            onChange={setType}
          />
        ) : null}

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
            maxLength={Math.max(CATEGORY_NAME_MAX, init.name.length)}
            placeholder={type === 'EXPENSE' ? 'e.g. Groceries' : 'e.g. Bonus'}
            placeholderTextColor={t.c.textFaint}
            returnKeyType="done"
            accessibilityLabel="Category name"
            style={[styles.input, t.type('body'), { color: t.c.text, backgroundColor: t.c.surface, borderRadius: t.radius.tile }]}
          />
        </View>

        <View style={styles.section}>
          <AppText variant="label" color={t.c.textMuted}>
            Colour
          </AppText>
          <View style={styles.swatches} accessibilityRole="radiogroup">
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
                  {/* The thin outline keeps dark colours visible on the dark theme. */}
                  <View style={[styles.swatch, { backgroundColor: c, borderColor: t.c.textFaint }]}>
                    {on ? <Icon name="check" size={18} color={readableOn(c)} /> : null}
                  </View>
                </Pressable>
              );
            })}
          </View>
        </View>

        <View
          style={styles.section}
          onLayout={(e) => {
            iconSectionY.current = e.nativeEvent.layout.y;
          }}
        >
          <Tabs
            tabs={[
              { key: 'icons' as IconTab, label: 'Icons' },
              { key: 'emoji' as IconTab, label: 'Emoji' },
            ]}
            value={tab}
            onChange={setTab}
          />
          {tab === 'icons' ? (
            <>
              <View style={[styles.searchBox, { backgroundColor: t.c.surface, borderRadius: t.radius.tile }]}>
                <Icon name="magnify" size={20} color={t.c.textMuted} />
                <TextInput
                  value={search}
                  onChangeText={setSearch}
                  onFocus={showIconSection}
                  placeholder="Search icons (bus, rent, salary…)"
                  placeholderTextColor={t.c.textFaint}
                  accessibilityLabel="Search icons"
                  style={[styles.searchInput, t.type('label'), { color: t.c.text }]}
                />
              </View>
              <View style={styles.grid}>
                {icons.map((i) => {
                  const on = !isEmoji && icon === i.name;
                  return (
                    <Pressable
                      key={i.name}
                      onPress={() => chooseIcon(i.name, false)}
                      accessibilityRole="radio"
                      accessibilityState={{ checked: on }}
                      accessibilityLabel={i.label}
                      style={[
                        styles.cell,
                        {
                          width: cell,
                          height: cell,
                          borderRadius: t.radius.tile,
                          backgroundColor: on ? color : t.c.surface,
                          // The ring marks the choice even when the colour is close to the background.
                          borderWidth: 2,
                          borderColor: on ? t.c.text : 'transparent',
                        },
                      ]}
                    >
                      <Icon
                        name={i.name as IconName}
                        size={Math.round(cell * 0.46)}
                        color={on ? readableOn(color) : t.c.text}
                      />
                    </Pressable>
                  );
                })}
                {icons.length === 0 ? (
                  <AppText variant="small" color={t.c.textMuted}>
                    No icon matches “{search.trim()}”. Try another word, or use an emoji.
                  </AppText>
                ) : null}
              </View>
            </>
          ) : (
            <>
              <View style={[styles.searchBox, { backgroundColor: t.c.surface, borderRadius: t.radius.tile }]}>
                <Icon name="emoticon-outline" size={20} color={t.c.textMuted} />
                <TextInput
                  value={emojiText}
                  onChangeText={(v) => {
                    setEmojiText(v);
                    const e = firstEmoji(v);
                    if (e) chooseIcon(e, true);
                  }}
                  onFocus={showIconSection}
                  placeholder="Type or paste any emoji"
                  placeholderTextColor={t.c.textFaint}
                  accessibilityLabel="Type an emoji"
                  style={[styles.searchInput, t.type('label'), { color: t.c.text }]}
                />
              </View>
              <View style={styles.grid}>
                {EMOJI_CHOICES.map((e) => {
                  const on = isEmoji && icon === e;
                  return (
                    <Pressable
                      key={e}
                      onPress={() => chooseIcon(e, true)}
                      accessibilityRole="radio"
                      accessibilityState={{ checked: on }}
                      accessibilityLabel={e}
                      style={[
                        styles.cell,
                        {
                          width: cell,
                          height: cell,
                          borderRadius: t.radius.tile,
                          backgroundColor: t.c.surface,
                          borderWidth: 2,
                          borderColor: on ? t.c.text : 'transparent',
                        },
                      ]}
                    >
                      <AppText style={{ fontSize: Math.round(cell * 0.45), lineHeight: Math.round(cell * 0.6) }}>{e}</AppText>
                    </Pressable>
                  );
                })}
              </View>
            </>
          )}
        </View>

        {existing ? (
          <View style={[styles.danger, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
            {archived ? (
              <>
                <AppText variant="small" color={t.c.textMuted}>
                  Archived: hidden from the Add sheet. Its entries still show it.
                </AppText>
                <Pressable onPress={restore} accessibilityRole="button" style={[styles.dangerBtn, { borderColor: t.c.border, borderRadius: t.radius.pill }]}>
                  <Icon name="archive-arrow-up-outline" size={20} color={t.c.text} />
                  <AppText variant="label" style={styles.bold}>
                    Restore category
                  </AppText>
                </Pressable>
              </>
            ) : (
              <>
                <AppText variant="small" color={t.c.textMuted}>
                  {usedBy > 0
                    ? `Used by ${usedBy === 1 ? '1 entry' : `${usedBy} entries`}. Archiving hides it from the Add sheet; those entries keep it.`
                    : 'Not used by any entry, so it can be deleted.'}
                </AppText>
                <Pressable
                  onPress={archiveOrDelete}
                  accessibilityRole="button"
                  style={[styles.dangerBtn, { borderColor: t.c.expense, borderRadius: t.radius.pill }]}
                >
                  <Icon name={usedBy > 0 ? 'archive-outline' : 'trash-can-outline'} size={20} color={t.c.expense} />
                  <AppText variant="label" color={t.c.expense} style={styles.bold}>
                    {usedBy > 0 ? 'Archive category' : 'Delete category'}
                  </AppText>
                </Pressable>
              </>
            )}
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
            {existing ? 'Save changes' : 'Add category'}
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
  preview: { flexDirection: 'row', alignItems: 'center', gap: 16, padding: 16 },
  section: { gap: 10 },
  input: { height: 52, paddingHorizontal: 16 },
  swatches: { flexDirection: 'row', flexWrap: 'wrap', gap: 6 },
  swatchRing: { borderWidth: 2, borderRadius: 24, padding: 2 },
  swatch: { width: 36, height: 36, borderRadius: 18, alignItems: 'center', justifyContent: 'center', borderWidth: 1 },
  searchBox: { flexDirection: 'row', alignItems: 'center', gap: 8, paddingHorizontal: 14, height: 46 },
  searchInput: { flex: 1, minWidth: 0, padding: 0, height: 46 },
  grid: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  cell: { alignItems: 'center', justifyContent: 'center' },
  danger: { padding: 16, gap: 12 },
  dangerBtn: { flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 8, height: 48, borderWidth: 1.5 },
  bottom: { paddingHorizontal: 20, paddingTop: 10, gap: 8, borderTopWidth: StyleSheet.hairlineWidth },
  save: { height: 56, alignItems: 'center', justifyContent: 'center' },
});
