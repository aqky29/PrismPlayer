package id.flufclip.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.DrmInitData
import androidx.media3.common.Format
import androidx.media3.common.Label
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.dash.DashSegmentIndex
import androidx.media3.exoplayer.dash.manifest.AdaptationSet
import androidx.media3.exoplayer.dash.manifest.BaseUrl
import androidx.media3.exoplayer.dash.manifest.DashManifest
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.dash.manifest.Descriptor
import androidx.media3.exoplayer.dash.manifest.Period
import androidx.media3.exoplayer.dash.manifest.RangedUri
import androidx.media3.exoplayer.dash.manifest.Representation
import androidx.media3.exoplayer.dash.manifest.SegmentBase
import androidx.media3.exoplayer.dash.manifest.UrlTemplate
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.InputStream
import kotlin.math.abs

internal enum class PlaybackManifest { HLS, DASH, NONE }

private const val LIVE_DASH_REANCHOR_AHEAD_MS = 5_000L
private const val LIVE_DASH_REANCHOR_BEHIND_MS = 15_000L
private const val LIVE_DASH_MIN_UPDATE_FLOOR_MS = 1_000L
private const val LIVE_DASH_TARGET_UPDATE_MIN_MS = 2_000L
private const val LIVE_DASH_TARGET_UPDATE_MAX_MS = 4_000L
private const val LIVE_DASH_DEFAULT_UPDATE_MS = 3_000L
private const val POST_LIVE_MAX_DVR_MS = 43_200_000L // 12 hours (YouTube max DVR retention)
private const val POST_LIVE_DVR_EDGE_MARGIN_MS = 60_000L
private const val POST_LIVE_MIN_SEG_DUR_MS = 500L
private const val POST_LIVE_MAX_SEG_DUR_MS = 10_000L

/** Prefer DASH for live streams (unlocks 1440p/2160p and full DVR) with instant HLS fallback when disabled or unavailable. */
internal fun playbackManifest(
    isLive: Boolean,
    hlsUrl: String?,
    dashUrl: String?,
    allowLiveDash: Boolean = true,
): PlaybackManifest = when {
    isLive && allowLiveDash && !dashUrl.isNullOrBlank() -> PlaybackManifest.DASH
    isLive && !hlsUrl.isNullOrBlank() -> PlaybackManifest.HLS
    !dashUrl.isNullOrBlank() -> PlaybackManifest.DASH
    else -> PlaybackManifest.NONE
}

/**
 * Re-anchors YouTube's dynamic live DASH manifest against the local wall clock using the last
 * explicit segment in the MPD so Media3 does not lag minutes behind live when `availabilityStartTime`
 * drifts from actual segment ingest timestamps. Static (VOD) and unbounded manifests pass through untouched.
 */
