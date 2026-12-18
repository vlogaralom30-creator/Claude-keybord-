package com.emokeys.app

import android.content.Context
import android.graphics.Color
import com.emokeys.app.robot.EmoForm
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class AiWallpaperPattern(
    val id: String,
    val labelEn: String,
    val labelBn: String,
) {
    NONE("none", "Gradient Only", "শুধু গ্রেডিয়েন্ট"),
    AURORA_WAVES("aurora_waves", "Aurora Waves", "অরোরা তরঙ্গ"),
    NEON_GRID("neon_grid", "Neon Grid", "নিওন গ্রিড"),
    STARFIELD("starfield", "Starfield", "তারামণ্ডল"),
    FLOATING_BOKEH("floating_bokeh", "Floating Bokeh", "বোকেহ আলো"),
    SAKURA_PETALS("sakura_petals", "Sakura Petals", "সাকুরা পাপড়ি"),
    MATRIX_RAIN("matrix_rain", "Matrix Rain", "ম্যাট্রিক্স ধারা"),
    LIGHTNING_BOLTS("lightning_bolts", "Lightning Bolts", "বজ্রপাত নিওন"),
    EMO_HALO("emo_halo", "EMO Halo", "ইমো হ্যালো");

    fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn

    companion object {
        fun fromId(raw: String?): AiWallpaperPattern {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull {
                it.id == clean || it.name.lowercase() == clean
            } ?: when {
                clean.contains("lightning") || clean.contains("thunder") || clean.contains("bolt") || clean.contains("electric") -> LIGHTNING_BOLTS
                clean.contains("aurora") || clean.contains("wave") -> AURORA_WAVES
                clean.contains("grid") || clean.contains("cyber") -> NEON_GRID
                clean.contains("star") || clean.contains("galaxy") || clean.contains("space") -> STARFIELD
                clean.contains("bokeh") || clean.contains("bubble") || clean.contains("glow") -> FLOATING_BOKEH
                clean.contains("sakura") || clean.contains("petal") || clean.contains("flower") -> SAKURA_PETALS
                clean.contains("matrix") || clean.contains("rain") || clean.contains("code") -> MATRIX_RAIN
                clean.contains("emo") || clean.contains("halo") -> EMO_HALO
                else -> NONE
            }
        }
    }
}

enum class AiWallpaperMediaKind(val id: String) {
    NONE("none"),
    IMAGE("image"),
    VIDEO("video");

    companion object {
        fun fromId(raw: String?): AiWallpaperMediaKind =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: NONE
    }
}

data class AiWallpaperSpec(
    val pattern: AiWallpaperPattern = AiWallpaperPattern.AURORA_WAVES,
    val primaryHex: Int = 0xFF8C62FF.toInt(),
    val secondaryHex: Int = 0xFF38E8FF.toInt(),
    val animSpeed: Float = 1.0f,
    val density: Float = 0.65f,
    val glowIntensity: Float = 0.72f,
    val mediaKind: AiWallpaperMediaKind = AiWallpaperMediaKind.NONE,
    val mediaPath: String = "",
    val mediaPosterPath: String = "",
    val mediaOpacity: Float = 0.90f,
) {
    fun hasCustomMedia(): Boolean = mediaKind != AiWallpaperMediaKind.NONE && mediaPath.isNotBlank()
}

data class AiLayoutSpec(
    val applyLayout: Boolean = false,
    val heightPct: Int = 100,
    val spacingMode: KeySpacingMode = KeySpacingMode.BALANCED,
    val keyIconScalePct: Int = 100,
    val keyLabelScalePct: Int = 100,
)

enum class ThemeDimensionMode(
    val id: String,
    val labelEn: String,
    val labelBn: String,
    val badge: String,
) {
    DIM_2D("2d", "2D Crisp", "২ডি ক্রিস্প", "2D"),
    DIM_3D("3d", "3D Depth", "৩ডি ডেপথ", "3D"),
    DIM_4D("4d", "4D Reactive", "৪ডি রিয়্যাক্টিভ", "4D"),
    CLASSIC("classic", "Classic", "ক্লাসিক", "CLASSIC"),
    GLOWING("glowing", "Glowing", "গ্লোয়িং", "GLOW");

    fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn

    companion object {
        fun fromId(raw: String?, fallbackStyle: KeyStyle = KeyStyle.GLASS): ThemeDimensionMode {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull {
                it.id == clean || it.name.lowercase() == clean
            } ?: when {
                clean.contains("4d") || clean.contains("reactive") || clean.contains("kinetic") -> DIM_4D
                clean.contains("3d") || clean.contains("extrude") || clean.contains("depth") -> DIM_3D
                clean.contains("glow") || clean.contains("neon") || clean.contains("aura") -> GLOWING
                clean.contains("classic") || clean.contains("retro") || clean.contains("sculpt") -> CLASSIC
                clean.contains("2d") || clean.contains("flat") -> DIM_2D
                fallbackStyle == KeyStyle.THREED -> DIM_3D
                fallbackStyle == KeyStyle.NEON -> GLOWING
                fallbackStyle == KeyStyle.BLOCK -> CLASSIC
                else -> DIM_2D
            }
        }
    }
}

