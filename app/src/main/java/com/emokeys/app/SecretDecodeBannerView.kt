package com.emokeys.app

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.min

/**
 * কিবোর্ডের ঠিক উপরে থাকা নিবেদিত Decrypted Secret Message বার।
 * ব্যবহারকারী কোনো গোপন কোড কপি করলে এখানে আসল মেসেজ, প্রেরকের নাম,
 * এক-ট্যাপ Reply বাটন, Copy ও Close বাটন এবং ১৫ সেকেন্ডের auto-hide টাইমার দেখায়।
 */
class SecretDecodeBannerView(context: Context) : FrameLayout(context) {

    sealed class BannerState {
        object Hidden : BannerState()
        data class Decoded(
            val senderName: String,
            val plainText: String,
            val cipherText: String,
            val durationMs: Long = DEFAULT_AUTO_HIDE_MS,
            val isOpenMode: Boolean = false,
        ) : BannerState()

        data class Unrecognized(
            val cipherText: String,
            val durationMs: Long = UNKNOWN_AUTO_HIDE_MS,
        ) : BannerState()

        data class SetupGuide(
            val guide: SetupGuidance.SetupGuide,
        ) : BannerState()

        data class TikTokLink(
            val key: String,
            val rawUrl: String,
            val shortTitle: String,
            val kind: TikTokMediaKind,
            val status: TikTokDownloadCoordinator.DownloadStatus,
            val durationMs: Long = TikTokDownloadCoordinator.BANNER_TTL_MS,
        ) : BannerState()
    }

    interface Listener {
        fun onReplyClicked(senderName: String)
        fun onCopyPlainClicked(plainText: String)
        fun onOpenVaultClicked()
        fun onGuideActionClicked(action: SetupGuidance.GuideAction) {}
        fun onTikTokDownloadClicked(rawUrl: String) {}
        fun onTikTokCancelClicked(key: String) {}
        fun onTikTokOpenMediaClicked(uriString: String, isVideo: Boolean) {}
        fun onTikTokDismissed(key: String) {}
        fun onDismissed() {}
    }

    var listener: Listener? = null