internal fun normalizeLiveDashManifest(
    manifest: DashManifest,
    nowMs: Long,
    anchoredStartMs: Long?,
): Pair<DashManifest, Long?> {
    if (!manifest.dynamic || manifest.periodCount <= 0) return manifest to anchoredStartMs

    val periodIndex = manifest.periodCount - 1
    val period = manifest.getPeriod(periodIndex)
    val periodDurationUs = manifest.getPeriodDurationUs(periodIndex)

    var videoEndUs: Long? = null
    var audioEndUs: Long? = null
    var sampleSegmentDurationMs: Long? = null

    for (adaptationSet in period.adaptationSets) {
        if (adaptationSet.type != C.TRACK_TYPE_VIDEO && adaptationSet.type != C.TRACK_TYPE_AUDIO) continue
        var setMaxEndUs: Long? = null
        for (representation in adaptationSet.representations) {
            val index = representation.index ?: continue
            val segmentCount = index.getSegmentCount(periodDurationUs)
            if (segmentCount <= 0L || segmentCount == DashSegmentIndex.INDEX_UNBOUNDED.toLong()) continue
            val lastSegNum = index.firstSegmentNum + segmentCount - 1L
            val lastStartUs = index.getTimeUs(lastSegNum)
            val lastDurationUs = index.getDurationUs(lastSegNum, periodDurationUs)
            if (lastStartUs < 0L || lastDurationUs <= 0L) continue
            val repEndUs = lastStartUs + lastDurationUs
            if (setMaxEndUs == null || repEndUs > setMaxEndUs) setMaxEndUs = repEndUs
            val durMs = lastDurationUs / 1_000L
            if (durMs in 500L..15_000L && (sampleSegmentDurationMs == null || durMs < sampleSegmentDurationMs)) {
                sampleSegmentDurationMs = durMs
            }
        }
        if (setMaxEndUs != null) {
            if (adaptationSet.type == C.TRACK_TYPE_VIDEO) {
                videoEndUs = if (videoEndUs == null) setMaxEndUs else maxOf(videoEndUs, setMaxEndUs)
            } else {
                audioEndUs = if (audioEndUs == null) setMaxEndUs else maxOf(audioEndUs, setMaxEndUs)
            }
        }
    }

    val commonEndUs = when {
        videoEndUs != null && audioEndUs != null -> minOf(videoEndUs, audioEndUs)
        videoEndUs != null -> videoEndUs
        audioEndUs != null -> audioEndUs
        else -> null
    } ?: return manifest to anchoredStartMs

    val periodStartMs = if (period.startMs == C.TIME_UNSET) 0L else period.startMs
    val explicitEndMs = periodStartMs + (commonEndUs / 1_000L)
    if (explicitEndMs <= 0L) return manifest to anchoredStartMs

    val candidateStartMs = nowMs - explicitEndMs
    val nextAnchor = if (anchoredStartMs == null) {
        candidateStartMs
    } else {
        val driftMs = (nowMs - anchoredStartMs) - explicitEndMs
        if (driftMs < -LIVE_DASH_REANCHOR_AHEAD_MS || driftMs > LIVE_DASH_REANCHOR_BEHIND_MS) {
            candidateStartMs
        } else {
            anchoredStartMs
        }
    }

    val targetUpdateCapMs = sampleSegmentDurationMs
        ?.coerceIn(LIVE_DASH_TARGET_UPDATE_MIN_MS, LIVE_DASH_TARGET_UPDATE_MAX_MS)
        ?: LIVE_DASH_DEFAULT_UPDATE_MS
    val effectiveMinUpdateMs = when {
        manifest.minUpdatePeriodMs == C.TIME_UNSET -> targetUpdateCapMs
        manifest.minUpdatePeriodMs > targetUpdateCapMs -> targetUpdateCapMs
        else -> manifest.minUpdatePeriodMs.coerceAtLeast(LIVE_DASH_MIN_UPDATE_FLOOR_MS)
    }

    val periods = List(manifest.periodCount) { manifest.getPeriod(it) }
    val normalized = DashManifest(
        nextAnchor,
        manifest.durationMs,
        manifest.minBufferTimeMs,
        manifest.dynamic,
        effectiveMinUpdateMs,
        manifest.timeShiftBufferDepthMs,
        C.TIME_UNSET,
        manifest.publishTimeMs,
        manifest.programInformation,
        null,
        null,
        periods,
        manifest.locations,
    )
    return normalized to nextAnchor
}

/**
 * Fixes YouTube post-live DVR static DASH manifests where:
 * 1. `mediaPresentationDuration` only reports the 2h MPD window length while `<Period start>` and
 *    segment timelines stay offset into the full broadcast (causing negative/truncated period
 *    durations and immediate `STATE_ENDED`).
 * 2. The MPD `<SegmentTimeline>` only lists the last 2 hours (`sq/N..sq/M`) even though YouTube
 *    retains up to 12 hours (`sq/0..sq/M`) on the same BaseURL. When earlier segments are uniform,
 *    aligned with broadcast origin, and verified reachable by [probeSegmentAvailable], expands the
 *    template back to the full available replay.
 */
