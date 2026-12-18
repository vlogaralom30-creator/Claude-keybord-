package com.emokeys.app

import android.app.Activity
import android.content.Intent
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.emokeys.app.robot.EmoForm
import com.emokeys.app.robot.EmoLearningActivity
import com.emokeys.app.robot.EmoLearningSnapshot
import com.emokeys.app.robot.FaceId
import com.emokeys.app.robot.RobotBodyMove
import com.example.BuildConfig
import com.example.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OthersTabContent(
  isBn: Boolean,
  appLanguage: AppLanguage,
  activeEmoForm: EmoForm,
  assistantReady: Boolean,
  secretContactCount: Int,
  learningSnapshot: EmoLearningSnapshot,
  haptic: Boolean,
  sound: Boolean,
  fxLevel: Int,
  fxGuardOff: Boolean,
  coachTipsEnabled: Boolean,
  onHapticChange: (Boolean) -> Unit,
  onSoundChange: (Boolean) -> Unit,
  onFxChange: (Boolean) -> Unit,
  onFxRichChange: (Boolean) -> Unit,
  onCoachTipsChange: (Boolean) -> Unit,
  onReplayTour: () -> Unit,
) {
  val context = LocalContext.current

  Column(
    verticalArrangement = Arrangement.spacedBy(14.dp),
    modifier = Modifier.fillMaxWidth().testTag("others_tab_content"),
  ) {
    // 1. Live EMO Guided Tour Launcher Card
    ElevatedCard(
      modifier = Modifier.fillMaxWidth().testTag("others_tour_card"),
      colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
      shape = RoundedCornerShape(22.dp),
    ) {
      Row(
        modifier = Modifier.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Box(
          modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)),
          contentAlignment = Alignment.Center,
        ) {
          LiveEmoCompanionAvatar(
            emoForm = activeEmoForm,
            move = RobotBodyMove.JUMP_WAVE,
            face = FaceId.HYPED,
            modifier = Modifier.size(50.dp),
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = if (isBn) "ইমো অ্যাপ গাইড ও ট্যুর" else "Interactive EMO App Tour",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
          Text(
            text = if (isBn) "অ্যাপের কোন ফিচার কীভাবে কাজ করে, ইমো স্ক্রিনে এসে ধাপে ধাপে দেখাবে।"
            else "Let EMO hop onto your screen and walk you through every feature step by step.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
          )
          Spacer(modifier = Modifier.height(4.dp))
          Button(
            onClick = onReplayTour,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("others_replay_tour_button"),
          ) {
            Icon(Icons.Filled.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isBn) "লাইভ ইমো ট্যুর শুরু করুন" else "Start Live EMO Tour")
          }
        }
      }
    }

    // 2. App Language Card
    ElevatedCard(
      modifier = Modifier.fillMaxWidth().testTag("app_language_card"),
      colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
      shape = RoundedCornerShape(22.dp),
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
            selected = appLanguage == AppLanguage.EN,
            onClick = { AppLocale.setAndRecreate(context as? Activity, context, AppLanguage.EN) },
            label = { Text("English", fontWeight = FontWeight.SemiBold) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("lang_chip_en"),
          )
          FilterChip(
            selected = appLanguage == AppLanguage.BN,
            onClick = { AppLocale.setAndRecreate(context as? Activity, context, AppLanguage.BN) },
            label = { Text("বাংলা", fontWeight = FontWeight.SemiBold) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("lang_chip_bn"),
          )
        }
      }
    }

    // 3. Feedback & Visual Effects Settings Card
    ElevatedCard(
      modifier = Modifier.fillMaxWidth(),
      colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
      shape = RoundedCornerShape(22.dp),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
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
          onCheckedChange = onHapticChange,
        )
        PreferenceToggleRow(
          title = appStr(R.string.pref_sound_title),
          subtitle = appStr(R.string.pref_sound_desc),
          checked = sound,
          testTag = "toggle_sound",
          onCheckedChange = onSoundChange,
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
          onCheckedChange = onFxChange,
        )
        if (fxLevel > 0 && !fxGuardOff) {
          PreferenceToggleRow(
            title = if (isBn) "সমৃদ্ধ ইফেক্টস" else "Rich Effects",
            subtitle = if (isBn) "বড় ও উজ্জ্বল ইফেক্ট — সামান্য বেশি ব্যাটারি ও সিপিইউ নেয়"
            else "Larger glowing effects — uses slightly more battery and CPU",
            checked = fxLevel >= 3,
            testTag = "toggle_fx_rich",
            onCheckedChange = onFxRichChange,
          )
        }
        PreferenceToggleRow(
          title = if (isBn) "সাজেশন বার টিপস ও সতর্কতা" else "Suggestion Bar Tips & Alerts",
          subtitle = if (isBn) "কিবোর্ডের সাজেশন বারে EMO টিপস, সেটিং সাজেশন ও ত্রুটির সতর্কতা দেখান"
          else "Show EMO tips, setting suggestions & error alerts on the keyboard strip",
          checked = coachTipsEnabled,
          testTag = "toggle_settings_coach_tips",
          onCheckedChange = onCoachTipsChange,
        )
      }
    }

    // 4. EMO Robot, Voice & Notepad Tools Card
    ElevatedCard(
      modifier = Modifier.fillMaxWidth(),
      colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
      shape = RoundedCornerShape(22.dp),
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
          Icon(Icons.Filled.SmartToy, contentDescription = null, modifier = Modifier.size(20.dp))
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
        val poolSummary = GeminiConfig.poolSummary(context)
        val activeSlot = poolSummary.activeSlot
        val activeProv = activeSlot?.provider?.displayName ?: "AI"
        val activeModel = GeminiConfig.activeDisplayModel(context, activeSlot)
        Surface(
          onClick = {
            context.startActivity(
              Intent(context, AssistantActivity::class.java).putExtra(AssistantActivity.EXTRA_OPEN_API_VAULT, true)
            )
          },
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("open_api_vault_button"),
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.52f),
          tonalElevation = 2.dp,
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Box(
                modifier = Modifier
                  .size(38.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  Icons.Filled.VpnKey,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp),
                )
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (isBn) "AI API ভল্ট ও মডেল" else "AI API Vault & Models",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = if (isBn) "$activeProv · $activeModel" else "$activeProv · $activeModel",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Surface(
                shape = CircleShape,
                color = if (poolSummary.readyCount > 0 || poolSummary.hasEnvFallback) {
                  MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                  MaterialTheme.colorScheme.errorContainer
                },
              ) {
                Text(
                  text = if (poolSummary.totalUserKeys > 0) {
                    "${poolSummary.readyCount}/${poolSummary.totalUserKeys} Ready"
                  } else if (poolSummary.hasEnvFallback) {
                    if (isBn) "বিল্ট-ইন" else "Built-in"
                  } else {
                    if (isBn) "সেটআপ" else "Setup"
                  },
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = if (poolSummary.readyCount > 0 || poolSummary.hasEnvFallback) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    MaterialTheme.colorScheme.onErrorContainer
                  },
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                )
              }
            }
            Text(
              text = when {
                poolSummary.hasCrossProviderFallback ->
                  if (isBn) "✓ Gemini ও BluesMinds ক্রস-ফলব্যাক চালু — Key বা মডেল পরিবর্তন করতে ট্যাপ করুন"
                  else "✓ Gemini + BluesMinds cross-fallback active — tap to manage keys & models"
                poolSummary.totalUserKeys > 0 ->
                  if (isBn) "নতুন API key যোগ করতে বা লাইভ মডেল বাছাই করতে ট্যাপ করুন →"
                  else "Tap to add keys, switch providers, or pick live models →"
                else ->
                  if (isBn) "Gemini (AIza...) অথবা BluesMinds (sk-...) API key যোগ করতে ট্যাপ করুন →"
                  else "Tap to add Gemini (AIza...) or BluesMinds (sk-...) API keys →"
              },
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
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
                Icon(Icons.Filled.Psychology, contentDescription = null, modifier = Modifier.size(20.dp))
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
          Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(20.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(appStr(R.string.btn_open_notepad))
        }
        OutlinedButton(
          onClick = { context.startActivity(Intent(context, SecretComposeActivity::class.java)) },
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("open_secret_button"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(20.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(if (isBn) "🔐 গোপন বার্তা সেটিংস" else "🔐 Secret Message Settings")
        }
        Text(
          text = if (secretContactCount > 0) {
            if (isBn) "✓ ${secretContactCount}টি কনট্যাক্ট সেভ আছে"
            else "✓ $secretContactCount Contact(s) saved"
          } else {
            if (isBn) "কনট্যাক্ট ও পাসফ্রেজ সেট করতে খুলুন"
            else "Open to manage Contacts & Passphrases"
          },
          style = MaterialTheme.typography.bodySmall,
          color = if (secretContactCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 4.dp).testTag("secret_setup_status_hint"),
        )
      }
    }

    // 4.5 Smart Human-Like Auto-Reply Studio Card
    AutoReplyStudioCard(isBn = isBn)

    // 5. Phonetic Tips Card
    ElevatedCard(
      modifier = Modifier.fillMaxWidth(),
      colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
      shape = RoundedCornerShape(22.dp),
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

    // 5.5 Official Updates & Web Stickers Sync Card (naxxivo.online)
    WebFeedPortalSettingsCard(isBn = isBn)

    // 6. Keyboard Verified Info Card (no secret cipher details exposed)
    KeyboardInfoCard(isBn = isBn)

    Spacer(modifier = Modifier.height(4.dp))
  }
}

