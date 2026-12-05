package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.banglakeys.app.AssistantPrefs
import com.banglakeys.app.Command
import com.banglakeys.app.CommandOverlayManager
import com.banglakeys.app.CommandParser
import com.banglakeys.app.GeminiCommandInterpreter
import com.banglakeys.app.GeminiConfig
import com.banglakeys.app.JarvisConversationMemory
import com.banglakeys.app.JarvisScreenContextBuilder
import com.banglakeys.app.JarvisVoiceResponder
import com.banglakeys.app.JarvisVoiceStyle
import com.banglakeys.app.ScreenInspector
import com.banglakeys.app.SettingsTarget
import com.banglakeys.app.TaskPlanner
import com.banglakeys.app.robot.RobotBodyPose
import com.banglakeys.app.robot.EmoCompanionRenderer
import com.banglakeys.app.robot.EmoForm
import com.banglakeys.app.robot.EmoProp
import com.banglakeys.app.robot.EmoPropRenderer
import com.banglakeys.app.robot.FaceId
import com.banglakeys.app.robot.HdEyeStyle
import com.banglakeys.app.robot.PropAnchorSpec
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
class JarvisAndPropsUpgradeTest {

    private lateinit var ctx: Context

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        JarvisConversationMemory.clear()
        GeminiConfig.clearAllUserKeys(ctx)
        AssistantPrefs.setJarvisVoiceStyle(ctx, JarvisVoiceStyle.BANGLISH_BOSS)
        AssistantPrefs.setConfirmBeforeAppCall(ctx, true)
        AssistantPrefs.setConfirmBeforeHumanSend(ctx, true)
    }

    @After
    fun tearDown() {
        JarvisConversationMemory.clear()
        GeminiConfig.clearAllUserKeys(ctx)
    }

    @Test
    fun allNineCompanionsRenderCleanlyWithStudioMicAndRockGuitarProps() {
        val bitmap = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        for (form in EmoForm.entries) {
            for (prop in listOf(EmoProp.MIC, EmoProp.GUITAR, EmoProp.HEADPHONES)) {
                val pose = RobotBodyPose(prop = prop, abilityGlow = 0.65f)
                val bounds = EmoCompanionRenderer.draw(
                    canvas = canvas,
                    form = form,
                    cx = 120f,
                    cy = 120f,
                    maxW = 200f,
                    maxH = 200f,
                    pose = pose,
                    hdEyesEnabled = true,
                    hdStyle = HdEyeStyle.SPARKLE,
                    face = FaceId.SING_LA,
                    nowMs = 12_345L,
                )
                assertTrue("Bounds width should be positive for $form / $prop", bounds.width() > 10f)
                assertTrue("Bounds height should be positive for $form / $prop", bounds.height() > 10f)
            }
        }

        val presets = listOf(
            PropAnchorSpec.DEFAULT,
            PropAnchorSpec.ROBOT_BODY,
            PropAnchorSpec.OLD_FACE,
            PropAnchorSpec.SLIME,
            PropAnchorSpec.GHOSTIE,
            PropAnchorSpec.CLOUDIE,
            PropAnchorSpec.NUMI,
            PropAnchorSpec.EVE,
            PropAnchorSpec.ZUKI,
        )
        for (anchor in presets) {
            EmoPropRenderer.draw(
                canvas = canvas,
                cx = 120f,
                cy = 120f,
                bodyW = 120f,
                bodyH = 120f,
                prop = EmoProp.MIC,
                accentColor = 0xFF36D1FF.toInt(),
                isLightVisor = false,
                isOldFace = false,
                nowMs = 9999L,
                anchor = anchor,
            )
            EmoPropRenderer.draw(
                canvas = canvas,
                cx = 120f,
                cy = 120f,
                bodyW = 120f,
                bodyH = 120f,
                prop = EmoProp.GUITAR,
                accentColor = 0xFF7E57FF.toInt(),
                isLightVisor = true,
                isOldFace = false,
                nowMs = 9999L,
                anchor = anchor,
            )
        }
        bitmap.recycle()
    }

    @Test
    fun ttsSpeechCleanerStripsMarkdownAndEmojisPreservingBanglaAndBanglish() {
        val cleaned = JarvisVoiceResponder.cleanForSpeech(
            "🗣️ **Boss**, YouTube open korechi — *কী দেখবেন* বলুন! 🚀✨"
        )
        assertEquals("Boss, YouTube open korechi, কী দেখবেন বলুন!", cleaned)
        assertFalse(cleaned.contains("*"))
        assertFalse(cleaned.contains("🚀"))
    }

    @Test
    fun screenContextBuilderExtractsAppElementsAndFormatsReadAloudSummary() {
        val nodes = listOf(
            ScreenInspector.UiNodeInfo(id = 0, parentId = -1, text = "Search YouTube", isEditable = true, top = 80),
            ScreenInspector.UiNodeInfo(id = 1, parentId = -1, text = "Old Bangla Hits 90s", isClickable = true, top = 360),
            ScreenInspector.UiNodeInfo(id = 2, parentId = -1, text = "Lofi Chill Mix", isClickable = true, top = 620),
        )
        val snap = JarvisScreenContextBuilder.buildFromNodes(
            pkg = "com.google.android.youtube",
            appLabel = "YouTube",
            nodes = nodes,
        )
        assertEquals("YouTube", snap.appLabel)
        assertTrue(snap.hasEditableInput)
        assertTrue(snap.visibleItems.any { it.contains("Old Bangla Hits 90s") })

        val prompt = snap.toPromptSummary()
        assertTrue(prompt.contains("Foreground app: YouTube"))
        assertTrue(prompt.contains("Editable input visible: true"))

        val readBanglish = snap.toReadAloudSummary(JarvisVoiceStyle.BANGLISH_BOSS)
        assertTrue(readBanglish.contains("YouTube"))
        assertTrue(readBanglish.contains("Old Bangla Hits 90s"))

        val readBangla = snap.toReadAloudSummary(JarvisVoiceStyle.BANGLA_BOSS)
        assertTrue(readBangla.contains("বস"))
    }

    @Test
    fun commandParserSupportsReadScreenAndExpandedSettingsTargets() {
        assertEquals(Command.ReadScreen, CommandParser.parse("screen e ki ache poro"))
        assertEquals(Command.ReadScreen, CommandParser.parse("read screen"))
        assertEquals(Command.OpenSystemSettings(SettingsTarget.BATTERY), CommandParser.parse("battery settings khulo"))
        assertEquals(Command.OpenSystemSettings(SettingsTarget.STORAGE), CommandParser.parse("open storage settings"))
        assertEquals(Command.OpenSystemSettings(SettingsTarget.LOCATION), CommandParser.parse("location settings open koro"))
        assertEquals(Command.OpenSystemSettings(SettingsTarget.APPS), CommandParser.parse("apps settings khulo"))
        assertEquals(Command.OpenSystemSettings(SettingsTarget.ACCESSIBILITY), CommandParser.parse("accessibility settings"))
        assertEquals(Command.OpenSystemSettings(SettingsTarget.NETWORK), CommandParser.parse("network settings khulo"))
    }

    @Test
    fun jarvisConversationMemoryMaintainsMultiTurnOrderAndResetsAfterIdle() {
        JarvisConversationMemory.recordTurn(
            userText = "youtube open koro",
            jarvisReply = "Boss, YouTube open korechi — ekhon ki dekhben bolen?",
            activeApp = "YouTube",
            actionsSummary = "Open app: youtube",
            nowMs = 1_000L,
        )
        JarvisConversationMemory.recordTurn(
            userText = "ekta old gan chalao",
            jarvisReply = "Ok Boss, old song chalacchi!",
            activeApp = "YouTube",
            actionsSummary = "Search in youtube: old bangla song",
            nowMs = 15_000L,
        )
        val snap = JarvisConversationMemory.snapshot(nowMs = 20_000L)
        assertEquals(2, snap.size)
        val prompt = JarvisConversationMemory.formatForPrompt(nowMs = 20_000L)
        assertTrue(prompt.contains("youtube open koro"))
        assertTrue(prompt.contains("ekta old gan chalao"))

        // After 11 minutes idle, memory resets cleanly
        assertTrue(JarvisConversationMemory.snapshot(nowMs = 700_000L).isEmpty())
    }

    @Test
    fun jarvisGeminiTurnInterpreterHandlesMultiTurnControlAndSafetyRules() {
        GeminiConfig.addKey(ctx, "AIzaTestJarvisKey123456", label = "Primary", makeActive = true)

        // Turn 1: Open YouTube + ask Boss what to watch
        val openYtTransport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                val payloadJson = """
                    {
                      "kind": "tasks",
                      "spoken_reply": "Boss, YouTube open korechi — ekhon ki dekhben bolen?",
                      "keep_listening": true,
                      "steps": [
                        {
                          "label_en": "Open YouTube",
                          "label_bn": "YouTube খুলুন",
                          "action": { "type": "open_app", "name": "youtube" }
                        }
                      ]
                    }
                """.trimIndent()
                val wrapper = """{"candidates":[{"content":{"parts":[{"text":${org.json.JSONObject.quote(payloadJson)}}]}}]}"""
                return GeminiCommandInterpreter.HttpResponse(200, wrapper)
            }

            override fun get(url: String) = GeminiCommandInterpreter.HttpResponse(404, "")
        }

        val turn1 = GeminiCommandInterpreter.interpretJarvisTurnWithAutoRouteSync(
            ctx = ctx,
            spokenText = "youtube open koro",
            screenContext = JarvisScreenContextBuilder.ScreenSnapshot(),
            history = emptyList(),
            voiceStyle = JarvisVoiceStyle.BANGLISH_BOSS,
            transport = openYtTransport,
        )
        assertTrue(turn1 is GeminiCommandInterpreter.JarvisTurnOutcome.Tasks)
        val t1 = turn1 as GeminiCommandInterpreter.JarvisTurnOutcome.Tasks
        assertEquals(Command.OpenApp("youtube"), t1.steps.first().command)
        assertTrue(t1.spokenReply.contains("YouTube"))
        assertTrue(t1.keepListening)

        JarvisConversationMemory.recordTurn(
            userText = "youtube open koro",
            jarvisReply = t1.spokenReply,
            activeApp = "YouTube",
            actionsSummary = "Open YouTube",
        )

        // Turn 2: Play an old song right inside YouTube context + inspect settings/read_screen
        var capturedRequest = ""
        val playSongTransport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                capturedRequest = jsonBody
                val payloadJson = """
                    {
                      "kind": "tasks",
                      "spoken_reply": "Ok Boss, old song chalacchi — kono problem hole ba change korte hole bolben!",
                      "keep_listening": true,
                      "steps": [
                        {
                          "label_en": "Search old songs",
                          "label_bn": "পুরনো গান খুঁজুন",
                          "action": { "type": "in_app_search", "app_name": "youtube", "query": "old bangla song" }
                        },
                        {
                          "label_en": "Play first result",
                          "label_bn": "প্রথম গান চালান",
                          "action": { "type": "play_screen_item", "index": 0 }
                        }
                      ]
                    }
                """.trimIndent()
                val wrapper = """{"candidates":[{"content":{"parts":[{"text":${org.json.JSONObject.quote(payloadJson)}}]}}]}"""
                return GeminiCommandInterpreter.HttpResponse(200, wrapper)
            }

            override fun get(url: String) = GeminiCommandInterpreter.HttpResponse(404, "")
        }

        val ytScreen = JarvisScreenContextBuilder.ScreenSnapshot(
            packageName = "com.google.android.youtube",
            appLabel = "YouTube",
            hasEditableInput = false,
            visibleItems = listOf("[Btn] Search", "[Btn] Home", "[Btn] Shorts"),
        )
        val turn2 = GeminiCommandInterpreter.interpretJarvisTurnWithAutoRouteSync(
            ctx = ctx,
            spokenText = "ekta old gan chalao",
            screenContext = ytScreen,
            history = JarvisConversationMemory.snapshot(),
            voiceStyle = JarvisVoiceStyle.BANGLISH_BOSS,
            transport = playSongTransport,
        )
        assertTrue(capturedRequest.contains("YouTube"))
        assertTrue(capturedRequest.contains("youtube open koro"))
        assertTrue(turn2 is GeminiCommandInterpreter.JarvisTurnOutcome.Tasks)
        val t2 = turn2 as GeminiCommandInterpreter.JarvisTurnOutcome.Tasks
        assertEquals(2, t2.steps.size)
        assertEquals(Command.InAppSearch("youtube", "old bangla song"), t2.steps[0].command)
        assertEquals(Command.PlayScreenItem(0), t2.steps[1].command)
        assertTrue(t2.spokenReply.contains("change korte hole bolben"))

        // Safety confirmation policy: act directly on YouTube/apps/settings/browser/screen; confirm only calls & sends
        assertNull(GeminiCommandInterpreter.requiresSafetyConfirmation(ctx, Command.OpenApp("youtube")))
        assertNull(GeminiCommandInterpreter.requiresSafetyConfirmation(ctx, Command.InAppSearch("youtube", "old song")))
        assertNull(GeminiCommandInterpreter.requiresSafetyConfirmation(ctx, Command.PlayScreenItem(0)))
        assertNull(GeminiCommandInterpreter.requiresSafetyConfirmation(ctx, Command.ChromeNavigate("google.com", true)))
        assertNull(GeminiCommandInterpreter.requiresSafetyConfirmation(ctx, Command.OpenSystemSettings(SettingsTarget.BATTERY)))
        assertNull(GeminiCommandInterpreter.requiresSafetyConfirmation(ctx, Command.ReadScreen))
        assertNotNull(GeminiCommandInterpreter.requiresSafetyConfirmation(ctx, Command.Call("Ammi")))
        assertNotNull(GeminiCommandInterpreter.requiresSafetyConfirmation(ctx, Command.AppCall("whatsapp", "Rahim", false)))
        assertNotNull(GeminiCommandInterpreter.requiresSafetyConfirmation(ctx, Command.AppMessage("whatsapp", "Rahim", "hi", send = true)))
        assertNotNull(GeminiCommandInterpreter.requiresSafetyConfirmation(ctx, Command.CloseAllApps))
    }

    @Test
    fun overlayRendersJarvisSpeakingStateWithTranscriptAndActions() {
        val manager = CommandOverlayManager(
            ctx = ctx,
            onConfirmClick = {},
            onCancelClick = {},
            onStopFlowClick = {},
            onPttTriggerClick = {},
            onDismissOrSleepClick = {},
        )
        val view = manager.buildViewForState(
            CommandOverlayManager.OverlayState.JarvisSpeaking(
                heardText = "ekta old gan chalao",
                spokenReply = "Ok Boss, old song chalacchi — change korte hole bolben!",
                keepListening = true,
                steps = listOf(
                    TaskPlanner.TaskStep(
                        index = 0,
                        labelEn = "Play old song",
                        labelBn = "পুরনো গান চালান",
                        command = Command.PlayScreenItem(0),
                        status = TaskPlanner.StepStatus.COMPLETED,
                    )
                ),
                modelLabel = "gemini-2.5-flash",
            )
        )
        val spokenText = view.findViewWithTag<TextView>("overlay_jarvis_spoken_text")
        assertNotNull(spokenText)
        assertTrue(spokenText.text.toString().contains("Ok Boss"))
        assertNotNull(view.findViewWithTag("overlay_jarvis_stop_voice"))
        assertNotNull(view.findViewWithTag("overlay_jarvis_reply"))
    }
}
