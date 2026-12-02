package dev.expenselogger.probe.insights

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class InsightsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(y: Int, m: Int, d: Int, h: Int = 12) =
        LocalDateTime.of(y, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()

    // "Now" = Thursday 10 Dec 2026, 20:00.
    private val now = at(2026, 12, 10, 20)

    @Test fun periodRespectsStartDay() {
        val p = Insights.periodContaining(LocalDate.of(2026, 12, 3), 5)
        assertEquals(LocalDate.of(2026, 11, 5), p.start)
        assertEquals(LocalDate.of(2026, 12, 5), p.endExclusive)
        assertEquals(LocalDate.of(2026, 12, 1), Insights.periodContaining(LocalDate.of(2026, 12, 31), 1).start)
    }

    @Test fun dailyAllowanceAndLeftToday() {
        // Budget 31,000 for December (31 days). Spent 9,000 on days 1..9 and 500 today (day 10).
        val events = (1..9).map { SpendEvent(at(2026, 12, it), 1000.0, "SHOP") } +
            SpendEvent(at(2026, 12, 10, 13), 500.0, "CAFE")
        val r = Insights.report(events, BudgetSettings(monthlyBudget = 31_000.0), now, zone)
        assertEquals(9_500.0, r.spentPeriod, 0.01)
        // (31,000 - 9,000) / 22 days left including today = 1,000
        assertEquals(1_000.0, r.dailyAllowance!!, 0.01)
        assertEquals(500.0, r.leftToday!!, 0.01)
        // (31,000 - 9,500) / 21 days after today
        assertEquals(21_500.0 / 21, r.tomorrowAllowance!!, 0.01)
        // Even pace by end of day 10 = 10,000; spent 9,500 -> on track.
        assertEquals(PaceStatus.ON_TRACK, r.pace!!.status)
        assertEquals(9_500.0 / 10 * 31, r.projected!!, 0.01)
    }

    @Test fun overPace() {
        val events = listOf(SpendEvent(at(2026, 12, 2), 20_000.0, "PHONE STORE"))
        val r = Insights.report(events, BudgetSettings(monthlyBudget = 31_000.0), now, zone)
        assertEquals(PaceStatus.OVER, r.pace!!.status)
        assertEquals(10_000.0, r.pace!!.aheadBy, 0.01)
    }

    @Test fun refundsReduceSpend() {
        val events = listOf(
            SpendEvent(at(2026, 12, 3), 1_000.0, "ZOMATO"),
            SpendEvent(at(2026, 12, 4), -400.0, "ZOMATO"),
        )
        val r = Insights.report(events, BudgetSettings(), now, zone)
        assertEquals(600.0, r.spentPeriod, 0.01)
        assertNull(r.dailyAllowance)
    }

    @Test fun smallSpendsAndPayees() {
        val events = List(10) { SpendEvent(at(2026, 12, 1 + it % 9, 9), 50.0, "chai point") } +
            SpendEvent(at(2026, 12, 5), 2_000.0, "AMAZON")
        val r = Insights.report(events, BudgetSettings(), now, zone)
        assertEquals(10, r.small.count)
        assertEquals(500.0, r.small.total, 0.01)
        assertEquals(500.0 / 10 * 365, r.small.perYear, 0.01)
        assertEquals("AMAZON", r.topPayees[0].name)
        assertEquals(PayeeStat("CHAI POINT", 500.0, 10), r.topPayees[1])
    }

    @Test fun timePattern() {
        val events = listOf(
            SpendEvent(at(2026, 12, 5, 23), 300.0, "SWIGGY"), // Saturday, late night
            SpendEvent(at(2026, 12, 8, 10), 100.0, "TEA"), // Tuesday morning
        )
        val r = Insights.report(events, BudgetSettings(), now, zone)
        assertEquals(0.75, r.time.lateNightShare, 0.001)
        assertEquals(0.75, r.time.weekendShare, 0.001)
        assertEquals(DayOfWeek.SATURDAY, r.time.peakDay)
        assertEquals(7, r.time.peakBlock) // 21:00-24:00
    }

    @Test fun usualWeekIsMedianOfPastWeeks() {
        // Mon-Thu of each of the previous 4 weeks: 100, 200, 300, 1000 -> median 250.
        val mondays = (1..4).map { LocalDate.of(2026, 12, 7).minusWeeks(it.toLong()) }
        val amounts = listOf(100.0, 200.0, 300.0, 1000.0)
        val events = mondays.zip(amounts).map { (m, a) -> SpendEvent(at(m.year, m.monthValue, m.dayOfMonth), a, "X") } +
            SpendEvent(at(2026, 12, 9), 600.0, "X")
        val r = Insights.report(events, BudgetSettings(), now, zone)
        assertEquals(600.0, r.weekToDate, 0.01)
        assertEquals(250.0, r.usualWeekToDate!!, 0.01)
    }

    @Test fun hoursOfWork() {
        val r = Insights.report(
            listOf(SpendEvent(at(2026, 12, 3), 8_800.0, "X")),
            BudgetSettings(monthlyIncome = 88_000.0, hoursPerMonth = 176.0),
            now, zone,
        )
        assertEquals(500.0, r.hourlyRate!!, 0.01)
        assertEquals(17.6, r.hoursOfWork!!, 0.01)
    }
}
