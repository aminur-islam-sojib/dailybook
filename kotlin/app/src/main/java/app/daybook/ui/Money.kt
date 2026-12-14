package app.daybook.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.daybook.lib.Money
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.TypeVariant

/**
 * Currency signs drawn from the icon font, so they match the digits' weight
 * on every phone (many system fonts draw ৳ thin). Others use their text symbol.
 */
private val CURRENCY_GLYPHS = mapOf(
    "BDT" to "currency-bdt", "USD" to "currency-usd", "EUR" to "currency-eur", "GBP" to "currency-gbp",
    "INR" to "currency-inr", "JPY" to "currency-jpy", "KRW" to "currency-krw", "CNY" to "currency-cny",
    "THB" to "currency-thb",
)

/** The currency sign alone, appended to text being built. */
fun AnnotatedString.Builder.appendCurrencySign(currency: String, symbol: String) {
    val glyph = CURRENCY_GLYPHS[currency]
    if (glyph == null) {
        append(symbol)
    } else {
        withStyle(SpanStyle(fontFamily = IconFont, fontSize = 0.92.em, fontWeight = FontWeight.Normal)) { append(Glyphs.char(glyph)) }
    }
}

/** An amount inside a sentence, e.g. "Includes ৳500 carried over". */
fun AnnotatedString.Builder.appendMoney(
    minor: Long,
    currency: String,
    sign: Money.Sign = Money.Sign.AUTO,
    color: Color? = null,
    bold: Boolean = false,
) {
    val p = Money.parts(minor, currency, sign)
    withStyle(SpanStyle(color = color ?: Color.Unspecified, fontWeight = if (bold) FontWeight.Bold else null)) {
        append(p.sign)
        appendCurrencySign(currency, p.symbol)
        append(p.number)
    }
}

/** An amount on its own. fit: shrink to stay on one line (tight columns). */
@Composable
fun MoneyText(
    minor: Long,
    currency: String,
    modifier: Modifier = Modifier,
    variant: TypeVariant = TypeVariant.Body,
    color: Color? = null,
    sign: Money.Sign = Money.Sign.AUTO,
    bold: Boolean = false,
    fit: Boolean = false,
    align: TextAlign? = null,
) {
    val t = LocalTheme.current
    val base = t.type(variant)
    val style = base.copy(
        color = color ?: base.color,
        fontWeight = if (bold) FontWeight.Bold else base.fontWeight,
        textAlign = align ?: TextAlign.Unspecified,
    )
    val text = buildAnnotatedString { appendMoney(minor, currency, sign) }
    val spoken = Money.format(minor, currency, sign)
    BasicText(
        text = text,
        modifier = modifier.semantics { contentDescription = spoken },
        style = style,
        maxLines = if (fit) 1 else Int.MAX_VALUE,
        autoSize = if (fit) TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp) else null,
    )
}

/** Text with inline styled parts (amounts, bold words), in a type variant. */
@Composable
fun RichText(text: AnnotatedString, modifier: Modifier = Modifier, variant: TypeVariant = TypeVariant.Body, color: Color? = null) {
    val base = LocalTheme.current.type(variant)
    BasicText(text, modifier, style = base.copy(color = color ?: base.color))
}
