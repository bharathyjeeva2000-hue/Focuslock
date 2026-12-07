package com.focuslock.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.focuslock.app.data.preferences.AppThemeMode
import com.focuslock.app.ui.navigation.FocusLockNavGraph
import com.focuslock.app.ui.theme.FocusLockTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as FocusLockApplication

        setContent {
            val themeMode by app.preferences.themeModeFlow.collectAsState(initial = AppThemeMode.DARK)
            FocusLockTheme(themeMode = themeMode) {
                FocusLockNavGraph(app = app)
            }
        }
    }
}
