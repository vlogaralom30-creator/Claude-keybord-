package com.banglakeys.app.robot

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * EMO ভিসরের ওপর লাইভ পার্টিকেল ওভারলে:
 * - কান্না (TEARS): চোখের নিচে ঝরে পড়া সায়ান অশ্রুবিন্দু
 * - মাথা ঘোরা (STARS): ভিসরের চারপাশে ঘূর্ণায়মান তারা
 * - ভালোবাসা / ফিঙ্গারপ্রিন্ট ম্যাচ (HEARTS): ভেসে ওঠা হৃদয় চিহ্ন
 * - কানের কাছে ফিসফিস (WHISPER): মৃদু সাউন্ড ওয়েভ
 */
object EmoParticles {

    private val tearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF5EE8FF.toInt()
        style = Paint.Style.FILL
    }
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFC857.toInt()
        style = Paint.Style.FILL
    }
    private val heartPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFF6B9C.toInt()
        style = Paint.Style.FILL
    }
    private val whisperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF36D1FF.toInt()
        style = Paint.Style.STROKE
    }
    private val sparklePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF9DF2FF.toInt()
        style = Paint.Style.FILL
    }
    private val zzzPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFA5D8FF.toInt()
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val musicPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFC4A1FF.toInt()
        style = Paint.Style.FILL
    }
    private val angerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFF5A76.toInt()
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    fun draw(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        plateW: Float,
        plateH: Float,
        eyeGap: Float,
        isCrying: Boolean,
        mood: FaceId,
        effect: BodyEffect,
        effectAgeMs: Long,
        nowMs: Long,
    ) {
        if (isCrying) {
            drawTears(canvas, cx, cy, plateH, eyeGap, nowMs)
        }
        val activeEffect = when {
            isCrying -> BodyEffect.NONE
            mood == FaceId.DIZZY || mood == FaceId.SWIRL -> BodyEffect.STARS
            mood == FaceId.REST -> BodyEffect.ZZZ
            mood == FaceId.FURIOUS || mood == FaceId.ANGRY -> BodyEffect.ANGER_SPARK
            mood == FaceId.GIGGLE || mood == FaceId.BEAMING || mood == FaceId.HYPED ->
                if (effect != BodyEffect.NONE && effectAgeMs in 0L..2600L) effect else BodyEffect.SPARKLES
            effect in setOf(
                BodyEffect.STAR_BURST,
                BodyEffect.HOLO_SCAN,
                BodyEffect.FOX_EMBERS,
                BodyEffect.MIST_HEARTS,
                BodyEffect.CLOUD_PUFFS,
                BodyEffect.RAINBOW_ARC,
                BodyEffect.SLIME_DROPLETS,
            ) -> effect
            effect != BodyEffect.NONE && effectAgeMs in 0L..2600L -> effect
            else -> BodyEffect.NONE
        }
        when (activeEffect) {
            BodyEffect.STARS -> drawSpinningStars(canvas, cx, cy, plateW, plateH, nowMs)
            BodyEffect.HEARTS -> drawRisingHearts(canvas, cx, cy, plateW, plateH, effectAgeMs)
            BodyEffect.WHISPER -> drawWhisperRings(canvas, cx, cy, plateW, plateH, nowMs)
            BodyEffect.TEARS -> if (!isCrying) drawTears(canvas, cx, cy, plateH, eyeGap, nowMs)
            BodyEffect.SPARKLES -> drawTwinkleSparkles(canvas, cx, cy, plateW, plateH, nowMs)
            BodyEffect.ZZZ -> drawSleepyZzz(canvas, cx, cy, plateW, plateH, nowMs)
            BodyEffect.MUSIC -> drawMusicNotes(canvas, cx, cy, plateW, plateH, nowMs)
            BodyEffect.ANGER_SPARK -> drawAngerSparks(canvas, cx, cy, plateW, plateH, nowMs)
            BodyEffect.STAR_BURST -> drawCosmicStarBurst(canvas, cx, cy, plateW, plateH, nowMs)
            BodyEffect.HOLO_SCAN -> drawHoloScanArcs(canvas, cx, cy, plateW, plateH, nowMs)
            BodyEffect.FOX_EMBERS -> drawFoxEmbers(canvas, cx, cy, plateW, plateH, nowMs)
            BodyEffect.MIST_HEARTS -> drawMistHearts(canvas, cx, cy, plateW, plateH, nowMs)
            BodyEffect.CLOUD_PUFFS -> drawCloudPuffs(canvas, cx, cy, plateW, plateH, nowMs)
            BodyEffect.RAINBOW_ARC -> drawRainbowArc(canvas, cx, cy, plateW, plateH, nowMs)
            BodyEffect.SLIME_DROPLETS -> drawSlimeDroplets(canvas, cx, cy, plateW, plateH, nowMs)
            BodyEffect.NONE -> {}
        }
    }

    private fun drawCosmicStarBurst(canvas: Canvas, cx: Float, cy: Float, w: Float, h: Float, nowMs: Long) {
        val phase = (nowMs % 3200L) / 3200f
        val baseR = (h * 0.055f).coerceAtLeast(4.5f)
        val spots = listOf(-0.56f to -0.34f, 0.56f to -0.26f, -0.50f to 0.28f, 0.52f to 0.30f)
        spots.forEachIndexed { idx, (rx, ry) ->
            val p = (phase + idx * 0.25f) % 1f
            val pulse = sin(p * PI.toFloat()).coerceAtLeast(0f)
            sparklePaint.color = if (idx % 2 == 0) 0xFFE5D4FF.toInt() else 0xFFFFD86F.toInt()
            sparklePaint.alpha = (pulse * 215).toInt().coerceIn(0, 255)
            drawFourPointStar(canvas, cx + w * rx, cy + h * ry - p * h * 0.08f, baseR * (0.6f + 0.6f * pulse), sparklePaint)
        }
    }

    private fun drawHoloScanArcs(canvas: Canvas, cx: Float, cy: Float, w: Float, h: Float, nowMs: Long) {
        val phase = (nowMs % 2200L) / 2200f
        whisperPaint.color = 0xFF38E8FF.toInt()
        whisperPaint.strokeWidth = (h * 0.014f).coerceAtLeast(1.6f)
        for (ring in 0..1) {
            val p = (phase + ring * 0.5f) % 1f
            val rX = w * (0.48f + p * 0.20f)
            val rY = h * (0.42f + p * 0.16f)
            whisperPaint.alpha = ((1f - p) * 145).toInt().coerceIn(0, 255)
            val rect = RectF(cx - rX, cy - rY, cx + rX, cy + rY)
            canvas.drawArc(rect, -32f, 64f, false, whisperPaint)
            canvas.drawArc(rect, 148f, 64f, false, whisperPaint)
        }
    }

    private fun drawFoxEmbers(canvas: Canvas, cx: Float, cy: Float, w: Float, h: Float, nowMs: Long) {
        val phase = (nowMs % 2000L) / 2000f
        val r = (h * 0.038f).coerceAtLeast(3.2f)
        for (i in 0..3) {
            val p = (phase + i * 0.24f) % 1f
            val side = if (i % 2 == 0) -1f else 1f
            val ex = cx + side * w * (0.44f + i * 0.05f) + sin(p * PI.toFloat() * 3f) * r * 1.4f
            val ey = cy + h * 0.24f - p * h * 0.72f
            starPaint.color = if (i % 2 == 0) 0xFFFF9142.toInt() else 0xFFFFD166.toInt()
            starPaint.alpha = (sin(p * PI.toFloat()) * 220).toInt().coerceIn(0, 255)
            canvas.drawCircle(ex, ey, r * (1f - p * 0.45f), starPaint)
        }
    }

    private fun drawMistHearts(canvas: Canvas, cx: Float, cy: Float, w: Float, h: Float, nowMs: Long) {
        val phase = (nowMs % 3400L) / 3400f
        val sz = (h * 0.052f).coerceAtLeast(5f)
        for (i in 0..2) {
            val p = (phase + i * 0.33f) % 1f
            val hx = cx + (i - 1) * w * 0.42f + sin(p * PI.toFloat() * 2f) * 6f
            val hy = cy - h * 0.08f - p * h * 0.44f
            heartPaint.color = if (i == 1) 0xFFFF88B5.toInt() else 0xFFA27BFF.toInt()
            heartPaint.alpha = (sin(p * PI.toFloat()) * 175).toInt().coerceIn(0, 255)
            val hp = Path().apply {
                moveTo(hx, hy + sz * 0.55f)
                cubicTo(hx - sz * 1.1f, hy - sz * 0.1f, hx - sz * 0.55f, hy - sz * 0.9f, hx, hy - sz * 0.3f)
                cubicTo(hx + sz * 0.55f, hy - sz * 0.9f, hx + sz * 1.1f, hy - sz * 0.1f, hx, hy + sz * 0.55f)
                close()
            }
            canvas.drawPath(hp, heartPaint)
        }
    }

    private fun drawCloudPuffs(canvas: Canvas, cx: Float, cy: Float, w: Float, h: Float, nowMs: Long) {
        val phase = (nowMs % 3000L) / 3000f
        val br = (h * 0.048f).coerceAtLeast(4.2f)
        for (i in 0..3) {
            val p = (phase + i * 0.25f) % 1f
            val bx = cx + (if (i % 2 == 0) -1f else 1f) * w * (0.45f + (i / 2) * 0.12f)
            val by = cy + h * 0.18f - p * h * 0.62f
            sparklePaint.color = if (i % 2 == 0) 0xFFFFFFFF.toInt() else 0xFFA8E2FF.toInt()
            sparklePaint.alpha = (sin(p * PI.toFloat()) * 195).toInt().coerceIn(0, 255)
            canvas.drawCircle(bx, by, br * (0.7f + 0.4f * sin(p * PI.toFloat())), sparklePaint)
        }
    }

    private fun drawRainbowArc(canvas: Canvas, cx: Float, cy: Float, w: Float, h: Float, nowMs: Long) {
        val shimmer = 0.72f + 0.28f * sin((nowMs % 2400L) / 2400f * 2f * PI.toFloat())
        val colors = intArrayOf(
            0xFFFF7EA8.toInt(),
            0xFFFFB74D.toInt(),
            0xFFFFEE58.toInt(),
            0xFF66E8A6.toInt(),
            0xFF5CD4FF.toInt(),
        )
        val bandStroke = (h * 0.022f).coerceIn(2.0f, 5.2f)
        whisperPaint.strokeWidth = bandStroke
        val baseRx = w * 0.56f
        val baseRy = h * 0.46f
        val arcCy = cy - h * 0.10f
        for (i in colors.indices) {
            val shrink = i * bandStroke * 0.92f
            whisperPaint.color = colors[i]
            whisperPaint.alpha = (shimmer * 185).toInt().coerceIn(40, 210)
            val rect = RectF(cx - baseRx + shrink, arcCy - baseRy + shrink, cx + baseRx - shrink, arcCy + baseRy - shrink)
            canvas.drawArc(rect, 200f, 140f, false, whisperPaint)
        }
        drawTwinkleSparkles(canvas, cx, cy, w * 1.12f, h * 0.95f, nowMs)
    }

    private fun drawSlimeDroplets(canvas: Canvas, cx: Float, cy: Float, w: Float, h: Float, nowMs: Long) {
        val phase = (nowMs % 1800L) / 1800f
        val dr = (h * 0.052f).coerceAtLeast(4.5f)
        for (i in 0..4) {
            val p = (phase + i * 0.2f) % 1f
            val angle = -PI.toFloat() * 0.9f + i * (PI.toFloat() * 0.45f)
            val dist = 0.52f + p * 0.34f
            val dx = cx + cos(angle) * w * dist * 0.72f
            val dy = cy - h * 0.05f + sin(angle) * h * dist * 0.68f - sin(p * PI.toFloat()) * h * 0.14f
            val alpha = (sin(p * PI.toFloat()) * 235).toInt().coerceIn(0, 255)
            val r = dr * (0.75f + 0.45f * sin(p * PI.toFloat()))
            sparklePaint.color = 0xFF7AD1FF.toInt()
            sparklePaint.alpha = alpha
            canvas.drawCircle(dx, dy, r, sparklePaint)
            sparklePaint.color = 0xFFFFFFFF.toInt()
            sparklePaint.alpha = (alpha * 0.85f).toInt().coerceIn(0, 255)
            canvas.drawCircle(dx - r * 0.30f, dy - r * 0.30f, (r * 0.32f).coerceAtLeast(1.2f), sparklePaint)
        }
    }

    private fun drawTears(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        plateH: Float,
        eyeGap: Float,
        nowMs: Long,
    ) {
        val cycleMs = 950L
        val eyeY = cy + plateH * 0.08f
        val fallDist = plateH * 0.36f
        val r = (plateH * 0.055f).coerceAtLeast(5f)

        for (side in listOf(-1f, 1f)) {
            for (dropIdx in 0..1) {
                val offset = (nowMs + dropIdx * (cycleMs / 2) + if (side > 0f) 140L else 0L) % cycleMs
                val t = offset.toFloat() / cycleMs
                val x = cx + side * (eyeGap * 0.5f) + sin(t * PI * 2f).toFloat() * (r * 0.45f)
                val y = eyeY + t * fallDist
                val alpha = ((1f - t * t) * 245).toInt().coerceIn(0, 255)
                tearPaint.alpha = alpha
                val path = Path().apply {
                    moveTo(x, y - r * 1.45f)
                    quadTo(x + r * 1.15f, y + r * 0.3f, x, y + r)
                    quadTo(x - r * 1.15f, y + r * 0.3f, x, y - r * 1.45f)
                    close()
                }
                canvas.drawPath(path, tearPaint)
            }
        }
    }

    private fun drawSpinningStars(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        plateW: Float,
        plateH: Float,
        nowMs: Long,
    ) {
        val baseAngle = (nowMs % 2400L) / 2400f * (2f * PI.toFloat())
        val rx = plateW * 0.42f
        val ry = plateH * 0.22f
        val starR = (plateH * 0.065f).coerceAtLeast(6f)
        for (i in 0 until 4) {
            val a = baseAngle + i * (PI.toFloat() / 2f)
            val sx = cx + cos(a) * rx
            val sy = cy - plateH * 0.32f + sin(a) * ry * 0.45f
            starPaint.alpha = (165 + (sin(a) * 80).toInt()).coerceIn(60, 255)
            drawFourPointStar(canvas, sx, sy, starR, starPaint)
        }
    }

    private fun drawTwinkleSparkles(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        plateW: Float,
        plateH: Float,
        nowMs: Long,
    ) {
        val spots = listOf(
            Triple(-0.41f, -0.28f, 0.0f),
            Triple(0.41f, -0.26f, 0.33f),
            Triple(-0.34f, 0.26f, 0.66f),
            Triple(0.36f, 0.24f, 0.18f),
        )
        val baseR = (plateH * 0.062f).coerceAtLeast(5f)
        val phaseBase = (nowMs % 1800L) / 1800f
        spots.forEach { (rx, ry, shift) ->
            val p = (phaseBase + shift) % 1f
            val pulse = sin(p * PI.toFloat()).coerceAtLeast(0f)
            if (pulse > 0.08f) {
                sparklePaint.alpha = (pulse * 225).toInt().coerceIn(0, 255)
                drawFourPointStar(
                    canvas,
                    cx + plateW * rx,
                    cy + plateH * ry - p * plateH * 0.06f,
                    baseR * (0.55f + 0.65f * pulse),
                    sparklePaint,
                )
            }
        }
    }

    private fun drawSleepyZzz(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        plateW: Float,
        plateH: Float,
        nowMs: Long,
    ) {
        val cycleMs = 2600L
        zzzPaint.strokeWidth = (plateH * 0.018f).coerceAtLeast(1.8f)
        for (i in 0..2) {
            val p = ((nowMs + i * 850L) % cycleMs).toFloat() / cycleMs
            val zx = cx + plateW * (0.28f + i * 0.07f) + sin(p * PI.toFloat() * 2f) * plateW * 0.025f
            val zy = cy - plateH * (0.14f + p * 0.36f)
            val sz = (plateH * (0.055f + p * 0.045f)).coerceAtLeast(5f)
            zzzPaint.alpha = ((1f - p) * 210).toInt().coerceIn(0, 255)
            val path = Path().apply {
                moveTo(zx - sz, zy - sz)
                lineTo(zx + sz, zy - sz)
                lineTo(zx - sz, zy + sz)
                lineTo(zx + sz, zy + sz)
            }
            canvas.drawPath(path, zzzPaint)
        }
    }

    private fun drawMusicNotes(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        plateW: Float,
        plateH: Float,
        nowMs: Long,
    ) {
        val cycleMs = 1900L
        val r = (plateH * 0.048f).coerceAtLeast(4.5f)
        val sides = listOf(-0.42f to 0L, 0.42f to 620L, -0.35f to 1180L)
        sides.forEach { (rx, delay) ->
            val p = ((nowMs + delay) % cycleMs).toFloat() / cycleMs
            val nx = cx + plateW * rx + sin(p * PI.toFloat() * 3f) * r * 1.3f
            val ny = cy + plateH * 0.10f - p * plateH * 0.56f
            val alpha = (sin(p * PI.toFloat()) * 235).toInt().coerceIn(0, 255)
            musicPaint.alpha = alpha
            canvas.drawCircle(nx, ny, r, musicPaint)
            musicPaint.strokeWidth = (r * 0.42f).coerceAtLeast(1.8f)
            musicPaint.style = Paint.Style.STROKE
            canvas.drawLine(nx + r * 0.72f, ny, nx + r * 0.72f, ny - r * 2.5f, musicPaint)
            canvas.drawLine(nx + r * 0.72f, ny - r * 2.5f, nx + r * 1.9f, ny - r * 1.9f, musicPaint)
            musicPaint.style = Paint.Style.FILL
        }
    }

    private fun drawAngerSparks(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        plateW: Float,
        plateH: Float,
        nowMs: Long,
    ) {
        val pulse = 0.78f + 0.25f * sin((nowMs % 420L) / 420f * 2f * PI.toFloat())
        val ax = cx + plateW * 0.36f
        val ay = cy - plateH * 0.30f
        val ar = (plateH * 0.075f * pulse).coerceAtLeast(6f)
        angerPaint.strokeWidth = (plateH * 0.02f).coerceAtLeast(2f)
        angerPaint.alpha = 225
        canvas.drawArc(RectF(ax - ar * 1.35f, ay - ar * 1.35f, ax, ay), 15f, 75f, false, angerPaint)
        canvas.drawArc(RectF(ax, ay - ar * 1.35f, ax + ar * 1.35f, ay), 90f, 75f, false, angerPaint)
        canvas.drawArc(RectF(ax, ay, ax + ar * 1.35f, ay + ar * 1.35f), 195f, 75f, false, angerPaint)
        canvas.drawArc(RectF(ax - ar * 1.35f, ay, ax, ay + ar * 1.35f), 285f, 75f, false, angerPaint)
    }

    private fun drawFourPointStar(canvas: Canvas, sx: Float, sy: Float, starR: Float, paint: Paint) {
        val path = Path().apply {
            moveTo(sx, sy - starR)
            lineTo(sx + starR * 0.28f, sy - starR * 0.28f)
            lineTo(sx + starR, sy)
            lineTo(sx + starR * 0.28f, sy + starR * 0.28f)
            lineTo(sx, sy + starR)
            lineTo(sx - starR * 0.28f, sy + starR * 0.28f)
            lineTo(sx - starR, sy)
            lineTo(sx - starR * 0.28f, sy - starR * 0.28f)
            close()
        }
        canvas.drawPath(path, paint)
    }

    private fun drawRisingHearts(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        plateW: Float,
        plateH: Float,
        ageMs: Long,
    ) {
        val t = (ageMs.toFloat() / 2400f).coerceIn(0f, 1f)
        val size = (plateH * 0.09f).coerceAtLeast(8f)
        val offsets = listOf(-0.32f, 0.0f, 0.30f)
        offsets.forEachIndexed { idx, relX ->
            val phase = ((t + idx * 0.16f) % 1f)
            val hx = cx + relX * plateW + sin(phase * PI * 3f).toFloat() * 10f
            val hy = cy + plateH * 0.12f - phase * (plateH * 0.65f)
            heartPaint.alpha = ((1f - phase) * 240).toInt().coerceIn(0, 255)
            val path = Path().apply {
                moveTo(hx, hy + size * 0.6f)
                cubicTo(
                    hx - size * 1.2f, hy - size * 0.1f,
                    hx - size * 0.6f, hy - size * 1.0f,
                    hx, hy - size * 0.35f,
                )
                cubicTo(
                    hx + size * 0.6f, hy - size * 1.0f,
                    hx + size * 1.2f, hy - size * 0.1f,
                    hx, hy + size * 0.6f,
                )
                close()
            }
            canvas.drawPath(path, heartPaint)
        }
    }

    private fun drawWhisperRings(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        plateW: Float,
        plateH: Float,
        nowMs: Long,
    ) {
        val phase = (nowMs % 1400L) / 1400f
        whisperPaint.strokeWidth = (plateH * 0.015f).coerceAtLeast(2f)
        for (ring in 0..1) {
            val p = (phase + ring * 0.5f) % 1f
            val pad = p * (plateW * 0.12f)
            whisperPaint.alpha = ((1f - p) * 140).toInt().coerceIn(0, 255)
            val rect = RectF(
                cx - plateW * 0.48f - pad,
                cy - plateH * 0.46f - pad * 0.5f,
                cx + plateW * 0.48f + pad,
                cy + plateH * 0.46f + pad * 0.5f,
            )
            canvas.drawRoundRect(rect, plateH * 0.24f, plateH * 0.24f, whisperPaint)
        }
    }
}
