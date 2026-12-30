package com.gongmu.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.gongmu.app.ui.GongmuRoot
import com.gongmu.app.ui.theme.GongmuTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // The app uses a consistent ink-coloured system chrome, matching the brand
        // header and bottom tab bar. System content is laid out below the bars.
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = Color.parseColor("#171816")
        window.navigationBarColor = Color.parseColor("#171816")
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        setContent {
            GongmuTheme {
                GongmuRoot()
            }
        }
    }
}
