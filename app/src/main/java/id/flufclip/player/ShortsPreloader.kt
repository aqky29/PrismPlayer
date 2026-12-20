package id.flufclip.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.preload.PreloadException
import androidx.media3.exoplayer.source.preload.PreloadMediaSource
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Disk cache LRU khusus Shorts ([SimpleCache] ~150 MB di `cacheDir/shorts_media_cache`).
 * Dipisahkan dari video panjang Watch agar cache Shorts tidak cepat tergusur.
 */
internal object ShortsMediaCache {
    private const val MAX_CACHE_BYTES = 150L * 1024L * 1024L

    @Volatile
    private var cache: SimpleCache? = null

    @Volatile
    private var initialized = false

    private fun obtain(context: Context): SimpleCache? {
        if (initialized) return cache
        return synchronized(this) {
            if (!initialized) {
                val appContext = context.applicationContext
                cache = runCatching {
                    val dir = File(appContext.cacheDir, "shorts_media_cache")
                    SimpleCache(
                        dir,
                        LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
                        StandaloneDatabaseProvider(appContext),
                    )
                }.getOrNull()
                initialized = true
            }
            cache
        }
    }

    fun dataSourceFactory(context: Context): DataSource.Factory {
        val appContext = context.applicationContext
        val upstream = DefaultDataSource.Factory(appContext, youTubeHttpDataSourceFactory(appContext))
        val simpleCache = obtain(appContext) ?: return upstream
        return CacheDataSource.Factory()
            .setCache(simpleCache)
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }
}

/**
 * Preloader paralel untuk Shorts berikutnya menggunakan Media3 [PreloadMediaSource].
 * Menyiapkan manifest, memilih trek, dan mem-buffer beberapa detik pertama di RAM + [ShortsMediaCache]
 * selagi Short saat ini sedang diputar, tanpa menunggu Short aktif selesai di-buffer.
 */
internal class ShortsPreloader(
    context: Context,
    private val player: ExoPlayer,
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val entries = LinkedHashMap<String, Entry>()
    private var activeHandedOff: PreloadMediaSource? = null

    private class Entry(
        val source: PreloadMediaSource,
        val ready: AtomicBoolean = AtomicBoolean(false),
        val failed: AtomicBoolean = AtomicBoolean(false),
    )

    fun isReady(key: String): Boolean {
        val entry = entries[key] ?: return false
        return entry.ready.get() && !entry.failed.get()
    }

    fun preload(info: StreamInfo, maxVideoHeight: Int) {
        val key = videoKey(info.url)
        val existing = entries[key]
        if (existing != null && !existing.failed.get()) return
        if (existing != null) {
            entries.remove(key)?.source?.releasePreloadMediaSource()
        }
        val trackSelector = player.trackSelector ?: return
        val capabilities = Array(player.rendererCount) { index -> player.getRenderer(index).capabilities }
        val bandwidthMeter = DefaultBandwidthMeter.getSingletonInstance(appContext)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(3_000, 6_000, 500, 1_000)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        runCatching {
            val (stream, audio) = pickStreams(info, maxVideoHeight)
            val baseSource = shortSource(appContext, info, stream, audio)
            lateinit var entry: Entry
            val control = object : PreloadMediaSource.PreloadControl {
                override fun onSourcePrepared(mediaSource: PreloadMediaSource): Boolean = true

                override fun onTracksSelected(mediaSource: PreloadMediaSource): Boolean = true

                override fun onContinueLoadingRequested(
                    mediaSource: PreloadMediaSource,
                    bufferedDurationUs: Long,
                ): Boolean {
                    if (bufferedDurationUs >= READY_DURATION_US) {
                        entry.ready.set(true)
                    }
                    return bufferedDurationUs < TARGET_PRELOAD_DURATION_US
                }

                override fun onUsedByPlayer(mediaSource: PreloadMediaSource) = Unit

                override fun onLoadedToTheEndOfSource(mediaSource: PreloadMediaSource) {
                    entry.ready.set(true)
                }

                override fun onLoadingUnableToContinue(mediaSource: PreloadMediaSource): Boolean = false

                override fun onPreloadError(error: PreloadException, mediaSource: PreloadMediaSource) {
                    entry.failed.set(true)
                    mainHandler.post {
                        if (entries[key]?.source === mediaSource) {
                            entries.remove(key)
                            mediaSource.releasePreloadMediaSource()
                        }
                    }
                }
            }
            val factory = PreloadMediaSource.Factory(
                youTubeMediaSourceFactory(appContext, ShortsMediaCache.dataSourceFactory(appContext)),
                control,
                trackSelector,
                bandwidthMeter,
                capabilities,
                loadControl,
                player.playbackLooper,
            )
            val preloadSource = factory.createMediaSource(baseSource)
            entry = Entry(preloadSource)
            entries[key] = entry
            preloadSource.preload(0L)
            while (entries.size > MAX_PRELOAD_SOURCES) {
                val oldestKey = entries.keys.firstOrNull { it != key } ?: break
                entries.remove(oldestKey)?.source?.releasePreloadMediaSource()
            }
        }
    }

    /** Ambil [PreloadMediaSource] siap pakai sekali saja untuk diserahkan ke [ExoPlayer]. */
    fun take(key: String): PreloadMediaSource? {
        val entry = entries.remove(key) ?: return null
        if (entry.failed.get()) {
            entry.source.releasePreloadMediaSource()
            return null
        }
        return entry.source
    }

    /**
     * Panggil tepat setelah [ExoPlayer.setMediaSource] mengganti sumber aktif, agar [PreloadMediaSource]
     * sebelumnya bisa melepas alokasi preload-nya setelah dilepas oleh player.
     */
    fun onActiveSourceChanged(newActivePreload: PreloadMediaSource?) {
        val previous = activeHandedOff
        activeHandedOff = newActivePreload
        if (previous != null && previous !== newActivePreload) {
            previous.releasePreloadMediaSource()
        }
    }

    fun retain(keepKeys: Set<String>) {
        val stale = entries.keys.filter { it !in keepKeys }
        for (key in stale) {
            entries.remove(key)?.source?.releasePreloadMediaSource()
        }
    }

    fun evict(key: String) {
        entries.remove(key)?.source?.releasePreloadMediaSource()
    }

    fun clear() {
        val all = entries.values.toList()
        entries.clear()
        for (entry in all) {
            entry.source.releasePreloadMediaSource()
        }
        activeHandedOff?.releasePreloadMediaSource()
        activeHandedOff = null
    }

    private companion object {
        const val MAX_PRELOAD_SOURCES = 1
        const val READY_DURATION_US = 1_000_000L
        const val TARGET_PRELOAD_DURATION_US = 3_000_000L
    }
}
