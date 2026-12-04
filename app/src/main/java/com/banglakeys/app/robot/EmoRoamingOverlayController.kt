package com.banglakeys.app.robot

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.banglakeys.app.AssistantPrefs
import com.banglakeys.app.AssistantSetup
import com.banglakeys.app.ThemeStore
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * Full-Screen Screen-Trapped Living EMO Overlay (`SYSTEM_ALERT_WINDOW`).
 *
 * - ফোনের আসল স্ক্রিন, স্ট্যাটাস/নেভ ইনসেট এবং খোলা কিবোর্ডের উপরের সীমানাকে "দেয়াল" হিসেবে ধরে বাউন্স করে
 * - দ্রুত খোঁচা (Quick Poke) বা ধরার চেষ্টা করলে আঙুলের উল্টো দিকে দৌড়ে পালায়; শান্তভাবে চেপে ধরলে (Steady Hold) আরামে ড্র্যাগ করা যায়
 * - ভিডিও/মিডিয়া প্লেয়ার বা কল শনাক্ত হলে মাঝখান ছেড়ে স্ক্রিনের কোণায় ভদ্রভাবে পার্ক হয়ে থাকে (ডিস্টার্ব করে না)
 * - ফোরগ্রাউন্ড অ্যাপের ক্যাটাগরি বুঝে লাইভ রিঅ্যাকশন দেয় ও সক্রিয় ৯টি EMO থিমের সাথে সিঙ্ক থাকে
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
    private var isEdgeParked = false
    private var dashUntilMs = 0L
    private var dashFlipSign = 1f
    private var lastTouchUpAtMs = 0L
    private var autoReturnDeadlineMs = 0L
    private var hideMenuRunnable: Runnable? = null
    private var nextWaypointAtMs = 0L
    private var lastFrameAtMs = 0L
    private var lastEnvPollAtMs = 0L
    private var lastReportedCategory: ForegroundAppCategory = ForegroundAppCategory.UNKNOWN
    private var lastReportedPackage: String = ""

    private val urgeListener: () -> Unit = {
        val ctx = appCtx
        if (ctx != null &&
            !attached &&
            AssistantPrefs.emoScreenRoamEnabled(ctx) &&
            AssistantSetup.canOverlay(ctx) &&
            !OverlayEnvironmentMonitor.state.shouldParkInCorner &&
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

    private fun resolveMetricsAndInsets(ctx: Context, density: Float): IntArray {
        val windowManager = wm
        if (Build.VERSION.SDK_INT >= 30 && windowManager != null) {
            try {
                val metrics = windowManager.currentWindowMetrics
                val b = metrics.bounds
                val ins = metrics.windowInsets.getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
                return intArrayOf(b.width(), b.height(), ins.top, ins.bottom)
            } catch (_: Exception) {
            }
        }
        val dm = ctx.resources.displayMetrics
        val fallbackTop = (28f * density).toInt()
        val fallbackBottom = (42f * density).toInt()
        return intArrayOf(dm.widthPixels, dm.heightPixels, fallbackTop, fallbackBottom)
    }

    private fun currentBounds(ctx: Context, avatarPx: Int): EmoOverlayPhysics.PlayfieldBounds {
        val d = ctx.resources.displayMetrics.density
        val (sw, sh, topInset, bottomInset) = resolveMetricsAndInsets(ctx, d)
        val env = OverlayEnvironmentMonitor.state
        return EmoOverlayPhysics.computeBounds(
            screenW = sw,
            screenH = sh,
            avatarPx = avatarPx,
            statusInsetPx = topInset,
            navInsetPx = bottomInset,
            imeVisible = env.imeVisible,
            imeTopY = env.imeTopY,
            marginPx = 8f * d,
        )
    }

    private fun launchRoamInternal(ctx: Context, autoTriggered: Boolean) {
        if (attached) return
        val windowManager = wm ?: return
        val dm = ctx.resources.displayMetrics
        val avatarPx = (114f * dm.density).toInt().coerceAtLeast(180)
        val (sw, sh, topInset, bottomInset) = resolveMetricsAndInsets(ctx, dm.density)
        OverlayEnvironmentMonitor.refreshSystemMediaAndInsets(
            ctx = ctx,
            screenWidthPx = sw,
            screenHeightPx = sh,
            statusInsetPx = topInset,
            navInsetPx = bottomInset,
        )
        val bounds = currentBounds(ctx, avatarPx)
        val env = OverlayEnvironmentMonitor.state
        isEdgeParked = env.shouldParkInCorner

        if (isEdgeParked) {
            val (px, py) = EmoOverlayPhysics.computeParkCorner(bounds)
            posX = px
            posY = py
            targetX = px
            targetY = py
        } else {
            posX = bounds.centerX
            posY = (bounds.minY + bounds.height * 0.56f).coerceIn(bounds.minY, bounds.maxY)
            pickNewTarget(bounds)
        }
        velX = 0f
        velY = 0f
        dashUntilMs = 0L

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

        val view = RoamAvatarView(ctx, avatarPx).apply {
            if (isEdgeParked) {
                scaleX = 0.74f
                scaleY = 0.74f
                alpha = 0.90f
            }
        }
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
            lastEnvPollAtMs = 0L
            lastReportedCategory = env.appCategory
            lastReportedPackage = env.foregroundPackage
            nextWaypointAtMs = lastFrameAtMs + 2_200L
            autoReturnDeadlineMs = if (autoTriggered) lastFrameAtMs + 45_000L else 0L
            EmoBrainHub.setRoamingOutside(true)
            EmoBrainHub.setEdgeParked(isEdgeParked)
            if (AssistantPrefs.emoVoiceSfxEnabled(ctx) && !isEdgeParked) {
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
        isDragging = false
        isEdgeParked = false
        dashUntilMs = 0L
        velX = 0f
        velY = 0f
        rootLayout = null
        actionBar = null
        avatarView = null
        lp = null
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

        if (autoReturnDeadlineMs in 1L..now && !isDragging && now > dashUntilMs) {
            returnToKeyboard()
            return
        }

        val dm = ctx.resources.displayMetrics
        val avatarPx = avatar.width.coerceAtLeast((114f * dm.density).toInt())

        if (now - lastEnvPollAtMs >= 420L) {
            lastEnvPollAtMs = now
            val (sw, sh, topInset, bottomInset) = resolveMetricsAndInsets(ctx, dm.density)
            OverlayEnvironmentMonitor.refreshSystemMediaAndInsets(
                ctx = ctx,
                screenWidthPx = sw,
                screenHeightPx = sh,
                statusInsetPx = topInset,
                navInsetPx = bottomInset,
                nowMs = now,
            )
            val env = OverlayEnvironmentMonitor.state
            if (env.appCategory != lastReportedCategory || env.foregroundPackage != lastReportedPackage) {
                lastReportedCategory = env.appCategory
                lastReportedPackage = env.foregroundPackage
                EmoBrainHub.handleEvent(RobotEvent.ForegroundAppChanged(env.appCategory, env.foregroundPackage))
            }

            val wantsPark = env.shouldParkInCorner
            if (wantsPark != isEdgeParked) {
                isEdgeParked = wantsPark
                EmoBrainHub.setEdgeParked(wantsPark)
                if (wantsPark) {
                    EmoBrainHub.handleEvent(RobotEvent.MediaParking)
                    dashUntilMs = 0L
                }
            }
        }

        val bounds = currentBounds(ctx, avatarPx)
        val targetScale = if (isEdgeParked) 0.74f else 1.0f
        val targetAlpha = if (isEdgeParked) 0.90f else 1.0f
        avatar.scaleX += (targetScale - avatar.scaleX) * 0.16f
        avatar.scaleY += (targetScale - avatar.scaleY) * 0.16f
        avatar.alpha += (targetAlpha - avatar.alpha) * 0.16f

        if (!isDragging) {
            if (isEdgeParked && now > dashUntilMs) {
                val (parkX, parkY) = EmoOverlayPhysics.computeParkCorner(bounds)
                targetX = parkX
                targetY = parkY
                val dist = hypot(parkX - posX, parkY - posY)
                if (dist > 3f) {
                    val glideSpeed = 240f * dm.density
                    val step = minOf(dist, glideSpeed * dt)
                    posX += ((parkX - posX) / dist) * step
                    posY += ((parkY - posY) / dist) * step
                } else {
                    posX = parkX
                    posY = parkY
                }
                velX *= 0.80f
                velY *= 0.80f
            } else {
                val isDashing = now <= dashUntilMs
                if (!isDashing && now >= nextWaypointAtMs) {
                    pickNewTarget(bounds)
                    nextWaypointAtMs = now + (2_500L..4_900L).random()
                }
                val activeForm = ThemeStore.resolveActiveEmoForm(ctx)
                val phys = activeForm.personality.overlayPhysics
                val baseSpeedPx = 112f * phys.cruiseSpeedMult * dm.density
                val stepRes = EmoOverlayPhysics.stepBouncePhysics(
                    posX = posX,
                    posY = posY,
                    velX = velX,
                    velY = velY,
                    targetX = targetX,
                    targetY = targetY,
                    cruiseSpeedPx = if (isDashing) baseSpeedPx * 2.1f else baseSpeedPx,
                    dtSec = dt,
                    bounds = bounds,
                    dampingPerFrame = if (isDashing) 0.965f else 0.91f,
                    restitution = if (isDashing) max(0.88f, phys.restitution) else phys.restitution,
                    minBouncePushPx = (if (isDashing) 260f else 135f) * dm.density,
                )
                val floatWaveDy = if (!isDashing && phys.hoverWaveAmp > 0f) {
                    sin((now % 60_000L) / 1000f * phys.hoverWaveHz) * phys.hoverWaveAmp * 20f * dm.density * dt
                } else 0f
                posX = stepRes.posX
                posY = (stepRes.posY + floatWaveDy).coerceIn(bounds.minY, bounds.maxY)
                velX = stepRes.velX
                velY = stepRes.velY
                targetX = stepRes.targetX
                targetY = stepRes.targetY

                if (stepRes.hitWallX != 0 || stepRes.hitWallY != 0) {
                    EmoBrainHub.triggerWallBounce(stepRes.hitWallX, stepRes.hitWallY)
                }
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

    private fun pickNewTarget(bounds: EmoOverlayPhysics.PlayfieldBounds) {
        targetX = bounds.minX + Random.nextFloat() * bounds.width
        targetY = bounds.minY + Random.nextFloat() * bounds.height
    }

    private fun triggerEscapeDash(
        ctx: Context,
        touchRawX: Float,
        touchRawY: Float,
        avatarPx: Int,
    ) {
        val d = ctx.resources.displayMetrics.density
        val bounds = currentBounds(ctx, avatarPx)
        val cx = posX + avatarPx * 0.5f
        val cy = posY + avatarPx * 0.5f
        dashFlipSign = -dashFlipSign
        val dodgeRad = dashFlipSign * (0.28f + Random.nextFloat() * 0.36f)
        val phys = ThemeStore.resolveActiveEmoForm(ctx).personality.overlayPhysics
        val (evX, evY) = EmoOverlayPhysics.computeEscapeVelocity(
            emoCenterX = cx,
            emoCenterY = cy,
            touchRawX = touchRawX,
            touchRawY = touchRawY,
            bounds = bounds,
            dashSpeedPx = 680f * phys.escapeSpeedMult * d,
            dodgeAngleRad = dodgeRad,
        )
        velX = evX
        velY = evY
        val (awayX, awayY) = EmoOverlayPhysics.pickAwayTarget(posX, posY, bounds, preferOppositeSide = true)
        targetX = awayX
        targetY = awayY
        val now = System.currentTimeMillis()
        dashUntilMs = now + 720L
        nextWaypointAtMs = now + 2_000L
        actionBar?.visibility = View.GONE
        EmoBrainHub.triggerDashFlee()
        if (AssistantPrefs.emoVoiceSfxEnabled(ctx)) {
            EmoSoundSynth.play(EmoTone.CUTE_GIGGLE)
        }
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
        bar.addView(pill("⚡") {
            val form = ThemeStore.resolveActiveEmoForm(ctx)
            when (EmoBrainHub.triggerCharacterAbility(form)) {
                is AbilityTriggerResult.Triggered -> {
                    if (AssistantPrefs.emoVoiceSfxEnabled(ctx)) EmoSoundSynth.play(form.ability.abilityTone)
                }
                is AbilityTriggerResult.OnCooldown -> {
                    EmoBrainHub.triggerTapHop()
                    if (AssistantPrefs.emoVoiceSfxEnabled(ctx)) EmoSoundSynth.play(EmoTone.WAKE_CHIME)
                }
            }
            EmoHaptics.tapPulse(ctx)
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
        var downAtMs = 0L
        var downRawX = 0f
        var downRawY = 0f
        var startWinX = 0f
        var startWinY = 0f
        var lastMoveRawX = 0f
        var lastMoveRawY = 0f
        var holdLocked = false
        var draggedFar = false
        var fledThisGesture = false
        val slop = 10f * density
        var holdRunnable: Runnable? = null

        view.setOnTouchListener { v, ev ->
            val ctx = appCtx ?: return@setOnTouchListener false
            val params = lp ?: return@setOnTouchListener false
            val root = rootLayout ?: return@setOnTouchListener false
            val windowManager = wm ?: return@setOnTouchListener false
            val avatarPx = max(view.width, (114f * density).toInt())

            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downAtMs = System.currentTimeMillis()
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    lastMoveRawX = ev.rawX
                    lastMoveRawY = ev.rawY
                    startWinX = posX
                    startWinY = posY
                    holdLocked = false
                    draggedFar = false
                    fledThisGesture = false
                    isDragging = false

                    holdRunnable?.let { handler.removeCallbacks(it) }
                    val hr = Runnable {
                        if (!fledThisGesture && attached) {
                            holdLocked = true
                            isDragging = true
                            velX = 0f
                            velY = 0f
                            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            EmoBrainHub.setGrabHeld(true)
                        }
                    }
                    holdRunnable = hr
                    handler.postDelayed(hr, EmoOverlayPhysics.HOLD_THRESHOLD_MS)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (fledThisGesture) return@setOnTouchListener true
                    val now = System.currentTimeMillis()
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    val movedDist = hypot(dx, dy)
                    val kind = EmoOverlayPhysics.classifyTouchMoveOrRelease(
                        elapsedSinceDownMs = now - downAtMs,
                        movedDistPx = movedDist,
                        moveSlopPx = slop,
                        isReleased = false,
                        alreadyHoldLocked = holdLocked,
                    )

                    if (kind == EmoOverlayPhysics.TouchClassification.POKE_DASH) {
                        holdRunnable?.let { handler.removeCallbacks(it) }
                        fledThisGesture = true
                        isDragging = false
                        triggerEscapeDash(ctx, ev.rawX, ev.rawY, avatarPx)
                        return@setOnTouchListener true
                    }

                    if (kind == EmoOverlayPhysics.TouchClassification.HOLD_DRAG) {
                        if (!holdLocked) {
                            holdLocked = true
                            holdRunnable?.let { handler.removeCallbacks(it) }
                            isDragging = true
                            EmoBrainHub.setGrabHeld(true)
                        }
                        if (movedDist > slop) {
                            draggedFar = true
                        }
                        val bounds = currentBounds(ctx, avatarPx)
                        velX = (ev.rawX - lastMoveRawX) * 4.5f
                        velY = (ev.rawY - lastMoveRawY) * 4.5f
                        lastMoveRawX = ev.rawX
                        lastMoveRawY = ev.rawY
                        posX = (startWinX + dx).coerceIn(bounds.minX, bounds.maxX)
                        posY = (startWinY + dy).coerceIn(bounds.minY, bounds.maxY)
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
                    holdRunnable?.let { handler.removeCallbacks(it) }
                    isDragging = false
                    EmoBrainHub.setGrabHeld(false)
                    if (fledThisGesture) {
                        return@setOnTouchListener true
                    }

                    val now = System.currentTimeMillis()
                    val movedDist = hypot(ev.rawX - downRawX, ev.rawY - downRawY)
                    if (holdLocked) {
                        autoReturnDeadlineMs = 0L // User calmly placed/held EMO -> keep outside until recalled
                        EmoBrainHub.triggerPetWiggle()
                        if (!draggedFar && movedDist < slop * 1.4f) {
                            toggleActionBar()
                        }
                    } else {
                        val isDoubleTap = now - lastTouchUpAtMs < 330L
                        lastTouchUpAtMs = now
                        if (isDoubleTap) {
                            val nextProp = when (EmoBrainHub.bodyState.activeProp) {
                                EmoProp.NONE -> EmoProp.HEADPHONES
                                EmoProp.HEADPHONES -> EmoProp.GUITAR
                                EmoProp.GUITAR -> EmoProp.MIC
                                EmoProp.MIC -> EmoProp.NONE
                            }
                            EmoBrainHub.setProp(nextProp)
                            toggleActionBar()
                            if (AssistantPrefs.emoVoiceSfxEnabled(ctx)) {
                                EmoSoundSynth.play(EmoTone.HAPPY_CHIRP)
                            }
                        } else {
                            // Quick poke: dart & dash away from finger playfully!
                            triggerEscapeDash(ctx, ev.rawX, ev.rawY, avatarPx)
                        }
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
            brain.personality = form.personality
            val body = EmoBrainHub.bodyState
            val move = EmoBrainHub.activeForcedMove(now) ?: RobotBodyMotionEngine.resolveAutoMove(brain, body)
            val prop = EmoBrainHub.activeForcedProp(now) ?: move.defaultProp.takeIf { it != EmoProp.NONE } ?: body.activeProp
            val tapElapsed = if (EmoBrainHub.lastKeyboardHopAtMs > 0L) now - EmoBrainHub.lastKeyboardHopAtMs else -1L
            val petElapsed = if (EmoBrainHub.lastKeyboardPetAtMs > 0L) now - EmoBrainHub.lastKeyboardPetAtMs else -1L
            val dashElapsed = if (EmoBrainHub.lastDashFleeAtMs > 0L) now - EmoBrainHub.lastDashFleeAtMs else -1L
            val bounceElapsed = if (EmoBrainHub.lastWallBounceAtMs > 0L) now - EmoBrainHub.lastWallBounceAtMs else -1L

            val abilityGlow = EmoBrainHub.activeAbilityFactor(form, now)
            val rawPose = RobotBodyMotionEngine.samplePose(
                move = move,
                nowMs = now,
                tapHopElapsedMs = tapElapsed,
                petWiggleElapsedMs = petElapsed,
                dashElapsedMs = dashElapsed,
                wallBounceElapsedMs = bounceElapsed,
                wallBounceDirX = EmoBrainHub.wallBounceDirX,
                wallBounceDirY = EmoBrainHub.wallBounceDirY,
                isEdgeParked = EmoBrainHub.isEdgeParked,
                personality = form.personality,
                abilityGlow = abilityGlow,
            ).copy(prop = prop, roamNormX = 0f, roamNormY = 0f)
            lastPose = RobotBodyMotionEngine.lerpPose(lastPose, rawPose, (dt * 12f).coerceIn(0.12f, 1f))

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
                isIdlePlay = !EmoBrainHub.isEdgeParked,
            )
            val blinkProg = blink.tick()
            val gazeX = sin((now % 5_000L) / 5_000f * 2f * PI.toFloat()) * 0.35f
            val effectAge = (now - body.lastEffectAtMs).coerceAtLeast(0L)
            val fallbackEffect = if (!EmoBrainHub.isEdgeParked &&
                form.personality.signatureEffect !in listOf(BodyEffect.SPARKLES, BodyEffect.HEARTS)
            ) {
                form.personality.signatureEffect
            } else {
                BodyEffect.NONE
            }
            val effect = when {
                abilityGlow > 0f -> form.ability.abilityEffect
                effectAge <= 2600L -> body.lastEffect
                else -> fallbackEffect
            }

            EmoCompanionRenderer.draw(
                form = form,
                canvas = canvas,
                cx = w * 0.5f,
                cy = h * 0.52f,
                maxW = w * 0.90f,
                maxH = h * 0.90f,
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
