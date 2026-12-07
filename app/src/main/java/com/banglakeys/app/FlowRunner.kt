package com.banglakeys.app

import android.content.Context
import android.content.Intent
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay

/**
 * Coroutine-based Multi-step App Flow Runner (AI chat, messaging, calls, Chrome, search, shutter).
 */
class FlowRunner(private val ctx: Context) {

    companion object {
        private const val POLL_MS = 300L
        private const val SEND_SETTLE_MS = 400L

        private val DEFAULT_INPUT_HINTS = listOf("message", "ask", "type", "প্রশ্ন", "মেসেজ", "লিখুন")
        private val DEFAULT_SEND_HINTS = listOf("send", "send message", "submit", "পাঠান", "পাঠাও")
        private val SHUTTER_HINTS = listOf("shutter", "capture", "take photo", "take picture", "ছবি তুলুন", "ক্যাপচার")
    }

    private fun pick(en: String, bn: String): String = AppLocale.pick(ctx, en, bn)

    private fun needA11y(): String = pick(
        "⚠️ Enable Accessibility (open EMO Control Center)",
        "⚠️ Accessibility চালু করুন (EMO কন্ট্রোল খুলুন)"
    )

    private fun blockedMsg(): String = pick(
        "🔒 Assistant blocked in this app",
        "🔒 এই app-এ assistant বন্ধ"
    )

