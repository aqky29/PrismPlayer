package id.flufclip.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.dash.manifest.AdaptationSet
import androidx.media3.exoplayer.dash.manifest.BaseUrl
import androidx.media3.exoplayer.dash.manifest.DashManifest
import androidx.media3.exoplayer.dash.manifest.Period
import androidx.media3.exoplayer.dash.manifest.RangedUri
import androidx.media3.exoplayer.dash.manifest.Representation
import androidx.media3.exoplayer.dash.manifest.SegmentBase
import androidx.media3.exoplayer.dash.manifest.ServiceDescriptionElement
import androidx.media3.exoplayer.dash.manifest.UrlTemplate
import androidx.media3.exoplayer.dash.manifest.UtcTimingElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.VideoStream

class PlaybackManifestTest {
    private fun explicitRep(
        id: String,
        mime: String,
        startSec: Long,
        segmentCount: Int,
        segmentDurSec: Long,
    ): Representation {
        val timeline = List(segmentCount) { index ->
            SegmentBase.SegmentTimelineElement((startSec + index * segmentDurSec) * 1_000L, segmentDurSec * 1_000L)
        }
        val mediaSegments = List(segmentCount) { index ->
            RangedUri("sq/${100 + index}", 0L, C.LENGTH_UNSET.toLong())
        }
        val segmentList = SegmentBase.SegmentList(
            RangedUri("init", 0L, C.LENGTH_UNSET.toLong()),
            1_000L,
            0L,
            100L,
            segmentDurSec * 1_000L,
            timeline,
            C.TIME_UNSET,
            mediaSegments,
            0L,
            0L,
        )
        return Representation.newInstance(
            Representation.REVISION_ID_DEFAULT,
            Format.Builder().setId(id).setSampleMimeType(mime).build(),
            listOf(BaseUrl("https://manifest.googlevideo.com/")),
            segmentList,
            null,
            emptyList(),
            emptyList(),
            null,
        )
    }

    private fun unboundedRep(id: String, mime: String): Representation {
        val template = SegmentBase.SegmentTemplate(
            RangedUri("init", 0L, C.LENGTH_UNSET.toLong()),
            1_000L,
            0L,
            1L,
            C.INDEX_UNSET.toLong(),
            2_000L,
            null,
            C.TIME_UNSET,
            UrlTemplate.compile("init.mp4"),
            UrlTemplate.compile("seg-\$Number\$.m4s"),
            0L,
            0L,
        )
        return Representation.newInstance(
            Representation.REVISION_ID_DEFAULT,
            Format.Builder().setId(id).setSampleMimeType(mime).build(),
            listOf(BaseUrl("https://manifest.googlevideo.com/")),
            template,
            null,
            emptyList(),
            emptyList(),
            null,
        )
    }

    private fun buildManifest(
        dynamic: Boolean,
        availabilityStartTimeMs: Long,
        minUpdatePeriodMs: Long = 10_000L,
        suggestedPresentationDelayMs: Long = 30_000L,
        publishTimeMs: Long = 1_700_000_000_000L,
        videoReps: List<Representation>,
        audioReps: List<Representation> = emptyList(),
    ): DashManifest {
        val sets = buildList {
            if (videoReps.isNotEmpty()) {
                add(AdaptationSet(1L, C.TRACK_TYPE_VIDEO, videoReps, emptyList(), emptyList(), emptyList()))
            }
            if (audioReps.isNotEmpty()) {
                add(AdaptationSet(2L, C.TRACK_TYPE_AUDIO, audioReps, emptyList(), emptyList(), emptyList()))
            }
        }
        val period = Period("0", 0L, sets)
        return DashManifest(
            availabilityStartTimeMs,
            if (dynamic) C.TIME_UNSET else 300_000L,
            1_500L,
            dynamic,
            minUpdatePeriodMs,
            7_200_000L,
            suggestedPresentationDelayMs,
            publishTimeMs,
            null,
            UtcTimingElement("urn:mpeg:dash:utc:direct:2014", "2026-11-18T00:00:00Z"),
            ServiceDescriptionElement(15_000L, 5_000L, 30_000L, 0.95f, 1.05f),
            listOf(period),
            emptyList(),
        )
    }

    @Test fun livePrefersDashWhenAvailableAndFallsBackToHls() {
        assertEquals(PlaybackManifest.DASH, playbackManifest(true, "https://media/live.m3u8", "https://media/live.mpd"))
        assertEquals(PlaybackManifest.HLS, playbackManifest(true, "https://media/live.m3u8", "https://media/live.mpd", allowLiveDash = false))
        assertEquals(PlaybackManifest.HLS, playbackManifest(true, "https://media/live.m3u8", null))
        assertEquals(PlaybackManifest.HLS, playbackManifest(true, "https://media/live.m3u8", ""))
    }

