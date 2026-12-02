package com.banglakeys.app

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.banglakeys.app.robot.EmoLearningActivity
import com.banglakeys.app.robot.EmoLearningStore
import com.example.BuildConfig
import com.example.R
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class ImeStatus {
  ACTIVE,
  ENABLED_ONLY,
  DISABLED,
}

private fun checkImeStatus(context: Context): ImeStatus {
  val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
  val expectedComponent = ComponentName(context, BanglaIME::class.java)
  val isEnabled =
    imm.enabledInputMethodList.any { info ->
      info.component == expectedComponent || info.packageName == context.packageName
    }
  val defaultIme =
    Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
  val isDefault =
    defaultIme == expectedComponent.flattenToShortString() ||
      defaultIme == expectedComponent.flattenToString()

  return when {
    isEnabled && isDefault -> ImeStatus.ACTIVE
    isEnabled -> ImeStatus.ENABLED_ONLY
    else -> ImeStatus.DISABLED
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BanglaKeysScreen(modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val clipboardManager = LocalClipboardManager.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val prefs = remember { context.getSharedPreferences("bk", Context.MODE_PRIVATE) }

  var imeStatus by remember { mutableStateOf(checkImeStatus(context)) }
  var assistantReady by remember { mutableStateOf(AssistantSetup.isReady(context)) }
  var assistantRunning by remember { mutableStateOf(AssistantListenerService.running) }
  var secretContactCount by remember { mutableIntStateOf(SecretConfig.getContacts(context).size) }
  var micGranted by remember { mutableStateOf(AssistantSetup.hasMic(context)) }

  var haptic by remember { mutableStateOf(prefs.getBoolean("haptic", true)) }
  var sound by remember { mutableStateOf(prefs.getBoolean("sound", false)) }
  var fxLevel by remember { mutableIntStateOf(EffectsConfig.chosenLevel(context)) }
  var fxGuardOff by remember { mutableStateOf(EffectsConfig.autoDisabled(context)) }
  var numRow by remember { mutableStateOf(prefs.getBoolean("numrow", false)) }
  var bnDigits by remember { mutableStateOf(prefs.getBoolean("bndigits", true)) }
  var heightPct by remember { mutableIntStateOf(prefs.getInt("height", 100).coerceIn(85, 125)) }
  var themeVersion by remember { mutableIntStateOf(0) }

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
      micGranted = granted
      if (granted) {
        prefs.edit().putBoolean("voice_perm_asked", false).putBoolean("voice_perm_blocked", false).apply()
        SetupGuidance.previewVoiceGuide(context, imeStatus == ImeStatus.ACTIVE)?.let(::pushPreviewGuide)
      } else {
        prefs.edit().putBoolean("voice_perm_asked", true).putBoolean("voice_perm_blocked", true).apply()
        pushPreviewGuide(SetupGuidance.voicePermissionGuide(permanentlyDenied = true))
      }
    }

  val learningSnapshot by EmoLearningStore.state.collectAsState()
  val appLanguage by AppLocale.state.collectAsState()
  val isBn = appLanguage == AppLanguage.BN

  LaunchedEffect(Unit) {
    AppLocale.refresh(context)
    EmoLearningStore.snapshot(context)
  }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    AppLocale.refresh(context)
    imeStatus = checkImeStatus(context)
    assistantReady = AssistantSetup.isReady(context)
    assistantRunning = AssistantListenerService.running
    secretContactCount = SecretConfig.getContacts(context).size
    micGranted = AssistantSetup.hasMic(context)
    fxLevel = EffectsConfig.chosenLevel(context)
    fxGuardOff = EffectsConfig.autoDisabled(context)
    previewBanglaMode = prefs.getBoolean("bn", true)
    previewBnLayout = prefs.getString("bn_layout", "phonetic") ?: "phonetic"
    themeVersion++
    EmoLearningStore.snapshot(context)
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

  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 600.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        HeroHeaderCard(
          imeStatus = imeStatus,
          assistantRunning = assistantRunning,
          assistantReady = assistantReady,
        )

        AppLanguageCard(
          current = appLanguage,
          onSelect = { chosen ->
            AppLocale.setAndRecreate(context as? android.app.Activity, context, chosen)
          },
        )

        ElevatedCard(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
          shape = RoundedCornerShape(20.dp),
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
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("ime_setup_hint_banner"),
              ) {
                Text(
                  text = if (imeStatus == ImeStatus.DISABLED) {
                    if (isBn) {
                      "নোট: সব অ্যাপে লিখতে নিচের 'সিস্টেম কিবোর্ড সেটআপ' থেকে ১. চালু এবং ২. বেছে নিন।"
                    } else {
                      "Note: Complete steps 1 (Enable) and 2 (Select) in System Keyboard Setup below to type in all apps."
                    }
                  } else {
                    if (isBn) {
                      "কিবোর্ড চালু আছে — সব অ্যাপে ব্যবহার করতে নিচের '২. কিবোর্ড বেছে নিন' চাপুন।"
                    } else {
                      "Keyboard is enabled — tap '2. Select Keyboard' below to activate it across all apps."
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
                  heightPct = heightPct,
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
                      themeVersion++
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
                      themeVersion++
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
                      themeVersion++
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
                      prefs.edit()
                        .putBoolean("bn", true)
                        .putString("bn_layout", previewBnLayout)
                        .apply()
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
                    prefs.edit()
                      .putBoolean("bn", true)
                      .putString("bn_layout", previewBnLayout)
                      .apply()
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
                      if (previewHostMode == KeyboardHostLayout.HostMode.EMOJI) {
                        KeyboardHostLayout.HostMode.KEYBOARD
                      } else {
                        KeyboardHostLayout.HostMode.EMOJI
                      }
                  },
                  onNotepad = {
                    if (composingDisplay.isNotEmpty()) {
                      committedText += composingDisplay
                      composingRoman = ""
                    }
                    previewHostMode =
                      if (previewHostMode == KeyboardHostLayout.HostMode.CLIPBOARD) {
                        KeyboardHostLayout.HostMode.KEYBOARD
                      } else {
                        KeyboardHostLayout.HostMode.CLIPBOARD
                      }
                  },
                  onTranslate = {
                    val target =
                      if (composingDisplay.isNotEmpty()) composingDisplay
                      else committedText.trim()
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
                          is Translator.Outcome.Fail ->
                            pushPreviewGuide(SetupGuidance.translateFailGuide(outcome))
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
                      com.banglakeys.app.robot.EmoBrainHub.onListeningStarted(isPtt = true)
                      Toast.makeText(
                        context,
                        if (isBn) "🤖 ইমো শুনছে — বলুন" else "🤖 EMO is listening — speak now",
                        Toast.LENGTH_SHORT
                      ).show()
                    }
                  },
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
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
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
                      scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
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
        )

        KeyboardInfoCard(isBn = isBn)

        ElevatedCard(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
          shape = RoundedCornerShape(20.dp),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            SectionTitle(
              icon = Icons.Filled.SmartToy,
              title = appStr(R.string.tools_section_title),
            )
            Text(
              text = appStr(R.string.notepad_card_desc),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
              onClick = { context.startActivity(Intent(context, AssistantActivity::class.java)) },
              modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("open_assistant_button"),
              shape = RoundedCornerShape(14.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.SmartToy,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(appStr(R.string.btn_open_assistant))
            }
            Text(
              text = if (assistantReady) {
                if (isBn) "✓ অ্যাক্সেসিবিলিটি ও মাইক্রোফোন চালু আছে — ইমো ভয়েস ও ব্রেন প্রস্তুত"
                else "✓ Accessibility & Microphone active — EMO Voice & Brain ready"
              } else {
                if (isBn) "⚠️ ইমো সেটআপ বাকি: খুলে অ্যাক্সেসিবিলিটি সার্ভিস ও মাইক্রোফোন চালু করুন"
                else "⚠️ EMO setup pending: open to enable Accessibility Service & Microphone"
              },
              style = MaterialTheme.typography.bodySmall,
              color = if (assistantReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
              modifier = Modifier.padding(horizontal = 4.dp).testTag("assistant_setup_status_hint"),
            )
            OutlinedButton(
              onClick = { context.startActivity(Intent(context, EmoLearningActivity::class.java)) },
              modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("open_emo_learning_button"),
              shape = RoundedCornerShape(14.dp),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                      imageVector = Icons.Filled.Psychology,
                      contentDescription = null,
                      modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(appStr(R.string.emo_learning_title))
                  }
                  Text(
                    text = "${learningSnapshot.overallPercent}%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
                LinearProgressIndicator(
                  progress = { learningSnapshot.overallProgress.coerceIn(0f, 1f) },
                  modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                )
              }
            }
            OutlinedButton(
              onClick = { context.startActivity(Intent(context, NotepadActivity::class.java)) },
              modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("open_notepad_button"),
              shape = RoundedCornerShape(14.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.EditNote,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(appStr(R.string.btn_open_notepad))
            }
            OutlinedButton(
              onClick = { context.startActivity(Intent(context, SecretComposeActivity::class.java)) },
              modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("open_secret_button"),
              shape = RoundedCornerShape(14.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(if (isBn) "🔐 গোপন বার্তা সেটিংস" else "🔐 Secret Message Settings")
            }
            Text(
              text = if (secretContactCount > 0) {
                if (isBn) "✓ ${secretContactCount}টি কনট্যাক্ট সেভ আছে — কিবোর্ডে 🔐 কাজ করবে"
                else "✓ $secretContactCount Contact(s) saved — 🔐 Secret Mode ready on keyboard"
              } else {
                if (isBn) "⚠️ কোনো কনট্যাক্ট নেই — আগে এখানে কনট্যাক্ট ও পাসফ্রেজ তৈরি করুন, নইলে 🔐 কাজ করবে না"
                else "⚠️ No contacts yet — add a Contact & Passphrase first for 🔐 Secret Mode"
              },
              style = MaterialTheme.typography.bodySmall,
              color = if (secretContactCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
              modifier = Modifier.padding(horizontal = 4.dp).testTag("secret_setup_status_hint"),
            )
          }
        }

        ThemePickerCard(refreshKey = themeVersion + appLanguage.ordinal * 1000, onChanged = { themeVersion++ })

        ElevatedCard(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
          shape = RoundedCornerShape(20.dp),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            SectionTitle(
              icon = Icons.Filled.Tune,
              title = appStr(R.string.section_settings),
            )

            PreferenceToggleRow(
              title = appStr(R.string.pref_haptic_title),
              subtitle = appStr(R.string.pref_haptic_desc),
              checked = haptic,
              testTag = "toggle_haptic",
              onCheckedChange = {
                haptic = it
                prefs.edit().putBoolean("haptic", it).apply()
              },
            )
            PreferenceToggleRow(
              title = appStr(R.string.pref_sound_title),
              subtitle = appStr(R.string.pref_sound_desc),
              checked = sound,
              testTag = "toggle_sound",
              onCheckedChange = {
                sound = it
                prefs.edit().putBoolean("sound", it).apply()
              },
            )
            val fxReason = if (fxGuardOff) EffectsConfig.autoDisabledReason(context) else ""
            PreferenceToggleRow(
              title = if (isBn) "কী ইফেক্টস" else "Key Effects",
              subtitle = if (fxGuardOff) {
                if (isBn) {
                  if (fxReason.isNotBlank()) "টাইপিং ধীর মনে হওয়ায় নিজে বন্ধ হয়েছে ($fxReason) — চালু করলে আবার চেষ্টা হবে"
                  else "টাইপিং ধীর মনে হওয়ায় নিজে বন্ধ হয়েছে — চালু করলে আবার চেষ্টা হবে"
                } else {
                  if (fxReason.isNotBlank()) "Auto-disabled due to typing lag ($fxReason) — toggle on to retry"
                  else "Auto-disabled due to typing lag — toggle on to retry"
                }
              } else {
                if (isBn) "চাপলে হালকা রিপল, গ্লো ও পপ-আপ অ্যানিমেশন দেখাবে। ধীর হলে নিজে বন্ধ হয়"
                else "Subtle ripple, glow, and pop-up animations on tap. Auto-disables if typing slows"
              },
              checked = fxLevel > 0 && !fxGuardOff,
              testTag = "toggle_fx",
              onCheckedChange = {
                if (it) {
                  EffectsConfig.resetGuard(context)
                  PerfRecorder.reset()
                  fxGuardOff = false
                  fxLevel = if (fxLevel == 0) EffectsConfig.DEFAULT_LEVEL else fxLevel
                } else {
                  fxLevel = 0
                }
                EffectsConfig.setLevel(context, fxLevel)
                themeVersion++
              },
            )
            if (fxLevel > 0 && !fxGuardOff) {
              PreferenceToggleRow(
                title = if (isBn) "সমৃদ্ধ ইফেক্টস" else "Rich Effects",
                subtitle = if (isBn) "বড় ও উজ্জ্বল ইফেক্ট — সামান্য বেশি ব্যাটারি ও সিপিইউ নেয়" else "Larger glowing effects — uses slightly more battery and CPU",
                checked = fxLevel >= 3,
                testTag = "toggle_fx_rich",
                onCheckedChange = {
                  fxLevel = if (it) 3 else 1
                  EffectsConfig.setLevel(context, fxLevel)
                  themeVersion++
                },
              )
            }
            PreferenceToggleRow(
              title = appStr(R.string.pref_numrow_title),
              subtitle = appStr(R.string.pref_numrow_desc),
              checked = numRow,
              testTag = "toggle_numrow",
              onCheckedChange = {
                numRow = it
                prefs.edit().putBoolean("numrow", it).apply()
              },
            )
            PreferenceToggleRow(
              title = appStr(R.string.pref_bndigits_title),
              subtitle = appStr(R.string.pref_bndigits_desc),
              checked = bnDigits,
              testTag = "toggle_bndigits",
              onCheckedChange = {
                bnDigits = it
                prefs.edit().putBoolean("bndigits", it).apply()
              },
            )

            Spacer(modifier = Modifier.height(4.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = appStr(R.string.pref_height_title),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
              )
              Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(8.dp),
              ) {
                Text(
                  text = "$heightPct%",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
            }
            Slider(
              value = heightPct.toFloat(),
              onValueChange = { value ->
                val snapped = value.roundToInt().coerceIn(85, 125)
                heightPct = snapped
                prefs.edit().putInt("height", snapped).apply()
              },
              valueRange = 85f..125f,
              modifier = Modifier.fillMaxWidth().testTag("height_slider"),
            )
          }
        }

        ElevatedCard(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
          shape = RoundedCornerShape(20.dp),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            SectionTitle(
              icon = Icons.Outlined.Info,
              title = appStr(R.string.section_tips),
            )
            Text(
              text = appStr(R.string.tips_summary),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(
                if (isBn) "O → ও / ো" else "O → ও / ো (vowel)",
                if (isBn) "o → অ / ভাঙা" else "o → অ / split",
                "ng → ং",
                "Ng → ঙ",
                "NG → ঞ",
                "^ → ঁ",
                "t`` → ৎ",
                "kkh → ক্ষ",
                "rri → ঋ / ৃ",
              ).forEach { rule ->
                Surface(
                  color = MaterialTheme.colorScheme.surfaceContainer,
                  shape = RoundedCornerShape(10.dp),
                ) {
                  Text(
                    text = rule,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  )
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
      }
    }
  }
}

@Composable
private fun EmbeddedKeyboardPreview(
  banglaMode: Boolean,
  bnLayout: String,
  symbolsMode: Int,
  hostMode: KeyboardHostLayout.HostMode,
  numRow: Boolean,
  bnDigitsPref: Boolean,
  heightPct: Int,
  themeVersion: Int,
  composingText: String,
  suggestionsList: List<String>,
  previewGuide: Pair<Long, SetupGuidance.SetupGuide>?,
  onDismissGuide: () -> Unit,
  onGuideAction: (SetupGuidance.GuideAction) -> Unit,
  onShowGuide: (SetupGuidance.SetupGuide) -> Unit,
  onHostModeChange: (KeyboardHostLayout.HostMode) -> Unit,
  onText: (String) -> Unit,
  onDelete: () -> Unit,
  onSpace: () -> Unit,
  onEnter: () -> Unit,
  onSwitchLang: () -> Unit,
  onLayoutToggle: () -> Unit,
  onSymbols: (Int) -> Unit,
  onComposingTap: () -> Unit,
  onSuggestionTap: (String) -> Unit,
  onSuggestionLongPress: (String) -> Unit,
  onSnippet: (String) -> Unit,
  onEmojiToggle: () -> Unit,
  onNotepad: () -> Unit,
  onTranslate: () -> Unit,
  onVoice: () -> Unit,
  onAssistant: () -> Unit,
) {
  val context = LocalContext.current
  val rows =
    remember(banglaMode, bnLayout, symbolsMode, numRow, bnDigitsPref) {
      val bnDigits = banglaMode && bnDigitsPref
      when (symbolsMode) {
        1 -> Layouts.symbols(bnDigits, banglaMode)
        2 -> Layouts.symbols2()
        else -> when {
          banglaMode && bnLayout == "probhat" -> Layouts.probhat(bnDigits)
          banglaMode -> Layouts.phonetic(numRow, bnDigits)
          else -> Layouts.english(numRow)
        }
      }
    }
  val spaceLabel = remember(banglaMode, bnLayout) {
    KeyboardLanguageMode.from(banglaMode, bnLayout).spaceLabel()
  }
  val bannerEvent by SecretBannerStateHolder.events.collectAsState()

  AndroidView(
    modifier = Modifier.fillMaxWidth().testTag("embedded_keyboard_view"),
    factory = { ctx ->
      android.widget.LinearLayout(ctx).apply {
        orientation = android.widget.LinearLayout.VERTICAL
        val banner = SecretDecodeBannerView(ctx).apply {
          id = android.R.id.custom
          layoutParams = android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
          )
        }
        val host = KeyboardHostLayout(ctx).apply {
          id = android.R.id.content
          layoutParams = android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
          )
        }
        addView(banner)
        addView(host)
      }
    },
    update = { container ->
      val banner = container.findViewById<SecretDecodeBannerView>(android.R.id.custom)
      val host = container.findViewById<KeyboardHostLayout>(android.R.id.content)
      val kv = host.keyboardView
      val pv = host.panelView
      val ev = host.emojiPanelView

      banner.listener =
        object : SecretDecodeBannerView.Listener {
          override fun onReplyClicked(senderName: String) {
            banner.tag = -1L
            SecretBannerStateHolder.dismiss()
            SecretConfig.setActiveContact(context, senderName)
            kv.setSecretMode(true, senderName)
            onHostModeChange(KeyboardHostLayout.HostMode.KEYBOARD)
          }
          override fun onCopyPlainClicked(plainText: String) {
            ClipboardMemory.ignoreNext(plainText)
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("decoded", plainText))
            Toast.makeText(
              context,
              if (AppLocale.isBangla(context)) "📋 ডিকোড করা লেখা কপি হয়েছে" else "📋 Decoded message copied",
              Toast.LENGTH_SHORT
            ).show()
          }
          override fun onOpenVaultClicked() {
            banner.tag = -1L
            SecretBannerStateHolder.dismiss()
            context.startActivity(Intent(context, SecretComposeActivity::class.java))
          }
          override fun onGuideActionClicked(action: SetupGuidance.GuideAction) {
            onDismissGuide()
            if (action == SetupGuidance.GuideAction.EXIT_SECRET_MODE) {
              kv.setSecretMode(false)
            } else {
              onGuideAction(action)
            }
          }
          override fun onDismissed() {
            banner.tag = -1L
            onDismissGuide()
            SecretBannerStateHolder.dismiss()
          }
        }

      kv.listener =
        object : KeyboardView.Listener {
          override fun onText(text: String) {
            if (text.singleOrNull()?.isLetter() != true && composingText.isNotBlank()) {
              kv.notifyEmoWord(composingText, false)
            }
            if (text.isNotBlank() && text.length > 1) {
              kv.notifyEmoWord(text, false)
            }
            onText(text)
          }
          override fun onDelete() = onDelete()
          override fun onEnter() {
            if (composingText.isNotBlank()) kv.notifyEmoWord(composingText, false)
            kv.notifyEmoSend(false)
            onEnter()
          }
          override fun onSpace() {
            if (composingText.isNotBlank()) kv.notifyEmoWord(composingText, false)
            onSpace()
          }
          override fun onSpaceLongPress() {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
          }
          override fun onSwitchLang() = onSwitchLang()
          override fun onLayoutToggle() = onLayoutToggle()
          override fun onSymbols(mode: Int) = onSymbols(mode)
          override fun onComposingTap() {
            if (composingText.isNotBlank()) kv.notifyEmoWord(composingText, false)
            onComposingTap()
          }
          override fun onFeedback() {}
          override fun onSuggestionTap(word: String) {
            kv.notifyEmoWord(word, false)
            onSuggestionTap(word)
          }
          override fun onSuggestionLongPress(word: String) = onSuggestionLongPress(word)
          override fun onSnippet(text: String) {
            kv.notifyEmoWord(text, false)
            onSnippet(text)
          }
          override fun onEmojiToggle() = onEmojiToggle()
          override fun onNotepad() = onNotepad()
          override fun onTranslate() = onTranslate()
          override fun onVoice() = onVoice()
          override fun onAssistant() = onAssistant()
          override fun onSecretToggle() {
            val contacts = SecretConfig.getContacts(context)
            val next = !kv.isSecretMode()
            if (next) {
              val guide = SetupGuidance.secretGuide(context)
              if (guide != null) {
                onShowGuide(guide)
                return
              }
              val active = SecretConfig.getActiveContact(context)?.takeIf { contacts.containsKey(it) }
                ?: contacts.keys.first()
              kv.setSecretMode(true, active)
              Toast.makeText(
                context,
                if (AppLocale.isBangla(context)) "🔐 গোপন মোড প্রিভিউ: $active" else "🔐 Secret mode preview: $active",
                Toast.LENGTH_SHORT
              ).show()
            } else {
              kv.setSecretMode(false)
              Toast.makeText(
                context,
                if (AppLocale.isBangla(context)) "🔐 গোপন মোড প্রিভিউ বন্ধ" else "🔐 Secret mode preview off",
                Toast.LENGTH_SHORT
              ).show()
            }
          }
          override fun onSecretContactCycle() {
            val names = SecretConfig.getContacts(context).keys.toList()
            if (names.size > 1) {
              val cur = SecretConfig.getActiveContact(context)
              val next = names[(names.indexOf(cur) + 1).mod(names.size)]
              SecretConfig.setActiveContact(context, next)
              kv.setSecretMode(true, next)
            }
          }
          override fun onSecretCancel() {
            kv.setSecretMode(false)
          }
        }

      pv.listener =
        object : NotepadClipboardPanelView.Listener {
          override fun onBackToKeyboard() = onHostModeChange(KeyboardHostLayout.HostMode.KEYBOARD)
          override fun onPasteItem(text: String) {
            onSnippet(text)
            onHostModeChange(KeyboardHostLayout.HostMode.KEYBOARD)
          }
          override fun onAddNewNote() {
            context.startActivity(Intent(context, NotepadActivity::class.java))
          }
          override fun onPinRecent(text: String) {
            val n = Notes(context)
            n.add(text)
            pv.setData(n.all(), ClipboardMemory(context).clips())
          }
          override fun onUnpinNote(index: Int, text: String) {
            val n = Notes(context)
            if (!n.removeByText(text)) n.remove(index)
            val cm = ClipboardMemory(context)
            cm.add(text)
            pv.setData(n.all(), cm.clips())
          }
          override fun onEditPinned(index: Int, text: String) {
            context.startActivity(Intent(context, NotepadActivity::class.java))
          }
          override fun onEditRecent(text: String) {
            context.startActivity(Intent(context, NotepadActivity::class.java))
          }
          override fun onRemovePinned(index: Int, text: String) {
            val n = Notes(context)
            if (!n.removeByText(text)) n.remove(index)
            pv.setData(n.all(), ClipboardMemory(context).clips())
          }
          override fun onRemoveRecent(text: String) {
            val cm = ClipboardMemory(context)
            cm.remove(text)
            pv.setData(Notes(context).all(), cm.clips())
          }
          override fun onClearRecent() {
            val cm = ClipboardMemory(context)
            cm.clear()
            pv.setData(Notes(context).all(), cm.clips())
          }
          override fun onDecodeCipher(text: String) {
            SecretClipboardMonitorService.inspectNow(context, text, force = true)
          }
        }

      ev.listener =
        object : EmojiPanelView.Listener {
          override fun onBackToKeyboard() = onHostModeChange(KeyboardHostLayout.HostMode.KEYBOARD)
          override fun onEmojiSelected(emoji: String) {
            kv.notifyEmoWord(emoji, false)
            onSnippet(emoji)
          }
          override fun onBackspace() = onDelete()
        }

      val layoutState = listOf(rows, spaceLabel, heightPct, themeVersion)
      if (host.tag != layoutState) {
        host.tag = layoutState
        banner.reloadTheme()
        kv.reloadTheme()
        pv.reloadTheme()
        ev.reloadTheme()
        kv.setLayout(rows, spaceLabel, heightPct / 100f)
      }
      if (host.mode != hostMode) {
        when (hostMode) {
          KeyboardHostLayout.HostMode.CLIPBOARD -> {
            pv.setData(Notes(context).all(), ClipboardMemory(context).clips())
          }
          KeyboardHostLayout.HostMode.EMOJI -> ev.openPanel()
          KeyboardHostLayout.HostMode.KEYBOARD -> Unit
        }
        host.setMode(hostMode)
      }
      kv.setComposing(composingText)
      kv.setSuggestions(suggestionsList)

      val currentRenderedId = banner.tag as? Long ?: -1L
      val nowMs = System.currentTimeMillis()
      when (val evState = bannerEvent) {
        is SecretBannerStateHolder.BannerEvent.Hidden -> {
          val g = previewGuide
          if (g != null) {
            val guideRenderKey = -1000L - g.first
            if (currentRenderedId != guideRenderKey || banner.visibility != android.view.View.VISIBLE) {
              banner.tag = guideRenderKey
              banner.showGuide(g.second)
            }
          } else if (currentRenderedId != -1L || banner.visibility != android.view.View.GONE) {
            banner.tag = -1L
            banner.hide()
          }
        }
        is SecretBannerStateHolder.BannerEvent.Decoded -> {
          val rem = evState.expiresAtMs - nowMs
          if (rem <= 0L) {
            banner.tag = -1L
            SecretBannerStateHolder.dismiss()
            banner.hide()
          } else if (currentRenderedId != evState.id || banner.visibility != android.view.View.VISIBLE) {
            banner.tag = evState.id
            banner.showDecoded(evState.senderName, evState.plainText, evState.cipherText, rem)
          }
        }
        is SecretBannerStateHolder.BannerEvent.Unrecognized -> {
          val rem = evState.expiresAtMs - nowMs
          if (rem <= 0L) {
            banner.tag = -1L
            SecretBannerStateHolder.dismiss()
            banner.hide()
          } else if (currentRenderedId != evState.id || banner.visibility != android.view.View.VISIBLE) {
            banner.tag = evState.id
            banner.showUnrecognized(evState.cipherText, rem)
          }
        }
      }
    },
  )
}

@Composable
private fun AppLanguageCard(
  current: AppLanguage,
  onSelect: (AppLanguage) -> Unit,
) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("app_language_card"),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(20.dp),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      SectionTitle(
        icon = Icons.Filled.Language,
        title = appStr(R.string.app_language_title),
      )
      Text(
        text = appStr(R.string.app_language_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FilterChip(
          selected = current == AppLanguage.EN,
          onClick = { onSelect(AppLanguage.EN) },
          label = { Text("English", fontWeight = FontWeight.SemiBold) },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("lang_chip_en"),
        )
        FilterChip(
          selected = current == AppLanguage.BN,
          onClick = { onSelect(AppLanguage.BN) },
          label = { Text("বাংলা", fontWeight = FontWeight.SemiBold) },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("lang_chip_bn"),
        )
      }
    }
  }
}

@Composable
private fun HeroHeaderCard(
  imeStatus: ImeStatus,
  assistantRunning: Boolean,
  assistantReady: Boolean,
) {
  val gradient =
    Brush.linearGradient(
      colors = listOf(Color(0xFF080C12), Color(0xFF0D2838), Color(0xFF10587A))
    )
  val statusText =
    when (imeStatus) {
      ImeStatus.ACTIVE -> appStr(R.string.status_active)
      ImeStatus.ENABLED_ONLY -> appStr(R.string.status_enabled)
      ImeStatus.DISABLED -> appStr(R.string.status_disabled)
    }
  val assistantText =
    when {
      assistantRunning -> appStr(R.string.assistant_badge_listening)
      assistantReady -> appStr(R.string.assistant_badge_ready)
      else -> appStr(R.string.assistant_badge_setup)
    }

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(24.dp))
        .background(gradient)
        .padding(20.dp)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Image(
        painter = painterResource(id = R.drawable.emo_keys_icon),
        contentDescription = appStr(R.string.cd_app_icon),
        modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)),
      )
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = appStr(R.string.app_name),
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = Color.White,
        )
        Text(
          text = appStr(R.string.hero_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = Color.White.copy(alpha = 0.88f),
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            color = Color.White.copy(alpha = 0.18f),
            shape = CircleShape,
            modifier = Modifier.testTag("ime_status_badge"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Icon(
                imageVector =
                  if (imeStatus == ImeStatus.ACTIVE) Icons.Filled.CheckCircle else Icons.Filled.Keyboard,
                contentDescription = appStr(R.string.cd_status_icon),
                tint = Color.White,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
              )
            }
          }
          Surface(
            color = Color.White.copy(alpha = 0.18f),
            shape = CircleShape,
            modifier = Modifier.testTag("assistant_status_badge"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.SmartToy,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = assistantText,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SetupCard(
  isBn: Boolean,
  imeStatus: ImeStatus,
  onEnableClick: () -> Unit,
  onSelectClick: () -> Unit,
) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("setup_card"),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(20.dp),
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
          verticalArrangement = Arrangement.spacedBy(6.dp),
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
      Button(
        onClick = onEnableClick,
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("enable_keyboard_button"),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
      ) {
        Icon(
          imageVector = Icons.Filled.Settings,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(appStr(R.string.btn_enable_keyboard))
      }
      FilledTonalButton(
        onClick = onSelectClick,
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("select_keyboard_button"),
        shape = RoundedCornerShape(14.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Keyboard,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(appStr(R.string.btn_select_keyboard))
      }
    }
  }
}

@Composable
private fun KeyboardInfoCard(isBn: Boolean) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("keyboard_info_card"),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(20.dp),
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
          icon = Icons.Outlined.Info,
          title = appStr(R.string.keyboard_info_title),
        )
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(99.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.VerifiedUser,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = appStr(R.string.keyboard_info_badge),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        }
      }

      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          InfoDetailRow(
            label = if (isBn) "নাম" else "Name",
            value = "EMO Keys (Avro & Probhat + 9-Theme Live EMO)",
          )
          InfoDetailRow(
            label = if (isBn) "ভার্সন" else "Version",
            value = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
          )
          InfoDetailRow(
            label = if (isBn) "নিরাপত্তা" else "Safety",
            value = if (isBn) "১০০% অন-ডিভাইস · পাসওয়ার্ড নিরাপদ · ক্লাউড ট্র্যাকিং নেই"
            else "100% On-Device · Password-Safe Mode · Zero Cloud Keylogging",
          )
          InfoDetailRow(
            label = if (isBn) "মূল সুবিধা" else "Highlights",
            value = if (isBn) "বাংলা ও ইংরেজি টাইপিং, ৯টি HD EMO থিম (Purple, Blue, Old Robo, Slime V4, Numi Star, Eve Pearl, Zuki Fox, Ghostie Puff ও Cloudie Sky), চরিত্রভিত্তিক অটো-ব্রেইন, রঙিন ইফেক্ট, হেডফোন/মাইক/গিটার প্রপস ও ভিডিও-সেফ স্মার্ট স্ক্রিন রোমিং"
            else "Bangla & English typing, 9 HD EMO Themes (Purple, Blue, Old Robo, Slime V4, Numi Star, Eve Pearl, Zuki Fox, Ghostie Puff & Cloudie Sky), per-character autonomous brain, custom HD effects, headphones/mic/guitar props & video-safe smart overlay roaming",
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Star,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = appStr(R.string.keyboard_info_reviews_title),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
      }

      val reviews = if (isBn) {
        listOf(
          "★★★★★ — “অভ্র ফোনেটিক টাইপিং খুব দ্রুত, আর Numi Star, Eve, Zuki Fox, Ghostie Puff ও Cloudie Sky সহ ৯টি HD EMO থিম অসাধারণ!”",
          "★★★★★ — “ওভারলে EMO খোঁচা দিলে ছুটে পালায়, ধরে রাখলে বসে, আর ভিডিও দেখলে নিজেই কোণায় সরে থাকে—মোটেও ডিস্টার্ব করে না।”",
          "★★★★★ — “কোনো কীলগার বা বিজ্ঞাপন নেই, ক্লিপবোর্ড আর স্মার্ট অনুবাদ প্রতিদিন কাজে লাগে।”",
        )
      } else {
        listOf(
          "★★★★★ — “Fast Avro phonetic typing, and the 9 colorful HD EMO themes including Numi Star, Eve Pearl, Zuki Fox, Ghostie Puff & Cloudie Sky look amazing.”",
          "★★★★★ — “The overlay EMO playfully dashes when poked, sits calmly when held, and parks at the corner during videos so it never gets in the way.”",
          "★★★★★ — “Clean privacy-first keyboard with zero ad clutter, reliable clipboard memory, and quick Bangla-English translate.”",
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        reviews.forEach { review ->
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = review,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun InfoDetailRow(
  label: String,
  value: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = "$label:",
      style = MaterialTheme.typography.bodySmall,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.width(74.dp),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun SectionTitle(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(20.dp),
    )
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

@Composable
private fun PreferenceToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.minimumInteractiveComponentSize().testTag(testTag),
    )
  }
}
