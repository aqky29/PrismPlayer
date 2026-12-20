package id.flufclip.player

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DualTabModelTest {
    @Test
    fun visibilityFollowsThePaneRatherThanDisplayOrderOrAudioFocus() {
        val model = DualTabModel()
        model.swapSlots()
        model.focusSlot(2)
        assertTrue(model.isVideoVisible(1, watchOpen = true, inPip = false))
        assertTrue(model.isVideoVisible(2, watchOpen = true, inPip = false))
        model.updateFullscreenSlot(1)
        assertTrue(model.isVideoVisible(1, watchOpen = true, inPip = false))
        assertFalse(model.isVideoVisible(2, watchOpen = true, inPip = false))
        assertFalse(model.isVideoVisible(1, watchOpen = true, inPip = true))
        assertTrue(model.isVideoVisible(2, watchOpen = true, inPip = true))
        assertFalse(model.isVideoVisible(1, watchOpen = false, inPip = false))
        assertFalse(model.isVideoVisible(2, watchOpen = false, inPip = false))
    }

    @Test
    fun dualBudgetReservesAudioAndAccountsForManualPeer() {
        assertEquals(2_200_000, dualVideoBudget(5_000_000, true, null))
        assertEquals(1_400_000, dualVideoBudget(5_000_000, false, null))
        assertEquals(700_000, dualVideoBudget(5_000_000, false, 3_000_000))
        assertEquals(200_000, dualVideoBudget(500_000, true, 2_000_000))
    }

    @Test
    fun lowBufferDropsOnceAndRecoversOnlyAfterStableSamples() {
        val limit = DualBitrateLimit()
        fun sample(ms: Long, rate: Int = 2_000_000) = limit.update(3_000_000, ms, rate, false)
        assertEquals(3_000_000, sample(0, -1))
        assertEquals(1_400_000, sample(2_999))
        assertEquals(1_400_000, sample(100, 1_000_000))
        repeat(4) { assertEquals(1_400_000, sample(16_000)) }
        assertEquals(1_400_000, sample(14_999))
        repeat(4) { assertEquals(1_400_000, sample(16_000)) }
        assertEquals(1_750_000, sample(16_000))
        assertEquals(800_000, limit.update(800_000, 18_000, 1_500_000, false))
    }

    @Test
    fun focusSlotInFocusPolicyMutesOtherSlot() {
        val model = DualTabModel(initialAudioPolicy = "focus")
        assertEquals(1, model.focusedSlot)
        assertFalse(model.slot1.muted)
        assertTrue(model.slot2.muted)

        model.focusSlot(2)
        assertEquals(2, model.focusedSlot)
        assertTrue(model.slot1.muted)
        assertFalse(model.slot2.muted)
    }

    @Test
    fun mixPolicyUnmutesBothSlotsAndPreservesManualMuteOnFocusChange() {
        val model = DualTabModel(initialAudioPolicy = "focus")
        model.applyAudioPolicy("mix")
        assertFalse(model.slot1.muted)
        assertFalse(model.slot2.muted)

        model.toggleMute(1)
        assertTrue(model.slot1.muted)

        model.focusSlot(2)
        assertEquals(2, model.focusedSlot)
        assertTrue(model.slot1.muted)
        assertFalse(model.slot2.muted)
    }

    @Test
    fun swapAndPickingStateTransitionsWork() {
        val model = DualTabModel()
        assertFalse(model.swappedDisplay)
        model.swapSlots()
        assertTrue(model.swappedDisplay)
        model.swapSlots()
        assertFalse(model.swappedDisplay)

        assertNull(model.pickingSlot)
        model.startPicking(2)
        assertEquals(2, model.pickingSlot)
        model.clearPicking()
        assertNull(model.pickingSlot)
    }

    @Test
    fun toggleAudioForSlotInFocusPolicyUnmutesNonFocusedSlotInSingleTap() {
        val model = DualTabModel(initialAudioPolicy = "focus")
        assertEquals(1, model.focusedSlot)
        assertFalse(model.slot1.muted)
        assertTrue(model.slot2.muted)

        // Single tap on muted non-focused Slot 2 focuses and unmutes it (no double-toggle)
        model.toggleAudioForSlot(2)
        assertEquals(2, model.focusedSlot)
        assertTrue(model.slot1.muted)
        assertFalse(model.slot2.muted)

        // Tapping again on focused Slot 2 mutes it
        model.toggleAudioForSlot(2)
        assertEquals(2, model.focusedSlot)
        assertTrue(model.slot2.muted)

        // Tapping again unmutes it
        model.toggleAudioForSlot(2)
        assertFalse(model.slot2.muted)
    }

    @Test
    fun toggleAudioForSlotInMixPolicyTogglesIndependently() {
        val model = DualTabModel(initialAudioPolicy = "mix")
        assertFalse(model.slot1.muted)
        assertFalse(model.slot2.muted)

        model.toggleAudioForSlot(2)
        assertEquals(2, model.focusedSlot)
        assertFalse(model.slot1.muted)
        assertTrue(model.slot2.muted)

        model.toggleAudioForSlot(2)
        assertFalse(model.slot1.muted)
        assertFalse(model.slot2.muted)
    }

    @Test
    fun resolveTargetSlotPrioritizesPickingThenEmptyThenFocused() {
        val model = DualTabModel()
        assertEquals(1, model.resolveTargetSlot())

        model.startPicking(2)
        assertEquals(2, model.resolveTargetSlot())
        model.clearPicking()

        val fakeItem = org.schabi.newpipe.extractor.stream.StreamInfoItem(
            0,
            "https://www.youtube.com/watch?v=abc12345678",
            "Video 1",
            org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM,
        )
        model.updateSlot(1) { it.copy(item = fakeItem) }
        assertEquals(2, model.resolveTargetSlot())

        model.updateSlot(2) { it.copy(item = fakeItem) }
        model.focusSlot(1)
        assertEquals(1, model.resolveTargetSlot())
        model.focusSlot(2)
        assertEquals(2, model.resolveTargetSlot())
    }

    @Test
    fun setVolumeSupportsIndependentLevelsAndZeroMuteRestore() {
        val model = DualTabModel(initialAudioPolicy = "mix")
        model.setVolume(1, 0.35f)
        model.setVolume(2, 0.8f)
        assertEquals(0.35f, model.slot1.volume, 0.001f)
        assertFalse(model.slot1.muted)
        assertEquals(0.8f, model.slot2.volume, 0.001f)
        assertFalse(model.slot2.muted)

        // Setting volume to 0 mutes the slot, and unmuting restores full volume.
        model.setVolume(1, 0f)
        assertTrue(model.slot1.muted)
        assertEquals(0f, model.slot1.volume, 0.001f)
        model.toggleMute(1)
        assertFalse(model.slot1.muted)
        assertEquals(1f, model.slot1.volume, 0.001f)

        // In focus policy, raising volume on non-focused slot focuses & unmutes it at that level.
        model.applyAudioPolicy("focus")
        model.focusSlot(1)
        model.setVolume(2, 0.4f)
        assertEquals(2, model.focusedSlot)
        assertTrue(model.slot1.muted)
        assertFalse(model.slot2.muted)
        assertEquals(0.4f, model.slot2.volume, 0.001f)
    }

    @Test
    fun nextDualDecoderFallbackHeightStepsDownAcrossBothSlots() {
        assertEquals(720, nextDualDecoderFallbackHeight(1080))
        assertEquals(720, nextDualDecoderFallbackHeight(1440))
        assertEquals(480, nextDualDecoderFallbackHeight(720))
        assertEquals(360, nextDualDecoderFallbackHeight(480))
        assertNull(nextDualDecoderFallbackHeight(360))
        assertNull(nextDualDecoderFallbackHeight(240))
    }

    @Test
    fun dualErrorClassifiersSeparateDecoderAndAutoReconnectableErrors() {
        assertTrue(isDualAutoReconnectableErrorCode(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, isBehindLiveWindow = false, isForbidden = false))
        assertFalse(isDualDecoderErrorCode(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, "network failed"))

        assertTrue(isDualAutoReconnectableErrorCode(PlaybackException.ERROR_CODE_TIMEOUT, isBehindLiveWindow = false, isForbidden = false))
        assertTrue(isDualAutoReconnectableErrorCode(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, isBehindLiveWindow = false, isForbidden = true))
        assertTrue(isDualAutoReconnectableErrorCode(PlaybackException.ERROR_CODE_REMOTE_ERROR, isBehindLiveWindow = false, isForbidden = false))

        assertTrue(isDualDecoderErrorCode(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, "MediaCodec init failed"))
        assertTrue(isDualDecoderErrorCode(PlaybackException.ERROR_CODE_UNSPECIFIED, "MediaCodecVideoRenderer error"))
        assertFalse(isDualAutoReconnectableErrorCode(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, isBehindLiveWindow = false, isForbidden = false))

        assertFalse(isDualAutoReconnectableErrorCode(PlaybackException.ERROR_CODE_DRM_DISALLOWED_OPERATION, isBehindLiveWindow = false, isForbidden = false))
        assertTrue(isDualAutoReconnectableErrorCode(PlaybackException.ERROR_CODE_DRM_DISALLOWED_OPERATION, isBehindLiveWindow = false, isForbidden = true))
    }

    @Test
    fun forbiddenErrorDetectorReturnsFalseForNonHttpCauses() {
        val plain = IllegalStateException("source error", RuntimeException("timeout"))
        assertFalse(isForbiddenPlaybackError(plain))
    }

    @Test
    fun trackStateCopyFromPreservesManifestAndLiveDashFallback() {
        val source = PlaybackTrackState().apply {
            qualityMode = "data"
            forceDirectPlayback = true
            activeManifest = PlaybackManifest.DASH
            liveDashFallbackVideoKey = "abc12345678"
        }
        val target = PlaybackTrackState()
        target.copyFrom(source)
        assertEquals("data", target.qualityMode)
        assertTrue(target.forceDirectPlayback)
        assertEquals(PlaybackManifest.DASH, target.activeManifest)
        assertEquals("abc12345678", target.liveDashFallbackVideoKey)
    }
}