    @Test fun liveWithoutHlsRetainsDashFallback() {
        for (hls in listOf(null, "", " ")) {
            assertEquals(PlaybackManifest.DASH, playbackManifest(true, hls, "https://media/live.mpd"))
        }
    }

    @Test fun recordingsKeepExistingDashAndExplicitStreamSelection() {
        assertEquals(PlaybackManifest.DASH, playbackManifest(false, "https://media/video.m3u8", "https://media/video.mpd"))
        assertEquals(PlaybackManifest.NONE, playbackManifest(false, "https://media/video.m3u8", null))
        assertEquals(PlaybackManifest.NONE, playbackManifest(true, null, null))
    }

    @Test fun staticDashManifestPassesThroughUntouched() {
        val vod = buildManifest(
            dynamic = false,
            availabilityStartTimeMs = C.TIME_UNSET,
            videoReps = listOf(explicitRep("308", "video/webm", 0L, 10, 5L)),
        )
        val (normalized, anchor) = normalizeLiveDashManifest(vod, nowMs = 1_700_000_500_000L, anchoredStartMs = null)
        assertSame(vod, normalized)
        assertNull(anchor)
    }

    @Test fun dynamicLiveDashReanchorsDriftedClockAndCapsUpdatePeriod() {
        val nowMs = 1_700_000_600_000L
        // Stream segments end at 3600s, while MPD availabilityStartTime drifted 4 minutes earlier.
        val driftedStartMs = nowMs - 3_840_000L
        val live = buildManifest(
            dynamic = true,
            availabilityStartTimeMs = driftedStartMs,
            minUpdatePeriodMs = 15_000L,
            suggestedPresentationDelayMs = 25_000L,
            publishTimeMs = nowMs - 1_000L,
            videoReps = listOf(explicitRep("308", "video/webm", 3_580L, 10, 2L)), // ends at 3600s
            audioReps = listOf(explicitRep("251", "audio/webm", 3_580L, 10, 2L)), // ends at 3600s
        )
        val (normalized, anchor) = normalizeLiveDashManifest(live, nowMs = nowMs, anchoredStartMs = null)
        assertEquals(nowMs - 3_600_000L, normalized.availabilityStartTimeMs)
        assertEquals(nowMs - 3_600_000L, anchor)
        assertEquals(C.TIME_UNSET, normalized.suggestedPresentationDelayMs)
        assertNull(normalized.utcTiming)
        assertNull(normalized.serviceDescription)
        assertEquals(2_000L, normalized.minUpdatePeriodMs)
        assertEquals(live.publishTimeMs, normalized.publishTimeMs)
        assertEquals(live.timeShiftBufferDepthMs, normalized.timeShiftBufferDepthMs)
    }

    @Test fun dynamicLiveDashAnchorsToMinOfVideoAndAudioTail() {
        val nowMs = 1_700_000_600_000L
        val live = buildManifest(
            dynamic = true,
            availabilityStartTimeMs = nowMs - 4_000_000L,
            videoReps = listOf(explicitRep("308", "video/webm", 3_580L, 9, 2L)),  // ends at 3598s
            audioReps = listOf(explicitRep("251", "audio/webm", 3_580L, 10, 2L)), // ends at 3600s
        )
        val (normalized, _) = normalizeLiveDashManifest(live, nowMs = nowMs, anchoredStartMs = null)
        assertEquals(nowMs - 3_598_000L, normalized.availabilityStartTimeMs)
    }

    @Test fun dynamicLiveDashLocksAnchorAcrossNormalRefreshAndReanchorsOnLargeDrift() {
        val t0 = 1_700_000_600_000L
        val first = buildManifest(
            dynamic = true,
            availabilityStartTimeMs = t0 - 3_900_000L,
            videoReps = listOf(explicitRep("308", "video/webm", 3_580L, 10, 2L)), // ends at 3600s
        )
        val (_, lockedAnchor) = normalizeLiveDashManifest(first, nowMs = t0, anchoredStartMs = null)

        // 3s later, a new 2s segment arrives (drift = +1s, within hysteresis) -> anchor stays locked.
        val refreshNormal = buildManifest(
            dynamic = true,
            availabilityStartTimeMs = t0 - 3_900_000L,
            videoReps = listOf(explicitRep("308", "video/webm", 3_580L, 11, 2L)), // ends at 3602s
        )
        val (normNormal, anchorNormal) = normalizeLiveDashManifest(refreshNormal, nowMs = t0 + 3_000L, anchoredStartMs = lockedAnchor)
        assertEquals(lockedAnchor, anchorNormal)
        assertEquals(lockedAnchor, normNormal.availabilityStartTimeMs)

        // Stream stalls for 25s (drift = +25s > 15s threshold) -> re-anchors cleanly.
        val (normDrifted, anchorDrifted) = normalizeLiveDashManifest(refreshNormal, nowMs = t0 + 27_000L, anchoredStartMs = lockedAnchor)
        val expectedReanchor = (t0 + 27_000L) - 3_602_000L
        assertEquals(expectedReanchor, anchorDrifted)
        assertEquals(expectedReanchor, normDrifted.availabilityStartTimeMs)
    }

