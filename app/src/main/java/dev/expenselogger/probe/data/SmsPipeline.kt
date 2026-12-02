package dev.expenselogger.probe.data

import dev.expenselogger.probe.insights.SpendEvent
import dev.expenselogger.probe.parser.Analysis
import dev.expenselogger.probe.parser.ParseResult
import dev.expenselogger.probe.parser.ParserConfig
import dev.expenselogger.probe.parser.SeenTxn
import dev.expenselogger.probe.parser.SenderInfo
import dev.expenselogger.probe.parser.Senders
import dev.expenselogger.probe.parser.TransactionParser
import dev.expenselogger.probe.parser.TxnKind

data class SmsRow(
    val sms: RawSms,
    val simBucket: Int,
    val sender: SenderInfo,
    val result: ParseResult,
)

/** Inbox -> classified rows. Shared by the screens and the real-time nudge. */
object SmsPipeline {

    data class Inputs(
        val config: ParserConfig,
        val activeSims: Set<Int>,
        val selectedSims: Set<Int>,
        val ownTransferIds: Set<Long>,
        val notOwnTransferIds: Set<Long>,
    )

    fun inputs(prefs: Prefs, activeSims: Set<Int>) = Inputs(
        config = ParserConfig(prefs.bankHeaders, prefs.myAccounts, prefs.selfPayees),
        activeSims = activeSims,
        selectedSims = prefs.selectedSims,
        ownTransferIds = prefs.ownTransferIds,
        notOwnTransferIds = prefs.notOwnTransferIds,
    )

    fun bucketOf(subId: Int, activeSims: Set<Int>) = if (subId in activeSims) subId else SimRepo.UNKNOWN_SIM

    fun process(raw: List<RawSms>, input: Inputs): List<SmsRow> {
        val parsed = raw.map { sms ->
            SmsRow(
                sms,
                bucketOf(sms.subId, input.activeSims),
                Senders.classify(sms.address),
                TransactionParser.parseSms(sms.address, sms.body, input.config),
            )
        }
        // Pair across ALL SIMs: the credit side often arrives on the other SIM.
        val paired = Analysis.pairedSelfTransfers(
            parsed.mapNotNull { r -> (r.result as? ParseResult.Transaction)?.let { SeenTxn(r.sms.id, r.sms.timeMillis, "sms", it) } },
            input.config.myAccounts,
        )
        return parsed
            .map { r -> r.copy(result = applyOwnTransfer(r.sms.id, r.result, paired, input.ownTransferIds, input.notOwnTransferIds)) }
            .filter { input.selectedSims.isEmpty() || it.simBucket in input.selectedSims }
    }

    private fun applyOwnTransfer(
        id: Long,
        r: ParseResult,
        paired: Set<Long>,
        own: Set<Long>,
        notOwn: Set<Long>,
    ): ParseResult {
        val t = r as? ParseResult.Transaction ?: return r
        if (t.kind !in setOf(TxnKind.DEBIT, TxnKind.CREDIT, TxnKind.SELF_TRANSFER)) return r
        val kind = when {
            id in notOwn -> if (t.outflow) TxnKind.DEBIT else TxnKind.CREDIT
            id in own || id in paired -> TxnKind.SELF_TRANSFER
            else -> t.kind
        }
        return t.copy(kind = kind)
    }

    /** Spending as the insights see it: debits add, refunds subtract; everything else is not spending. */
    fun spendEvents(rows: List<SmsRow>): List<SpendEvent> = rows.mapNotNull { r ->
        val t = r.result as? ParseResult.Transaction ?: return@mapNotNull null
        when (t.kind) {
            TxnKind.DEBIT -> SpendEvent(r.sms.timeMillis, t.amount, t.counterparty)
            TxnKind.REFUND -> SpendEvent(r.sms.timeMillis, -t.amount, t.counterparty)
            else -> null
        }
    }
}
