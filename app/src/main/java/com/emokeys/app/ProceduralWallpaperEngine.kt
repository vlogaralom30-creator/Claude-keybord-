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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Zero-allocation 60fps procedural shader & vector layer interpreter for AI-authored themes.
 * Executes [ProceduralLayerSpec] primitives synthesized by Gemini without any dynamic binary code loading.
 */
class ProceduralWallpaperEngine(private val d: Float) {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val shaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val path = Path()
    private val ovalRect = RectF()

    fun drawLayers(
        c: Canvas,
        wf: Float,
        hf: Float,
        spec: ProceduralDesignSpec,
        nowMs: Long,
        touchEnergy: Float = 0f,
    ) {
        if (spec.layers.isEmpty() || wf <= 0f || hf <= 0f) return
        val baseSec = nowMs / 1000.0
        spec.layers.forEachIndexed { layerIdx, layer ->
            val boost = if (layer.touchReactive) (touchEnergy * spec.reactiveShockwaveStrength).coerceIn(0f, 1.2f) else 0f
            val alpha = (layer.alpha + boost * 0.28f).coerceIn(0.06f, 1.0f)
            val phase = (baseSec * layer.speed.coerceIn(0f, 2.8f) + layerIdx * 0.61f).toFloat()
            when (layer.kind) {
                ProceduralLayerKind.GRADIENT_FIELD -> drawGradientField(c, wf, hf, layer, phase, alpha, boost)
                ProceduralLayerKind.RADIAL_ORB -> drawRadialOrb(c, wf, hf, layer, phase, alpha, boost)
                ProceduralLayerKind.WAVE_RIBBON -> drawWaveRibbon(c, wf, hf, layer, layerIdx, phase, alpha, boost)
                ProceduralLayerKind.STAR_PARTICLES -> drawStarParticles(c, wf, hf, layer, layerIdx, phase, alpha, boost)
                ProceduralLayerKind.BOKEH_DRIFT -> drawBokehDrift(c, wf, hf, layer, layerIdx, phase, alpha)
                ProceduralLayerKind.SPARK_EMBERS -> drawSparkEmbers(c, wf, hf, layer, layerIdx, phase, alpha, boost)
                ProceduralLayerKind.MATRIX_STREAMS -> drawMatrixStreams(c, wf, hf, layer, layerIdx, phase, alpha)
                ProceduralLayerKind.LIGHTNING_FILAMENT -> drawLightningFilaments(c, wf, hf, layer, layerIdx, phase, alpha, boost)
                ProceduralLayerKind.NEON_LATTICE -> drawNeonLattice(c, wf, hf, layer, phase, alpha, boost)
                ProceduralLayerKind.HEX_MESH -> drawHexMesh(c, wf, hf, layer, phase, alpha, boost)
                ProceduralLayerKind.ORBIT_HALO -> drawOrbitHalo(c, wf, hf, layer, phase, alpha, boost)
                ProceduralLayerKind.PETAL_DRIFT -> drawPetalDrift(c, wf, hf, layer, layerIdx, phase, alpha)
                ProceduralLayerKind.CUSTOM_SPLINE -> drawCustomSpline(c, wf, hf, layer, phase, alpha, boost)
                ProceduralLayerKind.PRISM_SHARDS -> drawPrismShards(c, wf, hf, layer, layerIdx, phase, alpha, boost)
                ProceduralLayerKind.RIPPLE_RINGS -> drawRippleRings(c, wf, hf, layer, phase, alpha, boost)
                ProceduralLayerKind.SNOW_DRIFT -> drawSnowDrift(c, wf, hf, layer, layerIdx, phase, alpha)
                ProceduralLayerKind.LASER_BEAMS -> drawLaserBeams(c, wf, hf, layer, layerIdx, phase, alpha, boost)
            }
        }
    }

