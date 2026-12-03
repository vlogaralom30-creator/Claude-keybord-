package com.banglakeys.app

import android.content.Context
import com.example.BuildConfig

/**
 * Gemini API key ও free-tier model configuration (runtime + AI Studio Secrets / BuildConfig fallback).
 *
 * Google AI Studio-র free-tier key সাধারণত "AIza..." দিয়ে শুরু হয়।
 * পূর্বে অকার্যকর hardcoded মডেল নাম থাকার কারণে free-tier key কাজ করতো না;
 * এখন verified free-tier model cascade (`gemini-2.5-flash` -> `gemini-2.5-flash-lite` -> `gemini-2.0-flash`)
 * এবং key-এর নিজের `/v1beta/models` লিস্ট থেকে স্বয়ংক্রিয় model discovery ব্যবহার করা হয়।
 */
object GeminiConfig {
    private const val KEY = "gemini_api_key"
    private const val KEY_CACHED_MODEL = "gemini_cached_model"
    private const val KEY_CACHED_KEY_FP = "gemini_cached_key_fp"
    private const val ENV_PLACEHOLDER = "MY_GEMINI_API_KEY"

    const val DEFAULT_MODEL = "gemini-2.5-flash"
    const val MODEL = DEFAULT_MODEL

    val FALLBACK_MODELS: List<String> = listOf(
        "gemini-2.5-flash",
        "gemini-2.5-flash-lite",
        "gemini-2.0-flash"
    )

    enum class KeySource {
        USER_SETTINGS,
        BUILD_CONFIG,
        NONE
    }

    fun getUserKey(ctx: Context): String =
        ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "")
            ?.trim()
            ?: ""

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
        getUserKey(ctx).isNotBlank() -> KeySource.USER_SETTINGS
        getEnvKey().isNotBlank() -> KeySource.BUILD_CONFIG
        else -> KeySource.NONE
    }

    fun setKey(ctx: Context, key: String) {
        val clean = key.trim()
        ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .edit().apply {
                if (clean.isEmpty()) remove(KEY) else putString(KEY, clean)
                remove(KEY_CACHED_MODEL)
                remove(KEY_CACHED_KEY_FP)
            }.apply()
    }

    fun hasKey(ctx: Context): Boolean = getKey(ctx).isNotBlank()

    fun getCachedWorkingModel(ctx: Context, key: String): String? {
        val prefs = ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
        val fp = keyFingerprint(key)
        if (prefs.getString(KEY_CACHED_KEY_FP, null) != fp) return null
        return prefs.getString(KEY_CACHED_MODEL, null)?.takeIf { it.isNotBlank() }
    }

    fun setCachedWorkingModel(ctx: Context, key: String, model: String) {
        val cleanModel = model.removePrefix("models/").trim()
        if (cleanModel.isEmpty() || key.isBlank()) return
        ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CACHED_KEY_FP, keyFingerprint(key))
            .putString(KEY_CACHED_MODEL, cleanModel)
            .apply()
    }

    fun clearCachedModel(ctx: Context) {
        ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_CACHED_MODEL)
            .remove(KEY_CACHED_KEY_FP)
            .apply()
    }

    /** Google AI Studio Gemini API key সাধারণত "AIza" দিয়ে শুরু হয়। */
    fun looksLikeStandardGeminiKey(key: String): Boolean =
        key.trim().startsWith("AIza") && key.trim().length >= 20

    private fun keyFingerprint(key: String): String =
        "${key.length}:${key.take(6)}:${key.takeLast(4)}"
}
