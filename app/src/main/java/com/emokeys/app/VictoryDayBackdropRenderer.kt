package com.emokeys.app

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import androidx.compose.ui.graphics.Path as ComposePath

/**
 * Zero-allocation 60fps procedural Canvas renderer for the Bangladesh 16 Dec (Bijoy Dibosh)
 * keyboard theme:
 *  • Deep emerald green atmosphere with warm crimson sun aura
 *  • 7-plane Jatiyo Smriti Soudho (National Martyrs' Memorial) architectural silhouette + reflection
 *  • Multi-strip sinusoidal waving Bangladesh flag with glowing crimson sun disc
 *  • Drifting red & emerald Victory embers that brighten with typing energy
 */
class VictoryDayBackdropRenderer(private val d: Float) {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val flagPath = Path()
    private val spireLeftPath = Path()
    private val spireRightPath = Path()

    private var cachedW = -1
    private var cachedH = -1
    private var bgShader: LinearGradient? = null
    private var glowShader: RadialGradient? = null
    private var cachedGlowX = -1f
    private var cachedGlowY = -1f

    fun draw(
        c: Canvas,
        w: Int,
        h: Int,
        stripBottomY: Float,
        nowMs: Long,
        touchEnergy: Float = 0f,
    ) {
        if (w <= 0 || h <= 0) return
        val wf = w.toFloat()
        val hf = h.toFloat()
        val phase = (nowMs % 60_000L) / 1000f
        val energy = touchEnergy.coerceIn(0f, 1.5f)

        // 1. Deep emerald sky-to-forest gradient
        if (bgShader == null || cachedW != w || cachedH != h) {
            bgShader = LinearGradient(
                0f, 0f, 0f, hf,
                intArrayOf(0xFF021F15.toInt(), 0xFF042E1E.toInt(), 0xFF01120C.toInt()),
                floatArrayOf(0f, 0.56f, 1f),
                Shader.TileMode.CLAMP,
            )
            cachedW = w
            cachedH = h
        }
        bgPaint.shader = bgShader
        c.drawRect(0f, 0f, wf, hf, bgPaint)
        bgPaint.shader = null

        val keyAreaTop = stripBottomY.coerceIn(0f, hf * 0.45f)
        val areaH = (hf - keyAreaTop).coerceAtLeast(40f * d)

        // 2. Crimson & emerald ambient horizon halo behind the memorial & flag
        val glowX = wf * 0.46f
        val glowY = keyAreaTop + areaH * 0.52f
        val glowR = wf * 0.44f
        if (glowShader == null || cachedGlowX != glowX || cachedGlowY != glowY) {
            glowShader = RadialGradient(
                glowX, glowY, glowR,
                intArrayOf(0x52F42A41, 0x2E008F68, 0x0001120C),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP,
            )
            cachedGlowX = glowX
            cachedGlowY = glowY
        }
        bgPaint.shader = glowShader
        bgPaint.alpha = (180 + (energy * 50f).toInt()).coerceIn(160, 255)
        c.drawCircle(glowX, glowY, glowR, bgPaint)
        bgPaint.alpha = 255
        bgPaint.shader = null

        // 3. Soft horizon mist band
        val horizonY = keyAreaTop + areaH * 0.86f
        fillPaint.color = withAlpha(0x1FE08A, (22 + (energy * 18f).toInt()).coerceIn(18, 55))
        c.drawRect(0f, horizonY - 2f * d, wf, hf, fillPaint)

        // 4. Rising crimson & emerald Victory embers (before centerpiece for clean depth)
        drawVictoryEmbers(c, wf, keyAreaTop, areaH, phase, energy)

        // 5. Right-side Jatiyo Smriti Soudho (7-plane National Martyrs' Memorial)
        val monumentCx = wf * 0.67f
        val monumentW = min(wf * 0.48f, areaH * 1.18f)
        val monumentH = areaH * 0.78f
        drawSmritiSoudho(c, monumentCx, horizonY, monumentW, monumentH, energy)

        // 6. Left-side waving Bangladesh flag with crimson sun disc
        val poleX = wf * 0.14f
        val poleTopY = keyAreaTop + areaH * 0.14f
        val poleBottomY = horizonY + 4f * d
        val flagW = min(wf * 0.34f, areaH * 0.92f)
        val flagH = flagW * 0.60f
        drawWavingFlag(c, poleX, poleTopY, poleBottomY, flagW, flagH, phase, energy)
    }

