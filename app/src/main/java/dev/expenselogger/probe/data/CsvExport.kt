package dev.expenselogger.probe.data

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore

/** Writes a CSV into the phone's Downloads folder (no storage permission needed). */
object CsvExport {
    fun write(context: Context, fileName: String, header: List<String>, rows: List<List<String>>): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "text/csv")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        resolver.openOutputStream(uri)?.bufferedWriter()?.use { w ->
            w.write(header.joinToString(",") { esc(it) })
            w.newLine()
            rows.forEach { r ->
                w.write(r.joinToString(",") { esc(it) })
                w.newLine()
            }
        } ?: return false
        return true
    }

    private fun esc(s: String): String =
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
}
