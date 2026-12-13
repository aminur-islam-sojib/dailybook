package app.daybook.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.DayBookApp
import app.daybook.R
import app.daybook.data.AccountBalance
import app.daybook.data.BackupFormat
import app.daybook.data.BackupStore
import app.daybook.data.Category
import app.daybook.data.CategoryType
import app.daybook.data.PeriodSummary
import app.daybook.lib.Dates
import app.daybook.lib.DayRange
import app.daybook.lib.Money
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Space
import app.daybook.ui.theme.TypeVariant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Phase 1 only: a check screen. Restore a DayBook backup and compare the
 * numbers with the React Native app. Phase 2 replaces it with Home.
 */
private sealed interface Pending {
    data object None : Pending
    data object Reading : Pending
    data class Error(val message: String) : Pending
    data class Ready(val backup: BackupFormat.Backup, val summary: BackupFormat.Summary) : Pending
}

private data class Snapshot(
    val currencies: List<String>,
    val month: PeriodSummary,
    val accounts: List<AccountBalance>,
    val expense: List<Category>,
    val income: List<Category>,
    val counts: BackupFormat.Summary,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhaseOneScreen(app: DayBookApp, onBack: (() -> Unit)? = null) {
    val t = LocalTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val changes by app.db.changes.collectAsStateWithLifecycle()
    var currency by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Pending>(Pending.None) }
    var message by remember { mutableStateOf<String?>(null) }
    var snapshot by remember { mutableStateOf<Snapshot?>(null) }

    val today = remember { Dates.today() }
    val ymd = remember(today) { Dates.fromEpochDay(today) }
    val month = remember(ymd) { Dates.monthRange(ymd.year, ymd.month) }
    val shown = currency ?: settings.mainCurrency

    LaunchedEffect(changes, shown, settings.mainCurrency) {
        snapshot = withContext(Dispatchers.IO) {
            val q = app.queries
            Snapshot(
                currencies = q.currenciesInUse(settings.mainCurrency),
                month = q.periodSummary(shown, month),
                accounts = q.accountBalances(shown, today),
                expense = q.activeCategories(CategoryType.EXPENSE),
                income = q.activeCategories(CategoryType.INCOME),
                counts = BackupFormat.summarize(BackupStore.read(app.db)),
            )
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        pending = Pending.Reading
        message = null
        scope.launch {
            pending = withContext(Dispatchers.IO) {
                try {
                    val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                        ?: return@withContext Pending.Error("Couldn't open that file.")
                    when (val r = BackupFormat.parse(text)) {
                        is BackupFormat.ParseResult.Ok -> Pending.Ready(r.backup, BackupFormat.summarize(r.backup.data))
                        is BackupFormat.ParseResult.Failed -> Pending.Error(r.error)
                    }
                } catch (e: Exception) {
                    Pending.Error("Couldn't read that file. (${e.javaClass.simpleName})")
                }
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(t.c.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.lg, vertical = Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                IconButton("arrow-left", "Back", onBack)
                Spacer(Modifier.width(Space.xs))
            }
            Image(painterResource(R.drawable.logo), contentDescription = null, modifier = Modifier.size(48.dp))
            Spacer(Modifier.width(Space.md))
            Column {
                AppText("DayBook K", variant = TypeVariant.Title)
                AppText("Backup restore & check", variant = TypeVariant.Small, color = t.c.textMuted)
            }
        }

        // ---- Restore ----
        when (val p = pending) {
            Pending.None, Pending.Reading -> PillButton(
                label = if (p == Pending.Reading) "Reading…" else "Restore a DayBook backup",
                icon = "folder-open-outline",
                onClick = { picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) },
                enabled = p != Pending.Reading,
            )
            is Pending.Error -> Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon("alert-circle-outline", 22.dp, t.c.expense)
                    Spacer(Modifier.width(Space.sm))
                    AppText("Can't restore this file", variant = TypeVariant.Heading)
                }
                AppText(p.message, variant = TypeVariant.Label, color = t.c.textMuted)
                PillButton("OK", "check", onClick = { pending = Pending.None }, tone = PillTone.Outline)
            }
            is Pending.Ready -> Card {
                AppText("Restore this backup?", variant = TypeVariant.Heading)
                SummaryRows(p.summary)
                AppText(
                    "Everything in this app is replaced by the backup.",
                    variant = TypeVariant.Small,
                    color = t.c.textMuted,
                )
                PillButton("Replace my data", "backup-restore", onClick = {
                    val backup = p.backup
                    scope.launch {
                        val error = withContext(Dispatchers.IO) {
                            try {
                                BackupStore.restore(app.db, backup.data)
                                app.db.seedIfEmpty()
                                null
                            } catch (e: Exception) {
                                "Restore failed, nothing was changed. (${e.message})"
                            }
                        }
                        if (error == null) {
                            app.settings.apply(backup.settings)
                            currency = null
                            pending = Pending.None
                            message = "Restored ${p.summary.entries} entries."
                        } else {
                            pending = Pending.Error(error)
                        }
                    }
                })
                PillButton("Cancel", "cancel", onClick = { pending = Pending.None }, tone = PillTone.Outline)
            }
        }
        message?.let {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon("check-circle", 20.dp, t.c.income)
                Spacer(Modifier.width(Space.sm))
                AppText(it, variant = TypeVariant.Label, color = t.c.income)
            }
        }

        val s = snapshot ?: return@Column

        // ---- Currency ----
        if (s.currencies.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                s.currencies.forEach { code -> Chip(code, code == shown) { currency = code } }
            }
        }

        // ---- This month ----
        Card {
            AppText("${Dates.MONTHS_LONG[ymd.month - 1]} ${ymd.year}", variant = TypeVariant.Label, color = t.c.textMuted)
            AppText(Money.format(s.month.balance, shown), variant = TypeVariant.AmountXL)
            AppText("Balance", variant = TypeVariant.Small, color = t.c.textMuted)
            Spacer(Modifier.height(Space.xs))
            val m = s.month.totals
            KeyValueRow("Income", Money.format(m.income, shown), t.c.income)
            KeyValueRow("Expenses", Money.format(m.expense, shown), t.c.expense)
            if (m.lent != 0L) KeyValueRow("Lent / paid back", Money.format(-m.lent, shown))
            if (m.gotBack != 0L) KeyValueRow("Got back / borrowed", Money.format(m.gotBack, shown, Money.Sign.ALWAYS))
            if (m.adjusted != 0L) KeyValueRow("Balance corrections", Money.format(m.adjusted, shown, Money.Sign.ALWAYS))
            KeyValueRow("Carried over", Money.format(s.month.carriedOver, shown))
        }

        // ---- Accounts ----
        Card {
            AppText("Where your money is", variant = TypeVariant.Heading)
            s.accounts.forEach { a ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryIcon(a.icon, false, a.color, 40.dp)
                    Spacer(Modifier.width(Space.md))
                    AppText(a.name + if (a.archived) " (archived)" else "", Modifier.weight(1f), TypeVariant.Body, maxLines = 1)
                    AppText(
                        Money.format(a.balance, shown),
                        variant = TypeVariant.Body,
                        color = if (a.balance < 0) t.c.expense else null,
                    )
                }
            }
        }

        // ---- Data ----
        Card {
            AppText("In this app", variant = TypeVariant.Heading)
            SummaryRows(s.counts)
        }

        // ---- Categories: checks the icon font and colours ----
        Card {
            AppText("Categories", variant = TypeVariant.Heading)
            CategoryGrid(s.expense)
            Spacer(Modifier.height(Space.xs))
            CategoryGrid(s.income)
        }

        // ---- Look ----
        Card {
            AppText("Theme", variant = TypeVariant.Heading)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (mode, label) ->
                    Chip(label, settings.themeMode == mode) { app.settings.update { it.copy(themeMode = mode) } }
                }
            }
            AppText("Text size", variant = TypeVariant.Heading)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                listOf(0.9 to "Small", 1.0 to "Normal", 1.15 to "Large", 1.3 to "Largest").forEach { (scale, label) ->
                    Chip(label, settings.textScale == scale) { app.settings.update { it.copy(textScale = scale) } }
                }
            }
        }
        Spacer(Modifier.height(Space.xl))
    }
}

@Composable
private fun SummaryRows(s: BackupFormat.Summary) {
    KeyValueRow("Entries", s.entries.toString())
    KeyValueRow("Accounts", s.accounts.toString())
    KeyValueRow("Transfers", s.transfers.toString())
    KeyValueRow("Categories", s.categories.toString())
    KeyValueRow("People", s.people.toString())
    KeyValueRow("Loan records", s.loans.toString())
    if (s.firstDay != null && s.lastDay != null) {
        KeyValueRow("Dates", Dates.formatRange(DayRange(s.firstDay, s.lastDay)))
    }
    if (s.currencies.isNotEmpty()) KeyValueRow("Currencies", s.currencies.joinToString(", "))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryGrid(list: List<Category>) {
    val t = LocalTheme.current
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.md),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        list.forEach { c ->
            Column(Modifier.width(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CategoryIcon(c.icon, c.isEmoji, c.color)
                Spacer(Modifier.height(Space.xs))
                AppText(c.name, variant = TypeVariant.Small, color = t.c.textMuted, maxLines = 1)
            }
        }
    }
}
