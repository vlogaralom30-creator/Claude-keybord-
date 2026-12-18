package com.emokeys.app

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.File
import kotlin.math.max

/**
 * Keyboard theme system।
 *
 * নতুন theme যোগ করতে: নিচে [Themes.all]-এর list-এ একটা নতুন KeyboardTheme(...) লাইন যোগ করলেই হবে।
 * আর কোনো file বদলাতে হবে না — picker আর keyboard নিজে থেকে নতুন theme দেখাবে।
 */
enum class KeyStyle {
    /** সাধারণ rounded key (optional border/shadow) */
    FLAT,
    /** Retro pixel/arcade — মোটা outline + bevel */
    PIXEL,
    /** Block style — উপরে ঘাসের স্তর, নিচে মাটি (procedural, কোনো image লাগে না) */
    BLOCK,
    /** Neon outline glow */
    NEON,
    /** Semi-transparent glass key */
    GLASS,
    /** 3D extruded keycap with bottom bevel and shadow depth */
    THREED,
    /** Ultra-clear transparent keycap with crisp rim */
    TRANSPARENT,
    /** Key-র ভেতরে উপর→নিচ gradient */
    GRADIENT,
    /** প্রতিটা key-তে ছোট ছবির tile (keyTiles) */
    TILE,
}

enum class LiveKeyPreset(
    val id: String,
    val labelEn: String,
    val labelBn: String,
    val keyStyle: KeyStyle,
    val defaultAlpha: Int,
    val defaultDim: Int,
    val defaultBorderDp: Float,
    val defaultShadowDp: Float,
    val defaultRadiusDp: Float,
) {
    GLASS("glass", "Glass", "গ্লাস", KeyStyle.GLASS, 42, 22, 1.0f, 1.2f, 8f),
    THREED("3d", "3D", "৩ডি", KeyStyle.THREED, 74, 26, 0.8f, 3.8f, 8f),
    NEON("neon", "Neon", "নিওন", KeyStyle.NEON, 48, 32, 1.7f, 0f, 8f),
    TRANSPARENT("transparent", "Clear", "স্বচ্ছ", KeyStyle.TRANSPARENT, 18, 18, 1.2f, 0f, 9f);

    fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn

    companion object {
        fun fromId(raw: String?): LiveKeyPreset {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return when (clean) {
                "3d", "threed", "bevel" -> THREED
                "neon", "glow" -> NEON
                "transparent", "clear", "ultra_clear" -> TRANSPARENT
                else -> entries.firstOrNull { it.id == clean } ?: GLASS
            }
        }
    }
}

data class LiveKeyStyleConfig(
    val activeWallpaperId: String = "",
    val activeWallpaperTitle: String = "",
    val preset: LiveKeyPreset = LiveKeyPreset.GLASS,
    val keyAlphaPct: Int = 42,
    val bgDimPct: Int = 24,
    val borderDp: Float = 1.0f,
    val shadowDp: Float = 1.2f,
    val radiusDp: Float = 8f,
    val keyTintColor: Int = 0xFF141724.toInt(),
    val accentColor: Int = 0xFF8C62FF.toInt(),
    val borderColor: Int = 0xFF8C62FF.toInt(),
    val textColor: Int = 0xFFF5F7FF.toInt(),
    val autoMatched: Boolean = true,
)

