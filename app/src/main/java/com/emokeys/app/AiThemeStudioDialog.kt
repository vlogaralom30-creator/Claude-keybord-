package com.emokeys.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.emokeys.app.robot.EmoForm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class ColorTarget(val labelEn: String, val labelBn: String) {
    BG_TOP("Top BG", "উপরের ব্যাকগ্রাউন্ড"),
    BG_BOTTOM("Bottom BG", "নিচের ব্যাকগ্রাউন্ড"),
    KEY_FILL("Key Color", "বোতামের রঙ"),
    FN_FILL("Function Keys", "ফাংশন কী"),
    TEXT("Key Text", "লেখার রঙ"),
    ACCENT("Accent Glow", "অ্যাকসেন্ট রঙ"),
    BORDER("Key Rim", "বর্ডার রঙ"),
    WALLPAPER_PRIMARY("Effect Primary", "অ্যানিমেশন ১"),
    WALLPAPER_SECONDARY("Effect Secondary", "অ্যানিমেশন ২");

    fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn
}

private val SWATCH_PALETTE = listOf(
    0xFF070914.toInt(), 0xFF171029.toInt(), 0xFF1E294D.toInt(), 0xFF0E3A4A.toInt(),
    0xFF0D2818.toInt(), 0xFF3B1D10.toInt(), 0xFF3E1432.toInt(), 0xFF1F232C.toInt(),
    0xFFFFFFFF.toInt(), 0xFFF3F6FF.toInt(), 0xFFFFE9F2.toInt(), 0xFFE3F4FF.toInt(),
    0xFF8C62FF.toInt(), 0xFF00E5FF.toInt(), 0xFFFF2BD6.toInt(), 0xFF00E676.toInt(),
    0xFFFF7A26.toInt(), 0xFFFFC857.toInt(), 0xFFEC407A.toInt(), 0xFF4C7DFF.toInt(),
)