enum class ProceduralLayerKind(
    val id: String,
    val labelEn: String,
    val labelBn: String,
) {
    GRADIENT_FIELD("gradient_field", "Shader Field", "শেডার গ্রেডিয়েন্ট"),
    RADIAL_ORB("radial_orb", "Radial Glow Orb", "রেডিয়াল অর্ব"),
    WAVE_RIBBON("wave_ribbon", "Wave Ribbon", "ওয়েভ তরঙ্গ"),
    STAR_PARTICLES("star_particles", "Star Particles", "তারা কণা"),
    BOKEH_DRIFT("bokeh_drift", "Bokeh Drift", "বোকেহ আলো"),
    SPARK_EMBERS("spark_embers", "Rising Embers", "স্ফুলিঙ্গ কণা"),
    MATRIX_STREAMS("matrix_streams", "Digital Streams", "ডিজিটাল ধারা"),
    LIGHTNING_FILAMENT("lightning_filament", "Lightning Arcs", "বজ্রপাত আর্ক"),
    NEON_LATTICE("neon_lattice", "Perspective Grid", "নিওন গ্রিড"),
    HEX_MESH("hex_mesh", "Cyber Hex Mesh", "হেক্স জাল"),
    ORBIT_HALO("orbit_halo", "Orbital Halo", "হ্যালো রিং"),
    PETAL_DRIFT("petal_drift", "Floating Petals", "পাপড়ি ভাসা"),
    CUSTOM_SPLINE("custom_spline", "Bezier Path", "কাস্টম বেজিয়ার"),
    PRISM_SHARDS("prism_shards", "3D Prism Shards", "৩ডি প্রিজম ক্রিস্টাল"),
    RIPPLE_RINGS("ripple_rings", "Sonar Shockwaves", "সোনার শকওয়েভ"),
    SNOW_DRIFT("snow_drift", "Frost & Snow", "তুষার কণা"),
    LASER_BEAMS("laser_beams", "Cyber Laser Beams", "সাইবার লেজার");

    fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn

    companion object {
        fun fromId(raw: String?): ProceduralLayerKind {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull {
                it.id == clean || it.name.lowercase() == clean
            } ?: when {
                clean.contains("prism") || clean.contains("crystal") || clean.contains("shard") || clean.contains("diamond") -> PRISM_SHARDS
                clean.contains("ripple") || clean.contains("sonar") || clean.contains("shockwave") -> RIPPLE_RINGS
                clean.contains("snow") || clean.contains("frost") || clean.contains("ice") || clean.contains("winter") -> SNOW_DRIFT
                clean.contains("laser") || clean.contains("beam") || clean.contains("spotlight") -> LASER_BEAMS
                clean.contains("hex") || clean.contains("honeycomb") -> HEX_MESH
                clean.contains("ember") || clean.contains("fire") || clean.contains("spark") -> SPARK_EMBERS
                clean.contains("spline") || clean.contains("bezier") || clean.contains("curve") || clean.contains("ribbon_path") -> CUSTOM_SPLINE
                clean.contains("orb") || clean.contains("radial") || clean.contains("sun") || clean.contains("moon") -> RADIAL_ORB
                clean.contains("field") || clean.contains("mesh") || clean.contains("shader") -> GRADIENT_FIELD
                clean.contains("wave") || clean.contains("aurora") -> WAVE_RIBBON
                clean.contains("lightning") || clean.contains("thunder") || clean.contains("bolt") || clean.contains("electric") -> LIGHTNING_FILAMENT
                clean.contains("grid") || clean.contains("lattice") || clean.contains("cyber") -> NEON_LATTICE
                clean.contains("matrix") || clean.contains("stream") || clean.contains("rain") -> MATRIX_STREAMS
                clean.contains("halo") || clean.contains("ring") || clean.contains("orbit") -> ORBIT_HALO
                clean.contains("petal") || clean.contains("sakura") || clean.contains("leaf") -> PETAL_DRIFT
                clean.contains("bokeh") || clean.contains("bubble") -> BOKEH_DRIFT
                else -> STAR_PARTICLES
            }
        }
    }
}

data class ProceduralPoint(
    val x: Float,
    val y: Float,
) {
    fun normalized(): ProceduralPoint = ProceduralPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))

    fun toJson(): JSONObject = JSONObject().apply {
        put("x", x.coerceIn(0f, 1f).toDouble())
        put("y", y.coerceIn(0f, 1f).toDouble())
    }

    companion object {
        fun fromJson(obj: JSONObject): ProceduralPoint? {
            if (!obj.has("x") || !obj.has("y")) return null
            return ProceduralPoint(
                obj.optDouble("x", 0.5).toFloat().coerceIn(0f, 1f),
                obj.optDouble("y", 0.5).toFloat().coerceIn(0f, 1f),
            )
        }
    }
}

data class ProceduralLayerSpec(
    val kind: ProceduralLayerKind = ProceduralLayerKind.WAVE_RIBBON,
    val primaryHex: Int = 0xFF8C62FF.toInt(),
    val secondaryHex: Int = 0xFF38E8FF.toInt(),
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val scale: Float = 1.0f,
    val alpha: Float = 0.72f,
    val speed: Float = 1.0f,
    val density: Float = 0.65f,
    val strokeDp: Float = 1.8f,
    val touchReactive: Boolean = false,
    val points: List<ProceduralPoint> = emptyList(),
) {
    fun normalized(): ProceduralLayerSpec = copy(
        x = x.coerceIn(0f, 1f),
        y = y.coerceIn(0f, 1f),
        scale = scale.coerceIn(0.25f, 2.5f),
        alpha = alpha.coerceIn(0.08f, 1.0f),
        speed = speed.coerceIn(0f, 2.8f),
        density = density.coerceIn(0.2f, 1.0f),
        strokeDp = strokeDp.coerceIn(0.6f, 6.0f),
        points = points.take(10).map { it.normalized() },
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("kind", kind.id)
        put("primaryHex", AiThemeColorUtils.toHexString(primaryHex, includeAlpha = false))
        put("secondaryHex", AiThemeColorUtils.toHexString(secondaryHex, includeAlpha = false))
        put("x", x.toDouble())
        put("y", y.toDouble())
        put("scale", scale.toDouble())
        put("alpha", alpha.toDouble())
        put("speed", speed.toDouble())
        put("density", density.toDouble())
        put("strokeDp", strokeDp.toDouble())
        put("touchReactive", touchReactive)
        if (points.isNotEmpty()) {
            put("points", JSONArray().apply { points.forEach { put(it.toJson()) } })
        }
    }

    companion object {
        fun fromJson(
            obj: JSONObject,
            defaultPrimary: Int,
            defaultSecondary: Int,
        ): ProceduralLayerSpec {
            val ptsArr = obj.optJSONArray("points")
            val pts = buildList {
                if (ptsArr != null) {
                    for (i in 0 until ptsArr.length()) {
                        ptsArr.optJSONObject(i)?.let { pObj ->
                            ProceduralPoint.fromJson(pObj)?.let(::add)
                        }
                    }
                }
            }
            return ProceduralLayerSpec(
                kind = ProceduralLayerKind.fromId(obj.optString("kind")),
                primaryHex = AiThemeColorUtils.parseHexColor(obj.optString("primaryHex"), defaultPrimary),
                secondaryHex = AiThemeColorUtils.parseHexColor(obj.optString("secondaryHex"), defaultSecondary),
                x = obj.optDouble("x", 0.5).toFloat(),
                y = obj.optDouble("y", 0.5).toFloat(),
                scale = obj.optDouble("scale", 1.0).toFloat(),
                alpha = obj.optDouble("alpha", 0.72).toFloat(),
                speed = obj.optDouble("speed", 1.0).toFloat(),
                density = obj.optDouble("density", 0.65).toFloat(),
                strokeDp = obj.optDouble("strokeDp", 1.8).toFloat(),
                touchReactive = obj.optBoolean("touchReactive", false),
                points = pts,
            ).normalized()
        }
    }
}

