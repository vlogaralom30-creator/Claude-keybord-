package com.banglakeys.app.robot

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * EMO V4: ক্লাসিক গ্লসি স্কাই-ব্লু Slime রেন্ডারার।
 *
 * স্ক্রিনশট রেফারেন্সের মতোই:
 * - নরম চ্যাপ্টা স্কুইশি আইডল ডোম, লাফে লম্বা ডিম্বাকৃতি স্ট্রেচ, ল্যান্ডিংয়ে ফ্ল্যাট প্যানকেক স্কোয়াশ
 * - উজ্জ্বল সাদা রিম আউটলাইন + টপ-লেফট গ্লসি স্পেকুলার ডট ও হাইলাইট + নিচের ডার্ক ক্রিসেন্ট শেড
 * - গ্রাউন্ড ড্রপ শ্যাডো (লাফে ছোট হয়, সাদা আন্ডার-রিম সহ)
 * - ঝকঝকে কালো ডিম্বাকৃতি চোখ (সাদা ক্যাচলাইটসহ) অথবা খুশির বন্ধ স্কুইন্ট চোখ (`^ ^`) ও সব মুড/প্রপ সাপোর্ট
 */
object SlimeRenderer {

    private const val SKY_HIGHLIGHT = 0xFFC8ECFF.toInt()
    private const val SKY_CORE = 0xFF83CAFD.toInt()
    private const val SKY_MID = 0xFF6BB7F5.toInt()
    private const val SKY_SHADE = 0xFF4496DC.toInt()
    private const val RIM_WHITE = 0xFFFFFFFF.toInt()
    private const val EYE_DARK = 0xFF090D14.toInt()
    private const val BLUSH_PINK = 0xFFFF8AB7.toInt()

