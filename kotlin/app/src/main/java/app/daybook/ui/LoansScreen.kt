package app.daybook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.DayBookApp
import app.daybook.data.LoanDir
import app.daybook.data.Loans
import app.daybook.data.PersonRow
import app.daybook.lib.Dates
import app.daybook.lib.LoanWords
import app.daybook.lib.Money
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.Space
import app.daybook.ui.theme.TypeVariant
import kotlin.math.abs

/** Port of src/app/loans/index.tsx. */
@Composable
fun LoansScreen(
    app: DayBookApp,
    onBack: () -> Unit,
    onOpenPerson: (Long) -> Unit,
    onAddLoan: (dir: String, currency: String) -> Unit,
) {
    val t = LocalTheme.current
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val changeTick by app.db.changes.collectAsStateWithLifecycle()

    val currencies = remember(changeTick, settings.mainCurrency) {
        app.queries.currenciesInUse(settings.mainCurrency)
    }
    var pickedCurrency by remember { mutableStateOf<String?>(null) }
    val currency = if (pickedCurrency != null && pickedCurrency in currencies) pickedCurrency!! else settings.mainCurrency

    val people = remember(changeTick) { Loans.listPeople(app.db) }
    val totals = remember(changeTick, currency) { Loans.owedTotals(app.db, currency) }
    val open = remember(people) { people.filter { it.balances.isNotEmpty() } }
    val settled = remember(people) { people.filter { it.balances.isEmpty() } }

    Box(Modifier.fillMaxSize().background(t.c.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = Space.md, bottom = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                IconButton("arrow-left", "Back", onBack)
                AppText("Lend & Borrow", Modifier.semantics { heading() }, TypeVariant.Heading)
            }

            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = Space.xs, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(Space.lg),
            ) {
                if (currencies.size > 1) {
                    CurrencyChipsRow(currencies = currencies, selected = currency, onSelect = { pickedCurrency = it })
                }

                // Totals strip
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .clip(RoundedCornerShape(Radius.card))
                        .background(t.c.surface)
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.lg),
                ) {
                    Column(
                        Modifier
                            .weight(1f)
                            .semantics(mergeDescendants = true) {
                                contentDescription = "You'll get ${Money.format(totals.toGet, currency)}"
                            },
                    ) {
                        AppText("You'll get", variant = TypeVariant.Small, color = t.c.textMuted)
                        MoneyText(totals.toGet, currency, variant = TypeVariant.Amount, color = t.c.income, fit = true)
                    }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(t.c.border))
                    Column(
                        Modifier
                            .weight(1f)
                            .semantics(mergeDescendants = true) {
                                contentDescription = "You'll give ${Money.format(totals.toGive, currency)}"
                            },
                    ) {
                        AppText("You'll give", variant = TypeVariant.Small, color = t.c.textMuted)
                        MoneyText(totals.toGive, currency, variant = TypeVariant.Amount, color = t.c.expense, fit = true)
                    }
                }

                if (people.isEmpty()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Radius.card))
                            .background(t.c.surface)
                            .padding(Space.xl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Space.sm),
                    ) {
                        Icon("account-cash-outline", 40.dp, t.c.textMuted)
                        BasicText("No loans yet", style = t.type(TypeVariant.Label).copy(fontWeight = FontWeight.Bold))
                        AppText(
                            text = "When you lend money to someone, or borrow it, note it here. DayBook keeps a running balance with each person.",
                            variant = TypeVariant.Small,
                            color = t.c.textMuted,
                            align = TextAlign.Center,
                        )
                    }
                }

                if (open.isNotEmpty()) {
                    PeopleCard(title = "Open", rows = open, muted = false, onOpenPerson = onOpenPerson)
                }
                if (settled.isNotEmpty()) {
                    PeopleCard(title = "Settled", rows = settled, muted = true, onOpenPerson = onOpenPerson)
                }
            }
        }

        // Bottom I gave / I got actions
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(t.c.bg)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = Space.lg),
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            PillButton(
                label = "I gave",
                icon = "arrow-top-right",
                onClick = { onAddLoan(LoanDir.GAVE, currency) },
                modifier = Modifier.weight(1f),
            )
            PillButton(
                label = "I got",
                icon = "arrow-bottom-left",
                onClick = { onAddLoan(LoanDir.GOT, currency) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PeopleCard(
    title: String,
    rows: List<PersonRow>,
    muted: Boolean,
    onOpenPerson: (Long) -> Unit,
) {
    val t = LocalTheme.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        AppText(title, Modifier.semantics { heading() }, TypeVariant.Label, t.c.textMuted)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.card))
                .background(t.c.surface)
                .padding(horizontal = Space.lg),
        ) {
            rows.forEachIndexed { idx, row ->
                val p = row.person
                val main = row.balances.firstOrNull()
                val avatarColor = when {
                    muted -> t.c.textFaint
                    main == null -> t.c.textMuted
                    main.balance > 0L -> t.c.income
                    else -> t.c.expense
                }
                val words = remember(row.balances) { LoanWords.balanceWords(row.balances) }

                if (idx > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(t.c.border))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .clickable(role = Role.Button) { onOpenPerson(p.id) }
                        .semantics { contentDescription = "${p.name}, $words" }
                        .padding(vertical = Space.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    Avatar(p.name, size = 44.dp, color = avatarColor)
                    Column(Modifier.weight(1f)) {
                        BasicText(p.name, style = t.type(TypeVariant.Label).copy(fontWeight = FontWeight.Bold), maxLines = 1)
                        val sub = row.lastDay?.let { "Last: ${Dates.relativeDayLabel(it)}" } ?: "No records yet"
                        AppText(sub, variant = TypeVariant.Small, color = t.c.textMuted, maxLines = 1)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        if (main != null) {
                            for (b in row.balances) {
                                MoneyText(
                                    minor = abs(b.balance),
                                    currency = b.currency,
                                    variant = TypeVariant.Label,
                                    color = if (b.balance > 0L) t.c.income else t.c.expense,
                                    bold = true,
                                )
                            }
                            val dirWord = when {
                                row.balances.all { it.balance > 0L } -> "owes you"
                                row.balances.all { it.balance < 0L } -> "you owe"
                                else -> "both ways"
                            }
                            AppText(dirWord, variant = TypeVariant.Small, color = t.c.textMuted)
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
