package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.emokeys.app.AppAppearancePrefs
import com.emokeys.app.Themes
import com.emokeys.app.robot.EmoForm

/**
 * Curated airy light-mode Material 3 ColorScheme specs harmonized to Soft Light Purple
 * and each active EMO / colorful keyboard theme.
 */
data class AppPaletteSpec(
  val primary: Color,
  val onPrimary: Color = Color.White,
  val primaryContainer: Color,
  val onPrimaryContainer: Color,
  val secondary: Color,
  val secondaryContainer: Color,
  val onSecondaryContainer: Color,
  val tertiary: Color,
  val background: Color,
  val surfaceCard: Color = Color.White,
  val surfaceContainer: Color,
  val surfaceContainerHigh: Color,
  val outline: Color,
  val outlineVariant: Color,
  val onSurface: Color = SoftPurpleInk,
  val onSurfaceVariant: Color = SoftPurpleMutedInk,
  val heroStart: Color,
  val heroEnd: Color,
)

object AppThemePalettes {
  val softLightPurple =
    AppPaletteSpec(
      primary = SoftPurplePrimary,
      primaryContainer = SoftPurpleContainer,
      onPrimaryContainer = SoftPurpleOnContainer,
      secondary = SoftPurpleSecondary,
      secondaryContainer = SoftPurpleSecondaryContainer,
      onSecondaryContainer = SoftPurpleOnSecondaryContainer,
      tertiary = SoftPurpleTertiary,
      background = SoftPurpleBackground,
      surfaceContainer = SoftPurpleSurfaceContainer,
      surfaceContainerHigh = SoftPurpleSurfaceHigh,
      outline = SoftPurpleOutline,
      outlineVariant = SoftPurpleOutlineVariant,
      heroStart = Color(0xFF6B46E5),
      heroEnd = Color(0xFF9C7AF7),
    )

  private val blueEmoLight =
    AppPaletteSpec(
      primary = Color(0xFF007EA7),
      primaryContainer = Color(0xFFD8F3FF),
      onPrimaryContainer = Color(0xFF002736),
      secondary = Color(0xFF289DC4),
      secondaryContainer = Color(0xFFE7F7FF),
      onSecondaryContainer = Color(0xFF073142),
      tertiary = Color(0xFF6D5CE7),
      background = Color(0xFFF3FAFF),
      surfaceContainer = Color(0xFFE7F4FC),
      surfaceContainerHigh = Color(0xFFD9EEFA),
      outline = Color(0xFFBCE1F4),
      outlineVariant = Color(0xFFD8EFFA),
      onSurface = Color(0xFF102533),
      onSurfaceVariant = Color(0xFF476478),
      heroStart = Color(0xFF06739E),
      heroEnd = Color(0xFF2CB5E8),
    )

  private val slimeCloudieLight =
    AppPaletteSpec(
      primary = Color(0xFF1B7AD9),
      primaryContainer = Color(0xFFDCF0FF),
      onPrimaryContainer = Color(0xFF072B54),
      secondary = Color(0xFF4AA0F2),
      secondaryContainer = Color(0xFFEBF6FF),
      onSecondaryContainer = Color(0xFF113966),
      tertiary = Color(0xFF7B61FF),
      background = Color(0xFFF2F8FF),
      surfaceContainer = Color(0xFFE8F3FF),
      surfaceContainerHigh = Color(0xFFD9ECFF),
      outline = Color(0xFFBFE0FF),
      outlineVariant = Color(0xFFD9EDFF),
      onSurface = Color(0xFF10243C),
      onSurfaceVariant = Color(0xFF496484),
      heroStart = Color(0xFF1D74D2),
      heroEnd = Color(0xFF63B9FF),
    )

  private val numiVioletLight =
    AppPaletteSpec(
      primary = Color(0xFF673DE6),
      primaryContainer = Color(0xFFEAE1FF),
      onPrimaryContainer = Color(0xFF240F66),
      secondary = Color(0xFF8B63F7),
      secondaryContainer = Color(0xFFF3EDFF),
      onSecondaryContainer = Color(0xFF331D73),
      tertiary = Color(0xFFE0599C),
      background = Color(0xFFF7F3FF),
      surfaceContainer = Color(0xFFF0E9FF),
      surfaceContainerHigh = Color(0xFFE6DCFF),
      outline = Color(0xFFD5C4FF),
      outlineVariant = Color(0xFFE8DEFF),
      onSurface = Color(0xFF1D1536),
      onSurfaceVariant = Color(0xFF5D5082),
      heroStart = Color(0xFF5C34DC),
      heroEnd = Color(0xFFA27BFF),
    )

