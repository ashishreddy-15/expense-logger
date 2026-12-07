package dev.expenselogger.probe.ui

import androidx.activity.compose.BackHandler
import dev.expenselogger.probe.insights.CommitmentKind
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.expenselogger.probe.ui.more.AboutPage
import dev.expenselogger.probe.ui.more.AccountsPage
import dev.expenselogger.probe.ui.more.AdvancedPage
import dev.expenselogger.probe.ui.more.BillsPage
import dev.expenselogger.probe.ui.more.BudgetPage
import dev.expenselogger.probe.ui.more.CategoriesPage
import dev.expenselogger.probe.ui.more.CategoryEditPage
import dev.expenselogger.probe.ui.more.HowItWorksPage
import dev.expenselogger.probe.ui.more.MoreHome
import dev.expenselogger.probe.ui.more.MorePage
import dev.expenselogger.probe.ui.more.PermissionsPage
import dev.expenselogger.probe.ui.more.NotCountedPage
import dev.expenselogger.probe.ui.more.NotificationsPage
import dev.expenselogger.probe.ui.more.ScanPage

/**
 * Settings hub with sub-pages (budget, monthly bills, categories, notifications, not counted,
 * scan range, advanced diagnostics, about). In-screen navigation; system back pops the stack.
 */
@Composable
fun MoreScreen(
    s: UiState,
    vm: ProbeViewModel,
    pad: PaddingValues,
    perms: PermissionActions,
    onClose: () -> Unit = {},
    /** Page to open first (e.g. Budget when the Today hero is tapped). */
    initialPage: MorePage = MorePage.HOME,
) {
    var stack by rememberSaveable { mutableStateOf(listOf(initialPage.name)) }
    var forward by remember { mutableStateOf(true) }
    val page = MorePage.valueOf(stack.last())
    /** Category being edited on CATEGORY_EDIT; null = a new one. */
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    // Entered directly on a sub-page (e.g. Budget from Today): back and save return to where we came from.
    val direct = initialPage != MorePage.HOME
    val open: (MorePage) -> Unit = { next -> forward = true; stack = stack + next.name }
    val back: () -> Unit = {
        if (stack.size > 1) { forward = false; stack = stack.dropLast(1) }
        else if (direct) onClose()
        else { forward = false; stack = listOf(MorePage.HOME.name) }
    }
    BackHandler(enabled = stack.size > 1 || page != MorePage.HOME) { back() }

    // Deeper pages slide in from the right; going back slides the other way.
    val slide = sharedAxisX()
    AnimatedContent(
        targetState = page,
        transitionSpec = { slide(forward) },
        label = "settings-page",
    ) { shown ->
    when (shown) {
        MorePage.HOME -> MoreHome(
            s, pad, onOpen = open, onAllowSms = perms.requestSms, onClose = onClose,
            onAllowNotifications = perms.requestPostNotifications,
        )
        MorePage.BUDGET -> BudgetPage(
            s.budget, pad, back, onSave = { vm.setBudget(it); back() },
            billsSetAside = s.report?.billsSetAside ?: s.commitments.filter { it.kind == CommitmentKind.BILL }.sumOf { it.expected },
            onOpenBills = { open(MorePage.BILLS) },
            suggestedCount = s.suggestions.size,
        )
        MorePage.BILLS -> BillsPage(s, pad, back, onSetExpected = vm::setBillExpected, onRemove = vm::removeBill, onAccept = vm::acceptSuggestion, onDismiss = vm::dismissSuggestion)
        MorePage.CATEGORIES -> CategoriesPage(s.categories, pad, back, onEdit = { editingId = it?.id; open(MorePage.CATEGORY_EDIT) })
        MorePage.CATEGORY_EDIT -> key(editingId) {
            CategoryEditPage(
                s.categories.firstOrNull { it.id == editingId }, pad, back,
                onSave = { vm.upsertCategory(it); back() },
            )
        }
        MorePage.NOTIFICATIONS -> NotificationsPage(
            s, pad, back,
            onChangeReminders = vm::setReminders, onToggleAlerts = vm::setNudges,
            onAllowNotifications = perms.requestPostNotifications, onAllowAlerts = perms.requestNudgePermissions,
        )
        MorePage.ADVANCED -> AdvancedPage(s, pad, back, onOpen = open)
        MorePage.ACCOUNTS -> AccountsPage(s, vm, pad, back, onAllowPhone = perms.requestPhone)
        MorePage.NOT_COUNTED -> NotCountedPage(s, vm, pad, back, onOpenLog = { open(MorePage.SMS_LOG) })
        MorePage.SCAN -> ScanPage(s, pad, back, onSetDays = vm::setDays, onScan = vm::scan)
        MorePage.PERMISSIONS -> PermissionsPage(s, pad, back, perms)
        MorePage.SMS_LOG -> SmsLogPage(s, pad, back, onExport = vm::export, onMarkOwn = vm::markOwnTransfer, onUnmarkOwn = vm::unmarkOwnTransfer, onCountAsSpending = vm::countAsSpending)
        MorePage.SENDERS -> SendersPage(s, pad, back, onToggle = vm::toggleHeader)
        MorePage.NOTIF_LOG -> NotificationLogPage(
            s, pad, back, onRefresh = vm::loadNotifications, onClear = vm::clearNotifications,
            onOpenListenerSettings = perms.openListenerSettings,
        )
        MorePage.HOW_IT_WORKS -> HowItWorksPage(pad, back)
        MorePage.ABOUT -> AboutPage(s, pad, back, onOpen = open)
    }
    }
}
