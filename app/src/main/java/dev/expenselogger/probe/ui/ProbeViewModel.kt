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
import dev.expenselogger.probe.data.SmsPipeline
import dev.expenselogger.probe.data.SmsRepo
import dev.expenselogger.probe.data.SmsRow
import dev.expenselogger.probe.insights.BudgetSettings
import dev.expenselogger.probe.insights.Commitment
import dev.expenselogger.probe.insights.CommitmentKind
import dev.expenselogger.probe.insights.Insights
import dev.expenselogger.probe.insights.Report
import dev.expenselogger.probe.insights.CategoryReport
import dev.expenselogger.probe.insights.Streaks
import dev.expenselogger.probe.data.LedgerRepository
import dev.expenselogger.probe.data.IgnorePattern
import dev.expenselogger.probe.data.LedgerStore
import dev.expenselogger.probe.data.ReminderSettings
import dev.expenselogger.probe.data.reminders.Reminders
import dev.expenselogger.probe.ledger.Category
import dev.expenselogger.probe.ledger.CategorySource
import dev.expenselogger.probe.ledger.Ledger
import dev.expenselogger.probe.ledger.Payment
import java.time.LocalDate
import dev.expenselogger.probe.parser.Analysis
import dev.expenselogger.probe.parser.BalanceGap
import dev.expenselogger.probe.parser.HeaderCategory
import dev.expenselogger.probe.parser.Fingerprint
import dev.expenselogger.probe.parser.IgnoreReason
import dev.expenselogger.probe.parser.MarkReason
import dev.expenselogger.probe.parser.NotSpendingReason
import dev.expenselogger.probe.parser.ParseResult
import dev.expenselogger.probe.parser.ParserConfig
import dev.expenselogger.probe.parser.SeenTxn
import dev.expenselogger.probe.parser.SenderKind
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
    /** Your names for accounts (last digits -> name). */
    val accountNames: Map<String, String> = emptyMap(),
    /** Accounts seen in SMS that you said aren't yours. */
    val dismissedAccounts: Set<String> = emptySet(),
    /** Linked numbers: other number (e.g. a debit card) -> its account. */
    val accountAliases: Map<String, String> = emptyMap(),
    /** Link suggestions you rejected ("number>account"). */
    val dismissedLinks: Set<String> = emptySet(),
    val selfPayees: String = "",
    /** Payees you said are saving or investing (normalised, sorted). */
    val savingPayees: List<String> = emptyList(),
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
    val budget: BudgetSettings = BudgetSettings(),
    val nudges: Boolean = false,
    val hasPostNotifications: Boolean = false,
    val hasReceiveSms: Boolean = false,
    /** Spending insights; null until the first scan finishes. */
    val report: Report? = null,
    val lastScanMillis: Long = 0,
    /** All payments (SMS + cash), newest first. */
    val payments: List<Payment> = emptyList(),
    /** All categories in display order, hidden ones included (filter with !hidden for pickers). */
    val categories: List<Category> = emptyList(),
    val categoryReport: CategoryReport? = null,
    val streaks: Streaks? = null,
    /** Monthly commitments (bills set aside from the budget). */
    val commitments: List<Commitment> = emptyList(),
    /** "Looks like a monthly bill / SIP" suggestions. */
    val suggestions: List<dev.expenselogger.probe.insights.Suggestion> = emptyList(),
    val reminders: ReminderSettings = ReminderSettings(),
    /** Message shapes you said to always ignore, newest first. */
    val ignorePatterns: List<IgnorePattern> = emptyList(),
    /** What you said about single messages (sms id -> mark). */
    val marks: Map<Long, MarkReason> = emptyMap(),
    /** Last "Not spending" action, while it can still be undone: what to say in the Undo bar. */
    val undoLabel: String? = null,
    /** Saved payee -> category rules ("Use for all <payee> payments"). */
    val payeeRules: Map<String, String> = emptyMap(),
    val onboarded: Boolean = true,
    val dismissedTips: Set<String> = emptySet(),
)

class ProbeViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val store = NotificationStore.get(app)
    private var rawCache: List<RawSms> = emptyList()

    private val _state = MutableStateFlow(
        UiState(
            selectedSims = prefs.selectedSims,
            myAccounts = prefs.myAccounts.sorted().joinToString(", "),
            accountNames = prefs.accountNames,
            dismissedAccounts = prefs.dismissedAccounts,
            accountAliases = prefs.accountAliases,
            dismissedLinks = prefs.dismissedLinks,
            selfPayees = prefs.selfPayees.sorted().joinToString(", "),
            savingPayees = prefs.savingPayees.sorted(),
            scanDays = prefs.scanDays,
            budget = prefs.budget,
            nudges = prefs.nudges,
            reminders = prefs.reminders,
            onboarded = prefs.onboarded,
            dismissedTips = prefs.dismissedTips,
        ),
    )
    val state: StateFlow<UiState> = _state

    private val config get() = ParserConfig(prefs.bankHeaders, prefs.myAccounts, prefs.selfPayees, prefs.savingPayees)

    fun setBudget(b: BudgetSettings) {
        prefs.budget = b
        _state.update { it.copy(budget = prefs.budget) }
        reparse()
    }

    fun completeOnboarding() {
        prefs.onboarded = true
        _state.update { it.copy(onboarded = true) }
    }

    fun dismissTip(id: String) {
        val next = prefs.dismissedTips + id
        prefs.dismissedTips = next
        _state.update { it.copy(dismissedTips = next) }
    }

    // ---------------------------------------------------------------- categories & review

    private val ledger = LedgerStore.get(app)

    /** Runs a store change off the main thread, then recomputes everything. */
    private fun mutate(block: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { block() }
            reparse()
        }
    }

    /**
     * Set (or clear, with null) a payment's category. With [rememberPayee], future and
     * not-yet-categorised payments to the same payee get this category automatically.
     */
    fun categorize(paymentId: String, categoryId: String?, rememberPayee: Boolean) {
        val payee = _state.value.payments.firstOrNull { it.id == paymentId }?.payee
        mutate {
            ledger.setCategory(paymentId, categoryId)
            if (rememberPayee) Ledger.payeeKey(payee)?.let { ledger.setPayeeRule(it, categoryId) }
        }
    }

    /**
     * Turns "Use for all <payee> payments" on or off for a payment that already has a category.
     * Turning it off removes the payee rule while keeping this payment's own category.
     */
    fun setPayeeRule(paymentId: String, on: Boolean) {
        val p = _state.value.payments.firstOrNull { it.id == paymentId } ?: return
        val key = Ledger.payeeKey(p.payee) ?: return
        val cat = p.categoryId ?: return
        mutate {
            if (on) {
                ledger.setPayeeRule(key, cat)
            } else {
                if (p.categorySource == CategorySource.PAYEE_RULE) ledger.setCategory(paymentId, cat)
                ledger.setPayeeRule(key, null)
            }
        }
    }

    /** Marks the payment's payee as a monthly bill (expected = this payment's amount), or removes the mark. */
    fun setMonthlyBill(paymentId: String, on: Boolean) {
        val p = _state.value.payments.firstOrNull { it.id == paymentId } ?: return
        val key = Ledger.payeeKey(p.payee) ?: return
        mutate {
            if (on) ledger.upsertCommitment(Commitment(key, p.payee.orEmpty(), p.amount, CommitmentKind.BILL))
            else ledger.removeCommitment(key)
        }
    }

    /** Changes what a bill sets aside each month. */
    fun setBillExpected(payeeKey: String, amount: Double) {
        val c = _state.value.commitments.firstOrNull { it.payeeKey == payeeKey } ?: return
        if (amount > 0) mutate { ledger.upsertCommitment(c.copy(expected = amount)) }
    }

    fun removeBill(payeeKey: String) = mutate { ledger.removeCommitment(payeeKey) }

    /** "Add" on a suggestion: it becomes a monthly bill or SIP at the suggested amount. */
    fun acceptSuggestion(s: dev.expenselogger.probe.insights.Suggestion) =
        mutate { ledger.upsertCommitment(Commitment(s.payeeKey, s.name, s.amount, s.kind)) }

    /** "Not a bill / Not a SIP": never suggest this payee again. */
    fun dismissSuggestion(payeeKey: String) = mutate { prefs.dismissedSuggestions = prefs.dismissedSuggestions + payeeKey }

    /** false = regret, true = no regret, null = clear. */
    fun setWorth(paymentId: String, worth: Boolean?) = mutate { ledger.setWorth(paymentId, worth) }

    fun setNote(paymentId: String, note: String?) = mutate { ledger.setNote(paymentId, note) }

    fun addCash(amount: Double, payee: String?, categoryId: String?, timeMillis: Long = System.currentTimeMillis()) = mutate {
        val id = ledger.addCash(timeMillis, amount, payee?.takeIf(String::isNotBlank), null)
        if (categoryId != null) ledger.setCategory(id, categoryId)
    }

    fun deleteCash(paymentId: String) = mutate { ledger.deleteCash(paymentId) }

    /** Marks a day as reviewed (counts toward the review streak). */
    fun markReviewed(day: LocalDate = LocalDate.now()) = mutate { ledger.markReviewed(day) }

    fun upsertCategory(c: Category) = mutate { ledger.upsertCategory(c) }

    // ---------------------------------------------------------------- "Not spending"

    private var undoAction: (() -> Unit)? = null

    private fun rowOf(paymentId: String): SmsRow? =
        paymentId.removePrefix("sms:").takeIf { paymentId.startsWith("sms:") }?.toLongOrNull()
            ?.let { rowCache[it] }

    /** Rows from the last full pipeline run (all dates), so older payments can be marked too. */
    private var rowCache: Map<Long, SmsRow> = emptyMap()

    /**
     * Take an SMS payment out of spending. [always]: for NOT_PAYMENT, also ignore messages
     * shaped like this one; for OWN_MONEY or SAVING, treat every payment to this payee as an own transfer or as saving.
     */
    fun notSpending(paymentId: String, reason: NotSpendingReason, always: Boolean) {
        val row = rowOf(paymentId) ?: return
        val id = row.sms.id
        when (reason) {
            NotSpendingReason.NOT_PAYMENT, NotSpendingReason.DUPLICATE -> {
                val before = _state.value.marks[id]
                val fp = Fingerprint.of(row.sender.header, row.sms.body)
                val addPattern = reason == NotSpendingReason.NOT_PAYMENT && always
                var added = false
                mutate {
                    ledger.setMark(id, if (reason == NotSpendingReason.DUPLICATE) MarkReason.DUPLICATE else MarkReason.NOT_PAYMENT)
                    if (addPattern) added = ledger.addIgnorePattern(
                        IgnorePattern(fp, row.sender.header.ifEmpty { null }, row.sms.body, System.currentTimeMillis()),
                    )
                }
                offerUndo(if (reason == NotSpendingReason.DUPLICATE) "Marked as duplicate" else "Marked not a payment") {
                    mutate {
                        ledger.setMark(id, before)
                        if (added) ledger.removeIgnorePattern(fp)
                    }
                }
            }
            NotSpendingReason.OWN_MONEY -> {
                val own = prefs.ownTransferIds; val notOwn = prefs.notOwnTransferIds; val payees = prefs.selfPayees
                markOwnTransfer(row, rememberPayee = always)
                offerUndo("Marked as own money") {
                    prefs.ownTransferIds = own; prefs.notOwnTransferIds = notOwn; prefs.selfPayees = payees
                    payeesChanged()
                }
            }
            NotSpendingReason.SAVING -> {
                val saving = prefs.savingIds; val notSaving = prefs.notSavingIds; val payees = prefs.savingPayees
                markSaving(row, rememberPayee = always)
                offerUndo("Moved to savings") {
                    prefs.savingIds = saving; prefs.notSavingIds = notSaving; prefs.savingPayees = payees
                    savingChanged()
                }
            }
        }
    }

    private fun offerUndo(label: String, undo: () -> Unit) {
        undoAction = undo
        _state.update { it.copy(undoLabel = label) }
    }

    fun undoLast() {
        undoAction?.invoke()
        dismissUndo()
    }

    fun dismissUndo() {
        undoAction = null
        _state.update { it.copy(undoLabel = null) }
    }

    /** Count this message again: clears your mark, and overrides "like this" and duplicate detection. */
    fun countIt(smsId: Long) = mutate { ledger.setMark(smsId, MarkReason.KEEP) }

    /** Stop ignoring messages of this shape. */
    fun removeIgnorePattern(fingerprint: String) = mutate { ledger.removeIgnorePattern(fingerprint) }

    fun setReminders(r: ReminderSettings) {
        prefs.reminders = r
        _state.update { it.copy(reminders = r) }
        Reminders.reschedule(getApplication())
    }

    fun setNudges(on: Boolean) {
        prefs.nudges = on
        _state.update { it.copy(nudges = on) }
    }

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
                hasPostNotifications = granted(Manifest.permission.POST_NOTIFICATIONS),
                hasReceiveSms = granted(Manifest.permission.RECEIVE_SMS),
            )
        }
        Reminders.reschedule(ctx)
        // Keep the numbers fresh: rescan when the app comes back after a minute or more.
        val st = _state.value
        if (hasSms && !st.scanning && System.currentTimeMillis() - st.lastScanMillis > 60_000) scan()
        else loadNotifications()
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

    /** Name an account; a blank name clears it. */
    fun setAccountName(digits: String, name: String) {
        val now = prefs.accountNames.toMutableMap().apply {
            if (name.isBlank()) remove(digits) else put(digits, name.trim())
        }
        prefs.accountNames = now
        _state.update { it.copy(accountNames = now) }
    }

    /** An account found in SMS is yours: start counting its payments, optionally with a name. */
    fun addAccount(digits: String, name: String?) {
        if (!name.isNullOrBlank()) setAccountName(digits, name)
        setAccounts((prefs.myAccounts + digits).joinToString(","))
    }

    /** [number] (e.g. a debit card) is the same money as [account]: count it, as part of that account. */
    fun linkNumber(number: String, account: String) {
        val now = prefs.accountAliases + (number to account)
        prefs.accountAliases = now
        _state.update { it.copy(accountAliases = now) }
        setAccounts((prefs.myAccounts + number).joinToString(","))
    }

    /** [number] is its own account again. */
    fun unlinkNumber(number: String) {
        val now = prefs.accountAliases - number
        prefs.accountAliases = now
        _state.update { it.copy(accountAliases = now) }
        reparse()
    }

    /** "Card [number] is not part of [account]": don't suggest it again. */
    fun dismissLink(number: String, account: String) {
        val now = prefs.dismissedLinks + "$number>$account"
        prefs.dismissedLinks = now
        _state.update { it.copy(dismissedLinks = now) }
    }

    /** Stop counting an account and its linked numbers. [allListed] is the list to keep from (all seen, if you listed none). */
    fun stopCounting(account: String, allListed: Set<String>) {
        val linked = prefs.accountAliases.filterValues { it == account }.keys
        prefs.accountAliases = prefs.accountAliases - linked
        _state.update { it.copy(accountAliases = prefs.accountAliases) }
        setAccounts((allListed - account - linked).joinToString(","))
    }

    /** An account found in SMS isn't yours: stop offering it. */
    fun dismissAccount(digits: String) {
        val now = prefs.dismissedAccounts + digits
        prefs.dismissedAccounts = now
        _state.update { it.copy(dismissedAccounts = now) }
    }

    fun setSelfPayees(text: String) {
        prefs.selfPayees = text.split(',').map(TransactionParser::normalizePayee).filter { it.isNotEmpty() }.toSet()
        payeesChanged()
    }

    /** "This is money moving between my own accounts": remember the message and its payee. */
    fun markOwnTransfer(row: SmsRow) = markOwnTransfer(row, rememberPayee = true)

    fun markOwnTransfer(row: SmsRow, rememberPayee: Boolean) {
        val t = row.result as? ParseResult.Transaction ?: return
        prefs.ownTransferIds += row.sms.id
        prefs.notOwnTransferIds -= row.sms.id
        if (rememberPayee) t.counterparty?.let { prefs.selfPayees += TransactionParser.normalizePayee(it) }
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

    private fun savingChanged() {
        _state.update { it.copy(savingPayees = prefs.savingPayees.sorted()) }
        reparse()
    }

    /** "This is saving or investing": remember the message and, with [rememberPayee], its payee. */
    fun markSaving(row: SmsRow, rememberPayee: Boolean) {
        val t = row.result as? ParseResult.Transaction ?: return
        prefs.savingIds += row.sms.id
        prefs.notSavingIds -= row.sms.id
        if (rememberPayee) t.counterparty?.let { prefs.savingPayees += TransactionParser.normalizePayee(it) }
        savingChanged()
    }

    /** "Count as spending": this message is not saving or investing. Its payee stays in your saving list (use [stopSavingPayee]). */
    fun countAsSpending(row: SmsRow) {
        prefs.savingIds -= row.sms.id
        prefs.notSavingIds += row.sms.id
        savingChanged()
    }

    /** Stop treating every payment to this payee as saving. */
    fun stopSavingPayee(payee: String) {
        prefs.savingPayees -= TransactionParser.normalizePayee(payee)
        savingChanged()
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
        _state.update { it.copy(scanning = true, message = null, lastScanMillis = System.currentTimeMillis()) }
        viewModelScope.launch {
            // Insights compare with last month and the last 8 weeks, so read at least ~2 months.
            val since = System.currentTimeMillis() - maxOf(prefs.scanDays, 70) * 86_400_000L
            rawCache = withContext(Dispatchers.IO) { SmsRepo.readInbox(getApplication(), since) }
            reparse()
            loadNotifications()
        }
    }

    /** Re-run the pipeline over the cached inbox (cheap; used after any setting changes). */
    /** A debit card's number -> its account, so balances are checked as one series. */
    private fun accountOf(number: String): String =
        prefs.accountAliases.entries.firstOrNull { TransactionParser.matchesAccount(it.key, number) }?.value ?: number

    private fun reparse() {
        val input = SmsPipeline.inputs(prefs, _state.value.sims.map { it.subId }.toSet())
        val cfg = input.config
        val days = prefs.scanDays
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val snap = LedgerRepository.build(getApplication(), rawCache)
                val all = snap.rows
                // Lists on the SMS tab follow the chosen scan window; insights use everything read.
                val cutoff = System.currentTimeMillis() - days * 86_400_000L
                val rows = all.filter { it.sms.timeMillis >= cutoff }

                val reasons = rows.mapNotNull { (it.result as? ParseResult.Ignored)?.reason }
                    .groupingBy { it }.eachCount()

                val txns = rows.mapNotNull { r -> (r.result as? ParseResult.Transaction)?.let { SeenTxn(r.sms.id, r.sms.timeMillis, "sms", it) } }
                val totals = txns.fold(Totals()) { acc, s ->
                    val t = s.txn
                    when (t.kind) {
                        TxnKind.DEBIT -> acc.copy(spent = acc.spent + t.amount, count = acc.count + 1)
                        TxnKind.CREDIT -> acc.copy(received = acc.received + t.amount, count = acc.count + 1)
                        TxnKind.REFUND -> acc.copy(refunds = acc.refunds + t.amount, count = acc.count + 1)
                        TxnKind.CARD_BILL_PAYMENT, TxnKind.SELF_TRANSFER, TxnKind.INVESTMENT ->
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

                val store = LedgerStore.get(getApplication())
                ScanResult(rows, reasons, totals, Analysis.balanceGaps(txns) { a -> accountOf(a) }, senders, snap, store.ignorePatterns(), store.marks())
            }
            rowCache = result.snap.rows.associateBy { it.sms.id }
            _state.update {
                it.copy(
                    scanning = false,
                    scannedCount = result.rows.size,
                    rows = result.rows,
                    reasons = result.reasons,
                    totals = result.totals,
                    gaps = result.gaps,
                    senders = result.senders,
                    report = result.snap.report,
                    payments = result.snap.payments,
                    categories = result.snap.categories,
                    categoryReport = result.snap.categoryReport,
                    streaks = result.snap.streaks,
                    commitments = result.snap.commitments,
                    suggestions = result.snap.suggestions,
                    ignorePatterns = result.patterns,
                    marks = result.marks,
                    payeeRules = result.snap.payeeRules,
                )
            }
        }
    }

    private data class ScanResult(
        val rows: List<SmsRow>,
        val reasons: Map<IgnoreReason, Int>,
        val totals: Totals,
        val gaps: List<BalanceGap>,
        val senders: List<SenderStat>,
        val snap: dev.expenselogger.probe.data.Snapshot,
        val patterns: List<IgnorePattern>,
        val marks: Map<Long, MarkReason>,
    )

    fun loadNotifications() {
        val mine = prefs.myAccounts
        val payees = prefs.selfPayees
        val saving = prefs.savingPayees
        viewModelScope.launch {
            val rows = withContext(Dispatchers.IO) {
                val logged = store.all()
                val parsed = logged.map { n ->
                    var r = TransactionParser.parseContent(n.title + "\n" + n.text, selfPayees = payees, savingPayees = saving)
                    // UPI-app notifications often name no account; only reject when they name someone else's.
                    if (r is ParseResult.Transaction && mine.isNotEmpty() && r.account != null &&
                        mine.none { TransactionParser.matchesAccount(it, r.account) }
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
