package com.nexa.browser

import android.Manifest
import android.app.DownloadManager
import android.content.Context
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.Image as ComposeImage
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.DecimalFormat

private val Black = Color(0xFF080611)
private val Panel = Color(0xFF171026)
private val Panel2 = Color(0xFF211638)
private val Muted = Color(0xFFA79ABF)
private val Blue = Color(0xFF8B5CF6)
private val Teal = Color(0xFFC084FC)
private val White = Color(0xFFF5F3FF)

class MainActivity : ComponentActivity() {
    private lateinit var downloadManager: DownloadManager
    private var externalUrl by mutableStateOf<String?>(null)
    private var clipboardUrl by mutableStateOf<String?>(null)
    private var lastClipboardLinkHandled: String? = null

    @androidx.media3.common.util.UnstableApi
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        downloadManager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        ResumableDownloadEngine.recoverInterrupted(this)
        externalUrl = extractHttpUrl(intent)

        setContent {
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { }
            NexaApp(
                downloadManager = downloadManager,
                initialUrl = externalUrl,
                clipboardUrl = clipboardUrl,
                onClipboardHandled = {
                    lastClipboardLinkHandled = clipboardUrl
                    clipboardUrl = null
                },
                requestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= 33 &&
                        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        val copiedLink = readClipboardHttpUrl()
        if (externalUrl.isNullOrBlank() &&
            !copiedLink.isNullOrBlank() &&
            copiedLink != lastClipboardLinkHandled
        ) {
            clipboardUrl = copiedLink
        }
    }

    private fun readClipboardHttpUrl(): String? {
        return try {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            val clip = clipboard.primaryClip ?: return null
            if (clip.itemCount <= 0) return null
            val copiedText = clip.getItemAt(0).coerceToText(this)?.toString().orEmpty()
            extractHttpUrlFromText(copiedText)
        } catch (_: Exception) {
            null
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        externalUrl = extractHttpUrl(intent)
        if (!externalUrl.isNullOrBlank()) clipboardUrl = null
    }

    private fun extractHttpUrl(intent: Intent?): String? {
        if (intent == null) return null
        val direct = intent.dataString?.trim()
        if (!direct.isNullOrBlank() && (direct.startsWith("https://", true) || direct.startsWith("http://", true))) {
            return direct
        }
        val sharedText = when (intent.action) {
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            else -> intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        }.orEmpty()
        return extractHttpUrlFromText(sharedText)
    }

    private fun extractHttpUrlFromText(text: String): String? {
        val match = Regex("https?://[^\\s<>]+", RegexOption.IGNORE_CASE).find(text)?.value
        return match?.trimEnd('.', ',', ';', ')', ']', '}', '!', '?')
    }

}

private enum class AppScreen { HOME, SEARCH, BROWSER, TABS, DOWNLOADS, AI, ANIME, BOOKMARKS, PROFILE, SETTINGS, WINDOWS }

@androidx.media3.common.util.UnstableApi
@Composable
private fun NexaApp(
    downloadManager: DownloadManager,
    initialUrl: String?,
    clipboardUrl: String?,
    onClipboardHandled: () -> Unit,
    requestNotificationPermission: () -> Unit
) {
    val context = LocalContext.current
    var showClipboardPrompt by remember { mutableStateOf(false) }
    LaunchedEffect(clipboardUrl) {
        showClipboardPrompt = !clipboardUrl.isNullOrBlank() && initialUrl.isNullOrBlank()
    }
    var screen by remember { mutableStateOf(if (initialUrl.isNullOrBlank()) AppScreen.HOME else AppScreen.BROWSER) }
    var address by remember { mutableStateOf(initialUrl.orEmpty()) }
    var homeQuery by remember { mutableStateOf("") }
    var searchInitialQuery by remember { mutableStateOf("") }
    var searchReturnScreen by remember { mutableStateOf(AppScreen.HOME) }
    var animeInitialQuery by remember { mutableStateOf("") }
    var animeReturnScreen by remember { mutableStateOf(AppScreen.HOME) }
    var aiPrompt by remember { mutableStateOf("") }
    var downloadMessage by remember { mutableStateOf("") }
    var showMessage by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var mediaCandidates by remember { mutableStateOf(emptyList<MediaCandidate>()) }
    var streamCandidates by remember { mutableStateOf(emptyList<StreamCandidate>()) }
    var browserTabs by remember { mutableStateOf(emptyList<NexaBrowserTab>()) }
    var activeTabId by remember { mutableStateOf("") }
    var incognitoProfileName by remember { mutableStateOf<String?>(null) }
    val incognitoSupported = remember { isNexaMultiProfileSupported() }
    val browserPrefs = remember { context.getSharedPreferences("nexa_browser_settings", Context.MODE_PRIVATE) }
    var dataSaver by remember { mutableStateOf(browserPrefs.getBoolean("data_saver", false)) }
    val settingsPrefs = remember { context.getSharedPreferences("nexa_settings", Context.MODE_PRIVATE) }
    var appLanguage by remember { mutableStateOf(settingsPrefs.getString("language", "es") ?: "es") }

    fun showDownloadFeedback(message: String) {
        downloadMessage = message
        showMessage = true
        refreshKey++
    }

    fun updateTab(tabId: String, url: String? = null, title: String? = null) {
        browserTabs = browserTabs.map { tab ->
            if (tab.id == tabId) tab.copy(
                url = url ?: tab.url,
                title = title ?: tab.title
            ) else tab
        }
        if (activeTabId == tabId && !url.isNullOrBlank()) address = url
    }

    fun enqueueFromBrowser(
        tab: NexaBrowserTab,
        view: WebView,
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ) {
        requestNotificationPermission()
        try {
            val cookie = if (tab.isIncognito) "" else profileCookieHeader(view, url)
            val fileName = enqueueWebDownload(
                context = context,
                manager = downloadManager,
                url = url,
                userAgent = userAgent ?: view.settings.userAgentString,
                contentDisposition = contentDisposition,
                mimeType = mimeType,
                cookie = cookie,
                referer = view.url
            )
            showDownloadFeedback("Descarga añadida: $fileName")
        } catch (e: Exception) {
            showDownloadFeedback("No se pudo iniciar: ${e.localizedMessage ?: "error"}")
        }
    }

    fun createBrowserTab(isIncognito: Boolean, targetUrl: String? = null) {
        if (isIncognito && !incognitoSupported) {
            android.widget.Toast.makeText(context, "Actualiza Android System WebView para usar incógnito aislado.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        val tabId = java.util.UUID.randomUUID().toString()
        val profileName = if (isIncognito) {
            incognitoProfileName ?: "nexa_incognito_${java.util.UUID.randomUUID().toString().replace("-", "")}".also {
                incognitoProfileName = it
            }
        } else null

        val callbacks = NexaWebViewCallbacks(
            onPageStarted = { view, url ->
                updateTab(tabId, url = url, title = view.title?.takeIf { it.isNotBlank() } ?: "Cargando…")
                if (activeTabId == tabId) {
                    mediaCandidates = emptyList()
                    streamCandidates = emptyList()
                }
            },
            onPageFinished = { view, url ->
                val title = view.title?.takeIf { it.isNotBlank() } ?: Uri.parse(url).host.orEmpty()
                updateTab(tabId, url = url, title = title)
                val tab = browserTabs.firstOrNull { it.id == tabId }
                if (tab?.isIncognito != true) {
                    BrowserLinkStore.recordVisit(context, url, title)
                    // Read only public preview metadata from the page already displayed in WebView.
                    // No cookies, page body, or browsing content are uploaded or shared.
                    val previewScript = """
                        (function() {
                          var meta = function(selector) {
                            var node = document.querySelector(selector);
                            return node ? (node.content || '').trim() : '';
                          };
                          var description = meta('meta[property="og:description"]') ||
                                            meta('meta[name="description"]');
                          var image = meta('meta[property="og:image"]') ||
                                      meta('meta[name="twitter:image"]');
                          try { image = image ? new URL(image, window.location.href).href : ''; }
                          catch (error) { image = ''; }
                          return [description, image];
                        })();
                    """.trimIndent()
                    view.evaluateJavascript(previewScript) { rawPreview ->
                        runCatching {
                            val values = JSONArray(rawPreview)
                            BrowserLinkStore.updatePreview(
                                context = context,
                                rawUrl = url,
                                description = values.optString(0),
                                rawThumbnailUrl = values.optString(1)
                            )
                        }
                    }
                }
                scanPageMedia(
                    webView = view,
                    onDetected = { detected ->
                        if (activeTabId == tabId) mediaCandidates = mergeMediaCandidates(mediaCandidates, detected)
                    },
                    onStreamsDetected = { detected ->
                        if (activeTabId == tabId) streamCandidates = mergeStreamCandidates(streamCandidates, detected)
                    }
                )
            },
            onMediaUrl = { view, url ->
                if (activeTabId == tabId) {
                    val candidate = mediaCandidateFromDirectUrl(url)
                    if (candidate != null) mediaCandidates = mergeMediaCandidates(mediaCandidates, listOf(candidate))
                    val stream = StreamManifestDetector.fromUrl(
                        rawUrl = url,
                        baseUrl = view.url.orEmpty(),
                        source = "Recurso detectado",
                        displayName = view.title.orEmpty()
                    )
                    if (stream != null) streamCandidates = mergeStreamCandidates(streamCandidates, listOf(stream))
                }
            },
            onMainFrameDownload = { view, url ->
                if (isLikelyDownloadUrl(url)) {
                    val tab = browserTabs.firstOrNull { it.id == tabId }
                    if (tab != null) enqueueFromBrowser(tab, view, url, view.settings.userAgentString, null, null)
                    true
                } else false
            },
            onDownload = { view, url, userAgent, contentDisposition, mimeType ->
                val tab = browserTabs.firstOrNull { it.id == tabId }
                if (tab != null) enqueueFromBrowser(tab, view, url, userAgent, contentDisposition, mimeType)
            }
        )
        val view = runCatching {
            createNexaWebView(context, profileName, dataSaver, callbacks)
        }.getOrElse { error ->
            android.widget.Toast.makeText(context, error.localizedMessage ?: "No se pudo crear la pestaña.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        val tab = NexaBrowserTab(
            id = tabId,
            title = if (isIncognito) "Nueva pestaña privada" else "Nueva página",
            url = targetUrl.orEmpty(),
            isIncognito = isIncognito,
            profileName = profileName,
            webView = view
        )
        browserTabs = browserTabs + tab
        activeTabId = tabId
        address = targetUrl?.takeIf { it != "about:blank" }.orEmpty()
        mediaCandidates = emptyList()
        streamCandidates = emptyList()
        if (!targetUrl.isNullOrBlank() && targetUrl != "about:blank") view.loadUrl(targetUrl)
    }

    fun destroyBrowserTab(tab: NexaBrowserTab) {
        runCatching {
            tab.webView.stopLoading()
            (tab.webView.parent as? android.view.ViewGroup)?.removeView(tab.webView)
            tab.webView.removeAllViews()
            tab.webView.destroy()
        }
    }

    fun closeBrowserTab(tabId: String) {
        val closing = browserTabs.firstOrNull { it.id == tabId } ?: return
        if (screen == AppScreen.BROWSER && activeTabId == tabId) screen = AppScreen.TABS
        destroyBrowserTab(closing)
        browserTabs = browserTabs.filterNot { it.id == tabId }
        if (activeTabId == tabId) {
            activeTabId = browserTabs.firstOrNull()?.id.orEmpty()
            address = browserTabs.firstOrNull { it.id == activeTabId }?.url.orEmpty()
        }
        if (closing.isIncognito && browserTabs.none { it.profileName == closing.profileName } && !closing.profileName.isNullOrBlank()) {
            runCatching { androidx.webkit.ProfileStore.getInstance().deleteProfile(closing.profileName) }
            incognitoProfileName = null
        }
        if (browserTabs.isEmpty()) createBrowserTab(false)
        mediaCandidates = emptyList()
    }

    fun closeBrowserTabGroup(incognito: Boolean) {
        val closing = browserTabs.filter { it.isIncognito == incognito }
        closing.forEach(::destroyBrowserTab)
        browserTabs = browserTabs.filterNot { it.isIncognito == incognito }
        if (closing.any { it.id == activeTabId }) {
            activeTabId = browserTabs.firstOrNull()?.id.orEmpty()
            address = browserTabs.firstOrNull { it.id == activeTabId }?.url.orEmpty()
        }
        if (incognito && closing.isNotEmpty()) {
            closing.firstOrNull()?.profileName?.let { profile ->
                runCatching { androidx.webkit.ProfileStore.getInstance().deleteProfile(profile) }
            }
            incognitoProfileName = null
        }
        if (browserTabs.isEmpty()) createBrowserTab(false)
        mediaCandidates = emptyList()
    }

    val activeTab = browserTabs.firstOrNull { it.id == activeTabId }
    val webView = activeTab?.webView
    val latestBrowserTabs by rememberUpdatedState(browserTabs)

    fun navigateInActiveTab(target: String) {
        address = target
        val activeView = browserTabs.firstOrNull { it.id == activeTabId }?.webView
        if (activeView != null) {
            activeView.loadUrl(target)
        } else {
            createBrowserTab(false, target)
        }
        screen = AppScreen.BROWSER
    }

    LaunchedEffect(Unit) {
        if (browserTabs.isEmpty()) createBrowserTab(false, initialUrl ?: "about:blank")
    }

    LaunchedEffect(initialUrl) {
        val sharedUrl = initialUrl?.trim()?.takeIf {
            it.startsWith("https://", true) || it.startsWith("http://", true)
        }
        if (!sharedUrl.isNullOrBlank()) {
            val current = browserTabs.firstOrNull { it.id == activeTabId }
            if (current == null || current.url.isBlank() || current.url == "about:blank") {
                if (current != null) current.webView.loadUrl(sharedUrl) else createBrowserTab(false, sharedUrl)
            } else {
                createBrowserTab(false, sharedUrl)
            }
            screen = AppScreen.BROWSER
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            latestBrowserTabs.forEach(::destroyBrowserTab)
            latestBrowserTabs.mapNotNull { it.profileName }.distinct().forEach { name ->
                runCatching { androidx.webkit.ProfileStore.getInstance().deleteProfile(name) }
            }
        }
    }

    BackHandler(enabled = screen != AppScreen.HOME) {
        when (screen) {
            AppScreen.BROWSER -> if (webView?.canGoBack() == true) webView?.goBack() else screen = AppScreen.HOME
            AppScreen.TABS -> screen = AppScreen.BROWSER
            else -> screen = AppScreen.HOME
        }
    }

    LaunchedEffect(dataSaver) {
        browserTabs.forEach { tab ->
            tab.webView.settings.loadsImagesAutomatically = !dataSaver
            tab.webView.settings.blockNetworkImage = dataSaver
        }
        browserPrefs.edit().putBoolean("data_saver", dataSaver).apply()
    }

    MaterialTheme(
        colorScheme = androidx.compose.material3.darkColorScheme(
            primary = Color(0xFF8B5CF6),
            secondary = Color(0xFFA855F7),
            tertiary = Color(0xFFC084FC),
            background = Black,
            surface = Panel,
            onPrimary = White,
            onSecondary = White,
            onBackground = White,
            onSurface = White
        )
    ) {
        Scaffold(
            containerColor = Black,
            bottomBar = {
                if (screen in setOf(AppScreen.HOME, AppScreen.SEARCH, AppScreen.ANIME, AppScreen.DOWNLOADS, AppScreen.AI)) {
                    NexaBottomBar(screen = screen, language = appLanguage, onNavigate = { destination ->
                        when (destination) {
                            AppScreen.ANIME -> {
                                animeInitialQuery = ""
                                animeReturnScreen = AppScreen.HOME
                            }
                            AppScreen.SEARCH -> searchReturnScreen = AppScreen.HOME
                            else -> Unit
                        }
                        screen = destination
                    })
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                AnimatedContent(
                    targetState = screen,
                    transitionSpec = {
                        if (initialState == AppScreen.BROWSER || targetState == AppScreen.BROWSER) {
                            fadeIn(animationSpec = tween(110)) togetherWith fadeOut(animationSpec = tween(90))
                        } else {
                            (fadeIn(animationSpec = tween(190)) +
                                slideInHorizontally(
                                    animationSpec = tween(190),
                                    initialOffsetX = { width -> width / 32 }
                                )
                            ) togetherWith
                            (fadeOut(animationSpec = tween(140)) +
                                slideOutHorizontally(
                                    animationSpec = tween(140),
                                    targetOffsetX = { width -> -width / 40 }
                                )
                            )
                        }
                    },
                    label = "Nexa screen transition"
                ) { targetScreen ->
                    when (targetScreen) {
                    AppScreen.HOME -> NexaSeekeeHomeScreen(
                        recentSearches = SearchHistoryStore.history(context).take(5),
                        onSearch = { term ->
                            homeQuery = term
                            if (!looksLikeUrl(term)) SearchHistoryStore.record(context, term)
                            searchInitialQuery = term
                            searchReturnScreen = AppScreen.HOME
                            screen = AppScreen.SEARCH
                        },
                        onOpenBrowser = { screen = AppScreen.BROWSER },
                        onOpenAnime = {
                            animeInitialQuery = ""
                            animeReturnScreen = AppScreen.HOME
                            screen = AppScreen.ANIME
                        },
                        onOpenDownloads = { screen = AppScreen.DOWNLOADS },
                        onOpenAi = { screen = AppScreen.AI },
                        onOpenProfile = { screen = AppScreen.PROFILE }
                    )
                    AppScreen.SEARCH -> DramasFreeSearchScreen(
                        initialQuery = searchInitialQuery,
                        onSearch = { term ->
                            searchInitialQuery = term
                            if (!looksLikeUrl(term)) SearchHistoryStore.record(context, term)
                        },
                        onOpenEpisode = { target ->
                            navigateInActiveTab(target)
                            screen = AppScreen.BROWSER
                        },
                        onOpenSource = { target ->
                            navigateInActiveTab(target)
                            screen = AppScreen.BROWSER
                        }
                    )
                    AppScreen.TABS -> BrowserTabsScreen(
                        tabs = browserTabs.map { tab ->
                            NexaBrowserTabInfo(
                                id = tab.id,
                                title = tab.title,
                                url = tab.url,
                                host = runCatching { Uri.parse(tab.url).host.orEmpty().removePrefix("www.") }.getOrDefault(""),
                                isIncognito = tab.isIncognito,
                                isActive = tab.id == activeTabId
                            )
                        },
                        incognitoSelected = browserTabs.firstOrNull { it.id == activeTabId }?.isIncognito ?: false,
                        incognitoSupported = incognitoSupported,
                        onBack = { screen = AppScreen.BROWSER },
                        onSelectMode = { privateMode ->
                            val existing = browserTabs.firstOrNull { it.isIncognito == privateMode }
                            if (existing != null) {
                                activeTabId = existing.id
                                address = existing.url
                                mediaCandidates = emptyList()
                                streamCandidates = emptyList()
                            } else {
                                createBrowserTab(privateMode)
                            }
                        },
                        onNewTab = { privateMode -> createBrowserTab(privateMode); screen = AppScreen.BROWSER },
                        onSelectTab = { id ->
                            activeTabId = id
                            address = browserTabs.firstOrNull { it.id == id }?.url.orEmpty()
                            mediaCandidates = emptyList()
                            streamCandidates = emptyList()
                            screen = AppScreen.BROWSER
                        },
                        onCloseTab = { id -> closeBrowserTab(id) },
                        onCloseAll = { privateMode -> closeBrowserTabGroup(privateMode) }
                    )
                    AppScreen.BROWSER -> if (webView != null && activeTab != null) BrowserScreen(
                        webView = webView,
                        address = address,
                        tabCount = browserTabs.size,
                        incognito = activeTab.isIncognito,
                        onOpenTabs = { screen = AppScreen.TABS },
                        onNewTab = { createBrowserTab(activeTab.isIncognito); screen = AppScreen.BROWSER },
                        onAddressChange = { address = it },
                        onLoad = { entered ->
                            val term = entered.trim()
                            if (looksLikeUrl(term)) {
                                val target = normalizeUrl(term)
                                address = target
                                webView.loadUrl(target)
                            } else if (AnimeSearchIntentParser.parse(term)?.episodeNumber != null) {
                                animeInitialQuery = term
                                animeReturnScreen = AppScreen.BROWSER
                                screen = AppScreen.ANIME
                            } else if (term.length >= 2) {
                                homeQuery = term
                                searchReturnScreen = AppScreen.BROWSER
                                searchInitialQuery = term
                                screen = AppScreen.SEARCH
                            }
                        },
                        onHome = { screen = AppScreen.HOME },
                        mediaCandidates = mediaCandidates,
                        streamCandidates = streamCandidates,
                        onMediaDetected = { mediaCandidates = mergeMediaCandidates(mediaCandidates, it) },
                        onStreamDetected = { streamCandidates = mergeStreamCandidates(streamCandidates, it) },
                        onBookmark = { url, title ->
                            BrowserLinkStore.addBookmark(context, url, title)
                            downloadMessage = "Página guardada en marcadores."
                            showMessage = true
                        },
                        onDownloadMedia = { candidate ->
                            requestNotificationPermission()
                            try {
                                val cookie = if (activeTab.isIncognito) "" else profileCookieHeader(webView, candidate.url)
                                val suggestedName = buildPageMediaFileName(webView.title.orEmpty(), candidate)
                                val fileName = ResumableDownloadEngine.enqueue(
                                    context = context,
                                    url = candidate.url,
                                    suggestedFileName = suggestedName,
                                    mimeType = candidate.mimeType,
                                    description = webView.title?.ifBlank { "Descarga del navegador" } ?: "Descarga del navegador",
                                    userAgent = webView.settings.userAgentString.orEmpty(),
                                    referer = webView.url.orEmpty(),
                                    cookie = cookie,
                                    thumbnailUrl = candidate.thumbnailUrl
                                )
                                downloadMessage = "Descarga añadida a la cola: $fileName"
                                showMessage = true
                                refreshKey++
                                screen = AppScreen.DOWNLOADS
                            } catch (e: Exception) {
                                downloadMessage = "No se pudo iniciar: ${e.localizedMessage ?: "error"}"
                                showMessage = true
                            }
                        },
                        onDownloadStream = { candidate ->
                            requestNotificationPermission()
                            NexaMedia3DownloadEngine.enqueue(
                                context = context,
                                candidate = candidate,
                                pageUrl = webView.url.orEmpty(),
                                userAgent = webView.settings.userAgentString.orEmpty()
                            ) { result ->
                                (context as? android.app.Activity)?.runOnUiThread {
                                    result.onSuccess {
                                        downloadMessage = "Descarga offline añadida: ${candidate.displayName}"
                                        showMessage = true
                                        refreshKey++
                                        screen = AppScreen.DOWNLOADS
                                    }.onFailure { error ->
                                        downloadMessage = error.localizedMessage ?: "No se pudo preparar el streaming."
                                        showMessage = true
                                    }
                                }
                            }
                        }
                    ) else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Blue)
                    }
                    AppScreen.DOWNLOADS -> DownloadsScreen(
                        downloadManager = downloadManager,
                        refreshKey = refreshKey,
                        onRefresh = { refreshKey++ },
                        onAddDirectDownload = { url ->
                            requestNotificationPermission()
                            enqueueDirectDownload(context, downloadManager, url) { message ->
                                downloadMessage = message
                                showMessage = true
                                refreshKey++
                            }
                        }
                    )
                    AppScreen.ANIME -> AnimeSearchScreen(
                        initialQuery = animeInitialQuery,
                        onBack = {
                            screen = animeReturnScreen
                            animeInitialQuery = ""
                        },
                        onSearchWeb = { query ->
                            searchReturnScreen = AppScreen.ANIME
                            searchInitialQuery = query
                            screen = AppScreen.SEARCH
                        },
                        onOpenUrl = { target -> navigateInActiveTab(target) },
                        onDownloadFile = { anime, file ->
                            requestNotificationPermission()
                            try {
                                val suggestedName = buildAnimeEpisodeFileName(anime.title, file)
                                val savedName = ResumableDownloadEngine.enqueue(
                                    context = context,
                                    url = file.downloadUrl,
                                    suggestedFileName = suggestedName,
                                    mimeType = file.mimeType,
                                    description = "Anime · ${anime.title}",
                                    referer = file.itemPageUrl
                                )
                                downloadMessage = "Descarga añadida a la cola: ${savedName}"
                                showMessage = true
                                refreshKey++
                            } catch (e: Exception) {
                                downloadMessage = "No se pudo iniciar: ${e.localizedMessage ?: "error"}"
                                showMessage = true
                            }
                        }
                    )
                    AppScreen.AI -> AiScreen(
                        initialPrompt = aiPrompt,
                        onOpenWebSearch = { query ->
                            searchReturnScreen = AppScreen.AI
                            searchInitialQuery = query
                            screen = AppScreen.SEARCH
                        },
                        onOpenProfile = { screen = AppScreen.PROFILE }
                    )
                    AppScreen.BOOKMARKS -> SavedLinksScreen(
                        title = "Marcadores",
                        isHistory = false,
                        onOpen = { url -> navigateInActiveTab(url) }
                    )
                    AppScreen.PROFILE -> NexaProfileDashboard(
                        history = BrowserLinkStore.history(context),
                        bookmarkCount = BrowserLinkStore.bookmarks(context).size,
                        downloadCount = ResumableDownloadEngine.list(context).size + queryDownloads(downloadManager).size,
                        tabCount = browserTabs.size,
                        onBack = { screen = AppScreen.HOME },
                        onOpenHistory = { screen = AppScreen.WINDOWS },
                        onOpenBookmarks = { screen = AppScreen.BOOKMARKS },
                        onOpenDownloads = { screen = AppScreen.DOWNLOADS },
                        onOpenRecent = { url -> navigateInActiveTab(url) },
                        onOpenSettings = { screen = AppScreen.SETTINGS },
                        onOpenTabs = { screen = AppScreen.TABS },
                        onOpenBrowser = { screen = AppScreen.BROWSER }
                    )
                    AppScreen.SETTINGS -> ProfileScreen(
                        onBack = { screen = AppScreen.PROFILE },
                        dataSaver = dataSaver,
                        onDataSaverChange = { dataSaver = it },
                        requestNotificationPermission = requestNotificationPermission,
                        language = appLanguage,
                        onLanguageChange = { selected ->
                            appLanguage = selected
                            settingsPrefs.edit().putString("language", selected).apply()
                        }
                    )
                    AppScreen.WINDOWS -> NexaHistoryScreen(
                        language = appLanguage,
                        onOpenLink = { url ->
                            navigateInActiveTab(url)
                            screen = AppScreen.BROWSER
                        },
                        onRepeatSearch = { term ->
                            searchInitialQuery = term
                            SearchHistoryStore.record(context, term)
                            searchReturnScreen = AppScreen.WINDOWS
                            screen = AppScreen.SEARCH
                        }
                    )
                    }
                }

                AnimatedVisibility(visible = showMessage, modifier = Modifier.align(Alignment.BottomCenter)) {
                    Surface(
                        color = Panel2,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(downloadMessage, color = White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { showMessage = false }) { Text("OK", color = Blue) }
                        }
                    }
                }
            }
        }

        val pendingClipboardLink = clipboardUrl
    if (showClipboardPrompt && !pendingClipboardLink.isNullOrBlank()) {
        val host = runCatching { Uri.parse(pendingClipboardLink).host }.getOrNull().orEmpty()
        AlertDialog(
            onDismissRequest = {
                showClipboardPrompt = false
                onClipboardHandled()
            },
            containerColor = Panel,
            title = { Text("¿Quieres abrir este enlace?", color = White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Encontramos un enlace web que copiaste.", color = Muted, fontSize = 13.sp)
                    Text(
                        host.ifBlank { pendingClipboardLink },
                        color = Color(0xFF8FB7FF),
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        address = pendingClipboardLink
                        navigateInActiveTab(pendingClipboardLink)
                        screen = AppScreen.BROWSER
                        showClipboardPrompt = false
                        onClipboardHandled()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Blue)
                ) { Text("Ir al enlace") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showClipboardPrompt = false
                        onClipboardHandled()
                    }
                ) { Text("Ahora no", color = Muted) }
            }
        )
    }
    }
}

@Composable
private fun SavedLinksScreen(
    title: String,
    isHistory: Boolean,
    onOpen: (String) -> Unit
) {
    val context = LocalContext.current
    var entries by remember(isHistory) {
        mutableStateOf(if (isHistory) BrowserLinkStore.history(context) else BrowserLinkStore.bookmarks(context))
    }
    var query by remember { mutableStateOf("") }
    val filtered = entries.filter { entry ->
        query.isBlank() || entry.title.contains(query, true) || entry.url.contains(query, true)
    }

    Column(Modifier.fillMaxSize().background(Black)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (isHistory) Icons.Default.History else Icons.Default.BookmarkBorder,
                contentDescription = null,
                tint = Blue,
                modifier = Modifier.size(27.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(title, color = White, fontSize = 25.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (isHistory && entries.isNotEmpty()) {
                TextButton(onClick = {
                    BrowserLinkStore.clearHistory(context)
                    entries = emptyList()
                }) { Text("Borrar", color = Color(0xFFFF9B9B)) }
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            singleLine = true,
            placeholder = { Text("Buscar páginas…", color = Muted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Muted) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = White,
                unfocusedTextColor = White,
                focusedContainerColor = Panel,
                unfocusedContainerColor = Panel,
                focusedBorderColor = Blue,
                unfocusedBorderColor = Panel2
            )
        )
        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(28.dp)) {
                    Icon(
                        if (isHistory) Icons.Default.History else Icons.Default.BookmarkBorder,
                        contentDescription = null,
                        tint = Muted,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(if (query.isBlank()) "Todavía no hay páginas" else "No hay resultados", color = White, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (isHistory) "Las páginas que visites aparecerán aquí." else "Guarda páginas desde el navegador con el icono de marcador.",
                        color = Muted,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 12.dp, bottom = 20.dp)) {
                items(filtered, key = { it.url }) { entry ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpen(entry.url) }.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(Panel2),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Cloud, contentDescription = null, tint = Color(0xFF9BBFFF))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(entry.title.ifBlank { entry.url }, color = White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(entry.url, color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${android.text.format.DateFormat.getDateFormat(context).format(java.util.Date(entry.updatedAt))} · ${android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(entry.updatedAt))}",
                                color = Color(0xFF777D8A),
                                fontSize = 9.sp
                            )
                        }
                        IconButton(onClick = {
                            if (isHistory) BrowserLinkStore.removeHistory(context, entry.url)
                            else BrowserLinkStore.removeBookmark(context, entry.url)
                            entries = entries.filterNot { it.url == entry.url }
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Quitar", tint = Muted)
                        }
                    }
                    Box(Modifier.fillMaxWidth().padding(start = 74.dp).height(1.dp).background(Color(0xFF292B32)))
                }
            }
        }
    }

}

