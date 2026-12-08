package com.emokeys.app

import android.os.Handler

/**
 * Reads full conversation context in any chat app by scrolling up to capture earlier messages,
 * merging them chronologically without duplicates, and smoothly scrolling back down to the live bottom.
 */
object ThreadContextReader {

    data class ThreadDigest(
        val threadKey: String,
        val turns: List<GeminiCommandInterpreter.ChatTurn>,
        val lastReadAtMs: Long,
        val hasScrolledHistory: Boolean
    )

    private const val GAP_RESCROLL_MS = 180_000L
    private const val SCROLL_SETTLE_UP_MS = 220L
    private const val SCROLL_SETTLE_DOWN_MS = 170L

    internal fun buildThreadKey(profileKey: String, partnerName: String): String =
        "${profileKey.lowercase()}:${partnerName.trim().lowercase().ifBlank { "_thread" }}"

    internal fun normalizeBubble(text: String): String =
        text.lowercase().replace(Regex("\\s+"), " ").trim()

    /**
     * Merges an older (upper) scroll window with a newer (lower) scroll window in chronological order,
     * removing overlapping duplicate bubbles at the boundary.
     */
    fun mergeThreadWindows(
        olderWindow: List<ChatScreenInspector.ChatMessageBubble>,
        newerWindow: List<ChatScreenInspector.ChatMessageBubble>
    ): List<ChatScreenInspector.ChatMessageBubble> {
        if (olderWindow.isEmpty()) return newerWindow
        if (newerWindow.isEmpty()) return olderWindow

        fun sig(b: ChatScreenInspector.ChatMessageBubble): String =
            "${if (b.isIncoming) "I" else "O"}:${normalizeBubble(b.text)}"

        val olderSigs = olderWindow.map(::sig)
        val newerSigs = newerWindow.map(::sig)

        // Find longest suffix of olderWindow that matches prefix of newerWindow
        val maxOverlap = minOf(olderSigs.size, newerSigs.size)
        var overlapCount = 0
        for (k in maxOverlap downTo 1) {
            if (olderSigs.subList(olderSigs.size - k, olderSigs.size) == newerSigs.subList(0, k)) {
                overlapCount = k
                break
            }
        }

        if (overlapCount > 0) {
            return olderWindow + newerWindow.drop(overlapCount)
        }

        // Fallback partial dedup: drop bubbles from olderWindow whose exact signature already sits in top half of newerWindow
        val newerTopSet = newerSigs.take(minOf(5, newerSigs.size)).toHashSet()
        val filteredOlder = olderWindow.filter { sig(it) !in newerTopSet }
        return filteredOlder + newerWindow
    }

    fun mergeWindowsList(
        windowsTopToBottom: List<List<ChatScreenInspector.ChatMessageBubble>>,
        maxMessages: Int = 24
    ): List<ChatScreenInspector.ChatMessageBubble> {
        var acc: List<ChatScreenInspector.ChatMessageBubble> = emptyList()
        for (w in windowsTopToBottom) {
            acc = mergeThreadWindows(acc, w)
        }
        return if (acc.size > maxMessages) acc.takeLast(maxMessages) else acc
    }

    fun toChatTurns(
        bubbles: List<ChatScreenInspector.ChatMessageBubble>,
        maxTurns: Int = 14
    ): List<GeminiCommandInterpreter.ChatTurn> {
        return bubbles
            .filter { it.text.isNotBlank() }
            .takeLast(maxTurns)
            .map { b ->
                GeminiCommandInterpreter.ChatTurn(
                    isUser = b.isIncoming,
                    text = b.text.trim()
                )
            }
    }

    /**
     * Scroll up & down only when opening/switching a thread, after a long gap, or when a sudden
     * burst of unseen messages pushes previous context off-screen.
     */
    fun shouldReadHistory(
        cached: ThreadDigest?,
        visibleMessages: List<ChatScreenInspector.ChatMessageBubble>,
        nowMs: Long
    ): Boolean {
        if (cached == null || !cached.hasScrolledHistory) return true
        if (nowMs - cached.lastReadAtMs >= GAP_RESCROLL_MS) return true
        val knownSigs = cached.turns.map { normalizeBubble(it.text) }.toHashSet()
        val unseenVisible = visibleMessages.count { normalizeBubble(it.text) !in knownSigs }
        return unseenVisible >= 4
    }

