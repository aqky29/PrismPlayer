package id.flufclip.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.localization.DateWrapper
import org.schabi.newpipe.extractor.stream.Description
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamSegment
import kotlin.math.roundToInt

internal val LinkBlue = Color(0xFF3EA6FF)
internal val Muted = Color(0xFFAAAAAA)
private val PanelLine = Color(0xFF303030)

/** Comment thread of the open video; shared by the teaser card under the video and the comments panel. */
internal class CommentsState(val url: String, private val scope: CoroutineScope) {
    var info by mutableStateOf<CommentsInfo?>(null)
    var items by mutableStateOf<List<CommentsInfoItem>>(emptyList())
    var next by mutableStateOf<Page?>(null)
    var loading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    suspend fun load() {
        loading = true; error = null
        try {
            val result = VideoRepository.comments(url)
            info = result; items = result.relatedItems; next = result.nextPage
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = "Failed to load comments: ${e.message ?: "try again"}" }
        finally { loading = false }
    }
    fun retry() { scope.launch { load() } }
    fun loadMore() {
        val source = info ?: return
        val page = next ?: return
        if (loading) return
        loading = true; error = null
        scope.launch {
            try {
                val result = VideoRepository.moreComments(source, page)
                val updated = (items + result.items).distinctBy { it.commentId ?: "${it.uploaderName}:${it.commentText?.content}" }
                next = if (updated.size == items.size) null else result.next
                items = updated
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = "Failed to load more comments: ${e.message ?: "try again"}" }
            finally { loading = false }
        }
    }
}

@Composable internal fun rememberComments(url: String): CommentsState {
    val scope = rememberCoroutineScope()
    val state = remember(url) { CommentsState(url, scope) }
    LaunchedEffect(state) { state.load() }
    return state
}

// ---------- formatting ----------

private val UrlOrTimestamp = Regex("(https?://[^\\s<]+)|(?<![\\d:])(?:(\\d{1,2}):)?(\\d{1,2}):(\\d{2})(?![\\d:])")

/** HTML with links for a description or comment; plain text gets its URLs and timestamps linked like on YouTube. */
internal fun richHtml(description: Description?): String {
    val content = description?.content.orEmpty()
    if (description?.type == Description.HTML) return content
    val escaped = android.text.TextUtils.htmlEncode(content)
    return UrlOrTimestamp.replace(escaped) { match ->
        val url = match.groups[1]?.value
        if (url != null) "<a href=\"$url\">$url</a>"
        else {
            val h = match.groups[2]?.value?.toInt() ?: 0
            val seconds = h * 3600 + match.groups[3]!!.value.toInt() * 60 + match.groups[4]!!.value.toInt()
            "<a href=\"flufseek:$seconds\">${match.value}</a>"
        }
    }.replace("\n", "<br>")
}

internal fun plainText(description: Description?): String {
    val content = description?.content.orEmpty()
    return if (description?.type == Description.HTML) android.text.Html.fromHtml(content, android.text.Html.FROM_HTML_MODE_COMPACT).toString().trim() else content.trim()
}

internal fun relativeTime(date: DateWrapper?, fallback: String?): String? {
    val time = date?.offsetDateTime() ?: return fallback?.takeIf { it.isNotBlank() }
    val seconds = java.time.Duration.between(time, java.time.OffsetDateTime.now()).seconds.coerceAtLeast(0)
    val (value, unit) = when {
        seconds < 60 -> return "Just now"
        seconds < 3_600 -> seconds / 60 to "minute"
        seconds < 86_400 -> seconds / 3_600 to "hour"
        seconds < 604_800 -> seconds / 86_400 to "day"
        seconds < 2_592_000 -> seconds / 604_800 to "week"
        seconds < 31_536_000 -> seconds / 2_592_000 to "month"
        else -> seconds / 31_536_000 to "year"
    }
    return "$value $unit${if (value == 1L) "" else "s"} ago"
}

/**
 * Teks tanggal mulai siaran live seperti `dateText` dari server YouTube ("Started streaming on Jun 15, 2026" untuk siaran lama,
 * "Started streaming 2 hours ago" untuk yang baru). Ambang tujuh hari antara bentuk relatif dan tanggal penuh adalah pilihan
 * sendiri (server tidak menyebutnya). Mengembalikan null bila tanggal mulai tidak diketahui; teks mentah dari extractor tidak dipakai.
 */
internal fun startedStreamingText(date: DateWrapper?): String? {
    val time = date?.offsetDateTime() ?: return null
    val seconds = java.time.Duration.between(time, java.time.OffsetDateTime.now()).seconds
    if (seconds < 604_800) return relativeTime(date, null)?.let { "Started streaming ${it.replaceFirstChar(Char::lowercaseChar)}" }
    return "Started streaming on " + time.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.US))
}

internal fun fullCount(count: Long): String = java.text.NumberFormat.getIntegerInstance(java.util.Locale.US).format(count)

private fun applyCommentEmojis(
    base: AnnotatedString,
    emojis: Map<String, String>,
): Pair<AnnotatedString, Map<String, String>> {
    if (emojis.isEmpty() || base.isEmpty()) return base to emptyMap()
    val links = base.getLinkAnnotations(0, base.length)
    val matches = CommentEmojiParser.findMatches(base.text, emojis, links.map { it.start until it.end })
    if (matches.isEmpty()) return base to emptyMap()

    val offsetMap = IntArray(base.length + 1)
    val usedEmojis = LinkedHashMap<String, String>()
    val annotated = buildAnnotatedString {
        var cursor = 0
        for (match in matches) {
            val start = match.range.first
            val end = match.range.last + 1
            if (start > cursor) {
                for (i in cursor until start) offsetMap[i] = length + (i - cursor)
                append(base.text.substring(cursor, start))
            }
            val beforeLen = length
            offsetMap[start] = beforeLen
            appendInlineContent(match.token, match.token)
            val afterLen = length
            for (i in (start + 1)..end) offsetMap[i] = afterLen
            usedEmojis[match.token] = match.url
            cursor = end
        }
        if (cursor < base.length) {
            for (i in cursor until base.length) offsetMap[i] = length + (i - cursor)
            append(base.text.substring(cursor))
        }
        offsetMap[base.length] = length

        base.spanStyles.forEach { range ->
            val s = offsetMap[range.start]
            val e = offsetMap[range.end]
            if (s < e) addStyle(range.item, s, e)
        }
        base.paragraphStyles.forEach { range ->
            val s = offsetMap[range.start]
            val e = offsetMap[range.end]
            if (s < e) addStyle(range.item, s, e)
        }
        links.forEach { range ->
            val s = offsetMap[range.start]
            val e = offsetMap[range.end]
            if (s < e) {
                when (val link = range.item) {
                    is LinkAnnotation.Url -> addLink(link, s, e)
                    is LinkAnnotation.Clickable -> addLink(link, s, e)
                }
            }
        }
    }
    return annotated to usedEmojis
}

