package com.pill.island

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

class AppInfo(val name: String, val icon: ImageBitmap?)

/** App names and icons at the size the pill draws them. Loads from disk, so use it off the main thread. */
class AppCatalog(private val context: Context, cacheSize: Int = 24) {
    private val packageManager = context.packageManager
    private val cache = LruCache<String, AppInfo>(cacheSize)
    private val glyphs = LruCache<Pair<String, Int>, ImageBitmap>(24)
    private val iconPixels = (ICON_DP * context.resources.displayMetrics.density).toInt()

    fun find(packageName: String, fallbackIcon: Icon? = null): AppInfo {
        cache[packageName]?.let { return it }
        val info = try {
            val application = packageManager.getApplicationInfo(packageName, 0)
            AppInfo(
                name = packageManager.getApplicationLabel(application).toString(),
                icon = packageManager.getApplicationIcon(application).toImage(),
            )
        } catch (_: PackageManager.NameNotFoundException) {
            // Apps without a launcher icon aren't visible to Pill. Use the status bar icon.
            AppInfo(
                name = packageName.substringAfterLast('.'),
                icon = fallbackIcon?.loadDrawable(context)
                    ?.apply { setTint(Color.WHITE) }?.toImage(),
            )
        }
        cache.put(packageName, info)
        return info
    }

    /** A small single-colour icon from another app's resources, or null if it can't be loaded. */
    fun glyph(packageName: String, resource: Int): ImageBitmap? {
        val key = packageName to resource
        glyphs[key]?.let { return it }
        return Icon.createWithResource(packageName, resource).loadDrawable(context)
            ?.toImage()?.also { glyphs.put(key, it) }
    }

    private fun Drawable.toImage(): ImageBitmap = toBitmap(iconPixels, iconPixels).asImageBitmap()

    private companion object {
        const val ICON_DP = 24
    }
}
