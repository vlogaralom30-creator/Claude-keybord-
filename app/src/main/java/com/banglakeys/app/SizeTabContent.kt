package com.banglakeys.app

import android.Manifest
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.banglakeys.app.robot.EmoBrainHub
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SizeTabContent(
  isBn: Boolean,
  sizing: KeyboardSizingPrefs,
  numRow: Boolean,
  bnDigits: Boolean,
  themeVersion: Int,
  onNumRowChange: (Boolean) -> Unit,
  onBnDigitsChange: (Boolean) -> Unit,
  onThemeVersionBump: () -> Unit,
) {
  val context = LocalContext.current
  val prefs = remember { context.getSharedPreferences("bk", Context.MODE_PRIVATE) }
  var previewBanglaMode by rememberSaveable { mutableStateOf(prefs.getBoolean("bn", true)) }
  var previewBnLayout by rememberSaveable { mutableStateOf(prefs.getString("bn_layout", "phonetic") ?: "phonetic") }
  var previewSymbolsMode by rememberSaveable { mutableStateOf(0) }
  var previewHostMode by rememberSaveable { mutableStateOf(KeyboardHostLayout.HostMode.KEYBOARD) }
  var previewText by rememberSaveable { mutableStateOf("") }
  var previewGuide by remember { mutableStateOf<Pair<Long, SetupGuidance.SetupGuide>?>(null) }
  var guideSeq by remember { mutableLongStateOf(0L) }
  var drawerStyle by remember(themeVersion) { mutableStateOf(AssistantPrefs.toolDrawerStyle(context)) }
  var autoCloseDrawer by remember(themeVersion) { mutableStateOf(AssistantPrefs.toolDrawerAutoClose(context)) }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (!granted) {
        guideSeq += 1L
        previewGuide = guideSeq to SetupGuidance.voicePermissionGuide(permanentlyDenied = true)
      }
    }

  Column(
    verticalArrangement = Arrangement.spacedBy(14.dp),
    modifier = Modifier.fillMaxWidth().testTag("size_tab_content"),
  ) {
    ElevatedCard(
      modifier = Modifier.fillMaxWidth(),
      colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
      shape = RoundedCornerShape(22.dp),
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SectionTitle(
            icon = Icons.Filled.AspectRatio,
            title = if (isBn) "লাইভ সাইজ প্রিভিউ" else "Live Size Preview",
          )
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(99.dp),
          ) {
            Text(
              text = "${sizing.heightPct}% · Icon ${sizing.keyIconScalePct}%",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(16.dp),
          tonalElevation = 2.dp,
          modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)),
        ) {
          EmbeddedKeyboardPreview(
            banglaMode = previewBanglaMode,
            bnLayout = previewBnLayout,
            symbolsMode = previewSymbolsMode,
            hostMode = previewHostMode,
            numRow = numRow,
            bnDigitsPref = bnDigits,
            sizing = sizing,
            themeVersion = themeVersion,
            composingText = previewText,
            suggestionsList = emptyList(),
            previewGuide = previewGuide,
            onDismissGuide = { previewGuide = null },
            onGuideAction = { action ->
              previewGuide = null
              when (action) {
                SetupGuidance.GuideAction.REQUEST_VOICE_PERMISSION ->
                  micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                else -> SetupGuidance.openAction(context, action, fromService = false)
              }
            },
            onShowGuide = { guide ->
              guideSeq += 1L
              previewGuide = guideSeq to guide
            },
            onHostModeChange = { previewHostMode = it },
            onText = { ch -> previewText = (previewText + ch).takeLast(24) },
            onDelete = { previewText = previewText.dropLast(1) },
            onSpace = { previewText = "" },
            onEnter = { previewText = "" },
            onSwitchLang = {
              val nextMode = KeyboardLanguageMode.from(previewBanglaMode, previewBnLayout).next()
              previewBanglaMode = nextMode.isBangla
              if (nextMode.isBangla) previewBnLayout = nextMode.prefLayoutValue()
            },
            onLayoutToggle = {
              previewBanglaMode = true
              previewBnLayout = if (previewBnLayout == "probhat") "phonetic" else "probhat"
            },
            onSymbols = { previewSymbolsMode = it },
            onComposingTap = { previewText = "" },
            onSuggestionTap = {},
            onSuggestionLongPress = {},
            onSnippet = {},
            onEmojiToggle = {
              previewHostMode = if (previewHostMode == KeyboardHostLayout.HostMode.EMOJI) {
                KeyboardHostLayout.HostMode.KEYBOARD
              } else {
                KeyboardHostLayout.HostMode.EMOJI
              }
            },
            onNotepad = {
              previewHostMode = if (previewHostMode == KeyboardHostLayout.HostMode.CLIPBOARD) {
                KeyboardHostLayout.HostMode.KEYBOARD
              } else {
                KeyboardHostLayout.HostMode.CLIPBOARD
              }
            },
            onTranslate = {},
            onVoice = {},
            onAssistant = { EmoBrainHub.triggerTapHop() },
            onToolDrawerStyleChanged = { nextStyle ->
              drawerStyle = nextStyle
              onThemeVersionBump()
            },
          )
        }
      }
    }

    ElevatedCard(
      modifier = Modifier.fillMaxWidth().testTag("size_studio_controls_card"),
      colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
      shape = RoundedCornerShape(22.dp),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (isBn) "কিবোর্ড ও আইকন সাইজ স্টুডিও" else "Keyboard & Icon Size Studio",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          TextButton(
            onClick = {
              AppAppearancePrefs.applySizePreset(
                ctx = context,
                height = 100,
                iconScale = 100,
                labelScale = 100,
                emoScale = 100,
                spacing = KeySpacingMode.BALANCED,
              )
              onThemeVersionBump()
              Toast.makeText(
                context,
                if (isBn) "ডিফল্ট সাইজে ফিরে গেছে" else "Reset to balanced defaults",
                Toast.LENGTH_SHORT
              ).show()
            },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("size_reset_button"),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.size(4.dp))
            Text(if (isBn) "রিসেট" else "Reset")
          }
        }

        Text(
          text = if (isBn) "এক ট্যাপে আরামদায়ক প্রিসেট বেছে নিন:" else "One-Tap Ergonomic Presets:",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          val isCompact = sizing.heightPct <= 90 && sizing.spacingMode == KeySpacingMode.COMPACT
          val isBalanced = sizing.heightPct in 97..103 && sizing.keyIconScalePct in 97..103 && sizing.spacingMode == KeySpacingMode.BALANCED
          val isLarge = sizing.heightPct >= 114 && sizing.keyIconScalePct >= 112

          FilledTonalButton(
            onClick = {
              AppAppearancePrefs.applySizePreset(context, 88, 90, 92, 90, KeySpacingMode.COMPACT)
              onThemeVersionBump()
            },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("size_preset_compact"),
          ) {
            Text(if (isBn) (if (isCompact) "✓ ছোট (এক হাত)" else "ছোট (এক হাত)") else (if (isCompact) "✓ Compact" else "Compact"))
          }
          FilledTonalButton(
            onClick = {
              AppAppearancePrefs.applySizePreset(context, 100, 100, 100, 100, KeySpacingMode.BALANCED)
              onThemeVersionBump()
            },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("size_preset_balanced"),
          ) {
            Text(if (isBn) (if (isBalanced) "✓ সুষম (স্ট্যান্ডার্ড)" else "সুষম (স্ট্যান্ডার্ড)") else (if (isBalanced) "✓ Balanced" else "Balanced"))
          }
          FilledTonalButton(
            onClick = {
              AppAppearancePrefs.applySizePreset(context, 118, 116, 116, 112, KeySpacingMode.SPACIOUS)
              onThemeVersionBump()
            },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("size_preset_large"),
          ) {
            Text(if (isBn) (if (isLarge) "✓ বড় ও আরামদায়ক" else "বড় ও আরামদায়ক") else (if (isLarge) "✓ Comfort Large" else "Comfort Large"))
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
              text = if (isBn) "অতিরিক্ত টুলস ড্রয়ার স্টাইল (^ / v)" else "Extra Tools Drawer Style (^ / v)",
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
            )
            Text(
              text = drawerStyle.desc(isBn),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer,
            shape = RoundedCornerShape(99.dp),
          ) {
            Text(
              text = drawerStyle.shortTag(isBn),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          ToolDrawerStyle.entries.forEach { style ->
            FilterChip(
              selected = drawerStyle == style,
              onClick = {
                drawerStyle = style
                AssistantPrefs.setToolDrawerStyle(context, style)
                onThemeVersionBump()
              },
              label = { Text(style.shortTag(isBn)) },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("drawer_style_${style.id}"),
            )
          }
        }
        PreferenceToggleRow(
          title = if (isBn) "টাইপ করলে ওভারলে ড্রয়ার নিজেই বন্ধ হবে" else "Auto-close overlay drawer while typing",
          subtitle = if (isBn) {
            "বটম শীট বা ফ্লোটিং ডেকে কোনো অক্ষর চাপলে টুলস ড্রয়ার গুটিয়ে যাবে"
          } else {
            "Automatically dismiss bottom sheet or floating deck when you tap a typing key"
          },
          checked = autoCloseDrawer,
          testTag = "toggle_drawer_autoclose",
          onCheckedChange = { checked ->
            autoCloseDrawer = checked
            AssistantPrefs.setToolDrawerAutoClose(context, checked)
            onThemeVersionBump()
          },
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        SizeSliderRow(
          title = appStr(com.example.R.string.pref_height_title),
          valuePct = sizing.heightPct,
          range = AppAppearancePrefs.MIN_HEIGHT.toFloat()..AppAppearancePrefs.MAX_HEIGHT.toFloat(),
          testTag = "height_slider",
          onChange = {
            AppAppearancePrefs.setHeightPct(context, it)
            onThemeVersionBump()
          },
        )

        SizeSliderRow(
          title = if (isBn) "কী ও স্ট্রিপ আইকন সাইজ" else "Key & Strip Icon Size",
          valuePct = sizing.keyIconScalePct,
          range = AppAppearancePrefs.MIN_SCALE.toFloat()..AppAppearancePrefs.MAX_SCALE.toFloat(),
          testTag = "key_icon_scale_slider",
          onChange = {
            AppAppearancePrefs.setKeyIconScalePct(context, it)
            onThemeVersionBump()
          },
        )

        SizeSliderRow(
          title = if (isBn) "কী অক্ষর (ফন্ট) সাইজ" else "Key Label Font Size",
          valuePct = sizing.keyLabelScalePct,
          range = AppAppearancePrefs.MIN_SCALE.toFloat()..AppAppearancePrefs.MAX_SCALE.toFloat(),
          testTag = "key_label_scale_slider",
          onChange = {
            AppAppearancePrefs.setKeyLabelScalePct(context, it)
            onThemeVersionBump()
          },
        )

        SizeSliderRow(
          title = if (isBn) "কিবোর্ড ইমো রোবট সাইজ" else "EMO Companion Scale",
          valuePct = sizing.emoScalePct,
          range = AppAppearancePrefs.MIN_EMO_SCALE.toFloat()..AppAppearancePrefs.MAX_EMO_SCALE.toFloat(),
          testTag = "emo_scale_slider",
          onChange = {
            AppAppearancePrefs.setEmoScalePct(context, it)
            onThemeVersionBump()
          },
        )

        Text(
          text = if (isBn) "বোতামের মাঝের ফাঁকা জায়গা (Key Spacing):" else "Key Spacing:",
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          KeySpacingMode.entries.forEach { mode ->
            FilterChip(
              selected = sizing.spacingMode == mode,
              onClick = {
                AppAppearancePrefs.setKeySpacingMode(context, mode)
                onThemeVersionBump()
              },
              label = { Text(mode.label(isBn)) },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("spacing_mode_${mode.id}"),
            )
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        PreferenceToggleRow(
          title = appStr(com.example.R.string.pref_numrow_title),
          subtitle = appStr(com.example.R.string.pref_numrow_desc),
          checked = numRow,
          testTag = "toggle_numrow",
          onCheckedChange = onNumRowChange,
        )
        PreferenceToggleRow(
          title = appStr(com.example.R.string.pref_bndigits_title),
          subtitle = appStr(com.example.R.string.pref_bndigits_desc),
          checked = bnDigits,
          testTag = "toggle_bndigits",
          onCheckedChange = onBnDigitsChange,
        )
      }
    }

    Spacer(modifier = Modifier.height(4.dp))
  }
}

@Composable
private fun SizeSliderRow(
  title: String,
  valuePct: Int,
  range: ClosedFloatingPointRange<Float>,
  testTag: String,
  onChange: (Int) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
      )
      Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(8.dp),
      ) {
        Text(
          text = "$valuePct%",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }
    Slider(
      value = valuePct.toFloat(),
      onValueChange = { onChange(it.roundToInt()) },
      valueRange = range,
      modifier = Modifier.fillMaxWidth().testTag(testTag),
    )
  }
}
