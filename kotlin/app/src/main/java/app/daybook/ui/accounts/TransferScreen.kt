package app.daybook.ui.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.data.AccountError
import app.daybook.data.FeesCategory
import app.daybook.data.TransferInput
import app.daybook.data.TransferWithFee
import app.daybook.lib.Currencies
import app.daybook.lib.Dates
import app.daybook.lib.Keypad
import app.daybook.lib.Money
import app.daybook.ui.AccountChips
import app.daybook.ui.AppText
import app.daybook.ui.Icon
import app.daybook.ui.IconButton
import app.daybook.ui.RichText
import app.daybook.ui.ScreenHeader
import app.daybook.ui.Snackbar
import app.daybook.ui.appendCurrencySign
import app.daybook.ui.appendMoney
import app.daybook.ui.home.appOf
import app.daybook.ui.loans.NotFound
import app.daybook.ui.pickDate
import app.daybook.ui.rememberQuery
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant

private const val NOTE_MAX = 120

/** What the original transfer did to one account (taken out before showing the new balance). */
private fun effectOf(tr: TransferWithFee?, accountId: Long, currency: String, upTo: Int): Long {
    val t = tr?.transfer ?: return 0
    if (t.currency != currency || t.epochDay > upTo) return 0
    return (if (t.toAccountId == accountId) t.amount else 0) - (if (t.fromAccountId == accountId) t.amount + tr.fee else 0)
}

/**
 * Move money between your own accounts (cash-out, cash-in, ATM): args id (edit),
 * or from and currency (new). Not income or expense; a fee is an expense.
 */
