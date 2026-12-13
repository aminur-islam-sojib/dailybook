package app.daybook.ui

import android.app.DatePickerDialog
import android.content.DialogInterface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.daybook.DayBookApp
import app.daybook.data.Account
import app.daybook.data.Category
import app.daybook.data.CategoryType
import app.daybook.data.Entries
import app.daybook.data.Entry
import app.daybook.data.EntryInput
import app.daybook.lib.AmountInput
import app.daybook.lib.Currencies
import app.daybook.lib.Dates
import app.daybook.lib.Money
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.Space
import app.daybook.ui.theme.TypeVariant
import app.daybook.ui.theme.parseHex
import kotlinx.coroutines.delay
import java.util.Calendar

sealed interface EntrySheetRequest {
    data class Add(val type: String, val currency: String) : EntrySheetRequest
    data class Edit(val id: Long) : EntrySheetRequest
}

private const val NOTE_MAX = 200
private const val GRID_COLUMNS = 4

private data class EntryInitial(
    val original: Entry?,
    val type: String,
    val currency: String,
    val expr: String,
    val categoryId: Long?,
    val accountId: Long,
    val day: Int,
    val note: String,
)

private fun loadInitial(app: DayBookApp, request: EntrySheetRequest): EntryInitial? = when (request) {
    is EntrySheetRequest.Edit -> {
        val entry = Entries.get(app.db, request.id)
        val category = entry?.let { app.queries.getCategory(it.categoryId) }
        if (entry != null && category != null) {
            EntryInitial(
                original = entry,
                type = category.type,
                currency = entry.currency,
                expr = Money.toExpression(entry.amount, entry.currency),
                categoryId = entry.categoryId,
                accountId = entry.accountId,
                day = entry.epochDay,
                note = entry.note ?: "",
            )
        } else {
            null
        }
    }

    is EntrySheetRequest.Add -> EntryInitial(
        original = null,
        type = request.type,
        currency = request.currency,
        expr = "",
        categoryId = Entries.lastUsedCategoryId(app.db, request.type)
            ?: app.queries.activeCategories(request.type).firstOrNull()?.id,
        accountId = Entries.defaultAccountId(app.db, request.type),
        day = Dates.today(),
        note = "",
    )
}

@Composable
fun EntrySheetOverlay(
    app: DayBookApp,
    request: EntrySheetRequest?,
    openKey: Int,
    onDismiss: () -> Unit,
) {
    val t = LocalTheme.current
    val keyboard = LocalSoftwareKeyboardController.current

    fun close() {
        keyboard?.hide()
        onDismiss()
    }

    if (request != null) {
        BackHandler { close() }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = request != null,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(t.c.scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = ::close,
                    ),
            )
        }

        AnimatedVisibility(
            visible = request != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            val req = request ?: return@AnimatedVisibility
            var dragTotal by remember(openKey) { mutableStateOf(0f) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = Radius.card, topEnd = Radius.card))
                    .background(t.c.bg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .pointerInput(openKey) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (dragTotal > 120f) close()
                                dragTotal = 0f
                            },
                            onDragCancel = { dragTotal = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                if (dragAmount > 0f) dragTotal += dragAmount
                            },
                        )
                    }
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                // Handle indicator
                Box(
                    Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(t.c.textFaint),
                    )
                }

                val init = remember(openKey) { loadInitial(app, req) }
                if (init == null) {
                    MissingEntryContent(onClose = ::close)
                } else {
                    EntryForm(app = app, init = init, openKey = openKey, onClose = ::close)
                }
            }
        }
    }
}

