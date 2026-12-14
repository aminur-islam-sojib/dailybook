package app.daybook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.DayBookApp
import app.daybook.data.Account
import app.daybook.lib.Currencies
import app.daybook.ui.theme.parseHex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant

/** ← Title, at the top of every screen but Home. `trailing` goes on the right. */
@Composable
fun ScreenHeader(title: String, onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = top + 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconButton("arrow-left", "Back", onBack)
        AppText(title, Modifier.weight(1f).semantics { heading() }, TypeVariant.Heading, maxLines = 1)
        trailing()
    }
}

/** Which currency a screen shows: `initial` (e.g. passed from Home) or the main one, until another with data is picked. */
class CurrencyChoice(val currency: String, val currencies: List<String>, val set: (String) -> Unit)

@Composable
fun rememberCurrencyChoice(initial: String? = null): CurrencyChoice {
    val app = LocalContext.current.applicationContext as DayBookApp
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val main = settings.mainCurrency
    val currencies = rememberQuery(main) { app.queries.currenciesInUse(main) }
    var picked by rememberSaveable { mutableStateOf(initial) }
    val currency = picked?.takeIf { it in currencies } ?: main
    return CurrencyChoice(currency, currencies) { picked = it }
}

/** A row of currency chips; nothing when only one currency has data. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CurrencyChips(currencies: List<String>, value: String, onChange: (String) -> Unit) {
    val t = LocalTheme.current
    if (currencies.size < 2) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        currencies.forEach { code ->
            val active = code == value
            Box(
                Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(Radius.pill))
                    .background(if (active) t.c.ink else t.c.surface)
                    .clickable(role = Role.Button) { onChange(code) }
                    .semantics { selected = active }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                AppText("${Currencies.get(code).symbol} $code", variant = TypeVariant.Small, color = if (active) t.c.onInk else t.c.text)
            }
        }
    }
}

/** A one-line text box on the surface colour, with an optional icon and a placeholder. */
@Composable
fun TextInput(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    label: String,
    modifier: Modifier = Modifier,
    icon: String? = null,
    height: Dp = 52.dp,
    variant: TypeVariant = TypeVariant.Body,
    onFocus: () -> Unit = {},
    background: Color? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    focusRequester: FocusRequester? = null,
    onDone: (() -> Unit)? = null,
) {
    val t = LocalTheme.current
    val focus = LocalFocusManager.current
    Row(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(Radius.tile))
            .background(background ?: t.c.surface)
            .padding(horizontal = if (icon != null) 14.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, 20.dp, t.c.textMuted)
            Spacer(Modifier.width(8.dp))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            val style = t.type(variant)
            if (value.isEmpty()) BasicText(placeholder, style = style.copy(color = t.c.textFaint), maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .onFocusChanged { if (it.isFocused) onFocus() }
                    .semantics { contentDescription = label },
                textStyle = style.copy(color = t.c.text),
                singleLine = true,
                cursorBrush = SolidColor(t.c.primary),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (onDone != null) onDone() else focus.clearFocus() }),
            )
        }
    }
}

/**
 * "Cash · bKash · Bank" as one row of chips (wrapping when there are many).
 * Nothing at all while there is only one account, so people who don't use
 * accounts never see an extra control. `label` is spoken before the choices.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountChips(accounts: List<Account>, selectedId: Long, label: String, onSelect: (Long) -> Unit) {
    val t = LocalTheme.current
    if (accounts.size < 2) return
    FlowRow(
        Modifier.semantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        accounts.forEach { a ->
            val on = a.id == selectedId
            Row(
                Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(50))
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

/** A round badge with the first letter of a person's name. Ink unless a colour is given. */
@Composable
fun Avatar(name: String, size: Dp = 40.dp, color: Color? = null) {
    val t = LocalTheme.current
    Box(
        Modifier.size(size).clip(CircleShape).background(color ?: t.c.ink).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        val style = t.type(if (size >= 40.dp) TypeVariant.Heading else TypeVariant.Small)
        BasicText(
            name.trim().take(1).uppercase().ifEmpty { "?" },
            style = style.copy(color = if (color != null) Color.White else t.c.onInk, fontWeight = FontWeight.Bold),
        )
    }
}

/** An icon on a light wash of its own colour, in a circle (accounts). */
@Composable
fun TintBadge(icon: String, color: String, size: Dp = 40.dp, iconSize: Dp = 22.dp, faded: Boolean = false) {
    val c = parseHex(color)
    Box(
        Modifier.size(size).clip(CircleShape).background(c.copy(alpha = 0x22 / 255f)).then(if (faded) Modifier.alpha(0.55f) else Modifier),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, iconSize, c) }
}
