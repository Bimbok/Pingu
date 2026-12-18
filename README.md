<div align="center">

<img src="assets/logo.svg" alt="Pingu Logo" width="112" height="112" />

# Pingu

Lightweight Android image viewer and quick-edit utility built with Kotlin, Jetpack Compose, and Material 3 (~1.5 MB release APK).

---

## Capabilities

### Browsing and Organization

**Fluid Navigation** — Horizontal swiping (`HorizontalPager`) with adjacent-page preview preloading, pinch-to-zoom, pan, double-tap zoom, and tap-to-toggle immersive HUD.

**Paginated Gallery and Thumbnail Strip** — Incremental MediaStore loading (40 items per page) backed by an in-memory LRU thumbnail cache.

**Album Browsing** — Browse device folders including Camera, Screenshots, and Downloads from the top overflow menu via a visual cover-grid sheet with paginated folder filtering.

**Sorting** — Order gallery and album views by Newest First, Oldest First, or Filename.

**Favorites** — Toggle favorites from the floating bottom bar and filter the gallery to show only favorited images, stored locally without a database.

**Slideshow** — Configurable playback with 2, 3, 5, or 10 second intervals, shuffle, and repeat controls.

**Intent and Picker Support** — Open images via Android `VIEW` / `SEND` intents or select photos through the system Photo Picker.

---

### Editing, Filters, and Adjustments

**Document and Photo Filters** — Full-featured filter workspace with Document cleanup (`Doc Clean`, `Magic Color`, `Doc B&W`, `Grayscale`, `Sharpen`) and Photo (`Vivid`, `Contrast`, `Warm`, `Cool`, `Sepia`, `Invert`) presets, live mini-thumbnails, intensity slider, and press-and-hold comparison.

**Color Adjustments** — Live `ColorMatrix` preview for Brightness, Contrast, and Saturation with full Undo/Redo and Hold-to-Compare support.

**Transforms in Tools** — `Rotate Left`, `Rotate Right`, and `Mirror` integrated into the Tools sheet with full Undo/Redo and Hold-to-Compare support.

**Watermark** — Add custom text watermarks in tiled diagonal grid or draggable single-stamp mode with color swatches, automatic contrast shadows, and live Size, Opacity, and Angle sliders.

**Mark, Write, and Blur** — Annotate images using freehand Pen, Highlighter Mark, draggable multi-line Text notes (with optional contrasting label background), Arrow callouts, Box frames, Privacy Blur, and Pixelate mosaic with unified Undo and Clear.

**Shape Crop** — Resizable corner and edge handles, rule-of-thirds overlay, aspect-ratio locking, and presets (`Free`, `Rounded` with adjustable Border Radius slider, `1:1`, `Circle`, `4:3`, `3:4`, `16:9`, `9:16`, `3:2`, `2:3`).

**Lasso Crop** — Freehand path cropping directly on the image canvas.

**Transparency Support** — Circle, Rounded, and Lasso crops produce true alpha transparency (automatically exported as PNG on save/share and displayed over a dark checkerboard in the viewer).

**Edit History and Comparison** — Up to 10 steps of Undo/Redo history across edits and transforms, a floating compare control bar, and long-press on the canvas to preview the original image.

---

### Export, Metadata, and File Management

**Contextual Save and Overwrite** — When an image is modified, a rounded **Save to Gallery** button appears below the top bar; tap to save a copy to `Pictures/Pingu`, or long-press for a bottom sheet to **Save a copy** or **Override current image** via Scoped Storage write requests.

**Export and Compression** — Presets (`High`, `Medium`, `Low`, `Custom`), exact Width x Height resizing with optional aspect lock, `JPEG` / `PNG` / `WebP` output formats, and optional EXIF/GPS metadata removal.

**Image Details** — Accessible from the top overflow menu, showing file specs and EXIF attributes (dimensions, megapixels, size, camera settings, timestamp, and GPS coordinates) with one-tap clipboard copy.

**Share, Wallpaper, and Delete** — Quick **Share** and **Delete** buttons in the bottom bar, **Use as Wallpaper** in the top 3-dot overflow menu, `FileProvider` export for transformed or edited images, and Scoped Storage deletion (`MediaStore.createDeleteRequest` on Android 11+ and `RecoverableSecurityException` handling on Android 8–10).

**Theming** — System, Light, and Dark modes with optional Material You Dynamic Color, a rounded 3-dot overflow menu, and a monochrome adaptive launcher icon (Android 13+).

---

## Changelog

| Version | Highlights |
| :--- | :--- |
| **1.5** | Added **Watermark** tool (custom text, tiled diagonal or draggable single-stamp placement, color palette, automatic contrast shadow, Size, Opacity, and Angle sliders); upgraded Blur / Markup into **Mark & Write** (`Pen`, `Mark`, draggable/editable `Text` notes with optional label background, `Arrow`, `Box`, `Blur`, `Pixel`); extracted reusable color swatch and compact slider components; removed duplicate Wallpaper button from Tools sheet; fixed HUD hiding during watermark editing and short-drag Arrow crash. |
| **1.4** | Added Document and Photo Filters (`Doc Clean`, `Magic Color`, `Doc B&W`, `Grayscale`, `Sharpen`, `Vivid`, `Contrast`, `Warm`, `Cool`, `Sepia`, `Invert`) with intensity slider; added **Rounded** crop mode with adjustable Border Radius; fixed PNG transparency preservation on Circle, Rounded, and Lasso crops; added contextual floating Save button with tap-to-copy and long-press overwrite sheet; streamlined top/bottom bars and rounded 3-dot menu; added Undo/Redo support for Rotate Left, Rotate Right, and Mirror. |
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
│       ├── ImageFilterEngine.kt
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
            ├── FilterOverlay.kt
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
            ├── WatermarkOverlay.kt
            └── ZoomableImageContainer.kt
```
