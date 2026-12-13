package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

/**
 * Renders an Adsterra Banner inside a WebView and stays collapsed (0.dp) until
 * the ad network actually injects visible creative elements, preventing blank voids.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AdsterraAdBanner(
    adKey: String,
    adDomain: String = "www.highperformanceformat.com",
    width: Int = 320,
    height: Int = 50,
    topPaddingWhenVisible: Dp = 16.dp,
    modifier: Modifier = Modifier
) {
    val cleanKey = adKey.trim()
    if (
        cleanKey.isBlank() ||
        cleanKey == "YOUR_ADSTERRA_KEY_HERE" ||
        cleanKey.contains("YOUR_", ignoreCase = true) ||
        cleanKey.length < 8
    ) {
        return
    }

    val finalDomain = if (adDomain.isBlank()) "www.highperformanceformat.com" else adDomain.trim()
    val safeWidth = if (width in 50..1000) width else 300
    val safeHeight = if (height in 20..1000) height else 250

    var hasRenderedAd by remember(cleanKey, finalDomain) { mutableStateOf(false) }
    var adFailed by remember(cleanKey, finalDomain) { mutableStateOf(false) }
    var webViewRef by remember(cleanKey, finalDomain) { mutableStateOf<WebView?>(null) }

    // Probe briefly for async injected ad creative; collapse completely if nothing loads
    LaunchedEffect(cleanKey, finalDomain, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        val probeJs = """
            (function() {
                var c = document.getElementById('ad-container');
                if (!c) return '0';
                var nodes = c.querySelectorAll('iframe, img, ins, object, embed, canvas, a');
                var h = c.getBoundingClientRect ? c.getBoundingClientRect().height : 0;
                return (nodes.length > 0 && h > 10) ? '1' : '0';
            })();
        """.trimIndent()

        for (step in 0..4) {
            if (hasRenderedAd || adFailed) break
            delay(if (step == 0) 600L else 900L)
            wv.evaluateJavascript(probeJs) { result ->
                if (result?.contains("1") == true) {
                    hasRenderedAd = true
                }
            }
        }
        if (!hasRenderedAd) {
            adFailed = true
        }
    }

    if (adFailed && !hasRenderedAd) {
        return
    }

    val htmlPayload = remember(cleanKey, finalDomain, safeWidth, safeHeight) {
        """
        <!DOCTYPE html>
        <html>
        <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
            <style>
                body, html {
                    margin: 0;
                    padding: 0;
                    width: 100%;
                    height: 100%;
                    display: flex;
                    justify-content: center;
                    align-items: center;
                    background-color: transparent;
                    overflow: hidden;
                }
            </style>
        </head>
        <body>
            <div id="ad-container">
                <script type="text/javascript">
                    atOptions = {
                        'key' : '$cleanKey',
                        'format' : 'iframe',
                        'height' : $safeHeight,
                        'width' : $safeWidth,
                        'params' : {}
                    };
                </script>
                <script type="text/javascript" src="https://$finalDomain/$cleanKey/invoke.js"></script>
            </div>
        </body>
        </html>
        """.trimIndent()
    }

    val animatedHeight by animateDpAsState(
        targetValue = if (hasRenderedAd) safeHeight.dp else 1.dp,
        animationSpec = tween(durationMillis = 250),
        label = "ad_banner_height"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = if (hasRenderedAd) topPaddingWhenVisible else 0.dp)
            .height(animatedHeight)
            .alpha(if (hasRenderedAd) 1f else 0f),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    webViewRef = this
                    setBackgroundColor(0)

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        allowFileAccess = false
                        allowContentAccess = false
                        setSupportMultipleWindows(false)
                        javaScriptCanOpenWindowsAutomatically = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    }

                    webViewClient = object : WebViewClient() {
                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?
                        ) {
                            super.onReceivedError(view, request, error)
                            val reqUrl = request?.url?.toString().orEmpty()
                            if (request?.isForMainFrame == true || reqUrl.contains("invoke.js")) {
                                adFailed = true
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            errorResponse: WebResourceResponse?
                        ) {
                            super.onReceivedHttpError(view, request, errorResponse)
                            val reqUrl = request?.url?.toString().orEmpty()
                            if (reqUrl.contains("invoke.js")) {
                                adFailed = true
                            }
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val targetUrl = request?.url?.toString()
                            targetUrl?.let {
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(it)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }
                            }
                            return true
                        }
                    }

                    loadDataWithBaseURL("https://$finalDomain", htmlPayload, "text/html", "UTF-8", null)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(safeHeight.dp)
        )
    }
}
