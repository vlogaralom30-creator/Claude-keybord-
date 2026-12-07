package com.banglakeys.app

/**
 * Multi-turn conversational memory for EMO Jarvis.
 *
 * Separates ephemeral session context (recent turns, rolling summary of older turns, and active
 * task state) from persistent SharedPreferences (`AssistantPrefs`) so sensitive transient targets
 * or drafts never leak permanently to disk while supporting long continuous conversations and
 * interruption recovery.
 */
object JarvisConversationMemory {

    data class Turn(
        val userText: String,
        val jarvisReply: String,
        val activeApp: String,
        val actionsSummary: String,
        val timestampMs: Long = System.currentTimeMillis(),
        val wasInterrupted: Boolean = false,
    )

    data class ActiveTaskContext(
        val activeApp: String = "",
        val goalSummary: String = "",
        val targetContact: String = "",
        val draftText: String = "",
        val currentStepLabel: String = "",
        val pendingConfirmationQuestion: String = "",
        val awaitingClarification: String = "",
        val isExecuting: Boolean = false,
        val updatedAtMs: Long = 0L,
    )

    private const val MAX_ACTIVE_TURNS = 8
    private const val MAX_SUMMARY_CHARS = 720
    private const val STALE_SESSION_MS = 10 * 60_000L

    private val turns = ArrayDeque<Turn>(MAX_ACTIVE_TURNS)
    private var rollingSummary: String = ""
    private var activeTask: ActiveTaskContext = ActiveTaskContext()
    private var lastActivityMs: Long = 0L

    @Synchronized
    private fun expireIfStale(nowMs: Long) {
        if (lastActivityMs > 0L && nowMs - lastActivityMs > STALE_SESSION_MS) {
            turns.clear()
            rollingSummary = ""
            activeTask = ActiveTaskContext()
            lastActivityMs = 0L
        }
    }

    @Synchronized
    fun recordTurn(
        userText: String,
        jarvisReply: String,
        activeApp: String = "",
        actionsSummary: String = "",
        nowMs: Long = System.currentTimeMillis(),
        wasInterrupted: Boolean = false,
    ) {
        expireIfStale(nowMs)
        if (turns.size >= MAX_ACTIVE_TURNS) {
            val evicted = turns.removeFirst()
            appendToRollingSummary(evicted)
        }
        turns.addLast(
            Turn(
                userText = userText.trim().take(240),
                jarvisReply = jarvisReply.trim().take(280),
                activeApp = activeApp.trim().take(60),
                actionsSummary = actionsSummary.trim().take(180),
                timestampMs = nowMs,
                wasInterrupted = wasInterrupted,
            )
        )
        lastActivityMs = nowMs
    }

    private fun appendToRollingSummary(evicted: Turn) {
        val snippet = buildString {
            append(evicted.userText.take(65))
            if (evicted.activeApp.isNotBlank()) append(" [").append(evicted.activeApp).append(']')
            if (evicted.actionsSummary.isNotBlank()) append(" -> ").append(evicted.actionsSummary.take(65))
        }.trim()
        if (snippet.isEmpty()) return
        val combined = if (rollingSummary.isBlank()) snippet else "$rollingSummary | $snippet"
        rollingSummary = if (combined.length > MAX_SUMMARY_CHARS) {
            "…" + combined.takeLast(MAX_SUMMARY_CHARS - 1)
        } else {
            combined
        }
    }

    @Synchronized
    fun markLastTurnInterrupted(
        spokenPortion: String,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        expireIfStale(nowMs)
        val last = turns.lastOrNull() ?: return
        turns[turns.lastIndex] = last.copy(
            jarvisReply = if (spokenPortion.isNotBlank()) {
                "${spokenPortion.take(220)} [interrupted by user]"
            } else {
                "${last.jarvisReply.take(200)} [interrupted by user]"
            },
            wasInterrupted = true
        )
        lastActivityMs = nowMs
    }