@Composable
fun TransferScreen(args: Map<String, String>, onBack: () -> Unit) {
    val t = LocalTheme.current
    val app = appOf()
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val original: TransferWithFee? = remember { args["id"]?.toLongOrNull()?.let { app.transfers.getWithFee(it) } }
    val pair = remember { if (original == null) app.transfers.defaultPair(args["from"]?.toLongOrNull()) else null }
    val currency = remember { original?.transfer?.currency ?: args["currency"] ?: settings.mainCurrency }
    val accounts = remember { app.queries.pickerAccounts(original?.transfer?.fromAccountId, original?.transfer?.toAccountId) }
    val decimals = Currencies.get(currency).decimals

    var from by rememberSaveable { mutableStateOf(original?.transfer?.fromAccountId ?: pair?.first) }
    var to by rememberSaveable { mutableStateOf(original?.transfer?.toAccountId ?: pair?.second) }
    var expr by rememberSaveable { mutableStateOf(original?.let { Money.toExpression(it.transfer.amount, currency) } ?: "") }
    var feeExpr by rememberSaveable { mutableStateOf(original?.takeIf { it.fee > 0 }?.let { Money.toExpression(it.fee, currency) } ?: "") }
    var day by rememberSaveable { mutableStateOf(original?.transfer?.epochDay ?: Dates.today()) }
    var note by rememberSaveable { mutableStateOf(original?.transfer?.note.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    val amountFocus = remember { FocusRequester() }

    val notFound = args["id"] != null && original == null
    if (notFound) {
        NotFound("This transfer no longer exists", onBack)
        return
    }
    if (from == null || to == null) {
        Column(
            Modifier.fillMaxSize().background(t.c.bg).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppText("Add a second account first", variant = TypeVariant.Heading, align = TextAlign.Center)
            AppText("A transfer moves money between two of your accounts, like bKash and Cash.", color = t.c.textMuted, align = TextAlign.Center)
            Box(
                Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(Radius.pill)).background(t.c.ink)
                    .clickable(role = Role.Button, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { AppText("Go back", variant = TypeVariant.Heading, color = t.c.onInk) }
        }
        return
    }
    val fromId = from!!
    val toId = to!!

    LaunchedEffect(Unit) { if (original == null) runCatching { amountFocus.requestFocus() } }

    val amount = Money.evaluate(expr, currency)
    val fee: Long? = if (feeExpr.isEmpty()) 0L else Money.evaluate(feeExpr, currency)
    fun name(id: Long) = accounts.firstOrNull { it.id == id }?.name.orEmpty()

    // Balances before this transfer, as of today (or its day, if that's later).
    val balances = rememberQuery(fromId, toId, day, currency) {
        val upTo = maxOf(day, Dates.today())
        fun before(id: Long) = app.queries.accountBalance(id, currency, upTo) - effectOf(original, id, currency, upTo)
        before(fromId) to before(toId)
    }

    // Picking the account already on the other side swaps the two.
    fun pickFrom(id: Long) { if (id == to) to = from; from = id; error = null }
    fun pickTo(id: Long) { if (id == from) from = to; to = id; error = null }

    fun save() {
        if (amount == null || amount <= 0) { error = "Type an amount more than zero."; return }
        if (fee == null) { error = "The fee isn’t a valid amount."; return }
        val input = TransferInput(fromId, toId, amount, currency, day, note, fee)
        try {
            if (original != null) {
                app.transfers.update(original.id, input)
                val old = original.toInput()
                Snackbar.show("Changes saved", "Undo") { runCatching { app.transfers.update(original.id, old) } }
            } else {
                val id = app.transfers.add(input)
                Snackbar.show("Moved ${Money.format(amount, currency)} from ${name(fromId)} to ${name(toId)}", "Undo") { app.transfers.delete(id) }
            }
            keyboard?.hide()
            onBack()
        } catch (e: AccountError) {
            error = e.message
        }
    }

    fun remove() {
        val o = original ?: return
        app.transfers.delete(o.id)?.let { removed -> Snackbar.show("Transfer deleted", "Undo") { app.transfers.restore(removed) } }
        onBack()
    }

    val ok = amount != null && amount > 0
    val afterFrom = if (ok) balances.first - amount!! - (fee ?: 0) else null
    val afterTo = if (ok) balances.second + amount!! else null

    Column(Modifier.fillMaxSize().background(t.c.bg).windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))) {
        ScreenHeader(if (original != null) "Edit transfer" else "Move money", onBack) {
            if (original != null) IconButton("trash-can-outline", "Delete transfer", ::remove)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AppText("Money moving between your own accounts (cash-out, cash-in, ATM) isn’t income or expense.", variant = TypeVariant.Small, color = t.c.textMuted)

            AmountBox(expr, { expr = Keypad.normalize(it, decimals).take(Keypad.MAX_EXPRESSION_LENGTH); error = null }, currency, "Amount",
                t.type(TypeVariant.AmountXL), t.c.ink, 2.dp, Radius.input, 66.dp, amountFocus, ::save)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppText("From", variant = TypeVariant.Label, color = t.c.textMuted)
                AccountChips(accounts, fromId, "From", ::pickFrom)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).height(1.dp).background(t.c.border))
                IconButton("swap-vertical", "Swap the two accounts", { val f = from; from = to; to = f }, size = 40.dp)
                Box(Modifier.weight(1f).height(1.dp).background(t.c.border))
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppText("To", variant = TypeVariant.Label, color = t.c.textMuted)
                AccountChips(accounts, toId, "To", ::pickTo)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppText("Fee (if any)", variant = TypeVariant.Label, color = t.c.textMuted)
                AmountBox(feeExpr, { feeExpr = Keypad.normalize(it, decimals).take(Keypad.MAX_EXPRESSION_LENGTH); error = null }, currency, "Fee",
                    t.type(TypeVariant.Amount), if (fee == null) t.c.expense else Color.Transparent, 2.dp, Radius.tile, 52.dp, null, null)
                AppText("A fee is saved as an expense in “${FeesCategory.NAME}”, paid from ${name(fromId)}.", variant = TypeVariant.Small, color = t.c.textMuted)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val notToday = day != Dates.today()
                Row(
                    Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(Radius.pill))
                        .background(if (notToday) t.c.ink else t.c.surface)
                        .clickable(role = Role.Button) { keyboard?.hide(); pickDate(context, day) { day = it } }
                        .semantics { contentDescription = "Date: ${Dates.formatDay(day)}. Change" }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon("calendar-blank-outline", 18.dp, if (notToday) t.c.onInk else t.c.text)
                    AppText(if (notToday) Dates.formatDay(day) else "Today", variant = TypeVariant.Small, color = if (notToday) t.c.onInk else t.c.text, maxLines = 1)
                }
                Row(
                    Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(Radius.pill)).background(t.c.surface).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon("note-text-outline", 18.dp, t.c.textMuted)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        val style = t.type(TypeVariant.Small)
                        if (note.isEmpty()) BasicText("Note (e.g. ATM)", style = style.copy(color = t.c.textFaint), maxLines = 1)
                        BasicTextField(
                            value = note,
                            onValueChange = { note = it.take(NOTE_MAX) },
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Note" },
                            textStyle = style.copy(color = t.c.text),
                            singleLine = true,
                            cursorBrush = SolidColor(t.c.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { keyboard?.hide(); focus.clearFocus() }),
                        )
                    }
                }
            }

            if (afterFrom != null && afterTo != null) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.tile)).background(t.c.surfaceSunken).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon("scale-balance", 18.dp, t.c.textMuted)
                    Column(Modifier.weight(1f)) {
                        RichText(buildAnnotatedString {
                            append("${name(fromId)} will have "); appendMoney(afterFrom, currency, color = if (afterFrom < 0) t.c.expense else null, bold = true)
                        }, variant = TypeVariant.Small)
                        RichText(buildAnnotatedString {
                            append("${name(toId)} will have "); appendMoney(afterTo, currency, color = if (afterTo < 0) t.c.expense else null, bold = true)
                        }, variant = TypeVariant.Small)
                    }
                }
            }
        }

        Column(
            Modifier.fillMaxWidth().background(t.c.bg).padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 16.dp),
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
            ) { AppText(if (original != null) "Save changes" else "Move money", variant = TypeVariant.Heading, color = t.c.onInk) }
        }
    }
}

/** A currency sign and an amount (numbers, + and −) on the surface colour. */
@Composable
internal fun AmountBox(
    value: String,
    onChange: (String) -> Unit,
    currency: String,
    label: String,
    style: TextStyle,
    border: Color,
    borderWidth: Dp,
    radius: Dp,
    minHeight: Dp,
    focusRequester: FocusRequester?,
    onDone: (() -> Unit)?,
) {
    val t = LocalTheme.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(RoundedCornerShape(radius))
            .background(t.c.surface)
            .border(borderWidth, border, RoundedCornerShape(radius))
            .clickable(remember { MutableInteractionSource() }, indication = null) {
                focusRequester?.let { runCatching { it.requestFocus() } }; keyboard?.show()
            }
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            buildAnnotatedString { appendCurrencySign(currency, Currencies.get(currency).symbol) },
            style = style.copy(color = if (value.isNotEmpty()) t.c.text else t.c.textFaint),
        )
        Box(Modifier.weight(1f).padding(start = 6.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) BasicText("0", style = style.copy(color = t.c.textFaint))
            BasicTextField(
                value = value,
                onValueChange = onChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .semantics { contentDescription = label },
                textStyle = style.copy(color = t.c.text),
                singleLine = true,
                cursorBrush = SolidColor(t.c.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (onDone != null) onDone() else { keyboard?.hide(); focus.clearFocus() } }),
            )
        }
    }
}