  private val evePearlLight =
    AppPaletteSpec(
      primary = Color(0xFF088395),
      primaryContainer = Color(0xFFD6F7FA),
      onPrimaryContainer = Color(0xFF042B33),
      secondary = Color(0xFF379CA8),
      secondaryContainer = Color(0xFFE7FAFC),
      onSecondaryContainer = Color(0xFF0D3840),
      tertiary = Color(0xFF6A5AE0),
      background = Color(0xFFF4FBFD),
      surfaceContainer = Color(0xFFEAF6F8),
      surfaceContainerHigh = Color(0xFFDCEFF2),
      outline = Color(0xFFC0E3E8),
      outlineVariant = Color(0xFFDCF0F3),
      onSurface = Color(0xFF12262B),
      onSurfaceVariant = Color(0xFF4B646B),
      heroStart = Color(0xFF0D768A),
      heroEnd = Color(0xFF38C7D9),
    )

  private val zukiFoxLight =
    AppPaletteSpec(
      primary = Color(0xFFD95814),
      primaryContainer = Color(0xFFFFE4D4),
      onPrimaryContainer = Color(0xFF4A1902),
      secondary = Color(0xFFED7C3A),
      secondaryContainer = Color(0xFFFFEFE6),
      onSecondaryContainer = Color(0xFF592307),
      tertiary = Color(0xFF8E4CE0),
      background = Color(0xFFFFF8F4),
      surfaceContainer = Color(0xFFFFEFE6),
      surfaceContainerHigh = Color(0xFFFFE3D4),
      outline = Color(0xFFF8CCB4),
      outlineVariant = Color(0xFFFCE2D4),
      onSurface = Color(0xFF2D1910),
      onSurfaceVariant = Color(0xFF6E5142),
      heroStart = Color(0xFFD45211),
      heroEnd = Color(0xFFFF8F47),
    )

  private val sakuraLight =
    AppPaletteSpec(
      primary = Color(0xFFC93E74),
      primaryContainer = Color(0xFFFFE0EC),
      onPrimaryContainer = Color(0xFF4A0C26),
      secondary = Color(0xFFE36898),
      secondaryContainer = Color(0xFFFFEDF4),
      onSecondaryContainer = Color(0xFF5A1A34),
      tertiary = Color(0xFF7B57E0),
      background = Color(0xFFFFF6F9),
      surfaceContainer = Color(0xFFFFECF3),
      surfaceContainerHigh = Color(0xFFFFDFEB),
      outline = Color(0xFFF7C7D9),
      outlineVariant = Color(0xFFFBE0EA),
      onSurface = Color(0xFF2E1621),
      onSurfaceVariant = Color(0xFF704E5C),
      heroStart = Color(0xFFC83C73),
      heroEnd = Color(0xFFF47BA8),
    )

  private val mintForestLight =
    AppPaletteSpec(
      primary = Color(0xFF147D5B),
      primaryContainer = Color(0xFFD5F5E9),
      onPrimaryContainer = Color(0xFF062C20),
      secondary = Color(0xFF379E7B),
      secondaryContainer = Color(0xFFE8FAF3),
      onSecondaryContainer = Color(0xFF0D3A2B),
      tertiary = Color(0xFF6F4CE0),
      background = Color(0xFFF3FBF7),
      surfaceContainer = Color(0xFFE8F6EF),
      surfaceContainerHigh = Color(0xFFD9EFE4),
      outline = Color(0xFFBBE3D0),
      outlineVariant = Color(0xFFD8EFE4),
      onSurface = Color(0xFF12281F),
      onSurfaceVariant = Color(0xFF49685B),
      heroStart = Color(0xFF127A58),
      heroEnd = Color(0xFF42B88C),
    )

  private val bijoy16DecLight =
    AppPaletteSpec(
      primary = Color(0xFF006A4E),
      primaryContainer = Color(0xFFD0F5E6),
      onPrimaryContainer = Color(0xFF02291D),
      secondary = Color(0xFFF42A41),
      secondaryContainer = Color(0xFFFFDFE3),
      onSecondaryContainer = Color(0xFF540511),
      tertiary = Color(0xFF15996F),
      background = Color(0xFFF2FAF6),
      surfaceContainer = Color(0xFFE5F4EC),
      surfaceContainerHigh = Color(0xFFD5ECE0),
      outline = Color(0xFFAAD7C1),
      outlineVariant = Color(0xFFCDE9DA),
      onSurface = Color(0xFF0D261C),
      onSurfaceVariant = Color(0xFF3E6252),
      heroStart = Color(0xFF014D37),
      heroEnd = Color(0xFF9C192B),
    )

