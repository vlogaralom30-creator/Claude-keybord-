package com.example

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.emokeys.app.AppLocale
import com.emokeys.app.BanglaKeysScreen
import com.emokeys.app.EmoAppOpenScreen
import com.emokeys.app.MainAppTab
import com.example.ui.theme.BanglaKeysTheme

class MainActivity : ComponentActivity() {
  override fun attachBaseContext(newBase: Context) {
    super.attachBaseContext(AppLocale.wrap(newBase))
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    AppLocale.refresh(this)
    if (com.emokeys.app.ThemeStore.ensureVictory16DecDefaultApplied(this)) {
      com.emokeys.app.robot.EmoBrainHub.triggerVictoryCheer(
        isBn = AppLocale.isBangla(this),
        playChime = false,
      )
    }
    com.emokeys.app.AppAppearancePrefs.refresh(this)
    enableEdgeToEdge()
    val requestedTab = parseTab(intent)
    val openUpdates = intent?.getBooleanExtra(EXTRA_OPEN_UPDATES, false) == true
    val openAiThemeStudio = intent?.getBooleanExtra(EXTRA_OPEN_AI_THEME_STUDIO, false) == true
    setContent {
      BanglaKeysTheme {
        var showOpenScreen by rememberSaveable {
          mutableStateOf(requestedTab == null && !openUpdates && !openAiThemeStudio)
        }
        Crossfade(
          targetState = showOpenScreen,
          animationSpec = tween(durationMillis = 320),
          label = "main_open_transition",
        ) { opening ->
          if (opening) {
            EmoAppOpenScreen(onFinished = { showOpenScreen = false })
          } else {
            BanglaKeysScreen(
              initialTab = requestedTab ?: MainAppTab.HOME,
              openUpdates = openUpdates,
              openAiThemeStudio = openAiThemeStudio,
            )
          }
        }
      }
    }
  }

  private fun parseTab(intent: Intent?): MainAppTab? = when (intent?.getStringExtra(EXTRA_OPEN_TAB)) {
    TAB_THEMES -> MainAppTab.THEMES
    TAB_SIZE -> MainAppTab.SIZE
    TAB_OTHERS -> MainAppTab.OTHERS
    TAB_HOME -> MainAppTab.HOME
    else -> null
  }

  companion object {
    const val EXTRA_OPEN_TAB = "extra_open_tab"
    const val EXTRA_OPEN_UPDATES = "extra_open_updates"
    const val EXTRA_OPEN_AI_THEME_STUDIO = "extra_open_ai_theme_studio"
    const val TAB_HOME = "HOME"
    const val TAB_THEMES = "THEMES"
    const val TAB_SIZE = "SIZE"
    const val TAB_OTHERS = "OTHERS"
  }
}
