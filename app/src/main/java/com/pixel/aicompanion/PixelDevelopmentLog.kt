package com.pixel.aicompanion

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Opt-in learning log. Unlike PixelDebugLog, this file can contain complete
 * prompts and answers. It stays in app-private storage and is never synced.
 */
class PixelDevelopmentLog(context: Context) {
    private val prefs = context.getSharedPreferences("pixel_development_log", Context.MODE_PRIVATE)
    private val file = File(context.filesDir, "pixel-development.jsonl")

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(value) { prefs.edit().putBoolean("enabled", value).apply() }

    @Synchronized
    fun interaction(
        question: String,
        answer: String?,
        model: String,
        durationMs: Long?,
        outcome: String,
        interactionId: String? = null,
        outputCharacters: Int = answer?.length ?: 0,
        documentSources: List<String> = emptyList(),
        appHeapUsedMb: Long? = null,
        contextCapacity: Int? = null,
        requestMessages: Int? = null,
        maxNewTokens: Int? = null,
        error: String? = null
    ) {
        if (!enabled) return
        val row = JSONObject()
            .put("type", "interaction")
            .put("time", timestamp())
            .put("interaction_id", interactionId ?: JSONObject.NULL)
            .put("question", question)
            .put("answer", answer ?: JSONObject.NULL)
            .put("model", model)
            .put("duration_ms", durationMs ?: JSONObject.NULL)
            .put("outcome", outcome)
            .put("output_characters", outputCharacters)
            .put("output_chars_per_second", if (durationMs != null && durationMs > 0) outputCharacters * 1000.0 / durationMs else JSONObject.NULL)
            .put("document_sources", documentSources)
            .put("app_heap_used_mb", appHeapUsedMb ?: JSONObject.NULL)
            .put("context_capacity", contextCapacity ?: JSONObject.NULL)
            .put("request_message_count", requestMessages ?: JSONObject.NULL)
            .put("max_new_tokens_requested", maxNewTokens ?: JSONObject.NULL)
            .put("error", error ?: JSONObject.NULL)
        append(row)
    }

    @Synchronized
    fun systemEvent(event: String, model: String? = null, durationMs: Long? = null,
                    outcome: String? = null, appHeapUsedMb: Long? = null, detail: String? = null) {
        if (!enabled) return
        append(JSONObject()
            .put("type", "system")
            .put("time", timestamp())
            .put("event", event)
            .put("model", model ?: JSONObject.NULL)
            .put("duration_ms", durationMs ?: JSONObject.NULL)
            .put("outcome", outcome ?: JSONObject.NULL)
            .put("app_heap_used_mb", appHeapUsedMb ?: JSONObject.NULL)
            .put("detail", detail ?: JSONObject.NULL))
    }

    @Synchronized
    fun documentEvent(event: String, query: String? = null, document: String? = null,
                      pages: List<Int> = emptyList(), matches: Int? = null, detail: String? = null) {
        if (!enabled) return
        append(JSONObject()
            .put("type", "document")
            .put("time", timestamp())
            .put("event", event)
            .put("query", query ?: JSONObject.NULL)
            .put("document", document ?: JSONObject.NULL)
            .put("pages", pages)
            .put("matches", matches ?: JSONObject.NULL)
            .put("detail", detail ?: JSONObject.NULL))
    }

    @Synchronized
    fun documentPipelineEvent(
        event: String,
        format: String,
        document: String,
        stage: String,
        sourceFileSizeBytes: Long? = null,
        bytesCopied: Long? = null,
        durationMs: Long? = null,
        pageCount: Int? = null,
        chunkCount: Int? = null,
        extractedCharacters: Int? = null,
        outcome: String? = null,
        error: String? = null,
        detail: String? = null,
        memoryDetail: String? = null
    ) {
        if (!enabled) return
        append(JSONObject()
            .put("type", "document_pipeline")
            .put("time", timestamp())
            .put("event", event)
            .put("format", format)
            .put("document", document)
            .put("stage", stage)
            .put("source_file_size_bytes", sourceFileSizeBytes ?: JSONObject.NULL)
            .put("bytes_copied", bytesCopied ?: JSONObject.NULL)
            .put("duration_ms", durationMs ?: JSONObject.NULL)
            .put("page_count", pageCount ?: JSONObject.NULL)
            .put("chunk_count", chunkCount ?: JSONObject.NULL)
            .put("extracted_characters", extractedCharacters ?: JSONObject.NULL)
            .put("outcome", outcome ?: JSONObject.NULL)
            .put("error", error ?: JSONObject.NULL)
            .put("detail", detail ?: JSONObject.NULL)
            .put("memory", memoryDetail ?: JSONObject.NULL))
    }

    @Synchronized
    fun uiEvent(event: String, screen: String, idleDurationMs: Long? = null, detail: String? = null) {
        if (!enabled) return
        append(JSONObject()
            .put("type", "ui")
            .put("time", timestamp())
            .put("event", event)
            .put("screen", screen)
            .put("idle_duration_ms", idleDurationMs ?: JSONObject.NULL)
            .put("detail", detail ?: JSONObject.NULL))
    }

    @Synchronized
    fun feedback(interactionTime: String, rating: String, comment: String = "") {
        if (!enabled) return
        append(JSONObject()
            .put("type", "feedback")
            .put("time", timestamp())
            .put("interaction_time", interactionTime)
            .put("rating", rating)
            .put("comment", comment))
    }

    @Synchronized
    private fun append(row: JSONObject) {
        file.appendText(row.toString() + "\n")
        if (file.length() > MAX_BYTES) {
            val lines = file.readLines().takeLast(MAX_LINES)
            file.writeText(lines.joinToString("\n", postfix = "\n"))
        }
    }

    fun recent(): String =
        if (file.exists()) file.readLines().takeLast(40).joinToString("\n")
        else "No development records yet."

    fun exportFile(): File = file
    fun clear() { file.delete() }

    private fun timestamp(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.UK).format(Date())

    companion object {
        private const val MAX_BYTES = 2 * 1024 * 1024
        private const val MAX_LINES = 300
    }
}
