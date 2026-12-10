package com.emokeys.app

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Compact Real-time AI Build Process Card showing live stage progression during Gemini theme synthesis.
 */
@Composable
fun AiBuildProcessCard(
    isBn: Boolean,
    activeStage: GeminiThemeDesigner.AiBuildStage,
    memoryCount: Int,
) {
    val stages = remember { GeminiThemeDesigner.AiBuildStage.entries }
    val activeIdx = stages.indexOf(activeStage).coerceAtLeast(0)

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_studio_build_pipeline_card"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                    )
                    Text(
                        text = if (isBn) "⚙️ AI লাইভ বিল্ড" else "⚙️ AI Live Build",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (memoryCount > 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(99.dp),
                    ) {
                        Text(
                            text = if (isBn) "🧠 $memoryCount" else "🧠 $memoryCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            stages.forEachIndexed { idx, stage ->
                val done = idx < activeIdx
                val current = idx == activeIdx
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("ai_build_stage_${stage.name.lowercase()}"),
                ) {
                    when {
                        done -> Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        current -> CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 1.8.dp,
                        )
                        else -> Icon(
                            imageVector = Icons.Filled.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = stage.label(isBn),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                        color = when {
                            done -> MaterialTheme.colorScheme.onSurface
                            current -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

/**
 * Compact monospace code inspector showing procedural layers, dimension physics, and shader params.
 */
@Composable
fun DesignCodeInspectorCard(
    code: String,
    isBn: Boolean,
    testTagPrefix: String,
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_card"),
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Code,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (isBn) "ডিজাইন কোড" else "Design Code",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(code))
                        Toast.makeText(
                            ctx,
                            if (isBn) "কোড কপি হয়েছে" else "Design code copied",
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(if (isBn) "কপি" else "Copy", style = MaterialTheme.typography.labelSmall)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                Text(
                    text = code,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/**
 * Manual controls for 2D/3D/4D/Classic/Glowing dimension physics & stacked procedural shader layers.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioDimensionAndLayersSection(
    isBn: Boolean,
    draft: AiGeneratedTheme,
    onUpdateDraft: (AiGeneratedTheme) -> Unit,
) {
    var showLiveCode by remember { mutableStateOf(false) }
    val proc = draft.procedural

    ElevatedCard(
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_studio_dimension_card"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SectionTitle(
                icon = Icons.Filled.AutoAwesome,
                title = if (isBn) "২ডি / ৩ডি / ৪ডি কী ফিজিক্স ও গ্লো" else "2D / 3D / 4D Key Physics & Glow",
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ThemeDimensionMode.entries.forEach { mode ->
                    FilterChip(
                        selected = proc.dimensionMode == mode,
                        onClick = {
                            onUpdateDraft(
                                draft.copy(
                                    procedural = proc.copy(
                                        dimensionMode = mode,
                                        keyGlowSpread = when (mode) {
                                            ThemeDimensionMode.DIM_4D -> maxOf(proc.keyGlowSpread, 0.78f)
                                            ThemeDimensionMode.GLOWING -> maxOf(proc.keyGlowSpread, 0.85f)
                                            else -> proc.keyGlowSpread
                                        },
                                    ),
                                ),
                            )
                        },
                        label = { Text(mode.label(isBn), maxLines = 1) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ai_studio_dim_${mode.id}"),
                    )
                }
            }
            SliderRow(
                label = if (isBn) "গ্লো ও শিমার স্প্রেড: ${(proc.keyGlowSpread * 100).roundToInt()}%" else "Key Glow Spread: ${(proc.keyGlowSpread * 100).roundToInt()}%",
                value = proc.keyGlowSpread,
                range = 0f..1f,
                testTag = "ai_studio_glow_spread_slider",
                onChange = { onUpdateDraft(draft.copy(procedural = proc.copy(keyGlowSpread = it))) },
            )
            SliderRow(
                label = if (isBn) "শিমার স্পিড: ${"%.1f".format(proc.keyShimmerSpeed)}x" else "Rim Shimmer Speed: ${"%.1f".format(proc.keyShimmerSpeed)}x",
                value = proc.keyShimmerSpeed,
                range = 0f..2.5f,
                testTag = "ai_studio_shimmer_speed_slider",
                onChange = { onUpdateDraft(draft.copy(procedural = proc.copy(keyShimmerSpeed = it))) },
            )
            SliderRow(
                label = if (isBn) "৪ডি টাইপিং শকওয়েভ: ${(proc.reactiveShockwaveStrength * 100).roundToInt()}%" else "4D Tap Shockwave: ${(proc.reactiveShockwaveStrength * 100).roundToInt()}%",
                value = proc.reactiveShockwaveStrength,
                range = 0f..1f,
                testTag = "ai_studio_shockwave_slider",
                onChange = { onUpdateDraft(draft.copy(procedural = proc.copy(reactiveShockwaveStrength = it))) },
            )
        }
    }

    ElevatedCard(
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_studio_procedural_card"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionTitle(
                    icon = Icons.Filled.Layers,
                    title = if (isBn) "কাস্টম প্রসিডিউরাল লেয়ার (${proc.layers.size}/6)" else "Procedural Layers (${proc.layers.size}/6)",
                )
                TextButton(
                    onClick = { showLiveCode = !showLiveCode },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ai_studio_manual_code_toggle"),
                ) {
                    Icon(
                        imageVector = if (showLiveCode) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (isBn) "কোড দেখুন" else "Code", style = MaterialTheme.typography.labelSmall)
                }
            }

            if (proc.layers.isEmpty()) {
                Text(
                    text = if (isBn) "নিচের যেকোনো শেডার/কণা লেয়ার যোগ করুন অথবা চ্যাটে AI-কে কাস্টম কোড লিখতে বলুন।" else "Tap a shader layer below to stack custom effects, or ask AI in Chat to write custom animation layers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    proc.layers.forEachIndexed { idx, layer ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${idx + 1}. ${layer.kind.label(isBn)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "alpha ${(layer.alpha * 100).roundToInt()}% · ${"%.1f".format(layer.speed)}x${if (layer.touchReactive) " · 4D Tap" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val nextLayers = proc.layers.toMutableList().apply { removeAt(idx) }
                                        onUpdateDraft(draft.copy(procedural = proc.copy(layers = nextLayers)))
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = if (isBn) "লেয়ার মুছুন" else "Remove layer",
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (proc.layers.size < 6) {
                val quickAddKinds = remember {
                    listOf(
                        ProceduralLayerKind.RADIAL_ORB,
                        ProceduralLayerKind.PRISM_SHARDS,
                        ProceduralLayerKind.RIPPLE_RINGS,
                        ProceduralLayerKind.LASER_BEAMS,
                        ProceduralLayerKind.SNOW_DRIFT,
                        ProceduralLayerKind.WAVE_RIBBON,
                        ProceduralLayerKind.LIGHTNING_FILAMENT,
                        ProceduralLayerKind.HEX_MESH,
                        ProceduralLayerKind.SPARK_EMBERS,
                        ProceduralLayerKind.CUSTOM_SPLINE,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    quickAddKinds.forEach { kind ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                val added = ProceduralLayerSpec(
                                    kind = kind,
                                    primaryHex = draft.accent,
                                    secondaryHex = draft.wallpaper.secondaryHex,
                                    alpha = 0.72f,
                                    speed = 1.1f,
                                    touchReactive = proc.dimensionMode == ThemeDimensionMode.DIM_4D,
                                )
                                onUpdateDraft(draft.copy(procedural = proc.copy(layers = (proc.layers + added).take(6))))
                            },
                            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text(kind.label(isBn), maxLines = 1) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showLiveCode) {
                DesignCodeInspectorCard(
                    code = proc.formatCodeListing(),
                    isBn = isBn,
                    testTagPrefix = "ai_studio_manual_code",
                )
            }
        }
    }
}

@Composable
fun ChatComposerBar(
    isBn: Boolean,
    chatInput: String,
    onChatInputChange: (String) -> Unit,
    includeLayout: Boolean,
    onToggleLayout: () -> Unit,
    pendingMedia: AttachedAiMedia? = null,
    isImportingMedia: Boolean = false,
    onPickMedia: () -> Unit = {},
    onOpenPhotoLibrary: (() -> Unit)? = null,
    onToggleMediaBackdrop: () -> Unit = {},
    onClearPendingMedia: () -> Unit = {},
    isGenerating: Boolean,
    isVoiceListening: Boolean,
    voiceStatus: String,
    onToggleVoice: () -> Unit,
    onClearChat: () -> Unit,
    onSend: () -> Unit,
) {
    val thumbBitmap by produceState<Bitmap?>(initialValue = null, key1 = pendingMedia?.id, key2 = pendingMedia?.posterPath) {
        value = if (pendingMedia?.posterPath?.isNotBlank() == true) {
            withContext(Dispatchers.IO) {
                AiWallpaperMediaManager.loadBitmapScaled(pendingMedia.posterPath, maxEdgePx = 120)
            }
        } else null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Pending Photo/Video strip
        if (isImportingMedia || pendingMedia != null) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_studio_pending_media_strip"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isImportingMedia) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(
                            text = if (isBn) "মিডিয়া প্রসেস হচ্ছে..." else "Preparing media...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    } else if (pendingMedia != null) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (thumbBitmap != null && !thumbBitmap!!.isRecycled) {
                                Image(
                                    bitmap = thumbBitmap!!.asImageBitmap(),
                                    contentDescription = pendingMedia.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    imageVector = if (pendingMedia.isVideo) Icons.Filled.Movie else Icons.Filled.Image,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pendingMedia.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (pendingMedia.isVideo) {
                                    if (isBn) "🎬 ভিডিও সংযুক্ত" else "🎬 Video attached"
                                } else {
                                    if (isBn) "🖼️ ছবি সংযুক্ত" else "🖼️ Photo attached"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            color = if (pendingMedia.applyAsBackdrop) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            shape = RoundedCornerShape(99.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(99.dp))
                                .clickable { onToggleMediaBackdrop() }
                                .testTag("ai_studio_media_mode_toggle"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = if (pendingMedia.applyAsBackdrop) Icons.Filled.Image else Icons.Filled.Palette,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = if (pendingMedia.applyAsBackdrop) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                )
                                Text(
                                    text = if (pendingMedia.applyAsBackdrop) {
                                        if (isBn) "ওয়ালপেপার সেট" else "Use Backdrop"
                                    } else {
                                        if (isBn) "স্টাইল রেফারেন্স" else "Style Ref"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (pendingMedia.applyAsBackdrop) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    maxLines = 1,
                                )
                            }
                        }
                        IconButton(
                            onClick = onClearPendingMedia,
                            modifier = Modifier
                                .size(32.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("ai_studio_media_clear_btn"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = if (isBn) "মিডিয়া সরান" else "Remove attachment",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        if (isVoiceListening && voiceStatus.isNotBlank()) {
            Text(
                text = voiceStatus,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        // Ultra-compact horizontally scrollable utility strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = if (includeLayout) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                shape = RoundedCornerShape(99.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (includeLayout) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(99.dp))
                    .clickable { onToggleLayout() }
                    .semantics { selected = includeLayout }
                    .testTag("ai_studio_toggle_layout"),
            ) {
                Text(
                    text = if (isBn) {
                        if (includeLayout) "✓ ফুল অ্যাক্সেস ও সাইজ" else "লেআউট ও সাইজ লকড"
                    } else {
                        if (includeLayout) "✓ Full Layout Access" else "Layout Locked"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (includeLayout) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (includeLayout) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }

            if (onOpenPhotoLibrary != null) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(99.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(99.dp))
                        .clickable(enabled = !isGenerating && !isImportingMedia, onClick = onOpenPhotoLibrary)
                        .testTag("ai_studio_photo_library_btn"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = if (isBn) "🌐 ফটো গ্যালারি" else "🌐 Photo Library",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                        )
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(99.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(99.dp))
                    .clickable(enabled = !isGenerating, onClick = onClearChat)
                    .testTag("ai_studio_clear_chat_btn"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(13.dp))
                    Text(
                        text = if (isBn) "নতুন চ্যাট" else "New Chat",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
            }
        }

        // Compact composer input row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            FilledTonalIconButton(
                onClick = onPickMedia,
                enabled = !isGenerating && !isImportingMedia,
                modifier = Modifier
                    .size(42.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("ai_studio_attach_media_btn"),
            ) {
                Icon(
                    imageVector = Icons.Filled.AddPhotoAlternate,
                    contentDescription = if (isBn) "ছবি বা ভিডিও যুক্ত করুন" else "Attach photo or video",
                    modifier = Modifier.size(20.dp),
                )
            }

            OutlinedTextField(
                value = chatInput,
                onValueChange = onChatInputChange,
                textStyle = MaterialTheme.typography.bodySmall,
                placeholder = {
                    Text(
                        text = if (isBn) "থিম বলুন বা ছবি/ভিডিও দিন..." else "Describe style or attach photo/video...",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_studio_chat_input"),
            )

            FilledTonalIconButton(
                onClick = onToggleVoice,
                colors = if (isVoiceListening) {
                    IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                } else {
                    IconButtonDefaults.filledTonalIconButtonColors()
                },
                modifier = Modifier
                    .size(42.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("ai_studio_voice_btn"),
            ) {
                Icon(
                    imageVector = if (isVoiceListening) Icons.Filled.MicOff else Icons.Filled.Mic,
                    contentDescription = if (isBn) "ভয়েসে বলুন" else "Speak to AI",
                    modifier = Modifier.size(19.dp),
                )
            }

            FilledIconButton(
                onClick = onSend,
                enabled = !isGenerating && !isImportingMedia && (chatInput.isNotBlank() || pendingMedia != null),
                modifier = Modifier
                    .size(42.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("ai_studio_send_btn"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = if (isBn) "পাঠান" else "Send message",
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
fun AiThemeMemoryDialog(
    isBn: Boolean,
    notes: List<AiThemeMemoryNote>,
    onAddNote: (String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    var draftRule by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("ai_studio_memory_dialog"),
        icon = { Icon(Icons.Filled.Psychology, contentDescription = null) },
        title = { Text(if (isBn) "🧠 AI ডিজাইন মেমোরি" else "🧠 AI Style Memory") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (isBn) {
                        "এখানে আপনার পছন্দের রঙ, ৩ডি/৪ডি ফিজিক্স বা থিম স্টাইলের নিয়মগুলো মনে থাকে — প্রতিবার নতুন থিম বানাতে AI এগুলো ব্যবহার করে।"
                    } else {
                        "Your favorite colors, 2D/3D/4D tastes, and layout habits saved here are remembered across every chat session."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = draftRule,
                        onValueChange = { draftRule = it },
                        label = { Text(if (isBn) "নতুন পছন্দ যোগ করুন" else "Add a preference") },
                        placeholder = {
                            Text(if (isBn) "যেমন: আমি ৪ডি পিংক নিওন পছন্দ করি" else "e.g. Always keep high text contrast")
                        },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_studio_add_memory_input"),
                    )
                    FilledTonalButton(
                        onClick = {
                            if (draftRule.isNotBlank()) {
                                onAddNote(draftRule)
                                draftRule = ""
                            }
                        },
                        enabled = draftRule.isNotBlank(),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ai_studio_add_memory_btn"),
                    ) {
                        Text(if (isBn) "যোগ" else "Add")
                    }
                }

                if (notes.isEmpty()) {
                    Text(
                        text = if (isBn) "এখনো কোনো মেমোরি সেভ হয়নি। চ্যাটে আপনার পছন্দ বলুন বা উপরে যোগ করুন!"
                        else "No saved preferences yet. Mention what you like in chat or add a rule above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    notes.forEach { note ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_memory_note_${note.id}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 6.dp),
                                ) {
                                    Text(
                                        text = note.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = if (note.source == "user") {
                                            if (isBn) "আপনি যোগ করেছেন" else "Added by you"
                                        } else {
                                            if (isBn) "চ্যাট থেকে শেখা" else "Learned from chat"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteNote(note.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = if (isBn) "মুছুন" else "Delete memory",
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (notes.isNotEmpty()) {
                TextButton(
                    onClick = onClearAll,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ai_studio_clear_memory_btn"),
                ) {
                    Text(if (isBn) "সব মুছুন" else "Clear All")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(if (isBn) "ঠিক আছে" else "Done")
            }
        },
    )
}

@Composable
fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    testTag: String,
    onChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
        )
    }
}

/**
 * In-Studio browser for the `naxxivo.online/photo-wallpapers.json` static photo catalog,
 * allowing users (and AI Studio workflows) to pick, download, and mount any online photo wallpaper directly.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NaxxivoPhotoLibraryPickerDialog(
    isBn: Boolean,
    onPhotoReady: (PhotoWallpaperItem, AttachedAiMedia) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val catalog by PhotoWallpaperRepository.catalog.collectAsState()
    val isSyncing by PhotoWallpaperRepository.isSyncing.collectAsState()
    val downloadedIds by PhotoWallpaperRepository.downloadedIds.collectAsState()

    var selectedCategory by remember { mutableStateOf("all") }
    var preparingId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        PhotoWallpaperRepository.loadCached(ctx)
        PhotoWallpaperRepository.syncIfDue(ctx, force = false)
    }

    val visibleItems = remember(catalog.items, selectedCategory) {
        if (selectedCategory == "all") catalog.items
        else catalog.items.filter { it.category.equals(selectedCategory, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("ai_studio_photo_library_dialog"),
        icon = { Icon(Icons.Filled.PhotoLibrary, contentDescription = null) },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isBn) "🌐 ফটো ওয়ালপেপার গ্যালারি" else "🌐 Photo Wallpapers",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { scope.launch { PhotoWallpaperRepository.syncIfDue(ctx, force = true) } },
                    enabled = !isSyncing,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ai_studio_photo_picker_sync_btn"),
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = if (isBn) "সিঙ্ক করুন" else "Refresh catalog",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (isBn) {
                        "naxxivo.online থেকে যেকোনো স্থির ছবি বেছে নিন — AI সেটার সাথে ম্যাচ করে স্টাইল বা গ্লাস থিম বানাবে।"
                    } else {
                        "Pick a static HD photo from naxxivo.online — Studio will mount it cleanly and let AI match your theme."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (catalog.categories.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilterChip(
                            selected = selectedCategory == "all",
                            onClick = { selectedCategory = "all" },
                            label = { Text(if (isBn) "সব (${catalog.items.size})" else "All (${catalog.items.size})") },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        )
                        catalog.categories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory.equals(cat.id, ignoreCase = true),
                                onClick = { selectedCategory = cat.id },
                                label = { Text(cat.localizedLabel(isBn), maxLines = 1) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            )
                        }
                    }
                }

                if (visibleItems.isEmpty()) {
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
                                text = when {
                                    isSyncing -> if (isBn) "naxxivo.online থেকে ফটো লোড হচ্ছে..." else "Syncing photo-wallpapers.json..."
                                    !catalog.errorMessage.isNullOrBlank() -> catalog.errorMessage.orEmpty()
                                    else -> if (isBn) "কোনো ফটো পাওয়া যায়নি।" else "No photo wallpapers available."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        visibleItems.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                pair.forEach { item ->
                                    val safeId = PhotoWallpaperRepository.sanitizeId(item.id)
                                    val isSaved = safeId in downloadedIds
                                    val isLoadingThis = preparingId == item.id
                                    val thumbBmp by produceState<Bitmap?>(initialValue = null, key1 = item.id, key2 = item.thumbnailUrl) {
                                        value = withContext(Dispatchers.IO) {
                                            PhotoWallpaperRepository.loadOrDownloadThumbnail(ctx, item, targetWidthPx = 280)
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable(enabled = preparingId == null) {
                                                preparingId = item.id
                                                scope.launch {
                                                    val mounted = withContext(Dispatchers.IO) {
                                                        AiWallpaperMediaManager.buildAttachedFromPhotoWallpaperSync(
                                                            ctx = ctx,
                                                            item = item,
                                                            applyAsBackdrop = true,
                                                        )
                                                    }
                                                    preparingId = null
                                                    if (mounted != null) {
                                                        onPhotoReady(item, mounted)
                                                    } else {
                                                        Toast.makeText(
                                                            ctx,
                                                            if (isBn) "ছবিটি ডাউনলোড করা যায়নি" else "Failed to download photo wallpaper",
                                                            Toast.LENGTH_SHORT,
                                                        ).show()
                                                    }
                                                }
                                            }
                                            .testTag("ai_studio_photo_picker_card_${item.id}"),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(92.dp)
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(Color(item.accentColor), Color(item.keyTintColor), Color(item.secondaryColor)),
                                                    ),
                                                ),
                                        ) {
                                            if (thumbBmp != null && !thumbBmp!!.isRecycled) {
                                                Image(
                                                    bitmap = thumbBmp!!.asImageBitmap(),
                                                    contentDescription = item.localizedTitle(isBn),
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            listOf(Color.Black.copy(alpha = 0.2f), Color.Black.copy(alpha = 0.72f)),
                                                        ),
                                                    ),
                                            )
                                            if (isSaved) {
                                                Icon(
                                                    imageVector = Icons.Filled.OfflinePin,
                                                    contentDescription = null,
                                                    tint = Color(0xFFA7F3D0),
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(6.dp)
                                                        .size(14.dp),
                                                )
                                            }
                                            if (isLoadingThis) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier
                                                        .align(Alignment.Center)
                                                        .size(22.dp),
                                                    strokeWidth = 2.2.dp,
                                                    color = Color.White,
                                                )
                                            }
                                            Column(
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                            ) {
                                                Text(
                                                    text = item.localizedTitle(isBn),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(item.accentColor))
                                                            .border(1.dp, Color.White, CircleShape),
                                                    )
                                                    Text(
                                                        text = "🖼️ ${item.recommendedPreset.label(isBn)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color.White.copy(alpha = 0.85f),
                                                        maxLines = 1,
                                                    )
                                                }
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
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(if (isBn) "বন্ধ করুন" else "Close")
            }
        },
    )
}
