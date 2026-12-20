package id.flufclip.player

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.C
import androidx.media3.common.Tracks
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.VideoSize
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.stream.SubtitlesStream
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.BehindLiveWindowException
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.stream.Description
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.VideoStream
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod

internal fun audioTracks(info: StreamInfo): List<AudioStream> = VideoRepository.audios(info)
    .distinctBy(::audioTrackIdentity)

/** BCP 47 tag of [audio]'s track (e.g. "id" for an Indonesian original), as HLS `LANGUAGE` uses it. */
internal fun audioLanguage(audio: AudioStream?): String? = audioLanguageTag(audio)

internal fun audioLabel(audio: AudioStream): String {
    val name = audio.audioTrackName?.takeIf { it.isNotBlank() }
        ?: audio.audioLocale?.getDisplayName(java.util.Locale.ENGLISH)?.takeIf { it.isNotBlank() }
        ?: "Audio default"
    val type = when (audio.audioTrackType) {
        AudioTrackType.ORIGINAL -> "Asli"
        AudioTrackType.DUBBED -> "Dub"
        AudioTrackType.DESCRIPTIVE -> "Audio description"
        AudioTrackType.SECONDARY -> "Additional audio"
        else -> null
    }
    return if (type != null && !name.contains(type, ignoreCase = true)) "$name · $type" else name
}

internal fun embeddedAudioLabel(metadata: AudioTrackMetadata): String {
    val name = metadata.name?.takeIf { it.isNotBlank() }
        ?: metadata.locale?.getDisplayName(java.util.Locale.ENGLISH)?.takeIf { it.isNotBlank() }
        ?: "Audio default"
    val type = when (metadata.type) {
        AudioTrackType.ORIGINAL -> "Asli"
        AudioTrackType.DUBBED -> "Dub"
        AudioTrackType.DESCRIPTIVE -> "Audio description"
        AudioTrackType.SECONDARY -> "Additional audio"
        else -> null
    }
    return if (type != null && !name.contains(type, ignoreCase = true)) "$name · $type" else name
}

private fun qualityStreams(info: StreamInfo, embeddedKey: String?): List<VideoStream> {
    val separate = if (VideoRepository.audios(info).isNotEmpty()) VideoRepository.videos(info) else emptyList()
    val allProgressive = VideoRepository.progressive(info)
    val embedded = VideoRepository.embeddedAudio(info)
    val key = embeddedKey ?: selectEmbeddedAudio(embedded, PlayerSettings.audioPreference, java.util.Locale.getDefault())?.metadata?.id
    val preferredProgressive = if (key == null) allProgressive else allProgressive.filter { VideoRepository.embeddedAudio(info, it)?.id == key }
    return separate + preferredProgressive.ifEmpty { allProgressive }
}

internal fun qualityOptions(info: StreamInfo, embeddedKey: String? = null): List<VideoStream> =
    qualityStreams(info, embeddedKey)
        .sortedWith(
            compareByDescending<VideoStream> { it.height.takeIf { height -> height > 0 } ?: (it.resolution.filter(Char::isDigit).toIntOrNull() ?: 0) }
                .thenByDescending { it.fps }
                .thenByDescending { VideoCodecCapabilities.isHardwarePreferred(it) }
                .thenBy { VideoCodecCapabilities.codecRank(it) }
        )
        .distinctBy { "${it.resolution}-${it.fps}-${it.format?.name}" }

internal data class VideoQuality(val pixels: Int, val fps: Int) {
    fun label(showFps: Boolean = false) = "${pixels}p" + if (fps > 30 || showFps) fps.toString() else ""
}

internal fun videoQuality(width: Int, height: Int, fps: Float): VideoQuality =
    VideoQuality(if (width > 0) minOf(width, height) else height, Math.round(fps).takeIf { it > 0 } ?: 30)

private fun VideoStream.displayQuality(): VideoQuality {
    val w = width.takeIf { it > 0 } ?: itagItem?.width ?: 0
    val h = height.takeIf { it > 0 } ?: itagItem?.height?.takeIf { it > 0 }
        ?: resolution.substringBefore('p').toIntOrNull() ?: 0
    return videoQuality(w, h, (fps.takeIf { it > 0 } ?: itagItem?.fps ?: 0).toFloat())
}

internal data class AdvancedTrack(
    val quality: VideoQuality, val hardware: Boolean, val bitrate: Int,
    val adaptive: Pair<Tracks.Group, Int>? = null, val stream: VideoStream? = null,
)

