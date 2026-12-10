package com.example

import android.content.Context
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.emokeys.app.BluesMindsAdapter
import com.emokeys.app.GeminiCommandInterpreter
import com.emokeys.app.GeminiConfig
import com.emokeys.app.GeminiThemeDesigner
import com.emokeys.app.GeminiVaultDialog
import com.emokeys.app.JarvisScreenContextBuilder
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class BluesMindsProviderTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        GeminiConfig.clearAllUserKeys(context)
        GeminiConfig.setProviderPreference(context, GeminiConfig.ProviderPreference.AUTO_ACTIVE_SLOT)
    }

    @Test
    fun `provider auto-detection separates Gemini and BluesMinds keys across single and bulk add`() {
        val bulk = GeminiConfig.importBulkKeys(
            context,
            """
            AIzaSyDummyGeminiTestKey12345678
            sk-DummyBluesMindsTestKey12345678
            bad
            """.trimIndent()
        )
        assertEquals(2, bulk.addedSlots.size)
        assertEquals(1, bulk.invalidCount)

        val slots = GeminiConfig.getKeySlots(context)
        assertEquals(GeminiConfig.AiProvider.GEMINI, slots[0].provider)
        assertEquals(GeminiConfig.AiProvider.BLUESMINDS, slots[1].provider)

        val summary = GeminiConfig.poolSummary(context)
        assertEquals(1, summary.geminiCount)
        assertEquals(1, summary.bluesMindsCount)
        assertTrue(summary.hasCrossProviderFallback)
    }

    @Test
    fun `provider preference reorders candidates with cross-provider fallback intact`() {
        GeminiConfig.addKey(context, "AIzaSyGeminiPrimaryKey123456789", label = "Gem 1", makeActive = true)
        GeminiConfig.addKey(context, "sk-BluesMindsPrimaryKey123456789", label = "BM 1")

        GeminiConfig.setProviderPreference(context, GeminiConfig.ProviderPreference.PREFER_BLUESMINDS)
        val bmFirst = GeminiConfig.orderedCandidateSlots(context)
        assertEquals(2, bmFirst.size)
        assertEquals(GeminiConfig.AiProvider.BLUESMINDS, bmFirst[0].provider)
        assertEquals(GeminiConfig.AiProvider.GEMINI, bmFirst[1].provider)

        GeminiConfig.setProviderPreference(context, GeminiConfig.ProviderPreference.PREFER_GEMINI)
        val gemFirst = GeminiConfig.orderedCandidateSlots(context)
        assertEquals(2, gemFirst.size)
        assertEquals(GeminiConfig.AiProvider.GEMINI, gemFirst[0].provider)
        assertEquals(GeminiConfig.AiProvider.BLUESMINDS, gemFirst[1].provider)
    }

    @Test
    fun `BluesMindsAdapter translates multimodal Gemini payload into OpenAI messages with image_url`() {
        val geminiPayload = JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", "Design a neon theme")))
            })
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().apply {
                        put(JSONObject().put("text", "Match this photo"))
                        put(JSONObject().put("inlineData", JSONObject().apply {
                            put("mimeType", "image/jpeg")
                            put("data", "AQIDBA==")
                        }))
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("temperature", 0.4)
                put("maxOutputTokens", 900)
            })
        }.toString()

        val translated = JSONObject(
            BluesMindsAdapter.translateGeminiPayloadToOpenAi(
                geminiJson = geminiPayload,
                model = "z-ai/glm4.7",
                stream = false,
                includeResponseFormat = true
            )
        )
        assertEquals("z-ai/glm4.7", translated.getString("model"))
        assertEquals(900, translated.getInt("max_tokens"))
        assertEquals("json_object", translated.getJSONObject("response_format").getString("type"))

        val messages = translated.getJSONArray("messages")
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertTrue(messages.getJSONObject(0).getString("content").contains("JSON", ignoreCase = true))

        val userContent = messages.getJSONObject(1).getJSONArray("content")
        assertEquals("text", userContent.getJSONObject(0).getString("type"))
        assertEquals("image_url", userContent.getJSONObject(1).getString("type"))
        assertEquals(
            "data:image/jpeg;base64,AQIDBA==",
            userContent.getJSONObject(1).getJSONObject("image_url").getString("url")
        )
    }

    @Test
    fun `fetchBluesMindsModelsSync fetches live models with Bearer header and saves manual model`() {
        val fakeKey = "sk-TestBluesMindsLiveModels001"
        var sawAuthHeader = ""
        val transport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String) =
                GeminiCommandInterpreter.HttpResponse(404, "")

            override fun get(url: String) =
                GeminiCommandInterpreter.HttpResponse(404, "")

            override fun getWithHeaders(url: String, headers: Map<String, String>): GeminiCommandInterpreter.HttpResponse {
                sawAuthHeader = headers["Authorization"].orEmpty()
                return GeminiCommandInterpreter.HttpResponse(
                    200,
                    """{"data":[{"id":"qwen/qwen3-next-80b-a3b-instruct"},{"id":"z-ai/glm4.7"},{"id":"text-embedding-3-small"},{"id":"moonshotai/kimi-k2.6"}]}"""
                )
            }
        }

        val fetchRes = GeminiCommandInterpreter.fetchBluesMindsModelsSync(context, fakeKey, transport)
        assertTrue(fetchRes.ok)
        assertEquals("Bearer $fakeKey", sawAuthHeader)
        assertEquals(3, fetchRes.models.size)
        assertEquals("z-ai/glm4.7", fetchRes.models.first())
        assertFalse(fetchRes.models.contains("text-embedding-3-small"))

        assertEquals(fetchRes.models, GeminiConfig.getFetchedBluesMindsModels(context))
        assertTrue(GeminiConfig.setSelectedBluesMindsModel(context, "moonshotai/kimi-k2.6"))
        assertEquals("moonshotai/kimi-k2.6", GeminiConfig.getSelectedBluesMindsModel(context))
    }

    @Test
    fun `cross-provider auto-fallback routes BluesMinds quota failure to Gemini and back across all AI tools`() {
        val bmKey = "sk-TestBluesMindsQuotaKey001"
        val gemKey = "AIzaSyTestGeminiFallbackKey001"
        GeminiConfig.addKey(context, bmKey, label = "BM Primary", makeActive = true)
        GeminiConfig.addKey(context, gemKey, label = "Gem Backup")
        GeminiConfig.setProviderPreference(context, GeminiConfig.ProviderPreference.PREFER_BLUESMINDS)
        GeminiConfig.setSelectedBluesMindsModel(context, "z-ai/glm4.7")

        val transport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                return GeminiCommandInterpreter.HttpResponse(
                    200,
                    """{"candidates":[{"content":{"parts":[{"text":"Gemini fallback reply OK"}]}}]}"""
                )
            }

            override fun postJsonWithHeaders(
                url: String,
                jsonBody: String,
                headers: Map<String, String>
            ): GeminiCommandInterpreter.HttpResponse {
                val auth = headers["Authorization"].orEmpty()
                assertEquals("Bearer $bmKey", auth)
                assertTrue(url.contains("api.bluesminds.com/v1/chat/completions"))
                return GeminiCommandInterpreter.HttpResponse(
                    429,
                    "",
                    """{"error":{"message":"Rate limit exceeded on BluesMinds","type":"rate_limit_exceeded"}}"""
                )
            }

            override fun get(url: String) = GeminiCommandInterpreter.HttpResponse(200, "{}")
        }

        val chatRes = GeminiCommandInterpreter.chatWithAutoRouteSync(
            ctx = context,
            history = emptyList(),
            userMessage = "Hello",
            transport = transport
        )
        assertTrue(chatRes.ok)
        assertEquals("Gemini fallback reply OK", chatRes.replyText)
        assertEquals("BM Primary", chatRes.rotatedFromLabel)
        assertEquals("Gem Backup", chatRes.keyLabelUsed)
        assertEquals(GeminiConfig.AiProvider.GEMINI, chatRes.providerUsed)
    }

    @Test
    fun `BluesMinds serves Chat, Theme Studio, Writing Tools, and JSON mode fallback cleanly`() {
        val bmKey = "sk-TestBluesMindsFullSuite001"
        GeminiConfig.addKey(context, bmKey, label = "BM Suite", makeActive = true)
        GeminiConfig.setSelectedBluesMindsModel(context, "moonshotai/kimi-k2.6")

        var rejectedJsonFormatOnce = false
        val transport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String) =
                GeminiCommandInterpreter.HttpResponse(500, "")

            override fun get(url: String) =
                GeminiCommandInterpreter.HttpResponse(200, "{}")

            override fun postJsonWithHeaders(
                url: String,
                jsonBody: String,
                headers: Map<String, String>
            ): GeminiCommandInterpreter.HttpResponse {
                val req = JSONObject(jsonBody)
                assertEquals("moonshotai/kimi-k2.6", req.getString("model"))
                assertEquals("Bearer $bmKey", headers["Authorization"])

                if (req.has("response_format") && !rejectedJsonFormatOnce) {
                    rejectedJsonFormatOnce = true
                    return GeminiCommandInterpreter.HttpResponse(
                        400,
                        "",
                        """{"error":{"message":"response_format json_object not supported"}}"""
                    )
                }

                val contentPayload = when {
                    jsonBody.contains("spell-fixer") ->
                        """{"corrections":{"hllo":"hello"}}"""
                    jsonBody.contains("shouldUpdateTheme") || jsonBody.contains("Design a") || jsonBody.contains("theme") ->
                        """{"reply":"Built a sleek ocean neon keyboard!","shouldUpdateTheme":true,"theme":{"name":"Ocean Pulse","emoji":"🌊","style":"NEON","bg":{"topHex":"#06101F","bottomHex":"#0D253F"},"key":{"fillHex":"#123254","fnFillHex":"#18426D","textHex":"#EAF7FF"},"accent":{"hex":"#00E5FF","borderHex":"#38F0FF"}}}"""
                    else ->
                        "BluesMinds live chat answer!"
                }

                val resp = JSONObject().apply {
                    put("choices", JSONArray().put(JSONObject().apply {
                        put("message", JSONObject().apply {
                            put("role", "assistant")
                            put("content", contentPayload)
                        })
                    }))
                }.toString()
                return GeminiCommandInterpreter.HttpResponse(200, resp)
            }
        }

        // 1) Chat
        val chat = GeminiCommandInterpreter.chatWithAutoRouteSync(context, emptyList(), "Hi BM", transport)
        assertTrue(chat.ok)
        assertEquals(GeminiConfig.AiProvider.BLUESMINDS, chat.providerUsed)
        assertEquals("moonshotai/kimi-k2.6", chat.modelUsed)
        assertEquals("BluesMinds live chat answer!", chat.replyText)

        // 2) Writing Tools (also verifies 400 response_format retry)
        val batch = GeminiCommandInterpreter.batchFixTyposWithAutoRouteSync(context, listOf("hllo"), transport)
        assertTrue(batch.ok)
        assertTrue(rejectedJsonFormatOnce)
        assertEquals("hello", batch.corrections["hllo"])

        // 3) Theme Studio
        val baseTheme = GeminiThemeDesigner.starterMoods().first().preview
        val themeOutcome = GeminiThemeDesigner.chatStepSync(
            ctx = context,
            userMessage = "Make an ocean neon theme",
            history = emptyList(),
            currentDraft = baseTheme,
            memoryNotes = emptyList(),
            includeLayout = false,
            pairedEmoForm = null,
            attachedMedia = null,
            transport = transport
        )
        assertTrue(themeOutcome.ok)
        assertTrue(themeOutcome.shouldUpdateTheme)
        assertEquals("Ocean Pulse", themeOutcome.updatedTheme?.name)
        assertEquals("moonshotai/kimi-k2.6", themeOutcome.modelUsed)

        // 4) Jarvis Streaming mode
        val streamingTransport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String) =
                GeminiCommandInterpreter.HttpResponse(500, "")

            override fun get(url: String) =
                GeminiCommandInterpreter.HttpResponse(200, "{}")

            override fun postStreamWithHeaders(
                streamUrl: String,
                fallbackUrl: String,
                jsonBody: String,
                headers: Map<String, String>,
                parserMode: GeminiCommandInterpreter.StreamParserMode,
                isCancelled: () -> Boolean,
                onAccumulatedText: (String) -> Unit
            ): GeminiCommandInterpreter.HttpResponse {
                assertEquals(GeminiCommandInterpreter.StreamParserMode.OPENAI_SSE, parserMode)
                val full = """{"kind":"reply","spoken_reply":"Boss, BluesMinds streaming is ready!","keep_listening":true}"""
                onAccumulatedText(full)
                val synthetic = JSONObject().apply {
                    put("choices", JSONArray().put(JSONObject().apply {
                        put("message", JSONObject().apply {
                            put("role", "assistant")
                            put("content", full)
                        })
                    }))
                }.toString()
                return GeminiCommandInterpreter.HttpResponse(200, synthetic)
            }
        }
        val jarvisOutcome = GeminiCommandInterpreter.interpretJarvisTurnWithAutoRouteSync(
            ctx = context,
            spokenText = "Status check",
            screenContext = JarvisScreenContextBuilder.ScreenSnapshot(
                packageName = "com.example",
                appLabel = "EMO",
                visibleItems = emptyList()
            ),
            history = emptyList(),
            transport = streamingTransport,
            useStreaming = true
        )
        assertTrue(jarvisOutcome is GeminiCommandInterpreter.JarvisTurnOutcome.Reply)
        assertEquals(
            "Boss, BluesMinds streaming is ready!",
            (jarvisOutcome as GeminiCommandInterpreter.JarvisTurnOutcome.Reply).spokenReply
        )
    }

    @Test
    fun `vault dialog supports BluesMinds provider selection, key entry, and manual model save`() {
        val activity = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        var changeCount = 0
        val dialog = GeminiVaultDialog.show(activity) { changeCount++ }
        val root = dialog.window!!.decorView

        val keyInput = root.findViewWithTag<EditText>("vault_key_input")
        val addKeyBtn = root.findViewWithTag<View>("vault_add_key_btn")
        val prefBmBtn = root.findViewWithTag<View>("vault_pref_bluesminds_btn")
        val manualInput = root.findViewWithTag<EditText>("vault_bm_manual_model_input")
        val manualSaveBtn = root.findViewWithTag<View>("vault_bm_manual_model_save_btn")
        val fetchBtn = root.findViewWithTag<View>("vault_fetch_bm_models_btn")
        val activeBadge = root.findViewWithTag<TextView>("vault_bm_active_model_badge")

        assertTrue(fetchBtn.isClickable)
        keyInput.setText("sk-TestUiVaultBluesMinds001")
        addKeyBtn.performClick()

        val slots = GeminiConfig.getKeySlots(activity)
        assertEquals(1, slots.size)
        assertEquals(GeminiConfig.AiProvider.BLUESMINDS, slots.first().provider)

        prefBmBtn.performClick()
        assertEquals(GeminiConfig.ProviderPreference.PREFER_BLUESMINDS, GeminiConfig.getProviderPreference(activity))

        manualInput.setText("deepseek/deepseek-v3.2")
        manualSaveBtn.performClick()
        assertEquals("deepseek/deepseek-v3.2", GeminiConfig.getSelectedBluesMindsModel(activity))
        assertEquals("deepseek/deepseek-v3.2", activeBadge.text.toString())
        assertTrue(changeCount >= 3)
        dialog.dismiss()
    }
}
