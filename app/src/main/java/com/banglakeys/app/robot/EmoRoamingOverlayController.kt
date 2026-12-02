package com.banglakeys.app.robot

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.banglakeys.app.AppLocale
import com.banglakeys.app.AssistantPrefs
import com.banglakeys.app.AssistantSetup
import com.banglakeys.app.ThemeStore
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Full-Screen Free-Roaming Master Controller (`SYSTEM_ALERT_WINDOW`).
 *
 * - Overlay permission থাকলে EMO কিবোর্ড থেকে বের হয়ে পুরো ফোনের স্ক্রিনে ঘুরে বেড়াতে পারে
 * - ড্র্যাগ, ট্যাপ (মুড + মিনি মেনু), ডাবল-ট্যাপ (হেডফোন/মাইক/গিটার) ও লং-প্রেস সাপোর্ট করে
 * - সক্রিয় EMO থিম (`Purple EMO`, `Blue EMO`, `Old Robo EMO`, `EMO Slime V4`) অনুযায়ী চেহারা নেয়
 * - Real-Life Brain থেকে নিজেই বের হতে পারে অথবা ইউজারের টগল বাটনে বের/ফিরে আসে
 */
object EmoRoamingOverlayController {

    private val handler = Handler(Looper.getMainLooper())
    private var appCtx: Context? = null
    private var wm: WindowManager? = null
    private var initialized = false

    private var rootLayout: LinearLayout? = null
    private var actionBar: LinearLayout? = null
    private var avatarView: RoamAvatarView? = null
    private var lp: WindowManager.LayoutParams? = null
    private var attached = false

    private var posX = 180f
    private var posY = 420f
    private var targetX = 180f
    private var targetY = 420f
    private var velX = 0f
    private var velY = 0f

    private var isDragging = false
    private var lastTouchDownAtMs = 0L
    private var lastAutoReturnAtMs = 0L
    private var autoReturnDeadlineMs = 0L
    private var hideMenuRunnable: Runnable? = null
    private var nextWaypointAtMs = 0L
    private var lastFrameAtMs = 0L

