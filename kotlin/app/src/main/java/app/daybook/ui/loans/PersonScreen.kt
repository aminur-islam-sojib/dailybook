package app.daybook.ui.loans

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.daybook.data.CurrencyBalance
import app.daybook.data.LoanDir
import app.daybook.data.LoanError
import app.daybook.data.PERSON_NAME_MAX
import app.daybook.lib.Currencies
import app.daybook.lib.Dates
import app.daybook.lib.LoanWords
import app.daybook.lib.Money
import app.daybook.ui.AppText
import app.daybook.ui.Avatar
import app.daybook.ui.Icon
import app.daybook.ui.IconButton
import app.daybook.ui.MoneyText
import app.daybook.ui.Snackbar
import app.daybook.ui.TextInput
import app.daybook.ui.home.appOf
import app.daybook.ui.rememberQuery
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** One person: balance per currency, settle up, record a repayment, and every record with the running balance. */
@Composable
fun PersonScreen(
    id: Long,
    onBack: () -> Unit,
    /** Opens the loan editor: a new record (dir, currency) or an existing one (recordId). */
    onRecord: (personId: Long, dir: String, currency: String) -> Unit,
    onEditRecord: (Long) -> Unit,
) {
    val t = LocalTheme.current
    val app = appOf()
    val context = LocalContext.current
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val person = rememberQuery(id) { app.loans.getPerson(id) }
    val balances = rememberQuery(id) { app.loans.personBalances(id) }
    val history = rememberQuery(id) { app.loans.personHistory(id) }

    var editing by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    if (person == null) {
        NotFound("This person is no longer in your list", onBack)
        return
    }

    // Currencies with a record; the main one when there are none.
    val shown = balances.ifEmpty { listOf(CurrencyBalance(settings.mainCurrency, 0)) }

    fun startEdit() {
        name = person.name; phone = person.phone.orEmpty(); error = null; editing = true
    }

    fun saveEdit() {
        try {
            app.loans.updatePerson(person.id, name, phone)
            editing = false
        } catch (e: LoanError) {
            error = e.message
        }
    }

    fun remove() {
        val saved = app.loans.deletePerson(person.id)
        if (saved != null) {
            val n = saved.records.size
            val with = if (n == 0) "" else " with ${if (n == 1) "1 record" else "$n records"}"
            Snackbar.show("${saved.person.name} deleted$with", "Undo") { app.loans.undeletePerson(saved) }
        }
        onBack()
    }

    fun settle(currency: String, balance: Long) {
        val recordId = app.loans.settleUp(person.id, currency, Dates.today())
        if (recordId != null) {
            val amount = Money.format(Math.abs(balance), currency)
            Snackbar.show(
                if (balance > 0) "${person.name} paid you $amount. All settled." else "You paid ${person.name} $amount. All settled.",
                "Undo",
            ) { app.loans.deleteLoan(recordId) }
        }
    }

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxSize().background(t.c.bg).windowInsetsPadding(WindowInsets.ime)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = top + 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconButton("arrow-left", "Back", onBack)
                Avatar(person.name)
                Column(Modifier.weight(1f)) {
                    AppText(person.name, Modifier.semantics { heading() }, TypeVariant.Heading, maxLines = 1)
                    person.phone?.let { ph ->
                        AppText(
                            ph,
                            Modifier
                                .clickable(role = Role.Button) {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$ph"))) }
                                }
                                .semantics { contentDescription = "Call $ph" },
                            TypeVariant.Small, color = t.c.primary,
                        )
                    }
                }
                if (!editing) IconButton("pencil-outline", "Edit ${person.name}", ::startEdit)
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (editing) {
                    val nameFocus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { runCatching { nameFocus.requestFocus() } }
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TextInput(name, { name = it.take(PERSON_NAME_MAX); error = null }, "Name", "Name",
                            background = t.c.bg, focusRequester = nameFocus)
                        TextInput(phone, { phone = it }, "Phone (optional)", "Phone",
                            background = t.c.bg, keyboardType = KeyboardType.Phone)
                        error?.let { AppText(it, variant = TypeVariant.Label, color = t.c.expense) }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SmallButton("Cancel", null, t.c.text, null, t.c.border) { editing = false }
                            SmallButton("Save", null, t.c.onInk, t.c.ink, t.c.ink, ::saveEdit)
                        }
                        val n = history.size
                        Row {
                            SmallButton(
                                if (n == 0) "Delete ${person.name}" else "Delete ${person.name} and ${if (n == 1) "1 record" else "$n records"}",
                                "trash-can-outline", t.c.expense, null, t.c.expense, ::remove,
                            )
                        }
                    }
                }

                shown.forEach { b ->
                    val color = when {
                        b.balance > 0 -> t.c.income
                        b.balance < 0 -> t.c.expense
                        else -> t.c.textMuted
                    }
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.clearAndSetSemantics { contentDescription = LoanWords.balanceHeadline(person.name, b.balance, b.currency) }) {
                            val words = when {
                                b.balance > 0 -> "${person.name} owes you"
                                b.balance < 0 -> "You owe ${person.name}"
                                else -> "You and ${person.name} are even"
                            }
                            AppText(words + if (shown.size > 1) " · ${Currencies.get(b.currency).code}" else "",
                                variant = TypeVariant.Small, color = t.c.textMuted)
                            MoneyText(Math.abs(b.balance), b.currency, variant = TypeVariant.AmountXL, color = color, fit = true)
                        }
                        if (b.balance != 0L) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SmallButton("Settle up", "check-all", t.c.onInk, t.c.ink, t.c.ink) { settle(b.currency, b.balance) }
                                SmallButton("Part payment", null, t.c.text, null, t.c.border) {
                                    onRecord(person.id, if (b.balance > 0) LoanDir.GOT else LoanDir.GAVE, b.currency)
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppText("History", Modifier.semantics { heading() }, TypeVariant.Label, color = t.c.textMuted)
                    if (history.isEmpty()) {
                        AppText("No records yet. Use the buttons below when money changes hands.", color = t.c.textMuted)
                    } else {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface)) {
                            history.forEachIndexed { i, h ->
                                val r = h.entry
                                val out = r.dir == LoanDir.GAVE
                                val words = LoanWords.kindWords(h.kind, person.name)
                                val day = Dates.relativeDayLabel(r.epochDay)
                                if (i > 0) Divider()
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 60.dp)
                                        .clickable(role = Role.Button) { onEditRecord(r.id) }
                                        .clearAndSetSemantics {
                                            contentDescription = "$words, ${Money.format(r.amount, r.currency)}, $day" +
                                                (r.note?.let { ", $it" } ?: "") +
                                                ". ${LoanWords.balanceHeadline(person.name, h.balanceAfter, r.currency)} after this."
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(Modifier.size(40.dp).clip(CircleShape).background(t.c.surfaceSunken), contentAlignment = Alignment.Center) {
                                        Icon(if (out) "arrow-top-right" else "arrow-bottom-left", 20.dp, if (out) t.c.expense else t.c.income)
                                    }
                                    Column(Modifier.weight(1f)) {
                                        AppText(words, variant = TypeVariant.Label, maxLines = 1)
                                        AppText(day + (r.note?.let { " · $it" } ?: ""), variant = TypeVariant.Small, color = t.c.textMuted, maxLines = 1)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        MoneyText(r.amount, r.currency, variant = TypeVariant.Label, color = if (out) t.c.expense else t.c.income, bold = true)
                                        AppText(
                                            if (h.balanceAfter == 0L) "even" else "bal. ${Money.format(Math.abs(h.balanceAfter), r.currency)}",
                                            variant = TypeVariant.Small, color = t.c.textMuted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        val first = shown.first().currency
        GaveGotButtons(
            Modifier.align(Alignment.BottomCenter),
            onGave = { onRecord(person.id, LoanDir.GAVE, first) },
            onGot = { onRecord(person.id, LoanDir.GOT, first) },
            gaveLabel = "I gave ${person.name} money",
            gotLabel = "I got money from ${person.name}",
        )
    }
}

/** A 48 dp pill that shares its row equally: filled when `bg` is given, outlined otherwise. */
@Composable
internal fun RowScope.SmallButton(label: String, icon: String?, fg: Color, bg: Color?, border: Color, onClick: () -> Unit) {
    val t = LocalTheme.current
    val shape = RoundedCornerShape(Radius.pill)
    Row(
        Modifier
            .weight(1f)
            .height(48.dp)
            .clip(shape)
            .then(if (bg != null) Modifier.background(bg) else Modifier)
            .border(1.5.dp, border, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, 18.dp, fg)
        BasicText(label, style = t.type(TypeVariant.Label).copy(color = fg, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

/** Shown when a screen's person or record was deleted meanwhile. */
@Composable
internal fun NotFound(message: String, onBack: () -> Unit) {
    val t = LocalTheme.current
    Column(
        Modifier.fillMaxSize().background(t.c.bg).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppText(message, variant = TypeVariant.Heading)
        Box(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(Radius.pill))
                .background(t.c.ink)
                .clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { AppText("Go back", variant = TypeVariant.Heading, color = t.c.onInk) }
    }
}
