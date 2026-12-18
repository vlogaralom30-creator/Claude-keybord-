package com.emokeys.app

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import androidx.compose.ui.graphics.Path as ComposePath

/**
 * Zero-allocation 60fps procedural Canvas renderer for Bangladesh's festival themes
 * (excluding 16 Dec which uses [VictoryDayBackdropRenderer]):
 *  - [Themes.BD_21FEB_ID]: Amar Ekushey (Shaheed Minar, crimson sun, drifting Bangla glyphs & petals)
 *  - [Themes.BD_26MAR_ID]: 26 Mar Independence Day (emerald dawn & multi-stage crimson-gold fireworks)
 *  - [Themes.BD_BOISHAKH_ID]: Pohela Boishakh (rotating Alpona mandala & drifting crimson-marigold petals)
 *  - [Themes.BD_EID_ID]: Eid Mubarak (Hilal crescent moon, mosque horizon, swaying Fanoos lanterns & stars)
 *  - [Themes.BD_PUJA_ID]: Sharodiyo Puja (flickering golden Diyas, sindoor lotus aura & Shiuli petals)
 *  - [Themes.BD_NOBANNO_ID]: Nobanno Bengal (harvest moon, swaying golden paddy stalks & fireflies)
 */
class FestivalBackdropRenderer(private val d: Float) {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val workPath = Path()
    private val workPath2 = Path()
    private val workRect = RectF()

    private var cachedW = -1
    private var cachedH = -1
    private var cachedThemeId = ""
    private var bgShader: LinearGradient? = null
    private var glowShader: RadialGradient? = null
    private var glowCx = -1f
    private var glowCy = -1f
    private var glowR = -1f

    fun draw(
        c: Canvas,
        themeId: String,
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
        val keyAreaTop = stripBottomY.coerceIn(0f, hf * 0.45f)
        val areaH = (hf - keyAreaTop).coerceAtLeast(40f * d)

        ensureBgGradient(themeId, w, h, wf, hf)
        bgPaint.shader = bgShader
        c.drawRect(0f, 0f, wf, hf, bgPaint)
        bgPaint.shader = null

        when (themeId) {
            Themes.BD_21FEB_ID -> drawEkushey21Feb(c, wf, hf, keyAreaTop, areaH, phase, energy)
            Themes.BD_26MAR_ID -> drawIndependence26Mar(c, wf, hf, keyAreaTop, areaH, phase, energy)
            Themes.BD_BOISHAKH_ID -> drawPohelaBoishakh(c, wf, hf, keyAreaTop, areaH, phase, energy)
            Themes.BD_EID_ID -> drawEidMubarak(c, wf, hf, keyAreaTop, areaH, phase, energy)
            Themes.BD_PUJA_ID -> drawSharodiyoPuja(c, wf, hf, keyAreaTop, areaH, phase, energy)
            Themes.BD_NOBANNO_ID -> drawNobannoHarvest(c, wf, hf, keyAreaTop, areaH, phase, energy)
        }
    }

    private fun ensureBgGradient(themeId: String, w: Int, h: Int, wf: Float, hf: Float) {
        if (bgShader != null && cachedW == w && cachedH == h && cachedThemeId == themeId) return
        val (top, mid, bot) = when (themeId) {
            Themes.BD_21FEB_ID -> Triple(0xFF1A202E.toInt(), 0xFF10141F.toInt(), 0xFF080A10.toInt())
            Themes.BD_26MAR_ID -> Triple(0xFF021A12.toInt(), 0xFF052E21.toInt(), 0xFF03140D.toInt())
            Themes.BD_BOISHAKH_ID -> Triple(0xFF5C0D19.toInt(), 0xFF3E0810.toInt(), 0xFF1F0407.toInt())
            Themes.BD_EID_ID -> Triple(0xFF0A203E.toInt(), 0xFF061326.toInt(), 0xFF030914.toInt())
            Themes.BD_PUJA_ID -> Triple(0xFF4C1022.toInt(), 0xFF340A17.toInt(), 0xFF19050B.toInt())
            else -> Triple(0xFF283D12.toInt(), 0xFF19270B.toInt(), 0xFF0C1405.toInt())
        }
        bgShader = LinearGradient(
            0f, 0f, 0f, hf,
            intArrayOf(top, mid, bot),
            floatArrayOf(0f, 0.56f, 1f),
            Shader.TileMode.CLAMP,
        )
        glowShader = null
        cachedW = w
        cachedH = h
        cachedThemeId = themeId
    }

    private fun drawRadialAura(
        c: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        innerColor: Int,
        midColor: Int,
        alpha: Int,
    ) {
        if (glowShader == null || glowCx != cx || glowCy != cy || glowR != radius) {
            glowShader = RadialGradient(
                cx, cy, radius.coerceAtLeast(8f),
                intArrayOf(innerColor, midColor, 0x00000000),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP,
            )
            glowCx = cx
            glowCy = cy
            glowR = radius
        }
        bgPaint.shader = glowShader
        bgPaint.alpha = alpha.coerceIn(20, 255)
        c.drawCircle(cx, cy, radius, bgPaint)
        bgPaint.alpha = 255
        bgPaint.shader = null
    }

    // ==================== 1. 21 FEB AMAR EKUSHEY (SHAHEED MINAR) ====================

