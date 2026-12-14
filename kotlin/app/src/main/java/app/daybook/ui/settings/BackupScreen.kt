package app.daybook.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.DayBookApp
import app.daybook.data.BackupFiles
import app.daybook.data.BackupFormat
import app.daybook.data.BackupStore
import app.daybook.data.LastBackup
import app.daybook.lib.Dates
import app.daybook.lib.DayRange
import app.daybook.ui.AppText
import app.daybook.ui.Icon
import app.daybook.ui.PillButton
import app.daybook.ui.PillTone
import app.daybook.ui.ScreenHeader
import app.daybook.ui.Snackbar
import app.daybook.ui.rememberQuery
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.TypeVariant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

/** Lets screen tests stand in for Android's file pickers, which need a real phone. */
internal object FileHooks {
    /** A picked file, as (name, text), instead of opening the picker. */
    var pickedFile: Pair<String, String>? = null
    /** Saves a backup (name, text) and returns the saved name, instead of writing to a folder. */
    var saveBackup: ((String, String) -> String)? = null
}

/** Back up to a folder, restore from a file, delete everything. Port of src/app/backup.tsx. */
@Composable
fun BackupScreen(onBack: () -> Unit, onHome: () -> Unit, onImport: () -> Unit) {
    val t = LocalTheme.current
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(Modifier.fillMaxSize().background(t.c.bg)) {
        ScreenHeader("Back up & restore", onBack)
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottom + 120.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BackupCard()
            CloudCard(onHome)
            RestoreCard(onHome, onImport)
            DeleteCard()
        }
    }
}

/** Reads a file the person picks, on a background thread. */
@Composable
internal fun rememberFilePicker(onRead: (name: String, text: String?) -> Unit, onStart: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        onStart()
        scope.launch {
            val read = withContext(Dispatchers.IO) {
                val name = BackupFiles.displayName(context, uri)
                name to runCatching { BackupFiles.readText(context, uri) }.getOrNull()
            }
            onRead(read.first, read.second)
        }
    }
    return {
        val test = FileHooks.pickedFile
        if (test != null) onRead(test.first, test.second)
        else launcher.launch(arrayOf("*/*"))
    }
}

/* ------------------------------------------------------------ Back up */

@Composable
private fun BackupCard() {
    val t = LocalTheme.current
    val app = LocalContext.current.applicationContext as DayBookApp
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val folder = settings.backupFolder
    val last = rememberQuery { BackupStore.readLastBackup(app.db) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    /** The backup waiting for a folder to be picked: (time, file name, text, entries). */
    var waiting by remember { mutableStateOf<Waiting?>(null) }

    fun fail(message: String) {
        error = message
        view.announceForAccessibility(message)
    }

    fun saved(w: Waiting, fileName: String, label: String) {
        BackupStore.recordBackup(app.db, LastBackup(w.at, fileName, label, w.entries))
        Snackbar.show("Saved $fileName in $label")
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree: Uri? ->
        val w = waiting
        waiting = null
        if (tree == null || w == null) { busy = false; return@rememberLauncherForActivityResult }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    BackupFiles.keepFolder(context, tree)
                    BackupFiles.writeToFolder(context, tree, w.fileName, w.text)
                }
            }
            result.onSuccess { name ->
                app.settings.update { it.copy(backupFolder = tree.toString()) }
                saved(w, name, BackupFormat.folderLabel(tree.toString()))
            }.onFailure {
                fail("Couldn't save in that folder. Try another one, like Download. ${it.message.orEmpty()}".trim())
            }
            busy = false
        }
    }

    fun backUp(pickFolder: Boolean) {
        busy = true
        error = null
        val w = try {
            val now = System.currentTimeMillis()
            val backup = BackupStore.create(app.db, app.settings.forBackup(), now)
            Waiting(now, BackupFormat.fileName(LocalDateTime.now()), BackupFormat.serialize(backup), backup.data.entries.size)
        } catch (e: Exception) {
            busy = false
            fail("Backup failed. ${e.message.orEmpty()}".trim())
            return
        }
        FileHooks.saveBackup?.let { save ->
            saved(w, save(w.fileName, w.text), "Download")
            busy = false
            return
        }
        if (folder != null && !pickFolder) {
            scope.launch {
                val name = withContext(Dispatchers.IO) {
                    runCatching { BackupFiles.writeToFolder(context, Uri.parse(folder), w.fileName, w.text) }.getOrNull()
                }
                if (name != null) {
                    saved(w, name, BackupFormat.folderLabel(folder))
                    busy = false
                } else {
                    // Folder deleted or permission gone: ask for a folder.
                    waiting = w
                    picker.launch(Uri.parse(folder))
                }
            }
            return
        }
        waiting = w
        picker.launch(folder?.let(Uri::parse))
    }

    TitledCard("content-save-outline", "Back up") {
        AppText(
            "Saves everything (entries, categories, people, loans and settings) in one file. Copy it somewhere safe, like Google Drive or an email to yourself, so a lost phone doesn’t mean lost data.",
            color = t.c.textMuted,
        )
        StatusBox(if (last != null) "check-circle-outline" else "alert-circle-outline", if (last != null) t.c.income else t.c.expense) {
            if (last != null) {
                AppText("Last backup: ${Dates.formatMoment(last.at)}", variant = TypeVariant.Label)
                AppText("${last.entries} ${if (last.entries == 1) "entry" else "entries"} · saved in ${last.folder}", variant = TypeVariant.Small, color = t.c.textMuted)
                AppText(last.fileName, variant = TypeVariant.Small, color = t.c.textMuted, maxLines = 1)
            } else {
                AppText("No backup yet", variant = TypeVariant.Label)
            }
        }
        if (folder == null) {
            AppText("You’ll pick a folder the first time. Download is a good choice; DayBook remembers it.", variant = TypeVariant.Small, color = t.c.textMuted)
        }
        error?.let { ErrorLine(it) }
        PillButton(if (busy) "Saving…" else "Back up now", "content-save-outline", onClick = { backUp(false) }, enabled = !busy)
        if (folder != null) TextButton("Save to a different folder", onClick = { backUp(true) }, enabled = !busy)
    }
}

