package com.example

import android.content.Context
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
import com.banglakeys.app.AppLocale
import com.banglakeys.app.BanglaKeysScreen
import com.banglakeys.app.EmoAppOpenScreen
import com.example.ui.theme.BanglaKeysTheme

class MainActivity : ComponentActivity() {
  override fun attachBaseContext(newBase: Context) {
    super.attachBaseContext(AppLocale.wrap(newBase))
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    AppLocale.refresh(this)
    val appearance = com.banglakeys.app.AppAppearancePrefs.refresh(this)
    if (appearance.syncAppIconWithEmo) {
      com.banglakeys.app.LauncherIconController.syncActiveIcon(this, appearance)
    }
    enableEdgeToEdge()
    setContent {
      BanglaKeysTheme {
        var showOpenScreen by rememberSaveable { mutableStateOf(true) }
        Crossfade(
          targetState = showOpenScreen,
          animationSpec = tween(durationMillis = 320),
          label = "main_open_transition",
        ) { opening ->
          if (opening) {
            EmoAppOpenScreen(onFinished = { showOpenScreen = false })
          } else {
            BanglaKeysScreen()
          }
        }
      }
    }
  }
}
