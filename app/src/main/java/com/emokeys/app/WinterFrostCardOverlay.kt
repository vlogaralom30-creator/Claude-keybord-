package com.emokeys.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/**
 * Lightweight Compose frosted-glass overlay applied to featured app cards when
 * [Themes.WINTER_FROST_ID] is active:
 *  - Icy perimeter frost sheen & inner highlight rim
 *  - Branching corner frost cobwebs in top-right and bottom-left corners
 *  - Gently tumbling snowflakes and a miniature skater gliding across the card bottom
 */
@Composable
fun WinterFrostCardOverlay(
    modifier: Modifier = Modifier,
    darkCard: Boolean = false,
    cornerRadius: Dp = 20.dp,
) {
    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(40L)
            phase = (phase + 0.04f) % 120f
        }
    }

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .testTag("winter_frost_card_overlay"),
    ) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        val frostTint = if (darkCard) Color(0x229FE8FF) else Color(0x2856B4E8)
        val webColor = if (darkCard) Color(0x88E8F7FF) else Color(0x884292C6)
        val rimColor = if (darkCard) Color(0x99C8F0FF) else Color(0x9980C7EE)
        val snowColor = if (darkCard) Color(0xD8F4FAFF) else Color(0xCCF2F9FF)

        // Subtle frosted corner wash
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(frostTint, Color.Transparent),
                center = Offset(w, 0f),
                radius = min(w, h) * 0.85f,
            ),
            size = Size(w, h),
        )

        // Frosted inner glass perimeter stroke
        val rPx = cornerRadius.toPx()
        drawRoundRect(
            color = rimColor,
            topLeft = Offset(0.5f, 0.5f),
            size = Size((w - 1f).coerceAtLeast(1f), (h - 1f).coerceAtLeast(1f)),
            cornerRadius = CornerRadius(rPx, rPx),
            style = Stroke(width = 1.4.dp.toPx()),
        )

        // Branching corner frost web (top-right)
        val webSize = min(w * 0.20f, 58.dp.toPx())
        val rays = 5
        for (i in 0 until rays) {
            val ang = (i / (rays - 1).toFloat()) * (PI.toFloat() * 0.46f) + 0.04f
            drawLine(
                color = webColor,
                start = Offset(w, 0f),
                end = Offset(w - cos(ang) * webSize, sin(ang) * webSize),
                strokeWidth = 0.9.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        for (ring in 1..3) {
            val rr = webSize * (ring * 0.28f)
            val arcPath = Path()
            for (i in 0 until rays) {
                val ang = (i / (rays - 1).toFloat()) * (PI.toFloat() * 0.46f) + 0.04f
                val px = w - cos(ang) * rr
                val py = sin(ang) * rr
                if (i == 0) arcPath.moveTo(px, py) else arcPath.lineTo(px, py)
            }
            drawPath(arcPath, color = webColor.copy(alpha = webColor.alpha * 0.65f), style = Stroke(0.8.dp.toPx()))
        }

        // Miniature winter skater gliding softly near the bottom edge
        val skaterX = w * (0.50f + 0.28f * sin(phase * 0.65f))
        val skaterY = h - 9.dp.toPx()
        val trailStartX = w * (0.50f + 0.28f * sin((phase - 0.55f) * 0.65f))
        drawLine(
            color = snowColor.copy(alpha = 0.65f),
            start = Offset(trailStartX, skaterY + 4.dp.toPx()),
            end = Offset(skaterX, skaterY + 4.dp.toPx()),
            strokeWidth = 1.3.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawCircle(color = Color(0xFFE25444), radius = 2.8.dp.toPx(), center = Offset(skaterX, skaterY))
        drawCircle(color = Color(0xFFFFE5C8), radius = 1.8.dp.toPx(), center = Offset(skaterX, skaterY - 3.6.dp.toPx()))

        // Drifting snowflakes
        for (i in 0 until 10) {
            val sxSeed = pseudoRand(i * 19 + 3)
            val prog = (pseudoRand(i * 37 + 9) + phase * (0.07f + (i % 3) * 0.02f)) % 1f
            val sx = sxSeed * w + sin(phase * 1.4f + i) * 5.dp.toPx()
            val sy = h * prog
            val alpha = sin(prog * PI.toFloat()).coerceIn(0.15f, 1f) * 0.72f
            drawCircle(
                color = snowColor.copy(alpha = alpha),
                radius = (1.1f + (i % 3) * 0.45f).dp.toPx(),
                center = Offset(sx, sy),
            )
        }
    }
}

private fun pseudoRand(seed: Int): Float {
    val x = sin(seed * 12.9898f + 78.233f) * 43758.547f
    return (x - floor(x)).coerceIn(0f, 1f)
}
