package com.emokeys.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.emokeys.app.robot.EmoCompanionRenderer
import com.emokeys.app.robot.EmoForm
import com.emokeys.app.robot.FaceId
import com.emokeys.app.robot.HdEyeStyle
import com.emokeys.app.robot.RobotBodyMotionEngine
import com.emokeys.app.robot.RobotBodyMove
import kotlinx.coroutines.delay

enum class ImeStatus {
  ACTIVE,
  ENABLED_ONLY,
  DISABLED,
}

enum class MainAppTab(val tag: String) {
  HOME("home"),
  THEMES("themes"),
  SIZE("size"),
  OTHERS("others"),
}

fun checkImeStatus(context: Context): ImeStatus {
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

@Composable
fun SectionTitle(
  icon: ImageVector,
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
fun PreferenceToggleRow(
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

/**
 * Live animated EMO companion avatar rendered cleanly using [EmoCompanionRenderer].
 * Used in the top header, hero banner, and interactive tour overlay.
 */
@Composable
fun LiveEmoCompanionAvatar(
  emoForm: EmoForm,
  move: RobotBodyMove = RobotBodyMove.IDLE,
  face: FaceId = FaceId.BEAMING,
  hdStyle: HdEyeStyle = HdEyeStyle.SPARKLE,
  modifier: Modifier = Modifier,
  onTap: (() -> Unit)? = null,
) {
  var nowMs by remember { mutableLongStateOf(0L) }
  var tapHopAtMs by remember { mutableLongStateOf(-10_000L) }
  var blink by remember { mutableFloatStateOf(0f) }
  val coachMsg by EmoKeyboardCoachHub.activeMessage.collectAsState()
  var pose by remember(emoForm, move) {
    mutableStateOf(RobotBodyMotionEngine.samplePose(move, 0L, personality = emoForm.personality))
  }

  LaunchedEffect(emoForm, move) {
    var elapsed = 0L
    while (true) {
      nowMs = elapsed
      val blinkCycle = elapsed % 3600L
      blink = if (blinkCycle in 3380L..3500L) 0.85f else 0f
      val wallNow = System.currentTimeMillis()
      val abilityGlow = com.emokeys.app.robot.EmoBrainHub.activeAbilityFactor(emoForm, wallNow)
      val curCoach = EmoKeyboardCoachHub.currentMessage(wallNow)
      val boardAccent = when (curCoach?.severity) {
        EmoKeyboardCoachHub.CoachSeverity.LIMIT_EXHAUSTED -> 0xFFFF9800.toInt()
        EmoKeyboardCoachHub.CoachSeverity.ERROR -> 0xFFFF4D6D.toInt()
        EmoKeyboardCoachHub.CoachSeverity.MISSING_SETTING -> 0xFFFFB300.toInt()
        EmoKeyboardCoachHub.CoachSeverity.THINKING -> 0xFF38E8FF.toInt()
        EmoKeyboardCoachHub.CoachSeverity.COACHING_TIP -> 0xFF00E676.toInt()
        EmoKeyboardCoachHub.CoachSeverity.READY -> 0xFF4CAF50.toInt()
        null -> 0
      }
      val target = RobotBodyMotionEngine.samplePose(
        move = move,
        nowMs = elapsed + 600L,
        tapHopElapsedMs = if (tapHopAtMs >= 0L) (elapsed - tapHopAtMs) else -1L,
        personality = emoForm.personality,
        abilityGlow = abilityGlow,
      ).copy(
        boardTitle = curCoach?.boardTitle,
        boardAccentHex = boardAccent,
      )
      pose = RobotBodyMotionEngine.lerpPose(pose, target, 0.25f).copy(
        boardTitle = curCoach?.boardTitle,
        boardAccentHex = boardAccent,
      )
      delay(32L)
      elapsed += 32L
    }
  }

  val tapModifier =
    if (onTap != null) {
      modifier.clickable {
        tapHopAtMs = nowMs
        onTap()
      }
    } else {
      modifier
    }

  val activeBoardFace = remember(coachMsg?.id, coachMsg?.severity) {
    EmoKeyboardCoachHub.activeBoardFace()
  }

  Canvas(modifier = tapModifier) {
    drawIntoCanvas { canvas ->
      val activeEffect = if (pose.abilityGlow > 0f) emoForm.ability.abilityEffect else emoForm.personality.signatureEffect
      EmoCompanionRenderer.draw(
        form = emoForm,
        canvas = canvas.nativeCanvas,
        cx = size.width / 2f,
        cy = size.height / 2f,
        maxW = size.width * 0.92f,
        maxH = size.height * 0.92f,
        pose = pose,
        hdEyesEnabled = true,
        hdStyle = hdStyle,
        face = activeBoardFace ?: face,
        blink = blink,
        gazeNormX = 0f,
        gazeNormY = -0.05f,
        effect = activeEffect,
        effectAgeMs = nowMs,
        nowMs = nowMs + 900L,
        visorBounceX = 1f,
        visorBounceY = 1f,
        accentColor = emoForm.accentHex,
      )
    }
  }
}

@Composable
fun EmbeddedKeyboardPreview(
  banglaMode: Boolean,
  bnLayout: String,
  symbolsMode: Int,
  hostMode: KeyboardHostLayout.HostMode,
  numRow: Boolean,
  bnDigitsPref: Boolean,
  sizing: KeyboardSizingPrefs,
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
  onToolDrawerStyleChanged: (ToolDrawerStyle) -> Unit = {},
  onAiThemeStudio: () -> Unit = {},
  draftAiThemeOverride: AiGeneratedTheme? = null,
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
  val tiktokBanner by TikTokDownloadCoordinator.activeBanner.collectAsState()
  val tiktokStates by TikTokDownloadCoordinator.states.collectAsState()
  val afkState by AfkAutoChatAgent.state.collectAsState()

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
      val isBnUi = AppLocale.isBangla(context)
      kv.setAfkStatus(
        active = afkState.enabled,
        presetLabel = afkState.statusPillLabel(isBnUi),
        hasError = afkState.lastError.isNotBlank(),
      )

      banner.listener =
        object : SecretDecodeBannerView.Listener {
          override fun onReplyClicked(senderName: String) {
            banner.tag = -1L
            SecretBannerStateHolder.dismiss()
            if (senderName == SecretCipher.OPEN_SENDER_LABEL) {
              SecretConfig.setPinModeEnabled(context, false)
              kv.setSecretMode(true, SecretCipher.OPEN_SENDER_LABEL)
            } else {
              SecretConfig.setActiveContact(context, senderName)
              SecretConfig.setPinModeEnabled(context, true)
              kv.setSecretMode(true, senderName)
            }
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
          override fun onTikTokDownloadClicked(rawUrl: String) {
            TikTokDownloadCoordinator.startDownload(context, rawUrl)
          }
          override fun onTikTokCancelClicked(key: String) {
            TikTokDownloadCoordinator.cancelDownload(key)
          }
          override fun onTikTokOpenMediaClicked(uriString: String, isVideo: Boolean) {
            TikTokDownloadCoordinator.dismissBanner()
            TikTokDownloadCoordinator.openSavedMedia(context, uriString, isVideo)
          }
          override fun onTikTokDismissed(key: String) {
            banner.tag = ""
            TikTokDownloadCoordinator.dismissBanner(key)
          }
          override fun onDismissed() {
            banner.tag = ""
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
              if (SecretConfig.isPinModeEnabled(context) && contacts.isEmpty()) {
                val guide = SetupGuidance.secretGuide(context)
                if (guide != null) {
                  onShowGuide(guide)
                  return
                }
              }
              val label = when (val target = SecretConfig.resolveOutgoingTarget(context)) {
                is SecretConfig.OutgoingTarget.OpenNoPin -> SecretCipher.OPEN_SENDER_LABEL
                is SecretConfig.OutgoingTarget.PinContact -> target.name
              }
              kv.setSecretMode(true, label)
              Toast.makeText(
                context,
                if (AppLocale.isBangla(context)) "🔐 গোপন মোড প্রিভিউ: $label" else "🔐 Secret mode preview: $label",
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
            val contacts = SecretConfig.getContacts(context)
            if (contacts.isEmpty()) return
            val label = when (val nextTarget = SecretConfig.cycleOutgoingTarget(context)) {
              is SecretConfig.OutgoingTarget.OpenNoPin -> SecretCipher.OPEN_SENDER_LABEL
              is SecretConfig.OutgoingTarget.PinContact -> nextTarget.name
            }
            kv.setSecretMode(true, label)
          }
          override fun onSecretCancel() {
            kv.setSecretMode(false)
          }
          override fun onToolDrawerStyleChanged(style: ToolDrawerStyle) {
            onToolDrawerStyleChanged(style)
            Toast.makeText(
              context,
              "✨ ${style.label(AppLocale.isBangla(context))}",
              Toast.LENGTH_SHORT
            ).show()
          }
          override fun onAiThemeStudio() = onAiThemeStudio()
          override fun onAfkToggle() {
            val cur = AfkAutoChatAgent.state.value
            val isBn = AppLocale.isBangla(context)
            if (cur.enabled && cur.lastError.isNotBlank()) {
              if (cur.lastErrorStep == "Accessibility") {
                SetupGuidance.assistantGuide(context)?.let { onShowGuide(it) }
                return
              }
              AfkAutoChatAgent.retryNow(context)
            } else {
              val turningOn = !AfkAutoChatAgent.isEnabled()
              val ok = AfkAutoChatAgent.toggle(context)
              if (turningOn && ok && !AssistantSetup.isAccessibilityOn(context)) {
                SetupGuidance.assistantGuide(context)?.let { onShowGuide(it) }
              }
            }
            val next = AfkAutoChatAgent.state.value
            kv.setAfkStatus(
              active = next.enabled,
              presetLabel = next.statusPillLabel(isBn),
              hasError = next.lastError.isNotBlank(),
            )
          }
          override fun onAfkLongPress() {
            AfkAutoChatAgent.cyclePreset(context)
            val next = AfkAutoChatAgent.state.value
            val isBn = AppLocale.isBangla(context)
            kv.setAfkStatus(
              active = next.enabled,
              presetLabel = next.statusPillLabel(isBn),
              hasError = next.lastError.isNotBlank(),
            )
            Toast.makeText(
              context,
              if (isBn) "🤖 অটো-রিপ্লাই মোড: ${next.reasonDisplay(true)}"
              else "🤖 Auto-Reply reason: ${next.reasonDisplay(false)}",
              Toast.LENGTH_SHORT,
            ).show()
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
          override fun onDownloadTikTok(rawText: String) {
            TikTokDownloadCoordinator.startDownload(context, rawText)
          }
          override fun onCancelTikTokDownload(key: String) {
            TikTokDownloadCoordinator.cancelDownload(key)
          }
          override fun onOpenDownloadedTikTok(uriString: String, isVideo: Boolean) {
            TikTokDownloadCoordinator.openSavedMedia(context, uriString, isVideo)
          }
        }

      ev.listener =
        object : EmojiPanelView.Listener {
          override fun onBackToKeyboard() = onHostModeChange(KeyboardHostLayout.HostMode.KEYBOARD)
          override fun onEmojiSelected(emoji: String) {
            kv.notifyEmoWord(emoji, false)
            onSnippet(emoji)
          }
          override fun onStickerSelected(sticker: EmoStickerSpec, activeForm: EmoForm) {
            kv.notifyEmoSend(false)
            onSnippet(sticker.fallbackText)
            Toast.makeText(
              context,
              if (AppLocale.isBangla(context)) {
                "${sticker.badgeEmoji} স্টিকার: ${sticker.titleBn} (চ্যাট অ্যাপে ইমেজ হিসেবে পাঠাবে)"
              } else {
                "${sticker.badgeEmoji} Sticker: ${sticker.captionText} (sends as rich image in chat apps)"
              },
              Toast.LENGTH_SHORT
            ).show()
          }
          override fun onShareSticker(sticker: EmoStickerSpec, activeForm: EmoForm) {
            EmoStickerDelivery.shareStickerImage(context, sticker, activeForm)
          }
          override fun onBackspace() = onDelete()
        }

      kv.setPreviewAiTheme(draftAiThemeOverride)
      val effectiveHeightPct = if (draftAiThemeOverride?.layout?.applyLayout == true) {
        draftAiThemeOverride.layout.heightPct
      } else {
        sizing.heightPct
      }
      val layoutState = listOf(rows, spaceLabel, sizing, themeVersion, draftAiThemeOverride)
      if (host.tag != layoutState) {
        host.tag = layoutState
        banner.reloadTheme()
        host.reloadTheme(draftAiThemeOverride)
        kv.setLayout(rows, spaceLabel, effectiveHeightPct / 100f)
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
      kv.setToolDrawerStyle(AssistantPrefs.toolDrawerStyle(context))
      kv.setComposing(composingText)
      kv.setSuggestions(suggestionsList)
      pv.setTikTokStates(tiktokStates)

      val currentRenderedSig = banner.tag as? String ?: ""
      val nowMs = System.currentTimeMillis()
      when (val evState = bannerEvent) {
        is SecretBannerStateHolder.BannerEvent.Hidden -> {
          val g = previewGuide
          val tb = tiktokBanner?.takeIf {
            val isActive = it.status is TikTokDownloadCoordinator.DownloadStatus.Resolving ||
              it.status is TikTokDownloadCoordinator.DownloadStatus.Downloading
            isActive || nowMs < it.expiresAtMs
          }
          if (g != null) {
            val guideRenderKey = "guide:${g.first}"
            if (currentRenderedSig != guideRenderKey || banner.visibility != android.view.View.VISIBLE) {
              banner.tag = guideRenderKey
              banner.showGuide(g.second)
            }
          } else if (tb != null) {
            val tbSig = "tiktok:${tb.id}:${tb.kind}:${tb.shortTitle}:${tb.status}"
            if (currentRenderedSig != tbSig || banner.visibility != android.view.View.VISIBLE) {
              banner.tag = tbSig
              banner.showTikTokLink(
                SecretDecodeBannerView.BannerState.TikTokLink(
                  key = tb.key,
                  rawUrl = tb.rawUrl,
                  shortTitle = tb.shortTitle,
                  kind = tb.kind,
                  status = tb.status,
                  durationMs = (tb.expiresAtMs - nowMs).coerceAtLeast(3_000L),
                )
              )
            }
          } else if (currentRenderedSig.isNotEmpty() || banner.visibility != android.view.View.GONE) {
            banner.tag = ""
            banner.hide()
          }
        }
        is SecretBannerStateHolder.BannerEvent.Decoded -> {
          val rem = evState.expiresAtMs - nowMs
          val decSig = "secret_dec:${evState.id}"
          if (rem <= 0L) {
            banner.tag = ""
            SecretBannerStateHolder.dismiss()
            banner.hide()
          } else if (currentRenderedSig != decSig || banner.visibility != android.view.View.VISIBLE) {
            banner.tag = decSig
            banner.showDecoded(evState.senderName, evState.plainText, evState.cipherText, rem, isOpenMode = evState.isOpenMode)
          }
        }
        is SecretBannerStateHolder.BannerEvent.Unrecognized -> {
          val rem = evState.expiresAtMs - nowMs
          val unkSig = "secret_unk:${evState.id}"
          if (rem <= 0L) {
            banner.tag = ""
            SecretBannerStateHolder.dismiss()
            banner.hide()
          } else if (currentRenderedSig != unkSig || banner.visibility != android.view.View.VISIBLE) {
            banner.tag = unkSig
            banner.showUnrecognized(evState.cipherText, rem)
          }
        }
      }
    },
  )
}
