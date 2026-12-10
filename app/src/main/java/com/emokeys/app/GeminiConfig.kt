package com.emokeys.app

import android.content.Context
import com.example.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Multi-provider, multi-key AI API configuration & auto-rotation cooldown store.
 *
 * Supports:
 * - Multiple user-entered API keys across [AiProvider.GEMINI] (`AIza...`) and
 *   [AiProvider.BLUESMINDS] (`sk-...`), plus bulk paste import & legacy migration
 * - Active provider preference ([ProviderPreference]) with automatic same-provider rotation
 *   and cross-provider fallback whenever quota/rate limits or invalid keys occur
 * - BluesMinds live model catalog cache + selected/manual model ID persistence
 * - Per-key health state (`READY`, `COOLDOWN`, `INVALID`), cooldown timers,
 *   cached working model, and usage / quota-hit telemetry
 * - Built-in AI Studio Secrets (`BuildConfig.GEMINI_API_KEY`) fallback
 */
object GeminiConfig {
    private const val KEY = "gemini_api_key"
    private const val KEY_CACHED_MODEL = "gemini_cached_model"
    private const val KEY_CACHED_KEY_FP = "gemini_cached_key_fp"
    private const val KEY_SLOTS_JSON = "gemini_key_slots_json"
    private const val KEY_ACTIVE_SLOT_ID = "gemini_active_slot_id"
    private const val KEY_SLOTS_INITIALIZED = "gemini_key_slots_initialized"
    private const val KEY_LAST_ROTATION_MSG = "gemini_last_rotation_msg"
    private const val KEY_PROVIDER_PREF = "ai_provider_preference"
    private const val KEY_BLUESMINDS_MODEL = "bluesminds_selected_model"
    private const val KEY_BLUESMINDS_MODELS_JSON = "bluesminds_fetched_models_json"
    private const val KEY_BLUESMINDS_MODELS_TIME = "bluesminds_fetched_models_time"
    private const val ENV_PLACEHOLDER = "MY_GEMINI_API_KEY"

    const val DEFAULT_MODEL = "gemini-2.5-flash"
    const val MODEL = DEFAULT_MODEL
    const val DEFAULT_COOLDOWN_MS = 60_000L

    const val BLUESMINDS_BASE_URL = "https://api.bluesminds.com/v1"
    const val BLUESMINDS_CHAT_ENDPOINT = "$BLUESMINDS_BASE_URL/chat/completions"
    const val BLUESMINDS_MODELS_ENDPOINT = "$BLUESMINDS_BASE_URL/models"
    const val DEFAULT_BLUESMINDS_MODEL = "z-ai/glm4.7"

    val FALLBACK_MODELS: List<String> = listOf(
        "gemini-2.5-flash",
        "gemini-2.5-flash-lite",
        "gemini-2.0-flash"
    )

    val FAST_FALLBACK_MODELS: List<String> = listOf(
        "gemini-2.5-flash-lite",
        "gemini-2.5-flash",
        "gemini-2.0-flash"
    )

    val BLUESMINDS_FALLBACK_MODELS: List<String> = listOf(
        "z-ai/glm4.7",
        "moonshotai/kimi-k2.6",
        "qwen/qwen3-next-80b-a3b-instruct"
    )

    enum class AiProvider(val displayName: String, val shortBadge: String) {
        GEMINI("Gemini", "GEMINI"),
        BLUESMINDS("BluesMinds", "BLUESMINDS")
    }

    enum class ProviderPreference {
        AUTO_ACTIVE_SLOT,
        PREFER_GEMINI,
        PREFER_BLUESMINDS
    }

    enum class KeySource {
        USER_SETTINGS,
        BUILD_CONFIG,
        NONE
    }

    enum class KeyHealthStatus {
        READY,
        COOLDOWN,
        INVALID
    }

    data class GeminiKeySlot(
        val id: String,
        val label: String,
        val apiKey: String,
        val status: KeyHealthStatus = KeyHealthStatus.READY,
        val cooldownUntilMs: Long = 0L,
        val cachedModel: String = "",
        val successCount: Int = 0,
        val quotaHitCount: Int = 0,
        val lastError: String = "",
        val createdAtMs: Long = System.currentTimeMillis(),
        val isBuiltInEnv: Boolean = false,
        val provider: AiProvider = AiProvider.GEMINI,
        val customModel: String = ""
    ) {
        fun effectiveStatus(nowMs: Long = System.currentTimeMillis()): KeyHealthStatus = when (status) {
            KeyHealthStatus.COOLDOWN -> if (cooldownUntilMs > nowMs) KeyHealthStatus.COOLDOWN else KeyHealthStatus.READY
            else -> status
        }

        fun isReady(nowMs: Long = System.currentTimeMillis()): Boolean =
            apiKey.isNotBlank() && effectiveStatus(nowMs) == KeyHealthStatus.READY

        fun cooldownRemainingSec(nowMs: Long = System.currentTimeMillis()): Int {
            if (status != KeyHealthStatus.COOLDOWN) return 0
            val diff = cooldownUntilMs - nowMs
            return if (diff <= 0L) 0 else ((diff + 999L) / 1000L).toInt()
        }

        fun maskedKey(): String {
            val k = apiKey.trim()
            if (k.length <= 10) return if (k.length <= 4) "••••" else "${k.take(2)}•••${k.takeLast(2)}"
            return "${k.take(6)}•••${k.takeLast(4)}"
        }
    }

