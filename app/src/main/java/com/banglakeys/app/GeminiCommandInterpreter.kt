package com.banglakeys.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Gemini API Engine:
 *  1) Free-tier model cascade (`gemini-2.5-flash` -> `gemini-2.5-flash-lite` -> `gemini-2.0-flash`)
 *     + live `/v1beta/models` auto-discovery so free AI Studio API keys work reliably.
 *  2) Single-step & Multi-step Task Planning (`interpretPlan`) for long Bangla/English voice tasks.
 *  3) Conversational Voice Q&A fallback (`kind = "qa"`) when the user asks a question.
 *  4) Interactive Chat Tester + API Key Health Diagnostics (`testKeyHealth`, `chat`).
 */
object GeminiCommandInterpreter {

    private const val ENDPOINT_FMT =
        "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent?key=%s"
    private const val LIST_MODELS_FMT =
        "https://generativelanguage.googleapis.com/v1beta/models?key=%s&pageSize=50"

    data class HttpResponse(
        val code: Int,
        val body: String,
        val errorBody: String = ""
    )

    interface Transport {
        fun postJson(url: String, jsonBody: String): HttpResponse
        fun get(url: String): HttpResponse
    }

    private val defaultTransport = object : Transport {
        override fun postJson(url: String, jsonBody: String): HttpResponse {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                connectTimeout = 15_000
                readTimeout = 20_000
            }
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
                conn.disconnect()
            }
        }

        override fun get(url: String): HttpResponse {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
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

    data class PlannedStep(
        val command: Command,
        val labelEn: String,
        val labelBn: String
    )

    sealed class PlanOutcome {
        data class Tasks(val steps: List<PlannedStep>, val modelUsed: String) : PlanOutcome()
        data class Answer(val text: String, val modelUsed: String) : PlanOutcome()
        data class Unavailable(val errorMessage: String) : PlanOutcome()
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
        val text: String
    )

    data class ChatResult(
        val ok: Boolean,
        val replyText: String? = null,
        val modelUsed: String? = null,
        val latencyMs: Long = 0L,
        val errorEn: String? = null,
        val errorBn: String? = null,
        val httpCode: Int = 0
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
        "open_system_settings", "unknown"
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
        - open_system_settings: "settings_target" ("wifi"/"bluetooth"/"display"/"sound")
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
                put("enum", JSONArray(listOf("wifi", "bluetooth", "display", "sound")))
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
        val key = GeminiConfig.getKey(ctx)
        if (key.isBlank() || spokenText.isBlank()) {
            postMain { onResult(PlanOutcome.Unavailable("No Gemini API key configured")) }
            return
        }
        Thread {
            val outcome = interpretPlanSync(ctx, key, spokenText, defaultTransport)
            postMain { onResult(outcome) }
        }.start()
    }

    fun testKeyHealth(
        ctx: Context,
        rawKeyOverride: String? = null,
        onResult: (HealthResult) -> Unit
    ) {
        val key = rawKeyOverride?.trim()?.takeIf { it.isNotEmpty() } ?: GeminiConfig.getKey(ctx)
        if (key.isBlank()) {
            postMain {
                onResult(
                    HealthResult(
                        ok = false,
                        messageEn = "No API key entered or saved.",
                        messageBn = "কোনো Gemini API key দেওয়া বা সেভ করা নেই।"
                    )
                )
            }
            return
        }
        Thread {
            val res = testKeyHealthSync(ctx, key, defaultTransport)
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
        val key = rawKeyOverride?.trim()?.takeIf { it.isNotEmpty() } ?: GeminiConfig.getKey(ctx)
        if (key.isBlank()) {
            postMain {
                onResult(
                    ChatResult(
                        ok = false,
                        errorEn = "Enter or save a Gemini API key first.",
                        errorBn = "আগে একটি Gemini API key লিখুন বা সেভ করুন।"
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
            val res = chatSync(ctx, key, history, userMessage, defaultTransport)
            postMain { onResult(res) }
        }.start()
    }

    // ------------------------------------------------------------ Core Sync Engine (Unit Testable)

    internal fun candidateModels(ctx: Context?, key: String, transport: Transport? = null): List<String> {
        val list = LinkedHashSet<String>()
        if (ctx != null) {
            GeminiConfig.getCachedWorkingModel(ctx, key)?.let { list.add(it) }
        }
        list.addAll(GeminiConfig.FALLBACK_MODELS)
        if (transport != null && list.isEmpty()) {
            list.addAll(discoverModelsSync(key, transport))
        }
        return list.toList()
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
            })
        }
        val bodyJsonOnly = JSONObject(bodyWithSchema.toString()).apply {
            getJSONObject("generationConfig").remove("responseSchema")
        }

        val callResult = executeAcrossModels(ctx, key, bodyWithSchema.toString(), transport, fallbackBodyJson = bodyJsonOnly.toString())
        if (!callResult.ok) {
            return PlanOutcome.Unavailable(callResult.errorEn ?: "Gemini request failed")
        }
        val replyText = callResult.text.orEmpty()
        val parsed = parsePlanJson(replyText, callResult.modelUsed ?: GeminiConfig.DEFAULT_MODEL)
        if (parsed != null) return parsed

        return PlanOutcome.Unavailable("Could not parse Gemini response")
    }

    internal fun testKeyHealthSync(
        ctx: Context?,
        key: String,
        transport: Transport
    ): HealthResult {
        val started = SystemClock.elapsedRealtime()
        val body = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", "Reply with OK")))
            }))
            put("generationConfig", JSONObject().apply {
                put("maxOutputTokens", 12)
                put("temperature", 0.0)
            })
        }

        val res = executeAcrossModels(ctx, key, body.toString(), transport)
        val latency = (SystemClock.elapsedRealtime() - started).coerceAtLeast(1L)
        return if (res.ok && !res.modelUsed.isNullOrBlank()) {
            HealthResult(
                ok = true,
                workingModel = res.modelUsed,
                latencyMs = latency,
                messageEn = "Working ✓ · ${res.modelUsed} · ${latency}ms",
                messageBn = "কাজ করছে ✓ · ${res.modelUsed} · ${latency}ms",
                httpCode = res.httpCode
            )
        } else {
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
        val contents = JSONArray()
        history.takeLast(8).forEach { turn ->
            if (turn.text.isNotBlank()) {
                contents.put(JSONObject().apply {
                    put("role", if (turn.isUser) "user" else "model")
                    put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
                })
            }
        }
        contents.put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
        })

        val body = JSONObject().apply {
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
        }

        val res = executeAcrossModels(ctx, key, body.toString(), transport)
        val latency = (SystemClock.elapsedRealtime() - started).coerceAtLeast(1L)
        return if (res.ok && !res.text.isNullOrBlank()) {
            ChatResult(
                ok = true,
                replyText = res.text.trim(),
                modelUsed = res.modelUsed,
                latencyMs = latency,
                httpCode = res.httpCode
            )
        } else {
            ChatResult(
                ok = false,
                latencyMs = latency,
                errorEn = res.errorEn ?: "No reply received from Gemini.",
                errorBn = res.errorBn ?: "Gemini থেকে কোনো উত্তর আসেনি।",
                httpCode = res.httpCode
            )
        }
    }

    private data class ExecutionOutcome(
        val ok: Boolean,
        val text: String? = null,
        val modelUsed: String? = null,
        val httpCode: Int = 0,
        val errorEn: String? = null,
        val errorBn: String? = null
    )

    private fun executeAcrossModels(
        ctx: Context?,
        key: String,
        primaryBodyJson: String,
        transport: Transport,
        fallbackBodyJson: String? = null
    ): ExecutionOutcome {
        val cleanKey = key.trim()
        val encodedKey = runCatching { URLEncoder.encode(cleanKey, "UTF-8") }.getOrDefault(cleanKey)
        val tried = LinkedHashSet<String>()
        val queue = ArrayDeque(candidateModels(ctx, cleanKey, null))
        var discoveredOnce = false

        var lastCode = 0
        var lastErrBody = ""
        var lastException: Exception? = null

        while (queue.isNotEmpty()) {
            val model = queue.removeFirst()
            if (!tried.add(model)) continue

            val attemptBodies = if (fallbackBodyJson != null) {
                listOf(primaryBodyJson, fallbackBodyJson)
            } else {
                listOf(primaryBodyJson)
            }

            var stopAllAttempts = false
            for ((idx, payload) in attemptBodies.withIndex()) {
                try {
                    val url = String.format(ENDPOINT_FMT, model, encodedKey)
                    val resp = transport.postJson(url, payload)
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
                                httpCode = resp.code
                            )
                        }
                        break
                    }

                    AssistantLog.w("Gemini ($model) HTTP ${resp.code}: ${resp.errorBody.take(200)}")

                    // Bad Request (400) — check if invalid API key vs schema issue
                    if (resp.code == 400) {
                        val isKeyError = resp.errorBody.contains("API_KEY_INVALID", true) ||
                            resp.errorBody.contains("API key not valid", true)
                        if (isKeyError) {
                            if (ctx != null) GeminiConfig.clearCachedModel(ctx)
                            stopAllAttempts = true
                            break
                        }
                        // If schema failed on first attempt and we have a schema-free payload, retry same model!
                        if (idx == 0 && fallbackBodyJson != null) {
                            continue
                        }
                    }

                    // 401 / 403 -> key invalid / permission denied, stop cascade
                    if (resp.code == 401 || resp.code == 403) {
                        if (ctx != null) GeminiConfig.clearCachedModel(ctx)
                        stopAllAttempts = true
                        break
                    }

                    // 404 (model not found for key) -> try model discovery once and continue cascade
                    if (resp.code == 404 && !discoveredOnce) {
                        discoveredOnce = true
                        discoverModelsSync(cleanKey, transport).forEach { m ->
                            if (m !in tried && !queue.contains(m)) queue.addLast(m)
                        }
                    }
                    // Break inner payload loop and try next model (covers 404, 429 rate limit, 503 overloaded)
                    break
                } catch (e: Exception) {
                    lastException = e
                    AssistantLog.w("Gemini ($model) request exception", e)
                    break
                }
            }
            if (stopAllAttempts) break
        }

        val (en, bn) = formatError(lastCode, lastErrBody, lastException)
        return ExecutionOutcome(
            ok = false,
            httpCode = lastCode,
            errorEn = en,
            errorBn = bn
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

    internal fun formatError(code: Int, errBody: String, ex: Exception?): Pair<String, String> {
        val apiMsg = runCatching {
            JSONObject(errBody).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("").trim()
        val detail = apiMsg.take(120)

        return when {
            code == 400 && (errBody.contains("API_KEY_INVALID", true) || errBody.contains("API key not valid", true)) ->
                "Invalid Gemini API Key. Check and paste a valid AI Studio key." to
                    "Gemini API Key টি সঠিক নয়। Google AI Studio থেকে সঠিক key দিন।"
            code == 401 || code == 403 ->
                "API Key unauthorized or blocked (HTTP $code)${if (detail.isNotEmpty()) ": $detail" else ""}" to
                    "API Key অনুমোদিত নয় বা ব্লক করা আছে (HTTP $code)${if (detail.isNotEmpty()) ": $detail" else ""}"
            code == 404 ->
                "No compatible Gemini model found for this key (HTTP 404)." to
                    "এই API Key-এর জন্য উপযুক্ত Gemini মডেল পাওয়া যায়নি (HTTP 404)।"
            code == 429 ->
                "Free-tier rate limit / quota exceeded (HTTP 429). Wait 30-60s and retry." to
                    "Free-tier লিমিট বা কোটা শেষ (HTTP 429)। ৩০-৬০ সেকেন্ড পরে আবার চেষ্টা করুন।"
            code >= 500 ->
                "Gemini server temporarily busy (HTTP $code). Retry shortly." to
                    "Gemini সার্ভার এখন ব্যস্ত (HTTP $code)। কিছুক্ষণ পর চেষ্টা করুন।"
            code != 0 ->
                "Gemini error HTTP $code${if (detail.isNotEmpty()) ": $detail" else ""}" to
                    "Gemini ত্রুটি HTTP $code${if (detail.isNotEmpty()) ": $detail" else ""}"
            ex != null ->
                "Network error: ${ex.javaClass.simpleName} (${ex.message ?: "offline"})" to
                    "নেটওয়ার্ক সমস্যা: ইন্টারনেট সংযোগ পরীক্ষা করুন (${ex.message ?: "offline"})"
            else ->
                "Could not connect to Gemini." to "Gemini-র সাথে সংযোগ স্থাপন করা যায়নি।"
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
            else -> null
        }
        else -> null
    }

    private fun postMain(block: () -> Unit) {
        Handler(Looper.getMainLooper()).post(block)
    }
}
