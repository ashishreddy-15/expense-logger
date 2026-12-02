package dev.expenselogger.probe.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.expenselogger.probe.ui.more.AboutPage
import dev.expenselogger.probe.ui.more.AccountsPage
import dev.expenselogger.probe.ui.more.AlertsPage
import dev.expenselogger.probe.ui.more.BudgetPage
import dev.expenselogger.probe.ui.more.CategoriesPage
import dev.expenselogger.probe.ui.more.CategoryEditPage
import dev.expenselogger.probe.ui.more.DataPage
import dev.expenselogger.probe.ui.more.MoreHome
import dev.expenselogger.probe.ui.more.MorePage
import dev.expenselogger.probe.ui.more.PermissionsPage
import dev.expenselogger.probe.ui.more.RemindersPage

/**
 * Settings hub with sub-pages (budget, categories, reminders, alerts, accounts, permissions,
 * diagnostics, about). In-screen navigation; system back goes up one level.
 */
@Composable
fun MoreScreen(s: UiState, vm: ProbeViewModel, pad: PaddingValues, perms: PermissionActions, onClose: () -> Unit = {}) {
    var page by rememberSaveable { mutableStateOf(MorePage.HOME) }
    /** Category being edited on CATEGORY_EDIT; null = a new one. */
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val back = { page = page.parent }
    BackHandler(enabled = page != MorePage.HOME) { back() }

    when (page) {
        MorePage.HOME -> MoreHome(s, pad, onOpen = { page = it }, onAllowSms = perms.requestSms, onClose = onClose)
        MorePage.BUDGET -> BudgetPage(s.budget, pad, back, onSave = { vm.setBudget(it); page = MorePage.HOME })
        MorePage.CATEGORIES -> CategoriesPage(s.categories, pad, back, onEdit = { editingId = it?.id; page = MorePage.CATEGORY_EDIT })
        MorePage.CATEGORY_EDIT -> key(editingId) {
            CategoryEditPage(
                s.categories.firstOrNull { it.id == editingId }, pad, back,
                onSave = { vm.upsertCategory(it); page = MorePage.CATEGORIES },
            )
        }
        MorePage.REMINDERS -> RemindersPage(
            s.reminders, s.hasPostNotifications, pad, back,
            onChange = vm::setReminders, onAllowNotifications = perms.requestPostNotifications,
        )
        MorePage.ALERTS -> AlertsPage(
            s.nudges, s.hasReceiveSms, s.hasPostNotifications, pad, back,
            onToggle = vm::setNudges, onAllow = perms.requestNudgePermissions,
        )
        MorePage.ACCOUNTS -> AccountsPage(
            s, pad, back,
            onSaveAccounts = vm::setAccounts, onSaveSelfPayees = vm::setSelfPayees,
            onToggleSim = vm::toggleSim, onSetDays = vm::setDays, onScan = vm::scan, onAllowPhone = perms.requestPhone,
        )
        MorePage.PERMISSIONS -> PermissionsPage(s, pad, back, perms)
        MorePage.DATA -> DataPage(s, pad, back, onOpen = { page = it }, onScan = vm::scan, onExport = vm::export)
        MorePage.SMS_LOG -> SmsLogPage(s, pad, back, onExport = vm::export, onMarkOwn = vm::markOwnTransfer, onUnmarkOwn = vm::unmarkOwnTransfer)
        MorePage.SENDERS -> SendersPage(s, pad, back, onToggle = vm::toggleHeader)
        MorePage.NOTIF_LOG -> NotificationLogPage(
            s, pad, back, onRefresh = vm::loadNotifications, onClear = vm::clearNotifications,
            onOpenListenerSettings = perms.openListenerSettings,
        )
        MorePage.ABOUT -> AboutPage(pad, back)
    }
}