    @Test fun unboundedSegmentTemplateLeavesManifestUntouched() {
        val nowMs = 1_700_000_600_000L
        val originalStart = nowMs - 120_000L
        val unbounded = buildManifest(
            dynamic = true,
            availabilityStartTimeMs = originalStart,
            videoReps = listOf(unboundedRep("308", "video/webm")),
        )
        val (normalized, anchor) = normalizeLiveDashManifest(unbounded, nowMs = nowMs, anchoredStartMs = null)
        assertSame(unbounded, normalized)
        assertNull(anchor)
    }

    @Test fun liveConfigurationTargetsLowLatencyWithFasterCatchUp() {
        val config = liveMediaConfiguration()
        assertEquals(2_000L, config.targetOffsetMs)
        assertEquals(1_000L, config.minOffsetMs)
        assertEquals(3_500L, config.maxOffsetMs)
        assertEquals(0.95f, config.minPlaybackSpeed)
        assertEquals(1.10f, config.maxPlaybackSpeed)
    }

    @Test fun liveDashConfigurationKeepsEnoughEdgeHeadroomForHighResolutionChunks() {
        val config = liveDashMediaConfiguration()
        assertEquals(4_000L, config.targetOffsetMs)
        assertEquals(2_000L, config.minOffsetMs)
        assertEquals(8_000L, config.maxOffsetMs)
        assertEquals(0.96f, config.minPlaybackSpeed)
        assertEquals(1.06f, config.maxPlaybackSpeed)
    }

    @Test fun toLiveDashBaseUrlConvertsQueryUrlToPathStyleBaseUrl() {
        val queryUrl = "https://rr4---sn-2uuxa3vh-jb3sk.googlevideo.com/videoplayback?expire=1795116650&id=VbpauhOGs3U.1&itag=308&source=yt_live_broadcast&mime=video%2Fwebm&c=ANDROID&sig=ABC&sq=99&cpn=xyz123"
        val baseUrl = toLiveDashBaseUrl(queryUrl)
        assertEquals(
            "https://rr4---sn-2uuxa3vh-jb3sk.googlevideo.com/videoplayback/expire/1795116650/id/VbpauhOGs3U.1/itag/308/source/yt_live_broadcast/mime/video%2Fwebm/c/ANDROID/sig/ABC/cpn/xyz123/",
            baseUrl,
        )
    }

