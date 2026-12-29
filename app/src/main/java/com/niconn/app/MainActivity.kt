package com.niconn.app

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import java.util.Locale
import com.niconn.service.ThemeMode

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 语言切换（AppCompatDelegate）会重建 Activity；同步镜像给非组合层文案
        AppLanguage.refresh(Locale.getDefault().language)
        val app = application as NiConnApplication
        val cameraService = app.cameraService
        val settings = app.settings
        val savedCameraStore = app.savedCameraStore
        setContent {
            val themeMode by settings.themeMode.collectAsState()
            val darkTheme = when (themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            GraphiteTheme(dark = darkTheme) {
                MainScreen(
                    viewModel = ConnectionViewModel(cameraService, savedCameraStore),
                    settings = settings,
                )
            }
        }
    }
}
