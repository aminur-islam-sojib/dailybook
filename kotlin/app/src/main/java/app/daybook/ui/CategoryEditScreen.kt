package app.daybook.ui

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.daybook.DayBookApp
import app.daybook.data.Categories
import app.daybook.data.Category
import app.daybook.data.CategoryError
import app.daybook.data.CategoryInput
import app.daybook.data.CategoryType
import app.daybook.lib.CategoryIcons
import app.daybook.lib.ColorsMath
import app.daybook.ui.theme.CategoryColors
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.Space
import app.daybook.ui.theme.TypeVariant
import app.daybook.ui.theme.parseHex
import kotlinx.coroutines.delay
import kotlin.math.max

private enum class IconPickerTab { ICONS, EMOJI }

private val PICKER_TABS = listOf(
    TabItem(IconPickerTab.ICONS, "Icons"),
    TabItem(IconPickerTab.EMOJI, "Emoji"),
)

private val EDIT_TYPE_TABS = listOf(
    TabItem(CategoryType.EXPENSE, "Expense"),
    TabItem(CategoryType.INCOME, "Income"),
)

private const val PICKER_COLUMNS = 6

/** Port of src/app/category-edit.tsx. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryEditScreen(
    app: DayBookApp,
    categoryId: Long?,
    initialType: String,
    onBack: () -> Unit,
) {
    val t = LocalTheme.current
    val existing: Category? = remember(categoryId) { categoryId?.let { app.queries.getCategory(it) } }
    val notFound = categoryId != null && existing == null
    if (notFound) {
        Column(
            Modifier.fillMaxSize().background(t.c.bg).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(Space.lg, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppText("This category no longer exists", variant = TypeVariant.Heading)
            PillButton("Go back", "arrow-left", onClick = onBack)
        }
        return
    }

    val usedBy = remember(existing?.id) { existing?.let { Categories.entryCountFor(app.db, it.id) } ?: 0L }
    var type by remember(categoryId) { mutableStateOf(existing?.type ?: initialType) }
    var name by remember(categoryId) { mutableStateOf(existing?.name ?: "") }
    var icon by remember(categoryId) { mutableStateOf(existing?.icon ?: "tag") }
    var isEmoji by remember(categoryId) { mutableStateOf(existing?.isEmoji ?: false) }
    var color by remember(categoryId) { mutableStateOf(existing?.color ?: CategoryColors.first().first) }
    var tab by remember(categoryId) { mutableStateOf(if (existing?.isEmoji == true) IconPickerTab.EMOJI else IconPickerTab.ICONS) }
    var search by remember { mutableStateOf("") }
    var emojiText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(categoryId) {
        if (existing == null) {
            delay(80)
            nameFocus.requestFocus()
        }
    }

    val colors = remember(existing?.color) {
        val base = CategoryColors
        val cur = existing?.color
        if (cur == null || base.any { it.first.equals(cur, ignoreCase = true) }) {
            base
        } else {
            listOf(cur to "Current colour") + base
        }
    }

    fun chooseIcon(next: String, emoji: Boolean) {
        icon = next
        isEmoji = emoji
        error = null
    }

    fun save() {
        val input = CategoryInput(name, icon, isEmoji, color)
        try {
            if (existing != null) {
                Categories.update(app.db, existing.id, input)
                SnackbarBus.show("Category saved")
            } else {
                Categories.create(app.db, type, input)
                SnackbarBus.show("${name.trim()} added")
            }
            onBack()
        } catch (e: CategoryError) {
            error = e.message ?: "Couldn't save the category."
        }
    }

    fun archiveOrDelete() {
        val ex = existing ?: return
        try {
            if (usedBy > 0L) {
                Categories.archive(app.db, ex.id)
                SnackbarBus.show("${ex.name} archived", "Undo") {
                    try {
                        Categories.restore(app.db, ex.id, ex.position)
                    } catch (_: CategoryError) {
                        SnackbarBus.show("Couldn't undo: \"${ex.name}\" is in use again.")
                    }
                }
            } else {
                val removed = Categories.delete(app.db, ex.id)
                if (removed != null) {
                    SnackbarBus.show("${ex.name} deleted", "Undo") { Categories.undelete(app.db, removed) }
                }
            }
            onBack()
        } catch (e: CategoryError) {
            error = e.message ?: "Couldn't do that."
        }
    }

    fun restore() {
        val ex = existing ?: return
        try {
            Categories.updateAndRestore(app.db, ex.id, CategoryInput(name, icon, isEmoji, color))
            SnackbarBus.show("${name.trim()} is back in the list")
            onBack()
        } catch (e: CategoryError) {
            error = if (e.duplicateOf != null) {
                "\"${e.duplicateOf}\" is already in use. Change the name above, then tap Restore."
            } else {
                e.message ?: "Couldn't restore it."
            }
        }
    }

    val icons = remember(search) { CategoryIcons.searchIcons(search) }
    val isArchived = existing?.archivedAt != null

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
                text = if (existing != null) "Edit category" else "New category",
                modifier = Modifier.semantics { heading() },
                variant = TypeVariant.Heading,
            )
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = Space.xs, bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Live preview
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.card))
                    .background(t.c.surface)
                    .padding(Space.lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.lg),
            ) {
                CategoryIcon(icon, isEmoji, color, size = 64.dp)
                Column(Modifier.weight(1f)) {
                    AppText(
                        text = name.trim().ifEmpty { "Category name" },
                        variant = TypeVariant.Heading,
                        color = if (name.trim().isNotEmpty()) t.c.text else t.c.textFaint,
                        maxLines = 1,
                    )
                    val meta = buildString {
                        append(if (type == CategoryType.EXPENSE) "Expense" else "Income")
                        if (existing != null) append(if (usedBy == 1L) " · 1 entry" else " · $usedBy entries")
                        if (isArchived) append(" · archived")
                    }
                    AppText(meta, variant = TypeVariant.Small, color = t.c.textMuted)
                }
            }

            if (existing == null) {
                Tabs(tabs = EDIT_TYPE_TABS, value = type, onChange = { type = it })
            }

            // Name input
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppText("Name", variant = TypeVariant.Label, color = t.c.textMuted)
                val maxLen = max(CategoryIcons.NAME_MAX, existing?.name?.length ?: 0)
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
                    if (name.isEmpty()) {
                        AppText(
                            text = if (type == CategoryType.EXPENSE) "e.g. Groceries" else "e.g. Bonus",
                            variant = TypeVariant.Body,
                            color = t.c.textFaint,
                        )
                    }
                    BasicTextField(
                        value = name,
                        onValueChange = {
                            if (it.length <= maxLen) {
                                name = it
                                error = null
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(nameFocus)
                            .semantics { contentDescription = "Category name" },
                        textStyle = bodyStyle.copy(color = t.c.text),
                        singleLine = true,
                        cursorBrush = SolidColor(t.c.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    )
                }
            }

            // Colour swatches
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppText("Colour", variant = TypeVariant.Label, color = t.c.textMuted)
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for ((hex, label) in colors) {
                        val on = hex.equals(color, ignoreCase = true)
                        Box(
                            Modifier
                                .border(2.dp, if (on) t.c.text else Color.Transparent, CircleShape)
                                .padding(2.dp)
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(parseHex(hex))
                                .border(1.dp, t.c.textFaint, CircleShape)
                                .clickable(role = Role.RadioButton) { color = hex }
                                .semantics {
                                    selected = on
                                    contentDescription = label
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (on) Icon("check", 18.dp, ColorsMath.readableOn(hex))
                        }
                    }
                }
            }

            // Icons / Emoji picker
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Tabs(tabs = PICKER_TABS, value = tab, onChange = { tab = it })

                if (tab == IconPickerTab.ICONS) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(Radius.tile))
                            .background(t.c.surface)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    ) {
                        Icon("magnify", 20.dp, t.c.textMuted)
                        val labelStyle = t.type(TypeVariant.Label)
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (search.isEmpty()) {
                                AppText("Search icons (bus, rent, salary…)", variant = TypeVariant.Label, color = t.c.textFaint, maxLines = 1)
                            }
                            BasicTextField(
                                value = search,
                                onValueChange = { search = it },
                                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Search icons" },
                                textStyle = labelStyle.copy(color = t.c.text),
                                singleLine = true,
                                cursorBrush = SolidColor(t.c.primary),
                            )
                        }
                    }

                    if (icons.isEmpty()) {
                        AppText(
                            text = "No icon matches “${search.trim()}”. Try another word, or use an emoji.",
                            variant = TypeVariant.Small,
                            color = t.c.textMuted,
                        )
                    } else {
                        for (row in icons.chunked(PICKER_COLUMNS)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                                for (choice in row) {
                                    val on = !isEmoji && icon == choice.name
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(Radius.tile))
                                            .background(if (on) parseHex(color) else t.c.surface)
                                            .border(2.dp, if (on) t.c.text else Color.Transparent, RoundedCornerShape(Radius.tile))
                                            .clickable(role = Role.RadioButton) { chooseIcon(choice.name, false) }
                                            .semantics {
                                                selected = on
                                                contentDescription = choice.label
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(choice.name, 22.dp, if (on) ColorsMath.readableOn(color) else t.c.text)
                                    }
                                }
                                repeat(PICKER_COLUMNS - row.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(Radius.tile))
                            .background(t.c.surface)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    ) {
                        Icon("emoticon-outline", 20.dp, t.c.textMuted)
                        val labelStyle = t.type(TypeVariant.Label)
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (emojiText.isEmpty()) {
                                AppText("Type or paste any emoji", variant = TypeVariant.Label, color = t.c.textFaint, maxLines = 1)
                            }
                            BasicTextField(
                                value = emojiText,
                                onValueChange = { v ->
                                    emojiText = v
                                    CategoryIcons.firstEmoji(v)?.let { chooseIcon(it, true) }
                                },
                                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Type an emoji" },
                                textStyle = labelStyle.copy(color = t.c.text),
                                singleLine = true,
                                cursorBrush = SolidColor(t.c.primary),
                            )
                        }
                    }

                    for (row in CategoryIcons.EMOJI_CHOICES.chunked(PICKER_COLUMNS)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            for (e in row) {
                                val on = isEmoji && icon == e
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(Radius.tile))
                                        .background(t.c.surface)
                                        .border(2.dp, if (on) t.c.text else Color.Transparent, RoundedCornerShape(Radius.tile))
                                        .clickable(role = Role.RadioButton) { chooseIcon(e, true) }
                                        .semantics {
                                            selected = on
                                            contentDescription = e
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    BasicText(e, style = TextStyle(fontSize = 22.sp, lineHeight = 28.sp))
                                }
                            }
                            repeat(PICKER_COLUMNS - row.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Archive / Delete / Restore card
            if (existing != null) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.card))
                        .background(t.c.surface)
                        .padding(Space.lg),
                    verticalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    if (isArchived) {
                        AppText("Archived: hidden from the Add sheet. Its entries still show it.", variant = TypeVariant.Small, color = t.c.textMuted)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(Radius.pill))
                                .border(1.5.dp, t.c.border, RoundedCornerShape(Radius.pill))
                                .clickable(role = Role.Button, onClick = ::restore),
                            horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon("archive-arrow-up-outline", 20.dp, t.c.text)
                            BasicText("Restore category", style = t.type(TypeVariant.Label).copy(fontWeight = FontWeight.Bold))
                        }
                    } else {
                        AppText(
                            text = if (usedBy > 0L) {
                                val countStr = if (usedBy == 1L) "1 entry" else "$usedBy entries"
                                "Used by $countStr. Archiving hides it from the Add sheet; those entries keep it."
                            } else {
                                "Not used by any entry, so it can be deleted."
                            },
                            variant = TypeVariant.Small,
                            color = t.c.textMuted,
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(Radius.pill))
                                .border(1.5.dp, t.c.expense, RoundedCornerShape(Radius.pill))
                                .clickable(role = Role.Button, onClick = ::archiveOrDelete),
                            horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(if (usedBy > 0L) "archive-outline" else "trash-can-outline", 20.dp, t.c.expense)
                            BasicText(
                                text = if (usedBy > 0L) "Archive category" else "Delete category",
                                style = t.type(TypeVariant.Label).copy(color = t.c.expense, fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }
        }

        // Bottom Save bar (rides above keyboard)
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
                    text = if (existing != null) "Save changes" else "Add category",
                    style = t.type(TypeVariant.Heading).copy(color = t.c.onInk),
                )
            }
        }
    }
}
