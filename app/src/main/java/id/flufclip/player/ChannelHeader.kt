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
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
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

internal fun resolveChannelTabOrder(
    rawTabs: List<String>,
    hasMembership: Boolean
): List<String> {
    val priority = listOf(
        VideoRepository.TAB_HOME,
        ChannelTabs.VIDEOS,
        ChannelTabs.SHORTS,
        ChannelTabs.LIVESTREAMS,
        ChannelTabs.PLAYLISTS,
        VideoRepository.TAB_POSTS
    )
    val base = rawTabs.filter { it != VideoRepository.TAB_MEMBERSHIP }.distinct()
    val ordered = priority.filter { it in base } + base.filter { it !in priority }
    return if (hasMembership) ordered + VideoRepository.TAB_MEMBERSHIP else ordered
}

/** Tinggi pil Subscribe / Join / Community di header channel YouTube (diukur 40dp). */
private val ChannelHeaderPillHeight = 40.dp

internal fun channelDescription(page: ChannelPage): String =
    page.uiData?.description?.takeIf { it.isNotBlank() } ?: page.info.description.orEmpty().trim()

internal fun channelLinks(page: ChannelPage): List<ChannelLink> {
    val fromUi = page.uiData?.links.orEmpty()
    if (fromUi.isNotEmpty()) return fromUi
    return page.info.donationLinks.orEmpty().map { link ->
        val host = runCatching { Uri.parse(link).host?.removePrefix("www.") }.getOrNull() ?: link
        ChannelLink(host, link)
    }.distinctBy { it.url }
}

internal fun formatChannelMetaLines(
    handle: String,
    subscriberCountText: String?,
    videoCountText: String?
): Pair<String, String> {
    val line1 = handle.trim()
    val line2 = listOfNotNull(
        subscriberCountText?.trim()?.takeIf { it.isNotBlank() },
        videoCountText?.trim()?.takeIf { it.isNotBlank() }
    ).joinToString(" · ")
    return line1 to line2
}

