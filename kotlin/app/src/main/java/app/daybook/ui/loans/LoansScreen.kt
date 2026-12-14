package app.daybook.ui.loans

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.daybook.data.LoanDir
import app.daybook.data.PersonRow
import app.daybook.lib.Dates
import app.daybook.lib.LoanWords
import app.daybook.lib.Money
import app.daybook.ui.AppText
import app.daybook.ui.Avatar
import app.daybook.ui.CurrencyChips
import app.daybook.ui.Icon
import app.daybook.ui.MoneyText
import app.daybook.ui.PillButton
import app.daybook.ui.ScreenHeader
import app.daybook.ui.rememberCurrencyChoice
import app.daybook.ui.rememberQuery
import app.daybook.ui.home.appOf
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant

/** Lend & Borrow: what you'll get and give, then everyone with an open balance, then settled people. */
@Composable
fun LoansScreen(
    onBack: () -> Unit,
    onOpenPerson: (Long) -> Unit,
    onNew: (dir: String, currency: String) -> Unit,
) {
    val t = LocalTheme.current
    val app = appOf()
    val choice = rememberCurrencyChoice()
    val currency = choice.currency
    val people = rememberQuery { app.loans.listPeople() }
    val (toGet, toGive) = rememberQuery(currency) { app.loans.owedTotals(currency) }
    val open = people.filter { it.balances.isNotEmpty() }
    val settled = people.filter { it.balances.isEmpty() }

    Box(Modifier.fillMaxSize().background(t.c.bg)) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("Lend & Borrow", onBack)
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CurrencyChips(choice.currencies, currency, choice.set)

                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = "You'll get ${Money.format(toGet, currency)}" }) {
                        AppText("You'll get", variant = TypeVariant.Small, color = t.c.textMuted)
                        MoneyText(toGet, currency, variant = TypeVariant.Amount, color = t.c.income, fit = true)
                    }
                    Box(Modifier.width(1.dp).heightIn(min = 44.dp).background(t.c.border))
                    Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = "You'll give ${Money.format(toGive, currency)}" }) {
                        AppText("You'll give", variant = TypeVariant.Small, color = t.c.textMuted)
                        MoneyText(toGive, currency, variant = TypeVariant.Amount, color = t.c.expense, fit = true)
                    }
                }

                if (people.isEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon("account-cash-outline", 40.dp, t.c.textMuted)
                        AppText("No loans yet", variant = TypeVariant.Label, bold = true)
                        AppText(
                            "When you lend money to someone, or borrow it, note it here. DayBook keeps a running balance with each person.",
                            variant = TypeVariant.Small, color = t.c.textMuted, align = TextAlign.Center,
                        )
                    }
                }

                if (open.isNotEmpty()) PeopleCard("Open", open, muted = false, onOpenPerson)
                if (settled.isNotEmpty()) PeopleCard("Settled", settled, muted = true, onOpenPerson)
            }
        }
        GaveGotButtons(
            Modifier.align(Alignment.BottomCenter),
            onGave = { onNew(LoanDir.GAVE, currency) },
            onGot = { onNew(LoanDir.GOT, currency) },
        )
    }
}

@Composable
private fun PeopleCard(title: String, rows: List<PersonRow>, muted: Boolean, onOpen: (Long) -> Unit) {
    val t = LocalTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppText(title, Modifier.semantics { heading() }, TypeVariant.Label, color = t.c.textMuted)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface)) {
            rows.forEachIndexed { i, p ->
                val main = p.balances.firstOrNull()
                val color = when {
                    main == null -> t.c.textMuted
                    main.balance > 0 -> t.c.income
                    else -> t.c.expense
                }
                if (i > 0) Divider()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .clickable(role = Role.Button) { onOpen(p.id) }
                        .clearAndSetSemantics { contentDescription = "${p.name}, ${LoanWords.balanceWords(p.balances)}" }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Avatar(p.name, 44.dp, if (muted) t.c.textFaint else color)
                    Column(Modifier.weight(1f)) {
                        AppText(p.name, variant = TypeVariant.Label, maxLines = 1, bold = true)
                        AppText(
                            p.lastDay?.let { "Last: ${Dates.relativeDayLabel(it)}" } ?: "No records yet",
                            variant = TypeVariant.Small, color = t.c.textMuted, maxLines = 1,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        if (main != null) {
                            p.balances.forEach { b ->
                                MoneyText(Math.abs(b.balance), b.currency, variant = TypeVariant.Label,
                                    color = if (b.balance > 0) t.c.income else t.c.expense, bold = true)
                            }
                            AppText(
                                when {
                                    p.balances.all { it.balance > 0 } -> "owes you"
                                    p.balances.all { it.balance < 0 } -> "you owe"
                                    else -> "both ways"
                                },
                                variant = TypeVariant.Small, color = t.c.textMuted,
                            )
                        } else {
                            Icon("check-circle-outline", 22.dp, t.c.textMuted)
                        }
                    }
                    Icon("chevron-right", 20.dp, t.c.textFaint)
                }
            }
        }
    }
}

/** A hairline between rows of a card, inset like the rows. */
@Composable
internal fun Divider() {
    val t = LocalTheme.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 1.dp, max = 1.dp).background(t.c.border))
}

/** "I gave" and "I got", side by side at the bottom of the loan screens. */
@Composable
internal fun GaveGotButtons(
    modifier: Modifier,
    onGave: () -> Unit,
    onGot: () -> Unit,
    gaveLabel: String? = null,
    gotLabel: String? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Action("I gave", "arrow-top-right", gaveLabel, onGave)
        Action("I got", "arrow-bottom-left", gotLabel, onGot)
    }
}

@Composable
private fun RowScope.Action(label: String, icon: String, spoken: String?, onClick: () -> Unit) {
    PillButton(
        label, icon, onClick,
        Modifier.weight(1f).then(if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier),
    )
}
