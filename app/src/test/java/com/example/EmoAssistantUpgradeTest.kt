package com.example

import android.content.Context
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.banglakeys.app.AfkAutoChatAgent
import com.banglakeys.app.AppAppearanceState
import com.banglakeys.app.AssistantPrefs
import com.banglakeys.app.ChatScreenInspector
import com.banglakeys.app.Command
import com.banglakeys.app.CommandOverlayManager
import com.banglakeys.app.Dir
import com.banglakeys.app.GeminiCommandInterpreter
import com.banglakeys.app.GeminiConfig
import com.banglakeys.app.LauncherIconController
import com.banglakeys.app.LiveCommandSuggester
import com.banglakeys.app.ScreenInspector
import com.banglakeys.app.Suggestions
import com.banglakeys.app.TaskPlanner
import com.banglakeys.app.Themes
import com.banglakeys.app.TypoFixStore
import com.banglakeys.app.VoiceLangMode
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

    @Test
    fun `multi-key vault supports single add, bulk import, deduplication, and masking`() {
        GeminiConfig.clearAllUserKeys(context)
        val bulk = GeminiConfig.importBulkKeys(
            context,
            """
            AIzaSyFirstVaultKey1234567890
            AIzaSySecondVaultKey1234567890, AIzaSyFirstVaultKey1234567890
            bad_short_key
            """.trimIndent()
        )
        assertEquals(2, bulk.addedSlots.size)
        assertEquals(1, bulk.duplicateCount)
        assertEquals(1, bulk.invalidCount)

        val single = GeminiConfig.addKey(context, "AIzaSyThirdVaultKey1234567890", label = "Work Key")
        assertTrue(single.added)
        assertEquals("Work Key", single.slot?.label)

        val slots = GeminiConfig.getKeySlots(context)
        assertEquals(3, slots.size)
        assertTrue(slots[0].maskedKey().startsWith("AIzaSy"))
        assertTrue(slots[0].maskedKey().contains("•••"))
        assertEquals(3, GeminiConfig.poolSummary(context).readyCount)
        assertTrue(GeminiConfig.poolSummary(context).autoRouteEnabled)
    }

    @Test
    fun `auto-router switches immediately from quota-limited key to next healthy key with cooldown`() {
        GeminiConfig.clearAllUserKeys(context)
        GeminiConfig.addKey(context, "AIzaSyQuotaHitKey1111111111", label = "Primary Key", makeActive = true)
        GeminiConfig.addKey(context, "AIzaSyBackupHealthyKey2222222", label = "Backup Key")

        val transport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                return if (url.contains("AIzaSyQuotaHitKey1111111111")) {
                    GeminiCommandInterpreter.HttpResponse(
                        429,
                        "",
                        """{"error":{"message":"Quota exceeded, please retry in 45s","status":"RESOURCE_EXHAUSTED"}}"""
                    )
                } else {
                    GeminiCommandInterpreter.HttpResponse(
                        200,
                        """{"candidates":[{"content":{"parts":[{"text":"Auto-routed reply OK!"}]}}]}"""
                    )
                }
            }

            override fun get(url: String) = GeminiCommandInterpreter.HttpResponse(200, "{}")
        }

        val res = GeminiCommandInterpreter.chatWithAutoRouteSync(
            ctx = context,
            history = emptyList(),
            userMessage = "Hello EMO",
            transport = transport
        )
        assertTrue(res.ok)
        assertEquals("Auto-routed reply OK!", res.replyText)
        assertEquals("Primary Key", res.rotatedFromLabel)
        assertEquals("Backup Key", res.keyLabelUsed)

        val slots = GeminiConfig.getKeySlots(context)
        assertEquals(GeminiConfig.KeyHealthStatus.COOLDOWN, slots[0].effectiveStatus())
        assertTrue(slots[0].cooldownRemainingSec() in 30..60)
        assertEquals(1, slots[0].quotaHitCount)
        assertEquals(GeminiConfig.KeyHealthStatus.READY, slots[1].effectiveStatus())
        assertEquals(slots[1].id, GeminiConfig.getActiveSlotId(context))
    }

    @Test
    fun `auto-router skips invalid keys and handles all-keys exhausted gracefully`() {
        GeminiConfig.clearAllUserKeys(context)
        GeminiConfig.addKey(context, "AIzaSyBadAuthKey11111111111", label = "Bad Key", makeActive = true)
        GeminiConfig.addKey(context, "AIzaSyExhaustedKey222222222", label = "Cooling Key")

        val transport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                return if (url.contains("AIzaSyBadAuthKey11111111111")) {
                    GeminiCommandInterpreter.HttpResponse(
                        400,
                        "",
                        """{"error":{"message":"API_KEY_INVALID"}}"""
                    )
                } else {
                    GeminiCommandInterpreter.HttpResponse(
                        429,
                        "",
                        """{"error":{"message":"Token limit exceeded"}}"""
                    )
                }
            }

            override fun get(url: String) = GeminiCommandInterpreter.HttpResponse(200, "{}")
        }

        val outcome = GeminiCommandInterpreter.interpretPlanWithAutoRouteSync(
            ctx = context,
            spokenText = "Youtube khulo",
            transport = transport
        )
        assertTrue(outcome is GeminiCommandInterpreter.PlanOutcome.Unavailable)
        val slots = GeminiConfig.getKeySlots(context)
        assertEquals(GeminiConfig.KeyHealthStatus.INVALID, slots[0].effectiveStatus())
        assertEquals(GeminiConfig.KeyHealthStatus.COOLDOWN, slots[1].effectiveStatus())

        GeminiConfig.resetAllCooldowns(context)
        assertEquals(2, GeminiConfig.poolSummary(context).readyCount)
    }

    @Test
    fun `typo fix store repairs banglish bangla and english misspellings locally and saves tokens`() {
        TypoFixStore.clearAll(context)
        assertEquals("Tomake", TypoFixStore.lookupLocalFix(context, "Tmake", recordHit = true))
        assertEquals("Bhisshas", TypoFixStore.lookupLocalFix(context, "Bisas", recordHit = true))
        assertEquals("Language", TypoFixStore.lookupLocalFix(context, "Languge", recordHit = true))
        assertEquals("স্যার", TypoFixStore.lookupLocalFix(context, "সের", recordHit = true))
        assertEquals("আম্মু", TypoFixStore.lookupLocalFix(context, "আমমু", recordHit = true))

        val snap = TypoFixStore.snapshot(context)
        assertEquals(5, snap.activeCorrectionCount)
        assertTrue(snap.totalCacheHits >= 5)
        assertTrue(snap.estimatedTokensSaved >= 100)

        TypoFixStore.undoFix(context, "Tmake")
        assertNull(TypoFixStore.lookupLocalFix(context, "Tmake", recordHit = false))
    }

    @Test
    fun `suggestions puts local typo fix first and repairs learned vocabulary`() {
        TypoFixStore.clearAll(context)
        val sug = Suggestions(context)
        sug.learn("languge", "languge", bangla = false)

        val enList = sug.suggestionsFor("Languge", bangla = false)
        assertTrue(enList.isNotEmpty())
        assertEquals("Language", enList.first())

        val repaired = TypoFixStore.repairSuggestionsStore(context, sug)
        assertTrue(repaired >= 1)
        val words = sug.learnedWordsSnapshot().map { it.first }
        assertTrue(words.contains("Language"))
    }

    @Test
    fun `gemini batch typo fix, smart reply, and afk reply work across multi-key auto-router`() {
        GeminiConfig.clearAllUserKeys(context)
        GeminiConfig.addKey(context, "AIzaSyBatchKeyOne11111111111", label = "Key 1", makeActive = true)
        GeminiConfig.addKey(context, "AIzaSyBatchKeyTwo22222222222", label = "Key 2")

        val transport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                if (url.contains("AIzaSyBatchKeyOne11111111111")) {
                    return GeminiCommandInterpreter.HttpResponse(
                        429, "", """{"error":{"message":"Quota exceeded"}}"""
                    )
                }
                val textPayload = when {
                    jsonBody.contains("spell-fixer") ->
                        """{"corrections":{"vlo":"bhalo","ammuu":"ammu"}}"""
                    jsonBody.contains("chat reply pills") ->
                        """{"replies":["Hae aschi ektu","W8 koro 2 min","Bolo ki hoiche?"]}"""
                    else ->
                        """{"reply":"hum achi ektu w8 koro"}"""
                }.replace("\"", "\\\"")
                return GeminiCommandInterpreter.HttpResponse(
                    200,
                    """{"candidates":[{"content":{"parts":[{"text":"$textPayload"}]}}]}"""
                )
            }

            override fun get(url: String) = GeminiCommandInterpreter.HttpResponse(200, "{}")
        }

        val batch = GeminiCommandInterpreter.batchFixTyposWithAutoRouteSync(
            context, listOf("vlo", "ammuu"), transport
        )
        assertTrue(batch.ok)
        assertEquals("bhalo", batch.corrections["vlo"])
        assertEquals("Key 2", batch.keyLabelUsed)

        GeminiConfig.resetAllCooldowns(context)
        val smart = GeminiCommandInterpreter.suggestChatRepliesWithAutoRouteSync(
            context,
            incomingMessages = listOf("oi kotha"),
            partnerName = "Romi",
            draftText = null,
            isBanglaKeyboard = false,
            transport = transport
        )
        assertTrue(smart.ok)
        assertEquals(3, smart.replies.size)

        GeminiConfig.resetAllCooldowns(context)
        val afk = GeminiCommandInterpreter.generateAfkReplyWithAutoRouteSync(
            context,
            partnerName = "Romi",
            awayReason = "went to the washroom",
            toneHint = "Banglish",
            history = emptyList(),
            latestIncoming = "oi kotha",
            transport = transport
        )
        assertTrue(afk.ok)
        assertEquals("hum achi ektu w8 koro", afk.replyText)
    }

    @Test
    fun `chat screen inspector detects open chat thread, partner name, and incoming vs outgoing bubbles`() {
        val nodes = listOf(
            ScreenInspector.UiNodeInfo(
                id = 1,
                parentId = 0,
                className = "android.widget.TextView",
                viewId = "com.whatsapp:id/conversation_contact_name",
                text = "Romi",
                hintText = "",
                contentDescription = "",
                isClickable = true,
                isEditable = false,
                isVisible = true,
                left = 180, top = 90, right = 450, bottom = 150
            ),
            ScreenInspector.UiNodeInfo(
                id = 2,
                parentId = 0,
                className = "android.widget.TextView",
                viewId = "com.whatsapp:id/date_divider_tv",
                text = "Today",
                hintText = "",
                contentDescription = "",
                isClickable = false,
                isEditable = false,
                isVisible = true,
                left = 400, top = 300, right = 680, bottom = 360
            ),
            ScreenInspector.UiNodeInfo(
                id = 3,
                parentId = 0,
                className = "android.widget.TextView",
                viewId = "com.whatsapp:id/message_text",
                text = "oi kotha",
                hintText = "",
                contentDescription = "",
                isClickable = false,
                isEditable = false,
                isVisible = true,
                left = 40, top = 420, right = 460, bottom = 500
            ),
            ScreenInspector.UiNodeInfo(
                id = 4,
                parentId = 0,
                className = "android.widget.TextView",
                viewId = "com.whatsapp:id/message_text_out",
                text = "hum achi ektu w8 koro",
                hintText = "",
                contentDescription = "",
                isClickable = false,
                isEditable = false,
                isVisible = true,
                left = 540, top = 540, right = 1020, bottom = 630
            ),
            ScreenInspector.UiNodeInfo(
                id = 5,
                parentId = 0,
                className = "android.widget.EditText",
                viewId = "com.whatsapp:id/entry",
                text = "",
                hintText = "Message",
                contentDescription = "",
                isClickable = true,
                isEditable = true,
                isVisible = true,
                left = 120, top = 1980, right = 900, bottom = 2120
            )
        )

        val snap = ChatScreenInspector.inspect("com.whatsapp", nodes, screenWidth = 1080, screenHeight = 2280)
        assertTrue(snap.isOpenChatThread)
        assertEquals("WhatsApp", snap.profile?.label)
        assertEquals("Romi", snap.partnerName)
        assertEquals(2, snap.messages.size)
        assertEquals("oi kotha", snap.latestIncoming?.text)
        assertFalse(snap.messages.any { it.text == "Today" })
    }

    @Test
    fun `afk auto chat agent prevents self reply loops and disarms on touch`() {
        val sent = setOf("hum achi ektu w8 koro")
        val handled = setOf("whatsapp:romi:oi kotha")

        assertFalse(
            AfkAutoChatAgent.shouldProcessIncomingForTest(
                incomingText = "Hum achi ektu w8 koro",
                sentSet = sent,
                handledSet = handled,
                turnKey = "whatsapp:romi:hum achi ektu w8 koro"
            )
        )
        assertFalse(
            AfkAutoChatAgent.shouldProcessIncomingForTest(
                incomingText = "oi kotha",
                sentSet = sent,
                handledSet = handled,
                turnKey = "whatsapp:romi:oi kotha"
            )
        )
        assertTrue(
            AfkAutoChatAgent.shouldProcessIncomingForTest(
                incomingText = "Rag korbo ki somossa tomar",
                sentSet = sent,
                handledSet = handled,
                turnKey = "whatsapp:romi:rag korbo ki somossa tomar"
            )
        )

        GeminiConfig.clearAllUserKeys(context)
        GeminiConfig.addKey(context, "AIzaSyAfkTestKey1234567890", label = "AFK Key", makeActive = true)
        assertTrue(AfkAutoChatAgent.arm(context))
        assertTrue(AfkAutoChatAgent.isEnabled())
        AfkAutoChatAgent.onUserTouchOrTyping(context)
        assertFalse(AfkAutoChatAgent.isEnabled())
    }

    @Test
    fun `launcher icon change is deferred while app is in foreground or picking media and applies on exit`() {
        LauncherIconController.resetLifecycleForTest()
        val zukiState = AppAppearanceState(
            syncAppIconWithEmo = true,
            activeThemeId = Themes.EMO_ZUKI_ID,
            activeEmoForm = EmoForm.ZUKI_FOX,
        )

        // Simulate app in foreground: choosing an EMO theme must queue instead of calling PackageManager
        LauncherIconController.onActivityStarted()
        assertTrue(LauncherIconController.isForegroundActive())

        val resolved = LauncherIconController.syncActiveIcon(context, zukiState, deferIfForeground = true)
        assertEquals(LauncherIconController.IconVariant.ZUKI, resolved)
        assertEquals(LauncherIconController.IconVariant.ZUKI.key, LauncherIconController.pendingVariantKey.value)
        assertTrue(LauncherIconController.hasPendingUpdate(context, LauncherIconController.IconVariant.ZUKI))
        assertFalse(LauncherIconController.applyPendingIconUpdate(context))

        // Simulate Photo Picker open with no foreground Activity: must still suppress apply until picker finishes
        LauncherIconController.resetLifecycleForTest()
        LauncherIconController.markExternalPickerStarted()
        assertTrue(LauncherIconController.isExternalPickerActive())
        assertFalse(LauncherIconController.applyPendingIconUpdate(context))

        // Persist Zuki in prefs, finish picker, and verify safe background apply clears pending state
        context.getSharedPreferences("bk_app_appearance", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("sync_app_icon_with_emo", true)
            .putString("active_emo_form", EmoForm.ZUKI_FOX.name)
            .commit()
        context.getSharedPreferences("banglakeys_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("active_theme", Themes.EMO_ZUKI_ID)
            .commit()

        LauncherIconController.markExternalPickerFinished()
        assertFalse(LauncherIconController.isForegroundActive())
        LauncherIconController.applyPendingIconUpdate(context)
        assertNull(LauncherIconController.pendingVariantKey.value)
        LauncherIconController.resetLifecycleForTest()
    }
}
