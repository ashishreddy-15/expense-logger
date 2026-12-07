package dev.expenselogger.probe.insights

import java.time.LocalDate
import java.time.ZoneId

/** Money put into savings or investments (positive) or taken out (negative), for recurring checks. */
data class SavingEvent(val timeMillis: Long, val amount: Double, val payee: String?)

/**
 * "Looks like a monthly bill / SIP": a payee paid a similar amount in each of the last few
 * budget months, not yet a commitment and not dismissed. [amount] is the latest payment,
 * offered as the expected amount.
 */
data class Suggestion(
    val payeeKey: String,
    /** The payee as banks print it (latest payment). */
    val name: String,
    val amount: Double,
    /** BILL for spending, SAVING for investments. */
    val kind: CommitmentKind,
    /** How many budget months in a row it was paid. */
    val months: Int,
    /** Day of month it usually goes out (latest payment's day). */
    val usualDay: Int?,
)

/** A SAVING commitment (SIP) that hasn't gone out this budget month, a few days past its usual day. */
data class MissedSaving(val commitment: Commitment, val usualDay: Int)

/** Recurring payments: suggestions and missed SIPs. Pure, so it's unit-tested. */
object Recurring {
    fun suggestions(
        spends: List<SpendEvent>,
        savings: List<SavingEvent>,
        commitments: List<Commitment>,
        dismissed: Set<String>,
        settings: BudgetSettings,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<Suggestion> = emptyList()

    fun missedSavings(
        savings: List<SavingEvent>,
        commitments: List<Commitment>,
        settings: BudgetSettings,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
        graceDays: Int = 3,
    ): List<MissedSaving> = emptyList()
}
