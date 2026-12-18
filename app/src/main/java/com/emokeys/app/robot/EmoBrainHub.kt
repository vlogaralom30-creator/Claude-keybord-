package com.emokeys.app.robot

import android.os.Handler
import android.os.Looper
import com.emokeys.app.AppLocale
import java.util.concurrent.CopyOnWriteArraySet

/**
 * পুরো অ্যাপ জুড়ে EMO রোবটের একক ব্রেন, ভয়েস ও বডি সেন্সর স্টেট হাব।
 */
sealed interface AbilityTriggerResult {
    data class Triggered(val form: EmoForm, val cooldownMs: Long) : AbilityTriggerResult
    data class OnCooldown(val form: EmoForm, val remainingMs: Long) : AbilityTriggerResult
}

object EmoBrainHub {

    const val ABILITY_DURATION_MS = 3_400L
    const val ABILITY_COOLDOWN_MS = 8_000L

    val brain: RobotBrain = RobotBrain()

    private val lock = Any()
    private val mainHandler by lazy {
        runCatching { Handler(Looper.getMainLooper()) }.getOrNull()
    }
    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    private val eventSinks = CopyOnWriteArraySet<(RobotEvent) -> Unit>()
    private val roamUrgeListeners = CopyOnWriteArraySet<() -> Unit>()

    @Volatile
    var activeAbilityForm: EmoForm? = null
        private set

    @Volatile
    var abilityActiveUntilMs: Long = 0L
        private set

    @Volatile
    var abilityCooldownUntilMs: Long = 0L
        private set

    @Volatile
    var isVoiceListening: Boolean = false
        private set

    @Volatile
    var isRoamingOutside: Boolean = false
        private set

    @Volatile
    var bodyState: EmoBodyState = EmoBodyState()
        private set

    @Volatile
    private var forcedMove: RobotBodyMove? = null

    @Volatile
    private var forcedMoveExpiresAtMs: Long = 0L

    @Volatile
    private var forcedHdEye: HdEyeStyle? = null

    @Volatile
    private var forcedHdEyeExpiresAtMs: Long = 0L

    @Volatile
    private var forcedProp: EmoProp? = null

    @Volatile
    private var forcedPropExpiresAtMs: Long = 0L

    @Volatile
    var lastKeyboardHopAtMs: Long = -10_000L
        private set

    @Volatile
    var lastKeyboardPetAtMs: Long = -10_000L
        private set

    @Volatile
    var lastDashFleeAtMs: Long = -10_000L
        private set

    @Volatile
    var lastWallBounceAtMs: Long = -10_000L
        private set

    @Volatile
    var wallBounceDirX: Float = 0f
        private set

    @Volatile
    var wallBounceDirY: Float = 0f
        private set

    @Volatile
    var isGrabHeld: Boolean = false
        private set

    @Volatile
    var isEdgeParked: Boolean = false
        private set

    @Volatile
    var victoryCheerUntilMs: Long = 0L
        private set

    @Volatile
    var victoryCheerSpeech: String = ""
        private set

    fun isVictoryCheerActive(nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs < victoryCheerUntilMs && victoryCheerUntilMs > 0L

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun addEventSink(sink: (RobotEvent) -> Unit) {
        eventSinks.add(sink)
    }

    fun removeEventSink(sink: (RobotEvent) -> Unit) {
        eventSinks.remove(sink)
    }

    fun updateBody(transform: (EmoBodyState) -> EmoBodyState) {
        synchronized(lock) {
            bodyState = transform(bodyState)
        }
        notifyListeners()
    }

    fun addRoamUrgeListener(listener: () -> Unit) {
        roamUrgeListeners.add(listener)
    }

    fun removeRoamUrgeListener(listener: () -> Unit) {
        roamUrgeListeners.remove(listener)
    }

    fun setRoamingOutside(outside: Boolean) {
        synchronized(lock) {
            isRoamingOutside = outside
            if (!outside) {
                isGrabHeld = false
                isEdgeParked = false
            }
            brain.setRoamingOutside(outside)
        }
        notifyListeners()
    }

    fun setEdgeParked(parked: Boolean) {
        val changed: Boolean
        synchronized(lock) {
            changed = isEdgeParked != parked
            isEdgeParked = parked
            brain.setEdgeParked(parked)
        }
        if (changed) notifyListeners()
    }

    fun setGrabHeld(held: Boolean) {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            isGrabHeld = held
            if (held) {
                brain.handle(RobotEvent.GrabHold)
                bodyState = bodyState.copy(lastEffect = BodyEffect.HEARTS, lastEffectAtMs = now)
                lastKeyboardPetAtMs = now
            }
        }
        notifyListeners()
    }

