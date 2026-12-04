package com.example

import com.banglakeys.app.robot.AbilityTriggerResult
import com.banglakeys.app.robot.EmoBodyState
import com.banglakeys.app.robot.EmoBrainHub
import com.banglakeys.app.robot.EmoForm
import com.banglakeys.app.robot.EmoPersonality
import com.banglakeys.app.robot.FaceId
import com.banglakeys.app.robot.RobotBodyMotionEngine
import com.banglakeys.app.robot.RobotBodyMove
import com.banglakeys.app.robot.RobotBrain
import com.banglakeys.app.robot.RobotEvent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EmoSixCharactersUpgradeTest {

    private val sixForms = listOf(
        EmoForm.GHOSTIE_PUFF,
        EmoForm.CLOUDIE_SKY,
        EmoForm.ZUKI_FOX,
        EmoForm.SLIME_V4,
        EmoForm.NUMI_ORB,
        EmoForm.EVE_PEARL,
    )

    @Before
    fun setUp() {
        EmoBrainHub.resetMemory()
    }

    @After
    fun tearDown() {
        EmoBrainHub.resetMemory()
    }

    @Test
    fun allSixCharactersHaveDistinctPersonalitiesAbilitiesAndPhysics() {
        val abilityIds = sixForms.map { it.ability.id }.toSet()
        assertEquals(6, abilityIds.size)

        val signatures = sixForms.map { it.personality.signatureMove }.toSet()
        assertTrue("Expected varied signature moves", signatures.size >= 5)

        sixForms.forEach { form ->
            val ab = form.ability
            assertTrue(ab.title(false).isNotBlank())
            assertTrue(ab.title(true).isNotBlank())
            assertTrue(ab.typingPerk(false).isNotBlank())
            assertTrue(ab.typingPerk(true).isNotBlank())
            assertTrue(ab.overlayPower(false).isNotBlank())
            assertTrue(ab.overlayPower(true).isNotBlank())
            assertTrue(ab.moodBuff(false).isNotBlank())
            assertTrue(ab.moodBuff(true).isNotBlank())
        }

        // Slime must be extra bouncy/elastic, Ghostie must phase translucently
        assertTrue(EmoForm.SLIME_V4.personality.elasticityMult >= 1.4f)
        assertTrue(EmoForm.SLIME_V4.personality.overlayPhysics.restitution >= 0.90f)
        assertTrue(EmoForm.GHOSTIE_PUFF.personality.overlayPhysics.phaseAlphaMin < 0.95f)
        assertTrue(EmoForm.ZUKI_FOX.personality.overlayPhysics.cruiseSpeedMult > 1.2f)
    }

    @Test
    fun ghostieSoothingMistClearsCryingAndCalmsBackspaceBursts() {
        var now = 10_000L
        val brain = RobotBrain(nowMs = { now })
        brain.personality = EmoPersonality.COZY_GHOSTIE

        brain.handle(RobotEvent.Dropped)
        assertTrue(brain.isCrying)
        val bondBefore = brain.needs.bond

        brain.applyCharacterAbility(EmoForm.GHOSTIE_PUFF, now)
        assertFalse(brain.isCrying)
        assertEquals(bondBefore + 7, brain.needs.bond)

        brain.handle(RobotEvent.BackspaceBurst)
        assertNotEquals(FaceId.GRUMPY, brain.mood)
        assertNotEquals(FaceId.ANGRY, brain.mood)
    }

    @Test
    fun numiStardustWishActivatesStarlightFocusAndSlowsNeedsDecay() {
        var now = 20_000L
        val brainFocused = RobotBrain(nowMs = { now })
        brainFocused.personality = EmoPersonality.COSMIC_NUMI
        brainFocused.needs.energy = 80
        brainFocused.needs.funLevel = 80
        brainFocused.applyCharacterAbility(EmoForm.NUMI_ORB, now)
        assertTrue(brainFocused.isStarlightFocusActive(now))
        val startFun = brainFocused.needs.funLevel

        val brainNormal = RobotBrain(nowMs = { now })
        brainNormal.personality = EmoPersonality.DREAMY_PURPLE
        brainNormal.needs.funLevel = startFun

        now += 65_000L
        brainFocused.tick()
        brainNormal.tick()

        assertTrue(
            "Starlight focus should preserve fun longer than normal decay",
            brainFocused.needs.funLevel >= brainNormal.needs.funLevel,
        )
    }

    @Test
    fun characterAbilityTriggerAppliesBuffsAndEnforcesCooldownInBrainHub() {
        val t0 = 50_000L
        val beforeFun = EmoBrainHub.brain.needs.funLevel
        val beforeCuriosity = EmoBrainHub.brain.curiosity

        val first = EmoBrainHub.triggerCharacterAbility(EmoForm.ZUKI_FOX, t0)
        assertTrue(first is AbilityTriggerResult.Triggered)
        assertEquals(EmoForm.ZUKI_FOX, EmoBrainHub.activeAbilityForm)
        assertTrue(EmoBrainHub.activeAbilityFactor(EmoForm.ZUKI_FOX, t0 + 500L) > 0.5f)
        assertEquals(0f, EmoBrainHub.activeAbilityFactor(EmoForm.CLOUDIE_SKY, t0 + 500L), 0.001f)
        assertTrue(EmoBrainHub.brain.needs.funLevel > beforeFun)
        assertTrue(EmoBrainHub.brain.curiosity > beforeCuriosity)

        val second = EmoBrainHub.triggerCharacterAbility(EmoForm.ZUKI_FOX, t0 + 1_000L)
        assertTrue(second is AbilityTriggerResult.OnCooldown)
        assertTrue((second as AbilityTriggerResult.OnCooldown).remainingMs > 0L)

        // Ability expires smoothly after ABILITY_DURATION_MS
        assertEquals(
            0f,
            EmoBrainHub.activeAbilityFactor(EmoForm.ZUKI_FOX, t0 + EmoBrainHub.ABILITY_DURATION_MS + 10L),
            0.001f,
        )

        // Cooldown expires after ABILITY_COOLDOWN_MS
        val afterCooldown = EmoBrainHub.triggerCharacterAbility(
            EmoForm.EVE_PEARL,
            t0 + EmoBrainHub.ABILITY_COOLDOWN_MS + 50L,
        )
        assertTrue(afterCooldown is AbilityTriggerResult.Triggered)
    }

    @Test
    fun samplePoseAndResolveKeyboardMoveDifferentiatesCharacterMotion() {
        val now = 123_456L
        val ghostPose = RobotBodyMotionEngine.samplePose(
            move = RobotBodyMove.SHY_PEEK,
            nowMs = now,
            personality = EmoPersonality.COZY_GHOSTIE,
            abilityGlow = 1f,
        )
        assertTrue("Ghostie should phase alpha below 1.0", ghostPose.phaseAlpha < 1f)
        assertEquals(1f, ghostPose.abilityGlow, 0.001f)

        val slimePose = RobotBodyMotionEngine.samplePose(
            move = RobotBodyMove.JUMP_WAVE,
            nowMs = now,
            tapHopElapsedMs = 80L,
            personality = EmoPersonality.BOUNCY_SLIME,
            abilityGlow = 1f,
        )
        val evePose = RobotBodyMotionEngine.samplePose(
            move = RobotBodyMove.JUMP_WAVE,
            nowMs = now,
            tapHopElapsedMs = 80L,
            personality = EmoPersonality.FUTURISTIC_EVE,
            abilityGlow = 1f,
        )
        assertTrue(
            "Slime bounce squash/stretch should differ from Eve",
            slimePose.squashY != evePose.squashY || slimePose.squashX != evePose.squashX,
        )

        val brain = RobotBrain(nowMs = { now })
        brain.personality = EmoPersonality.PLAYFUL_ZUKI
        val zukiComboMove = RobotBodyMotionEngine.resolveKeyboardMove(
            brain = brain,
            body = EmoBodyState(),
            nowMs = now,
            lastInteractionMs = now,
            isVoiceListening = false,
            messageSentAtMs = -10_000L,
            celebrationAtMs = -10_000L,
            typingCombo = EmoPersonality.PLAYFUL_ZUKI.comboThreshold,
        )
        assertEquals(EmoPersonality.PLAYFUL_ZUKI.signatureMove, zukiComboMove)
    }
}
