package com.banglakeys.app.robot

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/**
 * Per-character anchor and proportion tuning so stage props fit each companion's
 * unique silhouette (torso, detached head, cloud, slime, or floating visor) seamlessly.
 */
data class PropAnchorSpec(
    val micOffsetX: Float = 0.42f,
    val micOffsetY: Float = 0.14f,
    val micScale: Float = 1.0f,
    val micTiltDeg: Float = -22f,
    val guitarOffsetX: Float = -0.04f,
    val guitarOffsetY: Float = 0.25f,
    val guitarScale: Float = 1.0f,
    val guitarTiltDeg: Float = -24f,
    val showChestStrap: Boolean = true,
    val boardOffsetX: Float = 0.46f,
    val boardOffsetY: Float = 0.16f,
    val boardScale: Float = 1.0f,
    val boardTiltDeg: Float = -8f,
) {
    companion object {
        val DEFAULT = PropAnchorSpec()
        val ROBOT_BODY = PropAnchorSpec(
            micOffsetX = 0.48f,
            micOffsetY = 0.14f,
            micScale = 1.0f,
            micTiltDeg = -22f,
            guitarOffsetX = -0.02f,
            guitarOffsetY = 0.26f,
            guitarScale = 0.98f,
            guitarTiltDeg = -22f,
            showChestStrap = true,
            boardOffsetX = 0.50f,
            boardOffsetY = 0.14f,
            boardScale = 1.0f,
            boardTiltDeg = -7f,
        )
        val OLD_FACE = PropAnchorSpec(
            micOffsetX = 0.46f,
            micOffsetY = 0.26f,
            micScale = 0.94f,
            micTiltDeg = -20f,
            guitarOffsetX = -0.02f,
            guitarOffsetY = 0.44f,
            guitarScale = 0.85f,
            guitarTiltDeg = -20f,
            showChestStrap = false,
            boardOffsetX = 0.48f,
            boardOffsetY = 0.22f,
            boardScale = 0.96f,
            boardTiltDeg = -7f,
        )
        val SLIME = PropAnchorSpec(
            micOffsetX = 0.45f,
            micOffsetY = 0.08f,
            micScale = 0.92f,
            micTiltDeg = -20f,
            guitarOffsetX = -0.03f,
            guitarOffsetY = 0.18f,
            guitarScale = 0.86f,
            guitarTiltDeg = -20f,
            showChestStrap = true,
            boardOffsetX = 0.48f,
            boardOffsetY = 0.10f,
            boardScale = 0.96f,
            boardTiltDeg = -6f,
        )
        val GHOSTIE = PropAnchorSpec(
            micOffsetX = 0.45f,
            micOffsetY = 0.04f,
            micScale = 0.92f,
            micTiltDeg = -22f,
            guitarOffsetX = -0.02f,
            guitarOffsetY = 0.22f,
            guitarScale = 0.88f,
            guitarTiltDeg = -22f,
            showChestStrap = true,
            boardOffsetX = 0.48f,
            boardOffsetY = 0.06f,
            boardScale = 0.96f,
            boardTiltDeg = -7f,
        )
        val CLOUDIE = PropAnchorSpec(
            micOffsetX = 0.47f,
            micOffsetY = 0.05f,
            micScale = 0.92f,
            micTiltDeg = -22f,
            guitarOffsetX = -0.02f,
            guitarOffsetY = 0.23f,
            guitarScale = 0.86f,
            guitarTiltDeg = -21f,
            showChestStrap = true,
            boardOffsetX = 0.50f,
            boardOffsetY = 0.08f,
            boardScale = 0.96f,
            boardTiltDeg = -7f,
        )
        val NUMI = PropAnchorSpec(
            micOffsetX = 0.50f,
            micOffsetY = 0.06f,
            micScale = 0.95f,
            micTiltDeg = -22f,
            guitarOffsetX = -0.02f,
            guitarOffsetY = 0.24f,
            guitarScale = 0.92f,
            guitarTiltDeg = -22f,
            showChestStrap = true,
            boardOffsetX = 0.52f,
            boardOffsetY = 0.08f,
            boardScale = 0.98f,
            boardTiltDeg = -7f,
        )
        val EVE = PropAnchorSpec(
            micOffsetX = 0.52f,
            micOffsetY = 0.14f,
            micScale = 0.96f,
            micTiltDeg = -24f,
            guitarOffsetX = -0.02f,
            guitarOffsetY = 0.72f,
            guitarScale = 0.95f,
            guitarTiltDeg = -22f,
            showChestStrap = true,
            boardOffsetX = 0.54f,
            boardOffsetY = 0.16f,
            boardScale = 0.98f,
            boardTiltDeg = -8f,
        )
        val ZUKI = PropAnchorSpec(
            micOffsetX = 0.52f,
            micOffsetY = 0.10f,
            micScale = 0.96f,
            micTiltDeg = -22f,
            guitarOffsetX = -0.02f,
            guitarOffsetY = 0.68f,
            guitarScale = 0.92f,
            guitarTiltDeg = -22f,
            showChestStrap = true,
            boardOffsetX = 0.54f,
            boardOffsetY = 0.12f,
            boardScale = 0.98f,
            boardTiltDeg = -7f,
        )
    }
}

