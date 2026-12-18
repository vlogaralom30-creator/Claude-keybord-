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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import androidx.compose.ui.graphics.Path as ComposePath

/**
 * Zero-allocation 60fps procedural Canvas renderer for **Frost Wonderland**:
 *  - Frosted slate-ice backdrop with luminous icy rim sheen & branching corner frost cobwebs
 *  - Falling snowflakes & subtle etched ice scratches across the frozen glass
 *  - Pre-allocated skate trail ring buffer carving curved white trails behind actors
 *  - 4 seamless automatically rotating miniature winter character roles (~9s each):
 *      0: Ice Hockey (skaters, sticks, bouncing puck, left/right goals)
 *      1: Kite Flying (tiny actors holding diagonal kite strings up to fluttering diamond kites)
 *      2: Lantern Camp (builders hauling an ice crystal cube beside a warm glowing lantern)
 *      3: Free Skating & Sparklers (figure-eight skaters with warm sparkler wands)
 *  - Typing energy (`touchEnergy`) accelerates character motion and brightens carved trails & snow sparks.
 */
class WinterFrostBackdropRenderer(private val d: Float) {

    enum class Role { HOCKEY, KITES, CAMP, SKATING }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val workPath = Path()
    private val workRect = RectF()

    private var cachedW = -1
    private var cachedH = -1
    private var bgShader: LinearGradient? = null
    private var frostAuraShader: RadialGradient? = null
    private var cachedAuraCx = -1f
    private var cachedAuraCy = -1f
    private var cachedAuraR = -1f

    // Cumulative typing-reactive time accumulator (never jumps backward when touchEnergy decays)
    private var lastFrameMs = 0L
    private var accumTimeSec = 0f
    private var lastTrailPushSec = -1f

    // Pre-allocated curved skate trail ring buffer
    private val trailX = FloatArray(MAX_TRAILS)
    private val trailY = FloatArray(MAX_TRAILS)
    private val trailBornSec = FloatArray(MAX_TRAILS)
    private var trailSlot = 0

    fun currentRole(timeSec: Float = accumTimeSec): Role {
        val idx = ((timeSec / ROLE_DURATION_SEC).toInt().mod(Role.entries.size))
        return Role.entries[idx]
    }

