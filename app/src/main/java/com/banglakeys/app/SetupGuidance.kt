package com.banglakeys.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings

/**
 * নতুন ব্যবহারকারী কোনো ফিচার (Secret, Voice, Assistant, Translate, Theme) চাপলে
 * প্রয়োজনীয় সেটিংস বা পারমিশন না থাকলে কী করতে হবে তা স্পষ্টভাবে দেখানোর গাইড।
 */
object SetupGuidance {

    enum class GuideAction {
        OPEN_SECRET_SETTINGS,
        OPEN_ASSISTANT_SETUP,
        REQUEST_VOICE_PERMISSION,
        OPEN_APP_SETTINGS,
        OPEN_VOICE_SETTINGS,
        OPEN_WIFI_SETTINGS,
        OPEN_IME_SETTINGS,
        EXIT_SECRET_MODE,
        NONE,
    }

    data class SetupGuide(
        val id: String,
        val title: String,
        val steps: String,
        val actionLabel: String? = null,
        val action: GuideAction = GuideAction.NONE,
        val durationMs: Long = GUIDE_AUTO_HIDE_MS,
    )

    const val GUIDE_AUTO_HIDE_MS = 12_000L

    fun secretGuide(ctx: Context): SetupGuide? {
        if (SecretConfig.getContacts(ctx).isNotEmpty()) return null
        val isBn = AppLocale.isBangla(ctx)
        return SetupGuide(
            id = "secret_setup",
            title = if (isBn) "🔐 Secret Message সেটআপ বাকি" else "🔐 Secret Message Setup Needed",
            steps = if (isBn) {
                "১. নিচের 'সেটআপ খুলুন' চেপে Contact নাম ও Passphrase তৈরি করুন।\n" +
                    "২. বন্ধুকে কোড পাঠান, তারপর 🔐 চেপে গোপন মেসেজ লিখুন।"
            } else {
                "1. Tap 'Open Setup' below to add a Contact name and Passphrase.\n" +
                    "2. Share the code with your friend, then tap 🔐 to write secret messages."
            },
            actionLabel = if (isBn) "⚙️ সেটআপ খুলুন" else "⚙️ Open Setup",
            action = GuideAction.OPEN_SECRET_SETTINGS,
        )
    }

    fun assistantGuide(ctx: Context): SetupGuide? {
        if (AssistantSetup.isReady(ctx)) return null
        val isBn = AppLocale.isBangla(ctx)
        val missing = ArrayList<String>()
        if (!AssistantSetup.isAccessibilityOn(ctx)) {
            missing.add(
                if (isBn) "Accessibility-তে EMO Robot চালু করুন"
                else "Enable EMO Robot in Accessibility"
            )
        }
        if (!AssistantSetup.hasMic(ctx)) {
            missing.add(
                if (isBn) "Microphone permission দিন"
                else "Grant Microphone permission"
            )
        }
        val overlayHint = if (!AssistantSetup.canOverlay(ctx)) {
            if (isBn) " (ভাসমান EMO বাবলের জন্য Overlay দিতে পারেন)"
            else " (You can also enable Overlay for the floating EMO bubble)"
        } else ""
        return SetupGuide(
            id = "assistant_setup",
            title = if (isBn) "🤖 EMO সেটআপ বাকি" else "🤖 EMO Setup Needed",
            steps = if (isBn) {
                "যা করতে হবে: ${missing.joinToString(" → ")}।$overlayHint নিচের বোতাম চেপে EMO সেটআপ করুন।"
            } else {
                "Next steps: ${missing.joinToString(" → ")}.$overlayHint Tap below to finish EMO setup."
            },
            actionLabel = if (isBn) "⚙️ EMO সেটআপ খুলুন" else "⚙️ Open EMO Setup",
            action = GuideAction.OPEN_ASSISTANT_SETUP,
        )
    }

    fun voiceUnavailableGuide(isBn: Boolean = AppLocale.isCurrentBangla): SetupGuide = SetupGuide(
        id = "voice_unavailable",
        title = if (isBn) "🎤 Voice Typing পাওয়া যাচ্ছে না" else "🎤 Voice Typing Unavailable",
        steps = if (isBn) {
            "ফোনে Google app বা Speech Services চালু/আপডেট করুন, তারপর আবার 🎤 চাপুন।"
        } else {
            "Enable or update the Google app / Speech Services on your phone, then tap 🎤 again."
        },
        actionLabel = "⚙️ Voice Settings",
        action = GuideAction.OPEN_VOICE_SETTINGS,
    )

