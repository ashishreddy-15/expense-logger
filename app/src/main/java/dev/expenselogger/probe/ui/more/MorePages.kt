package dev.expenselogger.probe.ui.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.expenselogger.probe.data.ReminderSettings
import dev.expenselogger.probe.data.SimRepo
import dev.expenselogger.probe.insights.BudgetSettings
import dev.expenselogger.probe.insights.Insights
import dev.expenselogger.probe.ledger.Category
import dev.expenselogger.probe.ledger.SpendKind
import dev.expenselogger.probe.ui.AppCard
import dev.expenselogger.probe.ui.C
import dev.expenselogger.probe.ui.GhostButton
import dev.expenselogger.probe.ui.PermissionActions
import dev.expenselogger.probe.ui.PrimaryButton
import dev.expenselogger.probe.ui.StatusLevel
import dev.expenselogger.probe.ui.StatusMark
import dev.expenselogger.probe.ui.Tnum
import dev.expenselogger.probe.ui.UiState
import dev.expenselogger.probe.util.money
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Sub-pages of Settings, with the page each one goes back to. */
enum class MorePage(val parentName: String?) {
    HOME(null), BUDGET("HOME"), CATEGORIES("HOME"), CATEGORY_EDIT("CATEGORIES"), REMINDERS("HOME"),
    ALERTS("HOME"), ACCOUNTS("HOME"), PERMISSIONS("HOME"), DATA("HOME"),
    SMS_LOG("DATA"), SENDERS("DATA"), NOTIF_LOG("DATA"), ABOUT("HOME");

    val parent: MorePage get() = parentName?.let { valueOf(it) } ?: HOME
}

// ---------------------------------------------------------------- home

/** What needs attention among the permissions (for the home row). */
private fun missingPermissions(s: UiState): List<String> = buildList {
    if (!s.hasSms) add("SMS")
    if (!s.hasPostNotifications) add("notifications")
    if (!s.hasPhone) add("SIM list")
}

@Composable
fun MoreHome(s: UiState, pad: PaddingValues, onOpen: (MorePage) -> Unit, onAllowSms: () -> Unit, onClose: () -> Unit) {
    // Settings is a bottom-bar tab: no back arrow (system back returns to Today).
    SettingsPage("Settings", pad, onBack = null) {
        if (!s.hasSms) item {
            Callout(
                "SMS access is off", "Needed to find payments. Read-only.",
                action = "Allow", onAction = onAllowSms,
                modifier = Modifier.padding(bottom = 20.dp),
            )
        }
        item {
            RowsCard {
                val b = s.budget
                SettingsRow(
                    "Budget",
                    b.monthlyBudget?.let { "${money(it)} a month · starts ${ordinal(b.periodStartDay)}" } ?: "Not set",
                    onClick = { onOpen(MorePage.BUDGET) },
                )
                RowDivider()
                val visible = s.categories.count { !it.hidden }
                val limits = s.categories.count { !it.hidden && (it.monthlyLimit ?: 0.0) > 0 }
                SettingsRow(
                    "Categories",
                    "$visible shown" + if (limits > 0) " · $limits with a limit" else "",
                    onClick = { onOpen(MorePage.CATEGORIES) },
                )
                RowDivider()
                val r = s.reminders
                val parts = buildList {
                    if (r.dailyReview) add("Check-in ${clock(r.dailyReviewAt)}")
                    if (r.weeklyRecap) add(if (isEmpty()) "Weekly recap" else "weekly recap")
                }
                val remindersBlocked = !s.hasPostNotifications && parts.isNotEmpty()
                SettingsRow(
                    "Reminders",
                    if (parts.isEmpty()) "Off" else parts.joinToString(" · "),
                    onClick = { onOpen(MorePage.REMINDERS) },
                    status = if (remindersBlocked) StatusLevel.WARNING to "Notifications are off" else null,
                )
                RowDivider()
                val alertsWork = s.nudges && s.hasReceiveSms && s.hasPostNotifications
                SettingsRow(
                    "Payment alerts",
                    if (alertsWork) "On" else if (s.nudges) null else "Off",
                    onClick = { onOpen(MorePage.ALERTS) },
                    status = if (s.nudges && !alertsWork) StatusLevel.WARNING to "Needs permission" else null,
                )
            }
        }
        item { GroupGap() }
        item {
            RowsCard {
                val accounts = s.myAccounts.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                val sims = if (s.selectedSims.isEmpty()) "all SIMs" else "${s.selectedSims.size} SIM" + if (s.selectedSims.size > 1) "s" else ""
                SettingsRow(
                    "Accounts & SIMs",
                    (if (accounts.isEmpty()) "No accounts" else accounts.joinToString(", ") { "…$it" }) + " · $sims",
                    onClick = { onOpen(MorePage.ACCOUNTS) },
                )
                RowDivider()
                val missing = missingPermissions(s)
                SettingsRow(
                    "Permissions",
                    if (missing.isEmpty()) "All allowed" else null,
                    onClick = { onOpen(MorePage.PERMISSIONS) },
                    status = if (missing.isEmpty()) null else StatusLevel.WARNING to "Needs ${missing.joinToString(", ")}",
                )
            }
        }
        item { GroupGap() }
        item {
            RowsCard {
                SettingsRow(
                    "Data & diagnostics",
                    if (s.scannedCount > 0) "%,d messages read".format(s.scannedCount) else "Nothing read yet",
                    onClick = { onOpen(MorePage.DATA) },
                )
                RowDivider()
                SettingsRow("About & privacy", "Everything stays on this phone", onClick = { onOpen(MorePage.ABOUT) })
            }
        }
    }
}