internal fun mixColor(a: Int, b: Int, t: Float): Int {
    val tt = t.coerceIn(0f, 1f)
    fun ch(shift: Int): Int {
        val x = (a shr shift) and 0xFF
        val y = (b shr shift) and 0xFF
        return (x + (y - x) * tt).toInt().coerceIn(0, 255)
    }
    return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

internal fun withAlpha(color: Int, alpha: Int): Int =
    (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

private fun c(v: Long): Int = v.toInt()

class KeyboardTheme(
    val id: String,
    val name: String,
    val emoji: String,
    val style: KeyStyle,
    val dark: Boolean,
    val bg: Int,
    val key: Int,
    val fn: Int,
    val shadow: Int,
    val text: Int,
    val hint: Int,
    val press: Int,
    val accent: Int,
    val popup: Int = key,
    val onAccent: Int = c(0xFFFFFFFF),
    // optional: background gradient (দুটোই 0 না হলে চালু)
    val bgTop: Int = 0,
    val bgBottom: Int = 0,
    // GRADIENT style: key gradient | BLOCK style: keyTop = ঘাসের রঙ
    val keyTop: Int = 0,
    val keyBottom: Int = 0,
    val border: Int = 0,
    val borderDp: Float = 0f,
    val radiusDp: Float = 6f,
    val shadowDp: Float = 1.3f,
    val monoFont: Boolean = false,
    val usesImage: Boolean = false,
    val usesLiveVideo: Boolean = false,
    // built-in ছবি (ThemeAssets-এর নাম) — background আর key tile
    val bgAsset: String? = null,
    val bgDimPct: Int = 0,
    val keyTiles: List<String> = emptyList(),
    val tileScrim: Int = 0,
    // suggestion strip (না দিলে auto হিসাব হবে)
    val pill: Int = key,
    val pillStroke: Int = mixColor(key, text, 0.18f),
    val badgeBg: Int = mixColor(bg, accent, 0.25f),
    val badgeStroke: Int = accent,
    val badgeText: Int = mixColor(accent, text, 0.40f),
    val actionBg: Int = fn,
    // optional: key press effect (null হলে style দেখে auto — KeyEffects.kindFor)
    val effect: KeyEffects.Kind? = null,
    val boldLabels: Boolean = false,
)

object Themes {
    const val AUTO_ID = "auto"
    const val EMO_PURPLE_ID = "emo_purple"
    const val EMO_BLUE_ID = "emo_blue"
    const val EMO_ROBO_ID = "emo_robo"
    const val EMO_SLIME_ID = "emo_slime"
    const val EMO_NUMI_ID = "emo_numi"
    const val EMO_EVE_ID = "emo_eve"
    const val EMO_ZUKI_ID = "emo_zuki"
    const val EMO_GHOSTIE_ID = "emo_ghostie"
    const val EMO_CLOUDIE_ID = "emo_cloudie"
    const val LEGACY_EMO_ID = "emo_robot"
    const val EMO_ID = EMO_BLUE_ID
    const val CUSTOM_ID = "custom_image"
    const val LIVE_VIDEO_ID = "live_video"
    const val BANGLADESH_16DEC_ID = "bangladesh_16dec"
    const val BD_21FEB_ID = "bd_21feb_ekushey"
    const val BD_26MAR_ID = "bd_26mar_freedom"
    const val BD_BOISHAKH_ID = "bd_pohela_boishakh"
    const val BD_EID_ID = "bd_eid_mubarak"
    const val BD_PUJA_ID = "bd_sharodiyo_puja"
    const val BD_NOBANNO_ID = "bd_nobanno_autumn"
    const val NOVA_2027_ID = "nova_2027_chrono"
    const val WINTER_FROST_ID = "winter_frost_roleplay"
    const val AI_ID_PREFIX = "ai_"

    val EMO_IDS: Set<String> = setOf(
        EMO_PURPLE_ID,
        EMO_BLUE_ID,
        EMO_ROBO_ID,
        EMO_SLIME_ID,
        EMO_NUMI_ID,
        EMO_EVE_ID,
        EMO_ZUKI_ID,
        EMO_GHOSTIE_ID,
        EMO_CLOUDIE_ID,
        LEGACY_EMO_ID,
    )

    val BD_FESTIVAL_IDS: Set<String> = setOf(
        BANGLADESH_16DEC_ID,
        BD_21FEB_ID,
        BD_26MAR_ID,
        BD_BOISHAKH_ID,
        BD_EID_ID,
        BD_PUJA_ID,
        BD_NOBANNO_ID,
    )

    fun isEmoThemeId(id: String?): Boolean = id in EMO_IDS

    fun isBangladeshVictoryThemeId(id: String?): Boolean = id == BANGLADESH_16DEC_ID

    fun isBangladeshFestivalThemeId(id: String?): Boolean = id in BD_FESTIVAL_IDS

    fun isNova2027ThemeId(id: String?): Boolean = id == NOVA_2027_ID

    fun isWinterFrostThemeId(id: String?): Boolean = id == WINTER_FROST_ID

    fun isAiThemeId(id: String?): Boolean = id?.startsWith(AI_ID_PREFIX) == true

    fun emoFormForTheme(id: String?): com.emokeys.app.robot.EmoForm? = when (id) {
        EMO_PURPLE_ID -> com.emokeys.app.robot.EmoForm.PURPLE_BODY
        EMO_BLUE_ID, LEGACY_EMO_ID -> com.emokeys.app.robot.EmoForm.BLUE_BODY
        EMO_ROBO_ID -> com.emokeys.app.robot.EmoForm.OLD_FACE
        EMO_SLIME_ID -> com.emokeys.app.robot.EmoForm.SLIME_V4
        EMO_NUMI_ID -> com.emokeys.app.robot.EmoForm.NUMI_ORB
        EMO_EVE_ID -> com.emokeys.app.robot.EmoForm.EVE_PEARL
        EMO_ZUKI_ID -> com.emokeys.app.robot.EmoForm.ZUKI_FOX
        EMO_GHOSTIE_ID -> com.emokeys.app.robot.EmoForm.GHOSTIE_PUFF
        EMO_CLOUDIE_ID -> com.emokeys.app.robot.EmoForm.CLOUDIE_SKY
        else -> null
    }

    fun themeIdForEmoForm(form: com.emokeys.app.robot.EmoForm): String = form.themeId

    val lightDefault = KeyboardTheme(
        id = "auto_light", name = "System", emoji = "🌗", style = KeyStyle.FLAT, dark = false,
        bg = c(0xFFE6E9EC), key = c(0xFFFFFFFF), fn = c(0xFFC9D0D6), shadow = c(0xFFA9B1B8),
        text = c(0xFF1F2328), hint = c(0xFF7A838B), press = c(0xFFB4BDC5), accent = c(0xFF00897B),
        popup = c(0xFFFFFFFF),
        pillStroke = c(0xFFD0D7DE), badgeBg = c(0xFFE0F2F1), badgeStroke = c(0xFF4DB6AC),
        badgeText = c(0xFF00695C), actionBg = c(0xFFD8DFE6),
    )

    val darkDefault = KeyboardTheme(
        id = "auto_dark", name = "System", emoji = "🌗", style = KeyStyle.FLAT, dark = true,
        bg = c(0xFF1C1C1E), key = c(0xFF3A3A3C), fn = c(0xFF2C2C2E), shadow = c(0xFF0E0E0F),
        text = c(0xFFF2F2F7), hint = c(0xFF9A9AA0), press = c(0xFF636366), accent = c(0xFF26A69A),
        popup = c(0xFF4A4A4D),
        pillStroke = c(0xFF525256), badgeBg = c(0xFF163C38), badgeStroke = c(0xFF26A69A),
        badgeText = c(0xFF80CBC4), actionBg = c(0xFF2C2C2E),
    )

    /** Picker-এ যে ক্রমে দেখাবে */
    val all: List<KeyboardTheme> = listOf(
        // ---------- System ----------
        KeyboardTheme(
            id = AUTO_ID, name = "System", emoji = "🌗", style = KeyStyle.FLAT, dark = false,
            bg = lightDefault.bg, key = lightDefault.key, fn = lightDefault.fn,
            shadow = lightDefault.shadow, text = lightDefault.text, hint = lightDefault.hint,
            press = lightDefault.press, accent = lightDefault.accent,
        ),

        // ---------- Purple EMO Theme (3D Lavender Full-Body EMO behind smoked violet glass keys) ----------
        KeyboardTheme(
            id = EMO_PURPLE_ID, name = "Purple EMO", emoji = "💜", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF07050D), bgTop = c(0xFF171029), bgBottom = c(0xFF07050D),
            key = c(0x76161224), fn = c(0x940E0B1A), shadow = c(0x66000000),
            text = c(0xFFF6F1FF), hint = c(0xFFD2C0F7), press = c(0x8AC4A1FF), accent = c(0xFFC4A1FF),
            popup = c(0xFF211836), border = c(0x5AC4A1FF), borderDp = 0.9f, radiusDp = 10f, shadowDp = 0f,
            onAccent = c(0xFF190C33),
            pill = c(0x76161224), pillStroke = c(0x5AC4A1FF), badgeBg = c(0xB82D1E4A),
            badgeStroke = c(0xFFC4A1FF), badgeText = c(0xFFF1E8FF), actionBg = c(0x940E0B1A),
        ),

        // ---------- Blue EMO Theme (3D Cyber Cyan Full-Body EMO behind smoked cyan glass keys) ----------
        KeyboardTheme(
            id = EMO_BLUE_ID, name = "Blue EMO", emoji = "🩵", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF06080D), bgTop = c(0xFF0A0F18), bgBottom = c(0xFF04060A),
            key = c(0x8A101824), fn = c(0xA40A1018), shadow = c(0x66000000),
            text = c(0xFFF4FAFF), hint = c(0xFF8CCAE6), press = c(0xAA1F4B66), accent = c(0xFF36D1FF),
            popup = c(0xFF102232), border = c(0x4836D1FF), borderDp = 0.85f, radiusDp = 10f, shadowDp = 0f,
            onAccent = c(0xFF021622),
            pill = c(0x8A101824), pillStroke = c(0x4836D1FF), badgeBg = c(0xAA0C2B3D),
            badgeStroke = c(0xFF36D1FF), badgeText = c(0xFFB8F2FF), actionBg = c(0xA40A1018),
        ),

        // ---------- Old Face to Robo EMO Theme (Classic Wide Cyber Visor EMO) ----------
        KeyboardTheme(
            id = EMO_ROBO_ID, name = "Old Robo EMO", emoji = "🤖", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF03080F), bgTop = c(0xFF061522), bgBottom = c(0xFF02060B),
            key = c(0x880B1824), fn = c(0xA207101A), shadow = c(0x66000000),
            text = c(0xFFEAF9FF), hint = c(0xFF7AD6F5), press = c(0xAA164E6B), accent = c(0xFF28E0FF),
            popup = c(0xFF0B2233), border = c(0x5528E0FF), borderDp = 0.9f, radiusDp = 10f, shadowDp = 0f,
            onAccent = c(0xFF021926),
            pill = c(0x880B1824), pillStroke = c(0x5528E0FF), badgeBg = c(0xAA082C3F),
            badgeStroke = c(0xFF28E0FF), badgeText = c(0xFFC2F5FF), actionBg = c(0xA207101A),
        ),

        // ---------- EMO V4: EMO Slime Theme (Classic Glossy Sky Blue Slime) ----------
        KeyboardTheme(
            id = EMO_SLIME_ID, name = "EMO Slime V4", emoji = "💧", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF141820), bgTop = c(0xFF242B35), bgBottom = c(0xFF10141B),
            key = c(0x7C15202E), fn = c(0x980F1722), shadow = c(0x66000000),
            text = c(0xFFF2FAFF), hint = c(0xFFA8E0FF), press = c(0x9A48A5EC), accent = c(0xFF79C4FF),
            popup = c(0xFF182A3E), border = c(0x669CE0FF), borderDp = 0.95f, radiusDp = 12f, shadowDp = 0f,
            onAccent = c(0xFF041D32),
            pill = c(0x7C15202E), pillStroke = c(0x669CE0FF), badgeBg = c(0xB2143754),
            badgeStroke = c(0xFF79C4FF), badgeText = c(0xFFD9F3FF), actionBg = c(0x980F1722),
        ),

        // ---------- Numi Star Theme (Matte-3D Royal Violet Orb + Floating Star) ----------
        KeyboardTheme(
            id = EMO_NUMI_ID, name = "Numi Star", emoji = "🪐", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF261458), bgTop = c(0xFF5D3CE0), bgBottom = c(0xFF241154),
            key = c(0x6E2A1A66), fn = c(0x881D114A), shadow = c(0x550D0628),
            text = c(0xFFFFFFFF), hint = c(0xFFE0D1FF), press = c(0xAA9A74FF), accent = c(0xFFA882FF),
            popup = c(0xFF39237C), border = c(0x78C8B4FF), borderDp = 0.95f, radiusDp = 12f, shadowDp = 0f,
            onAccent = c(0xFF1A0B40),
            pill = c(0x6E2A1A66), pillStroke = c(0x78C8B4FF), badgeBg = c(0xBA432794),
            badgeStroke = c(0xFFBFA1FF), badgeText = c(0xFFFFFFFF), actionBg = c(0x881D114A),
            effect = KeyEffects.Kind.STAR_SPARK,
        ),

        // ---------- Eve Pearl Theme (Sleek Polar Pearl Titanium + Cyan LED Glow) ----------
        KeyboardTheme(
            id = EMO_EVE_ID, name = "Eve Pearl", emoji = "🛸", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF131B24), bgTop = c(0xFF222E3D), bgBottom = c(0xFF0C1219),
            key = c(0x7A182433), fn = c(0x94101924), shadow = c(0x55000000),
            text = c(0xFFF6FCFF), hint = c(0xFF9DEFFF), press = c(0x9A38E8FF), accent = c(0xFF38E8FF),
            popup = c(0xFF162738), border = c(0x705AEBFF), borderDp = 0.95f, radiusDp = 12f, shadowDp = 0f,
            onAccent = c(0xFF021C26),
            pill = c(0x7A182433), pillStroke = c(0x705AEBFF), badgeBg = c(0xBA0C3042),
            badgeStroke = c(0xFF38E8FF), badgeText = c(0xFFDDFBFF), actionBg = c(0x94101924),
            effect = KeyEffects.Kind.NEON_PULSE,
        ),

        // ---------- Zuki Fox Theme (Sunset Tangerine & Charcoal Fox Rocker) ----------
        KeyboardTheme(
            id = EMO_ZUKI_ID, name = "Zuki Fox", emoji = "🦊", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF1C100B), bgTop = c(0xFF3B1D10), bgBottom = c(0xFF140B08),
            key = c(0x7C2A1710), fn = c(0x961D100B), shadow = c(0x66000000),
            text = c(0xFFFFF6EE), hint = c(0xFFFFBC8A), press = c(0xAAFF7A26), accent = c(0xFFFF7A26),
            popup = c(0xFF3B1E12), border = c(0x72FF9447), borderDp = 0.95f, radiusDp = 11f, shadowDp = 0f,
            onAccent = c(0xFF2B1002),
            pill = c(0x7C2A1710), pillStroke = c(0x72FF9447), badgeBg = c(0xBA4E2310),
            badgeStroke = c(0xFFFF9142), badgeText = c(0xFFFFEAD8), actionBg = c(0x961D100B),
            effect = KeyEffects.Kind.STAR_SPARK,
        ),

        // ---------- Ghostie Puff Theme (Dreamy Pastel Lavender Light Glass) ----------
        KeyboardTheme(
            id = EMO_GHOSTIE_ID, name = "Ghostie Puff", emoji = "👻", style = KeyStyle.GLASS, dark = false,
            bg = c(0xFFDFD2FF), bgTop = c(0xFFEBE2FF), bgBottom = c(0xFFCBB8FF),
            key = c(0xA6FFFFFF), fn = c(0x8CE3D6FF), shadow = c(0x28563A9E),
            text = c(0xFF231845), hint = c(0xFF685699), press = c(0xCCB99CFF), accent = c(0xFF7C4DFF),
            popup = c(0xFFFDFBFF), border = c(0xAAFFFFFF), borderDp = 1.0f, radiusDp = 12f, shadowDp = 0f,
            onAccent = c(0xFFFFFFFF),
            pill = c(0xA6FFFFFF), pillStroke = c(0x998B68FF), badgeBg = c(0xD8EDE4FF),
            badgeStroke = c(0xFF7C4DFF), badgeText = c(0xFF3E1FA8), actionBg = c(0x8CE3D6FF),
            effect = KeyEffects.Kind.CLOUD_POP,
        ),

        // ---------- Cloudie Sky Theme (Bright Pastel Sky Blue & Snow Cloud Light Glass) ----------
        KeyboardTheme(
            id = EMO_CLOUDIE_ID, name = "Cloudie Sky", emoji = "☁️", style = KeyStyle.GLASS, dark = false,
            bg = c(0xFFBCE6FF), bgTop = c(0xFFD9F2FF), bgBottom = c(0xFF99D4FF),
            key = c(0xACFFFFFF), fn = c(0x8EE2F4FF), shadow = c(0x281B639E),
            text = c(0xFF102A43), hint = c(0xFF476C8E), press = c(0xCC9AD4FF), accent = c(0xFF1E88E5),
            popup = c(0xFFFFFFFF), border = c(0xBCFFFFFF), borderDp = 1.0f, radiusDp = 13f, shadowDp = 0f,
            onAccent = c(0xFFFFFFFF),
            pill = c(0xACFFFFFF), pillStroke = c(0x88389AF2), badgeBg = c(0xD8E1F4FF),
            badgeStroke = c(0xFF1E88E5), badgeText = c(0xFF0D4E8B), actionBg = c(0x8EE2F4FF),
            effect = KeyEffects.Kind.CLOUD_POP,
        ),

        // ---------- Bangladesh 16 Dec (Bijoy Dibosh: Deep Emerald + Crimson Glow + Flag & Smriti Soudho) ----------
        KeyboardTheme(
            id = BANGLADESH_16DEC_ID, name = "Bijoy 16 Dec", emoji = "🇧🇩", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF042E1E), bgTop = c(0xFF021F15), bgBottom = c(0xFF01120C),
            key = c(0xB8083022), fn = c(0xDB041C14), shadow = c(0x90010906),
            text = c(0xFFF4FFF8), hint = c(0xFF9CE6C4), press = c(0x8FF42A41), accent = c(0xFFF42A41),
            popup = c(0xFF0A3A28), border = c(0x821FE08A), borderDp = 1.05f, radiusDp = 10f, shadowDp = 1.2f,
            onAccent = c(0xFFFFFFFF),
            pill = c(0xBC083022), pillStroke = c(0x881FE08A), badgeBg = c(0xD41B4D39),
            badgeStroke = c(0xFFF42A41), badgeText = c(0xFFFFE8EC), actionBg = c(0xDB041C14),
            effect = KeyEffects.Kind.VICTORY_SPARK, boldLabels = true,
        ),

        // ---------- 21 Feb Amar Ekushey (Shaheed Minar + Monochrome Ink + Crimson Sun + Petals) ----------
        KeyboardTheme(
            id = BD_21FEB_ID, name = "Ekushey 21 Feb", emoji = "🕊️", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF10131C), bgTop = c(0xFF1A202E), bgBottom = c(0xFF0A0C12),
            key = c(0xBC181E2B), fn = c(0xDC0E121B), shadow = c(0x90040508),
            text = c(0xFFF5F7FA), hint = c(0xFFB6C2D4), press = c(0x94E53935), accent = c(0xFFE53935),
            popup = c(0xFF1F2636), border = c(0x78E2E8F0), borderDp = 1.0f, radiusDp = 10f, shadowDp = 1.2f,
            onAccent = c(0xFFFFFFFF),
            pill = c(0xBC181E2B), pillStroke = c(0x7AE2E8F0), badgeBg = c(0xD62A171C),
            badgeStroke = c(0xFFE53935), badgeText = c(0xFFFFEBEE), actionBg = c(0xDC0E121B),
            effect = KeyEffects.Kind.EKUSHEY_PETAL, boldLabels = true,
        ),

        // ---------- 26 March Independence Day (Emerald Night + Golden Sunrise & Fireworks) ----------
        KeyboardTheme(
            id = BD_26MAR_ID, name = "26 Mar Freedom", emoji = "🎆", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF05291E), bgTop = c(0xFF021912), bgBottom = c(0xFF062619),
            key = c(0xB8093325), fn = c(0xDC051F16), shadow = c(0x90010A06),
            text = c(0xFFF5FFF9), hint = c(0xFFFFE082), press = c(0x92F42A41), accent = c(0xFFF42A41),
            popup = c(0xFF0C3D2C), border = c(0x88FFD54F), borderDp = 1.05f, radiusDp = 10f, shadowDp = 1.2f,
            onAccent = c(0xFFFFFFFF),
            pill = c(0xBC093325), pillStroke = c(0x88FFD54F), badgeBg = c(0xD81D4635),
            badgeStroke = c(0xFFFFD54F), badgeText = c(0xFFFFF8E1), actionBg = c(0xDC051F16),
            effect = KeyEffects.Kind.FIREWORK_BURST, boldLabels = true,
        ),

        // ---------- Pohela Boishakh (Mangal Shobhajatra Crimson + Marigold Alpona + Petals) ----------
        KeyboardTheme(
            id = BD_BOISHAKH_ID, name = "Pohela Boishakh", emoji = "🌺", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF3E0810), bgTop = c(0xFF5A0D18), bgBottom = c(0xFF210408),
            key = c(0xBA4E1019), fn = c(0xDD32080E), shadow = c(0x90150205),
            text = c(0xFFFFF8EE), hint = c(0xFFFFCC80), press = c(0x9CFF8F00), accent = c(0xFFFF3D3D),
            popup = c(0xFF5D131D), border = c(0x8EFFB300), borderDp = 1.05f, radiusDp = 11f, shadowDp = 1.2f,
            onAccent = c(0xFFFFFFFF),
            pill = c(0xBA4E1019), pillStroke = c(0x8EFFB300), badgeBg = c(0xD8661914),
            badgeStroke = c(0xFFFFB300), badgeText = c(0xFFFFF3E0), actionBg = c(0xDD32080E),
            effect = KeyEffects.Kind.BOISHAKH_ALPONA, boldLabels = true,
        ),

        // ---------- Eid Mubarak (Midnight Sapphire + Glowing Crescent + Swaying Fanoos Lanterns) ----------
        KeyboardTheme(
            id = BD_EID_ID, name = "Eid Mubarak", emoji = "🌙", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF061326), bgTop = c(0xFF0A203D), bgBottom = c(0xFF030A14),
            key = c(0xB80B213D), fn = c(0xDC061529), shadow = c(0x9001050B),
            text = c(0xFFFFFAEC), hint = c(0xFFFFE082), press = c(0x96FFB300), accent = c(0xFFFFB300),
            popup = c(0xFF112C4F), border = c(0x8AFFD54F), borderDp = 1.05f, radiusDp = 11f, shadowDp = 1.2f,
            onAccent = c(0xFF231600),
            pill = c(0xB80B213D), pillStroke = c(0x8AFFD54F), badgeBg = c(0xD814304E),
            badgeStroke = c(0xFFFFD54F), badgeText = c(0xFFFFF8E1), actionBg = c(0xDC061529),
            effect = KeyEffects.Kind.EID_LANTERN, boldLabels = true,
        ),

        // ---------- Sharodiyo Puja (Sindoor Dusk + Autumn Shiuli Flowers + Flickering Diyas) ----------
        KeyboardTheme(
            id = BD_PUJA_ID, name = "Sharodiyo Puja", emoji = "🪷", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF340A17), bgTop = c(0xFF4B1022), bgBottom = c(0xFF1A050B),
            key = c(0xB8461121), fn = c(0xDC2B0913), shadow = c(0x90120207),
            text = c(0xFFFFF8F0), hint = c(0xFFFFD180), press = c(0x9AFF6D00), accent = c(0xFFFF6D00),
            popup = c(0xFF561529), border = c(0x8AFFC107), borderDp = 1.05f, radiusDp = 11f, shadowDp = 1.2f,
            onAccent = c(0xFFFFFFFF),
            pill = c(0xB8461121), pillStroke = c(0x8AFFC107), badgeBg = c(0xD857191A),
            badgeStroke = c(0xFFFFC107), badgeText = c(0xFFFFF3E0), actionBg = c(0xDC2B0913),
            effect = KeyEffects.Kind.PUJA_DIYA, boldLabels = true,
        ),

        // ---------- Nobanno Bengal (Golden Harvest Paddy + Autumn Mist + Fireflies) ----------
        KeyboardTheme(
            id = BD_NOBANNO_ID, name = "Nobanno Bengal", emoji = "🌾", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF1A280B), bgTop = c(0xFF283D12), bgBottom = c(0xFF0D1405),
            key = c(0xB8233610), fn = c(0xDC162209), shadow = c(0x90070B02),
            text = c(0xFFFFFDF0), hint = c(0xFFFFE57F), press = c(0x96FFD740), accent = c(0xFFFFCA28),
            popup = c(0xFF2C4414), border = c(0x86FFE082), borderDp = 1.05f, radiusDp = 10f, shadowDp = 1.2f,
            onAccent = c(0xFF241A00),
            pill = c(0xB8233610), pillStroke = c(0x86FFE082), badgeBg = c(0xD8344D18),
            badgeStroke = c(0xFFFFCA28), badgeText = c(0xFFFFFDE7), actionBg = c(0xDC162209),
            effect = KeyEffects.Kind.NOBANNO_FIREFLY, boldLabels = true,
        ),

        // ---------- 2027 HyperNova (Quantum Cosmos + Floating 2027 Orbit + Chromatic Prism Keys) ----------
        KeyboardTheme(
            id = NOVA_2027_ID, name = "2027 HyperNova", emoji = "🚀", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF070B1E), bgTop = c(0xFF0C1438), bgBottom = c(0xFF040511),
            key = c(0xB60C1432), fn = c(0xDB070B20), shadow = c(0x9002030A),
            text = c(0xFFF3FAFF), hint = c(0xFF7BEFFF), press = c(0x9400F0FF), accent = c(0xFF00F0FF),
            popup = c(0xFF131D47), border = c(0x8EFFD86B), borderDp = 1.15f, radiusDp = 11f, shadowDp = 1.2f,
            onAccent = c(0xFF04141F),
            pill = c(0xBC0C1432), pillStroke = c(0x8800F0FF), badgeBg = c(0xDC16204A),
            badgeStroke = c(0xFFFFD86B), badgeText = c(0xFFFFF5D6), actionBg = c(0xDB070B20),
            effect = KeyEffects.Kind.CHRONO_PRISM_2027, boldLabels = true,
        ),

        // ---------- Frost Wonderland (Frosted Ice Glass + Corner Frost Webs + 4 Rotating Winter Character Roles) ----------
        KeyboardTheme(
            id = WINTER_FROST_ID, name = "Frost Wonderland", emoji = "❄️", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF17273A), bgTop = c(0xFF233951), bgBottom = c(0xFF0E1927),
            key = c(0xA81D3248), fn = c(0xD0122233), shadow = c(0x88070F18),
            text = c(0xFFF2F9FF), hint = c(0xFF9DE6FF), press = c(0x9266E2FF), accent = c(0xFF66E2FF),
            popup = c(0xFF20374F), border = c(0x99B8ECFF), borderDp = 1.15f, radiusDp = 11f, shadowDp = 1.1f,
            onAccent = c(0xFF072030),
            pill = c(0xB41D3248), pillStroke = c(0x8AB8ECFF), badgeBg = c(0xDC1C344D),
            badgeStroke = c(0xFFFFD56B), badgeText = c(0xFFFFF8E6), actionBg = c(0xD0122233),
            effect = KeyEffects.Kind.FROST_SHARD, boldLabels = true,
        ),

        // ---------- Pixel Arcade (retro gaming keyboard) ----------
        KeyboardTheme(
            id = "pixel_arcade", name = "Pixel Arcade", emoji = "🕹️", style = KeyStyle.PIXEL, dark = true,
            bg = c(0xFF4A505E), key = c(0xFF8D9CC6), fn = c(0xFF6B7AA6), shadow = c(0xFF0D0F24),
            text = c(0xFF1B1F4B), hint = c(0xFF2E3566), press = c(0xFFB4C0E4), accent = c(0xFFE5484D),
            popup = c(0xFF8D9CC6), border = c(0xFF12142E), borderDp = 2.2f, radiusDp = 2.5f,
            shadowDp = 2.2f, monoFont = true,
            pill = c(0xFF8D9CC6), pillStroke = c(0xFF12142E), badgeBg = c(0xFFFFD54F),
            badgeStroke = c(0xFF12142E), badgeText = c(0xFF3B2A00), actionBg = c(0xFF6B7AA6),
        ),

        // ---------- Grass Blocks (block-game style) ----------
        KeyboardTheme(
            id = "grass_blocks", name = "Grass Blocks", emoji = "🟫", style = KeyStyle.BLOCK, dark = true,
            bg = c(0xFF3A281D), key = c(0xFFB8652F), fn = c(0xFF8A8A8A), shadow = c(0xFF22150E),
            text = c(0xFFFFFFFF), hint = c(0xFFF1D3B3), press = c(0xFF8E4A20), accent = c(0xFF5DA130),
            popup = c(0xFFB8652F), keyTop = c(0xFF6FAE3B), border = c(0xFF4A2A14), borderDp = 1.2f,
            radiusDp = 5f, shadowDp = 1.6f,
            pill = c(0xFFB8652F), pillStroke = c(0xFF4A2A14), badgeBg = c(0xFF3F6B22),
            badgeStroke = c(0xFF6FAE3B), badgeText = c(0xFFD9F5BF), actionBg = c(0xFF6E6E6E),
        ),

        // ---------- Graphite (flat dark gray, no shadow) ----------
        KeyboardTheme(
            id = "graphite", name = "Graphite", emoji = "⬛", style = KeyStyle.FLAT, dark = true,
            bg = c(0xFF161616), key = c(0xFF5F5F5F), fn = c(0xFF262626), shadow = c(0xFF000000),
            text = c(0xFFEDEDED), hint = c(0xFFB5B5B5), press = c(0xFF7C7C7C), accent = c(0xFF4F9DFF),
            popup = c(0xFF6E6E6E), radiusDp = 8f, shadowDp = 0f,
            pill = c(0xFF3A3A3A), pillStroke = c(0xFF4A4A4A), actionBg = c(0xFF262626),
        ),

        // ---------- AMOLED Black ----------
        KeyboardTheme(
            id = "amoled", name = "AMOLED", emoji = "🌑", style = KeyStyle.FLAT, dark = true,
            bg = c(0xFF000000), key = c(0xFF121212), fn = c(0xFF0A0A0A), shadow = c(0xFF000000),
            text = c(0xFFFFFFFF), hint = c(0xFF8C8C8C), press = c(0xFF2C2C2C), accent = c(0xFF00E5A0),
            popup = c(0xFF1E1E1E), border = c(0xFF2A2A2A), borderDp = 0.8f, radiusDp = 8f, shadowDp = 0f,
            onAccent = c(0xFF00110B),
        ),

        // ---------- Neon Cyber ----------
        KeyboardTheme(
            id = "neon_cyber", name = "Neon Cyber", emoji = "⚡", style = KeyStyle.NEON, dark = true,
            bg = c(0xFF090916), key = c(0xFF12122A), fn = c(0xFF0E0E20), shadow = c(0xFF000000),
            text = c(0xFFE6F7FF), hint = c(0xFF7FA8C9), press = c(0xFF2A2A55), accent = c(0xFFFF2BD6),
            popup = c(0xFF1A1A3A), border = c(0xFF00E5FF), borderDp = 1.3f, radiusDp = 8f, shadowDp = 0f,
            pillStroke = c(0xFF00B8D4), badgeBg = c(0xFF2A0F3A), badgeStroke = c(0xFFFF2BD6),
            badgeText = c(0xFFFFB3F0),
        ),

        // ---------- Sticker Night (white sticker keys, dark bg) ----------
        KeyboardTheme(
            id = "sticker_night", name = "Sticker Night", emoji = "🎀", style = KeyStyle.FLAT, dark = true,
            bg = c(0xFF1A1D26), key = c(0xFFFFFFFF), fn = c(0xFFE3E4EE), shadow = c(0xFF0A0B10),
            text = c(0xFF22242C), hint = c(0xFF6B6F80), press = c(0xFFFFD6E0), accent = c(0xFFFF6B8A),
            popup = c(0xFFFFFFFF), border = c(0xFF0E0F14), borderDp = 1.5f, radiusDp = 12f, shadowDp = 0f,
            pill = c(0xFFFFFFFF), pillStroke = c(0xFF0E0F14), badgeBg = c(0xFF3A2030),
            badgeStroke = c(0xFFFF6B8A), badgeText = c(0xFFFFC2D0), actionBg = c(0xFFE3E4EE),
        ),

        // ---------- Sakura ----------
        KeyboardTheme(
            id = "sakura", name = "Sakura", emoji = "🌸", style = KeyStyle.FLAT, dark = false,
            bg = c(0xFFFFE9F0), key = c(0xFFFFFFFF), fn = c(0xFFF8C8D8), shadow = c(0xFFE5A9BC),
            text = c(0xFF5B2A3C), hint = c(0xFFB07C8D), press = c(0xFFF3B4C9), accent = c(0xFFEC6A9A),
            popup = c(0xFFFFFFFF), radiusDp = 10f, shadowDp = 1.4f,
            pillStroke = c(0xFFF3C2D2), badgeBg = c(0xFFFFD6E4), badgeStroke = c(0xFFEC6A9A),
            badgeText = c(0xFF9C2F5A),
        ),

        // ---------- Warm Clay (cream + terracotta) ----------
        KeyboardTheme(
            id = "warm_clay", name = "Warm Clay", emoji = "🍂", style = KeyStyle.FLAT, dark = false,
            bg = c(0xFFF0EEE6), key = c(0xFFFAF9F5), fn = c(0xFFE3DFD2), shadow = c(0xFFCFC9B8),
            text = c(0xFF3D3929), hint = c(0xFF8A8570), press = c(0xFFDDD8C6), accent = c(0xFFD97757),
            popup = c(0xFFFAF9F5), radiusDp = 9f, shadowDp = 1.3f,
            pillStroke = c(0xFFDDD8C6), badgeBg = c(0xFFF7E1D8), badgeStroke = c(0xFFD97757),
            badgeText = c(0xFF9A4A2E),
        ),

        // ---------- Mint Dark ----------
        KeyboardTheme(
            id = "mint_dark", name = "Mint Dark", emoji = "🍃", style = KeyStyle.FLAT, dark = true,
            bg = c(0xFF212121), key = c(0xFF2F2F2F), fn = c(0xFF262626), shadow = c(0xFF151515),
            text = c(0xFFECECEC), hint = c(0xFF9A9A9A), press = c(0xFF444444), accent = c(0xFF10A37F),
            popup = c(0xFF3A3A3A), radiusDp = 8f, shadowDp = 0.9f,
            pillStroke = c(0xFF454545), badgeBg = c(0xFF10382E), badgeStroke = c(0xFF10A37F),
            badgeText = c(0xFF86E3C9),
        ),

        // ---------- Aurora Light (soft gradient keys) ----------
        KeyboardTheme(
            id = "aurora_light", name = "Aurora", emoji = "💠", style = KeyStyle.GRADIENT, dark = false,
            bg = c(0xFFEEF2FF), key = c(0xFFFFFFFF), keyTop = c(0xFFFFFFFF), keyBottom = c(0xFFE6ECFF),
            fn = c(0xFFD8E1FF), shadow = c(0xFFC2CDEE), text = c(0xFF1F2A44), hint = c(0xFF7480A3),
            press = c(0xFFC7D4FF), accent = c(0xFF4C7DFF), popup = c(0xFFFFFFFF),
            radiusDp = 12f, shadowDp = 1.4f,
            pillStroke = c(0xFFD3DCF7), badgeBg = c(0xFFDCE6FF), badgeStroke = c(0xFF4C7DFF),
            badgeText = c(0xFF2A4BB8),
        ),

        // ---------- Glass Frost ----------
        KeyboardTheme(
            id = "glass_frost", name = "Glass Frost", emoji = "🧊", style = KeyStyle.GLASS, dark = false,
            bg = c(0xFFC9D5E6), bgTop = c(0xFFE0E9F5), bgBottom = c(0xFFB5C4DB),
            key = c(0x99FFFFFF), fn = c(0x66FFFFFF), shadow = c(0x22000000),
            text = c(0xFF1F2A3C), hint = c(0xFF5B6B84), press = c(0xCCFFFFFF), accent = c(0xFF5B8DEF),
            popup = c(0xFFFFFFFF), border = c(0xAAFFFFFF), borderDp = 0.9f, radiusDp = 11f, shadowDp = 0f,
            pill = c(0x99FFFFFF), pillStroke = c(0xAAFFFFFF), badgeBg = c(0xAAD9E6FF),
            badgeStroke = c(0xFF5B8DEF), badgeText = c(0xFF2A4BB8), actionBg = c(0x66FFFFFF),
        ),

        // ---------- Ocean Glass ----------
        KeyboardTheme(
            id = "ocean_glass", name = "Ocean", emoji = "🌊", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF0A2540), bgTop = c(0xFF1565A8), bgBottom = c(0xFF081C33),
            key = c(0x33FFFFFF), fn = c(0x1FFFFFFF), shadow = c(0x33000000),
            text = c(0xFFFFFFFF), hint = c(0xFFB3D4F0), press = c(0x66FFFFFF), accent = c(0xFF4FC3F7),
            popup = c(0xFF2A6FAE), border = c(0x44FFFFFF), borderDp = 0.8f, radiusDp = 11f, shadowDp = 0f,
            onAccent = c(0xFF04243A),
            pill = c(0x33FFFFFF), pillStroke = c(0x44FFFFFF), badgeBg = c(0x554FC3F7),
            badgeStroke = c(0xFF4FC3F7), badgeText = c(0xFFE1F5FE), actionBg = c(0x1FFFFFFF),
        ),

        // ---------- Sunset Glass ----------
        KeyboardTheme(
            id = "sunset_glass", name = "Sunset", emoji = "🌇", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF4A2A6E), bgTop = c(0xFFFF7E5F), bgBottom = c(0xFF5B2A86),
            key = c(0x33FFFFFF), fn = c(0x22FFFFFF), shadow = c(0x33000000),
            text = c(0xFFFFFFFF), hint = c(0xFFFFE0D2), press = c(0x66FFFFFF), accent = c(0xFFFFC857),
            popup = c(0xFFB5527A), border = c(0x44FFFFFF), borderDp = 0.8f, radiusDp = 11f, shadowDp = 0f,
            onAccent = c(0xFF3A2200),
            pill = c(0x33FFFFFF), pillStroke = c(0x44FFFFFF), badgeBg = c(0x55FFC857),
            badgeStroke = c(0xFFFFC857), badgeText = c(0xFFFFF3D0), actionBg = c(0x22FFFFFF),
        ),

        // ---------- Forest Night ----------
        KeyboardTheme(
            id = "forest_night", name = "Forest", emoji = "🌲", style = KeyStyle.FLAT, dark = true,
            bg = c(0xFF10201A), key = c(0xFF1E3A2D), fn = c(0xFF16291F), shadow = c(0xFF08120D),
            text = c(0xFFE4F4EA), hint = c(0xFF86AE98), press = c(0xFF2F5A45), accent = c(0xFF66BB6A),
            popup = c(0xFF2A4C3B), radiusDp = 8f, shadowDp = 1.2f, onAccent = c(0xFF06210C),
            pillStroke = c(0xFF2F5A45), badgeBg = c(0xFF1B4A2A), badgeStroke = c(0xFF66BB6A),
            badgeText = c(0xFFC8E6C9),
        ),

        // ---------- Teal Noir (কালো key, teal wave background) ----------
        KeyboardTheme(
            id = "teal_noir", name = "Teal Noir", emoji = "🌊", style = KeyStyle.FLAT, dark = true,
            bg = c(0xFFE8ECEF), bgAsset = "teal_bg",
            key = c(0xFF000000), fn = c(0xFF37474F), shadow = c(0x00000000),
            text = c(0xFFFFFFFF), hint = c(0xFFB0BEC5), press = c(0xFF455A64), accent = c(0xFF1E73E8),
            popup = c(0xFF111111), border = c(0xFF2A2A2A), borderDp = 0.8f, radiusDp = 9f, shadowDp = 0f,
            pill = c(0xFF000000), pillStroke = c(0xFF37474F), badgeBg = c(0xFF0D2B45),
            badgeStroke = c(0xFF1E73E8), badgeText = c(0xFF90CAF9), actionBg = c(0xFF37474F),
        ),

        // ---------- Manga Ink (সাদা-কালো manga tile key) ----------
        KeyboardTheme(
            id = "manga_ink", name = "Manga Ink", emoji = "✒️", style = KeyStyle.TILE, dark = false,
            bg = c(0xFFFAFAFA), bgAsset = "manga_bg",
            keyTiles = listOf("manga_t1", "manga_t2", "manga_t3", "manga_t4", "manga_t5", "manga_t6", "manga_t7", "manga_t8"),
            tileScrim = c(0x73FFFFFF),
            key = c(0xFFFFFFFF), fn = c(0xFFE0E0E0), shadow = c(0xFF111111),
            text = c(0xFF111111), hint = c(0xFF555555), press = c(0xFFBDBDBD), accent = c(0xFFD32F2F),
            popup = c(0xFFFFFFFF), border = c(0xFF111111), borderDp = 1.4f, radiusDp = 8f, shadowDp = 1.8f,
            pill = c(0xFFFFFFFF), pillStroke = c(0xFF111111), badgeBg = c(0xFFFFEBEE),
            badgeStroke = c(0xFFD32F2F), badgeText = c(0xFFB71C1C), actionBg = c(0xFFE0E0E0),
        ),

        // ---------- Violet Eye (কালি-তুলির background, বেগুনি চোখ) ----------
        KeyboardTheme(
            id = "violet_ink", name = "Violet Eye", emoji = "👁️", style = KeyStyle.GLASS, dark = false,
            bg = c(0xFFEDEDED), bgAsset = "ink_eye_bg",
            key = c(0xCCFFFFFF), fn = c(0xB3D8D4E8), shadow = c(0x00000000),
            text = c(0xFF15151A), hint = c(0xFF5B5470), press = c(0xFFD1C4E9), accent = c(0xFF5E35B1),
            popup = c(0xFFFFFFFF), border = c(0x55000000), borderDp = 0.8f, radiusDp = 10f, shadowDp = 0f,
            pill = c(0xCCFFFFFF), pillStroke = c(0x55000000), badgeBg = c(0xFFEDE7F6),
            badgeStroke = c(0xFF5E35B1), badgeText = c(0xFF4527A0), actionBg = c(0xB3D8D4E8),
        ),

        // ---------- নিজের ছবি ----------
        KeyboardTheme(
            id = CUSTOM_ID, name = "My Photo", emoji = "🖼️", style = KeyStyle.GLASS, dark = true,
            bg = c(0xFF202028), key = c(0x80000000), fn = c(0x99000000), shadow = c(0x33000000),
            text = c(0xFFFFFFFF), hint = c(0xFFE0E0E0), press = c(0xB3FFFFFF), accent = c(0xFF26A69A),
            popup = c(0xFF303038), border = c(0x33FFFFFF), borderDp = 0.8f, radiusDp = 10f, shadowDp = 0f,
            usesImage = true,
            pill = c(0x80000000), pillStroke = c(0x33FFFFFF), badgeBg = c(0xAA163C38),
            badgeStroke = c(0xFF26A69A), badgeText = c(0xFF80CBC4), actionBg = c(0x99000000),
        ),
        // ---------- লাইভ ভিডিও ওয়ালপেপার ----------
        KeyboardTheme(
            id = LIVE_VIDEO_ID, name = "Live Video", emoji = "🎬", style = KeyStyle.GLASS, dark = true,
            bg = c(0x000B0D14), key = c(0x6B141724), fn = c(0x8810121D), shadow = c(0xCC06070B),
            text = c(0xFFF5F7FF), hint = c(0xFFB4BCD6), press = c(0x998C62FF), accent = c(0xFF8C62FF),
            popup = c(0xFF1E2233), border = c(0x998C62FF), borderDp = 1.0f, radiusDp = 8f, shadowDp = 1.4f,
            usesLiveVideo = true,
        ),
    )

    fun byId(id: String?, ctx: Context? = null): KeyboardTheme? {
        if (id == LEGACY_EMO_ID) return all.firstOrNull { it.id == EMO_BLUE_ID }
        val builtIn = all.firstOrNull { it.id == id }
        if (builtIn != null) return builtIn
        if (ctx != null && isAiThemeId(id)) {
            return AiThemeStore.byId(ctx, id)?.toKeyboardTheme()
        }
        return null
    }
}