  private val ekushey21FebLight =
    AppPaletteSpec(
      primary = Color(0xFF1F2937),
      primaryContainer = Color(0xFFE5E9F0),
      onPrimaryContainer = Color(0xFF0D1118),
      secondary = Color(0xFFD32F2F),
      secondaryContainer = Color(0xFFFFE3E5),
      onSecondaryContainer = Color(0xFF5C0A0F),
      tertiary = Color(0xFF526075),
      background = Color(0xFFF7F8FA),
      surfaceContainer = Color(0xFFECEFF4),
      surfaceContainerHigh = Color(0xFFE1E6EE),
      outline = Color(0xFFC5CDD8),
      outlineVariant = Color(0xFFD8DFE8),
      onSurface = Color(0xFF121620),
      onSurfaceVariant = Color(0xFF4C566A),
      heroStart = Color(0xFF141824),
      heroEnd = Color(0xFFB71C1C),
    )

  private val boishakhLight =
    AppPaletteSpec(
      primary = Color(0xFFB71C1C),
      primaryContainer = Color(0xFFFFE2E0),
      onPrimaryContainer = Color(0xFF4B0707),
      secondary = Color(0xFFE68900),
      secondaryContainer = Color(0xFFFFF0D4),
      onSecondaryContainer = Color(0xFF4A2B00),
      tertiary = Color(0xFFD84315),
      background = Color(0xFFFFF8F2),
      surfaceContainer = Color(0xFFFFEFE2),
      surfaceContainerHigh = Color(0xFFFFE2CE),
      outline = Color(0xFFF2C6A7),
      outlineVariant = Color(0xFFF7DACA),
      onSurface = Color(0xFF2D100C),
      onSurfaceVariant = Color(0xFF70423B),
      heroStart = Color(0xFF9E111B),
      heroEnd = Color(0xFFE68A00),
    )

  private val eidSapphireGoldLight =
    AppPaletteSpec(
      primary = Color(0xFF0D3B66),
      primaryContainer = Color(0xFFD9ECFF),
      onPrimaryContainer = Color(0xFF051C33),
      secondary = Color(0xFFD49200),
      secondaryContainer = Color(0xFFFFF2CF),
      onSecondaryContainer = Color(0xFF3E2900),
      tertiary = Color(0xFF117A65),
      background = Color(0xFFF4F8FC),
      surfaceContainer = Color(0xFFE8EFF7),
      surfaceContainerHigh = Color(0xFFDCE7F3),
      outline = Color(0xFFB8CBE0),
      outlineVariant = Color(0xFFD2DFED),
      onSurface = Color(0xFF0E1D2E),
      onSurfaceVariant = Color(0xFF475C75),
      heroStart = Color(0xFF08203E),
      heroEnd = Color(0xFFD49200),
    )

  private val sharodiyoPujaLight =
    AppPaletteSpec(
      primary = Color(0xFF9E1B32),
      primaryContainer = Color(0xFFFFE1E7),
      onPrimaryContainer = Color(0xFF410612),
      secondary = Color(0xFFE65100),
      secondaryContainer = Color(0xFFFFEAD6),
      onSecondaryContainer = Color(0xFF4A1900),
      tertiary = Color(0xFFF9A825),
      background = Color(0xFFFFF7F4),
      surfaceContainer = Color(0xFFFFECE6),
      surfaceContainerHigh = Color(0xFFFFDDD4),
      outline = Color(0xFFF0C1B8),
      outlineVariant = Color(0xFFF7D7D0),
      onSurface = Color(0xFF2B1016),
      onSurfaceVariant = Color(0xFF6B424B),
      heroStart = Color(0xFF7B1025),
      heroEnd = Color(0xFFE65100),
    )

