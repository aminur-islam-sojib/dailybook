package app.daybook.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.DayBookApp
import app.daybook.data.BackupFormat
import app.daybook.data.BackupStore
import app.daybook.lib.Currencies
import app.daybook.lib.Dates
import app.daybook.ui.AppText
import app.daybook.ui.CategoryIcon
import app.daybook.ui.Icon
import app.daybook.ui.MoneyText
import app.daybook.ui.RichText
import app.daybook.ui.ScreenHeader
import app.daybook.ui.appendCurrencySign
import app.daybook.ui.rememberQuery
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant

private data class ThemeChoice(val mode: String, val label: String, val icon: String)

private val THEMES = listOf(
    ThemeChoice("system", "System", "cellphone"),
    ThemeChoice("light", "Light", "white-balance-sunny"),
    ThemeChoice("dark", "Dark", "weather-night"),
)

private val SIZE_NAMES = mapOf(0.9 to "Small", 1.0 to "Normal", 1.15 to "Large", 1.3 to "Largest")

private const val DAY_MS = 86_400_000L

/** Theme, text size, main currency, and links to backup and import. Port of src/app/settings.tsx. */
@Composable
fun SettingsScreen(onBack: () -> Unit, onBackup: () -> Unit, onImport: () -> Unit) {
    val t = LocalTheme.current
    val context = LocalContext.current
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    Column(Modifier.fillMaxSize().background(t.c.bg)) {
        ScreenHeader("Settings", onBack)
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottom + 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Section("Appearance") {
                ThemePicker()
                SectionDivider()
                TextSizePicker()
            }
            Section("Money") { CurrencyPicker() }
            Section("Your data") {
                BackupRow(onBackup)
                SectionDivider()
                LinkRow("tray-arrow-down", "Import CoinPie backup", "Bring in data from CoinPie", onImport)
            }
            Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AppText("DayBook $version".trim(), variant = TypeVariant.Small, color = t.c.textMuted)
                AppText("Your data stays on this phone. Nothing leaves it unless you back up to Google Drive.", variant = TypeVariant.Small, color = t.c.textFaint, align = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun ThemePicker() {
    val t = LocalTheme.current
    val app = LocalContext.current.applicationContext as DayBookApp
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val mode = settings.themeMode
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AppText("Theme", variant = TypeVariant.Label, bold = true)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.pill)).background(t.c.surfaceSunken).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            THEMES.forEach { o ->
                val on = o.mode == mode
                Row(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(Radius.pill))
                        .background(if (on) t.c.ink else Color.Transparent)
                        .clickable(role = Role.RadioButton) { app.settings.update { it.copy(themeMode = o.mode) } }
                        .semantics(mergeDescendants = true) { selected = on; contentDescription = "${o.label} theme" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(o.icon, 18.dp, if (on) t.c.onInk else t.c.textMuted)
                    AppText(o.label, variant = TypeVariant.Label, color = if (on) t.c.onInk else t.c.text)
                }
            }
        }
        if (mode == "system") {
            AppText("Follows your phone: ${if (t.dark) "dark" else "light"} right now.", variant = TypeVariant.Small, color = t.c.textMuted)
        }
    }
}

@Composable
private fun TextSizePicker() {
    val t = LocalTheme.current
    val app = LocalContext.current.applicationContext as DayBookApp
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val scale = settings.textScale
    val density = LocalDensity.current
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AppText("Text size", Modifier.weight(1f), TypeVariant.Label, bold = true)
            AppText(SIZE_NAMES[scale] ?: "$scale×", variant = TypeVariant.Small, color = t.c.textMuted)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BackupFormat.TEXT_SCALES.forEach { s ->
                val on = s == scale
                Box(
                    Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(RoundedCornerShape(Radius.tile))
                        .background(if (on) t.c.ink else t.c.surfaceSunken)
                        .clickable(role = Role.RadioButton) { app.settings.update { it.copy(textScale = s) } }
                        .semantics(mergeDescendants = true) { selected = on; contentDescription = "${SIZE_NAMES[s]} text" },
                    contentAlignment = Alignment.Center,
                ) {
                    // Fixed sizes: the buttons show the choice, not the current setting.
                    val size = with(density) { Math.round(18 * s).toInt().dp.toSp() }
                    val line = with(density) { Math.round(24 * s).toInt().dp.toSp() }
                    BasicText("A", style = TextStyle(color = if (on) t.c.onInk else t.c.text, fontSize = size, lineHeight = line, fontWeight = FontWeight.Bold))
                }
            }
        }
        // Preview: a list row drawn with the real text styles.
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.tile))
                .background(t.c.bg)
                .semantics(mergeDescendants = true) { stateDescription = "Text size preview" }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CategoryIcon("silverware-fork-knife", false, "#FF5A1F", 40.dp)
            Column(Modifier.weight(1f)) {
                AppText("Food", maxLines = 1)
                AppText("Lunch with a friend", variant = TypeVariant.Small, color = t.c.textMuted, maxLines = 1)
            }
            MoneyText(12000, settings.mainCurrency, variant = TypeVariant.Label)
        }
    }
}

@Composable
private fun CurrencyPicker() {
    val t = LocalTheme.current
    val app = LocalContext.current.applicationContext as DayBookApp
    val settings by app.settings.values.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf(false) }
    val cur = Currencies.get(settings.mainCurrency)
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .clickable(role = Role.Button) { open = !open }
                .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(Radius.tile)).background(t.c.surfaceSunken).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                RichText(buildAnnotatedString { appendCurrencySign(cur.code, cur.symbol) }, variant = TypeVariant.Heading)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AppText("Main currency", variant = TypeVariant.Label, bold = true)
                AppText("${cur.code} · ${cur.name}", variant = TypeVariant.Small, color = t.c.textMuted)
            }
            Icon(if (open) "chevron-up" else "chevron-down", 22.dp, t.c.textFaint)
        }
        if (open) {
            Column(Modifier.padding(bottom = 8.dp)) {
                AppText(
                    "New entries start in this currency, and Home shows it first. Amounts you already saved keep their own currency.",
                    Modifier.padding(start = 18.dp, end = 18.dp, bottom = 6.dp), TypeVariant.Small, color = t.c.textMuted,
                )
                Currencies.all.forEach { c ->
                    val on = c.code == settings.mainCurrency
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.RadioButton) {
                                app.settings.update { it.copy(mainCurrency = c.code) }
                                open = false
                            }
                            .semantics(mergeDescendants = true) { selected = on; contentDescription = "${c.name}, ${c.code}" }
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(Modifier.width(44.dp)) {
                            RichText(buildAnnotatedString { appendCurrencySign(c.code, c.symbol) }, variant = TypeVariant.Label)
                        }
                        AppText(c.name, Modifier.weight(1f), TypeVariant.Label, maxLines = 1)
                        AppText(c.code, variant = TypeVariant.Small, color = t.c.textMuted)
                        Icon(if (on) "radiobox-marked" else "radiobox-blank", 20.dp, if (on) t.c.primary else t.c.textFaint)
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupRow(onClick: () -> Unit) {
    val app = LocalContext.current.applicationContext as DayBookApp
    // Old after 30 days. Worked out when the data loads, not on every draw.
    val last = rememberQuery { BackupStore.readLastBackup(app.db)?.let { it to (System.currentTimeMillis() - it.at > 30 * DAY_MS) } }
    LinkRow(
        icon = "cloud-upload-outline",
        title = "Back up & restore",
        detail = last?.let { "Last backup: ${Dates.formatMoment(it.first.at)}" } ?: "Not backed up yet",
        onClick = onClick,
        warn = last == null || last.second,
    )
}
