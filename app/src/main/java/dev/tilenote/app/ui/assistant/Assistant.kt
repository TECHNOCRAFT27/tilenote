package dev.tilenote.app.ui.assistant

import android.content.Context
import androidx.core.content.edit
import dev.tilenote.app.ui.UiState
import dev.tilenote.core.document.calc.SmartCalc
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Optional external model settings. The key lives in app-private SharedPreferences, never
 * in the library JSON, and is only sent to the HTTPS endpoint the user typed. Nothing here
 * is used until the user explicitly asks a question.
 */
class AssistantSettings(context: Context) {
    private val prefs = context.getSharedPreferences("assistant", Context.MODE_PRIVATE)

    var endpoint: String
        get() = prefs.getString(KEY_ENDPOINT, "").orEmpty()
        set(value) = prefs.edit { putString(KEY_ENDPOINT, value.trim()) }

    var apiKey: String
        get() = prefs.getString(KEY_KEY, "").orEmpty()
        set(value) = prefs.edit { putString(KEY_KEY, value.trim()) }

    var model: String
        get() = prefs.getString(KEY_MODEL, DEFAULT_MODEL).orEmpty()
        set(value) = prefs.edit { putString(KEY_MODEL, value.trim()) }

    fun clearKey() = prefs.edit { remove(KEY_KEY) }

    val isConfigured: Boolean
        get() = endpoint.startsWith("https://") && apiKey.isNotBlank()

    /** Short host for the UI; never shows the key. */
    val host: String
        get() = runCatching { URL(endpoint).host }.getOrNull() ?: endpoint

    companion object {
        private const val KEY_ENDPOINT = "endpoint"
        private const val KEY_KEY = "api_key"
        private const val KEY_MODEL = "model"
        const val DEFAULT_MODEL = "gpt-4o-mini"
    }
}

/** One reply plus whether it can be dropped onto the page as a text note. */
data class AssistantReply(val text: String, val insertable: Boolean = true)

/**
 * On-device helper. It never pretends to be a language model: it answers the small set of
 * questions it can actually check against the open document, and otherwise says so.
 */
object LocalAssistant {
    fun reply(prompt: String, state: UiState): AssistantReply {
        val text = prompt.trim()
        val lower = text.lowercase(Locale.US)
        val page = state.page
        val notebook = state.notebook

        if (lower.isEmpty()) {
            return AssistantReply(help(), insertable = false)
        }
        if (lower.startsWith("calc ") || lower.startsWith("=") || lower.startsWith("compute ")) {
            val expression = when {
                lower.startsWith("=") -> text.drop(1)
                lower.startsWith("calc ") -> text.drop("calc ".length)
                else -> text.drop("compute ".length)
            }.trim()
            return when (val result = SmartCalc.evaluate(expression)) {
                is SmartCalc.Result.Ok -> AssistantReply("$expression = ${SmartCalc.format(result.value)}")
                is SmartCalc.Result.Error -> AssistantReply("I could not calculate that: ${result.message}")
            }
        }
        if (lower.contains("count") || lower.contains("word") || lower.contains("summary") ||
            lower.contains("summarise") || lower.contains("summarize")
        ) {
            if (page == null) return AssistantReply("Open a page and I can count it.", insertable = false)
            val words = page.elements
                .filter { it.kind == dev.tilenote.core.document.model.ElementKind.TEXT ||
                    it.kind == dev.tilenote.core.document.model.ElementKind.LINK }
                .sumOf { it.label.trim().split(Regex("\\s+")).size }
            return AssistantReply(
                buildString {
                    append("Page \"${page.title}\" has ")
                    append("${page.strokes.size} strokes")
                    append(", ${page.elements.size} attachments")
                    if (words > 0) append(", $words attachment words")
                    append(".")
                    val kinds = page.elements.groupingBy { it.kind }.eachCount()
                    if (kinds.isNotEmpty()) {
                        append(" Types: ")
                        append(kinds.entries.joinToString { "${it.key} ×${it.value}" })
                        append(".")
                    }
                },
            )
        }
        if (lower.contains("outline") || lower.contains("pages") || lower.contains("notebook")) {
            if (notebook == null) return AssistantReply("Open a notebook first.", insertable = false)
            val lines = notebook.pages.take(20).mapIndexed { index, page ->
                "${index + 1}. ${page.title} (${page.strokes.size} strokes)"
            }
            return AssistantReply(
                "“${notebook.title}” has ${notebook.pages.size} pages:\n" + lines.joinToString("\n"),
            )
        }
        if (lower.contains("time") || lower.contains("date") || lower.contains("today")) {
            val now = SimpleDateFormat("EEEE d MMMM yyyy, HH:mm", Locale.getDefault()).format(Date())
            return AssistantReply("It is $now.")
        }
        if (lower.contains("help") || lower == "?") {
            return AssistantReply(help(), insertable = false)
        }
        return AssistantReply(
            "On-device mode answers counts, notebook outlines, dates and sums. " +
                "I will not invent an answer to that. Add an HTTPS model endpoint and key " +
                "in Settings to use an external model, or try: \"summary\", \"outline\", " +
                "\"date\" or \"calc 12*(3+4)\".",
            insertable = false,
        )
    }

