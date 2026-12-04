package com.banglakeys.app.robot

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.banglakeys.app.AssistantPrefs
import kotlinx.coroutines.delay

fun triggerEmoAbilityWithFeedback(
    ctx: Context,
    form: EmoForm,
    isBn: Boolean,
): AbilityTriggerResult {
    val result = EmoBrainHub.triggerCharacterAbility(form)
    when (result) {
        is AbilityTriggerResult.Triggered -> {
            if (AssistantPrefs.emoVoiceSfxEnabled(ctx)) {
                EmoSoundSynth.play(form.ability.abilityTone)
            }
            EmoHaptics.tapPulse(ctx)
            Toast.makeText(
                ctx,
                "${form.ability.badge} ${form.ability.speech(isBn)}",
                Toast.LENGTH_SHORT,
            ).show()
        }
        is AbilityTriggerResult.OnCooldown -> {
            EmoBrainHub.triggerTapHop()
            if (AssistantPrefs.emoVoiceSfxEnabled(ctx)) {
                EmoSoundSynth.play(EmoTone.WAKE_CHIME)
            }
            val sec = ((result.remainingMs + 999L) / 1000L).coerceAtLeast(1L)
            Toast.makeText(
                ctx,
                if (isBn) "⏳ ${form.ability.title(true)} চার্জ হচ্ছে (${sec}স)"
                else "⏳ ${form.ability.title(false)} recharging (${sec}s)",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    return result
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmoCharacterAbilityCard(
    emoForm: EmoForm,
    isBn: Boolean,
    modifier: Modifier = Modifier,
    cardTagPrefix: String = "hub",
) {
    val ctx = LocalContext.current
    val personality = emoForm.personality
    val ability = emoForm.ability
    val accent = Color(emoForm.accentHex)

    var refreshNonce by remember { mutableIntStateOf(0) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    DisposableEffect(Unit) {
        val listener: () -> Unit = { refreshNonce++ }
        EmoBrainHub.addListener(listener)
        onDispose { EmoBrainHub.removeListener(listener) }
    }

    val cooldownRemaining = remember(refreshNonce, nowMs) {
        EmoBrainHub.abilityRemainingCooldownMs(nowMs)
    }
    val isActiveNow = remember(refreshNonce, nowMs, emoForm) {
        EmoBrainHub.activeAbilityForm == emoForm && EmoBrainHub.isAbilityActive(nowMs)
    }

    LaunchedEffect(refreshNonce, cooldownRemaining, isActiveNow, emoForm) {
        while (EmoBrainHub.abilityRemainingCooldownMs() > 0L || EmoBrainHub.isAbilityActive()) {
            nowMs = System.currentTimeMillis()
            delay(250L)
        }
        nowMs = System.currentTimeMillis()
    }

    val brain = EmoBrainHub.brain
    val energy = remember(refreshNonce, emoForm) { brain.needs.energy }
    val bond = remember(refreshNonce, emoForm) { brain.needs.bond }
    val funVal = remember(refreshNonce, emoForm) { brain.needs.funLevel }
    val curiosity = remember(refreshNonce, emoForm) { brain.curiosity }
    val focusActive = remember(refreshNonce, nowMs) { brain.isStarlightFocusActive(nowMs) }

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${cardTagPrefix}_ability_card"),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        shape = RoundedCornerShape(20.dp),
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
                Column(
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "${emoForm.badge} ${emoForm.label(isBn)} · ${personality.label(isBn)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${ability.badge} ${ability.title(isBn)}" +
                            if (focusActive) {
                                if (isBn) " · ✨ ফোকাস চালু" else " · ✨ Focus On"
                            } else "",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Button(
                    onClick = {
                        triggerEmoAbilityWithFeedback(ctx, emoForm, isBn)
                        nowMs = System.currentTimeMillis()
                        refreshNonce++
                    },
                    enabled = cooldownRemaining <= 0L,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isActiveNow) accent else MaterialTheme.colorScheme.primary,
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${cardTagPrefix}_ability_trigger_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    val sec = ((cooldownRemaining + 999L) / 1000L).coerceAtLeast(1L)
                    val btnLabel = when {
                        isActiveNow -> if (isBn) "চালু!" else "Active!"
                        cooldownRemaining > 0L -> if (isBn) "${sec}স" else "${sec}s"
                        else -> if (isBn) "পাওয়ার" else "Use Power"
                    }
                    Text(
                        text = btnLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PerkPill("⌨️ ${ability.typingPerk(isBn)}")
                PerkPill("🚀 ${ability.overlayPower(isBn)}")
                PerkPill("✨ ${ability.moodBuff(isBn)}")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NeedMiniMeter(
                    label = if (isBn) "এনার্জি" else "Energy",
                    value = energy,
                    accent = accent,
                    modifier = Modifier.weight(1f),
                )
                NeedMiniMeter(
                    label = if (isBn) "বন্ড" else "Bond",
                    value = bond,
                    accent = accent,
                    modifier = Modifier.weight(1f),
                )
                NeedMiniMeter(
                    label = if (isBn) "ফান" else "Fun",
                    value = funVal,
                    accent = accent,
                    modifier = Modifier.weight(1f),
                )
                NeedMiniMeter(
                    label = if (isBn) "কিউরিও" else "Curiosity",
                    value = curiosity,
                    accent = accent,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PerkPill(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
        shape = RoundedCornerShape(10.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun NeedMiniMeter(
    label: String,
    value: Int,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = "$value",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        LinearProgressIndicator(
            progress = { (value / 100f).coerceIn(0f, 1f) },
            color = accent,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape),
        )
    }
}
