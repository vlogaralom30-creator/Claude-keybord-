package com.banglakeys.app

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import com.banglakeys.app.robot.EmoForm
import com.example.R

/**
 * Manages home-screen app launcher icon aliases so the user's home-screen icon
 * reflects the active EMO companion's cute face (or restores the default EMO Keys icon).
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

    fun syncActiveIcon(ctx: Context, state: AppAppearanceState = AppAppearancePrefs.refresh(ctx)): IconVariant {
        val target = resolveDesiredVariant(state)
        applyAliasComponent(ctx.applicationContext, target)
        return target
    }

    private fun applyAliasComponent(ctx: Context, target: IconVariant) {
        val pm = ctx.packageManager ?: return
        val pkg = ctx.packageName
        try {
            val targetCn = ComponentName(pkg, target.aliasClassName)
            val currentTargetState = pm.getComponentEnabledSetting(targetCn)
            if (currentTargetState != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                pm.setComponentEnabledSetting(
                    targetCn,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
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
                }
            }
        } catch (_: Throwable) {
            // Safe no-op in environments or unit tests without full launcher activity alias registration
        }
    }
}
