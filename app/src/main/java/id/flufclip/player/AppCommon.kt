package id.flufclip.player

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.PopupPositionProvider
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

internal val Background = Color(0xFF0F0F0F)
internal val Surface = Color(0xFF272727)
internal val SurfaceElevated = Color(0xFF212121)
internal val WatchActionSurface = Color(0xFF343434)
internal val HairlineBorder = Color(0xFF616161) // >= 3.1:1 against #0F0F0F (WCAG 1.4.11)
internal val DragHandleInk = Color(0xFF767676) // >= 4.2:1 against #0F0F0F
internal val TextPrimary = Color(0xFFF1F1F1)
internal val TextSecondary = Color(0xFFAAAAAA)
internal val TextSubMuted = Color(0xFF9E9E9E) // >= 5.58:1 against #272727
internal val Accent = Color(0xFFFF0033)
internal val LiveBadgeRed = Color(0xFFCC0000) // >= 5.89:1 with white label
internal val MembershipGreen = Color(0xFF6DD58C) // >= 10.5:1 on #0F0F0F
internal val MembershipSelectedTint = Color(0xFF34C77B) // >= 8.76:1 on #0F0F0F
internal val ErrorText = Color(0xFFFF8A80) // >= 6.5:1 on #272727, 8.4:1 on #0F0F0F
internal val CallToActionBlue = Color(0xFF3EA6FF)

/** Returns true when system animator transitions are disabled (reduced-motion accessibility). */
@Composable
internal fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            !android.animation.ValueAnimator.areAnimatorsEnabled()
        } else {
            runCatching {
                android.provider.Settings.Global.getFloat(
                    context.contentResolver,
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
                ) == 0f
            }.getOrDefault(false)
        }
    }
}

private val MenuShape = RoundedCornerShape(12.dp)
private val MenuContainer = Color(0xFF282828)
private val MenuBorder = Color.White.copy(alpha = 0.08f)

/**
 * Panel kecil untuk menu ⋮ / sort / filter, pengganti DropdownMenu M3 agar gayanya seragam
 * (#282828, sudut 12dp, garis tipis) dan muncul membesar + memudar dari sisi tombol pemicunya.
 */
@Composable
internal fun FlufMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = expanded
    if (!visibleState.currentState && !visibleState.targetState) return
    val reduceMotion = rememberReduceMotion()
    val marginPx = with(LocalDensity.current) { 48.dp.roundToPx() }
    var origin by remember { mutableStateOf(TransformOrigin.Center) }
    val positionProvider = remember(marginPx) { FlufMenuPositionProvider(marginPx) { origin = it } }
    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true)
    ) {
        val progress by rememberTransition(visibleState, label = "FlufMenu").animateFloat(
            transitionSpec = {
                when {
                    reduceMotion -> snap()
                    targetState -> spring(dampingRatio = 0.8f, stiffness = 700f)
                    else -> tween(durationMillis = 110, easing = FastOutLinearInEasing)
                }
            },
            label = "FlufMenuProgress"
        ) { if (it) 1f else 0f }
        Column(
            modifier = Modifier
                .graphicsLayer {
                    val scale = 0.88f + 0.12f * progress
                    scaleX = scale
                    scaleY = scale
                    alpha = progress.coerceIn(0f, 1f)
                    transformOrigin = origin
                }
                .shadow(6.dp, MenuShape)
                .background(MenuContainer, MenuShape)
                .border(1.dp, MenuBorder, MenuShape)
                .padding(vertical = 6.dp)
                .width(IntrinsicSize.Max)
                .verticalScroll(rememberScrollState()),
            content = content
        )
    }
}

/** Posisi ala DropdownMenu M3: di bawah tombol (di atasnya kalau tidak muat), rata kiri lalu kanan tombol. */
private class FlufMenuPositionProvider(
    private val marginPx: Int,
    private val onOrigin: (TransformOrigin) -> Unit
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val w = popupContentSize.width
        val h = popupContentSize.height
        val alignStart = anchorBounds.left
        val alignEnd = anchorBounds.right - w
        val xOptions = if (layoutDirection == LayoutDirection.Ltr) listOf(alignStart, alignEnd) else listOf(alignEnd, alignStart)
        val x = xOptions.firstOrNull { it >= 0 && it + w <= windowSize.width }
            ?: alignEnd.coerceIn(0, (windowSize.width - w).coerceAtLeast(0))
        val maxY = (windowSize.height - marginPx - h).coerceAtLeast(0)
        val y = listOf(anchorBounds.bottom, anchorBounds.top - h).firstOrNull { it in marginPx..maxY }
            ?: anchorBounds.bottom.coerceIn(0, maxY)
        onOrigin(TransformOrigin(pivot(anchorBounds.left, anchorBounds.right, x, w), pivot(anchorBounds.top, anchorBounds.bottom, y, h)))
        return IntOffset(x, y)
    }

    // Titik asal animasi: tengah bagian menu yang bersinggungan dengan tombol, atau sisi menu terdekat ke tombol.
    private fun pivot(anchorStart: Int, anchorEnd: Int, menuStart: Int, menuSize: Int): Float {
        if (menuSize <= 0) return 0f
        val menuEnd = menuStart + menuSize
        return when {
            menuStart >= anchorEnd -> 0f
            menuEnd <= anchorStart -> 1f
            else -> ((maxOf(anchorStart, menuStart) + minOf(anchorEnd, menuEnd)) / 2f - menuStart) / menuSize
        }
    }
}

/**
 * Menentukan apakah layout layar tonton menggunakan 2 kolom lebar (seperti YouTube `qye.java`),
 * mencakup layar lebar ekspansif (>= 840dp) atau tablet/foldable dalam posisi landscape (>= 600dp dan lebar > tinggi).
 */
