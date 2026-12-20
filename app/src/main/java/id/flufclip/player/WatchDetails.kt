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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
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
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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

@Composable internal fun VideoDetails(info: StreamInfo, comments: CommentsState, chatState: LiveChatState, error: String?, onDownload: () -> Unit, onChannel: () -> Unit, onComments: () -> Unit, onDescription: () -> Unit, onShare: () -> Unit, onRemix: () -> Unit, onClip: () -> Unit, onCopy: () -> Unit, onChat: () -> Unit, isLive: Boolean, engagement: WatchEngagement, downloaded: Boolean = false, askAvailable: Boolean = false, onAsk: () -> Unit = {}, onChapters: (() -> Unit)? = null, wide: Boolean = false, chatOpen: Boolean = false) {
    val isPostLive = info.streamType == org.schabi.newpipe.extractor.stream.StreamType.POST_LIVE_STREAM ||
        info.streamType == org.schabi.newpipe.extractor.stream.StreamType.POST_LIVE_AUDIO_STREAM
    val showReplayChat = !isLive && (chatState.hasChat || (isPostLive && chatState.error == null))
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)) {
        DescriptionTeaser(info, onDescription, likeDelta = engagement.likeDelta)

        // YouTube Compactify: Baris tunggal non-scrollable (Avatar + Subscribe + Join/Member di kiri, Icon Actions + Overflow di kanan)
        val channelAvailable = !info.uploaderUrl.isNullOrBlank()
        val channelAvatar = rememberAvatarUrl(info.uploaderAvatars.lastOrNull()?.url, info.uploaderUrl)
        LaunchedEffect(info.uploaderUrl, downloaded) {
            val url = info.uploaderUrl
            if (!downloaded && !isLive && !url.isNullOrBlank()) VideoRepository.liveFromChannels(listOf(url))
        }
        val channelLive = isLive || VideoRepository.liveUrlOfChannel(info.uploaderUrl) != null
        // Join baru tampil setelah subscribe (atau kalau sudah member); sebelum itu fokus ke tombol Subscribe.
        val showJoin = engagement.hasMembership && (engagement.subscribed || engagement.isMember)
        val downloadContext = LocalContext.current
        val localRevision by SavedDownloads.revision.collectAsState()
        val localCopy = remember(info.url, localRevision) { SavedDownloads.list(downloadContext).firstOrNull { it.video.sourceUrl.isNotBlank() && videoKey(it.video.sourceUrl) == videoKey(info.url) } }
        val isDownloaded = downloaded || localCopy != null
        val activeDownload by DownloadStatus.state.collectAsState()
        val isDownloading = activeDownload.running && activeDownload.video?.sourceUrl?.takeIf { it.isNotBlank() }?.let { videoKey(it) == videoKey(info.url) } == true

        var showMoreSheet by remember { mutableStateOf(false) }
        val handleDownloadClick = {
            if (isDownloading) SavedDownloads.open(downloadContext)
            else if (!downloaded && localCopy != null) SavedDownloads.open(downloadContext, localCopy)
            else onDownload()
        }
        val orderedActions = remember(isLive, askAvailable) {
            buildList {
                add(CompactWatchAction.LIKE)
                add(CompactWatchAction.DISLIKE)
                add(CompactWatchAction.SHARE)
                if (!isLive) add(CompactWatchAction.DOWNLOAD)
                if (askAvailable) add(CompactWatchAction.ASK)
                add(CompactWatchAction.SAVE)
            }
        }
        var overflowActions by remember { mutableStateOf<List<CompactWatchAction>>(emptyList()) }

        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
        ) {
            // Mengikuti compactify_video_action_bar & compact_avatar_subscribe_button:
            // slot 41dp (48dp di layar >=600dp), tinggi sentuh 48dp, avatar 40dp, pill compact 32dp, dan pembatasan lebar kiri dinamis.
            val slotWidth = compactWatchActionSlotWidth(maxWidth)
            val touchHeight = YtStandardTouchTarget
            val avatarSize = YtAvatarSize.COMFORTABLE
            val subscribeEst = if (engagement.subscribed) 58.dp else 94.dp
            val membershipEst = when {
                !showJoin -> 0.dp
                engagement.isMember -> 82.dp
                else -> 58.dp
            }
            val naturalLeft = avatarSize.dp + 6.dp + subscribeEst + membershipEst + 12.dp
            val minRightReserve = slotWidth + if (orderedActions.size > 1) slotWidth else 0.dp
            val leftMaxWidth = (maxWidth - minRightReserve).coerceAtLeast(avatarSize.dp + 6.dp + subscribeEst)
            val effectiveLeft = minOf(naturalLeft, leftMaxWidth)
            val availableRight = (maxWidth - effectiveLeft - slotWidth).coerceAtLeast(0.dp)
            val widthActionCap = if (maxWidth >= 528.dp) orderedActions.size else minOf(4, orderedActions.size)
            val maxVisible = (availableRight / slotWidth).toInt().coerceIn(1, minOf(widthActionCap, orderedActions.size))
            val visibleActions = orderedActions.take(maxVisible)
            val pushedOver = orderedActions.drop(maxVisible)
            SideEffect { overflowActions = pushedOver }

            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = touchHeight),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.widthIn(max = leftMaxWidth),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = avatarSize.dp, height = touchHeight)
                            .clip(CircleShape)
                            .semantics { role = Role.Button; contentDescription = info.uploaderName ?: "Channel" }
                            .clickable(enabled = channelAvailable, onClick = onChannel),
                        contentAlignment = Alignment.Center
                    ) {
                        if (channelLive) {
                            Avatar(
                                channelAvatar,
                                info.uploaderName,
                                avatarSize.intDp - 4,
                                Modifier.border(1.5.dp, Accent, CircleShape).padding(2.dp)
                            )
                            Text(
                                text = "LIVE",
                                color = Color.White,
                                fontSize = 8.sp,
                                lineHeight = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.3.sp,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 7.dp)
                                    .background(LiveBadgeRed, RoundedCornerShape(3.dp))
                                    .border(1.dp, Background, RoundedCornerShape(3.dp))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        } else {
                            Avatar(channelAvatar, info.uploaderName, avatarSize.intDp)
                        }
                    }
                    AnimatedVisibility(
                        visible = showJoin,
                        enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
                        exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut()
                    ) {
                        WatchMembershipPill(
                            isMember = engagement.isMember,
                            label = engagement.membershipLabel,
                            onClick = { engagement.onMembership?.invoke() ?: onChannel() }
                        )
                    }
                    SubscribeButton(
                        subscribed = engagement.subscribed,
                        onSubscribe = engagement.onSubscribe,
                        onUnsubscribe = engagement.onUnsubscribe,
                        uncertain = engagement.subscriptionUncertain,
                        channelName = info.uploaderName,
                        notificationPreference = engagement.notificationPreference,
                        onNotificationPreference = engagement.onNotificationPreference,
                        compact = true
                    )
                }

                Spacer(Modifier.weight(1f))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    visibleActions.forEach { action ->
                        when (action) {
                            CompactWatchAction.LIKE -> AnimatedLikeButton(
                                liked = engagement.rating == 1,
                                onLike = engagement.onLike,
                                slotWidth = slotWidth,
                                slotHeight = touchHeight,
                                iconSize = 21.dp
                            )
                            CompactWatchAction.DISLIKE -> CompactWatchIconButton(
                                icon = R.drawable.yt_w_dislike.takeIf { engagement.rating != -1 } ?: R.drawable.yt_w_dislike_on,
                                contentDescription = if (engagement.rating == -1) "Disliked" else "Dislike",
                                selected = engagement.rating == -1,
                                slotWidth = slotWidth,
                                slotHeight = touchHeight,
                                onClick = engagement.onDislike
                            )
                            CompactWatchAction.SHARE -> CompactWatchIconButton(
                                icon = R.drawable.yt_w_share,
                                contentDescription = "Share",
                                slotWidth = slotWidth,
                                slotHeight = touchHeight,
                                onClick = onShare
                            )
                            CompactWatchAction.DOWNLOAD -> CompactWatchIconButton(
                                icon = if (isDownloaded) R.drawable.yt_watch_downloaded_arrow else R.drawable.yt_w_download,
                                contentDescription = when {
                                    isDownloading -> "Downloading"
                                    isDownloaded -> "Downloaded"
                                    else -> "Download"
                                },
                                selected = isDownloaded || isDownloading,
                                tint = if (isDownloaded || isDownloading) CallToActionBlue else TextPrimary,
                                slotWidth = slotWidth,
                                slotHeight = touchHeight,
                                onClick = handleDownloadClick
                            )
                            CompactWatchAction.ASK -> CompactWatchIconButton(
                                icon = R.drawable.yt_w_spark,
                                contentDescription = "Ask",
                                slotWidth = slotWidth,
                                slotHeight = touchHeight,
                                onClick = onAsk
                            )
                            CompactWatchAction.SAVE -> CompactWatchIconButton(
                                icon = if (engagement.saved) R.drawable.yt_w_save_on else R.drawable.yt_w_save,
                                contentDescription = if (engagement.saved) "Saved" else "Save",
                                selected = engagement.saved,
                                slotWidth = slotWidth,
                                slotHeight = touchHeight,
                                onClick = engagement.onSave
                            )
                        }
                    }
                    IconButton(
                        onClick = { showMoreSheet = true },
                        modifier = Modifier.size(width = slotWidth, height = touchHeight)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreHoriz,
                            contentDescription = "More actions",
                            tint = TextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        if (showMoreSheet) {
            WatchMoreBottomSheet(
                videoUrl = info.url,
                isDownloaded = isDownloaded,
                isDownloading = isDownloading,
                saved = engagement.saved,
                duration = info.duration,
                isLive = isLive,
                overflowActions = overflowActions,
                rating = engagement.rating,
                askAvailable = askAvailable,
                onLike = engagement.onLike,
                onDislike = engagement.onDislike,
                onShare = onShare,
                onAsk = onAsk,
                onDownload = handleDownloadClick,
                onSave = engagement.onSave,
                onCopy = onCopy,
                onClip = onClip,
                onDismiss = { showMoreSheet = false }
            )
        }
        if (isLive) {
            if (!(wide && chatOpen)) {
                Box(Modifier.padding(top = 14.dp)) {
                    LiveChatTeaser(chatState, isLive = true, onClick = onChat, subscribed = engagement.subscribed)
                }
            }
        } else {
            val openComments = { if (comments.error != null && comments.info == null) comments.retry(); onComments() }
            WatchMetadataCarousel(
                comments = comments,
                chapters = info.streamSegments,
                chatState = chatState,
                showReplayChat = showReplayChat,
                thumbnailUrl = info.thumbnails.lastOrNull()?.url,
                onComments = openComments,
                onChapters = { onChapters?.invoke() ?: onDescription() },
                onChat = onChat,
                modifier = Modifier.padding(top = 14.dp)
            )
        }
        error?.let { Text(it, color = ErrorText, modifier = Modifier.padding(top = 8.dp)) }
    }
}

