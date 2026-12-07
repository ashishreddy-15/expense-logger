package dev.expenselogger.probe.ui

import dev.expenselogger.probe.data.LedgerRepository
import org.junit.Assert.assertEquals
import org.junit.Test

/** The sample's savings messages parse as investments, so screenshots show the Invested tile and sheet. */
class SampleInvestmentsTest {
    @Test fun sampleHasThreeInvestmentsAndOneWithdrawal() {
        val inv = LedgerRepository.investments(SampleData.state().rows)
        assertEquals(10_000.0, inv.filter { it.outflow }.sumOf { it.amount }, 0.01)
        assertEquals(4_000.0, inv.filter { !it.outflow }.sumOf { it.amount }, 0.01)
    }
}