    @Test fun augmentLiveDashVideoRepresentationsAddsMissing2kAnd4kStreams() {
        val timeline = listOf(SegmentBase.SegmentTimelineElement(0L, 1_000L))
        val segmentBase = SegmentBase.SegmentTemplate(
            RangedUri("init", 0L, C.LENGTH_UNSET.toLong()),
            1_000L,
            0L,
            0L,
            C.INDEX_UNSET.toLong(),
            1_000L,
            timeline,
            C.TIME_UNSET,
            null,
            UrlTemplate.compile("sq/\$Number\$"),
            0L,
            0L,
        )
        val rep1080 = Representation.newInstance(
            Representation.REVISION_ID_DEFAULT,
            Format.Builder()
                .setId("299")
                .setContainerMimeType(MimeTypes.VIDEO_MP4)
                .setSampleMimeType(MimeTypes.VIDEO_H264)
                .setWidth(1920)
                .setHeight(1080)
                .setFrameRate(60f)
                .build(),
            listOf(BaseUrl("https://rr1.googlevideo.com/videoplayback/itag/299/")),
            segmentBase,
        )

        fun buildStream(itag: Int, width: Int, height: Int, fps: Int, bitrate: Int, format: MediaFormat, codec: String): VideoStream {
            val res = if (fps > 30) "${height}p$fps" else "${height}p"
            val item = buildVideoItagItem(
                itagId = itag,
                hasAudio = false,
                mediaFormat = format,
                resolution = res,
                width = width,
                height = height,
                fps = fps,
                bitrateBps = bitrate,
                codec = codec,
            )
            return VideoStream.Builder()
                .setId(itag.toString())
                .setContent("https://rr4.googlevideo.com/videoplayback?expire=1&itag=$itag&c=ANDROID", true)
                .setIsVideoOnly(true)
                .setResolution(res)
                .setMediaFormat(format)
                .setDeliveryMethod(DeliveryMethod.DASH)
                .setItagItem(item)
                .build()
        }

        val extras = listOf(
            buildStream(299, 1920, 1080, 60, 5_144_200, MediaFormat.MPEG_4, "avc1.4D402A"),
            buildStream(303, 1920, 1080, 60, 4_500_000, MediaFormat.WEBM, "vp9"),
            buildStream(308, 2560, 1440, 60, 9_016_000, MediaFormat.WEBM, "vp9"),
            buildStream(400, 2560, 1440, 60, 9_016_000, MediaFormat.MPEG_4, "av01.0.12M.08"),
            buildStream(315, 3840, 2160, 60, 18_000_000, MediaFormat.WEBM, "vp9"),
        )

        val augmented = augmentLiveDashVideoRepresentations(listOf(rep1080), segmentBase, extras)
        assertEquals(listOf("299", "308", "400", "315"), augmented.map { it.format.id })
        val rep308 = augmented.first { it.format.id == "308" }
        assertEquals(2560, rep308.format.width)
        assertEquals(1440, rep308.format.height)
        assertEquals(60f, rep308.format.frameRate, 0.01f)
        assertEquals(MimeTypes.VIDEO_WEBM, rep308.format.containerMimeType)
        assertEquals(MimeTypes.VIDEO_VP9, rep308.format.sampleMimeType)
        assertEquals(
            "https://rr4.googlevideo.com/videoplayback/expire/1/itag/308/c/ANDROID/",
            rep308.baseUrls.first().url,
        )
        val rep400 = augmented.first { it.format.id == "400" }
        assertEquals(MimeTypes.VIDEO_MP4, rep400.format.containerMimeType)
        assertEquals(MimeTypes.VIDEO_AV1, rep400.format.sampleMimeType)
    }

    private fun postLiveTemplateRep(
        id: String,
        mime: String,
        presentationTimeOffsetSec: Long,
        startNumber: Long,
        firstTimelineSec: Long,
        segmentCount: Int,
        segmentDurSec: Long = 1L,
        bitrate: Int = Format.NO_VALUE,
        baseUrl: String = "https://manifest.googlevideo.com/",
        withInit: Boolean = false,
    ): Representation {
        val timeline = List(segmentCount) { index ->
            SegmentBase.SegmentTimelineElement(
                (firstTimelineSec + index * segmentDurSec) * 1_000L,
                segmentDurSec * 1_000L,
            )
        }
        val ctor = SegmentBase.SegmentTemplate::class.java.getConstructor(
            RangedUri::class.java,
            Long::class.javaPrimitiveType,
            Long::class.javaPrimitiveType,
            Long::class.javaPrimitiveType,
            Long::class.javaPrimitiveType,
            Long::class.javaPrimitiveType,
            List::class.java,
            Long::class.javaPrimitiveType,
            UrlTemplate::class.java,
            UrlTemplate::class.java,
            Long::class.javaPrimitiveType,
            Long::class.javaPrimitiveType,
        )
        val template = ctor.newInstance(
            if (withInit) RangedUri("init", 0L, C.LENGTH_UNSET.toLong()) else null,
            1_000L,
            presentationTimeOffsetSec * 1_000L,
            startNumber,
            C.INDEX_UNSET.toLong(),
            segmentDurSec * 1_000L,
            timeline,
            C.TIME_UNSET,
            null,
            UrlTemplate.compile("sq/\$Number\$"),
            0L,
            0L,
        )
        return Representation.newInstance(
            Representation.REVISION_ID_DEFAULT,
            Format.Builder().setId(id).setSampleMimeType(mime).setAverageBitrate(bitrate).build(),
            listOf(BaseUrl(baseUrl)),
            template,
        )
    }

