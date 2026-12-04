package com.banglakeys.app

/**
 * Pure offline + prompt-crafting intelligence for Smart Human-Like Auto-Reply:
 *  - Detects situational conversation mood (Fun, Serious, Sad/Empathy, Motivation, Casual)
 *  - Detects language & script across Banglish, Bangla, English, Hindi/Hinglish, Arabic, and Mixed
 *  - Strips robotic AI phrasing, tunes natural emoji frequency, and keeps replies simple & conversational.
 */
object AutoReplyIntelligence {

    enum class ConversationMood(
        val id: String,
        val labelEn: String,
        val labelBn: String,
        val emoji: String,
        val promptDirective: String
    ) {
        CASUAL_WARM(
            id = "casual",
            labelEn = "Casual",
            labelBn = "স্বাভাবিক",
            emoji = "💬",
            promptDirective = "Warm, chill, everyday texting vibe. Keep it simple and smoothly hold the chat so they stay engaged."
        ),
        FUN(
            id = "fun",
            labelEn = "Fun",
            labelBn = "মজা",
            emoji = "😄",
            promptDirective = "Playful, witty, lighthearted friend vibe. Light teasing or laugh works great; may use a natural emoji like 😂 or 😅."
        ),
        SERIOUS(
            id = "serious",
            labelEn = "Serious",
            labelBn = "সিরিয়াস",
            emoji = "🎯",
            promptDirective = "Calm, grounded, attentive and respectful. Do NOT joke or use silly emojis. Acknowledge clearly and say you'll check/reply right after returning."
        ),
        SAD_EMPATHY(
            id = "sad",
            labelEn = "Comfort",
            labelBn = "সহানুভূতি",
            emoji = "🫂",
            promptDirective = "Gentle, caring, comforting friend. Validate their feelings softly in simple words (e.g. 'ki hoise bolo na, ami shunchi', 'mon kharap korio na'), optional soft 🫂/🥺 only if fitting."
        ),
        MOTIVATIONAL(
            id = "motivation",
            labelEn = "Motivate",
            labelBn = "উৎসাহ",
            emoji = "💪",
            promptDirective = "Supportive, encouraging, uplifting friend. Boost their confidence simply (e.g. 'tumi parba tension nio na 💪', 'chinta koro na sob thik hoye jabe') without sounding like a textbook speech."
        )
    }

    enum class MoodPreference(
        val id: String,
        val labelEn: String,
        val labelBn: String
    ) {
        AUTO_ADAPTIVE("auto", "Smart Auto", "অটো মুড"),
        CASUAL_WARM("casual", "Casual", "স্বাভাবিক"),
        FUN("fun", "Fun", "মজা"),
        SERIOUS("serious", "Serious", "সিরিয়াস"),
        SAD_EMPATHY("sad", "Comfort", "সহানুভূতি"),
        MOTIVATIONAL("motivation", "Motivate", "উৎসাহ");

        fun toMoodOrNull(): ConversationMood? = when (this) {
            AUTO_ADAPTIVE -> null
            CASUAL_WARM -> ConversationMood.CASUAL_WARM
            FUN -> ConversationMood.FUN
            SERIOUS -> ConversationMood.SERIOUS
            SAD_EMPATHY -> ConversationMood.SAD_EMPATHY
            MOTIVATIONAL -> ConversationMood.MOTIVATIONAL
        }
    }

    enum class DetectedLanguage(
        val id: String,
        val labelEn: String,
        val labelBn: String
    ) {
        BANGLISH("banglish", "Banglish", "বাংলিশ"),
        BANGLA("bangla", "বাংলা", "বাংলা"),
        ENGLISH("english", "English", "English"),
        HINDI_HINGLISH("hindi", "Hindi/Hinglish", "হিন্দি"),
        ARABIC("arabic", "Arabic", "আরবি"),
        MULTI("multi", "Multi-Lang", "মাল্টি-ল্যাং")
    }

    private val SAD_CUES = listOf(
        "mon kharap", "kanna", "kadchi", "kosto", "dukkho", "hurt", "sad", "cry", "crying",
        "depressed", "lonely", "heartbreak", "broken", "miss you", "missed u", "valo lagche na",
        "bhalo lagche na", "kharap lagche", "মন খারাপ", "কান্না", "কষ্ট", "দুঃখ", "ভালো লাগছে না",
        "খারাপ লাগছে", "একা", "হতাশ", "😭", "😢", "😔", "💔", "🥺"
    )

    private val SERIOUS_CUES = listOf(
        "urgent", "emergency", "serious", "important", "rag", "angry", "gussa", "hospital",
        "doctor", "accident", "taka", "tk ", "money", "bkash", "nagad", "problem", "somossa",
        "jhamela", "callout", "deadline", "meeting", "boss", "জরুরি", "দরকার", "রাগ", "সমস্যা",
        "ঝামেলা", "টাকা", "বিকাশ", "হাসপাতাল", "অসুস্থ", "সিরিয়াস"
    )

