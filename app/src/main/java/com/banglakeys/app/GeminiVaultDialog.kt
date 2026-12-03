package com.banglakeys.app

import android.app.Dialog
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Dedicated API Vault Modal Dialog for managing multiple Gemini API keys:
 *  - Summary strip (Ready / Cooldown countdown / Invalid) + "Test All" & "Reset Cooldowns"
 *  - Single key entry with optional nickname, show/hide Eye toggle, and Paste shortcut
 *  - Collapsible Bulk Paste Import panel (newline, comma, or space separated)
 *  - Individual Key Cards with Active selector, status pills, model tag, usage counters,
 *    per-key Test, Reset Cooldown, and Delete actions.
 */
object GeminiVaultDialog {

    private data class VaultPalette(
        val bg: Int = 0xFF080C12.toInt(),
        val card: Int = 0xFF101722.toInt(),
        val cardAlt: Int = 0xFF151F2E.toInt(),
        val border: Int = 0xFF203246.toInt(),
        val primary: Int = 0xFF36D1FF.toInt(),
        val primarySoft: Int = 0xFF0D2838.toInt(),
        val text: Int = 0xFFF1F7FF.toInt(),
        val subText: Int = 0xFF8CA8C2.toInt(),
        val ok: Int = 0xFF22E58A.toInt(),
        val okSoft: Int = 0xFF0D2E20.toInt(),
        val warn: Int = 0xFFFFC857.toInt(),
        val warnSoft: Int = 0xFF35280D.toInt(),
        val danger: Int = 0xFFFF5A6E.toInt(),
        val dangerSoft: Int = 0xFF351218.toInt(),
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
                ColorStateList.valueOf(0x3336D1FF),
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
            ripple(this, bg, 12, stroke)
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
            setPadding(dp(16), dp(16), dp(16), dp(20))
        }

