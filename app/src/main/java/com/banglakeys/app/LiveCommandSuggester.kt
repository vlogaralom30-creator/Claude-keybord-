package com.banglakeys.app

/**
 * Real-time Bangla + Banglish + English command matcher.
 * Shows clickable matched command chips while the user is speaking or when speech is partially unclear,
 * so the user can see what matched or tap a chip directly.
 */
object LiveCommandSuggester {

    data class CommandSuggestion(
        val id: String,
        val labelEn: String,
        val labelBn: String,
        val sayPhrase: String,
        val command: Command,
        val score: Int
    ) {
        fun label(isBangla: Boolean): String = if (isBangla) labelBn else labelEn
    }

    private data class Template(
        val id: String,
        val labelEn: String,
        val labelBn: String,
        val sayPhrase: String,
        val keywords: Set<String>,
        val command: Command
    )

    private val TEMPLATES = listOf(
        Template(
            id = "open_youtube",
            labelEn = "Open YouTube",
            labelBn = "YouTube খুলুন",
            sayPhrase = "YouTube open koro",
            keywords = setOf("youtube", "yt", "utube", "ইউটিউব", "open", "খোলো", "খুলো", "ওপেন"),
            command = Command.OpenApp("youtube")
        ),
        Template(
            id = "scroll_inspect",
            labelEn = "Scroll & inspect feed",
            labelBn = "স্ক্রল করে দেখুন",
            sayPhrase = "scroll kore dekho",
            keywords = setOf("scroll", "dekho", "browse", "feed", "স্ক্রল", "দেখো", "নিচে", "niche"),
            command = Command.ScrollAndInspect(scrolls = 2, dir = Dir.DOWN)
        ),
        Template(
            id = "play_most_viewed",
            labelEn = "Play highest views",
            labelBn = "বেশি ভিউয়ের ভিডিও",
            sayPhrase = "beshi views play koro",
            keywords = setOf("view", "views", "viewed", "beshi", "highest", "most", "konta", "ভিউ", "বেশি", "সবচেয়ে"),
            command = Command.PlayMostViewedOnScreen
        ),
        Template(
            id = "scroll_down",
            labelEn = "Scroll down",
            labelBn = "নিচে স্ক্রল",
            sayPhrase = "niche scroll koro",
            keywords = setOf("scroll", "down", "niche", "namao", "নিচে", "স্ক্রল"),
            command = Command.Swipe(Dir.DOWN, ScrollScale.NORMAL)
        ),
        Template(
            id = "scroll_up",
            labelEn = "Scroll up",
            labelBn = "উপরে স্ক্রল",
            sayPhrase = "upore jao",
            keywords = setOf("up", "upore", "uthao", "next", "porer", "উপরে", "ওপরে", "পরের"),
            command = Command.Swipe(Dir.UP, ScrollScale.NORMAL)
        ),
        Template(
            id = "next_video",
            labelEn = "Next video",
            labelBn = "পরের ভিডিও",
            sayPhrase = "porer video",
            keywords = setOf("next", "porer", "reel", "short", "shorts", "video", "পরের", "নেক্সট", "ভিডিও"),
            command = Command.MediaStep(next = true)
        ),
        Template(
            id = "open_chrome",
            labelEn = "Open Chrome",
            labelBn = "Chrome খুলুন",
            sayPhrase = "Chrome open koro",
            keywords = setOf("chrome", "browser", "ক্রোম", "ব্রাউজার", "website", "google"),
            command = Command.OpenApp("chrome")
        ),
        Template(
            id = "open_facebook",
            labelEn = "Open Facebook",
            labelBn = "Facebook খুলুন",
            sayPhrase = "Facebook open koro",
            keywords = setOf("facebook", "fb", "ফেসবুক", "এপ"),
            command = Command.OpenApp("facebook")
        ),
        Template(
            id = "open_whatsapp",
            labelEn = "Open WhatsApp",
            labelBn = "WhatsApp খুলুন",
            sayPhrase = "WhatsApp open koro",
            keywords = setOf("whatsapp", "watsap", "হোয়াটসঅ্যাপ", "মেসেজ", "message"),
            command = Command.OpenApp("whatsapp")
        ),
        Template(
            id = "back",
            labelEn = "Go Back",
            labelBn = "পেছনে যান (Back)",
            sayPhrase = "back koro",
            keywords = setOf("back", "pechone", "pichone", "fire", "ব্যাক", "পেছনে", "পিছনে"),
            command = Command.Back
        ),
        Template(
            id = "home",
            labelEn = "Go Home",
            labelBn = "হোম স্ক্রিন",
            sayPhrase = "home e jao",
            keywords = setOf("home", "minimize", "ber", "হোম", "বের"),
            command = Command.Home
        ),
        Template(
            id = "screenshot",
            labelEn = "Screenshot",
            labelBn = "স্ক্রিনশট",
            sayPhrase = "screenshot nao",
            keywords = setOf("screenshot", "screen", "snap", "স্ক্রিনশট"),
            command = Command.Screenshot
        ),
        Template(
            id = "volume_up",
            labelEn = "Volume Up",
            labelBn = "ভলিউম বাড়ান",
            sayPhrase = "volume barao",
            keywords = setOf("volume", "sound", "awaj", "barao", "loud", "louder", "ভলিউম", "আওয়াজ", "বাড়াও"),
            command = Command.VolumeUp(1)
        ),
        Template(
            id = "volume_down",
            labelEn = "Volume Down",
            labelBn = "ভলিউম কমান",
            sayPhrase = "volume komao",
            keywords = setOf("volume", "sound", "awaj", "komao", "kamao", "quiet", "ভলিউম", "কমাও"),
            command = Command.VolumeDown(1)
        ),
        Template(
            id = "mute",
            labelEn = "Mute Sound",
            labelBn = "সাউন্ড মিউট",
            sayPhrase = "mute koro",
            keywords = setOf("mute", "silent", "chup", "মিউট", "চুপ", "নিঃশব্দ"),
            command = Command.Mute
        ),
        Template(
            id = "camera",
            labelEn = "Open Camera",
            labelBn = "ক্যামেরা খুলুন",
            sayPhrase = "camera open koro",
            keywords = setOf("camera", "photo", "selfie", "picture", "ক্যামেরা", "ছবি"),
            command = Command.OpenCamera
        )
    )