    @Test fun staticPostLiveDvrDashExpandsFullRecordingWhenStartSegmentReachable() {
        // Mirrors VbpauhOGs3U (6h37m58s): MPD only lists last 2h (sq/16678..sq/23877),
        // while sq/0..sq/23877 are all reachable on the same BaseURL.
        val audioLow = postLiveTemplateRep("139", MimeTypes.AUDIO_AAC, 7_517L, 16_678L, 16_678L, 7_200, bitrate = 64_000, baseUrl = "https://rr1.googlevideo.com/itag/139/")
        val audioHigh = postLiveTemplateRep("140", MimeTypes.AUDIO_AAC, 7_517L, 16_678L, 16_678L, 7_200, bitrate = 144_000, baseUrl = "https://rr1.googlevideo.com/itag/140/")
        val videoRep = postLiveTemplateRep("299", MimeTypes.VIDEO_H264, 7_517L, 16_678L, 16_678L, 7_200, bitrate = 5_144_200, baseUrl = "https://rr1.googlevideo.com/itag/299/")
        val period = Period(
            "0",
            7_517_000L,
            listOf(
                AdaptationSet(0L, C.TRACK_TYPE_AUDIO, listOf(audioLow, audioHigh), emptyList(), emptyList(), emptyList()),
                AdaptationSet(1L, C.TRACK_TYPE_VIDEO, listOf(videoRep), emptyList(), emptyList(), emptyList()),
            ),
        )
        val broken = DashManifest(
            1_700_000_000_000L,
            7_200_000L,
            1_500L,
            false,
            C.TIME_UNSET,
            C.TIME_UNSET,
            C.TIME_UNSET,
            C.TIME_UNSET,
            null,
            null,
            null,
            listOf(period),
            emptyList(),
        )
        val probedUrls = mutableListOf<String>()
        val expanded = normalizeStaticDashManifest(broken) { url ->
            probedUrls += url
            true
        }
        assertEquals(listOf("https://rr1.googlevideo.com/itag/139/sq/0"), probedUrls)
        assertEquals(23_878_000L, expanded.durationMs)
        assertEquals(0L, expanded.getPeriod(0).startMs)
        assertEquals(23_878_000L, expanded.getPeriodDurationMs(0))

        val expandedVideo = expanded.getPeriod(0).adaptationSets[1].representations[0]
        assertNull(expandedVideo.initializationUri)
        assertEquals(0L, expandedVideo.presentationTimeOffsetUs)
        val index = expandedVideo.index!!
        assertEquals(0L, index.firstSegmentNum)
        assertEquals(23_878L, index.getSegmentCount(C.TIME_UNSET))
        assertEquals(RangedUri("sq/0", 0L, C.LENGTH_UNSET.toLong()), index.getSegmentUrl(0L))
        assertEquals(RangedUri("sq/23877", 0L, C.LENGTH_UNSET.toLong()), index.getSegmentUrl(23_877L))
        assertEquals(0L, index.getTimeUs(0L))
        assertEquals(23_877_000_000L, index.getTimeUs(23_877L))
    }

    @Test fun staticPostLiveDvrDashCapsExpansionToMax12HourDvrWindow() {
        // 14h stream (50,400 segments, 1s each): MPD lists last 2h (43200..50399).
        // Must cap expansion to 12h - 60s safety margin (startNumber=7260) with matching PTO.
        val audioRep = postLiveTemplateRep("139", MimeTypes.AUDIO_AAC, 43_200L, 43_200L, 43_200L, 7_200, bitrate = 64_000, baseUrl = "https://rr1.googlevideo.com/itag/139/")
        val videoRep = postLiveTemplateRep("299", MimeTypes.VIDEO_H264, 43_200L, 43_200L, 43_200L, 7_200, bitrate = 5_000_000, baseUrl = "https://rr1.googlevideo.com/itag/299/")
        val period = Period(
            "0",
            43_200_000L,
            listOf(
                AdaptationSet(0L, C.TRACK_TYPE_AUDIO, listOf(audioRep), emptyList(), emptyList(), emptyList()),
                AdaptationSet(1L, C.TRACK_TYPE_VIDEO, listOf(videoRep), emptyList(), emptyList(), emptyList()),
            ),
        )
        val manifest = DashManifest(
            1_700_000_000_000L,
            7_200_000L,
            1_500L,
            false,
            C.TIME_UNSET,
            C.TIME_UNSET,
            C.TIME_UNSET,
            C.TIME_UNSET,
            null,
            null,
            null,
            listOf(period),
            emptyList(),
        )
        val probedUrls = mutableListOf<String>()
        val expanded = normalizeStaticDashManifest(manifest) { url ->
            probedUrls += url
            true
        }
        assertEquals(listOf("https://rr1.googlevideo.com/itag/139/sq/7260"), probedUrls)
        assertEquals(43_140_000L, expanded.durationMs)
        val expandedVideo = expanded.getPeriod(0).adaptationSets[1].representations[0]
        assertEquals(7_260_000_000L, expandedVideo.presentationTimeOffsetUs)
        val index = expandedVideo.index!!
        assertEquals(7_260L, index.firstSegmentNum)
        assertEquals(43_140L, index.getSegmentCount(C.TIME_UNSET))
        assertEquals(0L, index.getTimeUs(7_260L))
    }

