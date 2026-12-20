package id.flufclip.player

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

internal data class DualTabSlotState(
    val id: Int,
    val item: StreamInfoItem? = null,
    val info: StreamInfo? = null,
    val loading: Boolean = false,
    val recovering: Boolean = false,
    val error: String? = null,
    val muted: Boolean = false,
    val volume: Float = 1f,
    val locked: Boolean = false,
)

internal fun isDualDecoderErrorCode(errorCode: Int, message: String?): Boolean =
    errorCode in listOf(
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    ) || message.orEmpty().contains("MediaCodec", ignoreCase = true)

internal fun isDualDecoderError(error: PlaybackException): Boolean =
    isDualDecoderErrorCode(error.errorCode, error.message)

internal fun nextDualDecoderFallbackHeight(currentHeight: Int): Int? = when {
    currentHeight > 720 -> 720
    currentHeight > 480 -> 480
    currentHeight > 360 -> 360
    else -> null
}

internal fun isDualAutoReconnectableErrorCode(
    errorCode: Int,
    isBehindLiveWindow: Boolean,
    isForbidden: Boolean,
): Boolean =
    isForbidden ||
        isBehindLiveWindow ||
        errorCode in PlaybackException.ERROR_CODE_IO_UNSPECIFIED..PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
        errorCode == PlaybackException.ERROR_CODE_TIMEOUT ||
        errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW ||
        errorCode == PlaybackException.ERROR_CODE_UNSPECIFIED ||
        errorCode == PlaybackException.ERROR_CODE_REMOTE_ERROR

internal fun isDualAutoReconnectableError(error: PlaybackException, isForbidden: Boolean): Boolean =
    isDualAutoReconnectableErrorCode(error.errorCode, error.causedByBehindLiveWindow(), isForbidden)

internal fun isForbiddenPlaybackError(error: Throwable): Boolean =
    generateSequence<Throwable>(error) { it.cause }.take(8).any {
        (it as? HttpDataSource.InvalidResponseCodeException)?.responseCode == 403
    }

/**
 * Pure state container for Dual Tab Mode so slot/focus/audio/swap transitions
 * can be unit-tested on the JVM without instantiating ExoPlayer.
 */
@Stable
internal class DualTabModel(initialAudioPolicy: String = "focus") {
    var slot1 by mutableStateOf(DualTabSlotState(id = 1, muted = false))
    var slot2 by mutableStateOf(DualTabSlotState(id = 2, muted = initialAudioPolicy != "mix"))
    var focusedSlot by mutableStateOf(1)
        private set
    var pickingSlot by mutableStateOf<Int?>(null)
        private set
    var swappedDisplay by mutableStateOf(false)
        private set
    var audioPolicy by mutableStateOf(if (initialAudioPolicy == "mix") "mix" else "focus")
        private set
    var fullscreenSlot by mutableStateOf<Int?>(null)
        private set

    fun slotOf(slotId: Int): DualTabSlotState = if (slotId == 2) slot2 else slot1

    fun updateSlot(slotId: Int, transform: (DualTabSlotState) -> DualTabSlotState) {
        if (slotId == 2) slot2 = transform(slot2) else slot1 = transform(slot1)
    }

    fun setLocked(slotId: Int, locked: Boolean) {
        updateSlot(slotId) { it.copy(locked = locked) }
    }

    fun updateFullscreenSlot(slotId: Int?) {
        fullscreenSlot = when (slotId) {
            1, 2 -> slotId
            else -> null
        }
    }

    fun focusSlot(slotId: Int) {
        val target = if (slotId == 2) 2 else 1
        focusedSlot = target
        if (audioPolicy == "focus") {
            slot1 = slot1.copy(
                muted = target != 1,
                volume = if (target == 1 && slot1.volume <= 0.005f) 1f else slot1.volume,
            )
            slot2 = slot2.copy(
                muted = target != 2,
                volume = if (target == 2 && slot2.volume <= 0.005f) 1f else slot2.volume,
            )
        }
    }

    fun toggleMute(slotId: Int) {
        updateSlot(slotId) { slot ->
            val nextMuted = !slot.muted
            slot.copy(
                muted = nextMuted,
                volume = if (!nextMuted && slot.volume <= 0.005f) 1f else slot.volume,
            )
        }
    }