/** Theme-এর সব preference ও custom ছবির সংরক্ষণ। "bk" prefs-এ থাকে (keyboard আর app একই prefs পড়ে)। */
object ThemeStore {
    private const val PREFS = "bk"
    private const val KEY_THEME = "theme"
    private const val KEY_IMG_ALPHA = "theme_img_alpha"
    private const val KEY_IMG_DIM = "theme_img_dim"
    private const val KEY_EMO_ALPHA = "theme_emo_alpha"
    private const val KEY_LIVE_WP_ID = "live_wp_id"
    private const val KEY_LIVE_WP_TITLE = "live_wp_title"
    private const val KEY_LIVE_PRESET = "live_key_preset"
    private const val KEY_LIVE_ALPHA = "live_key_alpha"
    private const val KEY_LIVE_DIM = "live_bg_dim"
    private const val KEY_LIVE_BORDER = "live_border_dp"
    private const val KEY_LIVE_SHADOW = "live_shadow_dp"
    private const val KEY_LIVE_RADIUS = "live_radius_dp"
    private const val KEY_LIVE_KEY_COLOR = "live_key_tint"
    private const val KEY_LIVE_ACCENT_COLOR = "live_accent_color"
    private const val KEY_LIVE_BORDER_COLOR = "live_border_color"
    private const val KEY_LIVE_TEXT_COLOR = "live_text_color"
    private const val KEY_LIVE_AUTO_MATCH = "live_auto_match"
    private const val KEY_PHOTO_WP_ID = "photo_wp_id"
    private const val KEY_PHOTO_WP_TITLE = "photo_wp_title"
    private const val KEY_PHOTO_STYLED = "photo_wp_styled"
    private const val KEY_PHOTO_PRESET = "photo_key_preset"
    private const val KEY_PHOTO_KEY_COLOR = "photo_key_tint"
    private const val KEY_PHOTO_ACCENT_COLOR = "photo_accent_color"
    private const val KEY_PHOTO_BORDER_COLOR = "photo_border_color"
    private const val KEY_PHOTO_TEXT_COLOR = "photo_text_color"
    private const val KEY_BD_16DEC_PROMO_APPLIED = "bd_16dec_auto_applied_v1"
    private const val CUSTOM_FILE = "kb_theme_bg.jpg"