internal fun normalizeStaticDashManifest(
    manifest: DashManifest,
    probeSegmentAvailable: ((String) -> Boolean)? = null,
): DashManifest {
    if (manifest.dynamic || manifest.periodCount <= 0 || manifest.durationMs == C.TIME_UNSET) {
        return manifest
    }

    val lastIndex = manifest.periodCount - 1
    val lastPeriod = manifest.getPeriod(lastIndex)
    val periodStartMs = if (lastPeriod.startMs == C.TIME_UNSET) 0L else lastPeriod.startMs

    var videoMinStartUs: Long? = null
    var audioMinStartUs: Long? = null
    var videoMaxEndUs: Long? = null
    var audioMaxEndUs: Long? = null

    for (adaptationSet in lastPeriod.adaptationSets) {
        if (adaptationSet.type != C.TRACK_TYPE_VIDEO && adaptationSet.type != C.TRACK_TYPE_AUDIO) continue
        var setMinStartUs: Long? = null
        var setMaxEndUs: Long? = null
        for (representation in adaptationSet.representations) {
            val index = representation.index ?: continue
            val segmentCount = index.getSegmentCount(C.TIME_UNSET)
            if (segmentCount <= 0L || segmentCount == DashSegmentIndex.INDEX_UNBOUNDED.toLong()) continue
            val firstSegNum = index.firstSegmentNum
            val lastSegNum = firstSegNum + segmentCount - 1L
            val firstStartUs = index.getTimeUs(firstSegNum)
            val lastStartUs = index.getTimeUs(lastSegNum)
            val lastDurationUs = index.getDurationUs(lastSegNum, C.TIME_UNSET)
            if (lastDurationUs <= 0L || lastDurationUs == C.TIME_UNSET) continue
            val repEndUs = lastStartUs + lastDurationUs
            if (setMinStartUs == null || firstStartUs < setMinStartUs) setMinStartUs = firstStartUs
            if (setMaxEndUs == null || repEndUs > setMaxEndUs) setMaxEndUs = repEndUs
        }
        if (setMaxEndUs != null && setMinStartUs != null) {
            if (adaptationSet.type == C.TRACK_TYPE_VIDEO) {
                videoMinStartUs = if (videoMinStartUs == null) setMinStartUs else minOf(videoMinStartUs, setMinStartUs)
                videoMaxEndUs = if (videoMaxEndUs == null) setMaxEndUs else maxOf(videoMaxEndUs, setMaxEndUs)
            } else {
                audioMinStartUs = if (audioMinStartUs == null) setMinStartUs else minOf(audioMinStartUs, setMinStartUs)
                audioMaxEndUs = if (audioMaxEndUs == null) setMaxEndUs else maxOf(audioMaxEndUs, setMaxEndUs)
            }
        }
    }

    val commonEndUs = when {
        videoMaxEndUs != null && audioMaxEndUs != null -> minOf(videoMaxEndUs, audioMaxEndUs)
        videoMaxEndUs != null -> videoMaxEndUs
        audioMaxEndUs != null -> audioMaxEndUs
        else -> return manifest
    }
    if (commonEndUs <= 0L) return manifest

    val commonStartUs = when {
        videoMinStartUs != null && audioMinStartUs != null -> maxOf(videoMinStartUs, audioMinStartUs)
        videoMinStartUs != null -> videoMinStartUs
        audioMinStartUs != null -> audioMinStartUs
        else -> 0L
    }

    if (manifest.periodCount == 1 && probeSegmentAvailable != null) {
        tryExpandPostLiveDvrManifest(manifest, lastPeriod, periodStartMs, probeSegmentAvailable)?.let { return it }
    }

    val expectedPeriodDurationMs = (commonEndUs + 999L) / 1_000L
    val currentPeriodDurationMs = manifest.getPeriodDurationMs(lastIndex)
    val firstStartMs = commonStartUs / 1_000L
    val needsFix = currentPeriodDurationMs <= 0L ||
        ((periodStartMs > 0L || firstStartMs > 0L) && currentPeriodDurationMs + 1_000L < expectedPeriodDurationMs)
    if (!needsFix) return manifest

    val fixedDurationMs = periodStartMs + expectedPeriodDurationMs
    val periods = List(manifest.periodCount) { manifest.getPeriod(it) }
    return DashManifest(
        manifest.availabilityStartTimeMs,
        fixedDurationMs,
        manifest.minBufferTimeMs,
        manifest.dynamic,
        manifest.minUpdatePeriodMs,
        manifest.timeShiftBufferDepthMs,
        manifest.suggestedPresentationDelayMs,
        manifest.publishTimeMs,
        manifest.programInformation,
        manifest.utcTiming,
        manifest.serviceDescription,
        periods,
        manifest.locations,
    )
}

