package com.banglakeys.app

import android.content.Context
import com.example.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Multi-key Gemini API configuration & auto-rotation cooldown store.
 *
 * Supports:
 * - Multiple user-entered Gemini API keys (labeled slots + bulk paste import)
 * - Automatic migration from legacy single key (`gemini_api_key`)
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
    private const val ENV_PLACEHOLDER = "MY_GEMINI_API_KEY"

    const val DEFAULT_MODEL = "gemini-2.5-flash"
    const val MODEL = DEFAULT_MODEL
    const val DEFAULT_COOLDOWN_MS = 60_000L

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
        val isBuiltInEnv: Boolean = false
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
        val soonestCooldownSec: Int
    ) {
        val autoRouteEnabled: Boolean
            get() = totalUserKeys + (if (hasEnvFallback && activeSlot?.isBuiltInEnv != true) 1 else 0) >= 2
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

    // ------------------------------------------------------------------ Legacy & Core Helpers

    fun getUserKey(ctx: Context): String {
        val slots = getKeySlots(ctx)
        if (slots.isNotEmpty()) {
            val active = selectBestUserSlot(slots, getActiveSlotId(ctx), System.currentTimeMillis())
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
        synchronized(lock) {
            val existing = loadSlotsLocked(ctx).toMutableList()
            val match = existing.indexOfFirst { it.apiKey == clean }
            if (match >= 0) {
                val updated = existing[match].copy(
                    status = KeyHealthStatus.READY,
                    cooldownUntilMs = 0L,
                    lastError = ""
                )
                existing[match] = updated
                saveSlotsLocked(ctx, existing, updated.id)
            } else if (existing.isEmpty()) {
                val created = GeminiKeySlot(
                    id = UUID.randomUUID().toString(),
                    label = "Key #1",
                    apiKey = clean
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
                    lastError = ""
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

    /** Google AI Studio Gemini API key সাধারণত "AIza" দিয়ে শুরু হয়। */
    fun looksLikeStandardGeminiKey(key: String): Boolean =
        key.trim().startsWith("AIza") && key.trim().length >= 20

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
        val bestUser = selectBestUserSlot(slots, getActiveSlotId(ctx), now)
        if (bestUser != null) return bestUser
        val env = getEnvKey()
        if (env.isNotBlank()) {
            return GeminiKeySlot(
                id = "__env_builtin__",
                label = "Built-in Secrets Key",
                apiKey = env,
                status = KeyHealthStatus.READY,
                isBuiltInEnv = true
            )
        }
        return null
    }

    fun poolSummary(ctx: Context, nowMs: Long = System.currentTimeMillis()): PoolSummary {
        val slots = getKeySlots(ctx)
        var ready = 0
        var cooldown = 0
        var invalid = 0
        var soonestSec = Int.MAX_VALUE
        for (s in slots) {
            when (s.effectiveStatus(nowMs)) {
                KeyHealthStatus.READY -> ready++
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
            soonestCooldownSec = if (soonestSec == Int.MAX_VALUE) 0 else soonestSec
        )
    }

    fun addKey(
        ctx: Context,
        apiKey: String,
        label: String? = null,
        makeActive: Boolean = false
    ): AddKeyResult {
        val cleanKey = sanitizeCandidateToken(apiKey)
        if (cleanKey.length < 16 || cleanKey.contains(" ")) {
            return AddKeyResult(added = false, duplicate = false, invalidFormat = true)
        }
        synchronized(lock) {
            val slots = loadSlotsLocked(ctx).toMutableList()
            val dup = slots.firstOrNull { it.apiKey == cleanKey }
            if (dup != null) {
                if (makeActive) {
                    saveSlotsLocked(ctx, slots, dup.id)
                }
                return AddKeyResult(added = false, duplicate = true, invalidFormat = false, slot = dup)
            }
            val nextNumber = slots.size + 1
            val finalLabel = label?.trim()?.takeIf { it.isNotEmpty() } ?: "Key #$nextNumber"
            val created = GeminiKeySlot(
                id = UUID.randomUUID().toString(),
                label = finalLabel,
                apiKey = cleanKey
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
     * Parses pasted text containing multiple Gemini API keys (newline, comma, semicolon, or whitespace separated).
     * Automatically strips bullets/quotes, deduplicates, and adds valid keys.
     */
    fun parseBulkCandidates(rawText: String): Pair<List<String>, Int> {
        val tokens = rawText
            .split('\n', '\r', ',', ';', '\t', ' ')
            .map { sanitizeCandidateToken(it) }
            .filter { it.isNotEmpty() }
        val valid = LinkedHashSet<String>()
        var invalidCount = 0
        for (t in tokens) {
            if (looksLikeStandardGeminiKey(t) || (t.length >= 24 && t.none { it.isWhitespace() } && t.all { it.isLetterOrDigit() || it == '_' || it == '-' })) {
                valid.add(t)
            } else {
                invalidCount++
            }
        }
        return valid.toList() to invalidCount
    }

    fun importBulkKeys(ctx: Context, rawText: String): BulkImportResult {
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
                val slot = GeminiKeySlot(
                    id = UUID.randomUUID().toString(),
                    label = "Key #${slots.size + 1}",
                    apiKey = k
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
        // If user manually switches to a slot, clear stale error/cooldown if expired
        val s = slots[idx]
        if (s.status == KeyHealthStatus.COOLDOWN && s.cooldownUntilMs <= System.currentTimeMillis()) {
            slots[idx] = s.copy(status = KeyHealthStatus.READY, cooldownUntilMs = 0L)
        }
        saveSlotsLocked(ctx, slots, slotId)
        true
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
                // Promote working slot as active if previous active was cooling/invalid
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
                // Auto-advance active pointer to the next ready slot!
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
     * Returns ordered healthy candidate slots to try for an auto-routed Gemini request:
     * 1. Current active ready user slot
     * 2. Remaining ready user slots in round-robin order starting after active slot
     * 3. Built-in env key slot (if present and distinct from user keys)
     */
    fun orderedCandidateSlots(ctx: Context, nowMs: Long = System.currentTimeMillis()): List<GeminiKeySlot> {
        val slots = getKeySlots(ctx)
        val result = ArrayList<GeminiKeySlot>(slots.size + 1)
        val seenKeys = HashSet<String>()

        if (slots.isNotEmpty()) {
            val activeId = getActiveSlotId(ctx)
            val startIdx = slots.indexOfFirst { it.id == activeId }.takeIf { it >= 0 } ?: 0
            for (offset in slots.indices) {
                val s = slots[(startIdx + offset) % slots.size]
                if (s.isReady(nowMs) && seenKeys.add(s.apiKey)) {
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
                    isBuiltInEnv = true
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

    private fun selectBestUserSlot(
        slots: List<GeminiKeySlot>,
        activeId: String?,
        nowMs: Long
    ): GeminiKeySlot? {
        if (slots.isEmpty()) return null
        val active = slots.firstOrNull { it.id == activeId }
        if (active != null && active.isReady(nowMs)) return active
        return slots.firstOrNull { it.isReady(nowMs) } ?: active ?: slots.first()
    }

    private fun selectNextReadySlotAfter(
        slots: List<GeminiKeySlot>,
        excludedId: String,
        nowMs: Long
    ): GeminiKeySlot? {
        val idx = slots.indexOfFirst { it.id == excludedId }.takeIf { it >= 0 } ?: 0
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
                cachedModel = legacyModel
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
                    createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis())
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