internal fun isWideWatchLayout(width: Dp, height: Dp): Boolean {
    return width >= 840.dp || (width >= 600.dp && width > height)
}

internal fun wideWatchPlayerWidth(width: Dp): Dp {
    val available = (width - 24.dp).coerceAtLeast(0.dp)
    return available - minOf(available / 3f, 400.dp)
}

/** YouTube `yt_sys_measurement_avatar_size_*` / `avatar.eml` discrete dp ladder. */
internal enum class YtAvatarSize(val dp: Dp) {
    MINI(16.dp),
    CONDENSED(24.dp),
    COMPACT(32.dp),
    COZY(36.dp),
    COMFORTABLE(40.dp),
    EXPANDED(48.dp),
    PROMINENT(56.dp),
    HERO(72.dp),
    LEGEND(120.dp),
    XLARGE(144.dp),
    XXLARGE(160.dp);

    val intDp: Int get() = dp.value.toInt()
}

internal val YtCompactBarSlotWidth = 41.dp
internal val YtStandardTouchTarget = 48.dp
internal val YtCompactPillHeight = 32.dp
internal val YtStandardPillHeight = 36.dp

/** Slot width per compact Watch action icon (`compactify_video_action_bar.eml-js`: 41dp phone, 48dp wide). */
internal fun compactWatchActionSlotWidth(containerWidth: Dp): Dp =
    if (containerWidth >= 600.dp) YtStandardTouchTarget else YtCompactBarSlotWidth

/** Channel header avatar size across window breakpoints (`page_header_inner.eml-js`: <=528 / <=840 / >840). */
internal fun channelHeaderAvatarSize(containerWidth: Dp): Dp = when {
    containerWidth <= 528.dp -> YtAvatarSize.HERO.dp
    containerWidth <= 840.dp -> YtAvatarSize.LEGEND.dp
    else -> YtAvatarSize.XXLARGE.dp
}

internal fun videoKey(url: String): String {
    if (url.length == 11 && url.all { it.isLetterOrDigit() || it == '_' || it == '-' }) return url
    Regex("[?&]v=([A-Za-z0-9_-]{11})").find(url)?.groupValues?.get(1)?.let { return it }
    Regex("(?:/shorts/|/live/|/embed/|youtu\\.be/)([A-Za-z0-9_-]{11})").find(url)?.groupValues?.get(1)?.let { return it }
    return runCatching {
        val uri = Uri.parse(url)
        uri.getQueryParameter("v")
            ?: if (uri.host == "youtu.be" || uri.pathSegments.firstOrNull() in setOf("shorts", "live", "embed")) uri.pathSegments.lastOrNull().orEmpty() else url
    }.getOrDefault(url)
}

/**
 * Status live item yang sedang dimuat, diikat ke mediaId supaya status video sebelumnya tidak terbawa.
 * Dipakai untuk video yang tipenya tidak membawa LIVE_STREAM (hasil fallback yt-dlp).
 */
@Composable
internal fun rememberPlayerLive(player: ExoPlayer, mediaKey: String?): Boolean {
    var live by remember(player, mediaKey) { mutableStateOf(false) }
    DisposableEffect(player, mediaKey) {
        fun sync() {
            live = mediaKey != null && player.currentMediaItem?.mediaId == mediaKey && player.isCurrentMediaItemLive
        }
        val listener = object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) = sync()
        }
        player.addListener(listener)
        sync()
        onDispose { player.removeListener(listener) }
    }
    return live
}

/** ExoPlayer membungkus error HLS di PlaybackException, jadi periksa rantai cause-nya. */
internal fun Throwable.causedByBehindLiveWindow(): Boolean =
    generateSequence(this) { it.cause }.take(8).any { it is BehindLiveWindowException }

/** Status bar height from framework resources, so it stays the same while the bar is hidden in fullscreen. */
internal fun statusBarPixels(context: Context): Int {
    val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
    return if (id > 0) context.resources.getDimensionPixelSize(id) else 0
}

internal fun formatCount(count: Long): String = when {
    count >= 1_000_000_000 -> String.format(java.util.Locale.US, "%.1fB", count / 1_000_000_000.0).replace(".0B", "B")
    count >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", count / 1_000_000.0).replace(".0M", "M")
    count >= 10_000 -> "${count / 1_000}K"
    count >= 1_000 -> String.format(java.util.Locale.US, "%.1fK", count / 1_000.0).replace(".0K", "K")
    else -> count.toString()
}

internal fun StreamInfoItem.isOngoingLive(): Boolean =
    streamType == org.schabi.newpipe.extractor.stream.StreamType.LIVE_STREAM ||
        streamType == org.schabi.newpipe.extractor.stream.StreamType.AUDIO_LIVE_STREAM

internal fun StreamInfo.isOngoingLive(): Boolean =
    streamType == org.schabi.newpipe.extractor.stream.StreamType.LIVE_STREAM ||
    streamType == org.schabi.newpipe.extractor.stream.StreamType.AUDIO_LIVE_STREAM

/** Enables transparent edge-to-edge system bars, disables forced contrast scrims, and extends into display cutouts. */
internal fun ComponentActivity.enableFlufEdgeToEdge() {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        window.isNavigationBarContrastEnforced = false
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 35) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }
}

/** Applies top status bar / cutout and horizontal side-nav / cutout padding while leaving bottom nav edge-to-edge. */
@Composable
internal fun Modifier.topAndHorizontalSafeInsets(): Modifier =
    windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))

/** Bottom system navigation bar height in dp, used to pad scroll lists behind the edge-to-edge navbar. */
@Composable
internal fun navBarBottomPadding(): Dp =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

