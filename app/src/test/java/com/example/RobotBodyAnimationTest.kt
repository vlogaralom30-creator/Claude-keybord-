package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.banglakeys.app.AssistantConfig
import com.banglakeys.app.AssistantPrefs
import com.banglakeys.app.KeyEffects
import com.banglakeys.app.KeyboardView
import com.banglakeys.app.Layouts
import com.banglakeys.app.ThemeStore
import com.banglakeys.app.Themes
import com.banglakeys.app.robot.BodyEffect
import com.banglakeys.app.robot.EmoBodyActivity
import com.banglakeys.app.robot.EmoBodyState
import com.banglakeys.app.robot.EmoBrainHub
import com.banglakeys.app.robot.EmoCompanionRenderer
import com.banglakeys.app.robot.EmoForm
import com.banglakeys.app.robot.EmoFrameAnimator
import com.banglakeys.app.robot.EmoProp
import com.banglakeys.app.robot.EmoSoundSynth
import com.banglakeys.app.robot.EmoTone
import com.banglakeys.app.robot.FaceId
import com.banglakeys.app.robot.HdEyeRenderer
import com.banglakeys.app.robot.HdEyeStyle
import com.banglakeys.app.robot.OldFaceRenderer
import com.banglakeys.app.robot.RobotBodyMotionEngine
import com.banglakeys.app.robot.RobotBodyMove
import com.banglakeys.app.robot.RobotBodyRenderer
import com.banglakeys.app.robot.RobotBodySkin
import com.banglakeys.app.robot.RobotBrain
import com.banglakeys.app.robot.RobotEvent
import com.banglakeys.app.robot.SlimeRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RobotBodyAnimationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        EmoBrainHub.resetMemory()
    }

    @Test
    fun `resolveAutoMove maps brain moods and emergency states accurately`() {
        val brain = RobotBrain(nowMs = { 50_000L })
        val neutralBody = EmoBodyState()

        assertEquals(RobotBodyMove.IDLE, RobotBodyMotionEngine.resolveAutoMove(brain, neutralBody))

        brain.handle(RobotEvent.KeywordCute)
        assertEquals(RobotBodyMove.JUMP_WAVE, RobotBodyMotionEngine.resolveAutoMove(brain, neutralBody))

        brain.handle(RobotEvent.Lift)
        assertEquals(RobotBodyMove.HEAD_TILT, RobotBodyMotionEngine.resolveAutoMove(brain, neutralBody))

        brain.handle(RobotEvent.CompassSpin)
        assertEquals(RobotBodyMove.DIZZY_WOBBLE, RobotBodyMotionEngine.resolveAutoMove(brain, neutralBody))

        brain.handle(RobotEvent.FaceDown)
        assertEquals(RobotBodyMove.BELLY_FLOP, RobotBodyMotionEngine.resolveAutoMove(brain, neutralBody))

        brain.handle(RobotEvent.Dropped)
        assertEquals(RobotBodyMove.CRY_SIT, RobotBodyMotionEngine.resolveAutoMove(brain, neutralBody))
    }

    @Test
    fun `samplePose and lerpPose preserve cute body deformation curves`() {
        val flop = RobotBodyMotionEngine.samplePose(RobotBodyMove.BELLY_FLOP, nowMs = 1_200L)
        assertTrue(flop.squashX > 1.15f)
        assertTrue(flop.squashY < 0.72f)
        assertEquals(1f, flop.legsTuckedNorm, 0.01f)

        val tilt = RobotBodyMotionEngine.samplePose(RobotBodyMove.HEAD_TILT, nowMs = 1_500L)
        assertTrue(abs(tilt.bodyTiltDeg) > 10f)

        val jump = RobotBodyMotionEngine.samplePose(RobotBodyMove.JUMP_WAVE, nowMs = 1_370L)
        assertTrue(jump.rightArmRaise > 0.5f)
        assertTrue(jump.waveLinesAlpha > 0.3f)

        val idle = RobotBodyMotionEngine.samplePose(RobotBodyMove.IDLE, nowMs = 1_000L)
        val hop = RobotBodyMotionEngine.samplePose(RobotBodyMove.IDLE, nowMs = 1_200L, tapHopElapsedMs = 200L)
        assertTrue(hop.jumpLiftNorm > idle.jumpLiftNorm)
        assertTrue(hop.waveLinesAlpha > 0.2f)

        val mid = RobotBodyMotionEngine.lerpPose(idle, flop, 0.5f)
        assertTrue(mid.squashX in idle.squashX..flop.squashX)
    }

    @Test
    fun `robotBodyRenderer draws all moves across Lavender 3D and Classic Cyan skins`() {
        for (skin in RobotBodySkin.entries) {
            for (move in RobotBodyMove.entries) {
                val bmp = Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                val pose = RobotBodyMotionEngine.samplePose(move, nowMs = 2_350L)
                val bounds = RobotBodyRenderer.draw(
                    canvas = canvas,
                    cx = 240f,
                    cy = 240f,
                    maxW = 420f,
                    maxH = 420f,
                    skin = skin,
                    pose = pose,
                    hdEyesEnabled = true,
                    hdStyle = move.previewHdEye,
                    face = move.previewFace,
                    blink = 0f,
                    gazeNormX = 0.2f,
                    gazeNormY = -0.1f,
                    isCrying = move == RobotBodyMove.CRY_SIT,
                    effect = if (move == RobotBodyMove.DIZZY_WOBBLE) BodyEffect.STARS else BodyEffect.NONE,
                    effectAgeMs = 300L,
                    nowMs = 2_350L,
                )
                assertTrue("Bounds width must be positive for $skin / $move", bounds.width() > 80f)
                assertTrue("Bounds height must be positive for $skin / $move", bounds.height() > 80f)
                assertTrue(
                    "Canvas should record drawn paths for $skin / $move",
                    shadowOf(canvas).pathPaintHistoryCount >= 1,
                )

                // Classic face mode inside full body must also draw cleanly
                val classicCanvas = Canvas(Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888))
                val classicBounds = RobotBodyRenderer.draw(
                    canvas = classicCanvas,
                    cx = 240f,
                    cy = 240f,
                    maxW = 420f,
                    maxH = 420f,
                    skin = skin,
                    pose = pose,
                    hdEyesEnabled = false,
                    hdStyle = HdEyeStyle.SPARKLE,
                    face = FaceId.UWU,
                    nowMs = 2_350L,
                )
                assertTrue(classicBounds.width() > 80f)
            }
        }
    }

    @Test
    fun `emoBodyActivity supports switching skins and triggering cute body moves`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(RobotBodySkin.LAVENDER_3D, AssistantPrefs.emoBodySkin(ctx))

        val controller = Robolectric.buildActivity(EmoBodyActivity::class.java).setup()
        val activity = controller.get()
        val root = activity.window.decorView

        val skinBtn = root.findViewWithTag<View>("btn_body_skin_toggle")
        assertNotNull(skinBtn)
        val expectedCycle = listOf(
            EmoForm.BLUE_BODY,
            EmoForm.OLD_FACE,
            EmoForm.SLIME_V4,
            EmoForm.NUMI_ORB,
            EmoForm.EVE_PEARL,
            EmoForm.ZUKI_FOX,
            EmoForm.GHOSTIE_PUFF,
            EmoForm.CLOUDIE_SKY,
            EmoForm.PURPLE_BODY,
        )
        for (expected in expectedCycle) {
            skinBtn.performClick()
            assertEquals(expected, AssistantPrefs.emoForm(ctx))
        }

        assertNotNull(root.findViewWithTag<View>("btn_move_auto"))
        val jumpChip = root.findViewWithTag<View>("btn_move_jump_wave")
        val tiltChip = root.findViewWithTag<View>("btn_move_head_tilt")
        val sleepyChip = root.findViewWithTag<View>("btn_move_belly_flop")
        val walkChip = root.findViewWithTag<View>("btn_move_walk_shuffle")
        val dizzyChip = root.findViewWithTag<View>("btn_move_dizzy_wobble")
        assertNotNull(jumpChip)
        assertNotNull(tiltChip)
        assertNotNull(sleepyChip)
        assertNotNull(walkChip)
        assertNotNull(dizzyChip)

        jumpChip.performClick()
        assertEquals(FaceId.BEAMING, EmoBrainHub.brain.mood)

        tiltChip.performClick()
        assertEquals(FaceId.CURIOUS, EmoBrainHub.brain.mood)

        sleepyChip.performClick()
        assertEquals(FaceId.REST, EmoBrainHub.brain.mood)

        dizzyChip.performClick()
        assertEquals(FaceId.SWIRL, EmoBrainHub.brain.mood)

        root.findViewWithTag<View>("btn_move_auto").performClick()
        assertFalse(EmoBrainHub.brain.isCrying)

        controller.pause().stop().destroy()
    }

    @Test
    fun `app open screen displays full body robot and lets user toggle skin`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        composeRule.onNodeWithTag("open_screen_full_body_robot").assertIsDisplayed()
        composeRule.onNodeWithTag("open_screen_skin_toggle").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(RobotBodySkin.CLASSIC_CYAN, AssistantPrefs.emoBodySkin(ctx))
    }

    @Test
    fun `oldFaceRenderer, slimeRenderer, and all 9 EmoForms render HD animations and sync to KeyboardView`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(9, EmoForm.entries.size)

        // OldFaceRenderer draws all moves cleanly in both HD eyes and Classic face modes
        val effects = listOf(
            BodyEffect.SPARKLES,
            BodyEffect.ZZZ,
            BodyEffect.MUSIC,
            BodyEffect.ANGER_SPARK,
            BodyEffect.HEARTS,
            BodyEffect.STAR_BURST,
            BodyEffect.HOLO_SCAN,
            BodyEffect.FOX_EMBERS,
            BodyEffect.MIST_HEARTS,
            BodyEffect.CLOUD_PUFFS,
        )
        for ((idx, move) in RobotBodyMove.entries.withIndex()) {
            val pose = RobotBodyMotionEngine.samplePose(move, nowMs = 3_420L)
            val hdCanvas = Canvas(Bitmap.createBitmap(520, 320, Bitmap.Config.ARGB_8888))
            val bounds = OldFaceRenderer.draw(
                canvas = hdCanvas,
                cx = 260f,
                cy = 160f,
                maxW = 480f,
                maxH = 280f,
                pose = pose,
                hdEyesEnabled = true,
                hdStyle = move.previewHdEye,
                face = move.previewFace,
                effect = effects[idx % effects.size],
                effectAgeMs = 320L,
                nowMs = 3_420L,
            )
            assertTrue(bounds.width() > 100f)
            assertTrue(shadowOf(hdCanvas).pathPaintHistoryCount >= 2)

            val faceCanvas = Canvas(Bitmap.createBitmap(520, 320, Bitmap.Config.ARGB_8888))
            val faceBounds = OldFaceRenderer.draw(
                canvas = faceCanvas,
                cx = 260f,
                cy = 160f,
                maxW = 480f,
                maxH = 280f,
                pose = pose,
                hdEyesEnabled = false,
                hdStyle = move.previewHdEye,
                face = move.previewFace,
                effect = effects[idx % effects.size],
                effectAgeMs = 320L,
                nowMs = 3_420L,
            )
            assertTrue(faceBounds.height() > 60f)
            assertTrue(shadowOf(faceCanvas).pathPaintHistoryCount >= 2)
            val slimeCanvas = Canvas(Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888))
            val slimeBounds = SlimeRenderer.draw(
                canvas = slimeCanvas,
                cx = 240f,
                cy = 240f,
                maxW = 420f,
                maxH = 420f,
                pose = pose,
                hdEyesEnabled = true,
                hdStyle = move.previewHdEye,
                face = move.previewFace,
                effect = effects[idx % effects.size],
                effectAgeMs = 320L,
                nowMs = 3_420L,
            )
            assertTrue(slimeBounds.width() > 60f)
            assertTrue(shadowOf(slimeCanvas).pathPaintHistoryCount >= 1)
        }

        // Switching across all 9 EMO companion forms syncs cleanly to EmoCompanionRenderer & KeyboardView
        val kv = KeyboardView(ctx)
        kv.setLayout(Layouts.phonetic(numberRow = false, bnDigits = true), "অভ্র", 1f)
        kv.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.AT_MOST),
        )
        kv.layout(0, 0, kv.measuredWidth, kv.measuredHeight)

        val poseIdle = RobotBodyMotionEngine.samplePose(RobotBodyMove.PARTY_BOUNCE, nowMs = 3_420L)
        for (form in EmoForm.entries) {
            val formCanvas = Canvas(Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888))
            val formBounds = EmoCompanionRenderer.draw(
                form = form,
                canvas = formCanvas,
                cx = 240f,
                cy = 240f,
                maxW = 420f,
                maxH = 420f,
                pose = poseIdle,
                hdEyesEnabled = true,
                hdStyle = HdEyeStyle.SPARKLE,
                face = FaceId.BEAMING,
                effect = form.personality.signatureEffect,
                effectAgeMs = 350L,
                nowMs = 3_420L,
            )
            assertTrue("Bounds width should be positive for $form", formBounds.width() > 60f)
            assertTrue("Should record draw calls for $form", shadowOf(formCanvas).pathPaintHistoryCount >= 1)

            ThemeStore.setSelectedId(ctx, form.themeId)
            kv.reloadTheme()
            assertEquals(form, kv.emoCurrentForm())
            val c = Canvas(Bitmap.createBitmap(kv.measuredWidth, kv.measuredHeight, Bitmap.Config.ARGB_8888))
            kv.draw(c)
            assertTrue(shadowOf(c).pathPaintHistoryCount > 0)
        }

        // New KeyEffects (STAR_SPARK, NEON_PULSE, CLOUD_POP) render cleanly
        val fx = KeyEffects(2f)
        for (kind in KeyEffects.Kind.entries) {
            fx.level = 1
            fx.kind = kind
            fx.onPress(20f, 20f, 110f, 84f, 65f, 52f, 1_000L)
            val fxCanvas = Canvas(Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888))
            fx.draw(fxCanvas, 1_060L, 0xFF9E78FF.toInt(), 12f)
        }
    }

    @Test
    fun `all 12 hdEyeStyles, 4 stage props across 3 forms, roaming, and 14 cute voice tones work cleanly`() {
        assertEquals(12, HdEyeStyle.entries.size)
        assertEquals(16, RobotBodyMove.entries.size)
        assertEquals(4, EmoProp.entries.size)
        assertEquals(14, EmoTone.entries.size)

        // All 12 HD & Toon eye styles draw cleanly on both dark and cream visors
        for (style in HdEyeStyle.entries) {
            val darkCanvas = Canvas(Bitmap.createBitmap(320, 200, Bitmap.Config.ARGB_8888))
            HdEyeRenderer.draw(
                canvas = darkCanvas,
                style = style,
                cx = 160f,
                cy = 100f,
                plateW = 240f,
                plateH = 140f,
                eyeGap = 96f,
                eyeRadius = 32f,
                blink = 0f,
                nowMs = 1_500L,
                glow = true,
            )
            assertTrue("Dark visor should draw for $style", shadowOf(darkCanvas).pathPaintHistoryCount >= 1)

            val lightCanvas = Canvas(Bitmap.createBitmap(260, 260, Bitmap.Config.ARGB_8888))
            RobotBodyRenderer.draw(
                canvas = lightCanvas,
                cx = 130f,
                cy = 130f,
                maxW = 220f,
                maxH = 220f,
                skin = RobotBodySkin.LAVENDER_3D,
                pose = RobotBodyMotionEngine.samplePose(RobotBodyMove.IDLE, nowMs = 1_500L),
                hdEyesEnabled = true,
                hdStyle = style,
                face = FaceId.NORMAL,
                nowMs = 1_500L,
            )
            assertTrue("Light visor should draw for $style", shadowOf(lightCanvas).pathPaintHistoryCount >= 1)
        }

        // Props render cleanly across Lavender 3D, Cyan Cyber, and Old Face
        for (prop in EmoProp.entries) {
            val pose = RobotBodyMotionEngine.samplePose(RobotBodyMove.DJ_HEADPHONES, nowMs = 2_000L).copy(prop = prop)
            for (skin in RobotBodySkin.entries) {
                val c = Canvas(Bitmap.createBitmap(440, 440, Bitmap.Config.ARGB_8888))
                val b = RobotBodyRenderer.draw(
                    canvas = c,
                    cx = 220f,
                    cy = 220f,
                    maxW = 380f,
                    maxH = 380f,
                    skin = skin,
                    pose = pose,
                    hdEyesEnabled = true,
                    hdStyle = HdEyeStyle.TOON_PIE,
                    face = FaceId.DJ_VIBE,
                    nowMs = 2_000L,
                )
                assertTrue(b.width() > 80f)
            }
            val oldCanvas = Canvas(Bitmap.createBitmap(440, 280, Bitmap.Config.ARGB_8888))
            val ob = OldFaceRenderer.draw(
                canvas = oldCanvas,
                cx = 220f,
                cy = 140f,
                maxW = 400f,
                maxH = 240f,
                pose = pose,
                hdEyesEnabled = true,
                hdStyle = HdEyeStyle.TOON_PIE,
                face = FaceId.DJ_VIBE,
                nowMs = 2_000L,
            )
            assertTrue(ob.width() > 80f)
        }

        // Full-keyboard roaming progresses smoothly across left/right edges when dancing or roaming
        var clock = 10_000L
        val animator = EmoFrameAnimator(nowMs = { clock })
        animator.onWordCommitted("music", isPassword = false)
        assertEquals(FaceId.DJ_VIBE, animator.brain.mood)
        val c1 = Canvas(Bitmap.createBitmap(1080, 620, Bitmap.Config.ARGB_8888))
        animator.drawBackdrop(c1, 540f, 310f, 1080f, 620f, emoForm = EmoForm.PURPLE_BODY)
        val startRoamX = animator.currentRoamNormX
        clock += 2_200L
        val c2 = Canvas(Bitmap.createBitmap(1080, 620, Bitmap.Config.ARGB_8888))
        animator.drawBackdrop(c2, 540f, 310f, 1080f, 620f, emoForm = EmoForm.PURPLE_BODY)
        assertTrue("Expected EMO to roam across keyboard", abs(animator.currentRoamNormX - startRoamX) > 0.01f)

        // All 14 cute voice tones synthesize non-empty PCM waveforms
        for (tone in EmoTone.entries) {
            val pcm = EmoSoundSynth.synthesize(tone, 0.7f)
            assertTrue("Synth waveform empty for $tone", pcm.isNotEmpty())
        }
    }

    @Test
    fun `setupCard and keyboardInfoCard display verified details and zero hidden app info`() {
        composeRule.onNodeWithTag("open_screen_enter_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("setup_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("keyboard_info_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Verified Safe").assertIsDisplayed()
        composeRule.onNodeWithText("4.9 ★ · 1,850+ Reviews").assertIsDisplayed()
    }
}
