package id.flufclip.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.Splitscreen
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.imageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val SettingsCardBg = Color(0xFF171717)
private val SettingsCardBorder = Color(0xFF242424)
private val SettingsIconTileBg = Color(0xFF222222)
private val SettingsRowDivider = Color(0xFF232323)
private val SettingsSectionInk = Color(0xFF8E8E8E)

internal fun isOnWifi(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
}

private data class SettingsPickerOption<T>(
    val value: T,
    val label: String,
    val detail: String? = null,
)

private enum class SettingsSheet {
    PREFERRED_AUDIO,
    DOUBLE_TAP,
    WIFI_QUALITY,
    MOBILE_QUALITY,
    INLINE_PLAYBACK,
    DUAL_AUDIO_POLICY,
    DOWNLOAD_QUALITY,
}

private enum class SettingsConfirmAction {
    CLEAR_WATCH_HISTORY,
    CLEAR_SEARCH_HISTORY,
    RESET_HIDDEN_FEED,
    CLEAR_CACHE,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    autoplay: Boolean,
    onAutoplayChange: (Boolean) -> Unit,
    onAudioPreferenceChange: (AudioPreference) -> Unit,
    onVideoQualityPolicyChange: () -> Unit,
    onInlineStartMutedChange: (Boolean) -> Unit,
    onToggleDualMode: (Boolean) -> Unit,
    onSelectDualAudioPolicy: (String) -> Unit,
    onOpenDualPlayer: () -> Unit = {},
    localWatchHistoryCount: Int,
    searchHistoryCount: Int,
    hiddenItemsCount: Int,
    onAccount: () -> Unit,
    onClearWatchHistory: () -> Unit,
    onClearSearchHistory: () -> Unit,
    onResetHiddenFeed: () -> Unit,
    onClearFeedCaches: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeSheet by remember { mutableStateOf<SettingsSheet?>(null) }
    var confirmAction by remember { mutableStateOf<SettingsConfirmAction?>(null) }
    var cacheBytes by remember { mutableLongStateOf(-1L) }

    LaunchedEffect(Unit) {
        cacheBytes = withContext(Dispatchers.IO) { computeAppCacheBytes(context) }
    }

