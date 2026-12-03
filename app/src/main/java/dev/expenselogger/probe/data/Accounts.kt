package dev.expenselogger.probe.data

import dev.expenselogger.probe.ledger.Payment
import dev.expenselogger.probe.ledger.PaymentSource
import dev.expenselogger.probe.parser.IgnoreReason
import dev.expenselogger.probe.parser.ParseResult
import dev.expenselogger.probe.parser.TransactionParser
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One of your accounts or cards, with this period's spending. */
data class AccountSummary(
    /** Last digits, as you listed them (or as SMS print them when you listed none). */
    val digits: String,
    /** Your name for it, if you gave one. */
    val name: String?,
    /** A name guessed from the SMS: "HDFC card", "SBI account". Null if no SMS mentions it. */
    val suggested: String?,
    /** Net spending this period (refunds subtract). */
    val spent: Double,
    val count: Int,
    /** Payment ids this period, newest first. */
    val paymentIds: List<String>,
    /** Other numbers for the same money, e.g. the debit card of this account. */
    val aliases: List<String> = emptyList(),
) {
    val isCard: Boolean get() = suggested?.endsWith("card") == true
    /** What to show: your name, else "HDFC card ··1234", else "··1234". */
    val label: String get() = name ?: listOfNotNull(suggested, "··$digits").joinToString(" ")
}

/** An account SMS mention that isn't in your list, so its payments are being skipped. */
data class NewAccount(val digits: String, val suggested: String?, val messages: Int)

/** "Card ··4321 is part of account ··1234": their balances follow on from each other. */
data class LinkSuggestion(val number: String, val suggested: String?, val into: String, val matches: Int)

data class AccountsReport(
    val accounts: List<AccountSummary>,
    /** SMS payments that name no account (common for UPI), this period. */
    val noAccount: AccountSummary?,
    val newAccounts: List<NewAccount>,
    val links: List<LinkSuggestion> = emptyList(),
) {
    /** Things waiting for you on the Accounts page. */
    val toReview: Int get() = newAccounts.size + links.size
}

object Accounts {

    /**
     * Spending per account for the days [inPeriod] accepts, names from [names] (digits -> name),
     * and accounts that SMS mention but you haven't listed (minus [dismissed]).
     * With no accounts listed, every account seen in a payment is listed.
     */
    fun report(
        rows: List<SmsRow>,
        payments: List<Payment>,
        myAccounts: Set<String>,
        names: Map<String, String>,
        dismissed: Set<String>,
        /** Linked numbers: other number -> the account it belongs to. */
        aliases: Map<String, String> = emptyMap(),
        /** Link suggestions you rejected, as "number>account". */
        dismissedLinks: Set<String> = emptySet(),
        /** Which days count (this budget month); everything when null. */
        inPeriod: ((LocalDate) -> Boolean)? = null,
        zone: ZoneId = ZoneId.systemDefault(),
    ): AccountsReport {
        fun counts(p: Payment) = inPeriod == null ||
            inPeriod(Instant.ofEpochMilli(p.timeMillis).atZone(zone).toLocalDate())
        val sms = payments.filter { it.source == PaymentSource.SMS && counts(it) }

        fun isAlias(d: String) = aliases.keys.any { TransactionParser.matchesAccount(it, d) }
        val listed = myAccounts.ifEmpty { payments.mapNotNull { it.account }.toSet() }.filterNot(::isAlias)
        val suggestions = suggestions(rows)
        fun suggestionFor(d: String) = suggestions.entries.firstOrNull { TransactionParser.matchesAccount(d, it.key) }?.value

        val accounts = listed.map { d ->
            val numbers = listOf(d) + aliases.filterValues { it == d }.keys
            val mine = sms.filter { p -> p.account?.let { a -> numbers.any { TransactionParser.matchesAccount(it, a) } } == true }
                .sortedByDescending { it.timeMillis }
            AccountSummary(
                digits = d,
                name = names[d]?.takeIf { it.isNotBlank() },
                suggested = suggestionFor(d),
                spent = mine.sumOf { it.amount },
                count = mine.size,
                paymentIds = mine.map { it.id },
                aliases = numbers.drop(1).sorted(),
            )
        }.sortedWith(compareByDescending<AccountSummary> { it.spent }.thenBy { it.digits })

        val none = sms.filter { it.account == null }.sortedByDescending { it.timeMillis }
        val noAccount = if (none.isEmpty()) null else AccountSummary(
            "", "No account in SMS", null, none.sumOf { it.amount }, none.size, none.map { it.id },
        )

        // Skipped because the account isn't listed: read the message again to see which account.
        val newAccounts = if (myAccounts.isEmpty()) emptyList() else rows
            .filter { (it.result as? ParseResult.Ignored)?.reason == IgnoreReason.NOT_MY_ACCOUNT }
            .mapNotNull { r -> (TransactionParser.parseContent(r.sms.body) as? ParseResult.Transaction)?.account }
            .filter { a -> dismissed.none { TransactionParser.matchesAccount(it, a) } }
            .filterNot(::isAlias)
            .groupingBy { it }.eachCount()
            .map { (d, n) -> NewAccount(d, suggestionFor(d), n) }
            .sortedByDescending { it.messages }

        val links = linkSuggestions(rows, accounts.filterNot { it.isCard }.map { it.digits }, aliases, dismissedLinks)
        // A number found in SMS that belongs to an account is offered as a link, not as new.
        val linked = links.map { it.number }.toSet()
        return AccountsReport(accounts, noAccount, newAccounts.filterNot { it.digits in linked }, links)
    }