internal enum class CompactWatchAction {
    LIKE, DISLIKE, SHARE, DOWNLOAD, ASK, SAVE
}

@Composable private fun CompactWatchIconButton(
    icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    tint: Color = TextPrimary,
    slotWidth: Dp = YtCompactBarSlotWidth,
    slotHeight: Dp = YtStandardTouchTarget
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(width = slotWidth, height = slotHeight)
            .semantics { this.selected = selected }
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable private fun WatchMembershipPill(
    isMember: Boolean,
    label: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillLabel = if (isMember) {
        val raw = label?.trim().orEmpty()
        when {
            raw.equals("See perks", ignoreCase = true) || raw.equals("View perks", ignoreCase = true) -> "Perks"
            raw.equals("Upgrade", ignoreCase = true) -> "Member"
            raw.isNotBlank() && raw.length <= 10 -> raw
            else -> "Member"
        }
    } else {
        label?.trim()?.takeIf { it.isNotBlank() && it.length <= 10 } ?: "Join"
    }
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .heightIn(min = YtStandardTouchTarget)
            .clip(shape)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = if (isMember) "Channel member, $pillLabel" else pillLabel
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .height(YtCompactPillHeight)
                .clip(shape)
                .background(if (isMember) Surface else TextPrimary)
                .then(
                    if (isMember) Modifier.border(1.dp, MembershipGreen.copy(alpha = 0.55f), shape) else Modifier
                )
                .padding(horizontal = if (isMember) 9.dp else 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isMember) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(MembershipGreen),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = Background,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
            Text(
                text = pillLabel,
                color = if (isMember) MembershipGreen else Background,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun WatchMoreBottomSheet(
    videoUrl: String = "",
    isDownloaded: Boolean,
    isDownloading: Boolean,
    saved: Boolean,
    duration: Long,
    isLive: Boolean,
    overflowActions: List<CompactWatchAction> = emptyList(),
    rating: Int = 0,
    askAvailable: Boolean = false,
    onLike: () -> Unit = {},
    onDislike: () -> Unit = {},
    onShare: () -> Unit = {},
    onAsk: () -> Unit = {},
    onDownload: () -> Unit,
    onSave: () -> Unit,
    onCopy: () -> Unit,
    onClip: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(DragHandleInk)
            )
        }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            if (CompactWatchAction.LIKE in overflowActions) {
                WatchSheetOption(
                    icon = painterResource(if (rating == 1) R.drawable.yt_w_like_on else R.drawable.yt_w_like),
                    label = if (rating == 1) "Liked" else "Like",
                    onClick = { onDismiss(); onLike() }
                )
            }
            if (CompactWatchAction.DISLIKE in overflowActions) {
                WatchSheetOption(
                    icon = painterResource(if (rating == -1) R.drawable.yt_w_dislike_on else R.drawable.yt_w_dislike),
                    label = if (rating == -1) "Disliked" else "Dislike",
                    onClick = { onDismiss(); onDislike() }
                )
            }
            if (CompactWatchAction.SHARE in overflowActions) {
                WatchSheetOption(
                    icon = painterResource(R.drawable.yt_w_share),
                    label = "Share",
                    onClick = { onDismiss(); onShare() }
                )
            }
            if (askAvailable && CompactWatchAction.ASK in overflowActions) {
                WatchSheetOption(
                    icon = painterResource(R.drawable.yt_w_spark),
                    label = "Ask",
                    onClick = { onDismiss(); onAsk() }
                )
            }
            WatchSheetOption(
                icon = painterResource(if (saved) R.drawable.yt_w_save_on else R.drawable.yt_w_save),
                label = if (saved) "Saved to playlist" else "Save",
                onClick = { onDismiss(); onSave() }
            )
            if (!isLive && (CompactWatchAction.DOWNLOAD in overflowActions || isDownloaded || isDownloading)) {
                WatchSheetOption(
                    icon = painterResource(if (isDownloaded) R.drawable.yt_watch_downloaded_arrow else R.drawable.yt_w_download),
                    label = if (isDownloading) "Downloading..." else if (isDownloaded) "Downloaded" else "Download",
                    onClick = { onDismiss(); onDownload() }
                )
            }
            WatchSheetOption(
                icon = painterResource(R.drawable.yt_w_copy),
                label = "Copy link",
                onClick = { onDismiss(); onCopy() }
            )
            WatchSheetOption(
                icon = painterResource(R.drawable.yt_w_clip),
                label = "Copy link at current time",
                onClick = { onDismiss(); onClip() }
            )
            if (videoUrl.isNotBlank()) {
                WatchSheetOption(
                    icon = rememberVectorPainter(Icons.AutoMirrored.Filled.OpenInNew),
                    label = "Open in browser",
                    onClick = {
                        onDismiss()
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(videoUrl))) }
                    }
                )
            }
        }
    }
}

