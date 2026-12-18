package com.emokeys.app.robot

import com.emokeys.app.AppLocale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * ফুল-বডি রোবটের কিউট অ্যানিমেটেড মুভ ক্যাটালগ।
 */
enum class RobotBodyMove(
    val titleBn: String,
    val titleEn: String,
    val badge: String,
    val previewFace: FaceId,
    val previewHdEye: HdEyeStyle,
    val defaultProp: EmoProp = EmoProp.NONE,
) {
    IDLE(
        titleBn = "দাঁড়িয়ে",
        titleEn = "Idle",
        badge = "🤖",
        previewFace = FaceId.NORMAL,
        previewHdEye = HdEyeStyle.SPARKLE,
    ),
    JUMP_WAVE(
        titleBn = "লাফ ও হাই",
        titleEn = "Jump",
        badge = "🙌",
        previewFace = FaceId.BEAMING,
        previewHdEye = HdEyeStyle.PEEK,
    ),
    HEAD_TILT(
        titleBn = "মাথা কাত",
        titleEn = "Tilt",
        badge = "🥺",
        previewFace = FaceId.CURIOUS,
        previewHdEye = HdEyeStyle.GLANCE,
    ),
    BELLY_FLOP(
        titleBn = "ঘুমন্ত চ্যাপ্টা",
        titleEn = "Sleepy",
        badge = "😴",
        previewFace = FaceId.REST,
        previewHdEye = HdEyeStyle.CHILL,
    ),
    WALK_SHUFFLE(
        titleBn = "হাঁটাচলা",
        titleEn = "Walk",
        badge = "🐾",
        previewFace = FaceId.SMILE,
        previewHdEye = HdEyeStyle.SPARKLE,
    ),
    DIZZY_WOBBLE(
        titleBn = "ঘোরাঘুরি",
        titleEn = "Dizzy",
        badge = "😵‍💫",
        previewFace = FaceId.SWIRL,
        previewHdEye = HdEyeStyle.GOOGLY,
    ),
    CRY_SIT(
        titleBn = "কান্না",
        titleEn = "Cry",
        badge = "😢",
        previewFace = FaceId.CRY_RIVER,
        previewHdEye = HdEyeStyle.PINPOINT,
    ),
    BOOGIE_DANCE(
        titleBn = "নাচানাচি",
        titleEn = "Dance",
        badge = "💃",
        previewFace = FaceId.GIGGLE,
        previewHdEye = HdEyeStyle.SPARKLE,
    ),
    SHY_PEEK(
        titleBn = "লজ্জা উঁকি",
        titleEn = "Shy Peek",
        badge = "🫣",
        previewFace = FaceId.UWU,
        previewHdEye = HdEyeStyle.PEEK,
    ),
    HAPPY_SPIN(
        titleBn = "খুশি স্পিন",
        titleEn = "Spin",
        badge = "🌀",
        previewFace = FaceId.HYPED,
        previewHdEye = HdEyeStyle.GOOGLY,
    ),
    SNUGGLE_PURR(
        titleBn = "আদুরে মুড",
        titleEn = "Cozy",
        badge = "🥰",
        previewFace = FaceId.CALM,
        previewHdEye = HdEyeStyle.CHILL,
    ),
    DJ_HEADPHONES(
        titleBn = "ডিজে ড্যান্স",
        titleEn = "DJ Groove",
        badge = "🎧",
        previewFace = FaceId.DJ_VIBE,
        previewHdEye = HdEyeStyle.TOON_PIE,
        defaultProp = EmoProp.HEADPHONES,
    ),
    GUITAR_ROCK(
        titleBn = "গিটার রক",
        titleEn = "Guitar Rock",
        badge = "🎸",
        previewFace = FaceId.ROCK_STAR,
        previewHdEye = HdEyeStyle.STAR_POP,
        defaultProp = EmoProp.GUITAR,
    ),
    MIC_KARAOKE(
        titleBn = "কারাওকে গান",
        titleEn = "Karaoke",
        badge = "🎤",
        previewFace = FaceId.SING_LA,
        previewHdEye = HdEyeStyle.PEEK,
        defaultProp = EmoProp.MIC,
    ),
    MOONWALK_ROAM(
        titleBn = "মুনওয়াক",
        titleEn = "Moonwalk",
        badge = "🕺",
        previewFace = FaceId.PIE_WINK,
        previewHdEye = HdEyeStyle.TALL_TOON,
    ),
    PARTY_BOUNCE(
        titleBn = "পার্টি হপ",
        titleEn = "Party Hop",
        badge = "🎉",
        previewFace = FaceId.BEAMING,
        previewHdEye = HdEyeStyle.STAR_POP,
        defaultProp = EmoProp.HEADPHONES,
    );

    fun label(isBn: Boolean = AppLocale.isCurrentBangla): String = if (isBn) titleBn else titleEn
}

/**
 * কী-বোর্ড EMO থিমের ভিসর অভিনয় মোড:
 * - [AUTO_UNIFIED]: পরিস্থিতি বুঝে সব ফেস, HD/কার্টুন চোখ ও ফুল-বডি মুভ একসাথে অভিনয় করে।
 * - [HD_EYES]: ফুল-বডি ভিসরে সবসময় অ্যানিমেটেড HD চোখ দেখায়।
 * - [CLASSIC_32]: ফুল-বডি ভিসরে সবসময় ক্লাসিক/এক্সপ্রেসিভ ফেস দেখায়।
 */
enum class EmoVisualMode(
    val titleBn: String,
    val titleEn: String,
    val badge: String,
) {
    AUTO_UNIFIED("পরিস্থিতি অটো", "Smart Auto", "🎭"),
    HD_EYES("HD ও কার্টুন চোখ", "HD & Toon Eyes", "👀"),
    CLASSIC_32("৪০টি ফেস", "40 Faces", "😀");

    fun label(isBn: Boolean = AppLocale.isCurrentBangla): String = if (isBn) titleBn else titleEn
}

