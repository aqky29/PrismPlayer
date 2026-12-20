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
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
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

/** Channel subscribe pill with >=44dp touch target, notification sheet, and unsubscribe confirmation. */
@Composable internal fun SubscribeButton(
    subscribed: Boolean,
    onSubscribe: () -> Unit,
    onUnsubscribe: () -> Unit,
    enabled: Boolean = true,
    uncertain: Boolean = false,
    channelName: String? = null,
    notificationPreference: NotificationPreference = NotificationPreference.PERSONALIZED,
    onNotificationPreference: (NotificationPreference) -> Unit = {},
    fullWidth: Boolean = false,
    compact: Boolean = false,
    /** Header channel YouTube memakai pil 40dp; tempat lain tetap tinggi standar. */
    pillHeight: Dp = if (compact) YtCompactPillHeight else YtStandardPillHeight,
    modifier: Modifier = Modifier
) {
    var showConfirmDialog by remember { mutableStateOf(false) }
    var showNotificationSheet by remember { mutableStateOf(false) }
    val wasSubscribed = remember { mutableStateOf(subscribed) }
    val animFrame = remember { Animatable(0f) }
    var isAnimating by remember { mutableStateOf(false) }

    // 4-stage YouTube animation timeline (2700 ms total @ 60 fps = 162 frames):
    // Stage 1: 0..700 ms (f 0..42), Stage 4: 700..2200 ms (f 42..132), Stage 7 -> 0: 2200..2700 ms.
    LaunchedEffect(subscribed) {
        if (subscribed && !wasSubscribed.value) {
            isAnimating = true
            animFrame.snapTo(0f)
            animFrame.animateTo(
                targetValue = SUBSCRIBE_TOTAL_FRAMES,
                animationSpec = tween(durationMillis = SUBSCRIBE_TOTAL_MS, easing = LinearEasing)
            )
            isAnimating = false
            animFrame.snapTo(0f)
        } else if (!subscribed) {
            isAnimating = false
            animFrame.snapTo(0f)
        }
        wasSubscribed.value = subscribed
    }

    if (showNotificationSheet) {
        NotificationOptionsSheet(
            channelName = channelName,
            currentPreference = notificationPreference,
            onSelectPreference = { pref -> onNotificationPreference(pref) },
            onUnsubscribe = { showConfirmDialog = true },
            onDismiss = { showNotificationSheet = false }
        )
    }

    if (showConfirmDialog) {
        val targetName = channelName?.takeIf { it.isNotBlank() } ?: "this channel"
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = {
                Text(
                    text = "Unsubscribe from $targetName?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDialog = false
                        onUnsubscribe()
                    }
                ) {
                    Text(
                        "Unsubscribe",
                        color = ErrorText,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("Cancel", color = TextPrimary)
                }
            },
            containerColor = Surface,
            textContentColor = TextPrimary,
            titleContentColor = TextPrimary,
            shape = RoundedCornerShape(16.dp)
        )
    }

    val bellIcon = when (notificationPreference) {
        NotificationPreference.ALL -> Icons.Filled.NotificationsActive
        NotificationPreference.PERSONALIZED -> Icons.Outlined.Notifications
        NotificationPreference.NONE -> Icons.Outlined.NotificationsOff
    }

    val touchShape = RoundedCornerShape(50)
    val interaction = remember { MutableInteractionSource() }
    val starPath = remember { Path() }
    val frame = if (isAnimating && subscribed) animFrame.value else 0f
    // Container sweep opacity peaks early in Stage 1 (0..700ms) and fades across Stage 4 up to frame 85 (~1417ms)
    val inStage1 = isAnimating && subscribed && frame < STAGE4_START_FRAME
    val pillWashAlpha = if (isAnimating && subscribed && frame < 44f) {
        when {
            frame < 8f -> frame / 8f
            frame < 30f -> 1f
            else -> ((44f - frame) / 14f).coerceIn(0f, 1f)
        }
    } else 0f
    val bellEntryAlpha = when {
        !isAnimating || !subscribed -> 1f
        frame < STAGE4_START_FRAME -> 0f
        frame < STAGE4_START_FRAME + BELL_FADE_IN_FRAMES ->
            PillMorphEasing.transform(((frame - STAGE4_START_FRAME) / BELL_FADE_IN_FRAMES).coerceIn(0f, 1f))
        else -> 1f
    }
    val bellAngle = if (isAnimating && subscribed && frame >= STAGE4_START_FRAME) {
        sampleBellRotation(frame - STAGE4_START_FRAME)
    } else 0f
    val bellOffsetDp = if (isAnimating && subscribed && frame >= STAGE4_START_FRAME) {
        sampleBellHorizontalDp(frame - STAGE4_START_FRAME)
    } else 0f
    val scalePulse = if (isAnimating && subscribed && frame < 18f) {
        1f + 0.045f * sin((frame / 18f) * PI).toFloat()
    } else 1f
    val subscribedContentColor = if (pillWashAlpha > 0.35f) {
        lerp(TextPrimary, Background, ((pillWashAlpha - 0.35f) / 0.65f).coerceIn(0f, 1f))
    } else TextPrimary

    val touchHeight = if (compact) YtStandardTouchTarget else 44.dp
    Box(
        modifier = modifier.heightIn(min = touchHeight),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = (if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                .heightIn(min = touchHeight)
                .clip(touchShape)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = if (subscribed) "Subscribed, notification options" else "Subscribe"
                }
                .clickable(
                    enabled = enabled,
                    interactionSource = interaction,
                    indication = LocalIndication.current
                ) {
                    if (subscribed) {
                        showNotificationSheet = true
                    } else {
                        onSubscribe()
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = (if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                    .height(pillHeight)
                    .graphicsLayer { scaleX = scalePulse; scaleY = scalePulse }
                    .then(
                        if (subscribed) Modifier.raisedWatchAction(interaction = interaction)
                        else Modifier.clip(touchShape).background(TextPrimary)
                    )
                    .clip(touchShape),
                contentAlignment = Alignment.Center
            ) {
                if (isAnimating && subscribed && frame < CONTAINER_END_FRAME) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawSubscribeContainerSweep(frame, pillWashAlpha)
                    }
                }
                Box(
                    modifier = Modifier
                        .animateContentSize(
                            animationSpec = tween(
                                durationMillis = if (isAnimating) PILL_MORPH_MS else COMPACT_TRANSITION_MS,
                                easing = PillMorphEasing
                            )
                        )
                        .padding(
                            horizontal = when {
                                compact && inStage1 -> 12.dp
                                compact && subscribed -> 10.dp
                                compact -> 12.dp
                                subscribed -> 13.dp
                                else -> 16.dp
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (subscribed) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 6.dp)
                        ) {
                            if (bellEntryAlpha > 0.01f) {
                                Icon(
                                    imageVector = bellIcon,
                                    contentDescription = null,
                                    tint = subscribedContentColor,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .graphicsLayer {
                                            alpha = bellEntryAlpha
                                            rotationZ = bellAngle
                                            translationX = bellOffsetDp.dp.toPx()
                                            transformOrigin = TransformOrigin(0.5f, 0.17f)
                                        }
                                )
                            }
                            if (!compact || inStage1) {
                                Text(
                                    text = "Subscribed",
                                    color = subscribedContentColor,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = if (compact) 13.sp else 14.sp,
                                        lineHeight = if (compact) 16.sp else 18.sp,
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 0.sp
                                    ),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            if (!inStage1 && bellEntryAlpha > 0.01f) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = subscribedContentColor,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .graphicsLayer { alpha = bellEntryAlpha }
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Subscribe",
                            color = Background,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = if (compact) 13.sp else 14.sp,
                                lineHeight = if (compact) 16.sp else 18.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.sp
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        if (isAnimating && subscribed && frame in SPARKLES_FIRST_FRAME..SPARKLES_LAST_FRAME) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawSubscribeSparkles(
                    frame = frame,
                    pillHeightPx = (if (compact) 34.dp else pillHeight).toPx(),
                    starPath = starPath
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotificationOptionsSheet(
    channelName: String? = null,
    currentPreference: NotificationPreference,
    onSelectPreference: (NotificationPreference) -> Unit,
    onUnsubscribe: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            val title = channelName?.takeIf { it.isNotBlank() }?.let { "Notifications for $it" } ?: "Notifications"
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )

            NotificationOptionRow(
                icon = Icons.Filled.NotificationsActive,
                label = "All",
                selected = currentPreference == NotificationPreference.ALL,
                onClick = {
                    onSelectPreference(NotificationPreference.ALL)
                    onDismiss()
                }
            )

            NotificationOptionRow(
                icon = Icons.Outlined.Notifications,
                label = "Personalized",
                selected = currentPreference == NotificationPreference.PERSONALIZED,
                onClick = {
                    onSelectPreference(NotificationPreference.PERSONALIZED)
                    onDismiss()
                }
            )

            NotificationOptionRow(
                icon = Icons.Outlined.NotificationsOff,
                label = "None",
                selected = currentPreference == NotificationPreference.NONE,
                onClick = {
                    onSelectPreference(NotificationPreference.NONE)
                    onDismiss()
                }
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = Color.White.copy(alpha = 0.1f)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable {
                        onDismiss()
                        onUnsubscribe()
                    }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.PersonRemove,
                    contentDescription = null,
                    tint = ErrorText,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    text = "Unsubscribe",
                    style = MaterialTheme.typography.bodyLarge,
                    color = ErrorText,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
internal fun NotificationOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { this.selected = selected }
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) TextPrimary else TextSecondary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) TextPrimary else TextSecondary,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = TextPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

private const val SUBSCRIBE_TOTAL_MS = 2700
private const val SUBSCRIBE_TOTAL_FRAMES = 162f // 2700 ms @ 60 fps
private const val STAGE4_START_FRAME = 42f    // 700 ms
private const val CONTAINER_END_FRAME = 85f   // ~1417 ms
private const val SPARKLES_FIRST_FRAME = 3f   // 50 ms
private const val SPARKLES_LAST_FRAME = 64f   // ~1067 ms
private const val PILL_MORPH_MS = 500         // 182590845 bounds transition (0.5s)
private const val COMPACT_TRANSITION_MS = 200 // compact_subscribe_button toggle (0.2s)
private const val BELL_FADE_IN_FRAMES = 18f   // 225874218 icon/chevron fade (0.3s)

private val SubscribeGlowPink = Color(0xFFFF2791)
private val SubscribeGlowRed = Color(0xFFFF0033)
private val SubscribePastelPink = Color(0xFFF6B7D4)
private val PillMorphEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val SparkleOutEasing = CubicBezierEasing(0.05f, 0f, 0f, 1f)

private data class SparkleSpec(
    val startFrame: Float,
    val endFrame: Float,
    val fadeStartFrame: Float,
    val colorStartFrame: Float,
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val outerRadius: Float,
    val innerRadius: Float,
    val isCircle: Boolean
)

private data class BurstSpec(
    val startFrame: Float,
    val endFrame: Float,
    val fadeStartFrame: Float,
    val centerX: Float,
    val centerY: Float
)

// Particle trajectories derived from subscribe_action_sparkles_dark_v4.json (180x96 @ 60fps).
private val SPARKLE_SPECS = listOf(
    SparkleSpec(22f, 53f, 46f, 31f, 152.389f, 60.006f, 163.139f, 64.256f, 12f, 4f, false),
    SparkleSpec(12f, 43f, 36f, 21f, 137.389f, 28.256f, 153.889f, 11.756f, 6f, 6f, true),
    SparkleSpec(16f, 47f, 40f, 25f, 131.889f, 67.756f, 141.130f, 83.498f, 8f, 3f, false),
    SparkleSpec(14f, 45f, 38f, 23f, 85.389f, 69.006f, 84.389f, 83.756f, 10f, 3f, false),
    SparkleSpec(11f, 42f, 35f, 20f, 111.639f, 26.506f, 114.639f, 12.256f, 12f, 4f, false),
    SparkleSpec(7f, 38f, 31f, 16f, 53.389f, 32.756f, 48.139f, 15.006f, 6f, 6f, true),
    SparkleSpec(5f, 36f, 29f, 14f, 36.139f, 64.006f, 24.514f, 82.631f, 6f, 6f, true),
    SparkleSpec(5f, 36f, 29f, 14f, 32.389f, 29.131f, 19.139f, 16.506f, 10f, 3f, false),
    SparkleSpec(3f, 34f, 27f, 12f, 23.264f, 42.881f, 10.389f, 41.006f, 8f, 3f, false)
)

// 6-dot micro-bursts spawned at circle1..circle3 endpoints (subscribe_action_sparkles_dark_v4.json).
private val BURST_SPECS = listOf(
    BurstSpec(38f, 64f, 53f, 153.75f, 11.75f),
    BurstSpec(33f, 59f, 48f, 48.14f, 15.01f),
    BurstSpec(29f, 55f, 44f, 24.51f, 82.63f)
)

// Damped oscillation keyframes from subscribe_action_bell_icon_dark_v4.json (60 fps, t = 0..75).
private val BELL_ROTATION_KEYS = listOf(
    0f to 0f, 7f to -15f, 18f to 40f, 26f to -30f,
    35f to 15f, 45f to -5f, 55f to 2f, 65f to -0.5f, 75f to 0f
)

private val BELL_HORIZONTAL_KEYS = listOf(
    0f to 0f, 8f to -0.8f, 16f to 1.5f, 23f to -1.8f, 31f to 1.8f,
    38f to -1.4f, 47f to 1.0f, 56f to -0.5f, 66f to 0.2f, 75f to 0f
)

private fun sampleKeyframes(keys: List<Pair<Float, Float>>, frame: Float): Float {
    if (frame <= keys.first().first) return keys.first().second
    if (frame >= keys.last().first) return keys.last().second
    for (i in 0 until keys.lastIndex) {
        val (t0, v0) = keys[i]
        val (t1, v1) = keys[i + 1]
        if (frame in t0..t1) {
            val frac = FastOutSlowInEasing.transform((frame - t0) / (t1 - t0))
            return v0 + (v1 - v0) * frac
        }
    }
    return 0f
}

private fun sampleBellRotation(stage4Frame: Float): Float = sampleKeyframes(BELL_ROTATION_KEYS, stage4Frame)

private fun sampleBellHorizontalDp(stage4Frame: Float): Float = sampleKeyframes(BELL_HORIZONTAL_KEYS, stage4Frame)

private fun DrawScope.drawSubscribeContainerSweep(frame: Float, pillWashAlpha: Float) {
    // Soft pastel-pink Stage 1 pill base under the crimson/pink gradient sweep.
    if (pillWashAlpha > 0f) {
        drawRect(color = SubscribePastelPink.copy(alpha = pillWashAlpha))
    }

    // Layer 1 sweep gradient (#FF2791 -> #FF0033) sweeping left-to-right across t=0..41, fading t=21..38.
    val layer1Fade = when {
        frame < 11f -> (frame / 11f).coerceIn(0f, 1f)
        frame < 21f -> 1f
        frame < 38f -> ((38f - frame) / 17f).coerceIn(0f, 1f)
        else -> 0f
    }
    if (layer1Fade > 0.01f) {
        val sweepFrac = FastOutSlowInEasing.transform((frame / 41f).coerceIn(0f, 1f))
        val colorFrac = ((frame - 5f) / 11f).coerceIn(0f, 1f)
        val activeColor = lerp(SubscribeGlowPink, SubscribeGlowRed, colorFrac)
        val centerX = size.width * (-0.3f + sweepFrac * 1.5f)
        val radius = size.width * 0.72f
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, activeColor.copy(alpha = layer1Fade * 0.42f), Color.Transparent),
                startX = centerX - radius,
                endX = centerX + radius
            )
        )
    }

    // Layer 2 diagonal pink glow highlight (t=10..81).
    val layer2Fade = when {
        frame < 10f -> 0f
        frame < 21f -> (frame - 10f) / 11f
        frame < 25f -> 1f
        frame < 81f -> ((81f - frame) / 56f).coerceIn(0f, 1f) * 0.45f
        else -> 0f
    }
    if (layer2Fade > 0.01f) {
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    SubscribeGlowPink.copy(alpha = layer2Fade * 0.36f),
                    SubscribeGlowRed.copy(alpha = layer2Fade * 0.14f),
                    Color.Transparent
                ),
                start = Offset(0f, size.height),
                end = Offset(size.width, 0f)
            )
        )
    }
}

