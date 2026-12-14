package app.daybook.ui.accounts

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
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.daybook.data.AccountActivityRow
import app.daybook.data.KIND_LABEL
import app.daybook.data.LoanDir
import app.daybook.lib.Currencies
import app.daybook.lib.Dates
import app.daybook.lib.Keypad
import app.daybook.lib.Money
import app.daybook.lib.Periods
import app.daybook.ui.AppText
import app.daybook.ui.CategoryIcon
import app.daybook.ui.CurrencyChips
import app.daybook.ui.Icon
import app.daybook.ui.IconButton
import app.daybook.ui.MoneyText
import app.daybook.ui.RichText
import app.daybook.ui.Snackbar
import app.daybook.ui.TintBadge
import app.daybook.ui.appendCurrencySign
import app.daybook.ui.appendMoney
import app.daybook.ui.home.appOf
import app.daybook.ui.loans.NotFound
import app.daybook.ui.loans.SmallButton
import app.daybook.ui.rememberCurrencyChoice
import app.daybook.ui.rememberQuery
import app.daybook.ui.stats.PeriodPicker
import app.daybook.ui.stats.rememberPeriod
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant
import app.daybook.ui.theme.parseHex

private const val LIMIT = 500

private data class DayGroup(val day: Int, val closing: Long, val items: List<AccountActivityRow>)

