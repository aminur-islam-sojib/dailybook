package app.daybook.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.DayBookApp
import app.daybook.data.AuthOutcome
import app.daybook.data.BackupFormat
import app.daybook.data.BackupStore
import app.daybook.data.Cloud
import app.daybook.data.CloudError
import app.daybook.data.CloudFile
import app.daybook.data.GoogleDrive
import app.daybook.data.LastBackup
import app.daybook.data.prune
import app.daybook.lib.Dates
import app.daybook.ui.AppText
import app.daybook.ui.Icon
import app.daybook.ui.PillButton
import app.daybook.ui.PillTone
import app.daybook.ui.Snackbar
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

/** What the Google Drive card shows below its buttons. */
private sealed interface CloudStep {
    data object Idle : CloudStep
    data class Busy(val what: String) : CloudStep
    data class Files(val files: List<CloudFile>) : CloudStep
    data class Preview(val backup: BackupFormat.Backup, val label: String) : CloudStep
    data class Done(val entries: Int) : CloudStep
}

/**
 * Back up to and restore from the person's Google Drive, only when they tap
 * it. Files go to Drive's hidden app folder; the newest 10 are kept.
 */
@Composable
internal fun CloudCard(onHome: () -> Unit) {
    val t = LocalTheme.current
    val app = LocalContext.current.applicationContext as DayBookApp
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val account = settings.cloudAccount
    var step by remember { mutableStateOf<CloudStep>(CloudStep.Idle) }
    var error by remember { mutableStateOf<String?>(null) }
    /** What to do once Google's consent screen comes back with access. */
    var pending by remember { mutableStateOf<(suspend (String) -> Unit)?>(null) }

    fun fail(message: String) {
        error = message
        step = CloudStep.Idle
        view.announceForAccessibility(message)
    }

    fun signedIn(email: String?) {
        val shown = email ?: settings.cloudAccount ?: "your Google account"
        if (shown != settings.cloudAccount) app.settings.update { it.copy(cloudAccount = shown) }
    }

    /** Runs [action] with a fresh token; one retry after an expired token. */
    suspend fun runWith(token: String, action: suspend (String) -> Unit) {
        try {
            action(token)
        } catch (e: CloudError) {
            if (!e.unauthorized) throw e
            Cloud.auth.clearToken(context, token)
            when (val again = Cloud.auth.authorize(context)) {
                is AuthOutcome.Token -> action(again.token)
                else -> throw e
            }
        }
    }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val action = pending
        pending = null
        when (val r = Cloud.auth.fromIntent(context, result.data)) {
            is AuthOutcome.Token -> {
                signedIn(r.email)
                if (action != null) scope.launch {
                    try { runWith(r.token, action) } catch (e: CloudError) { fail(e.message.orEmpty()) }
                } else step = CloudStep.Idle
            }
            is AuthOutcome.NeedsConsent -> fail("Google still needs your OK. Try again.")
            is AuthOutcome.Failed -> fail(r.message)
        }
    }

    /** Gets access to Drive (asking the person only if needed), then runs [action]. */
    fun withDrive(busy: String, action: suspend (String) -> Unit) {
        error = null
        step = CloudStep.Busy(busy)
        scope.launch {
            when (val r = Cloud.auth.authorize(context)) {
                is AuthOutcome.Token -> {
                    signedIn(r.email)
                    try { runWith(r.token, action) } catch (e: CloudError) { fail(e.message.orEmpty()) }
                }
                is AuthOutcome.NeedsConsent -> {
                    pending = action
                    consent.launch(IntentSenderRequest.Builder(r.intent.intentSender).build())
                }
                is AuthOutcome.Failed -> fail(r.message)
            }
        }
    }

    fun upload() = withDrive("Uploading…") { token ->
        val now = System.currentTimeMillis()
        val backup = BackupStore.create(app.db, app.settings.forBackup(), now)
        val name = BackupFormat.fileName(LocalDateTime.now())
        val text = BackupFormat.serialize(backup)
        val entries = backup.data.entries.size
        val file = withContext(Dispatchers.IO) {
            Cloud.store.upload(token, name, text, entries).also { runCatching { Cloud.store.prune(token) } }
        }
        BackupStore.recordBackup(app.db, LastBackup(now, file.name.ifEmpty { name }, "Google Drive", entries))
        step = CloudStep.Idle
        Snackbar.show("Backed up to Google Drive")
    }

    fun showFiles() = withDrive("Looking in Google Drive…") { token ->
        step = CloudStep.Files(withContext(Dispatchers.IO) { Cloud.store.list(token) })
    }

    fun open(f: CloudFile) = withDrive("Downloading…") { token ->
        val text = withContext(Dispatchers.IO) { Cloud.store.download(token, f.id) }
        when (val r = BackupFormat.parse(text)) {
            is BackupFormat.ParseResult.Ok -> step = CloudStep.Preview(r.backup, "Google Drive · ${Dates.formatMoment(f.createdAt)}")
            is BackupFormat.ParseResult.Failed -> fail(r.error)
        }
    }

    fun signIn() = withDrive("Signing in…") { step = CloudStep.Idle }

    fun signOut() {
        val email = settings.cloudAccount
        app.settings.update { it.copy(cloudAccount = null) }
        step = CloudStep.Idle
        error = null
        scope.launch { Cloud.auth.signOut(context, email) }
        Snackbar.show("Signed out of Google Drive")
    }

    TitledCard("cloud-upload-outline", "Google Drive") {
        val s = step
        if (account == null) {
            AppText(
                "Keep a copy in your own Google Drive, so a new phone gets your data back. DayBook only uploads when you tap, and it can only see its own backups, nothing else in your Drive.",
                color = t.c.textMuted,
            )
        } else {
            StatusBox("check-circle-outline", t.c.income) {
                AppText("Signed in as $account", variant = TypeVariant.Label, maxLines = 2)
                AppText("DayBook keeps your newest ${GoogleDrive.KEEP} backups there.", variant = TypeVariant.Small, color = t.c.textMuted)
            }
        }
        error?.let { ErrorLine(it) }
        when (s) {
            is CloudStep.Busy -> AppText(s.what, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp), color = t.c.textMuted)
            is CloudStep.Files -> {
                if (s.files.isEmpty()) {
                    AppText("No backups in Google Drive yet.", variant = TypeVariant.Label)
                } else {
                    AppText("Pick a backup to restore", variant = TypeVariant.Label, bold = true)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { s.files.forEach { f -> CloudFileRow(f) { open(f) } } }
                }
                TextButton("Close", onClick = { step = CloudStep.Idle })
            }
            is CloudStep.Preview -> RestorePreview(
                s.backup, s.label,
                onCancel = { step = CloudStep.Idle },
                onDone = { step = CloudStep.Done(it) },
                onError = { fail(it) },
            )
            is CloudStep.Done -> RestoreDone(s.entries, onHome, onAgain = { step = CloudStep.Idle })
            CloudStep.Idle -> if (account == null) {
                PillButton("Sign in with Google", "account-plus-outline", onClick = ::signIn)
            } else {
                PillButton("Back up to Google Drive", "cloud-upload-outline", onClick = ::upload)
                PillButton("Restore from Google Drive", "backup-restore", onClick = ::showFiles, tone = PillTone.Outline)
                TextButton("Sign out", onClick = ::signOut)
            }
        }
    }
}

@Composable
private fun CloudFileRow(f: CloudFile, onClick: () -> Unit) {
    val t = LocalTheme.current
    val detail = listOfNotNull(
        f.entries?.let { "$it ${if (it == 1) "entry" else "entries"}" },
        if (f.size > 0) "${maxOf(1, (f.size + 512) / 1024)} KB" else null,
    ).joinToString(" · ")
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(Radius.tile))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon("content-save-outline", 22.dp, t.c.textMuted)
        Column(Modifier.weight(1f)) {
            AppText(Dates.formatMoment(f.createdAt), variant = TypeVariant.Label)
            if (detail.isNotEmpty()) AppText(detail, variant = TypeVariant.Small, color = t.c.textMuted)
        }
        Icon("chevron-right", 22.dp, t.c.textFaint)
    }
}