data class ProceduralDesignSpec(
    val dimensionMode: ThemeDimensionMode = ThemeDimensionMode.DIM_2D,
    val keyGlowSpread: Float = 0.45f,
    val keyShimmerSpeed: Float = 0.7f,
    val reactiveShockwaveStrength: Float = 0.75f,
    val codeSummary: String = "",
    val layers: List<ProceduralLayerSpec> = emptyList(),
) {
    fun normalized(fallbackStyle: KeyStyle = KeyStyle.GLASS): ProceduralDesignSpec {
        val resolvedMode = dimensionMode
        val defaultGlow = when (resolvedMode) {
            ThemeDimensionMode.DIM_4D -> 0.82f
            ThemeDimensionMode.GLOWING -> 0.88f
            ThemeDimensionMode.DIM_3D -> 0.42f
            ThemeDimensionMode.CLASSIC -> 0.30f
            ThemeDimensionMode.DIM_2D -> if (fallbackStyle == KeyStyle.NEON) 0.75f else 0.35f
        }
        return copy(
            keyGlowSpread = keyGlowSpread.coerceIn(0f, 1f).let { if (it == 0f && resolvedMode == ThemeDimensionMode.GLOWING) defaultGlow else it },
            keyShimmerSpeed = keyShimmerSpeed.coerceIn(0f, 2.5f),
            reactiveShockwaveStrength = reactiveShockwaveStrength.coerceIn(0f, 1f),
            codeSummary = codeSummary.trim().take(220),
            layers = layers.take(6).map { it.normalized() },
        )
    }

    fun hasAnimatedContent(): Boolean =
        dimensionMode == ThemeDimensionMode.DIM_4D ||
            dimensionMode == ThemeDimensionMode.GLOWING ||
            keyShimmerSpeed > 0.05f ||
            layers.any { it.speed > 0.01f }

    fun toJson(): JSONObject = JSONObject().apply {
        put("dimensionMode", dimensionMode.id)
        put("keyGlowSpread", keyGlowSpread.toDouble())
        put("keyShimmerSpeed", keyShimmerSpeed.toDouble())
        put("reactiveShockwaveStrength", reactiveShockwaveStrength.toDouble())
        put("codeSummary", codeSummary)
        put(
            "layers",
            JSONArray().apply {
                layers.forEach { put(it.toJson()) }
            },
        )
    }

    fun formatCodeListing(): String = buildString {
        appendLine("@dimension(${dimensionMode.id}) keyGlow=${"%.2f".format(keyGlowSpread)} shimmer=${"%.1f".format(keyShimmerSpeed)}x wave=${"%.2f".format(reactiveShockwaveStrength)}")
        if (codeSummary.isNotBlank()) {
            appendLine("// $codeSummary")
        }
        if (layers.isEmpty()) {
            appendLine("// Using theme base gradient + preset canvas pattern")
        } else {
            layers.forEachIndexed { idx, layer ->
                val pHex = AiThemeColorUtils.toHexString(layer.primaryHex)
                val sHex = AiThemeColorUtils.toHexString(layer.secondaryHex)
                val react = if (layer.touchReactive) " reactive=true" else ""
                val pts = if (layer.points.isNotEmpty()) " pts=${layer.points.size}" else ""
                appendLine(
                    "layer[$idx] = draw_${layer.kind.id}(c1=$pHex, c2=$sHex, pos=(${"%.2f".format(layer.x)},${"%.2f".format(layer.y)}), scale=${"%.2f".format(layer.scale)}, speed=${"%.1f".format(layer.speed)}x, alpha=${"%.2f".format(layer.alpha)}$react$pts)",
                )
            }
        }
    }.trimEnd()

    companion object {
        fun fromJson(
            obj: JSONObject?,
            fallbackStyle: KeyStyle,
            defaultPrimary: Int,
            defaultSecondary: Int,
            topLevelDimension: String? = null,
        ): ProceduralDesignSpec {
            val rawDim = obj?.optString("dimensionMode")?.takeIf { it.isNotBlank() }
                ?: topLevelDimension
            val mode = ThemeDimensionMode.fromId(rawDim, fallbackStyle)
            val layersArr = obj?.optJSONArray("layers")
            val layers = buildList {
                if (layersArr != null) {
                    for (i in 0 until layersArr.length()) {
                        val lObj = layersArr.optJSONObject(i) ?: continue
                        add(ProceduralLayerSpec.fromJson(lObj, defaultPrimary, defaultSecondary))
                    }
                }
            }.take(6)
            return ProceduralDesignSpec(
                dimensionMode = mode,
                keyGlowSpread = (obj?.optDouble(
                    "keyGlowSpread",
                    when (mode) {
                        ThemeDimensionMode.DIM_4D -> 0.78
                        ThemeDimensionMode.GLOWING -> 0.85
                        ThemeDimensionMode.DIM_3D -> 0.40
                        ThemeDimensionMode.CLASSIC -> 0.28
                        ThemeDimensionMode.DIM_2D -> 0.35
                    },
                ) ?: 0.45).toFloat(),
                keyShimmerSpeed = (obj?.optDouble(
                    "keyShimmerSpeed",
                    if (mode == ThemeDimensionMode.DIM_4D || mode == ThemeDimensionMode.GLOWING) 1.0 else 0.45,
                ) ?: 0.7).toFloat(),
                reactiveShockwaveStrength = (obj?.optDouble(
                    "reactiveShockwaveStrength",
                    if (mode == ThemeDimensionMode.DIM_4D) 0.88 else 0.45,
                ) ?: 0.65).toFloat(),
                codeSummary = obj?.optString("codeSummary", "").orEmpty(),
                layers = layers,
            ).normalized(fallbackStyle)
        }
    }
}

