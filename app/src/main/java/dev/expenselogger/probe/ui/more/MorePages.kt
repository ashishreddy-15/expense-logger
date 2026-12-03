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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.SyncAlt
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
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
    HOME(null), BUDGET("HOME"), CATEGORIES("HOME"), CATEGORY_EDIT("CATEGORIES"), NOTIFICATIONS("HOME"),
    ACCOUNTS("HOME"), NOT_COUNTED("HOME"), SENDERS("HOME"), SCAN("HOME"), SMS_LOG("HOME"),
    ABOUT("HOME"), PERMISSIONS("ABOUT"), NOTIF_LOG("ABOUT");

    val parent: MorePage get() = parentName?.let { valueOf(it) } ?: HOME

    /** 0 for HOME, 1 for its pages, 2 below that: decides which way a transition slides. */
    val depth: Int get() = if (this == HOME) 0 else parent.depth + 1
}

// ---------------------------------------------------------------- home

@Composable
fun MoreHome(
    s: UiState,
    pad: PaddingValues,
    onOpen: (MorePage) -> Unit,
    onAllowSms: () -> Unit,
    onClose: () -> Unit,
    onAllowNotifications: () -> Unit = {},
) {
    val r = s.reminders
    val remindersOn = r.dailyReview || r.weeklyRecap
    val notifBlocked = (remindersOn || s.nudges) && !s.hasPostNotifications
    // Settings is a bottom-bar tab: no back arrow (system back returns to Today).
    SettingsPage(
        "Settings", pad, onBack = null, bottomPadding = 8.dp,
    ) {
        if (!s.hasSms) item {
            Callout(
                "SMS access is off", "Needed to find payments. Read-only.",
                action = "Allow", onAction = onAllowSms,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        } else if (notifBlocked) item {
            Callout(
                "Notifications are off", "Reminders and alerts can't show yet.",
                action = "Allow", onAction = onAllowNotifications,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        item {
            RowsCard {
                val b = s.budget
                SettingsRow(
                    "Budget",
                    b.monthlyBudget?.let { "${money(it)} a month · starts ${ordinal(b.periodStartDay)}" } ?: "Not set",
                    onClick = { onOpen(MorePage.BUDGET) }, icon = Icons.Outlined.AccountBalanceWallet,
                )
                RowDivider()
                val visible = s.categories.count { !it.hidden }
                val limits = s.categories.count { !it.hidden && (it.monthlyLimit ?: 0.0) > 0 }
                SettingsRow(
                    "Categories",
                    "$visible shown" + if (limits > 0) " · $limits with a limit" else "",
                    onClick = { onOpen(MorePage.CATEGORIES) }, icon = Icons.Outlined.Category,
                )
                RowDivider()
                val parts = buildList {
                    if (r.dailyReview) add("Check-in ${clock(r.dailyReviewAt)}")
                    if (r.weeklyRecap) add(if (isEmpty()) "Weekly recap" else "recap")
                    if (s.nudges) add("alerts on")
                }
                SettingsRow(
                    "Notifications",
                    if (parts.isEmpty()) "Off" else parts.joinToString(" · "),
                    onClick = { onOpen(MorePage.NOTIFICATIONS) }, icon = Icons.Outlined.NotificationsNone,
                )
            }
        }
        item { GroupLabel("What counts as spending") }
        item {
            RowsCard {
                val accounts = s.myAccounts.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                val sims = if (s.selectedSims.isEmpty()) "all SIMs" else "${s.selectedSims.size} SIM" + if (s.selectedSims.size > 1) "s" else ""
                SettingsRow(
                    "Accounts & SIMs",
                    (if (accounts.isEmpty()) "No accounts" else accounts.joinToString(", ") { "…$it" }) + " · $sims",
                    onClick = { onOpen(MorePage.ACCOUNTS) }, icon = Icons.Outlined.CreditCard,
                )
                RowDivider()
                SettingsRow(
                    "Own transfers & ignored",
                    notCountedSummary(s),
                    onClick = { onOpen(MorePage.NOT_COUNTED) }, icon = Icons.Outlined.SyncAlt,
                )
                RowDivider()
                val senders = s.senders.count { it.inBankList }
                SettingsRow(
                    "Bank senders",
                    if (senders == 0) "None yet" else "$senders sender" + if (senders > 1) "s" else "",
                    onClick = { onOpen(MorePage.SENDERS) }, icon = Icons.Outlined.AccountBalance,
                )
            }
        }
        item { GroupLabel("Messages") }
        item {
            RowsCard {
                SettingsRow(
                    "Scan period",
                    "Last ${s.scanDays} days" + if (s.scannedCount > 0) " · %,d read".format(s.scannedCount) else "",
                    onClick = { onOpen(MorePage.SCAN) }, icon = Icons.Outlined.History,
                )
                RowDivider()
                SettingsRow("Message log", "Every SMS, and why some were skipped", onClick = { onOpen(MorePage.SMS_LOG) }, icon = Icons.Outlined.Sms)
            }
        }
        // A labelled row, not a bare icon: it also holds Permissions and the notification log.
        // On shorter phones this last row may need a small scroll.
        item { GroupGap() }
        item {
            RowsCard {
                SettingsRow(
                    "About & privacy", "Permissions, notification log",
                    onClick = { onOpen(MorePage.ABOUT) }, icon = Icons.Outlined.PrivacyTip,
                )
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
            PrimaryButton(if (changed) "Save" else "Saved", enabled = changed && dayOk, icon = Icons.Filled.Check) { onSave(edited) }
        }
    }
}

// ---------------------------------------------------------------- categories

@Composable
fun CategoriesPage(categories: List<Category>, pad: PaddingValues, onBack: () -> Unit, onEdit: (Category?) -> Unit) {
    SettingsPage(
        "Categories", pad, onBack,
        intro = "Needs keep life running. Wants are choices.",
        trailing = {
            TonalAction("Add", { onEdit(null) }, Modifier.padding(end = 12.dp), icon = Icons.Filled.Add)
        },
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
            PrimaryButton(if (category == null) "Add category" else "Save", enabled = name.isNotBlank(), icon = Icons.Filled.Check) {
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

// ---------------------------------------------------------------- notifications

@Composable
fun NotificationsPage(
    s: UiState,
    pad: PaddingValues,
    onBack: () -> Unit,
    onChangeReminders: (ReminderSettings) -> Unit,
    onToggleAlerts: (Boolean) -> Unit,
    onAllowNotifications: () -> Unit,
    onAllowAlerts: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    val r = s.reminders
    val alertPermsOk = s.hasReceiveSms && s.hasPostNotifications
    SettingsPage("Notifications", pad, onBack, intro = "A minute a day keeps spending in check.") {
        if (s.nudges && !alertPermsOk) item {
            Callout(
                "Alerts not working yet", "Needs two permissions.",
                action = "Allow", onAction = onAllowAlerts,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        } else if ((r.dailyReview || r.weeklyRecap) && !s.hasPostNotifications) item {
            Callout(
                "Notifications are off", "Reminders can't show yet.",
                action = "Allow", onAction = onAllowNotifications,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }
        item {
            RowsCard {
                SwitchRow("Evening check-in", "Sort and rate today's payments", r.dailyReview, { onChangeReminders(r.copy(dailyReview = it)) })
                if (r.dailyReview) {
                    RowDivider()
                    SettingsRow("Time", clock(r.dailyReviewAt), onClick = { picking = true }, icon = Icons.Outlined.Schedule)
                }
                RowDivider()
                SwitchRow("Weekly recap", "Sundays at ${clock(r.dailyReviewAt)}", r.weeklyRecap, { onChangeReminders(r.copy(weeklyRecap = it)) })
            }
        }
        item { GroupLabel("Payments") }
        item {
            RowsCard {
                SwitchRow(
                    "Alert after every payment", "A nudge the moment money leaves", s.nudges,
                    { on -> onToggleAlerts(on); if (on && !alertPermsOk) onAllowAlerts() },
                )
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
        item { NotificationPreview() }
    }
    if (picking) {
        TimeDialog(
            title = "Evening check-in",
            initialMinutes = r.dailyReviewAt,
            onDismiss = { picking = false },
            onPick = { m -> onChangeReminders(r.copy(dailyReviewAt = m)); picking = false },
        )
    }
}

/**
 * A picture of the payment alert, drawn like a real Android notification on a tinted stage.
 * Not interactive: no click, no ripple.
 */
@Composable
private fun NotificationPreview() {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(28.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("EXAMPLE OF AN ALERT", style = MaterialTheme.typography.labelMedium, color = C.ink2, letterSpacing = 1.sp)
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest, tonalElevation = 0.dp) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(20.dp).background(C.primary, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.CurrencyRupee, null, Modifier.size(13.dp), tint = C.onPrimary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("Spend Probe · now", style = MaterialTheme.typography.labelMedium, color = C.ink2)
                }
                Text("₹349 spent · Swiggy", style = MaterialTheme.typography.titleSmall.merge(Tnum), color = C.ink)
                Text("₹380 left for today", style = MaterialTheme.typography.bodyMedium.merge(Tnum), color = C.ink2)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(title: String, initialMinutes: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val st = rememberTimePickerState(initialHour = initialMinutes / 60, initialMinute = initialMinutes % 60, is24Hour = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(st) },
        confirmButton = { TextButton(onClick = { onPick(st.hour * 60 + st.minute) }) { Text("Set") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---------------------------------------------------------------- accounts & SIMs

@Composable
fun AccountsPage(
    s: UiState,
    pad: PaddingValues,
    onBack: () -> Unit,
    onSaveAccounts: (String) -> Unit,
    onToggleSim: (Int) -> Unit,
    onAllowPhone: () -> Unit,
) {
    var accounts by rememberSaveable(s.myAccounts) { mutableStateOf(s.myAccounts) }
    SettingsPage("Accounts & SIMs", pad, onBack, intro = "Only these accounts and SIMs are read.") {
        item {
            AppCard(padding = 16.dp) {
                Field(
                    "Your account and card digits", accounts, { accounts = it }, placeholder = "1234, 5678",
                    hint = "Alerts for other accounts are ignored",
                )
                SaveRow(changed = accounts.trim() != s.myAccounts) { onSaveAccounts(accounts) }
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
                    CheckRow(label, null, id in s.selectedSims) { onToggleSim(id) }
                }
            }
            Hint(if (s.selectedSims.isEmpty()) "None ticked: every SIM is read." else "Only ticked SIMs are read.")
        }
    }
}

@Composable
internal fun SaveRow(changed: Boolean, onSave: () -> Unit) {
    if (!changed) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { AccentButton("Save", onSave, icon = Icons.Filled.Check) }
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

/** Title + reason; right side = "Allowed" mark or a button. [granted] null = unknown (opens a system page). */
@Composable
private fun PermRow(title: String, body: String, granted: Boolean?, action: String, onAction: () -> Unit, required: Boolean = false) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = { Text(title, color = C.ink) },
        supportingContent = { Text(body) },
        trailingContent = {
            when {
                granted == true -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CheckCircle, null, Modifier.size(18.dp), tint = C.goodText)
                    Spacer(Modifier.width(6.dp))
                    Text("Allowed", style = MaterialTheme.typography.labelLarge, color = C.ink)
                }
                required -> AccentButton(action, onAction)
                else -> TonalAction(action, onAction)
            }
        },
    )
}

// ---------------------------------------------------------------- scan period

@Composable
fun ScanPage(s: UiState, pad: PaddingValues, onBack: () -> Unit, onSetDays: (Int) -> Unit, onScan: () -> Unit) {
    SettingsPage("Scan period", pad, onBack, intro = "How far back to read your bank SMS.") {
        item {
            AppCard(padding = 16.dp) {
                Row {
                    Stat("%,d".format(s.scannedCount), "messages", Modifier.weight(1f))
                    Stat("%,d".format(s.totals.count), "transactions", Modifier.weight(1f))
                    Stat(s.gaps.count { it.unexplained < 0 }.toString(), "balance gaps", Modifier.weight(1f))
                }
                Text("Last ${s.scanDays} days", style = MaterialTheme.typography.bodySmall, color = C.ink2)
            }
        }
        item { GroupLabel("How far back to read") }
        item {
            Segmented(
                listOf(30 to "1 mo", 90 to "3 mo", 180 to "6 mo", 365 to "1 yr"),
                selected = s.scanDays, onSelect = onSetDays,
            )
            Hint("Longer takes more time. Then scan again.")
        }
        item {
            Spacer(Modifier.height(24.dp))
            PrimaryButton(if (s.scanning) "Reading SMS…" else "Scan now", enabled = s.hasSms && !s.scanning, icon = Icons.Outlined.Sync) { onScan() }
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

/** What needs attention among the permissions. */
private fun missingPermissions(s: UiState): List<String> = buildList {
    if (!s.hasSms) add("SMS")
    if (!s.hasPostNotifications) add("notifications")
    if (!s.hasPhone) add("SIM list")
}

// ---------------------------------------------------------------- about

@Composable
fun AboutPage(s: UiState, pad: PaddingValues, onBack: () -> Unit, onOpen: (MorePage) -> Unit) {
    SettingsPage("About & privacy", pad, onBack, intro = "Turns your bank SMS into a daily picture of your spending.") {
        item {
            RowsCard {
                AboutPoint(Icons.Outlined.PhoneAndroid, "Stays on this phone", "No account, no cloud, no internet access.")
                RowDivider()
                AboutPoint(Icons.Outlined.Visibility, "Read-only", "Never sends, deletes or changes a message.")
                RowDivider()
                AboutPoint(Icons.Outlined.Lock, "Never touches your bank", "Can't open banking or UPI apps, or move money.")
                RowDivider()
                AboutPoint(Icons.Outlined.FileDownload, "Your data, your files", "Export to CSV any time from the message log.")
            }
        }
        item { GroupLabel("Diagnostics") }
        item {
            RowsCard {
                val missing = missingPermissions(s)
                SettingsRow(
                    "Permissions",
                    if (missing.isEmpty()) "All allowed" else null,
                    onClick = { onOpen(MorePage.PERMISSIONS) }, icon = Icons.Outlined.Info,
                    status = if (missing.isEmpty()) null else StatusLevel.WARNING to "Needs ${missing.joinToString(", ")}",
                )
                RowDivider()
                SettingsRow("Notification log", "${s.notifs.size} payment notifications", onClick = { onOpen(MorePage.NOTIF_LOG) }, icon = Icons.Outlined.NotificationsNone)
            }
        }
    }
}

@Composable
private fun AboutPoint(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, body: String) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(title, color = C.ink) },
        supportingContent = { Text(body) },
    )
}
