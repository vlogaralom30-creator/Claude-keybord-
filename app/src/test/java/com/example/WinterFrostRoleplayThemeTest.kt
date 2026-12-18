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
import com.emokeys.app.AppAppearanceState
import com.emokeys.app.HomeTabContent
import com.emokeys.app.ImeStatus
import com.emokeys.app.KeyEffects
import com.emokeys.app.KeyStyle
import com.emokeys.app.KeyboardHostLayout
import com.emokeys.app.Layouts
import com.emokeys.app.ThemePickerCard
import com.emokeys.app.ThemeStore
import com.emokeys.app.Themes
import com.emokeys.app.WinterFrostBackdropRenderer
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
class WinterFrostRoleplayThemeTest {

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
    fun `frost wonderland theme uses frost shard effect and winter palette`() {
        assertTrue(Themes.isWinterFrostThemeId(Themes.WINTER_FROST_ID))
        val theme = Themes.byId(Themes.WINTER_FROST_ID)
        assertNotNull(theme)
        assertEquals(KeyStyle.GLASS, theme!!.style)
        assertTrue(theme.dark)
        assertEquals(KeyEffects.Kind.FROST_SHARD, KeyEffects.kindFor(theme))
        assertEquals(0xFF66E2FF.toInt(), theme.accent)

        val palette = AppThemePalettes.paletteFor(
            Themes.WINTER_FROST_ID,
            EmoForm.PURPLE_BODY,
            syncWithEmo = true,
        )
        assertNotEquals(0, palette.primary.toArgb())
        assertEquals(0xFF1D5B88.toInt(), palette.primary.toArgb())
    }

    @Test
    fun `winter frost renderer draws all 4 roles, carved skate trails, frost sparks, and EMO cheer`() {
        ThemeStore.setSelectedId(context, Themes.WINTER_FROST_ID)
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
        assertTrue(
            EmoBrainHub.victoryCheerSpeech.contains("Frost", ignoreCase = true) ||
                EmoBrainHub.victoryCheerSpeech.contains("বরফে")
        )

        val bmp = Bitmap.createBitmap(
            kv.measuredWidth.coerceAtLeast(1),
            kv.measuredHeight.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bmp)
        kv.draw(canvas)

        val renderer = WinterFrostBackdropRenderer(2.5f)
        val t0 = System.currentTimeMillis()
        WinterFrostBackdropRenderer.Role.entries.forEachIndexed { idx, role ->
            renderer.draw(
                c = canvas,
                w = bmp.width,
                h = bmp.height,
                stripBottomY = 96f,
                nowMs = t0 + idx * 32L,
                touchEnergy = 1.0f,
                roleOverride = role,
            )
        }

        val fx = KeyEffects(2.5f).apply {
            kind = KeyEffects.Kind.FROST_SHARD
            level = 2
        }
        val pressStart = SystemClock.uptimeMillis()
        fx.onPress(40f, 140f, 140f, 230f, 90f, 185f, pressStart)
        assertTrue(fx.draw(canvas, pressStart + 90L, 0xFF7BE3FF.toInt(), 22f))
        bmp.recycle()
    }

    @Test
    fun `theme picker frost banner activates theme, triggers cheer, and shows frosted overlays on app cards`() {
        ThemeStore.setSelectedId(context, Themes.AUTO_ID)

        composeRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ThemePickerCard(onChanged = {})
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_featured_frost_banner")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("theme_featured_frost_apply")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(Themes.WINTER_FROST_ID, ThemeStore.selectedId(context))
        assertTrue(EmoBrainHub.isVictoryCheerActive())
        assertTrue(
            composeRule.onAllNodesWithTag("winter_frost_card_overlay")
                .fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    fun `hero companion card renders frosted winter overlay when Frost Wonderland is active`() {
        ThemeStore.setSelectedId(context, Themes.WINTER_FROST_ID)

        composeRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    HomeTabContent(
                        isBn = false,
                        appearance = AppAppearanceState(activeThemeId = Themes.WINTER_FROST_ID),
                        imeStatus = ImeStatus.ACTIVE,
                        assistantRunning = false,
                        assistantReady = true,
                        micGranted = true,
                        numRow = false,
                        bnDigits = true,
                        themeVersion = 1,
                        onMicPermissionResult = {},
                        onThemeVersionBump = {},
                        onNavigateToThemes = {},
                        onShowSnackbar = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hero_companion_card").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithTag("winter_frost_card_overlay")
                .fetchSemanticsNodes().isNotEmpty()
        )
    }
}