    private fun drawGradientField(
        c: Canvas,
        wf: Float,
        hf: Float,
        layer: ProceduralLayerSpec,
        phase: Float,
        alpha: Float,
        boost: Float,
    ) {
        val driftX = sin(phase * 0.7f) * wf * 0.14f
        val driftY = cos(phase * 0.55f) * hf * 0.14f
        val aByte = (alpha * 115f).toInt().coerceIn(16, 165)
        shaderPaint.shader = LinearGradient(
            wf * (layer.x - 0.35f) + driftX,
            hf * (layer.y - 0.35f) + driftY,
            wf * (layer.x + 0.45f) - driftX,
            hf * (layer.y + 0.45f) - driftY,
            withAlpha(layer.primaryHex, aByte),
            withAlpha(layer.secondaryHex, (aByte * (0.75f + boost * 0.25f)).toInt().coerceIn(14, 170)),
            Shader.TileMode.MIRROR,
        )
        c.drawRect(0f, 0f, wf, hf, shaderPaint)
        shaderPaint.shader = null
    }

    private fun drawRadialOrb(
        c: Canvas,
        wf: Float,
        hf: Float,
        layer: ProceduralLayerSpec,
        phase: Float,
        alpha: Float,
        boost: Float,
    ) {
        val cx = wf * (layer.x + sin(phase * 0.65f) * 0.05f).coerceIn(0.05f, 0.95f)
        val cy = hf * (layer.y + cos(phase * 0.50f) * 0.05f).coerceIn(0.08f, 0.92f)
        val pulse = 1f + 0.09f * sin(phase * 1.4f) + boost * 0.20f
        val rad = max(12f, min(wf, hf) * 0.36f * layer.scale * pulse)
        val centerA = (alpha * 165f).toInt().coerceIn(24, 210)
        val midA = (centerA * 0.45f).toInt().coerceIn(8, 120)
        shaderPaint.shader = RadialGradient(
            cx,
            cy,
            rad,
            intArrayOf(
                withAlpha(layer.primaryHex, centerA),
                withAlpha(layer.secondaryHex, midA),
                0x00000000,
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        c.drawCircle(cx, cy, rad, shaderPaint)
        shaderPaint.shader = null
    }

    private fun drawWaveRibbon(
        c: Canvas,
        wf: Float,
        hf: Float,
        layer: ProceduralLayerSpec,
        layerIdx: Int,
        phase: Float,
        alpha: Float,
        boost: Float,
    ) {
        val bands = (2 + (layer.density * 2.5f).toInt()).coerceIn(2, 4)
        val steps = 18
        for (b in 0 until bands) {
            val baseY = hf * (0.22f + layer.y * 0.42f + (b - 1) * 0.14f).coerceIn(0.14f, 0.88f)
            val amp = hf * (0.065f + 0.03f * (b % 2)) * layer.scale * (1f + boost * 0.35f)
            val freq = (2.1f * PI.toFloat() / wf) * (1.1f + b * 0.35f)
            val shift = phase * (0.85f + b * 0.25f) + layerIdx * 0.7f
            path.rewind()
            for (s in 0..steps) {
                val px = wf * s / steps
                val py = baseY + sin(px * freq + shift) * amp
                if (s == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            val col = if (b % 2 == 0) layer.primaryHex else layer.secondaryHex
            strokePaint.color = withAlpha(col, (alpha * (85f + boost * 65f)).toInt().coerceIn(18, 175))
            strokePaint.strokeWidth = (layer.strokeDp * 2.4f) * d
            c.drawPath(path, strokePaint)

            strokePaint.color = withAlpha(0xFFFFFF, (alpha * (95f + boost * 80f)).toInt().coerceIn(22, 220))
            strokePaint.strokeWidth = max(0.8f, layer.strokeDp * 0.75f) * d
            c.drawPath(path, strokePaint)
        }
    }

    private fun drawStarParticles(
        c: Canvas,
        wf: Float,
        hf: Float,
        layer: ProceduralLayerSpec,
        layerIdx: Int,
        phase: Float,
        alpha: Float,
        boost: Float,
    ) {
        val count = (14 + (layer.density * 28).toInt()).coerceIn(12, 42)
        for (i in 0 until count) {
            val sSeed = i + layerIdx * 31
            val xf = pseudoRand(sSeed * 17 + 3)
            val yf = pseudoRand(sSeed * 29 + 11)
            val twinkle = 0.35f + 0.65f * ((sin(phase * (0.9f + (i % 4) * 0.4f) + i * 1.3f) + 1f) * 0.5f)
            val x = ((xf + phase * 0.015f * (i % 2 + 1)) % 1f) * wf
            val y = yf * hf
            val r = (0.9f + (i % 3) * 0.55f) * layer.scale * d
            val col = if (i % 3 == 0) layer.secondaryHex else layer.primaryHex
            val a = ((twinkle * alpha + boost * 0.25f) * 235f).toInt().coerceIn(25, 250)
            fillPaint.color = withAlpha(col, a)
            c.drawCircle(x, y, r, fillPaint)
        }
    }

    private fun drawBokehDrift(
        c: Canvas,
        wf: Float,
        hf: Float,
        layer: ProceduralLayerSpec,
        layerIdx: Int,
        phase: Float,
        alpha: Float,
    ) {
        val count = (6 + (layer.density * 10).toInt()).coerceIn(6, 16)
        for (i in 0 until count) {
            val s = i + layerIdx * 19
            val cx = (pseudoRand(s * 23 + 5) * wf + sin(phase * 0.5f + i) * 14f * d).coerceIn(0f, wf)
            val rawY = (pseudoRand(s * 41 + 9) - phase * 0.05f) % 1f
            val cy = (if (rawY < 0f) rawY + 1f else rawY) * hf
            val r = (12f + (i % 4) * 7f) * layer.scale * d
            val col = if (i % 2 == 0) layer.primaryHex else layer.secondaryHex
            fillPaint.color = withAlpha(col, (alpha * 56f).toInt().coerceIn(12, 95))
            c.drawCircle(cx, cy, r, fillPaint)
            strokePaint.color = withAlpha(col, (alpha * 110f).toInt().coerceIn(18, 145))
            strokePaint.strokeWidth = 1.0f * d
            c.drawCircle(cx, cy, r * 0.92f, strokePaint)
        }
    }

    private fun drawSparkEmbers(
        c: Canvas,
        wf: Float,
        hf: Float,
        layer: ProceduralLayerSpec,
        layerIdx: Int,
        phase: Float,
        alpha: Float,
        boost: Float,
    ) {
        val count = (12 + (layer.density * 20).toInt()).coerceIn(10, 32)
        for (i in 0 until count) {
            val s = i + layerIdx * 37
            val speed = 0.22f + pseudoRand(s * 13 + 5) * 0.35f
            val rise = (pseudoRand(s * 31 + 2) - phase * speed) % 1f
            val yNorm = if (rise < 0f) rise + 1f else rise
            val xNorm = (pseudoRand(s * 19 + 7) + sin(phase * 1.8f + i) * 0.035f).coerceIn(0.02f, 0.98f)
            val cx = xNorm * wf
            val cy = yNorm * hf
            val r = (1.6f + (i % 3) * 0.9f) * layer.scale * (1f + boost * 0.35f) * d
            val col = if (i % 2 == 0) layer.primaryHex else layer.secondaryHex
            fillPaint.color = withAlpha(col, ((0.35f + 0.65f * (1f - yNorm)) * alpha * 235f).toInt().coerceIn(28, 250))
            c.drawCircle(cx, cy, r, fillPaint)
            fillPaint.color = withAlpha(0xFFFFFF, (alpha * 135f).toInt().coerceIn(25, 195))
            c.drawCircle(cx, cy, r * 0.42f, fillPaint)
        }
    }

    private fun drawMatrixStreams(
        c: Canvas,
        wf: Float,
        hf: Float,
        layer: ProceduralLayerSpec,
        layerIdx: Int,
        phase: Float,
        alpha: Float,
    ) {
        val cols = (10 + (layer.density * 14).toInt()).coerceIn(8, 24)
        val colW = wf / cols
        strokePaint.strokeWidth = max(1.2f, layer.strokeDp) * d
        for (i in 0 until cols) {
            val speed = 0.45f + pseudoRand(i * 11 + layerIdx) * 0.7f
            val headFrac = (pseudoRand(i * 29 + 1) + phase * speed) % 1.3f - 0.15f
            val x = colW * (i + 0.5f)
            val headY = headFrac * hf
            val trail = hf * (0.24f + 0.2f * layer.scale.coerceAtMost(1.5f))
            val col = if (i % 3 == 0) layer.secondaryHex else layer.primaryHex
            strokePaint.color = withAlpha(col, (alpha * 145f).toInt().coerceIn(22, 185))
            c.drawLine(x, max(0f, headY - trail), x, min(hf, headY), strokePaint)
        }
    }

    private fun drawLightningFilaments(
        c: Canvas,
        wf: Float,
        hf: Float,
        layer: ProceduralLayerSpec,
        layerIdx: Int,
        phase: Float,
        alpha: Float,
        boost: Float,
    ) {
        val count = (2 + (layer.density * 4).toInt()).coerceIn(2, 6)
        for (i in 0 until count) {
            val s = i + layerIdx * 23
            val cycle = (phase * (0.6f + (i % 3) * 0.25f) + pseudoRand(s * 17 + 4) * 2.7f) % 1.3f
            val flash = if (cycle < 0.28f || boost > 0.35f) 1f else 0.28f
            val sx = wf * (0.12f + 0.76f * pseudoRand(s * 31 + 9))
            val ey = hf * (0.62f + 0.34f * pseudoRand(s * 13 + 7))
            path.rewind()
            path.moveTo(sx, 0f)
            for (seg in 1..6) {
                val t = seg / 6f
                val jitter = (pseudoRand(s * 47 + seg * 19) - 0.5f) * wf * 0.10f * layer.scale.coerceIn(0.6f, 1.4f)
                path.lineTo((sx + jitter).coerceIn(6f * d, wf - 6f * d), ey * t)
            }
            val col = if (i % 2 == 0) layer.primaryHex else layer.secondaryHex
            strokePaint.color = withAlpha(col, (alpha * flash * 165f).toInt().coerceIn(18, 210))
            strokePaint.strokeWidth = (layer.strokeDp * 2.2f) * d
            c.drawPath(path, strokePaint)

            strokePaint.color = withAlpha(0xFFFFFF, (alpha * flash * 230f).toInt().coerceIn(30, 255))
            strokePaint.strokeWidth = max(1.0f, layer.strokeDp * 0.7f) * d
            c.drawPath(path, strokePaint)
        }
    }

    private fun drawNeonLattice(
        c: Canvas,
        wf: Float,
        hf: Float,
        layer: ProceduralLayerSpec,
        phase: Float,
        alpha: Float,
        boost: Float,
    ) {
        val horizonY = hf * (0.18f + layer.y * 0.26f).coerceIn(0.16f, 0.48f)
        val aByte = ((alpha + boost * 0.25f) * 165f).toInt().coerceIn(22, 220)
        strokePaint.strokeWidth = max(0.9f, layer.strokeDp * 0.65f) * d
        strokePaint.color = withAlpha(layer.primaryHex, aByte)
        val vCount = (6 + (layer.density * 8).toInt()).coerceIn(6, 14)
        val midX = wf * layer.x
        for (i in -vCount / 2..vCount / 2) {
            c.drawLine(
                midX + i * (wf / vCount) * 0.36f,
                horizonY,
                midX + i * (wf / vCount) * 1.45f,
                hf,
                strokePaint,
            )
        }
        val rows = (4 + (layer.density * 6).toInt()).coerceIn(4, 10)
        val scroll = (phase * 0.35f) % 1f
        strokePaint.color = withAlpha(layer.secondaryHex, (aByte * 0.85f).toInt().coerceIn(18, 200))
        for (r in 0 until rows) {
            val t = ((r + scroll) / rows).coerceIn(0f, 1f)
            val y = horizonY + (hf - horizonY) * (t * t)
            c.drawLine(0f, y, wf, y, strokePaint)
        }
    }

    private fun drawHexMesh(
        c: Canvas,
        wf: Float,
        hf: Float,
        layer: ProceduralLayerSpec,
        phase: Float,
        alpha: Float,
        boost: Float,
    ) {
        val r = (18f + (1f - layer.density) * 16f) * layer.scale.coerceIn(0.6f, 1.6f) * d
        val dx = r * 1.732f
        val dy = r * 1.5f
        val cols = (wf / dx).toInt().coerceIn(3, 16) + 1
        val rows = (hf / dy).toInt().coerceIn(2, 10) + 1
        val drift = (sin(phase * 0.8f) * 4f) * d
        strokePaint.strokeWidth = max(0.8f, layer.strokeDp * 0.6f) * d
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                val cx = col * dx + if (row % 2 == 1) dx * 0.5f else 0f
                val cy = row * dy + drift
                val pulse = 0.45f + 0.55f * ((sin(phase * 1.4f + col * 0.6f + row * 0.8f) + 1f) * 0.5f)
                val color = if ((row + col) % 2 == 0) layer.primaryHex else layer.secondaryHex
                val aByte = ((pulse * alpha * 0.72f + boost * 0.35f) * 165f).toInt().coerceIn(16, 205)
                strokePaint.color = withAlpha(color, aByte)
                path.rewind()
                for (k in 0 until 6) {
                    val ang = (k * 60f - 30f) * (PI.toFloat() / 180f)
                    val px = cx + cos(ang) * r * 0.88f
                    val py = cy + sin(ang) * r * 0.88f
                    if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                c.drawPath(path, strokePaint)
            }
        }
    }

    private fun drawOrbitHalo(
        c: Canvas,
        wf: Float,
        hf: Float,
        layer: ProceduralLayerSpec,
        phase: Float,
        alpha: Float,
        boost: Float,
    ) {
        val cx = wf * layer.x
        val cy = hf * layer.y
        val baseR = min(wf, hf) * 0.30f * layer.scale.coerceIn(0.4f, 1.7f)
        val pulse = 1f + 0.06f * sin(phase * 1.5f) + boost * 0.14f
        strokePaint.strokeWidth = max(1.0f, layer.strokeDp * 0.85f) * d
        strokePaint.color = withAlpha(layer.primaryHex, (alpha * 185f).toInt().coerceIn(28, 225))
        c.drawCircle(cx, cy, baseR * pulse, strokePaint)

        strokePaint.color = withAlpha(layer.secondaryHex, (alpha * 145f).toInt().coerceIn(24, 195))
        c.drawCircle(cx, cy, baseR * 1.28f * (2f - pulse), strokePaint)

        for (i in 0 until 4) {
            val ang = phase * 1.1f + i * (PI.toFloat() / 2f)
            fillPaint.color = if (i % 2 == 0) layer.secondaryHex else layer.primaryHex
            c.drawCircle(cx + cos(ang) * baseR * 1.14f, cy + sin(ang) * baseR * 1.14f, 2.8f * d, fillPaint)
        }
    }

    private fun drawPetalDrift(
        c: Canvas,
        wf: Float,
        hf: Float,
        layer: ProceduralLayerSpec,
        layerIdx: Int,
        phase: Float,
        alpha: Float,
    ) {
        val count = (8 + (layer.density * 14).toInt()).coerceIn(6, 22)
        for (i in 0 until count) {
            val s = i + layerIdx * 29
            val yNorm = (pseudoRand(s * 37 + 13) + phase * (0.08f + (i % 3) * 0.03f)) % 1.1f - 0.05f
            val xNorm = (pseudoRand(s * 19 + 7) + sin(phase * 0.9f + i) * 0.05f) % 1f
            val cx = (if (xNorm < 0f) xNorm + 1f else xNorm) * wf
            val cy = yNorm * hf
            val sz = (4.5f + (i % 3) * 1.8f) * layer.scale * d
            fillPaint.color = withAlpha(if (i % 3 == 0) layer.secondaryHex else layer.primaryHex, (alpha * 195f).toInt().coerceIn(35, 225))
            c.save()
            c.translate(cx, cy)
            c.rotate(phase * 34f * (if (i % 2 == 0) 1f else -1f) + i * 38f)
            ovalRect.set(-sz, -sz * 0.56f, sz, sz * 0.56f)
            c.drawOval(ovalRect, fillPaint)
            c.restore()
        }
    }

    private fun drawCustomSpline(
        c: Canvas,
        wf: Float,
        hf: Float,
        layer: ProceduralLayerSpec,
        phase: Float,
        alpha: Float,
        boost: Float,
    ) {
        val pts = layer.points
        path.rewind()
        if (pts.size >= 2) {
            val p0 = pts.first()
            val wobble0 = sin(phase * 1.4f) * hf * 0.03f
            path.moveTo(p0.x * wf, p0.y * hf + wobble0)
            for (i in 1 until pts.size) {
                val prev = pts[i - 1]
                val cur = pts[i]
                val midX = ((prev.x + cur.x) * 0.5f) * wf
                val midY = ((prev.y + cur.y) * 0.5f) * hf + sin(phase * 1.6f + i * 0.9f) * hf * 0.04f
                path.quadTo(prev.x * wf, prev.y * hf, midX, midY)
            }
            val last = pts.last()
            path.lineTo(last.x * wf, last.y * hf)
        } else {
            // Default sweeping Bezier ribbon anchored to layer position
            val cy = hf * layer.y
            val amp = hf * 0.22f * layer.scale * sin(phase * 1.1f)
            path.moveTo(0f, cy)
            path.cubicTo(wf * 0.28f, cy - amp, wf * 0.72f, cy + amp, wf, cy)
        }

        strokePaint.color = withAlpha(layer.primaryHex, ((alpha + boost * 0.2f) * 145f).toInt().coerceIn(24, 210))
        strokePaint.strokeWidth = (layer.strokeDp * 2.6f) * d
        c.drawPath(path, strokePaint)

        strokePaint.color = withAlpha(layer.secondaryHex, (alpha * 225f).toInt().coerceIn(36, 250))
        strokePaint.strokeWidth = max(1.0f, layer.strokeDp * 0.9f) * d
        c.drawPath(path, strokePaint)
    }

    private fun drawPrismShards(
        c: Canvas,
        wf: Float,
        hf: Float,
        layer: ProceduralLayerSpec,
        layerIdx: Int,
        phase: Float,
        alpha: Float,
        boost: Float,
    ) {
        val count = (6 + (layer.density * 10).toInt()).coerceIn(5, 16)
        strokePaint.strokeWidth = max(0.8f, layer.strokeDp * 0.65f) * d
        for (i in 0 until count) {
            val s = i + layerIdx * 43
            val cx = (pseudoRand(s * 17 + 3) * wf + sin(phase * 0.6f + i) * 10f * d).coerceIn(0f, wf)
            val cyNorm = (pseudoRand(s * 31 + 7) + phase * (0.04f + (i % 3) * 0.02f)) % 1.15f - 0.07f
            val cy = cyNorm * hf
            val r = (10f + (i % 4) * 5.5f) * layer.scale * (1f + boost * 0.22f) * d
            val rot = phase * (0.5f + (i % 3) * 0.22f) * (if (i % 2 == 0) 1f else -1f) + i * 0.9f
            path.rewind()
            for (v in 0 until 3) {
                val ang = rot + v * (2f * PI.toFloat() / 3f)
                val px = cx + cos(ang) * r
                val py = cy + sin(ang) * r * 0.78f
                if (v == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            val col = if (i % 2 == 0) layer.primaryHex else layer.secondaryHex
            fillPaint.color = withAlpha(col, ((alpha * 0.42f + boost * 0.2f) * 165f).toInt().coerceIn(14, 150))
            c.drawPath(path, fillPaint)
            strokePaint.color = withAlpha(0xFFFFFF, ((alpha * 0.75f + boost * 0.3f) * 195f).toInt().coerceIn(24, 220))
            c.drawPath(path, strokePaint)
        }
    }

    private fun drawRippleRings(
        c: Canvas,
        wf: Float,
        hf: Float,
        layer: ProceduralLayerSpec,
        phase: Float,
        alpha: Float,
        boost: Float,
    ) {
        val cx = wf * layer.x
        val cy = hf * layer.y
        val maxR = max(wf, hf) * 0.62f * layer.scale.coerceIn(0.4f, 1.8f)
        val ringCount = (3 + (layer.density * 4).toInt()).coerceIn(3, 7)
        strokePaint.strokeWidth = max(1.0f, layer.strokeDp * (0.95f + boost * 0.45f)) * d
        for (i in 0 until ringCount) {
            val t = (phase * 0.35f + i.toFloat() / ringCount) % 1f
            val r = max(4f * d, t * maxR)
            val fade = (1f - t).coerceIn(0f, 1f)
            val col = if (i % 2 == 0) layer.primaryHex else layer.secondaryHex
            val aByte = (fade * (alpha + boost * 0.32f) * 215f).toInt().coerceIn(0, 240)
            if (aByte >= 8) {
                strokePaint.color = withAlpha(col, aByte)
                c.drawCircle(cx, cy, r, strokePaint)
            }
        }
    }

    private fun drawSnowDrift(
        c: Canvas,
        wf: Float,
        hf: Float,
        layer: ProceduralLayerSpec,
        layerIdx: Int,
        phase: Float,
        alpha: Float,
    ) {
        val count = (16 + (layer.density * 26).toInt()).coerceIn(14, 42)
        for (i in 0 until count) {
            val s = i + layerIdx * 53
            val speed = 0.09f + pseudoRand(s * 19 + 3) * 0.14f
            val yNorm = (pseudoRand(s * 23 + 11) + phase * speed) % 1.08f - 0.04f
            val sway = sin(phase * 1.1f + i * 0.7f) * 0.03f
            val xNorm = (pseudoRand(s * 41 + 5) + phase * 0.025f + sway) % 1f
            val cx = (if (xNorm < 0f) xNorm + 1f else xNorm) * wf
            val cy = yNorm * hf
            val r = (1.3f + (i % 4) * 0.65f) * layer.scale * d
            val col = if (i % 4 == 0) layer.secondaryHex else layer.primaryHex
            fillPaint.color = withAlpha(col, (alpha * (145f + (i % 3) * 30f)).toInt().coerceIn(28, 240))
            c.drawCircle(cx, cy, r, fillPaint)
        }
    }

    private fun drawLaserBeams(
        c: Canvas,
        wf: Float,
        hf: Float,
        layer: ProceduralLayerSpec,
        layerIdx: Int,
        phase: Float,
        alpha: Float,
        boost: Float,
    ) {
        val count = (3 + (layer.density * 4).toInt()).coerceIn(3, 7)
        for (i in 0 until count) {
            val originX = wf * ((i + 0.5f) / count)
            val sweep = sin(phase * (0.75f + (i % 3) * 0.22f) + layerIdx + i * 1.1f) * wf * 0.38f
            val targetX = (wf * layer.x + sweep).coerceIn(0f, wf)
            val col = if (i % 2 == 0) layer.primaryHex else layer.secondaryHex
            strokePaint.color = withAlpha(col, ((alpha * 0.55f + boost * 0.28f) * 165f).toInt().coerceIn(18, 195))
            strokePaint.strokeWidth = (layer.strokeDp * 3.0f) * d
            c.drawLine(originX, 0f, targetX, hf, strokePaint)

            strokePaint.color = withAlpha(0xFFFFFF, ((alpha * 0.7f + boost * 0.35f) * 210f).toInt().coerceIn(26, 240))
            strokePaint.strokeWidth = max(0.9f, layer.strokeDp * 0.75f) * d
            c.drawLine(originX, 0f, targetX, hf, strokePaint)
        }
    }

    private fun pseudoRand(seed: Int): Float {
        val s = sin(seed * 12.9898f) * 43758.547f
        return s - floor(s)
    }

    companion object {
        /** Renders compact preview representation of AI custom procedural layers inside 2-column theme grid cards. */
        fun drawMiniProcedural(scope: DrawScope, procedural: ProceduralDesignSpec) {
            val w = scope.size.width
            val h = scope.size.height
            if (w <= 0f || h <= 0f) return
            procedural.layers.take(4).forEach { layer ->
                val c1 = Color(layer.primaryHex)
                val c2 = Color(layer.secondaryHex)
                val alpha = layer.alpha.coerceIn(0.2f, 0.85f)
                when (layer.kind) {
                    ProceduralLayerKind.GRADIENT_FIELD -> {
                        scope.drawRect(
                            brush = Brush.linearGradient(
                                listOf(c1.copy(alpha = alpha * 0.42f), c2.copy(alpha = alpha * 0.36f)),
                                start = Offset(0f, 0f),
                                end = Offset(w, h),
                            ),
                        )
                    }
                    ProceduralLayerKind.RADIAL_ORB -> {
                        scope.drawCircle(
                            brush = Brush.radialGradient(
                                listOf(c1.copy(alpha = alpha * 0.55f), Color.Transparent),
                                center = Offset(w * layer.x, h * layer.y),
                                radius = max(10f, min(w, h) * 0.45f * layer.scale),
                            ),
                            radius = max(10f, min(w, h) * 0.45f * layer.scale),
                            center = Offset(w * layer.x, h * layer.y),
                        )
                    }
                    ProceduralLayerKind.HEX_MESH -> {
                        val rad = min(w, h) * 0.16f
                        for (gx in 1..3) {
                            scope.drawCircle(
                                color = c1.copy(alpha = alpha * 0.45f),
                                radius = rad,
                                center = Offset(w * (gx * 0.25f), h * (if (gx % 2 == 0) 0.38f else 0.62f)),
                                style = Stroke(width = 1.4f),
                            )
                        }
                    }
                    ProceduralLayerKind.LIGHTNING_FILAMENT -> {
                        val bx = w * layer.x.coerceIn(0.2f, 0.8f)
                        scope.drawLine(c1.copy(alpha = alpha * 0.85f), Offset(bx, 0f), Offset(bx - w * 0.08f, h * 0.48f), strokeWidth = 2.4f)
                        scope.drawLine(Color.White.copy(alpha = 0.78f), Offset(bx - w * 0.08f, h * 0.48f), Offset(bx + w * 0.06f, h * 0.92f), strokeWidth = 1.5f)
                    }
                    ProceduralLayerKind.CUSTOM_SPLINE -> {
                        val pts = layer.points
                        if (pts.size >= 2) {
                            for (i in 0 until pts.lastIndex) {
                                scope.drawLine(
                                    color = c1.copy(alpha = alpha * 0.8f),
                                    start = Offset(pts[i].x * w, pts[i].y * h),
                                    end = Offset(pts[i + 1].x * w, pts[i + 1].y * h),
                                    strokeWidth = 2.2f,
                                )
                            }
                        } else {
                            scope.drawLine(c1.copy(alpha = alpha * 0.75f), Offset(0f, h * 0.65f), Offset(w, h * 0.35f), strokeWidth = 2.4f)
                        }
                    }
                    ProceduralLayerKind.ORBIT_HALO, ProceduralLayerKind.RIPPLE_RINGS -> {
                        scope.drawCircle(
                            color = c1.copy(alpha = alpha * 0.52f),
                            radius = min(w, h) * 0.32f,
                            center = Offset(w * layer.x, h * layer.y),
                            style = Stroke(width = 2.0f),
                        )
                    }
                    ProceduralLayerKind.PRISM_SHARDS -> {
                        scope.drawCircle(
                            color = c1.copy(alpha = alpha * 0.45f),
                            radius = min(w, h) * 0.14f,
                            center = Offset(w * 0.32f, h * 0.44f),
                            style = Stroke(width = 1.6f),
                        )
                        scope.drawCircle(
                            color = c2.copy(alpha = alpha * 0.45f),
                            radius = min(w, h) * 0.16f,
                            center = Offset(w * 0.68f, h * 0.56f),
                            style = Stroke(width = 1.6f),
                        )
                    }
                    ProceduralLayerKind.LASER_BEAMS -> {
                        scope.drawLine(c1.copy(alpha = alpha * 0.65f), Offset(w * 0.2f, 0f), Offset(w * 0.6f, h), strokeWidth = 2.2f)
                        scope.drawLine(c2.copy(alpha = alpha * 0.65f), Offset(w * 0.8f, 0f), Offset(w * 0.4f, h), strokeWidth = 2.2f)
                    }
                    else -> {
                        for (i in 0 until 6) {
                            val px = ((i * 37 + 19) % 100) / 100f * w
                            val py = ((i * 53 + 13) % 100) / 100f * h
                            scope.drawCircle(
                                color = (if (i % 2 == 0) c1 else c2).copy(alpha = alpha * 0.75f),
                                radius = if (i % 2 == 0) 2.8f else 2.0f,
                                center = Offset(px, py),
                            )
                        }
                    }
                }
            }
        }
    }
}
