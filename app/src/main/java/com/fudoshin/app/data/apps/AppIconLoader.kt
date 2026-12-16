package com.fudoshin.app.data.apps

import android.content.Context
import android.content.pm.PackageManager
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.fudoshin.app.domain.shorts.ShortsTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Loads app icons off the main thread and keeps recent ones in memory. */
@Singleton
class AppIconLoader @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val cache = LruCache<String, ImageBitmap>(CACHE_SIZE)

    fun cached(packageName: String, sizePx: Int): ImageBitmap? = cache[key(packageName, sizePx)]

    suspend fun load(packageName: String, sizePx: Int): ImageBitmap? {
        cached(packageName, sizePx)?.let { return it }
        val bitmap = withContext(Dispatchers.IO) {
            try {
                // YouTube Shorts show YouTube's icon; their name tells them apart.
                context.packageManager.getApplicationIcon(ShortsTarget.appOf(packageName))
                    .toBitmap(sizePx, sizePx)
                    .asImageBitmap()
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        } ?: return null
        cache.put(key(packageName, sizePx), bitmap)
        return bitmap
    }

    private fun key(packageName: String, sizePx: Int) = "$packageName@$sizePx"

    private companion object {
        const val CACHE_SIZE = 300
    }
}