    fun setVolume(slotId: Int, volume: Float) {
        val target = if (slotId == 2) 2 else 1
        val clamped = volume.coerceIn(0f, 1f)
        if (clamped <= 0.005f) {
            updateSlot(target) { it.copy(volume = 0f, muted = true) }
            return
        }
        if (audioPolicy == "focus" && focusedSlot != target) {
            focusSlot(target)
        }
        updateSlot(target) { it.copy(volume = clamped, muted = false) }
    }

    /**
     * Handles tapping the audio/mute button on a slot card:
     * in "focus" policy, tapping a non-focused muted slot switches focus and unmutes it
     * in one tap instead of unmuting and immediately re-muting it.
     */
    fun toggleAudioForSlot(slotId: Int) {
        val target = if (slotId == 2) 2 else 1
        val wasFocused = focusedSlot == target
        if (audioPolicy == "focus") {
            if (!wasFocused) {
                focusSlot(target)
            } else {
                toggleMute(target)
            }
        } else {
            focusSlot(target)
            toggleMute(target)
        }
    }

    fun resolveTargetSlot(): Int = pickingSlot ?: when {
        slot1.item == null && slot1.info == null -> 1
        slot2.item == null && slot2.info == null -> 2
        else -> focusedSlot
    }

    fun applyAudioPolicy(policy: String) {
        val normalized = if (policy == "mix") "mix" else "focus"
        audioPolicy = normalized
        if (normalized == "focus") {
            slot1 = slot1.copy(
                muted = focusedSlot != 1,
                volume = if (focusedSlot == 1 && slot1.volume <= 0.005f) 1f else slot1.volume,
            )
            slot2 = slot2.copy(
                muted = focusedSlot != 2,
                volume = if (focusedSlot == 2 && slot2.volume <= 0.005f) 1f else slot2.volume,
            )
        } else {
            slot1 = slot1.copy(muted = false, volume = if (slot1.volume <= 0.005f) 1f else slot1.volume)
            slot2 = slot2.copy(muted = false, volume = if (slot2.volume <= 0.005f) 1f else slot2.volume)
        }
    }

    fun swapSlots() {
        swappedDisplay = !swappedDisplay
    }

    fun startPicking(slotId: Int) {
        pickingSlot = if (slotId == 2) 2 else 1
    }

    fun clearPicking() {
        pickingSlot = null
    }

    fun reset() {
        slot1 = DualTabSlotState(id = 1, muted = false)
        slot2 = DualTabSlotState(id = 2, muted = audioPolicy != "mix")
        focusedSlot = 1
        pickingSlot = null
        swappedDisplay = false
        fullscreenSlot = null
    }
}

internal data class DualShortsBackup(
    val item: StreamInfoItem?,
    val positionMs: Long,
    val slot1WasPlaying: Boolean,
    val slot2WasPlaying: Boolean,
)

internal data class DualBackEntry(val item: StreamInfoItem, val positionMs: Long)

@Stable
internal class DualTabController(initialAudioPolicy: String = PlayerSettings.dualAudioPolicy) {
    val model = DualTabModel(initialAudioPolicy)
    val trackState1 = PlaybackTrackState()
    val trackState2 = PlaybackTrackState()
    var secondaryAllocated by mutableStateOf(PlaybackSessionHost.currentSecondaryPlayer() != null)
        private set

    private class SlotRecoveryState {
        var recoveryJob: Job? = null
        var recoveringKey: String? = null
        var lastLiveRecoveryKey: String? = null
        var lastLiveRecoveryAt: Long = 0L
        var lastLiveDashKey: String? = null
        var lastLiveDashWindowStartAt: Long = 0L
        var liveDashReprepareCount: Int = 0
        var liveDashRefreshCount: Int = 0
        var decoderFallbackHeight: Int? = null

        fun resetCounters() {
            lastLiveRecoveryKey = null
            lastLiveRecoveryAt = 0L
            lastLiveDashKey = null
            lastLiveDashWindowStartAt = 0L
            liveDashReprepareCount = 0
            liveDashRefreshCount = 0
            decoderFallbackHeight = null
        }
    }

