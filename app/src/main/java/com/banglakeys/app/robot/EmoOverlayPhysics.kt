package com.banglakeys.app.robot

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * ওভারলে EMO-এর ফোনের স্ক্রিনে "বন্দি" থাকা, দেয়ালে ধাক্কা খাওয়া (wall bounce),
 * ভিডিও কর্নার পার্কিং এবং পোকে-ড্যাশ বনাম হোল্ড-ড্র্যাগ বিশুদ্ধ ফিজিক্স ইঞ্জিন (JVM-টেস্টযোগ্য)।
 */
object EmoOverlayPhysics {

    enum class TouchClassification {
        UNDECIDED,
        POKE_DASH,
        HOLD_DRAG,
    }

    data class PlayfieldBounds(
        val minX: Float,
        val maxX: Float,
        val minY: Float,
        val maxY: Float,
    ) {
        val width: Float get() = (maxX - minX).coerceAtLeast(1f)
        val height: Float get() = (maxY - minY).coerceAtLeast(1f)
        val centerX: Float get() = (minX + maxX) * 0.5f
        val centerY: Float get() = (minY + maxY) * 0.5f
    }

    data class BounceStepResult(
        val posX: Float,
        val posY: Float,
        val velX: Float,
        val velY: Float,
        val targetX: Float,
        val targetY: Float,
        val hitWallX: Int, // -1 left, +1 right, 0 none
        val hitWallY: Int, // -1 top, +1 bottom, 0 none
    )

    const val HOLD_THRESHOLD_MS = 210L

    /**
     * ফোনের প্রকৃত স্ক্রিন, স্ট্যাটাস বার, নেভ বার এবং খোলা কিবোর্ডের অবস্থান অনুযায়ী
     * EMO-এর নিরাপদ চলাফেরার সীমানা হিসাব করে।
     */
    fun computeBounds(
        screenW: Int,
        screenH: Int,
        avatarPx: Int,
        statusInsetPx: Int,
        navInsetPx: Int,
        imeVisible: Boolean,
        imeTopY: Int,
        marginPx: Float,
    ): PlayfieldBounds {
        val safeAvatar = avatarPx.coerceAtLeast(48)
        val minX = marginPx.coerceAtLeast(0f)
        val maxX = (screenW - safeAvatar - marginPx).coerceAtLeast(minX + 8f)

        val safeTop = statusInsetPx.coerceAtLeast(0) + marginPx
        val navBottom = (screenH - navInsetPx.coerceAtLeast(0)).coerceAtLeast(safeAvatar)
        val effectiveBottom = if (imeVisible && imeTopY > statusInsetPx + safeAvatar + marginPx * 2f) {
            min(navBottom.toFloat(), imeTopY.toFloat())
        } else {
            navBottom.toFloat()
        }
        val maxY = (effectiveBottom - safeAvatar - marginPx).coerceAtLeast(safeTop + 8f)
        return PlayfieldBounds(
            minX = minX,
            maxX = maxX,
            minY = safeTop,
            maxY = maxY,
        )
    }

    /**
     * ভিডিও বা কল চলাকালীন স্ক্রিনের কোন কোণায় EMO শান্তভাবে সরে বসবে তা নির্ণয় করে।
     * টপ-লেফট নিরাপদ কোণা পছন্দ করা হয় যেন নিচের ভিডিও সিক-বার, সাবটাইটেল ও ডানের বাটন ফাঁকা থাকে।
     */
    fun computeParkCorner(bounds: PlayfieldBounds): Pair<Float, Float> {
        val parkX = bounds.minX
        val parkY = bounds.minY
        return parkX to parkY
    }

    /**
     * এক ফ্রেমে EMO-এর অবস্থান ও দেয়ালে ধাক্কা খেয়ে উল্টো দিকে ফিরে আসার (elastic wall bounce) হিসাব করে।
     */
    fun stepBouncePhysics(
        posX: Float,
        posY: Float,
        velX: Float,
        velY: Float,
        targetX: Float,
        targetY: Float,
        cruiseSpeedPx: Float,
        dtSec: Float,
        bounds: PlayfieldBounds,
        dampingPerFrame: Float = 0.92f,
        restitution: Float = 0.78f,
        minBouncePushPx: Float = 140f,
    ): BounceStepResult {
        var nx = posX
        var ny = posY
        var nvx = velX
        var nvy = velY
        var ntx = targetX
        var nty = targetY

        val dx = targetX - nx
        val dy = targetY - ny
        val dist = hypot(dx, dy)
        val extraFast = hypot(nvx, nvy) > cruiseSpeedPx * 1.15f
        if (dist > 6f && !extraFast) {
            val step = min(dist, cruiseSpeedPx * dtSec)
            nx += (dx / dist) * step
            ny += (dy / dist) * step
        }

        if (abs(nvx) > 1.5f || abs(nvy) > 1.5f) {
            nx += nvx * dtSec
            ny += nvy * dtSec
            nvx *= dampingPerFrame
            nvy *= dampingPerFrame
        }

        var hitX = 0
        var hitY = 0

        if (nx <= bounds.minX) {
            nx = bounds.minX
            if (nvx < -4f || targetX <= bounds.minX + 6f) {
                hitX = -1
            }
            nvx = kotlin.math.max(abs(nvx) * restitution, if (hitX != 0) minBouncePushPx else 0f)
            ntx = bounds.minX + bounds.width * 0.42f
        } else if (nx >= bounds.maxX) {
            nx = bounds.maxX
            if (nvx > 4f || targetX >= bounds.maxX - 6f) {
                hitX = 1
            }
            nvx = -kotlin.math.max(abs(nvx) * restitution, if (hitX != 0) minBouncePushPx else 0f)
            ntx = bounds.minX + bounds.width * 0.58f
        }

        if (ny <= bounds.minY) {
            ny = bounds.minY
            if (nvy < -4f || targetY <= bounds.minY + 6f) {
                hitY = -1
            }
            nvy = kotlin.math.max(abs(nvy) * restitution, if (hitY != 0) minBouncePushPx else 0f)
            nty = bounds.minY + bounds.height * 0.40f
        } else if (ny >= bounds.maxY) {
            ny = bounds.maxY
            if (nvy > 4f || targetY >= bounds.maxY - 6f) {
                hitY = 1
            }
            nvy = -kotlin.math.max(abs(nvy) * restitution, if (hitY != 0) minBouncePushPx else 0f)
            nty = bounds.minY + bounds.height * 0.60f
        }

        return BounceStepResult(
            posX = nx.coerceIn(bounds.minX, bounds.maxX),
            posY = ny.coerceIn(bounds.minY, bounds.maxY),
            velX = nvx,
            velY = nvy,
            targetX = ntx.coerceIn(bounds.minX, bounds.maxX),
            targetY = nty.coerceIn(bounds.minY, bounds.maxY),
            hitWallX = hitX,
            hitWallY = hitY,
        )
    }