data class AiGeneratedTheme(
    val id: String,
    val name: String,
    val emoji: String = "✨",
    val promptSummary: String = "",
    val dark: Boolean = true,
    val style: KeyStyle = KeyStyle.GLASS,
    val effect: KeyEffects.Kind = KeyEffects.Kind.RIPPLE,
    val bg: Int = 0xFF0B0E1A.toInt(),
    val bgTop: Int = 0xFF171333.toInt(),
    val bgBottom: Int = 0xFF070A14.toInt(),
    val key: Int = 0xFF1A2036.toInt(),
    val keyTop: Int = 0,
    val keyBottom: Int = 0,
    val keyAlphaPct: Int = 78,
    val fn: Int = 0xFF111626.toInt(),
    val shadow: Int = 0x99000000.toInt(),
    val text: Int = 0xFFF5F7FF.toInt(),
    val hint: Int = 0xFFAEC0E0.toInt(),
    val press: Int = 0xFF8C62FF.toInt(),
    val accent: Int = 0xFF8C62FF.toInt(),
    val onAccent: Int = 0xFFFFFFFF.toInt(),
    val border: Int = 0xFF8C62FF.toInt(),
    val borderDp: Float = 1.0f,
    val radiusDp: Float = 10f,
    val shadowDp: Float = 1.6f,
    val bgDimPct: Int = 14,
    val monoFont: Boolean = false,
    val boldLabels: Boolean = false,
    val wallpaper: AiWallpaperSpec = AiWallpaperSpec(),
    val pairedEmoForm: EmoForm? = null,
    val layout: AiLayoutSpec = AiLayoutSpec(),
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = createdAtMs,
    val procedural: ProceduralDesignSpec = ProceduralDesignSpec(),
) {
    fun normalized(): AiGeneratedTheme {
        val cleanAlpha = keyAlphaPct.coerceIn(22, 100)
        val cleanRadius = radiusDp.coerceIn(1f, 18f)
        val cleanBorder = borderDp.coerceIn(0f, 3.2f)
        val cleanShadow = shadowDp.coerceIn(0f, 5.5f)
        val cleanDim = bgDimPct.coerceIn(0, 70)
        val cleanStyle = if (style == KeyStyle.TILE) KeyStyle.GLASS else style

        val resolvedBgMid = if (bgTop != 0 && bgBottom != 0) mixColor(bgTop, bgBottom, 0.5f) else bg
        val effectiveKeySurface = compositeOver(
            fg = withAlpha(key, (cleanAlpha / 100f * 255f).toInt().coerceIn(40, 255)),
            bg = resolvedBgMid,
        )
        val safeText = AiThemeColorUtils.ensureReadableTextColor(
            desiredText = text,
            surfaceColor = effectiveKeySurface,
            fallbackLight = 0xFFF7F9FF.toInt(),
            fallbackDark = 0xFF121622.toInt(),
        )
        val safeOnAccent = AiThemeColorUtils.ensureOnAccentColor(onAccent, accent)
        val safeHint = AiThemeColorUtils.ensureReadableHintColor(hint, safeText, effectiveKeySurface)
        val cleanPress = if (Color.alpha(press) < 120) withAlpha(press, 195) else press

        return copy(
            id = if (id.startsWith(Themes.AI_ID_PREFIX)) id else "${Themes.AI_ID_PREFIX}$id",
            name = name.trim().ifBlank { "AI Custom Theme" }.take(28),
            emoji = emoji.trim().ifBlank { "✨" }.take(4),
            promptSummary = promptSummary.trim().take(180),
            style = cleanStyle,
            keyAlphaPct = cleanAlpha,
            borderDp = cleanBorder,
            radiusDp = cleanRadius,
            shadowDp = cleanShadow,
            bgDimPct = cleanDim,
            text = safeText,
            hint = safeHint,
            press = cleanPress,
            onAccent = safeOnAccent,
            wallpaper = wallpaper.copy(
                animSpeed = wallpaper.animSpeed.coerceIn(0f, 2.5f),
                density = wallpaper.density.coerceIn(0.2f, 1.0f),
                glowIntensity = wallpaper.glowIntensity.coerceIn(0f, 1.0f),
                mediaOpacity = wallpaper.mediaOpacity.coerceIn(0.15f, 1.0f),
                mediaKind = if (wallpaper.mediaPath.isBlank()) AiWallpaperMediaKind.NONE else wallpaper.mediaKind,
            ),
            layout = layout.copy(
                heightPct = layout.heightPct.coerceIn(AppAppearancePrefs.MIN_HEIGHT, AppAppearancePrefs.MAX_HEIGHT),
                keyIconScalePct = layout.keyIconScalePct.coerceIn(AppAppearancePrefs.MIN_SCALE, AppAppearancePrefs.MAX_SCALE),
                keyLabelScalePct = layout.keyLabelScalePct.coerceIn(AppAppearancePrefs.MIN_SCALE, AppAppearancePrefs.MAX_SCALE),
            ),
            procedural = procedural.normalized(cleanStyle),
        )
    }

    fun toKeyboardTheme(): KeyboardTheme {
        val safe = normalized()
        val keyAlphaByte = when (safe.style) {
            KeyStyle.GLASS -> (safe.keyAlphaPct / 100f * 255f).toInt().coerceIn(55, 225)
            KeyStyle.TRANSPARENT -> (safe.keyAlphaPct / 100f * 200f).toInt().coerceIn(32, 180)
            else -> (safe.keyAlphaPct / 100f * 255f).toInt().coerceIn(145, 255)
        }
        val fnAlphaByte = (keyAlphaByte + 26).coerceAtMost(255)
        val resolvedKey = withAlpha(safe.key, keyAlphaByte)
        val resolvedFn = withAlpha(safe.fn, fnAlphaByte)
        val borderAlpha = when (safe.style) {
            KeyStyle.NEON -> 240
            KeyStyle.PIXEL -> 245
            KeyStyle.GLASS -> 145
            KeyStyle.TRANSPARENT -> 185
            else -> 175
        }
        val resolvedBorder = if (safe.borderDp <= 0.05f || safe.border == 0) 0 else withAlpha(safe.border, borderAlpha)
        val resolvedPopup = withAlpha(mixColor(safe.key, safe.bg, 0.15f), 246)
        val badgeBg = withAlpha(mixColor(safe.bg, safe.accent, 0.28f), 215)
        val badgeText = mixColor(safe.accent, safe.text, 0.45f)

        return KeyboardTheme(
            id = safe.id,
            name = safe.name,
            emoji = safe.emoji,
            style = safe.style,
            dark = safe.dark,
            bg = safe.bg,
            key = resolvedKey,
            fn = resolvedFn,
            shadow = safe.shadow,
            text = safe.text,
            hint = safe.hint,
            press = safe.press,
            accent = safe.accent,
            popup = resolvedPopup,
            onAccent = safe.onAccent,
            bgTop = safe.bgTop,
            bgBottom = safe.bgBottom,
            keyTop = safe.keyTop,
            keyBottom = safe.keyBottom,
            border = resolvedBorder,
            borderDp = safe.borderDp,
            radiusDp = safe.radiusDp,
            shadowDp = safe.shadowDp,
            monoFont = safe.monoFont,
            boldLabels = safe.boldLabels,
            bgDimPct = safe.bgDimPct,
            pill = resolvedKey,
            pillStroke = if (resolvedBorder != 0) resolvedBorder else withAlpha(mixColor(safe.key, safe.text, 0.25f), 170),
            badgeBg = badgeBg,
            badgeStroke = safe.accent,
            badgeText = badgeText,
            actionBg = resolvedFn,
            effect = safe.effect,
        )
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("emoji", emoji)
        put("promptSummary", promptSummary)
        put("dark", dark)
        put("style", style.name)
        put("effect", effect.name)
        put("bg", AiThemeColorUtils.toHexString(bg, includeAlpha = false))
        put("bgTop", if (bgTop == 0) "" else AiThemeColorUtils.toHexString(bgTop, includeAlpha = false))
        put("bgBottom", if (bgBottom == 0) "" else AiThemeColorUtils.toHexString(bgBottom, includeAlpha = false))
        put("key", AiThemeColorUtils.toHexString(key, includeAlpha = false))
        put("keyTop", if (keyTop == 0) "" else AiThemeColorUtils.toHexString(keyTop, includeAlpha = false))
        put("keyBottom", if (keyBottom == 0) "" else AiThemeColorUtils.toHexString(keyBottom, includeAlpha = false))
        put("keyAlphaPct", keyAlphaPct)
        put("fn", AiThemeColorUtils.toHexString(fn, includeAlpha = false))
        put("shadow", AiThemeColorUtils.toHexString(shadow, includeAlpha = true))
        put("text", AiThemeColorUtils.toHexString(text, includeAlpha = false))
        put("hint", AiThemeColorUtils.toHexString(hint, includeAlpha = false))
        put("press", AiThemeColorUtils.toHexString(press, includeAlpha = true))
        put("accent", AiThemeColorUtils.toHexString(accent, includeAlpha = false))
        put("onAccent", AiThemeColorUtils.toHexString(onAccent, includeAlpha = false))
        put("border", if (border == 0) "" else AiThemeColorUtils.toHexString(border, includeAlpha = false))
        put("borderDp", borderDp.toDouble())
        put("radiusDp", radiusDp.toDouble())
        put("shadowDp", shadowDp.toDouble())
        put("bgDimPct", bgDimPct)
        put("monoFont", monoFont)
        put("boldLabels", boldLabels)
        put("pairedEmoForm", pairedEmoForm?.name ?: "")
        put("createdAtMs", createdAtMs)
        put("updatedAtMs", updatedAtMs)
        put("wallpaper", JSONObject().apply {
            put("pattern", wallpaper.pattern.id)
            put("primaryHex", AiThemeColorUtils.toHexString(wallpaper.primaryHex, includeAlpha = false))
            put("secondaryHex", AiThemeColorUtils.toHexString(wallpaper.secondaryHex, includeAlpha = false))
            put("animSpeed", wallpaper.animSpeed.toDouble())
            put("density", wallpaper.density.toDouble())
            put("glowIntensity", wallpaper.glowIntensity.toDouble())
            put("mediaKind", wallpaper.mediaKind.id)
            if (wallpaper.mediaPath.isNotBlank()) put("mediaPath", wallpaper.mediaPath)
            if (wallpaper.mediaPosterPath.isNotBlank()) put("mediaPosterPath", wallpaper.mediaPosterPath)
            put("mediaOpacity", wallpaper.mediaOpacity.toDouble())
        })
        put("layout", JSONObject().apply {
            put("applyLayout", layout.applyLayout)
            put("heightPct", layout.heightPct)
            put("spacingMode", layout.spacingMode.id)
            put("keyIconScalePct", layout.keyIconScalePct)
            put("keyLabelScalePct", layout.keyLabelScalePct)
        })
        put("procedural", procedural.toJson())
    }

    companion object {
        fun fromJson(obj: JSONObject, fallbackId: String? = null): AiGeneratedTheme {
            val rawId = obj.optString("id").takeIf { it.isNotBlank() }
                ?: fallbackId
                ?: AiThemeStore.newId()
            val dark = obj.optBoolean("dark", true)
            val style = parseKeyStyle(obj.optString("style"))
            val effect = parseEffectKind(obj.optString("effect"), style)

            val defaultBg = if (dark) 0xFF0A0D18.toInt() else 0xFFF3F5FB.toInt()
            val bg = AiThemeColorUtils.parseHexColor(obj.optString("bg"), defaultBg)
            val bgTop = AiThemeColorUtils.parseOptionalHex(obj.optString("bgTop"))
                ?: mixColor(bg, if (dark) 0xFF2B1C54.toInt() else 0xFFFFFFFF.toInt(), 0.25f)
            val bgBottom = AiThemeColorUtils.parseOptionalHex(obj.optString("bgBottom"))
                ?: mixColor(bg, if (dark) 0xFF05070E.toInt() else 0xFFE0E6F5.toInt(), 0.35f)

            val accent = AiThemeColorUtils.parseHexColor(
                obj.optString("accent"),
                if (dark) 0xFF8C62FF.toInt() else 0xFF5B6CFF.toInt(),
            )
            val defaultKey = if (dark) 0xFF1A2034.toInt() else 0xFFFFFFFF.toInt()
            val key = AiThemeColorUtils.parseHexColor(obj.optString("key"), defaultKey)
            val keyTop = AiThemeColorUtils.parseOptionalHex(obj.optString("keyTop")) ?: 0
            val keyBottom = AiThemeColorUtils.parseOptionalHex(obj.optString("keyBottom")) ?: 0
            val fn = AiThemeColorUtils.parseHexColor(
                obj.optString("fn"),
                mixColor(key, bg, 0.38f),
            )
            val shadow = AiThemeColorUtils.parseHexColor(
                obj.optString("shadow"),
                if (dark) 0xAA000000.toInt() else 0x558B94A8.toInt(),
            )
            val text = AiThemeColorUtils.parseHexColor(
                obj.optString("text"),
                if (dark) 0xFFF5F7FF.toInt() else 0xFF181C28.toInt(),
            )
            val hint = AiThemeColorUtils.parseHexColor(
                obj.optString("hint"),
                mixColor(text, key, 0.40f),
            )
            val press = AiThemeColorUtils.parseHexColor(
                obj.optString("press"),
                mixColor(accent, key, 0.25f),
            )
            val onAccent = AiThemeColorUtils.parseHexColor(
                obj.optString("onAccent"),
                AiThemeColorUtils.ensureOnAccentColor(0xFFFFFFFF.toInt(), accent),
            )
            val border = AiThemeColorUtils.parseOptionalHex(obj.optString("border"))
                ?: accent

            val wpObj = obj.optJSONObject("wallpaper")
            val mediaPath = wpObj?.optString("mediaPath", "").orEmpty()
            val mediaKind = AiWallpaperMediaKind.fromId(wpObj?.optString("mediaKind")).let { kind ->
                if (kind == AiWallpaperMediaKind.NONE && mediaPath.isNotBlank()) AiWallpaperMediaKind.IMAGE else kind
            }
            val wallpaper = AiWallpaperSpec(
                pattern = AiWallpaperPattern.fromId(wpObj?.optString("pattern") ?: obj.optString("wallpaperPattern")),
                primaryHex = AiThemeColorUtils.parseHexColor(wpObj?.optString("primaryHex"), accent),
                secondaryHex = AiThemeColorUtils.parseHexColor(
                    wpObj?.optString("secondaryHex"),
                    mixColor(accent, if (dark) 0xFF38E8FF.toInt() else 0xFFFF80AB.toInt(), 0.55f),
                ),
                animSpeed = (wpObj?.optDouble("animSpeed", 1.0) ?: 1.0).toFloat(),
                density = (wpObj?.optDouble("density", 0.65) ?: 0.65).toFloat(),
                glowIntensity = (wpObj?.optDouble("glowIntensity", 0.72) ?: 0.72).toFloat(),
                mediaKind = mediaKind,
                mediaPath = mediaPath,
                mediaPosterPath = wpObj?.optString("mediaPosterPath", "").orEmpty(),
                mediaOpacity = (wpObj?.optDouble("mediaOpacity", 0.90) ?: 0.90).toFloat(),
            )

            val layoutObj = obj.optJSONObject("layout")
            val layout = AiLayoutSpec(
                applyLayout = layoutObj?.optBoolean("applyLayout", false) ?: false,
                heightPct = layoutObj?.optInt("heightPct", 100) ?: 100,
                spacingMode = KeySpacingMode.fromId(layoutObj?.optString("spacingMode")),
                keyIconScalePct = layoutObj?.optInt("keyIconScalePct", 100) ?: 100,
                keyLabelScalePct = layoutObj?.optInt("keyLabelScalePct", 100) ?: 100,
            )

            val emoName = obj.optString("pairedEmoForm").trim()
            val pairedEmo = EmoForm.entries.firstOrNull {
                it.name.equals(emoName, ignoreCase = true) ||
                    it.themeId.equals(emoName, ignoreCase = true)
            }

            val defaultAlpha = when (style) {
                KeyStyle.TRANSPARENT -> 28
                KeyStyle.GLASS -> 62
                else -> 92
            }

            val procObj = obj.optJSONObject("procedural") ?: obj.optJSONObject("proceduralDesign")
            val procedural = ProceduralDesignSpec.fromJson(
                obj = procObj,
                fallbackStyle = style,
                defaultPrimary = wallpaper.primaryHex,
                defaultSecondary = wallpaper.secondaryHex,
                topLevelDimension = obj.optString("dimensionMode"),
            )

            return AiGeneratedTheme(
                id = if (rawId.startsWith(Themes.AI_ID_PREFIX)) rawId else "${Themes.AI_ID_PREFIX}$rawId",
                name = obj.optString("name", "AI Theme").ifBlank { "AI Theme" },
                emoji = obj.optString("emoji", "✨").ifBlank { "✨" },
                promptSummary = obj.optString("promptSummary", ""),
                dark = dark,
                style = style,
                effect = effect,
                bg = bg,
                bgTop = bgTop,
                bgBottom = bgBottom,
                key = key,
                keyTop = keyTop,
                keyBottom = keyBottom,
                keyAlphaPct = obj.optInt("keyAlphaPct", defaultAlpha),
                fn = fn,
                shadow = shadow,
                text = text,
                hint = hint,
                press = press,
                accent = accent,
                onAccent = onAccent,
                border = border,
                borderDp = obj.optDouble("borderDp", if (style == KeyStyle.NEON) 1.5 else 1.0).toFloat(),
                radiusDp = obj.optDouble("radiusDp", 10.0).toFloat(),
                shadowDp = obj.optDouble("shadowDp", if (style == KeyStyle.THREED) 3.4 else 1.3).toFloat(),
                bgDimPct = obj.optInt("bgDimPct", 12),
                monoFont = obj.optBoolean("monoFont", style == KeyStyle.PIXEL),
                boldLabels = obj.optBoolean("boldLabels", false),
                wallpaper = wallpaper,
                pairedEmoForm = pairedEmo,
                layout = layout,
                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis()),
                procedural = procedural,
            ).normalized()
        }

        fun parseKeyStyle(raw: String?): KeyStyle {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return KeyStyle.entries.firstOrNull { it.name == clean && it != KeyStyle.TILE }
                ?: when {
                    clean.contains("3D") || clean.contains("THREE") -> KeyStyle.THREED
                    clean.contains("TRANSPARENT") || clean.contains("CLEAR") -> KeyStyle.TRANSPARENT
                    clean.contains("NEON") -> KeyStyle.NEON
                    clean.contains("GLASS") -> KeyStyle.GLASS
                    clean.contains("PIXEL") -> KeyStyle.PIXEL
                    clean.contains("BLOCK") -> KeyStyle.BLOCK
                    clean.contains("GRADIENT") -> KeyStyle.GRADIENT
                    else -> KeyStyle.FLAT
                }
        }

        fun parseEffectKind(raw: String?, fallbackStyle: KeyStyle): KeyEffects.Kind {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return KeyEffects.Kind.entries.firstOrNull { it.name == clean }
                ?: when {
                    clean.contains("VICTORY") || clean.contains("BIJOY") || clean.contains("16DEC") -> KeyEffects.Kind.VICTORY_SPARK
                    clean.contains("EKUSHEY") || clean.contains("21FEB") || clean.contains("PETAL") -> KeyEffects.Kind.EKUSHEY_PETAL
                    clean.contains("FIREWORK") || clean.contains("26MAR") -> KeyEffects.Kind.FIREWORK_BURST
                    clean.contains("BOISHAKH") || clean.contains("ALPONA") -> KeyEffects.Kind.BOISHAKH_ALPONA
                    clean.contains("EID") || clean.contains("LANTERN") -> KeyEffects.Kind.EID_LANTERN
                    clean.contains("PUJA") || clean.contains("DIYA") -> KeyEffects.Kind.PUJA_DIYA
                    clean.contains("NOBANNO") || clean.contains("FIREFLY") -> KeyEffects.Kind.NOBANNO_FIREFLY
                    clean.contains("2027") || clean.contains("CHRONO") || clean.contains("PRISM") -> KeyEffects.Kind.CHRONO_PRISM_2027
                    clean.contains("FROST") || clean.contains("SNOW") || clean.contains("WINTER") || clean.contains("ICE") -> KeyEffects.Kind.FROST_SHARD
                    clean.contains("STAR") || clean.contains("SPARK") -> KeyEffects.Kind.STAR_SPARK
                    clean.contains("NEON") || clean.contains("PULSE") -> KeyEffects.Kind.NEON_PULSE
                    clean.contains("CLOUD") || clean.contains("POP") -> KeyEffects.Kind.CLOUD_POP
                    clean.contains("GLOW") -> KeyEffects.Kind.GLOW
                    clean.contains("FLASH") -> KeyEffects.Kind.FLASH
                    clean.contains("NONE") -> KeyEffects.Kind.NONE
                    clean.contains("RIPPLE") -> KeyEffects.Kind.RIPPLE
                    fallbackStyle == KeyStyle.NEON -> KeyEffects.Kind.NEON_PULSE
                    fallbackStyle == KeyStyle.PIXEL -> KeyEffects.Kind.FLASH
                    fallbackStyle == KeyStyle.THREED -> KeyEffects.Kind.STAR_SPARK
                    else -> KeyEffects.Kind.RIPPLE
                }
        }
    }
}

