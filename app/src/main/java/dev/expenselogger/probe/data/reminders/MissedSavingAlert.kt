package dev.expenselogger.probe.data.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.expenselogger.probe.MainActivity
import dev.expenselogger.probe.R
import dev.expenselogger.probe.data.LedgerRepository
import dev.expenselogger.probe.data.Prefs
import dev.expenselogger.probe.data.privateOnLockScreen
import dev.expenselogger.probe.insights.Insights
import dev.expenselogger.probe.insights.Recurring
import dev.expenselogger.probe.insights.SavingEvent
import dev.expenselogger.probe.ui.EXTRA_OPEN
import java.time.LocalDate

/** Tells you once per budget month when a SIP hasn't gone out by its usual day. Call off the main thread. */
object MissedSavingAlert {
    private const val CHANNEL = "saving_check"
    private const val BASE_ID = 7000

    fun check(ctx: Context, today: LocalDate = LocalDate.now()) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val prefs = Prefs(ctx)
        val snap = LedgerRepository.load(ctx)
        val events = LedgerRepository.investments(snap.rows)
            .map { SavingEvent(it.timeMillis, if (it.outflow) it.amount else -it.amount, it.payee) }
        val budget = prefs.budget
        val missed = Recurring.missedSavings(events, snap.commitments, budget, today)
        if (missed.isEmpty()) return
        val start = Insights.periodContaining(today, budget.periodStartDay).start
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Savings check", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "When a SIP hasn't gone out by its usual day" },
        )
        for (m in missed) {
            val key = "${m.commitment.payeeKey}|$start"
            if (key in prefs.missedSavingAlerts) continue
            val id = BASE_ID + (key.hashCode() and 0xFFF)
            val open = PendingIntent.getActivity(
                ctx, id,
                Intent(ctx, MainActivity::class.java)
                    .putExtra(EXTRA_OPEN, "INSIGHTS")
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_spend)
                .setContentTitle(MissedSavingText.title(dev.expenselogger.probe.ui.payeeTitle(m.commitment.name)))
                .setContentText(MissedSavingText.body(m.commitment.expected, m.usualDay))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(open)
                .setAutoCancel(true)
                .privateOnLockScreen(ctx, CHANNEL, "Savings check")
                .build()
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(ctx).notify(id, n)
            prefs.missedSavingAlerts = prefs.missedSavingAlerts + key
        }
    }
}