@Composable internal fun WatchSheetOption(
    icon: androidx.compose.ui.graphics.painter.Painter,
    label: String,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            tint = TextPrimary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(20.dp))
        Text(
            text = label,
            color = TextPrimary,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/** Status dan aksi akun di layar tonton: suka/tidak suka, simpan ke "Watch later", berlangganan. Semua perlu login. */
internal class WatchEngagement(
    val rating: Int, val saved: Boolean, val subscribed: Boolean,
    val onLike: () -> Unit, val onDislike: () -> Unit, val onSave: () -> Unit, val onSubscribe: () -> Unit, val onUnsubscribe: () -> Unit,
    val likeDelta: Int = 0, val ratingUncertain: Boolean = false, val subscriptionUncertain: Boolean = false,
    val notificationPreference: NotificationPreference = NotificationPreference.PERSONALIZED,
    val onNotificationPreference: (NotificationPreference) -> Unit = {},
    val hasMembership: Boolean = false,
    val isMember: Boolean = false,
    val membershipLabel: String? = null,
    val onMembership: (() -> Unit)? = null,
)

@Composable internal fun WatchChip(icon: Int, label: String, onClick: () -> Unit, selected: Boolean = false) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(50))
            .semantics(mergeDescendants = true) {
                this.selected = selected
                this.role = Role.Button
            }
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier
                .height(36.dp)
                .raisedWatchAction(selected = selected, interaction = interaction)
                .padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(painterResource(icon), null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(TextPrimary))
            Spacer(Modifier.width(6.dp))
            Text(label, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

/**
 * Tombol Like dengan animasi spring bounce dan particle burst seperti di YouTube (LKE_20250617 / LikeAnimation Lottie):
 * 1. Saat diklik (Like aktif): Jempol sedikit menyusut (0.85x), lalu membal membesar elastis (1.3x) dan kembali ke 1.0x.
 * 2. Meledakkan 5 partikel bintang/sparkle radial keluar di sekitar ikon.
 * 3. Mengubah ikon dari outline menjadi solid putih.
 */
@Composable internal fun AnimatedLikeButton(
    liked: Boolean,
    onLike: () -> Unit,
    modifier: Modifier = Modifier,
    slotWidth: Dp = 44.dp,
    slotHeight: Dp = 44.dp,
    iconSize: Dp = 20.dp
) {
    val reduceMotion = rememberReduceMotion()
    val coroutineScope = rememberCoroutineScope()
    val scale = remember { androidx.compose.animation.core.Animatable(1f) }
    val rotation = remember { androidx.compose.animation.core.Animatable(0f) }
    val burstProgress = remember { androidx.compose.animation.core.Animatable(0f) }

    fun triggerLikeAnimation() {
        if (reduceMotion) return
        coroutineScope.launch {
            launch {
                rotation.animateTo(-8f, androidx.compose.animation.core.tween(60))
                rotation.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 600f))
            }
            launch {
                scale.animateTo(0.85f, androidx.compose.animation.core.tween(60))
                scale.animateTo(1.3f, androidx.compose.animation.core.spring(dampingRatio = 0.4f, stiffness = 800f))
                scale.animateTo(1.0f, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 500f))
            }
            launch {
                burstProgress.snapTo(0f)
                burstProgress.animateTo(1f, androidx.compose.animation.core.tween(350, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            }
        }
    }

    Box(
        modifier = modifier.size(width = slotWidth, height = slotHeight),
        contentAlignment = Alignment.Center
    ) {
        val progress = burstProgress.value
        if (!reduceMotion && progress > 0f && progress < 1f) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = size.width * 0.35f
                val travelDistance = size.width * 0.35f * progress
                val currentRadius = baseRadius + travelDistance
                val particleAlpha = (1f - progress).coerceIn(0f, 1f)
                val particleSize = 3.dp.toPx() * (1f - progress * 0.5f)

                for (i in 0 until 5) {
                    val angleDeg = i * 72f - 90f
                    val angleRad = Math.toRadians(angleDeg.toDouble())
                    val x = center.x + (currentRadius * kotlin.math.cos(angleRad)).toFloat()
                    val y = center.y + (currentRadius * kotlin.math.sin(angleRad)).toFloat()

                    drawCircle(
                        color = Color.White.copy(alpha = particleAlpha),
                        radius = particleSize / 2f,
                        center = Offset(x, y)
                    )
                }
            }
        }

        IconButton(
            onClick = {
                if (!liked) triggerLikeAnimation()
                onLike()
            },
            modifier = Modifier.size(width = slotWidth, height = slotHeight)
        ) {
            Icon(
                painter = painterResource(if (liked) R.drawable.yt_w_like_on else R.drawable.yt_w_like),
                contentDescription = if (liked) "Liked" else "Like",
                tint = TextPrimary,
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                        rotationZ = rotation.value
                    }
            )
        }
    }
}