    const val MIN_ALPHA = 15
    const val MAX_ALPHA = 90
    const val MIN_LIVE_ALPHA = 10
    const val MAX_LIVE_ALPHA = 95
    const val MAX_LIVE_DIM = 75
    const val MIN_EMO_ALPHA = 25
    const val MAX_EMO_ALPHA = 85
    const val DEFAULT_EMO_ALPHA = 54

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun selectedId(ctx: Context): String {
        val raw = prefs(ctx).getString(KEY_THEME, Themes.AUTO_ID) ?: Themes.AUTO_ID
        if (raw == Themes.LEGACY_EMO_ID) {
            return Themes.themeIdForEmoForm(AssistantPrefs.emoForm(ctx))
        }
        return raw
    }

    /**
     * Immediately applies the built-in Bangladesh 16 Dec Victory Day theme once on launch/upgrade
     * when auto-switcher is off, while respecting subsequent user theme selections.
     */
    fun ensureVictory16DecDefaultApplied(ctx: Context): Boolean {
        val sp = prefs(ctx)
        if (sp.getBoolean(KEY_BD_16DEC_PROMO_APPLIED, false)) return false
        sp.edit().putBoolean(KEY_BD_16DEC_PROMO_APPLIED, true).apply()
        if (ThemeAutoSwitcher.getMode(ctx) == ThemeAutoSwitcher.Mode.OFF &&
            selectedId(ctx) != Themes.BANGLADESH_16DEC_ID
        ) {
            setSelectedId(ctx, Themes.BANGLADESH_16DEC_ID)
            return true
        }
        return false
    }

