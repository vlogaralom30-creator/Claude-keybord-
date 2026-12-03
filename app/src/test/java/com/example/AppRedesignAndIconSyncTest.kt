package com.example

import com.banglakeys.app.AppAppearanceState
import com.banglakeys.app.KeySpacingMode
import com.banglakeys.app.KeyboardSizingPrefs
import com.banglakeys.app.LauncherIconController
import com.banglakeys.app.Themes
import com.banglakeys.app.robot.EmoForm
import com.example.ui.theme.AppThemePalettes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRedesignAndIconSyncTest {

  @Test
  fun `soft light purple default and emo palette sync behave accurately`() {
    val offPalette = AppThemePalettes.paletteFor(
      themeId = Themes.EMO_ZUKI_ID,
      emoForm = EmoForm.ZUKI_FOX,
      syncWithEmo = false,
    )
    assertEquals(AppThemePalettes.softLightPurple, offPalette)

    val zukiPalette = AppThemePalettes.paletteFor(
      themeId = Themes.EMO_ZUKI_ID,
      emoForm = EmoForm.ZUKI_FOX,
      syncWithEmo = true,
    )
    val bluePalette = AppThemePalettes.paletteFor(
      themeId = Themes.EMO_BLUE_ID,
      emoForm = EmoForm.BLUE_BODY,
      syncWithEmo = true,
    )
    val evePalette = AppThemePalettes.paletteFor(
      themeId = Themes.EMO_EVE_ID,
      emoForm = EmoForm.EVE_PEARL,
      syncWithEmo = true,
    )

    assertNotEquals(AppThemePalettes.softLightPurple.primary, zukiPalette.primary)
    assertNotEquals(zukiPalette.primary, bluePalette.primary)
    assertNotEquals(bluePalette.primary, evePalette.primary)
  }

  @Test
  fun `launcher icon controller resolves every EMO variant and manual override`() {
    val systemState = AppAppearanceState(
      syncAppIconWithEmo = true,
      activeThemeId = Themes.AUTO_ID,
      activeEmoForm = EmoForm.PURPLE_BODY,
    )
    assertEquals(LauncherIconController.IconVariant.DEFAULT, LauncherIconController.resolveDesiredVariant(systemState))

    for (form in EmoForm.entries) {
      val state = AppAppearanceState(
        syncAppIconWithEmo = true,
        activeThemeId = Themes.themeIdForEmoForm(form),
        activeEmoForm = form,
      )
      val resolved = LauncherIconController.resolveDesiredVariant(state)
      assertEquals(LauncherIconController.IconVariant.forForm(form), resolved)
      assertNotEquals(LauncherIconController.IconVariant.DEFAULT, resolved)
      assertEquals(form, resolved.form)
    }

    val manualOverride = AppAppearanceState(
      syncAppIconWithEmo = false,
      manualIconKey = LauncherIconController.IconVariant.ZUKI.key,
      activeThemeId = Themes.EMO_CLOUDIE_ID,
      activeEmoForm = EmoForm.CLOUDIE_SKY,
    )
    assertEquals(LauncherIconController.IconVariant.ZUKI, LauncherIconController.resolveDesiredVariant(manualOverride))
  }

  @Test
  fun `key spacing modes and sizing prefs defaults behave deterministically`() {
    val defaults = KeyboardSizingPrefs()
    assertEquals(100, defaults.heightPct)
    assertEquals(100, defaults.keyIconScalePct)
    assertEquals(100, defaults.keyLabelScalePct)
    assertEquals(100, defaults.emoScalePct)
    assertEquals(KeySpacingMode.BALANCED, defaults.spacingMode)

    assertTrue(KeySpacingMode.COMPACT.gapScale < KeySpacingMode.BALANCED.gapScale)
    assertTrue(KeySpacingMode.BALANCED.gapScale < KeySpacingMode.SPACIOUS.gapScale)
    assertEquals(KeySpacingMode.SPACIOUS, KeySpacingMode.fromId("spacious"))
    assertEquals(KeySpacingMode.BALANCED, KeySpacingMode.fromId("unknown"))
  }

  @Test
  fun `launcher icon controller foreground and external picker guards toggle cleanly`() {
    LauncherIconController.resetLifecycleForTest()
    assertTrue(!LauncherIconController.isForegroundActive())
    assertTrue(!LauncherIconController.isExternalPickerActive())

    LauncherIconController.onActivityStarted()
    assertTrue(LauncherIconController.isForegroundActive())

    LauncherIconController.resetLifecycleForTest()
    LauncherIconController.markExternalPickerStarted()
    assertTrue(LauncherIconController.isExternalPickerActive())
    LauncherIconController.markExternalPickerFinished()
    assertTrue(!LauncherIconController.isExternalPickerActive())
  }

  @Test
  fun `text edit and number pad actions and key types are registered`() {
    val actionNames = com.banglakeys.app.KeyboardView.QuickAction.entries.map { it.name }
    assertTrue(actionNames.contains("TEXT_EDIT"))
    assertTrue(actionNames.contains("NUMPAD"))
    assertTrue(actionNames.contains("EMOJI"))
    assertTrue(actionNames.contains("NOTEPAD"))

    val keyTypes = com.banglakeys.app.KeyType.entries.map { it.name }
    assertTrue(keyTypes.containsAll(listOf(
      "EDIT_LEFT", "EDIT_RIGHT", "EDIT_UP", "EDIT_DOWN",
      "EDIT_SELECT", "EDIT_SELECT_ALL", "EDIT_COPY", "EDIT_PASTE",
      "EDIT_HOME", "EDIT_END", "NUMPAD_TOGGLE_DIGITS",
    )))
  }
}
