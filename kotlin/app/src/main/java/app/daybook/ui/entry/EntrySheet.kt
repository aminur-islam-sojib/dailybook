package app.daybook.ui.entry

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.daybook.DayBookApp
import app.daybook.data.Account
import app.daybook.data.Category
import app.daybook.data.CategoryType
import app.daybook.data.Entry
import app.daybook.data.EntryInput
import app.daybook.lib.Currencies
import app.daybook.lib.Dates
import app.daybook.lib.Keypad
import app.daybook.lib.Money
import app.daybook.ui.AccountChips
import app.daybook.ui.AppText
import app.daybook.ui.CategoryIcon
import app.daybook.ui.Icon
import app.daybook.ui.IconButton
import app.daybook.ui.Snackbar
import app.daybook.ui.appendCurrencySign
import app.daybook.ui.pickDate
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant
import app.daybook.ui.theme.parseHex

/** What the sheet is opened for. */
sealed interface EntryRequest {
    data class Add(val type: String, val currency: String) : EntryRequest
    data class Edit(val id: Long) : EntryRequest
}

private const val NOTE_MAX = 200

/** Everything the form starts with, worked out once when the sheet opens. */
private data class Init(
    val original: Entry?,
    val type: String,
    val currency: String,
    val expr: String,
    val categoryId: Long?,
    val accountId: Long,
    val day: Int,
    val note: String,
)

private fun initialState(app: DayBookApp, request: EntryRequest): Init? = when (request) {
    is EntryRequest.Edit -> {
        val entry = app.entries.get(request.id)
        val category = entry?.let { app.queries.getCategory(it.categoryId) }
        if (entry != null && category != null) {
            Init(entry, category.type, entry.currency, Money.toExpression(entry.amount, entry.currency), entry.categoryId, entry.accountId, entry.epochDay, entry.note ?: "")
        } else {
            null // deleted meanwhile
        }
    }
    is EntryRequest.Add -> Init(
        original = null,
        type = request.type,
        currency = request.currency,
        expr = "",
        categoryId = firstCategory(app, request.type),
        accountId = app.queries.defaultAccountId(request.type),
        day = Dates.today(),
        note = "",
    )
}

private fun firstCategory(app: DayBookApp, type: String): Long? =
    app.entries.lastUsedCategoryId(type) ?: app.queries.activeCategories(type).firstOrNull()?.id

/**
 * The Add / Edit entry sheet: amount, account, category, date, note. The
 * last-used category is preselected and the keyboard's ✓ saves, so a typical
 * add is: open, type the amount, ✓. Port of src/components/entry/EntrySheet.tsx.
 */
@Composable
fun EntrySheet(request: EntryRequest, onClose: () -> Unit) {
    val app = LocalContext.current.applicationContext as DayBookApp
    val init = remember { initialState(app, request) }
    if (init == null) MissingEntry(onClose) else EntryForm(app, init, onClose)
}

