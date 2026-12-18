package com.example

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.emokeys.app.AssistantPrefs
import com.emokeys.app.ChatScreenInspector
import com.emokeys.app.EmoKeyboardCoachHub
import com.emokeys.app.GeminiConfig
import com.emokeys.app.GeminiVaultDialog
import com.emokeys.app.KeyboardView
import com.emokeys.app.Layouts
import com.emokeys.app.ScreenInspector
import com.emokeys.app.ToolDrawerStyle
import com.emokeys.app.robot.BodyTiltFilter
import com.emokeys.app.robot.BodyTouchZone
import com.emokeys.app.robot.EmoBodyActivity
import com.emokeys.app.robot.EmoBodyState
import com.emokeys.app.robot.EmoBrainHub
import com.emokeys.app.robot.FaceId
import com.emokeys.app.robot.RobotBodyMotionEngine
import com.emokeys.app.robot.RobotBodyMove
import com.emokeys.app.robot.RobotBrain
import com.emokeys.app.robot.RobotEvent
import com.emokeys.app.robot.SensorSensitivity
import com.emokeys.app.robot.StrideAndGyroDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AutoReplyRobotAndVaultUpgradeTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AssistantPrefs.setToolDrawerStyle(context, ToolDrawerStyle.TOP_BAR)
        GeminiConfig.clearAllUserKeys(context)
        EmoKeyboardCoachHub.clearAll()
        EmoBrainHub.resetMemory()
    }

    private fun measureAndDraw(kv: KeyboardView, width: Int = 1080) {
        kv.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST)
        )
        kv.layout(0, 0, kv.measuredWidth, kv.measuredHeight)
        val bmp = Bitmap.createBitmap(
            kv.measuredWidth.coerceAtLeast(1),
            kv.measuredHeight.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        kv.draw(Canvas(bmp))
    }

    private fun tap(kv: KeyboardView, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0)
        val up = MotionEvent.obtain(now, now + 20, MotionEvent.ACTION_UP, x, y, 0)
        kv.onTouchEvent(down)
        kv.onTouchEvent(up)
        down.recycle()
        up.recycle()
    }

    @Test
    fun `keyboard strip displays dedicated ON-OFF auto-reply toggle even when coach banner is active`() {
        val kv = KeyboardView(context)
        var toggleCount = 0
        kv.listener = object : KeyboardView.Listener {
            override fun onText(text: String) {}
            override fun onDelete() {}
            override fun onEnter() {}
            override fun onSpace() {}
            override fun onSpaceLongPress() {}
            override fun onSwitchLang() {}
            override fun onSymbols(mode: Int) {}
            override fun onComposingTap() {}
            override fun onFeedback() {}
            override fun onSuggestionTap(word: String) {}
            override fun onSnippet(text: String) {}
            override fun onNotepad() {}
            override fun onTranslate() {}
            override fun onVoice() {}
            override fun onAssistant() {}
            override fun onAfkToggle() { toggleCount++ }
        }
        kv.setLayout(Layouts.english(numberRow = false), "English", 1f)
        kv.setSuggestions(listOf("hello", "world", "emo"))
        measureAndDraw(kv)

        val afkRect = kv.stripAfkToggleRect()
        assertFalse("Auto-reply ON/OFF pill should be visible on strip", afkRect.isEmpty)
        tap(kv, afkRect.centerX(), afkRect.centerY())
        assertEquals(1, toggleCount)

        // Even if a coach banner appears while AFK is active, the AFK ON pill stays visible
        kv.setAfkStatus(active = true, presetLabel = "Washroom", hasError = false)
        EmoKeyboardCoachHub.reportSuccessOrReady(
            boardTitle = "READY ✓",
            banglish = "Auto-Reply active",
            bangla = "অটো-রিপ্লাই চালু",
            durationMs = 5_000L,
        )
        measureAndDraw(kv)
        val afkActiveRect = kv.stripAfkToggleRect()
        assertFalse("AFK pill must stay visible when coach banner shows", afkActiveRect.isEmpty)
        tap(kv, afkActiveRect.centerX(), afkActiveRect.centerY())
        assertEquals(2, toggleCount)

        // Drawer tile also exposes AUTO_REPLY
        kv.setToolDrawerExpanded(true, animate = false)
        measureAndDraw(kv)
        val drawerAutoReply = kv.stripQuickActionRects()[KeyboardView.QuickAction.AUTO_REPLY]
        assertNotNull(drawerAutoReply)
        tap(kv, drawerAutoReply!!.centerX(), drawerAutoReply.centerY())
        assertEquals(3, toggleCount)
    }

    @Test
    fun `chatScreenInspector classifies avatar-offset incoming bubbles accurately`() {
        val sw = 1080
        val sh = 2200
        val nodes = listOf(
            ScreenInspector.UiNodeInfo(
                id = 1,
                parentId = 0,
                className = "android.widget.EditText",
                viewId = "com.whatsapp:id/entry",
                text = "",
                hintText = "Message",
                contentDescription = "",
                left = 80, top = 1980, right = 880, bottom = 2100,
                isEditable = true, isClickable = true, isVisible = true,
            ),
            // Incoming bubble offset right by avatar (leftGap=240, rightGap=220, rightGap>=151)
            ScreenInspector.UiNodeInfo(
                id = 2,
                parentId = 0,
                className = "android.widget.TextView",
                viewId = "com.whatsapp:id/message_text",
                text = "Kemon acho ekhon?",
                hintText = "",
                contentDescription = "",
                left = 240, top = 820, right = 860, bottom = 920,
                isEditable = false, isClickable = true, isVisible = true,
            ),
            // Outgoing flush-right bubble (rightGap=50)
            ScreenInspector.UiNodeInfo(
                id = 3,
                parentId = 0,
                className = "android.widget.TextView",
                viewId = "com.whatsapp:id/message_text",
                text = "Bhalo achi",
                hintText = "",
                contentDescription = "",
                left = 540, top = 640, right = 1030, bottom = 730,
                isEditable = false, isClickable = true, isVisible = true,
            ),
        )
        val snap = ChatScreenInspector.inspect("com.whatsapp", nodes, sw, sh)
        assertTrue(snap.isOpenChatThread)
        assertEquals("Kemon acho ekhon?", snap.latestIncoming?.text)
        assertEquals(1, snap.incomingMessages.size)
    }

    @Test
    fun `strideAndGyroDetector, bodyTiltFilter calibration, and body touch zones work cleanly`() {
        val detector = StrideAndGyroDetector()
        var t = 10_000L

        assertTrue(detector.onGyroSample(1.2f, 0.4f, 0.3f, t).isEmpty())
        t += 50L
        assertTrue(detector.onGyroSample(5.0f, 3.0f, 1.0f, t).contains(StrideAndGyroDetector.Output.GyroTwist))

        t += 100L
        assertTrue(detector.onLinearAccelSample(0f, 10.2f, 0f, t).contains(StrideAndGyroDetector.Output.LinearBump))

        t += 1000L
        assertFalse(detector.onLinearAccelSample(0f, 2.4f, 0f, t).contains(StrideAndGyroDetector.Output.StepStride))
        t += 480L
        assertTrue(detector.onLinearAccelSample(0f, 2.6f, 0f, t).contains(StrideAndGyroDetector.Output.StepStride))

        // Tilt calibration zeroes current orientation
        val filter = BodyTiltFilter()
        repeat(20) { filter.update(-4.5f, 3.0f, 8.2f) }
        filter.calibrateNeutral()
        assertEquals(0f, filter.rollDeg, 0.01f)
        assertEquals(0f, filter.pitchDeg, 0.01f)

        // Brain touch zones & walking motion
        val brain = RobotBrain()
        brain.handle(RobotEvent.BodyZoneTouch(BodyTouchZone.HEAD))
        assertEquals(FaceId.JOY, brain.mood)
        brain.handle(RobotEvent.BodyZoneTouch(BodyTouchZone.BELLY))
        assertEquals(FaceId.GIGGLE, brain.mood)
        assertEquals(
            RobotBodyMove.WALK_SHUFFLE,
            RobotBodyMotionEngine.resolveAutoMove(brain.apply {
                handle(RobotEvent.FaceUp)
            }, EmoBodyState(isWalking = true))
        )
    }

    @Test
    fun `emoBodyActivity displays upgraded telemetry chips and calibration controls`() {
        val controller = Robolectric.buildActivity(EmoBodyActivity::class.java).setup()
        val activity = controller.get()
        val root = activity.window.decorView

        assertNotNull(root.findViewWithTag<TextView>("hud_gyro"))
        assertNotNull(root.findViewWithTag<TextView>("hud_steps"))
        assertNotNull(root.findViewWithTag<TextView>("hud_light"))
        assertNotNull(root.findViewWithTag<TextView>("hud_touch_zone"))
        assertNotNull(root.findViewWithTag<View>("btn_body_calibrate"))
        val sensBtn = root.findViewWithTag<View>("btn_sensor_sensitivity")
        assertNotNull(sensBtn)

        assertEquals(SensorSensitivity.BALANCED, EmoBrainHub.bodyState.sensitivity)
        sensBtn.performClick()
        assertEquals(SensorSensitivity.HYPER, EmoBrainHub.bodyState.sensitivity)

        controller.pause().stop().destroy()
    }

    @Test
    fun `upgraded GeminiVaultDialog shows live format detection badge for Gemini and BluesMinds keys`() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val dialog = GeminiVaultDialog.show(activity) {}
        val root = dialog.window!!.decorView

        val keyInput = root.findViewWithTag<EditText>("vault_key_input")
        val detectBadge = root.findViewWithTag<TextView>("vault_key_detect_badge")
        assertNotNull(detectBadge)

        keyInput.setText("sk-wcADYwZtrnQFgiLc3lFyvgd8vXMdxoUfaUKSalwbca6M0jde")
        assertTrue(detectBadge.text.toString().contains("sk-", ignoreCase = true))

        keyInput.setText("AIzaSyDummyGeminiDetectionKey123456")
        assertTrue(detectBadge.text.toString().contains("AIza", ignoreCase = true))

        dialog.dismiss()
    }
}