    private val MOTIVATION_CUES = listOf(
        "parbo na", "parchi na", "give up", "har mene", "exam", "porikkha", "interview", "viva",
        "bhoy", "voy", "nervous", "stressed", "tension", "tired", "weak", "failed", "fail",
        "hope", "pray", "doa", "পারবো না", "পারছি না", "ভয়", "টেনশন", "পরীক্ষা", "দোয়া", "ক্লান্ত"
    )

    private val FUN_CUES = listOf(
        "haha", "hehe", "hihi", "lol", "lmao", "rofl", "haha", "masti", "pagol", "fazzil",
        "fajil", "haschi", "moja", "comedy", "party", "treat", "khawao", "মজা", "হাসি",
        "পাগল", "ফাজিল", "ট্রিট", "হা হা", "😂", "🤣", "😜", "😹", "🤭", "😎"
    )

    private val BANGLISH_WORDS = setOf(
        "ami", "tumi", "tui", "apni", "kothay", "kothai", "kmn", "kemon", "acho", "aso", "achi",
        "asi", "korcho", "korso", "koro", "korbo", "korbi", "ki", "keno", "kobe", "kisu", "kichu",
        "bolo", "bol", "bolben", "suni", "shuni", "accha", "acha", "hum", "hmm", "humm", "na",
        "nai", "ektu", "ekhon", "pore", "ashchi", "aschi", "ashbo", "w8", "valo", "bhalo", "kharap",
        "ammu", "abbu", "bhai", "vai", "apu", "bon", "dost", "bondhu", "rag", "thako", "koi",
        "hoise", "hoyeche", "gechi", "khabar", "khacchi", "washroom", "shunno", "janina", "jani",
        "parbo", "pari", "hobe", "lagche", "mon", "dekhi", "dekh", "kotha", "sun", "shun"
    )

    private val HINDI_WORDS = setOf(
        "kya", "kaise", "kaisa", "kahan", "kidhar", "bhai", "yaar", "kal", "aaj", "abhi",
        "thik", "theek", "karo", "kar", "raha", "rahi", "hun", "hoon", "nahi", "nhi", "mujhe",
        "tum", "aap", "mera", "tera", "bolo", "batao", "suno", "accha", "haan", "hanji"
    )

    private val AI_BOT_CLICHES = listOf(
        Regex("""^(sure|of course|certainly|absolutely|hello there|hi there|i understand|thank you for)[^.!?]*[.!?,]\s*""", RegexOption.IGNORE_CASE),
        Regex("""^(অবশ্যই|নিশ্চয়ই|আমি বুঝতে পারছি|ধন্যবাদ)[^।!?]*[।!?,]\s*"""),
        Regex("""\b(as an ai|ai assistant|language model|auto[- ]?reply|automated message|bot)\b""", RegexOption.IGNORE_CASE),
        Regex("""^["“'`](.+)["”'`]$""", RegexOption.DOT_MATCHES_ALL)
    )

    private val SERIOUS_SILLY_EMOJIS = listOf("😂", "🤣", "😜", "🤪", "🥳", "😹", "👻", "🤭")

    fun detectMood(
        recentContext: List<String>,
        latestIncoming: String
    ): ConversationMood {
        val focusText = (recentContext.takeLast(3) + latestIncoming)
            .joinToString(" ")
            .lowercase()

        // Latest incoming message carries higher weight for immediate emotional turn
        val latestLow = latestIncoming.lowercase()

        fun score(cues: List<String>): Int {
            var s = 0
            for (c in cues) {
                if (latestLow.contains(c)) s += 3
                else if (focusText.contains(c)) s += 1
            }
            return s
        }

        val sadScore = score(SAD_CUES)
        val seriousScore = score(SERIOUS_CUES)
        val motivateScore = score(MOTIVATION_CUES)
        val funScore = score(FUN_CUES)

        val maxScore = maxOf(sadScore, seriousScore, motivateScore, funScore)
        if (maxScore <= 0) return ConversationMood.CASUAL_WARM

        return when (maxScore) {
            sadScore -> ConversationMood.SAD_EMPATHY
            seriousScore -> ConversationMood.SERIOUS
            motivateScore -> ConversationMood.MOTIVATIONAL
            else -> ConversationMood.FUN
        }
    }

