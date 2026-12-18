package com.emokeys.app

import android.app.Dialog
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Multi-Provider API Vault Modal Dialog for managing Gemini (`AIza...`) and
 * BluesMinds (`sk-...`) API keys, active provider routing, live BluesMinds `/v1/models`
 * discovery, and manual model ID entry.
 */
object GeminiVaultDialog {

    private data class VaultPalette(
        val bg: Int = 0xFF070B11.toInt(),
        val surface: Int = 0xFF0E1520.toInt(),
        val surfaceHigh: Int = 0xFF141E2E.toInt(),
        val surfaceInput: Int = 0xFF0B111B.toInt(),
        val border: Int = 0xFF203246.toInt(),
        val borderSoft: Int = 0xFF182738.toInt(),
        val primary: Int = 0xFF38D3FF.toInt(),
        val primarySoft: Int = 0xFF0C2636.toInt(),
        val bmAccent: Int = 0xFFA88BFF.toInt(),
        val bmSoft: Int = 0xFF211842.toInt(),
        val text: Int = 0xFFF2F7FF.toInt(),
        val subText: Int = 0xFF8CA7C2.toInt(),
        val ok: Int = 0xFF22E58A.toInt(),
        val okSoft: Int = 0xFF0C2D20.toInt(),
        val warn: Int = 0xFFFFC857.toInt(),
        val warnSoft: Int = 0xFF34270D.toInt(),
        val danger: Int = 0xFFFF5A6E.toInt(),
        val dangerSoft: Int = 0xFF341118.toInt(),
    )

    fun show(ctx: Context, onVaultChanged: () -> Unit): Dialog {
        val pal = VaultPalette()
        val isBn = AppLocale.isBangla(ctx)
        fun tr(en: String, bn: String) = if (isBn) bn else en
        fun dp(v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(1)

        fun roundedBg(fill: Int, radiusDp: Int, stroke: Int? = null, strokeDp: Int = 1): GradientDrawable =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(radiusDp).toFloat()
                setColor(fill)
                if (stroke != null) setStroke(dp(strokeDp), stroke)
            }

        fun ripple(view: View, fill: Int, radiusDp: Int, stroke: Int? = null, strokeDp: Int = 1) {
            view.background = RippleDrawable(
                ColorStateList.valueOf(0x3338D3FF),
                roundedBg(fill, radiusDp, stroke, strokeDp),
                null
            )
            view.isClickable = true
            view.isFocusable = true
        }

        fun iconBtn(
            kind: AssistantIcons.Kind,
            label: String,
            fg: Int,
            bg: Int,
            stroke: Int? = null,
            tagStr: String? = null,
            onClick: () -> Unit
        ): LinearLayout = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = dp(48)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            if (tagStr != null) tag = tagStr
            ripple(this, bg, 14, stroke)
            setOnClickListener { onClick() }
            addView(ImageView(ctx).apply {
                setImageDrawable(AssistantIcons.drawable(ctx, kind, fg, 16))
                layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(6) }
            })
            addView(TextView(ctx).apply {
                text = label
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(fg)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        }

        fun pillTab(
            label: String,
            tagStr: String,
            onClick: () -> Unit
        ): TextView = TextView(ctx).apply {
            text = label
            tag = tagStr
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            minimumHeight = dp(48)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setOnClickListener { onClick() }
        }

        fun statBadge(label: String, fg: Int, bg: Int, stroke: Int): TextView = TextView(ctx).apply {
            text = label
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(fg)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            background = roundedBg(bg, 10, stroke)
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }

        val dialog = Dialog(ctx, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dialog.window?.apply {
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }

        val tickerHandler = Handler(Looper.getMainLooper())
        var renderCardsRef: (() -> Unit)? = null
        val tickerRunnable = object : Runnable {
            override fun run() {
                if (dialog.isShowing) {
                    val summary = GeminiConfig.poolSummary(ctx)
                    if (summary.cooldownCount > 0) {
                        renderCardsRef?.invoke()
                    }
                    tickerHandler.postDelayed(this, 1000L)
                }
            }
        }

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pal.bg)
            setPadding(dp(16), dp(14), dp(16), dp(16))
        }
        root.setOnApplyWindowInsetsListener { v, insets ->
            val sys = if (Build.VERSION.SDK_INT >= 30) {
                insets.getInsets(WindowInsets.Type.systemBars())
            } else {
                null
            }
            val top = sys?.top ?: @Suppress("DEPRECATION") insets.systemWindowInsetTop
            val bottom = sys?.bottom ?: @Suppress("DEPRECATION") insets.systemWindowInsetBottom
            v.setPadding(dp(16), dp(14) + top, dp(16), dp(16) + bottom)
            insets
        }

