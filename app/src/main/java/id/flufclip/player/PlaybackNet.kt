package id.flufclip.player

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.VideoStream
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import androidx.media3.exoplayer.DefaultLivePlaybackSpeedControl
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import okhttp3.ConnectionPool

private val clientParamRegex = Regex("(?:[?&]c=|/c/)([^/&?#]+)")

/** Match each signed media URL's client; YouTube login cookies belong only on YouTube hosts. */
internal fun playbackRequestHeaders(url: String, cookies: String, original: Map<String, String> = emptyMap()): Map<String, String> {
    val target = url.toHttpUrlOrNull()
    val client = clientParamRegex.find(url)?.groupValues?.get(1)
    val agent = when (client) {
        "ANDROID" -> YoutubeParsingHelper.getAndroidUserAgent(Localization.DEFAULT)
        "IOS" -> YoutubeParsingHelper.getIosUserAgent(Localization.DEFAULT)
        "VISIONOS" -> YoutubeParsingHelper.getVisionOsUserAgent(Localization.DEFAULT)
        else -> InnerTubePlayer.AGENT
    }
    return original.filterKeys { key -> sensitiveAccountHeaders.none { it.equals(key, true) } && !key.equals("User-Agent", true) }
        .toMutableMap().apply {
            put("User-Agent", agent)
            put("Referer", "https://www.youtube.com/")
            if (target != null && permitsAccountHeaders(target) && cookies.isNotBlank()) put("Cookie", cookies)
        }
}

internal fun youTubeHttpDataSourceFactory(context: Context): DataSource.Factory =
    ResolvingDataSource.Factory(OkHttpDataSource.Factory(playbackHttpClient)) { spec ->
        spec.withRequestHeaders(playbackRequestHeaders(spec.uri.toString(), YouTubeAuth.getCookies(), spec.httpRequestHeaders))
    }

private val playbackHttpClient = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
    .addNetworkInterceptor(accountHeaderInterceptor)
    .build()

private const val LIVE_DASH_MIN_LOADABLE_RETRY_COUNT = 6

/** A forbidden signed URL must reach the error handler instead of cycling through tracks forever. */
private class YouTubeLoadErrorPolicy(
    minLoadableRetryCount: Int = DEFAULT_MIN_LOADABLE_RETRY_COUNT,
) : DefaultLoadErrorHandlingPolicy(minLoadableRetryCount) {
    override fun getFallbackSelectionFor(options: LoadErrorHandlingPolicy.FallbackOptions,
        info: LoadErrorHandlingPolicy.LoadErrorInfo): LoadErrorHandlingPolicy.FallbackSelection? =
        if ((info.exception as? HttpDataSource.InvalidResponseCodeException)?.responseCode == 403) null
        else super.getFallbackSelectionFor(options, info)

    override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
        if ((info.exception as? HttpDataSource.InvalidResponseCodeException)?.responseCode == 403) {
            if (info.errorCount < 2) 500L else C.TIME_UNSET
        } else super.getRetryDelayMsFor(info)
}

/**
 * ExoPlayer harus memakai UA/header yang sama dengan request InnerTube pembuat URL HLS.
 * Tanpa ini, segmen googlevideo bisa mengembalikan 403 meskipun manifest HLS berhasil dibaca.
 */
internal fun youTubeMediaSourceFactory(
    context: Context,
    dataSourceFactory: DataSource.Factory? = null,
): DefaultMediaSourceFactory =
    DefaultMediaSourceFactory(dataSourceFactory ?: DefaultDataSource.Factory(context, youTubeHttpDataSourceFactory(context)))
        .setLoadErrorHandlingPolicy(YouTubeLoadErrorPolicy())

internal fun liveMediaConfiguration(): MediaItem.LiveConfiguration =
    MediaItem.LiveConfiguration.Builder()
        .setTargetOffsetMs(8_000L)
        .setMinOffsetMs(4_000L)
        .setMaxOffsetMs(20_000L)
        .setMinPlaybackSpeed(0.97f)
        .setMaxPlaybackSpeed(1.03f)
        .build()