    fun setSelectedId(ctx: Context, id: String) {
        val normalized = if (id == Themes.LEGACY_EMO_ID) {
            Themes.themeIdForEmoForm(AssistantPrefs.emoForm(ctx))
        } else {
            id
        }
        prefs(ctx).edit().putString(KEY_THEME, normalized).apply()
        val emoForm = Themes.emoFormForTheme(normalized)
            ?: if (Themes.isAiThemeId(normalized)) AiThemeStore.byId(ctx, normalized)?.pairedEmoForm else null
        emoForm?.let { form ->
            AssistantPrefs.syncEmoFormFromTheme(ctx, form)
        }
        AppAppearancePrefs.onThemeOrEmoChanged(ctx)
    }

    fun applyAiTheme(
        ctx: Context,
        aiTheme: AiGeneratedTheme,
        applyLayoutIfEnabled: Boolean = true,
    ): AiGeneratedTheme {
        val saved = AiThemeStore.saveTheme(ctx, aiTheme)
        if (ThemeAutoSwitcher.getMode(ctx) != ThemeAutoSwitcher.Mode.OFF) {
            ThemeAutoSwitcher.setMode(ctx, ThemeAutoSwitcher.Mode.OFF)
        }
        if (applyLayoutIfEnabled && saved.layout.applyLayout) {
            val currentSizing = AppAppearancePrefs.sizing(ctx)
            AppAppearancePrefs.applySizePreset(
                ctx = ctx,
                height = saved.layout.heightPct,
                iconScale = saved.layout.keyIconScalePct,
                labelScale = saved.layout.keyLabelScalePct,
                emoScale = currentSizing.emoScalePct,
                spacing = saved.layout.spacingMode,
            )
        }
        setSelectedId(ctx, saved.id)
        return saved
    }

