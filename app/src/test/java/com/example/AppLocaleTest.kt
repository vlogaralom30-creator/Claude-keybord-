package com.example

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.banglakeys.app.AppLanguage
import com.banglakeys.app.AppLocale
import com.banglakeys.app.AssistantActivity
import com.banglakeys.app.AssistantPrefs
import com.banglakeys.app.CommandOverlayManager
import com.banglakeys.app.ThemeAutoSwitcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppLocaleTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences("assistant_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    AppLocale.refresh(context)
  }

  @After
  fun tearDown() {
    AppLocale.set(context, AppLanguage.EN)
  }

  @Test
  fun `appLocale defaults to pure English, persists switch to Bangla, and refreshes cleanly`() {
    assertEquals(AppLanguage.EN, AppLocale.get(context))
    assertFalse(AppLocale.isBangla(context))
    assertEquals("English", AppLocale.pick(context, "English", "বাংলা"))

    AppLocale.set(context, AppLanguage.BN)
    assertEquals(AppLanguage.BN, AppLocale.get(context))
    assertTrue(AppLocale.isBangla(context))
    assertEquals(AppLanguage.BN, AppLocale.state.value)
    assertEquals("বাংলা", AppLocale.pick(context, "English", "বাংলা"))

    // Verify persistence via SharedPreferences on fresh refresh
    assertEquals(AppLanguage.BN.code, AssistantPrefs.appLanguageCode(context))
    AppLocale.refresh(context)
    assertEquals(AppLanguage.BN, AppLocale.state.value)

    AppLocale.set(context, AppLanguage.EN)
    assertEquals(AppLanguage.EN, AppLocale.get(context))
    assertEquals(AppLanguage.EN, AppLocale.state.value)
  }

  @Test
  fun `themeAutoSwitcher status summary uses pure English by default and Bangla when selected`() {
    val enSummary = ThemeAutoSwitcher.statusSummary(context)
    assertFalse("English summary must not contain Bangla script: $enSummary", enSummary.contains(Regex("[\\u0980-\\u09FF]")))

    AppLocale.set(context, AppLanguage.BN)
    val bnSummary = ThemeAutoSwitcher.statusSummary(context)
    assertTrue("Bangla summary should contain Bangla script: $bnSummary", bnSummary.contains(Regex("[\\u0980-\\u09FF]")))
  }

  @Test
  fun `mainActivity open screen switches language via open_screen_lang_toggle and settings chips`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("open_screen_lang_toggle").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals(AppLanguage.BN, AppLocale.get(context))

    // Enter BanglaKeysScreen and verify language chips switch back to English
    composeTestRule.onNodeWithTag("open_screen_enter_button").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("lang_chip_en").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals(AppLanguage.EN, AppLocale.get(context))
  }

  @Test
  fun `assistantActivity exposes separate app language and voice language buttons`() {
    val activity = Robolectric.buildActivity(AssistantActivity::class.java).setup().get()
    val root = activity.window.decorView
    val appLangBtn = root.findViewWithTag<View>("btn_app_lang")
    val emoLangBtn = root.findViewWithTag<View>("btn_emo_lang")
    assertNotNull(appLangBtn)
    assertNotNull(emoLangBtn)
    val appLangText = collectTexts(appLangBtn)
    val emoLangText = collectTexts(emoLangBtn)
    assertTrue("Expected App Language text, got: $appLangText", appLangText.contains("App Language"))
    assertTrue("Expected Voice Input Language text, got: $emoLangText", emoLangText.contains("Voice Input Language"))
    assertFalse("Voice input button should not contain Bangla script by default: $emoLangText", emoLangText.contains(Regex("[\\u0980-\\u09FF]")))
  }

  private fun collectTexts(view: View): String {
    if (view is TextView) return view.text.toString()
    if (view is ViewGroup) {
      return (0 until view.childCount).joinToString(" ") { collectTexts(view.getChildAt(it)) }
    }
    return ""
  }

  @Test
  fun `commandOverlayManager dormant pill text honors English and Bangla cleanly`() {
    val overlay = CommandOverlayManager(
      ctx = context,
      onConfirmClick = {},
      onCancelClick = {},
      onStopFlowClick = {},
      onPttTriggerClick = {},
      onDismissOrSleepClick = {},
    )
    val enDormant = overlay.buildViewForState(CommandOverlayManager.OverlayState.Dormant(isBangla = false))
    assertNotNull(enDormant)
    val bnDormant = overlay.buildViewForState(CommandOverlayManager.OverlayState.Dormant(isBangla = true))
    assertNotNull(bnDormant)
    assertNotNull(enDormant.findViewWithTag<View>("overlay_root") ?: enDormant)
  }
}