/** One account: its balance, what came in and went out in a period, and Set balance. */
@Composable
fun AccountScreen(
    id: Long,
    args: Map<String, String>,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onMove: (from: Long, currency: String) -> Unit,
    onOpenTransfer: (Long) -> Unit,
    onOpenLoan: (Long) -> Unit,
) {
    val t = LocalTheme.current
    val app = appOf()
    val (period, setPeriod) = rememberPeriod(args)
    val choice = rememberCurrencyChoice(args["currency"])
    val currency = choice.currency
    val account = rememberQuery(id) { app.accounts.find(id) }
    val range = period.range
    val money = rememberQuery(id, currency, range) {
        Money4(
            app.queries.accountActivity(id, currency, range, LIMIT),
            app.queries.accountBalance(id, currency, range.start - 1),
            app.queries.accountBalance(id, currency, range.end),
            app.queries.accountBalance(id, currency, Dates.today()),
        )
    }
    val canMove = rememberQuery { app.queries.listActiveAccounts().size > 1 }
    var editing by rememberSaveable { mutableStateOf(false) }

    if (account == null) {
        NotFound("This account no longer exists", onBack)
        return
    }

    // Days newest first, each with the balance at its end (worked back from the period's closing balance).
    val days = remember(money) {
        val groups = mutableListOf<DayGroup>()
        var running = money.closing
        var current: Triple<Int, Long, MutableList<AccountActivityRow>>? = null
        for (r in money.rows) {
            if (current == null || current.first != r.epochDay) {
                current?.let { groups += DayGroup(it.first, it.second, it.third) }
                current = Triple(r.epochDay, running, mutableListOf())
            }
            current.third += r
            running -= r.amount
        }
        current?.let { groups += DayGroup(it.first, it.second, it.third) }
        groups
    }
    // Corrections aren't money in or out (they fix the count), so they get their own line.
    var moneyIn = 0L
    var moneyOut = 0L
    var corrected = 0L
    for (r in money.rows) {
        when {
            r.kind == "correction" -> corrected += r.amount
            r.amount > 0 -> moneyIn += r.amount
            else -> moneyOut -= r.amount
        }
    }
    val archived = account.archivedAt != null

    fun removeCorrection(rowId: Long) {
        app.accounts.deleteAdjustment(rowId)?.let { removed ->
            Snackbar.show("Correction deleted", "Undo") { app.accounts.restoreAdjustment(removed) }
        }
    }

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Column(Modifier.fillMaxSize().background(t.c.bg).windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = top + 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconButton("arrow-left", "Back", onBack)
            TintBadge(account.icon, account.color)
            Column(Modifier.weight(1f)) {
                AppText(account.name, Modifier.semantics { heading() }, TypeVariant.Heading, maxLines = 1)
                AppText((KIND_LABEL[account.kind] ?: account.kind) + if (archived) " · archived" else "", variant = TypeVariant.Small, color = t.c.textMuted)
            }
            IconButton("pencil-outline", "Edit ${account.name}", { onEdit(account.id) })
        }
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PeriodPicker(period, setPeriod)
            CurrencyChips(choice.currencies, currency, choice.set)

            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppText("Balance at the end of ${Periods.title(period)}", variant = TypeVariant.Small, color = t.c.textMuted)
                MoneyText(money.closing, currency, variant = TypeVariant.AmountXL, fit = true, color = if (money.closing < 0) t.c.expense else t.c.text)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Stat("Money in", t.c.income, moneyIn, currency)
                    Stat("Money out", t.c.expense, moneyOut, currency)
                }
                RichText(buildAnnotatedString {
                    append("Started the period with "); appendMoney(money.opening, currency)
                }, variant = TypeVariant.Small, color = t.c.textMuted)
                if (corrected != 0L) {
                    RichText(buildAnnotatedString {
                        append("Balance corrections: "); appendMoney(corrected, currency, Money.Sign.ALWAYS)
                    }, variant = TypeVariant.Small, color = t.c.textMuted)
                }
                if (!archived && !editing) {
                    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canMove) OutlinePill("swap-vertical", "Move money") { onMove(account.id, currency) }
                        OutlinePill("scale-balance", "Set balance") { editing = true }
                    }
                }
            }

            if (editing) SetBalancePanel(account.id, account.name, currency, money.now) { editing = false }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (days.isEmpty()) {
                    AppText("Nothing went in or out of ${account.name} in this period.", Modifier.fillMaxWidth(), color = t.c.textMuted, align = TextAlign.Center)
                } else {
                    days.forEach { g ->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).padding(horizontal = 18.dp, vertical = 12.dp)) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                                    .clearAndSetSemantics { contentDescription = "${Dates.relativeDayLabel(g.day)}, balance ${Money.format(g.closing, currency)}" },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AppText(Dates.relativeDayLabel(g.day), Modifier.weight(1f), TypeVariant.Label, bold = true)
                                RichText(buildAnnotatedString { append("Balance "); appendMoney(g.closing, currency) }, variant = TypeVariant.Small, color = t.c.textMuted)
                            }
                            g.items.forEach { r ->
                                ActivityRow(r, currency, ::removeCorrection) {
                                    when (r.kind) {
                                        "transfer-in", "transfer-out" -> onOpenTransfer(r.id)
                                        "loan" -> onOpenLoan(r.id)
                                    }
                                }
                            }
                        }
                    }
                }
                if (money.rows.size == LIMIT) {
                    AppText(
                        "Showing the latest $LIMIT records. Pick a shorter period to see the rest.",
                        Modifier.fillMaxWidth(), TypeVariant.Small, color = t.c.textMuted, align = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private data class Money4(val rows: List<AccountActivityRow>, val opening: Long, val closing: Long, val now: Long)

@Composable
private fun RowScope.Stat(label: String, dot: Color, minor: Long, currency: String) {
    val t = LocalTheme.current
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
            AppText(label, variant = TypeVariant.Small, color = t.c.textMuted)
        }
        MoneyText(minor, currency, variant = TypeVariant.Label, bold = true, fit = true)
    }
}

/** A 44 dp outlined pill that shares its row equally. */
@Composable
internal fun RowScope.OutlinePill(icon: String, label: String, onClick: () -> Unit) {
    val t = LocalTheme.current
    Row(
        Modifier
            .weight(1f)
            .height(44.dp)
            .clip(RoundedCornerShape(Radius.pill))
            .border(1.dp, t.c.border, RoundedCornerShape(Radius.pill))
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, 18.dp, t.c.text)
        AppText(label, variant = TypeVariant.Label, maxLines = 1)
    }
}

private data class Described(val icon: String?, val title: String, val detail: String?)

