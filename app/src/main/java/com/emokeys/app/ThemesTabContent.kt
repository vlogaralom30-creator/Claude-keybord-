package com.emokeys.app

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.emokeys.app.robot.EmoBrainHub
import com.emokeys.app.robot.EmoSoundSynth
import com.emokeys.app.robot.EmoTone

@Composable
fun ThemesTabContent(
  isBn: Boolean,
  appearance: AppAppearanceState,
  refreshKey: Int,
  onChanged: () -> Unit,
  onShowMessage: (String) -> Unit,
  openAiThemeStudio: Boolean = false,
  onAiThemeStudioConsumed: () -> Unit = {},
) {
  val ctx = LocalContext.current
  var localRefresh by remember { mutableIntStateOf(0) }
  val effectiveRefreshKey = refreshKey + localRefresh
  val resolvedTheme = remember(effectiveRefreshKey, appearance.activeThemeId) { ThemeStore.resolve(ctx) }
  val savedAiCount = remember(effectiveRefreshKey) { AiThemeStore.listThemes(ctx).size }
  val activeIconVariant = remember(appearance) { LauncherIconController.resolveDesiredVariant(appearance) }
  val pendingIconKey by LauncherIconController.pendingVariantKey.collectAsState()
  val hasPendingExitUpdate = pendingIconKey != null || LauncherIconController.hasPendingUpdate(ctx, activeIconVariant)

  var showAiStudio by remember { mutableStateOf(false) }
  var editingAiTheme by remember { mutableStateOf<AiGeneratedTheme?>(null) }
  var pendingStudioMedia by remember { mutableStateOf<AttachedAiMedia?>(null) }

  LaunchedEffect(openAiThemeStudio) {
    if (openAiThemeStudio) {
      editingAiTheme = null
      pendingStudioMedia = null
      showAiStudio = true
      onAiThemeStudioConsumed()
    }
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(14.dp),
    modifier = Modifier.fillMaxWidth().testTag("themes_tab_content"),
  ) {
    ElevatedCard(
      modifier = Modifier.fillMaxWidth().testTag("ai_theme_generator_card"),
      colors = CardDefaults.elevatedCardColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
      ),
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
            icon = Icons.Filled.AutoAwesome,
            title = if (isBn) "✨ AI থিম জেনারেটর" else "✨ AI Theme Generator",
          )
          Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(99.dp),
          ) {
            Text(
              text = if (isBn) "$savedAiCount টি সেভড" else "$savedAiCount saved",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }
        Text(
          text = if (isBn) {
            "পছন্দের রঙ, স্টাইল, অ্যানিমেটেড ওয়ালপেপার, ট্যাপ ইফেক্ট ও লেআউট লিখে AI দিয়ে একদম নতুন কিবোর্ড থিম বানান ও এডিট করুন।"
          } else {
            "Describe any mood, colors, key style, animated canvas wallpaper, or layout — Gemini designs and lets you fine-tune it live."
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
          onClick = {
            editingAiTheme = null
            pendingStudioMedia = null
            showAiStudio = true
          },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("ai_theme_generator_open_btn"),
        ) {
          Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.size(8.dp))
          Text(if (isBn) "নতুন AI থিম তৈরি করুন" else "Create Custom AI Theme")
        }
      }
    }

    ThemePickerCard(
      refreshKey = effectiveRefreshKey,
      onChanged = onChanged,
      onOpenAiStudio = { existing ->
        editingAiTheme = existing
        pendingStudioMedia = null
        showAiStudio = true
      },
    )

    LiveWallpaperStudioCard(
      isBn = isBn,
      refreshKey = effectiveRefreshKey,
      onChanged = onChanged,
      onShowMessage = onShowMessage,
      onDesignAiWithPhoto = { media ->
        editingAiTheme = null
        pendingStudioMedia = media
        showAiStudio = true
      },
    )

    ElevatedCard(
      modifier = Modifier.fillMaxWidth().testTag("app_theme_icon_sync_card"),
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
            icon = Icons.Filled.Palette,
            title = if (isBn) "অ্যাপ কালার ও ইমো আইকন সিঙ্ক" else "App Theme & EMO Icon Sync",
          )
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(99.dp),
          ) {
            Text(
              text = "${resolvedTheme.emoji} ${resolvedTheme.name}",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }

        PreferenceToggleRow(
          title = if (isBn) "ইমো থিমের সাথে অ্যাপের রঙ বদলান" else "Sync App Colors with EMO Theme",
          subtitle = if (isBn) {
            "চালু থাকলে কিবোর্ডের EMO থিম অনুযায়ী অ্যাপের রঙ বদলাবে; বন্ধ করলে সফট লাইট-পার্পল থাকবে"
          } else {
            "Harmonizes app surfaces to your active EMO theme; turn off to stay in Soft Light Purple"
          },
          checked = appearance.syncAppColorWithEmo,
          testTag = "toggle_sync_app_color",
          onCheckedChange = { enabled ->
            AppAppearancePrefs.setSyncAppColorWithEmo(ctx, enabled)
            onChanged()
          },
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(activeIconVariant.previewBgHex))
                .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
              contentAlignment = Alignment.Center,
            ) {
              Image(
                painter = painterResource(id = activeIconVariant.previewForegroundRes),
                contentDescription = activeIconVariant.label(isBn),
                modifier = Modifier.size(38.dp),
              )
            }
            Column {
              Text(
                text = if (isBn) "ইমো ফেস অনুযায়ী অ্যাপ আইকন" else "Auto EMO-Face App Icon",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
              )
              Text(
                text = when {
                  hasPendingExitUpdate -> if (isBn) {
                    "নির্বাচিত: ${activeIconVariant.label(true)} (অ্যাপ থেকে বের হলেই আইকন আপডেট হবে)"
                  } else {
                    "Selected: ${activeIconVariant.label(false)} (updates home icon when you exit)"
                  }
                  appearance.syncAppIconWithEmo -> if (isBn) {
                    "সক্রিয়: ${activeIconVariant.label(true)} (বের হলে অটো আপডেট হয়)"
                  } else {
                    "Active: ${activeIconVariant.label(false)} (auto-updates on exit)"
                  }
                  else -> if (isBn) {
                    "ম্যানুয়াল আইকন: ${activeIconVariant.label(true)}"
                  } else {
                    "Manual icon: ${activeIconVariant.label(false)}"
                  }
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (hasPendingExitUpdate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Switch(
            checked = appearance.syncAppIconWithEmo,
            onCheckedChange = { enabled ->
              AppAppearancePrefs.setSyncAppIconWithEmo(ctx, enabled, applyIconNow = true)
              val nextVariant = LauncherIconController.resolveDesiredVariant(AppAppearancePrefs.state.value)
              onShowMessage(
                if (isBn) "অ্যাপ আইকন সেভ হয়েছে: ${nextVariant.label(true)} — বের হলেই আপডেট হবে"
                else "Saved ${nextVariant.label(false)} — home icon updates after you leave the app"
              )
              onChanged()
            },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("toggle_sync_app_icon"),
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = if (isBn) "যেকোনো ইমো ফেস আইকন প্রিভিউ ও সেট করুন:" else "Preview or pick a home-screen EMO face icon:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth().testTag("launcher_icon_grid_2col"),
        ) {
          LauncherIconController.IconVariant.entries.toList().chunked(2).forEach { pair ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              pair.forEach { variant ->
                val selected = activeIconVariant == variant
                Surface(
                  color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                  shape = RoundedCornerShape(14.dp),
                  border = BorderStroke(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                  ),
                  modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                      AppAppearancePrefs.setSyncAppIconWithEmo(ctx, false, applyIconNow = false)
                      AppAppearancePrefs.setManualIconKey(ctx, variant.key, applyIconNow = true)
                      if (AssistantPrefs.emoVoiceSfxEnabled(ctx)) {
                        EmoSoundSynth.play(EmoTone.HAPPY_CHIRP)
                      }
                      EmoBrainHub.triggerTapHop()
                      Toast.makeText(
                        ctx,
                        if (isBn) "আইকন সেভ হয়েছে: ${variant.label(true)} — বের হলেই আপডেট হবে"
                        else "Saved ${variant.label(false)} — home icon will update when you exit",
                        Toast.LENGTH_SHORT
                      ).show()
                      onChanged()
                    }
                    .testTag("launcher_icon_variant_${variant.key.lowercase()}"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Box(
                      modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(variant.previewBgHex)),
                      contentAlignment = Alignment.Center,
                    ) {
                      Image(
                        painter = painterResource(id = variant.previewForegroundRes),
                        contentDescription = variant.label(isBn),
                        modifier = Modifier.size(30.dp),
                      )
                    }
                    Text(
                      text = variant.label(isBn),
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                      color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                    if (selected) {
                      Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = if (isBn) "সক্রিয় আইকন" else "Active icon",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  }
                }
              }
              if (pair.size == 1) {
                Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        }
      }
    }

    EmoSmartScreenCoachCard(
      activeEmoForm = appearance.activeEmoForm,
      isBn = isBn,
      refreshKey = effectiveRefreshKey,
      onShowMessage = onShowMessage,
    )

    Spacer(modifier = Modifier.height(4.dp))
  }

  if (showAiStudio) {
    AiThemeStudioDialog(
      initialTheme = editingAiTheme,
      initialAttachedMedia = pendingStudioMedia,
      isBn = isBn,
      sizing = appearance.sizing,
      onDismiss = {
        showAiStudio = false
        pendingStudioMedia = null
      },
      onSavedAndApplied = { saved ->
        showAiStudio = false
        pendingStudioMedia = null
        localRefresh++
        onChanged()
        onShowMessage(
          if (isBn) "✨ AI থিম সক্রিয় হয়েছে: ${saved.emoji} ${saved.name}"
          else "✨ AI Theme active: ${saved.emoji} ${saved.name}",
        )
      },
    )
  }
}
