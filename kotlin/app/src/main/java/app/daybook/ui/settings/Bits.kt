package app.daybook.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.daybook.ui.AppText
import app.daybook.ui.Icon
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant
import androidx.compose.foundation.text.BasicText

/** A card with an orange icon and a heading, as on the backup screen. */
@Composable
internal fun TitledCard(icon: String, title: String, content: @Composable ColumnScope.() -> Unit) {
    val t = LocalTheme.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, 24.dp, t.c.primary)
            AppText(title, Modifier.semantics { heading() }, TypeVariant.Heading)
        }
        content()
    }
}

/** A tinted line with an icon: a status, a warning or an error. */
@Composable
internal fun StatusBox(icon: String, iconColor: Color, content: @Composable ColumnScope.() -> Unit) {
    val t = LocalTheme.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.tile)).background(t.c.surfaceSunken).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, 20.dp, iconColor)
        Column(Modifier.weight(1f), content = content)
    }
}

@Composable
internal fun ErrorLine(text: String) {
    val t = LocalTheme.current
    StatusBox("alert-circle-outline", t.c.expense) { AppText(text, variant = TypeVariant.Label) }
}

/** An underlined grey button, for the second choice under a pill. */
@Composable
internal fun ColumnScope.TextButton(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    val t = LocalTheme.current
    Box(
        Modifier
            .align(Alignment.CenterHorizontally)
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(Radius.tile))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        val style = t.type(TypeVariant.Label)
        BasicText(label, style = style.copy(color = t.c.textMuted, textDecoration = TextDecoration.Underline))
    }
}

/** A big number over a small label: "42 / entries". */
@Composable
internal fun Stat(value: Int, label: String) {
    val t = LocalTheme.current
    Column(Modifier.widthIn(min = 64.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        AppText(value.toString(), variant = TypeVariant.Amount)
        AppText(label, variant = TypeVariant.Small, color = t.c.textMuted)
    }
}

@Composable
internal fun StatsRow(entries: Int, categories: Int, people: Int, loans: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Stat(entries, "entries")
        Stat(categories, "categories")
        Stat(people, "people")
        Stat(loans, "loans")
    }
}

/** A radio option with a title and a line of detail. */
@Composable
internal fun ChoiceRow(selected: Boolean, title: String, detail: String, onClick: () -> Unit) {
    val t = LocalTheme.current
    val shape = RoundedCornerShape(Radius.tile)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(t.c.surface)
            .border(2.dp, if (selected) t.c.primary else Color.Transparent, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(if (selected) "radiobox-marked" else "radiobox-blank", 22.dp, if (selected) t.c.primary else t.c.textFaint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AppText(title, variant = TypeVariant.Label, bold = true)
            AppText(detail, variant = TypeVariant.Small, color = t.c.textMuted)
        }
    }
}

/** A row with a title, detail and an on/off switch. */
@Composable
internal fun ToggleRow(title: String, detail: String, value: Boolean, onChange: (Boolean) -> Unit) {
    val t = LocalTheme.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.tile))
            .background(t.c.surface)
            .toggleable(value = value, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = title }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AppText(title, variant = TypeVariant.Label, bold = true)
            AppText(detail, variant = TypeVariant.Small, color = t.c.textMuted)
        }
        Box(
            Modifier.size(width = 48.dp, height = 28.dp).clip(CircleShape).background(if (value) t.c.primary else t.c.border).padding(3.dp),
            contentAlignment = if (value) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(t.c.surface))
        }
    }
}

/** Upper-case section title and a card for its rows, as on Settings. */
@Composable
internal fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    val t = LocalTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppText(title.uppercase(), Modifier.padding(horizontal = 4.dp).semantics { heading() }, TypeVariant.Small, color = t.c.textMuted)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).padding(vertical = 4.dp),
            content = content,
        )
    }
}

@Composable
internal fun SectionDivider() {
    val t = LocalTheme.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(t.c.border))
}

/** A settings row that opens another screen. */
@Composable
internal fun LinkRow(icon: String, title: String, detail: String, onClick: () -> Unit, warn: Boolean = false) {
    val t = LocalTheme.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(Radius.tile)).background(t.c.surfaceSunken), contentAlignment = Alignment.Center) {
            Icon(icon, 22.dp, t.c.text)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AppText(title, variant = TypeVariant.Label, bold = true)
            AppText(detail, variant = TypeVariant.Small, color = if (warn) t.c.expense else t.c.textMuted)
        }
        Icon("chevron-right", 22.dp, t.c.textFaint)
    }
}