    fun voicePermissionGuide(
        permanentlyDenied: Boolean,
        isBn: Boolean = AppLocale.isCurrentBangla,
    ): SetupGuide = if (permanentlyDenied) {
        SetupGuide(
            id = "voice_perm_blocked",
            title = if (isBn) "🎤 মাইক্রোফোন Permission বন্ধ আছে" else "🎤 Microphone Permission Blocked",
            steps = if (isBn) {
                "ভয়েস টাইপিং চালাতে App Info → Permissions → Microphone → Allow করুন।"
            } else {
                "Open App Info → Permissions → Microphone → Allow to use voice typing."
            },
            actionLabel = "⚙️ App Settings",
            action = GuideAction.OPEN_APP_SETTINGS,
        )
    } else {
        SetupGuide(
            id = "voice_perm_needed",
            title = if (isBn) "🎤 মাইক্রোফোন Permission দরকার" else "🎤 Microphone Permission Needed",
            steps = if (isBn) {
                "ভয়েস টাইপিং ব্যবহার করতে নিচের বোতামে চেপে Microphone অনুমতি দিন।"
            } else {
                "Tap the button below to grant Microphone permission for voice typing."
            },
            actionLabel = if (isBn) "🔓 অনুমতি দিন" else "🔓 Grant Permission",
            action = GuideAction.REQUEST_VOICE_PERMISSION,
        )
    }

    fun voiceSecretConflictGuide(isBn: Boolean = AppLocale.isCurrentBangla): SetupGuide = SetupGuide(
        id = "voice_secret_conflict",
        title = if (isBn) "🔒 Secret Mode চালু আছে" else "🔒 Secret Mode Is Active",
        steps = if (isBn) {
            "ভয়েস টাইপিং চালাতে আগে Secret Mode বন্ধ করুন।"
        } else {
            "Turn off Secret Mode before starting voice typing."
        },
        actionLabel = if (isBn) "Secret বন্ধ" else "Exit Secret Mode",
        action = GuideAction.EXIT_SECRET_MODE,
    )

    fun voiceRuntimeErrorGuide(
        errorMessage: String,
        isBn: Boolean = AppLocale.isCurrentBangla,
    ): SetupGuide? = when {
        errorMessage.contains("ইন্টারনেট") ||
            errorMessage.contains("internet", ignoreCase = true) ||
            errorMessage.contains("offline", ignoreCase = true) -> SetupGuide(
            id = "voice_offline",
            title = if (isBn) "📶 ইন্টারনেট দরকার" else "📶 Internet Required",
            steps = if (isBn) {
                "Voice typing চালাতে Wi-Fi বা Mobile Data চালু করে আবার 🎤 চাপুন।"
            } else {
                "Turn on Wi-Fi or Mobile Data for voice typing, then tap 🎤 again."
            },
            actionLabel = if (isBn) "📶 Net Settings" else "📶 Network Settings",
            action = GuideAction.OPEN_WIFI_SETTINGS,
        )
        errorMessage.contains("ডাউনলোড") ||
            errorMessage.contains("ভাষার") ||
            errorMessage.contains("download", ignoreCase = true) ||
            errorMessage.contains("voice model", ignoreCase = true) ||
            errorMessage.contains("language", ignoreCase = true) -> SetupGuide(
            id = "voice_lang_pack",
            title = if (isBn) "🌐 বাংলা Voice প্যাক দরকার" else "🌐 Voice Language Pack Needed",
            steps = if (isBn) {
                "Voice Settings থেকে বাংলা ভাষা ডাউনলোড করুন অথবা ইন্টারনেট চালু রাখুন।"
            } else {
                "Download the speech language pack in Voice Settings or keep internet enabled."
            },
            actionLabel = "⚙️ Voice Settings",
            action = GuideAction.OPEN_VOICE_SETTINGS,
        )
        errorMessage.contains("permission", ignoreCase = true) -> voicePermissionGuide(permanentlyDenied = true, isBn = isBn)
        else -> null
    }