    private var slot1Job: Job? = null
    private var slot2Job: Job? = null
    private val recovery1 = SlotRecoveryState()
    private val recovery2 = SlotRecoveryState()
    private var shortsBackup: DualShortsBackup? = null
    private var pausedSlot1WasPlaying: Boolean = false
    private var pausedSlot2WasPlaying: Boolean = false
    private val backStack1 = mutableStateListOf<DualBackEntry>()
    private val backStack2 = mutableStateListOf<DualBackEntry>()

    private fun recoveryOf(slotId: Int): SlotRecoveryState = if (slotId == 2) recovery2 else recovery1

    private fun backStackOf(slotId: Int) = if (slotId == 2) backStack2 else backStack1

    fun canGoBack(slotId: Int): Boolean = backStackOf(slotId).isNotEmpty()

    private fun cancelRecovery(slotId: Int, clearFlag: Boolean = true) {
        val targetSlot = if (slotId == 2) 2 else 1
        val recovery = recoveryOf(targetSlot)
        recovery.recoveryJob?.cancel()
        recovery.recoveryJob = null
        recovery.recoveringKey = null
        if (clearFlag && model.slotOf(targetSlot).recovering) {
            model.updateSlot(targetSlot) { it.copy(recovering = false) }
        }
    }

    fun trackStateFor(slotId: Int): PlaybackTrackState = if (slotId == 2) trackState2 else trackState1

    fun effectiveHeightFor(slotId: Int, maxVideoHeight: Int): Int =
        if (slotId == 2) minOf(maxVideoHeight, 720) else maxVideoHeight

    fun syncAudio(primary: ExoPlayer, secondary: ExoPlayer?) {
        PlaybackSessionHost.applyDualAudioRouting(
            primary = primary,
            secondary = secondary,
            focusedSlot = model.focusedSlot,
            audioPolicy = model.audioPolicy,
            slot1Muted = model.slot1.muted,
            slot2Muted = model.slot2.muted,
            slot1Volume = model.slot1.volume,
            slot2Volume = model.slot2.volume,
        )
    }

    fun focusSlot(slotId: Int, primary: ExoPlayer, secondary: ExoPlayer?) {
        model.focusSlot(slotId)
        syncAudio(primary, secondary)
    }

    fun toggleMute(slotId: Int, primary: ExoPlayer, secondary: ExoPlayer?) {
        model.toggleMute(slotId)
        syncAudio(primary, secondary)
    }

    fun toggleAudioForSlot(slotId: Int, primary: ExoPlayer, secondary: ExoPlayer?) {
        model.toggleAudioForSlot(slotId)
        syncAudio(primary, secondary)
    }

    fun setVolume(slotId: Int, volume: Float, primary: ExoPlayer, secondary: ExoPlayer?) {
        model.setVolume(slotId, volume)
        syncAudio(primary, secondary)
    }

    fun pauseForOverlay(primary: ExoPlayer, secondary: ExoPlayer?) {
        pausedSlot1WasPlaying = model.slot1.info != null && (
            model.slot1.recovering ||
                (primary.mediaItemCount > 0 && primary.playWhenReady && primary.playbackState != Player.STATE_ENDED)
            )
        pausedSlot2WasPlaying = model.slot2.info != null &&
            secondary != null && (
            model.slot2.recovering ||
                (secondary.mediaItemCount > 0 && secondary.playWhenReady && secondary.playbackState != Player.STATE_ENDED)
            )
        primary.pause()
        secondary?.pause()
    }

    private fun resumeOrRecoverSlot(
        slotId: Int,
        slotPlayer: ExoPlayer,
        context: Context,
        scope: CoroutineScope,
        maxVideoHeight: Int,
    ) {
        val slot = model.slotOf(slotId)
        val info = slot.info ?: return
        if (slot.error != null || slot.loading) return
        if (slotPlayer.playerError != null || (slotPlayer.playbackState == Player.STATE_IDLE && slotPlayer.mediaItemCount == 0)) {
            val resumePos = if (info.isOngoingLive()) 0L else slotPlayer.currentPosition.coerceAtLeast(0L)
            startSlotRecovery(slotId, info, resumePos, true, context, scope, maxVideoHeight, slotPlayer)
        } else if (slotPlayer.playbackState == Player.STATE_IDLE) {
            slotPlayer.prepare()
            slotPlayer.play()
        } else {
            slotPlayer.play()
        }
    }

