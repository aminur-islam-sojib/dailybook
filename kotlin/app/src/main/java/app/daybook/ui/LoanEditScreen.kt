package app.daybook.ui

import android.app.DatePickerDialog
import android.content.DialogInterface
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.DayBookApp
import app.daybook.data.Entries
import app.daybook.data.LoanDir
import app.daybook.data.LoanEntry
import app.daybook.data.LoanError
import app.daybook.data.LoanInput
import app.daybook.data.Loans
import app.daybook.lib.AmountInput
import app.daybook.lib.Currencies
import app.daybook.lib.Dates
import app.daybook.lib.Money
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.Space
import app.daybook.ui.theme.TypeVariant
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

private val LOAN_DIRS = listOf(
    TabItem(LoanDir.GAVE, "I gave"),
    TabItem(LoanDir.GOT, "I got"),
)

private const val LOAN_NOTE_MAX = 120

private fun afterBalanceText(name: String, balance: Long, currency: String): String = when {
    balance == 0L -> "You and $name will be even."
    balance > 0L -> "$name will owe you ${Money.format(balance, currency)}."
    else -> "You will owe $name ${Money.format(-balance, currency)}."
}

/** Add / Edit loan record. Port of src/app/loan-edit.tsx. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoanEditScreen(
    app: DayBookApp,
    loanId: Long?,
    initialPersonId: Long?,
    initialDir: String,
    initialCurrency: String?,
    onBack: () -> Unit,
) {
    val t = LocalTheme.current
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val changeTick by app.db.changes.collectAsStateWithLifecycle()

    val original: LoanEntry? = remember(loanId) { loanId?.let { Loans.getLoan(app.db, it) } }
    if (loanId != null && original == null) {
        Column(
            Modifier.fillMaxSize().background(t.c.bg).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(Space.lg, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppText("This record no longer exists", variant = TypeVariant.Heading)
            PillButton("Go back", "arrow-left", onClick = onBack)
        }
        return
    }

    val currency = original?.currency ?: initialCurrency ?: settings.mainCurrency
    val decimals = remember(currency) { Currencies.get(currency).decimals }

    var personId by remember(loanId) {
        mutableStateOf(
            original?.personId ?: initialPersonId?.takeIf { Loans.getPerson(app.db, it) != null },
        )
    }
    var dir by remember(loanId) { mutableStateOf(original?.dir ?: initialDir) }
    var expr by remember(loanId) {
        mutableStateOf(original?.let { Money.toExpression(it.amount, it.currency) } ?: "")
    }
    var day by remember(loanId) { mutableIntStateOf(original?.epochDay ?: Dates.today()) }
    var note by remember(loanId) { mutableStateOf(original?.note ?: "") }
    var accountId by remember(loanId) {
        mutableLongStateOf(original?.accountId ?: Entries.defaultAccountId(app.db, "LOAN"))
    }
    val accounts = remember(loanId) { Entries.pickerAccounts(app.db, original?.accountId) }
    var query by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val amountFocus = remember { FocusRequester() }
    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(loanId) {
        if (original == null) {
            delay(80)
            if (personId != null) amountFocus.requestFocus() else nameFocus.requestFocus()
        }
    }

    val people = remember(changeTick) { Loans.listPeople(app.db) }
    val selectedPerson = people.find { it.person.id == personId }?.person

    val currentBal = remember(changeTick, personId, currency) {
        if (personId == null) 0L else (Loans.personBalances(app.db, personId!!).find { it.currency == currency }?.balance ?: 0L)
    }
    val ownDelta = if (original != null && original.personId == personId && original.currency == currency) {
        if (original.dir == LoanDir.GAVE) original.amount else -original.amount
    } else {
        0L
    }
    val before = currentBal - ownDelta

    val evaluated = remember(expr, currency) { Money.evaluate(expr, currency) }
    val after = if (evaluated != null && evaluated > 0L) {
        before + if (dir == LoanDir.GAVE) evaluated else -evaluated
    } else {
        null
    }
    val repays = (dir == LoanDir.GOT && before > 0L) || (dir == LoanDir.GAVE && before < 0L)

    fun choosePerson(id: Long) {
        personId = id
        query = ""
        error = null
    }

    fun addTypedPerson() {
        try {
            val existing = Loans.findPersonByName(app.db, query)
            choosePerson(existing?.id ?: Loans.createPerson(app.db, query))
        } catch (e: LoanError) {
            error = e.message ?: "Couldn't add that person."
        }
    }

    fun save() {
        val pid = personId
        val p = selectedPerson
        if (pid == null || p == null) {
            error = "Pick who it was with."
            return
        }
        val amt = evaluated
        if (amt == null || amt <= 0L) {
            error = "Type an amount more than zero."
            return
        }
        val input = LoanInput(pid, dir, amt, currency, day, note, accountId)
        try {
            if (original != null) {
                Loans.updateLoan(app.db, original.id, input)
                SnackbarBus.show("Changes saved", "Undo") { Loans.revertLoan(app.db, original) }
            } else {
                val id = Loans.addLoan(app.db, input)
                val words = if (dir == LoanDir.GAVE) "You gave ${p.name}" else "${p.name} gave you"
                SnackbarBus.show("$words ${Money.format(amt, currency)}", "Undo") { Loans.deleteLoan(app.db, id) }
            }
            keyboard?.hide()
            onBack()
        } catch (e: LoanError) {
            error = e.message ?: "Couldn't save it."
        }
    }

    fun remove() {
        val orig = original ?: return
        val removed = Loans.deleteLoan(app.db, orig.id)
        if (removed != null) {
            SnackbarBus.show("Record deleted", "Undo") { Loans.restoreLoan(app.db, removed) }
        }
        onBack()
    }

    fun pickDate() {
        keyboard?.hide()
        val ymd = Dates.fromEpochDay(day)
        val dlg = DatePickerDialog(
            context,
            { _, y, mZero, d -> day = Dates.toEpochDay(y, mZero + 1, d) },
            ymd.year,
            ymd.month - 1,
            ymd.day,
        )
        dlg.datePicker.firstDayOfWeek = Calendar.SATURDAY
        dlg.datePicker.maxDate = System.currentTimeMillis()
        dlg.setButton(DialogInterface.BUTTON_NEUTRAL, "Today") { _, _ -> day = Dates.today() }
        dlg.show()
    }

    val q = query.trim().lowercase(Locale.ROOT)
    val matches = if (q.isNotEmpty()) people.filter { q in it.person.name.lowercase(Locale.ROOT) } else people
    val exact = if (q.isNotEmpty()) people.any { it.person.name.trim().lowercase(Locale.ROOT) == q } else true
    val accent = if (dir == LoanDir.GAVE) t.c.expense else t.c.income

    Column(
        Modifier
            .fillMaxSize()
            .background(t.c.bg)
            .statusBarsPadding()
            .imePadding(),
    ) {
        // Header
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = Space.md, bottom = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            IconButton("arrow-left", "Back", onBack)
            AppText(
                text = if (original != null) "Edit record" else "Lend or borrow",
                modifier = Modifier.weight(1f).semantics { heading() },
                variant = TypeVariant.Heading,
            )
            if (original != null) {
                IconButton("trash-can-outline", "Delete record", ::remove)
            }
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = Space.xs, bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            Tabs(tabs = LOAN_DIRS, value = dir, onChange = { dir = it })
            AppText(
                text = if (dir == LoanDir.GAVE) {
                    "Money that left you: you lent it, or paid back what you borrowed."
                } else {
                    "Money that came to you: you borrowed it, or were paid back."
                },
                variant = TypeVariant.Small,
                color = t.c.textMuted,
            )

            // Amount box
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.input))
                    .background(t.c.surface)
                    .border(2.dp, accent, RoundedCornerShape(Radius.input))
                    .clickable { amountFocus.requestFocus() }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val xlStyle = t.type(TypeVariant.AmountXL)
                CurrencySign(
                    currency = currency,
                    fontSizeSp = xlStyle.fontSize.value,
                    color = if (expr.isNotEmpty()) t.c.text else t.c.textFaint,
                )
                Spacer(Modifier.width(6.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (expr.isEmpty()) BasicText("0", style = xlStyle.copy(color = t.c.textFaint))
                    BasicTextField(
                        value = expr,
                        onValueChange = {
                            expr = AmountInput.normalize(it, decimals)
                            error = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(amountFocus)
                            .semantics { contentDescription = "Amount" },
                        textStyle = xlStyle.copy(color = t.c.text),
                        singleLine = true,
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                    )
                }
            }

            if (selectedPerson != null && repays && before != 0L) {
                Row(
                    Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(Radius.pill))
                        .background(t.c.surface)
                        .clickable(role = Role.Button) { expr = Money.toExpression(abs(before), currency) }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon("check-all", 18.dp, t.c.text)
                    AppText("Full amount ${Money.format(abs(before), currency)}", variant = TypeVariant.Small)
                }
            }

            if (accounts.size >= 2) {
                AccountChipsRow(
                    accounts = accounts,
                    selectedId = accountId,
                    onSelect = { accountId = it },
                    label = if (dir == LoanDir.GAVE) "Paid from" else "Received in",
                )
            }

            // Person picker
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppText(if (dir == LoanDir.GAVE) "Given to" else "Got from", variant = TypeVariant.Label, color = t.c.textMuted)
                if (selectedPerson != null) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Radius.tile))
                            .background(t.c.surface)
                            .padding(Space.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.md),
                    ) {
                        Avatar(selectedPerson.name)
                        Column(Modifier.weight(1f)) {
                            BasicText(selectedPerson.name, style = t.type(TypeVariant.Label).copy(fontWeight = FontWeight.Bold), maxLines = 1)
                            val curText = when {
                                before == 0L -> "Even right now"
                                before > 0L -> "Owes you ${Money.format(before, currency)}"
                                else -> "You owe ${Money.format(-before, currency)}"
                            }
                            AppText(curText, variant = TypeVariant.Small, color = t.c.textMuted)
                        }
                        if (original == null) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(Radius.tile))
                                    .clickable(role = Role.Button) { personId = null }
                                    .semantics { contentDescription = "Change person" }
                                    .padding(horizontal = Space.sm, vertical = Space.md),
                            ) {
                                BasicText(
                                    "Change",
                                    style = t.type(TypeVariant.Small).copy(color = t.c.primary, fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                    }
                } else {
                    val bodyStyle = t.type(TypeVariant.Body)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(Radius.tile))
                            .background(t.c.surface)
                            .padding(horizontal = Space.lg),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (query.isEmpty()) AppText("Name (e.g. Rony)", color = t.c.textFaint)
                        BasicTextField(
                            value = query,
                            onValueChange = {
                                query = it
                                error = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(nameFocus)
                                .semantics { contentDescription = "Person's name" },
                            textStyle = bodyStyle.copy(color = t.c.text),
                            singleLine = true,
                            cursorBrush = SolidColor(t.c.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                val same = people.find { it.person.name.trim().lowercase(Locale.ROOT) == q }
                                if (same != null) choosePerson(same.person.id) else if (q.isNotEmpty()) addTypedPerson()
                            }),
                        )
                    }

                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Space.sm),
                        verticalArrangement = Arrangement.spacedBy(Space.sm),
                    ) {
                        for (p in matches.take(12)) {
                            Row(
                                Modifier
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(Radius.pill))
                                    .background(t.c.surface)
                                    .clickable(role = Role.Button) { choosePerson(p.person.id) }
                                    .padding(start = 6.dp, end = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                            ) {
                                Avatar(p.person.name, size = 28.dp)
                                AppText(p.person.name, variant = TypeVariant.Small, maxLines = 1)
                            }
                        }
                        if (q.isNotEmpty() && !exact) {
                            Row(
                                Modifier
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(Radius.pill))
                                    .background(t.c.ink)
                                    .clickable(role = Role.Button, onClick = ::addTypedPerson)
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Space.sm),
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

            // Date + Note
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                val isBackDated = day != Dates.today()
                Row(
                    Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(Radius.pill))
                        .background(if (isBackDated) t.c.ink else t.c.surface)
                        .clickable(role = Role.Button, onClick = ::pickDate)
                        .semantics { contentDescription = "Date: ${Dates.formatDay(day)}. Change" }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon("calendar-blank-outline", 18.dp, if (isBackDated) t.c.onInk else t.c.text)
                    AppText(
                        text = if (isBackDated) Dates.formatDay(day) else "Today",
                        variant = TypeVariant.Small,
                        color = if (isBackDated) t.c.onInk else t.c.text,
                    )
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
                    val smallStyle = t.type(TypeVariant.Small)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (note.isEmpty()) AppText("Note", variant = TypeVariant.Small, color = t.c.textFaint)
                        BasicTextField(
                            value = note,
                            onValueChange = { if (it.length <= LOAN_NOTE_MAX) note = it },
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Note" },
                            textStyle = smallStyle.copy(color = t.c.text),
                            singleLine = true,
                            cursorBrush = SolidColor(accent),
                        )
                    }
                }
            }

            if (selectedPerson != null && after != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.tile))
                        .background(t.c.surfaceSunken)
                        .padding(Space.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    Icon("scale-balance", 18.dp, t.c.textMuted)
                    AppText(afterBalanceText(selectedPerson.name, after, currency), Modifier.weight(1f), TypeVariant.Small)
                }
            }
        }

        // Bottom Save bar
        Column(
            Modifier
                .fillMaxWidth()
                .background(t.c.bg)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 10.dp, bottom = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            if (error != null) {
                AppText(
                    text = error!!,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                    variant = TypeVariant.Label,
                    color = t.c.expense,
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(Radius.pill))
                    .background(t.c.ink)
                    .clickable(role = Role.Button, onClick = ::save),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = if (original != null) "Save changes" else "Save",
                    style = t.type(TypeVariant.Heading).copy(color = t.c.onInk),
                )
            }
        }
    }
}