@Composable
private fun NexaBottomBar(screen: AppScreen, language: String, onNavigate: (AppScreen) -> Unit) {
    val selected = when (screen) {
        AppScreen.SEARCH -> AppScreen.SEARCH
        AppScreen.ANIME -> AppScreen.ANIME
        AppScreen.AI -> AppScreen.AI
        AppScreen.DOWNLOADS -> AppScreen.DOWNLOADS
        else -> AppScreen.HOME
    }
    Surface(
        color = Color(0xFF111722),
        shape = RoundedCornerShape(26.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF252F40)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, bottom = 10.dp, top = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomItem(Icons.Default.Home, localizedNexaText(language, "home"), selected == AppScreen.HOME) { onNavigate(AppScreen.HOME) }
            BottomItem(Icons.Default.Search, localizedNexaText(language, "search"), selected == AppScreen.SEARCH) { onNavigate(AppScreen.SEARCH) }
            BottomItem(Icons.Default.Movie, localizedNexaText(language, "anime"), selected == AppScreen.ANIME) { onNavigate(AppScreen.ANIME) }
            BottomItem(Icons.Default.Download, localizedNexaText(language, "downloads"), selected == AppScreen.DOWNLOADS) { onNavigate(AppScreen.DOWNLOADS) }
            BottomItem(Icons.Default.AutoAwesome, localizedNexaText(language, "ai"), selected == AppScreen.AI) { onNavigate(AppScreen.AI) }
        }
    }
}