    /** Key-র opacity (%) — শুধু My Photo theme-এ কাজ করে */
    fun imageAlpha(ctx: Context): Int =
        prefs(ctx).getInt(KEY_IMG_ALPHA, 45).coerceIn(MIN_ALPHA, MAX_ALPHA)

    fun setImageAlpha(ctx: Context, v: Int) {
        prefs(ctx).edit().putInt(KEY_IMG_ALPHA, v.coerceIn(MIN_ALPHA, MAX_ALPHA)).apply()
    }

    /** EMO থিমগুলোতে smoked glass key-র opacity (%) */
    fun emoKeyAlpha(ctx: Context): Int =
        prefs(ctx).getInt(KEY_EMO_ALPHA, DEFAULT_EMO_ALPHA).coerceIn(MIN_EMO_ALPHA, MAX_EMO_ALPHA)

    fun setEmoKeyAlpha(ctx: Context, v: Int) {
        prefs(ctx).edit().putInt(KEY_EMO_ALPHA, v.coerceIn(MIN_EMO_ALPHA, MAX_EMO_ALPHA)).apply()
    }

    /** ছবির উপর অন্ধকার আবরণ (%) — লেখা পড়তে সুবিধা */
    fun imageDim(ctx: Context): Int = prefs(ctx).getInt(KEY_IMG_DIM, 25).coerceIn(0, 70)

    fun setImageDim(ctx: Context, v: Int) {
        prefs(ctx).edit().putInt(KEY_IMG_DIM, v.coerceIn(0, 70)).apply()
    }

    fun activeLiveWallpaperId(ctx: Context): String? =
        prefs(ctx).getString(KEY_LIVE_WP_ID, null)?.takeIf { it.isNotBlank() }

    fun setActiveLiveWallpaperMeta(ctx: Context, id: String, title: String) {
        prefs(ctx).edit()
            .putString(KEY_LIVE_WP_ID, id)
            .putString(KEY_LIVE_WP_TITLE, title)
            .apply()
    }

    fun liveKeyStyleConfig(ctx: Context): LiveKeyStyleConfig {
        val p = prefs(ctx)
        val preset = LiveKeyPreset.fromId(p.getString(KEY_LIVE_PRESET, LiveKeyPreset.GLASS.id))
        return LiveKeyStyleConfig(
            activeWallpaperId = p.getString(KEY_LIVE_WP_ID, "") ?: "",
            activeWallpaperTitle = p.getString(KEY_LIVE_WP_TITLE, "") ?: "",
            preset = preset,
            keyAlphaPct = p.getInt(KEY_LIVE_ALPHA, preset.defaultAlpha).coerceIn(MIN_LIVE_ALPHA, MAX_LIVE_ALPHA),
            bgDimPct = p.getInt(KEY_LIVE_DIM, preset.defaultDim).coerceIn(0, MAX_LIVE_DIM),
            borderDp = p.getFloat(KEY_LIVE_BORDER, preset.defaultBorderDp).coerceIn(0f, 3.5f),
            shadowDp = p.getFloat(KEY_LIVE_SHADOW, preset.defaultShadowDp).coerceIn(0f, 6.0f),
            radiusDp = p.getFloat(KEY_LIVE_RADIUS, preset.defaultRadiusDp).coerceIn(2f, 18f),
            keyTintColor = p.getInt(KEY_LIVE_KEY_COLOR, 0xFF141724.toInt()),
            accentColor = p.getInt(KEY_LIVE_ACCENT_COLOR, 0xFF8C62FF.toInt()),
            borderColor = p.getInt(KEY_LIVE_BORDER_COLOR, 0xFF8C62FF.toInt()),
            textColor = p.getInt(KEY_LIVE_TEXT_COLOR, 0xFFF5F7FF.toInt()),
            autoMatched = p.getBoolean(KEY_LIVE_AUTO_MATCH, true),
        )
    }