    fun resumeUnchangedSlots(
        primary: ExoPlayer,
        secondary: ExoPlayer?,
        context: Context,
        scope: CoroutineScope,
        maxVideoHeight: Int,
        excludeSlot: Int? = null,
    ) {
        val resume1 = excludeSlot != 1 && pausedSlot1WasPlaying &&
            model.slot1.info != null && model.slot1.error == null
        val resume2 = excludeSlot != 2 && pausedSlot2WasPlaying &&
            model.slot2.info != null && model.slot2.error == null
        pausedSlot1WasPlaying = false
        pausedSlot2WasPlaying = false
        if (resume1) resumeOrRecoverSlot(1, primary, context, scope, maxVideoHeight)
        if (resume2 && secondary != null) resumeOrRecoverSlot(2, secondary, context, scope, maxVideoHeight)
        syncAudio(primary, secondary)
    }

    fun setAudioPolicy(policy: String, primary: ExoPlayer, secondary: ExoPlayer?) {
        PlayerSettings.updateDualAudioPolicy(policy)
        model.applyAudioPolicy(policy)
        syncAudio(primary, secondary)
    }

    fun adoptSingleToSlot1(info: StreamInfo, sourceTrackState: PlaybackTrackState) {
        cancelRecovery(1, clearFlag = false)
        recovery1.resetCounters()
        val item = StreamInfoItem(
            ServiceList.YouTube.serviceId,
            info.url,
            info.name.orEmpty(),
            info.streamType ?: StreamType.VIDEO_STREAM,
        ).apply {
            uploaderName = info.uploaderName
            duration = info.duration
            thumbnails = info.thumbnails
        }
        trackState1.copyFrom(sourceTrackState)
        model.slot1 = DualTabSlotState(
            id = 1,
            item = item,
            info = info,
            loading = false,
            recovering = false,
            error = null,
            muted = model.audioPolicy == "focus" && model.focusedSlot != 1,
        )
    }

    fun loadIntoSlot(
        slotId: Int,
        item: StreamInfoItem,
        context: Context,
        scope: CoroutineScope,
        maxVideoHeight: Int,
        primary: ExoPlayer,
        secondaryProvider: () -> ExoPlayer,
        resumeMs: Long = 0L,
        autoPlay: Boolean = true,
        forceRefresh: Boolean = false,
        pushHistory: Boolean = true,
    ) {
        val targetSlot = if (slotId == 2) 2 else 1
        if (pushHistory) {
            val current = model.slotOf(targetSlot)
            val currentInfo = current.info
            val currentItem = slotItemOf(current)
            if (currentInfo != null && currentItem != null && !current.loading && videoKey(currentItem.url) != videoKey(item.url)) {
                val currentPlayer = if (targetSlot == 2) PlaybackSessionHost.currentSecondaryPlayer() else primary
                val pos = currentPlayer?.currentPosition ?: 0L
                val duration = currentPlayer?.duration ?: 0L
                val resumePos = if (currentInfo.isOngoingLive() || (duration > 0 && pos >= duration - 5000)) 0L else pos
                val stack = backStackOf(targetSlot)
                stack.add(DualBackEntry(currentItem, resumePos.coerceAtLeast(0L)))
                if (stack.size > 20) stack.removeAt(0)
            }
        }
        if (targetSlot == 1) slot1Job?.cancel() else slot2Job?.cancel()
        cancelRecovery(targetSlot, clearFlag = false)
        recoveryOf(targetSlot).resetCounters()
        model.updateSlot(targetSlot) {
            it.copy(item = item, loading = true, recovering = false, error = null, locked = false)
        }
        val job = scope.launch {
            try {
                if (forceRefresh) VideoRepository.evict(item.url)
                val resolved = withTimeoutOrNull(45_000L) {
                    VideoRepository.resolve(item.url, context)
                } ?: run {
                    VideoRepository.evict(item.url)
                    throw IllegalStateException("Timed out loading video")
                }
                val targetPlayer = if (targetSlot == 2) {
                    secondaryProvider().also { secondaryAllocated = true }
                } else {
                    primary
                }
                val targetTracks = trackStateFor(targetSlot)
                val height = effectiveHeightFor(targetSlot, maxVideoHeight)

                targetTracks.selectedSubtitle = null
                targetTracks.lastSubtitle = null
                targetTracks.qualityMode = "auto"
                targetTracks.manualAudioOverride = false
                targetTracks.attemptedAudioFallback = null
                targetTracks.liveDashFallbackVideoKey = null

                targetPlayer.pauseAtEndOfMediaItems = false
                targetPlayer.trackSelectionParameters = targetPlayer.trackSelectionParameters
                    .buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    .build()

                val (initial, audio) = pickStreams(resolved, height)
                configurePreferredAudio(targetPlayer, resolved, PlayerSettings.audioPreference)
                targetPlayer.setPlaybackSpeed(1f)
                val startPos = if (resolved.isOngoingLive()) 0L else resumeMs.coerceAtLeast(0L)
                targetTracks.playQuality(targetPlayer, context, height, resolved, initial, audio, startPos, autoPlay)
                targetTracks.selectedAudio = audio

                model.updateSlot(targetSlot) {
                    it.copy(item = item, info = resolved, loading = false, recovering = false, error = null)
                }
                syncAudio(primary, PlaybackSessionHost.currentSecondaryPlayer())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                VideoRepository.evict(item.url)
                model.updateSlot(targetSlot) {
                    it.copy(loading = false, recovering = false, error = e.message ?: "Failed to load video")
                }
            }
        }
        if (targetSlot == 1) slot1Job = job else slot2Job = job
    }