    private fun drawEkushey21Feb(
        c: Canvas,
        wf: Float,
        hf: Float,
        areaTop: Float,
        areaH: Float,
        phase: Float,
        energy: Float,
    ) {
        val horizonY = areaTop + areaH * 0.87f
        val minarCx = wf * 0.54f
        val sunY = horizonY - areaH * 0.30f
        val sunR = min(wf * 0.14f, areaH * 0.30f)

        // Crimson sun disc glowing behind the Shaheed Minar
        drawRadialAura(
            c, minarCx, sunY, sunR * 2.6f,
            0x66E53935, 0x24FF8A80,
            alpha = 185 + (energy * 50f).toInt(),
        )
        fillPaint.color = withAlpha(0xE53935, (195 + (energy * 45f).toInt()).coerceIn(180, 245))
        c.drawCircle(minarCx, sunY, sunR, fillPaint)

        // Subtle mist plinth band
        fillPaint.color = withAlpha(0xCBD5E1, 22)
        c.drawRect(0f, horizonY, wf, hf, fillPaint)

        // 5-column Central Shaheed Minar silhouette
        val minarW = min(wf * 0.44f, areaH * 0.98f)
        val minarH = areaH * 0.72f
        val colOffsets = floatArrayOf(-0.38f, -0.21f, 0f, 0.21f, 0.38f)
        val colHeights = floatArrayOf(0.56f, 0.74f, 0.98f, 0.74f, 0.56f)
        val colWidths = floatArrayOf(0.08f, 0.095f, 0.17f, 0.095f, 0.08f)

        for (i in colOffsets.indices) {
            val colX = minarCx + minarW * colOffsets[i]
            val colH = minarH * colHeights[i]
            val colW = minarW * colWidths[i]
            val topY = horizonY - colH
            val isCenter = i == 2

            if (isCenter) {
                // Iconic forward-bent mother pillar (bent top crown)
                val bendY = topY + colH * 0.22f
                val bendX = colX - colW * 0.35f
                workPath.rewind()
                workPath.moveTo(colX - colW * 0.52f, horizonY)
                workPath.lineTo(colX - colW * 0.52f, bendY)
                workPath.lineTo(bendX - colW * 0.30f, topY)
                workPath.lineTo(bendX + colW * 0.58f, topY + colH * 0.04f)
                workPath.lineTo(colX + colW * 0.52f, bendY)
                workPath.lineTo(colX + colW * 0.52f, horizonY)
                workPath.close()
                fillPaint.color = withAlpha(0xDCE4F0, 222)
                c.drawPath(workPath, fillPaint)

                // Dark vertical inner mullions inside center frame
                strokePaint.strokeWidth = 1.4f * d
                strokePaint.color = withAlpha(0x161B26, 210)
                c.drawLine(colX - colW * 0.16f, horizonY, colX - colW * 0.16f, bendY, strokePaint)
                c.drawLine(colX + colW * 0.16f, horizonY, colX + colW * 0.16f, bendY, strokePaint)
            } else {
                val topShift = if (i < 2) colW * 0.12f else -colW * 0.12f
                workPath.rewind()
                workPath.moveTo(colX - colW * 0.5f, horizonY)
                workPath.lineTo(colX - colW * 0.48f + topShift, topY)
                workPath.lineTo(colX + colW * 0.48f + topShift, topY)
                workPath.lineTo(colX + colW * 0.5f, horizonY)
                workPath.close()
                fillPaint.color = withAlpha(0xB8C6DA, 205)
                c.drawPath(workPath, fillPaint)
            }
        }
        // Plinth line
        fillPaint.color = withAlpha(0xE2E8F0, 210)
        c.drawRect(minarCx - minarW * 0.54f, horizonY, minarCx + minarW * 0.54f, horizonY + 3.2f * d, fillPaint)

        // Floating Bangla alphabet wisps (অ আ ক খ ঙ য়) on left + drifting crimson/white wreath petals
        glyphPaint.textSize = 13f * d
        for (i in EKUSHEY_GLYPHS.indices) {
            val seedX = pseudoRand(i * 29 + 7)
            val progress = (pseudoRand(i * 41 + 3) + phase * (0.04f + i * 0.004f)) % 1f
            val gx = wf * (0.08f + seedX * 0.30f) + sin(phase * 1.1f + i) * 7f * d
            val gy = areaTop + areaH * (0.90f - progress * 0.80f)
            val alpha = (sin(progress * PI.toFloat()).coerceIn(0f, 1f) * (95f + energy * 65f)).toInt().coerceIn(18, 175)
            glyphPaint.color = withAlpha(if (i % 2 == 0) 0xF8FAFC else 0xFF8A80, alpha)
            c.drawText(EKUSHEY_GLYPHS[i], gx, gy, glyphPaint)
        }

        // Falling crimson & white tribute petals
        for (i in 0 until 14) {
            val seedX = pseudoRand(i * 17 + 13)
            val progress = (pseudoRand(i * 31 + 5) + phase * (0.055f + (i % 3) * 0.014f)) % 1f
            val px = seedX * wf + sin(phase * 1.8f + i * 1.4f) * 9f * d
            val py = areaTop + areaH * (0.05f + progress * 0.88f)
            val alpha = (sin(progress * PI.toFloat()).coerceIn(0f, 1f) * (110f + energy * 65f)).toInt().coerceIn(22, 200)
            fillPaint.color = withAlpha(if (i % 3 == 0) 0xE53935 else 0xF8FAFC, alpha)
            c.save()
            c.translate(px, py)
            c.rotate(phase * 42f + i * 28f)
            workRect.set(-2.8f * d, -1.5f * d, 2.8f * d, 1.5f * d)
            c.drawOval(workRect, fillPaint)
            c.restore()
        }
    }

