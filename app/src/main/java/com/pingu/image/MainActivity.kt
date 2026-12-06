package com.pingu.image

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pingu.image.ui.theme.PinguTheme
import com.pingu.image.ui.viewer.ImageViewerScreen
import com.pingu.image.ui.viewer.ImageViewerViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialUri = extractImageUriFromIntent(intent)

        setContent {
            val viewModel: ImageViewerViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()

            PinguTheme(
                themeMode = uiState.themeMode,
                dynamicColor = uiState.isDynamicColorEnabled
            ) {
                ImageViewerScreen(
                    initialUri = initialUri,
                    viewModel = viewModel
                )
            }
        }
    }

    private fun extractImageUriFromIntent(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW, Intent.ACTION_EDIT -> intent.data
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
                }
            }
            else -> null
        }
    }
}
