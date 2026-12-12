import * as DocumentPicker from 'expo-document-picker';
import { router } from 'expo-router';
import { useMemo, useState } from 'react';
import { ActivityIndicator, Pressable, ScrollView, StyleSheet, Switch, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { Icon } from '@/components/Icon';
import { AppText } from '@/components/AppText';
import { ChoiceRow } from '@/components/ChoiceRow';
import { IconButton } from '@/components/IconButton';
import { Money } from '@/components/Money';
import { PillButton } from '@/components/PillButton';
import { sqlite } from '@/db/client';
import { expoExecutor } from '@/db/executor';
import { type ImportMode, type ImportResult, importRows } from '@/db/importBackup';
import { useLiveQuery } from '@/db/live';
import { entryCount } from '@/db/queries';
import { buildImportRows, type CoinPieBackup, parseCoinPieBackup, summarizeBackup } from '@/lib/coinpie';
import { formatRange } from '@/lib/date';
import { readPickedFile } from '@/lib/readPickedFile';
import { useSetting } from '@/storage/settings';
import { useTheme } from '@/theme/ThemeProvider';

type Step =
  | { kind: 'pick'; error?: string }
  | { kind: 'reading' }
  | { kind: 'preview'; backup: CoinPieBackup; fileName: string }
  | { kind: 'done'; result: ImportResult; mode: ImportMode };

export default function ImportScreen() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  const [step, setStep] = useState<Step>({ kind: 'pick' });

  async function pick() {
    const res = await DocumentPicker.getDocumentAsync({ type: '*/*', copyToCacheDirectory: true, multiple: false });
    const asset = res.canceled ? undefined : res.assets[0];
    if (!asset) return;
    setStep({ kind: 'reading' });
    try {
      const parsed = parseCoinPieBackup(await readPickedFile(asset));
      setStep(parsed.ok ? { kind: 'preview', backup: parsed.backup, fileName: asset.name } : { kind: 'pick', error: parsed.error });
    } catch {
      setStep({ kind: 'pick', error: "Couldn't read that file. Try picking it again." });
    }
  }

  return (
    <View style={[styles.root, { backgroundColor: t.c.bg }]}>
      <View style={[styles.header, { paddingTop: insets.top + 12, paddingHorizontal: 20, paddingBottom: 8 }]}>
        <IconButton icon="arrow-left" label="Back" onPress={() => router.back()} />
        <AppText variant="heading" accessibilityRole="header">
          Import CoinPie backup
        </AppText>
      </View>
      <ScrollView contentContainerStyle={[styles.content, { paddingTop: 4, paddingBottom: insets.bottom + 32 }]}>
        {step.kind === 'pick' ? <PickStep error={step.error} onPick={pick} /> : null}
        {step.kind === 'reading' ? <ActivityIndicator color={t.c.primary} style={{ marginTop: 40 }} /> : null}
        {step.kind === 'preview' ? (
          <PreviewStep
            backup={step.backup}
            fileName={step.fileName}
            onCancel={() => setStep({ kind: 'pick' })}
            onDone={(result, mode) => setStep({ kind: 'done', result, mode })}
          />
        ) : null}
        {step.kind === 'done' ? <DoneStep result={step.result} mode={step.mode} /> : null}
      </ScrollView>
    </View>
  );
}

function PickStep({ error, onPick }: { error?: string; onPick: () => void }) {
  const t = useTheme();
  return (
    <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
      <Icon name="file-upload-outline" size={40} color={t.c.primary} />
      <AppText>
        In CoinPie, open the menu and choose Back up data. Save the file to your phone, then pick it here. Nothing
        changes until you confirm.
      </AppText>
      {error ? (
        <View style={[styles.error, { backgroundColor: t.c.surfaceSunken, borderRadius: t.radius.tile }]}>
          <Icon name="alert-circle-outline" size={20} color={t.c.expense} />
          <AppText variant="label" style={{ flex: 1 }}>
            {error}
          </AppText>
        </View>
      ) : null}
      <PillButton label="Choose backup file" icon="folder-open-outline" onPress={onPick} />
    </View>
  );
}

