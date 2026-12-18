package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.emokeys.app.AssistantPrefs
import com.emokeys.app.KeyboardView
import com.emokeys.app.Layouts
import com.emokeys.app.ToolDrawerStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ExpandableToolDrawerTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    AssistantPrefs.setToolDrawerStyle(context, ToolDrawerStyle.TOP_BAR)
    AssistantPrefs.setToolDrawerAutoClose(context, true)
  }

  private fun measureAndLayout(kv: KeyboardView, width: Int = 1080) {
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
    val up = MotionEvent.obtain(now, now + 24, MotionEvent.ACTION_UP, x, y, 0)
    kv.onTouchEvent(down)
    kv.onTouchEvent(up)
    down.recycle()
    up.recycle()
  }

  @Test
  fun `assistantPrefs persists all 4 drawer styles and cycles in order`() {
    assertEquals(ToolDrawerStyle.TOP_BAR, AssistantPrefs.toolDrawerStyle(context))
    assertEquals(ToolDrawerStyle.BOTTOM_SHEET, ToolDrawerStyle.TOP_BAR.next())
    assertEquals(ToolDrawerStyle.SIDE_RAIL, ToolDrawerStyle.BOTTOM_SHEET.next())
    assertEquals(ToolDrawerStyle.FLOATING_DECK, ToolDrawerStyle.SIDE_RAIL.next())
    assertEquals(ToolDrawerStyle.TOP_BAR, ToolDrawerStyle.FLOATING_DECK.next())

    ToolDrawerStyle.entries.forEach { style ->
      AssistantPrefs.setToolDrawerStyle(context, style)
      assertEquals(style, AssistantPrefs.toolDrawerStyle(context))
      assertEquals(style, ToolDrawerStyle.fromId(style.id))
    }
    AssistantPrefs.setToolDrawerAutoClose(context, false)
    assertFalse(AssistantPrefs.toolDrawerAutoClose(context))
  }

  @Test
  fun `collapsed main strip keeps expand toggle voice and wide suggestions`() {
    val kv = KeyboardView(context)
    kv.setLayout(Layouts.english(numberRow = false), "English", 1f)
    kv.setSuggestions(listOf("hello", "bangla", "keyboard"))
    measureAndLayout(kv)

    val toggle = kv.stripExpandToggleRect()
    assertFalse(toggle.isEmpty)
    assertTrue(toggle.left < 160f)

    val stripActions = kv.stripQuickActionRects()
    assertEquals(1, stripActions.size)
    assertNotNull(stripActions[KeyboardView.QuickAction.VOICE])

    val sugRects = kv.stripSuggestionRects()
    assertEquals(3, sugRects.size)
    // Spacious suggestions when secondary icons are tucked into the drawer
    assertTrue(sugRects.first().width() > 140f)
  }

  @Test
  fun `tapping expand toggle opens TOP_BAR above strip and shifts keys cleanly`() {
    val kv = KeyboardView(context)
    kv.setLayout(Layouts.english(numberRow = false), "English", 1f)
    measureAndLayout(kv)

    val collapsedH = kv.measuredHeight
    val collapsedStripY = kv.stripExpandToggleRect().top
    val collapsedFirstKeyTop = kv.panelBoxesForTest().first().second.top

    val toggle = kv.stripExpandToggleRect()
    tap(kv, toggle.centerX(), toggle.centerY())
    kv.setToolDrawerExpanded(true, animate = false)
    measureAndLayout(kv)

    assertTrue(kv.isToolDrawerExpanded())
    assertTrue(kv.measuredHeight > collapsedH + 70)
    assertTrue(kv.stripExpandToggleRect().top > collapsedStripY + 70f)
    assertTrue(kv.panelBoxesForTest().first().second.top > collapsedFirstKeyTop + 70f)

    val drawerBox = kv.drawerContainerRectForTest()
    assertFalse(drawerBox.isEmpty)
    assertTrue(drawerBox.bottom <= kv.stripExpandToggleRect().top + 4f)
    val drawerActions = kv.stripQuickActionRects()
    assertEquals(10, drawerActions.size)
    assertNotNull(drawerActions[KeyboardView.QuickAction.AUTO_REPLY])
    val aiThemeRect = drawerActions[KeyboardView.QuickAction.AI_THEME]
    assertNotNull(aiThemeRect)

    var aiThemeOpened = false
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
      override fun onAiThemeStudio() { aiThemeOpened = true }
    }
    tap(kv, aiThemeRect!!.centerX(), aiThemeRect.centerY())
    assertTrue(aiThemeOpened)
    assertFalse(kv.isToolDrawerExpanded())

    // Re-open then tap toggle again to collapse back to original height
    kv.setToolDrawerExpanded(true, animate = false)
    measureAndLayout(kv)
    val movedToggle = kv.stripExpandToggleRect()
    tap(kv, movedToggle.centerX(), movedToggle.centerY())
    kv.setToolDrawerExpanded(false, animate = false)
    measureAndLayout(kv)

    assertFalse(kv.isToolDrawerExpanded())
    assertEquals(collapsedH, kv.measuredHeight)
  }

  @Test
  fun `SIDE_RAIL slides vertical rail along left edge and shifts keys right without height jump`() {
    val kv = KeyboardView(context)
    kv.setToolDrawerStyle(ToolDrawerStyle.SIDE_RAIL)
    kv.setLayout(Layouts.english(numberRow = false), "English", 1f)
    measureAndLayout(kv)

    val baseH = kv.measuredHeight
    val baseFirstKeyLeft = kv.panelBoxesForTest().first().second.left

    kv.setToolDrawerExpanded(true, animate = false)
    measureAndLayout(kv)

    assertEquals(baseH, kv.measuredHeight)
    val railRect = kv.drawerContainerRectForTest()
    assertFalse(railRect.isEmpty)
    assertTrue(railRect.left < 20f)
    assertTrue(railRect.height() > baseH * 0.7f)

    val shiftedFirstKeyLeft = kv.panelBoxesForTest().first().second.left
    assertTrue(shiftedFirstKeyLeft > baseFirstKeyLeft + 100f)
    assertTrue(shiftedFirstKeyLeft >= railRect.right - 2f)

    // Typing key works smoothly alongside SIDE_RAIL without force-closing rail
    var typed = ""
    kv.listener = object : KeyboardView.Listener {
      override fun onText(text: String) { typed += text }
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
    }
    val keyRect = kv.panelBoxesForTest().first().second
    tap(kv, keyRect.centerX(), keyRect.centerY())
    assertEquals(1, typed.length)
    assertTrue(kv.isToolDrawerExpanded())
  }

  @Test
  fun `BOTTOM_SHEET and FLOATING_DECK overlay keys switch styles and dismiss cleanly`() {
    val kv = KeyboardView(context)
    val styleChanges = mutableListOf<ToolDrawerStyle>()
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
      override fun onToolDrawerStyleChanged(style: ToolDrawerStyle) { styleChanges += style }
    }

    kv.setToolDrawerStyle(ToolDrawerStyle.BOTTOM_SHEET)
    kv.setLayout(Layouts.english(numberRow = false), "English", 1f)
    measureAndLayout(kv)
    val baseH = kv.measuredHeight

    kv.setToolDrawerExpanded(true, animate = false)
    measureAndLayout(kv)
    assertEquals(baseH, kv.measuredHeight)
    val sheetRect = kv.drawerContainerRectForTest()
    assertFalse(sheetRect.isEmpty)
    assertTrue(sheetRect.bottom > baseH * 0.85f)

    // Cycle from BOTTOM_SHEET -> SIDE_RAIL via header style chip
    val chip = kv.drawerStyleChipRectForTest()
    assertFalse(chip.isEmpty)
    tap(kv, chip.centerX(), chip.centerY())
    assertEquals(ToolDrawerStyle.SIDE_RAIL, kv.getToolDrawerStyle())
    assertEquals(listOf(ToolDrawerStyle.SIDE_RAIL), styleChanges)

    // Switch to FLOATING_DECK and test close button dismissal
    kv.setToolDrawerStyle(ToolDrawerStyle.FLOATING_DECK)
    kv.setToolDrawerExpanded(true, animate = false)
    measureAndLayout(kv)
    val deckRect = kv.drawerContainerRectForTest()
    assertFalse(deckRect.isEmpty)
    assertTrue(deckRect.left > 24f && deckRect.right < 1056f)

    val closeRect = kv.drawerCloseRectForTest()
    assertFalse(closeRect.isEmpty)
    tap(kv, closeRect.centerX(), closeRect.centerY())
    assertFalse(kv.isToolDrawerExpanded())
  }
}