@Composable
private fun rememberInlineEmojiContent(usedEmojis: Map<String, String>, sizeSp: Int): Map<String, InlineTextContent> =
    remember(usedEmojis, sizeSp) {
        if (usedEmojis.isEmpty()) emptyMap()
        else usedEmojis.mapValues { (token, url) ->
            InlineTextContent(Placeholder(sizeSp.sp, sizeSp.sp, PlaceholderVerticalAlign.TextCenter)) {
                AsyncImage(
                    model = url,
                    contentDescription = token,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

@Composable internal fun RichText(
    html: String,
    onLink: (String) -> Unit,
    modifier: Modifier = Modifier,
    collapsedLines: Int = Int.MAX_VALUE,
    fontSize: Int = 14,
    emojis: Map<String, String> = emptyMap(),
    selectable: Boolean = false,
    expandButtonPill: Boolean = false,
    readMoreMuted: Boolean = false,
) {
    val latestOnLink by rememberUpdatedState(onLink)
    val (text, usedEmojis) = remember(html, emojis) {
        val base = AnnotatedString.fromHtml(html, linkStyles = TextLinkStyles(SpanStyle(color = LinkBlue)),
            linkInteractionListener = LinkInteractionListener { link -> (link as? LinkAnnotation.Url)?.url?.let { latestOnLink(it) } })
        applyCommentEmojis(base, emojis)
    }
    val inlineContent = rememberInlineEmojiContent(usedEmojis, fontSize + 4)
    var expanded by remember(html) { mutableStateOf(false) }
    var overflow by remember(html) { mutableStateOf(false) }
    Column(modifier) {
        val body: @Composable () -> Unit = {
            Text(
                text,
                inlineContent = inlineContent,
                color = Color.White,
                fontSize = fontSize.sp,
                lineHeight = (fontSize + 6).sp,
                maxLines = if (expanded) Int.MAX_VALUE else collapsedLines,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) overflow = it.hasVisualOverflow }
            )
        }
        if (selectable) SelectionContainer { body() } else body()

        if (overflow || expanded) {
            if (expandButtonPill) {
                val pillInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .fillMaxWidth()
                        .height(36.dp)
                        .raisedWatchAction(interaction = pillInteraction)
                        .clickable(interactionSource = pillInteraction, indication = LocalIndication.current) {
                            expanded = !expanded
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (expanded) "Show less" else "See more",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .heightIn(min = if (readMoreMuted) 28.dp else 40.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { expanded = !expanded }
                        .padding(vertical = if (readMoreMuted) 3.dp else 6.dp, horizontal = 2.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        if (expanded) "Show less" else "Read more",
                        color = if (readMoreMuted) Muted else TextPrimary,
                        fontSize = if (readMoreMuted) 13.5.sp else 13.sp,
                        fontWeight = if (readMoreMuted) FontWeight.Medium else FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

// ---------- shared panel frame ----------

/** YouTube engagement panel: drag handle, title row with close button, divider; dragging the header down dismisses it. */
@Composable internal fun EngagementPanel(title: String, subtitle: String?, draggable: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier,
    navigation: (@Composable () -> Unit)? = null, showHandle: Boolean = true, titleWeight: FontWeight = FontWeight.Bold,
    /** Tombol tambahan di kiri tombol tutup (mis. urutkan komentar post). */
    actions: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var panelHeight by remember { mutableIntStateOf(0) }
    val dismissDistance = with(LocalDensity.current) { 120.dp.toPx() }
    val drag = if (!draggable) Modifier else Modifier.draggable(orientation = Orientation.Vertical,
        state = rememberDraggableState { delta -> scope.launch(start = CoroutineStart.UNDISPATCHED) { offset.snapTo((offset.value + delta).coerceAtLeast(0f)) } },
        onDragStopped = { velocity ->
            scope.launch {
                if (offset.value > dismissDistance || velocity > 1500f) {
                    offset.animateTo(panelHeight.toFloat().coerceAtLeast(offset.value), tween(200))
                    onDismiss()
                } else offset.animateTo(0f)
            }
        })
    Column(modifier.onSizeChanged { panelHeight = it.height }.offset { IntOffset(0, offset.value.roundToInt()) }.clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)).background(Background)) {
        Column(drag) {
            if (showHandle) Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(50)).background(DragHandleInk)) }
            Row(Modifier.fillMaxWidth().padding(start = if (navigation == null) 16.dp else 4.dp, end = 4.dp, top = if (showHandle) 4.dp else 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                navigation?.invoke()
                Text(title, color = TextPrimary, fontSize = 20.sp, fontWeight = titleWeight)
                subtitle?.let { Text(it, color = Muted, fontSize = 16.sp, modifier = Modifier.padding(start = 8.dp)) }
                Spacer(Modifier.weight(1f))
                actions?.invoke()
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close", tint = TextPrimary) }
            }
        }
        HorizontalDivider(color = PanelLine)
        content()
    }
}

// ---------- comments ----------

/**
 * Kartu komentar di bawah deskripsi. Seperti YouTube: label "Comments" + jumlah dan cuplikan komentar.
 * Dapat ditampilkan dalam carousel horizontal bersama komentar lain, live chat replay, atau daftar bab.
 */
@Composable
private fun CommentInputBoxRow() {
    val profile = YouTubeAuth.profile
    val displayName = profile.name.takeIf { it.isNotBlank() }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (YouTubeAuth.isLoggedIn && (!profile.avatarUrl.isNullOrBlank() || displayName != null)) {
            Avatar(profile.avatarUrl, displayName, 24)
        } else {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF3A3A3A)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .padding(start = 10.dp)
                .weight(1f)
                .height(30.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF2B2B2B))
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = "Comment...",
                color = Muted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CommentTeaserRow(comment: CommentsInfoItem) {
    val preview = plainText(comment.commentText)
    val emojis = remember(comment.commentId) { VideoRepository.commentEmojis(comment.commentId) }
    val (annotated, usedEmojis) = remember(preview, emojis) {
        applyCommentEmojis(AnnotatedString(preview), emojis)
    }
    val inlineContent = rememberInlineEmojiContent(usedEmojis, sizeSp = 17)
    val channelUrl = comment.uploaderUrl?.takeIf { it.isNotBlank() }
    val rawAvatar = comment.uploaderAvatars.lastOrNull()?.url ?: VideoRepository.commentAvatar(comment.commentId)
    val avatarUrl = rememberAvatarUrl(rawAvatar, channelUrl)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(avatarUrl, comment.uploaderName, 24)
        Text(annotated, inlineContent = inlineContent, color = TextPrimary, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp))
    }
}

@Composable internal fun CommentsTeaser(
    state: CommentsState,
    onClick: () -> Unit,
    pageIndicator: (@Composable () -> Unit)? = null,
    commentIndex: Int = 0
) {
    val count = state.info?.commentsCount?.takeIf { it >= 0 }
    val comment = state.items.getOrNull(commentIndex) ?: state.items.firstOrNull()
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Surface).clickable(onClick = onClick)) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 14.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Comments", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                count?.let { Text(formatCount(it.toLong()), color = Muted, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp)) }
                Spacer(Modifier.weight(1f))
                pageIndicator?.invoke()
            }
            Box(Modifier.padding(top = 12.dp)) {
                when {
                    state.info?.isCommentsDisabled == true -> Text("Comments are turned off.", color = Muted, fontSize = 13.sp)
                    comment != null -> CommentTeaserRow(comment)
                    state.loading -> Box(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF3A3A3A)))
                    state.error != null -> Text("Failed to load comments. Tap to try again.", color = Muted, fontSize = 13.sp)
                    else -> Text("No comments yet.", color = Muted, fontSize = 13.sp)
                }
            }
        }
    }
}