  private val nobannoAmberLight =
    AppPaletteSpec(
      primary = Color(0xFF4E6E15),
      primaryContainer = Color(0xFFE3F2C6),
      onPrimaryContainer = Color(0xFF1A2804),
      secondary = Color(0xFFD99000),
      secondaryContainer = Color(0xFFFFF1CE),
      onSecondaryContainer = Color(0xFF402800),
      tertiary = Color(0xFF2E7D32),
      background = Color(0xFFF8FBF0),
      surfaceContainer = Color(0xFFEFF5DF),
      surfaceContainerHigh = Color(0xFFE4EECA),
      outline = Color(0xFFC8D9A3),
      outlineVariant = Color(0xFFDAE7BE),
      onSurface = Color(0xFF1D260E),
      onSurfaceVariant = Color(0xFF52613A),
      heroStart = Color(0xFF2C4209),
      heroEnd = Color(0xFFC88200),
    )

  private val hyperNova2027Light =
    AppPaletteSpec(
      primary = Color(0xFF1A35B5),
      primaryContainer = Color(0xFFDDE5FF),
      onPrimaryContainer = Color(0xFF06114B),
      secondary = Color(0xFF0095B6),
      secondaryContainer = Color(0xFFD6F7FF),
      onSecondaryContainer = Color(0xFF002E3A),
      tertiary = Color(0xFFD99400),
      background = Color(0xFFF3F6FF),
      surfaceContainer = Color(0xFFE7EEFE),
      surfaceContainerHigh = Color(0xFFD9E4FC),
      outline = Color(0xFFB5C7F2),
      outlineVariant = Color(0xFFD3DFFA),
      onSurface = Color(0xFF0D1433),
      onSurfaceVariant = Color(0xFF43507A),
      heroStart = Color(0xFF0E1B5E),
      heroEnd = Color(0xFF00B4D8),
    )

  private val frostWinterLight =
    AppPaletteSpec(
      primary = Color(0xFF1D5B88),
      primaryContainer = Color(0xFFD7EEFF),
      onPrimaryContainer = Color(0xFF06253C),
      secondary = Color(0xFF0E8AA8),
      secondaryContainer = Color(0xFFD9F7FF),
      onSecondaryContainer = Color(0xFF03303D),
      tertiary = Color(0xFFD9822B),
      background = Color(0xFFF2F8FD),
      surfaceContainer = Color(0xFFE7F1FA),
      surfaceContainerHigh = Color(0xFFD9E8F6),
      outline = Color(0xFFB5D0E6),
      outlineVariant = Color(0xFFD4E6F5),
      onSurface = Color(0xFF0E2133),
      onSurfaceVariant = Color(0xFF47647D),
      heroStart = Color(0xFF1A314A),
      heroEnd = Color(0xFF396B91),
    )

  fun paletteFor(themeId: String, emoForm: EmoForm, syncWithEmo: Boolean): AppPaletteSpec {
    if (!syncWithEmo) return softLightPurple
    if (Themes.isEmoThemeId(themeId)) {
      return when (emoForm) {
        EmoForm.PURPLE_BODY -> softLightPurple
        EmoForm.GHOSTIE_PUFF -> softLightPurple.copy(
          primary = Color(0xFF7B4DFF),
          heroStart = Color(0xFF7244F5),
          heroEnd = Color(0xFFB394FF),
        )
        EmoForm.NUMI_ORB -> numiVioletLight
        EmoForm.BLUE_BODY, EmoForm.OLD_FACE -> blueEmoLight
        EmoForm.SLIME_V4, EmoForm.CLOUDIE_SKY -> slimeCloudieLight
        EmoForm.EVE_PEARL -> evePearlLight
        EmoForm.ZUKI_FOX -> zukiFoxLight
      }
    }
    return when (themeId) {
      Themes.WINTER_FROST_ID -> frostWinterLight
      Themes.NOVA_2027_ID -> hyperNova2027Light
      Themes.BANGLADESH_16DEC_ID, Themes.BD_26MAR_ID -> bijoy16DecLight
      Themes.BD_21FEB_ID -> ekushey21FebLight
      Themes.BD_BOISHAKH_ID -> boishakhLight
      Themes.BD_EID_ID -> eidSapphireGoldLight
      Themes.BD_PUJA_ID -> sharodiyoPujaLight
      Themes.BD_NOBANNO_ID -> nobannoAmberLight
      "sakura" -> sakuraLight
      "forest_night", "mint_dark", "grass_blocks" -> mintForestLight
      "ocean_glass", "aurora_light", "glass_frost", "teal_noir" -> slimeCloudieLight
      "sunset_glass", "warm_clay" -> zukiFoxLight
      "violet_ink", "neon_cyber" -> numiVioletLight
      else -> softLightPurple
    }
  }
}

