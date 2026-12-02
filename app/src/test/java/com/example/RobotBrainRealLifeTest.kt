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
    fun `all 4 EmoForms have unique themeIds and cycle cleanly`() {
        assertEquals(4, EmoForm.entries.size)
        val themeIds = EmoForm.entries.map { it.themeId }.toSet()
        assertEquals(4, themeIds.size)

        var cur = EmoForm.PURPLE_BODY
        val visited = mutableListOf<EmoForm>()
        repeat(4) {
            visited += cur
            cur = cur.next()
        }
        assertEquals(listOf(EmoForm.PURPLE_BODY, EmoForm.BLUE_BODY, EmoForm.OLD_FACE, EmoForm.SLIME_V4), visited)
        assertEquals(EmoForm.PURPLE_BODY, cur)
        assertNotEquals(EmoForm.BLUE_BODY, EmoForm.SLIME_V4)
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
