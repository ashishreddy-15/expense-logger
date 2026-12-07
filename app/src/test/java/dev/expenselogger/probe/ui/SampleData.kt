package dev.expenselogger.probe.ui

import dev.expenselogger.probe.data.RawSms
import dev.expenselogger.probe.data.SmsRow
import dev.expenselogger.probe.insights.BudgetSettings
import dev.expenselogger.probe.insights.Commitment
import dev.expenselogger.probe.insights.CommitmentKind
import dev.expenselogger.probe.parser.ParserConfig
import dev.expenselogger.probe.parser.Senders
import dev.expenselogger.probe.parser.TransactionParser
import dev.expenselogger.probe.insights.CategoryInsights
import dev.expenselogger.probe.insights.Insights
import dev.expenselogger.probe.ledger.Assignment
import dev.expenselogger.probe.ledger.CashExpense
import dev.expenselogger.probe.ledger.Categories
import dev.expenselogger.probe.ledger.Ledger
import dev.expenselogger.probe.ledger.SmsSpend
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

/**
 * SYNTHETIC data for screenshot tests: ~75 days of realistic-looking spending, some payees
 * remembered, some payments rated, a few left to categorise today. "Now" = Mon 14 Dec 2026, 21:30.
 */
object SampleData {
    val zone: ZoneId = ZoneId.systemDefault()
    val now: LocalDateTime = LocalDateTime.of(2026, 12, 14, 21, 30)
    val nowMillis: Long get() = now.atZone(zone).toInstant().toEpochMilli()
    private fun at(d: LocalDateTime) = d.atZone(zone).toInstant().toEpochMilli()

    /** Rent, paid on the 1st and marked as a monthly bill: set aside from the budget. */
    const val RENT = 15_000.0
    private val rent = Commitment("SHARMA PROPERTIES", "Rent", RENT, CommitmentKind.BILL)