/**
 * Shared HD 3D Vector Prop Renderer for ALL EMO companions (Ghostie, Cloudie, Zuki Fox,
 * Slime, Numi, Eve Pearl, Lavender 3D, Blue Cyber, and Classic Visor).
 * Renders [EmoProp.HEADPHONES], glossy studio [EmoProp.MIC], unified double-cutaway [EmoProp.GUITAR],
 * and the held illuminated 3D Coach Board whenever [boardTitle] is active.
 */
object EmoPropRenderer {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    private val path = Path()
    private val clipPath = Path()
    private val rect = RectF()

    fun draw(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        bodyW: Float,
        bodyH: Float,
        prop: EmoProp,
        accentColor: Int,
        isLightVisor: Boolean,
        isOldFace: Boolean,
        nowMs: Long,
        anchor: PropAnchorSpec = PropAnchorSpec.DEFAULT,
        boardTitle: String? = null,
        boardAccentColor: Int = accentColor,
    ) {
        if (bodyW <= 0f || bodyH <= 0f) return
        val hasBoard = !boardTitle.isNullOrBlank()
        if (prop == EmoProp.NONE && !hasBoard) return
        val t = (nowMs % 60_000L) / 1000f
        val beat = 0.5f + 0.5f * sin(t * 7.8f)

        if (prop == EmoProp.HEADPHONES) {
            drawHeadphones(canvas, cx, cy, bodyW, bodyH, accentColor, isLightVisor, isOldFace, beat)
        }
        if (hasBoard) {
            drawCoachBoard(
                canvas = canvas,
                cx = cx,
                cy = cy,
                w = bodyW,
                h = bodyH,
                title = boardTitle!!.trim(),
                boardColor = if (boardAccentColor != 0) boardAccentColor else accentColor,
                isLight = isLightVisor,
                isOldFace = isOldFace,
                beat = beat,
                t = t,
                anchor = anchor,
            )
            return
        }
        when (prop) {
            EmoProp.MIC -> drawMicrophone(canvas, cx, cy, bodyW, bodyH, accentColor, isLightVisor, isOldFace, beat, t, anchor)
            EmoProp.GUITAR -> drawGuitar(canvas, cx, cy, bodyW, bodyH, accentColor, isLightVisor, isOldFace, beat, t, anchor)
            EmoProp.HEADPHONES, EmoProp.NONE -> Unit
        }
    }

