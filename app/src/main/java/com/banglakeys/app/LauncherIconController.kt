package com.banglakeys.app

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.annotation.DrawableRes
import com.banglakeys.app.robot.EmoForm
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages home-screen app launcher icon aliases so the user's home-screen icon
 * reflects the active EMO companion's cute face (or restores the default EMO Keys icon).
 *
 * IMPORTANT: Calling PackageManager.setComponentEnabledSetting() on a LAUNCHER activity-alias
 * while an Activity is in foreground causes Android OS to close/exit the active task even with
 * DONT_KILL_APP. Therefore, icon switches made inside the app are queued and automatically
 * applied once the user leaves/exits the app.
 */
object LauncherIconController {

    enum class IconVariant(
        val key: String,
        val aliasClassName: String,
        val form: EmoForm?,
        val titleEn: String,
        val titleBn: String,
        @DrawableRes val previewForegroundRes: Int,
        val previewBgHex: Int,
    ) {
        DEFAULT(
            key = "default",
            aliasClassName = "com.example.LauncherDefault",
            form = null,
            titleEn = "Classic EMO Keys",
            titleBn = "ক্লাসিক EMO Keys",
            previewForegroundRes = R.drawable.emo_keys_icon,
            previewBgHex = 0xFF090C11.toInt(),
        ),
        PURPLE(
            key = EmoForm.PURPLE_BODY.name,
            aliasClassName = "com.example.LauncherPurple",
            form = EmoForm.PURPLE_BODY,
            titleEn = "Purple EMO",
            titleBn = "পার্পল ইমো",
            previewForegroundRes = R.drawable.ic_launcher_emo_purple_fg,
            previewBgHex = 0xFFD9C6FF.toInt(),
        ),
        BLUE(
            key = EmoForm.BLUE_BODY.name,
            aliasClassName = "com.example.LauncherBlue",
            form = EmoForm.BLUE_BODY,
            titleEn = "Blue EMO",
            titleBn = "ব্লু ইমো",
            previewForegroundRes = R.drawable.ic_launcher_emo_blue_fg,
            previewBgHex = 0xFF0E233A.toInt(),
        ),
        OLD_ROBO(
            key = EmoForm.OLD_FACE.name,
            aliasClassName = "com.example.LauncherOldRobo",
            form = EmoForm.OLD_FACE,
            titleEn = "Old Robo EMO",
            titleBn = "ওল্ড রোবো ইমো",
            previewForegroundRes = R.drawable.ic_launcher_emo_robo_fg,
            previewBgHex = 0xFF091B2C.toInt(),
        ),
        SLIME(
            key = EmoForm.SLIME_V4.name,
            aliasClassName = "com.example.LauncherSlime",
            form = EmoForm.SLIME_V4,
            titleEn = "EMO Slime V4",
            titleBn = "ইমো স্লাইম V4",
            previewForegroundRes = R.drawable.ic_launcher_emo_slime_fg,
            previewBgHex = 0xFF1A3147.toInt(),
        ),
        NUMI(
            key = EmoForm.NUMI_ORB.name,
            aliasClassName = "com.example.LauncherNumi",
            form = EmoForm.NUMI_ORB,
            titleEn = "Numi Star",
            titleBn = "নুমি স্টার",
            previewForegroundRes = R.drawable.ic_launcher_emo_numi_fg,
            previewBgHex = 0xFF5633C7.toInt(),
        ),
        EVE(
            key = EmoForm.EVE_PEARL.name,
            aliasClassName = "com.example.LauncherEve",
            form = EmoForm.EVE_PEARL,
            titleEn = "Eve Pearl",
            titleBn = "ইভ পার্ল",
            previewForegroundRes = R.drawable.ic_launcher_emo_eve_fg,
            previewBgHex = 0xFF162A38.toInt(),
        ),
        ZUKI(
            key = EmoForm.ZUKI_FOX.name,
            aliasClassName = "com.example.LauncherZuki",
            form = EmoForm.ZUKI_FOX,
            titleEn = "Zuki Fox",
            titleBn = "জুকি ফক্স",
            previewForegroundRes = R.drawable.ic_launcher_emo_zuki_fg,
            previewBgHex = 0xFF471E0E.toInt(),
        ),
        GHOSTIE(
            key = EmoForm.GHOSTIE_PUFF.name,
            aliasClassName = "com.example.LauncherGhostie",
            form = EmoForm.GHOSTIE_PUFF,
            titleEn = "Ghostie Puff",
            titleBn = "ঘোস্টি পাফ",
            previewForegroundRes = R.drawable.ic_launcher_emo_ghostie_fg,
            previewBgHex = 0xFFEAE1FF.toInt(),
        ),
        CLOUDIE(
            key = EmoForm.CLOUDIE_SKY.name,
            aliasClassName = "com.example.LauncherCloudie",
            form = EmoForm.CLOUDIE_SKY,
            titleEn = "Cloudie Sky",
            titleBn = "ক্লাউডি স্কাই",
            previewForegroundRes = R.drawable.ic_launcher_emo_cloudie_fg,
            previewBgHex = 0xFFCBE9FF.toInt(),
        );

        fun label(isBn: Boolean): String = if (isBn) titleBn else titleEn

        companion object {
            fun forForm(form: EmoForm): IconVariant =
                entries.firstOrNull { it.form == form } ?: DEFAULT

            fun forKey(key: String?): IconVariant =
                entries.firstOrNull { it.key == key } ?: DEFAULT
        }
    }