    @Test fun staticPostLiveDvrDashFallsBackTo2HourWindowWhenStartSegmentUnavailable() {
        val audioRep = postLiveTemplateRep("139", MimeTypes.AUDIO_AAC, 7_517L, 16_678L, 16_678L, 7_200, bitrate = 64_000)
        val videoRep = postLiveTemplateRep("299", MimeTypes.VIDEO_H264, 7_517L, 16_678L, 16_678L, 7_200, bitrate = 5_000_000)
        val period = Period(
            "0",
            7_517_000L,
            listOf(
                AdaptationSet(0L, C.TRACK_TYPE_AUDIO, listOf(audioRep), emptyList(), emptyList(), emptyList()),
                AdaptationSet(1L, C.TRACK_TYPE_VIDEO, listOf(videoRep), emptyList(), emptyList(), emptyList()),
            ),
        )
        val broken = DashManifest(
            1_700_000_000_000L,
            7_200_000L,
            1_500L,
            false,
            C.TIME_UNSET,
            C.TIME_UNSET,
            C.TIME_UNSET,
            C.TIME_UNSET,
            null,
            null,
            null,
            listOf(period),
            emptyList(),
        )
        val normalized = normalizeStaticDashManifest(broken) { false }
        assertEquals(23_878_000L, normalized.durationMs)
        assertEquals(16_361_000L, normalized.getPeriodDurationMs(0))
        assertEquals(16_678L, normalized.getPeriod(0).adaptationSets[1].representations[0].index!!.firstSegmentNum)
    }

    @Test fun staticPostLiveDvrDashFixesNegativePeriodDuration() {
        // Mirrors YouTube mpd_version=7 static DVR manifest for a 6.6h post-live replay:
        // mediaPresentationDuration=7200s, Period start=7517s, PTO=7517s, segments t=16678s..23878s.
        val videoRep = postLiveTemplateRep("299", MimeTypes.VIDEO_H264, 7_517L, 16_678L, 16_678L, 7_200)
        val audioRep = postLiveTemplateRep("140", MimeTypes.AUDIO_AAC, 7_517L, 16_678L, 16_678L, 7_200)
        val period = Period(
            "0",
            7_517_000L,
            listOf(
                AdaptationSet(0L, C.TRACK_TYPE_AUDIO, listOf(audioRep), emptyList(), emptyList(), emptyList()),
                AdaptationSet(1L, C.TRACK_TYPE_VIDEO, listOf(videoRep), emptyList(), emptyList(), emptyList()),
            ),
        )
        val broken = DashManifest(
            1_700_000_000_000L,
            7_200_000L,
            1_500L,
            false,
            C.TIME_UNSET,
            C.TIME_UNSET,
            C.TIME_UNSET,
            C.TIME_UNSET,
            null,
            null,
            null,
            listOf(period),
            emptyList(),
        )
        assertEquals(-317_000L, broken.getPeriodDurationMs(0))

        val normalized = normalizeStaticDashManifest(broken)
        assertEquals(23_878_000L, normalized.durationMs)
        assertEquals(16_361_000L, normalized.getPeriodDurationMs(0))
        val index = normalized.getPeriod(0).adaptationSets[1].representations[0].index!!
        val firstStartUs = index.getTimeUs(index.firstSegmentNum)
        val lastSegNum = index.firstSegmentNum + index.getSegmentCount(C.TIME_UNSET) - 1L
        val lastEndUs = index.getTimeUs(lastSegNum) + index.getDurationUs(lastSegNum, C.TIME_UNSET)
        assertEquals(9_161_000_000L, firstStartUs)
        assertEquals(16_361_000_000L, lastEndUs)
        assertEquals(7_200_000_000L, lastEndUs - firstStartUs)
    }

    @Test fun staticPostLiveDvrDashFixesTruncatedPositivePeriodDuration() {
        // 3h stream with 2h DVR window: Period start=3600s, mediaPresentationDuration=7200s ->
        // unnormalized getPeriodDurationMs(0) is truncated to 3600s instead of 7200s.
        val videoRep = postLiveTemplateRep("299", MimeTypes.VIDEO_H264, 3_600L, 3_600L, 3_600L, 7_200)
        val period = Period(
            "0",
            3_600_000L,
            listOf(AdaptationSet(1L, C.TRACK_TYPE_VIDEO, listOf(videoRep), emptyList(), emptyList(), emptyList())),
        )
        val truncated = DashManifest(
            C.TIME_UNSET,
            7_200_000L,
            1_500L,
            false,
            C.TIME_UNSET,
            C.TIME_UNSET,
            C.TIME_UNSET,
            C.TIME_UNSET,
            null,
            null,
            null,
            listOf(period),
            emptyList(),
        )
        assertEquals(3_600_000L, truncated.getPeriodDurationMs(0))

        val normalized = normalizeStaticDashManifest(truncated)
        assertEquals(10_800_000L, normalized.durationMs)
        assertEquals(7_200_000L, normalized.getPeriodDurationMs(0))
    }