    private fun drawHeadphones(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        w: Float,
        h: Float,
        accentColor: Int,
        isLight: Boolean,
        isOldFace: Boolean,
        beat: Float,
    ) {
        val bandColor = if (isLight) 0xFF6B4CE6.toInt() else 0xFF1A2838.toInt()
        val cushionColor = if (isLight) 0xFF9F85FF.toInt() else accentColor
        val rgb = accentColor and 0x00FFFFFF

        val spanX = if (isOldFace) w * 0.54f else w * 0.53f
        val topY = if (isOldFace) cy - h * 0.72f else cy - h * 0.64f
        val earY = if (isOldFace) cy - h * 0.02f else cy - h * 0.05f

        val bandRect = RectF(cx - spanX, topY, cx + spanX, earY + h * 0.34f)
        if (!isLight) {
            glowPaint.color = rgb or ((90 + (beat * 85).toInt()) shl 24)
            glowPaint.strokeWidth = (w * 0.075f).coerceAtLeast(6f)
            canvas.drawArc(bandRect, 185f, 170f, false, glowPaint)
        }
        strokePaint.color = bandColor
        strokePaint.strokeWidth = (w * 0.055f).coerceAtLeast(4.5f)
        canvas.drawArc(bandRect, 185f, 170f, false, strokePaint)

        strokePaint.color = if (isLight) 0xFFCCB8FF.toInt() else 0xFF9CEEFF.toInt()
        strokePaint.strokeWidth = (w * 0.018f).coerceAtLeast(1.8f)
        val innerBand = RectF(bandRect.left + w * 0.02f, bandRect.top + h * 0.02f, bandRect.right - w * 0.02f, bandRect.bottom)
        canvas.drawArc(innerBand, 200f, 140f, false, strokePaint)

        val cupW = (w * 0.14f).coerceAtLeast(9f)
        val cupH = (h * 0.32f).coerceAtLeast(16f)
        for (side in listOf(-1f, 1f)) {
            val ex = cx + side * spanX
            val cupRect = RectF(ex - cupW * 0.5f, earY - cupH * 0.5f, ex + cupW * 0.5f, earY + cupH * 0.5f)
            fillPaint.color = bandColor
            canvas.drawRoundRect(cupRect, cupW * 0.45f, cupW * 0.45f, fillPaint)

            val padRect = RectF(
                ex - cupW * 0.32f,
                earY - cupH * 0.38f,
                ex + cupW * 0.32f,
                earY + cupH * 0.38f,
            )
            fillPaint.color = cushionColor
            canvas.drawRoundRect(padRect, cupW * 0.3f, cupW * 0.3f, fillPaint)

            strokePaint.color = cushionColor
            strokePaint.alpha = (110 + (beat * 125).toInt()).coerceIn(60, 235)
            strokePaint.strokeWidth = (w * 0.016f).coerceAtLeast(1.6f)
            val arcR = cupH * (0.45f + beat * 0.15f)
            val waveRect = RectF(ex - arcR, earY - arcR, ex + arcR, earY + arcR)
            val startDeg = if (side < 0f) 145f else -35f
            canvas.drawArc(waveRect, startDeg, 70f, false, strokePaint)
            strokePaint.alpha = 255
        }
    }

