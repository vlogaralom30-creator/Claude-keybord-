package com.banglakeys.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ui.theme.BanglaKeysTheme

class SettingsActivity : ComponentActivity() {
  override fun attachBaseContext(newBase: Context) {
    super.attachBaseContext(AppLocale.wrap(newBase))
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    AppLocale.refresh(this)
    AppAppearancePrefs.refresh(this)
    enableEdgeToEdge()
    setContent {
      BanglaKeysTheme {
        BanglaKeysScreen()
      }
    }
  }
}