private class Waiting(val at: Long, val fileName: String, val text: String, val entries: Int)

/* ------------------------------------------------------------ Restore */

private sealed interface RestoreStep {
    data class Idle(val error: String? = null, val coinPie: Boolean = false) : RestoreStep
    data object Reading : RestoreStep
    data class Preview(val backup: BackupFormat.Backup, val fileName: String) : RestoreStep
    data class Done(val entries: Int) : RestoreStep
}

@Composable
private fun RestoreCard(onHome: () -> Unit, onImport: () -> Unit) {
    val view = LocalView.current
    var step by remember { mutableStateOf<RestoreStep>(RestoreStep.Idle()) }
    val pick = rememberFilePicker(onStart = { step = RestoreStep.Reading }, onRead = { name, text ->
        step = if (text == null) {
            RestoreStep.Idle("Couldn't read that file. Try picking it again.")
        } else when (val r = BackupFormat.parse(text)) {
            is BackupFormat.ParseResult.Ok -> RestoreStep.Preview(r.backup, name)
            is BackupFormat.ParseResult.Failed -> RestoreStep.Idle(r.error, r.coinPie)
        }
        (step as? RestoreStep.Idle)?.error?.let { view.announceForAccessibility(it) }
    })

    TitledCard("backup-restore", "Restore") {
        when (val s = step) {
            is RestoreStep.Idle -> {
                AppText("Pick a DayBook backup file. You’ll see what’s in it before anything changes.", color = LocalTheme.current.c.textMuted)
                s.error?.let { ErrorLine(it) }
                if (s.coinPie) PillButton("Open CoinPie import", "tray-arrow-down", onClick = onImport)
                PillButton("Choose backup file", "folder-open-outline", onClick = pick, tone = PillTone.Outline)
            }
            RestoreStep.Reading -> AppText("Reading…", Modifier.align(Alignment.CenterHorizontally).padding(vertical = 16.dp), color = LocalTheme.current.c.textMuted)
            is RestoreStep.Preview -> RestorePreview(
                s.backup, s.fileName,
                onCancel = { step = RestoreStep.Idle() },
                onDone = { step = RestoreStep.Done(it) },
                onError = { step = RestoreStep.Idle(it) },
            )
            is RestoreStep.Done -> RestoreDone(s.entries, onHome, onAgain = { step = RestoreStep.Idle() })
        }
    }
}

