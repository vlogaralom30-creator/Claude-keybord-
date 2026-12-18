package com.emokeys.app.robot

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.emokeys.app.AppLocale
import com.emokeys.app.AssistantIcons
import com.emokeys.app.AssistantListenerService
import com.emokeys.app.AssistantPrefs
import com.emokeys.app.AssistantSetup
import com.emokeys.app.ThemeStore
import kotlin.math.min
import kotlin.math.sin

/**
 * ডেডিকেটেড **EMO Body Mode**:
 * ফোনের সব শারীরিক সেন্সরকে (Accelerometer/Gyroscope ব্যালেন্স ও পতন, সামনের ক্যামেরা চোখ,
 * কানের প্রক্সিমিটি সেন্সর, কম্পাস, স্পিকার TTS + সাউন্ড, ফিঙ্গারপ্রিন্ট এবং হ্যাপটিক হার্টবিট)
 * একত্রিত করে পূর্ণাঙ্গ জীবন্ত EMO রোবট অনুভূতি দেয়।
 */
class EmoBodyActivity : ComponentActivity() {

    private object Pal {
        const val BG = 0xFF080C12.toInt()
        const val SURFACE = 0xFF0F1622.toInt()
        const val SURFACE_ALT = 0xFF152030.toInt()
        const val BORDER = 0xFF1F3448.toInt()
        const val CYAN = 0xFF36D1FF.toInt()
        const val CYAN_SOFT = 0xFF0D2A3C.toInt()
        const val TEXT = 0xFFF1F7FF.toInt()
        const val SUB = 0xFF8AA8C4.toInt()
        const val OK = 0xFF22E58A.toInt()
        const val OK_SOFT = 0xFF0D2E20.toInt()
        const val CORAL = 0xFFFF5A76.toInt()
        const val CORAL_SOFT = 0xFF38121E.toInt()
        const val WARN = 0xFFFFC857.toInt()
    }

    private lateinit var sensorController: EmoBodySensorController
    private lateinit var liveReactor: EmoLiveReactor
    private lateinit var cameraEyes: EmoCameraEyes

    private lateinit var visorView: EmoBodyVisorView
    private lateinit var statusPillText: TextView
    private lateinit var statusPillBg: LinearLayout

    private lateinit var hudEye: TextView
    private lateinit var hudEar: TextView
    private lateinit var hudCompass: TextView
    private lateinit var hudTilt: TextView
    private lateinit var hudBattery: TextView
    private lateinit var hudGyro: TextView
    private lateinit var hudSteps: TextView
    private lateinit var hudLight: TextView
    private lateinit var hudTouchZone: TextView
    private lateinit var calibratePill: LinearLayout
    private lateinit var sensitivityPill: LinearLayout
    private lateinit var sensitivityText: TextView

    private lateinit var sootheBanner: LinearLayout
    private lateinit var pawFallbackOverlay: LinearLayout
    private lateinit var pawHoldBtn: LinearLayout
    private lateinit var pawHoldHint: TextView

    private lateinit var needsEnergyText: TextView
    private lateinit var needsBondText: TextView
    private lateinit var needsFunText: TextView

    private lateinit var dockEyeCam: DockBtn
    private lateinit var dockAudio: DockBtn
    private lateinit var dockHaptic: DockBtn

    private var hdEyesMode: Boolean = true
    private var selectedHdStyle: HdEyeStyle? = null
    private var bodySkin: RobotBodySkin = RobotBodySkin.LAVENDER_3D
    private var emoForm: EmoForm = EmoForm.PURPLE_BODY
    private var pinnedBodyMove: RobotBodyMove? = null
    private lateinit var skinTogglePill: LinearLayout
    private lateinit var skinToggleText: TextView
    private lateinit var oldFaceChip: LinearLayout
    private lateinit var moveAutoChip: LinearLayout
    private val moveChips = LinkedHashMap<RobotBodyMove, LinearLayout>()
    private lateinit var hdAutoChip: LinearLayout
    private lateinit var hdClassicChip: LinearLayout
    private val hdStyleChips = LinkedHashMap<HdEyeStyle, LinearLayout>()
    private var selectedProp: EmoProp? = null
    private val propChips = LinkedHashMap<EmoProp, LinearLayout>()
    private lateinit var cuteChirpChip: LinearLayout
    private lateinit var screenRoamChip: LinearLayout

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pawHoldTriggered = false
    private val pawHoldRunnable = Runnable {
        pawHoldTriggered = true
        pawFallbackOverlay.visibility = View.GONE
        EmoBrainHub.handleEvent(RobotEvent.FingerprintMatched)
        toast(AppLocale.pick(this, "🐾 EMO recognized your touch!", "🐾 EMO তোমার স্পর্শ চিনে নিয়েছে!"))
    }