/**
 * Kartu cuplikan bab (Chapters teaser) di layar tonton, ditampilkan dalam carousel kartu bersama komentar.
 * Menampilkan judul bab pertama atau cuplikan waktu, dan membuka panel bab / deskripsi saat diketuk.
 */
@Composable internal fun ChaptersTeaser(
    chapters: List<StreamSegment>,
    thumbnailUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pageIndicator: (@Composable () -> Unit)? = null
) {
    val firstChapter = chapters.firstOrNull()
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Surface).clickable(onClick = onClick)) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 14.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Chapters", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                Text("${chapters.size}", color = Muted, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
                Spacer(Modifier.weight(1f))
                pageIndicator?.invoke()
            }
            Box(Modifier.padding(top = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(width = 44.dp, height = 26.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF272727))
                    ) {
                        (firstChapter?.previewUrl ?: thumbnailUrl)?.let {
                            AsyncImage(
                                model = it,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Column(Modifier.padding(start = 10.dp).weight(1f)) {
                        Text(
                            firstChapter?.title?.takeIf { it.isNotBlank() } ?: "Key moments",
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        firstChapter?.startTimeSeconds?.let {
                            Text(formatSeconds(it), color = LinkBlue, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Kartu carousel metadata di layar tonton seperti YouTube (metapanel_overlay):
 * Bingkai kartu (Surface RoundedCornerShape 12dp) dan header (Judul + jumlah + indikator titik) tetap statis di posisinya,
 * sementara isi cuplikan (komentar, bab, replay chat) bergeser secara halus di dalamnya dengan animasi titik yang dinamis.
 */
@Composable internal fun WatchMetadataCarousel(
    comments: CommentsState,
    chapters: List<StreamSegment>,
    chatState: LiveChatState,
    showReplayChat: Boolean,
    thumbnailUrl: String?,
    onComments: () -> Unit,
    onChapters: () -> Unit,
    onChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasChapters = chapters.isNotEmpty()
    val commentsDisabled = comments.info?.isCommentsDisabled == true
    val hasCommentPreview = comments.items.isNotEmpty()

    val pages = remember(showReplayChat, hasChapters, commentsDisabled, hasCommentPreview) {
        buildList {
            if (!commentsDisabled) {
                add(-3) // 1. Comment input box (comment_input_box_carousel_item)
                if (hasCommentPreview) add(0) // 2. Top comment teaser (comment_teaser_carousel_item)
            } else {
                add(0)
            }
            if (hasChapters) add(-2) // Chapters (Key moments)
            if (showReplayChat) add(-1) // Replay chat (Live chat replay)
        }
    }

    val pageCount = pages.size
    val pagerState = androidx.compose.foundation.pager.rememberPagerState { pageCount }
    val currentPage = pages.getOrElse(pagerState.currentPage.coerceIn(0, pageCount - 1)) { 0 }

    val onCurrentClick = when (currentPage) {
        -1 -> onChat
        -2 -> onChapters
        else -> onComments
    }

    val reduceMotion = rememberReduceMotion()
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Surface)
            .border(0.5.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .clickable(onClick = onCurrentClick)
    ) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 14.dp)) {
            // Header Row: Judul dinamis (Comments / Chapters / Replay chat) + Count + Indikator Titik
            Row(
                Modifier.fillMaxWidth().heightIn(min = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (currentPage) {
                    -1 -> {
                        Text("Live chat replay", color = TextPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    }
                    -2 -> {
                        Text("Chapters", color = TextPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                        Text("${chapters.size}", color = Muted, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
                    }
                    else -> {
                        Text("Comments", color = TextPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                        val count = comments.info?.commentsCount?.takeIf { it >= 0 }
                        count?.let { Text(formatCount(it.toLong()), color = Muted, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp)) }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (pageCount > 1) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(end = 4.dp)
                    ) {
                        repeat(pageCount) { i ->
                            val fraction = if (reduceMotion) {
                                if (pagerState.currentPage == i) 1f else 0f
                            } else {
                                val distance = kotlin.math.abs(pagerState.currentPage + pagerState.currentPageOffsetFraction - i)
                                (1f - distance).coerceIn(0f, 1f)
                            }
                            val width = androidx.compose.ui.unit.lerp(5.dp, 12.dp, fraction)
                            val color = androidx.compose.ui.graphics.lerp(Color(0xFF717171), Color.White, fraction)
                            Box(
                                Modifier
                                    .size(width = width, height = 5.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(color)
                            )
                        }
                    }
                } else {
                    Icon(
                        painter = painterResource(R.drawable.yt_chevron_down),
                        contentDescription = "Open panel",
                        tint = Color.LightGray,
                        modifier = Modifier.padding(end = 4.dp).size(16.dp)
                    )
                }
            }

            // Body carousel dikunci tinggi seragam 2 baris agar kartu tidak membesar ke bawah saat digeser ke Live chat replay.
            val density = LocalDensity.current
            val teaserBodyHeight = with(density) { 40.sp.toDp() }.coerceAtLeast(40.dp)
            androidx.compose.foundation.pager.HorizontalPager(
                pagerState,
                Modifier.padding(top = 8.dp).fillMaxWidth().height(teaserBodyHeight),
                userScrollEnabled = pageCount > 1,
                pageSpacing = 16.dp,
                verticalAlignment = Alignment.CenterVertically
            ) { pageIdx ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    when (val item = pages.getOrElse(pageIdx) { 0 }) {
                        -3 -> CommentInputBoxRow()
                        -1 -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    painter = painterResource(R.drawable.yt_live_chat_replay),
                                    contentDescription = null,
                                    tint = TextPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = "See what others said about this video while it was live.",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 12.dp)
                                )
                            }
                        }
                        -2 -> {
                            val firstChapter = chapters.firstOrNull()
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier
                                        .size(width = 44.dp, height = 26.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF272727))
                                ) {
                                    (firstChapter?.previewUrl ?: thumbnailUrl)?.let {
                                        AsyncImage(
                                            model = it,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                Column(Modifier.padding(start = 10.dp).weight(1f)) {
                                    Text(
                                        firstChapter?.title?.takeIf { it.isNotBlank() } ?: "Key moments",
                                        color = TextPrimary,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    firstChapter?.startTimeSeconds?.let {
                                        Text(formatSeconds(it), color = LinkBlue, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                        else -> {
                            val comment = comments.items.getOrNull(item) ?: comments.items.firstOrNull()
                            when {
                                comments.info?.isCommentsDisabled == true -> Text("Comments are turned off.", color = Muted, fontSize = 13.sp)
                                comment != null -> CommentTeaserRow(comment)
                                comments.loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(24.dp).clip(CircleShape).background(Color(0xFF3A3A3A)))
                                    Box(Modifier.padding(start = 10.dp).fillMaxWidth(0.72f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF3A3A3A)))
                                }
                                comments.error != null -> Text("Failed to load comments. Tap to try again.", color = Muted, fontSize = 13.sp)
                                else -> Text("No comments yet.", color = Muted, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

private val ThreadLineColor = Color(0xFF3A3A3A)
private val CommentActionInk = Color(0xFFE5E5E5)

private data class ReplyThreadNode(
    val comment: CommentsInfoItem,
    val depth: Int,
    val hasMoreAtDepth0: Boolean,
    val hasSubReplies: Boolean,
    val hasMoreAtDepth1: Boolean,
)

private fun normalizedCommentHandle(name: String?): String? {
    val clean = name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return if (clean.startsWith("@")) clean.lowercase() else "@${clean.lowercase()}"
}

private fun buildReplyThreadNodes(replies: List<CommentsInfoItem>): List<ReplyThreadNode> {
    if (replies.isEmpty()) return emptyList()
    val depths = IntArray(replies.size)
    var lastDepth0Handle: String? = null
    for (i in replies.indices) {
        val reply = replies[i]
        val text = plainText(reply.commentText).trimStart().lowercase()
        val handle = normalizedCommentHandle(reply.uploaderName)
        val targetsPrev = lastDepth0Handle != null &&
            text.startsWith(lastDepth0Handle) &&
            (text.length == lastDepth0Handle.length || text[lastDepth0Handle.length].isWhitespace())
        if (targetsPrev) {
            depths[i] = 1
        } else {
            depths[i] = 0
            lastDepth0Handle = handle
        }
    }
    val hasMoreDepth0 = BooleanArray(replies.size)
    var seenDepth0After = false
    for (i in replies.lastIndex downTo 0) {
        hasMoreDepth0[i] = seenDepth0After
        if (depths[i] == 0) seenDepth0After = true
    }
    return replies.indices.map { i ->
        val d = depths[i]
        val nextDepth = depths.getOrNull(i + 1)
        ReplyThreadNode(
            comment = replies[i],
            depth = d,
            hasMoreAtDepth0 = hasMoreDepth0[i],
            hasSubReplies = d == 0 && nextDepth == 1,
            hasMoreAtDepth1 = d == 1 && nextDepth == 1,
        )
    }
}

private val CompactCommentTimeRegex = Regex("""^(\d+)\s+(second|minute|hour|day|week|month|year)s?\s+ago(\s*\(edited\))?$""", RegexOption.IGNORE_CASE)

private fun compactCommentTime(date: DateWrapper?, fallback: String?): String? {
    val raw = fallback?.trim()?.takeIf { it.isNotEmpty() }
    val edited = raw?.contains("(edited)", ignoreCase = true) == true
    val base = relativeTime(date, raw) ?: raw ?: return null
    val candidate = if (edited && !base.contains("(edited)", ignoreCase = true)) "$base (edited)" else base
    val match = CompactCommentTimeRegex.matchEntire(candidate.trim()) ?: return candidate
    val num = match.groupValues[1]
    val unit = when (match.groupValues[2].lowercase()) {
        "second" -> "s"
        "minute" -> "m"
        "hour" -> "h"
        "day" -> "d"
        "week" -> "w"
        "month" -> "mo"
        "year" -> "y"
        else -> match.groupValues[2]
    }
    val suffix = match.groupValues[3]
    return "${num}${unit} ago$suffix"
}

@Composable internal fun CommentsPanel(state: CommentsState, info: StreamInfo, draggable: Boolean, onDismiss: () -> Unit, onLink: (String) -> Unit, onChannel: (String) -> Unit, modifier: Modifier = Modifier, showCount: Boolean = true,
    /** Balasan yang sedang dibuka; bisa diberikan dari luar agar ketuk di luar panel dapat kembali ke daftar komentar. */
    threadState: MutableState<CommentsInfoItem?> = remember(state) { mutableStateOf<CommentsInfoItem?>(null) },
    /** Panel samping di layar lebar tidak memakai handle geser ala bottom sheet. */
    showHandle: Boolean = true) {
    var thread by threadState
    BackHandler(thread != null) { thread = null }
    val creatorAvatar = info.uploaderAvatars.lastOrNull()?.url
    val parent = thread
    if (parent != null) {
        EngagementPanel("Replies", null, draggable, onDismiss, modifier, navigation = { IconButton(onClick = { thread = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to comments", tint = TextPrimary) } }, showHandle = showHandle) {
            RepliesList(state, parent, info, creatorAvatar, onLink, onChannel)
        }
        return
    }
    val count = state.info?.commentsCount?.takeIf { it >= 0 }
    EngagementPanel("Comments", if (showCount) count?.let { formatCount(it.toLong()) } else null, draggable, onDismiss, modifier, showHandle = showHandle) {
        val listState = rememberLazyListState()
        val nearEnd by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index?.let { it >= listState.layoutInfo.totalItemsCount - 3 } == true } }
        LaunchedEffect(nearEnd, state.next) { if (nearEnd && state.next != null && state.error == null) state.loadMore() }
        LazyColumn(Modifier.fillMaxWidth().weight(1f), state = listState, contentPadding = PaddingValues(top = 6.dp, bottom = 20.dp)) {
            if (state.info?.isCommentsDisabled == true) item { PanelMessage("Comments are turned off.") }
            items(state.items, key = { it.commentId ?: it.hashCode().toString() }) { comment ->
                CommentRow(comment, info, creatorAvatar, avatarSize = 28, onLink = onLink, onChannel = onChannel, onReplies = { thread = comment })
            }
            if (!state.loading && state.info?.isCommentsDisabled == false && state.items.isEmpty() && state.error == null) item { PanelMessage("No comments yet.") }
            if (state.loading) item { PanelSpinner() }
            state.error?.let { message -> item { PanelError(message) { if (state.info == null) state.retry() else state.loadMore() } } }
        }
    }
}

@Composable private fun RepliesList(state: CommentsState, parent: CommentsInfoItem, info: StreamInfo, creatorAvatar: String?, onLink: (String) -> Unit, onChannel: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var replies by remember(parent) { mutableStateOf<List<CommentsInfoItem>>(emptyList()) }
    var next by remember(parent) { mutableStateOf(parent.replies) }
    var loading by remember(parent) { mutableStateOf(false) }
    var error by remember(parent) { mutableStateOf<String?>(null) }
    fun load() {
        val source = state.info ?: return
        val page = next ?: return
        if (loading) return
        loading = true; error = null
        scope.launch {
            try {
                val result = VideoRepository.replies(source, page)
                val updated = (replies + result.items).distinctBy { it.commentId ?: "${it.uploaderName}:${it.commentText?.content}" }
                next = if (updated.size == replies.size) null else result.next
                replies = updated
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = "Failed to load replies: ${e.message ?: "try again"}" }
            finally { loading = false }
        }
    }
    LaunchedEffect(parent) { load() }
    val nodes = remember(replies) { buildReplyThreadNodes(replies) }
    val listState = rememberLazyListState()
    val nearEnd by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index?.let { it >= listState.layoutInfo.totalItemsCount - 3 } == true } }
    LaunchedEffect(nearEnd, next) { if (nearEnd && next != null && error == null && replies.isNotEmpty()) load() }
    LazyColumn(Modifier.fillMaxWidth(), state = listState, contentPadding = PaddingValues(top = 6.dp, bottom = 20.dp)) {
        item(key = "parent:${parent.commentId ?: parent.hashCode()}") {
            CommentRow(
                comment = parent,
                info = info,
                creatorAvatar = creatorAvatar,
                avatarSize = 28,
                onLink = onLink,
                onChannel = onChannel,
                onReplies = null,
                expandedByDefault = true,
                drawParentTrunkDown = nodes.isNotEmpty() || loading,
            )
        }
        items(nodes, key = { it.comment.commentId ?: it.comment.hashCode().toString() }) { node ->
            ReplyThreadRow(
                node = node,
                info = info,
                creatorAvatar = creatorAvatar,
                onLink = onLink,
                onChannel = onChannel,
            )
        }
        if (loading) item { PanelSpinner() }
        error?.let { message -> item { PanelError(message) { load() } } }
        if (!loading && error == null && replies.isEmpty() && next == null) item { PanelMessage("Replies are unavailable.") }
    }
}

@Composable private fun ReplyThreadRow(
    node: ReplyThreadNode,
    info: StreamInfo,
    creatorAvatar: String?,
    onLink: (String) -> Unit,
    onChannel: (String) -> Unit,
) {
    val startIndent = if (node.depth == 0) 46.dp else 74.dp
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val stroke = 1.dp.toPx()
                val x0 = 28.dp.toPx()
                val x1 = 57.dp.toPx()
                val avatarCenterY = 21.dp.toPx()
                val avatarBottomY = 36.dp.toPx()
                val curveR = 12.dp.toPx()

                if (node.depth == 0) {
                    val branchEndX = 42.dp.toPx()
                    val branchPath = Path().apply {
                        moveTo(x0, 0f)
                        lineTo(x0, (avatarCenterY - curveR).coerceAtLeast(0f))
                        quadraticTo(x0, avatarCenterY, (x0 + curveR).coerceAtMost(branchEndX), avatarCenterY)
                        lineTo(branchEndX, avatarCenterY)
                    }
                    drawPath(branchPath, color = ThreadLineColor, style = Stroke(width = stroke, cap = StrokeCap.Round))
                    if (node.hasMoreAtDepth0) {
                        drawLine(ThreadLineColor, Offset(x0, (avatarCenterY - curveR).coerceAtLeast(0f)), Offset(x0, size.height), stroke)
                    }
                    if (node.hasSubReplies) {
                        drawLine(ThreadLineColor, Offset(x1, avatarBottomY), Offset(x1, size.height), stroke)
                    }
                } else {
                    if (node.hasMoreAtDepth0) {
                        drawLine(ThreadLineColor, Offset(x0, 0f), Offset(x0, size.height), stroke)
                    }
                    val branchEndX = 70.dp.toPx()
                    val subPath = Path().apply {
                        moveTo(x1, 0f)
                        lineTo(x1, (avatarCenterY - curveR).coerceAtLeast(0f))
                        quadraticTo(x1, avatarCenterY, (x1 + curveR).coerceAtMost(branchEndX), avatarCenterY)
                        lineTo(branchEndX, avatarCenterY)
                    }
                    drawPath(subPath, color = ThreadLineColor, style = Stroke(width = stroke, cap = StrokeCap.Round))
                    if (node.hasMoreAtDepth1) {
                        drawLine(ThreadLineColor, Offset(x1, (avatarCenterY - curveR).coerceAtLeast(0f)), Offset(x1, size.height), stroke)
                    }
                }
            }
    ) {
        CommentRow(
            comment = node.comment,
            info = info,
            creatorAvatar = creatorAvatar,
            avatarSize = 22,
            onLink = onLink,
            onChannel = onChannel,
            onReplies = null,
            startPadding = startIndent,
            topPadding = 10.dp,
            bottomPadding = 10.dp,
        )
    }
}

@Composable private fun CommentRow(
    comment: CommentsInfoItem,
    info: StreamInfo,
    creatorAvatar: String?,
    avatarSize: Int,
    onLink: (String) -> Unit,
    onChannel: (String) -> Unit,
    onReplies: (() -> Unit)?,
    modifier: Modifier = Modifier,
    expandedByDefault: Boolean = false,
    drawParentTrunkDown: Boolean = false,
    startPadding: androidx.compose.ui.unit.Dp = 14.dp,
    topPadding: androidx.compose.ui.unit.Dp = 12.dp,
    bottomPadding: androidx.compose.ui.unit.Dp = 12.dp,
) {
    val context = LocalContext.current
    val channelUrl = comment.uploaderUrl?.takeIf { it.isNotBlank() }
    val rawAvatar = comment.uploaderAvatars.lastOrNull()?.url ?: VideoRepository.commentAvatar(comment.commentId)
    val avatarUrl = rememberAvatarUrl(rawAvatar, channelUrl)
    val replyCount = comment.replyCount
    val showRepliesLink = onReplies != null && comment.replies != null && replyCount != 0
    var menuOpen by remember(comment.commentId) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val stroke = 1.dp.toPx()
                val x = startPadding.toPx() + (avatarSize.dp.toPx() / 2f)
                val startY = topPadding.toPx() + avatarSize.dp.toPx() + 4.dp.toPx()
                if (drawParentTrunkDown && size.height > startY) {
                    drawLine(ThreadLineColor, Offset(x, startY), Offset(x, size.height), stroke)
                } else if (showRepliesLink && size.height > startY + 12.dp.toPx()) {
                    val endY = size.height - 20.dp.toPx()
                    val endX = startPadding.toPx() + avatarSize.dp.toPx() + 6.dp.toPx()
                    val r = 12.dp.toPx().coerceAtMost((endY - startY).coerceAtLeast(0f))
                    val path = Path().apply {
                        moveTo(x, startY)
                        lineTo(x, endY - r)
                        quadraticTo(x, endY, (x + r).coerceAtMost(endX), endY)
                        lineTo(endX, endY)
                    }
                    drawPath(path, color = ThreadLineColor, style = Stroke(width = stroke, cap = StrokeCap.Round))
                }
            }
            .padding(
                start = startPadding,
                end = 10.dp,
                top = topPadding,
                bottom = if (showRepliesLink) 2.dp else bottomPadding,
            )
    ) {
        Row(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .clip(CircleShape)
                    .clickable(enabled = channelUrl != null) { channelUrl?.let(onChannel) }
            ) { Avatar(avatarUrl, comment.uploaderName, avatarSize) }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                if (comment.isPinned) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
                    PinGlyph(Modifier.size(12.dp))
                    Text("Pinned by ${info.uploaderName ?: "creator"}", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val name = comment.uploaderName.orEmpty()
                        if (comment.isChannelOwner) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(TextPrimary)
                                    .clickable(enabled = channelUrl != null) { channelUrl?.let(onChannel) }
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    name,
                                    color = Background,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (comment.isUploaderVerified) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Verified",
                                        tint = Background,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                        } else {
                            Text(
                                name,
                                fontSize = 12.5.sp,
                                color = Muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable(enabled = channelUrl != null) { channelUrl?.let(onChannel) },
                            )
                            if (comment.isUploaderVerified) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Verified",
                                    tint = Muted,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                        compactCommentTime(comment.uploadDate, comment.textualUploadDate)?.let {
                            Text(" • $it", fontSize = 12.5.sp, color = Muted, maxLines = 1)
                        }
                    }
                    Box {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable { menuOpen = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreHoriz,
                                contentDescription = "More options",
                                tint = Muted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        FlufMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Copy comment", color = TextPrimary) },
                                onClick = {
                                    menuOpen = false
                                    val body = plainText(comment.commentText)
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("comment", body))
                                    Toast.makeText(context, "Comment copied", Toast.LENGTH_SHORT).show()
                                },
                            )
                            if (channelUrl != null) {
                                DropdownMenuItem(
                                    text = { Text("View channel", color = TextPrimary) },
                                    onClick = {
                                        menuOpen = false
                                        onChannel(channelUrl)
                                    },
                                )
                            }
                        }
                    }
                }
                val commentEmojis = remember(comment.commentId) { VideoRepository.commentEmojis(comment.commentId) }
                RichText(
                    html = richHtml(comment.commentText),
                    onLink = onLink,
                    modifier = Modifier.padding(top = 4.dp, end = 6.dp),
                    collapsedLines = if (expandedByDefault) Int.MAX_VALUE else 4,
                    fontSize = 14,
                    emojis = commentEmojis,
                    readMoreMuted = true,
                )
                val likes = comment.likeCount.takeIf { it > 0 }?.let { formatCount(it.toLong()) }
                    ?: comment.textualLikeCount?.takeIf { it.isNotBlank() && it != "0" }
                Row(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ThumbUp,
                            contentDescription = "Likes",
                            modifier = Modifier.size(16.dp),
                            tint = CommentActionInk,
                        )
                        if (likes != null) {
                            Text(likes, fontSize = 12.5.sp, color = CommentActionInk)
                        }
                    }
                    Icon(
                        imageVector = Icons.Outlined.ThumbDown,
                        contentDescription = "Dislike",
                        modifier = Modifier.size(16.dp),
                        tint = CommentActionInk,
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(enabled = onReplies != null) { onReplies?.invoke() },
                        contentAlignment = Alignment.Center,
                    ) {
                        ReplyGlyph(Modifier.size(16.dp))
                    }
                    if (comment.isHeartedByUploader) Box(Modifier.size(22.dp)) {
                        Avatar(creatorAvatar, info.uploaderName, 18)
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Liked by creator",
                            tint = Accent,
                            modifier = Modifier.size(11.dp).align(Alignment.BottomEnd),
                        )
                    }
                }
            }
        }
        if (showRepliesLink) {
            Row(
                modifier = Modifier
                    .padding(start = avatarSize.dp + 12.dp, top = 4.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = { onReplies?.invoke() })
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (comment.hasCreatorReply()) {
                    Avatar(creatorAvatar, info.uploaderName, 18, Modifier.padding(end = 6.dp))
                }
                val replyText = when {
                    replyCount == 1 -> "1 reply"
                    replyCount > 1 -> "${formatCount(replyCount.toLong())} replies"
                    else -> "View replies"
                }
                Text(
                    text = replyText,
                    color = TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

// ---------- description ----------

@Composable internal fun DescriptionTeaser(info: StreamInfo, onClick: () -> Unit, likeDelta: Int = 0) {
    val isLive = info.isOngoingLive()
    val isUpcoming = VideoRepository.upcomingInfo(info.url) != null
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        var titleOverflow by remember(info.name) { mutableStateOf(false) }
        Text(
            text = info.name,
            color = TextPrimary,
            fontSize = 18.sp,
            lineHeight = 23.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            onTextLayout = { titleOverflow = it.hasVisualOverflow },
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    if (titleOverflow) {
                        val fadePx = 28.dp.toPx().coerceAtMost(size.width * 0.25f)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Black, Color.Transparent),
                                startX = size.width - fadePx,
                                endX = size.width
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
                }
        )

        val handle = info.uploaderName?.takeIf { it.isNotBlank() }?.let { if (it.startsWith("@")) it else "@$it" }
        val effectiveLikes = if (info.likeCount >= 0) (info.likeCount + likeDelta).coerceAtLeast(0) else -1L
        val likes = effectiveLikes.takeIf { it > 0 }?.let { "${formatCount(it)} likes" }
        val views = when {
            isUpcoming -> info.viewCount.takeIf { it >= 0 }?.let { "${formatCount(it)} waiting" }
            isLive -> info.viewCount.takeIf { it >= 0 }?.let { "${formatCount(it)} watching" } ?: "Live"
            else -> info.viewCount.takeIf { it >= 0 }?.let { "${formatCount(it)} views" }
        }
        val time = when {
            isUpcoming -> null
            isLive -> startedStreamingText(info.uploadDate)
            else -> relativeTime(info.uploadDate, info.textualUploadDate)
        }
        val metaParts = listOfNotNull(handle, likes, views, time)

        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = metaParts.joinToString("  "),
                color = Muted,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Text("  more", color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable internal fun DescriptionPanel(info: StreamInfo, draggable: Boolean, onDismiss: () -> Unit, onLink: (String) -> Unit, onSeek: (Int) -> Unit, onChannel: () -> Unit, modifier: Modifier = Modifier, showHandle: Boolean = true, onChapters: (() -> Unit)? = null) {
    val isLive = info.isOngoingLive()
    val isUpcoming = VideoRepository.upcomingInfo(info.url) != null
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var panelHeight by remember { mutableIntStateOf(0) }
    val dismissDistance = with(LocalDensity.current) { 120.dp.toPx() }
    val drag = if (!draggable) Modifier else Modifier.draggable(
        orientation = Orientation.Vertical,
        state = rememberDraggableState { delta -> scope.launch(start = CoroutineStart.UNDISPATCHED) { offset.snapTo((offset.value + delta).coerceAtLeast(0f)) } },
        onDragStopped = { velocity ->
            scope.launch {
                if (offset.value > dismissDistance || velocity > 1500f) {
                    offset.animateTo(panelHeight.toFloat().coerceAtLeast(offset.value), tween(200))
                    onDismiss()
                } else offset.animateTo(0f)
            }
        }
    )
    val channelAvatar = rememberAvatarUrl(info.uploaderAvatars.lastOrNull()?.url, info.uploaderUrl)

    Box(
        modifier
            .onSizeChanged { panelHeight = it.height }
            .offset { IntOffset(0, offset.value.roundToInt()) }
            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            .background(Background)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = info.name,
                color = TextPrimary,
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = if (showHandle) 22.dp else 14.dp, end = 48.dp)
            )

            Row(
                Modifier
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(enabled = !info.uploaderUrl.isNullOrBlank(), onClick = onChannel)
                    .padding(vertical = 4.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Avatar(channelAvatar, info.uploaderName, 26)
                Text(
                    text = info.uploaderName ?: "Channel",
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(start = 10.dp, end = 6.dp)
                )
            }

            // Airy 3-column factoids row matching YouTube factoids_row.eml (Likes | Views | Ago / Date)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val (timeValue, timeLabel) = remember(info.uploadDate, info.textualUploadDate, isLive) {
                    compactFactoidTime(info.uploadDate, info.textualUploadDate, isLive)
                }
                DescriptionStat(if (info.likeCount >= 0) fullCount(info.likeCount) else "–", "Likes")
                DescriptionStat(
                    if (info.viewCount >= 0) formatCount(info.viewCount) else "–",
                    when {
                        isUpcoming -> "Waiting"
                        isLive -> "Watching"
                        else -> "Views"
                    }
                )
                DescriptionStat(timeValue, timeLabel)
            }

            // Tinted rounded card with selectable description text & "See more" pill
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1A1B2E))
                    .padding(14.dp)
            ) {
                val html = richHtml(info.description)
                if (info.description?.content.isNullOrBlank()) {
                    Text("No description.", color = Muted, fontSize = 14.sp)
                } else {
                    RichText(
                        html = html,
                        onLink = onLink,
                        collapsedLines = 6,
                        selectable = true,
                        expandButtonPill = true
                    )
                }
            }

            val chapters = info.streamSegments
            if (chapters.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Chapters", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (onChapters != null) PanelPill("View all", onChapters)
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(chapters) { chapter ->
                        Column(Modifier.width(168.dp).clip(RoundedCornerShape(8.dp)).clickable { onSeek(chapter.startTimeSeconds) }) {
                            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(Surface)) {
                                (chapter.previewUrl ?: info.thumbnails.lastOrNull()?.url)?.let { AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                            }
                            Text(chapter.title.orEmpty(), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                            Text(formatSeconds(chapter.startTimeSeconds), color = LinkBlue, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
            info.metaInfo.filter { !it.title.isNullOrBlank() || !it.content?.content.isNullOrBlank() }.forEach { meta ->
                Column(Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF1A1B2E)).padding(14.dp)) {
                    meta.title?.takeIf { it.isNotBlank() }?.let { Text(it, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary) }
                    meta.content?.takeIf { !it.content.isNullOrBlank() }?.let { RichText(richHtml(it), onLink, Modifier.padding(top = 4.dp), fontSize = 13) }
                    meta.urls.zip(meta.urlTexts).forEach { (url, label) -> Text(label, color = LinkBlue, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp).clickable { onLink(url.toString()) }) }
                }
            }
            Spacer(Modifier.height(24.dp))
        }

        // Top drag handle & smooth scroll fade scrim
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (showHandle) 26.dp else 14.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Background, Background.copy(alpha = 0.85f), Color.Transparent)
                    )
                )
                .then(drag)
                .padding(top = 8.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            if (showHandle) {
                Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(50)).background(DragHandleInk))
            }
        }

        // Circular Watch-styled close button pinned top-right
        val closeInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = if (showHandle) 16.dp else 10.dp, end = 10.dp)
                .size(44.dp)
                .clip(CircleShape)
                .semantics { role = Role.Button }
                .clickable(
                    interactionSource = closeInteraction,
                    indication = LocalIndication.current,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .raisedWatchAction(interaction = closeInteraction),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close",
                    tint = TextPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

// ---------- chapters ----------

/** Index of the chapter playing at [positionMs], or -1 before the first one. */
internal fun chapterIndexAt(segments: List<StreamSegment>, positionMs: Long): Int = segments.indexOfLast { it.startTimeSeconds * 1000L <= positionMs }

@Composable internal fun ChaptersPanel(info: StreamInfo, positionMs: () -> Long, draggable: Boolean, onDismiss: () -> Unit, onSeek: (Int) -> Unit, modifier: Modifier = Modifier, showHandle: Boolean = true) {
    val chapters = info.streamSegments
    var current by remember { mutableIntStateOf(chapterIndexAt(chapters, positionMs())) }
    LaunchedEffect(chapters) { while (true) { current = chapterIndexAt(chapters, positionMs()); delay(500) } }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (current - 1).coerceAtLeast(0))
    EngagementPanel("Chapters", null, draggable, onDismiss, modifier, showHandle = showHandle) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f), state = list, contentPadding = PaddingValues(vertical = 8.dp)) {
            itemsIndexed(chapters) { index, chapter ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .background(if (index == current) Surface else Color.Transparent)
                        .clickable { onSeek(chapter.startTimeSeconds) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.width(112.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(Surface)) {
                        (chapter.previewUrl ?: info.thumbnails.lastOrNull()?.url)?.let { AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(chapter.title?.takeIf { it.isNotBlank() } ?: "Chapter ${index + 1}", fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(formatSeconds(chapter.startTimeSeconds), color = LinkBlue, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(4.dp)).background(LinkBlue.copy(alpha = .15f)).padding(horizontal = 4.dp, vertical = 1.dp))
                    }
                }
            }
        }
    }
}