    fun saveLiveKeyStyleConfig(ctx: Context, cfg: LiveKeyStyleConfig) {
        prefs(ctx).edit()
            .putString(KEY_LIVE_WP_ID, cfg.activeWallpaperId)
            .putString(KEY_LIVE_WP_TITLE, cfg.activeWallpaperTitle)
            .putString(KEY_LIVE_PRESET, cfg.preset.id)
            .putInt(KEY_LIVE_ALPHA, cfg.keyAlphaPct.coerceIn(MIN_LIVE_ALPHA, MAX_LIVE_ALPHA))
            .putInt(KEY_LIVE_DIM, cfg.bgDimPct.coerceIn(0, MAX_LIVE_DIM))
            .putFloat(KEY_LIVE_BORDER, cfg.borderDp.coerceIn(0f, 3.5f))
            .putFloat(KEY_LIVE_SHADOW, cfg.shadowDp.coerceIn(0f, 6.0f))
            .putFloat(KEY_LIVE_RADIUS, cfg.radiusDp.coerceIn(2f, 18f))
            .putInt(KEY_LIVE_KEY_COLOR, cfg.keyTintColor)
            .putInt(KEY_LIVE_ACCENT_COLOR, cfg.accentColor)
            .putInt(KEY_LIVE_BORDER_COLOR, cfg.borderColor)
            .putInt(KEY_LIVE_TEXT_COLOR, cfg.textColor)
            .putBoolean(KEY_LIVE_AUTO_MATCH, cfg.autoMatched)
            .apply()
        AppAppearancePrefs.onThemeOrEmoChanged(ctx)
    }

    fun applyLiveKeyPreset(ctx: Context, preset: LiveKeyPreset) {
        val current = liveKeyStyleConfig(ctx)
        saveLiveKeyStyleConfig(
            ctx,
            current.copy(
                preset = preset,
                keyAlphaPct = preset.defaultAlpha,
                bgDimPct = preset.defaultDim,
                borderDp = preset.defaultBorderDp,
                shadowDp = preset.defaultShadowDp,
                radiusDp = preset.defaultRadiusDp,
            ),
        )
    }

    fun applyLiveWallpaperSuggestion(ctx: Context, item: LiveWallpaperItem) {
        val current = liveKeyStyleConfig(ctx)
        val preset = item.recommendedPreset
        saveLiveKeyStyleConfig(
            ctx,
            current.copy(
                activeWallpaperId = item.id,
                activeWallpaperTitle = item.title,
                preset = preset,
                keyAlphaPct = item.recommendedKeyOpacity.coerceIn(MIN_LIVE_ALPHA, MAX_LIVE_ALPHA),
                bgDimPct = item.recommendedDimOpacity.coerceIn(0, MAX_LIVE_DIM),
                borderDp = preset.defaultBorderDp,
                shadowDp = preset.defaultShadowDp,
                radiusDp = preset.defaultRadiusDp,
                keyTintColor = item.keyTintColor,
                accentColor = item.accentColor,
                borderColor = item.borderColor,
                textColor = item.keyTextColor,
                autoMatched = true,
            ),
        )
    }

    fun buildLiveVideoTheme(ctx: Context): KeyboardTheme {
        val cfg = liveKeyStyleConfig(ctx)
        val baseTitle = cfg.activeWallpaperTitle.ifBlank { "Live Video" }
        val keyAlpha = (cfg.keyAlphaPct / 100f * 255f).toInt().coerceIn(20, 245)
        val fnAlpha = (keyAlpha + 28).coerceAtMost(248)
        val keyFill = withAlpha(cfg.keyTintColor, keyAlpha)
        val fnTint = mixColor(cfg.keyTintColor, 0xFF000000.toInt(), 0.25f)
        val fnFill = withAlpha(fnTint, fnAlpha)
        val borderAlpha = when (cfg.preset) {
            LiveKeyPreset.NEON -> 235
            LiveKeyPreset.TRANSPARENT -> 195
            LiveKeyPreset.GLASS -> 150
            LiveKeyPreset.THREED -> 130
        }
        val borderCol = if (cfg.borderDp <= 0.05f) 0 else withAlpha(cfg.borderColor, borderAlpha)
        val shadowCol = withAlpha(mixColor(cfg.keyTintColor, 0xFF000000.toInt(), 0.7f), 205)
        val pressCol = withAlpha(cfg.accentColor, 155)
        val popupCol = withAlpha(mixColor(cfg.keyTintColor, 0xFF141620.toInt(), 0.35f), 245)
        val isLightText = (((cfg.textColor shr 16) and 0xFF) + ((cfg.textColor shr 8) and 0xFF) + (cfg.textColor and 0xFF)) > 360
        val hintCol = withAlpha(cfg.textColor, if (isLightText) 185 else 160)
        val effectKind = when (cfg.preset) {
            LiveKeyPreset.NEON -> KeyEffects.Kind.NEON_PULSE
            LiveKeyPreset.GLASS, LiveKeyPreset.TRANSPARENT -> KeyEffects.Kind.RIPPLE
            LiveKeyPreset.THREED -> KeyEffects.Kind.STAR_SPARK
        }

        return KeyboardTheme(
            id = Themes.LIVE_VIDEO_ID,
            name = baseTitle.take(18),
            emoji = "🎬",
            style = cfg.preset.keyStyle,
            dark = true,
            bg = c(0x000B0D14),
            key = keyFill,
            fn = fnFill,
            shadow = shadowCol,
            text = cfg.textColor,
            hint = hintCol,
            press = pressCol,
            accent = cfg.accentColor,
            popup = popupCol,
            onAccent = c(0xFFFFFFFF),
            border = borderCol,
            borderDp = cfg.borderDp,
            radiusDp = cfg.radiusDp,
            shadowDp = cfg.shadowDp,
            usesLiveVideo = true,
            bgDimPct = cfg.bgDimPct,
            pill = keyFill,
            pillStroke = borderCol,
            badgeBg = withAlpha(mixColor(0xFF0B0E18.toInt(), cfg.accentColor, 0.25f), 200),
            badgeStroke = cfg.accentColor,
            badgeText = mixColor(cfg.accentColor, 0xFFFFFFFF.toInt(), 0.55f),
            actionBg = fnFill,
            effect = effectKind,
        )
    }

    fun activePhotoWallpaperId(ctx: Context): String? =
        prefs(ctx).getString(KEY_PHOTO_WP_ID, null)?.takeIf { it.isNotBlank() }

    fun activePhotoWallpaperTitle(ctx: Context): String =
        prefs(ctx).getString(KEY_PHOTO_WP_TITLE, "") ?: ""

    fun hasStyledPhotoTheme(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_PHOTO_STYLED, false)

    fun clearPhotoWallpaperMeta(ctx: Context) {
        prefs(ctx).edit()
            .remove(KEY_PHOTO_WP_ID)
            .remove(KEY_PHOTO_WP_TITLE)
            .putBoolean(KEY_PHOTO_STYLED, false)
            .apply()
    }

    fun photoKeyStyleConfig(ctx: Context): LiveKeyStyleConfig {
        val p = prefs(ctx)
        val preset = LiveKeyPreset.fromId(p.getString(KEY_PHOTO_PRESET, LiveKeyPreset.GLASS.id))
        return LiveKeyStyleConfig(
            activeWallpaperId = p.getString(KEY_PHOTO_WP_ID, "") ?: "",
            activeWallpaperTitle = p.getString(KEY_PHOTO_WP_TITLE, "") ?: "",
            preset = preset,
            keyAlphaPct = imageAlpha(ctx),
            bgDimPct = imageDim(ctx),
            borderDp = preset.defaultBorderDp,
            shadowDp = preset.defaultShadowDp,
            radiusDp = preset.defaultRadiusDp,
            keyTintColor = p.getInt(KEY_PHOTO_KEY_COLOR, 0xFF141724.toInt()),
            accentColor = p.getInt(KEY_PHOTO_ACCENT_COLOR, 0xFF26A69A.toInt()),
            borderColor = p.getInt(KEY_PHOTO_BORDER_COLOR, 0xFFFFFFFF.toInt()),
            textColor = p.getInt(KEY_PHOTO_TEXT_COLOR, 0xFFFFFFFF.toInt()),
            autoMatched = true,
        )
    }

    fun applyPhotoWallpaperPreset(ctx: Context, preset: LiveKeyPreset) {
        prefs(ctx).edit()
            .putBoolean(KEY_PHOTO_STYLED, true)
            .putString(KEY_PHOTO_PRESET, preset.id)
            .apply()
        setImageAlpha(ctx, preset.defaultAlpha.coerceIn(MIN_ALPHA, MAX_ALPHA))
        setImageDim(ctx, preset.defaultDim.coerceIn(0, 70))
        AppAppearancePrefs.onThemeOrEmoChanged(ctx)
    }

