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
) {
    val isCard: Boolean get() = suggested?.endsWith("card") == true
    /** What to show: your name, else "HDFC card ··1234", else "··1234". */
    val label: String get() = name ?: listOfNotNull(suggested, "··$digits").joinToString(" ")
}

/** An account SMS mention that isn't in your list, so its payments are being skipped. */
data class NewAccount(val digits: String, val suggested: String?, val messages: Int)

data class AccountsReport(
    val accounts: List<AccountSummary>,
    /** SMS payments that name no account (common for UPI), this period. */
    val noAccount: AccountSummary?,
    val newAccounts: List<NewAccount>,
)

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
        /** Which days count (this budget month); everything when null. */
        inPeriod: ((LocalDate) -> Boolean)? = null,
        zone: ZoneId = ZoneId.systemDefault(),
    ): AccountsReport {
        fun counts(p: Payment) = inPeriod == null ||
            inPeriod(Instant.ofEpochMilli(p.timeMillis).atZone(zone).toLocalDate())
        val sms = payments.filter { it.source == PaymentSource.SMS && counts(it) }

        val listed = myAccounts.ifEmpty { payments.mapNotNull { it.account }.toSet() }
        val suggestions = suggestions(rows)
        fun suggestionFor(d: String) = suggestions.entries.firstOrNull { TransactionParser.matchesAccount(d, it.key) }?.value

        val accounts = listed.map { d ->
            val mine = sms.filter { p -> p.account?.let { TransactionParser.matchesAccount(d, it) } == true }
                .sortedByDescending { it.timeMillis }
            AccountSummary(
                digits = d,
                name = names[d]?.takeIf { it.isNotBlank() },
                suggested = suggestionFor(d),
                spent = mine.sumOf { it.amount },
                count = mine.size,
                paymentIds = mine.map { it.id },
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
            .groupingBy { it }.eachCount()
            .map { (d, n) -> NewAccount(d, suggestionFor(d), n) }
            .sortedByDescending { it.messages }

        return AccountsReport(accounts, noAccount, newAccounts)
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
