package dev.expenselogger.probe.parser

/** What you said about one message, from "Not spending" (or "Count it" to undo an automatic skip). */
enum class MarkReason {
    /** Spam, a reminder, an autopay alert: no money moved. */
    NOT_PAYMENT,
    /** The same payment as another message. */
    DUPLICATE,
    /** Count it even if it looks like a duplicate or matches a pattern you ignored. */
    KEEP,
}

/** Why someone says a payment isn't spending (the four choices in the app). */
enum class NotSpendingReason { NOT_PAYMENT, DUPLICATE, OWN_MONEY, SAVING }

object Fingerprint {
    private val space = Regex("""\s+""")

    /**
     * The shape of a message: lowercase words, with every word that contains a digit
     * (amounts, dates, account and reference numbers) replaced by '#'. Next month's
     * "AutoPay Alert! ... Rs.2810 ... on 05/JAN/2027" has the same fingerprint as this
     * month's. Scoped to the sender header, so another bank's wording never matches.
     */
    fun of(header: String?, body: String): String {
        val words = body.lowercase().split(space).filter { it.isNotEmpty() }
            .joinToString(" ") { w -> if (w.any(Char::isDigit)) "#" else w }
        return "${header.orEmpty().uppercase()}|$words"
    }
}

object Duplicates {
    /** A parsed transaction message, enough to spot repeats. */
    data class Item(val id: Long, val timeMillis: Long, val body: String, val txn: ParseResult.Transaction)

    private val space = Regex("""\s+""")

    /**
     * Messages that repeat an earlier one, so the payment would be counted twice. Only
     * certain cases: the same reference number for the same amount and direction (a bank
     * and a UPI app both reporting it), or word-for-word the same text within [windowMillis]
     * (a re-delivered SMS). Two equal amounts close together are NOT treated as duplicates:
     * two ₹20 teas are real.
     */
    fun find(items: List<Item>, windowMillis: Long = 3 * 60_000L): Set<Long> {
        val dups = mutableSetOf<Long>()
        val byRef = mutableSetOf<Triple<String, Double, Boolean>>()
        val lastByText = mutableMapOf<String, Long>()
        for (item in items.sortedWith(compareBy({ it.timeMillis }, { it.id }))) {
            val t = item.txn
            val refKey = t.reference?.let { Triple(it, t.amount, t.outflow) }
            val text = item.body.replace(space, " ").trim().lowercase()
            val lastSame = lastByText[text]
            val dup = (refKey != null && refKey in byRef) ||
                (lastSame != null && item.timeMillis - lastSame <= windowMillis)
            if (dup) dups += item.id
            if (refKey != null) byRef += refKey
            lastByText[text] = item.timeMillis
        }
        return dups
    }
}
