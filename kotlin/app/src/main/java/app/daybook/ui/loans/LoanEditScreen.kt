package app.daybook.ui.loans

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.data.LoanDir
import app.daybook.data.LoanEntry
import app.daybook.data.LoanError
import app.daybook.data.LoanInput
import app.daybook.lib.Currencies
import app.daybook.lib.Dates
import app.daybook.lib.Keypad
import app.daybook.lib.Money
import app.daybook.ui.AccountChips
import app.daybook.ui.AppText
import app.daybook.ui.Avatar
import app.daybook.ui.Icon
import app.daybook.ui.ScreenHeader
import app.daybook.ui.IconButton
import app.daybook.ui.Snackbar
import app.daybook.ui.TextInput
import app.daybook.ui.appendCurrencySign
import app.daybook.ui.home.Tabs
import app.daybook.ui.home.appOf
import app.daybook.ui.pickDate
import app.daybook.ui.rememberQuery
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant

private const val NOTE_MAX = 120

/** What this record does to the balance, in words ("Sample Friend will owe you ৳1,500."). */
internal fun afterText(name: String, balance: Long, currency: String): String = when {
    balance == 0L -> "You and $name will be even."
    balance > 0 -> "$name will owe you ${Money.format(balance, currency)}."
    else -> "You will owe $name ${Money.format(-balance, currency)}."
}

