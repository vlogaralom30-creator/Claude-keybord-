package com.emokeys.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.hypot
import kotlin.math.min

/**
 * কিবোর্ডের press effects (ripple / glow / flash) + popup "pop" animation।
 *
 * নকশার নিয়ম — typing-এর accuracy ও speed অক্ষুণ্ণ রাখতে:
 *  • শুধু *overlay* আঁকে; key-র আকার, hit-test, touch handling, listener কিছুতেই হাত দেয় না।
 *  • effect শুরু হয় onFeedback()-এর পরে, key commit-এর পথে কোনো কাজ যোগ হয় না।
 *  • draw-এর সময় কোনো object তৈরি হয় না (পূর্বনির্ধারিত Paint/RectF, fixed slot array) → GC jank নেই।
 *  • effect ছোট (১৫০–২৮০ms), সর্বোচ্চ [MAX] টা একসাথে; শুধু সক্রিয় অংশের dirty rect invalidate।
 *  • PerfRecorder ধীর হলে নিজে বন্ধ হয়ে যায় (EffectsConfig.autoDisable)।
 */
class KeyEffects(private val d: Float) {

    enum class Kind {
        NONE,
        RIPPLE,
        GLOW,
        FLASH,
        STAR_SPARK,
        NEON_PULSE,
        CLOUD_POP,
        VICTORY_SPARK,
        EKUSHEY_PETAL,
        FIREWORK_BURST,
        BOISHAKH_ALPONA,
        EID_LANTERN,
        PUJA_DIYA,
        NOBANNO_FIREFLY,
        CHRONO_PRISM_2027,
        FROST_SHARD,
    }

    var kind: Kind = Kind.RIPPLE
    var level: Int = 1

    val active: Boolean get() = level > 0 && kind != Kind.NONE

    private val left = FloatArray(MAX)
    private val top = FloatArray(MAX)
    private val right = FloatArray(MAX)
    private val bottom = FloatArray(MAX)
    private val cx = FloatArray(MAX)
    private val cy = FloatArray(MAX)
    private val start = LongArray(MAX) // 0 = ফাঁকা slot
    private var lastPress = 0L

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val starPath = android.graphics.Path()

    private var hasDirty = false
    private var dl = 0f
    private var dt = 0f
    private var dr = 0f
    private var db = 0f

    fun onPress(l: Float, t: Float, r: Float, b: Float, x: Float, y: Float, now: Long) {
        if (level <= 0) return
        lastPress = now
        if (kind == Kind.NONE) return
        var slot = 0
        var oldest = Long.MAX_VALUE
        for (i in 0 until MAX) {
            if (start[i] == 0L) { slot = i; break }
            if (start[i] < oldest) { oldest = start[i]; slot = i }
        }
        left[slot] = l; top[slot] = t; right[slot] = r; bottom[slot] = b
        cx[slot] = x; cy[slot] = y
        start[slot] = now
    }

