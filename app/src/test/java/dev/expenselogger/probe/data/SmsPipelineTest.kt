package dev.expenselogger.probe.data

import dev.expenselogger.probe.parser.Fingerprint
import dev.expenselogger.probe.parser.IgnoreReason
import dev.expenselogger.probe.parser.MarkReason
import dev.expenselogger.probe.parser.ParseResult
import dev.expenselogger.probe.parser.ParserConfig
import dev.expenselogger.probe.parser.TxnKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Not spending" marks, ignored message shapes and duplicate detection. Messages are synthetic. */
class SmsPipelineTest {
    private val t0 = 1_764_000_000_000L
    private fun sms(id: Long, body: String, minutes: Int = 0, from: String = "JD-HDFCBK-S") = RawSms(id, from, body, t0 + minutes * 60_000L, -1)
    private fun inputs(marks: Map<Long, MarkReason> = emptyMap(), fps: Set<String> = emptySet()) =
        SmsPipeline.Inputs(ParserConfig(), emptySet(), emptySet(), emptySet(), emptySet(), marks, fps)
    private fun run(raw: List<RawSms>, input: SmsPipeline.Inputs = inputs()) =
        SmsPipeline.process(raw, input).associate { it.sms.id to it.result }
    private fun reason(r: ParseResult?) = (r as? ParseResult.Ignored)?.reason

    private val spend = "Sent Rs.250.00\nFrom HDFC Bank A/C *1234\nTo SHARMA TEA STALL\nOn 01/12/26\nRef 634512987654"

    @Test fun fingerprintIgnoresNumbersAndDates() {
        val dec = "AutoPay Alert!\nYour HDFC Bank Credit Card 1111 bill\nTotal Amt: Rs.3044\nwill be deducted from your A/C 2222 on 05/DEC/2026. Ignore if paid"
        val jan = "AutoPay Alert! Your HDFC Bank Credit Card 1111 bill Total Amt: Rs.2810 will be deducted from your A/C 2222 on 05/JAN/2027. Ignore if paid"
        assertEquals(Fingerprint.of("HDFCBK", dec), Fingerprint.of("HDFCBK", jan))
        assertNotEquals(Fingerprint.of("HDFCBK", dec), Fingerprint.of("ICICIT", dec))
    }

    @Test fun markedNotPaymentIsIgnored() {
        val r = run(listOf(sms(1, spend)), inputs(marks = mapOf(1L to MarkReason.NOT_PAYMENT)))
        assertEquals(IgnoreReason.YOU_MARKED_NOT_PAYMENT, reason(r[1]))
    }

    @Test fun messagesLikeAnIgnoredOneAreIgnored() {
        val other = spend.replace("250.00", "90.00").replace("634512987654", "634500000001").replace("01/12/26", "02/12/26")
        val r = run(listOf(sms(1, spend), sms(2, other, minutes = 60 * 24)), inputs(fps = setOf(Fingerprint.of("HDFCBK", spend))))
        assertEquals(IgnoreReason.LIKE_ONE_YOU_IGNORED, reason(r[1]))
        assertEquals(IgnoreReason.LIKE_ONE_YOU_IGNORED, reason(r[2]))
    }

    @Test fun sameReferenceAndAmountIsADuplicate() {
        val app = "Paid Rs 250.00 to SHARMA TEA STALL from A/c XX1234. UPI Ref 634512987654"
        val r = run(listOf(sms(1, spend), sms(2, app, minutes = 1, from = "AX-PAYTMB-S")), inputs().copy(
            config = ParserConfig(bankHeaders = setOf("HDFCBK", "PAYTMB")),
        ))
        assertTrue(r[1] is ParseResult.Transaction)
        assertEquals(IgnoreReason.DUPLICATE, reason(r[2]))
    }

    @Test fun sameTextRedeliveredIsADuplicateButNotHoursLater() {
        val card = "Rs 20.00 spent on HDFC Bank Card 9876 at CHAI POINT on 01-12-26."
        val r = run(listOf(sms(1, card), sms(2, card, minutes = 1), sms(3, card, minutes = 240)))
        assertTrue(r[1] is ParseResult.Transaction)
        assertEquals(IgnoreReason.DUPLICATE, reason(r[2]))
        assertTrue("Same chai, hours later, is a new payment", r[3] is ParseResult.Transaction)
    }

    @Test fun equalAmountsWithDifferentReferencesBothCount() {
        val second = spend.replace("634512987654", "634512987655")
        val r = run(listOf(sms(1, spend), sms(2, second, minutes = 1)))
        assertTrue(r[1] is ParseResult.Transaction)
        assertTrue(r[2] is ParseResult.Transaction)
    }

    @Test fun countItOverridesDuplicateAndPattern() {
        val card = "Rs 20.00 spent on HDFC Bank Card 9876 at CHAI POINT on 01-12-26."
        val r = run(
            listOf(sms(1, card), sms(2, card, minutes = 1)),
            inputs(marks = mapOf(1L to MarkReason.KEEP, 2L to MarkReason.KEEP), fps = setOf(Fingerprint.of("HDFCBK", card))),
        )
        assertTrue(r[1] is ParseResult.Transaction)
        assertTrue(r[2] is ParseResult.Transaction)
    }

    @Test fun markedSavingBecomesInvestmentAndCanBeUndone() {
        val saved = SmsPipeline.process(listOf(sms(1, spend)), inputs().copy(savingIds = setOf(1L)))[0].result as ParseResult.Transaction
        assertEquals(TxnKind.INVESTMENT, saved.kind)
        assertTrue(saved.outflow)
        val back = SmsPipeline.process(listOf(sms(1, spend)), inputs().copy(savingIds = setOf(1L), notSavingIds = setOf(1L)))[0].result as ParseResult.Transaction
        assertEquals(TxnKind.DEBIT, back.kind)
    }

    @Test fun notSavingTurnsAnAutoDetectedInvestmentBackIntoSpending() {
        val debit = SmsPipeline.process(listOf(sms(1, spend)), inputs())[0].result as ParseResult.Transaction
        val auto = debit.copy(kind = TxnKind.INVESTMENT)
        val out = SmsPipeline.applySaving(1, auto, emptySet(), setOf(1L)) as ParseResult.Transaction
        assertEquals(TxnKind.DEBIT, out.kind)
        val inflow = SmsPipeline.applySaving(1, auto.copy(outflow = false), emptySet(), setOf(1L)) as ParseResult.Transaction
        assertEquals(TxnKind.CREDIT, inflow.kind)
        assertEquals(TxnKind.INVESTMENT, (SmsPipeline.applySaving(2, auto, emptySet(), setOf(1L)) as ParseResult.Transaction).kind)
    }
}
