package id.flufclip.player

import org.junit.Assert.assertEquals
import org.junit.Test

class QualityDialogTest {
    @Test fun portraitAndLandscapeUseTheSameQuality() {
        assertEquals("360p", videoQuality(360, 640, 29.97f).label())
        assertEquals("720p", videoQuality(-1, 720, -1f).label())
        assertEquals(videoQuality(1080, 1920, 59.94f), videoQuality(1920, 1080, 60f))
    }

    @Test fun oneRowPerQualityPrefersHardwareThenLowerKnownBitrate() {
        val high = AdvancedTrack(VideoQuality(1080, 60), true, 3_000_000)
        val normal = high.copy(quality = VideoQuality(1080, 30))
        val lower = high.copy(quality = VideoQuality(720, 60))
        val choices = advancedChoices(listOf(lower, normal, high.copy(bitrate = -1),
            high.copy(hardware = false, bitrate = 1_000_000), high.copy(bitrate = 4_000_000), high))
        assertEquals(listOf(high, normal, lower), choices)
        assertEquals(listOf("1080p60", "1080p", "720p60"), choices.map { it.quality.label() })
    }

    @Test fun differentStandardFrameRatesCanBeDistinguished() {
        val film = AdvancedTrack(VideoQuality(720, 24), true, 1_000_000)
        val tv = film.copy(quality = VideoQuality(720, 30))
        assertEquals(listOf("720p30", "720p24"), advancedChoices(listOf(film, tv)).map { it.quality.label(true) })
    }
}
