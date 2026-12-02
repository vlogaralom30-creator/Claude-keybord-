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
 * প্রতিটি EMO চরিত্রের নিজস্ব স্বভাব, প্রিয় প্রপ, ইফেক্ট ও অটোনোমাস ব্রেইন পার্সোনালিটি।
 */
enum class EmoPersonality(
    val titleBn: String,
    val titleEn: String,
    val preferredProp: EmoProp,
    val signatureEffect: BodyEffect,
    val restlessnessMultiplier: Float,
    val autoPropBoost: Float,
    val favoriteMoods: List<FaceId>,
    val idleThoughtsEn: List<String>,
    val idleThoughtsBn: List<String>,
) {
    DREAMY_PURPLE(
        titleBn = "স্বপ্নীল ও আদুরে",
        titleEn = "Dreamy & Cozy",
        preferredProp = EmoProp.HEADPHONES,
        signatureEffect = BodyEffect.SPARKLES,
        restlessnessMultiplier = 0.95f,
        autoPropBoost = 0.04f,
        favoriteMoods = listOf(FaceId.UWU, FaceId.CALM, FaceId.BEAMING, FaceId.SMILE),
        idleThoughtsEn = listOf("Chilling on soft vibes~ 💜", "Feeling cozy here ✨"),
        idleThoughtsBn = listOf("নরম মিষ্টি ভাইব চলছে~ 💜", "বেশ আরাম লাগছে ✨"),
    ),
    TECH_BLUE(
        titleBn = "সাইবার কৌতূহলী",
        titleEn = "Cyber Curious",
        preferredProp = EmoProp.GUITAR,
        signatureEffect = BodyEffect.SPARKLES,
        restlessnessMultiplier = 1.05f,
        autoPropBoost = 0.05f,
        favoriteMoods = listOf(FaceId.CURIOUS, FaceId.HYPED, FaceId.WINK, FaceId.NORMAL),
        idleThoughtsEn = listOf("Ready to jam or type! ⚡", "Systems sparkling 🩵"),
        idleThoughtsBn = listOf("টাইপ আর গানের জন্য রেডি! ⚡", "সব দারুণ চলছে 🩵"),
    ),
    RETRO_ROBO(
        titleBn = "ক্লাসিক রোবো",
        titleEn = "Classic Retro",
        preferredProp = EmoProp.MIC,
        signatureEffect = BodyEffect.SPARKLES,
        restlessnessMultiplier = 0.90f,
        autoPropBoost = 0.03f,
        favoriteMoods = listOf(FaceId.STARE, FaceId.PIE_WINK, FaceId.NORMAL, FaceId.SMILE),
        idleThoughtsEn = listOf("Beep-boop! Good day 🤖", "Classic visor online ✨"),
        idleThoughtsBn = listOf("বিপ-বুপ! দারুণ দিন 🤖", "ক্লাসিক ভিসর অ্যাক্টিভ ✨"),
    ),
    BOUNCY_SLIME(
        titleBn = "উচ্ছল স্লাইম",
        titleEn = "Bouncy Slime",
        preferredProp = EmoProp.HEADPHONES,
        signatureEffect = BodyEffect.HEARTS,
        restlessnessMultiplier = 1.25f,
        autoPropBoost = 0.06f,
        favoriteMoods = listOf(FaceId.GIGGLE, FaceId.BEAMING, FaceId.UWU, FaceId.HYPED),
        idleThoughtsEn = listOf("Boing boing! Wanna bounce? 💧", "Squishy happy mood! ✨"),
        idleThoughtsBn = listOf("বয়িং বয়িং! একটু লাফাবো? 💧", "নরম স্কুইশি মুড! ✨"),
    ),
    COSMIC_NUMI(
        titleBn = "মহাজাগতিক নুমি",
        titleEn = "Cosmic Stargazer",
        preferredProp = EmoProp.HEADPHONES,
        signatureEffect = BodyEffect.STAR_BURST,
        restlessnessMultiplier = 1.08f,
        autoPropBoost = 0.07f,
        favoriteMoods = listOf(FaceId.TALL_TOON, FaceId.CURIOUS, FaceId.BEAMING, FaceId.GIGGLE),
        idleThoughtsEn = listOf("Counting tiny floating stars ✨", "Orbiting good vibes 🪐"),
        idleThoughtsBn = listOf("আকাশের ছোট তারা গুনছি ✨", "ভালো ভাইবের কক্ষপথে ঘুরছি 🪐"),
    ),
    FUTURISTIC_EVE(
        titleBn = "ফিউচারিস্টিক ইভ",
        titleEn = "Sleek Explorer",
        preferredProp = EmoProp.HEADPHONES,
        signatureEffect = BodyEffect.HOLO_SCAN,
        restlessnessMultiplier = 1.15f,
        autoPropBoost = 0.05f,
        favoriteMoods = listOf(FaceId.CURIOUS, FaceId.CALM, FaceId.HYPED, FaceId.WINK),
        idleThoughtsEn = listOf("Scanning peaceful energy 🔍", "Hover thrusters steady 🛸"),
        idleThoughtsBn = listOf("চারপাশে শান্ত এনার্জি স্ক্যান করছি 🔍", "হোভার থ্রাস্টার তৈরি 🛸"),
    ),
    PLAYFUL_ZUKI(
        titleBn = "চঞ্চল ফক্স রকার",
        titleEn = "Playful Fox Rocker",
        preferredProp = EmoProp.GUITAR,
        signatureEffect = BodyEffect.FOX_EMBERS,
        restlessnessMultiplier = 1.35f,
        autoPropBoost = 0.12f,
        favoriteMoods = listOf(FaceId.ROCK_STAR, FaceId.HYPED, FaceId.GIGGLE, FaceId.MISCHIEF),
        idleThoughtsEn = listOf("Tail wagging for a rock solo! 🦊", "Let's spark up the keys! 🔥"),
        idleThoughtsBn = listOf("গিটার সোলোর জন্য লেজ নাড়ছি! 🦊", "চলো কিবোর্ড জমিয়ে দিই! 🔥"),
    ),
    COZY_GHOSTIE(
        titleBn = "মিষ্টি লাজুক ঘোস্ট",
        titleEn = "Cozy Pastel Spirit",
        preferredProp = EmoProp.MIC,
        signatureEffect = BodyEffect.MIST_HEARTS,
        restlessnessMultiplier = 0.78f,
        autoPropBoost = 0.04f,
        favoriteMoods = listOf(FaceId.UWU, FaceId.KISS_SHY, FaceId.CALM, FaceId.PLEAD),
        idleThoughtsEn = listOf("Floating softly near you… 👻", "Sending lavender hugs 💜"),
        idleThoughtsBn = listOf("তোমার পাশেই চুপচাপ ভাসছি… 👻", "মিষ্টি ল্যাভেন্ডার আলিঙ্গন 💜"),
    ),
    CHEERFUL_CLOUDIE(
        titleBn = "উচ্ছল মেঘের বন্ধু",
        titleEn = "Sunny Daydreamer",
        preferredProp = EmoProp.MIC,
        signatureEffect = BodyEffect.CLOUD_PUFFS,
        restlessnessMultiplier = 1.12f,
        autoPropBoost = 0.08f,
        favoriteMoods = listOf(FaceId.BEAMING, FaceId.JOY, FaceId.SING_LA, FaceId.SMILE),
        idleThoughtsEn = listOf("Drifting on a sunny breeze ☁️", "Fluffy cloud karaoke time! 🌈"),
        idleThoughtsBn = listOf("মিষ্টি রোদের বাতাসে ভাসছি ☁️", "তুলতুলে মেঘে গান গাইছি! 🌈"),
    );

    fun label(isBn: Boolean = AppLocale.isCurrentBangla): String = if (isBn) titleBn else titleEn
}

