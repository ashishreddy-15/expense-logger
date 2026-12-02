package dev.expenselogger.probe.data

import android.app.Notification
import android.os.Bundle
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Passive notification logger. It only READS notifications as they are posted; it never
 * dismisses, changes, or replies to them, so banking and UPI apps are unaffected.
 *
 * Only notifications that mention an amount of money are stored, so ordinary chats
 * are never saved.
 */
class MoneyNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.joinToString("\n").orEmpty()
        // Chat apps (Google Messages for RCS, WhatsApp) put the latest messages here.
        @Suppress("DEPRECATION")
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
            ?.mapNotNull { (it as? Bundle)?.getCharSequence("text")?.toString() }
            ?.lastOrNull().orEmpty()

        val body = listOf(if (big.length > text.length) big else text, lines, messages)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("\n")
        if (!MONEY.containsMatchIn("$title\n$body")) return

        val smsApp = Telephony.Sms.getDefaultSmsPackage(this)
        NotificationStore.get(this).insert(
            LoggedNotification(
                id = 0,
                timeMillis = sbn.postTime,
                pkg = sbn.packageName,
                title = title,
                text = body,
                fromSmsApp = sbn.packageName == smsApp,
            ),
            dedupeKey = "${sbn.packageName}|${(title + body).hashCode()}|${sbn.postTime / 60_000}",
        )
    }

    companion object {
        private val MONEY = Regex("""(?:rs\.?|inr|₹)\s*:?\s*[0-9]""", RegexOption.IGNORE_CASE)
    }
}
