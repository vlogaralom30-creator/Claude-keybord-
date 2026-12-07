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
 * 1. Numi Star Renderer:
 * Matte-3D violet spherical buddy, floating orbiting 3D star above-right,
 * tall pill glossy black eyes with white lower pill shine, cute curved smile,
 * stubby violet arms, and tiny dark oval feet.
 */
object NumiOrbRenderer {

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
        effect: BodyEffect = BodyEffect.STAR_BURST,
        effectAgeMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
        visorBounceX: Float = 1f,
        visorBounceY: Float = 1f,
    ): RectF {
        if (maxW <= 0f || maxH <= 0f) return RectF()
        val unit = min(maxW * 0.88f, maxH * 0.88f).coerceAtLeast(54f)
        val t = (nowMs % 60_000L) / 1000f
        val lift = pose.jumpLiftNorm * unit * 0.56f
        val floorY = cy + maxH * 0.40f

        // Ground shadow
        val shRx = unit * 0.30f * pose.shadowScaleX
        val shRy = (unit * 0.06f).coerceAtLeast(4f)
        fill.color = 0x20090E or (((135 * pose.shadowAlpha).toInt().coerceIn(30, 170)) shl 24)
        rect.set(cx - shRx, floorY - shRy, cx + shRx, floorY + shRy)
        canvas.drawOval(rect, fill)

        val orbR = unit * 0.33f
        val sx = pose.squashX * visorBounceX
        val sy = pose.squashY * visorBounceY
        val rx = orbR * sx
        val ry = orbR * sy
        val feetH = unit * 0.075f * (1f - pose.legsTuckedNorm * 0.8f)
        val bodyBottomY = floorY - feetH * 0.5f - lift
        val bodyCy = bodyBottomY - ry

        canvas.save()
        canvas.rotate(pose.bodyTiltDeg, cx, bodyBottomY)

        if (pose.abilityGlow > 0.05f) {
            fill.shader = RadialGradient(
                cx, bodyCy, maxOf(rx, ry) * 1.55f,
                intArrayOf((0x66CBB2FF and 0x00FFFFFF) or (((pose.abilityGlow * 130).toInt().coerceIn(0, 145)) shl 24), 0x00CBB2FF),
                floatArrayOf(0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, bodyCy, maxOf(rx, ry) * 1.52f, fill)
            fill.shader = null
        }

        // Tiny oval matte-black feet
        if (pose.legsTuckedNorm < 0.88f) {
            val fw = unit * 0.135f
            val fh = unit * 0.065f
            val footGap = rx * 0.32f
            for (isRight in listOf(false, true)) {
                val fx = cx + (if (isRight) footGap else -footGap)
                val step = (if (isRight) pose.rightLegStep else pose.leftLegStep) * unit * 0.07f
                val fy = bodyBottomY + fh * 0.12f - step
                fill.shader = LinearGradient(fx, fy - fh, fx, fy + fh, 0xFF282433.toInt(), 0xFF0A090F.toInt(), Shader.TileMode.CLAMP)
                rect.set(fx - fw * 0.5f, fy - fh * 0.5f, fx + fw * 0.5f, fy + fh * 0.5f)
                canvas.drawOval(rect, fill)
                fill.shader = null
            }
        }

        // Stubby matte-violet side arms
        val armW = unit * 0.105f
        val armH = unit * 0.175f
        for (isRight in listOf(false, true)) {
            val side = if (isRight) 1f else -1f
            val raise = if (isRight) pose.rightArmRaise else pose.leftArmRaise
            val ax = cx + side * rx * 0.94f
            val ay = bodyCy + ry * 0.18f - raise * ry * 0.15f
            canvas.save()
            canvas.rotate(side * (-raise * 135f + 14f), ax, ay)
            fill.shader = RadialGradient(ax - armW * 0.2f, ay - armH * 0.2f, armH, intArrayOf(0xFFA883FF.toInt(), 0xFF6B3FD9.toInt()), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            rect.set(ax - armW * 0.5f, ay - armH * 0.25f, ax + armW * 0.5f, ay + armH * 0.75f)
            canvas.drawRoundRect(rect, armW * 0.5f, armW * 0.5f, fill)
            fill.shader = null
            canvas.restore()
        }

        // Matte-3D Sphere Orb with iridescent Fresnel rim
        fill.shader = RadialGradient(
            cx - rx * 0.28f,
            bodyCy - ry * 0.34f,
            maxOf(rx, ry) * 1.48f,
            intArrayOf(0xFFCBB2FF.toInt(), 0xFF8C5FF5.toInt(), 0xFF562DC4.toInt(), 0xFF3E1D99.toInt()),
            floatArrayOf(0f, 0.42f, 0.78f, 1f),
            Shader.TileMode.CLAMP,
        )
        rect.set(cx - rx, bodyCy - ry, cx + rx, bodyCy + ry)
        canvas.drawOval(rect, fill)
        fill.shader = null

        stroke.color = if (pose.abilityGlow > 0.1f) 0xCCFFD86F.toInt() else 0x88D9C6FF.toInt()
        stroke.strokeWidth = (unit * 0.015f).coerceAtLeast(1.4f)
        canvas.drawOval(rect, stroke)

        // Subtle soft dome sheen
        fill.color = 0x36FFFFFF
        rect.set(cx - rx * 0.55f, bodyCy - ry * 0.78f, cx + rx * 0.15f, bodyCy - ry * 0.24f)
        canvas.drawOval(rect, fill)

        // Orbiting 5-point floating star + moonlet driven by secondaryMotionPhase
        val orbitPhase = t * 1.8f + pose.secondaryMotionPhase
        val starBob = sin(orbitPhase * 1.4f) * unit * 0.045f
        val starCx = cx + rx * 0.90f + cos(orbitPhase) * unit * 0.045f
        val starCy = bodyCy - ry * 0.92f + starBob
        val starR = (unit * 0.108f).coerceAtLeast(7f)
        canvas.save()
        canvas.rotate(sin(orbitPhase) * 20f + pose.antennaAngleDeg * 0.5f, starCx, starCy)
        fill.shader = RadialGradient(starCx - starR * 0.25f, starCy - starR * 0.25f, starR * 1.4f, intArrayOf(0xFFFFEA94.toInt(), 0xFFAA7DFF.toInt()), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        buildFivePointStar(path, starCx, starCy, starR, starR * 0.46f)
        canvas.drawPath(path, fill)
        fill.shader = null
        stroke.color = 0xCCFFFFFF.toInt()
        stroke.strokeWidth = (unit * 0.011f).coerceAtLeast(1.2f)
        canvas.drawPath(path, stroke)
        canvas.restore()

        // Secondary opposite pastel moonlet
        val moonCx = cx - rx * 0.92f + sin(orbitPhase) * unit * 0.04f
        val moonCy = bodyCy - ry * 0.78f + cos(orbitPhase * 1.3f) * unit * 0.035f
        val moonR = (unit * 0.048f).coerceAtLeast(3.5f)
        fill.color = 0xFFD9C7FF.toInt()
        canvas.drawCircle(moonCx, moonCy, moonR, fill)
        fill.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(moonCx - moonR * 0.3f, moonCy - moonR * 0.3f, moonR * 0.32f, fill)

        // Signature Numi Face: tall pill glossy black eyes with iridescent shine + HD eye variants
        val faceCx = cx + gazeNormX * rx * 0.12f
        val faceCy = bodyCy - ry * 0.06f + gazeNormY * ry * 0.09f
        val eyeGap = rx * 0.30f
        val eyeW = (rx * 0.23f).coerceAtLeast(5.5f)
        val eyeH = (ry * 0.54f).coerceAtLeast(11f)
        val isSleep = face == FaceId.REST || face == FaceId.HALF_LID || blink >= 0.78f || (hdEyesEnabled && hdStyle == HdEyeStyle.CHILL && blink > 0.45f)
        val isHappy = face in listOf(FaceId.SMILE, FaceId.JOY, FaceId.BEAMING, FaceId.GIGGLE, FaceId.UWU, FaceId.DJ_VIBE)
        val isDizzy = face == FaceId.DIZZY || face == FaceId.SWIRL || (hdEyesEnabled && hdStyle == HdEyeStyle.GOOGLY)
        val isWink = face == FaceId.WINK || face == FaceId.WINK_KISS || face == FaceId.PIE_WINK || (hdEyesEnabled && hdStyle == HdEyeStyle.TOON_PIE)
        val isStarPop = hdEyesEnabled && (hdStyle == HdEyeStyle.STAR_POP || hdStyle == HdEyeStyle.SPARKLE || pose.abilityGlow > 0.2f)

        when {
            isSleep -> {
                stroke.color = 0xFF14111D.toInt()
                stroke.strokeWidth = (eyeW * 0.44f).coerceAtLeast(2.2f)
                for (s in listOf(-1f, 1f)) {
                    val ex = faceCx + s * eyeGap
                    rect.set(ex - eyeW * 0.72f, faceCy - eyeH * 0.1f, ex + eyeW * 0.72f, faceCy + eyeH * 0.25f)
                    canvas.drawArc(rect, 15f, 150f, false, stroke)
                }
            }
            isDizzy -> {
                stroke.color = 0xFF14111D.toInt()
                stroke.strokeWidth = (eyeW * 0.35f).coerceAtLeast(2f)
                val spin = ((nowMs % 1300L) / 1300f) * 360f
                val sr = eyeW * 0.8f
                for (s in listOf(-1f, 1f)) {
                    val ex = faceCx + s * eyeGap
                    canvas.save()
                    canvas.rotate(spin * s, ex, faceCy)
                    rect.set(ex - sr, faceCy - sr, ex + sr, faceCy + sr)
                    canvas.drawArc(rect, 20f, 260f, false, stroke)
                    canvas.restore()
                }
            }
            else -> {
                val blinkScale = (1f - blink * 0.85f).coerceIn(0.15f, 1f) * (if (hdEyesEnabled && hdStyle == HdEyeStyle.PEEK) 1.08f else 1f)
                for (isRight in listOf(false, true)) {
                    val ex = faceCx + (if (isRight) eyeGap else -eyeGap)
                    if (isRight && isWink) {
                        stroke.color = 0xFF14111D.toInt()
                        stroke.strokeWidth = (eyeW * 0.44f).coerceAtLeast(2.2f)
                        rect.set(ex - eyeW * 0.75f, faceCy - eyeH * 0.16f, ex + eyeW * 0.75f, faceCy + eyeH * 0.25f)
                        canvas.drawArc(rect, 200f, 140f, false, stroke)
                    } else {
                        val eh = eyeH * blinkScale * if (isHappy) 0.88f else 1f
                        rect.set(ex - eyeW * 0.5f, faceCy - eh * 0.5f, ex + eyeW * 0.5f, faceCy + eh * 0.5f)
                        fill.shader = LinearGradient(ex, faceCy - eh * 0.5f, ex, faceCy + eh * 0.5f, 0xFF13101E.toInt(), 0xFF2E224C.toInt(), Shader.TileMode.CLAMP)
                        canvas.drawRoundRect(rect, eyeW * 0.5f, eyeW * 0.5f, fill)
                        fill.shader = null
                        if (eh >= 8f) {
                            fill.color = if (isStarPop) 0xFFFFF4C2.toInt() else 0xFFFFFFFF.toInt()
                            val shineH = eh * 0.40f
                            rect.set(
                                ex - eyeW * 0.36f,
                                faceCy + eh * 0.04f,
                                ex + eyeW * 0.36f,
                                faceCy + eh * 0.04f + shineH,
                            )
                            canvas.drawRoundRect(rect, eyeW * 0.36f, eyeW * 0.36f, fill)
                            fill.color = 0xFFFFFFFF.toInt()
                            canvas.drawCircle(ex - eyeW * 0.16f, faceCy - eh * 0.24f, (eyeW * 0.20f).coerceAtLeast(1.1f), fill)
                        }
                    }
                }
            }
        }

        // Blush + Smile / Mouth
        if (pose.showCheekBlush || isHappy) {
            fill.color = 0x77FF8EB8
            val cY = faceCy + eyeH * 0.45f
            for (s in listOf(-1f, 1f)) {
                rect.set(faceCx + s * rx * 0.50f - rx * 0.11f, cY - ry * 0.05f, faceCx + s * rx * 0.50f + rx * 0.11f, cY + ry * 0.05f)
                canvas.drawOval(rect, fill)
            }
        }
        val mouthY = faceCy + eyeH * 0.56f
        if (face in listOf(FaceId.SING_LA, FaceId.ROCK_STAR, FaceId.SHOUT, FaceId.SHOCKED)) {
            fill.color = 0xFF14111D.toInt()
            rect.set(faceCx - eyeW * 0.5f, mouthY - eyeW * 0.3f, faceCx + eyeW * 0.5f, mouthY + eyeW * 0.45f)
            canvas.drawOval(rect, fill)
        } else {
            stroke.color = 0xFF14111D.toInt()
            stroke.strokeWidth = (eyeW * 0.34f).coerceAtLeast(1.8f)
            rect.set(faceCx - eyeW * 0.7f, mouthY - eyeW * 0.35f, faceCx + eyeW * 0.7f, mouthY + eyeW * 0.35f)
            val sweep = if (face in listOf(FaceId.ANGRY, FaceId.FURIOUS, FaceId.CRY_RIVER)) -120f else 135f
            val start = if (sweep < 0f) 30f else 22f
            canvas.drawArc(rect, start, sweep, false, stroke)
        }

        // Props & signature particles
        if (pose.prop != EmoProp.NONE || !pose.boardTitle.isNullOrBlank()) {
            EmoPropRenderer.draw(
                canvas = canvas,
                cx = cx,
                cy = bodyCy,
                bodyW = rx * 2f,
                bodyH = ry * 2f,
                prop = pose.prop,
                accentColor = 0xFFA27BFF.toInt(),
                isLightVisor = false,
                isOldFace = false,
                nowMs = nowMs,
                anchor = PropAnchorSpec.NUMI,
                boardTitle = pose.boardTitle,
                boardAccentColor = pose.boardAccentHex.takeIf { it != 0 } ?: 0xFFA27BFF.toInt(),
            )
        }
        EmoParticles.draw(
            canvas = canvas,
            cx = faceCx,
            cy = faceCy,
            plateW = rx * 2f,
            plateH = ry * 1.9f,
            eyeGap = eyeGap * 2f,
            isCrying = isCrying,
            mood = face,
            effect = if (effect == BodyEffect.NONE) BodyEffect.STAR_BURST else effect,
            effectAgeMs = effectAgeMs,
            nowMs = nowMs,
        )

        canvas.restore()
        return RectF(cx - rx * 1.2f, bodyCy - ry * 1.28f, cx + rx * 1.2f, floorY + shRy)
    }

    private fun buildFivePointStar(out: Path, cx: Float, cy: Float, outerR: Float, innerR: Float) {
        out.rewind()
        for (i in 0 until 10) {
            val angle = -PI.toFloat() / 2f + i * (PI.toFloat() / 5f)
            val r = if (i % 2 == 0) outerR else innerR
            val x = cx + cos(angle) * r
            val y = cy + sin(angle) * r
            if (i == 0) out.moveTo(x, y) else out.lineTo(x, y)
        }
        out.close()
    }
}

/**
 * 2. Eve Pearl Renderer:
 * Glossy pearlescent floating capsule robot with detached dome head, tapered floating torso,
 * curved hover flippers, recessed glossy dark visor, and glowing segmented cyan LED scan eyes.
 */
object EvePearlRenderer {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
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
        effect: BodyEffect = BodyEffect.HOLO_SCAN,
        effectAgeMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
        visorBounceX: Float = 1f,
        visorBounceY: Float = 1f,
    ): RectF {
        if (maxW <= 0f || maxH <= 0f) return RectF()
        val unit = min(maxW * 0.84f, maxH * 0.90f).coerceAtLeast(56f)
        val t = (nowMs % 60_000L) / 1000f
        val hoverBob = sin(t * 2.5f) * unit * 0.025f
        val lift = pose.jumpLiftNorm * unit * 0.50f + hoverBob
        val floorY = cy + maxH * 0.42f

        // Hover shadow ellipse
        val shRx = unit * 0.25f * pose.shadowScaleX
        val shRy = (unit * 0.048f).coerceAtLeast(3.5f)
        fill.color = 0x051520 or (((130 * pose.shadowAlpha).toInt().coerceIn(30, 170)) shl 24)
        rect.set(cx - shRx, floorY - shRy, cx + shRx, floorY + shRy)
        canvas.drawOval(rect, fill)

        val sx = pose.squashX * visorBounceX
        val sy = pose.squashY * visorBounceY
        val headW = unit * 0.46f * sx
        val headH = unit * 0.34f * sy
        val torsoW = unit * 0.44f * sx
        val torsoH = unit * 0.43f * sy

        val torsoBotY = floorY - unit * 0.09f - lift
        val torsoTopY = torsoBotY - torsoH
        val headCy = torsoTopY - headH * 0.48f

        canvas.save()
        canvas.rotate(pose.bodyTiltDeg * 0.8f, cx, torsoBotY)

        if (pose.abilityGlow > 0.05f) {
            fill.shader = RadialGradient(
                cx, torsoTopY, unit * 0.72f,
                intArrayOf((0x6638E8FF and 0x00FFFFFF) or (((pose.abilityGlow * 125).toInt().coerceIn(0, 140)) shl 24), 0x0038E8FF),
                floatArrayOf(0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, torsoTopY, unit * 0.70f, fill)
            fill.shader = null
        }

        // Cyan plasma thruster jet beneath tapered torso
        val flamePulse = 0.78f + 0.22f * sin(t * 14f)
        val flameScale = (0.65f + pose.jumpLiftNorm * 1.15f + pose.abilityGlow * 0.75f).coerceIn(0.6f, 1.85f) * flamePulse
        val flameH = unit * 0.095f * flameScale
        val flameW = torsoW * 0.26f
        fill.shader = RadialGradient(
            cx, torsoBotY + flameH * 0.28f, maxOf(flameW, flameH) * 1.1f,
            intArrayOf(0xFFE0FFFF.toInt(), 0xFF38E8FF.toInt(), 0x0038E8FF),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        rect.set(cx - flameW * 0.5f, torsoBotY - flameH * 0.1f, cx + flameW * 0.5f, torsoBotY + flameH)
        canvas.drawOval(rect, fill)
        fill.shader = null

        // Tapered Pearl Hover Torso
        path.rewind()
        path.moveTo(cx - torsoW * 0.46f, torsoTopY + torsoH * 0.14f)
        path.quadTo(cx, torsoTopY - torsoH * 0.05f, cx + torsoW * 0.46f, torsoTopY + torsoH * 0.14f)
        path.cubicTo(
            cx + torsoW * 0.50f, torsoTopY + torsoH * 0.52f,
            cx + torsoW * 0.26f, torsoBotY,
            cx, torsoBotY,
        )
        path.cubicTo(
            cx - torsoW * 0.26f, torsoBotY,
            cx - torsoW * 0.50f, torsoTopY + torsoH * 0.52f,
            cx - torsoW * 0.46f, torsoTopY + torsoH * 0.14f,
        )
        path.close()
        fill.shader = LinearGradient(
            cx - torsoW * 0.45f, torsoTopY, cx + torsoW * 0.45f, torsoBotY,
            intArrayOf(0xFFFFFFFF.toInt(), 0xFFEAF3FA.toInt(), 0xFFB2C6D8.toInt()),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(path, fill)
        fill.shader = null
        stroke.color = if (pose.abilityGlow > 0.1f) 0xAA38E8FF.toInt() else 0x88FFFFFF.toInt()
        stroke.strokeWidth = (unit * 0.012f).coerceAtLeast(1.2f)
        canvas.drawPath(path, stroke)

        // Subtle neck collar shadow ring
        fill.color = 0x336C859E
        rect.set(cx - torsoW * 0.40f, torsoTopY + torsoH * 0.02f, cx + torsoW * 0.40f, torsoTopY + torsoH * 0.16f)
        canvas.drawOval(rect, fill)

        // Curved Pearl Flipper Arms
        val armW = unit * 0.115f
        val armH = unit * 0.31f
        for (isRight in listOf(false, true)) {
            val side = if (isRight) 1f else -1f
            val raise = if (isRight) pose.rightArmRaise else pose.leftArmRaise
            val ax = cx + side * torsoW * 0.56f
            val ay = torsoTopY + torsoH * 0.22f - raise * torsoH * 0.18f
            canvas.save()
            canvas.rotate(side * (-raise * 120f - 10f), ax, ay)
            fill.shader = RadialGradient(ax - armW * 0.25f, ay - armH * 0.1f, armH, intArrayOf(0xFFFFFFFF.toInt(), 0xFFD4E0EC.toInt()), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            rect.set(ax - armW * 0.5f, ay - armH * 0.18f, ax + armW * 0.5f, ay + armH * 0.82f)
            canvas.drawOval(rect, fill)
            fill.shader = null
            canvas.restore()
        }

        // Rounded Pearlescent Egg-Head + Chrome Rim
        fill.shader = RadialGradient(
            cx - headW * 0.25f, headCy - headH * 0.30f, headW * 0.95f,
            intArrayOf(0xFFFFFFFF.toInt(), 0xFFF2F7FC.toInt(), 0xFFC0D0E0.toInt()),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP,
        )
        rect.set(cx - headW * 0.5f, headCy - headH * 0.5f, cx + headW * 0.5f, headCy + headH * 0.5f)
        canvas.drawOval(rect, fill)
        fill.shader = null
        stroke.color = if (pose.abilityGlow > 0.1f) 0xCC38E8FF.toInt() else 0xAAFFFFFF.toInt()
        stroke.strokeWidth = (unit * 0.013f).coerceAtLeast(1.3f)
        canvas.drawOval(rect, stroke)

        // Recessed Glossy Black Visor Plate + Holographic Scanline
        val vw = headW * 0.74f
        val vh = headH * 0.62f
        val vcx = cx + gazeNormX * headW * 0.04f
        val vcy = headCy + headH * 0.08f + gazeNormY * headH * 0.05f
        fill.shader = LinearGradient(vcx, vcy - vh * 0.5f, vcx, vcy + vh * 0.5f, 0xFF14181F.toInt(), 0xFF040608.toInt(), Shader.TileMode.CLAMP)
        rect.set(vcx - vw * 0.5f, vcy - vh * 0.5f, vcx + vw * 0.5f, vcy + vh * 0.5f)
        canvas.drawOval(rect, fill)
        fill.shader = null

        // Moving cyan holographic scanline across visor
        val scanCycle = ((nowMs % 1800L) / 1800f)
        val scanY = vcy - vh * 0.34f + scanCycle * vh * 0.68f
        stroke.color = if (pose.abilityGlow > 0.1f) 0x8838E8FF.toInt() else 0x3838E8FF
        stroke.strokeWidth = (vh * 0.04f).coerceAtLeast(1.1f)
        canvas.drawLine(vcx - vw * 0.34f, scanY, vcx + vw * 0.34f, scanY, stroke)

        // Segmented Cyan LED Scan Eyes (HD style aware)
        drawCyanLedEyes(canvas, vcx, vcy, vw, vh, hdEyesEnabled, hdStyle, face, blink, nowMs)

        if (pose.prop != EmoProp.NONE || !pose.boardTitle.isNullOrBlank()) {
            EmoPropRenderer.draw(
                canvas = canvas,
                cx = cx,
                cy = headCy,
                bodyW = headW * 1.1f,
                bodyH = headH * 1.3f,
                prop = pose.prop,
                accentColor = 0xFF38E8FF.toInt(),
                isLightVisor = false,
                isOldFace = false,
                nowMs = nowMs,
                anchor = PropAnchorSpec.EVE,
                boardTitle = pose.boardTitle,
                boardAccentColor = pose.boardAccentHex.takeIf { it != 0 } ?: 0xFF38E8FF.toInt(),
            )
        }
        EmoParticles.draw(
            canvas = canvas,
            cx = cx,
            cy = headCy,
            plateW = headW * 1.35f,
            plateH = headH * 1.5f,
            eyeGap = vw * 0.45f,
            isCrying = isCrying,
            mood = face,
            effect = if (effect == BodyEffect.NONE) BodyEffect.HOLO_SCAN else effect,
            effectAgeMs = effectAgeMs,
            nowMs = nowMs,
        )

        canvas.restore()
        return RectF(cx - unit * 0.45f, headCy - headH * 0.6f, cx + unit * 0.45f, floorY + shRy)
    }

    private fun drawCyanLedEyes(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        vw: Float,
        vh: Float,
        hdEyesEnabled: Boolean,
        hdStyle: HdEyeStyle,
        face: FaceId,
        blink: Float,
        nowMs: Long,
    ) {
        val eyeGap = vw * 0.22f
        val ew = vw * 0.25f
        val eh = vh * 0.26f * (1f - blink * 0.85f).coerceIn(0.16f, 1f) * (if (hdEyesEnabled && hdStyle == HdEyeStyle.PEEK) 1.14f else 1f)
        val cyan = 0xFF38E8FF.toInt()
        val glow = 0x6638E8FF

        val isHappy = face in listOf(FaceId.SMILE, FaceId.JOY, FaceId.BEAMING, FaceId.GIGGLE, FaceId.UWU, FaceId.DJ_VIBE)
        val isSleep = face == FaceId.REST || face == FaceId.HALF_LID || blink >= 0.78f || (hdEyesEnabled && hdStyle == HdEyeStyle.CHILL && blink > 0.45f)
        val isAngry = face == FaceId.ANGRY || face == FaceId.FURIOUS || (hdEyesEnabled && hdStyle == HdEyeStyle.FIERCE)
        val isWink = face == FaceId.WINK || face == FaceId.WINK_KISS || face == FaceId.PIE_WINK || (hdEyesEnabled && hdStyle == HdEyeStyle.TOON_PIE)
        val isGoogly = hdEyesEnabled && hdStyle == HdEyeStyle.GOOGLY

        // Ambient LED glow
        fill.color = glow
        for (s in listOf(-1f, 1f)) {
            val ex = cx + s * eyeGap
            rect.set(ex - ew * 0.75f, cy - eh * 0.9f, ex + ew * 0.75f, cy + eh * 0.9f)
            canvas.drawOval(rect, fill)
        }

        stroke.color = cyan
        fill.color = cyan
        when {
            isSleep -> {
                stroke.strokeWidth = (vh * 0.08f).coerceAtLeast(1.8f)
                for (s in listOf(-1f, 1f)) {
                    val ex = cx + s * eyeGap
                    canvas.drawLine(ex - ew * 0.5f, cy + eh * 0.1f, ex + ew * 0.5f, cy + eh * 0.1f, stroke)
                }
            }
            isHappy -> {
                stroke.strokeWidth = (vh * 0.11f).coerceAtLeast(2.2f)
                for (s in listOf(-1f, 1f)) {
                    val ex = cx + s * eyeGap
                    rect.set(ex - ew * 0.55f, cy - eh * 0.7f, ex + ew * 0.55f, cy + eh * 0.9f)
                    canvas.drawArc(rect, 200f, 140f, false, stroke)
                }
            }
            isGoogly -> {
                stroke.strokeWidth = (vh * 0.09f).coerceAtLeast(1.8f)
                for ((idx, s) in listOf(-1f, 1f).withIndex()) {
                    val ex = cx + s * eyeGap
                    val r = ew * (if (idx == 0) 0.42f else 0.55f)
                    canvas.drawCircle(ex, cy, r, stroke)
                    canvas.drawCircle(ex + s * r * 0.25f, cy, r * 0.38f, fill)
                }
            }
            else -> {
                val stripCount = 3
                val stripH = (eh * 0.24f).coerceAtLeast(1.5f)
                for (isRight in listOf(false, true)) {
                    val side = if (isRight) 1f else -1f
                    val ex = cx + side * eyeGap
                    if (isRight && isWink) {
                        stroke.strokeWidth = (vh * 0.10f).coerceAtLeast(2f)
                        rect.set(ex - ew * 0.52f, cy - eh * 0.5f, ex + ew * 0.52f, cy + eh * 0.7f)
                        canvas.drawArc(rect, 200f, 140f, false, stroke)
                    } else {
                        canvas.save()
                        val slant = when {
                            isAngry -> side * -14f
                            else -> side * -6f
                        }
                        canvas.rotate(slant, ex, cy)
                        for (row in 0 until stripCount) {
                            val yOff = (row - 1) * eh * 0.36f
                            val rowW = ew * (1f - abs(row - 1) * 0.15f)
                            rect.set(ex - rowW * 0.5f, cy + yOff - stripH * 0.5f, ex + rowW * 0.5f, cy + yOff + stripH * 0.5f)
                            canvas.drawRoundRect(rect, stripH * 0.5f, stripH * 0.5f, fill)
                        }
                        canvas.restore()
                    }
                }
            }
        }
    }
}

/**
 * 3. Zuki Fox Renderer:
 * Fuzzy vivid tangerine orange & obsidian charcoal fox-hood robot buddy with black-tipped fox ears,
 * fluffy white-tipped wagging fox tail, zig-zag charcoal tunic, and warm glowing amber LED visor.
 */
object ZukiFoxRenderer {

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
        effect: BodyEffect = BodyEffect.FOX_EMBERS,
        effectAgeMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
        visorBounceX: Float = 1f,
        visorBounceY: Float = 1f,
    ): RectF {
        if (maxW <= 0f || maxH <= 0f) return RectF()
        val unit = min(maxW * 0.86f, maxH * 0.86f).coerceAtLeast(56f)
        val t = (nowMs % 60_000L) / 1000f
        val lift = pose.jumpLiftNorm * unit * 0.54f
        val floorY = cy + maxH * 0.41f

        // Ground shadow
        val shRx = unit * 0.34f * pose.shadowScaleX
        val shRy = (unit * 0.06f).coerceAtLeast(4f)
        fill.color = 0x1E0D06 or (((155 * pose.shadowAlpha).toInt().coerceIn(35, 190)) shl 24)
        rect.set(cx - shRx, floorY - shRy, cx + shRx, floorY + shRy)
        canvas.drawOval(rect, fill)

        val sx = pose.squashX * visorBounceX
        val sy = pose.squashY * visorBounceY
        val legH = unit * 0.12f * (1f - pose.legsTuckedNorm * 0.82f)
        val bodyBottomY = floorY - legH * 0.45f - lift
        val torsoW = unit * 0.46f * sx
        val torsoH = unit * 0.34f * sy
        val headW = unit * 0.56f * sx
        val headH = unit * 0.40f * sy
        val torsoCy = bodyBottomY - torsoH * 0.5f
        val headCy = torsoCy - torsoH * 0.42f - headH * 0.38f

        canvas.save()
        canvas.rotate(pose.bodyTiltDeg, cx, bodyBottomY)

        if (pose.abilityGlow > 0.05f) {
            fill.shader = RadialGradient(
                cx, torsoCy, unit * 0.72f,
                intArrayOf((0x66FF9142 and 0x00FFFFFF) or (((pose.abilityGlow * 130).toInt().coerceIn(0, 145)) shl 24), 0x00FF9142),
                floatArrayOf(0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, torsoCy, unit * 0.70f, fill)
            fill.shader = null
        }

        // Wagging Fluffy Fox Tail synced to secondaryMotionPhase
        val wag = sin(t * 5.2f + pose.secondaryMotionPhase) * (14f + pose.abilityGlow * 10f) + pose.antennaAngleDeg * 0.4f
        canvas.save()
        canvas.rotate(wag, cx - torsoW * 0.35f, bodyBottomY - torsoH * 0.25f)
        val tailTipX = cx - torsoW * 0.92f
        val tailTipY = torsoCy - torsoH * 0.25f
        path.rewind()
        path.moveTo(cx - torsoW * 0.30f, bodyBottomY - torsoH * 0.18f)
        path.cubicTo(cx - torsoW * 0.95f, bodyBottomY - torsoH * 0.10f, tailTipX - torsoW * 0.18f, tailTipY + torsoH * 0.15f, tailTipX, tailTipY - torsoH * 0.22f)
        path.cubicTo(tailTipX + torsoW * 0.36f, tailTipY - torsoH * 0.32f, cx - torsoW * 0.40f, torsoCy, cx - torsoW * 0.24f, bodyBottomY - torsoH * 0.24f)
        path.close()
        fill.shader = LinearGradient(tailTipX, tailTipY, cx - torsoW * 0.2f, bodyBottomY, 0xFFFF984A.toInt(), 0xFFE6530A.toInt(), Shader.TileMode.CLAMP)
        canvas.drawPath(path, fill)
        fill.shader = null
        // White tail tip
        fill.color = 0xFFFFF4EC.toInt()
        rect.set(tailTipX - torsoW * 0.08f, tailTipY - torsoH * 0.24f, tailTipX + torsoW * 0.20f, tailTipY + torsoH * 0.02f)
        canvas.drawOval(rect, fill)
        canvas.restore()

        // Charcoal Fox Legs
        if (pose.legsTuckedNorm < 0.88f) {
            val lw = unit * 0.145f
            val lh = unit * 0.14f
            for (isRight in listOf(false, true)) {
                val side = if (isRight) 1f else -1f
                val step = (if (isRight) pose.rightLegStep else pose.leftLegStep) * unit * 0.07f
                val lx = cx + side * torsoW * 0.25f
                val ly = bodyBottomY - step
                fill.color = 0xFF1F1D20.toInt()
                rect.set(lx - lw * 0.5f, ly - lh * 0.3f, lx + lw * 0.5f, ly + lh * 0.6f)
                canvas.drawRoundRect(rect, lw * 0.45f, lw * 0.45f, fill)
            }
        }

        // Fox Arms (tangerine upper + charcoal paws)
        val armW = unit * 0.115f
        val armH = unit * 0.22f
        for (isRight in listOf(false, true)) {
            val side = if (isRight) 1f else -1f
            val raise = if (isRight) pose.rightArmRaise else pose.leftArmRaise
            val ax = cx + side * torsoW * 0.48f
            val ay = torsoCy - torsoH * 0.14f - raise * torsoH * 0.18f
            canvas.save()
            canvas.rotate(side * (-raise * 135f + 16f), ax, ay)
            fill.color = 0xFFFF7220.toInt()
            rect.set(ax - armW * 0.5f, ay - armH * 0.22f, ax + armW * 0.5f, ay + armH * 0.78f)
            canvas.drawRoundRect(rect, armW * 0.5f, armW * 0.5f, fill)
            fill.color = 0xFF211E22.toInt()
            rect.set(ax - armW * 0.48f, ay + armH * 0.35f, ax + armW * 0.48f, ay + armH * 0.78f)
            canvas.drawRoundRect(rect, armW * 0.48f, armW * 0.48f, fill)
            canvas.restore()
        }

        // Tangerine Torso + Zig-Zag Charcoal Tunic + Golden Collar Crest
        fill.shader = LinearGradient(cx, torsoCy - torsoH * 0.5f, cx, bodyBottomY, 0xFFFF8C3A.toInt(), 0xFFEA580E.toInt(), Shader.TileMode.CLAMP)
        rect.set(cx - torsoW * 0.5f, torsoCy - torsoH * 0.5f, cx + torsoW * 0.5f, bodyBottomY)
        canvas.drawRoundRect(rect, torsoW * 0.42f, torsoW * 0.42f, fill)
        fill.shader = null

        canvas.save()
        path.rewind()
        path.addRoundRect(rect, torsoW * 0.42f, torsoW * 0.42f, Path.Direction.CW)
        canvas.clipPath(path)
        fill.color = 0xFF232024.toInt()
        path.rewind()
        path.moveTo(cx - torsoW * 0.55f, torsoCy + torsoH * 0.12f)
        path.lineTo(cx - torsoW * 0.24f, torsoCy - torsoH * 0.04f)
        path.lineTo(cx, torsoCy + torsoH * 0.14f)
        path.lineTo(cx + torsoW * 0.24f, torsoCy - torsoH * 0.04f)
        path.lineTo(cx + torsoW * 0.55f, torsoCy + torsoH * 0.12f)
        path.lineTo(cx + torsoW * 0.55f, bodyBottomY + 8f)
        path.lineTo(cx - torsoW * 0.55f, bodyBottomY + 8f)
        path.close()
        canvas.drawPath(path, fill)
        canvas.restore()

        // Tiny metallic amber collar tag
        fill.color = 0xFFFFC14D.toInt()
        canvas.drawCircle(cx, torsoCy + torsoH * 0.04f, (unit * 0.032f).coerceAtLeast(2.5f), fill)

        // Pointed Black-Tipped Fox Ears with warm inner peach depth
        for (isRight in listOf(false, true)) {
            val side = if (isRight) 1f else -1f
            val baseX = cx + side * headW * 0.24f
            val baseY = headCy - headH * 0.34f
            val tipX = cx + side * headW * 0.34f
            val tipY = headCy - headH * 0.88f
            val outerX = cx + side * headW * 0.47f
            path.rewind()
            path.moveTo(baseX, baseY)
            path.lineTo(tipX, tipY)
            path.lineTo(outerX, baseY + headH * 0.15f)
            path.close()
            fill.color = 0xFFFF7A26.toInt()
            canvas.drawPath(path, fill)

            // Warm inner-ear peach tuft
            path.rewind()
            path.moveTo(baseX + side * headW * 0.04f, baseY + headH * 0.02f)
            path.lineTo((baseX + tipX + outerX) / 3f, (baseY + tipY) * 0.52f)
            path.lineTo(outerX - side * headW * 0.05f, baseY + headH * 0.12f)
            path.close()
            fill.color = 0xFFFFBF94.toInt()
            canvas.drawPath(path, fill)

            // Charcoal ear tip
            path.rewind()
            val midInnerX = (baseX + tipX * 2f) / 3f
            val midInnerY = (baseY + tipY * 2f) / 3f
            val midOuterX = (outerX + tipX * 2f) / 3f
            val midOuterY = (baseY + headH * 0.15f + tipY * 2f) / 3f
            path.moveTo(midInnerX, midInnerY)
            path.lineTo(tipX, tipY)
            path.lineTo(midOuterX, midOuterY)
            path.close()
            fill.color = 0xFF211E22.toInt()
            canvas.drawPath(path, fill)
        }

        // Round Fuzzy Tangerine Hood Head + Cheek Fur Tufts + Rim
        fill.shader = RadialGradient(cx - headW * 0.2f, headCy - headH * 0.28f, headW * 0.9f, intArrayOf(0xFFFFA052.toInt(), 0xFFFF6D19.toInt(), 0xFFD94C08.toInt()), floatArrayOf(0f, 0.56f, 1f), Shader.TileMode.CLAMP)
        rect.set(cx - headW * 0.5f, headCy - headH * 0.5f, cx + headW * 0.5f, headCy + headH * 0.5f)
        canvas.drawRoundRect(rect, headH * 0.48f, headH * 0.48f, fill)
        fill.shader = null

        stroke.color = if (pose.abilityGlow > 0.1f) 0xCCFFD166.toInt() else 0x66FFC28E.toInt()
        stroke.strokeWidth = (unit * 0.013f).coerceAtLeast(1.3f)
        canvas.drawRoundRect(rect, headH * 0.48f, headH * 0.48f, stroke)

        // Layered cheek fur tufts
        fill.color = 0xFFFF8838.toInt()
        for (side in listOf(-1f, 1f)) {
            canvas.drawCircle(cx + side * headW * 0.49f, headCy + headH * 0.14f, headW * 0.075f, fill)
        }

        // Glossy Dark Visor inside Hood
        val vw = headW * 0.78f
        val vh = headH * 0.72f
        val vcx = cx + gazeNormX * headW * 0.04f
        val vcy = headCy + headH * 0.04f + gazeNormY * headH * 0.04f
        fill.shader = LinearGradient(vcx, vcy - vh * 0.5f, vcx, vcy + vh * 0.5f, 0xFF1A1619.toInt(), 0xFF060507.toInt(), Shader.TileMode.CLAMP)
        rect.set(vcx - vw * 0.5f, vcy - vh * 0.5f, vcx + vw * 0.5f, vcy + vh * 0.5f)
        canvas.drawRoundRect(rect, vh * 0.46f, vh * 0.46f, fill)
        fill.shader = null

        // Top glass glare on Zuki visor
        fill.color = 0x2EFFFFFF
        rect.set(vcx - vw * 0.34f, vcy - vh * 0.42f, vcx + vw * 0.34f, vcy - vh * 0.14f)
        canvas.drawOval(rect, fill)

        // Glowing Amber LED Eyes + Cute Dot Nose (HD style aware)
        drawZukiAmberEyes(canvas, vcx, vcy, vw, vh, hdEyesEnabled, hdStyle, face, blink)

        if (pose.prop != EmoProp.NONE || !pose.boardTitle.isNullOrBlank()) {
            EmoPropRenderer.draw(
                canvas = canvas,
                cx = cx,
                cy = headCy + headH * 0.1f,
                bodyW = headW,
                bodyH = headH * 1.15f,
                prop = pose.prop,
                accentColor = 0xFFFF9142.toInt(),
                isLightVisor = false,
                isOldFace = false,
                nowMs = nowMs,
                anchor = PropAnchorSpec.ZUKI,
                boardTitle = pose.boardTitle,
                boardAccentColor = pose.boardAccentHex.takeIf { it != 0 } ?: 0xFFFF9142.toInt(),
            )
        }
        EmoParticles.draw(
            canvas = canvas,
            cx = cx,
            cy = headCy,
            plateW = headW * 1.25f,
            plateH = headH * 1.4f,
            eyeGap = vw * 0.45f,
            isCrying = isCrying,
            mood = face,
            effect = if (effect == BodyEffect.NONE) BodyEffect.FOX_EMBERS else effect,
            effectAgeMs = effectAgeMs,
            nowMs = nowMs,
        )

        canvas.restore()
        return RectF(cx - headW * 0.6f, headCy - headH * 0.9f, cx + headW * 0.6f, floorY + shRy)
    }

    private fun drawZukiAmberEyes(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        vw: Float,
        vh: Float,
        hdEyesEnabled: Boolean,
        hdStyle: HdEyeStyle,
        face: FaceId,
        blink: Float,
    ) {
        val amber = 0xFFFFA84D.toInt()
        val glow = 0x55FF7A26
        val eyeGap = vw * 0.24f
        val ew = vw * 0.19f
        val eh = vh * 0.24f * (1f - blink * 0.85f).coerceIn(0.18f, 1f)
        val isSleep = face == FaceId.REST || face == FaceId.HALF_LID || blink >= 0.78f || (hdEyesEnabled && hdStyle == HdEyeStyle.CHILL && blink > 0.45f)
        val isCuriousOrShock = face in listOf(FaceId.CURIOUS, FaceId.STARE, FaceId.SHOCKED, FaceId.TALL_TOON) ||
            (hdEyesEnabled && hdStyle in listOf(HdEyeStyle.PEEK, HdEyeStyle.GOOGLY, HdEyeStyle.GLANCE, HdEyeStyle.PINPOINT))
        val isFierce = face in listOf(FaceId.ANGRY, FaceId.FURIOUS) || (hdEyesEnabled && hdStyle == HdEyeStyle.FIERCE)

        fill.color = glow
        for (s in listOf(-1f, 1f)) {
            rect.set(cx + s * eyeGap - ew, cy - eh * 0.9f, cx + s * eyeGap + ew, cy + eh * 0.9f)
            canvas.drawOval(rect, fill)
        }

        stroke.color = amber
        fill.color = amber
        stroke.strokeWidth = (vh * 0.11f).coerceAtLeast(2.2f)

        when {
            isSleep -> {
                for (s in listOf(-1f, 1f)) {
                    val ex = cx + s * eyeGap
                    rect.set(ex - ew * 0.6f, cy - eh * 0.1f, ex + ew * 0.6f, cy + eh * 0.4f)
                    canvas.drawArc(rect, 15f, 150f, false, stroke)
                }
            }
            isFierce -> {
                for (s in listOf(-1f, 1f)) {
                    val ex = cx + s * eyeGap
                    canvas.drawLine(ex - s * ew * 0.6f, cy - eh * 0.55f, ex + s * ew * 0.55f, cy + eh * 0.25f, stroke)
                    canvas.drawOval(RectF(ex - ew * 0.35f, cy - eh * 0.15f, ex + ew * 0.35f, cy + eh * 0.55f), fill)
                }
            }
            isCuriousOrShock -> {
                for (s in listOf(-1f, 1f)) {
                    val ex = cx + s * eyeGap
                    val rx = ew * if (hdStyle == HdEyeStyle.PINPOINT) 0.28f else 0.46f
                    val ry = eh * if (hdStyle == HdEyeStyle.PINPOINT) 0.42f else 0.68f
                    rect.set(ex - rx, cy - ry, ex + rx, cy + ry)
                    canvas.drawOval(rect, fill)
                    fill.color = 0xFFFFFFFF.toInt()
                    canvas.drawCircle(ex - rx * 0.25f, cy - ry * 0.25f, (rx * 0.32f).coerceAtLeast(1f), fill)
                    fill.color = amber
                }
            }
            else -> {
                // Iconic warm amber crescent ^ ^ fox smile eyes (or wink)
                val isWink = face in listOf(FaceId.WINK, FaceId.WINK_KISS, FaceId.PIE_WINK) || (hdEyesEnabled && hdStyle == HdEyeStyle.TOON_PIE)
                for (isRight in listOf(false, true)) {
                    val s = if (isRight) 1f else -1f
                    val ex = cx + s * eyeGap
                    if (isRight && isWink) {
                        rect.set(ex - ew * 0.52f, cy - eh * 0.32f, ex + ew * 0.52f, cy + eh * 0.65f)
                        canvas.drawOval(rect, fill)
                    } else {
                        rect.set(ex - ew * 0.7f, cy - eh * 0.55f, ex + ew * 0.7f, cy + eh * 0.95f)
                        canvas.drawArc(rect, 196f, 148f, false, stroke)
                    }
                }
            }
        }

        // Cute glowing tiny fox dot nose
        rect.set(cx - ew * 0.25f, cy + vh * 0.15f - eh * 0.2f, cx + ew * 0.25f, cy + vh * 0.15f + eh * 0.2f)
        canvas.drawOval(rect, fill)
    }
}