    /** [budget] is what's left for flexible spending; rent is added on top as a monthly bill. */
    fun state(
        budget: Double? = 30_000.0,
        reviewedDays: Int = 5,
        /** Pretend it is this moment (default: 14 Dec, 21:30). */
        nowAt: LocalDateTime = now,
        /** False: rent has not gone out yet this month. */
        rentPaid: Boolean = true,
        /** False: no savings & investments this month. */
        investments: Boolean = true,
    ): UiState {
        val now = nowAt
        val nowMillis = at(now)
        val rnd = Random(7)
        val sms = mutableListOf<SmsSpend>()
        var id = 1L
        // Shopping goes on the card (9012), payments with no payee name no account (UPI), the rest on 1234.
        fun add(t: LocalDateTime, amount: Double, payee: String?) {
            val acct = when (payee) { "AMAZON PAY INDIA", "MYNTRA" -> "9012"; null -> null; else -> "1234" }
            sms += SmsSpend(id++, at(t), amount, payee, acct)
        }
        var day = now.toLocalDate().minusDays(75)
        while (!day.isAfter(now.toLocalDate())) {
            val weekend = day.dayOfWeek.value >= 6
            repeat(rnd.nextInt(1, 3)) { add(day.atTime(8 + rnd.nextInt(3), 10), 20.0 + rnd.nextInt(60), "CHAI POINT") }
            if (rnd.nextDouble() < 0.6) add(day.atTime(13, 15), 120.0 + rnd.nextInt(180), "OFFICE CANTEEN")
            if (rnd.nextDouble() < (if (weekend) 0.8 else 0.35)) add(day.atTime(21, 40), 250.0 + rnd.nextInt(450), "SWIGGY")
            if (rnd.nextDouble() < 0.15) add(day.atTime(18, 5), 300.0 + rnd.nextInt(900), "BIGBASKET")
            if (rnd.nextDouble() < 0.25) add(day.atTime(9, 30), 80.0 + rnd.nextInt(220), "UBER INDIA")
            if (weekend && rnd.nextDouble() < 0.4) add(day.atTime(16, 0), 1200.0 + rnd.nextInt(2500), "AMAZON PAY INDIA")
            if (rnd.nextDouble() < 0.2) add(day.atTime(10, 30), 60.0 + rnd.nextInt(200), null)
            if (day.dayOfMonth == 5) add(day.atTime(11, 0), 499.0, "AIRTEL")
            if (day.dayOfMonth == 1 && (rentPaid || day != now.toLocalDate().withDayOfMonth(1))) add(day.atTime(10, 0), RENT, "SHARMA PROPERTIES")
            day = day.plusDays(1)
        }
        // Today: a few uncategorised ones.
        add(now.minusHours(2), 649.0, "PVR CINEMAS")
        add(now.minusHours(5), 185.0, "MEDPLUS")
        add(now.minusHours(1), 1_299.0, "MYNTRA")
        // The SMS behind today's three, so Review and the payment sheet can show them.
        val todaysTexts = listOf(
            "Sent Rs.649.00 From HDFC Bank A/C *1234 To PVR CINEMAS On 14/12/26 Ref 634812094411 Not You? Call 18002586161",
            "Sent Rs.185.00 From HDFC Bank A/C *1234 To MEDPLUS On 14/12/26 Ref 634812090032 Not You? Call 18002586161",
            "Rs.1,299.00 spent on HDFC Bank Card x9012 at MYNTRA on 2026-12-14:20:31:07. Avl Lmt: Rs.84,210. Not you? Call 18002586161",
        )
        val address = "AX-HDFCBK-S"
        fun row(smsId: Long, time: Long, body: String) =
            SmsRow(RawSms(smsId, address, body, time, 1), 1, Senders.classify(address), TransactionParser.parseSms(address, body, ParserConfig()))
        val rows = sms.takeLast(3).zip(todaysTexts).map { (sp, body) -> row(sp.smsId, sp.timeMillis, body) } +
            // This month's savings & investments (parsed as INVESTMENT, so never spending).
            if (!investments) emptyList() else listOf(
                row(9001, at(now.withDayOfMonth(5).withHour(7)), "Sent Rs.5000.00 From HDFC Bank A/C *1234 To GROWW On 05/12/26 Ref 634812012222"),
                row(9002, at(now.withDayOfMonth(9).withHour(19)), "Sent Rs.3000.00 From HDFC Bank A/C *1234 To ZERODHA BROKING LTD On 09/12/26 Ref 634812011111"),
                row(9003, at(now.withDayOfMonth(2).withHour(11)), "INR 2,000.00 debited from A/c XX1234 on 02-DEC-26 for PPF A/c XX4321 contribution"),
                row(9004, at(now.withDayOfMonth(11).withHour(15)), "Rs.4,000.00 credited to A/c XX1234 on 11-12-26 from ICICI PRU MF redemption"),
            )
        sms += SmsSpend(id++, at(now.minusDays(3)), -400.0, "SWIGGY", "1234")

        val rules = mapOf(
            "CHAI POINT" to "food", "OFFICE CANTEEN" to "food", "SWIGGY" to "food",
            "BIGBASKET" to "groceries", "UBER INDIA" to "transport", "AIRTEL" to "bills", "SHARMA PROPERTIES" to "home",
        )
        val assignments = sms.filter { it.payee == "AMAZON PAY INDIA" }.mapIndexed { i, s ->
            "sms:${s.smsId}" to Assignment("sms:${s.smsId}", "shopping", if (i % 3 == 0) false else null, null)
        }.toMap() + sms.filter { it.payee == "SWIGGY" }.takeLast(6).mapIndexed { i, s ->
            "sms:${s.smsId}" to Assignment("sms:${s.smsId}", null, i % 2 == 0, null)
        }.toMap() + sms.filter { it.payee == "UBER INDIA" }.takeLast(1).associate { s ->
            // A third regretted payee, so Month's "See all" link shows.
            "sms:${s.smsId}" to Assignment("sms:${s.smsId}", null, false, null)
        }
        val cash = listOf(CashExpense(1, at(now.minusHours(7)), 60.0, "Auto rickshaw", null))

        val cats = Categories.DEFAULTS.map { if (it.id == "food") it.copy(monthlyLimit = 6_000.0) else it }
        val payments = Ledger.build(sms, cash, assignments + ("cash:1" to Assignment("cash:1", "transport", null, null)), rules, cats, setOf(rent.payeeKey))
        val settings = BudgetSettings(monthlyBudget = budget?.plus(RENT), monthlyIncome = 85_000.0)
        val report = Insights.report(Ledger.spendEvents(payments), settings, nowMillis, zone, listOf(rent))
        val today = now.toLocalDate()
        val catReport = CategoryInsights.report(payments, cats, report.period, report.period.previous(1), today, zone)
        val reviewed = (1..reviewedDays).map { today.minusDays(it.toLong()) }.toSet()
        val streaks = CategoryInsights.streaks(reviewed, payments, settings, today, zone, listOf(rent))
        return UiState(
            hasSms = true, hasPhone = true, budget = settings,
            report = report, payments = payments, categories = cats,
            categoryReport = catReport, streaks = streaks, rows = rows, commitments = listOf(rent),
            onboarded = true, dismissedTips = TipId.ALL,
        )
    }
}
