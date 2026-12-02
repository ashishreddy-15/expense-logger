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
import dev.expenselogger.probe.ui.more.AlertsPage
import dev.expenselogger.probe.ui.more.BudgetPage
import dev.expenselogger.probe.ui.more.CategoriesPage
import dev.expenselogger.probe.ui.more.CategoryEditPage
import dev.expenselogger.probe.ui.more.DataPage
import dev.expenselogger.probe.ui.more.MoreHome
import dev.expenselogger.probe.ui.more.PermissionsPage
import dev.expenselogger.probe.ui.more.RemindersPage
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

    private val home: @Composable () -> Unit = { MoreHome(state, PaddingValues(), {}, {}, {}) }
    @Test fun homeLight() = shot("more-home-light", content = home)
    @Test fun homeDark() = shot("more-home-dark", dark = true, content = home)
    @Test fun homeNoSms() = shot("more-home-nosms-light") {
        MoreHome(state.copy(hasSms = false, budget = state.budget.copy(monthlyBudget = null)), PaddingValues(), {}, {}, {})
    }

    private val budget: @Composable () -> Unit = { BudgetPage(state.budget, PaddingValues(), {}, {}, today = SampleData.now.toLocalDate()) }
    @Test fun budgetLight() = shot("more-budget-light", content = budget)
    @Test fun budgetDark() = shot("more-budget-dark", dark = true, content = budget)

    private val categories: @Composable () -> Unit = { CategoriesPage(state.categories, PaddingValues(), {}, {}) }
    @Test fun categoriesLight() = shot("more-categories-light", content = categories)
    @Test fun categoriesDark() = shot("more-categories-dark", dark = true, content = categories)

    private val categoryEdit: @Composable () -> Unit = { CategoryEditPage(state.categories.first { it.id == "food" }, PaddingValues(), {}, {}) }
    @Test fun categoryEditLight() = shot("more-category-edit-light", content = categoryEdit)
    @Test fun categoryEditDark() = shot("more-category-edit-dark", dark = true, content = categoryEdit)
    @Test fun categoryNew() = shot("more-category-new-light") { CategoryEditPage(null, PaddingValues(), {}, {}) }

    @Test fun remindersLight() = shot("more-reminders-light") {
        RemindersPage(state.reminders, hasPostNotifications = false, PaddingValues(), {}, {}, {})
    }
    @Test fun remindersDark() = shot("more-reminders-dark", dark = true) {
        RemindersPage(state.reminders, hasPostNotifications = true, PaddingValues(), {}, {}, {})
    }

    @Test fun alertsLight() = shot("more-alerts-light") { AlertsPage(true, false, false, PaddingValues(), {}, {}, {}) }
    @Test fun alertsDark() = shot("more-alerts-dark", dark = true) { AlertsPage(true, true, true, PaddingValues(), {}, {}, {}) }

    private val accounts: @Composable () -> Unit = { AccountsPage(state, PaddingValues(), {}, {}, {}, {}, {}, {}, {}) }
    @Test fun accountsLight() = shot("more-accounts-light", content = accounts)
    @Test fun accountsDark() = shot("more-accounts-dark", dark = true, content = accounts)

    private val permissions: @Composable () -> Unit = { PermissionsPage(state, PaddingValues(), {}, perms) }
    @Test fun permissionsLight() = shot("more-permissions-light", content = permissions)
    @Test fun permissionsDark() = shot("more-permissions-dark", dark = true, content = permissions)

    private val data: @Composable () -> Unit = { DataPage(state, PaddingValues(), {}, {}, {}, {}) }
    @Test fun dataLight() = shot("more-data-light", content = data)
    @Test fun dataDark() = shot("more-data-dark", dark = true, content = data)

    private val about: @Composable () -> Unit = { AboutPage(PaddingValues(), {}) }
    @Test fun aboutLight() = shot("more-about-light", content = about)
    @Test fun aboutDark() = shot("more-about-dark", dark = true, content = about)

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
