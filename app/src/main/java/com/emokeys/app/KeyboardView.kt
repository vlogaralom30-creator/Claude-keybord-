package com.emokeys.app

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.util.SparseArray
import android.view.MotionEvent
import android.view.View
import com.emokeys.app.robot.EmoBrainHub
import com.emokeys.app.robot.EmoForm
import com.emokeys.app.robot.EmoFrameAnimator
import com.emokeys.app.robot.EmoVisualMode
import com.emokeys.app.robot.FaceId
import com.emokeys.app.robot.HdEyeStyle
import com.emokeys.app.robot.OverlayEnvironmentMonitor
import com.emokeys.app.robot.RobotBodyMove
import com.emokeys.app.robot.RobotBodySkin
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Canvas-এ সরাসরি আঁকা keyboard: কোনো child view নেই, তাই দ্রুত ও smooth।
 * Multi-touch আছে (দ্রুত টাইপ করলে আগের key ছাড়ার আগেই পরের key চাপা যায়)।
 *
 * উপরের strip-এ দুই মোডে কাজ করে:
 *  ১) টাইপিং মোড: বামে live composing badge + ডানে সর্বোচ্চ ৩টি গোলাকার suggestion pill
 *  ২) Idle মোড: বামে ৪টি vector quick-action shortcut + ডানে next-word / starter pill
 */
class KeyboardView(context: Context) : View(context) {

    enum class QuickAction {
        EMOJI,
        NOTEPAD,
        TEXT_EDIT,
        NUMPAD,
        TRANSLATE,
        VOICE,
        ASSISTANT,
        SECRET,
        AI_THEME,
        AUTO_REPLY,
    }

    enum class PanelMode {
        KEYS,
        TEXT_EDIT,
        NUMBER_PAD,
    }

    interface Listener {
        fun onText(text: String)
        fun onDelete()
        fun onEnter()
        fun onSpace()
        fun onSpaceLongPress()
        fun onSwitchLang()
        fun onLayoutToggle() {}       // 🌐 দীর্ঘ চাপ: প্রভাত ⇄ ফোনেটিক
        fun onSymbols(mode: Int)      // 0 = অক্ষর, 1 = ?123, 2 = =\<
        fun onComposingTap()
        fun onFeedback()
        fun onSuggestionTap(word: String)
        fun onSuggestionLongPress(word: String) {}
        fun onSnippet(text: String)
        fun onNotepad()
        fun onTranslate()
        fun onVoice()
        fun onAssistant()
        fun onEmojiToggle() {}
        fun onTextEditToggle() {}
        fun onNumPadToggle() {}
        fun onEditLeft() {}
        fun onEditRight() {}
        fun onEditUp() {}
        fun onEditDown() {}
        fun onEditSelectToggle() {}
        fun onEditSelectAll() {}
        fun onEditCopy() {}
        fun onEditPaste() {}
        fun onEditHome() {}
        fun onEditEnd() {}
        fun onNumPadDigitModeToggle() {}
        fun onSecretToggle() {}
        fun onSecretContactCycle() {}
        fun onSecretCancel() {}
        fun onNoteEditSave() {}
        fun onNoteEditCancel() {}
        fun onAiReplyClick() {}
        fun onAiReplySelect(reply: String) {}
        fun onAiReplyDismiss() {}
        fun onAfkToggle() {}
        fun onAfkLongPress() {}
        fun onKeyInteractionForAfk() {}
        fun onCoachFixAction(action: EmoKeyboardCoachHub.FixAction) {}
        fun onCoachDismiss() {}
        fun onToolDrawerStyleChanged(style: ToolDrawerStyle) {}
        fun onAiThemeStudio() {}
    }

    var listener: Listener? = null

    // ---- state ----
    private class Box(val key: Key, val rect: RectF)

    private sealed class StripHit {
        object ExpandToggle : StripHit()
        object Composing : StripHit()
        object NoteCancel : StripHit()
        object NoteSave : StripHit()
        object SecretContact : StripHit()
        object SecretCancel : StripHit()
        object EmoRecall : StripHit()
        object AiReplyBtn : StripHit()
        object AiReplyCancel : StripHit()
        object AfkToggle : StripHit()
        object CoachFix : StripHit()
        object CoachDismiss : StripHit()
        data class AiChoice(val index: Int) : StripHit()
        data class Word(val index: Int) : StripHit()
        data class Action(val action: QuickAction) : StripHit()
    }

    private class Ptr(
        var box: Box?,
        val inStrip: Boolean,
        var stripHit: StripHit? = null,
        val inDrawer: Boolean = false,
        var drawerHit: KeyboardToolDrawerRenderer.Hit? = null,
    ) {
        var consumed = false
        var runnable: Runnable? = null
        // long-press popup (Ridmik-এর মতো [ঐ][ঞ]) — আঙুল সরিয়ে বাছা, ছাড়লে commit
        var options: List<String>? = null
        var optRects: List<RectF>? = null
        var sel = 0
    }

    private var rows: List<List<Key>> = emptyList()
    private var boxRows: List<List<Box>> = emptyList()
    private var panelMode: PanelMode = PanelMode.KEYS
    private var textSelectActive = false
    private var numPadBnDigits = false
    private var composing = ""
    private var suggestions: List<String> = emptyList()
    private var highlightedTypoFixWord: String? = null
    private var aiReplyMode = false
    private var aiReplyLoading = false
    private var aiReplies: List<String> = emptyList()
    private var aiReplyStatusText: String? = null
    private var afkActive = false
    private var afkPresetLabel = ""
    private var afkErrorActive = false
    private var noteEditMode = false
    private var secretMode = false
    private var secretContact: String? = null
    private var expandToggleRect = RectF()
    private var composingRect = RectF()
    private var noteCancelRect = RectF()
    private var noteSaveRect = RectF()
    private var secretContactRect = RectF()
    private var secretCancelRect = RectF()
    private var emoRecallRect = RectF()
    private var aiReplyBtnRect = RectF()
    private var aiReplyCancelRect = RectF()
    private var aiReplyStatusRect = RectF()
    private var aiReplyChoiceRects: List<RectF> = emptyList()
    private var afkToggleRect = RectF()
    private var coachBannerRect = RectF()
    private var coachFixRect = RectF()
    private var coachDismissRect = RectF()
    private var lastCoachStripSig = ""
    private var suggestionRects: List<RectF> = emptyList()
    private var quickActionRects: LinkedHashMap<QuickAction, RectF> = LinkedHashMap()
    private var stripDirty = true

    private var spaceLabel = ""
    private var enterLabel: String? = null
    private var rowScale = 1f
    private var keyIconScale = 1f
    private var keyLabelScale = 1f
    private var emoBackdropScale = 1f
    private var gapScale = 1f

    private var shift = SHIFT_OFF
    private var lastShiftTap = 0L

    private val ptrs = SparseArray<Ptr>()
    private val handler = Handler(Looper.getMainLooper())

    // ---- drawing tools ----
    private val d = resources.displayMetrics.density
    private val fontD = d * resources.configuration.fontScale
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stripTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val popupRect = RectF()
    private val fx = KeyEffects(d)
    private val toolDrawer = KeyboardToolDrawerRenderer(d, fontD)

    private var bgC = 0
    private var keyC = 0
    private var fnC = 0
    private var shadowC = 0
    private var textC = 0
    private var hintC = 0
    private var pressC = 0
    private var accentC = 0
    private var borderC = 0
    private var popupC = 0

    // Strip pill colors
    private var pillC = 0
    private var pillStrokeC = 0
    private var badgeBgC = 0
    private var badgeStrokeC = 0
    private var badgeTextC = 0
    private var actionBgC = 0

    // ---- theme state ----
    private var theme: KeyboardTheme = Themes.lightDefault
    private var emoForm: EmoForm = EmoForm.PURPLE_BODY
    private var emoSkin: RobotBodySkin = RobotBodySkin.LAVENDER_3D
    private var emoVisualMode: EmoVisualMode = EmoVisualMode.AUTO_UNIFIED
    private var emoBgForm: EmoForm? = null
    private val emoAnimator = EmoFrameAnimator(brain = EmoBrainHub.brain)
    private var lastSeenRoamingOutside: Boolean = EmoBrainHub.isRoamingOutside
    private val imeScreenLoc = IntArray(2)
    private val emoHubListener: () -> Unit = {
        if ((Themes.isEmoThemeId(theme.id) ||
                Themes.isBangladeshFestivalThemeId(theme.id) ||
                Themes.isNova2027ThemeId(theme.id) ||
                Themes.isWinterFrostThemeId(theme.id)) && isAttachedToWindow
        ) {
            val curOutside = EmoBrainHub.isRoamingOutside
            if (curOutside != lastSeenRoamingOutside) {
                lastSeenRoamingOutside = curOutside
                stripDirty = true
                if (width > 0) updateStripRects()
            }
            postInvalidateOnAnimation()
        }
    }
    private var bgBitmap: Bitmap? = null
    private var bgBitmapStamp = -1L
    private var aiMediaBitmap: Bitmap? = null
    private var aiMediaPathCached = ""
    private var aiMediaStampCached = -1L
    private var bgShader: LinearGradient? = null
    private var bgShaderH = 0
    private var dimPct = 0
    private var tiles: List<Bitmap> = emptyList()
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val srcRect = Rect()
    private val dstRect = Rect()
    private val innerRect = RectF()

    private val stripH: Float get() = 48f * d
    private val stripTopY: Float get() = toolDrawer.topOffsetPx()
    private val vPad: Float get() = 4f * d
    private val hPad: Float get() = 3f * d
    private val gap: Float get() = 3.2f * d * gapScale
    private val radius: Float get() = theme.radiusDp * d
    private val pillRadius: Float get() = 12f * d

    init {
        applyTheme()
        isHapticFeedbackEnabled = true
    }

    // ---------------- public API ----------------

    fun setLayout(newRows: List<List<Key>>, space: String, scale: Float) {
        rows = newRows
        spaceLabel = space
        rowScale = scale
        refreshSizingPrefs()
        cancelAll()
        requestLayout()
        layoutKeys()
        updateStripRects()
        invalidate()
    }

    private var activeAiSpec: AiGeneratedTheme? = null
    private var previewAiOverride: AiGeneratedTheme? = null
    private val aiWallpaperRenderer = AiWallpaperRenderer(d)
    private val victoryBackdropRenderer = VictoryDayBackdropRenderer(d)
    private val festivalBackdropRenderer = FestivalBackdropRenderer(d)
    private val nova2027BackdropRenderer = Nova2027BackdropRenderer(d)
    private val winterFrostBackdropRenderer = WinterFrostBackdropRenderer(d)
    private val victoryCheerBadgeRect = RectF()

    // Zero-allocation 4D typing-reactive shockwave ring buffer
    private val waveX = FloatArray(MAX_WAVES)
    private val waveY = FloatArray(MAX_WAVES)
    private val waveStartMs = LongArray(MAX_WAVES)
    private var waveSlot = 0
    private var frameAnimMs = 0L
    private var frameTouchEnergy = 0f

    private fun recordTouchWave(x: Float, y: Float, nowMs: Long) {
        val isCustomBackdropReactive = Themes.isNova2027ThemeId(theme.id) ||
            Themes.isWinterFrostThemeId(theme.id) ||
            Themes.isBangladeshFestivalThemeId(theme.id)
        if (!isCustomBackdropReactive) {
            val ai = activeAiSpec ?: return
            val proc = ai.procedural
            if (proc.dimensionMode != ThemeDimensionMode.DIM_4D &&
                proc.dimensionMode != ThemeDimensionMode.GLOWING &&
                proc.reactiveShockwaveStrength <= 0.05f &&
                proc.layers.none { it.touchReactive }
            ) {
                return
            }
        }
        waveX[waveSlot] = x
        waveY[waveSlot] = y
        waveStartMs[waveSlot] = nowMs
        waveSlot = (waveSlot + 1) % MAX_WAVES
    }

    private fun computeFrameTouchEnergy(nowMs: Long): Float {
        var maxEnergy = 0f
        for (i in 0 until MAX_WAVES) {
            val s = waveStartMs[i]
            if (s <= 0L) continue
            val age = nowMs - s
            if (age >= WAVE_DUR_MS || age < 0L) {
                waveStartMs[i] = 0L
                continue
            }
            val energy = 1f - (age.toFloat() / WAVE_DUR_MS)
            if (energy > maxEnergy) maxEnergy = energy
        }
        return maxEnergy
    }

    private fun shockwaveGlowAt(cx: Float, cy: Float, nowMs: Long, strength: Float): Float {
        if (strength <= 0.01f) return 0f
        var best = 0f
        val maxRadius = 215f * d
        val bandWidth = 58f * d
        for (i in 0 until MAX_WAVES) {
            val s = waveStartMs[i]
            if (s <= 0L) continue
            val p = ((nowMs - s).toFloat() / WAVE_DUR_MS).coerceIn(0f, 1f)
            if (p >= 1f) continue
            val ringRadius = maxRadius * p
            val dist = hypot(cx - waveX[i], cy - waveY[i])
            val delta = abs(dist - ringRadius)
            if (delta < bandWidth) {
                val band = 1f - delta / bandWidth
                val fade = (1f - p)
                val contrib = band * fade * strength
                if (contrib > best) best = contrib
            }
        }
        return best.coerceIn(0f, 1f)
    }

    fun setPreviewAiTheme(aiTheme: AiGeneratedTheme?) {
        val next = aiTheme?.normalized()
        if (previewAiOverride == next) return
        previewAiOverride = next
        applyTheme()
        requestLayout()
        layoutKeys()
        invalidate()
    }

    private fun refreshSizingPrefs() {
        val sizing = AppAppearancePrefs.sizing(context)
        val layoutSpec = previewAiOverride?.layout
        if (layoutSpec != null && layoutSpec.applyLayout) {
            keyIconScale = layoutSpec.keyIconScalePct / 100f
            keyLabelScale = layoutSpec.keyLabelScalePct / 100f
            emoBackdropScale = sizing.emoScalePct / 100f
            gapScale = layoutSpec.spacingMode.gapScale
        } else {
            keyIconScale = sizing.keyIconScalePct / 100f
            keyLabelScale = sizing.keyLabelScalePct / 100f
            emoBackdropScale = sizing.emoScalePct / 100f
            gapScale = sizing.spacingMode.gapScale
        }
    }

    fun setComposing(text: String) {
        if (composing != text) {
            composing = text
            stripDirty = true
            updateStripRects()
            invalidate()
        }
    }

    fun setSuggestions(list: List<String>, highlightedFix: String? = null) {
        if (suggestions != list || highlightedTypoFixWord != highlightedFix) {
            suggestions = list
            highlightedTypoFixWord = highlightedFix
            stripDirty = true
            updateStripRects()
            invalidate()
        }
    }

    fun setAiReplyState(
        active: Boolean,
        loading: Boolean = false,
        replies: List<String> = emptyList(),
        statusText: String? = null
    ) {
        if (aiReplyMode != active || aiReplyLoading != loading || aiReplies != replies || aiReplyStatusText != statusText) {
            aiReplyMode = active
            aiReplyLoading = loading
            aiReplies = replies
            aiReplyStatusText = statusText
            stripDirty = true
            updateStripRects()
            invalidate()
        }
    }

    fun setAfkStatus(active: Boolean, presetLabel: String = "", hasError: Boolean = false) {
        if (afkActive != active || afkPresetLabel != presetLabel || afkErrorActive != hasError) {
            afkActive = active
            afkPresetLabel = presetLabel
            afkErrorActive = hasError
            stripDirty = true
            updateStripRects()
            invalidate()
        }
    }

    fun setEnterLabel(label: String?) {
        enterLabel = label
        invalidate()
    }

    /** English-এ বাক্যের শুরুতে auto capital */
    fun setAutoShift(on: Boolean) {
        if (shift != SHIFT_CAPS) {
            val ns = if (on) SHIFT_ON else SHIFT_OFF
            if (ns != shift) {
                shift = ns
                invalidate()
            }
        }
    }

    fun setNoteEditMode(active: Boolean) {
        if (noteEditMode != active) {
            noteEditMode = active
            stripDirty = true
            updateStripRects()
            invalidate()
        }
    }

    fun isNoteEditMode(): Boolean = noteEditMode

    fun setSecretMode(active: Boolean, contactName: String? = null) {
        if (secretMode != active || secretContact != contactName) {
            secretMode = active
            secretContact = contactName
            stripDirty = true
            updateStripRects()
            invalidate()
        }
    }

    fun isSecretMode(): Boolean = secretMode

    fun stripComposingRect(): RectF = RectF(composingRect)

    fun stripNoteCancelRect(): RectF = RectF(noteCancelRect)

    fun stripNoteSaveRect(): RectF = RectF(noteSaveRect)

    fun stripSecretContactRect(): RectF = RectF(secretContactRect)

    fun stripSecretCancelRect(): RectF = RectF(secretCancelRect)

    fun stripEmoRecallRect(): RectF = RectF(emoRecallRect)

    fun stripSuggestionRects(): List<RectF> = suggestionRects.map { RectF(it) }

    fun stripExpandToggleRect(): RectF = RectF(expandToggleRect)

    fun stripAfkToggleRect(): RectF = RectF(afkToggleRect)

    fun stripQuickActionRects(): Map<QuickAction, RectF> {
        val out = LinkedHashMap<QuickAction, RectF>(quickActionRects.size + 8)
        for ((k, v) in quickActionRects) out[k] = RectF(v)
        if (toolDrawer.isVisible()) {
            for ((item, rect) in toolDrawer.tileRectsSnapshot()) {
                toQuickAction(item)?.let { qa ->
                    out.putIfAbsent(qa, RectF(rect))
                }
            }
        }
        return out
    }

    fun setToolDrawerExpanded(expanded: Boolean, animate: Boolean = isAttachedToWindow) {
        toolDrawer.setExpanded(expanded, animate = animate)
        stripDirty = true
        if (toolDrawer.style == ToolDrawerStyle.TOP_BAR) {
            requestLayout()
        }
        if (width > 0) {
            layoutKeys()
            updateStripRects()
        }
        invalidate()
    }

    fun isToolDrawerExpanded(): Boolean = toolDrawer.expanded

    fun setToolDrawerStyle(style: ToolDrawerStyle) {
        if (toolDrawer.style != style) {
            toolDrawer.style = style
            AssistantPrefs.setToolDrawerStyle(context, style)
            stripDirty = true
            requestLayout()
            if (width > 0) {
                layoutKeys()
                updateStripRects()
            }
            invalidate()
        }
    }

    fun getToolDrawerStyle(): ToolDrawerStyle = toolDrawer.style

    fun cycleToolDrawerStyle() {
        val next = toolDrawer.style.next()
        setToolDrawerStyle(next)
        listener?.onToolDrawerStyleChanged(next)
    }

    fun drawerStyleChipRectForTest(): RectF = toolDrawer.styleChipRectSnapshot()

    fun drawerContainerRectForTest(): RectF = toolDrawer.containerRectSnapshot()

    fun drawerCloseRectForTest(): RectF = toolDrawer.closeRectSnapshot()

    fun setEmoPrivacyMode(restricted: Boolean) {
        emoAnimator.privacyMode = restricted
    }

    fun notifyEmoWord(word: String, isPassword: Boolean) {
        if (Themes.isEmoThemeId(theme.id)) {
            if (!isPassword) EmoBrainHub.clearPlayOverrides()
            emoAnimator.onWordCommitted(word, isPassword)
        }
    }

    fun notifyEmoSend(isPassword: Boolean) {
        if (Themes.isEmoThemeId(theme.id)) {
            if (!isPassword) EmoBrainHub.clearPlayOverrides()
            emoAnimator.onMessageSent(isPassword)
        } else if (!isPassword && (Themes.isBangladeshFestivalThemeId(theme.id) ||
                Themes.isNova2027ThemeId(theme.id) ||
                Themes.isWinterFrostThemeId(theme.id))
        ) {
            EmoBrainHub.triggerFestivalCheer(
                themeId = theme.id,
                isBn = AppLocale.isBangla(context),
                playChime = false,
                durationMs = 3_600L,
            )
            postInvalidateOnAnimation()
        }
    }

    fun emoCurrentMood(): FaceId = emoAnimator.brain.mood

    fun emoCurrentMove(): RobotBodyMove = emoAnimator.currentMove

    fun emoCurrentHdStyle(): HdEyeStyle = emoAnimator.currentHdStyle

    fun emoIsUsingHdEyes(): Boolean = emoAnimator.currentUsingHdEyes

    fun emoCurrentForm(): EmoForm = emoForm