    // ==================== 2. 26 MARCH INDEPENDENCE DAY (FIREWORKS & DAWN) ====================

    private fun drawIndependence26Mar(
        c: Canvas,
        wf: Float,
        hf: Float,
        areaTop: Float,
        areaH: Float,
        phase: Float,
        energy: Float,
    ) {
        val horizonY = areaTop + areaH * 0.88f
        val sunCx = wf * 0.50f
        drawRadialAura(
            c, sunCx, horizonY - areaH * 0.06f, wf * 0.48f,
            0x60FFD54F, 0x36F42A41,
            alpha = 190 + (energy * 55f).toInt(),
        )

        // Subtle emerald horizon hills silhouette
        workPath.rewind()
        workPath.moveTo(0f, hf)
        workPath.lineTo(0f, horizonY)
        workPath.quadTo(wf * 0.25f, horizonY - 12f * d, wf * 0.52f, horizonY - 4f * d)
        workPath.quadTo(wf * 0.78f, horizonY + 5f * d, wf, horizonY - 10f * d)
        workPath.lineTo(wf, hf)
        workPath.close()
        fillPaint.color = withAlpha(0x031B12, 225)
        c.drawPath(workPath, fillPaint)

        // 4 staggered 60fps firework shells bursting across the sky
        val burstSpecs = arrayOf(
            floatArrayOf(0.22f, 0.34f, 0.00f, 0.90f),
            floatArrayOf(0.76f, 0.30f, 0.28f, 1.00f),
            floatArrayOf(0.48f, 0.24f, 0.56f, 1.08f),
            floatArrayOf(0.62f, 0.44f, 0.78f, 0.78f),
        )
        val paletteCols = intArrayOf(0xF42A41, 0xFFD54F, 0x26F09A)
        for ((idx, spec) in burstSpecs.withIndex()) {
            val cycle = (phase * 0.48f + spec[2]) % 1f
            val bx = wf * spec[0]
            val by = areaTop + areaH * spec[1]
            val maxR = min(wf * 0.16f, areaH * 0.42f) * spec[3] * (1f + energy * 0.14f)

            if (cycle < 0.22f) {
                // Rising firework rocket trail
                val rt = cycle / 0.22f
                val ry = horizonY - (horizonY - by) * rt
                strokePaint.strokeWidth = 1.6f * d
                strokePaint.color = withAlpha(0xFFE082, (200 * (1f - rt * 0.25f)).toInt())
                c.drawLine(bx, ry + 14f * d, bx, ry, strokePaint)
                fillPaint.color = withAlpha(0xFFFFFF, 220)
                c.drawCircle(bx, ry, 2.2f * d, fillPaint)
            } else {
                // Radial burst spokes + glowing ember tips
                val bt = (cycle - 0.22f) / 0.78f
                val r = maxR * (0.20f + bt * 0.80f)
                val fade = (1f - bt).coerceIn(0f, 1f)
                val alpha = (fade * (215f + energy * 35f)).toInt().coerceIn(0, 255)
                val mainCol = paletteCols[idx % paletteCols.size]
                val secCol = paletteCols[(idx + 1) % paletteCols.size]

                val spokes = 14
                strokePaint.strokeWidth = 1.35f * d
                for (s in 0 until spokes) {
                    val ang = (s / spokes.toFloat()) * (PI.toFloat() * 2f) + idx * 0.3f
                    val innerR = r * 0.35f
                    val tipR = r * (if (s % 2 == 0) 1f else 0.74f)
                    val gravY = bt * bt * 10f * d
                    val sx = bx + cos(ang) * innerR
                    val sy = by + sin(ang) * innerR + gravY * 0.4f
                    val ex = bx + cos(ang) * tipR
                    val ey = by + sin(ang) * tipR + gravY
                    strokePaint.color = withAlpha(if (s % 2 == 0) mainCol else secCol, (alpha * 0.78f).toInt())
                    c.drawLine(sx, sy, ex, ey, strokePaint)
                    fillPaint.color = withAlpha(if (s % 2 == 0) 0xFFF8E1 else mainCol, alpha)
                    c.drawCircle(ex, ey, (1.9f - bt * 0.7f) * d, fillPaint)
                }
            }
        }
    }

    // ==================== 3. POHELA BOISHAKH (ROTATING ALPONA & PETALS) ====================

