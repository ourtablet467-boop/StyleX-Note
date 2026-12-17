package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.WorkspacePreferences
import com.example.data.local.WorkspaceSettingsState
import com.example.data.remote.configureAppCheck
import com.example.ui.home.StyleXRootApp
import com.example.ui.theme.StyleXTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Step 1: Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val preferences = remember { WorkspacePreferences(applicationContext) }
            val settings by preferences.settingsFlow.collectAsStateWithLifecycle(
                initialValue = WorkspaceSettingsState()
            )
            StyleXTheme(themeMode = settings.themeMode) {
                StyleXRootApp()
            }
        }
    }
}