    fun isEmoThemeActive(): Boolean = Themes.isEmoThemeId(theme.id)

    fun triggerEmoListeningVisual(active: Boolean) {
        if (active) {
            EmoBrainHub.onListeningStarted(isPtt = true)
        } else {
            EmoBrainHub.onIdleStandby()
        }
        invalidate()
    }

    fun setPanelMode(mode: PanelMode) {
        if (panelMode != mode) {
            panelMode = mode
            cancelAll()
            layoutKeys()
            stripDirty = true
            updateStripRects()
            invalidate()
        }
    }

    fun getPanelMode(): PanelMode = panelMode

    fun setTextSelectActive(active: Boolean) {
        if (textSelectActive != active) {
            textSelectActive = active
            if (panelMode == PanelMode.TEXT_EDIT) invalidate()
        }
    }

    fun isTextSelectActive(): Boolean = textSelectActive

    fun setNumPadBnDigits(bn: Boolean) {
        if (numPadBnDigits != bn) {
            numPadBnDigits = bn
            if (panelMode == PanelMode.NUMBER_PAD) {
                cancelAll()
                layoutKeys()
                invalidate()
            }
        }
    }

    fun isNumPadBnDigits(): Boolean = numPadBnDigits

    fun panelBoxesForTest(): List<Pair<KeyType, RectF>> =
        boxRows.flatten().map { it.key.type to RectF(it.rect) }

    // ---------------- theme ----------------

    /** Settings বা IME থেকে theme বদলালে এটা ডাকলে নতুন theme আঁকা হয়। */
    fun reloadTheme() {
        applyTheme()
    }

    private fun applyTheme() {
        refreshSizingPrefs()
        toolDrawer.style = AssistantPrefs.toolDrawerStyle(context)
        val draftSpec = previewAiOverride
        val t = draftSpec?.toKeyboardTheme() ?: ThemeStore.resolve(context)
        activeAiSpec = draftSpec ?: if (Themes.isAiThemeId(t.id)) ThemeStore.resolveAiSpec(context) else null
        theme = t
        fx.kind = KeyEffects.kindFor(t)
        fx.level = EffectsConfig.level(context)

        bgC = t.bg
        keyC = t.key
        fnC = t.fn
        shadowC = t.shadow
        textC = t.text
        hintC = t.hint
        pressC = t.press
        accentC = t.accent
        borderC = t.border
        popupC = t.popup

        pillC = t.pill
        pillStrokeC = t.pillStroke
        badgeBgC = t.badgeBg
        badgeStrokeC = t.badgeStroke
        badgeTextC = t.badgeText
        actionBgC = t.actionBg

        textPaint.typeface = when {
            t.monoFont -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            t.boldLabels -> Typeface.DEFAULT_BOLD
            else -> Typeface.DEFAULT
        }

        bgShader = null
        bgShaderH = 0
        emoBgForm = null

        val pairedEmo = activeAiSpec?.pairedEmoForm
        if (Themes.isEmoThemeId(t.id)) {
            emoForm = Themes.emoFormForTheme(t.id) ?: AssistantPrefs.emoForm(context)
            emoSkin = emoForm.bodySkin
            emoVisualMode = AssistantPrefs.emoVisualMode(context)
            com.emokeys.app.robot.EmoBrainHub.syncPersonality(emoForm)
            emoAnimator.brain.personality = emoForm.personality
            com.emokeys.app.robot.EmoRoamingOverlayController.syncBrainFlags(context)
            val a = (ThemeStore.emoKeyAlpha(context) / 100f * 255f).toInt().coerceIn(55, 225)
            when {
                emoForm == EmoForm.PURPLE_BODY -> {
                    accentC = 0xFFC4A1FF.toInt()
                    borderC = withAlpha(0xC4A1FF, 0x5A)
                    keyC = withAlpha(0x161224, (a * 0.86f).toInt().coerceIn(48, 220))
                    fnC = withAlpha(0x0E0B1A, (a + 14).coerceAtMost(232))
                    pressC = withAlpha(0xC4A1FF, 0x8A)
                    hintC = 0xFFD2C0F7.toInt()
                    popupC = 0xFF211836.toInt()
                    pillC = keyC
                    pillStrokeC = borderC
                    badgeBgC = withAlpha(0x2D1E4A, 0xB8)
                    badgeStrokeC = accentC
                    badgeTextC = 0xFFF1E8FF.toInt()
                    actionBgC = fnC
                }
                !t.dark -> {
                    // Pastel light glass themes (Ghostie Puff & Cloudie Sky): crisp frosted translucent keys
                    keyC = withAlpha(t.key, (a + 68).coerceIn(120, 232))
                    fnC = withAlpha(t.fn, (a + 78).coerceIn(138, 238))
                    pillC = keyC
                    actionBgC = fnC
                }
                else -> {
                    // Vibrant dark glass themes (Blue, Old Robo, Slime V4, Numi, Eve, Zuki)
                    keyC = withAlpha(t.key, a)
                    fnC = withAlpha(t.fn, (a + 24).coerceAtMost(240))
                    pillC = keyC
                    actionBgC = fnC
                }
            }
            bgBitmap = null
            bgBitmapStamp = -1L
            dimPct = 0
        } else if (activeAiSpec != null) {
            if (pairedEmo != null) {
                emoForm = pairedEmo
                emoSkin = pairedEmo.bodySkin
                emoVisualMode = AssistantPrefs.emoVisualMode(context)
                com.emokeys.app.robot.EmoBrainHub.syncPersonality(pairedEmo)
                emoAnimator.brain.personality = pairedEmo.personality
            }
            val aiMediaTarget = when (activeAiSpec!!.wallpaper.mediaKind) {
                AiWallpaperMediaKind.IMAGE -> activeAiSpec!!.wallpaper.mediaPath
                AiWallpaperMediaKind.VIDEO -> activeAiSpec!!.wallpaper.mediaPosterPath
                AiWallpaperMediaKind.NONE -> ""
            }
            if (aiMediaTarget.isNotBlank()) {
                val f = java.io.File(aiMediaTarget)
                val stamp = if (f.exists()) f.lastModified() else -1L
                if (aiMediaTarget != aiMediaPathCached || stamp != aiMediaStampCached || aiMediaBitmap == null) {
                    aiMediaBitmap = AiWallpaperMediaManager.loadBitmapScaled(aiMediaTarget, 1080)
                    aiMediaPathCached = aiMediaTarget
                    aiMediaStampCached = stamp
                }
            } else {
                aiMediaBitmap = null
                aiMediaPathCached = ""
                aiMediaStampCached = -1L
            }
            if (activeAiSpec!!.wallpaper.mediaKind == AiWallpaperMediaKind.VIDEO && activeAiSpec!!.wallpaper.mediaPath.isNotBlank()) {
                bgC = 0x00000000
            }
            bgBitmap = null
            bgBitmapStamp = -1L
            dimPct = t.bgDimPct
        } else if (t.usesImage) {
            if (!ThemeStore.hasStyledPhotoTheme(context)) {
                // key-র opacity user slider থেকে
                val a = (ThemeStore.imageAlpha(context) / 100f * 255f).toInt().coerceIn(30, 240)
                keyC = withAlpha(0x101018, a)
                fnC = withAlpha(0x000000, (a + 35).coerceAtMost(250))
                pillC = keyC
                actionBgC = fnC
            }
            dimPct = ThemeStore.imageDim(context)

            val stamp = ThemeStore.customImageStamp(context)
            if (bgBitmap == null || stamp != bgBitmapStamp) {
                bgBitmap = ThemeStore.loadCustomImage(context)
                bgBitmapStamp = stamp
            }
        } else if (t.usesLiveVideo) {
            bgC = 0x00000000
            bgBitmap = null
            bgBitmapStamp = -1L
            dimPct = t.bgDimPct
        } else {
            bgBitmap = t.bgAsset?.let { ThemeStore.assetBitmap(it) }
            bgBitmapStamp = -1L
            dimPct = t.bgDimPct
        }
        tiles = t.keyTiles.mapNotNull { ThemeStore.assetBitmap(it) }
        lastSeenRoamingOutside = EmoBrainHub.isRoamingOutside
        stripDirty = true
        if (width > 0) updateStripRects()
        invalidate()
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        applyTheme()
    }

    // ---------------- measure / layout ----------------