    private fun drawPohelaBoishakh(
        c: Canvas,
        wf: Float,
        hf: Float,
        areaTop: Float,
        areaH: Float,
        phase: Float,
        energy: Float,
    ) {
        val cx = wf * 0.50f
        val cy = areaTop + areaH * 0.52f
        val r = min(wf * 0.26f, areaH * 0.44f)

        drawRadialAura(
            c, cx, cy, r * 2.2f,
            0x60FFB300, 0x30FF3D3D,
            alpha = 185 + (energy * 55f).toInt(),
        )

        // Outer counter-rotating dotted Alpona ring
        val outerSpin = -phase * 14f
        val dotCount = 24
        for (i in 0 until dotCount) {
            val ang = Math.toRadians((i * (360f / dotCount) + outerSpin).toDouble())
            val dx = cx + cos(ang).toFloat() * (r * 1.18f)
            val dy = cy + sin(ang).toFloat() * (r * 1.18f)
            fillPaint.color = withAlpha(if (i % 2 == 0) 0xFFF8E1 else 0xFFB300, 180)
            c.drawCircle(dx, dy, (if (i % 2 == 0) 2.2f else 1.5f) * d, fillPaint)
        }

        // Main rotating 12-petal Bengali Alpona mandala
        c.save()
        c.translate(cx, cy)
        c.rotate(phase * 18f)
        val petals = 12
        for (i in 0 until petals) {
            c.save()
            c.rotate(i * (360f / petals))
            // Crimson-gold scalloped petal
            workPath.rewind()
            workPath.moveTo(0f, -r * 0.30f)
            workPath.quadTo(r * 0.20f, -r * 0.68f, 0f, -r)
            workPath.quadTo(-r * 0.20f, -r * 0.68f, 0f, -r * 0.30f)
            workPath.close()
            fillPaint.color = withAlpha(if (i % 2 == 0) 0xFFB300 else 0xFFF8E1, (95 + energy * 45f).toInt().coerceIn(80, 170))
            c.drawPath(workPath, fillPaint)
            strokePaint.strokeWidth = 1.25f * d
            strokePaint.color = withAlpha(0xFFE082, 200)
            c.drawPath(workPath, strokePaint)
            c.restore()
        }
        // Inner white & vermilion rings
        strokePaint.strokeWidth = 1.6f * d
        strokePaint.color = withAlpha(0xFFFDF5, 200)
        c.drawCircle(0f, 0f, r * 0.34f, strokePaint)
        fillPaint.color = withAlpha(0xD32F2F, 215)
        c.drawCircle(0f, 0f, r * 0.24f, fillPaint)
        fillPaint.color = withAlpha(0xFFD54F, 230)
        c.drawCircle(0f, 0f, r * 0.11f, fillPaint)
        c.restore()

        // Drifting marigold & crimson Boishakh petals
        for (i in 0 until 16) {
            val seedX = pseudoRand(i * 23 + 9)
            val progress = (pseudoRand(i * 43 + 17) + phase * (0.05f + (i % 3) * 0.015f)) % 1f
            val px = seedX * wf + sin(phase * 2.1f + i * 1.2f) * 10f * d
            val py = areaTop + areaH * (0.06f + progress * 0.88f)
            val alpha = (sin(progress * PI.toFloat()).coerceIn(0f, 1f) * (120f + energy * 60f)).toInt().coerceIn(24, 210)
            fillPaint.color = withAlpha(if (i % 2 == 0) 0xFFB300 else 0xFF5252, alpha)
            c.save()
            c.translate(px, py)
            c.rotate(phase * 55f + i * 32f)
            workRect.set(-3.2f * d, -1.7f * d, 3.2f * d, 1.7f * d)
            c.drawOval(workRect, fillPaint)
            c.restore()
        }
    }

    // ==================== 4. EID MUBARAK (CRESCENT, FANOOS LANTERNS & STARS) ====================

