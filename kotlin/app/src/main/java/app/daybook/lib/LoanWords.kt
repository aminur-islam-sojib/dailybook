package app.daybook.lib

import app.daybook.data.CurrencyBalance
import app.daybook.data.LoanKind

/** Plain words for loans. Port of src/lib/loanWords.ts. */
object LoanWords {
    /** "Owes you ৳2,500 + $20", "You owe ৳500", both joined with " · ", or "Settled". */
    fun balanceWords(balances: List<CurrencyBalance>): String {
        val open = balances.filter { it.balance != 0L }
        if (open.isEmpty()) return "Settled"
        val theyOwe = open.filter { it.balance > 0 }.map { Money.format(it.balance, it.currency) }
        val youOwe = open.filter { it.balance < 0 }.map { Money.format(-it.balance, it.currency) }
        return listOfNotNull(
            theyOwe.takeIf { it.isNotEmpty() }?.let { "Owes you ${it.joinToString(" + ")}" },
            youOwe.takeIf { it.isNotEmpty() }?.let { "You owe ${it.joinToString(" + ")}" },
        ).joinToString(" · ")
    }

    /** What a record was, from your side. */
    fun kindWords(kind: LoanKind, name: String): String = when (kind) {
        LoanKind.LENT -> "You lent $name"
        LoanKind.REPAID_TO_YOU -> "$name paid you back"
        LoanKind.BORROWED -> "You borrowed from $name"
        LoanKind.YOU_REPAID -> "You paid $name back"
    }

    /** One person's balance in one currency, as a headline. */
    fun balanceHeadline(name: String, balance: Long, currency: String): String = when {
        balance == 0L -> "You and $name are even"
        balance > 0 -> "$name owes you ${Money.format(balance, currency)}"
        else -> "You owe $name ${Money.format(-balance, currency)}"
    }
}