    private fun rowH(): Float {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val base = when {
            landscape -> 40f
            rows.size >= 5 -> 45f
            else -> 52f
        }
        return base * d * rowScale
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = (stripTopY + stripH + vPad * 2 + rowH() * max(rows.size, 1)).toInt()
        setMeasuredDimension(w, h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cancelAll()
        fx.clear()
        layoutKeys()
        stripDirty = true
        updateStripRects()
        publishImeBounds(visible = isAttachedToWindow && windowVisibility == VISIBLE && h > 0)
    }

    private fun layoutKeys() {
        val w = width.toFloat()
        if (w <= 0f || rows.isEmpty()) {
            boxRows = emptyList()
            return
        }
        val rh = rowH()
        val sideInset = toolDrawer.sideRailInsetPx(w)
        val leftBound = hPad + sideInset
        val rightBound = (w - hPad).coerceAtLeast(leftBound + 40f * d)
        val usableW = (rightBound - leftBound).coerceAtLeast(40f * d)
        val keyAreaTop = stripTopY + stripH + vPad
        when (panelMode) {
            PanelMode.KEYS -> {
                val out = ArrayList<List<Box>>()
                for ((ri, row) in rows.withIndex()) {
                    var total = 0f
                    for (k in row) total += k.weight
                    val unit = usableW / total
                    var x = leftBound
                    val top = keyAreaTop + ri * rh
                    val list = ArrayList<Box>()
                    for (k in row) {
                        val kw = unit * k.weight
                        list.add(
                            Box(
                                k,
                                RectF(x + gap / 2, top + gap / 2, x + kw - gap / 2, top + rh - gap / 2)
                            )
                        )
                        x += kw
                    }
                    out.add(list)
                }
                boxRows = out
            }
            PanelMode.TEXT_EDIT -> layoutTextEditPanel(leftBound, rightBound, usableW, keyAreaTop, rh * max(rows.size, 1))
            PanelMode.NUMBER_PAD -> layoutNumberPadPanel(leftBound, usableW, keyAreaTop, rh * max(rows.size, 1))
        }
    }

    private fun boxCell(key: Key, left: Float, top: Float, right: Float, bottom: Float): Box =
        Box(key, RectF(left + gap / 2f, top + gap / 2f, right - gap / 2f, bottom - gap / 2f))

    private fun layoutTextEditPanel(leftBound: Float, rightBound: Float, usableW: Float, areaTop: Float, areaH: Float) {
        val isBn = AppLocale.isBangla(context)
        val rowH = areaH / 4f
        val y0 = areaTop
        val y1 = areaTop + rowH
        val y2 = areaTop + rowH * 2f
        val y3 = areaTop + rowH * 3f
        val y4 = areaTop + areaH

        // 4 columns: [< tall] [Up / Select / Down] [> tall] [Select All / Copy / Paste]
        val colWeights = floatArrayOf(0.86f, 1.34f, 0.86f, 1.34f)
        val sumW = colWeights.sum()
        val xs = FloatArray(5)
        xs[0] = leftBound
        for (i in 0 until 4) {
            xs[i + 1] = xs[i] + usableW * (colWeights[i] / sumW)
        }

        val topRow = listOf(
            boxCell(Key("<", KeyType.EDIT_LEFT), xs[0], y0, xs[1], y3),
            boxCell(Key("^", KeyType.EDIT_UP), xs[1], y0, xs[2], y1),
            boxCell(Key(">", KeyType.EDIT_RIGHT), xs[2], y0, xs[3], y3),
            boxCell(Key(if (isBn) "সব সিলেক্ট" else "Select All", KeyType.EDIT_SELECT_ALL), xs[3], y0, xs[4], y1),
        )
        val midRow = listOf(
            boxCell(Key(if (isBn) "সিলেক্ট" else "Select", KeyType.EDIT_SELECT), xs[1], y1, xs[2], y2),
            boxCell(Key(if (isBn) "কপি" else "Copy", KeyType.EDIT_COPY), xs[3], y1, xs[4], y2),
        )
        val lowRow = listOf(
            boxCell(Key("v", KeyType.EDIT_DOWN), xs[1], y2, xs[2], y3),
            boxCell(Key(if (isBn) "পেস্ট" else "Paste", KeyType.EDIT_PASTE), xs[3], y2, xs[4], y3),
        )

        val bColW = usableW / 3f
        val bottomRow = listOf(
            boxCell(Key("|<", KeyType.EDIT_HOME), leftBound, y3, leftBound + bColW, y4),
            boxCell(Key(">|", KeyType.EDIT_END), leftBound + bColW, y3, leftBound + bColW * 2f, y4),
            boxCell(Key("⌫", KeyType.DELETE), leftBound + bColW * 2f, y3, rightBound, y4),
        )
        boxRows = listOf(topRow, midRow, lowRow, bottomRow)
    }

    private fun layoutNumberPadPanel(leftBound: Float, usableW: Float, areaTop: Float, areaH: Float) {
        // Top mini strip of alternate-script digits (Bangla ১-০ by default, or 1-0 when main is Bangla)
        val miniH = min(areaH * 0.19f, 40f * d)
        val altDigits = if (numPadBnDigits) "1234567890" else "১২৩৪৫৬৭৮৯০"
        val miniW = usableW / 10f
        val miniRow = altDigits.mapIndexed { i, ch ->
            boxCell(
                Key(ch.toString(), KeyType.CHAR),
                leftBound + i * miniW,
                areaTop,
                leftBound + (i + 1) * miniW,
                areaTop + miniH
            )
        }

        val mainTop = areaTop + miniH
        val mainH = (areaH - miniH).coerceAtLeast(40f * d)
        val rH = mainH / 4f
        val colWeights = floatArrayOf(0.84f, 1.24f, 1.24f, 1.24f, 1.04f)
        val sumW = colWeights.sum()
        val xs = FloatArray(6)
        xs[0] = leftBound
        for (i in 0 until 5) {
            xs[i + 1] = xs[i] + usableW * (colWeights[i] / sumW)
        }

        val mainDigits = if (numPadBnDigits) "১২৩৪৫৬৭৮৯০" else "1234567890"
        val toggleLabel = if (numPadBnDigits) "123" else "১২৩"

        // Column 0 top 3 rows split into 4 operator keys: + - * /
        val ops = listOf("+", "-", "*", "/")
        val opH = (rH * 3f) / 4f
        val opRow = ops.mapIndexed { idx, op ->
            boxCell(
                Key(op, KeyType.CHAR),
                xs[0],
                mainTop + idx * opH,
                xs[1],
                mainTop + (idx + 1) * opH
            )
        }

        val r0 = listOf(
            boxCell(Key(mainDigits[0].toString()), xs[1], mainTop, xs[2], mainTop + rH),
            boxCell(Key(mainDigits[1].toString()), xs[2], mainTop, xs[3], mainTop + rH),
            boxCell(Key(mainDigits[2].toString()), xs[3], mainTop, xs[4], mainTop + rH),
            boxCell(Key("%", alt = "৳"), xs[4], mainTop, xs[5], mainTop + rH),
        )
        val r1 = listOf(
            boxCell(Key(mainDigits[3].toString()), xs[1], mainTop + rH, xs[2], mainTop + rH * 2f),
            boxCell(Key(mainDigits[4].toString()), xs[2], mainTop + rH, xs[3], mainTop + rH * 2f),
            boxCell(Key(mainDigits[5].toString()), xs[3], mainTop + rH, xs[4], mainTop + rH * 2f),
            boxCell(Key(toggleLabel, KeyType.NUMPAD_TOGGLE_DIGITS), xs[4], mainTop + rH, xs[5], mainTop + rH * 2f),
        )
        val r2 = listOf(
            boxCell(Key(mainDigits[6].toString()), xs[1], mainTop + rH * 2f, xs[2], mainTop + rH * 3f),
            boxCell(Key(mainDigits[7].toString()), xs[2], mainTop + rH * 2f, xs[3], mainTop + rH * 3f),
            boxCell(Key(mainDigits[8].toString()), xs[3], mainTop + rH * 2f, xs[4], mainTop + rH * 3f),
            boxCell(Key("⌫", KeyType.DELETE), xs[4], mainTop + rH * 2f, xs[5], mainTop + rH * 3f),
        )
        val r3 = listOf(
            boxCell(Key("ABC", KeyType.ABC), xs[0], mainTop + rH * 3f, xs[1], mainTop + rH * 4f),
            boxCell(Key(".", alt = ","), xs[1], mainTop + rH * 3f, xs[2], mainTop + rH * 4f),
            boxCell(Key(mainDigits[9].toString()), xs[2], mainTop + rH * 3f, xs[3], mainTop + rH * 4f),
            boxCell(Key(" ", KeyType.SPACE), xs[3], mainTop + rH * 3f, xs[4], mainTop + rH * 4f),
            boxCell(Key("ENTER", KeyType.ENTER), xs[4], mainTop + rH * 3f, xs[5], mainTop + rH * 4f),
        )
        boxRows = listOf(miniRow, opRow, r0, r1, r2, r3)
    }

    private fun showStripEmoRecall(): Boolean =
        Themes.isEmoThemeId(theme.id) && EmoBrainHub.isRoamingOutside && !noteEditMode && !secretMode

    private fun updateStripRects() {
        val totalW = width.toFloat()
        if (totalW <= 0f) {
            expandToggleRect.setEmpty()
            composingRect.setEmpty()
            noteCancelRect.setEmpty()
            noteSaveRect.setEmpty()
            secretContactRect.setEmpty()
            secretCancelRect.setEmpty()
            emoRecallRect.setEmpty()
            suggestionRects = emptyList()
            quickActionRects.clear()
            toolDrawer.updateLayout(0f, 0f, stripH, AppLocale.isBangla(context))
            return
        }
        stripDirty = false

        val isBn = AppLocale.isBangla(context)
        toolDrawer.updateLayout(totalW, height.toFloat(), stripH, isBn)

        val outerPad = 8f * d
        val pillGap = 6f * d
        val vInset = 6f * d
        val sTop = stripTopY
        val top = sTop + vInset
        val bottom = sTop + stripH - vInset

        quickActionRects.clear()
        expandToggleRect.setEmpty()
        noteCancelRect.setEmpty()
        noteSaveRect.setEmpty()
        secretContactRect.setEmpty()
        secretCancelRect.setEmpty()
        emoRecallRect.setEmpty()
        aiReplyBtnRect.setEmpty()
        aiReplyCancelRect.setEmpty()
        aiReplyStatusRect.setEmpty()
        aiReplyChoiceRects = emptyList()
        afkToggleRect.setEmpty()
        coachBannerRect.setEmpty()
        coachFixRect.setEmpty()
        coachDismissRect.setEmpty()

        val activeCoach = activeCoachMessageForStrip()
        lastCoachStripSig = coachSignature(activeCoach)

        if (noteEditMode) {
            suggestionRects = emptyList()
            val compact = totalW < 360f * d
            val saveW = (if (compact) 64f else 72f) * d
            val cancelW = (if (compact) 70f else 78f) * d
            val saveRight = totalW - outerPad
            val saveLeft = (saveRight - saveW).coerceAtLeast(outerPad)
            noteSaveRect.set(saveLeft, top, saveRight, bottom)

            val cancelRight = (saveLeft - pillGap).coerceAtLeast(outerPad)
            val cancelLeft = (cancelRight - cancelW).coerceAtLeast(outerPad)
            noteCancelRect.set(cancelLeft, top, cancelRight, bottom)

            val badgeRight = (cancelLeft - pillGap).coerceAtLeast(outerPad + 40f * d)
            composingRect.set(outerPad, top, badgeRight, bottom)
            return
        }

        if (secretMode) {
            suggestionRects = emptyList()
            if (composing.isEmpty()) {
                composingRect.setEmpty()
                val compact = totalW < 360f * d
                val exitW = (if (compact) 60f else 70f) * d
                val exitRight = totalW - outerPad
                val exitLeft = (exitRight - exitW).coerceAtLeast(outerPad)
                secretCancelRect.set(exitLeft, top, exitRight, bottom)

                val contactRight = (exitLeft - pillGap).coerceAtLeast(outerPad + 40f * d)
                secretContactRect.set(outerPad, top, contactRight, bottom)
            } else {
                val exitW = 36f * d
                val exitRight = totalW - outerPad
                val exitLeft = (exitRight - exitW).coerceAtLeast(outerPad)
                secretCancelRect.set(exitLeft, top, exitRight, bottom)

                val badgeRight = (exitLeft - pillGap).coerceAtLeast(outerPad + 40f * d)
                composingRect.set(outerPad, top, badgeRight, bottom)
            }
            return
        }

        if (aiReplyMode && composing.isEmpty()) {
            composingRect.setEmpty()
            suggestionRects = emptyList()
            val cancelW = 34f * d
            val cancelLeft = (totalW - outerPad - cancelW).coerceAtLeast(outerPad + 60f * d)
            aiReplyCancelRect.set(cancelLeft, top, totalW - outerPad, bottom)
            val availW = (cancelLeft - pillGap - outerPad).coerceAtLeast(40f * d)
            if (aiReplyLoading || aiReplies.isEmpty()) {
                aiReplyStatusRect.set(outerPad, top, outerPad + availW, bottom)
            } else {
                val maxChips = if (totalW < 340f * d && aiReplies.size > 2) 2 else min(aiReplies.size, 3)
                val gapPx = 4f * d
                val itemW = (availW - gapPx * (maxChips - 1)) / maxChips
                val list = ArrayList<RectF>(maxChips)
                for (i in 0 until maxChips) {
                    val left = outerPad + i * (itemW + gapPx)
                    list.add(RectF(left, top, left + itemW, bottom))
                }
                aiReplyChoiceRects = list
            }
            return
        }

        val showRecall = showStripEmoRecall()
        val rightEdge = if (showRecall) {
            val recallW = 32f * d
            val recallLeft = (totalW - outerPad - recallW).coerceAtLeast(outerPad + 40f * d)
            emoRecallRect.set(recallLeft, top, totalW - outerPad, bottom)
            (recallLeft - pillGap).coerceAtLeast(outerPad + 20f * d)
        } else {
            totalW - outerPad
        }

        // বাম পাশে ^ / v Extra Tools Expand/Collapse পিল
        val toggleW = 30f * d
        expandToggleRect.set(outerPad, top, outerPad + toggleW, bottom)
        val afterToggleX = expandToggleRect.right + 5f * d

        if (composing.isNotEmpty()) {
            // টাইপিং মোড: বামে [^/v] + Live Composing Badge + ডানে সর্বোচ্চ ৩টি Word Pill
            val visCount = min(suggestions.size, 3)
            stripTextPaint.textSize = 15f * fontD
            stripTextPaint.typeface = Typeface.DEFAULT_BOLD
            val rawTextW = stripTextPaint.measureText(composing)
            val badgePadding = 20f * d

            if (visCount == 0) {
                val maxBadgeArea = (rightEdge - afterToggleX).coerceAtLeast(60f * d)
                val bw = (rawTextW + badgePadding).coerceIn(min(72f * d, maxBadgeArea), maxBadgeArea)
                val left = (afterToggleX + (maxBadgeArea - bw) / 2f).coerceAtLeast(afterToggleX)
                composingRect.set(left, top, left + bw, bottom)
                suggestionRects = emptyList()
                return
            }

            val maxBadgeW = min((rightEdge - afterToggleX) * 0.36f, 144f * d)
            val badgeW = (rawTextW + badgePadding).coerceIn(52f * d, maxBadgeW.coerceAtLeast(52f * d))
            composingRect.set(afterToggleX, top, afterToggleX + badgeW, bottom)

            val startX = composingRect.right + pillGap
            val availW = rightEdge - startX
            val rects = ArrayList<RectF>(visCount)
            if (availW > 20f * d) {
                val itemW = (availW - pillGap * (visCount - 1)) / visCount
                for (i in 0 until visCount) {
                    val left = startX + i * (itemW + pillGap)
                    rects.add(RectF(left, top, left + itemW, bottom))
                }
            }
            suggestionRects = rects
        } else if (activeCoach != null) {
            // EMO Coach Live Diagnostic / Subtitle Ticker মোড
            expandToggleRect.setEmpty()
            composingRect.setEmpty()
            suggestionRects = emptyList()

            var leftStart = outerPad
            if (afkActive || afkErrorActive) {
                val afkW = (if (totalW < 368f * d) 64f else 74f) * d
                afkToggleRect.set(leftStart, top, leftStart + afkW, bottom)
                leftStart += afkW + 4f * d
            }

            val dismissW = 30f * d
            val dismissLeft = (rightEdge - dismissW).coerceAtLeast(leftStart + 52f * d)
            coachDismissRect.set(dismissLeft, top, rightEdge, bottom)

            val fixLabel = activeCoach.resolvedFixLabel(isBn)
            var bannerRight = (dismissLeft - 4f * d).coerceAtLeast(leftStart + 44f * d)
            if (activeCoach.fixAction != EmoKeyboardCoachHub.FixAction.NONE && !fixLabel.isNullOrBlank()) {
                stripTextPaint.textSize = 11.5f * fontD
                stripTextPaint.typeface = Typeface.DEFAULT_BOLD
                val fixW = (stripTextPaint.measureText(fixLabel) + 18f * d).coerceIn(54f * d, 92f * d)
                val fixLeft = (bannerRight - fixW).coerceAtLeast(leftStart + 82f * d)
                coachFixRect.set(fixLeft, top, bannerRight, bottom)
                bannerRight = (fixLeft - 4f * d).coerceAtLeast(leftStart + 44f * d)
            }
            coachBannerRect.set(leftStart, top, bannerRight, bottom)
        } else {
            // Clean Idle Strip: [^ / v Expand] + [Mic] + [✨AI] + [🤖 ON/OFF Auto-Reply] + Suggestion Pills
            composingRect.setEmpty()
            val compact = totalW < 368f * d || showRecall
            var curX = afterToggleX

            val voiceW = (if (compact) 28f else 32f) * d
            quickActionRects[QuickAction.VOICE] = RectF(curX, top, curX + voiceW, bottom)
            curX += voiceW + 4f * d

            // ✨ AI Reply quick pill
            val aiPillW = (if (compact) 40f else 44f) * d
            aiReplyBtnRect.set(curX, top, curX + aiPillW, bottom)
            curX += aiPillW + 4f * d

            // Prominent Auto-Reply Icon + ON/OFF Toggle Pill
            val afkText = formatAfkStatusText(isBn)
            stripTextPaint.textSize = 11f * fontD
            stripTextPaint.typeface = Typeface.DEFAULT_BOLD
            val iconReserved = 20f * d
            val measuredW = stripTextPaint.measureText(afkText) + iconReserved + 14f * d
            val afkPillW = if (afkActive || afkErrorActive) {
                measuredW.coerceIn(if (compact) 62f * d else 68f * d, if (compact) 86f * d else 98f * d)
            } else {
                measuredW.coerceIn(if (compact) 54f * d else 60f * d, 74f * d)
            }
            afkToggleRect.set(curX, top, curX + afkPillW, bottom)
            curX += afkPillW + 5f * d

            val availW = rightEdge - curX
            val maxIdleWords = when {
                availW < 42f * d -> 0
                availW < 116f * d -> 1
                availW < 210f * d -> 2
                else -> 3
            }
            val visCount = min(suggestions.size, maxIdleWords)
            val rects = ArrayList<RectF>(visCount)
            if (visCount > 0 && availW > 42f * d) {
                val itemGap = 5f * d
                val itemW = (availW - itemGap * (visCount - 1)) / visCount
                for (i in 0 until visCount) {
                    val left = curX + i * (itemW + itemGap)
                    rects.add(RectF(left, top, left + itemW, bottom))
                }
            }
            suggestionRects = rects
        }
    }

    // ---------------- drawing ----------------

    override fun onDraw(canvas: Canvas) {
        val t0 = System.nanoTime()
        val animNow = System.currentTimeMillis()
        frameAnimMs = animNow
        frameTouchEnergy = computeFrameTouchEnergy(animNow)
        val drawerAnimating = toolDrawer.stepAnimation(animNow)
        if (drawerAnimating) {
            if (toolDrawer.style == ToolDrawerStyle.TOP_BAR) {
                requestLayout()
            }
            if (width > 0) {
                layoutKeys()
                updateStripRects()
            }
        }
        drawBackground(canvas)
        drawStrip(canvas)
        for (row in boxRows) for (b in row) drawKey(canvas, b)
        if (toolDrawer.isVisible()) {
            toolDrawer.draw(
                c = canvas,
                palette = drawerPalette(),
                flags = KeyboardToolDrawerRenderer.ActiveFlags(
                    panelMode = panelMode,
                    secretMode = secretMode,
                    secretReady = true,
                    emoActive = Themes.isEmoThemeId(theme.id) || AssistantListenerService.running,
                    hasClipboardOrNotes = false,
                    isBanglaUi = AppLocale.isBangla(context),
                    afkActive = afkActive,
                ),
                pressedHit = activeDrawerPressedHit(),
                drawTileIcon = ::drawDrawerTileIcon,
            )
        }
        val now = SystemClock.uptimeMillis()
        // press effect (শুধু overlay) popup-এর নিচে আঁকি; চললে সক্রিয় অংশ পরের frame-এ invalidate
        val fxRunning = fx.draw(canvas, now, accentC, radius)
        drawPopups(canvas, now)
        if (fxRunning || fx.popupAnimating(now)) fx.scheduleNext(this)
        val aiWallpaperAnimating = activeAiSpec?.let { ai ->
            (ai.wallpaper.pattern != AiWallpaperPattern.NONE && ai.wallpaper.animSpeed > 0.01f) ||
                ai.procedural.hasAnimatedContent() ||
                frameTouchEnergy > 0.001f
        } == true
        val emoRenderActive = (Themes.isEmoThemeId(theme.id) || activeAiSpec?.pairedEmoForm != null) &&
            !EmoBrainHub.isRoamingOutside
        val festivalAnimating = Themes.isBangladeshFestivalThemeId(theme.id) ||
            Themes.isNova2027ThemeId(theme.id) ||
            Themes.isWinterFrostThemeId(theme.id)
        if ((drawerAnimating ||
                emoRenderActive ||
                festivalAnimating ||
                aiWallpaperAnimating ||
                activeCoachMessageForStrip() != null) &&
            isAttachedToWindow &&
            windowVisibility == VISIBLE
        ) {
            postInvalidateOnAnimation()
        }
        PerfRecorder.onDrawDone(t0)
        if (PerfRecorder.tick(context, fx.active, fx.level)) {
            EffectsConfig.autoDisable(context, PerfRecorder.lastReason)
            fx.level = 0
            fx.clear()
        }
    }

    private fun drawBackground(c: Canvas) {
        val w = width
        val h = height
        if (theme.usesLiveVideo) {
            if (emoAnimator.privacyMode) {
                c.drawColor(0xFF14161D.toInt())
                return
            }
            if (w > 0 && h > 0 && dimPct > 0) {
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(0x000000, (dimPct / 100f * 255f).toInt())
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
                paint.alpha = 255
            }
            return
        }
        val aiSpec = activeAiSpec
        if (aiSpec != null && w > 0 && h > 0) {
            val hasAiVideoFile = aiSpec.wallpaper.mediaKind == AiWallpaperMediaKind.VIDEO &&
                aiSpec.wallpaper.mediaPath.isNotBlank() &&
                java.io.File(aiSpec.wallpaper.mediaPath).let { it.exists() && it.length() > 0L }
            val transparentVideoBackdrop = hasAiVideoFile && isAttachedToWindow
            aiWallpaperRenderer.draw(
                c = c,
                spec = aiSpec.wallpaper,
                bgColor = theme.bg,
                bgTop = theme.bgTop,
                bgBottom = theme.bgBottom,
                bgDimPct = theme.bgDimPct,
                w = w,
                h = h,
                nowMs = frameAnimMs,
                procedural = aiSpec.procedural,
                touchEnergy = frameTouchEnergy,
                backdropBitmap = if (transparentVideoBackdrop) null else aiMediaBitmap,
                mediaOpacity = aiSpec.wallpaper.mediaOpacity,
                transparentBase = transparentVideoBackdrop,
            )
            val keyTopY = stripTopY + stripH
            val sideInset = toolDrawer.sideRailInsetPx(w.toFloat())
            if (aiSpec.pairedEmoForm != null && h > keyTopY && !EmoBrainHub.isRoamingOutside) {
                val padAreaH = h - keyTopY
                val nowMs = System.currentTimeMillis()
                emoAnimator.drawBackdrop(
                    canvas = c,
                    cx = sideInset + (w - sideInset) / 2f,
                    cy = keyTopY + padAreaH / 2f,
                    areaW = (w - sideInset).coerceAtLeast(40f * d),
                    areaH = padAreaH,
                    accentColor = accentC,
                    skin = emoSkin,
                    visualMode = emoVisualMode,
                    bodyState = EmoBrainHub.bodyState,
                    isVoiceListening = EmoBrainHub.isVoiceListening,
                    forcedMove = EmoBrainHub.activeForcedMove(nowMs),
                    forcedHdEye = EmoBrainHub.activeForcedHdEye(nowMs),
                    externalTapHopAtMs = EmoBrainHub.lastKeyboardHopAtMs,
                    externalPetWiggleAtMs = EmoBrainHub.lastKeyboardPetAtMs,
                    emoForm = emoForm,
                    forcedProp = EmoBrainHub.activeForcedProp(nowMs),
                    backdropScale = emoBackdropScale,
                )
            }
            return
        }
        if ((Themes.isBangladeshFestivalThemeId(theme.id) ||
                Themes.isNova2027ThemeId(theme.id) ||
                Themes.isWinterFrostThemeId(theme.id)) && w > 0 && h > 0
        ) {
            val keyTopY = stripTopY + stripH
            when {
                Themes.isWinterFrostThemeId(theme.id) -> {
                    winterFrostBackdropRenderer.draw(
                        c = c,
                        w = w,
                        h = h,
                        stripBottomY = keyTopY,
                        nowMs = frameAnimMs,
                        touchEnergy = frameTouchEnergy,
                    )
                }
                Themes.isNova2027ThemeId(theme.id) -> {
                    nova2027BackdropRenderer.draw(
                        c = c,
                        w = w,
                        h = h,
                        stripBottomY = keyTopY,
                        nowMs = frameAnimMs,
                        touchEnergy = frameTouchEnergy,
                        waveX = waveX,
                        waveY = waveY,
                        waveStartMs = waveStartMs,
                    )
                }
                Themes.isBangladeshVictoryThemeId(theme.id) -> {
                    victoryBackdropRenderer.draw(
                        c = c,
                        w = w,
                        h = h,
                        stripBottomY = keyTopY,
                        nowMs = frameAnimMs,
                        touchEnergy = frameTouchEnergy,
                    )
                }
                else -> {
                    festivalBackdropRenderer.draw(
                        c = c,
                        themeId = theme.id,
                        w = w,
                        h = h,
                        stripBottomY = keyTopY,
                        nowMs = frameAnimMs,
                        touchEnergy = frameTouchEnergy,
                    )
                }
            }
            if (!emoAnimator.privacyMode &&
                !EmoBrainHub.isRoamingOutside &&
                EmoBrainHub.isVictoryCheerActive(frameAnimMs)
            ) {
                drawVictoryCheerOverlay(c, w.toFloat(), keyTopY)
            }
            return
        }
        c.drawColor(bgC)
        if (w <= 0 || h <= 0) return

        val bmp = bgBitmap
        if (bmp != null && !bmp.isRecycled) {
            // center-crop
            val scale = max(w.toFloat() / bmp.width, h.toFloat() / bmp.height)
            val sw = w / scale
            val sh = h / scale
            val sx = (bmp.width - sw) / 2f
            val sy = (bmp.height - sh) / 2f
            srcRect.set(sx.toInt(), sy.toInt(), (sx + sw).toInt().coerceAtMost(bmp.width), (sy + sh).toInt().coerceAtMost(bmp.height))
            dstRect.set(0, 0, w, h)
            c.drawBitmap(bmp, srcRect, dstRect, bgPaint)
            if (dimPct > 0) {
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(0x000000, (dimPct / 100f * 255f).toInt())
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
                paint.alpha = 255
            }
            return
        }

        if (theme.bgTop != 0 && theme.bgBottom != 0) {
            if (bgShader == null || bgShaderH != h || (Themes.isEmoThemeId(theme.id) && emoBgForm != emoForm)) {
                bgShader = LinearGradient(0f, 0f, 0f, h.toFloat(), theme.bgTop, theme.bgBottom, Shader.TileMode.CLAMP)
                bgShaderH = h
                emoBgForm = emoForm
            }
            bgPaint.shader = bgShader
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
            bgPaint.shader = null
        }

        val keyTopY = stripTopY + stripH
        val sideInset = toolDrawer.sideRailInsetPx(w.toFloat())
        if (Themes.isEmoThemeId(theme.id) && h > keyTopY) {
            val padAreaH = h - keyTopY
            if (EmoBrainHub.isRoamingOutside) {
                // EMO যখন ফোনের স্ক্রিনে বের হয়ে থাকে, কিবোর্ডের ব্যাকগ্রাউন্ড পুরোপুরি পরিষ্কার ও ফাঁকা থাকে।
                // শুধু ওপরের strip-এ ছোট Recall আইকনটি থাকে।
                emoAnimator.brain.tick()
            } else {
                val nowMs = System.currentTimeMillis()
                emoAnimator.drawBackdrop(
                    canvas = c,
                    cx = sideInset + (w - sideInset) / 2f,
                    cy = keyTopY + padAreaH / 2f,
                    areaW = (w - sideInset).coerceAtLeast(40f * d),
                    areaH = padAreaH,
                    accentColor = accentC,
                    skin = emoSkin,
                    visualMode = emoVisualMode,
                    bodyState = EmoBrainHub.bodyState,
                    isVoiceListening = EmoBrainHub.isVoiceListening,
                    forcedMove = EmoBrainHub.activeForcedMove(nowMs),
                    forcedHdEye = EmoBrainHub.activeForcedHdEye(nowMs),
                    externalTapHopAtMs = EmoBrainHub.lastKeyboardHopAtMs,
                    externalPetWiggleAtMs = EmoBrainHub.lastKeyboardPetAtMs,
                    emoForm = emoForm,
                    forcedProp = EmoBrainHub.activeForcedProp(nowMs),
                    backdropScale = emoBackdropScale,
                )
            }
        }
    }

    private fun drawVictoryCheerOverlay(c: Canvas, w: Float, keyTopY: Float) {
        val remMs = (EmoBrainHub.victoryCheerUntilMs - frameAnimMs).coerceAtLeast(0L)
        if (remMs <= 0L) return
        val fadeAlpha = ((remMs.coerceAtMost(550L) / 550f) * 235f).toInt().coerceIn(20, 235)
        val speech = EmoBrainHub.victoryCheerSpeech.ifBlank { "${theme.emoji} ${theme.name}" }

        stripTextPaint.typeface = Typeface.DEFAULT_BOLD
        stripTextPaint.textSize = 11f * fontD
        stripTextPaint.textAlign = Paint.Align.LEFT
        val txtW = stripTextPaint.measureText(speech)
        val iconSlot = 18f * d
        val pillW = (iconSlot + txtW + 18f * d).coerceIn(90f * d, w * 0.68f)
        val pillH = 22f * d
        val rightEdge = w - 10f * d
        val topEdge = keyTopY + 6f * d
        victoryCheerBadgeRect.set(rightEdge - pillW, topEdge, rightEdge, topEdge + pillH)

        paint.style = Paint.Style.FILL
        paint.color = withAlpha(theme.bg, (fadeAlpha * 0.92f).toInt())
        c.drawRoundRect(victoryCheerBadgeRect, 11f * d, 11f * d, paint)

        strokePaint.color = withAlpha(theme.accent, fadeAlpha)
        strokePaint.strokeWidth = 1.15f * d
        c.drawRoundRect(victoryCheerBadgeRect, 11f * d, 11f * d, strokePaint)

        // Mini happy EMO visor emblem with festival-harmonized pulsing glow
        val pulse = 0.6f + 0.4f * sin((frameAnimMs % 900L) / 900f * (Math.PI.toFloat() * 2f))
        val emoCx = victoryCheerBadgeRect.left + 12f * d
        val emoCy = victoryCheerBadgeRect.centerY()
        paint.color = withAlpha(theme.hint, (fadeAlpha * 0.45f * pulse).toInt().coerceIn(20, 140))
        c.drawCircle(emoCx, emoCy, 8.2f * d, paint)
        paint.color = withAlpha(0x0A1518, fadeAlpha)
        c.drawRoundRect(
            emoCx - 6.2f * d,
            emoCy - 4.8f * d,
            emoCx + 6.2f * d,
            emoCy + 4.8f * d,
            3.2f * d,
            3.2f * d,
            paint,
        )
        // Joyful ^ ^ eyes
        strokePaint.color = withAlpha(theme.hint, fadeAlpha)
        strokePaint.strokeWidth = 1.3f * d
        c.drawLine(emoCx - 3.6f * d, emoCy + 0.5f * d, emoCx - 2.1f * d, emoCy - 1.3f * d, strokePaint)
        c.drawLine(emoCx - 2.1f * d, emoCy - 1.3f * d, emoCx - 0.8f * d, emoCy + 0.5f * d, strokePaint)
        c.drawLine(emoCx + 0.8f * d, emoCy + 0.5f * d, emoCx + 2.1f * d, emoCy - 1.3f * d, strokePaint)
        c.drawLine(emoCx + 2.1f * d, emoCy - 1.3f * d, emoCx + 3.6f * d, emoCy + 0.5f * d, strokePaint)

        val fm = stripTextPaint.fontMetrics
        val textY = victoryCheerBadgeRect.centerY() - (fm.ascent + fm.descent) / 2f
        val textX = emoCx + 10.5f * d
        val availTextW = (victoryCheerBadgeRect.right - 8f * d - textX).coerceAtLeast(16f * d)
        val clipped = TextUtils.ellipsize(speech, stripTextPaint, availTextW, TextUtils.TruncateAt.END).toString()
        stripTextPaint.color = withAlpha(theme.text, fadeAlpha)
        c.drawText(clipped, textX, textY, stripTextPaint)
    }

    private fun isStripPressed(hit: StripHit): Boolean {
        for (i in 0 until ptrs.size()) {
            val p = ptrs.valueAt(i)
            if (p.inStrip && p.stripHit == hit) return true
        }
        return false
    }

    private fun formatAfkStatusText(isBn: Boolean): String = when {
        afkErrorActive -> if (isBn) "রিট্রাই" else "Retry"
        afkActive && afkPresetLabel.isNotBlank() -> {
            val clean = afkPresetLabel.removePrefix("●").trim()
            if (clean.startsWith("Read") || clean.startsWith("পড়") ||
                clean.startsWith("Typ") || clean.startsWith("ভাব") ||
                clean.startsWith("Send") || clean.startsWith("পাঠ") ||
                clean.endsWith("s")
            ) clean else "ON"
        }
        afkActive -> "ON"
        else -> "OFF"
    }

    private fun drawAfkTogglePill(c: Canvas, isBn: Boolean) {
        if (afkToggleRect.isEmpty) return
        val pressed = isStripPressed(StripHit.AfkToggle)
        val afkOnEmerald = 0xFF22E58A.toInt()
        val afkErrorRed = 0xFFFF5252.toInt()
        paint.style = Paint.Style.FILL
        paint.color = when {
            pressed -> pressC
            afkErrorActive -> withAlpha(afkErrorRed, 58)
            afkActive -> withAlpha(afkOnEmerald, 48)
            else -> actionBgC
        }
        c.drawRoundRect(afkToggleRect, 11f * d, 11f * d, paint)

        strokePaint.color = when {
            afkErrorActive -> afkErrorRed
            afkActive -> afkOnEmerald
            else -> withAlpha(accentC, 130)
        }
        strokePaint.strokeWidth = if (afkActive || afkErrorActive) 1.35f * d else 1.0f * d
        c.drawRoundRect(afkToggleRect, 11f * d, 11f * d, strokePaint)

        val fgColor = when {
            afkErrorActive -> afkErrorRed
            afkActive -> afkOnEmerald
            else -> textC
        }
        val iconCx = afkToggleRect.left + 12f * d
        val iconCy = afkToggleRect.centerY()
        drawAutoReplyIcon(c, iconCx, iconCy, fgColor, 0.72f, active = afkActive)

        val label = formatAfkStatusText(isBn)
        val textRect = RectF(
            afkToggleRect.left + 19f * d,
            afkToggleRect.top,
            afkToggleRect.right - 2f * d,
            afkToggleRect.bottom
        )
        drawFittedPillText(
            c = c,
            text = label,
            rect = textRect,
            color = fgColor,
            bold = true,
            preferredSp = 10.5f
        )
    }

    internal fun activeCoachMessageForStrip(nowMs: Long = System.currentTimeMillis()): EmoKeyboardCoachHub.EmoCoachMessage? {
        if (noteEditMode || secretMode || aiReplyMode || composing.isNotEmpty()) return null
        val msg = EmoKeyboardCoachHub.currentMessage(nowMs) ?: return null
        if (!EmoKeyboardCoachHub.isKeyboardStripEligible(msg, context)) return null
        if (emoAnimator.privacyMode && msg.id != "privacy_shield") return null
        return msg
    }

    private fun coachSignature(msg: EmoKeyboardCoachHub.EmoCoachMessage?): String =
        if (msg == null) "" else "${msg.id}:${msg.severity}:${msg.fixAction}:${msg.fixLabelBanglish.orEmpty()}:${showStripEmoRecall()}"

    private fun coachSeverityColor(severity: EmoKeyboardCoachHub.CoachSeverity): Int = when (severity) {
        EmoKeyboardCoachHub.CoachSeverity.LIMIT_EXHAUSTED -> 0xFFFF9800.toInt()
        EmoKeyboardCoachHub.CoachSeverity.ERROR -> 0xFFFF4D6D.toInt()
        EmoKeyboardCoachHub.CoachSeverity.MISSING_SETTING -> 0xFFFFB300.toInt()
        EmoKeyboardCoachHub.CoachSeverity.THINKING -> 0xFF38E8FF.toInt()
        EmoKeyboardCoachHub.CoachSeverity.COACHING_TIP -> 0xFF00E676.toInt()
        EmoKeyboardCoachHub.CoachSeverity.READY -> 0xFF4CAF50.toInt()
    }

    private fun drawStrip(c: Canvas) {
        val coachNowMs = System.currentTimeMillis()
        val activeCoach = activeCoachMessageForStrip(coachNowMs)
        if (width > 0 && (stripDirty || coachSignature(activeCoach) != lastCoachStripSig)) {
            updateStripRects()
        }

        val sTop = stripTopY
        if (secretMode) {
            paint.style = Paint.Style.FILL
            paint.color = withAlpha(accentC, 38)
            c.drawRect(0f, sTop, width.toFloat(), sTop + stripH, paint)
        }

        // Strip-এর নিচে সূক্ষ্ম separator
        paint.style = Paint.Style.FILL
        paint.color = shadowC
        paint.alpha = 55
        c.drawRect(0f, sTop + stripH - 1f * d, width.toFloat(), sTop + stripH, paint)
        paint.alpha = 255

        val isBn = AppLocale.isBangla(context)
        if (!expandToggleRect.isEmpty) {
            toolDrawer.drawChevronToggle(
                c = c,
                rect = expandToggleRect,
                expanded = toolDrawer.expanded,
                palette = drawerPalette(),
                pressed = isStripPressed(StripHit.ExpandToggle),
                hasUnreadBadge = WebFeedRepository.hasUnread.value,
            )
        }
        // ১) Composing Badge (বা inline Note Edit preview pill)
        if (!composingRect.isEmpty && (composing.isNotEmpty() || noteEditMode)) {
            val pressed = isStripPressed(StripHit.Composing)
            paint.style = Paint.Style.FILL
            paint.color = if (pressed) pressC else badgeBgC
            c.drawRoundRect(composingRect, pillRadius, pillRadius, paint)

            strokePaint.color = badgeStrokeC
            strokePaint.strokeWidth = 1.1f * d
            c.drawRoundRect(composingRect, pillRadius, pillRadius, strokePaint)

            drawFittedPillText(
                c = c,
                text = composing.ifEmpty { if (isBn) "✏️ নোট লিখুন" else "✏️ Write note" },
                rect = composingRect,
                color = if (pressed) textC else badgeTextC,
                bold = true,
                preferredSp = 15f
            )
        }

        if (noteEditMode) {
            if (!noteCancelRect.isEmpty) {
                val pressed = isStripPressed(StripHit.NoteCancel)
                paint.style = Paint.Style.FILL
                paint.color = if (pressed) pressC else actionBgC
                c.drawRoundRect(noteCancelRect, pillRadius, pillRadius, paint)

                strokePaint.color = pillStrokeC
                strokePaint.strokeWidth = 0.9f * d
                c.drawRoundRect(noteCancelRect, pillRadius, pillRadius, strokePaint)

                drawFittedPillText(
                    c = c,
                    text = if (isBn) "✕ বাতিল" else "✕ Cancel",
                    rect = noteCancelRect,
                    color = textC,
                    bold = true,
                    preferredSp = 12.5f
                )
            }
            if (!noteSaveRect.isEmpty) {
                val pressed = isStripPressed(StripHit.NoteSave)
                paint.style = Paint.Style.FILL
                paint.color = if (pressed) pressC else accentC
                c.drawRoundRect(noteSaveRect, pillRadius, pillRadius, paint)

                drawFittedPillText(
                    c = c,
                    text = if (isBn) "✓ সেভ" else "✓ Save",
                    rect = noteSaveRect,
                    color = theme.onAccent,
                    bold = true,
                    preferredSp = 12.5f
                )
            }
            return
        }

        if (secretMode && !noteEditMode) {
            if (!secretContactRect.isEmpty) {
                val pressed = isStripPressed(StripHit.SecretContact)
                paint.style = Paint.Style.FILL
                paint.color = if (pressed) pressC else badgeBgC
                c.drawRoundRect(secretContactRect, pillRadius, pillRadius, paint)

                strokePaint.color = badgeStrokeC
                strokePaint.strokeWidth = 1.1f * d
                c.drawRoundRect(secretContactRect, pillRadius, pillRadius, strokePaint)

                val targetLabel = secretContact?.takeIf { it.isNotBlank() }
                val isOpen = targetLabel == null || targetLabel == SecretCipher.OPEN_SENDER_LABEL
                val pillText = if (isOpen) {
                    if (isBn) "🔓 Open (পিন ছাড়া) ▾ (লিখে Enter চাপুন)"
                    else "🔓 Open (No PIN) ▾ (Type & press Enter)"
                } else {
                    if (isBn) "🔐 প্রাপক: $targetLabel ▾ (লিখে Enter চাপুন)"
                    else "🔐 To: $targetLabel ▾ (Type & press Enter)"
                }
                drawFittedPillText(
                    c = c,
                    text = pillText,
                    rect = secretContactRect,
                    color = if (pressed) textC else badgeTextC,
                    bold = true,
                    preferredSp = 13f
                )
            }
            if (!secretCancelRect.isEmpty) {
                val pressed = isStripPressed(StripHit.SecretCancel)
                paint.style = Paint.Style.FILL
                paint.color = if (pressed) pressC else actionBgC
                c.drawRoundRect(secretCancelRect, pillRadius, pillRadius, paint)

                strokePaint.color = pillStrokeC
                strokePaint.strokeWidth = 0.9f * d
                c.drawRoundRect(secretCancelRect, pillRadius, pillRadius, strokePaint)

                drawFittedPillText(
                    c = c,
                    text = if (composing.isEmpty()) {
                        if (isBn) "✕ বন্ধ" else "✕ Exit"
                    } else "✕",
                    rect = secretCancelRect,
                    color = textC,
                    bold = true,
                    preferredSp = 12.5f
                )
            }
            return
        }

        // ১.৫) AI Reply Suggestion Strip মোড
        if (aiReplyMode && composing.isEmpty()) {
            if (!aiReplyStatusRect.isEmpty) {
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(accentC, 34)
                c.drawRoundRect(aiReplyStatusRect, pillRadius, pillRadius, paint)
                strokePaint.color = accentC
                strokePaint.strokeWidth = 1.0f * d
                c.drawRoundRect(aiReplyStatusRect, pillRadius, pillRadius, strokePaint)
                drawFittedPillText(
                    c = c,
                    text = aiReplyStatusText?.takeIf { it.isNotBlank() }
                        ?: if (isBn) "✨ EMO উত্তর তৈরি করছে…" else "✨ EMO thinking of replies…",
                    rect = aiReplyStatusRect,
                    color = accentC,
                    bold = true,
                    preferredSp = 12.5f
                )
            }
            for (i in aiReplyChoiceRects.indices) {
                if (i >= aiReplies.size) break
                val r = aiReplyChoiceRects[i]
                val pressed = isStripPressed(StripHit.AiChoice(i))
                paint.style = Paint.Style.FILL
                paint.color = if (pressed) pressC else badgeBgC
                c.drawRoundRect(r, pillRadius, pillRadius, paint)
                strokePaint.color = accentC
                strokePaint.strokeWidth = 1.0f * d
                c.drawRoundRect(r, pillRadius, pillRadius, strokePaint)
                drawFittedPillText(
                    c = c,
                    text = aiReplies[i],
                    rect = r,
                    color = badgeTextC,
                    bold = false,
                    preferredSp = 12.5f
                )
            }
            if (!aiReplyCancelRect.isEmpty) {
                val pressed = isStripPressed(StripHit.AiReplyCancel)
                paint.style = Paint.Style.FILL
                paint.color = if (pressed) pressC else actionBgC
                c.drawRoundRect(aiReplyCancelRect, pillRadius, pillRadius, paint)
                strokePaint.color = pillStrokeC
                strokePaint.strokeWidth = 0.8f * d
                c.drawRoundRect(aiReplyCancelRect, pillRadius, pillRadius, strokePaint)
                drawFittedPillText(c, "✕", aiReplyCancelRect, textC, bold = true, preferredSp = 12.5f)
            }
            return
        }

        // ১.৭) EMO Live Coach Subtitle Ticker + Tap-to-Fix Banner
        if (activeCoach != null && !coachBannerRect.isEmpty) {
            drawAfkTogglePill(c, isBn)
            drawCoachStripBanner(c, activeCoach, coachNowMs, isBn)
            if (!emoRecallRect.isEmpty) {
                val pressed = isStripPressed(StripHit.EmoRecall)
                paint.style = Paint.Style.FILL
                paint.color = if (pressed) pressC else withAlpha(accentC, 46)
                c.drawRoundRect(emoRecallRect, 11f * d, 11f * d, paint)
                strokePaint.color = withAlpha(accentC, 185)
                strokePaint.strokeWidth = 1.15f * d
                c.drawRoundRect(emoRecallRect, 11f * d, 11f * d, strokePaint)
                drawEmoRecallIcon(c, emoRecallRect.centerX(), emoRecallRect.centerY(), accentC)
            }
            return
        }

        // ২) Quick Action Shortcut Pills (Idle মোডে)
        for ((action, rect) in quickActionRects) {
            val pressed = isStripPressed(StripHit.Action(action))
            val isActiveMode = (action == QuickAction.TEXT_EDIT && panelMode == PanelMode.TEXT_EDIT) ||
                (action == QuickAction.NUMPAD && panelMode == PanelMode.NUMBER_PAD) ||
                (action == QuickAction.AUTO_REPLY && afkActive)
            paint.style = Paint.Style.FILL
            paint.color = when {
                pressed -> pressC
                isActiveMode -> badgeBgC
                else -> actionBgC
            }
            c.drawRoundRect(rect, 11f * d, 11f * d, paint)
            if (isActiveMode) {
                strokePaint.color = accentC
                strokePaint.strokeWidth = 1.25f * d
                c.drawRoundRect(rect, 11f * d, 11f * d, strokePaint)
            }

            val cx = rect.centerX()
            val cy = rect.centerY()
            val fg = if (isActiveMode || action == QuickAction.ASSISTANT || action == QuickAction.SECRET) accentC else textC
            val stripScale = (0.78f * keyIconScale).coerceIn(0.65f, 1.0f)
            when (action) {
                QuickAction.EMOJI -> drawEmojiIcon(c, cx, cy, fg, stripScale)
                QuickAction.NOTEPAD -> drawNotepadIcon(c, cx, cy, fg, stripScale)
                QuickAction.TEXT_EDIT -> drawTextEditIcon(c, cx, cy, fg, stripScale)
                QuickAction.NUMPAD -> drawNumPadIcon(c, cx, cy, fg, stripScale)
                QuickAction.TRANSLATE -> drawTranslateIcon(c, cx, cy, fg, stripScale)
                QuickAction.VOICE -> drawMicIcon(c, cx, cy, fg, stripScale)
                QuickAction.ASSISTANT -> drawAssistantIcon(c, cx, cy, fg, stripScale)
                QuickAction.SECRET -> drawLockIcon(c, cx, cy, fg, stripScale)
                QuickAction.AI_THEME -> drawAiThemeIcon(c, cx, cy, fg, stripScale)
                QuickAction.AUTO_REPLY -> drawAutoReplyIcon(c, cx, cy, fg, stripScale, active = afkActive)
            }
        }

        // ২.৫) ✨ AI Reply Pill + One-Tap AFK Pill (Idle মোডে)
        if (!aiReplyBtnRect.isEmpty) {
            val pressed = isStripPressed(StripHit.AiReplyBtn)
            paint.style = Paint.Style.FILL
            paint.color = if (pressed) pressC else badgeBgC
            c.drawRoundRect(aiReplyBtnRect, 11f * d, 11f * d, paint)
            strokePaint.color = withAlpha(accentC, 190)
            strokePaint.strokeWidth = 1.0f * d
            c.drawRoundRect(aiReplyBtnRect, 11f * d, 11f * d, strokePaint)
            drawFittedPillText(
                c = c,
                text = "✨AI",
                rect = aiReplyBtnRect,
                color = accentC,
                bold = true,
                preferredSp = 11.5f
            )
        }

        drawAfkTogglePill(c, isBn)

        // ৩) Suggestion Word Pills
        for (i in suggestionRects.indices) {
            if (i >= suggestions.size) break
            val rect = suggestionRects[i]
            val word = suggestions[i]
            val isFixHighlight = highlightedTypoFixWord != null && word == highlightedTypoFixWord
            val pressed = isStripPressed(StripHit.Word(i))

            paint.style = Paint.Style.FILL
            if (!pressed) {
                paint.color = shadowC
                paint.alpha = 70
                c.drawRoundRect(
                    rect.left, rect.top + 1.1f * d, rect.right, rect.bottom + 1.1f * d,
                    pillRadius, pillRadius, paint
                )
                paint.alpha = 255
            }
            paint.color = when {
                pressed -> pressC
                isFixHighlight -> badgeBgC
                else -> pillC
            }
            c.drawRoundRect(rect, pillRadius, pillRadius, paint)

            strokePaint.color = if (isFixHighlight) accentC else pillStrokeC
            strokePaint.strokeWidth = if (isFixHighlight) 1.1f * d else 0.8f * d
            c.drawRoundRect(rect, pillRadius, pillRadius, strokePaint)

            drawFittedPillText(
                c = c,
                text = if (isFixHighlight) "✓ $word" else word,
                rect = rect,
                color = if (isFixHighlight) badgeTextC else textC,
                bold = isFixHighlight,
                preferredSp = 14.5f
            )
        }

        // ৪) Compact EMO Return Icon Pill (যখন EMO স্ক্রিনে বাইরে থাকে)
        if (!emoRecallRect.isEmpty) {
            val pressed = isStripPressed(StripHit.EmoRecall)
            paint.style = Paint.Style.FILL
            paint.color = if (pressed) pressC else withAlpha(accentC, 46)
            c.drawRoundRect(emoRecallRect, 11f * d, 11f * d, paint)

            strokePaint.color = withAlpha(accentC, 185)
            strokePaint.strokeWidth = 1.15f * d
            c.drawRoundRect(emoRecallRect, 11f * d, 11f * d, strokePaint)

            drawEmoRecallIcon(c, emoRecallRect.centerX(), emoRecallRect.centerY(), accentC)
        }
    }

    private fun drawFittedPillText(
        c: Canvas,
        text: String,
        rect: RectF,
        color: Int,
        bold: Boolean,
        preferredSp: Float
    ) {
        val availW = (rect.width() - 12f * d).coerceAtLeast(8f * d)
        stripTextPaint.color = color
        stripTextPaint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        stripTextPaint.textAlign = Paint.Align.CENTER

        var size = preferredSp * fontD
        val minSize = 11.5f * fontD
        stripTextPaint.textSize = size
        while (size > minSize && stripTextPaint.measureText(text) > availW) {
            size -= 1f * d
            stripTextPaint.textSize = size
        }

        val label = TextUtils.ellipsize(text, stripTextPaint, availW, TextUtils.TruncateAt.END).toString()
        val fm = stripTextPaint.fontMetrics
        val y = rect.centerY() - (fm.ascent + fm.descent) / 2f
        c.drawText(label, rect.centerX(), y, stripTextPaint)
    }

    private fun drawCoachStripBanner(
        c: Canvas,
        msg: EmoKeyboardCoachHub.EmoCoachMessage,
        nowMs: Long,
        isBn: Boolean,
    ) {
        val sevColor = coachSeverityColor(msg.severity)
        val bannerPressed = isStripPressed(StripHit.CoachFix)

        // Left scrolling subtitle ticker pill
        paint.style = Paint.Style.FILL
        paint.color = if (bannerPressed) pressC else mixColor(badgeBgC, sevColor, 0.16f)
        c.drawRoundRect(coachBannerRect, pillRadius, pillRadius, paint)
        strokePaint.color = withAlpha(sevColor, 200)
        strokePaint.strokeWidth = 1.15f * d
        c.drawRoundRect(coachBannerRect, pillRadius, pillRadius, strokePaint)

        // Pulsing status dot + short board chip
        val pulse = 0.55f + 0.45f * kotlin.math.sin(((nowMs % 2000L) / 2000f) * (Math.PI.toFloat() * 2f))
        val dotR = 3.5f * d
        val dotX = coachBannerRect.left + 10f * d
        val dotY = coachBannerRect.centerY()
        paint.color = withAlpha(sevColor, (150 + (pulse * 105).toInt()).coerceIn(120, 255))
        c.drawCircle(dotX, dotY, dotR, paint)

        stripTextPaint.color = sevColor
        stripTextPaint.typeface = Typeface.DEFAULT_BOLD
        stripTextPaint.textAlign = Paint.Align.LEFT
        stripTextPaint.textSize = 11f * fontD
        val tagText = msg.boardTitle
        val tagW = stripTextPaint.measureText(tagText)
        val tagX = dotX + dotR + 5f * d
        val tagFm = stripTextPaint.fontMetrics
        c.drawText(tagText, tagX, dotY - (tagFm.ascent + tagFm.descent) / 2f, stripTextPaint)

        // Smooth marquee scrolling subtitle inside clipped area
        val scrollLeft = tagX + tagW + 7f * d
        val scrollRight = (coachBannerRect.right - 8f * d).coerceAtLeast(scrollLeft + 12f * d)
        val availTickerW = (scrollRight - scrollLeft).coerceAtLeast(12f * d)
        val subtitle = msg.resolvedSubtitle(isBn, nowMs)

        stripTextPaint.color = badgeTextC
        stripTextPaint.typeface = Typeface.DEFAULT
        stripTextPaint.textSize = 12.2f * fontD
        val textW = stripTextPaint.measureText(subtitle)
        val fm = stripTextPaint.fontMetrics
        val baseline = dotY - (fm.ascent + fm.descent) / 2f

        c.save()
        c.clipRect(scrollLeft, coachBannerRect.top + 2f * d, scrollRight, coachBannerRect.bottom - 2f * d)
        if (textW <= availTickerW) {
            c.drawText(subtitle, scrollLeft, baseline, stripTextPaint)
        } else {
            val gapPx = 38f * d
            val loopDist = textW + gapPx
            val elapsedMs = (nowMs - msg.createdAtMs).coerceAtLeast(0L)
            val pauseMs = 900L
            val speedPxPerSec = 40f * d
            val scrollOffset = if (elapsedMs <= pauseMs) {
                0f
            } else {
                (((elapsedMs - pauseMs) / 1000f) * speedPxPerSec) % loopDist
            }
            val drawX = scrollLeft - scrollOffset
            c.drawText(subtitle, drawX, baseline, stripTextPaint)
            if (drawX + loopDist < scrollRight) {
                c.drawText(subtitle, drawX + loopDist, baseline, stripTextPaint)
            }
        }
        c.restore()

        // Tap-to-Fix pill
        val fixLabel = msg.resolvedFixLabel(isBn)
        if (!coachFixRect.isEmpty && !fixLabel.isNullOrBlank()) {
            paint.style = Paint.Style.FILL
            paint.color = if (bannerPressed) pressC else sevColor
            c.drawRoundRect(coachFixRect, pillRadius, pillRadius, paint)
            drawFittedPillText(
                c = c,
                text = fixLabel,
                rect = coachFixRect,
                color = 0xFF0A0F18.toInt(),
                bold = true,
                preferredSp = 11.5f,
            )
        }

        // Dismiss pill
        if (!coachDismissRect.isEmpty) {
            val disPressed = isStripPressed(StripHit.CoachDismiss)
            paint.style = Paint.Style.FILL
            paint.color = if (disPressed) pressC else actionBgC
            c.drawRoundRect(coachDismissRect, pillRadius, pillRadius, paint)
            strokePaint.color = pillStrokeC
            strokePaint.strokeWidth = 0.8f * d
            c.drawRoundRect(coachDismissRect, pillRadius, pillRadius, strokePaint)
            drawFittedPillText(c, "✕", coachDismissRect, textC, bold = true, preferredSp = 12f)
        }
    }

    private fun isPressed(b: Box): Boolean {
        for (i in 0 until ptrs.size()) if (ptrs.valueAt(i).box === b) return true
        return false
    }

    private fun displayLabel(k: Key): String =
        if (k.type == KeyType.CHAR && shift != SHIFT_OFF) (k.shiftLabel ?: k.label.uppercase()) else k.label

    private fun drawKey(c: Canvas, b: Box) {
        val k = b.key
        if (k.type == KeyType.SPACER) {
            if (k.label.isNotEmpty()) {
                drawCentered(c, k.label, b.rect.centerX(), b.rect.centerY(), b.rect.height() * 0.30f, hintC)
            }
            return
        }

        val pressed = isPressed(b)
        val isEnter = k.type == KeyType.ENTER
        val shiftActive = k.type == KeyType.SHIFT && shift != SHIFT_OFF
        val selectActive = k.type == KeyType.EDIT_SELECT && textSelectActive
        val isPrimaryEditCard = k.type == KeyType.EDIT_LEFT || k.type == KeyType.EDIT_RIGHT ||
            k.type == KeyType.EDIT_UP || k.type == KeyType.EDIT_DOWN ||
            k.type == KeyType.EDIT_SELECT_ALL || k.type == KeyType.EDIT_COPY ||
            k.type == KeyType.EDIT_PASTE || k.type == KeyType.EDIT_HOME ||
            k.type == KeyType.EDIT_END
        val functional = !(k.type == KeyType.CHAR || k.type == KeyType.SPACE || k.type == KeyType.SNIPPET || isPrimaryEditCard)

        val fill = when {
            pressed -> pressC
            isEnter || shiftActive || selectActive -> accentC
            functional -> fnC
            else -> keyC
        }

        drawKeyBody(c, b, fill, pressed, functional, isEnter || shiftActive || selectActive)

        val cx = b.rect.centerX()
        val cy = b.rect.centerY()
        val rh = b.rect.height()
        val rw = b.rect.width()
        val onAccent = isEnter || shiftActive || selectActive
        val fg = if (onAccent) theme.onAccent else textC

        when (k.type) {
            KeyType.SHIFT -> drawShiftIcon(c, cx, cy, fg, shift != SHIFT_OFF, shift == SHIFT_CAPS, keyIconScale)
            KeyType.DELETE -> drawBackspaceIcon(c, cx, cy, fg, keyIconScale)
            KeyType.ENTER -> {
                val el = enterLabel
                when {
                    el == null -> drawEnterIcon(c, cx, cy, fg, keyIconScale)
                    el == "SEARCH" -> drawSearchIcon(c, cx, cy, fg, keyIconScale)
                    else -> drawCentered(c, el, cx, cy, rh * 0.32f * keyLabelScale, fg)
                }
            }
            KeyType.SPACE -> {
                if (panelMode == PanelMode.NUMBER_PAD) {
                    drawSpacebarIcon(c, cx, cy, hintC, keyIconScale)
                } else {
                    val maxW = (rw - 10f * d).coerceAtLeast(12f * d)
                    var size = min(rh * 0.30f * keyLabelScale, 14f * d * keyLabelScale)
                    val minSize = 9.5f * d
                    textPaint.textSize = size
                    while (size > minSize && textPaint.measureText(spaceLabel) > maxW) {
                        size -= 0.5f * d
                        textPaint.textSize = size
                    }
                    drawCentered(c, spaceLabel, cx, cy, size, hintC)
                }
            }
            KeyType.EDIT_LEFT -> drawEditChevronIcon(c, cx, cy, fg, dir = 0, scale = keyIconScale)
            KeyType.EDIT_RIGHT -> drawEditChevronIcon(c, cx, cy, fg, dir = 1, scale = keyIconScale)
            KeyType.EDIT_UP -> drawEditChevronIcon(c, cx, cy, fg, dir = 2, scale = keyIconScale)
            KeyType.EDIT_DOWN -> drawEditChevronIcon(c, cx, cy, fg, dir = 3, scale = keyIconScale)
            KeyType.EDIT_HOME -> drawEditLineEndIcon(c, cx, cy, fg, toStart = true, scale = keyIconScale)
            KeyType.EDIT_END -> drawEditLineEndIcon(c, cx, cy, fg, toStart = false, scale = keyIconScale)
            KeyType.EDIT_SELECT,
            KeyType.EDIT_SELECT_ALL,
            KeyType.EDIT_COPY,
            KeyType.EDIT_PASTE -> {
                val maxW = (rw - 10f * d).coerceAtLeast(12f * d)
                var size = min(rh * 0.33f * keyLabelScale, 15.5f * d * keyLabelScale)
                val minSize = 10.5f * d
                textPaint.textSize = size
                while (size > minSize && textPaint.measureText(k.label) > maxW) {
                    size -= 0.5f * d
                    textPaint.textSize = size
                }
                drawCentered(c, k.label, cx, cy, size, fg)
            }
            KeyType.NUMPAD_TOGGLE_DIGITS -> {
                val maxW = (rw - 8f * d).coerceAtLeast(10f * d)
                var size = min(rh * 0.33f * keyLabelScale, 15.5f * d * keyLabelScale)
                val minSize = 10f * d
                textPaint.textSize = size
                while (size > minSize && textPaint.measureText(k.label) > maxW) {
                    size -= 0.5f * d
                    textPaint.textSize = size
                }
                drawCentered(c, k.label, cx, cy, size, fg)
            }
            KeyType.CHAR -> {
                val label = displayLabel(k)
                // Shift চালু থাকলে শিফট-অক্ষর নিজেই বড় করে দেখানো হয়, তাই হিন্ট লুকাই (Ridmik-এর মতো)
                val alt = if (shift != SHIFT_OFF && k.shiftLabel != null) k.extras.firstOrNull() else k.alt
                val maxW = (rw - 5.5f * d).coerceAtLeast(8f * d)
                if (alt != null) {
                    val maxHintW = (rw * 0.48f).coerceAtLeast(6f * d)
                    var hintSize = min(rh * 0.22f * keyLabelScale, rw * 0.27f * keyLabelScale)
                    val minHintSize = 6.5f * d
                    textPaint.textSize = hintSize
                    while (hintSize > minHintSize && textPaint.measureText(alt) > maxHintW) {
                        hintSize -= 0.5f * d
                        textPaint.textSize = hintSize
                    }
                    textPaint.color = hintC
                    textPaint.textAlign = Paint.Align.RIGHT
                    val hfm = textPaint.fontMetrics
                    c.drawText(alt, b.rect.right - 3.2f * d, b.rect.top + 2.2f * d - hfm.ascent, textPaint)

                    var mainSize = min(rh * 0.43f * keyLabelScale, rw * 0.62f * keyLabelScale)
                    val minMainSize = 10.5f * d
                    textPaint.textSize = mainSize
                    while (mainSize > minMainSize && textPaint.measureText(label) > maxW) {
                        mainSize -= 0.6f * d
                        textPaint.textSize = mainSize
                    }
                    drawCentered(c, label, cx, cy + rh * 0.11f, mainSize, textC)
                } else {
                    var mainSize = min(rh * 0.46f * keyLabelScale, rw * 0.66f * keyLabelScale)
                    val minMainSize = 10.5f * d
                    textPaint.textSize = mainSize
                    while (mainSize > minMainSize && textPaint.measureText(label) > maxW) {
                        mainSize -= 0.6f * d
                        textPaint.textSize = mainSize
                    }
                    drawCentered(c, label, cx, cy, mainSize, textC)
                }
            }
            KeyType.LANG -> drawGlobeIcon(c, cx, cy, textC, keyIconScale)
            KeyType.EMOJI -> drawEmojiIcon(c, cx, cy, textC, keyIconScale)
            KeyType.NOTEPAD -> drawNotepadIcon(c, cx, cy, textC, keyIconScale)
            KeyType.MIC -> drawMicIcon(c, cx, cy, textC, keyIconScale)
            KeyType.ASSISTANT -> drawAssistantIcon(c, cx, cy, accentC, keyIconScale)
            KeyType.SECRET -> drawLockIcon(c, cx, cy, accentC, keyIconScale)
            else -> drawCentered(c, k.label, cx, cy, rh * 0.30f * keyLabelScale, textC)
        }
    }

    // ---------------- theme-aware key body ----------------

    private fun drawKeyBody(c: Canvas, b: Box, fill: Int, pressed: Boolean, functional: Boolean, onAccent: Boolean) {
        val t = theme
        val rect = b.rect
        val r = radius
        paint.style = Paint.Style.FILL

        when (t.style) {
            KeyStyle.PIXEL -> drawPixelKey(c, rect, fill, pressed)
            KeyStyle.BLOCK -> drawBlockKey(c, b, fill, pressed, functional, onAccent)
            KeyStyle.TILE -> drawTileKey(c, b, fill, pressed, functional, onAccent)
            KeyStyle.THREED -> draw3DKey(c, rect, fill, pressed, onAccent)
            KeyStyle.TRANSPARENT -> drawTransparentKey(c, rect, fill, pressed, onAccent)
            KeyStyle.NEON -> {
                val glowA = if (pressed) 165 else 75
                val col = if (onAccent) accentC else if (borderC != 0) borderC else t.border
                if (col != 0) {
                    strokePaint.color = withAlpha(col, glowA)
                    strokePaint.strokeWidth = (t.borderDp + 3.4f) * d
                    c.drawRoundRect(rect, r, r, strokePaint)
                }
                paint.color = fill
                c.drawRoundRect(rect, r, r, paint)
                if (col != 0 && t.borderDp > 0f) {
                    strokePaint.color = col
                    strokePaint.strokeWidth = max(1f, t.borderDp) * d
                    c.drawRoundRect(rect, r, r, strokePaint)
                }
            }
            KeyStyle.GLASS -> {
                if (!pressed && t.shadowDp > 0f) {
                    paint.color = withAlpha(shadowC, 90)
                    c.drawRoundRect(
                        rect.left, rect.top + t.shadowDp * d, rect.right, rect.bottom + t.shadowDp * d,
                        r, r, paint
                    )
                }
                paint.color = fill
                c.drawRoundRect(rect, r, r, paint)
                // Soft upper frosted specular sheen
                if (!pressed && !onAccent) {
                    paint.color = withAlpha(0xFFFFFF, 26)
                    c.drawRoundRect(
                        rect.left + 1.2f * d,
                        rect.top + 1.0f * d,
                        rect.right - 1.2f * d,
                        rect.top + (rect.height() * 0.42f),
                        r * 0.8f,
                        r * 0.8f,
                        paint
                    )
                }
                if (t.borderDp > 0f && borderC != 0) {
                    val half = t.borderDp * d / 2f
                    innerRect.set(rect.left + half, rect.top + half, rect.right - half, rect.bottom - half)
                    strokePaint.color = borderC
                    strokePaint.strokeWidth = t.borderDp * d
                    c.drawRoundRect(innerRect, r, r, strokePaint)
                }
            }
            else -> {
                // FLAT / GRADIENT
                if (!pressed && t.shadowDp > 0f) {
                    paint.color = shadowC
                    c.drawRoundRect(
                        rect.left, rect.top + t.shadowDp * d, rect.right, rect.bottom + t.shadowDp * d,
                        r, r, paint
                    )
                }
                if (t.style == KeyStyle.GRADIENT && t.keyTop != 0 && !pressed && !functional && !onAccent) {
                    paint.shader = LinearGradient(
                        rect.left, rect.top, rect.left, rect.bottom,
                        t.keyTop, t.keyBottom, Shader.TileMode.CLAMP
                    )
                    paint.color = 0xFFFFFFFF.toInt()
                    c.drawRoundRect(rect, r, r, paint)
                    paint.shader = null
                } else {
                    paint.color = fill
                    c.drawRoundRect(rect, r, r, paint)
                }
                if (t.borderDp > 0f && borderC != 0) {
                    val half = t.borderDp * d / 2f
                    innerRect.set(rect.left + half, rect.top + half, rect.right - half, rect.bottom - half)
                    strokePaint.color = borderC
                    strokePaint.strokeWidth = t.borderDp * d
                    c.drawRoundRect(innerRect, r, r, strokePaint)
                }
            }
        }
        activeAiSpec?.let { aiSpec ->
            drawAiDimensionOverlay(c, rect, fill, pressed, onAccent, aiSpec)
        }
    }

    private fun drawAiDimensionOverlay(
        c: Canvas,
        rect: RectF,
        fill: Int,
        pressed: Boolean,
        onAccent: Boolean,
        aiSpec: AiGeneratedTheme,
    ) {
        paint.style = Paint.Style.FILL
        strokePaint.style = Paint.Style.STROKE
        val proc = aiSpec.procedural
        val mode = proc.dimensionMode
        val r = radius
        val secCol = aiSpec.wallpaper.secondaryHex
        val cx = rect.centerX()
        val cy = rect.centerY()
        val phase = (frameAnimMs / 1000.0 * proc.keyShimmerSpeed.coerceIn(0f, 2.5f)).toFloat()
        val waveGlow = shockwaveGlowAt(cx, cy, frameAnimMs, proc.reactiveShockwaveStrength)

        when (mode) {
            ThemeDimensionMode.DIM_2D -> {
                if (waveGlow > 0.04f) {
                    strokePaint.color = withAlpha(accentC, (waveGlow * 170f).toInt().coerceIn(0, 210))
                    strokePaint.strokeWidth = (1.3f + waveGlow * 1.4f) * d
                    c.drawRoundRect(rect, r, r, strokePaint)
                }
            }
            ThemeDimensionMode.DIM_3D -> {
                if (theme.style != KeyStyle.THREED) {
                    val depth = (if (pressed) 1.0f else 2.6f) * d
                    val skirt = mixColor(fill, 0xFF000000.toInt(), 0.50f)
                    paint.color = withAlpha(skirt, 155)
                    c.drawRoundRect(rect.left + 0.5f * d, rect.bottom - 1.2f * d, rect.right - 0.5f * d, rect.bottom + depth, r, r, paint)
                    paint.color = withAlpha(0xFFFFFF, if (onAccent) 55 else 34)
                    c.drawRoundRect(rect.left + 2f * d, rect.top + 0.8f * d, rect.right - 2f * d, rect.top + 2.6f * d, r * 0.5f, r * 0.5f, paint)
                }
                if (waveGlow > 0.04f) {
                    strokePaint.color = withAlpha(accentC, (waveGlow * 160f).toInt().coerceIn(0, 200))
                    strokePaint.strokeWidth = 1.4f * d
                    c.drawRoundRect(rect, r, r, strokePaint)
                }
            }
            ThemeDimensionMode.DIM_4D -> {
                // Raised 3D depth lip + continuous spatial wave shimmer + typing shockwave flare
                if (theme.style != KeyStyle.THREED) {
                    val depth = (if (pressed) 0.9f else 2.4f) * d
                    paint.color = withAlpha(mixColor(fill, 0xFF000000.toInt(), 0.45f), 145)
                    c.drawRoundRect(rect.left + 0.6f * d, rect.bottom - 1f * d, rect.right - 0.6f * d, rect.bottom + depth, r, r, paint)
                }
                val shimmerWave = 0.5f + 0.5f * sin(phase * 1.8f - cx * 0.011f - cy * 0.008f)
                val dynCol = mixColor(accentC, secCol, shimmerWave)
                val auraAlpha = ((34f + shimmerWave * 52f + waveGlow * 145f) * (0.45f + proc.keyGlowSpread * 0.65f))
                    .toInt().coerceIn(18, 225)
                strokePaint.color = withAlpha(dynCol, auraAlpha)
                strokePaint.strokeWidth = (1.6f + proc.keyGlowSpread * 2.2f + waveGlow * 1.8f) * d
                c.drawRoundRect(rect, r, r, strokePaint)

                // Inner specular crest + kinetic wave bloom
                paint.color = withAlpha(dynCol, ((14f + shimmerWave * 22f + waveGlow * 68f)).toInt().coerceIn(8, 120))
                c.drawRoundRect(rect.left + 1.5f * d, rect.top + 1.0f * d, rect.right - 1.5f * d, rect.top + rect.height() * 0.34f, r * 0.7f, r * 0.7f, paint)
            }
            ThemeDimensionMode.CLASSIC -> {
                // Classic sculpted key bevel chamfer + subtle warm specular crest
                paint.color = withAlpha(0xFFFFFF, if (pressed) 18 else 38)
                c.drawRoundRect(rect.left + 2f * d, rect.top + 1.2f * d, rect.right - 2f * d, rect.top + 3.2f * d, r * 0.5f, r * 0.5f, paint)
                strokePaint.color = withAlpha(mixColor(borderC, accentC, 0.25f), if (pressed) 170 else 95)
                strokePaint.strokeWidth = 1.0f * d
                c.drawRoundRect(rect, r, r, strokePaint)
            }
            ThemeDimensionMode.GLOWING -> {
                val breathe = 0.55f + 0.45f * sin(phase * 1.6f)
                val spread = proc.keyGlowSpread.coerceIn(0.2f, 1f)
                val glowCol = mixColor(accentC, secCol, if (onAccent) 0.15f else 0.35f)
                val outerA = ((65f + breathe * 65f + waveGlow * 95f) * spread).toInt().coerceIn(28, 215)
                strokePaint.color = withAlpha(glowCol, outerA)
                strokePaint.strokeWidth = (2.6f + spread * 3.0f) * d
                c.drawRoundRect(rect, r, r, strokePaint)
                strokePaint.color = withAlpha(0xFFFFFF, ((80f + breathe * 95f + waveGlow * 80f) * spread).toInt().coerceIn(40, 235))
                strokePaint.strokeWidth = 0.9f * d
                c.drawRoundRect(rect, r, r, strokePaint)
            }
        }
    }

    private fun draw3DKey(c: Canvas, rect: RectF, fill: Int, pressed: Boolean, onAccent: Boolean) {
        val t = theme
        val r = radius
        val depthPx = (t.shadowDp.coerceIn(1.2f, 6f)) * d
        val pressDrop = if (pressed) depthPx * 0.55f else 0f

        // 3D extruded base skirt
        val baseDark = mixColor(fill, 0xFF000000.toInt(), 0.48f)
        paint.color = withAlpha(baseDark, (android.graphics.Color.alpha(fill) + 45).coerceIn(110, 250))
        c.drawRoundRect(
            rect.left,
            rect.top + depthPx,
            rect.right,
            rect.bottom + depthPx,
            r,
            r,
            paint
        )

        // Elevated top face
        innerRect.set(rect.left, rect.top + pressDrop, rect.right, rect.bottom + pressDrop)
        paint.color = fill
        c.drawRoundRect(innerRect, r, r, paint)

        // Top bright bevel lip
        val lipAlpha = if (onAccent) 65 else 46
        paint.color = withAlpha(0xFFFFFF, lipAlpha)
        c.drawRoundRect(
            innerRect.left + 1.5f * d,
            innerRect.top + 0.8f * d,
            innerRect.right - 1.5f * d,
            innerRect.top + 3.0f * d,
            r * 0.5f,
            r * 0.5f,
            paint
        )

        if (t.borderDp > 0f && borderC != 0) {
            val half = t.borderDp * d / 2f
            strokePaint.color = borderC
            strokePaint.strokeWidth = t.borderDp * d
            c.drawRoundRect(
                innerRect.left + half,
                innerRect.top + half,
                innerRect.right - half,
                innerRect.bottom - half,
                r,
                r,
                strokePaint
            )
        }
    }

    private fun drawTransparentKey(c: Canvas, rect: RectF, fill: Int, pressed: Boolean, onAccent: Boolean) {
        val t = theme
        val r = radius
        // Ultra-clear fill capped subtly so video artwork shines cleanly underneath
        val maxClearAlpha = if (pressed || onAccent) 175 else 90
        val clearColor = withAlpha(fill, android.graphics.Color.alpha(fill).coerceAtMost(maxClearAlpha))
        paint.color = clearColor
        c.drawRoundRect(rect, r, r, paint)

        val rimColor = if (onAccent) accentC else if (borderC != 0) borderC else withAlpha(0xFFFFFF, 165)
        val strokeW = max(1.0f, t.borderDp) * d
        val half = strokeW / 2f
        innerRect.set(rect.left + half, rect.top + half, rect.right - half, rect.bottom - half)
        strokePaint.color = rimColor
        strokePaint.strokeWidth = strokeW
        c.drawRoundRect(innerRect, r, r, strokePaint)
    }

    /** Tile key: প্রতিটা key-তে ছোট ছবি (label অনুযায়ী ঠিক করা, তাই সবসময় একই key-তে একই ছবি) */
    private fun drawTileKey(c: Canvas, b: Box, fill: Int, pressed: Boolean, functional: Boolean, onAccent: Boolean) {
        val t = theme
        val rect = b.rect
        val r = radius
        if (!pressed && t.shadowDp > 0f) {
            paint.color = shadowC
            c.drawRoundRect(rect.left, rect.top + t.shadowDp * d, rect.right, rect.bottom + t.shadowDp * d, r, r, paint)
        }
        paint.color = fill
        c.drawRoundRect(rect, r, r, paint)

        if (!functional && !onAccent && tiles.isNotEmpty()) {
            val bmp = tiles[(b.key.label.hashCode() and 0x7fffffff) % tiles.size]
            val ka = rect.width() / rect.height()
            val ba = bmp.width.toFloat() / bmp.height
            var sw = bmp.width
            var sh = bmp.height
            if (ba > ka) sw = (bmp.height * ka).toInt().coerceAtLeast(1) else sh = (bmp.width / ka).toInt().coerceAtLeast(1)
            val sx = (bmp.width - sw) / 2
            val sy = (bmp.height - sh) / 2
            srcRect.set(sx, sy, sx + sw, sy + sh)

            c.save()
            path.reset()
            path.addRoundRect(rect, r, r, Path.Direction.CW)
            c.clipPath(path)
            c.drawBitmap(bmp, srcRect, rect, bgPaint)
            if (t.tileScrim != 0) {
                paint.color = t.tileScrim
                c.drawRect(rect, paint)
            }
            if (pressed) {
                paint.color = withAlpha(pressC, 150)
                c.drawRect(rect, paint)
            }
            c.restore()
        }

        if (t.borderDp > 0f && t.border != 0) {
            val half = t.borderDp * d / 2f
            innerRect.set(rect.left + half, rect.top + half, rect.right - half, rect.bottom - half)
            strokePaint.color = t.border
            strokePaint.strokeWidth = t.borderDp * d
            c.drawRoundRect(innerRect, r, r, strokePaint)
        }
    }

    /** Retro pixel key: মোটা outline + উপর/বামে highlight + নিচ/ডানে shade */
    private fun drawPixelKey(c: Canvas, rect: RectF, fill: Int, pressed: Boolean) {
        val t = theme
        val o = max(1.5f, t.borderDp) * d
        val r = radius
        if (!pressed) {
            paint.color = shadowC
            c.drawRoundRect(rect.left, rect.top + 2.2f * d, rect.right, rect.bottom + 2.2f * d, r, r, paint)
        }
        paint.color = t.border
        c.drawRoundRect(rect, r, r, paint)

        innerRect.set(rect.left + o, rect.top + o, rect.right - o, rect.bottom - o)
        paint.color = fill
        c.drawRoundRect(innerRect, r * 0.6f, r * 0.6f, paint)

        val bw = 2f * d
        val light = if (pressed) mixColor(fill, 0xFF000000.toInt(), 0.15f) else mixColor(fill, 0xFFFFFFFF.toInt(), 0.40f)
        val dark = if (pressed) mixColor(fill, 0xFF000000.toInt(), 0.10f) else mixColor(fill, 0xFF000000.toInt(), 0.28f)
        // উপর + বাম = highlight
        paint.color = light
        c.drawRect(innerRect.left + bw, innerRect.top, innerRect.right - bw, innerRect.top + bw, paint)
        c.drawRect(innerRect.left, innerRect.top + bw, innerRect.left + bw, innerRect.bottom - bw, paint)
        // নিচ + ডান = shade
        paint.color = dark
        c.drawRect(innerRect.left + bw, innerRect.bottom - bw, innerRect.right - bw, innerRect.bottom, paint)
        c.drawRect(innerRect.right - bw, innerRect.top + bw, innerRect.right, innerRect.bottom - bw, paint)
    }

    /** Block key: উপরে ঘাসের স্তর (এবড়োখেবড়ো ধার), নিচে মাটি ও ছোট ছোট দাগ — সব code দিয়ে আঁকা */
    private fun drawBlockKey(c: Canvas, b: Box, fill: Int, pressed: Boolean, functional: Boolean, onAccent: Boolean) {
        val t = theme
        val rect = b.rect
        val r = radius

        if (!pressed) {
            paint.color = shadowC
            c.drawRoundRect(rect.left, rect.top + t.shadowDp * d, rect.right, rect.bottom + t.shadowDp * d, r, r, paint)
        }
        // outline
        paint.color = t.border
        c.drawRoundRect(rect, r, r, paint)
        val o = t.borderDp * d
        innerRect.set(rect.left + o, rect.top + o, rect.right - o, rect.bottom - o)
        paint.color = fill
        c.drawRoundRect(innerRect, r * 0.7f, r * 0.7f, paint)

        if (functional || onAccent) return

        val seed = (b.key.label.hashCode() and 0x7fffffff) % 97
        val grass = if (pressed) mixColor(t.keyTop, 0xFF000000.toInt(), 0.25f) else t.keyTop
        val dirtDark = mixColor(fill, 0xFF000000.toInt(), 0.20f)

        c.save()
        path.reset()
        path.addRoundRect(innerRect, r * 0.7f, r * 0.7f, Path.Direction.CW)
        c.clipPath(path)

        val gh = innerRect.height() * 0.28f
        paint.color = grass
        c.drawRect(innerRect.left, innerRect.top, innerRect.right, innerRect.top + gh, paint)
        val cols = 7
        val step = innerRect.width() / cols
        for (i in 0 until cols) {
            val extra = ((i * 37 + seed) % 3) * gh * 0.32f
            if (extra > 0f) {
                c.drawRect(
                    innerRect.left + i * step, innerRect.top + gh,
                    innerRect.left + (i + 1) * step + 0.5f, innerRect.top + gh + extra, paint
                )
            }
        }

        // মাটির দাগ
        paint.color = dirtDark
        val px = max(2f * d, innerRect.width() / 9f)
        val dirtTop = innerRect.top + gh + gh * 0.7f
        val dirtH = (innerRect.bottom - dirtTop - px).coerceAtLeast(1f)
        val dirtW = (innerRect.width() - px).coerceAtLeast(1f)
        for (i in 0 until 5) {
            val fx = ((i * 53 + seed * 7) % 100) / 100f
            val fy = ((i * 29 + seed * 3) % 100) / 100f
            val sx = innerRect.left + fx * dirtW
            val sy = dirtTop + fy * dirtH
            c.drawRect(sx, sy, sx + px, sy + px, paint)
        }
        c.restore()
    }

    private fun drawCentered(c: Canvas, text: String, cx: Float, cy: Float, size: Float, color: Int) {
        textPaint.textSize = size
        textPaint.color = color
        textPaint.textAlign = Paint.Align.CENTER
        val fm = textPaint.fontMetrics
        c.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2f, textPaint)
    }

