package dev.expenselogger.probe.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.expenselogger.probe.data.SimRepo
import dev.expenselogger.probe.data.SmsRow
import dev.expenselogger.probe.parser.ParseResult
import dev.expenselogger.probe.parser.TxnKind
import dev.expenselogger.probe.ui.more.Callout
import dev.expenselogger.probe.ui.more.CheckRow
import dev.expenselogger.probe.ui.more.GroupLabel
import dev.expenselogger.probe.ui.more.TonalAction
import dev.expenselogger.probe.ui.more.RowDivider
import dev.expenselogger.probe.ui.more.RowsCard
import dev.expenselogger.probe.ui.more.SettingsPage
import dev.expenselogger.probe.util.money
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// =====================================================================================
// Data & diagnostics: the accuracy tools (SMS log, senders, notification log). They live
// under Settings → Data & diagnostics. Stateless: state in, actions out.
// =====================================================================================

private fun time(t: Long): String = SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(t))

private val PKG_NAMES = mapOf(
    "com.google.android.apps.nbu.paisa.user" to "Google Pay",
    "com.phonepe.app" to "PhonePe",
    "net.one97.paytm" to "Paytm",
    "in.org.npci.upiapp" to "BHIM",
    "in.amazon.mShop.android.shopping" to "Amazon",
    "com.google.android.apps.messaging" to "Google Messages",
    "com.samsung.android.messaging" to "Samsung Messages",
    "com.whatsapp" to "WhatsApp",
    "com.snapwork.hdfc" to "HDFC Bank",
    "com.csam.icici.bank.imobile" to "ICICI iMobile",
    "com.sbi.lotusintouch" to "SBI YONO",
    "com.axis.mobile" to "Axis Mobile",
    "com.msf.kbank.mobile" to "Kotak",
)

private fun appName(pkg: String) = PKG_NAMES[pkg] ?: pkg

/** "Airtel" for a SIM bucket; same wording as [ProbeViewModel.simLabel], without needing the ViewModel. */
fun simLabel(s: UiState, bucket: Int): String =
    if (bucket == SimRepo.UNKNOWN_SIM) "Old/unknown SIM"
    else s.sims.firstOrNull { it.subId == bucket }?.label?.substringBefore(':') ?: "Old/unknown SIM"


// ------------------------------------------------------------------ SMS log

