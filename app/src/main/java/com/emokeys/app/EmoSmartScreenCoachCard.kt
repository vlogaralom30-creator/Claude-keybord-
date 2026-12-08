package com.emokeys.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.emokeys.app.robot.EmoForm
import com.emokeys.app.robot.FaceId
import com.emokeys.app.robot.HdEyeStyle
import com.emokeys.app.robot.RobotBodyMove
import kotlinx.coroutines.delay

/**
 * Interactive Theme Smart-Screen & AI Speed Hub:
 *  - Shows EMO live holding its illuminated Coach Board + smooth scrolling subtitle.
 *  - Lets users test live coach presets (Thinking, AI Limit, Setting Off, App Tip, Live Check).
 *  - Exposes Flash-Lite Turbo AI & Keyboard EMO Coach toggles.
 *  - Audits API Key, Accessibility, Mic, Overlay, and Internet with 1-tap Fix actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmoSmartScreenCoachCard(
    activeEmoForm: EmoForm,
    isBn: Boolean,
    refreshKey: Int,
    onShowMessage: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val coachMessage by EmoKeyboardCoachHub.activeMessage.collectAsState()
    val syncedCoachEnabled by EmoKeyboardCoachHub.coachSettingEnabled.collectAsState()
    var fastAiEnabled by remember { mutableStateOf(AssistantPrefs.fastAiModeEnabled(ctx)) }
    var coachEnabled by remember { mutableStateOf(AssistantPrefs.emoKeyboardCoachEnabled(ctx)) }
    var selectedPreset by remember { mutableStateOf(EmoKeyboardCoachHub.ThemePreviewPreset.LIVE_DIAGNOSTICS) }
    var healthTick by remember { mutableIntStateOf(0) }
    var clockNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val health = remember(refreshKey, healthTick) {
        EmoKeyboardCoachHub.inspectSystemHealth(ctx)
    }

    LaunchedEffect(Unit) {
        coachEnabled = EmoKeyboardCoachHub.syncCoachSetting(ctx)
    }

    LaunchedEffect(syncedCoachEnabled) {
        coachEnabled = AssistantPrefs.emoKeyboardCoachEnabled(ctx)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        fastAiEnabled = AssistantPrefs.fastAiModeEnabled(ctx)
        coachEnabled = EmoKeyboardCoachHub.syncCoachSetting(ctx)
        healthTick++
    }

    LaunchedEffect(coachMessage?.id, coachMessage?.cooldownUntilMs) {
        while (coachMessage != null) {
            clockNowMs = System.currentTimeMillis()
            delay(500L)
        }
    }

    val liveMsg = coachMessage?.takeIf { !it.isExpired(clockNowMs) }
    val displayBoardTitle = liveMsg?.boardTitle
        ?: if (health.missingCount == 0) "READY ✓" else "${health.missingCount} FIX!"
    val displaySubtitle = liveMsg?.resolvedSubtitle(isBn, clockNowMs)
        ?: if (health.missingCount == 0) {
            if (isBn) {
                "সব সিস্টেম চালু আছে বস! Flash-Lite AI, অ্যাক্সেসিবিলিটি ও ভয়েস ১০০% প্রস্তুত ⚡"
            } else {
                "Shob ready Boss! Flash-Lite AI, Accessibility & Voice 100% active ⚡"
            }
        } else {
            val firstIssue = health.issues.firstOrNull { !it.isHealthy }
            if (firstIssue != null) {
                if (isBn) "${firstIssue.titleBangla} — নিচে ট্যাপ করে ঠিক করো"
                else "${firstIssue.titleBanglish} — niche tap kore on koro"
            } else ""
        }
    val severityAccent = when (liveMsg?.severity) {
        EmoKeyboardCoachHub.CoachSeverity.LIMIT_EXHAUSTED -> Color(0xFFFF9800)
        EmoKeyboardCoachHub.CoachSeverity.ERROR -> Color(0xFFFF4D6D)
        EmoKeyboardCoachHub.CoachSeverity.MISSING_SETTING -> Color(0xFFFFB300)
        EmoKeyboardCoachHub.CoachSeverity.THINKING -> Color(0xFF38E8FF)
        EmoKeyboardCoachHub.CoachSeverity.COACHING_TIP -> Color(0xFF00E676)
        EmoKeyboardCoachHub.CoachSeverity.READY -> Color(0xFF4CAF50)
        null -> if (health.missingCount == 0) MaterialTheme.colorScheme.primary else Color(0xFFFF9800)
    }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth().testTag("emo_smart_screen_coach_card"),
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
                    icon = Icons.Filled.SmartToy,
                    title = if (isBn) "ইমো স্মার্ট বোর্ড ও এআই স্পিড" else "EMO Smart-Screen & AI Speed",
                )
                IconButton(
                    onClick = {
                        healthTick++
                        EmoKeyboardCoachHub.previewForThemeScreen(
                            EmoKeyboardCoachHub.ThemePreviewPreset.LIVE_DIAGNOSTICS,
                            ctx,
                        )
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("smart_screen_refresh_health"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = if (isBn) "রিফ্রেশ" else "Refresh health",
                    )
                }
            }

            // Live EMO Companion Smart-Screen Stage
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.2.dp, severityAccent.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().testTag("smart_screen_stage"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LiveEmoCompanionAvatar(
                        emoForm = activeEmoForm,
                        move = when (liveMsg?.severity) {
                            EmoKeyboardCoachHub.CoachSeverity.THINKING -> RobotBodyMove.HEAD_TILT
                            EmoKeyboardCoachHub.CoachSeverity.LIMIT_EXHAUSTED,
                            EmoKeyboardCoachHub.CoachSeverity.MISSING_SETTING -> RobotBodyMove.HEAD_TILT
                            EmoKeyboardCoachHub.CoachSeverity.ERROR -> RobotBodyMove.DIZZY_WOBBLE
                            else -> RobotBodyMove.JUMP_WAVE
                        },
                        face = EmoKeyboardCoachHub.activeBoardFace(clockNowMs) ?: FaceId.BEAMING,
                        hdStyle = HdEyeStyle.SPARKLE,
                        modifier = Modifier.size(96.dp).testTag("smart_screen_live_avatar"),
                        onTap = {
                            EmoKeyboardCoachHub.previewForThemeScreen(
                                EmoKeyboardCoachHub.ThemePreviewPreset.LIVE_DIAGNOSTICS,
                                ctx,
                            )
                        },
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                color = severityAccent.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(99.dp),
                            ) {
                                Text(
                                    text = displayBoardTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = severityAccent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                            Text(
                                text = if (fastAiEnabled) "⚡ Flash-Lite" else "Standard AI",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        // Scrolling Subtitle Ticker preview matching the keyboard strip
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().testTag("smart_screen_subtitle_ticker"),
                        ) {
                            Text(
                                text = displaySubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                                    .basicMarquee(iterations = Int.MAX_VALUE),
                            )
                        }

                        val fixAction = liveMsg?.fixAction
                            ?: health.issues.firstOrNull { !it.isHealthy }?.fixAction
                            ?: EmoKeyboardCoachHub.FixAction.NONE
                        val fixLabel = liveMsg?.resolvedFixLabel(isBn)
                            ?: health.issues.firstOrNull { !it.isHealthy }?.let {
                                if (isBn) it.fixLabelBangla else it.fixLabelBanglish
                            }

                        if (fixAction != EmoKeyboardCoachHub.FixAction.NONE && !fixLabel.isNullOrBlank()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        executeThemeCoachFix(ctx, fixAction, isBn, onShowMessage)
                                        healthTick++
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("smart_screen_fix_cta"),
                                ) {
                                    Text(fixLabel)
                                }
                                if (liveMsg != null) {
                                    IconButton(
                                        onClick = { EmoKeyboardCoachHub.dismissCurrent() },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("smart_screen_clear_msg"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = if (isBn) "মুছুন" else "Clear",
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Interactive Board Preset Tester
            Text(
                text = if (isBn) "🎬 থিম স্ক্রিনে EMO বোর্ড ও সাবটাইটেল পরীক্ষা করো:"
                else "🎬 Test EMO Coach Board & Subtitle Modes:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val presets = listOf(
                    EmoKeyboardCoachHub.ThemePreviewPreset.LIVE_DIAGNOSTICS to (if (isBn) "🔍 লাইভ চেক" else "🔍 Live Check"),
                    EmoKeyboardCoachHub.ThemePreviewPreset.THINKING_REPLY to (if (isBn) "💭 ভাবছে" else "💭 Vabteche"),
                    EmoKeyboardCoachHub.ThemePreviewPreset.AI_LIMIT to (if (isBn) "⏳ AI লিমিট" else "⏳ AI Limit"),
                    EmoKeyboardCoachHub.ThemePreviewPreset.MISSING_SETTING to (if (isBn) "⚙️ সেটিং অফ" else "⚙️ Setting Off"),
                    EmoKeyboardCoachHub.ThemePreviewPreset.APP_TIP to (if (isBn) "💡 অ্যাপ টিপ" else "💡 App Tip"),
                )
                presets.forEach { (preset, label) ->
                    FilterChip(
                        selected = selectedPreset == preset,
                        onClick = {
                            selectedPreset = preset
                            EmoKeyboardCoachHub.previewForThemeScreen(preset, ctx)
                        },
                        label = { Text(label) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("smart_preset_${preset.name.lowercase()}"),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // AI Speed & Keyboard Coach Toggles
            PreferenceToggleRow(
                title = if (isBn) "⚡ ফাস্ট Flash-Lite এআই স্পিড" else "⚡ Fast Flash-Lite AI Turbo",
                subtitle = if (isBn) {
                    "চালু থাকলে AFK অটো-রিপ্লাই, ✨AI ও জার্ভিস আগে দ্রুত Flash-Lite মডেল ও জিরো-থিংকিং ব্যবহার করবে"
                } else {
                    "Prioritizes ultra-fast Flash-Lite with zero-thinking latency for AFK, ✨AI & Jarvis"
                },
                checked = fastAiEnabled,
                testTag = "toggle_fast_ai_mode",
                onCheckedChange = { enabled ->
                    fastAiEnabled = enabled
                    AssistantPrefs.setFastAiModeEnabled(ctx, enabled)
                    healthTick++
                },
            )

            PreferenceToggleRow(
                title = if (isBn) "🪧 সাজেশন বার টিপস ও সেটিং সতর্কতা" else "🪧 Suggestion Bar Tips & Alerts",
                subtitle = if (isBn) {
                    "চালু থাকলে কিবোর্ডের সাজেশন বারে EMO টিপস, সেটিং সাজেশন ও ত্রুটির সতর্কতা দেখাবে"
                } else {
                    "Show EMO coaching tips, missing-setting suggestions & error alerts on the keyboard bar"
                },
                checked = coachEnabled,
                testTag = "toggle_emo_keyboard_coach",
                onCheckedChange = { enabled ->
                    coachEnabled = enabled
                    AssistantPrefs.setEmoKeyboardCoachEnabled(ctx, enabled)
                    healthTick++
                },
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Live System Readiness Checklist with 1-tap fixes
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = if (isBn) "লাইভ রেডিনেস ও ১-ট্যাপ ফিক্স" else "Live Readiness & 1-Tap Fixes",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                health.issues.forEach { issue ->
                    Surface(
                        color = if (issue.isHealthy) {
                            MaterialTheme.colorScheme.surfaceContainer
                        } else {
                            Color(0xFFFF9800).copy(alpha = 0.12f)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("readiness_${issue.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (issue.isHealthy) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = if (issue.isHealthy) Color(0xFF4CAF50) else Color(0xFFFF9800),
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = if (isBn) issue.titleBangla else issue.titleBanglish,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            if (!issue.isHealthy) {
                                FilledTonalButton(
                                    onClick = {
                                        executeThemeCoachFix(ctx, issue.fixAction, isBn, onShowMessage)
                                        healthTick++
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("fix_${issue.id}"),
                                ) {
                                    Text(if (isBn) issue.fixLabelBangla else issue.fixLabelBanglish)
                                }
                            } else {
                                Text(
                                    text = if (isBn) "চালু" else "OK",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF4CAF50),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun executeThemeCoachFix(
    ctx: Context,
    action: EmoKeyboardCoachHub.FixAction,
    isBn: Boolean,
    onShowMessage: (String) -> Unit,
) {
    when (action) {
        EmoKeyboardCoachHub.FixAction.OPEN_API_VAULT -> {
            ctx.startActivity(
                Intent(ctx, AssistantActivity::class.java)
                    .putExtra(AssistantActivity.EXTRA_OPEN_API_VAULT, true)
            )
        }
        EmoKeyboardCoachHub.FixAction.OPEN_ASSISTANT_SETUP -> {
            SetupGuidance.openAction(ctx, SetupGuidance.GuideAction.OPEN_ASSISTANT_SETUP)
        }
        EmoKeyboardCoachHub.FixAction.OPEN_ACCESSIBILITY -> {
            val opened = runCatching {
                ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }.isSuccess
            if (!opened) {
                SetupGuidance.openAction(ctx, SetupGuidance.GuideAction.OPEN_ASSISTANT_SETUP)
            }
        }
        EmoKeyboardCoachHub.FixAction.OPEN_OVERLAY -> {
            val opened = runCatching {
                ctx.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${ctx.packageName}"),
                    )
                )
            }.isSuccess
            if (!opened) {
                SetupGuidance.openAction(ctx, SetupGuidance.GuideAction.OPEN_ASSISTANT_SETUP)
            }
        }
        EmoKeyboardCoachHub.FixAction.REQUEST_MIC -> {
            SetupGuidance.openAction(ctx, SetupGuidance.GuideAction.REQUEST_VOICE_PERMISSION)
        }
        EmoKeyboardCoachHub.FixAction.OPEN_WIFI -> {
            SetupGuidance.openAction(ctx, SetupGuidance.GuideAction.OPEN_WIFI_SETTINGS)
        }
        EmoKeyboardCoachHub.FixAction.OPEN_SECRET_SETTINGS -> {
            SetupGuidance.openAction(ctx, SetupGuidance.GuideAction.OPEN_SECRET_SETTINGS)
        }
        EmoKeyboardCoachHub.FixAction.TOGGLE_AFK -> {
            AfkAutoChatAgent.toggle(ctx)
            onShowMessage(
                if (isBn) "AFK অবস্থা পরিবর্তন হয়েছে" else "Toggled AFK Auto-Reply"
            )
        }
        EmoKeyboardCoachHub.FixAction.TRIGGER_AI_REPLY,
        EmoKeyboardCoachHub.FixAction.START_VOICE,
        EmoKeyboardCoachHub.FixAction.OPEN_THEMES_COACH -> {
            Toast.makeText(
                ctx,
                if (isBn) "কিবোর্ড খুলে উপরের ✨AI / 🎤 বাটনে ট্যাপ করো!"
                else "Open the keyboard in any chat & tap ✨AI or 🎤!",
                Toast.LENGTH_SHORT,
            ).show()
        }
        EmoKeyboardCoachHub.FixAction.OPEN_UPDATES_HUB -> {
            WebFeedRepository.markAllSeen(ctx)
            val snap = WebFeedRepository.snapshot.value
            val targetUrl = snap?.latestBanner?.url ?: AssistantPrefs.webFeedBaseUrl(ctx)
            WebFeedRepository.openUrlInBrowser(ctx, targetUrl)
        }
        EmoKeyboardCoachHub.FixAction.OPEN_TIKTOK_MEDIA -> {
            TikTokDownloadCoordinator.openSavedMedia(ctx)
        }
        EmoKeyboardCoachHub.FixAction.NONE -> Unit
    }
}
