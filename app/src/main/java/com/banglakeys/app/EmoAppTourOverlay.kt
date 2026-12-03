package com.banglakeys.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.banglakeys.app.robot.EmoForm
import com.banglakeys.app.robot.EmoSoundSynth
import com.banglakeys.app.robot.EmoTone
import com.banglakeys.app.robot.FaceId
import com.banglakeys.app.robot.HdEyeStyle
import com.banglakeys.app.robot.RobotBodyMove

private data class EmoTourStep(
  val tab: MainAppTab,
  val move: RobotBodyMove,
  val face: FaceId,
  val hdStyle: HdEyeStyle,
  val badgeEn: String,
  val badgeBn: String,
  val titleEn: String,
  val titleBn: String,
  val bodyEn: String,
  val bodyBn: String,
  val hintBottom: Boolean,
)

private val tourSteps = listOf(
  EmoTourStep(
    tab = MainAppTab.HOME,
    move = RobotBodyMove.JUMP_WAVE,
    face = FaceId.BEAMING,
    hdStyle = HdEyeStyle.SPARKLE,
    badgeEn = "Step 1 · Home & Setup",
    badgeBn = "ধাপ ১ · হোম ও সেটআপ",
    titleEn = "Hi! I'm your EMO companion 👋",
    titleBn = "হাই! আমি আপনার ইমো সঙ্গী 👋",
    bodyEn = "Start on the Home tab: tap 1. Enable Keyboard and 2. Select Keyboard to activate EMO Keys across your phone, then test Bangla & English right here.",
    bodyBn = "হোম ট্যাব থেকে ১. কিবোর্ড চালু ও ২. কিবোর্ড বেছে নিয়ে সব অ্যাপে ব্যবহার শুরু করুন, আর নিচেই বাংলা-ইংরেজি টাইপ করে পরীক্ষা করুন।",
    hintBottom = true,
  ),
  EmoTourStep(
    tab = MainAppTab.HOME,
    move = RobotBodyMove.PARTY_BOUNCE,
    face = FaceId.HYPED,
    hdStyle = HdEyeStyle.PEEK,
    badgeEn = "Step 2 · Smart Screen Roam",
    badgeBn = "ধাপ ২ · স্মার্ট স্ক্রিন রোম",
    titleEn = "I can hop out onto your screen! 🐾",
    titleBn = "আমি কিবোর্ড থেকে স্ক্রিনে ঘুরে বেড়াতে পারি! 🐾",
    bodyEn = "When I roam your screen, the keyboard stays clean with a quick strip icon to call me back. Poke me to make me dash, hold to drag me, and during videos I gently park in the corner.",
    bodyBn = "স্ক্রিনে বের হলে কিবোর্ড পরিষ্কার থাকে আর স্ট্রিপের ছোট আইকনে চাপলেই ফিরে আসি। খোঁচা দিলে দৌড়ে পালাই, ধরে রাখলে সরানো যায়, আর ভিডিও দেখলে কোণায় সরে থাকি।",
    hintBottom = true,
  ),
  EmoTourStep(
    tab = MainAppTab.THEMES,
    move = RobotBodyMove.HEAD_TILT,
    face = FaceId.CURIOUS,
    hdStyle = HdEyeStyle.GLANCE,
    badgeEn = "Step 3 · Themes & App Icon",
    badgeBn = "ধাপ ৩ · থিম ও অ্যাপ আইকন",
    titleEn = "Themes sync app colors & launcher icon! 🎨",
    titleBn = "ইমো থিমের সাথে অ্যাপের রঙ ও আইকন বদলায়! 🎨",
    bodyEn = "Pick from 9 cute EMO characters (Numi Star, Eve Pearl, Zuki Fox, Ghostie Puff, Cloudie Sky & more) plus colorful themes. Toggle App Color Sync or Auto EMO-Face Launcher Icon right at the top.",
    bodyBn = "নুমি স্টার, ইভ পার্ল, জুকি ফক্স, ঘোস্টি পাফ, ক্লাউডি স্কাই সহ ৯টি কিউট ইমো ও রঙিন থিম বেছে নিন। চাইলে থিম অনুযায়ী অ্যাপের রঙ ও হোম-স্ক্রিন আইকন অটো বদলাবে।",
    hintBottom = false,
  ),
  EmoTourStep(
    tab = MainAppTab.SIZE,
    move = RobotBodyMove.SHY_PEEK,
    face = FaceId.JOY,
    hdStyle = HdEyeStyle.STAR_POP,
    badgeEn = "Step 4 · Size Studio",
    badgeBn = "ধাপ ৪ · সাইজ স্টুডিও",
    titleEn = "Tune keyboard height, icons & spacing! 📐",
    titleBn = "কিবোর্ড, আইকন ও লেখার সাইজ ইচ্ছামতো সেট করুন! 📐",
    bodyEn = "Use Compact, Balanced, or Comfort Large presets—or adjust Keyboard Height, Key & Strip Icon Size, Font Scale, Key Spacing, and EMO Size while watching the live preview above.",
    bodyBn = "এক ট্যাপে ছোট, সুষম বা বড় প্রিসেট বেছে নিন—অথবা উপরের লাইভ প্রিভিউ দেখে কী উচ্চতা, আইকন সাইজ, অক্ষর ও ফাঁকা জায়গা মনের মতো ঠিক করুন।",
    hintBottom = false,
  ),
  EmoTourStep(
    tab = MainAppTab.OTHERS,
    move = RobotBodyMove.HAPPY_SPIN,
    face = FaceId.UWU,
    hdStyle = HdEyeStyle.SPARKLE,
    badgeEn = "Step 5 · Language, Tools & Tour",
    badgeBn = "ধাপ ৫ · ভাষা, টুলস ও ট্যুর",
    titleEn = "Everything extra lives in Others ✨",
    titleBn = "ভাষা, ভয়েস, নোটপ্যাড ও সেটিংস এখানে ✨",
    bodyEn = "Switch between English & বাংলা anytime, fine-tune Key Effects, open EMO Voice Control Center or Learning Mode, and replay this interactive tour whenever you need help!",
    bodyBn = "যেকোনো সময় বাংলা বা ইংরেজি ভাষা বদলান, কী ইফেক্ট, ভয়েস কমান্ড, নোটপ্যাড ও ইমো লার্নিং খুলুন—আর দরকার হলেই এই ট্যুর আবার চালু করুন!",
    hintBottom = true,
  ),
)