@Composable
private fun MissingEntry(onClose: () -> Unit) {
    val t = LocalTheme.current
    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AppText("This entry no longer exists", variant = TypeVariant.Heading)
        AppText("It may have just been deleted.", color = t.c.textMuted)
        SaveButton("Close", t.c.ink, t.c.onInk, enabled = true, onClick = onClose)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryForm(app: DayBookApp, init: Init, onClose: () -> Unit) {
    val t = LocalTheme.current
    val context = LocalContext.current
    val view = LocalView.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val original = init.original
    val currency = init.currency
    val decimals = Currencies.get(currency).decimals

    var type by remember { mutableStateOf(init.type) }
    var expr by remember { mutableStateOf(init.expr) }
    var categoryId by remember { mutableStateOf(init.categoryId) }
    var accountId by remember { mutableLongStateOf(init.accountId) }
    // Once the user picks an account, switching Expense/Income doesn't change it.
    var accountPicked by remember { mutableStateOf(false) }
    val accounts = remember { app.queries.pickerAccounts(original?.accountId) }
    var day by remember { mutableStateOf(init.day) }
    var note by remember { mutableStateOf(init.note) }
    val amountFocus = remember { FocusRequester() }

    val cats = remember(type) {
        val list = app.queries.activeCategories(type).toMutableList()
        // An edited entry may use a category that has since been archived: still show it.
        if (original != null && list.none { it.id == original.categoryId }) {
            app.queries.getCategory(original.categoryId)?.takeIf { it.type == type }?.let { list.add(0, it) }
        }
        list
    }

    val value = Money.evaluate(expr, currency)
    val canSave = value != null && value > 0 && categoryId != null
    val accent = if (type == CategoryType.EXPENSE) t.c.primary else t.c.income

    fun close() {
        keyboard?.hide()
        focus.clearFocus()
        onClose()
    }

    fun switchType(next: String) {
        if (next == type) return
        type = next
        categoryId = firstCategory(app, next)
        if (original == null && !accountPicked) accountId = app.queries.defaultAccountId(next)
    }

    fun save() {
        if (!canSave || value == null) return
        val input = EntryInput(categoryId!!, value, currency, day, note, accountId)
        val now = Dates.today()
        if (original != null) {
            app.entries.update(original.id, input)
            Snackbar.show("Changes saved", "Undo") { app.entries.revert(original) }
        } else {
            val id = app.entries.add(input)
            val what = if (type == CategoryType.EXPENSE) "Expense" else "Income"
            val whenText = if (day == now) "" else " for ${Dates.formatDay(day, now)}"
            val where = if (accounts.size > 1) " · ${accounts.firstOrNull { it.id == accountId }?.name ?: ""}" else ""
            Snackbar.show("$what of ${Money.format(value, currency)} saved$whenText$where", "Undo") { app.entries.delete(id) }
        }
        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.KEYBOARD_TAP)
        close()
    }

    fun remove() {
        if (original == null) return
        app.entries.delete(original.id)?.let { removed -> Snackbar.show("Entry deleted", "Undo") { app.entries.restore(removed) } }
        close()
    }

    // New entries start typing straight away; edits open with the keyboard closed.
    LaunchedEffect(Unit) {
        if (original == null) {
            amountFocus.requestFocus()
            keyboard?.show()
        }
    }

    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TypeSwitch(type, ::switchType)
            Box(Modifier.weight(1f))
            if (original != null) IconButton("trash-can-outline", "Delete entry", ::remove)
        }

        // Amount
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 66.dp)
                .clip(RoundedCornerShape(Radius.input))
                .background(t.c.surface)
                .border(2.dp, accent, RoundedCornerShape(Radius.input))
                .clickable(remember { MutableInteractionSource() }, indication = null) {
                    amountFocus.requestFocus(); keyboard?.show()
                }
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            val amountStyle = t.type(TypeVariant.AmountXL)
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    buildAnnotatedString { appendCurrencySign(currency, Currencies.get(currency).symbol) },
                    style = amountStyle.copy(color = if (expr.isNotEmpty()) t.c.text else t.c.textFaint),
                )
                Box(Modifier.weight(1f).padding(start = 2.dp).heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
                    if (expr.isEmpty()) BasicText("0", style = amountStyle.copy(color = t.c.textFaint))
                    BasicTextField(
                        value = expr,
                        onValueChange = { expr = Keypad.normalize(it, decimals).take(Keypad.MAX_EXPRESSION_LENGTH) },
                        modifier = Modifier.fillMaxWidth().focusRequester(amountFocus).semantics { contentDescription = "Amount" },
                        textStyle = amountStyle.copy(color = t.c.text),
                        singleLine = true,
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                    )
                }
            }
            if (Keypad.hasOperator(expr) && value != null) {
                AppText(
                    "= ${Money.format(value, currency)}" + if (value > 0) "" else "  (must be more than zero)",
                    variant = TypeVariant.Small,
                    color = if (value > 0) t.c.textMuted else t.c.expense,
                )
            }
        }

        AccountChips(accounts, accountId, "Account") { accountPicked = true; accountId = it }

        CategoryGrid(cats, categoryId) { categoryId = it }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            // Dark when the entry isn't for today, so a back-dated entry stands out.
            val active = day != Dates.today()
            Row(
                Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (active) t.c.ink else t.c.surface)
                    .clickable(role = Role.Button) {
                        keyboard?.hide()
                        pickDate(context, day) { day = it }
                    }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon("calendar-blank-outline", 18.dp, if (active) t.c.onInk else t.c.textMuted)
                AppText(Dates.relativeDayLabel(day), variant = TypeVariant.Label, color = if (active) t.c.onInk else t.c.text, maxLines = 1)
            }
            Row(
                Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(50))
                    .background(t.c.surface)
                    .padding(start = 14.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon("note-text-outline", 18.dp, t.c.textMuted)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    val labelStyle = t.type(TypeVariant.Label)
                    if (note.isEmpty()) BasicText("Add note", style = labelStyle.copy(color = t.c.textMuted))
                    BasicTextField(
                        value = note,
                        onValueChange = { note = it.take(NOTE_MAX) },
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Note" },
                        textStyle = labelStyle.copy(color = t.c.text),
                        singleLine = true,
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { keyboard?.hide(); focus.clearFocus() }),
                    )
                }
            }
        }

        SaveButton(
            if (original != null) "Save changes" else "Save",
            if (canSave) accent else t.c.surfaceSunken,
            if (canSave) t.c.onPrimary else t.c.textFaint,
            enabled = canSave,
            onClick = ::save,
        )
    }
}

