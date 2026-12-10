package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import android.graphics.Bitmap
import android.graphics.Color
import com.emokeys.app.AppAppearanceState
import com.emokeys.app.ImageWallpaperRepository
import com.emokeys.app.ThemePickerCard
import com.emokeys.app.ThemeStore
import com.emokeys.app.Themes
import com.emokeys.app.ThemesTabContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ThemesGridLayoutTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun `theme picker renders themes in a 2-column up-down grid and applies selection`() {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    ThemeStore.setSelectedId(ctx, Themes.AUTO_ID)

    composeRule.setContent {
      MaterialTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          ThemePickerCard(onChanged = {})
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("theme_grid_2col").assertIsDisplayed()

    val first = Themes.all[0]
    val second = Themes.all[1]
    val third = Themes.all[2]

    val b0 = composeRule.onNodeWithTag("theme_card_${first.id}").getUnclippedBoundsInRoot()
    val b1 = composeRule.onNodeWithTag("theme_card_${second.id}").getUnclippedBoundsInRoot()
    val b2 = composeRule.onNodeWithTag("theme_card_${third.id}").getUnclippedBoundsInRoot()

    // First two cards share row 1 (same top, second is to the right of first)
    assertEquals(b0.top.value, b1.top.value, 2f)
    assertTrue("Second card should be in right column", b1.left > b0.right)

    // Third card starts row 2 directly below row 1
    assertTrue("Third card should sit below row 1", b2.top > b0.bottom)
    assertEquals(b0.left.value, b2.left.value, 2f)

    // Tapping a classic theme card in the grid selects it
    composeRule.onNodeWithTag("theme_card_neon_cyber").performScrollTo().performClick()
    composeRule.waitForIdle()
    assertEquals("neon_cyber", ThemeStore.selectedId(ctx))
  }

  @Test
  fun `themes tab renders theme grid first and launcher icons in 2-column grid`() {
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
    val pickerBounds = composeRule.onNodeWithTag("theme_picker_card").getUnclippedBoundsInRoot()
    val liveBounds = composeRule.onNodeWithTag("live_wallpaper_studio_card").getUnclippedBoundsInRoot()
    assertTrue("Theme picker should appear above live wallpaper studio", pickerBounds.top < liveBounds.top)

    composeRule.onNodeWithTag("launcher_icon_variant_default").performScrollTo()
    val icon0 = composeRule.onNodeWithTag("launcher_icon_variant_default").getUnclippedBoundsInRoot()
    val icon1 = composeRule.onNodeWithTag("launcher_icon_variant_purple_body").getUnclippedBoundsInRoot()
    assertEquals(icon0.top.value, icon1.top.value, 2f)
    assertTrue("Second icon tile should sit in right column", icon1.left > icon0.right)
  }

  @Test
  fun `live wallpaper studio switches between live videos and image wallpapers tab`() {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val sampleBmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
    val savedImg = ImageWallpaperRepository.saveDirectBitmap(ctx, sampleBmp, "Neon Sunset")!!
    sampleBmp.recycle()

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
    composeRule.onNodeWithTag("live_wp_tab_image").performScrollTo().performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("image_wp_pick_btn").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("image_wp_grid_2col").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("image_wp_card_${savedImg.id}").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("image_wp_ai_design_btn").performScrollTo().assertIsDisplayed()
  }
}
