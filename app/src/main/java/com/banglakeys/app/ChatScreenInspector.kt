package com.banglakeys.app

/**
 * Pure Accessibility UI Analyzer for Chat Apps (WhatsApp, imo, Messenger, Telegram):
 *  - Detects whether an open conversation thread (with active message box) is currently visible.
 *  - Extracts partner title + ordered incoming vs outgoing visible message bubbles cleanly,
 *    filtering timestamps, status banners, system dates, and compose drafts.
 */
object ChatScreenInspector {

    data class MessengerProfile(
        val key: String,
        val label: String,
        val sendHints: List<String>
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
        val inputDraft: String?
    ) {
        val isOpenChatThread: Boolean
            get() = profile != null && hasMessageInput

        val incomingMessages: List<ChatMessageBubble>
            get() = messages.filter { it.isIncoming }

        val latestIncoming: ChatMessageBubble?
            get() = incomingMessages.lastOrNull()
    }

    private val PROFILES: List<Pair<List<String>, MessengerProfile>> = listOf(
        listOf("com.whatsapp", "com.whatsapp.w4b") to MessengerProfile(
            key = "whatsapp",
            label = "WhatsApp",
            sendHints = listOf("send", "পাঠান", "পাঠাও")
        ),
        listOf("com.imo.android.imoim", "com.imo.android.imoimhd", "com.imo.android.imoimbeta") to MessengerProfile(
            key = "imo",
            label = "imo",
            sendHints = listOf("send", "send message", "পাঠান", "পাঠাও")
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
        )
    )

    private val TIME_ONLY_REGEX = Regex(
        """^\d{1,2}[:.]\d{2}(\s?(am|pm|AM|PM))?(\s?[✓✔]+)?$"""
    )

    private val NOISE_EXACT = setOf(
        "today", "yesterday", "typing...", "typing…", "online", "seen", "delivered", "read",
        "sent", "sending...", "unread messages", "message", "type a message", "say something",
        "whatsapp", "messenger", "telegram", "imo", "search", "আজ", "গতকাল", "মেসেজ", "লিখুন"
    )

    private val NOISE_PREFIXES = listOf(
        "last seen", "messages and calls are end-to-end", "tap for more", "missed voice call",
        "missed video call", "active ", "recording audio", "waiting for this message"
    )

    fun supportedMessengerFor(packageName: String): MessengerProfile? {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return null
        return PROFILES.firstOrNull { (pkgs, _) ->
            pkgs.any { pkg == it || pkg.startsWith(it) }
        }?.second
    }

    fun inspect(
        packageName: String,
        nodes: List<ScreenInspector.UiNodeInfo>,
        screenWidth: Int,
        screenHeight: Int
    ): ChatScreenSnapshot {
        val sw = screenWidth.coerceAtLeast(360)
        val sh = screenHeight.coerceAtLeast(640)
        val profile = supportedMessengerFor(packageName)

        val inputNode = nodes
            .filter { it.isVisible && (it.isEditable || it.className.contains("EditText", true)) }
            .filter { it.centerY >= (sh * 0.42f).toInt() && it.width >= (sw * 0.25f).toInt() }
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

        val rawBubbles = ArrayList<ChatMessageBubble>()
        val seenKeys = HashSet<String>()

        for (n in nodes) {
            if (!n.isVisible || n.isEditable) continue
            if (n.className.contains("EditText", ignoreCase = true)) continue
            if (n.top < messageTopMin || n.bottom > inputTop - 4) continue
            if (n.width <= 12 || n.height <= 12) continue

            val text = n.text.trim()
            if (isNoiseMessageText(text)) continue
            if (inputDraft != null && text == inputDraft && n.top >= inputTop - 40) continue

            val vid = n.viewId.substringAfterLast('/').lowercase()
            if (vid.contains("date") || vid.contains("timestamp") || vid.contains("time") ||
                vid.contains("status") || vid.contains("header") || vid.contains("badge")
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

            val isIncoming = when {
                isExplicitOutgoing -> false
                isExplicitIncoming -> true
                // Left-anchored vs right-anchored speech bubbles
                n.left <= (sw * 0.22f).toInt() && n.centerX <= (sw * 0.54f).toInt() -> true
                n.right >= (sw * 0.80f).toInt() && n.centerX >= (sw * 0.56f).toInt() -> false
                n.centerX < (sw * 0.50f).toInt() -> true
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
        return ChatScreenSnapshot(
            profile = profile,
            hasMessageInput = inputNode != null,
            partnerName = partnerName,
            messages = ordered,
            inputDraft = inputDraft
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
