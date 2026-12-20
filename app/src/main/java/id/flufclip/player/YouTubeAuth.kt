package id.flufclip.player

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class YouTubeUserProfile(
    val name: String = "",
    val emailOrHandle: String = "",
    val avatarUrl: String? = null
)

object YouTubeAuth {
    private const val PREFS_NAME = "youtube_auth"
    private const val KEY_COOKIES = "raw_cookies"
    private const val KEY_SCOPE = "session_scope"
    private const val KEY_NAME = "profile_name"
    private const val KEY_EMAIL = "profile_email"
    private const val KEY_AVATAR = "profile_avatar"

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val httpClient = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).addNetworkInterceptor(accountHeaderInterceptor).build()

    var isLoggedIn by mutableStateOf(false)
        private set

    var sessionRevision by mutableIntStateOf(0)
        private set

    var sessionScopeId by mutableStateOf("")
        private set

    var profile by mutableStateOf(YouTubeUserProfile())
        private set

    var profileLoading by mutableStateOf(false)
        private set

    var profileError by mutableStateOf<String?>(null)
        private set

    internal var savedAccounts by mutableStateOf<List<SavedAccount>>(emptyList())
        private set
    internal var accountStorageError by mutableStateOf(false)
        private set

    private var rawCookies: String = ""
    private var profileJob: Job? = null

    @Volatile
    private var profileRequestId = 0

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sessionScopeId = prefs.getString(KEY_SCOPE, null)?.takeIf { it.isNotBlank() }
            ?: java.util.UUID.randomUUID().toString().also { prefs.edit().putString(KEY_SCOPE, it).apply() }
        rawCookies = prefs.getString(KEY_COOKIES, "").orEmpty()
        val name = prefs.getString(KEY_NAME, "").orEmpty()
        val email = prefs.getString(KEY_EMAIL, "").orEmpty()
        val avatar = prefs.getString(KEY_AVATAR, null)
        profile = YouTubeUserProfile(name, email, avatar)
        isLoggedIn = hasValidAuthCookies(rawCookies)

        try {
            savedAccounts = AccountVault.read(context)
            accountStorageError = false
            if (isLoggedIn) scope.launch {
                try { saveCurrentAccount(context) } catch (_: Exception) { accountStorageError = true }
            }
        } catch (_: Exception) { accountStorageError = true }

        if (isLoggedIn && (name.isBlank() || avatar.isNullOrBlank())) {
            refreshProfile(context)
        }
    }

    private fun hasValidAuthCookies(cookies: String): Boolean {
        if (cookies.isBlank()) return false
        return cookies.contains("SAPISID=") || cookies.contains("__Secure-3PAPISID=") || cookies.contains("LOGIN_INFO=")
    }

    private fun saveCurrentAccount(context: Context) {
        if (!isLoggedIn || rawCookies.isBlank()) return
        val updated = savedAccounts.filterNot { it.id == sessionScopeId } + SavedAccount(sessionScopeId, rawCookies, profile)
        AccountVault.write(context, updated)
        savedAccounts = updated
    }

    internal fun prepareAddAccount(context: Context): Boolean = try {
        if (accountStorageError) false else { saveCurrentAccount(context); true }
    } catch (_: Exception) { accountStorageError = true; false }

    internal fun switchAccount(context: Context, id: String): Boolean {
        val selected = savedAccounts.firstOrNull { it.id == id } ?: return false
        if (id == sessionScopeId && isLoggedIn) return true
        if (!prepareAddAccount(context) || !hasValidAuthCookies(selected.cookies)) return false
        PlaybackTracker.stop(sendFinal = false)
        profileJob?.cancel()
        profileJob = null
        profileLoading = false
        profileError = null
        sessionRevision++
        sessionScopeId = selected.id
        rawCookies = selected.cookies
        profile = selected.profile
        isLoggedIn = true
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_SCOPE, sessionScopeId).putString(KEY_COOKIES, rawCookies)
            .putString(KEY_NAME, profile.name).putString(KEY_EMAIL, profile.emailOrHandle)
            .putString(KEY_AVATAR, profile.avatarUrl).apply()
        refreshProfile(context)
        return true
    }

    fun saveAuth(context: Context, cookies: String, name: String? = null, email: String? = null, avatarUrl: String? = null) {
        if (isLoggedIn) PlaybackTracker.stop(sendFinal = false)
        sessionRevision++
        sessionScopeId = java.util.UUID.randomUUID().toString()
        profileJob?.cancel()
        profileJob = null
        profileLoading = false
        profileError = null
        rawCookies = cookies
        isLoggedIn = hasValidAuthCookies(cookies)
        profile = YouTubeUserProfile(
            name = name.orEmpty(),
            emailOrHandle = email.orEmpty(),
            avatarUrl = avatarUrl
        )

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_SCOPE, sessionScopeId)
            .putString(KEY_COOKIES, cookies)
            .putString(KEY_NAME, profile.name)
            .putString(KEY_EMAIL, profile.emailOrHandle)
            .putString(KEY_AVATAR, profile.avatarUrl)
            .apply()

        if (isLoggedIn) {
            scope.launch {
                try { saveCurrentAccount(context) } catch (_: Exception) { accountStorageError = true }
            }
            refreshProfile(context)
        }
    }

    fun logout(context: Context) {
        try {
            val retained = savedAccounts.filterNot { it.id == sessionScopeId }
            if (accountStorageError) error("Account storage unavailable")
            AccountVault.write(context, retained)
            savedAccounts = retained
        } catch (_: Exception) {
            accountStorageError = true
            Toast.makeText(context, "Unable to remove saved account. Try again.", Toast.LENGTH_LONG).show()
            return
        }
        PlaybackTracker.stop(sendFinal = false)
        sessionRevision++
        sessionScopeId = java.util.UUID.randomUUID().toString()
        profileJob?.cancel()
        profileJob = null
        profileLoading = false
        profileError = null
        rawCookies = ""
        isLoggedIn = false
        profile = YouTubeUserProfile()

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().putString(KEY_SCOPE, sessionScopeId).apply()

        runCatching {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        }
    }

    fun getCookies(): String = rawCookies

    fun extractCookie(cookieName: String): String? {
        if (rawCookies.isBlank()) return null
        val parts = rawCookies.split(";")
        for (part in parts) {
            val trimmed = part.trim()
            if (trimmed.startsWith("$cookieName=")) {
                return trimmed.removePrefix("$cookieName=").trim()
            }
        }
        return null
    }

    fun getSapisid(): String? {
        return extractCookie("SAPISID")
            ?: extractCookie("__Secure-3PAPISID")
            ?: extractCookie("__Secure-1PAPISID")
    }

    private fun sha1(input: String): String {
        val md = MessageDigest.getInstance("SHA-1")
        val bytes = md.digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun buildAuthHeaders(origin: String = "https://www.youtube.com"): Map<String, String> {
        if (!isLoggedIn || rawCookies.isBlank()) return emptyMap()
        val headers = mutableMapOf<String, String>()
        headers["Cookie"] = rawCookies
        headers["Origin"] = origin
        headers["X-Origin"] = origin
        headers["X-Goog-AuthUser"] = "0"

        val epochSec = System.currentTimeMillis() / 1000L
        val authParts = mutableListOf<String>()
        val sapisid = extractCookie("SAPISID")
        val sapisid1p = extractCookie("__Secure-1PAPISID")
        val sapisid3p = extractCookie("__Secure-3PAPISID")

        val primarySapisid = sapisid ?: sapisid3p ?: sapisid1p
        if (!primarySapisid.isNullOrBlank()) {
            authParts.add("SAPISIDHASH ${epochSec}_${sha1("$epochSec $primarySapisid $origin")}")
        }
        if (!sapisid1p.isNullOrBlank()) {
            authParts.add("SAPISID1PHASH ${epochSec}_${sha1("$epochSec $sapisid1p $origin")}")
        }
        if (!sapisid3p.isNullOrBlank()) {
            authParts.add("SAPISID3PHASH ${epochSec}_${sha1("$epochSec $sapisid3p $origin")}")
        }
        if (authParts.isNotEmpty()) {
            headers["Authorization"] = authParts.joinToString(" ")
        }
        return headers
    }

    fun writeNetscapeCookiesFile(cacheDir: File): File? {
        if (rawCookies.isBlank()) return null
        return runCatching {
            val file = File(cacheDir, "yt_cookies_${System.currentTimeMillis()}.txt")
            val sb = StringBuilder()
            sb.append("# Netscape HTTP Cookie File\n")
            sb.append("# Generated by FlufPlay YouTubeAuth\n\n")

            val pairs = rawCookies.split(";")
            val expiry = (System.currentTimeMillis() / 1000L) + 31536000L // 1 year expiry

            for (pair in pairs) {
                val trimmed = pair.trim()
                if (trimmed.isEmpty()) continue
                val idx = trimmed.indexOf('=')
                if (idx > 0) {
                    val key = trimmed.substring(0, idx).trim()
                    val value = trimmed.substring(idx + 1).trim()
                    if (key.isNotEmpty()) {
                        val isSecure = key.startsWith("__Secure-") || key == "SAPISID"
                        sb.append(".youtube.com\tTRUE\t/\t${if (isSecure) "TRUE" else "FALSE"}\t$expiry\t$key\t$value\n")
                    }
                }
            }
            file.writeText(sb.toString())
            file
        }.getOrNull()
    }

    fun refreshProfile(context: Context) {
        if (!isLoggedIn || rawCookies.isBlank()) {
            profileJob?.cancel()
            profileJob = null
            profileLoading = false
            profileError = null
            return
        }

        profileJob?.cancel()
        val revision = sessionRevision
        val requestId = ++profileRequestId
        val appContext = context.applicationContext
        profileLoading = true
        profileError = null

        fun isCurrent(): Boolean = requestId == profileRequestId && revision == sessionRevision && isLoggedIn

        suspend fun reportFailure(message: String) {
            withContext(Dispatchers.Main.immediate) {
                if (isCurrent()) profileError = message
            }
        }

        profileJob = scope.launch {
            try {
                val authHeaders = buildAuthHeaders()
                val body = JSONObject().put("context", JSONObject().put("client", JSONObject().put("clientName", "WEB").put("clientVersion", "2.20240101.00.00")))
                val reqBuilder = Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/account/account_menu")
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36")
                    .post(body.toString().toRequestBody("application/json".toMediaType()))

                authHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

                httpClient.newCall(reqBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        reportFailure("YouTube couldn't load profile details (HTTP ${response.code}).")
                        return@use
                    }
                    val resString = response.body?.string().orEmpty()
                    if (resString.isBlank()) {
                        reportFailure("YouTube returned an empty profile response.")
                        return@use
                    }

                    val json = JSONObject(resString)
                    val actions = json.optJSONArray("actions")
                    val header = actions?.optJSONObject(0)
                        ?.optJSONObject("openPopupAction")
                        ?.optJSONObject("popup")
                        ?.optJSONObject("multiPageMenuRenderer")
                        ?.optJSONObject("header")
                        ?.optJSONObject("activeAccountHeaderRenderer")

                    if (header == null) {
                        reportFailure("YouTube didn't return profile details.")
                        return@use
                    }

                    val accountName = header.optJSONObject("accountName")
                    val name = accountName?.optString("simpleText").orEmpty().ifBlank {
                        accountName?.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty()
                    }
                    val handle = header.optJSONObject("email")?.optString("simpleText").orEmpty().ifBlank {
                        val channelHandle = header.optJSONObject("channelHandle")
                        channelHandle?.optString("simpleText").orEmpty().ifBlank {
                            channelHandle?.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty()
                        }
                    }
                    val thumbs = header.optJSONObject("accountPhoto")?.optJSONArray("thumbnails")
                    val avatarUrl = thumbs?.let {
                        if (it.length() > 0) it.optJSONObject(it.length() - 1)?.optString("url") else null
                    }

                    if (name.isBlank() && avatarUrl.isNullOrBlank()) {
                        reportFailure("YouTube returned no profile details.")
                        return@use
                    }

                    withContext(Dispatchers.Main.immediate) {
                        if (!isCurrent()) return@withContext
                        val updated = YouTubeUserProfile(
                            name = name.ifBlank { profile.name },
                            emailOrHandle = handle.ifBlank { profile.emailOrHandle },
                            avatarUrl = avatarUrl ?: profile.avatarUrl
                        )
                        profile = updated
                        profileError = null
                        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                            .putString(KEY_NAME, updated.name)
                            .putString(KEY_EMAIL, updated.emailOrHandle)
                            .putString(KEY_AVATAR, updated.avatarUrl)
                            .apply()
                    }
                    if (!accountStorageError) {
                        try {
                            withContext(Dispatchers.IO) {
                                saveCurrentAccount(appContext)
                            }
                        } catch (_: Exception) {
                            accountStorageError = true
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                reportFailure("Couldn't reach YouTube to load profile details.")
            } finally {
                withContext(NonCancellable + Dispatchers.Main.immediate) {
                    if (isCurrent()) profileLoading = false
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeLoginDialog(
    onDismiss: () -> Unit,
    addAccount: Boolean = false
) {
    val isWideScreen = LocalConfiguration.current.screenWidthDp >= 600
    var loading by remember { mutableStateOf(true) }
    var webReady by remember(addAccount) { mutableStateOf(!addAccount) }
    var completed by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }
    var currentHost by remember { mutableStateOf("accounts.google.com") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var webInstanceKey by remember { mutableIntStateOf(0) }
    val coroutineScope = rememberCoroutineScope()
    val previousCookies = remember(addAccount) { if (addAccount) YouTubeAuth.getCookies() else "" }

    DisposableEffect(addAccount) {
        if (addAccount) CookieManager.getInstance().removeAllCookies { webReady = true }
        onDispose {
            webViewRef = null
            if (addAccount && !completed && previousCookies.isNotBlank()) {
                val manager = CookieManager.getInstance()
                manager.removeAllCookies {
                    previousCookies.split(';').map { it.trim() }.filter { it.contains('=') }.forEach {
                        manager.setCookie("https://www.youtube.com", "$it; Domain=.youtube.com; Path=/; Secure")
                    }
                    manager.flush()
                }
            }
        }
    }

    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val modalScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.94f,
        animationSpec = tween(220),
        label = "loginModalScale",
    )
    val sheetOffsetY by animateDpAsState(
        targetValue = if (entered) 0.dp else 44.dp,
        animationSpec = tween(260),
        label = "loginSheetSlide",
    )
    val panelAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(180),
        label = "loginPanelAlpha",
    )

    val panelBg = if (isWideScreen) AccountModalBg else AccountSheetBg
    val panelShape = if (isWideScreen) {
        RoundedCornerShape(26.dp)
    } else {
        RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    }
    val panelBorder = if (isWideScreen) Color(0xFF292929) else Color(0xFF282828)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentAlignment = if (isWideScreen) Alignment.Center else Alignment.BottomCenter,
        ) {
            Surface(
                modifier = Modifier
                    .then(
                        if (isWideScreen) {
                            Modifier
                                .padding(horizontal = 24.dp, vertical = 20.dp)
                                .widthIn(max = 460.dp)
                                .heightIn(max = 640.dp)
                                .fillMaxWidth()
                                .fillMaxHeight(0.88f)
                                .graphicsLayer {
                                    scaleX = modalScale
                                    scaleY = modalScale
                                    alpha = panelAlpha
                                }
                        } else {
                            Modifier
                                .padding(top = 18.dp)
                                .fillMaxSize()
                                .offset(y = sheetOffsetY)
                                .graphicsLayer { alpha = panelAlpha }
                        },
                    )
                    .border(1.dp, panelBorder, panelShape),
                shape = panelShape,
                color = panelBg,
                tonalElevation = 0.dp,
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (!isWideScreen) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 9.dp, bottom = 3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 36.dp, height = 4.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF383838)),
                            )
                        }
                    }

                    // Minimal Secure Bar Header (Header A)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = if (isWideScreen) 12.dp else 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.width(68.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onDismiss),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close",
                                    tint = Color(0xFFE5E5E5),
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            androidx.compose.animation.AnimatedVisibility(
                                visible = canGoBack && !completed,
                                enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.85f, animationSpec = tween(160)),
                                exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.85f, animationSpec = tween(120)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable { webViewRef?.goBack() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                        tint = Color(0xFFCFCFCF),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = if (addAccount) "Add YouTube account" else "Sign in to YouTube",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccountInkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(1.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = AccountInkSecondary,
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = currentHost,
                                    fontSize = 11.sp,
                                    color = AccountInkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.width(68.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .alpha(if (webReady && !completed) 1f else 0.35f)
                                    .clickable(enabled = webReady && !completed) { webViewRef?.reload() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Reload",
                                    tint = Color(0xFFBDBDBD),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    // Smooth monochrome 2.dp progress bar (zero layout jump)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(Color(0xFF242424)),
                    ) {
                        if (loading || !webReady || completed) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxSize(),
                                color = AccountInkPrimary,
                                trackColor = Color(0xFF222222),
                            )
                        }
                    }

                    if (addAccount) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF191919))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = Color(0xFFDCDCDC),
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Your current signed-in account stays saved on this device.",
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                                color = Color(0xFFA8A8A8),
                            )
                        }
                        HorizontalDivider(color = Color(0xFF242424), thickness = 0.75.dp)
                    }

                    // WebView + Preparing / Completing States
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(Color(0xFF101010)),
                    ) {
                        if (webReady) {
                            key(webInstanceKey) {
                                AndroidView(
                                    modifier = Modifier.fillMaxSize(),
                                    factory = { ctx ->
                                        WebView(ctx).apply {
                                            setBackgroundColor(android.graphics.Color.parseColor("#131314"))
                                            settings.apply {
                                                javaScriptEnabled = true
                                                domStorageEnabled = true
                                                useWideViewPort = true
                                                loadWithOverviewMode = true
                                                // Clean Chrome Mobile User-Agent without WebView identifiers to ensure Google Sign-In passes
                                                userAgentString = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
                                            }

                                            webViewClient = object : WebViewClient() {
                                                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                                    super.onPageStarted(view, url, favicon)
                                                    loading = true
                                                    canGoBack = view?.canGoBack() == true
                                                    url?.let { android.net.Uri.parse(it).host }
                                                        ?.takeIf { it.isNotBlank() }
                                                        ?.let { currentHost = it }
                                                }

                                                override fun onPageFinished(view: WebView?, url: String?) {
                                                    super.onPageFinished(view, url)
                                                    loading = false
                                                    canGoBack = view?.canGoBack() == true
                                                    val host = url?.let { android.net.Uri.parse(it).host }.orEmpty()
                                                    if (host.isNotBlank()) currentHost = host
                                                    val cookies = CookieManager.getInstance().getCookie("https://www.youtube.com") ?: ""
                                                    val isYouTube = host == "youtube.com" || host.endsWith(".youtube.com")
                                                    val hasAuth = cookies.contains("SAPISID=") || cookies.contains("__Secure-3PAPISID=") || cookies.contains("LOGIN_INFO=")

                                                    if (!completed && isYouTube && hasAuth) {
                                                        completed = true
                                                        coroutineScope.launch(Dispatchers.IO) {
                                                            YouTubeAuth.saveAuth(ctx, cookies)
                                                            withContext(Dispatchers.Main) {
                                                                Toast.makeText(ctx, "Signed in to YouTube", Toast.LENGTH_SHORT).show()
                                                                onDismiss()
                                                            }
                                                        }
                                                    }
                                                }

                                                override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                                                    android.util.Log.w("FlufAuth", "WebView render process gone didCrash=${detail?.didCrash()}")
                                                    if (webViewRef === view) webViewRef = null
                                                    loading = true
                                                    canGoBack = false
                                                    view?.let {
                                                        it.tag = "render_gone"
                                                        it.stopLoading()
                                                        (it.parent as? android.view.ViewGroup)?.removeView(it)
                                                        it.destroy()
                                                    }
                                                    if (!completed) webInstanceKey++
                                                    return true
                                                }
                                            }

                                            webViewRef = this
                                            loadUrl("https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fm.youtube.com%2F")
                                        }
                                    },
                                    onRelease = { webView ->
                                        if (webViewRef === webView) webViewRef = null
                                        if (webView.tag != "render_gone") {
                                            webView.stopLoading()
                                            webView.destroy()
                                        }
                                    },
                                )
                            }
                        }

                        // Preparing clean session state (while clearing cookies for Add account)
                        androidx.compose.animation.AnimatedVisibility(
                            visible = !webReady,
                            enter = fadeIn(tween(150)),
                            exit = fadeOut(tween(180)),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF101010))
                                    .padding(horizontal = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color(0xFF1B1B1B))
                                        .border(1.dp, Color(0xFF282828), RoundedCornerShape(16.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.2.dp,
                                        color = AccountInkPrimary,
                                    )
                                }
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = if (addAccount) "Preparing clean sign-in…" else "Loading Google Sign-In…",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AccountInkPrimary,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (addAccount) {
                                        "Starting an isolated session so you can add another YouTube account."
                                    } else {
                                        "Connecting securely to accounts.google.com"
                                    },
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = AccountInkSecondary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }

                        // Completing overlay (covers m.youtube.com redirect flash while saving auth)
                        androidx.compose.animation.AnimatedVisibility(
                            visible = completed,
                            enter = fadeIn(tween(160)),
                            exit = fadeOut(tween(140)),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF101010))
                                    .padding(horizontal = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(AccountInkPrimary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color(0xFF0F0F0F),
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = "Signed in to YouTube",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AccountInkPrimary,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Saving session & syncing your profile…",
                                    fontSize = 12.sp,
                                    color = AccountInkSecondary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val AccountSheetBg = Color(0xFF121212)
private val AccountModalBg = Color(0xFF141414)
private val AccountCardBg = Color(0xFF1A1A1A)
private val AccountCardBorder = Color(0xFF252525)
private val AccountTileBg = Color(0xFF242424)
private val AccountInkPrimary = Color(0xFFF1F1F1)
private val AccountInkSecondary = Color(0xFF8E8E8E)
private val AccountInkMuted = Color(0xFF6D6D6D)
private val AccountDanger = Color(0xFFFF6B6B)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubeAccountDialog(
    onDismiss: () -> Unit,
    onLogout: () -> Unit,
    onAddAccount: () -> Unit
) {
    val context = LocalContext.current
    val isWideScreen = LocalConfiguration.current.screenWidthDp >= 600
    var syncEnabled by remember { mutableStateOf(PlaybackTracker.isSyncEnabled(context)) }

    LaunchedEffect(Unit) { YouTubeAuth.refreshProfile(context) }

    val onToggleSync: () -> Unit = {
        val next = !syncEnabled
        syncEnabled = next
        PlaybackTracker.setSyncEnabled(context, next)
    }

    if (isWideScreen) {
        var visible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { visible = true }
        val scale by animateFloatAsState(
            targetValue = if (visible) 1f else 0.94f,
            animationSpec = tween(200),
            label = "accountModalScale",
        )
        val alpha by animateFloatAsState(
            targetValue = if (visible) 1f else 0f,
            animationSpec = tween(180),
            label = "accountModalAlpha",
        )

        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            val modalShape = RoundedCornerShape(26.dp)
            Surface(
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 20.dp)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha
                    }
                    .border(1.dp, Color(0xFF292929), modalShape),
                shape = modalShape,
                color = AccountModalBg,
                tonalElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "ACCOUNT",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                            color = Color(0xFF7A7A7A),
                        )
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1F1F1F))
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color(0xFFBDBDBD),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    AccountPanelContent(
                        surfaceColor = AccountModalBg,
                        syncEnabled = syncEnabled,
                        onToggleSync = onToggleSync,
                        onAddAccount = onAddAccount,
                        onLogout = onLogout,
                        onDismiss = onDismiss,
                    )
                }
            }
        }
    } else {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = AccountSheetBg,
            contentColor = AccountInkPrimary,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 6.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF383838)),
                )
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 18.dp),
            ) {
                AccountPanelContent(
                    surfaceColor = AccountSheetBg,
                    syncEnabled = syncEnabled,
                    onToggleSync = onToggleSync,
                    onAddAccount = onAddAccount,
                    onLogout = onLogout,
                    onDismiss = onDismiss,
                )
            }
        }
    }
}

