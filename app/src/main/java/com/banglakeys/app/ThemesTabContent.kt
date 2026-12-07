package com.banglakeys.app

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Palette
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.banglakeys.app.robot.EmoBrainHub
import com.banglakeys.app.robot.EmoSoundSynth
import com.banglakeys.app.robot.EmoTone

@Composable
fun ThemesTabContent(
  isBn: Boolean,
  appearance: AppAppearanceState,
  refreshKey: Int,
  onChanged: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val ctx = LocalContext.current
  val resolvedTheme = remember(refreshKey, appearance.activeThemeId) { ThemeStore.resolve(ctx) }
  val activeIconVariant = remember(appearance) { LauncherIconController.resolveDesiredVariant(appearance) }
  val pendingIconKey by LauncherIconController.pendingVariantKey.collectAsState()
  val hasPendingExitUpdate = pendingIconKey != null || LauncherIconController.hasPendingUpdate(ctx, activeIconVariant)

  Column(
    verticalArrangement = Arrangement.spacedBy(14.dp),
    modifier = Modifier.fillMaxWidth().testTag("themes_tab_content"),
  ) {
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

        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          LauncherIconController.IconVariant.entries.forEach { variant ->
            val selected = activeIconVariant == variant
            Surface(
              color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
              shape = RoundedCornerShape(16.dp),
              border = BorderStroke(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
              ),
              modifier = Modifier
                .width(86.dp)
                .clip(RoundedCornerShape(16.dp))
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
              Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Box(
                  modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(variant.previewBgHex)),
                  contentAlignment = Alignment.Center,
                ) {
                  Image(
                    painter = painterResource(id = variant.previewForegroundRes),
                    contentDescription = variant.label(isBn),
                    modifier = Modifier.size(36.dp),
                  )
                }
                Text(
                  text = variant.label(isBn),
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }

    EmoSmartScreenCoachCard(
      activeEmoForm = appearance.activeEmoForm,
      isBn = isBn,
      refreshKey = refreshKey,
      onShowMessage = onShowMessage,
    )

    LiveWallpaperStudioCard(
      isBn = isBn,
      refreshKey = refreshKey,
      onChanged = onChanged,
      onShowMessage = onShowMessage,
    )

    ThemePickerCard(refreshKey = refreshKey, onChanged = onChanged)

    Spacer(modifier = Modifier.height(4.dp))
  }
}