    /** true = এখনও animation চলছে (পরের frame চাই)। */
    fun draw(c: Canvas, now: Long, color: Int, radius: Float): Boolean {
        hasDirty = false
        if (!active) return false
        val dur = durationFor(level)
        val alphaMax = alphaFor(level)
        var any = false
        var l = Float.MAX_VALUE
        var t = Float.MAX_VALUE
        var r = -Float.MAX_VALUE
        var b = -Float.MAX_VALUE
        for (i in 0 until MAX) {
            val s = start[i]
            if (s == 0L) continue
            val p = progress(now, s, dur)
            if (p >= 1f) { start[i] = 0L; continue }
            any = true
            val e = easeOut(p)
            val a = (alphaMax * (1f - p)).toInt().coerceIn(0, 255)
            paint.color = (color and 0x00FFFFFF) or (a shl 24)
            when (kind) {
                Kind.RIPPLE -> {
                    paint.style = Paint.Style.FILL
                    rect.set(left[i], top[i], right[i], bottom[i])
                    val maxR = min(hypot(rect.width(), rect.height()) * 0.75f, 90f * d)
                    c.save()
                    c.clipRect(rect)
                    c.drawCircle(cx[i], cy[i], maxR * e, paint)
                    c.restore()
                }
                Kind.GLOW -> {
                    val g = 2f * d * e
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = (1.2f + 1.8f * (1f - p)) * d
                    rect.set(left[i] - g, top[i] - g, right[i] + g, bottom[i] + g)
                    c.drawRoundRect(rect, radius + g, radius + g, paint)
                }
                Kind.FLASH -> {
                    paint.style = Paint.Style.FILL
                    rect.set(left[i], top[i], right[i], bottom[i])
                    c.drawRoundRect(rect, radius, radius, paint)
                }
                Kind.STAR_SPARK -> {
                    // Expanding soft ripple + 4-point mini star gleam inside key
                    paint.style = Paint.Style.FILL
                    rect.set(left[i], top[i], right[i], bottom[i])
                    val maxR = min(hypot(rect.width(), rect.height()) * 0.65f, 76f * d)
                    c.save()
                    c.clipRect(rect)
                    c.drawCircle(cx[i], cy[i], maxR * e, paint)
                    val sr = (4.5f + 7.5f * e) * d
                    val sa = ((alphaMax * 1.45f) * (1f - p)).toInt().coerceIn(0, 255)
                    paint.color = (0x00FFFFFF and color) or (sa shl 24)
                    val sx = cx[i]
                    val sy = cy[i] - 5f * d * e
                    starPath.rewind()
                    starPath.moveTo(sx, sy - sr)
                    starPath.lineTo(sx + sr * 0.28f, sy - sr * 0.28f)
                    starPath.lineTo(sx + sr, sy)
                    starPath.lineTo(sx + sr * 0.28f, sy + sr * 0.28f)
                    starPath.lineTo(sx, sy + sr)
                    starPath.lineTo(sx - sr * 0.28f, sy + sr * 0.28f)
                    starPath.lineTo(sx - sr, sy)
                    starPath.lineTo(sx - sr * 0.28f, sy - sr * 0.28f)
                    starPath.close()
                    c.drawPath(starPath, paint)
                    c.restore()
                }
                Kind.NEON_PULSE -> {
                    // Futuristic double holographic key ring + top scan glint
                    val g = 2.6f * d * e
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = (1.5f + 1.9f * (1f - p)) * d
                    rect.set(left[i] - g, top[i] - g, right[i] + g, bottom[i] + g)
                    c.drawRoundRect(rect, radius + g, radius + g, paint)
                    paint.style = Paint.Style.FILL
                    paint.color = (color and 0x00FFFFFF) or ((a * 0.45f).toInt().coerceIn(0, 120) shl 24)
                    rect.set(left[i], top[i], right[i], top[i] + (bottom[i] - top[i]) * (0.28f + 0.45f * e))
                    c.drawRoundRect(rect, radius, radius, paint)
                }
                Kind.CLOUD_POP -> {
                    // Airy soft double puff bubble bloom
                    paint.style = Paint.Style.FILL
                    rect.set(left[i], top[i], right[i], bottom[i])
                    val puffR = min(hypot(rect.width(), rect.height()) * 0.56f, 64f * d) * (0.35f + 0.65f * e)
                    paint.color = (color and 0x00FFFFFF) or ((a * 0.85f).toInt().coerceIn(0, 180) shl 24)
                    c.drawCircle(cx[i], cy[i], puffR, paint)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1.4f * d
                    paint.color = 0x00FFFFFF or ((a * 0.9f).toInt().coerceIn(0, 210) shl 24)
                    c.drawCircle(cx[i], cy[i], puffR * 1.05f, paint)
                }
                Kind.VICTORY_SPARK -> {
                    // Bangladesh 16 Dec dual crimson (#F42A41) & emerald (#1FE08A) spark bursts
                    val crimson = 0x00F42A41
                    val emerald = 0x001FE08A
                    val primaryCol = if (i % 2 == 0) crimson else emerald
                    val secondaryCol = if (i % 2 == 0) emerald else crimson

                    rect.set(left[i], top[i], right[i], bottom[i])
                    val maxR = min(hypot(rect.width(), rect.height()) * 0.72f, 84f * d)
                    c.save()
                    c.clipRect(rect)
                    paint.style = Paint.Style.FILL
                    paint.color = primaryCol or ((a * 0.78f).toInt().coerceIn(0, 190) shl 24)
                    c.drawCircle(cx[i], cy[i], maxR * e, paint)
                    c.restore()

                    val g = 2.4f * d * e
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = (1.3f + 1.5f * (1f - p)) * d
                    paint.color = secondaryCol or ((a * 1.2f).toInt().coerceIn(0, 230) shl 24)
                    rect.set(left[i] - g, top[i] - g, right[i] + g, bottom[i] + g)
                    c.drawRoundRect(rect, radius + g, radius + g, paint)

                    // Rising crimson & emerald twin 4-point Victory sparks
                    paint.style = Paint.Style.FILL
                    val sparkA = ((alphaMax * 1.55f) * (1f - p)).toInt().coerceIn(0, 255)
                    val sr1 = (4.2f + 6.8f * e) * d
                    val sx1 = cx[i] - 5.5f * d * e
                    val sy1 = cy[i] - 11f * d * e
                    paint.color = crimson or (sparkA shl 24)
                    drawFourPointStar(c, sx1, sy1, sr1, paint)

                    val sr2 = (3.4f + 5.6f * e) * d
                    val sx2 = cx[i] + 6.5f * d * e
                    val sy2 = cy[i] - 8f * d * e
                    paint.color = emerald or (sparkA shl 24)
                    drawFourPointStar(c, sx2, sy2, sr2, paint)

                    paint.color = 0x00FFFFFF or ((sparkA * 0.85f).toInt().coerceIn(0, 235) shl 24)
                    c.drawCircle(cx[i], cy[i] - 14f * d * e, 1.6f * d * (1f - p * 0.5f), paint)
                }
                Kind.EKUSHEY_PETAL -> {
                    // Amar Ekushey 21 Feb: chalk-white & blood-crimson flower wreath bloom
                    val crimson = 0x00E53935
                    val pearl = 0x00F5F7FA
                    rect.set(left[i], top[i], right[i], bottom[i])
                    val maxR = min(hypot(rect.width(), rect.height()) * 0.68f, 78f * d)
                    c.save()
                    c.clipRect(rect)
                    paint.style = Paint.Style.FILL
                    paint.color = crimson or ((a * 0.65f).toInt().coerceIn(0, 175) shl 24)
                    c.drawCircle(cx[i], cy[i], maxR * e, paint)
                    c.restore()

                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1.4f * d
                    paint.color = pearl or ((a * 1.15f).toInt().coerceIn(0, 220) shl 24)
                    val g = 2.0f * d * e
                    rect.set(left[i] - g, top[i] - g, right[i] + g, bottom[i] + g)
                    c.drawRoundRect(rect, radius + g, radius + g, paint)

                    // Twin floating white & crimson tribute petals
                    paint.style = Paint.Style.FILL
                    val petalA = ((alphaMax * 1.45f) * (1f - p)).toInt().coerceIn(0, 245)
                    paint.color = pearl or (petalA shl 24)
                    c.drawCircle(cx[i] - 7f * d * e, cy[i] - 12f * d * e, 3.1f * d * (1f - p * 0.35f), paint)
                    paint.color = crimson or (petalA shl 24)
                    c.drawCircle(cx[i] + 6.5f * d * e, cy[i] - 9f * d * e, 2.7f * d * (1f - p * 0.35f), paint)
                }
                Kind.FIREWORK_BURST -> {
                    // 26 March Independence Day multi-color firework burst trails
                    val gold = 0x00FFD54F
                    val crimson = 0x00F42A41
                    val emerald = 0x001FE08A
                    paint.style = Paint.Style.STROKE
                    val rayA = ((alphaMax * 1.5f) * (1f - p)).toInt().coerceIn(0, 250)
                    paint.strokeWidth = (1.6f * (1f - p * 0.4f)) * d
                    val burstR = (10f + 22f * e) * d
                    val innerR = 4f * d * e
                    for (ray in 0 until 6) {
                        val ang = (ray * 60.0 + i * 25.0) * (Math.PI / 180.0)
                        val cosA = kotlin.math.cos(ang).toFloat()
                        val sinA = kotlin.math.sin(ang).toFloat()
                        paint.color = when (ray % 3) {
                            0 -> crimson
                            1 -> emerald
                            else -> gold
                        } or (rayA shl 24)
                        c.drawLine(
                            cx[i] + cosA * innerR,
                            cy[i] + sinA * innerR,
                            cx[i] + cosA * burstR,
                            cy[i] + sinA * burstR,
                            paint,
                        )
                    }
                    paint.style = Paint.Style.FILL
                    paint.color = gold or ((a * 0.9f).toInt().coerceIn(0, 210) shl 24)
                    c.drawCircle(cx[i], cy[i], 4.5f * d * (1f - p), paint)
                }
                Kind.BOISHAKH_ALPONA -> {
                    // Pohela Boishakh: marigold-crimson concentric alpona bloom + sparks
                    val vermilion = 0x00FF3D3D
                    val marigold = 0x00FFB300
                    val cream = 0x00FFF8EE
                    val g = 2.6f * d * e
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = (1.6f + 1.4f * (1f - p)) * d
                    paint.color = marigold or ((a * 1.35f).toInt().coerceIn(0, 240) shl 24)
                    rect.set(left[i] - g, top[i] - g, right[i] + g, bottom[i] + g)
                    c.drawRoundRect(rect, radius + g, radius + g, paint)

                    paint.style = Paint.Style.FILL
                    val spA = ((alphaMax * 1.5f) * (1f - p)).toInt().coerceIn(0, 250)
                    paint.color = vermilion or ((spA * 0.55f).toInt().coerceIn(0, 165) shl 24)
                    c.drawCircle(cx[i], cy[i], 14f * d * e, paint)

                    paint.color = cream or (spA shl 24)
                    drawFourPointStar(c, cx[i], cy[i] - 9f * d * e, (4.5f + 6f * e) * d, paint)
                    paint.color = marigold or (spA shl 24)
                    drawFourPointStar(c, cx[i] + 7f * d * e, cy[i] - 5f * d * e, (3.2f + 4.5f * e) * d, paint)
                }
                Kind.EID_LANTERN -> {
                    // Eid Mubarak: celestial golden lantern aura + emerald & gold Eid stars
                    val gold = 0x00FFD54F
                    val emerald = 0x0026E59F
                    paint.style = Paint.Style.FILL
                    rect.set(left[i], top[i], right[i], bottom[i])
                    val maxR = min(hypot(rect.width(), rect.height()) * 0.7f, 80f * d)
                    c.save()
                    c.clipRect(rect)
                    paint.color = gold or ((a * 0.68f).toInt().coerceIn(0, 185) shl 24)
                    c.drawCircle(cx[i], cy[i], maxR * e, paint)
                    c.restore()

                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1.4f * d
                    paint.color = gold or ((a * 1.3f).toInt().coerceIn(0, 235) shl 24)
                    val g = 2.2f * d * e
                    rect.set(left[i] - g, top[i] - g, right[i] + g, bottom[i] + g)
                    c.drawRoundRect(rect, radius + g, radius + g, paint)

                    paint.style = Paint.Style.FILL
                    val starA = ((alphaMax * 1.5f) * (1f - p)).toInt().coerceIn(0, 255)
                    paint.color = gold or (starA shl 24)
                    drawFourPointStar(c, cx[i] - 5f * d * e, cy[i] - 11f * d * e, (4.6f + 6.4f * e) * d, paint)
                    paint.color = emerald or (starA shl 24)
                    drawFourPointStar(c, cx[i] + 6f * d * e, cy[i] - 8f * d * e, (3.2f + 4.8f * e) * d, paint)
                }
                Kind.PUJA_DIYA -> {
                    // Sharodiyo Puja: warm diya saffron-crimson flame & white shiuli petals
                    val sindoor = 0x00FF3B30
                    val diyaGold = 0x00FFC107
                    val shiuliWhite = 0x00FFFDF7
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1.6f * d
                    paint.color = diyaGold or ((a * 1.35f).toInt().coerceIn(0, 240) shl 24)
                    val g = 2.4f * d * e
                    rect.set(left[i] - g, top[i] - g, right[i] + g, bottom[i] + g)
                    c.drawRoundRect(rect, radius + g, radius + g, paint)

                    paint.style = Paint.Style.FILL
                    val spA = ((alphaMax * 1.55f) * (1f - p)).toInt().coerceIn(0, 255)
                    paint.color = sindoor or ((spA * 0.65f).toInt().coerceIn(0, 185) shl 24)
                    c.drawCircle(cx[i], cy[i], 13f * d * e, paint)

                    paint.color = shiuliWhite or (spA shl 24)
                    drawFourPointStar(c, cx[i], cy[i] - 11f * d * e, (4.5f + 6.5f * e) * d, paint)
                    paint.color = diyaGold or (spA shl 24)
                    c.drawCircle(cx[i] + 6.5f * d * e, cy[i] - 8f * d * e, 2.2f * d * (1f - p * 0.4f), paint)
                }
                Kind.NOBANNO_FIREFLY -> {
                    // Nobanno harvest: golden amber & soft emerald firefly orbs
                    val harvestGold = 0x00FFE57F
                    val paddyGreen = 0x0080E27E
                    paint.style = Paint.Style.FILL
                    rect.set(left[i], top[i], right[i], bottom[i])
                    val maxR = min(hypot(rect.width(), rect.height()) * 0.68f, 76f * d)
                    c.save()
                    c.clipRect(rect)
                    paint.color = harvestGold or ((a * 0.6f).toInt().coerceIn(0, 175) shl 24)
                    c.drawCircle(cx[i], cy[i], maxR * e, paint)
                    c.restore()

                    val orbA = ((alphaMax * 1.5f) * (1f - p)).toInt().coerceIn(0, 250)
                    paint.color = harvestGold or (orbA shl 24)
                    c.drawCircle(cx[i] - 6f * d * e, cy[i] - 12f * d * e, 3.2f * d * (1f - p * 0.3f), paint)
                    paint.color = paddyGreen or (orbA shl 24)
                    c.drawCircle(cx[i] + 6f * d * e, cy[i] - 9f * d * e, 2.8f * d * (1f - p * 0.3f), paint)
                }
                Kind.CHRONO_PRISM_2027 -> {
                    // 2027 HyperNova: chromatic prism wave + rotating quantum hexagon + orbital twin sparks
                    val cyan = 0x0000F0FF
                    val gold = 0x00FFD86B
                    val magenta = 0x00FF3BA7
                    val coreWhite = 0x00F4FAFF

                    rect.set(left[i], top[i], right[i], bottom[i])
                    val keyW = rect.width()
                    val keyH = rect.height()
                    val maxR = min(hypot(keyW, keyH) * 0.78f, 88f * d)

                    // 1. Clipped inside-key tri-chromatic diagonal sweep + quantum bloom
                    c.save()
                    c.clipRect(rect)
                    paint.style = Paint.Style.FILL
                    paint.color = cyan or ((a * 0.72f).toInt().coerceIn(0, 185) shl 24)
                    c.drawCircle(cx[i], cy[i], maxR * e, paint)

                    val sweepX = left[i] + (keyW + 24f * d) * e - 12f * d
                    paint.color = gold or ((a * 0.55f).toInt().coerceIn(0, 150) shl 24)
                    c.drawCircle(sweepX, top[i] + keyH * 0.35f, keyH * 0.45f, paint)
                    c.restore()

                    // 2. Expanding dual-chroma outer rim (Cyan -> Gold)
                    val g = 2.8f * d * e
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = (1.55f + 1.45f * (1f - p)) * d
                    paint.color = (if (i % 2 == 0) cyan else gold) or ((a * 1.35f).toInt().coerceIn(0, 240) shl 24)
                    rect.set(left[i] - g, top[i] - g, right[i] + g, bottom[i] + g)
                    c.drawRoundRect(rect, radius + g, radius + g, paint)

                    // 3. Rotating Quantum Hexagon around touch origin
                    val hexR = (8f + 15f * e) * d
                    val rotRad = (e * 1.15f + i * 0.45f).toDouble()
                    starPath.rewind()
                    for (v in 0 until 6) {
                        val ang = rotRad + v * (Math.PI / 3.0)
                        val vx = cx[i] + kotlin.math.cos(ang).toFloat() * hexR
                        val vy = cy[i] + kotlin.math.sin(ang).toFloat() * hexR
                        if (v == 0) starPath.moveTo(vx, vy) else starPath.lineTo(vx, vy)
                    }
                    starPath.close()
                    val hexA = ((alphaMax * 1.45f) * (1f - p)).toInt().coerceIn(0, 245)
                    paint.strokeWidth = 1.25f * d
                    paint.color = magenta or (hexA shl 24)
                    c.drawPath(starPath, paint)

                    // 4. Rising holographic prism stars & core flash
                    paint.style = Paint.Style.FILL
                    val sparkA = ((alphaMax * 1.6f) * (1f - p)).toInt().coerceIn(0, 255)
                    paint.color = gold or (sparkA shl 24)
                    drawFourPointStar(c, cx[i] - 6.5f * d * e, cy[i] - 12.5f * d * e, (4.2f + 6.5f * e) * d, paint)

                    paint.color = cyan or (sparkA shl 24)
                    drawFourPointStar(c, cx[i] + 7.5f * d * e, cy[i] - 9.0f * d * e, (3.4f + 5.2f * e) * d, paint)

                    paint.color = coreWhite or ((sparkA * 0.9f).toInt().coerceIn(0, 240) shl 24)
                    c.drawCircle(cx[i], cy[i] - 15f * d * e, 1.8f * d * (1f - p * 0.4f), paint)
                }
                Kind.FROST_SHARD -> {
                    // Frost Wonderland: icy key bloom + hexagonal snowflake crystal + snow puffs
                    val iceCyan = 0x008AE6FF
                    val snowWhite = 0x00F4FAFF
                    val frostMint = 0x00BDF4FF

                    rect.set(left[i], top[i], right[i], bottom[i])
                    val maxR = min(hypot(rect.width(), rect.height()) * 0.72f, 82f * d)
                    c.save()
                    c.clipRect(rect)
                    paint.style = Paint.Style.FILL
                    paint.color = iceCyan or ((a * 0.74f).toInt().coerceIn(0, 185) shl 24)
                    c.drawCircle(cx[i], cy[i], maxR * e, paint)
                    c.restore()

                    // Frosted crystal rim glow
                    val g = 2.4f * d * e
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = (1.45f + 1.3f * (1f - p)) * d
                    paint.color = snowWhite or ((a * 1.35f).toInt().coerceIn(0, 240) shl 24)
                    rect.set(left[i] - g, top[i] - g, right[i] + g, bottom[i] + g)
                    c.drawRoundRect(rect, radius + g, radius + g, paint)

                    // Rising 6-branch snow crystal + snow puff droplets
                    val crystalX = cx[i]
                    val crystalY = cy[i] - 11f * d * e
                    val armR = (4.8f + 5.6f * e) * d
                    val crystA = ((alphaMax * 1.55f) * (1f - p)).toInt().coerceIn(0, 250)
                    paint.color = snowWhite or (crystA shl 24)
                    paint.strokeWidth = 1.25f * d
                    for (branch in 0 until 3) {
                        val ang = branch * (Math.PI / 3.0) + e * 0.45
                        val dx = kotlin.math.cos(ang).toFloat() * armR
                        val dy = kotlin.math.sin(ang).toFloat() * armR
                        c.drawLine(crystalX - dx, crystalY - dy, crystalX + dx, crystalY + dy, paint)
                    }

                    paint.style = Paint.Style.FILL
                    paint.color = frostMint or (crystA shl 24)
                    c.drawCircle(cx[i] - 6.5f * d * e, cy[i] - 7f * d * e, 2.5f * d * (1f - p * 0.3f), paint)
                    paint.color = snowWhite or (crystA shl 24)
                    c.drawCircle(cx[i] + 7.2f * d * e, cy[i] - 9f * d * e, 2.2f * d * (1f - p * 0.3f), paint)
                }
                Kind.NONE -> {}
            }
            if (left[i] < l) l = left[i]
            if (top[i] < t) t = top[i]
            if (right[i] > r) r = right[i]
            if (bottom[i] > b) b = bottom[i]
        }
        if (any) {
            val padX = 24f * d
            val padY = 6f * d
            dl = l - padX; dt = t - 64f * d; dr = r + padX; db = b + padY // উপরে popup-এর জায়গাও
            hasDirty = true
        }
        return any
    }