private fun tryExpandPostLiveDvrManifest(
    manifest: DashManifest,
    period: Period,
    periodStartMs: Long,
    probeSegmentAvailable: (String) -> Boolean,
): DashManifest? {
    val avSets = period.adaptationSets.filter {
        it.type == C.TRACK_TYPE_VIDEO || it.type == C.TRACK_TYPE_AUDIO
    }
    if (avSets.isEmpty()) return null

    var commonFirstSegNum: Long? = null
    var commonLastSegNum: Long? = null
    var commonSegDurMs: Long? = null
    var probeBaseUrl: String? = null
    var probeBandwidth = Int.MAX_VALUE

    for (set in avSets) {
        if (set.representations.isEmpty()) return null
        for (rep in set.representations) {
            val index = rep.index ?: return null
            val segCount = index.getSegmentCount(C.TIME_UNSET)
            if (segCount <= 0L || segCount == DashSegmentIndex.INDEX_UNBOUNDED.toLong()) return null
            val firstSegNum = index.firstSegmentNum
            if (firstSegNum <= 0L) return null
            val lastSegNum = firstSegNum + segCount - 1L

            val expectedFirstUri = RangedUri("sq/$firstSegNum", 0L, C.LENGTH_UNSET.toLong())
            if (index.getSegmentUrl(firstSegNum) != expectedFirstUri) return null

            val firstDurUs = index.getDurationUs(firstSegNum, C.TIME_UNSET)
            val lastDurUs = index.getDurationUs(lastSegNum, C.TIME_UNSET)
            if (firstDurUs <= 0L || firstDurUs != lastDurUs || firstDurUs % 1_000L != 0L) return null
            val segDurMs = firstDurUs / 1_000L
            if (segDurMs !in POST_LIVE_MIN_SEG_DUR_MS..POST_LIVE_MAX_SEG_DUR_MS) return null

            val firstStartUs = index.getTimeUs(firstSegNum)
            val lastEndUs = index.getTimeUs(lastSegNum) + lastDurUs
            if (lastEndUs - firstStartUs != segCount * firstDurUs) return null

            // Confirm continuous broadcast timeline: sq/k corresponds to media timestamp k * segDurMs.
            val actualFirstBroadcastMs = periodStartMs + (firstStartUs / 1_000L)
            if (abs(actualFirstBroadcastMs - firstSegNum * segDurMs) > segDurMs) return null

            if (commonFirstSegNum == null) {
                commonFirstSegNum = firstSegNum
                commonLastSegNum = lastSegNum
                commonSegDurMs = segDurMs
            } else if (commonFirstSegNum != firstSegNum || commonLastSegNum != lastSegNum || commonSegDurMs != segDurMs) {
                return null
            }

            val base = rep.baseUrls.firstOrNull()?.url?.takeIf { it.isNotBlank() } ?: return null
            val bw = rep.format.bitrate.takeIf { it > 0 } ?: Int.MAX_VALUE
            val preferAudio = set.type == C.TRACK_TYPE_AUDIO
            if (probeBaseUrl == null || (preferAudio && bw < probeBandwidth)) {
                probeBaseUrl = base
                probeBandwidth = if (preferAudio) bw else Int.MAX_VALUE
            }
        }
    }

    val firstSegNum = commonFirstSegNum ?: return null
    val lastSegNum = commonLastSegNum ?: return null
    val segDurMs = commonSegDurMs ?: return null
    val base = probeBaseUrl ?: return null

    val maxDvrSegments = POST_LIVE_MAX_DVR_MS / segDurMs
    val totalSegments = lastSegNum + 1L
    val targetFirstSegNum = if (totalSegments <= maxDvrSegments) {
        0L
    } else {
        (totalSegments - maxDvrSegments + (POST_LIVE_DVR_EDGE_MARGIN_MS / segDurMs)).coerceAtMost(firstSegNum)
    }
    if (targetFirstSegNum >= firstSegNum) return null

    val probeUrl = if (base.endsWith("/")) "${base}sq/$targetFirstSegNum" else "$base/sq/$targetFirstSegNum"
    if (!probeSegmentAvailable(probeUrl)) return null

    val mediaTemplate = UrlTemplate.compile("sq/\$Number\$")
    val expandedDurationMs = (lastSegNum - targetFirstSegNum + 1L) * segDurMs
    val expandedPtoMs = targetFirstSegNum * segDurMs

    val expandedSets = period.adaptationSets.map { set ->
        if (set.type != C.TRACK_TYPE_VIDEO && set.type != C.TRACK_TYPE_AUDIO) {
            set
        } else {
            val expandedReps = set.representations.map { rep ->
                val template = buildExpandedSegmentTemplate(
                    initialization = rep.initializationUri,
                    timescale = 1_000L,
                    presentationTimeOffset = expandedPtoMs,
                    startNumber = targetFirstSegNum,
                    endNumber = lastSegNum,
                    duration = segDurMs,
                    mediaTemplate = mediaTemplate,
                )
                Representation.newInstance(
                    rep.revisionId,
                    rep.format,
                    rep.baseUrls,
                    template,
                    rep.inbandEventStreams,
                    rep.essentialProperties,
                    rep.supplementalProperties,
                    null,
                )
            }
            AdaptationSet(
                set.id,
                set.type,
                expandedReps,
                set.accessibilityDescriptors,
                set.essentialProperties,
                set.supplementalProperties,
            )
        }
    }

    val expandedPeriod = Period(
        period.id,
        0L,
        expandedSets,
        period.eventStreams,
        period.assetIdentifier,
    )
    return DashManifest(
        manifest.availabilityStartTimeMs,
        expandedDurationMs,
        manifest.minBufferTimeMs,
        manifest.dynamic,
        manifest.minUpdatePeriodMs,
        manifest.timeShiftBufferDepthMs,
        manifest.suggestedPresentationDelayMs,
        manifest.publishTimeMs,
        manifest.programInformation,
        manifest.utcTiming,
        manifest.serviceDescription,
        listOf(expandedPeriod),
        manifest.locations,
    )
}

