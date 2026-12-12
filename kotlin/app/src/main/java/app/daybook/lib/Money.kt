package app.daybook.lib

import kotlin.math.abs
import kotlin.math.floor

/**
 * Money is always a whole number of minor units (Long). Port of
 * src/lib/money.ts: same output, character for character.
 */
object Money {
    /** Typographic minus, same width as "+". */
    const val MINUS = "−"

    /** Largest whole number a JavaScript number holds exactly; backups stay inside it. */
    const val MAX_SAFE = 9_007_199_254_740_991L

    enum class Sign { AUTO, ALWAYS }

    /** Pieces of a formatted amount, so the UI can draw the currency symbol separately. */
    data class Parts(val sign: String, val symbol: String, val number: String) {
        override fun toString() = sign + symbol + number
    }

    private fun groupThousands(digits: String): String {
        val sb = StringBuilder()
        val n = digits.length
        for (i in 0 until n) {
            if (i > 0 && (n - i) % 3 == 0) sb.append(',')
            sb.append(digits[i])
        }
        return sb.toString()
    }

    private fun pow10(n: Int): Long {
        var r = 1L
        repeat(n) { r *= 10 }
        return r
    }

    fun parts(minor: Long, currency: String, sign: Sign = Sign.AUTO, alwaysDecimals: Boolean = false): Parts {
        require(abs(minor) <= MAX_SAFE) { "Not a whole minor-unit amount: $minor" }
        val c = Currencies.get(currency)
        val a = abs(minor)
        val factor = pow10(c.decimals)
        val whole = a / factor
        val frac = a % factor
        var number = groupThousands(whole.toString())
        if (c.decimals > 0 && (frac != 0L || alwaysDecimals)) {
            number += "." + frac.toString().padStart(c.decimals, '0')
        }
        val s = when {
            minor < 0 -> MINUS
            sign == Sign.ALWAYS && minor > 0 -> "+"
            else -> ""
        }
        return Parts(s, c.symbol, number)
    }

    /**
     * Format minor units for display: 2200000 BDT -> "৳22,000", 50 BDT -> "৳0.50".
     * Whole amounts hide ".00".
     */
    fun format(minor: Long, currency: String, sign: Sign = Sign.AUTO, alwaysDecimals: Boolean = false): String =
        parts(minor, currency, sign, alwaysDecimals).toString()

    private val AMOUNT = Regex("""^(\d*)(?:\.(\d*))?$""")

    /**
     * Parse one typed number ("120", "120.5", ".5") into minor units without
     * floating point. Null if it isn't a valid amount for the currency.
     */
    fun parse(input: String, currency: String): Long? {
        val decimals = Currencies.get(currency).decimals
        val m = AMOUNT.matchEntire(input.trim()) ?: return null
        val intPart = m.groupValues[1]
        val fracPart = m.groupValues[2]
        if (intPart.isEmpty() && fracPart.isEmpty()) return null
        if (fracPart.length > decimals) return null
        return try {
            val whole = (intPart.ifEmpty { "0" }).toLong()
            val frac = fracPart.padEnd(decimals, '0').ifEmpty { "0" }.toLong()
            val minor = Math.addExact(Math.multiplyExact(whole, pow10(decimals)), frac)
            if (minor > MAX_SAFE) null else minor
        } catch (_: ArithmeticException) {
            null
        } catch (_: NumberFormatException) {
            null
        }
    }

    /**
     * Evaluate the keypad expression, e.g. "120+40-15.5". Only + and − between
     * plain numbers. Null while it's incomplete or invalid (e.g. "120+").
     */
    fun evaluate(expr: String, currency: String): Long? {
        val cleaned = expr.replace(Regex("\\s+"), "").replace('−', '-')
        if (cleaned.isEmpty()) return null
        val parts = mutableListOf<String>()
        val current = StringBuilder()
        for (ch in cleaned) {
            if (ch == '+' || ch == '-') {
                if (current.isNotEmpty()) parts += current.toString()
                parts += ch.toString()
                current.clear()
            } else {
                current.append(ch)
            }
        }
        if (current.isNotEmpty()) parts += current.toString()
        var total = 0L
        var sign = 1L
        var expectNumber = true
        for (part in parts) {
            if (part == "+" || part == "-") {
                if (expectNumber) return null
                sign = if (part == "+") 1 else -1
                expectNumber = true
            } else {
                if (!expectNumber) return null
                val v = parse(part, currency) ?: return null
                total += sign * v
                expectNumber = false
            }
        }
        if (expectNumber) return null
        return if (abs(total) <= MAX_SAFE) total else null
    }

    /** Whole-number percentage of part in total, 0 when total is 0 (rounds half up, like JS). */
    fun percentOf(part: Long, total: Long): Int =
        if (total == 0L) 0 else floor(part.toDouble() / total.toDouble() * 100 + 0.5).toInt()

    /** Minor units back to what the keypad would type: 12050 BDT -> "120.5", 12000 -> "120". */
    fun toExpression(minor: Long, currency: String): String {
        val decimals = Currencies.get(currency).decimals
        val a = abs(minor)
        if (decimals == 0) return a.toString()
        val unit = pow10(decimals)
        val frac = (a % unit).toString().padStart(decimals, '0').trimEnd('0')
        return "${a / unit}${if (frac.isNotEmpty()) ".$frac" else ""}"
    }
}