// ---------------------------------------------------------------- budget

private fun num(d: Double?) = d?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }.orEmpty()

@Composable
fun BudgetPage(budget: BudgetSettings, pad: PaddingValues, onBack: () -> Unit, onSave: (BudgetSettings) -> Unit, today: LocalDate = LocalDate.now()) {
    var monthly by rememberSaveable(budget) { mutableStateOf(num(budget.monthlyBudget)) }
    var startDay by rememberSaveable(budget) { mutableStateOf(budget.periodStartDay.toString()) }
    var income by rememberSaveable(budget) { mutableStateOf(num(budget.monthlyIncome)) }
    var hours by rememberSaveable(budget) { mutableStateOf(num(budget.hoursPerMonth)) }
    val day = startDay.toIntOrNull()
    val dayOk = day != null && day in 1..28
    val edited = BudgetSettings(
        monthlyBudget = monthly.toDoubleOrNull()?.takeIf { it > 0 },
        periodStartDay = (day ?: 1).coerceIn(1, 28),
        monthlyIncome = income.toDoubleOrNull()?.takeIf { it > 0 },
        hoursPerMonth = hours.toDoubleOrNull()?.takeIf { it > 0 } ?: 176.0,
        smallThreshold = budget.smallThreshold,
    )
    val changed = edited != budget
    SettingsPage("Budget", pad, onBack, intro = "Spread over the month, so you know what's left today.") {
        item {
            AppCard(padding = 16.dp) {
                val days = Insights.periodContaining(today, edited.periodStartDay).days
                Field(
                    "Monthly budget", monthly, { monthly = it }, prefix = "₹", numeric = true,
                    hint = edited.monthlyBudget?.let { "About ${money(it / days)} a day" } ?: "Empty = just track spending",
                )
                Spacer(Modifier.height(6.dp))
                Field(
                    "Month starts on day", startDay, { startDay = it }, numeric = true, isError = !dayOk,
                    hint = if (!dayOk) "Pick a day from 1 to 28" else {
                        val p = Insights.periodContaining(today, day!!)
                        val f = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
                        "This month: ${p.start.format(f)} – ${p.endExclusive.minusDays(1).format(f)}"
                    },
                )
            }
        }
        item { GroupLabel("Work time (optional)") }
        item {
            AppCard(padding = 16.dp) {
                Field("Take-home pay per month", income, { income = it }, prefix = "₹", numeric = true)
                Spacer(Modifier.height(6.dp))
                Field("Hours worked per month", hours, { hours = it }, numeric = true, hint = "Shows spending as hours of work")
            }
        }
        item {
            Spacer(Modifier.height(24.dp))
            PrimaryButton(if (changed) "Save" else "Saved", enabled = changed && dayOk) { onSave(edited) }
        }
    }
}

// ---------------------------------------------------------------- categories

@Composable
fun CategoriesPage(categories: List<Category>, pad: PaddingValues, onBack: () -> Unit, onEdit: (Category?) -> Unit) {
    SettingsPage(
        "Categories", pad, onBack,
        intro = "Needs keep life running. Wants are choices.",
        trailing = { HeaderAction("Add") { onEdit(null) } },
    ) {
        val shown = categories.filterNot { it.hidden }
        val hidden = categories.filter { it.hidden }
        item {
            RowsCard {
                shown.forEachIndexed { i, c ->
                    if (i > 0) RowDivider()
                    CategoryListRow(c) { onEdit(c) }
                }
            }
        }
        if (hidden.isNotEmpty()) {
            item { GroupLabel("Hidden") }
            item {
                RowsCard {
                    hidden.forEachIndexed { i, c ->
                        if (i > 0) RowDivider()
                        CategoryListRow(c) { onEdit(c) }
                    }
                }
            }
        }
    }
}

