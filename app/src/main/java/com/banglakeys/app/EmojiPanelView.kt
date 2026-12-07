package com.banglakeys.app

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.banglakeys.app.robot.EmoForm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.min

/**
 * Theme-synced, fixed-height Emoji & Emo Stickers panel:
 *  - Top bar: ABC (back) | Scrollable Emoji Categories or Sticker Packs | Hold-to-repeat ⌫ Backspace
 *  - Header bar: Active category/pack title + compact hint + segmented [😀 Emoji | 🤖 Stickers] switch
 *  - Responsive scrollable Emoji grid OR die-cut EMO Sticker grid synced to the active EMO robot
 *  - Always-populated Recent tabs (Emoji & Stickers) reordering continuously by MRU usage
 *  - Long-press skin-tone popup on People emojis; long-press Share/Caption card on Emo Stickers
 */
class EmojiPanelView(
    context: Context,
    val repo: EmojiRepository = EmojiRepository(context),
    val stickerRepo: EmoStickerRepository = EmoStickerRepository(context),
) : FrameLayout(context) {

    enum class PanelTab {
        EMOJI,
        STICKERS,
    }

    interface Listener {
        fun onBackToKeyboard()
        fun onEmojiSelected(emoji: String)
        fun onBackspace()
        fun onStickerSelected(sticker: EmoStickerSpec, activeForm: EmoForm) {}
        fun onShareSticker(sticker: EmoStickerSpec, activeForm: EmoForm) {}
    }

    var listener: Listener? = null

    private val d = resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * d).toInt()
    private fun dpF(v: Float): Float = v * d

    private var theme: KeyboardTheme = ThemeStore.resolve(context)
    private var activeEmoForm: EmoForm = ThemeStore.resolveActiveEmoForm(context)
    private var activeTab: PanelTab = PanelTab.EMOJI
    private var activeCategory: EmojiCategory =
        if (repo.hasRecents()) EmojiCategory.RECENT else EmojiCategory.SMILEYS
    private var activeStickerPack: EmoStickerPack =
        if (stickerRepo.hasRecents()) EmoStickerPack.RECENT else EmoStickerPack.MY_EMO

    private var colCount = computeCols(resources.displayMetrics.widthPixels)
    private var stickerColCount = computeStickerCols(resources.displayMetrics.widthPixels)
    private var pendingRebuildOnLayout = false

    private fun computeCols(panelWidthPx: Int): Int {
        val effectiveW = if (panelWidthPx > 0) panelWidthPx else resources.displayMetrics.widthPixels
        return ((effectiveW - dp(12f)) / dp(46f)).coerceIn(7, 12)
    }

    private fun computeStickerCols(panelWidthPx: Int): Int {
        val effectiveW = if (panelWidthPx > 0) panelWidthPx else resources.displayMetrics.widthPixels
        return ((effectiveW - dp(16f)) / dp(92f)).coerceIn(3, 6)
    }

    private val rootCol: LinearLayout
    private val headerRow: LinearLayout
    private val categoryTitleView: TextView
    private val hintOrClearBtn: TextView
    private val modeSwitchBox: LinearLayout
    private val modeEmojiBtn: TextView
    private val modeStickersBtn: TextView
    private val topDivider: View
    private val scrollView: ScrollView
    private val gridContainer: LinearLayout
    private val bottomDivider: View
    private val bottomBar: LinearLayout
    private val backBtn: TextView
    private val tabScroll: HorizontalScrollView
    private val tabRow: LinearLayout
    private val backspaceBtn: TextView

    private val toneScrim: FrameLayout
    private val toneCard: LinearLayout
    private val emojiTabButtons = LinkedHashMap<EmojiCategory, TextView>()
    private val stickerTabButtons = LinkedHashMap<EmoStickerPack, TextView>()

    private val handler = Handler(Looper.getMainLooper())
    private var panelJob: Job? = null
    private var repeatActive = false
    private val repeatRunnable = object : Runnable {
        override fun run() {
            if (!repeatActive) return
            listener?.onBackspace()
            handler.postDelayed(this, 55L)
        }
    }

    private fun triggerWebStickerSync(force: Boolean) {
        panelJob?.cancel()
        val job = SupervisorJob()
        panelJob = job
        CoroutineScope(Dispatchers.Main.immediate + job).launch {
            val res = WebStickerRepository.syncIfDue(context, force = force)
            if (isAttachedToWindow && activeTab == PanelTab.STICKERS &&
                (activeStickerPack == EmoStickerPack.WEB_STICKERS || res.stickers.isNotEmpty())
            ) {
                stickerRepo.reload()
                renderAll()
            }
        }
    }

    init {
        rootCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }

        headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10f), dp(3f), dp(8f), dp(3f))
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(36f))
        }

        categoryTitleView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        hintOrClearBtn = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = dp(24f)
            setPadding(dp(6f), dp(1f), dp(6f), dp(1f))
            tag = "emoji_clear_recent_btn"
        }

        modeEmojiBtn = TextView(context).apply {
            text = "😀 Emoji"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            minHeight = dp(26f)
            setPadding(dp(8f), dp(2f), dp(8f), dp(2f))
            tag = "emoji_mode_emoji_btn"
            setOnClickListener { switchPanelTab(PanelTab.EMOJI) }
        }

        modeStickersBtn = TextView(context).apply {
            text = "🤖 Stickers"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            minHeight = dp(26f)
            setPadding(dp(8f), dp(2f), dp(8f), dp(2f))
            tag = "emoji_mode_stickers_btn"
            setOnClickListener { switchPanelTab(PanelTab.STICKERS) }
        }

        modeSwitchBox = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2f), dp(2f), dp(2f), dp(2f))
            tag = "emoji_sticker_mode_switch"
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                dp(30f),
            ).apply { marginStart = dp(6f) }
            addView(modeEmojiBtn)
            addView(modeStickersBtn)
        }

        headerRow.addView(categoryTitleView)
        headerRow.addView(hintOrClearBtn)
        headerRow.addView(modeSwitchBox)

        topDivider = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(1f).coerceAtLeast(1))
        }

        gridContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6f), dp(4f), dp(6f), dp(12f))
        }

        scrollView = ScrollView(context).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = true
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            addView(gridContainer)
        }

        bottomDivider = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(1f).coerceAtLeast(1))
        }

        bottomBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            tag = "emoji_top_bar"
            setPadding(dp(6f), dp(4f), dp(6f), dp(4f))
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(48f))
        }

        backBtn = TextView(context).apply {
            text = "ABC"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minWidth = dp(48f)
            minHeight = dp(40f)
            setPadding(dp(8f), 0, dp(8f), 0)
            contentDescription = "Back to keyboard"
            tag = "emoji_back_btn"
            setOnClickListener {
                dismissTonePopup()
                listener?.onBackToKeyboard()
            }
        }

        tabRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        for (cat in EmojiCategory.values()) {
            val tabBtn = TextView(context).apply {
                text = cat.icon
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                gravity = Gravity.CENTER
                minWidth = dp(38f)
                minHeight = dp(38f)
                setPadding(dp(6f), dp(2f), dp(6f), dp(2f))
                contentDescription = cat.title(AppLocale.isBangla(context))
                tag = "emoji_tab_${cat.id}"
                layoutParams = LinearLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT,
                    dp(38f)
                ).apply {
                    marginStart = dp(2f)
                    marginEnd = dp(2f)
                }
                setOnClickListener { selectCategory(cat) }
            }
            emojiTabButtons[cat] = tabBtn
            tabRow.addView(tabBtn)
        }

        for (pack in EmoStickerPack.values()) {
            val packBtn = TextView(context).apply {
                text = pack.icon
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                gravity = Gravity.CENTER
                minWidth = dp(42f)
                minHeight = dp(38f)
                setPadding(dp(8f), dp(2f), dp(8f), dp(2f))
                contentDescription = pack.title(AppLocale.isBangla(context))
                tag = "sticker_tab_${pack.id}"
                visibility = View.GONE
                layoutParams = LinearLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT,
                    dp(38f)
                ).apply {
                    marginStart = dp(2f)
                    marginEnd = dp(2f)
                }
                setOnClickListener { selectStickerPack(pack) }
            }
            stickerTabButtons[pack] = packBtn
            tabRow.addView(packBtn)
        }

        tabScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(4f)
                marginEnd = dp(4f)
            }
            addView(tabRow)
        }

        backspaceBtn = TextView(context).apply {
            text = "⌫"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minWidth = dp(48f)
            minHeight = dp(40f)
            setPadding(dp(8f), 0, dp(8f), 0)
            contentDescription = "Backspace"
            tag = "emoji_backspace_btn"
            setOnClickListener { listener?.onBackspace() }
            setOnLongClickListener {
                repeatActive = true
                listener?.onBackspace()
                handler.removeCallbacks(repeatRunnable)
                handler.postDelayed(repeatRunnable, 60L)
                true
            }
            setOnTouchListener { _, ev ->
                if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                    if (repeatActive) {
                        stopBackspaceRepeat()
                        true
                    } else {
                        false
                    }
                } else {
                    false
                }
            }
        }

        bottomBar.addView(backBtn)
        bottomBar.addView(tabScroll)
        bottomBar.addView(backspaceBtn)

        rootCol.addView(bottomBar)
        rootCol.addView(bottomDivider)
        rootCol.addView(headerRow)
        rootCol.addView(topDivider)
        rootCol.addView(scrollView)
        addView(rootCol)

        toneCard = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(10f), dp(8f), dp(10f), dp(8f))
            elevation = dpF(8f)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER
            }
            isClickable = true
        }

        toneScrim = FrameLayout(context).apply {
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            tag = "emoji_tone_overlay"
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            setOnClickListener { dismissTonePopup() }
            addView(toneCard)
        }
        addView(toneScrim)

        applyThemeColors()
        renderAll()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0) {
            val newCols = computeCols(w)
            val newStickerCols = computeStickerCols(w)
            if (newCols != colCount || newStickerCols != stickerColCount || gridContainer.childCount == 0) {
                colCount = newCols
                stickerColCount = newStickerCols
                if (!pendingRebuildOnLayout) {
                    pendingRebuildOnLayout = true
                    post {
                        pendingRebuildOnLayout = false
                        renderGrid()
                    }
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        stopBackspaceRepeat()
        panelJob?.cancel()
        panelJob = null
        super.onDetachedFromWindow()
    }

    private fun stopBackspaceRepeat() {
        repeatActive = false
        handler.removeCallbacks(repeatRunnable)
    }

    fun reloadTheme() {
        theme = ThemeStore.resolve(context)
        activeEmoForm = ThemeStore.resolveActiveEmoForm(context)
        applyThemeColors()
        renderAll()
    }

    fun openPanel(preferredCategory: EmojiCategory? = null, preferredTab: PanelTab = PanelTab.EMOJI) {
        repo.reload()
        stickerRepo.reload()
        activeEmoForm = ThemeStore.resolveActiveEmoForm(context)
        dismissTonePopup()
        val w = if (width > 0) width else resources.displayMetrics.widthPixels
        colCount = computeCols(w)
        stickerColCount = computeStickerCols(w)
        activeTab = preferredTab
        activeCategory = preferredCategory
            ?: if (repo.hasRecents()) EmojiCategory.RECENT else EmojiCategory.SMILEYS
        if (preferredTab == PanelTab.STICKERS && stickerRepo.hasRecents()) {
            activeStickerPack = EmoStickerPack.RECENT
        }
        renderAll()
        scrollView.scrollTo(0, 0)
        scrollView.post {
            scrollView.scrollTo(0, 0)
            gridContainer.requestLayout()
            scrollView.requestLayout()
            val selectedTabView = if (activeTab == PanelTab.STICKERS) {
                stickerTabButtons[activeStickerPack]
            } else {
                emojiTabButtons[activeCategory]
            }
            selectedTabView?.let { btn ->
                val targetX = (btn.left - (tabScroll.width - btn.width) / 2).coerceAtLeast(0)
                tabScroll.scrollTo(targetX, 0)
            }
        }
    }

    fun currentPanelTab(): PanelTab = activeTab

    fun currentCategory(): EmojiCategory = activeCategory

    fun currentStickerPack(): EmoStickerPack = activeStickerPack

    fun switchPanelTab(tab: PanelTab) {
        dismissTonePopup()
        if (activeTab == tab) return
        activeTab = tab
        if (tab == PanelTab.STICKERS) {
            stickerRepo.reload()
            activeEmoForm = ThemeStore.resolveActiveEmoForm(context)
            triggerWebStickerSync(force = false)
        } else {
            repo.reload()
        }
        scrollView.scrollTo(0, 0)
        renderAll()
        tabScroll.post {
            val btn = if (tab == PanelTab.STICKERS) stickerTabButtons[activeStickerPack] else emojiTabButtons[activeCategory]
            if (btn != null) {
                val targetX = (btn.left - (tabScroll.width - btn.width) / 2).coerceAtLeast(0)
                tabScroll.scrollTo(targetX, 0)
            } else {
                tabScroll.scrollTo(0, 0)
            }
        }
    }

    fun selectCategory(category: EmojiCategory) {
        dismissTonePopup()
        activeTab = PanelTab.EMOJI
        if (category == EmojiCategory.RECENT) {
            repo.reload()
        }
        if (activeCategory != category) {
            activeCategory = category
            scrollView.scrollTo(0, 0)
        }
        renderAll()
        emojiTabButtons[category]?.let { btn ->
            tabScroll.post {
                val targetX = (btn.left - (tabScroll.width - btn.width) / 2).coerceAtLeast(0)
                tabScroll.smoothScrollTo(targetX, 0)
            }
        }
    }

    fun selectStickerPack(pack: EmoStickerPack) {
        dismissTonePopup()
        activeTab = PanelTab.STICKERS
        activeEmoForm = ThemeStore.resolveActiveEmoForm(context)
        if (pack == EmoStickerPack.RECENT) {
            stickerRepo.reload()
        } else if (pack == EmoStickerPack.WEB_STICKERS) {
            triggerWebStickerSync(force = WebStickerRepository.currentStickers(context).isEmpty())
        }
        if (activeStickerPack != pack) {
            activeStickerPack = pack
            scrollView.scrollTo(0, 0)
        }
        renderAll()
        stickerTabButtons[pack]?.let { btn ->
            tabScroll.post {
                val targetX = (btn.left - (tabScroll.width - btn.width) / 2).coerceAtLeast(0)
                tabScroll.smoothScrollTo(targetX, 0)
            }
        }
    }

    fun dismissTonePopup() {
        if (toneScrim.visibility != View.GONE) {
            toneScrim.visibility = View.GONE
            toneCard.removeAllViews()
        }
    }

    fun isTonePopupVisible(): Boolean = toneScrim.visibility == View.VISIBLE

    private val needsDarkSurface: Boolean
        get() = theme.usesImage || theme.usesLiveVideo || (theme.bgAsset != null && theme.dark)

    private fun panelBgColor(): Int =
        if (needsDarkSurface) 0xEB15171E.toInt() else theme.bg

    private fun cellFillColor(): Int = 0x00000000

    private fun stickerCardFillColor(): Int =
        if (needsDarkSurface) 0x33FFFFFF else mixColor(theme.bg, theme.fn, 0.55f)

    private fun cardSurfaceColor(): Int =
        if (needsDarkSurface) 0xF0242733.toInt() else theme.popup

    private fun strokeColor(): Int =
        if (theme.border != 0) theme.border else theme.pillStroke

    private fun pillRipple(fill: Int, stroke: Int, cornerDp: Float, strokeDp: Float = 1f): RippleDrawable {
        val gd = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(cornerDp)
            setColor(fill)
            if (stroke != 0) {
                setStroke(dp(strokeDp).coerceAtLeast(1), stroke)
            }
        }
        return RippleDrawable(ColorStateList.valueOf(theme.press), gd, null)
    }

    private fun applyThemeColors() {
        setBackgroundColor(panelBgColor())
        bottomBar.setBackgroundColor(if (needsDarkSurface) 0xD9101218.toInt() else mixColor(theme.bg, theme.fn, 0.45f))
        categoryTitleView.setTextColor(theme.text)
        topDivider.setBackgroundColor(withAlpha(theme.shadow, 85))
        bottomDivider.setBackgroundColor(withAlpha(theme.shadow, 100))

        backBtn.setTextColor(theme.text)
        backBtn.background = pillRipple(theme.actionBg, strokeColor(), 10f)

        backspaceBtn.setTextColor(theme.text)
        backspaceBtn.background = pillRipple(theme.actionBg, strokeColor(), 10f)

        modeSwitchBox.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(15f)
            setColor(if (needsDarkSurface) 0x26FFFFFF else mixColor(theme.bg, theme.fn, 0.65f))
            setStroke(dp(1f).coerceAtLeast(1), withAlpha(strokeColor(), 160))
        }

        toneScrim.setBackgroundColor(0x66000000)
        toneCard.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(min(16f, theme.radiusDp + 6f))
            setColor(cardSurfaceColor())
            setStroke(dp(1.5f).coerceAtLeast(1), theme.accent)
        }
    }

    private fun renderAll() {
        renderHeader()
        renderTabs()
        renderGrid()
    }

    private fun renderHeader() {
        val isBn = AppLocale.isBangla(context)
        modeEmojiBtn.text = if (isBn) "😀 ইমোজি" else "😀 Emoji"
        modeStickersBtn.text = if (isBn) "🤖 স্টিকার" else "🤖 Stickers"

        val emojiSelected = activeTab == PanelTab.EMOJI
        modeEmojiBtn.background = if (emojiSelected) {
            pillRipple(theme.accent, 0, 13f)
        } else {
            pillRipple(0x00000000, 0, 13f)
        }
        modeEmojiBtn.setTextColor(if (emojiSelected) theme.onAccent else theme.hint)

        val stickersSelected = activeTab == PanelTab.STICKERS
        modeStickersBtn.background = if (stickersSelected) {
            pillRipple(theme.accent, 0, 13f)
        } else {
            pillRipple(0x00000000, 0, 13f)
        }
        modeStickersBtn.setTextColor(if (stickersSelected) theme.onAccent else theme.hint)

        if (activeTab == PanelTab.STICKERS) {
            categoryTitleView.text = activeStickerPack.title(isBn)
            stickerTabButtons.forEach { (pack, btn) ->
                btn.contentDescription = pack.title(isBn)
            }
            if (activeStickerPack == EmoStickerPack.WEB_STICKERS) {
                val syncing = WebStickerRepository.isSyncing.value
                hintOrClearBtn.visibility = View.VISIBLE
                hintOrClearBtn.text = when {
                    syncing -> if (isBn) "সিঙ্ক হচ্ছে..." else "Syncing..."
                    else -> if (isBn) "↻ রিফ্রেশ" else "↻ Sync"
                }
                hintOrClearBtn.setTextColor(theme.accent)
                hintOrClearBtn.background = pillRipple(theme.badgeBg, withAlpha(theme.accent, 140), 9f)
                hintOrClearBtn.isClickable = true
                hintOrClearBtn.setOnClickListener { triggerWebStickerSync(force = true) }
            } else {
                hintOrClearBtn.visibility = View.GONE
                hintOrClearBtn.setOnClickListener(null)
            }
        } else {
            categoryTitleView.text = activeCategory.title(isBn)
            emojiTabButtons.forEach { (cat, btn) ->
                btn.contentDescription = cat.title(isBn)
            }
            if (activeCategory == EmojiCategory.PEOPLE) {
                hintOrClearBtn.visibility = View.VISIBLE
                hintOrClearBtn.text = if (isBn) "রঙ: চেপে ধরুন" else "Hold: tone"
                hintOrClearBtn.setTextColor(theme.hint)
                hintOrClearBtn.background = null
                hintOrClearBtn.setOnClickListener(null)
                hintOrClearBtn.isClickable = false
            } else {
                hintOrClearBtn.visibility = View.GONE
                hintOrClearBtn.setOnClickListener(null)
            }
        }
    }

    private fun renderTabs() {
        val isStickers = activeTab == PanelTab.STICKERS
        for ((cat, btn) in emojiTabButtons) {
            btn.visibility = if (isStickers) View.GONE else View.VISIBLE
            if (!isStickers) {
                val selected = cat == activeCategory
                btn.background = if (selected) {
                    pillRipple(theme.badgeBg, theme.accent, 10f, 1.4f)
                } else {
                    pillRipple(0x00000000, 0, 10f)
                }
                btn.alpha = if (selected) 1f else 0.72f
            }
        }
        for ((pack, btn) in stickerTabButtons) {
            btn.visibility = if (isStickers) View.VISIBLE else View.GONE
            if (isStickers) {
                val selected = pack == activeStickerPack
                btn.background = if (selected) {
                    pillRipple(theme.badgeBg, theme.accent, 10f, 1.4f)
                } else {
                    pillRipple(0x00000000, 0, 10f)
                }
                btn.alpha = if (selected) 1f else 0.72f
            }
        }
    }

    private fun renderGrid() {
        if (activeTab == PanelTab.STICKERS) {
            renderStickerGrid()
        } else {
            renderEmojiGrid()
        }
    }

    private fun renderEmojiGrid() {
        gridContainer.removeAllViews()
        val items = repo.emojisFor(activeCategory)

        if (items.isEmpty()) {
            val isBn = AppLocale.isBangla(context)
            val emptyBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(20f), dp(26f), dp(20f), dp(20f))
                layoutParams = LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT
                )
            }
            emptyBox.addView(TextView(context).apply {
                text = if (isBn) "🕒 এখনো কোনো Recent Emoji নেই" else "🕒 No Recent Emojis Yet"
                setTextColor(theme.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            emptyBox.addView(TextView(context).apply {
                text = if (isBn) "যেকোনো ক্যাটাগরি থেকে ইমোজি ব্যবহার করলে এখানে সেভ হয়ে থাকবে।"
                else "Emojis you use from any category will appear here."
                setTextColor(theme.hint)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                gravity = Gravity.CENTER
                setPadding(0, dp(6f), 0, dp(14f))
            })
            emptyBox.addView(TextView(context).apply {
                text = if (isBn) "😀 Smileys দেখুন" else "😀 Browse Smileys"
                setTextColor(theme.onAccent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(16f), dp(9f), dp(16f), dp(9f))
                background = pillRipple(theme.accent, theme.accent, 12f)
                tag = "emoji_browse_smileys_btn"
                setOnClickListener { selectCategory(EmojiCategory.SMILEYS) }
            })
            gridContainer.addView(emptyBox)
            return
        }

        val cols = colCount.coerceAtLeast(7)
        val cellBgTemplate = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(10f)
            setColor(cellFillColor())
        }
        val pressColorList = ColorStateList.valueOf(theme.press)
        var i = 0
        while (i < items.size) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(2f) }
            }
            for (c in 0 until cols) {
                val idx = i + c
                if (idx < items.size) {
                    val emoji = items[idx]
                    val hasTones = repo.supportsSkinTone(emoji)
                    val bgCopy = cellBgTemplate.constantState?.newDrawable()?.mutate() ?: cellBgTemplate
                    val cell = EmojiCellView(context, hasTones, theme.hint).apply {
                        text = emoji
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
                        setTextColor(theme.text)
                        gravity = Gravity.CENTER
                        minHeight = dp(42f)
                        contentDescription = emoji
                        tag = "emoji_cell_${activeCategory.id}_$idx"
                        background = RippleDrawable(pressColorList, bgCopy, null)
                        layoutParams = LinearLayout.LayoutParams(0, dp(42f), 1f)
                        setOnClickListener {
                            repo.recordRecent(emoji)
                            listener?.onEmojiSelected(emoji)
                        }
                        if (hasTones) {
                            setOnLongClickListener {
                                showTonePopup(emoji)
                                true
                            }
                        }
                    }
                    row.addView(cell)
                } else {
                    row.addView(View(context).apply {
                        layoutParams = LinearLayout.LayoutParams(0, dp(42f), 1f)
                    })
                }
            }
            gridContainer.addView(row)
            i += cols
        }
        gridContainer.requestLayout()
        scrollView.requestLayout()
    }

    private fun renderStickerGrid() {
        gridContainer.removeAllViews()
        val items = stickerRepo.stickersFor(activeStickerPack)
        if (items.isEmpty() && activeStickerPack == EmoStickerPack.WEB_STICKERS) {
            val isBn = AppLocale.isBangla(context)
            val syncing = WebStickerRepository.isSyncing.value
            val err = WebStickerRepository.lastError.value
            val emptyBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(20f), dp(22f), dp(20f), dp(18f))
                layoutParams = LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT,
                )
            }
            emptyBox.addView(TextView(context).apply {
                text = if (isBn) "🌐 ওয়েব স্টিকার (naxxivo.online)" else "🌐 Web Stickers (naxxivo.online)"
                setTextColor(theme.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            emptyBox.addView(TextView(context).apply {
                text = when {
                    syncing -> if (isBn) "নতুন স্টিকার ডাউনলোড হচ্ছে..." else "Syncing stickers from naxxivo.online..."
                    !err.isNullOrBlank() -> if (isBn) {
                        "লোড করা যায়নি ($err)। ইন্টারনেট দেখে আবার সিঙ্ক করুন।"
                    } else {
                        "Could not load stickers ($err). Check connection and retry."
                    }
                    else -> if (isBn) {
                        "naxxivo.online থেকে অনলাইন স্টিকার সিঙ্ক করতে নিচের বাটনে ট্যাপ করুন।"
                    } else {
                        "Tap below to load live stickers from naxxivo.online/stickers.json."
                    }
                }
                setTextColor(theme.hint)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                gravity = Gravity.CENTER
                setPadding(0, dp(6f), 0, dp(12f))
            })
            emptyBox.addView(TextView(context).apply {
                text = when {
                    syncing -> if (isBn) "⏳ সিঙ্ক চলছে..." else "⏳ Syncing..."
                    !err.isNullOrBlank() -> if (isBn) "↻ আবার চেষ্টা করুন" else "↻ Retry Sync"
                    else -> if (isBn) "↻ স্টিকার সিঙ্ক করুন" else "↻ Sync Web Stickers"
                }
                setTextColor(theme.onAccent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(16f), dp(9f), dp(16f), dp(9f))
                background = pillRipple(theme.accent, theme.accent, 12f)
                tag = "sticker_web_sync_btn"
                setOnClickListener { triggerWebStickerSync(force = true) }
            })
            gridContainer.addView(emptyBox)
            return
        }

        val cols = stickerColCount.coerceAtLeast(3)
        val currentForm = activeEmoForm
        val immediateCount = cols * 2

        val cardBgTemplate = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(14f)
            setColor(stickerCardFillColor())
            setStroke(dp(1f).coerceAtLeast(1), withAlpha(strokeColor(), 95))
        }
        val pressColorList = ColorStateList.valueOf(theme.press)

        var i = 0
        while (i < items.size) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6f) }
            }
            for (c in 0 until cols) {
                val idx = i + c
                if (idx < items.size) {
                    val spec = items[idx]
                    val resolvedForm = spec.resolveForm(currentForm)
                    val renderKey = EmoStickerRenderer.cacheKey(spec, resolvedForm, 168)
                    val bgCopy = cardBgTemplate.constantState?.newDrawable()?.mutate() ?: cardBgTemplate

                    val tile = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setPadding(dp(4f), dp(4f), dp(4f), dp(4f))
                        isClickable = true
                        isFocusable = true
                        contentDescription = "${spec.captionText} ${spec.titleBn}"
                        tag = "sticker_cell_${activeStickerPack.id}_$idx"
                        background = RippleDrawable(pressColorList, bgCopy, null)
                        layoutParams = LinearLayout.LayoutParams(0, dp(88f), 1f).apply {
                            marginStart = dp(3f)
                            marginEnd = dp(3f)
                        }
                    }

                    val artView = ImageView(context).apply {
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        contentDescription = null
                        tag = renderKey
                        layoutParams = LinearLayout.LayoutParams(
                            LayoutParams.MATCH_PARENT,
                            LayoutParams.MATCH_PARENT,
                        )
                    }

                    val cached = EmoStickerRenderer.cachedThumbnail(spec, currentForm, 168)
                    if (cached != null) {
                        artView.setImageBitmap(cached)
                    } else if (spec.isRemoteWebSticker) {
                        // Show crisp instant EMO badge immediately while background executor downloads Web Sticker art
                        artView.setImageBitmap(EmoStickerRenderer.getOrRenderThumbnail(spec, currentForm, 168, context = null))
                        EmoStickerRenderer.loadThumbnailAsync(spec, currentForm, 168, context) { bmp ->
                            if (artView.tag == renderKey) {
                                artView.setImageBitmap(bmp)
                            }
                        }
                    } else if (idx < immediateCount) {
                        artView.setImageBitmap(EmoStickerRenderer.getOrRenderThumbnail(spec, currentForm, 168, context))
                    } else {
                        EmoStickerRenderer.loadThumbnailAsync(spec, currentForm, 168, context) { bmp ->
                            if (artView.tag == renderKey) {
                                artView.setImageBitmap(bmp)
                            }
                        }
                    }

                    tile.addView(artView)
                    tile.setOnClickListener {
                        stickerRepo.recordRecent(spec.id)
                        listener?.onStickerSelected(spec, currentForm)
                    }
                    tile.setOnLongClickListener {
                        showStickerActionPopup(spec, currentForm)
                        true
                    }
                    row.addView(tile)
                } else {
                    row.addView(View(context).apply {
                        layoutParams = LinearLayout.LayoutParams(0, dp(88f), 1f).apply {
                            marginStart = dp(3f)
                            marginEnd = dp(3f)
                        }
                    })
                }
            }
            gridContainer.addView(row)
            i += cols
        }
        gridContainer.requestLayout()
        scrollView.requestLayout()
    }

    private fun showTonePopup(emoji: String) {
        val variants = repo.skinToneVariants(emoji)
        if (variants.isEmpty()) return
        toneCard.orientation = LinearLayout.HORIZONTAL
        toneCard.removeAllViews()

        val current = repo.preferredEmoji(emoji)
        for ((idx, variant) in variants.withIndex()) {
            val isCurrent = variant == current
            val btn = TextView(context).apply {
                text = variant
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                setTextColor(theme.text)
                gravity = Gravity.CENTER
                minWidth = dp(44f)
                minHeight = dp(44f)
                contentDescription = variant
                tag = "emoji_tone_$idx"
                background = if (isCurrent) {
                    pillRipple(theme.badgeBg, theme.accent, 10f, 1.4f)
                } else {
                    pillRipple(0x00000000, 0, 10f)
                }
                layoutParams = LinearLayout.LayoutParams(
                    dp(44f),
                    dp(44f)
                ).apply {
                    marginStart = dp(2f)
                    marginEnd = dp(2f)
                }
                setOnClickListener {
                    repo.setPreferredSkinTone(emoji, variant)
                    repo.recordRecent(variant)
                    listener?.onEmojiSelected(variant)
                    dismissTonePopup()
                    if (activeCategory == EmojiCategory.PEOPLE || activeCategory == EmojiCategory.RECENT) {
                        renderGrid()
                    }
                }
            }
            toneCard.addView(btn)
        }
        toneScrim.visibility = View.VISIBLE
    }

    private fun showStickerActionPopup(spec: EmoStickerSpec, activeForm: EmoForm) {
        val isBn = AppLocale.isBangla(context)
        val resolved = spec.resolveForm(activeForm)
        toneCard.orientation = LinearLayout.VERTICAL
        toneCard.removeAllViews()

        val previewRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2f), dp(2f), dp(2f), dp(8f))
        }
        val thumb = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = null
            setImageBitmap(EmoStickerRenderer.getOrRenderThumbnail(spec, activeForm, 168, context))
            layoutParams = LinearLayout.LayoutParams(dp(56f), dp(56f)).apply {
                marginEnd = dp(10f)
            }
        }
        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        titleCol.addView(TextView(context).apply {
            text = spec.fallbackText
            setTextColor(theme.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
        })
        titleCol.addView(TextView(context).apply {
            text = if (isBn) "${resolved.badge} ${resolved.titleBn}" else "${resolved.badge} ${resolved.titleEn}"
            setTextColor(theme.hint)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        })
        previewRow.addView(thumb)
        previewRow.addView(titleCol)
        toneCard.addView(previewRow)

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val shareBtn = TextView(context).apply {
            text = if (isBn) "📤 ইমেজ শেয়ার" else "📤 Share Image"
            setTextColor(theme.onAccent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = dp(40f)
            setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
            background = pillRipple(theme.accent, theme.accent, 11f)
            tag = "sticker_action_share"
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT,
            ).apply { marginEnd = dp(8f) }
            setOnClickListener {
                stickerRepo.recordRecent(spec.id)
                dismissTonePopup()
                listener?.onShareSticker(spec, activeForm)
            }
        }

        val captionBtn = TextView(context).apply {
            text = if (isBn) "💬 ক্যাপশন পাঠান" else "💬 Send Caption"
            setTextColor(theme.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = dp(40f)
            setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
            background = pillRipple(theme.actionBg, strokeColor(), 11f)
            tag = "sticker_action_caption"
            setOnClickListener {
                stickerRepo.recordRecent(spec.id)
                dismissTonePopup()
                listener?.onEmojiSelected(spec.fallbackText)
            }
        }

        btnRow.addView(shareBtn)
        btnRow.addView(captionBtn)
        toneCard.addView(btnRow)
        toneScrim.visibility = View.VISIBLE
    }

    /**
     * Emoji cell that draws a subtle bottom-right corner indicator when skin-tone variants exist.
     */
    private class EmojiCellView(
        context: Context,
        private val hasToneVariants: Boolean,
        indicatorColor: Int,
    ) : TextView(context) {

        private val d = resources.displayMetrics.density
        private val indicatorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = indicatorColor
            alpha = 140
            style = Paint.Style.FILL
        }
        private val trianglePath = Path()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (!hasToneVariants || width <= 0 || height <= 0) return
            val s = 4.5f * d
            val right = width - 4f * d
            val bottom = height - 4f * d
            trianglePath.reset()
            trianglePath.moveTo(right, bottom)
            trianglePath.lineTo(right - s, bottom)
            trianglePath.lineTo(right, bottom - s)
            trianglePath.close()
            canvas.drawPath(trianglePath, indicatorPaint)
        }
    }
}
