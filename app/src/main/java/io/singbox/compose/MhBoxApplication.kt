package io.singbox.compose

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import java.io.File

/**
 * Configures the process-wide Coil loader so remote policy-group icons are
 * decoded (PNG and SVG) and kept in a bounded on-disk cache. Cache headers are
 * ignored because icon hosts are frequently slow or unreachable while a VPN
 * profile is active, and an already-seen icon should render without a refetch.
 */
class MhBoxApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components {
                add(SvgDecoder.Factory())
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, ICON_CACHE_DIRECTORY))
                    .maxSizeBytes(ICON_CACHE_MAX_BYTES)
                    .build()
            }
            .respectCacheHeaders(false)
            .build()

    companion object {
        const val ICON_CACHE_DIRECTORY = "proxy-icons"
        private const val ICON_CACHE_MAX_BYTES = 32L * 1024 * 1024
    }
}