private val EMOJI_BADGES = listOf("✨", "⚡", "🌸", "🌌", "🕹️", "🔥", "💎", "🌊", "🌈", "🎭", "🪐", "🦋")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiThemeStudioDialog(
    initialTheme: AiGeneratedTheme?,
    isBn: Boolean,
    sizing: KeyboardSizingPrefs,
    onDismiss: () -> Unit,
    onSavedAndApplied: (AiGeneratedTheme) -> Unit,
    initialAttachedMedia: AttachedAiMedia? = null,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val starterMoods = remember { GeminiThemeDesigner.starterMoods() }
    val isEditingExisting = remember(initialTheme) { initialTheme != null }
    val sessionKey = remember(initialTheme?.id) {
        AiThemeMemoryStore.sessionKeyFor(initialTheme?.id)
    }

    var draft by remember(initialTheme) {
        mutableStateOf(
            initialTheme?.normalized()
                ?: starterMoods.first().preview.copy(
                    id = AiThemeStore.newId(),
                    name = if (isBn) "আমার AI থিম" else "My AI Theme",
                    createdAtMs = System.currentTimeMillis(),
                ).normalized(),
        )
    }

    var memoryNotes by remember(sessionKey) {
        mutableStateOf(AiThemeMemoryStore.listMemoryNotes(ctx))
    }
    var chatHistory by remember(sessionKey) {
        mutableStateOf(AiThemeMemoryStore.seedWelcomeIfEmpty(ctx, sessionKey, draft, isBn))
    }

    var chatInput by remember { mutableStateOf("") }
    var includeLayout by remember(initialTheme) {
        mutableStateOf(initialTheme?.layout?.applyLayout ?: true)
    }
    var pendingMedia by remember(initialTheme, initialAttachedMedia) {
        mutableStateOf(initialAttachedMedia)
    }
    var isImportingMedia by remember { mutableStateOf(false) }
    var studioTab by remember { mutableIntStateOf(0) } // 0 = AI Chat Builder, 1 = Manual Studio
    var previewExpanded by remember { mutableStateOf(true) }
    var isGenerating by remember { mutableStateOf(false) }
    var activeBuildStage by remember { mutableStateOf(GeminiThemeDesigner.AiBuildStage.READING_MEMORY) }
    var showMemoryDialog by remember { mutableStateOf(false) }
    var showPhotoLibraryPicker by remember { mutableStateOf(false) }
    var photoPickerForManual by remember { mutableStateOf(false) }

    // Interactive preview keyboard state
    var previewBangla by remember { mutableStateOf(false) }
    var previewSymbols by remember { mutableIntStateOf(0) }
    var previewText by remember { mutableStateOf("") }
    var previewComposing by remember { mutableStateOf("") }
    var previewRevision by remember { mutableIntStateOf(0) }

    // Manual color editor target
    var activeColorTarget by remember { mutableStateOf(ColorTarget.ACCENT) }
    var hexInput by remember(activeColorTarget, draft) {
        mutableStateOf(AiThemeColorUtils.toHexString(readTargetColor(draft, activeColorTarget)))
    }

    // Voice input for spoken theme co-design
    var isVoiceListening by remember { mutableStateOf(false) }
    var voiceStatus by remember { mutableStateOf("") }
    val voiceInput = remember(ctx) { VoiceInput(ctx) }

    DisposableEffect(voiceInput) {
        voiceInput.listener = object : VoiceInput.Listener {
            override fun onVoiceReady() {
                voiceStatus = if (isBn) "শুনছি... কথা বলুন" else "Listening... speak now"
            }

            override fun onVoicePartial(text: String) {
                voiceStatus = text
            }

            override fun onVoiceResult(text: String) {
                val spoken = text.trim()
                if (spoken.isNotEmpty()) {
                    chatInput = if (chatInput.isBlank()) spoken else "$chatInput $spoken"
                }
                voiceStatus = ""
            }

            override fun onVoiceError(message: String) {
                isVoiceListening = false
                voiceStatus = ""
                Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show()
            }

            override fun onVoiceEnd() {
                isVoiceListening = false
                voiceStatus = ""
            }
        }
        onDispose { voiceInput.destroy() }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            isVoiceListening = true
            voiceInput.start(bangla = isBn)
        } else {
            Toast.makeText(
                ctx,
                if (isBn) "ভয়েসে ডিজাইন করতে মাইক্রোফোন অনুমতি দিন।" else "Grant Microphone permission to talk with AI.",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun toggleVoiceChat() {
        if (isVoiceListening) {
            voiceInput.stop()
            isVoiceListening = false
            return
        }
        val hasPerm = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            isVoiceListening = true
            voiceInput.start(bangla = isBn)
        }
    }

    val chatMediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        LauncherIconController.markExternalPickerFinished()
        if (uri != null) {
            isImportingMedia = true
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    AiWallpaperMediaManager.importMediaForAiChat(ctx, uri)
                }
                isImportingMedia = false
                res.onSuccess { imported ->
                    pendingMedia = imported
                    studioTab = 0
                }.onFailure { err ->
                    Toast.makeText(
                        ctx,
                        err.message ?: if (isBn) "মিডিয়া লোড করা যায়নি" else "Failed to import photo/video",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    val manualMediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        LauncherIconController.markExternalPickerFinished()
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    AiWallpaperMediaManager.importMediaForAiChat(ctx, uri)
                }
                res.onSuccess { imported ->
                    draft = draft.copy(
                        wallpaper = draft.wallpaper.copy(
                            mediaKind = if (imported.isVideo) AiWallpaperMediaKind.VIDEO else AiWallpaperMediaKind.IMAGE,
                            mediaPath = imported.filePath,
                            mediaPosterPath = imported.posterPath,
                        ),
                    ).normalized()
                    previewRevision++
                }.onFailure { err ->
                    Toast.makeText(
                        ctx,
                        err.message ?: if (isBn) "মিডিয়া লোড করা যায়নি" else "Failed to import media",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    val poolSummary = remember(isGenerating, chatHistory.size) { GeminiConfig.poolSummary(ctx) }
    val keyAvailable = remember(poolSummary) { poolSummary.activeSlot != null || GeminiConfig.hasKey(ctx) }
    val activeProviderTag = remember(poolSummary) {
        val s = poolSummary.activeSlot ?: return@remember ""
        "${s.provider.displayName}: ${GeminiConfig.activeDisplayModel(ctx, s)}"
    }
    val scrollState = rememberScrollState()

    LaunchedEffect(chatHistory.size, isGenerating) {
        if (studioTab == 0 && (isGenerating || chatHistory.size > 1) && scrollState.maxValue > 0) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    fun sendChatMessage(rawMessage: String) {
        val clean = rawMessage.trim()
        val attached = pendingMedia
        if ((clean.isEmpty() && attached == null) || isGenerating || isImportingMedia) return
        if (isVoiceListening) {
            voiceInput.stop()
            isVoiceListening = false
        }
        val displayTurnText = if (clean.isNotEmpty()) {
            clean
        } else if (attached != null) {
            if (isBn) {
                if (attached.applyAsBackdrop) "${if (attached.isVideo) "🎬 ভিডিও" else "🖼️ ছবি"} ওয়ালপেপার ও ম্যাচিং থিম দাও"
                else "${if (attached.isVideo) "🎬 ভিডিও" else "🖼️ ছবি"} রেফারেন্স দেখে থিম বানাও"
            } else {
                if (attached.applyAsBackdrop) "Use this ${if (attached.isVideo) "video" else "photo"} as wallpaper & design matching theme"
                else "Design an original theme inspired by this ${if (attached.isVideo) "video" else "photo"}"
            }
        } else return

        val userTurn = AiThemeChatTurn(
            role = AiThemeChatRole.USER,
            text = displayTurnText,
            attachedMediaName = attached?.displayName,
            attachedMediaIsVideo = attached?.isVideo == true,
            attachedMediaPosterPath = attached?.posterPath,
        )
        val historyWithUser = AiThemeMemoryStore.appendChatTurn(ctx, sessionKey, userTurn)
        chatHistory = historyWithUser
        chatInput = ""
        pendingMedia = null
        activeBuildStage = GeminiThemeDesigner.AiBuildStage.READING_MEMORY
        isGenerating = true

        GeminiThemeDesigner.chatStep(
            ctx = ctx,
            userMessage = clean,
            history = historyWithUser.dropLast(1),
            currentDraft = draft,
            memoryNotes = memoryNotes,
            includeLayout = includeLayout,
            pairedEmoForm = draft.pairedEmoForm,
            attachedMedia = attached,
            onStage = { stage -> activeBuildStage = stage },
        ) { outcome ->
            isGenerating = false
            if (outcome.ok) {
                var appliedJson: String? = null
                var appliedName: String? = null
                var appliedCode: String? = outcome.designCodeSnippet
                if (outcome.shouldUpdateTheme && outcome.updatedTheme != null) {
                    draft = outcome.updatedTheme
                    hexInput = AiThemeColorUtils.toHexString(readTargetColor(draft, activeColorTarget))
                    previewRevision++
                    appliedJson = draft.toJson().toString()
                    appliedName = "${draft.emoji} ${draft.name}"
                    if (appliedCode.isNullOrBlank()) {
                        appliedCode = draft.procedural.formatCodeListing()
                    }
                }
                val savedMem = outcome.newMemoryNote?.let { noteText ->
                    val saved = AiThemeMemoryStore.addMemoryNote(ctx, noteText, source = "ai")
                    if (saved != null) {
                        memoryNotes = AiThemeMemoryStore.listMemoryNotes(ctx)
                        saved.text
                    } else null
                }
                val aiTurn = AiThemeChatTurn(
                    role = AiThemeChatRole.AI,
                    text = outcome.replyText,
                    appliedThemeJson = appliedJson,
                    appliedThemeName = appliedName,
                    quickSuggestions = outcome.quickSuggestions,
                    savedMemoryNote = savedMem,
                    designCodeSnippet = appliedCode,
                    buildStages = if (appliedJson != null) {
                        GeminiThemeDesigner.AiBuildStage.entries.map { it.label(isBn) }
                    } else emptyList(),
                    attachedMediaName = outcome.selectedPhotoWallpaperTitle,
                    attachedMediaIsVideo = false,
                    attachedMediaPosterPath = outcome.selectedPhotoWallpaperPosterPath,
                )
                chatHistory = AiThemeMemoryStore.appendChatTurn(ctx, sessionKey, aiTurn)
            } else {
                val errTurn = AiThemeChatTurn(
                    role = AiThemeChatRole.AI,
                    text = outcome.errorMessage ?: if (isBn) "থিম ডিজাইন করা যায়নি, আবার চেষ্টা করুন।" else "Could not process request, please retry.",
                    isError = true,
                )
                chatHistory = AiThemeMemoryStore.appendChatTurn(ctx, sessionKey, errTurn)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .testTag("ai_theme_studio_dialog"),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 2.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(draft.emoji, style = MaterialTheme.typography.titleSmall)
                                }
                            }
                            Column {
                                Text(
                                    text = if (isBn) "AI থিম স্টুডিও" else "AI Theme Studio",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = buildString {
                                        append("${draft.name} · ${draft.procedural.dimensionMode.badge} · ${draft.procedural.layers.size}L")
                                        if (activeProviderTag.isNotEmpty()) {
                                            append(" · $activeProviderTag")
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Surface(
                                color = if (memoryNotes.isNotEmpty()) {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                shape = RoundedCornerShape(99.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(99.dp))
                                    .clickable { showMemoryDialog = true }
                                    .testTag("ai_studio_memory_btn"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Filled.Psychology, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = if (isBn) "মেমোরি (${memoryNotes.size})" else "Memory (${memoryNotes.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(40.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("ai_studio_close_btn"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = if (isBn) "বন্ধ করুন" else "Close",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 4.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                    ) {
                        if (studioTab == 0) {
                            ChatComposerBar(
                                isBn = isBn,
                                chatInput = chatInput,
                                onChatInputChange = { chatInput = it },
                                includeLayout = includeLayout,
                                onToggleLayout = {
                                    includeLayout = !includeLayout
                                    draft = draft.copy(layout = draft.layout.copy(applyLayout = includeLayout))
                                    previewRevision++
                                },
                                pendingMedia = pendingMedia,
                                isImportingMedia = isImportingMedia,
                                onPickMedia = {
                                    LauncherIconController.markExternalPickerStarted()
                                    chatMediaPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                                    )
                                },
                                onOpenPhotoLibrary = {
                                    photoPickerForManual = false
                                    showPhotoLibraryPicker = true
                                },
                                onToggleMediaBackdrop = {
                                    pendingMedia = pendingMedia?.let { it.copy(applyAsBackdrop = !it.applyAsBackdrop) }
                                },
                                onClearPendingMedia = { pendingMedia = null },
                                isGenerating = isGenerating,
                                isVoiceListening = isVoiceListening,
                                voiceStatus = voiceStatus,
                                onToggleVoice = ::toggleVoiceChat,
                                onClearChat = {
                                    AiThemeMemoryStore.clearChatHistory(ctx, sessionKey)
                                    chatHistory = AiThemeMemoryStore.seedWelcomeIfEmpty(ctx, sessionKey, draft, isBn)
                                },
                                onSend = { sendChatMessage(chatInput) },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isEditingExisting) {
                                OutlinedButton(
                                    onClick = {
                                        val copy = draft.copy(
                                            id = AiThemeStore.newId(),
                                            name = if (isBn) "${draft.name.take(20)} কপি" else "${draft.name.take(20)} Copy",
                                            createdAtMs = System.currentTimeMillis(),
                                        )
                                        val saved = ThemeStore.applyAiTheme(ctx, copy)
                                        AiThemeMemoryStore.copySessionHistory(ctx, sessionKey, saved.id)
                                        onSavedAndApplied(saved)
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("ai_studio_save_copy_btn"),
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isBn) "কপি সেভ" else "Save Copy", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            Button(
                                onClick = {
                                    val saved = ThemeStore.applyAiTheme(ctx, draft)
                                    if (sessionKey == AiThemeMemoryStore.DRAFT_SESSION_KEY) {
                                        AiThemeMemoryStore.copySessionHistory(ctx, AiThemeMemoryStore.DRAFT_SESSION_KEY, saved.id)
                                    }
                                    onSavedAndApplied(saved)
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("ai_studio_save_apply_btn"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (isBn) "সেভ ও কিবোর্ডে সেট করুন" else "Save & Apply Theme",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter,
            ) {
                val pinHeader = maxHeight >= 440.dp

                val livePreviewCard: @Composable () -> Unit = {
                    ElevatedCard(
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_studio_live_preview_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = if (isBn) "⚡ লাইভ কিবোর্ড" else "⚡ Live Keyboard",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                    )
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(99.dp),
                                    ) {
                                        Text(
                                            text = draft.procedural.dimensionMode.badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier
                                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                                .testTag("ai_studio_live_dim_badge"),
                                        )
                                    }
                                    if (draft.wallpaper.hasCustomMedia()) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = RoundedCornerShape(99.dp),
                                        ) {
                                            Text(
                                                text = if (draft.wallpaper.mediaKind == AiWallpaperMediaKind.VIDEO) "🎬 Video" else "🖼️ Photo",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    if (previewText.isNotEmpty()) {
                                        Text(
                                            text = "\"${previewText.takeLast(14)}\"",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(
                                        onClick = { previewExpanded = !previewExpanded },
                                        modifier = Modifier
                                            .size(32.dp)
                                            .minimumInteractiveComponentSize()
                                            .testTag("ai_studio_preview_toggle_btn"),
                                    ) {
                                        Icon(
                                            imageVector = if (previewExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                            contentDescription = if (previewExpanded) "Collapse preview" else "Expand preview",
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                            AnimatedVisibility(visible = previewExpanded) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp)),
                                ) {
                                    EmbeddedKeyboardPreview(
                                        banglaMode = previewBangla,
                                        bnLayout = "phonetic",
                                        symbolsMode = previewSymbols,
                                        hostMode = KeyboardHostLayout.HostMode.KEYBOARD,
                                        numRow = false,
                                        bnDigitsPref = true,
                                        sizing = sizing,
                                        themeVersion = previewRevision,
                                        composingText = previewComposing,
                                        suggestionsList = listOf("Emo", "Keys", "✨"),
                                        previewGuide = null,
                                        onDismissGuide = {},
                                        onGuideAction = {},
                                        onShowGuide = {},
                                        onHostModeChange = {},
                                        onText = { ch ->
                                            previewText += ch
                                            previewComposing = ch
                                        },
                                        onDelete = {
                                            if (previewText.isNotEmpty()) previewText = previewText.dropLast(1)
                                            previewComposing = ""
                                        },
                                        onSpace = { previewText += " "; previewComposing = "" },
                                        onEnter = { previewText = ""; previewComposing = "" },
                                        onSwitchLang = { previewBangla = !previewBangla; previewSymbols = 0 },
                                        onLayoutToggle = {},
                                        onSymbols = { previewSymbols = it },
                                        onComposingTap = { previewComposing = "" },
                                        onSuggestionTap = { w -> previewText += "$w "; previewComposing = "" },
                                        onSuggestionLongPress = {},
                                        onSnippet = { s -> previewText += s },
                                        onEmojiToggle = {},
                                        onNotepad = {},
                                        onTranslate = {},
                                        onVoice = {},
                                        onAssistant = {},
                                        draftAiThemeOverride = draft,
                                    )
                                }
                            }
                        }
                    }
                }

                val modeTabs: @Composable () -> Unit = {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_studio_mode_tabs"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Surface(
                                color = if (studioTab == 0) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                shape = RoundedCornerShape(9.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { studioTab = 0 }
                                    .semantics { selected = (studioTab == 0) }
                                    .testTag("ai_studio_tab_chat"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = if (studioTab == 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (isBn) "💬 AI চ্যাট বিল্ডার" else "💬 AI Chat Builder",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (studioTab == 0) FontWeight.Bold else FontWeight.Medium,
                                        color = if (studioTab == 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Surface(
                                color = if (studioTab == 1) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                shape = RoundedCornerShape(9.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { studioTab = 1 }
                                    .semantics { selected = (studioTab == 1) }
                                    .testTag("ai_studio_tab_manual"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Tune,
                                        contentDescription = null,
                                        tint = if (studioTab == 1) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (isBn) "🎛️ ম্যানুয়াল স্টুডিও" else "🎛️ Manual Studio",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (studioTab == 1) FontWeight.Bold else FontWeight.Medium,
                                        color = if (studioTab == 1) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                val activeWorkbench: @Composable () -> Unit = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (studioTab == 0) {
                            AiChatDesignerPane(
                                isBn = isBn,
                                keyAvailable = keyAvailable,
                                starterMoods = starterMoods,
                                draft = draft,
                                chatHistory = chatHistory,
                                isGenerating = isGenerating,
                                activeBuildStage = activeBuildStage,
                                memoryCount = memoryNotes.size,
                                onOpenVault = {
                                    ctx.startActivity(
                                        Intent(ctx, AssistantActivity::class.java)
                                            .putExtra(AssistantActivity.EXTRA_OPEN_API_VAULT, true),
                                    )
                                },
                                onSelectStarterMood = { mood ->
                                    draft = mood.preview.copy(
                                        id = draft.id,
                                        createdAtMs = draft.createdAtMs,
                                        layout = draft.layout,
                                    ).normalized()
                                    hexInput = AiThemeColorUtils.toHexString(readTargetColor(draft, activeColorTarget))
                                    previewRevision++
                                    sendChatMessage(mood.prompt)
                                },
                                onQuickSuggestionClick = { suggestion ->
                                    sendChatMessage(suggestion)
                                },
                                onRestoreTheme = { restored ->
                                    draft = restored.copy(
                                        id = draft.id,
                                        createdAtMs = draft.createdAtMs,
                                    ).normalized()
                                    hexInput = AiThemeColorUtils.toHexString(readTargetColor(draft, activeColorTarget))
                                    previewRevision++
                                    Toast.makeText(
                                        ctx,
                                        if (isBn) "↺ এই ভার্সনটি প্রিভিউতে ফিরে এসেছে" else "↺ Restored version to live preview",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                            )
                        } else {
                            ManualThemeStudioSection(
                                isBn = isBn,
                                draft = draft,
                                activeColorTarget = activeColorTarget,
                                hexInput = hexInput,
                                onSelectColorTarget = { target ->
                                    activeColorTarget = target
                                    hexInput = AiThemeColorUtils.toHexString(readTargetColor(draft, target))
                                },
                                onHexInputChange = { raw ->
                                    hexInput = raw
                                    AiThemeColorUtils.parseOptionalHex(raw)?.let { parsed ->
                                        draft = applyTargetColor(draft, activeColorTarget, parsed).normalized()
                                        previewRevision++
                                    }
                                },
                                onPickMediaBackdrop = {
                                    LauncherIconController.markExternalPickerStarted()
                                    manualMediaPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                                    )
                                },
                                onOpenPhotoLibrary = {
                                    photoPickerForManual = true
                                    showPhotoLibraryPicker = true
                                },
                                onClearMediaBackdrop = {
                                    draft = draft.copy(
                                        wallpaper = draft.wallpaper.copy(
                                            mediaKind = AiWallpaperMediaKind.NONE,
                                            mediaPath = "",
                                            mediaPosterPath = "",
                                        ),
                                    ).normalized()
                                    previewRevision++
                                },
                                onUpdateDraft = { updated ->
                                    draft = updated.normalized()
                                    includeLayout = draft.layout.applyLayout
                                    hexInput = AiThemeColorUtils.toHexString(readTargetColor(draft, activeColorTarget))
                                    previewRevision++
                                },
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }

                if (pinHeader) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 600.dp)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        livePreviewCard()
                        modeTabs()
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(scrollState),
                        ) {
                            activeWorkbench()
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .verticalScroll(scrollState)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        livePreviewCard()
                        modeTabs()
                        activeWorkbench()
                    }
                }
            }
        }
    }

    if (showMemoryDialog) {
        AiThemeMemoryDialog(
            isBn = isBn,
            notes = memoryNotes,
            onAddNote = { text ->
                AiThemeMemoryStore.addMemoryNote(ctx, text, source = "user")
                memoryNotes = AiThemeMemoryStore.listMemoryNotes(ctx)
            },
            onDeleteNote = { id ->
                AiThemeMemoryStore.removeMemoryNote(ctx, id)
                memoryNotes = AiThemeMemoryStore.listMemoryNotes(ctx)
            },
            onClearAll = {
                AiThemeMemoryStore.clearMemoryNotes(ctx)
                memoryNotes = emptyList()
            },
            onDismiss = { showMemoryDialog = false },
        )
    }

    if (showPhotoLibraryPicker) {
        NaxxivoPhotoLibraryPickerDialog(
            isBn = isBn,
            onPhotoReady = { item, mounted ->
                showPhotoLibraryPicker = false
                if (photoPickerForManual) {
                    draft = draft.copy(
                        key = item.keyTintColor,
                        text = item.keyTextColor,
                        accent = item.accentColor,
                        press = item.accentColor,
                        border = item.borderColor,
                        style = item.recommendedPreset.keyStyle,
                        keyAlphaPct = item.recommendedKeyOpacity,
                        bgDimPct = item.recommendedDimOpacity,
                        wallpaper = draft.wallpaper.copy(
                            mediaKind = AiWallpaperMediaKind.IMAGE,
                            mediaPath = mounted.filePath,
                            mediaPosterPath = mounted.posterPath,
                            primaryHex = item.accentColor,
                            secondaryHex = item.secondaryColor,
                        ),
                    ).normalized()
                    hexInput = AiThemeColorUtils.toHexString(readTargetColor(draft, activeColorTarget))
                    previewRevision++
                } else {
                    pendingMedia = mounted
                    studioTab = 0
                }
            },
            onDismiss = { showPhotoLibraryPicker = false },
        )
    }
}

@Composable
private fun AiChatDesignerPane(
    isBn: Boolean,
    keyAvailable: Boolean,
    starterMoods: List<GeminiThemeDesigner.StarterMood>,
    draft: AiGeneratedTheme,
    chatHistory: List<AiThemeChatTurn>,
    isGenerating: Boolean,
    activeBuildStage: GeminiThemeDesigner.AiBuildStage,
    memoryCount: Int,
    onOpenVault: () -> Unit,
    onSelectStarterMood: (GeminiThemeDesigner.StarterMood) -> Unit,
    onQuickSuggestionClick: (String) -> Unit,
    onRestoreTheme: (AiGeneratedTheme) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_studio_chat_pane"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!keyAvailable) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_studio_error_banner"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (isBn) "Gemini বা BluesMinds API Key সেট করা নেই" else "Add a Gemini or BluesMinds API key to chat with AI",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                    )
                    FilledTonalButton(
                        onClick = onOpenVault,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ai_studio_open_vault_btn"),
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("API Vault", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Compact starter mood pills
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            starterMoods.forEach { mood ->
                val isSelected = draft.promptSummary == mood.preview.promptSummary
                Surface(
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(99.dp))
                        .clickable(enabled = !isGenerating) { onSelectStarterMood(mood) }
                        .semantics { selected = isSelected }
                        .testTag("ai_studio_starter_${mood.id}"),
                ) {
                    Text(
                        text = "${mood.preview.emoji} ${mood.title(isBn)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }

        // Chat message bubbles
        chatHistory.forEachIndexed { idx, turn ->
            val isLastTurn = idx == chatHistory.lastIndex
            ChatMessageBubble(
                turn = turn,
                turnIndex = idx,
                isBn = isBn,
                showSuggestions = isLastTurn && !isGenerating,
                onSuggestionClick = onQuickSuggestionClick,
                onRestoreTheme = onRestoreTheme,
            )
        }

        AnimatedVisibility(visible = isGenerating) {
            AiBuildProcessCard(
                isBn = isBn,
                activeStage = activeBuildStage,
                memoryCount = memoryCount,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatMessageBubble(
    turn: AiThemeChatTurn,
    turnIndex: Int,
    isBn: Boolean,
    showSuggestions: Boolean,
    onSuggestionClick: (String) -> Unit,
    onRestoreTheme: (AiGeneratedTheme) -> Unit,
) {
    val isUser = turn.role == AiThemeChatRole.USER
    val restoredTheme = remember(turn.appliedThemeJson) { turn.restoreTheme() }
    val codeText = remember(turn.designCodeSnippet, restoredTheme) {
        turn.designCodeSnippet?.takeIf { it.isNotBlank() }
            ?: restoredTheme?.procedural?.formatCodeListing()
    }
    var codeExpanded by remember(turn.id) { mutableStateOf(false) }
    val mediaThumb by produceState<Bitmap?>(initialValue = null, key1 = turn.attachedMediaPosterPath) {
        value = if (!turn.attachedMediaPosterPath.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                AiWallpaperMediaManager.loadBitmapScaled(turn.attachedMediaPosterPath, maxEdgePx = 140)
            }
        } else null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_chat_turn_$turnIndex"),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            color = when {
                turn.isError -> MaterialTheme.colorScheme.errorContainer
                isUser -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
            },
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = if (isUser) 14.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 14.dp,
            ),
            modifier = Modifier.widthIn(max = 520.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (!turn.attachedMediaName.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (mediaThumb != null && !mediaThumb!!.isRecycled) {
                                Image(
                                    bitmap = mediaThumb!!.asImageBitmap(),
                                    contentDescription = turn.attachedMediaName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(28.dp).clip(RoundedCornerShape(6.dp)),
                                )
                            } else {
                                Icon(
                                    imageVector = if (turn.attachedMediaIsVideo) Icons.Filled.Movie else Icons.Filled.Image,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Text(
                                text = "${if (turn.attachedMediaIsVideo) "🎬" else "🖼️"} ${turn.attachedMediaName}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Text(
                    text = turn.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        turn.isError -> MaterialTheme.colorScheme.onErrorContainer
                        isUser -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )

                if (restoredTheme != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(9.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "✨ ${restoredTheme.emoji} ${restoredTheme.name} · ${restoredTheme.procedural.dimensionMode.badge}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onRestoreTheme(restoredTheme) }
                                        .testTag("ai_studio_restore_turn_$turnIndex"),
                                ) {
                                    Text(
                                        text = if (isBn) "↺ ফিরে যান" else "↺ Restore",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            if (!codeText.isNullOrBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${restoredTheme.procedural.layers.size} Shader Layers",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                    )
                                    Surface(
                                        color = Color.Transparent,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { codeExpanded = !codeExpanded }
                                            .testTag("ai_studio_code_toggle_$turnIndex"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(13.dp))
                                            Text(
                                                text = if (codeExpanded) {
                                                    if (isBn) "কোড লুকান" else "Hide Code"
                                                } else {
                                                    if (isBn) "⟨/⟩ কোড দেখুন" else "⟨/⟩ Design Code"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    AnimatedVisibility(visible = codeExpanded && !codeText.isNullOrBlank()) {
                        DesignCodeInspectorCard(
                            code = codeText.orEmpty(),
                            isBn = isBn,
                            testTagPrefix = "ai_studio_code_$turnIndex",
                        )
                    }
                }

                if (!turn.savedMemoryNote.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(7.dp),
                    ) {
                        Text(
                            text = if (isBn) "🧠 মনে রাখা হয়েছে: ${turn.savedMemoryNote}"
                            else "🧠 Memory: ${turn.savedMemoryNote}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }

        if (showSuggestions && turn.quickSuggestions.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                turn.quickSuggestions.forEachIndexed { sIdx, suggestion ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(99.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(99.dp))
                            .clickable { onSuggestionClick(suggestion) }
                            .testTag("ai_studio_chat_suggestion_$sIdx"),
                    ) {
                        Text(
                            text = suggestion,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualThemeStudioSection(
    isBn: Boolean,
    draft: AiGeneratedTheme,
    activeColorTarget: ColorTarget,
    hexInput: String,
    onSelectColorTarget: (ColorTarget) -> Unit,
    onHexInputChange: (String) -> Unit,
    onPickMediaBackdrop: () -> Unit,
    onOpenPhotoLibrary: () -> Unit = {},
    onClearMediaBackdrop: () -> Unit,
    onUpdateDraft: (AiGeneratedTheme) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Identity card
        ElevatedCard(
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionTitle(
                    icon = Icons.Filled.Edit,
                    title = if (isBn) "থিমের নাম ও আইকন" else "Name & Badge",
                )
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { onUpdateDraft(draft.copy(name = it.take(28))) },
                    label = { Text(if (isBn) "থিমের নাম" else "Theme Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_studio_name_input"),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EMOJI_BADGES.forEach { em ->
                        FilterChip(
                            selected = draft.emoji == em,
                            onClick = { onUpdateDraft(draft.copy(emoji = em)) },
                            label = { Text(em) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        )
                    }
                }
                PreferenceToggleRow(
                    title = if (isBn) "ডার্ক মোড প্যালেট" else "Dark Theme Surface",
                    subtitle = if (isBn) "কিবোর্ড পপআপ ও স্ট্রিপের কনট্রাস্ট নির্ধারণ করে" else "Tunes popup contrast & key highlight behavior",
                    checked = draft.dark,
                    testTag = "ai_studio_dark_toggle",
                    onCheckedChange = { onUpdateDraft(draft.copy(dark = it)) },
                )
            }
        }

        // 2D / 3D / 4D Physics & Stacked Procedural Layers
        StudioDimensionAndLayersSection(
            isBn = isBn,
            draft = draft,
            onUpdateDraft = onUpdateDraft,
        )

        // Color Palette card
        ElevatedCard(
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_studio_colors_card"),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionTitle(
                    icon = Icons.Filled.ColorLens,
                    title = if (isBn) "রঙ ও প্যালেট" else "Colors & Palette",
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ColorTarget.entries.forEach { target ->
                        val col = readTargetColor(draft, target)
                        FilterChip(
                            selected = activeColorTarget == target,
                            onClick = { onSelectColorTarget(target) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(col))
                                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                                )
                            },
                            label = { Text(target.label(isBn), maxLines = 1) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("ai_studio_color_target_${target.name.lowercase()}"),
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SWATCH_PALETTE.forEachIndexed { idx, swatchColor ->
                        val currentCol = readTargetColor(draft, activeColorTarget) and 0x00FFFFFF
                        val selected = currentCol == (swatchColor and 0x00FFFFFF)
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(Color(swatchColor))
                                .border(
                                    width = if (selected) 2.6.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape,
                                )
                                .clickable {
                                    onUpdateDraft(applyTargetColor(draft, activeColorTarget, swatchColor))
                                }
                                .testTag("ai_studio_swatch_$idx"),
                        )
                    }
                }

                OutlinedTextField(
                    value = hexInput,
                    onValueChange = onHexInputChange,
                    label = { Text("${activeColorTarget.label(isBn)} (Hex)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_studio_hex_input"),
                )
            }
        }

        // Key Style & Press Animation card
        ElevatedCard(
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_studio_style_effect_card"),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionTitle(
                    icon = Icons.Filled.Palette,
                    title = if (isBn) "কী স্টাইল ও অ্যানিমেশন" else "Key Style & Press FX",
                )
                Text(
                    text = if (isBn) "বোতামের ধরন:" else "Key Shape & Finish:",
                    style = MaterialTheme.typography.labelMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    KeyStyle.entries.filter { it != KeyStyle.TILE }.forEach { style ->
                        FilterChip(
                            selected = draft.style == style,
                            onClick = { onUpdateDraft(draft.copy(style = style)) },
                            label = { Text(style.name) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("ai_studio_key_style_${style.name.lowercase()}"),
                        )
                    }
                }

                Text(
                    text = if (isBn) "ট্যাপ করলে ইফেক্ট:" else "Key Press Animation:",
                    style = MaterialTheme.typography.labelMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    KeyEffects.Kind.entries.forEach { fx ->
                        FilterChip(
                            selected = draft.effect == fx,
                            onClick = { onUpdateDraft(draft.copy(effect = fx)) },
                            label = { Text(fx.name) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("ai_studio_effect_${fx.name.lowercase()}"),
                        )
                    }
                }

                SliderRow(
                    label = if (isBn) "কী স্বচ্ছতা: ${draft.keyAlphaPct}%" else "Key Opacity: ${draft.keyAlphaPct}%",
                    value = draft.keyAlphaPct.toFloat(),
                    range = 22f..100f,
                    testTag = "ai_studio_key_alpha_slider",
                    onChange = { onUpdateDraft(draft.copy(keyAlphaPct = it.roundToInt())) },
                )
                SliderRow(
                    label = if (isBn) "কর্নার গোলত্ব: ${draft.radiusDp.roundToInt()}dp" else "Corner Radius: ${draft.radiusDp.roundToInt()}dp",
                    value = draft.radiusDp,
                    range = 1f..18f,
                    testTag = "ai_studio_radius_slider",
                    onChange = { onUpdateDraft(draft.copy(radiusDp = it)) },
                )
                SliderRow(
                    label = if (isBn) "বর্ডার পুরুত্ব: ${"%.1f".format(draft.borderDp)}dp" else "Border Width: ${"%.1f".format(draft.borderDp)}dp",
                    value = draft.borderDp,
                    range = 0f..3.2f,
                    testTag = "ai_studio_border_slider",
                    onChange = { onUpdateDraft(draft.copy(borderDp = it)) },
                )
                SliderRow(
                    label = if (isBn) "শ্যাডো / ৩ডি গভীরতা: ${"%.1f".format(draft.shadowDp)}dp" else "Shadow / 3D Depth: ${"%.1f".format(draft.shadowDp)}dp",
                    value = draft.shadowDp,
                    range = 0f..5.5f,
                    testTag = "ai_studio_shadow_slider",
                    onChange = { onUpdateDraft(draft.copy(shadowDp = it)) },
                )
                PreferenceToggleRow(
                    title = if (isBn) "মনোস্পেস রেট্রো ফন্ট" else "Monospace Arcade Font",
                    subtitle = if (isBn) "পিক্সেল বা হ্যাকার লুকের জন্য" else "Crisp monospace labels on keys",
                    checked = draft.monoFont,
                    testTag = "ai_studio_mono_toggle",
                    onCheckedChange = { onUpdateDraft(draft.copy(monoFont = it)) },
                )
                PreferenceToggleRow(
                    title = if (isBn) "বোল্ড কী অক্ষর" else "Bold Key Typography",
                    subtitle = if (isBn) "বোতামের লেখা আরও স্পষ্ট ও গাঢ় করবে" else "Renders bolder letterforms across all keys",
                    checked = draft.boldLabels,
                    testTag = "ai_studio_bold_toggle",
                    onCheckedChange = { onUpdateDraft(draft.copy(boldLabels = it)) },
                )
            }
        }

        // Animated & Photo/Video Wallpaper card
        ElevatedCard(
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_studio_wallpaper_card"),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SectionTitle(
                    icon = Icons.Filled.AutoAwesome,
                    title = if (isBn) "অ্যানিমেটেড ও ফটো/ভিডিও ওয়ালপেপার" else "Wallpaper & Media Backdrop",
                )

                // Custom Photo / Video Backdrop Controls
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = when (draft.wallpaper.mediaKind) {
                                    AiWallpaperMediaKind.VIDEO -> if (isBn) "🎬 কাস্টম ভিডিও যুক্ত আছে" else "🎬 Custom Video Backdrop Active"
                                    AiWallpaperMediaKind.IMAGE -> if (isBn) "🖼️ কাস্টম ছবি যুক্ত আছে" else "🖼️ Custom Photo Backdrop Active"
                                    AiWallpaperMediaKind.NONE -> if (isBn) "কোনো ছবি/ভিডিও সেট নেই" else "No custom photo/video mounted"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (draft.wallpaper.hasCustomMedia()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilledTonalButton(
                                onClick = onPickMediaBackdrop,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("ai_studio_manual_media_pick_btn"),
                            ) {
                                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (isBn) "ছবি / ভিডিও দিন" else "Pick Photo / Video",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                            FilledTonalButton(
                                onClick = onOpenPhotoLibrary,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("ai_studio_manual_photo_library_btn"),
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (isBn) "ফটো গ্যালারি" else "Photo Library",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                            if (draft.wallpaper.hasCustomMedia()) {
                                OutlinedButton(
                                    onClick = onClearMediaBackdrop,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("ai_studio_manual_media_clear_btn"),
                                ) {
                                    Text(
                                        text = if (isBn) "সরান" else "Clear",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                        if (draft.wallpaper.hasCustomMedia()) {
                            SliderRow(
                                label = if (isBn) "ছবি/ভিডিও স্বচ্ছতা: ${(draft.wallpaper.mediaOpacity * 100).roundToInt()}%" else "Media Blend Opacity: ${(draft.wallpaper.mediaOpacity * 100).roundToInt()}%",
                                value = draft.wallpaper.mediaOpacity,
                                range = 0.2f..1.0f,
                                testTag = "ai_studio_media_opacity_slider",
                                onChange = { onUpdateDraft(draft.copy(wallpaper = draft.wallpaper.copy(mediaOpacity = it))) },
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AiWallpaperPattern.entries.forEach { pat ->
                        FilterChip(
                            selected = draft.wallpaper.pattern == pat,
                            onClick = { onUpdateDraft(draft.copy(wallpaper = draft.wallpaper.copy(pattern = pat))) },
                            label = { Text(pat.label(isBn)) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("ai_studio_wallpaper_${pat.id}"),
                        )
                    }
                }
                SliderRow(
                    label = if (isBn) "অ্যানিমেশন স্পিড: ${"%.1f".format(draft.wallpaper.animSpeed)}x" else "Motion Speed: ${"%.1f".format(draft.wallpaper.animSpeed)}x",
                    value = draft.wallpaper.animSpeed,
                    range = 0f..2.5f,
                    testTag = "ai_studio_wp_speed_slider",
                    onChange = { onUpdateDraft(draft.copy(wallpaper = draft.wallpaper.copy(animSpeed = it))) },
                )
                SliderRow(
                    label = if (isBn) "কণা/তরঙ্গ ঘনত্ব: ${(draft.wallpaper.density * 100).roundToInt()}%" else "Pattern Density: ${(draft.wallpaper.density * 100).roundToInt()}%",
                    value = draft.wallpaper.density,
                    range = 0.2f..1.0f,
                    testTag = "ai_studio_wp_density_slider",
                    onChange = { onUpdateDraft(draft.copy(wallpaper = draft.wallpaper.copy(density = it))) },
                )
                SliderRow(
                    label = if (isBn) "গ্লো উজ্জ্বলতা: ${(draft.wallpaper.glowIntensity * 100).roundToInt()}%" else "Glow Intensity: ${(draft.wallpaper.glowIntensity * 100).roundToInt()}%",
                    value = draft.wallpaper.glowIntensity,
                    range = 0f..1f,
                    testTag = "ai_studio_wp_glow_slider",
                    onChange = { onUpdateDraft(draft.copy(wallpaper = draft.wallpaper.copy(glowIntensity = it))) },
                )
                SliderRow(
                    label = if (isBn) "ব্যাকগ্রাউন্ড ডিম: ${draft.bgDimPct}%" else "Background Dim: ${draft.bgDimPct}%",
                    value = draft.bgDimPct.toFloat(),
                    range = 0f..65f,
                    testTag = "ai_studio_bg_dim_slider",
                    onChange = { onUpdateDraft(draft.copy(bgDimPct = it.roundToInt())) },
                )
            }
        }

        // Layout & Optional EMO Companion card
        ElevatedCard(
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_studio_layout_emo_card"),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionTitle(
                    icon = Icons.Filled.Tune,
                    title = if (isBn) "লেআউট ও ইমো চরিত্র" else "Layout & EMO Companion",
                )
                PreferenceToggleRow(
                    title = if (isBn) "এই থিমের সাথে কাস্টম সাইজ সেট করুন" else "Apply custom layout sizing with theme",
                    subtitle = if (isBn) "উচ্চতা, গ্যাপ, আইকন ও ফন্ট সাইজ পরিবর্তন হবে" else "Sets height, key spacing, icon & label scale on Apply",
                    checked = draft.layout.applyLayout,
                    testTag = "ai_studio_apply_layout_switch",
                    onCheckedChange = {
                        onUpdateDraft(draft.copy(layout = draft.layout.copy(applyLayout = it)))
                    },
                )
                AnimatedVisibility(visible = draft.layout.applyLayout) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            KeySpacingMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = draft.layout.spacingMode == mode,
                                    onClick = {
                                        onUpdateDraft(draft.copy(layout = draft.layout.copy(spacingMode = mode)))
                                    },
                                    label = { Text(mode.label(isBn)) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                )
                            }
                        }
                        SliderRow(
                            label = if (isBn) "কিবোর্ড উচ্চতা: ${draft.layout.heightPct}%" else "Keyboard Height: ${draft.layout.heightPct}%",
                            value = draft.layout.heightPct.toFloat(),
                            range = AppAppearancePrefs.MIN_HEIGHT.toFloat()..AppAppearancePrefs.MAX_HEIGHT.toFloat(),
                            testTag = "ai_studio_layout_height_slider",
                            onChange = { onUpdateDraft(draft.copy(layout = draft.layout.copy(heightPct = it.roundToInt()))) },
                        )
                        SliderRow(
                            label = if (isBn) "আইকন সাইজ: ${draft.layout.keyIconScalePct}%" else "Icon Scale: ${draft.layout.keyIconScalePct}%",
                            value = draft.layout.keyIconScalePct.toFloat(),
                            range = AppAppearancePrefs.MIN_SCALE.toFloat()..AppAppearancePrefs.MAX_SCALE.toFloat(),
                            testTag = "ai_studio_layout_icon_slider",
                            onChange = { onUpdateDraft(draft.copy(layout = draft.layout.copy(keyIconScalePct = it.roundToInt()))) },
                        )
                        SliderRow(
                            label = if (isBn) "অক্ষরের সাইজ: ${draft.layout.keyLabelScalePct}%" else "Label Scale: ${draft.layout.keyLabelScalePct}%",
                            value = draft.layout.keyLabelScalePct.toFloat(),
                            range = AppAppearancePrefs.MIN_SCALE.toFloat()..AppAppearancePrefs.MAX_SCALE.toFloat(),
                            testTag = "ai_studio_layout_label_slider",
                            onChange = { onUpdateDraft(draft.copy(layout = draft.layout.copy(keyLabelScalePct = it.roundToInt()))) },
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                Text(
                    text = if (isBn) "🤖 ঐচ্ছিক ইমো পেট ব্যাকড্রপ:" else "🤖 Optional Paired EMO Companion:",
                    style = MaterialTheme.typography.labelMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = draft.pairedEmoForm == null,
                        onClick = { onUpdateDraft(draft.copy(pairedEmoForm = null)) },
                        label = { Text(if (isBn) "শুধু ওয়ালপেপার" else "Wallpaper Only") },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    )
                    EmoForm.entries.forEach { form ->
                        FilterChip(
                            selected = draft.pairedEmoForm == form,
                            onClick = { onUpdateDraft(draft.copy(pairedEmoForm = form)) },
                            label = { Text("${form.badge} ${form.label(isBn)}") },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        )
                    }
                }
            }
        }
    }
}

private fun readTargetColor(draft: AiGeneratedTheme, target: ColorTarget): Int = when (target) {
    ColorTarget.BG_TOP -> if (draft.bgTop != 0) draft.bgTop else draft.bg
    ColorTarget.BG_BOTTOM -> if (draft.bgBottom != 0) draft.bgBottom else draft.bg
    ColorTarget.KEY_FILL -> draft.key
    ColorTarget.FN_FILL -> draft.fn
    ColorTarget.TEXT -> draft.text
    ColorTarget.ACCENT -> draft.accent
    ColorTarget.BORDER -> draft.border
    ColorTarget.WALLPAPER_PRIMARY -> draft.wallpaper.primaryHex
    ColorTarget.WALLPAPER_SECONDARY -> draft.wallpaper.secondaryHex
}

private fun applyTargetColor(draft: AiGeneratedTheme, target: ColorTarget, col: Int): AiGeneratedTheme = when (target) {
    ColorTarget.BG_TOP -> draft.copy(bgTop = col, bg = mixColor(col, if (draft.bgBottom != 0) draft.bgBottom else col, 0.5f))
    ColorTarget.BG_BOTTOM -> draft.copy(bgBottom = col, bg = mixColor(if (draft.bgTop != 0) draft.bgTop else col, col, 0.5f))
    ColorTarget.KEY_FILL -> draft.copy(key = col, keyTop = col, keyBottom = mixColor(col, draft.bg, 0.25f))
    ColorTarget.FN_FILL -> draft.copy(fn = col)
    ColorTarget.TEXT -> draft.copy(text = col)
    ColorTarget.ACCENT -> draft.copy(accent = col, press = col)
    ColorTarget.BORDER -> draft.copy(border = col)
    ColorTarget.WALLPAPER_PRIMARY -> draft.copy(wallpaper = draft.wallpaper.copy(primaryHex = col))
    ColorTarget.WALLPAPER_SECONDARY -> draft.copy(wallpaper = draft.wallpaper.copy(secondaryHex = col))
}