        // ---- 1. Sleek Top App Header
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        header.addView(LinearLayout(ctx).apply {
            gravity = Gravity.CENTER
            background = roundedBg(pal.primarySoft, 14, pal.primary)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(12) }
            addView(ImageView(ctx).apply {
                setImageDrawable(AssistantIcons.drawable(ctx, AssistantIcons.Kind.VAULT, pal.primary, 22))
            })
        })
        header.addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(ctx).apply {
                text = tr("AI Provider Vault", "AI প্রোভাইডার ভল্ট")
                textSize = 19f
                setTypeface(null, Typeface.BOLD)
                setTextColor(pal.text)
            })
            addView(TextView(ctx).apply {
                text = tr(
                    "Gemini & BluesMinds · Live Models & Auto-Fallback",
                    "Gemini ও BluesMinds · লাইভ মডেল ও অটো-ফলব্যাক"
                )
                textSize = 11.5f
                setTextColor(pal.subText)
            })
        })
        header.addView(LinearLayout(ctx).apply {
            gravity = Gravity.CENTER
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            tag = "vault_close_btn"
            contentDescription = tr("Close Vault", "ভল্ট বন্ধ করুন")
            ripple(this, pal.surface, 14, pal.border)
            setOnClickListener { dialog.dismiss() }
            addView(ImageView(ctx).apply {
                setImageDrawable(AssistantIcons.drawable(ctx, AssistantIcons.Kind.CLOSE, pal.text, 18))
            })
        })
        root.addView(header)

        // ---- 2. Scrollable Content Area (Clean modern hierarchy without cramped fixed chrome)
        val scroller = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val body = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroller.addView(body)
        root.addView(scroller)

        // ---- Card 0: Hero Pool Status & Smart Routing Console
        val heroCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(pal.surface, 18, pal.border)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        val summaryBanner = TextView(ctx).apply {
            tag = "vault_summary_banner"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(pal.primary)
            background = roundedBg(pal.primarySoft, 12, pal.borderSoft)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        heroCard.addView(summaryBanner)

        // Live Stats Chips Row (Gemini count · BluesMinds count · Cross-Fallback)
        val statsRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        val statGemText = statBadge("Gemini: 0", pal.primary, pal.primarySoft, pal.border)
        val statBmText = statBadge("BluesMinds: 0", pal.bmAccent, pal.bmSoft, pal.border)
        val statFallbackText = statBadge("Auto-Fallback", pal.subText, pal.surfaceHigh, pal.border)
        statsRow.addView(statGemText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        statsRow.addView(statBmText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        statsRow.addView(statFallbackText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.05f))
        heroCard.addView(statsRow)

        heroCard.addView(TextView(ctx).apply {
            text = tr("ACTIVE PROVIDER ROUTING", "সক্রিয় প্রোভাইডার রাউটিং")
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(pal.subText)
            letterSpacing = 0.06f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        })

        val prefRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(pal.surfaceInput, 14, pal.borderSoft)
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        lateinit var prefAutoBtn: TextView
        lateinit var prefGeminiBtn: TextView
        lateinit var prefBluesMindsBtn: TextView

        fun styleProviderPrefPills() {
            val pref = GeminiConfig.getProviderPreference(ctx)
            val entries = listOf(
                Triple(prefAutoBtn, GeminiConfig.ProviderPreference.AUTO_ACTIVE_SLOT, pal.primary),
                Triple(prefGeminiBtn, GeminiConfig.ProviderPreference.PREFER_GEMINI, pal.primary),
                Triple(prefBluesMindsBtn, GeminiConfig.ProviderPreference.PREFER_BLUESMINDS, pal.bmAccent)
            )
            entries.forEach { (btn, value, accent) ->
                val active = pref == value
                val soft = if (accent == pal.bmAccent) pal.bmSoft else pal.primarySoft
                btn.setTextColor(if (active) accent else pal.subText)
                ripple(
                    btn,
                    if (active) soft else 0x00000000,
                    10,
                    if (active) accent else null,
                    if (active) 1 else 0
                )
            }
        }

        prefAutoBtn = pillTab(tr("Auto", "অটো"), "vault_pref_auto_btn") {
            GeminiConfig.setProviderPreference(ctx, GeminiConfig.ProviderPreference.AUTO_ACTIVE_SLOT)
            styleProviderPrefPills()
            renderCardsRef?.invoke()
            onVaultChanged()
        }
        prefGeminiBtn = pillTab(tr("Gemini", "Gemini"), "vault_pref_gemini_btn") {
            GeminiConfig.setProviderPreference(ctx, GeminiConfig.ProviderPreference.PREFER_GEMINI)
            styleProviderPrefPills()
            renderCardsRef?.invoke()
            onVaultChanged()
        }
        prefBluesMindsBtn = pillTab(tr("BluesMinds", "BluesMinds"), "vault_pref_bluesminds_btn") {
            GeminiConfig.setProviderPreference(ctx, GeminiConfig.ProviderPreference.PREFER_BLUESMINDS)
            styleProviderPrefPills()
            renderCardsRef?.invoke()
            onVaultChanged()
        }
        prefRow.addView(prefAutoBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) })
        prefRow.addView(prefGeminiBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) })
        prefRow.addView(prefBluesMindsBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f))
        styleProviderPrefPills()
        heroCard.addView(prefRow)

        val actionStrip = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val testAllBtn = iconBtn(
            AssistantIcons.Kind.SPARKLE,
            tr("Test All Keys", "সব টেস্ট"),
            pal.primary,
            pal.primarySoft,
            pal.primary,
            "vault_test_all_btn"
        ) {
            summaryBanner.text = tr("Testing all keys in vault…", "ভল্টের সব key টেস্ট করা হচ্ছে…")
            summaryBanner.setTextColor(pal.warn)
            summaryBanner.background = roundedBg(pal.warnSoft, 12, pal.warn)
            GeminiCommandInterpreter.testAllKeys(
                ctx,
                onSlotTested = { _, _ ->
                    if (dialog.isShowing) renderCardsRef?.invoke()
                },
                onFinished = { ready, total ->
                    if (dialog.isShowing) renderCardsRef?.invoke()
                    onVaultChanged()
                    Toast.makeText(
                        ctx,
                        tr("$ready/$total keys ready", "$total টির মধ্যে $ready টি key সচল"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
        }
        actionStrip.addView(testAllBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(6)
        })

        val resetCooldownBtn = iconBtn(
            AssistantIcons.Kind.CLOCK,
            tr("Reset Cooldowns", "কুলডাউন রিসেট"),
            pal.text,
            pal.surfaceHigh,
            pal.border,
            "vault_reset_cooldowns_btn"
        ) {
            GeminiConfig.resetAllCooldowns(ctx)
            renderCardsRef?.invoke()
            onVaultChanged()
            Toast.makeText(ctx, tr("All cooldowns cleared", "সব কুলডাউন রিসেট হয়েছে"), Toast.LENGTH_SHORT).show()
        }
        actionStrip.addView(resetCooldownBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(6)
        })
        heroCard.addView(actionStrip)
        body.addView(heroCard)

        // ---- Card 1: Add New API Key Studio
        var selectedAddProvider = GeminiConfig.AiProvider.GEMINI
        val addCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(pal.surface, 18, pal.border)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        val detectBadge = TextView(ctx).apply {
            tag = "vault_key_detect_badge"
            text = "AIza..."
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(pal.primary)
            background = roundedBg(pal.primarySoft, 99, pal.primary)
            setPadding(dp(9), dp(4), dp(9), dp(4))
        }

        addCard.addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            addView(LinearLayout(ctx).apply {
                gravity = Gravity.CENTER
                background = roundedBg(pal.primarySoft, 10, pal.borderSoft)
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(10) }
                addView(ImageView(ctx).apply {
                    setImageDrawable(AssistantIcons.drawable(ctx, AssistantIcons.Kind.PLUS, pal.primary, 18))
                })
            })
            addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(ctx).apply {
                    text = tr("Add API Key", "নতুন API Key যোগ করুন")
                    textSize = 15f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(pal.text)
                })
                addView(TextView(ctx).apply {
                    text = tr("Auto-detects Gemini or BluesMinds format", "Gemini বা BluesMinds নিজেই চিনে নেবে")
                    textSize = 11f
                    setTextColor(pal.subText)
                })
            })
            addView(detectBadge)
        })

        // Provider Type Toggle (Gemini vs BluesMinds)
        val providerToggleRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        var keyInputRef: EditText? = null
        lateinit var keyRow: LinearLayout
        lateinit var keyInput: EditText
        lateinit var geminiProviderBtn: TextView
        lateinit var bmProviderBtn: TextView

        fun updateLiveKeyDetectionUi(raw: String) {
            val txt = raw.trim()
            val isGem = selectedAddProvider == GeminiConfig.AiProvider.GEMINI
            when {
                txt.isEmpty() -> {
                    detectBadge.text = if (isGem) "Gemini · AIza..." else "BluesMinds · sk-..."
                    val accent = if (isGem) pal.primary else pal.bmAccent
                    val soft = if (isGem) pal.primarySoft else pal.bmSoft
                    detectBadge.setTextColor(accent)
                    detectBadge.background = roundedBg(soft, 99, pal.border)
                    keyRow.background = roundedBg(pal.surfaceInput, 14, pal.border)
                }
                GeminiConfig.looksLikeBluesMindsKey(txt) -> {
                    detectBadge.text = tr("sk-... Valid", "sk-... সঠিক")
                    detectBadge.setTextColor(pal.ok)
                    detectBadge.background = roundedBg(pal.okSoft, 99, pal.bmAccent)
                    keyRow.background = roundedBg(pal.surfaceInput, 14, pal.bmAccent, strokeDp = 2)
                }
                GeminiConfig.looksLikeStandardGeminiKey(txt) -> {
                    detectBadge.text = tr("AIza... Valid", "AIza... সঠিক")
                    detectBadge.setTextColor(pal.ok)
                    detectBadge.background = roundedBg(pal.okSoft, 99, pal.primary)
                    keyRow.background = roundedBg(pal.surfaceInput, 14, pal.primary, strokeDp = 2)
                }
                else -> {
                    detectBadge.text = if (txt.length >= 16) tr("Format Ready?", "ফরম্যাট দেখুন") else tr("Typing…", "লিখছেন…")
                    detectBadge.setTextColor(pal.warn)
                    detectBadge.background = roundedBg(pal.warnSoft, 99, pal.warn)
                    keyRow.background = roundedBg(pal.surfaceInput, 14, pal.warn)
                }
            }
        }

        fun refreshAddProviderToggle() {
            val isGem = selectedAddProvider == GeminiConfig.AiProvider.GEMINI
            geminiProviderBtn.setTextColor(if (isGem) pal.primary else pal.subText)
            ripple(
                geminiProviderBtn,
                if (isGem) pal.primarySoft else pal.surfaceHigh,
                12,
                if (isGem) pal.primary else pal.border,
                if (isGem) 2 else 1
            )
            bmProviderBtn.setTextColor(if (!isGem) pal.bmAccent else pal.subText)
            ripple(
                bmProviderBtn,
                if (!isGem) pal.bmSoft else pal.surfaceHigh,
                12,
                if (!isGem) pal.bmAccent else pal.border,
                if (!isGem) 2 else 1
            )
            keyInputRef?.hint = if (isGem) {
                tr("Paste Gemini API Key (AIza...)", "Gemini API Key পেস্ট করুন (AIza...)")
            } else {
                tr("Paste BluesMinds API Key (sk-...)", "BluesMinds API Key পেস্ট করুন (sk-...)")
            }
            updateLiveKeyDetectionUi(keyInputRef?.text?.toString().orEmpty())
        }

        geminiProviderBtn = pillTab("Gemini (AIza...)", "vault_provider_gemini_btn") {
            selectedAddProvider = GeminiConfig.AiProvider.GEMINI
            refreshAddProviderToggle()
        }
        bmProviderBtn = pillTab("BluesMinds (sk-...)", "vault_provider_bluesminds_btn") {
            selectedAddProvider = GeminiConfig.AiProvider.BLUESMINDS
            refreshAddProviderToggle()
        }
        providerToggleRow.addView(geminiProviderBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        providerToggleRow.addView(bmProviderBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addCard.addView(providerToggleRow)

        val labelInput = EditText(ctx).apply {
            tag = "vault_key_label_input"
            hint = tr("Nickname (optional, e.g. Work or BluesMinds)", "নাম (ঐচ্ছিক, যেমন: Work বা BluesMinds)")
            setTextColor(pal.text)
            setHintTextColor(pal.subText)
            textSize = 13f
            isSingleLine = true
            minimumHeight = dp(48)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = roundedBg(pal.surfaceInput, 14, pal.border)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        addCard.addView(labelInput)

        var keyVisible = false
        keyRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(pal.surfaceInput, 14, pal.border)
            setPadding(dp(10), dp(2), dp(4), dp(2))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        keyInput = EditText(ctx).apply {
            tag = "vault_key_input"
            hint = tr("Paste Gemini (AIza...) or BluesMinds (sk-...)", "Gemini (AIza...) বা BluesMinds (sk-...) পেস্ট করুন")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(pal.text)
            setHintTextColor(pal.subText)
            textSize = 13f
            isSingleLine = true
            minimumHeight = dp(48)
            background = null
            setPadding(dp(2), dp(8), dp(4), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    val txt = s?.toString()?.trim().orEmpty()
                    when {
                        txt.startsWith("sk-", ignoreCase = true) && selectedAddProvider != GeminiConfig.AiProvider.BLUESMINDS -> {
                            selectedAddProvider = GeminiConfig.AiProvider.BLUESMINDS
                            refreshAddProviderToggle()
                        }
                        txt.startsWith("AIza") && selectedAddProvider != GeminiConfig.AiProvider.GEMINI -> {
                            selectedAddProvider = GeminiConfig.AiProvider.GEMINI
                            refreshAddProviderToggle()
                        }
                        else -> updateLiveKeyDetectionUi(txt)
                    }
                }
            })
        }
        keyInputRef = keyInput
        refreshAddProviderToggle()
        keyRow.addView(keyInput)

        val eyeIcon = ImageView(ctx).apply {
            setImageDrawable(AssistantIcons.drawable(ctx, AssistantIcons.Kind.EYE, pal.subText, 18))
        }
        val eyeBtn = LinearLayout(ctx).apply {
            gravity = Gravity.CENTER
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            tag = "vault_toggle_visibility_btn"
            contentDescription = tr("Show or hide key", "Key দেখান বা লুকান")
            ripple(this, pal.surfaceHigh, 12)
            setOnClickListener {
                keyVisible = !keyVisible
                keyInput.inputType = if (keyVisible) {
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                } else {
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                }
                keyInput.setSelection(keyInput.text?.length ?: 0)
                eyeIcon.setImageDrawable(
                    AssistantIcons.drawable(
                        ctx,
                        if (keyVisible) AssistantIcons.Kind.EYE_OFF else AssistantIcons.Kind.EYE,
                        if (keyVisible) pal.primary else pal.subText,
                        18
                    )
                )
            }
            addView(eyeIcon)
        }
        keyRow.addView(eyeBtn)

        val pasteBtn = LinearLayout(ctx).apply {
            gravity = Gravity.CENTER
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            tag = "vault_paste_btn"
            contentDescription = tr("Paste from clipboard", "ক্লিপবোর্ড থেকে পেস্ট")
            ripple(this, pal.primarySoft, 12)
            setOnClickListener {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim().orEmpty()
                if (clip.isNotEmpty()) {
                    keyInput.setText(clip)
                    keyInput.setSelection(clip.length)
                } else {
                    Toast.makeText(ctx, tr("Clipboard is empty", "ক্লিপবোর্ড খালি"), Toast.LENGTH_SHORT).show()
                }
            }
            addView(ImageView(ctx).apply {
                setImageDrawable(AssistantIcons.drawable(ctx, AssistantIcons.Kind.PASTE, pal.primary, 18))
            })
        }
        keyRow.addView(pasteBtn)
        addCard.addView(keyRow)

        val addBtnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val addOnlyBtn = iconBtn(
            AssistantIcons.Kind.PLUS,
            tr("Save Key", "সেভ করুন"),
            0xFF031721.toInt(),
            pal.primary,
            tagStr = "vault_add_key_btn"
        ) {
            val rawKey = keyInput.text.toString().trim()
            val lbl = labelInput.text.toString().trim()
            val res = GeminiConfig.addKey(ctx, rawKey, lbl, provider = selectedAddProvider)
            when {
                res.invalidFormat -> Toast.makeText(
                    ctx,
                    tr("Enter a valid Gemini (AIza...) or BluesMinds (sk-...) API key", "সঠিক Gemini বা BluesMinds API key দিন"),
                    Toast.LENGTH_SHORT
                ).show()
                res.duplicate -> Toast.makeText(ctx, tr("This key is already in your vault", "এই key-টি আগেই যোগ করা আছে"), Toast.LENGTH_SHORT).show()
                res.added -> {
                    keyInput.setText("")
                    labelInput.setText("")
                    renderCardsRef?.invoke()
                    onVaultChanged()
                    Toast.makeText(ctx, tr("${res.slot?.label} added!", "${res.slot?.label} যোগ হয়েছে!"), Toast.LENGTH_SHORT).show()
                }
            }
        }
        addBtnRow.addView(addOnlyBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(6)
        })

        val addTestBtn = iconBtn(
            AssistantIcons.Kind.BOLT,
            tr("Save & Test", "সেভ ও টেস্ট"),
            pal.primary,
            pal.primarySoft,
            pal.primary,
            "vault_add_test_btn"
        ) {
            val rawKey = keyInput.text.toString().trim()
            val lbl = labelInput.text.toString().trim()
            val res = GeminiConfig.addKey(ctx, rawKey, lbl, makeActive = true, provider = selectedAddProvider)
            when {
                res.invalidFormat -> Toast.makeText(
                    ctx,
                    tr("Enter a valid Gemini (AIza...) or BluesMinds (sk-...) API key", "সঠিক Gemini বা BluesMinds API key দিন"),
                    Toast.LENGTH_SHORT
                ).show()
                else -> {
                    keyInput.setText("")
                    labelInput.setText("")
                    renderCardsRef?.invoke()
                    onVaultChanged()
                    val targetSlot = res.slot ?: return@iconBtn
                    summaryBanner.text = tr("Testing ${targetSlot.label}…", "${targetSlot.label} টেস্ট হচ্ছে…")
                    GeminiCommandInterpreter.testKeyHealth(ctx, targetSlot.apiKey, targetSlot.provider) { health ->
                        if (dialog.isShowing) renderCardsRef?.invoke()
                        onVaultChanged()
                        Toast.makeText(
                            ctx,
                            if (isBn) health.messageBn else health.messageEn,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
        addBtnRow.addView(addTestBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(6)
        })
        addCard.addView(addBtnRow)
        body.addView(addCard)

        // ---- Card 2: BluesMinds Model Hub (Live Fetch + Clickable Chips + Manual Input)
        val bmCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(pal.surface, 18, 0xFF33265F.toInt())
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        val bmHeader = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        val bmActivePill = TextView(ctx).apply {
            tag = "vault_bm_active_model_badge"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(pal.bmAccent)
            background = roundedBg(pal.bmSoft, 99, pal.bmAccent)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.MIDDLE
        }
        bmHeader.addView(LinearLayout(ctx).apply {
            gravity = Gravity.CENTER
            background = roundedBg(pal.bmSoft, 10, pal.borderSoft)
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(10) }
            addView(ImageView(ctx).apply {
                setImageDrawable(AssistantIcons.drawable(ctx, AssistantIcons.Kind.SPARKLE, pal.bmAccent, 18))
            })
        })
        bmHeader.addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(ctx).apply {
                text = tr("BluesMinds Models", "BluesMinds মডেল হাব")
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(pal.text)
            })
            addView(TextView(ctx).apply {
                text = "api.bluesminds.com"
                textSize = 10.5f
                setTextColor(pal.bmAccent)
            })
        })
        bmHeader.addView(bmActivePill)
        bmCard.addView(bmHeader)

        val bmFetchStatus = TextView(ctx).apply {
            tag = "vault_bm_fetch_status"
            textSize = 11.5f
            setTextColor(pal.subText)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        bmCard.addView(bmFetchStatus)

        var bmFilterQuery = ""
        val bmFilterInput = EditText(ctx).apply {
            tag = "vault_bm_filter_input"
            hint = tr("Filter fetched models… (e.g. glm, kimi, qwen, gpt)", "মডেল খুঁজুন… (যেমন: glm, kimi, qwen)")
            setTextColor(pal.text)
            setHintTextColor(pal.subText)
            textSize = 12.5f
            isSingleLine = true
            minimumHeight = dp(48)
            visibility = View.GONE
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = roundedBg(pal.surfaceInput, 12, pal.border)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        val bmChipsScroller = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        val bmChipsRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            tag = "vault_bm_chips_row"
        }
        bmChipsScroller.addView(bmChipsRow)

        fun renderBmModelSection() {
            val selected = GeminiConfig.getSelectedBluesMindsModel(ctx)
            val fetched = GeminiConfig.getFetchedBluesMindsModels(ctx)
            bmActivePill.text = selected

            val displayPool = LinkedHashSet<String>()
            displayPool.add(selected)
            if (fetched.isNotEmpty()) {
                displayPool.addAll(fetched)
                bmFilterInput.visibility = if (fetched.size >= 6) View.VISIBLE else View.GONE
                bmFetchStatus.text = tr(
                    "Showing ${fetched.size} live BluesMinds models · Tap any chip or type below",
                    "BluesMinds থেকে ${fetched.size} টি লাইভ মডেল লোড হয়েছে · ট্যাপ বা নিচে লিখুন"
                )
            } else {
                displayPool.addAll(GeminiConfig.BLUESMINDS_FALLBACK_MODELS)
                bmFilterInput.visibility = View.GONE
                bmFetchStatus.text = tr(
                    "Fetch live catalog from api.bluesminds.com or enter any model ID manually",
                    "api.bluesminds.com থেকে লাইভ মডেল আনুন অথবা নিচে ম্যানুয়ালি লিখুন"
                )
            }

            val q = bmFilterQuery.trim().lowercase()
            val filtered = displayPool.filter { q.isEmpty() || it.lowercase().contains(q) }.take(40)

            bmChipsRow.removeAllViews()
            if (filtered.isEmpty()) {
                bmChipsRow.addView(TextView(ctx).apply {
                    text = tr("No models match \"$bmFilterQuery\"", "\"$bmFilterQuery\" মিলে এমন মডেল নেই")
                    textSize = 12f
                    setTextColor(pal.warn)
                    setPadding(dp(8), dp(10), dp(8), dp(10))
                })
                return
            }
            filtered.forEachIndexed { i, modelId ->
                val isSelected = modelId == selected
                val chip = TextView(ctx).apply {
                    text = modelId
                    tag = "vault_bm_model_chip_$i"
                    textSize = 12f
                    setTypeface(null, if (isSelected) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(if (isSelected) pal.bmAccent else pal.text)
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(48)
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    ripple(
                        this,
                        if (isSelected) pal.bmSoft else pal.surfaceHigh,
                        99,
                        if (isSelected) pal.bmAccent else pal.border,
                        if (isSelected) 2 else 1
                    )
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(6) }
                    setOnClickListener {
                        if (GeminiConfig.setSelectedBluesMindsModel(ctx, modelId)) {
                            renderBmModelSection()
                            renderCardsRef?.invoke()
                            onVaultChanged()
                            Toast.makeText(
                                ctx,
                                tr("BluesMinds model set to $modelId", "BluesMinds মডেল সেট: $modelId"),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
                bmChipsRow.addView(chip)
            }
        }

        bmFilterInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                bmFilterQuery = s?.toString().orEmpty()
                renderBmModelSection()
            }
        })

        val fetchBmBtn = iconBtn(
            AssistantIcons.Kind.SWAP,
            tr("Fetch Live Models", "লাইভ মডেল আনুন"),
            pal.bmAccent,
            pal.bmSoft,
            pal.bmAccent,
            "vault_fetch_bm_models_btn"
        ) {
            val typedCandidate = keyInput.text.toString().trim()
                .takeIf { GeminiConfig.looksLikeBluesMindsKey(it) }
            bmFetchStatus.text = tr("Fetching models from api.bluesminds.com…", "api.bluesminds.com থেকে মডেল আনা হচ্ছে…")
            bmFetchStatus.setTextColor(pal.warn)
            GeminiCommandInterpreter.fetchBluesMindsModels(ctx, typedCandidate) { res ->
                if (!dialog.isShowing) return@fetchBluesMindsModels
                if (res.ok) {
                    bmFetchStatus.setTextColor(pal.ok)
                    renderBmModelSection()
                    Toast.makeText(ctx, tr(res.messageEn, res.messageBn), Toast.LENGTH_SHORT).show()
                } else {
                    bmFetchStatus.setTextColor(pal.danger)
                    bmFetchStatus.text = tr(res.messageEn, res.messageBn)
                    Toast.makeText(ctx, tr(res.messageEn, res.messageBn), Toast.LENGTH_SHORT).show()
                }
            }
        }
        bmCard.addView(fetchBmBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) })
        bmCard.addView(bmFilterInput)
        bmCard.addView(bmChipsScroller)

        // Manual Model ID Input + Save Button
        val manualRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val manualModelInput = EditText(ctx).apply {
            tag = "vault_bm_manual_model_input"
            hint = tr("Or enter model ID (e.g. z-ai/glm4.7)", "অথবা মডেল ID লিখুন (যেমন: z-ai/glm4.7)")
            setTextColor(pal.text)
            setHintTextColor(pal.subText)
            textSize = 12.5f
            isSingleLine = true
            minimumHeight = dp(48)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = roundedBg(pal.surfaceInput, 14, pal.border)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
        }
        val manualSaveBtn = iconBtn(
            AssistantIcons.Kind.CHECK_CIRCLE,
            tr("Apply", "সেট"),
            0xFF0E081C.toInt(),
            pal.bmAccent,
            tagStr = "vault_bm_manual_model_save_btn"
        ) {
            val raw = manualModelInput.text.toString()
            if (GeminiConfig.setSelectedBluesMindsModel(ctx, raw)) {
                manualModelInput.setText("")
                renderBmModelSection()
                renderCardsRef?.invoke()
                onVaultChanged()
                val saved = GeminiConfig.getSelectedBluesMindsModel(ctx)
                Toast.makeText(ctx, tr("BluesMinds model: $saved", "BluesMinds মডেল: $saved"), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(ctx, tr("Enter a valid model ID without spaces", "স্পেস ছাড়া সঠিক মডেল ID দিন"), Toast.LENGTH_SHORT).show()
            }
        }
        manualRow.addView(manualModelInput)
        manualRow.addView(manualSaveBtn)
        bmCard.addView(manualRow)
        renderBmModelSection()
        body.addView(bmCard)

        // ---- Card 3: Collapsible Bulk Paste Import
        val bulkCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(pal.surface, 18, pal.border)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        val bulkContent = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        val bulkChevron = TextView(ctx).apply {
            text = tr("Open ▾", "খুলুন ▾")
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(pal.primary)
        }
        val bulkHeader = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            tag = "vault_bulk_toggle_btn"
            ripple(this, pal.surfaceHigh, 12, pal.borderSoft)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnClickListener {
                val opening = bulkContent.visibility != View.VISIBLE
                bulkContent.visibility = if (opening) View.VISIBLE else View.GONE
                bulkChevron.text = if (opening) tr("Hide ▴", "লুকান ▴") else tr("Open ▾", "খুলুন ▾")
            }
            addView(ImageView(ctx).apply {
                setImageDrawable(AssistantIcons.drawable(ctx, AssistantIcons.Kind.PASTE, pal.primary, 18))
                layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(8) }
            })
            addView(TextView(ctx).apply {
                text = tr("Bulk Import Keys (Gemini & BluesMinds)", "একসাথে অনেকগুলো Key ইমপোর্ট")
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(pal.text)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(bulkChevron)
        }
        bulkCard.addView(bulkHeader)

        val bulkPreview = TextView(ctx).apply {
            tag = "vault_bulk_preview_text"
            text = tr(
                "Paste AIza... or sk-... keys separated by new lines, commas, or spaces.",
                "প্রতি লাইনে বা কমা দিয়ে AIza... অথবা sk-... key পেস্ট করুন।"
            )
            textSize = 11.5f
            setTextColor(pal.subText)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }
        val bulkInput = EditText(ctx).apply {
            tag = "vault_bulk_input"
            hint = "AIzaSy...\nsk-..."
            minLines = 3
            maxLines = 6
            gravity = Gravity.TOP or Gravity.START
            setTextColor(pal.text)
            setHintTextColor(pal.subText)
            textSize = 12f
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = roundedBg(pal.surfaceInput, 12, pal.border)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    val txt = s?.toString().orEmpty()
                    if (txt.isBlank()) {
                        bulkPreview.text = tr(
                            "Paste AIza... or sk-... keys separated by new lines, commas, or spaces.",
                            "প্রতি লাইনে বা কমা দিয়ে AIza... অথবা sk-... key পেস্ট করুন।"
                        )
                        bulkPreview.setTextColor(pal.subText)
                    } else {
                        val (valid, bad) = GeminiConfig.parseBulkCandidates(txt)
                        val bmCount = valid.count { GeminiConfig.looksLikeBluesMindsKey(it) }
                        val gemCount = valid.size - bmCount
                        bulkPreview.text = tr(
                            "Detected ${valid.size} key(s) ($gemCount Gemini · $bmCount BluesMinds)" + if (bad > 0) " · $bad skipped" else "",
                            "${valid.size} টি key পাওয়া গেছে ($gemCount Gemini · $bmCount BluesMinds)" + if (bad > 0) " · $bad টি বাদ" else ""
                        )
                        bulkPreview.setTextColor(if (valid.isNotEmpty()) pal.ok else pal.warn)
                    }
                }
            })
        }
        val bulkImportBtn = iconBtn(
            AssistantIcons.Kind.BOLT,
            tr("Import All Valid Keys", "সবগুলো Key ইমপোর্ট করুন"),
            0xFF031721.toInt(),
            pal.ok,
            tagStr = "vault_bulk_import_btn"
        ) {
            val raw = bulkInput.text.toString()
            val res = GeminiConfig.importBulkKeys(ctx, raw)
            if (res.addedSlots.isEmpty()) {
                val msg = if (res.duplicateCount > 0) {
                    tr("All keys were duplicates", "সবগুলো key আগেই সেভ করা আছে")
                } else {
                    tr("No valid Gemini or BluesMinds API keys found", "কোনো সঠিক API key পাওয়া যায়নি")
                }
                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            } else {
                bulkInput.setText("")
                bulkContent.visibility = View.GONE
                bulkChevron.text = tr("Open ▾", "খুলুন ▾")
                renderCardsRef?.invoke()
                onVaultChanged()
                Toast.makeText(
                    ctx,
                    tr(
                        "Imported ${res.addedSlots.size} key(s)" + if (res.duplicateCount > 0) " (${res.duplicateCount} duplicate)" else "",
                        "${res.addedSlots.size} টি নতুন key যোগ হয়েছে" + if (res.duplicateCount > 0) " (${res.duplicateCount} টি ডুপ্লিকেট)" else ""
                    ),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        bulkContent.addView(bulkPreview)
        bulkContent.addView(bulkInput)
        bulkContent.addView(bulkImportBtn)
        bulkCard.addView(bulkContent)
        body.addView(bulkCard)

        // ---- Saved Key Cards Section
        val cardsSectionHeader = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            addView(ImageView(ctx).apply {
                setImageDrawable(AssistantIcons.drawable(ctx, AssistantIcons.Kind.KEY, pal.primary, 17))
                layoutParams = LinearLayout.LayoutParams(dp(17), dp(17)).apply { marginEnd = dp(8) }
            })
            addView(TextView(ctx).apply {
                text = tr("Saved API Keys", "সেভ করা API Keys")
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(pal.text)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        }
        body.addView(cardsSectionHeader)

        val cardsContainer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            tag = "vault_key_cards_list"
        }
        body.addView(cardsContainer)

        fun renderVault() {
            val now = System.currentTimeMillis()
            val summary = GeminiConfig.poolSummary(ctx, now)
            val slots = GeminiConfig.getKeySlots(ctx)
            val activeSlot = summary.activeSlot
            val activeModel = GeminiConfig.activeDisplayModel(ctx, activeSlot)

            styleProviderPrefPills()

            statGemText.text = tr("Gemini: ${summary.geminiCount}", "Gemini: ${summary.geminiCount}")
            statBmText.text = tr("BluesMinds: ${summary.bluesMindsCount}", "BluesMinds: ${summary.bluesMindsCount}")
            if (summary.hasCrossProviderFallback) {
                statFallbackText.text = tr("Fallback: ON ✓", "ফলব্যাক: চালু ✓")
                statFallbackText.setTextColor(pal.ok)
                statFallbackText.background = roundedBg(pal.okSoft, 10, pal.ok)
            } else {
                statFallbackText.text = tr("Single Provider", "একক প্রোভাইডার")
                statFallbackText.setTextColor(pal.subText)
                statFallbackText.background = roundedBg(pal.surfaceHigh, 10, pal.border)
            }

            summaryBanner.text = when {
                slots.isEmpty() && summary.hasEnvFallback ->
                    tr(
                        "Built-in Secrets Key active · Add Gemini or BluesMinds keys below for failover",
                        "বিল্ট-ইন Secrets Key চালু · ব্যাকআপের জন্য নিচে Gemini বা BluesMinds key যোগ করুন"
                    )
                slots.isEmpty() ->
                    tr(
                        "No keys in vault yet · Add Gemini (AIza...) or BluesMinds (sk-...) keys",
                        "ভল্টে কোনো key নেই · Gemini (AIza...) বা BluesMinds (sk-...) key যোগ করুন"
                    )
                else -> {
                    val activeProviderName = activeSlot?.provider?.displayName ?: "AI"
                    tr(
                        "$activeProviderName ($activeModel) · ${summary.readyCount}/${slots.size} Ready",
                        "$activeProviderName ($activeModel) · ${slots.size} টির ${summary.readyCount} টি সচল"
                    )
                }
            }
            summaryBanner.setTextColor(if (summary.readyCount > 0 || summary.hasEnvFallback) pal.primary else pal.warn)
            summaryBanner.background = roundedBg(
                if (summary.readyCount > 0 || summary.hasEnvFallback) pal.primarySoft else pal.warnSoft,
                12,
                pal.borderSoft
            )

            cardsContainer.removeAllViews()
            if (slots.isEmpty()) {
                cardsContainer.addView(LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = roundedBg(pal.surface, 18, pal.border)
                    setPadding(dp(20), dp(24), dp(20), dp(24))
                    addView(ImageView(ctx).apply {
                        setImageDrawable(AssistantIcons.drawable(ctx, AssistantIcons.Kind.KEY, pal.subText, 30))
                        layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply { bottomMargin = dp(8) }
                    })
                    addView(TextView(ctx).apply {
                        text = tr("Your API Vault is empty", "আপনার API Vault এখন খালি")
                        textSize = 14.5f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(pal.text)
                        gravity = Gravity.CENTER
                    })
                    addView(TextView(ctx).apply {
                        text = tr(
                            "Add Google Gemini keys and/or BluesMinds (sk-...) keys above. EMO auto-rotates on limits and falls back across providers seamlessly.",
                            "উপরে Google Gemini বা BluesMinds (sk-...) key যোগ করুন। কোনো একটির লিমিট শেষ হলে EMO নিজেই পরের key বা প্রোভাইডারে সুইচ করবে।"
                        )
                        textSize = 12f
                        setTextColor(pal.subText)
                        gravity = Gravity.CENTER
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(6) }
                    })
                })
                return
            }

            slots.forEachIndexed { idx, slot ->
                val isActive = slot.id == activeSlot?.id
                val status = slot.effectiveStatus(now)
                val cooldownSec = slot.cooldownRemainingSec(now)
                val isBm = slot.provider == GeminiConfig.AiProvider.BLUESMINDS
                val provColor = if (isBm) pal.bmAccent else pal.primary
                val provBg = if (isBm) pal.bmSoft else pal.primarySoft

                val (statusIcon, statusColor, statusBg, statusText) = when (status) {
                    GeminiConfig.KeyHealthStatus.READY -> if (isActive) {
                        listOf(AssistantIcons.Kind.CHECK_CIRCLE, pal.ok, pal.okSoft, tr("Active", "সক্রিয়"))
                    } else {
                        listOf(AssistantIcons.Kind.BOLT, provColor, provBg, tr("Standby", "প্রস্তুত"))
                    }
                    GeminiConfig.KeyHealthStatus.COOLDOWN ->
                        listOf(AssistantIcons.Kind.CLOCK, pal.warn, pal.warnSoft, tr("Cooldown ${cooldownSec}s", "কুলডাউন ${cooldownSec}s"))
                    GeminiConfig.KeyHealthStatus.INVALID ->
                        listOf(AssistantIcons.Kind.ALERT_CIRCLE, pal.danger, pal.dangerSoft, tr("Invalid", "অকার্যকর"))
                }

                val cardStroke = if (isActive && status == GeminiConfig.KeyHealthStatus.READY) provColor else when (status) {
                    GeminiConfig.KeyHealthStatus.COOLDOWN -> pal.warn
                    GeminiConfig.KeyHealthStatus.INVALID -> pal.danger
                    else -> pal.border
                }

                val slotCard = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    tag = "vault_slot_card_$idx"
                    background = roundedBg(pal.surface, 18, cardStroke, strokeDp = if (isActive) 2 else 1)
                    setPadding(dp(14), dp(13), dp(14), dp(13))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(10) }
                }

                val topRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                topRow.addView(LinearLayout(ctx).apply {
                    gravity = Gravity.CENTER
                    background = roundedBg(statusBg as Int, 12)
                    layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(10) }
                    addView(ImageView(ctx).apply {
                        setImageDrawable(AssistantIcons.drawable(ctx, statusIcon as AssistantIcons.Kind, statusColor as Int, 18))
                    })
                })
                topRow.addView(LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    addView(LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        addView(TextView(ctx).apply {
                            text = slot.label
                            textSize = 14f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(pal.text)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        })
                        addView(TextView(ctx).apply {
                            text = slot.provider.shortBadge
                            textSize = 10f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(provColor)
                            background = roundedBg(provBg, 6)
                            setPadding(dp(6), dp(2), dp(6), dp(2))
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { marginStart = dp(6) }
                        })
                    })
                    val displayModel = GeminiConfig.activeDisplayModel(ctx, slot)
                    addView(TextView(ctx).apply {
                        text = "${slot.maskedKey()} · $displayModel"
                        textSize = 12f
                        setTextColor(pal.subText)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.MIDDLE
                    })
                })
                topRow.addView(TextView(ctx).apply {
                    text = statusText as String
                    textSize = 11.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(statusColor as Int)
                    background = roundedBg(statusBg as Int, 99)
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                })
                slotCard.addView(topRow)

                val metaParts = mutableListOf<String>()
                metaParts.add(tr("${slot.successCount} replies", "${slot.successCount} টি উত্তর"))
                if (slot.quotaHitCount > 0) {
                    metaParts.add(tr("${slot.quotaHitCount} limit switches", "${slot.quotaHitCount} বার লিমিট সুইচ"))
                }
                if (slot.lastError.isNotBlank() && status != GeminiConfig.KeyHealthStatus.READY) {
                    metaParts.add(slot.lastError.take(60))
                }
                slotCard.addView(TextView(ctx).apply {
                    text = metaParts.joinToString(" · ")
                    textSize = 11.5f
                    setTextColor(pal.subText)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = dp(8)
                        bottomMargin = dp(10)
                    }
                })

                val btnRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                if (!isActive || status != GeminiConfig.KeyHealthStatus.READY) {
                    btnRow.addView(
                        iconBtn(
                            AssistantIcons.Kind.SWAP,
                            if (status == GeminiConfig.KeyHealthStatus.COOLDOWN || status == GeminiConfig.KeyHealthStatus.INVALID) {
                                tr("Reset & Use", "রিসেট ও চালু")
                            } else {
                                tr("Use Key", "ব্যবহার করুন")
                            },
                            0xFF031721.toInt(),
                            provColor,
                            tagStr = "vault_slot_use_$idx"
                        ) {
                            GeminiConfig.resetCooldown(ctx, slot.id)
                            GeminiConfig.setActiveSlot(ctx, slot.id)
                            val currentPref = GeminiConfig.getProviderPreference(ctx)
                            if (currentPref != GeminiConfig.ProviderPreference.AUTO_ACTIVE_SLOT) {
                                GeminiConfig.setProviderPreference(
                                    ctx,
                                    if (slot.provider == GeminiConfig.AiProvider.BLUESMINDS) {
                                        GeminiConfig.ProviderPreference.PREFER_BLUESMINDS
                                    } else {
                                        GeminiConfig.ProviderPreference.PREFER_GEMINI
                                    }
                                )
                            }
                            renderVault()
                            onVaultChanged()
                        },
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply {
                            marginEnd = dp(6)
                        }
                    )
                }

                btnRow.addView(
                    iconBtn(
                        AssistantIcons.Kind.SPARKLE,
                        tr("Test", "টেস্ট"),
                        provColor,
                        provBg,
                        pal.border,
                        tagStr = "vault_slot_test_$idx"
                    ) {
                        summaryBanner.text = tr("Testing ${slot.label}…", "${slot.label} টেস্ট হচ্ছে…")
                        GeminiCommandInterpreter.testKeyHealth(ctx, slot.apiKey, slot.provider) { health ->
                            if (dialog.isShowing) renderVault()
                            onVaultChanged()
                            Toast.makeText(
                                ctx,
                                "${slot.label}: " + (if (isBn) health.messageBn else health.messageEn),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.95f).apply {
                        marginEnd = dp(6)
                    }
                )

                btnRow.addView(
                    LinearLayout(ctx).apply {
                        gravity = Gravity.CENTER
                        minimumWidth = dp(48)
                        minimumHeight = dp(48)
                        tag = "vault_slot_delete_$idx"
                        contentDescription = tr("Delete key", "Key মুছুন")
                        ripple(this, pal.dangerSoft, 14, pal.border)
                        setOnClickListener {
                            GeminiConfig.removeSlot(ctx, slot.id)
                            renderVault()
                            onVaultChanged()
                            Toast.makeText(ctx, tr("${slot.label} removed", "${slot.label} মুছে ফেলা হয়েছে"), Toast.LENGTH_SHORT).show()
                        }
                        addView(ImageView(ctx).apply {
                            setImageDrawable(AssistantIcons.drawable(ctx, AssistantIcons.Kind.TRASH, pal.danger, 18))
                        })
                    }
                )
                slotCard.addView(btnRow)
                cardsContainer.addView(slotCard)
            }
        }

        renderCardsRef = ::renderVault
        renderVault()

        dialog.setContentView(root)
        dialog.setOnDismissListener {
            tickerHandler.removeCallbacksAndMessages(null)
            onVaultChanged()
        }
        tickerHandler.postDelayed(tickerRunnable, 1000L)
        dialog.show()
        return dialog
    }
}
