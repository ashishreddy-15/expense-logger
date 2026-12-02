package dev.expenselogger.probe.data

import android.content.Context
import androidx.core.content.edit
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

    var bankHeaders: Set<String>
        get() = sp.getStringSet("headers", null) ?: Senders.DEFAULT_BANK_HEADERS
        set(v) = sp.edit { putStringSet("headers", v) }

    var scanDays: Int
        get() = sp.getInt("days", 90)
        set(v) = sp.edit { putInt("days", v) }
}
