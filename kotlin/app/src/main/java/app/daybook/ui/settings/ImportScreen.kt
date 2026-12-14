package app.daybook.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.DayBookApp
import app.daybook.data.CoinPie
import app.daybook.data.CoinPieImport
import app.daybook.data.ImportMode
import app.daybook.data.ImportResult
import app.daybook.lib.Dates
import app.daybook.lib.DayRange
import app.daybook.ui.AppText
import app.daybook.ui.Icon
import app.daybook.ui.MoneyText
import app.daybook.ui.PillButton
import app.daybook.ui.ScreenHeader
import app.daybook.ui.rememberQuery
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant

private sealed interface ImportStep {
    data class Pick(val error: String? = null) : ImportStep
    data object Reading : ImportStep
    data class Preview(val backup: CoinPie.Backup, val fileName: String) : ImportStep
    data class Done(val result: ImportResult, val mode: ImportMode) : ImportStep
}

/** Brings in a CoinPie backup. Port of src/app/import.tsx. */
@Composable
fun ImportScreen(onBack: () -> Unit, onHome: () -> Unit) {
    val t = LocalTheme.current
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var step by remember { mutableStateOf<ImportStep>(ImportStep.Pick()) }
    val pick = rememberFilePicker(onStart = { step = ImportStep.Reading }, onRead = { name, text ->
        step = if (text == null) ImportStep.Pick("Couldn't read that file. Try picking it again.")
        else when (val r = CoinPie.parse(text)) {
            is CoinPie.ParseResult.Ok -> ImportStep.Preview(r.backup, name)
            is CoinPie.ParseResult.Failed -> ImportStep.Pick(r.error)
        }
    })

    Column(Modifier.fillMaxSize().background(t.c.bg)) {
        ScreenHeader("Import CoinPie backup", onBack)
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottom + 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (val s = step) {
                is ImportStep.Pick -> PlainCard {
                    Icon("file-upload-outline", 40.dp, t.c.primary)
                    AppText("In CoinPie, open the menu and choose Back up data. Save the file to your phone, then pick it here. Nothing changes until you confirm.")
                    s.error?.let { ErrorLine(it) }
                    PillButton("Choose backup file", "folder-open-outline", onClick = pick)
                }
                ImportStep.Reading -> AppText("Reading…", Modifier.align(Alignment.CenterHorizontally).padding(top = 40.dp), color = t.c.textMuted)
                is ImportStep.Preview -> PreviewStep(s.backup, s.fileName, onCancel = { step = ImportStep.Pick() }, onDone = { r, m -> step = ImportStep.Done(r, m) })
                is ImportStep.Done -> DoneStep(s.result, s.mode, onHome)
            }
        }
    }
}

@Composable
private fun PlainCard(content: @Composable ColumnScope.() -> Unit) {
    val t = LocalTheme.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun ColumnScope.PreviewStep(backup: CoinPie.Backup, fileName: String, onCancel: () -> Unit, onDone: (ImportResult, ImportMode) -> Unit) {
    val t = LocalTheme.current
    val app = LocalContext.current.applicationContext as DayBookApp
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val currency = settings.mainCurrency
    val summary = remember(backup) { CoinPie.summarize(backup) }
    val existing = rememberQuery { app.queries.entryCount() }
    var mergePeople by remember { mutableStateOf(true) }
    var keepLoanCat by remember { mutableStateOf(true) }
    var mode by remember { mutableStateOf(if (existing > 0) ImportMode.MERGE else ImportMode.REPLACE) }
    var error by remember { mutableStateOf<String?>(null) }
    val toImport = summary.entries - (if (keepLoanCat) 0 else summary.loanCategoryCount)

    fun run() {
        try {
            val rows = CoinPie.buildRows(backup, CoinPie.Options(mergePeople, keepLoanCat, currency))
            onDone(CoinPieImport.run(app.db, rows, mode), mode)
        } catch (e: Exception) {
            error = "Import failed and nothing was changed. ${e.message.orEmpty()}"
        }
    }

    PlainCard {
        AppText(fileName, variant = TypeVariant.Small, color = t.c.textMuted, maxLines = 1)
        StatsRow(summary.entries, summary.categories, summary.people, summary.loans)
        if (summary.firstDay != null && summary.lastDay != null) {
            AppText(Dates.formatRange(DayRange(summary.firstDay, summary.lastDay)), color = t.c.textMuted)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                AppText("Income", variant = TypeVariant.Small, color = t.c.textMuted)
                MoneyText(summary.incomeTotal, currency, variant = TypeVariant.Amount, color = t.c.income, fit = true)
            }
            Column(Modifier.weight(1f)) {
                AppText("Expenses", variant = TypeVariant.Small, color = t.c.textMuted)
                MoneyText(summary.expenseTotal, currency, variant = TypeVariant.Amount, fit = true)
            }
        }
        AppText("CoinPie has no currencies, so every amount comes in as $currency.", variant = TypeVariant.Small, color = t.c.textMuted)
    }

    if (summary.duplicatePeople.isNotEmpty()) {
        ToggleRow(
            "Merge people with the same name",
            "${summary.duplicatePeople.joinToString(", ") { "${it.name} (${it.count})" }} will become one person with one balance.",
            mergePeople,
        ) { mergePeople = it }
    }
    if (summary.loanCategoryCount > 0) {
        val n = summary.loanCategoryCount
        ToggleRow(
            "Keep \"Loan\" category entries",
            "${if (n == 1) "1 entry was" else "$n entries were"} filed as a Loan expense. Keep them as expenses, or leave them out if you now track them in Lend & Borrow.",
            keepLoanCat,
        ) { keepLoanCat = it }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppText(if (existing > 0) "You already have $existing entries in DayBook" else "DayBook is empty", variant = TypeVariant.Label, color = t.c.textMuted)
        ChoiceRow(mode == ImportMode.MERGE, "Add to my data", "Keeps what you have. Entries already imported are skipped.") { mode = ImportMode.MERGE }
        ChoiceRow(mode == ImportMode.REPLACE, "Replace my data", "Deletes all entries, categories and loans in DayBook first.") { mode = ImportMode.REPLACE }
    }

    error?.let { AppText(it, variant = TypeVariant.Label, color = t.c.expense) }

    PillButton("Import $toImport ${if (toImport == 1) "entry" else "entries"}", "check", onClick = ::run)
    Box(
        Modifier
            .align(Alignment.CenterHorizontally)
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(Radius.tile))
            .clickable(role = Role.Button, onClick = onCancel)
            .padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        AppText("Pick a different file", variant = TypeVariant.Label, color = t.c.textMuted)
    }
}

@Composable
private fun DoneStep(result: ImportResult, mode: ImportMode, onHome: () -> Unit) {
    val t = LocalTheme.current
    val lines = buildList {
        add("${result.entriesAdded} entries added")
        add("${result.categoriesAdded} new categories${if (result.categoriesMatched > 0) ", ${result.categoriesMatched} matched yours" else ""}")
        add("${result.peopleAdded} people and ${result.loansAdded} loan records")
        if (mode == ImportMode.MERGE && result.duplicatesSkipped > 0) add("${result.duplicatesSkipped} already here, skipped")
    }
    PlainCard {
        Icon("check-circle", 44.dp, t.c.income)
        AppText("Import finished", variant = TypeVariant.Heading)
        lines.forEach { AppText(it, color = t.c.textMuted) }
        PillButton("Go to Home", "home-outline", onClick = onHome)
    }
}
