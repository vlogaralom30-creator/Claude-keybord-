package com.banglakeys.app

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Paint
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.text.BreakIterator
import java.util.concurrent.ConcurrentHashMap

enum class EmojiCategory(
    val id: String,
    val icon: String,
    val titleEn: String,
    val titleBn: String,
) {
    RECENT("recent", "🕒", "Recent", "সাম্প্রতিক"),
    SMILEYS("smileys", "😀", "Smileys & Emotion", "হাসি ও আবেগ"),
    PEOPLE("people", "👋", "People & Body", "মানুষ ও অঙ্গভঙ্গি"),
    NATURE("nature", "🐻", "Animals & Nature", "প্রাণী ও প্রকৃতি"),
    FOOD("food", "🍔", "Food & Drink", "খাবার ও পানীয়"),
    TRAVEL("travel", "✈️", "Travel & Places", "ভ্রমণ ও স্থান"),
    ACTIVITIES("activities", "⚽", "Activities", "খেলা ও কার্যক্রম"),
    OBJECTS("objects", "💡", "Objects", "বস্তু ও সরঞ্জাম"),
    SYMBOLS_FLAGS("symbols", "❤️", "Symbols & Flags", "প্রতীক ও পতাকা");

    val title: String get() = titleEn

    fun title(isBn: Boolean): String = if (isBn) titleBn else titleEn
}

/**
 * Curated categorized emoji catalog + local persistence for Recent Emojis
 * and remembered skin-tone variants.
 */
class EmojiRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val recentList: MutableList<String> = ArrayList()
    private val skinToneMap: MutableMap<String, String> = LinkedHashMap()

    init {
        reload()
    }

    fun reload() {
        recentList.clear()
        skinToneMap.clear()
        val recentRaw = prefs.getString(KEY_RECENTS, null)
        if (!recentRaw.isNullOrBlank()) {
            try {
                val arr = JSONArray(recentRaw)
                for (i in 0 until arr.length()) {
                    val e = arr.optString(i)
                    if (e.isNotEmpty() && !recentList.contains(e)) recentList.add(e)
                }
            } catch (_: Exception) {
            }
        }
        ensureDefaultsSeeded()
        val tonesRaw = prefs.getString(KEY_TONES, null)
        if (!tonesRaw.isNullOrBlank()) {
            try {
                val obj = JSONObject(tonesRaw)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optString(k)
                    if (k.isNotEmpty() && v.isNotEmpty()) skinToneMap[k] = v
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun ensureDefaultsSeeded() {
        var added = false
        for (fallback in DEFAULT_RECENTS) {
            if (recentList.size >= MAX_RECENTS) break
            if (!recentList.contains(fallback)) {
                recentList.add(fallback)
                added = true
            }
        }
        if (added) saveRecents()
    }

    fun recents(): List<String> = recentList.toList()

    fun hasRecents(): Boolean = recentList.isNotEmpty()

    fun recordRecent(emoji: String) {
        val clean = emoji.trim()
        if (clean.isEmpty()) return
        recentList.remove(clean)
        recentList.add(0, clean)
        while (recentList.size > MAX_RECENTS) recentList.removeAt(recentList.size - 1)
        saveRecents()
    }

    fun clearRecents() {
        recentList.clear()
        ensureDefaultsSeeded()
    }

    fun emojisFor(category: EmojiCategory): List<String> {
        if (category == EmojiCategory.RECENT) return recents()
        val raw = supportedCatalogFor(category)
        if (category != EmojiCategory.PEOPLE) return raw
        return raw.map { base -> preferredEmoji(base) }
    }

    fun preferredEmoji(emoji: String): String {
        val base = stripToneModifiers(emoji)
        return skinToneMap[base] ?: emoji
    }

    fun skinTonePreferenceCount(): Int = skinToneMap.size

    fun setPreferredSkinTone(emoji: String, variant: String) {
        val base = stripToneModifiers(emoji)
        if (variant == base) {
            skinToneMap.remove(base)
        } else {
            skinToneMap[base] = variant
        }
        saveTones()
    }

    fun supportsSkinTone(emoji: String): Boolean {
        val stripped = stripToneModifiers(emoji)
        return stripped in SKIN_TONE_BASES
    }

    fun skinToneVariants(emoji: String): List<String> {
        val base = stripToneModifiers(emoji)
        if (base !in SKIN_TONE_BASES) return emptyList()
        val stem = if (base.endsWith(VARIATION_SELECTOR)) base.dropLast(1) else base
        return buildList(6) {
            add(base)
            for (tone in SKIN_TONE_MODIFIERS) {
                add(stem + tone)
            }
        }
    }

    private fun saveRecents() {
        val arr = JSONArray()
        for (e in recentList) arr.put(e)
        prefs.edit().putString(KEY_RECENTS, arr.toString()).commit()
    }

    private fun saveTones() {
        val obj = JSONObject()
        for ((k, v) in skinToneMap) obj.put(k, v)
        prefs.edit().putString(KEY_TONES, obj.toString()).commit()
    }

    companion object {
        private const val PREFS_NAME = "bk_emoji"
        private const val KEY_RECENTS = "recent_emojis"
        private const val KEY_TONES = "skin_tones"
        private const val MAX_RECENTS = 40
        private const val VARIATION_SELECTOR = '\uFE0F'

        private val DEFAULT_RECENTS = listOf(
            "😂", "❤️", "🤣", "👍", "😭", "🙏", "😘", "🥰",
            "😍", "😊", "🔥", "😁", "🎉", "🥺", "✨", "😅",
            "🙂", "😎", "🥳", "🤗", "💔", "🤩", "💯", "👋",
        )

        private val SKIN_TONE_MODIFIERS = listOf("🏻", "🏼", "🏽", "🏾", "🏿")
        private val filteredCatalogCache = ConcurrentHashMap<EmojiCategory, List<String>>()

        private val glyphPaint: Paint? by lazy {
            try {
                Paint().apply { textSize = 32f }
            } catch (_: Throwable) {
                null
            }
        }

        private val hasEmojiFont: Boolean by lazy {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return@lazy false
            try {
                glyphPaint?.hasGlyph("😀") == true
            } catch (_: Throwable) {
                false
            }
        }

        fun supportedCatalogFor(category: EmojiCategory): List<String> {
            if (category == EmojiCategory.RECENT) return emptyList()
            filteredCatalogCache[category]?.let { return it }
            val raw = CATALOG[category].orEmpty()
            val resolved = if (!hasEmojiFont || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                raw
            } else {
                val p = glyphPaint
                if (p == null) raw else raw.filter { emoji -> isRenderableEmoji(p, emoji) }
            }
            val finalOut = if (resolved.isEmpty()) raw else resolved
            filteredCatalogCache[category] = finalOut
            return finalOut
        }

        private fun isRenderableEmoji(paint: Paint, emoji: String): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
            return try {
                if (paint.hasGlyph(emoji)) return true
                // Variation-selector or ZWJ sequences may return false in hasGlyph on some OEMs even though
                // base glyph renders cleanly; keep if stripping FE0F has a glyph or width > 0.
                val noVs = emoji.replace("\uFE0F", "")
                if (noVs != emoji && paint.hasGlyph(noVs)) return true
                false
            } catch (_: Throwable) {
                true
            }
        }

        fun stripToneModifiers(emoji: String): String {
            var out = emoji
            for (tone in SKIN_TONE_MODIFIERS) {
                out = out.replace(tone, "")
            }
            if (out in VARIATION_RESTORE_MAP) {
                return VARIATION_RESTORE_MAP.getValue(out)
            }
            return out
        }

        fun deleteLastGrapheme(text: String): String {
            if (text.isEmpty()) return ""
            val it = BreakIterator.getCharacterInstance()
            it.setText(text)
            val end = it.last()
            val prev = it.previous()
            if (prev == BreakIterator.DONE || prev < 0 || end <= prev) {
                return text.dropLast(1)
            }
            return text.substring(0, prev)
        }

        private val VARIATION_RESTORE_MAP = mapOf(
            "✌" to "✌️",
            "☝" to "☝️",
            "🖐" to "🖐️",
            "✍" to "✍️",
            "🏋" to "🏋️",
            "⛹" to "⛹️",
            "🕵" to "🕵️",
        )

        private val SKIN_TONE_BASES = setOf(
            "👋", "🤚", "🖐️", "✋", "🖖", "👌", "🤌", "🤏", "✌️", "🤞", "🤟", "🤘",
            "🤙", "👈", "👉", "👆", "🖕", "👇", "☝️", "👍", "👎", "✊", "👊", "🤛",
            "🤜", "👏", "🙌", "🫶", "👐", "🤲", "🙏", "✍️", "💅", "🤳", "💪", "🦵",
            "🦶", "👂", "🦻", "👃", "👶", "🧒", "👦", "👧", "🧑", "👨", "👩", "🧓",
            "👴", "👵", "👮", "🕵️", "💂", "👷", "🤴", "👸", "👳", "👲", "🧕", "🤵",
            "👰", "🤰", "🤱", "👼", "🎅", "🤶", "🦸", "🦹", "🧙", "🧚", "🧛", "🧜",
            "🧝", "💆", "💇", "🚶", "🏃", "💃", "🕺", "🧖", "🧗", "🏋️", "⛹️", "🏊",
            "🚴", "🛌", "🛀",
        )

        private val CATALOG: Map<EmojiCategory, List<String>> = mapOf(
            EmojiCategory.SMILEYS to listOf(
                "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂",
                "🙂", "🙃", "🫠", "😉", "😊", "😇", "🥰", "😍",
                "🤩", "😘", "😗", "☺️", "😚", "😙", "🥲", "😋",
                "😛", "😜", "🤪", "😝", "🤑", "🤗", "🤭", "🫢",
                "🫣", "🤫", "🤔", "🫡", "🤐", "🤨", "😐", "😑",
                "😶", "🫥", "😏", "😒", "🙄", "😬", "🤥", "😌",
                "😔", "😪", "🤤", "😴", "😷", "🤒", "🤕", "🤢",
                "🤮", "🤧", "🥵", "🥶", "🥴", "😵", "🤯", "🤠",
                "🥳", "🥸", "😎", "🤓", "🧐", "😕", "🫤", "😟",
                "🙁", "☹️", "😮", "😯", "😲", "😳", "🥺", "🥹",
                "😦", "😧", "😨", "😰", "😥", "😢", "😭", "😱",
                "😖", "😣", "😞", "😓", "😩", "😫", "🥱", "😤",
                "😡", "😠", "🤬", "😈", "👿", "💀", "☠️", "💩",
                "🤡", "👹", "👺", "👻", "👽", "👾", "🤖", "😺",
                "😸", "😹", "😻", "😼", "😽", "🙀", "😿", "😾",
                "💋", "💌", "💘", "💝", "💖", "💗", "💓", "💞",
                "💕", "💟", "❣️", "💔", "❤️", "🩷", "🧡", "💛",
                "💚", "💙", "🩵", "💜", "🤎", "🖤", "🩶", "🤍",
                "💯", "💢", "💥", "💫", "💦", "💨", "🕳️", "💬",
                "💭", "💤",
            ),
            EmojiCategory.PEOPLE to listOf(
                "👋", "🤚", "🖐️", "✋", "🖖", "👌", "🤌", "🤏",
                "✌️", "🤞", "🫰", "🤟", "🤘", "🤙", "👈", "👉",
                "👆", "🖕", "👇", "☝️", "🫵", "👍", "👎", "✊",
                "👊", "🤛", "🤜", "👏", "🙌", "🫶", "👐", "🤲",
                "🤝", "🙏", "✍️", "💅", "🤳", "💪", "🦾", "🦵",
                "🦶", "👂", "🦻", "👃", "🧠", "🫀", "🫁", "🦷",
                "🦴", "👀", "👁️", "👅", "👄", "🫦", "👶", "🧒",
                "👦", "👧", "🧑", "👨", "👩", "🧓", "👴", "👵",
                "👮", "🕵️", "💂", "👷", "🤴", "👸", "👳", "👲",
                "🧕", "🤵", "👰", "🤰", "🤱", "👼", "🎅", "🤶",
                "🦸", "🦹", "🧙", "🧚", "🧛", "🧜", "🧝", "🧞",
                "🧟", "💆", "💇", "🚶", "🏃", "💃", "🕺", "👯",
                "🧖", "🧗", "🏋️", "⛹️", "🏊", "🚴", "🛌", "🛀",
                "🗣️", "👤", "👥", "🫂", "👪", "🧑‍🤝‍🧑", "👫", "👬",
                "👭",
            ),
            EmojiCategory.NATURE to listOf(
                "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼",
                "🐻‍❄️", "🐨", "🐯", "🦁", "🐮", "🐷", "🐽", "🐸",
                "🐵", "🙈", "🙉", "🙊", "🐒", "🐔", "🐧", "🐦",
                "🐤", "🐣", "🐥", "🦆", "🦅", "🦉", "🦇", "🐺",
                "🐗", "🐴", "🦄", "🐝", "🪱", "🐛", "🦋", "🐌",
                "🐞", "🐜", "🪰", "🪲", "🪳", "🦟", "🦗", "🕷️",
                "🐢", "🐍", "🦎", "🦖", "🦕", "🐙", "🦑", "🦐",
                "🦞", "🦀", "🐡", "🐠", "🐟", "🐬", "🐳", "🐋",
                "🦈", "🐊", "🐅", "🐆", "🦓", "🦍", "🦧", "🐘",
                "🦛", "🦏", "🐪", "🐫", "🦒", "🦘", "🐃", "🐂",
                "🐄", "🐎", "🐖", "🐏", "🐑", "🦙", "🐐", "🦌",
                "🐕", "🐩", "🐈", "🐓", "🦚", "🦜", "🦢", "🦩",
                "🕊️", "🐇", "🦝", "🦨", "🦡", "🦦", "🦥", "🐁",
                "🐀", "🐿️", "🦔", "🐾", "🐉", "🐲", "🌵", "🎄",
                "🌲", "🌳", "🌴", "🌱", "🌿", "☘️", "🍀", "🎍",
                "🪴", "🎋", "🍃", "🍂", "🍁", "🍄", "🌾", "💐",
                "🌷", "🌹", "🥀", "🌺", "🌸", "🌼", "🌻", "🌞",
                "🌝", "🌛", "🌜", "🌚", "🌕", "🌖", "🌗", "🌘",
                "🌑", "🌒", "🌓", "🌔", "🌙", "🌎", "🌍", "🌏",
                "🪐", "💫", "⭐", "🌟", "✨", "⚡", "☄️", "💥",
                "🔥", "🌪️", "🌈", "☀️", "🌤️", "⛅", "🌥️", "☁️",
                "🌦️", "🌧️", "⛈️", "🌩️", "🌨️", "❄️", "☃️", "⛄",
                "🌬️", "💨", "💧", "💦", "☔", "☂️", "🌊", "🌫️",
            ),
            EmojiCategory.FOOD to listOf(
                "🍏", "🍎", "🍐", "🍊", "🍋", "🍌", "🍉", "🍇",
                "🍓", "🫐", "🍈", "🍒", "🍑", "🥭", "🍍", "🥥",
                "🥝", "🍅", "🍆", "🥑", "🥦", "🥬", "🥒", "🌶️",
                "🫑", "🌽", "🥕", "🫒", "🧄", "🧅", "🥔", "🍠",
                "🥐", "🥯", "🍞", "🥖", "🥨", "🧀", "🥚", "🍳",
                "🧈", "🥞", "🧇", "🥓", "🥩", "🍗", "🍖", "🦴",
                "🌭", "🍔", "🍟", "🍕", "🫓", "🥪", "🥙", "🧆",
                "🌮", "🌯", "🫔", "🥗", "🥘", "🫕", "🥫", "🍝",
                "🍜", "🍲", "🍛", "🍣", "🍱", "🥟", "🦪", "🍤",
                "🍙", "🍚", "🍘", "🍥", "🥠", "🥮", "🍢", "🍡",
                "🍧", "🍨", "🍦", "🥧", "🧁", "🍰", "🎂", "🍮",
                "🍭", "🍬", "🍫", "🍿", "🍩", "🍪", "🌰", "🥜",
                "🍯", "🥛", "🍼", "☕", "🫖", "🍵", "🧃", "🥤",
                "🧋", "🍶", "🍺", "🍻", "🥂", "🍷", "🥃", "🍸",
                "🍹", "🧉", "🍾", "🧊", "🥄", "🍴", "🍽️", "🥣",
                "🥡", "🥢", "🧂",
            ),
            EmojiCategory.TRAVEL to listOf(
                "🚗", "🚕", "🚙", "🚌", "🚎", "🏎️", "🚓", "🚑",
                "🚒", "🚐", "🛻", "🚚", "🚛", "🚜", "🦯", "🦽",
                "🦼", "🛴", "🚲", "🛵", "🏍️", "🛺", "🚨", "🚔",
                "🚍", "🚘", "🚖", "🛞", "🚡", "🚠", "🚟", "🚃",
                "🚋", "🚞", "🚝", "🚄", "🚅", "🚈", "🚂", "🚆",
                "🚇", "🚊", "🚉", "✈️", "🛫", "🛬", "🛩️", "💺",
                "🛰️", "🚀", "🛸", "🚁", "🛶", "⛵", "🚤", "🛥️",
                "🛳️", "⛴️", "🚢", "⚓", "🛟", "⛽", "🚧", "🚦",
                "🚥", "🗺️", "🗿", "🗽", "🗼", "🏰", "🏯", "🏟️",
                "🎡", "🎢", "🎠", "⛲", "⛱️", "🏖️", "🏝️", "🏜️",
                "🌋", "⛰️", "🏔️", "🗻", "🏕️", "⛺", "🛖", "🏠",
                "🏡", "🏘️", "🏚️", "🏗️", "🏭", "🏢", "🏬", "🏣",
                "🏤", "🏥", "🏦", "🏨", "🏪", "🏫", "🏩", "💒",
                "🏛️", "⛪", "🕌", "🕍", "🛕", "🕋", "⛩️", "🛤️",
                "🛣️", "🗾", "🎑", "🏞️", "🌅", "🌄", "🌠", "🎇",
                "🎆", "🌇", "🌆", "🏙️", "🌃", "🌌", "🌉", "🌁",
            ),
            EmojiCategory.ACTIVITIES to listOf(
                "⚽", "🏀", "🏈", "⚾", "🥎", "🎾", "🏐", "🏉",
                "🥏", "🎱", "🪀", "🏓", "🏸", "🏒", "🏑", "🥍",
                "🏏", "🪃", "🥅", "⛳", "🪁", "🏹", "🎣", "🤿",
                "🥊", "🥋", "🎽", "🛹", "🛼", "🛷", "⛸️", "🥌",
                "🎿", "⛷️", "🏂", "🪂", "🏆", "🥇", "🥈", "🥉",
                "🏅", "🎖️", "🏵️", "🎗️", "🎫", "🎟️", "🎪", "🤹",
                "🎭", "🩰", "🎨", "🎬", "🎤", "🎧", "🎼", "🎹",
                "🥁", "🪘", "🎷", "🎺", "🪗", "🎸", "🪕", "🎻",
                "🎲", "♟️", "🎯", "🎳", "🎮", "🎰", "🧩", "🪄",
                "🎉", "🎊", "🎈", "🎁", "🎀", "🪅", "🪩", "🧨",
                "✨", "🎃", "🎄", "🎆", "🎇", "🧧", "🎎", "🎏",
                "🎐", "🎑",
            ),
            EmojiCategory.OBJECTS to listOf(
                "⌚", "📱", "📲", "💻", "⌨️", "🖥️", "🖨️", "🖱️",
                "🖲️", "🕹️", "🗜️", "💽", "💾", "💿", "📀", "📼",
                "📷", "📸", "📹", "🎥", "📽️", "🎞️", "📞", "☎️",
                "📟", "📠", "📺", "📻", "🎙️", "🎚️", "🎛️", "🧭",
                "⏱️", "⏲️", "⏰", "🕰️", "⌛", "⏳", "📡", "🔋",
                "🔌", "💡", "🔦", "🕯️", "🪔", "🧯", "🛢️", "💸",
                "💵", "💴", "💶", "💷", "🪙", "💰", "💳", "💎",
                "⚖️", "🪜", "🧰", "🪛", "🔧", "🔨", "⚒️", "🛠️",
                "⛏️", "🪚", "🔩", "⚙️", "🪤", "🧱", "⛓️", "🧲",
                "🔫", "💣", "🧨", "🪓", "🔪", "🗡️", "⚔️", "🛡️",
                "🚬", "⚰️", "🪦", "⚱️", "🏺", "🔮", "📿", "🧿",
                "💈", "⚗️", "🔭", "🔬", "🕳️", "🩹", "🩺", "💊",
                "💉", "🩸", "🧬", "🦠", "🧫", "🧪", "🌡️", "🧹",
                "🪠", "🧺", "🧻", "🚽", "🚰", "🚿", "🛁", "🧼",
                "🪥", "🪒", "🧽", "🪣", "🧴", "🛎️", "🔑", "🗝️",
                "🚪", "🪑", "🛋️", "🛏️", "🛌", "🧸", "🪆", "🖼️",
                "🛍️", "🛒", "🎁", "🎈", "🎀", "📜", "📃", "📄",
                "📑", "🧾", "📊", "📈", "📉", "🗒️", "🗓️", "📆",
                "📅", "🗑️", "📇", "🗃️", "🗳️", "🗄️", "📋", "📁",
                "📂", "🗂️", "🗞️", "📰", "📓", "📔", "📒", "📕",
                "📗", "📘", "📙", "📚", "📖", "🔖", "🧷", "🔗",
                "📎", "🖇️", "📐", "📏", "🧮", "📌", "📍", "✂️",
                "🖊️", "🖋️", "✒️", "🖌️", "🖍️", "📝", "✏️", "🔍",
                "🔎", "🔏", "🔐", "🔒", "🔓",
            ),
            EmojiCategory.SYMBOLS_FLAGS to listOf(
                "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍",
                "🤎", "💔", "❣️", "💕", "💞", "💓", "💗", "💖",
                "💘", "💝", "💟", "☮️", "✝️", "☪️", "🕉️", "☸️",
                "✡️", "🔯", "🕎", "☯️", "☦️", "🛐", "⛎", "♈",
                "♉", "♊", "♋", "♌", "♍", "♎", "♏", "♐",
                "♑", "♒", "♓", "🆔", "⚛️", "🉑", "☢️", "☣️",
                "📴", "📳", "🆚", "💮", "🉐", "㊙️", "㊗️", "🈴",
                "🈵", "🈹", "🈲", "🅰️", "🅱️", "🆎", "🆑", "🅾️",
                "🆘", "❌", "⭕", "🛑", "⛔", "📛", "🚫", "💯",
                "💢", "♨️", "🚷", "🚯", "🚳", "🚱", "🔞", "📵",
                "🚭", "❗", "❕", "❓", "❔", "‼️", "⁉️", "🔅",
                "🔆", "〽️", "⚠️", "🚸", "🔱", "⚜️", "🔰", "♻️",
                "✅", "🈯", "💹", "❇️", "✳️", "❎", "🌐", "💠",
                "🌀", "💤", "🏧", "🚾", "♿", "🅿️", "🛂", "🛃",
                "🛄", "🛅", "🚹", "🚺", "🚼", "⚧️", "🚻", "🚮",
                "🎦", "📶", "🈁", "🔣", "ℹ️", "🔤", "🔡", "🔠",
                "🆖", "🆗", "🆙", "🆒", "🆕", "🆓", "0️⃣", "1️⃣",
                "2️⃣", "3️⃣", "4️⃣", "5️⃣", "6️⃣", "7️⃣", "8️⃣", "9️⃣",
                "🔟", "🔢", "#️⃣", "*️⃣", "⏏️", "▶️", "⏸️", "⏯️",
                "⏹️", "⏺️", "⏭️", "⏮️", "⏩", "⏪", "⏫", "⏬",
                "◀️", "🔼", "🔽", "➡️", "⬅️", "⬆️", "⬇️", "↗️",
                "↘️", "↙️", "↖️", "↕️", "↔️", "↪️", "↩️", "⤴️",
                "⤵️", "🔀", "🔁", "🔂", "🔄", "🔃", "🎵", "🎶",
                "➕", "➖", "➗", "✖️", "♾️", "💲", "💱", "™️",
                "©️", "®️", "〰️", "➰", "➿", "🔚", "🔙", "🔛",
                "🔝", "🔜", "✔️", "☑️", "🔘", "🔴", "🟠", "🟡",
                "🟢", "🔵", "🟣", "⚫", "⚪", "🟤", "🔺", "🔻",
                "🔸", "🔹", "🔶", "🔷", "🔳", "🔲", "▪️", "▫️",
                "◾", "◽", "◼️", "◻️", "🟥", "🟧", "🟨", "🟩",
                "🟦", "🟪", "⬛", "⬜", "🟫", "🔈", "🔇", "🔉",
                "🔊", "🔔", "🔕", "📣", "📢", "👁️‍🗨️", "💬", "💭",
                "🗯️", "♠️", "♣️", "♥️", "♦️", "🃏", "🎴", "🀄",
                "🕐", "🕑", "🕒", "🕓", "🕔", "🕕", "🕖", "🕗",
                "🕘", "🕙", "🕚", "🕛", "🏳️", "🏴", "🏁", "🚩",
                "🏳️‍🌈", "🏳️‍⚧️", "🇧🇩", "🇮🇳", "🇵🇰", "🇸🇦", "🇦🇪", "🇬🇧",
                "🇺🇸", "🇨🇦", "🇦🇺", "🇩🇪", "🇫🇷", "🇯🇵", "🇰🇷", "🇨🇳",
                "🇹🇷", "🇲🇾", "🇸🇬", "🇮🇩", "🇧🇷", "🇮🇹", "🇪🇸", "🇶🇦",
            ),
        )
    }
}
