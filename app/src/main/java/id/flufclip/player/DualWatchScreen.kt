package id.flufclip.player

import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

private val Tab1Color = CallToActionBlue
private val Tab2Color = MembershipSelectedTint
private val SupportedSubtitleFormats = listOf("vtt", "ttml", "srt")

@Composable
internal fun DualWatchScreen(
    controller: DualTabController,
    primaryPlayer: ExoPlayer,
    secondaryPlayer: ExoPlayer?,
    maxVideoHeight: Int,
    autoplay: Boolean,
    onAutoplayChange: (Boolean) -> Unit,
    onSetMaxVideoHeight: (Int) -> Unit,
    scope: CoroutineScope,
    onPickVideoForSlot: (Int) -> Unit,
    onOpenChannel: (String) -> Unit,
    onOpenLink: (StreamInfo, String) -> Unit,
    onShareVideo: (StreamInfo) -> Unit,
    onCopyVideoLink: (StreamInfo) -> Unit,
    onClipVideo: (StreamInfo, ExoPlayer) -> Unit,
    onRateWatch: (StreamInfo, Int) -> Unit,
    onSaveWatch: (StreamInfo) -> Unit,
    onSubscribeWatch: (StreamInfo, Boolean) -> Unit,
    onNotificationPreference: (String, NotificationPreference) -> Unit,
    onStartDownload: (StreamInfo, Int, Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val model = controller.model

    BackHandler {
        if (model.fullscreenSlot != null) {
            model.updateFullscreenSlot(null)
        } else {
            onClose()
        }
    }

    // Pause both slots if system audio focus is lost by the focused slot, and apply decoder fallback on Slot 2.
    DisposableEffect(primaryPlayer, secondaryPlayer, model.focusedSlot, maxVideoHeight) {
        val primaryListener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS && model.focusedSlot == 1) {
                    secondaryPlayer?.pause()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (model.slot1.info != null) {
                    model.updateSlot(1) { it.copy(error = error.message ?: "Playback failed") }
                }
            }
        }
        val secondaryListener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                PlaybackSessionHost.syncService(context)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                PlaybackSessionHost.syncService(context)
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS && model.focusedSlot == 2) {
                    primaryPlayer.pause()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val sec = secondaryPlayer ?: return
                if (!controller.handlePlayerErrorForFallback(2, error, context, maxVideoHeight, sec)) {
                    model.updateSlot(2) { it.copy(error = error.message ?: "Playback failed") }
                }
            }
        }
        primaryPlayer.addListener(primaryListener)
        secondaryPlayer?.addListener(secondaryListener)
        controller.syncAudio(primaryPlayer, secondaryPlayer)
        onDispose {
            primaryPlayer.removeListener(primaryListener)
            secondaryPlayer?.removeListener(secondaryListener)
        }
    }

    val orderedIds = if (model.swappedDisplay) listOf(2, 1) else listOf(1, 2)

    fun playerFor(slotId: Int): ExoPlayer? = if (slotId == 2) secondaryPlayer else primaryPlayer

    fun loadIntoSlot(slotId: Int, item: StreamInfoItem) {
        controller.focusSlot(slotId, primaryPlayer, PlaybackSessionHost.currentSecondaryPlayer())
        controller.loadIntoSlot(
            slotId = slotId,
            item = item,
            context = context,
            scope = scope,
            maxVideoHeight = maxVideoHeight,
            primary = primaryPlayer,
            secondaryProvider = { PlaybackSessionHost.obtainSecondaryPlayer(context) },
        )
    }

    fun retrySlot(slotId: Int) {
        controller.focusSlot(slotId, primaryPlayer, PlaybackSessionHost.currentSecondaryPlayer())
        val resumeMs = playerFor(slotId)?.currentPosition?.coerceAtLeast(0L) ?: 0L
        controller.retrySlot(
            slotId = slotId,
            context = context,
            scope = scope,
            maxVideoHeight = maxVideoHeight,
            primary = primaryPlayer,
            secondaryProvider = { PlaybackSessionHost.obtainSecondaryPlayer(context) },
            resumeMs = resumeMs,
        )
    }

    @Composable
    fun renderPane(slotId: Int, paneFullscreen: Boolean, wide: Boolean, paneModifier: Modifier) {
        val slot = model.slotOf(slotId)
        val slotPlayer = playerFor(slotId)
        DualWatchPane(
            slot = slot,
            slotPlayer = slotPlayer,
            trackState = controller.trackStateFor(slotId),
            focused = model.focusedSlot == slotId,
            wide = wide,
            paneFullscreen = paneFullscreen,
            maxVideoHeight = maxVideoHeight,
            autoplay = autoplay,
            onAutoplayChange = onAutoplayChange,
            onSetMaxVideoHeight = onSetMaxVideoHeight,
            onFocus = { controller.focusSlot(slotId, primaryPlayer, PlaybackSessionHost.currentSecondaryPlayer()) },
            onToggleMute = { controller.toggleMute(slotId, primaryPlayer, PlaybackSessionHost.currentSecondaryPlayer()) },
            onLockSlot = { locked -> model.setLocked(slotId, locked) },
            onToggleFullscreen = {
                model.updateFullscreenSlot(if (model.fullscreenSlot == slotId) null else slotId)
            },
            onClose = onClose,
            onPickVideo = { onPickVideoForSlot(slotId) },
            onRetry = {
                if (slot.item != null || slot.info != null) retrySlot(slotId) else onPickVideoForSlot(slotId)
            },
            onSelectRelated = { related -> loadIntoSlot(slotId, related) },
            onOpenChannel = onOpenChannel,
            onOpenLink = onOpenLink,
            onShareVideo = onShareVideo,
            onCopyVideoLink = onCopyVideoLink,
            onClipVideo = onClipVideo,
            onRateWatch = onRateWatch,
            onSaveWatch = onSaveWatch,
            onSubscribeWatch = onSubscribeWatch,
            onNotificationPreference = onNotificationPreference,
            onStartDownload = onStartDownload,
            modifier = paneModifier,
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        val wide = isWideWatchLayout(maxWidth, maxHeight)
        val fsSlot = model.fullscreenSlot

        Column(modifier = Modifier.fillMaxSize()) {
            if (fsSlot == null) {
                DualWorkspaceBar(
                    wide = wide,
                    audioPolicy = model.audioPolicy,
                    focusedSlot = model.focusedSlot,
                    onBack = onClose,
                    onSwap = { model.swapSlots() },
                    onToggleAudioPolicy = {
                        val next = if (model.audioPolicy == "focus") "mix" else "focus"
                        controller.setAudioPolicy(next, primaryPlayer, PlaybackSessionHost.currentSecondaryPlayer())
                    },
                )
                HorizontalDivider(thickness = 1.dp, color = Color(0xFF272727))
            }

            if (fsSlot != null) {
                key(fsSlot) {
                    renderPane(
                        slotId = fsSlot,
                        paneFullscreen = true,
                        wide = wide,
                        paneModifier = Modifier.fillMaxSize(),
                    )
                }
            } else if (wide) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    orderedIds.forEachIndexed { index, slotId ->
                        if (index > 0) {
                            VerticalDivider(thickness = 1.dp, color = Color(0xFF272727))
                        }
                        key(slotId) {
                            renderPane(
                                slotId = slotId,
                                paneFullscreen = false,
                                wide = true,
                                paneModifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    orderedIds.forEachIndexed { index, slotId ->
                        if (index > 0) {
                            HorizontalDivider(thickness = 1.5.dp, color = Color(0xFF272727))
                        }
                        key(slotId) {
                            renderPane(
                                slotId = slotId,
                                paneFullscreen = false,
                                wide = false,
                                paneModifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DualWorkspaceBar(
    wide: Boolean,
    audioPolicy: String,
    focusedSlot: Int,
    onBack: () -> Unit,
    onSwap: () -> Unit,
    onToggleAudioPolicy: () -> Unit,
) {
    val focusAccent = slotAccent(focusedSlot)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(Color(0xFF14161B))
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
        }
        WorkspaceChip(
            icon = {
                Icon(
                    imageVector = if (wide) Icons.Default.SwapHoriz else Icons.Default.SwapVert,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(15.dp),
                )
            },
            label = "Swap",
            highlighted = false,
            onClick = onSwap,
        )
        WorkspaceChip(
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    tint = if (audioPolicy == "mix") Tab1Color else TextPrimary,
                    modifier = Modifier.size(15.dp),
                )
            },
            label = if (audioPolicy == "mix") "Mix Audio" else "Focus Audio",
            highlighted = audioPolicy == "mix",
            onClick = onToggleAudioPolicy,
        )
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(focusAccent.copy(alpha = 0.16f))
                .border(1.dp, focusAccent.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(focusAccent))
            Text(
                text = "Fokus: Screen $focusedSlot",
                color = TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun WorkspaceChip(
    icon: (@Composable () -> Unit)?,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (highlighted) Tab1Color.copy(alpha = 0.18f) else Color(0xFF22252D))
            .border(
                width = 1.dp,
                color = if (highlighted) Tab1Color else Color(0xFF343844),
                shape = RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        icon?.invoke()
        Text(
            text = label,
            color = TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun DualWatchPane(
    slot: DualTabSlotState,
    slotPlayer: ExoPlayer?,
    trackState: PlaybackTrackState,
    focused: Boolean,
    wide: Boolean,
    paneFullscreen: Boolean,
    maxVideoHeight: Int,
    autoplay: Boolean,
    onAutoplayChange: (Boolean) -> Unit,
    onSetMaxVideoHeight: (Int) -> Unit,
    onFocus: () -> Unit,
    onToggleMute: () -> Unit,
    onLockSlot: (Boolean) -> Unit,
    onToggleFullscreen: () -> Unit,
    onClose: () -> Unit,
    onPickVideo: () -> Unit,
    onRetry: () -> Unit,
    onSelectRelated: (StreamInfoItem) -> Unit,
    onOpenChannel: (String) -> Unit,
    onOpenLink: (StreamInfo, String) -> Unit,
    onShareVideo: (StreamInfo) -> Unit,
    onCopyVideoLink: (StreamInfo) -> Unit,
    onClipVideo: (StreamInfo, ExoPlayer) -> Unit,
    onRateWatch: (StreamInfo, Int) -> Unit,
    onSaveWatch: (StreamInfo) -> Unit,
    onSubscribeWatch: (StreamInfo, Boolean) -> Unit,
    onNotificationPreference: (String, NotificationPreference) -> Unit,
    onStartDownload: (StreamInfo, Int, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val info = slot.info
    val accent = slotAccent(slot.id)
    val currentOnFocus by rememberUpdatedState(onFocus)

    var showQuality by remember(slot.id) { mutableStateOf(false) }
    var qualityInitialPage by remember(slot.id) { mutableStateOf("menu") }
    var showDownloads by remember(slot.id) { mutableStateOf(false) }
    var activePanel by remember(slot.id, info?.url) { mutableStateOf<String?>(null) }

    BackHandler(enabled = activePanel != null && (focused || paneFullscreen)) {
        activePanel = null
    }

    val isPostLive = info?.streamType == StreamType.POST_LIVE_STREAM ||
        info?.streamType == StreamType.POST_LIVE_AUDIO_STREAM
    val isLive = info?.isOngoingLive() == true
    val comments = info?.let { rememberComments(it.url) }
    val chatState = if (info != null && slotPlayer != null) {
        rememberLiveChat(info.url, isLive, isPostLive, slotPlayer)
    } else null
    val recommendations = if (info != null) {
        rememberWatchRecommendations(info, YouTubeAuth.sessionRevision)
    } else emptyList()
    val related = remember(recommendations, info?.url) {
        recommendations
            .filter { it.url != info?.url && !it.isShortFormContent }
            .distinctBy { it.url }
    }

    if (info != null) {
        LaunchedEffect(info.url, YouTubeAuth.sessionRevision) {
            val revision = YouTubeAuth.sessionRevision
            if (!YouTubeAuth.isLoggedIn) return@LaunchedEffect
            val videoId = info.id.ifBlank { videoKey(info.url) }
            val channelId = Regex("/channel/(UC[\\w-]{22})").find(info.uploaderUrl.orEmpty())?.groupValues?.get(1)
            val generation = Engagement.generation(videoId, channelId)
            val snapshot = try { EngagementSource.fetch(videoId, revision) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { null }
            if (snapshot != null) Engagement.refresh(videoId, snapshot, revision, generation, channelId)
            val saveGeneration = Engagement.generation(videoId, channelId).save
            val choices = try { AccountLibrary.choices(videoId) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { null }
            if (choices != null && revision == YouTubeAuth.sessionRevision) {
                Engagement.refresh(
                    videoId,
                    EngagementSnapshot(saved = choices.any { it.selected }),
                    revision,
                    EngagementGeneration(save = saveGeneration),
                    channelId,
                )
            }
        }
    }

    val engagement = info?.let { streamInfo ->
        val key = videoKey(streamInfo.url)
        val channelId = Regex("/channel/(UC[\\w-]{22})").find(streamInfo.uploaderUrl.orEmpty())?.groupValues?.get(1)
        val ratingState = Engagement.rating(key)
        val subscriptionState = channelId?.let { Engagement.subscription(it) }
        WatchEngagement(
            rating = ratingState.value ?: 0,
            saved = Engagement.saved(key).saved == true,
            subscribed = subscriptionState?.subscribed == true,
            onLike = { onFocus(); onRateWatch(streamInfo, 1) },
            onDislike = { onFocus(); onRateWatch(streamInfo, -1) },
            onSave = { onFocus(); onSaveWatch(streamInfo) },
            onSubscribe = { onFocus(); onSubscribeWatch(streamInfo, true) },
            onUnsubscribe = { onFocus(); onSubscribeWatch(streamInfo, false) },
            likeDelta = ratingState.likeDelta,
            ratingUncertain = ratingState.uncertain,
            subscriptionUncertain = subscriptionState?.uncertain == true,
            notificationPreference = subscriptionState?.notificationPreference ?: NotificationPreference.PERSONALIZED,
            onNotificationPreference = { pref -> channelId?.let { onNotificationPreference(it, pref) } },
        )
    }

    val handlePaneLink: (String) -> Unit = { url ->
        val currentInfo = info
        val seekSec = if (currentInfo != null) timestampSeconds(url, currentInfo.id) else null
        if (seekSec != null && slotPlayer != null) {
            onFocus()
            slotPlayer.seekTo(seekSec * 1000L)
            slotPlayer.play()
        } else if (currentInfo != null) {
            onOpenLink(currentInfo, url)
        }
    }

    @Composable
    fun PaneSubPanel(panelKind: String, panelModifier: Modifier) {
        if (info == null || slotPlayer == null || comments == null || chatState == null || engagement == null) return
        val dismissPanel = { activePanel = null }
        val guardedModifier = panelModifier.pointerInput(Unit) { }
        when (panelKind) {
            "chapters" -> if (info.streamSegments.isNotEmpty()) {
                ChaptersPanel(
                    info = info,
                    positionMs = { slotPlayer.currentPosition },
                    draggable = false,
                    onDismiss = dismissPanel,
                    onSeek = { slotPlayer.seekTo(it * 1000L); slotPlayer.play() },
                    modifier = guardedModifier,
                    showHandle = false,
                )
            }
            "description" -> DescriptionPanel(
                info = info,
                draggable = false,
                onDismiss = dismissPanel,
                onLink = handlePaneLink,
                onSeek = { slotPlayer.seekTo(it * 1000L); slotPlayer.play() },
                onChannel = { onOpenChannel(info.uploaderUrl.orEmpty()) },
                modifier = guardedModifier,
                showHandle = false,
                onChapters = if (info.streamSegments.isNotEmpty()) { { activePanel = "chapters" } } else null,
            )
            "comments" -> CommentsPanel(
                state = comments,
                info = info,
                draggable = false,
                onDismiss = dismissPanel,
                onLink = handlePaneLink,
                onChannel = onOpenChannel,
                modifier = guardedModifier,
                showCount = true,
                showHandle = false,
            )
            "chat" -> LiveChatPanel(
                state = chatState,
                draggable = false,
                onDismiss = dismissPanel,
                modifier = guardedModifier,
                watchingCount = if (isLive) info.viewCount else 0L,
                subscribed = engagement.subscribed,
                onSubscribe = engagement.onSubscribe,
            )
        }
    }

    @Composable
    fun PlayerViewport(vpModifier: Modifier) {
        val hasMedia = slot.info != null || slot.item != null
        Box(
            modifier = vpModifier
                .background(Color.Black)
                .then(
                    if (!paneFullscreen && focused) {
                        Modifier.border(width = 1.5.dp, color = accent)
                    } else Modifier
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(slot.id) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.changes.any { it.pressed && !it.previousPressed }) {
                                    currentOnFocus()
                                }
                            }
                        }
                    },
            ) {
                if (hasMedia && slotPlayer != null) {
                    var playing by remember(slotPlayer) { mutableStateOf(slotPlayer.isPlaying) }
                    var buffering by remember(slotPlayer) { mutableStateOf(slotPlayer.playbackState == Player.STATE_BUFFERING) }
                    val currentAutoplay by rememberUpdatedState(autoplay)
                    val currentNext by rememberUpdatedState(related.firstOrNull())
                    val currentIsLive by rememberUpdatedState(isLive)
                    val currentLoading by rememberUpdatedState(slot.loading)

                    DisposableEffect(slotPlayer) {
                        val listener = object : Player.Listener {
                            override fun onIsPlayingChanged(isPlaying: Boolean) {
                                playing = isPlaying
                            }

                            override fun onPlaybackStateChanged(playbackState: Int) {
                                buffering = playbackState == Player.STATE_BUFFERING
                                if (playbackState == Player.STATE_ENDED &&
                                    currentAutoplay &&
                                    !currentIsLive &&
                                    !currentLoading
                                ) {
                                    currentNext?.let(onSelectRelated)
                                }
                            }
                        }
                        slotPlayer.addListener(listener)
                        playing = slotPlayer.isPlaying
                        buffering = slotPlayer.playbackState == Player.STATE_BUFFERING
                        onDispose { slotPlayer.removeListener(listener) }
                    }

                    AndroidView(
                        factory = { ctx ->
                            LayoutInflater.from(ctx).inflate(R.layout.floating_player, null) as PlayerView
                        },
                        update = { view ->
                            view.useController = false
                            if (view.player !== slotPlayer) view.player = slotPlayer
                        },
                        onRelease = { view ->
                            view.player = null
                        },
                        modifier = Modifier.fillMaxSize(),
                    )

                    if (slot.locked) {
                        var showUnlock by remember { mutableStateOf(true) }
                        LaunchedEffect(showUnlock) {
                            if (showUnlock) {
                                delay(3000)
                                showUnlock = false
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable { showUnlock = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (showUnlock) {
                                TextButton(
                                    onClick = { onLockSlot(false) },
                                    modifier = Modifier.heightIn(min = 44.dp),
                                    colors = ButtonDefaults.textButtonColors(
                                        containerColor = Color.Black.copy(alpha = 0.75f),
                                        contentColor = Color.White,
                                    ),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text("Screen locked · Tap to unlock")
                                    }
                                }
                            }
                        }
                    } else {
                        val hasSubtitles = info?.subtitles?.any {
                            it.isUrl && it.format?.suffix?.lowercase() in SupportedSubtitleFormats
                        } == true
                        val hasChat = isLive || (chatState?.hasChat == true)
                        val fullscreenActions = if (!paneFullscreen || info == null || engagement == null) null else {
                            FullscreenActions(
                                rating = engagement.rating,
                                saved = engagement.saved,
                                onLike = engagement.onLike,
                                onDislike = engagement.onDislike,
                                onComments = { activePanel = "comments" },
                                onSave = engagement.onSave,
                                onShare = { onShareVideo(info) },
                                onDownload = { showDownloads = true },
                                onCopyLink = { onCopyVideoLink(info) },
                                onOpenInYouTube = {
                                    val key = info.id.ifBlank { videoKey(info.url) }
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$key")),
                                        )
                                    }
                                },
                            )
                        }
                        PlayerControlsOverlay(
                            player = slotPlayer,
                            playing = playing,
                            buffering = buffering,
                            fullscreen = paneFullscreen,
                            title = info?.name ?: slot.item?.name.orEmpty(),
                            isLive = isLive,
                            autoplay = autoplay,
                            hasSubtitles = hasSubtitles,
                            subtitlesEnabled = trackState.selectedSubtitle != null,
                            previewFrames = info?.previewFrames.orEmpty(),
                            segments = info?.streamSegments.orEmpty(),
                            onBack = {
                                if (paneFullscreen) onToggleFullscreen() else onClose()
                            },
                            onSettings = {
                                onFocus()
                                if (info != null) {
                                    qualityInitialPage = "menu"
                                    showQuality = true
                                }
                            },
                            onAutoplay = {
                                onFocus()
                                onAutoplayChange(!autoplay)
                            },
                            onSubtitles = {
                                onFocus()
                                if (info != null) {
                                    val subtitle = if (trackState.selectedSubtitle != null) null
                                    else trackState.lastSubtitle ?: info.subtitles.firstOrNull {
                                        it.isUrl && it.format?.suffix?.lowercase() in SupportedSubtitleFormats
                                    }
                                    trackState.changeSubtitle(slotPlayer, context, maxVideoHeight, info, subtitle)
                                }
                            },
                            onFullscreen = {
                                onFocus()
                                onToggleFullscreen()
                            },
                            onPrevious = null,
                            onNext = related.firstOrNull()?.let { next -> { onSelectRelated(next) } },
                            hasChat = hasChat,
                            showChatOverlay = activePanel == "chat",
                            onToggleChatOverlay = if (paneFullscreen && hasChat) {
                                { activePanel = if (activePanel == "chat") null else "chat" }
                            } else null,
                            channelName = info?.uploaderName,
                            moreVideos = if (paneFullscreen) related.take(12) else emptyList(),
                            onMoreVideo = if (paneFullscreen) { item -> onSelectRelated(item) } else null,
                            onCast = null,
                            actions = fullscreenActions,
                            onChapters = if (info != null && info.streamSegments.isNotEmpty()) {
                                {
                                    onFocus()
                                    activePanel = "chapters"
                                }
                            } else null,
                            onRetryPlayback = {
                                onFocus()
                                onRetry()
                            },
                        )
                    }
                } else if (!hasMedia) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(onClick = onPickVideo)
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "Screen ${slot.id} masih kosong",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = onPickVideo,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = Color(0xFF06131C),
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        ) {
                            Text("Pilih Video", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (slot.loading) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = accent,
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.5.dp,
                        )
                    }
                }

                if (slot.error != null && !slot.loading) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.8f))
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = slot.error,
                            color = ErrorText,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Coba lagi",
                            color = CallToActionBlue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable(onClick = onRetry),
                        )
                    }
                }
            }

            // Screen badge + Quick Mute pill outside Initial focus wrapper to avoid focus/toggle race.
            if (!slot.locked) {
                val pillAlignment = if (paneFullscreen) Alignment.TopEnd else Alignment.TopStart
                val pillPadding = when {
                    paneFullscreen -> PaddingValues(top = 56.dp, end = 12.dp)
                    hasMedia && slotPlayer != null -> PaddingValues(start = 46.dp, top = 7.dp)
                    else -> PaddingValues(start = 10.dp, top = 8.dp)
                }
                Row(
                    modifier = Modifier
                        .align(pillAlignment)
                        .padding(pillPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = "SCREEN ${slot.id}",
                        color = Color(0xFF06131C),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(accent.copy(alpha = 0.92f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    if (hasMedia && slotPlayer != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (slot.muted) Accent.copy(alpha = 0.6f)
                                    else Color.Black.copy(alpha = 0.6f),
                                )
                                .clickable(onClick = onToggleMute)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = if (slot.muted) Icons.AutoMirrored.Filled.VolumeOff
                                else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (slot.muted) "Unmute Screen ${slot.id}" else "Mute Screen ${slot.id}",
                                tint = Color.White,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = if (slot.muted) "Mute" else "Audio",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }

    BoxWithConstraints(modifier = modifier.background(Background)) {
        val paneMaxWidth = maxWidth
        val paneMaxHeight = maxHeight
        val fsPanel = activePanel?.takeIf {
            paneFullscreen && (it != "chapters" || info?.streamSegments?.isNotEmpty() == true)
        }
        if (paneFullscreen) {
            if (fsPanel != null && paneMaxWidth >= 560.dp) {
                val panelWidth = minOf(320.dp, (paneMaxWidth * 0.42f).coerceAtLeast(240.dp))
                Row(Modifier.fillMaxSize()) {
                    PlayerViewport(Modifier.weight(1f).fillMaxHeight())
                    VerticalDivider(thickness = 1.dp, color = Color(0xFF272727))
                    PaneSubPanel(fsPanel, Modifier.width(panelWidth).fillMaxHeight())
                }
            } else if (fsPanel != null) {
                Column(Modifier.fillMaxSize()) {
                    PlayerViewport(Modifier.fillMaxWidth().aspectRatio(16f / 9f).heightIn(max = paneMaxHeight * 0.45f))
                    PaneSubPanel(fsPanel, Modifier.fillMaxWidth().weight(1f))
                }
            } else {
                PlayerViewport(Modifier.fillMaxSize())
            }
        } else {
            val vpModifier = if (wide) {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .heightIn(max = (paneMaxHeight * 0.72f).coerceAtLeast(140.dp))
            } else {
                val playerHeight = (paneMaxHeight * 0.44f)
                    .coerceIn(156.dp, 180.dp)
                    .coerceAtMost((paneMaxHeight * 0.65f).coerceAtLeast(120.dp))
                Modifier.fillMaxWidth().height(playerHeight)
            }

            Column(Modifier.fillMaxSize()) {
                PlayerViewport(vpModifier)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(slot.id) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.changes.any { it.pressed && !it.previousPressed }) {
                                        currentOnFocus()
                                    }
                                }
                            }
                        },
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        if (info != null && slotPlayer != null && comments != null && chatState != null && engagement != null) {
                            item(key = "details_${info.url}") {
                                VideoDetails(
                                    info = info,
                                    comments = comments,
                                    chatState = chatState,
                                    error = slot.error,
                                    onDownload = { onFocus(); showDownloads = true },
                                    onChannel = { onOpenChannel(info.uploaderUrl.orEmpty()) },
                                    onComments = { onFocus(); activePanel = "comments" },
                                    onDescription = { onFocus(); activePanel = "description" },
                                    onShare = { onShareVideo(info) },
                                    onRemix = {},
                                    onClip = { onClipVideo(info, slotPlayer) },
                                    onCopy = { onCopyVideoLink(info) },
                                    onChat = { onFocus(); activePanel = "chat" },
                                    isLive = isLive,
                                    engagement = engagement,
                                    onChapters = if (info.streamSegments.isNotEmpty()) {
                                        { onFocus(); activePanel = "chapters" }
                                    } else null,
                                    wide = false,
                                    chatOpen = activePanel == "chat",
                                )
                            }
                            item(key = "dual_actions_${slot.id}") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Ganti Video Screen ${slot.id}",
                                        color = TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Surface)
                                            .border(1.dp, accent.copy(alpha = 0.5f), CircleShape)
                                            .clickable {
                                                onFocus()
                                                onPickVideo()
                                            }
                                            .padding(horizontal = 14.dp, vertical = 7.dp),
                                    )
                                }
                            }
                            if (related.isNotEmpty()) {
                                item(key = "upnext_hdr_${slot.id}") {
                                    Text(
                                        text = "Up Next untuk Screen ${slot.id}",
                                        color = TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    )
                                }
                                items(related, key = { "${slot.id}:${it.url}" }) { item ->
                                    VideoCard(
                                        item = item,
                                        resolveAvatar = false,
                                        roundedThumbnail = true,
                                        bottomPadding = 12.dp,
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        onChannel = onOpenChannel,
                                    ) {
                                        onSelectRelated(item)
                                    }
                                }
                            }
                        } else {
                            item(key = "empty_info_${slot.id}") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = slot.item?.name ?: "Belum ada video di Screen ${slot.id}",
                                        color = TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val uploader = slot.item?.uploaderName
                                    if (!uploader.isNullOrBlank()) {
                                        Text(
                                            text = uploader,
                                            color = TextSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = if (slot.item != null) "Ganti Video Screen ${slot.id}" else "Pilih Video Screen ${slot.id}",
                                        color = TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Surface)
                                            .border(1.dp, accent.copy(alpha = 0.5f), CircleShape)
                                            .clickable {
                                                onFocus()
                                                onPickVideo()
                                            }
                                            .padding(horizontal = 14.dp, vertical = 7.dp),
                                    )
                                }
                            }
                        }
                    }

                    activePanel?.let { panelKind ->
                        if (panelKind != "chapters" || info?.streamSegments?.isNotEmpty() == true) {
                            PaneSubPanel(panelKind, Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }

    if (showQuality && info != null && slotPlayer != null) {
        QualityDialog(
            info = info,
            selected = trackState.quality,
            selectedAudio = trackState.selectedAudio,
            selectedSubtitle = trackState.selectedSubtitle,
            autoplay = autoplay,
            maxHeight = maxVideoHeight,
            player = slotPlayer,
            initialPage = qualityInitialPage,
            fullscreen = paneFullscreen,
            qualityMode = trackState.qualityMode,
            useManifestAudio = trackState.usesAdaptiveAudio(info),
            onAudioPreference = { trackState.changePreferredAudio(slotPlayer, context, maxVideoHeight, info, it) },
            onSelectManifestAudio = { group, indices ->
                trackState.selectManifestAudio(slotPlayer, info, group, indices)
                showQuality = false
            },
            onSelectEmbedded = { metadata ->
                trackState.selectEmbeddedAudio(slotPlayer, context, maxVideoHeight, info, metadata)
                showQuality = false
            },
            onQualityMode = { trackState.qualityMode = it },
            onLock = {
                onLockSlot(true)
                showQuality = false
            },
            onMaxHeight = { height ->
                onSetMaxVideoHeight(height)
                if (trackState.quality == null && trackState.qualityMode == "auto") {
                    slotPlayer.trackSelectionParameters = slotPlayer.trackSelectionParameters.buildUpon()
                        .setMaxVideoSize(Int.MAX_VALUE, height)
                        .build()
                }
            },
            onAutoplay = onAutoplayChange,
            onSubtitle = { subtitle ->
                trackState.changeSubtitle(slotPlayer, context, maxVideoHeight, info, subtitle)
            },
            onDismiss = { showQuality = false },
            onSelect = { stream ->
                trackState.selectStreamQuality(slotPlayer, context, maxVideoHeight, info, stream)
                showQuality = false
            },
            onSelectAudio = { audio ->
                trackState.selectAudio(slotPlayer, context, maxVideoHeight, info, audio)
                showQuality = false
            },
            forceBottomSheet = true,
        )
    }

    if (showDownloads && info != null) {
        DownloadDialog(
            info = info,
            onDismiss = { showDownloads = false },
        ) { height, audio ->
            showDownloads = false
            onStartDownload(info, height, audio)
        }
    }
}

private fun slotAccent(slotId: Int): Color = if (slotId == 2) Tab2Color else Tab1Color