    /**
     * Bounded async scroll-up -> capture -> scroll-back-down sequence via AccessibilityService.
     */
    fun readThreadWithScroll(
        service: AssistantAccessibilityService,
        handler: Handler,
        initialSnap: ChatScreenInspector.ChatScreenSnapshot,
        allowUniversalDetection: Boolean,
        isStillValid: () -> Boolean,
        onComplete: (
            finalBottomSnap: ChatScreenInspector.ChatScreenSnapshot,
            chronologicalBubbles: List<ChatScreenInspector.ChatMessageBubble>
        ) -> Unit,
        onAborted: () -> Unit
    ) {
        val scrollBox = initialSnap.scrollableNode
        val initialPkg = service.foregroundPackage()
        if (scrollBox == null || initialPkg.isEmpty()) {
            onComplete(initialSnap, initialSnap.messages)
            return
        }

        val capturedWindowsBottomToTop = ArrayList<List<ChatScreenInspector.ChatMessageBubble>>()
        capturedWindowsBottomToTop.add(initialSnap.messages)

        var upStepsDone = 0
        val maxUpSteps = 2

        fun isStillInSameChat(curPkg: String): Boolean {
            if (curPkg.isEmpty()) return true
            if (curPkg.contains("inputmethod", true) || curPkg.contains("keyboard", true)) return true
            return curPkg.equals(initialPkg, ignoreCase = true)
        }

        fun finishScrollDown(downStepsRemaining: Int) {
            if (!isStillValid()) {
                onAborted()
                return
            }
            val rawCurPkg = service.foregroundPackage()
            if (!isStillInSameChat(rawCurPkg)) {
                onAborted()
                return
            }
            val effectivePkg = rawCurPkg.takeIf { it.equals(initialPkg, ignoreCase = true) } ?: initialPkg
            if (downStepsRemaining > 0) {
                val nodes = service.captureUiNodes()
                val curSnap = ChatScreenInspector.inspect(
                    packageName = effectivePkg,
                    nodes = nodes,
                    screenWidth = service.screenWidthPx(),
                    screenHeight = service.screenHeightPx(),
                    allowUniversalDetection = allowUniversalDetection
                )
                service.scrollChatDownStep(curSnap.scrollableNode ?: scrollBox)
                handler.postDelayed({ finishScrollDown(downStepsRemaining - 1) }, SCROLL_SETTLE_DOWN_MS)
                return
            }

            // Capture final rested bottom screen
            val finalNodes = service.captureUiNodes()
            val finalSnap = ChatScreenInspector.inspect(
                packageName = effectivePkg,
                nodes = finalNodes,
                screenWidth = service.screenWidthPx(),
                screenHeight = service.screenHeightPx(),
                allowUniversalDetection = allowUniversalDetection
            )
            // Build top-to-bottom list: earliest window first, final bottom snapshot last
            val topToBottom = capturedWindowsBottomToTop.reversed() + listOf(finalSnap.messages)
            val merged = mergeWindowsList(topToBottom, maxMessages = 24)
            onComplete(finalSnap, merged)
        }

        fun performNextUpStep() {
            if (!isStillValid()) {
                onAborted()
                return
            }
            val rawCurPkg = service.foregroundPackage()
            if (!isStillInSameChat(rawCurPkg)) {
                onAborted()
                return
            }
            val effectivePkg = rawCurPkg.takeIf { it.equals(initialPkg, ignoreCase = true) } ?: initialPkg
            if (upStepsDone >= maxUpSteps) {
                finishScrollDown(upStepsDone + 1)
                return
            }

            val nodesBefore = service.captureUiNodes()
            val snapBefore = ChatScreenInspector.inspect(
                packageName = effectivePkg,
                nodes = nodesBefore,
                screenWidth = service.screenWidthPx(),
                screenHeight = service.screenHeightPx(),
                allowUniversalDetection = allowUniversalDetection
            )
            val scrolled = service.scrollChatUpStep(snapBefore.scrollableNode ?: scrollBox)
            if (!scrolled) {
                finishScrollDown(upStepsDone)
                return
            }
            upStepsDone++

            handler.postDelayed({
                if (!isStillValid() || !isStillInSameChat(service.foregroundPackage())) {
                    onAborted()
                    return@postDelayed
                }
                val afterNodes = service.captureUiNodes()
                val afterSnap = ChatScreenInspector.inspect(
                    packageName = initialPkg,
                    nodes = afterNodes,
                    screenWidth = service.screenWidthPx(),
                    screenHeight = service.screenHeightPx(),
                    allowUniversalDetection = allowUniversalDetection
                )
                val prevWindow = capturedWindowsBottomToTop.lastOrNull().orEmpty()
                val prevSet = prevWindow.map { normalizeBubble(it.text) }.toHashSet()
                val addedEarlier = afterSnap.messages.any { normalizeBubble(it.text) !in prevSet }

                if (afterSnap.messages.isNotEmpty() && addedEarlier) {
                    capturedWindowsBottomToTop.add(afterSnap.messages)
                    if (upStepsDone < maxUpSteps) {
                        performNextUpStep()
                    } else {
                        finishScrollDown(upStepsDone + 1)
                    }
                } else {
                    // Reached top or no more older messages loaded; scroll right back down
                    finishScrollDown(upStepsDone + 1)
                }
            }, SCROLL_SETTLE_UP_MS)
        }

        performNextUpStep()
    }
}
