package dev.expenselogger.probe.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import dev.expenselogger.probe.insights.CategoryInsights
import dev.expenselogger.probe.insights.CategoryReport
import dev.expenselogger.probe.insights.Commitment
import dev.expenselogger.probe.insights.CommitmentKind
import dev.expenselogger.probe.insights.Insights
import dev.expenselogger.probe.insights.Report
import dev.expenselogger.probe.insights.Streaks
import dev.expenselogger.probe.insights.Recurring
import dev.expenselogger.probe.insights.SavingEvent
import dev.expenselogger.probe.insights.Suggestion
import dev.expenselogger.probe.ledger.Category
import dev.expenselogger.probe.ledger.Investment
import dev.expenselogger.probe.ledger.Ledger
import dev.expenselogger.probe.ledger.Payment
import dev.expenselogger.probe.ledger.SmsSpend
import dev.expenselogger.probe.parser.ParseResult
import dev.expenselogger.probe.parser.TxnKind
import java.time.Instant
import java.time.ZoneId

/** Everything the screens and reminders need, computed in one place so they always agree. */
data class Snapshot(
    /** All parsed SMS rows (SIM filter applied), newest first. */
    val rows: List<SmsRow>,
    val payments: List<Payment>,
    val categories: List<Category>,
    val report: Report,
    val categoryReport: CategoryReport,
    val streaks: Streaks,
    val commitments: List<Commitment> = emptyList(),
    /** "Looks like a monthly bill / SIP" suggestions. */
    val suggestions: List<Suggestion> = emptyList(),
    /** Saved payee -> category rules ("Use for all <payee> payments"). */
    val payeeRules: Map<String, String> = emptyMap(),
)

object LedgerRepository {

    fun smsSpends(rows: List<SmsRow>): List<SmsSpend> = rows.mapNotNull { r ->
        val t = r.result as? ParseResult.Transaction ?: return@mapNotNull null
        when (t.kind) {
            TxnKind.DEBIT -> SmsSpend(r.sms.id, r.sms.timeMillis, t.amount, t.counterparty, t.account)
            TxnKind.REFUND -> SmsSpend(r.sms.id, r.sms.timeMillis, -t.amount, t.counterparty, t.account)
            else -> null
        }
    }

    /** Investments (SIP, MF, PPF...) and withdrawals from them, newest first. */
    fun investments(rows: List<SmsRow>): List<Investment> = rows.mapNotNull { r ->
        val t = r.result as? ParseResult.Transaction ?: return@mapNotNull null
        if (t.kind != TxnKind.INVESTMENT) null
        else Investment(r.sms.id, r.sms.timeMillis, t.amount, t.counterparty ?: savingsLabel(r.sms.body), t.account, t.outflow)
    }

    private val savingsWords = listOf(
        Regex("""\bPPF\b""", RegexOption.IGNORE_CASE) to "PPF",
        Regex("""\bNPS\b""", RegexOption.IGNORE_CASE) to "NPS",
        Regex("""\bsukanya\b|\bSSY\b""", RegexOption.IGNORE_CASE) to "Sukanya Samriddhi",
        Regex("""\bRD\b|recurring deposit""", RegexOption.IGNORE_CASE) to "Recurring deposit",
        Regex("""\bFD\b|fixed deposit|term deposit""", RegexOption.IGNORE_CASE) to "Fixed deposit",
        Regex("""\bSIP\b""", RegexOption.IGNORE_CASE) to "SIP",
        Regex("""mutual fund|\bMF\b""", RegexOption.IGNORE_CASE) to "Mutual fund",
    )

    /** When the bank names no payee ("for PPF A/c XX4321"), say what kind of saving it was. */
    fun savingsLabel(body: String): String? = savingsWords.firstOrNull { it.first.containsMatchIn(body) }?.second

    /** Build from an already-read inbox (the ViewModel caches it). */
    fun build(context: Context, raw: List<RawSms>, nowMillis: Long = System.currentTimeMillis()): Snapshot {
        val prefs = Prefs(context)
        val store = LedgerStore.get(context)
        val active = SimRepo.activeSims(context).map { it.subId }.toSet()
        val rows = SmsPipeline.process(raw, SmsPipeline.inputs(prefs, active, store))
        val categories = store.categories()
        val commitments = store.commitments()
        val billKeys = commitments.filter { it.kind == CommitmentKind.BILL }.map { it.payeeKey }.toSet()
        val payeeRules = store.payeeRules()
        val payments = Ledger.build(smsSpends(rows), store.cash(), store.assignments(), payeeRules, categories, billKeys)
        val zone = ZoneId.systemDefault()
        val settings = prefs.budget
        val report = Insights.report(Ledger.spendEvents(payments), settings, nowMillis, zone, commitments)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val catReport = CategoryInsights.report(
            payments, categories, report.period, report.period.previous(settings.periodStartDay), today, zone,
        )
        val streaks = CategoryInsights.streaks(store.reviewedDays(), payments, settings, today, zone, commitments)
        val savings = investments(rows).map { SavingEvent(it.timeMillis, if (it.outflow) it.amount else -it.amount, it.payee) }
        val suggestions = Recurring.suggestions(
            Ledger.spendEvents(payments), savings, commitments, prefs.dismissedSuggestions, settings, today, zone,
        )
        return Snapshot(rows, payments, categories, report, catReport, streaks, commitments, suggestions, payeeRules)
    }

    /** For background work (reminders): reads the inbox itself. */
    fun load(context: Context, days: Int = 70, nowMillis: Long = System.currentTimeMillis()): Snapshot {
        val canRead = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
        val raw = if (canRead) SmsRepo.readInbox(context, nowMillis - days * 86_400_000L) else emptyList()
        return build(context, raw, nowMillis)
    }
}