    private fun drawEidMubarak(
        c: Canvas,
        wf: Float,
        hf: Float,
        areaTop: Float,
        areaH: Float,
        phase: Float,
        energy: Float,
    ) {
        val moonCx = wf * 0.24f
        val moonCy = areaTop + areaH * 0.34f
        val moonR = min(wf * 0.11f, areaH * 0.24f)

        // Warm golden lunar aura
        drawRadialAura(
            c, moonCx, moonCy, moonR * 3.2f,
            0x62FFD54F, 0x24FFB300,
            alpha = 185 + (energy * 50f).toInt(),
        )

        // Twinkling 8-point & circular stars
        for (i in 0 until 16) {
            val sx = wf * (0.06f + pseudoRand(i * 31 + 3) * 0.88f)
            val sy = areaTop + areaH * (0.08f + pseudoRand(i * 19 + 11) * 0.54f)
            val twinkle = 0.35f + 0.65f * (0.5f + 0.5f * sin(phase * 2.8f + i * 1.9f))
            val alpha = (twinkle * (145f + energy * 65f)).toInt().coerceIn(30, 230)
            val sr = (1.3f + (i % 3) * 0.7f) * d * (0.8f + twinkle * 0.35f)
            fillPaint.color = withAlpha(0xFFF3C1, alpha)
            c.drawCircle(sx, sy, sr, fillPaint)
            if (i % 4 == 0) {
                strokePaint.strokeWidth = 0.9f * d
                strokePaint.color = withAlpha(0xFFE082, alpha)
                c.drawLine(sx - sr * 2.2f, sy, sx + sr * 2.2f, sy, strokePaint)
                c.drawLine(sx, sy - sr * 2.2f, sx, sy + sr * 2.2f, strokePaint)
            }
        }

        // Crisp glowing Hilal crescent moon using even-odd clip path? Even simpler: path difference or layered arcs!
        // Build crescent path accurately with 2 circular arcs
        val innerR = moonR * 0.86f
        val offsetX = moonR * 0.38f
        val offsetY = -moonR * 0.14f
        fillPaint.color = 0xFFFFD54F.toInt()
        c.drawCircle(moonCx, moonCy, moonR, fillPaint)
        fillPaint.color = 0xFF091B35.toInt()
        c.drawCircle(moonCx + offsetX, moonCy + offsetY, innerR, fillPaint)
        // Bright star tucked near crescent horn
        fillPaint.color = withAlpha(0xFFF8E1, 240)
        c.drawCircle(moonCx + moonR * 0.56f, moonCy - moonR * 0.18f, 2.3f * d, fillPaint)

        // Subtle mosque dome & minaret silhouette along bottom right horizon
        val baseY = areaTop + areaH * 0.90f
        fillPaint.color = withAlpha(0x040D1B, 235)
        c.drawRect(0f, baseY, wf, hf, fillPaint)
        val domeCx = wf * 0.50f
        val domeR = min(wf * 0.13f, areaH * 0.25f)
        workRect.set(domeCx - domeR, baseY - domeR * 1.15f, domeCx + domeR, baseY + domeR * 0.35f)
        c.drawArc(workRect, 180f, 180f, true, fillPaint)
        // Left & right minarets
        val minW = 6f * d
        c.drawRect(domeCx - domeR * 1.55f - minW * 0.5f, baseY - domeR * 1.55f, domeCx - domeR * 1.55f + minW * 0.5f, baseY, fillPaint)
        c.drawRect(domeCx + domeR * 1.55f - minW * 0.5f, baseY - domeR * 1.55f, domeCx + domeR * 1.55f + minW * 0.5f, baseY, fillPaint)

        // Two swaying golden Fanoos lanterns on the right
        drawSwayingLantern(c, wf * 0.72f, areaTop, areaH * 0.42f, 11f * d, phase, 0f, energy)
        drawSwayingLantern(c, wf * 0.86f, areaTop, areaH * 0.31f, 8.5f * d, phase * 1.15f, 1.4f, energy)
    }

    private fun drawSwayingLantern(
        c: Canvas,
        anchorX: Float,
        anchorY: Float,
        cordLen: Float,
        bodyR: Float,
        phase: Float,
        phaseOffset: Float,
        energy: Float,
    ) {
        val swayDeg = sin(phase * 1.6f + phaseOffset) * (5.5f + energy * 2.5f)
        c.save()
        c.translate(anchorX, anchorY)
        c.rotate(swayDeg)

        // Hanging cord
        strokePaint.strokeWidth = 1.2f * d
        strokePaint.color = withAlpha(0xFFD54F, 185)
        c.drawLine(0f, 0f, 0f, cordLen, strokePaint)

        val cy = cordLen + bodyR * 1.05f
        // Warm glow around lantern core
        fillPaint.color = withAlpha(0xFFB300, (68 + energy * 45f).toInt().coerceIn(55, 130))
        c.drawCircle(0f, cy, bodyR * 1.85f, fillPaint)

        // Hexagonal Fanoos lantern silhouette + lit amber glass core
        workPath.rewind()
        workPath.moveTo(0f, cy - bodyR * 1.15f)
        workPath.lineTo(bodyR * 0.72f, cy - bodyR * 0.45f)
        workPath.lineTo(bodyR * 0.54f, cy + bodyR * 0.82f)
        workPath.lineTo(0f, cy + bodyR * 1.12f)
        workPath.lineTo(-bodyR * 0.54f, cy + bodyR * 0.82f)
        workPath.lineTo(-bodyR * 0.72f, cy - bodyR * 0.45f)
        workPath.close()
        fillPaint.color = withAlpha(0xFFE082, 225)
        c.drawPath(workPath, fillPaint)

        strokePaint.strokeWidth = 1.3f * d
        strokePaint.color = withAlpha(0xB26A00, 230)
        c.drawPath(workPath, strokePaint)
        c.drawLine(0f, cy - bodyR * 1.15f, 0f, cy + bodyR * 1.12f, strokePaint)
        c.restore()
    }

    // ==================== 5. SHARODIYO PUJA (FLICKERING DIYAS & SHIULI) ====================

