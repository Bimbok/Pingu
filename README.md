<div align="center">

<img src="assets/logo.svg" alt="Pingu Logo" width="112" height="112" />

# Pingu

Lightweight Android image viewer and quick-edit utility built with Kotlin, Jetpack Compose, and Material 3 (~1.5 MB release APK).

---

## Capabilities

### Browsing and Organization

**Fluid Navigation** — Horizontal swiping (`HorizontalPager`) with adjacent-page preview preloading, pinch-to-zoom, pan, double-tap zoom, and tap-to-toggle immersive HUD.

**Paginated Gallery and Thumbnail Strip** — Incremental MediaStore loading (40 items per page) backed by an in-memory LRU thumbnail cache.

**Album Browsing** — Browse device folders including Camera, Screenshots, and Downloads via a visual cover-grid sheet with paginated folder filtering.

**Sorting** — Order gallery and album views by Newest First, Oldest First, or Filename.

**Favorites** — Toggle favorites directly from the viewer top bar and filter the gallery to show only favorited images, stored locally without a database.

**Slideshow** — Configurable playback with 2, 3, 5, or 10 second intervals, shuffle, and repeat controls.

**Intent and Picker Support** — Open images via Android `VIEW` / `SEND` intents or select photos through the system Photo Picker.

---

### Editing and Adjustments

**Color Adjustments** — Live `ColorMatrix` preview for Brightness, Contrast, and Saturation with full Undo/Redo and Hold-to-Compare support.

**Quick Transforms** — Instant Rotate Left, Rotate Right, Flip Horizontal, and Reset View controls in the floating bottom bar.

**Privacy Blur and Markup** — Paint blur, pixelate mosaic, pen, or highlighter strokes with adjustable brush size, color palette, stroke undo, and clear.

**Shape Crop** — Resizable corner and edge handles, rule-of-thirds overlay, aspect-ratio locking, and presets (`Free`, `1:1`, `Circle`, `4:3`, `3:4`, `16:9`, `9:16`, `3:2`, `2:3`).

**Lasso Crop** — Freehand path cropping directly on the image canvas.

**Edit History and Comparison** — Up to 10 steps of Undo/Redo history, a floating compare control bar, and long-press on the canvas to preview the original image.

---

### Export, Metadata, and File Management

**Export and Compression** — Presets (`High`, `Medium`, `Low`, `Custom`), exact Width x Height resizing with optional aspect lock, `JPEG` / `PNG` / `WebP` output formats, and optional EXIF/GPS metadata removal.

**Image Details** — Modal bottom sheet displaying file specs and EXIF attributes (dimensions, megapixels, size, camera settings, timestamp, and GPS coordinates) with one-tap clipboard copy.

**Share, Wallpaper, and Delete** — Export transformed or edited images via `FileProvider` for sharing and wallpaper actions, or delete files via Scoped Storage (`MediaStore.createDeleteRequest` on Android 11+ and `RecoverableSecurityException` handling on Android 8–10).

**Theming** — System, Light, and Dark modes with optional Material You Dynamic Color and a monochrome adaptive launcher icon (Android 13+).

---

## Changelog

| Version | Highlights |
| :--- | :--- |
| **1.3** | Added Brightness/Contrast/Saturation adjustments (`ColorMatrix`), extended export controls (exact dimensions, JPEG/PNG/WebP, optional EXIF/GPS removal), MediaStore album browsing, Favorites with local persistence, configurable Slideshow controls (2/3/5/10s, shuffle, repeat), gallery sorting (newest, oldest, filename), `FileProvider` export for edited share/wallpaper actions, persisted preferences, and modular component refactoring. |
| **1.1** | Added lazy paginated MediaStore gallery loading (40 items/page), LRU thumbnail cache, resizable Shape Crop handles with rule-of-thirds guides and aspect-ratio presets, and top bar cleanup. |
| **1.0** | Initial release with `HorizontalPager` navigation, zoomable canvas, Privacy Blur/Markup, Shape Crop, Lasso Crop, Compression dialog, 10-step Undo/Redo, Hold-to-Compare, EXIF details sheet, Scoped Storage delete, and Material 3 dynamic theming. |

---

## Requirements and Build

**Min SDK:** 26 (Android 8.0) &nbsp;|&nbsp; **Compile / Target SDK:** 37 &nbsp;|&nbsp; **Stack:** Kotlin, Jetpack Compose, Material 3, AndroidX ExifInterface

</div>

```bash
# Run unit tests
./gradlew :app:testDebugUnitTest

# Build debug APK
./gradlew :app:assembleDebug

# Build release APK
./gradlew :app:assembleRelease
```

<div align="center">

## Project Structure

</div>

```text
app/src/main/java/com/pingu/image/
├── MainActivity.kt
├── data/
│   ├── model/
│   │   └── ImageData.kt
│   └── repository/
│       ├── GalleryLogic.kt
│       ├── ImageProcessingRepository.kt
│       ├── ImageRepository.kt
│       └── ViewerPreferences.kt
└── ui/
    ├── theme/
    │   ├── Color.kt
    │   ├── Theme.kt
    │   └── Type.kt
    └── viewer/
        ├── ImageViewerScreen.kt
        ├── ImageViewerViewModel.kt
        ├── ViewerActions.kt
        └── components/
            ├── AlbumsSheet.kt
            ├── ColorAdjustOverlay.kt
            ├── CommonComponents.kt
            ├── CompareControlBar.kt
            ├── GalleryDialogs.kt
            ├── ImageCompressDialog.kt
            ├── ImageDetailsSheet.kt
            ├── LassoCropOverlay.kt
            ├── PrivacyMarkupOverlay.kt
            ├── ShapeCropGeometry.kt
            ├── ShapeCropOverlay.kt
            ├── ThemeSettingsDialog.kt
            ├── ThumbnailStrip.kt
            ├── ToolsMenuSheet.kt
            ├── ViewerBottomBar.kt
            ├── ViewerTopBar.kt
            └── ZoomableImageContainer.kt
```
