package app.daybook.ui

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.DayBookApp
import app.daybook.data.Categories
import app.daybook.data.CategoryError
import app.daybook.data.CategoryRow
import app.daybook.data.CategoryType
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.Space
import app.daybook.ui.theme.TypeVariant

private val CAT_TYPE_TABS = listOf(
    TabItem(CategoryType.EXPENSE, "Expense"),
    TabItem(CategoryType.INCOME, "Income"),
)

private fun entriesLabel(n: Long): String = when (n) {
    0L -> "Not used yet"
    1L -> "1 entry"
    else -> "$n entries"
}

/** Port of src/app/categories.tsx. */
@Composable
fun CategoriesScreen(
    app: DayBookApp,
    onBack: () -> Unit,
    onOpenCategoryDetail: (Long) -> Unit,
    onOpenCategoryCreate: (String) -> Unit,
) {
    val t = LocalTheme.current
    val changeTick by app.db.changes.collectAsStateWithLifecycle()
    var type by remember { mutableStateOf(CategoryType.EXPENSE) }
    var reordering by remember { mutableStateOf(false) }
    var showArchived by remember { mutableStateOf(false) }

    val (active, archived) = remember(changeTick, type) { Categories.list(app.db, type) }

    fun restore(row: CategoryRow) {
        val c = row.category
        try {
            Categories.restore(app.db, c.id)
            SnackbarBus.show("${c.name} is back in the list")
        } catch (e: CategoryError) {
            val msg = if (e.duplicateOf != null) {
                "\"${e.duplicateOf}\" is in use. Open the archived one to rename it."
            } else {
                e.message ?: "Couldn't restore it."
            }
            SnackbarBus.show(msg)
        }
    }

    Box(Modifier.fillMaxSize().background(t.c.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // Top bar
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = Space.md, bottom = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                IconButton("arrow-left", "Back", onBack)
                AppText("Categories", Modifier.weight(1f).semantics { heading() }, TypeVariant.Heading)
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
                    Icon(if (reordering) "check" else "swap-vertical", 18.dp, if (reordering) t.c.onInk else t.c.text)
                    BasicText(
                        text = if (reordering) "Done" else "Reorder",
                        style = t.type(TypeVariant.Label).copy(
                            color = if (reordering) t.c.onInk else t.c.text,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }

            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = Space.xs, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Tabs(
                    tabs = CAT_TYPE_TABS,
                    value = type,
                    onChange = {
                        type = it
                        showArchived = false
                    },
                )

                AppText(
                    text = if (reordering) {
                        "Move categories up or down. The Add sheet shows them in this order."
                    } else {
                        "Tap a category to change its name, icon or colour."
                    },
                    variant = TypeVariant.Small,
                    color = t.c.textMuted,
                )

                // Active categories card
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.card))
                        .background(t.c.surface),
                ) {
                    active.forEachIndexed { idx, row ->
                        val c = row.category
                        if (idx > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(t.c.border))
                        if (reordering) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = Space.lg, vertical = Space.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Space.md),
                            ) {
                                CategoryIcon(c.icon, c.isEmoji, c.color, size = 40.dp)
                                Column(Modifier.weight(1f)) {
                                    BasicText(c.name, style = t.type(TypeVariant.Label).copy(fontWeight = FontWeight.Bold), maxLines = 1)
                                    AppText(entriesLabel(row.entryCount), variant = TypeVariant.Small, color = t.c.textMuted)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(
                                        icon = "arrow-up",
                                        label = "Move ${c.name} up",
                                        enabled = idx > 0,
                                        onClick = { Categories.move(app.db, c.id, -1) },
                                    )
                                    IconButton(
                                        icon = "arrow-down",
                                        label = "Move ${c.name} down",
                                        enabled = idx < active.lastIndex,
                                        onClick = { Categories.move(app.db, c.id, 1) },
                                    )
                                }
                            }
                        } else {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 64.dp)
                                    .clickable(role = Role.Button) { onOpenCategoryDetail(c.id) }
                                    .semantics { contentDescription = "${c.name}, ${entriesLabel(row.entryCount)}" }
                                    .padding(horizontal = Space.lg, vertical = Space.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Space.md),
                            ) {
                                CategoryIcon(c.icon, c.isEmoji, c.color, size = 40.dp)
                                Column(Modifier.weight(1f)) {
                                    BasicText(c.name, style = t.type(TypeVariant.Label).copy(fontWeight = FontWeight.Bold), maxLines = 1)
                                    AppText(entriesLabel(row.entryCount), variant = TypeVariant.Small, color = t.c.textMuted)
                                }
                                Icon("chevron-right", 22.dp, t.c.textFaint)
                            }
                        }
                    }
                }

                // Archived section
                if (archived.isNotEmpty() && !reordering) {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { showArchived = !showArchived }
                                .semantics { stateDescription = if (showArchived) "Expanded" else "Collapsed" }
                                .padding(vertical = Space.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.sm),
                        ) {
                            Icon("archive-outline", 20.dp, t.c.textMuted)
                            AppText("Archived (${archived.size})", Modifier.weight(1f), TypeVariant.Label, t.c.textMuted)
                            Icon(if (showArchived) "chevron-up" else "chevron-down", 22.dp, t.c.textMuted)
                        }

                        if (showArchived) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(Radius.card))
                                    .background(t.c.surface),
                            ) {
                                AppText(
                                    text = "Hidden from the Add sheet. Old entries still show them.",
                                    modifier = Modifier.padding(start = Space.lg, end = Space.lg, top = Space.md, bottom = Space.xs),
                                    variant = TypeVariant.Small,
                                    color = t.c.textMuted,
                                )
                                for (row in archived) {
                                    val c = row.category
                                    Box(Modifier.fillMaxWidth().height(1.dp).background(t.c.border))
                                    Row(
                                        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = Space.lg, vertical = Space.sm),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Space.md),
                                    ) {
                                        Box(Modifier.alpha(0.55f)) {
                                            CategoryIcon(c.icon, c.isEmoji, c.color, size = 40.dp)
                                        }
                                        Column(
                                            Modifier
                                                .weight(1f)
                                                .clickable(role = Role.Button) { onOpenCategoryDetail(c.id) }
                                                .semantics { contentDescription = "${c.name}, archived, ${entriesLabel(row.entryCount)}" },
                                        ) {
                                            AppText(c.name, variant = TypeVariant.Label, maxLines = 1)
                                            AppText(entriesLabel(row.entryCount), variant = TypeVariant.Small, color = t.c.textMuted)
                                        }
                                        Box(
                                            Modifier
                                                .height(36.dp)
                                                .clip(RoundedCornerShape(Radius.pill))
                                                .border(1.dp, t.c.border, RoundedCornerShape(Radius.pill))
                                                .clickable(role = Role.Button) { restore(row) }
                                                .semantics { contentDescription = "Restore ${c.name}" }
                                                .padding(horizontal = 14.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            BasicText("Restore", style = t.type(TypeVariant.Small).copy(fontWeight = FontWeight.Bold))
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
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = Space.lg),
            ) {
                val label = if (type == CategoryType.EXPENSE) "New expense category" else "New income category"
                PillButton(
                    label = label,
                    icon = "plus",
                    onClick = { onOpenCategoryCreate(type) },
                )
            }
        }
    }
}