/** Combined Like | Dislike capsule with >= 44dp touch height around the 36dp visual pill. */
@Composable internal fun LikeDislikePill(likeLabel: String, rating: Int, onLike: () -> Unit, onDislike: () -> Unit, enabled: Boolean = true) {
    val reduceMotion = rememberReduceMotion()
    val animatedLikeScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (rating == 1) 1.25f else 1.0f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f),
        label = "likeBounce"
    )
    val animatedDislikeScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (rating == -1) 1.25f else 1.0f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f),
        label = "dislikeBounce"
    )
    val likeScale = if (reduceMotion) 1f else animatedLikeScale
    val dislikeScale = if (reduceMotion) 1f else animatedDislikeScale

    val ratingInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier.height(44.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .matchParentSize()
                .padding(vertical = 4.dp)
                .raisedWatchAction(selected = rating != 0, interaction = ratingInteraction)
        )
        Row(
            Modifier.height(44.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(topStart = 50.dp, bottomStart = 50.dp))
                    .semantics(mergeDescendants = true) {
                        this.selected = rating == 1
                        this.role = Role.Button
                    }
                    .clickable(enabled = enabled, interactionSource = ratingInteraction, indication = LocalIndication.current, onClick = onLike)
                    .padding(start = 13.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painterResource(if (rating == 1) R.drawable.yt_w_like_on else R.drawable.yt_w_like),
                    "Like",
                    Modifier
                        .size(18.dp)
                        .graphicsLayer(scaleX = likeScale, scaleY = likeScale),
                    colorFilter = ColorFilter.tint(TextPrimary)
                )
                Text(
                    likeLabel,
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = if (rating == 1) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
            Box(
                Modifier
                    .width(1.dp)
                    .height(18.dp)
                    .background(Color.White.copy(alpha = .20f))
            )
            Box(
                Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(topEnd = 50.dp, bottomEnd = 50.dp))
                    .semantics(mergeDescendants = true) {
                        this.selected = rating == -1
                        this.role = Role.Button
                    }
                    .clickable(enabled = enabled, interactionSource = ratingInteraction, indication = LocalIndication.current, onClick = onDislike)
                    .padding(start = 10.dp, end = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painterResource(if (rating == -1) R.drawable.yt_w_dislike_on else R.drawable.yt_w_dislike),
                    "Dislike",
                    Modifier
                        .size(18.dp)
                        .graphicsLayer(scaleX = dislikeScale, scaleY = dislikeScale),
                    colorFilter = ColorFilter.tint(TextPrimary)
                )
            }
        }
    }
}

