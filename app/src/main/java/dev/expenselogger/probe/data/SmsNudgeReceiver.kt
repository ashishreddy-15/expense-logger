package dev.expenselogger.probe.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import android.telephony.SubscriptionManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.expenselogger.probe.MainActivity
import dev.expenselogger.probe.R
import dev.expenselogger.probe.insights.CommitmentKind
import dev.expenselogger.probe.insights.Insights
import dev.expenselogger.probe.insights.PaceStatus
import dev.expenselogger.probe.insights.SpendEvent
import dev.expenselogger.probe.ledger.Ledger
import dev.expenselogger.probe.parser.ParseResult
import dev.expenselogger.probe.parser.Senders
import dev.expenselogger.probe.parser.TransactionParser
import dev.expenselogger.probe.parser.TxnKind
import dev.expenselogger.probe.util.hours
import dev.expenselogger.probe.util.money
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * When a debit SMS arrives, post one notification saying where you stand today.
 * Read-only: the SMS still goes to your messaging app as normal; nothing is blocked or changed.
 */
class SmsNudgeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        if (!Prefs(context).nudges) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)?.filterNotNull().orEmpty()
        if (parts.isEmpty()) return
        val address = parts[0].displayOriginatingAddress
        val body = parts.joinToString("") { it.displayMessageBody.orEmpty() }
        val subId = intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, -1)
        val pending = goAsync()
        val app = context.applicationContext
        thread(name = "spend-nudge") {
            try {
                Nudger.handle(app, address, body, System.currentTimeMillis(), subId)
            } catch (_: Exception) {
                // A nudge is best-effort; never crash on a malformed message.
            } finally {
                pending.finish()
            }
        }
    }
}

object Nudger {
    private const val CHANNEL = "spend_nudges"

    fun handle(ctx: Context, address: String?, body: String, now: Long, subId: Int) {
        val prefs = Prefs(ctx)
        val active = SimRepo.activeSims(ctx).map { it.subId }.toSet()
        val input = SmsPipeline.inputs(prefs, active, LedgerStore.get(ctx))
        if (input.selectedSims.isNotEmpty() && SmsPipeline.bucketOf(subId, active) !in input.selectedSims) return

        val txn = TransactionParser.parseSms(address, body, input.config) as? ParseResult.Transaction ?: return
        if (txn.kind != TxnKind.DEBIT) return
        // "Ignore messages like this" (e.g. AutoPay alerts) also silences the alert. A new SMS has no
        // inbox id yet, so only the message shape can match here.
        if (SmsPipeline.userVerdict(-1, Senders.classify(address).header, body, input) != null) return

        // Same numbers as the app: ledger snapshot (SMS + cash, categories, payee rules).
        val snap = LedgerRepository.load(ctx, days = 70, nowMillis = now)
        // Another message already reported this payment (same reference and amount): no second alert.
        val reportedBefore = txn.reference != null && snap.rows.any { r ->
            val t = r.result as? ParseResult.Transaction
            t != null && r.sms.body != body && t.reference == txn.reference && t.amount == txn.amount && t.outflow
        }
        if (reportedBefore) return
        // The messaging app may not have saved this SMS yet: count it unless it's already there.
        val alreadySaved = snap.rows.any { it.sms.body == body && abs(it.sms.timeMillis - now) < 5 * 60_000 }
        val extra = if (alreadySaved) emptyList() else listOf(SpendEvent(now, txn.amount, txn.counterparty))
        val settings = prefs.budget
        val r = Insights.report(Ledger.spendEvents(snap.payments) + extra, settings, now, commitments = snap.commitments)

        val key = Ledger.payeeKey(txn.counterparty)
        val isBill = key != null && snap.commitments.any { it.kind == CommitmentKind.BILL && it.payeeKey == key }
        val title = buildString {
            append(money(txn.amount))
            if (isBill) append(" to ").append(txn.counterparty)
            else txn.counterparty?.let { append(" at ").append(it) } ?: append(" spent")
        }
        if (isBill) {
            post(ctx, title, listOf("Monthly bill, already kept aside: today's limit unchanged"))
            return
        }
        // Two lines at most: where today stands, and what it costs tomorrow.
        val lines = mutableListOf<String>()
        val left = r.leftToday
        if (left != null) {
            lines += if (left >= 0) "${money(left)} left for today" else "Over today's limit by ${money(-left)}"
            val tomorrow = r.tomorrowAllowance
            val todayLimit = r.dailyAllowance
            lines += when {
                tomorrow == null -> "Last day of your budget month"
                todayLimit != null && tomorrow < todayLimit - 0.5 -> "Tomorrow's limit drops to ${money(tomorrow)}"
                else -> "Month: ${money(r.spentPeriod)} of ${money(r.settings.monthlyBudget!!)}"
            }
        } else {
            lines += "Today ${money(r.spentToday)} · this month ${money(r.spentPeriod)}"
        }
        post(ctx, title, lines)
    }

    private fun has(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    private fun post(ctx: Context, title: String, lines: List<String>) {
        if (!has(ctx, Manifest.permission.POST_NOTIFICATIONS)) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Spending nudges", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "One notification per debit: what's left for today"
            },
        )
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_spend)
            .setContentTitle(title)
            .setContentText(lines.first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setContentIntent(open)
            .setAutoCancel(true)
            .privateOnLockScreen(ctx, CHANNEL, "New payment")
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(ctx).notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), n)
    }
}
