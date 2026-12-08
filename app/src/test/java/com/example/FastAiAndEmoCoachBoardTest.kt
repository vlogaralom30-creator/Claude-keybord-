package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.emokeys.app.AssistantConfig
import com.emokeys.app.AssistantPrefs
import com.emokeys.app.AutoReplyIntelligence
import com.emokeys.app.EmoKeyboardCoachHub
import com.emokeys.app.GeminiCommandInterpreter
import com.emokeys.app.GeminiConfig
import com.emokeys.app.KeyboardView
import com.emokeys.app.Key
import com.emokeys.app.robot.EmoCompanionRenderer
import com.emokeys.app.robot.EmoForm
import com.emokeys.app.robot.EmoProp
import com.emokeys.app.robot.EmoPropRenderer
import com.emokeys.app.robot.FaceId
import com.emokeys.app.robot.HdEyeStyle
import com.emokeys.app.robot.PropAnchorSpec
import com.emokeys.app.robot.RobotBodyPose
import org.json.JSONObject
import org.junit.After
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
@Config(sdk = [36])
class FastAiAndEmoCoachBoardTest {

    private lateinit var ctx: Context

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        GeminiConfig.clearAllUserKeys(ctx)
        GeminiConfig.clearCachedModel(ctx)
        EmoKeyboardCoachHub.clearAll()
        AssistantPrefs.setFastAiModeEnabled(ctx, true)
        AssistantPrefs.setEmoKeyboardCoachEnabled(ctx, true)
    }

    @After
    fun tearDown() {
        EmoKeyboardCoachHub.clearAll()
        GeminiConfig.clearAllUserKeys(ctx)
        GeminiConfig.clearCachedModel(ctx)
    }

    @Test
    fun `fast flash-lite mode prioritizes flash-lite models and zero thinking budget with safe fallback`() {
        assertTrue(AssistantPrefs.fastAiModeEnabled(ctx))
        assertTrue(AssistantPrefs.emoKeyboardCoachEnabled(ctx))

        val testKey = "AIzaSyFastLiteTestKey123456"
        GeminiConfig.addKey(ctx, testKey, label = "FastKey", makeActive = true)
        // Simulate an older cached non-lite model
        GeminiConfig.setCachedWorkingModel(ctx, testKey, "gemini-2.5-flash")

        val fastModels = GeminiCommandInterpreter.candidateModels(
            ctx = ctx,
            key = testKey,
            preferFastLite = true,
        )
        assertEquals("gemini-2.5-flash-lite", fastModels.first())
        assertTrue(fastModels.contains("gemini-2.5-flash"))

        val defaultModels = GeminiCommandInterpreter.candidateModels(
            ctx = ctx,
            key = testKey,
            preferFastLite = false,
        )
        assertEquals("gemini-2.5-flash", defaultModels.first())

        val (smartPrimary, smartFallback) = GeminiCommandInterpreter.buildSmartReplyPayloads(
            incomingMessages = listOf("koi acho?"),
            partnerName = "Romi",
            draftText = null,
            isBanglaKeyboard = false,
        )
        val primaryGenCfg = JSONObject(smartPrimary).getJSONObject("generationConfig")
        assertEquals(0, primaryGenCfg.getJSONObject("thinkingConfig").getInt("thinkingBudget"))
        val fallbackGenCfg = JSONObject(smartFallback).getJSONObject("generationConfig")
        assertFalse(fallbackGenCfg.has("thinkingConfig"))

        val (afkPrimary, afkFallback) = GeminiCommandInterpreter.buildAfkReplyPayloads(
            partnerName = "Romi",
            awayReason = "busy",
            toneHint = "match chat",
            history = emptyList(),
            latestIncoming = "oi kothay?",
            detectedMood = AutoReplyIntelligence.ConversationMood.CASUAL_WARM,
            detectedLanguage = AutoReplyIntelligence.DetectedLanguage.BANGLISH,
            recentSentReplies = emptyList(),
        )
        assertEquals(
            0,
            JSONObject(afkPrimary).getJSONObject("generationConfig")
                .getJSONObject("thinkingConfig").getInt("thinkingBudget"),
        )
        assertFalse(
            JSONObject(afkFallback).getJSONObject("generationConfig").has("thinkingConfig"),
        )

        // Verify runtime fallback strips thinkingConfig cleanly if model returns HTTP 400 on thinkingConfig
        val bodiesSeen = mutableListOf<String>()
        val fallbackTransport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                bodiesSeen.add(jsonBody)
                return if (jsonBody.contains("thinkingConfig")) {
                    GeminiCommandInterpreter.HttpResponse(
                        400,
                        """{"error":{"message":"Unknown field thinkingConfig"}}""",
                    )
                } else {
                    val escaped = JSONObject.quote("""{"replies":["Ek min wait","Ashchi","Haa bolo"]}""")
                    GeminiCommandInterpreter.HttpResponse(
                        200,
                        """{"candidates":[{"content":{"parts":[{"text":$escaped}]}}]}""",
                    )
                }
            }

            override fun get(url: String) = GeminiCommandInterpreter.HttpResponse(200, "{}")
        }

        val outcome = GeminiCommandInterpreter.suggestChatRepliesWithAutoRouteSync(
            ctx = ctx,
            incomingMessages = listOf("koi acho?"),
            partnerName = "Romi",
            draftText = null,
            isBanglaKeyboard = false,
            transport = fallbackTransport,
        )
        assertTrue(outcome.ok)
        assertEquals(3, outcome.replies.size)
        assertTrue(bodiesSeen.size >= 2)
        assertTrue(bodiesSeen.first().contains("thinkingConfig"))
        assertFalse(bodiesSeen.last().contains("thinkingConfig"))
    }

    @Test
    fun `coach hub manages severity priority, countdowns, missing settings, and app-matched tips`() {
        val t0 = 1_000_000L

        // 1. Thinking status -> clear
        EmoKeyboardCoachHub.reportAiThinking(sourceTag = "smart_reply", nowMs = t0)
        val thinkMsg = EmoKeyboardCoachHub.currentMessage(t0)
        assertNotNull(thinkMsg)
        assertEquals("VABTECHE", EmoKeyboardCoachHub.activeBoardTitle(t0))
        assertEquals(FaceId.CURIOUS, EmoKeyboardCoachHub.activeBoardFace(t0))
        EmoKeyboardCoachHub.clearThinking("smart_reply")
        assertNull(EmoKeyboardCoachHub.currentMessage(t0))

        // 2. High-severity AI limit suppresses lower-severity coaching tips & updates {SEC} countdown
        EmoKeyboardCoachHub.reportAiLimitExhausted(cooldownSec = 42, totalKeys = 1, nowMs = t0)
        assertEquals("AI LIMIT!", EmoKeyboardCoachHub.activeBoardTitle(t0))
        assertEquals(FaceId.SWEAT, EmoKeyboardCoachHub.activeBoardFace(t0))
        val limitAtT0 = EmoKeyboardCoachHub.currentMessage(t0)!!
        assertEquals(EmoKeyboardCoachHub.FixAction.OPEN_API_VAULT, limitAtT0.fixAction)
        assertTrue(limitAtT0.resolvedSubtitle(isBanglaUi = false, nowMs = t0).contains("42s"))
        assertTrue(limitAtT0.resolvedSubtitle(isBanglaUi = false, nowMs = t0 + 10_000L).contains("32s"))

        // Attempting to show a normal tip while LIMIT_EXHAUSTED is active must not overwrite the alert
        EmoKeyboardCoachHub.onBackspaceBurst(ctx, nowMs = t0 + 500L)
        assertEquals("AI LIMIT!", EmoKeyboardCoachHub.activeBoardTitle(t0 + 500L))

        // 3. Dismiss & check Missing Setting alert
        EmoKeyboardCoachHub.dismissCurrent()
        EmoKeyboardCoachHub.reportMissingSetting(EmoKeyboardCoachHub.MissingSettingKind.ACCESSIBILITY, nowMs = t0)
        assertEquals("ON KORO!", EmoKeyboardCoachHub.activeBoardTitle(t0))
        assertEquals(
            EmoKeyboardCoachHub.FixAction.OPEN_ACCESSIBILITY,
            EmoKeyboardCoachHub.currentMessage(t0)?.fixAction,
        )

        // 4. Foreground app transitions: Password privacy -> WhatsApp missing key -> Chrome Jarvis tip
        EmoKeyboardCoachHub.dismissCurrent()
        EmoKeyboardCoachHub.onForegroundAppChanged(
            ctx = ctx,
            packageName = "com.example.login",
            isPasswordOrSensitive = true,
            nowMs = t0 + 1_000L,
        )
        assertEquals("SAFE 🔒", EmoKeyboardCoachHub.activeBoardTitle(t0 + 1_000L))

        EmoKeyboardCoachHub.dismissCurrent()
        EmoKeyboardCoachHub.onForegroundAppChanged(
            ctx = ctx,
            packageName = "com.whatsapp",
            isPasswordOrSensitive = false,
            nowMs = t0 + 2_000L,
        )
        // Without a key added in ctx, WhatsApp prompts user directly to add key (NO KEY! or AI alert if env key present)
        val waTitle = EmoKeyboardCoachHub.activeBoardTitle(t0 + 2_000L)
        assertNotNull(waTitle)

        EmoKeyboardCoachHub.dismissCurrent()
        EmoKeyboardCoachHub.onForegroundAppChanged(
            ctx = ctx,
            packageName = "com.google.android.youtube",
            isPasswordOrSensitive = false,
            nowMs = t0 + 3_000L,
        )
        assertEquals("JARVIS 🎤", EmoKeyboardCoachHub.activeBoardTitle(t0 + 3_000L))

        // 5. Theme preview presets + system health snapshot
        EmoKeyboardCoachHub.previewForThemeScreen(EmoKeyboardCoachHub.ThemePreviewPreset.THINKING_REPLY, ctx)
        assertEquals("VABTECHE", EmoKeyboardCoachHub.activeBoardTitle())
        EmoKeyboardCoachHub.previewForThemeScreen(EmoKeyboardCoachHub.ThemePreviewPreset.MISSING_SETTING, ctx)
        assertEquals("ON KORO!", EmoKeyboardCoachHub.activeBoardTitle())

        val health = EmoKeyboardCoachHub.inspectSystemHealth(ctx)
        assertEquals(5, health.issues.size)
        assertFalse(health.accessibilityOn)
    }

    @Test
    fun `all nine companions render illuminated coach board cleanly while keeping EmoProp size 4`() {
        assertEquals(4, EmoProp.entries.size)

        val bitmap = Bitmap.createBitmap(260, 260, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val boardTitles = listOf("AI LIMIT!", "VABTECHE", "ON KORO!", "READY ✓")
        for (form in EmoForm.entries) {
            for (title in boardTitles) {
                val pose = RobotBodyPose(
                    boardTitle = title,
                    boardAccentHex = 0xFFFF9800.toInt(),
                    abilityGlow = 0.7f,
                )
                val bounds = EmoCompanionRenderer.draw(
                    canvas = canvas,
                    form = form,
                    cx = 130f,
                    cy = 130f,
                    maxW = 220f,
                    maxH = 220f,
                    pose = pose,
                    hdEyesEnabled = true,
                    hdStyle = HdEyeStyle.SPARKLE,
                    face = FaceId.CURIOUS,
                    nowMs = 25_000L,
                )
                assertTrue("Bounds width positive for $form / $title", bounds.width() > 10f)
                assertTrue("Bounds height positive for $form / $title", bounds.height() > 10f)
            }
        }

        EmoPropRenderer.draw(
            canvas = canvas,
            cx = 130f,
            cy = 130f,
            bodyW = 120f,
            bodyH = 120f,
            prop = EmoProp.NONE,
            accentColor = 0xFFFF4D6D.toInt(),
            isLightVisor = false,
            isOldFace = false,
            nowMs = 12_345L,
            anchor = PropAnchorSpec.SLIME,
            boardTitle = "ERROR!",
            boardAccentColor = 0xFFFF4D6D.toInt(),
        )

        bitmap.recycle()
    }

    @Test
    fun `keyboard view draws active coach strip subtitle ticker and dispatches fix and dismiss taps`() {
        val kv = KeyboardView(ctx)
        var capturedFixAction: EmoKeyboardCoachHub.FixAction? = null
        var dismissedCount = 0

        kv.listener = object : KeyboardView.Listener {
            override fun onText(text: String) {}
            override fun onDelete() {}
            override fun onEnter() {}
            override fun onSpace() {}
            override fun onSpaceLongPress() {}
            override fun onSwitchLang() {}
            override fun onSymbols(mode: Int) {}
            override fun onComposingTap() {}
            override fun onFeedback() {}
            override fun onSuggestionTap(word: String) {}
            override fun onSnippet(text: String) {}
            override fun onNotepad() {}
            override fun onTranslate() {}
            override fun onVoice() {}
            override fun onAssistant() {}
            override fun onCoachFixAction(action: EmoKeyboardCoachHub.FixAction) {
                capturedFixAction = action
            }
            override fun onCoachDismiss() {
                dismissedCount++
            }
        }

        kv.setLayout(
            newRows = listOf(
                listOf(Key("q"), Key("w"), Key("e")),
                listOf(Key(" "), Key("ENTER")),
            ),
            space = "English",
            scale = 1.0f,
        )

        val w = 1080
        val h = 720
        kv.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        kv.layout(0, 0, w, h)

        EmoKeyboardCoachHub.reportMissingSetting(EmoKeyboardCoachHub.MissingSettingKind.API_KEY)
        kv.invalidate()

        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        kv.draw(canvas)

        // Tap near the dismiss 'X' pill at the far right of the top strip (y ~ 48px)
        val density = ctx.resources.displayMetrics.density
        val stripMidY = 22f * density
        val dismissX = w - 20f * density
        val now = SystemClock.uptimeMillis()

        kv.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, dismissX, stripMidY, 0))
        kv.dispatchTouchEvent(MotionEvent.obtain(now, now + 20, MotionEvent.ACTION_UP, dismissX, stripMidY, 0))
        assertEquals(1, dismissedCount)

        // Now tap near the Fix button (just left of dismiss button)
        val fixX = w - 62f * density
        kv.dispatchTouchEvent(MotionEvent.obtain(now + 40, now + 40, MotionEvent.ACTION_DOWN, fixX, stripMidY, 0))
        kv.dispatchTouchEvent(MotionEvent.obtain(now + 40, now + 60, MotionEvent.ACTION_UP, fixX, stripMidY, 0))
        assertEquals(EmoKeyboardCoachHub.FixAction.OPEN_API_VAULT, capturedFixAction)

        bitmap.recycle()
    }

    @Test
    fun `coach tips and error alerts are off by default, toggleable, and keep tiktok and web feed exempt`() {
        ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        assertFalse(AssistantPrefs.emoKeyboardCoachEnabled(ctx))

        EmoKeyboardCoachHub.syncCoachSetting(ctx)
        val kv = KeyboardView(ctx)
        kv.setLayout(
            newRows = listOf(listOf(Key("a"), Key("s"), Key("ENTER"))),
            space = "English",
            scale = 1.0f,
        )

        // Regular tips and error banners must NOT appear on keyboard strip while Coach Tips is OFF
        EmoKeyboardCoachHub.reportMissingSetting(EmoKeyboardCoachHub.MissingSettingKind.API_KEY)
        assertNull(kv.activeCoachMessageForStrip())

        EmoKeyboardCoachHub.reportAiError("Quota exceeded", "কোটা শেষ")
        assertNull(kv.activeCoachMessageForStrip())

        // TikTok downloader and Web Feed banners remain exempt
        EmoKeyboardCoachHub.publish(
            EmoKeyboardCoachHub.EmoCoachMessage(
                id = "tiktok_dl_test",
                severity = EmoKeyboardCoachHub.CoachSeverity.COACHING_TIP,
                boardTitle = "TIKTOK",
                subtitleBanglish = "Downloading video...",
                subtitleBangla = "ভিডিও ডাউনলোড হচ্ছে...",
                sourceTag = "tiktok_dl",
            )
        )
        assertEquals("tiktok_dl_test", kv.activeCoachMessageForStrip()?.id)
        EmoKeyboardCoachHub.dismissCurrent()

        AssistantPrefs.setWebFeedNotifyInKeyboard(ctx, true)
        EmoKeyboardCoachHub.publish(
            EmoKeyboardCoachHub.EmoCoachMessage(
                id = "web_feed_test",
                severity = EmoKeyboardCoachHub.CoachSeverity.COACHING_TIP,
                boardTitle = "UPDATE",
                subtitleBanglish = "New post available",
                subtitleBangla = "নতুন আপডেট এসেছে",
                sourceTag = "web_feed",
            )
        )
        assertEquals("web_feed_test", kv.activeCoachMessageForStrip()?.id)
        EmoKeyboardCoachHub.dismissCurrent()

        // Turning Coach Tips ON re-enables coaching/errors on strip immediately
        AssistantPrefs.setEmoKeyboardCoachEnabled(ctx, true)
        assertTrue(EmoKeyboardCoachHub.coachSettingEnabled.value)
        EmoKeyboardCoachHub.reportMissingSetting(EmoKeyboardCoachHub.MissingSettingKind.ACCESSIBILITY)
        assertNotNull(kv.activeCoachMessageForStrip())
        assertEquals("ON KORO!", kv.activeCoachMessageForStrip()?.boardTitle)
    }
}
