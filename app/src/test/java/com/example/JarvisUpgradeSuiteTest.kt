package com.example

import android.content.Context
import android.media.AudioManager
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.banglakeys.app.AssistantPrefs
import com.banglakeys.app.Command
import com.banglakeys.app.CommandOverlayManager
import com.banglakeys.app.GeminiCommandInterpreter
import com.banglakeys.app.GeminiConfig
import com.banglakeys.app.JarvisAudioSessionManager
import com.banglakeys.app.JarvisConversationMemory
import com.banglakeys.app.JarvisScreenContextBuilder
import com.banglakeys.app.JarvisVoiceResponder
import com.banglakeys.app.JarvisVoiceStyle
import com.banglakeys.app.TaskPlanner
import com.banglakeys.app.VoiceLangMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class JarvisUpgradeSuiteTest {

    private lateinit var ctx: Context

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        JarvisConversationMemory.clear()
        GeminiConfig.clearAllUserKeys(ctx)
        AssistantPrefs.setJarvisVoiceStyle(ctx, JarvisVoiceStyle.BANGLISH_BOSS)
        AssistantPrefs.setJarvisBargeInEnabled(ctx, true)
    }

    @After
    fun tearDown() {
        JarvisConversationMemory.clear()
        GeminiConfig.clearAllUserKeys(ctx)
    }

    @Test
    fun bargeInEvaluatorIgnoresEchoGraceAndClicksButTriggersOnSustainedSpeech() {
        val evaluator = JarvisAudioSessionManager.BargeInEnergyEvaluator(
            minSpeechRms = 0.06f,
            requiredConsecutiveFrames = 3,
            noiseFloorMargin = 2.0f,
            echoGraceFrames = 4
        )
        // Early echo calibration frames do not trigger barge-in even if loud
        assertFalse(evaluator.onFrame(0.10f))
        assertFalse(evaluator.onFrame(0.10f))
        assertFalse(evaluator.onFrame(0.03f))
        assertFalse(evaluator.onFrame(0.02f))

        // Quiet ambient frames keep floor low without false positive
        assertFalse(evaluator.onFrame(0.02f))
        assertFalse(evaluator.onFrame(0.025f))

        // Single brief spike (2 frames) rejected by consecutive frame requirement
        assertFalse(evaluator.onFrame(0.22f))
        assertFalse(evaluator.onFrame(0.22f))
        assertFalse(evaluator.onFrame(0.02f))

        // 3 sustained speech frames above dynamic threshold trigger real-time barge-in
        assertFalse(evaluator.onFrame(0.25f))
        assertFalse(evaluator.onFrame(0.26f))
        assertTrue(evaluator.onFrame(0.24f))
    }

    @Test
    fun normalizedRmsComputesValidBoundsFromPcmSamples() {
        val silence = ShortArray(320) { 0 }
        assertEquals(0f, JarvisAudioSessionManager.computeNormalizedRms(silence), 0.0001f)

        val loud = ShortArray(320) { 16_384 }
        val rms = JarvisAudioSessionManager.computeNormalizedRms(loud)
        assertTrue("Expected RMS ~0.5, got $rms", rms in 0.45f..0.55f)
    }

    @Test
    fun voiceResponderSplitsMultilingualSentencesAndTruncatesOnBargeIn() {
        val banglaChunks = JarvisVoiceResponder.splitIntoSpeakableChunks(
            "বস, হোয়াটসঅ্যাপ খুলেছি। রহিমকে মেসেজ লিখেছি। এখন কি পাঠাবো?"
        )
        assertEquals(3, banglaChunks.size)
        assertEquals("বস, হোয়াটসঅ্যাপ খুলেছি।", banglaChunks[0])

        val responder = JarvisVoiceResponder(ctx)
        val staleDoneCalled = AtomicBoolean(false)
        responder.speak("First sentence. Second sentence.", forceSpeak = true, onDone = {
            staleDoneCalled.set(true)
        })
        val summary = responder.bargeInStop()
        assertFalse(responder.isSpeaking.value)
        assertFalse(staleDoneCalled.get())
        assertTrue(summary.wasSpeaking)
        responder.shutdown()
    }

    @Test
    fun conversationMemoryCompactsLongHistoryAndTracksActiveTaskContext() {
        for (i in 1..11) {
            JarvisConversationMemory.recordTurn(
                userText = "turn $i instruction",
                jarvisReply = "reply $i",
                activeApp = if (i == 1) "Chrome" else "YouTube",
                actionsSummary = "step_$i",
                nowMs = 1_000L + i * 1_000L
            )
        }
        val active = JarvisConversationMemory.snapshot(nowMs = 15_000L)
        assertEquals(8, active.size)
        val rolling = JarvisConversationMemory.rollingSummaryText(nowMs = 15_000L)
        assertTrue(rolling.contains("turn 1 instruction"))
        assertTrue(rolling.contains("turn 3 instruction"))

        JarvisConversationMemory.updateActiveTask(
            activeApp = "whatsapp",
            goalSummary = "Message Rahim arrival time",
            targetContact = "Rahim",
            draftText = "I will arrive in 10 minutes",
            currentStepLabel = "Open WhatsApp & draft",
            pendingConfirmationQuestion = "Send to Rahim?",
            isExecuting = false,
            nowMs = 16_000L
        )
        JarvisConversationMemory.markLastTurnInterrupted("reply 11 part", nowMs = 16_500L)
        val prompt = JarvisConversationMemory.formatForPrompt(nowMs = 17_000L)
        assertTrue(prompt.contains("Earlier Context Summary:"))
        assertTrue(prompt.contains("Active Task State:"))
        assertTrue(prompt.contains("contact=Rahim"))
        assertTrue(prompt.contains("[interrupted by user]"))
    }

    @Test
    fun geminiEngineParsesClarificationPreSpeechStreamingAndRespectsCancellation() {
        GeminiConfig.addKey(ctx, "AIzaTestJarvisKey987654", label = "Primary", makeActive = true)

        val partial = """{"kind":"tasks","pre_speech":"Okay, opening WhatsApp and finding Rahim."""
        assertEquals(
            "Okay, opening WhatsApp and finding Rahim.",
            GeminiCommandInterpreter.extractPartialJsonField(partial, "pre_speech")
        )

        // Clarification turn when instruction lacks detail
        val clarifyTransport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                val payload = """
                    {
                      "kind": "reply",
                      "spoken_reply": "Rahim-ke ki message pathate hobe Boss?",
                      "keep_listening": true,
                      "needs_clarification": true,
                      "detected_language": "banglish"
                    }
                """.trimIndent()
                val body = """{"candidates":[{"content":{"parts":[{"text":${org.json.JSONObject.quote(payload)}}]}}]}"""
                return GeminiCommandInterpreter.HttpResponse(200, body)
            }

            override fun get(url: String) = GeminiCommandInterpreter.HttpResponse(404, "")
        }

        val clarifyOut = GeminiCommandInterpreter.interpretJarvisTurnWithAutoRouteSync(
            ctx = ctx,
            spokenText = "whatsapp e rahim ke message dao",
            screenContext = JarvisScreenContextBuilder.ScreenSnapshot(),
            history = emptyList(),
            transport = clarifyTransport
        )
        assertTrue(clarifyOut is GeminiCommandInterpreter.JarvisTurnOutcome.Reply)
        val c = clarifyOut as GeminiCommandInterpreter.JarvisTurnOutcome.Reply
        assertTrue(c.needsClarification)
        assertTrue(c.keepListening)
        assertEquals("banglish", c.detectedLanguage)

        // WhatsApp multi-step turn with pre_speech + cancellation guard
        val whatsappTransport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                val payload = """
                    {
                      "kind": "tasks",
                      "pre_speech": "Okay, I'm opening WhatsApp and finding Rahim.",
                      "spoken_reply": "Your message to Rahim has been sent successfully.",
                      "keep_listening": true,
                      "detected_language": "en",
                      "steps": [
                        {
                          "label_en": "Send WhatsApp message to Rahim",
                          "label_bn": "WhatsApp-এ রহিমকে মেসেজ পাঠান",
                          "action": { "type": "app_message", "app_name": "whatsapp", "contact": "Rahim", "text": "I will arrive in 10 minutes", "send": true }
                        }
                      ]
                    }
                """.trimIndent()
                val body = """{"candidates":[{"content":{"parts":[{"text":${org.json.JSONObject.quote(payload)}}]}}]}"""
                return GeminiCommandInterpreter.HttpResponse(200, body)
            }

            override fun get(url: String) = GeminiCommandInterpreter.HttpResponse(404, "")
        }

        val whatsappOut = GeminiCommandInterpreter.interpretJarvisTurnWithAutoRouteSync(
            ctx = ctx,
            spokenText = "Open WhatsApp and send a message to Rahim saying I will arrive in 10 minutes",
            screenContext = JarvisScreenContextBuilder.ScreenSnapshot(),
            history = emptyList(),
            transport = whatsappTransport
        )
        assertTrue(whatsappOut is GeminiCommandInterpreter.JarvisTurnOutcome.Tasks)
        val t = whatsappOut as GeminiCommandInterpreter.JarvisTurnOutcome.Tasks
        assertEquals("Okay, I'm opening WhatsApp and finding Rahim.", t.preSpeech)
        assertEquals(Command.AppMessage("whatsapp", "Rahim", "I will arrive in 10 minutes", send = true), t.steps.first().command)

        // Cancelled turn never resolves success
        val cancelledOut = GeminiCommandInterpreter.interpretJarvisTurnWithAutoRouteSync(
            ctx = ctx,
            spokenText = "hello jarvis",
            screenContext = JarvisScreenContextBuilder.ScreenSnapshot(),
            history = emptyList(),
            transport = whatsappTransport,
            isCancelled = { true }
        )
        assertTrue(cancelledOut is GeminiCommandInterpreter.JarvisTurnOutcome.Unavailable)
    }

    @Test
    fun overlayRendersThinkingAudioMeterInterruptedAndBargeInStates() {
        val manager = CommandOverlayManager(
            ctx = ctx,
            onConfirmClick = {},
            onCancelClick = {},
            onStopFlowClick = {},
            onPttTriggerClick = {},
            onDismissOrSleepClick = {},
        )

        val listeningView = manager.buildViewForState(
            CommandOverlayManager.OverlayState.Listening(
                partialText = "whatsapp e rahim",
                awakeSec = 25,
                isPtt = true,
                langMode = VoiceLangMode.AUTO_BILINGUAL,
                audioLevel = 0.72f,
                isThinking = false
            )
        )
        assertNotNull(listeningView.findViewWithTag<View>("overlay_mic_level_bar"))
        assertEquals("Listening Live", listeningView.findViewWithTag<TextView>("overlay_listen_status_label").text.toString())

        val thinkingView = manager.buildViewForState(
            CommandOverlayManager.OverlayState.Listening(
                partialText = "Jarvis thinking…",
                awakeSec = null,
                isPtt = false,
                isThinking = true
            )
        )
        assertTrue(thinkingView.findViewWithTag<TextView>("overlay_listen_status_label").text.toString().contains("Thinking"))

        val interruptedView = manager.buildViewForState(
            CommandOverlayManager.OverlayState.Interrupted(
                previousReplySnippet = "I was saying something"
            )
        )
        val interruptedBadge = interruptedView.findViewWithTag<TextView>("overlay_interrupted_badge")
        assertNotNull(interruptedBadge)
        assertTrue(interruptedBadge.text.toString().contains("Interrupted"))

        val flowView = manager.buildViewForState(
            CommandOverlayManager.OverlayState.RunningFlow(
                appLabel = "Jarvis (1/2)",
                stepStatus = "Finding Rahim…",
                steps = listOf(
                    TaskPlanner.TaskStep(0, "Open WhatsApp & draft", "WhatsApp খুলুন", Command.OpenApp("whatsapp"), TaskPlanner.StepStatus.RUNNING)
                ),
                canBargeIn = true
            )
        )
        assertNotNull(flowView.findViewWithTag<View>("overlay_flow_barge_in"))
    }

    @Test
    fun audioSessionManagerRequestsFocusAndDetachesCleanly() {
        val session = JarvisAudioSessionManager(ctx)
        var focusLostCalled = false
        session.attach(object : JarvisAudioSessionManager.Callbacks {
            override fun onAudioFocusLost(isTransient: Boolean, canDuck: Boolean) {
                focusLostCalled = true
            }

            override fun onAudioFocusRegained() {}
            override fun onRouteChanged(route: JarvisAudioSessionManager.AudioRoute) {}
            override fun onSpeechBargeInDetected() {}
        })
        session.requestVoiceFocus()
        assertNotNull(session.refreshAudioRoute())
        session.updateLiveRmsDb(4.0f)
        assertTrue(session.audioLevel.value > 0.3f)
        assertFalse(focusLostCalled)
        session.detach()
        assertFalse(session.bargeInMonitoring.value)
        assertEquals(AudioManager.MODE_NORMAL, (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).mode)
    }
}