    private const val PREFS_ICON = "bk_icon_sync"
    private const val K_PENDING_VARIANT = "pending_variant_key"
    private const val BACKGROUND_APPLY_DELAY_MS = 850L
    private const val EXIT_APPLY_DELAY_MS = 220L
    private const val PICKER_SUPPRESS_WINDOW_MS = 120_000L

    private val mainHandler: Handler? by lazy {
        try {
            Looper.getMainLooper()?.let { Handler(it) }
        } catch (_: Throwable) {
            null
        }
    }
    private val lock = Any()

    @Volatile
    private var foregroundActivityCount = 0

    @Volatile
    private var externalPickerUntilMs = 0L

    private var deferredApplyRunnable: Runnable? = null

    private val _pendingVariantKey = MutableStateFlow<String?>(null)
    val pendingVariantKey: StateFlow<String?> = _pendingVariantKey.asStateFlow()

    fun resolveDesiredVariant(state: AppAppearanceState): IconVariant {
        if (state.syncAppIconWithEmo) {
            return if (Themes.isEmoThemeId(state.activeThemeId)) {
                IconVariant.forForm(state.activeEmoForm)
            } else {
                IconVariant.DEFAULT
            }
        }
        return IconVariant.forKey(state.manualIconKey)
    }

    fun isForegroundActive(): Boolean = foregroundActivityCount > 0

    fun isExternalPickerActive(): Boolean = System.currentTimeMillis() < externalPickerUntilMs

    fun markExternalPickerStarted() {
        externalPickerUntilMs = System.currentTimeMillis() + PICKER_SUPPRESS_WINDOW_MS
        cancelDeferredApply()
    }

    fun markExternalPickerFinished() {
        externalPickerUntilMs = 0L
    }

    fun onActivityStarted() {
        synchronized(lock) {
            foregroundActivityCount = (foregroundActivityCount + 1).coerceAtLeast(1)
            externalPickerUntilMs = 0L
            cancelDeferredApplyLocked()
        }
    }

    fun onActivityStopped(ctx: Context, isChangingConfigurations: Boolean, isFinishing: Boolean) {
        val shouldSchedule: Boolean
        synchronized(lock) {
            foregroundActivityCount = (foregroundActivityCount - 1).coerceAtLeast(0)
            shouldSchedule = !isChangingConfigurations && foregroundActivityCount == 0
        }
        if (shouldSchedule && !isExternalPickerActive()) {
            scheduleDeferredApply(
                ctx.applicationContext,
                delayMs = if (isFinishing) EXIT_APPLY_DELAY_MS else BACKGROUND_APPLY_DELAY_MS,
            )
        }
    }

    fun onActivityDestroyedFinishing(ctx: Context) {
        val noForeground = synchronized(lock) { foregroundActivityCount == 0 }
        if (noForeground && !isExternalPickerActive()) {
            scheduleDeferredApply(ctx.applicationContext, delayMs = EXIT_APPLY_DELAY_MS)
        }
    }

    fun onUiHidden(ctx: Context) {
        val noForeground = synchronized(lock) { foregroundActivityCount == 0 }
        if (noForeground && !isExternalPickerActive()) {
            scheduleDeferredApply(ctx.applicationContext, delayMs = BACKGROUND_APPLY_DELAY_MS)
        }
    }

    fun resetLifecycleForTest() {
        synchronized(lock) {
            foregroundActivityCount = 0
            externalPickerUntilMs = 0L
            cancelDeferredApplyLocked()
        }
        _pendingVariantKey.value = null
    }

    /**
     * Requests syncing the home-screen launcher icon to match [state].
     *
     * By default (`deferIfForeground = true`), if any app Activity is currently open in the
     * foreground (or an external photo picker is open), this queues the update cleanly so the OS
     * never exits/kills the active screen. The queued icon is applied automatically as soon as
     * the user leaves or exits the app.
     */
    fun syncActiveIcon(
        ctx: Context,
        state: AppAppearanceState = AppAppearancePrefs.refresh(ctx),
        deferIfForeground: Boolean = true,
    ): IconVariant {
        val appCtx = ctx.applicationContext
        val target = resolveDesiredVariant(state)

        if (isVariantCurrentlyEnabled(appCtx, target)) {
            clearPendingVariant(appCtx)
            return target
        }

        if (deferIfForeground && (isForegroundActive() || isExternalPickerActive())) {
            savePendingVariant(appCtx, target)
            return target
        }

        clearPendingVariant(appCtx)
        applyAliasComponent(appCtx, target)
        return target
    }

