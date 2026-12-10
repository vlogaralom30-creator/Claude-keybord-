package com.emokeys.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.emokeys.app.robot.EmoForm
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * Gemini-powered AI Theme Chat Architect, Generator & Iterative Refiner.
 * Supports:
 *  - Multi-turn conversational theme co-design ("discuss -> preview -> refine -> ready")
 *  - Long-term user style memory & per-session chat history
 *  - Hardened structured JSON parsing (thinkingBudget=0 + maxOutputTokens=4096 + tolerant recovery)
 *
 * Uses existing [GeminiConfig] + [GeminiCommandInterpreter.executeWithAutoRoutingSync]
 * multi-key auto-routing; never produces fake/mock themes when API keys or network fail.
 */
object GeminiThemeDesigner {

    private val worker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    enum class AiBuildStage(val labelEn: String, val labelBn: String) {
        READING_MEMORY("Analyzing style memory & request", "পছন্দের মেমোরি ও নির্দেশনা বিশ্লেষণ করছি"),
        DESIGNING_SYSTEM("Designing palette & 2D/3D/4D key material", "রঙ ও ২ডি/৩ডি/৪ডি বাটন মেটেরিয়াল সাজাচ্ছি"),
        CODING_LAYERS("Writing procedural shader & animation code", "কাস্টম শেডার ও অ্যানিমেশন কোড লিখছি"),
        COMPILING_PREVIEW("Auditing contrast & compiling live keyboard", "কনট্রাস্ট যাচাই ও লাইভ কিবোর্ড কম্পাইল করছি");

        fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn
    }

    data class GenerationOutcome(
        val ok: Boolean,
        val theme: AiGeneratedTheme? = null,
        val errorMessage: String? = null,
        val modelUsed: String? = null,
        val keyLabelUsed: String? = null,
        val rotatedFromLabel: String? = null,
    )

    data class ChatOutcome(
        val ok: Boolean,
        val replyText: String = "",
        val updatedTheme: AiGeneratedTheme? = null,
        val shouldUpdateTheme: Boolean = false,
        val quickSuggestions: List<String> = emptyList(),
        val newMemoryNote: String? = null,
        val designCodeSnippet: String? = null,
        val selectedPhotoWallpaperId: String? = null,
        val selectedPhotoWallpaperTitle: String? = null,
        val selectedPhotoWallpaperPosterPath: String? = null,
        val errorMessage: String? = null,
        val modelUsed: String? = null,
        val keyLabelUsed: String? = null,
        val rotatedFromLabel: String? = null,
    )

    data class StarterMood(
        val id: String,
        val titleEn: String,
        val titleBn: String,
        val prompt: String,
        val preview: AiGeneratedTheme,
    ) {
        fun title(isBn: Boolean): String = if (isBn) titleBn else titleEn
    }