    private val shadowFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val shadowRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val innerShadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val eyeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val blushPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val motionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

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
    ): RectF {
        if (maxW <= 0f || maxH <= 0f) return RectF()

        val unit = min(maxW * 0.88f, maxH * 0.86f).coerceAtLeast(56f)
        val t = (nowMs % 60_000L) / 1000f
        val jellyBreath = sin(t * 3.1f) * 0.032f

        // Volume-preserving squash & stretch matching the 8-pose slime sprite sheet
        val liftNorm = pose.jumpLiftNorm.coerceIn(-0.08f, 0.72f)
        val airborneStretch = (liftNorm * 0.58f).coerceIn(0f, 0.36f)
        val sx = (pose.squashX * (1f + jellyBreath - airborneStretch * 0.42f) * visorBounceX).coerceIn(0.68f, 1.44f)
        val sy = (pose.squashY * (1f - jellyBreath * 0.85f + airborneStretch * 0.62f) * visorBounceY).coerceIn(0.60f, 1.48f)

        val baseW = unit * 0.78f * sx
        val baseH = unit * 0.58f * sy
        val floorY = cy + maxH * 0.37f
        val liftPx = liftNorm * unit * 0.62f
        val slimeBottomY = floorY - unit * 0.025f - liftPx
        val slimeTopY = slimeBottomY - baseH
        val slimeCy = (slimeTopY + slimeBottomY) * 0.5f

        // 1. Dark Oval Ground Shadow + subtle crisp white bottom rim (shrinks cleanly on high jumps)
        val airFactor = (liftNorm / 0.45f).coerceIn(0f, 1f)
        val shRx = unit * 0.41f * pose.shadowScaleX * (1f - airFactor * 0.38f)
        val shRy = (unit * 0.068f * (1f - airFactor * 0.32f)).coerceAtLeast(3.5f)
        val shRect = RectF(cx - shRx, floorY - shRy, cx + shRx, floorY + shRy)
        shadowFillPaint.color = 0x05080D or (((210 * (1f - airFactor * 0.25f) * pose.shadowAlpha).toInt().coerceIn(55, 225)) shl 24)
        canvas.drawOval(shRect, shadowFillPaint)

        shadowRimPaint.color = RIM_WHITE
        shadowRimPaint.alpha = (210 * (1f - airFactor * 0.2f)).toInt().coerceIn(80, 230)
        shadowRimPaint.strokeWidth = (unit * 0.011f).coerceAtLeast(1.3f)
        canvas.drawArc(shRect, 12f, 156f, false, shadowRimPaint)
        shadowRimPaint.alpha = 255

        canvas.save()
        canvas.rotate(pose.bodyTiltDeg * 0.75f, cx, slimeBottomY)

        // 2. Build organic squishy dome / egg jump / pancake landing Bezier silhouette
        val isTallJump = sy > sx * 1.08f
        val slimePath = buildSlimeDomePath(cx, slimeTopY, slimeBottomY, baseW, baseH, isTallJump)

        // 3. Ability gel aura + Glossy Sky-Blue Cel Shading + Inner Lower-Right Shadow Crescent
        if (pose.abilityGlow > 0.05f) {
            bodyPaint.shader = RadialGradient(
                cx, slimeCy, maxOf(baseW, baseH) * 0.92f,
                intArrayOf((0x667AD1FF and 0x00FFFFFF) or (((pose.abilityGlow * 130).toInt().coerceIn(0, 145)) shl 24), 0x007AD1FF),
                floatArrayOf(0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, slimeCy, maxOf(baseW, baseH) * 0.88f, bodyPaint)
            bodyPaint.shader = null
        }

        bodyPaint.shader = RadialGradient(
            cx - baseW * 0.20f,
            slimeTopY + baseH * 0.28f,
            (maxOf(baseW, baseH) * 0.96f).coerceAtLeast(18f),
            intArrayOf(SKY_HIGHLIGHT, SKY_CORE, SKY_MID, SKY_SHADE),
            floatArrayOf(0f, 0.28f, 0.72f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(slimePath, bodyPaint)
        bodyPaint.shader = null

        canvas.save()
        canvas.clipPath(slimePath)

        // Soft inner lower-right shadow depth crescent
        val shadeRect = RectF(
            cx - baseW * 0.42f,
            slimeBottomY - baseH * 0.46f,
            cx + baseW * 0.62f,
            slimeBottomY + baseH * 0.24f,
        )
        innerShadePaint.shader = LinearGradient(
            cx - baseW * 0.1f,
            shadeRect.top,
            cx + baseW * 0.2f,
            shadeRect.bottom,
            0x003B8AD4,
            0x7A2C74BC,
            Shader.TileMode.CLAMP,
        )
        canvas.drawOval(shadeRect, innerShadePaint)
        innerShadePaint.shader = null

        // Subtle inner white top rim bounce glow
        val innerRimGlow = RectF(
            cx - baseW * 0.44f,
            slimeTopY + baseH * 0.02f,
            cx + baseW * 0.44f,
            slimeTopY + baseH * 0.38f,
        )
        innerShadePaint.shader = LinearGradient(
            cx,
            innerRimGlow.top,
            cx,
            innerRimGlow.bottom,
            0x55FFFFFF,
            0x00FFFFFF,
            Shader.TileMode.CLAMP,
        )
        canvas.drawOval(innerRimGlow, innerShadePaint)
        innerShadePaint.shader = null

        // Internal rising translucent gel micro-bubbles synced to secondaryMotionPhase
        val bubPhaseBase = ((t * 0.42f + pose.secondaryMotionPhase * 0.1f) % 1f + 1f) % 1f
        for (bi in 0..2) {
            val bp = (bubPhaseBase + bi * 0.33f) % 1f
            val bx = cx + (bi - 1) * baseW * 0.23f + sin(bp * PI.toFloat() * 2f + bi) * baseW * 0.03f
            val by = slimeBottomY - baseH * (0.12f + bp * 0.65f)
            val br = (min(baseW, baseH) * (0.032f + bi * 0.008f)).coerceAtLeast(2f)
            highlightPaint.color = 0xFFFFFFFF.toInt()
            highlightPaint.alpha = (sin(bp * PI.toFloat()) * 115).toInt().coerceIn(0, 130)
            canvas.drawCircle(bx, by, br, highlightPaint)
        }
        highlightPaint.alpha = 255

        // Iconic upper-left large oval glossy glare + small sparkle dot (just like sprite sheet)
        highlightPaint.color = 0xF2FFFFFF.toInt()
        canvas.save()
        val gx = cx - baseW * 0.24f
        val gy = slimeTopY + baseH * 0.28f
        canvas.rotate(-28f, gx, gy)
        canvas.drawOval(
            RectF(gx - baseW * 0.068f, gy - baseH * 0.095f, gx + baseW * 0.068f, gy + baseH * 0.095f),
            highlightPaint,
        )
        canvas.restore()

        val dotX = cx - baseW * 0.34f
        val dotY = slimeTopY + baseH * 0.43f
        canvas.drawCircle(dotX, dotY, (min(baseW, baseH) * 0.042f).coerceAtLeast(2.2f), highlightPaint)

        // Subtle lower-left faint translucent gel bubble dot
        highlightPaint.alpha = 85
        canvas.drawCircle(
            cx + baseW * 0.24f,
            slimeBottomY - baseH * 0.22f,
            (min(baseW, baseH) * 0.055f).coerceAtLeast(2.5f),
            highlightPaint,
        )
        highlightPaint.alpha = 255

        canvas.restore() // end clip

        // 4. Crisp White Outer Rim Stroke (distinctive sticker-clean slime edge)
        rimStrokePaint.color = RIM_WHITE
        rimStrokePaint.alpha = 242
        rimStrokePaint.strokeWidth = (unit * 0.022f).coerceIn(2.0f, 5.2f)
        canvas.drawPath(slimePath, rimStrokePaint)

        // 5. Cheek Blush (shown during happy, shy, affectionate or music vibes)
        val wantsBlush = pose.showCheekBlush || face in listOf(
            FaceId.SMILE, FaceId.JOY, FaceId.BEAMING, FaceId.GIGGLE,
            FaceId.UWU, FaceId.KISS_SHY, FaceId.WINK_KISS, FaceId.DJ_VIBE, FaceId.ROCK_STAR, FaceId.SING_LA,
        )
        if (wantsBlush) {
            blushPaint.color = BLUSH_PINK
            blushPaint.alpha = 150
            val cheekY = slimeTopY + baseH * 0.56f
            val cheekDx = baseW * 0.27f
            val cheekRx = baseW * 0.075f
            val cheekRy = baseH * 0.058f
            canvas.drawOval(RectF(cx - cheekDx - cheekRx, cheekY - cheekRy, cx - cheekDx + cheekRx, cheekY + cheekRy), blushPaint)
            canvas.drawOval(RectF(cx + cheekDx - cheekRx, cheekY - cheekRy, cx + cheekDx + cheekRx, cheekY + cheekRy), blushPaint)
        }

        // 6. Expressive Glossy Slime Eyes & Mouth Reactions
        drawSlimeFace(
            canvas = canvas,
            cx = cx + gazeNormX * baseW * 0.095f,
            cy = slimeTopY + baseH * (if (isTallJump) 0.34f else 0.44f) + gazeNormY * baseH * 0.06f,
            w = baseW,
            h = baseH,
            face = face,
            hdEyesEnabled = hdEyesEnabled,
            hdStyle = hdStyle,
            blink = blink,
            isHighFloat = liftNorm > 0.24f,
            nowMs = nowMs,
        )

        // 7. Interactive Stage Props (Headphones, Mic, Guitar, or Held Coach Board) fitted seamlessly onto Slime
        if (pose.prop != EmoProp.NONE || !pose.boardTitle.isNullOrBlank()) {
            EmoPropRenderer.draw(
                canvas = canvas,
                cx = cx,
                cy = slimeCy,
                bodyW = baseW * 0.96f,
                bodyH = baseH * 1.02f,
                prop = pose.prop,
                accentColor = 0xFF36D1FF.toInt(),
                isLightVisor = false,
                isOldFace = false,
                nowMs = nowMs,
                anchor = PropAnchorSpec.SLIME,
                boardTitle = pose.boardTitle,
                boardAccentColor = pose.boardAccentHex.takeIf { it != 0 } ?: 0xFF36D1FF.toInt(),
            )
        }

        // 8. Mood Particles (hearts, music notes, zzz, sparkles, tears)
        EmoParticles.draw(
            canvas = canvas,
            cx = cx,
            cy = slimeTopY + baseH * 0.42f,
            plateW = baseW * 0.92f,
            plateH = baseH * 0.85f,
            eyeGap = baseW * 0.28f,
            isCrying = isCrying,
            mood = face,
            effect = effect,
            effectAgeMs = effectAgeMs,
            nowMs = nowMs,
        )

        // 9. Playful Jump / Hop Motion Lines
        if (pose.waveLinesAlpha > 0.08f) {
            motionPaint.color = 0xFFC8ECFF.toInt()
            motionPaint.alpha = (pose.waveLinesAlpha * 200f).toInt().coerceIn(18, 210)
            motionPaint.strokeWidth = (unit * 0.014f).coerceAtLeast(1.8f)
            val arcSpan = baseW * 0.62f
            val arcY = slimeTopY + baseH * 0.30f
            for (side in listOf(-1f, 1f)) {
                val ax = cx + side * arcSpan
                val r = baseW * 0.14f
                val startDeg = if (side < 0f) 142f else -38f
                canvas.drawArc(RectF(ax - r, arcY - r, ax + r, arcY + r), startDeg, 72f, false, motionPaint)
            }
            motionPaint.alpha = 255
        }

        canvas.restore()
        return RectF(cx - baseW * 0.55f, slimeTopY, cx + baseW * 0.55f, floorY + shRy)
    }

    private fun buildSlimeDomePath(
        cx: Float,
        topY: Float,
        bottomY: Float,
        w: Float,
        h: Float,
        isTallJump: Boolean,
    ): Path {
        val halfW = w * 0.5f
        val leftX = cx - halfW
        val rightX = cx + halfW
        val shoulderY = topY + h * (if (isTallJump) 0.48f else 0.56f)
        val cheekBulge = if (isTallJump) 0.94f else 1.03f
        val bottomFlatHalf = halfW * (if (isTallJump) 0.56f else 0.72f)

        return Path().apply {
            moveTo(cx, topY)
            // Right dome curve down to rounded right cheek
            cubicTo(
                cx + halfW * 0.56f, topY,
                cx + halfW * cheekBulge, topY + h * 0.24f,
                rightX, shoulderY,
            )
            // Right lower corner down to flat squishy base
            cubicTo(
                rightX + w * 0.02f, bottomY - h * 0.08f,
                cx + bottomFlatHalf + w * 0.08f, bottomY,
                cx + bottomFlatHalf * 0.48f, bottomY,
            )
            // Flat soft ground curve
            cubicTo(
                cx + bottomFlatHalf * 0.16f, bottomY + h * 0.025f,
                cx - bottomFlatHalf * 0.16f, bottomY + h * 0.025f,
                cx - bottomFlatHalf * 0.48f, bottomY,
            )
            // Left lower corner up to rounded left cheek
            cubicTo(
                cx - bottomFlatHalf - w * 0.08f, bottomY,
                leftX - w * 0.02f, bottomY - h * 0.08f,
                leftX, shoulderY,
            )
            // Left dome curve back to crown
            cubicTo(
                cx - halfW * cheekBulge, topY + h * 0.24f,
                cx - halfW * 0.56f, topY,
                cx, topY,
            )
            close()
        }
    }

    private fun drawSlimeFace(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        w: Float,
        h: Float,
        face: FaceId,
        hdEyesEnabled: Boolean,
        hdStyle: HdEyeStyle,
        blink: Float,
        isHighFloat: Boolean,
        nowMs: Long,
    ) {
        val eyeGap = w * 0.19f
        val eyeW = (w * 0.072f).coerceAtLeast(3.6f)
        val eyeH = (h * 0.165f).coerceAtLeast(5.8f)

        val forcedSquintFloat = isHighFloat && (face == FaceId.NORMAL || face == FaceId.SMILE || face == FaceId.JOY || face == FaceId.BEAMING)
        val isHappySquint = forcedSquintFloat || face in listOf(
            FaceId.SMILE, FaceId.JOY, FaceId.BEAMING, FaceId.GIGGLE, FaceId.UWU, FaceId.DJ_VIBE,
        )
        val isSleeping = face == FaceId.REST || face == FaceId.HALF_LID || blink >= 0.78f
        val isDizzy = face == FaceId.DIZZY || face == FaceId.SWIRL || (hdEyesEnabled && hdStyle == HdEyeStyle.GOOGLY)
        val isAngry = face == FaceId.ANGRY || face == FaceId.FURIOUS || face == FaceId.PIE_GLARE || (hdEyesEnabled && hdStyle == HdEyeStyle.FIERCE)
        val isWink = face == FaceId.WINK || face == FaceId.WINK_KISS || face == FaceId.PIE_WINK || (hdEyesEnabled && hdStyle == HdEyeStyle.TOON_PIE)
        val isCrying = face == FaceId.CRY_RIVER || face == FaceId.PLEAD || face == FaceId.SWEAT

        when {
            isSleeping -> {
                // Cozy closed horizontal/downward sleepy arches
                eyeStrokePaint.color = EYE_DARK
                eyeStrokePaint.strokeWidth = (eyeW * 0.56f).coerceAtLeast(2.2f)
                val sw = eyeW * 1.45f
                for (side in listOf(-1f, 1f)) {
                    val ex = cx + side * eyeGap
                    canvas.drawArc(
                        RectF(ex - sw, cy - eyeH * 0.15f, ex + sw, cy + eyeH * 0.65f),
                        15f, 150f, false, eyeStrokePaint,
                    )
                }
            }

            isHappySquint -> {
                // Iconic Sprite #5 happy ^ ^ upward squint arches!
                eyeStrokePaint.color = EYE_DARK
                eyeStrokePaint.strokeWidth = (eyeW * 0.62f).coerceAtLeast(2.4f)
                val sw = eyeW * 1.38f
                val sh = eyeH * 0.58f
                for (side in listOf(-1f, 1f)) {
                    val ex = cx + side * eyeGap
                    canvas.drawArc(
                        RectF(ex - sw, cy - sh * 0.4f, ex + sw, cy + sh * 1.2f),
                        200f, 140f, false, eyeStrokePaint,
                    )
                }
                if (face == FaceId.UWU) {
                    // Cute cat 'w' smile
                    val my = cy + eyeH * 0.92f
                    val mw = eyeW * 0.9f
                    eyeStrokePaint.strokeWidth = (eyeW * 0.40f).coerceAtLeast(1.8f)
                    canvas.drawArc(RectF(cx - mw, my - mw * 0.35f, cx, my + mw * 0.45f), 10f, 160f, false, eyeStrokePaint)
                    canvas.drawArc(RectF(cx, my - mw * 0.35f, cx + mw, my + mw * 0.45f), 10f, 160f, false, eyeStrokePaint)
                }
            }

            isDizzy -> {
                eyeStrokePaint.color = EYE_DARK
                eyeStrokePaint.strokeWidth = (eyeW * 0.42f).coerceAtLeast(1.8f)
                val spin = ((nowMs % 1400L) / 1400f) * 360f
                val r = eyeW * 1.3f
                for (side in listOf(-1f, 1f)) {
                    val ex = cx + side * eyeGap
                    canvas.save()
                    canvas.rotate(spin * side, ex, cy)
                    canvas.drawArc(RectF(ex - r, cy - r, ex + r, cy + r), 20f, 260f, false, eyeStrokePaint)
                    canvas.drawArc(RectF(ex - r * 0.48f, cy - r * 0.48f, ex + r * 0.48f, cy + r * 0.48f), 120f, 240f, false, eyeStrokePaint)
                    canvas.restore()
                }
            }

            isWink -> {
                // Left glossy oval eye + right happy wink arch
                drawGlossySlimeEye(canvas, cx - eyeGap, cy, eyeW, eyeH * (1f - blink * 0.72f))
                eyeStrokePaint.color = EYE_DARK
                eyeStrokePaint.strokeWidth = (eyeW * 0.60f).coerceAtLeast(2.2f)
                val rx = cx + eyeGap
                canvas.drawArc(
                    RectF(rx - eyeW * 1.3f, cy - eyeH * 0.25f, rx + eyeW * 1.3f, cy + eyeH * 0.7f),
                    200f, 140f, false, eyeStrokePaint,
                )
            }

            else -> {
                // Signature glossy dark oval eyes with crisp white catchlights
                val blinkScale = (1f - blink * 0.85f).coerceIn(0.14f, 1f)
                val sizeScale = when {
                    face == FaceId.SHOCKED || face == FaceId.SHOUT -> 1.18f
                    isCrying -> 1.14f
                    hdEyesEnabled && hdStyle == HdEyeStyle.PEEK -> 1.14f
                    hdEyesEnabled && hdStyle == HdEyeStyle.PINPOINT -> 0.72f
                    face == FaceId.CURIOUS -> 1.04f
                    else -> 1f
                }
                val leftScaleY = if (face == FaceId.CURIOUS || (hdEyesEnabled && hdStyle == HdEyeStyle.GLANCE)) 1.12f else 1f
                val rightScaleY = if (face == FaceId.CURIOUS) 0.90f else 1f

                drawGlossySlimeEye(canvas, cx - eyeGap, cy, eyeW * sizeScale, eyeH * sizeScale * blinkScale * leftScaleY)
                drawGlossySlimeEye(canvas, cx + eyeGap, cy, eyeW * sizeScale, eyeH * sizeScale * blinkScale * rightScaleY)

                if (isAngry) {
                    eyeStrokePaint.color = EYE_DARK
                    eyeStrokePaint.strokeWidth = (eyeW * 0.56f).coerceAtLeast(2.1f)
                    canvas.drawLine(cx - eyeGap - eyeW * 1.1f, cy - eyeH * 1.25f, cx - eyeGap + eyeW * 1.0f, cy - eyeH * 0.72f, eyeStrokePaint)
                    canvas.drawLine(cx + eyeGap + eyeW * 1.1f, cy - eyeH * 1.25f, cx + eyeGap - eyeW * 1.0f, cy - eyeH * 0.72f, eyeStrokePaint)
                }

                if (face == FaceId.SING_LA || face == FaceId.SHOUT || face == FaceId.ROCK_STAR || face == FaceId.KISS_SHY) {
                    eyePaint.color = EYE_DARK
                    val mw = eyeW * (if (face == FaceId.KISS_SHY) 0.55f else 0.92f)
                    val mh = eyeH * (if (face == FaceId.KISS_SHY) 0.42f else 0.58f)
                    canvas.drawOval(RectF(cx - mw, cy + eyeH * 0.78f, cx + mw, cy + eyeH * 0.78f + mh), eyePaint)
                } else if (face == FaceId.SMUG || face == FaceId.MISCHIEF || face == FaceId.HYPED) {
                    eyeStrokePaint.color = EYE_DARK
                    eyeStrokePaint.strokeWidth = (eyeW * 0.44f).coerceAtLeast(1.8f)
                    val mw = eyeW * 1.15f
                    canvas.drawArc(RectF(cx - mw, cy + eyeH * 0.52f, cx + mw, cy + eyeH * 1.15f), 20f, 140f, false, eyeStrokePaint)
                }
            }
        }
    }

    private fun drawGlossySlimeEye(
        canvas: Canvas,
        ex: Float,
        ey: Float,
        rx: Float,
        ry: Float,
    ) {
        val safeRx = rx.coerceAtLeast(2.2f)
        val safeRy = ry.coerceAtLeast(2.0f)
        eyePaint.color = EYE_DARK
        canvas.drawOval(RectF(ex - safeRx, ey - safeRy, ex + safeRx, ey + safeRy), eyePaint)

        // Bright crisp white upper-left catchlight dot matching the reference Slime eyes
        if (safeRy >= 3.2f) {
            eyePaint.color = RIM_WHITE
            val dotR = (min(safeRx, safeRy) * 0.38f).coerceAtLeast(1.3f)
            canvas.drawCircle(ex - safeRx * 0.24f, ey - safeRy * 0.28f, dotR, eyePaint)
        }
    }
}
