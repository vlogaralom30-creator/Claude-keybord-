package com.emokeys.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.emokeys.app.robot.FaceId
import com.emokeys.app.robot.FaceRenderer

/**
 * Upgraded Gemini Multi-Key Status Card & Modern Bubble Chat UI for EMO Control Center.
 * Integrates cleanly with [GeminiConfig], [GeminiCommandInterpreter], and [GeminiVaultDialog].
 */
class GeminiChatSectionController(
    private val activity: Activity
) {
    private data class Pal(
        val card: Int = 0xFF101722.toInt(),
        val cardAlt: Int = 0xFF151F2E.toInt(),
        val bubbleAi: Int = 0xFF132234.toInt(),
        val bubbleUser: Int = 0xFF0D3248.toInt(),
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

    private val pal = Pal()
    private val chatHistory = ArrayList<GeminiCommandInterpreter.ChatTurn>()
    private var isThinking = false
    private var lastUserPrompt = ""

    private lateinit var activeKeyLabelText: TextView
    private lateinit var activeKeySubText: TextView
    private lateinit var activeKeyDotIcon: ImageView
    private lateinit var autoRouteBadge: LinearLayout
    private lateinit var autoRouteBadgeText: TextView
    private lateinit var vaultBtnLabel: TextView
    private lateinit var rotationBannerBox: LinearLayout
    private lateinit var rotationBannerText: TextView
    private lateinit var healthBadge: TextView
    private lateinit var chatActiveChip: TextView
    private lateinit var chatMessagesContainer: LinearLayout
    private lateinit var chatScroller: ScrollView
    private lateinit var chatInput: EditText

    private val isBn: Boolean
        get() = AppLocale.isBangla(activity)

    private fun tr(en: String, bn: String) = if (isBn) bn else en
    private fun dp(v: Int): Int = (v * activity.resources.displayMetrics.density).toInt().coerceAtLeast(1)

    private fun roundedBg(fill: Int, radiusDp: Int, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fill)
            if (stroke != null) setStroke(dp(1), stroke)
        }

    private fun bubbleBg(fill: Int, isUser: Boolean, stroke: Int): GradientDrawable {
        val r = dp(18).toFloat()
        val sharp = dp(5).toFloat()
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            setStroke(dp(1), stroke)
            cornerRadii = if (isUser) {
                floatArrayOf(r, r, sharp, sharp, r, r, r, r)
            } else {
                floatArrayOf(sharp, sharp, r, r, r, r, r, r)
            }
        }
    }

    private fun ripple(view: View, fill: Int, radiusDp: Int, stroke: Int? = null) {
        view.background = RippleDrawable(
            ColorStateList.valueOf(0x3336D1FF),
            roundedBg(fill, radiusDp, stroke),
            null
        )
        view.isClickable = true
        view.isFocusable = true
    }

    private fun buildBtn(
        icon: AssistantIcons.Kind,
        label: String,
        fg: Int,
        bg: Int,
        stroke: Int? = null,
        tagStr: String? = null,
        onClick: () -> Unit
    ): Pair<LinearLayout, TextView> {
        val tv = TextView(activity).apply {
            text = label
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(fg)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = dp(48)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            if (tagStr != null) tag = tagStr
            ripple(this, bg, 14, stroke)
            setOnClickListener { onClick() }
            addView(ImageView(activity).apply {
                setImageDrawable(AssistantIcons.drawable(activity, icon, fg, 18))
                layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(7) }
            })
            addView(tv)
        }
        return box to tv
    }

    fun buildCard(): View {
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(pal.card, 18, pal.border)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        // ---- Header with Auto-Route Pill
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        header.addView(LinearLayout(activity).apply {
            gravity = Gravity.CENTER
            background = roundedBg(pal.primarySoft, 10, pal.primary)
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(10) }
            addView(ImageView(activity).apply {
                setImageDrawable(AssistantIcons.drawable(activity, AssistantIcons.Kind.VAULT, pal.primary, 19))
            })
        })
        header.addView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(activity).apply {
                text = tr("AI Multi-Provider Pool & Live Chat", "AI মাল্টি-প্রোভাইডার পুল ও লাইভ চ্যাট")
                textSize = 15.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(pal.text)
            })
            addView(TextView(activity).apply {
                text = tr(
                    "Gemini + BluesMinds · Auto-fallback & Live Chat",
                    "Gemini + BluesMinds · অটো-ফলব্যাক ও লাইভ চ্যাট"
                )
                textSize = 11.5f
                setTextColor(pal.subText)
            })
        })
        autoRouteBadge = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(9), dp(4))
            background = roundedBg(pal.primarySoft, 99, pal.border)
            addView(ImageView(activity).apply {
                setImageDrawable(AssistantIcons.drawable(activity, AssistantIcons.Kind.BOLT, pal.primary, 13))
                layoutParams = LinearLayout.LayoutParams(dp(13), dp(13)).apply { marginEnd = dp(4) }
            })
            autoRouteBadgeText = TextView(activity).apply {
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(pal.primary)
            }
            addView(autoRouteBadgeText)
        }
        header.addView(autoRouteBadge)
        card.addView(header)

        // ---- Live Active-Key Pill Card
        val activePill = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            tag = "gemini_active_key_pill"
            minimumHeight = dp(52)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            ripple(this, pal.cardAlt, 14, pal.border)
            setOnClickListener { openVault() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        activeKeyDotIcon = ImageView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(10) }
        }
        activePill.addView(activeKeyDotIcon)
        activePill.addView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            activeKeyLabelText = TextView(activity).apply {
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(pal.text)
            }
            activeKeySubText = TextView(activity).apply {
                textSize = 11.5f
                setTextColor(pal.subText)
            }
            addView(activeKeyLabelText)
            addView(activeKeySubText)
        })
        activePill.addView(ImageView(activity).apply {
            setImageDrawable(AssistantIcons.drawable(activity, AssistantIcons.Kind.SWAP, pal.primary, 18))
            layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginStart = dp(8) }
        })
        card.addView(activePill)

        // ---- Rotation Notification Banner (Hidden unless rotation occurred)
        rotationBannerBox = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            tag = "gemini_rotation_banner"
            visibility = View.GONE
            background = roundedBg(pal.warnSoft, 12, pal.warn)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            addView(ImageView(activity).apply {
                setImageDrawable(AssistantIcons.drawable(activity, AssistantIcons.Kind.BOLT, pal.warn, 15))
                layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply { marginEnd = dp(6) }
            })
            rotationBannerText = TextView(activity).apply {
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(pal.warn)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            addView(rotationBannerText)
            addView(LinearLayout(activity).apply {
                gravity = Gravity.CENTER
                minimumWidth = dp(32)
                minimumHeight = dp(32)
                setOnClickListener {
                    GeminiConfig.setLastRotationBanner(activity, null)
                    rotationBannerBox.visibility = View.GONE
                }
                addView(ImageView(activity).apply {
                    setImageDrawable(AssistantIcons.drawable(activity, AssistantIcons.Kind.CLOSE, pal.warn, 13))
                })
            })
        }
        card.addView(rotationBannerBox)

        // ---- Vault + Test Action Row
        val btnRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        val (vaultBtn, vaultTv) = buildBtn(
            AssistantIcons.Kind.VAULT,
            tr("API Vault", "API ভল্ট"),
            0xFF031721.toInt(),
            pal.primary,
            tagStr = "btn_open_api_vault"
        ) { openVault() }
        vaultBtnLabel = vaultTv
        btnRow.addView(vaultBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.25f).apply {
            marginEnd = dp(6)
        })

        val (testBtn, _) = buildBtn(
            AssistantIcons.Kind.SPARKLE,
            tr("Test Active", "টেস্ট"),
            pal.primary,
            pal.primarySoft,
            pal.primary,
            tagStr = "btn_test_gemini_key"
        ) { runQuickHealthTest() }
        btnRow.addView(testBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(btnRow)

        // ---- Diagnostics Health Badge
        healthBadge = TextView(activity).apply {
            tag = "gemini_health_badge"
            text = tr(
                "Ready — open API Vault to add keys or chat below",
                "প্রস্তুত — API ভল্টে key যোগ করুন বা নিচে চ্যাট করে দেখুন"
            )
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(pal.primary)
            background = roundedBg(pal.primarySoft, 10, pal.border)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        card.addView(healthBadge)

        // ---- Modern Chat Tester Container
        val chatShell = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(0xFF0B1018.toInt(), 16, pal.border)
            setPadding(dp(12), dp(10), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        // Chat Top Strip
        val chatTop = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        chatTop.addView(MiniEmoAvatarView(activity, FaceId.SMILE).apply {
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(24)).apply { marginEnd = dp(8) }
        })
        chatTop.addView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(activity).apply {
                text = tr("EMO Live Chat", "EMO লাইভ চ্যাট")
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(pal.text)
            })
            chatActiveChip = TextView(activity).apply {
                tag = "gemini_chat_active_chip"
                textSize = 11f
                setTextColor(pal.primary)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            addView(chatActiveChip)
        })
        chatTop.addView(LinearLayout(activity).apply {
            gravity = Gravity.CENTER
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            tag = "gemini_chat_clear_btn"
            contentDescription = tr("Clear chat history", "চ্যাট মুছুন")
            ripple(this, pal.cardAlt, 12, pal.border)
            setOnClickListener {
                chatHistory.clear()
                renderChatMessages()
            }
            addView(ImageView(activity).apply {
                setImageDrawable(AssistantIcons.drawable(activity, AssistantIcons.Kind.TRASH, pal.subText, 16))
            })
        })
        chatShell.addView(chatTop)

        // Messages Scroll Container
        chatScroller = ScrollView(activity).apply {
            isNestedScrollingEnabled = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        chatMessagesContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            tag = "gemini_chat_messages"
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        chatScroller.addView(chatMessagesContainer)
        chatShell.addView(chatScroller)

        // Quick Prompt Pills
        val promptScroll = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        val promptRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        val prompts = listOf(
            "কেমন আছো EMO?" to "chip_prompt_bn",
            "Hello Gemini!" to "chip_prompt_en",
            "বাংলাদেশের রাজধানী কী?" to "chip_prompt_qa"
        )
        prompts.forEachIndexed { idx, (promptTxt, chipTag) ->
            val chip = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                tag = chipTag
                minimumHeight = dp(38)
                setPadding(dp(11), dp(6), dp(11), dp(6))
                ripple(this, pal.primarySoft, 99, pal.border)
                setOnClickListener { sendChatPrompt(promptTxt) }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { if (idx < prompts.lastIndex) marginEnd = dp(6) }
                addView(ImageView(activity).apply {
                    setImageDrawable(AssistantIcons.drawable(activity, AssistantIcons.Kind.SPARKLE, pal.primary, 13))
                    layoutParams = LinearLayout.LayoutParams(dp(13), dp(13)).apply { marginEnd = dp(5) }
                })
                addView(TextView(activity).apply {
                    text = promptTxt
                    textSize = 11.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(pal.primary)
                })
            }
            promptRow.addView(chip)
        }
        promptScroll.addView(promptRow)
        chatShell.addView(promptScroll)

        // Rounded Chat Composer Row
        val composerRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(pal.cardAlt, 24, pal.border)
            setPadding(dp(14), dp(4), dp(4), dp(4))
        }
        chatInput = EditText(activity).apply {
            hint = tr("Ask EMO / Gemini anything…", "যেকোনো প্রশ্ন লিখুন (বাংলা বা English)…")
            tag = "gemini_chat_input"
            minHeight = dp(48)
            maxLines = 3
            setTextColor(pal.text)
            setHintTextColor(pal.subText)
            textSize = 13.5f
            background = null
            setPadding(0, dp(8), dp(6), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        composerRow.addView(chatInput)

        val sendBtn = LinearLayout(activity).apply {
            gravity = Gravity.CENTER
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            tag = "gemini_chat_send_btn"
            contentDescription = tr("Send message", "মেসেজ পাঠান")
            ripple(this, pal.primary, 22)
            setOnClickListener {
                val msg = chatInput.text.toString().trim()
                if (msg.isNotEmpty()) {
                    chatInput.setText("")
                    sendChatPrompt(msg)
                } else {
                    Toast.makeText(activity, tr("Type a message first", "আগে কিছু লিখুন"), Toast.LENGTH_SHORT).show()
                }
            }
            addView(ImageView(activity).apply {
                setImageDrawable(AssistantIcons.drawable(activity, AssistantIcons.Kind.SEND, 0xFF031721.toInt(), 19))
            })
        }
        composerRow.addView(sendBtn)
        chatShell.addView(composerRow)
        card.addView(chatShell)

        renderChatMessages()
        refresh()
        return card
    }

    fun openVault() {
        GeminiVaultDialog.show(activity) {
            refresh()
        }
    }

    fun onRotationObserved(event: GeminiCommandInterpreter.KeyRotationEvent) {
        val msg = tr(
            "${event.fromLabel} limit reached → Auto-switched to ${event.toLabel}",
            "${event.fromLabel}-এর লিমিট শেষ → ${event.toLabel}-এ অটো-সুইচ হয়েছে"
        )
        rotationBannerText.text = msg
        rotationBannerBox.visibility = View.VISIBLE
        Toast.makeText(activity, "⚡ $msg", Toast.LENGTH_SHORT).show()
        refresh()
    }

    fun refresh() {
        if (!::activeKeyLabelText.isInitialized) return
        val summary = GeminiConfig.poolSummary(activity)
        val active = summary.activeSlot

        when {
            active == null -> {
                activeKeyDotIcon.setImageDrawable(
                    AssistantIcons.drawable(activity, AssistantIcons.Kind.ALERT_CIRCLE, pal.warn, 20)
                )
                activeKeyLabelText.text = tr("No AI API Key Configured", "কোনো AI API Key নেই")
                activeKeySubText.text = tr(
                    "Tap to open API Vault & add Gemini or BluesMinds keys",
                    "ট্যাপ করে API Vault খুলুন ও Gemini বা BluesMinds key যোগ করুন"
                )
                autoRouteBadgeText.text = tr("Add Keys", "Key যোগ করুন")
                vaultBtnLabel.text = tr("API Vault (0)", "API ভল্ট (০)")
                chatActiveChip.text = tr("Offline — add key to test chat", "অফলাইন — key যোগ করুন")
            }
            active.isBuiltInEnv -> {
                activeKeyDotIcon.setImageDrawable(
                    AssistantIcons.drawable(activity, AssistantIcons.Kind.CHECK_CIRCLE, pal.ok, 20)
                )
                activeKeyLabelText.text = tr("Built-in Secrets Key Active (Gemini)", "বিল্ট-ইন Secrets Key সক্রিয় (Gemini)")
                activeKeySubText.text = tr(
                    "Add Gemini or BluesMinds keys in API Vault for auto-failover",
                    "অটো-ফলব্যাকের জন্য API ভল্টে Gemini বা BluesMinds key যোগ করুন"
                )
                autoRouteBadgeText.text = tr("Secrets Key", "Secrets Key")
                vaultBtnLabel.text = tr("API Vault (0+1)", "API ভল্ট")
                chatActiveChip.text = tr("Built-in Gemini · gemini-2.5-flash", "Built-in Gemini · gemini-2.5-flash")
            }
            else -> {
                val effStatus = active.effectiveStatus()
                val iconKind = when (effStatus) {
                    GeminiConfig.KeyHealthStatus.READY -> AssistantIcons.Kind.CHECK_CIRCLE
                    GeminiConfig.KeyHealthStatus.COOLDOWN -> AssistantIcons.Kind.CLOCK
                    GeminiConfig.KeyHealthStatus.INVALID -> AssistantIcons.Kind.ALERT_CIRCLE
                }
                val iconColor = when (effStatus) {
                    GeminiConfig.KeyHealthStatus.READY -> pal.ok
                    GeminiConfig.KeyHealthStatus.COOLDOWN -> pal.warn
                    GeminiConfig.KeyHealthStatus.INVALID -> pal.danger
                }
                activeKeyDotIcon.setImageDrawable(AssistantIcons.drawable(activity, iconKind, iconColor, 20))
                activeKeyLabelText.text = "${active.label} (${active.provider.shortBadge}) · ${active.maskedKey()}"

                val modelLabel = GeminiConfig.activeDisplayModel(activity, active)
                val fallbackTag = if (summary.hasCrossProviderFallback) {
                    tr(" · Cross-Fallback", " · ক্রস-ফলব্যাক")
                } else ""
                activeKeySubText.text = tr(
                    "${summary.readyCount}/${summary.totalUserKeys} Ready · ${active.provider.displayName}: $modelLabel$fallbackTag",
                    "${summary.totalUserKeys} টির ${summary.readyCount} টি সচল · ${active.provider.displayName}: $modelLabel$fallbackTag"
                )
                autoRouteBadgeText.text = if (summary.hasCrossProviderFallback) {
                    tr("Dual-Provider", "ডুয়াল প্রোভাইডার")
                } else if (summary.autoRouteEnabled) {
                    tr("Auto-Route ON", "অটো-রাউট চালু")
                } else {
                    active.provider.displayName
                }
                val isBm = active.provider == GeminiConfig.AiProvider.BLUESMINDS
                val provColor = if (isBm) 0xFFA88BFF.toInt() else pal.primary
                val provSoft = if (isBm) 0xFF211842.toInt() else pal.primarySoft
                autoRouteBadge.background = roundedBg(provSoft, 99, provColor)
                autoRouteBadgeText.setTextColor(provColor)
                vaultBtnLabel.text = tr("API Vault (${summary.totalUserKeys})", "API ভল্ট (${summary.totalUserKeys})")
                chatActiveChip.text = "${active.provider.displayName} · $modelLabel"
                chatActiveChip.setTextColor(provColor)
            }
        }

        val lastBanner = GeminiConfig.getLastRotationBanner(activity)
        if (!lastBanner.isNullOrBlank()) {
            rotationBannerText.text = lastBanner
            rotationBannerBox.visibility = View.VISIBLE
        } else {
            rotationBannerBox.visibility = View.GONE
        }
    }

    private fun runQuickHealthTest() {
        val active = GeminiConfig.getActiveSlot(activity)
        if (active == null) {
            Toast.makeText(activity, tr("Add a Gemini or BluesMinds key in API Vault first", "আগে API ভল্টে key যোগ করুন"), Toast.LENGTH_SHORT).show()
            openVault()
            return
        }
        healthBadge.text = tr("Testing ${active.label}…", "${active.label} টেস্ট করা হচ্ছে…")
        healthBadge.setTextColor(pal.warn)
        healthBadge.background = roundedBg(pal.warnSoft, 10, pal.warn)
        GeminiCommandInterpreter.testKeyHealth(activity, active.apiKey, active.provider) { health ->
            if (activity.isFinishing || activity.isDestroyed) return@testKeyHealth
            refresh()
            if (health.ok) {
                healthBadge.text = "${active.label}: " + tr(health.messageEn, health.messageBn)
                healthBadge.setTextColor(pal.ok)
                healthBadge.background = roundedBg(pal.okSoft, 10, pal.ok)
            } else {
                healthBadge.text = "${active.label}: " + tr(health.messageEn, health.messageBn)
                healthBadge.setTextColor(pal.danger)
                healthBadge.background = roundedBg(pal.dangerSoft, 10, pal.danger)
            }
        }
    }

    private fun sendChatPrompt(prompt: String) {
        lastUserPrompt = prompt
        chatHistory.add(GeminiCommandInterpreter.ChatTurn(isUser = true, text = prompt))
        isThinking = true
        renderChatMessages()

        healthBadge.text = tr("Sending via Multi-Key Auto-Router…", "অটো-রাউট ইঞ্জিন দিয়ে পাঠানো হচ্ছে…")
        healthBadge.setTextColor(pal.warn)
        healthBadge.background = roundedBg(pal.warnSoft, 10, pal.warn)

        GeminiCommandInterpreter.chat(
            ctx = activity,
            history = chatHistory.dropLast(1),
            userMessage = prompt
        ) { res ->
            if (activity.isFinishing || activity.isDestroyed) return@chat
            isThinking = false
            if (res.ok && !res.replyText.isNullOrBlank()) {
                chatHistory.add(
                    GeminiCommandInterpreter.ChatTurn(
                        isUser = false,
                        text = res.replyText,
                        keyLabel = res.keyLabelUsed,
                        modelUsed = res.modelUsed,
                        latencyMs = res.latencyMs,
                        rotatedFromLabel = res.rotatedFromLabel,
                        isError = false
                    )
                )
                val keyPart = res.keyLabelUsed?.let { " · $it" }.orEmpty()
                healthBadge.text = tr(
                    "Working ✓ · ${res.modelUsed ?: "Gemini"}$keyPart · ${res.latencyMs}ms",
                    "কাজ করছে ✓ · ${res.modelUsed ?: "Gemini"}$keyPart · ${res.latencyMs}ms"
                )
                healthBadge.setTextColor(pal.ok)
                healthBadge.background = roundedBg(pal.okSoft, 10, pal.ok)
            } else {
                val errMsg = if (isBn) {
                    res.errorBn ?: res.errorEn ?: "উত্তর আসেনি"
                } else {
                    res.errorEn ?: "No reply received"
                }
                chatHistory.add(
                    GeminiCommandInterpreter.ChatTurn(
                        isUser = false,
                        text = errMsg,
                        isError = true
                    )
                )
                healthBadge.text = tr("Failed ✕ · $errMsg", "ব্যর্থ ✕ · $errMsg")
                healthBadge.setTextColor(pal.danger)
                healthBadge.background = roundedBg(pal.dangerSoft, 10, pal.danger)
            }
            refresh()
            renderChatMessages()
        }
    }

    private fun renderChatMessages() {
        chatMessagesContainer.removeAllViews()
        if (chatHistory.isEmpty() && !isThinking) {
            chatMessagesContainer.addView(LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = roundedBg(pal.cardAlt, 14, pal.border)
                setPadding(dp(14), dp(18), dp(14), dp(18))
                addView(ImageView(activity).apply {
                    setImageDrawable(AssistantIcons.drawable(activity, AssistantIcons.Kind.CHATS, pal.primary, 26))
                    layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply { bottomMargin = dp(6) }
                })
                addView(TextView(activity).apply {
                    text = tr(
                        "Test your API Vault live right here",
                        "এখানেই মেসেজ পাঠিয়ে আপনার API Vault পরীক্ষা করুন"
                    )
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(pal.text)
                    gravity = Gravity.CENTER
                })
                addView(TextView(activity).apply {
                    text = tr(
                        "If one key hits its token or quota limit, EMO automatically switches to the next key and shows the attribution tag.",
                        "কোনো key-র টোকেন লিমিট শেষ হলে EMO নিজেই পরের key-তে সুইচ করবে এবং নিচে ব্যাজ দেখাবে।"
                    )
                    textSize = 11.5f
                    setTextColor(pal.subText)
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(4) }
                })
            })
            return
        }

        for (turn in chatHistory.takeLast(8)) {
            if (!turn.isUser && !turn.rotatedFromLabel.isNullOrBlank()) {
                chatMessagesContainer.addView(LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    background = roundedBg(pal.warnSoft, 99, pal.warn)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        gravity = Gravity.CENTER_HORIZONTAL
                        bottomMargin = dp(6)
                    }
                    addView(ImageView(activity).apply {
                        setImageDrawable(AssistantIcons.drawable(activity, AssistantIcons.Kind.BOLT, pal.warn, 12))
                        layoutParams = LinearLayout.LayoutParams(dp(12), dp(12)).apply { marginEnd = dp(4) }
                    })
                    addView(TextView(activity).apply {
                        text = tr(
                            "Auto-switched ${turn.rotatedFromLabel} → ${turn.keyLabel ?: "Next Key"}",
                            "অটো-সুইচ: ${turn.rotatedFromLabel} → ${turn.keyLabel ?: "পরের Key"}"
                        )
                        textSize = 11f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(pal.warn)
                    })
                })
            }

            if (turn.isUser) {
                val wrap = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.END
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(8) }
                }
                val bubble = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    background = bubbleBg(pal.bubbleUser, isUser = true, stroke = pal.primary)
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginStart = dp(40) }
                    addView(TextView(activity).apply {
                        text = turn.text
                        textSize = 13f
                        setTextColor(pal.text)
                    })
                }
                wrap.addView(bubble)
                chatMessagesContainer.addView(wrap)
            } else if (turn.isError) {
                val errBox = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    background = bubbleBg(pal.dangerSoft, isUser = false, stroke = pal.danger)
                    setPadding(dp(12), dp(9), dp(12), dp(9))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        marginEnd = dp(24)
                        bottomMargin = dp(8)
                    }
                    addView(LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        addView(ImageView(activity).apply {
                            setImageDrawable(AssistantIcons.drawable(activity, AssistantIcons.Kind.ALERT_CIRCLE, pal.danger, 16))
                            layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(6) }
                        })
                        addView(TextView(activity).apply {
                            text = turn.text
                            textSize = 12.5f
                            setTextColor(pal.danger)
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        })
                    })
                    if (lastUserPrompt.isNotBlank()) {
                        addView(LinearLayout(activity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            minimumHeight = dp(38)
                            setPadding(dp(10), dp(4), dp(10), dp(4))
                            ripple(this, pal.cardAlt, 10, pal.border)
                            setOnClickListener { sendChatPrompt(lastUserPrompt) }
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { topMargin = dp(6) }
                            addView(ImageView(activity).apply {
                                setImageDrawable(AssistantIcons.drawable(activity, AssistantIcons.Kind.REFRESH, pal.text, 14))
                                layoutParams = LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(5) }
                            })
                            addView(TextView(activity).apply {
                                text = tr("Retry", "আবার চেষ্টা করুন")
                                textSize = 11.5f
                                setTypeface(null, Typeface.BOLD)
                                setTextColor(pal.text)
                            })
                        })
                    }
                }
                chatMessagesContainer.addView(errBox)
            } else {
                val aiBubble = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    background = bubbleBg(pal.bubbleAi, isUser = false, stroke = pal.border)
                    setPadding(dp(12), dp(9), dp(12), dp(8))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        marginEnd = dp(28)
                        bottomMargin = dp(8)
                    }
                }
                val topRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.TOP
                    addView(MiniEmoAvatarView(activity, FaceId.JOY).apply {
                        layoutParams = LinearLayout.LayoutParams(dp(26), dp(18)).apply {
                            marginEnd = dp(8)
                            topMargin = dp(2)
                        }
                    })
                    addView(TextView(activity).apply {
                        text = turn.text
                        textSize = 13f
                        setTextColor(pal.text)
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    })
                }
                aiBubble.addView(topRow)

                val metaRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(6) }
                }
                val attribution = listOfNotNull(
                    turn.keyLabel,
                    turn.modelUsed,
                    turn.latencyMs.takeIf { it > 0L }?.let { "${it}ms" }
                ).joinToString(" · ")
                metaRow.addView(TextView(activity).apply {
                    text = attribution.ifBlank { "EMO" }
                    textSize = 10.5f
                    setTextColor(pal.primary)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                metaRow.addView(LinearLayout(activity).apply {
                    gravity = Gravity.CENTER
                    minimumWidth = dp(36)
                    minimumHeight = dp(32)
                    contentDescription = tr("Copy reply", "উত্তর কপি করুন")
                    ripple(this, pal.cardAlt, 8)
                    setOnClickListener {
                        val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("EMO Reply", turn.text))
                        Toast.makeText(activity, tr("Copied reply", "উত্তর কপি হয়েছে"), Toast.LENGTH_SHORT).show()
                    }
                    addView(ImageView(activity).apply {
                        setImageDrawable(AssistantIcons.drawable(activity, AssistantIcons.Kind.COPY, pal.subText, 14))
                    })
                })
                aiBubble.addView(metaRow)
                chatMessagesContainer.addView(aiBubble)
            }
        }

        if (isThinking) {
            val activeLabel = GeminiConfig.getActiveSlot(activity)?.label ?: "Gemini"
            chatMessagesContainer.addView(LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                tag = "gemini_thinking_bubble"
                background = bubbleBg(pal.cardAlt, isUser = false, stroke = pal.primary)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) }
                addView(MiniEmoAvatarView(activity, FaceId.CURIOUS).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(26), dp(18)).apply { marginEnd = dp(8) }
                })
                addView(TextView(activity).apply {
                    text = tr("Thinking with $activeLabel…", "$activeLabel দিয়ে ভাবছে…")
                    textSize = 12f
                    setTextColor(pal.primary)
                })
            })
        }

        Handler(Looper.getMainLooper()).post {
            chatScroller.fullScroll(View.FOCUS_DOWN)
        }
    }

    private class MiniEmoAvatarView(
        context: Context,
        private val face: FaceId
    ) : View(context) {
        private val platePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF060A10.toInt() }
        private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x7736D1FF
            style = Paint.Style.STROKE
            strokeWidth = (1.1f * context.resources.displayMetrics.density).coerceAtLeast(1f)
        }
        private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF36D1FF.toInt() }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (width <= 0 || height <= 0) return
            val w = width.toFloat()
            val h = height.toFloat()
            FaceRenderer.draw(
                canvas = canvas,
                face = face,
                cx = w / 2f,
                cy = h / 2f,
                plateW = w * 0.94f,
                plateH = h * 0.92f,
                eyeGap = w * 0.40f,
                eyeSize = h * 0.34f,
                blink = 0f,
                eyePaint = eyePaint,
                platePaint = platePaint,
                plateOutline = outlinePaint,
                glow = true
            )
        }
    }
}
