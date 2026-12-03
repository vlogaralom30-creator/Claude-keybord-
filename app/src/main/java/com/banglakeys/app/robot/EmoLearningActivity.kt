package com.banglakeys.app.robot

import android.app.Application
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.banglakeys.app.AppLanguage
import com.banglakeys.app.AppLocale
import com.banglakeys.app.TypoFixStore
import com.banglakeys.app.appStr
import com.example.R
import com.example.ui.theme.BanglaKeysTheme
import kotlinx.coroutines.flow.StateFlow

class EmoLearningViewModel(application: Application) : AndroidViewModel(application) {
    val state: StateFlow<EmoLearningSnapshot> = EmoLearningStore.state
    val typoState: StateFlow<TypoFixStore.TypoFixSnapshot> = TypoFixStore.state

    init {
        refresh()
    }

    fun refresh() {
        val ctx = getApplication<Application>()
        EmoLearningStore.snapshot(ctx)
        TypoFixStore.snapshot(ctx)
    }

    fun setLearningEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        EmoLearningStore.setEnabled(ctx, enabled)
        val snap = EmoLearningStore.snapshot(ctx)
        EmoBrainHub.express(
            face = if (enabled) snap.stage.face else FaceId.CALM,
            speech = if (enabled) {
                AppLocale.pick(ctx, "Learning Mode enabled!", "Learning Mode চালু হলো!")
            } else {
                AppLocale.pick(ctx, "Learning Mode paused", "Learning Mode বিরতিতে")
            },
            forceSpeech = true,
        )
    }

    fun teachFromSandbox(text: String) {
        EmoLearningStore.recordSandboxInput(getApplication(), text)
    }

    fun cleanLearnedWordsWithGemini(onResult: (TypoFixStore.BatchCleanResult) -> Unit) {
        TypoFixStore.cleanLearnedWordsWithGemini(getApplication(), onResult)
    }

    fun undoTypoFix(wrongWord: String) {
        TypoFixStore.undoFix(getApplication(), wrongWord)
    }

    fun resetAll() {
        val ctx = getApplication<Application>()
        EmoLearningStore.reset(ctx, clearVocabularyAndRecents = true)
        EmoBrainHub.express(
            face = FaceId.CURIOUS,
            speech = AppLocale.pick(ctx, "Starting fresh!", "নতুন করে শুরু করছি!"),
            forceSpeech = true,
        )
    }
}

private object LearningPal {
    val Bg = Color(0xFF080C12)
    val Card = Color(0xFF0F1622)
    val CardAlt = Color(0xFF152030)
    val Border = Color(0xFF1F3448)
    val Cyan = Color(0xFF36D1FF)
    val CyanSoft = Color(0xFF0D2A3C)
    val Mint = Color(0xFF22E58A)
    val MintSoft = Color(0xFF0D2E20)
    val Coral = Color(0xFFFF6B9C)
    val CoralSoft = Color(0xFF351422)
    val TextPrimary = Color(0xFFF1F7FF)
    val TextSub = Color(0xFF8CA8C2)
}

class EmoLearningActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppLocale.refresh(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BanglaKeysTheme(darkTheme = true, dynamicColor = false) {
                val app = this@EmoLearningActivity.application
                val vm: EmoLearningViewModel = viewModel(
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return EmoLearningViewModel(app) as T
                        }
                    }
                )
                EmoLearningScreen(
                    viewModel = vm,
                    onBack = { finish() },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EmoLearningScreen(
    viewModel: EmoLearningViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val appLanguage by AppLocale.state.collectAsStateWithLifecycle()
    val isBn = appLanguage == AppLanguage.BN
    val snap by viewModel.state.collectAsStateWithLifecycle()
    val typoSnap by viewModel.typoState.collectAsStateWithLifecycle()
    var sandboxText by remember { mutableStateOf("") }
    var showResetDialog by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = LearningPal.Bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = LearningPal.Bg,
                    titleContentColor = LearningPal.TextPrimary,
                    navigationIconContentColor = LearningPal.TextPrimary,
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("btn_learning_back"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = appStr(R.string.cd_back_icon),
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = appStr(R.string.emo_learning_title),
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = appStr(R.string.emo_learning_subtitle),
                            fontSize = 11.5.sp,
                            color = LearningPal.TextSub,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    Surface(
                        color = if (snap.enabled) LearningPal.MintSoft else LearningPal.CardAlt,
                        shape = RoundedCornerShape(99.dp),
                        border = BorderStroke(
                            1.dp,
                            if (snap.enabled) LearningPal.Mint.copy(alpha = 0.55f) else LearningPal.Border,
                        ),
                        modifier = Modifier.padding(end = 12.dp),
                    ) {
                        Text(
                            text = if (snap.enabled) {
                                if (isBn) "সক্রিয়" else "Active"
                            } else {
                                if (isBn) "বিরতি" else "Paused"
                            },
                            color = if (snap.enabled) LearningPal.Mint else LearningPal.TextSub,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            LearningPal.Bg,
                            Color(0xFF0A111B),
                            LearningPal.Bg,
                        )
                    )
                ),
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .align(Alignment.TopCenter)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1. Hero EMO Brain & Overall Understanding Card
                Surface(
                    color = LearningPal.Card,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, LearningPal.Cyan.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 116.dp, height = 80.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF05080D))
                                    .border(1.dp, LearningPal.Cyan.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                    .testTag("learning_face_view"),
                            ) {
                                AndroidView(
                                    factory = { ctx ->
                                        LearningVisorFaceView(ctx).apply {
                                            currentFace = snap.stage.face
                                        }
                                    },
                                    update = { view ->
                                        view.currentFace = snap.stage.face
                                        view.invalidate()
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Surface(
                                    color = LearningPal.CyanSoft,
                                    shape = RoundedCornerShape(99.dp),
                                ) {
                                    Text(
                                        text = snap.stage.title(isBn),
                                        color = LearningPal.Cyan,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                                Text(
                                    text = if (isBn) {
                                        "${snap.overallPercent}% বোঝার ক্ষমতা"
                                    } else {
                                        "${snap.overallPercent}% Understanding"
                                    },
                                    color = LearningPal.TextPrimary,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.testTag("learning_overall_percent_text"),
                                )
                                Text(
                                    text = snap.stage.subtitle(isBn),
                                    color = LearningPal.TextSub,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                )
                            }
                        }

                        EmoGradientProgressBar(
                            progress = snap.overallProgress,
                            trackColor = LearningPal.CardAlt,
                            gradientColors = listOf(LearningPal.Cyan, LearningPal.Mint),
                            heightDp = 14,
                            testTag = "learning_overall_progress_bar",
                        )

                        // Toggle Switch Row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(LearningPal.CardAlt)
                                .clickable { viewModel.setLearningEnabled(!snap.enabled) }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Psychology,
                                contentDescription = null,
                                tint = if (snap.enabled) LearningPal.Cyan else LearningPal.TextSub,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isBn) "অটো-লার্নিং মোড" else "Auto-Learning Mode",
                                    color = LearningPal.TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = if (isBn) {
                                        "আপনার শব্দ, পরের শব্দের ধারা ও ইমোজি অভ্যাস মনে রাখবে"
                                    } else {
                                        "Remembers your words, next-word patterns, and emoji habits"
                                    },
                                    color = LearningPal.TextSub,
                                    fontSize = 11.5.sp,
                                )
                            }
                            Switch(
                                checked = snap.enabled,
                                onCheckedChange = { viewModel.setLearningEnabled(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF031721),
                                    checkedTrackColor = LearningPal.Cyan,
                                    uncheckedThumbColor = LearningPal.TextSub,
                                    uncheckedTrackColor = LearningPal.Card,
                                ),
                                modifier = Modifier.testTag("switch_learning_mode"),
                            )
                        }
                    }
                }

                // 2. Typing Pattern Understanding Card
                LearningBreakdownCard(
                    icon = Icons.Filled.Keyboard,
                    accent = LearningPal.Cyan,
                    accentSoft = LearningPal.CyanSoft,
                    title = if (isBn) "টাইপিং প্যাটার্ন" else "Typing Patterns",
                    subtitle = snap.languageStyleLabel,
                    percent = snap.typingPatternPercent,
                    progress = snap.typingPatternProgress,
                    gradientColors = listOf(Color(0xFF1BA9E6), LearningPal.Cyan),
                    progressTag = "learning_typing_progress_bar",
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatMiniChip(
                            label = if (isBn) "শেখা শব্দ" else "Learned Words",
                            value = "${snap.totalLearnedWords}",
                            sub = if (isBn) {
                                "বাংলা ${snap.learnedBnWords} · ইংরেজি ${snap.learnedEnWords}"
                            } else {
                                "BN ${snap.learnedBnWords} · EN ${snap.learnedEnWords}"
                            },
                            accent = LearningPal.Cyan,
                            modifier = Modifier.weight(1f),
                        )
                        StatMiniChip(
                            label = if (isBn) "পরের শব্দ (বাইগ্রাম)" else "Next Words (Bigram)",
                            value = "${snap.bigramCount}",
                            sub = if (isBn) {
                                "সাজেশন গ্রহণ ${snap.suggestionAccepts}"
                            } else {
                                "Suggestions used ${snap.suggestionAccepts}"
                            },
                            accent = LearningPal.Mint,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (snap.totalLearnedWords == 0 && snap.totalWordCommits == 0) {
                        EmptyHintBox(
                            text = if (isBn) {
                                "কিবোর্ডে বাংলা বা ইংরেজি টাইপ করলে এখানে আপনার শব্দভাণ্ডার ও পরের শব্দের প্রগ্রেস দেখা যাবে।"
                            } else {
                                "Type in English or Bangla on the keyboard to track your learned vocabulary and next-word progress."
                            },
                        )
                    }
                }

                // 2.5 AI Word Cleaner & Local Typo Cache Card
                TypoFixCleanerCard(
                    typoSnap = typoSnap,
                    isBn = isBn,
                    onCleanClick = {
                        viewModel.cleanLearnedWordsWithGemini { res ->
                            Toast.makeText(
                                context,
                                if (isBn) res.messageBn else res.messageEn,
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    onUndoFix = { wrongWord ->
                        viewModel.undoTypoFix(wrongWord)
                        Toast.makeText(
                            context,
                            if (isBn) "“$wrongWord” সংশোধন বাদ দেওয়া হয়েছে" else "Undid auto-fix for “$wrongWord”",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                )

                // 3. Emoji Usage Preferences Card
                LearningBreakdownCard(
                    icon = Icons.Filled.EmojiEmotions,
                    accent = LearningPal.Coral,
                    accentSoft = LearningPal.CoralSoft,
                    title = if (isBn) "ইমোজি পছন্দ" else "Emoji Preferences",
                    subtitle = if (isBn) {
                        "মুড স্টাইল: ${snap.emojiVibeLabel}"
                    } else {
                        "Mood style: ${snap.emojiVibeLabel}"
                    },
                    percent = snap.emojiPreferencePercent,
                    progress = snap.emojiPreferenceProgress,
                    gradientColors = listOf(LearningPal.Coral, Color(0xFFFFA36C)),
                    progressTag = "learning_emoji_progress_bar",
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatMiniChip(
                            label = if (isBn) "মোট ইমোজি ব্যবহার" else "Total Emoji Uses",
                            value = "${snap.totalEmojiUses}",
                            sub = if (isBn) {
                                "ভিন্ন ইমোজি ${snap.uniqueEmojisCount}টি"
                            } else {
                                "${snap.uniqueEmojisCount} unique"
                            },
                            accent = LearningPal.Coral,
                            modifier = Modifier.weight(1f),
                        )
                        StatMiniChip(
                            label = if (isBn) "মুড ও স্কিন-টোন" else "Moods & Tones",
                            value = "${snap.moodKeywordMatches}",
                            sub = if (isBn) {
                                "টোন পছন্দ ${snap.skinTonesRemembered}টি"
                            } else {
                                "${snap.skinTonesRemembered} skin tones"
                            },
                            accent = Color(0xFFFFC857),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (snap.topEmojis.isNotEmpty()) {
                        Text(
                            text = if (isBn) "আপনার সবচেয়ে প্রিয় ইমোজিগুলো" else "Your Top Emojis",
                            color = LearningPal.TextSub,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("learning_top_emojis_row"),
                        ) {
                            for (item in snap.topEmojis) {
                                Surface(
                                    color = LearningPal.CardAlt,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, LearningPal.Coral.copy(alpha = 0.38f)),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    ) {
                                        Text(text = item.emoji, fontSize = 18.sp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "×${item.count}",
                                            color = LearningPal.Coral,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        EmptyHintBox(
                            text = if (isBn) {
                                "চ্যাট বা প্র্যাকটিস কিবোর্ডে ইমোজি ব্যবহার করলে EMO আপনার প্রিয় ইমোজিগুলো এখানে গুছিয়ে রাখবে।"
                            } else {
                                "Use emojis while chatting or practicing so EMO can organize your favorites here."
                            },
                        )
                    }
                }

                // 4. Live Practice Sandbox Card (Real input updates real stats)
                Surface(
                    color = LearningPal.Card,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, LearningPal.Border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = LearningPal.Mint,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = if (isBn) "লাইভ শেখানো" else "Teach EMO Live",
                                color = LearningPal.TextPrimary,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            text = if (isBn) {
                                "আপনার প্রিয় শব্দ বা ইমোজি এখানে লিখে পাঠালে EMO তা সাথে সাথে শিখে প্রগ্রেস আপডেট করবে।"
                            } else {
                                "Send your favorite words or emojis here so EMO learns them right away and updates progress."
                            },
                            color = LearningPal.TextSub,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        )
                        OutlinedTextField(
                            value = sandboxText,
                            onValueChange = { sandboxText = it },
                            placeholder = {
                                Text(
                                    text = if (isBn) {
                                        "যেমন: আমি বাংলায় লিখি 😍"
                                    } else {
                                        "Example: Happy typing today 😍"
                                    },
                                    color = LearningPal.TextSub.copy(alpha = 0.7f),
                                )
                            },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = LearningPal.TextPrimary,
                                unfocusedTextColor = LearningPal.TextPrimary,
                                focusedBorderColor = LearningPal.Cyan,
                                unfocusedBorderColor = LearningPal.Border,
                                focusedContainerColor = LearningPal.CardAlt,
                                unfocusedContainerColor = LearningPal.CardAlt,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("learning_sandbox_input"),
                        )
                        Button(
                            onClick = {
                                val trimmed = sandboxText.trim()
                                if (trimmed.isEmpty()) {
                                    Toast.makeText(
                                        context,
                                        if (isBn) "আগে কোনো শব্দ বা ইমোজি লিখুন" else "Enter a word or emoji first",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    viewModel.teachFromSandbox(trimmed)
                                    sandboxText = ""
                                    Toast.makeText(
                                        context,
                                        if (isBn) "EMO আপনার প্যাটার্নটি শিখে নিয়েছে!" else "EMO learned your pattern!",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LearningPal.Cyan,
                                contentColor = Color(0xFF031721),
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("btn_teach_emo"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isBn) "EMO-কে শেখান" else "Teach EMO",
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                // 5. Reset Learning Data
                OutlinedButton(
                    onClick = { showResetDialog = true },
                    border = BorderStroke(1.dp, Color(0xFFFF5A6E).copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF5A6E)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("btn_reset_learning"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isBn) "লার্নিং ডেটা রিসেট করুন" else "Reset Learning Data",
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showResetDialog) {
        androidx.activity.compose.BackHandler { showResetDialog = false }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xB804080E))
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                ) { showResetDialog = false }
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = LearningPal.Card,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, LearningPal.Border),
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                    ) {},
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = if (isBn) "লার্নিং মেমোরি মুছবেন?" else "Reset Learning Memory?",
                        color = LearningPal.TextPrimary,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (isBn) {
                            "EMO-র শেখা শব্দ, পরের শব্দের প্যাটার্ন এবং প্রিয় ইমোজির হিসাব শূন্য থেকে শুরু হবে।"
                        } else {
                            "All learned words, next-word patterns, and favorite emoji counts will reset to zero."
                        },
                        color = LearningPal.TextSub,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = { showResetDialog = false },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text(if (isBn) "বাতিল" else "Cancel", color = LearningPal.TextSub)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(
                            onClick = {
                                viewModel.resetAll()
                                showResetDialog = false
                                Toast.makeText(
                                    context,
                                    if (isBn) "EMO লার্নিং ডেটা রিসেট হয়েছে" else "EMO learning data reset",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("btn_confirm_reset_learning"),
                        ) {
                            Text(
                                if (isBn) "মুছে ফেলুন" else "Reset",
                                color = Color(0xFFFF5A6E),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun LearningBreakdownCard(
    icon: ImageVector,
    accent: Color,
    accentSoft: Color,
    title: String,
    subtitle: String,
    percent: Int,
    progress: Float,
    gradientColors: List<Color>,
    progressTag: String,
    content: @Composable () -> Unit,
) {
    Surface(
        color = LearningPal.Card,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, LearningPal.Border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(accentSoft),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = LearningPal.TextPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = subtitle,
                        color = LearningPal.TextSub,
                        fontSize = 12.sp,
                    )
                }
                Surface(
                    color = accentSoft,
                    shape = RoundedCornerShape(99.dp),
                ) {
                    Text(
                        text = "$percent%",
                        color = accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            EmoGradientProgressBar(
                progress = progress,
                trackColor = LearningPal.CardAlt,
                gradientColors = gradientColors,
                heightDp = 10,
                testTag = progressTag,
            )

            content()
        }
    }
}

@Composable
fun EmoGradientProgressBar(
    progress: Float,
    trackColor: Color,
    gradientColors: List<Color>,
    heightDp: Int,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "emo_learning_progress",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(CircleShape)
            .background(trackColor)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = clamped,
                    range = 0f..1f,
                )
            }
            .testTag(testTag),
    ) {
        if (animated > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(gradientColors)),
            )
        }
    }
}

@Composable
private fun StatMiniChip(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = LearningPal.CardAlt,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, LearningPal.Border),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                color = LearningPal.TextSub,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                color = accent,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = sub,
                color = LearningPal.TextSub,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun TypoFixCleanerCard(
    typoSnap: TypoFixStore.TypoFixSnapshot,
    isBn: Boolean,
    onCleanClick: () -> Unit,
    onUndoFix: (String) -> Unit,
) {
    Surface(
        color = LearningPal.Card,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, LearningPal.Mint.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(LearningPal.MintSoft),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Spellcheck,
                        contentDescription = null,
                        tint = LearningPal.Mint,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isBn) "AI শব্দ সংশোধন ও ক্যাশ" else "AI Word Cleaner & Typo Cache",
                        color = LearningPal.TextPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (isBn) {
                            "ভুল বানান ঠিক করে লোকালি সেভ রাখে — Gemini টোকেন বাঁচে"
                        } else {
                            "Fixes learned typos once & caches locally to save Gemini tokens"
                        },
                        color = LearningPal.TextSub,
                        fontSize = 11.5.sp,
                    )
                }
                Surface(
                    color = LearningPal.MintSoft,
                    shape = RoundedCornerShape(99.dp),
                ) {
                    Text(
                        text = "${typoSnap.totalFixes}",
                        color = LearningPal.Mint,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatMiniChip(
                    label = if (isBn) "সংশোধিত শব্দ" else "Fixed Words",
                    value = "${typoSnap.activeCorrectionCount}",
                    sub = if (isBn) {
                        "AI ${typoSnap.geminiFixedCount} · সঠিক ${typoSnap.verifiedCleanCount}"
                    } else {
                        "${typoSnap.geminiFixedCount} AI · ${typoSnap.verifiedCleanCount} clean"
                    },
                    accent = LearningPal.Mint,
                    modifier = Modifier.weight(1f),
                )
                StatMiniChip(
                    label = if (isBn) "ক্যাশ হিট ও টোকেন" else "Cache Hits & Savings",
                    value = "${typoSnap.totalCacheHits}",
                    sub = if (isBn) {
                        "~${typoSnap.estimatedTokensSaved} টোকেন সাশ্রয়"
                    } else {
                        "~${typoSnap.estimatedTokensSaved} tokens saved"
                    },
                    accent = LearningPal.Cyan,
                    modifier = Modifier.weight(1f),
                )
            }

            Button(
                onClick = onCleanClick,
                enabled = !typoSnap.cleaningInProgress,
                colors = ButtonDefaults.buttonColors(
                    containerColor = LearningPal.Mint,
                    contentColor = Color(0xFF041C11),
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("btn_clean_typos_gemini"),
            ) {
                if (typoSnap.cleaningInProgress) {
                    CircularProgressIndicator(
                        color = Color(0xFF041C11),
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isBn) "Gemini দিয়ে যাচাই হচ্ছে…" else "Cleaning with Gemini…",
                        fontWeight = FontWeight.Bold,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isBn) "শেখা শব্দগুলো Gemini দিয়ে ঠিক করুন" else "Clean Learned Words with Gemini",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            val statusText = if (isBn) typoSnap.lastStatusMessageBn else typoSnap.lastStatusMessageEn
            if (statusText.isNotBlank()) {
                EmptyHintBox(text = statusText)
            }

            if (typoSnap.entries.isNotEmpty()) {
                Text(
                    text = if (isBn) "সাম্প্রতিক সংশোধন (বাদ দিতে ✕ চাপুন)" else "Recent Auto-Fixes (tap ✕ to undo)",
                    color = LearningPal.TextSub,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("typo_fix_chips_row"),
                ) {
                    typoSnap.entries.take(12).forEachIndexed { idx, entry ->
                        Surface(
                            color = LearningPal.CardAlt,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (entry.source == TypoFixStore.FixSource.GEMINI) {
                                    LearningPal.Cyan.copy(alpha = 0.45f)
                                } else {
                                    LearningPal.Mint.copy(alpha = 0.42f)
                                },
                            ),
                            modifier = Modifier.testTag("typo_fix_chip_$idx"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            ) {
                                Text(
                                    text = "${entry.wrong} → ${entry.fixed}",
                                    color = LearningPal.TextPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                IconButton(
                                    onClick = { onUndoFix(entry.wrong) },
                                    modifier = Modifier
                                        .size(32.dp)
                                        .testTag("btn_undo_typo_$idx"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = if (isBn) "${entry.wrong} সংশোধন বাদ" else "Undo fix for ${entry.wrong}",
                                        tint = LearningPal.TextSub,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                EmptyHintBox(
                    text = if (isBn) {
                        "উদাহরণ: Tmake→Tomake, Bisas→Bhisshas, Languge→Language, সের→স্যার, আমমু→আম্মু — টাইপ করলেই স্বয়ংক্রিয়ভাবে লোকাল ক্যাশ তৈরি হবে।"
                    } else {
                        "Examples: Tmake→Tomake, Bisas→Bhisshas, Languge→Language, সের→স্যার, আমমু→আম্মু — fixed automatically and cached locally."
                    },
                )
            }
        }
    }
}

@Composable
private fun EmptyHintBox(text: String) {
    Surface(
        color = LearningPal.CardAlt,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, LearningPal.Border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            color = LearningPal.TextSub,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(12.dp),
        )
    }
}

private class LearningVisorFaceView(
    context: android.content.Context,
) : android.view.View(context) {
    var currentFace: FaceId = FaceId.CURIOUS
    private val platePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF060A10.toInt()
    }
    private val outlinePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x5536D1FF
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = (1.5f * context.resources.displayMetrics.density).coerceAtLeast(1.5f)
    }
    private val eyePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF36D1FF.toInt()
    }

    init {
        isClickable = true
        contentDescription = "EMO Learning Visor"
        setOnClickListener {
            EmoBrainHub.handleEvent(RobotEvent.Tap)
            invalidate()
        }
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        FaceRenderer.draw(
            canvas = canvas,
            face = currentFace,
            cx = w / 2f,
            cy = h / 2f,
            plateW = w * 0.94f,
            plateH = h * 0.90f,
            eyeGap = w * 0.40f,
            eyeSize = h * 0.34f,
            blink = 0f,
            eyePaint = eyePaint,
            platePaint = platePaint,
            plateOutline = outlinePaint,
            glow = true,
        )
    }
}