@Composable
private fun BottomItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val tint by animateColorAsState(
        targetValue = if (active) Color(0xFF9CC2FF) else Color(0xFF8D98AA),
        animationSpec = tween(180),
        label = "bottom-$label"
    )
    Surface(
        color = if (active) Color(0xFF203653) else Color.Transparent,
        shape = RoundedCornerShape(17.dp),
        modifier = Modifier.animateContentSize().clip(RoundedCornerShape(17.dp)).clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(if (active) 22.dp else 20.dp))
            Text(label, color = tint, fontSize = 9.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
private fun HomeActionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    Surface(
        color = Color(0xFF141B27),
        shape = shape,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF273246)),
        modifier = modifier.animateContentSize().clip(shape).clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, color = White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1)
                Text(subtitle, color = Muted, fontSize = 9.sp, lineHeight = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.ArrowForward, contentDescription = null, tint = Color(0xFF77869D), modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun HomeScreen(
    language: String,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSearchCategory: (String) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenAI: () -> Unit,
    onOpenAnime: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenBrowser: () -> Unit
) {
    Column(Modifier.fillMaxSize().background(Color(0xFF080B11))) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(14.dp))
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF2466C8), Color(0xFF7C8DFF)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = White, modifier = Modifier.size(23.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("NEXA", color = White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                Text(localizedNexaText(language, "digital_space"), color = Color(0xFF929EAF), fontSize = 10.sp)
            }
            IconButton(onClick = onOpenProfile) {
                Icon(Icons.Default.Person, contentDescription = "Perfil y ajustes", tint = Color(0xFFB9C9E2), modifier = Modifier.size(23.dp))
            }
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).padding(bottom = 18.dp)
        ) {
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(animationSpec = tween(320)) + slideInVertically(animationSpec = tween(320)) { it / 18 }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(17.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 10.dp)) {
                        Text(localizedNexaText(language, "search_title"), color = White, fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 31.sp)
                        Text(localizedNexaText(language, "search_description"), color = Color(0xFF9AA6B8), fontSize = 12.sp, lineHeight = 18.sp)
                    }

                    Surface(
                        color = Color(0xFF121B2A),
                        shape = RoundedCornerShape(25.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2B3D59)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF91B9FF), modifier = Modifier.size(16.dp))
                                Text(localizedNexaText(language, "smart_search").uppercase(), color = Color(0xFF9FC3FF), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                            }
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF090F19)).padding(start = 11.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = query,
                                    onValueChange = onQueryChange,
                                    placeholder = { Text(localizedNexaText(language, "search_placeholder"), color = Color(0xFF738198), fontSize = 12.sp) },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = White,
                                        unfocusedTextColor = White,
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedBorderColor = Color.Transparent,
                                        unfocusedBorderColor = Color.Transparent,
                                        cursorColor = Color(0xFF8FB8FF)
                                    ),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { onSearch() })
                                )
                                Surface(
                                    color = Color(0xFF3478E5),
                                    shape = RoundedCornerShape(13.dp),
                                    modifier = Modifier.size(43.dp).clickable(onClick = onSearch)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.ArrowForward, contentDescription = "Buscar", tint = White)
                                    }
                                }
                            }
                            Text(localizedNexaText(language, "search_tip"), color = Color(0xFF8998AE), fontSize = 10.sp, lineHeight = 14.sp)
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(localizedNexaText(language, "main_access"), color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text("Todo más ordenado", color = Color(0xFF8492A7), fontSize = 9.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            HomeActionCard(
                                Icons.Default.Movie, localizedNexaText(language, "anime"), localizedNexaText(language, "anime_description"),
                                Color(0xFF84B2FF), Modifier.weight(1f), onOpenAnime
                            )
                            HomeActionCard(
                                Icons.Default.Download, localizedNexaText(language, "downloads"), localizedNexaText(language, "downloads_description"),
                                Color(0xFF78D8B1), Modifier.weight(1f), onOpenDownloads
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            HomeActionCard(
                                Icons.Default.AutoAwesome, localizedNexaText(language, "ai"), localizedNexaText(language, "ai_description_short"),
                                Color(0xFFC1A4FF), Modifier.weight(1f), onOpenAI
                            )
                            HomeActionCard(
                                Icons.Default.Language, localizedNexaText(language, "browser"), localizedNexaText(language, "browser_description"),
                                Color(0xFFFFC77F), Modifier.weight(1f), onOpenBrowser
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(localizedNexaText(language, "other_searches"), color = White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = false, onClick = { onSearchCategory("series") }, label = { Text(localizedNexaText(language, "series")) })
                            FilterChip(selected = false, onClick = { onSearchCategory("películas") }, label = { Text(localizedNexaText(language, "movies")) })
                            FilterChip(selected = false, onClick = onOpenBrowser, label = { Text(localizedNexaText(language, "web")) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Shortcut(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(15.dp)).background(Color(0xFF15171D)).clickable(onClick = onClick).padding(horizontal = 3.dp, vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(35.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
        }
        Text(label, color = Color(0xFFE1E1E5), fontSize = 10.sp, lineHeight = 13.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun SearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    onSearch: () -> Unit,
    trailing: @Composable () -> Unit
) {
    Surface(color = Color(0xFF222630), shape = RoundedCornerShape(40.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Search, contentDescription = null, tint = Muted, modifier = Modifier.size(27.dp))
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = { Text(hint, color = Muted, maxLines = 1) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = White,
                    unfocusedTextColor = White,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    cursorColor = Blue
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() })
            )
            IconButton(onClick = onSearch) { trailing() }
        }
    }
}

@Composable
private fun BrowserScreen(
    webView: WebView,
    address: String,
    tabCount: Int,
    incognito: Boolean,
    onOpenTabs: () -> Unit,
    onNewTab: () -> Unit,
    onAddressChange: (String) -> Unit,
    onLoad: (String) -> Unit,
    onHome: () -> Unit,
    mediaCandidates: List<MediaCandidate>,
    streamCandidates: List<StreamCandidate>,
    onMediaDetected: (List<MediaCandidate>) -> Unit,
    onStreamDetected: (List<StreamCandidate>) -> Unit,
    onBookmark: (String, String) -> Unit,
    onDownloadMedia: (MediaCandidate) -> Unit,
    onDownloadStream: (StreamCandidate) -> Unit
) {
    var typed by remember(address) { mutableStateOf(address) }
    var selectedUrl by remember { mutableStateOf("") }
    var canGoBack by remember { mutableStateOf(webView.canGoBack()) }
    var canGoForward by remember { mutableStateOf(webView.canGoForward()) }
    var pageProgress by remember { mutableIntStateOf(webView.progress) }
    var selectedStreamUrl by remember { mutableStateOf("") }
    val selectedCandidate = mediaCandidates.firstOrNull { it.url == selectedUrl }
        ?: mediaCandidates.firstOrNull()
    val selectedStream = streamCandidates.firstOrNull { it.url == selectedStreamUrl }
        ?: streamCandidates.firstOrNull()
    val currentHost = runCatching { Uri.parse(webView.url ?: address).host }.getOrNull().orEmpty()

    LaunchedEffect(webView) {
        while (true) {
            canGoBack = webView.canGoBack()
            canGoForward = webView.canGoForward()
            pageProgress = webView.progress
            delay(350)
        }
    }
    LaunchedEffect(webView) {
        while (true) {
            delay(5000)
            scanPageMedia(
                webView = webView,
                onDetected = { detected -> onMediaDetected(detected) },
                onStreamsDetected = { detected -> onStreamDetected(detected) }
            )
        }
    }
    LaunchedEffect(mediaCandidates) {
        if (mediaCandidates.none { it.url == selectedUrl }) {
            selectedUrl = mediaCandidates.firstOrNull()?.url.orEmpty()
        }
    }
    LaunchedEffect(streamCandidates) {
        if (streamCandidates.none { it.url == selectedStreamUrl }) {
            selectedStreamUrl = streamCandidates.firstOrNull()?.url.orEmpty()
        }
    }

    Column(Modifier.fillMaxSize().background(Black)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 5.dp, end = 7.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { if (canGoBack) webView.goBack() else onHome() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Atrás", tint = White)
            }
            Surface(
                color = Panel,
                shape = RoundedCornerShape(15.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF303744)),
                modifier = Modifier.weight(1f)
            ) {
                Row(Modifier.padding(start = 11.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Language, contentDescription = null, tint = Color(0xFF8DA9D6), modifier = Modifier.size(17.dp))
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it; onAddressChange(it) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp),
                        placeholder = { Text("Buscar o escribir una dirección", color = Muted, fontSize = 11.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = White,
                            unfocusedTextColor = White,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            cursorColor = Blue
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { onLoad(typed) })
                    )
                    IconButton(onClick = { onLoad(typed) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.ArrowForward, contentDescription = "Ir", tint = Color(0xFF91B8FF), modifier = Modifier.size(18.dp))
                    }
                }
            }
            IconButton(onClick = { webView.reload() }) {
                Icon(Icons.Default.Refresh, contentDescription = "Actualizar", tint = White)
            }
            IconButton(onClick = {
                val currentUrl = webView.url.orEmpty()
                if (currentUrl.startsWith("http://", true) || currentUrl.startsWith("https://", true)) {
                    onBookmark(currentUrl, webView.title.orEmpty())
                }
            }) {
                Icon(Icons.Default.BookmarkBorder, contentDescription = "Guardar marcador", tint = White)
            }
            IconButton(onClick = onNewTab) {
                Icon(Icons.Default.Add, contentDescription = "Nueva pestaña", tint = White)
            }
            Surface(
                color = if (incognito) Color(0xFF2A223D) else Color(0xFF202B3D),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(38.dp).clickable(onClick = onOpenTabs)
            ) {
                Row(Modifier.padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(
                        if (incognito) Icons.Default.Shield else Icons.Default.Apps,
                        contentDescription = "Pestañas",
                        tint = if (incognito) Color(0xFFC1AEFF) else Color(0xFF9CC2FF),
                        modifier = Modifier.size(17.dp)
                    )
                    Text(tabCount.toString(), color = White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (pageProgress in 1..99) {
            androidx.compose.material3.LinearProgressIndicator(
                progress = { pageProgress / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = Blue,
                trackColor = Panel
            )
        } else {
            Spacer(Modifier.fillMaxWidth().height(2.dp).background(Color(0xFF171B23)))
        }

        AndroidView(factory = { webView }, modifier = Modifier.weight(1f).fillMaxWidth())

        if (mediaCandidates.isNotEmpty()) {
            Surface(
                color = Color(0xFF111722),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF26344B)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(horizontal = 15.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF203B63)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, tint = Color(0xFF9CC2FF))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Descarga disponible", color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(
                                selectedCandidate?.displayName?.ifBlank { null } ?: "Archivo multimedia directo",
                                color = Muted,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text("${mediaCandidates.size} opciones", color = Color(0xFF8FB7FF), fontSize = 10.sp)
                    }
                    if (mediaCandidates.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            items(mediaCandidates, key = { it.url }) { candidate ->
                                FilterChip(
                                    selected = selectedCandidate?.url == candidate.url,
                                    onClick = { selectedUrl = candidate.url },
                                    label = {
                                        Text(
                                            listOf(
                                                candidate.quality.takeUnless { it == "Original" } ?: "Original",
                                                candidate.extension.uppercase()
                                            ).joinToString(" · "),
                                            fontSize = 10.sp
                                        )
                                    }
                                )
                            }
                        }
                    }
                    Button(
                        onClick = { selectedCandidate?.let(onDownloadMedia) },
                        enabled = selectedCandidate != null,
                        modifier = Modifier.fillMaxWidth().height(45.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Blue)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Descargar ${selectedCandidate?.quality?.takeUnless { it == "Original" } ?: "archivo original"}")
                    }
                }
            }
        }

        if (streamCandidates.isNotEmpty()) {
            Surface(
                color = Color(0xFF101923),
                shape = RoundedCornerShape(18.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF344C69)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.VideoLibrary, contentDescription = null, tint = Color(0xFF8EBBFF), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Capítulo disponible offline", color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("Nexa comprueba que no tenga cifrado ni DRM", color = Muted, fontSize = 10.sp)
                        }
                        Text("${streamCandidates.size}", color = Color(0xFF9CC2FF), fontSize = 11.sp)
                    }
                    if (streamCandidates.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            items(streamCandidates, key = { it.url }) { stream ->
                                FilterChip(
                                    selected = selectedStream?.url == stream.url,
                                    onClick = { selectedStreamUrl = stream.url },
                                    label = { Text(stream.type.label, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                    Text(
                        selectedStream?.displayName ?: "Manifiesto de streaming",
                        color = Muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Button(
                        onClick = { selectedStream?.let(onDownloadStream) },
                        enabled = selectedStream != null,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(13.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Blue)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Descargar capítulo offline")
                    }
                }
            }
        }

        if (mediaCandidates.isEmpty() && streamCandidates.isEmpty()) {
            Row(
                Modifier.fillMaxWidth().background(Color(0xFF11141B)).padding(horizontal = 15.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Language, contentDescription = null, tint = Color(0xFF7184A3), modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(7.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        currentHost.ifBlank { "Navegador Nexa" },
                        color = Muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(if (incognito) "Modo incógnito" else "Navegación normal", color = if (incognito) Color(0xFFBDAAFF) else Color(0xFF7EAFFF), fontSize = 8.sp)
                }
                IconButton(onClick = onOpenTabs, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Apps, contentDescription = "Pestañas", tint = White, modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = { if (canGoBack) webView.goBack() }, enabled = canGoBack, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Atrás", tint = if (canGoBack) White else Color(0xFF5D626D), modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = { if (canGoForward) webView.goForward() }, enabled = canGoForward, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.ArrowForward, contentDescription = "Adelante", tint = if (canGoForward) White else Color(0xFF5D626D), modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = onHome, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Inicio", tint = Muted, modifier = Modifier.size(17.dp))
                }
            }
        }
    }
}

private data class MediaCandidate(
    val url: String,
    val mimeType: String,
    val quality: String,
    val mediaType: String = "Vídeo",
    val extension: String = "mp4",
    val source: String = "Página web",
    val displayName: String = "Vídeo detectado",
    val thumbnailUrl: String = ""
)

@Composable
private fun MediaThumbnail(url: String?, audio: Boolean) {
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) {
        bitmap = if (!url.isNullOrBlank() && url.startsWith("https://", true)) {
            withContext(Dispatchers.IO) {
                var connection: HttpURLConnection? = null
                try {
                    val activeConnection = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 5000
                        readTimeout = 7000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "Nexa Android Browser")
                        setRequestProperty("Accept", "image/avif,image/webp,image/*,*/*;q=0.8")
                    }
                    connection = activeConnection
                    activeConnection.inputStream.use { stream ->
                        val options = BitmapFactory.Options().apply { inSampleSize = 4 }
                        BitmapFactory.decodeStream(stream, null, options)
                    }
                } catch (_: Exception) {
                    null
                } finally {
                    connection?.disconnect()
                }
            }
        } else null
    }
    Box(
        Modifier.size(width = 64.dp, height = 86.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF263B60)),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            ComposeImage(
                bitmap = image.asImageBitmap(),
                contentDescription = if (audio) "Portada del audio" else "Vista previa del vídeo",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(
                if (audio) Icons.Default.AudioFile else Icons.Default.VideoLibrary,
                contentDescription = null,
                tint = Color(0xFF8EB7FF),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

private data class DownloadItem(
    val id: Long,
    val title: String,
    val description: String,
    val mimeType: String,
    val status: Int,
    val bytes: Long,
    val total: Long,
    val localUri: String?,
    val reason: Int
)

@androidx.media3.common.util.UnstableApi
@Composable
private fun DownloadsScreen(
    downloadManager: DownloadManager,
    refreshKey: Int,
    onRefresh: () -> Unit,
    onAddDirectDownload: (String) -> Unit
) {
    val context = LocalContext.current
    var items by remember { mutableStateOf(emptyList<DownloadItem>()) }
    var transfers by remember { mutableStateOf(emptyList<TransferRecord>()) }
    var streamTransfers by remember { mutableStateOf(emptyList<Media3StreamDownload>()) }
    val media3Ready = remember(context) {
        runCatching { NexaMedia3DownloadEngine.getDownloadManager(context) }.isSuccess
    }
    var typeFilter by remember { mutableStateOf("Todo") }
    var sourceFilter by remember { mutableStateOf("Todas") }
    var placeFilter by remember { mutableStateOf("Descargas") }
    var progressFilter by remember { mutableStateOf("Todo") }
    var showDirectDialog by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var directUrl by remember { mutableStateOf("") }

    LaunchedEffect(refreshKey) {
        while (true) {
            items = queryDownloads(downloadManager)
            transfers = ResumableDownloadEngine.list(context)
            streamTransfers = if (media3Ready) {
                withContext(Dispatchers.IO) {
                    runCatching { NexaMedia3DownloadEngine.list(context) }.getOrDefault(emptyList())
                }
            } else {
                emptyList()
            }
            delay(1500)
        }
    }

    val filtered = items.filter { item ->
        val kind = classifyFile(item.title, item.mimeType).kind
        val byType = when (typeFilter) {
            "Vídeos" -> kind == FileKind.VIDEO
            "Audio" -> kind == FileKind.AUDIO
            "Imágenes" -> kind == FileKind.IMAGE
            "Documentos" -> kind == FileKind.DOCUMENT
            "Comprimidos" -> kind == FileKind.ARCHIVE
            "APK" -> kind == FileKind.APK
            "Código" -> kind == FileKind.CODE
            "Otros" -> kind == FileKind.OTHER
            else -> true
        }
        val byProgress = when (progressFilter) {
            "En curso" -> item.status == DownloadManager.STATUS_RUNNING || item.status == DownloadManager.STATUS_PENDING
            "Completadas" -> item.status == DownloadManager.STATUS_SUCCESSFUL
            "Fallidas" -> item.status == DownloadManager.STATUS_FAILED
            else -> true
        }
        val bySource = when (sourceFilter) {
            "Página web" -> item.description.startsWith("Desde ")
            "Enlace manual" -> item.description.startsWith("Enlace manual")
            else -> true
        }
        // Nexa sends every item managed by this app to Downloads/Nexa.
        // DownloadManager may expose only a content:// URI, not the physical folder path.
        val byPlace = placeFilter == "Descargas" || placeFilter == "Descargas/Nexa"
        val bySearch = searchQuery.isBlank() || item.title.contains(searchQuery, true) || item.description.contains(searchQuery, true)
        byType && byProgress && bySource && byPlace && bySearch
    }

    val filteredTransfers = transfers.filter { item ->
        val kind = classifyFile(item.fileName, item.mimeType).kind
        val byType = when (typeFilter) {
            "Vídeos" -> kind == FileKind.VIDEO
            "Audio" -> kind == FileKind.AUDIO
            "Imágenes" -> kind == FileKind.IMAGE
            "Documentos" -> kind == FileKind.DOCUMENT
            "Comprimidos" -> kind == FileKind.ARCHIVE
            "APK" -> kind == FileKind.APK
            "Código" -> kind == FileKind.CODE
            "Otros" -> kind == FileKind.OTHER
            else -> true
        }
        val byProgress = when (progressFilter) {
            "En curso" -> item.status in setOf(TransferStatus.QUEUED, TransferStatus.DOWNLOADING, TransferStatus.WAITING)
            "Completadas" -> item.status == TransferStatus.COMPLETED
            "Fallidas" -> item.status == TransferStatus.FAILED
            else -> true
        }
        val bySource = when (sourceFilter) {
            "Página web" -> item.description.startsWith("Desde ") || item.description.startsWith("Anime ·")
            "Enlace manual" -> item.description.startsWith("Enlace manual")
            else -> true
        }
        val bySearch = searchQuery.isBlank() || item.fileName.contains(searchQuery, true) ||
            item.description.contains(searchQuery, true) || item.error.contains(searchQuery, true)
        byType && byProgress && bySource && bySearch
    }

    val filteredStreamTransfers = streamTransfers.filter { item ->
        val byType = typeFilter == "Todo" || typeFilter == "Vídeos"
        val byProgress = when (progressFilter) {
            "En curso" -> item.isDownloading || item.isPaused
            "Completadas" -> item.isCompleted
            "Fallidas" -> item.isFailed
            else -> true
        }
        val bySource = sourceFilter == "Todas" || sourceFilter == "Página web"
        val bySearch = searchQuery.isBlank() || item.title.contains(searchQuery, true) ||
            item.url.contains(searchQuery, true) || item.type.contains(searchQuery, true)
        val byPlace = placeFilter == "Descargas" || placeFilter == "Descargas/Nexa"
        byType && byProgress && bySource && bySearch && byPlace
    }

    Column(Modifier.fillMaxSize().background(Color(0xFF1D1D1F))) {
        Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 14.dp, top = 18.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Buscar archivo…", color = Muted) },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = White, unfocusedTextColor = White, focusedContainerColor = Panel, unfocusedContainerColor = Panel, focusedBorderColor = Blue, unfocusedBorderColor = Panel2)
                )
                IconButton(onClick = { showSearch = false; searchQuery = "" }) { Icon(Icons.Default.Close, contentDescription = "Cerrar búsqueda", tint = White) }
            } else {
                Text("Transferencias", color = White, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = { showSearch = true }) { Icon(Icons.Default.Search, contentDescription = "Buscar archivos", tint = White, modifier = Modifier.size(26.dp)) }
                IconButton(onClick = { showDirectDialog = true }) { Icon(Icons.Default.Download, contentDescription = "Descargar enlace", tint = White) }
                IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, contentDescription = "Actualizar", tint = White) }
            }
        }
        Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(1.dp).background(Color(0xFF292A2D)))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterMenu("Tipo", typeFilter, listOf("Todo", "Vídeos", "Audio", "Imágenes", "Documentos", "Comprimidos", "APK", "Código", "Otros")) { typeFilter = it }
            FilterMenu("Fuente", sourceFilter, listOf("Todas", "Página web", "Enlace manual")) { sourceFilter = it }
            FilterMenu("Ubicación", placeFilter, listOf("Descargas", "Descargas/Nexa")) { placeFilter = it }
            FilterMenu("Progreso", progressFilter, listOf("Todo", "En curso", "Completadas", "Fallidas")) { progressFilter = it }
        }
        StorageInfo()
        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Descargas", color = White, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
            Text("${filtered.size + filteredTransfers.size + filteredStreamTransfers.size} archivos", color = Muted, fontSize = 12.sp)
        }
        if (filtered.isEmpty() && filteredTransfers.isEmpty() && filteredStreamTransfers.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = Color(0xFF777A83), modifier = Modifier.size(54.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("Todavía no hay descargas", color = White, fontWeight = FontWeight.SemiBold)
                    Text("Abre una página o pega un enlace directo para empezar.", color = Muted, fontSize = 12.sp)
                    Spacer(Modifier.height(15.dp))
                    Button(onClick = { showDirectDialog = true }, colors = ButtonDefaults.buttonColors(containerColor = Blue)) {
                        Text("Descargar enlace")
                    }
                }
            }
        } else {
            LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 18.dp)) {
                if (filteredStreamTransfers.isNotEmpty()) {
                    item {
                        Text(
                            "Streaming offline",
                            color = White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 4.dp)
                        )
                    }
                    items(filteredStreamTransfers, key = { "stream-${it.id}" }) { transfer ->
                        Media3StreamTransferRow(
                            transfer = transfer,
                            onPause = { NexaMedia3DownloadEngine.pause(context, transfer.id); onRefresh() },
                            onResume = { NexaMedia3DownloadEngine.resume(context, transfer.id); onRefresh() },
                            onRetry = { NexaMedia3DownloadEngine.retry(context, transfer.id); onRefresh() },
                            onDelete = { NexaMedia3DownloadEngine.remove(context, transfer.id); onRefresh() }
                        )
                    }
                }
                if (filteredTransfers.isNotEmpty()) {
                    item {
                        Text(
                            "Descargas de Nexa",
                            color = White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 4.dp)
                        )
                    }
                    items(filteredTransfers, key = { "nexa-${it.id}" }) { transfer ->
                        ResumableTransferRow(
                            record = transfer,
                            onPause = { ResumableDownloadEngine.pause(context, transfer.id); onRefresh() },
                            onResume = { ResumableDownloadEngine.resume(context, transfer.id); onRefresh() },
                            onDelete = { ResumableDownloadEngine.delete(context, transfer.id); onRefresh() },
                            onOpen = { openResumableTransfer(context, transfer) }
                        )
                    }
                }
                if (filtered.isNotEmpty()) {
                    item {
                        Text(
                            "Descargas anteriores",
                            color = White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp)
                        )
                    }
                    items(filtered, key = { "system-${it.id}" }) { item ->
                        DownloadRow(
                            item = item,
                            onOpen = { openDownloadedFile(context, downloadManager, item) },
                            onDelete = { downloadManager.remove(item.id); onRefresh() }
                        )
                    }
                }
            }
        }
    }

    if (showDirectDialog) {
        AlertDialog(
            onDismissRequest = { showDirectDialog = false },
            containerColor = Panel,
            title = { Text("Descargar enlace", color = White) },
            text = {
                OutlinedTextField(
                    value = directUrl,
                    onValueChange = { directUrl = it },
                    placeholder = { Text("https://ejemplo.com/archivo.zip", color = Muted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = White, unfocusedTextColor = White, focusedBorderColor = Blue, unfocusedBorderColor = Muted)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onAddDirectDownload(directUrl.trim())
                    directUrl = ""
                    showDirectDialog = false
                }, enabled = directUrl.startsWith("http://") || directUrl.startsWith("https://")) { Text("Iniciar", color = Blue) }
            },
            dismissButton = { TextButton(onClick = { showDirectDialog = false }) { Text("Cancelar", color = Muted) } }
        )
    }
}