    private val d = resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * d).toInt()
    private fun dpF(v: Float): Float = v * d

    private var theme: KeyboardTheme = ThemeStore.resolve(context)
    private var currentState: BannerState = BannerState.Hidden
    private var expanded = false

    private val cardContainer: LinearLayout
    private val topRow: LinearLayout
    private val senderBadge: TextView
    private val messageText: TextView
    private val replyBtn: TextView
    private val copyBtn: TextView
    private val vaultBtn: TextView
    private val guideActionBtn: TextView
    private val tiktokActionBtn: TextView
    private val closeBtn: TextView
    private val progressTrack: FrameLayout
    private val progressFill: View

    private val handler = Handler(Looper.getMainLooper())
    private var progressAnimator: ValueAnimator? = null
    private val autoHideRunnable = Runnable {
        val dismissedTikTokKey = (currentState as? BannerState.TikTokLink)?.key
        hide()
        if (dismissedTikTokKey != null) {
            listener?.onTikTokDismissed(dismissedTikTokKey)
        } else {
            listener?.onDismissed()
        }
    }

    init {
        visibility = View.GONE
        setPadding(dp(8f), dp(4f), dp(8f), dp(4f))

        cardContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            elevation = dpF(2f)
        }

        topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10f), dp(7f), dp(6f), dp(6f))
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            )
        }

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6f)
            }
            setOnClickListener {
                if (currentState is BannerState.Decoded) {
                    expanded = !expanded
                    messageText.maxLines = if (expanded) 8 else 2
                }
            }
        }

        senderBadge = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            tag = "secret_banner_sender"
        }

        messageText = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(2f), 0, 0)
            tag = "secret_banner_text"
        }

        textCol.addView(senderBadge)
        textCol.addView(messageText)

        replyBtn = TextView(context).apply {
            text = "↩ Reply"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = dp(38f)
            setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
            contentDescription = "Reply in Secret Mode"
            tag = "secret_banner_reply_btn"
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(4f) }
            setOnClickListener {
                val st = currentState as? BannerState.Decoded ?: return@setOnClickListener
                val sender = if (st.isOpenMode) SecretCipher.OPEN_SENDER_LABEL else st.senderName
                hide()
                listener?.onReplyClicked(sender)
            }
        }

        copyBtn = TextView(context).apply {
            text = "📋"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            minWidth = dp(40f)
            minHeight = dp(38f)
            contentDescription = "Copy decoded message"
            tag = "secret_banner_copy_btn"
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(4f) }
            setOnClickListener {
                val st = currentState as? BannerState.Decoded ?: return@setOnClickListener
                listener?.onCopyPlainClicked(st.plainText)
            }
        }

        vaultBtn = TextView(context).apply {
            text = "Vault"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = dp(38f)
            setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
            contentDescription = "Open Secret Vault"
            tag = "secret_banner_vault_btn"
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(4f) }
            setOnClickListener {
                hide()
                listener?.onOpenVaultClicked()
            }
        }

        guideActionBtn = TextView(context).apply {
            text = if (AppLocale.isBangla(context)) "সেটআপ" else "Setup"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = dp(38f)
            setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
            contentDescription = "Open setup"
            tag = "secret_banner_guide_action_btn"
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(4f) }
            setOnClickListener {
                val st = currentState as? BannerState.SetupGuide ?: return@setOnClickListener
                val act = st.guide.action
                hide()
                listener?.onGuideActionClicked(act)
            }
        }

        tiktokActionBtn = TextView(context).apply {
            text = if (AppLocale.isBangla(context)) "⬇ ডাউনলোড" else "⬇ Download"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = dp(38f)
            setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
            contentDescription = "Download TikTok media"
            tag = "secret_banner_tiktok_btn"
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(4f) }
            setOnClickListener {
                val st = currentState as? BannerState.TikTokLink ?: return@setOnClickListener
                when (val s = st.status) {
                    is TikTokDownloadCoordinator.DownloadStatus.Idle,
                    is TikTokDownloadCoordinator.DownloadStatus.Failed -> {
                        listener?.onTikTokDownloadClicked(st.rawUrl)
                    }
                    is TikTokDownloadCoordinator.DownloadStatus.Resolving,
                    is TikTokDownloadCoordinator.DownloadStatus.Downloading -> {
                        listener?.onTikTokCancelClicked(st.key)
                    }
                    is TikTokDownloadCoordinator.DownloadStatus.Completed -> {
                        hide()
                        listener?.onTikTokOpenMediaClicked(s.savedUriString, s.isVideo)
                    }
                }
            }
        }

        closeBtn = TextView(context).apply {
            text = "✕"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minWidth = dp(40f)
            minHeight = dp(38f)
            contentDescription = "Dismiss banner"
            tag = "secret_banner_close_btn"
            setOnClickListener {
                val dismissedTikTokKey = (currentState as? BannerState.TikTokLink)?.key
                hide()
                if (dismissedTikTokKey != null) {
                    listener?.onTikTokDismissed(dismissedTikTokKey)
                } else {
                    listener?.onDismissed()
                }
            }
        }

        topRow.addView(textCol)
        topRow.addView(replyBtn)
        topRow.addView(copyBtn)
        topRow.addView(vaultBtn)
        topRow.addView(guideActionBtn)
        topRow.addView(tiktokActionBtn)
        topRow.addView(closeBtn)

        progressTrack = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                dp(3f).coerceAtLeast(2)
            )
        }
        progressFill = View(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT
            )
        }
        progressTrack.addView(progressFill)

        cardContainer.addView(topRow)
        cardContainer.addView(progressTrack)
        addView(cardContainer)

        applyThemeColors()
    }

    fun reloadTheme() {
        theme = ThemeStore.resolve(context)
        applyThemeColors()
    }

    fun currentState(): BannerState = currentState

    fun showDecoded(
        senderName: String,
        plainText: String,
        cipherText: String,
        durationMs: Long = DEFAULT_AUTO_HIDE_MS,
        isOpenMode: Boolean = false,
    ) {
        val state = BannerState.Decoded(senderName, plainText, cipherText, durationMs, isOpenMode)
        currentState = state
        expanded = false

        val isBn = AppLocale.isBangla(context)
        senderBadge.text = if (isOpenMode) {
            if (isBn) "🔓 পিন ছাড়া · গোপন বার্তা" else "🔓 EMO Open · No-PIN Secret"
        } else {
            if (isBn) "🔓 $senderName · গোপন বার্তা" else "🔓 $senderName · Secret Message"
        }
        messageText.maxLines = 2
        messageText.text = plainText

        replyBtn.visibility = View.VISIBLE
        copyBtn.visibility = View.VISIBLE
        vaultBtn.visibility = View.GONE
        guideActionBtn.visibility = View.GONE
        tiktokActionBtn.visibility = View.GONE
        visibility = View.VISIBLE

        startTimer(durationMs)
    }

    fun showUnrecognized(
        cipherText: String,
        durationMs: Long = UNKNOWN_AUTO_HIDE_MS,
    ) {
        currentState = BannerState.Unrecognized(cipherText, durationMs)
        expanded = false
        val isBn = AppLocale.isBangla(context)

        senderBadge.text = if (isBn) "🔒 অজানা Secret Code" else "🔒 Unknown Secret Code"
        messageText.maxLines = 2
        messageText.text = if (isBn) {
            "এই কোডের passphrase সেভ নেই — Vault-এ গিয়ে Contact বা Invite ইমপোর্ট করুন"
        } else {
            "No matching passphrase saved — open Vault to add a Contact or import an Invite"
        }

        replyBtn.visibility = View.GONE
        copyBtn.visibility = View.GONE
        vaultBtn.visibility = View.VISIBLE
        guideActionBtn.visibility = View.GONE
        tiktokActionBtn.visibility = View.GONE
        visibility = View.VISIBLE

        startTimer(durationMs)
    }

    fun showGuide(guide: SetupGuidance.SetupGuide) {
        currentState = BannerState.SetupGuide(guide)
        expanded = false

        senderBadge.text = guide.title
        messageText.maxLines = 4
        messageText.text = guide.steps

        replyBtn.visibility = View.GONE
        copyBtn.visibility = View.GONE
        vaultBtn.visibility = View.GONE
        tiktokActionBtn.visibility = View.GONE
        if (!guide.actionLabel.isNullOrBlank() && guide.action != SetupGuidance.GuideAction.NONE) {
            guideActionBtn.text = guide.actionLabel
            guideActionBtn.visibility = View.VISIBLE
        } else {
            guideActionBtn.visibility = View.GONE
        }
        visibility = View.VISIBLE

        startTimer(guide.durationMs)
    }

    fun showTikTokLink(state: BannerState.TikTokLink) {
        currentState = state
        expanded = false
        val isBn = AppLocale.isBangla(context)

        val badgePrefix = when (state.kind) {
            TikTokMediaKind.PHOTO_SLIDESHOW -> if (isBn) "🖼️ TikTok ফটো" else "🖼️ TikTok Photos"
            TikTokMediaKind.VIDEO -> if (isBn) "🎬 TikTok ভিডিও" else "🎬 TikTok Video"
            TikTokMediaKind.UNKNOWN -> "🎬 TikTok"
        }

        replyBtn.visibility = View.GONE
        copyBtn.visibility = View.GONE
        vaultBtn.visibility = View.GONE
        guideActionBtn.visibility = View.GONE
        tiktokActionBtn.visibility = View.VISIBLE
        visibility = View.VISIBLE

        messageText.maxLines = 2
        messageText.text = state.shortTitle

        when (val st = state.status) {
            is TikTokDownloadCoordinator.DownloadStatus.Idle -> {
                senderBadge.text = if (isBn) "$badgePrefix · HD লিংক পাওয়া গেছে" else "$badgePrefix · HD Ready"
                tiktokActionBtn.text = if (isBn) "⬇ ডাউনলোড" else "⬇ Download"
                tiktokActionBtn.contentDescription = "Download TikTok media"
                startTimer(state.durationMs)
            }
            is TikTokDownloadCoordinator.DownloadStatus.Resolving -> {
                stopTimer()
                senderBadge.text = if (isBn) "$badgePrefix · লোড হচ্ছে…" else "$badgePrefix · Preparing…"
                tiktokActionBtn.text = "⏳ 0%"
                tiktokActionBtn.contentDescription = "Cancel TikTok download"
                progressFill.pivotX = 0f
                progressFill.scaleX = 0.08f
            }
            is TikTokDownloadCoordinator.DownloadStatus.Downloading -> {
                stopTimer()
                val pct = st.percent.coerceIn(0, 100)
                val itemSuffix = if (st.isPhoto && st.totalItems > 1) " (${st.currentItem}/${st.totalItems})" else ""
                senderBadge.text = if (isBn) "$badgePrefix · সেভ হচ্ছে $pct%$itemSuffix" else "$badgePrefix · Saving $pct%$itemSuffix"
                tiktokActionBtn.text = "⏳ $pct%"
                tiktokActionBtn.contentDescription = "Cancel TikTok download"
                progressFill.pivotX = 0f
                progressFill.scaleX = (pct / 100f).coerceIn(0.03f, 1f)
            }
            is TikTokDownloadCoordinator.DownloadStatus.Completed -> {
                senderBadge.text = if (isBn) "$badgePrefix · গ্যালারিতে সেভ হয়েছে ✓" else "$badgePrefix · Saved to Gallery ✓"
                tiktokActionBtn.text = if (isBn) "✓ দেখুন" else "✓ View"
                tiktokActionBtn.contentDescription = "View saved TikTok media"
                startTimer(TikTokDownloadCoordinator.DONE_BANNER_TTL_MS)
            }
            is TikTokDownloadCoordinator.DownloadStatus.Failed -> {
                senderBadge.text = if (isBn) "$badgePrefix · ব্যর্থ" else "$badgePrefix · Failed"
                tiktokActionBtn.text = if (isBn) "↻ আবার" else "↻ Retry"
                tiktokActionBtn.contentDescription = "Retry TikTok download"
                startTimer(TikTokDownloadCoordinator.DONE_BANNER_TTL_MS)
            }
        }
    }

    fun hide() {
        stopTimer()
        if (currentState != BannerState.Hidden) {
            currentState = BannerState.Hidden
            messageText.text = ""
            senderBadge.text = ""
        }
        visibility = View.GONE
    }

    override fun onDetachedFromWindow() {
        stopTimer()
        super.onDetachedFromWindow()
    }

    private fun startTimer(durationMs: Long) {
        stopTimer()
        val safeDuration = durationMs.coerceAtLeast(1000L)
        handler.postDelayed(autoHideRunnable, safeDuration)

        progressFill.scaleX = 1f
        progressFill.pivotX = 0f
        progressAnimator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = safeDuration
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                progressFill.scaleX = anim.animatedValue as Float
            }
            start()
        }
    }

    private fun stopTimer() {
        handler.removeCallbacks(autoHideRunnable)
        progressAnimator?.cancel()
        progressAnimator = null
    }

    private val needsDarkSurface: Boolean
        get() = theme.usesImage || (theme.bgAsset != null && theme.dark)

    private fun outerBgColor(): Int =
        if (needsDarkSurface) 0xEB15171E.toInt() else theme.bg

    private fun cardBgColor(): Int =
        if (needsDarkSurface) 0xF0222634.toInt() else theme.popup

    private fun strokeColor(): Int =
        if (theme.border != 0) theme.border else theme.badgeStroke

    private fun pillRipple(fill: Int, stroke: Int, cornerDp: Float): RippleDrawable {
        val gd = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(cornerDp)
            setColor(fill)
            if (stroke != 0) {
                setStroke(dp(1f).coerceAtLeast(1), stroke)
            }
        }
        return RippleDrawable(ColorStateList.valueOf(theme.press), gd, null)
    }

    private fun applyThemeColors() {
        setBackgroundColor(outerBgColor())
        val corner = min(14f, theme.radiusDp + 4f)
        cardContainer.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(corner)
            setColor(cardBgColor())
            setStroke(dp(1.2f).coerceAtLeast(1), strokeColor())
        }

        senderBadge.setTextColor(theme.accent)
        messageText.setTextColor(theme.text)

        replyBtn.setTextColor(theme.onAccent)
        replyBtn.background = pillRipple(theme.accent, theme.accent, 10f)

        copyBtn.setTextColor(theme.text)
        copyBtn.background = pillRipple(theme.actionBg, theme.pillStroke, 10f)

        vaultBtn.setTextColor(theme.accent)
        vaultBtn.background = pillRipple(theme.badgeBg, theme.badgeStroke, 10f)

        guideActionBtn.setTextColor(theme.onAccent)
        guideActionBtn.background = pillRipple(theme.accent, theme.accent, 10f)

        tiktokActionBtn.setTextColor(theme.onAccent)
        tiktokActionBtn.background = pillRipple(theme.accent, theme.accent, 10f)

        closeBtn.setTextColor(theme.text)
        closeBtn.background = pillRipple(theme.actionBg, theme.pillStroke, 10f)

        progressTrack.setBackgroundColor(withAlpha(theme.shadow, 50))
        progressFill.setBackgroundColor(theme.accent)
    }

    companion object {
        const val DEFAULT_AUTO_HIDE_MS = 15_000L
        const val UNKNOWN_AUTO_HIDE_MS = 6_000L
    }
}