    /**
     * আঙুল দিয়ে ধরতে গেলে বা খোঁচা দিলে আঙুলের বিপরীত দিকে দৌড়ে পালানোর বেগ ও গন্তব্য বের করে।
     */
    fun computeEscapeVelocity(
        emoCenterX: Float,
        emoCenterY: Float,
        touchRawX: Float,
        touchRawY: Float,
        bounds: PlayfieldBounds,
        dashSpeedPx: Float,
        dodgeAngleRad: Float = 0.34f,
    ): Pair<Float, Float> {
        var dx = emoCenterX - touchRawX
        var dy = emoCenterY - touchRawY
        val dist = hypot(dx, dy)
        if (dist < 10f) {
            // Aim toward open center of phone screen when poked dead-center
            dx = bounds.centerX - emoCenterX
            dy = bounds.centerY - emoCenterY
            val cDist = hypot(dx, dy)
            if (cDist < 10f) {
                dx = 0.8f
                dy = -0.6f
            } else {
                dx /= cDist
                dy /= cDist
            }
        } else {
            dx /= dist
            dy /= dist
        }

        // Prevent pushing directly into a touching wall: reflect outward first
        val nearLeft = emoCenterX <= bounds.minX + 42f
        val nearRight = emoCenterX >= bounds.maxX + 42f
        if (nearLeft && dx < 0f) dx = abs(dx)
        if (nearRight && dx > 0f) dx = -abs(dx)

        // Slight playful zigzag dodge rotation
        val cosA = cos(dodgeAngleRad)
        val sinA = sin(dodgeAngleRad)
        val rotX = dx * cosA - dy * sinA
        val rotY = dx * sinA + dy * cosA
        val norm = hypot(rotX, rotY).coerceAtLeast(0.001f)
        return ((rotX / norm) * dashSpeedPx) to ((rotY / norm) * dashSpeedPx)
    }

    /**
     * ইউজারের টাচ আচরণ থেকে Poke-Escape নাকি Steady-Hold Drag হবে তা শ্রেণিবিন্যাস করে।
     */
    fun classifyTouchMoveOrRelease(
        elapsedSinceDownMs: Long,
        movedDistPx: Float,
        moveSlopPx: Float,
        isReleased: Boolean,
        alreadyHoldLocked: Boolean,
    ): TouchClassification {
        if (alreadyHoldLocked) return TouchClassification.HOLD_DRAG
        val quickSwipeThreshold = moveSlopPx * 1.35f
        if (!isReleased) {
            if (elapsedSinceDownMs < HOLD_THRESHOLD_MS && movedDistPx > quickSwipeThreshold) {
                return TouchClassification.POKE_DASH
            }
            if (elapsedSinceDownMs >= HOLD_THRESHOLD_MS) {
                return TouchClassification.HOLD_DRAG
            }
            return TouchClassification.UNDECIDED
        }
        return if (elapsedSinceDownMs < HOLD_THRESHOLD_MS) {
            TouchClassification.POKE_DASH
        } else {
            TouchClassification.HOLD_DRAG
        }
    }

    fun pickAwayTarget(
        posX: Float,
        posY: Float,
        bounds: PlayfieldBounds,
        preferOppositeSide: Boolean = true,
    ): Pair<Float, Float> {
        val nx = if (preferOppositeSide) {
            if (posX < bounds.centerX) bounds.maxX - bounds.width * 0.14f else bounds.minX + bounds.width * 0.14f
        } else {
            bounds.centerX
        }
        val ny = if (preferOppositeSide) {
            if (posY < bounds.centerY) bounds.maxY - bounds.height * 0.18f else bounds.minY + bounds.height * 0.18f
        } else {
            bounds.centerY
        }
        return nx.coerceIn(bounds.minX, bounds.maxX) to ny.coerceIn(bounds.minY, bounds.maxY)
    }
}