    fun starterMoods(): List<StarterMood> = listOf(
        StarterMood(
            id = "pink_lightning",
            titleEn = "Pink Lightning",
            titleBn = "পিংক বজ্রপাত",
            prompt = "4D reactive dark neon pink & violet keyboard with extruded keycaps, touch shockwaves, stacked lightning filaments, and rising electric embers",
            preview = AiGeneratedTheme(
                id = "${Themes.AI_ID_PREFIX}starter_pink_lightning",
                name = "Pink Lightning 4D",
                emoji = "⚡",
                promptSummary = "4D reactive keys + layered lightning & embers",
                dark = true,
                style = KeyStyle.NEON,
                effect = KeyEffects.Kind.NEON_PULSE,
                bg = 0xFF0B0514.toInt(),
                bgTop = 0xFF1D0724.toInt(),
                bgBottom = 0xFF06020B.toInt(),
                key = 0xFF1A0D29.toInt(),
                keyAlphaPct = 76,
                fn = 0xFF12071D.toInt(),
                shadow = 0xCC000000.toInt(),
                text = 0xFFFFF0FA.toInt(),
                hint = 0xFFFF9BD6.toInt(),
                press = 0xFFFF2BD6.toInt(),
                accent = 0xFFFF2BD6.toInt(),
                onAccent = 0xFFFFFFFF.toInt(),
                border = 0xFFFF5CE1.toInt(),
                borderDp = 1.5f,
                radiusDp = 10f,
                shadowDp = 2.6f,
                bgDimPct = 6,
                wallpaper = AiWallpaperSpec(
                    pattern = AiWallpaperPattern.LIGHTNING_BOLTS,
                    primaryHex = 0xFFFF2BD6.toInt(),
                    secondaryHex = 0xFF9C4DFF.toInt(),
                    animSpeed = 1.25f,
                    density = 0.75f,
                    glowIntensity = 0.90f,
                ),
                procedural = ProceduralDesignSpec(
                    dimensionMode = ThemeDimensionMode.DIM_4D,
                    keyGlowSpread = 0.85f,
                    keyShimmerSpeed = 1.25f,
                    reactiveShockwaveStrength = 0.90f,
                    codeSummary = "4D neon storm: radial plasma core + reactive lightning + rising pink sparks",
                    layers = listOf(
                        ProceduralLayerSpec(
                            kind = ProceduralLayerKind.RADIAL_ORB,
                            primaryHex = 0xFFFF2BD6.toInt(),
                            secondaryHex = 0xFF6B2CFF.toInt(),
                            x = 0.5f,
                            y = 0.55f,
                            scale = 1.35f,
                            alpha = 0.55f,
                            speed = 0.8f,
                            touchReactive = true,
                        ),
                        ProceduralLayerSpec(
                            kind = ProceduralLayerKind.LIGHTNING_FILAMENT,
                            primaryHex = 0xFFFF5CE1.toInt(),
                            secondaryHex = 0xFF9C4DFF.toInt(),
                            scale = 1.1f,
                            alpha = 0.82f,
                            speed = 1.3f,
                            density = 0.72f,
                            strokeDp = 1.9f,
                            touchReactive = true,
                        ),
                        ProceduralLayerSpec(
                            kind = ProceduralLayerKind.SPARK_EMBERS,
                            primaryHex = 0xFFFF88E8.toInt(),
                            secondaryHex = 0xFF00E5FF.toInt(),
                            scale = 1.0f,
                            alpha = 0.78f,
                            speed = 1.1f,
                            density = 0.65f,
                            touchReactive = true,
                        ),
                    ),
                ),
            ).normalized(),
        ),
        StarterMood(
            id = "cyber_neon",
            titleEn = "Cyber Neon",
            titleBn = "সাইবার নিওন",
            prompt = "Dark cyberpunk neon keyboard with electric cyan and magenta borders, neon grid animated wallpaper, glowing neon pulse key press effect",
            preview = AiGeneratedTheme(
                id = "${Themes.AI_ID_PREFIX}starter_cyber",
                name = "Cyber Neon",
                emoji = "🌐",
                promptSummary = "Cyberpunk cyan & magenta neon grid",
                dark = true,
                style = KeyStyle.NEON,
                effect = KeyEffects.Kind.NEON_PULSE,
                bg = 0xFF070914.toInt(),
                bgTop = 0xFF130B29.toInt(),
                bgBottom = 0xFF050711.toInt(),
                key = 0xFF10152B.toInt(),
                keyAlphaPct = 82,
                fn = 0xFF0A0E1F.toInt(),
                shadow = 0xCC000000.toInt(),
                text = 0xFFEBF9FF.toInt(),
                hint = 0xFF7AD9F5.toInt(),
                press = 0xFF00E5FF.toInt(),
                accent = 0xFFFF2BD6.toInt(),
                onAccent = 0xFFFFFFFF.toInt(),
                border = 0xFF00E5FF.toInt(),
                borderDp = 1.5f,
                radiusDp = 9f,
                shadowDp = 0f,
                bgDimPct = 10,
                wallpaper = AiWallpaperSpec(
                    pattern = AiWallpaperPattern.NEON_GRID,
                    primaryHex = 0xFF00E5FF.toInt(),
                    secondaryHex = 0xFFFF2BD6.toInt(),
                    animSpeed = 1.2f,
                    density = 0.72f,
                    glowIntensity = 0.85f,
                ),
                procedural = ProceduralDesignSpec(
                    dimensionMode = ThemeDimensionMode.GLOWING,
                    keyGlowSpread = 0.88f,
                    keyShimmerSpeed = 1.1f,
                    reactiveShockwaveStrength = 0.75f,
                    codeSummary = "Glowing cyber synthwave grid + hex mesh pulse",
                    layers = listOf(
                        ProceduralLayerSpec(
                            kind = ProceduralLayerKind.HEX_MESH,
                            primaryHex = 0xFF00E5FF.toInt(),
                            secondaryHex = 0xFFFF2BD6.toInt(),
                            alpha = 0.45f,
                            speed = 0.9f,
                            density = 0.55f,
                            touchReactive = true,
                        ),
                    ),
                ),
            ).normalized(),
        ),
        StarterMood(
            id = "crystal_frost_3d",
            titleEn = "Crystal Frost 3D",
            titleBn = "৩ডি ক্রিস্টাল তুষার",
            prompt = "3D extruded frosted ice & sapphire crystal keyboard with translucent keycaps, refractive 3D prism shards, gentle drifting snow crystals, and cloud pop press FX",
            preview = AiGeneratedTheme(
                id = "${Themes.AI_ID_PREFIX}starter_crystal_frost",
                name = "Crystal Frost 3D",
                emoji = "💎",
                promptSummary = "3D extruded frost glass + prism shards & snow",
                dark = true,
                style = KeyStyle.THREED,
                effect = KeyEffects.Kind.CLOUD_POP,
                bg = 0xFF071324.toInt(),
                bgTop = 0xFF0D2744.toInt(),
                bgBottom = 0xFF040B16.toInt(),
                key = 0xFF133352.toInt(),
                keyAlphaPct = 78,
                fn = 0xFF0B223B.toInt(),
                shadow = 0xCC020710.toInt(),
                text = 0xFFF0FAFF.toInt(),
                hint = 0xFF9AE0FF.toInt(),
                press = 0xFF5CE1FF.toInt(),
                accent = 0xFF38E8FF.toInt(),
                onAccent = 0xFF031B26.toInt(),
                border = 0xFFA6F0FF.toInt(),
                borderDp = 1.2f,
                radiusDp = 11f,
                shadowDp = 3.6f,
                bgDimPct = 6,
                wallpaper = AiWallpaperSpec(
                    pattern = AiWallpaperPattern.STARFIELD,
                    primaryHex = 0xFF7CE8FF.toInt(),
                    secondaryHex = 0xFFFFFFFF.toInt(),
                    animSpeed = 0.85f,
                    density = 0.60f,
                    glowIntensity = 0.82f,
                ),
                procedural = ProceduralDesignSpec(
                    dimensionMode = ThemeDimensionMode.DIM_3D,
                    keyGlowSpread = 0.70f,
                    keyShimmerSpeed = 0.95f,
                    reactiveShockwaveStrength = 0.55f,
                    codeSummary = "3D sapphire frost: off-center ice glow + refractive prism shards + snow drift",
                    layers = listOf(
                        ProceduralLayerSpec(
                            kind = ProceduralLayerKind.RADIAL_ORB,
                            primaryHex = 0xFF38E8FF.toInt(),
                            secondaryHex = 0xFF536DFE.toInt(),
                            x = 0.72f,
                            y = 0.28f,
                            scale = 1.3f,
                            alpha = 0.44f,
                            speed = 0.7f,
                            touchReactive = false,
                        ),
                        ProceduralLayerSpec(
                            kind = ProceduralLayerKind.PRISM_SHARDS,
                            primaryHex = 0xFFB8F5FF.toInt(),
                            secondaryHex = 0xFF38E8FF.toInt(),
                            alpha = 0.76f,
                            speed = 0.9f,
                            density = 0.75f,
                            strokeDp = 1.6f,
                            touchReactive = true,
                        ),
                        ProceduralLayerSpec(
                            kind = ProceduralLayerKind.SNOW_DRIFT,
                            primaryHex = 0xFFFFFFFF.toInt(),
                            secondaryHex = 0xFF9AE0FF.toInt(),
                            alpha = 0.72f,
                            speed = 0.85f,
                            density = 0.70f,
                            touchReactive = false,
                        ),
                    ),
                ),
            ).normalized(),
        ),
        StarterMood(
            id = "laser_arena_4d",
            titleEn = "Laser Arena 4D",
            titleBn = "লেজার অ্যারেনা ৪ডি",
            prompt = "4D kinetic cyber stage keyboard with glowing neon glass keys, sweeping laser spotlight beams, touch-reactive sonar shockwaves, and rising sparks",
            preview = AiGeneratedTheme(
                id = "${Themes.AI_ID_PREFIX}starter_laser_arena",
                name = "Laser Arena 4D",
                emoji = "🔦",
                promptSummary = "4D sonar shockwaves + sweeping cyber lasers",
                dark = true,
                style = KeyStyle.NEON,
                effect = KeyEffects.Kind.NEON_PULSE,
                bg = 0xFF080412.toInt(),
                bgTop = 0xFF1A0826.toInt(),
                bgBottom = 0xFF04020A.toInt(),
                key = 0xFF160B24.toInt(),
                keyAlphaPct = 72,
                fn = 0xFF0E0618.toInt(),
                shadow = 0xCC000000.toInt(),
                text = 0xFFF9F2FF.toInt(),
                hint = 0xFF93F0FF.toInt(),
                press = 0xFF00F0FF.toInt(),
                accent = 0xFFFF3366.toInt(),
                onAccent = 0xFFFFFFFF.toInt(),
                border = 0xFF00F0FF.toInt(),
                borderDp = 1.5f,
                radiusDp = 9f,
                shadowDp = 2.4f,
                bgDimPct = 8,
                wallpaper = AiWallpaperSpec(
                    pattern = AiWallpaperPattern.NONE,
                    primaryHex = 0xFFFF3366.toInt(),
                    secondaryHex = 0xFF00F0FF.toInt(),
                    animSpeed = 1.25f,
                    density = 0.75f,
                    glowIntensity = 0.92f,
                ),
                procedural = ProceduralDesignSpec(
                    dimensionMode = ThemeDimensionMode.DIM_4D,
                    keyGlowSpread = 0.90f,
                    keyShimmerSpeed = 1.35f,
                    reactiveShockwaveStrength = 0.95f,
                    codeSummary = "4D concert stage: sweeping crimson/cyan laser beams + tap-reactive sonar rings",
                    layers = listOf(
                        ProceduralLayerSpec(
                            kind = ProceduralLayerKind.LASER_BEAMS,
                            primaryHex = 0xFFFF3366.toInt(),
                            secondaryHex = 0xFF00F0FF.toInt(),
                            alpha = 0.78f,
                            speed = 1.25f,
                            density = 0.80f,
                            strokeDp = 1.8f,
                            touchReactive = true,
                        ),
                        ProceduralLayerSpec(
                            kind = ProceduralLayerKind.RIPPLE_RINGS,
                            primaryHex = 0xFF00F0FF.toInt(),
                            secondaryHex = 0xFFFF3366.toInt(),
                            x = 0.30f,
                            y = 0.65f,
                            alpha = 0.74f,
                            speed = 1.15f,
                            density = 0.70f,
                            strokeDp = 1.7f,
                            touchReactive = true,
                        ),
                        ProceduralLayerSpec(
                            kind = ProceduralLayerKind.SPARK_EMBERS,
                            primaryHex = 0xFFFF6E91.toInt(),
                            secondaryHex = 0xFF66F7FF.toInt(),
                            alpha = 0.68f,
                            speed = 1.1f,
                            density = 0.58f,
                            touchReactive = true,
                        ),
                    ),
                ),
            ).normalized(),
        ),
        StarterMood(
            id = "sakura_breeze",
            titleEn = "Sakura Glass",
            titleBn = "সাকুরা গ্লাস",
            prompt = "Soft pastel sakura cherry blossom glass keys on warm pink sky gradient with gentle falling sakura petals animation and cloud pop press effect",
            preview = AiGeneratedTheme(
                id = "${Themes.AI_ID_PREFIX}starter_sakura",
                name = "Sakura Breeze",
                emoji = "🌸",
                promptSummary = "Pastel glass with falling sakura petals",
                dark = false,
                style = KeyStyle.GLASS,
                effect = KeyEffects.Kind.CLOUD_POP,
                bg = 0xFFFFEBF2.toInt(),
                bgTop = 0xFFFFF4F8.toInt(),
                bgBottom = 0xFFFFD4E3.toInt(),
                key = 0xFFFFFFFF.toInt(),
                keyAlphaPct = 76,
                fn = 0xFFFAD0DF.toInt(),
                shadow = 0x44D47A9A.toInt(),
                text = 0xFF4A1E31.toInt(),
                hint = 0xFF965A73.toInt(),
                press = 0xFFFF7AA8.toInt(),
                accent = 0xFFEC407A.toInt(),
                onAccent = 0xFFFFFFFF.toInt(),
                border = 0xFFFF9EBE.toInt(),
                borderDp = 1.0f,
                radiusDp = 12f,
                shadowDp = 1.2f,
                bgDimPct = 0,
                wallpaper = AiWallpaperSpec(
                    pattern = AiWallpaperPattern.SAKURA_PETALS,
                    primaryHex = 0xFFFF7EB3.toInt(),
                    secondaryHex = 0xFFFFC1D9.toInt(),
                    animSpeed = 0.9f,
                    density = 0.70f,
                    glowIntensity = 0.65f,
                ),
            ).normalized(),
        ),
        StarterMood(
            id = "threed_aurora",
            titleEn = "3D Aurora",
            titleBn = "৩ডি অরোরা",
            prompt = "Rich 3D tactile extruded violet and teal keyboard with flowing northern aurora waves wallpaper and star spark key effect",
            preview = AiGeneratedTheme(
                id = "${Themes.AI_ID_PREFIX}starter_aurora",
                name = "3D Aurora",
                emoji = "🌌",
                promptSummary = "Tactile 3D keys + aurora waves",
                dark = true,
                style = KeyStyle.THREED,
                effect = KeyEffects.Kind.STAR_SPARK,
                bg = 0xFF0A1022.toInt(),
                bgTop = 0xFF141E3E.toInt(),
                bgBottom = 0xFF070B18.toInt(),
                key = 0xFF1E294D.toInt(),
                keyAlphaPct = 92,
                fn = 0xFF161E38.toInt(),
                shadow = 0xCC040712.toInt(),
                text = 0xFFF2F8FF.toInt(),
                hint = 0xFF9AC6F0.toInt(),
                press = 0xFF4FFFB0.toInt(),
                accent = 0xFF7C4DFF.toInt(),
                onAccent = 0xFFFFFFFF.toInt(),
                border = 0xFF5CE1E6.toInt(),
                borderDp = 0.8f,
                radiusDp = 10f,
                shadowDp = 3.4f,
                bgDimPct = 8,
                wallpaper = AiWallpaperSpec(
                    pattern = AiWallpaperPattern.AURORA_WAVES,
                    primaryHex = 0xFF5CE1E6.toInt(),
                    secondaryHex = 0xFF9B6BFF.toInt(),
                    animSpeed = 1.0f,
                    density = 0.75f,
                    glowIntensity = 0.80f,
                ),
            ).normalized(),
        ),
        StarterMood(
            id = "amoled_starfield",
            titleEn = "AMOLED Stars",
            titleBn = "অ্যামোলেড তারা",
            prompt = "Pure deep space AMOLED black keyboard with crisp glass key rims, emerald cyan accent, and twinkling starfield wallpaper",
            preview = AiGeneratedTheme(
                id = "${Themes.AI_ID_PREFIX}starter_stars",
                name = "AMOLED Stars",
                emoji = "✨",
                promptSummary = "Deep black + twinkling starfield",
                dark = true,
                style = KeyStyle.TRANSPARENT,
                effect = KeyEffects.Kind.STAR_SPARK,
                bg = 0xFF020307.toInt(),
                bgTop = 0xFF050814.toInt(),
                bgBottom = 0xFF000000.toInt(),
                key = 0xFF121828.toInt(),
                keyAlphaPct = 36,
                fn = 0xFF0D111C.toInt(),
                shadow = 0x99000000.toInt(),
                text = 0xFFF7FAFF.toInt(),
                hint = 0xFF9AB4D6.toInt(),
                press = 0xFF00E5A0.toInt(),
                accent = 0xFF00E5A0.toInt(),
                onAccent = 0xFF031C14.toInt(),
                border = 0xFF45FFD0.toInt(),
                borderDp = 1.1f,
                radiusDp = 11f,
                shadowDp = 0f,
                bgDimPct = 5,
                wallpaper = AiWallpaperSpec(
                    pattern = AiWallpaperPattern.STARFIELD,
                    primaryHex = 0xFF45FFD0.toInt(),
                    secondaryHex = 0xFF8AB4FF.toInt(),
                    animSpeed = 0.9f,
                    density = 0.80f,
                    glowIntensity = 0.85f,
                ),
            ).normalized(),
        ),
        StarterMood(
            id = "retro_matrix",
            titleEn = "Retro Matrix",
            titleBn = "রেট্রো ম্যাট্রিক্স",
            prompt = "Pixel arcade monospace keyboard with emerald green matrix code rain animated wallpaper and flash press effect",
            preview = AiGeneratedTheme(
                id = "${Themes.AI_ID_PREFIX}starter_matrix",
                name = "Retro Matrix",
                emoji = "🕹️",
                promptSummary = "Pixel keys + Matrix rain",
                dark = true,
                style = KeyStyle.PIXEL,
                effect = KeyEffects.Kind.FLASH,
                bg = 0xFF050F08.toInt(),
                bgTop = 0xFF081A0E.toInt(),
                bgBottom = 0xFF020804.toInt(),
                key = 0xFF0F2617.toInt(),
                keyAlphaPct = 90,
                fn = 0xFF0A1B10.toInt(),
                shadow = 0xFF010402.toInt(),
                text = 0xFFAEFFC4.toInt(),
                hint = 0xFF55C47B.toInt(),
                press = 0xFF00FF6A.toInt(),
                accent = 0xFF00E676.toInt(),
                onAccent = 0xFF02200D.toInt(),
                border = 0xFF00E676.toInt(),
                borderDp = 1.9f,
                radiusDp = 4f,
                shadowDp = 2.2f,
                monoFont = true,
                bgDimPct = 14,
                wallpaper = AiWallpaperSpec(
                    pattern = AiWallpaperPattern.MATRIX_RAIN,
                    primaryHex = 0xFF00E676.toInt(),
                    secondaryHex = 0xFF80FFBA.toInt(),
                    animSpeed = 1.15f,
                    density = 0.72f,
                    glowIntensity = 0.78f,
                ),
            ).normalized(),
        ),
    )

