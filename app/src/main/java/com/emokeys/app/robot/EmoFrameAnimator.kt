package com.emokeys.app.robot

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.emokeys.app.EmoKeyboardCoachHub
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/**
 * 60fps ইউনিফাইড EMO রোবট ফ্রেম অ্যানিমেটর।
 * - কী-বোর্ডের গ্লাস কী-গুলোর নিচে কিউট 3D ফুল-বডি রোবট (Purple Lavender 3D / Classic Cyan) আঁকে
 * - পরিস্থিতি বুঝে ৩২টি ফেস রিয়্যাকশন, ৮টি HD অ্যানিমেটেড চোখ, এবং ফুল-বডি মুভ একসাথে সমন্বয় করে
 * - কী-প্রেস অনুযায়ী চোখের gaze tracking, ট্যাপ হপ, সেন্সর টিল্ট ও idle খেলাধুলা চালায়।
 */
class EmoFrameAnimator(
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    val brain: RobotBrain = RobotBrain(nowMs),
) {

    private val blink = BlinkAnimator(nowMs)
    private val typingMood = TypingMoodTracker()

    var privacyMode: Boolean = false

    var currentMove: RobotBodyMove = RobotBodyMove.IDLE
        private set
    var currentUsingHdEyes: Boolean = true
        private set
    var currentHdStyle: HdEyeStyle = HdEyeStyle.SPARKLE
        private set

    private var lastMood: FaceId = brain.mood
    private var moodChangedAtMs: Long = 0L
    private var sleepFactor: Float = 0f

    private var targetGazeNormX: Float = 0f
    private var targetGazeNormY: Float = 0f
    private var curGazeNormX: Float = 0f
    private var curGazeNormY: Float = 0f
    private var lastGazeInputMs: Long = 0L
    private var lastInteractionMs: Long = nowMs()
    private var localTapHopAtMs: Long = -10_000L
    private var localPetWiggleAtMs: Long = -10_000L
    private var messageSentAtMs: Long = -10_000L
    private var celebrationAtMs: Long = -10_000L
    private var lastParticleEffect: BodyEffect = BodyEffect.NONE
    private var lastParticleAtMs: Long = -10_000L
    private var typingCombo: Int = 0
    private var lastComboKeyMs: Long = 0L
    private var lastBlankTapMs: Long = -10_000L
    private var lastEmoForm: EmoForm = EmoForm.PURPLE_BODY
    private var lastFrameMs: Long = nowMs()
    var currentRoamNormX: Float = 0f
        private set
    var currentRoamNormY: Float = 0f
        private set

    private var curPose: RobotBodyPose = RobotBodyMotionEngine.samplePose(RobotBodyMove.IDLE, lastFrameMs)

    private val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var auraW = 0f
    private var auraH = 0f
    private var auraCx = 0f
    private var auraCy = 0f
    private var auraGlowColor = 0
    private var auraShader: RadialGradient? = null

    fun onKeyTap(normX: Float, normY: Float, isBackspace: Boolean, keyOut: String? = null) {
        val now = nowMs()
        targetGazeNormX = normX.coerceIn(-1f, 1f)
        targetGazeNormY = normY.coerceIn(-1f, 1f)
        lastGazeInputMs = now
        lastInteractionMs = now

        if (now - localTapHopAtMs >= 320L) {
            localTapHopAtMs = now
        }

        if (isBackspace) {
            typingCombo = 0
        } else {
            typingCombo = if (now - lastComboKeyMs <= 950L) (typingCombo + 1).coerceAtMost(40) else 1
            lastComboKeyMs = now
        }

        if (privacyMode) return

        when (keyOut ?: "") {
            "!" -> {
                brain.express(FaceId.HYPED, text = null, funDelta = 1, wakeUp = true)
                celebrationAtMs = now
                lastParticleEffect = BodyEffect.SPARKLES
                lastParticleAtMs = now
            }
            "?" -> {
                brain.express(FaceId.CURIOUS, text = null, funDelta = 1, wakeUp = true)
            }
            "@", "#", "$", "%" -> {
                brain.express(FaceId.PIE_WINK, text = null, funDelta = 1, wakeUp = true)
            }
            "♪", "♫", "~", "*" -> {
                brain.express(FaceId.DJ_VIBE, text = null, funDelta = 1, wakeUp = true)
                lastParticleEffect = BodyEffect.MUSIC
                lastParticleAtMs = now
            }
            ".", "।" -> {
                if (typingCombo >= 5) {
                    brain.express(FaceId.SMILE, text = null, funDelta = 1, wakeUp = true)
                }
            }
            in "0".."9", in "০".."৯" -> {
                brain.express(FaceId.TALL_TOON, text = null, funDelta = 1, wakeUp = true)
            }
            " " -> {
                if (typingCombo % 6 == 0 && typingCombo > 0) {
                    brain.express(FaceId.GIGGLE, text = null, funDelta = 1, wakeUp = true)
                }
            }
        }

        val comboStep = brain.personality.comboThreshold.coerceAtLeast(3)
        if (!isBackspace && typingCombo > 0 && typingCombo % comboStep == 0) {
            celebrationAtMs = now
            lastParticleEffect = lastEmoForm.ability.abilityEffect
            lastParticleAtMs = now
        }

        typingMood.onKeyTap(isBackspace, now)?.let { ev ->
            brain.handle(ev)
            if (ev == RobotEvent.TypingFast) {
                celebrationAtMs = now
                lastParticleEffect = lastEmoForm.ability.abilityEffect
                lastParticleAtMs = now
            } else if (ev == RobotEvent.BackspaceBurst) {
                lastParticleEffect = if (brain.personality == EmoPersonality.COZY_GHOSTIE) {
                    BodyEffect.MIST_HEARTS
                } else {
                    BodyEffect.ANGER_SPARK
                }
                lastParticleAtMs = now
            }
        }
    }

    fun onBlankTap() {
        val now = nowMs()
        val isDoubleTap = (now - lastBlankTapMs) in 1L..450L
        lastBlankTapMs = now
        lastInteractionMs = now
        localTapHopAtMs = now
        localPetWiggleAtMs = now
        if (privacyMode) return
        if (isDoubleTap) {
            brain.applyCharacterAbility(lastEmoForm, now)
            celebrationAtMs = now
            lastParticleEffect = lastEmoForm.ability.abilityEffect
            lastParticleAtMs = now
        } else {
            brain.handle(RobotEvent.Tap)
            celebrationAtMs = now
            lastParticleEffect = BodyEffect.HEARTS
            lastParticleAtMs = now
        }
    }

    fun onWordCommitted(word: String, isPassword: Boolean) {
        if (privacyMode || isPassword) return
        val now = nowMs()
        lastInteractionMs = now
        typingMood.onWordCommitted(word)?.let { ev ->
            brain.handle(ev)
            when (ev) {
                RobotEvent.KeywordLove,
                RobotEvent.KeywordKiss -> {
                    celebrationAtMs = now
                    localTapHopAtMs = now
                    localPetWiggleAtMs = now
                    lastParticleEffect = BodyEffect.HEARTS
                    lastParticleAtMs = now
                }
                RobotEvent.KeywordLaugh,
                RobotEvent.KeywordCute,
                RobotEvent.KeywordCool -> {
                    celebrationAtMs = now
                    localTapHopAtMs = now
                    localPetWiggleAtMs = now
                    lastParticleEffect = BodyEffect.SPARKLES
                    lastParticleAtMs = now
                }
                RobotEvent.KeywordDance,
                RobotEvent.KeywordMusic,
                RobotEvent.KeywordGuitar,
                RobotEvent.KeywordSing,
                RobotEvent.KeywordParty -> {
                    celebrationAtMs = now
                    localTapHopAtMs = now
                    localPetWiggleAtMs = now
                    lastParticleEffect = BodyEffect.MUSIC
                    lastParticleAtMs = now
                }
                RobotEvent.KeywordSleepy -> {
                    lastParticleEffect = BodyEffect.ZZZ
                    lastParticleAtMs = now
                }
                RobotEvent.KeywordAnger -> {
                    lastParticleEffect = BodyEffect.ANGER_SPARK
                    lastParticleAtMs = now
                }
                RobotEvent.KeywordShock -> localTapHopAtMs = now
                else -> {}
            }
        }
    }

    fun onMessageSent(isPassword: Boolean) {
        if (privacyMode || isPassword) return
        val now = nowMs()
        lastInteractionMs = now
        messageSentAtMs = now
        localTapHopAtMs = now
        lastParticleEffect = BodyEffect.HEARTS
        lastParticleAtMs = now
        brain.handle(RobotEvent.MessageSent)
    }

    fun reset() {
        brain.resetMemory()
        typingMood.reset()
        lastMood = brain.mood
        targetGazeNormX = 0f
        targetGazeNormY = 0f
        curGazeNormX = 0f
        curGazeNormY = 0f
        localTapHopAtMs = -10_000L
        localPetWiggleAtMs = -10_000L
        messageSentAtMs = -10_000L
        celebrationAtMs = -10_000L
        lastParticleEffect = BodyEffect.NONE
        lastParticleAtMs = -10_000L
        typingCombo = 0
        lastComboKeyMs = 0L
        currentMove = RobotBodyMove.IDLE
        currentUsingHdEyes = true
        currentHdStyle = HdEyeStyle.SPARKLE
        currentRoamNormX = 0f
        currentRoamNormY = 0f
        curPose = RobotBodyMotionEngine.samplePose(RobotBodyMove.IDLE, nowMs())
    }

    /** কী-বোর্ড ব্যাকগ্রাউন্ডের জন্য ৬০fps ফুল-বডি / Old Face + ১২টি HD/কার্টুন চোখ + ৪০টি রিয়্যাকশন + ফুল কিবোর্ড রোমিং ফ্রেম আঁকে। */
    fun drawBackdrop(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        areaW: Float,
        areaH: Float,
        accentColor: Int = 0xFF36D1FF.toInt(),
        skin: RobotBodySkin = RobotBodySkin.LAVENDER_3D,
        visualMode: EmoVisualMode = EmoVisualMode.AUTO_UNIFIED,
        bodyState: EmoBodyState = EmoBodyState(),
        isVoiceListening: Boolean = false,
        forcedMove: RobotBodyMove? = null,
        forcedHdEye: HdEyeStyle? = null,
        externalTapHopAtMs: Long = -10_000L,
        externalPetWiggleAtMs: Long = -10_000L,
        emoForm: EmoForm = if (skin == RobotBodySkin.LAVENDER_3D) EmoForm.PURPLE_BODY else EmoForm.BLUE_BODY,
        forcedProp: EmoProp? = null,
        backdropScale: Float = 1f,
    ) {
        if (areaW <= 0f || areaH <= 0f) return
        val now = nowMs()
        val dt = ((now - lastFrameMs).coerceIn(1L, 64L)) / 1000f
        lastFrameMs = now

        lastEmoForm = emoForm
        brain.personality = emoForm.personality
        if (!privacyMode) {
            brain.tick()
        }
        val coachMsg = EmoKeyboardCoachHub.currentMessage(now)?.takeIf {
            (!privacyMode || it.id == "privacy_shield") &&
                EmoKeyboardCoachHub.isBoardEligibleForActivePref(it)
        }
        val coachFace = if (coachMsg != null) EmoKeyboardCoachHub.activeBoardFace(now) else null
        val activeMood = when {
            privacyMode -> FaceId.CALM
            coachFace != null -> coachFace
            else -> brain.mood
        }
        if (activeMood != lastMood) {
            lastMood = activeMood
            moodChangedAtMs = now
        }

        // Smooth gaze return after 1.1s idle, plus gentle idle curiosity look
        if (now - lastGazeInputMs > 1100L) {
            val idlePhase = (now % 9000L) / 9000f * 2f * PI.toFloat()
            targetGazeNormX = sin(idlePhase) * 0.34f
            targetGazeNormY = sin(idlePhase * 0.5f) * 0.14f
        }
        val lerpRate = (dt * 12f).coerceIn(0f, 1f)
        curGazeNormX += (targetGazeNormX - curGazeNormX) * lerpRate
        curGazeNormY += (targetGazeNormY - curGazeNormY) * lerpRate

        // Blend typing gaze with live accelerometer tilt gaze if available
        val combinedGazeX = (curGazeNormX + bodyState.tiltGazeX * 0.55f).coerceIn(-1f, 1f)
        val combinedGazeY = (curGazeNormY + bodyState.tiltGazeY * 0.55f).coerceIn(-1f, 1f)

        // Smooth sleep blend
        val targetSleep = if (!privacyMode && brain.sleeping) 1f else 0f
        sleepFactor += (targetSleep - sleepFactor) * (dt * 6f).coerceIn(0f, 1f)

        // Visor bounce overshoot animation on mood switch (~240ms)
        val elapsedMood = (now - moodChangedAtMs).coerceAtLeast(0L)
        val (visorScaleX, visorScaleY) = if (elapsedMood < 240L) {
            val t = elapsedMood / 240f
            val wave = sin(t * PI.toFloat())
            (1f - 0.08f * wave) to (1f + 0.11f * wave)
        } else {
            val breath = sin(((now % 3400L) / 3400f) * 2f * PI.toFloat()) * 0.016f
            1f to (1f + breath)
        }

        val glowColor = if (emoForm == EmoForm.OLD_FACE) accentColor else emoForm.accentHex
        if (auraShader == null || auraW != areaW || auraH != areaH || auraCx != cx || auraCy != cy || auraGlowColor != glowColor) {
            auraW = areaW
            auraH = areaH
            auraCx = cx
            auraCy = cy
            auraGlowColor = glowColor
            val radius = (minOf(areaW, areaH) * 0.85f).coerceAtLeast(24f)
            auraShader = RadialGradient(
                cx,
                cy,
                radius,
                intArrayOf(
                    (glowColor and 0x00FFFFFF) or (0x34 shl 24),
                    (glowColor and 0x00FFFFFF) or (0x10 shl 24),
                    0x00000000,
                ),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        auraPaint.shader = auraShader
        canvas.drawRect(cx - areaW / 2f, cy - areaH / 2f, cx + areaW / 2f, cy + areaH / 2f, auraPaint)

        // 1. Situational full-body move resolution
        val targetMove = when {
            privacyMode -> RobotBodyMove.IDLE
            forcedMove != null -> forcedMove
            else -> RobotBodyMotionEngine.resolveKeyboardMove(
                brain = brain,
                body = bodyState,
                nowMs = now,
                lastInteractionMs = lastInteractionMs,
                isVoiceListening = isVoiceListening,
                messageSentAtMs = messageSentAtMs,
                celebrationAtMs = celebrationAtMs,
                typingCombo = typingCombo,
            )
        }
        currentMove = targetMove

        val tapHopAt = max(localTapHopAtMs, externalTapHopAtMs)
        val petWiggleAt = max(localPetWiggleAtMs, externalPetWiggleAtMs)
        val tapElapsed = if (tapHopAt > 0L && now >= tapHopAt) now - tapHopAt else -1L
        val petElapsed = if (petWiggleAt > 0L && now >= petWiggleAt) now - petWiggleAt else -1L

        val abilityGlow = if (privacyMode) 0f else EmoBrainHub.activeAbilityFactor(emoForm, now)
        val rawTargetPose = RobotBodyMotionEngine.samplePose(
            move = targetMove,
            nowMs = now,
            tiltRollDeg = bodyState.rollDeg,
            tiltPitchDeg = bodyState.pitchDeg,
            tapHopElapsedMs = tapElapsed,
            petWiggleElapsedMs = petElapsed,
            personality = emoForm.personality,
            abilityGlow = abilityGlow,
        )
        val brainProp = brain.effectiveProp(now).takeIf { it != EmoProp.NONE }
        val activeProp = forcedProp
            ?: brainProp
            ?: targetMove.defaultProp.takeIf { it != EmoProp.NONE }
            ?: bodyState.activeProp
        val boardAccent = when (coachMsg?.severity) {
            EmoKeyboardCoachHub.CoachSeverity.LIMIT_EXHAUSTED -> 0xFFFF9800.toInt()
            EmoKeyboardCoachHub.CoachSeverity.ERROR -> 0xFFFF4D6D.toInt()
            EmoKeyboardCoachHub.CoachSeverity.MISSING_SETTING -> 0xFFFFB300.toInt()
            EmoKeyboardCoachHub.CoachSeverity.THINKING -> 0xFF38E8FF.toInt()
            EmoKeyboardCoachHub.CoachSeverity.COACHING_TIP -> 0xFF00E676.toInt()
            EmoKeyboardCoachHub.CoachSeverity.READY -> 0xFF4CAF50.toInt()
            null -> 0
        }
        val mergedTargetPose = rawTargetPose.copy(
            prop = activeProp,
            boardTitle = coachMsg?.boardTitle,
            boardAccentHex = boardAccent,
        )
        curPose = RobotBodyMotionEngine.lerpPose(curPose, mergedTargetPose, (dt * 9.5f).coerceIn(0.08f, 1f))
            .copy(
                boardTitle = coachMsg?.boardTitle,
                boardAccentHex = boardAccent,
            )

        // Full-keyboard roaming ("pura keybord ghura") across key area without clipping edges
        val isIdlePlayMode = (now - lastInteractionMs > 2800L) && forcedMove == null && !isVoiceListening
        val keyFollowX = if (!privacyMode && now - lastGazeInputMs <= 1800L) curGazeNormX * 0.24f else 0f
        val keyFollowY = if (!privacyMode && now - lastGazeInputMs <= 1800L) curGazeNormY * 0.14f else 0f
        val idlePatrolX = if (!privacyMode && !brain.sleeping && isIdlePlayMode) {
            sin((now % 14_000L) / 14_000f * 2f * PI.toFloat()) * 0.34f
        } else 0f
        val targetRoamX = if (privacyMode || brain.sleeping) 0f else (curPose.roamNormX + keyFollowX + idlePatrolX).coerceIn(-0.78f, 0.78f)
        val targetRoamY = if (privacyMode || brain.sleeping) 0f else (curPose.roamNormY + keyFollowY).coerceIn(-0.28f, 0.28f)
        val roamRate = (dt * 4.5f).coerceIn(0.05f, 1f)
        currentRoamNormX += (targetRoamX - currentRoamNormX) * roamRate
        currentRoamNormY += (targetRoamY - currentRoamNormY) * roamRate

        val roamDx = currentRoamNormX * (areaW * 0.34f)
        val roamDy = currentRoamNormY * (areaH * 0.14f)
        val drawCx = cx + roamDx
        val drawCy = cy + roamDy

        // 2. Situational 12 HD/Toon Eyes vs 40 Face Reactions inside visor
        val useHdEyes = if (privacyMode) {
            true
        } else {
            RobotBodyMotionEngine.shouldUseHdEyes(
                face = activeMood,
                mode = visualMode,
                hasForcedHdEye = forcedHdEye != null,
                preferClassicFaces = (emoForm == EmoForm.OLD_FACE),
            )
        }
        val activeHdStyle = when {
            privacyMode -> HdEyeStyle.CHILL
            forcedHdEye != null -> forcedHdEye
            else -> RobotBodyMotionEngine.resolveSituationalHdEye(
                face = activeMood,
                nowMs = now,
                isVoiceListening = isVoiceListening,
                isIdlePlay = isIdlePlayMode,
            )
        }
        currentUsingHdEyes = useHdEyes
        currentHdStyle = activeHdStyle

        val blinkProgress = maxOf(blink.tick(), sleepFactor * 0.78f)

        val bodyEffectAge = if (bodyState.lastEffectAtMs > 0L && now >= bodyState.lastEffectAtMs) {
            now - bodyState.lastEffectAtMs
        } else {
            99_999L
        }
        val localEffectAge = if (lastParticleAtMs > 0L && now >= lastParticleAtMs) {
            now - lastParticleAtMs
        } else {
            99_999L
        }
        val (activeEffect, finalEffectAge) = when {
            privacyMode -> BodyEffect.NONE to 0L
            abilityGlow > 0f -> emoForm.ability.abilityEffect to 0L
            lastParticleEffect != BodyEffect.NONE && localEffectAge in 0L..2500L ->
                lastParticleEffect to localEffectAge
            bodyState.lastEffect != BodyEffect.NONE && bodyEffectAge <= 2600L ->
                bodyState.lastEffect to bodyEffectAge
            celebrationAtMs > 0L && now - celebrationAtMs in 0L..2100L ->
                BodyEffect.HEARTS to (now - celebrationAtMs)
            emoForm.personality.signatureEffect !in listOf(BodyEffect.SPARKLES, BodyEffect.HEARTS) ->
                emoForm.personality.signatureEffect to 0L
            else -> BodyEffect.NONE to 0L
        }

        val cyOffset = when (emoForm) {
            EmoForm.SLIME_V4 -> areaH * 0.03f
            EmoForm.OLD_FACE -> areaH * 0.01f
            else -> areaH * 0.02f
        }
        val hRatio = if (emoForm == EmoForm.PURPLE_BODY || emoForm == EmoForm.BLUE_BODY) 0.90f else 0.88f
        val safeScale = backdropScale.coerceIn(0.65f, 1.30f)
        EmoCompanionRenderer.draw(
            form = emoForm,
            canvas = canvas,
            cx = drawCx,
            cy = drawCy + cyOffset,
            maxW = areaW * 0.88f * safeScale,
            maxH = areaH * hRatio * safeScale,
            pose = curPose,
            hdEyesEnabled = useHdEyes,
            hdStyle = activeHdStyle,
            face = activeMood,
            blink = blinkProgress,
            gazeNormX = combinedGazeX,
            gazeNormY = combinedGazeY,
            isCrying = !privacyMode && (brain.isCrying || activeMood == FaceId.CRY_RIVER),
            effect = activeEffect,
            effectAgeMs = finalEffectAge,
            nowMs = now,
            visorBounceX = visorScaleX,
            visorBounceY = visorScaleY,
            accentColor = accentColor,
        )
    }
}
