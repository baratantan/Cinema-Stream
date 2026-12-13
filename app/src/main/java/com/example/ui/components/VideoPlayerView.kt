package com.example.ui.components

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Rational
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.StreamingServer
import com.example.ui.theme.CinemaCrimson
import kotlinx.coroutines.delay
import java.io.ByteArrayInputStream
import java.util.Locale
import kotlin.math.roundToInt

val LocalIsInPipMode = compositionLocalOf { false }

fun enterCinemaPipMode(activity: Activity) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        try {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            activity.enterPictureInPictureMode(params)
        } catch (e: Exception) {
            android.util.Log.e("VideoPlayerView", "PiP failed: ${e.message}")
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VideoPlayerView(
    url: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "",
    servers: List<StreamingServer> = emptyList(),
    selectedServer: StreamingServer? = null,
    onSelectServer: ((StreamingServer) -> Unit)? = null,
    showNextEpisode: Boolean = false,
    onNextEpisode: (() -> Unit)? = null,
    isWaitingForExternalResolution: Boolean = false
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val isInPipMode = LocalIsInPipMode.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    val sanitizedUrl = remember(url) {
        if (url.contains("0.0.1.44") || url.contains("localhost") || url.contains("127.0.0.1") || url.contains("10.0.2.2") || url.contains("0.0.0.0")) {
            val tmdbIdPattern = Regex("(?:movie|tv|tmdb)[/=](\\d+)")
            val match = tmdbIdPattern.find(url)
            val tmdbId = match?.groupValues?.get(1)?.toIntOrNull() ?: 818511

            val isTv = url.contains("tv") || url.contains("season") || url.contains("episode")
            if (isTv) {
                val seasonMatch = Regex("season[=/](\\d+)").find(url)
                val episodeMatch = Regex("episode[=/](\\d+)").find(url)
                val season = seasonMatch?.groupValues?.get(1)?.toIntOrNull() ?: 1
                val episode = episodeMatch?.groupValues?.get(1)?.toIntOrNull() ?: 1
                "https://vidsrc.to/embed/tv/$tmdbId/$season/$episode"
            } else {
                "https://vidsrc.to/embed/movie/$tmdbId"
            }
        } else {
            url
        }
    }

    val youtubeVideoId = remember(sanitizedUrl) { extractYouTubeVideoId(sanitizedUrl) }
    val targetPlaybackUrl = remember(sanitizedUrl, youtubeVideoId) {
        if (youtubeVideoId != null) {
            "https://www.youtube-nocookie.com/embed/$youtubeVideoId?autoplay=1&rel=0&playsinline=1&enablejsapi=1&origin=https://localhost"
        } else {
            sanitizedUrl
        }
    }

    var isLoading by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var hasLoadError by remember(targetPlaybackUrl) { mutableStateOf(false) }
    var youtubeEmbedErrorCode by remember(targetPlaybackUrl) { mutableStateOf<Int?>(null) }
    var loadedSourceUrl by remember { mutableStateOf<String?>(null) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    var showControls by remember { mutableStateOf(true) }
    var hudInteractionTick by remember { mutableIntStateOf(0) }
    var showServerMenu by remember { mutableStateOf(false) }
    var showSleepMenu by remember { mutableStateOf(false) }
    var isScreenLocked by remember { mutableStateOf(false) }
    var showUnlockPill by remember { mutableStateOf(true) }

    // Player utility controls
    var isLandscape by remember { mutableStateOf(true) }
    var nightDimmerEnabled by remember { mutableStateOf(false) }

    // Brightness state (restored on dispose)
    val initialWindowBrightness = remember(activity) {
        activity?.window?.attributes?.screenBrightness ?: -1f
    }
    var brightnessLevel by remember {
        mutableFloatStateOf(
            if (initialWindowBrightness in 0.05f..1f) initialWindowBrightness else 0.7f
        )
    }
    var userAdjustedBrightness by remember { mutableStateOf(false) }

    // Audio volume state
    val maxVolume = remember(audioManager) {
        (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
    }
    var volumeFraction by remember {
        mutableFloatStateOf(
            ((audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 8).toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
        )
    }
    var isMuted by remember { mutableStateOf(volumeFraction <= 0.01f) }
    var preMuteVolume by remember { mutableFloatStateOf(volumeFraction.coerceAtLeast(0.4f)) }

    // Sleep timer state (in seconds)
    var sleepTimerSeconds by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(sleepTimerSeconds != null) {
        while (sleepTimerSeconds != null) {
            delay(1000)
            val current = sleepTimerSeconds ?: break
            if (current <= 1) {
                sleepTimerSeconds = null
                onClose()
                break
            } else {
                sleepTimerSeconds = current - 1
            }
        }
    }

    // Apply orientation changes
    LaunchedEffect(isLandscape) {
        activity?.requestedOrientation = if (isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    // Apply user-chosen brightness
    LaunchedEffect(brightnessLevel, userAdjustedBrightness) {
        if (userAdjustedBrightness && activity != null) {
            val lp = activity.window.attributes
            lp.screenBrightness = brightnessLevel.coerceIn(0.05f, 1f)
            activity.window.attributes = lp
        }
    }

    // Auto-hide HUD after 4.5 seconds unless menus are open
    LaunchedEffect(showControls, showServerMenu, showSleepMenu, hudInteractionTick) {
        if (showControls && !showServerMenu && !showSleepMenu) {
            delay(4500)
            showControls = false
        }
    }

    // Auto-hide unlock pill after 3 seconds when locked
    LaunchedEffect(isScreenLocked, showUnlockPill) {
        if (isScreenLocked && showUnlockPill) {
            delay(3000)
            showUnlockPill = false
        }
    }

    DisposableEffect(Unit) {
        val previousOrientation = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            activity?.requestedOrientation = previousOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            if (activity != null) {
                val lp = activity.window.attributes
                lp.screenBrightness = initialWindowBrightness
                activity.window.attributes = lp
            }
        }
    }

    BackHandler {
        if (isScreenLocked) {
            isScreenLocked = false
            showControls = true
        } else if (customView != null) {
            customViewCallback?.onCustomViewHidden()
        } else {
            onClose()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (customView != null) {
            AndroidView(
                factory = {
                    FrameLayout(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        background = android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK)
                        addView(customView)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewRef = this
                        keepScreenOn = true
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            mediaPlaybackRequiresUserGesture = false
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            setSupportMultipleWindows(false)
                            javaScriptCanOpenWindowsAutomatically = false
                            userAgentString = userAgentString.replace("; wv", "")
                        }
                        val targetWebView = this
                        runCatching {
                            CookieManager.getInstance().apply {
                                setAcceptCookie(true)
                                setAcceptThirdPartyCookies(targetWebView, true)
                            }
                        }
                        addJavascriptInterface(
                            YouTubeEmbedBridge { code ->
                                Handler(Looper.getMainLooper()).post {
                                    if (code == 100 || code == 101 || code == 150 || code == 152 || code == 153) {
                                        youtubeEmbedErrorCode = code
                                        isLoading = false
                                    }
                                }
                            },
                            "AndroidYouTubeBridge"
                        )

                        val adBlockHosts = listOf(
                            "doubleclick.net",
                            "googlesyndication.com",
                            "google-analytics.com",
                            "googletagmanager.com",
                            "adnxs.com",
                            "popads.net",
                            "popcash.net",
                            "exoclick.com",
                            "propellerads.com",
                            "adsterra.com",
                            "highperformanceformat.com",
                            "histats.com",
                            "coin-hive.com",
                            "juicyads.com",
                            "trafficjunky.net"
                        )

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                isLoading = true
                                hasLoadError = false
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                isLoading = false
                                hasLoadError = false
                                view?.evaluateJavascript(
                                    """
                                    (function() {
                                        var css = 'div[class^="ad-"], div[class$="-ad"], div[class*=" ad-"], div[id^="ad-"], div[id$="-ad"], .popunder, #popunder, ins.adsbygoogle { display: none !important; pointer-events: none !important; width: 0px !important; height: 0px !important; }';
                                        var head = document.head || document.getElementsByTagName('head')[0];
                                        if (head) {
                                            var style = document.createElement('style');
                                            style.type = 'text/css';
                                            style.appendChild(document.createTextNode(css));
                                            head.appendChild(style);
                                        }
                                        window.open = function() { return null; };
                                    })();
                                    """.trimIndent(),
                                    null
                                )
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                super.onReceivedError(view, request, error)
                                val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) error?.errorCode ?: -1 else -1
                                // Ignore aborted navigations triggered by fast redirects (-1 / ERROR_UNKNOWN)
                                if (request?.isForMainFrame == true && code != -1 && code != ERROR_UNKNOWN) {
                                    isLoading = false
                                    hasLoadError = true
                                }
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val uri = request?.url ?: return false
                                val scheme = uri.scheme?.lowercase() ?: ""
                                val destinationUrl = uri.toString()

                                if (destinationUrl == "about:blank" || scheme == "data" || scheme == "blob") {
                                    return false
                                }
                                if (scheme != "http" && scheme != "https") {
                                    return true
                                }

                                val host = uri.host?.lowercase() ?: ""
                                if (adBlockHosts.any { host == it || host.endsWith(".$it") }) {
                                    return true
                                }

                                // Intercept clicks on "Watch on YouTube" / youtube.com/watch links and launch official YouTube app
                                if ((host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be") &&
                                    !destinationUrl.contains("/embed/", ignoreCase = true)
                                ) {
                                    val clickedId = extractYouTubeVideoId(destinationUrl) ?: youtubeVideoId
                                    if (!clickedId.isNullOrBlank()) {
                                        openInYouTubeApp(context, clickedId)
                                        return true
                                    }
                                }

                                // Allow nested player iframes (e.g. youtube-nocookie, cloudnestra, cloudflare, CDN players)
                                if (request.isForMainFrame == false) {
                                    return false
                                }

                                val sourceHost = runCatching { Uri.parse(targetPlaybackUrl).host?.lowercase() }.getOrNull().orEmpty()
                                val allowedPrefixesOrDomains = listOf(
                                    "localhost",
                                    "vidsrc.", "embed.su", "autoembed.", "multiembed.", "superembed.",
                                    "2embed.", "vidlink.", "cloudnestra.", "cloudflare.", "challenges.cloudflare.com",
                                    "twitch.tv", "youtube.com", "youtu.be", "youtube-nocookie.com",
                                    "archive.org", "us.archive.org", "dailymotion.com", "dmcdn.net",
                                    "vidplay.", "filemoon.", "rabbitstream.", "megacloud.",
                                    "kinobox.", "moviesapi.", "smashystream.", "player.vimeo.com", "vimeo.com"
                                )
                                val isAllowed = (sourceHost.isNotBlank() && (host == sourceHost || host.endsWith(".$sourceHost"))) ||
                                    allowedPrefixesOrDomains.any { token ->
                                        if (token.endsWith(".")) {
                                            host.contains(token)
                                        } else {
                                            host == token || host.endsWith(".$token")
                                        }
                                    }
                                return !isAllowed
                            }

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val host = request?.url?.host?.lowercase() ?: ""
                                if (adBlockHosts.any { host == it || host.endsWith(".$it") }) {
                                    return WebResourceResponse(
                                        "text/javascript",
                                        "UTF-8",
                                        ByteArrayInputStream("".toByteArray())
                                    )
                                }
                                return super.shouldInterceptRequest(view, request)
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                super.onProgressChanged(view, newProgress)
                                loadProgress = newProgress
                                if (newProgress >= 50) {
                                    hasLoadError = false
                                }
                                if (newProgress >= 95) {
                                    isLoading = false
                                }
                            }

                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                customView = view
                                customViewCallback = callback
                            }

                            override fun onHideCustomView() {
                                customView = null
                                customViewCallback = null
                            }
                        }

                        if (!isWaitingForExternalResolution) {
                            loadedSourceUrl = targetPlaybackUrl
                            loadTargetInWebView(this, targetPlaybackUrl, youtubeVideoId)
                        }
                    }
                },
                update = { webView ->
                    if (!isWaitingForExternalResolution && loadedSourceUrl != targetPlaybackUrl) {
                        loadedSourceUrl = targetPlaybackUrl
                        isLoading = true
                        hasLoadError = false
                        youtubeEmbedErrorCode = null
                        loadTargetInWebView(webView, targetPlaybackUrl, youtubeVideoId)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Night Eye-Comfort Dimmer Filter Overlay (non-touch-blocking)
        if (nightDimmerEnabled && !isInPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF1A0E04).copy(alpha = 0.28f))
            )
        }

        // Top Edge Loading Progress Bar
        if ((isLoading || isWaitingForExternalResolution) && loadProgress in 1..99 && !isInPipMode) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                color = CinemaCrimson,
                trackColor = Color.White.copy(alpha = 0.18f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .align(Alignment.TopCenter)
            )
        }

        // Loading Indicator
        if ((isLoading || isWaitingForExternalResolution) && !hasLoadError && !isInPipMode) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.align(Alignment.Center)
            ) {
                CircularProgressIndicator(
                    color = CinemaCrimson,
                    modifier = Modifier.size(40.dp)
                )
                if (isWaitingForExternalResolution) {
                    Text(
                        text = "جاري البحث عن سيرفرات البث العربية...",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Error Recovery Overlay (Network error OR YouTube 152/150 embed restriction)
        if ((hasLoadError || youtubeEmbedErrorCode != null) && !isInPipMode) {
            val isYouTubeRestricted = youtubeEmbedErrorCode != null && youtubeVideoId != null
            Surface(
                color = Color.Black.copy(alpha = 0.90f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, CinemaCrimson.copy(alpha = 0.55f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .widthIn(max = 400.dp)
                    .testTag("player_error_overlay")
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (isYouTubeRestricted) Icons.Default.OndemandVideo else Icons.Default.CloudOff,
                        contentDescription = null,
                        tint = CinemaCrimson,
                        modifier = Modifier.size(38.dp)
                    )
                    Text(
                        text = if (isYouTubeRestricted) {
                            "القناة تمنع التضمين داخل التطبيق (رمز $youtubeEmbedErrorCode)"
                        } else {
                            "تعذر تحميل البث من هذا السيرفر"
                        },
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    if (isYouTubeRestricted) {
                        Text(
                            text = "يمكنك التبديل لسيرفر يوتيوب بديل أو المشاهدة مباشرة في تطبيق يوتيوب الرسمي.",
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (youtubeVideoId != null) {
                            Button(
                                onClick = { openInYouTubeApp(context, youtubeVideoId) },
                                colors = ButtonDefaults.buttonColors(containerColor = CinemaCrimson),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("player_error_open_youtube_button")
                            ) {
                                Icon(Icons.Default.PlayCircleFilled, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("فتح في تطبيق يوتيوب", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Button(
                                onClick = {
                                    hasLoadError = false
                                    youtubeEmbedErrorCode = null
                                    isLoading = true
                                    webViewRef?.reload()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CinemaCrimson),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("إعادة المحاولة", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (servers.size > 1 && onSelectServer != null) {
                            OutlinedButton(
                                onClick = {
                                    val idx = servers.indexOf(selectedServer)
                                    val next = servers[(idx + 1) % servers.size]
                                    hasLoadError = false
                                    youtubeEmbedErrorCode = null
                                    isLoading = true
                                    onSelectServer(next)
                                },
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("player_error_next_server_button")
                            ) {
                                Icon(Icons.Default.Dns, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("سيرفر بديل", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Screen Lock Overlay (absorbs accidental touches while watching)
        if (isScreenLocked && !isInPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        showUnlockPill = !showUnlockPill
                    }
                    .testTag("player_lock_overlay")
            ) {
                AnimatedVisibility(
                    visible = showUnlockPill,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 24.dp)
                ) {
                    Button(
                        onClick = {
                            isScreenLocked = false
                            showControls = true
                            hudInteractionTick++
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Black.copy(alpha = 0.8f),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.testTag("player_unlock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.LockOpen,
                            contentDescription = "إلغاء قفل الشاشة",
                            tint = CinemaCrimson,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("اضغط لإلغاء القفل", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Compact floating controls when HUD is hidden (includes direct YouTube App button when watching YouTube)
        AnimatedVisibility(
            visible = !showControls && !isScreenLocked && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (youtubeVideoId != null) {
                    Button(
                        onClick = { openInYouTubeApp(context, youtubeVideoId) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CinemaCrimson.copy(alpha = 0.92f),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("player_open_youtube_app_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayCircleFilled,
                            contentDescription = "فتح في تطبيق يوتيوب",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("فتح في تطبيق يوتيوب", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    if (servers.size > 1 && onSelectServer != null) {
                        FilledTonalButton(
                            onClick = {
                                val idx = servers.indexOf(selectedServer)
                                val next = servers[(idx + 1) % servers.size]
                                hasLoadError = false
                                youtubeEmbedErrorCode = null
                                isLoading = true
                                onSelectServer(next)
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.65f),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(40.dp)
                                .testTag("player_quick_next_server_button")
                        ) {
                            Icon(Icons.Default.Dns, contentDescription = "السيرفر التالي", modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("سيرفر بديل", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                sleepTimerSeconds?.let { secs ->
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = formatTimer(secs),
                            color = CinemaCrimson,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                IconButton(
                    onClick = {
                        showControls = true
                        hudInteractionTick++
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .testTag("player_show_hud_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "إظهار أدوات المشغل",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Full Cinema Top Overlay HUD (Auto-hides cleanly)
        AnimatedVisibility(
            visible = showControls && !isScreenLocked && !isInPipMode,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.88f), Color.Transparent)
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.6f), shape = CircleShape)
                            .testTag("player_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "إغلاق المشغل",
                            tint = Color.White
                        )
                    }

                    if (title.isNotBlank()) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (showNextEpisode && onNextEpisode != null) {
                        Button(
                            onClick = {
                                hudInteractionTick++
                                onNextEpisode()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CinemaCrimson),
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text("الحلقة التالية", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.Default.SkipNext, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }

                    if (servers.isNotEmpty() && onSelectServer != null) {
                        Box {
                            FilledTonalButton(
                                onClick = {
                                    showServerMenu = true
                                    hudInteractionTick++
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.16f),
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(Icons.Default.Dns, contentDescription = "تبديل السيرفر", modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = selectedServer?.name?.substringBefore(" (") ?: "السيرفر",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            DropdownMenu(
                                expanded = showServerMenu,
                                onDismissRequest = { showServerMenu = false }
                            ) {
                                servers.forEach { srv ->
                                    DropdownMenuItem(
                                        text = { Text(srv.name) },
                                        leadingIcon = {
                                            if (srv == selectedServer) {
                                                Icon(Icons.Default.Check, contentDescription = null, tint = CinemaCrimson)
                                            }
                                        },
                                        onClick = {
                                            onSelectServer(srv)
                                            showServerMenu = false
                                            hudInteractionTick++
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Screen Lock button
                    IconButton(
                        onClick = {
                            isScreenLocked = true
                            showControls = false
                            showUnlockPill = true
                        },
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.6f), shape = CircleShape)
                            .testTag("player_lock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "قفل شاشة المشغل",
                            tint = Color.White
                        )
                    }

                    // Picture-in-Picture button (Android 8.0+)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                        IconButton(
                            onClick = {
                                showControls = false
                                enterCinemaPipMode(activity)
                            },
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.6f), shape = CircleShape)
                                .testTag("player_pip_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PictureInPictureAlt,
                                contentDescription = "صورة داخل صورة",
                                tint = Color.White
                            )
                        }
                    }

                    // Hide HUD button
                    IconButton(
                        onClick = { showControls = false },
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.6f), shape = CircleShape)
                            .testTag("player_hide_hud_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.VisibilityOff,
                            contentDescription = "إخفاء الأدوات",
                            tint = Color.White
                        )
                    }
                }
            }
        }

        // Bottom Utility Control Bar (Brightness, Volume, Sleep Timer, Rotation, Eye Comfort, Browser, Reload)
        AnimatedVisibility(
            visible = showControls && !isScreenLocked && !isInPipMode,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f))
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Brightness & Volume Sliders Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Brightness Slider
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Brightness6,
                            contentDescription = "السطوع",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Slider(
                            value = brightnessLevel,
                            onValueChange = { value ->
                                userAdjustedBrightness = true
                                brightnessLevel = value
                                hudInteractionTick++
                            },
                            valueRange = 0.05f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = CinemaCrimson,
                                activeTrackColor = CinemaCrimson,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp)
                                .padding(horizontal = 4.dp)
                                .testTag("player_brightness_slider")
                        )
                        Text(
                            text = "${(brightnessLevel * 100).roundToInt()}%",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Volume Slider + Mute Toggle
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = {
                                hudInteractionTick++
                                if (isMuted) {
                                    val restored = preMuteVolume.coerceAtLeast(0.3f)
                                    volumeFraction = restored
                                    isMuted = false
                                    audioManager?.setStreamVolume(
                                        AudioManager.STREAM_MUSIC,
                                        (restored * maxVolume).roundToInt(),
                                        0
                                    )
                                } else {
                                    if (volumeFraction > 0.05f) preMuteVolume = volumeFraction
                                    volumeFraction = 0f
                                    isMuted = true
                                    audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
                                }
                            },
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("player_mute_button")
                        ) {
                            Icon(
                                imageVector = if (isMuted || volumeFraction <= 0.01f) {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = "كتم أو تشغيل الصوت",
                                tint = if (isMuted) CinemaCrimson else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Slider(
                            value = volumeFraction,
                            onValueChange = { value ->
                                hudInteractionTick++
                                volumeFraction = value
                                isMuted = value <= 0.01f
                                if (value > 0.05f) preMuteVolume = value
                                audioManager?.setStreamVolume(
                                    AudioManager.STREAM_MUSIC,
                                    (value * maxVolume).roundToInt(),
                                    0
                                )
                            },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = CinemaCrimson,
                                activeTrackColor = CinemaCrimson,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp)
                                .padding(horizontal = 4.dp)
                                .testTag("player_volume_slider")
                        )
                        Text(
                            text = "${(volumeFraction * 100).roundToInt()}%",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Bottom Action Pills Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Sleep Timer Menu
                        Box {
                            FilledTonalButton(
                                onClick = {
                                    showSleepMenu = true
                                    hudInteractionTick++
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (sleepTimerSeconds != null) CinemaCrimson.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.14f),
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(18.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("player_sleep_timer_button")
                            ) {
                                Icon(Icons.Default.Bedtime, contentDescription = "مؤقت النوم", modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = sleepTimerSeconds?.let { formatTimer(it) } ?: "مؤقت النوم",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            DropdownMenu(
                                expanded = showSleepMenu,
                                onDismissRequest = { showSleepMenu = false }
                            ) {
                                listOf(
                                    null to "إيقاف المؤقت",
                                    15 to "15 دقيقة",
                                    30 to "30 دقيقة",
                                    60 to "60 دقيقة"
                                ).forEach { (mins, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        leadingIcon = {
                                            val isSelected = if (mins == null) {
                                                sleepTimerSeconds == null
                                            } else {
                                                sleepTimerSeconds != null && (sleepTimerSeconds!! + 59) / 60 in (mins - 1)..mins
                                            }
                                            if (isSelected) {
                                                Icon(Icons.Default.Check, contentDescription = null, tint = CinemaCrimson)
                                            }
                                        },
                                        onClick = {
                                            sleepTimerSeconds = mins?.times(60)
                                            showSleepMenu = false
                                            hudInteractionTick++
                                        }
                                    )
                                }
                            }
                        }

                        // Eye Comfort Dimmer Toggle
                        FilledTonalButton(
                            onClick = {
                                nightDimmerEnabled = !nightDimmerEnabled
                                hudInteractionTick++
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (nightDimmerEnabled) CinemaCrimson.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.14f),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("player_night_dimmer_button")
                        ) {
                            Icon(Icons.Default.NightsStay, contentDescription = "فلتر الليل", modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("تعتيم", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        // Orientation Toggle
                        FilledTonalButton(
                            onClick = {
                                isLandscape = !isLandscape
                                hudInteractionTick++
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color.White.copy(alpha = 0.14f),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("player_rotate_button")
                        ) {
                            Icon(Icons.Default.ScreenRotation, contentDescription = "تدوير الشاشة", modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isLandscape) "عمودي" else "أفقي", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (youtubeVideoId != null) {
                            Button(
                                onClick = {
                                    hudInteractionTick++
                                    openInYouTubeApp(context, youtubeVideoId)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CinemaCrimson,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(18.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(36.dp)
                                    .testTag("player_hud_youtube_app_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayCircleFilled,
                                    contentDescription = "فتح في تطبيق يوتيوب",
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("فتح في تطبيق يوتيوب", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        IconButton(
                            onClick = {
                                hudInteractionTick++
                                val externalUrl = if (youtubeVideoId != null) {
                                    "https://www.youtube.com/watch?v=$youtubeVideoId"
                                } else {
                                    targetPlaybackUrl
                                }
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(externalUrl)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    android.util.Log.e("VideoPlayerView", "Failed external browser: ${e.message}")
                                }
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .background(Color.Black.copy(alpha = 0.55f), shape = CircleShape)
                                .testTag("player_external_browser_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "فتح في المتصفح",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                hudInteractionTick++
                                hasLoadError = false
                                youtubeEmbedErrorCode = null
                                isLoading = true
                                loadTargetInWebView(webViewRef ?: return@IconButton, targetPlaybackUrl, youtubeVideoId)
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .background(Color.Black.copy(alpha = 0.55f), shape = CircleShape)
                                .testTag("player_reload_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "تحديث المشغل",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private class YouTubeEmbedBridge(
    private val onEmbedError: (Int) -> Unit
) {
    @JavascriptInterface
    fun onYouTubeEmbedError(code: Int) {
        onEmbedError(code)
    }
}

private fun extractYouTubeVideoId(url: String): String? {
    val embedRegex = Regex("(?:youtube\\.com|youtube-nocookie\\.com)/embed/([A-Za-z0-9_-]{11})")
    embedRegex.find(url)?.groupValues?.getOrNull(1)?.let { return it }

    val shortRegex = Regex("youtu\\.be/([A-Za-z0-9_-]{11})")
    shortRegex.find(url)?.groupValues?.getOrNull(1)?.let { return it }

    val watchRegex = Regex("[?&]v=([A-Za-z0-9_-]{11})")
    return watchRegex.find(url)?.groupValues?.getOrNull(1)
}

private fun openInYouTubeApp(context: Context, videoId: String) {
    try {
        val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$videoId")).apply {
            setPackage("com.google.android.youtube")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(appIntent)
    } catch (_: Exception) {
        try {
            val fallbackIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/watch?v=$videoId")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallbackIntent)
        } catch (e: Exception) {
            android.util.Log.e("VideoPlayerView", "Failed to open YouTube app: ${e.message}")
        }
    }
}

private fun loadTargetInWebView(webView: WebView, targetUrl: String, youtubeVideoId: String?) {
    val lower = targetUrl.substringBefore('?').lowercase(Locale.US)
    when {
        youtubeVideoId != null -> {
            val embedSrc =
                "https://www.youtube-nocookie.com/embed/$youtubeVideoId?autoplay=1&rel=0&playsinline=1&enablejsapi=1&origin=https%3A%2F%2Flocalhost"
            val html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
                    <style>
                        html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #000; overflow: hidden; }
                        iframe { width: 100%; height: 100%; border: 0; display: block; background: #000; }
                    </style>
                </head>
                <body>
                    <iframe
                        id="ytplayer"
                        src="$embedSrc"
                        title="Cinema Stream Player"
                        referrerpolicy="strict-origin-when-cross-origin"
                        allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share"
                        allowfullscreen>
                    </iframe>
                    <script>
                        (function() {
                            var frame = document.getElementById('ytplayer');
                            function registerListener() {
                                try {
                                    frame.contentWindow.postMessage(JSON.stringify({ event: 'listening', id: 'ytplayer' }), '*');
                                } catch (e) {}
                            }
                            frame.addEventListener('load', function() {
                                registerListener();
                                setTimeout(registerListener, 400);
                            });
                            window.addEventListener('message', function(evt) {
                                try {
                                    var data = typeof evt.data === 'string' ? JSON.parse(evt.data) : evt.data;
                                    if (data && data.event === 'onError' && typeof data.info === 'number') {
                                        if (window.AndroidYouTubeBridge && window.AndroidYouTubeBridge.onYouTubeEmbedError) {
                                            window.AndroidYouTubeBridge.onYouTubeEmbedError(data.info);
                                        }
                                    }
                                } catch (e) {}
                            });
                        })();
                    </script>
                </body>
                </html>
            """.trimIndent()
            webView.loadDataWithBaseURL("https://localhost/", html, "text/html", "UTF-8", null)
        }
        lower.endsWith(".mp4") || lower.endsWith(".webm") || lower.endsWith(".m3u8") -> {
            val safeSrc = targetUrl.replace("\"", "%22").replace("'", "%27")
            val html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
                    <style>
                        html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #000; overflow: hidden; }
                        video { width: 100%; height: 100%; object-fit: contain; background: #000; }
                    </style>
                </head>
                <body>
                    <video controls autoplay playsinline preload="auto" src="$safeSrc"></video>
                </body>
                </html>
            """.trimIndent()
            webView.loadDataWithBaseURL("https://archive.org/", html, "text/html", "UTF-8", null)
        }
        else -> {
            webView.loadUrl(targetUrl)
        }
    }
}

private fun formatTimer(totalSeconds: Int): String {
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