    fun previousInSlot(
        slotId: Int,
        context: Context,
        scope: CoroutineScope,
        maxVideoHeight: Int,
        primary: ExoPlayer,
        secondaryProvider: () -> ExoPlayer,
    ): Boolean {
        val targetSlot = if (slotId == 2) 2 else 1
        val stack = backStackOf(targetSlot)
        val entry = stack.removeLastOrNull() ?: return false
        loadIntoSlot(
            slotId = targetSlot,
            item = entry.item,
            context = context,
            scope = scope,
            maxVideoHeight = maxVideoHeight,
            primary = primary,
            secondaryProvider = secondaryProvider,
            resumeMs = entry.positionMs,
            pushHistory = false,
        )
        return true
    }

    fun startSlotRecovery(
        slotId: Int,
        info: StreamInfo,
        positionMs: Long,
        playWhenReady: Boolean,
        context: Context,
        scope: CoroutineScope,
        maxVideoHeight: Int,
        player: ExoPlayer,
    ) {
        val targetSlot = if (slotId == 2) 2 else 1
        val key = videoKey(info.url)
        val recovery = recoveryOf(targetSlot)
        if (recovery.recoveryJob?.isActive == true && recovery.recoveringKey == key) return
        recovery.recoveryJob?.cancel()
        recovery.recoveringKey = key
        player.playWhenReady = playWhenReady
        model.updateSlot(targetSlot) { it.copy(loading = false, recovering = true, error = null) }

        val targetTracks = trackStateFor(targetSlot)
        recovery.recoveryJob = scope.launch {
            var consecutiveLiveDashFailures = 0
            try {
                val recovered = retryPlaybackRecovery(
                    stillCurrent = {
                        val current = model.slotOf(targetSlot)
                        current.info?.let { videoKey(it.url) } == key && !current.loading
                    },
                ) {
                    try {
                        VideoRepository.evict(info.url)
                        val fresh = withTimeoutOrNull(30_000L) {
                            VideoRepository.resolve(info.url, context)
                        } ?: return@retryPlaybackRecovery false
                        val current = model.slotOf(targetSlot)
                        if (current.info?.let { videoKey(it.url) } != key || current.loading) {
                            return@retryPlaybackRecovery false
                        }
                        if (fresh.isOngoingLive() &&
                            consecutiveLiveDashFailures >= 2 &&
                            !fresh.hlsUrl.isNullOrBlank() &&
                            targetTracks.liveDashFallbackVideoKey != key
                        ) {
                            targetTracks.liveDashFallbackVideoKey = key
                        }
                        val height = recovery.decoderFallbackHeight ?: effectiveHeightFor(targetSlot, maxVideoHeight)
                        val targetPos = if (fresh.isOngoingLive()) 0L else positionMs.coerceAtLeast(0L)
                        val (pickedStream, pickedAudio) = pickStreams(fresh, height)
                        val targetStream = if (targetTracks.forceDirectPlayback && targetTracks.quality != null) {
                            val wantedH = targetTracks.quality?.height?.takeIf { it > 0 } ?: height
                            val options = qualityOptions(fresh)
                            options.firstOrNull { (it.height.takeIf { h -> h > 0 } ?: 0) <= wantedH } ?: options.lastOrNull() ?: pickedStream
                        } else {
                            pickedStream
                        }
                        targetTracks.playQuality(
                            player = player,
                            context = context,
                            maxVideoHeight = height,
                            info = fresh,
                            stream = targetStream,
                            audio = pickedAudio,
                            position = targetPos,
                            play = player.playWhenReady,
                            forceDirect = targetTracks.forceDirectPlayback && targetStream != null,
                        )
                        targetTracks.selectedAudio = pickedAudio
                        model.updateSlot(targetSlot) {
                            it.copy(info = fresh, error = null)
                        }
                        val ready = withTimeoutOrNull(20_000L) { awaitPlaybackReady(player, key) } == true
                        if (!ready && fresh.isOngoingLive() && targetTracks.activeManifest == PlaybackManifest.DASH) {
                            consecutiveLiveDashFailures++
                        }
                        ready
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        android.util.Log.w("FlufPlayback", "dual slot $targetSlot recovery retry cause=${e.javaClass.simpleName}")
                        false
                    }
                }
                if (recovered) {
                    PlaybackSessionHost.currentOnlinePlayer()?.let { primary ->
                        syncAudio(primary, PlaybackSessionHost.currentSecondaryPlayer())
                    }
                }
            } finally {
                if (recovery.recoveringKey == key) {
                    recovery.recoveringKey = null
                    model.updateSlot(targetSlot) { it.copy(recovering = false) }
                }
            }
        }
    }

