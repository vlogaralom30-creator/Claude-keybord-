package com.banglakeys.app.robot

/**
 * টাইপিং গতি (fast/slow), পরপর backspace চাপা, এবং বাংলা/ইংরেজি/ইমোজি মুড কীওয়ার্ড দেখে
 * [RobotEvent] তৈরি করে যাতে EMO কী-বোর্ড বাস্তবসম্মত প্রতিক্রিয়া দেখায়।
 */
class TypingMoodTracker {

    private var burstKeys = 0
    private var burstStartMs = 0L
    private var lastFastEmitMs = 0L

    private var backspaceBurst = 0
    private var lastBackspaceMs = 0L
    private var lastKeyMs = 0L

    fun onKeyTap(isBackspace: Boolean, nowMs: Long): RobotEvent? {
        if (isBackspace) {
            backspaceBurst = if (nowMs - lastBackspaceMs <= BACKSPACE_WINDOW_MS) backspaceBurst + 1 else 1
            lastBackspaceMs = nowMs
            lastKeyMs = nowMs
            if (backspaceBurst >= BACKSPACE_BURST_COUNT) {
                backspaceBurst = 0
                return RobotEvent.BackspaceBurst
            }
            return null
        }

        backspaceBurst = 0
        val prevKey = lastKeyMs
        lastKeyMs = nowMs

        if (nowMs - burstStartMs > FAST_WINDOW_MS) {
            burstStartMs = nowMs
            burstKeys = 1
        } else {
            burstKeys++
        }

        if (burstKeys >= FAST_KEY_THRESHOLD && nowMs - lastFastEmitMs >= FAST_COOLDOWN_MS) {
            lastFastEmitMs = nowMs
            burstKeys = 0
            return RobotEvent.TypingFast
        }

        if (prevKey > 0L && nowMs - prevKey in SLOW_MIN_GAP_MS..SLOW_MAX_GAP_MS &&
            nowMs - lastFastEmitMs >= FAST_COOLDOWN_MS
        ) {
            lastFastEmitMs = nowMs
            return RobotEvent.TypingSlow
        }
        return null
    }

    fun onWordCommitted(rawWord: String): RobotEvent? {
        val w = rawWord.trim().trimEnd('.', '।', '!', '?', ',', ';', ':').lowercase()
        if (w.isEmpty()) return null
        return when {
            w in LAUGH_KEYWORDS -> RobotEvent.KeywordLaugh
            w in KISS_KEYWORDS -> RobotEvent.KeywordKiss
            w in GUITAR_KEYWORDS -> RobotEvent.KeywordGuitar
            w in SING_KEYWORDS -> RobotEvent.KeywordSing
            w in MUSIC_KEYWORDS -> RobotEvent.KeywordMusic
            w in PARTY_KEYWORDS -> RobotEvent.KeywordParty
            w in COOL_KEYWORDS -> RobotEvent.KeywordCool
            w in DANCE_KEYWORDS -> RobotEvent.KeywordDance
            w in SLEEPY_KEYWORDS -> RobotEvent.KeywordSleepy
            w in SHOCK_KEYWORDS -> RobotEvent.KeywordShock
            w in CRY_KEYWORDS -> RobotEvent.KeywordCry
            w in CUTE_KEYWORDS -> RobotEvent.KeywordCute
            w in POSITIVE_KEYWORDS -> RobotEvent.KeywordLove
            w in ANGER_KEYWORDS -> RobotEvent.KeywordAnger
            else -> null
        }
    }

    fun reset() {
        burstKeys = 0
        burstStartMs = 0L
        lastFastEmitMs = 0L
        backspaceBurst = 0
        lastBackspaceMs = 0L
        lastKeyMs = 0L
    }

