package dev.expenselogger.probe.ledger

import dev.expenselogger.probe.insights.BudgetSettings
import dev.expenselogger.probe.insights.CategoryInsights
import dev.expenselogger.probe.insights.Insights
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class LedgerTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(d: Int, h: Int = 12) = LocalDateTime.of(2026, 12, d, h, 0).atZone(zone).toInstant().toEpochMilli()
    private val cats = Categories.DEFAULTS
    private val today = LocalDate.of(2026, 12, 10)

    @Test fun assignmentBeatsPayeeRuleAndRuleFillsTheRest() {
        val sms = listOf(
            SmsSpend(1, at(9), 300.0, "SWIGGY", "1234"),
            SmsSpend(2, at(10), 250.0, "Swiggy", "1234"),
            SmsSpend(3, at(10), 90.0, null, "1234"),
        )
        val p = Ledger.build(
            sms, emptyList(),
            assignments = mapOf("sms:1" to Assignment("sms:1", "groceries", false, null)),
            payeeRules = mapOf("SWIGGY" to "food"),
            categories = cats,
        ).associateBy { it.id }
        assertEquals("groceries", p["sms:1"]!!.categoryId)
        assertEquals(CategorySource.YOU, p["sms:1"]!!.categorySource)
        assertEquals("food", p["sms:2"]!!.categoryId)
        assertEquals(CategorySource.PAYEE_RULE, p["sms:2"]!!.categorySource)
        assertNull(p["sms:3"]!!.categoryId)
    }

    @Test fun necessitiesAreNeverAskedAbout() {
        val p = Ledger.build(
            listOf(
                SmsSpend(1, at(9), 1200.0, "AIRTEL", null),   // bills: a Need
                SmsSpend(2, at(10), 400.0, "SWIGGY", null),   // food: a Want
                SmsSpend(3, at(11), 90.0, null, null),        // uncategorised: asked
                SmsSpend(4, at(12), 300.0, "ZARA", null),     // rated already
                SmsSpend(5, at(13), -200.0, "SWIGGY", null),  // refund
            ),
            emptyList(),
            assignments = mapOf("sms:4" to Assignment("sms:4", "shopping", false, null)),
            payeeRules = mapOf("AIRTEL" to "bills", "SWIGGY" to "food"),
            categories = cats,
        ).associateBy { it.id }
        assertEquals(true, p["sms:1"]!!.isNeed)
        assertEquals(listOf("sms:2", "sms:3"), p.values.filter { it.toRate }.map { it.id }.sorted())
    }

    @Test fun billPayeesAreBillsAndNeverAskedAbout() {
        val p = Ledger.build(
            listOf(SmsSpend(1, at(1), 18000.0, "Landlord R", null), SmsSpend(2, at(2), 300.0, "ZARA", null)),
            emptyList(), emptyMap(), emptyMap(), cats,
            billKeys = setOf(Ledger.payeeKey("LANDLORD R")!!),
        ).associateBy { it.id }
        assertEquals(true, p["sms:1"]!!.isBill)
        assertEquals(true, p["sms:1"]!!.isNeed)
        assertEquals(false, p["sms:1"]!!.toRate)
        assertEquals(false, p["sms:2"]!!.isBill)
        assertEquals(true, p["sms:2"]!!.toRate)
    }

    @Test fun categoryReportSplitsNeedsWantsAndRegrets() {
        val payments = Ledger.build(
            listOf(
                SmsSpend(1, at(9), 1000.0, "BIGBASKET", null),
                SmsSpend(2, at(10, 22), 400.0, "SWIGGY", null),
                SmsSpend(3, at(10, 23), 200.0, "UNKNOWN SHOP", null),
            ),
            listOf(CashExpense(1, at(10, 9), 50.0, "Auto", null)),
            mapOf("sms:2" to Assignment("sms:2", null, false, null), "cash:1" to Assignment("cash:1", "transport", null, null)),
            mapOf("BIGBASKET" to "groceries", "SWIGGY" to "food"),
            cats,
        )
        val period = Insights.periodContaining(today, 1)
        val r = CategoryInsights.report(payments, cats, period, period.previous(1), today, zone)
        assertEquals(1050.0, r.needs, 0.01)
        assertEquals(400.0, r.wants, 0.01)
        assertEquals(200.0, r.uncategorized, 0.01)
        assertEquals(400.0, r.regretted, 0.01)
        assertEquals(1, r.toSortToday)
        assertEquals("groceries", r.stats.first().category!!.id)
    }

    @Test fun streaks() {
        val reviewed = setOf(today.minusDays(1), today.minusDays(2), today.minusDays(4))
        // Budget 31,000 in a 31-day month = 1,000/day. Days 7..9 under, day 6 over.
        val payments = Ledger.build(
            listOf(SmsSpend(1, at(6), 5000.0, "X", null), SmsSpend(2, at(8), 900.0, "X", null)),
            emptyList(), emptyMap(), emptyMap(), cats,
        )
        val s = CategoryInsights.streaks(reviewed, payments, BudgetSettings(monthlyBudget = 31_000.0), today, zone)
        assertEquals(2, s.reviewDays)
        assertEquals(false, s.reviewedToday)
        assertEquals(3, s.underLimitDays)
    }
}