    fun pageContext(state: UiState): String {
        val page = state.page ?: return "No page is open."
        val notebook = state.notebook?.title ?: "Notebook"
        return buildString {
            append("Notebook: $notebook\n")
            append("Page: ${page.title}\n")
            append("Handwritten strokes: ${page.strokes.size}\n")
            append("Attachments: ${page.elements.size}\n")
            page.elements.take(12).forEach { element ->
                append("- ${element.kind}: ${element.label.ifBlank { element.target }}")
                val note = element.target
                if (element.kind == dev.tilenote.core.document.model.ElementKind.TEXT && note.isNotBlank()) {
                    append(" — $note")
                }
                append("\n")
            }
        }.take(4000)
    }

    private fun help(): String =
        "On-device assistant. Try \"summary\", \"outline\", \"date\", \"calc 12*(3+4)\". " +
            "Free-form answers need an external HTTPS endpoint configured in Settings."
}

/** Minimal OpenAI-compatible chat request so users can point this at a self-hosted gateway. */
object ExternalAssistant {
    fun ask(settings: AssistantSettings, question: String, context: String): Result<String> = runCatching {
        require(settings.isConfigured) { "Add an HTTPS endpoint and API key first." }
        val body = JSONObject().apply {
            put("model", settings.model.ifBlank { AssistantSettings.DEFAULT_MODEL })
            put(
                "messages",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("role", "system")
                            put(
                                "content",
                                "You are a concise assistant inside a handwriting notebook. " +
                                    "Answer in plain text, at most 120 words. Use the page context " +
                                    "when it is relevant. Do not claim to read handwriting.",
                            )
                        },
                    )
                    put(
                        JSONObject().apply {
                            put("role", "user")
                            put("content", "Page context:\n$context\n\nQuestion: $question")
                        },
                    )
                },
            )
            put("temperature", 0.2)
        }.toString()

        val connection = (URL(settings.endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 30_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer ${settings.apiKey}")
        }
        try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                error("The endpoint returned HTTP $code. ${text.take(240)}")
            }
            parseReply(text)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseReply(raw: String): String {
        val json = runCatching { JSONObject(raw) }.getOrNull()
            ?: error("The endpoint did not return JSON.")
        val choices = json.optJSONArray("choices")
        val content = choices?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            ?.takeIf { it.isNotBlank() }
        if (content != null) return content.trim()
        val output = json.optString("output_text").takeIf { it.isNotBlank() }
        if (output != null) return output.trim()
        error("No answer text in the response.")
    }
}