    private fun drawVictoryEmbers(
        c: Canvas,
        wf: Float,
        areaTop: Float,
        areaH: Float,
        phase: Float,
        energy: Float,
    ) {
        val count = 18
        fillPaint.style = Paint.Style.FILL
        for (i in 0 until count) {
            val seedX = pseudoRand(i * 19 + 5)
            val seedY = pseudoRand(i * 37 + 11)
            val speed = 0.045f + pseudoRand(i * 13 + 3) * 0.055f + energy * 0.025f
            val yProgress = (seedY + phase * speed) % 1f
            val sway = sin(phase * 1.6f + i * 1.3f) * (6f * d)
            val x = seedX * wf + sway
            val y = areaTop + areaH * (0.94f - yProgress * 0.90f)
            val r = (1.1f + (i % 3) * 0.65f) * d
            val col = when (i % 3) {
                0 -> 0xF42A41
                1 -> 0x1FE08A
                else -> 0xFFE6A3
            }
            val fade = sin(yProgress * PI.toFloat()).coerceIn(0.15f, 1f)
            val alpha = (fade * (85f + 80f * energy)).toInt().coerceIn(22, 200)
            fillPaint.color = withAlpha(col, alpha)
            c.drawCircle(x, y, r, fillPaint)
        }
    }

    private fun drawSmritiSoudho(
        c: Canvas,
        cx: Float,
        baseY: Float,
        totalW: Float,
        totalH: Float,
        energy: Float,
    ) {
        // Scaled proportions for the 7 iconic triangular planes (outermost 6 -> innermost 0)
        val widthFracs = floatArrayOf(0.14f, 0.25f, 0.38f, 0.52f, 0.67f, 0.83f, 1.00f)
        val heightFracs = floatArrayOf(1.00f, 0.88f, 0.76f, 0.64f, 0.52f, 0.40f, 0.28f)

        val rimAlpha = (145 + (energy * 65f).toInt()).coerceIn(130, 235)
        for (idx in 6 downTo 0) {
            val halfW = (totalW * widthFracs[idx]) * 0.5f
            val h = totalH * heightFracs[idx]
            val apexY = baseY - h

            // Left lit facade
            spireLeftPath.rewind()
            spireLeftPath.moveTo(cx - halfW, baseY)
            spireLeftPath.lineTo(cx, apexY)
            spireLeftPath.lineTo(cx, baseY)
            spireLeftPath.close()
            val leftCol = if (idx == 0) 0xFF1A6B4D.toInt() else mixColor(0xFF0A3A28.toInt(), 0xFF186246.toInt(), (6 - idx) / 6f)
            fillPaint.color = withAlpha(leftCol, 224)
            c.drawPath(spireLeftPath, fillPaint)

            // Right shaded facade
            spireRightPath.rewind()
            spireRightPath.moveTo(cx, apexY)
            spireRightPath.lineTo(cx + halfW, baseY)
            spireRightPath.lineTo(cx, baseY)
            spireRightPath.close()
            val rightCol = if (idx == 0) 0xFF0B3C2B.toInt() else mixColor(0xFF042217.toInt(), 0xFF0D4530.toInt(), (6 - idx) / 6f)
            fillPaint.color = withAlpha(rightCol, 232)
            c.drawPath(spireRightPath, fillPaint)

            // Crisp architectural rim line (inner central spire highlighted with subtle crimson-emerald glow)
            strokePaint.strokeWidth = if (idx == 0) 1.5f * d else 1.0f * d
            strokePaint.color = if (idx <= 1) {
                withAlpha(0x30F29D, rimAlpha)
            } else {
                withAlpha(0x19C278, (rimAlpha * 0.72f).toInt())
            }
            c.drawLine(cx - halfW, baseY, cx, apexY, strokePaint)
            c.drawLine(cx, apexY, cx + halfW, baseY, strokePaint)
        }

        // Subtle crimson glow at the memorial crown tip
        fillPaint.color = withAlpha(0xF42A41, (90 + (energy * 90f).toInt()).coerceIn(70, 210))
        c.drawCircle(cx, baseY - totalH, 3.2f * d, fillPaint)

        // Stepped memorial plaza plinth
        fillPaint.color = withAlpha(0x0D422E, 215)
        c.drawRect(cx - totalW * 0.56f, baseY, cx + totalW * 0.56f, baseY + 3.2f * d, fillPaint)
        strokePaint.strokeWidth = 1.0f * d
        strokePaint.color = withAlpha(0x28DF8F, 145)
        c.drawLine(cx - totalW * 0.58f, baseY, cx + totalW * 0.58f, baseY, strokePaint)

        // Soft reflecting pool shimmer beneath baseY
        fillPaint.color = withAlpha(0xF42A41, 24)
        c.drawRect(cx - totalW * 0.24f, baseY + 4f * d, cx + totalW * 0.24f, baseY + 6.5f * d, fillPaint)
        fillPaint.color = withAlpha(0x1FE08A, 22)
        c.drawRect(cx - totalW * 0.42f, baseY + 7.5f * d, cx + totalW * 0.42f, baseY + 9.5f * d, fillPaint)
    }