@Composable
fun EmoAppTourOverlay(
  isBn: Boolean,
  emoForm: EmoForm,
  onSelectTab: (MainAppTab) -> Unit,
  onFinish: (completed: Boolean) -> Unit,
) {
  val ctx = LocalContext.current
  var stepIndex by remember { mutableIntStateOf(0) }
  val step = tourSteps[stepIndex]

  BackHandler(enabled = true) {
    onFinish(true)
  }

  LaunchedEffect(stepIndex) {
    onSelectTab(step.tab)
    if (AssistantPrefs.emoVoiceSfxEnabled(ctx)) {
      EmoSoundSynth.play(
        if (stepIndex == tourSteps.lastIndex) EmoTone.CUTE_GIGGLE else EmoTone.HAPPY_CHIRP
      )
    }
  }

  val blockerInteraction = remember { MutableInteractionSource() }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = 0.46f))
      .clickable(interactionSource = blockerInteraction, indication = null) { /* Consume backdrop taps */ }
      .windowInsetsPadding(WindowInsets.safeDrawing)
      .padding(horizontal = 16.dp, vertical = 14.dp)
      .testTag("emo_tour_overlay"),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 520.dp)
        .align(if (step.hintBottom) Alignment.BottomCenter else Alignment.Center)
        .padding(bottom = if (step.hintBottom) 84.dp else 0.dp),
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy((-14).dp),
      ) {
        // Floating animated EMO companion mascot perched on the spotlight speech card
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = CircleShape,
          border = BorderStroke(2.5.dp, MaterialTheme.colorScheme.surface),
          shadowElevation = 8.dp,
          modifier = Modifier.size(86.dp).testTag("emo_tour_mascot"),
        ) {
          LiveEmoCompanionAvatar(
            emoForm = emoForm,
            move = step.move,
            face = step.face,
            hdStyle = step.hdStyle,
            modifier = Modifier.size(82.dp).padding(4.dp),
            onTap = {
              if (AssistantPrefs.emoVoiceSfxEnabled(ctx)) {
                EmoSoundSynth.play(EmoTone.CUTE_GIGGLE)
              }
            },
          )
        }

        ElevatedCard(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
          shape = RoundedCornerShape(24.dp),
          elevation = CardDefaults.elevatedCardElevation(defaultElevation = 10.dp),
        ) {
          Column(
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(99.dp),
              ) {
                Text(
                  text = if (isBn) step.badgeBn else step.badgeEn,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = "${stepIndex + 1} / ${tourSteps.size}",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  fontWeight = FontWeight.SemiBold,
                )
                IconButton(
                  onClick = { onFinish(true) },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("emo_tour_close"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = if (isBn) "ট্যুর বন্ধ করুন" else "Close tour",
                  )
                }
              }
            }

            AnimatedContent(
              targetState = step,
              transitionSpec = { fadeIn() togetherWith fadeOut() },
              label = "tour_step_copy",
            ) { cur ->
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = if (isBn) cur.titleBn else cur.titleEn,
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = if (isBn) cur.bodyBn else cur.bodyEn,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            // Progress dots
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              tourSteps.forEachIndexed { idx, _ ->
                val active = idx == stepIndex
                Box(
                  modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .height(7.dp)
                    .width(if (active) 22.dp else 7.dp)
                    .clip(CircleShape)
                    .background(
                      if (active) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.outlineVariant
                    ),
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (stepIndex == 0) {
                TextButton(
                  onClick = { onFinish(true) },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("emo_tour_skip"),
                ) {
                  Text(if (isBn) "বাদ দিন" else "Skip")
                }
              } else {
                OutlinedButton(
                  onClick = { stepIndex = (stepIndex - 1).coerceAtLeast(0) },
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("emo_tour_back"),
                ) {
                  Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(if (isBn) "পেছনে" else "Back")
                }
              }

              val isLast = stepIndex == tourSteps.lastIndex
              Button(
                onClick = {
                  if (isLast) {
                    onSelectTab(MainAppTab.HOME)
                    onFinish(true)
                  } else {
                    stepIndex += 1
                  }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.minimumInteractiveComponentSize().testTag("emo_tour_next"),
              ) {
                Text(
                  if (isLast) (if (isBn) "সম্পন্ন" else "Finish")
                  else (if (isBn) "পরবর্তী" else "Next")
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                  imageVector = if (isLast) Icons.Filled.Check else Icons.AutoMirrored.Filled.ArrowForward,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}
