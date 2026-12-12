package app.daybook.lib

/**
 * Currencies the app knows about. Amounts are always stored as whole numbers
 * in the currency's smallest unit ("minor units"), e.g. paisa for BDT.
 * Port of src/lib/currency.ts.
 */
data class Currency(
    val code: String,
    val symbol: String,
    val name: String,
    /** Digits after the decimal point. 2 for BDT/USD, 0 for JPY/KRW. */
    val decimals: Int,
)

object Currencies {
    const val DEFAULT = "BDT"

    val all: List<Currency> = listOf(
        Currency("BDT", "৳", "Bangladeshi Taka", 2),
        Currency("USD", "$", "US Dollar", 2),
        Currency("EUR", "€", "Euro", 2),
        Currency("GBP", "£", "British Pound", 2),
        Currency("INR", "₹", "Indian Rupee", 2),
        Currency("PKR", "Rs", "Pakistani Rupee", 2),
        Currency("NPR", "Rs", "Nepalese Rupee", 2),
        Currency("LKR", "Rs", "Sri Lankan Rupee", 2),
        Currency("SAR", "SAR", "Saudi Riyal", 2),
        Currency("AED", "AED", "UAE Dirham", 2),
        Currency("QAR", "QAR", "Qatari Riyal", 2),
        Currency("KWD", "KWD", "Kuwaiti Dinar", 3),
        Currency("OMR", "OMR", "Omani Rial", 3),
        Currency("MYR", "RM", "Malaysian Ringgit", 2),
        Currency("SGD", "S$", "Singapore Dollar", 2),
        Currency("THB", "฿", "Thai Baht", 2),
        Currency("CNY", "CN¥", "Chinese Yuan", 2),
        Currency("JPY", "¥", "Japanese Yen", 0),
        Currency("KRW", "₩", "South Korean Won", 0),
        Currency("CAD", "CA$", "Canadian Dollar", 2),
        Currency("AUD", "A$", "Australian Dollar", 2),
    )

    private val byCode = all.associateBy { it.code }

    /** Unknown codes fall back to a 2-decimal currency showing the code itself. */
    fun get(code: String): Currency = byCode[code] ?: Currency(code, code, code, 2)
}
