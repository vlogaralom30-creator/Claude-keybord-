package com.banglakeys.app

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.banglakeys.app.robot.BlinkAnimator
import com.banglakeys.app.robot.EmoBrainHub
import com.banglakeys.app.robot.FaceId
import com.banglakeys.app.robot.FaceRenderer
import kotlin.math.hypot

/**
 * Unified Floating EMO Companion Overlay Button & Expandable Live Card.
 *
 * Replaces the old side-edge bar with a free-floating draggable EMO buddy orb that listens silently
 * and expands smoothly to display live Bangla/English transcript, real-time matched command chips,
 * multi-step task progress checklists, and Gemini Voice Q&A answers.
 */
class CommandOverlayManager(
    private val ctx: Context,
    private val onConfirmClick: () -> Unit,
    private val onCancelClick: () -> Unit,
    private val onStopFlowClick: () -> Unit,
    private val onPttTriggerClick: () -> Unit,
    private val onDismissOrSleepClick: () -> Unit,
    private val onSuggestionClick: (LiveCommandSuggester.CommandSuggestion) -> Unit = {},
    private val onCycleLangClick: () -> Unit = {},
    private val onAfkToggleClick: () -> Unit = {},
    private val onAfkPresetClick: (AfkAutoChatAgent.AwayReasonPreset) -> Unit = {},
    private val onAfkStopClick: () -> Unit = {},
    private val onAfkToneCycleClick: () -> Unit = {},
    private val onAfkMoodCycleClick: () -> Unit = {},
    private val onStopSpeechClick: () -> Unit = {},
    private val onContinueListenClick: () -> Unit = {},
    private val onOpenAccessibilityClick: () -> Unit = {}
) {

    sealed class OverlayState {
        data class Dormant(val isBangla: Boolean) : OverlayState()

        data class Listening(
            val partialText: String,
            val awakeSec: Int?,
            val isPtt: Boolean,
            val suggestions: List<LiveCommandSuggester.CommandSuggestion> = emptyList(),
            val langMode: VoiceLangMode = VoiceLangMode.AUTO_BILINGUAL,
            val audioLevel: Float = 0f,
            val isThinking: Boolean = false
        ) : OverlayState()

        data class Interrupted(
            val previousReplySnippet: String = "",
            val langMode: VoiceLangMode = VoiceLangMode.AUTO_BILINGUAL
        ) : OverlayState()

        data class AwaitingConfirm(
            val heardText: String,
            val actionSummary: String,
            val question: String
        ) : OverlayState()

        data class RunningFlow(
            val appLabel: String,
            val stepStatus: String,
            val steps: List<TaskPlanner.TaskStep> = emptyList(),
            val canBargeIn: Boolean = true
        ) : OverlayState()

        data class QaAnswer(
            val questionText: String,
            val answerText: String,
            val modelLabel: String = "Gemini"
        ) : OverlayState()

        data class JarvisSpeaking(
            val heardText: String,
            val spokenReply: String,
            val keepListening: Boolean,
            val steps: List<TaskPlanner.TaskStep> = emptyList(),
            val modelLabel: String = "EMO Jarvis",
            val showAccessibilityButton: Boolean = false
        ) : OverlayState()

        data class ResultFeedback(
            val heardText: String?,
            val commandSummary: String?,
            val message: String,
            val isSuccess: Boolean,
            val canRetry: Boolean,
            val suggestions: List<LiveCommandSuggester.CommandSuggestion> = emptyList(),
            val showAccessibilityButton: Boolean = false
        ) : OverlayState()
    }

    private data class HudPalette(
        val surface: Int,
        val surfaceAlt: Int,
        val border: Int,
        val text: Int,
        val subText: Int,
        val primary: Int,
        val primarySoft: Int,
        val violet: Int,
        val violetSoft: Int,
        val ok: Int,
        val okSoft: Int,
        val warn: Int,
        val warnSoft: Int,
        val danger: Int,
        val dangerSoft: Int
    )

    private val wm: WindowManager? =
        ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var rootContainer: LinearLayout? = null
    private var currentLp: WindowManager.LayoutParams? = null
    private var attached = false
    private var currentState: OverlayState? = null
    private var userExpanded = false
    private var autoResetRunnable: Runnable? = null

    fun isOverlayPermittedAndEnabled(): Boolean =
        AssistantPrefs.overlayHudEnabled(ctx) && AssistantSetup.canOverlay(ctx)

    fun currentOverlayState(): OverlayState? = currentState

    fun isExpanded(): Boolean = userExpanded

    fun isCompactTab(state: OverlayState): Boolean {
        if (userExpanded) return false
        return when (state) {
            is OverlayState.Dormant -> true
            is OverlayState.Listening -> !state.isPtt && state.awakeSec == null && state.partialText.isBlank()
            else -> false
        }
    }

    fun render(state: OverlayState) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post { render(state) }
            return
        }
        cancelAutoReset()
        if (state is OverlayState.Dormant || state is OverlayState.ResultFeedback) {
            userExpanded = false
        }
        currentState = state

        if (!isOverlayPermittedAndEnabled()) {
            detach()
            return
        }

        ensureAttached(state)
        val container = rootContainer ?: return
        bindState(container, state)
        syncWindowPosition(state)
    }

    fun renderResultWithAutoReset(
        state: OverlayState.ResultFeedback,
        resetAfterMs: Long = 2600L,
        nextStateSupplier: () -> OverlayState?
    ) {
        render(state)
        if (resetAfterMs <= 0L) return
        val r = Runnable {
            userExpanded = false
            val next = nextStateSupplier()
            if (next != null) render(next) else hide()
        }
        autoResetRunnable = r
        handler.postDelayed(r, resetAfterMs)
    }

    fun renderQaWithAutoReset(
        state: OverlayState.QaAnswer,
        resetAfterMs: Long = 10_000L,
        nextStateSupplier: () -> OverlayState?
    ) {
        render(state)
        if (resetAfterMs <= 0L) return
        val r = Runnable {
            userExpanded = false
            val next = nextStateSupplier()
            if (next != null) render(next) else hide()
        }
        autoResetRunnable = r
        handler.postDelayed(r, resetAfterMs)
    }

    fun renderJarvisWithAutoReset(
        state: OverlayState.JarvisSpeaking,
        resetAfterMs: Long = 10_000L,
        nextStateSupplier: () -> OverlayState?
    ) {
        render(state)
        if (resetAfterMs <= 0L) return
        val r = Runnable {
            userExpanded = false
            val next = nextStateSupplier()
            if (next != null) render(next) else hide()
        }
        autoResetRunnable = r
        handler.postDelayed(r, resetAfterMs)
    }

    fun refreshPosition() {
        val state = currentState ?: return
        if (attached) syncWindowPosition(state)
    }

    fun hide() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post { hide() }
            return
        }
        cancelAutoReset()
        userExpanded = false
        currentState = null
        detach()
    }

    /** Robolectric বা UI preview-র জন্য সরাসরি root View তৈরি করে দেয়। */
    fun buildViewForState(state: OverlayState): View {
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            tag = "overlay_root"
        }
        bindState(box, state)
        return box
    }

    private fun cancelAutoReset() {
        autoResetRunnable?.let { handler.removeCallbacks(it) }
        autoResetRunnable = null
    }

    private fun screenW(): Int = ctx.resources.displayMetrics.widthPixels.coerceAtLeast(dp(240))
    private fun screenH(): Int = ctx.resources.displayMetrics.heightPixels.coerceAtLeast(dp(360))

    private fun verticalBounds(): Pair<Int, Int> {
        val minY = statusBarTopOffset() + dp(12)
        val maxY = (screenH() - dp(150)).coerceAtLeast(minY + dp(40))
        return minY to maxY
    }

    private fun expandedCardWidth(): Int =
        minOf(screenW() - dp(24), dp(312)).coerceAtLeast(dp(220))

    private fun computeYForRatio(ratio: Float): Int {
        val (minY, maxY) = verticalBounds()
        return (minY + (maxY - minY) * ratio.coerceIn(
            AssistantPrefs.MIN_OVERLAY_Y_RATIO,
            AssistantPrefs.MAX_OVERLAY_Y_RATIO
        )).toInt().coerceIn(minY, maxY)
    }

    private fun ensureAttached(state: OverlayState) {
        val manager = wm ?: return
        if (attached && rootContainer != null && currentLp != null) return

        val container = rootContainer ?: LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            tag = "overlay_root"
        }
        rootContainer = container

        val type = if (Build.VERSION.SDK_INT >= 26) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        populateDockParams(lp, state)
        currentLp = lp

        try {
            manager.addView(container, lp)
            attached = true
        } catch (e: Exception) {
            AssistantLog.w("CommandOverlayManager addView failed", e)
            attached = false
        }
    }

    private fun populateDockParams(lp: WindowManager.LayoutParams, state: OverlayState) {
        val sw = screenW()
        val compact = isCompactTab(state)
        val edge = AssistantPrefs.overlayEdge(ctx)
        val storedXRatio = AssistantPrefs.overlayXRatio(ctx)

        lp.width = if (compact) WindowManager.LayoutParams.WRAP_CONTENT else expandedCardWidth()
        lp.height = WindowManager.LayoutParams.WRAP_CONTENT
        lp.y = computeYForRatio(AssistantPrefs.overlayYRatio(ctx))

        if (compact && storedXRatio != null) {
            val orbW = dp(64)
            val maxX = (sw - orbW - dp(8)).coerceAtLeast(dp(8))
            lp.gravity = Gravity.TOP or Gravity.LEFT
            lp.x = (dp(8) + (maxX - dp(8)) * storedXRatio).toInt().coerceIn(dp(8), maxX)
        } else if (compact) {
            lp.gravity = Gravity.TOP or if (edge == OverlayEdge.LEFT) Gravity.LEFT else Gravity.RIGHT
            lp.x = dp(12)
        } else {
            lp.gravity = Gravity.TOP or if (edge == OverlayEdge.LEFT) Gravity.LEFT else Gravity.RIGHT
            lp.x = dp(12)
        }
    }

    private fun syncWindowPosition(state: OverlayState) {
        val manager = wm ?: return
        val container = rootContainer ?: return
        val lp = currentLp ?: return
        if (!attached) return
        populateDockParams(lp, state)
        try {
            manager.updateViewLayout(container, lp)
        } catch (e: Exception) {
            AssistantLog.w("CommandOverlayManager updateViewLayout failed", e)
        }
    }

    private fun detach() {
        val manager = wm
        val container = rootContainer
        if (attached && manager != null && container != null) {
            try {
                manager.removeViewImmediate(container)
            } catch (_: Exception) {
            }
        }
        attached = false
        rootContainer = null
        currentLp = null
    }

    private fun statusBarTopOffset(): Int {
        val resId = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) ctx.resources.getDimensionPixelSize(resId) else dp(24)
    }

    private fun dp(v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(1)

    private fun palette(): HudPalette = HudPalette(
        surface = 0xF50B0F19.toInt(),
        surfaceAlt = 0xFF131B2E.toInt(),
        border = 0x777C5CFF,
        text = 0xFFF3F6FF.toInt(),
        subText = 0xFF9EB4D0.toInt(),
        primary = 0xFF36D1FF.toInt(),
        primarySoft = 0xFF0E2938.toInt(),
        violet = 0xFF9B7BFF.toInt(),
        violetSoft = 0xFF211A3D.toInt(),
        ok = 0xFF22E58A.toInt(),
        okSoft = 0xFF0D2E20.toInt(),
        warn = 0xFFFFC857.toInt(),
        warnSoft = 0xFF35280D.toInt(),
        danger = 0xFFFF5A6E.toInt(),
        dangerSoft = 0xFF351218.toInt()
    )

    private fun pillBg(fill: Int, radiusDp: Int, stroke: Int? = null, strokeDp: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fill)
            if (stroke != null) setStroke(dp(strokeDp), stroke)
        }

    private fun orbBg(fill: Int, stroke: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fill)
            setStroke(dp(2), stroke)
        }

    private fun rippleView(view: View, fill: Int, radiusDp: Int, stroke: Int? = null) {
        val base = pillBg(fill, radiusDp, stroke)
        view.background = RippleDrawable(ColorStateList.valueOf(0x337C5CFF), base, null)
        view.isClickable = true
        view.isFocusable = false
    }

    private fun makeVisor(
        face: FaceId,
        accent: Int,
        sleeping: Boolean = false,
        wDp: Int = 44,
        hDp: Int = 30,
        marginEndDp: Int = 8,
        followBrain: Boolean = false
    ): EmoHudFaceView = EmoHudFaceView(ctx, face, accent, sleeping, followBrain).apply {
        layoutParams = LinearLayout.LayoutParams(dp(wDp), dp(hDp)).apply {
            marginEnd = dp(marginEndDp)
        }
    }

    private class EmoHudFaceView(
        context: Context,
        private val face: FaceId,
        accentColor: Int,
        private val sleeping: Boolean = false,
        private val followBrain: Boolean = false
    ) : View(context) {
        private val blink = BlinkAnimator()
        private val platePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF060A10.toInt()
        }
        private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (accentColor and 0x00FFFFFF) or (0x88 shl 24)
            style = Paint.Style.STROKE
            strokeWidth = (1.3f * context.resources.displayMetrics.density).coerceAtLeast(1f)
        }
        private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (width <= 0 || height <= 0) return
            val w = width.toFloat()
            val h = height.toFloat()
            val activeFace = if (followBrain) EmoBrainHub.brain.mood else face
            val isSleep = if (followBrain) EmoBrainHub.brain.sleeping else sleeping
            FaceRenderer.draw(
                canvas = canvas,
                face = activeFace,
                cx = w / 2f,
                cy = h / 2f,
                plateW = w * 0.94f,
                plateH = h * 0.92f,
                eyeGap = w * 0.41f,
                eyeSize = h * 0.34f,
                blink = if (isSleep) 0.78f else blink.tick(),
                eyePaint = eyePaint,
                platePaint = platePaint,
                plateOutline = outlinePaint,
                glow = true
            )
            if (isAttachedToWindow) {
                postInvalidateOnAnimation()
            }
        }
    }

    private fun bindState(root: LinearLayout, state: OverlayState) {
        root.removeAllViews()
        val p = palette()

        if (isCompactTab(state)) {
            bindFloatingEmoButton(root, p, state)
            return
        }

        val borderColor = when (state) {
            is OverlayState.AwaitingConfirm -> p.warn
            is OverlayState.Interrupted -> p.warn
            is OverlayState.RunningFlow -> p.primary
            is OverlayState.QaAnswer -> p.violet
            is OverlayState.JarvisSpeaking -> p.primary
            is OverlayState.ResultFeedback -> if (state.isSuccess) p.ok else p.danger
            is OverlayState.Listening -> when {
                state.isThinking -> p.violet
                AfkAutoChatAgent.isEnabled() -> p.warn
                else -> p.primary
            }
            is OverlayState.Dormant -> if (AfkAutoChatAgent.isEnabled()) p.warn else p.border
        }

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            tag = "floating_emo_live_card"
            background = pillBg(p.surface, 22, borderColor)
            elevation = dp(12).toFloat()
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }

        when (state) {
            is OverlayState.Dormant -> bindDormantExpanded(card, p)
            is OverlayState.Listening -> bindListening(card, p, state)
            is OverlayState.Interrupted -> bindInterrupted(card, p, state)
            is OverlayState.AwaitingConfirm -> bindConfirm(card, p, state)
            is OverlayState.RunningFlow -> bindRunning(card, p, state)
            is OverlayState.QaAnswer -> bindQaAnswer(card, p, state)
            is OverlayState.JarvisSpeaking -> bindJarvisSpeaking(card, p, state)
            is OverlayState.ResultFeedback -> bindFeedback(card, p, state)
        }

        attachDragSupport(card, onTap = null)
        root.addView(card)
    }

    /**
     * Unified Free-Floating Draggable EMO Companion Button (replaces the old side-edge bar).
     * Tap to expand/speak, drag anywhere on screen freely.
     */
    private fun bindFloatingEmoButton(root: LinearLayout, p: HudPalette, state: OverlayState) {
        val isListeningStandby = state is OverlayState.Listening
        val afk = AfkAutoChatAgent.state.value
        val isAfk = afk.enabled
        val ringColor = when {
            isAfk -> p.warn
            isListeningStandby -> p.ok
            else -> p.violet
        }
        val visorFace = when {
            isAfk -> FaceId.SMILE
            isListeningStandby -> FaceId.NORMAL
            else -> EmoBrainHub.brain.mood
        }
        val eyeAccent = if (isAfk) p.warn else p.primary
        val dotColor = when {
            isAfk -> p.warn
            isListeningStandby -> p.ok
            else -> p.primary
        }
        val labelColor = when {
            isAfk -> p.warn
            isListeningStandby -> p.ok
            else -> p.subText
        }
        val labelText = when {
            isAfk && afk.countdownSec > 0 -> "AFK ${afk.countdownSec}s"
            isAfk -> "AFK"
            isListeningStandby -> "EMO"
            else -> "MIC"
        }

        val orb = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            tag = "floating_emo_buddy_btn"
            minimumWidth = dp(60)
            minimumHeight = dp(60)
            setPadding(dp(8), dp(8), dp(8), dp(6))
            background = orbBg(p.surface, ringColor)
            elevation = dp(10).toFloat()
            contentDescription = when {
                isAfk -> "Floating EMO AFK Auto-Reply active"
                isListeningStandby -> "Floating EMO assistant listening"
                else -> "Tap floating EMO buddy to speak"
            }
        }

        orb.addView(
            makeVisor(
                face = visorFace,
                accent = eyeAccent,
                sleeping = !isListeningStandby && !isAfk && EmoBrainHub.brain.sleeping,
                wDp = 42,
                hDp = 28,
                marginEndDp = 0,
                followBrain = !isListeningStandby && !isAfk
            )
        )

        val statusRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(2) }
        }
        statusRow.addView(View(ctx).apply {
            background = pillBg(dotColor, 99)
            layoutParams = LinearLayout.LayoutParams(dp(6), dp(6)).apply { marginEnd = dp(4) }
        })
        statusRow.addView(TextView(ctx).apply {
            text = labelText
            textSize = 9f
            setTypeface(null, Typeface.BOLD)
            setTextColor(labelColor)
        })
        orb.addView(statusRow)

        attachDragSupport(orb) {
            userExpanded = true
            if (state is OverlayState.Dormant && !isAfk) {
                onPttTriggerClick()
            } else {
                render(state)
            }
        }
        root.addView(orb)
    }

    private fun collapseToFloatingButton() {
        val state = currentState ?: return
        userExpanded = false
        if (state is OverlayState.Listening && (state.isPtt || state.awakeSec != null)) {
            onDismissOrSleepClick()
        } else {
            render(state)
        }
    }

    private fun attachDragSupport(view: View, onTap: (() -> Unit)?) {
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var dragging = false
        val slopPx = dp(8).toFloat()

        view.setOnTouchListener { v, ev ->
            val manager = wm
            val container = rootContainer
            val lp = currentLp
            if (manager == null || container == null || lp == null || !attached) {
                if (ev.actionMasked == MotionEvent.ACTION_UP && onTap != null) {
                    onTap()
                    return@setOnTouchListener true
                }
                return@setOnTouchListener false
            }

            val sw = screenW()
            val (minY, maxY) = verticalBounds()
            val cw = container.width.coerceAtLeast(v.width).coerceAtLeast(dp(56))

            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    val currentEdge = AssistantPrefs.overlayEdge(ctx)
                    startX = if ((lp.gravity and Gravity.RIGHT) == Gravity.RIGHT) {
                        (sw - cw - lp.x).coerceIn(dp(8), (sw - cw - dp(8)).coerceAtLeast(dp(8)))
                    } else if ((lp.gravity and Gravity.LEFT) == Gravity.LEFT) {
                        lp.x.coerceIn(dp(8), (sw - cw - dp(8)).coerceAtLeast(dp(8)))
                    } else {
                        if (currentEdge == OverlayEdge.RIGHT) (sw - cw - dp(12)) else dp(12)
                    }
                    startY = lp.y.coerceIn(minY, maxY)
                    dragging = false
                    return@setOnTouchListener onTap != null
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    if (!dragging && hypot(dx.toDouble(), dy.toDouble()) > slopPx) {
                        dragging = true
                        lp.gravity = Gravity.TOP or Gravity.LEFT
                    }
                    if (dragging) {
                        lp.x = (startX + dx.toInt()).coerceIn(dp(8), (sw - cw - dp(8)).coerceAtLeast(dp(8)))
                        lp.y = (startY + dy.toInt()).coerceIn(minY, maxY)
                        try {
                            manager.updateViewLayout(container, lp)
                        } catch (_: Exception) {
                        }
                        return@setOnTouchListener true
                    }
                    return@setOnTouchListener false
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        val minX = dp(8)
                        val maxX = (sw - cw - dp(8)).coerceAtLeast(minX + 1)
                        val xRatio = ((lp.x - minX).toFloat() / (maxX - minX).coerceAtLeast(1).toFloat())
                            .coerceIn(0.0f, 1.0f)
                        val centerX = lp.x + cw / 2
                        val newEdge = if (centerX < sw / 2) OverlayEdge.LEFT else OverlayEdge.RIGHT
                        val denom = (maxY - minY).coerceAtLeast(1).toFloat()
                        val newRatio = ((lp.y - minY) / denom).coerceIn(
                            AssistantPrefs.MIN_OVERLAY_Y_RATIO,
                            AssistantPrefs.MAX_OVERLAY_Y_RATIO
                        )
                        AssistantPrefs.setOverlayXRatio(ctx, xRatio)
                        AssistantPrefs.setOverlayEdge(ctx, newEdge)
                        AssistantPrefs.setOverlayYRatio(ctx, newRatio)
                        currentState?.let {
                            bindState(container, it)
                            syncWindowPosition(it)
                        }
                        dragging = false
                        return@setOnTouchListener true
                    } else if (ev.actionMasked == MotionEvent.ACTION_UP && onTap != null) {
                        onTap()
                        return@setOnTouchListener true
                    }
                    return@setOnTouchListener false
                }
            }
            false
        }
    }

    private fun langChipLabel(mode: VoiceLangMode): String = when (mode) {
        VoiceLangMode.AUTO_BILINGUAL -> "BN+EN"
        VoiceLangMode.BANGLA -> "বাংলা"
        VoiceLangMode.ENGLISH -> "EN"
    }

    private fun bindDormantExpanded(card: LinearLayout, p: HudPalette) {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
        }

        val tapArea = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            tag = "overlay_tap_to_talk"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            rippleView(this, p.surfaceAlt, 14)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setOnClickListener { onPttTriggerClick() }
        }

        tapArea.addView(
            makeVisor(
                face = EmoBrainHub.brain.mood,
                accent = p.primary,
                sleeping = EmoBrainHub.brain.sleeping,
                wDp = 42,
                hDp = 28,
                marginEndDp = 8
            )
        )
        tapArea.addView(TextView(ctx).apply {
            val isBn = AppLocale.isBangla(ctx)
            text = if (isBn) "EMO-কে বলতে ট্যাপ করুন" else "Tap to talk to EMO"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.text)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        row.addView(tapArea)

        row.addView(buildMiniIconButton(AssistantIcons.Kind.MINIMIZE, p.subText, p.surfaceAlt, "Collapse floating EMO button") {
            collapseToFloatingButton()
        })
        card.addView(row)
        addAfkControlSection(card, p, AppLocale.isBangla(ctx))
    }

    private fun bindListening(card: LinearLayout, p: HudPalette, state: OverlayState.Listening) {
        val topRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val listenFace = when {
            state.isThinking -> FaceId.STARE
            state.isPtt || state.awakeSec != null || state.partialText.isNotBlank() -> FaceId.CURIOUS
            else -> FaceId.NORMAL
        }
        val listenAccent = if (state.isThinking) p.violet else p.primary
        topRow.addView(makeVisor(face = listenFace, accent = listenAccent, wDp = 42, hDp = 28, marginEndDp = 8))

        val isBn = AppLocale.isBangla(ctx)
        val statusLabel = when {
            state.isThinking -> if (isBn) "Jarvis ভাবছে…" else "Jarvis Thinking…"
            state.isPtt -> if (isBn) "শুনছি (লাইভ ভয়েস)" else "Listening Live"
            state.awakeSec != null && state.awakeSec > 0 ->
                if (isBn) "কথা বলুন (${state.awakeSec}s)" else "Conversing (${state.awakeSec}s)"
            else -> if (isBn) "\"Hey EMO\" বলে বলুন" else "Say \"Hey EMO\""
        }
        topRow.addView(TextView(ctx).apply {
            tag = "overlay_listen_status_label"
            text = statusLabel
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(listenAccent)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })

        // Interactive bilingual mode toggle chip (BN+EN / বাংলা / EN)
        val langBtn = TextView(ctx).apply {
            text = langChipLabel(state.langMode)
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.violet)
            tag = "overlay_lang_toggle"
            contentDescription = "Switch voice language"
            gravity = Gravity.CENTER
            minimumHeight = dp(36)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            rippleView(this, p.violetSoft, 10, p.border)
            setOnClickListener { onCycleLangClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(4) }
        }
        topRow.addView(langBtn)

        if (!state.isPtt && state.awakeSec == null && state.partialText.isBlank()) {
            topRow.addView(
                buildMiniIconButton(AssistantIcons.Kind.MIC, p.primary, p.primarySoft, "Speak command now") {
                    onPttTriggerClick()
                }.apply {
                    (layoutParams as? LinearLayout.LayoutParams)?.marginEnd = dp(4)
                }
            )
        }

        topRow.addView(
            buildMiniIconButton(AssistantIcons.Kind.MINIMIZE, p.subText, p.surfaceAlt, "Collapse floating EMO button") {
                collapseToFloatingButton()
            }
        )
        card.addView(topRow)

        // Live voice energy waveform bar when listening actively
        if (!state.isThinking && (state.isPtt || state.awakeSec != null)) {
            val meterTrack = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                tag = "overlay_mic_level_bar"
                background = pillBg(p.surfaceAlt, 99)
                setPadding(dp(2), dp(2), dp(2), dp(2))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(7)
                ).apply { topMargin = dp(6) }
            }
            val fillFraction = state.audioLevel.coerceIn(0.08f, 1f)
            meterTrack.addView(View(ctx).apply {
                background = pillBg(p.ok, 99)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, fillFraction)
            })
            if (fillFraction < 1f) {
                meterTrack.addView(View(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f - fillFraction)
                })
            }
            card.addView(meterTrack)
        }

        // Live speech transcript display
        val transcriptText = state.partialText.trim()
        card.addView(TextView(ctx).apply {
            tag = "overlay_live_transcript"
            text = if (transcriptText.isNotEmpty()) {
                "“$transcriptText”"
            } else {
                if (isBn) "আপনার কথা এখানে লাইভ দেখাবে…" else "Your spoken words will appear live here…"
            }
            textSize = if (transcriptText.isNotEmpty()) 14f else 12f
            setTypeface(null, if (transcriptText.isNotEmpty()) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(if (transcriptText.isNotEmpty()) p.text else p.subText)
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.START
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = pillBg(p.surfaceAlt, 12)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        })

        // Matched Command Suggestion Chips
        if (state.suggestions.isNotEmpty()) {
            addSuggestionChips(card, p, state.suggestions, isBn)
        }
        if (state.partialText.isBlank() || AfkAutoChatAgent.isEnabled()) {
            addAfkControlSection(card, p, isBn)
        }
    }

    private fun addAfkControlSection(card: LinearLayout, p: HudPalette, isBn: Boolean) {
        val afk = AfkAutoChatAgent.state.value
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            tag = "overlay_afk_section"
            background = pillBg(if (afk.enabled) p.warnSoft else p.surfaceAlt, 14, if (afk.enabled) p.warn else null)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }

        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(ctx).apply {
            text = if (isBn) {
                if (afk.enabled) "🤖 AFK অটো-চ্যাট চালু" else "🤖 AFK অটো-চ্যাট"
            } else {
                if (afk.enabled) "🤖 AFK Auto-Chat ON" else "🤖 AFK Auto-Chat"
            }
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (afk.enabled) p.warn else p.text)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })

        header.addView(TextView(ctx).apply {
            tag = "overlay_afk_toggle_btn"
            text = if (afk.enabled) {
                if (isBn) "ফিরে এসেছি" else "I'm Back"
            } else {
                if (isBn) "চালু করুন" else "Turn ON"
            }
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (afk.enabled) 0xFF1A1002.toInt() else p.warn)
            gravity = Gravity.CENTER
            minimumHeight = dp(36)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            rippleView(this, if (afk.enabled) p.warn else p.warnSoft, 10, p.warn)
            setOnClickListener {
                if (afk.enabled) onAfkStopClick() else onAfkToggleClick()
            }
        })
        box.addView(header)

        // Away Reason Preset chips
        val presetScroller = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        val presetRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val presets = AfkAutoChatAgent.AwayReasonPreset.values()
        for ((idx, preset) in presets.withIndex()) {
            val selected = afk.preset == preset
            presetRow.addView(TextView(ctx).apply {
                tag = "overlay_afk_preset_${preset.id}"
                text = if (isBn) preset.labelBn else preset.labelEn
                textSize = 11f
                setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (selected) p.warn else p.subText)
                gravity = Gravity.CENTER
                minimumHeight = dp(32)
                setPadding(dp(9), dp(4), dp(9), dp(4))
                rippleView(
                    this,
                    if (selected) p.warnSoft else p.surface,
                    10,
                    if (selected) p.warn else p.border
                )
                setOnClickListener { onAfkPresetClick(preset) }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx < presets.lastIndex) marginEnd = dp(5)
                }
            })
        }
        presetScroller.addView(presetRow)
        box.addView(presetScroller)

        // Quick Language + Mood selector pills row
        val metaRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        metaRow.addView(TextView(ctx).apply {
            tag = "overlay_afk_tone_btn"
            text = "🌐 " + if (isBn) afk.tone.labelBn else afk.tone.labelEn
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.primary)
            gravity = Gravity.CENTER
            minimumHeight = dp(32)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            rippleView(this, p.surface, 10, p.border)
            setOnClickListener { onAfkToneCycleClick() }
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            ).apply { marginEnd = dp(5) }
        })
        metaRow.addView(TextView(ctx).apply {
            tag = "overlay_afk_mood_btn"
            text = "${afk.detectedMood.emoji} " + if (isBn) afk.moodPreference.labelBn else afk.moodPreference.labelEn
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.violet)
            gravity = Gravity.CENTER
            minimumHeight = dp(32)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            rippleView(this, p.surface, 10, p.border)
            setOnClickListener { onAfkMoodCycleClick() }
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )
        })
        box.addView(metaRow)

        if (afk.enabled) {
            val statusLine = buildString {
                val app = afk.activeAppLabel.ifBlank { if (isBn) "চ্যাট খুঁজছে" else "Watching all chats" }
                append(app)
                if (afk.partnerName.isNotBlank()) {
                    append(" · ").append(afk.partnerName)
                }
                when (afk.phase) {
                    AfkAutoChatAgent.AfkPhase.READING_HISTORY ->
                        append(if (isBn) " · 📖 আগের চ্যাট পড়ছি…" else " · 📖 Reading earlier chat…")
                    AfkAutoChatAgent.AfkPhase.WAITING_DELAY ->
                        append(if (isBn) " · ${afk.detectedMood.emoji} ${afk.countdownSec}s পর রিপ্লাই…" else " · ${afk.detectedMood.emoji} Replying in ${afk.countdownSec}s…")
                    AfkAutoChatAgent.AfkPhase.THINKING_GEMINI ->
                        append(if (isBn) " · ${afk.detectedLanguage.labelBn} উত্তর লিখছি…" else " · Writing ${afk.detectedLanguage.labelEn} reply…")
                    AfkAutoChatAgent.AfkPhase.SENDING ->
                        append(if (isBn) " · পাঠানো হচ্ছে…" else " · Sending…")
                    else -> {
                        if (afk.historyMessagesRead > 0) {
                            append(if (isBn) " · ${afk.historyMessagesRead} মেসেজ পড়া" else " · ${afk.historyMessagesRead} msgs read")
                        }
                        if (afk.repliesSentCount > 0) {
                            append(if (isBn) " · ${afk.repliesSentCount}টি পাঠানো" else " · Sent ${afk.repliesSentCount}")
                        }
                    }
                }
            }
            box.addView(TextView(ctx).apply {
                tag = "overlay_afk_status_text"
                text = statusLine
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(p.text)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(6) }
            })
            if (afk.lastReplySent.isNotBlank()) {
                box.addView(TextView(ctx).apply {
                    text = if (isBn) "সর্বশেষ রিপ্লাই: “${afk.lastReplySent}”" else "Last sent: “${afk.lastReplySent}”"
                    textSize = 11f
                    setTextColor(p.subText)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(2) }
                })
            } else if (afk.lastError.isNotBlank()) {
                box.addView(TextView(ctx).apply {
                    text = afk.lastError
                    textSize = 11f
                    setTextColor(p.danger)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(2) }
                })
            }
        }

        card.addView(box)
    }

    private fun addSuggestionChips(
        card: LinearLayout,
        p: HudPalette,
        suggestions: List<LiveCommandSuggester.CommandSuggestion>,
        isBn: Boolean
    ) {
        card.addView(TextView(ctx).apply {
            text = if (isBn) "মিল পাওয়া কমান্ড (ট্যাপ করুন):" else "Matched commands (tap to run):"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.subText)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        })

        val scroller = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(5) }
        }
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            tag = "overlay_suggestion_row"
        }
        for ((idx, item) in suggestions.withIndex()) {
            val chip = TextView(ctx).apply {
                text = item.label(isBn)
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(p.primary)
                tag = "overlay_suggestion_chip_$idx"
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(38)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                rippleView(this, p.primarySoft, 14, p.primary)
                setOnClickListener { onSuggestionClick(item) }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx < suggestions.lastIndex) marginEnd = dp(6)
                }
            }
            row.addView(chip)
        }
        scroller.addView(row)
        card.addView(scroller)
    }

    private fun buildMiniIconButton(
        kind: AssistantIcons.Kind,
        tint: Int,
        bg: Int,
        cd: String,
        onClick: () -> Unit
    ): LinearLayout = LinearLayout(ctx).apply {
        gravity = Gravity.CENTER
        minimumWidth = dp(40)
        minimumHeight = dp(40)
        setPadding(dp(6), dp(6), dp(6), dp(6))
        contentDescription = cd
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        rippleView(this, bg, 12)
        setOnClickListener { onClick() }
        addView(ImageView(ctx).apply {
            setImageDrawable(AssistantIcons.drawable(ctx, kind, tint, 15))
        })
    }

    private fun bindConfirm(card: LinearLayout, p: HudPalette, state: OverlayState.AwaitingConfirm) {
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val isBn = AppLocale.isBangla(ctx)
        header.addView(makeVisor(face = FaceId.STARE, accent = p.warn, wDp = 42, hDp = 28, marginEndDp = 8))
        header.addView(TextView(ctx).apply {
            text = if (isBn) "EMO নিশ্চিত করছে" else "EMO Confirm"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.warn)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        card.addView(header)

        if (state.heardText.isNotBlank()) {
            card.addView(TextView(ctx).apply {
                text = if (isBn) "শোনা গেছে: “${state.heardText}”" else "Heard: “${state.heardText}”"
                textSize = 12f
                setTextColor(p.subText)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            })
        }

        card.addView(TextView(ctx).apply {
            text = state.actionSummary
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.text)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = pillBg(p.warnSoft, 10)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        })

        card.addView(TextView(ctx).apply {
            text = state.question
            textSize = 12.5f
            setTextColor(p.text)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        })

        val btnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }

        val cancelBtn = buildActionButton(
            kind = AssistantIcons.Kind.CLOSE,
            label = if (isBn) "বাতিল" else "Cancel",
            fg = p.danger,
            bg = p.dangerSoft
        ) { onCancelClick() }
        btnRow.addView(cancelBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(6)
        })

        val confirmBtn = buildActionButton(
            kind = AssistantIcons.Kind.CHECK_CIRCLE,
            label = if (isBn) "হ্যাঁ, চালান" else "Yes, Run",
            fg = 0xFF041A11.toInt(),
            bg = p.ok
        ) { onConfirmClick() }
        btnRow.addView(confirmBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(6)
        })

        card.addView(btnRow)
    }

    private fun bindInterrupted(card: LinearLayout, p: HudPalette, state: OverlayState.Interrupted) {
        val isBn = AppLocale.isBangla(ctx)
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(makeVisor(face = FaceId.CURIOUS, accent = p.warn, wDp = 42, hDp = 28, marginEndDp = 8))
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(ctx).apply {
            tag = "overlay_interrupted_badge"
            text = if (isBn) "⚡ কথা থামিয়ে আপনার কথা শুনছি…" else "⚡ Interrupted — Listening to you…"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.warn)
        })
        if (state.previousReplySnippet.isNotBlank()) {
            col.addView(TextView(ctx).apply {
                text = "“${state.previousReplySnippet.take(70)}…”"
                textSize = 11.5f
                setTextColor(p.subText)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        }
        row.addView(col)
        row.addView(
            buildMiniIconButton(AssistantIcons.Kind.CLOSE, p.subText, p.surfaceAlt, "Stop listening") {
                onDismissOrSleepClick()
            }
        )
        card.addView(row)
    }

    private fun bindRunning(card: LinearLayout, p: HudPalette, state: OverlayState.RunningFlow) {
        val isBn = AppLocale.isBangla(ctx)
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(makeVisor(face = FaceId.SQUEEZE, accent = p.primary, wDp = 42, hDp = 28, marginEndDp = 8))
        val textCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            addView(TextView(ctx).apply {
                text = state.appLabel
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(p.primary)
            })
            addView(TextView(ctx).apply {
                text = state.stepStatus
                textSize = 12f
                setTextColor(p.text)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            })
        }
        row.addView(textCol)

        if (state.canBargeIn) {
            row.addView(
                buildMiniIconButton(AssistantIcons.Kind.MIC, p.primary, p.primarySoft, "Speak to interrupt") {
                    onContinueListenClick()
                }.apply {
                    tag = "overlay_flow_barge_in"
                    (layoutParams as? LinearLayout.LayoutParams)?.marginEnd = dp(6)
                }
            )
        }

        val stopBtn = buildActionButton(
            kind = AssistantIcons.Kind.STOP,
            label = if (isBn) "থামান" else "Stop",
            fg = p.danger,
            bg = p.dangerSoft
        ) { onStopFlowClick() }
        row.addView(stopBtn)
        card.addView(row)

        // Multi-step task checklist
        if (state.steps.isNotEmpty()) {
            val listBox = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                tag = "overlay_task_checklist"
                background = pillBg(p.surfaceAlt, 12)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
            }
            for (step in state.steps) {
                val (badge, color) = when (step.status) {
                    TaskPlanner.StepStatus.COMPLETED -> "✓" to p.ok
                    TaskPlanner.StepStatus.RUNNING -> "◉" to p.primary
                    TaskPlanner.StepStatus.FAILED -> "✕" to p.danger
                    TaskPlanner.StepStatus.SKIPPED -> "–" to p.subText
                    TaskPlanner.StepStatus.PENDING -> "○" to p.subText
                }
                val stepRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(4) }
                }
                stepRow.addView(TextView(ctx).apply {
                    text = badge
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(color)
                    layoutParams = LinearLayout.LayoutParams(dp(18), LinearLayout.LayoutParams.WRAP_CONTENT)
                })
                stepRow.addView(TextView(ctx).apply {
                    text = "${step.index + 1}. ${step.label(isBn)}"
                    textSize = 12f
                    setTypeface(
                        null,
                        if (step.status == TaskPlanner.StepStatus.RUNNING) Typeface.BOLD else Typeface.NORMAL
                    )
                    setTextColor(if (step.status == TaskPlanner.StepStatus.PENDING) p.subText else p.text)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                listBox.addView(stepRow)
            }
            card.addView(listBox)
        }
    }

    private fun bindQaAnswer(card: LinearLayout, p: HudPalette, state: OverlayState.QaAnswer) {
        val isBn = AppLocale.isBangla(ctx)
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(makeVisor(face = FaceId.JOY, accent = p.violet, wDp = 42, hDp = 28, marginEndDp = 8))
        header.addView(TextView(ctx).apply {
            text = if (isBn) "EMO উত্তর (${state.modelLabel})" else "EMO Answer (${state.modelLabel})"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.violet)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(
            buildMiniIconButton(AssistantIcons.Kind.MINIMIZE, p.subText, p.surfaceAlt, "Collapse answer") {
                collapseToFloatingButton()
            }
        )
        card.addView(header)

        if (state.questionText.isNotBlank()) {
            card.addView(TextView(ctx).apply {
                text = "“${state.questionText}”"
                textSize = 11.5f
                setTextColor(p.subText)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            })
        }

        val answerScroller = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        answerScroller.addView(TextView(ctx).apply {
            tag = "overlay_qa_answer_text"
            text = state.answerText
            textSize = 13f
            setTextColor(p.text)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = pillBg(p.violetSoft, 12)
        })
        card.addView(answerScroller)

        val btnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        btnRow.addView(
            buildActionButton(
                kind = AssistantIcons.Kind.MIC,
                label = if (isBn) "আবার বলুন" else "Ask Again",
                fg = p.primary,
                bg = p.primarySoft
            ) { onPttTriggerClick() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
        )
        btnRow.addView(
            buildActionButton(
                kind = AssistantIcons.Kind.CLOSE,
                label = if (isBn) "বন্ধ করুন" else "Close",
                fg = p.subText,
                bg = p.surfaceAlt
            ) { onDismissOrSleepClick() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(6)
            }
        )
        card.addView(btnRow)
    }

    private fun bindJarvisSpeaking(card: LinearLayout, p: HudPalette, state: OverlayState.JarvisSpeaking) {
        val isBn = AppLocale.isBangla(ctx)
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(makeVisor(face = FaceId.SING_LA, accent = p.primary, wDp = 42, hDp = 28, marginEndDp = 8))
        header.addView(TextView(ctx).apply {
            text = "🗣️ ${state.modelLabel}"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.primary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(
            buildMiniIconButton(AssistantIcons.Kind.MINIMIZE, p.subText, p.surfaceAlt, "Minimize Jarvis") {
                collapseToFloatingButton()
            }
        )
        card.addView(header)

        if (state.heardText.isNotBlank()) {
            card.addView(TextView(ctx).apply {
                text = "Boss: “${state.heardText}”"
                textSize = 11.5f
                setTextColor(p.subText)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            })
        }

        card.addView(TextView(ctx).apply {
            tag = "overlay_jarvis_spoken_text"
            text = state.spokenReply
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.text)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = pillBg(p.primarySoft, 12)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        })

        if (state.steps.isNotEmpty()) {
            val stepsSummary = state.steps.joinToString(" → ") { step ->
                val icon = when (step.status) {
                    TaskPlanner.StepStatus.COMPLETED -> "✓"
                    TaskPlanner.StepStatus.FAILED -> "✕"
                    else -> "•"
                }
                "$icon ${step.label(isBn)}"
            }
            card.addView(TextView(ctx).apply {
                text = stepsSummary
                textSize = 11f
                setTextColor(p.ok)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(5) }
            })
        }

        val btnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        btnRow.addView(
            buildActionButton(
                kind = AssistantIcons.Kind.STOP,
                label = if (isBn) "থামান" else "Stop Voice",
                fg = p.danger,
                bg = p.dangerSoft
            ) { onStopSpeechClick() }.apply { tag = "overlay_jarvis_stop_voice" },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
        )
        btnRow.addView(
            buildActionButton(
                kind = AssistantIcons.Kind.MIC,
                label = if (isBn) "বলুন" else "Reply",
                fg = p.primary,
                bg = p.primarySoft
            ) { onContinueListenClick() }.apply { tag = "overlay_jarvis_reply" },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(6)
            }
        )
        card.addView(btnRow)

        if (state.showAccessibilityButton) {
            card.addView(
                buildActionButton(
                    kind = AssistantIcons.Kind.ACCESSIBILITY,
                    label = if (isBn) "Accessibility চালু করুন" else "Enable Accessibility",
                    fg = 0xFF1A1002.toInt(),
                    bg = p.warn
                ) { onOpenAccessibilityClick() }.apply {
                    tag = "overlay_enable_accessibility_btn"
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(8) }
                }
            )
        }
    }

    private fun bindFeedback(card: LinearLayout, p: HudPalette, state: OverlayState.ResultFeedback) {
        val accent = if (state.isSuccess) p.ok else p.danger
        val soft = if (state.isSuccess) p.okSoft else p.dangerSoft
        val face = if (state.isSuccess) FaceId.JOY else FaceId.MEH
        val isBn = AppLocale.isBangla(ctx)

        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(makeVisor(face = face, accent = accent, wDp = 42, hDp = 28, marginEndDp = 10))

        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        if (!state.heardText.isNullOrBlank()) {
            col.addView(TextView(ctx).apply {
                text = "“${state.heardText}”"
                textSize = 12f
                setTextColor(p.subText)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            })
        }
        if (!state.commandSummary.isNullOrBlank()) {
            col.addView(TextView(ctx).apply {
                text = state.commandSummary
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(p.text)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        }
        col.addView(TextView(ctx).apply {
            text = cleanFeedbackMessage(state.message)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(accent)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        })
        row.addView(col)

        if (state.canRetry) {
            val retryBtn = buildActionButton(
                kind = AssistantIcons.Kind.REFRESH,
                label = if (isBn) "আবার" else "Retry",
                fg = p.primary,
                bg = soft
            ) { onPttTriggerClick() }
            row.addView(retryBtn)
        }
        card.addView(row)

        if (state.showAccessibilityButton) {
            card.addView(
                buildActionButton(
                    kind = AssistantIcons.Kind.ACCESSIBILITY,
                    label = if (isBn) "Accessibility চালু করুন" else "Enable Accessibility",
                    fg = 0xFF1A1002.toInt(),
                    bg = p.warn
                ) { onOpenAccessibilityClick() }.apply {
                    tag = "overlay_enable_accessibility_btn"
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(8) }
                }
            )
        }

        if (!state.isSuccess && state.suggestions.isNotEmpty()) {
            addSuggestionChips(card, p, state.suggestions, isBn)
        }
    }

    private fun buildActionButton(
        kind: AssistantIcons.Kind,
        label: String,
        fg: Int,
        bg: Int,
        onClick: () -> Unit
    ): LinearLayout {
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            rippleView(this, bg, 14)
            setOnClickListener { onClick() }
            addView(ImageView(ctx).apply {
                setImageDrawable(AssistantIcons.drawable(ctx, kind, fg, 16))
                layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(6) }
            })
            addView(TextView(ctx).apply {
                text = label
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(fg)
            })
        }
    }

    private fun cleanFeedbackMessage(raw: String): String =
        raw.replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF⚠️✅❌⏱⏳⌛▶️⬆️⬇️⬅️➡️❤️👍⏯🔊🔉📞📱👆⌨️↵◀️🏠🗂🔔⚙️🔒📸😴🤖🛑📁📄📷🗺️🔍🎵📝✉️💬👀]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
}