    fun applyPhotoWallpaperSuggestion(ctx: Context, item: PhotoWallpaperItem) {
        val preset = item.recommendedPreset
        prefs(ctx).edit()
            .putString(KEY_PHOTO_WP_ID, item.id)
            .putString(KEY_PHOTO_WP_TITLE, item.title)
            .putBoolean(KEY_PHOTO_STYLED, true)
            .putString(KEY_PHOTO_PRESET, preset.id)
            .putInt(KEY_PHOTO_KEY_COLOR, item.keyTintColor)
            .putInt(KEY_PHOTO_ACCENT_COLOR, item.accentColor)
            .putInt(KEY_PHOTO_BORDER_COLOR, item.borderColor)
            .putInt(KEY_PHOTO_TEXT_COLOR, item.keyTextColor)
            .apply()
        setImageAlpha(ctx, item.recommendedKeyOpacity.coerceIn(MIN_ALPHA, MAX_ALPHA))
        setImageDim(ctx, item.recommendedDimOpacity.coerceIn(0, 70))
        AppAppearancePrefs.onThemeOrEmoChanged(ctx)
    }

    fun buildCustomPhotoTheme(ctx: Context): KeyboardTheme {
        val cfg = photoKeyStyleConfig(ctx)
        val baseTitle = cfg.activeWallpaperTitle.ifBlank { "My Photo" }
        val keyAlpha = (imageAlpha(ctx) / 100f * 255f).toInt().coerceIn(28, 240)
        val fnAlpha = (keyAlpha + 28).coerceAtMost(248)
        val keyFill = withAlpha(cfg.keyTintColor, keyAlpha)
        val fnTint = mixColor(cfg.keyTintColor, 0xFF000000.toInt(), 0.25f)
        val fnFill = withAlpha(fnTint, fnAlpha)
        val borderAlpha = when (cfg.preset) {
            LiveKeyPreset.NEON -> 235
            LiveKeyPreset.TRANSPARENT -> 195
            LiveKeyPreset.GLASS -> 150
            LiveKeyPreset.THREED -> 130
        }
        val borderCol = if (cfg.borderDp <= 0.05f) 0 else withAlpha(cfg.borderColor, borderAlpha)
        val shadowCol = withAlpha(mixColor(cfg.keyTintColor, 0xFF000000.toInt(), 0.7f), 205)
        val pressCol = withAlpha(cfg.accentColor, 165)
        val popupCol = withAlpha(mixColor(cfg.keyTintColor, 0xFF141620.toInt(), 0.35f), 245)
        val isLightText = (((cfg.textColor shr 16) and 0xFF) + ((cfg.textColor shr 8) and 0xFF) + (cfg.textColor and 0xFF)) > 360
        val hintCol = withAlpha(cfg.textColor, if (isLightText) 190 else 165)
        val effectKind = when (cfg.preset) {
            LiveKeyPreset.NEON -> KeyEffects.Kind.NEON_PULSE
            LiveKeyPreset.GLASS, LiveKeyPreset.TRANSPARENT -> KeyEffects.Kind.RIPPLE
            LiveKeyPreset.THREED -> KeyEffects.Kind.STAR_SPARK
        }

        return KeyboardTheme(
            id = Themes.CUSTOM_ID,
            name = baseTitle.take(18),
            emoji = "🖼️",
            style = cfg.preset.keyStyle,
            dark = true,
            bg = c(0xFF141620),
            key = keyFill,
            fn = fnFill,
            shadow = shadowCol,
            text = cfg.textColor,
            hint = hintCol,
            press = pressCol,
            accent = cfg.accentColor,
            popup = popupCol,
            onAccent = c(0xFFFFFFFF),
            border = borderCol,
            borderDp = cfg.borderDp,
            radiusDp = cfg.radiusDp,
            shadowDp = cfg.shadowDp,
            usesImage = true,
            usesLiveVideo = false,
            bgDimPct = imageDim(ctx),
            pill = keyFill,
            pillStroke = borderCol,
            badgeBg = withAlpha(mixColor(0xFF0B0E18.toInt(), cfg.accentColor, 0.25f), 200),
            badgeStroke = cfg.accentColor,
            badgeText = mixColor(cfg.accentColor, 0xFFFFFFFF.toInt(), 0.55f),
            actionBg = fnFill,
            effect = effectKind,
        )
    }

    /** বর্তমান theme। অটো-সুইচার চালু থাকলে সেটার থিম, নইলে ম্যানুয়াল/System। */
    fun resolve(ctx: Context): KeyboardTheme {
        val autoId = ThemeAutoSwitcher.resolveThemeId(ctx)
        if (autoId != null) {
            Themes.byId(autoId, ctx)?.let { t ->
                if (t.usesLiveVideo) {
                    if (LiveWallpaperRepository.hasActiveDownloadedVideo(ctx)) return buildLiveVideoTheme(ctx)
                } else if (t.usesImage) {
                    if (hasCustomImage(ctx)) {
                        return if (hasStyledPhotoTheme(ctx)) buildCustomPhotoTheme(ctx) else t
                    }
                } else {
                    return t
                }
            }
        }
        val id = selectedId(ctx)
        if (id == Themes.AUTO_ID) {
            val night = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            return if (night) Themes.darkDefault else Themes.lightDefault
        }
        val t = Themes.byId(id, ctx) ?: return Themes.lightDefault
        // ছবি না থাকলে My Photo theme-এর বদলে default
        if (t.usesImage) {
            if (!hasCustomImage(ctx)) return Themes.darkDefault
            return if (hasStyledPhotoTheme(ctx)) buildCustomPhotoTheme(ctx) else t
        }
        if (t.usesLiveVideo) {
            return if (LiveWallpaperRepository.hasActiveDownloadedVideo(ctx)) {
                buildLiveVideoTheme(ctx)
            } else {
                Themes.darkDefault
            }
        }
        return t
    }

    /** বর্তমানে সক্রিয় AI থিমের পুরো কনফিগ (ওয়ালপেপার, লেআউট, প্রম্পট), যদি কোনো AI থিম সক্রিয় থাকে। */
    fun resolveAiSpec(ctx: Context): AiGeneratedTheme? {
        val autoId = ThemeAutoSwitcher.resolveThemeId(ctx)
        val activeId = autoId ?: selectedId(ctx)
        return if (Themes.isAiThemeId(activeId)) AiThemeStore.byId(ctx, activeId) else null
    }

    /** Active theme EMO হলে তার চরিত্র, নইলে AI থিমের paired EMO বা সর্বশেষ সংরক্ষিত EMO চরিত্র। */
    fun resolveActiveEmoForm(ctx: Context): com.emokeys.app.robot.EmoForm {
        val t = resolve(ctx)
        return Themes.emoFormForTheme(t.id)
            ?: resolveAiSpec(ctx)?.pairedEmoForm
            ?: AssistantPrefs.emoForm(ctx)
    }

    private val assetCache = HashMap<String, Bitmap>()

    /** ThemeAssets-এর base64 ছবি decode করে (একবারই, তারপর cache থেকে)। */
    fun assetBitmap(name: String): Bitmap? = synchronized(assetCache) {
        assetCache[name] ?: try {
            val b64 = ThemeAssets.get(name) ?: return null
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { assetCache[name] = it }
        } catch (e: Exception) {
            null
        }
    }

    private fun customFile(ctx: Context) = File(ctx.filesDir, CUSTOM_FILE)

    fun hasCustomImage(ctx: Context): Boolean = customFile(ctx).exists()

    fun customImageStamp(ctx: Context): Long = customFile(ctx).let { if (it.exists()) it.lastModified() else 0L }

    /** Gallery থেকে নেওয়া ছবি ছোট করে app-এর নিজস্ব folder-এ রাখে (max ১২৮০px)। */
    fun saveCustomImage(ctx: Context, uri: Uri): Boolean {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > 2000) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return false

            val longest = max(raw.width, raw.height)
            val bmp = if (longest > 1280) {
                val s = 1280f / longest
                Bitmap.createScaledBitmap(raw, (raw.width * s).toInt().coerceAtLeast(1), (raw.height * s).toInt().coerceAtLeast(1), true)
                    .also { if (it !== raw) raw.recycle() }
            } else raw

            customFile(ctx).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            bmp.recycle()
            clearPhotoWallpaperMeta(ctx)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun saveCustomImageFile(ctx: Context, srcFile: File): Boolean {
        return try {
            if (!srcFile.exists() || srcFile.length() < 32L) return false
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(srcFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                srcFile.copyTo(customFile(ctx), overwrite = true)
                customFile(ctx).setLastModified(System.currentTimeMillis())
                return true
            }
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > 2000) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = BitmapFactory.decodeFile(srcFile.absolutePath, opts) ?: return false
            val longest = max(raw.width, raw.height)
            val bmp = if (longest > 1280) {
                val s = 1280f / longest
                Bitmap.createScaledBitmap(raw, (raw.width * s).toInt().coerceAtLeast(1), (raw.height * s).toInt().coerceAtLeast(1), true)
                    .also { if (it !== raw) raw.recycle() }
            } else raw

            customFile(ctx).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            bmp.recycle()
            customFile(ctx).setLastModified(System.currentTimeMillis())
            true
        } catch (_: Exception) {
            false
        }
    }

    fun clearCustomImage(ctx: Context) {
        customFile(ctx).delete()
    }

    fun loadCustomImage(ctx: Context): Bitmap? {
        val f = customFile(ctx)
        if (!f.exists()) return null
        return try {
            BitmapFactory.decodeFile(f.absolutePath)
        } catch (e: Exception) {
            null
        }
    }
}