    fun triggerDashFlee() {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            lastDashFleeAtMs = now
            lastKeyboardHopAtMs = now
            brain.handle(RobotEvent.ChasePoke)
            bodyState = bodyState.copy(lastEffect = BodyEffect.SPARKLES, lastEffectAtMs = now)
        }
        notifyListeners()
    }

    fun triggerWallBounce(dirX: Int, dirY: Int) {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            // Avoid spamming bounce sound/state when sliding gently along wall
            if (now - lastWallBounceAtMs < 380L) return
            lastWallBounceAtMs = now
            wallBounceDirX = dirX.toFloat().coerceIn(-1f, 1f)
            wallBounceDirY = dirY.toFloat().coerceIn(-1f, 1f)
            brain.handle(RobotEvent.WallBounce)
        }
        notifyListeners()
    }

    fun triggerEffect(effect: BodyEffect) {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            bodyState = bodyState.copy(lastEffect = effect, lastEffectAtMs = now)
        }
        notifyListeners()
    }

    fun syncPersonality(form: EmoForm) {
        val now = System.currentTimeMillis()
        val changed: Boolean
        synchronized(lock) {
            changed = brain.personality != form.personality
            brain.personality = form.personality
            val age = now - bodyState.lastEffectAtMs
            if (changed && !brain.isCrying && age > 2_600L) {
                bodyState = bodyState.copy(
                    lastEffect = form.personality.signatureEffect,
                    lastEffectAtMs = now,
                )
            }
        }
        if (changed) notifyListeners()
    }

    fun tick() {
        val now = System.currentTimeMillis()
        val changed: Boolean
        val triggerRoamUrge: Boolean
        synchronized(lock) {
            val beforeMood = brain.mood
            val beforeSleep = brain.sleeping
            val beforeCry = brain.isCrying
            val beforeActivity = brain.lifeActivity
            val beforeProp = bodyState.activeProp
            brain.tick()
            val brainProp = brain.effectiveProp(now)
            val resolvedProp = forcedProp?.takeIf { now <= forcedPropExpiresAtMs } ?: brainProp
            if (resolvedProp != beforeProp) {
                bodyState = bodyState.copy(
                    activeProp = resolvedProp,
                    lastEffect = if (resolvedProp != EmoProp.NONE) BodyEffect.MUSIC else bodyState.lastEffect,
                    lastEffectAtMs = if (resolvedProp != EmoProp.NONE) now else bodyState.lastEffectAtMs,
                )
            }
            triggerRoamUrge = brain.wantsRoamOutside && !isRoamingOutside
            changed = (beforeMood != brain.mood ||
                beforeSleep != brain.sleeping ||
                beforeCry != brain.isCrying ||
                beforeActivity != brain.lifeActivity ||
                resolvedProp != beforeProp)
        }
        if (changed) notifyListeners()
        if (triggerRoamUrge) notifyRoamUrgeListeners()
    }

    fun handleEvent(event: RobotEvent) {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            brain.handle(event)
            val effect = when (event) {
                RobotEvent.Dropped -> BodyEffect.TEARS
                RobotEvent.Shake, RobotEvent.CompassSpin -> BodyEffect.STARS
                RobotEvent.FingerprintMatched, RobotEvent.LongPress, RobotEvent.Comforted -> BodyEffect.HEARTS
                RobotEvent.EarNear -> BodyEffect.WHISPER
                RobotEvent.KeywordDance,
                RobotEvent.KeywordMusic,
                RobotEvent.KeywordGuitar,
                RobotEvent.KeywordSing -> BodyEffect.MUSIC
                RobotEvent.KeywordSleepy -> BodyEffect.ZZZ
                RobotEvent.KeywordAnger -> BodyEffect.ANGER_SPARK
                RobotEvent.KeywordLove, RobotEvent.KeywordKiss -> BodyEffect.HEARTS
                RobotEvent.KeywordLaugh,
                RobotEvent.KeywordCute,
                RobotEvent.KeywordParty,
                RobotEvent.KeywordCool,
                RobotEvent.ChasePoke -> BodyEffect.SPARKLES
                RobotEvent.GrabHold -> BodyEffect.HEARTS
                RobotEvent.WallBounce -> BodyEffect.STARS
                RobotEvent.GyroTwist -> BodyEffect.STARS
                RobotEvent.LinearBump -> BodyEffect.ANGER_SPARK
                RobotEvent.StepStride -> BodyEffect.SPARKLES
                is RobotEvent.BodyZoneTouch -> when (event.zone) {
                    BodyTouchZone.HEAD, BodyTouchZone.CHEEK -> BodyEffect.HEARTS
                    BodyTouchZone.VISOR -> BodyEffect.MIST_HEARTS
                    BodyTouchZone.BELLY, BodyTouchZone.FEET -> BodyEffect.SPARKLES
                    BodyTouchZone.NONE -> null
                }
                else -> null
            }
            val autoProp = when (event) {
                RobotEvent.KeywordMusic -> EmoProp.HEADPHONES
                RobotEvent.KeywordGuitar -> EmoProp.GUITAR
                RobotEvent.KeywordSing -> EmoProp.MIC
                RobotEvent.KeywordParty -> EmoProp.HEADPHONES
                else -> null
            }
            if (autoProp != null) {
                forcedProp = autoProp
                forcedPropExpiresAtMs = now + 7_000L
                bodyState = bodyState.copy(activeProp = autoProp)
            }
            if (event is RobotEvent.BodyZoneTouch) {
                bodyState = bodyState.copy(
                    lastTouchZone = event.zone,
                    lastTouchAtMs = now,
                )
            } else if (event == RobotEvent.StepStride) {
                bodyState = bodyState.copy(
                    stepCountSession = bodyState.stepCountSession + 1,
                    isWalking = true,
                    lastStepAtMs = now,
                )
            }
            if (effect != null) {
                bodyState = bodyState.copy(lastEffect = effect, lastEffectAtMs = now)
            }
        }
        notifyListeners()
        notifySinks(event)
    }

    fun express(
        face: FaceId,
        speech: String? = null,
        bondDelta: Int = 0,
        funDelta: Int = 0,
        wakeUp: Boolean = true,
        forceSpeech: Boolean = false,
    ) {
        synchronized(lock) {
            brain.express(
                face = face,
                text = speech,
                bondDelta = bondDelta,
                funDelta = funDelta,
                wakeUp = wakeUp,
                forceSpeech = forceSpeech,
            )
        }
        notifyListeners()
    }

    fun resetMemory() {
        synchronized(lock) {
            isVoiceListening = false
            isRoamingOutside = false
            forcedMove = null
            forcedMoveExpiresAtMs = 0L
            forcedHdEye = null
            forcedHdEyeExpiresAtMs = 0L
            forcedProp = null
            forcedPropExpiresAtMs = 0L
            lastKeyboardHopAtMs = -10_000L
            lastKeyboardPetAtMs = -10_000L
            lastDashFleeAtMs = -10_000L
            lastWallBounceAtMs = -10_000L
            wallBounceDirX = 0f
            wallBounceDirY = 0f
            isGrabHeld = false
            isEdgeParked = false
            activeAbilityForm = null
            abilityActiveUntilMs = 0L
            abilityCooldownUntilMs = 0L
            victoryCheerUntilMs = 0L
            victoryCheerSpeech = ""
            brain.resetMemory()
            bodyState = EmoBodyState()
        }
        notifyListeners()
    }

    fun triggerCharacterAbility(
        form: EmoForm,
        nowMs: Long = System.currentTimeMillis(),
    ): AbilityTriggerResult {
        val result: AbilityTriggerResult
        synchronized(lock) {
            val remaining = (abilityCooldownUntilMs - nowMs).coerceAtLeast(0L)
            if (remaining > 0L) {
                lastKeyboardHopAtMs = nowMs
                result = AbilityTriggerResult.OnCooldown(form, remaining)
            } else {
                val ab = form.ability
                brain.personality = form.personality
                brain.applyCharacterAbility(form, nowMs)
                activeAbilityForm = form
                abilityActiveUntilMs = nowMs + ABILITY_DURATION_MS
                abilityCooldownUntilMs = nowMs + ABILITY_COOLDOWN_MS
                forcedMove = ab.abilityMove
                forcedMoveExpiresAtMs = nowMs + ABILITY_DURATION_MS
                forcedHdEye = null
                forcedHdEyeExpiresAtMs = 0L
                lastKeyboardHopAtMs = nowMs
                lastKeyboardPetAtMs = nowMs
                bodyState = bodyState.copy(
                    lastEffect = ab.abilityEffect,
                    lastEffectAtMs = nowMs,
                )
                result = AbilityTriggerResult.Triggered(form, ABILITY_COOLDOWN_MS)
            }
        }
        notifyListeners()
        return result
    }

    fun activeAbilityFactor(
        form: EmoForm? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): Float {
        val activeForm = activeAbilityForm ?: return 0f
        if (form != null && activeForm != form) return 0f
        val end = abilityActiveUntilMs
        if (nowMs >= end) {
            activeAbilityForm = null
            return 0f
        }
        val remaining = (end - nowMs).coerceIn(0L, ABILITY_DURATION_MS)
        val elapsed = (ABILITY_DURATION_MS - remaining).coerceAtLeast(0L)
        val fadeIn = (elapsed / 260f).coerceIn(0f, 1f)
        val fadeOut = (remaining / 520f).coerceIn(0f, 1f)
        return minOf(fadeIn, fadeOut)
    }

    fun abilityRemainingCooldownMs(nowMs: Long = System.currentTimeMillis()): Long =
        (abilityCooldownUntilMs - nowMs).coerceAtLeast(0L)

    fun isAbilityActive(nowMs: Long = System.currentTimeMillis()): Boolean =
        activeAbilityForm != null && nowMs < abilityActiveUntilMs

    fun playBodyMove(move: RobotBodyMove, durationMs: Long = 5_500L) {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            forcedMove = move
            forcedMoveExpiresAtMs = now + durationMs
            forcedHdEye = null
            forcedHdEyeExpiresAtMs = 0L
            if (move.defaultProp != EmoProp.NONE) {
                forcedProp = move.defaultProp
                forcedPropExpiresAtMs = now + durationMs
                bodyState = bodyState.copy(activeProp = move.defaultProp)
            }
            lastKeyboardHopAtMs = now
            when (move) {
                RobotBodyMove.CRY_SIT -> brain.handle(RobotEvent.Dropped)
                RobotBodyMove.BELLY_FLOP -> brain.handle(RobotEvent.FaceDown)
                else -> brain.express(
                    face = move.previewFace,
                    text = "${move.badge} ${move.label()}",
                    bondDelta = 1,
                    funDelta = 2,
                    wakeUp = true,
                    forceSpeech = true,
                )
            }
            val moveEffect = when (move) {
                RobotBodyMove.DIZZY_WOBBLE -> BodyEffect.STARS
                RobotBodyMove.JUMP_WAVE,
                RobotBodyMove.SHY_PEEK,
                RobotBodyMove.SNUGGLE_PURR -> BodyEffect.HEARTS
                RobotBodyMove.BOOGIE_DANCE,
                RobotBodyMove.DJ_HEADPHONES,
                RobotBodyMove.GUITAR_ROCK,
                RobotBodyMove.MIC_KARAOKE -> BodyEffect.MUSIC
                RobotBodyMove.HAPPY_SPIN,
                RobotBodyMove.MOONWALK_ROAM,
                RobotBodyMove.PARTY_BOUNCE -> BodyEffect.SPARKLES
                RobotBodyMove.BELLY_FLOP -> BodyEffect.ZZZ
                else -> null
            }
            if (moveEffect != null) {
                bodyState = bodyState.copy(lastEffect = moveEffect, lastEffectAtMs = now)
            }
        }
        notifyListeners()
    }

    fun playHdEye(style: HdEyeStyle, durationMs: Long = 5_500L) {
        val now = System.currentTimeMillis()
        val mappedFace = when (style) {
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
        synchronized(lock) {
            forcedHdEye = style
            forcedHdEyeExpiresAtMs = now + durationMs
            forcedMove = null
            forcedMoveExpiresAtMs = 0L
            lastKeyboardHopAtMs = now
            brain.express(
                face = mappedFace,
                text = "${style.badge} ${style.label()}",
                funDelta = 1,
                wakeUp = true,
                forceSpeech = true,
            )
        }
        notifyListeners()
    }

    fun setProp(prop: EmoProp, durationMs: Long = 18_000L) {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            bodyState = bodyState.copy(activeProp = prop)
            brain.pinPropByUser(prop, durationMs)
            if (prop == EmoProp.NONE) {
                forcedProp = null
                forcedPropExpiresAtMs = 0L
                forcedMove = null
                forcedMoveExpiresAtMs = 0L
            } else {
                forcedProp = prop
                forcedPropExpiresAtMs = now + durationMs
                val move = when (prop) {
                    EmoProp.HEADPHONES -> RobotBodyMove.DJ_HEADPHONES
                    EmoProp.MIC -> RobotBodyMove.MIC_KARAOKE
                    EmoProp.GUITAR -> RobotBodyMove.GUITAR_ROCK
                    EmoProp.NONE -> RobotBodyMove.IDLE
                }
                forcedMove = move
                forcedMoveExpiresAtMs = now + durationMs
                brain.express(
                    face = move.previewFace,
                    text = "${prop.badge} ${prop.label()}",
                    funDelta = 2,
                    wakeUp = true,
                    forceSpeech = true,
                )
                bodyState = bodyState.copy(lastEffect = BodyEffect.MUSIC, lastEffectAtMs = now)
            }
            lastKeyboardHopAtMs = now
        }
        notifyListeners()
    }

    fun clearPlayOverrides() {
        val hadOverride = forcedMove != null || forcedHdEye != null || forcedProp != null
        forcedMove = null
        forcedMoveExpiresAtMs = 0L
        forcedHdEye = null
        forcedHdEyeExpiresAtMs = 0L
        forcedProp = null
        forcedPropExpiresAtMs = 0L
        brain.clearUserPinnedProp()
        if (hadOverride) notifyListeners()
    }

    fun triggerTapHop() {
        lastKeyboardHopAtMs = System.currentTimeMillis()
        notifyListeners()
    }

    fun triggerPetWiggle() {
        lastKeyboardPetAtMs = System.currentTimeMillis()
        notifyListeners()
    }

    fun triggerVictoryCheer(
        isBn: Boolean = AppLocale.isCurrentBangla,
        playChime: Boolean = false,
        durationMs: Long = 4_500L,
    ) {
        triggerFestivalCheer(
            themeId = com.emokeys.app.Themes.BANGLADESH_16DEC_ID,
            isBn = isBn,
            playChime = playChime,
            durationMs = durationMs,
        )
    }

    fun triggerFestivalCheer(
        themeId: String,
        isBn: Boolean = AppLocale.isCurrentBangla,
        playChime: Boolean = false,
        durationMs: Long = 4_500L,
    ) {
        val now = System.currentTimeMillis()
        val cheerMsg = when (themeId) {
            com.emokeys.app.Themes.WINTER_FROST_ID ->
                if (isBn) "❄️ বরফে স্কেটিং, ঘুড়ি ও হকি খেলা শুরু!" else "❄️ Frost Wonderland! Time to skate!"
            com.emokeys.app.Themes.NOVA_2027_ID ->
                if (isBn) "🚀 হ্যাপি ২০২৭! ভবিষ্যতের কিবোর্ড!" else "🚀 Hello 2027! HyperNova Mode!"
            com.emokeys.app.Themes.BD_21FEB_ID ->
                if (isBn) "🕊️ অমর একুশে! বাংলা আমার ভাষা" else "🕊️ Amar Ekushey 21 Feb!"
            com.emokeys.app.Themes.BD_26MAR_ID ->
                if (isBn) "🎆 শুভ স্বাধীনতা দিবস ২৬শে মার্চ!" else "🎆 Happy Independence Day 26 Mar!"
            com.emokeys.app.Themes.BD_BOISHAKH_ID ->
                if (isBn) "🌺 শুভ নববর্ষ! এসো হে বৈশাখ!" else "🌺 Shubho Noboborsho! Boishakh!"
            com.emokeys.app.Themes.BD_EID_ID ->
                if (isBn) "🌙 ঈদ মোবারক! শান্তি ও আনন্দ!" else "🌙 Eid Mubarak! Peace & Joy!"
            com.emokeys.app.Themes.BD_PUJA_ID ->
                if (isBn) "🪷 শারদীয় শুভেচ্ছা! উৎসবের আনন্দ!" else "🪷 Sharodiyo Puja Shubhechha!"
            com.emokeys.app.Themes.BD_NOBANNO_ID ->
                if (isBn) "🌾 শুভ নবান্ন! সোনার বাংলা!" else "🌾 Happy Nobanno Harvest!"
            else ->
                if (isBn) "🇧🇩 শুভ বিজয় দিবস ১৬ ডিসেম্বর!" else "🇧🇩 Happy Victory Day 16 Dec!"
        }
        val cheerFace = when (themeId) {
            com.emokeys.app.Themes.BD_21FEB_ID -> FaceId.CALM
            com.emokeys.app.Themes.BD_EID_ID, com.emokeys.app.Themes.BD_PUJA_ID -> FaceId.JOY
            else -> FaceId.HYPED
        }
        val cheerMove = when (themeId) {
            com.emokeys.app.Themes.BD_21FEB_ID -> RobotBodyMove.HEAD_TILT
            com.emokeys.app.Themes.NOVA_2027_ID,
            com.emokeys.app.Themes.BD_BOISHAKH_ID,
            com.emokeys.app.Themes.BD_26MAR_ID -> RobotBodyMove.HAPPY_SPIN
            else -> RobotBodyMove.PARTY_BOUNCE
        }
        synchronized(lock) {
            victoryCheerSpeech = cheerMsg
            victoryCheerUntilMs = now + durationMs
            forcedMove = cheerMove
            forcedMoveExpiresAtMs = now + durationMs
            lastKeyboardHopAtMs = now
            brain.express(
                face = cheerFace,
                text = cheerMsg,
                bondDelta = 2,
                funDelta = 4,
                wakeUp = true,
                forceSpeech = true,
            )
            bodyState = bodyState.copy(lastEffect = BodyEffect.SPARKLES, lastEffectAtMs = now)
        }
        if (playChime) {
            val tone = when (themeId) {
                com.emokeys.app.Themes.BD_21FEB_ID -> EmoTone.WAKE_CHIME
                com.emokeys.app.Themes.BD_BOISHAKH_ID, com.emokeys.app.Themes.BD_26MAR_ID -> EmoTone.HAPPY_CHIRP
                else -> EmoTone.RAINBOW_CHIME
            }
            EmoSoundSynth.play(tone)
        }
        notifyListeners()
    }

    fun activeForcedMove(nowMs: Long = System.currentTimeMillis()): RobotBodyMove? {
        val m = forcedMove ?: return null
        if (nowMs > forcedMoveExpiresAtMs) {
            forcedMove = null
            return null
        }
        return m
    }

    fun activeForcedHdEye(nowMs: Long = System.currentTimeMillis()): HdEyeStyle? {
        val s = forcedHdEye ?: return null
        if (nowMs > forcedHdEyeExpiresAtMs) {
            forcedHdEye = null
            return null
        }
        return s
    }

    fun activeForcedProp(nowMs: Long = System.currentTimeMillis()): EmoProp? {
        val p = forcedProp
        if (p != null) {
            if (nowMs > forcedPropExpiresAtMs) {
                forcedProp = null
            } else {
                return p
            }
        }
        return brain.effectiveProp(nowMs).takeIf { it != EmoProp.NONE }
    }

    // ---- ভয়েস ও কমান্ড লাইফসাইকেল ইভেন্ট ----

    fun onListeningStarted(isPtt: Boolean) {
        isVoiceListening = true
        express(
            face = FaceId.CURIOUS,
            speech = if (isPtt) {
                AppLocale.pickCurrent("Listening — speak now…", "শুনছি — বলুন…")
            } else {
                AppLocale.pickCurrent("Hey! Listening…", "হেই! শুনছি…")
            },
            bondDelta = 1,
            forceSpeech = true,
        )
    }

    fun onWakeDetected() {
        isVoiceListening = true
        express(
            face = FaceId.CURIOUS,
            speech = AppLocale.pickCurrent("Yes, I'm listening?", "হ্যাঁ বলুন?"),
            bondDelta = 1,
            forceSpeech = true,
        )
    }

    fun onPartialHeard(caption: String) {
        isVoiceListening = true
        val trimmed = caption.trim().take(28)
        express(
            face = FaceId.CURIOUS,
            speech = if (trimmed.isNotEmpty()) trimmed else AppLocale.pickCurrent("Listening…", "শুনছি…"),
            forceSpeech = false,
        )
    }

    fun onAwaitingConfirm() {
        isVoiceListening = false
        express(
            face = FaceId.STARE,
            speech = AppLocale.pickCurrent("Confirm this?", "নিশ্চিত করবেন?"),
            forceSpeech = true,
        )
    }

    fun onFlowRunning(appLabel: String) {
        isVoiceListening = false
        express(
            face = FaceId.SQUEEZE,
            speech = AppLocale.pickCurrent("Opening $appLabel…", "$appLabel চালু হচ্ছে…"),
            forceSpeech = true,
        )
    }

    fun onCommandSuccess(summary: String? = null) {
        isVoiceListening = false
        val clean = summary?.trim()?.take(24)
        express(
            face = FaceId.JOY,
            speech = if (!clean.isNullOrBlank()) clean else AppLocale.pickCurrent("Done! ✨", "হয়ে গেছে! ✨"),
            bondDelta = 2,
            funDelta = 3,
            forceSpeech = true,
        )
    }

    fun onCommandFailure(message: String? = null) {
        isVoiceListening = false
        val clean = message?.trim()?.take(24)
        express(
            face = FaceId.MEH,
            speech = if (!clean.isNullOrBlank()) clean else AppLocale.pickCurrent("Say that again?", "আবার বলুন?"),
            forceSpeech = true,
        )
    }

    fun onSleep() {
        isVoiceListening = false
        synchronized(lock) {
            brain.handle(RobotEvent.FaceDown)
        }
        notifyListeners()
    }

    fun onIdleStandby() {
        isVoiceListening = false
        synchronized(lock) {
            if (!brain.sleeping && !brain.isCrying && brain.mood == FaceId.CURIOUS) {
                brain.express(FaceId.NORMAL, text = null, wakeUp = false)
            }
        }
        notifyListeners()
    }

    private fun notifyListeners() {
        val isMain = runCatching { Looper.myLooper() == Looper.getMainLooper() }.getOrDefault(true)
        if (isMain) {
            listeners.forEach { it() }
        } else {
            mainHandler?.post { listeners.forEach { it() } } ?: listeners.forEach { it() }
        }
    }

    private fun notifySinks(event: RobotEvent) {
        val isMain = runCatching { Looper.myLooper() == Looper.getMainLooper() }.getOrDefault(true)
        if (isMain) {
            eventSinks.forEach { it(event) }
        } else {
            mainHandler?.post { eventSinks.forEach { it(event) } } ?: eventSinks.forEach { it(event) }
        }
    }

    private fun notifyRoamUrgeListeners() {
        val isMain = runCatching { Looper.myLooper() == Looper.getMainLooper() }.getOrDefault(true)
        if (isMain) {
            roamUrgeListeners.forEach { it() }
        } else {
            mainHandler?.post { roamUrgeListeners.forEach { it() } } ?: roamUrgeListeners.forEach { it() }
        }
    }
}
