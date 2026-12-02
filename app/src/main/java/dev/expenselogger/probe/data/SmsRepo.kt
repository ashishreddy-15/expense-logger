package dev.expenselogger.probe.data

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Telephony
import android.telephony.SubscriptionManager

data class RawSms(
    val id: Long,
    val address: String?,
    val body: String,
    val timeMillis: Long,
    /** Subscription (SIM) id the message arrived on; -1 if the phone didn't record it. */
    val subId: Int,
)

data class Sim(val subId: Int, val label: String)

/** Read-only access to the SMS inbox. Never writes, deletes or marks messages. */
object SmsRepo {
    fun readInbox(context: Context, sinceMillis: Long): List<RawSms> {
        val resolver = context.contentResolver
        val uri = Telephony.Sms.Inbox.CONTENT_URI
        val base = arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE)
        val selection = "${Telephony.Sms.DATE} >= ?"
        val args = arrayOf(sinceMillis.toString())
        val order = "${Telephony.Sms.DATE} DESC"

        // Some OEM builds lack the sub_id column; fall back to reading without it.
        val cursor = try {
            resolver.query(uri, base + Telephony.Sms.SUBSCRIPTION_ID, selection, args, order)
        } catch (_: Exception) {
            resolver.query(uri, base, selection, args, order)
        } ?: return emptyList()

        return cursor.use { c ->
            val iId = c.getColumnIndexOrThrow(Telephony.Sms._ID)
            val iAddr = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val iBody = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val iDate = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
            val iSub = c.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)
            buildList(c.count) {
                while (c.moveToNext()) {
                    add(
                        RawSms(
                            id = c.getLong(iId),
                            address = c.getString(iAddr),
                            body = c.getString(iBody).orEmpty(),
                            timeMillis = c.getLong(iDate),
                            subId = if (iSub >= 0 && !c.isNull(iSub)) c.getInt(iSub) else -1,
                        ),
                    )
                }
            }
        }
    }
}

object SimRepo {
    /** Bucket for messages from SIMs that are no longer in the phone, or with no SIM recorded. */
    const val UNKNOWN_SIM = -1

    /** Requires READ_PHONE_STATE (checked by the caller). */
    @SuppressLint("MissingPermission")
    fun activeSims(context: Context): List<Sim> {
        val sm = context.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        val subs = try { sm.activeSubscriptionInfoList } catch (_: SecurityException) { null } ?: return emptyList()
        return subs.sortedBy { it.simSlotIndex }.map {
            Sim(it.subscriptionId, "SIM ${it.simSlotIndex + 1}: ${it.displayName} (${it.carrierName})")
        }
    }
}