/**
 * Media3's Java `SegmentTemplate` constructor omits `@Nullable` on `initialization` despite
 * `DashManifestParser` passing `null` when no `<Initialization>` element exists. Invoke via
 * reflection so self-initializing YouTube `sq/$Number$` segments keep `initializationUri == null`.
 */
private fun buildExpandedSegmentTemplate(
    initialization: RangedUri?,
    timescale: Long,
    presentationTimeOffset: Long,
    startNumber: Long,
    endNumber: Long,
    duration: Long,
    mediaTemplate: UrlTemplate,
): SegmentBase.SegmentTemplate {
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
    return ctor.newInstance(
        initialization,
        timescale,
        presentationTimeOffset,
        startNumber,
        endNumber,
        duration,
        null,
        C.TIME_UNSET,
        null,
        mediaTemplate,
        0L,
        0L,
    )
}

internal fun toLiveDashBaseUrl(rawUrl: String): String? {
    val clean = rawUrl.trim()
    if (clean.isBlank() || (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true))) {
        return null
    }
    val qIndex = clean.indexOf('?')
    if (qIndex < 0) {
        val noHash = clean.substringBefore('#').trimEnd('/')
        return if (noHash.isBlank()) null else "$noHash/"
    }
    val basePath = clean.substring(0, qIndex).trimEnd('/')
    val query = clean.substring(qIndex + 1).substringBefore('#')
    if (basePath.isBlank() || query.isBlank()) return null
    val sb = StringBuilder(clean.length + 16).append(basePath)
    for (part in query.split('&')) {
        if (part.isBlank()) continue
        val eq = part.indexOf('=')
        if (eq <= 0) continue
        val key = part.substring(0, eq)
        if (key == "sq") continue
        val value = part.substring(eq + 1).replace("/", "%2F")
        sb.append('/').append(key).append('/').append(value)
    }
    sb.append('/')
    return sb.toString()
}