private val DarkColorScheme =
  darkColorScheme(
    primary = SoftPurplePrimaryDark,
    onPrimary = Color(0xFF210E52),
    primaryContainer = SoftPurpleDarkContainer,
    onPrimaryContainer = SoftPurpleContainer,
    secondary = Color(0xFFB7A6FF),
    onSecondary = Color(0xFF24174F),
    secondaryContainer = Color(0xFF332A52),
    onSecondaryContainer = SoftPurpleSecondaryContainer,
    tertiary = Color(0xFFF49AC6),
    background = SoftPurpleDarkBg,
    surface = SoftPurpleDarkBg,
    surfaceContainerLow = SoftPurpleDarkCard,
    surfaceContainer = SoftPurpleDarkContainer,
    onBackground = Color(0xFFEBE6FA),
    onSurface = Color(0xFFEBE6FA),
  )

@Composable
private fun animatedPaletteScheme(spec: AppPaletteSpec): ColorScheme {
  val animSpec = tween<Color>(durationMillis = 360)
  val primary by animateColorAsState(spec.primary, animSpec, label = "theme_primary")
  val onPrimary by animateColorAsState(spec.onPrimary, animSpec, label = "theme_onPrimary")
  val primaryContainer by animateColorAsState(spec.primaryContainer, animSpec, label = "theme_pContainer")
  val onPrimaryContainer by animateColorAsState(spec.onPrimaryContainer, animSpec, label = "theme_onPContainer")
  val secondary by animateColorAsState(spec.secondary, animSpec, label = "theme_secondary")
  val secondaryContainer by animateColorAsState(spec.secondaryContainer, animSpec, label = "theme_sContainer")
  val onSecondaryContainer by animateColorAsState(spec.onSecondaryContainer, animSpec, label = "theme_onSContainer")
  val tertiary by animateColorAsState(spec.tertiary, animSpec, label = "theme_tertiary")
  val background by animateColorAsState(spec.background, animSpec, label = "theme_bg")
  val surfaceCard by animateColorAsState(spec.surfaceCard, animSpec, label = "theme_card")
  val surfaceContainer by animateColorAsState(spec.surfaceContainer, animSpec, label = "theme_sc")
  val surfaceContainerHigh by animateColorAsState(spec.surfaceContainerHigh, animSpec, label = "theme_sch")
  val outline by animateColorAsState(spec.outline, animSpec, label = "theme_outline")
  val outlineVariant by animateColorAsState(spec.outlineVariant, animSpec, label = "theme_outlineV")
  val onSurface by animateColorAsState(spec.onSurface, animSpec, label = "theme_onSurface")
  val onSurfaceVariant by animateColorAsState(spec.onSurfaceVariant, animSpec, label = "theme_onSurfaceV")

  return lightColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    secondary = secondary,
    onSecondary = Color.White,
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = onSecondaryContainer,
    tertiary = tertiary,
    onTertiary = Color.White,
    background = background,
    onBackground = onSurface,
    surface = background,
    onSurface = onSurface,
    onSurfaceVariant = onSurfaceVariant,
    surfaceVariant = surfaceContainer,
    surfaceContainerLowest = surfaceCard,
    surfaceContainerLow = surfaceCard,
    surfaceContainer = surfaceContainer,
    surfaceContainerHigh = surfaceContainerHigh,
    surfaceContainerHighest = surfaceContainerHigh,
    outline = outline,
    outlineVariant = outlineVariant,
  )
}

@Composable
fun BanglaKeysTheme(
  darkTheme: Boolean = false,
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val context = LocalContext.current
  val appearance by AppAppearancePrefs.state.collectAsState()

  LaunchedEffect(Unit) {
    AppAppearancePrefs.refresh(context)
  }

  val paletteSpec =
    AppThemePalettes.paletteFor(
      themeId = appearance.activeThemeId,
      emoForm = appearance.activeEmoForm,
      syncWithEmo = appearance.syncAppColorWithEmo,
    )

  val colorScheme =
    if (darkTheme) DarkColorScheme else animatedPaletteScheme(paletteSpec)

  ProvideSafeTextToolbar {
    MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
  }
}

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = false,
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  BanglaKeysTheme(darkTheme = darkTheme, dynamicColor = dynamicColor, content = content)
}
