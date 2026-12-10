package com.emokeys.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Zero-allocation 60fps procedural Canvas wallpaper renderer for AI-generated keyboard themes.
 * Also renders a crisp static/composed snapshot for ThemePicker 2-column grid cards.
 */
class AiWallpaperRenderer(private val d: Float) {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val path = Path()
    private val ovalRect = RectF()
    private val srcRect = Rect()
    private val dstRect = Rect()

    private var cachedBgW = -1
    private var cachedBgH = -1
    private var cachedBgTop = 0
    private var cachedBgBottom = 0
    private var bgShader: LinearGradient? = null

    private var cachedGlowCol = 0
    private var cachedGlowRadius = -1f
    private var glowShader: RadialGradient? = null
    private val proceduralEngine = ProceduralWallpaperEngine(d)

    fun draw(
        c: Canvas,
        spec: AiWallpaperSpec,
        bgColor: Int,
        bgTop: Int,
        bgBottom: Int,
        bgDimPct: Int,
        w: Int,
        h: Int,
        nowMs: Long,
        procedural: ProceduralDesignSpec? = null,
        touchEnergy: Float = 0f,
        backdropBitmap: Bitmap? = null,
        mediaOpacity: Float = spec.mediaOpacity,
        transparentBase: Boolean = false,
    ) {
        if (w <= 0 || h <= 0) return
        val wf = w.toFloat()
        val hf = h.toFloat()

        // 1. Base solid or gradient fill (skipped when compositing over a live video backdrop)
        if (!transparentBase) {
            if (bgTop != 0 && bgBottom != 0) {
                if (bgShader == null || cachedBgW != w || cachedBgH != h || cachedBgTop != bgTop || cachedBgBottom != bgBottom) {
                    bgShader = LinearGradient(0f, 0f, 0f, hf, bgTop, bgBottom, Shader.TileMode.CLAMP)
                    cachedBgW = w
                    cachedBgH = h
                    cachedBgTop = bgTop
                    cachedBgBottom = bgBottom
                }
                bgPaint.shader = bgShader
                c.drawRect(0f, 0f, wf, hf, bgPaint)
                bgPaint.shader = null
            } else {
                c.drawColor(bgColor)
            }
        }

        // 1b. Optional custom photo (or fallback video poster) center-cropped backdrop
        if (backdropBitmap != null && !backdropBitmap.isRecycled && backdropBitmap.width > 0 && backdropBitmap.height > 0) {
            val scale = max(wf / backdropBitmap.width, hf / backdropBitmap.height)
            val sw = wf / scale
            val sh = hf / scale
            val sx = (backdropBitmap.width - sw) / 2f
            val sy = (backdropBitmap.height - sh) / 2f
            srcRect.set(
                sx.toInt().coerceIn(0, backdropBitmap.width - 1),
                sy.toInt().coerceIn(0, backdropBitmap.height - 1),
                (sx + sw).toInt().coerceIn(1, backdropBitmap.width),
                (sy + sh).toInt().coerceIn(1, backdropBitmap.height),
            )
            dstRect.set(0, 0, w, h)
            bitmapPaint.alpha = (mediaOpacity.coerceIn(0.15f, 1.0f) * 255f).toInt()
            c.drawBitmap(backdropBitmap, srcRect, dstRect, bitmapPaint)
            bitmapPaint.alpha = 255
        }

        val phase = (nowMs / 1000.0 * spec.animSpeed.coerceIn(0f, 2.5f)).toFloat()
        val glow = spec.glowIntensity.coerceIn(0f, 1f)
        val density = spec.density.coerceIn(0.2f, 1f)
        val primary = spec.primaryHex
        val secondary = spec.secondaryHex

        // 2. Built-in Pattern layer
        when (spec.pattern) {
            AiWallpaperPattern.NONE -> Unit
            AiWallpaperPattern.AURORA_WAVES -> drawAuroraWaves(c, wf, hf, primary, secondary, phase, density, glow)
            AiWallpaperPattern.NEON_GRID -> drawNeonGrid(c, wf, hf, primary, secondary, phase, density, glow)
            AiWallpaperPattern.STARFIELD -> drawStarfield(c, wf, hf, primary, secondary, phase, density, glow)
            AiWallpaperPattern.FLOATING_BOKEH -> drawBokeh(c, wf, hf, primary, secondary, phase, density, glow)
            AiWallpaperPattern.SAKURA_PETALS -> drawSakuraPetals(c, wf, hf, primary, secondary, phase, density, glow)
            AiWallpaperPattern.MATRIX_RAIN -> drawMatrixRain(c, wf, hf, primary, secondary, phase, density, glow)
            AiWallpaperPattern.LIGHTNING_BOLTS -> drawLightningBolts(c, wf, hf, primary, secondary, phase, density, glow)
            AiWallpaperPattern.EMO_HALO -> drawEmoHalo(c, wf, hf, primary, secondary, phase, glow)
        }

        // 2b. Custom AI-authored procedural layers
        if (procedural != null && procedural.layers.isNotEmpty()) {
            proceduralEngine.drawLayers(c, wf, hf, procedural, nowMs, touchEnergy)
        }

        // 3. Optional contrast dim scrim
        if (bgDimPct > 0) {
            fillPaint.color = withAlpha(0x000000, (bgDimPct.coerceIn(0, 70) / 100f * 255f).toInt())
            c.drawRect(0f, 0f, wf, hf, fillPaint)
        }
    }