internal fun liveDashVideoFormat(stream: VideoStream): Format? {
    val height = streamHeight(stream)
    if (height <= 0) return null
    val width = stream.width.takeIf { it > 0 }
        ?: stream.itagItem?.width?.takeIf { it > 0 }
        ?: ((height * 16) / 9)
    val fps = stream.fps.takeIf { it > 0 } ?: stream.itagItem?.fps?.takeIf { it > 0 } ?: 0
    val bitrate = stream.bitrate.takeIf { it > 0 } ?: stream.itagItem?.bitrate?.takeIf { it > 0 } ?: 0
    val rawCodec = stream.codec?.takeIf { it.isNotBlank() }
        ?: stream.itagItem?.codec?.takeIf { it.isNotBlank() }
    val mediaFormat = stream.format ?: stream.itagItem?.mediaFormat
    val isWebm = mediaFormat == MediaFormat.WEBM ||
        rawCodec?.startsWith("vp", ignoreCase = true) == true
    val containerMime = if (isWebm) MimeTypes.VIDEO_WEBM else MimeTypes.VIDEO_MP4
    val sampleMime = when {
        rawCodec == null -> if (isWebm) MimeTypes.VIDEO_VP9 else MimeTypes.VIDEO_H264
        rawCodec.startsWith("vp9", ignoreCase = true) || rawCodec.startsWith("vp09", ignoreCase = true) -> MimeTypes.VIDEO_VP9
        rawCodec.startsWith("vp8", ignoreCase = true) || rawCodec.startsWith("vp08", ignoreCase = true) -> MimeTypes.VIDEO_VP8
        rawCodec.startsWith("av01", ignoreCase = true) -> MimeTypes.VIDEO_AV1
        rawCodec.startsWith("avc", ignoreCase = true) -> MimeTypes.VIDEO_H264
        rawCodec.startsWith("hev", ignoreCase = true) || rawCodec.startsWith("hvc", ignoreCase = true) -> MimeTypes.VIDEO_H265
        else -> MimeTypes.getVideoMediaMimeType(rawCodec) ?: if (isWebm) MimeTypes.VIDEO_VP9 else MimeTypes.VIDEO_H264
    }
    val id = stream.itagItem?.id?.takeIf { it > 0 }?.toString()
        ?: stream.id.takeIf { it.isNotBlank() }
        ?: "${height}p-$sampleMime"
    return Format.Builder()
        .setId(id)
        .setContainerMimeType(containerMime)
        .setSampleMimeType(sampleMime)
        .apply {
            if (!rawCodec.isNullOrBlank()) setCodecs(rawCodec)
            if (bitrate > 0) {
                setAverageBitrate(bitrate)
                setPeakBitrate(bitrate)
            }
            if (fps > 0) setFrameRate(fps.toFloat())
        }
        .setWidth(width)
        .setHeight(height)
        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
        .setRoleFlags(C.ROLE_FLAG_MAIN)
        .build()
}

/**
 * YouTube's live and post-live DVR `dashManifestUrl` omits >1080p VP9/AV1 representations
 * (e.g. 1440p60 itag 308/400, 2160p60 itag 315/401) from the MPD XML even when
 * `streamingData.adaptiveFormats` provides them. Synthesize missing high-resolution
 * representations using the period's active `sq/$Number$` `SegmentBase`.
 */
internal fun augmentLiveDashVideoRepresentations(
    representations: List<Representation>,
    segmentBase: SegmentBase.MultiSegmentBase,
    extraStreams: List<VideoStream>,
): List<Representation> {
    if (representations.isEmpty() || extraStreams.isEmpty()) return representations
    val firstIndex = representations.first().index ?: return representations
    val firstSegNum = firstIndex.firstSegmentNum
    val firstSegUrl = runCatching { firstIndex.getSegmentUrl(firstSegNum) }.getOrNull()
    if (firstSegUrl != RangedUri("sq/$firstSegNum", 0L, C.LENGTH_UNSET.toLong())) {
        return representations
    }
    val existingIds = representations.mapNotNullTo(HashSet()) { it.format.id }
    val existingHeights = representations.mapNotNullTo(HashSet()) { rep ->
        rep.format.height.takeIf { it > 0 }
    }
    val added = mutableListOf<Representation>()
    val seenExtraKeys = HashSet<String>()
    for (stream in extraStreams) {
        // NewPipe marks live/post-live DASH streams isUrl=false although content is the signed URL.
        if (stream.content.isBlank()) continue
        val baseUrl = toLiveDashBaseUrl(stream.content) ?: continue
        val format = liveDashVideoFormat(stream) ?: continue
        if (format.height in existingHeights) continue
        val id = format.id.orEmpty()
        if (id.isNotBlank() && id in existingIds) continue
        val dedupKey = "$id|${format.height}|${format.sampleMimeType}|${format.frameRate.toInt()}"
        if (!seenExtraKeys.add(dedupKey)) continue
        added += Representation.newInstance(
            Representation.REVISION_ID_DEFAULT,
            format,
            listOf(BaseUrl(baseUrl)),
            segmentBase,
        )
    }
    return if (added.isEmpty()) representations else representations + added
}

/**
 * Live MPD audio URLs carry no `pot` and start returning 403 after ~30s, while adaptiveFormats URLs
 * (already used for synthesized 1440p+ video) keep working; point matching audio itags at those.
 */
