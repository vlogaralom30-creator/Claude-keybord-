package com.banglakeys.app

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class AppLanguage(val code: String, val labelEn: String, val labelBn: String) {
    EN("en", "English", "English"),
    BN("bn", "Bangla", "বাংলা");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: EN
    }
}

/**
 * Centralized app UI language manager.
 * Defaults to 100% pure English ("en") and lets users switch cleanly to pure Bangla ("bn").
 */
object AppLocale {
    private val _state = MutableStateFlow(AppLanguage.EN)
    val state: StateFlow<AppLanguage> = _state.asStateFlow()

    val isCurrentBangla: Boolean
        get() = _state.value == AppLanguage.BN

    fun get(ctx: Context): AppLanguage {
        val lang = AppLanguage.fromCode(AssistantPrefs.appLanguageCode(ctx))
        if (_state.value != lang) {
            _state.value = lang
        }
        return lang
    }

    fun refresh(ctx: Context): AppLanguage = get(ctx)

    fun isBangla(ctx: Context): Boolean = get(ctx) == AppLanguage.BN

    fun set(ctx: Context, lang: AppLanguage) {
        AssistantPrefs.setAppLanguageCode(ctx, lang.code)
        _state.value = lang
        Locale.setDefault(Locale(lang.code))
    }

    fun setAndRecreate(activity: Activity?, ctx: Context, lang: AppLanguage) {
        val changed = get(ctx) != lang
        set(ctx, lang)
        if (changed) {
            activity?.recreate()
        }
    }

    fun toggle(ctx: Context): AppLanguage {
        val next = if (isBangla(ctx)) AppLanguage.EN else AppLanguage.BN
        set(ctx, next)
        return next
    }

    fun pick(ctx: Context, en: String, bn: String): String =
        if (isBangla(ctx)) bn else en

    fun pickCurrent(en: String, bn: String): String =
        if (isCurrentBangla) bn else en

    fun wrap(base: Context): Context {
        val lang = get(base)
        return wrapForLanguage(base, lang)
    }

    fun wrapForLanguage(base: Context, lang: AppLanguage): Context {
        val locale = Locale(lang.code)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun string(ctx: Context, @StringRes id: Int): String =
        wrap(ctx).getString(id)
}

@Composable
fun appStr(@StringRes id: Int): String {
    val ctx = LocalContext.current
    val lang by AppLocale.state.collectAsState()
    val localizedCtx = remember(ctx, lang) { AppLocale.wrapForLanguage(ctx, lang) }
    return localizedCtx.getString(id)
}
