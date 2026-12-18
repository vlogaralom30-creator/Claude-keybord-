package com.emokeys.app

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.emokeys.app.robot.EmoBrainHub
import com.emokeys.app.robot.EmoForm
import com.emokeys.app.robot.EmoProp
import com.emokeys.app.robot.EmoRoamingOverlayController
import com.emokeys.app.robot.EmoSoundSynth
import com.emokeys.app.robot.EmoTone
import com.emokeys.app.robot.EmoVisualMode
import com.emokeys.app.robot.HdEyeStyle
import com.emokeys.app.robot.PropSource
import com.emokeys.app.robot.RobotBodyMove
import com.emokeys.app.robot.RobotBodySkin
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * Settings screen-এর "Keyboard Theme" card।
 * Theme বদলালে [onChanged] ডাকা হয় — তখন নিচের live keyboard preview সঙ্গে সঙ্গে নতুন theme নেয়।
 * Automated theme switcher সময় অথবা ব্যবহার অনুযায়ী যোগ করা থিমগুলোতে ঘোরে।
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemePickerCard(
    refreshKey: Int = 0,
    onChanged: () -> Unit,
    onOpenAiStudio: (AiGeneratedTheme?) -> Unit = {},
) {
    val ctx = LocalContext.current
    val appLanguage by AppLocale.state.collectAsState()
    val isBn = appLanguage == AppLanguage.BN
    var selected by remember { mutableStateOf(ThemeStore.selectedId(ctx)) }
    var savedAiThemes by remember { mutableStateOf(AiThemeStore.listThemes(ctx)) }
    var hasImage by remember { mutableStateOf(ThemeStore.hasCustomImage(ctx)) }
    var keyAlpha by remember { mutableIntStateOf(ThemeStore.imageAlpha(ctx)) }
    var dim by remember { mutableIntStateOf(ThemeStore.imageDim(ctx)) }
    var emoAlpha by remember { mutableIntStateOf(ThemeStore.emoKeyAlpha(ctx)) }
    var emoForm by remember { mutableStateOf(ThemeStore.resolveActiveEmoForm(ctx)) }
    var emoVisualMode by remember { mutableStateOf(AssistantPrefs.emoVisualMode(ctx)) }
    var activeProp by remember { mutableStateOf(EmoBrainHub.brain.effectiveProp()) }
    var autoPropsEnabled by remember { mutableStateOf(AssistantPrefs.emoAutoPropsEnabled(ctx)) }
    var screenRoamEnabled by remember { mutableStateOf(AssistantPrefs.emoScreenRoamEnabled(ctx)) }
    var roamingOutside by remember { mutableStateOf(EmoBrainHub.isRoamingOutside) }
    var lifeActivity by remember { mutableStateOf(EmoBrainHub.brain.lifeActivity) }

    var autoMode by remember { mutableStateOf(ThemeAutoSwitcher.getMode(ctx)) }
    var cadence by remember { mutableStateOf(ThemeAutoSwitcher.getCadence(ctx)) }
    var poolIds by remember { mutableStateOf(ThemeAutoSwitcher.getPoolIds(ctx)) }
    var usageProgress by remember { mutableIntStateOf(ThemeAutoSwitcher.usageProgress(ctx)) }
    var statusText by remember { mutableStateOf(ThemeAutoSwitcher.statusSummary(ctx)) }
    var showPoolPicker by remember { mutableStateOf(false) }

    LaunchedEffect(refreshKey) {
        EmoRoamingOverlayController.init(ctx)
        selected = ThemeStore.selectedId(ctx)
        savedAiThemes = AiThemeStore.listThemes(ctx)
        hasImage = ThemeStore.hasCustomImage(ctx)
        emoAlpha = ThemeStore.emoKeyAlpha(ctx)
        emoForm = ThemeStore.resolveActiveEmoForm(ctx)
        emoVisualMode = AssistantPrefs.emoVisualMode(ctx)
        activeProp = EmoBrainHub.brain.effectiveProp()
        autoPropsEnabled = AssistantPrefs.emoAutoPropsEnabled(ctx)
        screenRoamEnabled = AssistantPrefs.emoScreenRoamEnabled(ctx)
        roamingOutside = EmoBrainHub.isRoamingOutside
        lifeActivity = EmoBrainHub.brain.lifeActivity
        autoMode = ThemeAutoSwitcher.getMode(ctx)
        cadence = ThemeAutoSwitcher.getCadence(ctx)
        poolIds = ThemeAutoSwitcher.getPoolIds(ctx)
        usageProgress = ThemeAutoSwitcher.usageProgress(ctx)
        statusText = ThemeAutoSwitcher.statusSummary(ctx)
    }

    androidx.compose.runtime.DisposableEffect(Unit) {
        val listener: () -> Unit = {
            activeProp = EmoBrainHub.brain.effectiveProp()
            roamingOutside = EmoBrainHub.isRoamingOutside
            lifeActivity = EmoBrainHub.brain.lifeActivity
        }
        EmoBrainHub.addListener(listener)
        onDispose { EmoBrainHub.removeListener(listener) }
    }

    val refreshAutoStatus = {
        autoMode = ThemeAutoSwitcher.getMode(ctx)
        cadence = ThemeAutoSwitcher.getCadence(ctx)
        poolIds = ThemeAutoSwitcher.getPoolIds(ctx)
        usageProgress = ThemeAutoSwitcher.usageProgress(ctx)
        statusText = ThemeAutoSwitcher.statusSummary(ctx)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        LauncherIconController.markExternalPickerFinished()
        if (uri != null) {
            if (ThemeStore.saveCustomImage(ctx, uri)) {
                hasImage = true
                ThemeStore.setSelectedId(ctx, Themes.CUSTOM_ID)
                selected = Themes.CUSTOM_ID
                if (autoMode != ThemeAutoSwitcher.Mode.OFF) {
                    ThemeAutoSwitcher.setMode(ctx, ThemeAutoSwitcher.Mode.OFF)
                }
                refreshAutoStatus()
                onChanged()
            } else {
                Toast.makeText(
                    ctx,
                    if (isBn) "ছবিটি লোড করা যায়নি" else "Failed to load image",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
    val launchPhotoPicker = {
        LauncherIconController.markExternalPickerStarted()
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    val resolvedNow = remember(refreshKey, selected, autoMode, statusText) { ThemeStore.resolve(ctx) }
    val eligibleThemes = remember(hasImage) { ThemeAutoSwitcher.eligibleThemes(ctx) }
    val mostUsed = remember(refreshKey, statusText) { ThemeAutoSwitcher.mostUsedTheme(ctx) }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth().testTag("theme_picker_card"),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(20.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isBn) "🎨 কিবোর্ড থিম" else "🎨 Keyboard Themes",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(99.dp),
                    modifier = Modifier.testTag(
                        if (autoMode != ThemeAutoSwitcher.Mode.OFF) "auto_theme_active_badge"
                        else "active_theme_badge"
                    ),
                ) {
                    Text(
                        text = "${resolvedNow.emoji} ${resolvedNow.name}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Text(
                text = if (isBn) "উপর-নিচে স্ক্রল করে ২-কলাম গ্রিড থেকে পছন্দের থিম বেছে নিন।"
                else "Scroll up & down to browse all themes in a 2-column grid.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val nova2027Theme = remember { Themes.byId(Themes.NOVA_2027_ID) }
            if (nova2027Theme != null) {
                val is2027Active = resolvedNow.id == nova2027Theme.id
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (is2027Active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("theme_featured_2027_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(modifier = Modifier.width(86.dp)) {
                            ThemePreview(
                                t = nova2027Theme,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(9.dp)),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = if (isBn) "🚀 ২০২৭ হাইপারনোভা" else "🚀 2027 HyperNova",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (isBn) "৩ডি অরবিট ও প্রিজম কী-ইফেক্ট" else "3D Orbit & Prism Key Effects",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                if (autoMode != ThemeAutoSwitcher.Mode.OFF) {
                                    ThemeAutoSwitcher.setMode(ctx, ThemeAutoSwitcher.Mode.OFF)
                                }
                                ThemeStore.setSelectedId(ctx, nova2027Theme.id)
                                EmoBrainHub.triggerFestivalCheer(
                                    themeId = nova2027Theme.id,
                                    isBn = isBn,
                                    playChime = AssistantPrefs.emoVoiceSfxEnabled(ctx),
                                )
                                selected = nova2027Theme.id
                                emoForm = ThemeStore.resolveActiveEmoForm(ctx)
                                refreshAutoStatus()
                                onChanged()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("theme_featured_2027_apply"),
                        ) {
                            Text(
                                text = when {
                                    is2027Active && isBn -> "সক্রিয়"
                                    is2027Active -> "Active"
                                    isBn -> "সেট করুন"
                                    else -> "Apply"
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            val winterFrostTheme = remember { Themes.byId(Themes.WINTER_FROST_ID) }
            if (winterFrostTheme != null) {
                val isFrostActive = resolvedNow.id == winterFrostTheme.id
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.56f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isFrostActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("theme_featured_frost_banner"),
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(modifier = Modifier.width(86.dp)) {
                                ThemePreview(
                                    t = winterFrostTheme,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .clip(RoundedCornerShape(9.dp)),
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = if (isBn) "❄️ উইন্টার ফ্রস্ট" else "❄️ Frost Wonderland",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (isBn) "বরফে হকি, ঘুড়ি, ক্যাম্প ও স্কেটিং" else "Ice Hockey, Kites, Camp & Skating",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    if (autoMode != ThemeAutoSwitcher.Mode.OFF) {
                                        ThemeAutoSwitcher.setMode(ctx, ThemeAutoSwitcher.Mode.OFF)
                                    }
                                    ThemeStore.setSelectedId(ctx, winterFrostTheme.id)
                                    EmoBrainHub.triggerFestivalCheer(
                                        themeId = winterFrostTheme.id,
                                        isBn = isBn,
                                        playChime = AssistantPrefs.emoVoiceSfxEnabled(ctx),
                                    )
                                    selected = winterFrostTheme.id
                                    emoForm = ThemeStore.resolveActiveEmoForm(ctx)
                                    refreshAutoStatus()
                                    onChanged()
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("theme_featured_frost_apply"),
                            ) {
                                Text(
                                    text = when {
                                        isFrostActive && isBn -> "সক্রিয়"
                                        isFrostActive -> "Active"
                                        isBn -> "সেট করুন"
                                        else -> "Apply"
                                    },
                                    maxLines = 1,
                                )
                            }
                        }
                        if (isFrostActive) {
                            WinterFrostCardOverlay(
                                darkCard = false,
                                cornerRadius = 14.dp,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                    }
                }
            }

            var themeFilter by remember { mutableIntStateOf(0) } // 0 = All, 1 = EMO, 2 = Classic, 3 = AI, 4 = BD Festivals
            val aiThemeCards = remember(savedAiThemes) { savedAiThemes.map { it.toKeyboardTheme() } }
            val aiById = remember(savedAiThemes) { savedAiThemes.associateBy { it.id } }
            val visibleThemes = remember(themeFilter, aiThemeCards) {
                when (themeFilter) {
                    1 -> Themes.all.filter { Themes.isEmoThemeId(it.id) }
                    2 -> Themes.all.filter { !Themes.isEmoThemeId(it.id) }
                    3 -> aiThemeCards
                    4 -> Themes.all.filter { Themes.isBangladeshFestivalThemeId(it.id) }
                    else -> Themes.all + aiThemeCards
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val totalCount = Themes.all.size + aiThemeCards.size
                val bdCount = Themes.BD_FESTIVAL_IDS.size
                val labels = if (isBn) {
                    listOf("সবগুলো ($totalCount)", "🤖 ইমো (৯)", "🎨 ক্লাসিক", "✨ AI (${aiThemeCards.size})", "🇧🇩 উৎসব ($bdCount)")
                } else {
                    listOf("All ($totalCount)", "🤖 EMO (9)", "🎨 Classic", "✨ AI (${aiThemeCards.size})", "🇧🇩 BD Festivals ($bdCount)")
                }
                labels.forEachIndexed { idx, label ->
                    val tag = when (idx) {
                        3 -> "theme_filter_ai"
                        4 -> "theme_filter_bd_festivals"
                        else -> "theme_filter_$idx"
                    }
                    FilterChip(
                        selected = themeFilter == idx,
                        onClick = { themeFilter = idx },
                        label = { Text(label, maxLines = 1) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag(tag),
                    )
                }
            }

            if (themeFilter == 3 && visibleThemes.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("theme_ai_empty_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (isBn) "এখনো কোনো AI থিম সেভ করা নেই।" else "No AI themes saved yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        FilledTonalButton(
                            onClick = { onOpenAiStudio(null) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text(if (isBn) "✨ AI থিম তৈরি করুন" else "✨ Create AI Theme")
                        }
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("theme_grid_2col"),
            ) {
                visibleThemes.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowItems.forEach { t ->
                            val isSelected = if (autoMode != ThemeAutoSwitcher.Mode.OFF) {
                                resolvedNow.id == t.id
                            } else {
                                selected == t.id
                            }
                            val aiSpec = aiById[t.id]
                            Box(modifier = Modifier.weight(1f)) {
                                ThemeGridCard(
                                    theme = t,
                                    aiSpec = aiSpec,
                                    selected = isSelected,
                                    isBn = isBn,
                                    onEditAi = if (aiSpec != null) {
                                        { onOpenAiStudio(aiSpec) }
                                    } else null,
                                    onDeleteAi = if (aiSpec != null) {
                                        {
                                            AiThemeStore.deleteTheme(ctx, aiSpec.id)
                                            savedAiThemes = AiThemeStore.listThemes(ctx)
                                            selected = ThemeStore.selectedId(ctx)
                                            refreshAutoStatus()
                                            onChanged()
                                        }
                                    } else null,
                                    onClick = {
                                        if (t.usesImage && !hasImage) {
                                            launchPhotoPicker()
                                        } else if (t.usesLiveVideo && !LiveWallpaperRepository.hasActiveDownloadedVideo(ctx)) {
                                            Toast.makeText(
                                                ctx,
                                                if (isBn) "নিচের লাইভ গ্যালারি থেকে আগে একটি ভিডিও ডাউনলোড করুন"
                                                else "Download a Live Video wallpaper from the gallery below first",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            if (autoMode != ThemeAutoSwitcher.Mode.OFF) {
                                                ThemeAutoSwitcher.setMode(ctx, ThemeAutoSwitcher.Mode.OFF)
                                                Toast.makeText(
                                                    ctx,
                                                    if (isBn) "অটো থিম পরিবর্তন বন্ধ — ম্যানুয়াল থিম চালু"
                                                    else "Auto theme paused — manual theme active",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                            if (aiSpec != null) {
                                                ThemeStore.applyAiTheme(ctx, aiSpec)
                                            } else {
                                                ThemeStore.setSelectedId(ctx, t.id)
                                            }
                                            if (Themes.isBangladeshFestivalThemeId(t.id) ||
                                                Themes.isNova2027ThemeId(t.id) ||
                                                Themes.isWinterFrostThemeId(t.id)
                                            ) {
                                                EmoBrainHub.triggerFestivalCheer(
                                                    themeId = t.id,
                                                    isBn = isBn,
                                                    playChime = AssistantPrefs.emoVoiceSfxEnabled(ctx),
                                                )
                                            }
                                            selected = t.id
                                            emoForm = ThemeStore.resolveActiveEmoForm(ctx)
                                            refreshAutoStatus()
                                            onChanged()
                                        }
                                    },
                                )
                            }
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            if (selected == Themes.CUSTOM_ID && autoMode == ThemeAutoSwitcher.Mode.OFF) {
                if (!hasImage) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("theme_custom_photo_guide"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (isBn) "গ্যালারি থেকে পছন্দের ছবি বাছলে কিবোর্ড ব্যাকগ্রাউন্ড হিসেবে সেট হবে।"
                                else "Pick a photo from your gallery to set it as the keyboard background.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            FilledTonalButton(
                                onClick = { launchPhotoPicker() },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) { Text(if (isBn) "ছবি বাছুন" else "Choose Photo") }
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { launchPhotoPicker() },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) { Text(if (isBn) "ছবি বদলান" else "Change Photo") }
                        OutlinedButton(
                            onClick = {
                                ThemeStore.clearCustomImage(ctx)
                                hasImage = false
                                ThemeStore.setSelectedId(ctx, Themes.AUTO_ID)
                                selected = Themes.AUTO_ID
                                refreshAutoStatus()
                                onChanged()
                            },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) { Text(if (isBn) "মুছুন" else "Remove") }
                    }
                    Text(
                        text = if (isBn) "বোতামের স্বচ্ছতা: $keyAlpha%" else "Key Transparency: $keyAlpha%",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Slider(
                        value = keyAlpha.toFloat(),
                        onValueChange = {
                            keyAlpha = it.roundToInt().coerceIn(ThemeStore.MIN_ALPHA, ThemeStore.MAX_ALPHA)
                            ThemeStore.setImageAlpha(ctx, keyAlpha)
                            onChanged()
                        },
                        valueRange = ThemeStore.MIN_ALPHA.toFloat()..ThemeStore.MAX_ALPHA.toFloat(),
                        modifier = Modifier.fillMaxWidth().testTag("theme_alpha_slider"),
                    )
                    Text(
                        text = if (isBn) "ছবির উপর অন্ধকার: $dim%" else "Background Dim: $dim%",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Slider(
                        value = dim.toFloat(),
                        onValueChange = {
                            dim = it.roundToInt().coerceIn(0, 70)
                            ThemeStore.setImageDim(ctx, dim)
                            onChanged()
                        },
                        valueRange = 0f..70f,
                        modifier = Modifier.fillMaxWidth().testTag("theme_dim_slider"),
                    )
                }
            }

            if (Themes.isEmoThemeId(resolvedNow.id)) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("emo_theme_controls"),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (isBn) "🤖 ৯টি ইমো থিম ও লাইভ ব্রেইন"
                                else "🤖 9 EMO Themes & Autonomous Brain",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(99.dp),
                                modifier = Modifier.testTag("emo_brain_activity_badge"),
                            ) {
                                val propTxt = if (activeProp != EmoProp.NONE) " · ${activeProp.badge}" else ""
                                Text(
                                    text = "${lifeActivity.badge} ${lifeActivity.label(isBn)}$propTxt",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().testTag("emo_personality_badge"),
                        ) {
                            val p = emoForm.personality
                            Text(
                                text = if (isBn) {
                                    "✨ স্বভাব: ${p.label(true)} · প্রিয় প্রপ: ${p.preferredProp.badge} ${p.preferredProp.label(true)}"
                                } else {
                                    "✨ Personality: ${p.label(false)} · Favorite Prop: ${p.preferredProp.badge} ${p.preferredProp.label(false)}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                        com.emokeys.app.robot.EmoCharacterAbilityCard(
                            emoForm = emoForm,
                            isBn = isBn,
                            cardTagPrefix = "themes",
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            EmoForm.entries.forEach { form ->
                                val tag = when (form) {
                                    EmoForm.PURPLE_BODY -> "emo_theme_skin_lavender"
                                    EmoForm.BLUE_BODY -> "emo_theme_skin_cyan"
                                    EmoForm.OLD_FACE -> "emo_theme_skin_old_face"
                                    EmoForm.SLIME_V4 -> "emo_theme_skin_slime_v4"
                                    EmoForm.NUMI_ORB -> "emo_theme_skin_numi"
                                    EmoForm.EVE_PEARL -> "emo_theme_skin_eve"
                                    EmoForm.ZUKI_FOX -> "emo_theme_skin_zuki"
                                    EmoForm.GHOSTIE_PUFF -> "emo_theme_skin_ghostie"
                                    EmoForm.CLOUDIE_SKY -> "emo_theme_skin_cloudie"
                                }
                                FilterChip(
                                    selected = emoForm == form,
                                    onClick = {
                                        emoForm = form
                                        AssistantPrefs.setEmoForm(ctx, form)
                                        selected = ThemeStore.selectedId(ctx)
                                        EmoBrainHub.triggerTapHop()
                                        refreshAutoStatus()
                                        onChanged()
                                    },
                                    label = {
                                        Text(
                                            text = "${form.badge} ${form.label(isBn)}",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag(tag),
                                )
                            }
                        }

                        Text(
                            text = if (isBn) "🎭 পরিস্থিতি অনুযায়ী অভিনয় ও চোখ:" else "🎭 Situational Expression & Eye Mode:",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            EmoVisualMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = emoVisualMode == mode,
                                    onClick = {
                                        emoVisualMode = mode
                                        AssistantPrefs.setEmoVisualMode(ctx, mode)
                                        EmoBrainHub.clearPlayOverrides()
                                        EmoBrainHub.triggerTapHop()
                                        onChanged()
                                    },
                                    label = { Text("${mode.badge} ${mode.label(isBn)}") },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("emo_visual_mode_${mode.name.lowercase()}"),
                                )
                            }
                        }

                        Text(
                            text = if (isBn) "🕺 কিবোর্ডে কিউট ও মজার মুভ চালিয়ে দেখুন:" else "🕺 Preview Cute & Funny Moves on Keyboard:",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    EmoBrainHub.clearPlayOverrides()
                                    EmoBrainHub.triggerTapHop()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("emo_theme_move_auto"),
                            ) { Text(if (isBn) "🤖 অটো" else "🤖 Auto") }
                            listOf(
                                RobotBodyMove.JUMP_WAVE,
                                RobotBodyMove.DJ_HEADPHONES,
                                RobotBodyMove.GUITAR_ROCK,
                                RobotBodyMove.MIC_KARAOKE,
                                RobotBodyMove.MOONWALK_ROAM,
                                RobotBodyMove.PARTY_BOUNCE,
                                RobotBodyMove.BOOGIE_DANCE,
                                RobotBodyMove.SHY_PEEK,
                                RobotBodyMove.HAPPY_SPIN,
                                RobotBodyMove.SNUGGLE_PURR,
                                RobotBodyMove.HEAD_TILT,
                                RobotBodyMove.BELLY_FLOP,
                                RobotBodyMove.WALK_SHUFFLE,
                                RobotBodyMove.DIZZY_WOBBLE,
                            ).forEach { move ->
                                OutlinedButton(
                                    onClick = {
                                        EmoBrainHub.playBodyMove(move)
                                        if (move.defaultProp != EmoProp.NONE) {
                                            activeProp = move.defaultProp
                                        }
                                        if (AssistantPrefs.emoVoiceSfxEnabled(ctx)) {
                                            val tone = when (move) {
                                                RobotBodyMove.DJ_HEADPHONES -> EmoTone.DJ_GROOVE
                                                RobotBodyMove.GUITAR_ROCK -> EmoTone.GUITAR_CHORD
                                                RobotBodyMove.MIC_KARAOKE -> EmoTone.MIC_MELODY
                                                RobotBodyMove.PARTY_BOUNCE, RobotBodyMove.BOOGIE_DANCE, RobotBodyMove.MOONWALK_ROAM -> EmoTone.CUTE_GIGGLE
                                                else -> EmoTone.HAPPY_CHIRP
                                            }
                                            EmoSoundSynth.play(tone)
                                        }
                                        onChanged()
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("emo_theme_move_${move.name.lowercase()}"),
                                ) {
                                    Text("${move.badge} ${move.label(isBn)}")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (isBn) "🎸 প্রপস (অটো ব্রেইন + ম্যানুয়াল, ৯টি থিমেই চলে):"
                                else "🎸 Stage Props (Auto Brain + Manual, all 9 themes):",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            val propSrcLabel = if (EmoBrainHub.brain.propSource == PropSource.AUTO_BRAIN && activeProp != EmoProp.NONE) {
                                if (isBn) "ব্রেইন অটো" else "Brain Auto"
                            } else if (activeProp != EmoProp.NONE) {
                                if (isBn) "পিন করা" else "Pinned"
                            } else ""
                            if (propSrcLabel.isNotEmpty()) {
                                Text(
                                    text = propSrcLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            EmoProp.entries.forEach { prop ->
                                FilterChip(
                                    selected = activeProp == prop,
                                    onClick = {
                                        activeProp = prop
                                        EmoBrainHub.setProp(prop)
                                        if (AssistantPrefs.emoVoiceSfxEnabled(ctx)) {
                                            val tone = when (prop) {
                                                EmoProp.HEADPHONES -> EmoTone.DJ_GROOVE
                                                EmoProp.MIC -> EmoTone.MIC_MELODY
                                                EmoProp.GUITAR -> EmoTone.GUITAR_CHORD
                                                EmoProp.NONE -> EmoTone.WAKE_CHIME
                                            }
                                            EmoSoundSynth.play(tone)
                                        }
                                        onChanged()
                                    },
                                    label = { Text("${prop.badge} ${prop.label(isBn)}") },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("emo_theme_prop_${prop.name.lowercase()}"),
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    EmoSoundSynth.play(EmoTone.CUTE_GIGGLE)
                                    EmoBrainHub.express(
                                        face = com.emokeys.app.robot.FaceId.GIGGLE,
                                        speech = if (isBn) "হিহি! চলো খেলি!" else "Hehe! Let's play!",
                                        forceSpeech = true,
                                    )
                                    onChanged()
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("emo_theme_cute_voice"),
                            ) {
                                Text(if (isBn) "🎵 কিউট ভয়েস" else "🎵 Cute Voice")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = if (isBn) "🧠 অটো প্রপস ও নিজের ইচ্ছায় কাজ"
                                    else "🧠 Autonomous Brain Props",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = if (isBn) "ইমো মন চাইলে নিজেই হেডফোন, গিটার বা মাইক তুলে নেবে"
                                    else "EMO picks up headphones, guitar, or mic on its own rhythm",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = autoPropsEnabled,
                                onCheckedChange = { enabled ->
                                    autoPropsEnabled = enabled
                                    AssistantPrefs.setEmoAutoPropsEnabled(ctx, enabled)
                                    EmoRoamingOverlayController.syncBrainFlags(ctx)
                                },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("emo_auto_props_switch"),
                            )
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("emo_free_roam_panel"),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = if (isBn) "🐾 ফুল-স্ক্রিন স্মার্ট রোম (ওভারলে EMO)"
                                            else "🐾 Smart Full-Screen Free Roam",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = if (isBn) "স্ক্রিনের দেয়ালে বাউন্স করে, খোঁচা দিলে পালায়, ধরে রাখলে সরানো যায়, ভিডিও দেখলে কোণায় সরে থাকে আর কিবোর্ডের স্ট্রিপ আইকনে ফিরে আসে"
                                            else "Bounces inside screen walls, dashes on quick pokes, drags on steady hold, parks in corner during videos, and returns via strip icon",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = screenRoamEnabled,
                                        onCheckedChange = { enabled ->
                                            screenRoamEnabled = enabled
                                            AssistantPrefs.setEmoScreenRoamEnabled(ctx, enabled)
                                            EmoRoamingOverlayController.syncBrainFlags(ctx)
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("emo_screen_roam_switch"),
                                    )
                                }
                                val hasOverlayPerm = AssistantSetup.canOverlay(ctx)
                                FilledTonalButton(
                                    onClick = {
                                        if (!AssistantSetup.canOverlay(ctx)) {
                                            ctx.startActivity(
                                                Intent(
                                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                    Uri.parse("package:${ctx.packageName}"),
                                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                            Toast.makeText(
                                                ctx,
                                                if (isBn) "ইমোর স্ক্রিনে ঘোরার জন্য Overlay অনুমতি দিন"
                                                else "Grant Display Over Other Apps permission for EMO roaming",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } else {
                                            val steppedOut = EmoRoamingOverlayController.toggleStepOut(ctx)
                                            roamingOutside = steppedOut
                                            onChanged()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("emo_step_out_button"),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text(
                                        when {
                                            !hasOverlayPerm -> if (isBn) "🔓 স্ক্রিনে ঘোরার অনুমতি দিন (Overlay)" else "🔓 Allow Screen Roam (Overlay Permission)"
                                            roamingOutside -> if (isBn) "⌨️ কিবোর্ডে ফিরিয়ে আনুন" else "⌨️ Call EMO Back to Keyboard"
                                            else -> if (isBn) "🚀 এখনই স্ক্রিনে ঘুরে বেড়াক!" else "🚀 Let EMO Roam Full Screen"
                                        }
                                    )
                                }
                            }
                        }

                        Text(
                            text = if (isBn) "👀 ১২টি HD ও কার্টুন চোখ কিবোর্ডে দেখুন:" else "👀 Preview 12 HD & Toon Eyes on Keyboard:",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            HdEyeStyle.entries.forEach { style ->
                                OutlinedButton(
                                    onClick = {
                                        EmoBrainHub.playHdEye(style)
                                        if (AssistantPrefs.emoVoiceSfxEnabled(ctx)) {
                                            EmoSoundSynth.play(EmoTone.SHY_CHIRP)
                                        }
                                        onChanged()
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("emo_theme_eye_${style.name.lowercase()}"),
                                ) {
                                    Text("${style.badge} ${style.label(isBn)}")
                                }
                            }
                        }

                        Text(
                            text = if (isBn) "🤖 ইমো গ্লাস কী স্বচ্ছতা: $emoAlpha%" else "🤖 EMO Glass Key Opacity: $emoAlpha%",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Slider(
                            value = emoAlpha.toFloat(),
                            onValueChange = {
                                emoAlpha = it.roundToInt().coerceIn(ThemeStore.MIN_EMO_ALPHA, ThemeStore.MAX_EMO_ALPHA)
                                ThemeStore.setEmoKeyAlpha(ctx, emoAlpha)
                                onChanged()
                            },
                            valueRange = ThemeStore.MIN_EMO_ALPHA.toFloat()..ThemeStore.MAX_EMO_ALPHA.toFloat(),
                            modifier = Modifier.fillMaxWidth().testTag("emo_alpha_slider"),
                        )
                        OutlinedButton(
                            onClick = {
                                ctx.startActivity(
                                    Intent(ctx, AssistantActivity::class.java)
                                        .putExtra(AssistantActivity.EXTRA_SCROLL_TO_FACES, true)
                                )
                            },
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("emo_open_all_faces_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(if (isBn) "সব ৪০টি ইমো ফেস দেখুন" else "View All 40 EMO Faces")
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = if (isBn) "অটো থিম সুইচার" else "Auto Theme Switcher",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("auto_theme_status"),
                        )
                    }
                }
                Switch(
                    checked = autoMode != ThemeAutoSwitcher.Mode.OFF,
                    onCheckedChange = { enabled ->
                        val nextMode = if (enabled) ThemeAutoSwitcher.Mode.TIME_OF_DAY else ThemeAutoSwitcher.Mode.OFF
                        ThemeAutoSwitcher.setMode(ctx, nextMode)
                        refreshAutoStatus()
                        onChanged()
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("auto_theme_toggle"),
                )
            }

            AnimatedVisibility(visible = autoMode != ThemeAutoSwitcher.Mode.OFF) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilterChip(
                            selected = autoMode == ThemeAutoSwitcher.Mode.TIME_OF_DAY,
                            onClick = {
                                ThemeAutoSwitcher.setMode(ctx, ThemeAutoSwitcher.Mode.TIME_OF_DAY)
                                refreshAutoStatus()
                                onChanged()
                            },
                            label = { Text(if (isBn) "সময় অনুযায়ী" else "By Time of Day") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Schedule,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("auto_mode_time"),
                        )
                        FilterChip(
                            selected = autoMode == ThemeAutoSwitcher.Mode.USAGE_FREQUENCY,
                            onClick = {
                                ThemeAutoSwitcher.setMode(ctx, ThemeAutoSwitcher.Mode.USAGE_FREQUENCY)
                                refreshAutoStatus()
                                onChanged()
                            },
                            label = { Text(if (isBn) "ব্যবহার অনুযায়ী" else "By Usage") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Insights,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("auto_mode_usage"),
                        )
                    }

                    if (poolIds.size < 2) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("auto_theme_pool_warning"),
                        ) {
                            Text(
                                text = if (isBn) "অটো রোটেশন চালু রাখতে নিচের 'রোটেশন পুল' থেকে কমপক্ষে ২টি থিম বেছে নিন।"
                                else "Select at least 2 themes in the Rotation Pool below for auto rotation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }

                    if (autoMode == ThemeAutoSwitcher.Mode.TIME_OF_DAY) {
                        val activeSlot = remember(statusText) {
                            ThemeAutoSwitcher.TimeSlot.forHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = if (isBn) "দিনের সময় অনুযায়ী থিম পরিবর্তন (সকাল ও দুপুরে উজ্জ্বল, সন্ধ্যা ও রাতে ডার্ক):"
                                    else "Switches themes by time of day (bright in morning/afternoon, dark at evening/night):",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    ThemeAutoSwitcher.TimeSlot.entries.forEach { slot ->
                                        val current = slot == activeSlot
                                        Surface(
                                            color = if (current) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                                            shape = RoundedCornerShape(8.dp),
                                        ) {
                                            Text(
                                                text = "${slot.label(isBn)} (${slot.rangeLabel})",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                                                color = if (current) MaterialTheme.colorScheme.onPrimaryContainer
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (autoMode == ThemeAutoSwitcher.Mode.USAGE_FREQUENCY) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            ThemeAutoSwitcher.UsageCadence.entries.forEach { item ->
                                FilterChip(
                                    selected = cadence == item,
                                    onClick = {
                                        ThemeAutoSwitcher.setCadence(ctx, item)
                                        refreshAutoStatus()
                                        onChanged()
                                    },
                                    label = { Text(item.label(isBn)) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("auto_cadence_${item.id}"),
                                )
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val unitLabel = if (isBn) {
                                    if (cadence.metric == ThemeAutoSwitcher.UsageMetric.SESSIONS) "বার খোলা" else "কী"
                                } else {
                                    if (cadence.metric == ThemeAutoSwitcher.UsageMetric.SESSIONS) "opens" else "keys"
                                }
                                val pct = (usageProgress.toFloat() / cadence.threshold.coerceAtLeast(1)).coerceIn(0f, 1f)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = if (isBn) "পরবর্তী থিমে অগ্রগতি" else "Progress to Next Theme",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "$usageProgress / ${cadence.threshold} $unitLabel",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { pct },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (mostUsed != null) {
                                if (isBn) "সবচেয়ে বেশি ব্যবহৃত: ${mostUsed.first.emoji} ${mostUsed.first.name} (${mostUsed.second})"
                                else "Most used: ${mostUsed.first.emoji} ${mostUsed.first.name} (${mostUsed.second})"
                            } else {
                                if (isBn) "পুলে থিম: ${poolIds.size}টি" else "Themes in pool: ${poolIds.size}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        FilledTonalButton(
                            onClick = {
                                ThemeAutoSwitcher.rotateNow(ctx)
                                refreshAutoStatus()
                                onChanged()
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("auto_theme_rotate_now"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isBn) "পরের থিম" else "Next Theme")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = { showPoolPicker = !showPoolPicker },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("auto_pool_toggle"),
                        ) {
                            Text(
                                if (isBn) "রোটেশন পুল (${poolIds.size}/${eligibleThemes.size}টি থিম)"
                                else "Rotation Pool (${poolIds.size}/${eligibleThemes.size} themes)"
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = if (showPoolPicker) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (poolIds.size < eligibleThemes.size) {
                            TextButton(
                                onClick = {
                                    ThemeAutoSwitcher.setPoolIds(ctx, eligibleThemes.map { it.id })
                                    refreshAutoStatus()
                                    onChanged()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("auto_pool_select_all"),
                            ) {
                                Text(if (isBn) "সব বেছে নিন" else "Select All")
                            }
                        }
                    }

                    AnimatedVisibility(visible = showPoolPicker) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            eligibleThemes.forEach { t ->
                                val included = t.id in poolIds
                                FilterChip(
                                    selected = included,
                                    onClick = {
                                        ThemeAutoSwitcher.toggleThemeInPool(ctx, t.id)
                                        refreshAutoStatus()
                                        onChanged()
                                    },
                                    label = { Text("${t.emoji} ${t.name}", maxLines = 1) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("auto_pool_chip_${t.id}"),
                                )
                            }
                        }
                    }
                }
            }
        }
        if (Themes.isWinterFrostThemeId(resolvedNow.id)) {
            WinterFrostCardOverlay(
                darkCard = false,
                cornerRadius = 20.dp,
                modifier = Modifier.matchParentSize(),
            )
        }
        }
    }
}

@Composable
private fun ThemeGridCard(
    theme: KeyboardTheme,
    aiSpec: AiGeneratedTheme? = null,
    selected: Boolean,
    isBn: Boolean,
    onEditAi: (() -> Unit)? = null,
    onDeleteAi: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.50f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val styleBadge = remember(theme.id, isBn) { themeStyleLabel(theme, isBn) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 2.2.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("theme_card_${theme.id}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 7.dp, top = 7.dp, end = 7.dp),
            ) {
                ThemePreview(
                    t = theme,
                    aiSpec = aiSpec,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(88.dp)
                        .clip(RoundedCornerShape(11.dp)),
                )
                if (Themes.isAiThemeId(theme.id)) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(99.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                    ) {
                        Text(
                            text = "✨ AI",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                if (selected) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape,
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = if (isBn) "সক্রিয় থিম" else "Active theme",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                } else {
                    Surface(
                        color = Color.Black.copy(alpha = 0.56f),
                        shape = RoundedCornerShape(99.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                    ) {
                        Text(
                            text = styleBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                    val cardTitle = when (theme.id) {
                        Themes.WINTER_FROST_ID -> if (isBn) "উইন্টার ফ্রস্ট" else theme.name
                        Themes.NOVA_2027_ID -> if (isBn) "২০২৭ হাইপারনোভা" else theme.name
                        Themes.BANGLADESH_16DEC_ID -> if (isBn) "বিজয় ১৬ ডিসেম্বর" else theme.name
                        Themes.BD_21FEB_ID -> if (isBn) "অমর একুশে ২১ ফেব্রুয়ারি" else theme.name
                        Themes.BD_26MAR_ID -> if (isBn) "স্বাধীনতা ২৬ মার্চ" else theme.name
                        Themes.BD_BOISHAKH_ID -> if (isBn) "পহেলা বৈশাখ" else theme.name
                        Themes.BD_EID_ID -> if (isBn) "ঈদ মোবারক" else theme.name
                        Themes.BD_PUJA_ID -> if (isBn) "শারদীয় দুর্গাপূজা" else theme.name
                        Themes.BD_NOBANNO_ID -> if (isBn) "নবান্ন উৎসব" else theme.name
                        else -> theme.name
                    }
                    Text(
                        text = "${theme.emoji} $cardTitle",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = styleBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(if (theme.bgTop != 0) theme.bgTop else theme.bg))
                            .border(0.8.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                    )
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(theme.accent))
                            .border(0.8.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                    )
                }
            }

            if (onEditAi != null || onDeleteAi != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (onEditAi != null) {
                        OutlinedButton(
                            onClick = onEditAi,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("theme_ai_edit_${theme.id}"),
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isBn) "এডিট" else "Edit", maxLines = 1)
                        }
                    }
                    if (onDeleteAi != null) {
                        OutlinedButton(
                            onClick = onDeleteAi,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("theme_ai_delete_${theme.id}"),
                        ) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = if (isBn) "মুছুন" else "Delete",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun themeStyleLabel(theme: KeyboardTheme, isBn: Boolean): String = when {
    theme.id == Themes.AUTO_ID -> if (isBn) "সিস্টেম অটো" else "System Auto"
    theme.id == Themes.WINTER_FROST_ID -> if (isBn) "ফ্রস্ট রোলপ্লে • ৪ মোড" else "Frost Roleplay • 4 Modes"
    theme.id == Themes.NOVA_2027_ID -> if (isBn) "২০২৭ প্রিজম ৩ডি" else "2027 Quantum Prism"
    theme.id == Themes.BANGLADESH_16DEC_ID -> if (isBn) "১৬ ডিসেম্বর" else "16 Dec Bijoy"
    theme.id == Themes.BD_21FEB_ID -> if (isBn) "২১শে ফেব্রুয়ারি" else "21 Feb Ekushey"
    theme.id == Themes.BD_26MAR_ID -> if (isBn) "২৬শে মার্চ" else "26 Mar Freedom"
    theme.id == Themes.BD_BOISHAKH_ID -> if (isBn) "বাংলা নববর্ষ" else "Bengali New Year"
    theme.id == Themes.BD_EID_ID -> if (isBn) "ঈদ উৎসব" else "Eid Festival"
    theme.id == Themes.BD_PUJA_ID -> if (isBn) "শারদীয় উৎসব" else "Sharodiyo Puja"
    theme.id == Themes.BD_NOBANNO_ID -> if (isBn) "হেমন্ত উৎসব" else "Harvest Festival"
    Themes.isEmoThemeId(theme.id) -> if (isBn) "ইমো রোবট" else "EMO Pet"
    theme.usesLiveVideo -> if (isBn) "লাইভ ভিডিও" else "Live Video"
    theme.usesImage -> if (isBn) "নিজের ছবি" else "Custom Photo"
    theme.style == KeyStyle.NEON -> if (isBn) "নিওন গ্লো" else "Neon Glow"
    theme.style == KeyStyle.PIXEL -> if (isBn) "পিক্সেল" else "Pixel"
    theme.style == KeyStyle.BLOCK -> if (isBn) "ব্লক" else "Block"
    theme.style == KeyStyle.TILE -> if (isBn) "আর্ট" else "Art Tile"
    theme.style == KeyStyle.THREED -> if (isBn) "৩ডি" else "3D Caps"
    theme.style == KeyStyle.TRANSPARENT -> if (isBn) "স্বচ্ছ" else "Clear"
    theme.style == KeyStyle.GLASS -> if (isBn) "গ্লাস" else "Glass"
    theme.style == KeyStyle.GRADIENT -> if (isBn) "গ্রেডিয়েন্ট" else "Gradient"
    theme.dark -> if (isBn) "ডার্ক" else "Dark"
    else -> if (isBn) "লাইট" else "Light"
}

/** Theme-এর ছোট mini keyboard — ৩ সারি key, শেষ key-টা accent */
@Composable
private fun ThemePreview(
    t: KeyboardTheme,
    aiSpec: AiGeneratedTheme? = null,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(88.dp)
        .clip(RoundedCornerShape(11.dp)),
) {
    val ctx = LocalContext.current
    val bgImg = remember(t.id) { t.bgAsset?.let { ThemeStore.assetBitmap(it)?.asImageBitmap() } }
    val livePoster = remember(t.id) {
        if (t.usesLiveVideo) LiveWallpaperRepository.activePosterBitmap(ctx, 220)?.asImageBitmap() else null
    }
    val aiMediaPosterPath = aiSpec?.wallpaper?.let { wp ->
        when (wp.mediaKind) {
            AiWallpaperMediaKind.IMAGE -> wp.mediaPath
            AiWallpaperMediaKind.VIDEO -> wp.mediaPosterPath
            AiWallpaperMediaKind.NONE -> ""
        }
    }.orEmpty()
    val aiMediaImg = remember(t.id, aiMediaPosterPath) {
        if (aiMediaPosterPath.isNotBlank()) {
            AiWallpaperMediaManager.loadBitmapScaled(aiMediaPosterPath, 260)?.asImageBitmap()
        } else null
    }
    val tileImgs = remember(t.id) { t.keyTiles.mapNotNull { ThemeStore.assetBitmap(it)?.asImageBitmap() } }
    val previewEmoForm = Themes.emoFormForTheme(t.id) ?: aiSpec?.pairedEmoForm
    val emoSkin = (previewEmoForm ?: EmoForm.BLUE_BODY).bodySkin
    Canvas(modifier = modifier) {
        // background
        if (bgImg != null) {
            drawImage(bgImg, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
        } else if (aiMediaImg != null) {
            drawImage(
                aiMediaImg,
                dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                alpha = aiSpec?.wallpaper?.mediaOpacity?.coerceIn(0.2f, 1f) ?: 0.9f,
            )
        } else if (livePoster != null) {
            drawImage(livePoster, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
        } else if (t.usesLiveVideo) {
            drawRect(Brush.linearGradient(listOf(Color(0xFF1A0F30), Color(0xFF8C62FF), Color(0xFFFF3B6B))))
        } else if (t.usesImage) {
            drawRect(Brush.linearGradient(listOf(Color(0xFF5B86E5), Color(0xFF36D1DC), Color(0xFFF7797D))))
        } else if (previewEmoForm == EmoForm.PURPLE_BODY) {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF171029), Color(0xFF07050D))))
        } else if (previewEmoForm == EmoForm.SLIME_V4) {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF1A293A), Color(0xFF0C151F))))
        } else if (t.bgTop != 0 && t.bgBottom != 0) {
            drawRect(Brush.verticalGradient(listOf(Color(t.bgTop), Color(t.bgBottom))))
        } else {
            drawRect(Color(t.bg))
        }

        if (aiSpec != null) {
            AiWallpaperRenderer.drawMiniPattern(this, aiSpec)
        } else if (Themes.isWinterFrostThemeId(t.id)) {
            WinterFrostBackdropRenderer.drawMiniPreview(this)
        } else if (Themes.isNova2027ThemeId(t.id)) {
            Nova2027BackdropRenderer.drawMiniPreview(this)
        } else if (Themes.isBangladeshVictoryThemeId(t.id)) {
            VictoryDayBackdropRenderer.drawMiniPreview(this)
        } else if (Themes.isBangladeshFestivalThemeId(t.id)) {
            FestivalBackdropRenderer.drawMiniPreview(this, t.id)
        }

        if (previewEmoForm != null) {
            val glow = Color(previewEmoForm.accentHex)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glow.copy(alpha = 0.36f), Color.Transparent),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = size.width * 0.48f,
                ),
                radius = size.width * 0.48f,
                center = Offset(size.width / 2f, size.height / 2f),
            )
            when (previewEmoForm) {
                EmoForm.OLD_FACE -> {
                    val pw = size.width * 0.72f
                    val ph = size.height * 0.68f
                    val px = (size.width - pw) / 2f
                    val py = (size.height - ph) / 2f
                    val cr = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                    drawRoundRect(
                        color = Color(0xDD0A1522),
                        topLeft = Offset(px, py),
                        size = Size(pw, ph),
                        cornerRadius = cr,
                    )
                    drawRoundRect(
                        color = Color(0x9936D1FF),
                        topLeft = Offset(px, py),
                        size = Size(pw, ph),
                        cornerRadius = cr,
                        style = Stroke(1.3.dp.toPx()),
                    )
                    drawRoundRect(
                        color = Color(0xFF36D1FF),
                        topLeft = Offset(px + pw * 0.25f, py + ph * 0.28f),
                        size = Size(4.dp.toPx(), ph * 0.40f),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    )
                    drawRoundRect(
                        color = Color(0xFF36D1FF),
                        topLeft = Offset(px + pw * 0.68f, py + ph * 0.28f),
                        size = Size(4.dp.toPx(), ph * 0.40f),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    )
                }
                EmoForm.SLIME_V4 -> {
                    val sw = size.width * 0.50f
                    val sh = size.height * 0.58f
                    val sx = (size.width - sw) / 2f
                    val sy = size.height * 0.24f
                    drawOval(
                        color = Color(0xCC06090F),
                        topLeft = Offset(sx + sw * 0.08f, sy + sh - 2.dp.toPx()),
                        size = Size(sw * 0.84f, 6.dp.toPx()),
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(Color(0xFFB5E4FF), Color(0xFF59ADEC))),
                        topLeft = Offset(sx, sy),
                        size = Size(sw, sh),
                        cornerRadius = CornerRadius(sh * 0.52f, sh * 0.52f),
                    )
                    drawRoundRect(
                        color = Color(0xFFFFFFFF),
                        topLeft = Offset(sx, sy),
                        size = Size(sw, sh),
                        cornerRadius = CornerRadius(sh * 0.52f, sh * 0.52f),
                        style = Stroke(1.3.dp.toPx()),
                    )
                    drawOval(
                        color = Color(0xCCFFFFFF),
                        topLeft = Offset(sx + sw * 0.16f, sy + sh * 0.14f),
                        size = Size(sw * 0.26f, sh * 0.22f),
                    )
                    val ex1 = sx + sw * 0.36f
                    val ex2 = sx + sw * 0.64f
                    val ey = sy + sh * 0.36f
                    val ew = 4.2.dp.toPx()
                    val eh = 7.dp.toPx()
                    drawOval(Color(0xFF0B1018), Offset(ex1 - ew / 2f, ey - eh / 2f), Size(ew, eh))
                    drawOval(Color(0xFF0B1018), Offset(ex2 - ew / 2f, ey - eh / 2f), Size(ew, eh))
                    drawCircle(Color.White, radius = 1.1.dp.toPx(), center = Offset(ex1 - 0.5.dp.toPx(), ey - 1.5.dp.toPx()))
                    drawCircle(Color.White, radius = 1.1.dp.toPx(), center = Offset(ex2 - 0.5.dp.toPx(), ey - 1.5.dp.toPx()))
                }
                EmoForm.NUMI_ORB -> {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.54f
                    val r = size.height * 0.35f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFCBB2FF), Color(0xFF7D4BF0), Color(0xFF4F28B8)),
                            center = Offset(cx - r * 0.25f, cy - r * 0.28f),
                            radius = r * 1.4f,
                        ),
                        radius = r,
                        center = Offset(cx, cy),
                    )
                    drawCircle(color = Color(0x99E5D4FF), radius = r, center = Offset(cx, cy), style = Stroke(1.2.dp.toPx()))
                    // Floating star & moonlet
                    drawCircle(Color(0xFFFFE58F), radius = 3.2.dp.toPx(), center = Offset(cx + r * 0.85f, cy - r * 0.78f))
                    drawCircle(Color(0xFFD9C7FF), radius = 2.0.dp.toPx(), center = Offset(cx - r * 0.85f, cy - r * 0.65f))
                    // Tall black eyes + white shine pills
                    val ew = 4.2.dp.toPx()
                    val eh = 10.dp.toPx()
                    for (dx in listOf(-r * 0.30f, r * 0.30f)) {
                        drawRoundRect(
                            color = Color(0xFF0F0D18),
                            topLeft = Offset(cx + dx - ew / 2f, cy - eh * 0.55f),
                            size = Size(ew, eh),
                            cornerRadius = CornerRadius(ew / 2f, ew / 2f),
                        )
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(cx + dx - ew * 0.38f, cy),
                            size = Size(ew * 0.76f, eh * 0.42f),
                            cornerRadius = CornerRadius(ew / 2f, ew / 2f),
                        )
                    }
                }
                EmoForm.EVE_PEARL -> {
                    val cx = size.width * 0.5f
                    val headW = size.width * 0.44f
                    val headH = size.height * 0.34f
                    val hx = cx - headW / 2f
                    val hy = size.height * 0.14f
                    // Under-thruster cyan glow
                    drawOval(
                        color = Color(0x9938E8FF),
                        topLeft = Offset(cx - headW * 0.18f, hy + headH * 0.92f + size.height * 0.34f),
                        size = Size(headW * 0.36f, 5.dp.toPx()),
                    )
                    // Tapered pearl body + chrome rim
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFC2D4E4))),
                        topLeft = Offset(cx - headW * 0.42f, hy + headH * 0.92f),
                        size = Size(headW * 0.84f, size.height * 0.36f),
                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                    )
                    // Smooth glossy oval head
                    drawOval(
                        brush = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFC8D9EA))),
                        topLeft = Offset(hx, hy),
                        size = Size(headW, headH),
                    )
                    drawOval(
                        color = Color(0xBBFFFFFF),
                        topLeft = Offset(hx, hy),
                        size = Size(headW, headH),
                        style = Stroke(1.dp.toPx()),
                    )
                    // Dark visor + cyan LED eyes
                    drawOval(
                        color = Color(0xFF060A10),
                        topLeft = Offset(hx + headW * 0.14f, hy + headH * 0.24f),
                        size = Size(headW * 0.72f, headH * 0.56f),
                    )
                    drawOval(Color(0xFF38E8FF), Offset(cx - headW * 0.22f, hy + headH * 0.44f), Size(6.dp.toPx(), 3.2.dp.toPx()))
                    drawOval(Color(0xFF38E8FF), Offset(cx + headW * 0.06f, hy + headH * 0.44f), Size(6.dp.toPx(), 3.2.dp.toPx()))
                }
                EmoForm.ZUKI_FOX -> {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.48f
                    val r = size.height * 0.30f
                    // Fox ears
                    for (side in listOf(-1f, 1f)) {
                        val ear = Path().apply {
                            moveTo(cx + side * r * 0.25f, cy - r * 0.65f)
                            lineTo(cx + side * r * 0.92f, cy - r * 1.38f)
                            lineTo(cx + side * r * 0.90f, cy - r * 0.25f)
                            close()
                        }
                        drawPath(ear, color = Color(0xFFFF7A26))
                    }
                    // Tangerine hood + black body tunic
                    drawRoundRect(
                        color = Color(0xFF231F20),
                        topLeft = Offset(cx - r * 0.72f, cy + r * 0.55f),
                        size = Size(r * 1.44f, r * 0.85f),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    )
                    drawOval(
                        brush = Brush.verticalGradient(listOf(Color(0xFFFF9E4E), Color(0xFFE0520A))),
                        topLeft = Offset(cx - r, cy - r * 0.85f),
                        size = Size(r * 2f, r * 1.65f),
                    )
                    drawOval(
                        color = Color(0x88FFD199),
                        topLeft = Offset(cx - r, cy - r * 0.85f),
                        size = Size(r * 2f, r * 1.65f),
                        style = Stroke(1.dp.toPx()),
                    )
                    drawOval(
                        color = Color(0xFF100E10),
                        topLeft = Offset(cx - r * 0.72f, cy - r * 0.52f),
                        size = Size(r * 1.44f, r * 1.05f),
                    )
                    // Glowing amber ^_^ eyes
                    drawArc(Color(0xFFFFAF4D), 195f, 150f, false, Offset(cx - r * 0.52f, cy - r * 0.10f), Size(8.dp.toPx(), 6.dp.toPx()), style = Stroke(2.dp.toPx()))
                    drawArc(Color(0xFFFFAF4D), 195f, 150f, false, Offset(cx + r * 0.12f, cy - r * 0.10f), Size(8.dp.toPx(), 6.dp.toPx()), style = Stroke(2.dp.toPx()))
                }
                EmoForm.GHOSTIE_PUFF -> {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.52f
                    val gw = size.width * 0.44f
                    val gh = size.height * 0.62f
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(Color(0xFFF1E8FF), Color(0xFFA98EFF))),
                        topLeft = Offset(cx - gw / 2f, cy - gh / 2f),
                        size = Size(gw, gh * 0.88f),
                        cornerRadius = CornerRadius(gw * 0.48f, gw * 0.48f),
                    )
                    drawRoundRect(
                        color = Color(0x99FFFFFF),
                        topLeft = Offset(cx - gw / 2f, cy - gh / 2f),
                        size = Size(gw, gh * 0.88f),
                        cornerRadius = CornerRadius(gw * 0.48f, gw * 0.48f),
                        style = Stroke(1.1.dp.toPx()),
                    )
                    // Scalloped bottom puffs
                    for (dx in listOf(-gw * 0.28f, 0f, gw * 0.28f)) {
                        drawCircle(Color(0xFFA98EFF), radius = gw * 0.18f, center = Offset(cx + dx, cy + gh * 0.34f))
                    }
                    // Big dark eyes + dual white highlights
                    drawCircle(Color(0xFF281920), radius = 3.8.dp.toPx(), center = Offset(cx - gw * 0.20f, cy - gh * 0.04f))
                    drawCircle(Color(0xFF281920), radius = 3.8.dp.toPx(), center = Offset(cx + gw * 0.20f, cy - gh * 0.04f))
                    drawCircle(Color.White, radius = 1.3.dp.toPx(), center = Offset(cx - gw * 0.22f, cy - gh * 0.08f))
                    drawCircle(Color.White, radius = 1.3.dp.toPx(), center = Offset(cx + gw * 0.18f, cy - gh * 0.08f))
                }
                EmoForm.CLOUDIE_SKY -> {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.54f
                    val r = size.height * 0.26f
                    val cloudBrush = Brush.verticalGradient(listOf(Color(0xFFD6F1FF), Color(0xFF62B5F6)))
                    drawCircle(brush = cloudBrush, radius = r * 1.1f, center = Offset(cx, cy - r * 0.35f))
                    drawCircle(brush = cloudBrush, radius = r * 0.88f, center = Offset(cx - r * 0.92f, cy + r * 0.10f))
                    drawCircle(brush = cloudBrush, radius = r * 0.88f, center = Offset(cx + r * 0.92f, cy + r * 0.10f))
                    drawRoundRect(
                        brush = cloudBrush,
                        topLeft = Offset(cx - r * 1.25f, cy - r * 0.10f),
                        size = Size(r * 2.5f, r * 0.95f),
                        cornerRadius = CornerRadius(r * 0.5f, r * 0.5f),
                    )
                    // Cream white sclera + sapphire/espresso pupils
                    for (dx in listOf(-r * 0.45f, r * 0.45f)) {
                        drawCircle(Color(0xFFFFFBF4), radius = 4.6.dp.toPx(), center = Offset(cx + dx, cy))
                        drawCircle(Color(0xFF1F4E94), radius = 2.6.dp.toPx(), center = Offset(cx + dx, cy))
                        drawCircle(Color(0xFF121014), radius = 1.6.dp.toPx(), center = Offset(cx + dx, cy))
                    }
                }
                else -> {
                    val bw = size.width * 0.44f
                    val bh = size.height * 0.64f
                    val bx = (size.width - bw) / 2f
                    val by = size.height * 0.24f
                    drawCircle(
                        color = Color(emoSkin.bodyCore),
                        radius = 4.dp.toPx(),
                        center = Offset(bx + bw * 0.28f, by - 4.dp.toPx()),
                    )
                    drawRoundRect(
                        color = Color(emoSkin.bodyCore),
                        topLeft = Offset(bx, by),
                        size = Size(bw, bh),
                        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                    )
                    val vw = bw * 0.72f
                    val vh = bh * 0.50f
                    val vx = (size.width - vw) / 2f
                    val vy = by + bh * 0.22f
                    drawRoundRect(
                        color = Color(emoSkin.visorTop),
                        topLeft = Offset(vx, vy),
                        size = Size(vw, vh),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                    )
                    val eyeColor = Color(emoSkin.eyeAccent)
                    drawCircle(eyeColor, radius = 2.6.dp.toPx(), center = Offset(vx + vw * 0.32f, vy + vh * 0.50f))
                    drawCircle(eyeColor, radius = 2.6.dp.toPx(), center = Offset(vx + vw * 0.68f, vy + vh * 0.50f))
                }
            }
        }

        val rowsCount = intArrayOf(5, 5, 4)
        val pad = 5.dp.toPx()
        val gap = 3.dp.toPx()
        val rowH = (size.height - pad * 2 - gap * 2) / 3f
        val radius = (t.radiusDp.coerceAtMost(6f)).dp.toPx()

        for (r in rowsCount.indices) {
            val n = rowsCount[r]
            val kw = (size.width - pad * 2 - gap * (n - 1)) / n
            for (i in 0 until n) {
                val x = pad + i * (kw + gap)
                val y = pad + r * (rowH + gap)
                val isAccent = r == 2 && i == n - 1
                val isFn = r == 2 && i == 0
                val fillInt = when {
                    isAccent -> t.accent
                    isFn -> t.fn
                    else -> t.key
                }
                val topLeft = Offset(x, y)
                val sz = Size(kw, rowH)
                val cr = CornerRadius(radius, radius)

                if (t.shadowDp > 0f && t.style != KeyStyle.GLASS && t.style != KeyStyle.NEON) {
                    drawRoundRect(Color(t.shadow), Offset(x, y + 1.2.dp.toPx()), sz, cr)
                }
                drawRoundRect(Color(fillInt), topLeft, sz, cr)

                if (t.style == KeyStyle.TILE && !isAccent && !isFn && tileImgs.isNotEmpty()) {
                    val path = Path().apply { addRoundRect(RoundRect(x, y, x + kw, y + rowH, cr)) }
                    clipPath(path) {
                        drawImage(
                            tileImgs[(r * 5 + i) % tileImgs.size],
                            dstOffset = IntOffset(x.toInt(), y.toInt()),
                            dstSize = IntSize(kw.toInt().coerceAtLeast(1), rowH.toInt().coerceAtLeast(1)),
                        )
                    }
                    drawRect(Color(t.tileScrim), topLeft, sz)
                }
                if (t.style == KeyStyle.BLOCK && !isAccent && !isFn) {
                    drawRect(Color(t.keyTop), topLeft, Size(kw, rowH * 0.3f))
                }
                if (t.style == KeyStyle.PIXEL) {
                    drawRoundRect(Color(t.border), topLeft, sz, cr, style = Stroke(1.6.dp.toPx()))
                } else if (t.style == KeyStyle.NEON) {
                    drawRoundRect(Color(if (isAccent) t.accent else t.border), topLeft, sz, cr, style = Stroke(1.2.dp.toPx()))
                } else if (t.borderDp > 0f && t.border != 0) {
                    drawRoundRect(Color(t.border), topLeft, sz, cr, style = Stroke(1.dp.toPx()))
                }
            }
        }
    }
}
