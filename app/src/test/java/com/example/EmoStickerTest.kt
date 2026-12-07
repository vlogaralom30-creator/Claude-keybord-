package com.example

import android.content.Context
import android.content.pm.ProviderInfo
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.InputContentInfo
import android.widget.ImageView
import androidx.core.content.FileProvider
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.test.core.app.ApplicationProvider
import com.banglakeys.app.AssistantPrefs
import com.banglakeys.app.EmoStickerCatalog
import com.banglakeys.app.EmoStickerDelivery
import com.banglakeys.app.EmoStickerPack
import com.banglakeys.app.EmoStickerRenderer
import com.banglakeys.app.EmoStickerRepository
import com.banglakeys.app.EmoStickerSpec
import com.banglakeys.app.EmojiPanelView
import com.banglakeys.app.KeyboardHostLayout
import com.banglakeys.app.Layouts
import com.banglakeys.app.StickerSendResult
import com.banglakeys.app.WebStickerRepository
import com.banglakeys.app.robot.EmoForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class EmoStickerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("bk_stickers", Context.MODE_PRIVATE).edit().clear().commit()
        WebStickerRepository.clearCache(context)
        File(context.cacheDir, "stickers").deleteRecursively()
        File(context.cacheDir, "web_stickers").deleteRecursively()

        // Ensure Robolectric has FileProvider registered cleanly
        runCatching {
            val info = ProviderInfo().apply {
                authority = "${context.packageName}.fileprovider"
                grantUriPermissions = true
            }
            val meta = Bundle().apply {
                putInt("android.support.FILE_PROVIDER_PATHS", R.xml.sticker_file_paths)
            }
            info.metaData = meta
            val pm = context.packageManager
            val provider = FileProvider()
            provider.attachInfo(context, info)
            Shadows.shadowOf(pm).addOrUpdateProvider(info)
        }
    }

    @Test
    fun `catalog contains rich packs and resolves active vs squad characters accurately`() {
        for (pack in EmoStickerPack.values()) {
            if (pack != EmoStickerPack.RECENT && pack != EmoStickerPack.WEB_STICKERS) {
                val items = EmoStickerCatalog.stickersInPack(pack)
                assertTrue("Pack ${pack.id} must have stickers", items.size >= 8)
            }
        }
        val myEmoFirst = EmoStickerCatalog.stickersInPack(EmoStickerPack.MY_EMO).first()
        assertEquals(EmoForm.ZUKI_FOX, myEmoFirst.resolveForm(EmoForm.ZUKI_FOX))
        assertEquals(EmoForm.PURPLE_BODY, myEmoFirst.resolveForm(EmoForm.PURPLE_BODY))

        val squadZuki = EmoStickerCatalog.findById("squad_zuki_fire")!!
        assertEquals(EmoForm.ZUKI_FOX, squadZuki.resolveForm(EmoForm.BLUE_BODY))
    }

    @Test
    fun `repository pre-seeds default recent stickers and persists MRU order`() {
        val repo = EmoStickerRepository(context)
        assertTrue(repo.hasRecents())
        assertEquals(EmoStickerRepository.DEFAULT_RECENT_IDS.size, repo.stickersFor(EmoStickerPack.RECENT).size)

        repo.recordRecent("love_party")
        val reloaded = EmoStickerRepository(context)
        assertEquals("love_party", reloaded.recentIds().first())

        reloaded.recordRecent("unknown_non_existent_id")
        assertEquals("love_party", reloaded.recentIds().first())
    }

    @Test
    fun `renderer generates non-empty 512px sticker bitmaps across all EMO forms`() {
        val spec = EmoStickerCatalog.findById("emo_asilam")!!
        for (form in EmoForm.entries) {
            val bmp = EmoStickerRenderer.renderStickerBitmap(spec, form, 512)
            assertEquals(512, bmp.width)
            assertEquals(512, bmp.height)
            assertEquals(Bitmap.Config.ARGB_8888, bmp.config)

            val baos = java.io.ByteArrayOutputStream()
            assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 100, baos))
            assertTrue("Encoded sticker for $form should not be empty", baos.size() > 256)
        }
        val thumbFox = EmoStickerRenderer.getOrRenderThumbnail(spec, EmoForm.ZUKI_FOX, 168)
        val thumbSlime = EmoStickerRenderer.getOrRenderThumbnail(spec, EmoForm.SLIME_V4, 168)
        assertFalse(thumbFox === thumbSlime)
        assertFalse(
            EmoStickerRenderer.cacheKey(spec, EmoForm.ZUKI_FOX, 512) ==
                EmoStickerRenderer.cacheKey(spec, EmoForm.SLIME_V4, 512),
        )
    }

    @Test
    fun `delivery resolves accepted mime types, writes webp sticker files, and handles commitContent or fallback`() {
        val plainEditor = EditorInfo()
        assertNull(EmoStickerDelivery.preferredImageMimeType(plainEditor))

        val webpEditor = EditorInfo().apply {
            packageName = "com.whatsapp"
        }
        EditorInfoCompat.setContentMimeTypes(webpEditor, arrayOf("image/webp", "image/png"))
        assertEquals("image/webp", EmoStickerDelivery.preferredImageMimeType(webpEditor))

        val pngOnlyEditor = EditorInfo()
        EditorInfoCompat.setContentMimeTypes(pngOnlyEditor, arrayOf("image/png"))
        assertEquals("image/png", EmoStickerDelivery.preferredImageMimeType(pngOnlyEditor))

        val spec = EmoStickerCatalog.findById("bn_haha")!!
        val webpFile = EmoStickerDelivery.materializeStickerFile(context, spec, EmoForm.BLUE_BODY, EmoStickerDelivery.MIME_WEBP)
        assertTrue(webpFile.exists())
        assertTrue(webpFile.length() > 512L)
        assertEquals("stickers", webpFile.parentFile?.name)

        // Plain editor falls back to Banglish caption text
        val committedTexts = mutableListOf<String>()
        val fakeBaseIc = object : InputConnectionWrapper(null, true) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                committedTexts.add(text?.toString().orEmpty())
                return true
            }

            override fun commitContent(
                inputContentInfo: InputContentInfo,
                flags: Int,
                opts: Bundle?,
            ): Boolean = false
        }

        val fallbackResult = EmoStickerDelivery.sendOrFallback(
            context,
            fakeBaseIc,
            plainEditor,
            spec,
            EmoForm.BLUE_BODY,
        )
        assertTrue(fallbackResult is StickerSendResult.SentCaptionFallback)
        assertEquals(listOf(spec.fallbackText), committedTexts)

        // When target editor supports image/webp and commitContent returns true -> SentRichImage
        var receivedUri: String? = null
        val richIc = object : InputConnectionWrapper(null, true) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                committedTexts.add(text?.toString().orEmpty())
                return true
            }

            override fun commitContent(
                inputContentInfo: InputContentInfo,
                flags: Int,
                opts: Bundle?,
            ): Boolean {
                receivedUri = inputContentInfo.contentUri.toString()
                return true
            }
        }
        val richResult = EmoStickerDelivery.sendOrFallback(
            context,
            richIc,
            webpEditor,
            spec,
            EmoForm.BLUE_BODY,
        )
        assertTrue(richResult is StickerSendResult.SentRichImage)
        assertNotNull(receivedUri)
        assertTrue(receivedUri!!.contains(".fileprovider"))
    }

    @Test
    fun `emoji panel switches to stickers mode with locked height, displays art tiles, and supports share card`() {
        val host = KeyboardHostLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }
        host.keyboardView.setLayout(Layouts.phonetic(numberRow = false, bnDigits = true), "বাংলা", 1f)

        fun measureHost(): Int {
            host.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST),
            )
            host.layout(0, 0, host.measuredWidth, host.measuredHeight)
            return host.measuredHeight
        }

        val baseHeight = measureHost()
        assertTrue(baseHeight > 0)

        val panel = host.emojiPanelView
        val selectedStickers = mutableListOf<EmoStickerSpec>()
        val sharedStickers = mutableListOf<EmoStickerSpec>()
        val captionFallbacks = mutableListOf<String>()

        panel.listener = object : EmojiPanelView.Listener {
            override fun onBackToKeyboard() {}
            override fun onEmojiSelected(emoji: String) {
                captionFallbacks.add(emoji)
            }
            override fun onBackspace() {}
            override fun onStickerSelected(sticker: EmoStickerSpec, activeForm: EmoForm) {
                selectedStickers.add(sticker)
            }
            override fun onShareSticker(sticker: EmoStickerSpec, activeForm: EmoForm) {
                sharedStickers.add(sticker)
            }
        }

        panel.openPanel()
        host.setMode(KeyboardHostLayout.HostMode.EMOJI)
        assertEquals(baseHeight, measureHost())
        assertEquals(EmojiPanelView.PanelTab.EMOJI, panel.currentPanelTab())

        // Switch to Stickers tab
        val stickersBtn = panel.findViewWithTag<View>("emoji_mode_stickers_btn")
        assertNotNull(stickersBtn)
        stickersBtn.performClick()
        assertEquals(EmojiPanelView.PanelTab.STICKERS, panel.currentPanelTab())
        assertEquals(baseHeight, measureHost())

        // Sticker pack tabs should be visible
        val squadTab = panel.findViewWithTag<View>("sticker_tab_${EmoStickerPack.SQUAD.id}")
        assertNotNull(squadTab)
        assertEquals(View.VISIBLE, squadTab.visibility)
        squadTab.performClick()
        assertEquals(EmoStickerPack.SQUAD, panel.currentStickerPack())

        val firstTile = panel.findViewWithTag<ViewGroup>("sticker_cell_${EmoStickerPack.SQUAD.id}_0")
        assertNotNull(firstTile)
        val thumb = firstTile.getChildAt(0) as? ImageView
        assertNotNull(thumb)
        assertTrue("Sticker tile must render BitmapDrawable", thumb!!.drawable is BitmapDrawable)

        // Tap sticker tile -> records recent and dispatches listener
        firstTile.performClick()
        assertEquals(1, selectedStickers.size)
        assertEquals(selectedStickers.first().id, panel.stickerRepo.recentIds().first())

        // Long press opens share / caption action overlay
        assertFalse(panel.isTonePopupVisible())
        firstTile.performLongClick()
        assertTrue(panel.isTonePopupVisible())

        val shareBtn = panel.findViewWithTag<View>("sticker_action_share")
        assertNotNull(shareBtn)
        shareBtn.performClick()
        assertFalse(panel.isTonePopupVisible())
        assertEquals(1, sharedStickers.size)

        // Long press again -> Send Caption fallback sends fallbackText
        firstTile.performLongClick()
        val captionBtn = panel.findViewWithTag<View>("sticker_action_caption")
        assertNotNull(captionBtn)
        captionBtn.performClick()
        assertEquals(listOf(selectedStickers.first().fallbackText), captionFallbacks)
    }

    @Test
    fun `web sticker repository parses grouped and flat schemas resolves naxxivo urls and renders in panel`() {
        val groupedJson = """
            {
              "packVersion": 2,
              "packs": [
                {
                  "packId": "emo_live",
                  "titleEn": "EMO Live",
                  "stickers": [
                    {
                      "id": "wave_01",
                      "captionText": "Hi Boss!",
                      "titleBn": "হাই বস!",
                      "badgeEmoji": "👋",
                      "imageUrl": "/stickers/wave_01.png",
                      "webpUrl": "/stickers/wave_01.webp",
                      "animated": true
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val parsedGrouped = WebStickerRepository.parseStickersJson(groupedJson)
        assertEquals(1, parsedGrouped.size)
        val firstWeb = parsedGrouped.first()
        assertEquals(EmoStickerPack.WEB_STICKERS, firstWeb.pack)
        assertTrue(firstWeb.isRemoteWebSticker)
        assertTrue(firstWeb.isAnimatedWebSticker)
        assertEquals("https://www.naxxivo.online/stickers/wave_01.png", firstWeb.remoteImageUrl)
        assertEquals("https://www.naxxivo.online/stickers/wave_01.webp", firstWeb.remoteWebpUrl)

        val flatJson = """
            {
              "stickers": [
                {
                  "id": "love_live",
                  "caption": "Boss Best!",
                  "url": "stickers/love_live.webp"
                }
              ]
            }
        """.trimIndent()
        val parsedFlat = WebStickerRepository.parseStickersJson(flatJson)
        assertEquals(1, parsedFlat.size)
        assertEquals("https://www.naxxivo.online/stickers/love_live.webp", parsedFlat.first().remoteImageUrl)

        // Persist cached JSON and verify EmoStickerRepository + EmojiPanelView load & record recents
        AssistantPrefs.setWebStickersCacheJson(context, groupedJson)
        val loaded = WebStickerRepository.loadCached(context)
        assertEquals(1, loaded.size)

        val repo = EmoStickerRepository(context)
        assertEquals(1, repo.stickersFor(EmoStickerPack.WEB_STICKERS).size)
        repo.recordRecent(firstWeb.id)
        val reloaded = EmoStickerRepository(context)
        assertEquals(firstWeb.id, reloaded.recentIds().first())

        val panel = EmojiPanelView(context)
        panel.openPanel(preferredTab = EmojiPanelView.PanelTab.STICKERS)
        panel.selectStickerPack(EmoStickerPack.WEB_STICKERS)
        val webTile = panel.findViewWithTag<ViewGroup>("sticker_cell_${EmoStickerPack.WEB_STICKERS.id}_0")
        assertNotNull(webTile)
    }
}