@Composable
private fun SaveButton(label: String, bg: Color, fg: Color, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(Radius.pill))
            .background(bg)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AppText(label, variant = TypeVariant.Heading, color = fg)
    }
}

@Composable
private fun TypeSwitch(value: String, onChange: (String) -> Unit) {
    val t = LocalTheme.current
    Row(Modifier.clip(RoundedCornerShape(50)).background(t.c.surfaceSunken).padding(4.dp)) {
        listOf(Triple(CategoryType.EXPENSE, "Expense", t.c.primary), Triple(CategoryType.INCOME, "Income", t.c.income)).forEach { (key, label, color) ->
            val on = key == value
            Box(
                Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (on) color else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onChange(key) }
                    .semantics { selected = on }
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(label, style = t.type(TypeVariant.Label).copy(color = if (on) t.c.onPrimary else t.c.textMuted, fontWeight = FontWeight.Bold))
            }
        }
    }
}

private const val COLUMNS = 4

/** Every category in a grid of 4 columns, as tall as it needs to be. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryGrid(categories: List<Category>, selectedId: Long?, onSelect: (Long) -> Unit) {
    val t = LocalTheme.current
    if (categories.isEmpty()) {
        AppText("No categories of this type yet.", variant = TypeVariant.Small, color = t.c.textMuted)
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // The row is 8 dp wider than the content (−4 dp on each side), split into 4.
        val cellWidth: Dp = (maxWidth + 8.dp) / COLUMNS
        FlowRow(Modifier.requiredWidth(maxWidth + 8.dp)) {
            categories.forEach { c ->
                val selected = c.id == selectedId
                val color = parseHex(c.color)
                Column(
                    Modifier
                        .width(cellWidth)
                        .clip(RoundedCornerShape(Radius.tile))
                        .background(if (selected) t.c.surfaceSunken else Color.Transparent)
                        .clickable(role = Role.RadioButton) { onSelect(c.id) }
                        .semantics { this.selected = selected; contentDescription = c.name }
                        .padding(horizontal = 2.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Box(
                        Modifier
                            .border(2.dp, if (selected) color else Color.Transparent, RoundedCornerShape(Radius.tile + 3.dp))
                            .padding(3.dp),
                    ) { CategoryIcon(c.icon, c.isEmoji, c.color, 38.dp) }
                    BasicText(
                        c.name,
                        style = t.type(TypeVariant.Small).copy(color = t.c.text, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}


