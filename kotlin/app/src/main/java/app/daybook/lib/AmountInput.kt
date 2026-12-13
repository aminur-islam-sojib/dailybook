package app.daybook.lib

/**
 * Pure logic for amount input in the Add/Edit sheet. Supports simple
 * "+" / "-" expressions like "120+40.5" that Money.evaluate() turns into
 * minor units. Port of src/lib/keypad.ts.
 */
object AmountInput {
    const val MAX_EXPRESSION_LENGTH = 24
    private const val MAX_DIGITS_PER_NUMBER = 10

    private fun isOperator(ch: Char?): Boolean = ch == '+' || ch == '-'

    /** The number currently being typed (after the last operator). */
    private fun lastNumber(expr: String): String {
        val i = maxOf(expr.lastIndexOf('+'), expr.lastIndexOf('-'))
        return expr.substring(i + 1)
    }

    fun applyKey(expr: String, key: String, decimals: Int): String {
        if (key == "clear") return ""
        if (key == "back") return expr.dropLast(1)

        val last = expr.lastOrNull()
        val current = lastNumber(expr)

        if (key == "+" || key == "-") {
            if (expr.isEmpty()) return expr // no leading operator
            if (isOperator(last)) return expr.dropLast(1) + key // swap operator
            if (last == '.') return expr.dropLast(1) + key // "12." + "+" -> "12+"
            return if (expr.length < MAX_EXPRESSION_LENGTH) expr + key else expr
        }

        if (expr.length >= MAX_EXPRESSION_LENGTH) return expr

        if (key == ".") {
            if (decimals == 0 || '.' in current) return expr
            return expr + if (current.isEmpty()) "0." else "."
        }

        if (key.length != 1 || key[0] !in '0'..'9') return expr

        val dot = current.indexOf('.')
        if (dot >= 0) {
            val fracLen = current.length - dot - 1
            return if (fracLen < decimals) expr + key else expr
        }
        if (current == "0") return expr.dropLast(1) + key // "0" + "5" -> "5"
        if (current.length >= MAX_DIGITS_PER_NUMBER) return expr
        return expr + key
    }

    /** True when the expression contains an operator, so the UI shows "= result". */
    fun hasOperator(expr: String): Boolean = '+' in expr || '-' in expr

    /**
     * Cleans what the phone keyboard put in the amount field: a comma counts as
     * the decimal point, other characters are dropped, at most `decimals` digits
     * after the point, no leading zeros.
     */
    fun normalize(text: String, decimals: Int): String {
        var expr = ""
        for (raw in text) {
            val ch = when (raw) {
                ',' -> '.'
                '−', '–' -> '-'
                else -> raw
            }
            if (ch in '0'..'9' || ch == '.' || ch == '+' || ch == '-') {
                expr = applyKey(expr, ch.toString(), decimals)
            }
        }
        return expr
    }
}