/** Text action in a page header (48dp target), accent ink. */
@Composable
private fun HeaderAction(text: String, onClick: () -> Unit) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = C.primary,
        modifier = Modifier.heightIn(min = 48.dp).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 15.dp),
    )
}

@Composable
private fun CategoryListRow(c: Category, onClick: () -> Unit) {
    val kind = if (c.kind == SpendKind.NEED) "Need" else "Want"
    SettingsRow(
        c.name,
        kind + (c.monthlyLimit?.takeIf { it > 0 }?.let { " · ${money(it)} limit" } ?: ""),
        onClick = onClick,
        dimmed = c.hidden,
    )
}

/**
 * Edit one category, or create one when [category] is null. [newId] makes the id for a new one.
 * The emoji stays in the data (kept as-is, or a default for new ones) but isn't shown.
 */
@Composable
fun CategoryEditPage(
    category: Category?,
    pad: PaddingValues,
    onBack: () -> Unit,
    onSave: (Category) -> Unit,
    newId: () -> String = { "custom_${System.currentTimeMillis()}" },
) {
    var name by rememberSaveable { mutableStateOf(category?.name.orEmpty()) }
    var kind by rememberSaveable { mutableStateOf(category?.kind ?: SpendKind.WANT) }
    var limit by rememberSaveable { mutableStateOf(num(category?.monthlyLimit)) }
    var shown by rememberSaveable { mutableStateOf(!(category?.hidden ?: false)) }
    SettingsPage(if (category == null) "New category" else "Edit category", pad, onBack) {
        item {
            AppCard(padding = 16.dp) {
                Field("Name", name, { name = it.take(28) })
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Type", style = MaterialTheme.typography.labelMedium, color = C.ink2)
                    Segmented(listOf(SpendKind.NEED to "Need", SpendKind.WANT to "Want"), kind) { kind = it }
                }
                Spacer(Modifier.height(6.dp))
                Field(
                    "Monthly limit (optional)", limit, { limit = it }, prefix = "₹", numeric = true,
                    hint = "You'll be warned when you get close",
                )
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
        item {
            RowsCard { SwitchRow("Show in category picker", null, shown, { shown = it }) }
        }
        item {
            Spacer(Modifier.height(24.dp))
            PrimaryButton(if (category == null) "Add category" else "Save", enabled = name.isNotBlank()) {
                onSave(
                    Category(
                        id = category?.id ?: newId(),
                        name = name.trim(),
                        emoji = category?.emoji ?: "📦",
                        kind = kind,
                        monthlyLimit = limit.toDoubleOrNull()?.takeIf { it > 0 },
                        hidden = !shown,
                        builtIn = category?.builtIn ?: false,
                    ),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- reminders

@Composable
fun RemindersPage(
    reminders: ReminderSettings,
    hasPostNotifications: Boolean,
    pad: PaddingValues,
    onBack: () -> Unit,
    onChange: (ReminderSettings) -> Unit,
    onAllowNotifications: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    val r = reminders
    SettingsPage("Reminders", pad, onBack, intro = "A minute a day keeps spending in check.") {
        if (!hasPostNotifications) item {
            Callout(
                "Notifications are off", "Reminders can't show yet.",
                action = "Allow", onAction = onAllowNotifications,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }
        item {
            RowsCard {
                SwitchRow("Evening check-in", "Sort and rate today's payments", r.dailyReview, { onChange(r.copy(dailyReview = it)) })
                if (r.dailyReview) {
                    RowDivider()
                    ValueRow("Time", clock(r.dailyReviewAt)) { picking = true }
                }
                RowDivider()
                SwitchRow("Weekly recap", "Sundays at ${clock(r.dailyReviewAt)}", r.weeklyRecap, { onChange(r.copy(weeklyRecap = it)) })
            }
        }
    }
    if (picking) {
        TimeDialog(
            title = "Evening check-in",
            initialMinutes = r.dailyReviewAt,
            onDismiss = { picking = false },
            onPick = { m -> onChange(r.copy(dailyReviewAt = m)); picking = false },
        )
    }
}

/** "Time ......... 9:30 PM ›": label left, editable value right in ink. */
@Composable
private fun ValueRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = C.ink2, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyLarge.merge(Tnum), fontWeight = FontWeight.Medium, color = C.ink)
        Spacer(Modifier.width(8.dp))
        Chevron()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(title: String, initialMinutes: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val st = rememberTimePickerState(initialHour = initialMinutes / 60, initialMinute = initialMinutes % 60, is24Hour = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.surface,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(title, style = MaterialTheme.typography.titleLarge, color = C.ink) },
        text = {
            TimePicker(
                st,
                colors = TimePickerDefaults.colors(
                    clockDialColor = C.surface2,
                    selectorColor = C.primary,
                    timeSelectorContainerColor = C.surface2,
                    timeSelectorSelectedContainerColor = C.primarySoft,
                    periodSelectorBorderColor = C.line,
                    periodSelectorContainerColor = C.surface,
                    periodSelectorSelectedContainerColor = C.primarySoft,
                ),
            )
        },
        confirmButton = { TextButton(onClick = { onPick(st.hour * 60 + st.minute) }) { Text("Set", color = C.primary) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = C.ink2) } },
    )
}

// ---------------------------------------------------------------- payment alerts

@Composable
fun AlertsPage(
    nudges: Boolean,
    hasReceiveSms: Boolean,
    hasPostNotifications: Boolean,
    pad: PaddingValues,
    onBack: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onAllow: () -> Unit,
) {
    val permsOk = hasReceiveSms && hasPostNotifications
    SettingsPage("Payment alerts", pad, onBack, intro = "A nudge the moment money leaves your account.") {
        item {
            RowsCard {
                SwitchRow("Alert after every payment", null, nudges, { on -> onToggle(on); if (on && !permsOk) onAllow() })
            }
        }
        if (nudges && !permsOk) item {
            Callout(
                "Not working yet", "Needs two permissions.",
                action = "Allow", onAction = onAllow,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        item { GroupLabel("Preview") }
        item {
            AppCard(padding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Spend Probe · now", style = MaterialTheme.typography.bodySmall, color = C.ink3)
                    Text("₹349 spent · Swiggy", style = MaterialTheme.typography.titleMedium.merge(Tnum), color = C.ink)
                    Text("₹380 left for today", style = MaterialTheme.typography.bodyMedium.merge(Tnum), color = C.ink2)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- accounts & SIMs

@Composable
fun AccountsPage(
    s: UiState,
    pad: PaddingValues,
    onBack: () -> Unit,
    onSaveAccounts: (String) -> Unit,
    onSaveSelfPayees: (String) -> Unit,
    onToggleSim: (Int) -> Unit,
    onSetDays: (Int) -> Unit,
    onScan: () -> Unit,
    onAllowPhone: () -> Unit,
) {
    var accounts by rememberSaveable(s.myAccounts) { mutableStateOf(s.myAccounts) }
    var payees by rememberSaveable(s.selfPayees) { mutableStateOf(s.selfPayees) }
    SettingsPage("Accounts & SIMs", pad, onBack, intro = "Transfers between your own accounts aren't spending.") {
        item {
            AppCard(padding = 16.dp) {
                Field(
                    "Your account and card digits", accounts, { accounts = it }, placeholder = "1234, 5678",
                    hint = "Alerts for other accounts are ignored",
                )
                SaveRow(changed = accounts.trim() != s.myAccounts) { onSaveAccounts(accounts) }
                Spacer(Modifier.height(6.dp))
                Field(
                    "Your names and UPI IDs", payees, { payees = it }, placeholder = "As banks print them, comma-separated",
                    hint = "Payments to these are own transfers", singleLine = false,
                )
                SaveRow(changed = payees.trim() != s.selfPayees) { onSaveSelfPayees(payees) }
            }
        }
        item { GroupLabel("SIMs to read") }
        item {
            RowsCard {
                if (!s.hasPhone) {
                    SettingsRow("SIM list not allowed", null, onClick = onAllowPhone, trailing = { AccentButton("Allow", onAllowPhone) })
                    RowDivider()
                }
                val buckets = s.sims.map { it.subId to it.label } + (SimRepo.UNKNOWN_SIM to "Old or unknown SIM")
                buckets.forEachIndexed { i, (id, label) ->
                    if (i > 0) RowDivider()
                    CheckRow(label, null, id in s.selectedSims) { onToggleSim(id) }
                }
            }
            Hint(if (s.selectedSims.isEmpty()) "None ticked: every SIM is read." else "Only ticked SIMs are read.")
        }
        item { GroupLabel("How far back to read") }
        item {
            Segmented(
                listOf(30 to "1 mo", 90 to "3 mo", 180 to "6 mo", 365 to "1 yr"),
                selected = s.scanDays, onSelect = onSetDays,
            )
            Spacer(Modifier.height(12.dp))
            GhostButton(if (s.scanning) "Reading SMS…" else "Read SMS again", Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                if (s.hasSms && !s.scanning) onScan()
            }
        }
    }
}

@Composable
private fun SaveRow(changed: Boolean, onSave: () -> Unit) {
    if (!changed) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { AccentButton("Save", onSave) }
}

// ---------------------------------------------------------------- permissions

@Composable
fun PermissionsPage(s: UiState, pad: PaddingValues, onBack: () -> Unit, perms: PermissionActions) {
    SettingsPage("Permissions", pad, onBack, intro = "All read-only. Change them any time in Android settings.") {
        item {
            RowsCard {
                PermRow("Read bank SMS", "Required to find payments", s.hasSms, "Allow", perms.requestSms, required = true)
                RowDivider()
                PermRow("Notifications", "Reminders and payment alerts", s.hasPostNotifications, "Allow", perms.requestPostNotifications)
                RowDivider()
                PermRow("Watch for new SMS", "Instant payment alerts", s.hasReceiveSms, "Allow", perms.requestNudgePermissions)
                RowDivider()
                PermRow("List SIM cards", "Choose which SIM counts", s.hasPhone, "Allow", perms.requestPhone)
            }
        }
        item { GroupLabel("Optional") }
        item {
            RowsCard {
                PermRow("Notification access", "Compare UPI app alerts with SMS", s.listenerEnabled, "Open", perms.openListenerSettings)
                RowDivider()
                PermRow("Battery", "Keep the notification log running", null, "Open", perms.openBatterySettings)
            }
        }
    }
}

/** Title + reason; right side = "Allowed" mark or an action. [granted] null = unknown (opens a system page). */
@Composable
private fun PermRow(title: String, body: String, granted: Boolean?, action: String, onAction: () -> Unit, required: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = C.ink)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = C.ink2)
        }
        Spacer(Modifier.width(12.dp))
        when (granted) {
            true -> StatusMark(StatusLevel.GOOD, "Allowed")
            else -> if (required) AccentButton(action, onAction) else OutlineButton(action, onAction)
        }
    }
}

// ---------------------------------------------------------------- data & diagnostics

@Composable
fun DataPage(s: UiState, pad: PaddingValues, onBack: () -> Unit, onOpen: (MorePage) -> Unit, onScan: () -> Unit, onExport: () -> Unit) {
    SettingsPage("Data & diagnostics", pad, onBack, intro = "Check what was read from your SMS.") {
        item {
            AppCard(padding = 16.dp) {
                Row {
                    Stat("%,d".format(s.scannedCount), "messages", Modifier.weight(1f))
                    Stat("%,d".format(s.totals.count), "transactions", Modifier.weight(1f))
                    Stat(s.gaps.count { it.unexplained < 0 }.toString(), "balance gaps", Modifier.weight(1f))
                }
                Text("Last ${s.scanDays} days", style = MaterialTheme.typography.bodySmall, color = C.ink3)
            }
            Spacer(Modifier.height(12.dp))
            GhostButton(if (s.scanning) "Reading SMS…" else "Read SMS again", Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                if (s.hasSms && !s.scanning) onScan()
            }
        }
        item { GroupGap() }
        item {
            RowsCard {
                SettingsRow("SMS log", "Every message, and why some were skipped", onClick = { onOpen(MorePage.SMS_LOG) })
                RowDivider()
                SettingsRow("Senders", "Choose which senders are your banks", onClick = { onOpen(MorePage.SENDERS) })
                RowDivider()
                SettingsRow("Notification log", "${s.notifs.size} payment notifications", onClick = { onOpen(MorePage.NOTIF_LOG) })
                RowDivider()
                SettingsRow("Export CSV", s.message ?: "Saves to Downloads", onClick = onExport, trailing = {})
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge.merge(Tnum), color = C.ink)
        Text(label, style = MaterialTheme.typography.bodySmall, color = C.ink2)
    }
}

// ---------------------------------------------------------------- about

@Composable
fun AboutPage(pad: PaddingValues, onBack: () -> Unit) {
    SettingsPage("About & privacy", pad, onBack, intro = "Turns your bank SMS into a daily picture of your spending.") {
        item {
            RowsCard {
                AboutPoint("Stays on this phone", "No account, no cloud, no internet access.")
                RowDivider()
                AboutPoint("Read-only", "Never sends, deletes or changes a message.")
                RowDivider()
                AboutPoint("Never touches your bank", "Can't open banking or UPI apps, or move money.")
                RowDivider()
                AboutPoint("Your data, your files", "Export to CSV any time.")
            }
        }
    }
}

@Composable
private fun AboutPoint(title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = C.ink)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = C.ink2)
    }
}
