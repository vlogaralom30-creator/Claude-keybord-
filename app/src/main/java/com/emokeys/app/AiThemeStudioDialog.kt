package com.emokeys.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.emokeys.app.robot.EmoForm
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
) {
    val ctx = LocalContext.current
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
        mutableStateOf(initialTheme?.layout?.applyLayout == true)
    }
    var studioTab by remember { mutableIntStateOf(0) } // 0 = AI Chat Builder, 1 = Manual Studio
    var previewExpanded by remember { mutableStateOf(true) }
    var isGenerating by remember { mutableStateOf(false) }
    var showMemoryDialog by remember { mutableStateOf(false) }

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
        onDispose {
            voiceInput.destroy()
        }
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

    val keyAvailable = remember(isGenerating, chatHistory.size) { GeminiConfig.hasKey(ctx) }
    val scrollState = rememberScrollState()

    // Scroll gently to bottom whenever a new turn arrives
    LaunchedEffect(chatHistory.size, isGenerating) {
        if (studioTab == 0 && scrollState.maxValue > 0) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    fun sendChatMessage(rawMessage: String) {
        val clean = rawMessage.trim()
        if (clean.isEmpty() || isGenerating) return
        if (isVoiceListening) {
            voiceInput.stop()
            isVoiceListening = false
        }
        val userTurn = AiThemeChatTurn(
            role = AiThemeChatRole.USER,
            text = clean,
        )
        val historyWithUser = AiThemeMemoryStore.appendChatTurn(ctx, sessionKey, userTurn)
        chatHistory = historyWithUser
        chatInput = ""
        isGenerating = true

        GeminiThemeDesigner.chatStep(
            ctx = ctx,
            userMessage = clean,
            history = historyWithUser.dropLast(1),
            currentDraft = draft,
            memoryNotes = memoryNotes,
            includeLayout = includeLayout,
            pairedEmoForm = draft.pairedEmoForm,
        ) { outcome ->
            isGenerating = false
            if (outcome.ok) {
                var appliedJson: String? = null
                var appliedName: String? = null
                if (outcome.shouldUpdateTheme && outcome.updatedTheme != null) {
                    draft = outcome.updatedTheme
                    hexInput = AiThemeColorUtils.toHexString(readTargetColor(draft, activeColorTarget))
                    previewRevision++
                    appliedJson = draft.toJson().toString()
                    appliedName = "${draft.emoji} ${draft.name}"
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
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape,
                                modifier = Modifier.size(38.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(draft.emoji, style = MaterialTheme.typography.titleMedium)
                                }
                            }
                            Column {
                                Text(
                                    text = if (isBn) "AI থিম চ্যাট স্টুডিও" else "AI Theme Chat Studio",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${draft.name} · ${draft.style.name} · ${draft.wallpaper.pattern.label(isBn)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FilterChip(
                                selected = memoryNotes.isNotEmpty(),
                                onClick = { showMemoryDialog = true },
                                leadingIcon = {
                                    Icon(Icons.Filled.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = {
                                    Text(
                                        text = if (isBn) "মেমোরি (${memoryNotes.size})" else "Memory (${memoryNotes.size})",
                                        maxLines = 1,
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("ai_studio_memory_btn"),
                            )
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("ai_studio_close_btn"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = if (isBn) "বন্ধ করুন" else "Close",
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
                            // Chat Composer Bar right above Save bar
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
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("ai_studio_save_copy_btn"),
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isBn) "নতুন কপি" else "Save Copy")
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
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("ai_studio_save_apply_btn"),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isBn) "সেভ ও কিবোর্ডে সেট করুন" else "Save & Apply Theme")
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // 1. Live Interactive Keyboard Preview (Always accessible, collapsible for larger chat view)
                    ElevatedCard(
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().testTag("ai_studio_live_preview_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { previewExpanded = !previewExpanded }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (isBn) "⚡ লাইভ কিবোর্ড প্রিভিউ" else "⚡ Live Keyboard Preview",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (previewText.isNotEmpty()) {
                                        Text(
                                            text = "\"${previewText.takeLast(14)}\"",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Icon(
                                        imageVector = if (previewExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = if (previewExpanded) "Collapse preview" else "Expand preview",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            AnimatedVisibility(visible = previewExpanded) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp)),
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

                    // 2. Chat Designer vs Manual Studio Tabs
                    TabRow(
                        selectedTabIndex = studioTab,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .testTag("ai_studio_mode_tabs"),
                    ) {
                        Tab(
                            selected = studioTab == 0,
                            onClick = { studioTab = 0 },
                            text = { Text(if (isBn) "💬 AI চ্যাট ডিজাইনার" else "💬 AI Chat Builder") },
                            icon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.testTag("ai_studio_tab_chat"),
                        )
                        Tab(
                            selected = studioTab == 1,
                            onClick = { studioTab = 1 },
                            text = { Text(if (isBn) "🎛️ ম্যানুয়াল স্টুডিও" else "🎛️ Manual Studio") },
                            icon = { Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.testTag("ai_studio_tab_manual"),
                        )
                    }

                    // 3. Active Workspace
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
                                onUpdateDraft = { updated ->
                                    draft = updated.normalized()
                                    includeLayout = draft.layout.applyLayout
                                    hexInput = AiThemeColorUtils.toHexString(readTargetColor(draft, activeColorTarget))
                                    previewRevision++
                                },
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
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
}

@Composable
private fun AiChatDesignerPane(
    isBn: Boolean,
    keyAvailable: Boolean,
    starterMoods: List<GeminiThemeDesigner.StarterMood>,
    draft: AiGeneratedTheme,
    chatHistory: List<AiThemeChatTurn>,
    isGenerating: Boolean,
    onOpenVault: () -> Unit,
    onSelectStarterMood: (GeminiThemeDesigner.StarterMood) -> Unit,
    onQuickSuggestionClick: (String) -> Unit,
    onRestoreTheme: (AiGeneratedTheme) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_studio_chat_pane"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (!keyAvailable) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("ai_studio_error_banner"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (isBn) "Gemini API Key সেট করা নেই" else "Add a Gemini API key to chat with AI",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    FilledTonalButton(
                        onClick = onOpenVault,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("ai_studio_open_vault_btn"),
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isBn) "API Vault" else "API Vault")
                    }
                }
            }
        }

        // Quick starter moods row (tap to preview & kick off AI discussion)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            starterMoods.forEach { mood ->
                FilterChip(
                    selected = draft.promptSummary == mood.preview.promptSummary,
                    onClick = { onSelectStarterMood(mood) },
                    enabled = !isGenerating,
                    label = { Text("${mood.preview.emoji} ${mood.title(isBn)}", maxLines = 1) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ai_studio_starter_${mood.id}"),
                )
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

        if (isGenerating) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(0.84f).testTag("ai_studio_chat_loading"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.2.dp,
                    )
                    Text(
                        text = if (isBn) "✨ AI ভাবছে ও প্রিভিউ বানাচ্ছে..." else "✨ AI is designing & updating preview...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_chat_turn_$turnIndex"),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            color = when {
                turn.isError -> MaterialTheme.colorScheme.errorContainer
                isUser -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
            },
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp,
            ),
            modifier = Modifier.widthIn(max = 520.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = turn.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when {
                        turn.isError -> MaterialTheme.colorScheme.onErrorContainer
                        isUser -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )

                if (restoredTheme != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = if (isBn) "✨ লাইভ আপডেট: ${restoredTheme.emoji} ${restoredTheme.name}"
                                else "✨ Live Update: ${restoredTheme.emoji} ${restoredTheme.name}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            TextButton(
                                onClick = { onRestoreTheme(restoredTheme) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("ai_studio_restore_turn_$turnIndex"),
                            ) {
                                Text(
                                    text = if (isBn) "↺ ফিরে যান" else "↺ Restore",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                if (!turn.savedMemoryNote.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = if (isBn) "🧠 মনে রাখা হয়েছে: ${turn.savedMemoryNote}"
                            else "🧠 Saved to Memory: ${turn.savedMemoryNote}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        if (showSuggestions && turn.quickSuggestions.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                turn.quickSuggestions.forEachIndexed { sIdx, suggestion ->
                    OutlinedButton(
                        onClick = { onSuggestionClick(suggestion) },
                        shape = RoundedCornerShape(99.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ai_studio_chat_suggestion_$sIdx"),
                    ) {
                        Text(suggestion, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatComposerBar(
    isBn: Boolean,
    chatInput: String,
    onChatInputChange: (String) -> Unit,
    includeLayout: Boolean,
    onToggleLayout: () -> Unit,
    isGenerating: Boolean,
    isVoiceListening: Boolean,
    voiceStatus: String,
    onToggleVoice: () -> Unit,
    onClearChat: () -> Unit,
    onSend: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = includeLayout,
                onClick = onToggleLayout,
                label = {
                    Text(
                        text = if (isBn) "লেআউট ও সাইজ AI বদলাবে" else "Allow Layout Tweaks",
                        style = MaterialTheme.typography.labelSmall,
                    )
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("ai_studio_toggle_layout"),
            )
            if (isVoiceListening && voiceStatus.isNotBlank()) {
                Text(
                    text = voiceStatus,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
            }
            TextButton(
                onClick = onClearChat,
                enabled = !isGenerating,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("ai_studio_clear_chat_btn"),
            ) {
                Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isBn) "নতুন চ্যাট" else "New Chat", style = MaterialTheme.typography.labelSmall)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedTextField(
                value = chatInput,
                onValueChange = onChatInputChange,
                placeholder = {
                    Text(
                        text = if (isBn) "বলুন বা লিখুন: যেমন \"পিংক ও বজ্রপাত নিওন থিম বানাও\"..."
                        else "Talk with AI: e.g. \"make pink & lightning neon\" or ask ideas...",
                        maxLines = 2,
                    )
                },
                maxLines = 3,
                shape = RoundedCornerShape(16.dp),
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
                    .size(48.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("ai_studio_voice_btn"),
            ) {
                Icon(
                    imageVector = if (isVoiceListening) Icons.Filled.MicOff else Icons.Filled.Mic,
                    contentDescription = if (isBn) "ভয়েসে বলুন" else "Speak to AI",
                )
            }
            FilledIconButton(
                onClick = onSend,
                enabled = !isGenerating && chatInput.isNotBlank(),
                modifier = Modifier
                    .size(48.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("ai_studio_send_btn"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = if (isBn) "পাঠান" else "Send message",
                )
            }
        }
    }
}

@Composable
private fun AiThemeMemoryDialog(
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
        title = {
            Text(if (isBn) "🧠 AI ডিজাইন মেমোরি" else "🧠 AI Style Memory")
        },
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
                        "এখানে আপনার পছন্দের রঙ, ফন্ট বা থিম স্টাইলের নিয়মগুলো মনে থাকে — প্রতিবার নতুন থিম বানাতে AI এগুলো ব্যবহার করে।"
                    } else {
                        "Your favorite colors, styles, and layout habits saved here are remembered across every chat session."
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
                            Text(if (isBn) "যেমন: আমি ডার্ক পিংক বেশি পছন্দ করি" else "e.g. Always keep high text contrast")
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("ai_studio_add_memory_input"),
                    )
                    FilledTonalButton(
                        onClick = {
                            if (draftRule.isNotBlank()) {
                                onAddNote(draftRule)
                                draftRule = ""
                            }
                        },
                        enabled = draftRule.isNotBlank(),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("ai_studio_add_memory_btn"),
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
                            modifier = Modifier.fillMaxWidth().testTag("ai_memory_note_${note.id}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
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
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("ai_studio_clear_memory_btn"),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualThemeStudioSection(
    isBn: Boolean,
    draft: AiGeneratedTheme,
    activeColorTarget: ColorTarget,
    hexInput: String,
    onSelectColorTarget: (ColorTarget) -> Unit,
    onHexInputChange: (String) -> Unit,
    onUpdateDraft: (AiGeneratedTheme) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    modifier = Modifier.fillMaxWidth().testTag("ai_studio_name_input"),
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

        // Color Palette card
        ElevatedCard(
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().testTag("ai_studio_colors_card"),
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
                    modifier = Modifier.fillMaxWidth().testTag("ai_studio_hex_input"),
                )
            }
        }

        // Key Style & Press Animation card
        ElevatedCard(
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().testTag("ai_studio_style_effect_card"),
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
            }
        }

        // Animated Wallpaper card
        ElevatedCard(
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().testTag("ai_studio_wallpaper_card"),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionTitle(
                    icon = Icons.Filled.AutoAwesome,
                    title = if (isBn) "অ্যানিমেটেড ওয়ালপেপার" else "Animated Canvas Wallpaper",
                )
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
            modifier = Modifier.fillMaxWidth().testTag("ai_studio_layout_emo_card"),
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

@Composable
private fun SliderRow(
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
            modifier = Modifier.fillMaxWidth().testTag(testTag),
        )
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
