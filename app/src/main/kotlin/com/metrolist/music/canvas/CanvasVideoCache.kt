@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.metrolist.music.canvas

import android.content.Context
import android.net.Uri
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import java.io.File

/**
 * On-disk cache for canvas video files. Only the resolved URLs were cached before, so every song start
 * downloaded the whole loop again.
 */
object CanvasVideoCache {
    private const val TAG = "Canvas"
    private const val DEFAULT_MAX_BYTES = 256L * 1024 * 1024

    @Volatile
    var MAX_BYTES = DEFAULT_MAX_BYTES

    @Volatile
    private var cache: SimpleCache? = null

    private fun cache(context: Context): SimpleCache =
        cache ?: synchronized(this) {
            cache ?: SimpleCache(
                File(context.applicationContext.filesDir, "canvas_video"),
                LeastRecentlyUsedCacheEvictor(MAX_BYTES),
                StandaloneDatabaseProvider(context.applicationContext),
            ).also { cache = it }
        }

    /** Updates the max cache size and recreates the underlying cache so the new limit takes effect. */
    fun setMaxBytes(maxBytes: Long) {
        synchronized(this) {
            MAX_BYTES = maxBytes
            // Release the old cache to free its folder lock before replacing it, otherwise creating
            // a new SimpleCache on the same folder throws IllegalStateException.
            cache?.release()
            cache = null
        }
    }

    /** Bytes currently on disk. Opens the cache on first use, so call off the main thread. */
    fun size(context: Context): Long = cache(context).cacheSpace

    /** Removes every cached video (blocking). */
    fun clear(context: Context) {
        val cache = cache(context)
        cache.keys.toList().forEach { cache.removeResource(it) }
    }

    fun dataSourceFactory(context: Context): CacheDataSource.Factory =
        CacheDataSource.Factory()
            .setCache(cache(context))
            .setUpstreamDataSourceFactory(
                DefaultHttpDataSource.Factory()
                    .setConnectTimeoutMs(12_000)
                    .setReadTimeoutMs(18_000)
                    .setAllowCrossProtocolRedirects(true),
            )
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    /** Downloads the whole video into the cache (blocking). HLS playlists are cached as they play instead. */
    fun prefetch(context: Context, url: String) {
        if (url.contains("m3u8", ignoreCase = true)) return
        try {
            val source = dataSourceFactory(context).createDataSource()
            CacheWriter(source, DataSpec(Uri.parse(url)), null, null).cache()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Canvas video prefetch failed")
        }
    }
}
