package app.daybook.ui.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.data.ACCOUNT_ICONS
import app.daybook.data.ACCOUNT_NAME_MAX
import app.daybook.data.Account
import app.daybook.data.AccountError
import app.daybook.data.AccountInput
import app.daybook.data.AccountKind
import app.daybook.data.DayBookDb
import app.daybook.data.KINDS
import app.daybook.data.KIND_LABEL
import app.daybook.lib.Dates
import app.daybook.lib.Money
import app.daybook.ui.AppText
import app.daybook.ui.Icon
import app.daybook.ui.ScreenHeader
import app.daybook.ui.Snackbar
import app.daybook.ui.TextInput
import app.daybook.ui.TintBadge
import app.daybook.ui.home.appOf
import app.daybook.ui.loans.NotFound
import app.daybook.ui.theme.CategoryColors
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant
import app.daybook.ui.theme.parseHex
import app.daybook.ui.theme.readableOn

/**
 * New account (id null), or change one's name, kind, icon and colour; archive or delete it.
 * `onDeleted` closes this screen and the account's page behind it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountEditScreen(id: Long?, onBack: () -> Unit, onDeleted: () -> Unit) {
    val t = LocalTheme.current
    val app = appOf()
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val existing: Account? = remember { id?.let { app.accounts.find(it) } }
    if (id != null && existing == null) {
        NotFound("This account no longer exists", onBack)
        return
    }
    val usedBy = remember { existing?.let { app.accounts.recordCountFor(it.id) } ?: 0L }
    val holds = remember { existing?.let { app.queries.accountBalance(it.id, settings.mainCurrency, Dates.today()) } ?: 0L }
    val initColor = existing?.color ?: "#2F80ED"
    val initIcon = existing?.icon ?: "cellphone"

    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var kind by rememberSaveable { mutableStateOf(existing?.kind ?: AccountKind.MOBILE) }
    var icon by rememberSaveable { mutableStateOf(initIcon) }
    var color by rememberSaveable { mutableStateOf(initColor) }
    var iconPicked by rememberSaveable { mutableStateOf(existing != null) }
    var error by remember { mutableStateOf<String?>(null) }
    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (existing == null) runCatching { nameFocus.requestFocus() } }

    // Keep an imported colour or icon that isn't in our lists.
    val colors = if (CategoryColors.any { it.first.equals(initColor, ignoreCase = true) }) CategoryColors
    else listOf(initColor to "Current colour") + CategoryColors
    val icons = if (initIcon in ACCOUNT_ICONS) ACCOUNT_ICONS else listOf(initIcon) + ACCOUNT_ICONS
    val isCash = existing?.id == DayBookDb.CASH_ACCOUNT_ID
    val archived = existing?.archivedAt != null
    val input = AccountInput(name, kind, icon, color)

    fun save() {
        try {
            if (existing != null) app.accounts.update(existing.id, input) else app.accounts.create(input)
            Snackbar.show(if (existing != null) "Account saved" else "${name.trim()} added")
            onBack()
        } catch (e: AccountError) {
            error = e.message
        }
    }

    fun archiveOrDelete() {
        val a = existing ?: return
        try {
            if (usedBy > 0) {
                app.accounts.archive(a.id)
                Snackbar.show("${a.name} archived", "Undo") {
                    try {
                        app.accounts.restore(a.id)
                    } catch (_: AccountError) {
                        Snackbar.show("Couldn't undo: \"${a.name}\" is in use again.")
                    }
                }
                onBack()
            } else {
                val removed = app.accounts.delete(a.id)
                if (removed != null) Snackbar.show("${a.name} deleted", "Undo") { app.accounts.undelete(removed) }
                // This screen opens from the account's page, which can't show a deleted account: close both.
                onDeleted()
            }
        } catch (e: AccountError) {
            error = e.message
        }
    }

    fun restore() {
        val a = existing ?: return
        try {
            app.accounts.update(a.id, input)
            app.accounts.restore(a.id)
            Snackbar.show("${name.trim()} is back")
            onBack()
        } catch (e: AccountError) {
            error = "${e.message} Change the name above, then tap Restore."
        }
    }

    Column(Modifier.fillMaxSize().background(t.c.bg).windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))) {
        ScreenHeader(if (existing != null) "Edit account" else "New account", onBack)
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                TintBadge(icon, color, 56.dp, 30.dp)
                Column(Modifier.weight(1f)) {
                    AppText(name.trim().ifEmpty { "Account name" }, variant = TypeVariant.Heading, maxLines = 1,
                        color = if (name.isBlank()) t.c.textFaint else t.c.text)
                    val parts = buildString {
                        append(KIND_LABEL[kind] ?: kind)
                        if (existing != null) append(" · ${if (usedBy == 1L) "1 record" else "$usedBy records"}")
                        if (archived) append(" · archived")
                    }
                    AppText(parts, variant = TypeVariant.Small, color = t.c.textMuted)
                }
            }

            Section("Name") {
                val max = maxOf(ACCOUNT_NAME_MAX, existing?.name?.length ?: 0)
                TextInput(name, { name = it.take(max); error = null }, "e.g. bKash, Nagad, DBBL", "Account name", focusRequester = nameFocus)
            }

            Section("Kind") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    KINDS.forEach { k ->
                        val on = k.kind == kind
                        Row(
                            Modifier
                                .height(40.dp)
                                .clip(RoundedCornerShape(Radius.pill))
                                .background(if (on) t.c.ink else t.c.surface)
                                .clickable(role = Role.RadioButton) { kind = k.kind; if (!iconPicked) icon = k.icon }
                                .semantics { selected = on }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(k.icon, 18.dp, if (on) t.c.onInk else t.c.text)
                            AppText(k.label, variant = TypeVariant.Label, color = if (on) t.c.onInk else t.c.text)
                        }
                    }
                }
            }

            Section("Icon") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    icons.forEach { i ->
                        val on = i == icon
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(Radius.tile))
                                .background(if (on) parseHex(color) else t.c.surface)
                                .border(2.dp, if (on) t.c.text else Color.Transparent, RoundedCornerShape(Radius.tile))
                                .clickable(role = Role.RadioButton) { icon = i; iconPicked = true }
                                .semantics { selected = on; contentDescription = i.replace('-', ' ') },
                            contentAlignment = Alignment.Center,
                        ) { Icon(i, 24.dp, if (on) readableOn(color) else t.c.text) }
                    }
                }
            }

            Section("Colour") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    colors.forEach { (hex, colorName) ->
                        val on = hex.equals(color, ignoreCase = true)
                        Box(
                            Modifier
                                .size(46.dp)
                                .border(2.dp, if (on) t.c.text else Color.Transparent, CircleShape)
                                .padding(5.dp)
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

            if (existing != null && !isCash) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (archived) {
                        AppText("Archived: hidden from the Add sheet. Its records still show it.", variant = TypeVariant.Small, color = t.c.textMuted)
                        DangerButton("archive-arrow-up-outline", "Restore account", t.c.text, ::restore)
                    } else {
                        AppText(
                            if (usedBy > 0) {
                                "Archiving hides it from the Add sheet; its ${if (usedBy == 1L) "record keeps" else "records keep"} it." +
                                    if (holds != 0L) " It still holds ${Money.format(holds, settings.mainCurrency)}, which keeps counting in your balance: move it to another account, or Set balance to 0, first." else ""
                            } else "Not used by any record, so it can be deleted.",
                            variant = TypeVariant.Small, color = t.c.textMuted,
                        )
                        DangerButton(
                            if (usedBy > 0) "archive-outline" else "trash-can-outline",
                            if (usedBy > 0) "Archive account" else "Delete account",
                            t.c.expense, ::archiveOrDelete,
                        )
                    }
                }
            }
            if (isCash) AppText("Cash is always there: you can rename it, but not remove it.", variant = TypeVariant.Small, color = t.c.textMuted)
        }

        Column(
            Modifier.fillMaxWidth().background(t.c.bg).padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 16.dp),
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
            ) { AppText(if (existing != null) "Save changes" else "Add account", variant = TypeVariant.Heading, color = t.c.onInk) }
        }
    }
}

@Composable
private fun Section(label: String, content: @Composable () -> Unit) {
    val t = LocalTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppText(label, variant = TypeVariant.Label, color = t.c.textMuted)
        content()
    }
}

@Composable
private fun DangerButton(icon: String, label: String, fg: Color, onClick: () -> Unit) {
    val t = LocalTheme.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(Radius.pill))
            .border(1.dp, t.c.border, RoundedCornerShape(Radius.pill))
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, 20.dp, fg)
        AppText(label, variant = TypeVariant.Label, color = fg, bold = true)
    }
}
