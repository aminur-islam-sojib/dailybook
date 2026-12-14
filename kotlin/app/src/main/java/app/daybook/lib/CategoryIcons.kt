package app.daybook.lib

/**
 * Choices for the category editor: a curated set of icons from the icon font
 * (with words to search by) and common emoji. Port of src/lib/categoryIcons.ts.
 */
data class IconChoice(val name: String, /** What TalkBack reads; unique. */ val label: String, val words: String)

val ICON_CHOICES: List<IconChoice> = listOf(
    IconChoice("silverware-fork-knife", "Meal", "food restaurant meal eat lunch dinner"),
    IconChoice("food", "Fast food", "food burger fast food snack"),
    IconChoice("coffee", "Coffee", "coffee tea cafe drink"),
    IconChoice("cup", "Drink", "drink cup juice"),
    IconChoice("cart", "Groceries", "grocery groceries market shopping cart bazar"),
    IconChoice("fish", "Fish", "fish market seafood"),
    IconChoice("food-apple", "Fruit", "fruit apple vegetables healthy"),
    IconChoice("cake-variant", "Cake", "cake sweets dessert birthday"),
    IconChoice("bus", "Bus", "bus transport travel commute"),
    IconChoice("car", "Car", "car taxi uber ride"),
    IconChoice("motorbike", "Motorbike", "motorbike bike pathao ride"),
    IconChoice("rickshaw", "Rickshaw", "rickshaw cng auto transport"),
    IconChoice("train", "Train", "train rail metro"),
    IconChoice("airplane", "Flight", "flight airplane travel trip"),
    IconChoice("gas-station", "Fuel", "fuel petrol gas octane"),
    IconChoice("parking", "Parking", "parking toll"),
    IconChoice("home", "Home", "home rent house"),
    IconChoice("receipt", "Receipt", "bills receipt invoice"),
    IconChoice("flash", "Electricity", "electricity power bill"),
    IconChoice("water", "Water", "water bill"),
    IconChoice("fire", "Cooking gas", "gas cooking stove bill"),
    IconChoice("wifi", "Internet", "internet wifi broadband"),
    IconChoice("cellphone", "Mobile phone", "mobile phone recharge"),
    IconChoice("television", "TV", "tv cable dish"),
    IconChoice("tools", "Repairs", "repair maintenance tools"),
    IconChoice("broom", "Cleaning", "cleaning maid helper"),
    IconChoice("shopping", "Shopping bag", "shopping bag clothes"),
    IconChoice("tshirt-crew", "Clothes", "clothes clothing fashion"),
    IconChoice("shoe-sneaker", "Shoes", "shoes"),
    IconChoice("lipstick", "Beauty", "beauty cosmetics makeup"),
    IconChoice("content-cut", "Haircut", "haircut salon barber"),
    IconChoice("laptop", "Laptop", "laptop computer gadget electronics office"),
    IconChoice("gift", "Gift", "gift present"),
    IconChoice("medical-bag", "Medical", "health medical hospital doctor"),
    IconChoice("pill", "Medicine", "medicine pharmacy pills"),
    IconChoice("tooth", "Dentist", "dentist teeth"),
    IconChoice("dumbbell", "Gym", "gym fitness sport"),
    IconChoice("account-group", "Family", "family people relatives"),
    IconChoice("baby-carriage", "Baby", "baby kids child"),
    IconChoice("paw", "Pet", "pet dog cat"),
    IconChoice("hand-heart", "Charity", "charity donation zakat sadaqah"),
    IconChoice("mosque", "Mosque", "mosque religion prayer"),
    IconChoice("school", "School", "education school tuition"),
    IconChoice("book-open-variant", "Books", "books reading study"),
    IconChoice("movie-open", "Movies", "movie cinema fun entertainment"),
    IconChoice("gamepad-variant", "Games", "games gaming"),
    IconChoice("music", "Music", "music concert"),
    IconChoice("beach", "Holiday", "holiday vacation trip tour"),
    IconChoice("party-popper", "Party", "party celebration event"),
    IconChoice("cash", "Cash", "cash salary money"),
    IconChoice("cash-multiple", "Money", "money income cash"),
    IconChoice("bank", "Bank", "bank fees charges"),
    IconChoice("credit-card", "Card", "card credit emi installment"),
    IconChoice("piggy-bank", "Savings", "savings piggy bank deposit"),
    IconChoice("chart-line", "Investment", "investment stocks profit"),
    IconChoice("briefcase", "Work", "work job business office"),
    IconChoice("storefront", "Shop", "business shop store sales"),
    IconChoice("handshake", "Deal", "deal commission business"),
    IconChoice("percent", "Percent", "interest tax discount"),
    IconChoice("shield-check", "Insurance", "insurance"),
    IconChoice("hand-coin", "Loan", "loan lend borrow"),
    IconChoice("dots-horizontal-circle", "Other", "other misc"),
    IconChoice("tag", "Tag", "tag label other"),
)

