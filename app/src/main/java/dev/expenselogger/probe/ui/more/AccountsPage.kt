package dev.expenselogger.probe.ui.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.expenselogger.probe.data.AccountSummary
import dev.expenselogger.probe.data.Accounts
import dev.expenselogger.probe.data.AccountsReport
import dev.expenselogger.probe.data.NewAccount
import dev.expenselogger.probe.data.SimRepo
import dev.expenselogger.probe.parser.TransactionParser
import dev.expenselogger.probe.ui.C
import dev.expenselogger.probe.ui.Dimens
import dev.expenselogger.probe.ui.Hairline
import dev.expenselogger.probe.ui.PaymentDetails
import dev.expenselogger.probe.ui.PaymentRow
import dev.expenselogger.probe.ui.ProbeViewModel
import dev.expenselogger.probe.ui.SheetTitle
import dev.expenselogger.probe.ui.Tnum
import dev.expenselogger.probe.ui.UiState
import dev.expenselogger.probe.ui.maskAcct
import dev.expenselogger.probe.util.money

/** Accounts you listed, as a set of digits ("1234, 5678" in [UiState.myAccounts]). */
fun myAccountSet(s: UiState): Set<String> = s.myAccounts.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

/** Spending per account this budget month, plus accounts found in SMS. Recomputed only when its inputs change. */
@Composable
fun rememberAccounts(s: UiState): AccountsReport =
    remember(s.rows, s.payments, s.myAccounts, s.accountNames, s.dismissedAccounts, s.report?.period) {
        val period = s.report?.period
        Accounts.report(
            s.rows, s.payments, myAccountSet(s), s.accountNames, s.dismissedAccounts,
            inPeriod = period?.let { p -> { d -> d in p } },
        )
    }

/** Your name for an account, else "··1234". Used wherever an account is shown. */
fun accountLabel(s: UiState, digits: String): String =
    s.accountNames.entries.firstOrNull { TransactionParser.matchesAccount(it.key, digits) }?.value ?: maskAcct(digits)

/** Settings home subtitle: "ICICI card ₹8,400 · HDFC account ₹5,200 this month". */
fun accountsSummary(r: AccountsReport): String {
    val top = r.accounts.filter { it.spent > 0 }.take(2)
    if (top.isEmpty()) return if (r.accounts.isEmpty()) "Name your accounts and cards" else "No spending this month yet"
    return top.joinToString(" · ") { "${it.name ?: it.suggested ?: maskAcct(it.digits)} ${money(it.spent)}" } + " this month"
}

/**
 * Settings -> Accounts & cards: spending per account this month, names for them, accounts found
 * in SMS that aren't listed yet, and which SIMs are read.
 */
