package dev.expenselogger.probe.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import com.github.takahirom.roborazzi.captureRoboImage
import dev.expenselogger.probe.data.ReminderSettings
import dev.expenselogger.probe.data.RawSms
import dev.expenselogger.probe.data.Sim
import dev.expenselogger.probe.data.SmsRow
import dev.expenselogger.probe.parser.ParserConfig
import dev.expenselogger.probe.parser.Senders
import dev.expenselogger.probe.parser.TransactionParser
import dev.expenselogger.probe.ui.more.AboutPage
import dev.expenselogger.probe.ui.more.AccountsPage
import dev.expenselogger.probe.ui.more.AdvancedPage
import dev.expenselogger.probe.ui.more.BillsPage
import dev.expenselogger.probe.ui.more.BudgetPage
import dev.expenselogger.probe.ui.more.CategoriesPage
import dev.expenselogger.probe.ui.more.CategoryEditPage
import dev.expenselogger.probe.ui.more.HowItWorksPage
import dev.expenselogger.probe.ui.more.MoreHome
import dev.expenselogger.probe.ui.more.PermissionsPage
import dev.expenselogger.probe.ui.more.NotCountedPage
import dev.expenselogger.probe.data.IgnorePattern
import dev.expenselogger.probe.parser.Fingerprint
import dev.expenselogger.probe.parser.IgnoreReason
import dev.expenselogger.probe.parser.ParseResult
import dev.expenselogger.probe.parser.TxnKind
import dev.expenselogger.probe.ui.more.NotificationsPage
import dev.expenselogger.probe.ui.more.ScanPage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders Settings and its sub-pages with SYNTHETIC data to build/screenshots/ for a visual check. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h800dp-xhdpi")
class MoreScreenshotTest {

    private val state: UiState by lazy {
        val base = SampleData.state()
        base.copy(
            categories = base.categories.map { if (it.id == "travel" || it.id == "education") it.copy(hidden = true) else it },
            sims = listOf(Sim(1, "Airtel: +91 98xxx"), Sim(2, "Jio: +91 70xxx")),
            selectedSims = setOf(1),
            myAccounts = "1234, 9012",
            selfPayees = "ASHA RAO, asha@okaxis",
            senders = List(14) { SenderStat("VM-BANK$it-S", dev.expenselogger.probe.parser.HeaderCategory.TRANSACTIONAL, 10, 5, true) },
            scannedCount = 1240,
            totals = Totals(spent = 84_120.0, count = 312),
            hasPostNotifications = false,
            hasReceiveSms = false,
            nudges = false,
            reminders = ReminderSettings(dailyReview = true, dailyReviewAt = 21 * 60 + 30, weeklyRecap = true),
        )
    }

