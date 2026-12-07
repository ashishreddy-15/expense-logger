package dev.expenselogger.probe.data

import dev.expenselogger.probe.insights.SpendEvent
import dev.expenselogger.probe.parser.Analysis
import dev.expenselogger.probe.parser.Duplicates
import dev.expenselogger.probe.parser.Fingerprint
import dev.expenselogger.probe.parser.IgnoreReason
import dev.expenselogger.probe.parser.MarkReason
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
        /** What you said about single messages ("Not spending", or "Count it"). */
        val marks: Map<Long, MarkReason> = emptyMap(),
        /** [Fingerprint]s of messages you said to ignore "and messages like this". */
        val ignoredFingerprints: Set<String> = emptySet(),
        /** Messages you said are saving or investing, and ones you said are not. */
        val savingIds: Set<Long> = emptySet(),
        val notSavingIds: Set<Long> = emptySet(),
    )

    fun inputs(prefs: Prefs, activeSims: Set<Int>, store: LedgerStore? = null) = Inputs(
        config = ParserConfig(prefs.bankHeaders, prefs.myAccounts, prefs.selfPayees, prefs.savingPayees),
        activeSims = activeSims,
        selectedSims = prefs.selectedSims,
        ownTransferIds = prefs.ownTransferIds,
        notOwnTransferIds = prefs.notOwnTransferIds,
        savingIds = prefs.savingIds,
        notSavingIds = prefs.notSavingIds,
        marks = store?.marks().orEmpty(),
        ignoredFingerprints = store?.ignorePatterns()?.map { it.fingerprint }?.toSet().orEmpty(),
    )

    /** Your own say about a parsed transaction: marked, or like one you ignored. Null = leave it. */
    fun userVerdict(id: Long, header: String?, body: String, input: Inputs): IgnoreReason? = when (input.marks[id]) {
        MarkReason.NOT_PAYMENT -> IgnoreReason.YOU_MARKED_NOT_PAYMENT
        MarkReason.DUPLICATE -> IgnoreReason.DUPLICATE
        MarkReason.KEEP -> null
        null -> IgnoreReason.LIKE_ONE_YOU_IGNORED.takeIf {
            input.ignoredFingerprints.isNotEmpty() && Fingerprint.of(header, body) in input.ignoredFingerprints
        }
    }

    fun bucketOf(subId: Int, activeSims: Set<Int>) = if (subId in activeSims) subId else SimRepo.UNKNOWN_SIM

    fun process(raw: List<RawSms>, input: Inputs): List<SmsRow> {
        val firstPass = raw.map { sms ->
            val sender = Senders.classify(sms.address)
            val parsed = TransactionParser.parseSms(sms.address, sms.body, input.config)
            val verdict = if (parsed is ParseResult.Transaction) userVerdict(sms.id, sender.header, sms.body, input) else null
            SmsRow(sms, bucketOf(sms.subId, input.activeSims), sender, verdict?.let { ParseResult.Ignored(it) } ?: parsed)
        }
        // Repeats of the same payment, across all SIMs. "Count it" (KEEP) opts a message out.
        val dups = Duplicates.find(
            firstPass.mapNotNull { r ->
                val t = r.result as? ParseResult.Transaction ?: return@mapNotNull null
                if (input.marks[r.sms.id] == MarkReason.KEEP) null else Duplicates.Item(r.sms.id, r.sms.timeMillis, r.sms.body, t)
            },
        )
        val parsed = firstPass.map { r -> if (r.sms.id in dups) r.copy(result = ParseResult.Ignored(IgnoreReason.DUPLICATE)) else r }
        // Pair across ALL SIMs: the credit side often arrives on the other SIM.
        val paired = Analysis.pairedSelfTransfers(
            parsed.mapNotNull { r -> (r.result as? ParseResult.Transaction)?.let { SeenTxn(r.sms.id, r.sms.timeMillis, "sms", it) } },
            input.config.myAccounts,
        )
        return parsed
            .map { r -> r.copy(result = applyOwnTransfer(r.sms.id, r.result, paired, input.ownTransferIds, input.notOwnTransferIds)) }
            .map { r -> r.copy(result = applySaving(r.sms.id, r.result, input.savingIds, input.notSavingIds)) }
            .filter { input.selectedSims.isEmpty() || it.simBucket in input.selectedSims }
    }

    /** Your say on saving or investing: marked -> INVESTMENT; "not an investment" -> back to spending/income. */
    internal fun applySaving(id: Long, r: ParseResult, saving: Set<Long>, notSaving: Set<Long>): ParseResult {
        val t = r as? ParseResult.Transaction ?: return r
        if (t.kind !in setOf(TxnKind.DEBIT, TxnKind.CREDIT, TxnKind.INVESTMENT)) return r
        val kind = when {
            id in notSaving -> if (t.kind == TxnKind.INVESTMENT) (if (t.outflow) TxnKind.DEBIT else TxnKind.CREDIT) else t.kind
            id in saving -> TxnKind.INVESTMENT
            else -> t.kind
        }
        return t.copy(kind = kind)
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
