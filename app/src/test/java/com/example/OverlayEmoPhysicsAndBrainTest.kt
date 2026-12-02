package com.example

import com.banglakeys.app.robot.EmoOverlayPhysics
import com.banglakeys.app.robot.EmoProp
import com.banglakeys.app.robot.FaceId
import com.banglakeys.app.robot.ForegroundAppCategory
import com.banglakeys.app.robot.OverlayEnvironmentMonitor
import com.banglakeys.app.robot.OverlayEnvironmentState
import com.banglakeys.app.robot.OverlayNodeSignal
import com.banglakeys.app.robot.PropSource
import com.banglakeys.app.robot.RobotBrain
import com.banglakeys.app.robot.RobotEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * Pure JVM tests covering the upgraded Overlay EMO system:
 * - Playfield bounds with system insets & visible soft keyboard floor
 * - Screen-wall elastic bounce reflection & clamping
 * - Quick-poke dash escape vs steady-hold drag classification
 * - Policy-safe app category classification & video surface detection
 * - Brain chase streak, gentle hold comfort, media corner parking & app-category reactions
 */
class OverlayEmoPhysicsAndBrainTest {

    @Test
    fun `bounds clamp cleanly inside screen insets and above visible keyboard`() {
        val noIme = EmoOverlayPhysics.computeBounds(
            screenW = 1080,
            screenH = 2400,
            avatarPx = 240,
            statusInsetPx = 84,
            navInsetPx = 120,
            imeVisible = false,
            imeTopY = 0,
            marginPx = 16f,
        )
        assertEquals(16f, noIme.minX, 0.01f)
        assertEquals(1080f - 240f - 16f, noIme.maxX, 0.01f)
        assertEquals(84f + 16f, noIme.minY, 0.01f)
        assertEquals(2400f - 120f - 240f - 16f, noIme.maxY, 0.01f)

        val withIme = EmoOverlayPhysics.computeBounds(
            screenW = 1080,
            screenH = 2400,
            avatarPx = 240,
            statusInsetPx = 84,
            navInsetPx = 120,
            imeVisible = true,
            imeTopY = 1520,
            marginPx = 16f,
        )
        assertEquals(1520f - 240f - 16f, withIme.maxY, 0.01f)
        assertTrue(withIme.maxY < noIme.maxY)
    }

    @Test
    fun `stepBouncePhysics reflects velocity inward and reports wall contact`() {
        val bounds = EmoOverlayPhysics.computeBounds(
            screenW = 1080,
            screenH = 2200,
            avatarPx = 200,
            statusInsetPx = 60,
            navInsetPx = 80,
            imeVisible = false,
            imeTopY = 0,
            marginPx = 12f,
        )

        // Left wall hit
        val leftHit = EmoOverlayPhysics.stepBouncePhysics(
            posX = bounds.minX + 2f,
            posY = bounds.centerY,
            velX = -480f,
            velY = 20f,
            targetX = bounds.minX,
            targetY = bounds.centerY,
            cruiseSpeedPx = 220f,
            dtSec = 0.024f,
            bounds = bounds,
        )
        assertEquals(-1, leftHit.hitWallX)
        assertTrue("Expected positive inward velocity after hitting left wall", leftHit.velX > 0f)
        assertEquals(bounds.minX, leftHit.posX, 0.01f)

        // Bottom / keyboard-top wall hit
        val bottomHit = EmoOverlayPhysics.stepBouncePhysics(
            posX = bounds.centerX,
            posY = bounds.maxY - 1f,
            velX = 0f,
            velY = 520f,
            targetX = bounds.centerX,
            targetY = bounds.maxY,
            cruiseSpeedPx = 220f,
            dtSec = 0.024f,
            bounds = bounds,
        )
        assertEquals(1, bottomHit.hitWallY)
        assertTrue("Expected negative upward velocity after hitting bottom wall", bottomHit.velY < 0f)
        assertEquals(bounds.maxY, bottomHit.posY, 0.01f)
    }

    @Test
    fun `touch classifier distinguishes quick poke and fast chase swipe from steady hold drag`() {
        val quickTap = EmoOverlayPhysics.classifyTouchMoveOrRelease(
            elapsedSinceDownMs = 110L,
            movedDistPx = 6f,
            moveSlopPx = 25f,
            isReleased = true,
            alreadyHoldLocked = false,
        )
        assertEquals(EmoOverlayPhysics.TouchClassification.POKE_DASH, quickTap)

        val fastChaseSwipe = EmoOverlayPhysics.classifyTouchMoveOrRelease(
            elapsedSinceDownMs = 75L,
            movedDistPx = 48f,
            moveSlopPx = 25f,
            isReleased = false,
            alreadyHoldLocked = false,
        )
        assertEquals(EmoOverlayPhysics.TouchClassification.POKE_DASH, fastChaseSwipe)

        val steadyHoldDrag = EmoOverlayPhysics.classifyTouchMoveOrRelease(
            elapsedSinceDownMs = 240L,
            movedDistPx = 12f,
            moveSlopPx = 25f,
            isReleased = false,
            alreadyHoldLocked = false,
        )
        assertEquals(EmoOverlayPhysics.TouchClassification.HOLD_DRAG, steadyHoldDrag)
    }

