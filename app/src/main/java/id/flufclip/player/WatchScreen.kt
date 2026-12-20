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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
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

/** Load the watch feed independently of whichever extractor supplied playback. */
@Composable internal fun rememberWatchRecommendations(info: StreamInfo, revision: Int): List<StreamInfoItem> {
    val id = InnerTubePlayer.videoIdOf(info.url) ?: videoKey(info.url)
    fun itemKey(item: StreamInfoItem) = InnerTubePlayer.videoIdOf(item.url) ?: videoKey(item.url)
    val initial = remember(info) { info.relatedItems.filterIsInstance<StreamInfoItem>().filter { itemKey(it) != id }.distinctBy { itemKey(it) } }
    var recommendations by remember(info, revision) { mutableStateOf(initial) }
    LaunchedEffect(info, revision) {
        try {
            val items = InnerTubePlayer.related(id, 30).filter { itemKey(it) != id }.distinctBy { itemKey(it) }
            if (revision == YouTubeAuth.sessionRevision && items.isNotEmpty()) recommendations = items
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { /* Keep the extractor recommendations if the watch feed is unavailable. */ }
    }
    return recommendations
}

@Composable internal fun WatchScreen(
    showDescription: Boolean, showComments: Boolean, showChat: Boolean, showAsk: Boolean, ask: AskSession?, onAsk: () -> Unit,
    showChapters: Boolean, onChapters: () -> Unit, onClosePanel: () -> Unit, watchAlpha: () -> Float, watchOffset: () -> Float,
    info: StreamInfo, isLive: Boolean, comments: CommentsState, chatState: LiveChatState,
    onComments: () -> Unit, onDescription: () -> Unit, onChat: () -> Unit, onLink: (String) -> Unit, onSeek: (Int) -> Unit,
    onShare: () -> Unit, onRemix: () -> Unit, onClip: () -> Unit, onCopy: () -> Unit, player: ExoPlayer, hidden: Boolean,
    onFullscreen: () -> Unit, recommendations: List<StreamInfoItem>, error: String?, onBack: () -> Unit,
    onSettings: () -> Unit, onDownload: () -> Unit, onChannel: () -> Unit, onOpenChannel: (String) -> Unit,
    onVideo: (StreamInfoItem) -> Unit, engagement: WatchEngagement,
    queue: List<StreamInfoItem> = emptyList(),
    playlistTitle: String? = null,
    playlistId: String? = null,
    queueLoopMode: QueueLoopMode = QueueLoopMode.OFF,
    queueShuffled: Boolean = false,
    onSelectQueueItem: (StreamInfoItem) -> Unit = {},
    onOpenFullPlaylist: (() -> Unit)? = null,
    onPlayNextInQueue: ((StreamInfoItem) -> Unit)? = null,
    onPlayLastInQueue: ((StreamInfoItem) -> Unit)? = null,
    onRemoveQueueItem: (Int) -> Unit = {},
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onToggleQueueLoop: () -> Unit = {},
    onToggleQueueShuffle: () -> Unit = {},
    onClearQueue: () -> Unit = {},
    onSaveQueue: () -> Unit = {},
    onSaveQueueVideo: (StreamInfoItem) -> Unit = {},
    watchAspect: Float = 16f / 9f,
    minimized: Boolean = false,
) {
    if (hidden) {
        return
    }
    val hasPlaylist = queue.isNotEmpty() || !playlistId.isNullOrBlank()
    val isManualQueue = playlistId.isNullOrBlank()
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = watchAlpha()
                translationY = size.height * watchOffset()
            }
            .background(Background)
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        val wide = isWideWatchLayout(maxWidth, maxHeight)
        val effectiveAspect = if (wide) (16f / 9f) else watchAspect
        var showPlaylist by remember(playlistId, queue.isNotEmpty(), wide) {
            mutableStateOf(wide && hasPlaylist && queue.isNotEmpty())
        }
        val otherPanel = when {
            showChapters && info.streamSegments.isNotEmpty() -> "chapters"
            showDescription -> "description"
            showComments -> "comments"
            showChat -> "chat"
            showAsk && ask != null -> "ask"
            else -> null
        }
        val panel = otherPanel ?: if (showPlaylist && hasPlaylist) "playlist" else null
        val dismissActivePanel: () -> Unit = {
            if (otherPanel != null) onClosePanel() else showPlaylist = false
        }
        val togglePlaylistPanel: () -> Unit = {
            if (otherPanel != null) onClosePanel()
            showPlaylist = !showPlaylist
        }
        BackHandler(!minimized && panel != null) { dismissActivePanel() }
        @Composable fun Panel(kind: String, draggable: Boolean, rawModifier: Modifier, showCount: Boolean = true, showHandle: Boolean = true) {
            // Panel digambar di atas daftar video/rincian. Latar saja tidak menghentikan sentuhan, jadi klik pada area kosong panel
            // diteruskan ke kartu video di belakangnya; pointerInput kosong membuat panel menjadi sasaran sentuhan dan menahan peneruskan itu.
            val modifier = rawModifier.pointerInput(Unit) { }
            if (kind == "chapters") ChaptersPanel(info, { player.currentPosition }, draggable, dismissActivePanel, onSeek, modifier, showHandle = showHandle)
            else if (kind == "description") DescriptionPanel(info, draggable, dismissActivePanel, onLink, onSeek, onChannel, modifier, showHandle = showHandle, onChapters = onChapters)
            else if (kind == "ask" && ask != null) AskPanel(ask, draggable, dismissActivePanel, onSeek, modifier)
            else if (kind == "chat") LiveChatPanel(chatState, draggable, dismissActivePanel, modifier, watchingCount = if (isLive) info.viewCount else 0L, subscribed = engagement.subscribed, onSubscribe = engagement.onSubscribe)
            else if (kind == "playlist") PlaylistQueuePanel(
                info = info,
                queue = queue,
                playlistTitle = playlistTitle,
                isManualQueue = isManualQueue,
                queueLoopMode = queueLoopMode,
                queueShuffled = queueShuffled,
                draggable = draggable,
                showHandle = showHandle,
                onDismiss = dismissActivePanel,
                onSelectQueueItem = onSelectQueueItem,
                onOpenFullPlaylist = if (isManualQueue) null else onOpenFullPlaylist,
                onRemoveQueueItem = onRemoveQueueItem,
                onMoveQueueItem = onMoveQueueItem,
                onToggleQueueLoop = onToggleQueueLoop,
                onToggleQueueShuffle = onToggleQueueShuffle,
                onClearQueue = onClearQueue,
                onSaveQueue = onSaveQueue,
                onSaveQueueVideo = onSaveQueueVideo,
                modifier = modifier
            )
            else CommentsPanel(comments, info, draggable, dismissActivePanel, onLink, onOpenChannel, modifier, showCount, showHandle = showHandle)
        }
        val related = recommendations.distinctBy { it.url }
        if (wide) {
            val playerWidth = wideWatchPlayerWidth(maxWidth)
            Row(Modifier.fillMaxSize().padding(end = if (panel == null) 12.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(if (panel == null) 12.dp else 0.dp)) {
                Column(Modifier.width(playerWidth).fillMaxHeight()) {
                    Spacer(Modifier.fillMaxWidth().aspectRatio(effectiveAspect))
                    Column(Modifier.fillMaxWidth().weight(1f).clipToBounds().verticalScroll(rememberScrollState())) {
                        if (hasPlaylist && panel != null && panel != "playlist") {
                            WatchPlaylistQueueBar(
                                info = info,
                                queue = queue,
                                playlistTitle = playlistTitle,
                                isManualQueue = isManualQueue,
                                queueLoopMode = queueLoopMode,
                                expanded = false,
                                onToggle = togglePlaylistPanel,
                                onOpenFullPlaylist = if (isManualQueue) null else onOpenFullPlaylist,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                        VideoDetails(
                            info, comments, chatState, error, onDownload, onChannel, onComments, onDescription, onShare, onRemix, onClip, onCopy, onChat, isLive, engagement,
                            askAvailable = ask != null, onAsk = onAsk, onChapters = onChapters,
                            wide = true, chatOpen = panel == "chat"
                        )
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight().clip(androidx.compose.ui.graphics.RectangleShape).background(Color(0xFF0F0F0F))) {
                    if (panel == null) {
                        Column(Modifier.fillMaxSize()) {
                            if (hasPlaylist) {
                                WatchPlaylistQueueBar(
                                    info = info,
                                    queue = queue,
                                    playlistTitle = playlistTitle,
                                    isManualQueue = isManualQueue,
                                    queueLoopMode = queueLoopMode,
                                    expanded = false,
                                    onToggle = { onClosePanel(); showPlaylist = true },
                                    onOpenFullPlaylist = if (isManualQueue) null else onOpenFullPlaylist,
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)
                                )
                            }
                            LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
                                if (recommendations.isEmpty()) {
                                    item {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(SurfaceElevated)
                                                .padding(horizontal = 16.dp, vertical = 18.dp)
                                        ) {
                                            Text(
                                                "Related videos are unavailable.",
                                                color = TextSecondary,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                }
                                items(related, key = { it.url }) { item ->
                                    val queueable = !item.isShortFormContent && HomeFeed.metaOf(item.url)?.isPlaylist != true
                                    VideoCard(
                                        item = item,
                                        resolveAvatar = false,
                                        roundedThumbnail = true,
                                        bottomPadding = 0.dp,
                                        onChannel = onOpenChannel,
                                        onPlayNextInQueue = if (queueable && onPlayNextInQueue != null) { { onPlayNextInQueue(item) } } else null,
                                        onPlayLastInQueue = if (queueable && onPlayLastInQueue != null) { { onPlayLastInQueue(item) } } else null,
                                    ) { onVideo(item) }
                                }
                            }
                        }
                    } else {
                        Panel(panel, draggable = false, rawModifier = Modifier.fillMaxSize(), showCount = false, showHandle = false)
                    }
                }
            }
        } else {
            val reduceMotion = rememberReduceMotion()
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = if (hasPlaylist) 76.dp else 16.dp)
            ) {
                item { Spacer(Modifier.fillMaxWidth().aspectRatio(effectiveAspect)) }
                item {
                    VideoDetails(
                        info, comments, chatState, error, onDownload, onChannel, onComments, onDescription, onShare, onRemix, onClip, onCopy, onChat, isLive, engagement,
                        askAvailable = ask != null, onAsk = onAsk, onChapters = onChapters,
                        wide = false, chatOpen = panel == "chat"
                    )
                }
                if (recommendations.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceElevated)
                                .padding(horizontal = 16.dp, vertical = 16.dp)
                        ) {
                            Text(
                                "Related videos are unavailable.",
                                color = TextSecondary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
                items(related, key = { it.url }) { item ->
                    val queueable = !item.isShortFormContent && HomeFeed.metaOf(item.url)?.isPlaylist != true
                    VideoCard(
                        item = item,
                        onChannel = onOpenChannel,
                        onPlayNextInQueue = if (queueable && onPlayNextInQueue != null) { { onPlayNextInQueue(item) } } else null,
                        onPlayLastInQueue = if (queueable && onPlayLastInQueue != null) { { onPlayLastInQueue(item) } } else null,
                    ) { onVideo(item) }
                }
            }
            if (hasPlaylist && panel == null) {
                WatchPlaylistQueueBar(
                    info = info,
                    queue = queue,
                    playlistTitle = playlistTitle,
                    isManualQueue = isManualQueue,
                    queueLoopMode = queueLoopMode,
                    expanded = false,
                    opensUpward = true,
                    onToggle = togglePlaylistPanel,
                    onOpenFullPlaylist = if (isManualQueue) null else onOpenFullPlaylist,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            // Like YouTube, the panel slides up from the bottom and covers everything below the player, which keeps playing.
            androidx.compose.animation.AnimatedContent(targetState = panel, modifier = Modifier.fillMaxSize(), label = "watch panel", transitionSpec = {
                if (reduceMotion) {
                    androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                } else {
                    val enter = if (targetState != null) androidx.compose.animation.slideInVertically(tween(250, easing = FastOutSlowInEasing)) { it } else androidx.compose.animation.EnterTransition.None
                    val exit = if (targetState == null) androidx.compose.animation.slideOutVertically(tween(200)) { it } else androidx.compose.animation.fadeOut(tween(120))
                    enter togetherWith exit
                }
            }) { kind ->
                if (kind != null) Column(Modifier.fillMaxSize()) {
                    Spacer(Modifier.fillMaxWidth().aspectRatio(effectiveAspect))
                    Panel(kind, draggable = true, rawModifier = Modifier.fillMaxWidth().weight(1f), showHandle = true)
                }
            }
        }
    }
}

@Composable internal fun WatchPlaylistQueueBar(
    info: StreamInfo,
    queue: List<StreamInfoItem>,
    playlistTitle: String?,
    isManualQueue: Boolean = false,
    queueLoopMode: QueueLoopMode = QueueLoopMode.OFF,
    expanded: Boolean,
    opensUpward: Boolean = false,
    onToggle: () -> Unit,
    onOpenFullPlaylist: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val currentKey = videoKey(info.url)
    val currentIndex = queue.indexOfFirst { videoKey(it.url) == currentKey }
    val nextItem = nextQueueItemForAdvance(queue, currentKey, queueLoopMode) { videoKey(it.url) }
    val titleText = if (isManualQueue) "Queue" else (playlistTitle?.takeIf { it.isNotBlank() } ?: "Playlist")
    val positionText = when {
        currentIndex >= 0 && queue.isNotEmpty() -> "${currentIndex + 1}/${queue.size}"
        queue.isNotEmpty() -> "${queue.size} videos"
        else -> "Loading playlist…"
    }
    val headlineText = when {
        expanded -> titleText
        queueLoopMode == QueueLoopMode.ONE -> "Looping current video"
        nextItem != null -> "Next: ${nextItem.name}"
        queue.isNotEmpty() && currentIndex >= 0 -> if (isManualQueue) "End of queue" else "End of playlist"
        else -> titleText
    }
    Row(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (opensUpward) Color(0xFF1F1F1F) else SurfaceElevated)
            .border(0.5.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
            .clickable(enabled = queue.isNotEmpty(), onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (isManualQueue) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                contentDescription = null,
                tint = TextPrimary,
                modifier = Modifier.size(20.dp)
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.yt_w_save),
                contentDescription = null,
                tint = TextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = headlineText,
                color = TextPrimary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$titleText · $positionText",
                color = TextSecondary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        if (onOpenFullPlaylist != null) {
            Box(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenFullPlaylist),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Playlist",
                    color = TextPrimary,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
        if (queue.isNotEmpty()) {
            val chevron = when {
                opensUpward -> if (expanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp
                else -> if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown
            }
            Icon(
                imageVector = chevron,
                contentDescription = if (expanded) "Collapse queue" else "Expand queue",
                tint = TextPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable internal fun PlaylistQueuePanel(
    info: StreamInfo,
    queue: List<StreamInfoItem>,
    playlistTitle: String?,
    isManualQueue: Boolean = false,
    queueLoopMode: QueueLoopMode = QueueLoopMode.OFF,
    queueShuffled: Boolean = false,
    draggable: Boolean,
    showHandle: Boolean,
    onDismiss: () -> Unit,
    onSelectQueueItem: (StreamInfoItem) -> Unit,
    onOpenFullPlaylist: (() -> Unit)?,
    onRemoveQueueItem: (Int) -> Unit = {},
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onToggleQueueLoop: () -> Unit = {},
    onToggleQueueShuffle: () -> Unit = {},
    onClearQueue: () -> Unit = {},
    onSaveQueue: () -> Unit = {},
    onSaveQueueVideo: (StreamInfoItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val currentKey = videoKey(info.url)
    val currentIndex = queue.indexOfFirst { videoKey(it.url) == currentKey }
    val titleText = if (isManualQueue) "Queue" else (playlistTitle?.takeIf { it.isNotBlank() } ?: "Playlist")
    val positionText = when {
        currentIndex >= 0 && queue.isNotEmpty() -> "${currentIndex + 1}/${queue.size}"
        queue.isNotEmpty() -> "${queue.size} videos"
        else -> null
    }
    val itemKeys = remember(queue) {
        val counts = mutableMapOf<String, Int>()
        queue.map { item ->
            val vk = videoKey(item.url).ifBlank { item.url }
            val occ = counts.getOrDefault(vk, 0)
            counts[vk] = occ + 1
            "$vk#$occ"
        }
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (currentIndex - 1).coerceAtLeast(0))
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val currentKeys = rememberUpdatedState(itemKeys)
    val currentQueueSize = rememberUpdatedState(queue.size)
    val currentOnMove = rememberUpdatedState(onMoveQueueItem)
    val defaultRowHeightPx = with(LocalDensity.current) { 74.dp.toPx() }

    LaunchedEffect(currentIndex) {
        if (currentIndex >= 0 && draggingIndex == null) {
            runCatching { listState.animateScrollToItem((currentIndex - 1).coerceAtLeast(0)) }
        }
    }
    EngagementPanel(
        title = titleText,
        subtitle = positionText,
        draggable = draggable,
        onDismiss = onDismiss,
        modifier = modifier,
        showHandle = showHandle
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val loopActive = queueLoopMode != QueueLoopMode.OFF
            IconButton(
                onClick = onToggleQueueLoop,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (loopActive) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            ) {
                Icon(
                    imageVector = if (queueLoopMode == QueueLoopMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                    contentDescription = when (queueLoopMode) {
                        QueueLoopMode.OFF -> "Loop off"
                        QueueLoopMode.ALL -> "Loop queue"
                        QueueLoopMode.ONE -> "Loop current video"
                    },
                    tint = if (loopActive) TextPrimary else TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onToggleQueueShuffle,
                enabled = queue.size > 1,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (queueShuffled) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            ) {
                Icon(
                    imageVector = Icons.Default.Shuffle,
                    contentDescription = if (queueShuffled) "Shuffle on" else "Shuffle off",
                    tint = if (queueShuffled) TextPrimary else TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            if (!isManualQueue && onOpenFullPlaylist != null) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenFullPlaylist),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Playlist",
                        color = TextPrimary,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Surface)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
            IconButton(
                onClick = onSaveQueue,
                enabled = queue.isNotEmpty(),
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                    contentDescription = "Save queue to playlist",
                    tint = TextPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = onClearQueue,
                enabled = queue.isNotEmpty(),
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Clear queue",
                    tint = TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        HorizontalDivider(color = Color(0xFF272727))
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            state = listState,
            contentPadding = PaddingValues(vertical = 6.dp)
        ) {
            itemsIndexed(queue, key = { idx, _ -> itemKeys[idx] }) { idx, item ->
                val itemKey = itemKeys[idx]
                val isCurrent = videoKey(item.url) == currentKey
                val isDragging = draggingIndex == idx
                var rowMenuOpen by remember(itemKey) { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer { translationY = if (isDragging) dragOffsetY else 0f }
                        .heightIn(min = 56.dp)
                        .background(
                            when {
                                isDragging -> Color(0xFF2A2A2A)
                                isCurrent -> Surface
                                else -> Color.Transparent
                            }
                        )
                        .clickable { onSelectQueueItem(item) }
                        .padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 32.dp, height = 44.dp)
                            .pointerInput(itemKey) {
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        val liveIdx = currentKeys.value.indexOf(itemKey)
                                        if (liveIdx >= 0) {
                                            draggingIndex = liveIdx
                                            dragOffsetY = 0f
                                        }
                                    },
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        var activeIdx = draggingIndex ?: return@detectVerticalDragGestures
                                        dragOffsetY += dragAmount
                                        val rowHeight = listState.layoutInfo.visibleItemsInfo
                                            .firstOrNull { it.index == activeIdx }
                                            ?.size?.toFloat()
                                            ?: defaultRowHeightPx
                                        val threshold = rowHeight * 0.65f
                                        while (dragOffsetY > threshold && activeIdx < currentQueueSize.value - 1) {
                                            currentOnMove.value(activeIdx, activeIdx + 1)
                                            activeIdx += 1
                                            draggingIndex = activeIdx
                                            dragOffsetY -= rowHeight
                                        }
                                        while (dragOffsetY < -threshold && activeIdx > 0) {
                                            currentOnMove.value(activeIdx, activeIdx - 1)
                                            activeIdx -= 1
                                            draggingIndex = activeIdx
                                            dragOffsetY += rowHeight
                                        }
                                    },
                                    onDragEnd = {
                                        draggingIndex = null
                                        dragOffsetY = 0f
                                    },
                                    onDragCancel = {
                                        draggingIndex = null
                                        dragOffsetY = 0f
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DragHandle,
                            contentDescription = "Reorder",
                            tint = if (isDragging) TextPrimary else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(104.dp)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Surface)
                    ) {
                        AsyncImage(
                            model = item.thumbnails.lastOrNull()?.url,
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (isCurrent) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(4.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.72f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Now playing",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        if (item.duration > 0) {
                            DurationBadge(item.duration, Modifier.align(Alignment.BottomEnd))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            color = TextPrimary,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        item.uploaderName?.takeIf { it.isNotBlank() }?.let { uploader ->
                            Text(
                                text = uploader,
                                color = TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 3.dp)
                            )
                        }
                    }
                    Box {
                        IconButton(
                            onClick = { rowMenuOpen = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Queue item options",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        FlufMenu(expanded = rowMenuOpen, onDismissRequest = { rowMenuOpen = false }) {
                            if (!isCurrent && currentIndex >= 0 && idx != currentIndex + 1) {
                                val targetIdx = if (idx < currentIndex) currentIndex else currentIndex + 1
                                DropdownMenuItem(
                                    text = { Text("Play next", color = TextPrimary) },
                                    onClick = { rowMenuOpen = false; onMoveQueueItem(idx, targetIdx) }
                                )
                            }
                            if (idx > 0) {
                                DropdownMenuItem(
                                    text = { Text("Move up", color = TextPrimary) },
                                    onClick = { rowMenuOpen = false; onMoveQueueItem(idx, idx - 1) }
                                )
                            }
                            if (idx < queue.lastIndex) {
                                DropdownMenuItem(
                                    text = { Text("Move down", color = TextPrimary) },
                                    onClick = { rowMenuOpen = false; onMoveQueueItem(idx, idx + 1) }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Save to playlist", color = TextPrimary) },
                                onClick = { rowMenuOpen = false; onSaveQueueVideo(item) }
                            )
                            DropdownMenuItem(
                                text = { Text("Remove from queue", color = TextPrimary) },
                                onClick = { rowMenuOpen = false; onRemoveQueueItem(idx) }
                            )
                        }
                    }
                }
            }
        }
    }
}

