package com.emokeys.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.Toast
import com.emokeys.app.robot.EmoBrainHub
import com.emokeys.app.robot.EmoLearningStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class BanglaIME : InputMethodService(), KeyboardView.Listener, VoiceInput.Listener {

    private enum class NoteEditTarget { NEW_NOTE, PINNED_NOTE, RECENT_CLIP }

    private var host: KeyboardHostLayout? = null
    private var secretBannerView: SecretDecodeBannerView? = null
    private var kv: KeyboardView? = null
    private var panelView: NotepadClipboardPanelView? = null
    private var emojiPanelView: EmojiPanelView? = null
    private lateinit var prefs: SharedPreferences
    private lateinit var secretDetector: SecretClipboardDetector
    private var secretClipManager: ClipboardManager? = null
    private var secretClipListener: ClipboardManager.OnPrimaryClipChangedListener? = null
    private var lastAllowSecretBanner = true
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var bannerCollectorJob: Job? = null
    private var tiktokBannerCollectorJob: Job? = null
    private var tiktokStatesCollectorJob: Job? = null
    private var afkCollectorJob: Job? = null
    private var coachCollectorJob: Job? = null
    private var renderedBannerSignature: String = ""
    private var backspaceStreakCount = 0
    private var lastBackspaceStreakMs = 0L
    private var aiConvertRequestId = 0L

    private val buf = StringBuilder()      // active roman/word prefix buffer
    private var secretMode = false
    private val secretBuf = StringBuilder()
    private val secretRoman = StringBuilder()

    private var noteEditMode = false
    private var noteEditTarget = NoteEditTarget.NEW_NOTE
    private var noteEditIndex = -1
    private var noteEditOriginalText = ""
    private val noteEditBuf = StringBuilder()
    private val noteEditRoman = StringBuilder()

    private var userBangla = true          // user-এর পছন্দ করা ভাষা
    private var bangla = true              // এই field-এ কার্যকর ভাষা
    private var symbols = 0                // 0 = অক্ষর, 1 = ?123, 2 = =\<
    private var inputClass = 0
    private var textSelectActive = false

    private var allowSuggest = true
    private var allowLearn = true

    private var haptic = true
    private var sound = false
    private var numRow = false
    private var bnDigitsPref = true
    private var bnLayout = "phonetic"          // "phonetic" | "probhat" (Ridmik fixed)
    private var heightPct = 100

    private lateinit var suggestions: Suggestions
    private lateinit var notes: Notes
    private lateinit var clipboardMemory: ClipboardMemory
    private lateinit var voice: VoiceInput

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate() {
        super.onCreate()
        AppLocale.refresh(this)
        prefs = getSharedPreferences("bk", Context.MODE_PRIVATE)
        userBangla = prefs.getBoolean("bn", true)
        bangla = userBangla
        suggestions = Suggestions(this)
        notes = Notes(this)
        clipboardMemory = ClipboardMemory(this)
        clipboardMemory.start()
        secretDetector = SecretBannerStateHolder.detector(this)
        // PBKDF2 একবার background-এ সেরে রাখি — প্রথম 🔐 send/decode-এ keyboard আটকাবে না
        Thread { SecretCipher.warmUp(SecretConfig.allPassphrases(applicationContext)) }.start()
        if (SecretConfig.clipboardMonitorEnabled(this)) {
            SecretClipboardMonitorService.start(this)
        }
        startSecretClipboardListener()
        voice = VoiceInput(this)
        voice.listener = this
        AfkAutoChatAgent.loadSavedConfig(this)
        EmoKeyboardCoachHub.syncCoachSetting(this)
        if (ThemeStore.ensureVictory16DecDefaultApplied(this)) {
            EmoBrainHub.triggerVictoryCheer(
                isBn = AppLocale.isBangla(this),
                playChime = false,
            )
        }
        com.emokeys.app.robot.EmoRoamingOverlayController.init(this)
    }

    override fun onDestroy() {
        bannerCollectorJob?.cancel()
        tiktokBannerCollectorJob?.cancel()
        tiktokStatesCollectorJob?.cancel()
        afkCollectorJob?.cancel()
        coachCollectorJob?.cancel()
        serviceScope.cancel()
        stopSecretClipboardListener()
        clipboardMemory.stop()
        voice.destroy()
        // voice.destroy() মাঝপথে হলে assistant যেন "paused" হয়ে আটকে না থাকে
        AssistantListenerService.setPaused(false)
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        AppLocale.refresh(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val banner = SecretDecodeBannerView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val h = KeyboardHostLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val v = h.keyboardView
        val pv = h.panelView
        val ev = h.emojiPanelView
        v.listener = this

        banner.listener = object : SecretDecodeBannerView.Listener {
            override fun onReplyClicked(senderName: String) {
                renderedBannerSignature = ""
                SecretBannerStateHolder.dismiss()
                if (senderName == SecretCipher.OPEN_SENDER_LABEL) {
                    SecretConfig.setPinModeEnabled(this@BanglaIME, false)
                    enterSecretModeFor(SecretCipher.OPEN_SENDER_LABEL)
                } else {
                    SecretConfig.setActiveContact(this@BanglaIME, senderName)
                    SecretConfig.setPinModeEnabled(this@BanglaIME, true)
                    enterSecretModeFor(senderName)
                }
                host?.setMode(KeyboardHostLayout.HostMode.KEYBOARD)
            }

            override fun onCopyPlainClicked(plainText: String) {
                ClipboardMemory.ignoreNext(plainText)
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("decoded", plainText))
                Toast.makeText(
                    this@BanglaIME,
                    AppLocale.pick(this@BanglaIME, "📋 Decoded text copied", "📋 ডিকোড করা লেখা কপি হয়েছে"),
                    Toast.LENGTH_SHORT
                ).show()
            }

            override fun onOpenVaultClicked() {
                renderedBannerSignature = ""
                SecretBannerStateHolder.dismiss()
                val i = Intent(this@BanglaIME, SecretComposeActivity::class.java)
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(i)
            }

            override fun onGuideActionClicked(action: SetupGuidance.GuideAction) {
                if (action == SetupGuidance.GuideAction.EXIT_SECRET_MODE) {
                    onSecretCancel()
                } else {
                    SetupGuidance.openAction(this@BanglaIME, action, fromService = true)
                }
            }

            override fun onTikTokDownloadClicked(rawUrl: String) {
                TikTokDownloadCoordinator.startDownload(this@BanglaIME, rawUrl)
            }

            override fun onTikTokCancelClicked(key: String) {
                TikTokDownloadCoordinator.cancelDownload(key)
            }

            override fun onTikTokOpenMediaClicked(uriString: String, isVideo: Boolean) {
                TikTokDownloadCoordinator.dismissBanner()
                TikTokDownloadCoordinator.openSavedMedia(this@BanglaIME, uriString, isVideo)
            }

            override fun onTikTokDismissed(key: String) {
                renderedBannerSignature = ""
                TikTokDownloadCoordinator.dismissBanner(key)
            }

            override fun onDismissed() {
                renderedBannerSignature = ""
                SecretBannerStateHolder.dismiss()
            }
        }

        pv.listener = object : NotepadClipboardPanelView.Listener {
            override fun onBackToKeyboard() {
                host?.setMode(KeyboardHostLayout.HostMode.KEYBOARD)
            }

            override fun onPasteItem(text: String) {
                commitComposing()
                currentInputConnection?.commitText(text, 1)
                host?.setMode(KeyboardHostLayout.HostMode.KEYBOARD)
                refreshStrip()
                updateAutoShift()
            }

            override fun onAddNewNote() {
                startNoteEdit(NoteEditTarget.NEW_NOTE, -1, "")
            }

            override fun onPinRecent(text: String) {
                notes = Notes(this@BanglaIME)
                notes.add(text)
                refreshPanelData()
                Toast.makeText(
                    this@BanglaIME,
                    AppLocale.pick(this@BanglaIME, "📌 Saved as Pinned", "📌 Pinned হিসেবে সেভ হয়েছে"),
                    Toast.LENGTH_SHORT
                ).show()
            }

            override fun onUnpinNote(index: Int, text: String) {
                notes = Notes(this@BanglaIME)
                if (!notes.removeByText(text)) notes.remove(index)
                clipboardMemory.add(text)
                refreshPanelData()
            }

            override fun onEditPinned(index: Int, text: String) {
                startNoteEdit(NoteEditTarget.PINNED_NOTE, index, text)
            }

            override fun onEditRecent(text: String) {
                startNoteEdit(NoteEditTarget.RECENT_CLIP, -1, text)
            }

            override fun onRemovePinned(index: Int, text: String) {
                notes = Notes(this@BanglaIME)
                if (!notes.removeByText(text)) notes.remove(index)
                refreshPanelData()
            }

            override fun onRemoveRecent(text: String) {
                clipboardMemory.remove(text)
                refreshPanelData()
            }

            override fun onClearRecent() {
                clipboardMemory.clear()
                refreshPanelData()
            }

            override fun onDecodeCipher(text: String) {
                SecretClipboardMonitorService.inspectNow(this@BanglaIME, text, force = true)
            }

            override fun onDownloadTikTok(rawText: String) {
                TikTokDownloadCoordinator.startDownload(this@BanglaIME, rawText)
            }

            override fun onCancelTikTokDownload(key: String) {
                TikTokDownloadCoordinator.cancelDownload(key)
            }

            override fun onOpenDownloadedTikTok(uriString: String, isVideo: Boolean) {
                TikTokDownloadCoordinator.openSavedMedia(this@BanglaIME, uriString, isVideo)
            }
        }

        ev.listener = object : EmojiPanelView.Listener {
            override fun onBackToKeyboard() {
                host?.setMode(KeyboardHostLayout.HostMode.KEYBOARD)
            }

            override fun onEmojiSelected(emoji: String) {
                onFeedback()
                when {
                    noteEditMode -> {
                        commitNoteEditRoman()
                        noteEditBuf.append(emoji)
                        updateNoteEditStrip()
                    }
                    secretMode -> {
                        commitSecretRoman()
                        secretBuf.append(emoji)
                        updateSecretStrip()
                    }
                    else -> {
                        commitComposing()
                        currentInputConnection?.commitText(emoji, 1)
                        if (allowLearn) {
                            EmoLearningStore.recordEmojiUsed(this@BanglaIME, emoji)
                        }
                        kv?.notifyEmoWord(emoji, !allowLearn)
                        refreshStrip()
                        updateAutoShift()
                    }
                }
            }

            override fun onStickerSelected(
                sticker: EmoStickerSpec,
                activeForm: com.emokeys.app.robot.EmoForm,
            ) {
                onFeedback()
                when {
                    noteEditMode -> {
                        commitNoteEditRoman()
                        noteEditBuf.append(sticker.fallbackText)
                        updateNoteEditStrip()
                    }
                    secretMode -> {
                        commitSecretRoman()
                        secretBuf.append(sticker.fallbackText)
                        updateSecretStrip()
                    }
                    else -> {
                        commitComposing()
                        when (
                            EmoStickerDelivery.sendOrFallback(
                                this@BanglaIME,
                                currentInputConnection,
                                currentInputEditorInfo,
                                sticker,
                                activeForm,
                            )
                        ) {
                            is StickerSendResult.SentRichImage -> {
                                kv?.notifyEmoSend(false)
                            }
                            is StickerSendResult.SentCaptionFallback -> {
                                kv?.notifyEmoWord(sticker.fallbackText, !allowLearn)
                                refreshStrip()
                                updateAutoShift()
                            }
                            StickerSendResult.NoInputConnection -> Unit
                        }
                    }
                }
            }

            override fun onShareSticker(
                sticker: EmoStickerSpec,
                activeForm: com.emokeys.app.robot.EmoForm,
            ) {
                onFeedback()
                EmoStickerDelivery.shareStickerImage(this@BanglaIME, sticker, activeForm)
            }

            override fun onBackspace() {
                onFeedback()
                when {
                    noteEditMode -> onDelete()
                    secretMode -> onDelete()
                    else -> {
                        if (buf.isNotEmpty()) {
                            onDelete()
                            return
                        }
                        val ic = currentInputConnection ?: return
                        val before = ic.getTextBeforeCursor(16, 0)?.toString().orEmpty()
                        // বাংলা অক্ষরে এক চাপে এক code point (আগে কার/হসন্ত) — Ridmik/Android-এর মতো
                        val lastIsBangla = before.lastOrNull()?.let { it in '\u0980'..'\u09FF' } == true
                        if (before.isNotEmpty() && !lastIsBangla) {
                            val after = EmojiRepository.deleteLastGrapheme(before)
                            val dropCount = before.length - after.length
                            if (dropCount > 1) {
                                ic.deleteSurroundingText(dropCount, 0)
                                refreshStrip()
                                updateAutoShift()
                                return
                            }
                        }
                        onDelete()
                    }
                }
            }
        }

        root.addView(banner)
        root.addView(h)

        secretBannerView = banner
        host = h
        kv = v
        panelView = pv
        emojiPanelView = ev
        bannerCollectorJob?.cancel()
        bannerCollectorJob = serviceScope.launch {
            SecretBannerStateHolder.events.collectLatest {
                renderCombinedBanner()
            }
        }
        tiktokBannerCollectorJob?.cancel()
        tiktokBannerCollectorJob = serviceScope.launch {
            TikTokDownloadCoordinator.activeBanner.collectLatest {
                renderCombinedBanner()
            }
        }
        tiktokStatesCollectorJob?.cancel()
        tiktokStatesCollectorJob = serviceScope.launch {
            TikTokDownloadCoordinator.states.collectLatest { states ->
                panelView?.setTikTokStates(states)
            }
        }
        afkCollectorJob?.cancel()
        afkCollectorJob = serviceScope.launch {
            AfkAutoChatAgent.state.collectLatest { afk ->
                val isBn = AppLocale.isBangla(this@BanglaIME)
                kv?.setAfkStatus(
                    active = afk.enabled,
                    presetLabel = afk.statusPillLabel(isBn),
                    hasError = afk.lastError.isNotBlank()
                )
            }
        }
        coachCollectorJob?.cancel()
        coachCollectorJob = serviceScope.launch {
            EmoKeyboardCoachHub.activeMessage.collectLatest {
                kv?.invalidate()
            }
        }
        loadPrefs()
        refreshLayout()
        refreshStrip()
        return root
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        AppLocale.refresh(this)
        EmoKeyboardCoachHub.syncCoachSetting(this)
        if (!restarting) {
            ThemeAutoSwitcher.onKeyboardOpen(this)
        }
        loadPrefs()
        buf.setLength(0)
        translateRequestId++
        aiConvertRequestId++
        translating = false
        // অন্য field-এ গেলে secret mode ও note-edit ছেড়ে দিই, নইলে লেখা হারিয়ে যেত
        if (!restarting) {
            secretMode = false
            secretBuf.setLength(0)
            secretRoman.setLength(0)
            kv?.setSecretMode(false)
        }
        noteEditMode = false
        noteEditBuf.setLength(0)
        noteEditRoman.setLength(0)
        kv?.setNoteEditMode(false)
        host?.setMode(KeyboardHostLayout.HostMode.KEYBOARD)

        val type = info?.inputType ?: 0
        inputClass = type and InputType.TYPE_MASK_CLASS
        val variation = type and InputType.TYPE_MASK_VARIATION

        // numeric PIN field (TYPE_CLASS_NUMBER + VARIATION_PASSWORD)-ও password
        val isPassword = (inputClass == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            )) || (inputClass == InputType.TYPE_CLASS_NUMBER &&
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        // incognito / private mode: app "শেখা বন্ধ" চাইলে (IME_FLAG_NO_PERSONALIZED_LEARNING) মানি
        val noLearning = ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        val isNumericField = inputClass == InputType.TYPE_CLASS_NUMBER ||
            inputClass == InputType.TYPE_CLASS_PHONE ||
            inputClass == InputType.TYPE_CLASS_DATETIME

        val codeLike = isPassword || (inputClass == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_URI
            ))

        allowSuggest = !isPassword && !isNumericField
        allowLearn = !codeLike && !noLearning
        lastAllowSecretBanner = !isPassword && !isNumericField
        kv?.setEmoPrivacyMode(isPassword)
        host?.setLiveVideoPrivacyMode(isPassword)
        host?.resumeLiveVideo()
        backspaceStreakCount = 0
        val cachedFeed = WebFeedRepository.loadCached(this)
        EmoKeyboardCoachHub.onForegroundAppChanged(
            ctx = this,
            packageName = info?.packageName,
            isPasswordOrSensitive = isPassword,
        )
        if (!isPassword && cachedFeed != null) {
            WebFeedRepository.publishUnreadAnnouncementIfNeeded(this, cachedFeed)
        }
        if (!isPassword) {
            serviceScope.launch {
                val synced = WebFeedRepository.syncIfDue(this@BanglaIME, force = false)
                if (synced.items.isNotEmpty()) {
                    kv?.postInvalidate()
                }
            }
            serviceScope.launch {
                WebStickerRepository.syncIfDue(this@BanglaIME, force = false)
            }
            serviceScope.launch {
                LiveWallpaperRepository.syncIfDue(this@BanglaIME, force = false)
            }
            serviceScope.launch {
                PhotoWallpaperRepository.syncIfDue(this@BanglaIME, force = false)
            }
        }

        bangla = userBangla && !codeLike
        symbols = 0
        textSelectActive = false
        kv?.setTextSelectActive(false)
        refreshLayout()
        kv?.setPanelMode(
            if (isNumericField) KeyboardView.PanelMode.NUMBER_PAD else KeyboardView.PanelMode.KEYS
        )
        kv?.setAiReplyState(false)
        val afk = AfkAutoChatAgent.state.value
        val isBnUi = AppLocale.isBangla(this)
        kv?.setAfkStatus(
            active = afk.enabled,
            presetLabel = afk.statusPillLabel(isBnUi),
            hasError = afk.lastError.isNotBlank()
        )
        refreshStrip()
        updateAutoShift()

        if (!lastAllowSecretBanner) {
            renderedBannerSignature = ""
            SecretBannerStateHolder.dismiss()
            TikTokDownloadCoordinator.dismissBanner()
            secretBannerView?.hide()
        } else {
            if (SecretConfig.clipboardMonitorEnabled(this) && !SecretClipboardMonitorService.running.value) {
                SecretClipboardMonitorService.start(this)
            }
            renderCombinedBanner()
            checkClipboardForSecretAndMedia(force = false)
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        if (voice.listening) voice.stop()
        translateRequestId++
        aiConvertRequestId++
        translating = false
        renderedBannerSignature = ""
        secretBannerView?.hide()
        secretMode = false
        secretBuf.setLength(0)
        secretRoman.setLength(0)
        kv?.setSecretMode(false)
        noteEditMode = false
        noteEditBuf.setLength(0)
        noteEditRoman.setLength(0)
        kv?.setNoteEditMode(false)
        textSelectActive = false
        kv?.setTextSelectActive(false)
        kv?.setPanelMode(KeyboardView.PanelMode.KEYS)
        host?.pauseLiveVideo()
        host?.setMode(KeyboardHostLayout.HostMode.KEYBOARD)
        com.emokeys.app.robot.OverlayEnvironmentMonitor.updateImeBounds(false, 0, 0)
        commitComposing()
        super.onFinishInputView(finishingInput)
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int,
        newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int
    ) {
        super.onUpdateSelection(
            oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd
        )
        if (buf.isEmpty()) return

        if (isAvroActive()) {
            // Bangla phonetic mode-এ Android composing span সরে গেলে composing বাদ
            if (newSelStart != candidatesEnd || newSelEnd != candidatesEnd) {
                buf.setLength(0)
                currentInputConnection?.finishComposingText()
                refreshStrip()
            }
        } else {
            // English mode-এ user cursor অন্যত্র সরালে buffer সিঙ্ক রাখা হয়
            val before = currentInputConnection?.getTextBeforeCursor(buf.length, 0)?.toString()
            if (newSelStart != newSelEnd || (before != null && before != buf.toString())) {
                buf.setLength(0)
                refreshStrip()
            }
        }
    }

    // ---------------- prefs / layout ----------------

    private fun loadPrefs() {
        haptic = prefs.getBoolean("haptic", true)
        sound = prefs.getBoolean("sound", false)
        numRow = prefs.getBoolean("numrow", false)
        bnDigitsPref = prefs.getBoolean("bndigits", true)
        bnLayout = prefs.getString("bn_layout", "phonetic") ?: "phonetic"
        heightPct = prefs.getInt("height", 100)
        kv?.setToolDrawerStyle(AssistantPrefs.toolDrawerStyle(this))
        reloadAllThemeViews()
    }

    private fun reloadAllThemeViews() {
        secretBannerView?.reloadTheme()
        val h = host
        if (h != null) {
            h.reloadTheme()
        } else {
            kv?.reloadTheme()
            panelView?.reloadTheme()
            emojiPanelView?.reloadTheme()
        }
    }

    private fun isAvroActive() = bangla && bnLayout != "probhat"

    /** বাংলা ব্লকের অক্ষর/কার/হসন্ত (বাংলা অঙ্ক ০-৯ বাদে) — প্রভাত-এর শব্দ buffer-এর জন্য। */
    private fun isBnWordChar(c: Char): Boolean =
        c in '\u0980'..'\u09FF' && c !in '\u09E6'..'\u09EF'

    private fun spaceLabelFor(): String =
        KeyboardLanguageMode.from(bangla, bnLayout).spaceLabel()

    /** 🌐 দীর্ঘ চাপ: সরাসরি অভ্র ⇄ বাংলা (প্রভাত) */
    override fun onLayoutToggle() {
        commitComposing()
        commitNoteEditRoman()
        commitSecretRoman()
        val next = when (KeyboardLanguageMode.from(bangla, bnLayout)) {
            KeyboardLanguageMode.AVRO -> KeyboardLanguageMode.BANGLA
            KeyboardLanguageMode.BANGLA -> KeyboardLanguageMode.AVRO
            KeyboardLanguageMode.ENGLISH -> KeyboardLanguageMode.AVRO
        }
        applyLanguageMode(next, showFeedbackToast = true)
    }

    private fun refreshLayout() {
        val bnDigits = bangla && bnDigitsPref &&
            inputClass != InputType.TYPE_CLASS_NUMBER &&
            inputClass != InputType.TYPE_CLASS_PHONE
        val rows = when (symbols) {
            1 -> Layouts.symbols(bnDigits, bangla)
            2 -> Layouts.symbols2()
            else -> when {
                bangla && bnLayout == "probhat" -> Layouts.probhat(bnDigits)
                bangla -> Layouts.phonetic(numRow, bnDigits)
                else -> Layouts.english(numRow)
            }
        }
        kv?.setLayout(rows, spaceLabelFor(), heightPct / 100f)
        kv?.setEnterLabel(enterLabelFor(currentInputEditorInfo))
    }

    private fun enterLabelFor(info: EditorInfo?): String? {
        if (info == null) return null
        if ((info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) return null
        return when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_GO -> "Go"
            EditorInfo.IME_ACTION_SEARCH -> "SEARCH"
            EditorInfo.IME_ACTION_SEND -> "Send"
            EditorInfo.IME_ACTION_NEXT -> "Next"
            EditorInfo.IME_ACTION_DONE -> "Done"
            else -> null
        }
    }

    private fun updateAutoShift() {
        if (bangla || symbols != 0) return
        val ei = currentInputEditorInfo ?: return
        if (ei.inputType == InputType.TYPE_NULL) return
        val caps = currentInputConnection?.getCursorCapsMode(ei.inputType) ?: 0
        kv?.setAutoShift(caps != 0)
    }

    // ---------------- composing & strip sync ----------------

    private fun refreshStrip() {
        if (!allowSuggest) {
            kv?.setComposing("")
            kv?.setSuggestions(emptyList(), null)
            return
        }
        val activePrefix = buf.toString()
        if (activePrefix.isNotEmpty()) {
            kv?.setAiReplyState(false)
        }
        val composingDisplay = when {
            activePrefix.isEmpty() -> ""
            isAvroActive() -> Phonetic.convert(activePrefix)
            else -> activePrefix
        }
        kv?.setComposing(composingDisplay)
        val list = suggestions.suggestionsFor(activePrefix, bangla)
        val highlightedFix = if (activePrefix.isNotEmpty()) {
            val direct = TypoFixStore.lookupLocalFix(this, activePrefix, recordHit = false)
                ?: if (bangla && !Suggestions.isBanglaWord(activePrefix)) {
                    TypoFixStore.lookupLocalFix(this, Phonetic.convert(activePrefix), recordHit = false)
                } else null
            if (direct != null && list.firstOrNull() == direct) direct else null
        } else null
        kv?.setSuggestions(list, highlightedFix)
    }

    private fun updateComposing() {
        val ic = currentInputConnection ?: return
        if (buf.isEmpty()) {
            if (isAvroActive()) ic.finishComposingText()
            refreshStrip()
            return
        }
        if (isAvroActive()) {
            val bn = Phonetic.convert(buf.toString())
            ic.setComposingText(bn, 1)
        }
        refreshStrip()
    }

    private fun commitComposing() {
        if (buf.isEmpty()) return
        val raw = buf.toString()
        val avro = isAvroActive()
        val finalWord = if (avro) Phonetic.convert(raw) else raw
        if (allowLearn) {
            suggestions.learn(raw, finalWord, avro || bangla)
            EmoLearningStore.recordWordCommitted(
                ctx = this,
                rawWord = finalWord,
                isBangla = avro || bangla,
                viaSuggestion = false,
            )
        }
        kv?.notifyEmoWord(finalWord, !allowLearn)
        if (avro) {
            currentInputConnection?.finishComposingText()
        }
        buf.setLength(0)
        refreshStrip()
    }

    // ---------------- KeyboardView.Listener ----------------

    override fun onText(text: String) {
        backspaceStreakCount = 0
        if (noteEditMode) {
            val ch = text.singleOrNull()
            val phoneticBn = isAvroActive() && symbols == 0
            if (phoneticBn && ch != null &&
                (ch in 'a'..'z' || ch in 'A'..'Z' || ((ch == '^' || ch == '`' || ch == ':') && noteEditRoman.isNotEmpty()))
            ) {
                noteEditRoman.append(ch)
            } else {
                commitNoteEditRoman()
                noteEditBuf.append(text)
            }
            updateNoteEditStrip()
            return
        }
        val ic = currentInputConnection ?: return
        if (secretMode) {
            val ch = text.singleOrNull()
            val phoneticBn = isAvroActive() && symbols == 0
            if (phoneticBn && ch != null &&
                (ch in 'a'..'z' || ch in 'A'..'Z' || ((ch == '^' || ch == '`' || ch == ':') && secretRoman.isNotEmpty()))
            ) {
                secretRoman.append(ch)
            } else {
                commitSecretRoman()
                secretBuf.append(text)
            }
            updateSecretStrip()
            return
        }
        val ch = text.singleOrNull()
        val phoneticBn = isAvroActive() && symbols == 0
        val englishWord = !bangla && symbols == 0 && allowSuggest

        if (phoneticBn && ch != null &&
            (ch in 'a'..'z' || ch in 'A'..'Z' || ((ch == '^' || ch == '`' || ch == ':') && buf.isNotEmpty()))
        ) {
            buf.append(ch)
            updateComposing()
            if (ThemeAutoSwitcher.onKeyTyped(this)) reloadAllThemeViews()
            return
        }

        if (englishWord && ch != null &&
            (ch in 'a'..'z' || ch in 'A'..'Z' || (ch == '\'' && buf.isNotEmpty()))
        ) {
            buf.append(ch)
            ic.commitText(ch.toString(), 1)
            refreshStrip()
            if (ThemeAutoSwitcher.onKeyTyped(this)) reloadAllThemeViews()
            return
        }

        // প্রভাত (fixed Bangla): অক্ষর সরাসরি commit হয়, কিন্তু buf-এ জমিয়ে suggestion/learning চালু রাখি
        val probhatWord = bangla && !isAvroActive() && symbols == 0 && allowSuggest &&
            text.isNotEmpty() && text.all { isBnWordChar(it) }
        if (probhatWord) {
            buf.append(text)
            ic.commitText(text, 1)
            refreshStrip()
            if (ThemeAutoSwitcher.onKeyTyped(this)) reloadAllThemeViews()
            return
        }

        commitComposing()
        ic.commitText(text, 1)
        if (text.isNotBlank()) {
            if (allowLearn && EmoLearningStore.extractEmojis(text).isNotEmpty()) {
                EmoLearningStore.recordEmojiUsed(this, text)
            }
            kv?.notifyEmoWord(text, !allowLearn)
        }
        if (text in SENTENCE_TERMINATORS) {
            suggestions.resetSentenceContext()
        }
        refreshStrip()
        updateAutoShift()
        if (ThemeAutoSwitcher.onKeyTyped(this)) reloadAllThemeViews()
    }

    override fun onDelete() {
        if (noteEditMode) {
            when {
                noteEditRoman.isNotEmpty() -> noteEditRoman.deleteCharAt(noteEditRoman.length - 1)
                noteEditBuf.isNotEmpty() -> {
                    val trimmed = EmojiRepository.deleteLastGrapheme(noteEditBuf.toString())
                    noteEditBuf.setLength(0)
                    noteEditBuf.append(trimmed)
                }
            }
            updateNoteEditStrip()
            return
        }
        if (secretMode) {
            when {
                secretRoman.isNotEmpty() -> secretRoman.deleteCharAt(secretRoman.length - 1)
                secretBuf.isNotEmpty() -> {
                    val trimmed = EmojiRepository.deleteLastGrapheme(secretBuf.toString())
                    secretBuf.setLength(0)
                    secretBuf.append(trimmed)
                }
            }
            updateSecretStrip()
            return
        }
        if (allowLearn) {
            EmoLearningStore.recordBackspace(this)
        }
        val nowDel = SystemClock.uptimeMillis()
        backspaceStreakCount = if (nowDel - lastBackspaceStreakMs <= 1600L) backspaceStreakCount + 1 else 1
        lastBackspaceStreakMs = nowDel
        if (backspaceStreakCount >= 4 && allowSuggest) {
            backspaceStreakCount = 0
            if (AssistantPrefs.emoKeyboardCoachEnabled(this)) {
                EmoKeyboardCoachHub.onBackspaceBurst(this)
            }
        }
        if (buf.isNotEmpty()) {
            buf.setLength(buf.length - 1)
            if (isAvroActive()) {
                updateComposing()
                return
            } else {
                // English ও প্রভাত: commit হওয়া লেখা থেকে এক অক্ষর মুছে buffer সিঙ্ক রাখি
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
                refreshStrip()
                updateAutoShift()
                return
            }
        }

        // English মোডে আগের লেখা শব্দের শেষে ব্যাকস্পেস করলে prefix পুনরুদ্ধার
        if (!bangla && symbols == 0 && allowSuggest) {
            val before = currentInputConnection?.getTextBeforeCursor(32, 0)?.toString()
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            if (!before.isNullOrEmpty()) {
                val afterDel = before.dropLast(1)
                val trailing = extractTrailingEnglishWord(afterDel)
                buf.append(trailing)
            }
            refreshStrip()
            updateAutoShift()
            return
        }

        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        updateAutoShift()
    }

    override fun onSpace() {
        if (noteEditMode) {
            commitNoteEditRoman()
            noteEditBuf.append(" ")
            updateNoteEditStrip()
            return
        }
        if (secretMode) {
            commitSecretRoman()
            secretBuf.append(" ")
            updateSecretStrip()
            return
        }
        commitComposing()
        currentInputConnection?.commitText(" ", 1)
        refreshStrip()
        updateAutoShift()
        if (ThemeAutoSwitcher.onKeyTyped(this)) reloadAllThemeViews()
    }

    override fun onSpaceLongPress() {
        commitComposing()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showInputMethodPicker()
    }

    override fun onEnter() {
        if (noteEditMode) {
            onNoteEditSave()
            return
        }
        if (secretMode) {
            sendSecretMessage()
            return
        }
        commitComposing()
        suggestions.resetSentenceContext()
        refreshStrip()
        kv?.notifyEmoSend(!allowLearn)
        if (ThemeAutoSwitcher.onKeyTyped(this)) reloadAllThemeViews()
        val ic = currentInputConnection ?: return
        val ei = currentInputEditorInfo
        if (ei != null && (ei.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0) {
            val action = ei.imeOptions and EditorInfo.IME_MASK_ACTION
            if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                ic.performEditorAction(action)
                return
            }
        }
        sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        updateAutoShift()
    }

    override fun onSwitchLang() {
        commitComposing()
        commitNoteEditRoman()
        commitSecretRoman()
        val next = KeyboardLanguageMode.from(bangla, bnLayout).next()
        applyLanguageMode(next, showFeedbackToast = true)
    }

    private fun applyLanguageMode(mode: KeyboardLanguageMode, showFeedbackToast: Boolean) {
        userBangla = mode.isBangla
        bangla = mode.isBangla
        if (mode.isBangla) {
            bnLayout = mode.prefLayoutValue()
            prefs.edit()
                .putBoolean("bn", true)
                .putString("bn_layout", bnLayout)
                .apply()
        } else {
            prefs.edit()
                .putBoolean("bn", false)
                .apply()
        }
        symbols = 0
        refreshLayout()
        when {
            noteEditMode -> updateNoteEditStrip()
            secretMode -> updateSecretStrip()
            else -> refreshStrip()
        }
        updateAutoShift()
        if (showFeedbackToast) {
            Toast.makeText(this, mode.toastLabel(AppLocale.isBangla(this)), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSymbols(mode: Int) {
        commitComposing()
        commitNoteEditRoman()
        commitSecretRoman()
        symbols = mode
        textSelectActive = false
        kv?.setTextSelectActive(false)
        kv?.setPanelMode(KeyboardView.PanelMode.KEYS)
        refreshLayout()
        when {
            noteEditMode -> updateNoteEditStrip()
            secretMode -> updateSecretStrip()
            else -> refreshStrip()
        }
    }

    override fun onComposingTap() {
        if (noteEditMode) {
            commitNoteEditRoman()
            updateNoteEditStrip()
            return
        }
        if (secretMode) {
            commitSecretRoman()
            updateSecretStrip()
            return
        }
        commitComposing()
        updateAutoShift()
    }

    override fun onSuggestionTap(word: String) {
        val ic = currentInputConnection ?: return
        val activePrefix = buf.toString()
        val typedLen = activePrefix.length
        if (typedLen > 0) {
            val fixedDirect = TypoFixStore.lookupLocalFix(this, activePrefix, recordHit = false)
            val fixedPhonetic = if (bangla && !Suggestions.isBanglaWord(activePrefix)) {
                TypoFixStore.lookupLocalFix(this, Phonetic.convert(activePrefix), recordHit = false)
            } else null
            if (fixedDirect == word) {
                TypoFixStore.lookupLocalFix(this, activePrefix, recordHit = true)
            } else if (fixedPhonetic == word) {
                TypoFixStore.lookupLocalFix(this, Phonetic.convert(activePrefix), recordHit = true)
            }
            if (allowLearn) {
                suggestions.learn(activePrefix, word, bangla)
            }
            if (!isAvroActive()) {
                // English-এ আগে commit হওয়া partial prefix মুছে সম্পূর্ণ শব্দ বসানো হয়
                val before = ic.getTextBeforeCursor(typedLen, 0)?.toString()
                if (before != null && before == activePrefix) {
                    ic.deleteSurroundingText(typedLen, 0)
                }
            }
        } else if (allowLearn) {
            suggestions.learn("", word, bangla)
        }
        buf.setLength(0)
        ic.commitText("$word ", 1)
        if (allowLearn) {
            EmoLearningStore.recordWordCommitted(
                ctx = this,
                rawWord = word,
                isBangla = bangla,
                viaSuggestion = true,
            )
        }
        kv?.notifyEmoWord(word, !allowLearn)
        refreshStrip()
        updateAutoShift()
    }

    override fun onSuggestionLongPress(word: String) {
        val removed = suggestions.forget(word, bangla)
        if (removed) {
            Toast.makeText(
                this,
                AppLocale.pick(this, "Removed “$word” from suggestions", "“$word” suggestion তালিকা থেকে সরানো হয়েছে"),
                Toast.LENGTH_SHORT
            ).show()
            refreshStrip()
        } else {
            Toast.makeText(
                this,
                AppLocale.pick(this, "Default words cannot be removed", "ডিফল্ট শব্দ মুছে ফেলা যায় না"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onSnippet(text: String) {
        if (noteEditMode) {
            commitNoteEditRoman()
            noteEditBuf.append(text)
            updateNoteEditStrip()
            return
        }
        if (secretMode) {
            commitSecretRoman()
            secretBuf.append(text)
            updateSecretStrip()
            return
        }
        commitComposing()
        currentInputConnection?.commitText(text, 1)
        refreshStrip()
    }

    override fun onEmojiToggle() {
        commitComposing()
        if (host?.mode == KeyboardHostLayout.HostMode.EMOJI) {
            host?.setMode(KeyboardHostLayout.HostMode.KEYBOARD)
        } else {
            kv?.setPanelMode(KeyboardView.PanelMode.KEYS)
            host?.setMode(KeyboardHostLayout.HostMode.EMOJI)
            emojiPanelView?.openPanel()
        }
    }

    override fun onNotepad() {
        commitComposing()
        if (noteEditMode) {
            exitNoteEdit(returnToPanel = false)
        }
        if (host?.mode == KeyboardHostLayout.HostMode.CLIPBOARD) {
            host?.setMode(KeyboardHostLayout.HostMode.KEYBOARD)
        } else {
            kv?.setPanelMode(KeyboardView.PanelMode.KEYS)
            refreshPanelData()
            host?.setMode(KeyboardHostLayout.HostMode.CLIPBOARD)
        }
    }

    override fun onTextEditToggle() {
        commitComposing()
        host?.setMode(KeyboardHostLayout.HostMode.KEYBOARD)
        val next = if (kv?.getPanelMode() == KeyboardView.PanelMode.TEXT_EDIT) {
            textSelectActive = false
            kv?.setTextSelectActive(false)
            KeyboardView.PanelMode.KEYS
        } else {
            KeyboardView.PanelMode.TEXT_EDIT
        }
        kv?.setPanelMode(next)
        refreshStrip()
    }

    override fun onNumPadToggle() {
        commitComposing()
        host?.setMode(KeyboardHostLayout.HostMode.KEYBOARD)
        val next = if (kv?.getPanelMode() == KeyboardView.PanelMode.NUMBER_PAD) {
            KeyboardView.PanelMode.KEYS
        } else {
            textSelectActive = false
            kv?.setTextSelectActive(false)
            KeyboardView.PanelMode.NUMBER_PAD
        }
        kv?.setPanelMode(next)
        refreshStrip()
    }

    private fun sendEditCursorKey(keyCode: Int) {
        commitComposing()
        val ic = currentInputConnection ?: return
        val meta = if (textSelectActive) {
            KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
        } else 0
        val now = SystemClock.uptimeMillis()
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta))
    }

    override fun onEditLeft() = sendEditCursorKey(KeyEvent.KEYCODE_DPAD_LEFT)

    override fun onEditRight() = sendEditCursorKey(KeyEvent.KEYCODE_DPAD_RIGHT)

    override fun onEditUp() = sendEditCursorKey(KeyEvent.KEYCODE_DPAD_UP)

    override fun onEditDown() = sendEditCursorKey(KeyEvent.KEYCODE_DPAD_DOWN)

    override fun onEditHome() = sendEditCursorKey(KeyEvent.KEYCODE_MOVE_HOME)

    override fun onEditEnd() = sendEditCursorKey(KeyEvent.KEYCODE_MOVE_END)

    override fun onEditSelectToggle() {
        textSelectActive = !textSelectActive
        kv?.setTextSelectActive(textSelectActive)
    }

    override fun onEditSelectAll() {
        commitComposing()
        val ic = currentInputConnection ?: return
        val ok = ic.performContextMenuAction(android.R.id.selectAll)
        if (!ok) {
            val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
            if (extracted?.text != null) {
                ic.setSelection(0, extracted.text.length)
            }
        }
        textSelectActive = true
        kv?.setTextSelectActive(true)
    }

    override fun onEditCopy() {
        commitComposing()
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)?.toString()
        val ok = ic.performContextMenuAction(android.R.id.copy)
        if (selected.isNullOrEmpty() && !ok) {
            Toast.makeText(
                this,
                AppLocale.pick(this, "Nothing selected to copy", "কপি করার জন্য কিছু সিলেক্ট করা নেই"),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        if (!selected.isNullOrEmpty() && allowLearn) {
            clipboardMemory.add(selected)
        }
        textSelectActive = false
        kv?.setTextSelectActive(false)
        Toast.makeText(
            this,
            AppLocale.pick(this, "Copied", "কপি হয়েছে"),
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onEditPaste() {
        commitComposing()
        val ic = currentInputConnection ?: return
        val ok = ic.performContextMenuAction(android.R.id.paste)
        if (!ok) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clipText = cm?.primaryClip
                ?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)
                ?.coerceToText(this)
                ?.toString()
            if (!clipText.isNullOrEmpty()) {
                ic.commitText(clipText, 1)
            } else {
                Toast.makeText(
                    this,
                    AppLocale.pick(this, "Clipboard is empty", "ক্লিপবোর্ড খালি"),
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
        }
        textSelectActive = false
        kv?.setTextSelectActive(false)
        refreshStrip()
        updateAutoShift()
    }

    override fun onNumPadDigitModeToggle() {
        val next = !(kv?.isNumPadBnDigits() ?: false)
        kv?.setNumPadBnDigits(next)
    }

    override fun onNoteEditSave() {
        if (!noteEditMode) return
        commitNoteEditRoman()
        val finalText = noteEditBuf.toString().trim()
        if (finalText.isEmpty()) {
            Toast.makeText(
                this,
                AppLocale.pick(this, "Cannot save an empty note", "খালি নোট সেভ করা যাবে না"),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        when (noteEditTarget) {
            NoteEditTarget.NEW_NOTE -> {
                notes = Notes(this)
                notes.add(finalText)
            }
            NoteEditTarget.PINNED_NOTE -> {
                notes = Notes(this)
                if (!notes.updateByText(noteEditOriginalText, finalText)) {
                    notes.update(noteEditIndex, finalText)
                }
            }
            NoteEditTarget.RECENT_CLIP -> {
                if (!clipboardMemory.update(noteEditOriginalText, finalText)) {
                    notes = Notes(this)
                    notes.add(finalText)
                }
            }
        }
        exitNoteEdit(returnToPanel = true)
        Toast.makeText(
            this,
            AppLocale.pick(this, "✓ Note saved", "✓ নোট সেভ হয়েছে"),
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onNoteEditCancel() {
        if (!noteEditMode) return
        exitNoteEdit(returnToPanel = true)
    }

    private fun refreshPanelData() {
        notes = Notes(this)
        clipboardMemory.reload()
        panelView?.setData(notes.all(), clipboardMemory.clips())
    }

    private fun startNoteEdit(target: NoteEditTarget, index: Int, initialText: String) {
        commitComposing()
        noteEditMode = true
        noteEditTarget = target
        noteEditIndex = index
        noteEditOriginalText = initialText
        noteEditBuf.setLength(0)
        noteEditBuf.append(initialText)
        noteEditRoman.setLength(0)
        symbols = 0
        refreshLayout()
        kv?.setNoteEditMode(true)
        updateNoteEditStrip()
        host?.setMode(KeyboardHostLayout.HostMode.KEYBOARD)
    }

    private fun exitNoteEdit(returnToPanel: Boolean) {
        noteEditMode = false
        noteEditBuf.setLength(0)
        noteEditRoman.setLength(0)
        kv?.setNoteEditMode(false)
        if (returnToPanel) {
            refreshPanelData()
            host?.setMode(KeyboardHostLayout.HostMode.CLIPBOARD)
        } else {
            refreshStrip()
        }
    }

    private fun commitNoteEditRoman() {
        if (noteEditRoman.isEmpty()) return
        val raw = noteEditRoman.toString()
        noteEditBuf.append(if (isAvroActive()) Phonetic.convert(raw) else raw)
        noteEditRoman.setLength(0)
    }

    private fun noteEditDisplayText(): String {
        val tail = if (noteEditRoman.isEmpty()) ""
        else if (isAvroActive()) Phonetic.convert(noteEditRoman.toString()) else noteEditRoman.toString()
        return noteEditBuf.toString() + tail
    }

    private fun updateNoteEditStrip() {
        val text = noteEditDisplayText()
        kv?.setComposing(
            if (text.isEmpty()) AppLocale.pick(this, "✏️ Write a new note", "✏️ নতুন নোট লিখুন") else "✏️ $text"
        )
    }

    private fun commitSecretRoman() {
        if (secretRoman.isEmpty()) return
        val raw = secretRoman.toString()
        secretBuf.append(if (isAvroActive()) Phonetic.convert(raw) else raw)
        secretRoman.setLength(0)
    }

    private fun secretDisplayText(): String {
        val tail = if (secretRoman.isEmpty()) ""
        else if (isAvroActive()) Phonetic.convert(secretRoman.toString()) else secretRoman.toString()
        return secretBuf.toString() + tail
    }

    private fun updateSecretStrip() {
        val text = secretDisplayText()
        kv?.setComposing(if (text.isEmpty()) "" else "🔐 $text")
    }

    private fun secretTarget(): Pair<String, String>? {
        val contacts = SecretConfig.getContacts(this)
        if (contacts.isEmpty()) return null
        val active = SecretConfig.getActiveContact(this)
        val pass = active?.let { contacts[it] }
        return if (active != null && pass != null) active to pass
        else contacts.entries.first().let { it.key to it.value }
    }

    private fun startSecretClipboardListener() {
        if (secretClipManager != null) return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val l = ClipboardManager.OnPrimaryClipChangedListener {
            if (lastAllowSecretBanner) {
                checkClipboardForSecretAndMedia(force = false)
            }
        }
        secretClipManager = cm
        secretClipListener = l
        cm.addPrimaryClipChangedListener(l)
    }

    private fun stopSecretClipboardListener() {
        val cm = secretClipManager ?: return
        secretClipListener?.let { cm.removePrimaryClipChangedListener(it) }
        secretClipManager = null
        secretClipListener = null
    }

    private fun checkClipboardForSecretAndMedia(force: Boolean = false) {
        if (!lastAllowSecretBanner) return
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            val clip = cm.primaryClip ?: return
            if (clip.itemCount == 0) return
            val text = clip.getItemAt(0).coerceToText(this)?.toString()
            if (text.isNullOrBlank()) return
            val matchedTikTok = TikTokDownloadCoordinator.onClipboardTextDetected(
                context = this,
                rawText = text,
                force = force,
            )
            if (!matchedTikTok && (force || SecretConfig.clipboardMonitorEnabled(this))) {
                SecretClipboardMonitorService.inspectNow(this, text, force = force)
            }
        } catch (_: Exception) {
        }
    }

    private fun renderCombinedBanner() {
        val banner = secretBannerView ?: return
        if (!lastAllowSecretBanner) {
            renderedBannerSignature = ""
            banner.hide()
            return
        }
        val nowMs = System.currentTimeMillis()
        when (val event = SecretBannerStateHolder.activeEvent(nowMs)) {
            is SecretBannerStateHolder.BannerEvent.Decoded -> {
                val remaining = event.expiresAtMs - nowMs
                val sig = "secret_dec:${event.id}"
                if (remaining <= 0L) {
                    SecretBannerStateHolder.dismiss()
                    renderCombinedBanner()
                } else if (renderedBannerSignature != sig || banner.visibility != View.VISIBLE) {
                    renderedBannerSignature = sig
                    banner.showDecoded(
                        senderName = event.senderName,
                        plainText = event.plainText,
                        cipherText = event.cipherText,
                        durationMs = remaining,
                        isOpenMode = event.isOpenMode,
                    )
                }
                return
            }
            is SecretBannerStateHolder.BannerEvent.Unrecognized -> {
                val remaining = event.expiresAtMs - nowMs
                val sig = "secret_unk:${event.id}"
                if (remaining <= 0L) {
                    SecretBannerStateHolder.dismiss()
                    renderCombinedBanner()
                } else if (renderedBannerSignature != sig || banner.visibility != View.VISIBLE) {
                    renderedBannerSignature = sig
                    banner.showUnrecognized(
                        cipherText = event.cipherText,
                        durationMs = remaining,
                    )
                }
                return
            }
            is SecretBannerStateHolder.BannerEvent.Hidden -> Unit
        }

        val tikTok = TikTokDownloadCoordinator.activeBannerIfValid(nowMs)
        if (tikTok != null) {
            val sig = "tiktok:${tikTok.id}:${tikTok.kind}:${tikTok.shortTitle}:${tikTok.status}"
            if (renderedBannerSignature != sig || banner.visibility != View.VISIBLE) {
                renderedBannerSignature = sig
                val remaining = (tikTok.expiresAtMs - nowMs).coerceAtLeast(3_000L)
                banner.showTikTokLink(
                    SecretDecodeBannerView.BannerState.TikTokLink(
                        key = tikTok.key,
                        rawUrl = tikTok.rawUrl,
                        shortTitle = tikTok.shortTitle,
                        kind = tikTok.kind,
                        status = tikTok.status,
                        durationMs = remaining,
                    )
                )
            }
        } else if (banner.currentState() !is SecretDecodeBannerView.BannerState.SetupGuide) {
            renderedBannerSignature = ""
            banner.hide()
        }
    }

    private fun enterSecretModeFor(contactName: String) {
        commitComposing()
        if (noteEditMode) {
            exitNoteEdit(returnToPanel = false)
        }
        secretMode = true
        secretBuf.setLength(0)
        secretRoman.setLength(0)
        kv?.setSecretMode(true, contactName)
        kv?.setComposing("")
    }

    private fun showGuideBanner(guide: SetupGuidance.SetupGuide) {
        renderedBannerSignature = "guide:${guide.title}"
        host?.setMode(KeyboardHostLayout.HostMode.KEYBOARD)
        secretBannerView?.showGuide(guide)
    }

    override fun onSecretToggle() {
        commitComposing()

        if (!secretMode) {
            if (SecretConfig.isPinModeEnabled(this) && SecretConfig.getContacts(this).isEmpty()) {
                val guide = SetupGuidance.secretGuide(this)
                if (guide != null) {
                    secretMode = false
                    kv?.setSecretMode(false)
                    kv?.setComposing("")
                    if (AssistantPrefs.emoKeyboardCoachEnabled(this)) {
                        EmoKeyboardCoachHub.reportMissingSetting(EmoKeyboardCoachHub.MissingSettingKind.SECRET_SETUP)
                    }
                    showGuideBanner(guide)
                    return
                }
            }
            val label = when (val target = SecretConfig.resolveOutgoingTarget(this)) {
                is SecretConfig.OutgoingTarget.OpenNoPin -> SecretCipher.OPEN_SENDER_LABEL
                is SecretConfig.OutgoingTarget.PinContact -> target.name
            }
            enterSecretModeFor(label)
            checkClipboardForSecretAndMedia(force = false)
        } else {
            onSecretCancel()
        }
    }

    override fun onSecretContactCycle() {
        if (!secretMode) return
        val contacts = SecretConfig.getContacts(this)
        if (contacts.isEmpty()) {
            Toast.makeText(
                this,
                AppLocale.pick(
                    this,
                    "🔓 Open mode active (no PIN). Add optional PINs in Secret Vault.",
                    "🔓 পিন ছাড়া মোড চালু আছে — চাইলে Secret Vault-এ PIN যোগ করতে পারেন"
                ),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        when (val nextTarget = SecretConfig.cycleOutgoingTarget(this)) {
            is SecretConfig.OutgoingTarget.OpenNoPin -> {
                kv?.setSecretMode(true, SecretCipher.OPEN_SENDER_LABEL)
                Toast.makeText(
                    this,
                    AppLocale.pick(this, "🔓 Open Mode (no PIN)", "🔓 পিন ছাড়া (সব EMO Keys-এ খুলবে)"),
                    Toast.LENGTH_SHORT
                ).show()
            }
            is SecretConfig.OutgoingTarget.PinContact -> {
                kv?.setSecretMode(true, nextTarget.name)
                Toast.makeText(
                    this,
                    AppLocale.pick(this, "🔐 PIN Contact: ${nextTarget.name}", "🔐 এখন PIN: ${nextTarget.name}"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onSecretCancel() {
        secretMode = false
        secretBuf.setLength(0)
        secretRoman.setLength(0)
        kv?.setSecretMode(false)
        kv?.setComposing("")
        refreshStrip()
    }

    private fun sendSecretMessage() {
        commitSecretRoman()
        val text = secretBuf.toString().trim()
        secretMode = false
        secretBuf.setLength(0)
        secretRoman.setLength(0)
        kv?.setSecretMode(false)
        kv?.setComposing("")
        refreshStrip()
        if (text.isBlank()) return

        val (name, passphrase, isOpenMode) = when (val target = SecretConfig.resolveOutgoingTarget(this)) {
            is SecretConfig.OutgoingTarget.OpenNoPin ->
                Triple(SecretCipher.OPEN_SENDER_LABEL, SecretCipher.OPEN_MODE_PASSPHRASE, true)
            is SecretConfig.OutgoingTarget.PinContact ->
                Triple(target.name, target.passphrase, false)
        }
        val style = SecretConfig.getStyle(this)
        val glyph = try {
            GlyphAlphabet.encode(SecretCipher.encrypt(text, passphrase), style)
        } catch (e: Exception) {
            Toast.makeText(
                this,
                AppLocale.pick(this, "Could not encrypt", "Encrypt করা যায়নি"),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        secretDetector.ignoreOutgoingCipher(glyph)
        SecretConfig.saveSecretCacheEntry(
            ctx = this,
            contactName = name,
            plainText = text,
            glyphText = glyph,
            style = style,
            isOutgoing = true,
        )
        // commitText ব্যর্থ হলে (field নেই) লেখা হারাতে না দিয়ে clipboard-এ রাখি
        val ok = currentInputConnection?.commitText(glyph, 1) ?: false
        if (!ok) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("secret", glyph))
            Toast.makeText(
                this,
                AppLocale.pick(
                    this,
                    "No text field found — secret copied, paste it",
                    "লেখার জায়গা পাইনি — secret লেখা Copy হয়েছে, Paste করুন"
                ),
                Toast.LENGTH_LONG
            ).show()
        } else {
            Toast.makeText(
                this,
                if (isOpenMode) {
                    AppLocale.pick(
                        this,
                        "🔓 Secret sent (Open EMO — no PIN)",
                        "🔓 পিন ছাড়া secret লেখা হয়েছে (যেকোনো EMO Keys-এ ডিকোড হবে)"
                    )
                } else {
                    AppLocale.pick(this, "🔒 Encrypted for $name", "🔒 $name-এর জন্য encrypt হয়ে বসেছে")
                },
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onAssistant() {
        val guide = SetupGuidance.assistantGuide(this)
        if (guide != null) {
            val missing = if (!AssistantSetup.isAccessibilityOn(this)) {
                EmoKeyboardCoachHub.MissingSettingKind.ACCESSIBILITY
            } else {
                EmoKeyboardCoachHub.MissingSettingKind.MICROPHONE
            }
            if (AssistantPrefs.emoKeyboardCoachEnabled(this)) {
                EmoKeyboardCoachHub.reportMissingSetting(missing)
            }
            showGuideBanner(guide)
            return
        }
        if (voice.listening) {
            voice.stop()
        }
        AssistantListenerService.setPaused(false)
        AssistantListenerService.triggerPtt(this)
        kv?.triggerEmoListeningVisual(true) ?: EmoBrainHub.onListeningStarted(isPtt = true)
        Toast.makeText(
            this,
            AppLocale.pick(this, "🤖 EMO is listening — speak", "🤖 EMO শুনছে — বলুন"),
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onAiReplyClick() {
        if (!allowSuggest) return
        val summary = GeminiConfig.poolSummary(this)
        if (!GeminiConfig.hasKey(this) && summary.totalUserKeys == 0) {
            if (AssistantPrefs.emoKeyboardCoachEnabled(this)) {
                EmoKeyboardCoachHub.reportMissingSetting(EmoKeyboardCoachHub.MissingSettingKind.API_KEY)
            }
            Toast.makeText(
                this,
                AppLocale.pick(
                    this,
                    "Add a Gemini or BluesMinds API key in Control Center to use ✨AI",
                    "✨AI চালাতে Control Center-এ Gemini বা BluesMinds API key যোগ করুন"
                ),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        commitComposing()

        val ic = currentInputConnection
        val selectedText = ic?.getSelectedText(0)?.toString().orEmpty()
        val extractedText = if (selectedText.isEmpty()) {
            ic?.getExtractedText(ExtractedTextRequest(), 0)?.text?.toString()
        } else {
            null
        }
        val beforeText = if (selectedText.isEmpty() && extractedText.isNullOrEmpty()) {
            ic?.getTextBeforeCursor(2000, 0)?.toString().orEmpty()
        } else {
            ""
        }
        val afterText = if (selectedText.isEmpty() && extractedText.isNullOrEmpty()) {
            ic?.getTextAfterCursor(500, 0)?.toString().orEmpty()
        } else {
            ""
        }
        val targetText = when {
            selectedText.isNotBlank() -> selectedText
            !extractedText.isNullOrBlank() -> extractedText
            else -> beforeText + afterText
        }.trim()

        if (targetText.isNotEmpty()) {
            val reqId = ++aiConvertRequestId
            val isSelection = selectedText.isNotBlank()
            kv?.setAiReplyState(
                active = true,
                loading = true,
                statusText = AppLocale.pick(
                    this,
                    "✨ Fixing & converting…",
                    "✨ বানান ঠিক ও রূপান্তর হচ্ছে…"
                )
            )
            if (AssistantPrefs.emoKeyboardCoachEnabled(this)) {
                EmoKeyboardCoachHub.reportAiThinking(
                    sourceTag = "smart_reply",
                    boardTitle = "CONVERT ✨",
                    subtitleBanglish = "Banan thik kore Bangla/Banglish korchi...",
                    subtitleBangla = "বানান ঠিক করে বাংলা/বাংলিশ রূপান্তর হচ্ছে..."
                )
            }
            GeminiCommandInterpreter.convertBanglishBanglaSmart(this, targetText) { res ->
                EmoKeyboardCoachHub.clearThinking("smart_reply")
                if (reqId != aiConvertRequestId) return@convertBanglishBanglaSmart
                kv?.setAiReplyState(false)
                if (res.ok && res.convertedText.isNotBlank()) {
                    val c = currentInputConnection
                    if (c != null) {
                        c.beginBatchEdit()
                        if (isSelection) {
                            c.commitText(res.convertedText, 1)
                        } else if (extractedText != null) {
                            c.setSelection(0, extractedText.length)
                            c.commitText(res.convertedText, 1)
                        } else {
                            c.deleteSurroundingText(beforeText.length, afterText.length)
                            c.commitText(res.convertedText, 1)
                        }
                        c.endBatchEdit()
                    }
                    buf.setLength(0)
                    kv?.setComposing("")
                    refreshStrip()
                    updateAutoShift()
                    Toast.makeText(
                        this,
                        if (res.direction == GeminiCommandInterpreter.SmartConvertDirection.BANGLISH_TO_BANGLA) {
                            AppLocale.pick(this, "✨ Fixed & converted to Bangla", "✨ বানান ঠিক করে বাংলা করা হয়েছে")
                        } else {
                            AppLocale.pick(this, "✨ Fixed & converted to Banglish", "✨ বানান ঠিক করে বাংলিশ করা হয়েছে")
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    if (AssistantPrefs.emoKeyboardCoachEnabled(this) && EmoKeyboardCoachHub.currentMessage() == null) {
                        EmoKeyboardCoachHub.reportAiError(res.errorEn, res.errorBn)
                    }
                    val errMsg = if (AppLocale.isBangla(this)) {
                        res.errorBn ?: "লেখা রূপান্তর করা যায়নি"
                    } else {
                        res.errorEn ?: "Could not convert text"
                    }
                    Toast.makeText(this, errMsg, Toast.LENGTH_SHORT).show()
                }
            }
            return
        }

        val chatSnap = AssistantAccessibilityService.instance?.readActiveChatContext()
        val incoming = chatSnap?.messages
            ?.filter { it.isIncoming }
            ?.takeLast(4)
            ?.map { it.text }
            .orEmpty()
        val draftBeforeCursor = currentInputConnection
            ?.getTextBeforeCursor(260, 0)
            ?.toString()
            ?.trim()
            .orEmpty()

        kv?.setAiReplyState(active = true, loading = true)
        if (AssistantPrefs.emoKeyboardCoachEnabled(this)) {
            EmoKeyboardCoachHub.reportAiThinking(
                sourceTag = "smart_reply",
                boardTitle = "VABTECHE",
                subtitleBanglish = "Chat reply vabteche... Flash-Lite mode e ready korchi ✨",
                subtitleBangla = "চ্যাট রিপ্লাই ভাবছে... Flash-Lite মোডে তৈরি হচ্ছে ✨",
            )
        }
        GeminiCommandInterpreter.suggestChatReplies(
            ctx = this,
            incomingMessages = incoming,
            partnerName = chatSnap?.partnerName,
            draftText = draftBeforeCursor,
            isBanglaKeyboard = bangla
        ) { res ->
            EmoKeyboardCoachHub.clearThinking("smart_reply")
            if (res.ok && res.replies.isNotEmpty()) {
                kv?.setAiReplyState(active = true, loading = false, replies = res.replies)
            } else {
                kv?.setAiReplyState(active = false)
                if (AssistantPrefs.emoKeyboardCoachEnabled(this) && EmoKeyboardCoachHub.currentMessage() == null) {
                    EmoKeyboardCoachHub.reportAiError(res.errorEn, res.errorBn)
                }
                val errMsg = if (AppLocale.isBangla(this)) {
                    res.errorBn ?: "রিপ্লাই সাজেশন পাওয়া যায়নি"
                } else {
                    res.errorEn ?: "Could not load AI replies"
                }
                Toast.makeText(this, errMsg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onAiReplySelect(reply: String) {
        kv?.setAiReplyState(false)
        val clean = reply.trim()
        if (clean.isEmpty()) return
        commitComposing()
        currentInputConnection?.commitText("$clean ", 1)
        kv?.notifyEmoWord(clean, !allowLearn)
        refreshStrip()
        updateAutoShift()
    }

    override fun onAiReplyDismiss() {
        aiConvertRequestId++
        kv?.setAiReplyState(false)
    }

    override fun onAfkToggle() {
        val currentState = AfkAutoChatAgent.state.value
        val isBnUi = AppLocale.isBangla(this)
        if (currentState.enabled && currentState.lastError.isNotBlank()) {
            if (currentState.lastErrorStep == "Accessibility") {
                val i = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val opened = runCatching { startActivity(i) }.isSuccess
                if (!opened) {
                    SetupGuidance.openAction(this, SetupGuidance.GuideAction.OPEN_ASSISTANT_SETUP, fromService = true)
                }
                Toast.makeText(
                    this,
                    AppLocale.pick(
                        this,
                        "Enable EMO Accessibility Service for Auto-Reply",
                        "অটো-রিপ্লাই চালাতে EMO Accessibility চালু করুন"
                    ),
                    Toast.LENGTH_LONG
                ).show()
            } else {
                AfkAutoChatAgent.retryNow(this)
                val refreshed = AfkAutoChatAgent.state.value
                kv?.setAfkStatus(
                    active = refreshed.enabled,
                    presetLabel = refreshed.statusPillLabel(isBnUi),
                    hasError = refreshed.lastError.isNotBlank()
                )
                Toast.makeText(
                    this,
                    AppLocale.pick(this, "🔄 Retrying Auto-Reply…", "🔄 অটো-রিপ্লাই আবার চেষ্টা হচ্ছে…"),
                    Toast.LENGTH_SHORT
                ).show()
            }
            refreshStrip()
            return
        }

        val turningOn = !AfkAutoChatAgent.isEnabled()
        val ok = AfkAutoChatAgent.toggle(this)
        val afk = AfkAutoChatAgent.state.value
        kv?.setAfkStatus(
            active = afk.enabled,
            presetLabel = afk.statusPillLabel(isBnUi),
            hasError = afk.lastError.isNotBlank()
        )
        if (turningOn && ok) {
            val summary = GeminiConfig.poolSummary(this)
            when {
                !AssistantSetup.isAccessibilityOn(this) -> {
                    if (AssistantPrefs.emoKeyboardCoachEnabled(this)) {
                        EmoKeyboardCoachHub.reportMissingSetting(EmoKeyboardCoachHub.MissingSettingKind.ACCESSIBILITY)
                    }
                    Toast.makeText(
                        this,
                        AppLocale.pick(
                            this,
                            "Auto-Reply ON — enable EMO Accessibility Service to read chats",
                            "অটো-রিপ্লাই চালু — চ্যাট পড়তে EMO Accessibility চালু করুন"
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                }
                !GeminiConfig.hasKey(this) && summary.totalUserKeys == 0 -> {
                    if (AssistantPrefs.emoKeyboardCoachEnabled(this)) {
                        EmoKeyboardCoachHub.reportMissingSetting(EmoKeyboardCoachHub.MissingSettingKind.API_KEY)
                    }
                }
                else -> {
                    EmoKeyboardCoachHub.clearThinking("afk")
                    Toast.makeText(
                        this,
                        AppLocale.pick(
                            this,
                            "🤖 Auto-Reply ON (${afk.reasonDisplay(false)}) · Long-press to switch status",
                            "🤖 অটো-রিপ্লাই চালু (${afk.reasonDisplay(true)}) · লং-প্রেসে মোড বদলান"
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
        refreshStrip()
    }

    override fun onAfkLongPress() {
        AfkAutoChatAgent.cyclePreset(this)
        val afk = AfkAutoChatAgent.state.value
        val isBnUi = AppLocale.isBangla(this)
        kv?.setAfkStatus(
            active = afk.enabled,
            presetLabel = afk.statusPillLabel(isBnUi),
            hasError = afk.lastError.isNotBlank()
        )
        Toast.makeText(
            this,
            AppLocale.pick(
                this,
                "🤖 Auto-Reply reason: ${afk.reasonDisplay(false)}",
                "🤖 অটো-রিপ্লাই মোড: ${afk.reasonDisplay(true)}"
            ),
            Toast.LENGTH_SHORT
        ).show()
        refreshStrip()
    }

    override fun onKeyInteractionForAfk() {
        if (AfkAutoChatAgent.isEnabled()) {
            AfkAutoChatAgent.onUserTouchOrTyping(this)
        }
    }

    override fun onCoachFixAction(action: EmoKeyboardCoachHub.FixAction) {
        when (action) {
            EmoKeyboardCoachHub.FixAction.OPEN_API_VAULT -> {
                val i = Intent(this, AssistantActivity::class.java)
                    .putExtra(AssistantActivity.EXTRA_OPEN_API_VAULT, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { startActivity(i) }
            }
            EmoKeyboardCoachHub.FixAction.OPEN_ASSISTANT_SETUP -> {
                SetupGuidance.openAction(this, SetupGuidance.GuideAction.OPEN_ASSISTANT_SETUP, fromService = true)
            }
            EmoKeyboardCoachHub.FixAction.OPEN_ACCESSIBILITY -> {
                val i = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val opened = runCatching { startActivity(i) }.isSuccess
                if (!opened) {
                    SetupGuidance.openAction(this, SetupGuidance.GuideAction.OPEN_ASSISTANT_SETUP, fromService = true)
                }
            }
            EmoKeyboardCoachHub.FixAction.OPEN_OVERLAY -> {
                val i = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val opened = runCatching { startActivity(i) }.isSuccess
                if (!opened) {
                    SetupGuidance.openAction(this, SetupGuidance.GuideAction.OPEN_ASSISTANT_SETUP, fromService = true)
                }
            }
            EmoKeyboardCoachHub.FixAction.REQUEST_MIC -> {
                SetupGuidance.openAction(this, SetupGuidance.GuideAction.REQUEST_VOICE_PERMISSION, fromService = true)
            }
            EmoKeyboardCoachHub.FixAction.OPEN_WIFI -> {
                SetupGuidance.openAction(this, SetupGuidance.GuideAction.OPEN_WIFI_SETTINGS, fromService = true)
            }
            EmoKeyboardCoachHub.FixAction.OPEN_SECRET_SETTINGS -> {
                SetupGuidance.openAction(this, SetupGuidance.GuideAction.OPEN_SECRET_SETTINGS, fromService = true)
            }
            EmoKeyboardCoachHub.FixAction.TOGGLE_AFK -> onAfkToggle()
            EmoKeyboardCoachHub.FixAction.TRIGGER_AI_REPLY -> onAiReplyClick()
            EmoKeyboardCoachHub.FixAction.START_VOICE -> onAssistant()
            EmoKeyboardCoachHub.FixAction.OPEN_THEMES_COACH -> {
                val i = Intent(this, com.example.MainActivity::class.java)
                    .putExtra(com.example.MainActivity.EXTRA_OPEN_TAB, com.example.MainActivity.TAB_THEMES)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { startActivity(i) }
            }
            EmoKeyboardCoachHub.FixAction.OPEN_UPDATES_HUB -> {
                WebFeedRepository.markAllSeen(this)
                val i = Intent(this, com.example.MainActivity::class.java)
                    .putExtra(com.example.MainActivity.EXTRA_OPEN_TAB, com.example.MainActivity.TAB_HOME)
                    .putExtra(com.example.MainActivity.EXTRA_OPEN_UPDATES, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { startActivity(i) }
            }
            EmoKeyboardCoachHub.FixAction.OPEN_TIKTOK_MEDIA -> {
                TikTokDownloadCoordinator.openSavedMedia(this)
            }
            EmoKeyboardCoachHub.FixAction.NONE -> Unit
        }
    }

    override fun onCoachDismiss() {
        EmoKeyboardCoachHub.dismissCurrent()
        kv?.invalidate()
    }

    override fun onToolDrawerStyleChanged(style: ToolDrawerStyle) {
        Toast.makeText(
            this,
            "✨ ${style.label(AppLocale.isBangla(this))}",
            Toast.LENGTH_SHORT,
        ).show()
    }

    override fun onAiThemeStudio() {
        kv?.setToolDrawerExpanded(false, animate = false)
        val intent = Intent(this, com.example.MainActivity::class.java).apply {
            putExtra(com.example.MainActivity.EXTRA_OPEN_TAB, com.example.MainActivity.TAB_THEMES)
            putExtra(com.example.MainActivity.EXTRA_OPEN_AI_THEME_STUDIO, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(intent)
    }

    override fun onVoice() {
        if (!voice.isAvailable()) {
            showGuideBanner(SetupGuidance.voiceUnavailableGuide())
            return
        }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            val asked = prefs.getBoolean("voice_perm_asked", false)
            val blocked = prefs.getBoolean("voice_perm_blocked", false)
            if (!asked && !blocked) {
                prefs.edit().putBoolean("voice_perm_asked", true).apply()
                SetupGuidance.openAction(this, SetupGuidance.GuideAction.REQUEST_VOICE_PERMISSION, fromService = true)
            } else {
                showGuideBanner(SetupGuidance.voicePermissionGuide(blocked))
            }
            return
        }
        if (voice.listening) {
            voice.stop()
            return
        }
        if (secretMode) {
            showGuideBanner(SetupGuidance.voiceSecretConflictGuide())
            return
        }
        commitComposing()
        AssistantListenerService.setPaused(true)
        kv?.setSuggestions(emptyList())
        kv?.setComposing(AppLocale.pick(this, "🎤 Starting mic…", "🎤 মাইক চালু হচ্ছে…"))
        voice.start(bangla)
    }

    override fun onVoiceReady() {
        kv?.setComposing(AppLocale.pick(this, "🎤 Speak… (tap 🎤 again to stop)", "🎤 বলুন…  (আবার 🎤 চাপলে বন্ধ)"))
    }

    override fun onVoicePartial(text: String) {
        kv?.setSuggestions(emptyList())
        kv?.setComposing("🎤 $text")
    }

    override fun onVoiceResult(text: String) {
        currentInputConnection?.commitText("$text ", 1)
        kv?.setComposing(AppLocale.pick(this, "🎤 Speak…", "🎤 বলুন…"))
    }

    override fun onVoiceError(message: String) {
        SetupGuidance.voiceRuntimeErrorGuide(message)?.let {
            showGuideBanner(it)
            return
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun onVoiceEnd() {
        AssistantListenerService.setPaused(false)
        kv?.setComposing("")
        refreshStrip()
    }

    private var translating = false
    private var translateRequestId = 0L

    /**
     * অনুবাদ: ১) চলতি লেখা (buf) ২) সিলেক্ট করা অংশ ৩) কিছু না থাকলে কার্সরের আগের লাইন।
     * direction লেখা দেখে নিজে ঠিক হয় (বাংলা থাকলে → English, নইলে → বাংলা)।
     * ব্যর্থ হলে এখন কারণসহ Toast আসে (আগে চুপচাপ কিছুই হত না)।
     */
    override fun onTranslate() {
        if (translating) return
        val ic = currentInputConnection ?: return

        val fromBuf = buf.isNotEmpty()
        val bufSnapshot = buf.toString()
        var source: String? = null
        var selected = false
        var line = ""
        if (fromBuf) {
            source = if (isAvroActive()) Phonetic.convert(bufSnapshot) else bufSnapshot
        } else {
            source = ic.getSelectedText(0)?.toString()
            selected = !source.isNullOrBlank()
            if (!selected) {
                line = (ic.getTextBeforeCursor(400, 0)?.toString() ?: "").substringAfterLast('\n')
                source = line.trim()
            }
        }
        if (source.isNullOrBlank()) {
            showGuideBanner(SetupGuidance.translateEmptyGuide())
            return
        }
        val (from, to) = Translator.autoDirection(source)
        val original = source
        val reqId = ++translateRequestId
        translating = true
        Toast.makeText(
            this,
            AppLocale.pick(this, "🌐 Translating…", "🌐 অনুবাদ হচ্ছে…"),
            Toast.LENGTH_SHORT
        ).show()
        Translator.translateEx(original, from, to) { outcome ->
            if (reqId != translateRequestId) return@translateEx
            translating = false
            val c = currentInputConnection ?: return@translateEx
            when (outcome) {
                is Translator.Outcome.Fail ->
                    showGuideBanner(SetupGuidance.translateFailGuide(outcome))
                is Translator.Outcome.Ok -> {
                    val result = outcome.text
                    when {
                        fromBuf -> {
                            if (buf.toString() != bufSnapshot) return@translateEx
                            if (!bangla) {
                                val before = c.getTextBeforeCursor(bufSnapshot.length, 0)?.toString()
                                if (before != null && before == bufSnapshot) c.deleteSurroundingText(bufSnapshot.length, 0)
                            }
                            buf.setLength(0)
                            c.finishComposingText()
                            c.commitText(result, 1)
                        }
                        selected -> c.commitText(result, 1) // সিলেকশন থাকলে প্রতিস্থাপন হয়
                        else -> {
                            val before = c.getTextBeforeCursor(line.length, 0)?.toString()
                            if (before == line) c.deleteSurroundingText(line.length, 0)
                            c.commitText(result + line.takeLastWhile { it.isWhitespace() }, 1)
                        }
                    }
                    refreshStrip()
                }
            }
        }
    }

    override fun onFeedback() {
        if (haptic) {
            kv?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
        if (sound) {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD)
        }
    }

    private fun extractTrailingEnglishWord(text: String): String {
        var i = text.length - 1
        while (i >= 0 && (text[i] in 'a'..'z' || text[i] in 'A'..'Z' || text[i] == '\'')) {
            i--
        }
        return text.substring(i + 1)
    }

    companion object {
        private val SENTENCE_TERMINATORS = setOf(".", "।", "!", "?")
    }
}