    fun handlePlayerError(
        slotId: Int,
        error: PlaybackException,
        context: Context,
        scope: CoroutineScope,
        maxVideoHeight: Int,
        player: ExoPlayer,
    ) {
        val targetSlot = if (slotId == 2) 2 else 1
        val slot = model.slotOf(targetSlot)
        val info = slot.info ?: run {
            if (!slot.loading && slot.item != null) {
                model.updateSlot(targetSlot) {
                    it.copy(loading = false, recovering = false, error = error.message ?: "Playback failed")
                }
            }
            return
        }
        val key = videoKey(info.url)
        val recovery = recoveryOf(targetSlot)
        val targetTracks = trackStateFor(targetSlot)
        if (recovery.recoveryJob?.isActive == true && recovery.recoveringKey == key) return

        val forbidden = isForbiddenPlaybackError(error)

        if ((player.isCurrentMediaItemLive || info.isOngoingLive()) && error.causedByBehindLiveWindow()) {
            val now = SystemClock.elapsedRealtime()
            if (recovery.lastLiveRecoveryKey != key || now - recovery.lastLiveRecoveryAt > 30_000L) {
                recovery.lastLiveRecoveryKey = key
                recovery.lastLiveRecoveryAt = now
                val wasPlaying = player.playWhenReady
                player.seekToDefaultPosition()
                player.prepare()
                if (wasPlaying) player.play()
                return
            }
        }

        if (info.isOngoingLive() && targetTracks.activeManifest == PlaybackManifest.DASH) {
            val now = SystemClock.elapsedRealtime()
            if (recovery.lastLiveDashKey != key || now - recovery.lastLiveDashWindowStartAt > 120_000L) {
                recovery.lastLiveDashKey = key
                recovery.lastLiveDashWindowStartAt = now
                recovery.liveDashReprepareCount = 0
                recovery.liveDashRefreshCount = 0
            }
            when (
                decideLiveDashRecoveryAction(
                    isForbidden = forbidden,
                    isRecoverableError = isLiveDashRecoverableError(error),
                    canRefreshSource = true,
                    hasHlsFallback = !info.hlsUrl.isNullOrBlank(),
                    reprepareAttemptsInWindow = recovery.liveDashReprepareCount,
                    refreshAttemptsInWindow = recovery.liveDashRefreshCount,
                )
            ) {
                LiveDashErrorAction.REPREPARE_LIVE_EDGE -> {
                    recovery.liveDashReprepareCount++
                    android.util.Log.w("FlufPlayback", "dual slot $targetSlot live DASH transient error (${error.errorCodeName}); re-preparing at live edge")
                    val wasPlaying = player.playWhenReady
                    player.seekToDefaultPosition()
                    player.prepare()
                    if (wasPlaying) player.play()
                    return
                }
                LiveDashErrorAction.REFRESH_SOURCE -> {
                    recovery.liveDashRefreshCount++
                    android.util.Log.w("FlufPlayback", "dual slot $targetSlot live DASH error (${error.errorCodeName}); refreshing DASH URLs")
                    startSlotRecovery(targetSlot, info, 0L, player.playWhenReady, context, scope, maxVideoHeight, player)
                    return
                }
                LiveDashErrorAction.FALLBACK_TO_HLS -> {
                    if (targetTracks.liveDashFallbackVideoKey != key) {
                        targetTracks.liveDashFallbackVideoKey = key
                        val height = recovery.decoderFallbackHeight ?: effectiveHeightFor(targetSlot, maxVideoHeight)
                        android.util.Log.w("FlufPlayback", "dual slot $targetSlot live DASH error (${error.errorCodeName}); falling back to HLS")
                        val switched = runCatching {
                            targetTracks.playQuality(player, context, height, info, null, targetTracks.selectedAudio, 0L, player.playWhenReady)
                            model.updateSlot(targetSlot) { it.copy(error = null, recovering = false) }
                            true
                        }.getOrDefault(false)
                        if (switched) return
                    }
                }
                null -> Unit
            }
        }

        if (handlePlayerErrorForFallback(targetSlot, error, context, maxVideoHeight, player)) return

        if (isDualAutoReconnectableError(error, forbidden)) {
            val resumePos = if (info.isOngoingLive()) 0L else player.currentPosition.coerceAtLeast(0L)
            android.util.Log.w("FlufPlayback", "dual slot $targetSlot auto-reconnecting after ${error.errorCodeName} (forbidden=$forbidden)")
            startSlotRecovery(targetSlot, info, resumePos, player.playWhenReady, context, scope, maxVideoHeight, player)
            return
        }

        VideoRepository.evict(info.url)
        model.updateSlot(targetSlot) {
            it.copy(loading = false, recovering = false, error = error.message ?: "Playback failed")
        }
    }