    /** Every transaction in [rows], including those skipped only because the account isn't listed. */
    private data class Seen(val time: Long, val txn: ParseResult.Transaction, val bank: String?, val card: Boolean)

    private fun seen(rows: List<SmsRow>): List<Seen> = rows.mapNotNull { r ->
        val t = when (val res = r.result) {
            is ParseResult.Transaction -> res
            is ParseResult.Ignored -> if (res.reason == IgnoreReason.NOT_MY_ACCOUNT) TransactionParser.parseContent(r.sms.body) as? ParseResult.Transaction else null
            else -> null
        } ?: return@mapNotNull null
        val d = t.account ?: return@mapNotNull null
        Seen(r.sms.timeMillis, t, bankName(r.sender.header), isCard(r.sms.body, d))
    }

    /**
     * Debit cards spend from an account but SMS print the card number. If a card's stated balance
     * follows on from an account's (previous balance -/+ this amount, to the rupee), they are the
     * same money. Credit cards state a limit, not a balance, so they never match.
     */
    fun linkSuggestions(
        rows: List<SmsRow>,
        accountNumbers: List<String>,
        aliases: Map<String, String>,
        dismissedLinks: Set<String>,
        tolerance: Double = 1.0,
    ): List<LinkSuggestion> {
        val all = seen(rows).filter { it.txn.balance != null }
        val cards = all.filter { it.card }.map { it.txn.account!! }.toSet()
            .filter { c -> aliases.keys.none { TransactionParser.matchesAccount(it, c) } && accountNumbers.none { TransactionParser.matchesAccount(it, c) } }
        val suggestions = suggestions(rows)
        val out = mutableListOf<LinkSuggestion>()
        for (card in cards) {
            val cardTxns = all.filter { it.txn.account == card }
            val bank = cardTxns.firstNotNullOfOrNull { it.bank }
            val best = accountNumbers.mapNotNull { acct ->
                if ("$card>$acct" in dismissedLinks) return@mapNotNull null
                val acctTxns = all.filter { a -> a.txn.account?.let { TransactionParser.matchesAccount(acct, it) } == true }
                if (acctTxns.isEmpty() || (bank != null && acctTxns.none { it.bank == bank })) return@mapNotNull null
                // Walk both in time order; count hand-overs between the two numbers that add up.
                var good = 0; var bad = 0
                var prev: Seen? = null
                for (x in (cardTxns + acctTxns).sortedBy { it.time }) {
                    val p = prev
                    if (p != null && (p.txn.account == card) != (x.txn.account == card)) {
                        val expected = p.txn.balance!! + if (x.txn.outflow) -x.txn.amount else x.txn.amount
                        if (kotlin.math.abs(expected - x.txn.balance!!) < tolerance) good++ else bad++
                    }
                    prev = x
                }
                if (good > 0 && good > bad) acct to good else null
            }.maxByOrNull { it.second } ?: continue
            out += LinkSuggestion(card, suggestions[card], best.first, best.second)
        }
        return out.sortedByDescending { it.matches }
    }

    /** digits -> "HDFC card" / "HDFC account", from the sender and the words around the digits. */
    fun suggestions(rows: List<SmsRow>): Map<String, String> {
        val votes = mutableMapOf<String, MutableMap<String, Int>>()
        for (r in rows) {
            val t = TransactionParser.parseContent(r.sms.body) as? ParseResult.Transaction ?: continue
            val d = t.account ?: continue
            val bank = bankName(r.sender.header) ?: continue
            val guess = "$bank ${if (isCard(r.sms.body, d)) "card" else "account"}"
            votes.getOrPut(d) { mutableMapOf() }.merge(guess, 1, Int::plus)
        }
        return votes.mapValues { (_, v) -> v.maxBy { it.value }.key }
    }

    /** True when the message calls the account with [digits] a card ("Credit Card XX1234", "card ending 1234"). */
    fun isCard(body: String, digits: String): Boolean {
        val at = body.indexOf(digits).takeIf { it >= 0 } ?: return false
        val before = body.substring(maxOf(0, at - 30), at).lowercase()
        val card = before.lastIndexOf("card")
        val acct = maxOf(before.lastIndexOf("a/c"), before.lastIndexOf("acct"), before.lastIndexOf("account"))
        return card >= 0 && card > acct
    }

    private val banks = listOf(
        "HDFC" to "HDFC", "ICICI" to "ICICI", "SBI" to "SBI", "AXIS" to "Axis", "KOTAK" to "Kotak",
        "IDFC" to "IDFC First", "YESB" to "Yes Bank", "INDUS" to "IndusInd", "PNB" to "PNB",
        "BOI" to "Bank of India", "BOB" to "Bank of Baroda", "CANARA" to "Canara", "CANBNK" to "Canara",
        "UNION" to "Union Bank", "FEDBNK" to "Federal", "FEDERAL" to "Federal", "AUBANK" to "AU",
        "RBL" to "RBL", "SCBANK" to "Standard Chartered", "HSBC" to "HSBC", "AMEX" to "Amex",
        "ONECRD" to "OneCard", "SLICE" to "Slice", "JUPITER" to "Jupiter", "PAYTM" to "Paytm",
        "AIRTEL" to "Airtel", "IPPB" to "IPPB", "CITI" to "Citi",
    )

    /** "HDFCBK" -> "HDFC". Null when the header isn't a known bank. */
    fun bankName(header: String): String? {
        val h = header.uppercase()
        return banks.firstOrNull { (key, _) -> h.contains(key) }?.second
    }
}