internal fun advancedChoices(tracks: List<AdvancedTrack>): List<AdvancedTrack> =
    tracks.filter { it.quality.pixels > 0 }.sortedWith(
        compareByDescending<AdvancedTrack> { it.quality.pixels }
            .thenByDescending { it.quality.fps }
            .thenByDescending { it.hardware }
            .thenByDescending { it.adaptive != null }
            .thenBy { it.bitrate.takeIf { rate -> rate > 0 } ?: Int.MAX_VALUE }
    ).distinctBy { it.quality }

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun QualityDialog(info: StreamInfo, selected: VideoStream?, selectedAudio: AudioStream?, selectedSubtitle: SubtitlesStream?, autoplay: Boolean, maxHeight: Int, player: ExoPlayer, initialPage: String, fullscreen: Boolean, qualityMode: String,
    useManifestAudio: Boolean, onAudioPreference: (AudioPreference) -> Unit, onSelectManifestAudio: (Tracks.Group, List<Int>) -> Unit, onSelectEmbedded: (AudioTrackMetadata) -> Unit,
    onQualityMode: (String) -> Unit, onLock: () -> Unit, onMaxHeight: (Int) -> Unit, onAutoplay: (Boolean) -> Unit, onSubtitle: (SubtitlesStream?) -> Unit, onDismiss: () -> Unit, onSelect: (VideoStream?) -> Unit, onSelectAudio: (AudioStream) -> Unit, forceBottomSheet: Boolean = false) {
    val currentEmbedded = VideoRepository.embeddedAudio(info, selected)
    val embeddedChoices = remember(info) { VideoRepository.embeddedAudio(info).distinctBy { it.metadata.id } }
    val options = remember(info, currentEmbedded?.id, PlayerSettings.audioPreference) { qualityOptions(info, currentEmbedded?.id) }
    var playerTracks by remember(player) { mutableStateOf(player.currentTracks) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) { playerTracks = tracks }
        }
        player.addListener(listener)
        playerTracks = player.currentTracks
        onDispose { player.removeListener(listener) }
    }
    val hasAdaptiveManifest = !info.hlsUrl.isNullOrBlank() || !info.dashMpdUrl.isNullOrBlank()
    val adaptiveTracks = if (selected == null && hasAdaptiveManifest) {
        playerTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }.flatMap { group ->
            (0 until group.length).filter { group.isTrackSupported(it) && group.getTrackFormat(it).height > 0 }
                .map { index -> group to index }
        }.sortedWith(
            compareByDescending<Pair<Tracks.Group, Int>> { (group, index) -> group.getTrackFormat(index).height }
                .thenByDescending { (group, index) -> group.getTrackFormat(index).frameRate }
                .thenByDescending { (group, index) -> group.getTrackFormat(index).bitrate }
        )
    } else emptyList()
    val activeFormat = player.videoFormat?.takeIf { it.height > 0 }
        ?: adaptiveTracks.firstOrNull { (group, index) -> group.isTrackSelected(index) }
            ?.let { (group, index) -> group.getTrackFormat(index) }
    val currentQuality = selected?.displayQuality()?.takeIf { it.pixels > 0 }
        ?: activeFormat?.let { videoQuality(it.width, it.height, it.frameRate) }
    val currentLabel = currentQuality?.label() ?: selected?.resolution
    val qualityLabel = if (selected != null || qualityMode == "advanced") currentLabel ?: "Selected"
        else currentLabel?.let { "Auto ($it)" } ?: "Auto"
    val hasSubtitles = remember(info) { info.subtitles.any { it.isUrl && it.format?.suffix?.lowercase() in listOf("vtt", "ttml", "srt") } }
    val captionsLabel = selectedSubtitle?.let { sub ->
        if (sub.isAutoGenerated) "${sub.displayLanguageName} (auto-generated)" else sub.displayLanguageName
    } ?: "Off"
    val tracks = remember(info) { audioTracks(info) }
    val canSelectAudio = remember(info) { VideoRepository.videos(info).isNotEmpty() }
    val manifestAudio = remember(playerTracks, useManifestAudio) { if (useManifestAudio) manifestAudioChoices(manifestAudioFormats(playerTracks)) else emptyList() }
    val hasAudioChoices = manifestAudio.size > 1 || embeddedChoices.size > 1 || tracks.size > 1 && canSelectAudio
    val activeAudioLabel = currentEmbedded?.let(::embeddedAudioLabel) ?: manifestAudio.firstOrNull { it.selected }?.label ?: selectedAudio?.let(::audioLabel) ?: "Default"
    var page by remember(info.url, initialPage) { mutableStateOf(initialPage) }
    var speed by remember { mutableFloatStateOf(player.playbackParameters.speed) }
    var loopVideo by remember(player) { mutableStateOf(player.repeatMode == Player.REPEAT_MODE_ONE) }
    val configuration = LocalConfiguration.current
    val context = LocalContext.current
    val listHeight = (configuration.screenHeightDp - 140).coerceIn(120, 380).dp
    // YouTube ContextualSheetV2 breakpoint (Lavqe.h): min(width, height) > 528dp, plus existing wide watch layouts.
    val useContextualSheet = !forceBottomSheet && (
        minOf(configuration.screenWidthDp, configuration.screenHeightDp) > 528 ||
            configuration.screenWidthDp >= 840 ||
            (configuration.screenWidthDp >= 600 && configuration.screenWidthDp > configuration.screenHeightDp)
        )

    fun parentPage(current: String): String = when (current) {
        "sleep_timer", "data", "doubletap", "audio_preference", "help" -> "more"
        "advanced" -> "quality"
        else -> "menu"
    }

    @Composable
    fun SettingsPageBody(compactTablet: Boolean) {
        when (page) {
            "menu" -> {
                SettingsRow(R.drawable.yt_menu_quality, "Quality", qualityLabel, compact = compactTablet) { page = "quality" }
                SettingsRow(R.drawable.yt_menu_speed, "Playback speed", if (speed == 1f) "1x" else "${speed}x", compact = compactTablet) { page = "speed" }
                if (hasSubtitles) {
                    SettingsRow(
                        if (selectedSubtitle != null) R.drawable.yt_cc_active else R.drawable.yt_cc,
                        "Captions",
                        captionsLabel,
                        compact = compactTablet
                    ) { page = "subtitle" }
                }
                if (hasAudioChoices) {
                    SettingsRow(R.drawable.yt_menu_audio, "Audio track", activeAudioLabel, compact = compactTablet) { page = "audio" }
                }
                SettingsRow(R.drawable.yt_menu_lock, "Lock screen", "", showChevron = false, compact = compactTablet, onClick = onLock)
                SettingsRow(R.drawable.yt_settings, "More", "", compact = compactTablet) { page = "more" }
            }
            "more" -> {
                SettingsSwitchRow(R.drawable.yt_menu_loop, "Loop video", loopVideo, compact = compactTablet) { enabled ->
                    loopVideo = enabled
                    player.repeatMode = if (enabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                }
                SettingsSwitchRow(R.drawable.yt_menu_ambient, "Ambient mode", PlayerSettings.ambientMode, compact = compactTablet) { enabled ->
                    PlayerSettings.updateAmbientMode(enabled)
                }
                SettingsSwitchRow(R.drawable.yt_menu_stable_volume, "Stable volume", PlayerSettings.stableVolume, compact = compactTablet) { enabled ->
                    PlayerSettings.updateStableVolume(enabled)
                }
                SettingsRow(R.drawable.yt_menu_sleep_timer, "Sleep timer", PlayerSettings.sleepTimerLabel(), compact = compactTablet) { page = "sleep_timer" }
                SettingsSwitchRow(R.drawable.yt_menu_audio, "Background play", PlayerSettings.backgroundPlayback, compact = compactTablet) { enabled ->
                    PlayerSettings.updateBackgroundPlayback(enabled)
                }
                SettingsMenuDivider()
                SettingsRow(R.drawable.yt_menu_quality, "Auto quality limit", "${maxHeight}p", compact = compactTablet) { page = "data" }
                SettingsRow(R.drawable.yt_menu_audio, "Preferred audio", PlayerSettings.audioPreference.label, compact = compactTablet) { page = "audio_preference" }
                SettingsRow(R.drawable.yt_menu_speed, "Double-tap to seek", "${PlayerSettings.doubleTapSeconds}s", compact = compactTablet) { page = "doubletap" }
                if (!compactTablet) {
                    SettingsSwitchRow(R.drawable.yt_menu_autoplay, "Autoplay", autoplay, compact = false) { enabled ->
                        onAutoplay(enabled)
                    }
                }
                SettingsMenuDivider()
                SettingsRow(R.drawable.yt_menu_help, "Help & feedback", "", showChevron = false, compact = compactTablet) { page = "help" }
            }
            "sleep_timer" -> {
                val activeLabel = PlayerSettings.sleepTimerLabel()
                PlayerChoiceRow("Off", selected = PlayerSettings.sleepTimerEndMs == 0L) {
                    PlayerSettings.clearSleepTimer()
                    page = "more"
                }
                listOf(10, 15, 20, 30, 45, 60).forEach { minutes ->
                    val label = if (minutes == 60) "1 hour" else "$minutes minutes"
                    PlayerChoiceRow(label, selected = false) {
                        PlayerSettings.setSleepTimerMinutes(minutes)
                        onDismiss()
                    }
                }
                PlayerChoiceRow("End of video", selected = PlayerSettings.sleepTimerEndMs == -1L) {
                    PlayerSettings.setSleepTimerEndOfVideo()
                    onDismiss()
                }
                if (activeLabel != "Off") {
                    Text(
                        "Active timer: $activeLabel",
                        Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            "help" -> {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Playback controls", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("• Double-tap left or right to seek ${PlayerSettings.doubleTapSeconds}s", color = TextSecondary, fontSize = 13.sp)
                    Text("• Long-press right for 2x speed, left to rewind", color = TextSecondary, fontSize = 13.sp)
                    Text("• Drag scrubber up for frame-by-frame seeking", color = TextSecondary, fontSize = 13.sp)
                    Text("• Use Lock screen to prevent accidental taps", color = TextSecondary, fontSize = 13.sp)
                }
            }
            "data" -> listOf(144, 240, 360, 480, 720, 1080, 1440, 2160).forEach { height ->
                PlayerChoiceRow("${height}p", selected = height == maxHeight) { onMaxHeight(height); page = "more" }
            }
            "subtitle" -> {
                PlayerChoiceRow("Off", selected = selectedSubtitle == null) { onSubtitle(null); onDismiss() }
                info.subtitles.filter { it.isUrl && it.format?.suffix?.lowercase() in listOf("vtt", "ttml", "srt") }.forEach { subtitle ->
                    PlayerChoiceRow(subtitle.displayLanguageName, if (subtitle.isAutoGenerated) "Auto-generated" else null, selectedSubtitle == subtitle) { onSubtitle(subtitle); onDismiss() }
                }
            }
            "doubletap" -> PlayerSettings.doubleTapChoices.forEach { seconds ->
                PlayerChoiceRow("$seconds seconds", selected = seconds == PlayerSettings.doubleTapSeconds) { PlayerSettings.updateDoubleTap(seconds); page = "more" }
            }
            "audio_preference" -> {
                AudioPreference.entries.forEach { preference ->
                    PlayerChoiceRow(preference.label, selected = preference == PlayerSettings.audioPreference) { onAudioPreference(preference); page = "more" }
                }
                Text("Applies to playback. If the language is unavailable, the original audio is used when known.",
                    Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            "quality" -> {
                fun choosePreset(mode: String, height: Int) {
                    onQualityMode(mode)
                    if (hasAdaptiveManifest) {
                        onSelect(null)
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                            .clearViewportSizeConstraints()
                            .setMaxVideoSize(Int.MAX_VALUE, height)
                            .build()
                    } else {
                        val target = options.firstOrNull { it.height in 1..height } ?: options.lastOrNull()
                        if (target != null) onSelect(target) else onDismiss()
                    }
                }
                QualityOption("Auto (recommended)", if (hasAdaptiveManifest) "Adjusts to your conditions" else "Selects an available quality", qualityMode == "auto") { choosePreset("auto", maxHeight) }
                QualityOption("Higher picture quality", "Uses more data", qualityMode == "high") { choosePreset("high", Int.MAX_VALUE) }
                QualityOption("Data saver", "Lower picture quality", qualityMode == "data") { choosePreset("data", 480) }
                QualityOption("Advanced", "Choose a specific resolution", false) { page = "advanced" }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = Color.White.copy(alpha = .12f))
                Text("This setting only applies to the current video.", Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            "advanced" -> {
                val choices = remember(playerTracks, selected, options, info) {
                    val adaptive = adaptiveTracks.map { (group, index) ->
                        val format = group.getTrackFormat(index)
                        AdvancedTrack(videoQuality(format.width, format.height, format.frameRate),
                            format.sampleMimeType?.let { VideoCodecCapabilities.hasHardwareDecoder(it) } == true,
                            format.bitrate, adaptive = group to index)
                    }
                    val direct = qualityStreams(info, currentEmbedded?.id).map { stream ->
                        AdvancedTrack(stream.displayQuality(), VideoCodecCapabilities.isHardwarePreferred(stream),
                            stream.bitrate.takeIf { it > 0 } ?: stream.itagItem?.bitrate ?: 0, stream = stream)
                    }
                    advancedChoices(adaptive + direct)
                }
                if (choices.isEmpty()) Text("Custom resolutions are unavailable for this stream.", Modifier.padding(20.dp), color = TextSecondary)
                choices.forEach { choice ->
                    val showFps = choices.count { it.quality.pixels == choice.quality.pixels && it.quality.fps <= 30 } > 1
                    QualityOption(choice.quality.label(showFps), null, qualityMode == "advanced" && choice.quality == currentQuality) {
                        onQualityMode("advanced")
                        if (choice.adaptive != null) {
                            val (group, index) = choice.adaptive
                            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                .clearViewportSizeConstraints()
                                .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
                                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, listOf(index))).build()
                            onDismiss()
                        } else onSelect(choice.stream)
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = Color.White.copy(alpha = .12f))
                Text("This setting only applies to the current video.", Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            "audio" -> {
                if (manifestAudio.size > 1) {
                    manifestAudio.forEach { choice -> PlayerChoiceRow(choice.label, selected = choice.selected) { onSelectManifestAudio(choice.group, choice.indices) } }
                } else if (embeddedChoices.size > 1) {
                    Text("This video carries its audio inside the video format. Selecting a language reloads it at the current quality.",
                        style = MaterialTheme.typography.bodySmall, color = TextSecondary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    embeddedChoices.forEach { track ->
                        PlayerChoiceRow(embeddedAudioLabel(track.metadata), selected = track.metadata.id == currentEmbedded?.id) { onSelectEmbedded(track.metadata) }
                    }
                } else {
                    if (selected?.isVideoOnly != true) Text("Selecting a track uses a video format with separate audio.", style = MaterialTheme.typography.bodySmall, color = TextSecondary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    tracks.forEach { audio -> PlayerChoiceRow(audioLabel(audio), selected = audio == selectedAudio) { onSelectAudio(audio) } }
                }
            }
            "speed" -> listOf(.25f, .5f, .75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { value ->
                PlayerChoiceRow(if (value == 1f) "Normal" else "${value}x", selected = value == speed) { player.setPlaybackSpeed(value); speed = value; onDismiss() }
            }
        }
    }

    if (useContextualSheet) {
        val density = LocalDensity.current
        val screenWidth = configuration.screenWidthDp.dp
        val screenHeight = configuration.screenHeightDp.dp
        val wideTwoCol = isWideWatchLayout(screenWidth, screenHeight)
        val playerWidth = if (fullscreen || !wideTwoCol) screenWidth else wideWatchPlayerWidth(screenWidth)
        // ContextualSheetV2: min 256dp, max 560dp (clamped to crisp tablet popover width ~344dp), 8dp margin from right edge & 8dp below Settings anchor.
        val menuWidth = (playerWidth - 16.dp).coerceIn(256.dp, 344.dp)
        val statusBarDp = with(density) { statusBarPixels(context).toDp() }
        val anchorBottomY = if (fullscreen) 64.dp else statusBarDp + 54.dp
        val popupMaxHeight = (screenHeight - anchorBottomY - 24.dp).coerceIn(180.dp, 460.dp)
        val xOffset = (playerWidth - menuWidth - 8.dp).coerceAtLeast(8.dp)
        val offset = with(density) { IntOffset(xOffset.roundToPx(), anchorBottomY.roundToPx()) }
        BackHandler(page != "menu") { page = parentPage(page) }
        Popup(
            alignment = Alignment.TopStart,
            offset = offset,
            onDismissRequest = onDismiss,
            properties = PopupProperties(focusable = true, dismissOnBackPress = true, dismissOnClickOutside = true)
        ) {
            Column(
                Modifier
                    .width(menuWidth)
                    .shadow(elevation = 16.dp, shape = RoundedCornerShape(12.dp), ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF282828))
                    .padding(vertical = 8.dp)
            ) {
                // Subpages other than primary "menu" and direct "more" card show a compact back header inside the anchored popup.
                if (page != "menu" && page != "more") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .padding(start = 4.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { page = parentPage(page) }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary, modifier = Modifier.size(20.dp))
                        }
                        Text(
                            when (page) {
                                "quality", "advanced" -> "Quality · ${currentLabel ?: "Auto"}"
                                "speed" -> "Playback speed"
                                "audio" -> "Audio track"
                                "audio_preference" -> "Preferred audio"
                                "doubletap" -> "Double-tap to seek"
                                "subtitle" -> "Captions"
                                "sleep_timer" -> "Sleep timer"
                                "data" -> "Auto quality limit"
                                "help" -> "Help & feedback"
                                else -> "Settings"
                            },
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(start = 4.dp)
                        )
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                }
                Column(Modifier.heightIn(max = popupMaxHeight).verticalScroll(rememberScrollState())) {
                    SettingsPageBody(compactTablet = true)
                }
            }
        }
        return
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = 10.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFF717171))
            )
        }
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = if (page == "quality" || page == "advanced" || page == "menu") 20.dp else 4.dp, end = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (page != "menu" && page != "quality" && page != "advanced") IconButton(onClick = { page = parentPage(page) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Text(when (page) {
                    "quality", "advanced" -> "Quality for this video  •  ${currentLabel ?: "Auto"}"
                    "speed" -> "Playback speed"
                    "audio" -> "Audio track"
                    "audio_preference" -> "Preferred audio"
                    "doubletap" -> "Double-tap to seek"
                    "subtitle" -> "Captions"
                    "sleep_timer" -> "Sleep timer"
                    "data" -> "Auto quality limit"
                    "more" -> "More"
                    "help" -> "Help & feedback"
                    else -> "Settings"
                }, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                if (page != "quality" && page != "advanced") IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close") }
            }
            if (page != "quality" && page != "advanced") HorizontalDivider(color = Color.White.copy(alpha = .08f))
            Column(Modifier.heightIn(max = listHeight).verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
                SettingsPageBody(compactTablet = false)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable internal fun QualityOption(label: String, detail: String?, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp).padding(start = 16.dp, end = 16.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(36.dp), contentAlignment = Alignment.CenterStart) {
            if (selected) Icon(Icons.Default.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(label, color = TextPrimary, style = MaterialTheme.typography.bodyLarge)
            if (!detail.isNullOrBlank()) Text(detail, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable internal fun SettingsRow(
    icon: Int,
    label: String,
    value: String,
    showChevron: Boolean = true,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = if (compact) 48.dp else 54.dp)
            .padding(horizontal = if (compact) 16.dp else 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            colorFilter = ColorFilter.tint(TextPrimary)
        )
        Spacer(Modifier.width(if (compact) 14.dp else 16.dp))
        Text(
            label,
            color = TextPrimary,
            fontSize = if (compact) 15.sp else 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (value.isNotEmpty()) {
            Spacer(Modifier.width(12.dp))
            Text(
                value,
                color = TextSecondary,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = if (compact) 165.dp else 140.dp)
            )
        }
        if (showChevron) {
            Image(
                painterResource(R.drawable.yt_chevron_right),
                contentDescription = null,
                modifier = Modifier.padding(start = 2.dp).size(18.dp),
                colorFilter = ColorFilter.tint(TextSecondary)
            )
        }
    }
}

@Composable private fun SettingsSwitchRow(
    icon: Int,
    label: String,
    checked: Boolean,
    compact: Boolean = false,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .heightIn(min = if (compact) 48.dp else 54.dp)
            .padding(horizontal = if (compact) 16.dp else 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            colorFilter = ColorFilter.tint(TextPrimary)
        )
        Spacer(Modifier.width(if (compact) 14.dp else 16.dp))
        Text(
            label,
            color = TextPrimary,
            fontSize = if (compact) 15.sp else 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        YouTubeSettingsSwitch(checked = checked)
    }
}

/** Switch gaya YouTube (`settings_switch_track` 40x24dp & `settings_switch_selector` thumb gelap ber-inset 2dp). */
@Composable private fun YouTubeSettingsSwitch(checked: Boolean) {
    val thumbOffset by animateDpAsState(if (checked) 18.dp else 2.dp, tween(150), label = "ytSwitchThumb")
    Box(
        Modifier
            .size(width = 40.dp, height = 24.dp)
            .clip(CircleShape)
            .background(if (checked) Color(0xFFF1F1F1) else Color(0xFF6B6B6B))
    ) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset(x = thumbOffset)
                .size(20.dp)
                .clip(CircleShape)
                .background(Color(0xFF1F1F1F))
        )
    }
}

/** Divider antar kelompok menu (`bottom_sheet_separator_item`: slot 16dp dengan garis 1dp). */
@Composable private fun SettingsMenuDivider() {
    Box(
        Modifier.fillMaxWidth().height(16.dp).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        HorizontalDivider(thickness = 1.dp, color = Color.White.copy(alpha = 0.12f))
    }
}

