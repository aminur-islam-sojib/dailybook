package app.daybook.ui.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.data.ACCOUNT_PRESETS
import app.daybook.data.AccountError
import app.daybook.data.AccountInput
import app.daybook.data.SetupItem
import app.daybook.lib.Currencies
import app.daybook.lib.Dates
import app.daybook.lib.Keypad
import app.daybook.lib.Money
import app.daybook.ui.AppText
import app.daybook.ui.Icon
import app.daybook.ui.ScreenHeader
import app.daybook.ui.Snackbar
import app.daybook.ui.TintBadge
import app.daybook.ui.appendCurrencySign
import app.daybook.ui.home.appOf
import app.daybook.ui.loans.Divider
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant

private data class Line(val key: String, val accountId: Long?, val name: String, val icon: String, val color: String, val preset: AccountInput?)

/** One screen to say where money is kept and how much is in each place right now. */
@Composable
fun AccountsSetupScreen(onBack: () -> Unit, onOther: () -> Unit) {
    val t = LocalTheme.current
    val app = appOf()
    val focus = LocalFocusManager.current
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val currency = remember { settings.mainCurrency }
    val decimals = Currencies.get(currency).decimals

    // Existing accounts first (usually just Cash), then the presets not yet made.
    val lines = remember {
        val existing = app.queries.listActiveAccounts()
        val taken = existing.map { it.name.trim().lowercase() }.toSet()
        existing.map { Line("a${it.id}", it.id, it.name, it.icon, it.color, null) } +
            ACCOUNT_PRESETS.filter { it.name.lowercase() !in taken }.map { Line(it.name, null, it.name, it.icon, it.color, it) }
    }
    val now = remember { lines.filter { it.accountId != null }.associate { it.key to app.queries.accountBalance(it.accountId!!, currency, Dates.today()) } }
    val ticked = remember { mutableStateListOf<String>().apply { addAll(lines.filter { it.accountId != null }.map { it.key }) } }
    val amounts = remember { mutableStateMapOf<String, String>() }
    var error by remember { mutableStateOf<String?>(null) }

    fun toggle(l: Line) {
        if (l.accountId != null) return // existing accounts stay
        if (l.key in ticked) ticked.remove(l.key) else ticked.add(l.key)
        error = null
    }

    fun save() {
        val items = mutableListOf<SetupItem>()
        for (l in lines) {
            if (l.key !in ticked) continue
            val text = amounts[l.key]?.trim().orEmpty()
            val balance = if (text.isEmpty()) null else Money.parse(text, currency)
            if (text.isNotEmpty() && balance == null) { error = "The amount for ${l.name} isn’t a valid number."; return }
            items += if (l.accountId != null) SetupItem(accountId = l.accountId, balance = balance) else SetupItem(input = l.preset, balance = balance)
        }
        if (items.none { it.input != null } && items.none { it.balance != null }) { error = "Tick an account or type an amount."; return }
        try {
            val result = app.accounts.setUp(items, currency, Dates.today())
            app.settings.update { it.copy(accountsSetupDismissed = true) }
            val added = result.accountIds.size
            Snackbar.show(if (added > 0) "$added account${if (added == 1) "" else "s"} added" else "Balances saved", "Undo") { app.accounts.undoSetUp(result) }
            onBack()
        } catch (e: AccountError) {
            error = e.message
        }
    }

    Column(Modifier.fillMaxSize().background(t.c.bg).windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))) {
        ScreenHeader("Set up your accounts", onBack)
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppText(
                "Tick where you keep money and type what each holds right now. These amounts start each account’s balance; they aren’t income. Leave one empty to start it at its current amount.",
                variant = TypeVariant.Small, color = t.c.textMuted,
            )
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface)) {
                lines.forEachIndexed { i, l ->
                    if (i > 0) Divider()
                    val on = l.key in ticked
                    val current = now[l.key]
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable(enabled = l.accountId == null, role = Role.Checkbox) { toggle(l) }
                                .semantics { selected = on; contentDescription = l.name },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(if (on) "check-circle" else "radiobox-blank", 24.dp,
                                if (on) (if (l.accountId != null) t.c.textFaint else t.c.primary) else t.c.textFaint)
                            TintBadge(l.icon, l.color, 36.dp, 20.dp)
                            Column(Modifier.weight(1f)) {
                                AppText(l.name, variant = TypeVariant.Label, maxLines = 1, bold = true)
                                current?.let { AppText("Now ${Money.format(it, currency)}", variant = TypeVariant.Small, color = t.c.textMuted, maxLines = 1) }
                            }
                        }
                        if (on) {
                            val style = t.type(TypeVariant.Label)
                            Row(
                                Modifier.width(118.dp).height(44.dp).clip(RoundedCornerShape(Radius.tile)).background(t.c.bg).padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                BasicText(buildAnnotatedString { appendCurrencySign(currency, Currencies.get(currency).symbol) }, style = style.copy(color = t.c.textMuted))
                                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                                    val value = amounts[l.key].orEmpty()
                                    if (value.isEmpty()) {
                                        BasicText(current?.let { Money.toExpression(it, currency).substringBefore('.') } ?: "0",
                                            style = style.copy(color = t.c.textFaint, textAlign = TextAlign.End))
                                    }
                                    BasicTextField(
                                        value = value,
                                        onValueChange = { amounts[l.key] = Keypad.normalize(it, decimals).filter { c -> c != '+' && c != '-' }; error = null },
                                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "What ${l.name} holds now" },
                                        textStyle = style.copy(color = t.c.text, textAlign = TextAlign.End),
                                        singleLine = true,
                                        cursorBrush = SolidColor(t.c.primary),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOther).padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon("plus", 20.dp, t.c.primary)
                AppText("Another account (e.g. your bank’s name)", variant = TypeVariant.Label, color = t.c.primary, bold = true)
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
            ) { AppText("Save", variant = TypeVariant.Heading, color = t.c.onInk) }
        }
    }
}