private fun compactFactoidTime(date: DateWrapper?, fallback: String?, isLive: Boolean): Pair<String, String> {
    val time = date?.offsetDateTime()
    if (time != null) {
        val seconds = java.time.Duration.between(time, java.time.OffsetDateTime.now()).seconds.coerceAtLeast(0)
        return when {
            seconds < 60 -> "Now" to "Ago"
            seconds < 3_600 -> "${seconds / 60}m" to "Ago"
            seconds < 86_400 -> "${seconds / 3_600}h" to "Ago"
            seconds < 604_800 -> "${seconds / 86_400}d" to "Ago"
            else -> time.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.US)) to time.year.toString()
        }
    }
    return (fallback?.takeIf { it.isNotBlank() && !isLive } ?: "–") to if (isLive) "Started" else "Uploaded"
}

@Composable private fun RowScope.DescriptionStat(value: String, label: String) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlign.Center)
        Text(label, color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
    }
}

// ---------- small pieces ----------

@Composable private fun PanelPill(label: String, onClick: () -> Unit) {
    val pillInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(50))
            .clickable(interactionSource = pillInteraction, indication = LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(36.dp)
                .raisedWatchAction(interaction = pillInteraction)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable internal fun Avatar(url: String?, name: String?, size: Int, modifier: Modifier = Modifier) {
    var failed by remember(url) { mutableStateOf(false) }
    Box(modifier.size(size.dp).clip(RoundedCornerShape(50)).background(Color(0xFF5F5F5F)), contentAlignment = Alignment.Center) {
        if (url == null || failed) Text(name?.trimStart('@')?.firstOrNull()?.uppercase() ?: "", fontSize = (size * .45f).sp, color = Color.White)
        url?.let { AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(), onError = { failed = true }) }
    }
}