    @Test fun staticNormalVodDashPassesThroughUntouched() {
        val vod = buildManifest(
            dynamic = false,
            availabilityStartTimeMs = C.TIME_UNSET,
            videoReps = listOf(explicitRep("308", "video/webm", 0L, 60, 5L)),
        )
        assertSame(vod, normalizeStaticDashManifest(vod))
    }

    @Test fun augmentLiveDashVideoRepresentationsSkipsNonSqManifests() {
        val vodRep = unboundedRep("299", MimeTypes.VIDEO_H264)
        val template = SegmentBase.SegmentTemplate(
            RangedUri("init", 0L, C.LENGTH_UNSET.toLong()),
            1_000L,
            0L,
            1L,
            C.INDEX_UNSET.toLong(),
            2_000L,
            null,
            C.TIME_UNSET,
            UrlTemplate.compile("init.mp4"),
            UrlTemplate.compile("seg-\$Number\$.m4s"),
            0L,
            0L,
        )
        val extra = VideoStream.Builder()
            .setId("308")
            .setContent("https://rr4.googlevideo.com/videoplayback?expire=1&itag=308&c=ANDROID", true)
            .setIsVideoOnly(true)
            .setResolution("1440p60")
            .setMediaFormat(MediaFormat.WEBM)
            .setDeliveryMethod(DeliveryMethod.DASH)
            .setItagItem(buildVideoItagItem(308, false, MediaFormat.WEBM, "1440p60", 2560, 1440, 60, 9_016_000, codec = "vp9"))
            .build()
        val result = augmentLiveDashVideoRepresentations(listOf(vodRep), template, listOf(extra))
        assertEquals(listOf("299"), result.map { it.format.id })
    }

    @Test fun augmentLiveDashVideoRepresentationsAcceptsPostLiveStreamsMarkedNotUrl() {
        val segmentBase = SegmentBase.SegmentTemplate(
            RangedUri("init", 0L, C.LENGTH_UNSET.toLong()),
            1_000L,
            0L,
            0L,
            C.INDEX_UNSET.toLong(),
            1_000L,
            listOf(SegmentBase.SegmentTimelineElement(0L, 1_000L)),
            C.TIME_UNSET,
            null,
            UrlTemplate.compile("sq/\$Number\$"),
            0L,
            0L,
        )
        val rep1080 = Representation.newInstance(
            Representation.REVISION_ID_DEFAULT,
            Format.Builder().setId("299").setContainerMimeType(MimeTypes.VIDEO_MP4)
                .setSampleMimeType(MimeTypes.VIDEO_H264).setWidth(1920).setHeight(1080).build(),
            listOf(BaseUrl("https://rr1.googlevideo.com/videoplayback/itag/299/")),
            segmentBase,
        )
        // NewPipe returns post-live DVR streams with isUrl=false even though content is the signed URL.
        val extra = VideoStream.Builder()
            .setId("308")
            .setContent("https://rr2.googlevideo.com/videoplayback?expire=1&itag=308&c=VISIONOS", false)
            .setIsVideoOnly(true)
            .setResolution("1440p60")
            .setMediaFormat(MediaFormat.WEBM)
            .setDeliveryMethod(DeliveryMethod.DASH)
            .setItagItem(buildVideoItagItem(308, false, MediaFormat.WEBM, "1440p60", 2560, 1440, 60, 9_016_000, codec = "vp9"))
            .build()
        val result = augmentLiveDashVideoRepresentations(listOf(rep1080), segmentBase, listOf(extra))
        assertEquals(listOf("299", "308"), result.map { it.format.id })
        assertEquals(
            "https://rr2.googlevideo.com/videoplayback/expire/1/itag/308/c/VISIONOS/",
            result.last().baseUrls.first().url,
        )
    }

