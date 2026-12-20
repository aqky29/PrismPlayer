package id.flufclip.player

import android.app.ActivityManager
import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class FlufApp : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader {
        val manager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(memory)
        val lowRam = manager.isLowRamDevice || memory.totalMem in 1L..(4L shl 30)
        return ImageLoader.Builder(this)
            .memoryCache {
                val cache = MemoryCache.Builder(this)
                // The large playback heap should not set the thumbnail cache budget on low-RAM devices.
                if (lowRam) cache.maxSizeBytes(8 * 1024 * 1024)
                else cache.maxSizePercent(0.30)
                cache.strongReferencesEnabled(true).build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(250L * 1024 * 1024)
                    .build()
            }
            .okHttpClient {
                OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(20, TimeUnit.SECONDS)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(if (lowRam) 0 else 150)
            .build()
    }
}