@Composable
private fun MissingEntryContent(onClose: () -> Unit) {
    val t = LocalTheme.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        AppText("This entry no longer exists", variant = TypeVariant.Heading)
        AppText("It may have just been deleted.", color = t.c.textMuted)
        PillButton(label = "Close", icon = "check", onClick = onClose)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryForm(
    app: DayBookApp,
    init: EntryInitial,
    openKey: Int,
    onClose: () -> Unit,
) {
    val t = LocalTheme.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val decimals = remember(init.currency) { Currencies.get(init.currency).decimals }

    var type by remember(openKey) { mutableStateOf(init.type) }
    var expr by remember(openKey) { mutableStateOf(init.expr) }
    var categoryId by remember(openKey) { mutableStateOf(init.categoryId) }
    var accountId by remember(openKey) { mutableLongStateOf(init.accountId) }
    var accountPicked by remember(openKey) { mutableStateOf(false) }
    val accounts = remember(openKey) { Entries.pickerAccounts(app.db, init.original?.accountId) }
    var day by remember(openKey) { mutableIntStateOf(init.day) }
    var note by remember(openKey) { mutableStateOf(init.note) }

    val amountFocus = remember { FocusRequester() }
    LaunchedEffect(openKey) {
        if (init.original == null) {
            delay(80)
            amountFocus.requestFocus()
        }
    }

    val categories = remember(type, openKey) {
        val list = app.queries.activeCategories(type).toMutableList()
        if (init.original != null && list.none { it.id == init.original.categoryId }) {
            val c = app.queries.getCategory(init.original.categoryId)
            if (c != null && c.type == type) list.add(0, c)
        }
        list.toList()
    }

    val evaluated = remember(expr, init.currency) { Money.evaluate(expr, init.currency) }
    val canSave = evaluated != null && evaluated > 0L && categoryId != null
    val accent = if (type == CategoryType.EXPENSE) t.c.primary else t.c.income

    fun switchType(next: String) {
        if (next == type) return
        type = next
        categoryId = Entries.lastUsedCategoryId(app.db, next)
            ?: app.queries.activeCategories(next).firstOrNull()?.id
        if (init.original == null && !accountPicked) {
            accountId = Entries.defaultAccountId(app.db, next)
        }
    }

    fun save() {
        val amount = evaluated ?: return
        val catId = categoryId ?: return
        if (amount <= 0L) return
        val input = EntryInput(
            categoryId = catId,
            amount = amount,
            currency = init.currency,
            epochDay = day,
            note = note,
            accountId = accountId,
        )
        val todayDay = Dates.today()
        val orig = init.original
        if (orig != null) {
            Entries.update(app.db, orig.id, input)
            SnackbarBus.show("Changes saved", "Undo") { Entries.revert(app.db, orig) }
        } else {
            val id = Entries.add(app.db, input)
            val what = if (type == CategoryType.EXPENSE) "Expense" else "Income"
            val whenText = if (day == todayDay) "" else " for ${Dates.formatDay(day, todayDay)}"
            val whereText = if (accounts.size > 1) {
                val accName = accounts.find { it.id == accountId }?.name
                if (accName != null) " · $accName" else ""
            } else {
                ""
            }
            SnackbarBus.show(
                message = "$what of ${Money.format(amount, init.currency)} saved$whenText$whereText",
                actionLabel = "Undo",
            ) { Entries.delete(app.db, id) }
        }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onClose()
    }

    fun remove() {
        val orig = init.original ?: return
        val removed = Entries.delete(app.db, orig.id)
        if (removed != null) {
            SnackbarBus.show("Entry deleted", "Undo") { Entries.restore(app.db, removed) }
        }
        onClose()
    }

    fun openDatePicker() {
        keyboard?.hide()
        val ymd = Dates.fromEpochDay(day)
        val dlg = DatePickerDialog(
            context,
            { _, y, mZero, dayOfMonth -> day = Dates.toEpochDay(y, mZero + 1, dayOfMonth) },
            ymd.year,
            ymd.month - 1,
            ymd.day,
        )
        dlg.datePicker.firstDayOfWeek = Calendar.SATURDAY
        dlg.datePicker.maxDate = System.currentTimeMillis()
        dlg.setButton(DialogInterface.BUTTON_NEUTRAL, "Today") { _, _ -> day = Dates.today() }
        dlg.show()
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = Space.xs, bottom = Space.md),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        // Header: Expense / Income toggle + optional delete
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TypeSwitch(value = type, onChange = ::switchType)
            if (init.original != null) {
                IconButton("trash-can-outline", "Delete entry", ::remove)
            }
        }

        // Amount input box
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 66.dp)
                .clip(RoundedCornerShape(Radius.input))
                .background(t.c.surface)
                .border(2.dp, accent, RoundedCornerShape(Radius.input))
                .clickable { amountFocus.requestFocus() }
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val xlStyle = t.type(TypeVariant.AmountXL)
                CurrencySign(
                    currency = init.currency,
                    fontSizeSp = xlStyle.fontSize.value,
                    color = if (expr.isNotEmpty()) t.c.text else t.c.textFaint,
                )
                Spacer(Modifier.width(4.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (expr.isEmpty()) {
                        BasicText("0", style = xlStyle.copy(color = t.c.textFaint))
                    }
                    BasicTextField(
                        value = expr,
                        onValueChange = { text -> expr = AmountInput.normalize(text, decimals) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(amountFocus)
                            .semantics { contentDescription = "Amount" },
                        textStyle = xlStyle.copy(color = t.c.text),
                        singleLine = true,
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                    )
                }
            }
            if (AmountInput.hasOperator(expr) && evaluated != null) {
                val hint = if (evaluated > 0L) {
                    "= ${Money.format(evaluated, init.currency)}"
                } else {
                    "= ${Money.format(evaluated, init.currency)}  (must be more than zero)"
                }
                AppText(
                    text = hint,
                    variant = TypeVariant.Small,
                    color = if (evaluated > 0L) t.c.textMuted else t.c.expense,
                )
            }
        }

        // Account chips (hidden while only 1 account exists)
        if (accounts.size >= 2) {
            AccountChipsRow(
                accounts = accounts,
                selectedId = accountId,
                onSelect = {
                    accountPicked = true
                    accountId = it
                },
                label = if (type == CategoryType.EXPENSE) "Paid from" else "Received in",
            )
        }

        // 4-column category grid
        CategoryGrid(
            categories = categories,
            selectedId = categoryId,
            onSelect = { categoryId = it },
        )

        // Date chip + Note chip
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            val isBackDated = day != Dates.today()
            Row(
                Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(Radius.pill))
                    .background(if (isBackDated) t.c.ink else t.c.surface)
                    .clickable(role = Role.Button, onClick = ::openDatePicker)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    name = "calendar-blank-outline",
                    size = 18.dp,
                    color = if (isBackDated) t.c.onInk else t.c.textMuted,
                )
                AppText(
                    text = Dates.relativeDayLabel(day),
                    variant = TypeVariant.Label,
                    color = if (isBackDated) t.c.onInk else t.c.text,
                    maxLines = 1,
                )
            }

            Row(
                Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(Radius.pill))
                    .background(t.c.surface)
                    .padding(start = 14.dp, end = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon("note-text-outline", 18.dp, t.c.textMuted)
                val noteStyle = t.type(TypeVariant.Label)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (note.isEmpty()) {
                        AppText("Add note", variant = TypeVariant.Label, color = t.c.textMuted, maxLines = 1)
                    }
                    BasicTextField(
                        value = note,
                        onValueChange = { if (it.length <= NOTE_MAX) note = it },
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Note" },
                        textStyle = noteStyle.copy(color = t.c.text),
                        singleLine = true,
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    )
                }
            }
        }

        // Save button
        val saveBg = if (canSave) accent else t.c.surfaceSunken
        val saveFg = if (canSave) t.c.onPrimary else t.c.textFaint
        Box(
            Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(Radius.pill))
                .background(saveBg)
                .clickable(enabled = canSave, role = Role.Button, onClick = ::save),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = if (init.original != null) "Save changes" else "Save",
                style = t.type(TypeVariant.Heading).copy(color = saveFg),
            )
        }
    }
}

