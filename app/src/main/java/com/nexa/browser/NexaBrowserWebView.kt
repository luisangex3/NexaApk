package com.nexa.browser

import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

internal data class NexaWebViewCallbacks(
    val onPageStarted: (WebView, String) -> Unit,
    val onPageFinished: (WebView, String) -> Unit,
    val onMediaUrl: (WebView, String) -> Unit,
    val onMainFrameDownload: (WebView, String) -> Boolean,
    val onDownload: (WebView, String, String?, String?, String?) -> Unit
)

internal fun isNexaMultiProfileSupported(): Boolean =
    runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }.getOrDefault(false)

/**
 * Creates each tab with its own WebView. When profileName is supplied, WebViewCompat
 * assigns an isolated cookie/storage/cache profile before any WebView operation.
 */
internal fun createNexaWebView(
    context: Context,
    profileName: String?,
    dataSaver: Boolean,
    callbacks: NexaWebViewCallbacks
): WebView {
    val view = WebView(context)
    if (!profileName.isNullOrBlank()) {
        check(isNexaMultiProfileSupported()) { "Este WebView no admite perfiles de incógnito aislados." }
        WebViewCompat.setProfile(view, profileName)
    }

    val profileCookies = if (isNexaMultiProfileSupported()) {
        runCatching { WebViewCompat.getProfile(view).cookieManager }.getOrElse { CookieManager.getInstance() }
    } else {
        CookieManager.getInstance()
    }
    profileCookies.setAcceptCookie(true)
    profileCookies.setAcceptThirdPartyCookies(view, true)

    view.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        loadsImagesAutomatically = !dataSaver
        blockNetworkImage = dataSaver
        cacheMode = if (profileName.isNullOrBlank()) {
            android.webkit.WebSettings.LOAD_DEFAULT
        } else {
            android.webkit.WebSettings.LOAD_NO_CACHE
        }
        useWideViewPort = true
        loadWithOverviewMode = true
        builtInZoomControls = true
        displayZoomControls = false
        allowFileAccess = false
        allowContentAccess = true
        javaScriptCanOpenWindowsAutomatically = false
        mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        safeBrowsingEnabled = true
        // Keep the Chromium version supplied by Android System WebView current,
        // but remove the WebView-specific markers that make some mobile sites
        // serve a reduced or incompatible page.
        userAgentString = userAgentString
            .replace("; wv", "")
            .replace("Version/4.0 ", "")
    }

    fun publishMedia(rawUrl: String?) {
        val url = rawUrl?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
            ?: return
        view.post { callbacks.onMediaUrl(view, url) }
    }

    view.webChromeClient = WebChromeClient()
    view.webViewClient = object : WebViewClient() {
        override fun onPageStarted(webView: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
            if (webView != null && !url.isNullOrBlank()) callbacks.onPageStarted(webView, url)
        }

        override fun onPageFinished(webView: WebView?, url: String?) {
            if (webView != null && !url.isNullOrBlank()) callbacks.onPageFinished(webView, url)
        }

        override fun onLoadResource(webView: WebView?, url: String?) {
            publishMedia(url)
        }

        override fun shouldInterceptRequest(
            webView: WebView?,
            request: WebResourceRequest?
        ): android.webkit.WebResourceResponse? {
            publishMedia(request?.url?.toString())
            // Observe requests only. Never replace, proxy, or bypass the page's response.
            return null
        }

        override fun shouldOverrideUrlLoading(webView: WebView?, request: WebResourceRequest?): Boolean {
            val current = webView ?: return false
            val target = request?.url?.toString() ?: return false
            return request.isForMainFrame && callbacks.onMainFrameDownload(current, target)
        }
    }

    view.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
        callbacks.onDownload(view, url, userAgent, contentDisposition, mimeType)
    }
    return view
}

internal fun profileCookieHeader(webView: WebView, url: String): String {
    val manager = if (isNexaMultiProfileSupported()) {
        runCatching { WebViewCompat.getProfile(webView).cookieManager }.getOrElse { CookieManager.getInstance() }
    } else {
        CookieManager.getInstance()
    }
    return manager.getCookie(url).orEmpty()
}
