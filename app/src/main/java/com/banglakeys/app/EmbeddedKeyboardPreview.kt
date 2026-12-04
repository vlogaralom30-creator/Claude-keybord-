package com.banglakeys.app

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
import com.banglakeys.app.robot.EmoCompanionRenderer
import com.banglakeys.app.robot.EmoForm
import com.banglakeys.app.robot.FaceId
import com.banglakeys.app.robot.HdEyeStyle
import com.banglakeys.app.robot.RobotBodyMotionEngine
import com.banglakeys.app.robot.RobotBodyMove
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
  var pose by remember(emoForm, move) {
    mutableStateOf(RobotBodyMotionEngine.samplePose(move, 0L, personality = emoForm.personality))
  }

  LaunchedEffect(emoForm, move) {
    var elapsed = 0L
    while (true) {
      nowMs = elapsed
      val blinkCycle = elapsed % 3600L
      blink = if (blinkCycle in 3380L..3500L) 0.85f else 0f
      val abilityGlow = com.banglakeys.app.robot.EmoBrainHub.activeAbilityFactor(emoForm, System.currentTimeMillis())
      val target = RobotBodyMotionEngine.samplePose(
        move = move,
        nowMs = elapsed + 600L,
        tapHopElapsedMs = if (tapHopAtMs >= 0L) (elapsed - tapHopAtMs) else -1L,
        personality = emoForm.personality,
        abilityGlow = abilityGlow,
      )
      pose = RobotBodyMotionEngine.lerpPose(pose, target, 0.25f)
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
        face = face,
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

      val layoutState = listOf(rows, spaceLabel, sizing, themeVersion)
      if (host.tag != layoutState) {
        host.tag = layoutState
        banner.reloadTheme()
        kv.reloadTheme()
        pv.reloadTheme()
        ev.reloadTheme()
        kv.setLayout(rows, spaceLabel, sizing.heightPct / 100f)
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