    fun handlePlayerErrorForFallback(
        slotId: Int,
        error: PlaybackException,
        context: Context,
        maxVideoHeight: Int,
        player: ExoPlayer,
    ): Boolean {
        val targetSlot = if (slotId == 2) 2 else 1
        val info = model.slotOf(targetSlot).info ?: return false
        if (!isDualDecoderError(error)) return false

        val targetTracks = trackStateFor(targetSlot)
        val recovery = recoveryOf(targetSlot)
        val measuredHeight = targetTracks.quality?.height?.takeIf { it > 0 }
            ?: player.videoFormat?.height?.takeIf { it > 0 }
            ?: effectiveHeightFor(targetSlot, maxVideoHeight)
        val currentHeight = minOf(recovery.decoderFallbackHeight ?: Int.MAX_VALUE, measuredHeight)
        val fallbackHeight = nextDualDecoderFallbackHeight(currentHeight) ?: return false

        return runCatching {
            recovery.decoderFallbackHeight = fallbackHeight
            targetTracks.qualityMode = "auto"
            val (stream, audio) = pickStreams(info, fallbackHeight)
            val pos = if (info.isOngoingLive()) 0L else player.currentPosition.coerceAtLeast(0L)
            targetTracks.playQuality(player, context, fallbackHeight, info, stream, audio, pos, player.playWhenReady)
            targetTracks.selectedAudio = audio
            model.updateSlot(targetSlot) { it.copy(error = null, recovering = false) }
            true
        }.getOrDefault(false)
    }

    fun retrySlot(
        slotId: Int,
        context: Context,
        scope: CoroutineScope,
        maxVideoHeight: Int,
        primary: ExoPlayer,
        secondaryProvider: () -> ExoPlayer,
        resumeMs: Long = 0L,
    ) {
        val targetSlot = if (slotId == 2) 2 else 1
        val item = slotItemOf(model.slotOf(targetSlot)) ?: return
        loadIntoSlot(
            slotId = targetSlot,
            item = item,
            context = context,
            scope = scope,
            maxVideoHeight = maxVideoHeight,
            primary = primary,
            secondaryProvider = secondaryProvider,
            resumeMs = resumeMs,
            autoPlay = true,
            forceRefresh = true,
        )
    }

