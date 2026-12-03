package com.banglakeys.app

import android.content.Context
import android.content.SharedPreferences
import com.banglakeys.app.robot.EmoForm
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class KeySpacingMode(
    val id: String,
    val gapScale: Float,
    val titleEn: String,
    val titleBn: String,
) {
    COMPACT("compact", 0.72f, "Compact", "ঘন"),
    BALANCED("balanced", 1.0f, "Balanced", "সুষম"),
    SPACIOUS("spacious", 1.38f, "Spacious", "প্রশস্ত");

    fun label(isBn: Boolean): String = if (isBn) titleBn else titleEn

    companion object {
        fun fromId(id: String?): KeySpacingMode =
            entries.firstOrNull { it.id == id } ?: BALANCED
    }
}

data class KeyboardSizingPrefs(
    val heightPct: Int = 100,
    val keyIconScalePct: Int = 100,
    val keyLabelScalePct: Int = 100,
    val emoScalePct: Int = 100,
    val spacingMode: KeySpacingMode = KeySpacingMode.BALANCED,
)

data class AppAppearanceState(
    val syncAppColorWithEmo: Boolean = true,
    val syncAppIconWithEmo: Boolean = true,
    val manualIconKey: String? = null,
    val tourCompleted: Boolean = false,
    val activeThemeId: String = Themes.AUTO_ID,
    val activeEmoForm: EmoForm = EmoForm.PURPLE_BODY,
    val sizing: KeyboardSizingPrefs = KeyboardSizingPrefs(),
    val revision: Long = 0L,
)

/**
 * Main App UI Appearance, Keyboard/Icon Sizing & Guided Tour state store.
 * Stored inside shared "bk" SharedPreferences so IME service & app UI read identical values.
 */
object AppAppearancePrefs {
    private const val PREFS = "bk"

    private const val K_SYNC_APP_COLOR = "app_sync_color_with_emo"
    private const val K_SYNC_APP_ICON = "app_sync_icon_with_emo"
    private const val K_MANUAL_ICON_KEY = "app_manual_icon_key"
    private const val K_TOUR_COMPLETED = "app_emo_tour_completed"

    private const val K_HEIGHT = "height"
    private const val K_KEY_ICON_SCALE = "key_icon_scale"
    private const val K_KEY_LABEL_SCALE = "key_label_scale"
    private const val K_EMO_SCALE = "emo_backdrop_scale"
    private const val K_SPACING_MODE = "key_spacing_mode"

    const val MIN_HEIGHT = 85
    const val MAX_HEIGHT = 125
    const val MIN_SCALE = 85
    const val MAX_SCALE = 125
    const val MIN_EMO_SCALE = 75
    const val MAX_EMO_SCALE = 120

    private val _state = MutableStateFlow(AppAppearanceState())
    val state: StateFlow<AppAppearanceState> = _state.asStateFlow()

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun refresh(ctx: Context): AppAppearanceState {
        val sp = prefs(ctx)
        val resolved = ThemeStore.resolve(ctx)
        val activeForm = Themes.emoFormForTheme(resolved.id) ?: AssistantPrefs.emoForm(ctx)
        val next = AppAppearanceState(
            syncAppColorWithEmo = sp.getBoolean(K_SYNC_APP_COLOR, true),
            syncAppIconWithEmo = sp.getBoolean(K_SYNC_APP_ICON, true),
            manualIconKey = sp.getString(K_MANUAL_ICON_KEY, null)?.takeIf { it.isNotBlank() },
            tourCompleted = sp.getBoolean(K_TOUR_COMPLETED, false),
            activeThemeId = resolved.id,
            activeEmoForm = activeForm,
            sizing = readSizing(sp),
            revision = _state.value.revision + 1L,
        )
        _state.value = next
        return next
    }

    private fun readSizing(sp: SharedPreferences): KeyboardSizingPrefs =
        KeyboardSizingPrefs(
            heightPct = sp.getInt(K_HEIGHT, 100).coerceIn(MIN_HEIGHT, MAX_HEIGHT),
            keyIconScalePct = sp.getInt(K_KEY_ICON_SCALE, 100).coerceIn(MIN_SCALE, MAX_SCALE),
            keyLabelScalePct = sp.getInt(K_KEY_LABEL_SCALE, 100).coerceIn(MIN_SCALE, MAX_SCALE),
            emoScalePct = sp.getInt(K_EMO_SCALE, 100).coerceIn(MIN_EMO_SCALE, MAX_EMO_SCALE),
            spacingMode = KeySpacingMode.fromId(sp.getString(K_SPACING_MODE, KeySpacingMode.BALANCED.id)),
        )

