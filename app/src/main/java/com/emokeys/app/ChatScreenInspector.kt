package com.emokeys.app

/**
 * Universal Accessibility UI Analyzer for Chat Apps:
 *  - Supports 18+ popular messaging apps explicitly (WhatsApp, imo, Messenger, Telegram, Instagram,
 *    Viber, Snapchat, Discord, Signal, Line, WeChat, Google/Samsung Messages, KakaoTalk, Slack, X, etc.).
 *  - Includes a safe Smart Chat Layout Detector for any other chat/messaging app on the phone,
 *    explicitly blocking browsers, search bars, password fields, launchers, and system settings.
 *  - Extracts partner title, ordered incoming vs outgoing bubbles, compose box state, and the
 *    scrollable chat container so [ThreadContextReader] can read older and newer messages cleanly.
 */
object ChatScreenInspector {

    data class MessengerProfile(
        val key: String,
        val label: String,
        val sendHints: List<String>,
        val isUniversalDetected: Boolean = false
    )

    data class ChatMessageBubble(
        val text: String,
        val isIncoming: Boolean,
        val top: Int,
        val bottom: Int
    )

    data class ChatScreenSnapshot(
        val profile: MessengerProfile?,
        val hasMessageInput: Boolean,
        val partnerName: String?,
        val messages: List<ChatMessageBubble>,
        val inputDraft: String?,
        val scrollableNode: ScreenInspector.UiNodeInfo? = null
    ) {
        val isOpenChatThread: Boolean
            get() = profile != null && hasMessageInput

        val incomingMessages: List<ChatMessageBubble>
            get() = messages.filter { it.isIncoming }

        val latestIncoming: ChatMessageBubble?
            get() = incomingMessages.lastOrNull()
    }

    private val DEFAULT_SEND_HINTS = listOf(
        "send", "send message", "btn_send", "iv_send", "send_msg", "msg_send",
        "chat_send", "ic_send", "reply", "post", "submit", "পাঠান", "পাঠাও", "মেসেজ পাঠান"
    )