    fun includeDirty(l: Float, t: Float, r: Float, b: Float) {
        if (!hasDirty) return
        if (l < dl) dl = l
        if (t < dt) dt = t
        if (r > dr) dr = r
        if (b > db) db = b
    }

    fun scheduleNext(v: View) {
        if (hasDirty) {
            v.postInvalidateOnAnimation(dl.toInt().coerceAtLeast(0), dt.toInt().coerceAtLeast(0), dr.toInt() + 1, db.toInt() + 1)
        } else {
            v.postInvalidateOnAnimation()
        }
    }

    // ---- popup "pop" (key-র উপরের bubble ৮৮% → ১০০%, ~৭০ms) ----
    fun popupScale(now: Long): Float {
        if (level <= 0 || lastPress == 0L) return 1f
        return 0.88f + 0.12f * easeOut(progress(now, lastPress, POPUP_MS))
    }

    fun popupAnimating(now: Long): Boolean = level > 0 && lastPress != 0L && now - lastPress < POPUP_MS

    fun clear() {
        for (i in 0 until MAX) start[i] = 0L
        lastPress = 0L
    }

    private fun drawFourPointStar(c: Canvas, sx: Float, sy: Float, sr: Float, p: Paint) {
        starPath.rewind()
        starPath.moveTo(sx, sy - sr)
        starPath.lineTo(sx + sr * 0.28f, sy - sr * 0.28f)
        starPath.lineTo(sx + sr, sy)
        starPath.lineTo(sx + sr * 0.28f, sy + sr * 0.28f)
        starPath.lineTo(sx, sy + sr)
        starPath.lineTo(sx - sr * 0.28f, sy + sr * 0.28f)
        starPath.lineTo(sx - sr, sy)
        starPath.lineTo(sx - sr * 0.28f, sy - sr * 0.28f)
        starPath.close()
        c.drawPath(starPath, p)
    }

    companion object {
        const val MAX = 6
        const val POPUP_MS = 70

        fun progress(now: Long, start: Long, durMs: Int): Float =
            ((now - start).toFloat() / durMs).coerceIn(0f, 1f)

        fun easeOut(p: Float): Float = 1f - (1f - p) * (1f - p)

        fun durationFor(level: Int): Int = when (level) {
            1 -> 150
            2 -> 210
            else -> 280
        }

        fun alphaFor(level: Int): Int = when (level) {
            1 -> 70
            2 -> 110
            else -> 150
        }

        /** theme-এ `effect` দেওয়া থাকলে সেটা, নইলে style দেখে। */
        fun kindFor(theme: KeyboardTheme): Kind = theme.effect ?: when (theme.style) {
            KeyStyle.NEON -> Kind.GLOW
            KeyStyle.PIXEL, KeyStyle.BLOCK -> Kind.FLASH
            else -> Kind.RIPPLE
        }
    }
}
