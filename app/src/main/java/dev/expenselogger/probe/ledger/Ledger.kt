package dev.expenselogger.probe.ledger

import dev.expenselogger.probe.insights.Insights
import dev.expenselogger.probe.insights.SpendEvent

/** Needs keep life running; wants are choices. Used for the "needs vs wants" split. */
enum class SpendKind { NEED, WANT }

data class Category(
    val id: String,
    val name: String,
    val emoji: String,
    val kind: SpendKind,
    /** Optional monthly cap for this category. */
    val monthlyLimit: Double? = null,
    val hidden: Boolean = false,
    val builtIn: Boolean = true,
)

object Categories {
    val DEFAULTS = listOf(
        Category("food", "Food & dining", "🍽️", SpendKind.WANT),
        Category("groceries", "Groceries", "🛒", SpendKind.NEED),
        Category("transport", "Transport", "🚕", SpendKind.NEED),
        Category("shopping", "Shopping", "🛍️", SpendKind.WANT),
        Category("bills", "Bills & recharge", "💡", SpendKind.NEED),
        Category("home", "Rent & home", "🏠", SpendKind.NEED),
        Category("health", "Health", "💊", SpendKind.NEED),
        Category("fun", "Entertainment", "🎬", SpendKind.WANT),
        Category("travel", "Travel", "✈️", SpendKind.WANT),
        Category("family", "Family & gifts", "🎁", SpendKind.WANT),
        Category("education", "Education", "📚", SpendKind.NEED),
        Category("other", "Other", "📦", SpendKind.WANT),
    )
}

enum class PaymentSource { SMS, CASH }

/** How the category was set: by you on this payment, or by a remembered payee rule. */
enum class CategorySource { YOU, PAYEE_RULE }

/**
 * One spend (amount > 0) or refund (amount < 0), from a bank SMS or entered by hand.
 * Card-bill payments and own transfers never become Payments.
 */
data class Payment(
    /** Stable id: "sms:<inbox id>" or "cash:<row id>". */
    val id: String,
    val timeMillis: Long,
    val amount: Double,
    val payee: String?,
    val account: String?,
    val source: PaymentSource,
    val categoryId: String?,
    val categorySource: CategorySource?,
    /** Your verdict: false = regret, true = no regret, null = not rated. */
    val worth: Boolean?,
    val note: String?,
    /** In a Need category (rent, bills, groceries…): paid because you had to, so never asked about. */
    val isNeed: Boolean = false,
    /** Paid to a payee marked as a monthly bill: set aside from the budget, implies [isNeed]. */
    val isBill: Boolean = false,
) {
    val isRefund: Boolean get() = amount < 0
    /** Still waiting for "Any regret?": a spend, not rated, and not a necessity. */
    val toRate: Boolean get() = !isRefund && worth == null && !isNeed
    val needsCategory: Boolean get() = !isRefund && categoryId == null
}

/**
 * Money put into (outflow) or taken out of savings and investments, from an SMS the parser or you
 * marked as an investment. Never spending.
 */
data class Investment(val smsId: Long, val timeMillis: Long, val amount: Double, val payee: String?, val account: String?, val outflow: Boolean)

/** What you set on a single payment. */
data class Assignment(val paymentId: String, val categoryId: String?, val worth: Boolean?, val note: String?)

data class CashExpense(val id: Long, val timeMillis: Long, val amount: Double, val payee: String?, val note: String?)

/** A parsed SMS debit/refund, the minimum the ledger needs (keeps this file free of Android types). */
data class SmsSpend(val smsId: Long, val timeMillis: Long, val amount: Double, val payee: String?, val account: String?)

object Ledger {
    fun payeeKey(p: String?): String? = Insights.normalizePayee(p).takeIf { it != Insights.UNKNOWN_PAYEE }

    fun build(
        sms: List<SmsSpend>,
        cash: List<CashExpense>,
        assignments: Map<String, Assignment>,
        payeeRules: Map<String, String>,
        categories: List<Category>,
        /** Payee keys of BILL commitments. */
        billKeys: Set<String> = emptySet(),
    ): List<Payment> {
        val known = categories.map { it.id }.toSet()
        val needs = categories.filter { it.kind == SpendKind.NEED }.map { it.id }.toSet()
        fun resolve(id: String, payee: String?): Pair<String?, CategorySource?> {
            assignments[id]?.categoryId?.takeIf { it in known }?.let { return it to CategorySource.YOU }
            payeeKey(payee)?.let { payeeRules[it] }?.takeIf { it in known }?.let { return it to CategorySource.PAYEE_RULE }
            return null to null
        }
        fun isBill(payee: String?) = payeeKey(payee)?.let { it in billKeys } == true
        val fromSms = sms.map { s ->
            val id = "sms:${s.smsId}"
            val (cat, src) = resolve(id, s.payee)
            Payment(id, s.timeMillis, s.amount, s.payee, s.account, PaymentSource.SMS, cat, src, assignments[id]?.worth, assignments[id]?.note, cat in needs || isBill(s.payee), isBill(s.payee))
        }
        val fromCash = cash.map { c ->
            val id = "cash:${c.id}"
            val (cat, src) = resolve(id, c.payee)
            Payment(id, c.timeMillis, c.amount, c.payee, null, PaymentSource.CASH, cat, src, assignments[id]?.worth, assignments[id]?.note ?: c.note, cat in needs || isBill(c.payee), isBill(c.payee))
        }
        return (fromSms + fromCash).sortedByDescending { it.timeMillis }
    }

    fun spendEvents(payments: List<Payment>): List<SpendEvent> =
        payments.map { SpendEvent(it.timeMillis, it.amount, it.payee) }
}