/** What one row shows: icon, title and the line under it. */
private fun describe(r: AccountActivityRow): Described = when (r.kind) {
    "entry" -> Described(null, r.title.orEmpty(), r.note)
    "loan" -> Described("account-cash-outline", "${if (r.dir == LoanDir.GAVE) "Given to" else "Got from"} ${r.title}", r.note)
    "transfer-out" -> Described("arrow-top-right", "To ${r.title}", r.note)
    "transfer-in" -> Described("arrow-bottom-left", "From ${r.title}", r.note)
    else -> Described("scale-balance", "Correction", r.note ?: "From Set balance")
}

@Composable
private fun ActivityRow(row: AccountActivityRow, currency: String, onDeleteCorrection: (Long) -> Unit, onOpen: () -> Unit) {
    val t = LocalTheme.current
    val d = describe(row)
    val tint = row.color?.let { parseHex(it) } ?: t.c.textMuted
    val opens = row.kind == "transfer-in" || row.kind == "transfer-out" || row.kind == "loan"
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(t.c.border))
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (opens) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (d.icon == null) {
                CategoryIcon(row.icon ?: "shape-outline", row.isEmoji, row.color ?: "#6E655C", 36.dp)
            } else {
                Box(Modifier.size(36.dp).clip(CircleShape).background(tint.copy(alpha = 0x22 / 255f)), contentAlignment = Alignment.Center) {
                    Icon(d.icon, 18.dp, tint)
                }
            }
            Column(Modifier.weight(1f)) {
                AppText(d.title, variant = TypeVariant.Label, maxLines = 1)
                d.detail?.let { AppText(it, variant = TypeVariant.Small, color = t.c.textMuted, maxLines = 2) }
            }
            MoneyText(row.amount, currency, variant = TypeVariant.Label, sign = Money.Sign.ALWAYS, bold = true,
                color = if (row.amount < 0) t.c.text else t.c.income)
            if (row.kind == "correction") IconButton("delete-outline", "Delete correction", { onDeleteCorrection(row.id) }, size = 36.dp)
        }
    }
}

/** "How much is really in bKash?" Saves the difference as a correction (not income or expense). */
@Composable
private fun SetBalancePanel(accountId: Long, accountName: String, currency: String, now: Long, onDone: () -> Unit) {
    val t = LocalTheme.current
    val app = appOf()
    val decimals = Currencies.get(currency).decimals
    var text by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    fun save() {
        val target = Money.parse(text, currency) ?: run { error = "Enter the amount you have now."; return }
        val saved = app.accounts.setBalance(accountId, currency, target, Dates.today())
        onDone()
        if (saved == null) {
            Snackbar.show("$accountName already has ${Money.format(target, currency)}")
        } else {
            Snackbar.show("$accountName set to ${Money.format(target, currency)}", "Undo") { app.accounts.deleteAdjustment(saved.id) }
        }
    }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AppText("Set balance", variant = TypeVariant.Heading)
        AppText(
            "DayBook says $accountName has ${Money.format(now, currency)} today. Enter what you really have; the difference is saved as a correction, not as income or expense.",
            variant = TypeVariant.Small, color = t.c.textMuted,
        )
        val style = t.type(TypeVariant.Amount)
        Row(
            Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(RoundedCornerShape(Radius.card))
                .border(1.dp, if (error != null) t.c.expense else t.c.border, RoundedCornerShape(Radius.card))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText(buildAnnotatedString { appendCurrencySign(currency, Currencies.get(currency).symbol) }, style = style)
            Box(Modifier.weight(1f).heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
                if (text.isEmpty()) BasicText(Money.toExpression(now, currency).ifEmpty { "0" }, style = style.copy(color = t.c.textFaint))
                BasicTextField(
                    value = text,
                    onValueChange = { text = Keypad.normalize(it, decimals).filter { c -> c != '+' && c != '-' }; error = null },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "New balance of $accountName" },
                    textStyle = style.copy(color = t.c.text),
                    singleLine = true,
                    cursorBrush = SolidColor(t.c.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                )
            }
        }
        error?.let { AppText(it, variant = TypeVariant.Small, color = t.c.expense) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SmallButton("Cancel", null, t.c.text, t.c.bg, t.c.bg, onDone)
            SmallButton("Save", null, t.c.onInk, t.c.ink, t.c.ink, ::save)
        }
    }
}