    @Synchronized
    fun updateActiveTask(
        activeApp: String = activeTask.activeApp,
        goalSummary: String = activeTask.goalSummary,
        targetContact: String = activeTask.targetContact,
        draftText: String = activeTask.draftText,
        currentStepLabel: String = activeTask.currentStepLabel,
        pendingConfirmationQuestion: String = activeTask.pendingConfirmationQuestion,
        awaitingClarification: String = activeTask.awaitingClarification,
        isExecuting: Boolean = activeTask.isExecuting,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        expireIfStale(nowMs)
        activeTask = ActiveTaskContext(
            activeApp = activeApp.trim().take(60),
            goalSummary = goalSummary.trim().take(140),
            targetContact = targetContact.trim().take(80),
            draftText = draftText.trim().take(180),
            currentStepLabel = currentStepLabel.trim().take(120),
            pendingConfirmationQuestion = pendingConfirmationQuestion.trim().take(160),
            awaitingClarification = awaitingClarification.trim().take(160),
            isExecuting = isExecuting,
            updatedAtMs = nowMs,
        )
        lastActivityMs = nowMs
    }

    @Synchronized
    fun clearActiveTask(preserveApp: Boolean = false) {
        val keptApp = if (preserveApp) activeTask.activeApp else ""
        activeTask = ActiveTaskContext(activeApp = keptApp, updatedAtMs = lastActivityMs)
    }

    @Synchronized
    fun activeTaskSnapshot(nowMs: Long = System.currentTimeMillis()): ActiveTaskContext {
        expireIfStale(nowMs)
        return activeTask
    }

    @Synchronized
    fun rollingSummaryText(nowMs: Long = System.currentTimeMillis()): String {
        expireIfStale(nowMs)
        return rollingSummary
    }

    @Synchronized
    fun snapshot(nowMs: Long = System.currentTimeMillis()): List<Turn> {
        expireIfStale(nowMs)
        return turns.toList()
    }

    @Synchronized
    fun formatForPrompt(nowMs: Long = System.currentTimeMillis()): String {
        expireIfStale(nowMs)
        val hasTurns = turns.isNotEmpty()
        val hasSummary = rollingSummary.isNotBlank()
        val task = activeTask
        val hasTask = task.goalSummary.isNotBlank() || task.targetContact.isNotBlank() ||
            task.awaitingClarification.isNotBlank() || task.isExecuting

        if (!hasTurns && !hasSummary && !hasTask) {
            return "No previous turns in this session."
        }

        return buildString {
            if (hasSummary) {
                append("Earlier Context Summary: ").append(rollingSummary).append('\n')
            }
            if (hasTask) {
                append("Active Task State: ")
                if (task.activeApp.isNotBlank()) append("app=").append(task.activeApp).append("; ")
                if (task.goalSummary.isNotBlank()) append("goal=").append(task.goalSummary).append("; ")
                if (task.targetContact.isNotBlank()) append("contact=").append(task.targetContact).append("; ")
                if (task.draftText.isNotBlank()) append("draft=\"").append(task.draftText).append("\"; ")
                if (task.currentStepLabel.isNotBlank()) append("step=").append(task.currentStepLabel).append("; ")
                if (task.pendingConfirmationQuestion.isNotBlank()) {
                    append("awaiting_confirmation=\"").append(task.pendingConfirmationQuestion).append("\"; ")
                }
                if (task.awaitingClarification.isNotBlank()) {
                    append("awaiting_clarification=\"").append(task.awaitingClarification).append("\"; ")
                }
                append("executing=").append(task.isExecuting).append('\n')
            }
            if (hasTurns) {
                append(
                    turns.joinToString("\n") { t ->
                        buildString {
                            append("User: ").append(t.userText)
                            if (t.activeApp.isNotBlank()) append(" [app=").append(t.activeApp).append(']')
                            if (t.actionsSummary.isNotBlank()) append(" -> Actions: ").append(t.actionsSummary)
                            append(" -> EMO Jarvis: ").append(t.jarvisReply)
                        }
                    }
                )
            }
        }.trim()
    }

    @Synchronized
    fun clear() {
        turns.clear()
        rollingSummary = ""
        activeTask = ActiveTaskContext()
        lastActivityMs = 0L
    }
}