    fun suggest(
        rawText: String,
        isBanglaUi: Boolean = AppLocale.isCurrentBangla,
        maxResults: Int = 3
    ): List<CommandSuggestion> {
        val cleanInput = SmartCommandResolver.splitWakeSmart(rawText).second.trim()
        if (cleanInput.length < 2) return emptyList()

        val results = LinkedHashMap<String, CommandSuggestion>()
        val normalized = SmartCommandResolver.normalizeFuzzyPhrase(cleanInput)
            .ifEmpty { cleanInput.lowercase() }
        val inputTokens = normalized
            .replace(Regex("[,.!?।\"'“”‘’\\-_–—:;()/]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }

        // 1. Direct resolved command (strongest live match)
        val directRes = SmartCommandResolver.resolve(listOf(cleanInput), alreadyAwake = true)
        directRes.command?.let { cmd ->
            val labelEn = SmartCommandResolver.describe(cmd, isBangla = false)
            val labelBn = SmartCommandResolver.describe(cmd, isBangla = true)
            results["direct_${cmd::class.java.simpleName}"] = CommandSuggestion(
                id = "direct_${cmd::class.java.simpleName}",
                labelEn = labelEn,
                labelBn = labelBn,
                sayPhrase = cleanInput,
                command = cmd,
                score = 250
            )
            // If user opened YouTube, proactively offer common follow-up actions
            if (cmd is Command.OpenApp && cmd.name.equals("youtube", ignoreCase = true)) {
                results.putIfAbsent(
                    "play_most_viewed",
                    CommandSuggestion(
                        id = "play_most_viewed",
                        labelEn = "Play highest views",
                        labelBn = "বেশি ভিউয়ের ভিডিও",
                        sayPhrase = "konta beshi views sheta play koro",
                        command = Command.PlayMostViewedOnScreen,
                        score = 130
                    )
                )
            }
        }

        // 2. Dynamic search / call partial hint
        if (inputTokens.any { it in setOf("search", "khujo", "khojo", "সার্চ", "খুঁজো", "খুজো") }) {
            val drop = BanglaVocab.SEARCH + BanglaVocab.FILLERS + BanglaVocab.YOUTUBE + setOf("koro", "করো")
            val q = inputTokens.filter { it !in drop }.joinToString(" ").trim()
            if (q.isNotEmpty()) {
                val cmd = Command.InAppSearch(
                    appKey = if (inputTokens.any { it in BanglaVocab.YOUTUBE }) "youtube" else null,
                    query = q
                )
                results.putIfAbsent(
                    "dynamic_search",
                    CommandSuggestion(
                        id = "dynamic_search",
                        labelEn = "Search: $q",
                        labelBn = "সার্চ: $q",
                        sayPhrase = "search koro $q",
                        command = cmd,
                        score = 190
                    )
                )
            }
        }

        // 3. Score against curated bilingual templates (supports partial prefixes >= 2 chars)
        for (tpl in TEMPLATES) {
            var score = 0
            for (tok in inputTokens) {
                for (kw in tpl.keywords) {
                    when {
                        tok == kw -> score += 65
                        tok.length >= 3 && kw.startsWith(tok) -> score += 40
                        tok.length >= 3 && tok.startsWith(kw) -> score += 35
                        tok.length >= 4 && kw.contains(tok) -> score += 25
                    }
                }
            }
            if (score >= 40) {
                val existing = results[tpl.id]
                if (existing == null || score > existing.score) {
                    results[tpl.id] = CommandSuggestion(
                        id = tpl.id,
                        labelEn = tpl.labelEn,
                        labelBn = tpl.labelBn,
                        sayPhrase = tpl.sayPhrase,
                        command = tpl.command,
                        score = score
                    )
                }
            }
        }

        return results.values
            .sortedByDescending { it.score }
            .distinctBy { it.label(isBanglaUi).lowercase() }
            .take(maxResults.coerceIn(1, 5))
    }
}
