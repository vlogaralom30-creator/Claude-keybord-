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
            prompt = "Dark magenta black keyboard with glowing neon pink borders, animated electric pink and violet lightning bolts wallpaper, and neon pulse key effect",
            preview = AiGeneratedTheme(
                id = "${Themes.AI_ID_PREFIX}starter_pink_lightning",
                name = "Pink Lightning",
                emoji = "⚡",
                promptSummary = "Dark neon pink + animated lightning bolts",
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
                shadowDp = 0f,
                bgDimPct = 8,
                wallpaper = AiWallpaperSpec(
                    pattern = AiWallpaperPattern.LIGHTNING_BOLTS,
                    primaryHex = 0xFFFF2BD6.toInt(),
                    secondaryHex = 0xFF9C4DFF.toInt(),
                    animSpeed = 1.25f,
                    density = 0.78f,
                    glowIntensity = 0.90f,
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
        transport: GeminiCommandInterpreter.Transport? = null,
        onResult: (ChatOutcome) -> Unit,
    ) {
        val appCtx = ctx.applicationContext
        worker.execute {
            val outcome = chatStepSync(
                ctx = appCtx,
                userMessage = userMessage,
                history = history,
                currentDraft = currentDraft,
                memoryNotes = memoryNotes,
                includeLayout = includeLayout,
                pairedEmoForm = pairedEmoForm,
                transport = transport,
            )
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
        transport: GeminiCommandInterpreter.Transport? = null,
    ): ChatOutcome {
        val cleanMsg = userMessage.trim()
        val isBn = AppLocale.isBangla(ctx)
        if (cleanMsg.isEmpty()) {
            return ChatOutcome(
                ok = false,
                errorMessage = if (isBn) "AI-কে আপনার পছন্দের ডিজাইন বা পরিবর্তন লিখে বলুন।" else "Write a message to design or tweak your theme.",
            )
        }

        val primaryJson = buildChatRequestBody(
            userMessage = cleanMsg,
            history = history,
            currentDraft = currentDraft,
            memoryNotes = memoryNotes,
            includeLayout = includeLayout,
            pairedEmoForm = pairedEmoForm,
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
            useSchema = false,
            disableThinking = false,
        )

        val res = GeminiCommandInterpreter.executeWithAutoRoutingSync(
            ctx = ctx,
            primaryBodyJson = primaryJson,
            transport = transport ?: defaultPublicTransportProxy(),
            fallbackBodyJson = fallbackJson,
            preferFastLite = false,
        )
        return parseChatOutcome(
            isBn = isBn,
            res = res,
            currentDraft = currentDraft,
            explicitEmoForm = pairedEmoForm,
            includeLayout = includeLayout,
        )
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
        isBn: Boolean,
        res: GeminiCommandInterpreter.ExecutionOutcome,
        currentDraft: AiGeneratedTheme,
        explicitEmoForm: EmoForm?,
        includeLayout: Boolean,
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
            // Even if model answered with plain conversational prose (rare), surface it cleanly instead of failing!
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
                if (!includeLayout && merged.layout.applyLayout) {
                    merged = merged.copy(layout = merged.layout.copy(applyLayout = false))
                }
                merged.normalized()
            }.getOrNull()
        } else {
            null
        }

        return ChatOutcome(
            ok = true,
            replyText = reply,
            updatedTheme = parsedTheme,
            shouldUpdateTheme = parsedTheme != null && allowApply,
            quickSuggestions = suggestions,
            newMemoryNote = memoryNote,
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
            appendLine("[SETTINGS]: includeLayout=$includeLayout, pairedEmoForm=${pairedEmoForm?.name ?: ""}")
            appendLine("[USER_MESSAGE]:")
            appendLine(userMessage)
        }

        contents.put(
            JSONObject()
                .put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", currentContextPrompt))),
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
        5. GEOMETRY:
           - "keyAlphaPct": int 22..100 (recommend 25..42 for TRANSPARENT, 52..78 for GLASS, 88..100 for FLAT/THREED/PIXEL/BLOCK)
           - "borderDp": float 0.0..2.8
           - "radiusDp": float 2.0..16.0 (PIXEL looks best 2..5, rounded modern 9..14)
           - "shadowDp": float 0.0..4.8
           - "bgDimPct": int 0..55
           - "monoFont": boolean
        6. OPTIONAL PAIRED EMO CHARACTER ("pairedEmoForm"):
           - Either "" (none) or one of: "PURPLE_BODY", "BLUE_BODY", "OLD_FACE", "SLIME_V4", "NUMI_ORB", "EVE_PEARL", "ZUKI_FOX", "GHOSTIE_PUFF", "CLOUDIE_SKY"
        7. OPTIONAL LAYOUT SIZING ("layout" object):
           - "applyLayout": boolean (set true ONLY if includeLayout=true or user asked about size/compactness/spacing)
           - "heightPct": int 85..125
           - "spacingMode": "compact", "balanced", or "spacious"
           - "keyIconScalePct": int 85..125
           - "keyLabelScalePct": int 85..125
    """.trimIndent()

    private fun buildChatResponseSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put(
            "properties",
            JSONObject().apply {
                put("reply", strProp())
                put("shouldUpdateTheme", JSONObject().put("type", "BOOLEAN"))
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