/** Live DASH 2K/4K needs ~2 segments of edge headroom so VP9/AV1 chunks do not stall chasing H.264's MPD tail. */
internal fun liveDashMediaConfiguration(): MediaItem.LiveConfiguration =
    MediaItem.LiveConfiguration.Builder()
        .setTargetOffsetMs(10_000L)
        .setMinOffsetMs(4_000L)
        .setMaxOffsetMs(20_000L)
        .setMinPlaybackSpeed(0.97f)
        .setMaxPlaybackSpeed(1.03f)
        .build()

internal fun playbackLoadControl(): LoadControl = DualLoadControl(
    DefaultLoadControl.Builder()
        .setBufferDurationsMsForStreaming(15_000, 30_000, 750, 1_500)
        .setPrioritizeTimeOverSizeThresholdsForStreaming(true)
        .build()
)

@Volatile
internal var dualStreaming = false

private class DualLoadControl(private val normal: DefaultLoadControl) : LoadControl {
    private var filling = false

    // Java interface defaults are not forwarded by Kotlin delegation.
    override fun onPrepared(playerId: PlayerId) {
        filling = false
        normal.onPrepared(playerId)
    }
    override fun onTracksSelected(parameters: LoadControl.Parameters, groups: TrackGroupArray,
        selections: Array<out ExoTrackSelection?>) = normal.onTracksSelected(parameters, groups, selections)
    override fun onStopped(playerId: PlayerId) = normal.onStopped(playerId)
    override fun onReleased(playerId: PlayerId) = normal.onReleased(playerId)
    override fun getAllocator(playerId: PlayerId) = normal.getAllocator(playerId)
    override fun getBackBufferDurationUs(playerId: PlayerId) = normal.getBackBufferDurationUs(playerId)
    override fun retainBackBufferFromKeyframe(playerId: PlayerId) = normal.retainBackBufferFromKeyframe(playerId)
    override fun shouldContinuePreloading(playerId: PlayerId, timeline: Timeline,
        mediaPeriodId: MediaSource.MediaPeriodId, bufferedPositionUs: Long) =
        normal.shouldContinuePreloading(playerId, timeline, mediaPeriodId, bufferedPositionUs)

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        if (!dualStreaming) {
            filling = false
            return normal.shouldContinueLoading(parameters)
        }
        val buffered = parameters.bufferedDurationUs
        filling = buffered < 12_000_000L || (filling && buffered < 24_000_000L)
        return filling
    }

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        if (!dualStreaming) return normal.shouldStartPlayback(parameters)
        val threshold = if (parameters.rebuffering) 3_000_000L else 1_500_000L
        val liveTarget = parameters.targetLiveOffsetUs
        val required = if (liveTarget == C.TIME_UNSET) threshold else minOf(threshold, liveTarget / 2)
        return parameters.bufferedDurationUs >= required * parameters.playbackSpeed
    }
}

internal fun playbackLiveSpeedControl(): DefaultLivePlaybackSpeedControl =
    DefaultLivePlaybackSpeedControl.Builder()
        .setFallbackMinPlaybackSpeed(0.97f)
        .setFallbackMaxPlaybackSpeed(1.03f)
        .setMinUpdateIntervalMs(300L)
        .setProportionalControlFactor(0.1f)
        .setMaxLiveOffsetErrorMsForUnitSpeed(500L)
        .setTargetLiveOffsetIncrementOnRebufferMs(1_000L)
        .setMinPossibleLiveOffsetSmoothingFactor(0.90f)
        .build()

internal fun youTubeHlsSource(
    context: Context,
    url: String,
    mediaId: String? = null,
    isLive: Boolean = false,
    dataSourceFactory: DataSource.Factory? = null,
): MediaSource {
    val item = MediaItem.Builder().setUri(url).apply {
        if (!mediaId.isNullOrBlank()) setMediaId(mediaId)
        if (isLive) setLiveConfiguration(liveMediaConfiguration())
    }.build()
    return HlsMediaSource.Factory(dataSourceFactory ?: DefaultDataSource.Factory(context, youTubeHttpDataSourceFactory(context)))
        .setLoadErrorHandlingPolicy(YouTubeLoadErrorPolicy())
        .createMediaSource(item)
}