    fun previewVoiceGuide(ctx: Context, imeActive: Boolean): SetupGuide? {
        val isBn = AppLocale.isBangla(ctx)
        if (!VoiceInput(ctx).isAvailable()) return voiceUnavailableGuide(isBn)
        val hasMic = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            val blocked = ctx.getSharedPreferences("bk", Context.MODE_PRIVATE)
                .getBoolean("voice_perm_blocked", false)
            return voicePermissionGuide(blocked, isBn)
        }
        if (!imeActive) {
            return SetupGuide(
                id = "voice_enable_ime",
                title = if (isBn) "⌨️ আগে সিস্টেম কিবোর্ড চালু করুন" else "⌨️ Enable System Keyboard First",
                steps = if (isBn) {
                    "১. নিচের 'Keyboard enable' ও ২. 'EMO Keys Select' করুন। তারপর যেকোনো অ্যাপে 🎤 চেপে কথা বলুন।"
                } else {
                    "1. Tap 'Enable Keyboard' and 2. 'Select EMO Keys' below. Then tap 🎤 in any app to dictate."
                },
                actionLabel = if (isBn) "⚙️ চালু করুন" else "⚙️ Enable Now",
                action = GuideAction.OPEN_IME_SETTINGS,
            )
        }
        return SetupGuide(
            id = "voice_ready_tip",
            title = if (isBn) "🎤 Voice Typing প্রস্তুত" else "🎤 Voice Typing Ready",
            steps = if (isBn) {
                "যেকোনো মেসেজ বা সার্চ বক্সে কিবোর্ড খুলে 🎤 চাপলেই কথা বাংলা/ইংরেজিতে লেখা হবে।"
            } else {
                "Open the keyboard in any chat or search box and tap 🎤 to dictate in Bangla or English."
            },
            actionLabel = null,
            action = GuideAction.NONE,
            durationMs = 8_000L,
        )
    }

    fun translateEmptyGuide(isBn: Boolean = AppLocale.isCurrentBangla): SetupGuide = SetupGuide(
        id = "translate_empty",
        title = if (isBn) "🌐 অনুবাদ ব্যবহারের নিয়ম" else "🌐 How to Use Translation",
        steps = if (isBn) {
            "১. আগে বাংলা বা ইংরেজিতে কিছু লিখুন (অথবা লেখা সিলেক্ট করুন)।\n" +
                "২. এরপর আবার ⇄ চাপলেই সাথে সাথে অনুবাদ হবে।"
        } else {
            "1. Type or select some text in Bangla or English first.\n" +
                "2. Tap ⇄ again to translate it right away."
        },
        actionLabel = null,
        action = GuideAction.NONE,
        durationMs = 10_000L,
    )

    fun translateFailGuide(
        fail: Translator.Outcome.Fail,
        isBn: Boolean = AppLocale.isCurrentBangla,
    ): SetupGuide = when (fail.reason) {
        Translator.Reason.OFFLINE -> SetupGuide(
            id = "translate_offline",
            title = if (isBn) "📶 অনুবাদের জন্য ইন্টারনেট নেই" else "📶 No Internet for Translation",
            steps = if (isBn) {
                "Wi-Fi বা Mobile Data চালু করে আবার ⇄ বাটনে চাপুন।"
            } else {
                "Turn on Wi-Fi or Mobile Data, then tap ⇄ again."
            },
            actionLabel = if (isBn) "📶 Net Settings" else "📶 Network Settings",
            action = GuideAction.OPEN_WIFI_SETTINGS,
        )
        else -> SetupGuide(
            id = "translate_error",
            title = if (isBn) "⚠️ অনুবাদ করা যায়নি" else "⚠️ Translation Failed",
            steps = if (isBn) {
                "${fail.reason.messageBn}। লেখা একটু ছোট করে বা আবার চেষ্টা করুন।"
            } else {
                "${fail.reason.messageEn}. Try shortening the text or retrying."
            },
            actionLabel = null,
            action = GuideAction.NONE,
            durationMs = 9_000L,
        )
    }

    fun openAction(ctx: Context, action: GuideAction, fromService: Boolean = false): Boolean {
        val intent = when (action) {
            GuideAction.OPEN_SECRET_SETTINGS -> Intent(ctx, SecretComposeActivity::class.java)
            GuideAction.OPEN_ASSISTANT_SETUP -> Intent(ctx, AssistantActivity::class.java)
            GuideAction.REQUEST_VOICE_PERMISSION -> Intent(ctx, VoicePermissionActivity::class.java)
            GuideAction.OPEN_APP_SETTINGS -> Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${ctx.packageName}")
            )
            GuideAction.OPEN_VOICE_SETTINGS -> Intent("com.android.settings.VOICE_INPUT_SETTINGS")
            GuideAction.OPEN_WIFI_SETTINGS -> Intent(Settings.ACTION_WIFI_SETTINGS)
            GuideAction.OPEN_IME_SETTINGS -> Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)
            GuideAction.EXIT_SECRET_MODE, GuideAction.NONE -> return false
        }
        if (fromService) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            ctx.startActivity(intent)
            true
        } catch (_: Exception) {
            val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                if (fromService) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                ctx.startActivity(fallback)
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}
