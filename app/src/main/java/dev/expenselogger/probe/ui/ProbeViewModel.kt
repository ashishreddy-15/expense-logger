package dev.expenselogger.probe.ui

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.expenselogger.probe.data.CsvExport
import dev.expenselogger.probe.data.LoggedNotification
import dev.expenselogger.probe.data.MoneyNotificationListener
import dev.expenselogger.probe.data.NotificationStore
import dev.expenselogger.probe.data.Prefs
import dev.expenselogger.probe.data.RawSms
import dev.expenselogger.probe.data.Sim
import dev.expenselogger.probe.data.SimRepo
import dev.expenselogger.probe.data.SmsRepo
import dev.expenselogger.probe.parser.Analysis
import dev.expenselogger.probe.parser.BalanceGap
import dev.expenselogger.probe.parser.HeaderCategory
import dev.expenselogger.probe.parser.IgnoreReason
import dev.expenselogger.probe.parser.ParseResult
import dev.expenselogger.probe.parser.ParserConfig
import dev.expenselogger.probe.parser.SeenTxn
import dev.expenselogger.probe.parser.SenderInfo
import dev.expenselogger.probe.parser.SenderKind
import dev.expenselogger.probe.parser.Senders
import dev.expenselogger.probe.parser.TransactionParser
import dev.expenselogger.probe.parser.TxnKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SmsRow(
    val sms: RawSms,
    val simBucket: Int,
    val sender: SenderInfo,
    val result: ParseResult,
)

data class SenderStat(
    val header: String,
    val category: HeaderCategory,
    val total: Int,
    val transactionLike: Int,
    val inBankList: Boolean,
)

data class Totals(
    val spent: Double = 0.0,
    val received: Double = 0.0,
    val refunds: Double = 0.0,
    /** Card-bill payments and self transfers: shown but not counted as spending. */
    val excluded: Double = 0.0,
    val count: Int = 0,
)

data class NotifRow(
    val n: LoggedNotification,
    val result: ParseResult,
    val notificationOnly: Boolean,
)

data class UiState(
    val hasSms: Boolean = false,
    val hasPhone: Boolean = false,
    val listenerEnabled: Boolean = false,
    val sims: List<Sim> = emptyList(),
    val selectedSims: Set<Int> = emptySet(),
    val myAccounts: String = "",
    val selfPayees: String = "",
    val scanDays: Int = 90,
    val scanning: Boolean = false,
    val scannedCount: Int = 0,
    val rows: List<SmsRow> = emptyList(),
    val reasons: Map<IgnoreReason, Int> = emptyMap(),
    val totals: Totals = Totals(),
    val gaps: List<BalanceGap> = emptyList(),
    val senders: List<SenderStat> = emptyList(),
    val notifs: List<NotifRow> = emptyList(),
    val message: String? = null,
)

class ProbeViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val store = NotificationStore.get(app)
    private var rawCache: List<RawSms> = emptyList()

    private val _state = MutableStateFlow(
        UiState(
            selectedSims = prefs.selectedSims,
            myAccounts = prefs.myAccounts.sorted().joinToString(", "),
            selfPayees = prefs.selfPayees.sorted().joinToString(", "),
            scanDays = prefs.scanDays,
        ),
    )
    val state: StateFlow<UiState> = _state

    private val config get() = ParserConfig(prefs.bankHeaders, prefs.myAccounts, prefs.selfPayees)

    /** Re-check permissions and SIMs; call on every resume (the user may have changed settings). */
    fun refreshEnvironment() {
        val ctx = getApplication<Application>()
        val hasSms = granted(Manifest.permission.READ_SMS)
        val hasPhone = granted(Manifest.permission.READ_PHONE_STATE)
        val enabled = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners")
            ?.split(':')
            ?.mapNotNull { ComponentName.unflattenFromString(it) }
            ?.any { it.packageName == ctx.packageName && it.className == MoneyNotificationListener::class.java.name } == true
        _state.update {
            it.copy(
                hasSms = hasSms,
                hasPhone = hasPhone,
                listenerEnabled = enabled,
                sims = if (hasPhone) SimRepo.activeSims(ctx) else emptyList(),
            )
        }
        loadNotifications()
    }

    private fun granted(p: String) =
        ContextCompat.checkSelfPermission(getApplication(), p) == PackageManager.PERMISSION_GRANTED

    fun toggleSim(bucket: Int) {
        val now = _state.value.selectedSims.toMutableSet().apply { if (!add(bucket)) remove(bucket) }
        prefs.selectedSims = now
        _state.update { it.copy(selectedSims = now) }
        reparse()
    }

    fun setAccounts(text: String) {
        val set = text.split(',', ' ', ';').map { it.filter(Char::isDigit) }.filter { it.length in 3..6 }.toSet()
        prefs.myAccounts = set
        _state.update { it.copy(myAccounts = set.sorted().joinToString(", ")) }
        reparse()
        loadNotifications()
    }

    fun setSelfPayees(text: String) {
        prefs.selfPayees = text.split(',').map(TransactionParser::normalizePayee).filter { it.isNotEmpty() }.toSet()
        payeesChanged()
    }

    /** "This is money moving between my own accounts": remember the message and its payee. */
    fun markOwnTransfer(row: SmsRow) {
        val t = row.result as? ParseResult.Transaction ?: return
        prefs.ownTransferIds += row.sms.id
        prefs.notOwnTransferIds -= row.sms.id
        t.counterparty?.let { prefs.selfPayees += TransactionParser.normalizePayee(it) }
        payeesChanged()
    }

    /** Undo: this message (and its payee) is not an own transfer. */
    fun unmarkOwnTransfer(row: SmsRow) {
        val t = row.result as? ParseResult.Transaction ?: return
        prefs.ownTransferIds -= row.sms.id
        prefs.notOwnTransferIds += row.sms.id
        t.counterparty?.let { prefs.selfPayees -= TransactionParser.normalizePayee(it) }
        payeesChanged()
    }

    private fun payeesChanged() {
        _state.update { it.copy(selfPayees = prefs.selfPayees.sorted().joinToString(", ")) }
        reparse()
        loadNotifications()
    }

    fun setDays(days: Int) {
        prefs.scanDays = days
        _state.update { it.copy(scanDays = days) }
    }

    fun toggleHeader(header: String) {
        val now = prefs.bankHeaders.toMutableSet().apply { if (!add(header)) remove(header) }
        prefs.bankHeaders = now
        reparse()
        loadNotifications()
    }

    fun scan() {
        if (!_state.value.hasSms) return
        _state.update { it.copy(scanning = true, message = null) }
        viewModelScope.launch {
            val since = System.currentTimeMillis() - prefs.scanDays * 86_400_000L
            rawCache = withContext(Dispatchers.IO) { SmsRepo.readInbox(getApplication(), since) }
            reparse()
            loadNotifications()
        }
    }

    /** Re-run the pipeline over the cached inbox (cheap; used after any setting changes). */
    private fun reparse() {
        val active = _state.value.sims.map { it.subId }.toSet()
        val selected = prefs.selectedSims
        val cfg = config
        val own = prefs.ownTransferIds
        val notOwn = prefs.notOwnTransferIds
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                val parsed = rawCache.map { sms ->
                    val bucket = if (sms.subId in active) sms.subId else SimRepo.UNKNOWN_SIM
                    SmsRow(sms, bucket, Senders.classify(sms.address), TransactionParser.parseSms(sms.address, sms.body, cfg))
                }
                // Pair across ALL SIMs: the credit side often arrives on the other SIM.
                val paired = Analysis.pairedSelfTransfers(
                    parsed.mapNotNull { r -> (r.result as? ParseResult.Transaction)?.let { SeenTxn(r.sms.id, r.sms.timeMillis, "sms", it) } },
                    cfg.myAccounts,
                )
                val rows = parsed.map { r -> r.copy(result = applyOwnTransfer(r.sms.id, r.result, paired, own, notOwn)) }
                    .filter { selected.isEmpty() || it.simBucket in selected }

                val reasons = rows.mapNotNull { (it.result as? ParseResult.Ignored)?.reason }
                    .groupingBy { it }.eachCount()

                val txns = rows.mapNotNull { r -> (r.result as? ParseResult.Transaction)?.let { SeenTxn(r.sms.id, r.sms.timeMillis, "sms", it) } }
                val totals = txns.fold(Totals()) { acc, s ->
                    val t = s.txn
                    when (t.kind) {
                        TxnKind.DEBIT -> acc.copy(spent = acc.spent + t.amount, count = acc.count + 1)
                        TxnKind.CREDIT -> acc.copy(received = acc.received + t.amount, count = acc.count + 1)
                        TxnKind.REFUND -> acc.copy(refunds = acc.refunds + t.amount, count = acc.count + 1)
                        TxnKind.CARD_BILL_PAYMENT, TxnKind.SELF_TRANSFER ->
                            acc.copy(excluded = acc.excluded + t.amount, count = acc.count + 1)
                    }
                }

                val senders = rows.filter { it.sender.kind == SenderKind.BUSINESS }
                    .groupBy { it.sender.header }
                    .map { (header, list) ->
                        SenderStat(
                            header = header,
                            category = list.groupingBy { it.sender.category }.eachCount().maxBy { it.value }.key,
                            total = list.size,
                            transactionLike = list.count { TransactionParser.parseContent(it.sms.body) is ParseResult.Transaction },
                            inBankList = header in cfg.bankHeaders,
                        )
                    }
                    .sortedWith(compareByDescending<SenderStat> { it.transactionLike }.thenByDescending { it.total })

                ScanResult(rows, reasons, totals, Analysis.balanceGaps(txns), senders)
            }
            _state.update {
                it.copy(
                    scanning = false,
                    scannedCount = result.rows.size,
                    rows = result.rows,
                    reasons = result.reasons,
                    totals = result.totals,
                    gaps = result.gaps,
                    senders = result.senders,
                )
            }
        }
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

    private data class ScanResult(
        val rows: List<SmsRow>,
        val reasons: Map<IgnoreReason, Int>,
        val totals: Totals,
        val gaps: List<BalanceGap>,
        val senders: List<SenderStat>,
    )

    fun loadNotifications() {
        val mine = prefs.myAccounts
        val payees = prefs.selfPayees
        viewModelScope.launch {
            val rows = withContext(Dispatchers.IO) {
                val logged = store.all()
                val parsed = logged.map { n ->
                    var r = TransactionParser.parseContent(n.title + "\n" + n.text, selfPayees = payees)
                    // UPI-app notifications often name no account; only reject when they name someone else's.
                    if (r is ParseResult.Transaction && mine.isNotEmpty() && r.account != null &&
                        mine.none { TransactionParser.matchesAccount(it, r.account!!) }
                    ) r = ParseResult.Ignored(IgnoreReason.NOT_MY_ACCOUNT)
                    n to r
                }
                val notifTxns = parsed.mapNotNull { (n, r) -> (r as? ParseResult.Transaction)?.let { SeenTxn(n.id, n.timeMillis, n.pkg, it) } }
                // Compare against ALL SMS (not only the selected SIMs) so a match on the other SIM still counts.
                val smsTxns = rawCache.mapNotNull { s ->
                    (TransactionParser.parseSms(s.address, s.body, config) as? ParseResult.Transaction)?.let { SeenTxn(s.id, s.timeMillis, "sms", it) }
                }
                val only = Analysis.notificationOnly(notifTxns, smsTxns)
                parsed.map { (n, r) -> NotifRow(n, r, n.id in only) }
            }
            _state.update { it.copy(notifs = rows) }
        }
    }

    fun clearNotifications() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.clear() }
            loadNotifications()
        }
    }

    fun export() {
        val s = _state.value
        viewModelScope.launch {
            val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
            val ok = withContext(Dispatchers.IO) {
                val smsRows = s.rows
                    .filter { it.sender.kind == SenderKind.BUSINESS && it.sender.category != HeaderCategory.PROMOTIONAL }
                    .map { r -> listOf(fmt(r.sms.timeMillis), simLabel(r.simBucket), r.sms.address.orEmpty()) + resultCols(r.result) + r.sms.body }
                val notifRows = s.notifs.map { r ->
                    listOf(fmt(r.n.timeMillis), "", r.n.pkg) + resultCols(r.result) + listOf(r.n.title + " | " + r.n.text, r.notificationOnly.toString())
                }
                val header = listOf("time", "sim", "sender", "result", "kind", "amount", "account", "counterparty", "balance", "reference", "text")
                CsvExport.write(getApplication(), "spend-probe-sms-$stamp.csv", header, smsRows) &&
                    CsvExport.write(getApplication(), "spend-probe-notifications-$stamp.csv", header + "notification_only", notifRows)
            }
            _state.update { it.copy(message = if (ok) "Saved 2 CSV files to Downloads" else "Export failed") }
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    fun simLabel(bucket: Int): String =
        _state.value.sims.firstOrNull { it.subId == bucket }?.label?.substringBefore(':') ?: "Old/unknown SIM"

    private fun resultCols(r: ParseResult): List<String> = when (r) {
        // 7 columns: result, kind, amount, account, counterparty, balance, reference
        is ParseResult.Ignored -> listOf("ignored", r.reason.name, "", "", "", "", "")
        is ParseResult.Transaction -> listOf(
            "transaction", r.kind.name, r.amount.toString(), r.account.orEmpty(), r.counterparty.orEmpty(),
            r.balance?.toString().orEmpty(), r.reference.orEmpty(),
        )
    }

    private fun fmt(t: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(t))
}