    private fun drawAuroraWaves(
        c: Canvas,
        wf: Float,
        hf: Float,
        primary: Int,
        secondary: Int,
        phase: Float,
        density: Float,
        glow: Float,
    ) {
        val bands = (2 + (density * 2.5f).toInt()).coerceIn(2, 4)
        for (b in 0 until bands) {
            val col = if (b % 2 == 0) primary else secondary
            val baseY = hf * (0.28f + b * 0.20f)
            val amp = hf * (0.10f + 0.04f * (b % 2))
            val freq = 2.0f * PI.toFloat() / wf * (1.2f + b * 0.35f)
            val shift = phase * (0.65f + b * 0.28f)

            path.rewind()
            path.moveTo(0f, hf)
            val steps = 16
            for (s in 0..steps) {
                val x = wf * s / steps
                val y = baseY + sin(x * freq + shift + b * 1.1f) * amp
                path.lineTo(x, y)
            }
            path.lineTo(wf, hf)
            path.close()

            val alpha = ((42 + b * 10) * (0.45f + glow * 0.75f)).toInt().coerceIn(18, 125)
            fillPaint.color = withAlpha(col, alpha)
            c.drawPath(path, fillPaint)

            // Crisp luminous crest line
            path.rewind()
            for (s in 0..steps) {
                val x = wf * s / steps
                val y = baseY + sin(x * freq + shift + b * 1.1f) * amp
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            strokePaint.color = withAlpha(col, ((85 * glow).toInt()).coerceIn(20, 160))
            strokePaint.strokeWidth = (1.6f + glow * 1.4f) * d
            c.drawPath(path, strokePaint)
        }
    }

    private fun drawNeonGrid(
        c: Canvas,
        wf: Float,
        hf: Float,
        primary: Int,
        secondary: Int,
        phase: Float,
        density: Float,
        glow: Float,
    ) {
        val horizonY = hf * 0.26f
        val lineAlpha = (65 + glow * 115).toInt().coerceIn(30, 200)

        // Subtle horizon glow band
        fillPaint.color = withAlpha(secondary, (38 + glow * 65).toInt().coerceIn(18, 120))
        c.drawRect(0f, horizonY - 10f * d, wf, horizonY + 12f * d, fillPaint)

        // Radiating perspective verticals
        strokePaint.strokeWidth = 1.1f * d
        strokePaint.color = withAlpha(primary, lineAlpha)
        val vCount = (8 + (density * 8).toInt()).coerceIn(6, 16)
        val midX = wf * 0.5f
        for (i in -vCount / 2..vCount / 2) {
            val topX = midX + i * (wf / vCount) * 0.38f
            val botX = midX + i * (wf / vCount) * 1.45f
            c.drawLine(topX, horizonY, botX, hf, strokePaint)
        }

        // Scrolling horizontal depth lines
        val hRows = (6 + (density * 6).toInt()).coerceIn(5, 12)
        val scroll = (phase * 0.35f) % 1f
        strokePaint.color = withAlpha(secondary, (lineAlpha * 0.85f).toInt().coerceIn(25, 185))
        for (i in 0 until hRows) {
            val t = ((i.toFloat() + scroll) / hRows).coerceIn(0f, 1f)
            val curved = t * t
            val y = horizonY + (hf - horizonY) * curved
            c.drawLine(0f, y, wf, y, strokePaint)
        }
    }

    private fun drawStarfield(
        c: Canvas,
        wf: Float,
        hf: Float,
        primary: Int,
        secondary: Int,
        phase: Float,
        density: Float,
        glow: Float,
    ) {
        val count = (22 + (density * 40).toInt()).coerceIn(18, 64)
        for (i in 0 until count) {
            val xFrac = pseudoRand(i * 17 + 3)
            val yFrac = pseudoRand(i * 31 + 11)
            val speed = 0.7f + pseudoRand(i * 13 + 7) * 1.9f
            val twinkle = 0.35f + 0.65f * ((sin(phase * speed + i * 1.7f) + 1f) * 0.5f)
            val x = (xFrac + (phase * 0.018f * (i % 3 + 1)) % 1f).let { if (it > 1f) it - 1f else it } * wf
            val y = yFrac * hf
            val r = (0.9f + (i % 4) * 0.55f) * d
            val col = if (i % 3 == 0) secondary else primary
            val a = (twinkle * (110 + 125 * glow)).toInt().coerceIn(28, 245)
            fillPaint.color = withAlpha(col, a)
            c.drawCircle(x, y, r, fillPaint)
            if (i % 7 == 0 && glow > 0.3f) {
                fillPaint.color = withAlpha(0xFFFFFF, (a * 0.65f).toInt())
                c.drawCircle(x, y, r * 0.45f, fillPaint)
            }
        }
    }

    private fun drawBokeh(
        c: Canvas,
        wf: Float,
        hf: Float,
        primary: Int,
        secondary: Int,
        phase: Float,
        density: Float,
        glow: Float,
    ) {
        val count = (9 + (density * 14).toInt()).coerceIn(8, 22)
        for (i in 0 until count) {
            val xSeed = pseudoRand(i * 23 + 5)
            val ySeed = pseudoRand(i * 41 + 9)
            val driftY = (ySeed - phase * (0.04f + (i % 3) * 0.02f)).let { v ->
                val mod = v % 1f
                if (mod < 0f) mod + 1f else mod
            }
            val swayX = sin(phase * 0.6f + i) * 12f * d
            val cx = xSeed * wf + swayX
            val cy = driftY * hf
            val r = (14f + (i % 5) * 8f) * d
            val col = if (i % 2 == 0) primary else secondary
            val alpha = (24 + glow * 44).toInt().coerceIn(14, 92)
            fillPaint.color = withAlpha(col, alpha)
            c.drawCircle(cx, cy, r, fillPaint)
            strokePaint.color = withAlpha(col, (alpha * 1.4f).toInt().coerceAtMost(140))
            strokePaint.strokeWidth = 1.0f * d
            c.drawCircle(cx, cy, r * 0.92f, strokePaint)
        }
    }

    private fun drawSakuraPetals(
        c: Canvas,
        wf: Float,
        hf: Float,
        primary: Int,
        secondary: Int,
        phase: Float,
        density: Float,
        glow: Float,
    ) {
        val count = (12 + (density * 18).toInt()).coerceIn(10, 30)
        for (i in 0 until count) {
            val xSeed = pseudoRand(i * 19 + 7)
            val ySeed = pseudoRand(i * 37 + 13)
            val fallSpeed = 0.08f + (i % 4) * 0.028f
            val yNorm = (ySeed + phase * fallSpeed) % 1.1f - 0.05f
            val xNorm = (xSeed + sin(phase * 0.9f + i * 1.4f) * 0.06f + phase * 0.025f) % 1f
            val cx = (if (xNorm < 0f) xNorm + 1f else xNorm) * wf
            val cy = yNorm * hf
            val size = (4.8f + (i % 3) * 2.2f) * d
            val angle = phase * 35f * (if (i % 2 == 0) 1f else -1f) + i * 42f
            val col = if (i % 3 == 0) secondary else primary
            fillPaint.color = withAlpha(col, (105 + glow * 105).toInt().coerceIn(70, 220))

            c.save()
            c.translate(cx, cy)
            c.rotate(angle)
            ovalRect.set(-size, -size * 0.56f, size, size * 0.56f)
            c.drawOval(ovalRect, fillPaint)
            c.restore()
        }
    }

    private fun drawMatrixRain(
        c: Canvas,
        wf: Float,
        hf: Float,
        primary: Int,
        secondary: Int,
        phase: Float,
        density: Float,
        glow: Float,
    ) {
        val cols = (12 + (density * 16).toInt()).coerceIn(10, 28)
        val colW = wf / cols
        strokePaint.strokeWidth = 2.0f * d
        for (i in 0 until cols) {
            val speed = 0.45f + pseudoRand(i * 11 + 3) * 0.75f
            val headFrac = (pseudoRand(i * 29 + 1) + phase * speed) % 1.35f - 0.15f
            val x = colW * (i + 0.5f)
            val headY = headFrac * hf
            val trailLen = hf * (0.28f + 0.22f * pseudoRand(i * 7 + 2))
            val tailY = headY - trailLen
            val col = if (i % 4 == 0) secondary else primary
            strokePaint.color = withAlpha(col, (58 + glow * 85).toInt().coerceIn(30, 165))
            c.drawLine(x, max(0f, tailY), x, min(hf, headY), strokePaint)
            if (headY in 0f..hf) {
                fillPaint.color = withAlpha(0xFFFFFF, (125 + glow * 115).toInt().coerceIn(90, 245))
                c.drawCircle(x, headY, 2.0f * d, fillPaint)
            }
        }
    }

    private fun drawLightningBolts(
        c: Canvas,
        wf: Float,
        hf: Float,
        primary: Int,
        secondary: Int,
        phase: Float,
        density: Float,
        glow: Float,
    ) {
        val boltCount = (3 + (density * 4).toInt()).coerceIn(3, 7)
        for (i in 0 until boltCount) {
            val cycle = (phase * (0.55f + (i % 3) * 0.22f) + pseudoRand(i * 19 + 4) * 3.1f) % 1.4f
            val intensity = when {
                cycle < 0.16f -> 1f
                cycle < 0.30f -> 0.55f
                cycle < 0.42f -> 0.92f
                cycle < 0.90f -> (1f - (cycle - 0.42f) / 0.48f) * 0.45f
                else -> 0.14f
            }.coerceIn(0.12f, 1f)

            val startX = wf * (0.10f + 0.80f * pseudoRand(i * 31 + 9))
            val startY = 0f
            val endY = hf * (0.68f + 0.30f * pseudoRand(i * 13 + 7))
            val segments = 6
            val col = if (i % 2 == 0) primary else secondary

            path.rewind()
            path.moveTo(startX, startY)
            for (seg in 1..segments) {
                val t = seg.toFloat() / segments
                val jitter = (pseudoRand(i * 53 + seg * 17) - 0.5f) * wf * 0.11f
                val cx = (startX + jitter).coerceIn(8f * d, wf - 8f * d)
                val cy = startY + (endY - startY) * t
                path.lineTo(cx, cy)
            }

            val glowAlpha = (intensity * (55 + glow * 105)).toInt().coerceIn(18, 175)
            strokePaint.color = withAlpha(col, glowAlpha)
            strokePaint.strokeWidth = (4.2f + glow * 3.2f) * d
            c.drawPath(path, strokePaint)

            val coreAlpha = (intensity * (145 + glow * 110)).toInt().coerceIn(45, 255)
            strokePaint.color = withAlpha(0xFFFFFF, coreAlpha)
            strokePaint.strokeWidth = 1.45f * d
            c.drawPath(path, strokePaint)

            if (i % 2 == 0) {
                val branchStartX = startX + (pseudoRand(i * 41 + 3) - 0.5f) * wf * 0.06f
                val branchStartY = endY * 0.42f
                val dir = if (i % 4 == 0) 1f else -1f
                path.rewind()
                path.moveTo(branchStartX, branchStartY)
                path.lineTo(branchStartX + dir * wf * 0.06f, branchStartY + hf * 0.16f)
                path.lineTo(branchStartX + dir * wf * 0.11f, branchStartY + hf * 0.30f)
                strokePaint.color = withAlpha(col, (glowAlpha * 0.85f).toInt().coerceIn(14, 150))
                strokePaint.strokeWidth = 2.0f * d
                c.drawPath(path, strokePaint)
            }
        }
    }

    private fun drawEmoHalo(
        c: Canvas,
        wf: Float,
        hf: Float,
        primary: Int,
        secondary: Int,
        phase: Float,
        glow: Float,
    ) {
        val cx = wf * 0.5f
        val cy = hf * 0.56f
        val baseR = min(wf, hf) * 0.34f
        val pulse = 1f + 0.06f * sin(phase * 1.4f)

        if (glowShader == null || cachedGlowCol != primary || cachedGlowRadius != baseR) {
            glowShader = RadialGradient(
                cx,
                cy,
                max(1f, baseR * 1.55f),
                withAlpha(primary, (110 * glow).toInt().coerceIn(24, 150)),
                0x00000000,
                Shader.TileMode.CLAMP,
            )
            cachedGlowCol = primary
            cachedGlowRadius = baseR
        }
        bgPaint.shader = glowShader
        c.drawCircle(cx, cy, baseR * 1.55f * pulse, bgPaint)
        bgPaint.shader = null

        strokePaint.strokeWidth = 1.6f * d
        strokePaint.color = withAlpha(primary, (110 + glow * 100).toInt().coerceIn(50, 220))
        c.drawCircle(cx, cy, baseR * pulse, strokePaint)

        strokePaint.color = withAlpha(secondary, (85 + glow * 95).toInt().coerceIn(40, 190))
        c.drawCircle(cx, cy, baseR * 1.28f * (2f - pulse), strokePaint)

        for (i in 0 until 4) {
            val ang = phase * 0.9f + i * (PI.toFloat() / 2f)
            val ox = cx + cos(ang) * baseR * 1.14f
            val oy = cy + sin(ang) * baseR * 1.14f
            fillPaint.color = if (i % 2 == 0) secondary else primary
            c.drawCircle(ox, oy, 3.2f * d, fillPaint)
        }
    }

    private fun pseudoRand(seed: Int): Float {
        val s = sin(seed * 12.9898f) * 43758.547f
        return s - kotlin.math.floor(s)
    }

    companion object {
        /** Lightweight Compose thumbnail artwork helper for the 2-column grid card preview. */
        fun drawMiniPattern(scope: DrawScope, theme: AiGeneratedTheme) {
            drawMiniPattern(scope, theme.wallpaper)
            if (theme.procedural.layers.isNotEmpty()) {
                ProceduralWallpaperEngine.drawMiniProcedural(scope, theme.procedural)
            }
        }

        fun drawMiniPattern(scope: DrawScope, spec: AiWallpaperSpec) {
            val w = scope.size.width
            val h = scope.size.height
            if (w <= 0f || h <= 0f) return
            val primary = Color(spec.primaryHex)
            val secondary = Color(spec.secondaryHex)
            val alphaBoost = (0.35f + spec.glowIntensity * 0.45f).coerceIn(0.25f, 0.85f)

            when (spec.pattern) {
                AiWallpaperPattern.NONE -> Unit
                AiWallpaperPattern.AURORA_WAVES -> {
                    scope.drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                primary.copy(alpha = alphaBoost * 0.55f),
                                Color.Transparent,
                                secondary.copy(alpha = alphaBoost * 0.55f),
                            ),
                            start = Offset(0f, h * 0.8f),
                            end = Offset(w, h * 0.2f),
                        ),
                    )
                }
                AiWallpaperPattern.NEON_GRID -> {
                    val col = primary.copy(alpha = 0.42f)
                    val hor = h * 0.35f
                    for (i in 1..4) {
                        val y = hor + (h - hor) * (i / 4f)
                        scope.drawLine(col, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                    }
                    for (i in -3..3) {
                        scope.drawLine(
                            secondary.copy(alpha = 0.38f),
                            Offset(w / 2f + i * w * 0.08f, hor),
                            Offset(w / 2f + i * w * 0.24f, h),
                            strokeWidth = 1f,
                        )
                    }
                }
                AiWallpaperPattern.STARFIELD -> {
                    for (i in 0 until 14) {
                        val sx = ((i * 37 % 97) / 97f) * w
                        val sy = ((i * 53 % 89) / 89f) * h
                        scope.drawCircle(
                            color = (if (i % 2 == 0) primary else secondary).copy(alpha = 0.78f),
                            radius = if (i % 3 == 0) 3.2f else 1.8f,
                            center = Offset(sx, sy),
                        )
                    }
                }
                AiWallpaperPattern.FLOATING_BOKEH -> {
                    for (i in 0 until 6) {
                        val bx = ((i * 41 + 15) % 100) / 100f * w
                        val by = ((i * 29 + 20) % 100) / 100f * h
                        scope.drawCircle(
                            color = (if (i % 2 == 0) primary else secondary).copy(alpha = 0.28f),
                            radius = w * 0.12f,
                            center = Offset(bx, by),
                        )
                    }
                }
                AiWallpaperPattern.SAKURA_PETALS -> {
                    for (i in 0 until 9) {
                        val px = ((i * 31 + 10) % 100) / 100f * w
                        val py = ((i * 43 + 12) % 100) / 100f * h
                        scope.drawOval(
                            color = (if (i % 3 == 0) secondary else primary).copy(alpha = 0.72f),
                            topLeft = Offset(px, py),
                            size = Size(8f, 5f),
                        )
                    }
                }
                AiWallpaperPattern.MATRIX_RAIN -> {
                    for (i in 0 until 8) {
                        val x = w * (i + 0.5f) / 8f
                        val startY = ((i * 19) % 45) / 100f * h
                        scope.drawLine(
                            color = primary.copy(alpha = 0.55f),
                            start = Offset(x, startY),
                            end = Offset(x, min(h, startY + h * 0.45f)),
                            strokeWidth = 2.2f,
                        )
                    }
                }
                AiWallpaperPattern.LIGHTNING_BOLTS -> {
                    for (i in 0 until 3) {
                        val bx = w * (0.22f + i * 0.28f)
                        val boltColor = (if (i % 2 == 0) primary else secondary).copy(alpha = 0.82f)
                        scope.drawLine(boltColor, Offset(bx, 0f), Offset(bx - w * 0.05f, h * 0.35f), strokeWidth = 2.6f)
                        scope.drawLine(boltColor, Offset(bx - w * 0.05f, h * 0.35f), Offset(bx + w * 0.04f, h * 0.62f), strokeWidth = 2.4f)
                        scope.drawLine(Color.White.copy(alpha = 0.78f), Offset(bx + w * 0.04f, h * 0.62f), Offset(bx - w * 0.02f, h * 0.92f), strokeWidth = 1.6f)
                    }
                }
                AiWallpaperPattern.EMO_HALO -> {
                    scope.drawCircle(
                        color = primary.copy(alpha = 0.42f),
                        radius = min(w, h) * 0.34f,
                        center = Offset(w / 2f, h / 2f),
                        style = Stroke(width = 2.2f),
                    )
                    scope.drawCircle(
                        color = secondary.copy(alpha = 0.26f),
                        radius = min(w, h) * 0.44f,
                        center = Offset(w / 2f, h / 2f),
                        style = Stroke(width = 1.6f),
                    )
                }
            }
        }
    }
}