/** Foto profil dari URL yang diberikan; kalau kosong, pakai foto channel-nya (hasilnya di-cache di VideoRepository). */
@Composable internal fun rememberAvatarUrl(suppliedUrl: String?, channelUrl: String?): String? {
    val initial = suppliedUrl?.takeIf { it.isNotBlank() }
        ?: channelUrl?.let { VideoRepository.cachedAvatar(it) }
    var avatar by remember(channelUrl, suppliedUrl) { mutableStateOf(initial) }
    LaunchedEffect(channelUrl, suppliedUrl) {
        if (avatar.isNullOrBlank() && !channelUrl.isNullOrBlank()) {
            val resolved = VideoRepository.channelAvatar(channelUrl)
            if (!resolved.isNullOrBlank()) avatar = resolved
        }
    }
    return avatar
}

@Composable internal fun PanelMessage(text: String) { Text(text, color = Muted, fontSize = 14.sp, modifier = Modifier.padding(16.dp)) }
@Composable internal fun PanelSpinner() { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) } }
@Composable internal fun PanelError(message: String, onRetry: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(message, color = ErrorText, fontSize = 13.sp)
        TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 44.dp)) {
            Text("Try again", color = LinkBlue)
        }
    }
}

@Composable private fun ReplyGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height; val stroke = 1.4.dp.toPx()
        val ink = CommentActionInk
        val bubble = Path().apply {
            val l = w * .08f; val t = h * .10f; val r = w * .92f; val b = h * .72f
            val cr = w * .14f
            moveTo(l + cr, t)
            lineTo(r - cr, t)
            quadraticTo(r, t, r, t + cr)
            lineTo(r, b - cr)
            quadraticTo(r, b, r - cr, b)
            lineTo(w * .44f, b)
            lineTo(w * .20f, h * .92f)
            lineTo(w * .24f, b)
            lineTo(l + cr, b)
            quadraticTo(l, b, l, b - cr)
            lineTo(l, t + cr)
            quadraticTo(l, t, l + cr, t)
            close()
        }
        drawPath(bubble, color = ink, style = Stroke(stroke, cap = StrokeCap.Round))
        drawLine(ink, Offset(w * .28f, h * .34f), Offset(w * .72f, h * .34f), stroke, StrokeCap.Round)
        drawLine(ink, Offset(w * .28f, h * .52f), Offset(w * .58f, h * .52f), stroke, StrokeCap.Round)
    }
}