    companion object {
        private const val BACKSPACE_WINDOW_MS = 1_800L
        private const val BACKSPACE_BURST_COUNT = 4
        private const val FAST_WINDOW_MS = 1_800L
        private const val FAST_KEY_THRESHOLD = 8
        private const val FAST_COOLDOWN_MS = 6_000L
        private const val SLOW_MIN_GAP_MS = 2_800L
        private const val SLOW_MAX_GAP_MS = 7_500L

        private val LAUGH_KEYWORDS = setOf(
            "haha", "hahaha", "lol", "lmao", "rofl", "hehe", "hehehe", "xd",
            "হাহা", "হাহাহা", "হাসি", "খিলখিল", "মজা", "moja", "hasi",
            "😂", "🤣", "😆", "😄", "😁", "😹", "🤪",
        )

        private val KISS_KEYWORDS = setOf(
            "kiss", "mwah", "muah", "chumu",
            "উম্মাহ", "চুমু",
            "😘", "😗", "😙", "😚",
        )

        private val DANCE_KEYWORDS = setOf(
            "dance", "boogie", "moonwalk", "groove", "vibe",
            "নাচ", "নাচো", "nach", "nacho",
            "💃", "🕺",
        )

        private val MUSIC_KEYWORDS = setOf(
            "music", "dj", "headphones", "headphone", "beat", "bass", "remix", "track",
            "মিউজিক", "ডিজে", "হেডফোন", "বাজনা", "tala", "beatbox",
            "🎧", "🎵", "🎶", "💿",
        )

        private val GUITAR_KEYWORDS = setOf(
            "guitar", "rock", "rockstar", "band", "chord", "strum", "metal", "solo",
            "গিটার", "রক", "ব্যান্ড", "সুর", "gitar",
            "🎸", "🤘", "⚡",
        )

        private val SING_KEYWORDS = setOf(
            "sing", "song", "mic", "karaoke", "melody", "lala", "lalala", "concert",
            "গান", "গাইছি", "মাইক", "কারাওকে", "gaan", "gan",
            "🎤", "🎙️", "🎼",
        )

        private val PARTY_KEYWORDS = setOf(
            "party", "celebrate", "congrats", "birthday", "hbd", "woohoo", "cheers",
            "পার্টি", "উৎসব", "জন্মদিন", "অভিনন্দন",
            "🎉", "🥳", "🎊", "🍾",
        )

        private val COOL_KEYWORDS = setOf(
            "cool", "swag", "boss", "hero", "king", "queen", "pro", "legend", "wink",
            "কুল", "দারুণ", "সেরা", "অস্থির", "osthir", "sera",
            "😎", "😉", "🌟", "🔥",
        )

        private val SLEEPY_KEYWORDS = setOf(
            "sleep", "sleepy", "tired", "goodnight", "gn", "nap", "yawn",
            "ঘুম", "ঘুমাবো", "ক্লান্ত", "শুভরাত্রি", "ghum", "klanto",
            "😴", "🥱", "💤",
        )

        private val SHOCK_KEYWORDS = setOf(
            "omg", "wtf", "whoa", "wow", "shocked", "what",
            "অবাক", "বাপরে", "হায়", "কিরে", "kire", "hain", "বাপ",
            "😳", "😱", "🤯", "😲", "😮", "🙀",
        )

        private val CRY_KEYWORDS = setOf(
            "cry", "crying", "sad", "sob", "tears", "t_t", "uff",
            "কান্না", "কাঁদছি", "দুঃখ", "কষ্ট", "dukkho", "kosto",
            "😭", "😢", "🥺", "💔", "😞", "😔", "😿",
        )

        private val CUTE_KEYWORDS = setOf(
            "cute", "uwu", "owo", "kawaii", "sweet", "pookie", "shy",
            "কিউট", "মিষ্টি", "আদর", "সোনা", "বাবু", "লজ্জা", "lojja", "shona", "babu",
            "🥰", "🤭", "😋", "😏", "🙈", "🫣", "🥹",
        )

        private val POSITIVE_KEYWORDS = setOf(
            "love", "lovely", "happy", "yay", "thanks", "thank",
            "awesome", "great", "miss", "heart", "bestie", "fire",
            "ভালোবাসি", "ভালবাসি", "ভালো", "খুশি", "আনন্দ", "ধন্যবাদ", "সুন্দর", "মিস", "বন্ধু", "প্রিয়", "জান",
            "bhalobashi", "valobashi", "bhalo", "valo", "khushi", "dhonnobad", "sundor", "jaan", "priyo",
            "❤️", "😍", "😊", "💖", "💕", "🫂", "✨",
        )

        private val ANGER_KEYWORDS = setOf(
            "angry", "hate", "mad", "annoyed", "ugh", "bad", "sorry",
            "রাগ", "বিরক্ত", "ধ্যাত", "ধুর", "খারাপ", "দুঃখিত", "বাজে", "ফালতু",
            "raag", "rag", "birokto", "kharap", "baje", "faltu", "pagol",
            "😡", "🤬", "😠", "😤", "💢",
        )
    }
}
