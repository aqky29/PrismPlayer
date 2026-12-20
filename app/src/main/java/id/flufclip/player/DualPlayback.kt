package id.flufclip.player

import android.content.Context
import android.util.Log
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import kotlinx.coroutines.delay

internal fun DualTabModel.isVideoVisible(slotId: Int, watchOpen: Boolean, inPip: Boolean): Boolean =
    when {
        inPip -> slotId == focusedSlot
        !watchOpen -> false
        else -> fullscreenSlot == null || fullscreenSlot == slotId
    }

internal fun dualVideoBudget(estimate: Long, focused: Boolean, fixedPeerRate: Int?): Int {
    // Leave headroom for throughput fluctuations and both audio tracks.
    val available = (estimate * 8 / 10 - 256_000).coerceAtLeast(0)
    val share = if (fixedPeerRate != null && fixedPeerRate > 0) available - fixedPeerRate
        else available * (if (focused) 60 else 40) / 100
    return (share / 100_000).coerceIn(2, 20_000).toInt() * 100_000
}

internal class DualBitrateLimit {
    private var limit = Int.MAX_VALUE
    private var stableSamples = 0
    private var low = false

    fun update(budget: Int, bufferedMs: Long, playingRate: Int, live: Boolean): Int {
        val critical = bufferedMs < 3_000
        // Only step down once per low-buffer episode, including prolonged stalls.
        if (critical && !low && playingRate > 0) {
            limit = minOf(limit, (playingRate * 0.7).toInt().coerceAtLeast(200_000))
            low = true
        }
        if (bufferedMs >= 6_000) low = false
        // A live stream near its edge may never have 15s available.
        stableSamples = if (bufferedMs >= (if (live) 6_000 else 15_000)) stableSamples + 1 else 0
        if (stableSamples >= 5 && budget > limit) {
            limit = minOf(budget, limit + maxOf(200_000, limit / 4))
            stableSamples = 0
        }
        limit = minOf(limit, budget)
        return limit
    }
}

internal suspend fun balanceDualPlayback(
    context: Context, controller: DualTabController, primary: ExoPlayer, secondary: ExoPlayer,
) {
    val meter = DefaultBandwidthMeter.getSingletonInstance(context.applicationContext)
    val players = listOf(primary, secondary)
    val original = players.map { it.trackSelectionParameters.maxVideoBitrate }
    val limits = arrayOfNulls<DualBitrateLimit>(2)

    fun applyLimit(index: Int, rate: Int) {
        val player = players[index]
        val params = player.trackSelectionParameters
        if (params.maxVideoBitrate != rate) {
            player.trackSelectionParameters = params.buildUpon().setMaxVideoBitrate(rate).build()
        }
    }

    fun restore(index: Int) {
        if (limits[index] == null) return
        limits[index] = null
        if (index == 0 || PlaybackSessionHost.currentSecondaryPlayer() === secondary) {
            applyLimit(index, original[index])
        }
    }

    fun automatic(index: Int): Boolean {
        val state = controller.trackStateFor(index + 1)
        return state.qualityMode == "auto" && state.quality == null && !state.forceDirectPlayback
    }

    try {
        while (PlaybackSessionHost.currentSecondaryPlayer() === secondary) {
            dualStreaming = players.all {
                it.playWhenReady && (it.playbackState == Player.STATE_READY || it.playbackState == Player.STATE_BUFFERING)
            }
            val estimate = meter.bitrateEstimate
            for ((i, player) in players.withIndex()) {
                if (!dualStreaming || !automatic(i)) {
                    restore(i)
                    continue
                }
                val peer = 1 - i
                val fixedRate = if (automatic(peer)) null else players[peer].videoFormat?.bitrate
                val budget = dualVideoBudget(estimate, controller.model.focusedSlot == i + 1, fixedRate)
                val limiter = limits[i] ?: DualBitrateLimit().also { limits[i] = it }
                val rate = player.videoFormat?.bitrate ?: -1
                val buffered = player.totalBufferedDuration
                val cap = limiter.update(budget, buffered, rate, player.isCurrentMediaItemLive)
                applyLimit(i, minOf(original[i], cap))
                Log.d("FlufPlayback-${i + 1}", "estimate=$estimate cap=$cap bitrate=$rate bufferedMs=$buffered")
            }
            delay(1_000)
        }
    } finally {
        dualStreaming = false
        restore(0)
        restore(1)
    }
}
