package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.banglakeys.app.AssistantConfig
import com.banglakeys.app.AssistantPrefs
import com.banglakeys.app.EmoKeyboardCoachHub
import com.banglakeys.app.WebFeedCategory
import com.banglakeys.app.WebFeedRepository
import com.banglakeys.app.WebFeedSourceKind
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
class WebFeedSyncTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    EmoKeyboardCoachHub.clearAll()
    context.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
    AssistantPrefs.setWebFeedCacheJson(context, null)
    AssistantPrefs.setWebFeedEtag(context, "")
    AssistantPrefs.setWebFeedSeenSignature(context, "")
    AssistantPrefs.setWebFeedNotifyInKeyboard(context, true)
  }

  @Test
  fun `official domain locks to naxxivo online and auto-migrates retired netlify prefs and cache`() {
    assertEquals("https://www.naxxivo.online", AssistantPrefs.DEFAULT_FEED_BASE_URL)
    assertEquals("https://www.naxxivo.online/stickers.json", AssistantPrefs.OFFICIAL_STICKERS_URL)

    // Simulate a legacy saved Netlify base URL in SharedPreferences
    context.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString("web_feed_base_url", "https://wondrous-klepon-e2e6bb.netlify.app")
      .commit()

    assertEquals(
      "https://www.naxxivo.online",
      AssistantPrefs.webFeedBaseUrl(context),
    )
    assertEquals(
      "https://www.naxxivo.online",
      WebFeedRepository.normalizeBaseUrl("https://www.naxxivo.online/news"),
    )
    assertEquals(
      "https://www.naxxivo.online",
      WebFeedRepository.normalizeBaseUrl("http://www.naxxivo.online/features/"),
    )
    assertEquals(
      "https://www.naxxivo.online",
      WebFeedRepository.normalizeBaseUrl("www.naxxivo.online/stickers.json"),
    )
    assertEquals(
      "https://www.naxxivo.online",
      WebFeedRepository.normalizeBaseUrl("https://wondrous-klepon-e2e6bb.netlify.app/update"),
    )
    assertEquals(
      "https://www.naxxivo.online/stickers",
      WebFeedRepository.stickersPageUrl(),
    )
    assertEquals(
      "https://www.naxxivo.online/update#u1",
      WebFeedRepository.resolvePageUrl("/update#u1", "https://www.naxxivo.online"),
    )

    // Stale cached Netlify snapshot is discarded automatically
    val staleNetlifySnap = WebFeedRepository.parseFeedJson(
      rawJson = """{"feedRevision":2,"items":[{"id":"old","revision":2,"category":"update","title":"Old Netlify","summary":"Legacy"}]}""",
      baseUrl = "https://www.naxxivo.online",
    )!!.copy(baseUrl = "https://wondrous-klepon-e2e6bb.netlify.app")
    AssistantPrefs.setWebFeedCacheJson(context, WebFeedRepository.serializeSnapshot(staleNetlifySnap))
    assertNull(WebFeedRepository.loadCached(context))
  }

  @Test
  fun `parseFeedJson parses banner categories and bilingual fields accurately`() {
    val sampleJson = """
      {
        "schemaVersion": 1,
        "feedRevision": 4,
        "updatedAt": "2026-12-06T01:00:00Z",
        "siteName": "EMO Keys Official",
        "latestBanner": {
          "id": "upd-004",
          "category": "update",
          "badge": "v3.5",
          "title": "New News & Web Stickers",
          "titleBn": "নতুন নিউজ ও ওয়েব স্টিকার",
          "subtitle": "Sync updates cleanly from naxxivo.online.",
          "subtitleBn": "naxxivo.online থেকেই লাইভ আপডেট দেখুন।",
          "url": "/update#upd-004"
        },
        "items": [
          {
            "id": "news-1",
            "revision": 3,
            "category": "news",
            "title": "Flash-Lite Voice Speedup",
            "titleBn": "ফ্ল্যাশ-লাইট ভয়েস স্পিড",
            "summary": "2x faster AI auto replies.",
            "summaryBn": "২x দ্রুত AI অটো রিপ্লাই।",
            "publishedAt": "2026-12-05",
            "url": "/news#news-1",
            "isPinned": false
          },
          {
            "id": "feat-2",
            "revision": 4,
            "category": "feature",
            "versionTag": "NEW",
            "title": "4 Drawer Styles",
            "titleBn": "৪টি ড্রয়ার স্টাইল",
            "summary": "Top Bar, Sheet, Side Rail & Deck.",
            "summaryBn": "টপ বার, শীট, সাইড রেল ও ডেক।",
            "publishedAt": "2026-12-06",
            "url": "/features#feat-2",
            "isPinned": true
          }
        ]
      }
    """.trimIndent()

    val snap = WebFeedRepository.parseFeedJson(
      rawJson = sampleJson,
      baseUrl = "https://www.naxxivo.online",
      etag = "\"rev-4\"",
    )
    assertNotNull(snap)
    assertEquals(WebFeedSourceKind.FEED_JSON, snap!!.sourceKind)
    assertEquals(4, snap.feedRevision)
    assertEquals("https://www.naxxivo.online/update#upd-004", snap.latestBanner?.url)
    assertEquals(2, snap.items.size)
    // Pinned item comes first
    assertEquals(WebFeedCategory.FEATURE, snap.items.first().category)
    assertEquals("৪টি ড্রয়ার স্টাইল", snap.items.first().resolvedTitle(isBn = true))
    assertEquals(WebFeedCategory.NEWS, snap.items[1].category)
  }

  @Test
  fun `parseHtmlPagesToSnapshot extracts embedded json and semantic article posts cleanly`() {
    val pages = mapOf(
      WebFeedCategory.NEWS to (
        "https://www.naxxivo.online/news" to
          """<html><body><main><article><h2>Latest Community Launch</h2><time>2026-12-06</time><p>New Bangla AI voice model goes live today.</p></article></main></body></html>"""
        ),
      WebFeedCategory.UPDATE to (
        "https://www.naxxivo.online/update" to
          """<html><head><title>Updates</title><meta name="description" content="Keyboard v3.5 changelog and fixes"></head><body><h1>Build v3.5 Live</h1><p>Faster startup and drawer animations.</p></body></html>"""
        ),
      WebFeedCategory.FEATURE to (
        "https://www.naxxivo.online/features" to
          """<html><script type="application/json" id="kb-feed">{"items":[{"id":"f1","category":"feature","title":"Side Rail Tools","summary":"Dock tools on the left edge."}]}</script></html>"""
        ),
    )

    val snap = WebFeedRepository.parseHtmlPagesToSnapshot(
      pages = pages,
      baseUrl = "https://www.naxxivo.online",
    )
    assertNotNull(snap)
    assertEquals(WebFeedSourceKind.HTML_PAGES, snap!!.sourceKind)
    assertTrue(snap.items.any { it.category == WebFeedCategory.NEWS && it.title.contains("Community Launch") })
    assertTrue(snap.items.any { it.category == WebFeedCategory.UPDATE && it.title.contains("Build v3.5") })
    assertTrue(snap.items.any { it.category == WebFeedCategory.FEATURE && it.title == "Side Rail Tools" })
  }

  @Test
  fun `cache roundtrip unread detection and EmoKeyboardCoachHub notification flow cleanly`() {
    val snap = WebFeedRepository.parseFeedJson(
      rawJson = """{"feedRevision":9,"items":[{"id":"u9","revision":9,"category":"update","title":"Naxxivo Sync Live","summary":"Updates ready"}]}""",
      baseUrl = "https://www.naxxivo.online",
    )!!

    AssistantPrefs.setWebFeedCacheJson(context, WebFeedRepository.serializeSnapshot(snap))
    val reloaded = WebFeedRepository.loadCached(context)
    assertNotNull(reloaded)
    assertEquals(9, reloaded!!.feedRevision)
    assertTrue(WebFeedRepository.hasUnread.value)

    val published = WebFeedRepository.publishUnreadAnnouncementIfNeeded(context, reloaded)
    assertTrue(published)
    val coachMsg = EmoKeyboardCoachHub.currentMessage()
    assertNotNull(coachMsg)
    assertEquals(EmoKeyboardCoachHub.FixAction.OPEN_UPDATES_HUB, coachMsg!!.fixAction)
    assertTrue(coachMsg.subtitleBanglish.contains("Naxxivo Sync Live"))

    WebFeedRepository.markAllSeen(context)
    assertFalse(WebFeedRepository.hasUnread.value)
    assertFalse(WebFeedRepository.publishUnreadAnnouncementIfNeeded(context, reloaded))
  }
}