private fun compositeOver(fg: Int, bg: Int): Int {
    val a = Color.alpha(fg) / 255f
    val r = (Color.red(fg) * a + Color.red(bg) * (1f - a)).toInt().coerceIn(0, 255)
    val g = (Color.green(fg) * a + Color.green(bg) * (1f - a)).toInt().coerceIn(0, 255)
    val b = (Color.blue(fg) * a + Color.blue(bg) * (1f - a)).toInt().coerceIn(0, 255)
    return Color.argb(255, r, g, b)
}

object AiThemeColorUtils {
    fun parseOptionalHex(raw: String?): Int? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty() || clean.equals("null", ignoreCase = true) || clean == "0") return null
        val hex = clean.removePrefix("#").removePrefix("0x").removePrefix("0X")
        if (hex.length != 6 && hex.length != 8) return null
        return runCatching {
            val parsed = hex.toLong(16)
            if (hex.length == 6) {
                (0xFF000000L or parsed).toInt()
            } else {
                parsed.toInt()
            }
        }.getOrNull()
    }

    fun parseHexColor(raw: String?, fallback: Int): Int =
        parseOptionalHex(raw) ?: fallback

    fun toHexString(color: Int, includeAlpha: Boolean = false): String =
        if (includeAlpha) {
            String.format("#%08X", color)
        } else {
            String.format("#%06X", color and 0x00FFFFFF)
        }

    fun relativeLuminance(color: Int): Double {
        fun lin(c: Int): Double {
            val s = c / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * lin(Color.red(color)) +
            0.7152 * lin(Color.green(color)) +
            0.0722 * lin(Color.blue(color))
    }

    fun contrastRatio(fg: Int, bg: Int): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val hi = max(l1, l2)
        val lo = min(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }

    fun ensureReadableTextColor(
        desiredText: Int,
        surfaceColor: Int,
        fallbackLight: Int = 0xFFF7F9FF.toInt(),
        fallbackDark: Int = 0xFF141824.toInt(),
    ): Int {
        val opaqueText = withAlpha(desiredText, 255)
        if (contrastRatio(opaqueText, surfaceColor) >= 4.2) return opaqueText
        val lightRatio = contrastRatio(fallbackLight, surfaceColor)
        val darkRatio = contrastRatio(fallbackDark, surfaceColor)
        return if (lightRatio >= darkRatio) fallbackLight else fallbackDark
    }

    fun ensureOnAccentColor(desiredOnAccent: Int, accent: Int): Int {
        val opaque = withAlpha(desiredOnAccent, 255)
        if (contrastRatio(opaque, accent) >= 3.6) return opaque
        val white = 0xFFFFFFFF.toInt()
        val dark = 0xFF0E121B.toInt()
        return if (contrastRatio(white, accent) >= contrastRatio(dark, accent)) white else dark
    }

    fun ensureReadableHintColor(desiredHint: Int, safeText: Int, surfaceColor: Int): Int {
        val opaqueHint = withAlpha(desiredHint, 255)
        if (contrastRatio(opaqueHint, surfaceColor) >= 2.8) return opaqueHint
        return mixColor(safeText, surfaceColor, 0.34f)
    }
}

