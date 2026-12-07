package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.banglakeys.app.AssistantPrefs
import com.banglakeys.app.EmojiPanelView
import com.banglakeys.app.EmoStickerPack
import com.banglakeys.app.KeyStyle
import com.banglakeys.app.KeyboardHostLayout
import com.banglakeys.app.Layouts
import com.banglakeys.app.LiveKeyPreset
import com.banglakeys.app.LiveWallpaperRepository
import com.banglakeys.app.NaxxivoHttpClient
import com.banglakeys.app.ThemeAutoSwitcher
import com.banglakeys.app.ThemeStore
import com.banglakeys.app.Themes
import com.banglakeys.app.WebStickerRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LiveWallpaperTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("bk", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("assistant_cfg", Context.MODE_PRIVATE).edit().clear().commit()
        LiveWallpaperRepository.clearCache(context)
        LiveWallpaperRepository.videoDir(context).listFiles()?.forEach { it.delete() }
        LiveWallpaperRepository.refreshDownloadedIds(context)
        WebStickerRepository.clearCache(context)
    }

    @Test
    fun `http client resolves 307 308 relative redirects and www apex fallback urls`() {
        val rel = NaxxivoHttpClient.resolveRedirectUrl(
            "https://naxxivo.online/stickers.json",
            "/assets/stickers/v2.json",
        )
        assertEquals("https://naxxivo.online/assets/stickers/v2.json", rel)

        val upgraded = NaxxivoHttpClient.resolveRedirectUrl(
            "https://www.naxxivo.online/wallpapers.json",
            "http://cdn.naxxivo.online/clips/eye.mp4",
        )
        assertEquals("https://cdn.naxxivo.online/clips/eye.mp4", upgraded)

        val candidates = NaxxivoHttpClient.buildCandidateUrls("https://www.naxxivo.online/stickers.json")
        assertEquals(
            listOf(
                "https://www.naxxivo.online/stickers.json",
                "https://naxxivo.online/stickers.json",
            ),
            candidates,
        )
    }

    @Test
    fun `wallpapers json parser handles categories metadata presets colors and sizes`() {
        val json = """
        {
          "updatedAt": "2026-12-07T18:00:00Z",
          "baseUrl": "https://www.naxxivo.online",
          "categories": [
            { "id": "anime", "label": "Anime Eyes", "labelBn": "অ্যানিমে আই" },
            { "id": "cyber", "label": "Cyber", "labelBn": "সাইবার" }
          ],
          "wallpapers": [
            {
              "id": "purple_red_gaze",
              "title": "Purple & Red Gaze",
              "titleBn": "পার্পল ও রেড গেজ",
              "category": "anime",
              "videoUrl": "/wallpapers/purple-red-gaze.mp4",
              "thumbnailUrl": "/wallpapers/purple-red-gaze.jpg",
              "durationSec": 6,
              "fileSizeKb": 1840,
              "accentColor": "#FF3B6B",
              "secondaryColor": "#8C62FF",
              "keyTintColor": "#141022",
              "keyTextColor": "#FFF5FA",
              "recommendedKeyStyle": "neon",
              "recommendedKeyOpacity": 38,
              "recommendedDimOpacity": 22,
              "isNew": true
            },
            {
              "id": "ice_blade",
              "title": "Ice Blade Aura",
              "category": "cyber",
              "mp4Url": "https://cdn.naxxivo.online/ice_blade.mp4",
              "posterUrl": "https://cdn.naxxivo.online/ice_blade.jpg",
              "duration": 9,
              "sizeKb": 920,
              "recommendedKeyStyle": "3d"
            }
          ]
        }
        """.trimIndent()

        val catalog = LiveWallpaperRepository.parseWallpapersJson(json)
        assertNull(catalog.errorMessage)
        assertEquals(2, catalog.categories.size)
        assertEquals("অ্যানিমে আই", catalog.categories[0].localizedLabel(true))
        assertEquals(2, catalog.items.size)

        val gaze = catalog.items[0]
        assertEquals("https://www.naxxivo.online/wallpapers/purple-red-gaze.mp4", gaze.videoUrl)
        assertEquals("https://www.naxxivo.online/wallpapers/purple-red-gaze.jpg", gaze.thumbnailUrl)
        assertEquals("0:06", gaze.formattedDuration())
        assertEquals("1.8 MB", gaze.formattedSize())
        assertEquals(LiveKeyPreset.NEON, gaze.recommendedPreset)
        assertEquals(38, gaze.recommendedKeyOpacity)
        assertEquals(22, gaze.recommendedDimOpacity)
        assertTrue(gaze.isNew)

        val ice = catalog.items[1]
        assertEquals("920 KB", ice.formattedSize())
        assertEquals(LiveKeyPreset.THREED, ice.recommendedPreset)
    }

    @Test
    fun `applying downloaded live wallpaper configures theme store presets sliders and renders all styles`() {
        val sampleJson = """
        {
          "wallpapers": [
            {
              "id": "gaze_loop",
              "title": "Purple & Red Gaze",
              "category": "anime",
              "videoUrl": "https://www.naxxivo.online/wallpapers/gaze.mp4",
              "accentColor": "#FF3B6B",
              "keyTintColor": "#1A1224",
              "recommendedKeyStyle": "glass",
              "recommendedKeyOpacity": 40,
              "recommendedDimOpacity": 28
            }
          ]
        }
        """.trimIndent()
        val item = LiveWallpaperRepository.parseWallpapersJson(sampleJson).items.first()

        // Without downloaded video file, live_video falls back cleanly and isn't in auto rotation pool
        ThemeStore.setSelectedId(context, Themes.LIVE_VIDEO_ID)
        assertEquals(Themes.darkDefault.id, ThemeStore.resolve(context).id)
        assertFalse(ThemeAutoSwitcher.eligibleThemes(context).any { it.id == Themes.LIVE_VIDEO_ID })

        // Create fake offline .mp4 file matching repository path
        val videoFile = LiveWallpaperRepository.localVideoFile(context, item.id)
        videoFile.writeBytes(ByteArray(512) { 0x42 })
        LiveWallpaperRepository.refreshDownloadedIds(context)
        assertTrue(LiveWallpaperRepository.hasDownloadedVideo(context, item.id))

        LiveWallpaperRepository.applyWallpaper(context, item)
        assertTrue(LiveWallpaperRepository.hasActiveDownloadedVideo(context))
        assertTrue(ThemeAutoSwitcher.eligibleThemes(context).any { it.id == Themes.LIVE_VIDEO_ID })

        val resolved = ThemeStore.resolve(context)
        assertEquals(Themes.LIVE_VIDEO_ID, resolved.id)
        assertTrue(resolved.usesLiveVideo)
        assertEquals(KeyStyle.GLASS, resolved.style)
        assertEquals(28, resolved.bgDimPct)

        // Attach host layout and draw Canvas across all 4 presets (Glass, 3D, Neon, Transparent)
        val host = KeyboardHostLayout(context)
        host.keyboardView.setLayout(Layouts.english(false), "English", 1f)
        host.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST),
        )
        host.layout(0, 0, host.measuredWidth, host.measuredHeight)
        assertEquals(View.VISIBLE, host.videoBackdrop.visibility)
        assertEquals(host.keyboardView.measuredHeight, host.videoBackdrop.measuredHeight)

        val bmp = Bitmap.createBitmap(
            host.keyboardView.measuredWidth.coerceAtLeast(1),
            host.keyboardView.measuredHeight.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bmp)

        for (preset in LiveKeyPreset.entries) {
            ThemeStore.applyLiveKeyPreset(context, preset)
            host.reloadTheme()
            assertEquals(preset.keyStyle, ThemeStore.resolve(context).style)
            host.keyboardView.draw(canvas)
        }

        // Privacy mode hides video backdrop cleanly
        host.setLiveVideoPrivacyMode(true)
        host.keyboardView.setEmoPrivacyMode(true)
        host.keyboardView.draw(canvas)

        // Delete offline file restores fallback gracefully
        LiveWallpaperRepository.deleteDownloadedWallpaper(context, item.id)
        assertFalse(LiveWallpaperRepository.hasActiveDownloadedVideo(context))
        assertEquals(Themes.AUTO_ID, ThemeStore.selectedId(context))
    }

    @Test
    fun `web sticker repository parses multi-schema json direct urls and renders sync state in panel`() {
        val multiSchema = """
        {
          "categories": [
            {
              "name": "Cute",
              "items": [
                {
                  "id": "hi_wave",
                  "title": "Wave",
                  "mediaUrl": "/stickers/wave.png",
                  "gifUrl": "/stickers/wave.gif"
                }
              ]
            }
          ]
        }
        """.trimIndent()
        val parsed = WebStickerRepository.parseStickersJson(multiSchema)
        assertEquals(1, parsed.size)
        assertEquals("https://www.naxxivo.online/stickers/wave.png", parsed[0].remoteImageUrl)
        assertEquals("https://www.naxxivo.online/stickers/wave.gif", parsed[0].remoteWebpUrl)
        assertTrue(parsed[0].isAnimatedWebSticker)

        // Bare URL array schema
        val bareArr = WebStickerRepository.parseStickersJson(
            """["https://www.naxxivo.online/s1.webp", "/s2.png"]"""
        )
        assertEquals(2, bareArr.size)
        assertEquals("https://www.naxxivo.online/s2.png", bareArr[1].remoteImageUrl)

        // Direct image URL insertion works immediately offline
        val custom = WebStickerRepository.addDirectStickerUrl(context, "https://www.naxxivo.online/my_cat.png", "My Cat")
        assertNotNull(custom)
        assertEquals(1, WebStickerRepository.currentStickers(context).size)

        WebStickerRepository.removeDirectSticker(context, custom!!.id)
        assertTrue(WebStickerRepository.currentStickers(context).isEmpty())

        // Empty Web Stickers grid displays actionable Sync button cleanly
        val panel = EmojiPanelView(context)
        panel.selectStickerPack(EmoStickerPack.WEB_STICKERS)
        val syncBtn = panel.findViewWithTag<View>("sticker_web_sync_btn")
        assertNotNull(syncBtn)
    }
}
