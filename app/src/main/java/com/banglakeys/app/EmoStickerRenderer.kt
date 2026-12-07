package com.banglakeys.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import com.banglakeys.app.robot.BodyEffect
import com.banglakeys.app.robot.EmoCompanionRenderer
import com.banglakeys.app.robot.EmoForm
import com.banglakeys.app.robot.RobotBodyMotionEngine
import java.util.concurrent.Executors

/**
 * Generates die-cut transparent Canvas sticker bitmaps combining EMO characters
 * ([EmoCompanionRenderer]) with vibrant aura rings and Banglish caption pills.
 */
object EmoStickerRenderer {

    private const val THUMB_CACHE_MAX_KB = 8 * 1024
    private val thumbCache = object : LruCache<String, Bitmap>(THUMB_CACHE_MAX_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    private val renderExecutor = Executors.newFixedThreadPool(2)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun cacheKey(spec: EmoStickerSpec, form: EmoForm, sizePx: Int): String =
        if (spec.isRemoteWebSticker) "${spec.id}_web_$sizePx" else "${spec.id}_${form.name}_$sizePx"

    fun cachedThumbnail(spec: EmoStickerSpec, activeForm: EmoForm, sizePx: Int = 192): Bitmap? {
        val resolved = spec.resolveForm(activeForm)
        return thumbCache.get(cacheKey(spec, resolved, sizePx))
    }

    fun getOrRenderThumbnail(
        spec: EmoStickerSpec,
        activeForm: EmoForm,
        sizePx: Int = 192,
        context: Context? = null,
    ): Bitmap {
        val resolved = spec.resolveForm(activeForm)
        val key = cacheKey(spec, resolved, sizePx)
        thumbCache.get(key)?.let { return it }
        val bmp = renderStickerBitmap(spec, resolved, sizePx, context)
        thumbCache.put(key, bmp)
        return bmp
    }

    fun loadThumbnailAsync(
        spec: EmoStickerSpec,
        activeForm: EmoForm,
        sizePx: Int = 192,
        context: Context? = null,
        onReady: (Bitmap) -> Unit,
    ) {
        val resolved = spec.resolveForm(activeForm)
        val key = cacheKey(spec, resolved, sizePx)
        thumbCache.get(key)?.let {
            onReady(it)
            return
        }
        val appCtx = context?.applicationContext
        renderExecutor.execute {
            val bmp = thumbCache.get(key) ?: renderStickerBitmap(spec, resolved, sizePx, appCtx).also {
                thumbCache.put(key, it)
            }
            mainHandler.post { onReady(bmp) }
        }
    }

    /**
     * Renders a crisp 512x512 ARGB_8888 sticker bitmap with die-cut white glow border,
     * soft radial aura, active or squad EMO character, and Banglish caption badge,
     * or returns downloaded artwork for remote Web Stickers.
     */
    fun renderStickerBitmap(
        spec: EmoStickerSpec,
        resolvedForm: EmoForm,
        sizePx: Int = 512,
        context: Context? = null,
    ): Bitmap {
        val s = sizePx.coerceIn(64, 1024)
        if (spec.isRemoteWebSticker && context != null) {
            WebStickerRepository.loadOrDownloadBitmap(context, spec, s)?.let { remoteBmp ->
                return remoteBmp
            }
        }
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val f = s.toFloat()

        // 1. Die-cut circular sticker backdrop (keeps stickers legible on dark & light chat themes)
        val cx = f * 0.5f
        val cy = f * 0.45f
        val bgRadius = f * 0.41f

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0x34000000
        }
        canvas.drawCircle(cx, cy + f * 0.025f, bgRadius + f * 0.014f, shadowPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0xF7FFFFFF.toInt()
        }
        canvas.drawCircle(cx, cy, bgRadius + f * 0.018f, borderPaint)

        val auraTop = Color.argb(
            235,
            ((Color.red(spec.auraColor) * 0.35f) + 255 * 0.65f).toInt().coerceIn(0, 255),
            ((Color.green(spec.auraColor) * 0.35f) + 255 * 0.65f).toInt().coerceIn(0, 255),
            ((Color.blue(spec.auraColor) * 0.35f) + 255 * 0.65f).toInt().coerceIn(0, 255),
        )
        val auraEdge = Color.argb(
            250,
            Color.red(spec.auraColor),
            Color.green(spec.auraColor),
            Color.blue(spec.auraColor),
        )
        val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx,
                cy - bgRadius * 0.18f,
                bgRadius * 1.05f,
                intArrayOf(auraTop, auraEdge),
                floatArrayOf(0.18f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, bgRadius, auraPaint)

        // Subtle inner rim highlight
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (f * 0.012f).coerceAtLeast(1.5f)
            color = 0xAAFFFFFF.toInt()
        }
        canvas.drawCircle(cx, cy, bgRadius - f * 0.012f, rimPaint)

