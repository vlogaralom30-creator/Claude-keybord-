package com.banglakeys.app.robot

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.sin

/**
 * Shared HD Vector Prop Renderer for ALL 3 EMO Forms (Purple 3D, Blue Cyber, Old Classic Visor).
 * Renders [EmoProp.HEADPHONES], [EmoProp.MIC], and [EmoProp.GUITAR] cleanly scaled to the head/body.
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
    ) {
        if (prop == EmoProp.NONE || bodyW <= 0f || bodyH <= 0f) return
        val t = (nowMs % 60_000L) / 1000f
        val beat = 0.5f + 0.5f * sin(t * 7.8f)

        when (prop) {
            EmoProp.HEADPHONES -> drawHeadphones(canvas, cx, cy, bodyW, bodyH, accentColor, isLightVisor, isOldFace, beat)
            EmoProp.MIC -> drawMicrophone(canvas, cx, cy, bodyW, bodyH, accentColor, isLightVisor, isOldFace, beat)
            EmoProp.GUITAR -> drawGuitar(canvas, cx, cy, bodyW, bodyH, accentColor, isLightVisor, isOldFace, beat, t)
            EmoProp.NONE -> Unit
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

        // Curved cushioned headband arching over top
        val bandRect = RectF(cx - spanX, topY, cx + spanX, earY + h * 0.34f)
        if (!isLight) {
            glowPaint.color = rgb or ((90 + (beat * 85).toInt()) shl 24)
            glowPaint.strokeWidth = (w * 0.075f).coerceAtLeast(6f)
            canvas.drawArc(bandRect, 185f, 170f, false, glowPaint)
        }
        strokePaint.color = bandColor
        strokePaint.strokeWidth = (w * 0.055f).coerceAtLeast(4.5f)
        canvas.drawArc(bandRect, 185f, 170f, false, strokePaint)

        // Inner highlight on headband
        strokePaint.color = if (isLight) 0xFFCCB8FF.toInt() else 0xFF9CEEFF.toInt()
        strokePaint.strokeWidth = (w * 0.018f).coerceAtLeast(1.8f)
        val innerBand = RectF(bandRect.left + w * 0.02f, bandRect.top + h * 0.02f, bandRect.right - w * 0.02f, bandRect.bottom)
        canvas.drawArc(innerBand, 200f, 140f, false, strokePaint)

        // Left & Right Earcups + beat ring pulses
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

            // Pulsing audio waves flanking earcups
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
    ) {
        val micX = if (isOldFace) cx + w * 0.36f else cx + w * 0.40f
        val micY = if (isOldFace) cy + h * 0.22f else cy + h * 0.16f
        val headR = (w * 0.088f).coerceAtLeast(7f)

        canvas.save()
        canvas.rotate(-22f, micX, micY)

        // Handle shaft
        val shaftW = headR * 0.62f
        val shaftH = headR * 2.4f
        fillPaint.shader = LinearGradient(
            micX - shaftW, micY, micX + shaftW, micY + shaftH,
            if (isLight) 0xFF4B3D78.toInt() else 0xFF1F3246.toInt(),
            if (isLight) 0xFF281F45.toInt() else 0xFF0A141E.toInt(),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(
            RectF(micX - shaftW * 0.5f, micY + headR * 0.5f, micX + shaftW * 0.5f, micY + shaftH),
            shaftW * 0.4f,
            shaftW * 0.4f,
            fillPaint,
        )
        fillPaint.shader = null

        // Accent ring collar
        fillPaint.color = accentColor
        canvas.drawRoundRect(
            RectF(micX - shaftW * 0.66f, micY + headR * 0.42f, micX + shaftW * 0.66f, micY + headR * 0.85f),
            shaftW * 0.3f,
            shaftW * 0.3f,
            fillPaint,
        )

        // Chrome mesh mic head
        fillPaint.shader = LinearGradient(
            micX - headR, micY - headR, micX + headR, micY + headR,
            0xFFF2F8FF.toInt(),
            if (isLight) 0xFF909BB8.toInt() else 0xFF56748E.toInt(),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(micX, micY, headR, fillPaint)
        fillPaint.shader = null

        // Mesh grille cross line
        strokePaint.color = 0x88202B38.toInt()
        strokePaint.strokeWidth = (headR * 0.18f).coerceAtLeast(1.3f)
        canvas.drawLine(micX - headR * 0.88f, micY, micX + headR * 0.88f, micY, strokePaint)

        // Sound wave rings radiating toward EMO's mouth
        strokePaint.color = if (isLight) 0xFF7B5CFA.toInt() else accentColor
        strokePaint.alpha = (120 + (beat * 120).toInt()).coerceIn(60, 240)
        strokePaint.strokeWidth = (headR * 0.18f).coerceAtLeast(1.4f)
        for (ring in listOf(1.45f, 1.95f)) {
            val rr = headR * ring * (0.94f + beat * 0.12f)
            canvas.drawArc(RectF(micX - rr, micY - rr, micX + rr, micY + rr), 140f, 80f, false, strokePaint)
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
    ) {
        val gCx = cx - w * 0.04f
        val gCy = if (isOldFace) cy + h * 0.36f else cy + h * 0.25f
        val gLen = w * 0.86f
        val bodyR = (w * 0.17f).coerceAtLeast(12f)

        canvas.save()
        canvas.rotate(-24f + sin(t * 9f) * 3.5f, gCx, gCy)

        // Guitar Neck extending left-upward
        val neckW = bodyR * 0.34f
        val neckRect = RectF(gCx - gLen * 0.56f, gCy - neckW * 0.5f, gCx + bodyR * 0.25f, gCy + neckW * 0.5f)
        fillPaint.color = if (isLight) 0xFF3E2B5C.toInt() else 0xFF142230.toInt()
        canvas.drawRoundRect(neckRect, neckW * 0.3f, neckW * 0.3f, fillPaint)

        // Headstock & tuning pegs
        val headRect = RectF(gCx - gLen * 0.65f, gCy - neckW * 0.82f, gCx - gLen * 0.53f, gCy + neckW * 0.82f)
        fillPaint.color = if (isLight) 0xFFFF6B9C.toInt() else accentColor
        canvas.drawRoundRect(headRect, neckW * 0.3f, neckW * 0.3f, fillPaint)

        // Double-cutaway Guitar Body
        val guitarColorTop = if (isLight) 0xFFFF6596.toInt() else accentColor
        val guitarColorBot = if (isLight) 0xFF7D58E6.toInt() else 0xFF147BB5.toInt()
        val bodyPath = Path().apply {
            addOval(RectF(gCx - bodyR * 0.45f, gCy - bodyR * 0.85f, gCx + bodyR * 0.55f, gCy + bodyR * 0.85f), Path.Direction.CW)
            addOval(RectF(gCx + bodyR * 0.25f, gCy - bodyR * 1.05f, gCx + bodyR * 1.48f, gCy + bodyR * 1.05f), Path.Direction.CW)
        }
        fillPaint.shader = LinearGradient(
            gCx - bodyR, gCy - bodyR, gCx + bodyR * 1.4f, gCy + bodyR,
            guitarColorTop,
            guitarColorBot,
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(bodyPath, fillPaint)
        fillPaint.shader = null

        strokePaint.color = if (isLight) 0xFFFFFFFF.toInt() else 0xFFB8F4FF.toInt()
        strokePaint.alpha = 200
        strokePaint.strokeWidth = (bodyR * 0.10f).coerceAtLeast(1.4f)
        canvas.drawPath(bodyPath, strokePaint)

        // White pickguard & pickup bridge
        fillPaint.color = 0xEEFFFFFF.toInt()
        canvas.drawOval(RectF(gCx + bodyR * 0.18f, gCy + bodyR * 0.08f, gCx + bodyR * 0.86f, gCy + bodyR * 0.72f), fillPaint)

        // Glowing strings vibrating on beat
        strokePaint.color = if (isLight) 0xFFFFF4C2.toInt() else 0xFFE6FCFF.toInt()
        strokePaint.alpha = (160 + (beat * 95).toInt()).coerceIn(100, 255)
        strokePaint.strokeWidth = (bodyR * 0.055f).coerceAtLeast(1f)
        for (offset in listOf(-neckW * 0.22f, 0f, neckW * 0.22f)) {
            val vib = sin(t * 28f + offset) * (bodyR * 0.04f)
            canvas.drawLine(gCx - gLen * 0.54f, gCy + offset, gCx + bodyR * 1.05f, gCy + offset + vib, strokePaint)
        }
        strokePaint.alpha = 255
        canvas.restore()
    }
}