    /**
     * Checks whether [desired] is queued to update when the user leaves the app.
     */
    fun hasPendingUpdate(ctx: Context, desired: IconVariant? = null): Boolean {
        val appCtx = ctx.applicationContext
        val pendingKey = readPendingVariantKey(appCtx)
        val target = desired ?: IconVariant.forKey(pendingKey)
        if (pendingKey != null) return true
        return !isVariantCurrentlyEnabled(appCtx, target)
    }

    /**
     * Applies any queued launcher icon change once the app is safely in the background.
     * Returns true if a component change was actually performed.
     */
    fun applyPendingIconUpdate(ctx: Context): Boolean {
        val appCtx = ctx.applicationContext
        if (isForegroundActive() || isExternalPickerActive()) return false

        val pendingKey = readPendingVariantKey(appCtx)
        val appearance = AppAppearancePrefs.refresh(appCtx)
        val target = resolveDesiredVariant(appearance)

        if (pendingKey == null && isVariantCurrentlyEnabled(appCtx, target)) {
            return false
        }

        clearPendingVariant(appCtx)
        if (isVariantCurrentlyEnabled(appCtx, target)) {
            return false
        }
        return applyAliasComponent(appCtx, target)
    }

    internal fun isVariantCurrentlyEnabled(ctx: Context, target: IconVariant): Boolean {
        val pm = ctx.packageManager ?: return target == IconVariant.DEFAULT
        val pkg = ctx.packageName
        return try {
            val targetState = pm.getComponentEnabledSetting(ComponentName(pkg, target.aliasClassName))
            if (target == IconVariant.DEFAULT) {
                val othersEnabled = IconVariant.entries.any { variant ->
                    variant != IconVariant.DEFAULT &&
                        pm.getComponentEnabledSetting(ComponentName(pkg, variant.aliasClassName)) ==
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                }
                val defaultDisabled = targetState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                !defaultDisabled && !othersEnabled
            } else {
                targetState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }
        } catch (_: Throwable) {
            true
        }
    }

    private fun scheduleDeferredApply(appCtx: Context, delayMs: Long) {
        synchronized(lock) {
            cancelDeferredApplyLocked()
            if (readPendingVariantKey(appCtx) == null) return
            val task = Runnable {
                synchronized(lock) { deferredApplyRunnable = null }
                applyPendingIconUpdate(appCtx)
            }
            deferredApplyRunnable = task
            mainHandler?.postDelayed(task, delayMs)
        }
    }

    private fun cancelDeferredApply() {
        synchronized(lock) {
            cancelDeferredApplyLocked()
        }
    }

    private fun cancelDeferredApplyLocked() {
        deferredApplyRunnable?.let { mainHandler?.removeCallbacks(it) }
        deferredApplyRunnable = null
    }

    private fun savePendingVariant(ctx: Context, variant: IconVariant) {
        ctx.getSharedPreferences(PREFS_ICON, Context.MODE_PRIVATE)
            .edit()
            .putString(K_PENDING_VARIANT, variant.key)
            .apply()
        _pendingVariantKey.value = variant.key
    }

    private fun clearPendingVariant(ctx: Context) {
        ctx.getSharedPreferences(PREFS_ICON, Context.MODE_PRIVATE)
            .edit()
            .remove(K_PENDING_VARIANT)
            .apply()
        _pendingVariantKey.value = null
    }

    private fun readPendingVariantKey(ctx: Context): String? =
        ctx.getSharedPreferences(PREFS_ICON, Context.MODE_PRIVATE)
            .getString(K_PENDING_VARIANT, null)
            ?.takeIf { it.isNotBlank() }

    private fun applyAliasComponent(ctx: Context, target: IconVariant): Boolean {
        val pm = ctx.packageManager ?: return false
        val pkg = ctx.packageName
        return try {
            var changed = false
            val targetCn = ComponentName(pkg, target.aliasClassName)
            val currentTargetState = pm.getComponentEnabledSetting(targetCn)
            val needsEnable = if (target == IconVariant.DEFAULT) {
                currentTargetState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            } else {
                currentTargetState != PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }
            if (needsEnable) {
                pm.setComponentEnabledSetting(
                    targetCn,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
                changed = true
            }
            for (variant in IconVariant.entries) {
                if (variant == target) continue
                val cn = ComponentName(pkg, variant.aliasClassName)
                val existing = pm.getComponentEnabledSetting(cn)
                val shouldBeDisabled =
                    if (variant == IconVariant.DEFAULT) existing != PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    else existing == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                if (shouldBeDisabled) {
                    pm.setComponentEnabledSetting(
                        cn,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                    changed = true
                }
            }
            changed
        } catch (_: Throwable) {
            false
        }
    }
}