    private fun drawShiftIcon(c: Canvas, cx: Float, cy: Float, color: Int, filled: Boolean, caps: Boolean, scale: Float = 1f) {
        val s = 9f * d * scale
        path.reset()
        path.moveTo(cx, cy - s)
        path.lineTo(cx + s, cy)
        path.lineTo(cx + s * 0.45f, cy)
        path.lineTo(cx + s * 0.45f, cy + s * 0.9f)
        path.lineTo(cx - s * 0.45f, cy + s * 0.9f)
        path.lineTo(cx - s * 0.45f, cy)
        path.lineTo(cx - s, cy)
        path.close()
        iconPaint.color = color
        iconPaint.strokeWidth = 1.8f * d
        iconPaint.style = if (filled) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        c.drawPath(path, iconPaint)
        if (caps) {
            iconPaint.style = Paint.Style.STROKE
            c.drawLine(cx - s * 0.45f, cy + s * 1.3f, cx + s * 0.45f, cy + s * 1.3f, iconPaint)
        }
    }

    private fun drawBackspaceIcon(c: Canvas, cx: Float, cy: Float, color: Int, scale: Float = 1f) {
        val s = 9f * d * scale
        path.reset()
        path.moveTo(cx - s * 1.1f, cy)
        path.lineTo(cx - s * 0.45f, cy - s * 0.8f)
        path.lineTo(cx + s * 1.1f, cy - s * 0.8f)
        path.lineTo(cx + s * 1.1f, cy + s * 0.8f)
        path.lineTo(cx - s * 0.45f, cy + s * 0.8f)
        path.close()
        iconPaint.color = color
        iconPaint.strokeWidth = 1.8f * d
        iconPaint.style = Paint.Style.STROKE
        c.drawPath(path, iconPaint)
        c.drawLine(cx - s * 0.1f, cy - s * 0.35f, cx + s * 0.6f, cy + s * 0.35f, iconPaint)
        c.drawLine(cx + s * 0.6f, cy - s * 0.35f, cx - s * 0.1f, cy + s * 0.35f, iconPaint)
    }

