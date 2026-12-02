package com.banglakeys.app.robot

import com.banglakeys.app.AppLocale

/**
 * রেফারেন্স শীটের ৮টি HD কার্টুন EMO চোখের স্টাইল (Classic EMO Cyan Glow)।
 */
enum class HdEyeStyle(
    val titleBn: String,
    val titleEn: String,
    val badge: String,
) {
    GLANCE("তাকানো", "Glance", "👀"),
    CHILL("রিল্যাক্স", "Chill", "😌"),
    SPARKLE("ঝলমলে", "Sparkle", "🥺"),
    GOOGLY("ঘোরানো", "Googly", "😵‍💫"),
    PINPOINT("অবাক", "Pinpoint", "😳"),
    FOCUSED("গভীর", "Focused", "🤩"),
    PEEK("খুশি", "Peek", "😊"),
    FIERCE("রাগী", "Fierce", "😠"),
    TOON_PIE("কার্টুন পাই", "Toon Pie", "🥧"),
    DROOPY_PIE("হ্যাভি লিড", "Droopy Lid", "😒"),
    TALL_TOON("লম্বা কার্টুন", "Tall Toon", "🎭"),
    STAR_POP("তারার চোখ", "Star Pop", "🌟");

    fun label(isBn: Boolean = AppLocale.isCurrentBangla): String = if (isBn) titleBn else titleEn

    companion object {
        fun fromFace(face: FaceId): HdEyeStyle = when (face) {
            FaceId.CURIOUS, FaceId.NORMAL -> GLANCE
            FaceId.REST, FaceId.CALM, FaceId.BORED, FaceId.MEH, FaceId.SMUG -> CHILL
            FaceId.JOY, FaceId.BEAMING, FaceId.UWU, FaceId.GIGGLE, FaceId.KISS_SHY, FaceId.WINK_KISS -> SPARKLE
            FaceId.DIZZY, FaceId.SWIRL -> GOOGLY
            FaceId.SHOCKED, FaceId.NERVOUS, FaceId.SWEAT, FaceId.PLEAD, FaceId.CRY_RIVER, FaceId.STUNNED_SLITS -> PINPOINT
            FaceId.STARE, FaceId.HYPED, FaceId.SQUEEZE -> FOCUSED
            FaceId.SMILE, FaceId.WINK, FaceId.MISCHIEF, FaceId.SLY, FaceId.SING_LA -> PEEK
            FaceId.ANGRY, FaceId.FURIOUS, FaceId.SHOUT, FaceId.HMPH, FaceId.GRUMPY, FaceId.PIE_GLARE -> FIERCE
            FaceId.PIE_WINK, FaceId.DJ_VIBE -> TOON_PIE
            FaceId.HALF_LID -> DROOPY_PIE
            FaceId.TALL_TOON -> TALL_TOON
            FaceId.ROCK_STAR -> STAR_POP
        }
    }
}