    fun detectLanguage(
        recentContext: List<String>,
        latestIncoming: String
    ): DetectedLanguage {
        val sample = (recentContext.takeLast(3) + latestIncoming).joinToString(" ").trim()
        if (sample.isEmpty()) return DetectedLanguage.BANGLISH

        val latest = latestIncoming.trim()
        val bengaliChars = latest.count { it in '\u0980'..'\u09FF' }
        val totalBengali = sample.count { it in '\u0980'..'\u09FF' }
        val devanagariChars = sample.count { it in '\u0900'..'\u097F' }
        val arabicChars = sample.count { it in '\u0600'..'\u06FF' }
        val otherNonAscii = sample.count { it.code > 127 && it !in '\u0980'..'\u09FF' && !Character.isSurrogate(it) }

        if (bengaliChars >= 2 || totalBengali >= 4) return DetectedLanguage.BANGLA
        if (devanagariChars >= 2) return DetectedLanguage.HINDI_HINGLISH
        if (arabicChars >= 2) return DetectedLanguage.ARABIC
        if (otherNonAscii >= 4 && sample.none { it in 'a'..'z' || it in 'A'..'Z' }) {
            return DetectedLanguage.MULTI
        }

        val tokens = sample.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }

        val banglishHits = tokens.count { it in BANGLISH_WORDS }
        val hindiHits = tokens.count { it in HINDI_WORDS }

        return when {
            banglishHits >= 1 && banglishHits >= hindiHits -> DetectedLanguage.BANGLISH
            hindiHits >= 2 && hindiHits > banglishHits -> DetectedLanguage.HINDI_HINGLISH
            tokens.isNotEmpty() && tokens.all { it.all { ch -> ch in 'a'..'z' || ch in '0'..'9' } } && tokens.size >= 4 && banglishHits == 0 ->
                DetectedLanguage.ENGLISH
            else -> DetectedLanguage.BANGLISH
        }
    }

    /**
     * Cleans any AI-like phrasing, enforces natural brevity, removes silly emojis on serious mood,
     * and avoids emoji spam when the previous turn already contained an emoji.
     */
    fun humanizeReply(
        rawReply: String,
        mood: ConversationMood,
        language: DetectedLanguage,
        recentSentReplies: List<String> = emptyList()
    ): String {
        var text = rawReply.trim()
        if (text.isEmpty()) return ""

        // Strip bullet prefixes or JSON leftovers
        text = text.replace(Regex("""^[-•*\d.)]+\s+"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()

        for (pattern in AI_BOT_CLICHES) {
            val match = pattern.find(text)
            if (match != null) {
                text = if (match.groups.size > 1 && pattern.pattern.startsWith("^[\"")) {
                    match.groupValues[1].trim()
                } else {
                    text.removeRange(match.range).trim()
                }
            }
        }

        // Remove emojis on SERIOUS mood, or trim emoji spam to at most 1-2 natural emojis
        if (mood == ConversationMood.SERIOUS) {
            for (badEmoji in SERIOUS_SILLY_EMOJIS) {
                text = text.replace(badEmoji, "")
            }
            text = text.replace(Regex("""\s+"""), " ").trim()
        }

        // Avoid repeating an emoji if the previous AFK reply already had one (keeps emoji frequency natural)
        val lastHadEmoji = recentSentReplies.lastOrNull()?.let { containsEmoji(it) } == true
        if (lastHadEmoji && mood != ConversationMood.FUN) {
            text = stripTrailingEmojiIfPurelyDecorative(text)
        }

        // Clean robotic exclamation stacks
        text = text.replace(Regex("""!{2,}"""), "!")

        // Short casual Banglish/Bangla texts look far more human without a stiff trailing full-stop
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.size <= 14 && (language == DetectedLanguage.BANGLISH || language == DetectedLanguage.BANGLA)) {
            if (text.endsWith(".") && !text.endsWith("..")) {
                text = text.dropLast(1).trim()
            }
        }

        // Keep reply concise and text-message sized
        if (words.size > 24) {
            text = words.take(22).joinToString(" ").trimEnd(',', ';', ':')
        }

        return text.trim()
    }

    internal fun containsEmoji(text: String): Boolean =
        text.any { ch ->
            Character.getType(ch) == Character.SURROGATE.toInt() ||
                Character.getType(ch) == Character.OTHER_SYMBOL.toInt()
        }

    private fun stripTrailingEmojiIfPurelyDecorative(text: String): String {
        var end = text.length
        while (end > 0) {
            val cp = Character.codePointBefore(text, end)
            val charCount = Character.charCount(cp)
            val type = Character.getType(cp)
            val isEmojiLike = type == Character.OTHER_SYMBOL.toInt() ||
                cp in 0x1F300..0x1FAFF ||
                cp == 0xFE0F ||
                cp == 0x200D
            if (isEmojiLike || Character.isWhitespace(cp)) {
                end -= charCount
            } else {
                break
            }
        }
        val trimmed = text.substring(0, end).trim()
        return if (trimmed.length >= 4) trimmed else text
    }
}
