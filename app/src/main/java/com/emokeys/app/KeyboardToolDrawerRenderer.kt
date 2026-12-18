package com.emokeys.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Modular layout, 60fps animation, hit-testing, and Canvas renderer for the
 * Keyboard's expandable Extra Features Tools Dock across 4 user-switchable styles:
 *  - TOP_BAR: Expands cleanly above the Suggestion/Tool Strip
 *  - BOTTOM_SHEET: Slides up from bottom edge over dimmed keyboard keys
 *  - SIDE_RAIL: Slides along left edge while keys fit cleanly beside it
 *  - FLOATING_DECK: Centered frosted glass card hovering over keys
 */
internal class KeyboardToolDrawerRenderer(
    private val d: Float,
    private val fontD: Float,
) {
    enum class ToolItemId {
        EMOJI,
        NOTEPAD,
        TEXT_EDIT,
        NUMPAD,
        TRANSLATE,
        ASSISTANT,
        AUTO_REPLY,
        SECRET,
        AI_THEME,
        STYLE_SWITCH,
    }

    sealed class Hit {
        data class Tool(val item: ToolItemId) : Hit()
        object StyleCycle : Hit()
        object Close : Hit()
        object DismissScrim : Hit()
    }

    data class Palette(
        val bg: Int,
        val key: Int,
        val fn: Int,
        val shadow: Int,
        val text: Int,
        val hint: Int,
        val press: Int,
        val accent: Int,
        val onAccent: Int,
        val border: Int,
        val pill: Int,
        val pillStroke: Int,
        val badgeBg: Int,
        val actionBg: Int,
        val isDark: Boolean,
    )

    data class ActiveFlags(
        val panelMode: KeyboardView.PanelMode,
        val secretMode: Boolean,
        val secretReady: Boolean,
        val emoActive: Boolean,
        val hasClipboardOrNotes: Boolean,
        val isBanglaUi: Boolean,
        val afkActive: Boolean = false,
    )

    var expanded: Boolean = false
        private set
    var style: ToolDrawerStyle = ToolDrawerStyle.TOP_BAR
    var progress: Float = 0f
        private set

    private var animStartMs: Long = 0L
    private var animFrom: Float = 0f
    private var animTarget: Float = 0f
    private val animDurationMs: Long = 190L

    private val containerRect = RectF()
    private val styleChipRect = RectF()
    private val closeRect = RectF()
    private val tileRects = LinkedHashMap<ToolItemId, RectF>()
    private val scrimRect = RectF()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val path = Path()

    fun setExpanded(expand: Boolean, animate: Boolean, nowMs: Long = System.currentTimeMillis()) {
        if (expanded == expand && ((expand && progress >= 0.999f) || (!expand && progress <= 0.001f))) {
            return
        }
        expanded = expand
        val target = if (expand) 1f else 0f
        if (!animate) {
            progress = target
            animFrom = target
            animTarget = target
            animStartMs = 0L
        } else {
            animFrom = progress
            animTarget = target
            animStartMs = nowMs
        }
    }

    fun snapClosed() {
        setExpanded(expand = false, animate = false)
    }

    fun stepAnimation(nowMs: Long): Boolean {
        if (animStartMs <= 0L) return false
        val elapsed = (nowMs - animStartMs).coerceAtLeast(0L)
        val rawT = (elapsed.toFloat() / animDurationMs.toFloat()).coerceIn(0f, 1f)
        val inv = 1f - rawT
        val eased = 1f - inv * inv * inv
        progress = animFrom + (animTarget - animFrom) * eased
        if (rawT >= 1f) {
            progress = animTarget
            animStartMs = 0L
            return false
        }
        return true
    }

    fun isVisible(): Boolean = progress > 0.01f

    fun isModalOverlay(): Boolean =
        isVisible() && (style == ToolDrawerStyle.BOTTOM_SHEET || style == ToolDrawerStyle.FLOATING_DECK)

    fun topOffsetPx(): Float =
        if (style == ToolDrawerStyle.TOP_BAR && progress > 0.001f) {
            TOP_BAR_HEIGHT_DP * d * progress
        } else {
            0f
        }

    fun sideRailInsetPx(totalW: Float): Float =
        if (style == ToolDrawerStyle.SIDE_RAIL && progress > 0.001f && totalW > 0f) {
            computeRailWidth(totalW) * progress
        } else {
            0f
        }

    private fun computeRailWidth(totalW: Float): Float =
        (totalW * 0.255f).coerceIn(82f * d, 108f * d)

    fun tileRectsSnapshot(): Map<ToolItemId, RectF> =
        if (!isVisible()) emptyMap() else tileRects.mapValues { RectF(it.value) }

    fun styleChipRectSnapshot(): RectF = RectF(styleChipRect)

    fun closeRectSnapshot(): RectF = RectF(closeRect)

    fun containerRectSnapshot(): RectF = RectF(containerRect)

    fun updateLayout(
        totalW: Float,
        totalH: Float,
        stripH: Float,
        isBanglaUi: Boolean,
    ) {
        tileRects.clear()
        containerRect.setEmpty()
        styleChipRect.setEmpty()
        closeRect.setEmpty()
        scrimRect.setEmpty()

        if (totalW <= 0f || totalH <= 0f || !isVisible()) return

        when (style) {
            ToolDrawerStyle.TOP_BAR -> layoutTopBar(totalW)
            ToolDrawerStyle.BOTTOM_SHEET -> layoutBottomSheet(totalW, totalH, stripH, isBanglaUi)
            ToolDrawerStyle.SIDE_RAIL -> layoutSideRail(totalW, totalH, stripH)
            ToolDrawerStyle.FLOATING_DECK -> layoutFloatingDeck(totalW, totalH, stripH, isBanglaUi)
        }
    }

    private fun layoutTopBar(totalW: Float) {
        val fullH = TOP_BAR_HEIGHT_DP * d
        val curH = fullH * progress
        val hMargin = 6f * d
        val top = 3f * d
        val bottom = (curH - 2f * d).coerceAtLeast(top + 8f * d)
        containerRect.set(hMargin, top, totalW - hMargin, bottom)

        val padX = 6f * d
        val padY = 5f * d
        val gapX = 5f * d
        val gapY = 5f * d
        val cols = 5
        val rows = 2
        val innerW = (containerRect.width() - padX * 2f).coerceAtLeast(40f * d)
        val innerH = (fullH - 5f * d - padY * 2f).coerceAtLeast(40f * d)
        val cellW = (innerW - gapX * (cols - 1)) / cols
        val cellH = (innerH - gapY * (rows - 1)) / rows
        val slideShift = -fullH * (1f - progress)

        val items = ToolItemId.entries
        for (idx in items.indices) {
            val r = idx / cols
            val c = idx % cols
            val left = containerRect.left + padX + c * (cellW + gapX)
            val t = containerRect.top + padY + r * (cellH + gapY) + slideShift
            val rect = RectF(left, t, left + cellW, t + cellH)
            tileRects[items[idx]] = rect
            if (items[idx] == ToolItemId.STYLE_SWITCH) {
                styleChipRect.set(rect)
            }
        }
    }

    private fun layoutBottomSheet(
        totalW: Float,
        totalH: Float,
        stripH: Float,
        isBanglaUi: Boolean,
    ) {
        val bodyTop = stripH + 1f * d
        val availH = (totalH - bodyTop).coerceAtLeast(110f * d)
        scrimRect.set(0f, bodyTop, totalW, totalH)

        val fullSheetH = (availH * 0.92f).coerceIn(min(availH, 162f * d), availH)
        val sheetTop = totalH - fullSheetH * progress
        containerRect.set(2f * d, sheetTop, totalW - 2f * d, totalH)

        layoutCardHeaderAndGrid(
            rect = containerRect,
            isBanglaUi = isBanglaUi,
            hasDragHandle = true,
            includeStyleTile = true,
        )
    }

    private fun layoutFloatingDeck(
        totalW: Float,
        totalH: Float,
        stripH: Float,
        isBanglaUi: Boolean,
    ) {
        val bodyTop = stripH + 2f * d
        val availH = (totalH - bodyTop).coerceAtLeast(110f * d)
        scrimRect.set(0f, bodyTop, totalW, totalH)

        val targetW = (totalW * 0.90f).coerceIn(220f * d, max(220f * d, totalW - 14f * d))
        val targetH = (availH * 0.92f).coerceIn(min(availH - 6f * d, 162f * d), min(availH - 6f * d, 218f * d))
        val scale = 0.88f + 0.12f * progress
        val curW = targetW * scale
        val curH = targetH * scale
        val cx = totalW / 2f
        val cy = bodyTop + availH / 2f
        containerRect.set(cx - curW / 2f, cy - curH / 2f, cx + curW / 2f, cy + curH / 2f)

        layoutCardHeaderAndGrid(
            rect = containerRect,
            isBanglaUi = isBanglaUi,
            hasDragHandle = false,
            includeStyleTile = false,
        )
    }

    private fun layoutCardHeaderAndGrid(
        rect: RectF,
        isBanglaUi: Boolean,
        hasDragHandle: Boolean,
        includeStyleTile: Boolean,
    ) {
        val padX = 10f * d
        val topOffset = if (hasDragHandle) 12f * d else 6f * d
        val headerH = 26f * d
        val headerTop = rect.top + topOffset
        val headerBottom = headerTop + headerH

        val closeSize = 26f * d
        closeRect.set(
            rect.right - padX - closeSize,
            headerTop,
            rect.right - padX,
            headerBottom,
        )

        val styleLabel = if (isBanglaUi) "স্টাইল: ${style.shortTagBn} ▾" else "Style: ${style.shortTagEn} ▾"
        labelPaint.textSize = 10.5f * fontD
        val styleW = (labelPaint.measureText(styleLabel) + 18f * d).coerceIn(72f * d, 118f * d)
        val styleRight = (closeRect.left - 6f * d).coerceAtLeast(rect.left + padX + styleW)
        styleChipRect.set(styleRight - styleW, headerTop + 1f * d, styleRight, headerBottom - 1f * d)

        val gridTop = headerBottom + 7f * d
        val gridBottom = (rect.bottom - 8f * d).coerceAtLeast(gridTop + 40f * d)
        val cols = 4
        val rows = 3
        val gapX = 6f * d
        val gapY = 5f * d
        val availW = (rect.width() - padX * 2f).coerceAtLeast(60f * d)
        val availH = (gridBottom - gridTop).coerceAtLeast(40f * d)
        val cellW = (availW - gapX * (cols - 1)) / cols
        val cellH = (availH - gapY * (rows - 1)) / rows

        val items = ToolItemId.entries
        for (idx in items.indices) {
            val item = items[idx]
            val r = idx / cols
            val c = idx % cols
            val left = rect.left + padX + c * (cellW + gapX)
            val t = gridTop + r * (cellH + gapY)
            tileRects[item] = RectF(left, t, left + cellW, t + cellH)
        }
        if (!includeStyleTile && tileRects.containsKey(ToolItemId.STYLE_SWITCH)) {
            // Keep STYLE_SWITCH tile synced too so both header chip and grid slot work cleanly
        }
    }

    private fun layoutSideRail(totalW: Float, totalH: Float, stripH: Float) {
        val railW = computeRailWidth(totalW)
        val railLeft = -railW * (1f - progress)
        val top = stripH + 2f * d
        val bottom = (totalH - 3f * d).coerceAtLeast(top + 80f * d)
        containerRect.set(railLeft + 3f * d, top, railLeft + railW - 3f * d, bottom)

        val padX = 5f * d
        val padY = 5f * d
        val closeH = 22f * d
        closeRect.set(
            containerRect.right - padX - 24f * d,
            containerRect.top + padY,
            containerRect.right - padX,
            containerRect.top + padY + closeH,
        )

        val itemsTop = closeRect.bottom + 4f * d
        val itemsBottom = (containerRect.bottom - padY).coerceAtLeast(itemsTop + 40f * d)
        val items = ToolItemId.entries
        val gapY = 3.5f * d
        val itemH = ((itemsBottom - itemsTop - gapY * (items.size - 1)) / items.size).coerceAtLeast(16f * d)

        for (idx in items.indices) {
            val item = items[idx]
            val t = itemsTop + idx * (itemH + gapY)
            val rect = RectF(
                containerRect.left + padX,
                t,
                containerRect.right - padX,
                t + itemH,
            )
            tileRects[item] = rect
            if (item == ToolItemId.STYLE_SWITCH) {
                styleChipRect.set(rect)
            }
        }
    }

    fun hitTest(x: Float, y: Float): Hit? {
        if (!isVisible()) return null
        if (!closeRect.isEmpty && closeRect.contains(x, y)) {
            return Hit.Close
        }
        if (!styleChipRect.isEmpty && styleChipRect.contains(x, y)) {
            return Hit.StyleCycle
        }
        for ((item, rect) in tileRects) {
            if (rect.contains(x, y)) {
                return if (item == ToolItemId.STYLE_SWITCH) Hit.StyleCycle else Hit.Tool(item)
            }
        }
        if (isModalOverlay()) {
            if (containerRect.contains(x, y)) {
                // Consume tap inside modal surface without clicking underlying keys
                return null
            }
            if (!scrimRect.isEmpty && scrimRect.contains(x, y)) {
                return Hit.DismissScrim
            }
        } else if (!containerRect.isEmpty && containerRect.contains(x, y)) {
            return Hit.DismissScrim.takeIf { false }
        }
        return null
    }

    fun consumesPoint(x: Float, y: Float): Boolean {
        if (!isVisible()) return false
        if (containerRect.contains(x, y)) return true
        return isModalOverlay() && scrimRect.contains(x, y)
    }

    fun draw(
        c: Canvas,
        palette: Palette,
        flags: ActiveFlags,
        pressedHit: Hit?,
        drawTileIcon: (Canvas, ToolItemId, Float, Float, Int, Float) -> Unit,
    ) {
        if (!isVisible() || containerRect.isEmpty) return

        // Modal scrim behind BOTTOM_SHEET or FLOATING_DECK
        if (isModalOverlay() && !scrimRect.isEmpty) {
            fillPaint.color = withAlpha(0x000000, (120 * progress).toInt().coerceIn(0, 145))
            c.drawRect(scrimRect, fillPaint)
        }

        c.save()
        if (style == ToolDrawerStyle.TOP_BAR) {
            c.clipRect(containerRect.left, 0f, containerRect.right, containerRect.bottom + 2f * d)
        }

        // Container surface shadow + glass card fill
        val cornerR = when (style) {
            ToolDrawerStyle.TOP_BAR -> 14f * d
            ToolDrawerStyle.BOTTOM_SHEET -> 18f * d
            ToolDrawerStyle.SIDE_RAIL -> 14f * d
            ToolDrawerStyle.FLOATING_DECK -> 18f * d
        }
        val surfaceAlpha = when (style) {
            ToolDrawerStyle.TOP_BAR -> (236 * progress).toInt().coerceIn(0, 245)
            ToolDrawerStyle.SIDE_RAIL -> (238 * progress).toInt().coerceIn(0, 246)
            ToolDrawerStyle.BOTTOM_SHEET, ToolDrawerStyle.FLOATING_DECK -> (246 * progress).toInt().coerceIn(0, 250)
        }
        val baseSurface = if (palette.isDark) 0x161926 else 0xF7F8FC

        fillPaint.color = withAlpha(palette.shadow, (68 * progress).toInt().coerceIn(0, 80))
        c.drawRoundRect(
            containerRect.left,
            containerRect.top + 2f * d,
            containerRect.right,
            containerRect.bottom + 2f * d,
            cornerR,
            cornerR,
            fillPaint,
        )

        fillPaint.color = withAlpha(baseSurface, surfaceAlpha)
        c.drawRoundRect(containerRect, cornerR, cornerR, fillPaint)

        strokePaint.color = withAlpha(palette.accent, (125 * progress).toInt().coerceIn(0, 165))
        strokePaint.strokeWidth = 1.15f * d
        c.drawRoundRect(containerRect, cornerR, cornerR, strokePaint)

        if (style == ToolDrawerStyle.BOTTOM_SHEET) {
            // Drag handle pill at top center
            val hw = 34f * d
            val hh = 3.5f * d
            fillPaint.color = withAlpha(palette.hint, (130 * progress).toInt().coerceIn(0, 150))
            c.drawRoundRect(
                containerRect.centerX() - hw / 2f,
                containerRect.top + 5f * d,
                containerRect.centerX() + hw / 2f,
                containerRect.top + 5f * d + hh,
                hh / 2f,
                hh / 2f,
                fillPaint,
            )
        }

        // Card headers for BOTTOM_SHEET / FLOATING_DECK / SIDE_RAIL
        if (style == ToolDrawerStyle.BOTTOM_SHEET || style == ToolDrawerStyle.FLOATING_DECK) {
            val headerY = styleChipRect.centerY()
            val titleX = containerRect.left + 12f * d
            labelPaint.textAlign = Paint.Align.LEFT
            labelPaint.textSize = 12.2f * fontD
            labelPaint.typeface = Typeface.DEFAULT_BOLD
            labelPaint.color = withAlpha(palette.text, (255 * progress).toInt().coerceIn(0, 255))
            val title = if (flags.isBanglaUi) "এক্সট্রা টুলস" else "Extra Tools"
            val fm = labelPaint.fontMetrics
            c.drawText(title, titleX, headerY - (fm.ascent + fm.descent) / 2f, labelPaint)
            labelPaint.textAlign = Paint.Align.CENTER

            drawStyleChip(c, styleChipRect, palette, flags.isBanglaUi, pressedHit == Hit.StyleCycle)
            drawClosePill(c, closeRect, palette, pressedHit == Hit.Close)
        } else if (style == ToolDrawerStyle.SIDE_RAIL && !closeRect.isEmpty) {
            labelPaint.textAlign = Paint.Align.LEFT
            labelPaint.textSize = 9.5f * fontD
            labelPaint.color = withAlpha(palette.accent, (240 * progress).toInt().coerceIn(0, 240))
            val fm = labelPaint.fontMetrics
            c.drawText(
                if (flags.isBanglaUi) "টুলস" else "TOOLS",
                containerRect.left + 7f * d,
                closeRect.centerY() - (fm.ascent + fm.descent) / 2f,
                labelPaint,
            )
            labelPaint.textAlign = Paint.Align.CENTER
            drawClosePill(c, closeRect, palette, pressedHit == Hit.Close)
        }

        // Render tiles
        val isRail = style == ToolDrawerStyle.SIDE_RAIL
        for ((item, rect) in tileRects) {
            val isTilePressed = (pressedHit is Hit.Tool && pressedHit.item == item) ||
                (item == ToolItemId.STYLE_SWITCH && pressedHit == Hit.StyleCycle)
            val isActive = isTileActive(item, flags)
            drawToolTile(
                c = c,
                item = item,
                rect = rect,
                palette = palette,
                flags = flags,
                isActive = isActive,
                pressed = isTilePressed,
                compactRow = isRail,
                drawTileIcon = drawTileIcon,
            )
        }

        c.restore()
    }

    private fun drawStyleChip(
        c: Canvas,
        rect: RectF,
        palette: Palette,
        isBanglaUi: Boolean,
        pressed: Boolean,
    ) {
        if (rect.isEmpty) return
        val r = rect.height() / 2f
        fillPaint.color = if (pressed) palette.press else withAlpha(palette.accent, 34)
        c.drawRoundRect(rect, r, r, fillPaint)
        strokePaint.color = withAlpha(palette.accent, 185)
        strokePaint.strokeWidth = 1.0f * d
        c.drawRoundRect(rect, r, r, strokePaint)

        val text = if (isBanglaUi) "স্টাইল: ${style.shortTagBn} ▾" else "Style: ${style.shortTagEn} ▾"
        labelPaint.textAlign = Paint.Align.CENTER
        labelPaint.textSize = 10.2f * fontD
        labelPaint.typeface = Typeface.DEFAULT_BOLD
        labelPaint.color = palette.accent
        val fm = labelPaint.fontMetrics
        c.drawText(text, rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) / 2f, labelPaint)
    }

    private fun drawClosePill(
        c: Canvas,
        rect: RectF,
        palette: Palette,
        pressed: Boolean,
    ) {
        if (rect.isEmpty) return
        val r = rect.height() / 2f
        fillPaint.color = if (pressed) palette.press else withAlpha(palette.actionBg, 210)
        c.drawRoundRect(rect, r, r, fillPaint)
        strokePaint.color = palette.pillStroke
        strokePaint.strokeWidth = 0.85f * d
        c.drawRoundRect(rect, r, r, strokePaint)

        labelPaint.textAlign = Paint.Align.CENTER
        labelPaint.textSize = 11f * fontD
        labelPaint.color = palette.text
        val fm = labelPaint.fontMetrics
        c.drawText("✕", rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) / 2f, labelPaint)
    }

    private fun drawToolTile(
        c: Canvas,
        item: ToolItemId,
        rect: RectF,
        palette: Palette,
        flags: ActiveFlags,
        isActive: Boolean,
        pressed: Boolean,
        compactRow: Boolean,
        drawTileIcon: (Canvas, ToolItemId, Float, Float, Int, Float) -> Unit,
    ) {
        val tileRadius = 10f * d
        val isStyleSwitch = item == ToolItemId.STYLE_SWITCH
        fillPaint.color = when {
            pressed -> palette.press
            isStyleSwitch -> withAlpha(palette.accent, 34)
            isActive -> palette.badgeBg
            else -> withAlpha(palette.pill, if (palette.isDark) 215 else 240)
        }
        c.drawRoundRect(rect, tileRadius, tileRadius, fillPaint)

        strokePaint.color = when {
            isStyleSwitch || isActive -> withAlpha(palette.accent, 215)
            else -> palette.pillStroke
        }
        strokePaint.strokeWidth = if (isStyleSwitch || isActive) 1.2f * d else 0.85f * d
        c.drawRoundRect(rect, tileRadius, tileRadius, strokePaint)

        val fg = when {
            isStyleSwitch || isActive || item == ToolItemId.ASSISTANT || item == ToolItemId.AI_THEME -> palette.accent
            else -> palette.text
        }
        val label = tileLabel(item, flags.isBanglaUi)

        if (compactRow) {
            // Left icon + right short label inside narrow SIDE_RAIL row
            val iconCx = rect.left + 13f * d
            val iconCy = rect.centerY()
            drawTileIcon(c, item, iconCx, iconCy, fg, 0.70f)

            labelPaint.textAlign = Paint.Align.LEFT
            labelPaint.textSize = (min(rect.height() * 0.44f, 10.2f * fontD)).coerceAtLeast(8.5f * fontD)
            labelPaint.color = fg
            val maxLabelW = (rect.right - (iconCx + 11f * d) - 9f * d).coerceAtLeast(16f * d)
            var sz = labelPaint.textSize
            while (sz > 7.5f * fontD && labelPaint.measureText(label) > maxLabelW) {
                sz -= 0.5f * fontD
                labelPaint.textSize = sz
            }
            val fm = labelPaint.fontMetrics
            c.drawText(label, iconCx + 10.5f * d, rect.centerY() - (fm.ascent + fm.descent) / 2f, labelPaint)
            labelPaint.textAlign = Paint.Align.CENTER
        } else {
            // Top crisp vector icon + bottom label inside grid tile
            val iconCx = rect.centerX()
            val iconCy = rect.top + rect.height() * 0.37f
            val iconScale = (rect.height() / (44f * d)).coerceIn(0.66f, 0.88f)
            drawTileIcon(c, item, iconCx, iconCy, fg, iconScale)

            labelPaint.textAlign = Paint.Align.CENTER
            var sz = (min(rect.height() * 0.25f, 10.5f * fontD)).coerceAtLeast(8.5f * fontD)
            labelPaint.textSize = sz
            val maxTextW = (rect.width() - 8f * d).coerceAtLeast(20f * d)
            while (sz > 7.5f * fontD && labelPaint.measureText(label) > maxTextW) {
                sz -= 0.5f * fontD
                labelPaint.textSize = sz
            }
            labelPaint.color = if (isActive || isStyleSwitch) fg else palette.text
            val fm = labelPaint.fontMetrics
            val textCy = rect.top + rect.height() * 0.76f
            c.drawText(label, rect.centerX(), textCy - (fm.ascent + fm.descent) / 2f, labelPaint)
        }

        // Active status dot in top-right corner of tile
        if (isActive || isStyleSwitch) {
            val dotR = 2.6f * d
            val dotX = rect.right - 5.5f * d
            val dotY = rect.top + 5.5f * d
            val dotColor = if (isStyleSwitch) palette.accent else 0xFF00E676.toInt()
            fillPaint.color = withAlpha(dotColor, 75)
            c.drawCircle(dotX, dotY, dotR * 1.65f, fillPaint)
            fillPaint.color = dotColor
            c.drawCircle(dotX, dotY, dotR, fillPaint)
        }
    }

    private fun isTileActive(item: ToolItemId, flags: ActiveFlags): Boolean = when (item) {
        ToolItemId.TEXT_EDIT -> flags.panelMode == KeyboardView.PanelMode.TEXT_EDIT
        ToolItemId.NUMPAD -> flags.panelMode == KeyboardView.PanelMode.NUMBER_PAD
        ToolItemId.SECRET -> flags.secretMode || flags.secretReady
        ToolItemId.ASSISTANT -> flags.emoActive
        ToolItemId.AUTO_REPLY -> flags.afkActive
        ToolItemId.NOTEPAD -> flags.hasClipboardOrNotes
        else -> false
    }

    private fun tileLabel(item: ToolItemId, isBanglaUi: Boolean): String = when (item) {
        ToolItemId.EMOJI -> if (isBanglaUi) "ইমোজি" else "Emoji"
        ToolItemId.NOTEPAD -> if (isBanglaUi) "নোট" else "Notes"
        ToolItemId.TEXT_EDIT -> if (isBanglaUi) "এডিট" else "Edit"
        ToolItemId.NUMPAD -> if (isBanglaUi) "১২৩ প্যাড" else "123 Pad"
        ToolItemId.TRANSLATE -> if (isBanglaUi) "অনুবাদ" else "Translate"
        ToolItemId.ASSISTANT -> if (isBanglaUi) "ইমো AI" else "EMO AI"
        ToolItemId.AUTO_REPLY -> if (isBanglaUi) "অটো রিপ্লাই" else "Auto Reply"
        ToolItemId.SECRET -> if (isBanglaUi) "গোপন" else "Secret"
        ToolItemId.AI_THEME -> if (isBanglaUi) "AI থিম" else "AI Theme"
        ToolItemId.STYLE_SWITCH -> style.shortTag(isBanglaUi)
    }

    fun drawStyleSwitchGlyph(c: Canvas, cx: Float, cy: Float, color: Int, scale: Float = 1f) {
        val s = 7.6f * d * scale
        iconPaint.color = color
        iconPaint.strokeWidth = 1.6f * d
        iconPaint.style = Paint.Style.STROKE
        // Outer card outline + internal layout indicator bar representing drawer style
        c.drawRoundRect(cx - s, cy - s * 0.85f, cx + s, cy + s * 0.85f, 2.2f * d, 2.2f * d, iconPaint)
        iconPaint.style = Paint.Style.FILL
        when (style) {
            ToolDrawerStyle.TOP_BAR -> c.drawRect(cx - s * 0.72f, cy - s * 0.56f, cx + s * 0.72f, cy - s * 0.22f, iconPaint)
            ToolDrawerStyle.BOTTOM_SHEET -> c.drawRect(cx - s * 0.72f, cy + s * 0.14f, cx + s * 0.72f, cy + s * 0.58f, iconPaint)
            ToolDrawerStyle.SIDE_RAIL -> c.drawRect(cx - s * 0.72f, cy - s * 0.56f, cx - s * 0.24f, cy + s * 0.56f, iconPaint)
            ToolDrawerStyle.FLOATING_DECK -> c.drawRoundRect(cx - s * 0.52f, cy - s * 0.40f, cx + s * 0.52f, cy + s * 0.40f, 1.5f * d, 1.5f * d, iconPaint)
        }
    }

    fun drawChevronToggle(
        c: Canvas,
        rect: RectF,
        expanded: Boolean,
        palette: Palette,
        pressed: Boolean,
        hasUnreadBadge: Boolean = false,
    ) {
        if (rect.isEmpty) return
        val r = 11f * d
        fillPaint.color = when {
            pressed -> palette.press
            expanded -> withAlpha(palette.accent, 52)
            else -> palette.actionBg
        }
        c.drawRoundRect(rect, r, r, fillPaint)
        strokePaint.color = if (expanded) palette.accent else palette.pillStroke
        strokePaint.strokeWidth = if (expanded) 1.2f * d else 0.85f * d
        c.drawRoundRect(rect, r, r, strokePaint)

        // Small Up/Down chevron (^ when collapsed to pull open, v when expanded to close)
        val cx = rect.centerX()
        val cy = rect.centerY()
        val w = 4.8f * d
        val h = 2.8f * d
        iconPaint.color = if (expanded) palette.accent else palette.text
        iconPaint.strokeWidth = 2.0f * d
        iconPaint.style = Paint.Style.STROKE
        path.reset()
        if (expanded) {
            path.moveTo(cx - w, cy - h * 0.45f)
            path.lineTo(cx, cy + h * 0.85f)
            path.lineTo(cx + w, cy - h * 0.45f)
        } else {
            path.moveTo(cx - w, cy + h * 0.45f)
            path.lineTo(cx, cy - h * 0.85f)
            path.lineTo(cx + w, cy + h * 0.45f)
        }
        c.drawPath(path, iconPaint)
        // Subtle tiny bar beneath/above chevron hinting expandable drawer
        val barY = if (expanded) cy - h * 1.45f else cy + h * 1.45f
        iconPaint.strokeWidth = 1.35f * d
        iconPaint.color = withAlpha(iconPaint.color, 165)
        c.drawLine(cx - w * 0.65f, barY, cx + w * 0.65f, barY, iconPaint)

        if (hasUnreadBadge && !expanded) {
            fillPaint.color = 0xFF00E676.toInt()
            c.drawCircle(rect.right - 4.5f * d, rect.top + 4.5f * d, 2.7f * d, fillPaint)
        }
    }

    companion object {
        private const val TOP_BAR_HEIGHT_DP = 92f

        private fun withAlpha(rgb: Int, alpha: Int): Int =
            ((alpha.coerceIn(0, 255)) shl 24) or (rgb and 0x00FFFFFF)
    }
}
