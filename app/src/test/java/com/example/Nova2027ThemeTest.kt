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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.emokeys.app.KeyEffects
import com.emokeys.app.KeyStyle
import com.emokeys.app.KeyboardHostLayout
import com.emokeys.app.Layouts
import com.emokeys.app.Nova2027BackdropRenderer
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
class Nova2027ThemeTest {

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
    fun `nova 2027 theme uses chrono prism key effect and harmonized M3 palette`() {
        assertTrue(Themes.isNova2027ThemeId(Themes.NOVA_2027_ID))
        val theme = Themes.byId(Themes.NOVA_2027_ID)
        assertNotNull(theme)
        assertEquals(KeyStyle.GLASS, theme!!.style)
        assertTrue(theme.dark)
        assertEquals(KeyEffects.Kind.CHRONO_PRISM_2027, KeyEffects.kindFor(theme))
        assertEquals(0xFF00F0FF.toInt(), theme.accent)

        val palette = AppThemePalettes.paletteFor(Themes.NOVA_2027_ID, EmoForm.PURPLE_BODY, syncWithEmo = true)
        assertNotEquals(0, palette.primary.toArgb())
        assertEquals(0xFF1A35B5.toInt(), palette.primary.toArgb())
    }

    @Test
    fun `nova 2027 holographic backdrop, prism key effects, and EMO cheer render cleanly`() {
        ThemeStore.setSelectedId(context, Themes.NOVA_2027_ID)
        val host = KeyboardHostLayout(context)
        val kv = host.keyboardView
        kv.setLayout(Layouts.phonetic(numberRow = false, bnDigits = true), "বাংলা", 1f)
        host.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST),
        )
        host.layout(0, 0, host.measuredWidth, host.measuredHeight)

        kv.notifyEmoSend(isPassword = false)
        assertTrue(EmoBrainHub.isVictoryCheerActive())
        assertTrue(EmoBrainHub.victoryCheerSpeech.contains("2027") || EmoBrainHub.victoryCheerSpeech.contains("২০২৭"))

        val bmp = Bitmap.createBitmap(
            kv.measuredWidth.coerceAtLeast(1),
            kv.measuredHeight.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bmp)
        kv.draw(canvas)

        val now = System.currentTimeMillis()
        val renderer = Nova2027BackdropRenderer(2.5f)
        renderer.draw(
            c = canvas,
            w = bmp.width,
            h = bmp.height,
            stripBottomY = 96f,
            nowMs = now,
            touchEnergy = 1.0f,
            waveX = floatArrayOf(320f, 680f),
            waveY = floatArrayOf(280f, 360f),
            waveStartMs = longArrayOf(now - 120L, now - 40L),
        )

        val fx = KeyEffects(2.5f).apply {
            kind = KeyEffects.Kind.CHRONO_PRISM_2027
            level = 2
        }
        val t0 = SystemClock.uptimeMillis()
        fx.onPress(40f, 140f, 140f, 230f, 90f, 185f, t0)
        assertTrue(fx.draw(canvas, t0 + 95L, 0xFF00F0FF.toInt(), 22f))
        bmp.recycle()
    }

    @Test
    fun `theme picker 2027 spotlight banner and grid card activate HyperNova 2027 and trigger cheer`() {
        ThemeStore.setSelectedId(context, Themes.AUTO_ID)

        composeRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ThemePickerCard(onChanged = {})
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_featured_2027_banner")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("theme_featured_2027_apply")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(Themes.NOVA_2027_ID, ThemeStore.selectedId(context))
        assertTrue(EmoBrainHub.isVictoryCheerActive())
        assertTrue(EmoBrainHub.victoryCheerSpeech.contains("2027") || EmoBrainHub.victoryCheerSpeech.contains("২০২৭"))
    }
}