val EMOJI_CHOICES: List<String> = listOf(
    "🍔", "🍕", "🍜", "🍛", "🥘", "☕", "🍵", "🧃", "🍎", "🥦", "🐟", "🍰",
    "🛒", "🛍️", "👕", "👟", "💄", "💇", "🎁", "💍", "🚌", "🚕", "🏍️", "🛺",
    "🚆", "✈️", "⛽", "🅿️", "🏠", "💡", "💧", "🔥", "📶", "📱", "📺", "🔧",
    "🧹", "💊", "🏥", "🦷", "🏋️", "👨‍👩‍👧", "👶", "🐶", "🐱", "🤲", "🕌", "🎓",
    "📚", "🎬", "🎮", "🎵", "🏖️", "🎉", "⚽", "💰", "💵", "🏦", "💳", "🐷",
    "📈", "💼", "🏪", "🤝", "🧾", "📦", "⭐",
)

const val CATEGORY_NAME_MAX = 30

object CategoryIcons {
    /** Lower-case words for the icon search; an empty query shows everything. */
    fun search(query: String): List<IconChoice> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return ICON_CHOICES
        return ICON_CHOICES.filter { q in it.words || q in it.name || q in it.label.lowercase() }
    }

    /**
     * The first emoji in what the user typed or pasted, kept whole (family,
     * skin tone, keycap and flag emoji are several code points). Null if the
     * first character isn't an emoji.
     */
    fun firstEmoji(text: String): String? {
        val s = text.trim()
        if (s.isEmpty()) return null
        val first = s.codePointAt(0)
        var i = Character.charCount(first)
        if (isRegionalIndicator(first)) {
            if (i < s.length && isRegionalIndicator(s.codePointAt(i))) i += Character.charCount(s.codePointAt(i))
            return s.substring(0, i)
        }
        if (!isPictographic(first)) return null
        while (i < s.length) {
            val cp = s.codePointAt(i)
            when {
                cp == 0xFE0F || cp == 0xFE0E || cp == 0x20E3 || cp in 0x1F3FB..0x1F3FF || cp in 0xE0020..0xE007F -> i += Character.charCount(cp)
                cp == 0x200D && i + 1 < s.length -> {
                    val next = s.codePointAt(i + 1)
                    if (!isPictographic(next)) break
                    i += 1 + Character.charCount(next)
                }
                else -> break
            }
        }
        return s.substring(0, i)
    }

    private fun isRegionalIndicator(cp: Int) = cp in 0x1F1E6..0x1F1FF

    /** Close to Unicode's Extended_Pictographic: the emoji blocks and the older symbols used as emoji. */
    private fun isPictographic(cp: Int) = cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x2300..0x23FF ||
        cp in 0x2B00..0x2BFF || cp in 0x2190..0x21FF || cp in 0x1FC00..0x1FFFD ||
        cp == 0x00A9 || cp == 0x00AE || cp == 0x203C || cp == 0x2049 || cp == 0x2122 || cp == 0x2139 ||
        cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299 || cp in 0x25AA..0x25FE || cp == 0x24C2

    /** An error message, or null if the name is fine. `previous` (the saved name) may stay even if it's long. */
    fun nameProblem(name: String, previous: String? = null): String? {
        val n = name.trim()
        if (n.isEmpty()) return "Give the category a name."
        if (n.length > CATEGORY_NAME_MAX && n != previous?.trim()) return "Keep the name under $CATEGORY_NAME_MAX characters."
        return null
    }

    /** How two names are compared: outer spaces and letter case (any alphabet) don't count. */
    fun nameKey(name: String) = name.trim().lowercase()
}
