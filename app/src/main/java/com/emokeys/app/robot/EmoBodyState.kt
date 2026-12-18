package com.emokeys.app.robot

enum class BodyEffect {
    NONE,
    TEARS,
    STARS,
    HEARTS,
    WHISPER,
    SPARKLES,
    ZZZ,
    MUSIC,
    ANGER_SPARK,
    STAR_BURST,
    HOLO_SCAN,
    FOX_EMBERS,
    MIST_HEARTS,
    CLOUD_PUFFS,
    RAINBOW_ARC,
    SLIME_DROPLETS,
}

/**
 * ৩টি EMO রূপে ব্যবহারযোগ্য ড্যান্স ও মিউজিক প্রপস (Headphones, Mic, Guitar)।
 */
enum class EmoProp(
    val titleBn: String,
    val titleEn: String,
    val badge: String,
) {
    NONE("স্বাভাবিক", "None", "✨"),
    HEADPHONES("হেডফোন", "Headphones", "🎧"),
    MIC("মাইক", "Mic", "🎤"),
    GUITAR("গিটার", "Guitar", "🎸");

    fun label(isBn: Boolean = com.emokeys.app.AppLocale.isCurrentBangla): String = if (isBn) titleBn else titleEn
}

enum class BodyTouchZone(
    val titleBn: String,
    val titleEn: String,
    val badge: String,
) {
    NONE("নেই", "None", "✨"),
    HEAD("মাথা", "Head", "👑"),
    VISOR("চোখ/মুখ", "Visor", "👀"),
    CHEEK("গাল", "Cheek", "🌸"),
    BELLY("পেট", "Belly", "🤗"),
    FEET("পা", "Feet", "🐾");

    fun label(isBn: Boolean = com.emokeys.app.AppLocale.isCurrentBangla): String = if (isBn) titleBn else titleEn
}

enum class SensorSensitivity(
    val titleBn: String,
    val titleEn: String,
    val scale: Float,
) {
    LOW("ধীর", "Low", 0.72f),
    BALANCED("নরমাল", "Normal", 1.0f),
    HYPER("হাইপার", "Hyper", 1.38f);

    fun label(isBn: Boolean = com.emokeys.app.AppLocale.isCurrentBangla): String = if (isBn) titleBn else titleEn

    fun next(): SensorSensitivity = when (this) {
        LOW -> BALANCED
        BALANCED -> HYPER
        HYPER -> LOW
    }
}

/**
 * ফোনের রিয়েল-টাইম বডি সেন্সর ও ইন্দ্রিয় অবস্থা।
 */
data class EmoBodyState(
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f,
    val tiltGazeX: Float = 0f,
    val tiltGazeY: Float = 0f,
    val camGazeX: Float = 0f,
    val camGazeY: Float = 0f,
    val azimuthDeg: Float = 0f,
    val compassLabel: String = "N",
    val lux: Float = 180f,
    val isNearEar: Boolean = false,
    val cameraEyesActive: Boolean = false,
    val faceDetected: Boolean = false,
    val batteryPct: Int = 80,
    val isCharging: Boolean = false,
    val sensorsLive: Boolean = false,
    val lastImpactG: Float = 9.8f,
    val lastEffect: BodyEffect = BodyEffect.NONE,
    val lastEffectAtMs: Long = 0L,
    val activeProp: EmoProp = EmoProp.NONE,
    val gyroRadSec: Float = 0f,
    val linearAccelMag: Float = 0f,
    val stepCountSession: Int = 0,
    val isWalking: Boolean = false,
    val lastStepAtMs: Long = 0L,
    val lastTouchZone: BodyTouchZone = BodyTouchZone.NONE,
    val lastTouchAtMs: Long = 0L,
    val sensitivity: SensorSensitivity = SensorSensitivity.BALANCED,
    val pitchZeroOffsetDeg: Float = 35f,
    val rollZeroOffsetDeg: Float = 0f,
    val activeHardwareMask: Int = 0,
) {
    fun combinedGazeX(): Float =
        (if (cameraEyesActive && faceDetected) camGazeX * 0.85f + tiltGazeX * 0.15f else tiltGazeX)
            .coerceIn(-1f, 1f)

    fun combinedGazeY(): Float =
        (if (cameraEyesActive && faceDetected) camGazeY * 0.85f + tiltGazeY * 0.15f else tiltGazeY)
            .coerceIn(-1f, 1f)

    fun lightEnvLabel(isBn: Boolean = com.emokeys.app.AppLocale.isCurrentBangla): String = when {
        lux < 6f -> if (isBn) "অন্ধকার" else "Dark"
        lux < 70f -> if (isBn) "মৃদু" else "Dim"
        lux < 500f -> if (isBn) "উজ্জ্বল" else "Bright"
        else -> if (isBn) "কড়া রোদ" else "Sunlight"
    }

    companion object {
        const val HW_ACCEL = 1 shl 0
        const val HW_MAG = 1 shl 1
        const val HW_GYRO = 1 shl 2
        const val HW_LINEAR = 1 shl 3
        const val HW_STEP = 1 shl 4
        const val HW_PROX = 1 shl 5
        const val HW_LIGHT = 1 shl 6

        fun cardinalFromAzimuth(deg: Float): String {
            val norm = ((deg % 360f) + 360f) % 360f
            return when {
                norm < 22.5f || norm >= 337.5f -> "N"
                norm < 67.5f -> "NE"
                norm < 112.5f -> "E"
                norm < 157.5f -> "SE"
                norm < 202.5f -> "S"
                norm < 247.5f -> "SW"
                norm < 292.5f -> "W"
                else -> "NW"
            }
        }
    }
}