    private fun drawSharodiyoPuja(
        c: Canvas,
        wf: Float,
        hf: Float,
        areaTop: Float,
        areaH: Float,
        phase: Float,
        energy: Float,
    ) {
        val lotusCx = wf * 0.50f
        val lotusCy = areaTop + areaH * 0.46f
        val lotusR = min(wf * 0.22f, areaH * 0.36f)

        // Warm sindoor-amber glow
        drawRadialAura(
            c, lotusCx, lotusCy, lotusR * 2.5f,
            0x58FF6D00, 0x2AFFC107,
            alpha = 185 + (energy * 50f).toInt(),
        )

        // Subtle glowing Lotus silhouette in background center
        val petalAngles = floatArrayOf(-56f, -28f, 0f, 28f, 56f)
        for (deg in petalAngles) {
            c.save()
            c.translate(lotusCx, lotusCy + lotusR * 0.26f)
            c.rotate(deg)
            workPath.rewind()
            workPath.moveTo(0f, 0f)
            workPath.quadTo(lotusR * 0.26f, -lotusR * 0.52f, 0f, -lotusR * 0.92f)
            workPath.quadTo(-lotusR * 0.26f, -lotusR * 0.52f, 0f, 0f)
            workPath.close()
            fillPaint.color = withAlpha(0xFF8A65, 58)
            c.drawPath(workPath, fillPaint)
            strokePaint.strokeWidth = 1.1f * d
            strokePaint.color = withAlpha(0xFFD54F, 115)
            c.drawPath(workPath, strokePaint)
            c.restore()
        }

        // Row of 3 flickering golden terracotta Diyas along the lower altar horizon
        val altarY = areaTop + areaH * 0.88f
        val diyaXs = floatArrayOf(0.20f, 0.50f, 0.80f)
        for ((idx, frac) in diyaXs.withIndex()) {
            val dx = wf * frac
            val diyaW = 24f * d
            val diyaH = 9f * d
            val flicker = 0.88f + 0.22f * sin(phase * 8.5f + idx * 2.1f) + energy * 0.14f

            // Diya flame glow
            fillPaint.color = withAlpha(0xFFC107, (72 + energy * 45f).toInt().coerceIn(50, 145))
            c.drawCircle(dx, altarY - diyaH * 1.4f, 16f * d * flicker, fillPaint)

            // Terracotta lamp bowl
            workPath.rewind()
            workPath.moveTo(dx - diyaW * 0.55f, altarY - diyaH * 0.5f)
            workPath.quadTo(dx, altarY + diyaH * 0.8f, dx + diyaW * 0.55f, altarY - diyaH * 0.5f)
            workPath.close()
            fillPaint.color = 0xFFD84315.toInt()
            c.drawPath(workPath, fillPaint)

            // Outer amber flame & bright inner flame core
            val flameH = 12f * d * flicker
            val swayTip = sin(phase * 5.2f + idx * 1.7f) * 1.6f * d
            workPath.rewind()
            workPath.moveTo(dx, altarY - diyaH * 0.4f)
            workPath.quadTo(dx - 4.5f * d, altarY - diyaH * 0.4f - flameH * 0.48f, dx + swayTip, altarY - diyaH * 0.4f - flameH)
            workPath.quadTo(dx + 4.5f * d, altarY - diyaH * 0.4f - flameH * 0.48f, dx, altarY - diyaH * 0.4f)
            workPath.close()
            fillPaint.color = 0xFFFF9100.toInt()
            c.drawPath(workPath, fillPaint)

            fillPaint.color = 0xFFFFF8E1.toInt()
            c.drawCircle(dx + swayTip * 0.35f, altarY - diyaH * 0.55f - flameH * 0.32f, 2.2f * d, fillPaint)
        }

        // Drifting autumn Shiuli flowers (white petals + orange stems)
        for (i in 0 until 12) {
            val seedX = pseudoRand(i * 37 + 1)
            val progress = (pseudoRand(i * 19 + 8) + phase * (0.048f + (i % 3) * 0.012f)) % 1f
            val sx = seedX * wf + sin(phase * 1.7f + i * 1.3f) * 9f * d
            val sy = areaTop + areaH * (0.06f + progress * 0.80f)
            val alpha = (sin(progress * PI.toFloat()).coerceIn(0f, 1f) * (135f + energy * 55f)).toInt().coerceIn(24, 220)

            c.save()
            c.translate(sx, sy)
            c.rotate(phase * 38f + i * 40f)
            fillPaint.color = withAlpha(0xFFFFFF, alpha)
            for (p in 0 until 5) {
                val pa = p * (PI.toFloat() * 2f / 5f)
                c.drawCircle(cos(pa) * 2.6f * d, sin(pa) * 2.6f * d, 1.7f * d, fillPaint)
            }
            fillPaint.color = withAlpha(0xFF6D00, alpha)
            c.drawCircle(0f, 0f, 1.5f * d, fillPaint)
            c.restore()
        }
    }

    // ==================== 6. NOBANNO BENGAL (GOLDEN PADDY & FIREFLIES) ====================