/**
 * ৬০fps প্রসিডিউরাল বডি পোজ প্যারামিটার।
 */
data class RobotBodyPose(
    val jumpLiftNorm: Float = 0f,
    val squashX: Float = 1f,
    val squashY: Float = 1f,
    val bodyTiltDeg: Float = 0f,
    val antennaAngleDeg: Float = 0f,
    val antennaBob: Float = 0f,
    val leftArmRaise: Float = 0f,
    val leftArmForward: Float = 0f,
    val rightArmRaise: Float = 0f,
    val rightArmForward: Float = 0f,
    val leftLegStep: Float = 0f,
    val rightLegStep: Float = 0f,
    val legsTuckedNorm: Float = 0f,
    val waveLinesAlpha: Float = 0f,
    val showCheekBlush: Boolean = false,
    val shadowScaleX: Float = 1f,
    val shadowAlpha: Float = 1f,
    val roamNormX: Float = 0f,
    val roamNormY: Float = 0f,
    val prop: EmoProp = EmoProp.NONE,
    val abilityGlow: Float = 0f,
    val phaseAlpha: Float = 1f,
    val secondaryMotionPhase: Float = 0f,
    val boardTitle: String? = null,
    val boardAccentHex: Int = 0,
)

/**
 * রোবটের মুড-টু-মুভ ম্যাপিং, ৬০fps স্প্রিং পোজ স্যাম্পলিং ও স্মুথ ব্লেন্ডিং ইঞ্জিন।
 */
object RobotBodyMotionEngine {

    /**
     * পরিস্থিতি অনুযায়ী HD/কার্টুন চোখ নাকি ফেস+মুখ রেন্ডার হবে তা নির্ধারণ করে।
     */
    fun shouldUseHdEyes(
        face: FaceId,
        mode: EmoVisualMode,
        hasForcedHdEye: Boolean = false,
        preferClassicFaces: Boolean = false,
    ): Boolean {
        if (hasForcedHdEye) return true
        return when (mode) {
            EmoVisualMode.HD_EYES -> true
            EmoVisualMode.CLASSIC_32 -> false
            EmoVisualMode.AUTO_UNIFIED -> when (face) {
                FaceId.CURIOUS,
                FaceId.CALM,
                FaceId.REST,
                FaceId.BORED,
                FaceId.STARE,
                FaceId.SHOCKED,
                FaceId.DIZZY,
                FaceId.HALF_LID,
                FaceId.TALL_TOON -> true
                FaceId.NORMAL,
                FaceId.HYPED,
                FaceId.SWIRL,
                FaceId.SLY -> !preferClassicFaces
                else -> false
            }
        }
    }

    fun resolveSituationalHdEye(
        face: FaceId,
        nowMs: Long,
        isVoiceListening: Boolean = false,
        isIdlePlay: Boolean = false,
    ): HdEyeStyle {
        if (isVoiceListening) return HdEyeStyle.GLANCE
        if (isIdlePlay && face == FaceId.NORMAL) {
            return when (((nowMs / 3800L) % 8L).toInt()) {
                0 -> HdEyeStyle.SPARKLE
                1 -> HdEyeStyle.GLANCE
                2 -> HdEyeStyle.TOON_PIE
                3 -> HdEyeStyle.PEEK
                4 -> HdEyeStyle.TALL_TOON
                5 -> HdEyeStyle.FOCUSED
                6 -> HdEyeStyle.DROOPY_PIE
                else -> HdEyeStyle.CHILL
            }
        }
        return HdEyeStyle.fromFace(face)
    }

    fun resolveAutoMove(brain: RobotBrain, body: EmoBodyState): RobotBodyMove = when {
        brain.isCrying -> RobotBodyMove.CRY_SIT
        brain.isFreeFalling -> RobotBodyMove.JUMP_WAVE
        brain.sleeping -> RobotBodyMove.BELLY_FLOP
        body.activeProp == EmoProp.GUITAR -> RobotBodyMove.GUITAR_ROCK
        body.activeProp == EmoProp.MIC -> RobotBodyMove.MIC_KARAOKE
        body.activeProp == EmoProp.HEADPHONES -> RobotBodyMove.DJ_HEADPHONES
        brain.mood == FaceId.DIZZY || brain.mood == FaceId.SWIRL -> RobotBodyMove.DIZZY_WOBBLE
        brain.mood == FaceId.DJ_VIBE -> RobotBodyMove.DJ_HEADPHONES
        brain.mood == FaceId.ROCK_STAR -> RobotBodyMove.GUITAR_ROCK
        brain.mood == FaceId.SING_LA -> RobotBodyMove.MIC_KARAOKE
        brain.mood == FaceId.PIE_WINK || brain.mood == FaceId.TALL_TOON -> RobotBodyMove.MOONWALK_ROAM
        brain.mood == FaceId.CURIOUS || brain.mood == FaceId.STARE || brain.mood == FaceId.NERVOUS ->
            RobotBodyMove.HEAD_TILT
        brain.mood == FaceId.MISCHIEF || brain.mood == FaceId.PLEAD ->
            RobotBodyMove.SHY_PEEK
        brain.mood == FaceId.GIGGLE ->
            RobotBodyMove.BOOGIE_DANCE
        brain.mood == FaceId.UWU ||
            brain.mood == FaceId.KISS_SHY ||
            brain.mood == FaceId.JOY ||
            brain.mood == FaceId.BEAMING ||
            brain.mood == FaceId.SMILE ||
            brain.mood == FaceId.WINK ||
            brain.mood == FaceId.WINK_KISS -> RobotBodyMove.JUMP_WAVE
        brain.mood == FaceId.HYPED -> RobotBodyMove.HAPPY_SPIN
        brain.mood == FaceId.CALM -> RobotBodyMove.SNUGGLE_PURR
        brain.mood == FaceId.REST || brain.mood == FaceId.BORED || brain.mood == FaceId.HALF_LID ->
            if (brain.needs.energy < 40) RobotBodyMove.BELLY_FLOP else RobotBodyMove.HEAD_TILT
        body.isNearEar -> RobotBodyMove.HEAD_TILT
        body.isWalking -> RobotBodyMove.WALK_SHUFFLE
        else -> RobotBodyMove.IDLE
    }

