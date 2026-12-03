package dev.expenselogger.probe.data

import android.content.Context
import androidx.core.app.NotificationCompat
import dev.expenselogger.probe.R

/**
 * Amounts and payees stay off the lock screen: the notification is PRIVATE, and the locked
 * phone shows only [publicTitle] ("New payment"). The full text appears once unlocked.
 */
fun NotificationCompat.Builder.privateOnLockScreen(ctx: Context, channel: String, publicTitle: String): NotificationCompat.Builder =
    setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(
        NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat_spend)
            .setContentTitle(publicTitle)
            .setContentText("Unlock to see details")
            .build(),
    )
