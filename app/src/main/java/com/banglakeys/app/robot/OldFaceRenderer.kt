package com.banglakeys.app.robot

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * ক্লাসিক পুরনো EMO ফেস (Old EMO Visor) HD রেন্ডারার।
 * স্ক্রিনশটের মতো চওড়া গোলাকার-আয়তাকার সাইবার ভিসর ফ্রেম + গ্লোয়িং সায়ান চোখ/ফেস,
 * কানের নিয়ন LED বার, উপরের গ্লাস শীন রিফ্লেকশন, ব্লাশ এবং লাইভ মুড-টু-মোশন স্প্রিং অ্যানিমেশন।
 */
object OldFaceRenderer {

    private const val CYAN = 0xFF36D1FF.toInt()
    private const val CYAN_SOFT = 0xFF8BE8FF.toInt()

    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val platePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val plateGlowRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val plateRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glassSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val earPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val blushPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    fun draw(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        maxW: Float,
        maxH: Float,
        pose: RobotBodyPose,
        hdEyesEnabled: Boolean,
        hdStyle: HdEyeStyle,
        face: FaceId,
        blink: Float = 0f,
        gazeNormX: Float = 0f,
        gazeNormY: Float = 0f,
        isCrying: Boolean = false,
        effect: BodyEffect = BodyEffect.NONE,
        effectAgeMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
        visorBounceX: Float = 1f,
        visorBounceY: Float = 1f,
        accentColor: Int = CYAN,
    ): RectF {
        if (maxW <= 0f || maxH <= 0f) return RectF()

        val t = (nowMs % 60_000L) / 1000f
        val pulse = 0.78f + 0.22f * sin(t * 2.8f)

        val plateW = min(maxW * 0.80f, maxH * 1.48f).coerceAtLeast(110f) * pose.squashX
        val plateH = min(maxH * 0.78f, plateW * 0.56f).coerceAtLeast(76f) * pose.squashY
        val liftPx = pose.jumpLiftNorm * maxH * 0.26f
        val drawCx = cx + gazeNormX * plateW * 0.015f
        val drawCy = cy - liftPx + gazeNormY * plateH * 0.015f

        val rgb = accentColor and 0x00FFFFFF
        val radius = plateH * 0.24f

        // 1. Wide Neon Ambient Halo behind the visor
        val haloR = maxOf(plateW, plateH) * 0.66f
        haloPaint.shader = RadialGradient(
            drawCx,
            drawCy,
            haloR.coerceAtLeast(24f),
            intArrayOf(
                rgb or (((0x44 * pulse).toInt().coerceIn(24, 96)) shl 24),
                rgb or (0x18 shl 24),
                0x00000000,
            ),
            floatArrayOf(0.25f, 0.68f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(drawCx, drawCy, haloR, haloPaint)
        haloPaint.shader = null

        canvas.save()
        canvas.rotate(pose.bodyTiltDeg * 0.65f, drawCx, drawCy)

        val plateRect = RectF(
            drawCx - plateW / 2f,
            drawCy - plateH / 2f,
            drawCx + plateW / 2f,
            drawCy + plateH / 2f,
        )

        // 2. Pulsing Cyber Ear-Pod LEDs flanking left & right edges
        val earW = (plateW * 0.028f).coerceIn(4f, 12f)
        val earH = plateH * 0.34f
        val earGap = earW * 0.65f
        for (side in listOf(-1f, 1f)) {
            val ex = if (side < 0f) plateRect.left - earGap - earW else plateRect.right + earGap
            val earRect = RectF(ex, drawCy - earH / 2f, ex + earW, drawCy + earH / 2f)
            earPaint.color = rgb or (((0x85 * pulse).toInt().coerceIn(60, 175)) shl 24)
            canvas.drawRoundRect(earRect, earW * 0.5f, earW * 0.5f, earPaint)
        }

        // 3. Smoked Cyber Visor Screen Plate
        platePaint.shader = LinearGradient(
            drawCx,
            plateRect.top,
            drawCx,
            plateRect.bottom,
            0xDD0A1522.toInt(),
            0xEE040911.toInt(),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(plateRect, radius, radius, platePaint)
        platePaint.shader = null

        // Outer neon rim bloom + crisp cyan outline
        plateGlowRimPaint.color = rgb or (((0x42 * pulse).toInt().coerceIn(28, 95)) shl 24)
        plateGlowRimPaint.strokeWidth = (plateH * 0.036f).coerceAtLeast(4f)
        canvas.drawRoundRect(plateRect, radius, radius, plateGlowRimPaint)

        plateRimPaint.color = rgb or (0x99 shl 24)
        plateRimPaint.strokeWidth = (plateH * 0.014f).coerceAtLeast(1.8f)
        canvas.drawRoundRect(plateRect, radius, radius, plateRimPaint)

        // 4. Curved Top Glass Glare Sheen (HD visor glass finish)
        canvas.save()
        val clipPath = Path().apply { addRoundRect(plateRect, radius, radius, Path.Direction.CW) }
        canvas.clipPath(clipPath)
        val sheenRect = RectF(
            plateRect.left + plateW * 0.06f,
            plateRect.top - plateH * 0.14f,
            plateRect.right - plateW * 0.06f,
            plateRect.top + plateH * 0.34f,
        )
        glassSheenPaint.shader = LinearGradient(
            drawCx,
            plateRect.top,
            drawCx,
            sheenRect.bottom,
            0x26E0F8FF.toInt(),
            0x00E0F8FF,
            Shader.TileMode.CLAMP,
        )
        canvas.drawOval(sheenRect, glassSheenPaint)
        glassSheenPaint.shader = null
        canvas.restore()

        // 5. Cheek Blush inside visor when cute/happy/petted
        if (pose.showCheekBlush) {
            blushPaint.color = 0xFFFF6B9C.toInt()
            blushPaint.alpha = 88
            val cheekY = drawCy + plateH * 0.21f
            val cheekDx = plateW * 0.31f
            val cheekRx = plateW * 0.075f
            val cheekRy = plateH * 0.068f
            canvas.drawOval(RectF(drawCx - cheekDx - cheekRx, cheekY - cheekRy, drawCx - cheekDx + cheekRx, cheekY + cheekRy), blushPaint)
            canvas.drawOval(RectF(drawCx + cheekDx - cheekRx, cheekY - cheekRy, drawCx + cheekDx + cheekRx, cheekY + cheekRy), blushPaint)
        }

        // 6. Inner Classic Glowing Face / 8 HD Cartoon Eyes
        val eyeGap = plateW * 0.43f
        if (hdEyesEnabled) {
            val eyeRadius = min(plateH * 0.29f, plateW * 0.165f).coerceAtLeast(10f)
            HdEyeRenderer.draw(
                canvas = canvas,
                style = hdStyle,
                cx = drawCx,
                cy = drawCy,
                plateW = plateW,
                plateH = plateH,
                eyeGap = eyeGap,
                eyeRadius = eyeRadius,
                blink = blink,
                gazeNormX = gazeNormX,
                gazeNormY = gazeNormY,
                scaleX = visorBounceX,
                scaleY = visorBounceY,
                accentColor = accentColor,
                platePaint = null,
                plateOutline = null,
                nowMs = nowMs,
                glow = true,
                lightVisor = false,
            )
        } else {
            eyePaint.color = accentColor
            eyePaint.alpha = 245
            FaceRenderer.draw(
                canvas = canvas,
                face = face,
                cx = drawCx,
                cy = drawCy,
                plateW = plateW,
                plateH = plateH,
                eyeGap = eyeGap * 0.94f,
                eyeSize = plateH * 0.245f,
                blink = blink,
                eyePaint = eyePaint,
                platePaint = null,
                plateOutline = null,
                gazeX = gazeNormX * (plateW * 0.085f),
                gazeY = gazeNormY * (plateH * 0.085f),
                scaleX = visorBounceX,
                scaleY = visorBounceY,
                glow = true,
            )
        }

        // 7. Live Particles (tears, sparkles, zzz, music notes, hearts, anger sparks)
        EmoParticles.draw(
            canvas = canvas,
            cx = drawCx,
            cy = drawCy,
            plateW = plateW,
            plateH = plateH,
            eyeGap = eyeGap,
            isCrying = isCrying,
            mood = if (hdEyesEnabled && hdStyle == HdEyeStyle.GOOGLY) FaceId.SWIRL else face,
            effect = effect,
            effectAgeMs = effectAgeMs,
            nowMs = nowMs,
        )

        // Subtle animated bottom wave-line sparkle when jumping/dancing
        if (pose.waveLinesAlpha > 0.12f) {
            val lineAlpha = (pose.waveLinesAlpha * 170).toInt().coerceIn(0, 220)
            plateRimPaint.color = (CYAN_SOFT and 0x00FFFFFF) or (lineAlpha shl 24)
            plateRimPaint.strokeWidth = (plateH * 0.018f).coerceAtLeast(2f)
            val tickLen = plateW * 0.045f
            for (side in listOf(-1f, 1f)) {
                val sx = drawCx + side * (plateW * 0.53f)
                val sy = drawCy - plateH * 0.28f
                canvas.drawLine(sx, sy, sx + side * tickLen, sy - tickLen * 0.7f, plateRimPaint)
            }
        }

        // 8. Interactive Stage Props (Headphones, Mic, Guitar, or Held Coach Board) on Classic Old Visor
        EmoPropRenderer.draw(
            canvas = canvas,
            cx = drawCx,
            cy = drawCy,
            bodyW = plateW,
            bodyH = plateH,
            prop = pose.prop,
            accentColor = accentColor,
            isLightVisor = false,
            isOldFace = true,
            nowMs = nowMs,
            anchor = PropAnchorSpec.OLD_FACE,
            boardTitle = pose.boardTitle,
            boardAccentColor = pose.boardAccentHex.takeIf { it != 0 } ?: accentColor,
        )

        canvas.restore()

        return RectF(
            drawCx - plateW * 0.56f,
            drawCy - plateH * 0.58f,
            drawCx + plateW * 0.56f,
            drawCy + plateH * 0.58f,
        )
    }
}
