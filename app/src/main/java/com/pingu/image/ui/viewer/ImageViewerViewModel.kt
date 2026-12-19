package com.pingu.image.ui.viewer

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pingu.image.data.model.ExportImageFormat
import com.pingu.image.data.model.ExportedImage
import com.pingu.image.data.model.GallerySortOrder
import com.pingu.image.data.model.ImageAlbum
import com.pingu.image.data.model.ImageData
import com.pingu.image.data.model.ImageMetadata
import com.pingu.image.data.model.SlideshowConfig
import com.pingu.image.data.repository.ImageProcessingRepository
import com.pingu.image.data.repository.ImageRepository
import com.pingu.image.data.repository.OverwriteImageResult
import com.pingu.image.data.repository.ViewerPreferences
import com.pingu.image.data.repository.formatFromMimeType
import com.pingu.image.data.repository.selectNextSlideshowItem
import com.pingu.image.data.repository.sortGalleryImages
import com.pingu.image.ui.viewer.components.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ImageViewerUiState(
    val selectedUri: Uri? = null,
    val originalBitmap: Bitmap? = null,
    val bitmap: Bitmap? = null,
    val metadata: ImageMetadata? = null,
    val isLoading: Boolean = false,
    val rotationDegrees: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val isHudVisible: Boolean = true,
    val isDetailsSheetVisible: Boolean = false,
    val isThemeDialogVisible: Boolean = false,
    val isToolsSheetVisible: Boolean = false,
    val isSaveOptionsSheetVisible: Boolean = false,
    val isCompressDialogVisible: Boolean = false,
    val isShapeCropActive: Boolean = false,
    val isLassoCropActive: Boolean = false,
    val isMarkupActive: Boolean = false,
    val isColorAdjustActive: Boolean = false,
    val isFilterActive: Boolean = false,
    val isWatermarkActive: Boolean = false,
    val isCompareModeActive: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val recentImages: List<ImageData> = emptyList(),
    val isLoadingMoreImages: Boolean = false,
    val hasMoreImages: Boolean = true,
    val thumbnailRevision: Int = 0,
    val albums: List<ImageAlbum> = emptyList(),
    val isAlbumsSheetVisible: Boolean = false,
    val isLoadingAlbums: Boolean = false,
    val selectedAlbumBucketId: String? = null,
    val selectedAlbumName: String? = null,
    val favoriteUris: Set<String> = emptySet(),
    val showFavoritesOnly: Boolean = false,
    val sortOrder: GallerySortOrder = GallerySortOrder.NEWEST_FIRST,
    val isSortDialogVisible: Boolean = false,
    val isSlideshowActive: Boolean = false,
    val isSlideshowDialogVisible: Boolean = false,
    val slideshowConfig: SlideshowConfig = SlideshowConfig(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val isDynamicColorEnabled: Boolean = true,
    val toastMessage: String? = null
) {
    val isCurrentImageFavorite: Boolean
        get() = selectedUri != null && selectedUri.toString() in favoriteUris

    val hasUnsavedChanges: Boolean
        get() = bitmap != null && (
            (originalBitmap != null && bitmap !== originalBitmap) ||
                rotationDegrees % 360f != 0f ||
                flipHorizontal ||
                flipVertical
            )

    val isEditOverlayActive: Boolean
        get() = isShapeCropActive ||
            isLassoCropActive ||
            isMarkupActive ||
            isColorAdjustActive ||
            isFilterActive ||
            isWatermarkActive
}

class ImageViewerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ImageRepository(application)
    val processingRepository = ImageProcessingRepository(application)
    private val viewerPreferences = ViewerPreferences(application)

    private val _uiState = MutableStateFlow(
        ImageViewerUiState(
            favoriteUris = viewerPreferences.loadFavoriteUris(),
            sortOrder = viewerPreferences.loadSortOrder(),
            slideshowConfig = viewerPreferences.loadSlideshowConfig(),
            themeMode = viewerPreferences.loadThemeMode(),
            isDynamicColorEnabled = viewerPreferences.loadDynamicColorEnabled()
        )
    )
    val uiState: StateFlow<ImageViewerUiState> = _uiState.asStateFlow()

    private var slideshowJob: Job? = null
    private var selectImageJob: Job? = null
    private var loadGalleryJob: Job? = null
    private var loadMoreJob: Job? = null
    private var favoritesJob: Job? = null
    private var albumsJob: Job? = null
    private var nextPageOffset: Int = 0
    private var allGalleryImages: List<ImageData> = emptyList()
    private var favoriteGalleryImages: List<ImageData> = emptyList()
    private var galleryHasMoreImages: Boolean = true
    private data class EditSnapshot(
        val bitmap: Bitmap,
        val rotationDegrees: Float,
        val flipHorizontal: Boolean,
        val flipVertical: Boolean
    )

    private val undoStack = ArrayDeque<EditSnapshot>()
    private val redoStack = ArrayDeque<EditSnapshot>()

    init {
        loadRecentImages()
    }

    fun selectImage(uri: Uri) {
        val currentState = _uiState.value
        if (uri == currentState.selectedUri && (currentState.bitmap != null || currentState.isLoading)) {
            return
        }

        selectImageJob?.cancel()
        selectImageJob = viewModelScope.launch {
            try {
                undoStack.clear()
                redoStack.clear()
                _uiState.update { it.withResetSelection(selectedUri = uri, isLoading = true) }

                val bitmap = repository.loadBitmap(uri)
                val metadata = repository.extractMetadata(uri)

                _uiState.update {
                    if (it.selectedUri != uri) it
                    else it.copy(
                        originalBitmap = bitmap,
                        bitmap = bitmap,
                        metadata = metadata,
                        isLoading = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                e.printStackTrace()
                _uiState.update {
                    if (it.selectedUri == uri) it.copy(isLoading = false) else it
                }
            }
        }
    }

    suspend fun loadPreviewBitmap(uri: Uri): Bitmap? =
        repository.loadBitmap(uri, reqWidth = 1280, reqHeight = 1280)

    suspend fun loadThumbnail(uri: Uri): Bitmap? =
        repository.loadThumbnail(uri, targetSize = 160)

    fun onImageDeleted(deletedUri: Uri) {
        repository.evictThumbnail(deletedUri)
        val deletedKey = deletedUri.toString()
        val updatedFavorites = _uiState.value.favoriteUris - deletedKey
        if (updatedFavorites.size != _uiState.value.favoriteUris.size) {
            viewerPreferences.saveFavoriteUris(updatedFavorites)
        }

        val allIndex = allGalleryImages.indexOfFirst { it.uri == deletedUri }
        if (allIndex >= 0) {
            nextPageOffset = (nextPageOffset - 1).coerceAtLeast(0)
        }
        allGalleryImages = allGalleryImages.filterNot { it.uri == deletedUri }
        favoriteGalleryImages = favoriteGalleryImages.filterNot { it.uri == deletedUri }

        val wasFavoritesOnly = _uiState.value.showFavoritesOnly
        val exitFavoritesOnly = wasFavoritesOnly && favoriteGalleryImages.isEmpty()
        val activeShowFavoritesOnly = wasFavoritesOnly && !exitFavoritesOnly

        val currentList = _uiState.value.recentImages
        val deletedIndex = currentList.indexOfFirst { it.uri == deletedUri }
        val updatedList = if (activeShowFavoritesOnly) favoriteGalleryImages else allGalleryImages
        val wasSelected = _uiState.value.selectedUri == deletedUri

        if (updatedList.isEmpty()) {
            stopSlideshow()
        }

        if (!wasSelected) {
            _uiState.update {
                it.copy(
                    favoriteUris = updatedFavorites,
                    showFavoritesOnly = activeShowFavoritesOnly,
                    recentImages = updatedList,
                    hasMoreImages = if (activeShowFavoritesOnly) false else galleryHasMoreImages,
                    toastMessage = "Image deleted"
                )
            }
            return
        }

        selectImageJob?.cancel()
        undoStack.clear()
        redoStack.clear()

        val nextImage = if (updatedList.isNotEmpty()) {
            val targetIndex = if (deletedIndex >= 0) {
                deletedIndex.coerceAtMost(updatedList.lastIndex)
            } else {
                0
            }
            updatedList[targetIndex]
        } else {
            null
        }

        if (nextImage != null) {
            _uiState.update {
                it.copy(
                    favoriteUris = updatedFavorites,
                    showFavoritesOnly = activeShowFavoritesOnly,
                    recentImages = updatedList,
                    hasMoreImages = if (activeShowFavoritesOnly) false else galleryHasMoreImages,
                    toastMessage = "Image deleted"
                )
            }
            selectImage(nextImage.uri)
        } else {
            _uiState.update {
                it.withResetSelection(selectedUri = null, isLoading = false).copy(
                    favoriteUris = updatedFavorites,
                    showFavoritesOnly = false,
                    recentImages = updatedList,
                    hasMoreImages = galleryHasMoreImages,
                    toastMessage = "Image deleted"
                )
            }
        }
    }

    fun toggleHudVisibility() {
        _uiState.update { it.copy(isHudVisible = !it.isHudVisible) }
    }

    fun rotateLeft() {
        applyTransformUpdate { it.copy(rotationDegrees = (it.rotationDegrees - 90f) % 360f) }
    }

    fun rotateRight() {
        applyTransformUpdate { it.copy(rotationDegrees = (it.rotationDegrees + 90f) % 360f) }
    }

    fun flipHorizontal() {
        applyTransformUpdate { it.copy(flipHorizontal = !it.flipHorizontal) }
    }

    fun flipVertical() {
        applyTransformUpdate { it.copy(flipVertical = !it.flipVertical) }
    }

    private inline fun applyTransformUpdate(transform: (ImageViewerUiState) -> ImageViewerUiState) {
        val current = _uiState.value
        val currentBitmap = current.bitmap ?: return
        pushBounded(
            undoStack,
            EditSnapshot(
                bitmap = currentBitmap,
                rotationDegrees = current.rotationDegrees,
                flipHorizontal = current.flipHorizontal,
                flipVertical = current.flipVertical
            )
        )
        redoStack.clear()
        _uiState.update {
            transform(it).copy(
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun setDetailsSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(isDetailsSheetVisible = visible) }
    }

    fun setThemeDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(isThemeDialogVisible = visible) }
    }

    fun setToolsSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(isToolsSheetVisible = visible) }
    }

    fun setSaveOptionsSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(isSaveOptionsSheetVisible = visible) }
    }

    fun setCompressDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(isCompressDialogVisible = visible) }
    }

    fun setShapeCropActive(active: Boolean) {
        _uiState.update { it.copy(isShapeCropActive = active) }
    }

    fun setLassoCropActive(active: Boolean) {
        _uiState.update { it.copy(isLassoCropActive = active) }
    }

    fun setMarkupActive(active: Boolean) {
        _uiState.update { it.copy(isMarkupActive = active) }
    }

    fun setColorAdjustActive(active: Boolean) {
        _uiState.update { it.copy(isColorAdjustActive = active) }
    }

    fun setFilterActive(active: Boolean) {
        _uiState.update { it.copy(isFilterActive = active) }
    }

    fun setWatermarkActive(active: Boolean) {
        _uiState.update { it.copy(isWatermarkActive = active) }
    }

    fun setCompareModeActive(active: Boolean) {
        _uiState.update { it.copy(isCompareModeActive = active) }
    }

    fun applyNewBitmap(newBitmap: Bitmap, message: String = "Image updated") {
        val current = _uiState.value
        val currentBitmap = current.bitmap
        if (currentBitmap != null && currentBitmap != newBitmap) {
            pushBounded(
                undoStack,
                EditSnapshot(
                    bitmap = currentBitmap,
                    rotationDegrees = current.rotationDegrees,
                    flipHorizontal = current.flipHorizontal,
                    flipVertical = current.flipVertical
                )
            )
            redoStack.clear()
        }
        _uiState.update {
            it.copy(
                bitmap = newBitmap,
                rotationDegrees = 0f,
                flipHorizontal = false,
                flipVertical = false,
                isShapeCropActive = false,
                isLassoCropActive = false,
                isMarkupActive = false,
                isColorAdjustActive = false,
                isFilterActive = false,
                isWatermarkActive = false,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                toastMessage = message
            )
        }
    }

    fun undo() {
        stepHistory(from = undoStack, to = redoStack, message = "Undone")
    }

    fun redo() {
        stepHistory(from = redoStack, to = undoStack, message = "Redone")
    }

    private fun stepHistory(from: ArrayDeque<EditSnapshot>, to: ArrayDeque<EditSnapshot>, message: String) {
        val current = _uiState.value
        val currentBitmap = current.bitmap ?: return
        if (from.isEmpty()) return

        val target = from.removeLast()
        pushBounded(
            to,
            EditSnapshot(
                bitmap = currentBitmap,
                rotationDegrees = current.rotationDegrees,
                flipHorizontal = current.flipHorizontal,
                flipVertical = current.flipVertical
            )
        )

        _uiState.update {
            it.copy(
                bitmap = target.bitmap,
                rotationDegrees = target.rotationDegrees,
                flipHorizontal = target.flipHorizontal,
                flipVertical = target.flipVertical,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                isCompareModeActive = if (undoStack.isEmpty() && redoStack.isEmpty()) false else it.isCompareModeActive,
                toastMessage = message
            )
        }
    }

    private fun pushBounded(stack: ArrayDeque<EditSnapshot>, snapshot: EditSnapshot) {
        if (stack.size >= MAX_HISTORY_STEPS) {
            stack.removeFirst()
        }
        stack.addLast(snapshot)
    }

    private fun ImageViewerUiState.withResetSelection(
        selectedUri: Uri?,
        isLoading: Boolean
    ): ImageViewerUiState = copy(
        selectedUri = selectedUri,
        originalBitmap = null,
        bitmap = null,
        metadata = null,
        isLoading = isLoading,
        rotationDegrees = 0f,
        flipHorizontal = false,
        flipVertical = false,
        isShapeCropActive = false,
        isLassoCropActive = false,
        isMarkupActive = false,
        isColorAdjustActive = false,
        isFilterActive = false,
        isWatermarkActive = false,
        isCompareModeActive = false,
        canUndo = false,
        canRedo = false
    )

    fun saveBitmapToGallery(
        bitmap: Bitmap,
        format: ExportImageFormat? = null,
        quality: Int = 95,
        stripExif: Boolean = true
    ) {
        val exportState = _uiState.value
        viewModelScope.launch {
            try {
                val exportBitmap = processingRepository.applyExportTransformations(
                    bitmap = bitmap,
                    rotationDegrees = exportState.rotationDegrees,
                    flipHorizontal = exportState.flipHorizontal,
                    flipVertical = exportState.flipVertical
                )
                try {
                    val resolvedFormat = format ?: if (processingRepository.hasTransparentPixels(exportBitmap)) {
                        ExportImageFormat.PNG
                    } else {
                        ExportImageFormat.JPEG
                    }
                    val fileName = "Pingu_${System.currentTimeMillis()}"
                    val uri = processingRepository.saveBitmapToGallery(
                        bitmap = exportBitmap,
                        fileName = fileName,
                        format = resolvedFormat,
                        quality = quality,
                        stripExif = stripExif,
                        sourceUri = exportState.selectedUri
                    )
                    if (uri != null) {
                        _uiState.update { it.copy(toastMessage = "Saved ${resolvedFormat.label} to Pictures/Pingu") }
                        loadRecentImages()
                    } else {
                        _uiState.update { it.copy(toastMessage = "Could not save image") }
                    }
                } finally {
                    if (exportBitmap !== bitmap) exportBitmap.recycle()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                e.printStackTrace()
                _uiState.update { it.copy(toastMessage = "Could not save image") }
            }
        }
    }

    suspend fun overwriteCurrentImage(): OverwriteImageResult {
        val state = _uiState.value
        val bitmap = state.bitmap ?: return OverwriteImageResult.Failure("No image selected")
        val targetUri = state.selectedUri ?: return OverwriteImageResult.Failure("No image URI available")
        val format = formatFromMimeType(state.metadata?.mimeType)

        return try {
            val exportBitmap = processingRepository.applyExportTransformations(
                bitmap = bitmap,
                rotationDegrees = state.rotationDegrees,
                flipHorizontal = state.flipHorizontal,
                flipVertical = state.flipVertical
            )
            if (format == ExportImageFormat.JPEG && processingRepository.hasTransparentPixels(exportBitmap)) {
                if (exportBitmap !== bitmap) exportBitmap.recycle()
                return OverwriteImageResult.Failure(
                    "JPEG does not support transparency; use Save a copy for PNG"
                )
            }
            val result = processingRepository.overwriteImage(
                targetUri = targetUri,
                bitmap = exportBitmap,
                format = format
            )
            if (result is OverwriteImageResult.Success) {
                repository.evictThumbnail(targetUri)
                undoStack.clear()
                redoStack.clear()
                val refreshedMetadata = repository.extractMetadata(targetUri)
                _uiState.update { current ->
                    if (current.selectedUri != targetUri) {
                        current
                    } else {
                        current.copy(
                            originalBitmap = exportBitmap,
                            bitmap = exportBitmap,
                            metadata = refreshedMetadata,
                            rotationDegrees = 0f,
                            flipHorizontal = false,
                            flipVertical = false,
                            canUndo = false,
                            canRedo = false,
                            isCompareModeActive = false,
                            thumbnailRevision = current.thumbnailRevision + 1,
                            toastMessage = "Original image updated"
                        )
                    }
                }
                loadRecentImages()
            } else if (exportBitmap !== bitmap) {
                exportBitmap.recycle()
            }
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            e.printStackTrace()
            OverwriteImageResult.Failure("Could not overwrite image")
        }
    }

    suspend fun prepareImageForExternalUse(): ExportedImage? {
        val state = _uiState.value
        val bitmap = state.bitmap ?: return null
        val selectedUri = state.selectedUri ?: return null
        val hasTransformations = state.rotationDegrees % 360f != 0f ||
            state.flipHorizontal || state.flipVertical

        if (bitmap === state.originalBitmap && !hasTransformations) {
            return ExportedImage(
                uri = selectedUri,
                mimeType = state.metadata?.mimeType?.takeIf { it.isNotBlank() } ?: "image/*"
            )
        }

        return try {
            val exportBitmap = processingRepository.applyExportTransformations(
                bitmap = bitmap,
                rotationDegrees = state.rotationDegrees,
                flipHorizontal = state.flipHorizontal,
                flipVertical = state.flipVertical
            )
            try {
                val shareFormat = if (processingRepository.hasTransparentPixels(exportBitmap)) {
                    ExportImageFormat.PNG
                } else {
                    ExportImageFormat.JPEG
                }
                processingRepository.cacheBitmapForSharing(exportBitmap, shareFormat)
            } finally {
                if (exportBitmap !== bitmap) exportBitmap.recycle()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            e.printStackTrace()
            null
        }
    }

    fun clearToastMessage() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun setThemeMode(mode: ThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
        viewerPreferences.saveThemeMode(mode)
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isDynamicColorEnabled = enabled) }
        viewerPreferences.saveDynamicColorEnabled(enabled)
    }

    fun toggleFavorite() {
        val currentState = _uiState.value
        val uri = currentState.selectedUri ?: return
        val uriKey = uri.toString()
        val wasFavorite = uriKey in currentState.favoriteUris
        val updatedFavorites = if (wasFavorite) {
            currentState.favoriteUris - uriKey
        } else {
            currentState.favoriteUris + uriKey
        }
        viewerPreferences.saveFavoriteUris(updatedFavorites)

        if (!wasFavorite) {
            val existingItem = allGalleryImages.firstOrNull { it.uri == uri }
            if (existingItem != null && favoriteGalleryImages.none { it.uri == uri }) {
                favoriteGalleryImages = sortGalleryImages(
                    favoriteGalleryImages + existingItem,
                    currentState.sortOrder
                )
            }
            _uiState.update {
                it.copy(
                    favoriteUris = updatedFavorites,
                    toastMessage = "Added to favorites"
                )
            }
            return
        }

        val removedIndex = favoriteGalleryImages.indexOfFirst { it.uri == uri }
        favoriteGalleryImages = favoriteGalleryImages.filterNot { it.uri == uri }

        if (!currentState.showFavoritesOnly) {
            _uiState.update {
                it.copy(
                    favoriteUris = updatedFavorites,
                    toastMessage = "Removed from favorites"
                )
            }
            return
        }

        if (favoriteGalleryImages.isEmpty()) {
            _uiState.update {
                it.copy(
                    favoriteUris = updatedFavorites,
                    showFavoritesOnly = false,
                    recentImages = allGalleryImages,
                    hasMoreImages = galleryHasMoreImages,
                    toastMessage = "No favorites remaining — showing all images"
                )
            }
            if (allGalleryImages.isEmpty()) {
                loadRecentImages()
            }
        } else {
            val nextIndex = if (removedIndex >= 0) {
                removedIndex.coerceAtMost(favoriteGalleryImages.lastIndex)
            } else {
                0
            }
            _uiState.update {
                it.copy(
                    favoriteUris = updatedFavorites,
                    recentImages = favoriteGalleryImages,
                    hasMoreImages = false,
                    toastMessage = "Removed from favorites"
                )
            }
            selectImage(favoriteGalleryImages[nextIndex].uri)
        }
    }

    fun toggleFavoritesOnly() {
        val currentState = _uiState.value
        if (currentState.showFavoritesOnly) {
            favoritesJob?.cancel()
            _uiState.update {
                it.copy(
                    showFavoritesOnly = false,
                    recentImages = allGalleryImages,
                    hasMoreImages = galleryHasMoreImages,
                    isLoadingMoreImages = false
                )
            }
            if (allGalleryImages.isEmpty()) {
                loadRecentImages()
            }
            return
        }

        if (currentState.favoriteUris.isEmpty()) {
            _uiState.update { it.copy(toastMessage = "No favorite images yet") }
            return
        }

        favoritesJob?.cancel()
        favoritesJob = viewModelScope.launch {
            val resolved = repository.getImagesByUris(
                uriStrings = _uiState.value.favoriteUris,
                sortOrder = _uiState.value.sortOrder
            )
            if (resolved.isEmpty()) {
                favoriteGalleryImages = emptyList()
                _uiState.update {
                    it.copy(
                        showFavoritesOnly = false,
                        toastMessage = "No favorite images found"
                    )
                }
                return@launch
            }

            favoriteGalleryImages = resolved
            val resolvedKeys = resolved.mapTo(HashSet(resolved.size)) { it.uri.toString() }
            val currentUri = _uiState.value.selectedUri
            _uiState.update {
                it.copy(
                    showFavoritesOnly = true,
                    recentImages = resolved,
                    hasMoreImages = false,
                    isLoadingMoreImages = false
                )
            }
            if (currentUri == null || currentUri.toString() !in resolvedKeys) {
                selectImage(resolved.first().uri)
            }
        }
    }

    fun setSortDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(isSortDialogVisible = visible) }
    }

    fun setSortOrder(order: GallerySortOrder) {
        val current = _uiState.value
        if (order == current.sortOrder) {
            _uiState.update { it.copy(isSortDialogVisible = false) }
            return
        }

        viewerPreferences.saveSortOrder(order)
        favoriteGalleryImages = sortGalleryImages(favoriteGalleryImages, order)

        _uiState.update {
            it.copy(
                sortOrder = order,
                isSortDialogVisible = false,
                recentImages = if (it.showFavoritesOnly) favoriteGalleryImages else it.recentImages,
                hasMoreImages = if (it.showFavoritesOnly) false else it.hasMoreImages
            )
        }
        if (current.showFavoritesOnly && favoriteGalleryImages.isNotEmpty()) {
            selectImage(favoriteGalleryImages.first().uri)
        }
        loadRecentImages(reset = true)
    }

    fun setSlideshowDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(isSlideshowDialogVisible = visible) }
    }

    fun toggleSlideshow() {
        val currentState = _uiState.value
        if (currentState.isSlideshowActive) {
            stopSlideshow()
        } else {
            _uiState.update { it.copy(isSlideshowDialogVisible = true) }
        }
    }

    fun startSlideshowWithConfig(
        intervalSeconds: Int,
        shuffle: Boolean,
        repeat: Boolean
    ) {
        val safeInterval = intervalSeconds.takeIf { it in SlideshowConfig.INTERVAL_CHOICES } ?: 3
        val config = SlideshowConfig(
            intervalSeconds = safeInterval,
            shuffle = shuffle,
            repeat = repeat
        )
        viewerPreferences.saveSlideshowConfig(config)

        _uiState.update {
            it.copy(
                slideshowConfig = config,
                isSlideshowDialogVisible = false
            )
        }
        startSlideshow()
    }

    private fun startSlideshow() {
        if (_uiState.value.recentImages.isEmpty()) {
            _uiState.update { it.copy(toastMessage = "No images to play in slideshow") }
            return
        }

        slideshowJob?.cancel()
        _uiState.update { it.copy(isSlideshowActive = true, isHudVisible = false) }

        slideshowJob = viewModelScope.launch {
            var visitedUris = emptySet<Uri>()
            while (_uiState.value.isSlideshowActive) {
                val intervalMs = _uiState.value.slideshowConfig.intervalSeconds * 1000L
                delay(intervalMs)

                val state = _uiState.value
                val list = state.recentImages
                if (list.isEmpty()) {
                    stopSlideshow()
                    break
                }

                val config = state.slideshowConfig
                val currentIndex = list.indexOfFirst { it.uri == state.selectedUri }
                if (!state.showFavoritesOnly && state.hasMoreImages) {
                    val nearSequentialEnd = !config.shuffle && currentIndex >= list.size - 5
                    val nearShuffleEnd = config.shuffle && (list.size - visitedUris.size) <= 5
                    if (nearSequentialEnd || nearShuffleEnd) {
                        loadMoreImages()
                    }
                }

                val step = selectNextSlideshowItem(
                    items = list.map { it.uri },
                    currentItem = state.selectedUri,
                    visitedItems = visitedUris,
                    shuffle = config.shuffle,
                    repeat = config.repeat
                )
                if (step.shouldStop || step.nextItem == null) {
                    stopSlideshow(toastMessage = "Slideshow finished")
                    break
                }
                visitedUris = step.updatedVisited
                selectImage(step.nextItem)
            }
        }
    }

    fun stopSlideshow(toastMessage: String? = null) {
        slideshowJob?.cancel()
        slideshowJob = null
        _uiState.update {
            it.copy(
                isSlideshowActive = false,
                isHudVisible = true,
                toastMessage = toastMessage ?: it.toastMessage
            )
        }
    }

    fun openAlbumsSheet() {
        _uiState.update { it.copy(isAlbumsSheetVisible = true, isLoadingAlbums = true) }
        albumsJob?.cancel()
        albumsJob = viewModelScope.launch {
            try {
                val loadedAlbums = repository.getAlbums()
                _uiState.update {
                    it.copy(
                        albums = loadedAlbums,
                        isLoadingAlbums = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                _uiState.update { it.copy(isLoadingAlbums = false) }
            }
        }
    }

    fun closeAlbumsSheet() {
        _uiState.update { it.copy(isAlbumsSheetVisible = false) }
    }

    fun selectAlbum(album: ImageAlbum) {
        favoritesJob?.cancel()
        _uiState.update {
            it.copy(
                selectedAlbumBucketId = album.bucketId,
                selectedAlbumName = if (album.bucketId == null) null else album.name,
                showFavoritesOnly = false,
                isAlbumsSheetVisible = false
            )
        }
        loadRecentImages(reset = true)
    }

    fun clearAlbumFilter() {
        if (_uiState.value.selectedAlbumBucketId == null) return
        _uiState.update {
            it.copy(
                selectedAlbumBucketId = null,
                selectedAlbumName = null
            )
        }
        loadRecentImages(reset = true)
    }

    fun loadRecentImages(reset: Boolean = false) {
        loadGalleryJob?.cancel()
        loadMoreJob?.cancel()
        if (reset) {
            nextPageOffset = 0
            allGalleryImages = emptyList()
            galleryHasMoreImages = true
        }
        loadGalleryJob = viewModelScope.launch {
            try {
                val activeSortOrder = _uiState.value.sortOrder
                val activeBucketId = _uiState.value.selectedAlbumBucketId
                val firstPage = repository.getImagesPage(
                    limit = PAGE_SIZE,
                    offset = 0,
                    sortOrder = activeSortOrder,
                    bucketId = activeBucketId
                )
                if (_uiState.value.sortOrder != activeSortOrder ||
                    _uiState.value.selectedAlbumBucketId != activeBucketId
                ) return@launch

                val merged = if (reset || allGalleryImages.isEmpty()) {
                    firstPage
                } else {
                    sortGalleryImages(
                        (firstPage + allGalleryImages).distinctBy { it.uri },
                        activeSortOrder
                    )
                }
                allGalleryImages = merged
                nextPageOffset = maxOf(firstPage.size, merged.size)
                galleryHasMoreImages = if (reset) {
                    firstPage.size >= PAGE_SIZE
                } else {
                    galleryHasMoreImages || firstPage.size >= PAGE_SIZE
                }

                _uiState.update { current ->
                    if (current.showFavoritesOnly) {
                        current
                    } else {
                        current.copy(
                            recentImages = allGalleryImages,
                            isLoadingMoreImages = false,
                            hasMoreImages = galleryHasMoreImages
                        )
                    }
                }
                if ((reset || _uiState.value.selectedUri == null) &&
                    !_uiState.value.showFavoritesOnly &&
                    firstPage.isNotEmpty()
                ) {
                    selectImage(firstPage.first().uri)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                e.printStackTrace()
            }
        }
    }

    fun loadMoreImages() {
        val state = _uiState.value
        if (state.showFavoritesOnly || nextPageOffset == 0 || state.isLoadingMoreImages || !galleryHasMoreImages) return
        if (loadMoreJob?.isActive == true) return

        val activeSortOrder = state.sortOrder
        val activeBucketId = state.selectedAlbumBucketId
        loadMoreJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreImages = true) }
            try {
                val offset = nextPageOffset
                val page = repository.getImagesPage(
                    limit = PAGE_SIZE,
                    offset = offset,
                    sortOrder = activeSortOrder,
                    bucketId = activeBucketId
                )
                if (_uiState.value.sortOrder != activeSortOrder ||
                    _uiState.value.selectedAlbumBucketId != activeBucketId
                ) return@launch

                val existingUris = allGalleryImages.mapTo(HashSet(allGalleryImages.size)) { it.uri }
                val newItems = page.filter { it.uri !in existingUris }
                allGalleryImages = allGalleryImages + newItems
                nextPageOffset = offset + page.size
                galleryHasMoreImages = page.size >= PAGE_SIZE

                _uiState.update { current ->
                    if (current.showFavoritesOnly) {
                        current.copy(isLoadingMoreImages = false)
                    } else {
                        current.copy(
                            recentImages = allGalleryImages,
                            isLoadingMoreImages = false,
                            hasMoreImages = galleryHasMoreImages
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                e.printStackTrace()
                _uiState.update { it.copy(isLoadingMoreImages = false) }
            }
        }
    }

    companion object {
        private const val MAX_HISTORY_STEPS = 10
        private const val PAGE_SIZE = 40
    }
}