    fun sizing(ctx: Context): KeyboardSizingPrefs = readSizing(prefs(ctx))

    fun setHeightPct(ctx: Context, v: Int) {
        prefs(ctx).edit().putInt(K_HEIGHT, v.coerceIn(MIN_HEIGHT, MAX_HEIGHT)).apply()
        refresh(ctx)
    }

    fun setKeyIconScalePct(ctx: Context, v: Int) {
        prefs(ctx).edit().putInt(K_KEY_ICON_SCALE, v.coerceIn(MIN_SCALE, MAX_SCALE)).apply()
        refresh(ctx)
    }

    fun setKeyLabelScalePct(ctx: Context, v: Int) {
        prefs(ctx).edit().putInt(K_KEY_LABEL_SCALE, v.coerceIn(MIN_SCALE, MAX_SCALE)).apply()
        refresh(ctx)
    }

    fun setEmoScalePct(ctx: Context, v: Int) {
        prefs(ctx).edit().putInt(K_EMO_SCALE, v.coerceIn(MIN_EMO_SCALE, MAX_EMO_SCALE)).apply()
        refresh(ctx)
    }

    fun setKeySpacingMode(ctx: Context, mode: KeySpacingMode) {
        prefs(ctx).edit().putString(K_SPACING_MODE, mode.id).apply()
        refresh(ctx)
    }

    fun applySizePreset(ctx: Context, height: Int, iconScale: Int, labelScale: Int, emoScale: Int, spacing: KeySpacingMode) {
        prefs(ctx).edit()
            .putInt(K_HEIGHT, height.coerceIn(MIN_HEIGHT, MAX_HEIGHT))
            .putInt(K_KEY_ICON_SCALE, iconScale.coerceIn(MIN_SCALE, MAX_SCALE))
            .putInt(K_KEY_LABEL_SCALE, labelScale.coerceIn(MIN_SCALE, MAX_SCALE))
            .putInt(K_EMO_SCALE, emoScale.coerceIn(MIN_EMO_SCALE, MAX_EMO_SCALE))
            .putString(K_SPACING_MODE, spacing.id)
            .apply()
        refresh(ctx)
    }

    fun syncAppColorWithEmo(ctx: Context): Boolean =
        prefs(ctx).getBoolean(K_SYNC_APP_COLOR, true)

    fun setSyncAppColorWithEmo(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(K_SYNC_APP_COLOR, enabled).apply()
        refresh(ctx)
    }

    fun syncAppIconWithEmo(ctx: Context): Boolean =
        prefs(ctx).getBoolean(K_SYNC_APP_ICON, true)

    fun setSyncAppIconWithEmo(ctx: Context, enabled: Boolean, applyIconNow: Boolean = true) {
        prefs(ctx).edit().putBoolean(K_SYNC_APP_ICON, enabled).apply()
        val updated = refresh(ctx)
        if (applyIconNow) {
            LauncherIconController.syncActiveIcon(ctx, updated, deferIfForeground = true)
        }
    }

    fun manualIconKey(ctx: Context): String? =
        prefs(ctx).getString(K_MANUAL_ICON_KEY, null)?.takeIf { it.isNotBlank() }

    fun setManualIconKey(ctx: Context, iconKey: String?, applyIconNow: Boolean = true) {
        val editor = prefs(ctx).edit()
        if (iconKey.isNullOrBlank()) {
            editor.remove(K_MANUAL_ICON_KEY)
        } else {
            editor.putString(K_MANUAL_ICON_KEY, iconKey)
        }
        editor.apply()
        val updated = refresh(ctx)
        if (applyIconNow) {
            LauncherIconController.syncActiveIcon(ctx, updated, deferIfForeground = true)
        }
    }

    fun isTourCompleted(ctx: Context): Boolean =
        prefs(ctx).getBoolean(K_TOUR_COMPLETED, false)

    fun setTourCompleted(ctx: Context, completed: Boolean) {
        prefs(ctx).edit().putBoolean(K_TOUR_COMPLETED, completed).apply()
        refresh(ctx)
    }

    /** Called whenever active keyboard theme or EMO companion form changes. */
    fun onThemeOrEmoChanged(ctx: Context, applyLauncherIcon: Boolean = true): AppAppearanceState {
        val updated = refresh(ctx)
        if (applyLauncherIcon && updated.syncAppIconWithEmo) {
            LauncherIconController.syncActiveIcon(ctx, updated, deferIfForeground = true)
        }
        return updated
    }
}
