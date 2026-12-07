package dev.expenselogger.probe.data

import android.content.Context
import androidx.core.content.edit
import dev.expenselogger.probe.insights.BudgetSettings
import dev.expenselogger.probe.parser.Senders

/** Small settings store. Everything stays on the phone. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("probe", Context.MODE_PRIVATE)

    /** Selected SIM buckets (subscription ids; [SimRepo.UNKNOWN_SIM] for old/unknown). Empty = all. */
    var selectedSims: Set<Int>
        get() = sp.getStringSet("sims", emptySet())!!.mapNotNull { it.toIntOrNull() }.toSet()
        set(v) = sp.edit { putStringSet("sims", v.map { it.toString() }.toSet()) }

    /** Last digits of your own accounts and cards. */
    var myAccounts: Set<String>
        get() = sp.getStringSet("accounts", emptySet())!!
        set(v) = sp.edit { putStringSet("accounts", v) }

    /** Your names for accounts: last digits -> name ("HDFC Salary"). */
    var accountNames: Map<String, String>
        get() = sp.getStringSet("account_names", emptySet())!!
            .mapNotNull { e -> e.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
        set(v) = sp.edit { putStringSet("account_names", v.map { (k, n) -> "$k=$n" }.toSet()) }

    /** Linked numbers: other number (e.g. a debit card) -> the account it belongs to. */
    var accountAliases: Map<String, String>
        get() = sp.getStringSet("account_aliases", emptySet())!!
            .mapNotNull { e -> e.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
        set(v) = sp.edit { putStringSet("account_aliases", v.map { (k, a) -> "$k=$a" }.toSet()) }

    /** Link suggestions you rejected, as "number>account". */
    var dismissedLinks: Set<String>
        get() = sp.getStringSet("dismissed_links", emptySet())!!
        set(v) = sp.edit { putStringSet("dismissed_links", v) }

    /** Accounts seen in SMS that you said aren't yours (not offered again). */
    var dismissedAccounts: Set<String>
        get() = sp.getStringSet("dismissed_accounts", emptySet())!!
        set(v) = sp.edit { putStringSet("dismissed_accounts", v) }

    /** Payees that are really you (names as banks print them, UPI IDs). Stored normalised. */
    var selfPayees: Set<String>
        get() = sp.getStringSet("self_payees", emptySet())!!
        set(v) = sp.edit { putStringSet("self_payees", v) }

    /** SMS ids you marked as own transfer, and ids you said are NOT own transfers. */
    var ownTransferIds: Set<Long>
        get() = sp.getStringSet("own_ids", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()
        set(v) = sp.edit { putStringSet("own_ids", v.map { it.toString() }.toSet()) }

    var notOwnTransferIds: Set<Long>
        get() = sp.getStringSet("not_own_ids", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()
        set(v) = sp.edit { putStringSet("not_own_ids", v.map { it.toString() }.toSet()) }

    /** Payees you said are savings or investments. Stored normalised. */
    var savingPayees: Set<String>
        get() = sp.getStringSet("saving_payees", emptySet())!!
        set(v) = sp.edit { putStringSet("saving_payees", v) }

    /** SMS ids you marked as saving or investing, and ids you said are NOT. */
    var savingIds: Set<Long>
        get() = sp.getStringSet("saving_ids", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()
        set(v) = sp.edit { putStringSet("saving_ids", v.map { it.toString() }.toSet()) }

    var notSavingIds: Set<Long>
        get() = sp.getStringSet("not_saving_ids", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()
        set(v) = sp.edit { putStringSet("not_saving_ids", v.map { it.toString() }.toSet()) }

    /** Payee keys you said "not a bill / not a SIP" to, so they aren't suggested again. */
    var dismissedSuggestions: Set<String>
        get() = sp.getStringSet("dismissed_suggestions", emptySet())!!
        set(v) = sp.edit { putStringSet("dismissed_suggestions", v) }

    /** Missed-SIP alerts already shown, as "<payeeKey>|<budget month start>", so each shows once. */
    var missedSavingAlerts: Set<String>
        get() = sp.getStringSet("missed_saving_alerts", emptySet())!!
        set(v) = sp.edit { putStringSet("missed_saving_alerts", v) }

    var bankHeaders: Set<String>
        get() = sp.getStringSet("headers", null) ?: Senders.DEFAULT_BANK_HEADERS
        set(v) = sp.edit { putStringSet("headers", v) }

    var scanDays: Int
        get() = sp.getInt("days", 90)
        set(v) = sp.edit { putInt("days", v) }

    var budget: BudgetSettings
        get() = BudgetSettings(
            monthlyBudget = sp.getFloat("budget", 0f).toDouble().takeIf { it > 0 },
            periodStartDay = sp.getInt("period_start", 1),
            monthlyIncome = sp.getFloat("income", 0f).toDouble().takeIf { it > 0 },
            hoursPerMonth = sp.getFloat("hours", 176f).toDouble(),
        )
        set(v) = sp.edit {
            putFloat("budget", (v.monthlyBudget ?: 0.0).toFloat())
            putInt("period_start", v.periodStartDay.coerceIn(1, 28))
            putFloat("income", (v.monthlyIncome ?: 0.0).toFloat())
            putFloat("hours", v.hoursPerMonth.toFloat())
        }

    /** Post a notification with today's position each time a debit SMS arrives. */
    var nudges: Boolean
        get() = sp.getBoolean("nudges", false)
        set(v) = sp.edit { putBoolean("nudges", v) }

    /** Evening check-in, morning brief and weekly recap. Times are minutes after midnight. */
    var reminders: ReminderSettings
        get() = ReminderSettings(
            dailyReview = sp.getBoolean("r_daily", true),
            dailyReviewAt = sp.getInt("r_daily_at", 21 * 60),
            morningBrief = sp.getBoolean("r_morning", false),
            morningBriefAt = sp.getInt("r_morning_at", 9 * 60),
            weeklyRecap = sp.getBoolean("r_weekly", true),
        )
        set(v) = sp.edit {
            putBoolean("r_daily", v.dailyReview); putInt("r_daily_at", v.dailyReviewAt)
            putBoolean("r_morning", v.morningBrief); putInt("r_morning_at", v.morningBriefAt)
            putBoolean("r_weekly", v.weeklyRecap)
        }

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(v) = sp.edit { putBoolean("onboarded", v) }

    var dismissedTips: Set<String>
        get() = sp.getStringSet("dismissed_tips", emptySet())!!
        set(v) = sp.edit { putStringSet("dismissed_tips", v) }
}

data class ReminderSettings(
    val dailyReview: Boolean = true,
    /** Minutes after midnight, default 21:00. */
    val dailyReviewAt: Int = 21 * 60,
    val morningBrief: Boolean = false,
    val morningBriefAt: Int = 9 * 60,
    /** Sunday, at the daily-review time. */
    val weeklyRecap: Boolean = true,
)
