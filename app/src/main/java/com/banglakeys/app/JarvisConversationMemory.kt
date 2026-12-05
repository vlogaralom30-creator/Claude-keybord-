package com.banglakeys.app

/**
 * Rolling multi-turn conversation memory for EMO Jarvis so follow-up commands
 * (e.g., "youtube open koro" -> "ekta old gan chalao" -> "next ta dao")
 * preserve topic, active app, and spoken conversational continuity.
 */
object JarvisConversationMemory {

    data class Turn(
        val userText: String,
        val jarvisReply: String,
        val activeApp: String,
        val actionsSummary: String,
        val timestampMs: Long = System.currentTimeMillis(),
    )

    private const val MAX_TURNS = 8
    private const val STALE_SESSION_MS = 10 * 60_000L // reset conversational thread after 10 min idle
    private val turns = ArrayDeque<Turn>(MAX_TURNS)

    @Synchronized
    fun recordTurn(
        userText: String,
        jarvisReply: String,
        activeApp: String = "",
        actionsSummary: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val last = turns.lastOrNull()
        if (last != null && nowMs - last.timestampMs > STALE_SESSION_MS) {
            turns.clear()
        }
        if (turns.size >= MAX_TURNS) {
            turns.removeFirst()
        }
        turns.addLast(
            Turn(
                userText = userText.trim().take(220),
                jarvisReply = jarvisReply.trim().take(260),
                activeApp = activeApp.trim().take(60),
                actionsSummary = actionsSummary.trim().take(160),
                timestampMs = nowMs,
            )
        )
    }

    @Synchronized
    fun snapshot(nowMs: Long = System.currentTimeMillis()): List<Turn> {
        val last = turns.lastOrNull() ?: return emptyList()
        if (nowMs - last.timestampMs > STALE_SESSION_MS) {
            turns.clear()
            return emptyList()
        }
        return turns.toList()
    }

    @Synchronized
    fun formatForPrompt(nowMs: Long = System.currentTimeMillis()): String {
        val list = snapshot(nowMs)
        if (list.isEmpty()) return "No previous turns in this session."
        return list.joinToString("\n") { t ->
            buildString {
                append("User: ").append(t.userText)
                if (t.activeApp.isNotBlank()) append(" [app=").append(t.activeApp).append(']')
                if (t.actionsSummary.isNotBlank()) append(" -> Actions: ").append(t.actionsSummary)
                append(" -> EMO Jarvis: ").append(t.jarvisReply)
            }
        }
    }

    @Synchronized
    fun clear() {
        turns.clear()
    }
}