    private fun drawMicrophone(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        w: Float,
        h: Float,
        accentColor: Int,
        isLight: Boolean,
        isOldFace: Boolean,
        beat: Float,
        t: Float,
        anchor: PropAnchorSpec,
    ) {
        val effX = if (isOldFace && anchor === PropAnchorSpec.DEFAULT) 0.46f else anchor.micOffsetX
        val effY = if (isOldFace && anchor === PropAnchorSpec.DEFAULT) 0.24f else anchor.micOffsetY
        val micX = cx + w * effX
        val micY = cy + h * effY
        val headR = (w * 0.095f * anchor.micScale).coerceAtLeast(7.5f)
        val tilt = anchor.micTiltDeg + sin(t * 5.6f) * 2.2f

        canvas.save()
        canvas.rotate(tilt, micX, micY)

        // Soft ambient shadow behind studio mic
        fillPaint.color = 0x3307101A
        rect.set(micX - headR * 0.72f, micY - headR * 0.65f, micX + headR * 0.92f, micY + headR * 2.9f)
        canvas.drawRoundRect(rect, headR * 0.7f, headR * 0.7f, fillPaint)

        // Sculpted tapered anodized handle shaft
        val topHalfW = headR * 0.42f
        val botHalfW = headR * 0.28f
        val shaftTop = micY + headR * 0.55f
        val shaftBot = micY + headR * 2.85f
        path.rewind()
        path.moveTo(micX - topHalfW, shaftTop)
        path.lineTo(micX + topHalfW, shaftTop)
        path.lineTo(micX + botHalfW, shaftBot - botHalfW)
        path.quadTo(micX, shaftBot + botHalfW * 0.7f, micX - botHalfW, shaftBot - botHalfW)
        path.close()

        fillPaint.shader = LinearGradient(
            micX - topHalfW, shaftTop, micX + topHalfW, shaftBot,
            intArrayOf(
                if (isLight) 0xFF5D4B8C.toInt() else 0xFF344A60.toInt(),
                if (isLight) 0xFF342758.toInt() else 0xFF172534.toInt(),
                if (isLight) 0xFF1E1636.toInt() else 0xFF0A121C.toInt(),
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(path, fillPaint)
        fillPaint.shader = null

        // Gloss highlight strip on shaft left edge
        strokePaint.color = 0x55FFFFFF
        strokePaint.strokeWidth = (headR * 0.10f).coerceAtLeast(1.1f)
        canvas.drawLine(micX - topHalfW * 0.62f, shaftTop + headR * 0.2f, micX - botHalfW * 0.55f, shaftBot - headR * 0.35f, strokePaint)

        // Rubberized metallic grip rings + chrome base XLR cap
        strokePaint.color = if (isLight) 0xFF8C7AE6.toInt() else 0xFF496A86.toInt()
        strokePaint.strokeWidth = (headR * 0.11f).coerceAtLeast(1.2f)
        for (ry in listOf(0.50f, 0.72f)) {
            val gy = shaftTop + (shaftBot - shaftTop) * ry
            val gw = topHalfW * (1f - ry * 0.28f)
            canvas.drawLine(micX - gw * 0.85f, gy, micX + gw * 0.85f, gy, strokePaint)
        }
        fillPaint.color = 0xFFC5D5E4.toInt()
        rect.set(micX - botHalfW * 0.78f, shaftBot - botHalfW * 0.4f, micX + botHalfW * 0.78f, shaftBot + botHalfW * 0.25f)
        canvas.drawRoundRect(rect, botHalfW * 0.3f, botHalfW * 0.3f, fillPaint)

        // Compact paw/hand clamp holding mid-shaft
        fillPaint.color = if (isLight) 0xFFEAE2FF.toInt() else 0xFF23384D.toInt()
        rect.set(micX - topHalfW * 1.15f, shaftTop + headR * 0.68f, micX + topHalfW * 1.15f, shaftTop + headR * 1.32f)
        canvas.drawRoundRect(rect, topHalfW * 0.55f, topHalfW * 0.55f, fillPaint)
        strokePaint.color = 0x77FFFFFF
        strokePaint.strokeWidth = (headR * 0.08f).coerceAtLeast(1f)
        canvas.drawRoundRect(rect, topHalfW * 0.55f, topHalfW * 0.55f, strokePaint)

        // Glowing studio collar bezel + pulsing LED dot
        val collarRect = RectF(micX - topHalfW * 1.25f, micY + headR * 0.42f, micX + topHalfW * 1.25f, micY + headR * 0.88f)
        fillPaint.shader = LinearGradient(
            collarRect.left, collarRect.top, collarRect.right, collarRect.bottom,
            accentColor,
            if (isLight) 0xFF5D3FD3.toInt() else 0xFF103F5C.toInt(),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(collarRect, topHalfW * 0.45f, topHalfW * 0.45f, fillPaint)
        fillPaint.shader = null

        val ledAlpha = (155 + (beat * 100).toInt()).coerceIn(120, 255)
        fillPaint.color = (0x00FF5C8D or (ledAlpha shl 24))
        canvas.drawCircle(micX, micY + headR * 1.10f, (headR * 0.14f).coerceAtLeast(1.4f), fillPaint)
        fillPaint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(micX - headR * 0.03f, micY + headR * 1.07f, (headR * 0.055f).coerceAtLeast(0.7f), fillPaint)

        // Spherical 3D Chrome Studio Mesh Head
        fillPaint.shader = RadialGradient(
            micX - headR * 0.36f, micY - headR * 0.36f, headR * 1.45f,
            intArrayOf(
                0xFFFFFFFF.toInt(),
                0xFFDCE8F4.toInt(),
                if (isLight) 0xFF8E9BB8.toInt() else 0xFF56738E.toInt(),
                0xFF28394A.toInt(),
            ),
            floatArrayOf(0f, 0.34f, 0.74f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(micX, micY, headR, fillPaint)
        fillPaint.shader = null

        // Clipped diamond crosshatch grille inside sphere
        canvas.save()
        clipPath.rewind()
        clipPath.addCircle(micX, micY, headR * 0.94f, Path.Direction.CW)
        canvas.clipPath(clipPath)
        strokePaint.color = 0x5518222E
        strokePaint.strokeWidth = (headR * 0.09f).coerceAtLeast(1f)
        val step = headR * 0.44f
        for (k in -2..2) {
            val d = k * step
            canvas.drawLine(micX - headR + d, micY - headR, micX + headR + d, micY + headR, strokePaint)
            canvas.drawLine(micX + headR + d, micY - headR, micX - headR + d, micY + headR, strokePaint)
        }
        canvas.restore()

        // Brushed chrome equatorial ring + top-left specular gleam
        fillPaint.color = 0xFFCFDCE8.toInt()
        rect.set(micX - headR * 1.04f, micY - headR * 0.10f, micX + headR * 1.04f, micY + headR * 0.10f)
        canvas.drawRoundRect(rect, headR * 0.08f, headR * 0.08f, fillPaint)
        strokePaint.color = 0x99304050.toInt()
        strokePaint.strokeWidth = (headR * 0.08f).coerceAtLeast(1f)
        canvas.drawCircle(micX, micY, headR, strokePaint)

        fillPaint.color = 0x88FFFFFF.toInt()
        rect.set(micX - headR * 0.60f, micY - headR * 0.66f, micX - headR * 0.08f, micY - headR * 0.24f)
        canvas.drawOval(rect, fillPaint)

        // Directional acoustic waves radiating toward mouth
        strokePaint.color = if (isLight) 0xFF7B5CFA.toInt() else accentColor
        strokePaint.strokeWidth = (headR * 0.15f).coerceAtLeast(1.3f)
        for ((idx, ring) in listOf(1.38f, 1.82f, 2.26f).withIndex()) {
            val phase = (beat + idx * 0.22f) % 1f
            strokePaint.alpha = (210 - (phase * 110).toInt()).coerceIn(65, 235)
            val rr = headR * (ring + phase * 0.14f)
            canvas.drawArc(RectF(micX - rr, micY - rr, micX + rr, micY + rr), 142f, 76f, false, strokePaint)
        }
        strokePaint.alpha = 255
        canvas.restore()
    }

    private fun drawGuitar(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        w: Float,
        h: Float,
        accentColor: Int,
        isLight: Boolean,
        isOldFace: Boolean,
        beat: Float,
        t: Float,
        anchor: PropAnchorSpec,
    ) {
        val effX = if (isOldFace && anchor === PropAnchorSpec.DEFAULT) -0.02f else anchor.guitarOffsetX
        val effY = if (isOldFace && anchor === PropAnchorSpec.DEFAULT) 0.42f else anchor.guitarOffsetY
        val gCx = cx + w * effX
        val gCy = cy + h * effY
        val scale = anchor.guitarScale
        val gLen = w * 0.84f * scale
        val bodyR = (w * 0.165f * scale).coerceAtLeast(12f)
        val tilt = anchor.guitarTiltDeg + sin(t * 8.6f) * 3.0f

        // Optional diagonal padded chest strap curving across character's front
        if (anchor.showChestStrap) {
            strokePaint.color = if (isLight) 0xFF3E2D6B.toInt() else 0xFF1A2532.toInt()
            strokePaint.strokeWidth = (bodyR * 0.34f).coerceAtLeast(4f)
            path.rewind()
            path.moveTo(cx + w * 0.28f, cy - h * 0.22f)
            path.quadTo(cx + w * 0.04f, cy + h * 0.04f, gCx - bodyR * 0.42f, gCy - bodyR * 0.26f)
            canvas.drawPath(path, strokePaint)

            strokePaint.color = accentColor
            strokePaint.strokeWidth = (bodyR * 0.09f).coerceAtLeast(1.2f)
            canvas.drawPath(path, strokePaint)
        }

        canvas.save()
        canvas.rotate(tilt, gCx, gCy)

        // Subtle shadow behind guitar silhouette
        buildElectricGuitarBodyPath(path, gCx + bodyR * 0.07f, gCy + bodyR * 0.10f, bodyR)
        fillPaint.color = 0x33050C14
        canvas.drawPath(path, fillPaint)

        // Rosewood/Maple Fretboard Neck extending left-upward
        val neckW = bodyR * 0.34f
        val neckLeft = gCx - gLen * 0.56f
        val neckRight = gCx + bodyR * 0.30f
        val neckRect = RectF(neckLeft, gCy - neckW * 0.5f, neckRight, gCy + neckW * 0.5f)
        fillPaint.shader = LinearGradient(
            neckLeft, gCy - neckW * 0.5f, neckLeft, gCy + neckW * 0.5f,
            intArrayOf(0xFF6B472E.toInt(), 0xFF3D2516.toInt()),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(neckRect, neckW * 0.28f, neckW * 0.28f, fillPaint)
        fillPaint.shader = null

        // Metallic frets + pearl fret inlays
        strokePaint.color = 0xFFD8E4EF.toInt()
        strokePaint.strokeWidth = (neckW * 0.11f).coerceAtLeast(1.0f)
        fillPaint.color = 0xFFF7FAFF.toInt()
        val fretSpan = gCx - bodyR * 0.22f - neckLeft
        for (i in 1..6) {
            val fx = neckLeft + fretSpan * (i / 7f)
            canvas.drawLine(fx, gCy - neckW * 0.44f, fx, gCy + neckW * 0.44f, strokePaint)
            if (i == 2 || i == 4 || i == 6) {
                canvas.drawCircle(fx - fretSpan * 0.07f, gCy, (neckW * 0.12f).coerceAtLeast(1.1f), fillPaint)
            }
        }

        // Angled Sculpted Rock Headstock + Chrome Tuning Pegs
        val headLeft = gCx - gLen * 0.70f
        val headRight = neckLeft + neckW * 0.12f
        path.rewind()
        path.moveTo(headRight, gCy - neckW * 0.45f)
        path.lineTo(headLeft + neckW * 0.22f, gCy - neckW * 0.92f)
        path.quadTo(headLeft - neckW * 0.12f, gCy - neckW * 0.65f, headLeft, gCy + neckW * 0.25f)
        path.lineTo(headRight, gCy + neckW * 0.48f)
        path.close()
        val rockRedTop = if (isLight) 0xFFFF5F93.toInt() else accentColor
        val rockBot = if (isLight) 0xFF7B4CE2.toInt() else 0xFF0E6FA6.toInt()
        fillPaint.shader = LinearGradient(headLeft, gCy - neckW, headRight, gCy + neckW, rockRedTop, rockBot, Shader.TileMode.CLAMP)
        canvas.drawPath(path, fillPaint)
        fillPaint.shader = null
        strokePaint.color = 0xBBFFFFFF.toInt()
        strokePaint.strokeWidth = (neckW * 0.12f).coerceAtLeast(1.1f)
        canvas.drawPath(path, strokePaint)

        // 3 chrome tuning pegs along top of headstock
        fillPaint.color = 0xFFE8F1FA.toInt()
        for (p in 0..2) {
            val frac = 0.25f + p * 0.26f
            val px = headLeft + (headRight - headLeft) * frac
            val py = gCy - neckW * (0.85f - p * 0.06f)
            canvas.drawCircle(px, py, (neckW * 0.18f).coerceAtLeast(1.5f), fillPaint)
        }

        // Unified Smooth-Path Double-Cutaway Electric Guitar Body (NO internal seam overlap!)
        buildElectricGuitarBodyPath(path, gCx, gCy, bodyR)
        fillPaint.shader = LinearGradient(
            gCx - bodyR * 0.7f, gCy - bodyR * 1.1f,
            gCx + bodyR * 1.45f, gCy + bodyR * 1.1f,
            intArrayOf(rockRedTop, if (isLight) 0xFFB854EC.toInt() else 0xFF28A4E6.toInt(), rockBot),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(path, fillPaint)
        fillPaint.shader = null

        // Glossy top-rim lacquer highlight + bevel outline
        strokePaint.color = if (isLight) 0xEEFFFFFF.toInt() else 0xCCC6F6FF.toInt()
        strokePaint.strokeWidth = (bodyR * 0.095f).coerceAtLeast(1.5f)
        canvas.drawPath(path, strokePaint)

        // Gloss coat specular sheen curved along upper bout
        canvas.save()
        canvas.clipPath(path)
        fillPaint.color = 0x3DFFFFFF
        rect.set(gCx - bodyR * 0.35f, gCy - bodyR * 1.05f, gCx + bodyR * 1.32f, gCy - bodyR * 0.22f)
        canvas.drawOval(rect, fillPaint)
        canvas.restore()

        // Contoured Pickguard
        fillPaint.color = 0xECFFFFFF.toInt()
        rect.set(gCx + bodyR * 0.02f, gCy - bodyR * 0.16f, gCx + bodyR * 0.82f, gCy + bodyR * 0.74f)
        canvas.drawOval(rect, fillPaint)

        // Dual Chrome Humbucker Pickups + Pole Dots
        for (px in listOf(gCx + bodyR * 0.16f, gCx + bodyR * 0.50f)) {
            val puW = bodyR * 0.20f
            val puH = bodyR * 0.62f
            fillPaint.color = 0xFF1F2B38.toInt()
            rect.set(px - puW * 0.5f, gCy - puH * 0.5f, px + puW * 0.5f, gCy + puH * 0.5f)
            canvas.drawRoundRect(rect, puW * 0.3f, puW * 0.3f, fillPaint)
            strokePaint.color = 0xFFD9E6F2.toInt()
            strokePaint.strokeWidth = (bodyR * 0.045f).coerceAtLeast(1f)
            canvas.drawRoundRect(rect, puW * 0.3f, puW * 0.3f, strokePaint)
        }

        // Sleek Metallic Bridge + Volume/Tone Knobs
        fillPaint.color = 0xFFDDE7F0.toInt()
        rect.set(gCx + bodyR * 0.80f, gCy - bodyR * 0.34f, gCx + bodyR * 0.98f, gCy + bodyR * 0.34f)
        canvas.drawRoundRect(rect, bodyR * 0.07f, bodyR * 0.07f, fillPaint)

        fillPaint.color = 0xFFE9F2FA.toInt()
        canvas.drawCircle(gCx + bodyR * 0.76f, gCy + bodyR * 0.56f, (bodyR * 0.10f).coerceAtLeast(1.4f), fillPaint)
        canvas.drawCircle(gCx + bodyR * 1.02f, gCy + bodyR * 0.44f, (bodyR * 0.09f).coerceAtLeast(1.3f), fillPaint)

        // 4 High-Contrast Vibrating Strings from Bridge to Nut
        strokePaint.color = if (isLight) 0xFFFFF7D6.toInt() else 0xFFEAFBFF.toInt()
        strokePaint.alpha = (180 + (beat * 75).toInt()).coerceIn(130, 255)
        strokePaint.strokeWidth = (bodyR * 0.045f).coerceAtLeast(0.95f)
        val nutX = neckLeft + neckW * 0.08f
        val bridgeX = gCx + bodyR * 0.88f
        for ((idx, offset) in listOf(-neckW * 0.27f, -neckW * 0.09f, neckW * 0.09f, neckW * 0.27f).withIndex()) {
            val vib = sin(t * (26f + idx * 4f) + offset) * (bodyR * 0.042f)
            path.rewind()
            path.moveTo(nutX, gCy + offset)
            path.quadTo((nutX + bridgeX) * 0.5f, gCy + offset + vib, bridgeX, gCy + offset)
            canvas.drawPath(path, strokePaint)
        }
        strokePaint.alpha = 255

        // Micro beat sparkles around lower bout on upbeat
        if (beat > 0.62f) {
            fillPaint.color = (0x00FFF0B8 or (((beat - 0.62f) * 520f).toInt().coerceIn(40, 200) shl 24))
            val spX = gCx + bodyR * 1.48f
            val spY = gCy - bodyR * 0.72f - (beat - 0.62f) * bodyR * 0.4f
            canvas.drawCircle(spX, spY, (bodyR * 0.09f).coerceAtLeast(1.4f), fillPaint)
        }

        canvas.restore()
    }

    private fun buildElectricGuitarBodyPath(out: Path, gCx: Float, gCy: Float, r: Float) {
        out.rewind()
        // Neck heel (upper edge) -> upper cutaway -> dramatic upper horn -> smooth top waist -> wide rear bout -> lower bout -> lower horn -> lower cutaway
        out.moveTo(gCx - r * 0.08f, gCy - r * 0.28f)
        out.cubicTo(
            gCx - r * 0.22f, gCy - r * 0.92f,
            gCx - r * 0.62f, gCy - r * 0.98f,
            gCx - r * 0.45f, gCy - r * 0.60f,
        )
        out.cubicTo(
            gCx - r * 0.26f, gCy - r * 0.45f,
            gCx + r * 0.08f, gCy - r * 0.52f,
            gCx + r * 0.38f, gCy - r * 0.88f,
        )
        out.cubicTo(
            gCx + r * 0.82f, gCy - r * 1.16f,
            gCx + r * 1.52f, gCy - r * 0.92f,
            gCx + r * 1.50f, gCy,
        )
        out.cubicTo(
            gCx + r * 1.52f, gCy + r * 0.92f,
            gCx + r * 0.82f, gCy + r * 1.16f,
            gCx + r * 0.36f, gCy + r * 0.86f,
        )
        out.cubicTo(
            gCx + r * 0.08f, gCy + r * 0.52f,
            gCx - r * 0.20f, gCy + r * 0.48f,
            gCx - r * 0.34f, gCy + r * 0.66f,
        )
        out.cubicTo(
            gCx - r * 0.48f, gCy + r * 0.92f,
            gCx - r * 0.14f, gCy + r * 0.82f,
            gCx - r * 0.08f, gCy + r * 0.28f,
        )
        out.close()
    }

    private fun drawCoachBoard(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        w: Float,
        h: Float,
        title: String,
        boardColor: Int,
        isLight: Boolean,
        isOldFace: Boolean,
        beat: Float,
        t: Float,
        anchor: PropAnchorSpec,
    ) {
        val effX = if (isOldFace && anchor === PropAnchorSpec.DEFAULT) 0.48f else anchor.boardOffsetX
        val effY = if (isOldFace && anchor === PropAnchorSpec.DEFAULT) 0.22f else anchor.boardOffsetY
        val bx = cx + w * effX
        val by = cy + h * effY
        val sc = anchor.boardScale
        val boardW = (w * 0.56f * sc).coerceAtLeast(36f)
        val boardH = (h * 0.26f * sc).coerceAtLeast(20f)
        val cornerR = (boardH * 0.28f).coerceAtLeast(5f)
        val tilt = anchor.boardTiltDeg + sin(t * 3.8f) * 2.2f
        val rgb = boardColor and 0x00FFFFFF

        canvas.save()
        canvas.rotate(tilt, bx, by + boardH * 0.4f)

        // Small wooden/metallic grip stem + paw/hand clamp holding the board bottom
        val stemW = (boardW * 0.14f).coerceAtLeast(4f)
        val stemH = (boardH * 0.48f).coerceAtLeast(7f)
        fillPaint.color = if (isLight) 0xFF49386B.toInt() else 0xFF213244.toInt()
        rect.set(bx - stemW * 0.5f, by + boardH * 0.42f, bx + stemW * 0.5f, by + boardH * 0.42f + stemH)
        canvas.drawRoundRect(rect, stemW * 0.45f, stemW * 0.45f, fillPaint)

        // Tactile paw/hand grip wrapping the stem
        val pawW = stemW * 2.0f
        val pawH = stemH * 0.58f
        fillPaint.color = if (isLight) 0xFFF3ECFF.toInt() else 0xFF2D455E.toInt()
        rect.set(bx - pawW * 0.5f, by + boardH * 0.54f, bx + pawW * 0.5f, by + boardH * 0.54f + pawH)
        canvas.drawRoundRect(rect, pawH * 0.48f, pawH * 0.48f, fillPaint)
        strokePaint.color = 0x88FFFFFF.toInt()
        strokePaint.strokeWidth = (boardH * 0.045f).coerceAtLeast(1f)
        canvas.drawRoundRect(rect, pawH * 0.48f, pawH * 0.48f, strokePaint)

        // Soft drop shadow behind signboard
        fillPaint.color = 0x44040910
        rect.set(
            bx - boardW * 0.50f + boardW * 0.04f,
            by - boardH * 0.50f + boardH * 0.12f,
            bx + boardW * 0.50f + boardW * 0.04f,
            by + boardH * 0.50f + boardH * 0.12f,
        )
        canvas.drawRoundRect(rect, cornerR, cornerR, fillPaint)

        // Outer neon aura glow around board frame
        glowPaint.color = rgb or ((85 + (beat * 90).toInt()) shl 24)
        glowPaint.strokeWidth = (boardH * 0.22f).coerceAtLeast(3.5f)
        rect.set(bx - boardW * 0.5f, by - boardH * 0.5f, bx + boardW * 0.5f, by + boardH * 0.5f)
        canvas.drawRoundRect(rect, cornerR, cornerR, glowPaint)

        // Dark OLED chalkboard body with glossy upper gradient
        fillPaint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            intArrayOf(0xFF1A2538.toInt(), 0xFF0C121D.toInt()),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(rect, cornerR, cornerR, fillPaint)
        fillPaint.shader = null

        // Top gloss reflection strip inside board
        fillPaint.color = 0x22FFFFFF
        canvas.drawRoundRect(
            RectF(rect.left + boardW * 0.05f, rect.top + boardH * 0.07f, rect.right - boardW * 0.05f, rect.top + boardH * 0.42f),
            cornerR * 0.6f,
            cornerR * 0.6f,
            fillPaint,
        )

        // Glowing accent bezel border
        strokePaint.color = boardColor
        strokePaint.strokeWidth = (boardH * 0.085f).coerceAtLeast(1.8f)
        canvas.drawRoundRect(rect, cornerR, cornerR, strokePaint)

        // Pulsing status beacon dot on top-left corner of board
        val ledAlpha = (165 + (beat * 90).toInt()).coerceIn(130, 255)
        val ledR = (boardH * 0.11f).coerceAtLeast(2.0f)
        val ledX = rect.left + boardW * 0.11f
        val ledY = by
        fillPaint.color = rgb or (ledAlpha shl 24)
        canvas.drawCircle(ledX, ledY, ledR, fillPaint)
        fillPaint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(ledX - ledR * 0.25f, ledY - ledR * 0.25f, ledR * 0.36f, fillPaint)

        // Auto-fitted bold headline text inside board right of beacon dot
        val textCenterX = bx + boardW * 0.055f
        val maxTextW = boardW * 0.72f
        val displayTitle = title.take(12)
        textPaint.color = 0xFFF7FAFF.toInt()
        var ts = (boardH * 0.48f).coerceAtLeast(7.5f)
        textPaint.textSize = ts
        val measured = textPaint.measureText(displayTitle)
        if (measured > maxTextW && measured > 0f) {
            ts = (ts * (maxTextW / measured)).coerceAtLeast(6.5f)
            textPaint.textSize = ts
        }
        val fm = textPaint.fontMetrics
        val baseline = by - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(displayTitle, textCenterX, baseline, textPaint)

        canvas.restore()
    }
}