    fun draw(
        c: Canvas,
        w: Int,
        h: Int,
        stripBottomY: Float,
        nowMs: Long,
        touchEnergy: Float = 0f,
        roleOverride: Role? = null,
    ) {
        if (w <= 0 || h <= 0) return
        val wf = w.toFloat()
        val hf = h.toFloat()
        val energy = touchEnergy.coerceIn(0f, 1.5f)

        if (lastFrameMs == 0L || nowMs < lastFrameMs) {
            lastFrameMs = nowMs
        } else {
            val dt = ((nowMs - lastFrameMs).coerceAtMost(64L)) / 1000f
            lastFrameMs = nowMs
            // Typing boosts skating & diorama speed smoothly without backward jumps
            accumTimeSec += dt * (1f + energy * 0.85f)
        }
        val t = accumTimeSec
        val keyAreaTop = stripBottomY.coerceIn(0f, hf * 0.45f)
        val areaH = (hf - keyAreaTop).coerceAtLeast(48f * d)

        // 1. Frosted slate glass backdrop
        if (bgShader == null || cachedW != w || cachedH != h) {
            bgShader = LinearGradient(
                0f, 0f, 0f, hf,
                intArrayOf(0xFF233951.toInt(), 0xFF17273A.toInt(), 0xFF0E1927.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            frostAuraShader = null
            cachedW = w
            cachedH = h
        }
        bgPaint.shader = bgShader
        c.drawRect(0f, 0f, wf, hf, bgPaint)
        bgPaint.shader = null

        // 2. Soft icy radial pond reflection in center
        val cx = wf * 0.50f
        val cy = keyAreaTop + areaH * 0.55f
        val auraR = min(wf * 0.54f, areaH * 0.96f)
        if (frostAuraShader == null || cachedAuraCx != cx || cachedAuraCy != cy || cachedAuraR != auraR) {
            frostAuraShader = RadialGradient(
                cx, cy, auraR.coerceAtLeast(10f),
                intArrayOf(0x366BE8FF, 0x16387AA8, 0x000E1927),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP,
            )
            cachedAuraCx = cx
            cachedAuraCy = cy
            cachedAuraR = auraR
        }
        bgPaint.shader = frostAuraShader
        bgPaint.alpha = (175 + (energy * 48f).toInt()).coerceIn(155, 240)
        c.drawCircle(cx, cy, auraR, bgPaint)
        bgPaint.alpha = 255
        bgPaint.shader = null

        // 3. Subtle frosted glass rim & faint ice pond scratches
        strokePaint.strokeWidth = 1.4f * d
        strokePaint.color = withAlpha(0xB8ECFF, 76)
        c.drawLine(0f, keyAreaTop + 1f * d, wf, keyAreaTop + 1f * d, strokePaint)
        drawAmbientScratches(c, wf, keyAreaTop, areaH, energy)

        // 4. Branching corner frost cobwebs (top-right primary + top-left accent, matching reference)
        drawCornerFrostWeb(c, anchorX = wf, anchorY = keyAreaTop, dirX = -1f, dirY = 1f, sizePx = min(wf * 0.16f, 64f * d), alpha = 148)
        drawCornerFrostWeb(c, anchorX = 0f, anchorY = keyAreaTop, dirX = 1f, dirY = 1f, sizePx = min(wf * 0.12f, 44f * d), alpha = 104)

        // 5. Render fading ice-skate trails carved into the ice surface
        drawIceTrails(c, t, energy)

        // 6. Active winter character roleplay act
        val role = roleOverride ?: currentRole(t)
        val localPhase = (t % ROLE_DURATION_SEC) / ROLE_DURATION_SEC
        when (role) {
            Role.HOCKEY -> drawHockeyAct(c, wf, keyAreaTop, areaH, t, localPhase, energy)
            Role.KITES -> drawKitesAct(c, wf, keyAreaTop, areaH, t, localPhase, energy)
            Role.CAMP -> drawCampAct(c, wf, keyAreaTop, areaH, t, localPhase, energy)
            Role.SKATING -> drawSkatingAct(c, wf, keyAreaTop, areaH, t, localPhase, energy)
        }

        // 7. Gentle tumbling snow particles & frost sparkles
        drawSnowfall(c, wf, keyAreaTop, areaH, t, energy)
    }

    private fun pushTrailPoint(x: Float, y: Float, t: Float) {
        trailX[trailSlot] = x
        trailY[trailSlot] = y
        trailBornSec[trailSlot] = t
        trailSlot = (trailSlot + 1) % MAX_TRAILS
    }

    private fun drawIceTrails(c: Canvas, t: Float, energy: Float) {
        strokePaint.strokeWidth = (1.35f + energy * 0.55f) * d
        fillPaint.style = Paint.Style.FILL
        for (i in 0 until MAX_TRAILS) {
            val born = trailBornSec[i]
            if (born <= 0f) continue
            val age = t - born
            if (age < 0f || age > TRAIL_LIFE_SEC) continue
            val fade = 1f - (age / TRAIL_LIFE_SEC)
            val alpha = (fade * (120f + energy * 65f)).toInt().coerceIn(0, 210)
            fillPaint.color = withAlpha(0xE8F7FF, alpha)
            c.drawCircle(trailX[i], trailY[i], (1.25f + fade * 0.7f) * d, fillPaint)
        }
    }

    private fun drawAmbientScratches(
        c: Canvas,
        wf: Float,
        areaTop: Float,
        areaH: Float,
        energy: Float,
    ) {
        strokePaint.strokeWidth = 0.85f * d
        strokePaint.color = withAlpha(0x9ED8F5, (28 + (energy * 22f).toInt()).coerceIn(22, 65))
        for (i in 0 until 6) {
            val sx = wf * (0.12f + i * 0.14f)
            val sy = areaTop + areaH * (0.30f + (i % 3) * 0.20f)
            workPath.rewind()
            workPath.moveTo(sx, sy)
            workPath.quadTo(sx + 26f * d, sy - 8f * d, sx + 54f * d, sy + 6f * d)
            c.drawPath(workPath, strokePaint)
        }
    }

    private fun drawCornerFrostWeb(
        c: Canvas,
        anchorX: Float,
        anchorY: Float,
        dirX: Float,
        dirY: Float,
        sizePx: Float,
        alpha: Int,
    ) {
        strokePaint.strokeWidth = 0.9f * d
        strokePaint.color = withAlpha(0xD8F2FF, alpha)
        val rays = 5
        for (r in 0 until rays) {
            val ang = (r / (rays - 1).toFloat()) * (PI.toFloat() * 0.46f) + 0.04f
            val ex = anchorX + dirX * cos(ang) * sizePx
            val ey = anchorY + dirY * sin(ang) * sizePx
            c.drawLine(anchorX, anchorY, ex, ey, strokePaint)
        }
        // Concentric scalloped web rings across the corner frost spokes
        strokePaint.color = withAlpha(0xB8ECFF, (alpha * 0.72f).toInt())
        for (ring in 1..3) {
            val rr = sizePx * (ring * 0.27f)
            workPath.rewind()
            for (r in 0 until rays) {
                val ang = (r / (rays - 1).toFloat()) * (PI.toFloat() * 0.46f) + 0.04f
                val px = anchorX + dirX * cos(ang) * rr
                val py = anchorY + dirY * sin(ang) * rr
                if (r == 0) workPath.moveTo(px, py) else workPath.lineTo(px, py)
            }
            c.drawPath(workPath, strokePaint)
        }
    }

    // ==================== ROLE 0: ICE HOCKEY MATCH ====================

    private fun drawHockeyAct(
        c: Canvas,
        wf: Float,
        areaTop: Float,
        areaH: Float,
        t: Float,
        localPhase: Float,
        energy: Float,
    ) {
        val rinkMidY = areaTop + areaH * 0.62f
        val rinkSpanX = wf * 0.76f
        val leftGoalX = wf * 0.11f
        val rightGoalX = wf * 0.89f

        // Center ice face-off circle + goal creases
        strokePaint.strokeWidth = 1.0f * d
        strokePaint.color = withAlpha(0x74D4FF, 58)
        c.drawCircle(wf * 0.50f, rinkMidY, min(wf * 0.09f, areaH * 0.22f), strokePaint)
        drawHockeyGoal(c, leftGoalX, rinkMidY, faceRight = true)
        drawHockeyGoal(c, rightGoalX, rinkMidY, faceRight = false)

        // Sliding hockey puck gliding between left & right skaters
        val puckX = wf * 0.50f + sin(t * 2.5f) * (rinkSpanX * 0.34f)
        val puckY = rinkMidY + cos(t * 3.8f) * (areaH * 0.14f)
        fillPaint.color = withAlpha(0x66E2FF, 70)
        c.drawCircle(puckX, puckY, 4.4f * d, fillPaint)
        fillPaint.color = 0xFF0A121E.toInt()
        c.drawCircle(puckX, puckY, 2.2f * d, fillPaint)

        // 4 agile mini hockey skaters (2 Crimson Jersey vs 2 Gold Jersey)
        val recordTrail = (t - lastTrailPushSec) > 0.045f
        for (i in 0 until 4) {
            val teamRed = i < 2
            val baseX = wf * (if (teamRed) 0.34f else 0.66f)
            val baseY = rinkMidY + (if (i % 2 == 0) -0.14f else 0.15f) * areaH
            val sx = baseX + sin(t * (1.7f + i * 0.28f) + i * 1.4f) * (wf * 0.16f)
            val sy = baseY + cos(t * (2.2f + i * 0.2f) + i) * (areaH * 0.12f)
            val facingRight = cos(t * (1.7f + i * 0.28f) + i * 1.4f) >= 0f
            if (recordTrail && (i == 0 || i == 2)) pushTrailPoint(sx, sy + 7f * d, t)

            drawMiniWinterBot(
                c = c,
                x = sx,
                y = sy,
                coatColor = if (teamRed) 0xFFE25444.toInt() else 0xFFD99A26.toInt(),
                hatColor = if (teamRed) 0xFFFFB09E.toInt() else 0xFFFFE59E.toInt(),
                facingRight = facingRight,
                leanDeg = if (facingRight) 9f else -9f,
                hasHockeyStick = true,
                energy = energy,
            )
        }
        if (recordTrail) lastTrailPushSec = t
    }

    private fun drawHockeyGoal(c: Canvas, gx: Float, gy: Float, faceRight: Boolean) {
        val dir = if (faceRight) 1f else -1f
        val gw = 14f * d
        val gh = 18f * d
        fillPaint.color = withAlpha(0xC8EAFF, 44)
        workPath.rewind()
        workPath.moveTo(gx, gy - gh * 0.5f)
        workPath.lineTo(gx - dir * gw, gy - gh * 0.32f)
        workPath.lineTo(gx - dir * gw, gy + gh * 0.42f)
        workPath.lineTo(gx, gy + gh * 0.5f)
        workPath.close()
        c.drawPath(workPath, fillPaint)

        strokePaint.strokeWidth = 1.6f * d
        strokePaint.color = withAlpha(0xFF5A4E, 210)
        c.drawLine(gx, gy - gh * 0.5f, gx, gy + gh * 0.5f, strokePaint)
        strokePaint.strokeWidth = 1.0f * d
        strokePaint.color = withAlpha(0xE8F7FF, 165)
        c.drawPath(workPath, strokePaint)
    }

    // ==================== ROLE 1: WINTER KITE FLYING ====================

    private fun drawKitesAct(
        c: Canvas,
        wf: Float,
        areaTop: Float,
        areaH: Float,
        t: Float,
        localPhase: Float,
        energy: Float,
    ) {
        val groundY = areaTop + areaH * 0.68f
        val recordTrail = (t - lastTrailPushSec) > 0.055f

        for (i in 0 until 2) {
            val runnerX = wf * (if (i == 0) 0.28f else 0.72f) + sin(t * (1.2f + i * 0.3f) + i * 2f) * (wf * 0.08f)
            val runnerY = groundY + cos(t * 2.1f + i) * (areaH * 0.06f)
            if (recordTrail) pushTrailPoint(runnerX, runnerY + 7f * d, t)

            val kiteX = runnerX + (if (i == 0) -24f else 24f) * d + sin(t * 2.4f + i) * 14f * d
            val kiteY = areaTop + areaH * 0.14f + cos(t * 2.8f + i * 1.3f) * 6f * d

            // Taut kite string connecting runner's hand up to kite
            strokePaint.strokeWidth = 0.9f * d
            strokePaint.color = withAlpha(0xE8F7FF, 175)
            c.drawLine(runnerX + (if (i == 0) 4f else -4f) * d, runnerY - 2f * d, kiteX, kiteY + 6f * d, strokePaint)

            // Diamond kite + fluttering tail ribbon
            drawDiamondKite(
                c = c,
                kx = kiteX,
                ky = kiteY,
                color = if (i == 0) 0xFFFF5A4E.toInt() else 0xFFFFC947.toInt(),
                phase = t + i,
            )

            drawMiniWinterBot(
                c = c,
                x = runnerX,
                y = runnerY,
                coatColor = if (i == 0) 0xFF3E8EE0.toInt() else 0xFFD97236.toInt(),
                hatColor = if (i == 0) 0xFFD0F0FF.toInt() else 0xFFFFE0A3.toInt(),
                facingRight = i == 0,
                leanDeg = if (i == 0) -6f else 6f,
                hasHockeyStick = false,
                energy = energy,
            )
        }
        if (recordTrail) lastTrailPushSec = t
    }

    private fun drawDiamondKite(c: Canvas, kx: Float, ky: Float, color: Int, phase: Float) {
        val kw = 8.5f * d
        val kh = 11f * d
        c.save()
        c.translate(kx, ky)
        c.rotate(sin(phase * 3.1f) * 14f)
        workPath.rewind()
        workPath.moveTo(0f, -kh * 0.55f)
        workPath.lineTo(kw * 0.55f, 0f)
        workPath.lineTo(0f, kh * 0.65f)
        workPath.lineTo(-kw * 0.55f, 0f)
        workPath.close()
        fillPaint.color = color
        c.drawPath(workPath, fillPaint)
        strokePaint.strokeWidth = 0.9f * d
        strokePaint.color = 0xFFF4FAFF.toInt()
        c.drawPath(workPath, strokePaint)
        // Fluttering tail
        workPath.rewind()
        workPath.moveTo(0f, kh * 0.65f)
        workPath.quadTo(sin(phase * 5.2f) * 6f * d, kh * 1.15f, sin(phase * 4.1f + 1f) * 8f * d, kh * 1.65f)
        c.drawPath(workPath, strokePaint)
        c.restore()
    }

    // ==================== ROLE 2: LANTERN CAMP & CRYSTAL BLOCK ====================

    private fun drawCampAct(
        c: Canvas,
        wf: Float,
        areaTop: Float,
        areaH: Float,
        t: Float,
        localPhase: Float,
        energy: Float,
    ) {
        val campX = wf * 0.52f
        val campY = areaTop + areaH * 0.62f
        val flicker = 0.85f + 0.15f * sin(t * 7.4f) + energy * 0.12f

        // Warm amber lantern glow pooling across the cold ice
        fillPaint.color = withAlpha(0xFFB300, (58 + energy * 38f).toInt().coerceIn(45, 130))
        c.drawCircle(campX, campY, 34f * d * flicker, fillPaint)
        fillPaint.color = withAlpha(0xFFE58F, 210)
        c.drawCircle(campX, campY - 4f * d, 6.2f * d, fillPaint)
        // Tiny dark portal/hearth shadow pad
        fillPaint.color = withAlpha(0x09131E, 175)
        workRect.set(campX - 18f * d, campY + 4f * d, campX + 18f * d, campY + 12f * d)
        c.drawOval(workRect, fillPaint)

        // Glowing ice crystal cube beside camp
        val cubeX = campX - 24f * d + sin(t * 1.4f) * 5f * d
        val cubeY = campY + 2f * d
        fillPaint.color = withAlpha(0x9AE8FF, 210)
        c.drawRect(cubeX - 5.5f * d, cubeY - 11f * d, cubeX + 5.5f * d, cubeY, fillPaint)
        strokePaint.strokeWidth = 1.0f * d
        strokePaint.color = 0xFFFFFFFF.toInt()
        c.drawRect(cubeX - 5.5f * d, cubeY - 11f * d, cubeX + 5.5f * d, cubeY, strokePaint)

        // Two miniature winter builders moving around the glowing lantern
        val leftBotX = cubeX - 12f * d
        val rightBotX = campX + 24f * d + cos(t * 1.5f) * 8f * d
        if ((t - lastTrailPushSec) > 0.06f) {
            pushTrailPoint(rightBotX, campY + 9f * d, t)
            lastTrailPushSec = t
        }
        drawMiniWinterBot(c, leftBotX, campY + 1f * d, 0xFFE68A2E.toInt(), 0xFFFFF0C2.toInt(), facingRight = true, leanDeg = 7f, hasHockeyStick = false, energy = energy)
        drawMiniWinterBot(c, rightBotX, campY + 3f * d, 0xFF56B8D6.toInt(), 0xFFE3F8FF.toInt(), facingRight = false, leanDeg = -5f, hasHockeyStick = false, energy = energy)
    }

    // ==================== ROLE 3: FREE FIGURE SKATING & SPARKLERS ====================

    private fun drawSkatingAct(
        c: Canvas,
        wf: Float,
        areaTop: Float,
        areaH: Float,
        t: Float,
        localPhase: Float,
        energy: Float,
    ) {
        val cx = wf * 0.50f
        val cy = areaTop + areaH * 0.58f
        val recordTrail = (t - lastTrailPushSec) > 0.042f

        for (i in 0 until 3) {
            val angle = t * (1.25f + i * 0.22f) + i * 2.1f
            // Figure-8 Lissajous glide path
            val sx = cx + sin(angle) * (wf * (0.28f - i * 0.04f))
            val sy = cy + sin(angle * 2f) * (areaH * 0.16f)
            val facingRight = cos(angle) >= 0f
            if (recordTrail) pushTrailPoint(sx, sy + 7f * d, t)

            val coat = when (i) {
                0 -> 0xFF42A5F5.toInt()
                1 -> 0xFFEC5A78.toInt()
                else -> 0xFFEBA834.toInt()
            }
            drawMiniWinterBot(c, sx, sy, coat, 0xFFF4FAFF.toInt(), facingRight, leanDeg = if (facingRight) 8f else -8f, hasHockeyStick = false, energy = energy)

            // Warm golden sparkler wand tip held in skater's hand
            val wandX = sx + (if (facingRight) 9f else -9f) * d
            val wandY = sy - 7f * d
            fillPaint.color = withAlpha(0xFFD56B, (130 + energy * 80f).toInt().coerceIn(90, 235))
            c.drawCircle(wandX, wandY, (2.4f + sin(t * 9f + i) * 0.8f) * d, fillPaint)
            fillPaint.color = 0xFFFFFFFF.toInt()
            c.drawCircle(wandX, wandY, 1.1f * d, fillPaint)
        }
        if (recordTrail) lastTrailPushSec = t
    }

    private fun drawMiniWinterBot(
        c: Canvas,
        x: Float,
        y: Float,
        coatColor: Int,
        hatColor: Int,
        facingRight: Boolean,
        leanDeg: Float,
        hasHockeyStick: Boolean,
        energy: Float,
    ) {
        c.save()
        c.translate(x, y)
        c.rotate(leanDeg)

        // Ice shadow reflection beneath skates
        fillPaint.color = withAlpha(0x050C14, 140)
        workRect.set(-6.5f * d, 6.5f * d, 6.5f * d, 10f * d)
        c.drawOval(workRect, fillPaint)

        // Silver skate blades
        strokePaint.strokeWidth = 1.25f * d
        strokePaint.color = 0xFFD9F3FF.toInt()
        c.drawLine(-4.5f * d, 7.5f * d, -1f * d, 7.5f * d, strokePaint)
        c.drawLine(1f * d, 7.5f * d, 4.5f * d, 7.5f * d, strokePaint)

        // Cozy winter coat torso
        fillPaint.color = coatColor
        workRect.set(-4.5f * d, -3.5f * d, 4.5f * d, 5.5f * d)
        c.drawRoundRect(workRect, 2.5f * d, 2.5f * d, fillPaint)

        // Head + winter beanie/hood
        fillPaint.color = 0xFFFFDFC4.toInt()
        c.drawCircle(0f, -6.5f * d, 3.6f * d, fillPaint)
        fillPaint.color = hatColor
        workRect.set(-3.9f * d, -10.8f * d, 3.9f * d, -5.8f * d)
        c.drawArc(workRect, 180f, 180f, true, fillPaint)
        // Pom-pom on beanie
        c.drawCircle(0f, -11.0f * d, 1.4f * d, fillPaint)

        if (hasHockeyStick) {
            val dir = if (facingRight) 1f else -1f
            strokePaint.strokeWidth = 1.3f * d
            strokePaint.color = 0xFFE6C589.toInt()
            c.drawLine(dir * 2f * d, -1f * d, dir * 8.5f * d, 7.2f * d, strokePaint)
            c.drawLine(dir * 8.5f * d, 7.2f * d, dir * 11.5f * d, 6.8f * d, strokePaint)
        }
        c.restore()
    }

    private fun drawSnowfall(
        c: Canvas,
        wf: Float,
        areaTop: Float,
        areaH: Float,
        t: Float,
        energy: Float,
    ) {
        fillPaint.style = Paint.Style.FILL
        val count = 24
        for (i in 0 until count) {
            val seedX = pseudoRand(i * 19 + 5)
            val speed = 0.06f + pseudoRand(i * 31 + 11) * 0.06f + energy * 0.025f
            val prog = (pseudoRand(i * 43 + 7) + t * speed) % 1f
            val sx = seedX * wf + sin(t * 1.6f + i * 1.2f) * 8f * d
            val sy = areaTop + areaH * (0.04f + prog * 0.92f)
            val fade = sin(prog * PI.toFloat()).coerceIn(0.15f, 1f)
            val alpha = (fade * (120f + energy * 65f)).toInt().coerceIn(28, 225)
            val r = (1.1f + (i % 3) * 0.6f) * d
            fillPaint.color = withAlpha(if (i % 4 == 0) 0xA8EBFF else 0xF4FAFF, alpha)
            c.drawCircle(sx, sy, r, fillPaint)
        }
    }

    companion object {
        private const val MAX_TRAILS = 48
        private const val TRAIL_LIFE_SEC = 2.6f
        private const val ROLE_DURATION_SEC = 8.5f

        private fun pseudoRand(seed: Int): Float {
            val x = sin(seed * 12.9898f + 78.233f) * 43758.547f
            return (x - floor(x)).coerceIn(0f, 1f)
        }

        /** Compact Compose thumbnail artwork for the Frost Wonderland card in ThemePicker. */
        fun drawMiniPreview(scope: DrawScope) {
            val w = scope.size.width
            val h = scope.size.height
            if (w <= 1f || h <= 1f) return

            // Subtle icy aura
            scope.drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x5266E2FF), Color(0x181D5B88), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.55f),
                    radius = w * 0.56f,
                ),
                radius = w * 0.56f,
                center = Offset(w * 0.5f, h * 0.55f),
            )