@androidx.media3.common.util.UnstableApi
@Composable
private fun Media3StreamTransferRow(
    transfer: Media3StreamDownload,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val stateText = when {
        transfer.isCompleted -> "Descarga offline terminada"
        transfer.isFailed -> "Error al descargar · código ${transfer.failureReason}"
        transfer.isPaused -> "Pausada · progreso conservado"
        transfer.isDownloading -> if (transfer.percent >= 0f) {
            "Descargando · ${transfer.percent.toInt()}%"
        } else {
            "Preparando descarga"
        }
        else -> "En cola"
    }
    val megabytes = transfer.bytesDownloaded / (1024L * 1024L)
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF151A23))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(43.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF223755)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.VideoLibrary, contentDescription = null, tint = Color(0xFF9CC2FF), modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(transfer.title, color = White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${transfer.type} · ${megabytes} MB", color = Muted, fontSize = 10.sp)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Eliminar descarga", tint = Muted)
            }
        }
        Text(stateText, color = if (transfer.isFailed) Color(0xFFFF8B83) else Color(0xFF9AB9E8), fontSize = 11.sp)
        if (transfer.isDownloading || transfer.isCompleted || transfer.isPaused) {
            androidx.compose.material3.LinearProgressIndicator(
                progress = { if (transfer.percent >= 0f) (transfer.percent / 100f).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = Blue,
                trackColor = Color(0xFF303846)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                transfer.isDownloading -> OutlinedButton(onClick = onPause) {
                    Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Pausar", fontSize = 11.sp)
                }
                transfer.isPaused -> Button(onClick = onResume, colors = ButtonDefaults.buttonColors(containerColor = Blue)) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Reanudar", fontSize = 11.sp)
                }
                transfer.isFailed -> OutlinedButton(onClick = onRetry) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Reintentar", fontSize = 11.sp)
                }
                transfer.isCompleted -> Text("Guardado para uso sin conexión", color = Teal, fontSize = 10.sp, modifier = Modifier.padding(vertical = 10.dp))
                else -> OutlinedButton(onClick = onPause) {
                    Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Pausar", fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun ResumableTransferRow(
    record: TransferRecord,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit
) {
    val classification = classifyFile(record.fileName, record.mimeType)
    val progress = record.progress
    val percent = if (record.totalBytes > 0L) "${(progress * 100).toInt()}%" else ""
    val statusText = when (record.status) {
        TransferStatus.QUEUED -> "En cola"
        TransferStatus.DOWNLOADING -> if (percent.isNotBlank()) "Descargando · $percent" else "Descargando"
        TransferStatus.WAITING -> "Conexión interrumpida · se reintentará"
        TransferStatus.PAUSED -> "Pausada · progreso conservado"
        TransferStatus.FAILED -> record.error.ifBlank { "No se pudo completar" }
        TransferStatus.COMPLETED -> "Descarga completada"
    }
    val tile = when (classification.kind) {
        FileKind.VIDEO -> Color(0xFF253652)
        FileKind.AUDIO -> Color(0xFF342A4A)
        FileKind.IMAGE -> Color(0xFF203C37)
        FileKind.DOCUMENT -> Color(0xFF493725)
        FileKind.ARCHIVE -> Color(0xFF483D25)
        FileKind.APK -> Color(0xFF25402D)
        FileKind.CODE -> Color(0xFF243C43)
        FileKind.OTHER -> Color(0xFF33363E)
    }
    val tint = when (classification.kind) {
        FileKind.VIDEO -> Color(0xFF91B7FF)
        FileKind.AUDIO -> Color(0xFFB79AFF)
        FileKind.IMAGE -> Color(0xFF83D3C0)
        FileKind.DOCUMENT -> Color(0xFFFFC477)
        FileKind.ARCHIVE -> Color(0xFFFFD477)
        FileKind.APK -> Color(0xFF94D49D)
        FileKind.CODE -> Color(0xFF8BCBD8)
        FileKind.OTHER -> Color(0xFFD0D3DC)
    }
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 7.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Panel)
            .clickable(enabled = record.status == TransferStatus.COMPLETED, onClick = onOpen)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(width = 64.dp, height = 86.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tile),
            contentAlignment = Alignment.Center
        ) {
            if (
                record.thumbnailUrl.isNotBlank() &&
                classification.kind in setOf(FileKind.VIDEO, FileKind.AUDIO)
            ) {
                MediaThumbnail(
                    url = record.thumbnailUrl,
                    audio = classification.kind == FileKind.AUDIO
                )
            } else {
                Icon(
                    when (classification.kind) {
                        FileKind.VIDEO -> Icons.Default.VideoLibrary
                        FileKind.AUDIO -> Icons.Default.AudioFile
                        FileKind.IMAGE -> Icons.Default.Image
                        FileKind.DOCUMENT -> Icons.Default.Description
                        FileKind.ARCHIVE -> Icons.Default.FolderZip
                        FileKind.APK -> Icons.Default.Android
                        FileKind.CODE -> Icons.Default.Code
                        FileKind.OTHER -> Icons.Default.InsertDriveFile
                    },
                    contentDescription = classification.kind.label,
                    tint = tint,
                    modifier = Modifier.size(25.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(record.fileName, color = White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                statusText,
                color = when (record.status) {
                    TransferStatus.FAILED -> Color(0xFFFF9B9B)
                    TransferStatus.COMPLETED -> Teal
                    TransferStatus.WAITING -> Color(0xFFFFC477)
                    else -> Muted
                },
                fontSize = 10.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${formatTransferBytes(record.bytesDownloaded)}${if (record.totalBytes > 0L) " / ${formatTransferBytes(record.totalBytes)} · $percent" else ""}",
                color = Muted,
                fontSize = 10.sp
            )
            if (record.status in setOf(TransferStatus.QUEUED, TransferStatus.DOWNLOADING, TransferStatus.WAITING)) {
                Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Color(0xFF3A3C44))) {
                    if (record.totalBytes > 0L) {
                        Box(Modifier.fillMaxWidth(progress).height(5.dp).clip(CircleShape).background(Blue))
                    } else {
                        Box(Modifier.fillMaxWidth(0.18f).height(5.dp).clip(CircleShape).background(Blue))
                    }
                }
            }
            if (record.description.isNotBlank()) {
                Text(record.description, color = Color(0xFF858B98), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            when (record.status) {
                TransferStatus.DOWNLOADING, TransferStatus.QUEUED -> {
                    IconButton(onClick = onPause) {
                        Icon(Icons.Default.Pause, contentDescription = "Pausar descarga", tint = White)
                    }
                }
                TransferStatus.PAUSED, TransferStatus.WAITING, TransferStatus.FAILED -> {
                    IconButton(onClick = onResume) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Reanudar descarga", tint = Teal)
                    }
                }
                TransferStatus.COMPLETED -> {
                    IconButton(onClick = onOpen) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "Abrir archivo", tint = Teal)
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Eliminar descarga", tint = Muted, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun FilterMenu(label: String, selected: String, options: List<String>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected != options.first(),
            onClick = { expanded = true },
            label = { Text(if (selected == options.first()) label else selected, fontSize = 11.sp) },
            trailingIcon = { Text("⌄", color = Muted, fontSize = 16.sp) },
            colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                containerColor = Panel,
                labelColor = White,
                selectedContainerColor = Color(0xFF30333D),
                selectedLabelColor = White
            )
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, containerColor = Panel2) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(option, color = White) }, onClick = { onSelect(option); expanded = false })
            }
        }
    }
}

