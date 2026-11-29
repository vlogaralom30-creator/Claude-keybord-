package com.banglakeys.app

/**
 * BanglaKeys Assistant-এর ৯৯% নির্ভুল কমান্ড লিস্ট ও উদাহরণ ক্যাটালগ।
 * CommandGuideActivity থেকে সার্চ, ফিল্টার, কপি এবং সরাসরি টেস্ট/চালানো যায়।
 */
object CommandCatalog {

    enum class Category(val key: String, val labelEn: String, val labelBn: String) {
        ALL("all", "All Commands", "সব কমান্ড"),
        SCROLL_MEMORY("scroll", "Scroll & Memory", "স্ক্রল ও মেমোরি"),
        YOUTUBE("youtube", "YouTube", "YouTube"),
        CHROME("chrome", "Chrome", "Chrome"),
        FACEBOOK("facebook", "Facebook", "Facebook"),
        TIKTOK("tiktok", "TikTok / Reels", "TikTok / Reels"),
        CALL("call", "Phone & Calls", "ফোন ও কল"),
        CHAT_AI("chat", "Chat & Type+Send", "Chat & টাইপ+সেন্ড"),
        UTILITIES("utils", "Daily & System", "দৈনন্দিন ও সিস্টেম");

        fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn
    }

    data class Entry(
        val id: String,
        val category: Category,
        val titleEn: String,
        val titleBn: String,
        val descriptionEn: String,
        val descriptionBn: String,
        val examples: List<String>,
        val tipEn: String,
        val tipBn: String,
        val testPhrase: String
    ) {
        fun title(isBn: Boolean): String = if (isBn) titleBn else titleEn
        fun description(isBn: Boolean): String = if (isBn) descriptionBn else descriptionEn
        fun tip(isBn: Boolean): String = if (isBn) tipBn else tipEn
    }