    private val cameraPermLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                AssistantPrefs.setEmoCameraEyesEnabled(this, true)
                startCameraEyesIfAllowed()
                toast(AppLocale.pick(this, "👁️ EMO's eyes can see you now", "👁️ EMO-র চোখ এখন তোমাকে দেখছে"))
            } else {
                AssistantPrefs.setEmoCameraEyesEnabled(this, false)
                toast(AppLocale.pick(this, "Camera permission is required to enable Eye Cam", "ক্যামেরা অনুমতি ছাড়া Eye Cam চালু করা যাবে না"))
            }
            refreshHud()
        }

    private val hubListener: () -> Unit = {
        if (!isFinishing && !isDestroyed) {
            if (EmoBrainHub.brain.isCrying || EmoBrainHub.brain.isFreeFalling) {
                selectedHdStyle = null
                pinnedBodyMove = null
                selectedProp = null
                if (::visorView.isInitialized) {
                    visorView.pinnedHdStyle = null
                    visorView.pinnedBodyMove = null
                    visorView.pinnedProp = null
                }
            }
            refreshHud()
            if (::visorView.isInitialized) visorView.invalidate()
        }
    }

    private data class DockBtn(
        val container: LinearLayout,
        val icon: TextView,
        val label: TextView,
    )

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt().coerceAtLeast(1)

    private fun roundedBg(fill: Int, radiusDp: Int, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fill)
            if (stroke != null) setStroke(dp(1), stroke)
        }

    private fun ripple(view: View, fill: Int, radiusDp: Int, stroke: Int? = null) {
        view.background = RippleDrawable(ColorStateList.valueOf(0x3336D1FF), roundedBg(fill, radiusDp, stroke), null)
        view.isClickable = true
        view.isFocusable = true
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppLocale.refresh(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        sensorController = EmoBodySensorController(this)
        liveReactor = EmoLiveReactor(this)
        cameraEyes = EmoCameraEyes(this)
        hdEyesMode = AssistantPrefs.emoHdEyesEnabled(this)
        emoForm = ThemeStore.resolveActiveEmoForm(this)
        bodySkin = emoForm.bodySkin
        EmoBrainHub.syncPersonality(emoForm)
        EmoRoamingOverlayController.init(this)

        val outer = FrameLayout(this).apply {
            setBackgroundColor(Pal.BG)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Pal.BG)
            setPadding(dp(14), dp(8), dp(14), dp(10))
        }

        root.setOnApplyWindowInsetsListener { v, insets ->
            val sys = if (Build.VERSION.SDK_INT >= 30) {
                insets.getInsets(WindowInsets.Type.systemBars())
            } else {
                null
            }
            val top = sys?.top ?: @Suppress("DEPRECATION") insets.systemWindowInsetTop
            val bottom = sys?.bottom ?: @Suppress("DEPRECATION") insets.systemWindowInsetBottom
            v.setPadding(dp(14), dp(8) + top, dp(14), dp(10) + bottom)
            insets
        }

        // 1. Top bar
        root.addView(buildTopBar())

        // 2. Telemetry Organ HUD Strip
        root.addView(buildTelemetryHud())

        // 3. Giant Central Full-Body Interactive Stage
        visorView = EmoBodyVisorView(this).apply {
            tag = "emo_body_visor"
            hdEyesEnabled = hdEyesMode
            pinnedHdStyle = selectedHdStyle
            bodySkin = this@EmoBodyActivity.bodySkin
            emoForm = this@EmoBodyActivity.emoForm
            pinnedBodyMove = this@EmoBodyActivity.pinnedBodyMove
        }
        root.addView(
            visorView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(4)
            }
        )

        // 3a. Cute Full-Body Moves Strip (Auto + Idle, Jump, DJ, Guitar, Karaoke, Moonwalk, Party, Dance, Tilt, Sleepy, Walk, Dizzy)
        root.addView(buildBodyMoveSelectorStrip())

        // 3a-bis. Stage Props (Headphones, Mic, Guitar) + Cute Voice Chirp Strip
        root.addView(buildPropsAndVoiceStrip())

        // 3b. HD Cyan-Glow & Toon Eye Animations Strip (Auto + 12 Styles + Classic toggle)
        root.addView(buildHdEyeSelectorStrip())

        // 4. Crying Recovery Banner (Hidden unless isCrying)
        sootheBanner = buildSootheBanner()
        root.addView(sootheBanner)

        // 5. Compact Needs Strip
        root.addView(buildNeedsStrip())

        // 6. Bottom Hardware Organ Dock
        root.addView(buildBottomDock())

        outer.addView(
            root,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        // Fallback Fingerprint Hold Scanner overlay (if no hardware biometric sensor)
        pawFallbackOverlay = buildPawFallbackOverlay()
        outer.addView(
            pawFallbackOverlay,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        setContentView(outer)
        refreshHud()
    }

    override fun onStart() {
        super.onStart()
        EmoRoamingOverlayController.init(this)
        val synced = ThemeStore.resolveActiveEmoForm(this)
        EmoBrainHub.syncPersonality(synced)
        if (synced != emoForm) {
            emoForm = synced
            bodySkin = synced.bodySkin
            if (::visorView.isInitialized) {
                visorView.emoForm = emoForm
                visorView.bodySkin = bodySkin
            }
        }
        EmoBrainHub.addListener(hubListener)
        sensorController.start()
        liveReactor.start()
        startCameraEyesIfAllowed()
        refreshHud()
    }

    override fun onStop() {
        cameraEyes.stop()
        liveReactor.stop()
        sensorController.stop()
        EmoBrainHub.removeListener(hubListener)
        mainHandler.removeCallbacks(pawHoldRunnable)
        super.onStop()
    }

    override fun onDestroy() {
        cameraEyes.shutdown()
        liveReactor.release()
        super.onDestroy()
    }

    private fun startCameraEyesIfAllowed() {
        if (!AssistantPrefs.emoCameraEyesEnabled(this)) return
        val hasCam = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (hasCam) {
            cameraEyes.start(this) { err ->
                toast(AppLocale.pick(this, "Eye Cam error: $err", "Eye Cam ত্রুটি: $err"))
            }
        }
    }

    // --------------------------------------------------------- UI Builders

    private fun buildTopBar(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        val isBn = AppLocale.isBangla(this)
        val back = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            tag = "emo_body_back"
            contentDescription = AppLocale.pick(this@EmoBodyActivity, "Go back", "ফিরে যান")
            ripple(this, Pal.SURFACE, 14, Pal.BORDER)
            setOnClickListener { finish() }
            addView(ImageView(this@EmoBodyActivity).apply {
                setImageDrawable(AssistantIcons.drawable(this@EmoBodyActivity, AssistantIcons.Kind.BACK, Pal.TEXT, 20))
            })
        }
        row.addView(back)

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(10)
                marginEnd = dp(8)
            }
            addView(TextView(this@EmoBodyActivity).apply {
                text = "EMO Body"
                textSize = 19f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Pal.TEXT)
            })
            addView(TextView(this@EmoBodyActivity).apply {
                text = AppLocale.pick(this@EmoBodyActivity, "Phone Body · Sensors & Moods", "ফোনের শরীর · সেন্সর ও অনুভূতি")
                textSize = 11.5f
                setTextColor(Pal.SUB)
            })
        }
        row.addView(titleCol)

        skinTogglePill = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            setPadding(dp(11), dp(6), dp(11), dp(6))
            tag = "btn_body_skin_toggle"
            contentDescription = AppLocale.pick(this@EmoBodyActivity, "Switch robot body skin", "রোবট বডি স্কিন পরিবর্তন করুন")
            ripple(this, Pal.SURFACE_ALT, 99, Pal.BORDER)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) }
            setOnClickListener {
                emoForm = emoForm.next()
                bodySkin = emoForm.bodySkin
                AssistantPrefs.setEmoForm(this@EmoBodyActivity, emoForm)
                EmoBrainHub.syncPersonality(emoForm)
                visorView.bodySkin = bodySkin
                visorView.emoForm = emoForm
                visorView.triggerBounce()
                EmoHaptics.tapPulse(this@EmoBodyActivity)
                refreshHud()
                visorView.invalidate()
            }
        }
        skinToggleText = TextView(this).apply {
            text = "${emoForm.badge} ${emoForm.label(isBn)}"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Pal.TEXT)
        }
        skinTogglePill.addView(skinToggleText)
        row.addView(skinTogglePill)

        statusPillBg = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(11), dp(6), dp(11), dp(6))
            background = roundedBg(Pal.CYAN_SOFT, 99, Pal.CYAN)
            tag = "emo_body_status_pill"
        }
        statusPillText = TextView(this).apply {
            text = if (isBn) "লাইভ বডি" else "Live Body"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Pal.CYAN)
        }
        statusPillBg.addView(statusPillText)
        row.addView(statusPillBg)

        return row
    }

    private fun buildTelemetryHud(): View {
        val isBn = AppLocale.isBangla(this)
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        fun makeChip(tagStr: String, initial: String): TextView = TextView(this).apply {
            text = initial
            tag = tagStr
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Pal.TEXT)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = roundedBg(Pal.SURFACE, 10, Pal.BORDER)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(3), dp(3), dp(3), dp(3))
            }
        }

        val r1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        hudEye = makeChip("hud_eye", if (isBn) "👁️ চোখ: বন্ধ" else "👁️ Eye: OFF")
        hudEar = makeChip("hud_ear", if (isBn) "👂 কান: খোলা" else "👂 Ear: Open")
        hudCompass = makeChip("hud_compass", "🧭 0° N")
        r1.addView(hudEye)
        r1.addView(hudEar)
        r1.addView(hudCompass)

        val r2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        hudTilt = makeChip("hud_tilt", "⚖️ 0° / 0°")
        hudBattery = makeChip("hud_battery", "🔋 80%")
        r2.addView(hudTilt)
        r2.addView(hudBattery)

        val r3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        hudGyro = makeChip("hud_gyro", "🌀 0.0r/s")
        hudSteps = makeChip("hud_steps", "🐾 0")
        hudLight = makeChip("hud_light", "☀️ Bright")
        hudTouchZone = makeChip("hud_touch_zone", "✨ Body")
        r3.addView(hudGyro)
        r3.addView(hudSteps)
        r3.addView(hudLight)
        r3.addView(hudTouchZone)

        val r4 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(2) }
        }
        calibratePill = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            minimumHeight = dp(48)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            tag = "btn_body_calibrate"
            contentDescription = if (isBn) "ফোনের সোজা অবস্থান সেট করুন" else "Calibrate neutral phone pose"
            ripple(this, Pal.SURFACE_ALT, 12, Pal.BORDER)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(3), dp(2), dp(3), dp(2))
            }
            setOnClickListener {
                sensorController.calibrateNeutral()
                visorView.triggerBounce()
                EmoHaptics.tapPulse(this@EmoBodyActivity)
                toast(if (isBn) "🎯 ফোনের বর্তমান অবস্থান জিরো সেট হয়েছে" else "🎯 Neutral pose calibrated to zero")
                refreshHud()
                visorView.invalidate()
            }
            addView(TextView(this@EmoBodyActivity).apply {
                text = if (isBn) "🎯 পোজ জিরো" else "🎯 Zero Pose"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Pal.CYAN)
                maxLines = 1
            })
        }

        sensitivityPill = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            minimumHeight = dp(48)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            tag = "btn_sensor_sensitivity"
            contentDescription = if (isBn) "সেন্সর সেন্সিটিভিটি বদলান" else "Cycle sensor sensitivity"
            ripple(this, Pal.SURFACE_ALT, 12, Pal.BORDER)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(3), dp(2), dp(3), dp(2))
            }
            setOnClickListener {
                val next = sensorController.cycleSensitivity()
                EmoHaptics.tapPulse(this@EmoBodyActivity)
                toast(
                    if (isBn) "⚡ সেন্সিটিভিটি: ${next.label(true)}"
                    else "⚡ Sensor Sensitivity: ${next.label(false)}"
                )
                refreshHud()
            }
        }
        sensitivityText = TextView(this).apply {
            text = if (isBn) "⚡ সেন্সর: নরমাল" else "⚡ Sens: Normal"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Pal.TEXT)
            maxLines = 1
        }
        sensitivityPill.addView(sensitivityText)
        r4.addView(calibratePill)
        r4.addView(sensitivityPill)

        wrap.addView(r1)
        wrap.addView(r2)
        wrap.addView(r3)
        wrap.addView(r4)
        return wrap
    }

    private fun buildBodyMoveSelectorStrip(): View {
        val scroller = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(5) }
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        fun makeMoveChip(tagStr: String, emoji: String, label: String, onClick: () -> Unit): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                minimumWidth = dp(56)
                minimumHeight = dp(48)
                setPadding(dp(11), dp(6), dp(11), dp(6))
                tag = tagStr
                contentDescription = "Body Move: $label"
                ripple(this, Pal.SURFACE_ALT, 12, Pal.BORDER)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
                setOnClickListener { onClick() }
                addView(TextView(this@EmoBodyActivity).apply {
                    text = "$emoji $label"
                    textSize = 11.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Pal.TEXT)
                    maxLines = 1
                    gravity = Gravity.CENTER
                })
            }
        }

        val isBn = AppLocale.isBangla(this)
        oldFaceChip = makeMoveChip("btn_emo_old_face", "🤖", EmoForm.OLD_FACE.label(isBn)) {
            emoForm = if (emoForm == EmoForm.OLD_FACE) EmoForm.BLUE_BODY else EmoForm.OLD_FACE
            bodySkin = emoForm.bodySkin
            AssistantPrefs.setEmoForm(this, emoForm)
            visorView.emoForm = emoForm
            visorView.bodySkin = bodySkin
            visorView.triggerBounce()
            EmoHaptics.tapPulse(this)
            refreshHud()
            visorView.invalidate()
        }
        row.addView(oldFaceChip)

        moveAutoChip = makeMoveChip("btn_move_auto", "✨", if (isBn) "অটো মুভ" else "Auto Move") {
            pinnedBodyMove = null
            visorView.pinnedBodyMove = null
            EmoBrainHub.clearPlayOverrides()
            visorView.triggerBounce()
            EmoHaptics.tapPulse(this)
            refreshHud()
            visorView.invalidate()
        }
        row.addView(moveAutoChip)

        val manualMoves = listOf(
            RobotBodyMove.IDLE,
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
        )
        for (move in manualMoves) {
            val moveLabel = move.label(isBn)
            val chip = makeMoveChip(
                tagStr = "btn_move_${move.name.lowercase()}",
                emoji = move.badge,
                label = moveLabel,
            ) {
                pinnedBodyMove = move
                visorView.pinnedBodyMove = move
                if (move.defaultProp != EmoProp.NONE) {
                    selectedProp = move.defaultProp
                    visorView.pinnedProp = move.defaultProp
                }
                visorView.triggerBounce()
                EmoHaptics.tapPulse(this)
                if (AssistantPrefs.emoVoiceSfxEnabled(this)) {
                    val tone = when (move) {
                        RobotBodyMove.DJ_HEADPHONES -> EmoTone.DJ_GROOVE
                        RobotBodyMove.GUITAR_ROCK -> EmoTone.GUITAR_CHORD
                        RobotBodyMove.MIC_KARAOKE -> EmoTone.MIC_MELODY
                        RobotBodyMove.PARTY_BOUNCE, RobotBodyMove.BOOGIE_DANCE, RobotBodyMove.MOONWALK_ROAM -> EmoTone.CUTE_GIGGLE
                        RobotBodyMove.BELLY_FLOP -> EmoTone.YAWN_SLEEP
                        RobotBodyMove.SHY_PEEK -> EmoTone.SHY_CHIRP
                        else -> EmoTone.HAPPY_CHIRP
                    }
                    EmoSoundSynth.play(tone)
                }
                EmoBrainHub.playBodyMove(move)
                refreshHud()
                visorView.invalidate()
            }
            moveChips[move] = chip
            row.addView(chip)
        }

        scroller.addView(row)
        return scroller
    }

    private fun buildPropsAndVoiceStrip(): View {
        val isBn = AppLocale.isBangla(this)
        val scroller = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(5) }
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        fun makePropChip(tagStr: String, emoji: String, label: String, onClick: () -> Unit): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                minimumWidth = dp(56)
                minimumHeight = dp(48)
                setPadding(dp(11), dp(6), dp(11), dp(6))
                tag = tagStr
                contentDescription = label
                ripple(this, Pal.SURFACE_ALT, 12, Pal.BORDER)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
                setOnClickListener { onClick() }
                addView(TextView(this@EmoBodyActivity).apply {
                    text = "$emoji $label"
                    textSize = 11.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Pal.TEXT)
                    maxLines = 1
                    gravity = Gravity.CENTER
                })
            }
        }

        for (prop in EmoProp.entries) {
            val label = prop.label(isBn)
            val chip = makePropChip(
                tagStr = "btn_prop_${prop.name.lowercase()}",
                emoji = prop.badge,
                label = label,
            ) {
                selectedProp = if (prop == EmoProp.NONE) null else prop
                visorView.pinnedProp = selectedProp
                if (prop == EmoProp.NONE) {
                    pinnedBodyMove = null
                    visorView.pinnedBodyMove = null
                }
                EmoBrainHub.setProp(prop)
                visorView.triggerBounce()
                EmoHaptics.tapPulse(this)
                if (AssistantPrefs.emoVoiceSfxEnabled(this)) {
                    val tone = when (prop) {
                        EmoProp.HEADPHONES -> EmoTone.DJ_GROOVE
                        EmoProp.MIC -> EmoTone.MIC_MELODY
                        EmoProp.GUITAR -> EmoTone.GUITAR_CHORD
                        EmoProp.NONE -> EmoTone.WAKE_CHIME
                    }
                    EmoSoundSynth.play(tone)
                }
                refreshHud()
                visorView.invalidate()
            }
            propChips[prop] = chip
            row.addView(chip)
        }

        cuteChirpChip = makePropChip(
            tagStr = "btn_body_cute_chirp",
            emoji = "🎵",
            label = if (isBn) "কিউট ভয়েস" else "Cute Voice",
        ) {
            visorView.triggerBounce()
            EmoHaptics.heartbeat(this)
            if (AssistantPrefs.emoVoiceSfxEnabled(this)) {
                EmoSoundSynth.play(EmoTone.CUTE_GIGGLE)
                liveReactor.voice.speakCuteSample(soft = EmoBrainHub.bodyState.isNearEar)
            } else {
                EmoSoundSynth.play(EmoTone.HAPPY_CHIRP, soft = true)
            }
            EmoBrainHub.express(
                face = FaceId.GIGGLE,
                speech = AppLocale.pick(this, "Hehe! Let's play & sing!", "হিহি! চলো গান আর নাচ করি!"),
                funDelta = 2,
                forceSpeech = true,
            )
            refreshHud()
            visorView.invalidate()
        }
        row.addView(cuteChirpChip)

        screenRoamChip = makePropChip(
            tagStr = "btn_body_screen_roam",
            emoji = "🐾",
            label = if (isBn) "স্ক্রিন রোম" else "Screen Roam",
        ) {
            if (!AssistantSetup.canOverlay(this)) {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName"),
                    )
                )
                toast(AppLocale.pick(this, "Grant Display Over Other Apps to let EMO roam freely", "স্ক্রিনজুড়ে ঘোরার জন্য Overlay অনুমতি দিন"))
            } else {
                val roaming = EmoRoamingOverlayController.toggleStepOut(this)
                toast(
                    if (roaming) AppLocale.pick(this, "🐾 EMO stepped out on screen!", "🐾 EMO স্ক্রিনে ঘুরতে বেরিয়েছে!")
                    else AppLocale.pick(this, "EMO returned inside", "EMO ভেতরে ফিরে এসেছে")
                )
            }
            refreshHud()
        }
        row.addView(screenRoamChip)

        scroller.addView(row)
        return scroller
    }

    private fun buildHdEyeSelectorStrip(): View {
        val isBn = AppLocale.isBangla(this)
        val scroller = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        fun makeModeChip(tagStr: String, emoji: String, label: String, onClick: () -> Unit): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                minimumWidth = dp(56)
                minimumHeight = dp(52)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                tag = tagStr
                contentDescription = label
                ripple(this, Pal.SURFACE_ALT, 12, Pal.BORDER)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
                setOnClickListener { onClick() }
                addView(TextView(this@EmoBodyActivity).apply {
                    text = emoji
                    textSize = 15f
                    gravity = Gravity.CENTER
                })
                addView(TextView(this@EmoBodyActivity).apply {
                    text = label
                    textSize = 10f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Pal.TEXT)
                    gravity = Gravity.CENTER
                })
            }
        }

        hdAutoChip = makeModeChip("btn_hd_eyes_auto", "✨", if (isBn) "HD অটো" else "HD Auto") {
            hdEyesMode = true
            selectedHdStyle = null
            AssistantPrefs.setEmoHdEyesEnabled(this, true)
            visorView.hdEyesEnabled = true
            visorView.pinnedHdStyle = null
            visorView.triggerBounce()
            EmoHaptics.tapPulse(this)
            refreshHud()
            visorView.invalidate()
        }
        row.addView(hdAutoChip)

        for (style in HdEyeStyle.entries) {
            val styleLabel = style.label(isBn)
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                minimumWidth = dp(62)
                minimumHeight = dp(52)
                setPadding(dp(7), dp(5), dp(7), dp(5))
                tag = "btn_hd_eye_${style.name.lowercase()}"
                contentDescription = "HD Eye: $styleLabel"
                ripple(this, Pal.SURFACE_ALT, 12, Pal.BORDER)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
                setOnClickListener {
                    hdEyesMode = true
                    selectedHdStyle = style
                    AssistantPrefs.setEmoHdEyesEnabled(this@EmoBodyActivity, true)
                    visorView.hdEyesEnabled = true
                    visorView.pinnedHdStyle = style
                    visorView.triggerBounce()
                    EmoHaptics.tapPulse(this@EmoBodyActivity)
                    val targetFace = when (style) {
                        HdEyeStyle.GLANCE -> FaceId.CURIOUS
                        HdEyeStyle.CHILL -> FaceId.CALM
                        HdEyeStyle.SPARKLE -> FaceId.JOY
                        HdEyeStyle.GOOGLY -> FaceId.SWIRL
                        HdEyeStyle.PINPOINT -> FaceId.SHOCKED
                        HdEyeStyle.FOCUSED -> FaceId.HYPED
                        HdEyeStyle.PEEK -> FaceId.SMILE
                        HdEyeStyle.FIERCE -> FaceId.ANGRY
                        HdEyeStyle.TOON_PIE -> FaceId.PIE_WINK
                        HdEyeStyle.DROOPY_PIE -> FaceId.HALF_LID
                        HdEyeStyle.TALL_TOON -> FaceId.TALL_TOON
                        HdEyeStyle.STAR_POP -> FaceId.ROCK_STAR
                    }
                    EmoBrainHub.playHdEye(style)
                    EmoBrainHub.express(
                        targetFace,
                        if (isBn) "${style.badge} ${style.titleBn} চোখ!" else "${style.badge} ${style.titleEn} Eyes!",
                        forceSpeech = true,
                    )
                    if (AssistantPrefs.emoVoiceSfxEnabled(this@EmoBodyActivity)) {
                        EmoSoundSynth.play(EmoTone.SHY_CHIRP)
                    }
                    refreshHud()
                    visorView.invalidate()
                }
            }
            chip.addView(
                MiniHdEyePreviewView(this@EmoBodyActivity, style).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(44), dp(24)).apply {
                        bottomMargin = dp(3)
                    }
                }
            )
            chip.addView(TextView(this@EmoBodyActivity).apply {
                text = styleLabel
                textSize = 10f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Pal.TEXT)
                maxLines = 1
                gravity = Gravity.CENTER
            })
            hdStyleChips[style] = chip
            row.addView(chip)
        }

        hdClassicChip = makeModeChip("btn_hd_eyes_classic", "🤖", if (isBn) "ক্লাসিক" else "Classic") {
            hdEyesMode = false
            selectedHdStyle = null
            AssistantPrefs.setEmoHdEyesEnabled(this, false)
            visorView.hdEyesEnabled = false
            visorView.pinnedHdStyle = null
            visorView.triggerBounce()
            EmoHaptics.tapPulse(this)
            refreshHud()
            visorView.invalidate()
        }
        row.addView(hdClassicChip)

        scroller.addView(row)
        return scroller
    }

    private fun buildSootheBanner(): LinearLayout {
        val isBn = AppLocale.isBangla(this)
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = dp(52)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            tag = "btn_soothe_emo"
            contentDescription = if (isBn) "EMO কাঁদছে, ট্যাপ করে আদর করো" else "EMO is crying, tap to comfort"
            ripple(this, Pal.CORAL_SOFT, 16, Pal.CORAL)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            setOnClickListener {
                EmoBrainHub.handleEvent(RobotEvent.Comforted)
                refreshHud()
            }
            addView(TextView(this@EmoBodyActivity).apply {
                text = if (isBn) "😢 পড়ে ব্যথা পেয়েছে! ট্যাপ করে আদর করো" else "😢 Dropped and hurt! Tap to comfort"
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Pal.TEXT)
            })
        }
    }

    private fun buildNeedsStrip(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = roundedBg(Pal.SURFACE, 12, Pal.BORDER)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        fun cell(labelColor: Int): TextView = TextView(this).apply {
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(labelColor)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        needsEnergyText = cell(Pal.CYAN)
        needsBondText = cell(Pal.CORAL)
        needsFunText = cell(Pal.OK)
        row.addView(needsEnergyText)
        row.addView(needsBondText)
        row.addView(needsFunText)
        return row
    }

    private fun buildBottomDock(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        fun makeDockButton(
            tagStr: String,
            emoji: String,
            label: String,
            onClick: () -> Unit,
        ): DockBtn {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                minimumHeight = dp(58)
                minimumWidth = dp(48)
                setPadding(dp(4), dp(8), dp(4), dp(8))
                tag = tagStr
                contentDescription = label
                ripple(this, Pal.SURFACE_ALT, 14, Pal.BORDER)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                }
                setOnClickListener { onClick() }
            }
            val ic = TextView(this).apply {
                text = emoji
                textSize = 18f
                gravity = Gravity.CENTER
            }
            val tv = TextView(this).apply {
                text = label
                textSize = 10.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Pal.TEXT)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
            }
            box.addView(ic)
            box.addView(tv)
            return DockBtn(box, ic, tv)
        }

        val isBn = AppLocale.isBangla(this)
        dockEyeCam = makeDockButton("btn_body_eye_cam", "👁️", if (isBn) "আই ক্যাম" else "Eye Cam") {
            val next = !AssistantPrefs.emoCameraEyesEnabled(this)
            if (next) {
                val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted) {
                    AssistantPrefs.setEmoCameraEyesEnabled(this, true)
                    startCameraEyesIfAllowed()
                } else {
                    cameraPermLauncher.launch(Manifest.permission.CAMERA)
                }
            } else {
                AssistantPrefs.setEmoCameraEyesEnabled(this, false)
                cameraEyes.stop()
            }
            refreshHud()
        }

        val dockFinger = makeDockButton("btn_body_fingerprint", "🐾", if (isBn) "পাও স্ক্যান" else "Paw Scan") {
            EmoFingerprintBridge.launchFingerprintScan(
                activity = this,
                onMatched = { refreshHud() },
                onRejected = { msg -> toast(msg) },
                onNeedHoldFallback = {
                    pawHoldTriggered = false
                    pawHoldHint.text = AppLocale.pick(this, "Hold for 1 second so EMO learns your touch", "EMO-কে চেনাতে ১ সেকেন্ড চেপে ধরো")
                    pawFallbackOverlay.visibility = View.VISIBLE
                }
            )
        }

        val dockVoice = makeDockButton("btn_body_voice_ptt", "🎙️", "Hey EMO") {
            if (!AssistantSetup.isReady(this)) {
                toast(AppLocale.pick(this, "Enable Accessibility & Mic in EMO Control Center first", "আগে EMO Control Center থেকে Accessibility ও Mic চালু করুন"))
            } else {
                AssistantListenerService.triggerPtt(this)
                EmoBrainHub.onListeningStarted(isPtt = true)
                refreshHud()
            }
        }

        dockAudio = makeDockButton("btn_body_audio_toggle", "🔊", if (isBn) "ভয়েস" else "Voice") {
            val next = !AssistantPrefs.emoVoiceSfxEnabled(this)
            AssistantPrefs.setEmoVoiceSfxEnabled(this, next)
            refreshHud()
            toast(
                if (next) {
                    AppLocale.pick(this, "EMO speaker & SFX enabled", "EMO স্পিকার ও সাউন্ড চালু")
                } else {
                    AppLocale.pick(this, "EMO speaker muted", "EMO স্পিকার মিউট করা হয়েছে")
                }
            )
        }

        dockHaptic = makeDockButton("btn_body_haptic_toggle", "💓", if (isBn) "হ্যাপটিক" else "Haptic") {
            val next = !AssistantPrefs.emoHapticsEnabled(this)
            AssistantPrefs.setEmoHapticsEnabled(this, next)
            if (next) EmoHaptics.heartbeat(this)
            refreshHud()
        }

        row.addView(dockEyeCam.container)
        row.addView(dockFinger.container)
        row.addView(dockVoice.container)
        row.addView(dockAudio.container)
        row.addView(dockHaptic.container)
        return row
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildPawFallbackOverlay(): LinearLayout {
        val isBn = AppLocale.isBangla(this)
        val backdrop = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xCC05080D.toInt())
            visibility = View.GONE
            tag = "paw_fallback_overlay"
            setPadding(dp(24), dp(24), dp(24), dp(24))
            setOnClickListener {
                mainHandler.removeCallbacks(pawHoldRunnable)
                visibility = View.GONE
            }
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(24), dp(22), dp(20))
            background = roundedBg(Pal.SURFACE, 22, Pal.CYAN)
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        card.addView(TextView(this).apply {
            text = if (isBn) "🐾 EMO পাও স্ক্যান" else "🐾 EMO Paw Scan"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Pal.TEXT)
            gravity = Gravity.CENTER
        })

        pawHoldHint = TextView(this).apply {
            text = if (isBn) "EMO-কে চেনাতে ১ সেকেন্ড চেপে ধরো" else "Hold for 1 second so EMO learns your touch"
            textSize = 13f
            setTextColor(Pal.SUB)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(6)
                bottomMargin = dp(18)
            }
        }
        card.addView(pawHoldHint)

        pawHoldBtn = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            minimumWidth = dp(96)
            minimumHeight = dp(96)
            tag = "btn_paw_hold_pad"
            contentDescription = if (isBn) "চেপে ধরে EMO-কে চেনান" else "Hold to let EMO recognize you"
            ripple(this, Pal.CYAN_SOFT, 48, Pal.CYAN)
            addView(TextView(this@EmoBodyActivity).apply {
                text = "🫆"
                textSize = 36f
            })
            setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        pawHoldTriggered = false
                        pawHoldHint.text = AppLocale.pick(this@EmoBodyActivity, "Scanning… keep holding ❤️", "স্ক্যান হচ্ছে… ধরে রাখো ❤️")
                        EmoHaptics.tapPulse(this@EmoBodyActivity)
                        mainHandler.removeCallbacks(pawHoldRunnable)
                        mainHandler.postDelayed(pawHoldRunnable, 950L)
                        v.isPressed = true
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.isPressed = false
                        mainHandler.removeCallbacks(pawHoldRunnable)
                        if (!pawHoldTriggered) {
                            pawHoldHint.text = AppLocale.pick(this@EmoBodyActivity, "Hold a little longer (1 second)", "আরেকটু সময় ধরে রাখো (১ সেকেন্ড)")
                        }
                        true
                    }
                    else -> false
                }
            }
        }
        card.addView(pawHoldBtn, LinearLayout.LayoutParams(dp(96), dp(96)))

        val closeBtn = TextView(this).apply {
            text = if (isBn) "বন্ধ করুন" else "Close"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Pal.SUB)
            gravity = Gravity.CENTER
            minimumHeight = dp(48)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            setOnClickListener {
                mainHandler.removeCallbacks(pawHoldRunnable)
                backdrop.visibility = View.GONE
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }
        card.addView(closeBtn)

        backdrop.addView(card)
        return backdrop
    }

    // --------------------------------------------------------- Refresh HUD

    private fun refreshHud() {
        val b = EmoBrainHub.brain
        val s = EmoBrainHub.bodyState
        val isBn = AppLocale.isBangla(this)

        // Status pill
        when {
            b.isCrying -> {
                statusPillBg.background = roundedBg(Pal.CORAL_SOFT, 99, Pal.CORAL)
                statusPillText.setTextColor(Pal.CORAL)
                statusPillText.text = if (isBn) "কাঁদছে 😢" else "Crying 😢"
            }
            s.isNearEar -> {
                statusPillBg.background = roundedBg(Pal.CYAN_SOFT, 99, Pal.CYAN)
                statusPillText.setTextColor(Pal.CYAN)
                statusPillText.text = if (isBn) "ফিসফিস 🤫" else "Whisper 🤫"
            }
            s.cameraEyesActive && s.faceDetected -> {
                statusPillBg.background = roundedBg(Pal.OK_SOFT, 99, Pal.OK)
                statusPillText.setTextColor(Pal.OK)
                statusPillText.text = if (isBn) "চোখে দেখছে 👁️" else "Seeing You 👁️"
            }
            else -> {
                statusPillBg.background = roundedBg(Pal.CYAN_SOFT, 99, Pal.CYAN)
                statusPillText.setTextColor(Pal.CYAN)
                statusPillText.text = "${b.lifeActivity.badge} ${b.lifeActivity.label(isBn)}"
            }
        }

        // Telemetry chips
        val camWanted = AssistantPrefs.emoCameraEyesEnabled(this)
        hudEye.text = when {
            s.cameraEyesActive && s.faceDetected -> if (isBn) "👁️ চোখ: ট্র্যাকিং" else "👁️ Eye: Tracking"
            s.cameraEyesActive || camWanted -> if (isBn) "👁️ চোখ: খুঁজছে" else "👁️ Eye: Searching"
            else -> if (isBn) "👁️ চোখ: বন্ধ" else "👁️ Eye: OFF"
        }
        hudEar.text = if (s.isNearEar) {
            if (isBn) "👂 কান: ফিসফিস 🤫" else "👂 Ear: Whisper 🤫"
        } else {
            if (isBn) "👂 কান: খোলা" else "👂 Ear: Open"
        }
        hudCompass.text = "🧭 ${s.azimuthDeg.toInt()}° ${s.compassLabel}"
        hudTilt.text = "⚖️ ${s.rollDeg.toInt()}° / ${s.pitchDeg.toInt()}°"
        hudBattery.text = if (s.isCharging) {
            if (isBn) "⚡ ${s.batteryPct}% চার্জ" else "⚡ ${s.batteryPct}% Charging"
        } else {
            "🔋 ${s.batteryPct}%"
        }
        if (::hudGyro.isInitialized) {
            val gyroFmt = String.format(java.util.Locale.US, "%.1f", s.gyroRadSec)
            hudGyro.text = "🌀 ${gyroFmt}r/s"
            hudSteps.text = if (s.isWalking) {
                if (isBn) "🐾 ${s.stepCountSession} হাঁটা" else "🐾 ${s.stepCountSession} Walk"
            } else {
                "🐾 ${s.stepCountSession}"
            }
            hudSteps.background = roundedBg(
                if (s.isWalking) Pal.OK_SOFT else Pal.SURFACE,
                10,
                if (s.isWalking) Pal.OK else Pal.BORDER
            )
            hudLight.text = "☀️ ${s.lightEnvLabel(isBn)}"
            val recentTouch = s.lastTouchZone != BodyTouchZone.NONE &&
                (System.currentTimeMillis() - s.lastTouchAtMs <= 4_500L)
            hudTouchZone.text = if (recentTouch) {
                "${s.lastTouchZone.badge} ${s.lastTouchZone.label(isBn)}"
            } else {
                if (isBn) "✨ স্পর্শ" else "✨ Touch"
            }
            hudTouchZone.background = roundedBg(
                if (recentTouch) Pal.CYAN_SOFT else Pal.SURFACE,
                10,
                if (recentTouch) Pal.CYAN else Pal.BORDER
            )
            sensitivityText.text = if (isBn) {
                "⚡ সেন্সর: ${s.sensitivity.label(true)}"
            } else {
                "⚡ Sens: ${s.sensitivity.label(false)}"
            }
        }

        // Soothe banner
        sootheBanner.visibility = if (b.isCrying) View.VISIBLE else View.GONE

        // Needs
        needsEnergyText.text = "⚡ Energy ${b.needs.energy}%"
        needsBondText.text = "❤️ Bond ${b.needs.bond}%"
        needsFunText.text = "✨ Fun ${b.needs.funLevel}%"

        // Dock toggle highlights
        val camActive = AssistantPrefs.emoCameraEyesEnabled(this)
        ripple(
            dockEyeCam.container,
            if (camActive) Pal.CYAN_SOFT else Pal.SURFACE_ALT,
            14,
            if (camActive) Pal.CYAN else Pal.BORDER
        )
        dockEyeCam.label.setTextColor(if (camActive) Pal.CYAN else Pal.TEXT)

        val audioOn = AssistantPrefs.emoVoiceSfxEnabled(this)
        dockAudio.icon.text = if (audioOn) "🔊" else "🔇"
        ripple(
            dockAudio.container,
            if (audioOn) Pal.CYAN_SOFT else Pal.SURFACE_ALT,
            14,
            if (audioOn) Pal.CYAN else Pal.BORDER
        )

        val hapticOn = AssistantPrefs.emoHapticsEnabled(this)
        ripple(
            dockHaptic.container,
            if (hapticOn) Pal.CYAN_SOFT else Pal.SURFACE_ALT,
            14,
            if (hapticOn) Pal.CYAN else Pal.BORDER
        )

        val formAccent = emoForm.accentHex
        val formSoft = when (emoForm) {
            EmoForm.PURPLE_BODY -> 0xFF261B3E.toInt()
            EmoForm.SLIME_V4 -> 0xFF14273B.toInt()
            EmoForm.NUMI_ORB -> 0xFF281B48.toInt()
            EmoForm.EVE_PEARL -> 0xFF122C3D.toInt()
            EmoForm.ZUKI_FOX -> 0xFF331B0E.toInt()
            EmoForm.GHOSTIE_PUFF -> 0xFF2C224A.toInt()
            EmoForm.CLOUDIE_SKY -> 0xFF132C47.toInt()
            else -> Pal.CYAN_SOFT
        }

        // Skin/Form toggle pill highlight
        if (::skinTogglePill.isInitialized) {
            ripple(skinTogglePill, formSoft, 99, formAccent)
            skinToggleText.text = "${emoForm.badge} ${emoForm.label(isBn)}"
            skinToggleText.setTextColor(formAccent)
        }

        // Body Move selector strip highlights
        if (::oldFaceChip.isInitialized) {
            val isOld = emoForm == EmoForm.OLD_FACE
            ripple(
                oldFaceChip,
                if (isOld) Pal.CYAN_SOFT else Pal.SURFACE_ALT,
                12,
                if (isOld) Pal.CYAN else Pal.BORDER
            )
        }
        if (::moveAutoChip.isInitialized) {
            val isMoveAuto = pinnedBodyMove == null
            ripple(
                moveAutoChip,
                if (isMoveAuto) formSoft else Pal.SURFACE_ALT,
                12,
                if (isMoveAuto) formAccent else Pal.BORDER
            )
            val resolvedMove = pinnedBodyMove ?: RobotBodyMotionEngine.resolveAutoMove(b, s)
            for ((move, chip) in moveChips) {
                val isSelected = pinnedBodyMove == move
                val isCurrentAuto = pinnedBodyMove == null && resolvedMove == move
                ripple(
                    chip,
                    if (isSelected || isCurrentAuto) formSoft else Pal.SURFACE_ALT,
                    12,
                    when {
                        isSelected -> formAccent
                        isCurrentAuto -> (formAccent and 0x00FFFFFF) or (0x88 shl 24)
                        else -> Pal.BORDER
                    }
                )
            }
        }

        // HD Eye selector strip highlights
        if (::hdAutoChip.isInitialized) {
            val isAuto = hdEyesMode && selectedHdStyle == null
            ripple(
                hdAutoChip,
                if (isAuto) Pal.CYAN_SOFT else Pal.SURFACE_ALT,
                12,
                if (isAuto) Pal.CYAN else Pal.BORDER
            )
            ripple(
                hdClassicChip,
                if (!hdEyesMode) Pal.CYAN_SOFT else Pal.SURFACE_ALT,
                12,
                if (!hdEyesMode) Pal.CYAN else Pal.BORDER
            )
            val activeHd = if (hdEyesMode) (selectedHdStyle ?: HdEyeStyle.fromFace(b.mood)) else null
            for ((style, chip) in hdStyleChips) {
                val isSelected = selectedHdStyle == style
                val isCurrentAuto = hdEyesMode && selectedHdStyle == null && activeHd == style
                ripple(
                    chip,
                    if (isSelected || isCurrentAuto) Pal.CYAN_SOFT else Pal.SURFACE_ALT,
                    12,
                    when {
                        isSelected -> Pal.CYAN
                        isCurrentAuto -> 0x9936D1FF.toInt()
                        else -> Pal.BORDER
                    }
                )
            }
        }

        // Props strip highlights
        if (propChips.isNotEmpty()) {
            val activeProp = selectedProp ?: EmoBrainHub.activeForcedProp() ?: s.activeProp
            for ((prop, chip) in propChips) {
                val isSelected = activeProp == prop
                ripple(
                    chip,
                    if (isSelected) formSoft else Pal.SURFACE_ALT,
                    12,
                    if (isSelected) formAccent else Pal.BORDER
                )
            }
        }
        if (::screenRoamChip.isInitialized) {
            val roaming = EmoBrainHub.isRoamingOutside
            ripple(
                screenRoamChip,
                if (roaming) formSoft else Pal.SURFACE_ALT,
                12,
                if (roaming) formAccent else Pal.BORDER
            )
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    // --------------------------------------------------------- Physical Interactive Visor View

    private class MiniHdEyePreviewView(
        context: Context,
        private val style: HdEyeStyle,
    ) : View(context) {
        private val platePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF060A10.toInt() }
        private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x4436D1FF
            style = Paint.Style.STROKE
            strokeWidth = (1f * context.resources.displayMetrics.density).coerceAtLeast(1f)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (width <= 0 || height <= 0) return
            val w = width.toFloat()
            val h = height.toFloat()
            HdEyeRenderer.draw(
                canvas = canvas,
                style = style,
                cx = w / 2f,
                cy = h / 2f,
                plateW = w * 0.94f,
                plateH = h * 0.92f,
                eyeGap = w * 0.44f,
                eyeRadius = min(h * 0.34f, w * 0.19f),
                blink = 0f,
                platePaint = platePaint,
                plateOutline = outlinePaint,
                nowMs = 1_200L,
                glow = false,
            )
        }
    }

    private class EmoBodyVisorView(context: Context) : View(context) {
        private val density = resources.displayMetrics.density
        private val blink = BlinkAnimator()
        var hdEyesEnabled: Boolean = true
        var pinnedHdStyle: HdEyeStyle? = null
        var bodySkin: RobotBodySkin = RobotBodySkin.LAVENDER_3D
        var emoForm: EmoForm = EmoForm.PURPLE_BODY
        var pinnedBodyMove: RobotBodyMove? = null
        var pinnedProp: EmoProp? = null
        private var lastDrawnKey: String = ""
        private var bounceStartMs: Long = 0L
        private var tapHopAtMs: Long = -10_000L
        private var petWiggleAtMs: Long = -10_000L
        private var blendedPose: RobotBodyPose? = null
        private var lastPoseFrameMs: Long = 0L
        private var touchGazeX = 0f
        private var touchGazeY = 0f
        private var touching = false
        private var petDist = 0f
        private var lastTouchX = 0f
        private var lastTouchY = 0f
        private var petTriggered = false
        private var lastRobotBounds: RectF? = null

        fun triggerBounce() {
            bounceStartMs = System.currentTimeMillis()
            invalidate()
        }

        private val stageBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0B101A.toInt()
        }
        private val stageOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x4D36D1FF
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * density
        }
        private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF151D2E.toInt()
        }
        private val bubbleStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x80C4A1FF.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.4f * density
        }
        private val bubbleText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF4F1FF.toInt()
            textAlign = Paint.Align.CENTER
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14f, resources.displayMetrics)
        }
        private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF8AA8C4.toInt()
            textAlign = Paint.Align.CENTER
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, resources.displayMetrics)
        }

        init {
            isClickable = true
            isFocusable = true
            isLongClickable = true
            cameraDistance = 14000f * density
            contentDescription = AppLocale.pick(
                context,
                "EMO full-body robot — tap head, visor, cheeks, belly, or feet",
                "EMO ফুল-বডি রোবট — মাথা, চোখ, গাল, পেট বা পায়ে ট্যাপ বা আদর করো"
            )
            setOnClickListener {
                if (!petTriggered) {
                    tapHopAtMs = System.currentTimeMillis()
                    val zone = detectTouchZone(lastTouchX, lastTouchY)
                    EmoBrainHub.handleEvent(RobotEvent.BodyZoneTouch(zone))
                    invalidate()
                }
            }
            setOnLongClickListener {
                petTriggered = true
                petWiggleAtMs = System.currentTimeMillis()
                val zone = detectTouchZone(lastTouchX, lastTouchY)
                EmoBrainHub.handleEvent(RobotEvent.BodyZoneTouch(zone))
                invalidate()
                true
            }
        }

        private fun detectTouchZone(x: Float, y: Float): BodyTouchZone {
            val b = lastRobotBounds ?: return BodyTouchZone.VISOR
            val w = b.width().coerceAtLeast(1f)
            val h = b.height().coerceAtLeast(1f)
            val nx = ((x - b.left) / w).coerceIn(0f, 1f)
            val ny = ((y - b.top) / h).coerceIn(0f, 1f)
            return when {
                ny < 0.25f -> BodyTouchZone.HEAD
                ny < 0.57f -> if (nx < 0.26f || nx > 0.74f) BodyTouchZone.CHEEK else BodyTouchZone.VISOR
                ny < 0.83f -> BodyTouchZone.BELLY
                else -> BodyTouchZone.FEET
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    touching = true
                    petTriggered = false
                    petDist = 0f
                    lastTouchX = event.x
                    lastTouchY = event.y
                    updateTouchGaze(event.x, event.y)
                }
                MotionEvent.ACTION_MOVE -> {
                    updateTouchGaze(event.x, event.y)
                    val dx = event.x - lastTouchX
                    val dy = event.y - lastTouchY
                    petDist += kotlin.math.hypot(dx, dy)
                    lastTouchX = event.x
                    lastTouchY = event.y
                    if (!petTriggered && petDist > 95f * density) {
                        petTriggered = true
                        petWiggleAtMs = System.currentTimeMillis()
                        val zone = detectTouchZone(event.x, event.y)
                        EmoBrainHub.handleEvent(RobotEvent.BodyZoneTouch(zone))
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    touching = false
                    touchGazeX = 0f
                    touchGazeY = 0f
                }
            }
            return super.onTouchEvent(event)
        }

        private fun updateTouchGaze(x: Float, y: Float) {
            if (width <= 0 || height <= 0) return
            touchGazeX = ((x / width) * 2f - 1f).coerceIn(-1f, 1f)
            touchGazeY = ((y / height) * 2f - 1f).coerceIn(-1f, 1f)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (width <= 0 || height <= 0) return

            EmoBrainHub.tick()
            val brain = EmoBrainHub.brain
            val body = EmoBrainHub.bodyState
            val nowMs = System.currentTimeMillis()

            // ফিজিক্যাল 3D টিল্ট ও কান্নার সময় মৃদু কাঁপুনি
            val tremble = if (brain.isCrying) {
                sin((nowMs % 320L) / 320f * 2f * Math.PI).toFloat() * 1.6f
            } else 0f
            rotationX = (-body.pitchDeg * 0.45f).coerceIn(-12f, 12f)
            rotationY = (body.rollDeg * 0.45f + tremble).coerceIn(-12f, 12f)

            val cx = width / 2f
            val stageRect = RectF(2f * density, 2f * density, width - 2f * density, height - 2f * density)
            val stageRadius = 24f * density
            stageBgPaint.color = when (emoForm) {
                EmoForm.PURPLE_BODY -> 0xFF130F21.toInt()
                EmoForm.SLIME_V4 -> 0xFF13202E.toInt()
                EmoForm.NUMI_ORB -> 0xFF181130.toInt()
                EmoForm.EVE_PEARL -> 0xFF10202D.toInt()
                EmoForm.ZUKI_FOX -> 0xFF21130D.toInt()
                EmoForm.GHOSTIE_PUFF -> 0xFF221A3D.toInt()
                EmoForm.CLOUDIE_SKY -> 0xFF12263C.toInt()
                else -> 0xFF0A1019.toInt()
            }
            stageOutlinePaint.color = when {
                brain.isCrying -> 0x88FF5A76.toInt()
                else -> (emoForm.accentHex and 0x00FFFFFF) or (0x66 shl 24)
            }
            canvas.drawRoundRect(stageRect, stageRadius, stageRadius, stageBgPaint)
            canvas.drawRoundRect(stageRect, stageRadius, stageRadius, stageOutlinePaint)

            val bubbleBand = 44f * density
            val bottomHintBand = 26f * density
            val availH = (height - bubbleBand - bottomHintBand).coerceAtLeast(120f * density)
            val stageCy = bubbleBand + availH * 0.52f

            val gx = if (touching) touchGazeX else body.combinedGazeX()
            val gy = if (touching) touchGazeY else body.combinedGazeY()

            val activeMove = when {
                brain.isCrying -> RobotBodyMove.CRY_SIT
                brain.isFreeFalling -> RobotBodyMove.JUMP_WAVE
                brain.sleeping && pinnedBodyMove == null -> RobotBodyMove.BELLY_FLOP
                else -> pinnedBodyMove ?: RobotBodyMotionEngine.resolveAutoMove(brain, body)
            }

            val activeHdStyle = pinnedHdStyle ?: when (activeMove) {
                RobotBodyMove.BELLY_FLOP -> HdEyeStyle.CHILL
                RobotBodyMove.JUMP_WAVE -> if (pinnedBodyMove == RobotBodyMove.JUMP_WAVE) HdEyeStyle.PEEK else HdEyeStyle.fromFace(brain.mood)
                RobotBodyMove.HEAD_TILT -> if (pinnedBodyMove == RobotBodyMove.HEAD_TILT) HdEyeStyle.GLANCE else HdEyeStyle.fromFace(brain.mood)
                RobotBodyMove.DIZZY_WOBBLE -> HdEyeStyle.GOOGLY
                else -> HdEyeStyle.fromFace(brain.mood)
            }

            val drawnKey = "${activeMove.name}:${if (hdEyesEnabled) activeHdStyle.name else brain.mood.name}:${emoForm.name}"
            if (drawnKey != lastDrawnKey) {
                lastDrawnKey = drawnKey
                bounceStartMs = nowMs
            }

            val elapsedBounce = (nowMs - bounceStartMs).coerceAtLeast(0L)
            val (bScaleX, bScaleY) = if (elapsedBounce in 1L..260L) {
                val t = elapsedBounce / 260f
                val wave = sin(t * Math.PI.toFloat())
                (1f - 0.06f * wave) to (1f + 0.08f * wave)
            } else {
                1f to 1f
            }

            val resolvedProp = when {
                brain.isCrying -> EmoProp.NONE
                pinnedProp != null -> pinnedProp!!
                else -> EmoBrainHub.activeForcedProp(nowMs)
                    ?: activeMove.defaultProp.takeIf { it != EmoProp.NONE }
                    ?: body.activeProp
            }
            val abilityGlow = EmoBrainHub.activeAbilityFactor(emoForm, nowMs)
            val targetPose = RobotBodyMotionEngine.samplePose(
                move = activeMove,
                nowMs = nowMs,
                tiltRollDeg = body.rollDeg,
                tiltPitchDeg = body.pitchDeg,
                tapHopElapsedMs = nowMs - tapHopAtMs,
                petWiggleElapsedMs = nowMs - petWiggleAtMs,
                personality = emoForm.personality,
                abilityGlow = abilityGlow,
            )
            val dtMs = if (lastPoseFrameMs == 0L) 16L else (nowMs - lastPoseFrameMs).coerceIn(4L, 64L)
            lastPoseFrameMs = nowMs
            val blendAlpha = (dtMs / 110f).coerceIn(0.12f, 0.45f)
            val pose = (blendedPose?.let { RobotBodyMotionEngine.lerpPose(it, targetPose, blendAlpha) } ?: targetPose)
                .copy(prop = resolvedProp)
            blendedPose = pose

            val activeEffect = when {
                abilityGlow > 0f -> emoForm.ability.abilityEffect
                body.lastEffect != BodyEffect.NONE -> body.lastEffect
                else -> emoForm.personality.signatureEffect
            }
            val robotBounds = EmoCompanionRenderer.draw(
                form = emoForm,
                canvas = canvas,
                cx = cx,
                cy = stageCy,
                maxW = width - 20f * density,
                maxH = availH,
                pose = pose,
                hdEyesEnabled = hdEyesEnabled,
                hdStyle = activeHdStyle,
                face = brain.mood,
                blink = if (brain.sleeping || activeMove == RobotBodyMove.BELLY_FLOP) 0.85f else blink.tick(),
                gazeNormX = gx,
                gazeNormY = gy,
                isCrying = brain.isCrying,
                effect = activeEffect,
                effectAgeMs = nowMs - body.lastEffectAtMs,
                nowMs = nowMs,
                visorBounceX = bScaleX,
                visorBounceY = bScaleY,
                accentColor = emoForm.accentHex,
            )
            lastRobotBounds = robotBounds

            brain.speechText?.let { speech ->
                bubbleStroke.color = (emoForm.accentHex and 0x00FFFFFF) or (0x99 shl 24)
                bubblePaint.color = when (emoForm) {
                    EmoForm.PURPLE_BODY -> 0xFF211738.toInt()
                    EmoForm.SLIME_V4 -> 0xFF14273B.toInt()
                    EmoForm.NUMI_ORB -> 0xFF271A47.toInt()
                    EmoForm.EVE_PEARL -> 0xFF13283A.toInt()
                    EmoForm.ZUKI_FOX -> 0xFF331B0E.toInt()
                    EmoForm.GHOSTIE_PUFF -> 0xFF2E2352.toInt()
                    EmoForm.CLOUDIE_SKY -> 0xFF142D49.toInt()
                    else -> 0xFF102738.toInt()
                }
                val maxW = (width - 28f * density).coerceAtLeast(100f)
                val tw = bubbleText.measureText(speech)
                val bw = (tw + 28f * density).coerceAtMost(maxW)
                val bh = 34f * density
                val top = (robotBounds.top - bh - 6f * density).coerceIn(8f * density, bubbleBand)
                val rect = RectF(cx - bw / 2f, top, cx + bw / 2f, top + bh)
                canvas.drawRoundRect(rect, 16f * density, 16f * density, bubblePaint)
                canvas.drawRoundRect(rect, 16f * density, 16f * density, bubbleStroke)
                val fm = bubbleText.fontMetrics
                canvas.drawText(speech, cx, rect.centerY() - (fm.ascent + fm.descent) / 2f, bubbleText)
            }

            val isBn = AppLocale.isBangla(context)
            val hint = when {
                brain.isCrying -> if (isBn) "😢 পড়ে ব্যথা পেয়েছে — ট্যাপ বা আদর করো" else "😢 Dropped & hurt — tap or pet to comfort"
                brain.sleeping || activeMove == RobotBodyMove.BELLY_FLOP -> if (isBn) "😴 ঘুমন্ত ভঙ্গি — ট্যাপ করলে লাফ দিয়ে জাগবে" else "😴 Sleepy pose — tap to wake up"
                else -> if (isBn) {
                    "${activeMove.badge} ${activeMove.titleBn} · ট্যাপ করলে লাফ দেবে, বোলালে আদর নেবে"
                } else {
                    "${activeMove.badge} ${activeMove.titleEn} · Tap to jump, stroke to pet"
                }
            }
            canvas.drawText(hint, cx, height - 9f * density, hintPaint)

            if (isAttachedToWindow) {
                postInvalidateOnAnimation()
            }
        }
    }
}
