# Pingu

Pingu is a lightweight, fast Android image viewer and quick-edit utility built with Kotlin, Jetpack Compose, and Material 3. Designed to keep dependencies minimal and binary size small (~1.4 MB release APK), it provides smooth gesture-driven browsing alongside essential on-device editing tools.

## Features

### Viewing and Navigation
- **Swipe Between Images**: Smooth horizontal paging across all gallery images with adjacent-page preview preloading (`HorizontalPager`).
- **Zoom and Pan**: Pinch-to-zoom, pan while zoomed, and double-tap to zoom in or reset.
- **Lazy Paginated Thumbnail Strip**: Floating bottom thumbnail strip with incremental MediaStore pagination (40 items per page), in-memory LRU thumbnail caching, and newest-first ordering.
- **Slideshow Mode**: Auto-advancing slideshow accessible from the top overflow menu.
- **Immersive HUD**: Tap the image canvas to toggle the floating top and bottom controls.
- **Intent and Picker Support**: Launch images directly via Android `VIEW` / `SEND` intents or select photos with the system Photo Picker.

### Quick Transforms
- Floating bottom bar for instant **Rotate Left**, **Rotate Right**, **Flip Horizontal**, and **Reset View** actions.

### Utility Tools (Tools Sheet)
- **Privacy Blur / Markup**: Paint blur, pixelate mosaic, or solid marker strokes with adjustable brush size and color, stroke undo, and clear.
- **Shape Crop**: Resizable corner and edge handles with rule-of-thirds guides, aspect-ratio locking, and presets for Free, 1:1, Circle, 4:3, 3:4, 16:9, 9:16, 3:2, and 2:3.
- **Lasso Crop**: Draw freehand crop paths directly on the image.
- **Compress**: Reduce image file size with High, Medium, Low, or Custom quality and resolution scale presets, then apply in-place or save to gallery.
- **Undo / Redo and Hold-to-Compare**: Up to 10 steps of edit history, a floating compare control bar, and long-press on the canvas to preview the original image.
- **Image Details**: Modal bottom sheet showing file metadata and EXIF attributes (dimensions, megapixels, size, camera model, exposure settings, and GPS coordinates when present).
- **Save, Share, and Wallpaper**: Export edited images to `Pictures/Pingu`, share via the Android share sheet, or set as device wallpaper.

### File Management and Theming
- **Delete Image**: Scoped Storage delete action in the top overflow menu using `MediaStore.createDeleteRequest` on Android 11+ and `RecoverableSecurityException` handling on Android 8-10.
- **Theme Settings**: Switch between System, Light, and Dark modes with optional Material You Dynamic Color.
- **Adaptive Monochrome Icon**: Supports themed home screen icons on Android 13+.

## Release Notes

### v1.1
- Version bump (`versionCode = 2`, `versionName = "1.1"`).
- Lazy paginated gallery loading across the entire MediaStore image collection (`40` items per page), in-memory LRU thumbnail cache, and newest-first sort fix.
- Resizable Shape Crop box with corner/edge handles, rule-of-thirds overlay, accurate aspect-ratio math (`1:1` square fix), and expanded presets (`Free`, `1:1`, `Circle`, `4:3`, `3:4`, `16:9`, `9:16`, `3:2`, `2:3`).
- Removed the redundant back button from the top bar.

### v1.0
- Initial release (`versionCode = 1`, `versionName = "1.0"`).
- Swipe navigation (`HorizontalPager`), zoomable canvas, floating rounded HUD, and thumbnail strip.
- Privacy Blur / Markup, Shape Crop, Lasso Crop, and Image Compression tools.
- Multi-step Undo / Redo stack and Hold-to-Compare preview.
- Scoped Storage image deletion from the top menu, EXIF details sheet, slideshow mode, and Material 3 dynamic theming with monochrome adaptive icon.

## Requirements and Build

- **Min SDK**: 26 (Android 8.0)
- **Compile / Target SDK**: 37
- **Tech Stack**: Kotlin, Jetpack Compose, Material 3, AndroidX ExifInterface

Build and test from the project root:

```bash
# Run unit tests
./gradlew :app:testDebugUnitTest

# Build debug APK
./gradlew :app:assembleDebug

# Build release APK
./gradlew :app:assembleRelease
```

## Project Structure

```text
app/src/main/java/com/pingu/image/
├── MainActivity.kt
├── data/
│   ├── model/ImageData.kt
│   └── repository/
│       ├── ImageRepository.kt
│       └── ImageProcessingRepository.kt
└── ui/
    ├── theme/
    └── viewer/
        ├── ImageViewerScreen.kt
        ├── ImageViewerViewModel.kt
        └── components/
            ├── CommonComponents.kt
            ├── CompareControlBar.kt
            ├── ImageCompressDialog.kt
            ├── ImageDetailsSheet.kt
            ├── LassoCropOverlay.kt
            ├── PrivacyMarkupOverlay.kt
            ├── ShapeCropOverlay.kt
            ├── ThemeSettingsDialog.kt
            ├── ThumbnailStrip.kt
            ├── ToolsMenuSheet.kt
            ├── ViewerBottomBar.kt
            ├── ViewerTopBar.kt
            └── ZoomableImageContainer.kt
```