@Composable private fun PinGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height; val stroke = 1.3.dp.toPx()
        drawLine(Muted, Offset(w * .30f, h * .10f), Offset(w * .70f, h * .10f), stroke, StrokeCap.Round)
        drawLine(Muted, Offset(w * .36f, h * .10f), Offset(w * .32f, h * .55f), stroke, StrokeCap.Round)
        drawLine(Muted, Offset(w * .64f, h * .10f), Offset(w * .68f, h * .55f), stroke, StrokeCap.Round)
        drawLine(Muted, Offset(w * .15f, h * .55f), Offset(w * .85f, h * .55f), stroke, StrokeCap.Round)
        drawLine(Muted, Offset(w * .50f, h * .55f), Offset(w * .50f, h * .95f), stroke, StrokeCap.Round)
    }
}

internal fun formatSeconds(seconds: Int): String = if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60) else "%d:%02d".format(seconds / 60, seconds % 60)

/** Seconds to seek to when [url] is a timestamp link for video [videoId], else null. */
internal fun timestampSeconds(url: String, videoId: String): Int? {
    if (url.startsWith("flufseek:")) return url.removePrefix("flufseek:").toIntOrNull()
    val uri = runCatching { android.net.Uri.parse(if (url.startsWith("/")) "https://www.youtube.com$url" else url) }.getOrNull() ?: return null
    val host = uri.host.orEmpty()
    val id = when {
        host.endsWith("youtu.be") -> uri.lastPathSegment
        host.contains("youtube.com") -> uri.getQueryParameter("v")
        else -> null
    }
    if (id != videoId) return null
    val t = uri.getQueryParameter("t") ?: return null
    t.toIntOrNull()?.let { return it }
    val parts = Regex("(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?").matchEntire(t) ?: return null
    val (h, m, s) = parts.destructured
    return (h.toIntOrNull() ?: 0) * 3600 + (m.toIntOrNull() ?: 0) * 60 + (s.toIntOrNull() ?: 0)
}