    @Test
    fun `escape velocity darts away from finger poke and keeps corner park tucked cleanly`() {
        val bounds = EmoOverlayPhysics.computeBounds(1080, 2200, 220, 60, 90, false, 0, 12f)
        val (vx, vy) = EmoOverlayPhysics.computeEscapeVelocity(
            emoCenterX = 500f,
            emoCenterY = 900f,
            touchRawX = 420f,
            touchRawY = 900f,
            bounds = bounds,
            dashSpeedPx = 1200f,
            dodgeAngleRad = 0.25f,
        )
        assertTrue("Expected EMO touched from left to dash rightward", vx > 400f)
        assertTrue(hypot(vx, vy) > 1000f)

        val (parkX, parkY) = EmoOverlayPhysics.computeParkCorner(bounds)
        assertEquals(bounds.minX, parkX, 0.01f)
        assertEquals(bounds.minY, parkY, 0.01f)
    }

    @Test
    fun `package classifier and video surface detector trigger corner parking appropriately`() {
        assertEquals(ForegroundAppCategory.VIDEO_MEDIA, OverlayEnvironmentMonitor.classifyPackage("com.google.android.youtube"))
        assertEquals(ForegroundAppCategory.MUSIC_AUDIO, OverlayEnvironmentMonitor.classifyPackage("com.google.android.apps.youtube.music"))
        assertEquals(ForegroundAppCategory.MUSIC_AUDIO, OverlayEnvironmentMonitor.classifyPackage("com.spotify.music"))
        assertEquals(ForegroundAppCategory.CHAT_SOCIAL, OverlayEnvironmentMonitor.classifyPackage("com.whatsapp"))
        assertEquals(ForegroundAppCategory.GAME, OverlayEnvironmentMonitor.classifyPackage("com.dts.freefireth"))

        val (hasVideo, isFullscreen) = OverlayEnvironmentMonitor.detectVideoSurfaceFromNodes(
            nodes = listOf(
                OverlayNodeSignal(
                    className = "android.view.SurfaceView",
                    viewId = "com.example:id/player_view",
                    isVisible = true,
                    left = 0,
                    top = 0,
                    right = 1080,
                    bottom = 1920,
                )
            ),
            screenW = 1080,
            screenH = 2200,
        )
        assertTrue(hasVideo)
        assertTrue(isFullscreen)

        val videoEnv = OverlayEnvironmentState(hasVideoSurface = true)
        assertTrue(videoEnv.shouldParkInCorner)

        val landscapeAudioEnv = OverlayEnvironmentState(isLandscape = true, isAudioPlaybackActive = true)
        assertTrue(landscapeAudioEnv.shouldParkInCorner)

        val chatEnv = OverlayEnvironmentState(appCategory = ForegroundAppCategory.CHAT_SOCIAL, hasVideoSurface = false)
        assertFalse(chatEnv.shouldParkInCorner)
    }

    @Test
    fun `brain handles chase poke streak, steady hold comfort, media corner park, and rate-limited app reactions`() {
        var now = 30_000L
        val brain = RobotBrain(
            nowMs = { now },
            hourProvider = { 15 },
            randUnit = { 0.1f },
        )
        brain.autoPropsEnabled = true

        // 1. Rapid chase pokes escalate playful mischief streak
        brain.handle(RobotEvent.ChasePoke)
        assertEquals(1, brain.chaseStreak)
        assertEquals(FaceId.SHOCKED, brain.mood)

        now += 1_200L
        brain.handle(RobotEvent.ChasePoke)
        assertEquals(2, brain.chaseStreak)
        assertEquals(FaceId.GIGGLE, brain.mood)

        now += 1_200L
        brain.handle(RobotEvent.ChasePoke)
        assertEquals(3, brain.chaseStreak)
        assertEquals(FaceId.MISCHIEF, brain.mood)

        // 2. Steady hold calms EMO and resets chase streak
        now += 500L
        brain.handle(RobotEvent.GrabHold)
        assertEquals(0, brain.chaseStreak)
        assertEquals(FaceId.UWU, brain.mood)

        // 3. Music app cues DJ Headphones automatically, with rate limiting against rapid switching
        now += 10_000L
        brain.handle(RobotEvent.ForegroundAppChanged(ForegroundAppCategory.MUSIC_AUDIO, "com.spotify.music"))
        assertEquals(FaceId.DJ_VIBE, brain.mood)
        assertEquals(EmoProp.HEADPHONES, brain.effectiveProp(now))
        assertEquals(PropSource.AUTO_BRAIN, brain.propSource)

        // Immediate switch (< 9s) updates currentAppCategory but doesn't thrash reaction
        now += 1_500L
        brain.handle(RobotEvent.ForegroundAppChanged(ForegroundAppCategory.CHAT_SOCIAL, "com.whatsapp"))
        assertEquals(ForegroundAppCategory.CHAT_SOCIAL, brain.currentAppCategory)
        assertNotEquals(FaceId.SMILE, brain.mood)

        // 4. MediaParking switches brain into calm edge resting & suppresses loud auto props
        now += 2_000L
        brain.handle(RobotEvent.MediaParking)
        assertTrue(brain.isEdgeParked)
        assertEquals(FaceId.CALM, brain.mood)
        assertEquals(EmoProp.NONE, brain.effectiveProp(now))
    }
}