    val appVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { "0.1.0" }
    }

    val inlineModeLabel = when (PlayerSettings.inlinePlaybackMode) {
        "wifi" -> "Wi-Fi only"
        "off" -> "Off"
        else -> "Always on"
    }

    val downloadQualityLabel = when (PlayerSettings.defaultDownloadHeight) {
        0 -> "Best"
        -1 -> "Audio MP3"
        else -> "${PlayerSettings.defaultDownloadHeight}p"
    }

    val dualPolicyLabel = if (PlayerSettings.dualAudioPolicy == "mix") "Mix" else "Focus"

    val cacheValue = when {
        cacheBytes < 0L -> "…"
        cacheBytes == 0L -> "Empty"
        else -> Formatter.formatFileSize(context, cacheBytes)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = TextPrimary,
                )
            }
            Text(
                text = "Settings",
                color = TextPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
                modifier = Modifier.padding(start = 4.dp),
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 36.dp),
        ) {
            // Account Header Card
            item {
                AccountSettingsCard(onClick = onAccount)
            }

            // 1. Playback
            item {
                SettingsGroupLabel("Playback")
                SettingsGroupCard {
                    SettingsToggleRow(
                        icon = Icons.Outlined.PlayCircle,
                        title = "Autoplay",
                        subtitle = "Play next video automatically",
                        checked = autoplay,
                        onCheckedChange = onAutoplayChange,
                    )
                    SettingsGroupDivider()
                    SettingsToggleRow(
                        icon = Icons.Outlined.Headphones,
                        title = "Background play",
                        subtitle = "Continue audio when leaving the app",
                        checked = PlayerSettings.backgroundPlayback,
                        onCheckedChange = { PlayerSettings.updateBackgroundPlayback(it) },
                    )
                    SettingsGroupDivider()
                    SettingsToggleRow(
                        icon = Icons.Outlined.PictureInPictureAlt,
                        title = "Picture-in-Picture",
                        subtitle = "Floating video window on home exit",
                        checked = PlayerSettings.pipEnabled,
                        onCheckedChange = { PlayerSettings.updatePipEnabled(it) },
                    )
                    SettingsGroupDivider()
                    SettingsValueRow(
                        icon = Icons.Outlined.GraphicEq,
                        title = "Preferred audio",
                        value = PlayerSettings.audioPreference.label,
                        onClick = { activeSheet = SettingsSheet.PREFERRED_AUDIO },
                    )
                    SettingsGroupDivider()
                    SettingsValueRow(
                        icon = Icons.Outlined.FastForward,
                        title = "Double-tap to seek",
                        value = "${PlayerSettings.doubleTapSeconds}s",
                        onClick = { activeSheet = SettingsSheet.DOUBLE_TAP },
                    )
                    SettingsGroupDivider()
                    SettingsToggleRow(
                        icon = Icons.AutoMirrored.Outlined.VolumeUp,
                        title = "Stable volume",
                        subtitle = "Balance loud and quiet moments",
                        checked = PlayerSettings.stableVolume,
                        onCheckedChange = { PlayerSettings.updateStableVolume(it) },
                    )
                    SettingsGroupDivider()
                    SettingsToggleRow(
                        icon = Icons.Outlined.BlurOn,
                        title = "Ambient mode",
                        subtitle = "Soft color glow behind the player",
                        checked = PlayerSettings.ambientMode,
                        onCheckedChange = { PlayerSettings.updateAmbientMode(it) },
                    )
                }
            }

            // 2. Video quality & feeds
            item {
                SettingsGroupLabel("Video quality & feeds")
                SettingsGroupCard {
                    SettingsValueRow(
                        icon = Icons.Outlined.Wifi,
                        title = "Quality on Wi-Fi",
                        value = "${PlayerSettings.wifiMaxVideoHeight}p",
                        onClick = { activeSheet = SettingsSheet.WIFI_QUALITY },
                    )
                    SettingsGroupDivider()
                    SettingsValueRow(
                        icon = Icons.Outlined.SignalCellularAlt,
                        title = "Quality on mobile data",
                        value = "${PlayerSettings.mobileMaxVideoHeight}p",
                        onClick = { activeSheet = SettingsSheet.MOBILE_QUALITY },
                    )
                    SettingsGroupDivider()
                    SettingsValueRow(
                        icon = Icons.Outlined.SmartDisplay,
                        title = "Playback in feeds",
                        value = inlineModeLabel,
                        onClick = { activeSheet = SettingsSheet.INLINE_PLAYBACK },
                    )
                    SettingsGroupDivider()
                    SettingsToggleRow(
                        icon = Icons.AutoMirrored.Outlined.VolumeOff,
                        title = "Mute feed previews",
                        subtitle = "Start inline previews without sound",
                        checked = PlayerSettings.inlineStartMuted,
                        enabled = PlayerSettings.inlinePlaybackMode != "off",
                        onCheckedChange = {
                            PlayerSettings.updateInlineStartMuted(it)
                            onInlineStartMutedChange(it)
                        },
                    )
                }
            }

            // 3. Dual player
            item {
                SettingsGroupLabel("Dual player")
                SettingsGroupCard {
                    SettingsToggleRow(
                        icon = Icons.Outlined.Splitscreen,
                        title = "Dual Tab Mode",
                        subtitle = "Watch two videos side by side",
                        checked = PlayerSettings.dualModeEnabled,
                        onCheckedChange = onToggleDualMode,
                    )
                    SettingsGroupDivider()
                    SettingsValueRow(
                        icon = Icons.Outlined.Tune,
                        title = "Audio policy",
                        value = dualPolicyLabel,
                        enabled = PlayerSettings.dualModeEnabled,
                        onClick = { activeSheet = SettingsSheet.DUAL_AUDIO_POLICY },
                    )
                    if (PlayerSettings.dualModeEnabled) {
                        SettingsGroupDivider()
                        SettingsValueRow(
                            icon = Icons.Outlined.PlayCircle,
                            title = "Open Dual Player",
                            subtitle = "Jump directly to the two-slot player",
                            onClick = onOpenDualPlayer,
                        )
                    }
                }
            }

            // 4. Downloads
            item {
                SettingsGroupLabel("Downloads")
                SettingsGroupCard {
                    SettingsValueRow(
                        icon = Icons.Outlined.Download,
                        title = "Default quality",
                        value = downloadQualityLabel,
                        onClick = { activeSheet = SettingsSheet.DOWNLOAD_QUALITY },
                    )
                    SettingsGroupDivider()
                    SettingsToggleRow(
                        icon = Icons.Outlined.Wifi,
                        title = "Wi-Fi only",
                        subtitle = "Prevent downloads on mobile data",
                        checked = PlayerSettings.downloadWifiOnly,
                        onCheckedChange = { PlayerSettings.updateDownloadWifiOnly(it) },
                    )
                    SettingsGroupDivider()
                    SettingsInfoRow(
                        icon = Icons.Outlined.Folder,
                        title = "Save location",
                        subtitle = "Downloads/$DOWNLOAD_SUBDIRECTORY",
                    )
                }
            }

            // 5. Privacy & storage
            item {
                SettingsGroupLabel("Privacy & storage")
                SettingsGroupCard {
                    SettingsValueRow(
                        icon = Icons.Outlined.History,
                        title = "Clear watch history",
                        subtitle = "Local device history only",
                        value = if (localWatchHistoryCount > 0) "$localWatchHistoryCount" else "Empty",
                        enabled = localWatchHistoryCount > 0,
                        showChevron = false,
                        onClick = { confirmAction = SettingsConfirmAction.CLEAR_WATCH_HISTORY },
                    )
                    SettingsGroupDivider()
                    SettingsValueRow(
                        icon = Icons.Outlined.SearchOff,
                        title = "Clear search history",
                        value = if (searchHistoryCount > 0) "$searchHistoryCount" else "Empty",
                        enabled = searchHistoryCount > 0,
                        showChevron = false,
                        onClick = { confirmAction = SettingsConfirmAction.CLEAR_SEARCH_HISTORY },
                    )
                    SettingsGroupDivider()
                    SettingsValueRow(
                        icon = Icons.Outlined.VisibilityOff,
                        title = "Reset hidden items",
                        subtitle = "Restore \"Not interested\" recommendations",
                        value = if (hiddenItemsCount > 0) "$hiddenItemsCount" else "None",
                        enabled = hiddenItemsCount > 0,
                        showChevron = false,
                        onClick = { confirmAction = SettingsConfirmAction.RESET_HIDDEN_FEED },
                    )
                    SettingsGroupDivider()
                    SettingsValueRow(
                        icon = Icons.Outlined.DeleteOutline,
                        title = "Clear cache",
                        subtitle = "Thumbnails and feed snapshots",
                        value = cacheValue,
                        showChevron = false,
                        onClick = { confirmAction = SettingsConfirmAction.CLEAR_CACHE },
                    )
                }
            }

            // 6. About
            item {
                SettingsGroupLabel("About")
                AboutFooterCard(appVersion = appVersion)
            }
        }
    }

    when (activeSheet) {
        SettingsSheet.PREFERRED_AUDIO -> {
            SettingsChoiceSheet(
                title = "Preferred audio",
                options = AudioPreference.entries.map { SettingsPickerOption(it, it.label) },
                selected = PlayerSettings.audioPreference,
                footer = "Falls back to original audio when unavailable.",
                onDismiss = { activeSheet = null },
                onSelect = { pref ->
                    onAudioPreferenceChange(pref)
                    activeSheet = null
                },
            )
        }
        SettingsSheet.DOUBLE_TAP -> {
            SettingsChoiceSheet(
                title = "Double-tap to seek",
                options = PlayerSettings.doubleTapChoices.map { SettingsPickerOption(it, "$it seconds") },
                selected = PlayerSettings.doubleTapSeconds,
                onDismiss = { activeSheet = null },
                onSelect = { seconds ->
                    PlayerSettings.updateDoubleTap(seconds)
                    activeSheet = null
                },
            )
        }
        SettingsSheet.WIFI_QUALITY -> {
            SettingsChoiceSheet(
                title = "Quality on Wi-Fi",
                options = PlayerSettings.qualityHeightChoices.map { SettingsPickerOption(it, "${it}p") },
                selected = PlayerSettings.wifiMaxVideoHeight,
                onDismiss = { activeSheet = null },
                onSelect = { height ->
                    PlayerSettings.updateWifiMaxVideoHeight(height)
                    onVideoQualityPolicyChange()
                    activeSheet = null
                },
            )
        }
        SettingsSheet.MOBILE_QUALITY -> {
            SettingsChoiceSheet(
                title = "Quality on mobile data",
                options = PlayerSettings.qualityHeightChoices.map { SettingsPickerOption(it, "${it}p") },
                selected = PlayerSettings.mobileMaxVideoHeight,
                onDismiss = { activeSheet = null },
                onSelect = { height ->
                    PlayerSettings.updateMobileMaxVideoHeight(height)
                    onVideoQualityPolicyChange()
                    activeSheet = null
                },
            )
        }
        SettingsSheet.INLINE_PLAYBACK -> {
            SettingsChoiceSheet(
                title = "Playback in feeds",
                options = listOf(
                    SettingsPickerOption("always", "Always on", "Play previews on Wi-Fi and mobile data"),
                    SettingsPickerOption("wifi", "Wi-Fi only", "Play previews only on Wi-Fi"),
                    SettingsPickerOption("off", "Off", "Show static thumbnails only"),
                ),
                selected = PlayerSettings.inlinePlaybackMode,
                onDismiss = { activeSheet = null },
                onSelect = { mode ->
                    PlayerSettings.updateInlinePlaybackMode(mode)
                    activeSheet = null
                },
            )
        }
        SettingsSheet.DUAL_AUDIO_POLICY -> {
            SettingsChoiceSheet(
                title = "Dual audio policy",
                options = listOf(
                    SettingsPickerOption("focus", "Focus", "Mute the unfocused slot automatically"),
                    SettingsPickerOption("mix", "Mix", "Play audio from both videos together"),
                ),
                selected = PlayerSettings.dualAudioPolicy,
                onDismiss = { activeSheet = null },
                onSelect = { policy ->
                    onSelectDualAudioPolicy(policy)
                    activeSheet = null
                },
            )
        }
        SettingsSheet.DOWNLOAD_QUALITY -> {
            SettingsChoiceSheet(
                title = "Default download quality",
                options = listOf(
                    SettingsPickerOption(0, "Best quality", "Highest available MP4"),
                    SettingsPickerOption(1080, "1080p"),
                    SettingsPickerOption(720, "720p"),
                    SettingsPickerOption(480, "480p"),
                    SettingsPickerOption(360, "360p"),
                    SettingsPickerOption(-1, "Audio only (MP3)"),
                ),
                selected = PlayerSettings.defaultDownloadHeight,
                onDismiss = { activeSheet = null },
                onSelect = { height ->
                    PlayerSettings.updateDefaultDownloadHeight(height)
                    activeSheet = null
                },
            )
        }
        null -> Unit
    }

    confirmAction?.let { action ->
        val (title, body, confirmLabel) = when (action) {
            SettingsConfirmAction.CLEAR_WATCH_HISTORY -> Triple(
                "Clear local watch history?",
                "Removes watch history stored on this device. Your YouTube account history stays untouched.",
                "Clear",
            )
            SettingsConfirmAction.CLEAR_SEARCH_HISTORY -> Triple(
                "Clear search history?",
                "Removes all recent search queries saved on this device.",
                "Clear",
            )
            SettingsConfirmAction.RESET_HIDDEN_FEED -> Triple(
                "Reset hidden items?",
                "Videos and channels marked \"Not interested\" can appear in your feed again.",
                "Reset",
            )
            SettingsConfirmAction.CLEAR_CACHE -> Triple(
                "Clear cache?",
                "Removes cached thumbnails and feed snapshots. Downloads and your account are kept.",
                "Clear",
            )
        }
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            containerColor = SurfaceElevated,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            shape = RoundedCornerShape(20.dp),
            title = { Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = { Text(body, fontSize = 14.sp, lineHeight = 20.sp) },
            dismissButton = {
                TextButton(onClick = { confirmAction = null }) {
                    Text("Cancel", color = TextSecondary, fontWeight = FontWeight.Medium)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmAction = null
                        when (action) {
                            SettingsConfirmAction.CLEAR_WATCH_HISTORY -> {
                                onClearWatchHistory()
                                Toast.makeText(context, "Local watch history cleared", Toast.LENGTH_SHORT).show()
                            }
                            SettingsConfirmAction.CLEAR_SEARCH_HISTORY -> {
                                onClearSearchHistory()
                                Toast.makeText(context, "Search history cleared", Toast.LENGTH_SHORT).show()
                            }
                            SettingsConfirmAction.RESET_HIDDEN_FEED -> {
                                onResetHiddenFeed()
                                Toast.makeText(context, "Hidden items reset", Toast.LENGTH_SHORT).show()
                            }
                            SettingsConfirmAction.CLEAR_CACHE -> {
                                onClearFeedCaches()
                                scope.launch {
                                    withContext(Dispatchers.IO) { clearAppCache(context) }
                                    cacheBytes = withContext(Dispatchers.IO) { computeAppCacheBytes(context) }
                                    Toast.makeText(context, "Cache cleared", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                ) {
                    Text(confirmLabel, color = ErrorText, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}

@Composable
private fun AccountSettingsCard(onClick: () -> Unit) {
    val profile = YouTubeAuth.profile
    val loggedIn = YouTubeAuth.isLoggedIn
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(SettingsCardBg)
            .border(1.dp, SettingsCardBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(SettingsIconTileBg),
            contentAlignment = Alignment.Center,
        ) {
            if (!profile.avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = profile.avatarUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.AccountCircle,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (loggedIn) {
                    profile.name.ifBlank { "YouTube account" }
                } else {
                    "Sign in"
                },
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (loggedIn) {
                    profile.emailOrHandle.ifBlank { "Manage or switch account" }
                } else {
                    "Sync history, playlists & subscriptions"
                },
                color = TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Color(0xFF767676),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SettingsGroupLabel(title: String) {
    Text(
        text = title.uppercase(),
        color = SettingsSectionInk,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 6.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingsGroupCard(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(SettingsCardBg)
            .border(1.dp, SettingsCardBorder, shape),
        content = content,
    )
}

@Composable
private fun SettingsGroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 62.dp, end = 14.dp),
        thickness = 1.dp,
        color = SettingsRowDivider,
    )
}

@Composable
private fun SettingsIconTile(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(SettingsIconTileBg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextPrimary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SettingsMinimalSwitch(checked: Boolean) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 18.dp else 2.dp,
        animationSpec = tween(150),
        label = "settingsSwitchThumb",
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) TextPrimary else Color(0xFF3A3A3A),
        animationSpec = tween(150),
        label = "settingsSwitchTrack",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) Color(0xFF141414) else Color(0xFFB5B5B5),
        animationSpec = tween(150),
        label = "settingsSwitchThumbColor",
    )
    Box(
        modifier = Modifier
            .size(width = 40.dp, height = 24.dp)
            .clip(CircleShape)
            .background(trackColor),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = thumbOffset)
                .size(20.dp)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconTile(icon)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        SettingsMinimalSwitch(checked = checked)
    }
}

@Composable
private fun SettingsValueRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    value: String? = null,
    enabled: Boolean = true,
    showChevron: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconTile(icon)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!value.isNullOrBlank()) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = value,
                color = TextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 128.dp),
            )
        }
        if (showChevron) {
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Color(0xFF6B6B6B),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SettingsInfoRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconTile(icon)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
    }
}

@Composable
private fun AboutFooterCard(appVersion: String) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(SettingsCardBg)
            .border(1.dp, SettingsCardBorder, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "FlufPlay",
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "v$appVersion",
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(SettingsIconTileBg)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Media3 ExoPlayer · NewPipe Extractor · yt-dlp",
            color = TextSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> SettingsChoiceSheet(
    title: String,
    options: List<SettingsPickerOption<T>>,
    selected: T,
    footer: String? = null,
    onDismiss: () -> Unit,
    onSelect: (T) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1E1E),
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFF4A4A4A))
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            )
            options.forEach { option ->
                val isSelected = option.value == selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) Color(0xFF2B2B2B) else Color.Transparent)
                        .clickable { onSelect(option.value) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = option.label,
                            color = TextPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                        if (!option.detail.isNullOrBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = option.detail,
                                color = TextSecondary,
                                fontSize = 12.sp,
                            )
                        }
                    }
                    if (isSelected) {
                        Spacer(Modifier.width(12.dp))
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = TextPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            if (!footer.isNullOrBlank()) {
                Text(
                    text = footer,
                    color = SettingsSectionInk,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
        }
    }
}

private fun computeAppCacheBytes(context: Context): Long {
    val imageCacheDir = File(context.cacheDir, "image_cache")
    return directorySizeBytes(imageCacheDir)
}

private fun directorySizeBytes(file: File): Long {
    if (!file.exists()) return 0L
    if (file.isFile) return file.length().coerceAtLeast(0L)
    return file.listFiles()?.sumOf(::directorySizeBytes) ?: 0L
}

@OptIn(coil.annotation.ExperimentalCoilApi::class)
private fun clearAppCache(context: Context) {
    runCatching {
        context.imageLoader.memoryCache?.clear()
        context.imageLoader.diskCache?.clear()
    }
    runCatching {
        File(context.cacheDir, "image_cache").deleteRecursively()
    }
}
