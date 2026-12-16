package com.pingu.image.data.repository

import android.content.Context
import com.pingu.image.data.model.GallerySortOrder
import com.pingu.image.data.model.SlideshowConfig
import com.pingu.image.ui.viewer.components.ThemeMode

internal class ViewerPreferences(context: Context) {

    private val prefs = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun loadFavoriteUris(): Set<String> =
        prefs.getStringSet(KEY_FAVORITE_URIS, emptySet())?.toSet() ?: emptySet()

    fun saveFavoriteUris(uris: Set<String>) {
        prefs.edit().putStringSet(KEY_FAVORITE_URIS, HashSet(uris)).apply()
    }

    fun loadSortOrder(): GallerySortOrder =
        prefs.getString(KEY_GALLERY_SORT_ORDER, null).let { saved ->
            GallerySortOrder.entries.firstOrNull { it.name == saved } ?: GallerySortOrder.NEWEST_FIRST
        }

    fun saveSortOrder(order: GallerySortOrder) {
        prefs.edit().putString(KEY_GALLERY_SORT_ORDER, order.name).apply()
    }

    fun loadSlideshowConfig(): SlideshowConfig = SlideshowConfig(
        intervalSeconds = prefs.getInt(KEY_SLIDESHOW_INTERVAL, 3)
            .takeIf { it in SlideshowConfig.INTERVAL_CHOICES } ?: 3,
        shuffle = prefs.getBoolean(KEY_SLIDESHOW_SHUFFLE, false),
        repeat = prefs.getBoolean(KEY_SLIDESHOW_REPEAT, true)
    )

    fun saveSlideshowConfig(config: SlideshowConfig) {
        prefs.edit()
            .putInt(KEY_SLIDESHOW_INTERVAL, config.intervalSeconds)
            .putBoolean(KEY_SLIDESHOW_SHUFFLE, config.shuffle)
            .putBoolean(KEY_SLIDESHOW_REPEAT, config.repeat)
            .apply()
    }

    fun loadThemeMode(): ThemeMode =
        prefs.getString(KEY_THEME_MODE, null).let { saved ->
            ThemeMode.entries.firstOrNull { it.name == saved } ?: ThemeMode.SYSTEM
        }

    fun saveThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun loadDynamicColorEnabled(): Boolean =
        prefs.getBoolean(KEY_DYNAMIC_COLOR, true)

    fun saveDynamicColorEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "pingu_settings"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_DYNAMIC_COLOR = "dynamic_color"
        const val KEY_FAVORITE_URIS = "favorite_uris"
        const val KEY_GALLERY_SORT_ORDER = "gallery_sort_order"
        const val KEY_SLIDESHOW_INTERVAL = "slideshow_interval_seconds"
        const val KEY_SLIDESHOW_SHUFFLE = "slideshow_shuffle"
        const val KEY_SLIDESHOW_REPEAT = "slideshow_repeat"
    }
}