@Composable
fun KeyboardInfoCard(isBn: Boolean) {
  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("keyboard_info_card"),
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
            value = if (isBn) "বাংলা ও ইংরেজি টাইপিং, ৯টি HD EMO থিম (Purple, Blue, Old Robo, Slime V4, Numi Star, Eve Pearl, Zuki Fox, Ghostie Puff ও Cloudie Sky), চরিত্রভিত্তিক অটো-ব্রেইন, ডাইনামিক অ্যাপ থিম/আইকন, সাইজ স্টুডিও ও ভিডিও-সেফ স্মার্ট স্ক্রিন রোমিং"
            else "Bangla & English typing, 9 HD EMO Themes, per-character autonomous brain, dynamic app color & EMO-face launcher icon sync, Size Studio, and video-safe smart overlay roaming",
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
          "★★★★★ — “সফট পার্পল আর EMO থিমের সাথে অ্যাপের রঙ ও হোম আইকন বদলে যাওয়াটা দারুণ লাগে!”",
        )
      } else {
        listOf(
          "★★★★★ — “Fast Avro phonetic typing, and the 9 colorful HD EMO themes including Numi Star, Eve Pearl, Zuki Fox, Ghostie Puff & Cloudie Sky look amazing.”",
          "★★★★★ — “The overlay EMO playfully dashes when poked, sits calmly when held, and parks at the corner during videos so it never gets in the way.”",
          "★★★★★ — “Love the Soft Light Purple look, live theme/icon sync, and fine-grained Size Studio controls!”",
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