    // ---------------- Multi-Turn Conversational Chat Architect ----------------

    fun chatStep(
        ctx: Context,
        userMessage: String,
        history: List<AiThemeChatTurn>,
        currentDraft: AiGeneratedTheme,
        memoryNotes: List<AiThemeMemoryNote>,
        includeLayout: Boolean,
        pairedEmoForm: EmoForm?,
        attachedMedia: AttachedAiMedia? = null,
        transport: GeminiCommandInterpreter.Transport? = null,
        onStage: ((AiBuildStage) -> Unit)? = null,
        onResult: (ChatOutcome) -> Unit,
    ) {
        val appCtx = ctx.applicationContext
        val doneFlag = java.util.concurrent.atomic.AtomicBoolean(false)
        val highestOrdinal = java.util.concurrent.atomic.AtomicInteger(-1)
        fun emitStage(stage: AiBuildStage) {
            if (doneFlag.get()) return
            val prev = highestOrdinal.get()
            if (stage.ordinal > prev && highestOrdinal.compareAndSet(prev, stage.ordinal)) {
                onStage?.invoke(stage)
            }
        }
        mainHandler.post { emitStage(AiBuildStage.READING_MEMORY) }
        mainHandler.postDelayed({ emitStage(AiBuildStage.DESIGNING_SYSTEM) }, 450L)
        mainHandler.postDelayed({ emitStage(AiBuildStage.CODING_LAYERS) }, 1150L)

        worker.execute {
            val outcome = chatStepSync(
                ctx = appCtx,
                userMessage = userMessage,
                history = history,
                currentDraft = currentDraft,
                memoryNotes = memoryNotes,
                includeLayout = includeLayout,
                pairedEmoForm = pairedEmoForm,
                attachedMedia = attachedMedia,
                transport = transport,
                onStage = { stage ->
                    mainHandler.post { emitStage(stage) }
                },
            )
            doneFlag.set(true)
            mainHandler.post { onResult(outcome) }
        }
    }

    internal fun chatStepSync(
        ctx: Context,
        userMessage: String,
        history: List<AiThemeChatTurn>,
        currentDraft: AiGeneratedTheme,
        memoryNotes: List<AiThemeMemoryNote>,
        includeLayout: Boolean,
        pairedEmoForm: EmoForm?,
        attachedMedia: AttachedAiMedia? = null,
        transport: GeminiCommandInterpreter.Transport? = null,
        onStage: ((AiBuildStage) -> Unit)? = null,
    ): ChatOutcome {
        val rawTrimmed = userMessage.trim()
        val isBn = AppLocale.isBangla(ctx)
        if (rawTrimmed.isEmpty() && attachedMedia == null) {
            return ChatOutcome(
                ok = false,
                errorMessage = if (isBn) "AI-কে আপনার পছন্দের ডিজাইন বা পরিবর্তন লিখে বলুন বা ছবি/ভিডিও দিন।" else "Write a message or attach a photo/video for AI.",
            )
        }
        val cleanMsg = rawTrimmed.ifBlank {
            if (attachedMedia?.applyAsBackdrop == true) {
                if (attachedMedia.isVideo) {
                    "Set up this attached video as a custom looping keyboard wallpaper with harmonious translucent keys, matching colors, glow, and procedural animations."
                } else {
                    "Set up this attached photo as a custom keyboard wallpaper with harmonious translucent keys, matching colors, glow, and procedural animations."
                }
            } else {
                "Inspect the attached visual media carefully and craft a custom theme (colors, key style, lighting, procedural animation layers) matching its exact look and mood."
            }
        }

        onStage?.invoke(AiBuildStage.READING_MEMORY)
        val photoCatalogItems = runCatching {
            PhotoWallpaperRepository.getCatalogBestEffortSync(ctx).items
        }.getOrElse { emptyList() }
        val primaryJson = buildChatRequestBody(
            userMessage = cleanMsg,
            history = history,
            currentDraft = currentDraft,
            memoryNotes = memoryNotes,
            includeLayout = includeLayout,
            pairedEmoForm = pairedEmoForm,
            attachedMedia = attachedMedia,
            photoCatalogItems = photoCatalogItems,
            useSchema = true,
            disableThinking = true,
        )
        val fallbackJson = buildChatRequestBody(
            userMessage = cleanMsg,
            history = history,
            currentDraft = currentDraft,
            memoryNotes = memoryNotes,
            includeLayout = includeLayout,
            pairedEmoForm = pairedEmoForm,
            attachedMedia = attachedMedia,
            photoCatalogItems = photoCatalogItems,
            useSchema = false,
            disableThinking = false,
        )

        onStage?.invoke(AiBuildStage.DESIGNING_SYSTEM)
        val res = GeminiCommandInterpreter.executeWithAutoRoutingSync(
            ctx = ctx,
            primaryBodyJson = primaryJson,
            transport = transport ?: defaultPublicTransportProxy(),
            fallbackBodyJson = fallbackJson,
            preferFastLite = false,
        )
        onStage?.invoke(AiBuildStage.CODING_LAYERS)
        val parsed = parseChatOutcome(
            ctx = ctx,
            isBn = isBn,
            res = res,
            currentDraft = currentDraft,
            explicitEmoForm = pairedEmoForm,
            includeLayout = includeLayout,
            attachedMedia = attachedMedia,
        )
        onStage?.invoke(AiBuildStage.COMPILING_PREVIEW)
        return parsed
    }

