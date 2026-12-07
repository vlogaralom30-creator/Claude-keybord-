package com.banglakeys.app

import android.content.Context

/**
 * Stores and manages recently used Emo Stickers in most-recently-used order.
 * Recent stickers are always pre-seeded and never cleared manually; newly sent
 * stickers bubble straight to the front.
 */
class EmoStickerRepository(private val context: Context) {

    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val recentIds = ArrayList<String>(MAX_RECENTS)

    init {
        reload()
    }

    private fun findStickerById(id: String): EmoStickerSpec? =
        EmoStickerCatalog.findById(id) ?: WebStickerRepository.findById(context, id)

    fun reload() {
        WebStickerRepository.loadCached(context)
        recentIds.clear()
        val raw = prefs.getString(KEY_RECENTS, null)
        val parsed = if (raw.isNullOrBlank()) {
            DEFAULT_RECENT_IDS
        } else {
            raw.split(SEP)
                .map { it.trim() }
                .filter { findStickerById(it) != null }
        }
        val finalIds = if (parsed.isEmpty()) DEFAULT_RECENT_IDS else parsed
        for (id in finalIds) {
            if (!recentIds.contains(id) && findStickerById(id) != null) {
                recentIds.add(id)
                if (recentIds.size >= MAX_RECENTS) break
            }
        }
    }

    fun recentIds(): List<String> = recentIds.toList()

    fun hasRecents(): Boolean = recentIds.isNotEmpty()

    fun recordRecent(stickerId: String) {
        if (findStickerById(stickerId) == null) return
        recentIds.remove(stickerId)
        recentIds.add(0, stickerId)
        if (recentIds.size > MAX_RECENTS) {
            recentIds.subList(MAX_RECENTS, recentIds.size).clear()
        }
        prefs.edit().putString(KEY_RECENTS, recentIds.joinToString(SEP)).apply()
    }

    fun stickersFor(pack: EmoStickerPack): List<EmoStickerSpec> {
        return when (pack) {
            EmoStickerPack.RECENT -> recentIds.mapNotNull { findStickerById(it) }
            EmoStickerPack.WEB_STICKERS -> WebStickerRepository.currentStickers(context)
            else -> EmoStickerCatalog.stickersInPack(pack)
        }
    }

    companion object {
        private const val PREFS_NAME = "bk_stickers"
        private const val KEY_RECENTS = "recent_sticker_ids"
        private const val SEP = ","
        private const val MAX_RECENTS = 24

        val DEFAULT_RECENT_IDS = listOf(
            "emo_asilam",
            "bn_haha",
            "love_kiss",
            "squad_zuki_fire",
            "bn_ki_khobor",
            "emo_busy",
            "love_miss_u",
            "bn_oshadharon",
        )
    }
}
