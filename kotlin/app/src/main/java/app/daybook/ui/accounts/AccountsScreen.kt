package app.daybook.ui.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.data.AccountError
import app.daybook.data.KIND_LABEL
import app.daybook.data.ManagedAccount
import app.daybook.lib.Dates
import app.daybook.ui.AppText
import app.daybook.ui.Icon
import app.daybook.ui.IconButton
import app.daybook.ui.MoneyText
import app.daybook.ui.PillButton
import app.daybook.ui.ScreenHeader
import app.daybook.ui.Snackbar
import app.daybook.ui.TintBadge
import app.daybook.ui.home.appOf
import app.daybook.ui.loans.Divider
import app.daybook.ui.rememberQuery
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant

internal fun recordsLabel(n: Long) = when (n) {
    0L -> "Not used yet"
    1L -> "1 record"
    else -> "$n records"
}

/** Menu → Accounts: the places money sits. Add, reorder, archive. */
@Composable
fun AccountsScreen(
    onBack: () -> Unit,
    onOpen: (id: Long, currency: String) -> Unit,
    onNew: () -> Unit,
    onSetup: () -> Unit,
) {
    val t = LocalTheme.current
    val app = appOf()
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val currency = settings.mainCurrency
    val lists = rememberQuery { app.accounts.list() }
    val balances = rememberQuery(currency) { app.queries.accountBalances(currency, Dates.today()).associate { it.id to it.balance } }
    var reordering by rememberSaveable { mutableStateOf(false) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    val active = lists.active
    val archived = lists.archived

    fun restore(a: ManagedAccount) {
        try {
            app.accounts.restore(a.id)
            Snackbar.show("${a.name} is back")
        } catch (e: AccountError) {
            Snackbar.show(e.message ?: "Couldn't restore it.")
        }
    }

    @Composable
    fun Balance(a: ManagedAccount) {
        val b = balances[a.id] ?: 0L
        MoneyText(b, currency, variant = TypeVariant.Label, bold = true, color = if (b < 0) t.c.expense else t.c.text)
    }

    Box(Modifier.fillMaxSize().background(t.c.bg)) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("Accounts", onBack) {
                if (active.size > 1) {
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
                        AppText(if (reordering) "Done" else "Reorder", variant = TypeVariant.Label, color = if (reordering) t.c.onInk else t.c.text, bold = true)
                    }
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                AppText(
                    if (reordering) "Move accounts up or down. The Add sheet and Home show them in this order."
                    else "Where your money sits. Tap one to see its history; the pencil there changes its name, icon or colour.",
                    variant = TypeVariant.Small, color = t.c.textMuted,
                )
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface)) {
                    active.forEachIndexed { i, a ->
                        if (i > 0) Divider()
                        val kind = KIND_LABEL[a.account.kind] ?: a.account.kind
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .then(
                                    if (reordering) Modifier
                                    else Modifier
                                        .clickable(role = Role.Button) { onOpen(a.id, currency) }
                                        .clearAndSetSemantics { contentDescription = "${a.name}, $kind, ${recordsLabel(a.records)}" },
                                )
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            TintBadge(a.account.icon, a.account.color)
                            Column(Modifier.weight(1f)) {
                                AppText(a.name, variant = TypeVariant.Label, maxLines = 1, bold = true)
                                AppText("$kind · ${recordsLabel(a.records)}", variant = TypeVariant.Small, color = t.c.textMuted, maxLines = 1)
                            }
                            if (reordering) {
                                IconButton("arrow-up", "Move ${a.name} up", { app.accounts.move(a.id, -1) }, size = 40.dp, enabled = i > 0)
                                IconButton("arrow-down", "Move ${a.name} down", { app.accounts.move(a.id, 1) }, size = 40.dp, enabled = i < active.size - 1)
                            } else {
                                Balance(a)
                                Icon("chevron-right", 22.dp, t.c.textFaint)
                            }
                        }
                    }
                }

                if (active.size == 1 && archived.isEmpty() && !reordering) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Radius.card))
                            .background(t.c.surface)
                            .clickable(role = Role.Button, onClick = onSetup)
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon("cash-multiple", 24.dp, t.c.primary)
                        Column(Modifier.weight(1f)) {
                            AppText("Quick setup", variant = TypeVariant.Label, bold = true)
                            AppText("Tick bKash, Nagad, Bank… and type what each holds now.", variant = TypeVariant.Small, color = t.c.textMuted)
                        }
                        Icon("chevron-right", 22.dp, t.c.textFaint)
                    }
                }

                if (archived.isNotEmpty() && !reordering) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { showArchived = !showArchived }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon("archive-outline", 20.dp, t.c.textMuted)
                            AppText("Archived (${archived.size})", Modifier.weight(1f), TypeVariant.Label, color = t.c.textMuted)
                            Icon(if (showArchived) "chevron-up" else "chevron-down", 22.dp, t.c.textMuted)
                        }
                        if (showArchived) {
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface)) {
                                AppText(
                                    "Hidden from the Add sheet. Old records still show them.",
                                    Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                                    TypeVariant.Small, color = t.c.textMuted,
                                )
                                archived.forEach { a ->
                                    Divider()
                                    Row(
                                        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Row(
                                            Modifier
                                                .weight(1f)
                                                .clickable(role = Role.Button) { onOpen(a.id, currency) }
                                                .clearAndSetSemantics { contentDescription = "${a.name}, archived, ${recordsLabel(a.records)}" },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            TintBadge(a.account.icon, a.account.color, faded = true)
                                            Column(Modifier.weight(1f)) {
                                                AppText(a.name, variant = TypeVariant.Label, maxLines = 1)
                                                AppText(recordsLabel(a.records), variant = TypeVariant.Small, color = t.c.textMuted)
                                            }
                                            Balance(a)
                                        }
                                        Box(
                                            Modifier
                                                .height(36.dp)
                                                .clip(RoundedCornerShape(Radius.pill))
                                                .border(1.dp, t.c.border, RoundedCornerShape(Radius.pill))
                                                .clickable(role = Role.Button) { restore(a) }
                                                .semantics { contentDescription = "Restore ${a.name}" }
                                                .padding(horizontal = 14.dp),
                                            contentAlignment = Alignment.Center,
                                        ) { AppText("Restore", variant = TypeVariant.Small, bold = true) }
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
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            ) { PillButton("New account", "plus", onNew) }
        }
    }
}
