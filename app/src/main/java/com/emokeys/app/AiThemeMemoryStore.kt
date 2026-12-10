package com.emokeys.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class AiThemeChatRole {
    USER,
    AI,
    SYSTEM;

    companion object {
        fun fromName(raw: String?): AiThemeChatRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AI
    }
}

data class AiThemeMemoryNote(
    val id: String,
    val text: String,
    val source: String = "ai", // "ai" | "user"
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("text", text)
        put("source", source)
        put("createdAtMs", createdAtMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): AiThemeMemoryNote? {
            val clean = obj.optString("text").trim()
            if (clean.isEmpty()) return null
            return AiThemeMemoryNote(
                id = obj.optString("id").takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString().take(8),
                text = clean.take(180),
                source = obj.optString("source", "ai").ifBlank { "ai" },
                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
            )
        }
    }
}

data class AiThemeChatTurn(
    val id: String = UUID.randomUUID().toString().take(8),
    val role: AiThemeChatRole,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val appliedThemeJson: String? = null,
    val appliedThemeName: String? = null,
    val quickSuggestions: List<String> = emptyList(),
    val savedMemoryNote: String? = null,
    val isError: Boolean = false,
    val designCodeSnippet: String? = null,
    val buildStages: List<String> = emptyList(),
    val attachedMediaName: String? = null,
    val attachedMediaIsVideo: Boolean = false,
    val attachedMediaPosterPath: String? = null,
) {
    fun restoreTheme(): AiGeneratedTheme? {
        val raw = appliedThemeJson?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { AiGeneratedTheme.fromJson(JSONObject(raw)) }.getOrNull()
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("role", role.name)
        put("text", text)
        put("timestampMs", timestampMs)
        put("appliedThemeJson", appliedThemeJson ?: "")
        put("appliedThemeName", appliedThemeName ?: "")
        put("savedMemoryNote", savedMemoryNote ?: "")
        put("isError", isError)
        put("quickSuggestions", JSONArray(quickSuggestions))
        put("designCodeSnippet", designCodeSnippet ?: "")
        if (buildStages.isNotEmpty()) {
            put("buildStages", JSONArray(buildStages))
        }
        if (!attachedMediaName.isNullOrBlank()) {
            put("attachedMediaName", attachedMediaName)
            put("attachedMediaIsVideo", attachedMediaIsVideo)
            put("attachedMediaPosterPath", attachedMediaPosterPath ?: "")
        }
    }

    companion object {
        fun fromJson(obj: JSONObject): AiThemeChatTurn? {
            val cleanText = obj.optString("text").trim()
            if (cleanText.isEmpty()) return null
            val suggArr = obj.optJSONArray("quickSuggestions")
            val suggestions = buildList {
                if (suggArr != null) {
                    for (i in 0 until suggArr.length()) {
                        val s = suggArr.optString(i).trim()
                        if (s.isNotEmpty()) add(s.take(42))
                    }
                }
            }
            val stagesArr = obj.optJSONArray("buildStages")
            val stages = buildList {
                if (stagesArr != null) {
                    for (i in 0 until stagesArr.length()) {
                        val s = stagesArr.optString(i).trim()
                        if (s.isNotEmpty()) add(s.take(80))
                    }
                }
            }
            return AiThemeChatTurn(
                id = obj.optString("id").takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString().take(8),
                role = AiThemeChatRole.fromName(obj.optString("role")),
                text = cleanText,
                timestampMs = obj.optLong("timestampMs", System.currentTimeMillis()),
                appliedThemeJson = obj.optString("appliedThemeJson").takeIf { it.isNotBlank() },
                appliedThemeName = obj.optString("appliedThemeName").takeIf { it.isNotBlank() },
                quickSuggestions = suggestions,
                savedMemoryNote = obj.optString("savedMemoryNote").takeIf { it.isNotBlank() },
                isError = obj.optBoolean("isError", false),
                designCodeSnippet = obj.optString("designCodeSnippet").takeIf { it.isNotBlank() },
                buildStages = stages,
                attachedMediaName = obj.optString("attachedMediaName").takeIf { it.isNotBlank() },
                attachedMediaIsVideo = obj.optBoolean("attachedMediaIsVideo", false),
                attachedMediaPosterPath = obj.optString("attachedMediaPosterPath").takeIf { it.isNotBlank() },
            )
        }
    }
}

