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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import kotlin.math.roundToInt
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.awaitCancellation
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

private data class RegularWatchShortsBackup(
    val info: StreamInfo?,
    val pending: PendingVideo?,
    val positionMs: Long,
    val playbackSpeed: Float,
    val queue: List<StreamInfoItem>,
    val queueLoopMode: QueueLoopMode,
    val queueShuffled: Boolean,
    val queueOriginalOrder: List<StreamInfoItem>?,
    val activePlaylistId: String?,
    val activePlaylistTitle: String?,
    val activePlaylistCount: String?,
    val qualityMode: String,
    val quality: VideoStream?,
    val selectedAudio: AudioStream?,
    val forceDirectPlayback: Boolean,
    val manualAudioOverride: Boolean,
    val attemptedAudioFallback: String?,
    val selectedSubtitle: SubtitlesStream?,
    val lastSubtitle: SubtitlesStream?,
    val liveDashFallbackVideoKey: String?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun App() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val searchHistory = remember { SearchHistoryStore(context.getSharedPreferences("search_history", Context.MODE_PRIVATE)) }
    val searchState = remember { SearchState() }
    val homeCachePrefs = remember(YouTubeAuth.sessionScopeId) { context.getSharedPreferences("home_feed_cache_v2_${YouTubeAuth.sessionScopeId}", Context.MODE_PRIVATE) }
    val relatedCachePrefs = remember(YouTubeAuth.sessionScopeId) { context.getSharedPreferences("home_related_cache_v2_${YouTubeAuth.sessionScopeId}", Context.MODE_PRIVATE) }
    var home by remember(YouTubeAuth.sessionScopeId) { mutableStateOf(HomeFeedCache.read(homeCachePrefs)) }
    val feedState = remember(YouTubeAuth.sessionScopeId) {
        HomeFeedState().apply {
            homeEntries = HomeFeedCache.readEntries(homeCachePrefs)
            restoreCachedChips(HomeFeedCache.readChips(homeCachePrefs))
        }
    }
    var homeRefreshedSinceLaunch by remember(YouTubeAuth.sessionScopeId) { mutableStateOf(false) }
    // The feed stays under the watch page while the player moves, so the mini player lands on the feed it returns to.
    val gridState = rememberLazyGridState()
    // Channel memakai grid yang sama dengan beranda: posisi beranda disimpan saat channel dibuka dan dipulihkan saat kembali.
    var feedScrollBeforeChannel by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val browseEnter = remember { Animatable(1f) }
    var channelLoadJob by remember { mutableStateOf<Job?>(null) }
    var channelEnrichJob by remember { mutableStateOf<Job?>(null) }
    fun cancelChannelJobs() {
        channelLoadJob?.cancel()
        channelLoadJob = null
        channelEnrichJob?.cancel()
        channelEnrichJob = null
    }
    var showLoginDialog by remember { mutableStateOf(false) }
    var addLoginAccount by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }

    if (showLoginDialog) {
        YouTubeLoginDialog(onDismiss = { showLoginDialog = false; addLoginAccount = false }, addAccount = addLoginAccount)
    }
    if (showAccountDialog) {
        YouTubeAccountDialog(
            onDismiss = { showAccountDialog = false },
            onAddAccount = { showAccountDialog = false; addLoginAccount = true; showLoginDialog = true },
            onLogout = {
                YouTubeAuth.logout(context)
                showAccountDialog = false
            }
        )
    }
    LaunchedEffect(searchState.active, searchState.query) {
        val term = searchState.query.trim()
        if (!searchState.active || term.isBlank()) {
            searchState.suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(SEARCH_SUGGESTION_DEBOUNCE_MS)
        try {
            searchState.suggestions = VideoRepository.suggestions(term).distinct().take(SEARCH_SUGGESTION_LIMIT)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            searchState.suggestions = emptyList()
        }
    }
    val browse = remember { BrowseState() }
    var accountPlaylist by remember(YouTubeAuth.sessionRevision) { mutableStateOf<AccountPlaylist?>(null) }
    var savePlaylistVideoId by remember(YouTubeAuth.sessionRevision) { mutableStateOf<String?>(null) }
    var saveQueueVideoIds by remember(YouTubeAuth.sessionRevision) { mutableStateOf<List<String>?>(null) }
    var homeComments by remember(YouTubeAuth.sessionRevision) { mutableStateOf<Pair<StreamInfoItem, StreamInfo>?>(null) }
    var homeCommentsLoading by remember { mutableStateOf(false) }
    savePlaylistVideoId?.let { id -> SavePlaylistDialog(id, onDismiss = { savePlaylistVideoId = null }, onSelectedPlaylists = { Engagement.setPlaylists(id, it) }) }
    saveQueueVideoIds?.let { ids ->
        SaveQueueToPlaylistDialog(
            videoIds = ids,
            onDismiss = { saveQueueVideoIds = null },
            onSaved = { msg -> android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show() }
        )
    }
    var channelDownloadTarget by remember { mutableStateOf<StreamInfo?>(null) }
    var selected by remember { mutableStateOf<StreamInfo?>(null) }
    var pendingVideo by remember { mutableStateOf<PendingVideo?>(null) }
    var openJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var inlineCandidate by remember { mutableStateOf<StreamInfoItem?>(null) }
    var inlineInfo by remember { mutableStateOf<StreamInfo?>(null) }
    var inlineJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var inlineMuted by remember { mutableStateOf(PlayerSettings.inlineStartMuted) }
    var inlineCcEnabled by remember { mutableStateOf(false) }
    val watchPrefs = remember { context.getSharedPreferences("watch_history", Context.MODE_PRIVATE) }
    var watchHistory by remember { mutableStateOf(WatchHistory.read(watchPrefs)) }
    val accountHistorySession = YouTubeAuth.sessionRevision
    val accountHistoryLoggedIn = YouTubeAuth.isLoggedIn
    val accountHistory = remember(accountHistorySession, accountHistoryLoggedIn) { AccountHistoryState(accountHistoryLoggedIn) }
    val hidden = remember { HiddenFeedItems(context.getSharedPreferences("home_recommendations", Context.MODE_PRIVATE)) }
    var showHistory by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var mainTab by remember { mutableStateOf("home") }
    LaunchedEffect(accountHistorySession, accountHistoryLoggedIn, mainTab, showHistory, accountHistory.request) {
        if (!accountHistoryLoggedIn || (mainTab != "you" && !showHistory)) return@LaunchedEffect
        accountHistory.loading = true
        accountHistory.error = null
        try {
            val page = AccountHistory.load()
            if (YouTubeAuth.sessionRevision == accountHistorySession && YouTubeAuth.isLoggedIn) {
                accountHistory.entries = WatchHistory.enrichAccountEntries(page.entries, watchPrefs)
                accountHistory.continuation = page.continuation
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            if (YouTubeAuth.sessionRevision == accountHistorySession) accountHistory.error = "Couldn't load account history. Check your connection or sign in again."
        } finally {
            if (YouTubeAuth.sessionRevision == accountHistorySession) accountHistory.loading = false
        }
    }
    LaunchedEffect(accountHistorySession, accountHistory.request, accountHistory.nextRequest) {
        val token = accountHistory.continuation
        if (accountHistory.nextRequest == 0 || token == null || !accountHistoryLoggedIn || accountHistory.loading) return@LaunchedEffect
        accountHistory.loading = true
        try {
            val page = AccountHistory.load(token)
            if (YouTubeAuth.sessionRevision == accountHistorySession && accountHistory.continuation == token) {
                accountHistory.entries = WatchHistory.enrichAccountEntries(accountHistory.entries + page.entries, watchPrefs)
                accountHistory.continuation = page.continuation?.takeUnless { it == token }
                accountHistory.error = null
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { if (YouTubeAuth.sessionRevision == accountHistorySession) accountHistory.error = "Couldn't load the next page. Try again." }
        finally { if (YouTubeAuth.sessionRevision == accountHistorySession) accountHistory.loading = false }
    }
    // Enrich recent history items with playlist associations from their channels' playlist shelves.
    LaunchedEffect(accountHistory.entries.size, watchHistory.size, home.size) {
        if (accountHistory.entries.isNotEmpty()) {
            val reEnriched = WatchHistory.enrichAccountEntries(accountHistory.entries, watchPrefs)
            if (reEnriched != accountHistory.entries) accountHistory.entries = reEnriched
        }
        val refreshedLocal = WatchHistory.read(watchPrefs)
        if (refreshedLocal != watchHistory) watchHistory = refreshedLocal

        val candidateChannels = (accountHistory.entries.take(12).map { it.video } + watchHistory.take(12))
            .filter { !it.isShort && it.playlistId.isNullOrBlank() && !it.channelUrl.isNullOrBlank() }
            .mapNotNull { HomeFeed.channelIdOf(it.channelUrl) }
            .distinct()
            .take(4)
        if (candidateChannels.isEmpty()) return@LaunchedEffect
        var discoveredAny = false
        for (cid in candidateChannels) {
            if (HomeFeed.discoverChannelPlaylists(cid, watchPrefs)) {
                discoveredAny = true
            }
        }
        if (discoveredAny) {
            watchHistory = WatchHistory.read(watchPrefs)
            if (accountHistory.entries.isNotEmpty()) {
                accountHistory.entries = WatchHistory.enrichAccountEntries(accountHistory.entries, watchPrefs)
            }
        }
    }
    val subs = remember { SubscriptionsState(scope) }
    LaunchedEffect(mainTab, YouTubeAuth.sessionRevision, YouTubeAuth.isLoggedIn) {
        if (mainTab == "subscriptions" && YouTubeAuth.isLoggedIn) subs.onTabOpened()
    }
    val shorts = remember { ShortsFeedState() }
    val shortsResolver = remember(YouTubeAuth.sessionRevision) { ShortsResolver(scope, context) }
    var autoplay by remember { mutableStateOf(watchPrefs.getBoolean("autoplay", true)) }
    var maxVideoHeight by remember { mutableIntStateOf(PlayerSettings.effectiveMaxVideoHeight(context)) }
    var queue by remember { mutableStateOf<List<StreamInfoItem>>(emptyList()) }
    var queueLoopMode by remember { mutableStateOf(QueueLoopMode.OFF) }
    var queueShuffled by remember { mutableStateOf(false) }
    var queueOriginalOrder by remember { mutableStateOf<List<StreamInfoItem>?>(null) }
    var activePlaylistId by remember { mutableStateOf<String?>(null) }
    var activePlaylistTitle by remember { mutableStateOf<String?>(null) }
    var activePlaylistCount by remember { mutableStateOf<String?>(null) }
    var playlistQueueJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun resetQueueModes() {
        queueLoopMode = QueueLoopMode.OFF
        queueShuffled = false
        queueOriginalOrder = null
    }
    var shortsMode by remember { mutableStateOf(false) }
    var minimized by remember { mutableStateOf(false) }
    val miniState = remember { MiniPlayerState(scope) }
    // Keep the same mini-player position when a pending thumbnail becomes the actual video.
    LaunchedEffect(minimized) { if (minimized) miniState.show() }
    var fullscreen by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableStateOf<Float?>(null) }
    val minimizeAnim = remember { Animatable(0f) }
    val minimizeSpring = remember {
        spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 380f,
        )
    }
    fun dragMinimize(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        dragProgress = clamped
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            minimizeAnim.snapTo(clamped)
        }
    }
    fun settleMinimize(toMinimized: Boolean, velocityDpPerSec: Float = 0f, travelDp: Float = 400f) {
        dragProgress = null
        minimized = toMinimized
        val target = if (toMinimized) 1f else 0f
        val initialVelocity = (velocityDpPerSec / travelDp.coerceAtLeast(180f)).coerceIn(-6f, 6f)
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            minimizeAnim.animateTo(target, minimizeSpring, initialVelocity = initialVelocity)
        }
    }
    fun cancelMinimizeDrag() {
        dragProgress = null
        val target = if (minimized) 1f else 0f
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            minimizeAnim.animateTo(target, minimizeSpring)
        }
    }
    LaunchedEffect(fullscreen, minimized) {
        if (dragProgress != null) return@LaunchedEffect
        val target = if (fullscreen) 0f else if (minimized) 1f else 0f
        if (minimizeAnim.isRunning && minimizeAnim.targetValue == target) return@LaunchedEffect
        if (kotlin.math.abs(minimizeAnim.value - target) < 0.001f) {
            if (minimizeAnim.value != target) minimizeAnim.snapTo(target)
            return@LaunchedEffect
        }
        if (fullscreen) {
            minimizeAnim.snapTo(0f)
        } else {
            minimizeAnim.animateTo(target, minimizeSpring)
        }
    }
    val fallbackChips = remember { listOf("All", "Music", "Gaming", "News", "Movies", "Sports", "Live").map { HomeChip(it) } }
    val visibleChips = if (feedState.homeChips.isNotEmpty()) feedState.homeChips else fallbackChips
    val topics = remember { listOf("video terbaru", "musik terbaru", "game terbaru", "sains teknologi terbaru", "film terbaru", "olahraga terbaru") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showDownloads by remember { mutableStateOf(false) }
    var requestedDownload by remember { mutableStateOf<String?>(null) }
    var pendingDownload by remember { mutableStateOf<DownloadChoice?>(null) }
    var pendingNotificationDownload by remember { mutableStateOf<DownloadChoice?>(null) }
    var askedNotificationPermission by remember { mutableStateOf(false) }
    val downloadState by DownloadStatus.state.collectAsState()
    val launchDownload: (DownloadChoice) -> Unit = { choice ->
        if (DownloadStatus.state.value.running || downloadState.running) {
            android.widget.Toast.makeText(context, "A download is already in progress", android.widget.Toast.LENGTH_SHORT).show()
        } else {
            try {
                val intent = Intent(context, DownloadService::class.java)
                    .putExtra("url", choice.url).putExtra("title", choice.video.title).putExtra("video", choice.video.json().toString())
                    .putExtra("height", choice.height).putExtra("audio", choice.audio)
                ContextCompat.startForegroundService(context, intent)
                android.widget.Toast.makeText(context, "Downloading in background", android.widget.Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                val message = "Cannot start download: ${e.message ?: e.javaClass.simpleName}"
                DownloadStatus.state.value = DownloadState(video = choice.video, message = message, phase = DownloadPhase.FAILED)
                android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        val choice = pendingNotificationDownload
        pendingNotificationDownload = null
        if (choice != null) launchDownload(choice)
    }
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val choice = pendingDownload
        pendingDownload = null
        if (granted && choice != null) launchDownload(choice)
        else if (choice != null) android.widget.Toast.makeText(context, "Storage permission is required to save to the Download folder", android.widget.Toast.LENGTH_LONG).show()
    }
    // Status suka/simpan/subscribe dimiliki Engagement dan dipisahkan menurut sesi akun, bukan map lokal per layar.
    val rateVideo: (String, String?, Int) -> Unit = { videoId, uploaderUrl, direction ->
        if (!YouTubeAuth.isLoggedIn) { android.widget.Toast.makeText(context, "Sign in to rate videos", android.widget.Toast.LENGTH_SHORT).show(); showLoginDialog = true }
        else {
            val channelId = Regex("/channel/(UC[\\w-]{22})").find(uploaderUrl.orEmpty())?.groupValues?.get(1)
            val first = Engagement.toggleRating(videoId, direction)
            if (first != null) scope.launch {
                var request: RatingRequest? = first
                try {
                    while (request != null) {
                        val current = request ?: break
                        val result = sendRating(current.videoId, ratingAction(current.target), current.revision)
                        Engagement.completeRating(current, result)
                        val message = result.messageOrNull()
                        if (message != null) {
                            request = null
                            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
                            if (result is MutationResult.Uncertain) scope.reconcileEngagement(videoId, channelId, current.revision)
                            break
                        }
                        request = Engagement.followUpRating(videoId)
                    }
                } finally {
                    // Coroutine dapat dibatalkan saat layar ditutup; jangan biarkan status pending selamanya.
                    request?.let(Engagement::abandonRating)
                }
            }
        }
    }
    val rateWatch: (StreamInfo, Int) -> Unit = { target, direction -> rateVideo(target.id.ifBlank { videoKey(target.url) }, target.uploaderUrl, direction) }
    val saveWatch: (StreamInfo) -> Unit = { target ->
        val key = videoKey(target.url)
        if (!YouTubeAuth.isLoggedIn) { android.widget.Toast.makeText(context, "Sign in to save videos", android.widget.Toast.LENGTH_SHORT).show(); showLoginDialog = true }
        else savePlaylistVideoId = target.id.ifBlank { key }
    }
    val subscribeChannelId: (String, Boolean, String?) -> Unit = { channelId, subscribe, videoIdHint ->
        if (!YouTubeAuth.isLoggedIn) { android.widget.Toast.makeText(context, "Sign in to subscribe", android.widget.Toast.LENGTH_SHORT).show(); showLoginDialog = true }
        else if (channelId.isBlank()) android.widget.Toast.makeText(context, "Unrecognized channel", android.widget.Toast.LENGTH_SHORT).show()
        else {
            val first = Engagement.setSubscription(channelId, subscribe)
            if (first != null) scope.launch {
                var request: SubscriptionRequest? = first
                try {
                    while (request != null) {
                        val current = request ?: break
                        val result = sendSubscription(current.channelId, current.target, current.revision)
                        Engagement.completeSubscription(current, result)
                        val message = result.messageOrNull()
                        if (message != null) {
                            request = null
                            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
                            if (result is MutationResult.Uncertain && videoIdHint != null) scope.reconcileEngagement(videoIdHint, channelId, current.revision)
                            break
                        }
                        request = Engagement.followUpSubscription(channelId)
                    }
                } finally {
                    request?.let(Engagement::abandonSubscription)
                }
            }
        }
    }
    val subscribeWatch: (StreamInfo, Boolean) -> Unit = { target, subscribe ->
        val channelId = Regex("/channel/(UC[\\w-]{22})").find(target.uploaderUrl.orEmpty())?.groupValues?.get(1)
        val videoId = target.id.ifBlank { videoKey(target.url) }
        if (channelId == null) android.widget.Toast.makeText(context, "Unrecognized channel", android.widget.Toast.LENGTH_SHORT).show()
        else subscribeChannelId(channelId, subscribe, videoId)
    }
    val setChannelNotificationPref: (String, NotificationPreference) -> Unit = { channelId, pref ->
        if (!YouTubeAuth.isLoggedIn) {
            android.widget.Toast.makeText(context, "Sign in to change notifications", android.widget.Toast.LENGTH_SHORT).show()
            showLoginDialog = true
        } else if (channelId.isBlank()) {
            android.widget.Toast.makeText(context, "Unrecognized channel", android.widget.Toast.LENGTH_SHORT).show()
        } else {
            val request = Engagement.setNotificationPreference(channelId, pref)
            if (request != null) scope.launch {
                val result = sendNotificationPreference(request.channelId, request.target, request.params, request.revision)
                Engagement.completeNotificationPreference(request, result)
                val message = result.messageOrNull()
                if (message != null) {
                    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val startDownload: (StreamInfo, Int, Boolean) -> Unit = { target, height, audio ->
        if (downloadState.running) {
            android.widget.Toast.makeText(context, "Wait for the current download to finish", android.widget.Toast.LENGTH_SHORT).show()
        } else if (PlayerSettings.downloadWifiOnly && !isOnWifi(context)) {
            android.widget.Toast.makeText(context, "Downloads are set to Wi-Fi only", android.widget.Toast.LENGTH_SHORT).show()
        } else {
            val choice = DownloadChoice(target.url, height, audio, DownloadVideo(target.url, target.name, target.uploaderName.orEmpty(), target.uploaderUrl.orEmpty(), target.thumbnails.lastOrNull()?.url.orEmpty(), target.uploaderAvatars.lastOrNull()?.url.orEmpty(), target.duration.coerceAtLeast(0) * 1000, target.viewCount, target.likeCount, target.uploaderSubscriberCount, target.description?.content.orEmpty()))
            when {
                android.os.Build.VERSION.SDK_INT <= 28 && ContextCompat.checkSelfPermission(context, android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED -> {
                    pendingDownload = choice
                    storagePermission.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
                android.os.Build.VERSION.SDK_INT >= 33 && !askedNotificationPermission && ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED -> {
                    askedNotificationPermission = true
                    pendingNotificationDownload = choice
                    notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
                else -> launchDownload(choice)
            }
        }
    }
    var showQuality by remember { mutableStateOf(false) }
    var qualityInitialPage by remember { mutableStateOf("menu") }
    var playerLocked by remember { mutableStateOf(false) }
    val trackState = remember { PlaybackTrackState() }
    val dualController = remember { DualTabController() }
    var dualWatchOpen by remember { mutableStateOf(false) }
    /** Panel "Bab" terbuka: di halaman tonton sebagai panel bawah, di layar penuh menempel di samping seperti komentar. */
    var chaptersOpen by remember { mutableStateOf(false) }
    val player = remember { PlaybackSessionHost.obtainOnlinePlayer(context.applicationContext) }
    val shortsPreloader = remember(player) { ShortsPreloader(context, player) }
    DisposableEffect(shortsPreloader) { onDispose { shortsPreloader.clear() } }
    val dualSecondary = if (PlayerSettings.dualModeEnabled && !shortsMode && dualController.secondaryAllocated)
        PlaybackSessionHost.currentSecondaryPlayer() else null
    if (dualSecondary != null) {
        LaunchedEffect(player, dualSecondary) {
            balanceDualPlayback(context, dualController, player, dualSecondary)
        }
    }
    DisposableEffect(player, dualSecondary) {
        fun listener(player: ExoPlayer, tag: String) = object : AnalyticsListener {
            override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
                if (dualSecondary != null) android.util.Log.d(tag, "dropped=$droppedFrames elapsedMs=$elapsedMs")
            }
            override fun onPlaybackStateChanged(eventTime: AnalyticsListener.EventTime, state: Int) {
                android.util.Log.d(tag, "state=$state pos=${player.currentPosition} buffer=${player.bufferedPosition} total=${player.totalBufferedDuration} loading=${player.isLoading} live=${player.isCurrentMediaItemLive}")
            }
            override fun onLoadError(eventTime: AnalyticsListener.EventTime,
                loadEventInfo: androidx.media3.exoplayer.source.LoadEventInfo,
                mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData,
                error: java.io.IOException, wasCanceled: Boolean) {
                val status = (error as? androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)?.responseCode
                android.util.Log.w(tag, "loadError id=${loadEventInfo.loadTaskId} type=${mediaLoadData.dataType} track=${mediaLoadData.trackType} cause=${error.javaClass.simpleName} http=$status canceled=$wasCanceled")
                if (status == 403) {
                    val uri = loadEventInfo.uri.toString()
                    val params = listOf("c", "itag", "sq", "expire", "source", "pot").joinToString(" ") { k ->
                        "$k=" + (Regex("(?:[?&/])$k[=/]([^/&?#]+)").find(uri)?.groupValues?.get(1)?.take(24) ?: "-")
                    }
                    android.util.Log.w(tag, "403 host=${loadEventInfo.uri.host} fmt=${mediaLoadData.trackFormat?.id} h=${mediaLoadData.trackFormat?.height} $params")
                }
            }
            override fun onDownstreamFormatChanged(eventTime: AnalyticsListener.EventTime,
                mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData) {
                val format = mediaLoadData.trackFormat ?: return
                if (mediaLoadData.trackType == C.TRACK_TYPE_VIDEO || mediaLoadData.trackType == C.TRACK_TYPE_AUDIO) {
                    android.util.Log.d(tag, "track type=${mediaLoadData.trackType} mime=${format.sampleMimeType} height=${format.height} bitrate=${format.bitrate}")
                }
            }
            override fun onLoadCompleted(eventTime: AnalyticsListener.EventTime,
                loadEventInfo: androidx.media3.exoplayer.source.LoadEventInfo,
                mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData) {
                android.util.Log.d(tag, "loadDone id=${loadEventInfo.loadTaskId} type=${mediaLoadData.dataType} track=${mediaLoadData.trackType} bytes=${loadEventInfo.bytesLoaded} elapsedMs=${loadEventInfo.loadDurationMs}" +
                    if (mediaLoadData.trackType == C.TRACK_TYPE_VIDEO && player.isCurrentMediaItemLive)
                        " liveOffset=${player.currentLiveOffset} buffered=${player.totalBufferedDuration} speed=${player.playbackParameters.speed}" else "")
            }
            override fun onLoadStarted(eventTime: AnalyticsListener.EventTime,
                loadEventInfo: androidx.media3.exoplayer.source.LoadEventInfo,
                mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData) {
                val host = loadEventInfo.uri.host.orEmpty()
                val server = when {
                    host == "googlevideo.com" || host.endsWith(".googlevideo.com") -> "googlevideo"
                    host == "youtube.com" || host.endsWith(".youtube.com") -> "youtube"
                    else -> "other"
                }
                android.util.Log.d(tag, "loadStart id=${loadEventInfo.loadTaskId} type=${mediaLoadData.dataType} track=${mediaLoadData.trackType} server=$server")
            }
        }
        val analytics = listener(player, if (dualSecondary == null) "FlufPlayback" else "FlufPlayback-1")
        val secondaryAnalytics = dualSecondary?.let { listener(it, "FlufPlayback-2") }
        player.addAnalyticsListener(analytics)
        if (secondaryAnalytics != null) dualSecondary.addAnalyticsListener(secondaryAnalytics)
        onDispose {
            player.removeAnalyticsListener(analytics)
            if (secondaryAnalytics != null) dualSecondary.removeAnalyticsListener(secondaryAnalytics)
        }
    }
    var activePlaybackTracks by remember(player) { mutableStateOf(player.currentTracks) }
    var activePlaybackState by remember(player) { mutableIntStateOf(player.playbackState) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) { activePlaybackTracks = tracks }
            override fun onPlaybackStateChanged(state: Int) {
                activePlaybackState = state
                PlaybackSessionHost.syncService(context)
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                PlaybackSessionHost.syncService(context)
            }
        }
        player.addListener(listener)
        activePlaybackTracks = player.currentTracks
        onDispose { player.removeListener(listener) }
    }
    DisposableEffect(Unit) { onDispose { PlaybackSessionHost.releaseOnlinePlayerIfIdle() } }
    // PiP: eligibilitas dinilai saat pengguna meninggalkan app (lambda membaca state terbaru), rasio mengikuti ukuran video.
    DisposableEffect(player) {
        val activity = context as? MainActivity
        activity?.pipPlayer = player
        onlinePlayerForDownloads = java.lang.ref.WeakReference(player)
        activity?.pipEligible = {
            val dualActive = PlayerSettings.dualModeEnabled && !shortsMode && dualWatchOpen
            val targetPlayer = if (dualActive && dualController.model.focusedSlot == 2) {
                PlaybackSessionHost.currentSecondaryPlayer() ?: player
            } else player
            val hasMedia = if (dualActive) {
                dualController.model.slotOf(dualController.model.focusedSlot).info != null
            } else selected != null
            val state = targetPlayer.playbackState
            hasMedia && targetPlayer.playWhenReady && (state == Player.STATE_BUFFERING || state == Player.STATE_READY)
        }
        activity?.backgroundPlaybackEligible = {
            if (PlayerSettings.dualModeEnabled) {
                if (PlayerSettings.dualAudioPolicy == "mix") {
                    val sec = PlaybackSessionHost.currentSecondaryPlayer()
                    val slot1Playing = dualController.model.slot1.info != null && player.playWhenReady &&
                        (player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY)
                    val slot2Playing = dualController.model.slot2.info != null && sec != null && sec.playWhenReady &&
                        (sec.playbackState == Player.STATE_BUFFERING || sec.playbackState == Player.STATE_READY)
                    !shortsMode && dualWatchOpen && (slot1Playing || slot2Playing)
                } else {
                    val focused = dualController.model.focusedSlot
                    val targetPlayer = if (focused == 2) {
                        PlaybackSessionHost.currentSecondaryPlayer() ?: player
                    } else player
                    val hasInfo = dualController.model.slotOf(focused).info != null
                    val state = targetPlayer.playbackState
                    !shortsMode && dualWatchOpen && hasInfo && targetPlayer.playWhenReady &&
                        (state == Player.STATE_BUFFERING || state == Player.STATE_READY)
                }
            } else {
                val state = player.playbackState
                selected != null && !shortsMode && player.playWhenReady && (state == Player.STATE_BUFFERING || state == Player.STATE_READY)
            }
        }
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) { activity?.refreshPipParams() }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            activity?.pipEligible = { false }
            activity?.backgroundPlaybackEligible = { false }
            activity?.pipPlayer = null
            if (onlinePlayerForDownloads.get() === player) onlinePlayerForDownloads.clear()
        }
    }
    LaunchedEffect(
        PlayerSettings.dualModeEnabled,
        dualWatchOpen,
        shortsMode,
        dualController.model.focusedSlot,
        dualController.secondaryAllocated,
    ) {
        val activity = context as? MainActivity ?: return@LaunchedEffect
        activity.pipPlayer = if (PlayerSettings.dualModeEnabled && !shortsMode && dualWatchOpen && dualController.model.focusedSlot == 2) {
            PlaybackSessionHost.currentSecondaryPlayer() ?: player
        } else {
            player
        }
    }
    // Seperti YouTube 21.43.523 (apby.aA -> apcs.o -> View.setKeepScreenOn): layar ditahan selama niat main aktif
    // (playWhenReady) dan player sedang buffering/siap; dilepas saat pause, selesai, error, idle, atau player dibuang.
    DisposableEffect(player, PlayerSettings.dualModeEnabled, dualController.secondaryAllocated) {
        val activity = context as? MainActivity
        val secondary = if (PlayerSettings.dualModeEnabled && dualController.secondaryAllocated) {
            PlaybackSessionHost.currentSecondaryPlayer()
        } else null
        fun isActive(target: ExoPlayer?): Boolean {
            if (target == null) return false
            val state = target.playbackState
            return target.playWhenReady && (state == Player.STATE_BUFFERING || state == Player.STATE_READY)
        }
        fun sync() {
            activity?.keepScreenOn(isActive(player) || isActive(secondary))
        }
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = sync()
            override fun onPlaybackStateChanged(playbackState: Int) = sync()
            override fun onPlayerError(error: PlaybackException) = sync()
        }
        player.addListener(listener)
        secondary?.addListener(listener)
        sync()
        onDispose {
            player.removeListener(listener)
            secondary?.removeListener(listener)
            activity?.keepScreenOn(false)
        }
    }
    val latestDualMaxVideoHeight by rememberUpdatedState(maxVideoHeight)
    DisposableEffect(
        player,
        PlayerSettings.dualModeEnabled,
        shortsMode,
        dualController.secondaryAllocated,
    ) {
        if (!PlayerSettings.dualModeEnabled || shortsMode) return@DisposableEffect onDispose {}
        val activity = context as? MainActivity
        val secondary = if (dualController.secondaryAllocated) PlaybackSessionHost.currentSecondaryPlayer() else null
        val primaryListener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS && dualController.model.focusedSlot == 1) {
                    PlaybackSessionHost.currentSecondaryPlayer()?.pause()
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                dualController.handlePlayerError(1, error, context, scope, latestDualMaxVideoHeight, player)
            }
        }
        val secondaryListener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (dualController.model.focusedSlot == 2) activity?.refreshPipParams()
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (dualController.model.focusedSlot == 2) activity?.refreshPipParams()
                PlaybackSessionHost.syncService(context)
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (dualController.model.focusedSlot == 2) activity?.refreshPipParams()
                PlaybackSessionHost.syncService(context)
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS && dualController.model.focusedSlot == 2) {
                    player.pause()
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                val sec = secondary ?: return
                dualController.handlePlayerError(2, error, context, scope, latestDualMaxVideoHeight, sec)
            }
        }
        player.addListener(primaryListener)
        secondary?.addListener(secondaryListener)
        if (dualController.model.slot1.info != null) {
            player.playerError?.let { existing ->
                dualController.handlePlayerError(1, existing, context, scope, latestDualMaxVideoHeight, player)
            }
        }
        if (secondary != null && dualController.model.slot2.info != null) {
            secondary.playerError?.let { existing ->
                dualController.handlePlayerError(2, existing, context, scope, latestDualMaxVideoHeight, secondary)
            }
        }
        onDispose {
            player.removeListener(primaryListener)
            secondary?.removeListener(secondaryListener)
        }
    }
    // Jangan `return` dini saat PiP: itu membuang semua state dan efek di bawahnya (muat ulang beranda, daftar scroll,
    // pendengar autoplay/Shorts, simpan posisi) dan menyetelnya dari nol setelah kembali. Cabang PiP ada di tingkat UI, di akhir App().
    val inPip = (context as? MainActivity)?.inPip == true
    val density = LocalDensity.current
    val statusBarHeight = remember(density) { with(density) { statusBarPixels(context).toDp() } }
    /** 0 = fullscreen, 1 = watch layout. A swipe down in fullscreen drives it, and leaving fullscreen animates it to 1. */
    val exitProgress = remember { Animatable(1f) }
    var exitDragging by remember { mutableStateOf(false) }
    fun setFullscreen(value: Boolean) {
        fullscreen = value
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (value) exitProgress.snapTo(0f) else exitProgress.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        }
        (context as? Activity)?.let { activity ->
            val controller = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
            if (value) {
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }
    /** Release decision for a swipe down: a fling decides, otherwise the finger must travel 35% of the way. */
    fun swipeCommits(value: Float, velocity: Float) = when { velocity > 800f -> true; velocity < -800f -> false; else -> value >= .35f }
    fun dragFullscreenExit(fraction: Float) {
        exitDragging = true
        scope.launch(start = CoroutineStart.UNDISPATCHED) { exitProgress.snapTo(fraction) }
    }
    fun settleFullscreenExit(leave: Boolean) {
        exitDragging = false
        if (leave) setFullscreen(false)
        else scope.launch(start = CoroutineStart.UNDISPATCHED) { exitProgress.animateTo(0f, tween(300, easing = FastOutSlowInEasing)) }
    }
    fun shareVideo(info: StreamInfo) {
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, info.url)
        context.startActivity(Intent.createChooser(intent, "Share video"))
    }
    fun copyVideoLink(info: StreamInfo) {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Video link", info.url))
        android.widget.Toast.makeText(context, "Link copied", android.widget.Toast.LENGTH_SHORT).show()
    }
    fun clipVideoLink(info: StreamInfo, targetPlayer: ExoPlayer = player) {
        val sec = (targetPlayer.currentPosition / 1000L).coerceAtLeast(0L)
        val m = sec / 60
        val s = sec % 60
        val timeLabel = "%02d:%02d".format(m, s)
        val clipUrl = if (info.url.contains("?")) "${info.url}&t=${sec}s" else "${info.url}?t=${sec}s"
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Video link at this time", clipUrl))
        android.widget.Toast.makeText(context, "Link copied at $timeLabel", android.widget.Toast.LENGTH_SHORT).show()
    }
    fun savePosition() {
        selected?.let { info ->
            val pid = if (!shortsMode) activePlaylistId?.takeIf { it.isNotBlank() } else null
            val ptitle = if (pid != null) activePlaylistTitle?.takeIf { it.isNotBlank() } else null
            val pcount = if (pid != null) {
                activePlaylistCount?.takeIf { it.isNotBlank() }
                    ?: queue.size.takeIf { it > 0 }?.let { "$it videos" }
            } else null
            WatchHistory.save(
                watchPrefs,
                info.url,
                info.name,
                info.uploaderName.orEmpty(),
                info.thumbnails.lastOrNull()?.url.orEmpty(),
                player.currentPosition.coerceAtLeast(0),
                player.duration,
                short = shortsMode,
                channelUrl = info.uploaderUrl,
                playlistId = pid,
                playlistTitle = ptitle,
                playlistVideoCount = pcount
            )
            watchHistory = WatchHistory.read(watchPrefs)
            if (pid != null && accountHistory.entries.isNotEmpty()) {
                accountHistory.entries = WatchHistory.enrichAccountEntries(accountHistory.entries, watchPrefs)
            }
        }
    }
    fun saveDualSlotPosition(slotId: Int) {
        if (!PlayerSettings.dualModeEnabled) return
        val info = dualController.model.slotOf(slotId).info ?: return
        val slotPlayer = if (slotId == 2) PlaybackSessionHost.currentSecondaryPlayer() ?: return else player
        WatchHistory.save(
            watchPrefs,
            info.url,
            info.name,
            info.uploaderName.orEmpty(),
            info.thumbnails.lastOrNull()?.url.orEmpty(),
            slotPlayer.currentPosition.coerceAtLeast(0),
            slotPlayer.duration,
            short = false,
            channelUrl = info.uploaderUrl,
        )
        watchHistory = WatchHistory.read(watchPrefs)
    }
    fun saveShortPositionAsync(info: StreamInfo, position: Long, duration: Long) {
        scope.launch(Dispatchers.IO) {
            WatchHistory.save(
                watchPrefs,
                info.url,
                info.name,
                info.uploaderName.orEmpty(),
                info.thumbnails.lastOrNull()?.url.orEmpty(),
                position,
                duration,
                short = true,
                channelUrl = info.uploaderUrl,
            )
            val updated = WatchHistory.read(watchPrefs)
            withContext(Dispatchers.Main) { watchHistory = updated }
        }
    }
    fun stopInlinePlayback(clearCandidate: Boolean = true) {
        val wasInlineActive = inlineJob != null || inlineInfo != null
        inlineJob?.cancel()
        inlineJob = null
        inlineInfo = null
        if (clearCandidate) inlineCandidate = null
        val dualOwnsPrimary = PlayerSettings.dualModeEnabled &&
            (dualController.model.slot1.item != null || dualController.model.slot1.info != null || dualWatchOpen)
        if (wasInlineActive && !dualOwnsPrimary && selected == null && pendingVideo == null && !shortsMode) {
            player.stop()
            player.clearMediaItems()
            player.volume = 1f
            player.setAudioAttributes(AudioAttributes.DEFAULT, true)
        }
    }
    val inlineAllowedBySettings = when (PlayerSettings.inlinePlaybackMode) {
        "off" -> false
        "wifi" -> isOnWifi(context)
        else -> true
    }
    val inlineEligible = isInlinePlaybackEligible(
        hasSelectedVideo = selected != null,
        hasPendingVideo = pendingVideo != null,
        shortsMode = shortsMode,
        inPip = inPip,
        showHistory = showHistory,
        hasAccountPlaylist = accountPlaylist != null,
        showLoginDialog = showLoginDialog,
        showAccountDialog = showAccountDialog,
        hasChannelDownloadTarget = channelDownloadTarget != null,
        hasOfflineMiniSession = OfflinePlaybackBridge.session != null,
        mainTab = mainTab,
        searchActive = searchState.active,
        searchMode = searchState.mode,
        searchFilter = searchState.filter,
        hasBrowseChannel = browse.isChannelOpen,
        hasBrowsePlaylist = browse.playlist != null,
        dualModeEnabled = PlayerSettings.dualModeEnabled,
        showSettings = showSettings,
        inlinePlaybackAllowed = inlineAllowedBySettings,
    )
    val lifecycleOwner = LocalLifecycleOwner.current
    if (PlayerSettings.dualModeEnabled && !shortsMode) {
        val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
        val started = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
        for (slotId in 1..2) {
            val slotPlayer = if (slotId == 1) player else dualSecondary ?: continue
            val slot = dualController.model.slotOf(slotId)
            val visible = started && dualController.model.isVideoVisible(slotId, dualWatchOpen, inPip)
            if (visible || slot.info == null || slot.loading || slot.recovering || slot.error != null) continue
            LaunchedEffect(slotPlayer, slot.info.url, started) {
                // Avoid restarting a decoder for brief layout transitions or a quick trip to the picker.
                delay(1_500)
                if (!slotPlayer.currentTracks.isTypeSelected(C.TRACK_TYPE_AUDIO) ||
                    C.TRACK_TYPE_VIDEO in slotPlayer.trackSelectionParameters.disabledTrackTypes) return@LaunchedEffect
                PlaybackSessionHost.setVideoTrackDisabled(slotPlayer, true)
                try {
                    awaitCancellation()
                } finally {
                    // MainActivity restores both tracks onStart after background playback.
                    if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                        (slotPlayer === PlaybackSessionHost.currentOnlinePlayer() ||
                            slotPlayer === PlaybackSessionHost.currentSecondaryPlayer())) {
                        PlaybackSessionHost.setVideoTrackDisabled(slotPlayer, false)
                    }
                }
            }
        }
    }
    DisposableEffect(lifecycleOwner, inlineEligible) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && selected == null && pendingVideo == null && !shortsMode && inlineInfo != null) {
                player.playWhenReady = false
            } else if (event == Lifecycle.Event.ON_START && inlineEligible && inlineInfo != null && player.playbackState != Player.STATE_IDLE) {
                player.playWhenReady = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(inlineEligible, inlineCandidate?.url) {
        if (!inlineEligible) {
            stopInlinePlayback()
            return@LaunchedEffect
        }
        val target = inlineCandidate ?: run {
            stopInlinePlayback(clearCandidate = false)
            return@LaunchedEffect
        }
        val targetKey = videoKey(target.url)
        if (targetKey.isBlank()) return@LaunchedEffect
        val currentKey = inlineInfo?.let { videoKey(it.url) }
        if (currentKey == targetKey && player.playbackState != Player.STATE_IDLE) return@LaunchedEffect
        inlineJob?.cancel()
        inlineInfo = null
        inlineJob = scope.launch {
            try {
                val resolved = withTimeoutOrNull(20_000) { VideoRepository.resolve(target.url, context) } ?: return@launch
                if (VideoRepository.upcomingInfo(resolved.url) != null) return@launch
                if (!inlineEligible || videoKey(inlineCandidate?.url.orEmpty()) != targetKey) return@launch
                val inlineMaxHeight = maxVideoHeight.coerceAtMost(720)
                trackState.selectedSubtitle = if (inlineCcEnabled) firstSupportedSubtitle(resolved) else null
                trackState.qualityMode = "auto"
                trackState.manualAudioOverride = false
                trackState.attemptedAudioFallback = null
                trackState.liveDashFallbackVideoKey = null
                configurePreferredAudio(player, resolved, PlayerSettings.audioPreference)
                player.pauseAtEndOfMediaItems = false
                player.setPlaybackSpeed(1f)
                player.volume = if (inlineMuted) 0f else 1f
                player.setAudioAttributes(AudioAttributes.DEFAULT, !inlineMuted)
                val (initial, audio) = pickStreams(resolved, inlineMaxHeight)
                trackState.playQuality(player, context, inlineMaxHeight, resolved, initial, audio, 0L, true)
                trackState.selectedAudio = audio
                inlineInfo = resolved
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep static card thumbnail if inline prefetch/resolve fails.
            }
        }
    }
    fun resetPickerNavigation() {
        showHistory = false
        showSettings = false
        accountPlaylist = null
        searchState.active = false
        searchState.mode = false
        searchState.setQueryText("")
        searchState.results = emptyList()
        searchState.page = null
        searchState.moreError = null
        searchState.searchSuggestion = null
        searchState.isCorrectedSearch = false
        cancelChannelJobs()
        browse.clearChannel()
        browse.playlist = null
        error = null
        keyboard?.hide()
    }
    var regularShortsBackup by remember { mutableStateOf<RegularWatchShortsBackup?>(null) }
    fun openItemInDualMode(item: StreamInfoItem, resumeMs: Long = 0L) {
        regularShortsBackup = null
        val targetSlot = dualController.model.resolveTargetSlot()
        dualController.model.clearPicking()
        dualController.focusSlot(targetSlot, player, PlaybackSessionHost.currentSecondaryPlayer())
        dualController.resumeUnchangedSlots(
            primary = player,
            secondary = PlaybackSessionHost.currentSecondaryPlayer(),
            context = context,
            scope = scope,
            maxVideoHeight = maxVideoHeight,
            excludeSlot = targetSlot,
        )
        dualController.loadIntoSlot(
            slotId = targetSlot,
            item = item,
            context = context,
            scope = scope,
            maxVideoHeight = maxVideoHeight,
            primary = player,
            secondaryProvider = { PlaybackSessionHost.obtainSecondaryPlayer(context) },
            resumeMs = resumeMs,
        )
        resetPickerNavigation()
        dualWatchOpen = true
    }
    fun prepareShortsForDualMode() {
        if (PlayerSettings.dualModeEnabled && !shortsMode) {
            if (dualWatchOpen || dualController.model.slot1.info != null) {
                dualController.saveSlot1BeforeShorts(player)
                dualWatchOpen = false
            } else {
                PlaybackSessionHost.currentSecondaryPlayer()?.pause()
            }
        }
    }
    fun prepareShortsPlayback() {
        prepareShortsForDualMode()
        if (!PlayerSettings.dualModeEnabled && !shortsMode && minimized && (selected != null || pendingVideo != null)) {
            val currentPending = pendingVideo
            val currentSelected = if (currentPending == null) selected else null
            regularShortsBackup = RegularWatchShortsBackup(
                info = currentSelected,
                pending = currentPending,
                positionMs = if (currentSelected != null && !currentSelected.isOngoingLive()) player.currentPosition.coerceAtLeast(0L) else 0L,
                playbackSpeed = player.playbackParameters.speed.takeIf { it > 0f } ?: 1f,
                queue = queue,
                queueLoopMode = queueLoopMode,
                queueShuffled = queueShuffled,
                queueOriginalOrder = queueOriginalOrder,
                activePlaylistId = activePlaylistId,
                activePlaylistTitle = activePlaylistTitle,
                activePlaylistCount = activePlaylistCount,
                qualityMode = trackState.qualityMode,
                quality = trackState.quality,
                selectedAudio = trackState.selectedAudio,
                forceDirectPlayback = trackState.forceDirectPlayback,
                manualAudioOverride = trackState.manualAudioOverride,
                attemptedAudioFallback = trackState.attemptedAudioFallback,
                selectedSubtitle = trackState.selectedSubtitle,
                lastSubtitle = trackState.lastSubtitle,
                liveDashFallbackVideoKey = trackState.liveDashFallbackVideoKey,
            )
        }
        openJob?.cancel(); openJob = null
        playlistQueueJob?.cancel(); playlistQueueJob = null
        pendingVideo = null
        dragProgress = null
        if (selected != null && !shortsMode) {
            PlaybackTracker.stop(player.currentPosition / 1000L)
            savePosition()
            player.stop()
            player.clearMediaItems()
            selected = null
            trackState.quality = null
            trackState.selectedAudio = null
            trackState.forceDirectPlayback = false
            trackState.manualAudioOverride = false
            trackState.attemptedAudioFallback = null
            trackState.activeManifest = PlaybackManifest.NONE
            trackState.liveDashFallbackVideoKey = null
            chaptersOpen = false
        }
        activePlaylistId = null
        activePlaylistTitle = null
        activePlaylistCount = null
        resetQueueModes()
    }
    var restorePendingBackup: ((PendingVideo) -> Unit)? = null
    fun restoreRegularWatchAfterShorts(): Boolean {
        val backup = regularShortsBackup ?: return false
        regularShortsBackup = null
        queue = backup.queue
        queueLoopMode = backup.queueLoopMode
        queueShuffled = backup.queueShuffled
        queueOriginalOrder = backup.queueOriginalOrder
        activePlaylistId = backup.activePlaylistId
        activePlaylistTitle = backup.activePlaylistTitle
        activePlaylistCount = backup.activePlaylistCount
        val info = backup.info
        if (info != null) {
            chaptersOpen = false
            playerLocked = false
            trackState.qualityMode = backup.qualityMode
            trackState.manualAudioOverride = backup.manualAudioOverride
            trackState.attemptedAudioFallback = backup.attemptedAudioFallback
            trackState.selectedSubtitle = backup.selectedSubtitle
            trackState.lastSubtitle = backup.lastSubtitle
            trackState.liveDashFallbackVideoKey = backup.liveDashFallbackVideoKey
            player.pauseAtEndOfMediaItems = false
            player.volume = 1f
            player.setAudioAttributes(AudioAttributes.DEFAULT, true)
            player.setPlaybackSpeed(backup.playbackSpeed)
            if (VideoRepository.upcomingInfo(info.url) != null) {
                player.stop()
                player.clearMediaItems()
                trackState.quality = null
                trackState.selectedAudio = null
                trackState.forceDirectPlayback = false
                trackState.activeManifest = PlaybackManifest.NONE
            } else {
                configurePreferredAudio(player, info, PlayerSettings.audioPreference)
                val targetPos = if (info.isOngoingLive()) 0L else backup.positionMs
                runCatching {
                    trackState.playQuality(
                        player,
                        context,
                        maxVideoHeight,
                        info,
                        backup.quality,
                        backup.selectedAudio,
                        targetPos,
                        play = false,
                        forceDirect = backup.forceDirectPlayback,
                    )
                    trackState.selectedAudio = backup.selectedAudio
                }
            }
            selected = info
            minimized = true
            miniState.show()
            scope.launch(start = CoroutineStart.UNDISPATCHED) { minimizeAnim.snapTo(1f) }
            return true
        }
        val pending = backup.pending ?: return false
        minimized = true
        miniState.show()
        scope.launch(start = CoroutineStart.UNDISPATCHED) { minimizeAnim.snapTo(1f) }
        restorePendingBackup?.invoke(pending)
        return true
    }
    fun closePlayer(restoreShortsBackup: Boolean = true) {
        val wasShortsMode = shortsMode
        openJob?.cancel(); openJob = null; playlistQueueJob?.cancel(); playlistQueueJob = null; pendingVideo = null; dragProgress = null
        PlaybackSessionHost.keepForegroundDuringTransition = false
        if (PlaybackSessionHost.activeTarget?.tag == "online") {
            PlaybackSessionHost.setTarget(null)
            PlaybackSessionHost.syncService(context)
        }
        PlaybackTracker.stop(player.currentPosition / 1000L)
        savePosition()
        shortsMode = false
        activePlaylistId = null
        activePlaylistTitle = null
        activePlaylistCount = null
        resetQueueModes()
        player.stop()
        player.clearMediaItems()
        selected = null
        minimized = false
        trackState.quality = null
        trackState.selectedAudio = null
        trackState.forceDirectPlayback = false
        trackState.manualAudioOverride = false
        trackState.attemptedAudioFallback = null
        trackState.activeManifest = PlaybackManifest.NONE
        trackState.liveDashFallbackVideoKey = null
        chaptersOpen = false
        val restoredRegular = wasShortsMode && restoreShortsBackup && !PlayerSettings.dualModeEnabled && restoreRegularWatchAfterShorts()
        if (!restoredRegular) {
            if (!wasShortsMode || !restoreShortsBackup) regularShortsBackup = null
            scope.launch(start = CoroutineStart.UNDISPATCHED) { minimizeAnim.snapTo(0f) }
        }
        if (PlayerSettings.dualModeEnabled && dualController.hasSavedSlot1ForShorts()) {
            dualController.restoreSlot1AfterShorts(context, scope, maxVideoHeight, player)
            dualWatchOpen = true
        }
    }
    fun back() {
        when {
            fullscreen -> setFullscreen(false)
            shortsMode && !minimized -> { closePlayer(); if (shorts.tabQueue && mainTab == "shorts") mainTab = "home" }
            searchState.active -> { searchState.active = false; keyboard?.hide() }
            showSettings -> showSettings = false
            showHistory -> showHistory = false
            selected != null && !minimized -> settleMinimize(true)
            accountPlaylist != null -> accountPlaylist = null
            browse.playlist != null -> browse.playlist = null
            browse.channel != null && (browse.channelSearchActive || browse.channelSearchSubmitted.isNotBlank()) -> {
                browse.closeChannelSearch()
            }
            browse.isChannelOpen -> {
                cancelChannelJobs()
                loading = false
                browse.clearChannel()
                if (mainTab == "shorts" && shorts.tabQueue && queue.isNotEmpty()) shortsMode = true
            }
            searchState.mode -> { searchState.mode = false; searchState.setQueryText("") }
            PlayerSettings.dualModeEnabled && dualController.model.pickingSlot != null -> {
                dualController.model.clearPicking()
                dualWatchOpen = true
                dualController.resumeUnchangedSlots(
                    primary = player,
                    secondary = PlaybackSessionHost.currentSecondaryPlayer(),
                    context = context,
                    scope = scope,
                    maxVideoHeight = maxVideoHeight,
                )
            }
            mainTab != "home" -> mainTab = "home"
        }
        error = null
    }
    BackHandler(shortsMode || showSettings || showHistory || fullscreen || searchState.active || (PlayerSettings.dualModeEnabled && dualController.model.pickingSlot != null) || (selected != null && !minimized) || accountPlaylist != null || browse.playlist != null || browse.isChannelOpen || searchState.mode || mainTab != "home") { back() }
    LaunchedEffect(YouTubeAuth.sessionRevision, YouTubeAuth.isLoggedIn) {
        val loggedIn = YouTubeAuth.isLoggedIn
        if (feedState.homeSessionRevision != YouTubeAuth.sessionRevision || (feedState.lastAccountState && !loggedIn)) {
            feedState.homeLoadJob?.cancel()
            loading = false
            feedState.pullRefreshing = false
            home = emptyList()
            feedState.homeEntries = emptyList()
            subs.reset()
            feedState.homeContinuationToken = null
            feedState.feedLoading = false
            feedState.homeChips = emptyList()
            feedState.selectedChip = null
            feedState.homeChipTitle = "All"
            feedState.category = "All"
            feedState.categoryItems = emptyList()
            feedState.categoryEntries = emptyList()
            feedState.categoryContinuation = null
        }
        feedState.homeSessionRevision = YouTubeAuth.sessionRevision
        feedState.lastAccountState = loggedIn
        if (shouldLoadHomeOnStart(feedState.homeEntries, homeRefreshedSinceLaunch)) {
            homeRefreshedSinceLaunch = true
            // Dengan cache tampil, refresh berjalan di latar (feedLoading) agar ketukan channel/cari tidak terblokir.
            val silent = feedState.homeEntries.isNotEmpty()
            feedState.loadHome(false, scope, topics, homeCachePrefs, relatedCachePrefs, watchHistory, searchHistory, hidden, loading, { home }, { home = it }, { if (silent) feedState.feedLoading = it else loading = it }, { error = it })
        }
        if (loggedIn && mainTab == "subscriptions") subs.load()
    }
    fun findChannelPreview(url: String): PendingChannel {
        val target = url.trim().trimEnd('/')
        var name: String? = null
        var avatar: String? = VideoRepository.cachedAvatar(url)
        fun matchUrl(candidate: String?): Boolean =
            !candidate.isNullOrBlank() && candidate.trim().trimEnd('/').equals(target, ignoreCase = true)

        selected?.takeIf { matchUrl(it.uploaderUrl) }?.let { s ->
            if (name.isNullOrBlank()) name = s.uploaderName?.takeIf { it.isNotBlank() }
            if (avatar.isNullOrBlank()) avatar = s.uploaderAvatars.lastOrNull()?.url?.takeIf { it.isNotBlank() }
        }
        subs.channels.firstOrNull { matchUrl(it.url) }?.let { ch ->
            if (name.isNullOrBlank()) name = ch.name.takeIf { it.isNotBlank() }
            if (avatar.isNullOrBlank()) avatar = ch.avatarUrl?.takeIf { it.isNotBlank() }
        }
        if (name.isNullOrBlank() || avatar.isNullOrBlank()) {
            fun scanStreams(items: Iterable<InfoItem>) {
                for (entry in items) {
                    val s = entry as? StreamInfoItem ?: continue
                    if (!matchUrl(s.uploaderUrl)) continue
                    if (name.isNullOrBlank()) name = s.uploaderName?.takeIf { it.isNotBlank() }
                    if (avatar.isNullOrBlank()) avatar = s.uploaderAvatars.lastOrNull()?.url?.takeIf { it.isNotBlank() }
                    if (!name.isNullOrBlank() && !avatar.isNullOrBlank()) return
                }
            }
            scanStreams(home)
            if (name.isNullOrBlank() || avatar.isNullOrBlank()) scanStreams(feedState.categoryItems)
            if (name.isNullOrBlank() || avatar.isNullOrBlank()) scanStreams(searchState.results)
            if (name.isNullOrBlank() || avatar.isNullOrBlank()) {
                scanStreams(subs.entries.mapNotNull { (it as? SubsEntry.Video)?.item })
            }
            if (name.isNullOrBlank() || avatar.isNullOrBlank()) scanStreams(browse.channelItems)
        }
        return PendingChannel(url = url, name = name, avatarUrl = avatar)
    }
    fun openChannel(url: String, initialTab: String? = null) {
        if (url.isBlank()) return
        cancelChannelJobs()
        browse.error = null
        error = null
        showHistory = false
        // Seperti YouTube: membuka channel tidak mematikan pemutaran. Dari layar tonton videonya
        // berubah menjadi mini player, dan mini player yang sudah melayang tetap berjalan di atas
        // halaman channel.
        if (selected != null && !shortsMode) {
            savePosition()
            if (fullscreen) setFullscreen(false)
            minimized = true
        } else if (shortsMode || selected != null) {
            val wasShorts = shortsMode
            savePosition(); player.stop(); player.clearMediaItems(); shortsMode = false; selected = null; trackState.quality = null; trackState.selectedAudio = null
            if (wasShorts && !shorts.tabQueue && !PlayerSettings.dualModeEnabled) {
                restoreRegularWatchAfterShorts()
            }
        }
        if (!browse.isChannelOpen && browse.playlist == null && !searchState.mode) {
            feedScrollBeforeChannel = gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }

        fun applyLoadedChannel(loaded: ChannelLoadResult, isInitial: Boolean) {
            val page = loaded.page
            val ongoingLive = loaded.ongoingLive
            if (isInitial) {
                browse.openChannelPage(page)
                if (page.uiData?.homeShelves.isNullOrEmpty()) {
                    val items = if (ongoingLive != null && page.videos.none { it.url == ongoingLive.url }) {
                        listOf(ongoingLive) + page.videos
                    } else {
                        page.videos
                    }
                    browse.channelItems = items
                    browse.next = loaded.videosNext
                } else if (ongoingLive != null && browse.channelItems.none { (it as? StreamInfoItem)?.url == ongoingLive.url }) {
                    browse.channelItems = listOf(ongoingLive) + browse.channelItems
                }
            } else {
                if (browse.channel?.info?.id != page.info.id) return
                browse.updateChannelPage(page)
                if (ongoingLive != null &&
                    browse.channelTab == ChannelTabs.VIDEOS &&
                    browse.channelItems.none { (it as? StreamInfoItem)?.url == ongoingLive.url }
                ) {
                    browse.channelItems = listOf(ongoingLive) + browse.channelItems
                }
            }
        }

        fun startEnrichment(initial: ChannelLoadResult, openMembershipAfter: Boolean) {
            if (initial.enriched) {
                if (openMembershipAfter && initial.page.hasMembership && browse.channelTab != VideoRepository.TAB_MEMBERSHIP) {
                    browse.loadChannelTab(VideoRepository.TAB_MEMBERSHIP, scope, false, { loading = it }, { error = it })
                }
                return
            }
            channelEnrichJob = scope.launch {
                val enriched = runCatching { VideoRepository.enrichChannel(url, initial) }.getOrNull() ?: return@launch
                applyLoadedChannel(enriched, isInitial = false)
                if (openMembershipAfter &&
                    browse.channel?.info?.id == enriched.page.info.id &&
                    enriched.page.hasMembership &&
                    browse.channelTab != VideoRepository.TAB_MEMBERSHIP
                ) {
                    browse.loadChannelTab(VideoRepository.TAB_MEMBERSHIP, scope, false, { loading = it }, { error = it })
                }
            }
        }

        val cached = VideoRepository.cachedChannel(url)
        if (cached != null) {
            loading = false
            applyLoadedChannel(cached, isInitial = true)
            scope.launch {
                browseEnter.snapTo(0f)
                runCatching { gridState.scrollToItem(0) }
                browseEnter.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
            }
            if (initialTab == VideoRepository.TAB_MEMBERSHIP && cached.page.hasMembership) {
                browse.loadChannelTab(VideoRepository.TAB_MEMBERSHIP, scope, false, { loading = it }, { error = it })
            }
            startEnrichment(cached, openMembershipAfter = initialTab == VideoRepository.TAB_MEMBERSHIP && !cached.page.hasMembership)
            return
        }

        // Langsung masuk ke layar channel dengan skeleton header & grid tanpa menunggu network.
        browse.startChannelLoading(findChannelPreview(url))
        loading = true
        scope.launch {
            browseEnter.snapTo(0f)
            runCatching { gridState.scrollToItem(0) }
            browseEnter.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
        }
        channelLoadJob = scope.launch {
            var delegatedTabLoad = false
            try {
                val loaded = VideoRepository.channelFast(url)
                if (browse.pendingChannel?.url != url) return@launch
                applyLoadedChannel(loaded, isInitial = true)
                if (initialTab == VideoRepository.TAB_MEMBERSHIP && loaded.page.hasMembership) {
                    delegatedTabLoad = true
                    loading = false
                    browse.loadChannelTab(VideoRepository.TAB_MEMBERSHIP, scope, false, { loading = it }, { error = it })
                }
                startEnrichment(loaded, openMembershipAfter = initialTab == VideoRepository.TAB_MEMBERSHIP && !loaded.page.hasMembership)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (browse.pendingChannel?.url == url) {
                    browse.clearChannel()
                    error = "Cannot open channel: ${e.message ?: "try again"}"
                }
            } finally {
                if (!delegatedTabLoad) loading = false
            }
        }
    }
    fun search(text: String = searchState.query, filter: String = "all") {
        val term = text.trim()
        if (term.isBlank() || loading) return
        val looksLikeUrl = term.startsWith("http://", ignoreCase = true) ||
            term.startsWith("https://", ignoreCase = true) ||
            term.startsWith("youtube.com/", ignoreCase = true) ||
            term.startsWith("www.youtube.com/", ignoreCase = true) ||
            term.startsWith("m.youtube.com/", ignoreCase = true) ||
            term.startsWith("youtu.be/", ignoreCase = true)
        if (looksLikeUrl) {
            val uri = runCatching { Uri.parse(if (term.startsWith("http", ignoreCase = true)) term else "https://$term") }.getOrNull()
            if (uri != null) {
                val listId = uri.getQueryParameter("list")?.takeIf { it.isNotBlank() }
                val vid = InnerTubePlayer.videoIdOf(uri.toString())
                if (listId != null && vid == null && !listId.startsWith("RD")) {
                    searchState.active = false; keyboard?.hide()
                    showHistory = false
                    accountPlaylist = AccountPlaylist(listId.removePrefix("VL"), "Playlist")
                    return
                } else if (listId != null) {
                    searchState.active = false; keyboard?.hide()
                    (context as? MainActivity)?.incomingVideo = uri.toString()
                    return
                } else if (vid != null) {
                    searchState.active = false; keyboard?.hide()
                    (context as? MainActivity)?.incomingVideo = "https://www.youtube.com/watch?v=$vid"
                    return
                }
            }
        }
        mainTab = "home"; searchState.setQueryText(term); searchState.lastSearch = term; searchState.filter = filter; searchState.active = false; keyboard?.hide()
        searchHistory.add(term)
        searchState.generation++; searchState.moreLoading = false
        val searchGen = searchState.generation
        loading = true; error = null; searchState.mode = true; cancelChannelJobs(); browse.clearChannel(); browse.playlist = null
        searchState.results = emptyList(); searchState.page = null; searchState.moreError = null
        searchState.searchSuggestion = null; searchState.isCorrectedSearch = false
        scope.launch {
            try {
                val page = VideoRepository.searchPage(term, filter)
                if (searchGen != searchState.generation) return@launch
                searchState.page = page
                searchState.results = page.items
                searchState.searchSuggestion = page.searchSuggestion
                searchState.isCorrectedSearch = page.isCorrectedSearch
                val firstChannel = page.items.filterIsInstance<ChannelInfoItem>().firstOrNull()
                val firstStream = page.items.filterIsInstance<StreamInfoItem>().firstOrNull { !it.isShortFormContent }
                    ?: page.items.filterIsInstance<StreamInfoItem>().firstOrNull()
                if (firstChannel != null) {
                    val handleMatch = Regex("/@([\\w\\.-]+)").find(firstChannel.url)?.groupValues?.get(1)
                    val subtitle = if (!handleMatch.isNullOrBlank()) "@$handleMatch" else null
                    val hasRecentStream = firstStream?.textualUploadDate?.let(::isTodayText) == true
                    searchHistory.updatePreview(
                        term = term,
                        avatarUrl = firstChannel.thumbnails.lastOrNull()?.url,
                        thumbnailUrl = firstStream?.thumbnails?.lastOrNull()?.url,
                        subtitle = if (hasRecentStream) "New video" else subtitle,
                        hasNewVideo = hasRecentStream,
                    )
                } else if (firstStream != null) {
                    searchHistory.updatePreview(
                        term = term,
                        thumbnailUrl = firstStream.thumbnails.lastOrNull()?.url,
                    )
                }
                if (searchState.results.isEmpty()) error = "No results found."
            } catch (e: Exception) {
                if (searchGen == searchState.generation) error = "Search failed: ${e.message ?: "try again"}"
            } finally {
                if (searchGen == searchState.generation) loading = false
            }
        }
    }
    fun openPlaylist(url: String) {
        if (loading) return
        val listId = runCatching { Uri.parse(url).getQueryParameter("list") }.getOrNull()?.takeIf { it.isNotBlank() }
        if (listId != null && !listId.startsWith("RD")) {
            showHistory = false
            accountPlaylist = AccountPlaylist(listId.removePrefix("VL"), "Playlist")
            return
        }
        loading = true; error = null
        scope.launch {
            try { val result = VideoRepository.playlist(url); browse.playlist = result; browse.playlistItems = result.relatedItems; browse.next = result.nextPage; browse.error = null; showHistory = false }
            catch (e: Exception) { error = "Cannot open playlist: ${e.message ?: "try again"}" }
            finally { loading = false }
        }
    }
    /** Kualitas video dan jalur audio awal untuk [info]. */
    fun setMaxVideoHeightPreference(height: Int) {
        maxVideoHeight = height
        watchPrefs.edit().putInt("max_video_height", height).apply()
        if (isOnWifi(context)) PlayerSettings.updateWifiMaxVideoHeight(height)
        else PlayerSettings.updateMobileMaxVideoHeight(height)
        if (trackState.quality == null && trackState.qualityMode == "auto") {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearViewportSizeConstraints()
                .setMaxVideoSize(Int.MAX_VALUE, height)
                .build()
        }
    }
    fun syncMaxVideoHeightFromSettings() {
        val target = PlayerSettings.effectiveMaxVideoHeight(context)
        maxVideoHeight = target
        watchPrefs.edit().putInt("max_video_height", target).apply()
        if (trackState.quality == null && trackState.qualityMode == "auto") {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearViewportSizeConstraints()
                .setMaxVideoSize(Int.MAX_VALUE, target)
                .build()
        }
    }
    /** Pasang [info] ke pemutar: pilih kualitas dan audio awal, lalu mulai memutar. Dipakai video biasa. */
    fun startInfo(info: StreamInfo, resume: Long, startMinimized: Boolean = false) {
        chaptersOpen = false
        trackState.selectedSubtitle = null
        trackState.lastSubtitle = null
        playerLocked = false
        trackState.qualityMode = "auto"
        player.pauseAtEndOfMediaItems = false
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
        if (VideoRepository.upcomingInfo(info.url) != null) {
            player.stop()
            player.clearMediaItems()
            trackState.quality = null
            trackState.selectedAudio = null
            selected = info
            minimized = startMinimized
            return
        }
        val (initial, audio) = pickStreams(info, maxVideoHeight)
        trackState.manualAudioOverride = false
        trackState.attemptedAudioFallback = null
        trackState.liveDashFallbackVideoKey = null
        configurePreferredAudio(player, info, PlayerSettings.audioPreference)
        // Reset playback speed so new videos and autoplay don't retain 2.0x boost
        player.setPlaybackSpeed(1f)
        trackState.playQuality(player, context, maxVideoHeight, info, initial, audio, if (info.isOngoingLive()) 0L else resume, true)
        trackState.selectedAudio = audio
        selected = info
        minimized = startMinimized
    }
    /**
     * Putar sebuah Short dari awal. Bila Short ini sudah disiapkan secara paralel oleh [ShortsPreloader],
     * langsung pakai [PreloadMediaSource] tersebut (sudah di-buffer di RAM + disk cache) agar mulai instan;
     * bila tidak, buat [shortSource] yang tetap membaca dari [ShortsMediaCache] bila pernah terunduh.
     */
    fun startShort(info: StreamInfo) {
        val key = videoKey(info.url)
        val (stream, audio) = pickStreams(info, maxVideoHeight)
        trackState.forceDirectPlayback = false
        trackState.manualAudioOverride = false
        trackState.attemptedAudioFallback = null
        configurePreferredAudio(player, info, PlayerSettings.audioPreference)
        trackState.selectedSubtitle = null; trackState.lastSubtitle = null; playerLocked = false; trackState.qualityMode = "auto"
        trackState.attachedSubtitle = null; trackState.attachedSubtitleVideo = null
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .setMaxVideoSize(Int.MAX_VALUE, if (stream == null) maxVideoHeight else Int.MAX_VALUE)
            .build()
        player.pauseAtEndOfMediaItems = true
        val preloaded = shortsPreloader.take(key)
        val source: MediaSource = preloaded ?: shortSource(context, info, stream, audio)
        player.setMediaSource(source, 0L)
        player.prepare()
        player.playWhenReady = true
        shortsPreloader.onActiveSourceChanged(preloaded)
        trackState.quality = stream; trackState.selectedAudio = audio; selected = info; minimized = false
    }
    // Some adaptive manifests omit a dub that the extractor returned as a direct stream.
    // Switch once to that separate audio when it is available, without overriding a manual choice.
    LaunchedEffect(selected, pendingVideo, shortsMode, trackState.forceDirectPlayback, trackState.manualAudioOverride, trackState.qualityMode, activePlaybackState, activePlaybackTracks, PlayerSettings.audioPreference) {
        val info = selected ?: return@LaunchedEffect
        if (pendingVideo != null || shortsMode || trackState.manualAudioOverride || trackState.qualityMode != "auto" || activePlaybackState != Player.STATE_READY || !trackState.usesAdaptiveAudio(info) ||
            info.isOngoingLive() || player.isCurrentMediaItemLive || player.currentMediaItem?.mediaId != videoKey(info.url)) return@LaunchedEffect
        if (!allowAutomaticDirectAudioFallback(!info.hlsUrl.isNullOrBlank(), !info.dashMpdUrl.isNullOrBlank())) return@LaunchedEffect
        delay(1_500L) // Let the manifest track list settle before deciding an audio language is absent.
        if (player.playbackState != Player.STATE_READY || !player.playWhenReady || player.currentMediaItem?.mediaId != videoKey(info.url)) return@LaunchedEffect
        val fallbackKey = "${videoKey(info.url)}|${PlayerSettings.audioPreference.key}|${java.util.Locale.getDefault().toLanguageTag()}"
        if (trackState.attemptedAudioFallback == fallbackKey) return@LaunchedEffect
        val formats = manifestAudioFormats(activePlaybackTracks)
        val audio = selectAudioTrack(audioTracks(info), PlayerSettings.audioPreference, java.util.Locale.getDefault())
        val height = player.videoFormat?.height?.takeIf { it > 0 } ?: maxVideoHeight
        val useSeparate = audio?.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP &&
            shouldUseSeparateAudio(formats, audio, PlayerSettings.audioPreference, java.util.Locale.getDefault())
        val embedded = selectEmbeddedAudio(VideoRepository.embeddedAudio(info), PlayerSettings.audioPreference, java.util.Locale.getDefault())
        val useEmbedded = shouldUseEmbeddedAudio(formats, embedded, PlayerSettings.audioPreference, java.util.Locale.getDefault())
        val separateVideo = if (useSeparate) VideoRepository.videos(info).filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .minByOrNull { kotlin.math.abs(it.height - height) }
        else null
        val embeddedVideo = if (useEmbedded) VideoRepository.embeddedAudio(info).filter { it.metadata.id == embedded?.metadata?.id }
            .minByOrNull { kotlin.math.abs((it.video.height.takeIf { value -> value > 0 } ?: it.video.resolution.filter(Char::isDigit).toIntOrNull() ?: 0) - height) }?.video
        else null
        val video = separateVideo ?: embeddedVideo ?: return@LaunchedEffect
        trackState.attemptedAudioFallback = fallbackKey
        try {
            trackState.playQuality(player, context, maxVideoHeight, info, video, if (separateVideo != null) audio else null, player.currentPosition.coerceAtLeast(0L), player.playWhenReady, forceDirect = true)
            trackState.selectedAudio = if (separateVideo != null) audio else null
        } catch (e: Exception) {
            android.util.Log.w("FlufPlayback", "preferred audio fallback failed: ${e.javaClass.simpleName}")
        }
    }
    // A direct stream selected automatically for a preferred audio track can stall even when the
    // original HLS stream is available. Try HLS once without changing saved quality preferences.
    LaunchedEffect(selected, pendingVideo, shortsMode, trackState.forceDirectPlayback, trackState.attemptedAudioFallback, trackState.manualAudioOverride, trackState.qualityMode) {
        val info = selected ?: return@LaunchedEffect
        if (pendingVideo != null || !canRecoverAutomaticAudioFallback(trackState.forceDirectPlayback,
                trackState.attemptedAudioFallback != null, trackState.manualAudioOverride, trackState.qualityMode,
                !info.hlsUrl.isNullOrBlank() && info.dashMpdUrl.isNullOrBlank(), info.isOngoingLive(), shortsMode)) return@LaunchedEffect
        val key = videoKey(info.url)
        var bufferingSince: Long? = null
        while (true) {
            delay(500)
            if (player.currentMediaItem?.mediaId != key || player.isCurrentMediaItemLive) return@LaunchedEffect
            if (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING) {
                val now = android.os.SystemClock.elapsedRealtime()
                val since = bufferingSince ?: now.also { bufferingSince = it }
                if (now - since >= 8_000L) {
                    try {
                        val position = player.currentPosition.coerceAtLeast(0L)
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
                        trackState.playQuality(player, context, maxVideoHeight, info, null, null, position, true, forceDirect = false)
                        android.util.Log.i("FlufPlayback", "automatic audio fallback stalled; retrying HLS")
                        android.widget.Toast.makeText(context, "Switching stream to reduce buffering", android.widget.Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        android.util.Log.w("FlufPlayback", "HLS recovery failed: ${e.javaClass.simpleName}")
                    }
                    return@LaunchedEffect
                }
            } else bufferingSince = null
        }
    }
    var lastRecovered by remember { mutableStateOf<String?>(null) }
    /** Pemutar error saat Shorts (misalnya item yang di-buffer lebih dulu ditolak server): ulangi sekali dengan resolve baru. */
    fun recoverShort(info: StreamInfo) {
        val key = videoKey(info.url)
        if (lastRecovered == key) { shortsResolver.fail(info.url, "Playback failed"); return }
        lastRecovered = key
        shortsResolver.evict(info.url)
        shortsPreloader.evict(key)
        player.stop(); player.clearMediaItems()
        shortsPreloader.onActiveSourceChanged(null)
        scope.launch {
            try {
                val fresh = shortsResolver.await(info.url)
                if (shortsMode && queue.getOrNull(shorts.index)?.let { videoKey(it.url) } == key) {
                    startShort(fresh)
                }
            }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { shortsResolver.fail(info.url, e.message ?: "failed to load") }
        }
    }
    // The watch page opens on the tap with the card's thumbnail and title (YouTube does the same); the stream loads behind it.
    fun openUrl(url: String, preview: PendingVideo = PendingVideo(url), resumeLocal: Boolean = true, keepMinimized: Boolean = false) {
        regularShortsBackup = null
        OfflinePlaybackBridge.close()
        if (PlayerSettings.dualModeEnabled && !shortsMode && !url.contains("/shorts/")) {
            val dualItem = StreamInfoItem(
                org.schabi.newpipe.extractor.ServiceList.YouTube.serviceId,
                url,
                preview.title.ifBlank { url },
                org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM,
            ).apply {
                uploaderName = preview.uploader.ifBlank { null }
                preview.thumbnail?.takeIf { it.isNotBlank() }?.let { thumb ->
                    thumbnails = listOf(
                        org.schabi.newpipe.extractor.Image(
                            thumb,
                            720,
                            405,
                            org.schabi.newpipe.extractor.Image.ResolutionLevel.HIGH,
                        )
                    )
                }
            }
            val resumeMs = if (resumeLocal) {
                preview.resumePositionMs ?: WatchHistory.getResumePosition(watchPrefs, url, watchHistory)
            } else {
                preview.resumePositionMs ?: 0L
            }
            openItemInDualMode(dualItem, resumeMs = resumeMs)
            return
        }
        if (pendingVideo?.url == url && pendingVideo?.error == null) {
            if (!keepMinimized) minimized = false
            return
        }
        openJob?.cancel()
        error = null
        if (!fullscreen) {
            pendingVideo = preview.copy(resumeLocal = resumeLocal, error = null)
            if (!keepMinimized) minimized = false
            dragProgress = null
            if (selected != null && !PlaybackSessionHost.keepForegroundDuringTransition) player.pause()
        }
        openJob = scope.launch {
            try {
                // Jangan biarkan halaman sementara menunggu resolusi tanpa batas saat jaringan/fallback macet.
                val info = withTimeoutOrNull(45_000) { VideoRepository.resolve(url, context) }
                if (info == null) {
                    VideoRepository.evict(url)
                    throw IllegalStateException("Timed out loading video")
                }
                // Do not replace the surface in the middle of a swipe: let the user finish the gesture first.
                if (dragProgress != null) snapshotFlow { dragProgress }.first { it == null }
                savePosition()
                val startMinimized = pendingVideo?.url == url && minimized
                val key = videoKey(info.url).ifBlank { videoKey(url) }
                val localResume = if (resumeLocal) {
                    WatchHistory.getResumePosition(watchPrefs, info.url.ifBlank { url }, watchHistory)
                } else 0L
                val previewResume = pendingVideo?.resumePositionMs ?: preview.resumePositionMs ?: 0L
                val meta = HomeFeed.metaOf(info.url) ?: HomeFeed.metaOf(url)
                val serverResume = if (resumeLocal) {
                    when {
                        meta != null && meta.resumePositionMs > 0L -> meta.resumePositionMs
                        meta != null && meta.progressPercent in 1..98 && info.duration > 0L -> (meta.progressPercent / 100.0 * info.duration * 1000L).toLong()
                        else -> 0L
                    }
                } else 0L
                val resumePosition = when {
                    localResume >= 15_000L && localResume >= serverResume -> localResume
                    serverResume > 0L -> serverResume
                    previewResume > 0L -> previewResume
                    else -> localResume
                }
                startInfo(info, resumePosition, startMinimized)
                PlaybackSessionHost.keepForegroundDuringTransition = false
                pendingVideo = null
                if (!info.isOngoingLive()) {
                    val nextUrl = nextQueueItemForAdvance(queue, videoKey(info.url), queueLoopMode) { videoKey(it.url) }?.url
                        ?: if (queue.none { videoKey(it.url) == videoKey(info.url) }) {
                            info.relatedItems.filterIsInstance<StreamInfoItem>().firstOrNull { it.url != info.url }?.url
                        } else null
                    nextUrl?.let { VideoRepository.prefetch(it, context) }
                }
                scope.launch {
                    withContext(Dispatchers.Default) {
                        runCatching {
                            val related = info.relatedItems.filterIsInstance<StreamInfoItem>().filter { it.url != info.url }
                            if (related.isNotEmpty()) {
                                val candidates = (related + HomeFeedCache.read(relatedCachePrefs)).distinctBy { it.url }
                                HomeFeedCache.save(relatedCachePrefs, candidates)
                                if (feedState.homeContinuationToken == null && feedState.homeEntries.none { it is HomeEntry.ShortsShelf }) {
                                    val ranked = HomeRecommendations.rank((related + home).distinctBy { it.url }, watchHistory, emptySet(), emptySet())
                                    withContext(Dispatchers.Main) {
                                        home = ranked
                                        feedState.homeEntries = ranked.map { HomeEntry.Video(it) }
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                PlaybackSessionHost.keepForegroundDuringTransition = false
                throw e
            } catch (e: Exception) {
                PlaybackSessionHost.keepForegroundDuringTransition = false
                val message = "Cannot open video: ${e.message ?: "try again"}"
                if (pendingVideo != null) pendingVideo = pendingVideo?.copy(error = message) else error = message
            }
        }
    }
    restorePendingBackup = { pending ->
        openUrl(pending.url, pending, resumeLocal = pending.resumeLocal, keepMinimized = true)
    }
    fun queuedItem(video: WatchedVideo): StreamInfoItem = StreamInfoItem(
        org.schabi.newpipe.extractor.ServiceList.YouTube.serviceId, video.url, video.title,
        org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM
    ).apply {
        uploaderName = video.uploader
        duration = video.duration / 1000
        isShortFormContent = video.isShort
        if (video.thumbnail.isNotBlank()) thumbnails = listOf(org.schabi.newpipe.extractor.Image(video.thumbnail, 720, 405, org.schabi.newpipe.extractor.Image.ResolutionLevel.HIGH))
    }
    fun playPlaylistContext(
        playlistId: String,
        initialVideoUrl: String? = null,
        fallbackTitle: String? = null,
        fallbackUploader: String? = null,
        fallbackThumb: String? = null,
        resumeLocal: Boolean = true
    ) {
        val pid = playlistId.removePrefix("VL").trim()
        if (pid.isBlank()) return
        if (initialVideoUrl == null && !pid.startsWith("RD")) {
            showHistory = false
            accountPlaylist = AccountPlaylist(pid, fallbackTitle?.takeIf { it.isNotBlank() } ?: "Playlist", fallbackThumb.orEmpty())
            return
        }
        showHistory = false
        shortsMode = false
        resetQueueModes()
        activePlaylistId = pid
        activePlaylistTitle = fallbackTitle?.takeIf { it.isNotBlank() } ?: "Playlist"
        activePlaylistCount = null
        if (initialVideoUrl != null) {
            openUrl(initialVideoUrl, PendingVideo(initialVideoUrl, fallbackTitle.orEmpty(), fallbackUploader.orEmpty(), fallbackThumb), resumeLocal = resumeLocal)
        }
        playlistQueueJob?.cancel()
        playlistQueueJob = scope.launch {
            val page = try {
                if (!pid.startsWith("RD")) {
                    AccountLibrary.videos(AccountPlaylist(pid, fallbackTitle?.takeIf { it.isNotBlank() } ?: "Playlist", fallbackThumb.orEmpty()))
                } else null
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { null }
                ?.takeIf { it.videos.isNotEmpty() }
                ?: try { InnerTubePlayer.playlistPanel(initialVideoUrl?.let(::videoKey), pid) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { null }
            if (page != null && page.videos.isNotEmpty()) {
                val resolvedTitle = page.header?.title?.takeIf { it.isNotBlank() }
                    ?: page.videos.firstOrNull()?.playlistTitle?.takeIf { it.isNotBlank() }
                    ?: activePlaylistTitle
                    ?: "Playlist"
                val resolvedCount = page.header?.count?.takeIf { it.isNotBlank() } ?: "${page.videos.size} videos"
                activePlaylistTitle = resolvedTitle
                activePlaylistCount = resolvedCount
                queue = page.videos.map(::queuedItem)
                WatchHistory.rememberPlaylistVideos(
                    watchPrefs,
                    PlaylistRef(pid, resolvedTitle, resolvedCount, page.header?.owner.orEmpty()),
                    page.videos.map { it.url }
                )
                watchHistory = WatchHistory.read(watchPrefs)
                if (accountHistory.entries.isNotEmpty()) accountHistory.entries = WatchHistory.enrichAccountEntries(accountHistory.entries, watchPrefs)
                if (initialVideoUrl == null) {
                    val first = page.videos.first()
                    openUrl(first.url, PendingVideo(first.url, first.title, first.uploader, first.thumbnail.ifBlank { null }), resumeLocal = resumeLocal)
                }
            }
        }
    }
    // Riwayat: entri yang views lewat layar Shorts dibuka lagi di layar Shorts (bukan layar tonton biasa).
    fun openHistoryEntry(entry: WatchedVideo) {
        showHistory = false
        if (entry.isShort) {
            prepareShortsPlayback()
            val id = videoKey(entry.url)
            val item = StreamInfoItem(org.schabi.newpipe.extractor.ServiceList.YouTube.serviceId, "https://www.youtube.com/shorts/$id", entry.title, org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM).apply {
                isShortFormContent = true
                uploaderName = entry.uploader
                if (entry.thumbnail.isNotBlank()) thumbnails = listOf(org.schabi.newpipe.extractor.Image(entry.thumbnail, 720, 1280, org.schabi.newpipe.extractor.Image.ResolutionLevel.HIGH))
            }
            queue = listOf(item); shorts.index = 0; shorts.generation++; shorts.tabQueue = false; shorts.infiniteQueue = false; shorts.pendingSequenceParams = null; shorts.moreError = null; minimized = false; shortsMode = true
        } else if (!entry.playlistId.isNullOrBlank()) {
            playPlaylistContext(
                playlistId = entry.playlistId,
                initialVideoUrl = entry.url,
                fallbackTitle = entry.playlistTitle ?: entry.title,
                fallbackUploader = entry.uploader,
                fallbackThumb = entry.thumbnail.ifBlank { null },
                resumeLocal = true
            )
        } else {
            playlistQueueJob?.cancel()
            activePlaylistId = null; activePlaylistTitle = null; activePlaylistCount = null
            resetQueueModes()
            shortsMode = false; queue = emptyList(); openUrl(entry.url, PendingVideo(entry.url, entry.title, entry.uploader, entry.thumbnail.ifBlank { null }))
        }
    }
    fun openAccountHistoryEntry(entry: WatchedVideo) {
        if (entry.isShort) openHistoryEntry(entry)
        else if (!entry.playlistId.isNullOrBlank()) {
            playPlaylistContext(
                playlistId = entry.playlistId,
                initialVideoUrl = entry.url,
                fallbackTitle = entry.playlistTitle ?: entry.title,
                fallbackUploader = entry.uploader,
                fallbackThumb = entry.thumbnail.ifBlank { null },
                resumeLocal = false
            )
        } else {
            playlistQueueJob?.cancel()
            activePlaylistId = null; activePlaylistTitle = null; activePlaylistCount = null
            resetQueueModes()
            showHistory = false; shortsMode = false; queue = emptyList()
            openUrl(entry.url, PendingVideo(entry.url, entry.title, entry.uploader, entry.thumbnail.ifBlank { null }, resumePositionMs = entry.position.takeIf { it > 0L }), resumeLocal = true)
        }
    }
    /** Putar [video] dari playlist akun [collection] dengan [entries] sebagai antrean. Bila [shortsAsHistory], Short dibuka di layar Shorts. */
    fun playAccountPlaylist(collection: AccountPlaylist, entries: List<WatchedVideo>, video: WatchedVideo, shortsAsHistory: Boolean) {
        val pid = collection.id.removePrefix("VL")
        val resolvedTitle = entries.firstOrNull()?.playlistTitle?.takeIf { it.isNotBlank() } ?: collection.title
        val resolvedCount = "${entries.size} videos"
        WatchHistory.rememberPlaylistVideos(
            watchPrefs,
            PlaylistRef(pid, resolvedTitle, resolvedCount, entries.firstOrNull()?.uploader.orEmpty()),
            entries.map { it.url }
        )
        watchHistory = WatchHistory.read(watchPrefs)
        if (accountHistory.entries.isNotEmpty()) accountHistory.entries = WatchHistory.enrichAccountEntries(accountHistory.entries, watchPrefs)
        if (shortsAsHistory && video.isShort) {
            openHistoryEntry(video)
            return
        }
        playlistQueueJob?.cancel()
        activePlaylistId = pid
        activePlaylistTitle = resolvedTitle
        activePlaylistCount = resolvedCount
        resetQueueModes()
        showHistory = false; shortsMode = false; queue = entries.map(::queuedItem)
        openUrl(video.url, PendingVideo(video.url, video.title, video.uploader, video.thumbnail.ifBlank { null }), resumeLocal = false)
    }
    fun enqueueStream(item: StreamInfoItem, playNext: Boolean) {
        if (PlayerSettings.dualModeEnabled) {
            android.widget.Toast.makeText(context, "Queue isn't available in Dual mode", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        if (shortsMode) {
            android.widget.Toast.makeText(context, "Queue is available while watching regular videos", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val current = selected
        val pending = pendingVideo
        when {
            current == null && pending == null -> {
                stopInlinePlayback()
                shortsMode = false
                playlistQueueJob?.cancel(); playlistQueueJob = null
                activePlaylistId = null; activePlaylistTitle = null; activePlaylistCount = null
                resetQueueModes()
                queue = listOf(item)
                minimized = true
                miniState.show()
                scope.launch(start = CoroutineStart.UNDISPATCHED) { minimizeAnim.snapTo(1f) }
                openUrl(
                    item.url,
                    PendingVideo(
                        item.url,
                        item.name.orEmpty(),
                        item.uploaderName.orEmpty(),
                        item.thumbnails.maxByOrNull { it.width }?.url,
                        item.uploaderAvatars.lastOrNull()?.url
                    ),
                    keepMinimized = true
                )
                android.widget.Toast.makeText(context, "Added to queue", android.widget.Toast.LENGTH_SHORT).show()
            }
            current == null && pending != null -> {
                val pendingKey = videoKey(pending.url)
                if (videoKey(item.url) == pendingKey) {
                    android.widget.Toast.makeText(context, "This video is already playing", android.widget.Toast.LENGTH_SHORT).show()
                    return
                }
                val currentItem = queuedItem(WatchedVideo(pending.url, pending.title, pending.uploader, pending.thumbnail.orEmpty(), 0L))
                queue = enqueueHistoryVideo(pendingKey, queue, currentItem, item, playNext) { videoKey(it.url) }
                queueOriginalOrder = queueOriginalOrder?.let { orig ->
                    enqueueHistoryVideo(pendingKey, orig, currentItem, item, playNext) { videoKey(it.url) }
                }
                android.widget.Toast.makeText(context, if (playNext) "Playing next in queue" else "Added to queue", android.widget.Toast.LENGTH_SHORT).show()
            }
            current != null -> {
                val currentKey = videoKey(current.url)
                if (videoKey(item.url) == currentKey) {
                    android.widget.Toast.makeText(context, "This video is already playing", android.widget.Toast.LENGTH_SHORT).show()
                    return
                }
                val currentItem = queuedItem(
                    WatchedVideo(
                        current.url,
                        current.name.orEmpty(),
                        current.uploaderName.orEmpty(),
                        current.thumbnails.lastOrNull()?.url.orEmpty(),
                        0L,
                        duration = current.duration.coerceAtLeast(0L) * 1000L
                    )
                )
                queue = enqueueHistoryVideo(currentKey, queue, currentItem, item, playNext) { videoKey(it.url) }
                queueOriginalOrder = queueOriginalOrder?.let { orig ->
                    enqueueHistoryVideo(currentKey, orig, currentItem, item, playNext) { videoKey(it.url) }
                }
                android.widget.Toast.makeText(context, if (playNext) "Playing next in queue" else "Added to queue", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    val historyActions = HistoryActions(
        queue = { video, playNext -> enqueueStream(queuedItem(video), playNext) },
        watchLater = { video ->
            if (!YouTubeAuth.isLoggedIn) showLoginDialog = true
            else {
                val revision = YouTubeAuth.sessionRevision
                scope.launch {
                    val result = ShortsFeed.saveToWatchLater(videoKey(video.url), revision)
                    if (result == null && revision == YouTubeAuth.sessionRevision) Engagement.setWatchLater(videoKey(video.url), true)
                    android.widget.Toast.makeText(context, result ?: "Saved to Watch later", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        },
        save = { video -> if (!YouTubeAuth.isLoggedIn) showLoginDialog = true else savePlaylistVideoId = videoKey(video.url) },
        share = { video ->
            val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, video.url)
            runCatching { context.startActivity(Intent.createChooser(intent, "Share video")) }
                .onFailure { android.widget.Toast.makeText(context, "No app available to share", android.widget.Toast.LENGTH_SHORT).show() }
        },
        remove = { video ->
            if (!accountHistoryLoggedIn) {
                WatchHistory.remove(watchPrefs, video.url); watchHistory = WatchHistory.read(watchPrefs)
            } else {
                val matching = accountHistory.entries.filter { it.video == video }
                val entry = matching.singleOrNull()
                val token = entry?.removeToken
                if (token == null) android.widget.Toast.makeText(context, "YouTube did not provide a history removal action", android.widget.Toast.LENGTH_LONG).show()
                else scope.launch {
                    try {
                        AccountHistory.remove(token, accountHistorySession)
                        if (YouTubeAuth.sessionRevision == accountHistorySession) accountHistory.entries = accountHistory.entries.filterNot { it === entry }
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { android.widget.Toast.makeText(context, "Couldn't remove from YouTube history", android.widget.Toast.LENGTH_LONG).show() }
                }
            }
        },
        castScreen = {
            try { context.startActivity(Intent(android.provider.Settings.ACTION_CAST_SETTINGS)) }
            catch (_: Exception) { android.widget.Toast.makeText(context, "Cast is unavailable on this device", android.widget.Toast.LENGTH_SHORT).show() }
        },
    )
    fun StreamInfoItem.toWatchedVideo() = WatchedVideo(
        url = url,
        title = name,
        uploader = uploaderName.orEmpty(),
        thumbnail = thumbnails.lastOrNull()?.url.orEmpty(),
        position = 0L
    )
    val channelVideoActions = ChannelVideoActions(
        onCast = historyActions.castScreen,
        onPlayNextInQueue = { stream -> historyActions.queue(stream.toWatchedVideo(), true) },
        onPlayLastInQueue = { stream -> historyActions.queue(stream.toWatchedVideo(), false) },
        onSaveToWatchLater = { stream -> historyActions.watchLater(stream.toWatchedVideo()) },
        onSaveToPlaylist = { stream -> historyActions.save(stream.toWatchedVideo()) },
        onDownload = { stream ->
            scope.launch {
                android.widget.Toast.makeText(context, "Preparing download options...", android.widget.Toast.LENGTH_SHORT).show()
                try {
                    val resolved = withTimeoutOrNull(20_000) { VideoRepository.resolve(stream.url, context) }
                    if (resolved != null) {
                        channelDownloadTarget = resolved
                    } else {
                        android.widget.Toast.makeText(context, "Could not load download formats", android.widget.Toast.LENGTH_SHORT).show()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    android.widget.Toast.makeText(context, "Could not load download formats", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        },
        onShare = { stream -> historyActions.share(stream.toWatchedVideo()) }
    )
    val channelPlaylistActions = ChannelPlaylistActions(
        onPlayNextInQueue = { playlistItem ->
            val current = selected
            if (current == null && !shortsMode) {
                openPlaylist(playlistItem.url)
            } else if (current == null || shortsMode) {
                android.widget.Toast.makeText(context, "Queue is available while watching a video", android.widget.Toast.LENGTH_SHORT).show()
            } else {
                scope.launch {
                    try {
                        val pl = VideoRepository.playlist(playlistItem.url)
                        val streams = pl.relatedItems.filterIsInstance<StreamInfoItem>()
                        if (streams.isNotEmpty()) {
                            val currentKey = videoKey(current.url)
                            val seeded = if (queue.any { videoKey(it.url) == currentKey }) queue else {
                                val currentItem = queuedItem(WatchedVideo(current.url, current.name.orEmpty(), current.uploaderName.orEmpty(), current.thumbnails.lastOrNull()?.url.orEmpty(), 0L, duration = current.duration.coerceAtLeast(0L) * 1000L))
                                listOf(currentItem)
                            }
                            val currentIdx = seeded.indexOfFirst { videoKey(it.url) == currentKey }.coerceAtLeast(0)
                            val updated = seeded.toMutableList()
                            val insertAt = (currentIdx + 1).coerceAtMost(updated.size)
                            updated.addAll(insertAt, streams)
                            queue = updated.distinctBy { videoKey(it.url) }
                            queueOriginalOrder = queueOriginalOrder?.let { orig ->
                                val origBase = if (orig.any { videoKey(it.url) == currentKey }) orig else listOf(seeded.first())
                                val origIdx = origBase.indexOfFirst { videoKey(it.url) == currentKey }.coerceAtLeast(0)
                                origBase.toMutableList().apply { addAll((origIdx + 1).coerceAtMost(size), streams) }.distinctBy { videoKey(it.url) }
                            }
                            android.widget.Toast.makeText(context, "Added ${streams.size} videos to play next", android.widget.Toast.LENGTH_SHORT).show()
                        } else {
                            android.widget.Toast.makeText(context, "Playlist is empty", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        android.widget.Toast.makeText(context, "Could not load playlist", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
        },
        onShare = { playlistItem ->
            val shareIntent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, playlistItem.url)
            runCatching { context.startActivity(Intent.createChooser(shareIntent, "Share playlist")) }
                .onFailure { android.widget.Toast.makeText(context, "No app available to share", android.widget.Toast.LENGTH_SHORT).show() }
        }
    )
    fun open(item: StreamInfoItem) {
        val meta = HomeFeed.metaOf(item.url)
        val listParam = runCatching { Uri.parse(item.url).getQueryParameter("list") }.getOrNull()?.takeIf { it.isNotBlank() }
        val short = item.isShortFormContent || (browse.channel != null && browse.channelTab == ChannelTabs.SHORTS)
        val isPlaylistCard = meta?.isPlaylist == true || listParam != null
        if (!short && PlayerSettings.dualModeEnabled && (!isPlaylistCard || InnerTubePlayer.videoIdOf(item.url) != null)) {
            openItemInDualMode(item)
            return
        }
        if (isPlaylistCard) {
            val pid = (meta?.playlistId ?: listParam.orEmpty()).removePrefix("VL")
            val vid = InnerTubePlayer.videoIdOf(item.url)
            playPlaylistContext(
                playlistId = pid,
                initialVideoUrl = vid?.let { "https://www.youtube.com/watch?v=$it" },
                fallbackTitle = meta?.playlistTitle?.takeIf { it.isNotBlank() } ?: item.name,
                fallbackUploader = item.uploaderName,
                fallbackThumb = item.thumbnails.maxByOrNull { it.width }?.url
            )
            return
        }
        val knownRef = if (!short && browse.playlist == null) {
            InnerTubePlayer.videoIdOf(item.url)?.let { WatchHistory.playlistRefForVideoId(it, watchPrefs) }
        } else null
        if (knownRef != null) {
            playPlaylistContext(
                playlistId = knownRef.playlistId,
                initialVideoUrl = item.url,
                fallbackTitle = knownRef.playlistTitle.ifBlank { item.name },
                fallbackUploader = item.uploaderName,
                fallbackThumb = item.thumbnails.maxByOrNull { it.width }?.url
            )
            return
        }
        val list = if (browse.playlist != null) browse.playlistItems.filterIsInstance<StreamInfoItem>()
            else if (short) (if (browse.channel != null) browse.channelItems else searchState.results).filterIsInstance<StreamInfoItem>().filter { it.isShortFormContent || (browse.channel != null && browse.channelTab == ChannelTabs.SHORTS) }
            else emptyList()
        if (short) {
            prepareShortsPlayback()
            // Shorts tidak lewat openUrl: pager menampilkan poster seketika, lalu ShortsResolver memuat dan memutar halaman yang aktif.
            val index = list.indexOfFirst { videoKey(it.url) == videoKey(item.url) }
            queue = if (index >= 0) list else listOf(item)
            shorts.index = index.coerceAtLeast(0)
            shorts.generation++
            shorts.tabQueue = false
            shorts.infiniteQueue = false
            shorts.pendingSequenceParams = null
            shorts.moreError = null
            minimized = false
            shortsMode = true
        } else {
            regularShortsBackup = null
            playlistQueueJob?.cancel()
            val currentPlaylist = browse.playlist
            if (currentPlaylist != null) {
                activePlaylistId = currentPlaylist.id?.removePrefix("VL")
                activePlaylistTitle = currentPlaylist.name
                activePlaylistCount = "${list.size} videos"
            } else {
                activePlaylistId = null; activePlaylistTitle = null; activePlaylistCount = null
            }
            resetQueueModes()
            queue = list
            shortsMode = false
            val activeInline = inlineInfo
            if (activeInline != null && videoKey(activeInline.url) == videoKey(item.url) && player.playbackState != Player.STATE_IDLE) {
                inlineJob?.cancel(); inlineJob = null
                inlineCandidate = null
                inlineInfo = null
                chaptersOpen = false
                playerLocked = false
                player.volume = 1f
                player.setAudioAttributes(AudioAttributes.DEFAULT, true)
                if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                player.playWhenReady = true
                // Lift the 720p inline preview cap to the user's watch resolution preference.
                val inlinePos = player.currentPosition.coerceAtLeast(0L)
                if (trackState.quality == null && trackState.qualityMode == "auto") {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setMaxVideoSize(Int.MAX_VALUE, maxVideoHeight)
                        .build()
                } else if (maxVideoHeight > 720 && trackState.quality != null && trackState.qualityMode == "auto") {
                    val (targetStream, targetAudio) = pickStreams(activeInline, maxVideoHeight)
                    if (targetStream != null && targetStream.content != trackState.quality?.content) {
                        trackState.playQuality(player, context, maxVideoHeight, activeInline, targetStream, targetAudio, inlinePos, true)
                        trackState.selectedAudio = targetAudio
                    }
                }
                selected = activeInline
                minimized = false
                pendingVideo = null
                if (!activeInline.isOngoingLive()) {
                    val nextIndex = queue.indexOfFirst { videoKey(it.url) == videoKey(activeInline.url) }
                    val nextUrl = (if (nextIndex >= 0) queue.getOrNull(nextIndex + 1) else null)?.url
                        ?: activeInline.relatedItems.filterIsInstance<StreamInfoItem>().firstOrNull { it.url != activeInline.url }?.url
                    nextUrl?.let { VideoRepository.prefetch(it, context) }
                }
                return
            }
            stopInlinePlayback()
            val meta = HomeFeed.metaOf(item.url)
            val initialResume = meta?.resumePositionMs?.takeIf { it > 0L }
                ?: if (meta != null && meta.progressPercent in 1..98 && item.duration > 0) {
                    (meta.progressPercent / 100.0 * item.duration * 1000L).toLong()
                } else null
            openUrl(item.url, PendingVideo(item.url, item.name.orEmpty(), item.uploaderName.orEmpty(), item.thumbnails.maxByOrNull { it.width }?.url, item.uploaderAvatars.lastOrNull()?.url, resumePositionMs = initialResume))
        }
    }
    fun openShortsShelf(cards: List<ShortsCard>, index: Int) {
        val items = cards.mapNotNull { card ->
            if (card.videoId.length != 11) null
            else StreamInfoItem(
                org.schabi.newpipe.extractor.ServiceList.YouTube.serviceId,
                "https://www.youtube.com/shorts/${card.videoId}",
                card.title,
                org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM
            ).apply {
                isShortFormContent = true
                if (card.thumbnailUrl.isNotBlank()) {
                    thumbnails = listOf(org.schabi.newpipe.extractor.Image(card.thumbnailUrl, 720, 1280, org.schabi.newpipe.extractor.Image.ResolutionLevel.HIGH))
                }
            }
        }
        if (items.isEmpty()) return
        prepareShortsPlayback()
        val seedSeq = cards.getOrNull(index)?.sequenceParams?.takeIf { it.isNotBlank() }
            ?: cards.firstOrNull { it.sequenceParams.isNotBlank() }?.sequenceParams
        queue = items
        shorts.index = index.coerceIn(0, items.size - 1)
        shorts.generation++
        shorts.tabQueue = false
        shorts.infiniteQueue = true
        shorts.fromFeed = true
        shorts.seqNext = null
        shorts.pendingSequenceParams = seedSeq
        shorts.page = null
        shorts.topicIndex = 0
        shorts.moreError = null
        minimized = false
        shortsMode = true
    }
    // Menekan tab Shorts langsung membuka layar Shorts (kosong + spinner); antrean diisi dari feed begitu siap.
    LaunchedEffect(mainTab, shorts.request, YouTubeAuth.sessionRevision) {
        if (mainTab != "shorts") return@LaunchedEffect
        minimized = false
        shortsMode = true; shorts.tabQueue = true; shorts.infiniteQueue = false; shorts.pendingSequenceParams = null
        queue = emptyList(); shorts.index = 0; shorts.generation++
        shorts.loading = true
        shorts.error = null
        shorts.page = null; shorts.moreError = null; shorts.topicIndex = 0; shorts.seqNext = null; shorts.fromFeed = false
        try {
            // Sumber utama: urutan Shorts YouTube (reel_watch_sequence). Urutan dari server dipertahankan; pencarian "shorts" hanya cadangan.
            // Short pembuka ditampilkan dan mulai di-resolve begitu diketahui, paralel dengan permintaan urutan.
            var seedShown = false
            val feed = try {
                ShortsFeed.start { seed -> withContext(Dispatchers.Main) { if (queue.isEmpty()) { queue = listOf(seed); seedShown = true } } }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            val feedItems = feed?.items.orEmpty().filter { it.url !in hidden.videos }.distinctBy { videoKey(it.url) }
            if (feedItems.isNotEmpty()) {
                shorts.fromFeed = true
                shorts.seqNext = feed?.next
                queue = feedItems
            } else if (seedShown) {
                shorts.fromFeed = false // pertahankan Short pembuka; antrean diisi dari pencarian saat tinggal sedikit
            } else {
                var page = VideoRepository.searchPage("shorts")
                val found = mutableListOf<StreamInfoItem>()
                var attempts = 0
                while (true) {
                    found += page.items.filterIsInstance<StreamInfoItem>().filter { it.isShortFormContent || it.url.contains("/shorts/") }
                    attempts++
                    if (found.size >= 10 || page.next == null || attempts >= 3) break
                    page = VideoRepository.moreSearch(page)
                }
                shorts.page = page
                queue = HomeRecommendations.rank(found.distinctBy { videoKey(it.url) }, watchHistory, hidden.videos, hidden.channels)
            }
            if (queue.isEmpty()) shorts.error = "Shorts are unavailable. Try again."
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { shorts.error = "Failed to load Shorts: ${e.message ?: "try again"}" }
        finally { shorts.loading = false }
    }
    // Siapkan halaman pertama Shorts selagi pengguna di beranda, supaya menekan tab Shorts tidak menunggu jaringan.
    LaunchedEffect(Unit) {
        delay(4000)
        if (mainTab == "shorts") return@LaunchedEffect
        ShortsFeed.warm()?.items?.take(2)?.forEach { shortsResolver.prefetch(it.url) }
    }
    // Memutar halaman yang sedang aktif di pager. Audio lama dihentikan seketika saat halaman bergeser;
    // bila Short sudah siap di preloader, mulai hampir instan; selain itu debounce singkat untuk scroll cepat.
    LaunchedEffect(shortsMode, shorts.index, shorts.generation, shorts.retry, queue.firstOrNull()?.url) {
        if (!shortsMode) return@LaunchedEffect
        val item = queue.getOrNull(shorts.index) ?: return@LaunchedEffect
        val targetKey = videoKey(item.url)
        if (selected?.let { videoKey(it.url) } == targetKey && player.currentMediaItem?.mediaId == targetKey) {
            player.playWhenReady = true
            return@LaunchedEffect
        }
        player.pause()
        val cached = shortsResolver.info(item.url)
        val preloadedReady = cached != null && shortsPreloader.isReady(targetKey)
        delay(when {
            preloadedReady -> 20L
            cached != null -> 60L
            else -> 110L
        })
        if (!shortsMode || queue.getOrNull(shorts.index)?.let { videoKey(it.url) } != targetKey) return@LaunchedEffect
        try {
            val info = cached ?: shortsResolver.await(item.url)
            if (shortsMode && queue.getOrNull(shorts.index)?.let { videoKey(it.url) } == targetKey) {
                val previous = selected
                val prevPos = player.currentPosition.coerceAtLeast(0L)
                val prevDur = player.duration
                startShort(info)
                if (previous != null && videoKey(previous.url) != targetKey) {
                    saveShortPositionAsync(previous, prevPos, prevDur)
                }
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { shortsResolver.fail(item.url, e.message ?: "failed to load") }
    }
    // Preload paralel (+1 saja, target 3 detik) ke RAM + disk cache begitu StreamInfo selesai di-resolve,
    // tanpa menunggu Short sekarang selesai di-buffer oleh ExoPlayer.
    val nextShort1 = if (shortsMode) queue.getOrNull(shorts.index + 1)?.let { shortsResolver.info(it.url) } else null
    LaunchedEffect(shortsMode, shorts.index, nextShort1?.url, maxVideoHeight) {
        if (!shortsMode) {
            shortsPreloader.clear()
            return@LaunchedEffect
        }
        if (nextShort1 == null) {
            shortsPreloader.retain(emptySet())
            return@LaunchedEffect
        }
        shortsPreloader.retain(setOf(videoKey(nextShort1.url)))
        shortsPreloader.preload(nextShort1, maxVideoHeight)
    }
    // Siapkan Short di sekitar halaman aktif selagi yang sekarang diputar, dan batalkan prefetch di luar jendela aktif.
    // Metadata HTML (`fetchMeta`) hanya diambil untuk halaman aktif (0) dan +1 agar hemat CPU & jaringan.
    LaunchedEffect(shortsMode, shorts.index, queue.size) {
        if (!shortsMode) {
            shortsResolver.retainWindow(emptyList())
            return@LaunchedEffect
        }
        val window = listOf(0, 1, 2, -1).mapNotNull { offset -> queue.getOrNull(shorts.index + offset)?.url }
        val metaWindow = listOf(0, 1).mapNotNull { offset -> queue.getOrNull(shorts.index + offset)?.url }
        shortsResolver.retainWindow(window, metaWindow)
        delay(100L)
        for (offset in intArrayOf(0, 1, 2, -1)) {
            queue.getOrNull(shorts.index + offset)?.let {
                shortsResolver.prefetch(it.url, includeMeta = offset == 0 || offset == 1)
            }
        }
    }
    // Isi ulang antrean Shorts (tab Shorts maupun Shorts yang dibuka dari Home/Subs) saat sisa halaman tinggal sedikit.
    val shortsNeedMore = shortsMode && (shorts.tabQueue || shorts.infiniteQueue) && queue.isNotEmpty() && queue.size - shorts.index <= 4
    LaunchedEffect(shortsNeedMore, queue.size, shorts.moreRequest, YouTubeAuth.sessionRevision) {
        if (!shortsNeedMore) return@LaunchedEffect
        shorts.moreLoading = true
        shorts.moreError = null
        try {
            val existing = queue.mapTo(mutableSetOf()) { videoKey(it.url) }
            val found = mutableListOf<StreamInfoItem>()
            var fromFeed = false
            if (shorts.fromFeed) {
                var feedAttempts = 0
                try {
                    val seqParams = shorts.pendingSequenceParams
                    if (shorts.seqNext == null && !seqParams.isNullOrBlank()) {
                        shorts.pendingSequenceParams = null
                        val seeded = ShortsFeed.fromSequenceParams(seqParams)
                        shorts.seqNext = seeded.next
                        found += seeded.items.filter { it.url !in hidden.videos && existing.add(videoKey(it.url)) }
                    } else if (shorts.seqNext == null && !shorts.tabQueue) {
                        shorts.pendingSequenceParams = null
                        val started = ShortsFeed.start()
                        shorts.seqNext = started.next
                        found += started.items.filter { it.url !in hidden.videos && existing.add(videoKey(it.url)) }
                    }
                    while (found.isEmpty() && feedAttempts < 3) {
                        val token = shorts.seqNext ?: break
                        val feed = ShortsFeed.more(token)
                        shorts.seqNext = feed.next
                        found += feed.items.filter { it.url !in hidden.videos && existing.add(videoKey(it.url)) }
                        feedAttempts++
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { /* jatuh ke pencarian untuk putaran ini; token feed tetap disimpan untuk dicoba lagi */ }
                if (found.isNotEmpty()) fromFeed = true else if (shorts.seqNext == null && shorts.pendingSequenceParams == null) shorts.fromFeed = false
            }
            var page = shorts.page
            var attempts = 0
            while (found.isEmpty() && attempts < 4) {
                page = if (page?.next != null) VideoRepository.moreSearch(page) else {
                    val topic = HomeRecommendations.query(watchHistory, topics, shorts.topicIndex++, searchHistory.terms)
                    VideoRepository.searchPage("$topic shorts")
                }
                found += page.items.filterIsInstance<StreamInfoItem>().filter {
                    (it.isShortFormContent || it.url.contains("/shorts/")) && existing.add(videoKey(it.url))
                }
                attempts++
            }
            shorts.page = page
            val additions = if (fromFeed) found.toList() else HomeRecommendations.rank(found, watchHistory, hidden.videos, hidden.channels)
            queue = queue + additions
            if (additions.isEmpty()) shorts.moreError = "No new Shorts. Tap to try again."
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { shorts.moreError = "Failed to load Shorts. Tap to try again." }
        finally { shorts.moreLoading = false }
    }
    fun nextItem(info: StreamInfo): StreamInfoItem? {
        val key = videoKey(info.url)
        val inQueue = queue.any { videoKey(it.url) == key }
        return if (inQueue) nextQueueItemForAdvance(queue, key, queueLoopMode) { videoKey(it.url) }
        else info.relatedItems.filterIsInstance<StreamInfoItem>().firstOrNull { it.url != info.url }
    }
    val currentMinimized = rememberUpdatedState(minimized)
    val currentOpen = rememberUpdatedState<(String) -> Unit> { openUrl(it, keepMinimized = currentMinimized.value) }
    val currentSelected = rememberUpdatedState(selected)
    val currentInlineInfo = rememberUpdatedState(inlineInfo)
    val currentAutoplay = rememberUpdatedState(autoplay)
    val currentShortsMode = rememberUpdatedState(shortsMode)
    val currentPending = rememberUpdatedState(pendingVideo)
    val currentMaxVideoHeight = rememberUpdatedState(maxVideoHeight)
    val currentQueue = rememberUpdatedState(queue)
    val currentQueueLoopMode = rememberUpdatedState(queueLoopMode)
    val currentRecover = rememberUpdatedState<(StreamInfo) -> Unit> { recoverShort(it) }
    val currentRefreshForbidden = rememberUpdatedState<suspend (StreamInfo, Long, Boolean) -> Unit> { old, position, play ->
        VideoRepository.evict(old.url)
        val fresh = kotlinx.coroutines.withTimeout(30_000L) { VideoRepository.resolve(old.url, context) }
        if (currentSelected.value?.let { videoKey(it.url) } == videoKey(old.url) && !currentShortsMode.value && currentPending.value == null) {
            val targetPos = if (fresh.isOngoingLive()) 0L else position
            trackState.playQuality(player, context, maxVideoHeight, fresh, trackState.quality, trackState.selectedAudio, targetPos, player.playWhenReady, trackState.forceDirectPlayback)
            selected = fresh
        }
    }
    var refreshingPlaybackKey by remember { mutableStateOf<String?>(null) }
    var playbackRefreshJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun refreshPlayback(info: StreamInfo, position: Long, play: Boolean) {
        val key = videoKey(info.url)
        if (playbackRefreshJob?.isActive == true && refreshingPlaybackKey == key) return
        playbackRefreshJob?.cancel()
        player.playWhenReady = play
        refreshingPlaybackKey = key
        playbackRefreshJob = scope.launch {
            try {
                retryPlaybackRecovery(stillCurrent = {
                    currentSelected.value?.let { videoKey(it.url) } == key && !currentShortsMode.value && currentPending.value == null
                }) {
                    try {
                        currentRefreshForbidden.value(info, position, player.playWhenReady)
                        kotlinx.coroutines.withTimeoutOrNull(20_000L) { awaitPlaybackReady(player, key) } == true
                    } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
                        false
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        android.util.Log.w("FlufPlayback", "refresh retry cause=${e.javaClass.simpleName}")
                        false
                    }
                }
            } finally {
                if (refreshingPlaybackKey == key) refreshingPlaybackKey = null
            }
        }
    }
    LaunchedEffect(selected?.let { videoKey(it.url) }, shortsMode, pendingVideo != null) {
        if (refreshingPlaybackKey != null && (refreshingPlaybackKey != selected?.let { videoKey(it.url) } || shortsMode || pendingVideo != null)) {
            playbackRefreshJob?.cancel()
            refreshingPlaybackKey = null
        }
    }
    DisposableEffect(player) {
        var lastLiveRecoveryKey: String? = null
        var lastLiveRecoveryAt = 0L
        var lastLiveDashKey: String? = null
        var lastLiveDashWindowStartAt = 0L
        var liveDashReprepareCount = 0
        var liveDashRefreshCount = 0
        var readyMediaId: String? = null
        var restartedOvershootKey: String? = null
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED || mediaItem?.mediaId != readyMediaId) {
                    readyMediaId = null
                    restartedOvershootKey = null
                }
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                // Shorts berhenti di akhir item (pauseAtEndOfMediaItems) agar tidak lompat ke item yang sudah di-buffer; ulang dari awal.
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM && currentShortsMode.value) {
                    player.seekTo(player.currentMediaItemIndex, 0L); player.playWhenReady = true
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                if (currentPending.value != null) return
                val info = currentSelected.value
                val liveInfo = info ?: currentInlineInfo.value
                val forbidden = generateSequence<Throwable>(error) { it.cause }.take(8).any {
                    (it as? androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)?.responseCode == 403
                }
                // Window DVR bergeser. Jika posisi jatuh di belakang window, ExoPlayer melempar
                // BehindLiveWindowException; pulihkan ke live edge, jangan biarkan pemutar mati.
                if (liveInfo != null && (player.isCurrentMediaItemLive || liveInfo.isOngoingLive()) && error.causedByBehindLiveWindow()) {
                    val key = videoKey(liveInfo.url)
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (lastLiveRecoveryKey != key || now - lastLiveRecoveryAt > 30_000L) {
                        lastLiveRecoveryKey = key
                        lastLiveRecoveryAt = now
                        val wasPlaying = player.playWhenReady
                        player.seekToDefaultPosition()
                        player.prepare()
                        if (wasPlaying) player.play()
                        return
                    }
                }
                // Pulihkan live DASH dulu (re-sync live edge / refresh URL) sebelum fallback permanen ke HLS agar 2K/4K tidak hilang karena gangguan sesaat.
                if (liveInfo != null && liveInfo.isOngoingLive() && !currentShortsMode.value &&
                    trackState.activeManifest == PlaybackManifest.DASH
                ) {
                    val key = videoKey(liveInfo.url)
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (lastLiveDashKey != key || now - lastLiveDashWindowStartAt > 120_000L) {
                        lastLiveDashKey = key
                        lastLiveDashWindowStartAt = now
                        liveDashReprepareCount = 0
                        liveDashRefreshCount = 0
                    }
                    when (
                        decideLiveDashRecoveryAction(
                            isForbidden = forbidden,
                            isRecoverableError = isLiveDashRecoverableError(error),
                            canRefreshSource = info != null,
                            hasHlsFallback = !liveInfo.hlsUrl.isNullOrBlank(),
                            reprepareAttemptsInWindow = liveDashReprepareCount,
                            refreshAttemptsInWindow = liveDashRefreshCount,
                        )
                    ) {
                        LiveDashErrorAction.REPREPARE_LIVE_EDGE -> {
                            liveDashReprepareCount++
                            android.util.Log.w("FlufPlayback", "live DASH transient error (${error.errorCodeName}); re-preparing at live edge")
                            val wasPlaying = player.playWhenReady
                            player.seekToDefaultPosition()
                            player.prepare()
                            if (wasPlaying) player.play()
                            return
                        }
                        LiveDashErrorAction.REFRESH_SOURCE -> {
                            liveDashRefreshCount++
                            android.util.Log.w("FlufPlayback", "live DASH error (${error.errorCodeName}); refreshing DASH URLs")
                            refreshPlayback(info!!, 0L, player.playWhenReady)
                            return
                        }
                        LiveDashErrorAction.FALLBACK_TO_HLS -> {
                            if (trackState.liveDashFallbackVideoKey != key) {
                                playbackRefreshJob?.cancel()
                                refreshingPlaybackKey = null
                                trackState.liveDashFallbackVideoKey = key
                                val targetMaxHeight = if (info != null) currentMaxVideoHeight.value else currentMaxVideoHeight.value.coerceAtMost(720)
                                android.util.Log.w("FlufPlayback", "live DASH error (${error.errorCodeName}); falling back to HLS")
                                trackState.playQuality(player, context, targetMaxHeight, liveInfo, null, trackState.selectedAudio, 0L, player.playWhenReady)
                                return
                            }
                        }
                        null -> Unit
                    }
                }
                if (info != null && info.isOngoingLive() && !currentShortsMode.value && forbidden) {
                    refreshPlayback(info, 0L, player.playWhenReady)
                    return
                }
                // URL stream di cache bisa ditolak server; buang agar percobaan berikutnya resolve ulang.
                liveInfo?.let { VideoRepository.evict(it.url) }
                if (currentShortsMode.value) info?.let { currentRecover.value(it) }
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    readyMediaId = player.currentMediaItem?.mediaId
                    return
                }
                if (state == Player.STATE_IDLE) {
                    readyMediaId = null
                    return
                }
                if (currentPending.value != null) return
                val info = currentSelected.value ?: return
                if (state == Player.STATE_ENDED && currentShortsMode.value) {
                    player.seekTo(player.currentMediaItemIndex, 0L); player.play()
                } else if (state == Player.STATE_ENDED) {
                    val currentKey = videoKey(info.url)
                    if (player.currentMediaItem?.mediaId != currentKey) return
                    if (readyMediaId != currentKey) {
                        val dur = player.duration
                        if (dur > 0L && player.currentPosition >= dur && restartedOvershootKey != currentKey) {
                            restartedOvershootKey = currentKey
                            player.seekTo(0L)
                            player.play()
                        }
                        return
                    }
                    if (currentQueueLoopMode.value == QueueLoopMode.ONE) {
                        player.seekTo(0L)
                        player.play()
                        return
                    }
                    val list = currentQueue.value
                    val inQueue = list.any { videoKey(it.url) == currentKey }
                    val next = if (inQueue) {
                        nextQueueItemForAdvance(list, currentKey, currentQueueLoopMode.value) { videoKey(it.url) }
                    } else if (currentAutoplay.value) {
                        info.relatedItems.filterIsInstance<StreamInfoItem>().firstOrNull { it.url != info.url }
                    } else null
                    if (next != null) {
                        PlaybackSessionHost.keepForegroundDuringTransition = PlayerSettings.backgroundPlayback
                        player.setPlaybackSpeed(1f)
                        currentOpen.value(next.url)
                    }
                }
            }
        }
        player.addListener(listener)
        onDispose { playbackRefreshJob?.cancel(); player.removeListener(listener) }
    }
    LaunchedEffect(
        selected?.url,
        shortsMode,
        queue,
        queueLoopMode,
        autoplay,
        PlayerSettings.backgroundPlayback,
        PlayerSettings.dualModeEnabled,
        dualWatchOpen,
        dualController.model.focusedSlot,
        dualController.model.slot1.info?.url,
        dualController.model.slot2.info?.url,
        dualController.secondaryAllocated,
    ) {
        val dualSlotInfo = if (PlayerSettings.dualModeEnabled) {
            dualController.model.slotOf(dualController.model.focusedSlot).info
        } else null
        val dualSlotPlayer = if (PlayerSettings.dualModeEnabled && dualController.model.focusedSlot == 2) {
            PlaybackSessionHost.currentSecondaryPlayer() ?: player
        } else player
        val info = if (PlayerSettings.dualModeEnabled) dualSlotInfo else selected
        val activeTargetPlayer = if (PlayerSettings.dualModeEnabled) dualSlotPlayer else player
        if (info != null && !shortsMode) {
            if (PlayerSettings.backgroundPlayback &&
                android.os.Build.VERSION.SDK_INT >= 33 &&
                !askedNotificationPermission &&
                pendingNotificationDownload == null &&
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                askedNotificationPermission = true
                notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
            PlaybackSessionHost.setTarget(
                PlaybackSessionHost.Target(
                    tag = "online",
                    player = activeTargetPlayer,
                    hasNext = {
                        if (PlayerSettings.dualModeEnabled) {
                            val slotInfo = dualController.model.slotOf(dualController.model.focusedSlot).info
                            return@Target slotInfo?.let { info ->
                                info.relatedItems.filterIsInstance<StreamInfoItem>().firstOrNull { it.url != info.url && !it.isShortFormContent }
                            } != null
                        }
                        val active = currentSelected.value ?: return@Target false
                        val list = currentQueue.value
                        val activeKey = videoKey(active.url)
                        val inQueue = list.any { videoKey(it.url) == activeKey }
                        if (inQueue) nextQueueItemForAdvance(list, activeKey, currentQueueLoopMode.value) { videoKey(it.url) } != null
                        else currentAutoplay.value && active.relatedItems.filterIsInstance<StreamInfoItem>().any { it.url != active.url }
                    },
                    hasPrevious = {
                        if (PlayerSettings.dualModeEnabled) return@Target dualController.canGoBack(dualController.model.focusedSlot)
                        val active = currentSelected.value ?: return@Target false
                        previousQueueItem(currentQueue.value, videoKey(active.url), currentQueueLoopMode.value) { videoKey(it.url) } != null
                    },
                    onNext = {
                        if (PlayerSettings.dualModeEnabled) {
                            val slotId = dualController.model.focusedSlot
                            val slotInfo = dualController.model.slotOf(slotId).info
                            val next = slotInfo?.let { info ->
                                info.relatedItems.filterIsInstance<StreamInfoItem>().firstOrNull { it.url != info.url && !it.isShortFormContent }
                            }
                            if (next != null) {
                                dualController.loadIntoSlot(
                                    slotId = slotId,
                                    item = next,
                                    context = context,
                                    scope = scope,
                                    maxVideoHeight = latestDualMaxVideoHeight,
                                    primary = player,
                                    secondaryProvider = { PlaybackSessionHost.obtainSecondaryPlayer(context) },
                                )
                            }
                            return@Target
                        }
                        val active = currentSelected.value ?: return@Target
                        val list = currentQueue.value
                        val activeKey = videoKey(active.url)
                        val inQueue = list.any { videoKey(it.url) == activeKey }
                        val next = if (inQueue) nextQueueItemForAdvance(list, activeKey, currentQueueLoopMode.value) { videoKey(it.url) }
                        else active.relatedItems.filterIsInstance<StreamInfoItem>().firstOrNull { it.url != active.url }
                        if (next != null) {
                            PlaybackSessionHost.keepForegroundDuringTransition = PlayerSettings.backgroundPlayback
                            currentOpen.value(next.url)
                        }
                    },
                    onPrevious = {
                        if (PlayerSettings.dualModeEnabled) {
                            dualController.previousInSlot(
                                slotId = dualController.model.focusedSlot,
                                context = context,
                                scope = scope,
                                maxVideoHeight = latestDualMaxVideoHeight,
                                primary = player,
                                secondaryProvider = { PlaybackSessionHost.obtainSecondaryPlayer(context) },
                            )
                            return@Target
                        }
                        val active = currentSelected.value ?: return@Target
                        val prev = previousQueueItem(currentQueue.value, videoKey(active.url), currentQueueLoopMode.value) { videoKey(it.url) }
                        if (prev != null) {
                            PlaybackSessionHost.keepForegroundDuringTransition = PlayerSettings.backgroundPlayback
                            currentOpen.value(prev.url)
                        }
                    },
                    onClose = {
                        if (PlayerSettings.dualModeEnabled) PlaybackSessionHost.pauseAllOnlinePlayers()
                        else activeTargetPlayer.pause()
                    },
                    contentIntent = { ctx ->
                        Intent(ctx, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    },
                )
            )
            PlaybackSessionHost.syncService(context)
        } else if (PlaybackSessionHost.activeTarget?.tag == "online") {
            PlaybackSessionHost.setTarget(null)
            PlaybackSessionHost.syncService(context)
        }
    }
    LaunchedEffect(selected, activePlaylistId, YouTubeAuth.sessionRevision, YouTubeAuth.isLoggedIn, PlaybackTracker.settingsRevision, PlayerSettings.dualModeEnabled, shortsMode, dualController.model.focusedSlot, dualController.model.slotOf(dualController.model.focusedSlot).info?.url, dualController.secondaryAllocated) {
        if (PlayerSettings.dualModeEnabled && !shortsMode) {
            val dualInfo = dualController.model.slotOf(dualController.model.focusedSlot).info
            val dualPlayer = if (dualController.model.focusedSlot == 2) PlaybackSessionHost.currentSecondaryPlayer() else player
            if (dualInfo != null && dualPlayer != null) {
                PlaybackTracker.start(videoKey(dualInfo.url), dualInfo.duration, context, null, { dualPlayer.isPlaying }) { dualPlayer.currentPosition }
            } else {
                PlaybackTracker.stop()
            }
            return@LaunchedEffect
        }
        val info = selected
        if (info != null) {
            PlaybackTracker.start(videoKey(info.url), info.duration, context, activePlaylistId, { player.isPlaying }) { player.currentPosition }
        } else {
            PlaybackTracker.stop()
        }
    }
    DisposableEffect(player) { onDispose { PlaybackTracker.stop(sendFinal = false) } }
    LaunchedEffect(selected) {
        var lastSavedPos = -1L
        while (selected != null) {
            delay(if (player.isPlaying) 5000L else 10_000L)
            selected?.let { info ->
                val pos = player.currentPosition.coerceAtLeast(0L)
                if (pos != lastSavedPos) {
                    lastSavedPos = pos
                    WatchHistory.recordPlaybackPosition(
                        watchPrefs,
                        info.url,
                        pos,
                        player.duration
                    )
                }
            }
        }
    }
    LaunchedEffect(PlayerSettings.dualModeEnabled, dualController.model.slot1.info?.url) {
        val info = dualController.model.slot1.info
        if (!PlayerSettings.dualModeEnabled || info == null) return@LaunchedEffect
        saveDualSlotPosition(1)
        var lastSavedPos = -1L
        while (true) {
            delay(5000L)
            if (!PlayerSettings.dualModeEnabled || dualController.model.slot1.info?.url != info.url) break
            if (shortsMode) continue
            val pos = player.currentPosition.coerceAtLeast(0L)
            if (pos != lastSavedPos) {
                lastSavedPos = pos
                WatchHistory.recordPlaybackPosition(watchPrefs, info.url, pos, player.duration)
            }
        }
    }
    LaunchedEffect(PlayerSettings.dualModeEnabled, dualController.model.slot2.info?.url) {
        val info = dualController.model.slot2.info
        if (!PlayerSettings.dualModeEnabled || info == null) return@LaunchedEffect
        saveDualSlotPosition(2)
        var lastSavedPos = -1L
        while (true) {
            delay(5000L)
            if (!PlayerSettings.dualModeEnabled || dualController.model.slot2.info?.url != info.url) break
            val slotPlayer = PlaybackSessionHost.currentSecondaryPlayer() ?: continue
            val pos = slotPlayer.currentPosition.coerceAtLeast(0L)
            if (pos != lastSavedPos) {
                lastSavedPos = pos
                WatchHistory.recordPlaybackPosition(watchPrefs, info.url, pos, slotPlayer.duration)
            }
        }
    }
    fun openLink(info: StreamInfo, url: String) {
        timestampSeconds(url, info.id)?.let { seconds -> player.seekTo(seconds * 1000L); player.play(); return }
        val uri = runCatching { Uri.parse(if (url.startsWith("/")) "https://www.youtube.com$url" else url) }.getOrNull() ?: return
        val host = uri.host.orEmpty()
        val path = uri.path.orEmpty()
        val listId = uri.getQueryParameter("list")?.takeIf { it.isNotBlank() }
        val vid = InnerTubePlayer.videoIdOf(uri.toString())
        when {
            host.contains("youtube.com") && path == "/playlist" && listId != null ->
                playPlaylistContext(listId, initialVideoUrl = null)
            (host.endsWith("youtu.be") || (host.contains("youtube.com") && path == "/watch")) && listId != null ->
                playPlaylistContext(listId, initialVideoUrl = vid?.let { "https://www.youtube.com/watch?v=$it" })
            host.endsWith("youtu.be") || (host.contains("youtube.com") && (path == "/watch" || path.startsWith("/shorts/") || path.startsWith("/live/"))) -> openUrl(uri.toString())
            host.contains("youtube.com") && (path.startsWith("/@") || path.startsWith("/channel/") || path.startsWith("/c/") || path.startsWith("/user/")) -> openChannel(uri.toString())
            else -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
        }
    }
    val homeCardActions = HomeCardActions(
        onLike = { item -> rateVideo(videoKey(item.url), item.uploaderUrl, 1) },
        onComments = { item ->
            homeCommentsLoading = true
            scope.launch {
                try {
                    val resolved = withTimeoutOrNull(20_000) { VideoRepository.resolve(item.url, context) }
                    if (resolved != null) homeComments = item to resolved
                    else android.widget.Toast.makeText(context, "Couldn't load comments", android.widget.Toast.LENGTH_SHORT).show()
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { android.widget.Toast.makeText(context, "Couldn't load comments", android.widget.Toast.LENGTH_SHORT).show() }
                finally { homeCommentsLoading = false }
            }
        },
        onSave = { item -> if (YouTubeAuth.isLoggedIn) savePlaylistVideoId = videoKey(item.url) else showLoginDialog = true },
    )
    // Kurva transisi minimize yang mulus sejak frame pertama; dibaca lewat lambda / sub-scope agar App() tidak recompose per frame.
    fun collapseOf(p: Float): Float = FastOutSlowInEasing.transform((p / 0.85f).coerceIn(0f, 1f))
    fun watchFadeOf(p: Float): Float = (p / 0.45f).coerceIn(0f, 1f)
    fun verticalProgressOf(p: Float): Float = p.coerceIn(0f, 1f)
    val isFullyMinimized by remember { derivedStateOf { minimizeAnim.value > .999f } }
    // Pertahankan WatchPageHost tetap mounted selama video aktif (skip placement saat full-minimized)
    // agar klik mini player -> Watch Screen instan 0 remount & tidak memicu refetch rekomendasi/komentar/engagement.
    val info = selected?.takeIf { pendingVideo == null }
    // Pertahankan Home Feed tetap terpasang di bawah Watch Screen agar tidak ada spike remount saat minimize dimulai
    // dan bottomNavShown / miniBottomClearance tetap stabil sepanjang animasi.
    val showingDualWatch = PlayerSettings.dualModeEnabled && dualWatchOpen && !shortsMode
    val showFeed = !showingDualWatch && !fullscreen && (!shortsMode || minimized)
    val channelClosed = !browse.isChannelOpen
    LaunchedEffect(channelClosed) {
        val saved = feedScrollBeforeChannel
        if (!channelClosed || saved == null) return@LaunchedEffect
        feedScrollBeforeChannel = null
        if (browse.playlist != null || searchState.mode) return@LaunchedEffect
        browseEnter.snapTo(0f)
        runCatching { gridState.scrollToItem(saved.first, saved.second) }
        browseEnter.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
    }
    val selectTab: (String) -> Unit = { tab ->
        if (tab == "search") {
            if (shortsMode && !minimized) closePlayer()
            else if (!shortsMode && selected == null && pendingVideo == null && !PlayerSettings.dualModeEnabled) restoreRegularWatchAfterShorts()
            if (mainTab == "shorts") mainTab = "home"
            searchState.active = true
        } else {
            if (tab != "shorts" && shortsMode && !minimized) closePlayer()
            else if (tab != "shorts" && !shortsMode && selected == null && pendingVideo == null && !PlayerSettings.dualModeEnabled) restoreRegularWatchAfterShorts()
            if (tab == "shorts" && mainTab != "shorts") {
                prepareShortsPlayback()
                // Masuk ke layar Shorts seketika (hitam + spinner); antrean diisi oleh efek pemuatan feed.
                minimized = false; shortsMode = true; shorts.tabQueue = true
                queue = emptyList(); shorts.index = 0; shorts.error = null; shorts.loading = true
            }
            mainTab = tab; showHistory = false; showSettings = false; accountPlaylist = null; searchState.mode = false; searchState.active = false; cancelChannelJobs(); browse.clearChannel(); browse.playlist = null; feedState.category = feedState.homeChipTitle; feedState.selectedChip = null; feedState.categoryItems = emptyList(); feedState.categoryEntries = emptyList(); feedState.categoryContinuation = null; error = null
        }
    }
    val offlineMini = OfflinePlaybackBridge.session
    LaunchedEffect(offlineMini?.player) {
        if (offlineMini != null) {
            if (PlayerSettings.dualModeEnabled) {
                dualWatchOpen = false
                PlaybackSessionHost.pauseAllOnlinePlayers()
            }
            closePlayer(restoreShortsBackup = false)
        }
    }
    val incoming = (context as? MainActivity)?.incomingVideo
    LaunchedEffect(incoming) {
        if (!incoming.isNullOrBlank()) {
            (context as? MainActivity)?.incomingVideo = null
            when {
                incoming.startsWith("flufplay-tab:") -> selectTab(incoming.substringAfter(':'))
                incoming.startsWith("flufplay-download:") -> {
                    requestedDownload = incoming.substringAfter(':')
                    openUrl(incoming.substringAfter(':'))
                }
                else -> {
                    val uri = runCatching { Uri.parse(incoming) }.getOrNull()
                    val path = uri?.path.orEmpty()
                    val listId = uri?.getQueryParameter("list")?.takeIf { it.isNotBlank() }
                    val vid = InnerTubePlayer.videoIdOf(incoming)
                    when {
                        path.startsWith("/channel/") || path.startsWith("/@") -> openChannel(incoming)
                        listId != null -> playPlaylistContext(listId, initialVideoUrl = vid?.let { "https://www.youtube.com/watch?v=$it" })
                        else -> openUrl(incoming)
                    }
                }
            }
        }
    }
    LaunchedEffect(requestedDownload, selected?.url) {
        val requested = requestedDownload
        val opened = selected
        if (requested != null && opened != null && videoKey(requested) == videoKey(opened.url)) {
            requestedDownload = null
            showDownloads = true
        }
    }
    if (inPip) AndroidView(
        factory = { ctx -> PlayerView(ctx).apply { useController = false } },
        update = {
            val pipTarget = ((context as? MainActivity)?.pipPlayer as? ExoPlayer) ?: player
            if (it.player !== pipTarget) it.player = pipTarget
        },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize().background(Color.Black)
    ) else Surface(modifier = Modifier.fillMaxSize(), color = Background) {
      BoxWithConstraints(Modifier.fillMaxSize()) {
        val wideWatch = isWideWatchLayout(maxWidth, maxHeight)
        val screenWidth = maxWidth
        val screenHeight = maxHeight
        val showTopTabs = showFeed && !searchState.active && browse.playlist == null && !browse.isChannelOpen && !searchState.mode && (mainTab == "home" || mainTab == "subscriptions")
        val allowTopBarCollapse = showTopTabs && screenWidth < 600.dp
        val isTabletWidth = LocalConfiguration.current.smallestScreenWidthDp >= 600
        val bottomNavAutoHide = rememberBottomNavAutoHideState(
            mainTab, searchState.active, searchState.mode,
            browse.channel?.info?.url ?: browse.pendingChannel?.url, browse.playlist?.id, feedState.category, showFeed
        )
        val bottomNavShown = showFeed && !searchState.active && !fullscreen && (isTabletWidth || bottomNavAutoHide.visible)
        val miniBottomClearance = if (bottomNavShown) 57.dp else 0.dp
        val density = LocalDensity.current
        val topBarHeightDp = 52.dp
        val topBarHeightPx = with(density) { topBarHeightDp.toPx() }
        var topBarOffsetPx by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(allowTopBarCollapse, mainTab, feedState.category) {
            topBarOffsetPx = 0f
        }
        val topBarCollapseConnection = remember(topBarHeightPx, allowTopBarCollapse) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (!allowTopBarCollapse || available.y <= 0f || topBarOffsetPx >= 0f) return Offset.Zero
                    val prev = topBarOffsetPx
                    val next = (prev + available.y).coerceIn(-topBarHeightPx, 0f)
                    topBarOffsetPx = next
                    return Offset(0f, next - prev)
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset {
                    if (!allowTopBarCollapse || consumed.y >= 0f) return Offset.Zero
                    val next = (topBarOffsetPx + consumed.y).coerceIn(-topBarHeightPx, 0f)
                    topBarOffsetPx = next
                    return Offset.Zero
                }
            }
        }
        Box(
            (if (fullscreen) Modifier.fillMaxSize() else Modifier.fillMaxSize().topAndHorizontalSafeInsets())
                .nestedScroll(bottomNavAutoHide.nestedScrollConnection)
                .nestedScroll(topBarCollapseConnection)
        ) {
            Column(Modifier.fillMaxSize()) {
            if (showFeed) {
                val channelTitleVisible by remember(browse.channel, browse.pendingChannel, browse.playlist, browse.channelSearchActive, browse.channelSearchSubmitted, gridState) {
                    derivedStateOf {
                        !browse.isChannelOpen ||
                            browse.playlist != null ||
                            browse.channelSearchActive ||
                            browse.channelSearchSubmitted.isNotBlank() ||
                            gridState.firstVisibleItemIndex > 0 ||
                            gridState.firstVisibleItemScrollOffset > 360
                    }
                }
                val renderTopBar: @Composable () -> Unit = {
                    FeedTopBar(
                        searchActive = searchState.active,
                        query = searchState.queryField,
                        onQueryChange = { searchState.queryField = it },
                        onSearch = { search() },
                        onCloseSearch = { searchState.active = false; keyboard?.hide() },
                        showBack = browse.playlist != null || browse.isChannelOpen || searchState.mode,
                        onBack = { back() },
                        searchTitle = searchState.lastSearch.takeIf { searchState.mode && browse.playlist == null && !browse.isChannelOpen },
                        onEditSearch = { searchState.setQueryText(searchState.lastSearch); searchState.active = true },
                        onClearSearch = { searchState.setQueryText("", cursorAtEnd = false); searchState.active = true },
                        onVoiceSearchResult = { spoken -> search(spoken) },
                        activeSearchFilter = searchState.filter,
                        onSelectSearchFilter = { newFilter ->
                            if (searchState.lastSearch.isNotBlank()) {
                                search(searchState.lastSearch, newFilter)
                            } else {
                                searchState.filter = newFilter
                            }
                        },
                        channelShareUrl = if (browse.playlist == null) browse.channel?.info?.url ?: browse.pendingChannel?.url else null,
                        channelName = if (browse.playlist == null) browse.channel?.info?.name ?: browse.pendingChannel?.name else browse.playlist?.name,
                        channelTitleVisible = channelTitleVisible,
                        channelSearchActive = browse.channelSearchActive,
                        channelSearchQuery = browse.channelSearchQuery,
                        onChannelSearchQueryChange = { browse.channelSearchQuery = it },
                        onToggleChannelSearch = if (browse.channel != null) { active ->
                            if (active) {
                                browse.channelSearchActive = true
                            } else {
                                browse.closeChannelSearch()
                            }
                        } else null,
                        onSubmitChannelSearch = {
                            browse.channelSearchActive = false
                            browse.submitChannelSearch(browse.channelSearchQuery, scope)
                        },
                        onStartSearch = { searchState.active = true },
                    )
                }
                if (allowTopBarCollapse) {
                    val visibleHeightDp = with(density) { (topBarHeightPx + topBarOffsetPx).coerceAtLeast(0f).toDp() }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(visibleHeightDp)
                            .clipToBounds()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .requiredHeight(topBarHeightDp)
                                .offset { IntOffset(0, topBarOffsetPx.roundToInt()) }
                        ) {
                            renderTopBar()
                        }
                    }
                } else {
                    renderTopBar()
                }
            }
            if (showTopTabs) HomeTopTabs(
                mainTab, feedState.category, feedState.homeChipTitle, visibleChips, selectTab,
                { feedState.selectCategory(it, false, scope, relatedCachePrefs, watchHistory, hidden, loading, { home }, { loading = it }, { error = it }) },
                { feedState.selectChip(it, false, scope, relatedCachePrefs, watchHistory, hidden, loading, { home }, { loading = it }, { error = it }) }
            )
            if (loading && showFeed && (browse.isChannelOpen || browse.playlist != null || searchState.active)) LinearProgressIndicator(Modifier.fillMaxWidth())
            val activePickingSlot = dualController.model.pickingSlot
            if (PlayerSettings.dualModeEnabled && activePickingSlot != null && showFeed) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF171B22))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Pilih video untuk Tab $activePickingSlot",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "Kembali",
                        color = CallToActionBlue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            dualController.model.clearPicking()
                            dualWatchOpen = true
                            dualController.resumeUnchangedSlots(
                                primary = player,
                                secondary = PlaybackSessionHost.currentSecondaryPlayer(),
                                context = context,
                                scope = scope,
                                maxVideoHeight = maxVideoHeight,
                            )
                        },
                    )
                }
            }
            val cardInlineOverlayFor: (StreamInfoItem) -> (@Composable BoxScope.() -> Unit)? = { cardItem ->
                val activeInline = inlineInfo
                val activeKey = activeInline?.let { videoKey(it.url) }
                if (activeKey != null && activeKey == videoKey(cardItem.url) && inlineEligible) {
                    {
                        InlinePlayerOverlay(
                            player = player,
                            isReady = activePlaybackState == Player.STATE_READY || activePlaybackState == Player.STATE_BUFFERING,
                            isLive = activeInline.isOngoingLive(),
                            muted = inlineMuted,
                            hasCaptions = firstSupportedSubtitle(activeInline) != null,
                            captionsEnabled = trackState.selectedSubtitle != null,
                            previewFrames = activeInline.previewFrames,
                            onToggleMute = {
                                inlineMuted = !inlineMuted
                                player.volume = if (inlineMuted) 0f else 1f
                                player.setAudioAttributes(AudioAttributes.DEFAULT, !inlineMuted)
                            },
                            onToggleCaptions = {
                                val info = inlineInfo
                                if (info != null) {
                                    val nextSub = if (trackState.selectedSubtitle != null) null else firstSupportedSubtitle(info)
                                    inlineCcEnabled = nextSub != null
                                    trackState.changeSubtitle(player, context, maxVideoHeight.coerceAtMost(720), info, nextSub)
                                }
                            },
                            onSeekTo = { posMs ->
                                player.seekTo(posMs)
                                if (!player.playWhenReady) player.playWhenReady = true
                            },
                            onSeekToLiveEdge = {
                                player.seekToDefaultPosition()
                                if (!player.playWhenReady) player.playWhenReady = true
                            }
                        )
                    }
                } else null
            }
            if (showFeed && searchState.active) {
                SearchSuggestionList(
                    query = searchState.query,
                    historyEntries = searchHistory.entries,
                    suggestions = searchState.suggestions,
                    onSearch = { search(it) },
                    onRemoveHistory = { searchHistory.remove(it) },
                    onPickSuggestion = { searchState.fillQueryFromSuggestion(it) },
                    modifier = Modifier.weight(1f).navigationBarsPadding().imePadding(),
                )
            } else if (showFeed && mainTab != "home" && !browse.isChannelOpen && browse.playlist == null && !searchState.mode) {
                LibraryTab(
                    modifier = Modifier.weight(1f), tab = mainTab, videos = if (accountHistoryLoggedIn) accountHistoryPreview(accountHistory.entries) else watchHistory,
                    historySource = if (accountHistoryLoggedIn) "From your YouTube account" else "Watched on this device",
                    historyLoading = accountHistoryLoggedIn && accountHistory.loading,
                    historyError = if (accountHistoryLoggedIn) accountHistory.error else null,
                    onRetryHistory = { accountHistory.request++ },
                    onHistory = { accountHistory.deviceHistory = false; showHistory = true },
                    onOpenVideo = { entry -> if (accountHistoryLoggedIn) openAccountHistoryEntry(entry) else openHistoryEntry(entry) },
                    onOpenPlaylist = { accountPlaylist = it }, historyActions = historyActions,
                    onDownloads = { player.pause(); SavedDownloads.open(context) },
                    onAccount = { if (YouTubeAuth.isLoggedIn || YouTubeAuth.savedAccounts.isNotEmpty()) showAccountDialog = true else showLoginDialog = true },
                    onSettings = { showSettings = true },
                    shortsLoading = shorts.loading || (mainTab == "shorts" && loading),
                    shortsError = shorts.error ?: if (mainTab == "shorts") error else null,
                    onSearchShorts = { error = null; shorts.request++ },
                    subscriptionsContent = {
                        SubscriptionsScreen(
                            entries = subs.entries,
                            channels = subs.channels,
                            membershipEntries = subs.membership,
                            membershipLoading = subs.membershipLoading,
                            watchedUrls = watchHistory.map { it.url }.toSet(),
                            loading = subs.loading,
                            error = subs.error,
                            canLoadMore = !subs.end,
                            onRefresh = { subs.load(true) },
                            onLoadMore = { subs.loadMore() },
                            onLoadMembership = { subs.loadMembership() },
                            onVideo = { open(it) },
                            onChannel = { openChannel(it) },
                            onShorts = { cards, index -> openShortsShelf(cards, index) },
                            onNotInterested = { item -> hidden.hideVideo(item.url) },
                            onInlineCandidateChanged = if (PlayerSettings.dualModeEnabled || dualWatchOpen) null else { candidate -> inlineCandidate = candidate },
                            inlineOverlayFor = cardInlineOverlayFor,
                            onPlayNextInQueue = { enqueueStream(it, true) },
                            onPlayLastInQueue = { enqueueStream(it, false) },
                        )
                    }
                )
            } else if (showFeed) {
                FeedGrid(
                    browse = browse,
                    searchState = searchState,
                    feedState = feedState,
                    home = home,
                    hidden = hidden,
                    gridState = gridState,
                    loading = loading,
                    error = error,
                    pullToRefreshEnabled = !showHistory && !showSettings && (selected == null || minimized),
                    screenWidth = screenWidth,
                    onLoadHome = { refresh -> feedState.loadHome(refresh, scope, topics, homeCachePrefs, relatedCachePrefs, watchHistory, searchHistory, hidden, loading, { home }, { home = it }, { loading = it }, { error = it }) },
                    onSelectCategory = { cat, retry -> feedState.selectCategory(cat, retry, scope, relatedCachePrefs, watchHistory, hidden, loading, { home }, { loading = it }, { error = it }) },
                    onLoadMoreFeed = { feedState.loadMoreFeed(scope, topics, watchHistory, searchHistory, hidden, loading, searchState, browse, selected, minimized, { home }, { home = it }) },
                    onMoreSearchResults = { searchState.moreSearchResults(scope, loading) },
                    onLoadMoreBrowse = { browse.loadMoreBrowse(scope) },
                    onSubscribeChannel = { channelId, sub, hint -> subscribeChannelId(channelId, sub, hint) },
                    onNotificationPreference = { channelId, pref -> setChannelNotificationPref(channelId, pref) },
                    onLoadChannelTab = { tab -> browse.loadChannelTab(tab, scope, loading, { loading = it }, { error = it }) },
                    onSelectChannelSort = { order -> browse.selectChannelSort(order, scope, loading, { loading = it }, { error = it }) },
                    onSearch = { query, filter -> search(query, filter) },
                    onOpenChannel = { url -> openChannel(url) },
                    onOpenPlaylist = { url -> openPlaylist(url) },
                    onOpenVideo = { item -> open(item) },
                    onOpenShorts = { cards, index -> openShortsShelf(cards, index) },
                    onSaveShort = if (YouTubeAuth.isLoggedIn) {
                        { card ->
                            val rev = YouTubeAuth.sessionRevision
                            scope.launch {
                                val saveError = ShortsFeed.saveToWatchLater(card.videoId, rev)
                                android.widget.Toast.makeText(context, saveError ?: "Saved to Watch later", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    } else null,
                    subscribedChannels = subs.channels,
                    channelVideoActions = channelVideoActions,
                    channelPlaylistActions = channelPlaylistActions,
                    onClearChannelSearch = { browse.closeChannelSearch() },
                    onInlineCandidateChanged = if (PlayerSettings.dualModeEnabled || dualWatchOpen) null else { candidate -> inlineCandidate = candidate },
                    inlineOverlayFor = cardInlineOverlayFor,
                    homeCardActions = homeCardActions,
                    onPlayNextInQueue = { enqueueStream(it, true) },
                    onPlayLastInQueue = { enqueueStream(it, false) },
                    // Masuk channel bergeser dari kanan, kembali ke beranda dari kiri; disembunyikan sampai posisi scroll beranda dipulihkan.
                    modifier = Modifier.graphicsLayer {
                        val enter = if (!browse.isChannelOpen && feedScrollBeforeChannel != null) 0f else browseEnter.value
                        alpha = enter
                        translationX = (1f - enter) * (if (browse.isChannelOpen) 24.dp else (-24).dp).toPx()
                    },
                )
            }
            }
            if (PlayerSettings.dualModeEnabled && !dualWatchOpen && !shortsMode && showFeed && !searchState.active &&
                dualController.model.pickingSlot == null &&
                (dualController.model.slot1.info != null || dualController.model.slot2.info != null)
            ) {
                DualMiniBar(
                    slot1 = dualController.model.slot1,
                    slot2 = dualController.model.slot2,
                    primaryPlayer = player,
                    secondaryPlayer = if (dualController.secondaryAllocated) PlaybackSessionHost.currentSecondaryPlayer() else null,
                    onOpen = { dualWatchOpen = true },
                    onTogglePlay = { slotId ->
                        val slotPlayer = if (slotId == 2) PlaybackSessionHost.currentSecondaryPlayer() else player
                        if (slotPlayer != null) {
                            if (slotPlayer.playWhenReady) {
                                slotPlayer.pause()
                            } else {
                                if (slotPlayer.playbackState == Player.STATE_IDLE) slotPlayer.prepare()
                                slotPlayer.play()
                            }
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                        .padding(bottom = miniBottomClearance),
                )
            }
            val currentNavTab = if (searchState.active || (searchState.mode && !shortsMode)) "search" else if (mainTab == "subscriptions") "home" else mainTab
            if (showFeed && !searchState.active) {
                Box(Modifier.align(Alignment.BottomCenter)) {
                    HomeNavigation(selected = currentNavTab, onSelect = selectTab, visible = bottomNavAutoHide.visible)
                }
            }
            if (homeCommentsLoading) CircularProgressIndicator(Modifier.align(Alignment.Center), color = TextPrimary)
            homeComments?.let { (item, commentsInfo) ->
                BackHandler { homeComments = null }
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .3f)).clickable { homeComments = null })
                CommentsPanel(
                    rememberComments(commentsInfo.url), commentsInfo, draggable = true,
                    onDismiss = { homeComments = null },
                    onLink = { link ->
                        homeComments = null
                        if (timestampSeconds(link, commentsInfo.id) != null) open(item) else openLink(commentsInfo, link)
                    },
                    onChannel = { homeComments = null; openChannel(it) },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.7f)
                )
            }
        }
        if (showHistory && (selected == null || minimized)) {
            if (accountHistoryLoggedIn && !accountHistory.deviceHistory) AccountHistoryScreen(
                entries = accountHistory.entries, loading = accountHistory.loading, error = accountHistory.error, hasMore = accountHistory.continuation != null,
                onBack = { showHistory = false }, onOpen = { entry -> openAccountHistoryEntry(entry) },
                onRefresh = { accountHistory.request++ }, onMore = { accountHistory.nextRequest++ }, onDeviceHistory = { accountHistory.deviceHistory = true },
                onManage = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/feed/history"))) } },
                onNavigate = { selectTab(it) }, historyActions = historyActions,
            ) else WatchHistoryScreen(watchHistory, onBack = { if (accountHistoryLoggedIn && accountHistory.deviceHistory) accountHistory.deviceHistory = false else showHistory = false }, onOpen = { entry -> openHistoryEntry(entry) }, onClear = { WatchHistory.clear(watchPrefs); watchHistory = emptyList() }, onRemove = { entry -> WatchHistory.remove(watchPrefs, entry.url); watchHistory = WatchHistory.read(watchPrefs) }, historyActions = historyActions, onResetRecommendations = if (hidden.videos.isNotEmpty() || hidden.channels.isNotEmpty()) {{ hidden.reset() }} else null)
        }
        if (showSettings && (selected == null || minimized)) {
            SettingsScreen(
                autoplay = autoplay,
                onAutoplayChange = { enabled ->
                    autoplay = enabled
                    watchPrefs.edit().putBoolean("autoplay", enabled).apply()
                },
                onAudioPreferenceChange = { preference ->
                    val current = selected
                    if (current != null) {
                        trackState.changePreferredAudio(player, context, maxVideoHeight, current, preference)
                    } else {
                        PlayerSettings.updateAudioPreference(preference)
                    }
                },
                onVideoQualityPolicyChange = { syncMaxVideoHeightFromSettings() },
                onInlineStartMutedChange = { muted ->
                    inlineMuted = muted
                    if (inlineInfo != null && selected == null) {
                        player.volume = if (muted) 0f else 1f
                        player.setAudioAttributes(AudioAttributes.DEFAULT, !muted)
                    }
                },
                onToggleDualMode = { enabled ->
                    regularShortsBackup = null
                    if (enabled) {
                        stopInlinePlayback()
                        openJob?.cancel(); openJob = null
                        playlistQueueJob?.cancel(); playlistQueueJob = null
                        PlayerSettings.updateDualModeEnabled(true)
                        val activeSingle = selected
                        if (activeSingle != null) {
                            dualController.adoptSingleToSlot1(activeSingle, trackState)
                            selected = null
                            pendingVideo = null
                            minimized = false
                            if (fullscreen) setFullscreen(false)
                            chaptersOpen = false
                        } else {
                            pendingVideo = null
                        }
                        dualController.syncAudio(player, PlaybackSessionHost.currentSecondaryPlayer())
                    } else {
                        saveDualSlotPosition(1)
                        saveDualSlotPosition(2)
                        PlayerSettings.updateDualModeEnabled(false)
                        dualWatchOpen = false
                        dualController.model.clearPicking()
                        val keepInfo = dualController.model.slot1.info
                        val hadError = dualController.model.slot1.error != null || dualController.model.slot1.recovering
                        if (keepInfo != null && !hadError) {
                            trackState.copyFrom(dualController.trackState1)
                            dualController.releaseAll(player, stopPrimary = false)
                            selected = keepInfo
                            minimized = true
                        } else {
                            dualController.releaseAll(player, stopPrimary = true)
                        }
                    }
                },
                onSelectDualAudioPolicy = { policy ->
                    dualController.setAudioPolicy(policy, player, PlaybackSessionHost.currentSecondaryPlayer())
                },
                onOpenDualPlayer = {
                    showSettings = false
                    dualController.model.clearPicking()
                    dualWatchOpen = true
                    dualController.resumeUnchangedSlots(
                        primary = player,
                        secondary = PlaybackSessionHost.currentSecondaryPlayer(),
                        context = context,
                        scope = scope,
                        maxVideoHeight = maxVideoHeight,
                    )
                },
                localWatchHistoryCount = watchHistory.size,
                searchHistoryCount = searchHistory.entries.size,
                hiddenItemsCount = hidden.videos.size + hidden.channels.size,
                onAccount = {
                    if (YouTubeAuth.isLoggedIn || YouTubeAuth.savedAccounts.isNotEmpty()) showAccountDialog = true
                    else showLoginDialog = true
                },
                onClearWatchHistory = {
                    WatchHistory.clear(watchPrefs)
                    watchHistory = emptyList()
                },
                onClearSearchHistory = { searchHistory.clear() },
                onResetHiddenFeed = { hidden.reset() },
                onClearFeedCaches = {
                    HomeFeedCache.clear(homeCachePrefs)
                    HomeFeedCache.clear(relatedCachePrefs)
                },
                onBack = { showSettings = false },
            )
        }
        accountPlaylist?.takeIf { !showHistory && !showSettings && !shortsMode && (selected == null || minimized) }?.let { collection ->
            AccountPlaylistScreen(
                collection,
                onBack = { accountPlaylist = null },
                onNavigate = selectTab,
                onOpen = { video, entries -> playAccountPlaylist(collection, entries, video, shortsAsHistory = true) },
                onPlay = { entries -> entries.firstOrNull()?.let { playAccountPlaylist(collection, entries, it, shortsAsHistory = false) } },
                onSave = historyActions.save,
                onShare = historyActions.share,
                onPlayNextInQueue = { historyActions.queue(it, true) },
                onPlayLastInQueue = { historyActions.queue(it, false) },
            )
        }
        val playerLiveKey = selected?.takeIf { !shortsMode }?.let { videoKey(it.url) }
        val playerLive = rememberPlayerLive(player, playerLiveKey)
        val activeChatState = selected?.takeIf { !shortsMode }?.let { current ->
            val streamType = current.streamType
            val liveStream = streamType == org.schabi.newpipe.extractor.stream.StreamType.LIVE_STREAM ||
                streamType == org.schabi.newpipe.extractor.stream.StreamType.AUDIO_LIVE_STREAM
            val postLive = streamType == org.schabi.newpipe.extractor.stream.StreamType.POST_LIVE_STREAM ||
                streamType == org.schabi.newpipe.extractor.stream.StreamType.POST_LIVE_AUDIO_STREAM
            rememberLiveChat(current.url, liveStream || (!postLive && playerLive), postLive, player, active = !minimized)
        }
        var fullscreenChat by remember(selected?.url) { mutableStateOf(true) }
        // Move the opaque watch page down with the player before fading it out.
        if (info != null && !shortsMode) {
            WatchPageHost(
                info = info,
                player = player,
                playerLive = playerLive,
                activeChatState = activeChatState,
                chaptersOpen = chaptersOpen,
                onChaptersOpenChange = { chaptersOpen = it },
                watchFade = { watchFadeOf(minimizeAnim.value) },
                fullscreen = fullscreen,
                minimized = minimized,
                verticalProgress = { verticalProgressOf(minimizeAnim.value) },
                exitDragging = exitDragging,
                keepChatOpenOnFullscreenExit = fullscreenChat,
                wideWatch = wideWatch,
                error = error,
                queue = queue,
                activePlaylistTitle = activePlaylistTitle,
                activePlaylistId = activePlaylistId,
                queueLoopMode = queueLoopMode,
                queueShuffled = queueShuffled,
                onOpenFullPlaylist = activePlaylistId?.takeUnless { it.startsWith("RD") }?.let { pid ->
                    {
                        minimized = true
                        showHistory = false
                        accountPlaylist = AccountPlaylist(pid.removePrefix("VL"), activePlaylistTitle ?: "Playlist", queue.firstOrNull()?.thumbnails?.lastOrNull()?.url.orEmpty())
                    }
                },
                onPlayNextInQueue = { enqueueStream(it, true) },
                onPlayLastInQueue = { enqueueStream(it, false) },
                onRemoveQueueItem = { idx ->
                    val removed = queue.getOrNull(idx)
                    if (removed != null) {
                        val wasCurrent = selected?.let { videoKey(it.url) == videoKey(removed.url) } == true
                        val updated = removeFromQueue(queue, idx)
                        queue = updated
                        queueOriginalOrder = queueOriginalOrder?.let { orig ->
                            val origIdx = orig.indexOfFirst { videoKey(it.url) == videoKey(removed.url) }
                            if (origIdx >= 0) removeFromQueue(orig, origIdx) else orig
                        }
                        if (updated.isEmpty()) {
                            activePlaylistId = null
                            activePlaylistTitle = null
                            activePlaylistCount = null
                            resetQueueModes()
                        } else if (wasCurrent) {
                            val nextAfterRemove = updated[idx.coerceAtMost(updated.lastIndex)]
                            openUrl(
                                nextAfterRemove.url,
                                PendingVideo(
                                    nextAfterRemove.url,
                                    nextAfterRemove.name.orEmpty(),
                                    nextAfterRemove.uploaderName.orEmpty(),
                                    nextAfterRemove.thumbnails.lastOrNull()?.url
                                ),
                                resumeLocal = false,
                                keepMinimized = minimized
                            )
                        }
                    }
                },
                onMoveQueueItem = { fromIdx, toIdx ->
                    queue = moveQueueItem(queue, fromIdx, toIdx)
                },
                onToggleQueueLoop = {
                    queueLoopMode = when (queueLoopMode) {
                        QueueLoopMode.OFF -> QueueLoopMode.ALL
                        QueueLoopMode.ALL -> QueueLoopMode.ONE
                        QueueLoopMode.ONE -> QueueLoopMode.OFF
                    }
                    val label = when (queueLoopMode) {
                        QueueLoopMode.OFF -> "Loop off"
                        QueueLoopMode.ALL -> "Looping queue"
                        QueueLoopMode.ONE -> "Looping current video"
                    }
                    android.widget.Toast.makeText(context, label, android.widget.Toast.LENGTH_SHORT).show()
                },
                onToggleQueueShuffle = {
                    if (queue.size > 1) {
                        if (!queueShuffled) {
                            queueOriginalOrder = queue
                            queue = shuffleQueue(queue, selected?.let { videoKey(it.url) }, key = { videoKey(it.url) })
                            queueShuffled = true
                        } else {
                            queueOriginalOrder?.let { orig -> queue = orig }
                            queueOriginalOrder = null
                            queueShuffled = false
                        }
                    }
                },
                onClearQueue = {
                    playlistQueueJob?.cancel(); playlistQueueJob = null
                    queue = emptyList()
                    activePlaylistId = null
                    activePlaylistTitle = null
                    activePlaylistCount = null
                    resetQueueModes()
                    android.widget.Toast.makeText(context, "Queue cleared", android.widget.Toast.LENGTH_SHORT).show()
                },
                onSaveQueue = {
                    if (!YouTubeAuth.isLoggedIn) {
                        showLoginDialog = true
                    } else {
                        val ids = queue.map { videoKey(it.url) }.filter { it.matches(Regex("[A-Za-z0-9_-]{11}")) }.distinct()
                        if (ids.isNotEmpty()) saveQueueVideoIds = ids
                    }
                },
                onSaveQueueVideo = { item ->
                    if (!YouTubeAuth.isLoggedIn) showLoginDialog = true
                    else savePlaylistVideoId = videoKey(item.url)
                },
                showQuality = showQuality,
                onDismissQuality = { showQuality = false },
                onOpenQuality = {
                    qualityInitialPage = "menu"
                    showQuality = true
                },
                qualityInitialPage = qualityInitialPage,
                showDownloads = showDownloads,
                onDismissDownloads = { showDownloads = false },
                onOpenDownloads = { showDownloads = true },
                quality = trackState.quality,
                selectedAudio = trackState.selectedAudio,
                selectedSubtitle = trackState.selectedSubtitle,
                autoplay = autoplay,
                onAutoplayChange = { autoplay = it; watchPrefs.edit().putBoolean("autoplay", it).apply() },
                maxVideoHeight = maxVideoHeight,
                qualityMode = trackState.qualityMode,
                onQualityModeChange = { trackState.qualityMode = it },
                onLockPlayer = { playerLocked = true; showQuality = false },
                usesAdaptiveAudio = trackState.usesAdaptiveAudio(info),
                onAudioPreference = { trackState.changePreferredAudio(player, context, maxVideoHeight, info, it) },
                onSelectManifestAudio = { group, indices ->
                    trackState.selectManifestAudio(player, info, group, indices)
                    showQuality = false
                },
                onSelectEmbeddedAudio = { metadata ->
                    trackState.selectEmbeddedAudio(player, context, maxVideoHeight, info, metadata)
                    showQuality = false
                },
                onSelectStreamQuality = { stream ->
                    trackState.selectStreamQuality(player, context, maxVideoHeight, info, stream)
                    showQuality = false
                },
                onSelectAudioTrack = { audio ->
                    trackState.selectAudio(player, context, maxVideoHeight, info, audio)
                    showQuality = false
                },
                onSetMaxVideoHeight = { height -> setMaxVideoHeightPreference(height) },
                onChangeSubtitle = { subtitle -> trackState.changeSubtitle(player, context, maxVideoHeight, info, subtitle) },
                onOpenLink = { url -> openLink(info, url) },
                onShareVideo = { shareVideo(info) },
                onRemixVideo = { closePlayer(); selectTab("shorts") },
                onClipVideo = { clipVideoLink(info) },
                onCopyVideoLink = { copyVideoLink(info) },
                onToggleFullscreen = { setFullscreen(!fullscreen) },
                onBack = { back() },
                onOpenChannel = { openChannel(it) },
                onOpenChannelMembership = { openChannel(it, initialTab = VideoRepository.TAB_MEMBERSHIP) },
                onOpenVideo = { open(it) },
                onSelectQueueItem = { item ->
                    openUrl(item.url, PendingVideo(item.url, item.name.orEmpty(), item.uploaderName.orEmpty(), item.thumbnails.lastOrNull()?.url), resumeLocal = false)
                },
                onRateWatch = { delta -> rateWatch(info, delta) },
                onSaveWatch = { saveWatch(info) },
                onSubscribeWatch = { sub -> subscribeWatch(info, sub) },
                onNotificationPreference = { channelId, pref -> setChannelNotificationPref(channelId, pref) },
                onStartDownload = { height, audio -> startDownload(info, height, audio) },
                modifier = Modifier.layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) {
                        if (!(minimized && isFullyMinimized)) placeable.place(0, 0)
                    }
                },
            )
        }
        if (shortsMode && !minimized) {
            val inTab = shorts.tabQueue && mainTab == "shorts"
            ShortsScreen(
                items = queue, startIndex = shorts.index, generation = shorts.generation, resolver = shortsResolver,
                activeUrl = selected?.url, player = player,
                emptyLoading = shorts.loading, emptyMessage = shorts.error, feedMessage = shorts.moreError,
                onSettled = { shorts.index = it }, onRetry = { shorts.request++ }, onRetryMore = { shorts.moreRequest++ },
                onRetryItem = { url ->
                    // Buang pemutaran yang gagal supaya efek pemutaran memuat ulang Short ini dari awal.
                    lastRecovered = null; player.stop(); player.clearMediaItems(); selected = null
                    shortsPreloader.evict(videoKey(url)); shortsPreloader.onActiveSourceChanged(null)
                    shortsResolver.evict(url); shortsResolver.retry(url); shorts.retry++
                },
                onRate = { info, direction -> rateWatch(info, direction) },
                onSubscribe = { info, sub -> subscribeWatch(info, sub) },
                onNeedLogin = { showLoginDialog = true },
                onNotInterested = { item -> hidden.hideVideo(item.url) },
                onLink = { info, link -> openLink(info, link) }, onChannel = { openChannel(it) },
                onClose = if (inTab) null else {{ closePlayer() }},
                onShare = { shareVideo(it) },
                onSave = { id -> if (YouTubeAuth.isLoggedIn) savePlaylistVideoId = id else showLoginDialog = true },
                onSearch = { selectTab("home"); searchState.active = true },
                onDownload = { shorts.downloadInfo = it },
                bottomBar = { if (inTab) HomeNavigation(selected = "shorts", onSelect = selectTab) },
            )
            shorts.downloadInfo?.let { target ->
                DownloadDialog(target, onDismiss = { shorts.downloadInfo = null }) { height, audio ->
                    shorts.downloadInfo = null
                    startDownload(target, height, audio)
                }
            }
        }
        channelDownloadTarget?.let { target ->
            DownloadDialog(target, onDismiss = { channelDownloadTarget = null }) { height, audio ->
                channelDownloadTarget = null
                startDownload(target, height, audio)
            }
        }
        selected?.takeIf { pendingVideo == null && (!shortsMode || minimized) }?.let { playing ->
            val playingPostLive = playing.streamType == org.schabi.newpipe.extractor.stream.StreamType.POST_LIVE_STREAM ||
                playing.streamType == org.schabi.newpipe.extractor.stream.StreamType.POST_LIVE_AUDIO_STREAM
            val isPlayingLive = playing.isOngoingLive() || (!playingPostLive && playerLive)
            val playingUpcoming = VideoRepository.upcomingInfo(playing.url)
            var checkingUpcoming by remember(playing.url) { mutableStateOf(false) }
            suspend fun checkUpcomingNow(target: StreamInfo) {
                if (checkingUpcoming) return
                checkingUpcoming = true
                try {
                    VideoRepository.evict(target.url)
                    val fresh = withTimeoutOrNull(20_000) { VideoRepository.resolve(target.url, context) } ?: return
                    if (selected?.let { videoKey(it.url) } == videoKey(target.url) && VideoRepository.upcomingInfo(fresh.url) == null) {
                        startInfo(fresh, 0L, minimized)
                    } else if (selected?.let { videoKey(it.url) } == videoKey(target.url)) {
                        selected = fresh
                    }
                } catch (_: Exception) {
                } finally {
                    checkingUpcoming = false
                }
            }
            LaunchedEffect(playing.url, playingUpcoming != null, shortsMode) {
                while (playingUpcoming != null && !shortsMode && selected?.let { videoKey(it.url) } == videoKey(playing.url)) {
                    val remaining = playingUpcoming.scheduledStartMs - System.currentTimeMillis()
                    val waitMs = if (playingUpcoming.scheduledStartMs > 0L && remaining in 1L..60_000L) 5_000L
                    else playingUpcoming.pollDelayMs.coerceIn(15_000L, 60_000L)
                    delay(waitMs)
                    if (selected?.let { videoKey(it.url) } != videoKey(playing.url) || shortsMode) break
                    checkUpcomingNow(playing)
                }
            }
            val playingChatState = activeChatState ?: rememberLiveChat(playing.url, isPlayingLive, playingPostLive, player, active = !minimized)
            val insets = if (fullscreen) Modifier.fillMaxSize() else Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            BoxWithConstraints(insets) {
                val limits = MiniLimits.of(maxWidth, maxHeight, miniBottomClearance)
                miniState.limits = limits
                LaunchedEffect(limits) { miniState.settle(animate = minimized) }
                val miniWidth = miniState.width.value.dp
                val miniHeight = miniWidth * 9f / 16f
                val miniPosition = miniState.position.value
                val progress = minimizeAnim.value
                val collapse = collapseOf(progress)
                val verticalProgress = verticalProgressOf(progress)
                val frame = PlayerFrameLayout.calculate(
                    maxWidth = maxWidth, maxHeight = maxHeight,
                    screenWidth = screenWidth, screenHeight = screenHeight,
                    statusBarHeight = statusBarHeight,
                    rawVideoAspect = videoAspectOf(player.videoSize),
                    fullscreen = fullscreen,
                    exitProgress = exitProgress.value,
                    collapse = collapse,
                    verticalProgress = verticalProgress,
                    miniWidth = miniWidth, miniHeight = miniHeight,
                    miniPositionX = miniPosition.x, miniPositionY = miniPosition.y,
                    limits = limits,
                )
                val wide = frame.isWide
                val width = frame.width
                val height = frame.height
                val x = frame.x
                val y = frame.y
                val dragTravel = frame.dragTravel
                var fsComments by remember(playing.url) { mutableStateOf(false) }
                LaunchedEffect(fullscreen) { if (!fullscreen) fsComments = false }
                BackHandler(fullscreen && (fsComments || (chaptersOpen && playing.streamSegments.isNotEmpty()))) {
                    fsComments = false
                    chaptersOpen = false
                }
                FloatingPlayer(player = player, title = playing.name, zoomKey = playing.url, locked = playerLocked, onUnlock = { playerLocked = false }, isLive = isPlayingLive, autoplay = autoplay, hasSubtitles = playing.subtitles.any { it.isUrl && it.format?.suffix?.lowercase() in listOf("vtt", "ttml", "srt") }, subtitlesEnabled = trackState.selectedSubtitle != null, previewFrames = playing.previewFrames, segments = playing.streamSegments.orEmpty(), fullscreen = fullscreen, minimized = minimized, progress = collapse, travelDistance = dragTravel.coerceAtLeast(180.dp),
                    miniState = miniState, modifier = Modifier.offset { IntOffset(x.roundToPx(), y.roundToPx()) }.size(width, height),
                    fullscreenTransitioning = exitDragging || (fullscreen && exitProgress.value > 0.01f),
                    fullscreenChat = fullscreenChat,
                    onFullscreenChatChange = { fullscreenChat = it },
                    chatState = playingChatState,
                    recovering = refreshingPlaybackKey == videoKey(playing.url),
                    onRetryPlayback = { refreshPlayback(playing, player.currentPosition.coerceAtLeast(0L), true) },
                    upcoming = playingUpcoming,
                    checkingUpcoming = checkingUpcoming,
                    onCheckUpcoming = { scope.launch { checkUpcomingNow(playing) } },
                    channelName = playing.uploaderName, moreVideos = playing.relatedItems.filterIsInstance<StreamInfoItem>().filter { it.url != playing.url }.distinctBy { it.url }.take(12), onMoreVideo = { open(it) },
                    onCast = {
                        // Tanpa Google Cast SDK: buka pengaturan Cast/Smart View sistem untuk mencerminkan layar.
                        try { context.startActivity(Intent(android.provider.Settings.ACTION_CAST_SETTINGS)) }
                        catch (e: Exception) { android.widget.Toast.makeText(context, "Cast is unavailable on this device", android.widget.Toast.LENGTH_SHORT).show() }
                    },
                    actions = if (!fullscreen || shortsMode) null else {
                        val key = videoKey(playing.url)
                        FullscreenActions(
                            rating = Engagement.rating(key).value ?: 0, saved = Engagement.saved(key).saved == true,
                            onLike = { rateWatch(playing, 1) }, onDislike = { rateWatch(playing, -1) },
                            onComments = { chaptersOpen = false; fsComments = true },
                            onSave = { saveWatch(playing) },
                            onShare = { shareVideo(playing) }, onDownload = { showDownloads = true }, onCopyLink = { copyVideoLink(playing) },
                            onOpenInYouTube = { try { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/watch?v=${playing.id.ifBlank { key }}"))) } catch (_: Exception) {} },
                        )
                    },
                    onChapters = if (playing.streamSegments.isNotEmpty()) { { fsComments = false; chaptersOpen = true } } else null,
                    commentsPanel = if (fullscreen && chaptersOpen && playing.streamSegments.isNotEmpty()) {
                        { panelModifier -> ChaptersPanel(playing, { player.currentPosition }, draggable = false, onDismiss = { chaptersOpen = false }, onSeek = { player.seekTo(it * 1000L); player.play() }, modifier = panelModifier, showHandle = false) }
                    } else if (fullscreen && fsComments) {
                        { panelModifier ->
                            val fsState = rememberComments(playing.url)
                            CommentsPanel(fsState, playing, draggable = false, onDismiss = { fsComments = false }, onLink = { openLink(playing, it) }, onChannel = { openChannel(it) }, modifier = panelModifier, showHandle = false)
                        }
                    } else null,
                    onNext = nextItem(playing)?.let { next -> { openUrl(next.url, keepMinimized = minimized) } },
                    onPrevious = previousQueueItem(queue, videoKey(playing.url), queueLoopMode) { videoKey(it.url) }?.let { previous -> { openUrl(previous.url, keepMinimized = minimized) } },
                    onAutoplay = { autoplay = !autoplay; watchPrefs.edit().putBoolean("autoplay", autoplay).apply() },
                    onSubtitles = {
                        val subtitle = if (trackState.selectedSubtitle != null) null else trackState.lastSubtitle ?: playing.subtitles.firstOrNull { it.isUrl && it.format?.suffix?.lowercase() in listOf("vtt", "ttml", "srt") }
                        trackState.changeSubtitle(player, context, maxVideoHeight, playing, subtitle)
                    },
                    onBack = { back() }, onSettings = { qualityInitialPage = "menu"; showQuality = true }, onFullscreen = { setFullscreen(!fullscreen) },
                    onExpand = { settleMinimize(false) }, onClose = { closePlayer() },
                    onDrag = { if (fullscreen) dragFullscreenExit(it) else dragMinimize(it) },
                    onCancelDrag = { if (fullscreen) settleFullscreenExit(leave = false) else cancelMinimizeDrag() },
                    onRelease = { value, velocity ->
                        if (fullscreen) settleFullscreenExit(leave = swipeCommits(value, velocity))
                        else settleMinimize(swipeCommits(value, velocity), velocity, dragTravel.value)
                    })
                if (minimized && miniState.stashed != 0 && progress > .9f) MiniPlayerHandle(miniState.stashed, wide,
                    Modifier.align(if (miniState.stashed < 0) Alignment.TopStart else Alignment.TopEnd).offset(y = (miniPosition.y.dp + miniHeight / 2 - 54.dp).coerceAtLeast(0.dp))) { miniState.unstash() }
            }
        }
        pendingVideo?.takeIf { !fullscreen }?.let { pending ->
            BackHandler(enabled = !minimized) { settleMinimize(true) }
            val showPendingWatch by remember { derivedStateOf { watchFadeOf(minimizeAnim.value) < 1f } }
            if (showPendingWatch) PendingWatchScreen(
                pending,
                watchAlpha = { 1f - watchFadeOf(minimizeAnim.value) },
                watchOffset = { verticalProgressOf(minimizeAnim.value) },
            )
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
                val limits = MiniLimits.of(maxWidth, maxHeight, miniBottomClearance)
                miniState.limits = limits
                LaunchedEffect(limits) { miniState.settle(animate = minimized) }
                val miniWidth = (miniState.width.value.takeIf { it > 0f } ?: limits.default).dp
                val miniHeight = miniWidth * 9f / 16f
                val miniPosition = miniState.position.value
                val progress = minimizeAnim.value
                val collapse = collapseOf(progress)
                val verticalProgress = verticalProgressOf(progress)
                val frame = PlayerFrameLayout.calculatePending(
                    maxWidth = maxWidth, maxHeight = maxHeight,
                    collapse = collapse, verticalProgress = verticalProgress,
                    miniWidth = miniWidth, miniHeight = miniHeight,
                    miniPositionX = miniPosition.x, miniPositionY = miniPosition.y,
                    limits = limits,
                )
                val wide = frame.isWide
                val width = frame.width
                val height = frame.height
                val x = frame.x
                val y = frame.y
                val travel = frame.dragTravel
                PendingFloatingPlayer(
                    pending = pending, minimized = minimized, progress = collapse, miniState = miniState,
                    travelDistance = travel,
                    modifier = Modifier.offset { IntOffset(x.roundToPx(), y.roundToPx()) }.size(width, height),
                    onMinimize = { settleMinimize(true) },
                    onExpand = { settleMinimize(false) }, onClose = { closePlayer() },
                    onRetry = { openUrl(pending.url, pending, resumeLocal = pending.resumeLocal, keepMinimized = true) },
                    onDrag = { dragMinimize(it) }, onCancelDrag = { cancelMinimizeDrag() },
                    onRelease = { value, velocity -> settleMinimize(swipeCommits(value, velocity), velocity, travel.value) },
                )
                if (minimized && miniState.stashed != 0 && progress > .9f) MiniPlayerHandle(miniState.stashed, wide,
                    Modifier.align(if (miniState.stashed < 0) Alignment.TopStart else Alignment.TopEnd)
                        .offset(y = (miniPosition.y.dp + miniHeight / 2 - 54.dp).coerceAtLeast(0.dp))) { miniState.unstash() }
            }
        }
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
            OfflineMiniOverlay(bottomBar = miniBottomClearance)
        }
        if (showingDualWatch) {
            val sec = if (dualController.secondaryAllocated) PlaybackSessionHost.currentSecondaryPlayer() else null
            DualWatchScreen(
                controller = dualController,
                primaryPlayer = player,
                secondaryPlayer = sec,
                maxVideoHeight = maxVideoHeight,
                autoplay = autoplay,
                onAutoplayChange = { autoplay = it; watchPrefs.edit().putBoolean("autoplay", it).apply() },
                onSetMaxVideoHeight = { setMaxVideoHeightPreference(it) },
                scope = scope,
                onPickVideoForSlot = { slotId ->
                    dualController.pauseForOverlay(player, PlaybackSessionHost.currentSecondaryPlayer())
                    dualController.model.startPicking(slotId)
                    resetPickerNavigation()
                    dualWatchOpen = false
                    mainTab = "home"
                },
                onOpenChannel = { url ->
                    if (url.isNotBlank()) {
                        dualWatchOpen = false
                        openChannel(url)
                    }
                },
                onOpenLink = { info, url ->
                    val uri = runCatching { Uri.parse(if (url.startsWith("/")) "https://www.youtube.com$url" else url) }.getOrNull()
                    val host = uri?.host.orEmpty()
                    val path = uri?.path.orEmpty()
                    val isInAppNav = host.endsWith("youtu.be") || (host.contains("youtube.com") && (
                        path == "/playlist" || path == "/watch" || path.startsWith("/shorts/") ||
                            path.startsWith("/@") || path.startsWith("/channel/") || path.startsWith("/c/") || path.startsWith("/user/")
                    ))
                    if (isInAppNav) dualWatchOpen = false
                    openLink(info, url)
                },
                onShareVideo = { info -> shareVideo(info) },
                onCopyVideoLink = { info -> copyVideoLink(info) },
                onClipVideo = { info, slotPlayer -> clipVideoLink(info, slotPlayer) },
                onRateWatch = { info, delta -> rateWatch(info, delta) },
                onSaveWatch = { info -> saveWatch(info) },
                onSubscribeWatch = { info, sub -> subscribeWatch(info, sub) },
                onNotificationPreference = { channelId, pref -> setChannelNotificationPref(channelId, pref) },
                onStartDownload = { info, height, audio -> startDownload(info, height, audio) },
                onClose = {
                    saveDualSlotPosition(1)
                    saveDualSlotPosition(2)
                    dualWatchOpen = false
                },
            )
        }
      }
    }
}

