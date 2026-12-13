package app.daybook.lib

import java.text.BreakIterator
import java.util.Locale

/**
 * Curated icon and emoji choices for the category editor, plus name
 * validation and Unicode-safe name normalization. Port of src/lib/categoryIcons.ts.
 */
data class IconChoice(
    val name: String,
    /** What TalkBack reads out; unique. */
    val label: String,
    val words: String,
)

object CategoryIcons {
    const val NAME_MAX = 30

    val ICON_CHOICES: List<IconChoice> = listOf(
        // Food & drink
        IconChoice("silverware-fork-knife", "Meal", "food restaurant meal eat lunch dinner"),
        IconChoice("food", "Fast food", "food burger fast food snack"),
        IconChoice("coffee", "Coffee", "coffee tea cafe drink"),
        IconChoice("cup", "Drink", "drink cup juice"),
        IconChoice("cart", "Groceries", "grocery groceries market shopping cart bazar"),
        IconChoice("fish", "Fish", "fish market seafood"),
        IconChoice("food-apple", "Fruit", "fruit apple vegetables healthy"),
        IconChoice("cake-variant", "Cake", "cake sweets dessert birthday"),
        // Transport
        IconChoice("bus", "Bus", "bus transport travel commute"),
        IconChoice("car", "Car", "car taxi uber ride"),
        IconChoice("motorbike", "Motorbike", "motorbike bike pathao ride"),
        IconChoice("rickshaw", "Rickshaw", "rickshaw cng auto transport"),
        IconChoice("train", "Train", "train rail metro"),
        IconChoice("airplane", "Flight", "flight airplane travel trip"),
        IconChoice("gas-station", "Fuel", "fuel petrol gas octane"),
        IconChoice("parking", "Parking", "parking toll"),
        // Home & bills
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
        // Shopping & personal
        IconChoice("shopping", "Shopping bag", "shopping bag clothes"),
        IconChoice("tshirt-crew", "Clothes", "clothes clothing fashion"),
        IconChoice("shoe-sneaker", "Shoes", "shoes"),
        IconChoice("lipstick", "Beauty", "beauty cosmetics makeup"),
        IconChoice("content-cut", "Haircut", "haircut salon barber"),
        IconChoice("laptop", "Laptop", "laptop computer gadget electronics office"),
        IconChoice("gift", "Gift", "gift present"),
        // Health & family
        IconChoice("medical-bag", "Medical", "health medical hospital doctor"),
        IconChoice("pill", "Medicine", "medicine pharmacy pills"),
        IconChoice("tooth", "Dentist", "dentist teeth"),
        IconChoice("dumbbell", "Gym", "gym fitness sport"),
        IconChoice("account-group", "Family", "family people relatives"),
        IconChoice("baby-carriage", "Baby", "baby kids child"),
        IconChoice("paw", "Pet", "pet dog cat"),
        IconChoice("hand-heart", "Charity", "charity donation zakat sadaqah"),
        IconChoice("mosque", "Mosque", "mosque religion prayer"),
        // Learning & fun
        IconChoice("school", "School", "education school tuition"),
        IconChoice("book-open-variant", "Books", "books reading study"),
        IconChoice("movie-open", "Movies", "movie cinema fun entertainment"),
        IconChoice("gamepad-variant", "Games", "games gaming"),
        IconChoice("music", "Music", "music concert"),
        IconChoice("beach", "Holiday", "holiday vacation trip tour"),
        IconChoice("party-popper", "Party", "party celebration event"),
        // Money & work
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
        "🛒", "🛍️", "👕", "👟", "💄", "💇", "🎁", "💍",
        "🚌", "🚕", "🏍️", "🛺", "🚆", "✈️", "⛽", "🅿️",
        "🏠", "💡", "💧", "🔥", "📶", "📱", "📺", "🔧", "🧹",
        "💊", "🏥", "🦷", "🏋️", "👨‍👩‍👧", "👶", "🐶", "🐱", "🤲", "🕌",
        "🎓", "📚", "🎬", "🎮", "🎵", "🏖️", "🎉", "⚽",
        "💰", "💵", "🏦", "💳", "🐷", "📈", "💼", "🏪", "🤝", "🧾", "📦", "⭐",
    )

    fun searchIcons(query: String): List<IconChoice> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return ICON_CHOICES
        return ICON_CHOICES.filter {
            q in it.words || q in it.name || q in it.label.lowercase(Locale.ROOT)
        }
    }

    /**
     * The first emoji in what the user typed or pasted, kept whole (family,
     * skin tone and flag emoji are several code points). Null if there's none.
     */
    fun firstEmoji(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        val it = BreakIterator.getCharacterInstance(Locale.ROOT)
        it.setText(trimmed)
        val start = it.first()
        val end = it.next()
        if (end == BreakIterator.DONE) return null
        val first = trimmed.substring(start, end)
        return if (hasEmojiCodePoint(first)) first else null
    }

    private fun hasEmojiCodePoint(s: String): Boolean {
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            i += Character.charCount(cp)
            val isEmoji = cp >= 0x1F000 ||
                cp in 0x2600..0x27BF ||
                cp in 0x2300..0x23FF ||
                cp == 0x2B50 ||
                cp == 0x2B55 ||
                cp == 0x200D
            if (isEmoji) return true
        }
        return false
    }

    fun nameProblem(name: String, previous: String? = null): String? {
        val n = name.trim()
        if (n.isEmpty()) return "Give the category a name."
        if (n.length > NAME_MAX && n != previous?.trim()) return "Keep the name under $NAME_MAX characters."
        return null
    }

    /** Case-insensitive across all alphabets (not just ASCII A-Z). */
    fun nameKey(name: String): String = name.trim().lowercase(Locale.ROOT)
}
