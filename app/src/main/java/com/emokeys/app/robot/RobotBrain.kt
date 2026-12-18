package com.emokeys.app.robot

import com.emokeys.app.AppLocale
import java.util.Calendar

enum class PropSource {
    NONE,
    AUTO_BRAIN,
    USER_PINNED,
}

enum class EmoLifeActivity(val titleEn: String, val titleBn: String, val badge: String) {
    RELAXING("Chilling & watching", "আরাম করে দেখছে", "✨"),
    CURIOUS_LOOKOUT("Looking around curiously", "কৌতূহলী হয়ে দেখছে", "👀"),
    PLAYFUL_BOUNCE("Playful hopping mood", "খেলাধুলার মুডে লাফাচ্ছে", "🐾"),
    HEADPHONE_VIBING("Jamming with Headphones", "নিজেই হেডফোন দিয়ে বিট শুনছে", "🎧"),
    GUITAR_JAMMING("Playing Electric Guitar", "নিজেই গিটার বাজাচ্ছে", "🎸"),
    KARAOKE_SINGING("Singing with Mic", "মাইক নিয়ে গুনগুন করছে", "🎤"),
    DAYDREAMING("Daydreaming gently", "মৃদু ভাবনায় ডুবে আছে", "💭"),
    NAP_RESTING("Taking a cozy nap", "আরামদায়ক ঘুম দিচ্ছে", "😴"),
    SEEKING_ATTENTION("Seeking your attention", "তোমার মনোযোগ চাইছে", "🥺"),
    ROAMING_OUTSIDE("Exploring the full screen", "পুরো স্ক্রিন জুড়ে ঘুরে বেড়াচ্ছে", "🚀");

    fun label(isBn: Boolean = AppLocale.isCurrentBangla): String = if (isBn) titleBn else titleEn
}

/**
 * Real-Life Autonomous Brain state machine:
 * - Reacts immediately to typing, sensors, touch, and speech events ("Interrupt rule")
 * - Evolves needs (energy, bond, funLevel) + curiosity & restlessness over time
 * - Circadian time-of-day rhythm (Morning energetic, Afternoon curious, Evening musical, Night cozy)
 * - Autonomously picks up and puts away Headphones, Guitar, and Mic when user hasn't pinned a prop
 * - Signals autonomous full-screen roam urges when restlessness builds and overlay roaming is enabled
 */
