package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.emokeys.app.AfkAutoChatAgent
import com.emokeys.app.AutoReplyIntelligence
import com.emokeys.app.ChatScreenInspector
import com.emokeys.app.GeminiCommandInterpreter
import com.emokeys.app.GeminiConfig
import com.emokeys.app.ScreenInspector
import com.emokeys.app.ThreadContextReader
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
class SmartAutoReplyUpgradeTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        GeminiConfig.clearCachedModel(context)
    }

    @Test
    fun `chat screen inspector supports 18+ messengers, safe universal detection, and blocks non-chat apps`() {
        assertNotNull(ChatScreenInspector.supportedMessengerFor("com.whatsapp"))
        assertNotNull(ChatScreenInspector.supportedMessengerFor("com.instagram.android"))
        assertNotNull(ChatScreenInspector.supportedMessengerFor("com.viber.voip"))
        assertNotNull(ChatScreenInspector.supportedMessengerFor("com.discord"))
        assertNotNull(ChatScreenInspector.supportedMessengerFor("org.thoughtcrime.securesms"))
        assertNotNull(ChatScreenInspector.supportedMessengerFor("com.google.android.apps.messaging"))

        val chatNodes = listOf(
            ScreenInspector.UiNodeInfo(
                id = 1, parentId = 0, text = "Romi", isVisible = true,
                left = 180, top = 80, right = 420, bottom = 140
            ),
            ScreenInspector.UiNodeInfo(
                id = 2, parentId = 0, className = "androidx.recyclerview.widget.RecyclerView",
                isVisible = true, isScrollable = true,
                left = 0, top = 200, right = 1080, bottom = 1900
            ),
            ScreenInspector.UiNodeInfo(
                id = 3, parentId = 2, text = "oi kothay tui?", isVisible = true,
                left = 40, top = 700, right = 520, bottom = 820
            ),
            ScreenInspector.UiNodeInfo(
                id = 4, parentId = 2, text = "ashchi ektu pore", isVisible = true,
                left = 540, top = 860, right = 1040, bottom = 960
            ),
            ScreenInspector.UiNodeInfo(
                id = 5, parentId = 0, className = "android.widget.EditText",
                hintText = "Write a message...", isEditable = true, isVisible = true,
                left = 40, top = 1960, right = 880, bottom = 2100
            ),
            ScreenInspector.UiNodeInfo(
                id = 6, parentId = 0, contentDescription = "Send", isClickable = true, isVisible = true,
                left = 900, top = 1960, right = 1040, bottom = 2100
            )
        )

        val universalSnap = ChatScreenInspector.inspect(
            packageName = "com.local.desichat",
            nodes = chatNodes,
            screenWidth = 1080,
            screenHeight = 2280,
            allowUniversalDetection = true
        )
        assertTrue(universalSnap.isOpenChatThread)
        assertEquals(true, universalSnap.profile?.isUniversalDetected)
        assertEquals("Desichat", universalSnap.profile?.label)
        assertNotNull(universalSnap.scrollableNode)
        assertEquals("oi kothay tui?", universalSnap.latestIncoming?.text)

        val disabledSnap = ChatScreenInspector.inspect(
            packageName = "com.local.desichat",
            nodes = chatNodes,
            screenWidth = 1080,
            screenHeight = 2280,
            allowUniversalDetection = false
        )
        assertFalse(disabledSnap.isOpenChatThread)
        assertNull(disabledSnap.profile)

        val chromeSnap = ChatScreenInspector.inspect(
            packageName = "com.android.chrome",
            nodes = chatNodes,
            screenWidth = 1080,
            screenHeight = 2280,
            allowUniversalDetection = true
        )
        assertFalse(chromeSnap.isOpenChatThread)
        assertTrue(ChatScreenInspector.isBlockedNonChatApp("com.android.chrome"))
    }

    @Test
    fun `thread context reader merges scrolled windows chronologically without boundary duplicates`() {
        val older = listOf(
            ChatScreenInspector.ChatMessageBubble("kal kothay jabi?", isIncoming = true, top = 300, bottom = 380),
            ChatScreenInspector.ChatMessageBubble("campus e jabo sokale", isIncoming = false, top = 400, bottom = 480),
            ChatScreenInspector.ChatMessageBubble("accha thik ache", isIncoming = true, top = 500, bottom = 580)
        )
        val newer = listOf(
            ChatScreenInspector.ChatMessageBubble("campus e jabo sokale", isIncoming = false, top = 220, bottom = 300),
            ChatScreenInspector.ChatMessageBubble("accha thik ache", isIncoming = true, top = 320, bottom = 400),
            ChatScreenInspector.ChatMessageBubble("ekhon ber hos?", isIncoming = true, top = 420, bottom = 500)
        )

        val merged = ThreadContextReader.mergeThreadWindows(older, newer)
        assertEquals(4, merged.size)
        assertEquals(
            listOf("kal kothay jabi?", "campus e jabo sokale", "accha thik ache", "ekhon ber hos?"),
            merged.map { it.text }
        )

        val turns = ThreadContextReader.toChatTurns(merged)
        assertEquals(4, turns.size)
        assertTrue(turns[0].isUser)
        assertFalse(turns[1].isUser)

        val digest = ThreadContextReader.ThreadDigest(
            threadKey = "whatsapp:romi",
            turns = turns,
            lastReadAtMs = 10_000L,
            hasScrolledHistory = true
        )
        assertFalse(ThreadContextReader.shouldReadHistory(digest, newer.takeLast(1), nowMs = 25_000L))
        assertTrue(ThreadContextReader.shouldReadHistory(digest, newer.takeLast(1), nowMs = 250_000L))
    }

    @Test
    fun `auto reply intelligence detects moods, banglish and multilingual scripts, and humanizes AI tells`() {
        assertEquals(
            AutoReplyIntelligence.ConversationMood.FUN,
            AutoReplyIntelligence.detectMood(listOf("pagol naki haha 😂"), "treat dibi kobe?")
        )
        assertEquals(
            AutoReplyIntelligence.ConversationMood.SERIOUS,
            AutoReplyIntelligence.detectMood(listOf("urgent kotha ache"), "ekhon taka dorkar")
        )
        assertEquals(
            AutoReplyIntelligence.ConversationMood.SAD_EMPATHY,
            AutoReplyIntelligence.detectMood(listOf("ajke amar mon kharap"), "kanna pacche khub 😭")
        )
        assertEquals(
            AutoReplyIntelligence.ConversationMood.MOTIVATIONAL,
            AutoReplyIntelligence.detectMood(listOf("kal exam"), "khub tension lagche parbo na mone hoy")
        )
        assertEquals(
            AutoReplyIntelligence.ConversationMood.CASUAL_WARM,
            AutoReplyIntelligence.detectMood(listOf("ki khobor?"), "koi acho ekhon")
        )

        assertEquals(
            AutoReplyIntelligence.DetectedLanguage.BANGLISH,
            AutoReplyIntelligence.detectLanguage(emptyList(), "oi tumi kothay acho ekhon?")
        )
        assertEquals(
            AutoReplyIntelligence.DetectedLanguage.BANGLA,
            AutoReplyIntelligence.detectLanguage(emptyList(), "তুমি এখন কোথায় আছো?")
        )
        assertEquals(
            AutoReplyIntelligence.DetectedLanguage.ENGLISH,
            AutoReplyIntelligence.detectLanguage(emptyList(), "Where are you going tonight")
        )
        assertEquals(
            AutoReplyIntelligence.DetectedLanguage.HINDI_HINGLISH,
            AutoReplyIntelligence.detectLanguage(emptyList(), "kya kar rahe ho bhai kal milte hain")
        )

        val cleanedSerious = AutoReplyIntelligence.humanizeReply(
            rawReply = "Of course! \"Ekta minute wait koro, ami dekhchi 😂\"",
            mood = AutoReplyIntelligence.ConversationMood.SERIOUS,
            language = AutoReplyIntelligence.DetectedLanguage.BANGLISH,
            recentSentReplies = emptyList()
        )
        assertFalse(cleanedSerious.contains("Of course", ignoreCase = true))
        assertFalse(cleanedSerious.contains("😂"))

        val casualSecond = AutoReplyIntelligence.humanizeReply(
            rawReply = "hum achi ektu w8 koro. 😊",
            mood = AutoReplyIntelligence.ConversationMood.CASUAL_WARM,
            language = AutoReplyIntelligence.DetectedLanguage.BANGLISH,
            recentSentReplies = listOf("accha bolo ki hoise 😅")
        )
        assertEquals("hum achi ektu w8 koro", casualSecond)
    }

    @Test
    fun `gemini afk payload and auto-route reply produce human banglish text and agent persists settings`() {
        val payload = GeminiCommandInterpreter.buildAfkReplyPayload(
            partnerName = "Romi",
            awayReason = "went to the washroom",
            toneHint = AfkAutoChatAgent.AfkTone.MATCH_CHAT.promptHint,
            history = listOf(
                GeminiCommandInterpreter.ChatTurn(isUser = true, text = "oi kothay"),
                GeminiCommandInterpreter.ChatTurn(isUser = false, text = "hum achi ektu w8 koro")
            ),
            latestIncoming = "rag korbo kintu!",
            detectedMood = AutoReplyIntelligence.ConversationMood.SERIOUS,
            detectedLanguage = AutoReplyIntelligence.DetectedLanguage.BANGLISH,
            recentSentReplies = listOf("hum achi ektu w8 koro")
        )
        assertTrue(payload.contains("Bangla & Banglish Mastery"))
        assertTrue(payload.contains("Situational Mood: Serious"))
        assertTrue(payload.contains("DO NOT use any playful or silly emojis"))
        assertTrue(payload.contains("oi kothay"))
        assertTrue(payload.contains("rag korbo kintu!"))

        GeminiConfig.clearAllUserKeys(context)
        GeminiConfig.addKey(context, "AIzaSyAutoReplyTestKey1234567", label = "Test Key", makeActive = true)
        val fakeTransport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                val replyJson = """{"reply":"Sure! areh rag korio na bolo ki hoise."}"""
                val escaped = org.json.JSONObject.quote(replyJson)
                return GeminiCommandInterpreter.HttpResponse(
                    200,
                    """{"candidates":[{"content":{"parts":[{"text":$escaped}]}}]}"""
                )
            }

            override fun get(url: String) = GeminiCommandInterpreter.HttpResponse(200, "{}")
        }
        val res = GeminiCommandInterpreter.generateAfkReplyWithAutoRouteSync(
            ctx = context,
            partnerName = "Romi",
            awayReason = "washroom",
            toneHint = AfkAutoChatAgent.AfkTone.MATCH_CHAT.promptHint,
            history = listOf(GeminiCommandInterpreter.ChatTurn(isUser = true, text = "rag korbo")),
            latestIncoming = "ki somossa tomar",
            detectedMood = AutoReplyIntelligence.ConversationMood.CASUAL_WARM,
            detectedLanguage = AutoReplyIntelligence.DetectedLanguage.BANGLISH,
            recentSentReplies = emptyList(),
            transport = fakeTransport
        )
        assertTrue(res.ok)
        assertEquals("areh rag korio na bolo ki hoise", res.replyText)

        // Agent persists new switches, mood preference, and language tone
        AfkAutoChatAgent.setAllChatAppsEnabled(context, false)
        AfkAutoChatAgent.setScrollHistoryEnabled(context, false)
        AfkAutoChatAgent.selectMoodPreference(context, AutoReplyIntelligence.MoodPreference.FUN)
        AfkAutoChatAgent.selectTone(context, AfkAutoChatAgent.AfkTone.BANGLA)
        val reloaded = AfkAutoChatAgent.loadSavedConfig(context)
        assertFalse(reloaded.allChatAppsEnabled)
        assertFalse(reloaded.scrollHistoryEnabled)
        assertEquals(AutoReplyIntelligence.MoodPreference.FUN, reloaded.moodPreference)
        assertEquals(AfkAutoChatAgent.AfkTone.BANGLA, reloaded.tone)
    }

    @Test
    fun `imo accessibility layout with contentDescription bubbles, ancestor send icon, and open keyboard box detects cleanly`() {
        val imoNodes = listOf(
            ScreenInspector.UiNodeInfo(
                id = 1, parentId = 0, text = "Nabil", isVisible = true,
                left = 160, top = 70, right = 420, bottom = 140
            ),
            ScreenInspector.UiNodeInfo(
                id = 2, parentId = 0, className = "androidx.recyclerview.widget.RecyclerView",
                isVisible = true, isScrollable = true,
                left = 0, top = 180, right = 1080, bottom = 920
            ),
            ScreenInspector.UiNodeInfo(
                id = 3, parentId = 2, text = "",
                contentDescription = "ajke class e jabi na?",
                isVisible = true,
                left = 36, top = 460, right = 540, bottom = 580
            ),
            // Input box sits around 45% height when the soft keyboard is open
            ScreenInspector.UiNodeInfo(
                id = 4, parentId = 0, className = "android.widget.EditText",
                viewId = "com.imo.android.imoim:id/et_msg",
                isEditable = true, isVisible = true,
                left = 30, top = 960, right = 880, bottom = 1100
            ),
            // Clickable parent wrapper + inner non-clickable ImageView send icon
            ScreenInspector.UiNodeInfo(
                id = 5, parentId = 0, className = "android.widget.FrameLayout",
                viewId = "com.imo.android.imoim:id/btn_send",
                isClickable = true, isVisible = true,
                left = 900, top = 960, right = 1050, bottom = 1100
            ),
            ScreenInspector.UiNodeInfo(
                id = 6, parentId = 5, className = "android.widget.ImageView",
                viewId = "com.imo.android.imoim:id/iv_send",
                isClickable = false, isVisible = true,
                left = 920, top = 980, right = 1030, bottom = 1080
            )
        )

        val snap = ChatScreenInspector.inspect(
            packageName = "com.imo.android.imoim",
            nodes = imoNodes,
            screenWidth = 1080,
            screenHeight = 2280,
            allowUniversalDetection = true
        )
        assertTrue(snap.isOpenChatThread)
        assertTrue(snap.hasMessageInput)
        assertEquals("imo", snap.profile?.key)
        assertEquals("ajke class e jabi na?", snap.latestIncoming?.text)

        val companionSend = ScreenInspector.findCompanionActionButton(
            nodes = imoNodes,
            inputNode = imoNodes[3],
            actionHints = snap.profile!!.sendHints,
            screenWidth = 1080
        )
        assertNotNull(companionSend)

        val byHints = ScreenInspector.findBestByHints(
            imoNodes,
            listOf("iv_send", "btn_send"),
            preferClickable = true
        )
        assertNotNull(byHints)
    }

    @Test
    fun `afk status pill reflects live phases and error retry state`() {
        val watching = AfkAutoChatAgent.AfkState(
            enabled = true,
            phase = AfkAutoChatAgent.AfkPhase.WATCHING,
            preset = AfkAutoChatAgent.AwayReasonPreset.BUSY
        )
        assertTrue(watching.statusPillLabel(isBn = false).startsWith("●"))

        val reading = watching.copy(phase = AfkAutoChatAgent.AfkPhase.READING_HISTORY)
        assertEquals("●Reading", reading.statusPillLabel(isBn = false))
        assertEquals("●পড়ছে", reading.statusPillLabel(isBn = true))

        val waiting = watching.copy(phase = AfkAutoChatAgent.AfkPhase.WAITING_DELAY, countdownSec = 3)
        assertEquals("●3s", waiting.statusPillLabel(isBn = false))

        val thinking = watching.copy(phase = AfkAutoChatAgent.AfkPhase.THINKING_GEMINI)
        assertEquals("●Typing", thinking.statusPillLabel(isBn = false))

        val sending = watching.copy(phase = AfkAutoChatAgent.AfkPhase.SENDING)
        assertEquals("●Sending", sending.statusPillLabel(isBn = false))

        val errored = sending.copy(lastError = "Send missing", lastErrorStep = "Send")
        assertEquals("! AFK·Retry", errored.statusPillLabel(isBn = false))
        assertEquals("! AFK·রিট্রাই", errored.statusPillLabel(isBn = true))
    }

    @Test
    fun `smart converter detects banglish vs bangla direction, builds spelling repair prompt, and converts both ways`() {
        assertEquals(
            GeminiCommandInterpreter.SmartConvertDirection.BANGLISH_TO_BANGLA,
            GeminiCommandInterpreter.detectBanglishOrBanglaDirection("Oi Ajke ami school jabo na ree")
        )
        assertEquals(
            GeminiCommandInterpreter.SmartConvertDirection.BANGLA_TO_BANGLISH,
            GeminiCommandInterpreter.detectBanglishOrBanglaDirection("ওই আজকে আমি স্কুলে যাবো না রে")
        )

        val (bnPrimary, bnFallback) = GeminiCommandInterpreter.buildSmartConvertPayloads(
            "Oi Ajke ami shcool jbo na ree",
            GeminiCommandInterpreter.SmartConvertDirection.BANGLISH_TO_BANGLA
        )
        assertTrue(bnPrimary.contains("Fix Spelling"))
        assertTrue(bnPrimary.contains("NATURAL BANGLA SCRIPT"))
        assertTrue(bnPrimary.contains("thinkingConfig"))
        assertFalse(bnFallback.contains("thinkingConfig"))

        GeminiConfig.clearAllUserKeys(context)
        GeminiConfig.addKey(context, "AIzaSySmartConvertTestKey1234", label = "ConvKey", makeActive = true)
        val convertTransport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                val reply = if (jsonBody.contains("BANGLISH_TO_BANGLA") || jsonBody.contains("NATURAL BANGLA SCRIPT")) {
                    """{"repaired_source":"Oi ajke ami school jabo na re","converted":"ওই আজ ইস্কুল যাবো না রে"}"""
                } else {
                    """{"repaired_source":"ওই আজকে আমি স্কুলে যাবো না রে","converted":"Oi ajke ami school jabo na re"}"""
                }
                val escaped = org.json.JSONObject.quote(reply)
                return GeminiCommandInterpreter.HttpResponse(
                    200,
                    """{"candidates":[{"content":{"parts":[{"text":$escaped}]}}]}"""
                )
            }

            override fun get(url: String) = GeminiCommandInterpreter.HttpResponse(200, "{}")
        }

        val toBangla = GeminiCommandInterpreter.convertBanglishBanglaSmartWithAutoRouteSync(
            ctx = context,
            text = "Oi Ajke ami shcool jbo na ree",
            transport = convertTransport
        )
        assertTrue(toBangla.ok)
        assertEquals(GeminiCommandInterpreter.SmartConvertDirection.BANGLISH_TO_BANGLA, toBangla.direction)
        assertEquals("ওই আজ ইস্কুল যাবো না রে", toBangla.convertedText)
        assertEquals("Oi ajke ami school jabo na re", toBangla.repairedOriginal)

        val toBanglish = GeminiCommandInterpreter.convertBanglishBanglaSmartWithAutoRouteSync(
            ctx = context,
            text = "ওই আজ ইস্কুল যাবো না রে",
            transport = convertTransport
        )
        assertTrue(toBanglish.ok)
        assertEquals(GeminiCommandInterpreter.SmartConvertDirection.BANGLA_TO_BANGLISH, toBanglish.direction)
        assertEquals("Oi ajke ami school jabo na re", toBanglish.convertedText)
    }
}
