package dev.expenselogger.probe.ui.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.expenselogger.probe.data.IgnorePattern
import dev.expenselogger.probe.data.SmsRow
import dev.expenselogger.probe.parser.IgnoreReason
import dev.expenselogger.probe.parser.ParseResult
import dev.expenselogger.probe.parser.TransactionParser
import dev.expenselogger.probe.ui.AppCard
import dev.expenselogger.probe.ui.C
import dev.expenselogger.probe.ui.ProbeViewModel
import dev.expenselogger.probe.ui.Tnum
import dev.expenselogger.probe.ui.UiState
import dev.expenselogger.probe.ui.payeeTitle
import dev.expenselogger.probe.ui.whenLabel
import dev.expenselogger.probe.util.money

/** Reasons that come from you (or from your rules), so you can take them back here. */
private val YOURS = setOf(IgnoreReason.YOU_MARKED_NOT_PAYMENT, IgnoreReason.LIKE_ONE_YOU_IGNORED, IgnoreReason.DUPLICATE)

private fun notCounted(s: UiState): List<SmsRow> =
    s.rows.filter { (it.result as? ParseResult.Ignored)?.reason in YOURS }.sortedByDescending { it.sms.timeMillis }

/** Settings home value, e.g. "2 own payees · 3 ignored". */
fun notCountedSummary(s: UiState): String {
    val own = s.selfPayees.split(',').count { it.isNotBlank() }
    val ignored = notCounted(s).size
    val parts = buildList {
        if (own > 0) add("$own own payee" + if (own > 1) "s" else "")
        if (ignored > 0) add("$ignored ignored")
        if (s.ignorePatterns.isNotEmpty()) add("${s.ignorePatterns.size} rule" + if (s.ignorePatterns.size > 1) "s" else "")
    }
    return if (parts.isEmpty()) "Nothing set" else parts.joinToString(" · ")
}

/**
 * Settings -> Own transfers & ignored: everything deliberately not counted as spending,
 * and the way back for each of it.
 */
@Composable
fun NotCountedPage(s: UiState, vm: ProbeViewModel, pad: PaddingValues, onBack: () -> Unit, onOpenLog: () -> Unit) {
    var payees by rememberSaveable(s.selfPayees) { mutableStateOf(s.selfPayees) }
    val messages = notCounted(s)
    SettingsPage(
        "Own transfers & ignored", pad, onBack,
        intro = "Money moving between your own accounts, and messages you said aren't spending, never count.",
    ) {
        item { GroupLabel("Own transfers") }
        item {
            AppCard(padding = 16.dp) {
                Field(
                    "Your names and UPI IDs", payees, { payees = it }, placeholder = "As banks print them, comma-separated",
                    hint = "Payments to these are own transfers", singleLine = false,
                )
                SaveRow(changed = payees.trim() != s.selfPayees) { vm.setSelfPayees(payees) }
            }
            Hint("Tip: tap a payment and choose Not spending → Moving my own money")
        }
        item { Spacer(Modifier.height(12.dp)) }
        item {
            RowsCard { SettingsRow("Search the message log", null, onClick = onOpenLog, icon = Icons.Outlined.Search) }
        }

        item { GroupLabel("Always ignored") }
        if (s.ignorePatterns.isEmpty()) {
            item { Hint("Messages you mark \"Not a real payment\" with \"Ignore messages like this\" appear here.", Modifier.padding(top = 0.dp)) }
        } else {
            item {
                RowsCard {
                    s.ignorePatterns.forEachIndexed { i, p ->
                        if (i > 0) RowDivider()
                        PatternRow(p) { vm.removeIgnorePattern(p.fingerprint) }
                    }
                }
            }
        }

        item { GroupLabel("Not counted") }
        if (messages.isEmpty()) {
            item { Hint("Payments you marked as not spending, and repeats of the same payment, appear here.", Modifier.padding(top = 0.dp)) }
        } else {
            item {
                RowsCard {
                    messages.take(40).forEachIndexed { i, r ->
                        if (i > 0) RowDivider()
                        MessageRow(r) { vm.countIt(r.sms.id) }
                    }
                }
            }
            if (messages.size > 40) item { Hint("Showing the latest 40.") }
        }
    }
}

@Composable
private fun PatternRow(p: IgnorePattern, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                "Like this, from ${p.sender ?: "this sender"}", style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium, color = C.ink,
            )
            Text(
                p.example.replace(Regex("""\s+"""), " ").trim(), style = MaterialTheme.typography.bodySmall, color = C.ink2,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        TonalAction("Stop", onRemove)
    }
}

@Composable
private fun MessageRow(r: SmsRow, onCount: () -> Unit) {
    // Ignored rows keep no numbers: read them again just for display.
    val t = TransactionParser.parseContent(r.sms.body) as? ParseResult.Transaction
    val reason = (r.result as ParseResult.Ignored).reason
    val why = when (reason) {
        IgnoreReason.YOU_MARKED_NOT_PAYMENT -> "Not a real payment"
        IgnoreReason.LIKE_ONE_YOU_IGNORED -> "Like one you ignored"
        else -> "Duplicate"
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                if (t != null) listOfNotNull(money(t.amount), t.counterparty?.let(::payeeTitle)).joinToString(" · ")
                else r.sms.body.replace(Regex("""\s+"""), " ").trim(),
                style = MaterialTheme.typography.bodyLarge.merge(Tnum), fontWeight = FontWeight.Medium, color = C.ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text("$why · ${whenLabel(r.sms.timeMillis)}", style = MaterialTheme.typography.bodyMedium, color = C.ink2)
        }
        Spacer(Modifier.width(12.dp))
        TonalAction("Count it", onCount)
    }
}
