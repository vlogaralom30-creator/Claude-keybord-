package com.emokeys.app

import org.json.JSONArray
import org.json.JSONObject

/**
 * Translates EMO's internal Gemini-shaped AI requests (system prompt, chat history,
 * multimodal inline images/video frames, JSON schema hints) into OpenAI-compatible
 * `/v1/chat/completions` requests for BluesMinds API (`https://api.bluesminds.com/v1`)
 * and parses standard + SSE streaming responses and `/v1/models` catalogs.
 */
object BluesMindsAdapter {

    fun wantsJsonResponse(geminiJson: String): Boolean = runCatching {
        JSONObject(geminiJson)
            .optJSONObject("generationConfig")
            ?.optString("responseMimeType", "")
            ?.equals("application/json", ignoreCase = true) == true
    }.getOrDefault(false)

    fun translateGeminiPayloadToOpenAi(
        geminiJson: String,
        model: String,
        stream: Boolean = false,
        includeResponseFormat: Boolean = true
    ): String {
        val root = runCatching { JSONObject(geminiJson) }.getOrElse { JSONObject() }
        val genConfig = root.optJSONObject("generationConfig")
        val wantsJson = genConfig
            ?.optString("responseMimeType", "")
            ?.equals("application/json", ignoreCase = true) == true
        val applyJsonFormat = includeResponseFormat && wantsJson

        val sysText = buildString {
            val parts = root.optJSONObject("system_instruction")?.optJSONArray("parts")
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val t = parts.optJSONObject(i)?.optString("text", "").orEmpty()
                    if (t.isNotBlank()) {
                        if (isNotEmpty()) append("\n\n")
                        append(t)
                    }
                }
            }
            if (wantsJson && !toString().contains("json", ignoreCase = true)) {
                if (isNotEmpty()) append("\n\n")
                append("Respond strictly with valid JSON only.")
            }
        }

        val messages = JSONArray()
        if (sysText.isNotBlank()) {
            messages.put(JSONObject().apply {
                put("role", "system")
                put("content", sysText)
            })
        }

        val contents = root.optJSONArray("contents")
        if (contents != null) {
            for (i in 0 until contents.length()) {
                val entry = contents.optJSONObject(i) ?: continue
                val rawRole = entry.optString("role", "user").lowercase()
                val mappedRole = if (rawRole == "model" || rawRole == "assistant") "assistant" else "user"
                val parts = entry.optJSONArray("parts") ?: continue

                val textParts = mutableListOf<String>()
                val mediaParts = mutableListOf<JSONObject>()

                for (p in 0 until parts.length()) {
                    val partObj = parts.optJSONObject(p) ?: continue
                    val text = partObj.optString("text", "")
                    if (text.isNotEmpty()) {
                        textParts.add(text)
                    }
                    val inlineObj = partObj.optJSONObject("inlineData")
                        ?: partObj.optJSONObject("inline_data")
                    if (inlineObj != null) {
                        val b64 = inlineObj.optString("data", "").trim()
                        val mime = inlineObj.optString("mimeType", "")
                            .ifBlank { inlineObj.optString("mime_type", "image/jpeg") }
                            .trim()
                        if (b64.isNotEmpty()) {
                            mediaParts.add(JSONObject().apply {
                                put("type", "image_url")
                                put("image_url", JSONObject().apply {
                                    put("url", "data:$mime;base64,$b64")
                                })
                            })
                        }
                    }
                }

                if (mediaParts.isNotEmpty()) {
                    val contentArr = JSONArray()
                    val combinedText = textParts.joinToString("\n").trim()
                    if (combinedText.isNotEmpty()) {
                        contentArr.put(JSONObject().apply {
                            put("type", "text")
                            put("text", combinedText)
                        })
                    }
                    mediaParts.forEach { contentArr.put(it) }
                    messages.put(JSONObject().apply {
                        put("role", mappedRole)
                        put("content", contentArr)
                    })
                } else {
                    val combinedText = textParts.joinToString("\n").trim()
                    if (combinedText.isNotEmpty()) {
                        messages.put(JSONObject().apply {
                            put("role", mappedRole)
                            put("content", combinedText)
                        })
                    }
                }
            }
        }

        if (messages.length() == 0) {
            messages.put(JSONObject().apply {
                put("role", "user")
                put("content", "Hello")
            })
        }

        return JSONObject().apply {
            put("model", model)
            put("messages", messages)
            put("stream", stream)
            if (genConfig != null) {
                if (genConfig.has("temperature") && !genConfig.isNull("temperature")) {
                    put("temperature", genConfig.optDouble("temperature", 0.5))
                }
                val maxTok = genConfig.optInt("maxOutputTokens", 0)
                if (maxTok > 0) {
                    put("max_tokens", maxTok)
                }
            }
            if (applyJsonFormat) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
        }.toString()
    }

    fun extractOpenAiText(rawJson: String): String? = runCatching {
        val root = JSONObject(rawJson)
        val choices = root.optJSONArray("choices") ?: return null
        if (choices.length() == 0) return null
        val first = choices.optJSONObject(0) ?: return null

        val message = first.optJSONObject("message")
        val contentFromMessage = extractContentField(message?.opt("content"))
        if (!contentFromMessage.isNullOrBlank()) return contentFromMessage

        val delta = first.optJSONObject("delta")
        val contentFromDelta = extractContentField(delta?.opt("content"))
        if (!contentFromDelta.isNullOrBlank()) return contentFromDelta

        val plainText = first.optString("text", "").trim()
        if (plainText.isNotEmpty()) return plainText

        val reasoning = message?.optString("reasoning_content", "").orEmpty().trim()
        if (reasoning.startsWith("{") && reasoning.endsWith("}")) {
            return reasoning
        }
        null
    }.getOrNull()

    fun extractOpenAiDeltaText(chunkJson: String): String? = runCatching {
        val root = JSONObject(chunkJson)
        val choices = root.optJSONArray("choices") ?: return null
        if (choices.length() == 0) return null
        val first = choices.optJSONObject(0) ?: return null
        val delta = first.optJSONObject("delta")
        val deltaContent = extractContentRaw(delta?.opt("content"))
        if (!deltaContent.isNullOrEmpty()) return deltaContent

        val msg = first.optJSONObject("message")
        extractContentRaw(msg?.opt("content"))
    }.getOrNull()

    fun parseModelsList(rawJson: String): List<String> = runCatching {
        val root = JSONObject(rawJson)
        val dataArr = root.optJSONArray("data") ?: root.optJSONArray("models") ?: return emptyList()
        val allIds = LinkedHashSet<String>()
        for (i in 0 until dataArr.length()) {
            val item = dataArr.opt(i)
            val rawId = when (item) {
                is JSONObject -> item.optString("id", "").ifBlank { item.optString("name", "") }
                is String -> item
                else -> ""
            }
            val clean = GeminiConfig.sanitizeModelId(rawId)
            if (clean.isNotEmpty()) {
                allIds.add(clean)
            }
        }
        val filtered = allIds.filter { id ->
            val lower = id.lowercase()
            !lower.contains("embedding") &&
                !lower.contains("whisper") &&
                !lower.startsWith("tts") &&
                !lower.contains("moderation") &&
                !lower.contains("rerank")
        }
        val finalPool = if (filtered.isNotEmpty()) filtered else allIds.toList()
        finalPool.sortedWith(compareByDescending<String> { modelPriority(it) }.thenBy { it.lowercase() })
    }.getOrDefault(emptyList())

    private fun modelPriority(id: String): Int {
        val lower = id.lowercase()
        return when {
            lower == GeminiConfig.DEFAULT_BLUESMINDS_MODEL -> 100
            lower.startsWith("z-ai/glm") -> 90
            lower.startsWith("moonshotai/kimi") -> 88
            lower.startsWith("qwen/qwen3") -> 85
            lower.contains("deepseek") -> 82
            lower.contains("gpt-5") || lower.contains("gpt-4") -> 80
            lower.contains("claude") -> 78
            lower.contains("gemini") -> 75
            else -> 50
        }
    }

    private fun extractContentField(value: Any?): String? =
        extractContentRaw(value)?.trim()?.takeIf { it.isNotEmpty() }

    private fun extractContentRaw(value: Any?): String? {
        return when (value) {
            is String -> value.takeIf { it.isNotEmpty() }
            is JSONArray -> {
                val sb = StringBuilder()
                for (i in 0 until value.length()) {
                    val obj = value.optJSONObject(i)
                    if (obj != null) {
                        val t = obj.optString("text", "")
                        if (t.isNotEmpty()) sb.append(t)
                    } else if (value.opt(i) is String) {
                        sb.append(value.optString(i))
                    }
                }
                sb.toString().takeIf { it.isNotEmpty() }
            }
            else -> null
        }
    }
}