@Composable
private fun AccountPanelContent(
    surfaceColor: Color,
    syncEnabled: Boolean,
    onToggleSync: () -> Unit,
    onAddAccount: () -> Unit,
    onLogout: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val profile = YouTubeAuth.profile
    val signedIn = YouTubeAuth.isLoggedIn
    val savedAccounts = YouTubeAuth.savedAccounts
    val profileKey = Triple(YouTubeAuth.sessionScopeId, signedIn, profile)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Centered Hero Profile
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedContent(
                targetState = profileKey,
                transitionSpec = {
                    (fadeIn(tween(220)) + scaleIn(initialScale = 0.9f, animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f))) togetherWith
                        fadeOut(tween(140))
                },
                label = "accountHeroAvatar",
            ) { (_, isSigned, currentProfile) ->
                Box(contentAlignment = Alignment.Center) {
                    AccountAvatar(
                        avatarUrl = if (isSigned) currentProfile.avatarUrl else null,
                        name = if (isSigned) currentProfile.name else "",
                        size = 58.dp,
                    )
                    if (isSigned) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(AccountInkPrimary)
                                .border(2.dp, surfaceColor, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color(0xFF0F0F0F),
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            AnimatedContent(
                targetState = profileKey,
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 4 }) togetherWith fadeOut(tween(120))
                },
                label = "accountHeroText",
            ) { (_, isSigned, currentProfile) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = currentProfile.name.ifBlank { if (isSigned) "YouTube user" else "Not signed in" },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AccountInkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    val subtitle = when {
                        !isSigned -> "Sign in to access your YouTube library"
                        currentProfile.emailOrHandle.isNotBlank() -> currentProfile.emailOrHandle
                        else -> ""
                    }
                    if (subtitle.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            fontSize = 12.sp,
                            color = AccountInkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            if (signedIn) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xFF1D1D1D))
                        .border(1.dp, Color(0xFF282828), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (YouTubeAuth.profileLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(11.dp),
                            strokeWidth = 1.6.dp,
                            color = AccountInkPrimary,
                        )
                        Text(
                            text = if (profile.name.isBlank() && profile.avatarUrl.isNullOrBlank()) "Loading profile…" else "Refreshing profile…",
                            fontSize = 11.sp,
                            color = Color(0xFFA0A0A0),
                        )
                    } else {
                        Text(
                            text = "Signed in on this device",
                            fontSize = 11.sp,
                            color = Color(0xFF9E9E9E),
                        )
                    }
                }
            }
        }

        // Expandable Profile Error Banner
        AnimatedVisibility(
            visible = YouTubeAuth.profileError != null,
            enter = expandVertically(tween(200)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(160)) + fadeOut(tween(140)),
        ) {
            YouTubeAuth.profileError?.let { message ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF2A1919))
                        .border(1.dp, Color(0xFF442525), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = message,
                        modifier = Modifier.weight(1f),
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        color = Color(0xFFF5B8B8),
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF3D2323))
                            .clickable(enabled = !YouTubeAuth.profileLoading) {
                                YouTubeAuth.refreshProfile(context)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Try again",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AccountInkPrimary,
                        )
                    }
                }
            }
        }

        // Horizontal Accounts Quick-Switch Card
        val cardShape = RoundedCornerShape(18.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(AccountCardBg)
                .border(1.dp, AccountCardBorder, cardShape)
                .padding(top = 12.dp, bottom = 12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "ACCOUNTS",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.7.sp,
                        color = Color(0xFF7C7C7C),
                    )
                    if (savedAccounts.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF262626))
                                .padding(horizontal = 7.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = savedAccounts.size.toString(),
                                fontSize = 10.5.sp,
                                color = Color(0xFFB5B5B5),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xFF262626))
                        .border(1.dp, Color(0xFF333333), CircleShape)
                        .clickable {
                            if (YouTubeAuth.prepareAddAccount(context)) onAddAccount()
                            else Toast.makeText(context, "Couldn't securely save the current account", Toast.LENGTH_LONG).show()
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = AccountInkPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Add",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = AccountInkPrimary,
                    )
                }
            }

            if (savedAccounts.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                val stripState = rememberLazyListState()
                val showRightFade by remember { derivedStateOf { stripState.canScrollForward } }

                Box(modifier = Modifier.fillMaxWidth()) {
                    LazyRow(
                        state = stripState,
                        contentPadding = PaddingValues(start = 14.dp, end = 24.dp, top = 4.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(savedAccounts, key = { it.id }) { account ->
                            val isCurrent = account.id == YouTubeAuth.sessionScopeId && signedIn
                            AccountStripChip(
                                account = account,
                                isCurrent = isCurrent,
                                onClick = {
                                    if (!isCurrent) {
                                        if (YouTubeAuth.switchAccount(context, account.id)) onDismiss()
                                        else Toast.makeText(context, "Couldn't switch account", Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                        }
                    }

                    if (showRightFade) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .width(28.dp)
                                .height(76.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(Color.Transparent, AccountCardBg),
                                    ),
                                ),
                        )
                    }
                }
            }

            if (YouTubeAuth.accountStorageError) {
                Text(
                    text = "Saved accounts are unavailable on this device.",
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp),
                    color = Color(0xFFF5B8B8),
                    fontSize = 11.5.sp,
                )
            }
        }

        // Combined Sync Watch Time & Sign Out Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(AccountCardBg)
                .border(1.dp, AccountCardBorder, cardShape),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleSync)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(AccountTileBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudDone,
                        contentDescription = null,
                        tint = Color(0xFFDCDCDC),
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sync watch time",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = AccountInkPrimary,
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = "Send playback pings for recommendations",
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = AccountInkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(10.dp))
                AccountMinimalSwitch(checked = syncEnabled)
            }

            if (signedIn) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 60.dp, end = 14.dp),
                    thickness = 0.75.dp,
                    color = AccountCardBorder,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onLogout)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF2A1A1A)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = null,
                            tint = AccountDanger,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Sign out",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = AccountDanger,
                    )
                }
            }
        }

        if (signedIn) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = AccountInkMuted,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Membership access depends on your YouTube account.",
                    fontSize = 11.sp,
                    color = AccountInkMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun AccountStripChip(
    account: SavedAccount,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val ringScale by animateFloatAsState(
        targetValue = if (isCurrent) 1.05f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "accountChipScale",
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (isCurrent) 1f else 0.68f,
        animationSpec = tween(180),
        label = "accountChipAlpha",
    )
    val shortLabel = remember(account.profile.name, account.profile.emailOrHandle) {
        account.profile.name
            .trim()
            .substringBefore(' ')
            .ifBlank { account.profile.emailOrHandle.trim().removePrefix("@") }
            .ifBlank { "Account" }
    }

    Column(
        modifier = Modifier
            .width(62.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .graphicsLayer {
                    scaleX = ringScale
                    scaleY = ringScale
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .then(
                        if (isCurrent) {
                            Modifier
                                .border(2.dp, AccountInkPrimary, CircleShape)
                                .padding(3.dp)
                        } else {
                            Modifier.padding(2.dp)
                        },
                    )
                    .alpha(contentAlpha),
                contentAlignment = Alignment.Center,
            ) {
                AccountAvatar(
                    avatarUrl = account.profile.avatarUrl,
                    name = account.profile.name.ifBlank { account.profile.emailOrHandle },
                    size = 42.dp,
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isCurrent,
                modifier = Modifier.align(Alignment.BottomEnd),
                enter = scaleIn(spring(dampingRatio = 0.55f, stiffness = 480f)) + fadeIn(tween(150)),
                exit = scaleOut(tween(120)) + fadeOut(tween(120)),
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(AccountInkPrimary)
                        .border(1.5.dp, AccountCardBg, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Current account",
                        tint = Color(0xFF0F0F0F),
                        modifier = Modifier.size(10.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(5.dp))

        Text(
            text = shortLabel,
            fontSize = 11.sp,
            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isCurrent) AccountInkPrimary else Color(0xFF9A9A9A),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun AccountAvatar(
    avatarUrl: String?,
    name: String,
    size: Dp,
) {
    val initials = remember(name) { accountInitials(name) }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFF2E2E2E))
            .border(1.dp, Color(0x1AFFFFFF), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else if (initials.isNotEmpty()) {
            Text(
                text = initials,
                fontSize = (size.value * 0.34f).sp,
                fontWeight = FontWeight.SemiBold,
                color = AccountInkPrimary,
                maxLines = 1,
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.Person,
                contentDescription = null,
                tint = AccountInkSecondary,
                modifier = Modifier.size(size * 0.52f),
            )
        }
    }
}

@Composable
private fun AccountMinimalSwitch(checked: Boolean) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 18.dp else 2.dp,
        animationSpec = tween(160),
        label = "accountSwitchThumb",
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) AccountInkPrimary else Color(0xFF383838),
        animationSpec = tween(160),
        label = "accountSwitchTrack",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) Color(0xFF0F0F0F) else Color(0xFFB5B5B5),
        animationSpec = tween(160),
        label = "accountSwitchThumbColor",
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

private fun accountInitials(name: String): String {
    val parts = name.trim().removePrefix("@").split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> ""
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}
