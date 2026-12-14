package app.daybook.ui.categories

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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.daybook.data.CategoryError
import app.daybook.data.CategoryRow
import app.daybook.data.CategoryType
import app.daybook.ui.AppText
import app.daybook.ui.CategoryIcon
import app.daybook.ui.Icon
import app.daybook.ui.IconButton
import app.daybook.ui.ScreenHeader
import app.daybook.ui.Snackbar
import app.daybook.ui.home.Tabs
import app.daybook.ui.home.appOf
import app.daybook.ui.rememberQuery
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant

internal fun entriesLabel(n: Long) = when (n) {
    0L -> "Not used yet"
    1L -> "1 entry"
    else -> "$n entries"
}

/** Expense and income categories: open one to edit it, reorder, restore archived ones, add new ones. */
@Composable
fun CategoriesScreen(onBack: () -> Unit, onOpen: (Long) -> Unit, onNew: (String) -> Unit) {
    val t = LocalTheme.current
    val app = appOf()
    var type by rememberSaveable { mutableStateOf(CategoryType.EXPENSE) }
    var reordering by rememberSaveable { mutableStateOf(false) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    val lists = rememberQuery(type) { app.categories.list(type) }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    fun restore(c: CategoryRow) {
        try {
            app.categories.restore(c.category.id)
            Snackbar.show("${c.category.name} is back in the list")
        } catch (e: CategoryError) {
            // Short enough for the two-line snackbar on a small phone.
            Snackbar.show(e.duplicateOf?.let { "\"$it\" is in use. Open the archived one to rename it." } ?: (e.message ?: "Couldn't restore it."))
        }
    }

    Box(Modifier.fillMaxSize().background(t.c.bg)) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("Categories", onBack) {
                Row(
                    Modifier
                        .height(40.dp)
                        .clip(RoundedCornerShape(Radius.pill))
                        .background(if (reordering) t.c.ink else t.c.surface)
                        .clickable(role = Role.Button) { reordering = !reordering }
                        .semantics { selected = reordering }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val fg = if (reordering) t.c.onInk else t.c.text
                    Icon(if (reordering) "check" else "swap-vertical", 18.dp, fg)
                    BasicText(if (reordering) "Done" else "Reorder", style = t.type(TypeVariant.Label).copy(color = fg, fontWeight = FontWeight.Bold))
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottom + 110.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Tabs(listOf(CategoryType.EXPENSE to "Expense", CategoryType.INCOME to "Income"), type) {
                    type = it
                    showArchived = false
                }
                AppText(
                    if (reordering) "Move categories up or down. The Add sheet shows them in this order."
                    else "Tap a category to change its name, icon or colour.",
                    variant = TypeVariant.Small,
                    color = t.c.textMuted,
                )
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface)) {
                    lists.active.forEachIndexed { i, row ->
                        val c = row.category
                        key(c.id) {
                            if (i > 0) Divider()
                            if (reordering) {
                                // A plain row, so the arrows are separate buttons for TalkBack.
                                CategoryRowLayout(row) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        IconButton("arrow-up", "Move ${c.name} up", { app.categories.move(c.id, -1) }, size = 40.dp, enabled = i > 0)
                                        IconButton(
                                            "arrow-down", "Move ${c.name} down", { app.categories.move(c.id, 1) },
                                            size = 40.dp, enabled = i < lists.active.size - 1,
                                        )
                                    }
                                }
                            } else {
                                CategoryRowLayout(
                                    row,
                                    Modifier
                                        .clickable(role = Role.Button) { onOpen(c.id) }
                                        .semantics(mergeDescendants = true) { contentDescription = "${c.name}, ${entriesLabel(row.entryCount)}" },
                                ) { Icon("chevron-right", 22.dp, t.c.textFaint) }
                            }
                        }
                    }
                }

                if (lists.archived.isNotEmpty() && !reordering) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .clickable(role = Role.Button) { showArchived = !showArchived }
                                .semantics { stateDescription = if (showArchived) "Expanded" else "Collapsed" },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon("archive-outline", 20.dp, t.c.textMuted)
                            AppText("Archived (${lists.archived.size})", Modifier.weight(1f), TypeVariant.Label, t.c.textMuted)
                            Icon(if (showArchived) "chevron-up" else "chevron-down", 22.dp, t.c.textMuted)
                        }
                        if (showArchived) {
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface)) {
                                AppText(
                                    "Hidden from the Add sheet. Old entries still show them.",
                                    Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                                    TypeVariant.Small,
                                    t.c.textMuted,
                                )
                                lists.archived.forEach { row ->
                                    val c = row.category
                                    key(c.id) {
                                        Divider()
                                        Row(
                                            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Box(Modifier.alpha(0.55f)) { CategoryIcon(c.icon, c.isEmoji, c.color, 40.dp) }
                                            Column(
                                                Modifier
                                                    .weight(1f)
                                                    .clickable(role = Role.Button) { onOpen(c.id) }
                                                    .semantics(mergeDescendants = true) {
                                                        contentDescription = "${c.name}, archived, ${entriesLabel(row.entryCount)}"
                                                    },
                                            ) {
                                                AppText(c.name, variant = TypeVariant.Label, maxLines = 1)
                                                AppText(entriesLabel(row.entryCount), variant = TypeVariant.Small, color = t.c.textMuted)
                                            }
                                            Box(
                                                Modifier
                                                    .height(36.dp)
                                                    .clip(RoundedCornerShape(Radius.pill))
                                                    .border(1.dp, t.c.border, RoundedCornerShape(Radius.pill))
                                                    .clickable(role = Role.Button, onClickLabel = "Restore ${c.name}") { restore(row) }
                                                    .semantics { contentDescription = "Restore ${c.name}" }
                                                    .padding(horizontal = 14.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                BasicText("Restore", style = t.type(TypeVariant.Small).copy(color = t.c.text, fontWeight = FontWeight.Bold))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!reordering) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 20.dp, end = 20.dp, bottom = bottom + 16.dp)
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(Radius.pill))
                    .background(t.c.ink)
                    .clickable(role = Role.Button) { onNew(type) },
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon("plus", 22.dp, t.c.onInk)
                BasicText(
                    "New ${if (type == CategoryType.EXPENSE) "expense" else "income"} category",
                    style = t.type(TypeVariant.Label).copy(color = t.c.onInk, fontWeight = FontWeight.Bold),
                )
            }
        }
    }
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(0.5.dp).background(LocalTheme.current.c.border))
}

@Composable
private fun CategoryRowLayout(row: CategoryRow, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit) {
    val t = LocalTheme.current
    val c = row.category
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CategoryIcon(c.icon, c.isEmoji, c.color, 40.dp)
        Column(Modifier.weight(1f)) {
            BasicText(c.name, style = t.type(TypeVariant.Label).copy(color = t.c.text, fontWeight = FontWeight.Bold), maxLines = 1)
            AppText(entriesLabel(row.entryCount), variant = TypeVariant.Small, color = t.c.textMuted)
        }
        trailing()
    }
}