    private fun drawNobannoHarvest(
        c: Canvas,
        wf: Float,
        hf: Float,
        areaTop: Float,
        areaH: Float,
        phase: Float,
        energy: Float,
    ) {
        val moonCx = wf * 0.76f
        val moonCy = areaTop + areaH * 0.30f
        val moonR = min(wf * 0.12f, areaH * 0.24f)

        // Warm golden autumn harvest moon
        drawRadialAura(
            c, moonCx, moonCy, moonR * 3.0f,
            0x62FFE082, 0x26FFCA28,
            alpha = 190 + (energy * 50f).toInt(),
        )
        fillPaint.color = withAlpha(0xFFE082, 215)
        c.drawCircle(moonCx, moonCy, moonR, fillPaint)

        // Soft harvest mist band
        val baseY = areaTop + areaH * 0.92f
        fillPaint.color = withAlpha(0x0E1805, 220)
        c.drawRect(0f, baseY, wf, hf, fillPaint)

        // Gently swaying golden paddy stalks (ধানের শীষ) along bottom
        val stalkCount = 14
        for (i in 0 until stalkCount) {
            val sx = wf * (0.04f + i * (0.92f / (stalkCount - 1)))
            val hFrac = 0.24f + pseudoRand(i * 17 + 5) * 0.22f
            val stalkH = areaH * hFrac
            val breeze = sin(phase * 1.9f + i * 0.55f) * (7f + energy * 4f) * d
            val tipX = sx + breeze + 6f * d
            val tipY = baseY - stalkH

            strokePaint.strokeWidth = 1.4f * d
            strokePaint.color = withAlpha(0xC0A438, 175)
            workPath.rewind()
            workPath.moveTo(sx, baseY)
            workPath.quadTo(sx + breeze * 0.35f, baseY - stalkH * 0.55f, tipX, tipY)
            c.drawPath(workPath, strokePaint)

            // Golden rice grains drooping near the stalk tip
            fillPaint.color = withAlpha(0xFFD54F, 200)
            for (g in 0 until 5) {
                val t = 0.58f + g * 0.09f
                val gx = sx + (tipX - sx) * t + (if (g % 2 == 0) 2.2f else -2.2f) * d
                val gy = baseY - stalkH * t
                c.drawCircle(gx, gy, 1.8f * d, fillPaint)
            }
        }

        // Drifting golden fireflies (জোনাকি) glowing across the night meadow
        for (i in 0 until 18) {
            val seedX = pseudoRand(i * 29 + 3)
            val seedY = pseudoRand(i * 47 + 11)
            val fx = seedX * wf + sin(phase * 1.3f + i * 1.7f) * 14f * d
            val fy = areaTop + areaH * (0.14f + seedY * 0.68f) + cos(phase * 1.1f + i * 2.1f) * 8f * d
            val pulse = 0.30f + 0.70f * (0.5f + 0.5f * sin(phase * 3.1f + i * 2.4f))
            val alpha = (pulse * (165f + energy * 60f)).toInt().coerceIn(28, 240)
            fillPaint.color = withAlpha(0xFFEA00, (alpha * 0.32f).toInt())
            c.drawCircle(fx, fy, 6.2f * d * pulse, fillPaint)
            fillPaint.color = withAlpha(0xFFFF8D, alpha)
            c.drawCircle(fx, fy, 2.0f * d, fillPaint)
        }
    }