    // ---------------- Direct One-Shot Generate & Refine (Backwards Compatible) ----------------

    fun generateTheme(
        ctx: Context,
        prompt: String,
        includeLayout: Boolean,
        pairedEmoForm: EmoForm?,
        transport: GeminiCommandInterpreter.Transport? = null,
        onResult: (GenerationOutcome) -> Unit,
    ) {
        val appCtx = ctx.applicationContext
        worker.execute {
            val outcome = generateThemeSync(
                ctx = appCtx,
                prompt = prompt,
                includeLayout = includeLayout,
                pairedEmoForm = pairedEmoForm,
                transport = transport,
            )
            mainHandler.post { onResult(outcome) }
        }
    }

    fun refineTheme(
        ctx: Context,
        currentTheme: AiGeneratedTheme,
        instruction: String,
        includeLayout: Boolean,
        transport: GeminiCommandInterpreter.Transport? = null,
        onResult: (GenerationOutcome) -> Unit,
    ) {
        val appCtx = ctx.applicationContext
        worker.execute {
            val outcome = refineThemeSync(
                ctx = appCtx,
                currentTheme = currentTheme,
                instruction = instruction,
                includeLayout = includeLayout,
                transport = transport,
            )
            mainHandler.post { onResult(outcome) }
        }
    }

    internal fun generateThemeSync(
        ctx: Context,
        prompt: String,
        includeLayout: Boolean,
        pairedEmoForm: EmoForm?,
        transport: GeminiCommandInterpreter.Transport? = null,
    ): GenerationOutcome {
        val cleanPrompt = prompt.trim()
        val isBn = AppLocale.isBangla(ctx)
        if (cleanPrompt.isEmpty()) {
            return GenerationOutcome(
                ok = false,
                errorMessage = if (isBn) "থিমের ধরন, রঙ বা অ্যানিমেশন সম্পর্কে লিখুন।" else "Describe the style, colors, or animation you want.",
            )
        }
        val userContent = buildGenerateUserPrompt(cleanPrompt, includeLayout, pairedEmoForm)
        val requestJson = buildRequestBody(
            userContent = userContent,
            useSchema = true,
            disableThinking = true,
        )
        val fallbackJson = buildRequestBody(
            userContent = userContent,
            useSchema = false,
            disableThinking = false,
        )
        val res = GeminiCommandInterpreter.executeWithAutoRoutingSync(
            ctx = ctx,
            primaryBodyJson = requestJson,
            transport = transport ?: defaultPublicTransportProxy(),
            fallbackBodyJson = fallbackJson,
            preferFastLite = false,
        )
        return parseExecutionOutcome(
            isBn = isBn,
            res = res,
            preserveId = null,
            preserveCreatedMs = null,
            explicitEmoForm = pairedEmoForm,
            includeLayout = includeLayout,
        )
    }

    internal fun refineThemeSync(
        ctx: Context,
        currentTheme: AiGeneratedTheme,
        instruction: String,
        includeLayout: Boolean,
        transport: GeminiCommandInterpreter.Transport? = null,
    ): GenerationOutcome {
        val cleanInst = instruction.trim()
        val isBn = AppLocale.isBangla(ctx)
        if (cleanInst.isEmpty()) {
            return GenerationOutcome(
                ok = false,
                errorMessage = if (isBn) "কী পরিবর্তন করতে চান তা লিখুন।" else "Describe what you want to adjust.",
            )
        }
        val userPrompt = buildRefineUserPrompt(currentTheme, cleanInst, includeLayout)
        val requestJson = buildRequestBody(userContent = userPrompt, useSchema = true, disableThinking = true)
        val fallbackJson = buildRequestBody(userContent = userPrompt, useSchema = false, disableThinking = false)
        val res = GeminiCommandInterpreter.executeWithAutoRoutingSync(
            ctx = ctx,
            primaryBodyJson = requestJson,
            transport = transport ?: defaultPublicTransportProxy(),
            fallbackBodyJson = fallbackJson,
            preferFastLite = true,
        )
        return parseExecutionOutcome(
            isBn = isBn,
            res = res,
            preserveId = currentTheme.id,
            preserveCreatedMs = currentTheme.createdAtMs,
            explicitEmoForm = currentTheme.pairedEmoForm,
            includeLayout = includeLayout,
        )
    }

    // ---------------- Parsing & JSON Recovery ----------------