@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.RestorePreview(
    backup: BackupFormat.Backup,
    fileName: String,
    onCancel: () -> Unit,
    onDone: (Int) -> Unit,
    onError: (String) -> Unit,
) {
    val t = LocalTheme.current
    val app = LocalContext.current.applicationContext as DayBookApp
    val view = LocalView.current
    val summary = remember(backup) { BackupFormat.summarize(backup.data) }
    val existing = rememberQuery { app.queries.entryCount() }

    fun run() {
        val before = BackupStore.create(app.db, BackupFormat.Settings())
        val settingsBefore = app.settings.forBackup()
        try {
            BackupStore.restore(app.db, backup.data)
        } catch (e: Exception) {
            val msg = "Restore failed and nothing was changed. ${e.message.orEmpty()}".trim()
            onError(msg)
            view.announceForAccessibility(msg)
            return
        }
        app.settings.apply(backup.settings)
        onDone(summary.entries)
        Snackbar.show("Backup restored", "Undo") {
            try {
                BackupStore.restore(app.db, before.data)
                app.settings.apply(settingsBefore)
                Snackbar.show("Your earlier data is back")
            } catch (_: Exception) {
                Snackbar.show("Couldn't undo the restore")
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        AppText(fileName, variant = TypeVariant.Label, bold = true, maxLines = 1)
        if (backup.exportedAt > 0) AppText("Made ${Dates.formatMoment(backup.exportedAt)}", variant = TypeVariant.Small, color = t.c.textMuted)
    }
    StatsRow(summary.entries, summary.categories, summary.people, summary.loans)
    if (summary.firstDay != null && summary.lastDay != null) {
        val currencies = if (summary.currencies.isNotEmpty()) " · ${summary.currencies.joinToString(", ")}" else ""
        AppText(Dates.formatRange(DayRange(summary.firstDay, summary.lastDay)) + currencies, variant = TypeVariant.Small, color = t.c.textMuted)
    }
    StatusBox("alert-outline", t.c.expense) {
        AppText(
            if (existing > 0) "This replaces everything in DayBook now, including your $existing ${if (existing == 1L) "entry" else "entries"}. Your settings come from the backup too."
            else "This replaces everything in DayBook now. Your settings come from the backup too.",
            variant = TypeVariant.Small,
        )
    }
    PillButton("Replace my data with this backup", "backup-restore", onClick = ::run)
    TextButton("Cancel", onClick = onCancel)
}

@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.RestoreDone(entries: Int, onHome: () -> Unit, onAgain: () -> Unit) {
    val t = LocalTheme.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon("check-circle", 28.dp, t.c.income)
        AppText("Restored $entries ${if (entries == 1) "entry" else "entries"}", Modifier.weight(1f), TypeVariant.Label, bold = true)
    }
    PillButton("Go to Home", "home-outline", onClick = onHome)
    TextButton("Restore another file", onClick = onAgain)
}

/* ------------------------------------------------------------ Delete */

@Composable
private fun DeleteCard() {
    val t = LocalTheme.current
    val app = LocalContext.current.applicationContext as DayBookApp
    var confirming by remember { mutableStateOf(false) }

    fun wipe() {
        val before = BackupStore.create(app.db, BackupFormat.Settings())
        try {
            BackupStore.wipeAll(app.db)
            app.db.seedIfEmpty() // starter categories, like a fresh install
        } catch (_: Exception) {
            Snackbar.show("Couldn't delete your data")
            return
        }
        confirming = false
        Snackbar.show("All data deleted", "Undo") {
            try {
                BackupStore.restore(app.db, before.data)
                Snackbar.show("Your data is back")
            } catch (_: Exception) {
                Snackbar.show("Couldn't bring your data back")
            }
        }
    }

    TitledCard("delete-outline", "Delete all data") {
        AppText(
            "Removes every entry, category, person and loan record from this phone. Settings stay. Back up first if you might want it again.",
            color = t.c.textMuted,
        )
        if (confirming) {
            AppText("Delete everything now?", variant = TypeVariant.Label, bold = true)
            PillButton("Delete everything", "delete-forever-outline", onClick = ::wipe, tone = PillTone.Danger)
            TextButton("Keep my data", onClick = { confirming = false })
        } else {
            PillButton("Delete all data…", "delete-outline", onClick = { confirming = true }, tone = PillTone.Outline)
        }
    }
}
