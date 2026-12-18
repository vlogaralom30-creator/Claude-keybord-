package com.emokeys.app

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/**
 * Zero-allocation 60fps procedural Canvas renderer for the **2027 HyperNova** flagship theme:
 *  - Deep obsidian cosmos sky with breathing cyan/magenta nebula aura
 *  - Perspective cyber-horizon floor grid with gliding scan pulse
 *  - Warp-speed starfield & diagonal meteor streaks reactive to typing energy
 *  - Dual counter-rotating 3D-tilted holographic gyroscope rings with orbiting quantum nodes
 *  - Floating holographic "2027" geometric monument with subtle chromatic prism trail
 *  - Touch-originated holographic shockwave rings
 */
class Nova2027BackdropRenderer(private val d: Float) {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val workRect = RectF()
    private val workPath = Path()

    private var cachedW = -1
    private var cachedH = -1
    private var bgShader: LinearGradient? = null
    private var nebulaShader: RadialGradient? = null
    private var cachedCx = -1f
    private var cachedCy = -1f
    private var cachedR = -1f

    fun draw(
        c: Canvas,
        w: Int,
        h: Int,
        stripBottomY: Float,
        nowMs: Long,
        touchEnergy: Float = 0f,
        waveX: FloatArray? = null,
        waveY: FloatArray? = null,
        waveStartMs: LongArray? = null,
    ) {
        if (w <= 0 || h <= 0) return
        val wf = w.toFloat()
        val hf = h.toFloat()
        val phase = (nowMs % 60_000L) / 1000f
        val energy = touchEnergy.coerceIn(0f, 1.5f)
        val keyAreaTop = stripBottomY.coerceIn(0f, hf * 0.45f)
        val areaH = (hf - keyAreaTop).coerceAtLeast(40f * d)

        // 1. Deep void cosmic gradient
        if (bgShader == null || cachedW != w || cachedH != h) {
            bgShader = LinearGradient(
                0f, 0f, 0f, hf,
                intArrayOf(0xFF0C1438.toInt(), 0xFF070B1E.toInt(), 0xFF040511.toInt()),
                floatArrayOf(0f, 0.56f, 1f),
                Shader.TileMode.CLAMP,
            )
            nebulaShader = null
            cachedW = w
            cachedH = h
        }
        bgPaint.shader = bgShader
        c.drawRect(0f, 0f, wf, hf, bgPaint)
        bgPaint.shader = null

        val cx = wf * 0.50f
        val cy = keyAreaTop + areaH * 0.46f
        val auraR = min(wf * 0.48f, areaH * 0.92f)

        // 2. Quantum cyan & solar magenta radial nebula aura
        if (nebulaShader == null || cachedCx != cx || cachedCy != cy || cachedR != auraR) {
            nebulaShader = RadialGradient(
                cx, cy, auraR.coerceAtLeast(10f),
                intArrayOf(0x5200F0FF, 0x2AFF3BA7, 0x00040511),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
            cachedCx = cx
            cachedCy = cy
            cachedR = auraR
        }
        bgPaint.shader = nebulaShader
        bgPaint.alpha = (180 + (energy * 50f).toInt()).coerceIn(160, 255)
        c.drawCircle(cx, cy, auraR, bgPaint)
        bgPaint.alpha = 255
        bgPaint.shader = null

        // 3. Perspective cyber-horizon floor grid + gliding scan pulse
        drawPerspectiveFloor(c, wf, hf, keyAreaTop, areaH, phase, energy)

        // 4. Twinkling cosmos stars & diagonal warp-speed streaks
        drawWarpCosmos(c, wf, keyAreaTop, areaH, phase, energy)

        // 5. Dual-tilt 3D holographic orbital rings + orbiting quantum spheres
        val orbitRx = min(wf * 0.36f, areaH * 0.64f)
        val orbitRy = orbitRx * 0.34f
        drawOrbitalRing(c, cx, cy, orbitRx, orbitRy, tiltDeg = -18f, spinRad = phase * 0.95f, primaryCol = 0x00F0FF, nodeCol = 0xFFD86B, energy = energy)
        drawOrbitalRing(c, cx, cy, orbitRx * 0.86f, orbitRy * 0.92f, tiltDeg = 20f, spinRad = -phase * 1.25f, primaryCol = 0xFF3BA7, nodeCol = 0x00F0FF, energy = energy)

        // 6. Floating holographic "2027" kinetic vector centerpiece
        val floatY = sin(phase * 1.9f) * (3.5f * d)
        drawChrono2027Emblem(c, cx, cy + floatY, min(wf * 0.44f, areaH * 0.82f), phase, energy)

        // 7. Key-originated quantum shockwave ripples
        if (waveX != null && waveY != null && waveStartMs != null) {
            val count = minOf(waveX.size, waveY.size, waveStartMs.size)
            for (i in 0 until count) {
                val startMs = waveStartMs[i]
                if (startMs <= 0L) continue
                val age = nowMs - startMs
                if (age < 0L || age > 720L) continue
                val p = (age / 720f).coerceIn(0f, 1f)
                val eased = 1f - (1f - p) * (1f - p)
                val waveR = (10f + 96f * eased) * d
                val alpha = ((1f - p) * 145f).toInt().coerceIn(0, 175)
                strokePaint.strokeWidth = (2.0f - 1.1f * p) * d
                strokePaint.color = withAlpha(if (i % 2 == 0) 0x00F0FF else 0xFFD86B, alpha)
                c.drawCircle(waveX[i], waveY[i], waveR, strokePaint)
            }
        }
    }

    private fun drawPerspectiveFloor(
        c: Canvas,
        wf: Float,
        hf: Float,
        areaTop: Float,
        areaH: Float,
        phase: Float,
        energy: Float,
    ) {
        val horizonY = areaTop + areaH * 0.66f
        val floorH = (hf - horizonY).coerceAtLeast(16f * d)
        val gridAlpha = (42 + (energy * 32f).toInt()).coerceIn(32, 95)

        strokePaint.strokeWidth = 0.9f * d
        strokePaint.color = withAlpha(0x00F0FF, (gridAlpha * 1.15f).toInt().coerceIn(30, 120))
        c.drawLine(0f, horizonY, wf, horizonY, strokePaint)

        // Perspective radiating floor spokes
        val spokes = 9
        val vanishX = wf * 0.50f
        strokePaint.color = withAlpha(0x3B66FF, gridAlpha)
        for (i in 0 until spokes) {
            val t = i / (spokes - 1).toFloat()
            val topX = wf * (0.14f + t * 0.72f)
            val botX = vanishX + (topX - vanishX) * 2.2f
            c.drawLine(topX, horizonY, botX, hf, strokePaint)
        }

        // Gliding horizontal scan bars moving toward viewer
        for (row in 0 until 4) {
            val prog = ((phase * 0.45f + row * 0.25f) % 1f)
            val y = horizonY + floorH * (prog * prog)
            val rowAlpha = (sin(prog * PI.toFloat()).coerceIn(0f, 1f) * (gridAlpha * 1.2f)).toInt().coerceIn(10, 110)
            strokePaint.color = withAlpha(if (row % 2 == 0) 0x00F0FF else 0xFFD86B, rowAlpha)
            c.drawLine(0f, y, wf, y, strokePaint)
        }
    }

    private fun drawWarpCosmos(
        c: Canvas,
        wf: Float,
        areaTop: Float,
        areaH: Float,
        phase: Float,
        energy: Float,
    ) {
        // Twinkling depth starfield
        for (i in 0 until 20) {
            val sx = pseudoRand(i * 23 + 7) * wf
            val sy = areaTop + pseudoRand(i * 41 + 3) * areaH * 0.72f
            val twinkle = 0.35f + 0.65f * (0.5f + 0.5f * sin(phase * 2.6f + i * 1.7f))
            val alpha = (twinkle * (135f + energy * 75f)).toInt().coerceIn(28, 225)
            val r = (1.1f + (i % 3) * 0.55f) * d
            fillPaint.color = withAlpha(
                when (i % 3) {
                    0 -> 0x00F0FF
                    1 -> 0xFFD86B
                    else -> 0xF4FAFF
                },
                alpha,
            )
            c.drawCircle(sx, sy, r, fillPaint)
        }

        // Diagonal hyper-warp streaks accelerating with typing energy
        strokePaint.strokeWidth = 1.2f * d
        for (i in 0 until 5) {
            val speed = 0.28f + i * 0.06f + energy * 0.12f
            val prog = (pseudoRand(i * 19 + 11) + phase * speed) % 1f
            val startX = wf * (0.10f + pseudoRand(i * 31 + 5) * 0.80f) + prog * 46f * d
            val startY = areaTop + areaH * (0.06f + prog * 0.55f)
            val len = (14f + energy * 10f) * d
            val alpha = (sin(prog * PI.toFloat()).coerceIn(0f, 1f) * (130f + energy * 70f)).toInt().coerceIn(0, 210)
            strokePaint.color = withAlpha(if (i % 2 == 0) 0x00F0FF else 0xFFD86B, alpha)
            c.drawLine(startX, startY, startX + len, startY + len * 0.52f, strokePaint)
        }
    }

    private fun drawOrbitalRing(
        c: Canvas,
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float,
        tiltDeg: Float,
        spinRad: Float,
        primaryCol: Int,
        nodeCol: Int,
        energy: Float,
    ) {
        c.save()
        c.translate(cx, cy)
        c.rotate(tiltDeg)

        workRect.set(-rx, -ry, rx, ry)
        strokePaint.strokeWidth = 1.25f * d
        strokePaint.color = withAlpha(primaryCol, (118 + energy * 55f).toInt().coerceIn(95, 200))
        c.drawOval(workRect, strokePaint)

        // Bright orbiting quantum nodes along the ellipse
        for (n in 0 until 2) {
            val ang = spinRad + n * PI.toFloat()
            val nx = cos(ang) * rx
            val ny = sin(ang) * ry
            fillPaint.color = withAlpha(nodeCol, 90)
            c.drawCircle(nx, ny, 5.2f * d, fillPaint)
            fillPaint.color = withAlpha(0xFFFFFF, 230)
            c.drawCircle(nx, ny, 2.1f * d, fillPaint)
        }
        c.restore()
    }

    private fun drawChrono2027Emblem(
        c: Canvas,
        cx: Float,
        cy: Float,
        boxW: Float,
        phase: Float,
        energy: Float,
    ) {
        val digitW = boxW * 0.175f
        val digitH = digitW * 1.48f
        val spacing = digitW * 0.40f
        val totalW = digitW * 4f + spacing * 3f
        val startX = cx - totalW * 0.5f
        val topY = cy - digitH * 0.5f

        val pulse = 0.72f + 0.28f * sin(phase * 3.0f)
        val mainA = (165 + (energy * 55f).toInt()).coerceIn(140, 235)
        val ghostShift = (1.5f + energy * 1.1f) * d

        // Pass 1: Cyan chromatic echo (left)
        drawDigits2027(c, startX - ghostShift, topY, digitW, digitH, spacing, strokeW = 2.6f * d, color = withAlpha(0x00F0FF, (mainA * 0.52f).toInt()))
        // Pass 2: Solar magenta chromatic echo (right)
        drawDigits2027(c, startX + ghostShift, topY, digitW, digitH, spacing, strokeW = 2.6f * d, color = withAlpha(0xFF3BA7, (mainA * 0.46f).toInt()))
        // Pass 3: Luminous Champagne-White holographic core
        drawDigits2027(c, startX, topY, digitW, digitH, spacing, strokeW = 2.3f * d, color = withAlpha(0xFFF6D6, (mainA * pulse).toInt().coerceIn(135, 245)))
    }

    private fun drawDigits2027(
        c: Canvas,
        x0: Float,
        y0: Float,
        dw: Float,
        dh: Float,
        spacing: Float,
        strokeW: Float,
        color: Int,
    ) {
        strokePaint.strokeWidth = strokeW
        strokePaint.color = color

        // '2'
        drawDigit2(c, x0, y0, dw, dh)
        // '0'
        val x1 = x0 + dw + spacing
        workRect.set(x1, y0, x1 + dw, y0 + dh)
        c.drawRoundRect(workRect, dw * 0.46f, dw * 0.46f, strokePaint)
        // Diagonal cyber slash inside '0'
        c.drawLine(x1 + dw * 0.25f, y0 + dh * 0.76f, x1 + dw * 0.75f, y0 + dh * 0.24f, strokePaint)
        // '2'
        drawDigit2(c, x0 + (dw + spacing) * 2f, y0, dw, dh)
        // '7'
        val x3 = x0 + (dw + spacing) * 3f
        workPath.rewind()
        workPath.moveTo(x3, y0)
        workPath.lineTo(x3 + dw, y0)
        workPath.lineTo(x3 + dw * 0.34f, y0 + dh)
        c.drawPath(workPath, strokePaint)
        c.drawLine(x3 + dw * 0.46f, y0 + dh * 0.50f, x3 + dw * 0.88f, y0 + dh * 0.50f, strokePaint)
    }

    private fun drawDigit2(c: Canvas, x: Float, y: Float, dw: Float, dh: Float) {
        workPath.rewind()
        workPath.moveTo(x + dw * 0.08f, y + dh * 0.24f)
        workPath.quadTo(x + dw * 0.14f, y, x + dw * 0.52f, y)
        workPath.quadTo(x + dw, y, x + dw * 0.96f, y + dh * 0.28f)
        workPath.quadTo(x + dw * 0.92f, y + dh * 0.48f, x, y + dh)
        workPath.lineTo(x + dw, y + dh)
        c.drawPath(workPath, strokePaint)
    }

    companion object {
        private fun pseudoRand(seed: Int): Float {
            val x = sin(seed * 12.9898f + 78.233f) * 43758.547f
            return (x - floor(x)).coerceIn(0f, 1f)
        }

        /** Compact Compose thumbnail artwork for the 2027 HyperNova card in ThemePicker. */
        fun drawMiniPreview(scope: DrawScope) {
            val w = scope.size.width
            val h = scope.size.height
            if (w <= 1f || h <= 1f) return
            val center = Offset(w * 0.5f, h * 0.5f)
            val auraR = min(w, h) * 0.72f

            scope.drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x6600F0FF), Color(0x2EFF3BA7), Color.Transparent),
                    center = center,
                    radius = auraR,
                ),
                radius = auraR,
                center = center,
            )

            // Dual tilted orbital gyroscope rings
            val ringSize = Size(w * 0.72f, h * 0.34f)
            val ringTopLeft = Offset(center.x - ringSize.width / 2f, center.y - ringSize.height / 2f)
            scope.rotate(degrees = -16f, pivot = center) {
                scope.drawOval(
                    color = Color(0xAA00F0FF),
                    topLeft = ringTopLeft,
                    size = ringSize,
                    style = Stroke(width = 1.6f),
                )
            }
            scope.rotate(degrees = 18f, pivot = center) {
                scope.drawOval(
                    color = Color(0x99FF3BA7),
                    topLeft = ringTopLeft,
                    size = ringSize,
                    style = Stroke(width = 1.3f),
                )
            }

            // Crisp golden geometric '2027' emblem silhouette lines in center
            val dw = w * 0.08f
            val dh = h * 0.24f
            val gap = dw * 0.42f
            val totalW = dw * 4f + gap * 3f
            val x0 = center.x - totalW / 2f
            val y0 = center.y - dh / 2f
            val gold = Color(0xFFFFD86B)
            // '2'
            scope.drawLine(gold, Offset(x0, y0), Offset(x0 + dw, y0), strokeWidth = 1.8f, cap = StrokeCap.Round)
            scope.drawLine(gold, Offset(x0 + dw, y0), Offset(x0, y0 + dh), strokeWidth = 1.8f, cap = StrokeCap.Round)
            scope.drawLine(gold, Offset(x0, y0 + dh), Offset(x0 + dw, y0 + dh), strokeWidth = 1.8f, cap = StrokeCap.Round)
            // '0'
            val x1 = x0 + dw + gap
            scope.drawOval(gold, topLeft = Offset(x1, y0), size = Size(dw, dh), style = Stroke(width = 1.8f))
            // '2'
            val x2 = x0 + (dw + gap) * 2f
            scope.drawLine(gold, Offset(x2, y0), Offset(x2 + dw, y0), strokeWidth = 1.8f, cap = StrokeCap.Round)
            scope.drawLine(gold, Offset(x2 + dw, y0), Offset(x2, y0 + dh), strokeWidth = 1.8f, cap = StrokeCap.Round)
            scope.drawLine(gold, Offset(x2, y0 + dh), Offset(x2 + dw, y0 + dh), strokeWidth = 1.8f, cap = StrokeCap.Round)
            // '7'
            val x3 = x0 + (dw + gap) * 3f
            scope.drawLine(gold, Offset(x3, y0), Offset(x3 + dw, y0), strokeWidth = 1.8f, cap = StrokeCap.Round)
            scope.drawLine(gold, Offset(x3 + dw, y0), Offset(x3 + dw * 0.35f, y0 + dh), strokeWidth = 1.8f, cap = StrokeCap.Round)

            // Twinkling cosmic star sparks
            scope.drawCircle(Color(0xFF00F0FF), radius = 2.2f, center = Offset(w * 0.16f, h * 0.24f))
            scope.drawCircle(Color(0xFFFFD86B), radius = 2.0f, center = Offset(w * 0.84f, h * 0.28f))
            scope.drawCircle(Color(0xFFFF3BA7), radius = 1.8f, center = Offset(w * 0.24f, h * 0.78f))
        }
    }
}
