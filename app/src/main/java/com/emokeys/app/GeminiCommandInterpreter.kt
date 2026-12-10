package com.emokeys.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Gemini API Engine with Multi-Key Auto-Routing:
 *  1) Free-tier model cascade (`gemini-2.5-flash` -> `gemini-2.5-flash-lite` -> `gemini-2.0-flash`)
 *     + live `/v1beta/models` auto-discovery.
 *  2) Automatic multi-key rotation across [GeminiConfig] slots whenever token/quota/rate limits
 *     (`429` / `RESOURCE_EXHAUSTED`) or auth errors (`401`/`403`/`API_KEY_INVALID`) occur,
 *     putting exhausted keys into timed cooldown and routing immediately to the next healthy key.
 *  3) Single-step & Multi-step Task Planning (`interpretPlan`) + Voice Q&A fallback (`kind = "qa"`).
 *  4) Interactive Chat Tester (`chat`), single-key health check (`testKeyHealth`), and `testAllKeys`.
 */
object GeminiCommandInterpreter {

    private const val ENDPOINT_FMT =
        "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent?key=%s"
    private const val STREAM_ENDPOINT_FMT =
        "https://generativelanguage.googleapis.com/v1beta/models/%s:streamGenerateContent?alt=sse&key=%s"
    private const val LIST_MODELS_FMT =
        "https://generativelanguage.googleapis.com/v1beta/models?key=%s&pageSize=50"

    private val activeJarvisTurnSeq = AtomicLong(0L)
    private val activeJarvisConn = AtomicReference<HttpURLConnection?>(null)

    fun cancelActiveJarvisTurn(): Long {
        val next = activeJarvisTurnSeq.incrementAndGet()
        runCatching { activeJarvisConn.getAndSet(null)?.disconnect() }
        return next
    }

    fun currentJarvisTurnToken(): Long = activeJarvisTurnSeq.get()

    enum class StreamParserMode {
        GEMINI_SSE,
        OPENAI_SSE
    }

    data class HttpResponse(
        val code: Int,
        val body: String,
        val errorBody: String = ""
    )

    interface Transport {
        fun postJson(url: String, jsonBody: String): HttpResponse
        fun get(url: String): HttpResponse

        /**
         * Header-aware POST helper used for Bearer-authenticated providers like BluesMinds.
         * Default delegates to [postJson] so simple unit-test mocks remain compatible.
         */
        fun postJsonWithHeaders(
            url: String,
            jsonBody: String,
            headers: Map<String, String> = emptyMap()
        ): HttpResponse = postJson(url, jsonBody)

        /**
         * Header-aware GET helper used for Bearer-authenticated endpoints like `/v1/models`.
         * Default delegates to [get] so simple unit-test mocks remain compatible.
         */
        fun getWithHeaders(
            url: String,
            headers: Map<String, String> = emptyMap()
        ): HttpResponse = get(url)

        /**
         * Optional SSE streaming transport. Default implementation delegates to [postJson] so test
         * mocks work unchanged.
         */
        fun postStream(
            streamUrl: String,
            fallbackUrl: String,
            jsonBody: String,
            isCancelled: () -> Boolean,
            onAccumulatedText: (String) -> Unit
        ): HttpResponse = postJson(fallbackUrl, jsonBody)

        fun postStreamWithHeaders(
            streamUrl: String,
            fallbackUrl: String,
            jsonBody: String,
            headers: Map<String, String> = emptyMap(),
            parserMode: StreamParserMode = StreamParserMode.GEMINI_SSE,
            isCancelled: () -> Boolean,
            onAccumulatedText: (String) -> Unit
        ): HttpResponse = if (headers.isEmpty() && parserMode == StreamParserMode.GEMINI_SSE) {
            postStream(streamUrl, fallbackUrl, jsonBody, isCancelled, onAccumulatedText)
        } else {
            postJsonWithHeaders(fallbackUrl, jsonBody, headers)
        }
    }

    private val defaultTransport = object : Transport {
        override fun postJson(url: String, jsonBody: String): HttpResponse =
            postJsonWithHeaders(url, jsonBody, emptyMap())

        override fun postJsonWithHeaders(
            url: String,
            jsonBody: String,
            headers: Map<String, String>
        ): HttpResponse {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Connection", "Keep-Alive")
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
                connectTimeout = 8_500
                readTimeout = 20_000
            }
            activeJarvisConn.set(conn)
            return try {
                conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val okBody = (if (code in 200..299) {
                    runCatching { conn.inputStream.bufferedReader().use { it.readText() } }.getOrNull()
                } else null) ?: ""
                val errBody = (if (code !in 200..299) {
                    runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                } else null) ?: ""
                HttpResponse(code, okBody, errBody)
            } finally {
                activeJarvisConn.compareAndSet(conn, null)
                conn.disconnect()
            }
        }

        override fun postStream(
            streamUrl: String,
            fallbackUrl: String,
            jsonBody: String,
            isCancelled: () -> Boolean,
            onAccumulatedText: (String) -> Unit
        ): HttpResponse = postStreamWithHeaders(
            streamUrl = streamUrl,
            fallbackUrl = fallbackUrl,
            jsonBody = jsonBody,
            headers = emptyMap(),
            parserMode = StreamParserMode.GEMINI_SSE,
            isCancelled = isCancelled,
            onAccumulatedText = onAccumulatedText
        )

