package app.daybook.lib

/**
 * Rules for the amount field: it holds a small expression like "120+40.5";
 * Money.evaluate() turns it into minor units. Port of src/lib/keypad.ts.
 */
object Keypad {
    const val MAX_EXPRESSION_LENGTH = 24
    private const val MAX_DIGITS_PER_NUMBER = 10 // ৳99,99,99,999 is plenty

    const val BACK = "back"
    const val CLEAR = "clear"

    private fun isOperator(ch: Char?) = ch == '+' || ch == '-'

    /** The number currently being typed (after the last operator). */
    private fun lastNumber(expr: String): String {
        val i = maxOf(expr.lastIndexOf('+'), expr.lastIndexOf('-'))
        return expr.substring(i + 1)
    }

    /** key: a digit, ".", "+", "-", BACK or CLEAR. */
    fun applyKey(expr: String, key: String, decimals: Int): String {
        if (key == CLEAR) return ""
        if (key == BACK) return expr.dropLast(1)
        val last = expr.lastOrNull()
        val current = lastNumber(expr)

        if (key == "+" || key == "-") {
            if (expr.isEmpty()) return expr
            if (isOperator(last)) return expr.dropLast(1) + key
            if (last == '.') return expr.dropLast(1) + key
            return if (expr.length < MAX_EXPRESSION_LENGTH) expr + key else expr
        }
        if (expr.length >= MAX_EXPRESSION_LENGTH) return expr

        if (key == ".") {
            if (decimals == 0 || current.contains('.')) return expr
            return expr + if (current.isEmpty()) "0." else "."
        }

        // digit
        val dot = current.indexOf('.')
        val intPart = if (dot < 0) current else current.substring(0, dot)
        if (dot >= 0) {
            val fracPart = current.substring(dot + 1)
            return if (fracPart.length < decimals) expr + key else expr
        }
        if (intPart == "0") return expr.dropLast(1) + key
        if (intPart.length >= MAX_DIGITS_PER_NUMBER) return expr
        return expr + key
    }

    /** True when the expression has an operator, so the UI shows "= result". */
    fun hasOperator(expr: String) = expr.any { it == '+' || it == '-' }

    private const val TYPED_KEYS = "0123456789.+-"

    /**
     * Cleans what the phone keyboard put in the amount field, with the same
     * rules: a comma is the decimal point, other characters are dropped.
     */
    fun normalize(text: String, decimals: Int): String {
        var expr = ""
        for (raw in text.replace(',', '.').replace('−', '-').replace('–', '-')) {
            if (raw in TYPED_KEYS) expr = applyKey(expr, raw.toString(), decimals)
        }
        return expr
    }
}

/**
 * Which slice of a ring chart is at a point. dx/dy are measured from the
 * centre; slices run clockwise from 12 o'clock. Points off the ring give -1.
 * slop widens the ring a little for fingers. Port of src/lib/donutHit.ts.
 */
fun sliceIndexAt(values: List<Long>, dx: Double, dy: Double, radius: Double, thickness: Double, slop: Double = 12.0): Int {
    val total = values.sum()
    if (total <= 0 || Math.abs(Math.hypot(dx, dy) - radius) > thickness / 2 + slop) return -1
    val turn = (Math.atan2(dx, -dy) + 2 * Math.PI) % (2 * Math.PI)
    var at = turn / (2 * Math.PI) * total
    for (i in values.indices) {
        at -= values[i]
        if (at < 0) return i
    }
    return values.size - 1
}
