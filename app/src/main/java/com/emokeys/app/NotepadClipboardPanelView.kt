package com.emokeys.app

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.min

/**
 * KeyboardView, NotepadClipboardPanelView ও EmojiPanelView-কে একই Container-এ ধরে রাখে এবং
 * প্যানেল খোলা/বন্ধ হলেও ঠিক KeyboardView-এর সমান height লক করে রাখে (size jump করে না)।
 */
class KeyboardHostLayout(
    context: Context,
    val keyboardView: KeyboardView = KeyboardView(context),
    val panelView: NotepadClipboardPanelView = NotepadClipboardPanelView(context),
    val emojiPanelView: EmojiPanelView = EmojiPanelView(context),
    val videoBackdrop: LiveWallpaperVideoView = LiveWallpaperVideoView(context),
) : FrameLayout(context) {

    enum class HostMode {
        KEYBOARD,
        CLIPBOARD,
        EMOJI,
    }

    var mode: HostMode = HostMode.KEYBOARD
        private set

    private var livePrivacyMode: Boolean = false

    init {
        videoBackdrop.layoutParams = LayoutParams(
            LayoutParams.MATCH_PARENT,
            LayoutParams.MATCH_PARENT
        )
        keyboardView.layoutParams = LayoutParams(
            LayoutParams.MATCH_PARENT,
            LayoutParams.WRAP_CONTENT
        )
        panelView.visibility = View.GONE
        panelView.layoutParams = LayoutParams(
            LayoutParams.MATCH_PARENT,
            LayoutParams.MATCH_PARENT
        )
        emojiPanelView.visibility = View.GONE
        emojiPanelView.layoutParams = LayoutParams(
            LayoutParams.MATCH_PARENT,
            LayoutParams.MATCH_PARENT
        )
        addView(videoBackdrop)
        addView(keyboardView)
        addView(panelView)
        addView(emojiPanelView)
        reloadTheme()
    }

    fun reloadTheme(previewAiOverride: AiGeneratedTheme? = null) {
        val aiSpec = previewAiOverride ?: ThemeStore.resolveAiSpec(context)
        val aiVideoFile = aiSpec?.wallpaper
            ?.takeIf { it.mediaKind == AiWallpaperMediaKind.VIDEO && it.mediaPath.isNotBlank() }
            ?.mediaPath
            ?.let { java.io.File(it) }
            ?.takeIf { it.exists() && it.length() > 0L }

        if (aiVideoFile != null) {
            val poster = aiSpec.wallpaper.mediaPosterPath
                .takeIf { it.isNotBlank() }
                ?.let { AiWallpaperMediaManager.loadBitmapScaled(it, 540) }
            videoBackdrop.setVideoSource(aiVideoFile, poster)
            videoBackdrop.setPrivacyMode(livePrivacyMode)
        } else {
            val theme = ThemeStore.resolve(context)
            if (theme.usesLiveVideo) {
                val videoFile = LiveWallpaperRepository.activeVideoFile(context)
                val poster = LiveWallpaperRepository.activePosterBitmap(context)
                videoBackdrop.setVideoSource(videoFile, poster)
                videoBackdrop.setPrivacyMode(livePrivacyMode)
            } else {
                videoBackdrop.clearVideo()
            }
        }
        keyboardView.setPreviewAiTheme(previewAiOverride)
        keyboardView.reloadTheme()
        panelView.reloadTheme()
        emojiPanelView.reloadTheme()
    }

    fun setLiveVideoPrivacyMode(privacy: Boolean) {
        livePrivacyMode = privacy
        videoBackdrop.setPrivacyMode(privacy)
    }

    fun pauseLiveVideo() {
        videoBackdrop.pausePlayback()
    }

    fun resumeLiveVideo() {
        videoBackdrop.resumePlayback()
    }

    fun setMode(newMode: HostMode) {
        mode = newMode
        keyboardView.visibility = if (newMode == HostMode.KEYBOARD) View.VISIBLE else View.INVISIBLE
        panelView.visibility = if (newMode == HostMode.CLIPBOARD) View.VISIBLE else View.GONE
        emojiPanelView.visibility = if (newMode == HostMode.EMOJI) View.VISIBLE else View.GONE
        if (newMode != HostMode.CLIPBOARD) panelView.setManageMode(false)
        if (newMode != HostMode.EMOJI) emojiPanelView.dismissTonePopup()
        when (newMode) {
            HostMode.KEYBOARD -> keyboardView.requestLayout()
            HostMode.CLIPBOARD -> panelView.requestLayout()
            HostMode.EMOJI -> emojiPanelView.requestLayout()
        }
        requestLayout()
        invalidate()
    }

    fun showPanel(show: Boolean) {
        setMode(if (show) HostMode.CLIPBOARD else HostMode.KEYBOARD)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        measureChild(keyboardView, widthMeasureSpec, heightMeasureSpec)
        val lockedW = keyboardView.measuredWidth
        val lockedH = keyboardView.measuredHeight
        if (videoBackdrop.visibility != View.GONE) {
            videoBackdrop.measure(
                MeasureSpec.makeMeasureSpec(lockedW, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(lockedH, MeasureSpec.EXACTLY)
            )
        }
        if (panelView.visibility != View.GONE) {
            panelView.measure(
                MeasureSpec.makeMeasureSpec(lockedW, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(lockedH, MeasureSpec.EXACTLY)
            )
        }
        if (emojiPanelView.visibility != View.GONE) {
            emojiPanelView.measure(
                MeasureSpec.makeMeasureSpec(lockedW, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(lockedH, MeasureSpec.EXACTLY)
            )
        }
        setMeasuredDimension(lockedW, lockedH)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val w = right - left
        val h = bottom - top
        if (videoBackdrop.visibility != View.GONE) {
            videoBackdrop.layout(0, 0, w, h)
        }
        keyboardView.layout(0, 0, w, h)
        if (panelView.visibility != View.GONE) {
            panelView.layout(0, 0, w, h)
        }
        if (emojiPanelView.visibility != View.GONE) {
            emojiPanelView.layout(0, 0, w, h)
        }
    }
}

/**
 * Gboard-style 2-column scrollable Clipboard & Notepad panel:
 *  - Keyboard-এর exact একই height-এ ফিট হয় (size up/down jump করে না)
 *  - ৪ লাইনের readable কার্ড (পুরো লেখা স্পষ্ট দেখা যায়)
 *  - Pinned (Saved Notes) ও Recent (Clipboard History) আলাদা সেকশন
 *  - প্রতিটি কার্ডে Pin / Unpin, Edit ও Remove সাপোর্ট (Manage মোড বা Long-Press দিয়ে)
 *  - "+ Note" বাটন দিয়ে সরাসরি নতুন নোট যোগ করার সুবিধা
 */
class NotepadClipboardPanelView(context: Context) : FrameLayout(context) {

    interface Listener {
        fun onBackToKeyboard()
        fun onPasteItem(text: String)
        fun onAddNewNote()
        fun onPinRecent(text: String)
        fun onUnpinNote(index: Int, text: String)
        fun onEditPinned(index: Int, text: String)
        fun onEditRecent(text: String)
        fun onRemovePinned(index: Int, text: String)
        fun onRemoveRecent(text: String)
        fun onClearRecent()
        fun onDecodeCipher(text: String) {}
        fun onDownloadTikTok(rawText: String) {}
        fun onCancelTikTokDownload(key: String) {}
        fun onOpenDownloadedTikTok(uriString: String, isVideo: Boolean) {}
    }

    var listener: Listener? = null

    private val d = resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * d).toInt()
    private fun dpF(v: Float): Float = v * d

    private var theme: KeyboardTheme = ThemeStore.resolve(context)
    private var pinnedItems: List<String> = emptyList()
    private var recentItems: List<String> = emptyList()
    private var tiktokStates: Map<String, TikTokDownloadCoordinator.EntryState> = emptyMap()
    private var manageMode = false

    private val rootCol: LinearLayout
    private val headerRow: LinearLayout
    private val backBtn: TextView
    private val titleView: TextView
    private val addNoteBtn: TextView
    private val manageBtn: TextView
    private val dividerView: View
    private val scrollView: ScrollView
    private val listContainer: LinearLayout

    init {
        rootCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }

        headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6f), dp(4f), dp(8f), dp(4f))
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(48f))
        }

        backBtn = TextView(context).apply {
            text = "‹"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minWidth = dp(44f)
            minHeight = dp(40f)
            contentDescription = "Back to keyboard"
            tag = "panel_back_btn"
            setOnClickListener { listener?.onBackToKeyboard() }
        }

        titleView = TextView(context).apply {
            text = "📋 Clipboard & Notes"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(4f), 0, dp(8f), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        addNoteBtn = TextView(context).apply {
            text = "+ Note"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = dp(34f)
            setPadding(dp(11f), dp(5f), dp(11f), dp(5f))
            tag = "panel_add_note_btn"
            setOnClickListener { listener?.onAddNewNote() }
        }

        manageBtn = TextView(context).apply {
            text = "Manage"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = dp(34f)
            setPadding(dp(11f), dp(5f), dp(11f), dp(5f))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(6f) }
            tag = "panel_manage_btn"
            setOnClickListener {
                manageMode = !manageMode
                render()
            }
        }

        headerRow.addView(backBtn)
        headerRow.addView(titleView)
        headerRow.addView(addNoteBtn)
        headerRow.addView(manageBtn)

        dividerView = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(1f).coerceAtLeast(1))
        }

        listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8f), dp(6f), dp(8f), dp(10f))
        }

        scrollView = ScrollView(context).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = true
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            addView(listContainer)
        }

        rootCol.addView(headerRow)
        rootCol.addView(dividerView)
        rootCol.addView(scrollView)
        addView(rootCol)

        applyThemeColors()
    }

    fun reloadTheme() {
        theme = ThemeStore.resolve(context)
        applyThemeColors()
        render()
    }

    fun setData(pinned: List<String>, recent: List<String>) {
        pinnedItems = pinned
        recentItems = recent
        TikTokDownloadCoordinator.prefetchTitlesFor(context, pinned + recent)
        tiktokStates = TikTokDownloadCoordinator.states.value
        render()
    }

    fun setTikTokStates(states: Map<String, TikTokDownloadCoordinator.EntryState>) {
        val visibleKeys = (pinnedItems + recentItems)
            .mapNotNull { TikTokLinkDetector.extractUrl(it)?.let(TikTokLinkDetector::normalizeUrl) }
            .toSet()
        if (visibleKeys.isEmpty()) {
            tiktokStates = states
            return
        }
        val oldRelevant = visibleKeys.associateWith { tiktokStates[it] }
        val newRelevant = visibleKeys.associateWith { states[it] }
        tiktokStates = states
        if (oldRelevant != newRelevant) {
            val prevScroll = scrollView.scrollY
            render()
            scrollView.post { scrollView.scrollTo(0, prevScroll) }
        }
    }

    fun setManageMode(enabled: Boolean) {
        if (manageMode != enabled) {
            manageMode = enabled
            render()
        }
    }

    fun isManageMode(): Boolean = manageMode

    private val needsDarkSurface: Boolean
        get() = theme.usesImage || theme.usesLiveVideo || (theme.bgAsset != null && theme.dark)

    private fun panelBgColor(): Int {
        return if (needsDarkSurface) 0xEB15171E.toInt() else theme.bg
    }

    private fun cardBgColor(): Int {
        return if (theme.usesImage || theme.usesLiveVideo) 0xD9242733.toInt() else theme.key
    }

    private fun cardStrokeColor(highlight: Boolean): Int {
        if (highlight) return theme.accent
        return if (theme.border != 0) theme.border else theme.pillStroke
    }

    private fun pillRipple(fill: Int, stroke: Int, cornerDp: Float): RippleDrawable {
        val gd = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(cornerDp)
            setColor(fill)
            setStroke(dp(1f).coerceAtLeast(1), stroke)
        }
        return RippleDrawable(ColorStateList.valueOf(theme.press), gd, null)
    }

    private fun applyThemeColors() {
        setBackgroundColor(panelBgColor())
        backBtn.setTextColor(theme.text)
        backBtn.background = pillRipple(theme.actionBg, cardStrokeColor(false), 10f)

        titleView.setTextColor(theme.text)
        dividerView.setBackgroundColor(withAlpha(theme.shadow, 90))

        addNoteBtn.setTextColor(theme.accent)
        addNoteBtn.background = pillRipple(theme.badgeBg, theme.badgeStroke, 10f)

        updateManageButtonStyle()
    }

    private fun updateManageButtonStyle() {
        val isBn = AppLocale.isBangla(context)
        if (manageMode) {
            manageBtn.text = if (isBn) "শেষ" else "Done"
            manageBtn.setTextColor(theme.onAccent)
            manageBtn.background = pillRipple(theme.accent, theme.accent, 10f)
        } else {
            manageBtn.text = if (isBn) "ম্যানেজ" else "Manage"
            manageBtn.setTextColor(theme.text)
            manageBtn.background = pillRipple(theme.actionBg, cardStrokeColor(false), 10f)
        }
    }

    private fun render() {
        val isBn = AppLocale.isBangla(context)
        titleView.text = if (isBn) "📋 ক্লিপবোর্ড ও নোটস" else "📋 Clipboard & Notes"
        addNoteBtn.text = if (isBn) "+ নোট" else "+ Note"
        updateManageButtonStyle()
        listContainer.removeAllViews()

        if (pinnedItems.isEmpty() && recentItems.isEmpty()) {
            val emptyBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(20f), dp(28f), dp(20f), dp(20f))
                layoutParams = LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT
                )
            }
            emptyBox.addView(TextView(context).apply {
                text = if (isBn) "কোনো Pinned Note বা Clipboard আইটেম নেই" else "No Pinned Notes or Clipboard items yet"
                setTextColor(theme.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            emptyBox.addView(TextView(context).apply {
                text = if (isBn) "যেকোনো লেখা Copy করলে বা '+ নোট' চাপলে এখানে বড় কার্ডে দেখাবে।"
                else "Copy any text or tap '+ Note' to see large cards here."
                setTextColor(theme.hint)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                gravity = Gravity.CENTER
                setPadding(0, dp(6f), 0, dp(14f))
            })
            emptyBox.addView(TextView(context).apply {
                text = if (isBn) "+ নতুন Note লিখুন" else "+ Write a New Note"
                setTextColor(theme.onAccent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
                background = pillRipple(theme.accent, theme.accent, 12f)
                setOnClickListener { listener?.onAddNewNote() }
            })
            listContainer.addView(emptyBox)
            return
        }

        if (pinnedItems.isNotEmpty()) {
            val label = if (isBn) "📌 পিন করা (${pinnedItems.size})" else "📌 Pinned (${pinnedItems.size})"
            listContainer.addView(sectionHeader(label, showClear = false, isBn = isBn))
            addTwoColumnGrid(pinnedItems, isPinned = true)
        }

        if (recentItems.isNotEmpty()) {
            val label = if (isBn) "🕒 সাম্প্রতিক (${recentItems.size})" else "🕒 Recent (${recentItems.size})"
            listContainer.addView(sectionHeader(label, showClear = true, isBn = isBn))
            addTwoColumnGrid(recentItems, isPinned = false)
        }
    }

    private fun sectionHeader(label: String, showClear: Boolean, isBn: Boolean): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4f), dp(6f), dp(4f), dp(6f))
        }
        row.addView(TextView(context).apply {
            text = label
            setTextColor(theme.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (showClear) {
            row.addView(TextView(context).apply {
                text = if (isBn) "সাম্প্রতিক মুছুন" else "Clear Recent"
                setTextColor(theme.accent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
                background = pillRipple(theme.actionBg, cardStrokeColor(false), 8f)
                tag = "panel_clear_recent_btn"
                setOnClickListener { listener?.onClearRecent() }
            })
        }
        return row
    }

    private fun addTwoColumnGrid(items: List<String>, isPinned: Boolean) {
        var i = 0
        while (i < items.size) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8f) }
            }

            val leftCard = buildCard(i, items[i], isPinned)
            leftCard.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                marginEnd = dp(4f)
            }
            row.addView(leftCard)

            if (i + 1 < items.size) {
                val rightCard = buildCard(i + 1, items[i + 1], isPinned)
                rightCard.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    marginStart = dp(4f)
                }
                row.addView(rightCard)
            } else {
                val spacer = View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 1, 1f).apply {
                        marginStart = dp(4f)
                    }
                }
                row.addView(spacer)
            }

            listContainer.addView(row)
            i += 2
        }
    }

    private fun buildCard(index: Int, rawText: String, isPinned: Boolean): View {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11f), dp(10f), dp(11f), dp(9f))
            background = pillRipple(
                fill = cardBgColor(),
                stroke = cardStrokeColor(highlight = manageMode && isPinned),
                cornerDp = min(14f, theme.radiusDp + 4f)
            )
            setOnClickListener {
                if (manageMode) {
                    // Manage মোডে ক্লিক করলে এডিট খুলে বা স্পষ্ট অপশন দেখায়
                    if (isPinned) listener?.onEditPinned(index, rawText)
                    else listener?.onEditRecent(rawText)
                } else {
                    listener?.onPasteItem(rawText)
                }
            }
            setOnLongClickListener {
                manageMode = !manageMode
                render()
                true
            }
        }

        val isBn = AppLocale.isBangla(context)
        val isGlyph = GlyphAlphabet.looksLikeGlyphText(rawText)
        val extractedTikTokUrl = if (!isGlyph) TikTokLinkDetector.extractUrl(rawText) else null
        val isTikTok = extractedTikTokUrl != null
        val tikTokKey = extractedTikTokUrl?.let { TikTokLinkDetector.normalizeUrl(it) }
        val tikTokEntry = tikTokKey?.let { tiktokStates[it] ?: TikTokDownloadCoordinator.entryForText(rawText) }

        if (isPinned || isGlyph || isTikTok) {
            val tagRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, dp(4f))
                layoutParams = LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT
                )
            }
            val kindIconLabel = when (tikTokEntry?.kind ?: extractedTikTokUrl?.let(TikTokLinkDetector::inferKind)) {
                TikTokMediaKind.PHOTO_SLIDESHOW -> if (isBn) "🖼️ ফটো" else "🖼️ Photos"
                else -> "🎬 TikTok"
            }
            val tagView = TextView(context).apply {
                text = when {
                    isPinned && isGlyph -> if (isBn) "📌 🔐 গোপন কোড" else "📌 🔐 Cipher"
                    isPinned && isTikTok -> "📌 $kindIconLabel"
                    isTikTok -> kindIconLabel
                    isPinned -> if (isBn) "📌 পিন করা" else "📌 Pinned"
                    else -> if (isBn) "🔐 গোপন বার্তা" else "🔐 Secret Cipher"
                }
                setTextColor(theme.accent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            tagRow.addView(tagView)
            if (isGlyph) {
                tagRow.addView(miniActionBtn(
                    label = if (isBn) "🔓 ডিকোড" else "🔓 Decode",
                    accent = true,
                    onClick = { listener?.onDecodeCipher(rawText) }
                ).apply {
                    minHeight = dp(26f)
                    setPadding(dp(7f), dp(2f), dp(7f), dp(2f))
                    tag = if (isPinned) "panel_decode_pinned_$index" else "panel_decode_recent_$index"
                    contentDescription = "Decode secret cipher"
                })
            } else if (isTikTok) {
                val status = tikTokEntry?.status ?: TikTokDownloadCoordinator.DownloadStatus.Idle
                val prefixTag = if (isPinned) "pinned" else "recent"
                when (status) {
                    is TikTokDownloadCoordinator.DownloadStatus.Idle -> {
                        tagRow.addView(miniActionBtn(
                            label = if (isBn) "⬇ সেভ" else "⬇ Save",
                            accent = true,
                            onClick = { listener?.onDownloadTikTok(rawText) }
                        ).apply {
                            minHeight = dp(26f)
                            setPadding(dp(7f), dp(2f), dp(7f), dp(2f))
                            tag = "panel_tiktok_dl_${prefixTag}_$index"
                            contentDescription = "Download TikTok media"
                        })
                    }
                    is TikTokDownloadCoordinator.DownloadStatus.Resolving -> {
                        tagRow.addView(miniActionBtn(
                            label = "⏳ 0%",
                            accent = true,
                            onClick = { listener?.onCancelTikTokDownload(tikTokKey!!) }
                        ).apply {
                            minHeight = dp(26f)
                            setPadding(dp(7f), dp(2f), dp(7f), dp(2f))
                            tag = "panel_tiktok_cancel_${prefixTag}_$index"
                            contentDescription = "Cancel TikTok download"
                        })
                    }
                    is TikTokDownloadCoordinator.DownloadStatus.Downloading -> {
                        tagRow.addView(miniActionBtn(
                            label = "${status.percent}% · ✕",
                            accent = true,
                            onClick = { listener?.onCancelTikTokDownload(tikTokKey!!) }
                        ).apply {
                            minHeight = dp(26f)
                            setPadding(dp(7f), dp(2f), dp(7f), dp(2f))
                            tag = "panel_tiktok_cancel_${prefixTag}_$index"
                            contentDescription = "Cancel TikTok download"
                        })
                    }
                    is TikTokDownloadCoordinator.DownloadStatus.Completed -> {
                        tagRow.addView(miniActionBtn(
                            label = if (isBn) "✓ দেখুন" else "✓ View",
                            accent = true,
                            onClick = {
                                listener?.onOpenDownloadedTikTok(status.savedUriString, status.isVideo)
                            }
                        ).apply {
                            minHeight = dp(26f)
                            setPadding(dp(7f), dp(2f), dp(7f), dp(2f))
                            tag = "panel_tiktok_view_${prefixTag}_$index"
                            contentDescription = "View downloaded TikTok media"
                        })
                    }
                    is TikTokDownloadCoordinator.DownloadStatus.Failed -> {
                        tagRow.addView(miniActionBtn(
                            label = if (isBn) "↻ আবার" else "↻ Retry",
                            accent = false,
                            danger = true,
                            onClick = { listener?.onDownloadTikTok(rawText) }
                        ).apply {
                            minHeight = dp(26f)
                            setPadding(dp(7f), dp(2f), dp(7f), dp(2f))
                            tag = "panel_tiktok_retry_${prefixTag}_$index"
                            contentDescription = "Retry TikTok download"
                        })
                    }
                }
            }
            card.addView(tagRow)
        }

        if (isTikTok) {
            val shortTitle = tikTokEntry?.shortTitle
                ?: TikTokLinkDetector.extractFallbackTitle(extractedTikTokUrl)
            val titleView = TextView(context).apply {
                text = shortTitle
                setTextColor(theme.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                tag = if (isPinned) "panel_tiktok_title_pinned_$index" else "panel_tiktok_title_recent_$index"
                layoutParams = LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT
                )
            }
            card.addView(titleView)

            val subLabel = when (val st = tikTokEntry?.status) {
                is TikTokDownloadCoordinator.DownloadStatus.Resolving ->
                    if (isBn) "লিঙ্ক যাচাই হচ্ছে…" else "Resolving HD link…"
                is TikTokDownloadCoordinator.DownloadStatus.Downloading -> {
                    val photoNote = if (st.isPhoto && st.totalItems > 1) {
                        " · ${st.currentItem}/${st.totalItems}"
                    } else ""
                    if (isBn) "ডাউনলোড ${st.percent}%$photoNote" else "Downloading ${st.percent}%$photoNote"
                }
                is TikTokDownloadCoordinator.DownloadStatus.Completed ->
                    if (isBn) "গ্যালারিতে সেভ হয়েছে ✓" else "Saved to Gallery ✓"
                is TikTokDownloadCoordinator.DownloadStatus.Failed ->
                    if (isBn) "ব্যর্থ · আবার চেষ্টা করুন" else "Failed · ${st.reason}"
                else -> extractedTikTokUrl
            }
            val urlSubView = TextView(context).apply {
                text = subLabel
                setTextColor(theme.hint)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(2f), 0, 0)
                layoutParams = LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT
                )
            }
            card.addView(urlSubView)

            val activePct = when (val st = tikTokEntry?.status) {
                is TikTokDownloadCoordinator.DownloadStatus.Resolving -> 5
                is TikTokDownloadCoordinator.DownloadStatus.Downloading -> st.percent.coerceIn(0, 100)
                else -> -1
            }
            if (activePct >= 0) {
                val track = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    weightSum = 100f
                    tag = if (isPinned) "panel_tiktok_progress_pinned_$index" else "panel_tiktok_progress_recent_$index"
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dpF(3f)
                        setColor(withAlpha(theme.shadow, 55))
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        dp(4f).coerceAtLeast(3)
                    ).apply { topMargin = dp(6f) }
                }
                val filledWeight = activePct.toFloat().coerceAtLeast(2f)
                val emptyWeight = (100f - filledWeight).coerceAtLeast(0f)
                track.addView(View(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dpF(3f)
                        setColor(theme.accent)
                    }
                    layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, filledWeight)
                })
                if (emptyWeight > 0f) {
                    track.addView(View(context).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, emptyWeight)
                    })
                }
                card.addView(track)
            }
        } else {
            val body = TextView(context).apply {
                text = rawText
                setTextColor(theme.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                maxLines = 4
                ellipsize = TextUtils.TruncateAt.END
                setLineSpacing(dpF(2f), 1.0f)
                layoutParams = LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT
                )
            }
            card.addView(body)
        }

        if (manageMode) {
            val actions = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8f), 0, 0)
            }

            actions.addView(miniActionBtn(
                label = if (isPinned) (if (isBn) "আনপিন" else "Unpin") else (if (isBn) "পিন" else "Pin"),
                accent = !isPinned,
                onClick = {
                    if (isPinned) listener?.onUnpinNote(index, rawText)
                    else listener?.onPinRecent(rawText)
                }
            ).apply {
                tag = if (isPinned) "panel_unpin_$index" else "panel_pin_$index"
            })
            actions.addView(miniActionBtn(
                label = if (isBn) "এডিট" else "Edit",
                accent = false,
                onClick = {
                    if (isPinned) listener?.onEditPinned(index, rawText)
                    else listener?.onEditRecent(rawText)
                }
            ).apply {
                tag = if (isPinned) "panel_edit_pinned_$index" else "panel_edit_recent_$index"
                (layoutParams as LinearLayout.LayoutParams).marginStart = dp(4f)
            })
            actions.addView(miniActionBtn(
                label = "✕",
                accent = false,
                danger = true,
                onClick = {
                    if (isPinned) listener?.onRemovePinned(index, rawText)
                    else listener?.onRemoveRecent(rawText)
                }
            ).apply {
                tag = if (isPinned) "panel_remove_pinned_$index" else "panel_remove_recent_$index"
                (layoutParams as LinearLayout.LayoutParams).marginStart = dp(4f)
            })

            card.addView(actions)
        }

        return card
    }

    private fun miniActionBtn(
        label: String,
        accent: Boolean,
        danger: Boolean = false,
        onClick: () -> Unit
    ): TextView {
        val bg = when {
            accent -> theme.badgeBg
            danger -> 0x33EF4444
            else -> theme.actionBg
        }
        val stroke = when {
            accent -> theme.badgeStroke
            danger -> 0x99EF4444.toInt()
            else -> cardStrokeColor(false)
        }
        val fg = when {
            accent -> theme.badgeText
            danger -> 0xFFEF4444.toInt()
            else -> theme.text
        }
        return TextView(context).apply {
            text = label
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = dp(30f)
            setPadding(dp(7f), dp(4f), dp(7f), dp(4f))
            background = pillRipple(bg, stroke, 8f)
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { onClick() }
        }
    }
}