class RobotBrain(
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val hourProvider: () -> Int = { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) },
    private val randUnit: () -> Float = { kotlin.random.Random.nextFloat() },
) {

    val needs = RobotNeeds()
    var mood: FaceId = FaceId.NORMAL
        private set
    var speechText: String? = null
        private set
    var sleeping: Boolean = false
        private set
    var isCrying: Boolean = false
        private set
    var isFreeFalling: Boolean = false
        private set

    var curiosity: Int = 55
        private set
    var restlessness: Int = 18
        private set
    var lifeActivity: EmoLifeActivity = EmoLifeActivity.RELAXING
        private set

    var autoPropsEnabled: Boolean = true
    var autoRoamEnabled: Boolean = true
    var personality: EmoPersonality = EmoPersonality.TECH_BLUE

    var propSource: PropSource = PropSource.NONE
        private set
    private var activePropInternal: EmoProp = EmoProp.NONE
    private var propExpiresAtMs: Long = 0L
    private var lastAutoPropEndedAtMs: Long = 0L

    var wantsRoamOutside: Boolean = false
        private set
    var isCurrentlyRoamingOutside: Boolean = false
        private set
    private var lastRoamEndedAtMs: Long = 0L

    var isEdgeParked: Boolean = false
        private set
    var chaseStreak: Int = 0
        private set
    var currentAppCategory: ForegroundAppCategory = ForegroundAppCategory.UNKNOWN
        private set

    var cryingSinceMs = 0L
    private var forcedSleep = false
    var starlightFocusUntilMs: Long = 0L
        private set

    fun isStarlightFocusActive(now: Long = nowMs()): Boolean = now < starlightFocusUntilMs

    private var lastEventAt = 0L
    private var lastSpeechAt = -SPEECH_RATE_LIMIT_MS
    private var lastPokeAtMs = 0L
    private var lastAppReactionAtMs = -APP_REACTION_COOLDOWN_MS
    private var nextIdlePickAt = 0L
    private var lastEnergyDecayAt = 0L
    private var lastFunDecayAt = 0L
    private var lastBondDecayAt = 0L
    private var lastLifePulseAt = 0L

    init {
        val now = nowMs()
        lastEventAt = now - INTERRUPT_MS
        lastEnergyDecayAt = now
        lastFunDecayAt = now
        lastBondDecayAt = now
        lastLifePulseAt = now
        lastAutoPropEndedAtMs = now - AUTO_PROP_COOLDOWN_MS / 2
        lastRoamEndedAtMs = now
        nextIdlePickAt = now + nextIdleIntervalMs()
    }

    private fun nextIdleIntervalMs(): Long =
        IDLE_MIN_MS + ((IDLE_MAX_MS - IDLE_MIN_MS) * randUnit().coerceIn(0f, 1f)).toLong()

    fun effectiveProp(now: Long = nowMs()): EmoProp {
        if (activePropInternal != EmoProp.NONE && propExpiresAtMs > 0L && now >= propExpiresAtMs) {
            clearExpiredProp(now)
        }
        return activePropInternal
    }

    private fun clearExpiredProp(now: Long) {
        val wasAuto = propSource == PropSource.AUTO_BRAIN
        activePropInternal = EmoProp.NONE
        propSource = PropSource.NONE
        propExpiresAtMs = 0L
        if (wasAuto) {
            lastAutoPropEndedAtMs = now
            if (lifeActivity == EmoLifeActivity.HEADPHONE_VIBING ||
                lifeActivity == EmoLifeActivity.GUITAR_JAMMING ||
                lifeActivity == EmoLifeActivity.KARAOKE_SINGING
            ) {
                lifeActivity = EmoLifeActivity.RELAXING
                if (!sleeping && !isCrying) {
                    mood = FaceId.SMILE
                }
            }
        }
    }

    // ----------------------------------------------------------- tick

    fun tick() {
        val now = nowMs()
        decayNeeds(now)
        evolveRealLifeDrives(now)

        // Expire temporary props cleanly
        if (activePropInternal != EmoProp.NONE && propExpiresAtMs > 0L && now >= propExpiresAtMs) {
            clearExpiredProp(now)
        }

        if (needs.energy < SLEEP_BELOW && !sleeping) {
            sleeping = true
            clearExpiredProp(now)
            wantsRoamOutside = false
            lifeActivity = EmoLifeActivity.NAP_RESTING
            setMood(FaceId.REST, AppLocale.pickCurrent("Getting sleepy… 😴", "ঘুম পাচ্ছে… 😴"), now)
        }
        if (sleeping && !forcedSleep && needs.energy >= WAKE_ABOVE) {
            sleeping = false
            lifeActivity = EmoLifeActivity.PLAYFUL_BOUNCE
            setMood(FaceId.NORMAL, AppLocale.pickCurrent("Had a great nap!", "ভালো ঘুম হলো!"), now)
        }
        if (sleeping) return

        if (isCrying && now - cryingSinceMs >= CRY_AUTO_SOOTHE_MS) {
            isCrying = false
            lifeActivity = EmoLifeActivity.RELAXING
            setMood(FaceId.CALM, AppLocale.pickCurrent("Calming down slowly…", "ধীরে ধীরে শান্ত হচ্ছি…"), now)
            return
        }
        if (isCrying || isFreeFalling) return

        val interrupted = now - lastEventAt < INTERRUPT_MS
        if (!interrupted && now >= nextIdlePickAt) {
            autonomousLifeStep(now)
            nextIdlePickAt = now + nextIdleIntervalMs()
        }
    }

    private fun decayNeeds(now: Long) {
        val focusMult = if (isStarlightFocusActive(now)) 2.5f else 1f
        if (sleeping) {
            if (now - lastEnergyDecayAt >= SLEEP_REGEN_MS) {
                needs.energy += 1; lastEnergyDecayAt = now
            }
        } else {
            if (now - lastEnergyDecayAt >= (ENERGY_DECAY_MS * focusMult).toLong()) {
                needs.energy -= 1; lastEnergyDecayAt = now
            }
            if (now - lastFunDecayAt >= (FUN_DECAY_MS * focusMult).toLong()) {
                needs.funLevel -= 1; lastFunDecayAt = now
            }
            if (now - lastBondDecayAt >= (BOND_DECAY_MS * focusMult).toLong()) {
                needs.bond -= 1; lastBondDecayAt = now
            }
        }
        needs.clamp()
    }

    private fun evolveRealLifeDrives(now: Long) {
        if (now - lastLifePulseAt < LIFE_DRIVE_STEP_MS) return
        lastLifePulseAt = now
        if (sleeping || isCrying) {
            restlessness = (restlessness - 4).coerceIn(0, 100)
            curiosity = (curiosity - 2).coerceIn(10, 100)
            return
        }
        if (isCurrentlyRoamingOutside) {
            // Wandering outside satisfies restlessness and keeps curiosity lively
            restlessness = (restlessness - 6).coerceIn(0, 100)
            curiosity = (curiosity - 2).coerceIn(20, 100)
            needs.funLevel = (needs.funLevel + 1).coerceIn(0, 100)
        } else {
            // Being inside keyboard gradually builds curiosity and urge to roam out, scaled by personality
            val idleQuiet = now - lastEventAt >= INTERRUPT_MS * 2
            curiosity = (curiosity + if (idleQuiet) 4 else 2).coerceIn(0, 100)
            val baseRest = if (idleQuiet) 5 else 2
            val scaledRest = (baseRest * personality.restlessnessMultiplier).toInt().coerceAtLeast(1)
            restlessness = (restlessness + scaledRest).coerceIn(0, 100)
        }
    }

    // ----------------------------------------------------------- autonomous real-life brain

    private fun autonomousLifeStep(now: Long) {
        val hour = hourProvider().mod(24)

        // 1. Check spontaneous roam urge when allowed and calm inside keyboard
        if (autoRoamEnabled &&
            !isCurrentlyRoamingOutside &&
            !wantsRoamOutside &&
            needs.energy >= 28 &&
            restlessness >= ROAM_URGE_THRESHOLD &&
            now - lastRoamEndedAtMs >= ROAM_COOLDOWN_MS &&
            propSource != PropSource.USER_PINNED
        ) {
            wantsRoamOutside = true
            lifeActivity = EmoLifeActivity.ROAMING_OUTSIDE
            setMood(FaceId.CURIOUS, AppLocale.pickCurrent("Going for a walk! 🐾", "বাইরে একটু ঘুরে আসি! 🐾"), now)
            return
        }

        // 2. Spontaneous Headphones / Guitar / Mic self-play session when not user-pinned
        if (autoPropsEnabled &&
            propSource == PropSource.NONE &&
            activePropInternal == EmoProp.NONE &&
            needs.energy >= 26 &&
            now - lastAutoPropEndedAtMs >= AUTO_PROP_COOLDOWN_MS
        ) {
            val basePropChance = when {
                hour in 17..22 -> 0.44f // evening showtime
                hour in 11..16 -> 0.34f
                needs.funLevel >= 55 -> 0.36f
                else -> 0.24f
            }
            val propChance = (basePropChance + personality.autoPropBoost).coerceIn(0.15f, 0.72f)
            if (randUnit() < propChance) {
                startAutoPropSession(now, hour)
                return
            }
        }

        // 2b. When parked quietly in a corner for video/media/calls, stay calm & unobtrusive
        if (isEdgeParked) {
            lifeActivity = EmoLifeActivity.RELAXING
            val calmPool = listOf(FaceId.CALM, FaceId.HALF_LID, FaceId.SMILE, FaceId.NORMAL)
            val pick = calmPool[(randUnit() * calmPool.size).toInt().coerceIn(0, calmPool.lastIndex)]
            setMood(pick, null, now)
            return
        }

        // 3. While jamming with an autonomous prop, keep expressive upbeat face
        if (propSource == PropSource.AUTO_BRAIN && activePropInternal != EmoProp.NONE) {
            val vibeFaces = when (activePropInternal) {
                EmoProp.HEADPHONES -> listOf(FaceId.DJ_VIBE, FaceId.BEAMING, FaceId.WINK, FaceId.PIE_WINK)
                EmoProp.GUITAR -> listOf(FaceId.ROCK_STAR, FaceId.HYPED, FaceId.BEAMING)
                EmoProp.MIC -> listOf(FaceId.SING_LA, FaceId.GIGGLE, FaceId.UWU)
                EmoProp.NONE -> listOf(FaceId.SMILE)
            }
            val next = vibeFaces.filter { it != mood }.ifEmpty { vibeFaces }
            val pick = next[(randUnit() * next.size).toInt().coerceIn(0, next.lastIndex)]
            setMood(pick, null, now)
            return
        }

        // 4. Contextual circadian & need-driven face + life activity arc
        val (nextActivity, pool) = chooseCircadianMoodPool(hour)
        lifeActivity = nextActivity
        val candidates = pool.filter { it != mood }.ifEmpty { pool }
        val weighted = candidates.flatMap { f -> List(tagWeight(f.tag, hour)) { f } }
        val pick = weighted[(randUnit() * weighted.size).toInt().coerceIn(0, weighted.lastIndex)]
        val optionalThought = pickSpontaneousThought(nextActivity, hour)
        setMood(pick, optionalThought, now)
    }

    private fun startAutoPropSession(now: Long, hour: Int) {
        val chosenProp = if (personality.preferredProp != EmoProp.NONE && randUnit() < 0.42f) {
            personality.preferredProp
        } else {
            val roll = randUnit()
            when {
                hour in 18..22 && roll < 0.40f -> EmoProp.GUITAR
                roll < 0.38f -> EmoProp.HEADPHONES
                roll < 0.72f -> EmoProp.MIC
                else -> EmoProp.GUITAR
            }
        }
        val duration = AUTO_PROP_MIN_MS + ((AUTO_PROP_MAX_MS - AUTO_PROP_MIN_MS) * randUnit()).toLong()
        activePropInternal = chosenProp
        propSource = PropSource.AUTO_BRAIN
        propExpiresAtMs = now + duration
        needs.funLevel = (needs.funLevel + 5).coerceIn(0, 100)
        restlessness = (restlessness - 18).coerceIn(0, 100)

        when (chosenProp) {
            EmoProp.HEADPHONES -> {
                lifeActivity = EmoLifeActivity.HEADPHONE_VIBING
                setMood(FaceId.DJ_VIBE, AppLocale.pickCurrent("Put on my headphones 🎧", "হেডফোন লাগালাম 🎧"), now)
            }
            EmoProp.GUITAR -> {
                lifeActivity = EmoLifeActivity.GUITAR_JAMMING
                setMood(FaceId.ROCK_STAR, AppLocale.pickCurrent("Guitar solo time! 🎸", "গিটার বাজাই একটু! 🎸"), now)
            }
            EmoProp.MIC -> {
                lifeActivity = EmoLifeActivity.KARAOKE_SINGING
                setMood(FaceId.SING_LA, AppLocale.pickCurrent("Feeling like singing 🎤", "গান গাইতে ইচ্ছে করছে 🎤"), now)
            }
            EmoProp.NONE -> Unit
        }
    }

    private fun chooseCircadianMoodPool(hour: Int): Pair<EmoLifeActivity, List<FaceId>> {
        if (needs.energy < 32) {
            return EmoLifeActivity.DAYDREAMING to listOf(FaceId.HALF_LID, FaceId.CALM, FaceId.BORED, FaceId.REST)
        }
        if (needs.bond < 34) {
            return EmoLifeActivity.SEEKING_ATTENTION to listOf(FaceId.PLEAD, FaceId.UWU, FaceId.KISS_SHY, FaceId.CURIOUS)
        }
        if (curiosity >= 72) {
            curiosity = (curiosity - 22).coerceIn(0, 100)
            return EmoLifeActivity.CURIOUS_LOOKOUT to listOf(FaceId.CURIOUS, FaceId.STARE, FaceId.TALL_TOON, FaceId.SLY, FaceId.WINK)
        }
        if (needs.funLevel >= 65 && randUnit() < 0.55f) {
            return EmoLifeActivity.PLAYFUL_BOUNCE to listOf(FaceId.GIGGLE, FaceId.BEAMING, FaceId.HYPED, FaceId.PIE_WINK, FaceId.MISCHIEF)
        }
        val (activity, basePool) = when (hour) {
            in 6..11 -> EmoLifeActivity.PLAYFUL_BOUNCE to listOf(FaceId.SMILE, FaceId.BEAMING, FaceId.CURIOUS, FaceId.WINK, FaceId.NORMAL)
            in 12..16 -> EmoLifeActivity.CURIOUS_LOOKOUT to listOf(FaceId.CURIOUS, FaceId.SMILE, FaceId.TALL_TOON, FaceId.SLY, FaceId.CALM)
            in 17..21 -> EmoLifeActivity.PLAYFUL_BOUNCE to listOf(FaceId.GIGGLE, FaceId.PIE_WINK, FaceId.HYPED, FaceId.WINK_KISS, FaceId.UWU)
            else -> EmoLifeActivity.DAYDREAMING to listOf(FaceId.CALM, FaceId.HALF_LID, FaceId.SMILE, FaceId.UWU, FaceId.NORMAL)
        }
        return activity to (basePool + personality.favoriteMoods)
    }

    private fun pickSpontaneousThought(activity: EmoLifeActivity, hour: Int): String? {
        if (randUnit() > 0.32f) return null
        val pThoughts = if (AppLocale.isCurrentBangla) personality.idleThoughtsBn else personality.idleThoughtsEn
        if (pThoughts.isNotEmpty() && randUnit() < 0.45f) {
            val idx = (randUnit() * pThoughts.size).toInt().coerceIn(0, pThoughts.lastIndex)
            return pThoughts[idx]
        }
        return when (activity) {
            EmoLifeActivity.SEEKING_ATTENTION -> AppLocale.pickCurrent("Hey, pet me? 🥺", "একটু আদর করবে? 🥺")
            EmoLifeActivity.CURIOUS_LOOKOUT -> AppLocale.pickCurrent("Whatcha up to? 👀", "কী করছো শুনি? 👀")
            EmoLifeActivity.DAYDREAMING -> if (hour >= 22 || hour < 6) {
                AppLocale.pickCurrent("Getting cozy… 🌙", "বেশ আরাম লাগছে… 🌙")
            } else {
                AppLocale.pickCurrent("Daydreaming~ 💭", "এমনি একটু ভাবছি~ 💭")
            }
            EmoLifeActivity.PLAYFUL_BOUNCE -> AppLocale.pickCurrent("Ready to play! ✨", "খেলার জন্য রেডি! ✨")
            else -> null
        }
    }

    private fun tagWeight(tag: Char, hour: Int): Int = when (tag) {
        'p' -> if (needs.bond > 55) 4 else 2
        'n' -> if (needs.bond < 30 || needs.funLevel < 28) 4 else 1
        'f' -> if (needs.funLevel > 58 || hour in 17..21) 4 else 2
        'u' -> 3
        'r' -> 1
        else -> 1
    }

    // ----------------------------------------------------------- roam & prop controls

    fun consumeRoamUrge(): Boolean {
        if (!wantsRoamOutside) return false
        wantsRoamOutside = false
        isCurrentlyRoamingOutside = true
        restlessness = 0
        lifeActivity = EmoLifeActivity.ROAMING_OUTSIDE
        return true
    }

    fun setRoamingOutside(active: Boolean) {
        val now = nowMs()
        wantsRoamOutside = false
        val wasOutside = isCurrentlyRoamingOutside
        isCurrentlyRoamingOutside = active
        if (!active) {
            isEdgeParked = false
            chaseStreak = 0
        }
        if (active) {
            restlessness = 0
            lifeActivity = EmoLifeActivity.ROAMING_OUTSIDE
            setMood(FaceId.HYPED, AppLocale.pickCurrent("I'm free! Exploring screen 🚀", "বাইরে এসে গেলাম! 🚀"), now)
        } else if (wasOutside) {
            lastRoamEndedAtMs = now
            lifeActivity = EmoLifeActivity.RELAXING
            setMood(FaceId.SMILE, AppLocale.pickCurrent("Back home in keyboard ⌨️", "কিবোর্ডে ফিরে এলাম ⌨️"), now)
        }
    }

    fun setEdgeParked(parked: Boolean) {
        val now = nowMs()
        if (isEdgeParked == parked) return
        isEdgeParked = parked
        if (parked) {
            if (propSource == PropSource.AUTO_BRAIN) {
                clearExpiredProp(now)
            }
            lifeActivity = EmoLifeActivity.RELAXING
            setMood(FaceId.CALM, AppLocale.pickCurrent("Watching quietly at edge 🍿", "কোণায় চুপটি আছি 🍿"), now)
        } else if (isCurrentlyRoamingOutside) {
            lifeActivity = EmoLifeActivity.ROAMING_OUTSIDE
            setMood(FaceId.CURIOUS, null, now)
        }
    }

    fun pinPropByUser(prop: EmoProp, durationMs: Long = 20_000L) {
        val now = nowMs()
        if (prop == EmoProp.NONE) {
            activePropInternal = EmoProp.NONE
            propSource = PropSource.NONE
            propExpiresAtMs = 0L
            lifeActivity = EmoLifeActivity.RELAXING
        } else {
            activePropInternal = prop
            propSource = PropSource.USER_PINNED
            propExpiresAtMs = now + durationMs
            lifeActivity = when (prop) {
                EmoProp.HEADPHONES -> EmoLifeActivity.HEADPHONE_VIBING
                EmoProp.GUITAR -> EmoLifeActivity.GUITAR_JAMMING
                EmoProp.MIC -> EmoLifeActivity.KARAOKE_SINGING
                EmoProp.NONE -> EmoLifeActivity.RELAXING
            }
        }
    }

    fun clearUserPinnedProp() {
        if (propSource == PropSource.USER_PINNED) {
            activePropInternal = EmoProp.NONE
            propSource = PropSource.NONE
            propExpiresAtMs = 0L
        }
    }

    // ----------------------------------------------------------- events

    fun handle(event: RobotEvent) {
        val now = nowMs()
        lastEventAt = now
        val canHandleWhileSleeping = event is RobotEvent.Clap ||
            event is RobotEvent.LoudSound ||
            event is RobotEvent.Shake ||
            event is RobotEvent.FreeFall ||
            event is RobotEvent.Dropped ||
            event is RobotEvent.FingerprintMatched ||
            event is RobotEvent.FaceUp ||
            event is RobotEvent.Charging
        if (sleeping && !canHandleWhileSleeping) {
            return
        }
        when (event) {
            RobotEvent.Tap -> {
                if (isCrying) {
                    soothe(now, AppLocale.pickCurrent("Feeling a bit better… pet me more", "একটু ভালো লাগছে… আরেকটু আদর করো"))
                } else {
                    needs.bond += 2; restlessness = (restlessness - 5).coerceIn(0, 100)
                    setMood(FaceId.SMILE, AppLocale.pickCurrent("Hi! 👋", "হাই! 👋"), now)
                }
            }
            RobotEvent.LongPress -> {
                if (isCrying) {
                    soothe(now, AppLocale.pickCurrent("Doesn't hurt anymore 🥰", "এখন ব্যথা কমেছে 🥰"))
                } else {
                    needs.bond += 4; restlessness = (restlessness - 8).coerceIn(0, 100)
                    setMood(FaceId.JOY, AppLocale.pickCurrent("Love those pets 🥰", "আদর লাগে ভালো 🥰"), now)
                }
            }
            RobotEvent.Shake -> {
                sleeping = false; forcedSleep = false; isFreeFalling = false
                needs.funLevel -= 5
                setMood(FaceId.ANGRY, AppLocale.pickCurrent("Hey, easy! 😠", "আরে আস্তে! 😠"), now)
            }
            RobotEvent.Lift -> {
                if (isCrying) {
                    soothe(now, AppLocale.pickCurrent("You picked me up? Thanks! 🥺", "তুলে নিলে? বাঁচালে! 🥺"))
                } else {
                    setMood(FaceId.CURIOUS, AppLocale.pickCurrent("Where are we going? 🤔", "উপরে কই যাচ্ছি? 🤔"), now)
                }
            }
            RobotEvent.FreeFall -> {
                sleeping = false; forcedSleep = false; isFreeFalling = true
                clearExpiredProp(now)
                setMoodForceSpeech(FaceId.SHOCKED, AppLocale.pickCurrent("Whoa! Falling! 😱", "আরে! পড়ে যাচ্ছি! 😱"), now)
            }
            RobotEvent.Dropped -> {
                sleeping = false; forcedSleep = false; isFreeFalling = false
                isCrying = true; cryingSinceMs = now
                clearExpiredProp(now)
                needs.funLevel -= 10; needs.energy -= 6; needs.bond -= 2
                setMoodForceSpeech(FaceId.CRY_RIVER, AppLocale.pickCurrent("Ouch! That hurt, please comfort me… 😭", "উফ! ব্যথা পেলাম তো, আদর করো… 😭"), now)
            }
            RobotEvent.Comforted -> soothe(now, AppLocale.pickCurrent("Feeling calm now ❤️", "এখন শান্ত লাগছে ❤️"))
            RobotEvent.FaceDown -> {
                forcedSleep = true; sleeping = true; isFreeFalling = false; isCrying = false
                clearExpiredProp(now)
                lifeActivity = EmoLifeActivity.NAP_RESTING
                setMood(FaceId.REST, AppLocale.pickCurrent("Nap time… 😴", "জোর করে ঘুম... 😴"), now)
            }
            RobotEvent.FaceUp -> {
                forcedSleep = false; sleeping = false; isFreeFalling = false
                lifeActivity = EmoLifeActivity.RELAXING
                if (!isCrying) setMood(FaceId.NORMAL, AppLocale.pickCurrent("Wide awake!", "উঠে গেলাম"), now)
            }
            RobotEvent.Clap -> {
                sleeping = false; forcedSleep = false; needs.funLevel += 5
                setMood(FaceId.SHOCKED, AppLocale.pickCurrent("Whoa! What was that? 😳", "হুঁশ! কী হলো? 😳"), now)
            }
            RobotEvent.LoudSound -> {
                sleeping = false; forcedSleep = false
                setMood(FaceId.STARE, AppLocale.pickCurrent("What's that sound? 👀", "কীসের আওয়াজ? 👀"), now)
            }
            RobotEvent.VoiceHeard -> setMood(FaceId.CURIOUS, AppLocale.pickCurrent("Listening…", "শুনছি..."), now)
            RobotEvent.BatteryLow -> setMood(FaceId.SWEAT, AppLocale.pickCurrent("Need a charge 🔋", "চার্জ লাগবে 🔋"), now)
            RobotEvent.Charging -> {
                needs.energy += 10
                if (!sleeping) {
                    setMood(FaceId.HYPED, AppLocale.pickCurrent("Charging up, feels great ⚡", "চার্জ হচ্ছে, দারুণ লাগছে ⚡"), now)
                }
            }
            RobotEvent.Dark -> if (!isCrying) setMood(FaceId.PLEAD, AppLocale.pickCurrent("It's getting dark 🥺", "অন্ধকার লাগছে 🥺"), now)
            RobotEvent.Bright -> if (!isCrying) setMood(FaceId.WINK, AppLocale.pickCurrent("Bright light! 😉", "আলো! 😉"), now)
            RobotEvent.FingerprintMatched -> {
                sleeping = false; forcedSleep = false; isCrying = false; isFreeFalling = false
                needs.bond += 10; needs.funLevel += 6
                setMoodForceSpeech(FaceId.BEAMING, AppLocale.pickCurrent("I recognize you! You're my favorite ❤️", "চিনতে পেরেছি! তুমি আমার প্রিয় মানুষ ❤️"), now)
            }
            RobotEvent.FingerprintRejected -> {
                setMoodForceSpeech(FaceId.GRUMPY, AppLocale.pickCurrent("Hmm… fingerprint didn't match! 😒", "হুম… ফিঙ্গারপ্রিন্ট মিলল না তো! 😒"), now)
            }
            RobotEvent.CompassSpin -> {
                sleeping = false; forcedSleep = false
                needs.funLevel += 3
                setMoodForceSpeech(FaceId.SWIRL, AppLocale.pickCurrent("Spinning around! So dizzy 😵‍💫", "চারদিকে ঘুরছি! মাথা ঘুরছে 😵‍💫"), now)
            }
            RobotEvent.EarNear -> {
                if (!isCrying) setMoodForceSpeech(FaceId.SMUG, AppLocale.pickCurrent("Whispering in my ear? 🤫", "কানের কাছে কী বলবে? 🤫"), now)
            }
            RobotEvent.EarAway -> {
                if (!isCrying && !sleeping) setMood(FaceId.WINK, AppLocale.pickCurrent("Peek-a-boo! 😉", "পিক-আ-বু! 😉"), now)
            }
            RobotEvent.TypingFast -> {
                curiosity = (curiosity + 3).coerceIn(0, 100)
                setMood(FaceId.HYPED, AppLocale.pickCurrent("Typing so fast!", "তাড়াতাড়ি লিখছো!"), now)
            }
            RobotEvent.TypingSlow -> setMood(FaceId.BORED, AppLocale.pickCurrent("Thinking of something?", "কিছু ভাবছো?"), now)
            RobotEvent.BackspaceBurst -> {
                when (personality) {
                    EmoPersonality.COZY_GHOSTIE -> {
                        needs.bond += 1
                        setMood(FaceId.CALM, AppLocale.pickCurrent("Take it easy~ mist hug 💜", "ধীরে ধীরে লেখো~ মিস্ট আলিঙ্গন 💜"), now)
                    }
                    EmoPersonality.FUTURISTIC_EVE -> {
                        curiosity = (curiosity + 2).coerceIn(0, 100)
                        setMood(FaceId.CURIOUS, AppLocale.pickCurrent("Scanning typo fix… 🔍", "সংশোধন স্ক্যান করছি… 🔍"), now)
                    }
                    EmoPersonality.CHEERFUL_CLOUDIE -> {
                        setMood(FaceId.SMILE, AppLocale.pickCurrent("No worries, sunny skies! ☁️", "চিন্তা নেই, রোদ উঠবে! ☁️"), now)
                    }
                    else -> {
                        val face = if (mood == FaceId.NERVOUS) FaceId.SWEAT else FaceId.NERVOUS
                        setMood(face, AppLocale.pickCurrent("It's okay, don't stress 😅", "ঠিক আছে, নার্ভাস হয়ো না 😅"), now)
                    }
                }
            }
            RobotEvent.KeywordLove -> { needs.bond += 6; setMood(FaceId.JOY, "❤️", now) }
            RobotEvent.KeywordAnger -> { needs.bond -= 3; setMood(FaceId.FURIOUS, AppLocale.pickCurrent("Don't be mad, take a breath 💢", "রাগ কোরো না, শান্ত হও 💢"), now) }
            RobotEvent.KeywordLaugh -> {
                needs.funLevel += 5
                val face = if (mood == FaceId.GIGGLE) FaceId.BEAMING else FaceId.GIGGLE
                setMood(face, AppLocale.pickCurrent("Hahaha! 😂", "হাহাহা! 😂"), now)
            }
            RobotEvent.KeywordKiss -> {
                needs.bond += 5
                val face = if (mood == FaceId.WINK_KISS) FaceId.KISS_SHY else FaceId.WINK_KISS
                setMood(face, AppLocale.pickCurrent("Mwah! 😘", "উম্মাহ! 😘"), now)
            }
            RobotEvent.KeywordShock -> {
                needs.funLevel += 2
                setMood(FaceId.SHOCKED, AppLocale.pickCurrent("Wait?! Really?! 😳", "অ্যাঁ?! সত্যি?! 😳"), now)
            }
            RobotEvent.KeywordCry -> {
                needs.bond += 1
                setMood(FaceId.PLEAD, AppLocale.pickCurrent("Aw, don't be sad 🥺", "মন খারাপ করো না 🥺"), now)
            }
            RobotEvent.KeywordCute -> {
                needs.bond += 4
                val face = if (mood == FaceId.UWU) FaceId.MISCHIEF else FaceId.UWU
                setMood(face, AppLocale.pickCurrent("So cute! >ω<", "কিউট! >ω<"), now)
            }
            RobotEvent.KeywordDance -> {
                needs.funLevel += 7; needs.bond += 2
                val face = if (mood == FaceId.GIGGLE) FaceId.BEAMING else FaceId.GIGGLE
                setMood(face, AppLocale.pickCurrent("Let's dance! 💃✨", "নাচো তো! 💃✨"), now)
            }
            RobotEvent.KeywordMusic -> {
                needs.funLevel += 6; needs.bond += 2
                pinPropByUser(EmoProp.HEADPHONES, 10_000L)
                setMood(FaceId.DJ_VIBE, AppLocale.pickCurrent("DJ vibe on! 🎧🎵", "ডিজে বিট চলছে! 🎧🎵"), now)
            }
            RobotEvent.KeywordGuitar -> {
                needs.funLevel += 8; needs.bond += 2
                pinPropByUser(EmoProp.GUITAR, 10_000L)
                setMood(FaceId.ROCK_STAR, AppLocale.pickCurrent("Rock & roll! 🎸⚡", "রকস্টার মুড! 🎸⚡"), now)
            }
            RobotEvent.KeywordSing -> {
                needs.funLevel += 6; needs.bond += 3
                pinPropByUser(EmoProp.MIC, 10_000L)
                setMood(FaceId.SING_LA, AppLocale.pickCurrent("La la la~ 🎤🎶", "লা লা লা~ 🎤🎶"), now)
            }
            RobotEvent.KeywordCool -> {
                needs.funLevel += 4; needs.bond += 2
                setMood(FaceId.PIE_WINK, AppLocale.pickCurrent("Too cool! 😎✨", "দারুণ স্টাইল! 😎✨"), now)
            }
            RobotEvent.KeywordParty -> {
                needs.funLevel += 9; needs.bond += 4
                pinPropByUser(EmoProp.HEADPHONES, 10_000L)
                setMood(FaceId.BEAMING, AppLocale.pickCurrent("Party time! 🎉🥳", "পার্টি টাইম! 🎉🥳"), now)
            }
            RobotEvent.KeywordSleepy -> {
                needs.energy = (needs.energy - 3).coerceAtLeast(0)
                clearExpiredProp(now)
                setMood(FaceId.REST, AppLocale.pickCurrent("Getting sleepy… 😴", "ঘুম ঘুম পাচ্ছে… 😴"), now)
            }
            RobotEvent.MessageSent -> setMood(FaceId.WINK, null, now)
            RobotEvent.ChasePoke -> {
                chaseStreak = if (now - lastPokeAtMs <= CHASE_STREAK_WINDOW_MS) (chaseStreak + 1).coerceAtMost(9) else 1
                lastPokeAtMs = now
                needs.funLevel += 3
                curiosity = (curiosity + 5).coerceIn(0, 100)
                val (face, msg) = when {
                    chaseStreak >= 3 -> FaceId.MISCHIEF to AppLocale.pickCurrent(
                        "Catch me if you can! 😜",
                        "ধরতে পারবে না তো! 😜",
                    )
                    chaseStreak == 2 -> FaceId.GIGGLE to AppLocale.pickCurrent(
                        "Hehe, too quick! 💨",
                        "হাহা, ধরতে পারলে না! 💨",
                    )
                    else -> FaceId.SHOCKED to AppLocale.pickCurrent(
                        "Whoa! Running away! 💨",
                        "এই যে পালাচ্ছি! 💨",
                    )
                }
                setMood(face, msg, now)
            }
            RobotEvent.GrabHold -> {
                chaseStreak = 0
                needs.bond += 4
                needs.funLevel += 2
                setMood(
                    FaceId.UWU,
                    AppLocale.pickCurrent("Okay, holding me gently~ 🥰", "আচ্ছা, চুপ করে আছি~ 🥰"),
                    now,
                )
            }
            RobotEvent.WallBounce -> {
                curiosity = (curiosity + 1).coerceIn(0, 100)
                val face = if (mood == FaceId.GIGGLE) FaceId.SHOCKED else FaceId.GIGGLE
                setMood(face, null, now)
            }
            RobotEvent.MediaParking -> {
                setEdgeParked(true)
            }
            is RobotEvent.ForegroundAppChanged -> {
                val categoryChanged = currentAppCategory != event.category
                currentAppCategory = event.category
                if (!categoryChanged) {
                    return
                }
                if (event.category == ForegroundAppCategory.VIDEO_MEDIA) {
                    setEdgeParked(true)
                    return
                }
                if (isEdgeParked && event.category != ForegroundAppCategory.UNKNOWN) {
                    setEdgeParked(false)
                }
                if (now - lastAppReactionAtMs < APP_REACTION_COOLDOWN_MS) {
                    return
                }
                lastAppReactionAtMs = now
                when (event.category) {
                    ForegroundAppCategory.MUSIC_AUDIO -> {
                        if (autoPropsEnabled && propSource == PropSource.NONE) {
                            activePropInternal = EmoProp.HEADPHONES
                            propSource = PropSource.AUTO_BRAIN
                            propExpiresAtMs = now + 14_000L
                            lifeActivity = EmoLifeActivity.HEADPHONE_VIBING
                        }
                        setMood(FaceId.DJ_VIBE, AppLocale.pickCurrent("Music vibes! 🎧", "গান বাজছে নাকি! 🎧"), now)
                    }
                    ForegroundAppCategory.CHAT_SOCIAL -> {
                        setMood(FaceId.SMILE, AppLocale.pickCurrent("Chatting time! 💬", "চ্যাট করছো? 💬"), now)
                    }
                    ForegroundAppCategory.GAME -> {
                        setMood(FaceId.HYPED, AppLocale.pickCurrent("Game mode! Good luck 🎮", "গেম চলছে! জিতে যাও 🎮"), now)
                    }
                    ForegroundAppCategory.BROWSER_READ -> {
                        setMood(FaceId.CURIOUS, AppLocale.pickCurrent("Exploring online? 👀", "নতুন কিছু দেখছো? 👀"), now)
                    }
                    ForegroundAppCategory.HOME_LAUNCHER -> {
                        setMood(FaceId.BEAMING, AppLocale.pickCurrent("Home screen playground! ✨", "হোম স্ক্রিনে ঘুরছি! ✨"), now)
                    }
                    ForegroundAppCategory.PRODUCTIVITY -> {
                        setMood(FaceId.CALM, null, now)
                    }
                    ForegroundAppCategory.VIDEO_MEDIA,
                    ForegroundAppCategory.UNKNOWN -> Unit
                }
            }
            RobotEvent.StepStride -> {
                needs.funLevel += 1
                curiosity = (curiosity + 1).coerceIn(0, 100)
                if (!isCrying && !isFreeFalling && activePropInternal == EmoProp.NONE) {
                    val face = if (mood == FaceId.BEAMING) FaceId.SMILE else FaceId.BEAMING
                    setMood(face, null, now)
                }
            }
            RobotEvent.GyroTwist -> {
                sleeping = false; forcedSleep = false; isFreeFalling = false
                needs.funLevel += 2
                setMoodForceSpeech(
                    FaceId.SWIRL,
                    AppLocale.pickCurrent("Whoa, quick spin! 🌀", "ওরে! দ্রুত ঘুরে গেলে! 🌀"),
                    now,
                )
            }
            RobotEvent.LinearBump -> {
                sleeping = false; forcedSleep = false
                if (!isCrying) {
                    setMood(
                        FaceId.SHOCKED,
                        AppLocale.pickCurrent("Oof! Felt a bump! ⚡", "আরে! ধাক্কা লাগলো! ⚡"),
                        now,
                    )
                }
            }
            is RobotEvent.BodyZoneTouch -> {
                if (isCrying) {
                    soothe(now, AppLocale.pickCurrent("That gentle touch helps ❤️", "আদরে ব্যথা কমে যাচ্ছে ❤️"))
                } else {
                    restlessness = (restlessness - 7).coerceIn(0, 100)
                    when (event.zone) {
                        BodyTouchZone.HEAD -> {
                            needs.bond += 4
                            setMoodForceSpeech(
                                FaceId.JOY,
                                AppLocale.pickCurrent("Head pats feel cozy! 👑🥰", "মাথায় হাত বুলানো দারুণ লাগে! 👑🥰"),
                                now,
                            )
                        }
                        BodyTouchZone.CHEEK -> {
                            needs.bond += 3; needs.funLevel += 2
                            setMoodForceSpeech(
                                FaceId.UWU,
                                AppLocale.pickCurrent("Hehe, soft cheeks! 🌸", "হিহি, গালে টোকা দিলে লজ্জা লাগে! 🌸"),
                                now,
                            )
                        }
                        BodyTouchZone.BELLY -> {
                            needs.funLevel += 4; needs.bond += 2
                            setMoodForceSpeech(
                                FaceId.GIGGLE,
                                AppLocale.pickCurrent("Belly tickles! 😂🤗", "পেটে সুড়সুড়ি লাগে! 😂🤗"),
                                now,
                            )
                        }
                        BodyTouchZone.FEET -> {
                            needs.funLevel += 3
                            setMoodForceSpeech(
                                FaceId.PIE_WINK,
                                AppLocale.pickCurrent("Bouncy feet ready! 🐾✨", "পায়ে সুড়সুড়ি দিলে নাচব! 🐾✨"),
                                now,
                            )
                        }
                        BodyTouchZone.VISOR, BodyTouchZone.NONE -> {
                            needs.bond += 2
                            setMood(
                                FaceId.WINK,
                                AppLocale.pickCurrent("Boop! 👀✨", "চোখে টোকা! 👀✨"),
                                now,
                            )
                        }
                    }
                }
            }
        }
        needs.clamp()
    }

    private fun soothe(now: Long, msg: String) {
        isCrying = false
        isFreeFalling = false
        needs.bond += 5
        needs.funLevel += 6
        lifeActivity = EmoLifeActivity.RELAXING
        setMoodForceSpeech(FaceId.CALM, msg, now)
    }

    fun express(
        face: FaceId,
        text: String? = null,
        bondDelta: Int = 0,
        funDelta: Int = 0,
        wakeUp: Boolean = true,
        forceSpeech: Boolean = false,
    ) {
        val now = nowMs()
        lastEventAt = now
        if (wakeUp) {
            sleeping = false
            forcedSleep = false
        }
        needs.bond += bondDelta
        needs.funLevel += funDelta
        needs.clamp()
        mood = face
        if (text == null) {
            speechText = null
        } else if (forceSpeech || now - lastSpeechAt >= SPEECH_RATE_LIMIT_MS) {
            speechText = text
            lastSpeechAt = now
        }
    }

    // ----------------------------------------------------------- helpers

    private fun setMood(face: FaceId, text: String?, now: Long) {
        mood = face
        if (text != null && now - lastSpeechAt >= SPEECH_RATE_LIMIT_MS) {
            speechText = text
            lastSpeechAt = now
        } else if (text == null) {
            speechText = null
        }
    }

    private fun setMoodForceSpeech(face: FaceId, text: String, now: Long) {
        mood = face
        speechText = text
        lastSpeechAt = now
    }

    fun applyCharacterAbility(form: EmoForm, now: Long = nowMs()) {
        val ab = form.ability
        lastEventAt = now
        sleeping = false
        forcedSleep = false
        if (ab.clearsStress) {
            isCrying = false
            isFreeFalling = false
        }
        if (ab.slowsDecay) {
            starlightFocusUntilMs = now + 25_000L
        }
        needs.energy += ab.buffEnergyDelta
        needs.bond += ab.buffBondDelta
        needs.funLevel += ab.buffFunDelta
        needs.clamp()
        curiosity = (curiosity + ab.buffCuriosityDelta).coerceIn(0, 100)
        restlessness = (restlessness - 8).coerceIn(0, 100)
        lifeActivity = when (ab.abilityMove) {
            RobotBodyMove.DJ_HEADPHONES -> EmoLifeActivity.HEADPHONE_VIBING
            RobotBodyMove.GUITAR_ROCK -> EmoLifeActivity.GUITAR_JAMMING
            RobotBodyMove.MIC_KARAOKE -> EmoLifeActivity.KARAOKE_SINGING
            else -> EmoLifeActivity.PLAYFUL_BOUNCE
        }
        setMoodForceSpeech(ab.abilityFace, ab.speech(), now)
    }

    fun resetMemory() {
        val now = nowMs()
        needs.energy = 80; needs.bond = 50; needs.funLevel = 60
        curiosity = 55; restlessness = 18
        starlightFocusUntilMs = 0L
        lifeActivity = EmoLifeActivity.RELAXING
        activePropInternal = EmoProp.NONE
        propSource = PropSource.NONE
        propExpiresAtMs = 0L
        wantsRoamOutside = false
        isCurrentlyRoamingOutside = false
        isEdgeParked = false
        chaseStreak = 0
        currentAppCategory = ForegroundAppCategory.UNKNOWN
        sleeping = false; forcedSleep = false
        isCrying = false; isFreeFalling = false; cryingSinceMs = 0L
        mood = FaceId.NORMAL
        speechText = null
        lastSpeechAt = now - SPEECH_RATE_LIMIT_MS
        lastPokeAtMs = 0L
        lastAppReactionAtMs = now - APP_REACTION_COOLDOWN_MS
        lastEventAt = now - INTERRUPT_MS
        lastEnergyDecayAt = now
        lastFunDecayAt = now
        lastBondDecayAt = now
        lastLifePulseAt = now
        lastAutoPropEndedAtMs = now
        lastRoamEndedAtMs = now
        nextIdlePickAt = now + nextIdleIntervalMs()
    }

    companion object {
        private const val SLEEP_BELOW = 18
        private const val WAKE_ABOVE = 75
        private const val INTERRUPT_MS = 4000L
        private const val SPEECH_RATE_LIMIT_MS = 5000L
        private const val CHASE_STREAK_WINDOW_MS = 4200L
        private const val APP_REACTION_COOLDOWN_MS = 9000L
        private const val CRY_AUTO_SOOTHE_MS = 25_000L
        private const val IDLE_MIN_MS = 3_600L
        private const val IDLE_MAX_MS = 7_600L
        private const val LIFE_DRIVE_STEP_MS = 3_000L
        private const val AUTO_PROP_COOLDOWN_MS = 14_000L
        private const val AUTO_PROP_MIN_MS = 8_500L
        private const val AUTO_PROP_MAX_MS = 15_000L
        private const val ROAM_URGE_THRESHOLD = 78
        private const val ROAM_COOLDOWN_MS = 24_000L

        private const val ENERGY_DECAY_MS = 3_000L
        private const val SLEEP_REGEN_MS = 2_000L
        private const val FUN_DECAY_MS = 5_000L
        private const val BOND_DECAY_MS = 60_000L
    }
}