internal fun replaceLiveDashAudioBaseUrls(
    representations: List<Representation>,
    segmentBases: Map<String, SegmentBase.MultiSegmentBase>,
    audioStreams: List<AudioStream>,
): List<Representation> {
    if (audioStreams.isEmpty() || segmentBases.isEmpty()) return representations
    return representations.map { rep ->
        val id = rep.format.id ?: return@map rep
        val segBase = segmentBases[id] ?: return@map rep
        val stream = audioStreams.firstOrNull { it.itagItem?.id?.toString() == id && it.content.isNotBlank() }
            ?: return@map rep
        val baseUrl = toLiveDashBaseUrl(stream.content) ?: return@map rep
        Representation.newInstance(rep.revisionId, rep.format, listOf(BaseUrl(baseUrl)), segBase)
    }
}

internal class YouTubeLiveDashManifestParser(
    private val extraVideoStreams: List<VideoStream> = emptyList(),
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val probeSegmentAvailable: ((String) -> Boolean)? = null,
    private val audioStreams: List<AudioStream> = emptyList(),
) : DashManifestParser() {
    @Volatile private var anchoredStartMs: Long? = null
    private var lastVideoSegmentBase: SegmentBase.MultiSegmentBase? = null
    private val audioSegmentBases = HashMap<String, SegmentBase.MultiSegmentBase>()

    override fun buildRepresentation(
        representationInfo: RepresentationInfo,
        label: String?,
        labels: MutableList<Label>,
        extraInbandEventStreamId: String?,
        extraDrmSchemeDatas: ArrayList<DrmInitData.SchemeData>,
        extraInbandEventStreams: ArrayList<Descriptor>,
    ): Representation {
        val segBase = representationInfo.segmentBase
        if (segBase is SegmentBase.MultiSegmentBase &&
            (MimeTypes.isVideo(representationInfo.format.sampleMimeType) ||
                MimeTypes.isVideo(representationInfo.format.containerMimeType))
        ) {
            lastVideoSegmentBase = segBase
        }
        val audioId = representationInfo.format.id
        if (segBase is SegmentBase.MultiSegmentBase && audioId != null && audioStreams.isNotEmpty() &&
            (MimeTypes.isAudio(representationInfo.format.sampleMimeType) ||
                MimeTypes.isAudio(representationInfo.format.containerMimeType))
        ) {
            audioSegmentBases[audioId] = segBase
        }
        return super.buildRepresentation(
            representationInfo,
            label,
            labels,
            extraInbandEventStreamId,
            extraDrmSchemeDatas,
            extraInbandEventStreams,
        )
    }

    override fun buildAdaptationSet(
        id: Long,
        contentType: Int,
        representations: MutableList<Representation>,
        accessibilityDescriptors: MutableList<Descriptor>,
        essentialProperties: MutableList<Descriptor>,
        supplementalProperties: MutableList<Descriptor>,
    ): AdaptationSet {
        val segBase = lastVideoSegmentBase
        if (contentType == C.TRACK_TYPE_VIDEO) {
            lastVideoSegmentBase = null
        }
        val effectiveReps = if (contentType == C.TRACK_TYPE_VIDEO && segBase != null && extraVideoStreams.isNotEmpty()) {
            augmentLiveDashVideoRepresentations(representations, segBase, extraVideoStreams)
        } else if (contentType == C.TRACK_TYPE_AUDIO) {
            replaceLiveDashAudioBaseUrls(representations, audioSegmentBases, audioStreams)
                .also { audioSegmentBases.clear() }
        } else {
            representations
        }
        return super.buildAdaptationSet(
            id,
            contentType,
            effectiveReps,
            accessibilityDescriptors,
            essentialProperties,
            supplementalProperties,
        )
    }

    override fun parse(uri: Uri, inputStream: InputStream): DashManifest {
        lastVideoSegmentBase = null
        audioSegmentBases.clear()
        val parsed = super.parse(uri, inputStream)
        if (!parsed.dynamic) return normalizeStaticDashManifest(parsed, probeSegmentAvailable)
        val (normalized, nextAnchor) = normalizeLiveDashManifest(parsed, clockMs(), anchoredStartMs)
        anchoredStartMs = nextAnchor
        return normalized
    }
}