        // 2. Render live EMO character pose inside upper 78% of canvas
        val sampledPose = RobotBodyMotionEngine.samplePose(
            move = spec.move,
            nowMs = spec.phaseMs,
            tapHopElapsedMs = -1L,
            personality = resolvedForm.personality,
            abilityGlow = if (spec.effect == BodyEffect.NONE) 0f else 0.45f,
        ).copy(
            prop = spec.prop,
            showCheekBlush = true,
            shadowAlpha = 0.55f,
        )

        EmoCompanionRenderer.draw(
            form = resolvedForm,
            canvas = canvas,
            cx = f * 0.5f,
            cy = f * 0.44f,
            maxW = f * 0.72f,
            maxH = f * 0.66f,
            pose = sampledPose,
            hdEyesEnabled = true,
            hdStyle = spec.hdStyle,
            face = spec.face,
            blink = 0f,
            gazeNormX = 0f,
            gazeNormY = -0.04f,
            isCrying = spec.effect == BodyEffect.TEARS,
            effect = spec.effect,
            effectAgeMs = spec.phaseMs,
            nowMs = spec.phaseMs,
            visorBounceX = 1f,
            visorBounceY = 1f,
            accentColor = resolvedForm.accentHex,
        )

        // 3. Comic Banglish caption pill across bottom overlapping the die-cut base
        drawCaptionPill(canvas, f, spec)
        return bmp
    }

    private fun drawCaptionPill(canvas: Canvas, f: Float, spec: EmoStickerSpec) {
        val label = spec.fallbackText
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            color = Color.WHITE
            textSize = f * 0.095f
        }
        val maxPillWidth = f * 0.88f
        val horizontalPad = f * 0.07f
        while (textPaint.measureText(label) > (maxPillWidth - horizontalPad * 2f) && textPaint.textSize > f * 0.048f) {
            textPaint.textSize *= 0.92f
        }

        val measuredW = textPaint.measureText(label)
        val pillW = (measuredW + horizontalPad * 2f).coerceIn(f * 0.48f, maxPillWidth)
        val pillH = (textPaint.textSize * 1.62f).coerceIn(f * 0.135f, f * 0.19f)
        val left = (f - pillW) * 0.5f
        val top = f * 0.76f
        val rect = RectF(left, top, left + pillW, top + pillH)
        val radius = pillH * 0.5f

        val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0x50000000
        }
        canvas.drawRoundRect(
            RectF(rect.left, rect.top + f * 0.014f, rect.right, rect.bottom + f * 0.014f),
            radius,
            radius,
            dropPaint,
        )

        val pillFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = spec.pillColor
        }
        canvas.drawRoundRect(rect, radius, radius, pillFillPaint)

        val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (f * 0.016f).coerceAtLeast(2f)
            color = Color.WHITE
        }
        canvas.drawRoundRect(rect, radius, radius, pillBorderPaint)

        val textStrokePaint = Paint(textPaint).apply {
            style = Paint.Style.STROKE
            strokeWidth = (textPaint.textSize * 0.14f).coerceAtLeast(1.5f)
            strokeJoin = Paint.Join.ROUND
            color = 0xAA10131C.toInt()
        }

        val fm = textPaint.fontMetrics
        val baseline = rect.centerY() - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(label, rect.centerX(), baseline, textStrokePaint)
        canvas.drawText(label, rect.centerX(), baseline, textPaint)
    }
}
