package com.banglakeys.app

/**
 * Multi-step bilingual (Bangla / Banglish / English) Task Planner.
 * Splits numbered or multi-clause spoken instructions into sequential [TaskStep] items
 * and propagates active app context between consecutive steps.
 *
 * Example:
 *  "1. Youtube opan koro 2. search koro doreamon 3. scroll kore dekho 4. konta beshi views sheta play koro"
 *  -> [OpenApp("youtube"), InAppSearch("youtube", "doreamon"), ScrollAndInspect(2, DOWN), PlayMostViewedOnScreen]
 */
object TaskPlanner {

    enum class StepStatus {
        PENDING,
        RUNNING,
        COMPLETED,
        FAILED,
        SKIPPED
    }

    data class TaskStep(
        val index: Int,
        val labelEn: String,
        val labelBn: String,
        val command: Command,
        val status: StepStatus = StepStatus.PENDING,
        val detail: String? = null
    ) {
        fun label(isBangla: Boolean): String = if (isBangla) labelBn else labelEn
    }

    private val NUMBERED_ITEM_REGEX = Regex(
        """(?:^|\s)(?:\(?[0-9০-৯]{1,2}[.)]|step\s+[0-9০-৯]{1,2}[:.\-]?|ধাপ\s+[0-9০-৯]{1,2}[:.\-]?)\s*""",
        RegexOption.IGNORE_CASE
    )

    private val CONNECTOR_SPLIT_REGEX = Regex(
        """(?:\s*(?:,|;|।|\n)\s*|\s+(?:and then|after that|then|next|tarpor|tar pore|erpor|er pore|ebong tarpor|ebong|তারপর|তার পরে|এরপর|এর পরে|এবং তারপর|এবং)\s+)""",
        RegexOption.IGNORE_CASE
    )

    private val CHAIN_BOUNDARY_REGEX = Regex(
        """\b(open|launch|start|kholo|khulo|khol|dhuko)\s+(?:kore|koren|kor|koro|khule|dhuke|করে)\s+(?=(?:search|khujo|khojo|scroll|browse|play|chalao|dekho|type|likho|like|comment|subscribe|সার্চ|স্ক্রল|দেখো))""",
        RegexOption.IGNORE_CASE
    )

    private val SECONDARY_CHAIN_REGEX = Regex(
        """\b(dekho|dekh|dekhen|browse|করো|করে|দেখো)\s+(?=(?:konta|sobcheye|shobcheye|sbcheye|most|highest|play|pick|scroll|তারপর|কোনটা|সবচেয়ে))""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Splits a spoken phrase into clean ordered task clauses when multiple steps are present.
     */
    fun splitIntoClauses(raw: String): List<String> {
        val cleaned = CommandParser.toEnglishDigits(raw)
            .replace('\n', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isEmpty()) return emptyList()

        // 1. Explicit numbered items ("1. ... 2. ... 3. ... 4. ...")
        val matches = NUMBERED_ITEM_REGEX.findAll(cleaned).toList()
        if (matches.size >= 2) {
            val parts = ArrayList<String>(matches.size)
            for (i in matches.indices) {
                val start = matches[i].range.last + 1
                val end = if (i + 1 < matches.size) matches[i + 1].range.first else cleaned.length
                if (start < end) {
                    val seg = cleaned.substring(start, end).trim()
                        .trimStart('.', ')', ':', '-', ' ')
                        .trim()
                    if (seg.isNotEmpty()) parts.add(seg)
                }
            }
            if (parts.size >= 2) return parts
        }

        // 2. Connector split (then / tarpor / erpor / comma / Bangla danda)
        val normalizedSingleLead = cleaned.replaceFirst(NUMBERED_ITEM_REGEX, "").trim()
        val byConnectors = normalizedSingleLead
            .split(CONNECTOR_SPLIT_REGEX)
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        // Keep "open X and search Y" split, but avoid splitting single sentences unnecessarily unless both halves are actions
        if (byConnectors.size >= 2) {
            val validActionParts = byConnectors.count { part ->
                resolveClause(part) != null
            }
            if (validActionParts >= 2) return byConnectors
        }

        // 3. Implicit Banglish/English chaining ("youtube open kore search koro doraemon...")
        val chained = normalizedSingleLead
            .replace(CHAIN_BOUNDARY_REGEX) { mr -> "${mr.groupValues[1]} koro ||| " }
            .replace(SECONDARY_CHAIN_REGEX) { mr -> "${mr.groupValues[1]} ||| " }
            .split("|||")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (chained.size >= 2) return chained

        return listOf(normalizedSingleLead)
    }

    /**
     * Resolves a multi-step voice instruction completely offline when all clauses are understood.
     * Returns null for single commands (so normal Command flow runs) OR when any multi-step clause
     * cannot be resolved locally (allowing Gemini Planner fallback to handle it cleanly).
     */
    fun planLocal(raw: String, activeAppContext: String? = null): List<TaskStep>? {
        val afterWake = SmartCommandResolver.splitWakeSmart(raw).second.trim()
        if (afterWake.isEmpty()) return null

        val clauses = splitIntoClauses(afterWake)
        if (clauses.size < 2) return null

        val steps = ArrayList<TaskStep>(clauses.size)
        var currentApp: String? = activeAppContext

        for ((index, clause) in clauses.withIndex()) {
            val rawCmd = resolveClause(clause) ?: return null
            val contextualCmd = applyContext(rawCmd, currentApp)
            currentApp = nextAppContext(contextualCmd, currentApp)

            steps.add(
                TaskStep(
                    index = index,
                    labelEn = SmartCommandResolver.describe(contextualCmd, isBangla = false),
                    labelBn = SmartCommandResolver.describe(contextualCmd, isBangla = true),
                    command = contextualCmd,
                    status = StepStatus.PENDING
                )
            )
        }

        return steps.takeIf { it.size >= 2 }
    }

    private fun resolveClause(clause: String): Command? {
        val strict = CommandParser.parse(clause)
        if (strict != null && !(strict is Command.OpenApp && !AppResolver.isKnownAppName(strict.name))) {
            return strict
        }
        val normalized = SmartCommandResolver.normalizeFuzzyPhrase(clause)
        if (normalized.isNotEmpty()) {
            CommandParser.parse(normalized)?.let { return it }
        }
        return strict
    }

    private fun applyContext(cmd: Command, currentApp: String?): Command {
        if (cmd is Command.InAppSearch && cmd.appKey == null && !currentApp.isNullOrBlank()) {
            return cmd.copy(appKey = currentApp)
        }
        return cmd
    }

    private fun nextAppContext(cmd: Command, currentApp: String?): String? = when (cmd) {
        is Command.OpenApp -> AppFlows.find(cmd.name)?.key ?: cmd.name.lowercase()
        is Command.YoutubeSearch -> "youtube"
        is Command.ChromeNavigate -> "chrome"
        is Command.InAppSearch -> cmd.appKey ?: currentApp
        is Command.AppChat -> cmd.appName ?: currentApp
        is Command.AppCall -> cmd.appName
        is Command.AppMessage -> cmd.appName
        Command.Home, Command.CloseApp, Command.CloseAllApps -> null
        else -> currentApp
    }
}
