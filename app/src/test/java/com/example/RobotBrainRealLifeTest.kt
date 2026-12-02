package com.example

import com.banglakeys.app.robot.EmoForm
import com.banglakeys.app.robot.EmoLifeActivity
import com.banglakeys.app.robot.EmoProp
import com.banglakeys.app.robot.PropSource
import com.banglakeys.app.robot.RobotBrain
import com.banglakeys.app.robot.RobotEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM tests for the upgraded Real-Life Autonomous Brain:
 * - Self-play prop sessions (Headphones / Guitar / Mic) + auto expiry
 * - User-pinned prop precedence over Brain auto props
 * - Circadian time-of-day mood & activity rhythm
 * - Autonomous full-screen roaming urge & consumption
 * - All 4 EMO theme forms & unique IDs
 */
class RobotBrainRealLifeTest {

    @Test
    fun `brain equips autonomous props over idle life cycles when autoPropsEnabled is true`() {
        var now = 50_000L
        val hour = 21
        val brain = RobotBrain(
            nowMs = { now },
            hourProvider = { hour },
            randUnit = { 0.05f },
        )
        brain.autoPropsEnabled = true
        brain.autoRoamEnabled = false

        var sawAutoProp = false
        repeat(10) {
            now += 9_500L
            brain.tick()
            if (brain.effectiveProp(now) != EmoProp.NONE) {
                sawAutoProp = true
                assertEquals(PropSource.AUTO_BRAIN, brain.propSource)
                assertTrue(
                    brain.lifeActivity in setOf(
                        EmoLifeActivity.HEADPHONE_VIBING,
                        EmoLifeActivity.GUITAR_JAMMING,
                        EmoLifeActivity.KARAOKE_SINGING,
                    )
                )
                return@repeat
            }
        }
        assertTrue("Expected brain to autonomously pick up a prop during idle rhythm", sawAutoProp)

        // Advance past auto prop expiry -> prop session clears cleanly
        now += 40_000L
        brain.tick()
        assertEquals(EmoProp.NONE, brain.effectiveProp(now))
    }

    @Test
    fun `user pinned prop overrides brain auto prop until cleared`() {
        var now = 10_000L
        val brain = RobotBrain(
            nowMs = { now },
            hourProvider = { 15 },
            randUnit = { 0.05f },
        )

        brain.pinPropByUser(EmoProp.GUITAR)
        assertEquals(EmoProp.GUITAR, brain.effectiveProp(now))
        assertEquals(PropSource.USER_PINNED, brain.propSource)
        assertEquals(EmoLifeActivity.GUITAR_JAMMING, brain.lifeActivity)

        // Even across ticks, user pin stays respected
        now += 15_000L
        brain.tick()
        assertEquals(EmoProp.GUITAR, brain.effectiveProp(now))
        assertEquals(PropSource.USER_PINNED, brain.propSource)

        brain.clearUserPinnedProp()
        assertEquals(PropSource.NONE, brain.propSource)
    }

    @Test
    fun `restless curious brain triggers roam outside urge when autoRoamEnabled is true`() {
        var now = 20_000L
        val brain = RobotBrain(
            nowMs = { now },
            hourProvider = { 14 },
            randUnit = { 0.05f },
        )
        brain.autoRoamEnabled = true
        brain.autoPropsEnabled = false
        assertFalse(brain.wantsRoamOutside)

        var ticks = 0
        while (ticks < 20 && !brain.wantsRoamOutside) {
            now += 4_500L
            brain.tick()
            ticks++
        }
        assertTrue("Expected high restlessness to trigger autonomous screen roam urge", brain.wantsRoamOutside)
        assertEquals(EmoLifeActivity.ROAMING_OUTSIDE, brain.lifeActivity)
        assertTrue(brain.consumeRoamUrge())
        assertFalse("Roam urge should reset after consumption", brain.consumeRoamUrge())

        // While already roaming outside, another urge should not fire
        brain.setRoamingOutside(true)
        assertEquals(EmoLifeActivity.ROAMING_OUTSIDE, brain.lifeActivity)
        repeat(6) {
            now += 9_000L
            brain.tick()
        }
        assertFalse(brain.wantsRoamOutside)
    }