        // ---- Header Row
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
            background = roundedBg(pal.primarySoft, 12, pal.primary)
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(10) }
            addView(ImageView(ctx).apply {
                setImageDrawable(AssistantIcons.drawable(ctx, AssistantIcons.Kind.VAULT, pal.primary, 22))
            })
        })
        header.addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(ctx).apply {
                text = tr("Gemini API Key Vault", "Gemini API Key ভল্ট")
                textSize = 18.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(pal.text)
            })
            addView(TextView(ctx).apply {
                text = tr(
                    "Add multiple keys · Auto-rotates on token or quota limit",
                    "একাধিক key রাখুন · লিমিট শেষ হলে নিজেই পরের key-তে যাবে"
                )
                textSize = 12f
                setTextColor(pal.subText)
            })
        })
        header.addView(LinearLayout(ctx).apply {
            gravity = Gravity.CENTER
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            tag = "vault_close_btn"
            contentDescription = tr("Close Vault", "ভল্ট বন্ধ করুন")
            ripple(this, pal.card, 12, pal.border)
            setOnClickListener { dialog.dismiss() }
            addView(ImageView(ctx).apply {
                setImageDrawable(AssistantIcons.drawable(ctx, AssistantIcons.Kind.CLOSE, pal.text, 18))
            })
        })
        root.addView(header)

        // ---- Summary & Quick Batch Actions Card
        val summaryBanner = TextView(ctx).apply {
            tag = "vault_summary_banner"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(pal.primary)
            background = roundedBg(pal.primarySoft, 12, pal.border)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        root.addView(summaryBanner)

        val actionStrip = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        val testAllBtn = iconBtn(
            AssistantIcons.Kind.SPARKLE,
            tr("Test All Keys", "সব টেস্ট করুন"),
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
            pal.cardAlt,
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
        root.addView(actionStrip)

        // ---- Scrollable Vault Body
        val scroller = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val body = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroller.addView(body)
        root.addView(scroller)

        // ---- Card 1: Add Single Key
        val addCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(pal.card, 16, pal.border)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        addCard.addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            addView(ImageView(ctx).apply {
                setImageDrawable(AssistantIcons.drawable(ctx, AssistantIcons.Kind.PLUS, pal.primary, 18))
                layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(8) }
            })
            addView(TextView(ctx).apply {
                text = tr("Add Single Gemini API Key", "নতুন Gemini API Key যোগ করুন")
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(pal.text)
            })
        })

        val labelInput = EditText(ctx).apply {
            tag = "vault_key_label_input"
            hint = tr("Nickname (optional, e.g. Personal 1)", "নাম (ঐচ্ছিক, যেমন: Personal 1)")
            setTextColor(pal.text)
            setHintTextColor(pal.subText)
            textSize = 13f
            isSingleLine = true
            minimumHeight = dp(46)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = roundedBg(pal.cardAlt, 12, pal.border)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        addCard.addView(labelInput)

        var keyVisible = false
        val keyRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(pal.cardAlt, 12, pal.border)
            setPadding(dp(8), dp(2), dp(4), dp(2))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        val keyInput = EditText(ctx).apply {
            tag = "vault_key_input"
            hint = tr("Paste Gemini API Key (AIza...)", "Gemini API Key পেস্ট করুন (AIza...)")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(pal.text)
            setHintTextColor(pal.subText)
            textSize = 13f
            isSingleLine = true
            minimumHeight = dp(46)
            background = null
            setPadding(dp(4), dp(8), dp(4), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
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
            ripple(this, pal.cardAlt, 10)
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
            ripple(this, pal.primarySoft, 10)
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
            tr("Add Key", "যোগ করুন"),
            0xFF031721.toInt(),
            pal.primary,
            tagStr = "vault_add_key_btn"
        ) {
            val rawKey = keyInput.text.toString().trim()
            val lbl = labelInput.text.toString().trim()
            val res = GeminiConfig.addKey(ctx, rawKey, lbl)
            when {
                res.invalidFormat -> Toast.makeText(ctx, tr("Enter a valid Gemini API key", "সঠিক Gemini API key দিন"), Toast.LENGTH_SHORT).show()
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
            tr("Add & Test", "যোগ ও টেস্ট"),
            pal.primary,
            pal.primarySoft,
            pal.primary,
            "vault_add_test_btn"
        ) {
            val rawKey = keyInput.text.toString().trim()
            val lbl = labelInput.text.toString().trim()
            val res = GeminiConfig.addKey(ctx, rawKey, lbl, makeActive = true)
            when {
                res.invalidFormat -> Toast.makeText(ctx, tr("Enter a valid Gemini API key", "সঠিক Gemini API key দিন"), Toast.LENGTH_SHORT).show()
                else -> {
                    keyInput.setText("")
                    labelInput.setText("")
                    renderCardsRef?.invoke()
                    onVaultChanged()
                    val targetSlot = res.slot ?: return@iconBtn
                    summaryBanner.text = tr("Testing ${targetSlot.label}…", "${targetSlot.label} টেস্ট হচ্ছে…")
                    GeminiCommandInterpreter.testKeyHealth(ctx, targetSlot.apiKey) { health ->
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

        // ---- Card 2: Collapsible Bulk Paste Import
        val bulkCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(pal.card, 16, pal.border)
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
            ripple(this, pal.cardAlt, 12, pal.border)
            setPadding(dp(10), dp(6), dp(10), dp(6))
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
                text = tr("Bulk Paste Multiple Keys", "একসাথে অনেকগুলো Key পেস্ট করুন")
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(pal.text)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(bulkChevron)
        }
        bulkCard.addView(bulkHeader)

        val bulkPreview = TextView(ctx).apply {
            tag = "vault_bulk_preview_text"
            text = tr("Paste keys separated by new lines, commas, or spaces.", "প্রতি লাইনে একটি করে বা কমা দিয়ে একাধিক key দিন।")
            textSize = 11.5f
            setTextColor(pal.subText)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }
        val bulkInput = EditText(ctx).apply {
            tag = "vault_bulk_input"
            hint = "AIzaSy...\nAIzaSy...\nAIzaSy..."
            minLines = 3
            maxLines = 6
            gravity = Gravity.TOP or Gravity.START
            setTextColor(pal.text)
            setHintTextColor(pal.subText)
            textSize = 12f
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = roundedBg(pal.cardAlt, 12, pal.border)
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
                        bulkPreview.text = tr("Paste keys separated by new lines, commas, or spaces.", "প্রতি লাইনে একটি করে বা কমা দিয়ে একাধিক key দিন।")
                        bulkPreview.setTextColor(pal.subText)
                    } else {
                        val (valid, bad) = GeminiConfig.parseBulkCandidates(txt)
                        bulkPreview.text = tr(
                            "Detected ${valid.size} valid key(s)" + if (bad > 0) " · $bad skipped" else "",
                            "${valid.size} টি সঠিক key পাওয়া গেছে" + if (bad > 0) " · $bad টি অকার্যকর" else ""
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
                    tr("No valid Gemini API keys found", "কোনো সঠিক Gemini API key পাওয়া যায়নি")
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

        // ---- Saved Key Cards Container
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
                text = tr("Saved API Keys (Auto-Route Pool)", "সেভ করা API Keys (অটো-রাউট পুল)")
                textSize = 14f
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
            val activeId = GeminiConfig.getActiveSlotId(ctx)

            summaryBanner.text = when {
                slots.isEmpty() && summary.hasEnvFallback ->
                    tr("Built-in Secrets Key active · Add more keys below for auto-rotation backup", "বিল্ট-ইন Secrets Key চালু · ব্যাকআপের জন্য নিচে আরও key যোগ করুন")
                slots.isEmpty() ->
                    tr("No keys in vault yet · Add 2+ keys to unlock instant token-limit auto-routing", "ভল্টে কোনো key নেই · অটো-সুইচিং পেতে ২+ টি key যোগ করুন")
                else -> tr(
                    "${summary.readyCount}/${slots.size} Ready · ${summary.cooldownCount} Cooldown · Auto-Route ${if (summary.autoRouteEnabled) "ON" else "Standby"}",
                    "${slots.size} টির মধ্যে ${summary.readyCount} টি সচল · ${summary.cooldownCount} টি কুলডাউন · অটো-রাউট ${if (summary.autoRouteEnabled) "চালু" else "১টি Key"}"
                )
            }
            summaryBanner.setTextColor(if (summary.readyCount > 0 || summary.hasEnvFallback) pal.primary else pal.warn)
            summaryBanner.background = roundedBg(
                if (summary.readyCount > 0 || summary.hasEnvFallback) pal.primarySoft else pal.warnSoft,
                12,
                pal.border
            )

            cardsContainer.removeAllViews()
            if (slots.isEmpty()) {
                cardsContainer.addView(LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = roundedBg(pal.card, 16, pal.border)
                    setPadding(dp(18), dp(22), dp(18), dp(22))
                    addView(ImageView(ctx).apply {
                        setImageDrawable(AssistantIcons.drawable(ctx, AssistantIcons.Kind.KEY, pal.subText, 30))
                        layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply { bottomMargin = dp(8) }
                    })
                    addView(TextView(ctx).apply {
                        text = tr("Your API Vault is empty", "আপনার API Vault এখন খালি")
                        textSize = 14f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(pal.text)
                        gravity = Gravity.CENTER
                    })
                    addView(TextView(ctx).apply {
                        text = tr(
                            "Paste 2 or more Google AI Studio free-tier keys above. When one hits its token or rate limit, EMO automatically switches to the next key.",
                            "উপরে ২ বা ততোধিক free-tier Gemini API key যোগ করুন। একটার লিমিট শেষ হলেই EMO স্বয়ংক্রিয়ভাবে পরের key-তে চলে যাবে।"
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
                val isActive = slot.id == activeId || (activeId == null && idx == 0)
                val status = slot.effectiveStatus(now)
                val cooldownSec = slot.cooldownRemainingSec(now)

                val (statusIcon, statusColor, statusBg, statusText) = when (status) {
                    GeminiConfig.KeyHealthStatus.READY -> if (isActive) {
                        listOf(AssistantIcons.Kind.CHECK_CIRCLE, pal.ok, pal.okSoft, tr("Active", "সক্রিয়"))
                    } else {
                        listOf(AssistantIcons.Kind.BOLT, pal.primary, pal.primarySoft, tr("Standby", "প্রস্তুত"))
                    }
                    GeminiConfig.KeyHealthStatus.COOLDOWN ->
                        listOf(AssistantIcons.Kind.CLOCK, pal.warn, pal.warnSoft, tr("Cooldown ${cooldownSec}s", "কুলডাউন ${cooldownSec}s"))
                    GeminiConfig.KeyHealthStatus.INVALID ->
                        listOf(AssistantIcons.Kind.ALERT_CIRCLE, pal.danger, pal.dangerSoft, tr("Invalid", "অকার্যকর"))
                }

                val cardStroke = if (isActive && status == GeminiConfig.KeyHealthStatus.READY) pal.primary else when (status) {
                    GeminiConfig.KeyHealthStatus.COOLDOWN -> pal.warn
                    GeminiConfig.KeyHealthStatus.INVALID -> pal.danger
                    else -> pal.border
                }

                val slotCard = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    tag = "vault_slot_card_$idx"
                    background = roundedBg(pal.card, 16, cardStroke, strokeDp = if (isActive) 2 else 1)
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(10) }
                }

                // Top Row: Status Icon + Label/Masked + Status Pill
                val topRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                topRow.addView(LinearLayout(ctx).apply {
                    gravity = Gravity.CENTER
                    background = roundedBg(statusBg as Int, 10)
                    layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(10) }
                    addView(ImageView(ctx).apply {
                        setImageDrawable(AssistantIcons.drawable(ctx, statusIcon as AssistantIcons.Kind, statusColor as Int, 18))
                    })
                })
                topRow.addView(LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    addView(TextView(ctx).apply {
                        text = slot.label
                        textSize = 14f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(pal.text)
                    })
                    addView(TextView(ctx).apply {
                        text = slot.maskedKey() + (if (slot.cachedModel.isNotBlank()) " · ${slot.cachedModel}" else "")
                        textSize = 12f
                        setTextColor(pal.subText)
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

                // Telemetry Line
                val metaParts = mutableListOf<String>()
                metaParts.add(tr("${slot.successCount} replies", "${slot.successCount} টি উত্তর"))
                if (slot.quotaHitCount > 0) {
                    metaParts.add(tr("${slot.quotaHitCount} limit switches", "${slot.quotaHitCount} বার লিমিট সুইচ"))
                }
                if (slot.lastError.isNotBlank() && status != GeminiConfig.KeyHealthStatus.READY) {
                    metaParts.add(slot.lastError.take(50))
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
                        bottomMargin = dp(8)
                    }
                })

                // Action Row (48dp touch targets)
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
                            pal.primary,
                            tagStr = "vault_slot_use_$idx"
                        ) {
                            GeminiConfig.resetCooldown(ctx, slot.id)
                            GeminiConfig.setActiveSlot(ctx, slot.id)
                            renderVault()
                            onVaultChanged()
                        },
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply {
                            marginEnd = dp(5)
                        }
                    )
                }

                btnRow.addView(
                    iconBtn(
                        AssistantIcons.Kind.SPARKLE,
                        tr("Test", "টেস্ট"),
                        pal.primary,
                        pal.primarySoft,
                        pal.border,
                        tagStr = "vault_slot_test_$idx"
                    ) {
                        summaryBanner.text = tr("Testing ${slot.label}…", "${slot.label} টেস্ট হচ্ছে…")
                        GeminiCommandInterpreter.testKeyHealth(ctx, slot.apiKey) { health ->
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
                        marginEnd = dp(5)
                    }
                )

                btnRow.addView(
                    LinearLayout(ctx).apply {
                        gravity = Gravity.CENTER
                        minimumWidth = dp(48)
                        minimumHeight = dp(48)
                        tag = "vault_slot_delete_$idx"
                        contentDescription = tr("Delete key", "Key মুছুন")
                        ripple(this, pal.dangerSoft, 12, pal.border)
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