private enum class SmsFilter(val label: String) { TXNS("Transactions"), IGNORED_BANK("Skipped bank SMS"), ALL("All") }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmsLogPage(
    s: UiState,
    pad: PaddingValues,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onMarkOwn: (SmsRow) -> Unit,
    onUnmarkOwn: (SmsRow) -> Unit,
    onCountAsSpending: (SmsRow) -> Unit = {},
) {
    var filter by rememberSaveable { mutableStateOf(SmsFilter.TXNS) }
    var showReasons by rememberSaveable { mutableStateOf(false) }
    val bankHeaders = remember(s.senders) { s.senders.filter { it.inBankList }.map { it.header }.toSet() }
    val shown = when (filter) {
        SmsFilter.TXNS -> s.rows.filter { it.result is ParseResult.Transaction }
        SmsFilter.IGNORED_BANK -> s.rows.filter { it.result is ParseResult.Ignored && it.sender.header in bankHeaders }
        SmsFilter.ALL -> s.rows
    }
    SettingsPage("Message log", pad, onBack, intro = "Last ${s.scanDays} days. Tap a message to see its text.") {
        item {
            AppCard(padding = 16.dp) {
                if (s.scanning) Text("Reading SMS…", style = MaterialTheme.typography.bodyMedium, color = C.ink2)
                KeyValue("Messages read", "%,d".format(s.scannedCount))
                KeyValue("Transactions found", "%,d".format(s.totals.count))
                KeyValue("Spent", money(s.totals.spent))
                KeyValue("Refunds", money(s.totals.refunds))
                KeyValue("Received", money(s.totals.received))
                KeyValue("Not counted", money(s.totals.excluded))
                if (showReasons) {
                    Hairline()
                    s.reasons.entries.sortedByDescending { it.value }.forEach { (r, n) -> KeyValue(r.label, n.toString()) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    TonalAction(if (showReasons) "Hide reasons" else "Skip reasons", { showReasons = !showReasons }, Modifier.weight(1f), icon = if (showReasons) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore)
                    TonalAction("Export CSV", onExport, Modifier.weight(1f), icon = Icons.Outlined.FileDownload, enabled = s.rows.isNotEmpty())
                }
                s.message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = C.ink2) }
            }
        }
        if (s.gaps.isNotEmpty()) item {
            val missedOut = s.gaps.filter { it.unexplained < 0 }
            GroupLabel("Balance check")
            AppCard(padding = 16.dp) {
                StatusMark(
                    StatusLevel.WARNING,
                    "${money(-missedOut.sumOf { it.unexplained })} left in ${missedOut.size} gaps with no SMS",
                    strong = true,
                )
                Text("Likely small UPI, UPI Lite or auto-debits.", style = MaterialTheme.typography.bodySmall, color = C.ink2)
                s.gaps.take(8).forEach { g ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            "${maskAcct(g.account)} (${g.series}) ${time(g.fromTime)} → ${time(g.toTime)}",
                            style = MaterialTheme.typography.bodySmall, color = C.ink2, modifier = Modifier.weight(1f),
                        )
                        Text(
                            money(g.unexplained), style = MaterialTheme.typography.bodySmall.merge(Tnum), fontWeight = FontWeight.Medium,
                            color = if (g.unexplained < 0) C.criticalText else C.ink,
                        )
                    }
                }
            }
        }
        item {
            FlowRow(
                Modifier.padding(top = 20.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SmsFilter.entries.forEach { f -> Chip(f.label, filter == f) { filter = f } }
            }
        }
        if (shown.isEmpty()) item { EmptyState("Nothing here", "No messages match this filter.") }
        items(shown, key = { it.sms.id }) { r ->
            val t = r.result as? ParseResult.Transaction
            val action = when (t?.kind) {
                TxnKind.SELF_TRANSFER -> "Not an own transfer" to { onUnmarkOwn(r) }
                TxnKind.INVESTMENT -> "Not an investment" to { onCountAsSpending(r) }
                TxnKind.DEBIT, TxnKind.CREDIT ->
                    (if (t.counterparty != null) "Own transfer (always for \"${t.counterparty}\")" else "Own transfer") to { onMarkOwn(r) }
                else -> null
            }
            MessageRow(
                time = r.sms.timeMillis,
                source = "${r.sms.address} · ${simLabel(s, r.simBucket)}",
                text = r.sms.body,
                result = r.result,
                highlight = null,
                action = action,
            )
        }
    }
}

