package com.pingu.image.ui.viewer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pingu.image.ui.viewer.components.AlbumsSheet
import com.pingu.image.ui.viewer.components.ColorAdjustOverlay
import com.pingu.image.ui.viewer.components.CompareControlBar
import com.pingu.image.ui.viewer.components.FilterOverlay
import com.pingu.image.ui.viewer.components.FloatingActionPillButton
import com.pingu.image.ui.viewer.components.GallerySortDialog
import com.pingu.image.ui.viewer.components.ImageCompressDialog
import com.pingu.image.ui.viewer.components.ImageDetailsSheet
import com.pingu.image.ui.viewer.components.LassoCropOverlay
import com.pingu.image.ui.viewer.components.OverlayBannerPill
import com.pingu.image.ui.viewer.components.PrivacyMarkupOverlay
import com.pingu.image.ui.viewer.components.SaveOptionsSheet
import com.pingu.image.ui.viewer.components.ShapeCropOverlay
import com.pingu.image.ui.viewer.components.SlideshowSettingsDialog
import com.pingu.image.ui.viewer.components.ThemeSettingsDialog
import com.pingu.image.ui.viewer.components.ThumbnailStrip
import com.pingu.image.ui.viewer.components.ToolsMenuSheet
import com.pingu.image.ui.viewer.components.ViewerBottomBar
import com.pingu.image.ui.viewer.components.ViewerTopBar
import com.pingu.image.ui.viewer.components.ZoomableImageContainer
import kotlinx.coroutines.launch
import kotlin.math.abs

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
    var isPreparingImageAction by remember { mutableStateOf(false) }
    val imageActionScope = rememberCoroutineScope()

    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearToastMessage()
        }
    }

    LaunchedEffect(initialUri) {
        if (initialUri != null) {
            viewModel.selectImage(initialUri)
        }
    }

    val launchEditedImageAction: (String, String, String) -> Unit = { action, chooserTitle, errorMessage ->
        if (!isPreparingImageAction) {
            if (uiState.bitmap == null) {
                Toast.makeText(context, "No image selected", Toast.LENGTH_SHORT).show()
            } else {
                isPreparingImageAction = true
                imageActionScope.launch {
                    try {
                        val exportedImage = viewModel.prepareImageForExternalUse()
                        if (exportedImage == null) {
                            Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
                        } else {
                            launchImageAction(
                                context = context,
                                uri = exportedImage.uri,
                                mimeType = exportedImage.mimeType,
                                action = action,
                                chooserTitle = chooserTitle,
                                errorMessage = errorMessage
                            )
                        }
                    } finally {
                        isPreparingImageAction = false
                    }
                }
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.selectImage(uri)
    }

    val openPhotoPicker: () -> Unit = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val requestDeleteImage = rememberImageDeleteRequester(
        context = context,
        onDeleted = viewModel::onImageDeleted
    )

    val requestOverwriteImage = rememberImageOverwriteRequester(
        onRequestOverwrite = viewModel::overwriteCurrentImage,
        onError = { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    )

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) viewModel.loadRecentImages()
    }

    LaunchedEffect(Unit) {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
            viewModel.loadRecentImages()
        } else {
            permissionLauncher.launch(permission)
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val toolsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val albumsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val saveOptionsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditOverlayActive =
        uiState.isShapeCropActive ||
            uiState.isLassoCropActive ||
            uiState.isMarkupActive ||
            uiState.isColorAdjustActive ||
            uiState.isFilterActive
    val isShowingOriginal =
        (isLongPressComparing || isHoldCompareButtonPressed) && uiState.canUndo && uiState.originalBitmap != null

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Black,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            ViewerCanvasContent(
                uiState = uiState,
                viewModel = viewModel,
                isLongPressComparing = isLongPressComparing,
                isHoldCompareButtonPressed = isHoldCompareButtonPressed,
                onComparingChange = { isLongPressComparing = it }
            )

            val bannerTopPadding = if (uiState.hasUnsavedChanges) 118.dp else 68.dp
            if (isShowingOriginal && !isEditOverlayActive) {
                OverlayBannerPill(
                    text = "ORIGINAL",
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = bannerTopPadding)
                )
            } else if (uiState.isSlideshowActive && uiState.isHudVisible && !isEditOverlayActive) {
                OverlayBannerPill(
                    text = "Slideshow • ${uiState.slideshowConfig.intervalSeconds}s • Tap to stop",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = bannerTopPadding)
                        .clickable { viewModel.stopSlideshow() }
                )
            } else if (uiState.selectedAlbumName != null && uiState.isHudVisible && !isEditOverlayActive) {
                OverlayBannerPill(
                    text = "${uiState.selectedAlbumName} • Tap for all",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = bannerTopPadding)
                        .clickable { viewModel.clearAlbumFilter() }
                )
            }

            FloatingActionPillButton(
                visible = uiState.isHudVisible && uiState.hasUnsavedChanges && !isEditOverlayActive,
                icon = Icons.Default.Save,
                label = "Save to Gallery",
                onClick = {
                    uiState.bitmap?.let { viewModel.saveBitmapToGallery(it) }
                },
                onLongClick = { viewModel.setSaveOptionsSheetVisible(true) },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 68.dp, end = 16.dp)
            )

            ViewerTopBar(
                visible = uiState.isHudVisible && !isEditOverlayActive,
                title = uiState.metadata?.fileName ?: "",
                isFavorite = uiState.isCurrentImageFavorite,
                canFavorite = uiState.selectedUri != null,
                onFavoriteToggle = { viewModel.toggleFavorite() },
                showFavoritesOnly = uiState.showFavoritesOnly,
                onFavoritesOnlyToggle = { viewModel.toggleFavoritesOnly() },
                isAlbumFiltered = uiState.selectedAlbumBucketId != null,
                onAlbumsClick = { viewModel.openAlbumsSheet() },
                onSortClick = { viewModel.setSortDialogVisible(true) },
                onThemeClick = { viewModel.setThemeDialogVisible(true) },
                onSlideshowToggle = { viewModel.toggleSlideshow() },
                isSlideshowActive = uiState.isSlideshowActive,
                onDetailsClick = { viewModel.setDetailsSheetVisible(true) },
                onSetAsWallpaper = {
                    launchEditedImageAction(Intent.ACTION_ATTACH_DATA, "Set Image As", "Could not set wallpaper")
                },
                onPickImageClick = openPhotoPicker,
                canDelete = uiState.selectedUri != null,
                onDeleteClick = { uiState.selectedUri?.let(requestDeleteImage) },
                modifier = Modifier.align(Alignment.TopCenter)
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (uiState.isCompareModeActive && (uiState.canUndo || uiState.canRedo) && !isEditOverlayActive) {
                    CompareControlBar(
                        canUndo = uiState.canUndo,
                        canRedo = uiState.canRedo,
                        isComparing = isHoldCompareButtonPressed,
                        onUndo = { viewModel.undo() },
                        onRedo = { viewModel.redo() },
                        onComparePressChange = { isHoldCompareButtonPressed = it },
                        onClose = {
                            isHoldCompareButtonPressed = false
                            viewModel.setCompareModeActive(false)
                        },
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                ThumbnailStrip(
                    visible = uiState.isHudVisible && !isEditOverlayActive,
                    recentImages = uiState.recentImages,
                    selectedUri = uiState.selectedUri,
                    favoriteUris = uiState.favoriteUris,
                    thumbnailRevision = uiState.thumbnailRevision,
                    isLoadingMore = uiState.isLoadingMoreImages,
                    hasMoreImages = uiState.hasMoreImages,
                    loadThumbnail = viewModel::loadThumbnail,
                    onImageSelect = { viewModel.selectImage(it) },
                    onLoadMore = { viewModel.loadMoreImages() }
                )

                ViewerBottomBar(
                    visible = uiState.isHudVisible && !isEditOverlayActive,
                    onToolsClick = { viewModel.setToolsSheetVisible(true) },
                    onRotateLeftClick = { viewModel.rotateLeft() },
                    onRotateRightClick = { viewModel.rotateRight() },
                    onShareClick = {
                        launchEditedImageAction(Intent.ACTION_SEND, "Share Image via", "Could not share image")
                    },
                    onResetClick = { viewModel.resetTransformations() }
                )
            }

            if (uiState.isToolsSheetVisible) {
                ToolsMenuSheet(
                    sheetState = toolsSheetState,
                    canUndo = uiState.canUndo,
                    canRedo = uiState.canRedo,
                    onCompressClick = { viewModel.setCompressDialogVisible(true) },
                    onShapeCropClick = { viewModel.setShapeCropActive(true) },
                    onLassoCropClick = { viewModel.setLassoCropActive(true) },
                    onMarkupClick = { viewModel.setMarkupActive(true) },
                    onAdjustClick = { viewModel.setColorAdjustActive(true) },
                    onFiltersClick = { viewModel.setFilterActive(true) },
                    onUndoClick = { viewModel.undo() },
                    onRedoClick = { viewModel.redo() },
                    onCompareClick = { viewModel.setCompareModeActive(true) },
                    onRotateClick = { viewModel.rotateRight() },
                    onMirrorClick = { viewModel.flipHorizontal() },
                    onWallpaperClick = {
                        launchEditedImageAction(Intent.ACTION_ATTACH_DATA, "Set Image As", "Could not set wallpaper")
                    },
                    onDismissRequest = { viewModel.setToolsSheetVisible(false) }
                )
            }

            if (uiState.isSaveOptionsSheetVisible && uiState.bitmap != null) {
                SaveOptionsSheet(
                    sheetState = saveOptionsSheetState,
                    canOverwrite = uiState.selectedUri != null,
                    onSaveCopyClick = {
                        uiState.bitmap?.let { viewModel.saveBitmapToGallery(it) }
                    },
                    onOverwriteClick = requestOverwriteImage,
                    onDismissRequest = { viewModel.setSaveOptionsSheetVisible(false) }
                )
            }

            if (uiState.isCompressDialogVisible && uiState.bitmap != null) {
                ImageCompressDialog(
                    bitmap = uiState.bitmap,
                    repository = viewModel.processingRepository,
                    originalSizeBytes = uiState.metadata?.fileSizeBytes ?: 0L,
                    onApplyCompressed = { newBmp ->
                        viewModel.applyNewBitmap(newBmp, "Export Resize Applied")
                    },
                    onSaveToGallery = { newBmp, format, quality, stripExif ->
                        viewModel.saveBitmapToGallery(
                            bitmap = newBmp,
                            format = format,
                            quality = quality,
                            stripExif = stripExif
                        )
                    },
                    onDismissRequest = { viewModel.setCompressDialogVisible(false) }
                )
            }

            if (uiState.isAlbumsSheetVisible) {
                AlbumsSheet(
                    sheetState = albumsSheetState,
                    albums = uiState.albums,
                    isLoading = uiState.isLoadingAlbums,
                    selectedBucketId = uiState.selectedAlbumBucketId,
                    loadThumbnail = viewModel::loadThumbnail,
                    onAlbumSelected = { viewModel.selectAlbum(it) },
                    onDismissRequest = { viewModel.closeAlbumsSheet() }
                )
            }

            if (uiState.isDetailsSheetVisible) {
                ImageDetailsSheet(
                    metadata = uiState.metadata,
                    sheetState = sheetState,
                    onDismissRequest = { viewModel.setDetailsSheetVisible(false) }
                )
            }

            if (uiState.isThemeDialogVisible) {
                ThemeSettingsDialog(
                    currentThemeMode = uiState.themeMode,
                    isDynamicColorEnabled = uiState.isDynamicColorEnabled,
                    onThemeModeChange = { viewModel.setThemeMode(it) },
                    onDynamicColorToggle = { viewModel.setDynamicColorEnabled(it) },
                    onDismissRequest = { viewModel.setThemeDialogVisible(false) }
                )
            }

            if (uiState.isSlideshowDialogVisible) {
                SlideshowSettingsDialog(
                    initialConfig = uiState.slideshowConfig,
                    onStartSlideshow = { intervalSeconds, shuffle, repeat ->
                        viewModel.startSlideshowWithConfig(intervalSeconds, shuffle, repeat)
                    },
                    onDismissRequest = { viewModel.setSlideshowDialogVisible(false) }
                )
            }

            if (uiState.isSortDialogVisible) {
                GallerySortDialog(
                    currentSortOrder = uiState.sortOrder,
                    onSortOrderSelected = { viewModel.setSortOrder(it) },
                    onDismissRequest = { viewModel.setSortDialogVisible(false) }
                )
            }

            if (isPreparingImageAction) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}

@Composable
private fun ViewerCanvasContent(
    uiState: ImageViewerUiState,
    viewModel: ImageViewerViewModel,
    isLongPressComparing: Boolean,
    isHoldCompareButtonPressed: Boolean,
    onComparingChange: (Boolean) -> Unit
) {
    val activeBitmap = uiState.bitmap
    when {
        uiState.isShapeCropActive && activeBitmap != null -> {
            ShapeCropOverlay(
                bitmap = activeBitmap,
                repository = viewModel.processingRepository,
                onCropApplied = { viewModel.applyNewBitmap(it, "Shape Crop Applied") },
                onCancel = { viewModel.setShapeCropActive(false) }
            )
        }
        uiState.isLassoCropActive && activeBitmap != null -> {
            LassoCropOverlay(
                bitmap = activeBitmap,
                repository = viewModel.processingRepository,
                onCropApplied = { viewModel.applyNewBitmap(it, "Lasso Crop Applied") },
                onCancel = { viewModel.setLassoCropActive(false) }
            )
        }
        uiState.isMarkupActive && activeBitmap != null -> {
            PrivacyMarkupOverlay(
                bitmap = activeBitmap,
                repository = viewModel.processingRepository,
                onMarkupApplied = { viewModel.applyNewBitmap(it, "Markup Applied") },
                onCancel = { viewModel.setMarkupActive(false) }
            )
        }
        uiState.isColorAdjustActive && activeBitmap != null -> {
            ColorAdjustOverlay(
                bitmap = activeBitmap,
                repository = viewModel.processingRepository,
                onAdjustApplied = { viewModel.applyNewBitmap(it, "Adjustments Applied") },
                onCancel = { viewModel.setColorAdjustActive(false) }
            )
        }
        uiState.isFilterActive && activeBitmap != null -> {
            FilterOverlay(
                bitmap = activeBitmap,
                onFilterApplied = { updated, filter ->
                    viewModel.applyNewBitmap(updated, "${filter.label} Filter Applied")
                },
                onCancel = { viewModel.setFilterActive(false) }
            )
        }
        else -> {
            val pagerUris = remember(uiState.recentImages, uiState.selectedUri) {
                val recents = uiState.recentImages.map { it.uri }
                val selected = uiState.selectedUri
                if (selected != null && selected !in recents) {
                    listOf(selected) + recents
                } else {
                    recents
                }
            }

            if (pagerUris.isEmpty()) {
                ZoomableImageContainer(
                    bitmap = activeBitmap,
                    isLoading = uiState.isLoading,
                    rotationDegrees = uiState.rotationDegrees,
                    flipHorizontal = uiState.flipHorizontal,
                    flipVertical = uiState.flipVertical,
                    onTap = { viewModel.toggleHudVisibility() },
                    compareBitmap = if (uiState.canUndo) uiState.originalBitmap else null,
                    forceShowOriginal = isHoldCompareButtonPressed,
                    onComparingChange = onComparingChange
                )
            } else {
                key(uiState.sortOrder, uiState.showFavoritesOnly, uiState.selectedAlbumBucketId) {
                    val pagerState = rememberPagerState(
                        initialPage = pagerUris.indexOf(uiState.selectedUri).coerceAtLeast(0),
                        pageCount = { pagerUris.size }
                    )
                    var zoomedPageUri by remember { mutableStateOf<Uri?>(null) }
                    var isProgrammaticScroll by remember { mutableStateOf(false) }
                    val isZoomed = zoomedPageUri == uiState.selectedUri

                    val currentPagerUris by rememberUpdatedState(pagerUris)
                    val currentSelectedUri by rememberUpdatedState(uiState.selectedUri)

                    LaunchedEffect(uiState.selectedUri, pagerUris) {
                        val targetIndex = pagerUris.indexOf(uiState.selectedUri)
                        if (targetIndex >= 0 &&
                            (pagerState.currentPage != targetIndex || pagerState.settledPage != targetIndex)
                        ) {
                            isProgrammaticScroll = true
                            try {
                                if (abs(pagerState.currentPage - targetIndex) == 1) {
                                    pagerState.animateScrollToPage(targetIndex)
                                } else {
                                    pagerState.scrollToPage(targetIndex)
                                }
                            } finally {
                                isProgrammaticScroll = false
                            }
                        }
                    }

                    LaunchedEffect(pagerState) {
                        snapshotFlow { pagerState.settledPage to pagerState.isScrollInProgress }
                            .collect { (settled, scrolling) ->
                                if (!scrolling && !isProgrammaticScroll) {
                                    val uri = currentPagerUris.getOrNull(settled)
                                    if (uri != null && uri != currentSelectedUri) {
                                        viewModel.selectImage(uri)
                                    }
                                }
                            }
                    }

                    LaunchedEffect(pagerState, pagerUris.size, uiState.hasMoreImages, uiState.isLoadingMoreImages) {
                        snapshotFlow { pagerState.currentPage }
                            .collect { page ->
                                if (pagerUris.isNotEmpty() &&
                                    page >= pagerUris.size - 5 &&
                                    uiState.hasMoreImages &&
                                    !uiState.isLoadingMoreImages
                                ) {
                                    viewModel.loadMoreImages()
                                }
                            }
                    }

                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        key = { index -> pagerUris[index].toString() },
                        userScrollEnabled = !isZoomed && !isLongPressComparing && !isHoldCompareButtonPressed,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        val pageUri = pagerUris[page]
                        val isSelectedPage = pageUri == uiState.selectedUri
                        val previewBitmap by produceState<Bitmap?>(initialValue = null, key1 = pageUri) {
                            if (!isSelectedPage || uiState.bitmap == null) {
                                value = viewModel.loadPreviewBitmap(pageUri)
                            }
                        }

                        val pageBitmap = if (isSelectedPage) {
                            uiState.bitmap ?: previewBitmap
                        } else {
                            previewBitmap
                        }
                        val pageIsLoading = if (isSelectedPage) {
                            uiState.isLoading && uiState.bitmap == null && previewBitmap == null
                        } else {
                            previewBitmap == null
                        }

                        ZoomableImageContainer(
                            bitmap = pageBitmap,
                            isLoading = pageIsLoading,
                            rotationDegrees = if (isSelectedPage) uiState.rotationDegrees else 0f,
                            flipHorizontal = if (isSelectedPage) uiState.flipHorizontal else false,
                            flipVertical = if (isSelectedPage) uiState.flipVertical else false,
                            onTap = { viewModel.toggleHudVisibility() },
                            compareBitmap = if (isSelectedPage && uiState.canUndo) uiState.originalBitmap else null,
                            forceShowOriginal = isSelectedPage && isHoldCompareButtonPressed,
                            onComparingChange = { comparing ->
                                if (isSelectedPage) {
                                    onComparingChange(comparing)
                                }
                            },
                            onZoomChange = { zoomed ->
                                if (zoomed) {
                                    zoomedPageUri = pageUri
                                } else if (zoomedPageUri == pageUri) {
                                    zoomedPageUri = null
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