/**
 * EMO কিবোর্ড ও রোবটের ৯টি পূর্ণাঙ্গ রূপ (প্রত্যেকটির নিজস্ব ডেডিকেটেড থিম, রঙ ও ব্রেইন পার্সোনালিটি)।
 */
enum class EmoForm(
    val titleBn: String,
    val titleEn: String,
    val badge: String,
    val bodySkin: RobotBodySkin,
    val themeId: String,
    val personality: EmoPersonality,
    val accentHex: Int,
    val isLightTheme: Boolean = false,
) {
    PURPLE_BODY(
        titleBn = "পার্পল ইমো",
        titleEn = "Purple EMO",
        badge = "💜",
        bodySkin = RobotBodySkin.LAVENDER_3D,
        themeId = "emo_purple",
        personality = EmoPersonality.DREAMY_PURPLE,
        accentHex = 0xFFC4A1FF.toInt(),
    ),
    BLUE_BODY(
        titleBn = "ব্লু ইমো",
        titleEn = "Blue EMO",
        badge = "🩵",
        bodySkin = RobotBodySkin.CLASSIC_CYAN,
        themeId = "emo_blue",
        personality = EmoPersonality.TECH_BLUE,
        accentHex = 0xFF36D1FF.toInt(),
    ),
    OLD_FACE(
        titleBn = "ওল্ড রোবো ইমো",
        titleEn = "Old Robo EMO",
        badge = "🤖",
        bodySkin = RobotBodySkin.CLASSIC_CYAN,
        themeId = "emo_robo",
        personality = EmoPersonality.RETRO_ROBO,
        accentHex = 0xFF28E0FF.toInt(),
    ),
    SLIME_V4(
        titleBn = "ইমো স্লাইম V4",
        titleEn = "EMO Slime V4",
        badge = "💧",
        bodySkin = RobotBodySkin.SLIME_BLUE,
        themeId = "emo_slime",
        personality = EmoPersonality.BOUNCY_SLIME,
        accentHex = 0xFF79C4FF.toInt(),
    ),
    NUMI_ORB(
        titleBn = "নুমি স্টার",
        titleEn = "Numi Star",
        badge = "🪐",
        bodySkin = RobotBodySkin.LAVENDER_3D,
        themeId = "emo_numi",
        personality = EmoPersonality.COSMIC_NUMI,
        accentHex = 0xFFA27BFF.toInt(),
    ),
    EVE_PEARL(
        titleBn = "ইভ পার্ল",
        titleEn = "Eve Pearl",
        badge = "🛸",
        bodySkin = RobotBodySkin.CLASSIC_CYAN,
        themeId = "emo_eve",
        personality = EmoPersonality.FUTURISTIC_EVE,
        accentHex = 0xFF38E8FF.toInt(),
    ),
    ZUKI_FOX(
        titleBn = "জুকি ফক্স",
        titleEn = "Zuki Fox",
        badge = "🦊",
        bodySkin = RobotBodySkin.CLASSIC_CYAN,
        themeId = "emo_zuki",
        personality = EmoPersonality.PLAYFUL_ZUKI,
        accentHex = 0xFFFF7A26.toInt(),
    ),
    GHOSTIE_PUFF(
        titleBn = "ঘোস্টি পাফ",
        titleEn = "Ghostie Puff",
        badge = "👻",
        bodySkin = RobotBodySkin.LAVENDER_3D,
        themeId = "emo_ghostie",
        personality = EmoPersonality.COZY_GHOSTIE,
        accentHex = 0xFF7C4DFF.toInt(),
        isLightTheme = true,
    ),
    CLOUDIE_SKY(
        titleBn = "ক্লাউডি স্কাই",
        titleEn = "Cloudie Sky",
        badge = "☁️",
        bodySkin = RobotBodySkin.SLIME_BLUE,
        themeId = "emo_cloudie",
        personality = EmoPersonality.CHEERFUL_CLOUDIE,
        accentHex = 0xFF1E88E5.toInt(),
        isLightTheme = true,
    );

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
