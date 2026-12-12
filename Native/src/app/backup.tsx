import * as DocumentPicker from 'expo-document-picker';
import { router } from 'expo-router';
import { type ReactNode, useCallback, useMemo, useState } from 'react';
import { AccessibilityInfo, ActivityIndicator, Platform, Pressable, ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { Icon, type IconName } from '@/components/Icon';
import { AppText } from '@/components/AppText';
import { IconButton } from '@/components/IconButton';
import { PillButton } from '@/components/PillButton';
import { showSnackbar } from '@/components/Snackbar';
import { createBackup, readLastBackup, recordBackup, restoreBackup, wipeAllData } from '@/db/backup';
import { db, sqlite } from '@/db/client';
import { expoExecutor } from '@/db/executor';
import { useLiveQuery } from '@/db/live';
import { entryCount } from '@/db/queries';
import { seedIfEmpty } from '@/db/seed';
import { type BackupSettings, backupFileName, type DaybookBackup, parseDaybookBackup, serializeBackup, summarizeBackup } from '@/lib/backup';
import { formatMoment, formatRange } from '@/lib/date';
import { readPickedFile } from '@/lib/readPickedFile';
import { saveBackupFile } from '@/lib/saveBackupFile';
import { getSetting, setSetting, useSetting } from '@/storage/settings';
import { useTheme } from '@/theme/ThemeProvider';

const executor = expoExecutor(sqlite);

function currentSettings(): Required<BackupSettings> {
  return { mainCurrency: getSetting('mainCurrency'), themeMode: getSetting('themeMode'), textScale: getSetting('textScale') };
}

function applySettings(s: BackupSettings) {
  if (s.mainCurrency) setSetting('mainCurrency', s.mainCurrency);
  if (s.themeMode) setSetting('themeMode', s.themeMode);
  if (s.textScale) setSetting('textScale', s.textScale);
}

function say(message: string) {
  AccessibilityInfo.announceForAccessibility(message);
}

type RestoreStep =
  | { kind: 'idle'; error?: string; coinPie?: boolean }
  | { kind: 'reading' }
  | { kind: 'preview'; backup: DaybookBackup; fileName: string }
  | { kind: 'done'; entries: number };

export default function BackupScreen() {
  const t = useTheme();
  const insets = useSafeAreaInsets();
  return (
    <View style={[styles.root, { backgroundColor: t.c.bg }]}>
      <View style={[styles.header, { paddingTop: insets.top + 12, paddingHorizontal: 20, paddingBottom: 8 }]}>
        <IconButton icon="arrow-left" label="Back" onPress={() => router.back()} />
        <AppText variant="heading" accessibilityRole="header">
          Back up & restore
        </AppText>
      </View>
      <ScrollView contentContainerStyle={[styles.content, { paddingTop: 4, paddingBottom: insets.bottom + 120 }]}>
        <BackupCard />
        <RestoreCard />
        <DeleteCard />
      </ScrollView>
    </View>
  );
}

/* ------------------------------------------------------------ Back up */

function BackupCard() {
  const t = useTheme();
  const [folder] = useSetting('backupFolder');
  const loadLast = useCallback(() => readLastBackup(executor), []);
  const last = useLiveQuery(['meta'], loadLast);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const android = Platform.OS === 'android';

  async function backUp(pickFolder: boolean) {
    setBusy(true);
    setError(null);
    try {
      const now = new Date();
      const backup = createBackup(executor, currentSettings(), now.getTime());
      const res = await saveBackupFile(serializeBackup(backup), backupFileName(now), folder, pickFolder);
      if (res.ok) {
        if (android) setSetting('backupFolder', res.folderUri);
        recordBackup(executor, { at: now.getTime(), fileName: res.fileName, folder: res.folder, entries: backup.entries.length });
        showSnackbar(`Saved ${res.fileName} in ${res.folder}`);
      } else if (!res.cancelled) {
        setError(res.error);
        say(res.error);
      }
    } catch (e) {
      const msg = `Backup failed. ${e instanceof Error ? e.message : ''}`.trim();
      setError(msg);
      say(msg);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card icon="content-save-outline" title="Back up">
      <AppText color={t.c.textMuted}>
        Saves everything (entries, categories, people, loans and settings) in one file. Copy it somewhere safe, like Google Drive
        or an email to yourself, so a lost phone doesn’t mean lost data.
      </AppText>
      <View style={[styles.status, { backgroundColor: t.c.surfaceSunken, borderRadius: t.radius.tile }]}>
        <Icon name={last ? 'check-circle-outline' : 'alert-circle-outline'} size={20} color={last ? t.c.income : t.c.expense} />
        <View style={{ flex: 1 }}>
          {last ? (
            <>
              <AppText variant="label">Last backup: {formatMoment(last.at)}</AppText>
              <AppText variant="small" color={t.c.textMuted}>
                {last.entries} {last.entries === 1 ? 'entry' : 'entries'} · saved in {last.folder}
              </AppText>
              <AppText variant="small" color={t.c.textMuted} numberOfLines={1} ellipsizeMode="middle">
                {last.fileName}
              </AppText>
            </>
          ) : (
            <AppText variant="label">No backup yet</AppText>
          )}
        </View>
      </View>
      {android && !folder ? (
        <AppText variant="small" color={t.c.textMuted}>
          You’ll pick a folder the first time. Download is a good choice; DayBook remembers it.
        </AppText>
      ) : null}
      {error ? <ErrorLine text={error} /> : null}
      <PillButton label="Back up now" icon="content-save-outline" busy={busy} onPress={() => backUp(false)} />
      {android && folder ? (
        <TextButton label="Save to a different folder" onPress={() => backUp(true)} disabled={busy} />
      ) : null}
    </Card>
  );
}

/* ------------------------------------------------------------ Restore */

function RestoreCard() {
  const [step, setStep] = useState<RestoreStep>({ kind: 'idle' });

  async function pick() {
    const res = await DocumentPicker.getDocumentAsync({ type: '*/*', copyToCacheDirectory: true, multiple: false });
    const asset = res.canceled ? undefined : res.assets[0];
    if (!asset) return;
    setStep({ kind: 'reading' });
    try {
      const parsed = parseDaybookBackup(await readPickedFile(asset));
      if (parsed.ok) {
        setStep({ kind: 'preview', backup: parsed.backup, fileName: asset.name });
      } else {
        setStep({ kind: 'idle', error: parsed.error, coinPie: parsed.coinPie });
        say(parsed.error);
      }
    } catch {
      const error = "Couldn't read that file. Try picking it again.";
      setStep({ kind: 'idle', error });
      say(error);
    }
  }

  return (
    <Card icon="backup-restore" title="Restore">
      {step.kind === 'idle' ? <RestoreIntro error={step.error} coinPie={step.coinPie} onPick={pick} /> : null}
      {step.kind === 'reading' ? <ActivityIndicator style={{ marginVertical: 16 }} /> : null}
      {step.kind === 'preview' ? (
        <RestorePreview
          backup={step.backup}
          fileName={step.fileName}
          onCancel={() => setStep({ kind: 'idle' })}
          onDone={(entries) => setStep({ kind: 'done', entries })}
          onError={(error) => setStep({ kind: 'idle', error })}
        />
      ) : null}
      {step.kind === 'done' ? <RestoreDone entries={step.entries} onAgain={() => setStep({ kind: 'idle' })} /> : null}
    </Card>
  );
}

function RestoreIntro({ error, coinPie, onPick }: { error?: string; coinPie?: boolean; onPick: () => void }) {
  const t = useTheme();
  return (
    <>
      <AppText color={t.c.textMuted}>
        Pick a DayBook backup file. You’ll see what’s in it before anything changes.
      </AppText>
      {error ? <ErrorLine text={error} /> : null}
      {coinPie ? <PillButton label="Open CoinPie import" icon="tray-arrow-down" onPress={() => router.push('/import')} /> : null}
      <PillButton label="Choose backup file" icon="folder-open-outline" tone="outline" onPress={onPick} />
    </>
  );
}

function RestorePreview({
  backup,
  fileName,
  onCancel,
  onDone,
  onError,
}: {
  backup: DaybookBackup;
  fileName: string;
  onCancel: () => void;
  onDone: (entries: number) => void;
  onError: (message: string) => void;
}) {
  const t = useTheme();
  const summary = useMemo(() => summarizeBackup(backup), [backup]);
  const existing = useLiveQuery(['entries'], entryCount);

  function run() {
    const before = createBackup(executor, {});
    const settingsBefore = currentSettings();
    try {
      restoreBackup(executor, backup);
    } catch (e) {
      const msg = `Restore failed and nothing was changed. ${e instanceof Error ? e.message : ''}`.trim();
      onError(msg);
      say(msg);
      return;
    }
    applySettings(backup.settings);
    onDone(summary.entries);
    showSnackbar('Backup restored', {
      label: 'Undo',
      onPress: () => {
        try {
          restoreBackup(executor, before);
          applySettings(settingsBefore);
          showSnackbar('Your earlier data is back');
        } catch {
          showSnackbar("Couldn't undo the restore");
        }
      },
    });
  }

  return (
    <>
      <View style={{ gap: 2 }}>
        <AppText variant="label" style={styles.bold} numberOfLines={1} ellipsizeMode="middle">
          {fileName}
        </AppText>
        {backup.exportedAt ? (
          <AppText variant="small" color={t.c.textMuted}>
            Made {formatMoment(backup.exportedAt)}
          </AppText>
        ) : null}
      </View>
      <View style={styles.stats}>
        <Stat value={summary.entries} label="entries" />
        <Stat value={summary.categories} label="categories" />
        <Stat value={summary.people} label="people" />
        <Stat value={summary.loans} label="loans" />
      </View>
      {summary.firstDay !== null && summary.lastDay !== null ? (
        <AppText variant="small" color={t.c.textMuted}>
          {formatRange({ start: summary.firstDay, end: summary.lastDay })}
          {summary.currencies.length ? ` · ${summary.currencies.join(', ')}` : ''}
        </AppText>
      ) : null}
      <View style={[styles.status, { backgroundColor: t.c.surfaceSunken, borderRadius: t.radius.tile }]}>
        <Icon name="alert-outline" size={20} color={t.c.expense} />
        <AppText variant="small" style={{ flex: 1 }}>
          {existing > 0
            ? `This replaces everything in DayBook now, including your ${existing} ${existing === 1 ? 'entry' : 'entries'}. Your settings come from the backup too.`
            : 'This replaces everything in DayBook now. Your settings come from the backup too.'}
        </AppText>
      </View>
      <PillButton label="Replace my data with this backup" icon="backup-restore" onPress={run} />
      <TextButton label="Cancel" onPress={onCancel} />
    </>
  );
}

function RestoreDone({ entries, onAgain }: { entries: number; onAgain: () => void }) {
  const t = useTheme();
  return (
    <>
      <View style={styles.doneRow}>
        <Icon name="check-circle" size={28} color={t.c.income} />
        <AppText variant="label" style={[styles.bold, { flex: 1 }]}>
          Restored {entries} {entries === 1 ? 'entry' : 'entries'}
        </AppText>
      </View>
      <PillButton label="Go to Home" icon="home-outline" onPress={() => router.dismissTo('/')} />
      <TextButton label="Restore another file" onPress={onAgain} />
    </>
  );
}

/* ------------------------------------------------------------ Delete */

function DeleteCard() {
  const t = useTheme();
  const [confirming, setConfirming] = useState(false);

  function wipe() {
    const before = createBackup(executor, {});
    try {
      wipeAllData(executor);
      seedIfEmpty(db); // starter categories, like a fresh install
    } catch {
      showSnackbar("Couldn't delete your data");
      return;
    }
    setConfirming(false);
    showSnackbar('All data deleted', {
      label: 'Undo',
      onPress: () => {
        try {
          restoreBackup(executor, before);
          showSnackbar('Your data is back');
        } catch {
          showSnackbar("Couldn't bring your data back");
        }
      },
    });
  }

  return (
    <Card icon="delete-outline" title="Delete all data">
      <AppText color={t.c.textMuted}>
        Removes every entry, category, person and loan record from this phone. Settings stay. Back up first if you might want
        it again.
      </AppText>
      {confirming ? (
        <>
          <AppText variant="label" style={styles.bold}>
            Delete everything now?
          </AppText>
          <PillButton label="Delete everything" icon="delete-forever-outline" tone="danger" onPress={wipe} />
          <TextButton label="Keep my data" onPress={() => setConfirming(false)} />
        </>
      ) : (
        <PillButton label="Delete all data…" icon="delete-outline" tone="outline" onPress={() => setConfirming(true)} />
      )}
    </Card>
  );
}

/* ------------------------------------------------------------ bits */

function Card({ icon, title, children }: { icon: IconName; title: string; children: ReactNode }) {
  const t = useTheme();
  return (
    <View style={[styles.card, { backgroundColor: t.c.surface, borderRadius: t.radius.card }]}>
      <View style={styles.cardTitle}>
        <Icon name={icon} size={24} color={t.c.primary} />
        <AppText variant="heading" accessibilityRole="header">
          {title}
        </AppText>
      </View>
      {children}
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

function ErrorLine({ text }: { text: string }) {
  const t = useTheme();
  return (
    <View style={[styles.status, { backgroundColor: t.c.surfaceSunken, borderRadius: t.radius.tile }]}>
      <Icon name="alert-circle-outline" size={20} color={t.c.expense} />
      <AppText variant="label" style={{ flex: 1 }}>
        {text}
      </AppText>
    </View>
  );
}

function TextButton({ label, onPress, disabled }: { label: string; onPress: () => void; disabled?: boolean }) {
  const t = useTheme();
  return (
    <Pressable onPress={onPress} disabled={disabled} accessibilityRole="button" hitSlop={8} style={styles.textBtn}>
      <AppText variant="label" color={t.c.textMuted} style={{ textDecorationLine: 'underline' }}>
        {label}
      </AppText>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: { paddingHorizontal: 20, gap: 16 },
  header: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  card: { padding: 20, gap: 14 },
  cardTitle: { flexDirection: 'row', alignItems: 'center', gap: 10 },
  status: { flexDirection: 'row', alignItems: 'center', gap: 10, padding: 12 },
  bold: { fontWeight: '700' },
  stats: { flexDirection: 'row', justifyContent: 'space-between' },
  stat: { alignItems: 'center', minWidth: 64 },
  doneRow: { flexDirection: 'row', alignItems: 'center', gap: 10 },
  textBtn: { alignSelf: 'center', padding: 8, minHeight: 44, justifyContent: 'center' },
});