    fun resolveKeyboardMove(
        brain: RobotBrain,
        body: EmoBodyState,
        nowMs: Long,
        lastInteractionMs: Long,
        isVoiceListening: Boolean,
        messageSentAtMs: Long,
        celebrationAtMs: Long,
        typingCombo: Int = 0,
    ): RobotBodyMove {
        if (brain.isCrying) return RobotBodyMove.CRY_SIT
        if (brain.isFreeFalling) return RobotBodyMove.JUMP_WAVE
        if (brain.sleeping) return RobotBodyMove.BELLY_FLOP
        if (isVoiceListening) return RobotBodyMove.HEAD_TILT
        if (body.activeProp != EmoProp.NONE) {
            return when (body.activeProp) {
                EmoProp.GUITAR -> RobotBodyMove.GUITAR_ROCK
                EmoProp.MIC -> RobotBodyMove.MIC_KARAOKE
                EmoProp.HEADPHONES -> RobotBodyMove.DJ_HEADPHONES
                EmoProp.NONE -> RobotBodyMove.IDLE
            }
        }
        if (messageSentAtMs > 0L && nowMs - messageSentAtMs in 0L..1450L) {
            return RobotBodyMove.JUMP_WAVE
        }
        if (celebrationAtMs > 0L && nowMs - celebrationAtMs in 0L..2300L) {
            return when (brain.mood) {
                FaceId.DJ_VIBE -> RobotBodyMove.DJ_HEADPHONES
                FaceId.ROCK_STAR -> RobotBodyMove.GUITAR_ROCK
                FaceId.SING_LA -> RobotBodyMove.MIC_KARAOKE
                FaceId.GIGGLE -> RobotBodyMove.BOOGIE_DANCE
                FaceId.BEAMING -> RobotBodyMove.PARTY_BOUNCE
                else -> RobotBodyMove.JUMP_WAVE
            }
        }
        val p = brain.personality
        if (typingCombo >= p.comboThreshold + 5 && nowMs - lastInteractionMs <= 1800L) {
            return RobotBodyMove.PARTY_BOUNCE
        }
        if (typingCombo >= p.comboThreshold && nowMs - lastInteractionMs <= 1650L) {
            return p.signatureMove
        }
        val base = resolveAutoMove(brain, body)
        // Idle থাকা অবস্থায় প্রতিটি চরিত্র তার নিজস্ব স্বভাব অনুযায়ী কিবোর্ডে ঘুরে ও নাচে
        if (base == RobotBodyMove.IDLE && brain.mood == FaceId.NORMAL && nowMs - lastInteractionMs > 2400L) {
            val pool = p.preferredIdleMoves.ifEmpty { listOf(RobotBodyMove.IDLE) }
            val slot = ((nowMs / 3600L) % pool.size.toLong()).toInt()
            return pool[slot]
        }
        return base
    }

