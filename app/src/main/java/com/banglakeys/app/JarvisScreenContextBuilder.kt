package com.banglakeys.app

import android.content.Context
import android.content.pm.PackageManager
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Captures a compact, privacy-conscious snapshot of the current foreground screen
 * so EMO Jarvis understands what app/page the user is currently looking at and
 * which items can be tapped, scrolled, typed into, or read aloud.
 */
object JarvisScreenContextBuilder {

    data class ScreenSnapshot(
        val packageName: String = "",
        val appLabel: String = "",
        val hasEditableInput: Boolean = false,
        val chatPartner: String = "",
        val visibleItems: List<String> = emptyList(),
    ) {
        val isEmpty: Boolean get() = packageName.isBlank() && visibleItems.isEmpty()

        fun toPromptSummary(): String {
            if (isEmpty) return "No live screen info available."
            return buildString {
                if (appLabel.isNotBlank() || packageName.isNotBlank()) {
                    append("Foreground app: ")
                    append(appLabel.ifBlank { packageName })
                    if (packageName.isNotBlank() && appLabel != packageName) {
                        append(" (").append(packageName).append(')')
                    }
                    append('\n')
                }
                if (chatPartner.isNotBlank()) {
                    append("Active chat/header: ").append(chatPartner).append('\n')
                }
                append("Editable input visible: ").append(hasEditableInput).append('\n')
                if (visibleItems.isNotEmpty()) {
                    append("Visible screen elements:\n")
                    visibleItems.forEachIndexed { idx, line ->
                        append(idx + 1).append(". ").append(line).append('\n')
                    }
                }
            }.trim()
        }

        fun toReadAloudSummary(style: JarvisVoiceStyle): String {
            val app = appLabel.ifBlank { packageName.substringAfterLast('.').ifBlank { "this screen" } }
            val topItems = visibleItems
                .filter { !it.startsWith("[Input]") }
                .map { it.removePrefix("[Btn]").trim() }
                .filter { it.length >= 2 }
                .distinct()
                .take(4)

            return when (style) {
                JarvisVoiceStyle.BANGLA_BOSS -> if (topItems.isEmpty()) {
                    "বস, এখন স্ক্রিনে $app খোলা আছে, তবে পড়ার মতো স্পষ্ট লেখা দেখা যাচ্ছে না।"
                } else {
                    "বস, এখন $app খোলা আছে। স্ক্রিনে দেখা যাচ্ছে: ${topItems.joinToString(", ")}।"
                }
                JarvisVoiceStyle.BANGLISH_BOSS -> if (topItems.isEmpty()) {
                    "Boss, ekhon screen-e $app khola ache, tobe porar moto lekha khuje paoa jacche na."
                } else {
                    "Boss, ekhon $app khola ache. Screen-e dekha jacche: ${topItems.joinToString(", ")}."
                }
                JarvisVoiceStyle.ENGLISH_JARVIS -> if (topItems.isEmpty()) {
                    "Boss, $app is open on screen right now, though I don't see readable items."
                } else {
                    "Boss, you are looking at $app. On screen I can see: ${topItems.joinToString(", ")}."
                }
            }
        }
    }

    fun captureFromService(
        service: AssistantAccessibilityService? = AssistantAccessibilityService.instance,
        context: Context? = service,
    ): ScreenSnapshot {
        val a11y = service ?: return ScreenSnapshot()
        val root: AccessibilityNodeInfo = a11y.rootInActiveWindow ?: return ScreenSnapshot()
        val nodes = ScreenInspector.capture(root)
        val pkg = a11y.foregroundPackage().ifBlank {
            nodes.firstOrNull { it.packageName.isNotBlank() }?.packageName.orEmpty()
        }
        val appLabel = resolveAppLabel(context ?: a11y, pkg)
        return buildFromNodes(pkg = pkg, appLabel = appLabel, nodes = nodes)
    }

    /** Pure node-list builder (fully Robolectric/unit-testable without a live Window). */
    fun buildFromNodes(
        pkg: String,
        appLabel: String,
        nodes: List<ScreenInspector.UiNodeInfo>,
        maxItems: Int = 16,
    ): ScreenSnapshot {
        val visible = nodes.filter { it.isVisible && it.isEnabled }
        val hasEditable = visible.any {
            it.isEditable || it.className.contains("EditText", ignoreCase = true)
        }

        // Heuristic header / chat partner near top 15% of screen
        val chatHeader = visible
            .filter {
                !it.isEditable &&
                    it.top in 40..320 &&
                    it.text.trim().length in 2..42 &&
                    !it.text.contains("search", ignoreCase = true)
            }
            .minByOrNull { it.top }
            ?.text
            ?.trim()
            .orEmpty()

        val byId = nodes.associateBy { it.id }
        val items = ArrayList<String>(maxItems)
        val seen = HashSet<String>()

        for (n in visible) {
            if (items.size >= maxItems) break
            val rawLabel = when {
                n.text.isNotBlank() -> n.text.trim()
                n.contentDescription.isNotBlank() -> n.contentDescription.trim()
                n.isEditable && n.hintText.isNotBlank() -> "[Input] ${n.hintText.trim()}"
                else -> ""
            }
            if (rawLabel.length < 2) continue
            val clean = rawLabel.replace('\n', ' ').replace(Regex("""\s+"""), " ").take(90)
            val key = clean.lowercase()
            if (!seen.add(key)) continue

            val tagged = when {
                n.isEditable -> if (clean.startsWith("[Input]")) clean else "[Input] $clean"
                n.isClickable || ScreenInspector.hasClickableAncestor(n, byId) -> "[Btn] $clean"
                else -> clean
            }
            items.add(tagged)
        }

        return ScreenSnapshot(
            packageName = pkg,
            appLabel = appLabel,
            hasEditableInput = hasEditable,
            chatPartner = chatHeader,
            visibleItems = items,
        )
    }

    fun resolveAppLabel(ctx: Context?, pkg: String): String {
        if (pkg.isBlank()) return ""
        val known = when (pkg) {
            "com.google.android.youtube" -> "YouTube"
            "com.android.chrome" -> "Chrome"
            "com.whatsapp" -> "WhatsApp"
            "com.whatsapp.w4b" -> "WhatsApp Business"
            "com.facebook.orca" -> "Messenger"
            "com.facebook.katana" -> "Facebook"
            "com.instagram.android" -> "Instagram"
            "org.telegram.messenger" -> "Telegram"
            "com.android.settings" -> "Settings"
            else -> null
        }
        if (known != null) return known
        if (ctx == null) return pkg.substringAfterLast('.')
        return try {
            val pm = ctx.packageManager
            val info = pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
            pm.getApplicationLabel(info).toString()
        } catch (_: Throwable) {
            try {
                @Suppress("DEPRECATION")
                val info = ctx.packageManager.getApplicationInfo(pkg, 0)
                ctx.packageManager.getApplicationLabel(info).toString()
            } catch (_: Throwable) {
                pkg.substringAfterLast('.')
            }
        }
    }
}
