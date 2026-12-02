package com.banglakeys.app.robot

import com.banglakeys.app.AppLocale

/**
 * ফুল-বডি EMO রোবটের দুটি সুইচযোগ্য থিম/স্কিন:
 * - [LAVENDER_3D]: নরম প্যাস্টেল বেগুনি 3D চাবি বডি + ক্রিম ভিসর + গ্লসি ডার্ক চোখ
 * - [CLASSIC_CYAN]: অবসিডিয়ান ডার্ক চ্যাসিস + নিয়ন সায়ান গ্লো + HD সায়ান চোখ
 */
enum class RobotBodySkin(
    val titleBn: String,
    val titleEn: String,
    val badge: String,
    val bodyHighlight: Int,
    val bodyCore: Int,
    val bodyShadow: Int,
    val bodyRim: Int,
    val limbCore: Int,
    val limbShadow: Int,
    val visorTop: Int,
    val visorBottom: Int,
    val visorOutline: Int,
    val eyeAccent: Int,
    val blushColor: Int,
    val motionLineColor: Int,
    val shadowColor: Int,
    val isLightVisor: Boolean,
) {
    LAVENDER_3D(
        titleBn = "ল্যাভেন্ডার 3D",
        titleEn = "Lavender",
        badge = "💜",
        bodyHighlight = 0xFFE3D0FF.toInt(),
        bodyCore = 0xFFC5A3FF.toInt(),
        bodyShadow = 0xFF9167DB.toInt(),
        bodyRim = 0xFFF3EAFF.toInt(),
        limbCore = 0xFFCCAFFF.toInt(),
        limbShadow = 0xFF8C62D4.toInt(),
        visorTop = 0xFFFFFBF4.toInt(),
        visorBottom = 0xFFF7EBDD.toInt(),
        visorOutline = 0xFFE4D0F7.toInt(),
        eyeAccent = 0xFF231B2E.toInt(),
        blushColor = 0xFFFF96AC.toInt(),
        motionLineColor = 0xFFB892FF.toInt(),
        shadowColor = 0x3A6E4CA8,
        isLightVisor = true,
    ),
    CLASSIC_CYAN(
        titleBn = "ক্লাসিক সায়ান",
        titleEn = "Cyan",
        badge = "🩵",
        bodyHighlight = 0xFF1C2C42.toInt(),
        bodyCore = 0xFF101927.toInt(),
        bodyShadow = 0xFF070C14.toInt(),
        bodyRim = 0xFF36D1FF.toInt(),
        limbCore = 0xFF142133.toInt(),
        limbShadow = 0xFF080E18.toInt(),
        visorTop = 0xFF0B131E.toInt(),
        visorBottom = 0xFF050A11.toInt(),
        visorOutline = 0x9936D1FF.toInt(),
        eyeAccent = 0xFF36D1FF.toInt(),
        blushColor = 0xFFFF6B9C.toInt(),
        motionLineColor = 0xFF66E2FF.toInt(),
        shadowColor = 0x55001622,
        isLightVisor = false,
    ),
    SLIME_BLUE(
        titleBn = "ইমো স্লাইম V4",
        titleEn = "Slime V4",
        badge = "💧",
        bodyHighlight = 0xFFD9F3FF.toInt(),
        bodyCore = 0xFF83CAFD.toInt(),
        bodyShadow = 0xFF4399DF.toInt(),
        bodyRim = 0xFFFFFFFF.toInt(),
        limbCore = 0xFF83CAFD.toInt(),
        limbShadow = 0xFF3D8FD6.toInt(),
        visorTop = 0xFF79C5FC.toInt(),
        visorBottom = 0xFF479CE2.toInt(),
        visorOutline = 0xFFFFFFFF.toInt(),
        eyeAccent = 0xFF090D14.toInt(),
        blushColor = 0xFFFF88B5.toInt(),
        motionLineColor = 0xFFAEE4FF.toInt(),
        shadowColor = 0xAA03070D.toInt(),
        isLightVisor = false,
    );

    fun label(isBn: Boolean = AppLocale.isCurrentBangla): String = if (isBn) titleBn else titleEn

    fun toggled(): RobotBodySkin = when (this) {
        LAVENDER_3D -> CLASSIC_CYAN
        CLASSIC_CYAN -> SLIME_BLUE
        SLIME_BLUE -> LAVENDER_3D
    }
}

/**
 * EMO কিবোর্ড ও রোবটের ৪টি পূর্ণাঙ্গ রূপ (প্রত্যেকটির নিজস্ব ডেডিকেটেড থিম):
 * - [PURPLE_BODY]: ৩ডি ল্যাভেন্ডার ফুল-বডি কিউট রোবট (`emo_purple`)
 * - [BLUE_BODY]: ৩ডি সাইবার ব্লু/সায়ান ফুল-বডি রোবট (`emo_blue`)
 * - [OLD_FACE]: ক্লাসিক বড় গ্লোয়িং সায়ান ভিসর ফেস (`emo_robo`)
 * - [SLIME_V4]: ক্লাসিক গ্লসি স্কাই-ব্লু EMO স্লাইম V4 (`emo_slime`)
 */
enum class EmoForm(
    val titleBn: String,
    val titleEn: String,
    val badge: String,
    val bodySkin: RobotBodySkin,
    val themeId: String,
) {
    PURPLE_BODY("পার্পল ইমো", "Purple EMO", "💜", RobotBodySkin.LAVENDER_3D, "emo_purple"),
    BLUE_BODY("ব্লু ইমো", "Blue EMO", "🩵", RobotBodySkin.CLASSIC_CYAN, "emo_blue"),
    OLD_FACE("ওল্ড রোবো ইমো", "Old Robo EMO", "🤖", RobotBodySkin.CLASSIC_CYAN, "emo_robo"),
    SLIME_V4("ইমো স্লাইম V4", "EMO Slime V4", "💧", RobotBodySkin.SLIME_BLUE, "emo_slime");

    fun label(isBn: Boolean = AppLocale.isCurrentBangla): String = if (isBn) titleBn else titleEn

    val isFullBody: Boolean
        get() = this == PURPLE_BODY || this == BLUE_BODY

    val isSlime: Boolean
        get() = this == SLIME_V4

    fun next(): EmoForm {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}