/** Live DASH uses a wall-clock re-anchoring parser so YouTube's drifted MPD timestamps stay near live. */
internal fun youTubeLiveDashSource(
    context: Context,
    item: MediaItem,
    extraVideoStreams: List<VideoStream> = emptyList(),
    audioStreams: List<AudioStream> = emptyList(),
): MediaSource {
    val dataSourceFactory = DefaultDataSource.Factory(context, youTubeHttpDataSourceFactory(context))
    val dashSource = DashMediaSource.Factory(dataSourceFactory)
        .setLoadErrorHandlingPolicy(YouTubeLoadErrorPolicy(LIVE_DASH_MIN_LOADABLE_RETRY_COUNT))
        .setManifestParser(YouTubeLiveDashManifestParser(extraVideoStreams, audioStreams = audioStreams))
        .createMediaSource(item)
    val subtitles = item.localConfiguration?.subtitleConfigurations.orEmpty()
    if (subtitles.isEmpty()) return dashSource
    val subtitleFactory = SingleSampleMediaSource.Factory(dataSourceFactory)
        .setLoadErrorHandlingPolicy(YouTubeLoadErrorPolicy())
    val sources = buildList<MediaSource> {
        add(dashSource)
        subtitles.forEach { add(subtitleFactory.createMediaSource(it, C.TIME_UNSET)) }
    }
    return MergingMediaSource(*sources.toTypedArray())
}

internal fun probeYouTubeSegmentAvailable(url: String): Boolean = runCatching {
    val builder = okhttp3.Request.Builder().url(url).get()
    playbackRequestHeaders(url, YouTubeAuth.getCookies()).forEach { (key, value) -> builder.header(key, value) }
    playbackHttpClient.newBuilder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()
        .newCall(builder.build())
        .execute()
        .use { response ->
            response.isSuccessful && response.body?.source()?.request(1) == true
        }
}.getOrDefault(false)

/** DASH remains available when live HLS is missing, and for ordinary videos/replays. */
internal fun youTubeDashSource(
    context: Context,
    url: String,
    mediaId: String? = null,
    dataSourceFactory: DataSource.Factory? = null,
): MediaSource {
    val item = MediaItem.Builder().setUri(url).apply { if (!mediaId.isNullOrBlank()) setMediaId(mediaId) }.build()
    return youTubeDashSource(context, item, dataSourceFactory = dataSourceFactory)
}

internal fun youTubeDashSource(
    context: Context,
    item: MediaItem,
    extraVideoStreams: List<VideoStream> = emptyList(),
    dataSourceFactory: DataSource.Factory? = null,
): MediaSource {
    val resolvedFactory = dataSourceFactory ?: DefaultDataSource.Factory(context, youTubeHttpDataSourceFactory(context))
    val dashSource = DashMediaSource.Factory(resolvedFactory)
        .setLoadErrorHandlingPolicy(YouTubeLoadErrorPolicy())
        .setManifestParser(
            YouTubeLiveDashManifestParser(
                extraVideoStreams = extraVideoStreams,
                probeSegmentAvailable = ::probeYouTubeSegmentAvailable,
            ),
        )
        .createMediaSource(item)
    val subtitles = item.localConfiguration?.subtitleConfigurations.orEmpty()
    if (subtitles.isEmpty()) return dashSource
    val subtitleFactory = SingleSampleMediaSource.Factory(resolvedFactory)
        .setLoadErrorHandlingPolicy(YouTubeLoadErrorPolicy())
    val sources = buildList<MediaSource> {
        add(dashSource)
        subtitles.forEach { add(subtitleFactory.createMediaSource(it, C.TIME_UNSET)) }
    }
    return MergingMediaSource(*sources.toTypedArray())
}
