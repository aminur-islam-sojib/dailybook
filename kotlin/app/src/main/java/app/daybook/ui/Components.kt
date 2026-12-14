package app.daybook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.daybook.R
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.Space
import app.daybook.ui.theme.TypeVariant
import app.daybook.ui.theme.parseHex

/** All text goes through here so the text-size setting applies everywhere. */
@Composable
fun AppText(
    text: String,
    modifier: Modifier = Modifier,
    variant: TypeVariant = TypeVariant.Body,
    color: Color? = null,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign? = null,
    bold: Boolean = false,
) {
    val t = LocalTheme.current
    val base = t.type(variant)
    BasicText(
        text = text,
        modifier = modifier,
        style = base.copy(
            color = color ?: base.color,
            textAlign = align ?: TextAlign.Unspecified,
            fontWeight = if (bold) FontWeight.Bold else base.fontWeight,
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

val IconFont = FontFamily(Font(R.font.daybook_icons))

/** An icon from the icon font. Size in dp, so it doesn't grow with the text-size setting. */
@Composable
fun Icon(name: String, size: Dp = 24.dp, color: Color? = null, modifier: Modifier = Modifier) {
    val t = LocalTheme.current
    val fontSize = with(LocalDensity.current) { size.toSp() }
    val style = remember(fontSize, color, t) {
        TextStyle(fontFamily = IconFont, fontSize = fontSize, lineHeight = fontSize, color = color ?: t.c.text)
    }
    BasicText(Glyphs.char(name), modifier.clearAndSetSemantics {}, style = style)
}

/** A rounded card on the surface colour. */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val t = LocalTheme.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.card))
            .background(t.c.surface)
            .padding(Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
        content = content,
    )
}

enum class PillTone { Ink, Outline, Danger }

/** Full-width 56 dp pill, like the Save buttons. Same as the React Native PillButton. */
@Composable
fun PillButton(
    label: String,
    icon: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: PillTone = PillTone.Ink,
    enabled: Boolean = true,
) {
    val t = LocalTheme.current
    val bg = when (tone) {
        PillTone.Ink -> t.c.ink
        PillTone.Danger -> t.c.expense
        PillTone.Outline -> Color.Transparent
    }
    val fg = when (tone) {
        PillTone.Ink -> t.c.onInk
        PillTone.Danger -> t.c.onPrimary
        PillTone.Outline -> t.c.text
    }
    val shape = RoundedCornerShape(Radius.pill)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .background(bg)
            .then(if (tone == PillTone.Outline) Modifier.border(1.5.dp, t.c.text, shape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, 20.dp, fg)
        BasicText(label, style = t.type(TypeVariant.Label).copy(color = fg, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

/** A small rounded choice chip. */
@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val t = LocalTheme.current
    val shape = RoundedCornerShape(Radius.pill)
    Box(
        Modifier
            .clip(shape)
            .background(if (selected) t.c.ink else t.c.surfaceSunken)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Space.lg, vertical = Space.sm),
    ) {
        AppText(label, variant = TypeVariant.Small, color = if (selected) t.c.onInk else t.c.text)
    }
}

/** A category or account icon: white glyph on a solid tile of its colour; emoji on a soft tint. */
@Composable
fun CategoryIcon(icon: String, isEmoji: Boolean, color: String, size: Dp = 48.dp) {
    val c = parseHex(color)
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(Radius.tile))
            .background(if (isEmoji) c.copy(alpha = 0.18f) else c),
        contentAlignment = Alignment.Center,
    ) {
        if (isEmoji) {
            val fontSize = with(LocalDensity.current) { (size * 0.5f).toSp() }
            BasicText(icon, style = TextStyle(fontSize = fontSize, lineHeight = fontSize))
        } else {
            Icon(icon, size * 0.5f, Color.White)
        }
    }
}

/** Label on the left, value on the right. */
@Composable
fun KeyValueRow(label: String, value: String, valueColor: Color? = null, strong: Boolean = false) {
    val t = LocalTheme.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AppText(label, Modifier.weight(1f), TypeVariant.Label, t.c.textMuted)
        AppText(value, variant = if (strong) TypeVariant.Heading else TypeVariant.Label, color = valueColor)
    }
}

/** Round icon button (header menu, month arrows). 48 dp touch target. */
@Composable
fun IconButton(icon: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 48.dp, enabled: Boolean = true) {
    val t = LocalTheme.current
    Box(
        modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(t.c.surface)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, 22.dp, t.c.text)
    }
}

/** A small coloured dot before a label (Income • Expense • Balance). */
@Composable
fun DotLabel(label: String, dot: Color) {
    val t = LocalTheme.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(dot))
        Box(Modifier.size(6.dp))
        AppText(label, variant = TypeVariant.Small, color = t.c.textMuted)
    }
}

/**
 * Reads data on the main thread, like the React Native app (its queries are
 * small and synchronous), and again whenever the database changes or a key does.
 */
@Composable
fun <T> rememberQuery(vararg keys: Any?, load: () -> T): T {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as app.daybook.DayBookApp
    val changes by app.db.changes.collectAsState()
    return remember(changes, *keys) { load() }
}
