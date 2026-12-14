package com.pingu.image.ui.viewer

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pingu.image.ui.viewer.components.ImageCompressDialog
import com.pingu.image.ui.viewer.components.ImageDetailsSheet
import com.pingu.image.ui.viewer.components.LassoCropOverlay
import com.pingu.image.ui.viewer.components.PrivacyMarkupOverlay
import com.pingu.image.ui.viewer.components.ShapeCropOverlay
import com.pingu.image.ui.viewer.components.ThemeSettingsDialog
import com.pingu.image.ui.viewer.components.ThumbnailStrip
import com.pingu.image.ui.viewer.components.ToolsMenuSheet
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

    var isLongPressComparing by remember { mutableStateOf(false) }
    var isHoldCompareButtonPressed by remember { mutableStateOf(false) }

    // Handle Toast notifications
    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearToastMessage()
        }
    }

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

    // Safely check and request storage permission on start
    LaunchedEffect(Unit) {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val isGranted = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        if (isGranted) {
            viewModel.loadRecentImages()
        } else {
            permissionLauncher.launch(permission)
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val toolsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditOverlayActive =
        uiState.isShapeCropActive || uiState.isLassoCropActive || uiState.isMarkupActive
    val isShowingOriginal =
        (isLongPressComparing || isHoldCompareButtonPressed) && uiState.canUndo && uiState.originalBitmap != null

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Black,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { _ ->
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            // Central Interactive Zoomable Canvas or Active Edit Overlay
            if (uiState.isShapeCropActive && uiState.bitmap != null) {
                ShapeCropOverlay(
                    bitmap = uiState.bitmap!!,
                    onCropApplied = { croppedBmp ->
                        viewModel.applyNewBitmap(croppedBmp, "Shape Crop Applied")
                    },
                    onCancel = { viewModel.setShapeCropActive(false) }
                )
            } else if (uiState.isLassoCropActive && uiState.bitmap != null) {
                LassoCropOverlay(
                    bitmap = uiState.bitmap!!,
                    onCropApplied = { croppedBmp ->
                        viewModel.applyNewBitmap(croppedBmp, "Lasso Crop Applied")
                    },
                    onCancel = { viewModel.setLassoCropActive(false) }
                )
            } else if (uiState.isMarkupActive && uiState.bitmap != null) {
                PrivacyMarkupOverlay(
                    bitmap = uiState.bitmap!!,
                    onMarkupApplied = { markedBmp ->
                        viewModel.applyNewBitmap(markedBmp, "Markup Applied")
                    },
                    onCancel = { viewModel.setMarkupActive(false) }
                )
            } else {
                ZoomableImageContainer(
                    bitmap = uiState.bitmap,
                    isLoading = uiState.isLoading,
                    rotationDegrees = uiState.rotationDegrees,
                    flipHorizontal = uiState.flipHorizontal,
                    flipVertical = uiState.flipVertical,
                    onTap = { viewModel.toggleHudVisibility() },
                    compareBitmap = if (uiState.canUndo) uiState.originalBitmap else null,
                    forceShowOriginal = isHoldCompareButtonPressed,
                    onComparingChange = { isLongPressComparing = it }
                )
            }

            // ORIGINAL indicator badge while holding to compare
            if (isShowingOriginal && !isEditOverlayActive) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 68.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shadowElevation = 4.dp
                ) {
                    Text(
                        text = "ORIGINAL",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            // Top Floating Pill Bar
            ViewerTopBar(
                visible = uiState.isHudVisible && !isEditOverlayActive,
                title = uiState.metadata?.fileName ?: "",
                onBackClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onThemeClick = { viewModel.setThemeDialogVisible(true) },
                onSlideshowToggle = { viewModel.toggleSlideshow() },
                isSlideshowActive = uiState.isSlideshowActive,
                onSetAsWallpaper = {
                    uiState.selectedUri?.let { setAsWallpaper(context, it) }
                        ?: Toast.makeText(context, "No image selected", Toast.LENGTH_SHORT).show()
                },
                onPickImageClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier.align(Alignment.TopCenter)
            )

            // Bottom Floating Controls & Real Thumbnail Strip
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Floating Compare & Undo/Redo Pill Bar when Compare mode is active
                if (uiState.isCompareModeActive && (uiState.canUndo || uiState.canRedo) && !isEditOverlayActive) {
                    Surface(
                        modifier = Modifier.padding(bottom = 8.dp),
                        shape = RoundedCornerShape(24.dp),
                        color = Color.Black.copy(alpha = 0.80f),
                        contentColor = Color.White,
                        shadowElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = { viewModel.undo() },
                                enabled = uiState.canUndo
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = "Undo",
                                    tint = if (uiState.canUndo) Color.White else Color.White.copy(alpha = 0.35f)
                                )
                            }

                            IconButton(
                                onClick = { viewModel.redo() },
                                enabled = uiState.canRedo
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Redo,
                                    contentDescription = "Redo",
                                    tint = if (uiState.canRedo) Color.White else Color.White.copy(alpha = 0.35f)
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (isHoldCompareButtonPressed) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.White.copy(alpha = 0.14f)
                                },
                                contentColor = if (isHoldCompareButtonPressed) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    Color.White
                                },
                                modifier = Modifier.pointerInput(Unit) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        down.consume()
                                        isHoldCompareButtonPressed = true
                                        try {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                if (event.changes.none { it.pressed }) break
                                            }
                                        } finally {
                                            isHoldCompareButtonPressed = false
                                        }
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Compare,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isHoldCompareButtonPressed) "Original" else "Hold to Compare",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    isHoldCompareButtonPressed = false
                                    viewModel.setCompareModeActive(false)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close Compare",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }

                ThumbnailStrip(
                    visible = uiState.isHudVisible && !isEditOverlayActive,
                    recentImages = uiState.recentImages,
                    selectedUri = uiState.selectedUri,
                    onImageSelect = { viewModel.selectImage(it) }
                )

                ViewerBottomBar(
                    visible = uiState.isHudVisible && !isEditOverlayActive,
                    onToolsClick = { viewModel.setToolsSheetVisible(true) },
                    onRotateLeftClick = { viewModel.rotateLeft() },
                    onRotateRightClick = { viewModel.rotateRight() },
                    onFlipHorizontalClick = { viewModel.flipHorizontal() },
                    onFlipVerticalClick = { viewModel.flipVertical() },
                    onResetClick = { viewModel.resetTransformations() },
                    onShapeCropClick = { viewModel.setShapeCropActive(true) }
                )
            }

            // Snapseed-style TOOLS Grid Sheet
            if (uiState.isToolsSheetVisible) {
                ToolsMenuSheet(
                    sheetState = toolsSheetState,
                    canUndo = uiState.canUndo,
                    canRedo = uiState.canRedo,
                    onCompressClick = { viewModel.setCompressDialogVisible(true) },
                    onShapeCropClick = { viewModel.setShapeCropActive(true) },
                    onLassoCropClick = { viewModel.setLassoCropActive(true) },
                    onMarkupClick = { viewModel.setMarkupActive(true) },
                    onUndoClick = { viewModel.undo() },
                    onRedoClick = { viewModel.redo() },
                    onCompareClick = { viewModel.setCompareModeActive(true) },
                    onRotateClick = { viewModel.rotateRight() },
                    onInfoClick = { viewModel.setDetailsSheetVisible(true) },
                    onShareClick = {
                        uiState.selectedUri?.let { shareImage(context, it) }
                    },
                    onSaveClick = {
                        uiState.bitmap?.let { viewModel.saveBitmapToGallery(it) }
                    },
                    onWallpaperClick = {
                        uiState.selectedUri?.let { setAsWallpaper(context, it) }
                    },
                    onDismissRequest = { viewModel.setToolsSheetVisible(false) }
                )
            }

            // Image Compression Dialog
            if (uiState.isCompressDialogVisible && uiState.bitmap != null) {
                ImageCompressDialog(
                    bitmap = uiState.bitmap,
                    originalSizeBytes = uiState.metadata?.fileSizeBytes ?: 0L,
                    onApplyCompressed = { newBmp, _ ->
                        viewModel.applyNewBitmap(newBmp, "Compressed Image Applied")
                    },
                    onSaveToGallery = { newBmp, _ ->
                        viewModel.saveBitmapToGallery(newBmp)
                    },
                    onDismissRequest = { viewModel.setCompressDialogVisible(false) }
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
    } catch (_: Throwable) {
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
    } catch (_: Throwable) {
        Toast.makeText(context, "Could not set wallpaper", Toast.LENGTH_SHORT).show()
    }
}