/**
 * Persistent memory & multi-turn chat store for the AI Theme Chat Designer.
 * Stores:
 *  1. Long-term style/color/typography preferences across sessions ([listMemoryNotes])
 *  2. Per-theme & active-draft conversational design history ([loadChatHistory])
 */
object AiThemeMemoryStore {
    private const val PREFS = "bk"
    private const val KEY_NOTES = "ai_theme_user_memory_v1"
    private const val KEY_CHATS = "ai_theme_chat_sessions_v1"
    const val DRAFT_SESSION_KEY = "draft"
    private const val MAX_NOTES = 18
    private const val MAX_TURNS_PER_SESSION = 30
    private const val MAX_SESSIONS = 16

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---------------- Long-Term Style Memory ----------------

    fun listMemoryNotes(ctx: Context): List<AiThemeMemoryNote> {
        val raw = prefs(ctx).getString(KEY_NOTES, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    AiThemeMemoryNote.fromJson(obj)?.let(::add)
                }
            }
        }.getOrElse { emptyList() }
    }

    fun addMemoryNote(ctx: Context, rawText: String, source: String = "ai"): AiThemeMemoryNote? {
        val clean = rawText.trim().take(180)
        if (clean.length < 3) return null
        val existing = listMemoryNotes(ctx).toMutableList()
        val normNew = clean.lowercase()
        val dupIdx = existing.indexOfFirst {
            val normOld = it.text.lowercase()
            normOld == normNew || normOld.contains(normNew) || normNew.contains(normOld)
        }
        val entry = AiThemeMemoryNote(
            id = if (dupIdx >= 0) existing[dupIdx].id else UUID.randomUUID().toString().take(8),
            text = clean,
            source = source,
            createdAtMs = System.currentTimeMillis(),
        )
        if (dupIdx >= 0) {
            existing.removeAt(dupIdx)
        }
        existing.add(0, entry)
        val trimmed = existing.take(MAX_NOTES)
        writeNotes(ctx, trimmed)
        return entry
    }

    fun removeMemoryNote(ctx: Context, noteId: String): Boolean {
        val current = listMemoryNotes(ctx).toMutableList()
        val removed = current.removeAll { it.id == noteId }
        if (removed) writeNotes(ctx, current)
        return removed
    }

    fun clearMemoryNotes(ctx: Context) {
        prefs(ctx).edit().remove(KEY_NOTES).apply()
    }

    private fun writeNotes(ctx: Context, notes: List<AiThemeMemoryNote>) {
        val arr = JSONArray()
        notes.forEach { arr.put(it.toJson()) }
        prefs(ctx).edit().putString(KEY_NOTES, arr.toString()).apply()
    }

    // ---------------- Chat History per Session ----------------

    fun sessionKeyFor(themeId: String?): String =
        themeId?.takeIf { it.startsWith(Themes.AI_ID_PREFIX) } ?: DRAFT_SESSION_KEY

    fun loadChatHistory(ctx: Context, sessionKey: String): List<AiThemeChatTurn> {
        val root = loadChatsRoot(ctx)
        val arr = root.optJSONArray(sessionKey) ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                AiThemeChatTurn.fromJson(obj)?.let(::add)
            }
        }
    }

    fun appendChatTurn(ctx: Context, sessionKey: String, turn: AiThemeChatTurn): List<AiThemeChatTurn> {
        val root = loadChatsRoot(ctx)
        val updated = (loadChatHistory(ctx, sessionKey) + turn).takeLast(MAX_TURNS_PER_SESSION)
        saveSessionTurns(ctx, root, sessionKey, updated)
        return updated
    }

    fun replaceChatHistory(ctx: Context, sessionKey: String, turns: List<AiThemeChatTurn>) {
        val root = loadChatsRoot(ctx)
        saveSessionTurns(ctx, root, sessionKey, turns.takeLast(MAX_TURNS_PER_SESSION))
    }

    fun clearChatHistory(ctx: Context, sessionKey: String) {
        val root = loadChatsRoot(ctx)
        root.remove(sessionKey)
        prefs(ctx).edit().putString(KEY_CHATS, root.toString()).apply()
    }

    fun copySessionHistory(ctx: Context, fromKey: String, toKey: String) {
        if (fromKey == toKey) return
        val source = loadChatHistory(ctx, fromKey)
        if (source.isEmpty()) return
        val root = loadChatsRoot(ctx)
        saveSessionTurns(ctx, root, toKey, source)
    }

    fun seedWelcomeIfEmpty(
        ctx: Context,
        sessionKey: String,
        currentDraft: AiGeneratedTheme,
        isBn: Boolean,
    ): List<AiThemeChatTurn> {
        val existing = loadChatHistory(ctx, sessionKey)
        if (existing.isNotEmpty()) return existing
        val memoryCount = listMemoryNotes(ctx).size
        val welcomeText = if (isBn) {
            buildString {
                append("হাই! আমি আপনার **AI Theme Designer**। আমরা কথা বলে লাইভ প্রিভিউ দেখে আপনার কিবোর্ড থিম বানাবো।\n")
                append("এখন আমি **naxxivo.online ফটো গ্যালারি** থেকে স্ট্যাটিক ফটো থিম সেট করতে পারি, ৩ডি প্রিজম/লেজার/সোনার ৪ডি শেডার লিখতে পারি, আর ছবি/ভিডিও দেখে হুবহু ম্যাচিং থিম বানাতে পারি!")
                if (memoryCount > 0) {
                    append("\n(আপনার ${memoryCount}টি পছন্দের ডিজাইন মেমোরি লোড করা আছে)")
                }
            }
        } else {
            buildString {
                append("Hey! I'm your **AI Theme Designer**. Let's chat and design your live keyboard theme together — just like building an app!\n")
                append("I can now browse & apply static **Photo Wallpapers**, write **3D Prism / Cyber Laser / Sonar 4D** procedural layers, and match any photo or video you share.")
                if (memoryCount > 0) {
                    append("\n($memoryCount saved style preferences loaded from Memory)")
                }
            }
        }
        val starterChips = if (isBn) {
            listOf(
                "⚡ পিংক আর বজ্রপাত ৪ডি থিম বানাও",
                "🖼️ ফটো ওয়ালপেপার দিয়ে গ্লাস থিম দাও",
                "💎 ৩ডি প্রিজম আর তুষার ক্রিস্টাল দাও",
            )
        } else {
            listOf(
                "⚡ Pink & lightning 4D neon theme",
                "🖼️ Apply a Photo Wallpaper + glass keys",
                "💎 3D crystal prism & frost snow theme",
            )
        }
        val seed = AiThemeChatTurn(
            id = "welcome",
            role = AiThemeChatRole.AI,
            text = welcomeText,
            appliedThemeJson = null,
            appliedThemeName = "${currentDraft.emoji} ${currentDraft.name}",
            quickSuggestions = starterChips,
        )
        return appendChatTurn(ctx, sessionKey, seed)
    }

    private fun loadChatsRoot(ctx: Context): JSONObject {
        val raw = prefs(ctx).getString(KEY_CHATS, null).orEmpty()
        if (raw.isBlank()) return JSONObject()
        return runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
    }

    private fun saveSessionTurns(
        ctx: Context,
        root: JSONObject,
        sessionKey: String,
        turns: List<AiThemeChatTurn>,
    ) {
        val arr = JSONArray()
        turns.forEach { arr.put(it.toJson()) }
        root.put(sessionKey, arr)
        // Evict oldest keys if sessions grow past MAX_SESSIONS (never evict DRAFT_SESSION_KEY or current key)
        if (root.length() > MAX_SESSIONS) {
            val keys = buildList {
                val it = root.keys()
                while (it.hasNext()) add(it.next())
            }
            for (k in keys) {
                if (root.length() <= MAX_SESSIONS) break
                if (k != DRAFT_SESSION_KEY && k != sessionKey) {
                    root.remove(k)
                }
            }
        }
        prefs(ctx).edit().putString(KEY_CHATS, root.toString()).apply()
    }
}