    private fun drawEnterIcon(c: Canvas, cx: Float, cy: Float, color: Int, scale: Float = 1f) {
        val s = 9f * d * scale
        iconPaint.color = color
        iconPaint.strokeWidth = 2f * d
        iconPaint.style = Paint.Style.STROKE
        path.reset()
        path.moveTo(cx + s * 0.9f, cy - s * 0.8f)
        path.lineTo(cx + s * 0.9f, cy + s * 0.2f)
        path.lineTo(cx - s * 0.9f, cy + s * 0.2f)
        c.drawPath(path, iconPaint)
        c.drawLine(cx - s * 0.9f, cy + s * 0.2f, cx - s * 0.25f, cy - s * 0.4f, iconPaint)
        c.drawLine(cx - s * 0.9f, cy + s * 0.2f, cx - s * 0.25f, cy + s * 0.8f, iconPaint)
    }

    private fun drawGlobeIcon(c: Canvas, cx: Float, cy: Float, color: Int, scale: Float = 1f) {
        val r = 8.5f * d * scale
        iconPaint.color = color
        iconPaint.strokeWidth = 1.6f * d
        iconPaint.style = Paint.Style.STROKE
        c.drawCircle(cx, cy, r, iconPaint)
        c.drawLine(cx - r, cy, cx + r, cy, iconPaint)
        c.drawOval(cx - r * 0.46f, cy - r, cx + r * 0.46f, cy + r, iconPaint)
    }

