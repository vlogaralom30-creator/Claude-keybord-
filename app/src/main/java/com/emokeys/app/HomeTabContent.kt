package com.emokeys.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.emokeys.app.robot.EmoBrainHub
import com.emokeys.app.robot.EmoLearningStore
import com.emokeys.app.robot.EmoSoundSynth
import com.emokeys.app.robot.EmoTone
import com.emokeys.app.robot.FaceId
import com.emokeys.app.robot.RobotBodyMove
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.AppThemePalettes

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeTabContent(
  isBn: Boolean,
  appearance: AppAppearanceState,
  imeStatus: ImeStatus,
  assistantRunning: Boolean,
  assistantReady: Boolean,
  micGranted: Boolean,
  numRow: Boolean,
  bnDigits: Boolean,
  themeVersion: Int,
  highlightUpdates: Boolean = false,
  onMicPermissionResult: (Boolean) -> Unit,
  onThemeVersionBump: () -> Unit,
  onNavigateToThemes: () -> Unit,
  onOpenAiThemeStudio: () -> Unit = onNavigateToThemes,
  onShowSnackbar: (String) -> Unit,
) {
  val context = LocalContext.current
  val clipboardManager = LocalClipboardManager.current
  val prefs = remember { context.getSharedPreferences("bk", Context.MODE_PRIVATE) }

  var showEmbeddedKeyboard by rememberSaveable { mutableStateOf(true) }
  var committedText by rememberSaveable { mutableStateOf("") }
  var composingRoman by rememberSaveable { mutableStateOf("") }
  var previewBanglaMode by rememberSaveable { mutableStateOf(prefs.getBoolean("bn", true)) }
  var previewBnLayout by rememberSaveable { mutableStateOf(prefs.getString("bn_layout", "phonetic") ?: "phonetic") }
  var previewSymbolsMode by rememberSaveable { mutableIntStateOf(0) }
  var previewHostMode by rememberSaveable { mutableStateOf(KeyboardHostLayout.HostMode.KEYBOARD) }
  var suggestVersion by remember { mutableIntStateOf(0) }
  var previewGuide by remember { mutableStateOf<Pair<Long, SetupGuidance.SetupGuide>?>(null) }
  var guideSeq by remember { mutableLongStateOf(0L) }

  fun pushPreviewGuide(guide: SetupGuidance.SetupGuide) {
    guideSeq += 1L
    previewGuide = guideSeq to guide
  }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      onMicPermissionResult(granted)
      if (granted) {
        prefs.edit().putBoolean("voice_perm_asked", false).putBoolean("voice_perm_blocked", false).apply()
        SetupGuidance.previewVoiceGuide(context, imeStatus == ImeStatus.ACTIVE)?.let(::pushPreviewGuide)
      } else {
        prefs.edit().putBoolean("voice_perm_asked", true).putBoolean("voice_perm_blocked", true).apply()
        pushPreviewGuide(SetupGuidance.voicePermissionGuide(permanentlyDenied = true))
      }
    }

  val suggestionsRepo = remember { Suggestions(context) }
  val isPreviewAvro = previewBanglaMode && previewBnLayout != "probhat"
  val composingDisplay =
    remember(composingRoman, previewBanglaMode, previewBnLayout) {
      if (composingRoman.isEmpty()) ""
      else if (isPreviewAvro) Phonetic.convert(composingRoman)
      else composingRoman
    }
  val suggestionsList =
    remember(composingRoman, previewBanglaMode, suggestVersion) {
      suggestionsRepo.suggestionsFor(composingRoman, previewBanglaMode)
    }
  val combinedTestText = committedText + composingDisplay

  var phoneticSampleInput by rememberSaveable { mutableStateOf("ami tOmake bhalobashi") }
  val convertedBangla = remember(phoneticSampleInput) { Phonetic.convert(phoneticSampleInput) }
  val copiedMsg = appStr(R.string.copied_snackbar)

  Column(
    verticalArrangement = Arrangement.spacedBy(14.dp),
    modifier = Modifier.fillMaxWidth().testTag("home_tab_content"),
  ) {
    HeroCompanionCard(
      isBn = isBn,
      appearance = appearance,
      imeStatus = imeStatus,
      assistantRunning = assistantRunning,
      assistantReady = assistantReady,
      onThemePillClick = onNavigateToThemes,
    )

    if (Themes.isEmoThemeId(appearance.activeThemeId)) {
      com.emokeys.app.robot.EmoCharacterAbilityCard(
        emoForm = appearance.activeEmoForm,
        isBn = isBn,
        cardTagPrefix = "hub",
      )
    }

    SetupCard(
      isBn = isBn,
      imeStatus = imeStatus,
      onEnableClick = {
        context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
      },
      onSelectClick = {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showInputMethodPicker()
      },
      onOverlayClick = {
        context.startActivity(
          Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
          ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
      },
    )

    WebFeedNewsHubCard(
      isBn = isBn,
      highlightUpdates = highlightUpdates,
      onShowSnackbar = onShowSnackbar,
    )

    ElevatedCard(
      modifier = Modifier.fillMaxWidth(),
      colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
      shape = RoundedCornerShape(22.dp),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SectionTitle(
            icon = Icons.Outlined.TouchApp,
            title = appStr(R.string.section_test),
          )
          TextButton(
            onClick = { showEmbeddedKeyboard = !showEmbeddedKeyboard },
            modifier = Modifier.testTag("toggle_preview_keyboard"),
          ) {
            Text(
              if (showEmbeddedKeyboard) appStr(R.string.hide_preview_keyboard)
              else appStr(R.string.show_preview_keyboard)
            )
          }
        }

        OutlinedTextField(
          value = combinedTestText,
          onValueChange = { newValue ->
            committedText = newValue
            composingRoman = ""
          },
          label = { Text(appStr(R.string.test_field_label)) },
          placeholder = { Text(appStr(R.string.test_field_placeholder)) },
          minLines = 2,
          modifier = Modifier.fillMaxWidth().testTag("ime_test_input"),
          shape = RoundedCornerShape(14.dp),
        )

        if (imeStatus != ImeStatus.ACTIVE) {
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("ime_setup_hint_banner"),
          ) {
            Text(
              text = if (imeStatus == ImeStatus.DISABLED) {
                if (isBn) {
                  "নোট: সব অ্যাপে লিখতে উপরের ১. চালু এবং ২. বেছে নিন ধাপ সম্পন্ন করুন।"
                } else {
                  "Note: Complete steps 1 (Enable) and 2 (Select) above to type in all apps."
                }
              } else {
                if (isBn) {
                  "কিবোর্ড চালু আছে — সব অ্যাপে ব্যবহার করতে '২. কিবোর্ড বেছে নিন' চাপুন।"
                } else {
                  "Keyboard is enabled — tap '2. Select Keyboard' above to activate it everywhere."
                }
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }

        if (showEmbeddedKeyboard) {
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
              sizing = appearance.sizing,
              themeVersion = themeVersion,
              composingText = composingDisplay,
              suggestionsList = suggestionsList,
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
              onShowGuide = ::pushPreviewGuide,
              onHostModeChange = { previewHostMode = it },
              onText = { ch ->
                val single = ch.singleOrNull()
                val isBnWordChar =
                  isPreviewAvro &&
                    previewSymbolsMode == 0 &&
                    single != null &&
                    (single in 'a'..'z' ||
                      single in 'A'..'Z' ||
                      ((single == '^' || single == '`') && composingRoman.isNotEmpty()))
                val isEnWordChar =
                  !previewBanglaMode &&
                    previewSymbolsMode == 0 &&
                    single != null &&
                    (single in 'a'..'z' ||
                      single in 'A'..'Z' ||
                      (single == '\'' && composingRoman.isNotEmpty()))

                if (isBnWordChar || isEnWordChar) {
                  composingRoman += single
                } else {
                  if (composingDisplay.isNotEmpty()) {
                    suggestionsRepo.learn(composingRoman, composingDisplay, previewBanglaMode)
                    committedText += composingDisplay
                    composingRoman = ""
                  }
                  committedText += ch
                  if (ch in setOf(".", "।", "!", "?")) {
                    suggestionsRepo.resetSentenceContext()
                  }
                  suggestVersion++
                }
                ThemeAutoSwitcher.onKeyTyped(context)
                if (ThemeAutoSwitcher.getMode(context) == ThemeAutoSwitcher.Mode.USAGE_FREQUENCY) {
                  onThemeVersionBump()
                }
              },
              onDelete = {
                if (composingRoman.isNotEmpty()) {
                  composingRoman = composingRoman.dropLast(1)
                } else if (committedText.isNotEmpty()) {
                  val after = EmojiRepository.deleteLastGrapheme(committedText)
                  if (!previewBanglaMode && previewSymbolsMode == 0 && committedText.length - after.length == 1) {
                    val trailing =
                      after.takeLastWhile { it in 'a'..'z' || it in 'A'..'Z' || it == '\'' }
                    committedText = after.dropLast(trailing.length)
                    composingRoman = trailing
                  } else {
                    committedText = after
                  }
                }
              },
              onSpace = {
                if (composingDisplay.isNotEmpty()) {
                  suggestionsRepo.learn(composingRoman, composingDisplay, previewBanglaMode)
                  EmoLearningStore.recordWordCommitted(
                    ctx = context,
                    rawWord = composingDisplay,
                    isBangla = previewBanglaMode,
                    viaSuggestion = false,
                  )
                  committedText += composingDisplay
                  composingRoman = ""
                  suggestVersion++
                }
                committedText += " "
                ThemeAutoSwitcher.onKeyTyped(context)
                if (ThemeAutoSwitcher.getMode(context) == ThemeAutoSwitcher.Mode.USAGE_FREQUENCY) {
                  onThemeVersionBump()
                }
              },
              onEnter = {
                if (composingDisplay.isNotEmpty()) {
                  suggestionsRepo.learn(composingRoman, composingDisplay, previewBanglaMode)
                  committedText += composingDisplay
                  composingRoman = ""
                }
                suggestionsRepo.resetSentenceContext()
                suggestVersion++
                committedText += "\n"
                ThemeAutoSwitcher.onKeyTyped(context)
                if (ThemeAutoSwitcher.getMode(context) == ThemeAutoSwitcher.Mode.USAGE_FREQUENCY) {
                  onThemeVersionBump()
                }
              },
              onSwitchLang = {
                if (composingDisplay.isNotEmpty()) {
                  suggestionsRepo.learn(composingRoman, composingDisplay, previewBanglaMode)
                  committedText += composingDisplay
                  composingRoman = ""
                }
                previewHostMode = KeyboardHostLayout.HostMode.KEYBOARD
                previewSymbolsMode = 0
                val nextMode = KeyboardLanguageMode.from(previewBanglaMode, previewBnLayout).next()
                previewBanglaMode = nextMode.isBangla
                if (nextMode.isBangla) {
                  previewBnLayout = nextMode.prefLayoutValue()
                  prefs.edit().putBoolean("bn", true).putString("bn_layout", previewBnLayout).apply()
                } else {
                  prefs.edit().putBoolean("bn", false).apply()
                }
                suggestVersion++
                Toast.makeText(context, nextMode.toastLabel(), Toast.LENGTH_SHORT).show()
              },
              onLayoutToggle = {
                if (composingDisplay.isNotEmpty()) {
                  suggestionsRepo.learn(composingRoman, composingDisplay, previewBanglaMode)
                  committedText += composingDisplay
                  composingRoman = ""
                }
                previewHostMode = KeyboardHostLayout.HostMode.KEYBOARD
                previewSymbolsMode = 0
                val nextMode = when (KeyboardLanguageMode.from(previewBanglaMode, previewBnLayout)) {
                  KeyboardLanguageMode.AVRO -> KeyboardLanguageMode.BANGLA
                  KeyboardLanguageMode.BANGLA -> KeyboardLanguageMode.AVRO
                  KeyboardLanguageMode.ENGLISH -> KeyboardLanguageMode.AVRO
                }
                previewBanglaMode = nextMode.isBangla
                previewBnLayout = nextMode.prefLayoutValue()
                prefs.edit().putBoolean("bn", true).putString("bn_layout", previewBnLayout).apply()
                suggestVersion++
                Toast.makeText(context, nextMode.toastLabel(), Toast.LENGTH_SHORT).show()
              },
              onSymbols = { mode ->
                if (composingDisplay.isNotEmpty()) {
                  suggestionsRepo.learn(composingRoman, composingDisplay, previewBanglaMode)
                  committedText += composingDisplay
                  composingRoman = ""
                  suggestVersion++
                }
                previewHostMode = KeyboardHostLayout.HostMode.KEYBOARD
                previewSymbolsMode = mode
              },
              onComposingTap = {
                if (composingDisplay.isNotEmpty()) {
                  suggestionsRepo.learn(composingRoman, composingDisplay, previewBanglaMode)
                  committedText += composingDisplay
                  composingRoman = ""
                  suggestVersion++
                }
              },
              onSuggestionTap = { word ->
                suggestionsRepo.learn(composingRoman, word, previewBanglaMode)
                EmoLearningStore.recordWordCommitted(
                  ctx = context,
                  rawWord = word,
                  isBangla = previewBanglaMode,
                  viaSuggestion = true,
                )
                composingRoman = ""
                committedText += "$word "
                suggestVersion++
              },
              onSuggestionLongPress = { word ->
                val removed = suggestionsRepo.forget(word, previewBanglaMode)
                if (removed) {
                  suggestVersion++
                  val msg = if (isBn) "“$word” সাজেশন তালিকা থেকে সরানো হয়েছে" else "Removed “$word” from suggestions"
                  Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                } else {
                  val msg = if (isBn) "ডিফল্ট শব্দ মুছে ফেলা যায় না" else "Default dictionary words cannot be removed"
                  Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
              },
              onSnippet = { snippet ->
                if (composingDisplay.isNotEmpty()) {
                  committedText += composingDisplay
                  composingRoman = ""
                }
                if (EmoLearningStore.extractEmojis(snippet).isNotEmpty()) {
                  EmoLearningStore.recordEmojiUsed(context, snippet)
                }
                committedText += snippet
                suggestVersion++
              },
              onEmojiToggle = {
                if (composingDisplay.isNotEmpty()) {
                  committedText += composingDisplay
                  composingRoman = ""
                }
                previewHostMode =
                  if (previewHostMode == KeyboardHostLayout.HostMode.EMOJI) KeyboardHostLayout.HostMode.KEYBOARD
                  else KeyboardHostLayout.HostMode.EMOJI
              },
              onNotepad = {
                if (composingDisplay.isNotEmpty()) {
                  committedText += composingDisplay
                  composingRoman = ""
                }
                previewHostMode =
                  if (previewHostMode == KeyboardHostLayout.HostMode.CLIPBOARD) KeyboardHostLayout.HostMode.KEYBOARD
                  else KeyboardHostLayout.HostMode.CLIPBOARD
              },
              onTranslate = {
                val target = if (composingDisplay.isNotEmpty()) composingDisplay else committedText.trim()
                if (target.isEmpty()) {
                  pushPreviewGuide(SetupGuidance.translateEmptyGuide())
                } else {
                  val (from, to) = Translator.autoDirection(target)
                  Translator.translateEx(target, from, to) { outcome ->
                    when (outcome) {
                      is Translator.Outcome.Ok -> {
                        if (composingDisplay.isNotEmpty()) {
                          composingRoman = ""
                          committedText += "${outcome.text} "
                        } else {
                          committedText = outcome.text
                        }
                      }
                      is Translator.Outcome.Fail -> pushPreviewGuide(SetupGuidance.translateFailGuide(outcome))
                    }
                  }
                }
              },
              onVoice = {
                if (!micGranted) {
                  val blocked = prefs.getBoolean("voice_perm_blocked", false)
                  pushPreviewGuide(SetupGuidance.voicePermissionGuide(blocked))
                } else {
                  SetupGuidance.previewVoiceGuide(context, imeStatus == ImeStatus.ACTIVE)?.let(::pushPreviewGuide)
                }
              },
              onAssistant = {
                val guide = SetupGuidance.assistantGuide(context)
                if (guide != null) {
                  pushPreviewGuide(guide)
                } else {
                  AssistantListenerService.setPaused(false)
                  AssistantListenerService.triggerPtt(context)
                  EmoBrainHub.onListeningStarted(isPtt = true)
                  Toast.makeText(
                    context,
                    if (isBn) "🤖 ইমো শুনছে — বলুন" else "🤖 EMO is listening — speak now",
                    Toast.LENGTH_SHORT
                  ).show()
                }
              },
              onAiThemeStudio = onOpenAiThemeStudio,
            )
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        Text(
          text = appStr(R.string.phonetic_preview_title),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        OutlinedTextField(
          value = phoneticSampleInput,
          onValueChange = { phoneticSampleInput = it },
          placeholder = { Text(appStr(R.string.phonetic_preview_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("phonetic_preview_input"),
          shape = RoundedCornerShape(14.dp),
        )
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = convertedBangla.ifEmpty { "—" },
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.weight(1f).testTag("phonetic_converted_output"),
            )
            IconButton(
              onClick = {
                if (convertedBangla.isNotEmpty()) {
                  clipboardManager.setText(AnnotatedString(convertedBangla))
                  onShowSnackbar(copiedMsg)
                }
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("copy_bangla_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = appStr(R.string.cd_copy_icon),
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          listOf("ami", "bangla", "sOnar", "kkhomota", "tOmake", "bhalobashi").forEach { sample ->
            AssistChip(
              onClick = { phoneticSampleInput = sample },
              label = { Text(sample) },
              modifier = Modifier.testTag("sample_chip_$sample"),
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(4.dp))
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroCompanionCard(
  isBn: Boolean,
  appearance: AppAppearanceState,
  imeStatus: ImeStatus,
  assistantRunning: Boolean,
  assistantReady: Boolean,
  onThemePillClick: () -> Unit,
) {
  val ctx = LocalContext.current
  val palette = AppThemePalettes.paletteFor(
    themeId = appearance.activeThemeId,
    emoForm = appearance.activeEmoForm,
    syncWithEmo = appearance.syncAppColorWithEmo,
  )
  val gradient = Brush.linearGradient(colors = listOf(palette.heroStart, palette.heroEnd))
  val statusText = when (imeStatus) {
    ImeStatus.ACTIVE -> appStr(R.string.status_active)
    ImeStatus.ENABLED_ONLY -> appStr(R.string.status_enabled)
    ImeStatus.DISABLED -> appStr(R.string.status_disabled)
  }
  val assistantText = when {
    assistantRunning -> appStr(R.string.assistant_badge_listening)
    assistantReady -> appStr(R.string.assistant_badge_ready)
    else -> appStr(R.string.assistant_badge_setup)
  }

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(24.dp))
      .background(gradient)
      .testTag("hero_companion_card"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(18.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Surface(
        color = Color.White.copy(alpha = 0.18f),
        shape = CircleShape,
        modifier = Modifier.size(72.dp),
      ) {
        LiveEmoCompanionAvatar(
          emoForm = appearance.activeEmoForm,
          move = RobotBodyMove.IDLE,
          face = FaceId.BEAMING,
          modifier = Modifier.size(72.dp).padding(4.dp).testTag("hero_live_emo_avatar"),
          onTap = {
            EmoBrainHub.triggerTapHop()
            if (AssistantPrefs.emoVoiceSfxEnabled(ctx)) {
              EmoSoundSynth.play(EmoTone.CUTE_GIGGLE)
            }
          },
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = appStr(R.string.app_name),
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = Color.White,
        )
        Text(
          text = appStr(R.string.hero_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = Color.White.copy(alpha = 0.90f),
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            color = Color.White.copy(alpha = 0.20f),
            shape = CircleShape,
            modifier = Modifier.testTag("ime_status_badge"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = if (imeStatus == ImeStatus.ACTIVE) Icons.Filled.CheckCircle else Icons.Filled.Keyboard,
                contentDescription = appStr(R.string.cd_status_icon),
                tint = Color.White,
                modifier = Modifier.size(13.dp),
              )
              Text(text = statusText, style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
          }
          Surface(
            color = Color.White.copy(alpha = 0.20f),
            shape = CircleShape,
            modifier = Modifier.testTag("assistant_status_badge"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(Icons.Filled.SmartToy, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
              Text(text = assistantText, style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
          }
          Surface(
            onClick = onThemePillClick,
            color = Color.White.copy(alpha = 0.24f),
            shape = CircleShape,
            modifier = Modifier.testTag("hero_active_emo_pill"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(Icons.Filled.Palette, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
              Text(
                text = "${appearance.activeEmoForm.badge} ${appearance.activeEmoForm.label(isBn)}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }
    }
    if (Themes.isWinterFrostThemeId(appearance.activeThemeId)) {
      WinterFrostCardOverlay(
        darkCard = true,
        cornerRadius = 24.dp,
        modifier = Modifier.matchParentSize(),
      )
    }
  }
}

@Composable
private fun SetupCard(
  isBn: Boolean,
  imeStatus: ImeStatus,
  onEnableClick: () -> Unit,
  onSelectClick: () -> Unit,
  onOverlayClick: () -> Unit,
) {
  val context = LocalContext.current
  val hasOverlay = AssistantSetup.canOverlay(context)

  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("setup_card"),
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
        SectionTitle(
          icon = Icons.Filled.Settings,
          title = appStr(R.string.setup_title),
        )
        Surface(
          color = if (imeStatus == ImeStatus.ACTIVE) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
          shape = RoundedCornerShape(99.dp),
        ) {
          Text(
            text = when (imeStatus) {
              ImeStatus.ACTIVE -> if (isBn) "চালু ও সক্রিয়" else "Active"
              ImeStatus.ENABLED_ONLY -> if (isBn) "সক্রিয় করুন" else "Select Next"
              ImeStatus.DISABLED -> if (isBn) "ধাপ ১ বাকি" else "Step 1 Needed"
            },
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }
      Text(
        text = appStr(R.string.setup_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = if (isBn) "• মূল কিবোর্ড: EMO Keys (v${BuildConfig.VERSION_NAME}) — বাংলা ও ইংরেজি ফোনেটিক"
            else "• Keyboard: EMO Keys (v${BuildConfig.VERSION_NAME}) — Bangla Phonetic & English",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
          )
          Text(
            text = if (isBn) "• নিরাপত্তা: ১০০% অন-ডিভাইস টাইপিং, পাসওয়ার্ড ফিল্ড সুরক্ষিত ও কোনো ক্লাউড লগ নেই"
            else "• Safety: 100% on-device typing, password-safe mode, and zero cloud keylogging",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onEnableClick,
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("enable_keyboard_button"),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
        ) {
          Text(appStr(R.string.btn_enable_keyboard), maxLines = 1)
        }
        FilledTonalButton(
          onClick = onSelectClick,
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("select_keyboard_button"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Text(appStr(R.string.btn_select_keyboard), maxLines = 1)
        }
      }
      if (!hasOverlay) {
        FilledTonalButton(
          onClick = onOverlayClick,
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("home_grant_overlay_button"),
          shape = RoundedCornerShape(12.dp),
        ) {
          Text(
            if (isBn) "🐾 ওভারলে অনুমতি দিন (ইমো স্ক্রিনে ঘোরার জন্য)"
            else "🐾 Allow Display Over Apps (for EMO Screen Roaming)"
          )
        }
      }
    }
  }
}
