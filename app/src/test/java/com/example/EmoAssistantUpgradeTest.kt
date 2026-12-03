package com.example

import android.content.Context
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.banglakeys.app.AssistantPrefs
import com.banglakeys.app.Command
import com.banglakeys.app.CommandOverlayManager
import com.banglakeys.app.Dir
import com.banglakeys.app.GeminiCommandInterpreter
import com.banglakeys.app.GeminiConfig
import com.banglakeys.app.LiveCommandSuggester
import com.banglakeys.app.TaskPlanner
import com.banglakeys.app.VoiceLangMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EmoAssistantUpgradeTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        GeminiConfig.clearCachedModel(context)
    }

    @Test
    fun `task planner splits user youtube 4-step voice workflow accurately`() {
        val spoken = "1. Youtube opan koro 2. search koro doreamon 3. scroll kore dekho 4. konta beshi views sheta play koro"
        val steps = TaskPlanner.planLocal(spoken)

        assertNotNull("Expected 4-step local task plan", steps)
        assertEquals(4, steps!!.size)

        assertEquals(Command.OpenApp("youtube"), steps[0].command)
        val searchCmd = steps[1].command as? Command.InAppSearch
        assertNotNull("Step 2 should resolve to InAppSearch", searchCmd)
        assertEquals("youtube", searchCmd!!.appKey)
        assertTrue(searchCmd.query.contains("doreamon") || searchCmd.query.contains("doraemon"))

        assertTrue(steps[2].command is Command.ScrollAndInspect)
        assertEquals(Command.PlayMostViewedOnScreen, steps[3].command)
    }

    @Test
    fun `task planner splits bangla connectors into sequential steps`() {
        val spoken = "Chrome khulo tarpor niche scroll koro"
        val steps = TaskPlanner.planLocal(spoken)

        assertNotNull(steps)
        assertEquals(2, steps!!.size)
        assertEquals(Command.OpenApp("chrome"), steps[0].command)
        assertTrue(steps[1].command is Command.Swipe)
        assertEquals(Dir.DOWN, (steps[1].command as Command.Swipe).dir)
    }

    @Test
    fun `live command suggester returns relevant chips for partial bangla and english speech`() {
        val ytMatches = LiveCommandSuggester.suggest("yout", isBanglaUi = false)
        assertTrue(ytMatches.any { it.command == Command.OpenApp("youtube") })

        val viewMatches = LiveCommandSuggester.suggest("beshi view", isBanglaUi = true)
        assertTrue(viewMatches.any { it.command == Command.PlayMostViewedOnScreen })

        val bnScrollMatches = LiveCommandSuggester.suggest("স্ক্রল করে", isBanglaUi = true)
        assertTrue(bnScrollMatches.any {
            it.command is Command.ScrollAndInspect || it.command is Command.Swipe
        })
    }

    @Test
    fun `gemini free-tier cascade recovers from 404 via model fallback and caches working model`() {
        val requestedUrls = mutableListOf<String>()
        val transport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                requestedUrls.add(url)
                return when {
                    url.contains("gemini-2.5-flash:") ->
                        GeminiCommandInterpreter.HttpResponse(404, "", """{"error":{"message":"Model not found"}}""")
                    url.contains("gemini-2.5-flash-lite:") ->
                        GeminiCommandInterpreter.HttpResponse(
                            200,
                            """{"candidates":[{"content":{"parts":[{"text":"OK"}]}}]}"""
                        )
                    else -> GeminiCommandInterpreter.HttpResponse(404, "", "")
                }
            }

            override fun get(url: String): GeminiCommandInterpreter.HttpResponse {
                return GeminiCommandInterpreter.HttpResponse(
                    200,
                    """{"models":[{"name":"models/gemini-2.5-flash-lite","supportedGenerationMethods":["generateContent"]}]}"""
                )
            }
        }

        val health = GeminiCommandInterpreter.testKeyHealthSync(context, "AIzaSyFreeTierTestKey123", transport)
        assertTrue(health.ok)
        assertEquals("gemini-2.5-flash-lite", health.workingModel)
        assertEquals("gemini-2.5-flash-lite", GeminiConfig.getCachedWorkingModel(context, "AIzaSyFreeTierTestKey123"))
        assertTrue(requestedUrls.size >= 2)
    }

    @Test
    fun `gemini planner retries without schema on 400 and parses multi-step and QA json`() {
        var callCount = 0
        val transport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                callCount++
                // First payload includes responseSchema -> simulate 400; second omits it -> 200 OK
                return if (callCount == 1 && jsonBody.contains("responseSchema")) {
                    GeminiCommandInterpreter.HttpResponse(400, "", """{"error":{"message":"Unknown schema field"}}""")
                } else {
                    val planJson = """
                        {
                          "kind": "tasks",
                          "steps": [
                            {"label_en": "Open YouTube", "label_bn": "YouTube খুলুন", "action": {"type": "open_app", "name": "youtube"}},
                            {"label_en": "Search doraemon", "label_bn": "ডোরেমন খুঁজুন", "action": {"type": "in_app_search", "app_name": "youtube", "query": "doraemon"}},
                            {"label_en": "Scroll & inspect", "label_bn": "স্ক্রল করে দেখুন", "action": {"type": "scroll_and_inspect", "scrolls": 2, "direction": "down"}},
                            {"label_en": "Play most viewed", "label_bn": "বেশি ভিউ চালান", "action": {"type": "play_most_viewed"}}
                          ]
                        }
                    """.trimIndent().replace("\"", "\\\"").replace("\n", "")
                    GeminiCommandInterpreter.HttpResponse(
                        200,
                        """{"candidates":[{"content":{"parts":[{"text":"$planJson"}]}}]}"""
                    )
                }
            }

            override fun get(url: String): GeminiCommandInterpreter.HttpResponse =
                GeminiCommandInterpreter.HttpResponse(200, "{}")
        }

        val outcome = GeminiCommandInterpreter.interpretPlanSync(
            ctx = context,
            key = "AIzaSyTestPlanKey456",
            spokenText = "Youtube open kore doraemon search kore scroll kore beshi view play koro",
            transport = transport
        )
        assertTrue(outcome is GeminiCommandInterpreter.PlanOutcome.Tasks)
        val tasks = outcome as GeminiCommandInterpreter.PlanOutcome.Tasks
        assertEquals(4, tasks.steps.size)
        assertTrue(tasks.steps[2].command is Command.ScrollAndInspect)
        assertEquals(Command.PlayMostViewedOnScreen, tasks.steps[3].command)

        val qaOutcome = GeminiCommandInterpreter.parsePlanJson(
            """{"kind":"qa","answer":"বাংলাদেশের রাজধানী ঢাকা।"}""",
            "gemini-2.5-flash"
        )
        assertTrue(qaOutcome is GeminiCommandInterpreter.PlanOutcome.Answer)
        assertEquals("বাংলাদেশের রাজধানী ঢাকা।", (qaOutcome as GeminiCommandInterpreter.PlanOutcome.Answer).text)
    }

    @Test
    fun `gemini chat sync returns reply and catches unauthorized key errors clearly`() {
        val okTransport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String) =
                GeminiCommandInterpreter.HttpResponse(
                    200,
                    """{"candidates":[{"content":{"parts":[{"text":"হ্যালো! আমি EMO, ভালো আছি।"}]}}]}"""
                )
            override fun get(url: String) = GeminiCommandInterpreter.HttpResponse(200, "{}")
        }

        val chatOk = GeminiCommandInterpreter.chatSync(
            ctx = context,
            key = "AIzaSyChatKey789",
            history = listOf(GeminiCommandInterpreter.ChatTurn(isUser = true, text = "Hi")),
            userMessage = "কেমন আছো?",
            transport = okTransport
        )
        assertTrue(chatOk.ok)
        assertEquals("হ্যালো! আমি EMO, ভালো আছি।", chatOk.replyText)

        val errTransport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String) =
                GeminiCommandInterpreter.HttpResponse(403, "", """{"error":{"message":"API key expired"}}""")
            override fun get(url: String) = GeminiCommandInterpreter.HttpResponse(403, "", "")
        }
        val chatFail = GeminiCommandInterpreter.chatSync(
            ctx = context,
            key = "AIzaSyBadKey000",
            history = emptyList(),
            userMessage = "Hello",
            transport = errTransport
        )
        assertFalse(chatFail.ok)
        assertTrue(chatFail.errorEn?.contains("403") == true)
    }

    @Test
    fun `command overlay manager renders floating EMO buddy, suggestions, task checklist, and QA card`() {
        var clickedSuggestion: LiveCommandSuggester.CommandSuggestion? = null
        var langCycled = 0
        val overlay = CommandOverlayManager(
            ctx = context,
            onConfirmClick = {},
            onCancelClick = {},
            onStopFlowClick = {},
            onPttTriggerClick = {},
            onDismissOrSleepClick = {},
            onSuggestionClick = { clickedSuggestion = it },
            onCycleLangClick = { langCycled++ }
        )

        val orbView = overlay.buildViewForState(CommandOverlayManager.OverlayState.Dormant(isBangla = true))
        assertNotNull(orbView.findViewWithTag("floating_emo_buddy_btn"))

        val suggestions = LiveCommandSuggester.suggest("scroll", isBanglaUi = false)
        val listenView = overlay.buildViewForState(
            CommandOverlayManager.OverlayState.Listening(
                partialText = "scroll kore",
                awakeSec = 8,
                isPtt = true,
                suggestions = suggestions,
                langMode = VoiceLangMode.AUTO_BILINGUAL
            )
        )
        assertNotNull(listenView.findViewWithTag("overlay_live_transcript"))
        listenView.findViewWithTag<View>("overlay_lang_toggle")?.performClick()
        assertEquals(1, langCycled)

        val chip = listenView.findViewWithTag<View>("overlay_suggestion_chip_0")
        assertNotNull(chip)
        chip.performClick()
        assertNotNull(clickedSuggestion)

        val steps = TaskPlanner.planLocal("1. Youtube open koro 2. scroll kore dekho")!!
        val runView = overlay.buildViewForState(
            CommandOverlayManager.OverlayState.RunningFlow(
                appLabel = "Tasks (1/2)",
                stepStatus = "Open YouTube",
                steps = steps
            )
        )
        assertNotNull(runView.findViewWithTag("overlay_task_checklist"))

        val qaView = overlay.buildViewForState(
            CommandOverlayManager.OverlayState.QaAnswer(
                questionText = "Capital of Bangladesh?",
                answerText = "Dhaka is the capital of Bangladesh.",
                modelLabel = "gemini-2.5-flash"
            )
        )
        assertNotNull(qaView.findViewWithTag("overlay_qa_answer_text"))
    }

    @Test
    fun `voice language mode defaults to auto bilingual and persists updates`() {
        assertEquals(VoiceLangMode.AUTO_BILINGUAL, AssistantPrefs.voiceLangMode(context))
        AssistantPrefs.setVoiceLangMode(context, VoiceLangMode.BANGLA)
        assertEquals(VoiceLangMode.BANGLA, AssistantPrefs.voiceLangMode(context))
        AssistantPrefs.setVoiceLangMode(context, VoiceLangMode.ENGLISH)
        assertEquals(VoiceLangMode.ENGLISH, AssistantPrefs.voiceLangMode(context))
        AssistantPrefs.setVoiceLangMode(context, VoiceLangMode.AUTO_BILINGUAL)
    }
}