object AiThemeStore {
    private const val PREFS = "bk"
    private const val KEY_LIST = "ai_generated_themes_v1"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun newId(): String = "${Themes.AI_ID_PREFIX}${UUID.randomUUID().toString().take(8)}"

    fun listThemes(ctx: Context): List<AiGeneratedTheme> {
        val raw = prefs(ctx).getString(KEY_LIST, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(AiGeneratedTheme.fromJson(obj))
                }
            }
        }.getOrElse { emptyList() }
    }

    fun byId(ctx: Context, id: String?): AiGeneratedTheme? {
        if (id.isNullOrBlank()) return null
        return listThemes(ctx).firstOrNull { it.id == id }
    }

    private fun writeAll(ctx: Context, list: List<AiGeneratedTheme>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.normalized().toJson()) }
        prefs(ctx).edit().putString(KEY_LIST, arr.toString()).apply()
    }

    fun saveTheme(ctx: Context, theme: AiGeneratedTheme): AiGeneratedTheme {
        val now = System.currentTimeMillis()
        val clean = theme.copy(
            createdAtMs = if (theme.createdAtMs > 0L) theme.createdAtMs else now,
            updatedAtMs = now,
        ).normalized()
        val current = listThemes(ctx).toMutableList()
        val idx = current.indexOfFirst { it.id == clean.id }
        if (idx >= 0) {
            current[idx] = clean
        } else {
            current.add(0, clean)
        }
        writeAll(ctx, current)
        return clean
    }

    fun renameTheme(ctx: Context, id: String, newName: String): AiGeneratedTheme? {
        val cleanName = newName.trim()
        if (cleanName.isEmpty()) return null
        val existing = byId(ctx, id) ?: return null
        return saveTheme(ctx, existing.copy(name = cleanName))
    }

    fun duplicateTheme(ctx: Context, id: String, isBn: Boolean): AiGeneratedTheme? {
        val existing = byId(ctx, id) ?: return null
        val suffix = if (isBn) " (কপি)" else " (Copy)"
        val baseName = existing.name.take(28 - suffix.length)
        val now = System.currentTimeMillis()
        val copy = existing.copy(
            id = newId(),
            name = "$baseName$suffix",
            createdAtMs = now,
            updatedAtMs = now,
        )
        return saveTheme(ctx, copy)
    }

    fun deleteTheme(ctx: Context, id: String): Boolean {
        val current = listThemes(ctx).toMutableList()
        val removed = current.removeAll { it.id == id }
        if (removed) {
            writeAll(ctx, current)
            if (ThemeStore.selectedId(ctx) == id) {
                ThemeStore.setSelectedId(ctx, Themes.AUTO_ID)
            }
        }
        return removed
    }
}