/**
 * Lend or borrow: a new record (with an optional person, direction, currency and
 * amount to start from), or edit the record `id`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoanEditScreen(args: Map<String, String>, onBack: () -> Unit) {
    val t = LocalTheme.current
    val app = appOf()
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val recordId = args["id"]?.toLongOrNull()
    val original: LoanEntry? = remember { recordId?.let { app.loans.getLoan(it) } }
    if (args["id"] != null && original == null) {
        NotFound("This record no longer exists", onBack)
        return
    }

    // Start values, worked out once from the route.
    val startPerson = remember {
        original?.personId ?: args["personId"]?.toLongOrNull()?.takeIf { app.loans.getPerson(it) != null }
    }
    val currency = remember { original?.currency ?: args["currency"] ?: settings.mainCurrency }
    val decimals = Currencies.get(currency).decimals
    val startExpr = remember {
        original?.let { Money.toExpression(it.amount, it.currency) }
            ?: args["amount"]?.toLongOrNull()?.takeIf { it > 0 }?.let { Money.toExpression(it, currency) }
            ?: ""
    }

    var personId by rememberSaveable { mutableStateOf(startPerson) }
    var dir by rememberSaveable { mutableStateOf(original?.dir ?: if (args["dir"] == LoanDir.GOT) LoanDir.GOT else LoanDir.GAVE) }
    var expr by rememberSaveable { mutableStateOf(startExpr) }
    var day by rememberSaveable { mutableStateOf(original?.epochDay ?: Dates.today()) }
    var note by rememberSaveable { mutableStateOf(original?.note.orEmpty()) }
    var accountId by rememberSaveable { mutableLongStateOf(original?.accountId ?: app.queries.defaultAccountId("LOAN")) }
    val accounts = remember { app.queries.pickerAccounts(original?.accountId) }
    var query by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val amountFocus = remember { FocusRequester() }
    val nameFocus = remember { FocusRequester() }

    val people = rememberQuery { app.loans.listPeople() }
    val person = people.firstOrNull { it.id == personId }

    // The balance before this record (an edited record's own effect taken out).
    val current = rememberQuery(personId, currency) {
        personId?.let { id -> app.loans.personBalances(id).firstOrNull { it.currency == currency }?.balance } ?: 0L
    }
    val own = if (original != null && original.personId == personId && original.currency == currency) {
        if (original.dir == LoanDir.GAVE) original.amount else -original.amount
    } else 0L
    val before = current - own

    val value = Money.evaluate(expr, currency)
    val after = if (value == null || value <= 0) null else before + if (dir == LoanDir.GAVE) value else -value
    // A repayment fills in the full amount when the balance runs the other way.
    val repays = (dir == LoanDir.GOT && before > 0) || (dir == LoanDir.GAVE && before < 0)

    LaunchedEffect(Unit) {
        runCatching {
            if (original == null && startPerson != null && startExpr.isEmpty()) amountFocus.requestFocus()
            else if (original == null && startPerson == null) nameFocus.requestFocus()
        }
    }

    fun choosePerson(id: Long) {
        personId = id; query = ""; error = null
    }

    fun addTypedPerson() {
        try {
            val existing = app.loans.findPersonByName(query)
            choosePerson(existing?.id ?: app.loans.createPerson(query))
        } catch (e: LoanError) {
            error = e.message
        }
    }

    fun save() {
        val p = person ?: run { error = "Pick who it was with."; return }
        if (value == null || value <= 0) { error = "Type an amount more than zero."; return }
        val input = LoanInput(p.id, dir, value, currency, day, note, accountId)
        try {
            if (original != null) {
                app.loans.updateLoan(original.id, input)
                Snackbar.show("Changes saved", "Undo") { app.loans.revertLoan(original) }
            } else {
                val id = app.loans.addLoan(input)
                val words = if (dir == LoanDir.GAVE) "You gave ${p.name}" else "${p.name} gave you"
                Snackbar.show("$words ${Money.format(value, currency)}", "Undo") { app.loans.deleteLoan(id) }
            }
            keyboard?.hide()
            onBack()
        } catch (e: LoanError) {
            error = e.message
        }
    }

    fun remove() {
        val o = original ?: return
        val removed = app.loans.deleteLoan(o.id)
        if (removed != null) Snackbar.show("Record deleted", "Undo") { app.loans.restoreLoan(removed) }
        onBack()
    }

    val accent = if (dir == LoanDir.GAVE) t.c.expense else t.c.income
    val q = query.trim().lowercase()
    val matches = if (q.isEmpty()) people else people.filter { it.name.lowercase().contains(q) }
    val exact = q.isEmpty() || people.any { it.name.trim().lowercase() == q }

    Column(
        Modifier
            .fillMaxSize()
            .background(t.c.bg)
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
    ) {
        ScreenHeader(if (original != null) "Edit record" else "Lend or borrow", onBack) {
            if (original != null) IconButton("trash-can-outline", "Delete record", ::remove)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Tabs(listOf(LoanDir.GAVE to "I gave", LoanDir.GOT to "I got"), dir) { dir = it }
            AppText(
                if (dir == LoanDir.GAVE) "Money that left you: you lent it, or paid back what you borrowed."
                else "Money that came to you: you borrowed it, or were paid back.",
                variant = TypeVariant.Small, color = t.c.textMuted,
            )

            // Amount
            val amountStyle = t.type(TypeVariant.AmountXL)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 66.dp)
                    .clip(RoundedCornerShape(Radius.input))
                    .background(t.c.surface)
                    .border(2.dp, accent, RoundedCornerShape(Radius.input))
                    .clickable(remember { MutableInteractionSource() }, indication = null) {
                        runCatching { amountFocus.requestFocus() }; keyboard?.show()
                    }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    buildAnnotatedString { appendCurrencySign(currency, Currencies.get(currency).symbol) },
                    style = amountStyle.copy(color = if (expr.isNotEmpty()) t.c.text else t.c.textFaint),
                )
                Box(Modifier.weight(1f).padding(start = 6.dp), contentAlignment = Alignment.CenterStart) {
                    if (expr.isEmpty()) BasicText("0", style = amountStyle.copy(color = t.c.textFaint))
                    BasicTextField(
                        value = expr,
                        onValueChange = { expr = Keypad.normalize(it, decimals).take(Keypad.MAX_EXPRESSION_LENGTH); error = null },
                        modifier = Modifier.fillMaxWidth().focusRequester(amountFocus).semantics { contentDescription = "Amount" },
                        textStyle = amountStyle.copy(color = t.c.text),
                        singleLine = true,
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                    )
                }
            }

            if (person != null && repays && before != 0L) {
                Pill("check-all", "Full amount ${Money.format(Math.abs(before), currency)}", active = false) {
                    expr = Money.toExpression(Math.abs(before), currency)
                }
            }

            AccountChips(accounts, accountId, if (dir == LoanDir.GAVE) "Paid from" else "Received in") { accountId = it }

            // Who
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppText(if (dir == LoanDir.GAVE) "Given to" else "Got from", variant = TypeVariant.Label, color = t.c.textMuted)
                if (person != null) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.tile)).background(t.c.surface).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Avatar(person.name)
                        Column(Modifier.weight(1f)) {
                            AppText(person.name, variant = TypeVariant.Label, maxLines = 1, bold = true)
                            AppText(
                                when {
                                    before == 0L -> "Even right now"
                                    before > 0 -> "Owes you ${Money.format(before, currency)}"
                                    else -> "You owe ${Money.format(-before, currency)}"
                                },
                                variant = TypeVariant.Small, color = t.c.textMuted,
                            )
                        }
                        if (original == null) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(Radius.pill))
                                    .clickable(role = Role.Button) { personId = null }
                                    .semantics { contentDescription = "Change person" }
                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                            ) { AppText("Change", variant = TypeVariant.Small, color = t.c.primary, bold = true) }
                        }
                    }
                } else {
                    TextInput(
                        query, { query = it; error = null }, "Name", "Person's name",
                        focusRequester = nameFocus,
                        onDone = {
                            // Enter picks the person with exactly that name, or adds them.
                            val same = people.firstOrNull { it.name.trim().lowercase() == q }
                            if (same != null) choosePerson(same.id) else if (q.isNotEmpty()) addTypedPerson()
                        },
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        matches.take(12).forEach { p ->
                            Row(
                                Modifier
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(Radius.pill))
                                    .background(t.c.surface)
                                    .clickable(role = Role.Button) { choosePerson(p.id) }
                                    .padding(start = 6.dp, end = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Avatar(p.name, 28.dp)
                                AppText(p.name, variant = TypeVariant.Small, maxLines = 1)
                            }
                        }
                        if (q.isNotEmpty() && !exact) {
                            Row(
                                Modifier
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(Radius.pill))
                                    .background(t.c.ink)
                                    .clickable(role = Role.Button, onClick = ::addTypedPerson)
                                    .padding(start = 10.dp, end = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon("account-plus-outline", 20.dp, t.c.onInk)
                                AppText("Add “${query.trim()}”", variant = TypeVariant.Small, color = t.c.onInk, maxLines = 1)
                            }
                        }
                    }
                    if (people.isEmpty() && q.isEmpty()) {
                        AppText("Type a name to add the first person.", variant = TypeVariant.Small, color = t.c.textMuted)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                // Dark when the record isn't for today, so a back-dated one stands out.
                val notToday = day != Dates.today()
                Pill("calendar-blank-outline", if (notToday) Dates.formatDay(day) else "Today", notToday,
                    spoken = "Date: ${Dates.formatDay(day)}. Change") {
                    keyboard?.hide()
                    pickDate(context, day) { day = it }
                }
                Row(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(Radius.pill))
                        .background(t.c.surface)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon("note-text-outline", 18.dp, t.c.textMuted)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        val style = t.type(TypeVariant.Small)
                        if (note.isEmpty()) BasicText("Note", style = style.copy(color = t.c.textFaint))
                        BasicTextField(
                            value = note,
                            onValueChange = { note = it.take(NOTE_MAX) },
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Note" },
                            textStyle = style.copy(color = t.c.text),
                            singleLine = true,
                            cursorBrush = SolidColor(accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { keyboard?.hide(); focus.clearFocus() }),
                        )
                    }
                }
            }

            if (person != null && after != null) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.tile)).background(t.c.surfaceSunken).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon("scale-balance", 18.dp, t.c.textMuted)
                    AppText(afterText(person.name, after, currency), Modifier.weight(1f), TypeVariant.Small)
                }
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .background(t.c.bg)
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            error?.let { AppText(it, variant = TypeVariant.Label, color = t.c.expense) }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(Radius.pill))
                    .background(t.c.ink)
                    .clickable(role = Role.Button, onClick = ::save),
                contentAlignment = Alignment.Center,
            ) { AppText(if (original != null) "Save changes" else "Save", variant = TypeVariant.Heading, color = t.c.onInk) }
        }
    }
}

/** A 44 dp chip with an icon: ink when active, surface otherwise. */
@Composable
private fun Pill(icon: String, label: String, active: Boolean, spoken: String? = null, onClick: () -> Unit) {
    val t = LocalTheme.current
    Row(
        Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(Radius.pill))
            .background(if (active) t.c.ink else t.c.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, 18.dp, if (active) t.c.onInk else t.c.text)
        AppText(label, variant = TypeVariant.Small, color = if (active) t.c.onInk else t.c.text, maxLines = 1)
    }
}