    private fun drawWavingFlag(
        c: Canvas,
        poleX: Float,
        poleTopY: Float,
        poleBottomY: Float,
        flagW: Float,
        flagH: Float,
        phase: Float,
        energy: Float,
    ) {
        // Pole shadow & brushed steel mast
        strokePaint.strokeWidth = 2.6f * d
        strokePaint.color = withAlpha(0xD8EFE2, 220)
        c.drawLine(poleX, poleTopY, poleX, poleBottomY, strokePaint)

        // Golden finial orb on top of flagpole
        fillPaint.color = withAlpha(0xFFD56B, 240)
        c.drawCircle(poleX, poleTopY - 1.5f * d, 3.2f * d, fillPaint)

        // Build top & bottom waving spline contour across SEGMENTS strips
        val segments = 16
        val topOffset = poleTopY + 3f * d
        val waveAmp = flagH * (0.105f + energy * 0.03f)
        val stepW = flagW / segments

        // 1. Flag cloth dark emerald base silhouette + waving highlight bands
        flagPath.rewind()
        for (i in 0..segments) {
            val t = i / segments.toFloat()
            val x = poleX + t * flagW
            val dy = sin(phase * 3.2f - t * 4.6f) * waveAmp * t
            val y = topOffset + dy
            if (i == 0) flagPath.moveTo(x, y) else flagPath.lineTo(x, y)
        }
        for (i in segments downTo 0) {
            val t = i / segments.toFloat()
            val x = poleX + t * flagW
            val dy = sin(phase * 3.2f - t * 4.6f + 0.35f) * waveAmp * t
            val y = topOffset + flagH + dy
            flagPath.lineTo(x, y)
        }
        flagPath.close()

        fillPaint.color = 0xE8006A4E.toInt()
        c.drawPath(flagPath, fillPaint)

        // Dynamic light & shadow folds along the cloth
        for (i in 0 until segments) {
            val t0 = i / segments.toFloat()
            val t1 = (i + 1) / segments.toFloat()
            val x0 = poleX + t0 * flagW
            val x1 = x0 + stepW + 0.5f
            val dy0Top = sin(phase * 3.2f - t0 * 4.6f) * waveAmp * t0
            val dy1Top = sin(phase * 3.2f - t1 * 4.6f) * waveAmp * t1
            val dy0Bot = sin(phase * 3.2f - t0 * 4.6f + 0.35f) * waveAmp * t0
            val dy1Bot = sin(phase * 3.2f - t1 * 4.6f + 0.35f) * waveAmp * t1

            val foldCos = cos(phase * 3.2f - t0 * 4.6f)
            if (foldCos > 0.08f) {
                flagPath.rewind()
                flagPath.moveTo(x0, topOffset + dy0Top)
                flagPath.lineTo(x1, topOffset + dy1Top)
                flagPath.lineTo(x1, topOffset + flagH + dy1Bot)
                flagPath.lineTo(x0, topOffset + flagH + dy0Bot)
                flagPath.close()
                fillPaint.color = withAlpha(0x28E096, (foldCos * 52f * t0).toInt().coerceIn(4, 58))
                c.drawPath(flagPath, fillPaint)
            }
        }

        // Outer glowing cloth rim
        strokePaint.strokeWidth = 1.05f * d
        strokePaint.color = withAlpha(0x26E896, 145)
        flagPath.rewind()
        for (i in 0..segments) {
            val t = i / segments.toFloat()
            val x = poleX + t * flagW
            val dy = sin(phase * 3.2f - t * 4.6f) * waveAmp * t
            val y = topOffset + dy
            if (i == 0) flagPath.moveTo(x, y) else flagPath.lineTo(x, y)
        }
        for (i in segments downTo 0) {
            val t = i / segments.toFloat()
            val x = poleX + t * flagW
            val dy = sin(phase * 3.2f - t * 4.6f + 0.35f) * waveAmp * t
            val y = topOffset + flagH + dy
            flagPath.lineTo(x, y)
        }
        flagPath.close()
        c.drawPath(flagPath, strokePaint)

        // 2. Crimson Sun Disc (9/20 horizontal ratio, following cloth wave!)
        val sunT = 0.45f
        val sunWave = sin(phase * 3.2f - sunT * 4.6f) * waveAmp * sunT
        val sunX = poleX + flagW * sunT
        val sunY = topOffset + flagH * 0.50f + sunWave
        val sunR = flagH * 0.31f

        // Crimson outer glow
        fillPaint.color = withAlpha(0xF42A41, (75 + (energy * 75f).toInt()).coerceIn(60, 185))
        c.drawCircle(sunX, sunY, sunR * 1.48f, fillPaint)

        // Crisp flag crimson circle (#F42A41)
        fillPaint.color = 0xFFF42A41.toInt()
        c.drawCircle(sunX, sunY, sunR, fillPaint)
    }