    private val perms = PermissionActions({}, {}, {}, {}, {}, {})

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        captureRoboImage("build/screenshots/$name.png") { AppTheme(dark = dark) { content() } }
    }

    private val home: @Composable () -> Unit = { MoreHome(state.copy(hasPostNotifications = true), PaddingValues(), {}, {}, {}) }
    @Test fun homeLight() = shot("more-home-light", content = home)
    @Test fun homeDark() = shot("more-home-dark", dark = true, content = home)
    @Test fun homeAccounts() = shot("more-home-accounts-dark", dark = true) {
        MoreHome(accountsState.copy(hasPostNotifications = true), PaddingValues(), {}, {}, {})
    }
    @Test fun homeNotifOff() = shot("more-home-notif-light") { MoreHome(state, PaddingValues(), {}, {}, {}) }
    @Test fun homeNoSms() = shot("more-home-nosms-light") {
        MoreHome(state.copy(hasSms = false, budget = state.budget.copy(monthlyBudget = null)), PaddingValues(), {}, {}, {})
    }

    @Test fun advancedLight() = shot("more-advanced-light") { AdvancedPage(state, PaddingValues(), {}, {}) }
    @Test fun advancedDark() = shot("more-advanced-dark", dark = true) { AdvancedPage(state, PaddingValues(), {}, {}) }
    @Test fun advancedAccounts() = shot("more-advanced-accounts-dark", dark = true) { AdvancedPage(accountsState, PaddingValues(), {}, {}) }

    private val budget: @Composable () -> Unit = { BudgetPage(state.budget, PaddingValues(), {}, {}, today = SampleData.now.toLocalDate()) }
    @Test fun budgetLight() = shot("more-budget-light", content = budget)
    @Test fun budgetDark() = shot("more-budget-dark", dark = true, content = budget)

    private val billsState: UiState by lazy {
        val base = SampleData.state()
        val t = SampleData.nowMillis
        fun ev(day: Int, amt: Double, payee: String) = dev.expenselogger.probe.insights.SpendEvent(
            java.time.LocalDate.of(2026, 12, day).atTime(10, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), amt, payee)
        val cs = listOf(
            dev.expenselogger.probe.insights.Commitment("SHARMA PROPERTIES", "SHARMA PROPERTIES", 15_000.0),
            dev.expenselogger.probe.insights.Commitment("ACT FIBERNET", "ACT FIBERNET", 999.0),
        )
        val events = listOf(ev(1, 15_000.0, "SHARMA PROPERTIES"), ev(18, 999.0, "ACT FIBERNET").copy(timeMillis = java.time.LocalDate.of(2026, 11, 18).atTime(10, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()))
        val pay = dev.expenselogger.probe.ledger.Payment("sms:1", events[0].timeMillis, 15_000.0, "SHARMA PROPERTIES", null, dev.expenselogger.probe.ledger.PaymentSource.SMS, "rent", null, null, null, isNeed = true, isBill = true)
        val report = dev.expenselogger.probe.insights.Insights.report(events, base.budget.copy(monthlyBudget = 45_000.0), t, java.time.ZoneId.systemDefault(), cs)
        base.copy(commitments = cs, report = report, budget = base.budget.copy(monthlyBudget = 45_000.0), payments = listOf(pay))
    }
    private val suggestedState: UiState by lazy {
        val b = billsState
        val ci = dev.expenselogger.probe.insights.CommitmentKind.SAVING
        b.copy(
            commitments = b.commitments + dev.expenselogger.probe.insights.Commitment("SIP MUTUAL FUND", "SIP MUTUAL FUND", 10_000.0, ci),
            suggestions = listOf(
                dev.expenselogger.probe.insights.Suggestion("ACT FIBERNET 2", "ACT FIBERNET", 999.0, dev.expenselogger.probe.insights.CommitmentKind.BILL, 3, 18),
                dev.expenselogger.probe.insights.Suggestion("GROWW", "GROWW", 5_000.0, ci, 4, 5),
            ),
        )
    }
    private val bills: @Composable () -> Unit = { BillsPage(suggestedState, PaddingValues(), {}, { _, _ -> }, {}) }
    @Test fun billsLight() = shot("more-bills-light", content = bills)
    @Test fun billsDark() = shot("more-bills-dark", dark = true, content = bills)
    @Test fun billsSavings() = shot("more-bills-savings-light") {
        BillsPage(suggestedState.copy(suggestions = emptyList(), report = suggestedState.report!!.copy(bills = emptyList())), PaddingValues(), {}, { _, _ -> }, {})
    }
    @Test fun billsEmpty() = shot("more-bills-empty-light") { BillsPage(state.copy(report = state.report!!.copy(bills = emptyList())), PaddingValues(), {}, { _, _ -> }, {}) }
    @Test fun budgetWithBills() = shot("more-budget-bills-light") { BudgetPage(billsState.budget, PaddingValues(), {}, {}, today = SampleData.now.toLocalDate(), billsSetAside = 15_999.0, suggestedCount = 2) }

    private val categories: @Composable () -> Unit = { CategoriesPage(state.categories, PaddingValues(), {}, {}) }
    @Test fun categoriesLight() = shot("more-categories-light", content = categories)
    @Test fun categoriesDark() = shot("more-categories-dark", dark = true, content = categories)

    private val categoryEdit: @Composable () -> Unit = { CategoryEditPage(state.categories.first { it.id == "food" }, PaddingValues(), {}, {}) }
    @Test fun categoryEditLight() = shot("more-category-edit-light", content = categoryEdit)
    @Test fun categoryEditDark() = shot("more-category-edit-dark", dark = true, content = categoryEdit)
    @Test fun categoryNew() = shot("more-category-new-light") { CategoryEditPage(null, PaddingValues(), {}, {}) }

    @Test fun notificationsLight() = shot("more-notifications-light") {
        NotificationsPage(state.copy(nudges = true), PaddingValues(), {}, {}, {}, {}, {})
    }
    @Test fun notificationsDark() = shot("more-notifications-dark", dark = true) {
        NotificationsPage(state.copy(nudges = true, hasPostNotifications = true, hasReceiveSms = true), PaddingValues(), {}, {}, {}, {}, {})
    }

    /** Synthetic SMS: an HDFC account, an ICICI card, and an SBI account that isn't listed yet. */
    private fun accountRows(): List<SmsRow> {
        val cfg = ParserConfig(myAccounts = setOf("1234", "9012"))
        val t = SampleData.nowMillis
        return listOf(
            "VM-HDFCBK-S" to "Rs.349.00 debited from A/c XX1234 on 14-12-26 to VPA swiggy@icici (UPI Ref No 434512345678). -HDFC Bank",
            "JD-ICICIT-S" to "INR 1,299.00 spent using ICICI Bank Card XX9012 on 14-Dec-26 on MYNTRA. Avl Limit: INR 88,701.00.",
            "AX-SBIINB-S" to "Your A/C XXXXX5678 Debited INR 640.00 on 13/12/26 -Transferred to MR RAVI KUMAR. Avl Balance INR 12,340.00-SBI",
            "AX-SBIINB-S" to "Your A/C XXXXX5678 Debited INR 120.00 on 12/12/26 -Transferred to CHAI POINT. Avl Balance INR 12,980.00-SBI",
            // A debit card of the HDFC account: its balance follows on from the account's.
            "VM-HDFCBK-S" to "Rs.200.00 spent on HDFC Bank Debit Card XX4321 at AMAZON on 2026-12-12:10:00:00. Avl Bal Rs.9,800.00 -HDFC Bank",
            "VM-HDFCBK-S" to "Rs.500.00 debited from A/c XX1234 on 12-12-26 to VPA shop@okhdfc (UPI Ref No 434500000001). Avl Bal Rs.10,000.00 -HDFC Bank",
        ).mapIndexed { i, (addr, body) ->
            SmsRow(RawSms(100L + i, addr, body, t - i * 3_600_000L, 1), 1, Senders.classify(addr), TransactionParser.parseSms(addr, body, cfg))
        }
    }
    private val accountsState get() = state.copy(rows = accountRows(), accountNames = mapOf("1234" to "HDFC Salary"))
    private val accounts: @Composable () -> Unit = { AccountsPage(accountsState, vm, PaddingValues(), {}, {}) }
    @Test fun accountsLight() = shot("more-accounts-light", content = accounts)
    @Test fun accountsDark() = shot("more-accounts-dark", dark = true, content = accounts)

    private val vm get() = ProbeViewModel(androidx.test.core.app.ApplicationProvider.getApplicationContext())
    private val notCounted: @Composable () -> Unit = { NotCountedPage(state, vm, PaddingValues(), {}, {}) }
    @Test fun notCountedLight() = shot("more-notcounted-light", content = notCounted)
    @Test fun notCountedDark() = shot("more-notcounted-dark", dark = true, content = notCounted)
    @Test fun notCountedFilled() = shot("more-notcounted-filled-light") {
        val autopay = "AutoPay Alert! Your HDFC Bank Credit Card 1111 bill Total Amt: Rs.3044 will be deducted from your A/C 2222 on 05/DEC/2026. Ignore if paid"
        val chai = "Rs 20.00 spent on HDFC Bank Card 9876 at CHAI POINT on 01-12-26."
        val now = System.currentTimeMillis()
        fun row(id: Long, body: String, r: IgnoreReason, ago: Long) =
            SmsRow(RawSms(id, "JD-HDFCBK-S", body, now - ago, -1), -1, Senders.classify("JD-HDFCBK-S"), ParseResult.Ignored(r))
        val sipBody = "Rs.5000.00 debited from A/c XX1234 on 03-12-26 to VPA groww@icici (UPI Ref No 434500000777). Avl Bal Rs.10,000.00 -HDFC Bank"
        val sip = TransactionParser.parseSms("VM-HDFCBK-S", sipBody, dev.expenselogger.probe.parser.ParserConfig()) as ParseResult.Transaction
        val saved = SmsRow(RawSms(3, "VM-HDFCBK-S", sipBody, now - 2 * 86_400_000L, -1), -1, Senders.classify("VM-HDFCBK-S"), sip.copy(kind = TxnKind.INVESTMENT))
        val st = state.copy(
            savingPayees = listOf("groww"),
            rows = listOf(
                saved,
                row(1, autopay, IgnoreReason.YOU_MARKED_NOT_PAYMENT, 3_600_000),
                row(2, chai, IgnoreReason.DUPLICATE, 86_400_000),
            ),
            ignorePatterns = listOf(IgnorePattern(Fingerprint.of("HDFCBK", autopay), "HDFCBK", autopay, now)),
        )
        NotCountedPage(st, vm, PaddingValues(), {}, {})
    }

    private val scan: @Composable () -> Unit = { ScanPage(state, PaddingValues(), {}, {}, {}) }
    @Test fun scanLight() = shot("more-scan-light", content = scan)
    @Test fun scanDark() = shot("more-scan-dark", dark = true, content = scan)

    private val permissions: @Composable () -> Unit = { PermissionsPage(state, PaddingValues(), {}, perms) }
    @Test fun permissionsLight() = shot("more-permissions-light", content = permissions)
    @Test fun permissionsDark() = shot("more-permissions-dark", dark = true, content = permissions)

    private val about: @Composable () -> Unit = { AboutPage(state, PaddingValues(), {}, {}) }
    @Test fun aboutLight() = shot("more-about-light", content = about)
    @Test fun aboutDark() = shot("more-about-dark", dark = true, content = about)
    @Test fun howItWorksDark() = shot("more-how-it-works-dark", dark = true) { HowItWorksPage(PaddingValues()) {} }

    /** A few SYNTHETIC bank SMS run through the real parser. */
    private fun smsRows(): List<SmsRow> {
        val cfg = ParserConfig(myAccounts = setOf("1234"))
        val t = SampleData.nowMillis
        return listOf(
            Triple("VM-HDFCBK-S", "Rs.349.00 debited from A/c XX1234 on 14-12-26 to VPA swiggy@icici (UPI Ref No 434512345678). Not you? Call 18002586161 -HDFC Bank", 1L),
            Triple("AD-HDFCBK-S", "Rs.25000.00 credited to A/c XX1234 on 01-12-26 by NEFT from ACME PVT LTD. Avl Bal Rs.41,230.50 -HDFC Bank", 2L),
            Triple("JD-ICICIT-S", "INR 1,299.00 spent using ICICI Bank Card XX1234 on 14-Dec-26 on MYNTRA. Avl Limit: INR 88,701.00. If not you, call 1800 2662/SMS BLOCK 1234 to 9215676766.", 3L),
            Triple("VM-HDFCBK-S", "123456 is your OTP for txn of Rs.499.00 at AMAZON on HDFC Bank card ending 1234. Do not share OTP for security reasons.", 4L),
        ).map { (addr, body, id) ->
            SmsRow(RawSms(id, addr, body, t - id * 3_600_000, 1), 1, Senders.classify(addr), TransactionParser.parseSms(addr, body, cfg))
        }
    }

    private val smsLog: @Composable () -> Unit = { SmsLogPage(state.copy(rows = smsRows()), PaddingValues(), {}, {}, {}, {}) }
    @Test fun smsLogLight() = shot("more-smslog-light", content = smsLog)
    @Test fun smsLogDark() = shot("more-smslog-dark", dark = true, content = smsLog)
}