    data class PoolSummary(
        val totalUserKeys: Int,
        val readyCount: Int,
        val cooldownCount: Int,
        val invalidCount: Int,
        val activeSlot: GeminiKeySlot?,
        val hasEnvFallback: Boolean,
        val soonestCooldownSec: Int,
        val geminiCount: Int = 0,
        val geminiReadyCount: Int = 0,
        val bluesMindsCount: Int = 0,
        val bluesMindsReadyCount: Int = 0,
        val preferredProvider: ProviderPreference = ProviderPreference.AUTO_ACTIVE_SLOT,
        val selectedBluesMindsModel: String = DEFAULT_BLUESMINDS_MODEL
    ) {
        val autoRouteEnabled: Boolean
            get() = totalUserKeys + (if (hasEnvFallback && activeSlot?.isBuiltInEnv != true) 1 else 0) >= 2

        val hasCrossProviderFallback: Boolean
            get() = (geminiReadyCount > 0 || hasEnvFallback) && bluesMindsReadyCount > 0
    }

    data class AddKeyResult(
        val added: Boolean,
        val duplicate: Boolean,
        val invalidFormat: Boolean,
        val slot: GeminiKeySlot? = null
    )

    data class BulkImportResult(
        val addedSlots: List<GeminiKeySlot>,
        val duplicateCount: Int,
        val invalidCount: Int
    )

    private val lock = Any()

    // ------------------------------------------------------------------ Provider & Model Helpers

    /** Google AI Studio Gemini API key সাধারণত "AIza" দিয়ে শুরু হয়। */
    fun looksLikeStandardGeminiKey(key: String): Boolean {
        val clean = key.trim()
        return clean.startsWith("AIza") && clean.length >= 20 && clean.none { it.isWhitespace() }
    }

    /** BluesMinds API key সাধারণত "sk-" দিয়ে শুরু হয়। */
    fun looksLikeBluesMindsKey(key: String): Boolean {
        val clean = key.trim()
        return clean.startsWith("sk-", ignoreCase = true) &&
            clean.length >= 20 &&
            clean.none { it.isWhitespace() }
    }

    fun detectProvider(apiKey: String, explicitProvider: AiProvider? = null): AiProvider {
        val clean = apiKey.trim()
        return when {
            looksLikeBluesMindsKey(clean) -> AiProvider.BLUESMINDS
            looksLikeStandardGeminiKey(clean) -> AiProvider.GEMINI
            else -> explicitProvider ?: AiProvider.GEMINI
        }
    }

    fun sanitizeModelId(raw: String): String {
        val cleaned = raw.trim()
            .removePrefix("models/")
            .replace("\r", "")
            .replace("\n", "")
            .trim()
        if (cleaned.isEmpty() || cleaned.any { it.isWhitespace() }) return ""
        return cleaned.take(128)
    }

    fun getProviderPreference(ctx: Context): ProviderPreference {
        val raw = ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .getString(KEY_PROVIDER_PREF, ProviderPreference.AUTO_ACTIVE_SLOT.name)
            .orEmpty()
        return runCatching { ProviderPreference.valueOf(raw) }
            .getOrDefault(ProviderPreference.AUTO_ACTIVE_SLOT)
    }

