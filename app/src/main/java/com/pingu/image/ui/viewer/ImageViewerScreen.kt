package com.pingu.image.ui.viewer

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pingu.image.ui.viewer.components.ImageDetailsSheet
import com.pingu.image.ui.viewer.components.ThemeSettingsDialog
import com.pingu.image.ui.viewer.components.ThumbnailStrip
import com.pingu.image.ui.viewer.components.ViewerBottomBar
import com.pingu.image.ui.viewer.components.ViewerTopBar
import com.pingu.image.ui.viewer.components.ZoomableImageContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageViewerScreen(
    initialUri: Uri? = null,
    viewModel: ImageViewerViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()

    // Load initial URI if provided (e.g. opened from intent)
    LaunchedEffect(initialUri) {
        if (initialUri != null) {
            viewModel.selectImage(initialUri)
        }
    }

    // Photo Picker launcher
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.selectImage(uri)
        }
    }

    // Permission launcher for MediaStore recents
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.loadRecentImages()
        }
    }

    // Request storage permission on start
    LaunchedEffect(Unit) {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        permissionLauncher.launch(permission)
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Black
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Central Interactive Zoomable Canvas
            ZoomableImageContainer(
                bitmap = uiState.bitmap,
                isLoading = uiState.isLoading,
                rotationDegrees = uiState.rotationDegrees,
                flipHorizontal = uiState.flipHorizontal,
                flipVertical = uiState.flipVertical,
                onTap = { viewModel.toggleHudVisibility() }
            )

            // Top HUD Bar
            ViewerTopBar(
                visible = uiState.isHudVisible,
                title = uiState.metadata?.fileName ?: "",
                onBackClick = {
                    // Pick new image if back clicked
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onInfoClick = { viewModel.setDetailsSheetVisible(true) },
                onShareClick = {
                    uiState.selectedUri?.let { shareImage(context, it) }
                        ?: Toast.makeText(context, "No image to share", Toast.LENGTH_SHORT).show()
                },
                onThemeClick = { viewModel.setThemeDialogVisible(true) },
                onSlideshowToggle = { viewModel.toggleSlideshow() },
                isSlideshowActive = uiState.isSlideshowActive,
                onSetAsWallpaper = {
                    uiState.selectedUri?.let { setAsWallpaper(context, it) }
                        ?: Toast.makeText(context, "No image selected", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.align(Alignment.TopCenter)
            )

            // Bottom Floating Controls & Thumbnail Strip
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                ThumbnailStrip(
                    visible = uiState.isHudVisible,
                    recentImages = uiState.recentImages,
                    selectedUri = uiState.selectedUri,
                    onImageSelect = { viewModel.selectImage(it) }
                )

                ViewerBottomBar(
                    visible = uiState.isHudVisible,
                    onPickImageClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onRotateLeftClick = { viewModel.rotateLeft() },
                    onRotateRightClick = { viewModel.rotateRight() },
                    onFlipHorizontalClick = { viewModel.flipHorizontal() },
                    onFlipVerticalClick = { viewModel.flipVertical() },
                    onResetClick = { viewModel.resetTransformations() },
                    onInfoClick = { viewModel.setDetailsSheetVisible(true) }
                )
            }

            // EXIF Details Bottom Sheet
            if (uiState.isDetailsSheetVisible) {
                ImageDetailsSheet(
                    metadata = uiState.metadata,
                    sheetState = sheetState,
                    onDismissRequest = { viewModel.setDetailsSheetVisible(false) }
                )
            }

            // Material You Theme Dialog
            if (uiState.isThemeDialogVisible) {
                ThemeSettingsDialog(
                    currentThemeMode = uiState.themeMode,
                    isDynamicColorEnabled = uiState.isDynamicColorEnabled,
                    onThemeModeChange = { viewModel.setThemeMode(it) },
                    onDynamicColorToggle = { viewModel.setDynamicColorEnabled(it) },
                    onDismissRequest = { viewModel.setThemeDialogVisible(false) }
                )
            }
        }
    }
}

private fun shareImage(context: Context, uri: Uri) {
    try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Image via"))
    } catch (e: Exception) {
        Toast.makeText(context, "Could not share image", Toast.LENGTH_SHORT).show()
    }
}

private fun setAsWallpaper(context: Context, uri: Uri) {
    try {
        val intent = Intent(Intent.ACTION_ATTACH_DATA).apply {
            setDataAndType(uri, "image/*")
            putExtra("mimeType", "image/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Set Image As"))
    } catch (e: Exception) {
        Toast.makeText(context, "Could not set wallpaper", Toast.LENGTH_SHORT).show()
    }
}
