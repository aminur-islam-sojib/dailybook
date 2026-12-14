package app.daybook.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Design tokens, the same values as the React Native app's src/theme/tokens.ts. */
@Immutable
data class Colors(
    val bg: Color,
    val surface: Color,
    val surfaceSunken: Color,
    val text: Color,
    val textMuted: Color,
    val textFaint: Color,
    val primary: Color,
    val onPrimary: Color,
    val income: Color,
    val expense: Color,
    val ink: Color,
    val onInk: Color,
    val border: Color,
    val scrim: Color,
)

val LightColors = Colors(
    bg = Color(0xFFF6F1EA),
    surface = Color(0xFFFFFCF8),
    surfaceSunken = Color(0xFFEDE5DA),
    text = Color(0xFF141210),
    textMuted = Color(0xFF6E655C),
    textFaint = Color(0xFFA39A90),
    primary = Color(0xFFFF5A1F),
    onPrimary = Color(0xFFFFFFFF),
    income = Color(0xFF1FA37A),
    expense = Color(0xFFFF5A1F),
    ink = Color(0xFF141210),
    onInk = Color(0xFFFFFFFF),
    border = Color(0xFFE9DFD3),
    scrim = Color(0x73141210),
)

val DarkColors = Colors(
    bg = Color(0xFF121110),
    surface = Color(0xFF1C1A18),
    surfaceSunken = Color(0xFF262320),
    text = Color(0xFFF4EFE8),
    textMuted = Color(0xFFA39A90),
    textFaint = Color(0xFF6E655C),
    primary = Color(0xFFFF7A45),
    onPrimary = Color(0xFF141210),
    income = Color(0xFF3CC795),
    expense = Color(0xFFFF7A45),
    ink = Color(0xFFF4EFE8),
    onInk = Color(0xFF141210),
    border = Color(0xFF2B2825),
    scrim = Color(0x99000000),
)

object Space {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

object Radius {
    val tile = 16.dp
    val input = 20.dp
    val card = 24.dp
    val pill = 28.dp
}

enum class TypeVariant(val size: Int, val weight: Int, val lineHeight: Int) {
    Title(28, 700, 34),
    AmountXL(32, 700, 38),
    Amount(20, 700, 26),
    Heading(18, 700, 24),
    Body(16, 500, 22),
    Label(15, 500, 20),
    Small(13, 500, 18),
}

/** Category colours offered when creating a category, with names TalkBack reads. */
val CategoryColors: List<Pair<String, String>> = listOf(
    "#FF5A1F" to "Orange", "#FF8A4C" to "Light orange", "#C2410C" to "Burnt orange",
    "#141210" to "Black", "#4A4540" to "Dark grey", "#6E655C" to "Grey",
    "#E5484D" to "Red", "#D6336C" to "Pink", "#9B5DE5" to "Purple",
    "#2F80ED" to "Blue", "#1E3A8A" to "Navy", "#12A4B7" to "Cyan",
    "#1FA37A" to "Green", "#0F766E" to "Teal", "#65A30D" to "Lime",
    "#F2B705" to "Yellow", "#A0522D" to "Brown",
)

@Immutable
class DayBookTheme(val dark: Boolean, val c: Colors, private val scale: Float) {
    private val styles = TypeVariant.entries.associateWith { v ->
        TextStyle(
            color = c.text,
            fontSize = Math.round(v.size * scale).sp,
            lineHeight = Math.round(v.lineHeight * scale).sp,
            fontWeight = FontWeight(v.weight),
            // Equal-width digits so amounts line up in lists.
            fontFeatureSettings = "tnum",
        )
    }

    /** Text style for a variant, scaled by the user's text-size setting. */
    fun type(v: TypeVariant): TextStyle = styles.getValue(v)
}

val LocalTheme = staticCompositionLocalOf { DayBookTheme(false, LightColors, 1f) }

/** "system" | "light" | "dark" */
@Composable
fun DayBookTheme(themeMode: String, textScale: Float, content: @Composable () -> Unit) {
    val system = isSystemInDarkTheme()
    val dark = themeMode == "dark" || (themeMode == "system" && system)
    val theme = remember(dark, textScale) { DayBookTheme(dark, if (dark) DarkColors else LightColors, textScale) }
    CompositionLocalProvider(LocalTheme provides theme, content = content)
}

/** "#RRGGBB" from the database to a Color; bad values get the text-muted grey. */
fun parseHex(hex: String): Color = try {
    Color(android.graphics.Color.parseColor(hex))
} catch (_: IllegalArgumentException) {
    Color(0xFF6E655C)
}

/** Relative luminance (WCAG) of "#RRGGBB", from 0 (black) to 1 (white). */
fun luminance(hex: String): Double {
    fun channel(i: Int): Double {
        val v = (hex.substring(i, i + 2).toIntOrNull(16) ?: 0) / 255.0
        return if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
    }
    return 0.2126 * channel(1) + 0.7152 * channel(3) + 0.0722 * channel(5)
}

/** White on a colour, unless it is so light that white nearly disappears; then near-black. */
fun readableOn(hex: String): Color = if (1.05 / (luminance(hex) + 0.05) >= 2.5) Color.White else Color(0xFF141210)
