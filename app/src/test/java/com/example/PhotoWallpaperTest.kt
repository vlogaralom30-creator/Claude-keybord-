package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.emokeys.app.AiGeneratedTheme
import com.emokeys.app.AiThemeChatTurn
import com.emokeys.app.AiThemeMemoryStore
import com.emokeys.app.AiThemeStudioDialog
import com.emokeys.app.AiWallpaperMediaKind
import com.emokeys.app.AppAppearancePrefs
import com.emokeys.app.AssistantPrefs
import com.emokeys.app.GeminiCommandInterpreter
import com.emokeys.app.GeminiConfig
import com.emokeys.app.GeminiThemeDesigner
import com.emokeys.app.KeyStyle
import com.emokeys.app.KeyboardView
import com.emokeys.app.Layouts
import com.emokeys.app.LiveKeyPreset
import com.emokeys.app.LiveWallpaperStudioCard
import com.emokeys.app.PhotoWallpaperRepository
import com.emokeys.app.ProceduralDesignSpec
import com.emokeys.app.ProceduralLayerKind
import com.emokeys.app.ProceduralLayerSpec
import com.emokeys.app.ProceduralWallpaperEngine
import com.emokeys.app.ThemeDimensionMode
import com.emokeys.app.ThemeStore
import com.emokeys.app.Themes
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PhotoWallpaperTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("bk", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("assistant_cfg", Context.MODE_PRIVATE).edit().clear().commit()
        PhotoWallpaperRepository.clearCache(context)
        GeminiConfig.clearAllUserKeys(context)
        GeminiConfig.clearCachedModel(context)
    }

    @After
    fun tearDown() {
        PhotoWallpaperRepository.clearCache(context)
        GeminiConfig.clearAllUserKeys(context)
        GeminiConfig.clearCachedModel(context)
    }

    @Test
    fun `parsePhotoWallpapersJson filters videos resolves relative urls and parses style metadata`() {
        val sampleJson = """
            {
              "updatedAt": "2026-12-10",
              "categories": [
                { "id": "cyber", "label": "Cyber", "labelBn": "সাইবার" },
                { "id": "nature", "label": "Nature", "labelBn": "প্রকৃতি" }
              ],
              "wallpapers": [
                {
                  "id": "neon_tokyo",
                  "title": "Neon Tokyo Rain",
                  "titleBn": "নিওন টোকিও",
                  "category": "cyber",
                  "imageUrl": "/photos/neon_tokyo.webp",
                  "thumbnailUrl": "/photos/thumbs/neon_tokyo.jpg",
                  "fileSizeKb": 640,
                  "accentColor": "#00E5FF",
                  "secondaryColor": "#FF2BD6",
                  "keyTintColor": "#101629",
                  "keyTextColor": "#F4FBFF",
                  "borderColor": "#00E5FF",
                  "recommendedKeyStyle": "neon",
                  "recommendedKeyOpacity": 38,
                  "recommendedDimOpacity": 26,
                  "styleHint": "Rainy cyberpunk street glow",
                  "isNew": true
                },
                {
                  "id": "accidentally_video",
                  "title": "Should Be Skipped",
                  "imageUrl": "https://www.naxxivo.online/videos/clip.mp4"
                }
              ]
            }
        """.trimIndent()

        val catalog = PhotoWallpaperRepository.parsePhotoWallpapersJson(
            rawJson = sampleJson,
            baseUrl = "https://www.naxxivo.online",
        )
        assertEquals(2, catalog.categories.size)
        assertEquals(1, catalog.items.size)

        val item = catalog.items.first()
        assertEquals("neon_tokyo", item.id)
        assertEquals("https://www.naxxivo.online/photos/neon_tokyo.webp", item.imageUrl)
        assertEquals("https://www.naxxivo.online/photos/thumbs/neon_tokyo.jpg", item.thumbnailUrl)
        assertEquals(LiveKeyPreset.NEON, item.recommendedPreset)
        assertEquals(38, item.recommendedKeyOpacity)
        assertEquals(26, item.recommendedDimOpacity)
        assertEquals("Rainy cyberpunk street glow", item.styleHint)
        assertTrue(item.isNew)

        // Alternative root array + photos[] key support
        val arrJson = """
            [
              {
                "id": "fuji_dawn",
                "name": "Mount Fuji Dawn",
                "photoUrl": "https://www.naxxivo.online/photos/fuji.jpg",
                "preset": "glass"
              }
            ]
        """.trimIndent()
        val arrCatalog = PhotoWallpaperRepository.parsePhotoWallpapersJson(arrJson)
        assertEquals(1, arrCatalog.items.size)
        assertEquals("Mount Fuji Dawn", arrCatalog.items.first().title)
        assertEquals(LiveKeyPreset.GLASS, arrCatalog.items.first().recommendedPreset)
    }

    @Test
    fun `applyPhotoWallpaper creates static image theme not live video and preserves custom style`() {
        val sampleJson = """
            {
              "wallpapers": [
                {
                  "id": "sakura_mount",
                  "title": "Sakura Peaks",
                  "titleBn": "সাকুরা পাহাড়",
                  "category": "nature",
                  "imageUrl": "https://www.naxxivo.online/photos/sakura_mount.jpg",
                  "accentColor": "#FF6EC7",
                  "secondaryColor": "#7CE8FF",
                  "keyTintColor": "#281326",
                  "keyTextColor": "#FFF4FA",
                  "borderColor": "#FF6EC7",
                  "recommendedKeyStyle": "glass",
                  "recommendedKeyOpacity": 42,
                  "recommendedDimOpacity": 20
                }
              ]
            }
        """.trimIndent()
        AssistantPrefs.setPhotoWallpapersCacheJson(context, sampleJson)
        val catalog = PhotoWallpaperRepository.loadCached(context)
        val item = catalog.items.first()

        // Seed valid downloaded photo bitmap locally
        val localFile = PhotoWallpaperRepository.localPhotoFile(context, item.id)
        writeSampleJpeg(localFile, Color.rgb(180, 40, 120))

        assertTrue(PhotoWallpaperRepository.applyPhotoWallpaper(context, item))
        assertEquals(Themes.CUSTOM_ID, ThemeStore.selectedId(context))
        assertEquals("sakura_mount", ThemeStore.activePhotoWallpaperId(context))
        assertTrue(ThemeStore.hasStyledPhotoTheme(context))

        val resolved = ThemeStore.resolve(context)
        assertTrue("Photo wallpaper must use static image mode", resolved.usesImage)
        assertFalse("Photo wallpaper must NEVER use live video mode", resolved.usesLiveVideo)
        assertEquals(KeyStyle.GLASS, resolved.style)
        assertEquals(0xFFFF6EC7.toInt(), resolved.accent)

        // Switching key preset updates static photo style cleanly
        ThemeStore.applyPhotoWallpaperPreset(context, LiveKeyPreset.NEON)
        val afterPreset = ThemeStore.resolve(context)
        assertEquals(KeyStyle.NEON, afterPreset.style)
        assertTrue(afterPreset.usesImage)
        assertFalse(afterPreset.usesLiveVideo)
    }

    @Test
    fun `new procedural primitives serialize cleanly and render in KeyboardView`() {
        val theme = AiGeneratedTheme(
            id = "${Themes.AI_ID_PREFIX}prism_laser_test",
            name = "Prism Laser",
            emoji = "💎",
            dark = true,
            style = KeyStyle.THREED,
            procedural = ProceduralDesignSpec(
                dimensionMode = ThemeDimensionMode.DIM_4D,
                keyGlowSpread = 0.85f,
                keyShimmerSpeed = 1.2f,
                reactiveShockwaveStrength = 0.9f,
                layers = listOf(
                    ProceduralLayerSpec(kind = ProceduralLayerKind.PRISM_SHARDS, touchReactive = true),
                    ProceduralLayerSpec(kind = ProceduralLayerKind.RIPPLE_RINGS, touchReactive = true),
                    ProceduralLayerSpec(kind = ProceduralLayerKind.SNOW_DRIFT, alpha = 0.65f),
                    ProceduralLayerSpec(kind = ProceduralLayerKind.LASER_BEAMS, alpha = 0.78f, touchReactive = true),
                ),
            ),
        ).normalized()

        val roundTrip = AiGeneratedTheme.fromJson(theme.toJson(), fallbackId = theme.id)
        assertEquals(ThemeDimensionMode.DIM_4D, roundTrip.procedural.dimensionMode)
        assertEquals(4, roundTrip.procedural.layers.size)
        assertEquals(ProceduralLayerKind.PRISM_SHARDS, roundTrip.procedural.layers[0].kind)
        assertEquals(ProceduralLayerKind.RIPPLE_RINGS, roundTrip.procedural.layers[1].kind)
        assertEquals(ProceduralLayerKind.SNOW_DRIFT, roundTrip.procedural.layers[2].kind)
        assertEquals(ProceduralLayerKind.LASER_BEAMS, roundTrip.procedural.layers[3].kind)

        // Render both ProceduralWallpaperEngine and KeyboardView to canvas
        val bmp = Bitmap.createBitmap(720, 420, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        ProceduralWallpaperEngine(d = 2.5f).drawLayers(
            c = canvas,
            wf = 720f,
            hf = 420f,
            spec = roundTrip.procedural,
            nowMs = 1234L,
            touchEnergy = 0.85f,
        )

        val kb = KeyboardView(context)
        kb.setPreviewAiTheme(roundTrip)
        kb.setLayout(Layouts.english(numberRow = false), "English", 1f)
        kb.measure(
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(420, View.MeasureSpec.EXACTLY),
        )
        kb.layout(0, 0, 720, 420)
        kb.draw(canvas)
        bmp.recycle()
    }

    @Test
    fun `gemini theme designer exposes naxxivo photo catalog and auto mounts selectedPhotoWallpaperId`() {
        val sampleJson = """
            {
              "wallpapers": [
                {
                  "id": "sakura_mount",
                  "title": "Sakura Peaks",
                  "titleBn": "সাকুরা পাহাড়",
                  "category": "nature",
                  "imageUrl": "https://www.naxxivo.online/photos/sakura_mount.jpg",
                  "accentColor": "#FF6EC7",
                  "secondaryColor": "#7CE8FF",
                  "styleHint": "Soft blossom mountains"
                }
              ]
            }
        """.trimIndent()
        AssistantPrefs.setPhotoWallpapersCacheJson(context, sampleJson)
        AssistantPrefs.setPhotoWallpapersLastCheckMs(context, System.currentTimeMillis())
        PhotoWallpaperRepository.loadCached(context)
        writeSampleJpeg(PhotoWallpaperRepository.localPhotoFile(context, "sakura_mount"), Color.MAGENTA)

        GeminiConfig.addKey(context, "AIzaSyPhotoCatalogAiTest1234", label = "StudioKey", makeActive = true)

        var capturedBody = ""
        val mockTransport = object : GeminiCommandInterpreter.Transport {
            override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
                capturedBody = jsonBody
                val responsePayload = JSONObject().apply {
                    put("reply", "সাকুরা পাহাড়ের ছবি দিয়ে গ্লাস থিম বানিয়ে দিয়েছি!")
                    put("shouldUpdateTheme", true)
                    put("selectedPhotoWallpaperId", "sakura_mount")
                    put("suggestions", JSONArray(listOf("💎 আরও গ্লাস করো")))
                    put(
                        "theme",
                        JSONObject().apply {
                            put("name", "Sakura Glass Photo")
                            put("emoji", "🌸")
                            put("dark", true)
                            put("style", "GLASS")
                            put("effect", "CLOUD_POP")
                            put("bg", "#140B1A")
                            put("bgTop", "#1D0E26")
                            put("bgBottom", "#0D0612")
                            put("key", "#281326")
                            put("keyAlphaPct", 44)
                            put("fn", "#1B0D1D")
                            put("text", "#FFF4FA")
                            put("hint", "#FFB8E6")
                            put("press", "#FF6EC7")
                            put("accent", "#FF6EC7")
                            put("onAccent", "#FFFFFF")
                            put("border", "#FF6EC7")
                            put("borderDp", 1.2)
                            put("radiusDp", 11.0)
                            put("shadowDp", 2.0)
                            put(
                                "wallpaper",
                                JSONObject().apply {
                                    put("pattern", "sakura_petals")
                                    put("primaryHex", "#FF6EC7")
                                    put("secondaryHex", "#7CE8FF")
                                    put("animSpeed", 0.9)
                                    put("density", 0.5)
                                    put("glowIntensity", 0.65)
                                },
                            )
                            put(
                                "procedural",
                                JSONObject().apply {
                                    put("dimensionMode", "3d")
                                    put("keyGlowSpread", 0.6)
                                    put("keyShimmerSpeed", 0.9)
                                    put("reactiveShockwaveStrength", 0.5)
                                    put(
                                        "layers",
                                        JSONArray().put(
                                            JSONObject().apply {
                                                put("kind", "prism_shards")
                                                put("primaryHex", "#FF6EC7")
                                                put("secondaryHex", "#7CE8FF")
                                                put("alpha", 0.42)
                                                put("speed", 0.8)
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
                            JSONObject().put(
                                "parts",
                                JSONArray().put(JSONObject().put("text", responsePayload.toString())),
                            ),
                        ),
                    ),
                )
                return GeminiCommandInterpreter.HttpResponse(200, envelope.toString(), "")
            }

            override fun get(url: String) = GeminiCommandInterpreter.HttpResponse(200, "{}", "")
        }

        val outcome = GeminiThemeDesigner.chatStepSync(
            ctx = context,
            userMessage = "naxxivo photo wallpaper theke sakura mount photo diye theme dao",
            history = emptyList(),
            currentDraft = GeminiThemeDesigner.starterMoods().first().preview,
            memoryNotes = emptyList(),
            includeLayout = true,
            pairedEmoForm = null,
            transport = mockTransport,
        )

        assertTrue(capturedBody.contains("AVAILABLE_NAXXIVO_PHOTO_WALLPAPERS"))
        assertTrue(capturedBody.contains("sakura_mount"))
        assertTrue(capturedBody.contains("prism_shards"))
        assertTrue(outcome.ok)
        assertTrue(outcome.shouldUpdateTheme)
        assertEquals("sakura_mount", outcome.selectedPhotoWallpaperId)
        val updated = outcome.updatedTheme!!
        assertEquals(AiWallpaperMediaKind.IMAGE, updated.wallpaper.mediaKind)
        assertTrue(File(updated.wallpaper.mediaPath).exists())

        // Verify new starter moods are present
        val moodIds = GeminiThemeDesigner.starterMoods().map { it.id }
        assertTrue("crystal_frost_3d" in moodIds)
        assertTrue("laser_arena_4d" in moodIds)
    }

    @Test
    fun `photo wallpapers tab and studio photo library picker render properly`() {
        val sampleJson = """
            {
              "wallpapers": [
                {
                  "id": "cyber_city",
                  "title": "Cyber City Photo",
                  "titleBn": "সাইবার সিটি",
                  "category": "cyber",
                  "imageUrl": "https://www.naxxivo.online/photos/cyber_city.jpg",
                  "accentColor": "#00E5FF",
                  "secondaryColor": "#FF2BD6"
                }
              ]
            }
        """.trimIndent()
        AssistantPrefs.setPhotoWallpapersCacheJson(context, sampleJson)
        AssistantPrefs.setPhotoWallpapersLastCheckMs(context, System.currentTimeMillis())
        PhotoWallpaperRepository.loadCached(context)

        composeRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    LiveWallpaperStudioCard(
                        isBn = false,
                        refreshKey = 0,
                        onChanged = {},
                        onShowMessage = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_wp_tab_photo").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_wallpaper_grid_2col").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("photo_wp_card_cyber_city").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `ai studio chat bar photo library button opens photo picker dialog`() {
        val sampleJson = """
            {
              "wallpapers": [
                {
                  "id": "moon_lake",
                  "title": "Moonlight Lake",
                  "category": "nature",
                  "imageUrl": "https://www.naxxivo.online/photos/moon_lake.jpg"
                }
              ]
            }
        """.trimIndent()
        AssistantPrefs.setPhotoWallpapersCacheJson(context, sampleJson)
        AssistantPrefs.setPhotoWallpapersLastCheckMs(context, System.currentTimeMillis())
        PhotoWallpaperRepository.loadCached(context)

        composeRule.setContent {
            MaterialTheme {
                AiThemeStudioDialog(
                    initialTheme = null,
                    isBn = false,
                    sizing = AppAppearancePrefs.sizing(context),
                    onDismiss = {},
                    onSavedAndApplied = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_studio_photo_library_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_studio_photo_library_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_studio_photo_picker_card_moon_lake").performScrollTo().assertIsDisplayed()
    }

    private fun writeSampleJpeg(dest: File, color: Int) {
        dest.parentFile?.mkdirs()
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        FileOutputStream(dest).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        bmp.recycle()
    }
}
