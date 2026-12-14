package app.daybook.ui.categories

import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.daybook.data.Category
import app.daybook.data.CategoryError
import app.daybook.data.CategoryInput
import app.daybook.data.CategoryType
import app.daybook.lib.CATEGORY_NAME_MAX
import app.daybook.lib.CategoryIcons
import app.daybook.lib.EMOJI_CHOICES
import app.daybook.ui.AppText
import app.daybook.ui.CategoryIcon
import app.daybook.ui.Icon
import app.daybook.ui.ScreenHeader
import app.daybook.ui.Snackbar
import app.daybook.ui.TextInput
import app.daybook.ui.home.Tabs
import app.daybook.ui.home.appOf
import app.daybook.ui.theme.CategoryColors
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant
import app.daybook.ui.theme.parseHex
import app.daybook.ui.theme.readableOn
import kotlinx.coroutines.launch

/** New category (id null, of `type`), or edit one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryEditScreen(id: Long?, type: String?, onBack: () -> Unit) {
    val t = LocalTheme.current
    val app = appOf()
    val existing: Category? = remember { id?.let { app.queries.getCategory(it) } }
    if (id != null && existing == null) {
        NotFound(onBack)
        return
    }
    val usedBy = remember { existing?.let { app.categories.entryCountFor(it.id) } ?: 0L }
    val initialColor = existing?.color ?: CategoryColors[0].first

    var kind by rememberSaveable { mutableStateOf(existing?.type ?: if (type == CategoryType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE) }
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var icon by rememberSaveable { mutableStateOf(existing?.icon ?: "tag") }
    var isEmoji by rememberSaveable { mutableStateOf(existing?.isEmoji ?: false) }
    var color by rememberSaveable { mutableStateOf(initialColor) }
    var tab by rememberSaveable { mutableStateOf(if (existing?.isEmoji == true) "emoji" else "icons") }
    var search by rememberSaveable { mutableStateOf("") }
    var emojiText by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var iconSectionY by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val accessibility = LocalContext.current.getSystemService(AccessibilityManager::class.java)

    // Keep an imported colour that isn't in our palette.
    val colors = if (CategoryColors.any { it.first.equals(initialColor, ignoreCase = true) }) CategoryColors
    else listOf(initialColor to "Current colour") + CategoryColors

    fun fail(message: String) {
        error = message
        if (accessibility?.isEnabled == true) {
            accessibility.sendAccessibilityEvent(
                android.view.accessibility.AccessibilityEvent.obtain(android.view.accessibility.AccessibilityEvent.TYPE_ANNOUNCEMENT).apply { text.add(message) },
            )
        }
    }

    /** Keeps the search box and its results above the keyboard. */
    fun showIconSection() {
        scope.launch { scroll.animateScrollTo((iconSectionY - with(density) { 8.dp.roundToPx() }).coerceAtLeast(0)) }
    }

    fun choose(next: String, emoji: Boolean) {
        icon = next; isEmoji = emoji; error = null
    }

    val input = CategoryInput(name, icon, isEmoji, color)

    fun save() {
        try {
            if (existing != null) app.categories.update(existing.id, input) else app.categories.create(kind, input)
            Snackbar.show(if (existing != null) "Category saved" else "${name.trim()} added")
            onBack()
        } catch (e: CategoryError) {
            fail(e.message ?: "Couldn't save the category.")
        }
    }

    fun archiveOrDelete() {
        val c = existing ?: return
        try {
            if (usedBy > 0) {
                app.categories.archive(c.id)
                Snackbar.show("${c.name} archived", "Undo") {
                    try {
                        app.categories.restore(c.id, c.position)
                    } catch (_: CategoryError) {
                        Snackbar.show("Couldn't undo: \"${c.name}\" is in use again.")
                    }
                }
            } else {
                val removed = app.categories.delete(c.id)
                if (removed != null) Snackbar.show("${c.name} deleted", "Undo") { app.categories.undelete(removed) }
            }
            onBack()
        } catch (e: CategoryError) {
            fail(e.message ?: "Couldn't do that.")
        }
    }

    fun restore() {
        val c = existing ?: return
        try {
            app.categories.updateAndRestore(c.id, input)
            Snackbar.show("${name.trim()} is back in the list")
            onBack()
        } catch (e: CategoryError) {
            fail(e.duplicateOf?.let { "\"$it\" is already in use. Change the name above, then tap Restore." } ?: (e.message ?: "Couldn't restore it."))
        }
    }

    val archived = existing?.archivedAt != null

    Column(
        Modifier
            .fillMaxSize()
            .background(t.c.bg)
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
    ) {
        ScreenHeader(if (existing != null) "Edit category" else "New category", onBack)
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scroll)
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Live preview, as it will look in lists and the Add sheet.
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CategoryIcon(icon, isEmoji, color, 64.dp)
                Column(Modifier.weight(1f)) {
                    AppText(name.trim().ifEmpty { "Category name" }, variant = TypeVariant.Heading, color = if (name.isBlank()) t.c.textFaint else t.c.text, maxLines = 1)
                    val parts = buildString {
                        append(if (kind == CategoryType.EXPENSE) "Expense" else "Income")
                        if (existing != null) append(" · ${if (usedBy == 1L) "1 entry" else "$usedBy entries"}")
                        if (archived) append(" · archived")
                    }
                    AppText(parts, variant = TypeVariant.Small, color = t.c.textMuted)
                }
            }

            if (existing == null) {
                Tabs(listOf(CategoryType.EXPENSE to "Expense", CategoryType.INCOME to "Income"), kind) { kind = it }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppText("Name", variant = TypeVariant.Label, color = t.c.textMuted)
                val max = maxOf(CATEGORY_NAME_MAX, existing?.name?.length ?: 0)
                TextInput(
                    name,
                    { name = it.take(max); error = null },
                    if (kind == CategoryType.EXPENSE) "e.g. Groceries" else "e.g. Bonus",
                    "Category name",
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppText("Colour", variant = TypeVariant.Label, color = t.c.textMuted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    colors.forEach { (hex, colorName) ->
                        val on = hex.equals(color, ignoreCase = true)
                        Box(
                            Modifier
                                .border(2.dp, if (on) t.c.text else Color.Transparent, CircleShape)
                                .padding(4.dp)
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(parseHex(hex))
                                .border(1.dp, t.c.textFaint, CircleShape)
                                .clickable(role = Role.RadioButton) { color = hex }
                                .semantics { selected = on; contentDescription = colorName },
                            contentAlignment = Alignment.Center,
                        ) { if (on) Icon("check", 18.dp, readableOn(hex)) }
                    }
                }
            }

            Column(
                Modifier.onGloballyPositioned { iconSectionY = it.positionInParent().y.toInt() },
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Tabs(listOf("icons" to "Icons", "emoji" to "Emoji"), tab) { tab = it }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    // 6 per row on a phone, never tiny or huge.
                    val cell = ((minOf(maxWidth, 520.dp) - 40.dp) / 6).let { if (it < 36.dp) 36.dp else it }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (tab == "icons") {
                            TextInput(search, { search = it }, "Search icons (bus, rent, salary…)", "Search icons", icon = "magnify",
                                height = 46.dp, variant = TypeVariant.Label, onFocus = ::showIconSection)
                            val icons = CategoryIcons.search(search)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                icons.forEach { choice ->
                                    val on = !isEmoji && icon == choice.name
                                    Box(
                                        Modifier
                                            .size(cell)
                                            .clip(RoundedCornerShape(Radius.tile))
                                            .background(if (on) parseHex(color) else t.c.surface)
                                            // The ring marks the choice even when the colour is close to the background.
                                            .border(2.dp, if (on) t.c.text else Color.Transparent, RoundedCornerShape(Radius.tile))
                                            .clickable(role = Role.RadioButton) { choose(choice.name, false) }
                                            .semantics { selected = on; contentDescription = choice.label },
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(choice.name, cell * 0.46f, if (on) readableOn(color) else t.c.text) }
                                }
                            }
                            if (icons.isEmpty()) {
                                AppText("No icon matches “${search.trim()}”. Try another word, or use an emoji.", variant = TypeVariant.Small, color = t.c.textMuted)
                            }
                        } else {
                            TextInput(emojiText, {
                                emojiText = it
                                CategoryIcons.firstEmoji(it)?.let { e -> choose(e, true) }
                            }, "Type or paste any emoji", "Type an emoji", icon = "emoticon-outline",
                                height = 46.dp, variant = TypeVariant.Label, onFocus = ::showIconSection)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                EMOJI_CHOICES.forEach { e ->
                                    val on = isEmoji && icon == e
                                    Box(
                                        Modifier
                                            .size(cell)
                                            .clip(RoundedCornerShape(Radius.tile))
                                            .background(t.c.surface)
                                            .border(2.dp, if (on) t.c.text else Color.Transparent, RoundedCornerShape(Radius.tile))
                                            .clickable(role = Role.RadioButton) { choose(e, true) }
                                            .semantics { selected = on; contentDescription = e },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val fontSize = with(density) { (cell * 0.45f).toSp() }
                                        BasicText(e, style = t.type(TypeVariant.Body).copy(fontSize = fontSize, lineHeight = fontSize * 1.3f, textAlign = TextAlign.Center))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (existing != null) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (archived) {
                        AppText("Archived: hidden from the Add sheet. Its entries still show it.", variant = TypeVariant.Small, color = t.c.textMuted)
                        OutlineButton("archive-arrow-up-outline", "Restore category", t.c.text, t.c.border, ::restore)
                    } else {
                        AppText(
                            if (usedBy > 0) "Used by ${if (usedBy == 1L) "1 entry" else "$usedBy entries"}. Archiving hides it from the Add sheet; those entries keep it."
                            else "Not used by any entry, so it can be deleted.",
                            variant = TypeVariant.Small,
                            color = t.c.textMuted,
                        )
                        OutlineButton(
                            if (usedBy > 0) "archive-outline" else "trash-can-outline",
                            if (usedBy > 0) "Archive category" else "Delete category",
                            t.c.expense, t.c.expense, ::archiveOrDelete,
                        )
                    }
                }
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .background(t.c.bg)
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 16.dp),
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
            ) { AppText(if (existing != null) "Save changes" else "Add category", variant = TypeVariant.Heading, color = t.c.onInk) }
        }
    }
}

@Composable
private fun OutlineButton(icon: String, label: String, fg: Color, border: Color, onClick: () -> Unit) {
    val t = LocalTheme.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(Radius.pill))
            .border(1.5.dp, border, RoundedCornerShape(Radius.pill))
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, 20.dp, fg)
        BasicText(label, style = t.type(TypeVariant.Label).copy(color = fg, fontWeight = FontWeight.Bold))
    }
}

/** Shown when a screen's category was deleted meanwhile. */
@Composable
internal fun NotFound(onBack: () -> Unit) {
    val t = LocalTheme.current
    Column(
        Modifier.fillMaxSize().background(t.c.bg).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppText("This category no longer exists", variant = TypeVariant.Heading)
        Box(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(Radius.pill))
                .background(t.c.ink)
                .clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { AppText("Go back", variant = TypeVariant.Heading, color = t.c.onInk) }
    }
}