    companion object {
        private fun pseudoRand(seed: Int): Float {
            val x = sin(seed * 12.9898f + 78.233f) * 43758.547f
            return (x - kotlin.math.floor(x)).coerceIn(0f, 1f)
        }

        /** Compact Compose thumbnail art for ThemePicker's Bijoy 16 Dec card. */
        fun drawMiniPreview(scope: DrawScope) {
            val w = scope.size.width
            val h = scope.size.height
            if (w <= 1f || h <= 1f) return

            // Radial crimson-emerald horizon aura
            scope.drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x66F42A41), Color(0x28008F68), Color.Transparent),
                    center = Offset(w * 0.44f, h * 0.48f),
                    radius = w * 0.54f,
                ),
                radius = w * 0.54f,
                center = Offset(w * 0.44f, h * 0.48f),
            )

            // Mini waving Bangladesh flag on left
            val poleX = w * 0.14f
            val flagTop = h * 0.16f
            val flagW = w * 0.36f
            val flagH = h * 0.46f
            scope.drawLine(
                color = Color(0xFFD6EFE2),
                start = Offset(poleX, flagTop),
                end = Offset(poleX, h * 0.86f),
                strokeWidth = 2.0f,
            )
            val cloth = ComposePath().apply {
                moveTo(poleX, flagTop)
                quadraticBezierTo(poleX + flagW * 0.45f, flagTop - flagH * 0.10f, poleX + flagW, flagTop + flagH * 0.08f)
                lineTo(poleX + flagW, flagTop + flagH * 1.06f)
                quadraticBezierTo(poleX + flagW * 0.45f, flagTop + flagH * 0.88f, poleX, flagTop + flagH)
                close()
            }
            scope.drawPath(cloth, color = Color(0xEB006A4E))
            scope.drawCircle(
                color = Color(0xFFF42A41),
                radius = flagH * 0.30f,
                center = Offset(poleX + flagW * 0.45f, flagTop + flagH * 0.48f),
            )

            // Mini 7-plane Smriti Soudho silhouette on right
            val monCx = w * 0.72f
            val monBaseY = h * 0.86f
            val monW = w * 0.42f
            val monH = h * 0.70f
            val wFracs = floatArrayOf(0.18f, 0.36f, 0.58f, 0.80f, 1.00f)
            val hFracs = floatArrayOf(1.00f, 0.80f, 0.60f, 0.42f, 0.25f)
            for (idx in 4 downTo 0) {
                val hw = (monW * wFracs[idx]) * 0.5f
                val sh = monH * hFracs[idx]
                val spire = ComposePath().apply {
                    moveTo(monCx - hw, monBaseY)
                    lineTo(monCx, monBaseY - sh)
                    lineTo(monCx + hw, monBaseY)
                    close()
                }
                scope.drawPath(
                    spire,
                    color = if (idx == 0) Color(0xEE186B4C) else Color(0xDF083A27),
                )
                scope.drawPath(
                    spire,
                    color = Color(0xAA2CE896),
                    style = Stroke(width = 1.2f),
                )
            }
            scope.drawCircle(
                color = Color(0xFFF42A41),
                radius = 2.6f,
                center = Offset(monCx, monBaseY - monH),
            )
            // Sparkling crimson & emerald embers
            scope.drawCircle(Color(0xCCF42A41), radius = 2.2f, center = Offset(w * 0.54f, h * 0.22f))
            scope.drawCircle(Color(0xCC1FE08A), radius = 2.0f, center = Offset(w * 0.88f, h * 0.26f))
            scope.drawCircle(Color(0xAAFFE6A3), radius = 1.7f, center = Offset(w * 0.34f, h * 0.74f))
        }
    }
}