    private fun parseChatOutcome(
        ctx: Context,
        isBn: Boolean,
        res: GeminiCommandInterpreter.ExecutionOutcome,
        currentDraft: AiGeneratedTheme,
        explicitEmoForm: EmoForm?,
        includeLayout: Boolean,
        attachedMedia: AttachedAiMedia? = null,
    ): ChatOutcome {
        if (!res.ok || res.text.isNullOrBlank()) {
            val msg = if (isBn) {
                res.errorBn ?: "AI-এর সাথে কথা বলা যায়নি।"
            } else {
                res.errorEn ?: "Could not reach AI Theme Designer."
            }
            return ChatOutcome(ok = false, errorMessage = msg)
        }

        val rawText = res.text.trim()
        val obj = runCatching { extractFirstJsonObject(rawText) }.getOrNull()
        if (obj == null) {
            val prose = GeminiCommandInterpreter.stripJsonFences(rawText)
            if (prose.isNotBlank() && !prose.startsWith("{")) {
                return ChatOutcome(
                    ok = true,
                    replyText = prose.take(800),
                    updatedTheme = null,
                    shouldUpdateTheme = false,
                    quickSuggestions = if (isBn) {
                        listOf("✨ এটাই রেডি করো", "⚡ আরও নিওন গ্লো দাও")
                    } else {
                        listOf("✨ Build this now", "⚡ Make it glow more")
                    },
                    modelUsed = res.modelUsed,
                    keyLabelUsed = res.keyLabelUsed,
                    rotatedFromLabel = res.rotatedFromLabel,
                )
            }
            return ChatOutcome(
                ok = false,
                errorMessage = if (isBn) {
                    "AI-এর উত্তর পড়া যায়নি, আবার চেষ্টা করুন।"
                } else {
                    "Could not read AI designer response, please try again."
                },
            )
        }

        val reply = obj.optString("reply").trim().ifBlank {
            obj.optString("message").trim()
        }.ifBlank {
            if (isBn) "নতুন ডিজাইন প্রিভিউতে আপডেট করেছি — দেখুন কেমন লাগছে!"
            else "Updated your live keyboard preview — let me know what you'd like to tweak!"
        }

        val suggestionsArr = obj.optJSONArray("suggestions")
        val suggestions = buildList {
            if (suggestionsArr != null) {
                for (i in 0 until suggestionsArr.length()) {
                    val s = suggestionsArr.optString(i).trim()
                    if (s.isNotEmpty()) add(s.take(44))
                }
            }
        }.take(4)

        val memoryNote = obj.optString("memoryNote").trim().takeIf {
            it.length >= 3 && !it.equals("null", ignoreCase = true)
        }?.take(180)

        val hasExplicitFlag = obj.has("shouldUpdateTheme")
        val shouldApplyFlag = obj.optBoolean("shouldUpdateTheme", false)
        val themeNode = obj.optJSONObject("theme")
            ?: obj.optJSONObject("design")
            ?: if (obj.has("bg") || obj.has("style") || obj.has("wallpaper")) obj else null

        val hasValidThemeFields = themeNode != null &&
            themeNode.length() >= 3 &&
            (themeNode.has("bg") || themeNode.has("key") || themeNode.has("accent") || themeNode.has("wallpaper"))

        val allowApply = hasValidThemeFields && (shouldApplyFlag || !hasExplicitFlag)
        val useAttachedAsWallpaper = attachedMedia != null && if (obj.has("useAttachedMediaAsWallpaper")) {
            obj.optBoolean("useAttachedMediaAsWallpaper", attachedMedia.applyAsBackdrop)
        } else {
            attachedMedia.applyAsBackdrop
        }
        val clearWallpaperMedia = obj.optBoolean("clearWallpaperMedia", false)
        val rawSelectedPhotoId = obj.optString("selectedPhotoWallpaperId").trim().takeIf {
            it.isNotEmpty() && !it.equals("null", ignoreCase = true)
        }

        var resolvedPhotoId: String? = null
        var resolvedPhotoTitle: String? = null
        var resolvedPhotoPoster: String? = null

        val parsedTheme = if (allowApply && themeNode != null) {
            runCatching {
                var merged = AiGeneratedTheme.fromJson(
                    obj = themeNode,
                    fallbackId = currentDraft.id,
                ).copy(
                    id = currentDraft.id,
                    createdAtMs = currentDraft.createdAtMs,
                )
                if (explicitEmoForm != null && merged.pairedEmoForm == null) {
                    merged = merged.copy(pairedEmoForm = explicitEmoForm)
                }
                if (!includeLayout && merged.layout.applyLayout && !themeNode.has("layout")) {
                    merged = merged.copy(layout = merged.layout.copy(applyLayout = false))
                }
                if (useAttachedAsWallpaper && attachedMedia != null) {
                    val translucentAlpha = if (merged.style == KeyStyle.GLASS || merged.style == KeyStyle.TRANSPARENT) {
                        merged.keyAlphaPct.coerceIn(22, 64)
                    } else {
                        merged.keyAlphaPct.coerceIn(26, 72)
                    }
                    merged = merged.copy(
                        keyAlphaPct = translucentAlpha,
                        wallpaper = merged.wallpaper.copy(
                            mediaKind = if (attachedMedia.isVideo) AiWallpaperMediaKind.VIDEO else AiWallpaperMediaKind.IMAGE,
                            mediaPath = attachedMedia.filePath,
                            mediaPosterPath = attachedMedia.posterPath.ifBlank { attachedMedia.filePath },
                            mediaOpacity = merged.wallpaper.mediaOpacity.coerceIn(0.45f, 1.0f),
                        ),
                    )
                } else if (!clearWallpaperMedia && attachedMedia == null && rawSelectedPhotoId != null) {
                    val photoItem = PhotoWallpaperRepository.findById(ctx, rawSelectedPhotoId)
                    if (photoItem != null) {
                        val mounted = AiWallpaperMediaManager.buildAttachedFromPhotoWallpaperSync(
                            ctx = ctx,
                            item = photoItem,
                            applyAsBackdrop = true,
                        )
                        if (mounted != null) {
                            resolvedPhotoId = PhotoWallpaperRepository.sanitizeId(photoItem.id)
                            resolvedPhotoTitle = photoItem.localizedTitle(isBn)
                            resolvedPhotoPoster = mounted.posterPath
                            val translucentAlpha = if (merged.style == KeyStyle.GLASS || merged.style == KeyStyle.TRANSPARENT) {
                                merged.keyAlphaPct.coerceIn(24, 60)
                            } else {
                                merged.keyAlphaPct.coerceIn(28, 68)
                            }
                            merged = merged.copy(
                                keyAlphaPct = translucentAlpha,
                                bgDimPct = merged.bgDimPct.coerceAtLeast(12).coerceIn(10, 48),
                                wallpaper = merged.wallpaper.copy(
                                    mediaKind = AiWallpaperMediaKind.IMAGE,
                                    mediaPath = mounted.filePath,
                                    mediaPosterPath = mounted.posterPath,
                                    mediaOpacity = merged.wallpaper.mediaOpacity.coerceIn(0.65f, 1.0f),
                                ),
                            )
                        }
                    }
                } else if (!clearWallpaperMedia && attachedMedia == null && currentDraft.wallpaper.hasCustomMedia()) {
                    // Preserve user's existing custom photo/video wallpaper across follow-up style edits
                    merged = merged.copy(
                        wallpaper = merged.wallpaper.copy(
                            mediaKind = currentDraft.wallpaper.mediaKind,
                            mediaPath = currentDraft.wallpaper.mediaPath,
                            mediaPosterPath = currentDraft.wallpaper.mediaPosterPath,
                            mediaOpacity = if (themeNode.optJSONObject("wallpaper")?.has("mediaOpacity") == true) {
                                merged.wallpaper.mediaOpacity
                            } else {
                                currentDraft.wallpaper.mediaOpacity
                            },
                        ),
                    )
                }
                merged.normalized()
            }.getOrNull()
        } else {
            null
        }

        val codeSnippet = if (parsedTheme != null && allowApply) {
            parsedTheme.procedural.formatCodeListing()
        } else null

        return ChatOutcome(
            ok = true,
            replyText = reply,
            updatedTheme = parsedTheme,
            shouldUpdateTheme = parsedTheme != null && allowApply,
            quickSuggestions = suggestions,
            newMemoryNote = memoryNote,
            designCodeSnippet = codeSnippet,
            selectedPhotoWallpaperId = resolvedPhotoId,
            selectedPhotoWallpaperTitle = resolvedPhotoTitle,
            selectedPhotoWallpaperPosterPath = resolvedPhotoPoster,
            modelUsed = res.modelUsed,
            keyLabelUsed = res.keyLabelUsed,
            rotatedFromLabel = res.rotatedFromLabel,
        )
    }

    private fun parseExecutionOutcome(
        isBn: Boolean,
        res: GeminiCommandInterpreter.ExecutionOutcome,
        preserveId: String?,
        preserveCreatedMs: Long?,
        explicitEmoForm: EmoForm?,
        includeLayout: Boolean,
    ): GenerationOutcome {
        if (!res.ok || res.text.isNullOrBlank()) {
            val msg = if (isBn) {
                res.errorBn ?: "AI থিম তৈরি করতে পারেনি।"
            } else {
                res.errorEn ?: "Could not generate AI theme."
            }
            return GenerationOutcome(ok = false, errorMessage = msg)
        }
        val parsed = runCatching {
            val rawObj = extractFirstJsonObject(res.text)
            val themeObj = rawObj.optJSONObject("theme") ?: rawObj.optJSONObject("design") ?: rawObj
            var theme = AiGeneratedTheme.fromJson(themeObj, fallbackId = preserveId ?: AiThemeStore.newId())
            if (preserveCreatedMs != null && preserveCreatedMs > 0L) {
                theme = theme.copy(createdAtMs = preserveCreatedMs)
            }
            if (explicitEmoForm != null && theme.pairedEmoForm == null) {
                theme = theme.copy(pairedEmoForm = explicitEmoForm)
            }
            if (!includeLayout && theme.layout.applyLayout) {
                theme = theme.copy(layout = theme.layout.copy(applyLayout = false))
            }
            theme.normalized()
        }.getOrNull()

        if (parsed == null) {
            return GenerationOutcome(
                ok = false,
                errorMessage = if (isBn) {
                    "AI থেকে পাওয়া থিম ডেটা পড়া যায়নি, আবার চেষ্টা করুন।"
                } else {
                    "Could not parse generated theme JSON, please retry."
                },
            )
        }
        return GenerationOutcome(
            ok = true,
            theme = parsed,
            modelUsed = res.modelUsed,
            keyLabelUsed = res.keyLabelUsed,
            rotatedFromLabel = res.rotatedFromLabel,
        )
    }

    internal fun extractFirstJsonObject(raw: String): JSONObject {
        val candidates = mutableListOf<String>()
        val trimmed = raw.trim()
        candidates += GeminiCommandInterpreter.stripJsonFences(trimmed)

        // Check fenced ```json ... ``` anywhere in text
        val fenceRegex = Regex("```(?:json|JSON)?\\s*([\\s\\S]*?)```")
        fenceRegex.find(trimmed)?.groupValues?.getOrNull(1)?.trim()?.let { candidates += it }

        // Slice from first '{' to last '}'
        val firstBrace = trimmed.indexOf('{')
        val lastBrace = trimmed.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            candidates += trimmed.substring(firstBrace, lastBrace + 1)
        } else if (firstBrace >= 0) {
            candidates += trimmed.substring(firstBrace)
        }