    @Test
    fun `all 9 EmoForms have unique themeIds, distinct personalities, and cycle cleanly`() {
        assertEquals(9, EmoForm.entries.size)
        val themeIds = EmoForm.entries.map { it.themeId }.toSet()
        assertEquals(9, themeIds.size)
        val personalities = EmoForm.entries.map { it.personality }.toSet()
        assertEquals(9, personalities.size)

        var cur = EmoForm.PURPLE_BODY
        val visited = mutableListOf<EmoForm>()
        repeat(9) {
            visited += cur
            cur = cur.next()
        }
        assertEquals(
            listOf(
                EmoForm.PURPLE_BODY,
                EmoForm.BLUE_BODY,
                EmoForm.OLD_FACE,
                EmoForm.SLIME_V4,
                EmoForm.NUMI_ORB,
                EmoForm.EVE_PEARL,
                EmoForm.ZUKI_FOX,
                EmoForm.GHOSTIE_PUFF,
                EmoForm.CLOUDIE_SKY,
            ),
            visited,
        )
        assertEquals(EmoForm.PURPLE_BODY, cur)
        assertNotEquals(EmoForm.ZUKI_FOX, EmoForm.CLOUDIE_SKY)
    }

    @Test
    fun `per-character personality shapes restlessness speed and preferred auto prop`() {
        var zukiClock = 100_000L
        val zukiBrain = RobotBrain(
            nowMs = { zukiClock },
            hourProvider = { 19 },
            randUnit = { 0.05f },
        ).apply {
            personality = EmoForm.ZUKI_FOX.personality
            autoPropsEnabled = false
            autoRoamEnabled = false
        }

        var ghostieClock = 100_000L
        val ghostieBrain = RobotBrain(
            nowMs = { ghostieClock },
            hourProvider = { 19 },
            randUnit = { 0.05f },
        ).apply {
            personality = EmoForm.GHOSTIE_PUFF.personality
            autoPropsEnabled = false
            autoRoamEnabled = false
        }

        // Playful Zuki builds restlessness faster than Cozy Ghostie when idle
        repeat(4) {
            zukiClock += 3_100L
            ghostieClock += 3_100L
            zukiBrain.tick()
            ghostieBrain.tick()
        }
        assertTrue(
            "Expected Zuki restlessness (${zukiBrain.restlessness}) > Ghostie (${ghostieBrain.restlessness})",
            zukiBrain.restlessness > ghostieBrain.restlessness,
        )

        // With randUnit = 0.05f (< 0.42f bias), Zuki picks Guitar and Ghostie picks Mic
        zukiBrain.autoPropsEnabled = true
        repeat(6) {
            zukiClock += 8_000L
            zukiBrain.tick()
            if (zukiBrain.effectiveProp(zukiClock) != EmoProp.NONE) return@repeat
        }
        assertEquals(EmoProp.GUITAR, zukiBrain.effectiveProp(zukiClock))

        ghostieBrain.autoPropsEnabled = true
        repeat(6) {
            ghostieClock += 8_000L
            ghostieBrain.tick()
            if (ghostieBrain.effectiveProp(ghostieClock) != EmoProp.NONE) return@repeat
        }
        assertEquals(EmoProp.MIC, ghostieBrain.effectiveProp(ghostieClock))
    }

    @Test
    fun `faceDown sleeps and clears active auto prop immediately`() {
        var now = 5_000L
        val brain = RobotBrain(nowMs = { now }, hourProvider = { 23 }, randUnit = { 0.05f })
        brain.pinPropByUser(EmoProp.HEADPHONES)
        brain.handle(RobotEvent.FaceDown)
        assertTrue(brain.sleeping)
        assertEquals(EmoProp.NONE, brain.effectiveProp(now))
    }
}
