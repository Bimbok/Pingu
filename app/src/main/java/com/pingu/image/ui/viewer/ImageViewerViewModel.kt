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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ImageViewerUiState(
    val selectedUri: Uri? = null,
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
    val recentImages: List<ImageData> = emptyList(),
    val isSlideshowActive: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val isDynamicColorEnabled: Boolean = true,
    val toastMessage: String? = null
)

class ImageViewerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ImageRepository(application)
    private val processingRepository = ImageProcessingRepository(application)

    private val _uiState = MutableStateFlow(ImageViewerUiState())
    val uiState: StateFlow<ImageViewerUiState> = _uiState.asStateFlow()

    private var slideshowJob: Job? = null

    init {
        loadRecentImages()
    }

    fun selectImage(uri: Uri) {
        viewModelScope.launch {
            try {
                _uiState.update {
                    it.copy(
                        selectedUri = uri,
                        isLoading = true,
                        rotationDegrees = 0f,
                        flipHorizontal = false,
                        flipVertical = false,
                        isShapeCropActive = false,
                        isLassoCropActive = false
                    )
                }

                val bitmap = repository.loadBitmap(uri)
                val metadata = repository.extractMetadata(uri)

                _uiState.update {
                    it.copy(
                        bitmap = bitmap,
                        metadata = metadata,
                        isLoading = false
                    )
                }
            } catch (e: Throwable) {
                e.printStackTrace()
                _uiState.update { it.copy(isLoading = false) }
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

    fun applyNewBitmap(newBitmap: Bitmap, message: String = "Image updated") {
        _uiState.update {
            it.copy(
                bitmap = newBitmap,
                rotationDegrees = 0f,
                flipHorizontal = false,
                flipVertical = false,
                isShapeCropActive = false,
                isLassoCropActive = false,
                toastMessage = message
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
            val list = _uiState.value.recentImages
            if (list.isEmpty()) return@launch

            var currentIndex = list.indexOfFirst { it.uri == _uiState.value.selectedUri }
            if (currentIndex == -1) currentIndex = 0

            while (_uiState.value.isSlideshowActive) {
                delay(3000)
                currentIndex = (currentIndex + 1) % list.size
                val nextImage = list[currentIndex]
                selectImage(nextImage.uri)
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
}
