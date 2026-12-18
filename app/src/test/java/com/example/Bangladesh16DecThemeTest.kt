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
import com.emokeys.app.ThemeAutoSwitcher
import com.emokeys.app.ThemePickerCard
import com.emokeys.app.ThemeStore
import com.emokeys.app.Themes
import com.emokeys.app.VictoryDayBackdropRenderer
import com.emokeys.app.robot.EmoBrainHub
import com.emokeys.app.robot.EmoForm
import androidx.compose.ui.graphics.toArgb
import com.example.ui.theme.AppThemePalettes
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class Bangladesh16DecThemeTest {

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
    fun `bangladesh 16 dec built-in theme uses emerald and crimson glow with victory spark effect`() {
        val bdTheme = Themes.byId(Themes.BANGLADESH_16DEC_ID)
        assertNotNull(bdTheme)
        assertEquals(KeyStyle.GLASS, bdTheme!!.style)
        assertTrue(bdTheme.dark)
        assertEquals(KeyEffects.Kind.VICTORY_SPARK, KeyEffects.kindFor(bdTheme))
        assertEquals(0xFFF42A41.toInt(), bdTheme.accent)
        assertEquals(0xFF042E1E.toInt(), bdTheme.bg)

        val palette = AppThemePalettes.paletteFor(Themes.BANGLADESH_16DEC_ID, EmoForm.PURPLE_BODY, syncWithEmo = true)
        assertEquals(0xFF006A4E.toInt(), palette.primary.toArgb())
    }

    @Test
    fun `ensureVictory16DecDefaultApplied activates 16 dec theme immediately once and preserves later choices`() {
        assertEquals(Themes.AUTO_ID, ThemeStore.selectedId(context))

        val applied = ThemeStore.ensureVictory16DecDefaultApplied(context)
        assertTrue(applied)
        assertEquals(Themes.BANGLADESH_16DEC_ID, ThemeStore.selectedId(context))
        assertEquals(Themes.BANGLADESH_16DEC_ID, ThemeStore.resolve(context).id)

        // User switches to Sakura later -> re-running startup check never overrides user's new pick
        ThemeStore.setSelectedId(context, "sakura")
        val secondRun = ThemeStore.ensureVictory16DecDefaultApplied(context)
        assertFalse(secondRun)
        assertEquals("sakura", ThemeStore.selectedId(context))
        assertEquals(ThemeAutoSwitcher.Mode.OFF, ThemeAutoSwitcher.getMode(context))
    }

    @Test
    fun `victory backdrop, spark effects, and EMO victory cheer render cleanly on KeyboardView`() {
        ThemeStore.setSelectedId(context, Themes.BANGLADESH_16DEC_ID)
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
        assertTrue(EmoBrainHub.victoryCheerSpeech.contains("16 Dec") || EmoBrainHub.victoryCheerSpeech.contains("১৬ ডিসেম্বর"))

        val bmp = Bitmap.createBitmap(
            kv.measuredWidth.coerceAtLeast(1),
            kv.measuredHeight.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bmp)
        kv.draw(canvas)

        val renderer = VictoryDayBackdropRenderer(2.5f)
        renderer.draw(canvas, bmp.width, bmp.height, 96f, System.currentTimeMillis(), touchEnergy = 0.9f)

        val fx = KeyEffects(2.5f).apply {
            kind = KeyEffects.Kind.VICTORY_SPARK
            level = 2
        }
        val t0 = SystemClock.uptimeMillis()
        fx.onPress(40f, 140f, 130f, 220f, 85f, 180f, t0)
        assertTrue(fx.draw(canvas, t0 + 80L, 0xFFF42A41.toInt(), 20f))
        bmp.recycle()
    }

    @Test
    fun `theme picker displays Bijoy 16 Dec card and triggers EMO victory cheer on tap`() {
        ThemeStore.setSelectedId(context, Themes.AUTO_ID)

        composeRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ThemePickerCard(onChanged = {})
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_card_${Themes.BANGLADESH_16DEC_ID}")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(Themes.BANGLADESH_16DEC_ID, ThemeStore.selectedId(context))
        assertTrue(EmoBrainHub.isVictoryCheerActive())
    }
}