    private fun drawEmojiIcon(c: Canvas, cx: Float, cy: Float, color: Int, scale: Float = 1f) {
        val r = 8.4f * d * scale
        iconPaint.color = color
        iconPaint.strokeWidth = 1.6f * d
        iconPaint.style = Paint.Style.STROKE
        c.drawCircle(cx, cy, r, iconPaint)
        iconPaint.style = Paint.Style.FILL
        c.drawCircle(cx - r * 0.36f, cy - r * 0.22f, 1.25f * d * scale, iconPaint)
        c.drawCircle(cx + r * 0.36f, cy - r * 0.22f, 1.25f * d * scale, iconPaint)
        iconPaint.style = Paint.Style.STROKE
        c.drawArc(
            cx - r * 0.52f, cy - r * 0.35f,
            cx + r * 0.52f, cy + r * 0.55f,
            20f, 140f, false, iconPaint
        )
    }

    private fun drawNotepadIcon(c: Canvas, cx: Float, cy: Float, color: Int, scale: Float = 1f) {
        val w = 6.8f * d * scale
        val h = 8.4f * d * scale
        iconPaint.color = color
        iconPaint.strokeWidth = 1.6f * d
        iconPaint.style = Paint.Style.STROKE
        c.drawRoundRect(cx - w, cy - h, cx + w, cy + h, 2f * d, 2f * d, iconPaint)
        c.drawLine(cx - w * 0.55f, cy - h * 0.35f, cx + w * 0.55f, cy - h * 0.35f, iconPaint)
        c.drawLine(cx - w * 0.55f, cy, cx + w * 0.55f, cy, iconPaint)
        c.drawLine(cx - w * 0.55f, cy + h * 0.35f, cx + w * 0.2f, cy + h * 0.35f, iconPaint)
    }

    private fun drawTranslateIcon(c: Canvas, cx: Float, cy: Float, color: Int, scale: Float = 1f) {
        val s = 7.4f * d * scale
        iconPaint.color = color
        iconPaint.strokeWidth = 1.6f * d
        iconPaint.style = Paint.Style.STROKE
        // ডানমুখী উপরের তীর
        c.drawLine(cx - s * 0.9f, cy - s * 0.38f, cx + s * 0.85f, cy - s * 0.38f, iconPaint)
        c.drawLine(cx + s * 0.35f, cy - s * 0.82f, cx + s * 0.85f, cy - s * 0.38f, iconPaint)
        c.drawLine(cx + s * 0.35f, cy + s * 0.06f, cx + s * 0.85f, cy - s * 0.38f, iconPaint)
        // বামমুখী নিচের তীর
        c.drawLine(cx + s * 0.9f, cy + s * 0.42f, cx - s * 0.85f, cy + s * 0.42f, iconPaint)
        c.drawLine(cx - s * 0.35f, cy - s * 0.02f, cx - s * 0.85f, cy + s * 0.42f, iconPaint)
        c.drawLine(cx - s * 0.35f, cy + s * 0.86f, cx - s * 0.85f, cy + s * 0.42f, iconPaint)
    }

    private fun drawMicIcon(c: Canvas, cx: Float, cy: Float, color: Int, scale: Float = 1f) {
        val s = 8.5f * d * scale
        iconPaint.color = color
        iconPaint.strokeWidth = 1.65f * d
        iconPaint.style = Paint.Style.STROKE
        c.drawRoundRect(cx - s * 0.34f, cy - s * 0.95f, cx + s * 0.34f, cy + s * 0.2f, s * 0.34f, s * 0.34f, iconPaint)
        c.drawArc(cx - s * 0.68f, cy - s * 0.45f, cx + s * 0.68f, cy + s * 0.55f, 0f, 180f, false, iconPaint)
        c.drawLine(cx, cy + s * 0.55f, cx, cy + s * 0.95f, iconPaint)
        c.drawLine(cx - s * 0.45f, cy + s * 0.95f, cx + s * 0.45f, cy + s * 0.95f, iconPaint)
    }

    private fun drawAssistantIcon(c: Canvas, cx: Float, cy: Float, color: Int, scale: Float = 1f) {
        val s = 8.5f * d * scale
        iconPaint.color = color
        iconPaint.strokeWidth = 1.7f * d
        iconPaint.style = Paint.Style.STROKE
        c.drawLine(cx, cy - s * 1.0f, cx, cy - s * 0.68f, iconPaint)
        c.drawRoundRect(cx - s * 0.9f, cy - s * 0.68f, cx + s * 0.9f, cy + s * 0.78f, 3.2f * d, 3.2f * d, iconPaint)
        iconPaint.style = Paint.Style.FILL
        c.drawCircle(cx, cy - s * 1.0f, 1.3f * d, iconPaint)
        c.drawCircle(cx - s * 0.36f, cy - s * 0.08f, 1.35f * d, iconPaint)
        c.drawCircle(cx + s * 0.36f, cy - s * 0.08f, 1.35f * d, iconPaint)
        iconPaint.style = Paint.Style.STROKE
        c.drawLine(cx - s * 0.32f, cy + s * 0.38f, cx + s * 0.32f, cy + s * 0.38f, iconPaint)
    }

    private fun drawAiThemeIcon(c: Canvas, cx: Float, cy: Float, color: Int, scale: Float = 1f) {
        val s = 8.4f * d * scale
        iconPaint.color = color
        iconPaint.strokeWidth = 1.6f * d
        iconPaint.style = Paint.Style.STROKE
        // 4-point sparkle star in palette halo
        c.drawCircle(cx, cy, s * 0.92f, iconPaint)
        path.reset()
        path.moveTo(cx, cy - s * 0.62f)
        path.lineTo(cx + s * 0.18f, cy - s * 0.18f)
        path.lineTo(cx + s * 0.62f, cy)
        path.lineTo(cx + s * 0.18f, cy + s * 0.18f)
        path.lineTo(cx, cy + s * 0.62f)
        path.lineTo(cx - s * 0.18f, cy + s * 0.18f)
        path.lineTo(cx - s * 0.62f, cy)
        path.lineTo(cx - s * 0.18f, cy - s * 0.18f)
        path.close()
        iconPaint.style = Paint.Style.FILL
        c.drawPath(path, iconPaint)
    }