@Composable internal fun ChannelHeader(
    page: ChannelPage,
    selectedTab: String,
    isLive: Boolean = false,
    channelSort: ChannelSortOrder = ChannelSortOrder.LATEST,
    channelAccessFilter: ChannelAccessFilter = ChannelAccessFilter.ALL,
    playlistSort: PlaylistSortOrder = PlaylistSortOrder.RECENT,
    subscribedChannels: List<SubsChannel> = emptyList(),
    onSubscribe: (Boolean) -> Unit,
    onNotificationPreference: (NotificationPreference) -> Unit = {},
    onSelectSort: (ChannelSortOrder) -> Unit = {},
    onSelectAccessFilter: (ChannelAccessFilter) -> Unit = {},
    onSelectPlaylistSort: (PlaylistSortOrder) -> Unit = {},
    onOpenAbout: () -> Unit,
    onTab: (String) -> Unit
) {
    val tabNames = mapOf(
        VideoRepository.TAB_HOME to "Home",
        ChannelTabs.VIDEOS to "Videos",
        ChannelTabs.SHORTS to "Shorts",
        ChannelTabs.LIVESTREAMS to "Live",
        ChannelTabs.PLAYLISTS to "Playlists",
        VideoRepository.TAB_POSTS to "Posts",
        ChannelTabs.CHANNELS to "Channels",
        ChannelTabs.TRACKS to "Tracks",
        ChannelTabs.ALBUMS to "Albums",
        ChannelTabs.LIKES to "Liked",
        VideoRepository.TAB_MEMBERSHIP to "Membership"
    )
    val uiData = page.uiData
    val baseTabs = remember(page.info.tabs, uiData, selectedTab) {
        buildList {
            if (uiData?.hasHomeTab == true || uiData?.homeShelves?.isNotEmpty() == true || selectedTab == VideoRepository.TAB_HOME) {
                add(VideoRepository.TAB_HOME)
            }
            page.info.tabs.mapNotNullTo(this) { tab ->
                tab.contentFilters.firstOrNull { filter -> filter in tabNames }
            }
            if (uiData?.hasPostsTab == true || selectedTab == VideoRepository.TAB_POSTS) {
                add(VideoRepository.TAB_POSTS)
            }
        }.distinct()
    }
    val tabs = resolveChannelTabOrder(baseTabs, page.hasMembership)

    val description = remember(page.info, uiData) { channelDescription(page) }
    val allLinks = remember(page.info, uiData) { channelLinks(page) }
    val linksSummaryText = remember(uiData, allLinks) {
        uiData?.linksSummary?.takeIf { it.isNotBlank() } ?: when (allLinks.size) {
            0 -> null
            1 -> allLinks[0].title
            else -> "${allLinks[0].title} and ${allLinks.size - 1} more ${if (allLinks.size - 1 == 1) "link" else "links"}"
        }
    }
    val handle = remember(page.info, uiData) {
        uiData?.handle?.takeIf { it.isNotBlank() } ?: run {
            val urlMatch = Regex("/@([\\w\\.-]+)").find(page.info.url)?.groupValues?.get(1)
            if (!urlMatch.isNullOrBlank()) "@$urlMatch"
            else if (page.info.name.isNotBlank()) "@${page.info.name.replace("\\s+".toRegex(), "").lowercase()}"
            else ""
        }
    }
    val (metaLine1, metaLine2) = remember(handle, page.info.subscriberCount, uiData) {
        val subsText = uiData?.subscriberCountText?.takeIf { it.isNotBlank() }
            ?: if (page.info.subscriberCount >= 0) "${formatCount(page.info.subscriberCount)} subscribers" else null
        formatChannelMetaLines(handle, subsText, uiData?.videoCountText)
    }

    val subState = Engagement.subscription(page.info.id)
    val inSubscribedList = remember(subscribedChannels, page.info.id, page.info.url) {
        subscribedChannels.any {
            it.id == page.info.id || (!page.info.url.isNullOrBlank() && it.url == page.info.url)
        }
    }
    val isSubscribed = subState.subscribed ?: if (inSubscribedList) true else uiData?.isSubscribed ?: false
    val hasPostsTab = uiData?.hasPostsTab == true || selectedTab == VideoRepository.TAB_POSTS

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 600.dp
        val avatarSize = channelHeaderAvatarSize(maxWidth)
        val outerAvatarSize = if (isLive) avatarSize + 8.dp else avatarSize

        // Deskripsi, link, dan tombol: di ponsel di bawah avatar, di tablet di kolom kanan avatar seperti YouTube.
        val headerDescription: @Composable () -> Unit = {
            if (description.isNotBlank()) {
                val cleanDesc = remember(description) {
                    description.replace("\r", "").replace("\n", " ").trim()
                }
                var maxDescChars by remember(cleanDesc) { mutableStateOf<Int?>(null) }
                val truncated = maxDescChars != null && maxDescChars!! < cleanDesc.length
                val snippet = if (truncated) cleanDesc.take(maxDescChars!!).trimEnd() else cleanDesc
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 2.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onOpenAbout)
                        .padding(vertical = 2.dp),
                    contentAlignment = Alignment.TopStart
                ) {
                    Text(
                        text = buildAnnotatedString {
                            append(snippet)
                            append(" ")
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = TextPrimary)) {
                                append("...more")
                            }
                        },
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { layout ->
                            if (layout.hasVisualOverflow) {
                                val current = maxDescChars
                                if (current == null && layout.lineCount >= 2) {
                                    val lineEnd = layout.getLineEnd(1, visibleEnd = true)
                                    maxDescChars = (lineEnd - 9).coerceAtLeast(1)
                                } else if (current != null && current > 1) {
                                    maxDescChars = (current - 4).coerceAtLeast(1)
                                }
                            }
                        }
                    )
                }
            }
        }
        val headerLinks: @Composable () -> Unit = {
            if (linksSummaryText != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 4.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onOpenAbout)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Link,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = linksSummaryText,
                        color = TextPrimary,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        val headerButtons: @Composable () -> Unit = {
            Row(
                modifier = (if (wide) Modifier else Modifier.fillMaxWidth()).padding(top = 6.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SubscribeButton(
                    subscribed = isSubscribed,
                    onSubscribe = { onSubscribe(true) },
                    onUnsubscribe = { onSubscribe(false) },
                    channelName = page.info.name,
                    notificationPreference = subState.notificationPreference,
                    onNotificationPreference = onNotificationPreference,
                    fullWidth = !wide,
                    pillHeight = ChannelHeaderPillHeight,
                    modifier = if (wide) Modifier else Modifier.weight(1f)
                )
                // YouTube hanya menampilkan satu tombol kedua: Join/See perks bila ada membership, selain itu Community.
                if (page.hasMembership) {
                    ChannelJoinPill(
                        label = page.membershipUi?.headerButtonLabel ?: "Join",
                        fullWidth = !wide,
                        onClick = { onTab(VideoRepository.TAB_MEMBERSHIP) },
                        modifier = if (wide) Modifier else Modifier.weight(1f)
                    )
                } else if (hasPostsTab) {
                    ChannelCommunityPill(
                        fullWidth = !wide,
                        onClick = { onTab(VideoRepository.TAB_POSTS) },
                        modifier = if (wide) Modifier else Modifier.weight(1f)
                    )
                }
            }
        }

        Column(Modifier.fillMaxWidth()) {
            val banner = page.info.banners.lastOrNull()?.url
            if (banner != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (wide) Modifier.aspectRatio(6f).heightIn(min = 128.dp, max = 184.dp)
                            else Modifier.aspectRatio(3.8f).heightIn(min = 88.dp, max = 124.dp)
                        )
                        .clip(RoundedCornerShape(if (wide) 14.dp else 12.dp))
                        .background(Surface)
                ) {
                    AsyncImage(
                        model = banner,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(Modifier.height(if (wide) 16.dp else 12.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(contentAlignment = Alignment.BottomCenter) {
                    Box(
                        modifier = Modifier
                            .size(outerAvatarSize)
                            .then(
                                if (isLive) Modifier
                                    .border(width = 2.5.dp, color = LiveBadgeRed, shape = CircleShape)
                                    .padding(4.dp)
                                else Modifier.border(width = 0.5.dp, color = Color.White.copy(alpha = 0.12f), shape = CircleShape)
                            )
                            .clip(CircleShape)
                            .background(Surface)
                    ) {
                        AsyncImage(
                            model = page.info.avatars.lastOrNull()?.url,
                            contentDescription = "${page.info.name} avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (isLive) {
                        Box(
                            modifier = Modifier
                                .offset(y = 6.dp)
                                .background(LiveBadgeRed, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                "LIVE",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
                Spacer(Modifier.width(if (wide) 16.dp else 14.dp))
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = page.info.name,
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = YouTubeSansBold,
                                fontWeight = FontWeight.Bold,
                                // SS YouTube tablet: nama channel ±32sp.
                                fontSize = if (wide) 32.sp else 24.sp,
                                lineHeight = if (wide) 38.sp else 28.sp,
                                letterSpacing = (-0.2).sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (page.info.isVerified) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Verified",
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (metaLine1.isNotBlank()) {
                        Text(
                            text = metaLine1,
                            color = TextPrimary,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    if (metaLine2.isNotBlank()) {
                        Text(
                            text = metaLine2,
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                    }
                    // SS YouTube tablet: deskripsi, link, dan tombol berada di kolom kanan avatar.
                    if (wide) {
                        headerDescription()
                        headerLinks()
                        headerButtons()
                    }
                }
            }

            if (!wide) {
                headerDescription()
                headerLinks()
                headerButtons()
            }

            // FeedGrid memberi padding 16dp (ponsel dan tablet); tab bar YouTube tetap bisa digeser sampai tepi layar
            // dan tab pertama sejajar dengan tepi avatar/banner.
            Column(
                modifier = Modifier.layout { measurable, constraints ->
                    val bleed = 16.dp.roundToPx()
                    val width = constraints.maxWidth + bleed * 2
                    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                    layout(constraints.maxWidth, placeable.height) { placeable.place(-bleed, 0) }
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp)
                ) {
                    tabs.forEach { tab ->
                        val isSelected = tab == selectedTab
                        val tabColor = if (isSelected) TextPrimary else TextSecondary
                        Column(
                            // Konten tab (teks + indikator) minimal 48dp seperti YouTube, ditambah padding 12dp kiri/kanan.
                            modifier = Modifier
                                .widthIn(min = 72.dp)
                                .width(IntrinsicSize.Max)
                                .height(48.dp)
                                .semantics { this.selected = isSelected }
                                .clickable { onTab(tab) }
                                .padding(horizontal = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tabNames[tab] ?: tab,
                                    color = tabColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        fontSize = 16.sp,
                                        lineHeight = 20.sp
                                    )
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                                    .background(if (isSelected) TextPrimary else Color.Transparent)
                            )
                        }
                    }
                }
                // SS YouTube tablet: garis 1px putih 20% di bawah tab; di ponsel YouTube tidak memakainya (D2).
                if (wide) HorizontalDivider(thickness = Dp.Hairline, color = Color.White.copy(alpha = 0.2f))
            }

            ChannelTabFilterBar(
                selectedTab = selectedTab,
                hasMembership = page.hasMembership,
                channelSort = channelSort,
                channelAccessFilter = channelAccessFilter,
                playlistSort = playlistSort,
                onSelectSort = onSelectSort,
                onSelectAccessFilter = onSelectAccessFilter,
                onSelectPlaylistSort = onSelectPlaylistSort
            )
        }
    }
}

/**
 * Halaman About channel seperti YouTube: section Description, Links (favicon), dan More info
 * (URL channel, negara, tanggal bergabung, total views). Ditampilkan FeedGrid di bawah top bar channel.
 */
@Composable
internal fun ChannelAboutPage(
    page: ChannelPage,
    bottomPadding: Dp,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val aboutToken = page.uiData?.aboutToken
    val about by produceState<ChannelAbout?>(null, aboutToken) {
        value = aboutToken?.let { token ->
            try {
                HomeFeed.fetchChannelAbout(token)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }
    val description = about?.description ?: page.info.description?.trim()?.takeIf { it.isNotBlank() } ?: channelDescription(page)
    val links = about?.links?.takeIf { it.isNotEmpty() } ?: channelLinks(page)
    val channelUrl = about?.channelUrl ?: page.info.url
    val channelUrlText = about?.channelUrlText ?: page.info.url.removePrefix("https://").removePrefix("http://")
    fun open(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    val headingStyle = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
    val bodyStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp)

    @Composable
    fun InfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: (() -> Unit)? = null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(24.dp))
            Text(
                text = text,
                color = if (onClick != null) CallToActionBlue else TextPrimary,
                style = bodyStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    Column(
        modifier = modifier
            .background(Background)
            // Menahan ketukan agar tidak tembus ke grid channel di bawah halaman ini.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomPadding)
    ) {
        if (description.isNotBlank()) {
            Text("Description", color = TextPrimary, style = headingStyle)
            Text(description, color = TextPrimary, style = bodyStyle, modifier = Modifier.padding(top = 8.dp, bottom = 24.dp))
        }
        if (links.isNotEmpty()) {
            Text("Links", color = TextPrimary, style = headingStyle, modifier = Modifier.padding(bottom = 4.dp))
            links.forEach { link ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable { open(link.url) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        if (link.faviconUrl != null) {
                            AsyncImage(model = link.faviconUrl, contentDescription = null, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Default.Link, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(20.dp))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(link.title, color = TextPrimary, style = bodyStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            link.displayUrl ?: link.url.removePrefix("https://").removePrefix("http://").removePrefix("www."),
                            color = CallToActionBlue,
                            style = bodyStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Text("More info", color = TextPrimary, style = headingStyle, modifier = Modifier.padding(bottom = 4.dp))
        if (channelUrl.isNotBlank()) InfoRow(Icons.Outlined.Language, channelUrlText) { open(channelUrl) }
        about?.country?.let { InfoRow(Icons.Outlined.Language, it) }
        about?.joinedDateText?.let { InfoRow(Icons.Outlined.Info, it) }
        about?.viewCountText?.let { InfoRow(Icons.AutoMirrored.Filled.TrendingUp, it) }
    }
}

@Composable
private fun ChannelTabFilterBar(
    selectedTab: String,
    hasMembership: Boolean,
    channelSort: ChannelSortOrder,
    channelAccessFilter: ChannelAccessFilter,
    playlistSort: PlaylistSortOrder,
    onSelectSort: (ChannelSortOrder) -> Unit,
    onSelectAccessFilter: (ChannelAccessFilter) -> Unit,
    onSelectPlaylistSort: (PlaylistSortOrder) -> Unit
) {
    when (selectedTab) {
        ChannelTabs.VIDEOS, ChannelTabs.LIVESTREAMS, ChannelTabs.SHORTS -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChannelSortOrder.entries.forEach { sortOrder ->
                    ChannelFilterChip(
                        label = sortOrder.label,
                        selected = channelSort == sortOrder,
                        onClick = { onSelectSort(sortOrder) }
                    )
                }
                if (hasMembership) {
                    ChannelFilterChip(
                        label = "Members only",
                        selected = channelAccessFilter == ChannelAccessFilter.MEMBERS_ONLY,
                        onClick = {
                            onSelectAccessFilter(
                                if (channelAccessFilter == ChannelAccessFilter.MEMBERS_ONLY) ChannelAccessFilter.ALL
                                else ChannelAccessFilter.MEMBERS_ONLY
                            )
                        }
                    )
                    ChannelFilterChip(
                        label = "Public",
                        selected = channelAccessFilter == ChannelAccessFilter.PUBLIC,
                        onClick = {
                            onSelectAccessFilter(
                                if (channelAccessFilter == ChannelAccessFilter.PUBLIC) ChannelAccessFilter.ALL
                                else ChannelAccessFilter.PUBLIC
                            )
                        }
                    )
                }
            }
        }
        ChannelTabs.PLAYLISTS -> {
            var sortMenuOpen by remember { mutableStateOf(false) }
            Box(Modifier.padding(top = 6.dp)) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { sortMenuOpen = true }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Sort by",
                        color = TextPrimary,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                FlufMenu(
                    expanded = sortMenuOpen,
                    onDismissRequest = { sortMenuOpen = false },
                ) {
                    PlaylistSortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                            text = { Text(order.label, color = TextPrimary) },
                            leadingIcon = if (playlistSort == order) {
                                { Icon(Icons.Default.Check, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp)) }
                            } else null,
                            onClick = {
                                sortMenuOpen = false
                                onSelectPlaylistSort(order)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(34.dp)
                .clip(shape)
                .background(if (selected) TextPrimary else Surface)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) Background else TextPrimary,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium)
            )
        }
    }
}

@Composable
private fun ChannelCommunityPill(
    fullWidth: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(50)
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = (if (fullWidth) Modifier.fillMaxWidth() else Modifier.widthIn(min = 112.dp))
                .height(ChannelHeaderPillHeight)
                .raisedWatchAction(interaction = interaction)
                .padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            Icon(
                imageVector = Icons.Outlined.People,
                contentDescription = null,
                tint = TextPrimary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Community",
                color = TextPrimary,
                maxLines = 1,
                softWrap = false,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.sp
                )
            )
        }
    }
}

@Composable
private fun ChannelJoinPill(
    label: String = "Join",
    fullWidth: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(50)
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = (if (fullWidth) Modifier.fillMaxWidth() else Modifier.widthIn(min = 82.dp))
                .height(ChannelHeaderPillHeight)
                .raisedWatchAction(interaction = interaction)
                .padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            // Join dan See perks sama-sama memakai ikon bintang dalam lingkaran dari YouTube.
            Icon(
                painter = painterResource(R.drawable.yt_fill_star_circle),
                contentDescription = null,
                tint = TextPrimary,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = label,
                color = TextPrimary,
                maxLines = 1,
                softWrap = false,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.sp
                )
            )
        }
    }
}

@Composable
internal fun rememberChannelSkeletonColors(): Pair<Color, Color> {
    if (rememberReduceMotion()) return Surface to SurfaceElevated
    val transition = rememberInfiniteTransition(label = "channelSkeleton")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "channelSkeletonPulse"
    )
    val primary = lerp(Color(0xFF1E1E1E), Color(0xFF2B2B2B), pulse)
    val secondary = lerp(Color(0xFF181818), Color(0xFF232323), pulse)
    return primary to secondary
}

@Composable
internal fun ChannelHeaderSkeleton(
    pending: PendingChannel?,
    primaryColor: Color,
    secondaryColor: Color,
) {
    val previewName = pending?.name?.takeIf { it.isNotBlank() }
    val previewAvatar = pending?.avatarUrl?.takeIf { it.isNotBlank() }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 600.dp
        val avatarSize = channelHeaderAvatarSize(maxWidth)

        val skeletonDescAndButtons: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(if (wide) 0.72f else 0.92f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(secondaryColor)
                )
                Box(
                    Modifier
                        .fillMaxWidth(if (wide) 0.45f else 0.62f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(secondaryColor)
                )
            }
            Row(
                modifier = (if (wide) Modifier else Modifier.fillMaxWidth()).padding(top = 10.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = (if (wide) Modifier.width(116.dp) else Modifier.weight(1f))
                        .height(ChannelHeaderPillHeight)
                        .clip(RoundedCornerShape(50))
                        .background(primaryColor)
                )
                Box(
                    modifier = (if (wide) Modifier.width(96.dp) else Modifier.weight(1f))
                        .height(ChannelHeaderPillHeight)
                        .clip(RoundedCornerShape(50))
                        .background(secondaryColor)
                )
            }
        }

        Column(Modifier.fillMaxWidth()) {
            // Banner placeholder dengan rasio identik ChannelHeader.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (wide) Modifier.aspectRatio(6f).heightIn(min = 128.dp, max = 184.dp)
                        else Modifier.aspectRatio(3.8f).heightIn(min = 88.dp, max = 124.dp)
                    )
                    .clip(RoundedCornerShape(if (wide) 14.dp else 12.dp))
                    .background(primaryColor)
            )
            Spacer(Modifier.height(if (wide) 16.dp else 12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(avatarSize)
                        .border(width = 0.5.dp, color = Color.White.copy(alpha = 0.12f), shape = CircleShape)
                        .clip(CircleShape)
                        .background(primaryColor)
                ) {
                    if (previewAvatar != null) {
                        AsyncImage(
                            model = previewAvatar,
                            contentDescription = previewName?.let { "$it avatar" },
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Spacer(Modifier.width(if (wide) 16.dp else 14.dp))
                Column(Modifier.weight(1f)) {
                    if (previewName != null) {
                        Text(
                            text = previewName,
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = YouTubeSansBold,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (wide) 32.sp else 24.sp,
                                lineHeight = if (wide) 38.sp else 28.sp,
                                letterSpacing = (-0.2).sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Box(
                            Modifier
                                .fillMaxWidth(0.58f)
                                .height(if (wide) 30.dp else 22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(primaryColor)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier
                            .fillMaxWidth(0.36f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(secondaryColor)
                    )
                    Spacer(Modifier.height(5.dp))
                    Box(
                        Modifier
                            .fillMaxWidth(0.50f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(secondaryColor)
                    )
                    if (wide) {
                        skeletonDescAndButtons()
                    }
                }
            }

            if (!wide) {
                skeletonDescAndButtons()
            }

            // Tab bar placeholder dengan bleed horizontal identik ChannelHeader.
            Column(
                modifier = Modifier.layout { measurable, constraints ->
                    val bleed = 16.dp.roundToPx()
                    val width = constraints.maxWidth + bleed * 2
                    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                    layout(constraints.maxWidth, placeable.height) { placeable.place(-bleed, 0) }
                }
            ) {
                val tabWidths = remember { listOf(48.dp, 54.dp, 50.dp, 40.dp, 62.dp) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .padding(horizontal = 4.dp)
                ) {
                    tabWidths.forEachIndexed { idx, tabW ->
                        Column(
                            modifier = Modifier
                                .widthIn(min = 72.dp)
                                .height(48.dp)
                                .padding(horizontal = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    Modifier
                                        .width(tabW)
                                        .height(14.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (idx == 0) primaryColor else secondaryColor)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(tabW)
                                    .height(2.dp)
                                    .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                                    .background(if (idx == 0) primaryColor else Color.Transparent)
                            )
                        }
                    }
                }
                if (wide) HorizontalDivider(thickness = Dp.Hairline, color = Color.White.copy(alpha = 0.2f))
            }
        }
    }
}