function PreviewStep({
  backup,
  fileName,
  onCancel,
  onDone,
}: {
  backup: CoinPieBackup;
  fileName: string;
  onCancel: () => void;
  onDone: (r: ImportResult, mode: ImportMode) => void;
}) {
  const t = useTheme();
  const [currency] = useSetting('mainCurrency');
  const summary = useMemo(() => summarizeBackup(backup), [backup]);
  const existing = useLiveQuery(['entries'], entryCount);
  const [mergePeople, setMergePeople] = useState(true);
  const [keepLoanCat, setKeepLoanCat] = useState(true);
  const [mode, setMode] = useState<ImportMode>(existing > 0 ? 'merge' : 'replace');
  const [error, setError] = useState<string | null>(null);

  const entriesToImport = summary.entries - (keepLoanCat ? 0 : summary.loanCategoryEntries.count);

  function run() {
    try {
      const rows = buildImportRows(backup, { mergeSameNamePeople: mergePeople, keepLoanCategoryEntries: keepLoanCat, currency });
      onDone(importRows(expoExecutor(sqlite), rows, mode), mode);
    } catch (e) {
      setError(`Import failed and nothing was changed. ${e instanceof Error ? e.message : ''}`);
    }
  }

  return (
    <>
      <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
        <AppText variant="small" color={t.c.textMuted} numberOfLines={1}>
          {fileName}
        </AppText>
        <View style={styles.stats}>
          <Stat value={summary.entries} label="entries" />
          <Stat value={summary.categories} label="categories" />
          <Stat value={summary.people} label="people" />
          <Stat value={summary.loans} label="loans" />
        </View>
        {summary.firstDay !== null && summary.lastDay !== null ? (
          <AppText color={t.c.textMuted}>{formatRange({ start: summary.firstDay, end: summary.lastDay })}</AppText>
        ) : null}
        <View style={styles.totals}>
          <View style={{ flex: 1 }}>
            <AppText variant="small" color={t.c.textMuted}>
              Income
            </AppText>
            <Money minor={summary.incomeTotal} currency={currency} variant="amount" color={t.c.income} />
          </View>
          <View style={{ flex: 1 }}>
            <AppText variant="small" color={t.c.textMuted}>
              Expenses
            </AppText>
            <Money minor={summary.expenseTotal} currency={currency} variant="amount" />
          </View>
        </View>
        <AppText variant="small" color={t.c.textMuted}>
          CoinPie has no currencies, so every amount comes in as {currency}.
        </AppText>
      </View>

      {summary.duplicatePeople.length > 0 ? (
        <ToggleRow
          title="Merge people with the same name"
          detail={`${summary.duplicatePeople.map((d) => `${d.name} (${d.count})`).join(', ')} will become one person with one balance.`}
          value={mergePeople}
          onChange={setMergePeople}
        />
      ) : null}

      {summary.loanCategoryEntries.count > 0 ? (
        <ToggleRow
          title={'Keep "Loan" category entries'}
          detail={`${summary.loanCategoryEntries.count === 1 ? '1 entry was' : `${summary.loanCategoryEntries.count} entries were`} filed as a Loan expense. Keep them as expenses, or leave them out if you now track them in Lend & Borrow.`}
          value={keepLoanCat}
          onChange={setKeepLoanCat}
        />
      ) : null}

      <View style={{ gap: 8 }}>
        <AppText variant="label" color={t.c.textMuted}>
          {existing > 0 ? `You already have ${existing} entries in DayBook` : 'DayBook is empty'}
        </AppText>
        <ChoiceRow
          selected={mode === 'merge'}
          title="Add to my data"
          detail="Keeps what you have. Entries already imported are skipped."
          onPress={() => setMode('merge')}
        />
        <ChoiceRow
          selected={mode === 'replace'}
          title="Replace my data"
          detail="Deletes all entries, categories and loans in DayBook first."
          onPress={() => setMode('replace')}
        />
      </View>

      {error ? (
        <AppText variant="label" color={t.c.expense}>
          {error}
        </AppText>
      ) : null}

      <PillButton label={`Import ${entriesToImport} ${entriesToImport === 1 ? 'entry' : 'entries'}`} icon="check" onPress={run} />
      <Pressable onPress={onCancel} accessibilityRole="button" style={styles.textBtn}>
        <AppText variant="label" color={t.c.textMuted}>
          Pick a different file
        </AppText>
      </Pressable>
    </>
  );
}

function DoneStep({ result, mode }: { result: ImportResult; mode: ImportMode }) {
  const t = useTheme();
  const lines = [
    `${result.entriesAdded} entries added`,
    `${result.categoriesAdded} new categories${result.categoriesMatched ? `, ${result.categoriesMatched} matched yours` : ''}`,
    `${result.peopleAdded} people and ${result.loansAdded} loan records`,
  ];
  if (mode === 'merge' && result.duplicatesSkipped) lines.push(`${result.duplicatesSkipped} already here, skipped`);
  return (
    <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
      <Icon name="check-circle" size={44} color={t.c.income} />
      <AppText variant="heading">Import finished</AppText>
      {lines.map((l) => (
        <AppText key={l} color={t.c.textMuted}>
          {l}
        </AppText>
      ))}
      <PillButton label="Go to Home" icon="home-outline" onPress={() => router.dismissTo('/')} />
    </View>
  );
}

function Stat({ value, label }: { value: number; label: string }) {
  const t = useTheme();
  return (
    <View style={styles.stat}>
      <AppText variant="amount">{value}</AppText>
      <AppText variant="small" color={t.c.textMuted}>
        {label}
      </AppText>
    </View>
  );
}

function ToggleRow({ title, detail, value, onChange }: { title: string; detail: string; value: boolean; onChange: (v: boolean) => void }) {
  const t = useTheme();
  return (
    <View style={[styles.row, { backgroundColor: t.c.surface, borderRadius: t.radius.tile }]}>
      <View style={{ flex: 1, gap: 2 }}>
        <AppText variant="label" style={{ fontWeight: '700' }}>
          {title}
        </AppText>
        <AppText variant="small" color={t.c.textMuted}>
          {detail}
        </AppText>
      </View>
      <Switch
        value={value}
        onValueChange={onChange}
        accessibilityLabel={title}
        trackColor={{ true: t.c.primary, false: t.c.border }}
        thumbColor={t.c.surface}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: { paddingHorizontal: 20, gap: 16 },
  header: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  card: { padding: 20, gap: 12 },
  error: { flexDirection: 'row', gap: 8, padding: 12, alignItems: 'center' },
  stats: { flexDirection: 'row', justifyContent: 'space-between' },
  stat: { alignItems: 'center', minWidth: 64 },
  totals: { flexDirection: 'row', gap: 12 },
  row: { flexDirection: 'row', alignItems: 'center', gap: 12, padding: 14 },
  textBtn: { alignSelf: 'center', padding: 8 },
});