    companion object {
        private val EKUSHEY_GLYPHS = arrayOf("অ", "আ", "ক", "খ", "ঙ", "য়")

        private fun pseudoRand(seed: Int): Float {
            val x = sin(seed * 12.9898f + 78.233f) * 43758.547f
            return (x - floor(x)).coerceIn(0f, 1f)
        }

        /** Compact Compose thumbnail artwork for each Bangladesh festival card in ThemePicker. */
        fun drawMiniPreview(scope: DrawScope, themeId: String) {
            val w = scope.size.width
            val h = scope.size.height
            if (w <= 1f || h <= 1f) return
            when (themeId) {
                Themes.BD_21FEB_ID -> drawMini21Feb(scope, w, h)
                Themes.BD_26MAR_ID -> drawMini26Mar(scope, w, h)
                Themes.BD_BOISHAKH_ID -> drawMiniBoishakh(scope, w, h)
                Themes.BD_EID_ID -> drawMiniEid(scope, w, h)
                Themes.BD_PUJA_ID -> drawMiniPuja(scope, w, h)
                Themes.BD_NOBANNO_ID -> drawMiniNobanno(scope, w, h)
            }
        }

        private fun drawMini21Feb(scope: DrawScope, w: Float, h: Float) {
            val cx = w * 0.54f
            val baseY = h * 0.86f
            scope.drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x99E53935), Color(0x22E53935), Color.Transparent),
                    center = Offset(cx, h * 0.52f),
                    radius = w * 0.34f,
                ),
                radius = w * 0.34f,
                center = Offset(cx, h * 0.52f),
            )
            scope.drawCircle(Color(0xDDE53935), radius = h * 0.24f, center = Offset(cx, h * 0.54f))
            val xs = floatArrayOf(-0.22f, -0.11f, 0f, 0.11f, 0.22f)
            val hs = floatArrayOf(0.42f, 0.56f, 0.72f, 0.56f, 0.42f)
            for (i in xs.indices) {
                val x = cx + w * xs[i]
                val ph = h * hs[i]
                val pw = if (i == 2) w * 0.08f else w * 0.04f
                scope.drawRect(
                    color = Color(0xFFE2E8F0),
                    topLeft = Offset(x - pw / 2f, baseY - ph),
                    size = Size(pw, ph),
                )
            }
            scope.drawCircle(Color(0xCCF8FAFC), radius = 2.0f, center = Offset(w * 0.20f, h * 0.26f))
            scope.drawCircle(Color(0xCCE53935), radius = 2.2f, center = Offset(w * 0.84f, h * 0.24f))
        }

        private fun drawMini26Mar(scope: DrawScope, w: Float, h: Float) {
            scope.drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x70FFD54F), Color(0x30F42A41), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.84f),
                    radius = w * 0.46f,
                ),
                radius = w * 0.46f,
                center = Offset(w * 0.5f, h * 0.84f),
            )
            val centers = listOf(Offset(w * 0.26f, h * 0.32f), Offset(w * 0.74f, h * 0.36f))
            val cols = listOf(Color(0xFFF42A41), Color(0xFFFFD54F))
            centers.forEachIndexed { idx, c ->
                for (s in 0 until 8) {
                    val ang = s * (PI.toFloat() / 4f)
                    val end = Offset(c.x + cos(ang) * h * 0.18f, c.y + sin(ang) * h * 0.18f)
                    scope.drawLine(cols[idx], c, end, strokeWidth = 1.6f)
                    scope.drawCircle(Color(0xFFFFF8E1), radius = 1.6f, center = end)
                }
            }
        }

        private fun drawMiniBoishakh(scope: DrawScope, w: Float, h: Float) {
            val c = Offset(w * 0.5f, h * 0.5f)
            val r = min(w, h) * 0.34f
            scope.drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x70FFB300), Color(0x30FF3D3D), Color.Transparent),
                    center = c,
                    radius = r * 1.8f,
                ),
                radius = r * 1.8f,
                center = c,
            )
            for (i in 0 until 8) {
                scope.rotate(degrees = i * 45f, pivot = c) {
                    val petal = ComposePath().apply {
                        moveTo(c.x, c.y - r * 0.22f)
                        quadraticBezierTo(c.x + r * 0.24f, c.y - r * 0.65f, c.x, c.y - r)
                        quadraticBezierTo(c.x - r * 0.24f, c.y - r * 0.65f, c.x, c.y - r * 0.22f)
                        close()
                    }
                    scope.drawPath(petal, color = Color(0x99FFB300))
                    scope.drawPath(petal, color = Color(0xFFFFE082), style = Stroke(1.2f))
                }
            }
            scope.drawCircle(Color(0xFFD32F2F), radius = r * 0.26f, center = c)
            scope.drawCircle(Color(0xFFFFD54F), radius = r * 0.12f, center = c)
        }

        private fun drawMiniEid(scope: DrawScope, w: Float, h: Float) {
            val moonC = Offset(w * 0.28f, h * 0.36f)
            val moonR = h * 0.18f
            scope.drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x70FFD54F), Color.Transparent),
                    center = moonC,
                    radius = moonR * 2.2f,
                ),
                radius = moonR * 2.2f,
                center = moonC,
            )
            scope.drawCircle(Color(0xFFFFD54F), radius = moonR, center = moonC)
            scope.drawCircle(Color(0xFF081932), radius = moonR * 0.85f, center = Offset(moonC.x + moonR * 0.38f, moonC.y - moonR * 0.14f))
            // Mini Fanoos lantern on right
            val lx = w * 0.78f
            scope.drawLine(Color(0xCCFFD54F), Offset(lx, 0f), Offset(lx, h * 0.32f), strokeWidth = 1.4f)
            scope.drawCircle(Color(0xFFFFE082), radius = h * 0.14f, center = Offset(lx, h * 0.44f))
            scope.drawCircle(Color(0xFFFFF8E1), radius = 1.8f, center = Offset(w * 0.52f, h * 0.22f))
            scope.drawCircle(Color(0xFFFFF8E1), radius = 1.5f, center = Offset(w * 0.64f, h * 0.16f))
        }

        private fun drawMiniPuja(scope: DrawScope, w: Float, h: Float) {
            scope.drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x66FF6D00), Color(0x28FFC107), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.54f),
                    radius = w * 0.42f,
                ),
                radius = w * 0.42f,
                center = Offset(w * 0.5f, h * 0.54f),
            )
            for (fx in listOf(0.28f, 0.50f, 0.72f)) {
                val dx = w * fx
                val dy = h * 0.78f
                scope.drawOval(Color(0xFFD84315), Offset(dx - 8f, dy - 3f), Size(16f, 6f))
                scope.drawCircle(Color(0xFFFF9100), radius = 4.5f, center = Offset(dx, dy - 7f))
                scope.drawCircle(Color(0xFFFFF8E1), radius = 2.0f, center = Offset(dx, dy - 7f))
            }
            scope.drawCircle(Color(0xFFFFFFFF), radius = 2.4f, center = Offset(w * 0.24f, h * 0.24f))
            scope.drawCircle(Color(0xFFFF6D00), radius = 1.2f, center = Offset(w * 0.24f, h * 0.24f))
        }

        private fun drawMiniNobanno(scope: DrawScope, w: Float, h: Float) {
            val moonC = Offset(w * 0.74f, h * 0.30f)
            scope.drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x70FFE082), Color.Transparent),
                    center = moonC,
                    radius = h * 0.34f,
                ),
                radius = h * 0.34f,
                center = moonC,
            )
            scope.drawCircle(Color(0xDDFFE082), radius = h * 0.16f, center = moonC)
            for (i in 0 until 7) {
                val x = w * (0.12f + i * 0.12f)
                scope.drawLine(Color(0xFFD4B23E), Offset(x, h * 0.90f), Offset(x + 4f, h * 0.48f), strokeWidth = 1.6f)
                scope.drawCircle(Color(0xFFFFD54F), radius = 2.0f, center = Offset(x + 4f, h * 0.48f))
            }
            scope.drawCircle(Color(0xFFFFFF8D), radius = 2.1f, center = Offset(w * 0.34f, h * 0.28f))
            scope.drawCircle(Color(0xFFFFFF8D), radius = 1.8f, center = Offset(w * 0.52f, h * 0.40f))
        }
    }
}