    @Test fun staticPostLiveDvrDashExpandsAugmented1440pRepresentations() {
        val timeline = List(7_200) { index ->
            SegmentBase.SegmentTimelineElement((16_678L + index) * 1_000L, 1_000L)
        }
        val ctor = SegmentBase.SegmentTemplate::class.java.getConstructor(
            RangedUri::class.java,
            Long::class.javaPrimitiveType,
            Long::class.javaPrimitiveType,
            Long::class.javaPrimitiveType,
            Long::class.javaPrimitiveType,
            Long::class.javaPrimitiveType,
            List::class.java,
            Long::class.javaPrimitiveType,
            UrlTemplate::class.java,
            UrlTemplate::class.java,
            Long::class.javaPrimitiveType,
            Long::class.javaPrimitiveType,
        )
        val segBase = ctor.newInstance(
            null,
            1_000L,
            7_517_000L,
            16_678L,
            C.INDEX_UNSET.toLong(),
            1_000L,
            timeline,
            C.TIME_UNSET,
            null,
            UrlTemplate.compile("sq/\$Number\$"),
            0L,
            0L,
        )
        val audioLow = postLiveTemplateRep("139", MimeTypes.AUDIO_AAC, 7_517L, 16_678L, 16_678L, 7_200, bitrate = 64_000, baseUrl = "https://rr1.googlevideo.com/itag/139/")
        val rep1080 = Representation.newInstance(
            Representation.REVISION_ID_DEFAULT,
            Format.Builder()
                .setId("299")
                .setContainerMimeType(MimeTypes.VIDEO_MP4)
                .setSampleMimeType(MimeTypes.VIDEO_H264)
                .setWidth(1920)
                .setHeight(1080)
                .setFrameRate(60f)
                .setAverageBitrate(5_144_200)
                .build(),
            listOf(BaseUrl("https://rr1.googlevideo.com/itag/299/")),
            segBase,
        )
        val extras = listOf(
            VideoStream.Builder()
                .setId("308")
                .setContent("https://rr4.googlevideo.com/videoplayback?expire=1&itag=308&c=ANDROID", true)
                .setIsVideoOnly(true)
                .setResolution("1440p60")
                .setMediaFormat(MediaFormat.WEBM)
                .setDeliveryMethod(DeliveryMethod.DASH)
                .setItagItem(buildVideoItagItem(308, false, MediaFormat.WEBM, "1440p60", 2560, 1440, 60, 9_016_000, codec = "vp9"))
                .build(),
            VideoStream.Builder()
                .setId("400")
                .setContent("https://rr4.googlevideo.com/videoplayback?expire=1&itag=400&c=ANDROID", true)
                .setIsVideoOnly(true)
                .setResolution("1440p60")
                .setMediaFormat(MediaFormat.MPEG_4)
                .setDeliveryMethod(DeliveryMethod.DASH)
                .setItagItem(buildVideoItagItem(400, false, MediaFormat.MPEG_4, "1440p60", 2560, 1440, 60, 9_016_000, codec = "av01.0.12M.08"))
                .build(),
        )
        val videoReps = augmentLiveDashVideoRepresentations(listOf(rep1080), segBase, extras)
        assertEquals(listOf("299", "308", "400"), videoReps.map { it.format.id })

        val manifest = DashManifest(
            1_700_000_000_000L,
            7_200_000L,
            1_500L,
            false,
            C.TIME_UNSET,
            C.TIME_UNSET,
            C.TIME_UNSET,
            C.TIME_UNSET,
            null,
            null,
            null,
            listOf(
                Period(
                    "0",
                    7_517_000L,
                    listOf(
                        AdaptationSet(0L, C.TRACK_TYPE_AUDIO, listOf(audioLow), emptyList(), emptyList(), emptyList()),
                        AdaptationSet(1L, C.TRACK_TYPE_VIDEO, videoReps, emptyList(), emptyList(), emptyList()),
                    ),
                ),
            ),
            emptyList(),
        )
        val expanded = normalizeStaticDashManifest(manifest) { true }
        assertEquals(23_878_000L, expanded.durationMs)
        val expandedVideo = expanded.getPeriod(0).adaptationSets.first { it.type == C.TRACK_TYPE_VIDEO }
        assertEquals(listOf("299", "308", "400"), expandedVideo.representations.map { it.format.id })
        val rep308 = expandedVideo.representations.first { it.format.id == "308" }
        assertEquals(1440, rep308.format.height)
        assertNull(rep308.initializationUri)
        val idx308 = rep308.index!!
        assertEquals(0L, idx308.firstSegmentNum)
        assertEquals(23_878L, idx308.getSegmentCount(C.TIME_UNSET))
        assertEquals(0L, idx308.getTimeUs(0L))
        assertEquals(23_877_000_000L, idx308.getTimeUs(23_877L))
        assertEquals(
            "https://rr4.googlevideo.com/videoplayback/expire/1/itag/308/c/ANDROID/",
            rep308.baseUrls.first().url,
        )
    }

    @Test fun videoKeyExtractsIdFromLiveAndShareUrls() {
        assertEquals("VbpauhOGs3U", videoKey("https://www.youtube.com/live/VbpauhOGs3U?si=tHj-M4n0QSE22bop"))
        assertEquals("B19_pD6C4MY", videoKey("https://youtu.be/B19_pD6C4MY?si=NTNM9aE3HBMH7QGF"))
        assertEquals("VbpauhOGs3U", videoKey("https://www.youtube.com/embed/VbpauhOGs3U"))
        assertEquals("VbpauhOGs3U", videoKey("https://www.youtube.com/watch?v=VbpauhOGs3U"))
    }
}
