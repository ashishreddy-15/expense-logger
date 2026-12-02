package dev.expenselogger.probe.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.expenselogger.probe.data.SimRepo
import dev.expenselogger.probe.parser.ParseResult
import dev.expenselogger.probe.parser.TxnKind
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val inr: NumberFormat = NumberFormat.getCurrencyInstance(Locale.Builder().setLanguage("en").setRegion("IN").build())
fun money(v: Double): String = inr.format(v)
private fun time(t: Long): String = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(t))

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

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun StatusLine(ok: Boolean, label: String, action: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (ok) "✅" else "⬜", Modifier.width(28.dp))
        Text(label, Modifier.weight(1f))
        if (!ok) OutlinedButton(onClick = onClick) { Text(action) }
    }
}

// ------------------------------------------------------------------ Setup

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupScreen(
    s: UiState,
    vm: ProbeViewModel,
    pad: PaddingValues,
    requestSms: () -> Unit,
    requestPhone: () -> Unit,
    openListenerSettings: () -> Unit,
    openBatterySettings: () -> Unit,
    goToSms: () -> Unit,
) {
    var accounts by rememberSaveable(s.myAccounts) { mutableStateOf(s.myAccounts) }
    LazyColumn(Modifier.padding(pad).padding(horizontal = 12.dp)) {
        item {
            Section("1. Permissions (all read-only)") {
                StatusLine(s.hasSms, "Read SMS inbox", "Allow", requestSms)
                StatusLine(s.hasPhone, "List SIM cards", "Allow", requestPhone)
                StatusLine(s.listenerEnabled, "Notification access (optional)", "Open", openListenerSettings)
                Text(
                    "Notification access only logs notifications that mention an amount (₹/Rs/INR). " +
                        "It never dismisses or changes them.",
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButtonRow("Battery: exempt this app so the notification logger isn't killed", "Open", openBatterySettings)
            }
        }
        item {
            Section("2. Which SIMs?") {
                if (!s.hasPhone) Text("Allow \"List SIM cards\" to choose SIMs.", style = MaterialTheme.typography.bodySmall)
                val buckets = s.sims.map { it.subId to it.label } + (SimRepo.UNKNOWN_SIM to "Old / unknown SIM")
                buckets.forEach { (id, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { vm.toggleSim(id) }) {
                        Checkbox(checked = id in s.selectedSims, onCheckedChange = { vm.toggleSim(id) })
                        Text(label)
                    }
                }
                Text(
                    if (s.selectedSims.isEmpty()) "Nothing ticked = all SIMs." else "Only ticked SIMs are scanned.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        item {
            Section("3. Your accounts & cards") {
                OutlinedTextField(
                    value = accounts,
                    onValueChange = { accounts = it },
                    label = { Text("Last 4 digits, comma separated") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { vm.setAccounts(accounts) }) { Text("Save") }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Optional. When set, alerts for other accounts are ignored and transfers between your own accounts aren't counted as spending.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        item {
            var payees by rememberSaveable(s.selfPayees) { mutableStateOf(s.selfPayees) }
            Section("4. You as a payee (own transfers)") {
                OutlinedTextField(
                    value = payees,
                    onValueChange = { payees = it },
                    label = { Text("Your name as banks print it, your UPI IDs") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { vm.setSelfPayees(payees) }) { Text("Save") }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Money sent to these isn't counted as spending. Payees you mark as \"Own transfer\" on the SMS tab are added here.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        item {
            Section("5. How far back?") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30, 90, 180, 365).forEach { d ->
                        FilterChip(selected = s.scanDays == d, onClick = { vm.setDays(d) }, label = { Text("$d days") })
                    }
                }
                Button(
                    onClick = { vm.scan(); goToSms() },
                    enabled = s.hasSms && !s.scanning,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (s.scanning) "Scanning…" else "Scan SMS inbox") }
            }
        }
    }
}

@Composable
private fun TextButtonRow(label: String, action: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = onClick) { Text(action) }
    }
}

// ------------------------------------------------------------------ SMS

private enum class SmsFilter(val label: String) { TXNS("Transactions"), IGNORED_BANK("Ignored from bank senders"), ALL("All") }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmsScreen(s: UiState, vm: ProbeViewModel, pad: PaddingValues) {
    var filter by rememberSaveable { mutableStateOf(SmsFilter.TXNS) }
    var showReasons by remember { mutableStateOf(false) }
    val shown = when (filter) {
        SmsFilter.TXNS -> s.rows.filter { it.result is ParseResult.Transaction }
        SmsFilter.IGNORED_BANK -> s.rows.filter { it.result is ParseResult.Ignored && it.sender.header in s.senders.filter { h -> h.inBankList }.map { h -> h.header } }
        SmsFilter.ALL -> s.rows
    }
    LazyColumn(Modifier.padding(pad).padding(horizontal = 12.dp)) {
        item {
            Section("Summary · last ${s.scanDays} days") {
                if (s.scanning) Text("Scanning…")
                Text("${s.scannedCount} messages scanned → ${s.totals.count} transactions")
                Text("Spent: ${money(s.totals.spent)}", fontWeight = FontWeight.Bold)
                Text("Refunds: ${money(s.totals.refunds)} · Received: ${money(s.totals.received)}")
                Text(
                    "Not counted (card-bill payments, own transfers): ${money(s.totals.excluded)}. " +
                        "Tap a transaction to mark it as an own transfer.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    if (showReasons) "▾ Why messages were ignored" else "▸ Why messages were ignored",
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { showReasons = !showReasons },
                )
                if (showReasons) s.reasons.entries.sortedByDescending { it.value }.forEach { (r, n) ->
                    Text("  $n · ${r.label}", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(onClick = vm::export, enabled = s.rows.isNotEmpty()) { Text("Export CSV to Downloads") }
                s.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            }
        }
        if (s.gaps.isNotEmpty()) item {
            val missedOut = s.gaps.filter { it.unexplained < 0 }
            Section("Balance check: ${s.gaps.size} gaps") {
                Text(
                    "${money(-missedOut.sumOf { it.unexplained })} left your accounts across ${missedOut.size} gaps " +
                        "with no SMS explaining it: likely payments that sent no SMS (small UPI, UPI Lite, " +
                        "auto-debits) or messages the parser missed.",
                    style = MaterialTheme.typography.bodySmall,
                )
                s.gaps.take(8).forEach { g ->
                    Text(
                        "A/c ${g.account} (${g.series}) ${time(g.fromTime)} → ${time(g.toTime)}: ${money(g.unexplained)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (g.unexplained < 0) Color(0xFFB3261E) else Color.Unspecified,
                    )
                }
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmsFilter.entries.forEach { f ->
                    FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
                }
            }
        }
        items(shown, key = { it.sms.id }) { r ->
            val t = r.result as? ParseResult.Transaction
            val action = when (t?.kind) {
                TxnKind.SELF_TRANSFER -> "Not an own transfer" to { vm.unmarkOwnTransfer(r) }
                TxnKind.DEBIT, TxnKind.CREDIT ->
                    (if (t.counterparty != null) "Own transfer (always for \"${t.counterparty}\")" else "Own transfer") to
                        { vm.markOwnTransfer(r) }
                else -> null
            }
            MessageRow(
                time = r.sms.timeMillis,
                source = "${r.sms.address} · ${vm.simLabel(r.simBucket)}",
                text = r.sms.body,
                result = r.result,
                highlight = false,
                action = action,
            )
        }
    }
}

@Composable
private fun MessageRow(
    time: Long,
    source: String,
    text: String,
    result: ParseResult,
    highlight: Boolean,
    action: Pair<String, () -> Unit>? = null,
) {
    var open by remember { mutableStateOf(false) }
    Card(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { open = !open },
        colors = if (highlight) CardDefaults.cardColors(containerColor = Color(0xFFFFF3C4)) else CardDefaults.cardColors(),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row {
                Text(time(time), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                Text(source, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            when (result) {
                is ParseResult.Transaction -> {
                    val (label, color) = when (result.kind) {
                        TxnKind.DEBIT -> "SPENT" to Color(0xFFB3261E)
                        TxnKind.CREDIT -> "RECEIVED" to Color(0xFF1B6E2E)
                        TxnKind.REFUND -> "REFUND" to Color(0xFF1B6E2E)
                        TxnKind.CARD_BILL_PAYMENT -> "CARD BILL (not counted)" to Color.Gray
                        TxnKind.SELF_TRANSFER -> "OWN TRANSFER (not counted)" to Color.Gray
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(money(result.amount), fontWeight = FontWeight.Bold, color = color)
                        Spacer(Modifier.width(8.dp))
                        Text(label, style = MaterialTheme.typography.labelMedium, color = color)
                        if (result.upiLite) Text("  · UPI Lite", style = MaterialTheme.typography.labelMedium)
                    }
                    Text(
                        listOfNotNull(
                            result.counterparty,
                            result.account?.let { "a/c …$it" },
                            result.balance?.let { "bal ${money(it)}" },
                        ).joinToString(" · ").ifEmpty { "—" },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                is ParseResult.Ignored -> Text("Ignored: ${result.reason.label}", style = MaterialTheme.typography.labelMedium, color = Color.Gray)
            }
            if (open) {
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Text(text, style = MaterialTheme.typography.bodySmall)
                action?.let { (label, onClick) ->
                    OutlinedButton(onClick = onClick, modifier = Modifier.padding(top = 6.dp)) { Text(label) }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Senders

@Composable
fun SendersScreen(s: UiState, vm: ProbeViewModel, pad: PaddingValues) {
    LazyColumn(Modifier.padding(pad).padding(horizontal = 12.dp)) {
        item {
            Section("Business senders in your inbox") {
                Text(
                    "Tick the senders that are your banks/cards. Senders near the top send transaction-like " +
                        "messages. A sender ending in -P is promotional and is always ignored.",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (s.senders.isEmpty()) Text("Scan the inbox first (Setup tab).")
            }
        }
        items(s.senders, key = { it.header }) { h ->
            Row(
                Modifier.fillMaxWidth().clickable { vm.toggleHeader(h.header) }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = h.inBankList, onCheckedChange = { vm.toggleHeader(h.header) })
                Column(Modifier.weight(1f)) {
                    Text("${h.header}  (${h.category.name.lowercase()})", fontWeight = FontWeight.Medium)
                    Text(
                        "${h.total} messages · ${h.transactionLike} look like transactions",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Notifications

@Composable
fun NotificationsScreen(s: UiState, vm: ProbeViewModel, pad: PaddingValues, openListenerSettings: () -> Unit) {
    val txns = s.notifs.filter { it.result is ParseResult.Transaction }
    val only = txns.filter { it.notificationOnly }
    LazyColumn(Modifier.padding(pad).padding(horizontal = 12.dp)) {
        item {
            Section("Notification logger") {
                if (!s.listenerEnabled) {
                    Text("Notification access is OFF, so nothing is being logged.")
                    Button(onClick = openListenerSettings) { Text("Turn on notification access") }
                } else {
                    Text("Logging notifications that mention money. Leave it running ~2 weeks, then compare.")
                }
                Text("${s.notifs.size} money notifications logged · ${txns.size} parsed as transactions")
                Text("Also seen as SMS: ${txns.size - only.size}")
                Text(
                    "Only in notifications: ${only.size} (${money(only.filter { it.result.let { r -> r is ParseResult.Transaction && r.outflow } }.sumOf { (it.result as ParseResult.Transaction).amount })} spent)",
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "\"Only in notifications\" = what notifications add on top of SMS. Scan the SMS inbox first so the comparison is up to date.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row {
                    OutlinedButton(onClick = vm::loadNotifications) { Text("Refresh") }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = vm::clearNotifications) { Text("Clear log") }
                }
            }
        }
        items(s.notifs, key = { it.n.id }) { r ->
            MessageRow(
                time = r.n.timeMillis,
                source = appName(r.n.pkg) + if (r.n.fromSmsApp) " (SMS app)" else "",
                text = r.n.title + "\n" + r.n.text,
                result = r.result,
                highlight = r.notificationOnly,
            )
        }
    }
}
