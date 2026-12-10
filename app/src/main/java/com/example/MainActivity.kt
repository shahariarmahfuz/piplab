package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.PyCraftIdeScreen
import com.example.ui.theme.PyCraftTheme
import com.example.ui.theme.resolveDarkTheme
import com.example.viewmodel.IdeViewModel

class MainActivity : ComponentActivity() {

    private val ideViewModel: IdeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            val state by ideViewModel.uiState.collectAsStateWithLifecycle()
            val isDark = resolveDarkTheme(state.settings.themeMode)

            LaunchedEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }

            PyCraftTheme(
                themeMode = state.settings.themeMode,
                amoledBlack = state.settings.amoledBlack
            ) {
                PyCraftIdeScreen(viewModel = ideViewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ideViewModel.onAppForegrounded()
    }

    override fun onPause() {
        super.onPause()
        ideViewModel.onAppPaused()
    }

    override fun onStop() {
        super.onStop()
        ideViewModel.onAppBackgrounded()
    }
}
