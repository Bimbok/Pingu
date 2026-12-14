package com.pingu.image.ui.viewer

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pingu.image.data.model.ImageData
import com.pingu.image.data.model.ImageMetadata
import com.pingu.image.data.repository.ImageProcessingRepository
import com.pingu.image.data.repository.ImageRepository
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
    val isCompressDialogVisible: Boolean = false,
    val isShapeCropActive: Boolean = false,
    val isLassoCropActive: Boolean = false,
    val isMarkupActive: Boolean = false,
    val isCompareModeActive: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val recentImages: List<ImageData> = emptyList(),
    val isSlideshowActive: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val isDynamicColorEnabled: Boolean = true,
    val toastMessage: String? = null
)

class ImageViewerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ImageRepository(application)
    val processingRepository = ImageProcessingRepository(application)

    private val _uiState = MutableStateFlow(ImageViewerUiState())
    val uiState: StateFlow<ImageViewerUiState> = _uiState.asStateFlow()

    private var slideshowJob: Job? = null
    private var selectImageJob: Job? = null
    private val undoStack = ArrayDeque<Bitmap>()
    private val redoStack = ArrayDeque<Bitmap>()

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
                _uiState.update {
                    it.copy(
                        selectedUri = uri,
                        originalBitmap = null,
                        bitmap = null,
                        metadata = null,
                        isLoading = true,
                        rotationDegrees = 0f,
                        flipHorizontal = false,
                        flipVertical = false,
                        isShapeCropActive = false,
                        isLassoCropActive = false,
                        isMarkupActive = false,
                        isCompareModeActive = false,
                        canUndo = false,
                        canRedo = false
                    )
                }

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

    fun onImageDeleted(deletedUri: Uri) {
        val currentList = _uiState.value.recentImages
        val deletedIndex = currentList.indexOfFirst { it.uri == deletedUri }
        val updatedList = currentList.filterNot { it.uri == deletedUri }
        val wasSelected = _uiState.value.selectedUri == deletedUri

        if (updatedList.isEmpty()) {
            stopSlideshow()
        }

        if (!wasSelected) {
            _uiState.update {
                it.copy(
                    recentImages = updatedList,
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
                    recentImages = updatedList,
                    toastMessage = "Image deleted"
                )
            }
            selectImage(nextImage.uri)
        } else {
            _uiState.update {
                it.copy(
                    recentImages = updatedList,
                    selectedUri = null,
                    originalBitmap = null,
                    bitmap = null,
                    metadata = null,
                    isLoading = false,
                    rotationDegrees = 0f,
                    flipHorizontal = false,
                    flipVertical = false,
                    isShapeCropActive = false,
                    isLassoCropActive = false,
                    isMarkupActive = false,
                    isCompareModeActive = false,
                    canUndo = false,
                    canRedo = false,
                    toastMessage = "Image deleted"
                )
            }
        }
    }

    fun toggleHudVisibility() {
        _uiState.update { it.copy(isHudVisible = !it.isHudVisible) }
    }

    fun rotateLeft() {
        _uiState.update { it.copy(rotationDegrees = (it.rotationDegrees - 90f) % 360f) }
    }

    fun rotateRight() {
        _uiState.update { it.copy(rotationDegrees = (it.rotationDegrees + 90f) % 360f) }
    }

    fun flipHorizontal() {
        _uiState.update { it.copy(flipHorizontal = !it.flipHorizontal) }
    }

    fun flipVertical() {
        _uiState.update { it.copy(flipVertical = !it.flipVertical) }
    }

    fun resetTransformations() {
        _uiState.update {
            it.copy(
                rotationDegrees = 0f,
                flipHorizontal = false,
                flipVertical = false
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

    fun setCompareModeActive(active: Boolean) {
        _uiState.update { it.copy(isCompareModeActive = active) }
    }

    fun applyNewBitmap(newBitmap: Bitmap, message: String = "Image updated") {
        val currentBitmap = _uiState.value.bitmap
        if (currentBitmap != null && currentBitmap != newBitmap) {
            if (undoStack.size >= MAX_HISTORY_STEPS) {
                undoStack.removeFirst()
            }
            undoStack.addLast(currentBitmap)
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
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                toastMessage = message
            )
        }
    }

    fun undo() {
        val currentBitmap = _uiState.value.bitmap ?: return
        if (undoStack.isEmpty()) return

        val previousBitmap = undoStack.removeLast()
        if (redoStack.size >= MAX_HISTORY_STEPS) {
            redoStack.removeFirst()
        }
        redoStack.addLast(currentBitmap)

        _uiState.update {
            it.copy(
                bitmap = previousBitmap,
                rotationDegrees = 0f,
                flipHorizontal = false,
                flipVertical = false,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                isCompareModeActive = if (undoStack.isEmpty() && redoStack.isEmpty()) false else it.isCompareModeActive,
                toastMessage = "Undone"
            )
        }
    }

    fun redo() {
        val currentBitmap = _uiState.value.bitmap ?: return
        if (redoStack.isEmpty()) return

        val nextBitmap = redoStack.removeLast()
        if (undoStack.size >= MAX_HISTORY_STEPS) {
            undoStack.removeFirst()
        }
        undoStack.addLast(currentBitmap)

        _uiState.update {
            it.copy(
                bitmap = nextBitmap,
                rotationDegrees = 0f,
                flipHorizontal = false,
                flipVertical = false,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                toastMessage = "Redone"
            )
        }
    }

    fun saveBitmapToGallery(bitmap: Bitmap) {
        viewModelScope.launch {
            val fileName = "Pingu_${System.currentTimeMillis()}"
            val uri = processingRepository.saveBitmapToGallery(bitmap, fileName)
            if (uri != null) {
                _uiState.update { it.copy(toastMessage = "Saved image to Pictures/Pingu") }
                loadRecentImages()
            } else {
                _uiState.update { it.copy(toastMessage = "Could not save image") }
            }
        }
    }

    fun clearToastMessage() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun setThemeMode(mode: ThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isDynamicColorEnabled = enabled) }
    }

    fun toggleSlideshow() {
        val currentState = _uiState.value.isSlideshowActive
        if (currentState) {
            stopSlideshow()
        } else {
            startSlideshow()
        }
    }

    private fun startSlideshow() {
        slideshowJob?.cancel()
        _uiState.update { it.copy(isSlideshowActive = true, isHudVisible = false) }

        slideshowJob = viewModelScope.launch {
            while (_uiState.value.isSlideshowActive) {
                delay(3000)
                val list = _uiState.value.recentImages
                if (list.isEmpty()) {
                    stopSlideshow()
                    break
                }
                val currentIndex = list.indexOfFirst { it.uri == _uiState.value.selectedUri }
                    .let { if (it == -1) 0 else it }
                val nextIndex = (currentIndex + 1) % list.size
                selectImage(list[nextIndex].uri)
            }
        }
    }

    private fun stopSlideshow() {
        slideshowJob?.cancel()
        slideshowJob = null
        _uiState.update { it.copy(isSlideshowActive = false, isHudVisible = true) }
    }

    fun loadRecentImages() {
        viewModelScope.launch {
            try {
                val recents = repository.getRecentImages()
                _uiState.update { it.copy(recentImages = recents) }
                // Auto select first image if none selected
                if (_uiState.value.selectedUri == null && recents.isNotEmpty()) {
                    selectImage(recents.first().uri)
                }
            } catch (e: Throwable) {
                e.printStackTrace()
            }
        }
    }

    companion object {
        private const val MAX_HISTORY_STEPS = 10
    }
}