@Composable
private fun StorageInfo() {
    val (used, total) = remember {
        try {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            val totalBytes = stat.totalBytes
            val available = stat.availableBytes
            (totalBytes - available).coerceAtLeast(0L) to totalBytes
        } catch (_: Exception) { 0L to 0L }
    }
    val ratio = if (total > 0) (used.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Folder, contentDescription = null, tint = Muted)
            Spacer(Modifier.width(10.dp))
            Text(if (total > 0) "${formatBytes(used)} / ${formatBytes(total)}" else "Almacenamiento del dispositivo", color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("Almacenamiento", color = Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color(0xFF34363D))) {
            Box(Modifier.fillMaxWidth(ratio).height(4.dp).clip(CircleShape).background(Blue))
        }
    }
}

private fun downloadFailureReason(reason: Int): String = when (reason) {
    DownloadManager.ERROR_CANNOT_RESUME -> "Conexión interrumpida: no se pudo reanudar"
    DownloadManager.ERROR_DEVICE_NOT_FOUND -> "No se encontró el almacenamiento"
    DownloadManager.ERROR_FILE_ALREADY_EXISTS -> "Ya existe un archivo con ese nombre"
    DownloadManager.ERROR_FILE_ERROR -> "Error al guardar el archivo"
    DownloadManager.ERROR_HTTP_DATA_ERROR -> "Error al recibir datos del servidor"
    DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Espacio de almacenamiento insuficiente"
    DownloadManager.ERROR_TOO_MANY_REDIRECTS -> "El enlace redirige demasiadas veces"
    DownloadManager.ERROR_UNHANDLED_HTTP_CODE -> "El servidor rechazó la descarga"
    DownloadManager.ERROR_UNKNOWN -> "Error de descarga desconocido"
    in 400..499 -> "El servidor rechazó la solicitud (HTTP $reason)"
    in 500..599 -> "El servidor tuvo un problema (HTTP $reason)"
    else -> "Error de descarga · código $reason"
}

private fun downloadPauseReason(reason: Int): String = when (reason) {
    DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "En pausa · esperando Wi‑Fi"
    DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "En pausa · esperando conexión"
    DownloadManager.PAUSED_WAITING_TO_RETRY -> "En pausa · reintentando conexión"
    else -> "Descarga en pausa"
}

@Composable
private fun DownloadRow(item: DownloadItem, onOpen: () -> Unit, onDelete: () -> Unit) {
    val progress = if (item.total > 0) (item.bytes.toFloat() / item.total.toFloat()).coerceIn(0f, 1f) else 0f
    val percent = if (item.total > 0) "${(progress * 100).toInt()}%" else ""
    val state = when (item.status) {
        DownloadManager.STATUS_SUCCESSFUL -> "Descarga completada"
        DownloadManager.STATUS_FAILED -> downloadFailureReason(item.reason)
        DownloadManager.STATUS_PAUSED -> downloadPauseReason(item.reason)
        DownloadManager.STATUS_PENDING -> "En cola"
        DownloadManager.STATUS_RUNNING -> if (percent.isNotBlank()) "Descargando · $percent" else "Descargando"
        else -> "Preparando descarga"
    }
    val classification = classifyFile(item.title, item.mimeType)
    val (icon, tint, tile) = when (classification.kind) {
        FileKind.VIDEO -> Triple(Icons.Default.VideoLibrary, Color(0xFF91B7FF), Color(0xFF253652))
        FileKind.AUDIO -> Triple(Icons.Default.AudioFile, Color(0xFFB79AFF), Color(0xFF342A4A))
        FileKind.IMAGE -> Triple(Icons.Default.Image, Color(0xFF83D3C0), Color(0xFF203C37))
        FileKind.DOCUMENT -> Triple(Icons.Default.Description, Color(0xFFFFC477), Color(0xFF493725))
        FileKind.ARCHIVE -> Triple(Icons.Default.FolderZip, Color(0xFFFFD477), Color(0xFF483D25))
        FileKind.APK -> Triple(Icons.Default.Android, Color(0xFF94D49D), Color(0xFF25402D))
        FileKind.CODE -> Triple(Icons.Default.Code, Color(0xFF8BCBD8), Color(0xFF243C43))
        FileKind.OTHER -> Triple(Icons.Default.InsertDriveFile, Color(0xFFD0D3DC), Color(0xFF33363E))
    }
    var menuExpanded by remember(item.id) { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(enabled = item.status == DownloadManager.STATUS_SUCCESSFUL, onClick = onOpen).padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            Modifier.size(58.dp).clip(RoundedCornerShape(15.dp)).background(tile),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = classification.kind.label, tint = tint, modifier = Modifier.size(25.dp))
            Text(classification.extension.uppercase(), color = tint, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(item.title.ifBlank { "Archivo descargado" }, color = White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(classification.kind.label, color = tint, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                if (item.description.isNotBlank()) {
                    Text("  ·  ${item.description}", color = Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(state, color = if (item.status == DownloadManager.STATUS_FAILED) Color(0xFFFF9B9B) else Muted, fontSize = 11.sp, maxLines = 2)
            Text(
                "${formatBytes(item.bytes)}${if (item.total > 0) " / ${formatBytes(item.total)} · $percent" else ""}",
                color = Muted,
                fontSize = 10.sp
            )
            if (item.status == DownloadManager.STATUS_RUNNING || item.status == DownloadManager.STATUS_PENDING) {
                Box(Modifier.fillMaxWidth().padding(top = 3.dp).height(4.dp).clip(CircleShape).background(Color(0xFF3A3C44))) {
                    Box(Modifier.fillMaxWidth(progress).height(4.dp).clip(CircleShape).background(Blue))
                }
            }
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "Opciones de ${item.title}", tint = Muted)
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }, containerColor = Panel2) {
                if (item.status == DownloadManager.STATUS_SUCCESSFUL) {
                    DropdownMenuItem(
                        text = { Text("Abrir archivo", color = White) },
                        leadingIcon = { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Teal) },
                        onClick = { menuExpanded = false; onOpen() }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Eliminar", color = Color(0xFFFF9B9B)) },
                    leadingIcon = { Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFFF9B9B)) },
                    onClick = { menuExpanded = false; onDelete() }
                )
            }
        }
    }
}