    private val PROFILES: List<Pair<List<String>, MessengerProfile>> = listOf(
        listOf("com.whatsapp", "com.whatsapp.w4b") to MessengerProfile(
            key = "whatsapp",
            label = "WhatsApp",
            sendHints = listOf("send", "send_btn", "পাঠান", "পাঠাও")
        ),
        listOf(
            "com.imo.android.imoim",
            "com.imo.android.imoimhd",
            "com.imo.android.imoimbeta",
            "com.imo.android.imoimlite"
        ) to MessengerProfile(
            key = "imo",
            label = "imo",
            sendHints = listOf(
                "send", "send message", "btn_send", "send_btn", "iv_send",
                "send_msg", "msg_send", "chat_send", "ic_send", "পাঠান", "পাঠাও"
            )
        ),
        listOf("com.facebook.orca", "com.facebook.mlite") to MessengerProfile(
            key = "messenger",
            label = "Messenger",
            sendHints = listOf("send", "পাঠান", "পাঠাও")
        ),
        listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram") to MessengerProfile(
            key = "telegram",
            label = "Telegram",
            sendHints = listOf("send", "পাঠান", "পাঠাও")
        ),
        listOf("com.instagram.android") to MessengerProfile(
            key = "instagram",
            label = "Instagram DM",
            sendHints = listOf("send", "পাঠান")
        ),
        listOf("com.viber.voip") to MessengerProfile(
            key = "viber",
            label = "Viber",
            sendHints = DEFAULT_SEND_HINTS
        ),
        listOf("com.snapchat.android") to MessengerProfile(
            key = "snapchat",
            label = "Snapchat",
            sendHints = DEFAULT_SEND_HINTS
        ),
        listOf("com.discord") to MessengerProfile(
            key = "discord",
            label = "Discord",
            sendHints = DEFAULT_SEND_HINTS
        ),
        listOf("org.thoughtcrime.securesms") to MessengerProfile(
            key = "signal",
            label = "Signal",
            sendHints = DEFAULT_SEND_HINTS
        ),
        listOf("jp.naver.line.android") to MessengerProfile(
            key = "line",
            label = "LINE",
            sendHints = DEFAULT_SEND_HINTS
        ),
        listOf("com.tencent.mm") to MessengerProfile(
            key = "wechat",
            label = "WeChat",
            sendHints = DEFAULT_SEND_HINTS
        ),
        listOf("com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms") to MessengerProfile(
            key = "sms",
            label = "Messages",
            sendHints = listOf("send", "send sms", "send mms", "পাঠান")
        ),
        listOf("com.kakao.talk") to MessengerProfile(
            key = "kakaotalk",
            label = "KakaoTalk",
            sendHints = DEFAULT_SEND_HINTS
        ),
        listOf("com.slack", "com.Slack") to MessengerProfile(
            key = "slack",
            label = "Slack",
            sendHints = DEFAULT_SEND_HINTS
        ),
        listOf("com.microsoft.teams") to MessengerProfile(
            key = "teams",
            label = "Teams",
            sendHints = DEFAULT_SEND_HINTS
        ),
        listOf("com.twitter.android", "com.instagram.barcelona") to MessengerProfile(
            key = "social_dm",
            label = "Social DM",
            sendHints = DEFAULT_SEND_HINTS
        ),
        listOf("im.thebot.messenger", "com.turkcell.bip", "com.skype.raider") to MessengerProfile(
            key = "chat_app",
            label = "Chat",
            sendHints = DEFAULT_SEND_HINTS
        )
    )

    private val NON_CHAT_BLOCKED_PACKAGES = listOf(
        "com.android.chrome",
        "org.mozilla.firefox",
        "com.sec.android.app.sbrowser",
        "com.opera.browser",
        "com.brave.browser",
        "com.microsoft.emmx",
        "com.google.android.youtube",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.android.settings",
        "com.android.systemui",
        "com.android.vending",
        "com.google.android.googlequicksearchbox",
        "com.google.android.gm",
        "com.android.camera",
        "com.google.android.apps.docs",
        "com.emokeys.app",
        "com.example"
    )

    private val NON_CHAT_INPUT_SIGNALS = listOf(
        "search", "url", "address", "omnibox", "browser", "password", "passcode",
        "pin", "otp", "email", "username", "subject", "সার্চ", "খুঁজুন"
    )

    private val CHAT_INPUT_POSITIVE_SIGNALS = listOf(
        "message", "chat", "reply", "write", "type a", "say something", "comment",
        "মেসেজ", "বার্তা", "লিখুন", "কথা", "উত্তর", "send"
    )

    private val TIME_ONLY_REGEX = Regex(
        """^\d{1,2}[:.]\d{2}(\s?(am|pm|AM|PM))?(\s?[✓✔]+)?$"""
    )

    private val NOISE_EXACT = setOf(
        "today", "yesterday", "typing...", "typing…", "online", "seen", "delivered", "read",
        "sent", "sending...", "unread messages", "message", "type a message", "say something",
        "whatsapp", "messenger", "telegram", "imo", "instagram", "viber", "discord", "signal",
        "search", "আজ", "গতকাল", "মেসেজ", "লিখুন", "অনলাইন", "সিন"
    )

    private val NOISE_PREFIXES = listOf(
        "last seen", "messages and calls are end-to-end", "tap for more", "missed voice call",
        "missed video call", "active ", "recording audio", "waiting for this message",
        "you accepted", "you're now connected", "সর্বশেষ দেখা"
    )

    fun isBlockedNonChatApp(packageName: String): Boolean {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return true
        if (pkg.contains("inputmethod") || pkg.contains("launcher") || pkg.contains("keyboard")) {
            return true
        }
        return NON_CHAT_BLOCKED_PACKAGES.any { pkg == it || pkg.startsWith("$it.") }
    }

    fun supportedMessengerFor(packageName: String): MessengerProfile? {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return null
        return PROFILES.firstOrNull { (pkgs, _) ->
            pkgs.any { pkg == it.lowercase() || pkg.startsWith("${it.lowercase()}.") }
        }?.second
    }

    internal fun cleanAppLabelFromPackage(packageName: String): String {
        val tail = packageName.trim()
            .substringAfterLast('.')
            .replace(Regex("[^A-Za-z0-9]"), " ")
            .trim()
        if (tail.isBlank() || tail.equals("android", true) || tail.equals("app", true)) {
            val mid = packageName.trim().split('.').reversed().firstOrNull {
                it.isNotBlank() && it !in setOf("com", "org", "net", "app", "android", "messenger")
            }.orEmpty()
            return mid.replaceFirstChar { it.uppercaseChar() }.ifBlank { "Chat App" }
        }
        return tail.replaceFirstChar { it.uppercaseChar() }
    }

    fun inspect(
        packageName: String,
        nodes: List<ScreenInspector.UiNodeInfo>,
        screenWidth: Int,
        screenHeight: Int,
        allowUniversalDetection: Boolean = true
    ): ChatScreenSnapshot {
        val sw = screenWidth.coerceAtLeast(360)
        val sh = screenHeight.coerceAtLeast(640)
        val knownProfile = supportedMessengerFor(packageName)

        val inputNode = nodes
            .filter { it.isVisible && (it.isEditable || it.className.contains("EditText", true)) }
            .filter { n ->
                if (n.centerY < (sh * 0.34f).toInt() || n.width < (sw * 0.18f).toInt()) {
                    return@filter false
                }
                val meta = "${n.viewId} ${n.hintText} ${n.contentDescription}".lowercase()
                !meta.contains("search_src_text") && !meta.contains("omnibox") && !meta.contains("toolbar")
            }
            .maxByOrNull { it.bottom }

        val inputTop = inputNode?.top ?: (sh * 0.84f).toInt()
        val inputDraft = inputNode?.text?.trim()?.takeIf {
            it.isNotEmpty() && !it.equals(inputNode.hintText.trim(), ignoreCase = true)
        }

        val headerLimitY = (sh * 0.16f).toInt()
        val messageTopMin = (sh * 0.11f).toInt()

        val partnerName = nodes
            .asSequence()
            .filter { it.isVisible && !it.isEditable && it.top >= 0 && it.bottom <= headerLimitY }
            .filter { it.centerX in (sw * 0.10f).toInt()..(sw * 0.78f).toInt() }
            .mapNotNull { n ->
                val raw = n.text.trim()
                if (raw.length !in 2..42) return@mapNotNull null
                val low = raw.lowercase()
                if (low in NOISE_EXACT || NOISE_PREFIXES.any { low.startsWith(it) }) return@mapNotNull null
                if (TIME_ONLY_REGEX.matches(raw)) return@mapNotNull null
                n.top to raw
            }
            .sortedBy { it.first }
            .map { it.second }
            .firstOrNull()

        val scrollableNode = nodes
            .filter {
                it.isVisible && it.isScrollable &&
                    it.top < inputTop && it.bottom > messageTopMin &&
                    it.width >= (sw * 0.45f).toInt() && it.height >= (sh * 0.24f).toInt()
            }
            .maxByOrNull { it.width.toLong() * it.height.toLong() }

        val rawBubbles = ArrayList<ChatMessageBubble>()
        val seenKeys = HashSet<String>()

        for (n in nodes) {
            if (!n.isVisible || n.isEditable) continue
            if (n.className.contains("EditText", ignoreCase = true)) continue
            if (n.top < messageTopMin || n.bottom > inputTop - 4) continue
            if (n.width <= 12 || n.height <= 12) continue

            val text = n.text.trim().ifEmpty {
                if (!isLikelyControlLabelNode(n)) n.contentDescription.trim() else ""
            }
            if (isNoiseMessageText(text)) continue
            if (inputDraft != null && text == inputDraft && n.top >= inputTop - 40) continue

            val vid = n.viewId.substringAfterLast('/').lowercase()
            if (vid.contains("date") || vid.contains("timestamp") || vid.contains("time") ||
                vid.contains("status") || vid.contains("header") || vid.contains("badge") ||
                vid.contains("unread") || vid.contains("divider") || vid.contains("typing")
            ) {
                continue
            }

            // Determine incoming vs outgoing from viewId cues or bubble horizontal geometry
            val isExplicitOutgoing = vid.contains("out") || vid.contains("self") || vid.contains("right")
            val isExplicitIncoming = vid.contains("in_") || vid.contains("incoming") || vid.contains("left")

            val centeredSystemPill = n.left > (sw * 0.28f).toInt() &&
                n.right < (sw * 0.72f).toInt() &&
                n.width < (sw * 0.44f).toInt() &&
                !isExplicitIncoming && !isExplicitOutgoing
            if (centeredSystemPill && text.length <= 24) continue

            val leftGap = n.left
            val rightGap = (sw - n.right).coerceAtLeast(0)
            val marginBias = (sw * 0.04f).toInt()
            val isIncoming = when {
                isExplicitOutgoing -> false
                isExplicitIncoming -> true
                // Flush-right or strongly right-anchored bubble -> outgoing
                rightGap <= (sw * 0.10f).toInt() && n.left >= (sw * 0.16f).toInt() -> false
                // Left-anchored bubble (including bubbles offset right by an avatar) -> incoming
                leftGap <= (sw * 0.28f).toInt() && rightGap >= (sw * 0.14f).toInt() -> true
                leftGap + marginBias < rightGap -> true
                rightGap + marginBias < leftGap -> false
                n.centerX <= (sw * 0.52f).toInt() -> true
                else -> false
            }

            val dedupKey = "${text.lowercase()}@${n.top / 16}"
            if (seenKeys.add(dedupKey)) {
                rawBubbles.add(
                    ChatMessageBubble(
                        text = text,
                        isIncoming = isIncoming,
                        top = n.top,
                        bottom = n.bottom
                    )
                )
            }
        }

        val ordered = rawBubbles.sortedBy { it.top }

        val effectiveProfile = knownProfile ?: if (
            allowUniversalDetection &&
            !isBlockedNonChatApp(packageName) &&
            looksLikeUniversalChatScreen(inputNode, nodes, ordered, scrollableNode, sw)
        ) {
            MessengerProfile(
                key = "universal:${packageName.trim().lowercase()}",
                label = cleanAppLabelFromPackage(packageName),
                sendHints = DEFAULT_SEND_HINTS,
                isUniversalDetected = true
            )
        } else {
            null
        }

        return ChatScreenSnapshot(
            profile = effectiveProfile,
            hasMessageInput = inputNode != null,
            partnerName = partnerName,
            messages = ordered,
            inputDraft = inputDraft,
            scrollableNode = scrollableNode
        )
    }

    private fun looksLikeUniversalChatScreen(
        inputNode: ScreenInspector.UiNodeInfo?,
        nodes: List<ScreenInspector.UiNodeInfo>,
        orderedBubbles: List<ChatMessageBubble>,
        scrollableNode: ScreenInspector.UiNodeInfo?,
        sw: Int
    ): Boolean {
        if (inputNode == null) return false
        val inputMeta = "${inputNode.hintText} ${inputNode.contentDescription} ${inputNode.viewId}".lowercase()
        if (NON_CHAT_INPUT_SIGNALS.any { inputMeta.contains(it) }) return false

        val hasPositiveInputCue = CHAT_INPUT_POSITIVE_SIGNALS.any { inputMeta.contains(it) }
        val hasSendCompanion = ScreenInspector.findCompanionActionButton(
            nodes = nodes,
            inputNode = inputNode,
            actionHints = DEFAULT_SEND_HINTS,
            screenWidth = sw
        ) != null

        val hasMixedSides = orderedBubbles.any { it.isIncoming } && orderedBubbles.any { !it.isIncoming }
        val hasThreadBubbles = orderedBubbles.size >= 2 || (orderedBubbles.isNotEmpty() && scrollableNode != null)

        return hasThreadBubbles && (hasPositiveInputCue || hasSendCompanion || hasMixedSides)
    }

    private fun isLikelyControlLabelNode(n: ScreenInspector.UiNodeInfo): Boolean {
        val cls = n.className.lowercase()
        if (cls.contains("imagebutton") || cls.contains("button") ||
            cls.contains("switch") || cls.contains("checkbox")
        ) {
            return true
        }
        val desc = n.contentDescription.trim().lowercase()
        if (desc.isEmpty()) return true
        val vid = n.viewId.lowercase()
        if (n.isClickable && n.width < 120 && n.height < 120) return true
        if (vid.contains("btn") || vid.contains("button") || vid.contains("avatar") ||
            vid.contains("icon") || vid.contains("react") || vid.contains("emoji")
        ) {
            return true
        }
        return desc in setOf(
            "back", "navigate up", "more options", "video call", "voice call",
            "attach", "camera", "microphone", "send", "emoji", "sticker", "forward"
        )
    }

    private fun isNoiseMessageText(raw: String): Boolean {
        if (raw.isBlank()) return true
        val low = raw.lowercase().trim()
        if (low in NOISE_EXACT) return true
        if (NOISE_PREFIXES.any { low.startsWith(it) }) return true
        if (TIME_ONLY_REGEX.matches(raw)) return true
        if (raw.all { it == '✓' || it == '✔' || it == '•' || it == '.' || it == '-' }) return true
        return false
    }
}