    fun setProviderPreference(ctx: Context, pref: ProviderPreference) {
        ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PROVIDER_PREF, pref.name)
            .apply()
    }

    fun getSelectedBluesMindsModel(ctx: Context): String {
        val stored = ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .getString(KEY_BLUESMINDS_MODEL, "")
            .orEmpty()
            .trim()
        return stored.ifBlank { DEFAULT_BLUESMINDS_MODEL }
    }

    fun setSelectedBluesMindsModel(ctx: Context, model: String): Boolean {
        val clean = sanitizeModelId(model)
        if (clean.isEmpty()) return false
        ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BLUESMINDS_MODEL, clean)
            .apply()
        return true
    }

    fun getFetchedBluesMindsModels(ctx: Context): List<String> {
        val raw = ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .getString(KEY_BLUESMINDS_MODELS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                val id = sanitizeModelId(arr.optString(i, ""))
                if (id.isNotEmpty() && !list.contains(id)) list.add(id)
            }
            list
        }.getOrDefault(emptyList())
    }

    fun setFetchedBluesMindsModels(ctx: Context, models: List<String>) {
        val cleanList = models.map { sanitizeModelId(it) }.filter { it.isNotEmpty() }.distinct()
        val arr = JSONArray()
        cleanList.forEach { arr.put(it) }
        ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BLUESMINDS_MODELS_JSON, arr.toString())
            .putLong(KEY_BLUESMINDS_MODELS_TIME, System.currentTimeMillis())
            .apply()
    }

    fun getFetchedBluesMindsModelsTimeMs(ctx: Context): Long =
        ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_BLUESMINDS_MODELS_TIME, 0L)

    fun activeDisplayModel(ctx: Context, slot: GeminiKeySlot?): String {
        if (slot == null) return DEFAULT_MODEL
        return when (slot.provider) {
            AiProvider.BLUESMINDS -> slot.customModel.ifBlank {
                getSelectedBluesMindsModel(ctx).ifBlank { slot.cachedModel.ifBlank { DEFAULT_BLUESMINDS_MODEL } }
            }
            AiProvider.GEMINI -> slot.customModel.ifBlank {
                slot.cachedModel.ifBlank { DEFAULT_MODEL }
            }
        }
    }

    // ------------------------------------------------------------------ Legacy & Core Helpers

    fun getUserKey(ctx: Context): String {
        val slots = getKeySlots(ctx)
        if (slots.isNotEmpty()) {
            val active = selectBestUserSlot(slots, getActiveSlotId(ctx), System.currentTimeMillis(), getProviderPreference(ctx))
            if (active != null && active.apiKey.isNotBlank()) return active.apiKey
            return slots.first().apiKey
        }
        return ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "")
            ?.trim()
            ?: ""
    }

    fun getEnvKey(): String {
        val raw = runCatching { BuildConfig.GEMINI_API_KEY }.getOrDefault("").trim()
        return if (raw.isBlank() || raw == ENV_PLACEHOLDER) "" else raw
    }

    fun getKey(ctx: Context): String {
        val user = getUserKey(ctx)
        if (user.isNotBlank()) return user
        return getEnvKey()
    }

    fun keySource(ctx: Context): KeySource = when {
        getKeySlots(ctx).isNotEmpty() -> KeySource.USER_SETTINGS
        getEnvKey().isNotBlank() -> KeySource.BUILD_CONFIG
        else -> KeySource.NONE
    }

    /**
     * Backward-compatible single-key setter:
     * - Empty string clears all saved user keys (matches existing unit tests & "Clear" semantics).
     * - Non-empty string updates active slot or adds a new slot if empty/new.
     */
    fun setKey(ctx: Context, key: String) {
        val clean = key.trim()
        if (clean.isEmpty()) {
            clearAllUserKeys(ctx)
            return
        }
        val detected = detectProvider(clean)
        synchronized(lock) {
            val existing = loadSlotsLocked(ctx).toMutableList()
            val match = existing.indexOfFirst { it.apiKey == clean }
            if (match >= 0) {
                val updated = existing[match].copy(
                    status = KeyHealthStatus.READY,
                    cooldownUntilMs = 0L,
                    lastError = "",
                    provider = detected
                )
                existing[match] = updated
                saveSlotsLocked(ctx, existing, updated.id)
            } else if (existing.isEmpty()) {
                val created = GeminiKeySlot(
                    id = UUID.randomUUID().toString(),
                    label = defaultLabelForProvider(detected, 1),
                    apiKey = clean,
                    provider = detected
                )
                existing.add(created)
                saveSlotsLocked(ctx, existing, created.id)
            } else {
                val activeId = getActiveSlotId(ctx)
                val activeIdx = existing.indexOfFirst { it.id == activeId }.takeIf { it >= 0 } ?: 0
                val updated = existing[activeIdx].copy(
                    apiKey = clean,
                    status = KeyHealthStatus.READY,
                    cooldownUntilMs = 0L,
                    cachedModel = "",
                    lastError = "",
                    provider = detected
                )
                existing[activeIdx] = updated
                saveSlotsLocked(ctx, existing, updated.id)
            }
        }
    }

    fun hasKey(ctx: Context): Boolean = getKey(ctx).isNotBlank()

    fun getCachedWorkingModel(ctx: Context, key: String): String? {
        val clean = key.trim()
        if (clean.isEmpty()) return null
        val slotMatch = getKeySlots(ctx).firstOrNull { it.apiKey == clean }
        if (slotMatch != null && slotMatch.cachedModel.isNotBlank()) {
            return slotMatch.cachedModel
        }
        val prefs = ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
        val fp = keyFingerprint(clean)
        if (prefs.getString(KEY_CACHED_KEY_FP, null) != fp) return null
        return prefs.getString(KEY_CACHED_MODEL, null)?.takeIf { it.isNotBlank() }
    }

    fun setCachedWorkingModel(ctx: Context, key: String, model: String) {
        val cleanModel = model.removePrefix("models/").trim()
        val cleanKey = key.trim()
        if (cleanModel.isEmpty() || cleanKey.isEmpty()) return
        synchronized(lock) {
            val slots = loadSlotsLocked(ctx).toMutableList()
            val idx = slots.indexOfFirst { it.apiKey == cleanKey }
            if (idx >= 0) {
                slots[idx] = slots[idx].copy(cachedModel = cleanModel)
                saveSlotsLocked(ctx, slots, getActiveSlotId(ctx))
            }
        }
        ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CACHED_KEY_FP, keyFingerprint(cleanKey))
            .putString(KEY_CACHED_MODEL, cleanModel)
            .apply()
    }

    fun clearCachedModel(ctx: Context) {
        synchronized(lock) {
            val slots = loadSlotsLocked(ctx).map { it.copy(cachedModel = "") }
            saveSlotsLocked(ctx, slots, getActiveSlotId(ctx))
        }
        ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_CACHED_MODEL)
            .remove(KEY_CACHED_KEY_FP)
            .apply()
    }

    // ------------------------------------------------------------------ Multi-Key Vault Operations

    fun getKeySlots(ctx: Context): List<GeminiKeySlot> = synchronized(lock) {
        val now = System.currentTimeMillis()
        val raw = loadSlotsLocked(ctx)
        var changed = false
        val normalized = raw.map { slot ->
            if (slot.status == KeyHealthStatus.COOLDOWN && slot.cooldownUntilMs <= now) {
                changed = true
                slot.copy(status = KeyHealthStatus.READY, cooldownUntilMs = 0L)
            } else {
                slot
            }
        }
        if (changed) {
            saveSlotsLocked(ctx, normalized, getActiveSlotId(ctx))
        }
        normalized
    }

    fun getActiveSlotId(ctx: Context): String? =
        ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE_SLOT_ID, null)
            ?.takeIf { it.isNotBlank() }

    fun getActiveSlot(ctx: Context): GeminiKeySlot? {
        val now = System.currentTimeMillis()
        val slots = getKeySlots(ctx)
        val bestUser = selectBestUserSlot(slots, getActiveSlotId(ctx), now, getProviderPreference(ctx))
        if (bestUser != null) return bestUser
        val env = getEnvKey()
        if (env.isNotBlank()) {
            return GeminiKeySlot(
                id = "__env_builtin__",
                label = "Built-in Secrets Key",
                apiKey = env,
                status = KeyHealthStatus.READY,
                isBuiltInEnv = true,
                provider = AiProvider.GEMINI
            )
        }
        return null
    }

    fun poolSummary(ctx: Context, nowMs: Long = System.currentTimeMillis()): PoolSummary {
        val slots = getKeySlots(ctx)
        var ready = 0
        var cooldown = 0
        var invalid = 0
        var geminiCount = 0
        var geminiReady = 0
        var bmCount = 0
        var bmReady = 0
        var soonestSec = Int.MAX_VALUE
        for (s in slots) {
            if (s.provider == AiProvider.BLUESMINDS) bmCount++ else geminiCount++
            when (s.effectiveStatus(nowMs)) {
                KeyHealthStatus.READY -> {
                    ready++
                    if (s.provider == AiProvider.BLUESMINDS) bmReady++ else geminiReady++
                }
                KeyHealthStatus.COOLDOWN -> {
                    cooldown++
                    val rem = s.cooldownRemainingSec(nowMs)
                    if (rem > 0 && rem < soonestSec) soonestSec = rem
                }
                KeyHealthStatus.INVALID -> invalid++
            }
        }
        val active = getActiveSlot(ctx)
        val envPresent = getEnvKey().isNotBlank()
        return PoolSummary(
            totalUserKeys = slots.size,
            readyCount = ready,
            cooldownCount = cooldown,
            invalidCount = invalid,
            activeSlot = active,
            hasEnvFallback = envPresent,
            soonestCooldownSec = if (soonestSec == Int.MAX_VALUE) 0 else soonestSec,
            geminiCount = geminiCount,
            geminiReadyCount = geminiReady,
            bluesMindsCount = bmCount,
            bluesMindsReadyCount = bmReady,
            preferredProvider = getProviderPreference(ctx),
            selectedBluesMindsModel = getSelectedBluesMindsModel(ctx)
        )
    }

    fun addKey(
        ctx: Context,
        apiKey: String,
        label: String? = null,
        makeActive: Boolean = false,
        provider: AiProvider? = null,
        customModel: String = ""
    ): AddKeyResult {
        val cleanKey = sanitizeCandidateToken(apiKey)
        if (cleanKey.length < 16 || cleanKey.any { it.isWhitespace() }) {
            return AddKeyResult(added = false, duplicate = false, invalidFormat = true)
        }
        val resolvedProvider = detectProvider(cleanKey, provider)
        val cleanCustomModel = sanitizeModelId(customModel)
        synchronized(lock) {
            val slots = loadSlotsLocked(ctx).toMutableList()
            val dup = slots.firstOrNull { it.apiKey == cleanKey }
            if (dup != null) {
                if (makeActive) {
                    saveSlotsLocked(ctx, slots, dup.id)
                }
                return AddKeyResult(added = false, duplicate = true, invalidFormat = false, slot = dup)
            }
            val nextNumber = slots.count { it.provider == resolvedProvider } + 1
            val finalLabel = label?.trim()?.takeIf { it.isNotEmpty() }
                ?: if (slots.none { it.provider == AiProvider.BLUESMINDS } && resolvedProvider == AiProvider.GEMINI) {
                    "Key #${slots.size + 1}"
                } else {
                    defaultLabelForProvider(resolvedProvider, nextNumber)
                }
            val created = GeminiKeySlot(
                id = UUID.randomUUID().toString(),
                label = finalLabel,
                apiKey = cleanKey,
                provider = resolvedProvider,
                customModel = cleanCustomModel
            )
            slots.add(created)
            val newActiveId = if (makeActive || getActiveSlotId(ctx) == null || slots.size == 1) {
                created.id
            } else {
                getActiveSlotId(ctx)
            }
            saveSlotsLocked(ctx, slots, newActiveId)
            return AddKeyResult(added = true, duplicate = false, invalidFormat = false, slot = created)
        }
    }

    /**
     * Parses pasted text containing multiple Gemini or BluesMinds API keys
     * (newline, comma, semicolon, or whitespace separated).
     * Automatically strips bullets/quotes, deduplicates, and validates tokens.
     */
    fun parseBulkCandidates(rawText: String): Pair<List<String>, Int> {
        val tokens = rawText
            .split('\n', '\r', ',', ';', '\t', ' ')
            .map { sanitizeCandidateToken(it) }
            .filter { it.isNotEmpty() }
        val valid = LinkedHashSet<String>()
        var invalidCount = 0
        for (t in tokens) {
            if (
                looksLikeStandardGeminiKey(t) ||
                looksLikeBluesMindsKey(t) ||
                (t.length >= 24 && t.none { it.isWhitespace() } && t.all { it.isLetterOrDigit() || it == '_' || it == '-' || it == '.' })
            ) {
                valid.add(t)
            } else {
                invalidCount++
            }
        }
        return valid.toList() to invalidCount
    }

    fun importBulkKeys(
        ctx: Context,
        rawText: String,
        defaultProvider: AiProvider? = null
    ): BulkImportResult {
        val (candidates, invalidCount) = parseBulkCandidates(rawText)
        val added = mutableListOf<GeminiKeySlot>()
        var duplicates = 0
        synchronized(lock) {
            val slots = loadSlotsLocked(ctx).toMutableList()
            val existingKeys = slots.map { it.apiKey }.toHashSet()
            var activeId = getActiveSlotId(ctx)
            for (k in candidates) {
                if (!existingKeys.add(k)) {
                    duplicates++
                    continue
                }
                val detected = detectProvider(k, defaultProvider)
                val providerIndex = slots.count { it.provider == detected } + 1
                val slotLabel = if (detected == AiProvider.GEMINI && defaultProvider == null && slots.none { it.provider == AiProvider.BLUESMINDS }) {
                    "Key #${slots.size + 1}"
                } else {
                    defaultLabelForProvider(detected, providerIndex)
                }
                val slot = GeminiKeySlot(
                    id = UUID.randomUUID().toString(),
                    label = slotLabel,
                    apiKey = k,
                    provider = detected
                )
                slots.add(slot)
                added.add(slot)
                if (activeId == null) activeId = slot.id
            }
            if (added.isNotEmpty()) {
                saveSlotsLocked(ctx, slots, activeId)
            }
        }
        return BulkImportResult(
            addedSlots = added,
            duplicateCount = duplicates,
            invalidCount = invalidCount
        )
    }

    fun setActiveSlot(ctx: Context, slotId: String): Boolean = synchronized(lock) {
        val slots = loadSlotsLocked(ctx).toMutableList()
        val idx = slots.indexOfFirst { it.id == slotId }
        if (idx < 0) return@synchronized false
        val s = slots[idx]
        if (s.status == KeyHealthStatus.COOLDOWN && s.cooldownUntilMs <= System.currentTimeMillis()) {
            slots[idx] = s.copy(status = KeyHealthStatus.READY, cooldownUntilMs = 0L)
        }
        saveSlotsLocked(ctx, slots, slotId)
        true
    }

    fun updateSlotCustomModel(ctx: Context, slotId: String, model: String) {
        val clean = sanitizeModelId(model)
        synchronized(lock) {
            val slots = loadSlotsLocked(ctx).toMutableList()
            val idx = slots.indexOfFirst { it.id == slotId }
            if (idx < 0) return
            slots[idx] = slots[idx].copy(customModel = clean)
            saveSlotsLocked(ctx, slots, getActiveSlotId(ctx))
        }
    }

    fun removeSlot(ctx: Context, slotId: String) {
        synchronized(lock) {
            val slots = loadSlotsLocked(ctx).toMutableList()
            val removed = slots.removeAll { it.id == slotId }
            if (!removed) return
            val currentActive = getActiveSlotId(ctx)
            val nextActive = if (currentActive == slotId) {
                slots.firstOrNull { it.isReady() }?.id ?: slots.firstOrNull()?.id
            } else {
                currentActive
            }
            saveSlotsLocked(ctx, slots, nextActive)
        }
    }

    fun updateSlotLabel(ctx: Context, slotId: String, newLabel: String) {
        val clean = newLabel.trim()
        if (clean.isEmpty()) return
        synchronized(lock) {
            val slots = loadSlotsLocked(ctx).toMutableList()
            val idx = slots.indexOfFirst { it.id == slotId }
            if (idx < 0) return
            slots[idx] = slots[idx].copy(label = clean.take(28))
            saveSlotsLocked(ctx, slots, getActiveSlotId(ctx))
        }
    }

    fun resetCooldown(ctx: Context, slotId: String) {
        synchronized(lock) {
            val slots = loadSlotsLocked(ctx).toMutableList()
            val idx = slots.indexOfFirst { it.id == slotId }
            if (idx < 0) return
            slots[idx] = slots[idx].copy(
                status = KeyHealthStatus.READY,
                cooldownUntilMs = 0L,
                lastError = ""
            )
            saveSlotsLocked(ctx, slots, getActiveSlotId(ctx))
        }
    }

    fun resetAllCooldowns(ctx: Context) {
        synchronized(lock) {
            val slots = loadSlotsLocked(ctx).map {
                if (it.status == KeyHealthStatus.COOLDOWN || it.status == KeyHealthStatus.INVALID) {
                    it.copy(status = KeyHealthStatus.READY, cooldownUntilMs = 0L, lastError = "")
                } else it
            }
            saveSlotsLocked(ctx, slots, getActiveSlotId(ctx))
        }
    }

    fun clearAllUserKeys(ctx: Context) {
        synchronized(lock) {
            ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY)
                .remove(KEY_CACHED_MODEL)
                .remove(KEY_CACHED_KEY_FP)
                .remove(KEY_ACTIVE_SLOT_ID)
                .remove(KEY_LAST_ROTATION_MSG)
                .putString(KEY_SLOTS_JSON, "[]")
                .putBoolean(KEY_SLOTS_INITIALIZED, true)
                .apply()
        }
    }

    fun markSlotSuccess(ctx: Context, apiKey: String, model: String) {
        val cleanKey = apiKey.trim()
        val cleanModel = model.removePrefix("models/").trim()
        if (cleanKey.isEmpty()) return
        synchronized(lock) {
            val slots = loadSlotsLocked(ctx).toMutableList()
            val idx = slots.indexOfFirst { it.apiKey == cleanKey }
            if (idx >= 0) {
                val cur = slots[idx]
                slots[idx] = cur.copy(
                    status = KeyHealthStatus.READY,
                    cooldownUntilMs = 0L,
                    cachedModel = cleanModel.ifEmpty { cur.cachedModel },
                    successCount = cur.successCount + 1,
                    lastError = ""
                )
                val activeId = getActiveSlotId(ctx)
                val activeSlot = slots.firstOrNull { it.id == activeId }
                val newActive = if (activeSlot == null || !activeSlot.isReady()) slots[idx].id else activeId
                saveSlotsLocked(ctx, slots, newActive)
            }
        }
        setCachedWorkingModel(ctx, cleanKey, cleanModel)
    }

    fun markSlotCooldown(
        ctx: Context,
        apiKey: String,
        cooldownMs: Long = DEFAULT_COOLDOWN_MS,
        errorMsg: String = ""
    ) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) return
        val until = System.currentTimeMillis() + cooldownMs.coerceIn(10_000L, 600_000L)
        synchronized(lock) {
            val slots = loadSlotsLocked(ctx).toMutableList()
            val idx = slots.indexOfFirst { it.apiKey == cleanKey }
            if (idx >= 0) {
                val cur = slots[idx]
                slots[idx] = cur.copy(
                    status = KeyHealthStatus.COOLDOWN,
                    cooldownUntilMs = until,
                    quotaHitCount = cur.quotaHitCount + 1,
                    lastError = errorMsg.take(140)
                )
                val nextReady = selectNextReadySlotAfter(slots, cur.id, System.currentTimeMillis())
                val nextActiveId = nextReady?.id ?: getActiveSlotId(ctx)
                saveSlotsLocked(ctx, slots, nextActiveId)
            }
        }
    }

    fun markSlotInvalid(ctx: Context, apiKey: String, errorMsg: String = "") {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) return
        synchronized(lock) {
            val slots = loadSlotsLocked(ctx).toMutableList()
            val idx = slots.indexOfFirst { it.apiKey == cleanKey }
            if (idx >= 0) {
                val cur = slots[idx]
                slots[idx] = cur.copy(
                    status = KeyHealthStatus.INVALID,
                    cooldownUntilMs = 0L,
                    lastError = errorMsg.take(140)
                )
                val nextReady = selectNextReadySlotAfter(slots, cur.id, System.currentTimeMillis())
                val nextActiveId = nextReady?.id ?: getActiveSlotId(ctx)
                saveSlotsLocked(ctx, slots, nextActiveId)
            }
        }
    }

    /**
     * Returns ordered healthy candidate slots to try for an auto-routed AI request:
     * 1. Preferred provider's ready slots (respecting active slot first when eligible)
     * 2. Remaining ready slots from the alternate provider (cross-provider auto-fallback)
     * 3. Built-in Gemini env key slot (if present and distinct from user keys)
     */
    fun orderedCandidateSlots(ctx: Context, nowMs: Long = System.currentTimeMillis()): List<GeminiKeySlot> {
        val slots = getKeySlots(ctx)
        val result = ArrayList<GeminiKeySlot>(slots.size + 1)
        val seenKeys = HashSet<String>()

        if (slots.isNotEmpty()) {
            val activeId = getActiveSlotId(ctx)
            val startIdx = slots.indexOfFirst { it.id == activeId }.takeIf { it >= 0 } ?: 0
            val activeProvider = slots[startIdx].provider
            val pref = getProviderPreference(ctx)

            val primaryProvider = when (pref) {
                ProviderPreference.AUTO_ACTIVE_SLOT -> activeProvider
                ProviderPreference.PREFER_GEMINI -> AiProvider.GEMINI
                ProviderPreference.PREFER_BLUESMINDS -> AiProvider.BLUESMINDS
            }

            // Pass 1: primary provider ready slots in round-robin starting at active slot
            for (offset in slots.indices) {
                val s = slots[(startIdx + offset) % slots.size]
                if (s.provider == primaryProvider && s.isReady(nowMs) && seenKeys.add(s.apiKey)) {
                    result.add(s)
                }
            }

            // Pass 2: cross-provider fallback ready slots
            for (offset in slots.indices) {
                val s = slots[(startIdx + offset) % slots.size]
                if (s.provider != primaryProvider && s.isReady(nowMs) && seenKeys.add(s.apiKey)) {
                    result.add(s)
                }
            }
        }

        val env = getEnvKey()
        if (env.isNotBlank() && seenKeys.add(env)) {
            result.add(
                GeminiKeySlot(
                    id = "__env_builtin__",
                    label = "Secrets Key",
                    apiKey = env,
                    status = KeyHealthStatus.READY,
                    isBuiltInEnv = true,
                    provider = AiProvider.GEMINI
                )
            )
        }
        return result
    }

    fun getLastRotationBanner(ctx: Context): String? =
        ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LAST_ROTATION_MSG, null)
            ?.takeIf { it.isNotBlank() }

    fun setLastRotationBanner(ctx: Context, message: String?) {
        ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .edit().apply {
                if (message.isNullOrBlank()) remove(KEY_LAST_ROTATION_MSG)
                else putString(KEY_LAST_ROTATION_MSG, message)
            }.apply()
    }

    // ------------------------------------------------------------------ Internal Serialization & Migration

    private fun defaultLabelForProvider(provider: AiProvider, number: Int): String = when (provider) {
        AiProvider.GEMINI -> "Gemini #$number"
        AiProvider.BLUESMINDS -> "BluesMinds #$number"
    }

    private fun selectBestUserSlot(
        slots: List<GeminiKeySlot>,
        activeId: String?,
        nowMs: Long,
        pref: ProviderPreference = ProviderPreference.AUTO_ACTIVE_SLOT
    ): GeminiKeySlot? {
        if (slots.isEmpty()) return null
        val active = slots.firstOrNull { it.id == activeId }
        val preferredProvider = when (pref) {
            ProviderPreference.AUTO_ACTIVE_SLOT -> null
            ProviderPreference.PREFER_GEMINI -> AiProvider.GEMINI
            ProviderPreference.PREFER_BLUESMINDS -> AiProvider.BLUESMINDS
        }
        if (preferredProvider != null) {
            if (active != null && active.provider == preferredProvider && active.isReady(nowMs)) return active
            slots.firstOrNull { it.provider == preferredProvider && it.isReady(nowMs) }?.let { return it }
        }
        if (active != null && active.isReady(nowMs)) return active
        return slots.firstOrNull { it.isReady(nowMs) } ?: active ?: slots.first()
    }

    private fun selectNextReadySlotAfter(
        slots: List<GeminiKeySlot>,
        excludedId: String,
        nowMs: Long
    ): GeminiKeySlot? {
        val idx = slots.indexOfFirst { it.id == excludedId }.takeIf { it >= 0 } ?: 0
        val sameProviderFirst = slots[idx].provider
        for (offset in 1 until slots.size) {
            val s = slots[(idx + offset) % slots.size]
            if (s.id != excludedId && s.provider == sameProviderFirst && s.isReady(nowMs)) return s
        }
        for (offset in 1 until slots.size) {
            val s = slots[(idx + offset) % slots.size]
            if (s.id != excludedId && s.isReady(nowMs)) return s
        }
        return null
    }

    private fun loadSlotsLocked(ctx: Context): List<GeminiKeySlot> {
        val prefs = ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
        val initialized = prefs.getBoolean(KEY_SLOTS_INITIALIZED, false)
        val rawJson = prefs.getString(KEY_SLOTS_JSON, null)

        if (rawJson != null) {
            val parsed = parseSlotsJson(rawJson)
            if (parsed.isNotEmpty() || initialized) return parsed
        }

        // Legacy migration from single `gemini_api_key`
        val legacyKey = prefs.getString(KEY, "")?.trim().orEmpty()
        if (legacyKey.isNotEmpty()) {
            val legacyModel = prefs.getString(KEY_CACHED_MODEL, "")?.trim().orEmpty()
            val migrated = GeminiKeySlot(
                id = UUID.randomUUID().toString(),
                label = "Key #1",
                apiKey = legacyKey,
                cachedModel = legacyModel,
                provider = detectProvider(legacyKey)
            )
            saveSlotsLocked(ctx, listOf(migrated), migrated.id)
            return listOf(migrated)
        }
        return emptyList()
    }

    private fun saveSlotsLocked(
        ctx: Context,
        slots: List<GeminiKeySlot>,
        activeId: String?
    ) {
        val arr = JSONArray()
        for (s in slots) {
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("label", s.label)
                put("apiKey", s.apiKey)
                put("status", s.status.name)
                put("cooldownUntilMs", s.cooldownUntilMs)
                put("cachedModel", s.cachedModel)
                put("successCount", s.successCount)
                put("quotaHitCount", s.quotaHitCount)
                put("lastError", s.lastError)
                put("createdAtMs", s.createdAtMs)
                put("provider", s.provider.name)
                put("customModel", s.customModel)
            })
        }
        val activeSlot = slots.firstOrNull { it.id == activeId } ?: slots.firstOrNull()
        ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .edit().apply {
                putString(KEY_SLOTS_JSON, arr.toString())
                putBoolean(KEY_SLOTS_INITIALIZED, true)
                if (activeSlot != null) {
                    putString(KEY_ACTIVE_SLOT_ID, activeSlot.id)
                    putString(KEY, activeSlot.apiKey)
                } else {
                    remove(KEY_ACTIVE_SLOT_ID)
                    remove(KEY)
                }
            }.apply()
    }

    private fun parseSlotsJson(rawJson: String): List<GeminiKeySlot> = runCatching {
        val arr = JSONArray(rawJson)
        val out = ArrayList<GeminiKeySlot>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val key = o.optString("apiKey", "").trim()
            if (key.isEmpty()) continue
            val statusStr = o.optString("status", KeyHealthStatus.READY.name)
            val status = runCatching { KeyHealthStatus.valueOf(statusStr) }
                .getOrDefault(KeyHealthStatus.READY)
            val providerStr = o.optString("provider", "")
            val provider = runCatching {
                if (providerStr.isNotBlank()) AiProvider.valueOf(providerStr) else detectProvider(key)
            }.getOrElse { detectProvider(key) }
            out.add(
                GeminiKeySlot(
                    id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                    label = o.optString("label").ifBlank { "Key #${i + 1}" },
                    apiKey = key,
                    status = status,
                    cooldownUntilMs = o.optLong("cooldownUntilMs", 0L),
                    cachedModel = o.optString("cachedModel", ""),
                    successCount = o.optInt("successCount", 0),
                    quotaHitCount = o.optInt("quotaHitCount", 0),
                    lastError = o.optString("lastError", ""),
                    createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis()),
                    provider = provider,
                    customModel = o.optString("customModel", "")
                )
            )
        }
        out
    }.getOrDefault(emptyList())

    private fun sanitizeCandidateToken(raw: String): String =
        raw.trim()
            .trim('"', '\'', '`', '•', '-', '*', '[', ']', '(', ')')
            .trim()

    private fun keyFingerprint(key: String): String =
        "${key.length}:${key.take(6)}:${key.takeLast(4)}"
}