    /** স্ট্রিপ ও ড্রয়ারের Auto-Reply আইকন: রাউন্ডেড চ্যাট বাবল + ভেতরে ফাস্ট বোল্ট + অ্যাক্টিভ ডট। */
    private fun drawAutoReplyIcon(
        c: Canvas,
        cx: Float,
        cy: Float,
        color: Int,
        scale: Float = 1f,
        active: Boolean = false,
    ) {
        val s = 8.4f * d * scale
        iconPaint.color = color
        iconPaint.strokeWidth = 1.6f * d
        iconPaint.style = Paint.Style.STROKE
        c.drawRoundRect(cx - s * 0.92f, cy - s * 0.78f, cx + s * 0.92f, cy + s * 0.56f, 2.8f * d, 2.8f * d, iconPaint)
        // Speech tail
        path.reset()
        path.moveTo(cx - s * 0.42f, cy + s * 0.56f)
        path.lineTo(cx - s * 0.64f, cy + s * 0.95f)
        path.lineTo(cx - s * 0.08f, cy + s * 0.56f)
        c.drawPath(path, iconPaint)
        // Inner lightning bolt signifying instant auto-reply
        path.reset()
        path.moveTo(cx + s * 0.08f, cy - s * 0.46f)
        path.lineTo(cx - s * 0.24f, cy - s * 0.02f)
        path.lineTo(cx + s * 0.04f, cy - s * 0.02f)
        path.lineTo(cx - s * 0.08f, cy + s * 0.34f)
        path.lineTo(cx + s * 0.28f, cy - s * 0.14f)
        path.lineTo(cx - s * 0.02f, cy - s * 0.14f)
        path.close()
        iconPaint.style = Paint.Style.FILL
        c.drawPath(path, iconPaint)
        if (active) {
            paint.style = Paint.Style.FILL
            paint.color = 0xFF22E58A.toInt()
            c.drawCircle(cx + s * 0.85f, cy - s * 0.72f, 2.2f * d * scale, paint)
        }
    }

    /** স্ট্রিপের ডানে থাকা ছোট EMO Return আইকন: মিনি রোবট মাথা + ভেতরে ডাকের তীর। */
    private fun drawEmoRecallIcon(c: Canvas, cx: Float, cy: Float, color: Int) {
        val s = 7.8f * d
        iconPaint.color = color
        iconPaint.strokeWidth = 1.55f * d
        iconPaint.style = Paint.Style.STROKE
        c.drawRoundRect(cx - s * 0.85f, cy - s * 0.52f, cx + s * 0.65f, cy + s * 0.78f, 3f * d, 3f * d, iconPaint)
        iconPaint.style = Paint.Style.FILL
        c.drawCircle(cx - s * 0.38f, cy + s * 0.05f, 1.15f * d, iconPaint)
        c.drawCircle(cx + s * 0.18f, cy + s * 0.05f, 1.15f * d, iconPaint)
        // ডান-উপর থেকে কিবোর্ডের দিকে ছোট return তীর (↙)
        iconPaint.style = Paint.Style.STROKE
        val ax = cx + s * 0.92f
        val ay = cy - s * 0.88f
        val bx = cx + s * 0.12f
        val by = cy - s * 0.14f
        c.drawLine(ax, ay, bx, by, iconPaint)
        c.drawLine(bx, by, bx + s * 0.40f, by, iconPaint)
        c.drawLine(bx, by, bx, by - s * 0.38f, iconPaint)
    }

    private fun drawSearchIcon(c: Canvas, cx: Float, cy: Float, color: Int, scale: Float = 1f) {
        val r = 5.8f * d * scale
        iconPaint.color = color
        iconPaint.strokeWidth = 2f * d
        iconPaint.style = Paint.Style.STROKE
        c.drawCircle(cx - 1.5f * d * scale, cy - 1.5f * d * scale, r, iconPaint)
        c.drawLine(cx + 2.6f * d * scale, cy + 2.6f * d * scale, cx + 7.2f * d * scale, cy + 7.2f * d * scale, iconPaint)
    }

    private fun drawLockIcon(c: Canvas, cx: Float, cy: Float, color: Int, scale: Float = 1f) {
        val s = 8.4f * d * scale
        iconPaint.color = color
        iconPaint.strokeWidth = 1.65f * d
        iconPaint.style = Paint.Style.STROKE
        // তালা বডি
        c.drawRoundRect(
            cx - s * 0.68f, cy - s * 0.15f,
            cx + s * 0.68f, cy + s * 0.85f,
            2.2f * d, 2.2f * d, iconPaint
        )
        // তালা আংটা (shackle)
        c.drawArc(
            cx - s * 0.42f, cy - s * 0.90f,
            cx + s * 0.42f, cy + s * 0.05f,
            180f, 180f, false, iconPaint
        )
        c.drawLine(cx - s * 0.42f, cy - s * 0.42f, cx - s * 0.42f, cy - s * 0.15f, iconPaint)
        c.drawLine(cx + s * 0.42f, cy - s * 0.42f, cx + s * 0.42f, cy - s * 0.15f, iconPaint)
        // keyhole dot
        iconPaint.style = Paint.Style.FILL
        c.drawCircle(cx, cy + s * 0.34f, 1.35f * d * scale, iconPaint)
    }

    /** স্ট্রিপের Text Edit আইকন: বর্গাকার বর্ডার + মাঝে I-beam কার্সর ও < > নির্দেশক। */
    private fun drawTextEditIcon(c: Canvas, cx: Float, cy: Float, color: Int, scale: Float = 1f) {
        val s = 8.4f * d * scale
        iconPaint.color = color
        iconPaint.strokeWidth = 1.5f * d
        iconPaint.style = Paint.Style.STROKE
        c.drawRoundRect(cx - s, cy - s * 0.88f, cx + s, cy + s * 0.88f, 2.4f * d, 2.4f * d, iconPaint)
        // Center I-beam cursor
        c.drawLine(cx, cy - s * 0.48f, cx, cy + s * 0.48f, iconPaint)
        c.drawLine(cx - s * 0.24f, cy - s * 0.48f, cx + s * 0.24f, cy - s * 0.48f, iconPaint)
        c.drawLine(cx - s * 0.24f, cy + s * 0.48f, cx + s * 0.24f, cy + s * 0.48f, iconPaint)
        // Tiny < and > chevrons
        c.drawLine(cx - s * 0.38f, cy - s * 0.24f, cx - s * 0.66f, cy, iconPaint)
        c.drawLine(cx - s * 0.66f, cy, cx - s * 0.38f, cy + s * 0.24f, iconPaint)
        c.drawLine(cx + s * 0.38f, cy - s * 0.24f, cx + s * 0.66f, cy, iconPaint)
        c.drawLine(cx + s * 0.66f, cy, cx + s * 0.38f, cy + s * 0.24f, iconPaint)
    }

    /** স্ট্রিপের Number Pad আইকন: গোল বর্ডার পিলের ভেতর "123"। */
    private fun drawNumPadIcon(c: Canvas, cx: Float, cy: Float, color: Int, scale: Float = 1f) {
        val w = 9.2f * d * scale
        val h = 7.4f * d * scale
        iconPaint.color = color
        iconPaint.strokeWidth = 1.5f * d
        iconPaint.style = Paint.Style.STROKE
        c.drawRoundRect(cx - w, cy - h, cx + w, cy + h, 2.6f * d, 2.6f * d, iconPaint)
        drawCentered(c, "123", cx, cy, 8.2f * d * scale, color)
    }

    /** Text Edit তীর আইকন: 0=Left, 1=Right, 2=Up, 3=Down */
    private fun drawEditChevronIcon(c: Canvas, cx: Float, cy: Float, color: Int, dir: Int, scale: Float = 1f) {
        val s = 6.2f * d * scale
        iconPaint.color = color
        iconPaint.strokeWidth = 2.1f * d
        iconPaint.style = Paint.Style.STROKE
        path.reset()
        when (dir) {
            0 -> {
                path.moveTo(cx + s * 0.45f, cy - s)
                path.lineTo(cx - s * 0.55f, cy)
                path.lineTo(cx + s * 0.45f, cy + s)
            }
            1 -> {
                path.moveTo(cx - s * 0.45f, cy - s)
                path.lineTo(cx + s * 0.55f, cy)
                path.lineTo(cx - s * 0.45f, cy + s)
            }
            2 -> {
                path.moveTo(cx - s, cy + s * 0.45f)
                path.lineTo(cx, cy - s * 0.55f)
                path.lineTo(cx + s, cy + s * 0.45f)
            }
            else -> {
                path.moveTo(cx - s, cy - s * 0.45f)
                path.lineTo(cx, cy + s * 0.55f)
                path.lineTo(cx + s, cy - s * 0.45f)
            }
        }
        c.drawPath(path, iconPaint)
    }

    /** Text Edit লাইন শুরু (|<) এবং শেষ (>|) আইকন */
    private fun drawEditLineEndIcon(c: Canvas, cx: Float, cy: Float, color: Int, toStart: Boolean, scale: Float = 1f) {
        val s = 6.5f * d * scale
        iconPaint.color = color
        iconPaint.strokeWidth = 2.0f * d
        iconPaint.style = Paint.Style.STROKE
        if (toStart) {
            c.drawLine(cx - s * 0.72f, cy - s * 0.85f, cx - s * 0.72f, cy + s * 0.85f, iconPaint)
            path.reset()
            path.moveTo(cx + s * 0.65f, cy - s * 0.8f)
            path.lineTo(cx - s * 0.22f, cy)
            path.lineTo(cx + s * 0.65f, cy + s * 0.8f)
            c.drawPath(path, iconPaint)
        } else {
            path.reset()
            path.moveTo(cx - s * 0.65f, cy - s * 0.8f)
            path.lineTo(cx + s * 0.22f, cy)
            path.lineTo(cx - s * 0.65f, cy + s * 0.8f)
            c.drawPath(path, iconPaint)
            c.drawLine(cx + s * 0.72f, cy - s * 0.85f, cx + s * 0.72f, cy + s * 0.85f, iconPaint)
        }
    }

    /** Number Pad Spacebar আইকন (`|___|`) */
    private fun drawSpacebarIcon(c: Canvas, cx: Float, cy: Float, color: Int, scale: Float = 1f) {
        val w = 9.5f * d * scale
        val h = 3.2f * d * scale
        iconPaint.color = color
        iconPaint.strokeWidth = 1.9f * d
        iconPaint.style = Paint.Style.STROKE
        path.reset()
        path.moveTo(cx - w, cy - h)
        path.lineTo(cx - w, cy + h)
        path.lineTo(cx + w, cy + h)
        path.lineTo(cx + w, cy - h)
        c.drawPath(path, iconPaint)
    }

    private fun drawPopups(c: Canvas, now: Long) {
        val sc = fx.popupScale(now)
        for (i in 0 until ptrs.size()) {
            val p = ptrs.valueAt(i)
            val b = p.box ?: continue
            val opts = p.options
            val optRects = p.optRects
            if (opts != null && optRects != null) {
                drawOptionBar(c, p, opts, optRects)
                continue
            }
            if (b.key.type != KeyType.CHAR || p.consumed) continue

            val bw = b.rect.width() * 1.35f * sc
            val bh = min(rowH() * 1.05f, 54f * d) * sc
            val left = (b.rect.centerX() - bw / 2f).coerceIn(2f * d, max(2f * d, width - bw - 2f * d))
            val top = max(0f, b.rect.top - 2f * d - bh)
            popupRect.set(left, top, left + bw, top + bh)

            paint.style = Paint.Style.FILL
            paint.color = shadowC
            c.drawRoundRect(popupRect.left, popupRect.top + 2f * d, popupRect.right, popupRect.bottom + 2f * d, radius * 1.4f, radius * 1.4f, paint)
            paint.color = popupC
            c.drawRoundRect(popupRect, radius * 1.4f, radius * 1.4f, paint)
            val popLabel = displayLabel(b.key)
            val maxPopW = (bw - 6f * d).coerceAtLeast(8f * d)
            var popSize = bh * 0.55f
            val minPopSize = 12f * d
            textPaint.textSize = popSize
            while (popSize > minPopSize && textPaint.measureText(popLabel) > maxPopW) {
                popSize -= 0.8f * d
                textPaint.textSize = popSize
            }
            drawCentered(c, popLabel, popupRect.centerX(), popupRect.centerY(), popSize, textC)
            fx.includeDirty(popupRect.left - 2f * d, popupRect.top - 2f * d, popupRect.right + 2f * d, popupRect.bottom + 3f * d)
        }
    }

    private fun drawOptionBar(c: Canvas, p: Ptr, opts: List<String>, rs: List<RectF>) {
        for (i in opts.indices) {
            val r = rs[i]
            paint.style = Paint.Style.FILL
            paint.color = shadowC
            c.drawRoundRect(r.left, r.top + 2f * d, r.right, r.bottom + 2f * d, radius * 1.4f, radius * 1.4f, paint)
            paint.color = popupC
            c.drawRoundRect(r, radius * 1.4f, radius * 1.4f, paint)
            if (i == p.sel) {
                paint.color = textC
                paint.alpha = 70
                c.drawRoundRect(r, radius * 1.4f, radius * 1.4f, paint)
            }
            drawCentered(c, opts[i], r.centerX(), r.centerY(), r.height() * 0.5f, textC)
            fx.includeDirty(r.left - 2f * d, r.top - 2f * d, r.right + 2f * d, r.bottom + 3f * d)
        }
    }

    private fun openOptions(p: Ptr, b: Box) {
        val k = b.key
        val head = if (shift != SHIFT_OFF) displayLabel(k) else (k.alt ?: k.label)
        val opts = (listOf(head) + k.extras).distinct()
        val cw = max(b.rect.width() * 1.05f, 40f * d)
        val total = cw * opts.size
        val left = (b.rect.centerX() - total / 2f).coerceIn(2f * d, max(2f * d, width - total - 2f * d))
        val bh = min(rowH() * 1.05f, 54f * d)
        val top = max(0f, b.rect.top - 2f * d - bh)
        p.optRects = opts.indices.map { i -> RectF(left + i * cw, top, left + (i + 1) * cw, top + bh) }
        p.options = opts
        p.sel = 0
    }

    private fun updateOptionSel(p: Ptr, x: Float) {
        val rs = p.optRects ?: return
        var idx = rs.indexOfFirst { x <= it.right }
        if (idx < 0) idx = rs.lastIndex
        if (idx != p.sel) {
            p.sel = idx
            invalidate()
        }
    }

    // ---------------- touch ----------------

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                onDown(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) onMove(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val i = e.actionIndex
                onUp(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_CANCEL -> {
                cancelAll()
                invalidate()
            }
        }
        return true
    }

    private fun hitTestStrip(x: Float, y: Float): StripHit? {
        val sTop = stripTopY
        if (y < sTop || y >= sTop + stripH) return null
        if (stripDirty && width > 0) updateStripRects()

        // পূর্ণ 48dp touch height নিশ্চিত করতে horizontal range দিয়েও match করা হয়
        if (!noteCancelRect.isEmpty && x in noteCancelRect.left..noteCancelRect.right) {
            return StripHit.NoteCancel
        }
        if (!noteSaveRect.isEmpty && x in noteSaveRect.left..noteSaveRect.right) {
            return StripHit.NoteSave
        }
        if (!secretCancelRect.isEmpty && x in secretCancelRect.left..secretCancelRect.right) {
            return StripHit.SecretCancel
        }
        if (!secretContactRect.isEmpty && x in secretContactRect.left..secretContactRect.right) {
            return StripHit.SecretContact
        }
        if (!expandToggleRect.isEmpty && x in expandToggleRect.left..expandToggleRect.right) {
            return StripHit.ExpandToggle
        }
        if (!composingRect.isEmpty && x in composingRect.left..composingRect.right) {
            return StripHit.Composing
        }
        if (!emoRecallRect.isEmpty && x in emoRecallRect.left..emoRecallRect.right) {
            return StripHit.EmoRecall
        }
        if (!coachDismissRect.isEmpty && x in coachDismissRect.left..coachDismissRect.right) {
            return StripHit.CoachDismiss
        }
        if (!coachFixRect.isEmpty && x in coachFixRect.left..coachFixRect.right) {
            return StripHit.CoachFix
        }
        if (!coachBannerRect.isEmpty && x in coachBannerRect.left..coachBannerRect.right) {
            return StripHit.CoachFix
        }
        if (!aiReplyCancelRect.isEmpty && x in aiReplyCancelRect.left..aiReplyCancelRect.right) {
            return StripHit.AiReplyCancel
        }
        for (i in aiReplyChoiceRects.indices) {
            val r = aiReplyChoiceRects[i]
            if (x in r.left..r.right) return StripHit.AiChoice(i)
        }
        if (!aiReplyBtnRect.isEmpty && x in aiReplyBtnRect.left..aiReplyBtnRect.right) {
            return StripHit.AiReplyBtn
        }
        if (!afkToggleRect.isEmpty && x in afkToggleRect.left..afkToggleRect.right) {
            return StripHit.AfkToggle
        }
        for ((action, rect) in quickActionRects) {
            if (x in rect.left..rect.right) return StripHit.Action(action)
        }
        for (i in suggestionRects.indices) {
            val r = suggestionRects[i]
            if (x in r.left..r.right) return StripHit.Word(i)
        }
        return null
    }

    private fun findKey(x: Float, y: Float): Box? {
        if (boxRows.isEmpty()) return null
        if (panelMode == PanelMode.KEYS) {
            val rh = rowH()
            val ri = ((y - (stripTopY + stripH + vPad)) / rh).toInt().coerceIn(0, boxRows.size - 1)
            var best: Box? = null
            var bestDist = Float.MAX_VALUE
            for (b in boxRows[ri]) {
                if (b.key.type == KeyType.SPACER) continue
                val dist = max(0f, abs(x - b.rect.centerX()) - b.rect.width() / 2f)
                if (dist < bestDist) {
                    bestDist = dist
                    best = b
                }
            }
            return best
        }
        var best: Box? = null
        var bestDist2 = Float.MAX_VALUE
        for (row in boxRows) {
            for (b in row) {
                if (b.key.type == KeyType.SPACER) continue
                if (b.rect.contains(x, y)) return b
                val dx = max(0f, max(b.rect.left - x, x - b.rect.right))
                val dy = max(0f, max(b.rect.top - y, y - b.rect.bottom))
                val d2 = dx * dx + dy * dy
                if (d2 < bestDist2) {
                    bestDist2 = d2
                    best = b
                }
            }
        }
        return best
    }

