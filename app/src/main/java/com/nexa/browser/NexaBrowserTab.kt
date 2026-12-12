package com.nexa.browser

import android.webkit.WebView

/**
 * A browser tab owns one live WebView instance. The host activity keeps these
 * instances alive while the user moves between the tabs overview and other screens.
 */
internal data class NexaBrowserTab(
    val id: String,
    val title: String,
    val url: String,
    val isIncognito: Boolean,
    val profileName: String?,
    val webView: WebView
)
