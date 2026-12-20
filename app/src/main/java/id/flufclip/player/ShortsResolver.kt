package id.flufclip.player

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.stream.StreamInfo

/**
 * Cache hasil [VideoRepository.resolve] dan [ShortsFeed.fetchMeta] untuk Shorts.
 * Short berikutnya di-resolve lebih dulu selagi Short sekarang diputar, sementara halaman aktif
 * diprioritaskan agar tidak antre di belakang prefetch lama saat scroll cepat.
 */
internal class ShortsResolver(parent: CoroutineScope, private val context: Context) {
    private val scope = CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext.job))
    private val infos = mutableStateMapOf<String, StreamInfo>()
    private val metas = mutableStateMapOf<String, ShortsMeta>()
    private val stamps = HashMap<String, Long>()
    private val errors = mutableStateMapOf<String, String>()
    private val jobs = HashMap<String, Deferred<StreamInfo>>()
    private val resolvingKeys = HashSet<String>()
    private val priorityKeys = HashSet<String>()
    private val metaJobs = HashMap<String, Deferred<ShortsMeta?>>()
    private val order = ArrayDeque<String>()
    private val prefetchGate = Semaphore(2)
    private val metaGate = Semaphore(2)

    /** URL stream kedaluwarsa setelah beberapa jam; hasil lebih tua dari [TTL_MS] dianggap tidak ada. */
    fun info(url: String): StreamInfo? {
        val key = videoKey(url)
        val info = infos[key] ?: return null
        return if (System.currentTimeMillis() - (stamps[key] ?: 0L) > TTL_MS) null else info
    }

    fun meta(url: String): ShortsMeta? = metas[videoKey(url)]

    fun error(url: String): String? = errors[videoKey(url)]

    /** Batalkan job prefetch & metadata di luar jendela aktif agar scroll cepat tidak menyumbat antrean. */
    fun retainWindow(keepUrls: Collection<String>, keepMetaUrls: Collection<String> = keepUrls) {
        val keep = keepUrls.mapTo(HashSet(), ::videoKey)
        val staleJobs = jobs.keys.filter { it !in keep }
        for (key in staleJobs) {
            priorityKeys.remove(key)
            jobs.remove(key)?.cancel()
        }
        val keepMeta = keepMetaUrls.mapTo(HashSet(), ::videoKey)
        val staleMeta = metaJobs.keys.filter { it !in keepMeta }
        for (key in staleMeta) {
            metaJobs.remove(key)?.cancel()
        }
    }

    /** Mulai me-resolve di latar belakang bila belum ada di cache. */
    fun prefetch(url: String, includeMeta: Boolean = true) {
        start(url, priority = false, includeMeta = includeMeta)
    }

    /** Hasil dari cache bila ada, kalau tidak langsung resolve dengan prioritas (tanpa menunggu antrean prefetch). */
    suspend fun await(url: String): StreamInfo {
        prefetchMeta(url)
        return info(url) ?: start(url, priority = true, includeMeta = true).await()
    }

    /** Buang hasil di cache agar resolve berikutnya mengambil yang baru. */
    fun evict(url: String) {
        val key = videoKey(url)
        infos.remove(key); metas.remove(key); stamps.remove(key); order.remove(key)
        priorityKeys.remove(key)
        jobs.remove(key)?.cancel()
        metaJobs.remove(key)?.cancel()
        VideoRepository.evict(url)
    }

    fun fail(url: String, message: String) { errors[videoKey(url)] = message }

    /** Buang hasil gagal lalu coba lagi. */
    fun retry(url: String) {
        val key = videoKey(url)
        errors.remove(key)
        priorityKeys.remove(key)
        jobs.remove(key)?.cancel()
        VideoRepository.evict(url)
        start(url, priority = true)
        prefetchMeta(url)
    }

    private fun prefetchMeta(url: String) {
        val key = videoKey(url)
        if (metas.containsKey(key) || metaJobs.containsKey(key)) return
        lateinit var job: Deferred<ShortsMeta?>
        job = scope.async {
            try {
                val meta = metaGate.withPermit {
                    withContext(Dispatchers.IO) { ShortsFeed.fetchMeta(key) }
                }
                if (meta != null) metas[key] = meta
                meta
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } finally {
                if (metaJobs[key] === job) metaJobs.remove(key)
            }
        }
        metaJobs[key] = job
    }

    private fun start(url: String, priority: Boolean, includeMeta: Boolean = true): Deferred<StreamInfo> {
        val key = videoKey(url)
        if (includeMeta) prefetchMeta(url)
        info(url)?.let { return CompletableDeferred(it) }
        val existing = jobs[key]
        if (existing != null) {
            // Jika halaman aktif meminta video yang masih antre di semaphore prefetch, batalkan prefetch-nya dan langsung jalankan prioritas.
            if (!priority || key in priorityKeys || key in resolvingKeys) return existing
            jobs.remove(key)?.cancel()
        }
        errors.remove(key)
        if (priority) priorityKeys.add(key)
        lateinit var job: Deferred<StreamInfo>
        job = scope.async {
            try {
                val info = if (priority) {
                    resolvingKeys.add(key)
                    try {
                        VideoRepository.resolve(url, context)
                    } finally {
                        resolvingKeys.remove(key)
                    }
                } else {
                    prefetchGate.withPermit {
                        resolvingKeys.add(key)
                        try {
                            VideoRepository.resolve(url, context)
                        } finally {
                            resolvingKeys.remove(key)
                        }
                    }
                }
                infos[key] = info
                stamps[key] = System.currentTimeMillis()
                order.remove(key); order.addLast(key)
                while (order.size > MAX_CACHED) {
                    order.removeFirst().let {
                        infos.remove(it)
                        metas.remove(it)
                        stamps.remove(it)
                    }
                }
                info
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { errors[key] = e.message ?: "failed to load"; throw e }
            finally {
                if (jobs[key] === job) {
                    jobs.remove(key)
                    priorityKeys.remove(key)
                }
            }
        }
        jobs[key] = job
        return job
    }

    private companion object { const val MAX_CACHED = 16; const val TTL_MS = 30 * 60 * 1000L }
}