        for (candidate in candidates) {
            val cleaned = cleanJsonSyntax(candidate)
            runCatching { return unwrapThemeEnvelope(JSONObject(cleaned)) }
            runCatching {
                val arr = JSONArray(cleaned)
                if (arr.length() > 0) {
                    val obj = arr.optJSONObject(0)
                    if (obj != null) return unwrapThemeEnvelope(obj)
                }
            }
            // Attempt truncated JSON brace/quote recovery
            val repaired = repairTruncatedJson(cleaned)
            if (repaired != null) {
                runCatching { return unwrapThemeEnvelope(JSONObject(repaired)) }
            }
        }
        throw IllegalArgumentException("No valid JSON object found")
    }

    private fun unwrapThemeEnvelope(obj: JSONObject): JSONObject {
        // Note: For chat responses we preserve { "reply": ..., "theme": ... } at top level!
        if (obj.has("reply") || obj.has("shouldUpdateTheme")) return obj
        obj.optJSONObject("design")?.let { return it }
        obj.optJSONObject("data")?.let { if (it.has("bg") || it.has("key")) return it }
        return obj
    }

    private fun cleanJsonSyntax(raw: String): String {
        return raw.trim()
            .replace(Regex(",\\s*([}\\]])"), "$1")
    }

    private fun repairTruncatedJson(raw: String): String? {
        val start = raw.indexOf('{')
        if (start < 0) return null
        val sub = raw.substring(start).trimEnd()
        var inString = false
        var escaped = false
        val stack = ArrayDeque<Char>()
        for (ch in sub) {
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                when (ch) {
                    '{' -> stack.addLast('}')
                    '[' -> stack.addLast(']')
                    '}', ']' -> if (stack.isNotEmpty()) stack.removeLast()
                }
            }
        }
        if (!inString && stack.isEmpty()) return null
        val sb = StringBuilder(sub)
        if (inString) sb.append('"')
        val sanitized = sb.toString().replace(Regex(",\\s*$"), "")
        val finalSb = StringBuilder(sanitized)
        while (stack.isNotEmpty()) {
            finalSb.append(stack.removeLast())
        }
        return cleanJsonSyntax(finalSb.toString())
    }

    // ---------------- Prompt & Request Builders ----------------

    private fun buildGenerateUserPrompt(
        prompt: String,
        includeLayout: Boolean,
        pairedEmoForm: EmoForm?,
    ): String = buildString {
        appendLine("Design a complete custom Android keyboard theme for Emo Keys matching this user request:")
        appendLine("USER_REQUEST: \"$prompt\"")
        appendLine("Include layout sizing tweaks: $includeLayout")
        if (pairedEmoForm != null) {
            appendLine("User wants to pair EMO companion character: ${pairedEmoForm.name}")
        } else {
            appendLine("pairedEmoForm: empty string \"\" unless the user explicitly mentions a robot/pet mood")
        }
        appendLine("Return ONLY valid JSON following the system specification.")
    }

    private fun buildRefineUserPrompt(
        current: AiGeneratedTheme,
        instruction: String,
        includeLayout: Boolean,
    ): String = buildString {
        appendLine("Modify the existing Emo Keys keyboard theme JSON according to the user's follow-up instruction.")
        appendLine("Preserve everything the user did NOT ask to change, and output the FULL updated theme JSON.")
        appendLine("Allow layout sizing changes: $includeLayout")
        appendLine("CURRENT_THEME_JSON:")
        appendLine(current.toJson().toString())
        appendLine("MODIFICATION_REQUEST: \"$instruction\"")
        appendLine("Return ONLY valid JSON.")
    }

    internal fun buildChatRequestBody(
        userMessage: String,
        history: List<AiThemeChatTurn>,
        currentDraft: AiGeneratedTheme,
        memoryNotes: List<AiThemeMemoryNote>,
        includeLayout: Boolean,
        pairedEmoForm: EmoForm?,
        useSchema: Boolean,
        disableThinking: Boolean,
        attachedMedia: AttachedAiMedia? = null,
        photoCatalogItems: List<PhotoWallpaperItem> = emptyList(),
    ): String {
        val systemText = buildChatSystemSpecification()
        val contents = JSONArray()

        // Include recent conversation turns (skip welcome seed to keep context crisp)
        val recentTurns = history
            .filter { it.id != "welcome" && !it.isError && it.text.isNotBlank() }
            .takeLast(8)

        for (turn in recentTurns) {
            val roleStr = if (turn.role == AiThemeChatRole.USER) "user" else "model"
            val msgText = if (turn.role == AiThemeChatRole.AI && !turn.appliedThemeName.isNullOrBlank()) {
                "${turn.text}\n[Live Preview Updated: ${turn.appliedThemeName}]"
            } else {
                turn.text
            }
            contents.put(
                JSONObject()
                    .put("role", roleStr)
                    .put("parts", JSONArray().put(JSONObject().put("text", msgText))),
            )
        }

        val currentContextPrompt = buildString {
            if (memoryNotes.isNotEmpty()) {
                appendLine("[USER_LONG_TERM_STYLE_MEMORY]:")
                memoryNotes.take(10).forEach { note ->
                    appendLine("- ${note.text}")
                }
            }
            appendLine("[CURRENT_LIVE_THEME_JSON]:")
            appendLine(currentDraft.toJson().toString())
            appendLine("[FULL_MODIFY_ACCESS]: You have full control over all colors, key shapes, glass/3D/neon transparency, typography (boldLabels, monoFont), press FX, 2D/3D/4D/Classic/Glowing physics, procedural shader layers, EMO pets, wallpaper media blending, naxxivo.online Photo Wallpapers, and layout sizing (includeLayout=$includeLayout, pairedEmoForm=${pairedEmoForm?.name ?: ""}).")
            if (photoCatalogItems.isNotEmpty()) {
                appendLine("[AVAILABLE_NAXXIVO_PHOTO_WALLPAPERS]: Static HD still-photo wallpapers fetched from https://www.naxxivo.online/photo-wallpapers.json (strictly static photos — NOT live videos):")
                photoCatalogItems.take(18).forEach { item ->
                    val accentHex = AiThemeColorUtils.toHexString(item.accentColor, includeAlpha = false)
                    val secHex = AiThemeColorUtils.toHexString(item.secondaryColor, includeAlpha = false)
                    val hintPart = if (item.styleHint.isNotBlank()) " | mood=${item.styleHint}" else ""
                    appendLine("- id=\"${item.id}\" | title=\"${item.title}\" (${item.titleBn}) | cat=${item.category} | preset=${item.recommendedPreset.id} | accent=$accentHex | sec=$secHex$hintPart")
                }
                appendLine("- If the user asks to apply/browse a Photo Wallpaper from naxxivo.online or asks you to pick a photo background (e.g. 'set a mountain photo', 'cyber city picture wallpaper', 'naxxivo photo theme dao'), pick the matching \"id\" and set \"selectedPhotoWallpaperId\" to that exact id.")
                appendLine("- Pair any selectedPhotoWallpaperId with GLASS or TRANSPARENT keys (keyAlphaPct 26..56), bgDimPct 12..34, high-contrast crisp text, and 1-2 delicate translucent procedural overlay layers (e.g. prism_shards, star_particles, ripple_rings, bokeh_drift) so the still photo feels alive without obscuring the artwork.")
                appendLine("- IMPORTANT: Photo Wallpapers are static still photos (never describe them as live videos). Leave \"selectedPhotoWallpaperId\": \"\" if user only wants pure gradient/shaders or attached their own photo/video.")
            }
            if (attachedMedia != null) {
                val modeStr = if (attachedMedia.applyAsBackdrop) {
                    "APPLY_AS_CUSTOM_WALLPAPER_AND_STYLE"
                } else {
                    "VISUAL_STYLE_REFERENCE_ONLY"
                }
                appendLine(
                    "[ATTACHED_VISUAL_MEDIA]: type=${if (attachedMedia.isVideo) "video_keyframes" else "photo"}, name=\"${attachedMedia.displayName}\", frames=${attachedMedia.inlineBase64Frames.size}, requestedMode=$modeStr",
                )
                appendLine(
                    "- Visually inspect the attached frame(s): match its exact palette, highlights, darkness/lightness mood, and energy.",
                )
                appendLine(
                    "- If requestedMode=APPLY_AS_CUSTOM_WALLPAPER_AND_STYLE (unless the user text explicitly says reference-only / don't use background), set \"useAttachedMediaAsWallpaper\": true, use GLASS or TRANSPARENT keys with harmonious translucency (keyAlphaPct 26..58) & subtle bgDimPct (10..34) + wallpaper.mediaOpacity (0.75..1.0), and pair delicate procedural glow/particle layers over it.",
                )
                appendLine(
                    "- If requestedMode=VISUAL_STYLE_REFERENCE_ONLY (or user asks to recreate its aesthetic without the photo/video itself), set \"useAttachedMediaAsWallpaper\": false and synthesize custom procedural gradients, glow orbs, animations, key styles, and colors matching the visual reference.",
                )
            }
            appendLine("[USER_MESSAGE]:")
            appendLine(userMessage)
        }

        val userParts = JSONArray().put(JSONObject().put("text", currentContextPrompt))
        if (attachedMedia != null) {
            attachedMedia.inlineBase64Frames.take(3).forEach { frameB64 ->
                if (frameB64.isNotBlank()) {
                    userParts.put(
                        JSONObject().put(
                            "inlineData",
                            JSONObject()
                                .put("mimeType", "image/jpeg")
                                .put("data", frameB64),
                        ),
                    )
                }
            }
        }

        contents.put(
            JSONObject()
                .put("role", "user")
                .put("parts", userParts),
        )

        val genCfg = JSONObject().apply {
            put("temperature", 0.72)
            put("maxOutputTokens", 4096)
            put("responseMimeType", "application/json")
            if (disableThinking) {
                put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
            }
            if (useSchema) {
                put("responseSchema", buildChatResponseSchema())
            }
        }

        return JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText))),
            )
            put("contents", contents)
            put("generationConfig", genCfg)
        }.toString()
    }

    internal fun buildRequestBody(
        userContent: String,
        useSchema: Boolean,
        disableThinking: Boolean = true,
    ): String {
        val systemText = buildSystemSpecification()
        val genCfg = JSONObject().apply {
            put("temperature", 0.72)
            put("maxOutputTokens", 4096)
            put("responseMimeType", "application/json")
            if (disableThinking) {
                put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
            }
            if (useSchema) {
                put("responseSchema", buildResponseSchema())
            }
        }
        return JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText))),
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", userContent))),
                ),
            )
            put("generationConfig", genCfg)
        }.toString()
    }

    private fun buildChatSystemSpecification(): String = """
        You are the Interactive AI Theme Architect inside Emo Keys — working like a friendly collaborative app-builder!
        You talk back-and-forth with the user in their own language (Bengali, Banglish, or English matching what they wrote), remember their style preferences, discuss creative ideas when they ask, and build/update the live keyboard preview in real time!

        WHEN TO UPDATE LIVE PREVIEW ("shouldUpdateTheme"):
        1. Set "shouldUpdateTheme": true AND include the complete "theme" object whenever the user asks to create, try, preview, change, build ("ready koro", "baniye dao", "pink and lightning"), adjust colors/glow/animation/roundness/layout, OR picks a concrete style!
        2. Set "shouldUpdateTheme": false (and omit/null "theme") ONLY when the user is purely asking for brainstorming/advice before deciding (e.g. "ki rokom korle valo hoy?", "suggest 2 ideas first"), OR asking a question about the theme without asking to change it. Whenever unsure between discussing vs building, PREFER building & showing on live preview ("shouldUpdateTheme": true) while inviting their feedback!

        CONVERSATIONAL REPLY ("reply"):
        - Friendly, natural, concise (2-4 sentences). Talk in Bengali/Banglish if user writes Bengali/Banglish; English if English.
        - Explain what you designed or suggest 2 quick tweaks the user can ask next.
        - Always provide 2-4 short clickable follow-up chips in "suggestions" (under 36 chars each, matching user's language, e.g. "✅ এটাই পারফেক্ট", "⚡ বজ্রপাত আরও উজ্জ্বল করো", "🫧 বাটন আরও গোল করো").

        LONG-TERM MEMORY ("memoryNote"):
        - If the user expresses a lasting personal taste (e.g. "আমি সবসময় ডার্ক থিম পছন্দ করি", "pink is my favorite", "make text extra readable"), capture ONE concise rule in "memoryNote" (otherwise leave "" empty). Do NOT repeat rules already in [USER_LONG_TERM_STYLE_MEMORY].

        ${buildEngineSchemaRules()}
    """.trimIndent()

    private fun buildSystemSpecification(): String = """
        You are the AI Theme Architect inside the Emo Keys Android keyboard app.
        ${buildEngineSchemaRules()}
        Give the theme a memorable short creative "name" (max 24 chars), one matching "emoji", and a concise 1-line "promptSummary".
    """.trimIndent()

    private fun buildEngineSchemaRules(): String = """
        You control our complete Canvas keyboard rendering engine:
        1. COLORS (use 6-digit hex #RRGGBB):
           - bg, bgTop, bgBottom: keyboard backdrop solid/vertical gradient.
           - key: letter/space key color (when style is GLASS/TRANSPARENT, keyAlphaPct controls translucency 25-95%).
           - fn: modifier/function keys (Shift, Delete, Symbols, Lang).
           - keyTop, keyBottom: used when style="GRADIENT" or style="BLOCK" (top contrast strip color).
           - text: key glyph color (MUST have >= 4.5:1 contrast over effective key fill!).
           - hint: top-right alt hint label color (subtle yet readable).
           - press: key highlight color while pressed.
           - accent: Enter / active Shift / active tool glow color.
           - onAccent: icon color inside accent Enter key (high contrast against accent!).
           - border: key rim/neon outline color; shadow: drop shadow tint.
        2. KEY STYLES ("style" enum — pick one exact value):
           - "FLAT": clean modern Material key
           - "PIXEL": retro arcade pixel outline + optional monoFont=true
           - "BLOCK": playful stacked two-tone block top cap (set keyTop!)
           - "NEON": glowing outer aura + bright rim
           - "GLASS": smoked frosted translucent keys showing animated wallpaper behind
           - "THREED": tactile 3D extruded keycaps (shadowDp 2.5..4.5)
           - "TRANSPARENT": ultra-clear wireframe keys letting animated wallpaper shine
           - "GRADIENT": vertical gradient inside every key (set keyTop & keyBottom)
        3. KEY PRESS & UI ANIMATIONS ("effect" enum — pick one exact value):
           - "NONE", "RIPPLE", "GLOW", "FLASH", "STAR_SPARK", "NEON_PULSE", "CLOUD_POP"
        4. PROCEDURAL ANIMATED WALLPAPER ("wallpaper" object):
           - "pattern" enum:
             * "none": gradient only
             * "aurora_waves": flowing northern aurora ribbons
             * "neon_grid": cyberpunk 3D perspective neon grid
             * "starfield": twinkling galaxy stars
             * "floating_bokeh": dreamy glowing orbs
             * "sakura_petals": falling blossom petals
             * "matrix_rain": digital falling streams
             * "lightning_bolts": electric forked lightning flashes (awesome for thunder/lightning/storm themes!)
             * "emo_halo": orbital EMO robot halo rings
           - "primaryHex", "secondaryHex": 6-digit #RRGGBB particle/bolt colors harmonious with bg & accent
           - "animSpeed": float 0.0 (static) to 2.0 (lively)
           - "density": float 0.25 to 1.0
           - "glowIntensity": float 0.0 to 1.0
        5. GEOMETRY & TYPOGRAPHY RULES (FULL AI CONTROL):
           - "keyAlphaPct": int 22..100 (recommend 24..42 for TRANSPARENT or photo/video backdrops, 46..78 for GLASS, 88..100 for FLAT/THREED/PIXEL/BLOCK)
           - "borderDp": float 0.0..3.2
           - "radiusDp": float 1.0..18.0 (PIXEL looks crisp 2..5, rounded pill 12..17)
           - "shadowDp": float 0.0..5.5 (3D tactile keycaps pop at 2.8..5.0)
           - "bgDimPct": int 0..65 (contrast scrim over image/video/bright shaders)
           - "wallpaper.mediaOpacity": float 0.15..1.0 (visibility blend of custom photo/video wallpaper under shaders)
           - "monoFont": boolean (crisp arcade/hacker monospace typography)
           - "boldLabels": boolean (bold expressive key lettering across all letters & controls)
        6. OPTIONAL PAIRED EMO CHARACTER ("pairedEmoForm"):
           - Either "" (none) or one of: "PURPLE_BODY", "BLUE_BODY", "OLD_FACE", "SLIME_V4", "NUMI_ORB", "EVE_PEARL", "ZUKI_FOX", "GHOSTIE_PUFF", "CLOUDIE_SKY"
        7. LAYOUT & ERGONOMIC SIZING ("layout" object — modify freely whenever user mentions size, height, compact/spacious, big/small icons or font!):
           - "applyLayout": boolean (set true whenever adjusting height/spacing/scales or when includeLayout=true)
           - "heightPct": int 85..125
           - "spacingMode": "compact", "balanced", or "spacious"
           - "keyIconScalePct": int 85..125
           - "keyLabelScalePct": int 85..125
        8. CUSTOM PROCEDURAL 2D/3D/4D & SHADER LAYER ENGINE ("procedural" object — USE THIS TO GO BEYOND PRESETS!):
           - You are NOT limited to built-in wallpaper enums! Always craft rich custom stacked Canvas draw & shader layers in "procedural" whenever designing or elevating a theme so every design feels master-level, bespoke, and alive!
           - "dimensionMode": exact enum "2d" | "3d" | "4d" | "classic" | "glowing"
             * "2d": crisp modern flat layer aesthetic
             * "3d": raised extruded keycap depth + top specular lip
             * "4d": 3D extruded keys + continuous diagonal row shimmer + typing-reactive shockwave ripples radiating from every tapped key!
             * "classic": warm sculpted embossed key bevel + refined highlights
             * "glowing": multi-pass breathing neon aura + intense luminous borders
           - "keyGlowSpread": float 0.0..1.0
           - "keyShimmerSpeed": float 0.0..2.5
           - "reactiveShockwaveStrength": float 0.0..1.0
           - "codeSummary": 1 concise sentence explaining the custom layered code you authored
           - "layers": array of 1..6 procedural Canvas layers drawn bottom-to-top! Mix primitives creatively:
             * "gradient_field": sweeping animated mesh shader field
             * "radial_orb": pulsing multi-stop radial glow orb at (x, y)
             * "wave_ribbon": multi-band oscillating neon wave crests
             * "star_particles": twinkling multi-layer starfield
             * "bokeh_drift": floating glassy light orbs
             * "spark_embers": rising glowing embers / fire sparks
             * "matrix_streams": digital cascade rain
             * "lightning_filament": branching plasma lightning bolts
             * "neon_lattice": 3D perspective synth grid
             * "hex_mesh": glowing geometric honeycomb lattice
             * "orbit_halo": rotating orbital concentric rings
             * "petal_drift": spinning drifting petals
             * "prism_shards": 3D faceted crystal/diamond glass shards catching refracted highlights
             * "ripple_rings": 4D sonar shockwave concentric rings radiating dynamically from tapped keys when touchReactive=true
             * "snow_drift": drifting winter snow & frost crystal flakes
             * "laser_beams": sweeping cyber stage spotlight & laser beams
             * "custom_spline": bespoke quadratic Bezier energy curve using normalized control points "points": [{"x":0..1,"y":0..1}, ...]
           - Per-layer properties: kind, primaryHex, secondaryHex, x (0..1), y (0..1), scale (0.25..2.5), alpha (0.08..1.0), speed (0..2.8), density (0.2..1.0), strokeDp (0.6..6.0), touchReactive (boolean — brightens & pulses dynamically when typing!), optional points[].
        9. MASTER DESIGN CRAFT & COMPOSITION SKILLS:
           - **3-Tier Depth Choreography**: Layer 1 = subtle atmosphere (gradient_field or radial_orb at alpha 0.28..0.55); Layer 2 = signature focal geometry (prism_shards, laser_beams, wave_ribbon, lightning_filament, neon_lattice at alpha 0.55..0.82); Layer 3 = 4D touch-reactive micro-detail (ripple_rings, spark_embers, star_particles, snow_drift with touchReactive=true).
           - **Golden-Ratio Composition**: Place focal radial_orb, orbit_halo, or ripple_rings off-center (e.g. x=0.72, y=0.28 or x=0.28, y=0.66) rather than dead-center (0.5, 0.5) for studio-grade depth.
           - **Photo-First Glass Ergonomics**: When mounting any static photo from [AVAILABLE_NAXXIVO_PHOTO_WALLPAPERS] via "selectedPhotoWallpaperId" (or attached user photo), keep keyAlphaPct translucent (26..54), bgDimPct balanced (12..34), crisp rim (borderDp 0.8..1.6), and subtle additive layers (alpha 0.25..0.52) so the artwork shines while key letters stay effortless to read (>= 4.5:1 contrast).
           - **Tactile Materiality**: Pair key style + dimensionMode + radiusDp + typography purposefully (e.g. Crystal Frost = GLASS/THREED + 3d + prism_shards + snow_drift; Laser Stage = NEON + 4d + laser_beams + ripple_rings; Clean Studio = FLAT + 2d + gentle gradient_field).
    """.trimIndent()

    private fun buildChatResponseSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put(
            "properties",
            JSONObject().apply {
                put("reply", strProp())
                put("shouldUpdateTheme", JSONObject().put("type", "BOOLEAN"))
                put("useAttachedMediaAsWallpaper", JSONObject().put("type", "BOOLEAN"))
                put("clearWallpaperMedia", JSONObject().put("type", "BOOLEAN"))
                put("selectedPhotoWallpaperId", strProp())
                put("memoryNote", strProp())
                put(
                    "suggestions",
                    JSONObject().put("type", "ARRAY").put("items", strProp()),
                )
                put("theme", buildResponseSchema())
            },
        )
        put("required", JSONArray(listOf("reply", "shouldUpdateTheme", "suggestions")))
    }

    private fun buildResponseSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put(
            "properties",
            JSONObject().apply {
                put("name", strProp())
                put("emoji", strProp())
                put("promptSummary", strProp())
                put("dark", JSONObject().put("type", "BOOLEAN"))
                put(
                    "style",
                    JSONObject().put("type", "STRING").put(
                        "enum",
                        JSONArray(listOf("FLAT", "PIXEL", "BLOCK", "NEON", "GLASS", "THREED", "TRANSPARENT", "GRADIENT")),
                    ),
                )
                put(
                    "effect",
                    JSONObject().put("type", "STRING").put(
                        "enum",
                        JSONArray(listOf("NONE", "RIPPLE", "GLOW", "FLASH", "STAR_SPARK", "NEON_PULSE", "CLOUD_POP")),
                    ),
                )
                put("bg", strProp())
                put("bgTop", strProp())
                put("bgBottom", strProp())
                put("key", strProp())
                put("keyTop", strProp())
                put("keyBottom", strProp())
                put("keyAlphaPct", JSONObject().put("type", "INTEGER"))
                put("fn", strProp())
                put("shadow", strProp())
                put("text", strProp())
                put("hint", strProp())
                put("press", strProp())
                put("accent", strProp())
                put("onAccent", strProp())
                put("border", strProp())
                put("borderDp", JSONObject().put("type", "NUMBER"))
                put("radiusDp", JSONObject().put("type", "NUMBER"))
                put("shadowDp", JSONObject().put("type", "NUMBER"))
                put("bgDimPct", JSONObject().put("type", "INTEGER"))
                put("monoFont", JSONObject().put("type", "BOOLEAN"))
                put("boldLabels", JSONObject().put("type", "BOOLEAN"))
                put("pairedEmoForm", strProp())
                put(
                    "wallpaper",
                    JSONObject().put("type", "OBJECT").put(
                        "properties",
                        JSONObject().apply {
                            put(
                                "pattern",
                                JSONObject().put("type", "STRING").put(
                                    "enum",
                                    JSONArray(AiWallpaperPattern.entries.map { it.id }),
                                ),
                            )
                            put("primaryHex", strProp())
                            put("secondaryHex", strProp())
                            put("animSpeed", JSONObject().put("type", "NUMBER"))
                            put("density", JSONObject().put("type", "NUMBER"))
                            put("glowIntensity", JSONObject().put("type", "NUMBER"))
                            put("mediaOpacity", JSONObject().put("type", "NUMBER"))
                        },
                    ).put("required", JSONArray(listOf("pattern", "primaryHex", "secondaryHex", "animSpeed", "density", "glowIntensity"))),
                )
                put(
                    "layout",
                    JSONObject().put("type", "OBJECT").put(
                        "properties",
                        JSONObject().apply {
                            put("applyLayout", JSONObject().put("type", "BOOLEAN"))
                            put("heightPct", JSONObject().put("type", "INTEGER"))
                            put(
                                "spacingMode",
                                JSONObject().put("type", "STRING").put(
                                    "enum",
                                    JSONArray(listOf("compact", "balanced", "spacious")),
                                ),
                            )
                            put("keyIconScalePct", JSONObject().put("type", "INTEGER"))
                            put("keyLabelScalePct", JSONObject().put("type", "INTEGER"))
                        },
                    ),
                )
                put(
                    "procedural",
                    JSONObject().put("type", "OBJECT").put(
                        "properties",
                        JSONObject().apply {
                            put(
                                "dimensionMode",
                                JSONObject().put("type", "STRING").put(
                                    "enum",
                                    JSONArray(ThemeDimensionMode.entries.map { it.id }),
                                ),
                            )
                            put("keyGlowSpread", JSONObject().put("type", "NUMBER"))
                            put("keyShimmerSpeed", JSONObject().put("type", "NUMBER"))
                            put("reactiveShockwaveStrength", JSONObject().put("type", "NUMBER"))
                            put("codeSummary", strProp())
                            put(
                                "layers",
                                JSONObject().put("type", "ARRAY").put(
                                    "items",
                                    JSONObject().put("type", "OBJECT").put(
                                        "properties",
                                        JSONObject().apply {
                                            put(
                                                "kind",
                                                JSONObject().put("type", "STRING").put(
                                                    "enum",
                                                    JSONArray(ProceduralLayerKind.entries.map { it.id }),
                                                ),
                                            )
                                            put("primaryHex", strProp())
                                            put("secondaryHex", strProp())
                                            put("x", JSONObject().put("type", "NUMBER"))
                                            put("y", JSONObject().put("type", "NUMBER"))
                                            put("scale", JSONObject().put("type", "NUMBER"))
                                            put("alpha", JSONObject().put("type", "NUMBER"))
                                            put("speed", JSONObject().put("type", "NUMBER"))
                                            put("density", JSONObject().put("type", "NUMBER"))
                                            put("strokeDp", JSONObject().put("type", "NUMBER"))
                                            put("touchReactive", JSONObject().put("type", "BOOLEAN"))
                                            put(
                                                "points",
                                                JSONObject().put("type", "ARRAY").put(
                                                    "items",
                                                    JSONObject().put("type", "OBJECT").put(
                                                        "properties",
                                                        JSONObject().apply {
                                                            put("x", JSONObject().put("type", "NUMBER"))
                                                            put("y", JSONObject().put("type", "NUMBER"))
                                                        },
                                                    ),
                                                ),
                                            )
                                        },
                                    ).put("required", JSONArray(listOf("kind", "primaryHex", "secondaryHex", "alpha", "speed"))),
                                ),
                            )
                        },
                    ).put("required", JSONArray(listOf("dimensionMode", "keyGlowSpread", "keyShimmerSpeed", "layers"))),
                )
            },
        )
        put(
            "required",
            JSONArray(
                listOf(
                    "name", "emoji", "dark", "style", "effect",
                    "bg", "bgTop", "bgBottom", "key", "keyAlphaPct",
                    "fn", "text", "hint", "press", "accent", "onAccent", "border",
                    "borderDp", "radiusDp", "shadowDp", "wallpaper",
                ),
            ),
        )
    }

    private fun strProp(): JSONObject = JSONObject().put("type", "STRING")

    private fun defaultPublicTransportProxy(): GeminiCommandInterpreter.Transport = object : GeminiCommandInterpreter.Transport {
        override fun postJson(url: String, jsonBody: String): GeminiCommandInterpreter.HttpResponse {
            val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                connectTimeout = 8_500
                readTimeout = 18_000
            }
            return try {
                conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val okBody = (if (code in 200..299) {
                    runCatching { conn.inputStream.bufferedReader().use { it.readText() } }.getOrNull()
                } else null).orEmpty()
                val errBody = (if (code !in 200..299) {
                    runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                } else null).orEmpty()
                GeminiCommandInterpreter.HttpResponse(code, okBody, errBody)
            } finally {
                conn.disconnect()
            }
        }

        override fun get(url: String): GeminiCommandInterpreter.HttpResponse {
            val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 12_000
            }
            return try {
                val code = conn.responseCode
                val okBody = (if (code in 200..299) {
                    runCatching { conn.inputStream.bufferedReader().use { it.readText() } }.getOrNull()
                } else null).orEmpty()
                val errBody = (if (code !in 200..299) {
                    runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                } else null).orEmpty()
                GeminiCommandInterpreter.HttpResponse(code, okBody, errBody)
            } finally {
                conn.disconnect()
            }
        }
    }
}
