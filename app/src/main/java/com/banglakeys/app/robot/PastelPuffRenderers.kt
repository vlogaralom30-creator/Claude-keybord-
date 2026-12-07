package com.banglakeys.app.robot

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * 4. Ghostie Puff Renderer:
 * Matte soft pastel lavender floating ghost with 3-lobe scalloped wavy skirt,
 * oversized dark espresso glossy eyes with twin white catchlights, small chubby arms,
 * cozy sleeping curved eyes, and pastel mist aura.
 */
object GhostiePuffRenderer {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val rect = RectF()

    fun draw(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        maxW: Float,
        maxH: Float,
        pose: RobotBodyPose,
        hdEyesEnabled: Boolean = true,
        hdStyle: HdEyeStyle = HdEyeStyle.SPARKLE,
        face: FaceId,
        blink: Float = 0f,
        gazeNormX: Float = 0f,
        gazeNormY: Float = 0f,
        isCrying: Boolean = false,
        effect: BodyEffect = BodyEffect.MIST_HEARTS,
        effectAgeMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
        visorBounceX: Float = 1f,
        visorBounceY: Float = 1f,
    ): RectF {
        if (maxW <= 0f || maxH <= 0f) return RectF()
        val unit = min(maxW * 0.88f, maxH * 0.88f).coerceAtLeast(54f)
        val t = (nowMs % 60_000L) / 1000f
        val floatBob = sin(t * 2.2f + pose.secondaryMotionPhase * 0.35f) * unit * 0.032f
        val lift = pose.jumpLiftNorm * unit * 0.50f + floatBob
        val floorY = cy + maxH * 0.41f

        // Soft lavender ground hover shadow
        val shRx = unit * 0.30f * pose.shadowScaleX
        val shRy = (unit * 0.055f).coerceAtLeast(4f)
        fill.color = 0x503A7A or (((85 * pose.shadowAlpha * pose.phaseAlpha).toInt().coerceIn(20, 120)) shl 24)
        rect.set(cx - shRx, floorY - shRy, cx + shRx, floorY + shRy)
        canvas.drawOval(rect, fill)

        val sx = pose.squashX * visorBounceX
        val sy = pose.squashY * visorBounceY
        val gw = unit * 0.64f * sx
        val gh = unit * 0.62f * sy
        val bottomY = floorY - unit * 0.09f - lift
        val topY = bottomY - gh
        val bodyCy = (topY + bottomY) * 0.5f

        canvas.save()
        canvas.rotate(pose.bodyTiltDeg * 0.8f, cx, bottomY)

        if (pose.abilityGlow > 0.05f) {
            fill.shader = RadialGradient(
                cx, bodyCy, maxOf(gw, gh) * 0.92f,
                intArrayOf((0x66D1B8FF and 0x00FFFFFF) or (((pose.abilityGlow * 125).toInt().coerceIn(0, 140)) shl 24), 0x00D1B8FF),
                floatArrayOf(0.4f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, bodyCy, maxOf(gw, gh) * 0.90f, fill)
            fill.shader = null
        }

        val phaseAlphaInt = (pose.phaseAlpha.coerceIn(0.62f, 1f) * 255f).toInt()
        val hasLayer = phaseAlphaInt < 252
        val layerSave = if (hasLayer) {
            canvas.saveLayerAlpha(cx - gw * 0.95f, topY - gh * 0.25f, cx + gw * 0.95f, bottomY + gh * 0.25f, phaseAlphaInt)
        } else -1

        // Back hugging/waving chubby pastel arm (left side behind/side)
        val armR = unit * 0.095f
        val leftRaise = pose.leftArmRaise
        val lax = cx - gw * 0.45f
        val lay = bodyCy + gh * 0.08f - leftRaise * gh * 0.22f
        canvas.save()
        canvas.rotate(leftRaise * 115f, lax, lay)
        fill.shader = RadialGradient(lax, lay, armR * 1.4f, intArrayOf(0xFFE7DAFF.toInt(), 0xFFB899FF.toInt()), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        rect.set(lax - armR, lay - armR * 0.72f, lax + armR, lay + armR * 0.72f)
        canvas.drawOval(rect, fill)
        fill.shader = null
        canvas.restore()

        // Scalloped 3-lobe Ghost Silhouette with subsurface 3D radial shading & rim highlight
        buildGhostPath(path, cx, topY, bottomY, gw, gh, t)
        fill.shader = RadialGradient(
            cx - gw * 0.18f, topY + gh * 0.24f, maxOf(gw, gh) * 0.98f,
            intArrayOf(0xFFF6EFFF.toInt(), 0xFFD5BEFF.toInt(), 0xFFA27DF6.toInt(), 0xFF7E58D6.toInt()),
            floatArrayOf(0f, 0.42f, 0.80f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(path, fill)
        fill.shader = null

        stroke.color = if (pose.abilityGlow > 0.1f) 0xCCFFFFFF.toInt() else 0x88F5EEFF.toInt()
        stroke.strokeWidth = (unit * 0.015f).coerceAtLeast(1.5f)
        canvas.drawPath(path, stroke)

        // Soft glossy forehead puff sheen
        fill.color = 0x4CFFFFFF
        rect.set(cx - gw * 0.27f, topY + gh * 0.07f, cx + gw * 0.11f, topY + gh * 0.28f)
        canvas.drawOval(rect, fill)

        // Right waving chubby puff arm
        val rightRaise = pose.rightArmRaise
        val rax = cx + gw * 0.44f
        val ray = bodyCy + gh * 0.08f - rightRaise * gh * 0.24f
        canvas.save()
        canvas.rotate(-rightRaise * 115f, rax, ray)
        fill.shader = RadialGradient(rax - armR * 0.2f, ray - armR * 0.2f, armR * 1.4f, intArrayOf(0xFFF2E8FF.toInt(), 0xFFAE8AFF.toInt()), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        rect.set(rax - armR, ray - armR * 0.72f, rax + armR, ray + armR * 0.72f)
        canvas.drawOval(rect, fill)
        fill.shader = null
        canvas.restore()

        // Expressive Oversized Glossy HD Espresso/Violet Eyes + Smile
        val fcx = cx + gazeNormX * gw * 0.08f
        val fcy = topY + gh * 0.45f + gazeNormY * gh * 0.06f
        val eyeGap = gw * 0.20f
        val ew = (gw * 0.108f).coerceAtLeast(4.5f)
        val eh = (gh * 0.128f).coerceAtLeast(5.5f)

        val isSleep = face == FaceId.REST || face == FaceId.HALF_LID || blink >= 0.78f || (hdEyesEnabled && hdStyle == HdEyeStyle.CHILL && blink > 0.45f)
        val isWink = face == FaceId.WINK || face == FaceId.WINK_KISS || face == FaceId.PIE_WINK || (hdEyesEnabled && hdStyle == HdEyeStyle.TOON_PIE)
        val isFierce = face in listOf(FaceId.ANGRY, FaceId.FURIOUS) || (hdEyesEnabled && hdStyle == HdEyeStyle.FIERCE)
        val isGoogly = hdEyesEnabled && hdStyle == HdEyeStyle.GOOGLY
        val isStarPop = hdEyesEnabled && (hdStyle == HdEyeStyle.STAR_POP || hdStyle == HdEyeStyle.SPARKLE || pose.abilityGlow > 0.2f)
        val isPeekWide = hdEyesEnabled && hdStyle == HdEyeStyle.PEEK

        // Soft rosy cheek blush
        fill.color = 0x70FF92BA
        for (s in listOf(-1f, 1f)) {
            rect.set(fcx + s * eyeGap * 1.42f - ew * 0.72f, fcy + eh * 0.9f, fcx + s * eyeGap * 1.42f + ew * 0.72f, fcy + eh * 1.45f)
            canvas.drawOval(rect, fill)
        }

        if (isSleep) {
            stroke.color = 0xFF281B33.toInt()
            stroke.strokeWidth = (ew * 0.36f).coerceAtLeast(2.0f)
            for (s in listOf(-1f, 1f)) {
                val ex = fcx + s * eyeGap
                rect.set(ex - ew * 0.95f, fcy - eh * 0.2f, ex + ew * 0.95f, fcy + eh * 0.65f)
                canvas.drawArc(rect, 15f, 150f, false, stroke)
            }
        } else {
            val blinkScale = (1f - blink * 0.85f).coerceIn(0.16f, 1f) * (if (isPeekWide) 1.12f else 1f)
            for (isRight in listOf(false, true)) {
                val s = if (isRight) 1f else -1f
                val ex = fcx + s * eyeGap
                if (isRight && isWink) {
                    stroke.color = 0xFF281B33.toInt()
                    stroke.strokeWidth = (ew * 0.38f).coerceAtLeast(2.0f)
                    rect.set(ex - ew * 0.9f, fcy - eh * 0.3f, ex + ew * 0.9f, fcy + eh * 0.75f)
                    canvas.drawArc(rect, 200f, 140f, false, stroke)
                } else {
                    val curEw = ew * if (isGoogly && isRight) 1.16f else if (isGoogly) 0.88f else 1f
                    val curEh = eh * blinkScale * if (isGoogly && isRight) 1.16f else if (isGoogly) 0.90f else 1f
                    fill.shader = RadialGradient(
                        ex - curEw * 0.2f, fcy - curEh * 0.2f, maxOf(curEw, curEh) * 1.3f,
                        intArrayOf(0xFF432A5C.toInt(), 0xFF221430.toInt(), 0xFF140C1D.toInt()),
                        floatArrayOf(0f, 0.65f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    rect.set(ex - curEw, fcy - curEh, ex + curEw, fcy + curEh)
                    canvas.drawOval(rect, fill)
                    fill.shader = null
                    if (curEh >= 4f) {
                        val lookDx = if (isGoogly) sin(t * 9f + s) * curEw * 0.22f else gazeNormX * curEw * 0.14f
                        val lookDy = if (isGoogly) cos(t * 7f) * curEh * 0.18f else gazeNormY * curEh * 0.12f
                        fill.color = 0x55B98EFF
                        canvas.drawCircle(ex + lookDx, fcy + curEh * 0.32f + lookDy, (curEw * 0.44f).coerceAtLeast(1.5f), fill)
                        fill.color = if (isStarPop) 0xFFFFF4C4.toInt() else 0xFFFFFFFF.toInt()
                        canvas.drawCircle(ex - curEw * 0.28f + lookDx * 0.4f, fcy - curEh * 0.30f + lookDy * 0.4f, (curEw * 0.35f).coerceAtLeast(1.4f), fill)
                        fill.color = 0xFFFFFFFF.toInt()
                        canvas.drawCircle(ex + curEw * 0.30f, fcy + curEh * 0.28f, (curEw * 0.17f).coerceAtLeast(0.8f), fill)
                    }
                    if (isFierce) {
                        stroke.color = 0xFF281B33.toInt()
                        stroke.strokeWidth = (ew * 0.34f).coerceAtLeast(1.8f)
                        canvas.drawLine(ex - s * ew * 0.8f, fcy - eh * 0.9f, ex + s * ew * 0.8f, fcy - eh * 1.25f, stroke)
                    }
                }
            }
        }

        // Cute tiny smile / open singing mouth
        val my = fcy + eh * 0.78f
        if (face in listOf(FaceId.BEAMING, FaceId.GIGGLE, FaceId.SING_LA, FaceId.HYPED)) {
            fill.color = 0xFF281B33.toInt()
            rect.set(fcx - ew * 0.68f, my - eh * 0.18f, fcx + ew * 0.68f, my + eh * 0.75f)
            canvas.drawArc(rect, 0f, 180f, true, fill)
            fill.color = 0xFFFF86A6.toInt()
            rect.set(fcx - ew * 0.38f, my + eh * 0.24f, fcx + ew * 0.38f, my + eh * 0.68f)
            canvas.drawOval(rect, fill)
        } else {
            stroke.color = 0xFF281B33.toInt()
            stroke.strokeWidth = (ew * 0.32f).coerceAtLeast(1.8f)
            rect.set(fcx - ew * 0.68f, my - eh * 0.2f, fcx + ew * 0.68f, my + eh * 0.55f)
            val sweep = if (face in listOf(FaceId.ANGRY, FaceId.FURIOUS, FaceId.CRY_RIVER)) -125f else 145f
            val start = if (sweep < 0f) 28f else 18f
            canvas.drawArc(rect, start, sweep, false, stroke)
        }

        if (hasLayer && layerSave >= 0) {
            canvas.restoreToCount(layerSave)
        }

        if (pose.prop != EmoProp.NONE || !pose.boardTitle.isNullOrBlank()) {
            EmoPropRenderer.draw(
                canvas = canvas,
                cx = cx,
                cy = bodyCy - gh * 0.04f,
                bodyW = gw * 0.96f,
                bodyH = gh * 0.96f,
                prop = pose.prop,
                accentColor = 0xFF7C4DFF.toInt(),
                isLightVisor = true,
                isOldFace = false,
                nowMs = nowMs,
                anchor = PropAnchorSpec.GHOSTIE,
                boardTitle = pose.boardTitle,
                boardAccentColor = pose.boardAccentHex.takeIf { it != 0 } ?: 0xFF7C4DFF.toInt(),
            )
        }
        EmoParticles.draw(
            canvas = canvas,
            cx = fcx,
            cy = fcy,
            plateW = gw * 1.1f,
            plateH = gh * 1.15f,
            eyeGap = eyeGap * 2f,
            isCrying = isCrying,
            mood = face,
            effect = if (effect == BodyEffect.NONE) BodyEffect.MIST_HEARTS else effect,
            effectAgeMs = effectAgeMs,
            nowMs = nowMs,
        )

        canvas.restore()
        return RectF(cx - gw * 0.58f, topY, cx + gw * 0.58f, floorY + shRy)
    }

    private fun buildGhostPath(out: Path, cx: Float, topY: Float, bottomY: Float, w: Float, h: Float, t: Float) {
        val hw = w * 0.5f
        val wave = sin(t * 3.4f) * h * 0.025f
        out.rewind()
        out.moveTo(cx, topY)
        out.cubicTo(cx + hw * 0.68f, topY, cx + hw * 0.96f, topY + h * 0.34f, cx + hw, bottomY - h * 0.14f)
        // 3 scalloped floating lobes across the skirt hem
        out.quadTo(cx + hw * 0.72f, bottomY + h * 0.08f + wave, cx + hw * 0.34f, bottomY - h * 0.08f)
        out.quadTo(cx, bottomY + h * 0.12f - wave, cx - hw * 0.34f, bottomY - h * 0.08f)
        out.quadTo(cx - hw * 0.72f, bottomY + h * 0.08f + wave, cx - hw, bottomY - h * 0.14f)
        out.cubicTo(cx - hw * 0.96f, topY + h * 0.34f, cx - hw * 0.68f, topY, cx, topY)
        out.close()
    }
}

/**
 * 5. Cloudie Sky Renderer:
 * Plump fluffy pastel sky-blue cloud buddy with big expressive cream-white sclera cartoon eyes,
 * arched eyebrows, pudgy cloud arms, tiny blue feet, and sunny bubbly energy.
 */
object CloudieSkyRenderer {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val rect = RectF()
    private val path = Path()

    fun draw(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        maxW: Float,
        maxH: Float,
        pose: RobotBodyPose,
        hdEyesEnabled: Boolean = true,
        hdStyle: HdEyeStyle = HdEyeStyle.SPARKLE,
        face: FaceId,
        blink: Float = 0f,
        gazeNormX: Float = 0f,
        gazeNormY: Float = 0f,
        isCrying: Boolean = false,
        effect: BodyEffect = BodyEffect.CLOUD_PUFFS,
        effectAgeMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
        visorBounceX: Float = 1f,
        visorBounceY: Float = 1f,
    ): RectF {
        if (maxW <= 0f || maxH <= 0f) return RectF()
        val unit = min(maxW * 0.88f, maxH * 0.86f).coerceAtLeast(56f)
        val t = (nowMs % 60_000L) / 1000f
        val lift = pose.jumpLiftNorm * unit * 0.54f
        val floorY = cy + maxH * 0.41f

        // Soft cloud ground shadow
        val shRx = unit * 0.36f * pose.shadowScaleX
        val shRy = (unit * 0.06f).coerceAtLeast(4f)
        fill.color = 0x1B548C or (((75 * pose.shadowAlpha).toInt().coerceIn(20, 110)) shl 24)
        rect.set(cx - shRx, floorY - shRy, cx + shRx, floorY + shRy)
        canvas.drawOval(rect, fill)

        val sx = pose.squashX * visorBounceX
        val sy = pose.squashY * visorBounceY
        val cw = unit * 0.74f * sx
        val ch = unit * 0.56f * sy
        val footH = unit * 0.085f * (1f - pose.legsTuckedNorm * 0.85f)
        val bodyBottomY = floorY - footH * 0.45f - lift
        val cloudCy = bodyBottomY - ch * 0.48f

        canvas.save()
        canvas.rotate(pose.bodyTiltDeg * 0.85f, cx, bodyBottomY)

        if (pose.abilityGlow > 0.05f) {
            fill.shader = RadialGradient(
                cx, cloudCy, cw * 0.90f,
                intArrayOf((0x66FFE28A and 0x00FFFFFF) or (((pose.abilityGlow * 120).toInt().coerceIn(0, 130)) shl 24), 0x00FFE28A),
                floatArrayOf(0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, cloudCy, cw * 0.88f, fill)
            fill.shader = null
        }

        // Tiny Sky-Blue Rounded Feet
        if (pose.legsTuckedNorm < 0.88f) {
            val fw = unit * 0.145f
            val fh = unit * 0.075f
            for (isRight in listOf(false, true)) {
                val side = if (isRight) 1f else -1f
                val step = (if (isRight) pose.rightLegStep else pose.leftLegStep) * unit * 0.07f
                val fx = cx + side * cw * 0.22f
                val fy = bodyBottomY + fh * 0.1f - step
                fill.shader = LinearGradient(fx, fy - fh, fx, fy + fh, 0xFF83CAFF.toInt(), 0xFF4794E0.toInt(), Shader.TileMode.CLAMP)
                rect.set(fx - fw * 0.5f, fy - fh * 0.5f, fx + fw * 0.5f, fy + fh * 0.5f)
                canvas.drawOval(rect, fill)
                fill.shader = null
            }
        }

        // Fluffy Scalloped Cloud Lobes with 3D sunlit rim lighting
        path.rewind()
        path.addOval(RectF(cx - cw * 0.30f, cloudCy - ch * 0.54f, cx + cw * 0.24f, cloudCy + ch * 0.22f), Path.Direction.CW) // top puff
        path.addOval(RectF(cx - cw * 0.52f, cloudCy - ch * 0.20f, cx - cw * 0.06f, cloudCy + ch * 0.36f), Path.Direction.CW) // left puff
        path.addOval(RectF(cx + cw * 0.02f, cloudCy - ch * 0.24f, cx + cw * 0.52f, cloudCy + ch * 0.34f), Path.Direction.CW) // right puff
        path.addRoundRect(RectF(cx - cw * 0.38f, cloudCy - ch * 0.18f, cx + cw * 0.38f, bodyBottomY), ch * 0.38f, ch * 0.38f, Path.Direction.CW)

        fill.shader = RadialGradient(
            cx - cw * 0.14f, cloudCy - ch * 0.28f, cw * 0.88f,
            intArrayOf(0xFFE0F4FF.toInt(), 0xFF9AD6FF.toInt(), 0xFF5CAEF2.toInt(), 0xFF3E89D4.toInt()),
            floatArrayOf(0f, 0.42f, 0.78f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(path, fill)
        fill.shader = null

        // Sunlit warm-white rim stroke along top cumulus curve
        stroke.color = if (pose.abilityGlow > 0.1f) 0xCCFFF2B2.toInt() else 0x88FFFFFF.toInt()
        stroke.strokeWidth = (unit * 0.014f).coerceAtLeast(1.4f)
        canvas.drawArc(
            RectF(cx - cw * 0.29f, cloudCy - ch * 0.53f, cx + cw * 0.23f, cloudCy + ch * 0.16f),
            195f, 130f, false, stroke,
        )

        // Soft cotton highlight
        fill.color = 0x52FFFFFF
        rect.set(cx - cw * 0.22f, cloudCy - ch * 0.46f, cx + cw * 0.10f, cloudCy - ch * 0.20f)
        canvas.drawOval(rect, fill)

        // Pudgy Cloud Arms
        val armW = unit * 0.145f
        val armH = unit * 0.115f
        for (isRight in listOf(false, true)) {
            val side = if (isRight) 1f else -1f
            val raise = if (isRight) pose.rightArmRaise else pose.leftArmRaise
            val ax = cx + side * cw * 0.31f
            val ay = cloudCy + ch * 0.14f - raise * ch * 0.26f
            canvas.save()
            canvas.rotate(side * (-raise * 95f), ax, ay)
            fill.shader = RadialGradient(ax, ay, armW, intArrayOf(0xFFC2EAFF.toInt(), 0xFF5FAEF0.toInt()), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            rect.set(ax - armW * 0.5f, ay - armH * 0.5f, ax + armW * 0.5f, ay + armH * 0.5f)
            canvas.drawOval(rect, fill)
            fill.shader = null
            canvas.restore()
        }

        // Big Expressive Cream-White Sclera HD Cartoon Eyes + Floating Eyebrows
        val fcx = cx + gazeNormX * cw * 0.08f
        val fcy = cloudCy - ch * 0.02f + gazeNormY * ch * 0.06f
        val eyeGap = cw * 0.165f
        val eyeRx = (cw * 0.115f).coerceAtLeast(5.5f)
        val eyeRy = (ch * 0.185f).coerceAtLeast(6.5f)

        val isSleep = face == FaceId.REST || face == FaceId.HALF_LID || blink >= 0.78f || (hdEyesEnabled && hdStyle == HdEyeStyle.CHILL && blink > 0.45f)
        val isAngry = face == FaceId.ANGRY || face == FaceId.FURIOUS || (hdEyesEnabled && hdStyle == HdEyeStyle.FIERCE)
        val isWink = face == FaceId.WINK || face == FaceId.WINK_KISS || face == FaceId.PIE_WINK || (hdEyesEnabled && hdStyle == HdEyeStyle.TOON_PIE)
        val isGoogly = hdEyesEnabled && hdStyle == HdEyeStyle.GOOGLY
        val isStarPop = hdEyesEnabled && (hdStyle == HdEyeStyle.STAR_POP || hdStyle == HdEyeStyle.SPARKLE || pose.abilityGlow > 0.2f)

        // Tiny arched brows
        stroke.color = 0xFF1A2536.toInt()
        stroke.strokeWidth = (eyeRx * 0.24f).coerceAtLeast(1.6f)
        for (s in listOf(-1f, 1f)) {
            val bx = fcx + s * eyeGap
            val by = fcy - eyeRy * 1.25f
            if (isAngry) {
                canvas.drawLine(bx - eyeRx * 0.5f, by - s * eyeRy * 0.22f, bx + eyeRx * 0.5f, by + s * eyeRy * 0.22f, stroke)
            } else {
                rect.set(bx - eyeRx * 0.55f, by - eyeRy * 0.25f, bx + eyeRx * 0.55f, by + eyeRy * 0.25f)
                canvas.drawArc(rect, 200f, 140f, false, stroke)
            }
        }

        if (isSleep) {
            stroke.color = 0xFF1A2536.toInt()
            stroke.strokeWidth = (eyeRx * 0.30f).coerceAtLeast(2.0f)
            for (s in listOf(-1f, 1f)) {
                val ex = fcx + s * eyeGap
                rect.set(ex - eyeRx * 0.85f, fcy - eyeRy * 0.2f, ex + eyeRx * 0.85f, fcy + eyeRy * 0.55f)
                canvas.drawArc(rect, 15f, 150f, false, stroke)
            }
        } else {
            val blinkScale = (1f - blink * 0.85f).coerceIn(0.15f, 1f) * (if (hdEyesEnabled && hdStyle == HdEyeStyle.PEEK) 1.1f else 1f)
            for (isRight in listOf(false, true)) {
                val s = if (isRight) 1f else -1f
                val ex = fcx + s * eyeGap
                if (isRight && isWink) {
                    stroke.color = 0xFF1A2536.toInt()
                    stroke.strokeWidth = (eyeRx * 0.30f).coerceAtLeast(2.0f)
                    rect.set(ex - eyeRx * 0.8f, fcy - eyeRy * 0.25f, ex + eyeRx * 0.8f, fcy + eyeRy * 0.65f)
                    canvas.drawArc(rect, 200f, 140f, false, stroke)
                } else {
                    val ry = eyeRy * blinkScale
                    // Warm cream white sclera
                    fill.color = 0xFFFFFBF4.toInt()
                    rect.set(ex - eyeRx, fcy - ry, ex + eyeRx, fcy + ry)
                    canvas.drawOval(rect, fill)
                    // Sapphire-to-espresso iris & pupil tracking gaze
                    if (ry >= 4f) {
                        val lookDx = if (isGoogly) sin(t * 8.5f + s) * eyeRx * 0.28f else gazeNormX * eyeRx * 0.28f
                        val lookDy = if (isGoogly) cos(t * 7.0f) * ry * 0.22f else gazeNormY * ry * 0.24f
                        val px = ex + lookDx
                        val py = fcy + lookDy
                        val pRx = eyeRx * 0.60f
                        val pRy = ry * 0.64f
                        fill.shader = RadialGradient(
                            px, py, maxOf(pRx, pRy),
                            intArrayOf(0xFF1A1419.toInt(), 0xFF2874C8.toInt()),
                            floatArrayOf(0.55f, 1f),
                            Shader.TileMode.CLAMP,
                        )
                        rect.set(px - pRx, py - pRy, px + pRx, py + pRy)
                        canvas.drawOval(rect, fill)
                        fill.shader = null
                        fill.color = if (isStarPop) 0xFFFFF4BD.toInt() else 0xFFFFFFFF.toInt()
                        canvas.drawCircle(px - pRx * 0.30f, py - pRy * 0.30f, (pRx * 0.34f).coerceAtLeast(1.2f), fill)
                        fill.color = 0xFFFFFFFF.toInt()
                        canvas.drawCircle(px + pRx * 0.28f, py + pRy * 0.28f, (pRx * 0.16f).coerceAtLeast(0.8f), fill)
                    }
                }
            }
        }

        // Cute mouth
        val my = fcy + eyeRy * 0.88f
        if (face in listOf(FaceId.BEAMING, FaceId.GIGGLE, FaceId.SING_LA, FaceId.JOY, FaceId.HYPED)) {
            fill.color = 0xFF1A2536.toInt()
            rect.set(fcx - eyeRx * 0.58f, my - eyeRy * 0.14f, fcx + eyeRx * 0.58f, my + eyeRy * 0.58f)
            canvas.drawArc(rect, 0f, 180f, true, fill)
            fill.color = 0xFFFF86A6.toInt()
            rect.set(fcx - eyeRx * 0.34f, my + eyeRy * 0.16f, fcx + eyeRx * 0.34f, my + eyeRy * 0.52f)
            canvas.drawOval(rect, fill)
        } else {
            stroke.color = 0xFF1A2536.toInt()
            stroke.strokeWidth = (eyeRx * 0.24f).coerceAtLeast(1.8f)
            rect.set(fcx - eyeRx * 0.55f, my - eyeRy * 0.15f, fcx + eyeRx * 0.55f, my + eyeRy * 0.42f)
            val sweep = if (face in listOf(FaceId.ANGRY, FaceId.FURIOUS, FaceId.CRY_RIVER)) -125f else 145f
            val start = if (sweep < 0f) 28f else 18f
            canvas.drawArc(rect, start, sweep, false, stroke)
        }

        if (pose.prop != EmoProp.NONE || !pose.boardTitle.isNullOrBlank()) {
            EmoPropRenderer.draw(
                canvas = canvas,
                cx = cx,
                cy = cloudCy,
                bodyW = cw * 0.94f,
                bodyH = ch * 1.04f,
                prop = pose.prop,
                accentColor = 0xFF1E88E5.toInt(),
                isLightVisor = true,
                isOldFace = false,
                nowMs = nowMs,
                anchor = PropAnchorSpec.CLOUDIE,
                boardTitle = pose.boardTitle,
                boardAccentColor = pose.boardAccentHex.takeIf { it != 0 } ?: 0xFF1E88E5.toInt(),
            )
        }
        EmoParticles.draw(
            canvas = canvas,
            cx = fcx,
            cy = fcy,
            plateW = cw,
            plateH = ch * 1.1f,
            eyeGap = eyeGap * 2f,
            isCrying = isCrying,
            mood = face,
            effect = if (effect == BodyEffect.NONE) BodyEffect.CLOUD_PUFFS else effect,
            effectAgeMs = effectAgeMs,
            nowMs = nowMs,
        )

        canvas.restore()
        return RectF(cx - cw * 0.55f, cloudCy - ch * 0.6f, cx + cw * 0.55f, floorY + shRy)
    }
}

/**
 * Unified 9-companion dispatcher used by Keyboard, Full-Screen Overlay, Body Mode, and Open Screen.
 */
object EmoCompanionRenderer {

    fun draw(
        form: EmoForm,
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
        accentColor: Int = form.accentHex,
    ): RectF = when (form) {
        EmoForm.PURPLE_BODY, EmoForm.BLUE_BODY -> RobotBodyRenderer.draw(
            canvas = canvas,
            cx = cx,
            cy = cy,
            maxW = maxW,
            maxH = maxH,
            skin = form.bodySkin,
            pose = pose,
            hdEyesEnabled = hdEyesEnabled,
            hdStyle = hdStyle,
            face = face,
            blink = blink,
            gazeNormX = gazeNormX,
            gazeNormY = gazeNormY,
            isCrying = isCrying,
            effect = effect,
            effectAgeMs = effectAgeMs,
            nowMs = nowMs,
            visorBounceX = visorBounceX,
            visorBounceY = visorBounceY,
        )
        EmoForm.OLD_FACE -> OldFaceRenderer.draw(
            canvas = canvas,
            cx = cx,
            cy = cy,
            maxW = maxW,
            maxH = maxH,
            pose = pose,
            hdEyesEnabled = hdEyesEnabled,
            hdStyle = hdStyle,
            face = face,
            blink = blink,
            gazeNormX = gazeNormX,
            gazeNormY = gazeNormY,
            isCrying = isCrying,
            effect = effect,
            effectAgeMs = effectAgeMs,
            nowMs = nowMs,
            visorBounceX = visorBounceX,
            visorBounceY = visorBounceY,
            accentColor = accentColor,
        )
        EmoForm.SLIME_V4 -> SlimeRenderer.draw(
            canvas = canvas,
            cx = cx,
            cy = cy,
            maxW = maxW,
            maxH = maxH,
            pose = pose,
            hdEyesEnabled = hdEyesEnabled,
            hdStyle = hdStyle,
            face = face,
            blink = blink,
            gazeNormX = gazeNormX,
            gazeNormY = gazeNormY,
            isCrying = isCrying,
            effect = effect,
            effectAgeMs = effectAgeMs,
            nowMs = nowMs,
            visorBounceX = visorBounceX,
            visorBounceY = visorBounceY,
        )
        EmoForm.NUMI_ORB -> NumiOrbRenderer.draw(
            canvas = canvas,
            cx = cx,
            cy = cy,
            maxW = maxW,
            maxH = maxH,
            pose = pose,
            hdEyesEnabled = hdEyesEnabled,
            hdStyle = hdStyle,
            face = face,
            blink = blink,
            gazeNormX = gazeNormX,
            gazeNormY = gazeNormY,
            isCrying = isCrying,
            effect = effect,
            effectAgeMs = effectAgeMs,
            nowMs = nowMs,
            visorBounceX = visorBounceX,
            visorBounceY = visorBounceY,
        )
        EmoForm.EVE_PEARL -> EvePearlRenderer.draw(
            canvas = canvas,
            cx = cx,
            cy = cy,
            maxW = maxW,
            maxH = maxH,
            pose = pose,
            hdEyesEnabled = hdEyesEnabled,
            hdStyle = hdStyle,
            face = face,
            blink = blink,
            gazeNormX = gazeNormX,
            gazeNormY = gazeNormY,
            isCrying = isCrying,
            effect = effect,
            effectAgeMs = effectAgeMs,
            nowMs = nowMs,
            visorBounceX = visorBounceX,
            visorBounceY = visorBounceY,
        )
        EmoForm.ZUKI_FOX -> ZukiFoxRenderer.draw(
            canvas = canvas,
            cx = cx,
            cy = cy,
            maxW = maxW,
            maxH = maxH,
            pose = pose,
            hdEyesEnabled = hdEyesEnabled,
            hdStyle = hdStyle,
            face = face,
            blink = blink,
            gazeNormX = gazeNormX,
            gazeNormY = gazeNormY,
            isCrying = isCrying,
            effect = effect,
            effectAgeMs = effectAgeMs,
            nowMs = nowMs,
            visorBounceX = visorBounceX,
            visorBounceY = visorBounceY,
        )
        EmoForm.GHOSTIE_PUFF -> GhostiePuffRenderer.draw(
            canvas = canvas,
            cx = cx,
            cy = cy,
            maxW = maxW,
            maxH = maxH,
            pose = pose,
            hdEyesEnabled = hdEyesEnabled,
            hdStyle = hdStyle,
            face = face,
            blink = blink,
            gazeNormX = gazeNormX,
            gazeNormY = gazeNormY,
            isCrying = isCrying,
            effect = effect,
            effectAgeMs = effectAgeMs,
            nowMs = nowMs,
            visorBounceX = visorBounceX,
            visorBounceY = visorBounceY,
        )
        EmoForm.CLOUDIE_SKY -> CloudieSkyRenderer.draw(
            canvas = canvas,
            cx = cx,
            cy = cy,
            maxW = maxW,
            maxH = maxH,
            pose = pose,
            hdEyesEnabled = hdEyesEnabled,
            hdStyle = hdStyle,
            face = face,
            blink = blink,
            gazeNormX = gazeNormX,
            gazeNormY = gazeNormY,
            isCrying = isCrying,
            effect = effect,
            effectAgeMs = effectAgeMs,
            nowMs = nowMs,
            visorBounceX = visorBounceX,
            visorBounceY = visorBounceY,
        )
    }
}
