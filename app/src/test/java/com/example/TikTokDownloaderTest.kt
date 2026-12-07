package com.example

import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.banglakeys.app.EmoKeyboardCoachHub
import com.banglakeys.app.NotepadClipboardPanelView
import com.banglakeys.app.SecretDecodeBannerView
import com.banglakeys.app.TikTokDownloadCoordinator
import com.banglakeys.app.TikTokGallerySaver
import com.banglakeys.app.TikTokLinkDetector
import com.banglakeys.app.TikTokMediaKind
import com.banglakeys.app.TikTokMediaRepository
import com.banglakeys.app.TikTokNetworkClient
import kotlinx.coroutines.Dispatchers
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
import java.io.ByteArrayInputStream
import java.io.InputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TikTokDownloaderTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("bk_tiktok_cache", Context.MODE_PRIVATE).edit().clear().commit()
        EmoKeyboardCoachHub.clearAll()
        TikTokDownloadCoordinator.resetForTest()
    }

    @Test
    fun `link detector extracts normalizes and infers video and photo urls`() {
        val messyShare = "Ei video ta dekho! https://www.tiktok.com/@dhaka_vlogger/video/7399123456?_t=8abc&_r=1&is_from_webapp=1."
        val extracted = TikTokLinkDetector.extractUrl(messyShare)
        assertEquals(
            "https://www.tiktok.com/@dhaka_vlogger/video/7399123456?_t=8abc&_r=1&is_from_webapp=1",
            extracted,
        )
        assertEquals(
            "https://www.tiktok.com/@dhaka_vlogger/video/7399123456",
            TikTokLinkDetector.normalizeUrl(extracted!!),
        )
        assertEquals(TikTokMediaKind.VIDEO, TikTokLinkDetector.inferKind(extracted))
        assertEquals("@dhaka_vlogger · TikTok Video", TikTokLinkDetector.extractFallbackTitle(extracted))

        val photoUrl = "https://www.tiktok.com/@aesthetic_cam/photo/7411223344?sender_device=pc"
        assertTrue(TikTokLinkDetector.looksLikeTikTokUrl(photoUrl))
        assertEquals(TikTokMediaKind.PHOTO_SLIDESHOW, TikTokLinkDetector.inferKind(photoUrl))
        assertEquals("@aesthetic_cam · TikTok Photos", TikTokLinkDetector.extractFallbackTitle(photoUrl))

        val shortUrl = "https://vt.tiktok.com/ZSrXYZ999/"
        assertEquals(shortUrl, TikTokLinkDetector.extractUrl(shortUrl))
        assertNull(TikTokLinkDetector.extractUrl("https://youtube.com/watch?v=12345"))
    }

    @Test
    fun `repository parses tikwm hd video photos and oembed short titles`() {
        val repo = TikTokMediaRepository()

        val oembedJson = """
            {"title":"Dhaka Rainy Evening Chai Vlog #dhaka","author_unique_id":"bangla_tales","author_name":"Bangla Tales"}
        """.trimIndent()
        val oembed = repo.parseOEmbedJson(
            oembedJson,
            "https://www.tiktok.com/@bangla_tales/video/111",
            "https://vt.tiktok.com/ZS111/",
            TikTokMediaKind.VIDEO,
        )
        assertNotNull(oembed)
        assertEquals("Dhaka Rainy Evening Chai Vlog #dhaka", oembed?.shortTitle)
        assertEquals("@bangla_tales", oembed?.authorHandle)

        val videoJson = """
            {
              "code": 0,
              "data": {
                "title": "Funny Cat Jumps Over Box",
                "author": {"unique_id": "catlover", "nickname": "Cat Lover"},
                "hdplay": "/video/media/hd123.mp4",
                "play": "https://cdn.example.com/sd.mp4"
              }
            }
        """.trimIndent()
        val videoMedia = repo.parseTikWmJson(
            videoJson,
            "https://www.tiktok.com/@catlover/video/777",
            "https://www.tiktok.com/@catlover/video/777",
        )
        assertNotNull(videoMedia)
        assertEquals(TikTokMediaKind.VIDEO, videoMedia?.kind)
        assertEquals("Funny Cat Jumps Over Box", videoMedia?.shortTitle)
        assertEquals("https://www.tikwm.com/video/media/hd123.mp4", videoMedia?.hdVideoUrl)
        assertEquals("https://cdn.example.com/sd.mp4", videoMedia?.fallbackVideoUrl)

        val photoJson = """
            {
              "code": 0,
              "data": {
                "title": "Cox Bazar Sunset Dump",
                "author": {"unique_id": "travel_bd"},
                "images": ["https://cdn.example.com/p1.jpg", "https://cdn.example.com/p2.jpg"]
              }
            }
        """.trimIndent()
        val photoMedia = repo.parseTikWmJson(
            photoJson,
            "https://www.tiktok.com/@travel_bd/photo/888",
            "https://www.tiktok.com/@travel_bd/photo/888",
        )
        assertNotNull(photoMedia)
        assertEquals(TikTokMediaKind.PHOTO_SLIDESHOW, photoMedia?.kind)
        assertEquals(2, photoMedia?.photoUrls?.size)
    }

    @Test
    fun `coordinator resolves short title streams progress to banner copypad and emo coach`() {
        val fakeClient = object : TikTokNetworkClient {
            override fun resolveRedirect(url: String): String =
                "https://www.tiktok.com/@chef_bd/video/990011"

            override fun httpGetText(url: String): String? {
                return when {
                    url.contains("oembed") -> """
                        {"title":"Crispy Street Jhalmuri Recipe","author_unique_id":"chef_bd"}
                    """.trimIndent()
                    url.contains("tikwm") -> """
                        {"code":0,"data":{"title":"Crispy Street Jhalmuri Recipe","author":{"unique_id":"chef_bd"},"hdplay":"https://cdn.test/hd990011.mp4"}}
                    """.trimIndent()
                    else -> null
                }
            }

            override fun <T> openStream(url: String, block: (Long, InputStream) -> T): T =
                block(4L, ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)))
        }

        val capturedPercentages = mutableListOf<Int>()
        val fakeSaver = object : TikTokGallerySaver {
            override suspend fun saveVideo(
                context: Context,
                fileBaseName: String,
                videoUrl: String,
                client: TikTokNetworkClient,
                onProgress: (Int) -> Unit,
            ): String {
                onProgress(25)
                onProgress(68)
                onProgress(100)
                capturedPercentages.addAll(listOf(25, 68, 100))
                return "content://media/external/video/media/501"
            }

            override suspend fun savePhotos(
                context: Context,
                fileBaseName: String,
                photoUrls: List<String>,
                client: TikTokNetworkClient,
                onProgress: (Int, Int, Int) -> Unit,
            ): String = "content://media/external/images/media/601"
        }

        TikTokDownloadCoordinator.resetForTest(
            customRepo = TikTokMediaRepository(fakeClient, fakeSaver),
            dispatcher = Dispatchers.Unconfined,
        )

        val clipUrl = "https://vt.tiktok.com/ZS990011/"
        val detected = TikTokDownloadCoordinator.onClipboardTextDetected(context, clipUrl)
        assertTrue(detected)

        // Wait for async Dispatchers.IO short-title resolution
        val titleDeadline = System.currentTimeMillis() + 2_000L
        while (System.currentTimeMillis() < titleDeadline) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (TikTokDownloadCoordinator.entryForText(clipUrl)?.shortTitle == "Crispy Street Jhalmuri Recipe") {
                break
            }
            Thread.sleep(20L)
        }
        val entryAfterDetect = TikTokDownloadCoordinator.entryForText(clipUrl)
        assertNotNull(entryAfterDetect)
        assertEquals("Crispy Street Jhalmuri Recipe", entryAfterDetect?.shortTitle)
        assertEquals("Crispy Street Jhalmuri Recipe", TikTokDownloadCoordinator.activeBanner.value?.shortTitle)

        // Start download and verify EMO Coach & Coordinator reach Completed
        TikTokDownloadCoordinator.startDownload(context, clipUrl)
        val deadline = System.currentTimeMillis() + 3_000L
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (TikTokDownloadCoordinator.entryForText(clipUrl)?.status is TikTokDownloadCoordinator.DownloadStatus.Completed) {
                break
            }
            Thread.sleep(20L)
        }

        assertEquals(listOf(25, 68, 100), capturedPercentages)
        val finalStatus = TikTokDownloadCoordinator.entryForText(clipUrl)?.status
        assertTrue(finalStatus is TikTokDownloadCoordinator.DownloadStatus.Completed)
        val completed = finalStatus as TikTokDownloadCoordinator.DownloadStatus.Completed
        assertEquals("content://media/external/video/media/501", completed.savedUriString)
        assertTrue(completed.isVideo)

        val coach = EmoKeyboardCoachHub.currentMessage()
        assertNotNull(coach)
        assertEquals("SAVED ✓", coach?.boardTitle)
        assertEquals(EmoKeyboardCoachHub.FixAction.OPEN_TIKTOK_MEDIA, coach?.fixAction)
    }

    @Test
    fun `secret banner displays tiktok title progress and fires actions`() {
        val banner = SecretDecodeBannerView(context)
        var downloadedUrl: String? = null
        var cancelledKey: String? = null
        var openedUri: String? = null
        var dismissedKey: String? = null

        banner.listener = object : SecretDecodeBannerView.Listener {
            override fun onReplyClicked(senderName: String) {}
            override fun onCopyPlainClicked(plainText: String) {}
            override fun onOpenVaultClicked() {}
            override fun onTikTokDownloadClicked(rawUrl: String) { downloadedUrl = rawUrl }
            override fun onTikTokCancelClicked(key: String) { cancelledKey = key }
            override fun onTikTokOpenMediaClicked(uriString: String, isVideo: Boolean) { openedUri = uriString }
            override fun onTikTokDismissed(key: String) { dismissedKey = key }
        }

        val key = "https://www.tiktok.com/@u/video/123"
        banner.showTikTokLink(
            SecretDecodeBannerView.BannerState.TikTokLink(
                key = key,
                rawUrl = key,
                shortTitle = "Rainy Evening Tea",
                kind = TikTokMediaKind.VIDEO,
                status = TikTokDownloadCoordinator.DownloadStatus.Idle,
            )
        )
        assertEquals(View.VISIBLE, banner.visibility)
        assertEquals("Rainy Evening Tea", banner.findViewWithTag<TextView>("secret_banner_text").text.toString())
        val ctaBtn = banner.findViewWithTag<TextView>("secret_banner_tiktok_btn")
        assertTrue(ctaBtn.text.toString().contains("Download") || ctaBtn.text.toString().contains("ডাউনলোড"))
        ctaBtn.performClick()
        assertEquals(key, downloadedUrl)

        banner.showTikTokLink(
            SecretDecodeBannerView.BannerState.TikTokLink(
                key = key,
                rawUrl = key,
                shortTitle = "Rainy Evening Tea",
                kind = TikTokMediaKind.VIDEO,
                status = TikTokDownloadCoordinator.DownloadStatus.Downloading(64, 1, 1, "Rainy Evening Tea", false),
            )
        )
        assertTrue(ctaBtn.text.toString().contains("64%"))
        ctaBtn.performClick()
        assertEquals(key, cancelledKey)

        banner.showTikTokLink(
            SecretDecodeBannerView.BannerState.TikTokLink(
                key = key,
                rawUrl = key,
                shortTitle = "Rainy Evening Tea",
                kind = TikTokMediaKind.VIDEO,
                status = TikTokDownloadCoordinator.DownloadStatus.Completed("Rainy Evening Tea", "content://video/99", 1, true),
            )
        )
        ctaBtn.performClick()
        assertEquals("content://video/99", openedUri)

        banner.showTikTokLink(
            SecretDecodeBannerView.BannerState.TikTokLink(
                key = key,
                rawUrl = key,
                shortTitle = "Rainy Evening Tea",
                kind = TikTokMediaKind.VIDEO,
                status = TikTokDownloadCoordinator.DownloadStatus.Idle,
            )
        )
        banner.findViewWithTag<View>("secret_banner_close_btn").performClick()
        assertEquals(key, dismissedKey)
        assertEquals(View.GONE, banner.visibility)
    }

    @Test
    fun `copypad panel renders tiktok short title download percent progress cancel and view buttons`() {
        val panel = NotepadClipboardPanelView(context)
        var dlRaw: String? = null
        var cancelKey: String? = null
        var viewUri: String? = null

        panel.listener = object : NotepadClipboardPanelView.Listener {
            override fun onBackToKeyboard() {}
            override fun onPasteItem(text: String) {}
            override fun onAddNewNote() {}
            override fun onPinRecent(text: String) {}
            override fun onUnpinNote(index: Int, text: String) {}
            override fun onEditPinned(index: Int, text: String) {}
            override fun onEditRecent(text: String) {}
            override fun onRemovePinned(index: Int, text: String) {}
            override fun onRemoveRecent(text: String) {}
            override fun onClearRecent() {}
            override fun onDownloadTikTok(rawText: String) { dlRaw = rawText }
            override fun onCancelTikTokDownload(key: String) { cancelKey = key }
            override fun onOpenDownloadedTikTok(uriString: String, isVideo: Boolean) { viewUri = uriString }
        }

        val url = "https://www.tiktok.com/@art/photo/555666"
        val key = TikTokLinkDetector.normalizeUrl(url)
        panel.setData(pinned = emptyList(), recent = listOf(url))

        val dlBtn = panel.findViewWithTag<TextView>("panel_tiktok_dl_recent_0")
        assertNotNull(dlBtn)
        dlBtn.performClick()
        assertEquals(url, dlRaw)

        panel.setTikTokStates(
            mapOf(
                key to TikTokDownloadCoordinator.EntryState(
                    key = key,
                    rawUrl = url,
                    shortTitle = "Sunset Aesthetics Dump",
                    kind = TikTokMediaKind.PHOTO_SLIDESHOW,
                    status = TikTokDownloadCoordinator.DownloadStatus.Downloading(
                        percent = 52,
                        currentItem = 2,
                        totalItems = 4,
                        shortTitle = "Sunset Aesthetics Dump",
                        isPhoto = true,
                    ),
                )
            )
        )

        assertEquals("Sunset Aesthetics Dump", panel.findViewWithTag<TextView>("panel_tiktok_title_recent_0").text.toString())
        assertNotNull(panel.findViewWithTag<View>("panel_tiktok_progress_recent_0"))
        val cancelBtn = panel.findViewWithTag<TextView>("panel_tiktok_cancel_recent_0")
        assertTrue(cancelBtn.text.toString().contains("52%"))
        cancelBtn.performClick()
        assertEquals(key, cancelKey)

        panel.setTikTokStates(
            mapOf(
                key to TikTokDownloadCoordinator.EntryState(
                    key = key,
                    rawUrl = url,
                    shortTitle = "Sunset Aesthetics Dump",
                    kind = TikTokMediaKind.PHOTO_SLIDESHOW,
                    status = TikTokDownloadCoordinator.DownloadStatus.Completed(
                        shortTitle = "Sunset Aesthetics Dump",
                        savedUriString = "content://images/77",
                        mediaCount = 4,
                        isVideo = false,
                    ),
                )
            )
        )
        val viewBtn = panel.findViewWithTag<TextView>("panel_tiktok_view_recent_0")
        assertNotNull(viewBtn)
        viewBtn.performClick()
        assertEquals("content://images/77", viewUri)
        assertFalse(cancelKey.isNullOrEmpty())
    }
}
