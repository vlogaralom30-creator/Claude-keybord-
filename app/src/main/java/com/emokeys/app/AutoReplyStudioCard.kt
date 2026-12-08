package com.emokeys.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoReplyStudioCard(isBn: Boolean) {
  val context = LocalContext.current
  LaunchedEffect(Unit) {
    AfkAutoChatAgent.loadSavedConfig(context)
  }
  val afkState by AfkAutoChatAgent.state.collectAsState()
  var customNoteInput by remember(afkState.customNote) { mutableStateOf(afkState.customNote) }

  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("auto_reply_studio_card"),
    colors = CardDefaults.elevatedCardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ),
    shape = RoundedCornerShape(22.dp),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      val phaseStatusText = when {
        afkState.lastError.isNotBlank() -> if (isBn) "! ত্রুটি (${afkState.lastErrorStep.ifBlank { "Step" }})" else "! Error (${afkState.lastErrorStep.ifBlank { "Step" }})"
        !afkState.enabled -> if (isBn) "অপেক্ষায়" else "Standby"
        afkState.phase == AfkAutoChatAgent.AfkPhase.READING_HISTORY -> if (isBn) "● চ্যাট পড়ছে" else "● Reading History"
        afkState.phase == AfkAutoChatAgent.AfkPhase.WAITING_DELAY -> if (isBn) "● ${afkState.countdownSec.coerceAtLeast(1)}সে অপেক্ষা" else "● Waiting ${afkState.countdownSec.coerceAtLeast(1)}s"
        afkState.phase == AfkAutoChatAgent.AfkPhase.THINKING_GEMINI -> if (isBn) "● উত্তর ভাবছে" else "● Thinking"
        afkState.phase == AfkAutoChatAgent.AfkPhase.SENDING -> if (isBn) "● পাঠানো হচ্ছে" else "● Sending"
        else -> if (isBn) "● চ্যাট খুঁজছে" else "● Scanning"
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Filled.Forum,
            contentDescription = if (isBn) "স্মার্ট অটো-রিপ্লাই স্টুডিও" else "Smart Auto-Reply Studio",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = if (isBn) "স্মার্ট অটো-রিপ্লাই স্টুডিও" else "Smart Auto-Reply Studio",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = when {
            afkState.lastError.isNotBlank() -> MaterialTheme.colorScheme.errorContainer
            afkState.enabled -> MaterialTheme.colorScheme.tertiaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHighest
          },
        ) {
          Text(
            text = phaseStatusText,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = when {
              afkState.lastError.isNotBlank() -> MaterialTheme.colorScheme.onErrorContainer
              afkState.enabled -> MaterialTheme.colorScheme.onTertiaryContainer
              else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      Text(
        text = if (isBn) {
          "যেকোনো চ্যাট অ্যাপে মানুষের মতো স্বাভাবিক কথা বলে — উপরে-নিচে স্ক্রল করে আগের চ্যাট পড়ে পরিস্থিতি ও মুড বুঝে বাংলিশ, বাংলা বা যেকোনো ভাষায় রিপ্লাই দেয়।"
        } else {
          "Replies naturally like a real human across all chat apps — scrolls up & down to read thread history and adapts mood, emojis, and Banglish/Bangla tone."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      AnimatedVisibility(visible = afkState.enabled) {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("auto_reply_live_telemetry"),
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            val appText = afkState.activeAppLabel.ifBlank {
              if (isBn) "যেকোনো চ্যাট স্ক্রিন খুঁজছে" else "Scanning for open chat"
            }
            val partnerSuffix = if (afkState.partnerName.isNotBlank()) " · ${afkState.partnerName}" else ""
            Text(
              text = "$appText$partnerSuffix · ${afkState.detectedMood.emoji} ${if (isBn) afkState.detectedMood.labelBn else afkState.detectedMood.labelEn}",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
              text = if (isBn) {
                "ধাপ: $phaseStatusText · ভাষা: ${afkState.detectedLanguage.labelBn} · পড়া: ${afkState.historyMessagesRead} · পাঠানো: ${afkState.repliesSentCount}"
              } else {
                "Step: $phaseStatusText · Lang: ${afkState.detectedLanguage.labelEn} · Read: ${afkState.historyMessagesRead} · Sent: ${afkState.repliesSentCount}"
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
          }
        }
      }

      AnimatedVisibility(visible = afkState.lastError.isNotBlank()) {
        val a11yOff = !AssistantSetup.isAccessibilityOn(context)
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("auto_reply_error_banner"),
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.errorContainer,
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = if (isBn) "সমস্যা" else "Issue",
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
              )
              val stepLabel = afkState.lastErrorStep.ifBlank { if (isBn) "ধাপ" else "Step" }
              val retrySuffix = if (afkState.retryCount > 0) " (${afkState.retryCount}/3)" else ""
              Text(
                text = if (isBn) "আটকে গেছে ($stepLabel)$retrySuffix" else "Stopped at $stepLabel$retrySuffix",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
            }
            Text(
              text = afkState.lastError,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = { AfkAutoChatAgent.retryNow(context) },
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .testTag("afk_retry_button"),
                colors = ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.error,
                  contentColor = MaterialTheme.colorScheme.onError,
                ),
                shape = RoundedCornerShape(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Refresh,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isBn) "আবার চেষ্টা করুন" else "Retry Now")
              }
              if (a11yOff) {
                OutlinedButton(
                  onClick = {
                    val i = android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                      .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    val opened = runCatching { context.startActivity(i) }.isSuccess
                    if (!opened) {
                      SetupGuidance.openAction(
                        context,
                        SetupGuidance.GuideAction.OPEN_ASSISTANT_SETUP,
                        fromService = false,
                      )
                    }
                  },
                  modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("afk_enable_a11y_button"),
                  shape = RoundedCornerShape(10.dp),
                ) {
                  Text(if (isBn) "Accessibility চালু করুন" else "Enable Accessibility")
                }
              }
            }
          }
        }
      }

      // Away Reason Presets
      Text(
        text = if (isBn) "ব্যস্ত থাকার কারণ" else "Away Reason",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        AfkAutoChatAgent.AwayReasonPreset.values().forEach { preset ->
          FilterChip(
            selected = afkState.preset == preset && afkState.customNote.isBlank(),
            onClick = {
              customNoteInput = ""
              AfkAutoChatAgent.selectPreset(context, preset, customNote = "")
            },
            label = { Text(if (isBn) preset.labelBn else preset.labelEn) },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("afk_studio_preset_${preset.id}"),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = customNoteInput,
          onValueChange = { customNoteInput = it.take(60) },
          singleLine = true,
          label = {
            Text(if (isBn) "নিজের মতো কারণ লিখুন (ঐচ্ছিক)" else "Custom away note (optional)")
          },
          placeholder = {
            Text(if (isBn) "যেমন: নামাজে আছি ১০ মিনিট পর আসছি" else "e.g. In class, back in 10 mins")
          },
          modifier = Modifier.weight(1f).testTag("afk_custom_note_input"),
          shape = RoundedCornerShape(14.dp),
        )
        IconButton(
          onClick = { AfkAutoChatAgent.setCustomAwayNote(context, customNoteInput) },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("afk_save_custom_note_btn"),
        ) {
          Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = if (isBn) "কারণ সেভ করুন" else "Save away note",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }

      HorizontalDivider()

      // Language Priority
      Text(
        text = if (isBn) "ভাষা পছন্দ (বাংলিশ / বাংলা প্রধান)" else "Language Priority",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        AfkAutoChatAgent.AfkTone.values().forEach { tone ->
          FilterChip(
            selected = afkState.tone == tone,
            onClick = { AfkAutoChatAgent.selectTone(context, tone) },
            label = { Text(if (isBn) tone.labelBn else tone.labelEn) },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("afk_tone_chip_${tone.name.lowercase()}"),
          )
        }
      }

      // Situational Mood Mode
      Text(
        text = if (isBn) "পরিস্থিতি ও মুড স্টাইল" else "Situational Mood Style",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        AutoReplyIntelligence.MoodPreference.values().forEach { moodPref ->
          FilterChip(
            selected = afkState.moodPreference == moodPref,
            onClick = { AfkAutoChatAgent.selectMoodPreference(context, moodPref) },
            label = { Text(if (isBn) moodPref.labelBn else moodPref.labelEn) },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("afk_mood_chip_${moodPref.id}"),
          )
        }
      }

      HorizontalDivider()

      // Smart All-Chat Apps Switch
      Row(
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
          Text(
            text = if (isBn) "সব চ্যাট অ্যাপ সাপোর্ট (স্মার্ট ডিটেকশন)" else "All Chat Apps Smart Detection",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = if (isBn) {
              "WhatsApp, imo, Messenger, Instagram, Telegram সহ যেকোনো চ্যাট অ্যাপ নিজেই চিনে নেবে"
            } else {
              "Supports 18+ messengers plus smart layout detection in other chat apps"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = afkState.allChatAppsEnabled,
          onCheckedChange = { AfkAutoChatAgent.setAllChatAppsEnabled(context, it) },
          modifier = Modifier.testTag("afk_all_chat_switch"),
        )
      }

      // Up/Down History Scroll Reader Switch
      Row(
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
          Text(
            text = if (isBn) "আগের চ্যাট স্ক্রল করে পড়া" else "Scroll Up & Down History Reader",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = if (isBn) {
              "চ্যাট খুললে উপরে স্ক্রল করে আগের কথা পড়ে নিচে ফিরে এসে সঠিক উত্তর দেয়"
            } else {
              "Reads earlier messages above on open or gap, then scrolls back down to reply"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = afkState.scrollHistoryEnabled,
          onCheckedChange = { AfkAutoChatAgent.setScrollHistoryEnabled(context, it) },
          modifier = Modifier.testTag("afk_scroll_history_switch"),
        )
      }

      Button(
        onClick = { AfkAutoChatAgent.toggle(context) },
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("afk_studio_toggle_button"),
        shape = RoundedCornerShape(14.dp),
        colors = if (afkState.enabled) {
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
          )
        } else {
          ButtonDefaults.buttonColors()
        },
      ) {
        Icon(
          imageVector = if (afkState.enabled) Icons.Filled.PowerSettingsNew else Icons.Filled.AutoAwesome,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = if (afkState.enabled) {
            if (isBn) "অটো-রিপ্লাই বন্ধ করুন (ফিরে এসেছি)" else "Stop Auto-Reply (I'm Back)"
          } else {
            if (isBn) "স্মার্ট অটো-রিপ্লাই চালু করুন" else "Start Smart Auto-Reply"
          },
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}