    val entries: List<Entry> = listOf(
        // 1. Scroll & Short-Term Memory
        Entry(
            id = "scroll_slight",
            category = Category.SCROLL_MEMORY,
            titleEn = "Scroll slightly up or down",
            titleBn = "একটু উপরে বা নিচে স্ক্রল",
            descriptionEn = "Gently scrolls the page up or down by a small amount (~20% stroke).",
            descriptionBn = "ধীরে ও অল্প পরিমাণ পেজ উপরে বা নিচে স্ক্রল করে (~20% স্ট্রোক)।",
            examples = listOf("ektu niche", "ektu upore", "একটু নিচে নামো", "একটু উপরে উঠাও", "olpo niche"),
            tipEn = "Switch between Content Direction (default) and Finger Direction anytime in Settings.",
            tipBn = "সেটিংস থেকে Content Direction (ডিফল্ট) বা Finger Direction বদলানো যায়।",
            testPhrase = "ektu niche"
        ),
        Entry(
            id = "scroll_normal_far",
            category = Category.SCROLL_MEMORY,
            titleEn = "Standard or deep scroll",
            titleBn = "বেশি বা সাধারণ স্ক্রল",
            descriptionEn = "Normal (~44%) or large (~72%) scroll — great for moving quickly through feeds.",
            descriptionBn = "স্বাভাবিক (~44%) বা বড় (~72%) স্ক্রল — দ্রুত পেজ বা ফিড ঘোরানোর জন্য।",
            examples = listOf("niche", "upore", "aro beshi niche", "onek upore uthao", "আরো বেশি নিচে"),
            tipEn = "After scrolling once, you can simply say 'aro beshi' or 'arekto' — EMO remembers the direction.",
            tipBn = "আগে কোনোদিকে স্ক্রল করে পরে শুধু 'aro beshi' বা 'arekto' বললেও মেমোরি ধরে রাখবে।",
            testPhrase = "aro beshi niche"
        ),
        Entry(
            id = "memory_followups",
            category = Category.SCROLL_MEMORY,
            titleEn = "Short-term memory follow-ups",
            titleBn = "শর্ট-টার্ম মেমোরি Follow-up",
            descriptionEn = "Remembers your previous command and app so short follow-ups repeat or continue it.",
            descriptionBn = "আগের কমান্ড ও স্ক্রিন মনে রেখে ছোট কথায় কাজ পুনরাবৃত্তি বা বাড়ানো।",
            examples = listOf("aro beshi", "arekto", "abar koro", "repeat", "eta send koro"),
            tipEn = "Previous app, scroll direction, and last typed message stay in memory for 90 seconds.",
            tipBn = "৯০ সেকেন্ড পর্যন্ত আগের অ্যাপ, স্ক্রল দিক এবং শেষ লেখা মেমোরিতে থাকে।",
            testPhrase = "arekto"
        ),
        Entry(
            id = "screen_click_text",
            category = Category.SCROLL_MEMORY,
            titleEn = "Tap any button or label on screen",
            titleBn = "স্ক্রিনের যেকোনো বাটন/লেখা চাপুন",
            descriptionEn = "Say the text of any visible button or label on screen to tap it offline.",
            descriptionBn = "স্ক্রিনে যে লেখা বা বাটন দেখা যাচ্ছে তার নাম বললেই অফলাইনে ক্লিক করে।",
            examples = listOf("click Skip", "Next চাপো", "Settings-এ ক্লিক করো", "Double tap", "Back যাও"),
            tipEn = "Saying the exact word shown on the button gives 99% tap accuracy.",
            tipBn = "বাটনে থাকা ঠিক শব্দটি বললে ৯৯% নির্ভুলভাবে ক্লিক হয়।",
            testPhrase = "click Settings"
        ),

        // 2. YouTube
        Entry(
            id = "yt_visible_or_search",
            category = Category.YOUTUBE,
            titleEn = "Play a video by title or search",
            titleBn = "ভিডিও টাইটেল বলে চালু বা সার্চ",
            descriptionEn = "Plays the matching video directly if visible on screen; otherwise searches on YouTube.",
            descriptionBn = "স্ক্রিনে ভিডিও থাকলে সরাসরি ওটাই প্লে করবে; না থাকলে YouTube-এ সার্চ করে চালাবে।",
            examples = listOf(
                "youtube e natok chalao",
                "play bangla natok",
                "first video play koro",
                "second video chalao",
                "youtube most viewed islamic song"
            ),
            tipEn = "Say 2–3 words from a video title on the home feed to play it directly without searching.",
            tipBn = "হোম ফিডে থাকা ভিডিওর শিরোনামের ২-৩টি শব্দ বললে সার্চ না করে সরাসরি প্লে হয়।",
            testPhrase = "youtube e natok chalao"
        ),
        Entry(
            id = "yt_controls",
            category = Category.YOUTUBE,
            titleEn = "YouTube player & channel actions",
            titleBn = "YouTube প্লেয়ার ও চ্যানেল অ্যাকশন",
            descriptionEn = "Pause or resume playback, next video, like, subscribe, fullscreen, and comment.",
            descriptionBn = "ভিডিও থামানো, পরের ভিডিও, লাইক, সাবস্ক্রাইব, ফুলস্ক্রিন ও কমেন্ট করা।",
            examples = listOf(
                "play pause",
                "porer video",
                "subscribe koro",
                "fullscreen koro",
                "youtube e comment koro darun"
            ),
            tipEn = "While a video is playing, simply say 'subscribe koro' or 'fullscreen koro'.",
            tipBn = "ভিডিও চলার সময় শুধু 'subscribe koro' বা 'fullscreen koro' বললেই কাজ হয়।",
            testPhrase = "subscribe koro"
        ),

        // 3. Chrome
        Entry(
            id = "chrome_site_or_search",
            category = Category.CHROME,
            titleEn = "Open websites & search in Chrome",
            titleBn = "Chrome-এ ওয়েবসাইট ও সার্চ",
            descriptionEn = "Opens websites directly when you say a domain or 'dot com'; searches anything else.",
            descriptionBn = "ডোমেইন বা মুখের 'dot com' বললে সরাসরি ওয়েবসাইট খুলে; বাকি সব সার্চ করে।",
            examples = listOf(
                "chrome e prothomalo.com khulo",
                "chrome e youtube dot com khulo",
                "chrome e cricket score search koro",
                "google search bangla news"
            ),
            tipEn = "Even if voice drops '.com', saying 'prothomalo dot com' automatically builds `.com`.",
            tipBn = "ভয়েসে '.com' ঠিকমতো না এলেও 'prothomalo dot com' বললেই অটো `.com` হয়ে যাবে।",
            testPhrase = "chrome e prothomalo.com khulo"
        ),
        Entry(
            id = "chrome_tabs_refresh",
            category = Category.CHROME,
            titleEn = "Chrome new tab & refresh",
            titleBn = "Chrome নতুন ট্যাব ও রিফ্রেশ",
            descriptionEn = "Opens a new tab or reloads the current page via Chrome's toolbar or menu.",
            descriptionBn = "ব্রাউজারের টপ আইকন বা মেনু থেকে নতুন ট্যাব ও পেজ রিলোড করে।",
            examples = listOf("new tab khulo", "notun tab khulo", "refresh koro", "reload page"),
            tipEn = "Works instantly whenever Chrome is open on screen.",
            tipBn = "Chrome খোলা অবস্থায় বললে সাথে সাথেই কাজ করবে।",
            testPhrase = "new tab khulo"
        ),

        // 4. Facebook
        Entry(
            id = "fb_search_action",
            category = Category.FACEBOOK,
            titleEn = "Facebook search, like & comment",
            titleBn = "Facebook সার্চ, লাইক ও কমেন্ট",
            descriptionEn = "Open Facebook, search any page or video, like/react, and post a comment.",
            descriptionBn = "ফেসবুক খোলা, যেকোনো পেজ/ভিডিও সার্চ, রিয়েক্ট/লাইক ও কমেন্ট পোস্ট।",
            examples = listOf(
                "facebook khulo",
                "facebook e bangladesh cricket search koro",
                "like koro",
                "comment koro shundor",
                "follow koro"
            ),
            tipEn = "Under a post, say 'comment koro <your text>' to open the box, type, and post.",
            tipBn = "পোস্টের নিচে থাকলে 'comment koro <আপনার কথা>' বললে বক্স খুলে টাইপ ও পোস্ট করবে।",
            testPhrase = "facebook e cricket search koro"
        ),

        // 5. TikTok / Reels
        Entry(
            id = "tiktok_swipe_react",
            category = Category.TIKTOK,
            titleEn = "TikTok / Reels next video & follow",
            titleBn = "TikTok / Reels পরের ভিডিও ও ফলো",
            descriptionEn = "Move to next or previous short video, double-tap to like, follow, and comment.",
            descriptionBn = "পরের বা আগের শর্ট ভিডিওতে যাওয়া, ডাবল-ট্যাপ লাইক, ফলো ও কমেন্ট।",
            examples = listOf(
                "tiktok khulo",
                "porer video",
                "next video",
                "ager video",
                "like koro",
                "tiktok follow koro",
                "tiktok e comment koro nice"
            ),
            tipEn = "'porer video' always jumps to the next short video regardless of scroll direction settings.",
            tipBn = "'porer video' সবসময় পরের শর্ট ভিডিও আনবে, স্ক্রল ডিরেকশন সেটিংস যাই থাকুক।",
            testPhrase = "porer video"
        ),

        // 6. Phone & Messenger Calls
        Entry(
            id = "phone_call",
            category = Category.CALL,
            titleEn = "Phone calls, imo/WhatsApp calls & hang up",
            titleBn = "সাধারণ কল, ইমু/WhatsApp কল ও কল কাটা",
            descriptionEn = "Place calls by contact name or relationship words (Ma, Baba, Bhai) and control active calls.",
            descriptionBn = "কনট্যাক্ট নাম বা বাংলা সম্পর্কের শব্দ (মা, বাবা, ভাই) দিয়ে কল ও কল নিয়ন্ত্রণ।",
            examples = listOf(
                "call Ma",
                "Rahim ke call koro",
                "whatsapp e Rahim ke video call koro",
                "imo te Ma ke call koro",
                "call kato",
                "speaker on koro"
            ),
            tipEn = "For safety, the overlay asks confirmation before calling (can be disabled in Settings).",
            tipBn = "সুরক্ষার জন্য কলের আগে ওভারলেতে Confirm চাইবে (চাইলে সেটিংস থেকে বন্ধ করতে পারেন)।",
            testPhrase = "call kato"
        ),

        // 7. Chat & Type + Send
        Entry(
            id = "chat_type_send",
            category = Category.CHAT_AI,
            titleEn = "Type messages & press Send",
            titleBn = "মেসেজ লেখা ও Send আইকন চাপা",
            descriptionEn = "Finds and taps unlabeled Send or Search icons right next to the text box.",
            descriptionBn = "নাম/লেবেলহীন Send ও Search আইকনও EditText-এর পাশ থেকে খুঁজে চাপতে পারে।",
            examples = listOf(
                "type hello কেমন আছো",
                "likho আমি এখন আসছি and send",
                "eta send koro",
                "whatsapp e Rahim ke message dao ami aschi",
                "claude e likho explain gravity and send"
            ),
            tipEn = "If you already typed something, just say 'eta send koro' to tap the adjacent Send icon.",
            tipBn = "কিছু টাইপ করে থেমে থাকলে পরে শুধু 'eta send koro' বললেই পাশের Send আইকন চাপবে।",
            testPhrase = "eta send koro"
        ),

        // 8. Utilities & System
        Entry(
            id = "system_utilities",
            category = Category.UTILITIES,
            titleEn = "Alarms, timers, volume & system tools",
            titleBn = "অ্যালার্ম, টাইমার, ভলিউম ও সিস্টেম কমান্ড",
            descriptionEn = "Quickly set alarms, timers, Maps navigation, take screenshots, save notes, and adjust volume.",
            descriptionBn = "দ্রুত অ্যালার্ম, টাইমার, ম্যাপস ন্যাভিগেশন, স্ক্রিনশট, নোট সেভ ও ভলিউম।",
            examples = listOf(
                "7 tay alarm dao",
                "5 minute timer set koro",
                "navigate to Dhanmondi",
                "volume full koro",
                "screenshot nao",
                "wifi settings khulo",
                "sob bondho"
            ),
            tipEn = "In an emergency, say 'sob bondho' or 'stop everything' to halt all running flows.",
            tipBn = "জরুরি অবস্থায় সব চলমান ফ্লো থামাতে বলুন: 'sob bondho' বা 'stop everything'।",
            testPhrase = "5 minute timer set koro"
        )
    )

    fun filter(category: Category, query: String): List<Entry> {
        val q = query.trim().lowercase()
        return entries.filter { entry ->
            val catOk = category == Category.ALL || entry.category == category
            if (!catOk) return@filter false
            if (q.isEmpty()) return@filter true
            entry.titleEn.lowercase().contains(q) ||
                entry.titleBn.lowercase().contains(q) ||
                entry.descriptionEn.lowercase().contains(q) ||
                entry.descriptionBn.lowercase().contains(q) ||
                entry.tipEn.lowercase().contains(q) ||
                entry.tipBn.lowercase().contains(q) ||
                entry.category.labelEn.lowercase().contains(q) ||
                entry.category.labelBn.lowercase().contains(q) ||
                entry.examples.any { it.lowercase().contains(q) }
        }
    }
}