    fun saveSlot1BeforeShorts(primary: ExoPlayer) {
        val secondary = PlaybackSessionHost.currentSecondaryPlayer()
        val currentItem = slotItemOf(model.slot1)
        val slot1Playing = model.slot1.info != null && (
            model.slot1.recovering ||
                (primary.mediaItemCount > 0 && primary.playWhenReady && primary.playbackState != Player.STATE_ENDED)
            )
        val slot2Playing = model.slot2.info != null &&
            secondary != null && (
            model.slot2.recovering ||
                (secondary.mediaItemCount > 0 && secondary.playWhenReady && secondary.playbackState != Player.STATE_ENDED)
            )
        cancelRecovery(1)
        cancelRecovery(2)
        if (currentItem != null || model.slot2.info != null || model.slot2.item != null) {
            shortsBackup = DualShortsBackup(
                item = currentItem,
                positionMs = primary.currentPosition.coerceAtLeast(0L),
                slot1WasPlaying = slot1Playing,
                slot2WasPlaying = slot2Playing,
            )
        }
        secondary?.pause()
    }

    private fun slotItemOf(slot: DualTabSlotState): StreamInfoItem? =
        slot.item ?: slot.info?.let { info ->
            StreamInfoItem(
                ServiceList.YouTube.serviceId,
                info.url,
                info.name.orEmpty(),
                info.streamType ?: StreamType.VIDEO_STREAM,
            ).apply {
                uploaderName = info.uploaderName
                duration = info.duration
                thumbnails = info.thumbnails
            }
        }

    fun hasSavedSlot1ForShorts(): Boolean = shortsBackup != null

    fun restoreSlot1AfterShorts(
        context: Context,
        scope: CoroutineScope,
        maxVideoHeight: Int,
        primary: ExoPlayer,
    ) {
        val backup = shortsBackup ?: return
        shortsBackup = null
        val secondary = PlaybackSessionHost.currentSecondaryPlayer()
        if (backup.item != null) {
            loadIntoSlot(
                slotId = 1,
                item = backup.item,
                context = context,
                scope = scope,
                maxVideoHeight = maxVideoHeight,
                primary = primary,
                secondaryProvider = { PlaybackSessionHost.obtainSecondaryPlayer(context) },
                resumeMs = backup.positionMs,
                autoPlay = backup.slot1WasPlaying,
                pushHistory = false,
            )
        }
        if (backup.slot2WasPlaying && secondary != null) {
            resumeOrRecoverSlot(2, secondary, context, scope, maxVideoHeight)
        }
        syncAudio(primary, secondary)
    }

    fun releaseAll(primary: ExoPlayer, stopPrimary: Boolean) {
        slot1Job?.cancel()
        slot2Job?.cancel()
        cancelRecovery(1, clearFlag = false)
        cancelRecovery(2, clearFlag = false)
        recovery1.resetCounters()
        recovery2.resetCounters()
        shortsBackup = null
        backStack1.clear()
        backStack2.clear()
        pausedSlot1WasPlaying = false
        pausedSlot2WasPlaying = false
        if (stopPrimary) {
            primary.stop()
            primary.clearMediaItems()
        }
        primary.volume = 1f
        primary.setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true)
        PlaybackSessionHost.releaseSecondaryPlayer()
        secondaryAllocated = false
        model.reset()
    }
}

internal fun PlaybackTrackState.copyFrom(other: PlaybackTrackState) {
    qualityMode = other.qualityMode
    quality = other.quality
    selectedAudio = other.selectedAudio
    forceDirectPlayback = other.forceDirectPlayback
    manualAudioOverride = other.manualAudioOverride
    attemptedAudioFallback = other.attemptedAudioFallback
    selectedSubtitle = other.selectedSubtitle
    lastSubtitle = other.lastSubtitle
    attachedSubtitle = other.attachedSubtitle
    attachedSubtitleVideo = other.attachedSubtitleVideo
    activeManifest = other.activeManifest
    liveDashFallbackVideoKey = other.liveDashFallbackVideoKey
}