@Composable
fun AccountsPage(s: UiState, vm: ProbeViewModel, pad: PaddingValues, onBack: () -> Unit, onAllowPhone: () -> Unit) {
    val r = rememberAccounts(s)
    val listed = myAccountSet(s)
    var open by rememberSaveable { mutableStateOf<String?>(null) }   // digits; "" = no account in SMS
    var adding by rememberSaveable { mutableStateOf<String?>(null) }  // digits being added ("" = typed by you)

    SettingsPage(
        "Accounts & cards", pad, onBack,
        intro = if (listed.isEmpty()) "Every account in your SMS counts. Add yours to count only those."
        else "Only these accounts count. Spending is for this budget month.",
    ) {
        if (r.newAccounts.isNotEmpty()) {
            item { GroupLabel("Found in your SMS") }
            item {
                RowsCard {
                    r.newAccounts.forEachIndexed { i, a ->
                        if (i > 0) RowDivider()
                        NewAccountRow(a, onAdd = { adding = a.digits }, onNotMine = { vm.dismissAccount(a.digits) })
                    }
                }
                Hint("Their payments are skipped until you add them.")
            }
        }
        item { GroupLabel("This month") }
        item {
            RowsCard {
                r.accounts.forEachIndexed { i, a ->
                    if (i > 0) RowDivider()
                    AccountRow(a) { open = a.digits }
                }
                r.noAccount?.let { a ->
                    if (r.accounts.isNotEmpty()) RowDivider()
                    AccountRow(a) { open = "" }
                }
                if (r.accounts.isNotEmpty() || r.noAccount != null) RowDivider()
                SettingsRow("Add an account or card", null, onClick = { adding = "" }, icon = Icons.Filled.Add)
            }
        }
        item { GroupLabel("SIMs to read") }
        item {
            RowsCard {
                if (!s.hasPhone) {
                    SettingsRow("SIM list not allowed", null, onClick = null, trailing = { AccentButton("Allow", onAllowPhone) })
                    RowDivider()
                }
                val buckets = s.sims.map { it.subId to it.label } + (SimRepo.UNKNOWN_SIM to "Old or unknown SIM")
                buckets.forEachIndexed { i, (id, label) ->
                    if (i > 0) RowDivider()
                    CheckRow(label, null, id in s.selectedSims) { vm.toggleSim(id) }
                }
            }
            Hint(if (s.selectedSims.isEmpty()) "None ticked: every SIM is read." else "Only ticked SIMs are read.")
        }
    }

    open?.let { d ->
        val a = if (d.isEmpty()) r.noAccount else r.accounts.firstOrNull { it.digits == d }
        if (a == null) open = null
        else AccountSheet(
            a, s, vm, canRename = d.isNotEmpty(),
            onDismiss = { open = null },
            onStopCounting = {
                // With no list, every account counts: stop this one by listing all the others.
                val all = listed.ifEmpty { r.accounts.map { it.digits }.toSet() }
                vm.setAccounts((all - d).joinToString(","))
                open = null
            },
        )
    }
    adding?.let { d ->
        AddAccountDialog(
            digits = d, suggested = r.newAccounts.firstOrNull { it.digits == d }?.suggested,
            onDismiss = { adding = null },
            onAdd = { digits, name -> vm.addAccount(digits, name); adding = null },
        )
    }
}

@Composable
private fun AccountRow(a: AccountSummary, onClick: () -> Unit) {
    val noAccount = a.digits.isEmpty()
    RowItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            Icon(
                when {
                    noAccount -> Icons.Outlined.HelpOutline
                    a.isCard -> Icons.Outlined.CreditCard
                    else -> Icons.Outlined.AccountBalance
                },
                null,
            )
        },
        headlineContent = {
            Text(
                if (noAccount) "No account in SMS" else a.name ?: a.suggested ?: maskAcct(a.digits),
                color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            val count = "${a.count} payment" + if (a.count == 1) "" else "s"
            Text(if (noAccount) "$count, often UPI" else "${maskAcct(a.digits)} · $count", maxLines = 1)
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(money(a.spent), style = MaterialTheme.typography.bodyLarge.merge(Tnum), color = C.ink)
                Spacer(Modifier.width(4.dp))
                Chevron()
            }
        },
    )
}

@Composable
private fun NewAccountRow(a: NewAccount, onAdd: () -> Unit, onNotMine: () -> Unit) {
    RowItem(
        headlineContent = {
            Text(listOfNotNull(a.suggested, maskAcct(a.digits)).joinToString(" "), color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        supportingContent = { Text("${a.messages} payment${if (a.messages == 1) "" else "s"} skipped", maxLines = 1) },
        trailingContent = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TonalAction("Not mine", onNotMine)
                AccentButton("Add", onAdd)
            }
        },
    )
}

