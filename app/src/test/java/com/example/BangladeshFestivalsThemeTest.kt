package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.emokeys.app.FestivalBackdropRenderer
import com.emokeys.app.KeyEffects
import com.emokeys.app.KeyStyle
import com.emokeys.app.KeyboardHostLayout
import com.emokeys.app.Layouts
import com.emokeys.app.ThemePickerCard
import com.emokeys.app.ThemeStore
import com.emokeys.app.Themes
import com.emokeys.app.robot.EmoBrainHub
import com.emokeys.app.robot.EmoForm
import com.example.ui.theme.AppThemePalettes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class BangladeshFestivalsThemeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("bk", Context.MODE_PRIVATE).edit().clear().commit()
        EmoBrainHub.resetMemory()
    }

    @Test
    fun `all 7 bangladesh festival themes have distinct press effects and synchronized M3 palettes`() {
        val expectedEffects = mapOf(
            Themes.BANGLADESH_16DEC_ID to KeyEffects.Kind.VICTORY_SPARK,
            Themes.BD_21FEB_ID to KeyEffects.Kind.EKUSHEY_PETAL,
            Themes.BD_26MAR_ID to KeyEffects.Kind.FIREWORK_BURST,
            Themes.BD_BOISHAKH_ID to KeyEffects.Kind.BOISHAKH_ALPONA,
            Themes.BD_EID_ID to KeyEffects.Kind.EID_LANTERN,
            Themes.BD_PUJA_ID to KeyEffects.Kind.PUJA_DIYA,
            Themes.BD_NOBANNO_ID to KeyEffects.Kind.NOBANNO_FIREFLY,
        )

        assertEquals(expectedEffects.keys, Themes.BD_FESTIVAL_IDS)

        expectedEffects.forEach { (themeId, expectedKind) ->
            assertTrue(Themes.isBangladeshFestivalThemeId(themeId))
            val theme = Themes.byId(themeId)
            assertNotNull("Missing festival theme $themeId", theme)
            assertEquals(KeyStyle.GLASS, theme!!.style)
            assertEquals(expectedKind, KeyEffects.kindFor(theme))

            val palette = AppThemePalettes.paletteFor(themeId, EmoForm.PURPLE_BODY, syncWithEmo = true)
            assertNotEquals(0, palette.primary.toArgb())
        }

        // Distinct festival palettes don't all collapse onto the purple fallback
        val boishakhPalette = AppThemePalettes.paletteFor(Themes.BD_BOISHAKH_ID, EmoForm.PURPLE_BODY, syncWithEmo = true)
        val eidPalette = AppThemePalettes.paletteFor(Themes.BD_EID_ID, EmoForm.PURPLE_BODY, syncWithEmo = true)
        assertNotEquals(boishakhPalette.primary.toArgb(), eidPalette.primary.toArgb())
    }

    @Test
    fun `all 6 animated festival scenes, key effects, and EMO cheers render cleanly on KeyboardView`() {
        val festivalIds = listOf(
            Themes.BD_21FEB_ID,
            Themes.BD_26MAR_ID,
            Themes.BD_BOISHAKH_ID,
            Themes.BD_EID_ID,
            Themes.BD_PUJA_ID,
            Themes.BD_NOBANNO_ID,
        )
        val host = KeyboardHostLayout(context)
        val kv = host.keyboardView
        kv.setLayout(Layouts.phonetic(numberRow = false, bnDigits = true), "বাংলা", 1f)
        host.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST),
        )
        host.layout(0, 0, host.measuredWidth, host.measuredHeight)

        val bmp = Bitmap.createBitmap(
            kv.measuredWidth.coerceAtLeast(1),
            kv.measuredHeight.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bmp)
        val renderer = FestivalBackdropRenderer(2.5f)
        val fx = KeyEffects(2.5f).apply { level = 2 }

        festivalIds.forEach { themeId ->
            EmoBrainHub.resetMemory()
            ThemeStore.setSelectedId(context, themeId)
            kv.reloadTheme()
            kv.notifyEmoSend(isPassword = false)
            assertTrue("Expected cheer active for $themeId", EmoBrainHub.isVictoryCheerActive())
            assertTrue("Expected cheer speech for $themeId", EmoBrainHub.victoryCheerSpeech.isNotBlank())

            kv.draw(canvas)
            renderer.draw(
                c = canvas,
                themeId = themeId,
                w = bmp.width,
                h = bmp.height,
                stripBottomY = 96f,
                nowMs = System.currentTimeMillis(),
                touchEnergy = 0.85f,
            )

            val theme = Themes.byId(themeId)!!
            fx.kind = KeyEffects.kindFor(theme)
            val t0 = SystemClock.uptimeMillis()
            fx.onPress(40f, 140f, 130f, 220f, 85f, 180f, t0)
            assertTrue(fx.draw(canvas, t0 + 90L, theme.accent, 20f))
        }

        bmp.recycle()
    }

    @Test
    fun `theme picker bd festivals chip filters all 7 festival themes, preserves AI filter, and triggers EMO cheers`() {
        ThemeStore.setSelectedId(context, Themes.AUTO_ID)

        composeRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ThemePickerCard(onChanged = {})
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_filter_bd_festivals")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        // Non-festival cards should be filtered out, while all 7 BD festival cards are shown
        assertEquals(0, composeRule.onAllNodesWithTag("theme_card_sakura").fetchSemanticsNodes().size)
        Themes.BD_FESTIVAL_IDS.forEach { festivalId ->
            composeRule.onNodeWithTag("theme_card_$festivalId")
                .performScrollTo()
                .assertIsDisplayed()
        }

        // Select Pohela Boishakh and verify selection + EMO festival cheer
        composeRule.onNodeWithTag("theme_card_${Themes.BD_BOISHAKH_ID}")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(Themes.BD_BOISHAKH_ID, ThemeStore.selectedId(context))
        assertTrue(EmoBrainHub.isVictoryCheerActive())

        // Verify AI filter chip still works intact
        composeRule.onNodeWithTag("theme_filter_ai")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_ai_empty_card")
            .performScrollTo()
            .assertIsDisplayed()
    }
}
