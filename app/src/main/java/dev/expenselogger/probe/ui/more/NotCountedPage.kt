package dev.expenselogger.probe.ui.more

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.expenselogger.probe.data.IgnorePattern
import dev.expenselogger.probe.data.SmsRow
import dev.expenselogger.probe.parser.IgnoreReason
import dev.expenselogger.probe.parser.ParseResult
import dev.expenselogger.probe.parser.TransactionParser
import dev.expenselogger.probe.parser.TxnKind
import dev.expenselogger.probe.ui.AppCard
import dev.expenselogger.probe.ui.C
import dev.expenselogger.probe.ui.CategoryTile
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

private fun savings(s: UiState): List<SmsRow> =
    s.rows.filter { (it.result as? ParseResult.Transaction)?.kind == TxnKind.INVESTMENT }.sortedByDescending { it.sms.timeMillis }

/** Settings home value, e.g. "2 own payees · 3 ignored". */
fun notCountedSummary(s: UiState): String {
    val own = s.selfPayees.split(',').count { it.isNotBlank() }
    val ignored = notCounted(s).size
    val saving = s.savingPayees.size
    val parts = buildList {
        if (own > 0) add("$own own payee" + if (own > 1) "s" else "")
        if (saving > 0) add("$saving saving payee" + if (saving > 1) "s" else "")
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
    val saved = savings(s)
    SettingsPage(
        "Not counted as spending", pad, onBack,
        intro = "Money moving between your own accounts, and messages you said aren't spending, never count.",
        bottomBar = { SaveBar(payees.trim() != s.selfPayees) { vm.setSelfPayees(payees) } },
    ) {
        item { GroupLabel("Own transfers") }
        item {
            AppCard(padding = 16.dp) {
                Field(
                    "Your names and UPI IDs", payees, { payees = it }, placeholder = "As banks print them, comma-separated",
                    hint = "Payments to these are own transfers", singleLine = false,
                )
            }
            Hint("Tip: tap a payment and choose Not a spend? → Moving my own money")
        }
        item { Spacer(Modifier.height(12.dp)) }
        item {
            RowsCard { SettingsRow("Open the message log", null, onClick = onOpenLog, icon = Icons.Outlined.Search) }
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

        item { GroupLabel("Savings & investments") }
        if (s.savingPayees.isEmpty() && saved.isEmpty()) {
            item { Hint("Payments you mark \"Saving or investing\" appear here, and don't count as spending.", Modifier.padding(top = 0.dp)) }
        } else {
            if (s.savingPayees.isNotEmpty()) item {
                RowsCard {
                    s.savingPayees.forEachIndexed { i, p ->
                        if (i > 0) RowDivider()
                        RowItem(
                            headlineContent = { Text(payeeTitle(p), color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text("Always saving or investing") },
                            trailingContent = { TonalAction("Stop", { vm.stopSavingPayee(p) }) },
                        )
                    }
                }
            }
            if (saved.isNotEmpty()) {
                if (s.savingPayees.isNotEmpty()) item { Spacer(Modifier.height(12.dp)) }
                item {
                    RowsCard {
                        saved.take(40).forEachIndexed { i, r ->
                            if (i > 0) RowDivider()
                            SavingRow(r) { vm.countAsSpending(r) }
                        }
                    }
                }
                if (saved.size > 40) item { Hint("Showing the latest 40.") }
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
    RowItem(
        headlineContent = { Text("Like this, from ${p.sender ?: "this sender"}", color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(p.example.replace(Regex("""\s+"""), " ").trim(), maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = { TonalAction("Stop", onRemove) },
    )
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
    RowItem(
        leadingContent = t?.let { { CategoryTile(null, it.counterparty) } },
        headlineContent = {
            Text(
                if (t != null) listOfNotNull(money(t.amount), t.counterparty?.let(::payeeTitle)).joinToString(" · ")
                else r.sms.body.replace(Regex("""\s+"""), " ").trim(),
                style = MaterialTheme.typography.bodyLarge.merge(Tnum), color = C.ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = { Text("$why · ${whenLabel(r.sms.timeMillis)}") },
        trailingContent = { TonalAction("Count it", onCount) },
    )
}

@Composable
private fun SavingRow(r: SmsRow, onCount: () -> Unit) {
    val t = r.result as ParseResult.Transaction
    RowItem(
        leadingContent = { CategoryTile(null, t.counterparty) },
        headlineContent = {
            Text(
                listOfNotNull(money(t.amount), t.counterparty?.let(::payeeTitle)).joinToString(" · "),
                style = MaterialTheme.typography.bodyLarge.merge(Tnum), color = C.ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = { Text((if (t.outflow) "Put in" else "Taken out") + " · ${whenLabel(r.sms.timeMillis)}") },
        trailingContent = { TonalAction("Count it", onCount) },
    )
}
