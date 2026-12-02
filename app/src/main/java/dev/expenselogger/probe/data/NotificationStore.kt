package dev.expenselogger.probe.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class LoggedNotification(
    val id: Long,
    val timeMillis: Long,
    val pkg: String,
    val title: String,
    val text: String,
    val fromSmsApp: Boolean,
)

/** On-device log of notifications that mention money. Nothing leaves the phone. */
class NotificationStore private constructor(context: Context) :
    SQLiteOpenHelper(context, "notifications.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE log(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                time INTEGER NOT NULL,
                pkg TEXT NOT NULL,
                title TEXT NOT NULL,
                text TEXT NOT NULL,
                from_sms_app INTEGER NOT NULL,
                dedupe TEXT NOT NULL UNIQUE)""",
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun insert(n: LoggedNotification, dedupeKey: String) {
        val v = ContentValues().apply {
            put("time", n.timeMillis)
            put("pkg", n.pkg)
            put("title", n.title)
            put("text", n.text)
            put("from_sms_app", if (n.fromSmsApp) 1 else 0)
            put("dedupe", dedupeKey)
        }
        // Apps re-post the same notification when updating it; the unique key drops repeats.
        writableDatabase.insertWithOnConflict("log", null, v, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun all(): List<LoggedNotification> =
        readableDatabase.rawQuery("SELECT id,time,pkg,title,text,from_sms_app FROM log ORDER BY time DESC", null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(LoggedNotification(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getString(4), c.getInt(5) == 1))
                }
            }
        }

    fun clear() {
        writableDatabase.delete("log", null, null)
    }

    companion object {
        @Volatile private var instance: NotificationStore? = null
        fun get(context: Context): NotificationStore =
            instance ?: synchronized(this) {
                instance ?: NotificationStore(context.applicationContext).also { instance = it }
            }
    }
}