@Composable
private fun AiScreen(initialPrompt: String, onOpenWebSearch: (String) -> Unit, onOpenProfile: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("nexa_ai", Context.MODE_PRIVATE) }
    var prompt by remember(initialPrompt) { mutableStateOf(initialPrompt) }
    var answer by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().background(Black).padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Chat con IA", color = White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text("Tu asistente conversacional", color = Muted, fontSize = 12.sp)
            }
            IconButton(onClick = onOpenProfile) { Icon(Icons.Default.Settings, contentDescription = "Configurar IA", tint = Muted) }
        }
        if (answer.isBlank() && !loading) {
            Spacer(Modifier.height(46.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(62.dp).clip(RoundedCornerShape(21.dp)).background(Color(0xFF202B47)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFF8EADFF), modifier = Modifier.size(34.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("¿Qué quieres descubrir?", color = White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                    Text("Haz una pregunta o busca información en Internet.", color = Muted, fontSize = 12.sp)
                }
            }
        }
        if (loading) {
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = Blue, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text("La IA está preparando la respuesta…", color = Muted, fontSize = 13.sp)
            }
        }
        if (error.isNotBlank()) Text(error, color = Color(0xFFFF8B8B), fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
        if (answer.isNotBlank()) {
            Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().weight(1f, fill = false)) {
                Text(answer, color = White, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(16.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        Surface(color = Panel, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
            Column(Modifier.padding(12.dp)) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    placeholder = { Text("Escribe tu pregunta…", color = Muted) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = White, unfocusedTextColor = White, focusedBorderColor = Blue, unfocusedBorderColor = Color.Transparent, focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { if (prompt.isNotBlank()) onOpenWebSearch(prompt) }) {
                        Icon(Icons.Default.Search, contentDescription = null, tint = Muted, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Buscar en la web", color = Muted, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            val q = prompt.trim()
                            if (q.isNotEmpty()) {
                                loading = true
                                error = ""
                                answer = ""
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        callAiEndpoint(
                                            prefs.getString("endpoint", "https://openrouter.ai/api/v1/chat/completions") ?: "",
                                            prefs.getString("model", "openrouter/free")?.ifBlank { "openrouter/free" } ?: "openrouter/free",
                                            ApiKeyVault.read(context),
                                            q
                                        )
                                    }
                                    loading = false
                                    if (result.isSuccess) answer = result.getOrThrow() else error = result.exceptionOrNull()?.message ?: "No se pudo conectar con la IA."
                                }
                            }
                        },
                        enabled = prompt.isNotBlank() && !loading,
                        colors = ButtonDefaults.buttonColors(containerColor = Blue)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Preguntar")
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileScreen(
    onBack: () -> Unit,
    dataSaver: Boolean,
    onDataSaverChange: (Boolean) -> Unit,
    requestNotificationPermission: () -> Unit,
    language: String,
    onLanguageChange: (String) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("nexa_ai", Context.MODE_PRIVATE) }
    val downloadPrefs = remember { context.getSharedPreferences("nexa_downloads", Context.MODE_PRIVATE) }
    var wifiOnly by remember { mutableStateOf(downloadPrefs.getBoolean("wifi_only", false)) }
    var endpoint by remember {
        mutableStateOf(prefs.getString("endpoint", "https://openrouter.ai/api/v1/chat/completions") ?: "")
    }
    var model by remember {
        mutableStateOf(prefs.getString("model", "openrouter/free")?.ifBlank { "openrouter/free" } ?: "openrouter/free")
    }
    var key by remember { mutableStateOf(ApiKeyVault.read(context)) }
    var saved by remember { mutableStateOf(false) }
    var languageMenuExpanded by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).background(Black).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = null, tint = White) }
            Text(localizedNexaText(language, "settings"), color = White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(18.dp))
        Text(localizedNexaText(language, "language"), color = White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text(localizedNexaText(language, "language_description"), color = Muted, fontSize = 11.sp, lineHeight = 15.sp)
        Box(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            OutlinedButton(
                onClick = { languageMenuExpanded = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(NexaLanguageOptions.firstOrNull { it.code == language }?.label ?: "Español")
            }
            DropdownMenu(
                expanded = languageMenuExpanded,
                onDismissRequest = { languageMenuExpanded = false }
            ) {
                NexaLanguageOptions.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        onClick = {
                            onLanguageChange(option.code)
                            languageMenuExpanded = false
                        }
                    )
                }
            }
        }
        Text(
            localizedNexaText(language, "language_coverage"),
            color = Color(0xFF8997AA),
            fontSize = 10.sp,
            lineHeight = 14.sp,
            modifier = Modifier.padding(top = 5.dp)
        )

        Spacer(Modifier.height(24.dp))
        Text(localizedNexaText(language, "ai_provider"), color = White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text(localizedNexaText(language, "ai_description"), color = Muted, fontSize = 12.sp)
        SettingField(
            localizedNexaText(language, "endpoint"),
            endpoint,
            { endpoint = it },
            localizedNexaText(language, "endpoint_hint")
        )
        SettingField(
            localizedNexaText(language, "model"),
            model,
            { model = it },
            localizedNexaText(language, "model_hint")
        )
        SettingField(
            localizedNexaText(language, "api_key"),
            key,
            { key = it },
            localizedNexaText(language, "api_key_hint"),
            secret = true
        )
        Text(
            localizedNexaText(language, "key_warning"),
            color = Color(0xFFE4B979),
            fontSize = 10.sp,
            lineHeight = 15.sp,
            modifier = Modifier.padding(top = 10.dp)
        )
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = {
                runCatching {
                    prefs.edit()
                        .putString("endpoint", endpoint.trim())
                        .putString("model", model.trim())
                        .apply()
                    ApiKeyVault.save(context, key)
                    saved = true
                }.onFailure {
                    saved = false
                    android.widget.Toast.makeText(
                        context,
                        it.localizedMessage ?: "No se pudo guardar la clave API.",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = Blue),
            modifier = Modifier.fillMaxWidth()
        ) { Text(localizedNexaText(language, "save")) }
        if (saved) {
            Text(localizedNexaText(language, "saved"), color = Teal, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        }

        Spacer(Modifier.height(28.dp))
        Text(localizedNexaText(language, "downloads"), color = White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(localizedNexaText(language, "wifi_only"), color = White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(localizedNexaText(language, "wifi_description"), color = Muted, fontSize = 11.sp)
            }
            Switch(
                checked = wifiOnly,
                onCheckedChange = { enabled ->
                    wifiOnly = enabled
                    downloadPrefs.edit().putBoolean("wifi_only", enabled).apply()
                }
            )
        }
        Text(
            localizedNexaText(language, "wifi_note"),
            color = Muted,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            modifier = Modifier.padding(top = 6.dp)
        )

        Spacer(Modifier.height(22.dp))
        Text(localizedNexaText(language, "browser"), color = White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(localizedNexaText(language, "data_saver"), color = White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(localizedNexaText(language, "browser_settings"), color = Muted, fontSize = 11.sp, lineHeight = 15.sp)
            }
            Switch(checked = dataSaver, onCheckedChange = onDataSaverChange)
        }

        Spacer(Modifier.height(22.dp))
        Text(localizedNexaText(language, "notifications"), color = White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text(
            localizedNexaText(language, "notification_note"),
            color = Muted,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            modifier = Modifier.padding(top = 6.dp)
        )
        OutlinedButton(
            onClick = requestNotificationPermission,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
        ) {
            Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(7.dp))
            Text(localizedNexaText(language, "allow_notifications"))
        }
    }
}

@Composable
private fun SettingField(label: String, value: String, onValueChange: (String) -> Unit, hint: String, secret: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(label, color = Color(0xFFE5E5E8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(hint, color = Muted, fontSize = 12.sp) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = White, unfocusedTextColor = White, focusedContainerColor = Panel, unfocusedContainerColor = Panel, focusedBorderColor = Blue, unfocusedBorderColor = Panel2)
        )
    }
}

@Composable
private fun SimpleScreen(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, body: String) {
    Column(Modifier.fillMaxSize().background(Black).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, contentDescription = null, tint = Blue, modifier = Modifier.size(54.dp))
        Spacer(Modifier.height(14.dp))
        Text(title, color = White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(body, color = Muted, fontSize = 13.sp, lineHeight = 19.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

private const val MEDIA_SCAN_SCRIPT = """(() => {
  const output = new Map();
  const streamOutput = new Map();
  const pageTitle = document.querySelector('meta[property="og:title"]')?.content || document.title || '';
  const pageImage = document.querySelector('meta[property="og:image"]')?.content || document.querySelector('meta[name="twitter:image"]')?.content || '';
  const videoExt = new Set(['mp4','m4v','mov','webm','ogv','3gp','3g2','avi','mkv','flv','wmv','mpeg','mpg','m2v']);
  const audioExt = new Set(['mp3','m4a','m4b','aac','wav','ogg','oga','opus','flac','wma','aif','aiff','amr','mid','midi','caf','weba']);
  const extensionOf = raw => {
    try {
      const name = new URL(raw, document.baseURI).pathname.split('/').pop();
      const dot = name.lastIndexOf('.');
      return dot >= 0 ? name.slice(dot + 1).toLowerCase() : '';
    } catch (_) { return ''; }
  };
  const qualityOf = (label, height, raw) => {
    const text = String(label || '');
    const match = text.match(/\b(4320|2160|1440|1080|720|576|480|360|240)\s*p?\b/i)
      || String(raw || '').match(/[?&](?:quality|height|resolution|res)=?(4320|2160|1440|1080|720|576|480|360|240)(?:p)?(?:\b|&|$)/i);
    if (match) return match[1] + 'p';
    const h = Number(height || 0);
    return h >= 144 && h <= 4320 ? (h + 'p') : 'Original';
  };
  const add = (raw, mime, label, height, sourceName, displayName, thumbnailUrl) => {
    try {
      if (!raw) return;
      const url = new URL(String(raw), document.baseURI);
      if (url.protocol !== 'http:' && url.protocol !== 'https:') return;
      const path = url.pathname.toLowerCase();
      // Manifests and media segments are not ordinary files. They need a dedicated
      // streaming downloader and must not be mislabeled as an MP4/MP3 download.
      if (/\.(m3u8|mpd|ts|m4s|ism|isml)$/i.test(path)) return;
      const ext = extensionOf(url.href);
      const type = String(mime || '').toLowerCase().split(';')[0];
      const isVideo = videoExt.has(ext) || type.startsWith('video/');
      const isAudio = audioExt.has(ext) || type.startsWith('audio/');
      if (!isVideo && !isAudio) return;
      const key = url.href;
      const item = {
        url: key,
        mimeType: type,
        quality: qualityOf(label, height, url.href),
        mediaType: isAudio ? 'Audio' : 'Vídeo',
        extension: ext || ({
          'video/mp4':'mp4', 'video/webm':'webm', 'video/quicktime':'mov',
          'audio/mpeg':'mp3', 'audio/mp4':'m4a', 'audio/wav':'wav',
          'audio/ogg':'ogg', 'audio/aac':'aac', 'audio/flac':'flac'
        }[type] || (isAudio ? 'audio' : 'video')),
        source: sourceName || 'Página web',
        displayName: displayName || pageTitle || (isAudio ? 'Audio detectado' : 'Vídeo detectado'),
        thumbnailUrl: thumbnailUrl || pageImage || ''
      };
      const previous = output.get(key);
      // Keep the most informative metadata when the same resource is found twice.
      if (!previous || (previous.quality === 'Original' && item.quality !== 'Original')) output.set(key, item);
    } catch (_) {}
  };

  // HLS/DASH manifests are tracked separately from direct MP4/MP3 files.
  // This only records URLs exposed by the page's DOM, public player APIs or
  // Resource Timing; it does not decrypt or bypass protected streams.
  const addStream = (raw, sourceName) => {
    try {
      if (!raw) return;
      const url = new URL(String(raw).replace(/\\\//g, '/'), document.baseURI);
      if (url.protocol !== 'http:' && url.protocol !== 'https:') return;
      const path = url.pathname.toLowerCase();
      const type = path.endsWith('.m3u8') ? 'HLS' : path.endsWith('.mpd') ? 'DASH' : '';
      if (!type) return;
      if (url.username || url.password) return;
      streamOutput.set(url.href, {
        url: url.href,
        type,
        source: sourceName || 'Recurso de página',
        displayName: pageTitle || 'Streaming detectado'
      });
    } catch (_) {}
  };

  // Standard HTML5 players, including sources added after the initial page load.
  document.querySelectorAll('video, audio').forEach(media => {
    const tagType = media.tagName.toLowerCase() === 'audio' ? 'Audio' : 'Vídeo';
    const attrs = ['data-src','data-video','data-file'];
    const mediaTitle = media.getAttribute('aria-label') || media.getAttribute('title') || media.getAttribute('data-title') || pageTitle;
    const poster = media.getAttribute('poster') || pageImage;
    attrs.forEach(attr => add(media.getAttribute(attr), media.getAttribute('type') || '', media.getAttribute('data-quality') || '', media.getAttribute('height') || media.videoHeight || 0, 'Reproductor HTML5', mediaTitle, poster));
    media.querySelectorAll('source').forEach(source => add(
      source.getAttribute('src') || source.getAttribute('data-src'),
      source.getAttribute('type') || media.getAttribute('type') || (tagType === 'Audio' ? 'audio/*' : 'video/*'),
      source.getAttribute('label') || source.getAttribute('data-quality') || source.getAttribute('data-res') || '',
      source.getAttribute('height') || source.getAttribute('data-height') || 0,
      'Reproductor HTML5', mediaTitle, poster
    ));
    add(media.currentSrc, media.getAttribute('type') || (tagType === 'Audio' ? 'audio/*' : 'video/*'), media.getAttribute('data-quality') || '', media.videoHeight || 0, 'Reproductor HTML5', mediaTitle, poster);
    add(media.getAttribute('src'), media.getAttribute('type') || '', media.getAttribute('data-quality') || '', media.videoHeight || 0, 'Reproductor HTML5', mediaTitle, poster);
  });

  // JW Player: use its public playlist API when the site exposes it.
  try {
    if (typeof window.jwplayer === 'function') {
      document.querySelectorAll('.jwplayer[id]').forEach(el => {
        try {
          const player = window.jwplayer(el.id);
          const item = player && player.getPlaylistItem && player.getPlaylistItem();
          (item && item.sources ? item.sources : []).forEach(source => {
            add(source.file, source.type || 'video/*', source.label || source.default || '', source.height || 0, 'JW Player', item.title || pageTitle, item.image || pageImage);
            addStream(source.file, 'JW Player');
          });
        } catch (_) {}
      });
    }
  } catch (_) {}

  // Video.js: currentSources() may list the quality variants made available by the page.
  try {
    if (window.videojs && typeof window.videojs.getPlayers === 'function') {
      Object.values(window.videojs.getPlayers()).forEach(player => {
        try {
          const sources = player && player.currentSources ? player.currentSources() : [];
          (sources || []).forEach(source => {
            add(source.src, source.type || 'video/*', source.label || source.resolution || '', source.height || 0, 'Video.js',
              player.el && player.el() && player.el().getAttribute('aria-label') || pageTitle,
              player.el && player.el() && player.el().querySelector('video') && player.el().querySelector('video').poster || pageImage);
            addStream(source.src, 'Video.js');
          });
          const levels = player && player.qualityLevels ? player.qualityLevels() : null;
          if (levels && typeof levels.length === 'number') {
            for (let i = 0; i < levels.length; i++) {
              const level = levels[i];
              if (level) {
                const sourceUrl = level.src || level.sources && level.sources[0] && level.sources[0].src;
                add(sourceUrl, level.type || 'video/*', level.label || '', level.height || 0, 'Video.js · calidad', pageTitle, pageImage);
                addStream(sourceUrl, 'Video.js · calidad');
              }
            }
          }
        } catch (_) {}
      });
    }
  } catch (_) {}

  // Additional source tags and common data-* attributes used by dynamic players.
  document.querySelectorAll('source[src], source[data-src]').forEach(source => {
    const owner = source.closest('video, audio');
    add(source.getAttribute('src') || source.getAttribute('data-src'),
      source.getAttribute('type') || '',
      source.getAttribute('label') || source.getAttribute('data-quality') || '',
      source.getAttribute('height') || source.getAttribute('data-height') || 0,
      'Fuente HTML', owner && (owner.getAttribute('title') || owner.getAttribute('aria-label')) || pageTitle,
      owner && owner.getAttribute('poster') || pageImage);
  });
  document.querySelectorAll('[data-video-url], [data-video], [data-file], [data-src], [data-mp4], [data-webm], [data-source]').forEach(el => {
    ['data-video-url','data-video','data-file','data-src','data-mp4','data-webm','data-source'].forEach(attr => {
      const raw = el.getAttribute(attr);
      if (raw) add(raw, el.getAttribute('type') || '', el.getAttribute('data-quality') || el.getAttribute('data-res') || '',
        el.getAttribute('data-height') || 0, 'Atributo del reproductor',
        el.getAttribute('title') || el.getAttribute('aria-label') || pageTitle,
        el.getAttribute('poster') || pageImage);
    });
  });

  // DPlayer exposes an options object in some pages. Read only publicly exposed
  // direct source URLs; blob URLs, manifests and protected streams are ignored.
  try {
    const dplayer = window.dp || window.dplayer;
    const options = dplayer && dplayer.options;
    const video = options && options.video;
    if (video) {
      add(video.url, video.type || '', '', 0, 'DPlayer', options.video.name || pageTitle, video.pic || pageImage);
      addStream(video.url, 'DPlayer');
      (video.quality || []).forEach(source => {
        add(source.url, video.type || '', source.name || '', source.height || 0,
          'DPlayer · calidad', options.video.name || pageTitle, video.pic || pageImage);
        addStream(source.url, 'DPlayer · calidad');
      });
    }
  } catch (_) {}

  // Some pages expose direct media links or native download attributes.
  document.querySelectorAll('a[href]').forEach(anchor => {
    const href = anchor.href || '';
    if (anchor.hasAttribute('download') || /\.(mp4|m4v|mov|webm|ogv|3gp|avi|mp3|m4a|aac|wav|ogg|opus|flac)(?:[?#]|$)/i.test(href)) {
      add(href, anchor.getAttribute('type') || '', anchor.getAttribute('data-quality') || anchor.textContent || '', 0, 'Enlace de página');
    }
  });

  // Resource Timing catches direct assets loaded by JavaScript-based players even
  // when they do not leave a visible <source> element in the DOM.
  try {
    performance.getEntriesByType('resource').forEach(entry => {
      add(entry.name, '', '', 0, 'Recurso de página');
    });
  } catch (_) {}

  // Direct media embedded as an iframe URL can be caught, but cross-origin frame
  // contents are intentionally not inspected.
  document.querySelectorAll('iframe[src]').forEach(frame => {
    add(frame.getAttribute('src'), frame.getAttribute('type') || '', '', 0, 'Marco integrado');
  });

  // Capture manifests exposed as attributes/links, script literals, or network resources.
  document.querySelectorAll('video, audio, source, iframe, a, [data-src], [data-file], [data-video-url], [data-source]').forEach(element => {
    ['src','href','data-src','data-file','data-video-url','data-source'].forEach(attr => {
      addStream(element.getAttribute(attr), element.tagName.toLowerCase());
    });
  });
  try {
    document.querySelectorAll('script').forEach(script => {
      const text = script.textContent || '';
      const pattern = /[A-Za-z0-9:/._?&=%-]+[.](?:m3u8|mpd)(?:[?][A-Za-z0-9:/._?&=%-]*)?/ig;
      let match;
      while ((match = pattern.exec(text)) !== null) addStream(match[0], 'JavaScript público');
    });
  } catch (_) {}
  try {
    performance.getEntriesByType('resource').forEach(entry => addStream(entry.name, 'Recurso de red'));
  } catch (_) {}

  // Inspect only same-origin iframe documents. Cross-origin player frames are never
  // traversed; their public network requests can still be observed by WebView callbacks.
  const visitedFrameWindows = new WeakSet();
  const resolveFrameUrl = (raw, frameBase) => {
    try {
      const url = new URL(String(raw), frameBase);
      return (url.protocol === 'http:' || url.protocol === 'https:') ? url.href : '';
    } catch (_) { return ''; }
  };
  const scanSameOriginFrame = (frame, depth) => {
    if (depth > 3) return;
    try {
      const frameDoc = frame.contentDocument;
      const frameWin = frame.contentWindow;
      if (!frameDoc || !frameWin || frameWin.location.origin !== window.location.origin) return;
      if (visitedFrameWindows.has(frameWin)) return;
      visitedFrameWindows.add(frameWin);

      const frameBase = frameDoc.baseURI || frameWin.location.href;
      const frameTitle =
        frameDoc.querySelector('meta[property="og:title"]')?.content ||
        frameDoc.title ||
        pageTitle;
      const framePoster =
        frameDoc.querySelector('meta[property="og:image"]')?.content ||
        frameDoc.querySelector('meta[name="twitter:image"]')?.content ||
        pageImage;
      const addFrame = (raw, mime, label, height, sourceName, name, poster) => {
        const absolute = resolveFrameUrl(raw, frameBase);
        if (absolute) add(absolute, mime, label, height, sourceName, name || frameTitle, poster || framePoster);
      };
      const addFrameStream = (raw, sourceName) => {
        const absolute = resolveFrameUrl(raw, frameBase);
        if (absolute) addStream(absolute, sourceName);
      };

      frameDoc.querySelectorAll('video, audio').forEach(media => {
        const isAudio = media.tagName.toLowerCase() === 'audio';
        const mediaName = media.getAttribute('aria-label') ||
          media.getAttribute('title') ||
          media.getAttribute('data-title') ||
          frameTitle;
        const poster = media.getAttribute('poster') || framePoster;
        ['src', 'data-src', 'data-video', 'data-file', 'data-video-url'].forEach(attr => {
          const raw = media.getAttribute(attr);
          addFrame(raw, media.getAttribute('type') || (isAudio ? 'audio/*' : 'video/*'),
            media.getAttribute('data-quality') || '', media.getAttribute('height') || media.videoHeight || 0,
            'Iframe · HTML5', mediaName, poster);
          addFrameStream(raw, 'Iframe · HTML5');
        });
        addFrame(media.currentSrc, media.getAttribute('type') || (isAudio ? 'audio/*' : 'video/*'),
          media.getAttribute('data-quality') || '', media.videoHeight || 0,
          'Iframe · HTML5', mediaName, poster);
        addFrameStream(media.currentSrc, 'Iframe · HTML5');
      });

      frameDoc.querySelectorAll('source[src], source[data-src]').forEach(source => {
        const raw = source.getAttribute('src') || source.getAttribute('data-src');
        addFrame(raw, source.getAttribute('type') || '', source.getAttribute('label') ||
          source.getAttribute('data-quality') || '', source.getAttribute('height') || '',
          'Iframe · source', frameTitle, framePoster);
        addFrameStream(raw, 'Iframe · source');
      });

      frameDoc.querySelectorAll('[data-video-url], [data-video], [data-file], [data-src], [data-mp4], [data-webm], [data-source]').forEach(el => {
        ['data-video-url', 'data-video', 'data-file', 'data-src', 'data-mp4', 'data-webm', 'data-source'].forEach(attr => {
          const raw = el.getAttribute(attr);
          if (!raw) return;
          addFrame(raw, el.getAttribute('type') || '',
            el.getAttribute('data-quality') || el.getAttribute('data-res') || '',
            el.getAttribute('data-height') || '', 'Iframe · atributo público',
            el.getAttribute('title') || el.getAttribute('aria-label') || frameTitle,
            el.getAttribute('poster') || framePoster);
          addFrameStream(raw, 'Iframe · atributo público');
        });
      });

      frameDoc.querySelectorAll('a[href]').forEach(anchor => {
        const href = anchor.href || '';
        if (anchor.hasAttribute('download') ||
            /\.(mp4|m4v|mov|webm|ogv|3gp|avi|mp3|m4a|aac|wav|ogg|opus|flac)(?:[?#]|$)/i.test(href)) {
          addFrame(href, anchor.getAttribute('type') || '',
            anchor.getAttribute('data-quality') || anchor.textContent || '', 0,
            'Iframe · enlace público', anchor.getAttribute('download') || frameTitle, framePoster);
        }
        addFrameStream(href, 'Iframe · enlace público');
      });

      // Read only documented player source lists made public by this same-origin frame.
      try {
        if (typeof frameWin.jwplayer === 'function') {
          frameDoc.querySelectorAll('.jwplayer[id]').forEach(el => {
            try {
              const player = frameWin.jwplayer(el.id);
              const item = player && player.getPlaylistItem && player.getPlaylistItem();
              (item && item.sources ? item.sources : []).forEach(source => {
                addFrame(source.file, source.type || 'video/*', source.label || '',
                  source.height || 0, 'Iframe · JW Player', item.title || frameTitle, item.image || framePoster);
                addFrameStream(source.file, 'Iframe · JW Player');
              });
            } catch (_) {}
          });
        }
      } catch (_) {}
      try {
        if (frameWin.videojs && typeof frameWin.videojs.getPlayers === 'function') {
          Object.values(frameWin.videojs.getPlayers()).forEach(player => {
            try {
              (player && player.currentSources ? player.currentSources() : []).forEach(source => {
                addFrame(source.src, source.type || 'video/*', source.label || source.resolution || '',
                  source.height || 0, 'Iframe · Video.js', frameTitle, framePoster);
                addFrameStream(source.src, 'Iframe · Video.js');
              });
            } catch (_) {}
          });
        }
      } catch (_) {}
      try {
        const dp = frameWin.dp || frameWin.dplayer;
        const video = dp && dp.options && dp.options.video;
        if (video) {
          addFrame(video.url, video.type || '', '', 0, 'Iframe · DPlayer', dp.options.video.name || frameTitle, video.pic || framePoster);
          addFrameStream(video.url, 'Iframe · DPlayer');
          (video.quality || []).forEach(source => {
            addFrame(source.url, video.type || '', source.name || '', source.height || 0,
              'Iframe · DPlayer calidad', frameTitle, video.pic || framePoster);
            addFrameStream(source.url, 'Iframe · DPlayer calidad');
          });
        }
      } catch (_) {}

      try {
        frameWin.performance.getEntriesByType('resource').forEach(entry => {
          addFrame(entry.name, '', '', 0, 'Iframe · recurso público', frameTitle, framePoster);
          addFrameStream(entry.name, 'Iframe · recurso de red');
        });
      } catch (_) {}

      frameDoc.querySelectorAll('iframe').forEach(child => scanSameOriginFrame(child, depth + 1));
    } catch (_) {
      // Cross-origin and sandboxed frames are intentionally skipped.
    }
  };
  document.querySelectorAll('iframe').forEach(frame => scanSameOriginFrame(frame, 1));

  return {
    html: (document.documentElement?.outerHTML || '').slice(0, 600000),
    media: Array.from(output.values()).slice(0, 20),
    streams: Array.from(streamOutput.values()).slice(0, 20)
  };
})()"""

private fun scanPageMedia(
    webView: WebView?,
    onDetected: (List<MediaCandidate>) -> Unit,
    onStreamsDetected: (List<StreamCandidate>) -> Unit = {}
) {
    if (webView == null) {
        onDetected(emptyList())
        onStreamsDetected(emptyList())
        return
    }
    val pageUrl = webView.url.orEmpty()
    try {
        webView.evaluateJavascript(MEDIA_SCAN_SCRIPT) { raw ->
            val runtimeCandidates = mutableListOf<ExtractedMediaResource>()
            val runtimeStreams = mutableListOf<StreamCandidate>()
            val html = runCatching {
                val payload = JSONObject(raw ?: "{}")
                val htmlSnapshot = payload.optString("html").take(600_000)
                val media = payload.optJSONArray("media") ?: JSONArray()
                val streams = payload.optJSONArray("streams") ?: JSONArray()
                for (index in 0 until streams.length()) {
                    val item = streams.optJSONObject(index) ?: continue
                    val streamUrl = item.optString("url")
                    if (streamUrl.isBlank()) continue
                    StreamManifestDetector.fromUrl(
                        rawUrl = streamUrl,
                        baseUrl = pageUrl,
                        source = item.optString("source").ifBlank { "Recurso de página" },
                        displayName = item.optString("displayName").ifBlank { webView.title.orEmpty() }
                    )?.let(runtimeStreams::add)
                }
                for (index in 0 until media.length()) {
                    val item = media.optJSONObject(index) ?: continue
                    val url = item.optString("url")
                    if (url.isBlank()) continue
                    runtimeCandidates += ExtractedMediaResource(
                        url = url,
                        mimeType = item.optString("mimeType"),
                        quality = item.optString("quality").ifBlank { "Original" },
                        mediaType = item.optString("mediaType").ifBlank { "Vídeo" },
                        extension = item.optString("extension"),
                        source = item.optString("source").ifBlank { "Página web" },
                        displayName = item.optString("displayName"),
                        thumbnailUrl = item.optString("thumbnailUrl")
                    )
                }
                htmlSnapshot
            }.getOrElse {
                // A navigation may replace the page before JavaScript returns.
                onDetected(emptyList())
                onStreamsDetected(emptyList())
                return@evaluateJavascript
            }

            onStreamsDetected(
                mergeStreamCandidates(
                    StreamManifestDetector.extract(pageUrl, html),
                    runtimeStreams
                )
            )

            val extracted = MediaExtractorRegistry.extract(
                MediaExtractionContext(
                    pageUrl = pageUrl,
                    html = html,
                    runtimeCandidates = runtimeCandidates
                ),
                limit = 40
            )
            val candidates = extracted.mapNotNull { item ->
                mediaCandidateFromDirectUrl(
                    rawUrl = item.url,
                    mimeType = item.mimeType,
                    quality = item.quality,
                    source = item.source,
                    displayName = item.displayName,
                    thumbnailUrl = item.thumbnailUrl
                )
            }
            onDetected(candidates.distinctBy { it.url }.take(40))
        }
    } catch (_: Exception) {
        onDetected(emptyList())
        onStreamsDetected(emptyList())
    }
}

private fun mergeStreamCandidates(
    existing: List<StreamCandidate>,
    incoming: List<StreamCandidate>
): List<StreamCandidate> {
    val merged = LinkedHashMap<String, StreamCandidate>()
    (existing + incoming).forEach { candidate -> merged.putIfAbsent(candidate.url, candidate) }
    return merged.values.toList().takeLast(12)
}

private fun mergeMediaCandidates(
    existing: List<MediaCandidate>,
    incoming: List<MediaCandidate>
): List<MediaCandidate> {
    val merged = LinkedHashMap<String, MediaCandidate>()
    (existing + incoming).forEach { candidate ->
        val previous = merged[candidate.url]
        merged[candidate.url] = if (previous != null && previous.quality != "Original" && candidate.quality == "Original") previous else candidate
    }
    return merged.values.toList().takeLast(20)
}

private fun mediaCandidateFromDirectUrl(
    rawUrl: String,
    mimeType: String = "",
    quality: String = "",
    source: String = "Página web",
    displayName: String = "",
    thumbnailUrl: String = ""
): MediaCandidate? {
    val uri = try { Uri.parse(rawUrl) } catch (_: Exception) { return null }
    if (uri.scheme !in setOf("http", "https")) return null
    val extension = uri.lastPathSegment.orEmpty().substringAfterLast('.', "").lowercase()
    if (extension in setOf("m3u8", "mpd", "ts", "m4s", "ism", "isml") ||
        rawUrl.startsWith("blob:", true) || rawUrl.startsWith("data:", true)) return null
    val videoExtensions = setOf("mp4", "m4v", "mov", "webm", "ogv", "3gp", "3g2", "avi", "mkv", "flv", "wmv", "mpeg", "mpg", "m2v")
    val audioExtensions = setOf("mp3", "m4a", "m4b", "aac", "wav", "ogg", "oga", "opus", "flac", "wma", "aif", "aiff", "amr", "mid", "midi", "caf", "weba")
    val mime = mimeType.substringBefore(';').trim().lowercase()
    val isAudio = extension in audioExtensions || mime.startsWith("audio/")
    val isVideo = extension in videoExtensions || mime.startsWith("video/")
    if (!isAudio && !isVideo) return null
    val inferredMime = when (extension) {
        "mp4", "m4v", "m4a" -> if (isAudio) "audio/mp4" else "video/mp4"
        "mov" -> "video/quicktime"
        "mkv" -> "video/x-matroska"
        "flv" -> "video/x-flv"
        "wmv" -> "video/x-ms-wmv"
        "webm" -> if (isAudio) "audio/webm" else "video/webm"
        "mp3" -> "audio/mpeg"
        "aac" -> "audio/aac"
        "wav" -> "audio/wav"
        "ogg", "oga" -> "audio/ogg"
        "opus" -> "audio/opus"
        "flac" -> "audio/flac"
        else -> mime
    }
    val qualityMatch = Regex("(?:^|[^0-9])(4320|2160|1440|1080|720|576|480|360|240)p?(?:[^0-9]|$)", RegexOption.IGNORE_CASE).find(quality.ifBlank { rawUrl })
    val qualityLabel = qualityMatch?.groupValues?.getOrNull(1)?.let { "${it}p" } ?: quality.ifBlank { "Original" }
    val resolvedExtension = extension.ifBlank {
        when (mime) {
            "video/mp4" -> "mp4"
            "video/webm" -> "webm"
            "video/quicktime" -> "mov"
            "audio/mpeg" -> "mp3"
            "audio/mp4" -> "m4a"
            "audio/wav", "audio/x-wav" -> "wav"
            "audio/ogg" -> "ogg"
            "audio/aac" -> "aac"
            "audio/flac" -> "flac"
            else -> if (isAudio) "audio" else "video"
        }
    }
    return MediaCandidate(
        url = rawUrl,
        mimeType = inferredMime,
        quality = qualityLabel,
        mediaType = if (isAudio) "Audio" else "Vídeo",
        extension = resolvedExtension,
        source = source.ifBlank { uri.host ?: "Página web" },
        displayName = displayName.ifBlank { URLUtil.guessFileName(rawUrl, null, inferredMime).ifBlank { if (isAudio) "Audio detectado" else "Vídeo detectado" } },
        thumbnailUrl = thumbnailUrl.takeIf { it.startsWith("https://", true) }.orEmpty()
    )
}

private fun openDownloadedFile(context: Context, manager: DownloadManager, item: DownloadItem) {
    try {
        val uri = manager.getUriForDownloadedFile(item.id)
            ?: item.localUri?.let { Uri.parse(it) }
            ?: throw IllegalStateException("El archivo local no está disponible.")
        val reportedMime = item.mimeType.trim()
        val mime = if (reportedMime.isNotBlank() && reportedMime != "application/octet-stream") reportedMime else when (classifyFile(item.title, item.mimeType).kind) {
            FileKind.VIDEO -> "video/*"
            FileKind.AUDIO -> "audio/*"
            FileKind.IMAGE -> "image/*"
            FileKind.DOCUMENT -> if (item.title.endsWith(".pdf", true)) "application/pdf" else "text/*"
            FileKind.ARCHIVE -> "application/zip"
            FileKind.APK -> "application/vnd.android.package-archive"
            FileKind.CODE -> "text/plain"
            else -> "application/octet-stream"
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        android.widget.Toast.makeText(context, e.localizedMessage ?: "No se pudo abrir el archivo.", android.widget.Toast.LENGTH_SHORT).show()
    }
}

private fun queryDownloads(manager: DownloadManager): List<DownloadItem> {
    val result = mutableListOf<DownloadItem>()
    val cursor = try { manager.query(DownloadManager.Query()) } catch (_: Exception) { null } ?: return result
    cursor.use { c ->
        val idCol = c.getColumnIndex(DownloadManager.COLUMN_ID)
        val titleCol = c.getColumnIndex(DownloadManager.COLUMN_TITLE)
        val descCol = c.getColumnIndex(DownloadManager.COLUMN_DESCRIPTION)
        val mimeCol = c.getColumnIndex(DownloadManager.COLUMN_MEDIA_TYPE)
        val statusCol = c.getColumnIndex(DownloadManager.COLUMN_STATUS)
        val bytesCol = c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
        val totalCol = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
        val uriCol = c.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
        val reasonCol = c.getColumnIndex(DownloadManager.COLUMN_REASON)
        while (c.moveToNext()) {
            result += DownloadItem(
                id = if (idCol >= 0) c.getLong(idCol) else 0L,
                title = if (titleCol >= 0) c.getString(titleCol).orEmpty() else "Archivo",
                description = if (descCol >= 0) c.getString(descCol).orEmpty() else "",
                mimeType = if (mimeCol >= 0) c.getString(mimeCol).orEmpty() else "",
                status = if (statusCol >= 0) c.getInt(statusCol) else -1,
                bytes = if (bytesCol >= 0) c.getLong(bytesCol) else 0L,
                total = if (totalCol >= 0) c.getLong(totalCol) else -1L,
                localUri = if (uriCol >= 0) c.getString(uriCol) else null,
                reason = if (reasonCol >= 0) c.getInt(reasonCol) else 0
            )
        }
    }
    return result.sortedByDescending { it.id }
}



private fun uniqueDownloadName(manager: DownloadManager, suggestedName: String): String {
    val baseName = suggestedName.trim().ifBlank { "archivo_descargado" }
    val existing = queryDownloads(manager).map { it.title.lowercase() }.toHashSet()
    if (baseName.lowercase() !in existing) return baseName

    val extension = baseName.substringAfterLast('.', "").takeIf { it.isNotBlank() && it.length <= 8 }
    val stem = if (extension == null) baseName else baseName.removeSuffix(".$extension")
    for (index in 2..999) {
        val candidate = if (extension == null) "$stem ($index)" else "$stem ($index).$extension"
        if (candidate.lowercase() !in existing) return candidate
    }
    return "${System.currentTimeMillis()}_$baseName"
}

private fun applyDownloadNetworkPolicy(context: Context, request: DownloadManager.Request) {
    val wifiOnly = context.getSharedPreferences("nexa_downloads", Context.MODE_PRIVATE)
        .getBoolean("wifi_only", false)
    val allowedNetworks = if (wifiOnly) {
        DownloadManager.Request.NETWORK_WIFI
    } else {
        DownloadManager.Request.NETWORK_WIFI or DownloadManager.Request.NETWORK_MOBILE
    }
    request.setAllowedNetworkTypes(allowedNetworks)
    // The transport selector enforces Wi-Fi-only mode; metered Wi-Fi remains allowed.
    request.setAllowedOverMetered(true)
    request.setAllowedOverRoaming(false)
}

private fun buildPageMediaFileName(pageTitle: String, candidate: MediaCandidate): String {
    val rawTitle = pageTitle.ifBlank { candidate.displayName }.trim()
    val sourceText = "$rawTitle ${candidate.displayName}".lowercase(java.util.Locale.ROOT)
    val languageTag = when {
        Regex("""\b(doblaje|doblada|dub(?:bed)?)\b.*\b(español|espanol|castellano|spanish)\b|\b(español|espanol|castellano|spanish)\b.*\b(doblaje|doblada|dub(?:bed)?)\b""")
            .containsMatchIn(sourceText) -> "[Doblaje Español]"
        Regex("""\b(sub(?:titulada|titulos|titled)?|sub español|sub esp)\b""")
            .containsMatchIn(sourceText) -> "[Sub Español]"
        Regex("""\b(latino|latin spanish|audio latino)\b""").containsMatchIn(sourceText) -> "[Audio Latino]"
        else -> "[Vídeo]"
    }
    val episode = Regex("""(?i)(?:s\d{1,2}e|episode|episodio|ep|capítulo|capitulo|cap)[ ._-]*0?(\d{1,3})""")
        .find(sourceText)?.groupValues?.getOrNull(1)?.toIntOrNull()
    val safeTitle = rawTitle.map { character ->
        if (
            character == '/' || character == '\\' || character == ':' ||
            character == '*' || character == '?' || character == '"' ||
            character == '<' || character == '>' || character == '|'
        ) ' ' else character
    }.joinToString("")
    val cleanTitle = safeTitle
        .replace(Regex("""(?i)\b(episode|episodio|ep|capítulo|capitulo|cap)\s*0?\d{1,3}.*$"""), "")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(100)
        .ifBlank { "Descarga Nexa" }
    val quality = candidate.quality.takeIf { it.matches(Regex("\\d{3,4}p")) }?.let { " $it" }.orEmpty()
    val episodePart = episode?.let { " - Capítulo ${it.toString().padStart(2, '0')}" }.orEmpty()
    val extension = candidate.extension.takeIf { it.matches(Regex("[a-z0-9]{2,6}")) } ?: "mp4"
    return "$languageTag $cleanTitle$episodePart$quality.$extension"
}

private fun buildAnimeEpisodeFileName(seriesTitle: String, file: AnimeDownloadFile): String {
    val sourceText = "${file.fileName} ${file.itemTitle}".lowercase(java.util.Locale.ROOT)
    val languageTag = when {
        Regex("""\b(doblaje|doblada|dub(?:bed)?)\b.*\b(español|espanol|castellano|spanish)\b|\b(español|espanol|castellano|spanish)\b.*\b(doblaje|doblada|dub(?:bed)?)\b""")
            .containsMatchIn(sourceText) -> "[Doblaje Español]"
        Regex("""\b(sub(?:titulada|titulos|titled)?|sub español|sub esp)\b""").containsMatchIn(sourceText) -> "[Sub Español]"
        Regex("""\b(latino|latin spanish|audio latino)\b""").containsMatchIn(sourceText) -> "[Audio Latino]"
        else -> "[Anime]"
    }
    val safeTitle = seriesTitle.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().ifBlank { "Anime" }
    val episode = file.episodeNumber
    val extension = file.fileName.substringAfterLast('.', "").takeIf { it.length in 2..8 }
    return if (episode != null) {
        val base = "$languageTag $safeTitle - Capítulo ${episode.toString().padStart(2, '0')}"
        if (extension != null) "$base.$extension" else base
    } else {
        "$languageTag $safeTitle - ${file.displayName}"
    }
}

private fun enqueueWebDownload(
    context: Context,
    manager: DownloadManager,
    url: String,
    userAgent: String?,
    contentDisposition: String?,
    mimeType: String?,
    cookie: String?,
    referer: String?
): String {
    require(url.startsWith("https://", true) || url.startsWith("http://", true)) {
        "La página entregó una dirección de descarga no compatible."
    }
    val suggestedName = URLUtil.guessFileName(url, contentDisposition, mimeType)
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .ifBlank { "archivo_descargado" }
    val host = Uri.parse(url).host ?: "sitio web"
    return ResumableDownloadEngine.enqueue(
        context = context,
        url = url,
        suggestedFileName = suggestedName,
        mimeType = mimeType.orEmpty(),
        description = "Desde $host",
        userAgent = userAgent.orEmpty(),
        referer = referer.orEmpty(),
        cookie = cookie.orEmpty()
    )
}

private fun isLikelyDownloadUrl(url: String): Boolean {
    val path = Uri.parse(url).lastPathSegment?.lowercase().orEmpty()
    return path.substringAfterLast('.', "") in setOf(
        "pdf", "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz", "zst", "iso",
        "apk", "xapk", "apks", "aab", "exe", "dmg",
        "mp3", "m4a", "m4b", "aac", "wav", "ogg", "oga", "opus", "flac", "wma", "aif", "aiff", "amr",
        "mp4", "m4v", "mov", "mkv", "webm", "ogv", "3gp", "3g2", "avi", "flv", "wmv", "mpeg", "mpg",
        "jpg", "jpeg", "png", "gif", "webp", "svg", "bmp", "heic", "heif", "avif", "tif", "tiff",
        "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "rtf", "odt", "ods", "odp", "epub",
        "html", "htm", "css", "js", "mjs", "json", "xml", "kt", "java", "py", "sql", "yaml", "yml", "toml", "gradle", "properties"
    )
}

private fun enqueueDirectDownload(context: Context, manager: DownloadManager, rawUrl: String, callback: (String) -> Unit) {
    val trimmed = rawUrl.trim()
    if (!looksLikeUrl(trimmed)) {
        callback("Introduce un enlace http o https válido.")
        return
    }
    val url = normalizeUrl(trimmed)
    val parsed = Uri.parse(url)
    if (parsed.scheme !in setOf("http", "https") || parsed.host.isNullOrBlank()) {
        callback("El enlace no es una dirección HTTP o HTTPS válida.")
        return
    }
    try {
        val suggestedName = URLUtil.guessFileName(url, null, null)
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .ifBlank { "archivo_descargado" }
        val filename = ResumableDownloadEngine.enqueue(
            context = context,
            url = url,
            suggestedFileName = suggestedName,
            description = "Enlace manual · ${parsed.host ?: "descarga directa"}"
        )
        callback("Descarga añadida a la cola: $filename")
    } catch (e: Exception) {
        callback("No se pudo iniciar: ${e.localizedMessage ?: "error"}")
    }
}

internal fun callAiEndpoint(
    endpoint: String,
    model: String,
    apiKey: String,
    prompt: String,
    systemPrompt: String = "Responde en español de forma clara. No inventes fuentes ni datos."
): Result<String> {
    if (endpoint.isBlank() || model.isBlank() || apiKey.isBlank()) {
        return Result.failure(IllegalStateException("Configura la URL, el modelo y la clave API desde Mi perfil para activar la IA."))
    }
    var connection: HttpURLConnection? = null
    return try {
        connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 45000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
            if (URL(endpoint).host.equals("openrouter.ai", ignoreCase = true) ||
                URL(endpoint).host.endsWith(".openrouter.ai", ignoreCase = true)
            ) {
                setRequestProperty("HTTP-Referer", "https://github.com/luisangex3/NexaApk")
                setRequestProperty("X-OpenRouter-Title", "Nexa Android")
            }
        }
        val body = JSONObject()
            .put("model", model)
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", systemPrompt))
                .put(JSONObject().put("role", "user").put("content", prompt)))
        connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val response = stream.bufferedReader().use { it.readText() }
        if (code !in 200..299) {
            val message = try { JSONObject(response).optJSONObject("error")?.optString("message") } catch (_: Exception) { null }
            throw IllegalStateException(message?.takeIf { it.isNotBlank() } ?: "El proveedor respondió HTTP $code.")
        }
        val json = JSONObject(response)
        val content = json.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content")
        if (content.isBlank()) throw IllegalStateException("La respuesta de la IA llegó vacía.")
        Result.success(content)
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.localizedMessage ?: "No se pudo conectar con el proveedor de IA."))
    } finally {
        connection?.disconnect()
    }
}

private fun looksLikeUrl(value: String): Boolean =
    value.startsWith("https://", true) || value.startsWith("http://", true) ||
        (value.contains('.') && !value.contains(' ') && value.substringAfterLast('.').length in 2..12)

private fun normalizeUrl(value: String): String =
    if (value.startsWith("http://", true) || value.startsWith("https://", true)) value else "https://$value"

private fun formatBytes(bytes: Long): String {
    if (bytes < 0) return "—"
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var amount = bytes.toDouble()
    var index = -1
    do { amount /= 1024.0; index++ } while (amount >= 1024 && index < units.lastIndex)
    return "${DecimalFormat("0.##").format(amount)} ${units[index]}"
}

