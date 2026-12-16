package com.pixel.aicompanion

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Local-only, bounded diagnostic log. Prompt and document contents are never stored. */
class PixelDebugLog(context: Context) {
    private val prefs = context.getSharedPreferences("pixel_debug", Context.MODE_PRIVATE)
    private val file = File(context.filesDir, "pixel-diagnostics.log")
    @Volatile var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(value) { prefs.edit().putBoolean("enabled", value).apply() }

    @Synchronized fun record(category: String, event: String, detail: String = "") {
        if (!enabled) return
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.UK).format(Date())
        val safe = detail.replace(Regex("[\\r\\n]+"), " ").take(240)
        file.appendText("$time [$category] $event $safe\\n")
        if (file.length() > 512 * 1024) {
            val lines = file.readLines().takeLast(1500)
            file.writeText(lines.joinToString("\\n", postfix = "\\n"))
        }
    }

    fun recent(): String = if (file.exists()) file.readLines().takeLast(80).joinToString("\\n") else "No diagnostic events yet."
    fun exportFile(): File = file
    fun clear() { file.delete() }
}
