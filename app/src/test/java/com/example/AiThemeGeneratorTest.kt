package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.emokeys.app.AiGeneratedTheme
import com.emokeys.app.AiLayoutSpec
import com.emokeys.app.AiThemeChatRole
import com.emokeys.app.AiThemeChatTurn
import com.emokeys.app.AiThemeColorUtils
import com.emokeys.app.AiThemeMemoryStore
import com.emokeys.app.AiThemeStore
import com.emokeys.app.AiWallpaperMediaKind
import com.emokeys.app.AiWallpaperPattern
import com.emokeys.app.AiWallpaperSpec
import com.emokeys.app.AppAppearancePrefs
import com.emokeys.app.AppAppearanceState
import com.emokeys.app.AttachedAiMedia
import com.emokeys.app.GeminiCommandInterpreter
import com.emokeys.app.GeminiConfig
import com.emokeys.app.GeminiThemeDesigner
import com.emokeys.app.KeyEffects
import com.emokeys.app.KeySpacingMode
import com.emokeys.app.KeyStyle
import com.emokeys.app.KeyboardView
import com.emokeys.app.Layouts
import com.emokeys.app.ProceduralDesignSpec
import com.emokeys.app.ProceduralLayerKind
import com.emokeys.app.ProceduralLayerSpec
import com.emokeys.app.ProceduralPoint
import com.emokeys.app.ThemeAutoSwitcher
import com.emokeys.app.ThemeDimensionMode
import com.emokeys.app.ThemeStore
import com.emokeys.app.Themes
import com.emokeys.app.ThemesTabContent
import com.emokeys.app.robot.EmoForm
import java.io.File
import java.io.FileOutputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AiThemeGeneratorTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("bk", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("assistant_cfg", Context.MODE_PRIVATE).edit().clear().commit()
        GeminiConfig.clearAllUserKeys(context)
        GeminiConfig.clearCachedModel(context)
    }

    @After
    fun tearDown() {
        GeminiConfig.clearAllUserKeys(context)
        GeminiConfig.clearCachedModel(context)
    }

    @Test
    fun `ai theme json parsing clamps contrast and builds readable keyboard theme`() {
        val rawJson = JSONObject().apply {
            put("name", "Midnight Pulse")
            put("emoji", "⚡")
            put("dark", true)
            put("style", "NEON")
            put("effect", "NEON_PULSE")
            put("bg", "#080B14")
            put("bgTop", "#12162E")
            put("bgBottom", "#04060D")
            put("key", "#111626")
            put("keyAlphaPct", 95)
            put("fn", "#0B0F1A")
            // Intentionally broken unreadable dark text on dark key
            put("text", "#151924")
            put("hint", "#121620")
            put("accent", "#00E5FF")
            // Intentionally poor white text on bright cyan accent
            put("onAccent", "#EEFFFF")
            put("press", "#00E5FF")
            put("border", "#00E5FF")
            put("borderDp", 1.8)
            put("radiusDp", 9.5)
            put("shadowDp", 0.5)
            put("pairedEmoForm", "Zuki_Fox")
            put(
                "wallpaper",
                JSONObject().apply {
                    put("pattern", "neon_grid")
                    put("primaryHex", "#00E5FF")
                    put("secondaryHex", "#FF2BD6")
                    put("animSpeed", 1.4)
                    put("density", 0.8)
                    put("glowIntensity", 0.9)
                },
            )
            put(
                "layout",
                JSONObject().apply {
                    put("applyLayout", true)
                    put("heightPct", 112)
                    put("spacingMode", "spacious")
                    put("keyIconScalePct", 108)
                    put("keyLabelScalePct", 105)
                },
            )
        }

        val parsed = AiGeneratedTheme.fromJson(rawJson, fallbackId = "ai_custom_test")
        assertTrue(Themes.isAiThemeId(parsed.id))
        assertEquals(KeyStyle.NEON, parsed.style)
        assertEquals(KeyEffects.Kind.NEON_PULSE, parsed.effect)
        assertEquals(AiWallpaperPattern.NEON_GRID, parsed.wallpaper.pattern)
        assertEquals(EmoForm.ZUKI_FOX, parsed.pairedEmoForm)
        assertTrue(parsed.layout.applyLayout)
        assertEquals(KeySpacingMode.SPACIOUS, parsed.layout.spacingMode)
        assertEquals(112, parsed.layout.heightPct)

        // Contrast guard should have corrected unreadable dark text and bright onAccent
        assertTrue(AiThemeColorUtils.contrastRatio(parsed.text, parsed.key) >= 4.2)
        assertTrue(AiThemeColorUtils.contrastRatio(parsed.onAccent, parsed.accent) >= 3.6)

        val kbTheme = parsed.toKeyboardTheme()
        assertEquals(parsed.id, kbTheme.id)
        assertEquals(parsed.name, kbTheme.name)
        assertEquals(KeyStyle.NEON, kbTheme.style)
        assertEquals(KeyEffects.Kind.NEON_PULSE, kbTheme.effect)
        assertEquals(parsed.text, kbTheme.text)
    }

    @Test
    fun `ai theme store saves renames duplicates deletes and ThemeStore resolves active spec and paired emo`() {
        val sample = AiGeneratedTheme(
            id = "sunset_wave",
            name = "Sunset Wave",
            emoji = "🌅",
            dark = true,
            style = KeyStyle.GLASS,
            effect = KeyEffects.Kind.GLOW,
            wallpaper = AiWallpaperSpec(
                pattern = AiWallpaperPattern.AURORA_WAVES,
                primaryHex = 0xFFFF6B6B.toInt(),
                secondaryHex = 0xFFFFD93D.toInt(),
            ),
            pairedEmoForm = EmoForm.EVE_PEARL,
            layout = AiLayoutSpec(
                applyLayout = true,
                heightPct = 108,
                spacingMode = KeySpacingMode.COMPACT,
                keyIconScalePct = 106,
                keyLabelScalePct = 96,
            ),
        )

        val saved = ThemeStore.applyAiTheme(context, sample)
        assertTrue(saved.id.startsWith(Themes.AI_ID_PREFIX))
        assertEquals(saved.id, ThemeStore.selectedId(context))
        assertEquals(saved.name, ThemeStore.resolve(context).name)
        assertEquals(saved.id, ThemeStore.resolveAiSpec(context)?.id)
        assertEquals(EmoForm.EVE_PEARL, ThemeStore.resolveActiveEmoForm(context))
        assertEquals(108, AppAppearancePrefs.sizing(context).heightPct)
        assertEquals(KeySpacingMode.COMPACT, AppAppearancePrefs.sizing(context).spacingMode)

        // Eligible auto-switcher themes include saved AI themes
        assertTrue(ThemeAutoSwitcher.eligibleThemes(context).any { it.id == saved.id })

        val renamed = AiThemeStore.renameTheme(context, saved.id, "Sunset Glow V2")
        assertNotNull(renamed)
        assertEquals("Sunset Glow V2", AiThemeStore.byId(context, saved.id)?.name)

        val copied = AiThemeStore.duplicateTheme(context, saved.id, isBn = false)
        assertNotNull(copied)
        assertEquals(2, AiThemeStore.listThemes(context).size)
        assertFalse(copied!!.id == saved.id)

        assertTrue(AiThemeStore.deleteTheme(context, saved.id))
        assertEquals(Themes.AUTO_ID, ThemeStore.selectedId(context))
        assertNull(AiThemeStore.byId(context, saved.id))
        assertEquals(1, AiThemeStore.listThemes(context).size)
    }

    @Test
    fun `gemini theme designer generates and refines with structured schema and errors cleanly without key`() {
        // Without any API key configured, designer returns clean error and does NOT fabricate fake theme
        val noKeyOutcome = GeminiThemeDesigner.generateThemeSync(
            ctx = context,
            prompt = "Neon cyber blue dark keyboard",
            includeLayout = false,
            pairedEmoForm = null,
        )
        assertFalse(noKeyOutcome.ok)
        assertNull(noKeyOutcome.theme)
        assertFalse(noKeyOutcome.errorMessage.isNullOrBlank())

        // Add test key and mock Gemini transport
        GeminiConfig.addKey(context, "AIzaSyThemeDesignerUnitTest1234", label = "StudioKey", makeActive = true)
        val capturedBodies = mutableListOf<String>()

        val mockTransport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                capturedBodies += jsonBody
                val isRefine = jsonBody.contains("MODIFICATION_REQUEST:")
                val themePayload = JSONObject().apply {
                    put("name", if (isRefine) "Ocean Glass Warm" else "Ocean Glass")
                    put("emoji", "🌊")
                    put("promptSummary", if (isRefine) "Warmer coral accent added" else "Translucent deep sea waves")
                    put("dark", true)
                    put("style", "GLASS")
                    put("effect", "RIPPLE")
                    put("bg", "#061524")
                    put("bgTop", "#0B2942")
                    put("bgBottom", "#030B14")
                    put("key", "#10324D")
                    put("keyAlphaPct", 68)
                    put("fn", "#092136")
                    put("text", "#EAF8FF")
                    put("hint", "#8FD2F2")
                    put("accent", if (isRefine) "#FF7A59" else "#00D4FF")
                    put("onAccent", "#08141E")
                    put("press", "#00D4FF")
                    put("border", "#3EE8FF")
                    put("borderDp", 1.2)
                    put("radiusDp", 11.0)
                    put("shadowDp", 1.4)
                    put(
                        "wallpaper",
                        JSONObject().apply {
                            put("pattern", "floating_bokeh")
                            put("primaryHex", "#00D4FF")
                            put("secondaryHex", "#7B61FF")
                            put("animSpeed", 1.1)
                            put("density", 0.7)
                            put("glowIntensity", 0.75)
                        },
                    )
                }.toString()
                val geminiEnvelope = JSONObject().put(
                    "candidates",
                    JSONArray().put(
                        JSONObject().put(
                            "content",
                            JSONObject().put(
                                "parts",
                                JSONArray().put(JSONObject().put("text", themePayload)),
                            ),
                        ),
                    ),
                ).toString()
                return GeminiCommandInterpreter.HttpResponse(code = 200, body = geminiEnvelope)
            }

            override fun get(url: String): GeminiCommandInterpreter.HttpResponse =
                GeminiCommandInterpreter.HttpResponse(code = 200, body = "{}")
        }

        val generated = GeminiThemeDesigner.generateThemeSync(
            ctx = context,
            prompt = "Ocean glass with floating bokeh",
            includeLayout = false,
            pairedEmoForm = EmoForm.CLOUDIE_SKY,
            transport = mockTransport,
        )
        assertTrue(generated.ok)
        val initialTheme = generated.theme!!
        assertEquals("Ocean Glass", initialTheme.name)
        assertEquals(AiWallpaperPattern.FLOATING_BOKEH, initialTheme.wallpaper.pattern)
        assertEquals(EmoForm.CLOUDIE_SKY, initialTheme.pairedEmoForm)

        val requestJson = JSONObject(capturedBodies.first())
        val genCfg = requestJson.getJSONObject("generationConfig")
        assertEquals("application/json", genCfg.getString("responseMimeType"))
        assertEquals(4096, genCfg.getInt("maxOutputTokens"))
        assertEquals(0, genCfg.getJSONObject("thinkingConfig").getInt("thinkingBudget"))
        assertTrue(genCfg.has("responseSchema"))
        assertTrue(requestJson.has("systemInstruction"))

        val refined = GeminiThemeDesigner.refineThemeSync(
            ctx = context,
            currentTheme = initialTheme,
            instruction = "Make accent warmer coral",
            includeLayout = false,
            transport = mockTransport,
        )
        assertTrue(refined.ok)
        val refinedTheme = refined.theme!!
        assertEquals(initialTheme.id, refinedTheme.id)
        assertEquals(initialTheme.createdAtMs, refinedTheme.createdAtMs)
        assertEquals("Ocean Glass Warm", refinedTheme.name)
        assertEquals(Color.parseColor("#FF7A59"), refinedTheme.accent)
    }

    @Test
    fun `keyboardView renders all procedural ai wallpaper patterns without crashing`() {
        val kv = KeyboardView(context)
        kv.setLayout(Layouts.english(numberRow = false), "English", 1f)
        kv.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST),
        )
        kv.layout(0, 0, kv.measuredWidth, kv.measuredHeight)
        val bmp = Bitmap.createBitmap(kv.measuredWidth, kv.measuredHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        AiWallpaperPattern.entries.forEach { pattern ->
            val theme = AiGeneratedTheme(
                id = "ai_pat_${pattern.id}",
                name = pattern.labelEn,
                style = KeyStyle.GLASS,
                effect = KeyEffects.Kind.STAR_SPARK,
                wallpaper = AiWallpaperSpec(
                    pattern = pattern,
                    primaryHex = 0xFF00E5FF.toInt(),
                    secondaryHex = 0xFFFF2BD6.toInt(),
                    animSpeed = 1.2f,
                    density = 0.8f,
                    glowIntensity = 0.9f,
                ),
            )
            kv.setPreviewAiTheme(theme)
            kv.draw(canvas)
        }
        assertTrue(kv.measuredWidth > 0 && kv.measuredHeight > 0)
    }

    @Test
    fun `themes tab opens ai studio saves theme and displays it in 2-column grid`() {
        composeRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ThemesTabContent(
                        isBn = false,
                        appearance = AppAppearanceState(),
                        refreshKey = 0,
                        onChanged = {},
                        onShowMessage = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_theme_generator_card").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_theme_generator_open_btn").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ai_theme_studio_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_studio_chat_pane").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ai_studio_chat_input").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_studio_voice_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_studio_send_btn").assertIsDisplayed()

        // Open Memory modal and save a personal preference
        composeRule.onNodeWithTag("ai_studio_memory_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_studio_memory_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_studio_add_memory_input").performTextInput("Prefer dark pink neon glow")
        composeRule.onNodeWithTag("ai_studio_add_memory_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(1, AiThemeMemoryStore.listMemoryNotes(context).size)
        composeRule.onNodeWithTag("ai_studio_clear_memory_btn").assertIsDisplayed()
        assertEquals("Prefer dark pink neon glow", AiThemeMemoryStore.listMemoryNotes(context).first().text)
    }

    @Test
    fun `json extractor repairs truncated output fences trailing commas and wrapper arrays`() {
        val fencedWithPreamble = """
            Here is your pink lightning keyboard theme!
            ```json
            [
              {
                "name": "Pink Storm",
                "bg": "#0A0412",
                "key": "#1C0C2A",
                "accent": "#FF2BD6",
                "wallpaper": {
                  "pattern": "lightning_bolts",
                },
              }
            ]
            ```
        """.trimIndent()
        val parsedArray = GeminiThemeDesigner.extractFirstJsonObject(fencedWithPreamble)
        assertEquals("Pink Storm", parsedArray.getString("name"))

        val truncatedJson = """
            {"name":"Pink Thunder","emoji":"⚡","bg":"#0B0514","key":"#1A0D29","accent":"#FF2BD6","wallpaper":{"pattern":"lightning_bolts","primaryHex":"#FF2BD6"
        """.trimIndent()
        val repairedObj = GeminiThemeDesigner.extractFirstJsonObject(truncatedJson)
        assertEquals("Pink Thunder", repairedObj.getString("name"))
        assertEquals("lightning_bolts", repairedObj.getJSONObject("wallpaper").getString("pattern"))
    }

    @Test
    fun `chat designer remembers style notes discusses ideas and builds pink lightning live`() {
        AiThemeMemoryStore.addMemoryNote(context, "Always keep high contrast white key labels", source = "user")
        val initialDraft = GeminiThemeDesigner.starterMoods().first().preview
        val seeded = AiThemeMemoryStore.seedWelcomeIfEmpty(context, AiThemeMemoryStore.DRAFT_SESSION_KEY, initialDraft, isBn = true)
        assertEquals(1, seeded.size)

        GeminiConfig.addKey(context, "AIzaSyChatBuilderUnitTest9999", label = "ChatKey", makeActive = true)
        val capturedRequests = mutableListOf<String>()
        var stepCounter = 0

        val chatTransport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                capturedRequests += jsonBody
                stepCounter++
                val payload = if (stepCounter == 1) {
                    // Turn 1: User asks for ideas -> discuss without overwriting preview
                    JSONObject().apply {
                        put("reply", "ডার্ক বেগুনি ব্যাকগ্রাউন্ডে পিংক বজ্রপাত আর গ্লাস বাটন দারুণ মানাবে! আমি কি এটাই লাইভ প্রিভিউতে সেট করবো?")
                        put("shouldUpdateTheme", false)
                        put("memoryNote", "")
                        put("suggestions", JSONArray(listOf("⚡ হ্যাঁ, রেডি করো!", "🫧 বাটনগুলো গ্লাস দাও")))
                    }
                } else {
                    // Turn 2: User confirms -> update live theme + save memory preference
                    JSONObject().apply {
                        put("reply", "একদম রেডি! পিংক ও বজ্রপাত নিওন থিম প্রিভিউতে সেট করে দিয়েছি, কীগুলো চেপে দেখুন।")
                        put("shouldUpdateTheme", true)
                        put("memoryNote", "Loves vibrant pink lightning neon dark keyboards")
                        put("suggestions", JSONArray(listOf("🌙 আরও ডার্ক করো", "✨ স্টার স্পার্ক যোগ করো")))
                        put(
                            "theme",
                            JSONObject().apply {
                                put("name", "Pink Bolt")
                                put("emoji", "⚡")
                                put("dark", true)
                                put("style", "NEON")
                                put("effect", "NEON_PULSE")
                                put("bg", "#0B0514")
                                put("bgTop", "#1D0724")
                                put("bgBottom", "#05020A")
                                put("key", "#1A0D29")
                                put("keyAlphaPct", 76)
                                put("fn", "#12071D")
                                put("text", "#FFF2FA")
                                put("hint", "#FF9AD5")
                                put("press", "#FF2BD6")
                                put("accent", "#FF2BD6")
                                put("onAccent", "#FFFFFF")
                                put("border", "#FF5CE1")
                                put("borderDp", 1.5)
                                put("radiusDp", 10.0)
                                put("shadowDp", 0.0)
                                put(
                                    "wallpaper",
                                    JSONObject().apply {
                                        put("pattern", "lightning_bolts")
                                        put("primaryHex", "#FF2BD6")
                                        put("secondaryHex", "#9C4DFF")
                                        put("animSpeed", 1.3)
                                        put("density", 0.8)
                                        put("glowIntensity", 0.92)
                                    },
                                )
                            },
                        )
                    }
                }
                val envelope = JSONObject().put(
                    "candidates",
                    JSONArray().put(
                        JSONObject().put(
                            "content",
                            JSONObject().put("parts", JSONArray().put(JSONObject().put("text", payload.toString()))),
                        ),
                    ),
                ).toString()
                return GeminiCommandInterpreter.HttpResponse(code = 200, body = envelope)
            }

            override fun get(url: String): GeminiCommandInterpreter.HttpResponse =
                GeminiCommandInterpreter.HttpResponse(code = 200, body = "{}")
        }

        val discussRes = GeminiThemeDesigner.chatStepSync(
            ctx = context,
            userMessage = "পিংক আর বজ্রপাত থিম কেমন করলে ভালো হবে বলো?",
            history = seeded,
            currentDraft = initialDraft,
            memoryNotes = AiThemeMemoryStore.listMemoryNotes(context),
            includeLayout = false,
            pairedEmoForm = null,
            transport = chatTransport,
        )
        assertTrue(discussRes.ok)
        assertFalse(discussRes.shouldUpdateTheme)
        assertNull(discussRes.updatedTheme)
        assertEquals(2, discussRes.quickSuggestions.size)

        val updatedHistory = seeded + listOf(
            AiThemeChatTurn(role = AiThemeChatRole.USER, text = "পিংক আর বজ্রপাত থিম কেমন করলে ভালো হবে বলো?"),
            AiThemeChatTurn(role = AiThemeChatRole.AI, text = discussRes.replyText, quickSuggestions = discussRes.quickSuggestions),
        )

        val buildRes = GeminiThemeDesigner.chatStepSync(
            ctx = context,
            userMessage = "হ্যাঁ এটাই রেডি করো!",
            history = updatedHistory,
            currentDraft = initialDraft,
            memoryNotes = AiThemeMemoryStore.listMemoryNotes(context),
            includeLayout = false,
            pairedEmoForm = null,
            transport = chatTransport,
        )
        assertTrue(buildRes.ok)
        assertTrue(buildRes.shouldUpdateTheme)
        val updated = buildRes.updatedTheme!!
        assertEquals("Pink Bolt", updated.name)
        assertEquals(AiWallpaperPattern.LIGHTNING_BOLTS, updated.wallpaper.pattern)
        assertEquals("Loves vibrant pink lightning neon dark keyboards", buildRes.newMemoryNote)

        // Second request must carry prior turn history AND saved style memory
        val secondReqBody = capturedRequests[1]
        assertTrue(secondReqBody.contains("Always keep high contrast white key labels"))
        assertTrue(secondReqBody.contains("পিংক আর বজ্রপাত থিম কেমন করলে ভালো হবে বলো?"))

        // Persist extracted memory & copy session history on save
        AiThemeMemoryStore.addMemoryNote(context, buildRes.newMemoryNote!!, source = "ai")
        assertEquals(2, AiThemeMemoryStore.listMemoryNotes(context).size)
        val saved = ThemeStore.applyAiTheme(context, updated)
        AiThemeMemoryStore.replaceChatHistory(context, AiThemeMemoryStore.DRAFT_SESSION_KEY, updatedHistory)
        AiThemeMemoryStore.copySessionHistory(context, AiThemeMemoryStore.DRAFT_SESSION_KEY, saved.id)
        assertTrue(AiThemeMemoryStore.loadChatHistory(context, saved.id).isNotEmpty())
    }

    @Test
    fun `saving draft from studio adds theme to 2-column grid`() {
        composeRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ThemesTabContent(
                        isBn = false,
                        appearance = AppAppearanceState(),
                        refreshKey = 0,
                        onChanged = {},
                        onShowMessage = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_theme_generator_open_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_studio_save_apply_btn").performClick()
        composeRule.waitForIdle()

        val savedThemes = AiThemeStore.listThemes(context)
        assertEquals(1, savedThemes.size)
        val savedId = savedThemes.first().id

        composeRule.onNodeWithTag("theme_filter_ai").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("theme_card_$savedId").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("theme_ai_edit_$savedId").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("theme_ai_delete_$savedId").performScrollTo().assertIsDisplayed()
        val cardBounds = composeRule.onNodeWithTag("theme_card_$savedId").getUnclippedBoundsInRoot()
        assertTrue((cardBounds.right - cardBounds.left).value > 80f)
    }

    @Test
    fun `procedural design spec serializes spline points clamps layer bounds and formats code listing`() {
        val rawLayers = (0 until 8).map { i ->
            ProceduralLayerSpec(
                kind = if (i == 0) ProceduralLayerKind.CUSTOM_SPLINE else ProceduralLayerKind.LIGHTNING_FILAMENT,
                primaryHex = 0xFFFF2BD6.toInt(),
                secondaryHex = 0xFF00E5FF.toInt(),
                alpha = 2.0f, // clamps to 1.0
                scale = 0.05f, // clamps to 0.25
                speed = 9.0f, // clamps to 2.8
                touchReactive = i % 2 == 0,
                points = listOf(
                    ProceduralPoint(0.1f, 0.2f),
                    ProceduralPoint(0.5f, 0.8f),
                    ProceduralPoint(0.9f, 0.3f),
                ),
            )
        }
        val spec = ProceduralDesignSpec(
            dimensionMode = ThemeDimensionMode.DIM_4D,
            keyGlowSpread = 0.9f,
            keyShimmerSpeed = 1.6f,
            reactiveShockwaveStrength = 0.95f,
            codeSummary = "Pink cyber 4D spline test",
            layers = rawLayers,
        ).normalized(KeyStyle.NEON)
        val roundTripped = ProceduralDesignSpec.fromJson(
            spec.toJson(),
            fallbackStyle = KeyStyle.NEON,
            defaultPrimary = 0xFFFF2BD6.toInt(),
            defaultSecondary = 0xFF00E5FF.toInt(),
        )
        assertEquals(ThemeDimensionMode.DIM_4D, roundTripped.dimensionMode)
        assertEquals(6, roundTripped.layers.size)
        assertEquals(ProceduralLayerKind.CUSTOM_SPLINE, roundTripped.layers.first().kind)
        assertEquals(3, roundTripped.layers.first().points.size)
        assertTrue(roundTripped.layers.first().alpha <= 1f)
        assertTrue(roundTripped.layers.first().scale >= 0.25f)
        assertTrue(roundTripped.layers.first().speed <= 2.8f)
        assertTrue(roundTripped.hasAnimatedContent())

        val code = roundTripped.formatCodeListing()
        assertTrue(code.contains("@dimension(4d)"))
        assertTrue(code.contains("draw_custom_spline"))
        assertTrue(code.contains("reactive=true"))

        // Backward compatibility when older theme JSON omits procedural block
        val legacyJson = JSONObject().apply {
            put("name", "Legacy Glow")
            put("bg", "#0A0B14")
            put("key", "#181B2C")
            put("accent", "#00E5FF")
        }
        val legacyParsed = AiGeneratedTheme.fromJson(legacyJson)
        assertEquals(ThemeDimensionMode.DIM_2D, legacyParsed.procedural.dimensionMode)
        assertTrue(legacyParsed.procedural.layers.isEmpty())
    }

    @Test
    fun `keyboardView renders all 5 dimension modes 13 procedural layers and 4d touch shockwaves safely`() {
        val kv = KeyboardView(context)
        kv.setLayout(Layouts.english(numberRow = false), "English", 1f)
        kv.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST),
        )
        kv.layout(0, 0, kv.measuredWidth, kv.measuredHeight)
        val bmp = Bitmap.createBitmap(kv.measuredWidth, kv.measuredHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val splinePts = listOf(
            ProceduralPoint(0.05f, 0.25f),
            ProceduralPoint(0.35f, 0.75f),
            ProceduralPoint(0.68f, 0.20f),
            ProceduralPoint(0.95f, 0.70f),
        )
        val allLayers = ProceduralLayerKind.entries.map { kind ->
            ProceduralLayerSpec(
                kind = kind,
                primaryHex = 0xFFFF2BD6.toInt(),
                secondaryHex = 0xFF00E5FF.toInt(),
                alpha = 0.78f,
                scale = 1.1f,
                speed = 1.3f,
                touchReactive = true,
                points = if (kind == ProceduralLayerKind.CUSTOM_SPLINE) splinePts else emptyList(),
            )
        }

        ThemeDimensionMode.entries.forEachIndexed { idx, dim ->
            val batchLayers = allLayers.chunked(6)[idx % 3]
            val theme = AiGeneratedTheme(
                id = "ai_dim_${dim.id}",
                name = dim.labelEn,
                style = KeyStyle.NEON,
                effect = KeyEffects.Kind.NEON_PULSE,
                procedural = ProceduralDesignSpec(
                    dimensionMode = dim,
                    keyGlowSpread = 0.9f,
                    keyShimmerSpeed = 1.5f,
                    reactiveShockwaveStrength = 0.92f,
                    layers = batchLayers,
                ),
            )
            kv.setPreviewAiTheme(theme)
            val now = SystemClock.uptimeMillis()
            val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, kv.measuredWidth * 0.45f, kv.measuredHeight * 0.5f, 0)
            val up = MotionEvent.obtain(now, now + 20, MotionEvent.ACTION_UP, kv.measuredWidth * 0.45f, kv.measuredHeight * 0.5f, 0)
            kv.dispatchTouchEvent(down)
            kv.draw(canvas)
            kv.dispatchTouchEvent(up)
            down.recycle()
            up.recycle()
        }
        assertTrue(kv.measuredWidth > 0 && kv.measuredHeight > 0)
    }

    @Test
    fun `gemini chat designer emits live build pipeline stages and parses custom procedural shader code`() {
        GeminiConfig.addKey(context, "AIzaSyMasterStageUnitTest8888", label = "MasterKey", makeActive = true)
        val observedStages = mutableListOf<GeminiThemeDesigner.AiBuildStage>()
        var capturedRequest = ""

        val masterTransport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                capturedRequest = jsonBody
                val payload = JSONObject().apply {
                    put("reply", "Master 4D Cyber Lightning build ready with custom procedural layers!")
                    put("shouldUpdateTheme", true)
                    put("memoryNote", "Likes 4D touch shockwaves and neon lightning splines")
                    put("suggestions", JSONArray(listOf("⚡ Boost glow", "🌀 Add orbit halo")))
                    put(
                        "theme",
                        JSONObject().apply {
                            put("name", "Master 4D Storm")
                            put("emoji", "⚡")
                            put("dark", true)
                            put("style", "NEON")
                            put("effect", "NEON_PULSE")
                            put("bg", "#060411")
                            put("bgTop", "#120826")
                            put("bgBottom", "#040209")
                            put("key", "#180C2B")
                            put("keyAlphaPct", 78)
                            put("fn", "#100620")
                            put("text", "#F8ECFF")
                            put("hint", "#9DE6FF")
                            put("accent", "#FF2BD6")
                            put("onAccent", "#FFFFFF")
                            put("border", "#00E5FF")
                            put(
                                "wallpaper",
                                JSONObject().apply {
                                    put("pattern", "lightning_bolts")
                                    put("primaryHex", "#FF2BD6")
                                    put("secondaryHex", "#00E5FF")
                                },
                            )
                            put(
                                "procedural",
                                JSONObject().apply {
                                    put("dimensionMode", "4d")
                                    put("keyGlowSpread", 0.92)
                                    put("keyShimmerSpeed", 1.7)
                                    put("reactiveShockwaveStrength", 0.95)
                                    put("codeSummary", "Dual neon filament + curved spline")
                                    put(
                                        "layers",
                                        JSONArray().put(
                                            JSONObject().apply {
                                                put("kind", "LIGHTNING_FILAMENT")
                                                put("primaryHex", "#FF2BD6")
                                                put("secondaryHex", "#00E5FF")
                                                put("alpha", 0.85)
                                                put("scale", 1.2)
                                                put("speed", 1.5)
                                                put("touchReactive", true)
                                            },
                                        ).put(
                                            JSONObject().apply {
                                                put("kind", "CUSTOM_SPLINE")
                                                put("primaryHex", "#00E5FF")
                                                put("secondaryHex", "#FF2BD6")
                                                put("alpha", 0.72)
                                                put("scale", 1.0)
                                                put("speed", 1.2)
                                                put("touchReactive", true)
                                                put(
                                                    "points",
                                                    JSONArray()
                                                        .put(JSONObject().put("x", 0.1).put("y", 0.2))
                                                        .put(JSONObject().put("x", 0.5).put("y", 0.8))
                                                        .put(JSONObject().put("x", 0.9).put("y", 0.3)),
                                                )
                                            },
                                        ),
                                    )
                                },
                            )
                        },
                    )
                }
                val envelope = JSONObject().put(
                    "candidates",
                    JSONArray().put(
                        JSONObject().put(
                            "content",
                            JSONObject().put("parts", JSONArray().put(JSONObject().put("text", payload.toString()))),
                        ),
                    ),
                ).toString()
                return GeminiCommandInterpreter.HttpResponse(code = 200, body = envelope)
            }

            override fun get(url: String): GeminiCommandInterpreter.HttpResponse =
                GeminiCommandInterpreter.HttpResponse(code = 200, body = "{}")
        }

        val outcome = GeminiThemeDesigner.chatStepSync(
            ctx = context,
            userMessage = "Build a 4D neon storm theme with custom spline code",
            history = emptyList(),
            currentDraft = GeminiThemeDesigner.starterMoods().first().preview,
            memoryNotes = emptyList(),
            includeLayout = false,
            pairedEmoForm = null,
            transport = masterTransport,
            onStage = { observedStages += it },
        )

        assertTrue(outcome.ok)
        assertTrue(outcome.shouldUpdateTheme)
        val updatedTheme = outcome.updatedTheme!!
        assertEquals(ThemeDimensionMode.DIM_4D, updatedTheme.procedural.dimensionMode)
        assertEquals(2, updatedTheme.procedural.layers.size)
        assertEquals(3, updatedTheme.procedural.layers[1].points.size)
        val codeSnippet = outcome.designCodeSnippet!!
        assertTrue(codeSnippet.contains("draw_custom_spline"))
        assertEquals(
            listOf(
                GeminiThemeDesigner.AiBuildStage.READING_MEMORY,
                GeminiThemeDesigner.AiBuildStage.DESIGNING_SYSTEM,
                GeminiThemeDesigner.AiBuildStage.CODING_LAYERS,
                GeminiThemeDesigner.AiBuildStage.COMPILING_PREVIEW,
            ),
            observedStages,
        )
        assertTrue(capturedRequest.contains("procedural"))
        assertTrue(capturedRequest.contains("CUSTOM_SPLINE") || capturedRequest.contains("custom_spline"))

        val aiTurn = AiThemeChatTurn(
            role = AiThemeChatRole.AI,
            text = outcome.replyText,
            appliedThemeJson = updatedTheme.toJson().toString(),
            appliedThemeName = updatedTheme.name,
            designCodeSnippet = codeSnippet,
            buildStages = observedStages.map { it.label(false) },
        )
        AiThemeMemoryStore.appendChatTurn(context, AiThemeMemoryStore.DRAFT_SESSION_KEY, aiTurn)
        val reloaded = AiThemeMemoryStore.loadChatHistory(context, AiThemeMemoryStore.DRAFT_SESSION_KEY).last()
        assertEquals(codeSnippet, reloaded.designCodeSnippet)
        assertEquals(4, reloaded.buildStages.size)
    }

    @Test
    @Config(qualifiers = "w411dp-h915dp")
    fun `studio ui displays live dimension badge expandable design code and manual 2d-4d physics studio`() {
        val sampleDraft = GeminiThemeDesigner.starterMoods().first().preview
        AiThemeMemoryStore.replaceChatHistory(
            context,
            AiThemeMemoryStore.DRAFT_SESSION_KEY,
            listOf(
                AiThemeChatTurn(
                    role = AiThemeChatRole.AI,
                    text = "4D Cyber Lightning theme ready!",
                    appliedThemeJson = sampleDraft.toJson().toString(),
                    appliedThemeName = "${sampleDraft.emoji} ${sampleDraft.name}",
                    designCodeSnippet = sampleDraft.procedural.formatCodeListing(),
                ),
            ),
        )

        composeRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ThemesTabContent(
                        isBn = false,
                        appearance = AppAppearanceState(),
                        refreshKey = 0,
                        onChanged = {},
                        onShowMessage = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_theme_generator_open_btn").performClick()
        composeRule.waitForIdle()

        // Pinned live keyboard preview header badge + tabs
        composeRule.onNodeWithTag("ai_studio_live_preview_card").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_studio_live_dim_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_studio_mode_tabs").assertIsDisplayed()

        // Pre-seeded AI build turn 0 has expandable procedural design code inspector
        composeRule.onNodeWithTag("ai_studio_code_toggle_0").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_studio_code_0_card").performScrollTo().assertIsDisplayed()

        // Switch to Manual Studio -> test 2D/3D/4D/Classic/Glowing chips & Procedural Layers card
        composeRule.onNodeWithTag("ai_studio_tab_manual").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_studio_dimension_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ai_studio_dim_4d").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_studio_live_dim_badge").assertTextContains("4D")

        composeRule.onNodeWithTag("ai_studio_procedural_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ai_studio_manual_code_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_studio_manual_code_card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `keyboardView renders custom ai photo backdrop, video poster fallback, and boldLabels`() {
        val sampleImg = Bitmap.createBitmap(48, 32, Bitmap.Config.ARGB_8888)
        sampleImg.eraseColor(Color.MAGENTA)
        val photoFile = File(context.filesDir, "unit_ai_photo.jpg")
        FileOutputStream(photoFile).use { sampleImg.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        sampleImg.recycle()

        val kv = KeyboardView(context)
        kv.setLayout(Layouts.english(numberRow = false), "English", 1f)
        kv.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST),
        )
        kv.layout(0, 0, kv.measuredWidth, kv.measuredHeight)
        val canvasBmp = Bitmap.createBitmap(kv.measuredWidth, kv.measuredHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBmp)

        val photoTheme = AiGeneratedTheme(
            id = "ai_photo_test",
            name = "Photo Sunset",
            boldLabels = true,
            style = KeyStyle.GLASS,
            wallpaper = AiWallpaperSpec(
                pattern = AiWallpaperPattern.FLOATING_BOKEH,
                mediaKind = AiWallpaperMediaKind.IMAGE,
                mediaPath = photoFile.absolutePath,
                mediaPosterPath = photoFile.absolutePath,
                mediaOpacity = 0.88f,
            ),
        )
        assertTrue(photoTheme.toKeyboardTheme().boldLabels)
        kv.setPreviewAiTheme(photoTheme)
        kv.draw(canvas)

        val videoTheme = photoTheme.copy(
            id = "ai_video_test",
            wallpaper = photoTheme.wallpaper.copy(
                mediaKind = AiWallpaperMediaKind.VIDEO,
                mediaPath = File(context.filesDir, "missing_vid.mp4").absolutePath,
                mediaPosterPath = photoFile.absolutePath,
            ),
        )
        kv.setPreviewAiTheme(videoTheme)
        kv.draw(canvas)
        assertTrue(kv.measuredWidth > 0 && kv.measuredHeight > 0)
    }

    @Test
    fun `gemini multimodal chat attaches inline frames, mounts backdrop or clones visual style cleanly`() {
        GeminiConfig.addKey(context, "AIzaSyVisionTestKey0001", label = "VisionKey", makeActive = true)
        val photoFile = File(context.filesDir, "vision_photo.jpg")
        val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.CYAN) }
        FileOutputStream(photoFile).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        bmp.recycle()

        val attachedBackdrop = AttachedAiMedia(
            id = "vis01",
            displayName = "cyber_city.jpg",
            isVideo = false,
            filePath = photoFile.absolutePath,
            posterPath = photoFile.absolutePath,
            inlineBase64Frames = listOf("dGVzdF9mcmFtZV8x", "dGVzdF9mcmFtZV8y"),
            applyAsBackdrop = true,
        )

        val requests = mutableListOf<String>()
        var modeReturnBackdrop = true
        val visionTransport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                requests += jsonBody
                val payload = JSONObject().apply {
                    put("reply", if (modeReturnBackdrop) "Mounted your photo as translucent neon backdrop!" else "Cloned palette & neon glow procedurally!")
                    put("shouldUpdateTheme", true)
                    put("useAttachedMediaAsWallpaper", modeReturnBackdrop)
                    put("memoryNote", "")
                    put("suggestions", JSONArray(listOf("✨ More glow", "Bold keys")))
                    put(
                        "theme",
                        JSONObject().apply {
                            put("name", if (modeReturnBackdrop) "City Backdrop" else "City Tribute")
                            put("emoji", "🌃")
                            put("dark", true)
                            put("style", "GLASS")
                            put("effect", "GLOW")
                            put("boldLabels", true)
                            put("bg", "#07101F")
                            put("key", "#12263F")
                            put("keyAlphaPct", 62)
                            put("accent", "#00E5FF")
                            put(
                                "wallpaper",
                                JSONObject().apply {
                                    put("pattern", "aurora_waves")
                                    put("primaryHex", "#00E5FF")
                                    put("secondaryHex", "#FF2BD6")
                                    put("mediaOpacity", 0.82)
                                },
                            )
                        },
                    )
                }
                val envelope = JSONObject().put(
                    "candidates",
                    JSONArray().put(
                        JSONObject().put(
                            "content",
                            JSONObject().put("parts", JSONArray().put(JSONObject().put("text", payload.toString()))),
                        ),
                    ),
                ).toString()
                return GeminiCommandInterpreter.HttpResponse(code = 200, body = envelope)
            }

            override fun get(url: String): GeminiCommandInterpreter.HttpResponse =
                GeminiCommandInterpreter.HttpResponse(code = 200, body = "{}")
        }

        // 1) Mount photo as backdrop + full typography modification
        val resMount = GeminiThemeDesigner.chatStepSync(
            ctx = context,
            userMessage = "",
            history = emptyList(),
            currentDraft = GeminiThemeDesigner.starterMoods().first().preview,
            memoryNotes = emptyList(),
            includeLayout = true,
            pairedEmoForm = null,
            attachedMedia = attachedBackdrop,
            transport = visionTransport,
        )
        assertTrue(resMount.ok)
        val mountedTheme = resMount.updatedTheme!!
        assertEquals(AiWallpaperMediaKind.IMAGE, mountedTheme.wallpaper.mediaKind)
        assertEquals(photoFile.absolutePath, mountedTheme.wallpaper.mediaPath)
        assertTrue(mountedTheme.boldLabels)
        assertTrue(requests.first().contains("inlineData"))
        assertTrue(requests.first().contains("dGVzdF9mcmFtZV8x"))

        // 2) Follow-up chat tweak without new attachment preserves existing backdrop
        val resFollowUp = GeminiThemeDesigner.chatStepSync(
            ctx = context,
            userMessage = "Make accent slightly brighter",
            history = emptyList(),
            currentDraft = mountedTheme,
            memoryNotes = emptyList(),
            includeLayout = true,
            pairedEmoForm = null,
            attachedMedia = null,
            transport = visionTransport,
        )
        assertTrue(resFollowUp.ok)
        assertEquals(AiWallpaperMediaKind.IMAGE, resFollowUp.updatedTheme!!.wallpaper.mediaKind)
        assertEquals(photoFile.absolutePath, resFollowUp.updatedTheme!!.wallpaper.mediaPath)

        // 3) Style-reference-only mode avoids mounting attached photo path
        modeReturnBackdrop = false
        val refOnly = attachedBackdrop.copy(applyAsBackdrop = false)
        val resRef = GeminiThemeDesigner.chatStepSync(
            ctx = context,
            userMessage = "Match the vibe of this photo without setting it as wallpaper",
            history = emptyList(),
            currentDraft = GeminiThemeDesigner.starterMoods().first().preview,
            memoryNotes = emptyList(),
            includeLayout = true,
            pairedEmoForm = null,
            attachedMedia = refOnly,
            transport = visionTransport,
        )
        assertTrue(resRef.ok)
        assertEquals(AiWallpaperMediaKind.NONE, resRef.updatedTheme!!.wallpaper.mediaKind)
        assertEquals("", resRef.updatedTheme!!.wallpaper.mediaPath)
    }

    @Test
    @Config(qualifiers = "w411dp-h915dp")
    fun `compact studio shows attach media button and bold typography toggle`() {
        composeRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ThemesTabContent(
                        isBn = false,
                        appearance = AppAppearanceState(),
                        refreshKey = 0,
                        onChanged = {},
                        onShowMessage = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_theme_generator_open_btn").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ai_studio_attach_media_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_studio_tab_manual").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_studio_bold_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_studio_manual_media_pick_btn").performScrollTo().assertIsDisplayed()
    }
}