    fun samplePose(
        move: RobotBodyMove,
        nowMs: Long,
        tiltRollDeg: Float = 0f,
        tiltPitchDeg: Float = 0f,
        tapHopElapsedMs: Long = -1L,
        petWiggleElapsedMs: Long = -1L,
        dashElapsedMs: Long = -1L,
        wallBounceElapsedMs: Long = -1L,
        wallBounceDirX: Float = 0f,
        wallBounceDirY: Float = 0f,
        isEdgeParked: Boolean = false,
        personality: EmoPersonality? = null,
        abilityGlow: Float = 0f,
    ): RobotBodyPose {
        val t = (nowMs % 120_000L) / 1000f
        val rollBias = (tiltRollDeg * 0.42f).coerceIn(-12f, 12f)
        val pitchSquish = (abs(tiltPitchDeg) * 0.003f).coerceIn(0f, 0.06f)

        val basePose = when (move) {
            RobotBodyMove.IDLE -> {
                val breath = sin(t * 2.4f)
                val sway = sin(t * 1.15f)
                RobotBodyPose(
                    jumpLiftNorm = max(0f, breath) * 0.015f,
                    squashX = 1f - breath * 0.024f,
                    squashY = 1f + breath * 0.026f,
                    bodyTiltDeg = sway * 2.4f + rollBias,
                    antennaAngleDeg = -8f + sin(t * 2.4f - 0.8f) * 9f - rollBias * 0.6f,
                    antennaBob = breath * 0.08f,
                    leftArmRaise = -0.18f + sin(t * 2.4f - 0.5f) * 0.08f,
                    leftArmForward = 0.25f,
                    rightArmRaise = -0.18f + sin(t * 2.4f + 0.5f) * 0.08f,
                    rightArmForward = 0.25f,
                    leftLegStep = 0f,
                    rightLegStep = 0f,
                    legsTuckedNorm = 0f,
                    waveLinesAlpha = 0f,
                    showCheekBlush = false,
                    shadowScaleX = 1f - breath * 0.03f,
                    shadowAlpha = 0.92f,
                )
            }

            RobotBodyMove.JUMP_WAVE -> {
                val cycle = (t * 1.35f) % 1f
                val jumpArc = sin(cycle * PI.toFloat()).coerceAtLeast(0f)
                val squashWave = if (cycle < 0.14f) sin((cycle / 0.14f) * PI.toFloat()) else 0f
                val waveSweep = sin(t * 11.5f)
                RobotBodyPose(
                    jumpLiftNorm = jumpArc * 0.28f,
                    squashX = 1f + squashWave * 0.14f - jumpArc * 0.07f,
                    squashY = 1f - squashWave * 0.12f + jumpArc * 0.08f,
                    bodyTiltDeg = -4.5f + sin(t * 2.7f) * 3.5f + rollBias * 0.6f,
                    antennaAngleDeg = -14f - jumpArc * 10f + sin(t * 8f) * 9f,
                    antennaBob = jumpArc * 0.18f,
                    leftArmRaise = 0.15f + jumpArc * 0.25f,
                    leftArmForward = 0.1f,
                    rightArmRaise = 0.86f + waveSweep * 0.18f,
                    rightArmForward = -0.15f,
                    leftLegStep = jumpArc * 0.35f,
                    rightLegStep = jumpArc * 0.22f,
                    legsTuckedNorm = jumpArc * 0.22f,
                    waveLinesAlpha = (0.45f + 0.55f * abs(waveSweep)).coerceIn(0f, 1f),
                    showCheekBlush = true,
                    shadowScaleX = (1f - jumpArc * 0.38f).coerceIn(0.55f, 1.15f),
                    shadowAlpha = (1f - jumpArc * 0.52f).coerceIn(0.35f, 1f),
                )
            }

            RobotBodyMove.HEAD_TILT -> {
                val breath = sin(t * 2.1f)
                val nod = sin(t * 1.4f)
                RobotBodyPose(
                    jumpLiftNorm = max(0f, breath) * 0.01f,
                    squashX = 1f - breath * 0.018f,
                    squashY = 1f + breath * 0.02f,
                    bodyTiltDeg = 14.5f + nod * 3.2f + rollBias * 0.55f,
                    antennaAngleDeg = 12f + sin(t * 2.8f - 0.9f) * 10f,
                    antennaBob = breath * 0.06f,
                    leftArmRaise = 0.18f + nod * 0.06f,
                    leftArmForward = 0.05f,
                    rightArmRaise = 0.22f - nod * 0.06f,
                    rightArmForward = 0.05f,
                    leftLegStep = 0f,
                    rightLegStep = 0.05f,
                    legsTuckedNorm = 0f,
                    waveLinesAlpha = 0f,
                    showCheekBlush = true,
                    shadowScaleX = 0.98f,
                    shadowAlpha = 0.95f,
                )
            }

            RobotBodyMove.BELLY_FLOP -> {
                val snore = sin(t * 1.6f)
                RobotBodyPose(
                    jumpLiftNorm = -0.13f,
                    squashX = 1.24f + snore * 0.035f,
                    squashY = 0.64f - snore * 0.03f,
                    bodyTiltDeg = sin(t * 0.8f) * 1.5f + rollBias * 0.2f,
                    antennaAngleDeg = 18f + sin(t * 1.6f - 0.6f) * 6f,
                    antennaBob = -0.05f + snore * 0.04f,
                    leftArmRaise = -0.38f,
                    leftArmForward = 0.68f,
                    rightArmRaise = -0.38f,
                    rightArmForward = 0.68f,
                    leftLegStep = 0f,
                    rightLegStep = 0f,
                    legsTuckedNorm = 1f,
                    waveLinesAlpha = 0f,
                    showCheekBlush = false,
                    shadowScaleX = 1.28f,
                    shadowAlpha = 1f,
                )
            }

            RobotBodyMove.WALK_SHUFFLE -> {
                val phase = t * 5.4f
                val step = sin(phase)
                val hop = abs(step)
                val roamX = sin(t * 0.65f) * 0.56f
                RobotBodyPose(
                    jumpLiftNorm = hop * 0.09f,
                    squashX = 1f + (1f - hop) * 0.05f - hop * 0.04f,
                    squashY = 1f - (1f - hop) * 0.04f + hop * 0.05f,
                    bodyTiltDeg = step * 7.5f + rollBias * 0.5f,
                    antennaAngleDeg = -step * 14f - 6f,
                    antennaBob = hop * 0.12f,
                    leftArmRaise = -0.05f - step * 0.45f,
                    leftArmForward = 0.12f,
                    rightArmRaise = -0.05f + step * 0.45f,
                    rightArmForward = 0.12f,
                    leftLegStep = max(0f, step) * 0.65f,
                    rightLegStep = max(0f, -step) * 0.65f,
                    legsTuckedNorm = 0f,
                    waveLinesAlpha = 0f,
                    showCheekBlush = true,
                    shadowScaleX = 1f - hop * 0.14f,
                    shadowAlpha = 0.85f - hop * 0.15f,
                    roamNormX = roamX,
                    roamNormY = cos(t * 1.1f) * 0.10f,
                )
            }

            RobotBodyMove.DIZZY_WOBBLE -> {
                val sway = sin(t * 4.4f)
                val wobble = cos(t * 3.1f)
                RobotBodyPose(
                    jumpLiftNorm = abs(wobble) * 0.03f,
                    squashX = 1f + sway * 0.05f,
                    squashY = 1f - sway * 0.05f,
                    bodyTiltDeg = sway * 13f + rollBias * 0.5f,
                    antennaAngleDeg = -sway * 26f,
                    antennaBob = wobble * 0.14f,
                    leftArmRaise = 0.32f + sway * 0.35f,
                    leftArmForward = 0.1f,
                    rightArmRaise = 0.32f - sway * 0.35f,
                    rightArmForward = 0.1f,
                    leftLegStep = max(0f, sway) * 0.2f,
                    rightLegStep = max(0f, -sway) * 0.2f,
                    legsTuckedNorm = 0f,
                    waveLinesAlpha = 0f,
                    showCheekBlush = false,
                    shadowScaleX = 1.02f,
                    shadowAlpha = 0.9f,
                )
            }

            RobotBodyMove.CRY_SIT -> {
                val sob = abs(sin(t * 5.2f))
                val shiver = sin(t * 22f) * 1.8f
                RobotBodyPose(
                    jumpLiftNorm = -0.07f + sob * 0.02f,
                    squashX = 1.08f + sob * 0.04f,
                    squashY = 0.86f - sob * 0.04f,
                    bodyTiltDeg = shiver + rollBias * 0.3f,
                    antennaAngleDeg = 22f + sob * 8f,
                    antennaBob = -0.08f,
                    leftArmRaise = 0.16f + sob * 0.14f,
                    leftArmForward = 0.58f,
                    rightArmRaise = 0.16f + sob * 0.14f,
                    rightArmForward = 0.58f,
                    leftLegStep = 0f,
                    rightLegStep = 0f,
                    legsTuckedNorm = 0.55f,
                    waveLinesAlpha = 0f,
                    showCheekBlush = false,
                    shadowScaleX = 1.12f,
                    shadowAlpha = 0.95f,
                )
            }

            RobotBodyMove.BOOGIE_DANCE -> {
                val beat = abs(sin(t * 7.2f))
                val sway = sin(t * 3.6f)
                RobotBodyPose(
                    jumpLiftNorm = beat * 0.17f,
                    squashX = 1f + (1f - beat) * 0.08f - beat * 0.06f,
                    squashY = 1f - (1f - beat) * 0.07f + beat * 0.08f,
                    bodyTiltDeg = sway * 11f + rollBias * 0.45f,
                    antennaAngleDeg = -sway * 22f,
                    antennaBob = beat * 0.16f,
                    leftArmRaise = 0.35f + sway * 0.52f,
                    leftArmForward = 0.12f,
                    rightArmRaise = 0.35f - sway * 0.52f,
                    rightArmForward = 0.12f,
                    leftLegStep = max(0f, sway) * 0.52f,
                    rightLegStep = max(0f, -sway) * 0.52f,
                    legsTuckedNorm = beat * 0.10f,
                    waveLinesAlpha = (0.35f + beat * 0.55f).coerceIn(0f, 1f),
                    showCheekBlush = true,
                    shadowScaleX = 1f - beat * 0.20f,
                    shadowAlpha = 0.88f - beat * 0.22f,
                    roamNormX = sin(t * 0.80f) * 0.38f,
                    roamNormY = cos(t * 1.4f) * 0.08f,
                )
            }

            RobotBodyMove.SHY_PEEK -> {
                val peek = sin(t * 2.5f)
                val squirm = sin(t * 5.0f)
                RobotBodyPose(
                    jumpLiftNorm = max(0f, peek) * 0.03f,
                    squashX = 0.96f + abs(squirm) * 0.04f,
                    squashY = 1.02f - abs(squirm) * 0.03f,
                    bodyTiltDeg = -9.5f + peek * 4.5f + rollBias * 0.4f,
                    antennaAngleDeg = 10f + peek * 12f,
                    antennaBob = 0.05f,
                    leftArmRaise = 0.44f + peek * 0.10f,
                    leftArmForward = 0.56f,
                    rightArmRaise = 0.40f - peek * 0.10f,
                    rightArmForward = 0.56f,
                    leftLegStep = 0f,
                    rightLegStep = 0.06f,
                    legsTuckedNorm = 0.15f,
                    waveLinesAlpha = 0f,
                    showCheekBlush = true,
                    shadowScaleX = 0.95f,
                    shadowAlpha = 0.94f,
                )
            }

            RobotBodyMove.HAPPY_SPIN -> {
                val spinOsc = sin(t * 8.4f)
                val bounce = abs(cos(t * 4.2f))
                val squashSpin = abs(spinOsc)
                RobotBodyPose(
                    jumpLiftNorm = 0.08f + bounce * 0.22f,
                    squashX = (1f - squashSpin * 0.22f) + bounce * 0.06f,
                    squashY = 1.04f + bounce * 0.08f,
                    bodyTiltDeg = spinOsc * 14f + rollBias * 0.5f,
                    antennaAngleDeg = spinOsc * 30f,
                    antennaBob = bounce * 0.20f,
                    leftArmRaise = 0.72f + spinOsc * 0.22f,
                    leftArmForward = -0.1f,
                    rightArmRaise = 0.72f - spinOsc * 0.22f,
                    rightArmForward = -0.1f,
                    leftLegStep = bounce * 0.42f,
                    rightLegStep = (1f - bounce) * 0.35f,
                    legsTuckedNorm = bounce * 0.28f,
                    waveLinesAlpha = 0.88f,
                    showCheekBlush = true,
                    shadowScaleX = (0.94f - bounce * 0.28f).coerceAtLeast(0.55f),
                    shadowAlpha = (0.86f - bounce * 0.32f).coerceAtLeast(0.4f),
                    roamNormX = sin(t * 0.95f) * 0.26f,
                )
            }

            RobotBodyMove.SNUGGLE_PURR -> {
                val purr = sin(t * 14f) * 0.015f
                val breath = sin(t * 1.9f)
                RobotBodyPose(
                    jumpLiftNorm = -0.05f + max(0f, breath) * 0.015f,
                    squashX = 1.11f + breath * 0.025f + purr,
                    squashY = 0.87f - breath * 0.02f - purr,
                    bodyTiltDeg = sin(t * 1.3f) * 4.2f + rollBias * 0.35f,
                    antennaAngleDeg = -6f + sin(t * 2.2f) * 8f,
                    antennaBob = breath * 0.05f,
                    leftArmRaise = 0.06f + breath * 0.05f,
                    leftArmForward = 0.54f,
                    rightArmRaise = 0.06f + breath * 0.05f,
                    rightArmForward = 0.54f,
                    leftLegStep = 0f,
                    rightLegStep = 0f,
                    legsTuckedNorm = 0.62f,
                    waveLinesAlpha = 0f,
                    showCheekBlush = true,
                    shadowScaleX = 1.14f,
                    shadowAlpha = 0.96f,
                )
            }

            RobotBodyMove.DJ_HEADPHONES -> {
                val beat = abs(sin(t * 8.2f))
                val nod = sin(t * 8.2f)
                RobotBodyPose(
                    jumpLiftNorm = beat * 0.09f,
                    squashX = 1f + (1f - beat) * 0.07f - beat * 0.04f,
                    squashY = 1f - (1f - beat) * 0.06f + beat * 0.05f,
                    bodyTiltDeg = sin(t * 4.1f) * 8.5f + rollBias * 0.4f,
                    antennaAngleDeg = nod * 18f - 6f,
                    antennaBob = beat * 0.14f,
                    leftArmRaise = 0.25f + beat * 0.32f,
                    leftArmForward = 0.15f,
                    rightArmRaise = 0.68f + sin(t * 8.2f) * 0.12f,
                    rightArmForward = 0.28f,
                    leftLegStep = max(0f, nod) * 0.35f,
                    rightLegStep = max(0f, -nod) * 0.35f,
                    legsTuckedNorm = 0f,
                    waveLinesAlpha = (0.35f + beat * 0.45f).coerceIn(0f, 1f),
                    showCheekBlush = true,
                    shadowScaleX = 1f - beat * 0.12f,
                    shadowAlpha = 0.90f,
                    roamNormX = sin(t * 0.85f) * 0.36f,
                    roamNormY = cos(t * 1.35f) * 0.07f,
                    prop = EmoProp.HEADPHONES,
                )
            }

            RobotBodyMove.GUITAR_ROCK -> {
                val strum = sin(t * 15.5f)
                val groove = abs(sin(t * 5.2f))
                val sway = sin(t * 2.6f)
                RobotBodyPose(
                    jumpLiftNorm = groove * 0.11f,
                    squashX = 1f + (1f - groove) * 0.05f,
                    squashY = 1f - (1f - groove) * 0.04f + groove * 0.05f,
                    bodyTiltDeg = -6f + sway * 11.5f + rollBias * 0.4f,
                    antennaAngleDeg = -sway * 22f,
                    antennaBob = groove * 0.16f,
                    leftArmRaise = 0.42f + sway * 0.14f,
                    leftArmForward = 0.48f,
                    rightArmRaise = 0.16f + strum * 0.36f,
                    rightArmForward = 0.52f,
                    leftLegStep = 0.18f + max(0f, sway) * 0.30f,
                    rightLegStep = 0.18f + max(0f, -sway) * 0.30f,
                    legsTuckedNorm = 0f,
                    waveLinesAlpha = (0.45f + abs(strum) * 0.5f).coerceIn(0f, 1f),
                    showCheekBlush = true,
                    shadowScaleX = 1.02f - groove * 0.14f,
                    shadowAlpha = 0.88f,
                    roamNormX = sin(t * 0.72f) * 0.34f,
                    prop = EmoProp.GUITAR,
                )
            }

            RobotBodyMove.MIC_KARAOKE -> {
                val melody = sin(t * 4.8f)
                val bounce = abs(sin(t * 6.0f))
                RobotBodyPose(
                    jumpLiftNorm = bounce * 0.12f,
                    squashX = 1f + (1f - bounce) * 0.05f,
                    squashY = 1f - (1f - bounce) * 0.04f + bounce * 0.06f,
                    bodyTiltDeg = melody * 9.5f + rollBias * 0.4f,
                    antennaAngleDeg = -melody * 16f,
                    antennaBob = bounce * 0.15f,
                    leftArmRaise = 0.34f + sin(t * 3.2f) * 0.28f,
                    leftArmForward = 0.05f,
                    rightArmRaise = 0.54f + sin(t * 6.0f) * 0.10f,
                    rightArmForward = 0.52f,
                    leftLegStep = max(0f, melody) * 0.26f,
                    rightLegStep = max(0f, -melody) * 0.26f,
                    legsTuckedNorm = 0f,
                    waveLinesAlpha = 0.55f,
                    showCheekBlush = true,
                    shadowScaleX = 1f - bounce * 0.15f,
                    shadowAlpha = 0.88f,
                    roamNormX = sin(t * 0.58f) * 0.30f,
                    prop = EmoProp.MIC,
                )
            }

            RobotBodyMove.MOONWALK_ROAM -> {
                val glide = sin(t * 0.85f)
                val slideStep = sin(t * 6.4f)
                val hop = abs(slideStep) * 0.5f
                RobotBodyPose(
                    jumpLiftNorm = hop * 0.07f,
                    squashX = 0.98f + hop * 0.05f,
                    squashY = 1.02f - hop * 0.03f,
                    bodyTiltDeg = -glide * 10.5f + rollBias * 0.35f,
                    antennaAngleDeg = glide * 20f,
                    antennaBob = hop * 0.10f,
                    leftArmRaise = 0.14f - slideStep * 0.38f,
                    leftArmForward = 0.22f,
                    rightArmRaise = 0.14f + slideStep * 0.38f,
                    rightArmForward = 0.22f,
                    leftLegStep = max(0f, -slideStep) * 0.72f,
                    rightLegStep = max(0f, slideStep) * 0.72f,
                    legsTuckedNorm = 0f,
                    waveLinesAlpha = 0.35f,
                    showCheekBlush = true,
                    shadowScaleX = 1.04f - hop * 0.10f,
                    shadowAlpha = 0.86f,
                    roamNormX = glide * 0.72f,
                    roamNormY = cos(t * 1.3f) * 0.12f,
                )
            }

            RobotBodyMove.PARTY_BOUNCE -> {
                val hopPhase = (t * 1.85f) % 1f
                val jumpArc = sin(hopPhase * PI.toFloat()).coerceAtLeast(0f)
                val cheer = sin(t * 10.5f)
                RobotBodyPose(
                    jumpLiftNorm = jumpArc * 0.26f,
                    squashX = 1f + (1f - jumpArc) * 0.09f - jumpArc * 0.07f,
                    squashY = 1f - (1f - jumpArc) * 0.08f + jumpArc * 0.09f,
                    bodyTiltDeg = sin(t * 4.5f) * 8.5f + rollBias * 0.4f,
                    antennaAngleDeg = cheer * 22f,
                    antennaBob = jumpArc * 0.22f,
                    leftArmRaise = 0.82f + cheer * 0.16f,
                    leftArmForward = -0.08f,
                    rightArmRaise = 0.82f - cheer * 0.16f,
                    rightArmForward = -0.08f,
                    leftLegStep = jumpArc * 0.42f,
                    rightLegStep = jumpArc * 0.38f,
                    legsTuckedNorm = jumpArc * 0.22f,
                    waveLinesAlpha = (0.55f + 0.45f * abs(cheer)).coerceIn(0f, 1f),
                    showCheekBlush = true,
                    shadowScaleX = (1f - jumpArc * 0.34f).coerceIn(0.55f, 1.15f),
                    shadowAlpha = (1f - jumpArc * 0.46f).coerceIn(0.38f, 1f),
                    roamNormX = sin(t * 0.90f) * 0.46f,
                    roamNormY = cos(t * 1.6f) * 0.10f,
                    prop = EmoProp.HEADPHONES,
                )
            }
        }

        // Apply interactive tap hop + pet wiggle overlays
        var out = basePose.copy(
            squashX = (basePose.squashX + pitchSquish).coerceIn(0.8f, 1.35f),
            squashY = (basePose.squashY - pitchSquish).coerceIn(0.55f, 1.2f),
        )
        if (tapHopElapsedMs in 0L..460L) {
            val p = tapHopElapsedMs / 460f
            val arc = sin(p * PI.toFloat())
            out = out.copy(
                jumpLiftNorm = out.jumpLiftNorm + arc * 0.16f,
                squashX = out.squashX - arc * 0.06f,
                squashY = out.squashY + arc * 0.08f,
                rightArmRaise = max(out.rightArmRaise, 0.72f * arc),
                waveLinesAlpha = max(out.waveLinesAlpha, arc * 0.85f),
                shadowScaleX = (out.shadowScaleX - arc * 0.2f).coerceAtLeast(0.55f),
            )
        }
        if (petWiggleElapsedMs in 0L..800L) {
            val p = petWiggleElapsedMs / 800f
            val wiggle = sin(p * PI.toFloat() * 4f) * (1f - p)
            out = out.copy(
                bodyTiltDeg = out.bodyTiltDeg + wiggle * 9f,
                antennaAngleDeg = out.antennaAngleDeg - wiggle * 16f,
                showCheekBlush = true,
            )
        }
        if (dashElapsedMs in 0L..440L) {
            val p = dashElapsedMs / 440f
            val burst = sin(p * PI.toFloat())
            val sprintSwing = sin(p * PI.toFloat() * 5f)
            out = out.copy(
                jumpLiftNorm = out.jumpLiftNorm + burst * 0.22f,
                squashX = (out.squashX - burst * 0.11f).coerceIn(0.75f, 1.35f),
                squashY = (out.squashY + burst * 0.13f).coerceIn(0.60f, 1.25f),
                bodyTiltDeg = out.bodyTiltDeg + sprintSwing * 10f,
                leftArmRaise = 0.52f + sprintSwing * 0.35f,
                rightArmRaise = 0.52f - sprintSwing * 0.35f,
                leftLegStep = max(0f, sprintSwing) * 0.8f,
                rightLegStep = max(0f, -sprintSwing) * 0.8f,
                waveLinesAlpha = max(out.waveLinesAlpha, burst * 0.92f),
                showCheekBlush = true,
            )
        }
        if (wallBounceElapsedMs in 0L..340L) {
            val p = wallBounceElapsedMs / 340f
            val spring = sin(p * PI.toFloat()) * (1f - p * 0.35f)
            val horizHit = abs(wallBounceDirX) >= abs(wallBounceDirY) && wallBounceDirX != 0f
            val sqX = if (horizHit) -spring * 0.18f else spring * 0.16f
            val sqY = if (horizHit) spring * 0.15f else -spring * 0.17f
            out = out.copy(
                squashX = (out.squashX + sqX).coerceIn(0.74f, 1.38f),
                squashY = (out.squashY + sqY).coerceIn(0.58f, 1.26f),
                bodyTiltDeg = out.bodyTiltDeg - wallBounceDirX * 13f * spring,
                antennaAngleDeg = out.antennaAngleDeg - wallBounceDirX * 22f * spring,
            )
        }
        if (isEdgeParked) {
            out = out.copy(
                jumpLiftNorm = out.jumpLiftNorm * 0.22f,
                bodyTiltDeg = out.bodyTiltDeg.coerceIn(-6f, 6f),
                leftArmRaise = out.leftArmRaise.coerceIn(-0.25f, 0.22f),
                rightArmRaise = out.rightArmRaise.coerceIn(-0.25f, 0.22f),
                waveLinesAlpha = 0f,
            )
        }

        // Apply per-character elasticity, float physics, and signature ability pulse
        val safeAbility = abilityGlow.coerceIn(0f, 1f)
        val elast = personality?.elasticityMult ?: 1f
        val extraSquashX = 1f + (out.squashX - 1f) * elast
        val extraSquashY = 1f + (out.squashY - 1f) * elast

        var charLift = out.jumpLiftNorm
        var charTilt = out.bodyTiltDeg
        var charPhaseAlpha = 1f
        var secPhase = t * (1f + safeAbility * 2.2f)

        when (personality) {
            EmoPersonality.COZY_GHOSTIE -> {
                charLift += 0.030f + sin(t * 2.2f) * 0.024f
                val pulse = abs(sin(t * 5.2f))
                charPhaseAlpha = if (safeAbility > 0.04f) {
                    (1f - safeAbility * (1f - personality.overlayPhysics.phaseAlphaMin) * pulse).coerceIn(0.50f, 1f)
                } else {
                    (0.92f + 0.08f * sin(t * 1.9f)).coerceIn(0.84f, 1f)
                }
            }
            EmoPersonality.CHEERFUL_CLOUDIE -> {
                charLift += 0.025f + sin(t * 2.7f) * 0.022f + safeAbility * abs(sin(t * 7.5f)) * 0.14f
                charTilt += sin(t * 1.9f) * 3.5f
            }
            EmoPersonality.PLAYFUL_ZUKI -> {
                secPhase = t * (1.55f + safeAbility * 2.6f)
                charLift += safeAbility * abs(sin(t * 9.5f)) * 0.16f
                charTilt += safeAbility * sin(t * 6.5f) * 8f
            }
            EmoPersonality.BOUNCY_SLIME -> {
                val springWave = abs(sin(t * 6.8f))
                charLift += safeAbility * springWave * 0.24f
                if (safeAbility > 0.05f) {
                    val stretch = (springWave - 0.35f) * 0.18f * safeAbility
                    out = out.copy(
                        squashX = (extraSquashX - stretch).coerceIn(0.68f, 1.44f),
                        squashY = (extraSquashY + stretch * 1.1f).coerceIn(0.60f, 1.46f),
                    )
                }
            }
            EmoPersonality.COSMIC_NUMI -> {
                secPhase = t * (1.35f + safeAbility * 2.9f)
                charLift += 0.028f + sin(t * 2.3f) * 0.020f + safeAbility * 0.08f
                charTilt += cos(t * 1.6f) * 4.5f
            }
            EmoPersonality.FUTURISTIC_EVE -> {
                secPhase = t * (1.25f + safeAbility * 2.4f)
                charLift += 0.032f + sin(t * 2.6f) * 0.014f + safeAbility * 0.06f
                charTilt *= 0.72f
            }
            else -> Unit
        }

        val finalSquashX = if (personality == EmoPersonality.BOUNCY_SLIME && safeAbility > 0.05f) {
            out.squashX
        } else {
            extraSquashX.coerceIn(0.70f, 1.42f)
        }
        val finalSquashY = if (personality == EmoPersonality.BOUNCY_SLIME && safeAbility > 0.05f) {
            out.squashY
        } else {
            extraSquashY.coerceIn(0.56f, 1.42f)
        }

        return out.copy(
            jumpLiftNorm = charLift.coerceIn(-0.18f, 0.72f),
            squashX = finalSquashX,
            squashY = finalSquashY,
            bodyTiltDeg = charTilt,
            waveLinesAlpha = max(out.waveLinesAlpha, safeAbility * 0.90f),
            showCheekBlush = out.showCheekBlush || safeAbility > 0.2f,
            abilityGlow = safeAbility,
            phaseAlpha = charPhaseAlpha,
            secondaryMotionPhase = secPhase,
        )
    }