    suspend fun waitFor(timeoutMs: Long, pollMs: Long = POLL_MS, condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            if (condition()) return true
            val rem = deadline - System.currentTimeMillis()
            if (rem <= 0L) return false
            delay(minOf(pollMs, rem))
        }
    }

    private suspend fun <T> waitForValue(
        timeoutMs: Long,
        pollMs: Long = POLL_MS,
        supplier: () -> T?
    ): T? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val v = supplier()
            if (v != null) return v
            val rem = deadline - System.currentTimeMillis()
            if (rem <= 0L) return null
            delay(minOf(pollMs, rem))
        }
    }

    private fun openFlowApp(flow: AppFlow): Boolean {
        val intent = AppResolver.launchIntentForAppFlow(ctx, flow) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launcher: Context = AssistantAccessibilityService.instance ?: ctx
        return try {
            launcher.startActivity(intent)
            true
        } catch (e: Exception) {
            AssistantLog.w("FlowRunner openFlowApp failed: ${flow.key}", e)
            false
        }
    }

    private fun isBlocked(svc: AssistantAccessibilityService): Boolean {
        val pkg = svc.foregroundPackage()
        val blocked = pkg.isNotEmpty() && pkg in AssistantPrefs.blockedPackages(ctx)
        if (blocked) AssistantLog.d("FlowRunner blocked package: $pkg")
        return blocked
    }

    // ------------------------------------------------------------ Pack G (AI chat / type+send)

    suspend fun runAppChat(
        flow: AppFlow?,
        text: String,
        send: Boolean,
        onProgress: (String) -> Unit = {}
    ): String {
        val svc = AssistantAccessibilityService.instance ?: return needA11y()
        val appLabel = flow?.key ?: pick("this app", "এই app")
        val openTimeout = maxOf(flow?.openTimeoutMs ?: 4000L, AssistantPrefs.appFlowTimeoutMs(ctx))
        val stepTimeout = maxOf(flow?.stepTimeoutMs ?: 4000L, AssistantPrefs.appFlowTimeoutMs(ctx))

        if (flow != null) {
            AssistantLog.d("FlowRunner.runAppChat: launching ${flow.key}, send=$send")
            onProgress(pick("Opening ${flow.key}…", "${flow.key} খোলা হচ্ছে..."))
            if (!openFlowApp(flow)) {
                return pick("❌ ${flow.key} app not installed", "❌ ${flow.key} অ্যাপটি ফোনে পাইনি")
            }
            val inFg = svc.waitForPackage(flow.packages, openTimeout)
            AssistantLog.d("FlowRunner.runAppChat: waitForPackage(${flow.packages}) -> $inFg (fg=${svc.foregroundPackage()})")
            if (!inFg) {
                return pick("⏱ ${flow.key} took too long to open", "⏱ ${flow.key} খুলতে সময় বেশি লেগেছে")
            }
            delay(400)
        }

        if (isBlocked(svc)) return blockedMsg()

        onProgress(pick("Finding text box in $appLabel…", "$appLabel-এ লেখার বক্স খোঁজা হচ্ছে..."))
        val hints = flow?.inputHints ?: DEFAULT_INPUT_HINTS
        val inputNode = waitForValue(stepTimeout) {
            svc.findEditable()
                ?: svc.findByHints(hints)
                ?: svc.findLowestClickableAtBottom()
        }
        if (inputNode == null) {
            AssistantLog.d("FlowRunner.runAppChat: input not found for $appLabel (hints=$hints)")
            return pick("❌ Text box not found in $appLabel", "❌ $appLabel-এ লেখার বক্স পাইনি")
        }

        onProgress(pick("Typing text…", "লেখা বসানো হচ্ছে..."))
        val typed = svc.enterText(inputNode, text)
        AssistantLog.d("FlowRunner.runAppChat: enterText -> $typed")
        if (!typed) {
            return pick("❌ Could not type text in $appLabel", "❌ $appLabel-এ লেখা বসানো যায়নি")
        }

        if (!send) {
            return pick("⌨️ Typed in $appLabel: $text", "⌨️ $appLabel-এ লেখা হয়েছে: $text")
        }

        delay(SEND_SETTLE_MS)
        if (isBlocked(svc)) return blockedMsg()

        onProgress(pick("Tapping Send…", "Send বাটন চাপা হচ্ছে..."))
        val sendHints = flow?.sendHints ?: DEFAULT_SEND_HINTS
        val sent = waitFor(2500L) {
            svc.submitFromInput(svc.findEditable() ?: inputNode, sendHints)
        }
        AssistantLog.d("FlowRunner.runAppChat: submitFromInput(send=$sendHints) -> $sent")
        if (!sent) {
            return pick(
                "⚠️ Send button not found in $appLabel (text entered)",
                "⚠️ $appLabel-এ send বাটন পাইনি (লেখা বসানো আছে)"
            )
        }
        delay(350)
        val remainingText = svc.findEditable()?.text?.toString()?.trim().orEmpty()
        val clearedOrSubmitted = remainingText.isEmpty() || !remainingText.equals(text.trim(), ignoreCase = true)
        return if (clearedOrSubmitted) {
            pick("✅ Verified sent in $appLabel", "✅ $appLabel-এ পাঠানো নিশ্চিত হয়েছে")
        } else {
            pick(
                "⚠️ Message still sits in $appLabel input box — verify before closing",
                "⚠️ $appLabel বক্সে লেখা এখনো রয়ে গেছে — নিশ্চিত হয়ে পাঠান"
            )
        }
    }

    // ------------------------------------------------------------ Chrome / In-App Search / Comments / Screen Actions

    suspend fun runChromeUrlOrSearch(
        urlOrQuery: String,
        isUrl: Boolean,
        onProgress: (String) -> Unit = {}
    ): String {
        val svc = AssistantAccessibilityService.instance ?: return needA11y()
        val chromeFlow = AppFlows.find("chrome")
            ?: return pick("❌ Chrome flow not found", "❌ Chrome flow পাওয়া যায়নি")
        val openTimeout = maxOf(chromeFlow.openTimeoutMs, AssistantPrefs.appFlowTimeoutMs(ctx))
        val stepTimeout = maxOf(chromeFlow.stepTimeoutMs, AssistantPrefs.appFlowTimeoutMs(ctx))

        if (isUrl) {
            val normalizedUrl = if (urlOrQuery.startsWith("http://", true) || urlOrQuery.startsWith("https://", true)) {
                urlOrQuery
            } else {
                "https://$urlOrQuery"
            }
            onProgress(pick("Opening $urlOrQuery in Chrome…", "Chrome-এ $urlOrQuery খোলা হচ্ছে..."))
            val installedChromePkg = AssistantConfig.CHROME_PACKAGES.firstOrNull { pkg ->
                runCatching { ctx.packageManager.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)
            }
            val directIntent = Intent(
                Intent.ACTION_VIEW,
                android.net.Uri.parse(normalizedUrl)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (installedChromePkg != null) setPackage(installedChromePkg)
            }
            val launched = runCatching {
                svc.startActivity(directIntent)
                true
            }.getOrDefault(false)
            if (launched) {
                return "🌐 Chrome: $urlOrQuery"
            }
        }

        val currentPkg = svc.foregroundPackage()
        if (currentPkg.isEmpty() || chromeFlow.packages.none { currentPkg.contains(it, true) }) {
            onProgress(pick("Opening Chrome…", "Chrome খোলা হচ্ছে..."))
            if (!openFlowApp(chromeFlow)) {
                return pick("❌ Chrome app not installed", "❌ Chrome অ্যাপটি ফোনে পাইনি")
            }
            if (!svc.waitForPackage(chromeFlow.packages, openTimeout)) {
                return pick("⏱ Chrome took too long to open", "⏱ Chrome খুলতে সময় বেশি লেগেছে")
            }
            delay(350)
        }
        if (isBlocked(svc)) return blockedMsg()

        onProgress(pick("Finding Chrome address bar…", "Chrome address bar খোঁজা হচ্ছে..."))
        var addrInput = svc.findEditable()
        if (addrInput == null) {
            waitFor(stepTimeout) {
                svc.clickByHints(chromeFlow.searchHints)
            }
            delay(300)
            addrInput = waitForValue(stepTimeout) {
                svc.findEditable()
            }
        }
        if (addrInput == null) {
            val fallbackSearch = Intent(
                Intent.ACTION_VIEW,
                android.net.Uri.parse(
                    if (isUrl) "https://$urlOrQuery"
                    else "https://www.google.com/search?q=" + android.net.Uri.encode(urlOrQuery)
                )
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val ok = runCatching {
                svc.startActivity(fallbackSearch)
                true
            }.getOrDefault(false)
            return if (ok) {
                if (isUrl) "🌐 Chrome: $urlOrQuery" else "🔍 Chrome: $urlOrQuery"
            } else {
                pick("⚠️ Address bar not found in Chrome", "⚠️ Chrome-এ address bar পাইনি")
            }
        }

        onProgress(pick("Typing query…", "লেখা বসানো হচ্ছে..."))
        if (!svc.enterText(addrInput, urlOrQuery)) {
            return pick("⚠️ Could not type in Chrome", "⚠️ Chrome-এ লেখা বসানো যায়নি")
        }
        delay(250)
        onProgress(pick("Pressing Search / Go…", "Search / Go চাপা হচ্ছে..."))
        val submitted = waitFor(2000L) {
            svc.submitFromInput(svc.findEditable() ?: addrInput, chromeFlow.sendHints)
        }
        return if (submitted) {
            if (isUrl) "🌐 Chrome: $urlOrQuery" else pick("🔍 Chrome search: $urlOrQuery", "🔍 Chrome সার্চ: $urlOrQuery")
        } else {
            pick(
                "⚠️ Could not press Go/Search in Chrome (text entered)",
                "⚠️ Chrome-এ Go/Search চাপা যায়নি (লেখা বসানো আছে)"
            )
        }
    }

    suspend fun runInAppSearch(
        flow: AppFlow?,
        query: String,
        onProgress: (String) -> Unit = {}
    ): String {
        val svc = AssistantAccessibilityService.instance ?: return needA11y()
        val appLabel = flow?.key ?: pick("Screen", "স্ক্রিন")
        val openTimeout = maxOf(flow?.openTimeoutMs ?: 4000L, AssistantPrefs.appFlowTimeoutMs(ctx))
        val stepTimeout = maxOf(flow?.stepTimeoutMs ?: 4000L, AssistantPrefs.appFlowTimeoutMs(ctx))

        if (flow != null) {
            val currentPkg = svc.foregroundPackage()
            if (currentPkg.isEmpty() || flow.packages.none { currentPkg.contains(it, true) }) {
                onProgress(pick("Opening ${flow.key}…", "${flow.key} খোলা হচ্ছে..."))
                if (!openFlowApp(flow)) {
                    return pick("❌ ${flow.key} app not installed", "❌ ${flow.key} অ্যাপটি ফোনে পাইনি")
                }
                if (!svc.waitForPackage(flow.packages, openTimeout)) {
                    return pick("⏱ ${flow.key} took too long to open", "⏱ ${flow.key} খুলতে সময় বেশি লেগেছে")
                }
                delay(450)
            }
        }
        if (isBlocked(svc)) return blockedMsg()

        onProgress(pick("Finding Search in $appLabel…", "$appLabel-এ Search খোঁজা হচ্ছে..."))
        val searchHints = flow?.searchHints?.ifEmpty { null }
            ?: listOf("search", "search youtube", "search facebook", "discover", "সার্চ", "খুঁজুন")
        var inputNode = svc.findEditable()
        if (inputNode == null) {
            val clickedSearch = waitFor(stepTimeout) {
                svc.clickByHints(searchHints)
            }
            if (!clickedSearch) {
                return pick("⚠️ Search button not found in $appLabel", "⚠️ $appLabel-এ search বাটন পাইনি")
            }
            delay(350)
            inputNode = waitForValue(stepTimeout) { svc.findEditable() }
        }
        if (inputNode == null) {
            return pick("⚠️ Search box not found in $appLabel", "⚠️ $appLabel-এ search বক্স পাইনি")
        }

        onProgress(pick("Typing search query…", "সার্চ লেখা বসানো হচ্ছে..."))
        if (!svc.enterText(inputNode, query)) {
            return pick("⚠️ Could not type in $appLabel", "⚠️ $appLabel-এ লেখা বসানো যায়নি")
        }
        delay(250)
        onProgress(pick("Searching…", "সার্চ করা হচ্ছে..."))
        val submitted = waitFor(2500L) {
            svc.submitFromInput(svc.findEditable() ?: inputNode, flow?.sendHints ?: listOf("search", "go", "submit"))
        }
        return if (submitted) {
            pick("🔍 $appLabel search: $query", "🔍 $appLabel সার্চ: $query")
        } else {
            pick("⚠️ Could not submit search in $appLabel", "⚠️ $appLabel-এ search submit করা যায়নি")
        }
    }

    suspend fun runAppComment(
        flow: AppFlow?,
        text: String?,
        onProgress: (String) -> Unit = {}
    ): String {
        val svc = AssistantAccessibilityService.instance ?: return needA11y()
        val appLabel = flow?.key ?: AssistantMemory.appKeyFromPackage(svc.foregroundPackage()) ?: pick("App", "অ্যাপ")
        val openTimeout = maxOf(flow?.openTimeoutMs ?: 4000L, AssistantPrefs.appFlowTimeoutMs(ctx))
        val stepTimeout = maxOf(flow?.stepTimeoutMs ?: 4000L, AssistantPrefs.appFlowTimeoutMs(ctx))

        if (flow != null) {
            val currentPkg = svc.foregroundPackage()
            if (currentPkg.isEmpty() || flow.packages.none { currentPkg.contains(it, true) }) {
                onProgress(pick("Opening ${flow.key}…", "${flow.key} খোলা হচ্ছে..."))
                if (!openFlowApp(flow)) {
                    return pick("❌ ${flow.key} app not installed", "❌ ${flow.key} অ্যাপটি ফোনে পাইনি")
                }
                if (!svc.waitForPackage(flow.packages, openTimeout)) {
                    return pick("⏱ ${flow.key} took too long to open", "⏱ ${flow.key} খুলতে সময় বেশি লেগেছে")
                }
                delay(400)
            }
        }
        if (isBlocked(svc)) return blockedMsg()

        val commentBoxHints = listOf("add a comment", "add comment", "write a comment", "comment", "কমেন্ট")
        var commentInput = svc.findEditable()
        if (commentInput == null) {
            onProgress(pick("Finding Comment button in $appLabel…", "$appLabel-এ কমেন্ট বাটন খোঁজা হচ্ছে..."))
            val opened = waitFor(stepTimeout) {
                svc.clickByHints(listOf("comments", "comment", "add a comment", "write a comment", "কমেন্ট"))
            }
            if (!opened) {
                return pick("⚠️ Comment button not found in $appLabel", "⚠️ $appLabel-এ কমেন্ট বাটন পাইনি")
            }
            delay(450)
            commentInput = waitForValue(stepTimeout) {
                svc.findEditable() ?: svc.findByHints(commentBoxHints)
            }
        }
        if (text == null) {
            return if (commentInput != null) {
                pick("💬 Opened $appLabel comment box", "💬 $appLabel কমেন্ট বক্স খোলা হয়েছে")
            } else {
                pick("💬 Opened comments", "💬 কমেন্ট খোলা হয়েছে")
            }
        }
        if (commentInput == null) {
            return pick("⚠️ Comment box not found in $appLabel", "⚠️ $appLabel-এ কমেন্ট লেখার বক্স পাইনি")
        }

        onProgress(pick("Writing comment…", "কমেন্ট লেখা হচ্ছে..."))
        if (!svc.enterText(commentInput, text)) {
            return pick("⚠️ Could not write comment in $appLabel", "⚠️ $appLabel-এ কমেন্ট লেখা যায়নি")
        }
        delay(SEND_SETTLE_MS)
        onProgress(pick("Posting comment…", "কমেন্ট পোস্ট করা হচ্ছে..."))
        val sendHints = flow?.sendHints ?: listOf("send", "post", "comment", "পাঠান", "পোস্ট")
        val sent = waitFor(2500L) {
            svc.submitFromInput(svc.findEditable() ?: commentInput, sendHints)
        }
        return if (sent) {
            pick("💬 Comment posted in $appLabel: $text", "💬 $appLabel-এ কমেন্ট পোস্ট: $text")
        } else {
            pick(
                "⚠️ Comment Send button not found in $appLabel (text entered)",
                "⚠️ $appLabel-এ কমেন্ট send বাটন পাইনি (লেখা বসানো আছে)"
            )
        }
    }

    suspend fun runAppScreenAction(
        appKey: String?,
        action: AppActionType,
        text: String? = null,
        onProgress: (String) -> Unit = {}
    ): String {
        val svc = AssistantAccessibilityService.instance ?: return needA11y()
        if (isBlocked(svc)) return blockedMsg()

        val flow = appKey?.let { AppFlows.find(it) }
            ?: AssistantMemory.appKeyFromPackage(svc.foregroundPackage())?.let { AppFlows.find(it) }

        if (action == AppActionType.COMMENT) {
            return runAppComment(flow, text, onProgress)
        }

        val stepTimeout = maxOf(flow?.stepTimeoutMs ?: 3500L, AssistantPrefs.appFlowTimeoutMs(ctx))

        return when (action) {
            AppActionType.LIKE -> {
                val pkg = svc.foregroundPackage()
                if (pkg in AssistantConfig.SHORT_VIDEO_APPS) {
                    svc.doubleTapCenter()
                    "❤️ Like"
                } else if (svc.clickByHints(listOf("like", "react", "লাইক"))) {
                    "👍 Like"
                } else {
                    svc.doubleTapCenter()
                    "❤️ Like (double tap)"
                }
            }
            AppActionType.SUBSCRIBE -> {
                val ok = waitFor(stepTimeout) {
                    svc.clickByHints(listOf("subscribe", "সাবস্ক্রাইব"))
                }
                if (ok) {
                    pick("🔔 Subscribed", "🔔 Subscribe করা হয়েছে")
                } else {
                    pick("⚠️ Subscribe button not found on screen", "⚠️ Subscribe বাটন স্ক্রিনে পাইনি")
                }
            }
            AppActionType.FOLLOW -> {
                val ok = waitFor(stepTimeout) {
                    svc.clickByHints(listOf("follow", "ফলো"))
                }
                if (ok) {
                    pick("➕ Followed", "➕ Follow করা হয়েছে")
                } else {
                    pick("⚠️ Follow button not found on screen", "⚠️ Follow বাটন স্ক্রিনে পাইনি")
                }
            }
            AppActionType.REFRESH -> {
                if (svc.clickByHints(listOf("refresh", "reload", "রিফ্রেশ"))) {
                    return pick("🔄 Page refreshed", "🔄 পেজ রিফ্রেশ হয়েছে")
                }
                if (svc.clickByHints(listOf("more options", "more", "menu"))) {
                    delay(350)
                    if (svc.clickByHints(listOf("refresh", "reload", "রিফ্রেশ"))) {
                        return pick("🔄 Page refreshed", "🔄 পেজ রিফ্রেশ হয়েছে")
                    }
                }
                pick("⚠️ Refresh button not found", "⚠️ Refresh বাটন পাইনি")
            }
            AppActionType.NEW_TAB -> {
                if (svc.clickByHints(listOf("new tab", "নতুন ট্যাব"))) {
                    return pick("🗂️ New tab opened", "🗂️ নতুন ট্যাব খোলা হয়েছে")
                }
                if (svc.clickByHints(listOf("more options", "more", "tab_switcher_button", "switch or close tabs"))) {
                    delay(350)
                    if (svc.clickByHints(listOf("new tab", "নতুন ট্যাব", "create new tab"))) {
                        return pick("🗂️ New tab opened", "🗂️ নতুন ট্যাব খোলা হয়েছে")
                    }
                }
                pick("⚠️ New Tab button not found", "⚠️ New Tab বাটন পাইনি")
            }
            AppActionType.FULLSCREEN -> {
                if (svc.clickByHints(listOf("enter fullscreen", "fullscreen", "full screen", "exit fullscreen", "ফুলস্ক্রিন"))) {
                    pick("⛶ Fullscreen toggled", "⛶ Fullscreen বদলানো হয়েছে")
                } else {
                    svc.tapCenter()
                    delay(200)
                    if (svc.clickByHints(listOf("enter fullscreen", "fullscreen", "full screen", "exit fullscreen"))) {
                        pick("⛶ Fullscreen toggled", "⛶ Fullscreen বদলানো হয়েছে")
                    } else {
                        pick("⚠️ Fullscreen button not found", "⚠️ Fullscreen বাটন পাইনি")
                    }
                }
            }
            AppActionType.END_CALL -> {
                val ok = waitFor(2500L) {
                    svc.clickByHints(listOf("end call", "hang up", "disconnect", "decline", "call_end", "কল কাটুন"))
                }
                if (ok) {
                    pick("📵 Call ended", "📵 কল কাটা হয়েছে")
                } else {
                    pick("⚠️ End Call button not found on screen", "⚠️ কল কাটার বাটন স্ক্রিনে পাইনি")
                }
            }
            AppActionType.SPEAKER_ON, AppActionType.SPEAKER_OFF -> {
                val ok = svc.clickByHints(listOf("speaker", "speakerphone", "audio output", "স্পিকার"))
                if (ok) {
                    if (action == AppActionType.SPEAKER_ON) {
                        pick("🔊 Speaker enabled", "🔊 Speaker চালু করা হয়েছে")
                    } else {
                        pick("🔈 Speaker toggled", "🔈 Speaker বদলানো হয়েছে")
                    }
                } else {
                    pick("⚠️ Speaker button not found on screen", "⚠️ Speaker বাটন স্ক্রিনে পাইনি")
                }
            }
            AppActionType.COMMENT -> pick("💬 Comment", "💬 কমেন্ট")
        }
    }

    // ------------------------------------------------------------ Pack H (Messenger Call & Message)

    private fun contactVariants(spoken: String): List<String> {
        val out = LinkedHashSet<String>()
        val clean = spoken.trim()
        if (clean.isNotEmpty()) out.add(clean)
        val low = clean.lowercase()
        for (g in AssistantConfig.CONTACT_GROUPS) {
            if (g.any { it.lowercase() == low }) {
                out.addAll(g)
            }
        }
        if (AssistantSetup.has(ctx, android.Manifest.permission.READ_CONTACTS) && out.isNotEmpty()) {
            for (name in out.toList()) {
                try {
                    ctx.contentResolver.query(
                        Phone.CONTENT_URI,
                        arrayOf(Phone.DISPLAY_NAME),
                        "${Phone.DISPLAY_NAME} LIKE ?",
                        arrayOf("%$name%"),
                        null
                    )?.use { c ->
                        while (c.moveToNext() && out.size < 12) {
                            val dn = c.getString(0)?.trim()
                            if (!dn.isNullOrEmpty()) out.add(dn)
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }
        return out.toList()
    }

    private fun findMatchingContactNode(
        svc: AssistantAccessibilityService,
        variants: List<String>
    ): AccessibilityNodeInfo? {
        val lowerVariants = variants.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (lowerVariants.isEmpty()) return null
        return svc.findNode { n ->
            if (n.isEditable || n.className?.toString()?.contains("EditText", true) == true) {
                return@findNode false
            }
            val t = n.text?.toString().orEmpty().trim().lowercase()
            val d = n.contentDescription?.toString().orEmpty().trim().lowercase()
            lowerVariants.any { v ->
                (t.isNotEmpty() && t.contains(v)) || (d.isNotEmpty() && d.contains(v))
            }
        }
    }

    private suspend fun openSearchAndSelectContact(
        svc: AssistantAccessibilityService,
        flow: AppFlow,
        contact: String,
        openTimeout: Long,
        stepTimeout: Long,
        onProgress: (String) -> Unit
    ): String? {
        AssistantLog.d("FlowRunner: opening ${flow.key} for contact='$contact'")
        onProgress(pick("Opening ${flow.key}…", "${flow.key} খোলা হচ্ছে..."))
        if (!openFlowApp(flow)) {
            return pick("❌ ${flow.key} app not installed", "❌ ${flow.key} অ্যাপটি ফোনে পাইনি")
        }
        if (!svc.waitForPackage(flow.packages, openTimeout)) {
            return pick("⏱ ${flow.key} took too long to open", "⏱ ${flow.key} খুলতে সময় বেশি লেগেছে")
        }
        if (isBlocked(svc)) return blockedMsg()
        delay(500)

        onProgress(pick("Finding Search in ${flow.key}…", "${flow.key}-তে Search খোঁজা হচ্ছে..."))
        val searchClicked = waitFor(stepTimeout) {
            svc.clickByHints(flow.searchHints)
        }
        AssistantLog.d("FlowRunner(${flow.key}): click search(${flow.searchHints}) -> $searchClicked")
        if (!searchClicked) {
            return pick("⚠️ Search button not found in ${flow.key}", "⚠️ ${flow.key}-তে search বাটন পাইনি")
        }
        delay(350)

        val searchInput = waitForValue(stepTimeout) {
            svc.findEditable() ?: svc.findByHints(flow.searchHints)
        }
        if (searchInput == null) {
            AssistantLog.d("FlowRunner(${flow.key}): search input not found")
            return pick("⚠️ Search box not found in ${flow.key}", "⚠️ ${flow.key}-তে search বক্স পাইনি")
        }
        onProgress(pick("Searching $contact…", "$contact খোঁজা হচ্ছে..."))
        val variants = contactVariants(contact)
        val queryName = variants.firstOrNull { it != contact && it.length >= 2 && it.any { ch -> ch in 'a'..'z' || ch in 'A'..'Z' } }
            ?: contact
        val entered = svc.enterText(searchInput, queryName)
        AssistantLog.d("FlowRunner(${flow.key}): enterText(<redacted>) -> $entered")
        if (!entered) {
            return pick("⚠️ Could not type name in ${flow.key}", "⚠️ ${flow.key}-তে নাম লেখা যায়নি")
        }
        delay(600)

        var resultNode = waitForValue(stepTimeout) {
            findMatchingContactNode(svc, variants)
        }
        if (resultNode == null && queryName != contact) {
            svc.enterText(searchInput, contact)
            delay(500)
            resultNode = waitForValue(2500L) {
                findMatchingContactNode(svc, variants)
            }
        }
        if (resultNode == null) {
            AssistantLog.d("FlowRunner(${flow.key}): contact '$contact' not found in results (variants=$variants)")
            return pick("⚠️ '$contact' not found in ${flow.key}", "⚠️ ${flow.key}-তে '$contact' খুঁজে পাইনি")
        }
        onProgress(pick("Opening chat with $contact…", "$contact-এ ক্লিক করা হচ্ছে..."))
        val clickedContact = svc.clickNode(resultNode)
        AssistantLog.d("FlowRunner(${flow.key}): click contact node -> $clickedContact")
        if (!clickedContact) {
            return pick("⚠️ Could not open '$contact' in ${flow.key}", "⚠️ ${flow.key}-তে '$contact'-এ ক্লিক করা যায়নি")
        }
        delay(500)
        return null
    }

    suspend fun runAppCall(
        flow: AppFlow,
        contact: String,
        video: Boolean,
        onProgress: (String) -> Unit = {}
    ): String {
        val svc = AssistantAccessibilityService.instance ?: return needA11y()
        val openTimeout = maxOf(flow.openTimeoutMs, AssistantPrefs.appFlowTimeoutMs(ctx))
        val stepTimeout = maxOf(flow.stepTimeoutMs, AssistantPrefs.appFlowTimeoutMs(ctx))

        val err = openSearchAndSelectContact(svc, flow, contact, openTimeout, stepTimeout, onProgress)
        if (err != null) return err

        val callHints = if (video) flow.videoCallHints else flow.audioCallHints
        val callLabel = if (video) "video call" else "audio call"
        onProgress(pick("Starting $callLabel on ${flow.key}…", "${flow.key}-তে $callLabel করা হচ্ছে..."))
        val callClicked = waitFor(stepTimeout) {
            svc.clickByHints(callHints)
        }
        AssistantLog.d("FlowRunner(${flow.key}): click $callLabel($callHints) -> $callClicked")
        return if (callClicked) {
            pick(
                "📞 Started $callLabel to $contact on ${flow.key}",
                "📞 ${flow.key}-তে $contact-কে $callLabel শুরু হয়েছে (best effort)"
            )
        } else {
            pick(
                "⚠️ $callLabel button not found on ${flow.key}",
                "⚠️ ${flow.key}-তে $callLabel বাটন পাইনি"
            )
        }
    }

    suspend fun runAppMessage(
        flow: AppFlow,
        contact: String,
        text: String,
        send: Boolean,
        onProgress: (String) -> Unit = {}
    ): String {
        val svc = AssistantAccessibilityService.instance ?: return needA11y()
        val openTimeout = maxOf(flow.openTimeoutMs, AssistantPrefs.appFlowTimeoutMs(ctx))
        val stepTimeout = maxOf(flow.stepTimeoutMs, AssistantPrefs.appFlowTimeoutMs(ctx))

        val err = openSearchAndSelectContact(svc, flow, contact, openTimeout, stepTimeout, onProgress)
        if (err != null) return err

        if (isBlocked(svc)) return blockedMsg()

        onProgress(pick("Finding message box…", "মেসেজ বক্স খোঁজা হচ্ছে..."))
        val msgInput = waitForValue(stepTimeout) {
            svc.findEditable() ?: svc.findByHints(flow.inputHints)
        }
        if (msgInput == null) {
            AssistantLog.d("FlowRunner(${flow.key}): message input not found")
            return pick("⚠️ Message box not found in ${flow.key}", "⚠️ ${flow.key}-তে মেসেজ লেখার বক্স পাইনি")
        }
        onProgress(pick("Typing message…", "মেসেজ লেখা হচ্ছে..."))
        if (!svc.enterText(msgInput, text)) {
            return pick("⚠️ Could not type message in ${flow.key}", "⚠️ ${flow.key}-তে মেসেজ লেখা যায়নি")
        }
        if (!send) {
            return pick(
                "⌨️ Typed message to $contact on ${flow.key}",
                "⌨️ ${flow.key}-তে $contact-এর বক্সে লেখা হয়েছে"
            )
        }

        delay(SEND_SETTLE_MS)
        if (isBlocked(svc)) return blockedMsg()

        onProgress(pick("Sending message…", "মেসেজ পাঠানো হচ্ছে..."))
        val sent = waitFor(2500L) {
            svc.submitFromInput(svc.findEditable() ?: msgInput, flow.sendHints)
        }
        AssistantLog.d("FlowRunner(${flow.key}): submitFromInput(send=$send) -> $sent")
        if (!sent) {
            return pick(
                "⚠️ Send button not found on ${flow.key} (message typed)",
                "⚠️ ${flow.key}-তে send বাটন পাইনি (লেখা বসানো আছে)"
            )
        }
        delay(380)
        val remainingDraft = svc.findEditable()?.text?.toString()?.trim().orEmpty()
        val verifiedCleared = remainingDraft.isEmpty() || !remainingDraft.equals(text.trim(), ignoreCase = true)
        return if (verifiedCleared) {
            pick("✅ Verified sent to $contact on ${flow.key}", "✅ ${flow.key}-তে $contact-কে মেসেজ পাঠানো নিশ্চিত হয়েছে")
        } else {
            pick(
                "⚠️ Typed message still in ${flow.key} box — please check if Send succeeded",
                "⚠️ ${flow.key}-তে মেসেজ বক্সে লেখা এখনো আছে — পাঠানো হয়েছে কিনা দেখুন"
            )
        }
    }

    // ------------------------------------------------------------ Feed Scroll & Highest-Views Picker

    data class ScannedVideoCandidate(
        val titleOrDesc: String,
        val views: Long,
        val nodeId: Int,
        val centerX: Int,
        val centerY: Int
    )

    @Volatile
    private var lastInspectedTopVideo: ScannedVideoCandidate? = null

    suspend fun runScrollAndInspect(
        scrolls: Int = 2,
        dir: Dir = Dir.DOWN,
        onProgress: (String) -> Unit = {}
    ): String {
        val svc = AssistantAccessibilityService.instance ?: return needA11y()
        if (isBlocked(svc)) return blockedMsg()

        val count = scrolls.coerceIn(1, 5)
        var bestSeen: ScannedVideoCandidate? = scanBestVideoOnCurrentScreen(svc)

        for (step in 1..count) {
            onProgress(
                pick(
                    "Scrolling & checking videos ($step/$count)…",
                    "স্ক্রল করে ভিডিও দেখা হচ্ছে ($step/$count)…"
                )
            )
            // In content mode: scrolling "down" to reveal items below swipes UP physically
            val byContent = AssistantPrefs.scrollByContentDirection(ctx)
            val gestureDir = if (!byContent) dir else when (dir) {
                Dir.DOWN -> Dir.UP
                Dir.UP -> Dir.DOWN
                else -> dir
            }
            svc.swipe(gestureDir, ScrollScale.NORMAL)
            delay(850L)

            val candidate = scanBestVideoOnCurrentScreen(svc)
            if (candidate != null && (bestSeen == null || candidate.views > bestSeen.views)) {
                bestSeen = candidate
            }
        }

        lastInspectedTopVideo = bestSeen
        return if (bestSeen != null) {
            val formatted = formatViewsShort(bestSeen.views)
            pick(
                "👀 Scrolled feed · Top seen: $formatted views",
                "👀 স্ক্রল শেষ · সর্বোচ্চ ভিউ দেখা গেছে: $formatted"
            )
        } else {
            pick("👀 Scrolled & inspected feed", "👀 স্ক্রল করে দেখা হয়েছে")
        }
    }

    suspend fun runPlayMostViewedOnScreen(onProgress: (String) -> Unit = {}): String {
        val svc = AssistantAccessibilityService.instance ?: return needA11y()
        if (isBlocked(svc)) return blockedMsg()

        onProgress(pick("Checking highest views on screen…", "সবচেয়ে বেশি ভিউয়ের ভিডিও খোঁজা হচ্ছে…"))
        var currentBest = scanBestVideoOnCurrentScreen(svc)
        val remembered = lastInspectedTopVideo

        // If an earlier ScrollAndInspect saw a higher-viewed video higher up, scroll up once to reach it
        if (remembered != null && (currentBest == null || remembered.views > currentBest.views)) {
            onProgress(pick("Returning to top viewed video…", "সর্বোচ্চ ভিউয়ের ভিডিওতে ফিরছি…"))
            val swipeToRevealTop = if (AssistantPrefs.scrollByContentDirection(ctx)) Dir.DOWN else Dir.UP
            for (attempt in 0 until 2) {
                svc.swipe(swipeToRevealTop, ScrollScale.NORMAL)
                delay(750L)
                val nowBest = scanBestVideoOnCurrentScreen(svc)
                if (nowBest != null && (currentBest == null || nowBest.views > currentBest.views)) {
                    currentBest = nowBest
                }
                if (nowBest != null && nowBest.views >= remembered.views) {
                    break
                }
            }
        }

        lastInspectedTopVideo = null

        val directNode = svc.findMostViewedVideo()
        if (directNode != null && svc.clickNode(directNode)) {
            val views = currentBest?.views?.let { formatViewsShort(it) }
            return if (views != null) {
                pick("▶️ Playing highest views ($views)", "▶️ সর্বোচ্চ ভিউয়ের ভিডিও চলছে ($views)")
            } else {
                pick("▶️ Playing most viewed video", "▶️ বেশি ভিউয়ের ভিডিও চালু হয়েছে")
            }
        }

        val fallbackCandidate = currentBest
        if (fallbackCandidate != null) {
            val nodes = svc.captureUiNodes()
            val targetInfo = nodes.firstOrNull { it.id == fallbackCandidate.nodeId }
                ?: nodes.firstOrNull {
                    it.isVisible && (ScreenInspector.parseViewCount(it.contentDescription) == fallbackCandidate.views ||
                        ScreenInspector.parseViewCount(it.text) == fallbackCandidate.views)
                }
            if (targetInfo != null && svc.clickUiNode(targetInfo)) {
                return pick(
                    "▶️ Playing highest views (${formatViewsShort(fallbackCandidate.views)})",
                    "▶️ সর্বোচ্চ ভিউয়ের ভিডিও চলছে (${formatViewsShort(fallbackCandidate.views)})"
                )
            }
        }

        // Fallback to first video card if view counts were unavailable
        if (svc.clickOrdinalVideo(0)) {
            return pick("▶️ Playing top video on screen", "▶️ স্ক্রিনের প্রথম ভিডিও চলছে")
        }

        return pick("⚠️ No video with view count found", "⚠️ স্ক্রিনে ভিউ-সংখ্যা সহ ভিডিও পাইনি")
    }

    private fun scanBestVideoOnCurrentScreen(svc: AssistantAccessibilityService): ScannedVideoCandidate? {
        val nodes = svc.captureUiNodes()
        var best: ScannedVideoCandidate? = null
        val sh = svc.screenHeightPx().coerceAtLeast(1000)
        for (n in nodes) {
            if (!n.isVisible || !n.isEnabled || n.isEditable) continue
            if (n.bottom <= (sh * 0.10f) || n.top >= (sh * 0.92f)) continue
            val desc = n.contentDescription.trim()
            val txt = n.text.trim()
            val v = ScreenInspector.parseViewCount(desc) ?: ScreenInspector.parseViewCount(txt) ?: continue
            if (best == null || v > best.views) {
                best = ScannedVideoCandidate(
                    titleOrDesc = desc.ifEmpty { txt },
                    views = v,
                    nodeId = n.id,
                    centerX = n.centerX,
                    centerY = n.centerY
                )
            }
        }
        return best
    }

    private fun formatViewsShort(views: Long): String = when {
        views >= 1_000_000_000L -> String.format("%.1fB", views / 1_000_000_000.0)
        views >= 1_000_000L -> String.format("%.1fM", views / 1_000_000.0)
        views >= 1_000L -> String.format("%.1fK", views / 1_000.0)
        else -> views.toString()
    }

    // ------------------------------------------------------------ Pack I (Camera shutter)

    suspend fun tapShutterIfPresent(): String {
        val svc = AssistantAccessibilityService.instance
            ?: return pick("📷 Camera opened", "📷 ক্যামেরা খোলা হয়েছে")
        val clicked = waitFor(2500L) {
            svc.clickByHints(SHUTTER_HINTS)
        }
        AssistantLog.d("FlowRunner.tapShutterIfPresent -> $clicked")
        return if (clicked) {
            pick("📸 Photo taken", "📸 ছবি তোলা হয়েছে")
        } else {
            pick("📷 Camera opened (shutter button not found)", "📷 ক্যামেরা খোলা হয়েছে (shutter বাটন পাননি)")
        }
    }
}