/** One account: its name, this month's total and payments. Payments open like anywhere else. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountSheet(
    a: AccountSummary,
    s: UiState,
    vm: ProbeViewModel,
    canRename: Boolean,
    onDismiss: () -> Unit,
    onStopCounting: () -> Unit,
) {
    var name by rememberSaveable(a.digits, a.name) { mutableStateOf(a.name.orEmpty()) }
    var openPayment by rememberSaveable { mutableStateOf<String?>(null) }
    val payments = a.paymentIds.mapNotNull { id -> s.payments.firstOrNull { it.id == id } }
    val today = s.report?.today ?: java.time.LocalDate.now()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = C.surface,
    ) {
        Column(
            Modifier.padding(horizontal = Dimens.Gutter).padding(bottom = 16.dp).navigationBarsPadding()
                .verticalScroll(rememberScrollState()),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                SheetTitle(if (canRename) a.name ?: a.suggested ?: maskAcct(a.digits) else "No account in SMS", Modifier.weight(1f))
                Text(money(a.spent), style = MaterialTheme.typography.titleMedium.merge(Tnum), color = C.ink)
            }
            Text(
                listOfNotNull(if (canRename) maskAcct(a.digits) else null, "this month").joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium, color = C.ink2,
            )
            if (canRename) {
                Spacer(Modifier.height(16.dp))
                Field("Name", name, { name = it }, placeholder = a.suggested ?: "e.g. HDFC Salary")
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TonalAction("Stop counting", onStopCounting, destructive = true)
                    val changed = name.trim() != a.name.orEmpty()
                    if (changed) AccentButton("Save", { vm.setAccountName(a.digits, name) }, icon = Icons.Filled.Check)
                }
            } else {
                Spacer(Modifier.height(8.dp))
                Text(
                    "These SMS name no account (common for UPI), so they can't be split by account.",
                    style = MaterialTheme.typography.bodyMedium, color = C.ink2,
                )
            }
            Spacer(Modifier.height(16.dp))
            payments.forEachIndexed { i, p ->
                if (i > 0) Hairline()
                PaymentRow(p, s.categories, onClick = { openPayment = p.id }, today = today)
            }
            if (payments.isEmpty()) Text("No payments this month.", style = MaterialTheme.typography.bodyMedium, color = C.ink2)
        }
    }
    s.payments.firstOrNull { it.id == openPayment }?.let { p ->
        PaymentDetails(
            p, s, onDismiss = { openPayment = null },
            onCategorize = { c, rem -> vm.categorize(p.id, c, rem) },
            onWorth = { vm.setWorth(p.id, it) }, onNote = { vm.setNote(p.id, it) }, onDeleteCash = { vm.deleteCash(p.id) },
            onNotSpending = { reason, always -> vm.notSpending(p.id, reason, always) },
        )
    }
}

/** Add an account: from SMS ([digits] known) or typed in ([digits] empty). */
@Composable
private fun AddAccountDialog(digits: String, suggested: String?, onDismiss: () -> Unit, onAdd: (String, String?) -> Unit) {
    var typed by rememberSaveable { mutableStateOf(digits) }
    var name by rememberSaveable { mutableStateOf(suggested.orEmpty()) }
    val ok = typed.length in 3..6
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (digits.isEmpty()) "Add an account or card" else "Add ${maskAcct(digits)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (digits.isEmpty()) {
                    Field("Last digits", typed, { v -> typed = v.filter(Char::isDigit).take(6) }, hint = "As your bank's SMS print them, e.g. 1234", numeric = true)
                }
                Field("Name (optional)", name, { name = it }, placeholder = "e.g. HDFC Salary")
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(typed, name.ifBlank { null }) }, enabled = ok) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Settings home: the highlighted Accounts & cards card (tonal primary), with a badge for accounts to add. */
@Composable
fun AccountsCard(r: AccountsReport, onClick: () -> Unit) {
    androidx.compose.material3.Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CreditCard, null)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Accounts & cards", style = MaterialTheme.typography.titleMedium)
                Text(accountsSummary(r), style = MaterialTheme.typography.bodyMedium.merge(Tnum), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (r.newAccounts.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                androidx.compose.material3.Badge(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) { Text("${r.newAccounts.size} new", modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) }
            }
            Spacer(Modifier.width(4.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
        }
    }
}