private fun DrawScope.drawSubscribeSparkles(frame: Float, pillHeightPx: Float, starPath: Path) {
    val unit = pillHeightPx / 44f
    val centerY = size.height / 2f
    val outlineWidth = 1.dp.toPx()

    fun mapPoint(lx: Float, ly: Float): Offset = Offset(
        x = (lx / 180f) * size.width,
        y = centerY + (ly - 48f) * unit
    )

    SPARKLE_SPECS.forEach { s ->
        if (frame < s.startFrame || frame > s.endFrame) return@forEach
        val moveSpan = (s.fadeStartFrame - s.startFrame).coerceAtLeast(1f)
        val moveFrac = SparkleOutEasing.transform(((frame - s.startFrame) / moveSpan).coerceIn(0f, 1f))
        val pos = mapPoint(
            lx = s.startX + (s.endX - s.startX) * moveFrac,
            ly = s.startY + (s.endY - s.startY) * moveFrac
        )
        val alpha = if (frame <= s.fadeStartFrame) 1f else {
            ((s.endFrame - frame) / (s.endFrame - s.fadeStartFrame)).coerceIn(0f, 1f)
        }
        if (alpha <= 0.01f) return@forEach

        val colorFrac = ((frame - s.colorStartFrame) / 10f).coerceIn(0f, 1f)
        val fillColor = lerp(SubscribeGlowPink, SubscribeGlowRed, colorFrac).copy(alpha = alpha)
        val strokeColor = Color.Black.copy(alpha = alpha)
        val scale = moveFrac

        if (s.isCircle) {
            val r = (s.outerRadius * 0.48f * unit * scale).coerceAtLeast(0.5f)
            drawCircle(color = fillColor, radius = r, center = pos, style = Fill)
            drawCircle(color = strokeColor, radius = r, center = pos, style = Stroke(width = outlineWidth))
        } else {
            buildFourPointStar(
                path = starPath,
                center = pos,
                outerR = (s.outerRadius * 0.48f * unit * scale).coerceAtLeast(0.5f),
                innerR = (s.innerRadius * 0.48f * unit * scale).coerceAtLeast(0.2f)
            )
            drawPath(path = starPath, color = fillColor, style = Fill)
            drawPath(path = starPath, color = strokeColor, style = Stroke(width = outlineWidth))
        }
    }

    BURST_SPECS.forEach { b ->
        if (frame < b.startFrame || frame > b.endFrame) return@forEach
        val burstFrac = SparkleOutEasing.transform(((frame - b.startFrame) / 21f).coerceIn(0f, 1f))
        val alpha = if (frame <= b.fadeStartFrame) 1f else {
            ((b.endFrame - frame) / (b.endFrame - b.fadeStartFrame)).coerceIn(0f, 1f)
        }
        if (alpha <= 0.01f) return@forEach

        val center = mapPoint(b.centerX, b.centerY)
        val ringRadius = 9f * unit * burstFrac
        val dotRadius = (1.5f * unit * burstFrac).coerceAtLeast(0.8f)
        val dotColor = SubscribeGlowRed.copy(alpha = alpha)
        for (i in 0 until 6) {
            val angleRad = (i * 60.0) * (PI / 180.0)
            val dotPos = Offset(
                x = center.x + (cos(angleRad) * ringRadius).toFloat(),
                y = center.y + (sin(angleRad) * ringRadius).toFloat()
            )
            drawCircle(color = dotColor, radius = dotRadius, center = dotPos)
        }
    }
}

private fun buildFourPointStar(path: Path, center: Offset, outerR: Float, innerR: Float) {
    path.reset()
    for (i in 0 until 8) {
        val r = if (i % 2 == 0) outerR else innerR
        val angle = (i * 45.0 - 90.0) * (PI / 180.0)
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
}