    private fun onDown(id: Int, x: Float, y: Float) {
        PerfRecorder.markDown()
        val sTop = stripTopY
        if (toolDrawer.isVisible()) {
            val dHit = toolDrawer.hitTest(x, y)
            if (dHit != null || toolDrawer.consumesPoint(x, y)) {
                val p = Ptr(null, inStrip = false, inDrawer = true, drawerHit = dHit)
                ptrs.put(id, p)
                invalidate()
                return
            }
        }
        if (y >= sTop && y < sTop + stripH) {
            val hit = hitTestStrip(x, y)
            val p = Ptr(null, inStrip = true, stripHit = hit)
            ptrs.put(id, p)
            if (hit is StripHit.Word) {
                scheduleStripLong(p, hit.index)
            } else if (hit == StripHit.ExpandToggle) {
                scheduleExpandLong(p)
            } else if (hit == StripHit.AfkToggle) {
                scheduleAfkLong(p)
            }
            invalidate()
            return
        }
        if (y < sTop) {
            val p = Ptr(null, inStrip = false)
            ptrs.put(id, p)
            invalidate()
            return
        }
        val b = findKey(x, y)
        val p = Ptr(b, inStrip = false)
        ptrs.put(id, p)
        if (b != null) {
            listener?.onKeyInteractionForAfk()
            val keyTopY = sTop + stripH
            if (Themes.isEmoThemeId(theme.id) && width > 0 && height > keyTopY) {
                val padAreaH = (height - keyTopY).coerceAtLeast(1f)
                val nx = ((x - width / 2f) / (width / 2f)).coerceIn(-1f, 1f)
                val ny = (((y - keyTopY) - padAreaH / 2f) / (padAreaH / 2f)).coerceIn(-1f, 1f)
                val keyText = if (!emoAnimator.privacyMode) {
                    when (b.key.type) {
                        KeyType.CHAR -> displayLabel(b.key)
                        KeyType.SPACE -> " "
                        else -> null
                    }
                } else null
                emoAnimator.onKeyTap(nx, ny, b.key.type == KeyType.DELETE, keyText)
            }
            listener?.onFeedback()
            val pressNowUptime = SystemClock.uptimeMillis()
            fx.onPress(b.rect.left, b.rect.top, b.rect.right, b.rect.bottom, x, y, pressNowUptime)
            recordTouchWave(b.rect.centerX(), b.rect.centerY(), System.currentTimeMillis())
            when (b.key.type) {
                KeyType.DELETE -> {
                    p.consumed = true
                    listener?.onDelete()
                    scheduleRepeat(p) { listener?.onDelete() }
                }
                KeyType.EDIT_LEFT -> {
                    p.consumed = true
                    listener?.onEditLeft()
                    scheduleRepeat(p) { listener?.onEditLeft() }
                }
                KeyType.EDIT_RIGHT -> {
                    p.consumed = true
                    listener?.onEditRight()
                    scheduleRepeat(p) { listener?.onEditRight() }
                }
                KeyType.EDIT_UP -> {
                    p.consumed = true
                    listener?.onEditUp()
                    scheduleRepeat(p) { listener?.onEditUp() }
                }
                KeyType.EDIT_DOWN -> {
                    p.consumed = true
                    listener?.onEditDown()
                    scheduleRepeat(p) { listener?.onEditDown() }
                }
                KeyType.CHAR -> if (b.key.alt != null) scheduleLong(p)
                KeyType.SPACE -> scheduleLong(p)
                KeyType.LANG -> scheduleLong(p)
                else -> {}
            }
        } else if (Themes.isEmoThemeId(theme.id)) {
            if (EmoBrainHub.isRoamingOutside) {
                com.emokeys.app.robot.EmoRoamingOverlayController.returnToKeyboard()
            }
            EmoBrainHub.clearPlayOverrides()
            emoAnimator.onBlankTap()
        }
        invalidate()
    }

    private fun onMove(id: Int, x: Float, y: Float) {
        val p = ptrs.get(id) ?: return
        if (p.options != null) {
            updateOptionSel(p, x)
            return
        }
        if (p.consumed) return
        if (p.inDrawer) {
            val newHit = toolDrawer.hitTest(x, y)
            if (newHit != p.drawerHit) {
                p.drawerHit = null
                invalidate()
            }
            return
        }
        if (p.inStrip) {
            val newHit = hitTestStrip(x, y)
            if (newHit != p.stripHit) {
                clearRunnable(p)
                p.stripHit = null
                invalidate()
            }
            return
        }
        val cur = p.box ?: return
        if (cur.key.type != KeyType.CHAR) return
        val nb = findKey(x, y) ?: return
        if (nb !== cur && nb.key.type == KeyType.CHAR) {
            clearRunnable(p)
            p.box = nb
            if (nb.key.alt != null) scheduleLong(p)
            invalidate()
        }
    }

    private fun onUp(id: Int, x: Float, y: Float) {
        val p = ptrs.get(id) ?: return
        clearRunnable(p)
        ptrs.remove(id)
        val picked = p.options
        if (picked != null) {
            listener?.onText(picked.getOrElse(p.sel) { picked[0] })
            if (shift == SHIFT_ON) shift = SHIFT_OFF
            invalidate()
            return
        }
        if (p.inDrawer) {
            val hit = toolDrawer.hitTest(x, y)
            if (!p.consumed && hit != null && hit == p.drawerHit) {
                dispatchDrawerHit(hit)
            }
            invalidate()
            return
        }
        if (p.inStrip) {
            val hit = hitTestStrip(x, y)
            if (!p.consumed && hit != null && hit == p.stripHit) {
                when (hit) {
                    StripHit.ExpandToggle -> {
                        listener?.onFeedback()
                        setToolDrawerExpanded(!toolDrawer.expanded)
                    }
                    StripHit.Composing -> {
                        listener?.onFeedback()
                        listener?.onComposingTap()
                    }
                    StripHit.NoteCancel -> {
                        listener?.onFeedback()
                        listener?.onNoteEditCancel()
                    }
                    StripHit.NoteSave -> {
                        listener?.onFeedback()
                        listener?.onNoteEditSave()
                    }
                    StripHit.SecretContact -> {
                        listener?.onFeedback()
                        listener?.onSecretContactCycle()
                    }
                    StripHit.SecretCancel -> {
                        listener?.onFeedback()
                        listener?.onSecretCancel()
                    }
                    StripHit.EmoRecall -> {
                        listener?.onFeedback()
                        com.emokeys.app.robot.EmoRoamingOverlayController.returnToKeyboard()
                        if (AssistantPrefs.emoVoiceSfxEnabled(context)) {
                            com.emokeys.app.robot.EmoSoundSynth.play(com.emokeys.app.robot.EmoTone.WAKE_CHIME)
                        }
                        stripDirty = true
                        updateStripRects()
                    }
                    StripHit.AiReplyBtn -> {
                        listener?.onFeedback()
                        listener?.onAiReplyClick()
                    }
                    StripHit.AiReplyCancel -> {
                        listener?.onFeedback()
                        listener?.onAiReplyDismiss()
                    }
                    StripHit.AfkToggle -> {
                        listener?.onFeedback()
                        listener?.onAfkToggle()
                    }
                    StripHit.CoachFix -> {
                        listener?.onFeedback()
                        val action = activeCoachMessageForStrip()?.fixAction
                            ?: EmoKeyboardCoachHub.FixAction.NONE
                        if (action != EmoKeyboardCoachHub.FixAction.NONE) {
                            listener?.onCoachFixAction(action)
                        }
                    }
                    StripHit.CoachDismiss -> {
                        listener?.onFeedback()
                        listener?.onCoachDismiss()
                    }
                    is StripHit.AiChoice -> {
                        val reply = aiReplies.getOrNull(hit.index)
                        if (reply != null) {
                            listener?.onFeedback()
                            listener?.onAiReplySelect(reply)
                        }
                    }
                    is StripHit.Word -> {
                        val word = suggestions.getOrNull(hit.index)
                        if (word != null) {
                            listener?.onFeedback()
                            listener?.onSuggestionTap(word)
                        }
                    }
                    is StripHit.Action -> {
                        listener?.onFeedback()
                        when (hit.action) {
                            QuickAction.EMOJI -> listener?.onEmojiToggle()
                            QuickAction.NOTEPAD -> listener?.onNotepad()
                            QuickAction.TEXT_EDIT -> listener?.onTextEditToggle()
                            QuickAction.NUMPAD -> listener?.onNumPadToggle()
                            QuickAction.TRANSLATE -> listener?.onTranslate()
                            QuickAction.VOICE -> listener?.onVoice()
                            QuickAction.ASSISTANT -> listener?.onAssistant()
                            QuickAction.SECRET -> listener?.onSecretToggle()
                            QuickAction.AI_THEME -> {
                                setToolDrawerExpanded(false, animate = false)
                                listener?.onAiThemeStudio()
                            }
                            QuickAction.AUTO_REPLY -> listener?.onAfkToggle()
                        }
                    }
                }
            }
        } else {
            val b = p.box
            if (b != null && !p.consumed) {
                fire(b.key)
                if (toolDrawer.isModalOverlay() && AssistantPrefs.toolDrawerAutoClose(context)) {
                    setToolDrawerExpanded(false)
                }
            }
        }
        invalidate()
    }

    private fun scheduleExpandLong(p: Ptr) {
        val r = Runnable {
            p.consumed = true
            p.stripHit = null
            listener?.onFeedback()
            cycleToolDrawerStyle()
            setToolDrawerExpanded(true)
        }
        p.runnable = r
        handler.postDelayed(r, 420L)
    }

    private fun scheduleAfkLong(p: Ptr) {
        val r = Runnable {
            p.consumed = true
            p.stripHit = null
            listener?.onFeedback()
            listener?.onAfkLongPress()
            invalidate()
        }
        p.runnable = r
        handler.postDelayed(r, 450L)
    }

    private fun scheduleStripLong(p: Ptr, wordIndex: Int) {
        val r = Runnable {
            val word = suggestions.getOrNull(wordIndex)
            if (word != null) {
                p.consumed = true
                p.stripHit = null
                listener?.onFeedback()
                listener?.onSuggestionLongPress(word)
                invalidate()
            }
        }
        p.runnable = r
        handler.postDelayed(r, 420L)
    }

    private fun scheduleRepeat(p: Ptr, onRepeat: () -> Unit) {
        val r = object : Runnable {
            override fun run() {
                if (Themes.isEmoThemeId(theme.id)) {
                    emoAnimator.onKeyTap(0.8f, 0.5f, isBackspace = true)
                }
                onRepeat()
                handler.postDelayed(this, 45L)
            }
        }
        p.runnable = r
        handler.postDelayed(r, 380L)
    }

    private fun scheduleLong(p: Ptr) {
        val r = Runnable {
            val b = p.box
            if (b != null) {
                p.consumed = true
                when (b.key.type) {
                    KeyType.CHAR -> {
                        if (b.key.extras.isNotEmpty()) openOptions(p, b)
                        else b.key.alt?.let { listener?.onText(it) }
                    }
                    KeyType.SPACE -> listener?.onSpaceLongPress()
                    KeyType.LANG -> listener?.onLayoutToggle()
                    else -> {}
                }
                listener?.onFeedback()
                invalidate()
            }
        }
        p.runnable = r
        handler.postDelayed(r, 330L)
    }

    private fun clearRunnable(p: Ptr) {
        p.runnable?.let { handler.removeCallbacks(it) }
        p.runnable = null
    }

    fun cancelAll() {
        for (i in 0 until ptrs.size()) clearRunnable(ptrs.valueAt(i))
        ptrs.clear()
    }

    private fun publishImeBounds(visible: Boolean) {
        if (!visible || !isAttachedToWindow || height <= 0) {
            OverlayEnvironmentMonitor.updateImeBounds(visible = false, imeTopY = 0, imeHeightPx = 0)
            return
        }
        post {
            if (!isAttachedToWindow || windowVisibility != VISIBLE || height <= 0) {
                OverlayEnvironmentMonitor.updateImeBounds(visible = false, imeTopY = 0, imeHeightPx = 0)
            } else {
                getLocationOnScreen(imeScreenLoc)
                OverlayEnvironmentMonitor.updateImeBounds(
                    visible = true,
                    imeTopY = imeScreenLoc[1],
                    imeHeightPx = height,
                )
            }
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (changed && isAttachedToWindow && windowVisibility == VISIBLE) {
            publishImeBounds(visible = true)
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        // কিবোর্ড আবার দেখালে Settings-এর নতুন effects level ও EMO স্কিন/মোড নেয়
        if (visibility == VISIBLE) {
            fx.level = EffectsConfig.level(context)
            publishImeBounds(visible = true)
            if (Themes.isEmoThemeId(theme.id)) {
                applyTheme()
            }
        } else {
            publishImeBounds(visible = false)
            fx.clear()
            PerfRecorder.clearPendingDown()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        com.emokeys.app.robot.EmoRoamingOverlayController.init(context)
        EmoBrainHub.addListener(emoHubListener)
        publishImeBounds(visible = windowVisibility == VISIBLE && height > 0)
        if (Themes.isEmoThemeId(theme.id)) {
            applyTheme()
        }
    }

    override fun onDetachedFromWindow() {
        publishImeBounds(visible = false)
        EmoBrainHub.removeListener(emoHubListener)
        fx.clear()
        PerfRecorder.clearPendingDown()
        cancelAll()
        super.onDetachedFromWindow()
    }

    private fun fire(k: Key) {
        val l = listener ?: return
        when (k.type) {
            KeyType.CHAR -> {
                l.onText(displayLabel(k))
                if (shift == SHIFT_ON) shift = SHIFT_OFF
            }
            KeyType.SPACE -> l.onSpace()
            KeyType.ENTER -> l.onEnter()
            KeyType.LANG -> l.onSwitchLang()
            KeyType.SYMBOLS -> l.onSymbols(1)
            KeyType.SYMBOLS2 -> l.onSymbols(2)
            KeyType.ABC -> l.onSymbols(0)
            KeyType.SNIPPET -> l.onSnippet(k.alt ?: k.label)
            KeyType.EMOJI -> l.onEmojiToggle()
            KeyType.NOTEPAD -> l.onNotepad()
            KeyType.TRANSLATE -> l.onTranslate()
            KeyType.MIC -> l.onVoice()
            KeyType.ASSISTANT -> l.onAssistant()
            KeyType.SECRET -> l.onSecretToggle()
            KeyType.EDIT_LEFT -> l.onEditLeft()
            KeyType.EDIT_RIGHT -> l.onEditRight()
            KeyType.EDIT_UP -> l.onEditUp()
            KeyType.EDIT_DOWN -> l.onEditDown()
            KeyType.EDIT_SELECT -> l.onEditSelectToggle()
            KeyType.EDIT_SELECT_ALL -> l.onEditSelectAll()
            KeyType.EDIT_COPY -> l.onEditCopy()
            KeyType.EDIT_PASTE -> l.onEditPaste()
            KeyType.EDIT_HOME -> l.onEditHome()
            KeyType.EDIT_END -> l.onEditEnd()
            KeyType.NUMPAD_TOGGLE_DIGITS -> l.onNumPadDigitModeToggle()
            KeyType.SHIFT -> {
                val now = SystemClock.uptimeMillis()
                shift = when {
                    shift == SHIFT_CAPS -> SHIFT_OFF
                    shift == SHIFT_ON && now - lastShiftTap < 350L -> SHIFT_CAPS
                    shift == SHIFT_ON -> SHIFT_OFF
                    else -> SHIFT_ON
                }
                lastShiftTap = now
            }
            else -> {}
        }
    }

    private fun activeDrawerPressedHit(): KeyboardToolDrawerRenderer.Hit? {
        for (i in 0 until ptrs.size()) {
            val p = ptrs.valueAt(i)
            if (p.inDrawer && p.drawerHit != null) return p.drawerHit
        }
        return null
    }

    private fun drawerPalette(): KeyboardToolDrawerRenderer.Palette =
        KeyboardToolDrawerRenderer.Palette(
            bg = bgC,
            key = keyC,
            fn = fnC,
            shadow = shadowC,
            text = textC,
            hint = hintC,
            press = pressC,
            accent = accentC,
            onAccent = theme.onAccent,
            border = borderC,
            pill = pillC,
            pillStroke = pillStrokeC,
            badgeBg = badgeBgC,
            actionBg = actionBgC,
            isDark = theme.dark,
        )

    private fun drawDrawerTileIcon(
        c: Canvas,
        item: KeyboardToolDrawerRenderer.ToolItemId,
        cx: Float,
        cy: Float,
        color: Int,
        scale: Float,
    ) {
        val s = (scale * keyIconScale).coerceIn(0.60f, 1.05f)
        when (item) {
            KeyboardToolDrawerRenderer.ToolItemId.EMOJI -> drawEmojiIcon(c, cx, cy, color, s)
            KeyboardToolDrawerRenderer.ToolItemId.NOTEPAD -> drawNotepadIcon(c, cx, cy, color, s)
            KeyboardToolDrawerRenderer.ToolItemId.TEXT_EDIT -> drawTextEditIcon(c, cx, cy, color, s)
            KeyboardToolDrawerRenderer.ToolItemId.NUMPAD -> drawNumPadIcon(c, cx, cy, color, s)
            KeyboardToolDrawerRenderer.ToolItemId.TRANSLATE -> drawTranslateIcon(c, cx, cy, color, s)
            KeyboardToolDrawerRenderer.ToolItemId.ASSISTANT -> drawAssistantIcon(c, cx, cy, color, s)
            KeyboardToolDrawerRenderer.ToolItemId.AUTO_REPLY -> drawAutoReplyIcon(c, cx, cy, color, s, active = afkActive)
            KeyboardToolDrawerRenderer.ToolItemId.SECRET -> drawLockIcon(c, cx, cy, color, s)
            KeyboardToolDrawerRenderer.ToolItemId.AI_THEME -> drawAiThemeIcon(c, cx, cy, color, s)
            KeyboardToolDrawerRenderer.ToolItemId.STYLE_SWITCH -> toolDrawer.drawStyleSwitchGlyph(c, cx, cy, color, s)
        }
    }

    private fun dispatchDrawerHit(hit: KeyboardToolDrawerRenderer.Hit) {
        listener?.onFeedback()
        when (hit) {
            KeyboardToolDrawerRenderer.Hit.Close,
            KeyboardToolDrawerRenderer.Hit.DismissScrim -> setToolDrawerExpanded(false)
            KeyboardToolDrawerRenderer.Hit.StyleCycle -> cycleToolDrawerStyle()
            is KeyboardToolDrawerRenderer.Hit.Tool -> {
                val closeOverlay = toolDrawer.isModalOverlay()
                when (hit.item) {
                    KeyboardToolDrawerRenderer.ToolItemId.EMOJI -> {
                        if (closeOverlay) setToolDrawerExpanded(false, animate = false)
                        listener?.onEmojiToggle()
                    }
                    KeyboardToolDrawerRenderer.ToolItemId.NOTEPAD -> {
                        if (closeOverlay) setToolDrawerExpanded(false, animate = false)
                        listener?.onNotepad()
                    }
                    KeyboardToolDrawerRenderer.ToolItemId.TEXT_EDIT -> {
                        if (closeOverlay) setToolDrawerExpanded(false)
                        listener?.onTextEditToggle()
                    }
                    KeyboardToolDrawerRenderer.ToolItemId.NUMPAD -> {
                        if (closeOverlay) setToolDrawerExpanded(false)
                        listener?.onNumPadToggle()
                    }
                    KeyboardToolDrawerRenderer.ToolItemId.TRANSLATE -> {
                        if (closeOverlay) setToolDrawerExpanded(false)
                        listener?.onTranslate()
                    }
                    KeyboardToolDrawerRenderer.ToolItemId.ASSISTANT -> {
                        if (closeOverlay) setToolDrawerExpanded(false)
                        listener?.onAssistant()
                    }
                    KeyboardToolDrawerRenderer.ToolItemId.AUTO_REPLY -> {
                        if (closeOverlay) setToolDrawerExpanded(false)
                        listener?.onAfkToggle()
                    }
                    KeyboardToolDrawerRenderer.ToolItemId.SECRET -> {
                        if (closeOverlay) setToolDrawerExpanded(false)
                        listener?.onSecretToggle()
                    }
                    KeyboardToolDrawerRenderer.ToolItemId.AI_THEME -> {
                        setToolDrawerExpanded(false, animate = false)
                        listener?.onAiThemeStudio()
                    }
                    KeyboardToolDrawerRenderer.ToolItemId.STYLE_SWITCH -> cycleToolDrawerStyle()
                }
            }
        }
    }

    private fun toQuickAction(item: KeyboardToolDrawerRenderer.ToolItemId): QuickAction? = when (item) {
        KeyboardToolDrawerRenderer.ToolItemId.EMOJI -> QuickAction.EMOJI
        KeyboardToolDrawerRenderer.ToolItemId.NOTEPAD -> QuickAction.NOTEPAD
        KeyboardToolDrawerRenderer.ToolItemId.TEXT_EDIT -> QuickAction.TEXT_EDIT
        KeyboardToolDrawerRenderer.ToolItemId.NUMPAD -> QuickAction.NUMPAD
        KeyboardToolDrawerRenderer.ToolItemId.TRANSLATE -> QuickAction.TRANSLATE
        KeyboardToolDrawerRenderer.ToolItemId.ASSISTANT -> QuickAction.ASSISTANT
        KeyboardToolDrawerRenderer.ToolItemId.AUTO_REPLY -> QuickAction.AUTO_REPLY
        KeyboardToolDrawerRenderer.ToolItemId.SECRET -> QuickAction.SECRET
        KeyboardToolDrawerRenderer.ToolItemId.AI_THEME -> QuickAction.AI_THEME
        KeyboardToolDrawerRenderer.ToolItemId.STYLE_SWITCH -> null
    }

    companion object {
        private const val SHIFT_OFF = 0
        private const val SHIFT_ON = 1
        private const val SHIFT_CAPS = 2
        private const val MAX_WAVES = 6
        private const val WAVE_DUR_MS = 420L
    }
}
