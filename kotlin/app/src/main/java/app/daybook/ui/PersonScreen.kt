package app.daybook.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.DayBookApp
import app.daybook.data.LoanDir
import app.daybook.data.LoanError
import app.daybook.data.Loans
import app.daybook.lib.Currencies
import app.daybook.lib.CurrencyBalance
import app.daybook.lib.Dates
import app.daybook.lib.LoanWords
import app.daybook.lib.Money
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.Space
import app.daybook.ui.theme.TypeVariant
import kotlin.math.abs

/** One person: balance per currency, settle up, part payment, and history. Port of src/app/loans/[id].tsx. */
@Composable
fun PersonScreen(
    app: DayBookApp,
    personId: Long,
    onBack: () -> Unit,
    onAddLoan: (personId: Long, dir: String, currency: String) -> Unit,
    onEditLoan: (loanId: Long) -> Unit,
) {
    val t = LocalTheme.current
    val context = LocalContext.current
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val changeTick by app.db.changes.collectAsStateWithLifecycle()

    val person = remember(changeTick, personId) { Loans.getPerson(app.db, personId) }
    val balances = remember(changeTick, personId) { Loans.personBalances(app.db, personId) }
    val history = remember(changeTick, personId) { Loans.personHistory(app.db, personId) }

    var editing by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    if (person == null) {
        Column(
            Modifier.fillMaxSize().background(t.c.bg).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(Space.lg, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppText("This person is no longer in your list", variant = TypeVariant.Heading)
            PillButton("Go back", "arrow-left", onClick = onBack)
        }
        return
    }

    val shown = balances.ifEmpty { listOf(CurrencyBalance(settings.mainCurrency, 0L)) }

    fun startEdit() {
        name = person.name
        phone = person.phone ?: ""
        error = null
        editing = true
    }

    fun saveEdit() {
        try {
            Loans.updatePerson(app.db, person.id, name, phone)
            editing = false
        } catch (e: LoanError) {
            error = e.message ?: "Couldn't save."
        }
    }

    fun removePerson() {
        val saved = Loans.deletePerson(app.db, person.id)
        if (saved != null) {
            val n = saved.records.size
            val suffix = when (n) {
                0 -> ""
                1 -> " with 1 record"
                else -> " with $n records"
            }
            SnackbarBus.show("${saved.person.name} deleted$suffix", "Undo") {
                Loans.undeletePerson(app.db, saved)
            }
        }
        onBack()
    }

    fun settle(currency: String, balance: Long) {
        val recordId = Loans.settleUp(app.db, person.id, currency, Dates.today())
        if (recordId != null) {
            val msg = if (balance > 0L) {
                "${person.name} paid you ${Money.format(balance, currency)}. All settled."
            } else {
                "You paid ${person.name} ${Money.format(-balance, currency)}. All settled."
            }
            SnackbarBus.show(msg, "Undo") { Loans.deleteLoan(app.db, recordId) }
        }
    }

    Box(Modifier.fillMaxSize().background(t.c.bg).imePadding()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // Top bar
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = Space.md, bottom = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                IconButton("arrow-left", "Back", onBack)
                Avatar(person.name)
                Column(Modifier.weight(1f)) {
                    AppText(person.name, Modifier.semantics { heading() }, TypeVariant.Heading, maxLines = 1)
                    if (!person.phone.isNullOrEmpty()) {
                        AppText(
                            text = person.phone,
                            modifier = Modifier
                                .clickable(role = Role.Button) {
                                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${person.phone}")))
                                }
                                .semantics { contentDescription = "Call ${person.phone}" },
                            variant = TypeVariant.Small,
                            color = t.c.primary,
                        )
                    }
                }
                if (!editing) {
                    IconButton("pencil-outline", "Edit ${person.name}", ::startEdit)
                }
            }

            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = Space.xs, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(Space.lg),
            ) {
                // Inline person edit card
                if (editing) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Radius.card))
                            .background(t.c.surface)
                            .padding(Space.lg),
                        verticalArrangement = Arrangement.spacedBy(Space.md),
                    ) {
                        val bodyStyle = t.type(TypeVariant.Body)
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(RoundedCornerShape(Radius.tile))
                                .background(t.c.bg)
                                .padding(horizontal = Space.lg),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (name.isEmpty()) AppText("Name", color = t.c.textFaint)
                            BasicTextField(
                                value = name,
                                onValueChange = {
                                    if (it.length <= Loans.PERSON_NAME_MAX) {
                                        name = it
                                        error = null
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Name" },
                                textStyle = bodyStyle.copy(color = t.c.text),
                                singleLine = true,
                                cursorBrush = SolidColor(t.c.primary),
                            )
                        }

                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(RoundedCornerShape(Radius.tile))
                                .background(t.c.bg)
                                .padding(horizontal = Space.lg),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (phone.isEmpty()) AppText("Phone (optional)", color = t.c.textFaint)
                            BasicTextField(
                                value = phone,
                                onValueChange = { phone = it },
                                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Phone" },
                                textStyle = bodyStyle.copy(color = t.c.text),
                                singleLine = true,
                                cursorBrush = SolidColor(t.c.primary),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            )
                        }

                        if (error != null) {
                            AppText(
                                text = error!!,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                                variant = TypeVariant.Label,
                                color = t.c.expense,
                            )
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(Radius.pill))
                                    .border(1.5.dp, t.c.border, RoundedCornerShape(Radius.pill))
                                    .clickable(role = Role.Button) { editing = false },
                                contentAlignment = Alignment.Center,
                            ) {
                                BasicText("Cancel", style = t.type(TypeVariant.Label).copy(fontWeight = FontWeight.Bold))
                            }
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(Radius.pill))
                                    .background(t.c.ink)
                                    .clickable(role = Role.Button, onClick = ::saveEdit),
                                contentAlignment = Alignment.Center,
                            ) {
                                BasicText(
                                    "Save",
                                    style = t.type(TypeVariant.Label).copy(color = t.c.onInk, fontWeight = FontWeight.Bold),
                                )
                            }
                        }

                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(Radius.pill))
                                .border(1.5.dp, t.c.expense, RoundedCornerShape(Radius.pill))
                                .clickable(role = Role.Button, onClick = ::removePerson),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon("trash-can-outline", 18.dp, t.c.expense)
                            val delText = when (history.size) {
                                0 -> "Delete ${person.name}"
                                1 -> "Delete ${person.name} and 1 record"
                                else -> "Delete ${person.name} and ${history.size} records"
                            }
                            BasicText(delText, style = t.type(TypeVariant.Label).copy(color = t.c.expense, fontWeight = FontWeight.Bold))
                        }
                    }
                }

                // Balance card(s)
                for (b in shown) {
                    val color = when {
                        b.balance > 0L -> t.c.income
                        b.balance < 0L -> t.c.expense
                        else -> t.c.textMuted
                    }
                    val repayDir = if (b.balance > 0L) LoanDir.GOT else LoanDir.GAVE
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Radius.card))
                            .background(t.c.surface)
                            .padding(Space.lg),
                        verticalArrangement = Arrangement.spacedBy(Space.md),
                    ) {
                        Column(
                            Modifier.semantics(mergeDescendants = true) {
                                contentDescription = LoanWords.balanceHeadline(person.name, b.balance, b.currency)
                            },
                        ) {
                            val sub = when {
                                b.balance > 0L -> "${person.name} owes you"
                                b.balance < 0L -> "You owe ${person.name}"
                                else -> "You and ${person.name} are even"
                            } + if (shown.size > 1) " · ${Currencies.get(b.currency).code}" else ""
                            AppText(sub, variant = TypeVariant.Small, color = t.c.textMuted)
                            MoneyText(abs(b.balance), b.currency, variant = TypeVariant.AmountXL, color = color, fit = true)
                        }

                        if (b.balance != 0L) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(Radius.pill))
                                        .background(t.c.ink)
                                        .clickable(role = Role.Button) { settle(b.currency, b.balance) },
                                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon("check-all", 18.dp, t.c.onInk)
                                    BasicText(
                                        "Settle up",
                                        style = t.type(TypeVariant.Label).copy(color = t.c.onInk, fontWeight = FontWeight.Bold),
                                    )
                                }
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(Radius.pill))
                                        .border(1.5.dp, t.c.border, RoundedCornerShape(Radius.pill))
                                        .clickable(role = Role.Button) { onAddLoan(person.id, repayDir, b.currency) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    BasicText("Part payment", style = t.type(TypeVariant.Label).copy(fontWeight = FontWeight.Bold))
                                }
                            }
                        }
                    }
                }

                // History
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    AppText("History", Modifier.semantics { heading() }, TypeVariant.Label, t.c.textMuted)
                    if (history.isEmpty()) {
                        AppText("No records yet. Use the buttons below when money changes hands.", color = t.c.textMuted)
                    } else {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(Radius.card))
                                .background(t.c.surface)
                                .padding(horizontal = Space.lg),
                        ) {
                            history.forEachIndexed { idx, row ->
                                val r = row.entry
                                val out = r.dir == LoanDir.GAVE
                                val words = LoanWords.kindWords(row.kind, person.name)
                                val spoken = "$words, ${Money.format(r.amount, r.currency)}, ${Dates.relativeDayLabel(r.epochDay)}" +
                                    (if (r.note != null) ", ${r.note}" else "") +
                                    ". ${LoanWords.balanceHeadline(person.name, row.balanceAfter, r.currency)} after this."

                                if (idx > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(t.c.border))
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 60.dp)
                                        .clickable(role = Role.Button) { onEditLoan(r.id) }
                                        .semantics { contentDescription = spoken }
                                        .padding(vertical = Space.md),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                                ) {
                                    Box(
                                        Modifier.size(40.dp).clip(CircleShape).background(t.c.surfaceSunken),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            name = if (out) "arrow-top-right" else "arrow-bottom-left",
                                            size = 20.dp,
                                            color = if (out) t.c.expense else t.c.income,
                                        )
                                    }
                                    Column(Modifier.weight(1f)) {
                                        AppText(words, variant = TypeVariant.Label, maxLines = 1)
                                        val sub = Dates.relativeDayLabel(r.epochDay) + (if (r.note != null) " · ${r.note}" else "")
                                        AppText(sub, variant = TypeVariant.Small, color = t.c.textMuted, maxLines = 1)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        MoneyText(
                                            minor = r.amount,
                                            currency = r.currency,
                                            variant = TypeVariant.Label,
                                            color = if (out) t.c.expense else t.c.income,
                                            bold = true,
                                        )
                                        val balLabel = if (row.balanceAfter == 0L) {
                                            "even"
                                        } else {
                                            "bal. ${Money.format(abs(row.balanceAfter), r.currency)}"
                                        }
                                        AppText(balLabel, variant = TypeVariant.Small, color = t.c.textMuted)
                                    }
                                }
                            }
                        }
                    }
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
                onClick = { onAddLoan(person.id, LoanDir.GAVE, shown.first().currency) },
                modifier = Modifier.weight(1f),
            )
            PillButton(
                label = "I got",
                icon = "arrow-bottom-left",
                onClick = { onAddLoan(person.id, LoanDir.GOT, shown.first().currency) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}