            // Corner frost web spokes (top-right)
            for (r in 0 until 4) {
                val ang = r * 0.48f + 0.08f
                val ex = w - cos(ang) * (w * 0.24f)
                val ey = sin(ang) * (w * 0.24f)
                scope.drawLine(Color(0x99D8F2FF), Offset(w, 0f), Offset(ex, ey), strokeWidth = 1.1f)
            }

            // Curved skate track etched across the ice
            val track = ComposePath().apply {
                moveTo(w * 0.14f, h * 0.72f)
                quadraticBezierTo(w * 0.48f, h * 0.44f, w * 0.84f, h * 0.68f)
            }
            scope.drawPath(track, color = Color(0xBBE8F7FF), style = Stroke(width = 1.6f, cap = StrokeCap.Round))

            // Two mini winter skaters + glowing lantern camp dot
            scope.drawCircle(Color(0x70FFB300), radius = h * 0.18f, center = Offset(w * 0.50f, h * 0.60f))
            scope.drawCircle(Color(0xFFFFE58F), radius = 3.2f, center = Offset(w * 0.50f, h * 0.60f))

            // Left crimson skater & right cyan skater
            scope.drawCircle(Color(0xFFE25444), radius = 3.4f, center = Offset(w * 0.28f, h * 0.62f))
            scope.drawCircle(Color(0xFFFFE0C2), radius = 2.4f, center = Offset(w * 0.28f, h * 0.53f))
            scope.drawCircle(Color(0xFF56B8D6), radius = 3.4f, center = Offset(w * 0.72f, h * 0.60f))
            scope.drawCircle(Color(0xFFF4FAFF), radius = 2.4f, center = Offset(w * 0.72f, h * 0.51f))

            // Floating mini snow specks
            scope.drawCircle(Color(0xEEF4FAFF), radius = 1.8f, center = Offset(w * 0.20f, h * 0.24f))
            scope.drawCircle(Color(0xDDA8EBFF), radius = 1.6f, center = Offset(w * 0.62f, h * 0.22f))
            scope.drawCircle(Color(0xEEF4FAFF), radius = 1.5f, center = Offset(w * 0.40f, h * 0.34f))
        }
    }
}