        override fun postStreamWithHeaders(
            streamUrl: String,
            fallbackUrl: String,
            jsonBody: String,
            headers: Map<String, String>,
            parserMode: StreamParserMode,
            isCancelled: () -> Boolean,
            onAccumulatedText: (String) -> Unit
        ): HttpResponse {
            val conn = (URL(streamUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "text/event-stream")
                setRequestProperty("Connection", "Keep-Alive")
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
                connectTimeout = 8_500
                readTimeout = 20_000
            }
            activeJarvisConn.set(conn)
            return try {
                conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code !in 200..299) {
                    val errBody = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
                    return HttpResponse(code, "", errBody)
                }
                val accumulated = StringBuilder()
                conn.inputStream.bufferedReader().use { reader ->
                    var line: String?
                    while (true) {
                        if (isCancelled()) break
                        line = reader.readLine() ?: break
                        val trimmed = line.trim()
                        if (!trimmed.startsWith("data:")) continue
                        val jsonChunk = trimmed.removePrefix("data:").trim()
                        if (jsonChunk.isEmpty() || jsonChunk == "[DONE]") continue
                        val partText = when (parserMode) {
                            StreamParserMode.GEMINI_SSE -> extractCandidateText(jsonChunk)
                            StreamParserMode.OPENAI_SSE -> BluesMindsAdapter.extractOpenAiDeltaText(jsonChunk)
                        }
                        if (!partText.isNullOrEmpty()) {
                            accumulated.append(partText)
                            onAccumulatedText(accumulated.toString())
                        }
                    }
                }
                val assembled = accumulated.toString()
                val syntheticBody = when (parserMode) {
                    StreamParserMode.GEMINI_SSE -> JSONObject().apply {
                        put("candidates", JSONArray().put(JSONObject().apply {
                            put("content", JSONObject().apply {
                                put("parts", JSONArray().put(JSONObject().put("text", assembled)))
                            })
                        }))
                    }.toString()
                    StreamParserMode.OPENAI_SSE -> JSONObject().apply {
                        put("choices", JSONArray().put(JSONObject().apply {
                            put("message", JSONObject().apply {
                                put("role", "assistant")
                                put("content", assembled)
                            })
                        }))
                    }.toString()
                }
                HttpResponse(code, syntheticBody, "")
            } finally {
                activeJarvisConn.compareAndSet(conn, null)
                conn.disconnect()
            }
        }

        override fun get(url: String): HttpResponse = getWithHeaders(url, emptyMap())

        override fun getWithHeaders(url: String, headers: Map<String, String>): HttpResponse {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
                connectTimeout = 12_000
                readTimeout = 12_000
            }
            return try {
                val code = conn.responseCode
                val okBody = (if (code in 200..299) {
                    runCatching { conn.inputStream.bufferedReader().use { it.readText() } }.getOrNull()
                } else null) ?: ""
                val errBody = (if (code !in 200..299) {
                    runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                } else null) ?: ""
                HttpResponse(code, okBody, errBody)
            } finally {
                conn.disconnect()
            }
        }
    }

    data class KeyRotationEvent(
        val fromLabel: String,
        val toLabel: String,
        val reasonEn: String,
        val reasonBn: String,
        val cooldownSec: Int
    )

    private val rotationListeners = CopyOnWriteArraySet<(KeyRotationEvent) -> Unit>()

    fun addRotationListener(listener: (KeyRotationEvent) -> Unit) {
        rotationListeners.add(listener)
    }

    fun removeRotationListener(listener: (KeyRotationEvent) -> Unit) {
        rotationListeners.remove(listener)
    }

    private fun emitRotation(ctx: Context?, event: KeyRotationEvent) {
        if (ctx != null) {
            val banner = if (AppLocale.isBangla(ctx)) {
                "⚡ ${event.fromLabel} লিমিট শেষ → ${event.toLabel}-এ সুইচ হয়েছে"
            } else {
                "⚡ ${event.fromLabel} limit hit → Auto-switched to ${event.toLabel}"
            }
            GeminiConfig.setLastRotationBanner(ctx, banner)
            if (AssistantPrefs.emoKeyboardCoachEnabled(ctx)) {
                EmoKeyboardCoachHub.reportKeyRotated(event.fromLabel, event.toLabel, event.cooldownSec)
            }
        }
        postMain {
            rotationListeners.forEach { listener ->
                runCatching { listener(event) }
            }
        }
    }

    data class PlannedStep(
        val command: Command,
        val labelEn: String,
        val labelBn: String
    )

    sealed class PlanOutcome {
        data class Tasks(
            val steps: List<PlannedStep>,
            val modelUsed: String,
            val keyLabelUsed: String? = null,
            val rotatedFromLabel: String? = null
        ) : PlanOutcome()

        data class Answer(
            val text: String,
            val modelUsed: String,
            val keyLabelUsed: String? = null,
            val rotatedFromLabel: String? = null
        ) : PlanOutcome()

        data class Unavailable(val errorMessage: String) : PlanOutcome()
    }

    sealed class JarvisTurnOutcome {
        data class Tasks(
            val steps: List<PlannedStep>,
            val spokenReply: String,
            val keepListening: Boolean,
            val modelUsed: String,
            val keyLabelUsed: String? = null,
            val rotatedFromLabel: String? = null,
            val preSpeech: String = "",
            val detectedLanguage: String = "auto",
        ) : JarvisTurnOutcome()

        data class Reply(
            val spokenReply: String,
            val keepListening: Boolean,
            val modelUsed: String,
            val keyLabelUsed: String? = null,
            val rotatedFromLabel: String? = null,
            val needsClarification: Boolean = false,
            val detectedLanguage: String = "auto",
        ) : JarvisTurnOutcome()

        data class Unavailable(val errorMessage: String) : JarvisTurnOutcome()
    }

    data class HealthResult(
        val ok: Boolean,
        val workingModel: String? = null,
        val latencyMs: Long = 0L,
        val messageEn: String,
        val messageBn: String,
        val httpCode: Int = 0
    )

    data class ChatTurn(
        val isUser: Boolean,
        val text: String,
        val keyLabel: String? = null,
        val modelUsed: String? = null,
        val latencyMs: Long = 0L,
        val rotatedFromLabel: String? = null,
        val isError: Boolean = false
    )

    data class FetchModelsResult(
        val ok: Boolean,
        val models: List<String> = emptyList(),
        val messageEn: String = "",
        val messageBn: String = "",
        val httpCode: Int = 0
    )

    data class ChatResult(
        val ok: Boolean,
        val replyText: String? = null,
        val modelUsed: String? = null,
        val latencyMs: Long = 0L,
        val errorEn: String? = null,
        val errorBn: String? = null,
        val httpCode: Int = 0,
        val keyLabelUsed: String? = null,
        val rotatedFromLabel: String? = null,
        val providerUsed: GeminiConfig.AiProvider? = null
    )

    private val COMMAND_TYPES = listOf(
        "open_app", "call", "youtube_search", "swipe", "scroll_and_inspect",
        "play_most_viewed", "media_step", "chrome_navigate",
        "in_app_search", "app_action", "play_screen_item", "submit_active_input",
        "click_text", "type_text", "play_pause", "like", "double_tap", "tap", "enter",
        "back", "home", "recents", "notifications", "quick_settings", "lock", "screenshot",
        "volume_up", "volume_down", "mute", "unmute", "close_all_apps", "close_app",
        "sleep", "stop_assistant", "panic_stop",
        "create_folder", "create_file", "app_chat", "app_call", "app_message",
        "open_camera", "take_photo", "set_alarm", "set_timer", "navigate",
        "web_search", "play_song", "save_note", "write_email", "write_sms",
        "open_system_settings", "read_screen", "unknown"
    )

    private fun plannerSystemPrompt(): String = """
        You are EMO, a smart bilingual (Bangla + Banglish + English) Android phone companion and assistant.
        Analyze the user's speech/request and return ONLY valid JSON with:
        - "kind": "tasks" if the user wants phone actions/automation (1 or multiple steps), OR "qa" if they are asking a question or talking conversationally.
        - If "kind" == "tasks": return "steps" as an ordered array of objects, each containing:
          - "label_en": short English step description (max 6 words)
          - "label_bn": short Bangla step description (max 6 words)
          - "action": object with "type" from: ${COMMAND_TYPES.joinToString(", ")} plus relevant fields.
        - If "kind" == "qa": return "answer" with a concise, friendly reply in the user's language (Bangla or English, 1-3 short sentences).

        Action fields:
        - open_app: "name" (e.g. "youtube", "tiktok", "whatsapp", "chrome", "imo")
        - youtube_search: "query", "most_viewed" (boolean)
        - in_app_search: "app_name" (optional, e.g. "youtube", "facebook"), "query"
        - scroll_and_inspect: "scrolls" (1..4, default 2), "direction" ("down"/"up") — use when user asks to scroll and look/check/browse a feed (e.g. "scroll kore dekho")
        - play_most_viewed: no extra fields — use when user says play/pick whichever video has the highest/most views ("konta beshi views sheta play koro")
        - swipe: "direction" ("up"/"down"/"left"/"right"), "scale" ("slight"/"normal"/"far")
        - media_step: "next" (true/false)
        - chrome_navigate: "query", "is_url" (boolean)
        - app_action: "action" ("like"/"comment"/"subscribe"/"follow"/"refresh"/"new_tab"/"fullscreen"/"end_call"/"speaker_on"/"speaker_off"), optional "app_name", "text"
        - play_screen_item: "index" (0-based integer)
        - click_text: "text"
        - type_text: "text"
        - app_chat: optional "app_name", "text", "send" (boolean)
        - app_call: "app_name", "contact", "video" (boolean)
        - app_message: "app_name", "contact", "text", "send" (boolean)
        - call: "target"
        - set_alarm: "hour24" (0..23), "minute" (0..59)
        - set_timer: "seconds"
        - navigate: "place"
        - web_search: "query"
        - play_song: "query"
        - save_note: "text"
        - write_email: "recipient", "subject", "body"
        - write_sms: "recipient", "text"
        - open_system_settings: "settings_target" ("wifi"/"bluetooth"/"display"/"sound"/"battery"/"storage"/"apps"/"location"/"accessibility"/"network")
        - read_screen: read or summarize visible screen items aloud to the user
        - play_pause, like, double_tap, tap, enter, submit_active_input, back, home, recents, notifications, quick_settings, lock, screenshot, volume_up, volume_down, mute, unmute, close_all_apps, close_app, sleep, stop_assistant, panic_stop, open_camera, take_photo.

        Example multi-step input: "1. Youtube open koro 2. search koro doraemon 3. scroll kore dekho 4. konta beshi views sheta play koro"
        -> kind="tasks", steps=[
          {label_en:"Open YouTube", label_bn:"YouTube খুলুন", action:{type:"open_app", name:"youtube"}},
          {label_en:"Search doraemon", label_bn:"doraemon সার্চ করুন", action:{type:"in_app_search", app_name:"youtube", query:"doraemon"}},
          {label_en:"Scroll & inspect feed", label_bn:"স্ক্রল করে দেখুন", action:{type:"scroll_and_inspect", scrolls:2, direction:"down"}},
          {label_en:"Play highest views video", label_bn:"বেশি ভিউয়ের ভিডিও চালান", action:{type:"play_most_viewed"}}
        ]
    """.trimIndent()

    private fun actionSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put("properties", JSONObject().apply {
            put("type", JSONObject().apply {
                put("type", "STRING")
                put("enum", JSONArray(COMMAND_TYPES))
            })
            put("name", JSONObject().put("type", "STRING"))
            put("target", JSONObject().put("type", "STRING"))
            put("query", JSONObject().put("type", "STRING"))
            put("most_viewed", JSONObject().put("type", "BOOLEAN"))
            put("direction", JSONObject().apply {
                put("type", "STRING")
                put("enum", JSONArray(listOf("up", "down", "left", "right")))
            })
            put("scale", JSONObject().apply {
                put("type", "STRING")
                put("enum", JSONArray(listOf("slight", "normal", "far")))
            })
            put("scrolls", JSONObject().put("type", "INTEGER"))
            put("next", JSONObject().put("type", "BOOLEAN"))
            put("is_url", JSONObject().put("type", "BOOLEAN"))
            put("action", JSONObject().apply {
                put("type", "STRING")
                put("enum", JSONArray(listOf("like", "comment", "subscribe", "follow", "refresh", "new_tab", "fullscreen", "end_call", "speaker_on", "speaker_off")))
            })
            put("index", JSONObject().put("type", "INTEGER"))
            put("text", JSONObject().put("type", "STRING"))
            put("parent_folder", JSONObject().put("type", "STRING"))
            put("ext", JSONObject().put("type", "STRING"))
            put("app_name", JSONObject().put("type", "STRING"))
            put("contact", JSONObject().put("type", "STRING"))
            put("video", JSONObject().put("type", "BOOLEAN"))
            put("send", JSONObject().put("type", "BOOLEAN"))
            put("hour24", JSONObject().put("type", "INTEGER"))
            put("minute", JSONObject().put("type", "INTEGER"))
            put("seconds", JSONObject().put("type", "INTEGER"))
            put("place", JSONObject().put("type", "STRING"))
            put("recipient", JSONObject().put("type", "STRING"))
            put("subject", JSONObject().put("type", "STRING"))
            put("body", JSONObject().put("type", "STRING"))
            put("settings_target", JSONObject().apply {
                put("type", "STRING")
                put("enum", JSONArray(listOf(
                    "wifi", "bluetooth", "display", "sound",
                    "battery", "storage", "apps", "location", "accessibility", "network"
                )))
            })
            put("steps", JSONObject().put("type", "INTEGER"))
        })
        put("required", JSONArray(listOf("type")))
    }

    private fun planSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put("properties", JSONObject().apply {
            put("kind", JSONObject().apply {
                put("type", "STRING")
                put("enum", JSONArray(listOf("tasks", "qa")))
            })
            put("answer", JSONObject().put("type", "STRING"))
            put("steps", JSONObject().apply {
                put("type", "ARRAY")
                put("items", JSONObject().apply {
                    put("type", "OBJECT")
                    put("properties", JSONObject().apply {
                        put("label_en", JSONObject().put("type", "STRING"))
                        put("label_bn", JSONObject().put("type", "STRING"))
                        put("action", actionSchema())
                    })
                    put("required", JSONArray(listOf("action")))
                })
            })
        })
        put("required", JSONArray(listOf("kind")))
    }

    /** Legacy single-command helper preserved for callers. */
    fun interpret(ctx: Context, spokenText: String, onResult: (Command?) -> Unit) {
        interpretPlan(ctx, spokenText) { outcome ->
            when (outcome) {
                is PlanOutcome.Tasks -> onResult(outcome.steps.firstOrNull()?.command)
                else -> onResult(null)
            }
        }
    }

    fun interpretPlan(ctx: Context, spokenText: String, onResult: (PlanOutcome) -> Unit) {
        val summary = GeminiConfig.poolSummary(ctx)
        val hasAnySource = GeminiConfig.hasKey(ctx) || summary.totalUserKeys > 0
        if (!hasAnySource || spokenText.isBlank()) {
            postMain { onResult(PlanOutcome.Unavailable("No AI API key configured")) }
            return
        }
        Thread {
            val outcome = interpretPlanWithAutoRouteSync(ctx, spokenText, defaultTransport)
            postMain { onResult(outcome) }
        }.start()
    }

    fun testKeyHealth(
        ctx: Context,
        rawKeyOverride: String? = null,
        providerOverride: GeminiConfig.AiProvider? = null,
        onResult: (HealthResult) -> Unit
    ) {
        val key = rawKeyOverride?.trim()?.takeIf { it.isNotEmpty() } ?: GeminiConfig.getKey(ctx)
        if (key.isBlank()) {
            postMain {
                onResult(
                    HealthResult(
                        ok = false,
                        messageEn = "No API key entered or saved.",
                        messageBn = "কোনো AI API key দেওয়া বা সেভ করা নেই।"
                    )
                )
            }
            return
        }
        Thread {
            val res = testKeyHealthSync(ctx, key, defaultTransport, providerOverride)
            postMain { onResult(res) }
        }.start()
    }

    fun testAllKeys(
        ctx: Context,
        onSlotTested: (slot: GeminiConfig.GeminiKeySlot, health: HealthResult) -> Unit,
        onFinished: (readyCount: Int, totalCount: Int) -> Unit
    ) {
        val slots = GeminiConfig.getKeySlots(ctx)
        if (slots.isEmpty()) {
            postMain { onFinished(0, 0) }
            return
        }
        Thread {
            var okCount = 0
            for (slot in slots) {
                val res = testKeyHealthSync(ctx, slot.apiKey, defaultTransport, slot.provider)
                if (res.ok) okCount++
                postMain { onSlotTested(slot, res) }
            }
            postMain { onFinished(okCount, slots.size) }
        }.start()
    }

    fun fetchBluesMindsModels(
        ctx: Context,
        rawKeyOverride: String? = null,
        onResult: (FetchModelsResult) -> Unit
    ) {
        val key = rawKeyOverride?.trim()?.takeIf { it.isNotEmpty() }
            ?: GeminiConfig.getKeySlots(ctx)
                .firstOrNull { it.provider == GeminiConfig.AiProvider.BLUESMINDS && it.isReady() }
                ?.apiKey
            ?: GeminiConfig.getKeySlots(ctx)
                .firstOrNull { it.provider == GeminiConfig.AiProvider.BLUESMINDS }
                ?.apiKey
            ?: ""
        if (key.isBlank()) {
            postMain {
                onResult(
                    FetchModelsResult(
                        ok = false,
                        messageEn = "Add or paste a BluesMinds (sk-...) API key first to fetch live models.",
                        messageBn = "লাইভ মডেল আনতে আগে একটি BluesMinds (sk-...) API key দিন।"
                    )
                )
            }
            return
        }
        Thread {
            val res = fetchBluesMindsModelsSync(ctx, key, defaultTransport)
            postMain { onResult(res) }
        }.start()
    }

    fun chat(
        ctx: Context,
        history: List<ChatTurn>,
        userMessage: String,
        rawKeyOverride: String? = null,
        onResult: (ChatResult) -> Unit
    ) {
        val override = rawKeyOverride?.trim()?.takeIf { it.isNotEmpty() }
        val summary = GeminiConfig.poolSummary(ctx)
        if (override == null && !GeminiConfig.hasKey(ctx) && summary.totalUserKeys == 0) {
            postMain {
                onResult(
                    ChatResult(
                        ok = false,
                        errorEn = "Add or save at least one Gemini or BluesMinds API key in the API Vault first.",
                        errorBn = "আগে API Vault-এ অন্তত একটি Gemini বা BluesMinds API key যোগ করুন।"
                    )
                )
            }
            return
        }
        if (userMessage.isBlank()) {
            postMain {
                onResult(
                    ChatResult(
                        ok = false,
                        errorEn = "Type a message to send.",
                        errorBn = "পাঠানোর জন্য কিছু লিখুন।"
                    )
                )
            }
            return
        }
        Thread {
            val res = if (override != null) {
                chatSync(ctx, override, history, userMessage, defaultTransport)
            } else {
                chatWithAutoRouteSync(ctx, history, userMessage, defaultTransport)
            }
            postMain { onResult(res) }
        }.start()
    }

    // ------------------------------------------------------------ Core Sync Engine (Unit Testable)

    internal fun candidateModels(
        ctx: Context?,
        key: String,
        transport: Transport? = null,
        preferFastLite: Boolean = false
    ): List<String> {
        val list = LinkedHashSet<String>()
        val cached = if (ctx != null) GeminiConfig.getCachedWorkingModel(ctx, key) else null
        if (preferFastLite) {
            if (cached != null && (cached.contains("lite", ignoreCase = true) || cached.contains("2.0"))) {
                list.add(cached)
            }
            list.addAll(GeminiConfig.FAST_FALLBACK_MODELS)
            if (cached != null) list.add(cached)
        } else {
            if (cached != null) list.add(cached)
            list.addAll(GeminiConfig.FALLBACK_MODELS)
        }
        if (transport != null && list.isEmpty()) {
            list.addAll(discoverModelsSync(key, transport))
        }
        return list.toList()
    }

    internal fun candidateBluesMindsModels(
        ctx: Context?,
        key: String,
        slot: GeminiConfig.GeminiKeySlot? = null
    ): List<String> {
        val list = LinkedHashSet<String>()
        slot?.customModel?.trim()?.takeIf { it.isNotEmpty() }?.let { list.add(it) }
        if (ctx != null) {
            val selected = GeminiConfig.getSelectedBluesMindsModel(ctx)
            if (selected.isNotBlank()) list.add(selected)
        }
        slot?.cachedModel?.trim()?.takeIf { it.isNotEmpty() }?.let { list.add(it) }
        val cached = if (ctx != null) GeminiConfig.getCachedWorkingModel(ctx, key) else null
        if (!cached.isNullOrBlank()) list.add(cached)
        if (ctx != null) {
            GeminiConfig.getFetchedBluesMindsModels(ctx).take(4).forEach { list.add(it) }
        }
        list.addAll(GeminiConfig.BLUESMINDS_FALLBACK_MODELS)
        return list.toList()
    }

    internal fun fetchBluesMindsModelsSync(
        ctx: Context?,
        key: String,
        transport: Transport = defaultTransport
    ): FetchModelsResult {
        val cleanKey = key.trim()
        if (cleanKey.isBlank()) {
            return FetchModelsResult(
                ok = false,
                messageEn = "No BluesMinds API key supplied.",
                messageBn = "কোনো BluesMinds API key পাওয়া যায়নি।"
            )
        }
        return try {
            val headers = mapOf("Authorization" to "Bearer $cleanKey")
            val resp = transport.getWithHeaders(GeminiConfig.BLUESMINDS_MODELS_ENDPOINT, headers)
            if (resp.code in 200..299) {
                val models = BluesMindsAdapter.parseModelsList(resp.body)
                if (models.isNotEmpty()) {
                    if (ctx != null) {
                        GeminiConfig.setFetchedBluesMindsModels(ctx, models)
                    }
                    FetchModelsResult(
                        ok = true,
                        models = models,
                        messageEn = "Loaded ${models.size} live models from BluesMinds.",
                        messageBn = "BluesMinds থেকে ${models.size} টি লাইভ মডেল লোড হয়েছে।",
                        httpCode = resp.code
                    )
                } else {
                    FetchModelsResult(
                        ok = false,
                        messageEn = "Connected, but no models were listed. You can still enter a model ID manually.",
                        messageBn = "কানেক্ট হয়েছে কিন্তু কোনো মডেল তালিকা পাওয়া যায়নি। ম্যানুয়ালি মডেল দিন।",
                        httpCode = resp.code
                    )
                }
            } else {
                val (en, bn) = formatError(resp.code, resp.errorBody, null, GeminiConfig.AiProvider.BLUESMINDS)
                FetchModelsResult(ok = false, messageEn = en, messageBn = bn, httpCode = resp.code)
            }
        } catch (e: Exception) {
            val (en, bn) = formatError(0, "", e, GeminiConfig.AiProvider.BLUESMINDS)
            FetchModelsResult(ok = false, messageEn = en, messageBn = bn)
        }
    }

    internal fun discoverModelsSync(key: String, transport: Transport): List<String> {
        return try {
            val encodedKey = URLEncoder.encode(key.trim(), "UTF-8")
            val resp = transport.get(String.format(LIST_MODELS_FMT, encodedKey))
            if (resp.code !in 200..299) return emptyList()
            parseDiscoveredModels(resp.body)
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal fun parseDiscoveredModels(jsonBody: String): List<String> = runCatching {
        val arr = JSONObject(jsonBody).optJSONArray("models") ?: return emptyList()
        val found = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val rawName = obj.optString("name").removePrefix("models/").trim()
            if (rawName.isEmpty()) continue
            val methods = obj.optJSONArray("supportedGenerationMethods") ?: continue
            var supportsGen = false
            for (m in 0 until methods.length()) {
                if (methods.optString(m) == "generateContent") {
                    supportsGen = true
                    break
                }
            }
            if (!supportsGen) continue
            if (rawName.contains("flash", ignoreCase = true) || rawName.contains("gemini", ignoreCase = true)) {
                found.add(rawName)
            }
        }
        found.sortedByDescending { name ->
            when {
                name == "gemini-2.5-flash" -> 100
                name.startsWith("gemini-2.5-flash") -> 90
                name.contains("2.5") && name.contains("flash") -> 85
                name.startsWith("gemini-2.0-flash") -> 75
                name.contains("flash") -> 60
                else -> 20
            }
        }
    }.getOrDefault(emptyList())

    internal fun interpretPlanSync(
        ctx: Context?,
        key: String,
        spokenText: String,
        transport: Transport
    ): PlanOutcome {
        val (bodyWithSchema, bodyJsonOnly) = buildPlanPayloads(spokenText)
        val callResult = executeAcrossModels(ctx, key, bodyWithSchema, transport, fallbackBodyJson = bodyJsonOnly)
        if (!callResult.ok) {
            return PlanOutcome.Unavailable(callResult.errorEn ?: "Gemini request failed")
        }
        val replyText = callResult.text.orEmpty()
        val parsed = parsePlanJson(replyText, callResult.modelUsed ?: GeminiConfig.DEFAULT_MODEL)
        if (parsed != null) return parsed
        return PlanOutcome.Unavailable("Could not parse Gemini response")
    }

    internal fun interpretPlanWithAutoRouteSync(
        ctx: Context,
        spokenText: String,
        transport: Transport
    ): PlanOutcome {
        val fastMode = AssistantPrefs.fastAiModeEnabled(ctx)
        val (bodyWithSchema, bodyJsonOnly) = buildPlanPayloads(spokenText)
        val callResult = executeWithAutoRoutingSync(
            ctx = ctx,
            primaryBodyJson = bodyWithSchema,
            transport = transport,
            fallbackBodyJson = bodyJsonOnly,
            preferFastLite = fastMode
        )
        if (!callResult.ok) {
            return PlanOutcome.Unavailable(callResult.errorEn ?: "Gemini request failed")
        }
        val replyText = callResult.text.orEmpty()
        val parsed = parsePlanJson(replyText, callResult.modelUsed ?: GeminiConfig.DEFAULT_MODEL)
        return when (parsed) {
            is PlanOutcome.Tasks -> parsed.copy(
                keyLabelUsed = callResult.keyLabelUsed,
                rotatedFromLabel = callResult.rotatedFromLabel
            )
            is PlanOutcome.Answer -> parsed.copy(
                keyLabelUsed = callResult.keyLabelUsed,
                rotatedFromLabel = callResult.rotatedFromLabel
            )
            else -> PlanOutcome.Unavailable("Could not parse Gemini response")
        }
    }

    private fun buildPlanPayloads(spokenText: String): Pair<String, String> {
        val bodyWithSchema = JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", plannerSystemPrompt())))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", spokenText)))
            }))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("responseSchema", planSchema())
                put("temperature", 0.2)
                put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
            })
        }
        val bodyJsonOnly = JSONObject(bodyWithSchema.toString()).apply {
            getJSONObject("generationConfig").apply {
                remove("responseSchema")
                remove("thinkingConfig")
            }
        }
        return bodyWithSchema.toString() to bodyJsonOnly.toString()
    }

    internal fun testKeyHealthSync(
        ctx: Context?,
        key: String,
        transport: Transport,
        providerOverride: GeminiConfig.AiProvider? = null
    ): HealthResult {
        val started = SystemClock.elapsedRealtime()
        val body = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", "Reply with OK")))
            }))
            put("generationConfig", JSONObject().apply {
                put("maxOutputTokens", 16)
                put("temperature", 0.0)
            })
        }

        val slotMatch = if (ctx != null) GeminiConfig.getKeySlots(ctx).firstOrNull { it.apiKey == key.trim() } else null
        val slotForTest = slotMatch ?: providerOverride?.let { p ->
            GeminiConfig.GeminiKeySlot(id = "__probe__", label = p.displayName, apiKey = key.trim(), provider = p)
        }

        val res = executeAcrossModels(
            ctx = ctx,
            key = key,
            primaryBodyJson = body.toString(),
            transport = transport,
            stopImmediatelyOnQuota = false,
            slot = slotForTest
        )
        val latency = (SystemClock.elapsedRealtime() - started).coerceAtLeast(1L)
        return if (res.ok && !res.modelUsed.isNullOrBlank()) {
            if (ctx != null) {
                GeminiConfig.markSlotSuccess(ctx, key, res.modelUsed)
            }
            HealthResult(
                ok = true,
                workingModel = res.modelUsed,
                latencyMs = latency,
                messageEn = "Working ✓ · ${res.providerUsed.displayName} · ${res.modelUsed} · ${latency}ms",
                messageBn = "কাজ করছে ✓ · ${res.providerUsed.displayName} · ${res.modelUsed} · ${latency}ms",
                httpCode = res.httpCode
            )
        } else {
            if (ctx != null) {
                when {
                    res.quotaExhausted -> GeminiConfig.markSlotCooldown(
                        ctx,
                        key,
                        res.retryDelayMs,
                        res.errorEn ?: "Quota limit"
                    )
                    res.invalidKey -> GeminiConfig.markSlotInvalid(
                        ctx,
                        key,
                        res.errorEn ?: "Invalid key"
                    )
                }
            }
            HealthResult(
                ok = false,
                workingModel = null,
                latencyMs = latency,
                messageEn = res.errorEn ?: "API key check failed",
                messageBn = res.errorBn ?: "API key কাজ করছে না",
                httpCode = res.httpCode
            )
        }
    }

    internal fun chatSync(
        ctx: Context?,
        key: String,
        history: List<ChatTurn>,
        userMessage: String,
        transport: Transport
    ): ChatResult {
        val started = SystemClock.elapsedRealtime()
        val bodyJson = buildChatPayload(history, userMessage)
        val res = executeAcrossModels(ctx, key, bodyJson, transport)
        val latency = (SystemClock.elapsedRealtime() - started).coerceAtLeast(1L)
        return if (res.ok && !res.text.isNullOrBlank()) {
            if (ctx != null) GeminiConfig.markSlotSuccess(ctx, key, res.modelUsed ?: GeminiConfig.DEFAULT_MODEL)
            ChatResult(
                ok = true,
                replyText = res.text.trim(),
                modelUsed = res.modelUsed,
                latencyMs = latency,
                httpCode = res.httpCode,
                providerUsed = res.providerUsed
            )
        } else {
            ChatResult(
                ok = false,
                latencyMs = latency,
                errorEn = res.errorEn ?: "No reply received from AI.",
                errorBn = res.errorBn ?: "AI থেকে কোনো উত্তর আসেনি।",
                httpCode = res.httpCode
            )
        }
    }

    internal fun chatWithAutoRouteSync(
        ctx: Context,
        history: List<ChatTurn>,
        userMessage: String,
        transport: Transport
    ): ChatResult {
        val started = SystemClock.elapsedRealtime()
        val bodyJson = buildChatPayload(history, userMessage)
        val res = executeWithAutoRoutingSync(ctx, bodyJson, transport)
        val latency = (SystemClock.elapsedRealtime() - started).coerceAtLeast(1L)
        return if (res.ok && !res.text.isNullOrBlank()) {
            ChatResult(
                ok = true,
                replyText = res.text.trim(),
                modelUsed = res.modelUsed,
                latencyMs = latency,
                httpCode = res.httpCode,
                keyLabelUsed = res.keyLabelUsed,
                rotatedFromLabel = res.rotatedFromLabel,
                providerUsed = res.providerUsed
            )
        } else {
            ChatResult(
                ok = false,
                latencyMs = latency,
                errorEn = res.errorEn ?: "No reply received from AI.",
                errorBn = res.errorBn ?: "AI থেকে কোনো উত্তর আসেনি।",
                httpCode = res.httpCode
            )
        }
    }

    private fun buildChatPayload(history: List<ChatTurn>, userMessage: String): String {
        val contents = JSONArray()
        history.filter { !it.isError && it.text.isNotBlank() }.takeLast(8).forEach { turn ->
            contents.put(JSONObject().apply {
                put("role", if (turn.isUser) "user" else "model")
                put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
            })
        }
        contents.put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
        })

        return JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put(
                    "text",
                    "You are EMO, a warm, helpful bilingual (Bangla + English) phone assistant. Answer concisely and naturally in the same language the user writes in."
                )))
            })
            put("contents", contents)
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.5)
                put("maxOutputTokens", 512)
            })
        }.toString()
    }

    internal data class ExecutionOutcome(
        val ok: Boolean,
        val text: String? = null,
        val modelUsed: String? = null,
        val httpCode: Int = 0,
        val errorEn: String? = null,
        val errorBn: String? = null,
        val quotaExhausted: Boolean = false,
        val invalidKey: Boolean = false,
        val retryDelayMs: Long = GeminiConfig.DEFAULT_COOLDOWN_MS,
        val keyLabelUsed: String? = null,
        val rotatedFromLabel: String? = null,
        val providerUsed: GeminiConfig.AiProvider = GeminiConfig.AiProvider.GEMINI
    )

    internal fun isQuotaOrTokenLimitError(httpCode: Int, errBody: String): Boolean {
        if (httpCode == 429) return true
        val lower = errBody.lowercase()
        return lower.contains("resource_exhausted") ||
            lower.contains("insufficient_quota") ||
            lower.contains("rate_limit_exceeded") ||
            lower.contains("quota") ||
            lower.contains("rate limit") ||
            lower.contains("rate_limit") ||
            lower.contains("token limit") ||
            lower.contains("tokens per") ||
            lower.contains("too many requests") ||
            lower.contains("limit exceeded") ||
            lower.contains("credit balance")
    }

    internal fun isInvalidKeyError(httpCode: Int, errBody: String): Boolean {
        if (httpCode == 401 || httpCode == 403) return true
        if (httpCode == 400) {
            return errBody.contains("API_KEY_INVALID", true) ||
                errBody.contains("API key not valid", true) ||
                errBody.contains("API key expired", true) ||
                errBody.contains("invalid_api_key", true) ||
                errBody.contains("incorrect api key", true)
        }
        return false
    }

    internal fun parseRetryDelayMs(errBody: String): Long {
        val m = Regex("""(?:retryDelay["']?\s*:\s*["']?|retry in\s+)(\d+(?:\.\d+)?)s""", RegexOption.IGNORE_CASE)
            .find(errBody)
        val sec = m?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        return if (sec != null && sec > 0.0) {
            ((sec * 1000.0).toLong()).coerceIn(15_000L, 300_000L)
        } else {
            GeminiConfig.DEFAULT_COOLDOWN_MS
        }
    }

    internal fun executeWithAutoRoutingSync(
        ctx: Context,
        primaryBodyJson: String,
        transport: Transport,
        fallbackBodyJson: String? = null,
        preferFastLite: Boolean = false,
        useStreaming: Boolean = false,
        isCancelled: (() -> Boolean)? = null,
        onStreamText: ((String) -> Unit)? = null
    ): ExecutionOutcome {
        val candidates = GeminiConfig.orderedCandidateSlots(ctx)
        if (candidates.isEmpty()) {
            val summary = GeminiConfig.poolSummary(ctx)
            if (summary.cooldownCount > 0 && summary.soonestCooldownSec > 0) {
                val sec = summary.soonestCooldownSec
                if (AssistantPrefs.emoKeyboardCoachEnabled(ctx)) {
                    EmoKeyboardCoachHub.reportAiLimitExhausted(sec, summary.totalUserKeys, missingKey = false)
                }
                return ExecutionOutcome(
                    ok = false,
                    httpCode = 429,
                    quotaExhausted = true,
                    errorEn = "All ${summary.totalUserKeys} API keys hit their token/quota limit. Auto-recovering in ${sec}s.",
                    errorBn = "সব ${summary.totalUserKeys}টি API key-র টোকেন লিমিট শেষ। ${sec} সেকেন্ড পর আবার সচল হবে।"
                )
            }
            if (AssistantPrefs.emoKeyboardCoachEnabled(ctx)) {
                EmoKeyboardCoachHub.reportAiLimitExhausted(0, summary.totalUserKeys, missingKey = true)
            }
            return ExecutionOutcome(
                ok = false,
                errorEn = "No healthy Gemini or BluesMinds API key available. Open API Vault to add or reset keys.",
                errorBn = "কোনো সচল Gemini বা BluesMinds API key নেই। API Vault থেকে নতুন key যোগ বা রিসেট করুন।"
            )
        }

        var firstRotatedFromLabel: String? = null
        var lastRotationReasonEn = ""
        var lastRotationReasonBn = ""
        var lastRotationCooldownSec = 60
        var lastFailure = ExecutionOutcome(ok = false)

        for (index in candidates.indices) {
            if (isCancelled?.invoke() == true) {
                return ExecutionOutcome(ok = false, errorEn = "Interrupted by user", errorBn = "ব্যবহারকারী থামিয়েছেন")
            }
            val slot = candidates[index]
            val hasMoreKeys = index < candidates.lastIndex
            val res = executeAcrossModels(
                ctx = ctx,
                key = slot.apiKey,
                primaryBodyJson = primaryBodyJson,
                transport = transport,
                fallbackBodyJson = fallbackBodyJson,
                stopImmediatelyOnQuota = hasMoreKeys,
                preferFastLite = preferFastLite,
                useStreaming = useStreaming,
                isCancelled = isCancelled,
                onStreamText = onStreamText,
                slot = slot
            )
            if (isCancelled?.invoke() == true) {
                return ExecutionOutcome(ok = false, errorEn = "Interrupted by user", errorBn = "ব্যবহারকারী থামিয়েছেন")
            }
            if (res.ok && !res.modelUsed.isNullOrBlank()) {
                GeminiConfig.markSlotSuccess(ctx, slot.apiKey, res.modelUsed)
                if (firstRotatedFromLabel != null && firstRotatedFromLabel != slot.label) {
                    emitRotation(
                        ctx,
                        KeyRotationEvent(
                            fromLabel = firstRotatedFromLabel,
                            toLabel = slot.label,
                            reasonEn = lastRotationReasonEn,
                            reasonBn = lastRotationReasonBn,
                            cooldownSec = lastRotationCooldownSec
                        )
                    )
                }
                return res.copy(
                    keyLabelUsed = slot.label,
                    rotatedFromLabel = firstRotatedFromLabel,
                    providerUsed = slot.provider
                )
            }

            lastFailure = res
            if (res.quotaExhausted) {
                GeminiConfig.markSlotCooldown(
                    ctx,
                    slot.apiKey,
                    res.retryDelayMs,
                    res.errorEn ?: "Token/quota limit"
                )
                if (firstRotatedFromLabel == null) firstRotatedFromLabel = slot.label
                lastRotationReasonEn = "Token/quota limit reached"
                lastRotationReasonBn = "টোকেন/কোটা লিমিট শেষ"
                lastRotationCooldownSec = ((res.retryDelayMs + 999L) / 1000L).toInt()
                AssistantLog.w("Auto-router: ${slot.label} (${slot.provider}) hit quota/token limit -> routing to next key")
                continue
            }

            if (res.invalidKey) {
                GeminiConfig.markSlotInvalid(ctx, slot.apiKey, res.errorEn ?: "Invalid API key")
                if (firstRotatedFromLabel == null) firstRotatedFromLabel = slot.label
                lastRotationReasonEn = "Invalid or blocked key"
                lastRotationReasonBn = "ভুল বা ব্লক করা key"
                lastRotationCooldownSec = 0
                AssistantLog.w("Auto-router: ${slot.label} (${slot.provider}) invalid (${res.httpCode}) -> routing to next key")
                continue
            }

            // Network or non-key transient error: still allow fallback if another key exists, otherwise fail cleanly
            if (!hasMoreKeys) break
        }

        val summary = GeminiConfig.poolSummary(ctx)
        val exhaustedSummaryEn = if (candidates.size >= 2 && lastFailure.quotaExhausted) {
            val sec = summary.soonestCooldownSec.takeIf { it > 0 } ?: 60
            "All ${candidates.size} API keys hit quota/token limits. Next key cools down in ${sec}s."
        } else {
            lastFailure.errorEn ?: "AI request failed"
        }
        val exhaustedSummaryBn = if (candidates.size >= 2 && lastFailure.quotaExhausted) {
            val sec = summary.soonestCooldownSec.takeIf { it > 0 } ?: 60
            "সবগুলো (${candidates.size}টি) API key-র লিমিট শেষ। ${sec} সেকেন্ড পর আবার চেষ্টা করুন।"
        } else {
            lastFailure.errorBn ?: "AI-র সাথে কাজ করা যায়নি।"
        }
        if (AssistantPrefs.emoKeyboardCoachEnabled(ctx)) {
            if (lastFailure.quotaExhausted) {
                val sec = summary.soonestCooldownSec.takeIf { it > 0 } ?: 60
                EmoKeyboardCoachHub.reportAiLimitExhausted(sec, candidates.size, missingKey = false)
            } else {
                EmoKeyboardCoachHub.reportAiError(exhaustedSummaryEn, exhaustedSummaryBn)
            }
        }
        return lastFailure.copy(
            errorEn = exhaustedSummaryEn,
            errorBn = exhaustedSummaryBn
        )
    }

    private fun executeAcrossModels(
        ctx: Context?,
        key: String,
        primaryBodyJson: String,
        transport: Transport,
        fallbackBodyJson: String? = null,
        stopImmediatelyOnQuota: Boolean = false,
        preferFastLite: Boolean = false,
        useStreaming: Boolean = false,
        isCancelled: (() -> Boolean)? = null,
        onStreamText: ((String) -> Unit)? = null,
        slot: GeminiConfig.GeminiKeySlot? = null
    ): ExecutionOutcome {
        val cleanKey = key.trim()
        val provider = slot?.provider ?: GeminiConfig.detectProvider(cleanKey)
        if (provider == GeminiConfig.AiProvider.BLUESMINDS) {
            return executeAcrossBluesMindsModels(
                ctx = ctx,
                cleanKey = cleanKey,
                primaryBodyJson = primaryBodyJson,
                transport = transport,
                fallbackBodyJson = fallbackBodyJson,
                stopImmediatelyOnQuota = stopImmediatelyOnQuota,
                useStreaming = useStreaming,
                isCancelled = isCancelled,
                onStreamText = onStreamText,
                slot = slot
            )
        }

        val encodedKey = runCatching { URLEncoder.encode(cleanKey, "UTF-8") }.getOrDefault(cleanKey)
        val tried = LinkedHashSet<String>()
        val queue = ArrayDeque(candidateModels(ctx, cleanKey, null, preferFastLite = preferFastLite))
        var discoveredOnce = false

        var lastCode = 0
        var lastErrBody = ""
        var lastException: Exception? = null
        var sawQuota = false
        var sawInvalidKey = false
        var retryDelayMs = GeminiConfig.DEFAULT_COOLDOWN_MS

        while (queue.isNotEmpty()) {
            if (isCancelled?.invoke() == true) break
            val model = queue.removeFirst()
            if (!tried.add(model)) continue

            val attemptBodies = if (fallbackBodyJson != null) {
                listOf(primaryBodyJson, fallbackBodyJson)
            } else {
                listOf(primaryBodyJson)
            }

            var stopAllAttempts = false
            for ((idx, payload) in attemptBodies.withIndex()) {
                if (isCancelled?.invoke() == true) {
                    stopAllAttempts = true
                    break
                }
                try {
                    val url = String.format(ENDPOINT_FMT, model, encodedKey)
                    val resp = if (useStreaming) {
                        val sUrl = String.format(STREAM_ENDPOINT_FMT, model, encodedKey)
                        transport.postStream(
                            streamUrl = sUrl,
                            fallbackUrl = url,
                            jsonBody = payload,
                            isCancelled = { isCancelled?.invoke() == true },
                            onAccumulatedText = { acc -> onStreamText?.invoke(acc) }
                        )
                    } else {
                        transport.postJson(url, payload)
                    }
                    lastCode = resp.code
                    lastErrBody = resp.errorBody

                    if (resp.code in 200..299) {
                        val candidateText = extractCandidateText(resp.body)
                        if (!candidateText.isNullOrBlank()) {
                            if (ctx != null) GeminiConfig.setCachedWorkingModel(ctx, cleanKey, model)
                            return ExecutionOutcome(
                                ok = true,
                                text = candidateText,
                                modelUsed = model,
                                httpCode = resp.code,
                                providerUsed = GeminiConfig.AiProvider.GEMINI
                            )
                        }
                        break
                    }

                    AssistantLog.w("Gemini ($model) HTTP ${resp.code}: ${resp.errorBody.take(200)}")

                    if (isInvalidKeyError(resp.code, resp.errorBody)) {
                        if (ctx != null) GeminiConfig.clearCachedModel(ctx)
                        sawInvalidKey = true
                        stopAllAttempts = true
                        break
                    }

                    if (resp.code == 400 && idx == 0 && fallbackBodyJson != null) {
                        continue
                    }

                    if (isQuotaOrTokenLimitError(resp.code, resp.errorBody)) {
                        sawQuota = true
                        retryDelayMs = parseRetryDelayMs(resp.errorBody)
                        if (stopImmediatelyOnQuota) {
                            stopAllAttempts = true
                        }
                        break
                    }

                    // 404 (model not found for key) -> try model discovery once and continue cascade
                    if (resp.code == 404 && !discoveredOnce) {
                        discoveredOnce = true
                        discoverModelsSync(cleanKey, transport).forEach { m ->
                            if (m !in tried && !queue.contains(m)) queue.addLast(m)
                        }
                    }
                    break
                } catch (e: Exception) {
                    lastException = e
                    AssistantLog.w("Gemini ($model) request exception", e)
                    break
                }
            }
            if (stopAllAttempts) break
        }

        val (en, bn) = formatError(lastCode, lastErrBody, lastException, GeminiConfig.AiProvider.GEMINI)
        return ExecutionOutcome(
            ok = false,
            httpCode = lastCode,
            errorEn = en,
            errorBn = bn,
            quotaExhausted = sawQuota,
            invalidKey = sawInvalidKey,
            retryDelayMs = retryDelayMs,
            providerUsed = GeminiConfig.AiProvider.GEMINI
        )
    }

    private fun executeAcrossBluesMindsModels(
        ctx: Context?,
        cleanKey: String,
        primaryBodyJson: String,
        transport: Transport,
        fallbackBodyJson: String? = null,
        stopImmediatelyOnQuota: Boolean = false,
        useStreaming: Boolean = false,
        isCancelled: (() -> Boolean)? = null,
        onStreamText: ((String) -> Unit)? = null,
        slot: GeminiConfig.GeminiKeySlot? = null
    ): ExecutionOutcome {
        val headers = mapOf("Authorization" to "Bearer $cleanKey")
        val tried = LinkedHashSet<String>()
        val queue = ArrayDeque(candidateBluesMindsModels(ctx, cleanKey, slot))
        var discoveredOnce = false

        var lastCode = 0
        var lastErrBody = ""
        var lastException: Exception? = null
        var sawQuota = false
        var sawInvalidKey = false
        var retryDelayMs = GeminiConfig.DEFAULT_COOLDOWN_MS

        val sourceJson = fallbackBodyJson ?: primaryBodyJson
        val wantsJson = BluesMindsAdapter.wantsJsonResponse(sourceJson)

        while (queue.isNotEmpty()) {
            if (isCancelled?.invoke() == true) break
            val model = queue.removeFirst()
            if (!tried.add(model)) continue

            val formatFlags = if (wantsJson) listOf(true, false) else listOf(false)
            var stopAllAttempts = false

            for ((idx, includeRespFormat) in formatFlags.withIndex()) {
                if (isCancelled?.invoke() == true) {
                    stopAllAttempts = true
                    break
                }
                try {
                    val payload = BluesMindsAdapter.translateGeminiPayloadToOpenAi(
                        geminiJson = sourceJson,
                        model = model,
                        stream = useStreaming,
                        includeResponseFormat = includeRespFormat
                    )
                    val resp = if (useStreaming) {
                        transport.postStreamWithHeaders(
                            streamUrl = GeminiConfig.BLUESMINDS_CHAT_ENDPOINT,
                            fallbackUrl = GeminiConfig.BLUESMINDS_CHAT_ENDPOINT,
                            jsonBody = payload,
                            headers = headers,
                            parserMode = StreamParserMode.OPENAI_SSE,
                            isCancelled = { isCancelled?.invoke() == true },
                            onAccumulatedText = { acc -> onStreamText?.invoke(acc) }
                        )
                    } else {
                        transport.postJsonWithHeaders(
                            url = GeminiConfig.BLUESMINDS_CHAT_ENDPOINT,
                            jsonBody = payload,
                            headers = headers
                        )
                    }
                    lastCode = resp.code
                    lastErrBody = resp.errorBody

                    if (resp.code in 200..299) {
                        val replyText = BluesMindsAdapter.extractOpenAiText(resp.body)
                            ?: extractCandidateText(resp.body)
                        if (!replyText.isNullOrBlank()) {
                            if (ctx != null) GeminiConfig.setCachedWorkingModel(ctx, cleanKey, model)
                            return ExecutionOutcome(
                                ok = true,
                                text = replyText,
                                modelUsed = model,
                                httpCode = resp.code,
                                providerUsed = GeminiConfig.AiProvider.BLUESMINDS
                            )
                        }
                        break
                    }

                    AssistantLog.w("BluesMinds ($model) HTTP ${resp.code}: ${resp.errorBody.take(200)}")

                    if (isInvalidKeyError(resp.code, resp.errorBody)) {
                        sawInvalidKey = true
                        stopAllAttempts = true
                        break
                    }

                    // If response_format=json_object isn't supported by this model, retry without it
                    if ((resp.code == 400 || resp.code == 422) && idx == 0 && includeRespFormat) {
                        continue
                    }

                    if (isQuotaOrTokenLimitError(resp.code, resp.errorBody)) {
                        sawQuota = true
                        retryDelayMs = parseRetryDelayMs(resp.errorBody)
                        if (stopImmediatelyOnQuota) {
                            stopAllAttempts = true
                        }
                        break
                    }

                    if ((resp.code == 404 || resp.errorBody.contains("model", true)) && !discoveredOnce) {
                        discoveredOnce = true
                        val live = fetchBluesMindsModelsSync(ctx, cleanKey, transport)
                        if (live.ok) {
                            live.models.take(5).forEach { m ->
                                if (m !in tried && !queue.contains(m)) queue.addLast(m)
                            }
                        }
                    }
                    break
                } catch (e: Exception) {
                    lastException = e
                    AssistantLog.w("BluesMinds ($model) request exception", e)
                    break
                }
            }
            if (stopAllAttempts) break
        }

        val (en, bn) = formatError(lastCode, lastErrBody, lastException, GeminiConfig.AiProvider.BLUESMINDS)
        return ExecutionOutcome(
            ok = false,
            httpCode = lastCode,
            errorEn = en,
            errorBn = bn,
            quotaExhausted = sawQuota,
            invalidKey = sawInvalidKey,
            retryDelayMs = retryDelayMs,
            providerUsed = GeminiConfig.AiProvider.BLUESMINDS
        )
    }

    internal fun extractCandidateText(rawJson: String): String? = runCatching {
        val root = JSONObject(rawJson)
        val candidates = root.optJSONArray("candidates") ?: return null
        if (candidates.length() == 0) return null
        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts") ?: return null
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val t = parts.optJSONObject(i)?.optString("text").orEmpty()
            if (t.isNotEmpty()) sb.append(t)
        }
        sb.toString().trim().takeIf { it.isNotEmpty() }
    }.getOrNull()

    internal fun formatError(
        code: Int,
        errBody: String,
        ex: Exception?,
        provider: GeminiConfig.AiProvider = GeminiConfig.AiProvider.GEMINI
    ): Pair<String, String> {
        val providerLabel = provider.displayName
        val apiMsg = runCatching {
            JSONObject(errBody).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("").trim()
        val detail = apiMsg.take(120)

        return when {
            code == 400 && isInvalidKeyError(code, errBody) ->
                if (provider == GeminiConfig.AiProvider.BLUESMINDS) {
                    "Invalid BluesMinds API Key. Check and paste a valid sk-... key." to
                        "BluesMinds API Key টি সঠিক নয়। সঠিক sk-... key দিন।"
                } else {
                    "Invalid Gemini API Key. Check and paste a valid AI Studio key." to
                        "Gemini API Key টি সঠিক নয়। Google AI Studio থেকে সঠিক key দিন।"
                }
            code == 401 || code == 403 ->
                "$providerLabel API Key unauthorized or blocked (HTTP $code)${if (detail.isNotEmpty()) ": $detail" else ""}" to
                    "$providerLabel API Key অনুমোদিত নয় বা ব্লক করা আছে (HTTP $code)${if (detail.isNotEmpty()) ": $detail" else ""}"
            code == 404 ->
                "No compatible $providerLabel model found for this key (HTTP 404)." to
                    "এই API Key-এর জন্য উপযুক্ত $providerLabel মডেল পাওয়া যায়নি (HTTP 404)।"
            code == 429 || isQuotaOrTokenLimitError(code, errBody) ->
                "$providerLabel token/quota limit reached (HTTP 429). Wait or add another API key." to
                    "$providerLabel টোকেন/কোটা লিমিট শেষ (HTTP 429)। অপেক্ষা করুন অথবা আরেকটি API key যোগ করুন।"
            code >= 500 ->
                "$providerLabel server temporarily busy (HTTP $code). Retry shortly." to
                    "$providerLabel সার্ভার এখন ব্যস্ত (HTTP $code)। কিছুক্ষণ পর চেষ্টা করুন।"
            code != 0 ->
                "$providerLabel error HTTP $code${if (detail.isNotEmpty()) ": $detail" else ""}" to
                    "$providerLabel ত্রুটি HTTP $code${if (detail.isNotEmpty()) ": $detail" else ""}"
            ex != null ->
                "Network error: ${ex.javaClass.simpleName} (${ex.message ?: "offline"})" to
                    "নেটওয়ার্ক সমস্যা: ইন্টারনেট সংযোগ পরীক্ষা করুন (${ex.message ?: "offline"})"
            else ->
                "Could not connect to $providerLabel." to "$providerLabel-র সাথে সংযোগ স্থাপন করা যায়নি।"
        }
    }

    internal fun stripJsonFences(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("```")) {
            return trimmed
                .removePrefix("```json")
                .removePrefix("```JSON")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
        }
        return trimmed
    }

    internal fun parsePlanJson(rawText: String, modelUsed: String): PlanOutcome? = runCatching {
        val clean = stripJsonFences(rawText)
        val obj = JSONObject(clean)
        val kind = obj.optString("kind", "").lowercase()

        if (kind == "qa") {
            val ans = optNonEmpty(obj, "answer")
            if (ans != null) return PlanOutcome.Answer(ans, modelUsed)
        }

        if (kind == "tasks" || obj.has("steps")) {
            val arr = obj.optJSONArray("steps")
            val steps = mutableListOf<PlannedStep>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val actionObj = item.optJSONObject("action") ?: item
                    val cmd = toCommand(actionObj) ?: continue
                    val labelEn = optNonEmpty(item, "label_en") ?: SmartCommandResolver.describe(cmd, isBangla = false)
                    val labelBn = optNonEmpty(item, "label_bn") ?: SmartCommandResolver.describe(cmd, isBangla = true)
                    steps.add(PlannedStep(cmd, labelEn, labelBn))
                }
            }
            if (steps.isNotEmpty()) {
                return PlanOutcome.Tasks(steps, modelUsed)
            }
        }

        // Legacy single-action JSON fallback
        toCommand(obj)?.let { single ->
            return PlanOutcome.Tasks(
                steps = listOf(
                    PlannedStep(
                        command = single,
                        labelEn = SmartCommandResolver.describe(single, false),
                        labelBn = SmartCommandResolver.describe(single, true)
                    )
                ),
                modelUsed = modelUsed
            )
        }

        optNonEmpty(obj, "answer")?.let { return PlanOutcome.Answer(it, modelUsed) }
        null
    }.getOrNull()

    fun parseJsonResponse(jsonText: String): Command? = runCatching {
        val clean = stripJsonFences(jsonText)
        val obj = JSONObject(clean)
        if (obj.has("steps")) {
            val arr = obj.optJSONArray("steps")
            val first = arr?.optJSONObject(0)
            val action = first?.optJSONObject("action") ?: first
            if (action != null) return toCommand(action)
        }
        toCommand(obj)
    }.getOrNull()

    private fun optNonEmpty(j: JSONObject, key: String): String? =
        if (j.has(key) && !j.isNull(key)) j.optString(key).trim().takeIf { it.isNotEmpty() } else null

    internal fun toCommand(j: JSONObject): Command? = when (j.optString("type", "unknown")) {
        "open_app" -> optNonEmpty(j, "name")?.let { Command.OpenApp(it) }
        "call" -> optNonEmpty(j, "target")?.let { Command.Call(it) }
        "youtube_search" -> optNonEmpty(j, "query")
            ?.let { Command.YoutubeSearch(it, j.optBoolean("most_viewed", false)) }
        "swipe" -> {
            val scale = when (j.optString("scale").lowercase()) {
                "slight" -> ScrollScale.SLIGHT
                "far" -> ScrollScale.FAR
                else -> ScrollScale.NORMAL
            }
            when (j.optString("direction")) {
                "up" -> Command.Swipe(Dir.UP, scale)
                "down" -> Command.Swipe(Dir.DOWN, scale)
                "left" -> Command.Swipe(Dir.LEFT, scale)
                "right" -> Command.Swipe(Dir.RIGHT, scale)
                else -> null
            }
        }
        "scroll_and_inspect" -> {
            val dir = if (j.optString("direction").equals("up", true)) Dir.UP else Dir.DOWN
            val count = j.optInt("scrolls", 2).coerceIn(1, 5)
            Command.ScrollAndInspect(scrolls = count, dir = dir)
        }
        "play_most_viewed" -> Command.PlayMostViewedOnScreen
        "media_step" -> Command.MediaStep(j.optBoolean("next", true))
        "chrome_navigate" -> optNonEmpty(j, "query")?.let {
            Command.ChromeNavigate(it, j.optBoolean("is_url", false))
        }
        "in_app_search" -> optNonEmpty(j, "query")?.let {
            Command.InAppSearch(optNonEmpty(j, "app_name"), it)
        }
        "app_action" -> when (j.optString("action").lowercase()) {
            "like" -> Command.AppAction(optNonEmpty(j, "app_name"), AppActionType.LIKE, optNonEmpty(j, "text"))
            "comment" -> Command.AppAction(optNonEmpty(j, "app_name"), AppActionType.COMMENT, optNonEmpty(j, "text"))
            "subscribe" -> Command.AppAction(optNonEmpty(j, "app_name"), AppActionType.SUBSCRIBE)
            "follow" -> Command.AppAction(optNonEmpty(j, "app_name"), AppActionType.FOLLOW)
            "refresh" -> Command.AppAction(optNonEmpty(j, "app_name"), AppActionType.REFRESH)
            "new_tab" -> Command.AppAction(optNonEmpty(j, "app_name"), AppActionType.NEW_TAB)
            "fullscreen" -> Command.AppAction(optNonEmpty(j, "app_name"), AppActionType.FULLSCREEN)
            "end_call" -> Command.AppAction(optNonEmpty(j, "app_name"), AppActionType.END_CALL)
            "speaker_on" -> Command.AppAction(optNonEmpty(j, "app_name"), AppActionType.SPEAKER_ON)
            "speaker_off" -> Command.AppAction(optNonEmpty(j, "app_name"), AppActionType.SPEAKER_OFF)
            else -> null
        }
        "play_screen_item" -> Command.PlayScreenItem(j.optInt("index", 0).coerceIn(0, 9))
        "submit_active_input" -> Command.SubmitActiveInput
        "click_text" -> optNonEmpty(j, "text")?.let { Command.ClickText(it) }
        "type_text" -> optNonEmpty(j, "text")?.let { Command.TypeText(it) }
        "play_pause" -> Command.PlayPause
        "like" -> Command.Like
        "double_tap" -> Command.DoubleTap
        "tap" -> Command.Tap
        "enter" -> Command.Enter
        "back" -> Command.Back
        "home" -> Command.Home
        "recents" -> Command.Recents
        "notifications" -> Command.Notifications
        "quick_settings" -> Command.QuickSettings
        "lock" -> Command.Lock
        "screenshot" -> Command.Screenshot
        "volume_up" -> Command.VolumeUp(j.optInt("steps", 1).coerceIn(1, 5))
        "volume_down" -> Command.VolumeDown(j.optInt("steps", 1).coerceIn(1, 5))
        "mute" -> Command.Mute
        "unmute" -> Command.Unmute
        "close_all_apps" -> Command.CloseAllApps
        "close_app" -> Command.CloseApp
        "sleep" -> Command.Sleep
        "stop_assistant" -> Command.StopAssistant
        "panic_stop" -> Command.PanicStop
        "create_folder" -> optNonEmpty(j, "name")?.let {
            Command.CreateFolder(it, optNonEmpty(j, "parent_folder"))
        }
        "create_file" -> optNonEmpty(j, "name")?.let {
            val ext = optNonEmpty(j, "ext")?.lowercase() ?: "txt"
            Command.CreateFile(it, ext, optNonEmpty(j, "text"))
        }
        "app_chat" -> optNonEmpty(j, "text")?.let {
            Command.AppChat(optNonEmpty(j, "app_name"), it, j.optBoolean("send", false))
        }
        "app_call" -> {
            val app = optNonEmpty(j, "app_name")
            val contact = optNonEmpty(j, "contact")
            if (app != null && contact != null) {
                Command.AppCall(app, contact, j.optBoolean("video", false))
            } else null
        }
        "app_message" -> {
            val app = optNonEmpty(j, "app_name")
            val contact = optNonEmpty(j, "contact")
            val text = optNonEmpty(j, "text")
            if (app != null && contact != null && text != null) {
                Command.AppMessage(app, contact, text, j.optBoolean("send", true))
            } else null
        }
        "open_camera" -> Command.OpenCamera
        "take_photo" -> Command.TakePhoto
        "set_alarm" -> if (j.has("hour24")) {
            val h = j.optInt("hour24", -1)
            val m = j.optInt("minute", 0).coerceIn(0, 59)
            if (h in 0..23) Command.SetAlarm(h, m) else null
        } else null
        "set_timer" -> {
            val secs = j.optInt("seconds", 0)
            if (secs > 0) Command.SetTimer(secs) else null
        }
        "navigate" -> optNonEmpty(j, "place")?.let { Command.Navigate(it) }
        "web_search" -> optNonEmpty(j, "query")?.let { Command.WebSearch(it) }
        "play_song" -> optNonEmpty(j, "query")?.let { Command.PlaySong(it) }
        "save_note" -> optNonEmpty(j, "text")?.let { Command.SaveNote(it) }
        "write_email" -> optNonEmpty(j, "recipient")?.let {
            Command.WriteEmail(it, optNonEmpty(j, "subject") ?: "", optNonEmpty(j, "body") ?: "")
        }
        "write_sms" -> optNonEmpty(j, "recipient")?.let {
            Command.WriteSms(it, optNonEmpty(j, "text") ?: "")
        }
        "open_system_settings" -> when (j.optString("settings_target").lowercase()) {
            "wifi" -> Command.OpenSystemSettings(SettingsTarget.WIFI)
            "bluetooth" -> Command.OpenSystemSettings(SettingsTarget.BLUETOOTH)
            "display" -> Command.OpenSystemSettings(SettingsTarget.DISPLAY)
            "sound" -> Command.OpenSystemSettings(SettingsTarget.SOUND)
            "battery" -> Command.OpenSystemSettings(SettingsTarget.BATTERY)
            "storage" -> Command.OpenSystemSettings(SettingsTarget.STORAGE)
            "apps" -> Command.OpenSystemSettings(SettingsTarget.APPS)
            "location" -> Command.OpenSystemSettings(SettingsTarget.LOCATION)
            "accessibility" -> Command.OpenSystemSettings(SettingsTarget.ACCESSIBILITY)
            "network" -> Command.OpenSystemSettings(SettingsTarget.NETWORK)
            else -> null
        }
        "read_screen" -> Command.ReadScreen
        else -> null
    }

    internal fun runOnMain(block: () -> Unit) = postMain(block)

    private fun postMain(block: () -> Unit) {
        Handler(Looper.getMainLooper()).post(block)
    }

    // ------------------------------------------------------------ Batch Typo Fix, Smart Replies & AFK Chat Agent

    data class BatchTypoResult(
        val ok: Boolean,
        val corrections: Map<String, String> = emptyMap(),
        val modelUsed: String? = null,
        val keyLabelUsed: String? = null,
        val errorEn: String? = null,
        val errorBn: String? = null
    )

    data class SmartReplyResult(
        val ok: Boolean,
        val replies: List<String> = emptyList(),
        val modelUsed: String? = null,
        val keyLabelUsed: String? = null,
        val errorEn: String? = null,
        val errorBn: String? = null
    )

    data class AfkReplyResult(
        val ok: Boolean,
        val replyText: String = "",
        val modelUsed: String? = null,
        val keyLabelUsed: String? = null,
        val rotatedFromLabel: String? = null,
        val errorEn: String? = null,
        val errorBn: String? = null
    )

    internal fun batchFixTyposWithAutoRouteSync(
        ctx: Context,
        words: List<String>,
        transport: Transport = defaultTransport
    ): BatchTypoResult {
        if (words.isEmpty()) return BatchTypoResult(ok = true, corrections = emptyMap())
        val payload = buildBatchTypoPayload(words)
        val res = executeWithAutoRoutingSync(ctx, payload, transport)
        if (!res.ok) {
            return BatchTypoResult(
                ok = false,
                errorEn = res.errorEn,
                errorBn = res.errorBn
            )
        }
        val map = parseBatchTypoJson(res.text.orEmpty())
        return BatchTypoResult(
            ok = true,
            corrections = map,
            modelUsed = res.modelUsed,
            keyLabelUsed = res.keyLabelUsed
        )
    }

    internal fun buildBatchTypoPayload(words: List<String>): String {
        val sysPrompt = """
            You are a bilingual Bangla, Banglish (Romanized Bengali), and English keyboard spell-fixer.
            Inspect the JSON array of words typed by a user. Return ONLY valid JSON:
            {"corrections": {"wrong_word": "corrected_word"}}
            Rules:
            - Only include words that have an obvious spelling typo. Skip valid words, proper names, URLs, or intentional slang.
            - Examples: "Tmake":"Tomake", "Bisas":"Bhisshas", "Languge":"Language", "সের":"স্যার", "আমমু":"আম্মু".
            - Keep Bangla script words in Bangla script, Banglish in Latin, English in English.
            - If all words look valid, return {"corrections": {}}.
        """.trimIndent()
        return JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", sysPrompt)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", JSONArray(words).toString())))
            }))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("temperature", 0.1)
                put("maxOutputTokens", 512)
            })
        }.toString()
    }

    internal fun parseBatchTypoJson(rawText: String): Map<String, String> = runCatching {
        val clean = stripJsonFences(rawText)
        val root = JSONObject(clean)
        val mapObj = root.optJSONObject("corrections") ?: root
        val out = LinkedHashMap<String, String>()
        val keys = mapObj.keys()
        while (keys.hasNext()) {
            val k = keys.next().trim()
            val v = mapObj.optString(k, "").trim()
            if (k.isNotEmpty() && v.isNotEmpty() && k != v && !v.startsWith("{")) {
                out[k] = v
            }
        }
        out
    }.getOrDefault(emptyMap())

    fun suggestChatReplies(
        ctx: Context,
        incomingMessages: List<String>,
        partnerName: String? = null,
        draftText: String? = null,
        isBanglaKeyboard: Boolean = false,
        onResult: (SmartReplyResult) -> Unit
    ) {
        val summary = GeminiConfig.poolSummary(ctx)
        if (!GeminiConfig.hasKey(ctx) && summary.totalUserKeys == 0) {
            postMain {
                onResult(
                    SmartReplyResult(
                        ok = false,
                        errorEn = "Add a Gemini or BluesMinds API key in Control Center to use AI Reply.",
                        errorBn = "AI Reply চালাতে Control Center-এ Gemini বা BluesMinds API key যোগ করুন।"
                    )
                )
            }
            return
        }
        Thread {
            val res = suggestChatRepliesWithAutoRouteSync(
                ctx = ctx,
                incomingMessages = incomingMessages,
                partnerName = partnerName,
                draftText = draftText,
                isBanglaKeyboard = isBanglaKeyboard,
                transport = defaultTransport
            )
            postMain { onResult(res) }
        }.start()
    }

    internal fun suggestChatRepliesWithAutoRouteSync(
        ctx: Context,
        incomingMessages: List<String>,
        partnerName: String?,
        draftText: String?,
        isBanglaKeyboard: Boolean,
        transport: Transport = defaultTransport
    ): SmartReplyResult {
        val fastMode = AssistantPrefs.fastAiModeEnabled(ctx)
        val (primary, fallback) = buildSmartReplyPayloads(incomingMessages, partnerName, draftText, isBanglaKeyboard)
        val res = executeWithAutoRoutingSync(
            ctx = ctx,
            primaryBodyJson = primary,
            transport = transport,
            fallbackBodyJson = fallback,
            preferFastLite = fastMode
        )
        EmoKeyboardCoachHub.clearThinking("smart_reply")
        if (!res.ok) {
            return SmartReplyResult(ok = false, errorEn = res.errorEn, errorBn = res.errorBn)
        }
        val replies = parseSmartRepliesJson(res.text.orEmpty())
        return if (replies.isNotEmpty()) {
            SmartReplyResult(
                ok = true,
                replies = replies,
                modelUsed = res.modelUsed,
                keyLabelUsed = res.keyLabelUsed
            )
        } else {
            SmartReplyResult(
                ok = false,
                errorEn = "No reply suggestions returned.",
                errorBn = "কোনো রিপ্লাই সাজেশন পাওয়া যায়নি।"
            )
        }
    }

    internal fun buildSmartReplyPayload(
        incomingMessages: List<String>,
        partnerName: String?,
        draftText: String?,
        isBanglaKeyboard: Boolean
    ): String = buildSmartReplyPayloads(incomingMessages, partnerName, draftText, isBanglaKeyboard).first

    internal fun buildSmartReplyPayloads(
        incomingMessages: List<String>,
        partnerName: String?,
        draftText: String?,
        isBanglaKeyboard: Boolean
    ): Pair<String, String> {
        val langRule = if (isBanglaKeyboard) {
            "Match the incoming chat style, leaning Bangla script or natural Banglish if appropriate."
        } else {
            "Match the incoming chat language naturally (Banglish, Bangla, or English)."
        }
        val sysPrompt = """
            Suggest 3 fast tap-to-send chat reply pills for a smartphone keyboard.
            Return ONLY JSON: {"replies": ["reply 1", "reply 2", "reply 3"]}
            Rules: 2-8 words each, warm casual texting, varied intents, no quotes/numbering.
            $langRule
        """.trimIndent()
        val ctxText = buildString {
            if (!partnerName.isNullOrBlank()) append("Partner: ").append(partnerName).append('\n')
            if (incomingMessages.isNotEmpty()) {
                append("Recent:\n")
                incomingMessages.takeLast(3).forEach { append("- ").append(it).append('\n') }
            }
            if (!draftText.isNullOrBlank()) {
                append("Draft: ").append(draftText)
            } else if (incomingMessages.isEmpty()) {
                append("Suggest 3 friendly chat openers.")
            }
        }
        val primary = JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", sysPrompt)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", ctxText)))
            }))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("temperature", 0.6)
                put("maxOutputTokens", 180)
                put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
            })
        }
        val fallback = JSONObject(primary.toString()).apply {
            getJSONObject("generationConfig").remove("thinkingConfig")
        }
        return primary.toString() to fallback.toString()
    }

    internal fun parseSmartRepliesJson(rawText: String): List<String> = runCatching {
        val clean = stripJsonFences(rawText)
        val obj = JSONObject(clean)
        val arr = obj.optJSONArray("replies") ?: return emptyList()
        val out = ArrayList<String>(3)
        for (i in 0 until arr.length()) {
            val s = arr.optString(i, "").trim()
            if (s.isNotEmpty() && out.size < 3 && !out.contains(s)) {
                out.add(s)
            }
        }
        out
    }.getOrDefault(emptyList())

    enum class SmartConvertDirection {
        BANGLISH_TO_BANGLA,
        BANGLA_TO_BANGLISH
    }

    data class SmartConvertResult(
        val ok: Boolean,
        val convertedText: String = "",
        val repairedOriginal: String = "",
        val direction: SmartConvertDirection = SmartConvertDirection.BANGLISH_TO_BANGLA,
        val modelUsed: String? = null,
        val keyLabelUsed: String? = null,
        val errorEn: String? = null,
        val errorBn: String? = null
    )

    internal fun detectBanglishOrBanglaDirection(text: String): SmartConvertDirection {
        var bengaliCount = 0
        var latinCount = 0
        for (ch in text) {
            when {
                ch in '\u0980'..'\u09FF' -> bengaliCount++
                ch in 'A'..'Z' || ch in 'a'..'z' -> latinCount++
            }
        }
        return if (bengaliCount > 0 && (bengaliCount >= latinCount || (bengaliCount >= 3 && bengaliCount * 2 >= latinCount))) {
            SmartConvertDirection.BANGLA_TO_BANGLISH
        } else {
            SmartConvertDirection.BANGLISH_TO_BANGLA
        }
    }

    fun convertBanglishBanglaSmart(
        ctx: Context,
        text: String,
        onResult: (SmartConvertResult) -> Unit
    ) {
        val trimmed = text.trim()
        val summary = GeminiConfig.poolSummary(ctx)
        if (!GeminiConfig.hasKey(ctx) && summary.totalUserKeys == 0) {
            postMain {
                onResult(
                    SmartConvertResult(
                        ok = false,
                        errorEn = "Add a Gemini or BluesMinds API key in Control Center to use Smart Convert.",
                        errorBn = "স্মার্ট রূপান্তর চালাতে Control Center-এ Gemini বা BluesMinds API key যোগ করুন।"
                    )
                )
            }
            return
        }
        if (trimmed.isEmpty()) {
            postMain {
                onResult(
                    SmartConvertResult(
                        ok = false,
                        errorEn = "No text found to fix or convert.",
                        errorBn = "রূপান্তর করার মতো কোনো লেখা পাওয়া যায়নি।"
                    )
                )
            }
            return
        }
        Thread {
            val res = convertBanglishBanglaSmartWithAutoRouteSync(ctx, trimmed, defaultTransport)
            postMain { onResult(res) }
        }.start()
    }

    internal fun convertBanglishBanglaSmartWithAutoRouteSync(
        ctx: Context,
        text: String,
        transport: Transport = defaultTransport
    ): SmartConvertResult {
        val cleanInput = text.trim()
        if (cleanInput.isEmpty()) {
            return SmartConvertResult(
                ok = false,
                errorEn = "No text found to fix or convert.",
                errorBn = "রূপান্তর করার মতো কোনো লেখা পাওয়া যায়নি।"
            )
        }
        val direction = detectBanglishOrBanglaDirection(cleanInput)
        val fastMode = AssistantPrefs.fastAiModeEnabled(ctx)
        val (primary, fallback) = buildSmartConvertPayloads(cleanInput, direction)
        val res = executeWithAutoRoutingSync(
            ctx = ctx,
            primaryBodyJson = primary,
            transport = transport,
            fallbackBodyJson = fallback,
            preferFastLite = fastMode
        )
        if (!res.ok) {
            return SmartConvertResult(
                ok = false,
                direction = direction,
                errorEn = res.errorEn ?: "Could not convert text.",
                errorBn = res.errorBn ?: "লেখা রূপান্তর করা যায়নি।"
            )
        }
        val parsed = parseSmartConvertJson(res.text.orEmpty())
        val converted = parsed?.first?.trim().orEmpty()
        val repaired = parsed?.second?.trim().orEmpty().ifEmpty { cleanInput }
        return if (converted.isNotBlank()) {
            SmartConvertResult(
                ok = true,
                convertedText = converted,
                repairedOriginal = repaired,
                direction = direction,
                modelUsed = res.modelUsed,
                keyLabelUsed = res.keyLabelUsed
            )
        } else {
            SmartConvertResult(
                ok = false,
                direction = direction,
                errorEn = "Could not understand or convert this text.",
                errorBn = "এই লেখাটি বোঝা বা রূপান্তর করা যায়নি।"
            )
        }
    }

    internal fun buildSmartConvertPayloads(
        inputText: String,
        direction: SmartConvertDirection
    ): Pair<String, String> {
        val taskInstruction = when (direction) {
            SmartConvertDirection.BANGLISH_TO_BANGLA -> """
                Direction: BANGLISH (or misspelled/mixed Romanized Bangla) -> NATURAL BANGLA SCRIPT (বাংলা).
                Examples:
                - "Oi Ajke ami school jabo na ree" -> "ওই আজকে আমি স্কুলে যাবো না রে"
                - "tmi kmn acho bhai, klk dekha hbe" -> "তুমি কেমন আছো ভাই, কালকে দেখা হবে"
                - "ami bhat khbo na ekhn mtha betha krche" -> "আমি ভাত খাবো না এখন, মাথা ব্যথা করছে"
                - Keep English tech/brand words natural in Bangla if normally written that way, or spell cleanly in Bangla script when spoken colloquially (like school/স্কুলে or ইস্কুলে matching context).
            """.trimIndent()
            SmartConvertDirection.BANGLA_TO_BANGLISH -> """
                Direction: BANGLA SCRIPT (বাংলা, including spelling mistakes) -> NATURAL BANGLADESHI BANGLISH (Romanized Bengali).
                Examples:
                - "ওই আজকে আমি স্কুলে যাবো না রে" -> "Oi ajke ami school jabo na re"
                - "তুমি কেমন আছো ভাই, কালকে দেখা হবে" -> "Tumi kemon acho bhai, kalke dekha hobe"
                - "আমি এখন একটু ব্যস্ত আছি, পরে কল দেবো" -> "Ami ekhon ektu byasto achi, pore call debo"
                - Never translate into English sentences unless the source itself was English; output smooth, readable Romanized Banglish!
            """.trimIndent()
        }
        val sysPrompt = """
            You are an expert Bangladeshi Bangla & Banglish linguistic engine for a smartphone keyboard.
            Perform TWO mental steps carefully:
            Step 1 (Understand & Fix Spelling): Read the full input sentence for meaning, fix phonetic typos, dropped vowels, stretched letters (e.g., "ree", "khbo", "spiling mistak"), and grammar slip-ups silently in "repaired_source".
            Step 2 (Convert Cleanly): Convert the understood message accurately according to the target direction below, preserving the user's exact tone, casualness, punctuation, and any emojis. Do NOT add explanations or quotes.

            $taskInstruction

            Return ONLY valid JSON:
            {"repaired_source": "typo-corrected source text", "converted": "final converted message only"}
        """.trimIndent()

        val primary = JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", sysPrompt)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", inputText)))
            }))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("temperature", 0.25)
                put("maxOutputTokens", 380)
                put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
            })
        }
        val fallback = JSONObject(primary.toString()).apply {
            getJSONObject("generationConfig").remove("thinkingConfig")
        }
        return primary.toString() to fallback.toString()
    }

    internal fun parseSmartConvertJson(rawText: String): Pair<String, String>? {
        val clean = stripJsonFences(rawText)
        val obj = runCatching { JSONObject(clean) }.getOrNull()
        if (obj != null) {
            val converted = obj.optString("converted", "").trim()
            val repaired = obj.optString("repaired_source", "").trim()
            if (converted.isNotBlank()) return converted to repaired
        }
        val fallbackLine = clean.removePrefix("\"").removeSuffix("\"").trim()
        return if (fallbackLine.isNotBlank() && !fallbackLine.startsWith("{")) {
            fallbackLine to ""
        } else {
            null
        }
    }

    fun generateAfkReply(
        ctx: Context,
        partnerName: String?,
        awayReason: String,
        toneHint: String,
        history: List<ChatTurn>,
        latestIncoming: String,
        detectedMood: AutoReplyIntelligence.ConversationMood = AutoReplyIntelligence.ConversationMood.CASUAL_WARM,
        detectedLanguage: AutoReplyIntelligence.DetectedLanguage = AutoReplyIntelligence.DetectedLanguage.BANGLISH,
        recentSentReplies: List<String> = emptyList(),
        onResult: (AfkReplyResult) -> Unit
    ) {
        val summary = GeminiConfig.poolSummary(ctx)
        if (!GeminiConfig.hasKey(ctx) && summary.totalUserKeys == 0) {
            postMain {
                onResult(
                    AfkReplyResult(
                        ok = false,
                        errorEn = "No Gemini or BluesMinds API key available for AFK Auto-Chat.",
                        errorBn = "AFK অটো-চ্যাটের জন্য কোনো Gemini বা BluesMinds API key নেই।"
                    )
                )
            }
            return
        }
        Thread {
            val res = generateAfkReplyWithAutoRouteSync(
                ctx = ctx,
                partnerName = partnerName,
                awayReason = awayReason,
                toneHint = toneHint,
                history = history,
                latestIncoming = latestIncoming,
                detectedMood = detectedMood,
                detectedLanguage = detectedLanguage,
                recentSentReplies = recentSentReplies,
                transport = defaultTransport
            )
            postMain { onResult(res) }
        }.start()
    }

    internal fun generateAfkReplyWithAutoRouteSync(
        ctx: Context,
        partnerName: String?,
        awayReason: String,
        toneHint: String,
        history: List<ChatTurn>,
        latestIncoming: String,
        detectedMood: AutoReplyIntelligence.ConversationMood = AutoReplyIntelligence.ConversationMood.CASUAL_WARM,
        detectedLanguage: AutoReplyIntelligence.DetectedLanguage = AutoReplyIntelligence.DetectedLanguage.BANGLISH,
        recentSentReplies: List<String> = emptyList(),
        transport: Transport = defaultTransport
    ): AfkReplyResult {
        val fastMode = AssistantPrefs.fastAiModeEnabled(ctx)
        val (primary, fallback) = buildAfkReplyPayloads(
            partnerName = partnerName,
            awayReason = awayReason,
            toneHint = toneHint,
            history = history,
            latestIncoming = latestIncoming,
            detectedMood = detectedMood,
            detectedLanguage = detectedLanguage,
            recentSentReplies = recentSentReplies
        )
        val res = executeWithAutoRoutingSync(
            ctx = ctx,
            primaryBodyJson = primary,
            transport = transport,
            fallbackBodyJson = fallback,
            preferFastLite = fastMode
        )
        if (!res.ok) {
            return AfkReplyResult(ok = false, errorEn = res.errorEn, errorBn = res.errorBn)
        }
        val raw = res.text.orEmpty().trim()
        val parsed = parseAfkReplyText(raw)
        val reply = AutoReplyIntelligence.humanizeReply(
            rawReply = parsed,
            mood = detectedMood,
            language = detectedLanguage,
            recentSentReplies = recentSentReplies
        )
        return if (reply.isNotBlank()) {
            AfkReplyResult(
                ok = true,
                replyText = reply,
                modelUsed = res.modelUsed,
                keyLabelUsed = res.keyLabelUsed,
                rotatedFromLabel = res.rotatedFromLabel
            )
        } else {
            AfkReplyResult(
                ok = false,
                errorEn = "Empty AFK reply returned.",
                errorBn = "খালি উত্তর এসেছে।"
            )
        }
    }

    internal fun buildAfkReplyPayload(
        partnerName: String?,
        awayReason: String,
        toneHint: String,
        history: List<ChatTurn>,
        latestIncoming: String,
        detectedMood: AutoReplyIntelligence.ConversationMood = AutoReplyIntelligence.ConversationMood.CASUAL_WARM,
        detectedLanguage: AutoReplyIntelligence.DetectedLanguage = AutoReplyIntelligence.DetectedLanguage.BANGLISH,
        recentSentReplies: List<String> = emptyList()
    ): String = buildAfkReplyPayloads(
        partnerName = partnerName,
        awayReason = awayReason,
        toneHint = toneHint,
        history = history,
        latestIncoming = latestIncoming,
        detectedMood = detectedMood,
        detectedLanguage = detectedLanguage,
        recentSentReplies = recentSentReplies
    ).first

    internal fun buildAfkReplyPayloads(
        partnerName: String?,
        awayReason: String,
        toneHint: String,
        history: List<ChatTurn>,
        latestIncoming: String,
        detectedMood: AutoReplyIntelligence.ConversationMood = AutoReplyIntelligence.ConversationMood.CASUAL_WARM,
        detectedLanguage: AutoReplyIntelligence.DetectedLanguage = AutoReplyIntelligence.DetectedLanguage.BANGLISH,
        recentSentReplies: List<String> = emptyList()
    ): Pair<String, String> {
        val prevHasEmoji = recentSentReplies.lastOrNull()?.let { AutoReplyIntelligence.containsEmoji(it) } == true
        val emojiRule = when {
            detectedMood == AutoReplyIntelligence.ConversationMood.SERIOUS ->
                "Emoji rule: DO NOT use any playful or silly emojis because this message feels serious/important."
            prevHasEmoji ->
                "Emoji rule: Your previous reply already used an emoji, so skip emojis on this turn for natural pacing."
            else ->
                "Emoji rule: Optionally include at most ONE subtle, natural emoji only if it truly fits (about 1 in 3 replies)."
        }
        val avoidRepeat = if (recentSentReplies.isNotEmpty()) {
            "Do NOT reuse wording from: ${recentSentReplies.takeLast(3).joinToString(" | ")}"
        } else {
            "Keep phrasing fresh and spontaneous."
        }
        val sysPrompt = """
            You are texting DIRECTLY AS THE PHONE OWNER (not as an assistant) who stepped away ($awayReason).
            The other person must NEVER guess that an AI replied.
            Return ONLY JSON: {"reply": "short natural message"}

            Situational Mood: ${detectedMood.labelEn} — ${detectedMood.promptDirective}
            Detected Thread Language: ${detectedLanguage.labelEn}.
            Language Rule: $toneHint
            Bangla & Banglish Mastery:
            - For Romanized Banglish/mixed Bengali, reply in authentic everyday Bangladeshi Banglish (e.g., "hum achi ektu w8 koro", "areh rag korio na bolo ki hoise", "accha thik ache ektu pore ashchi").
            - For Bengali script (বাংলা), use natural casual spoken Bangla (never stiff formal AI Bangla).
            - For Hindi/English/other languages, mirror naturally; default to warm Banglish/Bangla if ambiguous.

            Rules:
            1. Brief & human (3-15 words) matching earlier thread context.
            2. NEVER use AI clichés ("Sure", "Of course", "I understand", "How can I help", quotes, lists).
            3. $emojiRule
            4. $avoidRepeat
        """.trimIndent()

        val contents = JSONArray()
        history.filter { !it.isError && it.text.isNotBlank() }.takeLast(8).forEach { turn ->
            contents.put(JSONObject().apply {
                put("role", if (turn.isUser) "user" else "model")
                put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
            })
        }
        val promptLine = buildString {
            if (!partnerName.isNullOrBlank()) append("From ").append(partnerName).append(": ")
            append(latestIncoming)
        }
        contents.put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(JSONObject().put("text", promptLine)))
        })

        val primary = JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", sysPrompt)))
            })
            put("contents", contents)
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("temperature", 0.72)
                put("maxOutputTokens", 120)
                put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
            })
        }
        val fallback = JSONObject(primary.toString()).apply {
            getJSONObject("generationConfig").remove("thinkingConfig")
        }
        return primary.toString() to fallback.toString()
    }

    internal fun parseAfkReplyText(rawText: String): String {
        val clean = stripJsonFences(rawText)
        val parsed = runCatching {
            JSONObject(clean).optString("reply", "").trim()
        }.getOrNull()
        if (!parsed.isNullOrBlank()) return parsed
        return clean.removePrefix("\"").removeSuffix("\"").trim()
    }

    // ------------------------------------------------------------ Master-Level Jarvis Mobile Control Assistant

    fun interpretJarvisTurn(
        ctx: Context,
        spokenText: String,
        screenContext: JarvisScreenContextBuilder.ScreenSnapshot,
        history: List<JarvisConversationMemory.Turn> = JarvisConversationMemory.snapshot(),
        voiceStyle: JarvisVoiceStyle = AssistantPrefs.jarvisVoiceStyle(ctx),
        onPartialSpokenText: ((String) -> Unit)? = null,
        onResult: (JarvisTurnOutcome) -> Unit
    ) {
        val summary = GeminiConfig.poolSummary(ctx)
        val hasAnySource = GeminiConfig.hasKey(ctx) || summary.totalUserKeys > 0
        if (!hasAnySource || spokenText.isBlank()) {
            postMain { onResult(JarvisTurnOutcome.Unavailable("No Gemini or BluesMinds API key configured")) }
            return
        }
        val myTurnToken = cancelActiveJarvisTurn()
        Thread {
            var lastPartialPosted = ""
            val outcome = interpretJarvisTurnWithAutoRouteSync(
                ctx = ctx,
                spokenText = spokenText,
                screenContext = screenContext,
                history = history,
                voiceStyle = voiceStyle,
                transport = defaultTransport,
                useStreaming = true,
                isCancelled = { myTurnToken != activeJarvisTurnSeq.get() },
                onStreamText = { accumulated ->
                    if (myTurnToken == activeJarvisTurnSeq.get() && onPartialSpokenText != null) {
                        val partialReply = extractPartialJsonField(accumulated, "spoken_reply")
                            ?: extractPartialJsonField(accumulated, "pre_speech")
                        if (!partialReply.isNullOrBlank() && partialReply != lastPartialPosted) {
                            lastPartialPosted = partialReply
                            postMain {
                                if (myTurnToken == activeJarvisTurnSeq.get()) {
                                    onPartialSpokenText(partialReply)
                                }
                            }
                        }
                    }
                }
            )
            if (myTurnToken == activeJarvisTurnSeq.get()) {
                postMain {
                    if (myTurnToken == activeJarvisTurnSeq.get()) {
                        onResult(outcome)
                    }
                }
            }
        }.start()
    }

    internal fun extractPartialJsonField(partialJson: String, fieldName: String): String? {
        val keyPattern = Regex("\"$fieldName\"\\s*:\\s*\"")
        val match = keyPattern.find(partialJson) ?: return null
        val start = match.range.last + 1
        if (start >= partialJson.length) return null
        val sb = StringBuilder()
        var i = start
        var escaped = false
        while (i < partialJson.length) {
            val ch = partialJson[i]
            if (escaped) {
                when (ch) {
                    'n' -> sb.append(' ')
                    't' -> sb.append(' ')
                    '\\' -> sb.append('\\')
                    '"' -> sb.append('"')
                    else -> sb.append(ch)
                }
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else if (ch == '"') {
                break
            } else {
                sb.append(ch)
            }
            i++
        }
        return sb.toString().trim().takeIf { it.length >= 6 }
    }

    internal fun interpretJarvisTurnWithAutoRouteSync(
        ctx: Context,
        spokenText: String,
        screenContext: JarvisScreenContextBuilder.ScreenSnapshot,
        history: List<JarvisConversationMemory.Turn>,
        voiceStyle: JarvisVoiceStyle = JarvisVoiceStyle.BANGLISH_BOSS,
        transport: Transport = defaultTransport,
        useStreaming: Boolean = false,
        isCancelled: (() -> Boolean)? = null,
        onStreamText: ((String) -> Unit)? = null
    ): JarvisTurnOutcome {
        val fastMode = AssistantPrefs.fastAiModeEnabled(ctx)
        val (bodyWithSchema, bodyJsonOnly) = buildJarvisPayload(
            spokenText = spokenText,
            screenContext = screenContext,
            history = history,
            voiceStyle = voiceStyle
        )
        val callResult = executeWithAutoRoutingSync(
            ctx = ctx,
            primaryBodyJson = bodyWithSchema,
            transport = transport,
            fallbackBodyJson = bodyJsonOnly,
            preferFastLite = fastMode,
            useStreaming = useStreaming,
            isCancelled = isCancelled,
            onStreamText = onStreamText
        )
        if (!callResult.ok) {
            return JarvisTurnOutcome.Unavailable(callResult.errorEn ?: "Gemini request failed")
        }
        val parsed = parseJarvisTurnJson(
            rawText = callResult.text.orEmpty(),
            modelUsed = callResult.modelUsed ?: GeminiConfig.DEFAULT_MODEL,
            voiceStyle = voiceStyle
        )
        return when (parsed) {
            is JarvisTurnOutcome.Tasks -> parsed.copy(
                keyLabelUsed = callResult.keyLabelUsed,
                rotatedFromLabel = callResult.rotatedFromLabel
            )
            is JarvisTurnOutcome.Reply -> parsed.copy(
                keyLabelUsed = callResult.keyLabelUsed,
                rotatedFromLabel = callResult.rotatedFromLabel
            )
            else -> JarvisTurnOutcome.Unavailable("Could not parse Jarvis response")
        }
    }

    private fun jarvisSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put("properties", JSONObject().apply {
            put("kind", JSONObject().apply {
                put("type", "STRING")
                put("enum", JSONArray(listOf("tasks", "reply")))
            })
            put("pre_speech", JSONObject().put("type", "STRING"))
            put("spoken_reply", JSONObject().put("type", "STRING"))
            put("keep_listening", JSONObject().put("type", "BOOLEAN"))
            put("needs_clarification", JSONObject().put("type", "BOOLEAN"))
            put("detected_language", JSONObject().apply {
                put("type", "STRING")
                put("enum", JSONArray(listOf("bn", "banglish", "en")))
            })
            put("steps", JSONObject().apply {
                put("type", "ARRAY")
                put("items", JSONObject().apply {
                    put("type", "OBJECT")
                    put("properties", JSONObject().apply {
                        put("label_en", JSONObject().put("type", "STRING"))
                        put("label_bn", JSONObject().put("type", "STRING"))
                        put("action", actionSchema())
                    })
                    put("required", JSONArray(listOf("action")))
                })
            })
        })
        put("required", JSONArray(listOf("kind", "spoken_reply")))
    }

    internal fun buildJarvisPayload(
        spokenText: String,
        screenContext: JarvisScreenContextBuilder.ScreenSnapshot,
        history: List<JarvisConversationMemory.Turn>,
        voiceStyle: JarvisVoiceStyle = JarvisVoiceStyle.BANGLISH_BOSS
    ): Pair<String, String> {
        val styleRule = when (voiceStyle) {
            JarvisVoiceStyle.BANGLISH_BOSS ->
                """Default persona is warm Bangladeshi Banglish addressing "Boss", HOWEVER automatically mirror the user's language!
                  - If user speaks pure English -> respond naturally in English.
                  - If user speaks Bangla script -> respond naturally in Bangla.
                  - If user speaks Banglish or mixes -> respond naturally in crisp Banglish.
                  Vary phrasing naturally — never repeat the exact same boilerplate every turn."""
            JarvisVoiceStyle.BANGLA_BOSS ->
                """Default persona is natural colloquial Bangla addressing "বস", HOWEVER if user explicitly speaks pure English, mirror English cleanly.
                  Vary phrasing naturally — sound like an attentive companion, never robotic."""
            JarvisVoiceStyle.ENGLISH_JARVIS ->
                """Default persona is crisp conversational JARVIS English addressing "Boss", HOWEVER if the user speaks Bengali script or Banglish, adapt gracefully in their language.
                  Vary phrasing naturally — never repeat identical templates."""
        }

        val sysPrompt = """
            You are EMO Jarvis, the user's intelligent, real-time JARVIS-style Android mobile & conversational assistant.
            You hold continuous natural conversations in Bengali (বাংলা), Banglish, and English while controlling Android apps, messages, calls, settings, browser, media, and screen navigation.

            Language & Conversational Intelligence:
            $styleRule
            - Set "detected_language": "bn" (Bengali), "banglish" (Romanized Bengali), or "en" (English).
            - Understand incomplete phrases, pronouns ("ota", "sheta", "take", "next ta", "say that"), and mid-task follow-ups using Conversation Memory & Active Task State below!
            - If an instruction is genuinely ambiguous or missing a required argument (e.g. "send message to Rahim" without message text, or "call koro" without a name), set kind="reply", needs_clarification=true, keep_listening=true, and ask one short polite question.
            - Keep "spoken_reply" natural and crisp (1-2 spoken sentences, max ~32 words), ZERO markdown/asterisks/bullets/emojis so TextToSpeech sounds warm and human.
            - For tasks (`kind="tasks"`):
              - Optionally provide "pre_speech" (a brief natural ack spoken BEFORE running actions, e.g., "Okay, I'm opening WhatsApp and finding Rahim.").
              - Set "spoken_reply" as the natural completion summary (NOTE: the Android system will verify step success/failure before claiming completion!).
            - Set "keep_listening": true in normal active conversation so the user can respond back-and-forth without saying "Hey EMO"; set false ONLY if the user explicitly says goodbye/sleep/stop.

            Conversation Memory & Active Task State:
            ${JarvisConversationMemory.formatForPrompt()}

            Live Screen Snapshot Right Now:
            ${screenContext.toPromptSummary()}

            Mobile Control Rules:
            1. CRITICAL TRUTH RULE: You CANNOT perform phone actions with text alone. Whenever the user asks to open/close an app, search, scroll, tap, play media, call, send a message/SMS/email, toggle settings, or read the screen, you MUST return kind="tasks" with non-empty "steps". NEVER return kind="reply" saying "korechi", "khulechi", "pathiyechi", "opened", "sent", or "done" without concrete steps!
            2. Multi-step messaging (e.g., "Open WhatsApp and send a message to Rahim saying I will arrive in 10 minutes"):
               -> kind="tasks", pre_speech="Okay, I'm opening WhatsApp and finding Rahim.", steps=[app_message(app_name="whatsapp", contact="Rahim", text="I will arrive in 10 minutes", send=true)]
            3. Context-aware YouTube/app follow-up (e.g., if YouTube is open and user says "ekta old gan chalao"):
               -> steps=[in_app_search(app_name="youtube", query="old bangla song"), play_screen_item(index=0)]
            4. Chrome / website / Google search -> chrome_navigate(query, is_url).
            5. System settings (WiFi, Bluetooth, Display, Sound, Battery, Storage, Apps, Location, Accessibility, Network) -> open_system_settings.
            6. Screen reading ("screen e ki ache", "read screen") -> action "read_screen" or summarize visible items.
            7. Tapping visible buttons -> click_text with exact label from Live Screen Snapshot.
            8. Casual chat, questions, advice, or clarification -> kind="reply", keep_listening=true.

            Return ONLY valid JSON:
            - "kind": "tasks" (non-empty "steps") OR "reply"
            - "pre_speech": optional string (brief pre-execution voice ack for tasks)
            - "spoken_reply": string
            - "keep_listening": boolean
            - "needs_clarification": boolean
            - "detected_language": "bn" | "banglish" | "en"
            - "steps": array of {label_en, label_bn, action:{type,...}} when kind=="tasks"
        """.trimIndent()

        val contents = JSONArray()
        history.takeLast(8).forEach { t ->
            contents.put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", t.userText)))
            })
            val modelSummary = if (t.actionsSummary.isNotBlank()) {
                "[Actions: ${t.actionsSummary}] ${t.jarvisReply}"
            } else {
                t.jarvisReply
            }
            contents.put(JSONObject().apply {
                put("role", "model")
                put("parts", JSONArray().put(JSONObject().put("text", modelSummary)))
            })
        }
        contents.put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(JSONObject().put("text", spokenText)))
        })

        val bodyWithSchema = JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", sysPrompt)))
            })
            put("contents", contents)
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("responseSchema", jarvisSchema())
                put("temperature", 0.4)
                put("maxOutputTokens", 420)
                put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
            })
        }
        val bodyJsonOnly = JSONObject(bodyWithSchema.toString()).apply {
            getJSONObject("generationConfig").apply {
                remove("responseSchema")
                remove("thinkingConfig")
            }
        }
        return bodyWithSchema.toString() to bodyJsonOnly.toString()
    }

    internal fun parseJarvisTurnJson(
        rawText: String,
        modelUsed: String,
        voiceStyle: JarvisVoiceStyle = JarvisVoiceStyle.BANGLISH_BOSS
    ): JarvisTurnOutcome? = runCatching {
        val clean = stripJsonFences(rawText)
        val obj = JSONObject(clean)
        val kind = obj.optString("kind", "").lowercase()
        val keepListening = obj.optBoolean("keep_listening", true)
        val needsClarification = obj.optBoolean("needs_clarification", false)
        val preSpeech = optNonEmpty(obj, "pre_speech").orEmpty()
        val detectedLang = optNonEmpty(obj, "detected_language") ?: "auto"
        val arr = obj.optJSONArray("steps")
        val steps = mutableListOf<PlannedStep>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val actionObj = item.optJSONObject("action") ?: item
                val cmd = toCommand(actionObj) ?: continue
                val labelEn = optNonEmpty(item, "label_en") ?: SmartCommandResolver.describe(cmd, isBangla = false)
                val labelBn = optNonEmpty(item, "label_bn") ?: SmartCommandResolver.describe(cmd, isBangla = true)
                steps.add(PlannedStep(cmd, labelEn, labelBn))
            }
        }

        // Legacy fallback if single action object returned without "steps" array
        if (steps.isEmpty()) {
            toCommand(obj)?.let { single ->
                steps.add(
                    PlannedStep(
                        command = single,
                        labelEn = SmartCommandResolver.describe(single, false),
                        labelBn = SmartCommandResolver.describe(single, true)
                    )
                )
            }
        }

        // Never turn an empty/unparsed "tasks" turn into a fake spoken completion reply!
        if (kind == "tasks" && steps.isEmpty()) {
            return null
        }

        val rawReply = optNonEmpty(obj, "spoken_reply")
            ?: optNonEmpty(obj, "answer")
            ?: defaultSpokenReply(steps, voiceStyle)

        if (steps.isNotEmpty() && (kind == "tasks" || kind.isBlank())) {
            return JarvisTurnOutcome.Tasks(
                steps = steps,
                spokenReply = rawReply,
                keepListening = keepListening,
                modelUsed = modelUsed,
                preSpeech = preSpeech,
                detectedLanguage = detectedLang
            )
        }

        if (rawReply.isNotBlank()) {
            return JarvisTurnOutcome.Reply(
                spokenReply = rawReply,
                keepListening = keepListening || needsClarification,
                modelUsed = modelUsed,
                needsClarification = needsClarification,
                detectedLanguage = detectedLang
            )
        }
        null
    }.getOrNull()

    private val FAKE_COMPLETION_REGEX = Regex(
        """\b(korechi|kore\s*diyechi|khulechi|khule\s*diyechi|pathiyechi|pathiye\s*diyechi|chalachi|chalacchi|chalu\s*korechi|bondho\s*korechi|done|opened|launched|sent\s+successfully|message\s+has\s+been\s+sent)\b|করেছি|করে\s*দিয়েছি|খুলেছি|পাঠিয়েছি|চালু\s*করেছি|বন্ধ\s*করেছি""",
        RegexOption.IGNORE_CASE
    )

    fun looksLikeUnexecutedCompletionClaim(replyText: String): Boolean {
        if (replyText.isBlank()) return false
        return FAKE_COMPLETION_REGEX.containsMatchIn(replyText)
    }

    fun defaultSpokenReply(steps: List<PlannedStep>, style: JarvisVoiceStyle): String {
        val lastCmd = steps.lastOrNull()?.command
        return when (style) {
            JarvisVoiceStyle.BANGLA_BOSS -> when (lastCmd) {
                is Command.OpenApp -> "বস, ${lastCmd.name} খুলেছি — এখন কী করবেন বলুন?"
                is Command.YoutubeSearch, is Command.InAppSearch, is Command.PlayScreenItem, is Command.PlaySong ->
                    "ঠিক আছে বস, চালিয়ে দিচ্ছি — বদলাতে চাইলে বা কোনো সমস্যা হলে বলবেন!"
                is Command.OpenSystemSettings -> "বস, ${lastCmd.target.name.lowercase()} সেটিংস খুলেছি।"
                else -> "জি বস, কাজটা করে দিয়েছি — আর কিছু করতে হবে?"
            }
            JarvisVoiceStyle.BANGLISH_BOSS -> when (lastCmd) {
                is Command.OpenApp -> "Boss, ${lastCmd.name} open korechi — ekhon ki korben bolen?"
                is Command.YoutubeSearch, is Command.InAppSearch, is Command.PlayScreenItem, is Command.PlaySong ->
                    "Ok Boss, chalacchi — kono problem hole ba change korte hole bolben!"
                is Command.OpenSystemSettings -> "Boss, ${lastCmd.target.name.lowercase()} settings khulechi."
                else -> "Ji Boss, kajta kore diyechi — ar kichu korte hobe?"
            }
            JarvisVoiceStyle.ENGLISH_JARVIS -> when (lastCmd) {
                is Command.OpenApp -> "Boss, ${lastCmd.name} is open — what would you like to do next?"
                is Command.YoutubeSearch, is Command.InAppSearch, is Command.PlayScreenItem, is Command.PlaySong ->
                    "Right away Boss, playing that now — tell me if you want to switch."
                is Command.OpenSystemSettings -> "Boss, opened ${lastCmd.target.name.lowercase()} settings."
                else -> "Done Boss — let me know what you need next."
            }
        }
    }

    /**
     * Balanced Jarvis confirmation policy:
     * Act directly on opening apps, YouTube playback, Chrome navigation, settings, scrolls, taps, and reading screen.
     * Ask confirmation ONLY before phone/app calls, outgoing sends (messages/SMS/email/AI chat send), CloseAllApps, or Lock.
     */
    fun requiresSafetyConfirmation(ctx: Context, cmd: Command): String? {
        val style = AssistantPrefs.jarvisVoiceStyle(ctx)
        return when (cmd) {
            is Command.Call -> if (AssistantPrefs.confirmBeforeAppCall(ctx)) {
                when (style) {
                    JarvisVoiceStyle.BANGLA_BOSS -> "বস, ${cmd.target}-কে ফোন কল করবো?"
                    JarvisVoiceStyle.BANGLISH_BOSS -> "Boss, ${cmd.target}-ke phone call korbo? Bolun Ha ba Cancel."
                    JarvisVoiceStyle.ENGLISH_JARVIS -> "Boss, should I call ${cmd.target}? Say Yes or Cancel."
                }
            } else null

            is Command.AppCall -> if (AssistantPrefs.confirmBeforeAppCall(ctx)) {
                val kind = if (cmd.video) "video" else "audio"
                when (style) {
                    JarvisVoiceStyle.BANGLA_BOSS -> "বস, ${cmd.appName}-তে ${cmd.contact}-কে কল করবো?"
                    JarvisVoiceStyle.BANGLISH_BOSS -> "Boss, ${cmd.appName}-e ${cmd.contact}-ke $kind call korbo?"
                    JarvisVoiceStyle.ENGLISH_JARVIS -> "Boss, start $kind call to ${cmd.contact} on ${cmd.appName}?"
                }
            } else null

            is Command.AppMessage -> if (cmd.send && AssistantPrefs.confirmBeforeHumanSend(ctx)) {
                when (style) {
                    JarvisVoiceStyle.BANGLA_BOSS -> "বস, ${cmd.appName}-তে ${cmd.contact}-কে মেসেজটি পাঠাবো?"
                    JarvisVoiceStyle.BANGLISH_BOSS -> "Boss, ${cmd.appName}-e ${cmd.contact}-ke message pathabo?"
                    JarvisVoiceStyle.ENGLISH_JARVIS -> "Boss, send this message to ${cmd.contact} on ${cmd.appName}?"
                }
            } else null

            is Command.AppChat -> if (cmd.send && AssistantPrefs.confirmBeforeAiChatSend(ctx)) {
                val target = cmd.appName ?: "this app"
                when (style) {
                    JarvisVoiceStyle.BANGLA_BOSS -> "বস, $target-এ মেসেজটি সেন্ড করবো?"
                    JarvisVoiceStyle.BANGLISH_BOSS -> "Boss, $target-e message send korbo?"
                    JarvisVoiceStyle.ENGLISH_JARVIS -> "Boss, send this input in $target?"
                }
            } else null

            is Command.WriteSms -> if (AssistantPrefs.confirmBeforeHumanSend(ctx)) {
                when (style) {
                    JarvisVoiceStyle.BANGLA_BOSS -> "বস, ${cmd.recipient}-কে SMS পাঠানোর ড্রাফট খুলবো?"
                    JarvisVoiceStyle.BANGLISH_BOSS -> "Boss, ${cmd.recipient}-ke SMS pathabo?"
                    JarvisVoiceStyle.ENGLISH_JARVIS -> "Boss, open SMS to ${cmd.recipient}?"
                }
            } else null

            is Command.WriteEmail -> if (AssistantPrefs.confirmBeforeHumanSend(ctx)) {
                when (style) {
                    JarvisVoiceStyle.BANGLA_BOSS -> "বস, ${cmd.recipient}-কে ইমেইল ড্রাফট করবো?"
                    JarvisVoiceStyle.BANGLISH_BOSS -> "Boss, ${cmd.recipient}-ke email draft korbo?"
                    JarvisVoiceStyle.ENGLISH_JARVIS -> "Boss, draft email to ${cmd.recipient}?"
                }
            } else null

            Command.CloseAllApps -> when (style) {
                JarvisVoiceStyle.BANGLA_BOSS -> "বস, সব অ্যাপ একসাথে বন্ধ করে দেবো?"
                JarvisVoiceStyle.BANGLISH_BOSS -> "Boss, shob app bondho kore debo?"
                JarvisVoiceStyle.ENGLISH_JARVIS -> "Boss, should I close all recent apps?"
            }

            Command.Lock -> when (style) {
                JarvisVoiceStyle.BANGLA_BOSS -> "বস, স্ক্রিন লক করে দেবো?"
                JarvisVoiceStyle.BANGLISH_BOSS -> "Boss, phone screen lock kore debo?"
                JarvisVoiceStyle.ENGLISH_JARVIS -> "Boss, lock the phone screen now?"
            }

            else -> null
        }
    }
}
