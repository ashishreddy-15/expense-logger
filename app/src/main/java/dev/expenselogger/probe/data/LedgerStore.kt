package dev.expenselogger.probe.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import dev.expenselogger.probe.insights.Commitment
import dev.expenselogger.probe.insights.CommitmentKind
import dev.expenselogger.probe.ledger.Assignment
import dev.expenselogger.probe.ledger.CashExpense
import dev.expenselogger.probe.ledger.Categories
import dev.expenselogger.probe.ledger.Category
import dev.expenselogger.probe.ledger.SpendKind
import dev.expenselogger.probe.parser.MarkReason
import java.time.LocalDate

/**
 * Your own data about payments: categories, what you set on each payment, remembered
 * payees, cash spends and which days you reviewed. On-device only.
 */
class LedgerStore private constructor(context: Context) :
    SQLiteOpenHelper(context, "ledger.db", null, 3) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE category(id TEXT PRIMARY KEY, name TEXT NOT NULL, emoji TEXT NOT NULL,
               kind TEXT NOT NULL, monthly_limit REAL, hidden INTEGER NOT NULL DEFAULT 0,
               built_in INTEGER NOT NULL, sort INTEGER NOT NULL)""",
        )
        db.execSQL("CREATE TABLE assignment(payment_id TEXT PRIMARY KEY, category_id TEXT, worth INTEGER, note TEXT)")
        db.execSQL("CREATE TABLE payee_rule(payee TEXT PRIMARY KEY, category_id TEXT NOT NULL)")
        db.execSQL("CREATE TABLE cash(id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, amount REAL NOT NULL, payee TEXT, note TEXT)")
        db.execSQL("CREATE TABLE reviewed_day(day TEXT PRIMARY KEY)")
        Categories.DEFAULTS.forEachIndexed { i, c -> db.insert("category", null, c.toValues(i)) }
        createV2(db)
        createV3(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createV2(db)
        if (oldVersion < 3) createV3(db)
    }

    /** v2: "Not spending" marks on single messages, and message shapes to always ignore. */
    /** v3: monthly commitments (bills set aside from the budget). */
    private fun createV3(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS commitment(payee TEXT PRIMARY KEY, name TEXT NOT NULL, expected REAL NOT NULL, kind TEXT NOT NULL)")
    }

    // ---- commitments

    fun commitments(): List<Commitment> =
        readableDatabase.rawQuery("SELECT payee,name,expected,kind FROM commitment ORDER BY name", null).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    Commitment(
                        payeeKey = c.getString(0), name = c.getString(1), expected = c.getDouble(2),
                        kind = runCatching { CommitmentKind.valueOf(c.getString(3)) }.getOrDefault(CommitmentKind.BILL),
                    ),
                )
            }
        }

    fun upsertCommitment(c: Commitment) {
        val v = ContentValues().apply { put("payee", c.payeeKey); put("name", c.name); put("expected", c.expected); put("kind", c.kind.name) }
        writableDatabase.insertWithOnConflict("commitment", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun removeCommitment(payeeKey: String) {
        writableDatabase.delete("commitment", "payee=?", arrayOf(payeeKey))
    }

    private fun createV2(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS sms_mark(sms_id INTEGER PRIMARY KEY, reason TEXT NOT NULL, time INTEGER NOT NULL)")
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS ignore_pattern(fingerprint TEXT PRIMARY KEY, sender TEXT,
               example TEXT NOT NULL, time INTEGER NOT NULL)""",
        )
    }

    private fun Category.toValues(sort: Int) = ContentValues().apply {
        put("id", id); put("name", name); put("emoji", emoji); put("kind", kind.name)
        if (monthlyLimit != null) put("monthly_limit", monthlyLimit) else putNull("monthly_limit")
        put("hidden", if (hidden) 1 else 0); put("built_in", if (builtIn) 1 else 0); put("sort", sort)
    }

    // ---- categories

    fun categories(): List<Category> =
        readableDatabase.rawQuery("SELECT id,name,emoji,kind,monthly_limit,hidden,built_in FROM category ORDER BY sort", null).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    Category(
                        id = c.getString(0), name = c.getString(1), emoji = c.getString(2),
                        kind = runCatching { SpendKind.valueOf(c.getString(3)) }.getOrDefault(SpendKind.WANT),
                        monthlyLimit = if (c.isNull(4)) null else c.getDouble(4),
                        hidden = c.getInt(5) == 1, builtIn = c.getInt(6) == 1,
                    ),
                )
            }
        }

    /** Insert or update. New custom categories go to the end. */
    fun upsertCategory(cat: Category) {
        val db = writableDatabase
        val sort = db.rawQuery("SELECT sort FROM category WHERE id=?", arrayOf(cat.id)).use { if (it.moveToFirst()) it.getInt(0) else null }
            ?: db.rawQuery("SELECT COALESCE(MAX(sort),0)+1 FROM category", null).use { it.moveToFirst(); it.getInt(0) }
        db.insertWithOnConflict("category", null, cat.toValues(sort), SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ---- per-payment assignments

    fun assignments(): Map<String, Assignment> =
        readableDatabase.rawQuery("SELECT payment_id,category_id,worth,note FROM assignment", null).use { c ->
            buildMap {
                while (c.moveToNext()) {
                    val id = c.getString(0)
                    put(id, Assignment(id, c.getString(1), if (c.isNull(2)) null else c.getInt(2) == 1, c.getString(3)))
                }
            }
        }

    private fun update(paymentId: String, change: (Assignment) -> Assignment) {
        val cur = assignments()[paymentId] ?: Assignment(paymentId, null, null, null)
        val n = change(cur)
        writableDatabase.insertWithOnConflict(
            "assignment", null,
            ContentValues().apply {
                put("payment_id", paymentId)
                if (n.categoryId != null) put("category_id", n.categoryId) else putNull("category_id")
                if (n.worth != null) put("worth", if (n.worth) 1 else 0) else putNull("worth")
                if (n.note != null) put("note", n.note) else putNull("note")
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun setCategory(paymentId: String, categoryId: String?) = update(paymentId) { it.copy(categoryId = categoryId) }
    fun setWorth(paymentId: String, worth: Boolean?) = update(paymentId) { it.copy(worth = worth) }
    fun setNote(paymentId: String, note: String?) = update(paymentId) { it.copy(note = note?.takeIf(String::isNotBlank)) }

    // ---- remembered payees

    fun payeeRules(): Map<String, String> =
        readableDatabase.rawQuery("SELECT payee,category_id FROM payee_rule", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1)) }
        }

    fun setPayeeRule(payeeKey: String, categoryId: String?) {
        if (categoryId == null) writableDatabase.delete("payee_rule", "payee=?", arrayOf(payeeKey))
        else writableDatabase.insertWithOnConflict(
            "payee_rule", null,
            ContentValues().apply { put("payee", payeeKey); put("category_id", categoryId) },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    // ---- cash

    fun cash(): List<CashExpense> =
        readableDatabase.rawQuery("SELECT id,time,amount,payee,note FROM cash", null).use { c ->
            buildList { while (c.moveToNext()) add(CashExpense(c.getLong(0), c.getLong(1), c.getDouble(2), c.getString(3), c.getString(4))) }
        }

    /** Returns the new payment id ("cash:<id>"). */
    fun addCash(timeMillis: Long, amount: Double, payee: String?, note: String?): String {
        val id = writableDatabase.insert(
            "cash", null,
            ContentValues().apply { put("time", timeMillis); put("amount", amount); put("payee", payee); put("note", note) },
        )
        return "cash:$id"
    }

    fun deleteCash(paymentId: String) {
        val id = paymentId.removePrefix("cash:").toLongOrNull() ?: return
        writableDatabase.delete("cash", "id=?", arrayOf(id.toString()))
        writableDatabase.delete("assignment", "payment_id=?", arrayOf(paymentId))
    }

    // ---- reviewed days (for the review streak)

    fun reviewedDays(): Set<LocalDate> =
        readableDatabase.rawQuery("SELECT day FROM reviewed_day", null).use { c ->
            buildSet { while (c.moveToNext()) runCatching { add(LocalDate.parse(c.getString(0))) } }
        }

    fun markReviewed(day: LocalDate) {
        writableDatabase.insertWithOnConflict("reviewed_day", null, ContentValues().apply { put("day", day.toString()) }, SQLiteDatabase.CONFLICT_IGNORE)
    }

    // ---- "Not spending": marks on single SMS, and ignored message shapes

    fun marks(): Map<Long, MarkReason> =
        readableDatabase.rawQuery("SELECT sms_id,reason FROM sms_mark", null).use { c ->
            buildMap {
                while (c.moveToNext()) runCatching { MarkReason.valueOf(c.getString(1)) }.getOrNull()?.let { put(c.getLong(0), it) }
            }
        }

    /** Set or clear (null) the mark on one message. */
    fun setMark(smsId: Long, reason: MarkReason?) {
        if (reason == null) writableDatabase.delete("sms_mark", "sms_id=?", arrayOf(smsId.toString()))
        else writableDatabase.insertWithOnConflict(
            "sms_mark", null,
            ContentValues().apply { put("sms_id", smsId); put("reason", reason.name); put("time", System.currentTimeMillis()) },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun ignorePatterns(): List<IgnorePattern> =
        readableDatabase.rawQuery("SELECT fingerprint,sender,example,time FROM ignore_pattern ORDER BY time DESC", null).use { c ->
            buildList { while (c.moveToNext()) add(IgnorePattern(c.getString(0), c.getString(1), c.getString(2), c.getLong(3))) }
        }

    /** Returns false if it was already there. */
    fun addIgnorePattern(p: IgnorePattern): Boolean = writableDatabase.insertWithOnConflict(
        "ignore_pattern", null,
        ContentValues().apply { put("fingerprint", p.fingerprint); put("sender", p.sender); put("example", p.example); put("time", p.timeMillis) },
        SQLiteDatabase.CONFLICT_IGNORE,
    ) != -1L

    fun removeIgnorePattern(fingerprint: String) {
        writableDatabase.delete("ignore_pattern", "fingerprint=?", arrayOf(fingerprint))
    }

    companion object {
        @Volatile private var instance: LedgerStore? = null
        fun get(context: Context): LedgerStore =
            instance ?: synchronized(this) { instance ?: LedgerStore(context.applicationContext).also { instance = it } }
    }
}

/** "Ignore messages like this": a message shape ([dev.expenselogger.probe.parser.Fingerprint]) plus one example to show. */
data class IgnorePattern(val fingerprint: String, val sender: String?, val example: String, val timeMillis: Long)
