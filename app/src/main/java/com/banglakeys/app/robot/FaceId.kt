package com.banglakeys.app.robot

import com.banglakeys.app.AppLocale

/**
 * EMO রোবটের ৩২টি এক্সপ্রেশন:
 * - প্রথম ১২টি: ক্লাসিক চোখ-স্টাইল (Anki Vector / EMO Reference 1)
 * - পরের ২০টি: মাল্টিপল এক্সপ্রেসিভ মুখ-চোখ-অশ্রু-ব্লাশ রিঅ্যাকশন (Reference 2)
 *
 * [tag]: p=positive, n=negative, u=neutral, f=fun, r=rare, s=sleep
 */
enum class FaceId(val en: String, val bn: String, val tag: Char) {
    // Classic 12
    SMILE("Smile", "হাসি", 'p'),
    NORMAL("Normal", "স্বাভাবিক", 'u'),
    SLY("Sly", "চালাক", 'f'),
    ANGRY("Angry", "রাগ", 'n'),
    CURIOUS("Curious", "কৌতূহলী", 'u'),
    CALM("Calm", "শান্ত", 'u'),
    REST("Resting", "বিশ্রাম", 's'),
    JOY("Joy", "আনন্দ", 'p'),
    SQUEEZE("Squeeze", "চোখ বন্ধ", 'n'),
    DIZZY("Dizzy", "মাথা ঘোরা", 'r'),
    STARE("Stare", "তাকিয়ে আছে", 'u'),
    MEH("Meh", "মেহ্‌", 'n'),

    // Expressive 20
    PLEAD("Plead", "অনুনয়", 'n'),
    SMUG("Smug", "দুষ্টুমি", 'f'),
    SWIRL("Swirl", "চক্কর", 'r'),
    MISCHIEF("Mischief", "দুষ্টু হাসি", 'f'),
    WINK("Wink", "চোখ মারা", 'p'),
    SWEAT("Sweat", "হতাশ", 'n'),
    FURIOUS("Furious", "প্রচণ্ড রাগ", 'n'),
    CRY_RIVER("Crying", "ঝরঝর কান্না", 'n'),
    HYPED("Hyped", "উত্তেজিত", 'p'),
    HMPH("Hmph", "অভিমান", 'n'),
    GRUMPY("Grumpy", "গোমড়া", 'n'),
    UWU("UwU", "কিউট", 'f'),
    GIGGLE("Giggle", "খিলখিল হাসি", 'p'),
    SHOCKED("Shocked", "অবাক", 'r'),
    NERVOUS("Nervous", "নার্ভাস", 'n'),
    KISS_SHY("Shy Kiss", "চুমু", 'p'),
    SHOUT("Shout", "চিৎকার", 'n'),
    WINK_KISS("Wink Kiss", "ফ্লাইং কিস", 'p'),
    BORED("Bored", "বিরক্ত", 'n'),
    BEAMING("Beaming", "প্রাণখোলা হাসি", 'p'),

    // Retro Toon & Music 8 (Reference 3 + Dances)
    PIE_WINK("Pie Wink", "পাই উইঙ্ক", 'f'),
    PIE_GLARE("Fierce Glare", "কড়া চাহনি", 'n'),
    HALF_LID("Half Lid", "ঢুলুঢুলু", 'u'),
    STUNNED_SLITS("Stunned Slits", "থতমত", 'r'),
    TALL_TOON("Tall Toon", "কার্টুন চোখ", 'f'),
    DJ_VIBE("DJ Vibe", "ডিজে ভাইব", 'p'),
    ROCK_STAR("Rock Star", "রক স্টার", 'p'),
    SING_LA("Singing", "গান গাইছে", 'p');

    fun label(isBn: Boolean = AppLocale.isCurrentBangla): String = if (isBn) bn else en

    val isExpressive: Boolean
        get() = ordinal >= 12

    companion object {
        val CLASSIC_12: List<FaceId> get() = entries.subList(0, 12)
        val EXPRESSIVE_20: List<FaceId> get() = entries.subList(12, 32)
        val TOON_EXTRA: List<FaceId> get() = entries.subList(32, entries.size)
    }
}