    private val urgeListener: () -> Unit = {
        val ctx = appCtx
        if (ctx != null &&
            !attached &&
            AssistantPrefs.emoScreenRoamEnabled(ctx) &&
            AssistantSetup.canOverlay(ctx) &&
            EmoBrainHub.brain.consumeRoamUrge()
        ) {
            launchRoamInternal(ctx, autoTriggered = true)
        }
    }

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!attached) return
            stepPhysicsAndRedraw()
            handler.postDelayed(this, 24L)
        }
    }

    fun init(ctx: Context) {
        val app = ctx.applicationContext
        appCtx = app
        if (wm == null) {
            wm = app.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        }
        if (!initialized) {
            initialized = true
            EmoBrainHub.addRoamUrgeListener(urgeListener)
        }
        syncBrainFlags(app)
    }

    fun syncBrainFlags(ctx: Context) {
        EmoBrainHub.brain.autoPropsEnabled = AssistantPrefs.emoAutoPropsEnabled(ctx)
        EmoBrainHub.brain.autoRoamEnabled = AssistantPrefs.emoScreenRoamEnabled(ctx) && AssistantSetup.canOverlay(ctx)
    }

    fun isRoaming(): Boolean = attached

    fun toggleStepOut(ctx: Context): Boolean {
        init(ctx)
        return if (attached) {
            returnToKeyboard()
            false
        } else {
            stepOut(ctx)
        }
    }

    fun stepOut(ctx: Context): Boolean {
        init(ctx)
        val app = ctx.applicationContext
        if (!AssistantSetup.canOverlay(app)) {
            return false
        }
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post { launchRoamInternal(app, autoTriggered = false) }
        } else {
            launchRoamInternal(app, autoTriggered = false)
        }
        return true
    }

    fun returnToKeyboard() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post { detachInternal() }
        } else {
            detachInternal()
        }
    }

    private fun launchRoamInternal(ctx: Context, autoTriggered: Boolean) {
        if (attached) return
        val windowManager = wm ?: return
        val dm = ctx.resources.displayMetrics
        val avatarPx = (116f * dm.density).toInt().coerceAtLeast(180)
        val sw = dm.widthPixels.coerceAtLeast(avatarPx + 40)
        val sh = dm.heightPixels.coerceAtLeast(avatarPx + 120)

        posX = (sw - avatarPx) * 0.5f
        posY = (sh - avatarPx) * 0.58f
        pickNewTarget(sw, sh, avatarPx)

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }

        val menu = buildQuickActionBar(ctx).apply {
            visibility = View.GONE
        }
        actionBar = menu

        val view = RoamAvatarView(ctx, avatarPx)
        avatarView = view
        attachTouchControls(view, dm.density)

        container.addView(
            menu,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomMargin = (4f * dm.density).toInt()
            },
        )
        container.addView(view, LinearLayout.LayoutParams(avatarPx, avatarPx))

        val type = if (Build.VERSION.SDK_INT >= 26) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = posX.toInt()
            y = posY.toInt()
        }

        try {
            windowManager.addView(container, params)
            rootLayout = container
            lp = params
            attached = true
            lastFrameAtMs = System.currentTimeMillis()
            nextWaypointAtMs = lastFrameAtMs + 2_400L
            autoReturnDeadlineMs = if (autoTriggered) lastFrameAtMs + 24_000L else 0L
            EmoBrainHub.setRoamingOutside(true)
            if (AssistantPrefs.emoVoiceSfxEnabled(ctx)) {
                EmoSoundSynth.play(EmoTone.HAPPY_CHIRP)
            }
            handler.removeCallbacks(frameRunnable)
            handler.post(frameRunnable)
        } catch (_: Exception) {
            attached = false
            rootLayout = null
            lp = null
            EmoBrainHub.setRoamingOutside(false)
        }
    }

    private fun detachInternal() {
        handler.removeCallbacks(frameRunnable)
        hideMenuRunnable?.let { handler.removeCallbacks(it) }
        val root = rootLayout
        val windowManager = wm
        if (attached && root != null && windowManager != null) {
            try {
                windowManager.removeViewImmediate(root)
            } catch (_: Exception) {
                try {
                    windowManager.removeView(root)
                } catch (_: Exception) {
                }
            }
        }
        attached = false
        rootLayout = null
        actionBar = null
        avatarView = null
        lp = null
        lastAutoReturnAtMs = System.currentTimeMillis()
        EmoBrainHub.setRoamingOutside(false)
    }

    private fun stepPhysicsAndRedraw() {
        val ctx = appCtx ?: return
        val params = lp ?: return
        val root = rootLayout ?: return
        val windowManager = wm ?: return
        val avatar = avatarView ?: return

        val now = System.currentTimeMillis()
        val dt = ((now - lastFrameAtMs).coerceIn(8L, 64L)) / 1000f
        lastFrameAtMs = now

        EmoBrainHub.tick()

        if (autoReturnDeadlineMs in 1L..now && !isDragging) {
            returnToKeyboard()
            return
        }

        val dm = ctx.resources.displayMetrics
        val avatarPx = avatar.width.coerceAtLeast((116f * dm.density).toInt())
        val minX = (8f * dm.density)
        val maxX = (dm.widthPixels - avatarPx - 8f * dm.density).coerceAtLeast(minX + 10f)
        val minY = (44f * dm.density)
        val maxY = (dm.heightPixels - avatarPx - 64f * dm.density).coerceAtLeast(minY + 10f)

        if (!isDragging) {
            if (now >= nextWaypointAtMs) {
                pickNewTarget(dm.widthPixels, dm.heightPixels, avatarPx)
                nextWaypointAtMs = now + (2_800L..5_600L).random()
            }

            val dx = targetX - posX
            val dy = targetY - posY
            val dist = hypot(dx, dy)
            if (dist > 6f) {
                val speedPx = if (ThemeStore.resolveActiveEmoForm(ctx).isSlime) 135f * dm.density else 110f * dm.density
                val step = min(dist, speedPx * dt)
                posX += (dx / dist) * step
                posY += (dy / dist) * step
            }
            if (abs(velX) > 2f || abs(velY) > 2f) {
                posX += velX * dt
                posY += velY * dt
                velX *= 0.88f
                velY *= 0.88f
            }

            // Gentle bounce off screen walls
            if (posX < minX) {
                posX = minX
                targetX = minX + (maxX - minX) * 0.45f
            } else if (posX > maxX) {
                posX = maxX
                targetX = minX + (maxX - minX) * 0.55f
            }
            if (posY < minY) {
                posY = minY
                targetY = minY + (maxY - minY) * 0.45f
            } else if (posY > maxY) {
                posY = maxY
                targetY = minY + (maxY - minY) * 0.55f
            }

            params.x = posX.toInt()
            params.y = posY.toInt()
            try {
                windowManager.updateViewLayout(root, params)
            } catch (_: Exception) {
            }
        }
        avatar.invalidate()
    }

    private fun pickNewTarget(screenW: Int, screenH: Int, avatarPx: Int) {
        val dm = appCtx?.resources?.displayMetrics
        val d = dm?.density ?: 2f
        val minX = 10f * d
        val maxX = (screenW - avatarPx - 10f * d).coerceAtLeast(minX + 12f)
        val minY = 56f * d
        val maxY = (screenH - avatarPx - 72f * d).coerceAtLeast(minY + 12f)
        targetX = minX + Random.nextFloat() * (maxX - minX)
        targetY = minY + Random.nextFloat() * (maxY - minY)
    }

    private fun buildQuickActionBar(ctx: Context): LinearLayout {
        val d = ctx.resources.displayMetrics.density
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 18f * d
            setColor(0xEE101724.toInt())
            setStroke((1f * d).toInt().coerceAtLeast(1), 0x8879C4FF.toInt())
        }
        val bar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg
            setPadding((6 * d).toInt(), (4 * d).toInt(), (6 * d).toInt(), (4 * d).toInt())
        }

        fun pill(label: String, onClick: () -> Unit): TextView = TextView(ctx).apply {
            text = label
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding((8 * d).toInt(), (4 * d).toInt(), (8 * d).toInt(), (4 * d).toInt())
            setOnClickListener {
                onClick()
                scheduleHideActionBar()
            }
        }

        bar.addView(pill("🎭") {
            val faces = listOf(FaceId.BEAMING, FaceId.WINK, FaceId.GIGGLE, FaceId.PIE_WINK, FaceId.HYPED, FaceId.UWU)
            EmoBrainHub.express(faces.random(), wakeUp = true, forceSpeech = false)
            EmoBrainHub.triggerTapHop()
            if (AssistantPrefs.emoVoiceSfxEnabled(ctx)) EmoSoundSynth.play(EmoTone.CUTE_GIGGLE)
        })
        bar.addView(pill("🎧") {
            val cur = EmoBrainHub.bodyState.activeProp
            val next = when (cur) {
                EmoProp.NONE -> EmoProp.HEADPHONES
                EmoProp.HEADPHONES -> EmoProp.GUITAR
                EmoProp.GUITAR -> EmoProp.MIC
                EmoProp.MIC -> EmoProp.NONE
            }
            EmoBrainHub.setProp(next)
            if (AssistantPrefs.emoVoiceSfxEnabled(ctx)) {
                EmoSoundSynth.play(
                    when (next) {
                        EmoProp.HEADPHONES -> EmoTone.DJ_GROOVE
                        EmoProp.GUITAR -> EmoTone.GUITAR_CHORD
                        EmoProp.MIC -> EmoTone.MIC_MELODY
                        EmoProp.NONE -> EmoTone.WAKE_CHIME
                    },
                )
            }
        })
        bar.addView(pill("⌨️") {
            returnToKeyboard()
        })
        return bar
    }

    private fun toggleActionBar() {
        val bar = actionBar ?: return
        if (bar.visibility == View.VISIBLE) {
            bar.visibility = View.GONE
            hideMenuRunnable?.let { handler.removeCallbacks(it) }
        } else {
            bar.visibility = View.VISIBLE
            scheduleHideActionBar()
        }
    }

    private fun scheduleHideActionBar() {
        hideMenuRunnable?.let { handler.removeCallbacks(it) }
        val r = Runnable { actionBar?.visibility = View.GONE }
        hideMenuRunnable = r
        handler.postDelayed(r, 4_200L)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachTouchControls(view: View, density: Float) {
        var downRawX = 0f
        var downRawY = 0f
        var startWinX = 0f
        var startWinY = 0f
        var lastMoveRawX = 0f
        var lastMoveRawY = 0f
        var moved = false
        val slop = 9f * density

        view.setOnTouchListener { _, ev ->
            val params = lp ?: return@setOnTouchListener false
            val root = rootLayout ?: return@setOnTouchListener false
            val windowManager = wm ?: return@setOnTouchListener false
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    isDragging = true
                    moved = false
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    lastMoveRawX = ev.rawX
                    lastMoveRawY = ev.rawY
                    startWinX = posX
                    startWinY = posY
                    velX = 0f
                    velY = 0f
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    if (!moved && hypot(dx, dy) > slop) {
                        moved = true
                    }
                    if (moved) {
                        velX = (ev.rawX - lastMoveRawX) * 14f
                        velY = (ev.rawY - lastMoveRawY) * 14f
                        lastMoveRawX = ev.rawX
                        lastMoveRawY = ev.rawY
                        posX = startWinX + dx
                        posY = startWinY + dy
                        targetX = posX
                        targetY = posY
                        params.x = posX.toInt()
                        params.y = posY.toInt()
                        try {
                            windowManager.updateViewLayout(root, params)
                        } catch (_: Exception) {
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isDragging = false
                    if (!moved) {
                        val now = System.currentTimeMillis()
                        val isDoubleTap = now - lastTouchDownAtMs < 320L
                        lastTouchDownAtMs = now
                        val ctx = appCtx
                        if (isDoubleTap) {
                            val nextProp = when (EmoBrainHub.bodyState.activeProp) {
                                EmoProp.NONE -> EmoProp.HEADPHONES
                                EmoProp.HEADPHONES -> EmoProp.GUITAR
                                EmoProp.GUITAR -> EmoProp.MIC
                                EmoProp.MIC -> EmoProp.NONE
                            }
                            EmoBrainHub.setProp(nextProp)
                        } else {
                            EmoBrainHub.handleEvent(RobotEvent.Tap)
                            EmoBrainHub.triggerTapHop()
                            toggleActionBar()
                        }
                        if (ctx != null && AssistantPrefs.emoVoiceSfxEnabled(ctx)) {
                            EmoSoundSynth.play(EmoTone.HAPPY_CHIRP)
                        }
                    } else {
                        autoReturnDeadlineMs = 0L // User manually placed EMO, let them enjoy!
                        EmoBrainHub.triggerPetWiggle()
                    }
                    true
                }
                else -> false
            }
        }
    }

    @SuppressLint("ViewConstructor")
    private class RoamAvatarView(
        context: Context,
        private val sizePx: Int,
    ) : View(context) {

        private val blink = BlinkAnimator()
        private var lastPose: RobotBodyPose = RobotBodyMotionEngine.samplePose(RobotBodyMove.IDLE, 0L)
        private var lastDrawMs = System.currentTimeMillis()

        private val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCC0D1522.toInt()
            style = Paint.Style.FILL
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            setMeasuredDimension(sizePx, sizePx)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val now = System.currentTimeMillis()
            val dt = ((now - lastDrawMs).coerceIn(1L, 64L)) / 1000f
            lastDrawMs = now

            val form = ThemeStore.resolveActiveEmoForm(context)
            val brain = EmoBrainHub.brain
            val body = EmoBrainHub.bodyState
            val move = EmoBrainHub.activeForcedMove(now) ?: RobotBodyMotionEngine.resolveAutoMove(brain, body)
            val prop = EmoBrainHub.activeForcedProp(now) ?: move.defaultProp.takeIf { it != EmoProp.NONE } ?: body.activeProp
            val tapElapsed = if (EmoBrainHub.lastKeyboardHopAtMs > 0L) now - EmoBrainHub.lastKeyboardHopAtMs else -1L
            val petElapsed = if (EmoBrainHub.lastKeyboardPetAtMs > 0L) now - EmoBrainHub.lastKeyboardPetAtMs else -1L

            val rawPose = RobotBodyMotionEngine.samplePose(
                move = move,
                nowMs = now,
                tapHopElapsedMs = tapElapsed,
                petWiggleElapsedMs = petElapsed,
            ).copy(prop = prop, roamNormX = 0f, roamNormY = 0f)
            lastPose = RobotBodyMotionEngine.lerpPose(lastPose, rawPose, (dt * 10f).coerceIn(0.1f, 1f))

            val useHd = RobotBodyMotionEngine.shouldUseHdEyes(
                face = brain.mood,
                mode = AssistantPrefs.emoVisualMode(context),
                hasForcedHdEye = EmoBrainHub.activeForcedHdEye(now) != null,
                preferClassicFaces = (form == EmoForm.OLD_FACE),
            )
            val hdStyle = EmoBrainHub.activeForcedHdEye(now) ?: RobotBodyMotionEngine.resolveSituationalHdEye(
                face = brain.mood,
                nowMs = now,
                isVoiceListening = EmoBrainHub.isVoiceListening,
                isIdlePlay = true,
            )
            val blinkProg = blink.tick()
            val gazeX = sin((now % 5_000L) / 5_000f * 2f * PI.toFloat()) * 0.35f
            val effectAge = (now - body.lastEffectAtMs).coerceAtLeast(0L)
            val effect = if (effectAge <= 2600L) body.lastEffect else BodyEffect.NONE

            when (form) {
                EmoForm.SLIME_V4 -> {
                    SlimeRenderer.draw(
                        canvas = canvas,
                        cx = w * 0.5f,
                        cy = h * 0.53f,
                        maxW = w * 0.90f,
                        maxH = h * 0.88f,
                        pose = lastPose,
                        hdEyesEnabled = useHd,
                        hdStyle = hdStyle,
                        face = brain.mood,
                        blink = blinkProg,
                        gazeNormX = gazeX,
                        gazeNormY = 0f,
                        isCrying = brain.isCrying,
                        effect = effect,
                        effectAgeMs = effectAge,
                        nowMs = now,
                    )
                }
                EmoForm.OLD_FACE -> {
                    OldFaceRenderer.draw(
                        canvas = canvas,
                        cx = w * 0.5f,
                        cy = h * 0.52f,
                        maxW = w * 0.92f,
                        maxH = h * 0.86f,
                        pose = lastPose,
                        hdEyesEnabled = useHd,
                        hdStyle = hdStyle,
                        face = brain.mood,
                        blink = blinkProg,
                        gazeNormX = gazeX,
                        gazeNormY = 0f,
                        isCrying = brain.isCrying,
                        effect = effect,
                        effectAgeMs = effectAge,
                        nowMs = now,
                    )
                }
                EmoForm.PURPLE_BODY, EmoForm.BLUE_BODY -> {
                    RobotBodyRenderer.draw(
                        canvas = canvas,
                        cx = w * 0.5f,
                        cy = h * 0.52f,
                        maxW = w * 0.90f,
                        maxH = h * 0.90f,
                        skin = form.bodySkin,
                        pose = lastPose,
                        hdEyesEnabled = useHd,
                        hdStyle = hdStyle,
                        face = brain.mood,
                        blink = blinkProg,
                        gazeNormX = gazeX,
                        gazeNormY = 0f,
                        isCrying = brain.isCrying,
                        effect = effect,
                        effectAgeMs = effectAge,
                        nowMs = now,
                    )
                }
            }
        }
    }
}