@Composable
private fun TypeSwitch(value: String, onChange: (String) -> Unit) {
    val t = LocalTheme.current
    val options = listOf(
        Triple(CategoryType.EXPENSE, "Expense", t.c.primary),
        Triple(CategoryType.INCOME, "Income", t.c.income),
    )
    Row(
        Modifier
            .clip(RoundedCornerShape(Radius.pill))
            .background(t.c.surfaceSunken)
            .padding(4.dp),
    ) {
        for ((key, label, color) in options) {
            val active = key == value
            Box(
                Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(Radius.pill))
                    .background(if (active) color else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onChange(key) }
                    .semantics { selected = active }
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = label,
                    style = t.type(TypeVariant.Label).copy(
                        color = if (active) t.c.onPrimary else t.c.textMuted,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountChipsRow(
    accounts: List<Account>,
    selectedId: Long,
    onSelect: (Long) -> Unit,
    label: String,
) {
    val t = LocalTheme.current
    FlowRow(
        Modifier.fillMaxWidth().semantics { stateDescription = label },
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        for (a in accounts) {
            val on = a.id == selectedId
            Row(
                Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(Radius.pill))
                    .background(if (on) t.c.ink else t.c.surface)
                    .clickable(role = Role.RadioButton) { onSelect(a.id) }
                    .semantics { selected = on }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(a.icon, 18.dp, if (on) t.c.onInk else parseHex(a.color))
                AppText(a.name, variant = TypeVariant.Label, color = if (on) t.c.onInk else t.c.text, maxLines = 1)
            }
        }
    }
}

@Composable
private fun CategoryGrid(
    categories: List<Category>,
    selectedId: Long?,
    onSelect: (Long) -> Unit,
) {
    val t = LocalTheme.current
    if (categories.isEmpty()) {
        AppText("No categories of this type yet.", variant = TypeVariant.Small, color = t.c.textMuted)
        return
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        for (rowCats in categories.chunked(GRID_COLUMNS)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                for (c in rowCats) {
                    val isSelected = c.id == selectedId
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(Radius.tile))
                            .background(if (isSelected) t.c.surfaceSunken else Color.Transparent)
                            .clickable(role = Role.RadioButton) { onSelect(c.id) }
                            .semantics { selected = isSelected }
                            .padding(horizontal = 2.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Box(
                            Modifier
                                .border(
                                    width = 2.dp,
                                    color = if (isSelected) parseHex(c.color) else Color.Transparent,
                                    shape = RoundedCornerShape(Radius.tile + 3.dp),
                                )
                                .padding(2.dp),
                        ) {
                            CategoryIcon(c.icon, c.isEmoji, c.color, size = 38.dp)
                        }
                        BasicText(
                            text = c.name,
                            style = t.type(TypeVariant.Small).copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            maxLines = 1,
                        )
                    }
                }
                repeat(GRID_COLUMNS - rowCats.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}