    fun lerpPose(a: RobotBodyPose, b: RobotBodyPose, t: Float): RobotBodyPose {
        val k = t.coerceIn(0f, 1f)
        fun mix(x: Float, y: Float) = x + (y - x) * k
        return RobotBodyPose(
            jumpLiftNorm = mix(a.jumpLiftNorm, b.jumpLiftNorm),
            squashX = mix(a.squashX, b.squashX),
            squashY = mix(a.squashY, b.squashY),
            bodyTiltDeg = mix(a.bodyTiltDeg, b.bodyTiltDeg),
            antennaAngleDeg = mix(a.antennaAngleDeg, b.antennaAngleDeg),
            antennaBob = mix(a.antennaBob, b.antennaBob),
            leftArmRaise = mix(a.leftArmRaise, b.leftArmRaise),
            leftArmForward = mix(a.leftArmForward, b.leftArmForward),
            rightArmRaise = mix(a.rightArmRaise, b.rightArmRaise),
            rightArmForward = mix(a.rightArmForward, b.rightArmForward),
            leftLegStep = mix(a.leftLegStep, b.leftLegStep),
            rightLegStep = mix(a.rightLegStep, b.rightLegStep),
            legsTuckedNorm = mix(a.legsTuckedNorm, b.legsTuckedNorm),
            waveLinesAlpha = mix(a.waveLinesAlpha, b.waveLinesAlpha),
            showCheekBlush = if (k < 0.5f) a.showCheekBlush else b.showCheekBlush,
            shadowScaleX = mix(a.shadowScaleX, b.shadowScaleX),
            shadowAlpha = mix(a.shadowAlpha, b.shadowAlpha),
            roamNormX = mix(a.roamNormX, b.roamNormX),
            roamNormY = mix(a.roamNormY, b.roamNormY),
            prop = if (k < 0.5f) a.prop else b.prop,
            abilityGlow = mix(a.abilityGlow, b.abilityGlow),
            phaseAlpha = mix(a.phaseAlpha, b.phaseAlpha),
            secondaryMotionPhase = b.secondaryMotionPhase,
            boardTitle = if (k < 0.5f) a.boardTitle else b.boardTitle,
            boardAccentHex = if (k < 0.5f) a.boardAccentHex else b.boardAccentHex,
        )
    }
}
