package app.daybook.lib

import androidx.compose.ui.graphics.Color
import kotlin.math.pow

/** Color contrast helpers. Port of src/lib/color.ts. */
object ColorsMath {
    /** Relative luminance (WCAG) of "#RRGGBB", from 0 (black) to 1 (white). */
    fun luminance(hex: String): Double {
        fun channel(i: Int): Double {
            val v = hex.substring(i, i + 2).toInt(16) / 255.0
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(1) + 0.7152 * channel(3) + 0.0722 * channel(5)
    }

    /**
     * Colour for a check mark or icon drawn on top of `hex`: white, unless
     * the background is so light that white nearly disappears (yellow, light
     * orange), then near-black (#141210).
     */
    fun readableOn(hex: String): Color = try {
        if (1.05 / (luminance(hex) + 0.05) >= 2.5) Color.White else Color(0xFF141210)
    } catch (_: Exception) {
        Color.White
    }
}