/** One message: when · from, what was found (amount + plain label), tap to see the text. */
@Composable
private fun MessageRow(
    time: Long,
    source: String,
    text: String,
    result: ParseResult,
    highlight: String?,
    action: Pair<String, () -> Unit>? = null,
) {
    var open by remember { mutableStateOf(false) }
    AppCard(modifier = Modifier.padding(vertical = 4.dp), onClick = { open = !open }, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(time(time), style = MaterialTheme.typography.bodySmall, color = C.ink2)
            Spacer(Modifier.width(8.dp))
            Text(source, style = MaterialTheme.typography.bodySmall, color = C.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, if (open) "Hide message" else "Show message", tint = C.ink2)
        }
        when (result) {
            is ParseResult.Transaction -> {
                val (label, counted) = when (result.kind) {
                    TxnKind.DEBIT -> "Spent" to true
                    TxnKind.CREDIT -> "Received" to true
                    TxnKind.REFUND -> "Refund" to true
                    TxnKind.CARD_BILL_PAYMENT -> "Card bill · not counted" to false
                    TxnKind.SELF_TRANSFER -> "Own transfer · not counted" to false
                    TxnKind.INVESTMENT -> (if (result.outflow) "Invested · not counted" else "Investment withdrawn · not counted") to false
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Figure(
                        (if (result.kind == TxnKind.CREDIT || result.kind == TxnKind.REFUND) "+" else "") + money(result.amount),
                        color = when {
                            !counted -> C.ink2
                            result.kind == TxnKind.DEBIT -> C.ink
                            else -> C.goodText
                        },
                    )
                    Spacer(Modifier.width(10.dp))
                    StatusPill(label + if (result.upiLite) " · UPI Lite" else "", Tone.NEUTRAL, dot = false)
                }
                Text(
                    listOfNotNull(
                        result.counterparty,
                        result.account?.let { maskAcct(it) },
                        result.balance?.let { "bal ${money(it)}" },
                    ).joinToString(" · ").ifEmpty { "No payee or account in the message" },
                    style = MaterialTheme.typography.bodyMedium, color = C.ink2,
                )
            }
            is ParseResult.Ignored -> Text("Skipped: ${result.reason.label}", style = MaterialTheme.typography.bodyMedium, color = C.ink2)
        }
        if (highlight != null) StatusMark(StatusLevel.WARNING, highlight)
        if (open) {
            Text(
                text, style = MaterialTheme.typography.bodySmall, color = C.ink,
                modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(C.surface2).padding(12.dp),
            )
            action?.let { (label, onClick) -> TonalAction(label, onClick) }
        }
    }
}

// ------------------------------------------------------------------ Senders

@Composable
fun SendersPage(s: UiState, pad: PaddingValues, onBack: () -> Unit, onToggle: (String) -> Unit) {
    SettingsPage("Bank senders", pad, onBack, intro = "Tick your banks and cards. Senders ending in -P are ads and always skipped.") {
        if (s.senders.isEmpty()) item { AppCard { EmptyState("No senders yet", "Read your SMS first.") } }
        else item {
            RowsCard {
                s.senders.forEachIndexed { i, h ->
                    if (i > 0) RowDivider()
                    CheckRow(
                        h.header,
                        "${h.total} messages · ${h.transactionLike} transaction-like · ${h.category.name.lowercase()}",
                        h.inBankList,
                    ) { onToggle(h.header) }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Notifications

@Composable
fun NotificationLogPage(
    s: UiState,
    pad: PaddingValues,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onClear: () -> Unit,
    onOpenListenerSettings: () -> Unit,
) {
    val txns = s.notifs.filter { it.result is ParseResult.Transaction }
    val only = txns.filter { it.notificationOnly }
    val onlySpent = only.sumOf { (it.result as? ParseResult.Transaction)?.takeIf { t -> t.outflow }?.amount ?: 0.0 }
    SettingsPage("Notification log", pad, onBack, intro = "Payment notifications from UPI and bank apps, compared with SMS.") {
        if (!s.listenerEnabled) item {
            Callout(
                "Notification access is off", "Nothing is being logged.",
                action = "Turn on", onAction = onOpenListenerSettings,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }
        item {
            AppCard(padding = 16.dp) {
                KeyValue("Logged", s.notifs.size.toString())
                KeyValue("Read as transactions", txns.size.toString())
                KeyValue("Also seen as SMS", (txns.size - only.size).toString())
                KeyValue("Only in notifications", "${only.size} · ${money(onlySpent)}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    TonalAction("Refresh", onRefresh, Modifier.weight(1f), icon = Icons.Outlined.Refresh)
                    TonalAction("Clear log", onClear, Modifier.weight(1f), icon = Icons.Outlined.Delete, destructive = true)
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
        items(s.notifs, key = { it.n.id }) { r ->
            MessageRow(
                time = r.n.timeMillis,
                source = appName(r.n.pkg) + if (r.n.fromSmsApp) " (SMS app)" else "",
                text = r.n.title + "\n" + r.n.text,
                result = r.result,
                highlight = if (r.notificationOnly) "Only in notifications" else null,
            )
        }
    }
}
