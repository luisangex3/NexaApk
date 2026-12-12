package com.nexa.browser

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Environment
import androidx.core.app.NotificationCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.offline.DefaultDownloadIndex
import androidx.media3.exoplayer.offline.DefaultDownloaderFactory
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadCursor
import androidx.media3.exoplayer.offline.DownloadHelper
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.offline.Downloader
import androidx.media3.exoplayer.offline.DownloaderFactory
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Scheduler
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal enum class StreamManifestType(val extension: String, val mimeType: String, val label: String) {
    HLS("m3u8", MimeTypes.APPLICATION_M3U8, "HLS"),
    DASH("mpd", MimeTypes.APPLICATION_MPD, "DASH")
}

internal data class StreamCandidate(
    val url: String,
    val type: StreamManifestType,
    val source: String = "Página web",
    val displayName: String = "Streaming detectado"
)

internal object StreamManifestDetector {
    fun fromUrl(
        rawUrl: String,
        baseUrl: String,
        source: String = "Página web",
        displayName: String = "Streaming detectado"
    ): StreamCandidate? {
        val input = rawUrl.trim()
        if (input.isBlank() || input.startsWith("blob:", true) || input.startsWith("data:", true)) return null
        val resolved = runCatching { URI(baseUrl).resolve(URI(input)).normalize() }.getOrNull() ?: return null
        if (resolved.scheme !in setOf("http", "https") || resolved.host.isNullOrBlank()) return null
        val extension = resolved.path.orEmpty().substringAfterLast('.', "").lowercase(Locale.ROOT)
        val type = StreamManifestType.entries.firstOrNull { it.extension == extension } ?: return null
        return StreamCandidate(
            url = resolved.toASCIIString(),
            type = type,
            source = source.ifBlank { resolved.host.orEmpty() },
            displayName = displayName.ifBlank { "Streaming ${type.label}" }
        )
    }

    fun extract(pageUrl: String, html: String): List<StreamCandidate> {
        if (pageUrl.isBlank() || html.isBlank()) return emptyList()
        val document = org.jsoup.Jsoup.parse(html, pageUrl)
        val pageTitle = document.selectFirst("meta[property='og:title']")?.attr("content")
            ?.takeIf { it.isNotBlank() } ?: document.title().ifBlank { "Streaming detectado" }
        val result = LinkedHashMap<String, StreamCandidate>()

        val scriptLiteralPattern = Regex("""["']([^"']+)["']""")
        val manifestValuePattern = Regex(
            """(?i)^(?:(?:https?:)?//|/|(?:\.\.?/)+)?[A-Za-z0-9._~:/?&=%+-]+?[.](?:m3u8|mpd)(?:[?][A-Za-z0-9._~:/?&=%+-]*)?(?:#[A-Za-z0-9._~:/?&=%+-]*)?$"""
        )
        document.select("script").forEach { script ->
            val scriptText = script.data().ifBlank { script.html() }
            scriptLiteralPattern.findAll(scriptText).forEach literalLoop@ { literal ->
                val raw = literal.groupValues[1].trim().replace("\\/", "/")
                if (!manifestValuePattern.matches(raw)) return@literalLoop
                fromUrl(
                    rawUrl = raw,
                    baseUrl = pageUrl,
                    source = "JavaScript público",
                    displayName = pageTitle
                )?.let { result.putIfAbsent(it.url, it) }
            }
        }

        document.select("video[src], audio[src], source[src], iframe[src], a[href], [data-src], [data-file], [data-video-url]").forEach { element ->
            val candidates = listOf(
                "src" to element.attr("src"),
                "href" to element.attr("href"),
                "data-src" to element.attr("data-src"),
                "data-file" to element.attr("data-file"),
                "data-video-url" to element.attr("data-video-url")
            )
            candidates.forEach candidateLoop@ { (attribute, raw) ->
                if (raw.isBlank()) return@candidateLoop
                val item = fromUrl(
                    rawUrl = raw,
                    baseUrl = pageUrl,
                    source = when {
                        element.tagName() == "iframe" -> "Reproductor integrado"
                        element.tagName() == "source" || element.tagName() == "video" || element.tagName() == "audio" -> "Reproductor HTML5"
                        attribute.startsWith("data-") -> "Atributo del reproductor"
                        else -> "Enlace de página"
                    },
                    displayName = element.attr("title").ifBlank { pageTitle }
                ) ?: return@candidateLoop
                result.putIfAbsent(item.url, item)
            }
        }
        return result.values.take(12)
    }
}

@UnstableApi
internal data class Media3StreamDownload(
    val id: String,
    val title: String,
    val url: String,
    val type: String,
    val state: Int,
    val percent: Float,
    val bytesDownloaded: Long,
    val failureReason: Int,
    val stopReason: Int
) {
    val isCompleted: Boolean get() = state == Download.STATE_COMPLETED
    val isFailed: Boolean get() = state == Download.STATE_FAILED
    val isDownloading: Boolean get() = state == Download.STATE_DOWNLOADING || state == Download.STATE_QUEUED
    val isPaused: Boolean get() = state == Download.STATE_STOPPED || stopReason != Download.STOP_REASON_NONE
}

/**
 * On-device HLS/DASH offline downloads. Only ordinary public manifests are supported.
 * Manifests that advertise encryption keys or DRM ContentProtection are rejected.
 * No cookies are persisted; request metadata stores only the title, user agent and page URL.
 */
@UnstableApi
internal object NexaMedia3DownloadEngine {
    private const val CHANNEL_ID = "nexa_stream_downloads"
    private const val NOTIFICATION_ID = 823
    private const val SCHEDULER_JOB_ID = 824
    private const val MAX_MANIFEST_BYTES = 2 * 1024 * 1024
    private const val MAX_HLS_CHILD_PLAYLISTS = 12
    private const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/132.0.0.0 Mobile Safari/537.36"

    private data class Resources(
        val databaseProvider: StandaloneDatabaseProvider,
        val downloadIndex: DefaultDownloadIndex,
        val cache: SimpleCache,
        val downloadManager: DownloadManager,
        val executor: ExecutorService
    )

    private val lock = Any()
    @Volatile private var resources: Resources? = null
    private val validatorClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun resources(context: Context): Resources {
        resources?.let { return it }
        synchronized(lock) {
            resources?.let { return it }
            val app = context.applicationContext
            val databaseProvider = StandaloneDatabaseProvider(app)
            val cacheDirectory = File(
                app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: app.filesDir,
                "NexaOfflineStreaming"
            ).apply { mkdirs() }
            val cache = SimpleCache(cacheDirectory, NoOpCacheEvictor(), databaseProvider)
            val downloadIndex = DefaultDownloadIndex(databaseProvider, "nexa_streams")
            val executor = Executors.newFixedThreadPool(3)

            val downloaderFactory = DownloaderFactory { request ->
                val metadata = decodeMetadata(request.data)
                val upstream = createHttpDataSourceFactory(metadata)
                val cacheDataSourceFactory = CacheDataSource.Factory()
                    .setCache(cache)
                    .setUpstreamDataSourceFactory(upstream)
                    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                DefaultDownloaderFactory(cacheDataSourceFactory, executor).createDownloader(request)
            }
            val manager = DownloadManager(app, downloadIndex, downloaderFactory).apply {
                maxParallelDownloads = 2
                minRetryCount = 5
            }
            return Resources(databaseProvider, downloadIndex, cache, manager, executor).also { resources = it }
        }
    }

    fun getDownloadManager(context: Context): DownloadManager = resources(context).downloadManager

    fun enqueue(
        context: Context,
        candidate: StreamCandidate,
        pageUrl: String,
        userAgent: String,
        onResult: (Result<String>) -> Unit
    ) {
        val app = context.applicationContext
        val metadata = JSONObject()
            .put("title", candidate.displayName)
            .put("pageUrl", pageUrl)
            .put("userAgent", userAgent.ifBlank { DEFAULT_USER_AGENT })
            .put("type", candidate.type.label)
        val metadataBytes = metadata.toString().toByteArray(Charsets.UTF_8)
        val id = stableId(candidate.url)

        // Preflight on an I/O thread so a DRM/encrypted manifest is never handed to
        // the offline downloader. This check does not attempt to retrieve keys.
        ResourcesHolder.ioExecutor.execute {
            try {
                validateManifest(candidate, userAgent.ifBlank { DEFAULT_USER_AGENT }, pageUrl)
                val httpFactory = createHttpDataSourceFactory(metadata)
                val item = MediaItem.Builder()
                    .setMediaId(id)
                    .setUri(candidate.url)
                    .setMimeType(candidate.type.mimeType)
                    .build()
                val helper = DownloadHelper.Factory()
                    .setDataSourceFactory(httpFactory)
                    .setRenderersFactory(DefaultRenderersFactory(app))
                    .create(item)
                helper.prepare(object : DownloadHelper.Callback {
                    override fun onPrepared(helper: DownloadHelper, tracksInfoAvailable: Boolean) {
                        try {
                            if (!tracksInfoAvailable) {
                                throw IOException("El manifiesto no publicó pistas descargables.")
                            }
                            val request = helper.getDownloadRequest(id, metadataBytes)
                            DownloadService.sendAddDownload(
                                app,
                                NexaMediaDownloadService::class.java,
                                request,
                                true
                            )
                            onResult(Result.success(id))
                        } catch (error: Exception) {
                            onResult(Result.failure(error))
                        } finally {
                            helper.release()
                        }
                    }

                    override fun onPrepareError(helper: DownloadHelper, error: IOException) {
                        helper.release()
                        onResult(Result.failure(error))
                    }
                })
            } catch (error: Exception) {
                onResult(Result.failure(error))
            }
        }
    }

    fun list(context: Context): List<Media3StreamDownload> {
        val index = resources(context).downloadIndex
        val cursor: DownloadCursor = index.getDownloads()
        return cursor.use {
            val result = ArrayList<Media3StreamDownload>(cursor.count)
            while (cursor.moveToNext()) {
                val download = cursor.download
                val metadata = decodeMetadata(download.request.data)
                result += Media3StreamDownload(
                    id = download.request.id,
                    title = metadata.optString("title").ifBlank { download.request.id },
                    url = download.request.uri.toString(),
                    type = metadata.optString("type").ifBlank { "HLS/DASH" },
                    state = download.state,
                    percent = download.percentDownloaded,
                    bytesDownloaded = download.bytesDownloaded,
                    failureReason = download.failureReason,
                    stopReason = download.stopReason
                )
            }
            result.sortedByDescending { it.id }
        }
    }

    fun pause(context: Context, id: String) {
        DownloadService.sendSetStopReason(
            context,
            NexaMediaDownloadService::class.java,
            id,
            1,
            true
        )
    }

    fun resume(context: Context, id: String) {
        DownloadService.sendSetStopReason(
            context,
            NexaMediaDownloadService::class.java,
            id,
            Download.STOP_REASON_NONE,
            true
        )
    }

    fun retry(context: Context, id: String) {
        val download = resources(context).downloadIndex.getDownload(id) ?: return
        DownloadService.sendAddDownload(
            context,
            NexaMediaDownloadService::class.java,
            download.request,
            true
        )
    }

    fun remove(context: Context, id: String) {
        DownloadService.sendRemoveDownload(context, NexaMediaDownloadService::class.java, id, true)
    }

    private fun validateManifest(candidate: StreamCandidate, userAgent: String, pageUrl: String) {
        val visited = HashSet<String>()
        val pending = ArrayDeque<String>()
        pending.add(candidate.url)
        var inspected = 0
        while (pending.isNotEmpty() && inspected < MAX_HLS_CHILD_PLAYLISTS) {
            val url = pending.removeFirst()
            if (!visited.add(url)) continue
            inspected++
            val content = fetchManifest(url, userAgent, pageUrl)
            when (candidate.type) {
                StreamManifestType.HLS -> {
                    if (!content.trimStart().startsWith("#EXTM3U")) {
                        throw IOException("El archivo no contiene un manifiesto HLS válido.")
                    }
                    val encryptedKey = Regex(
                        "(?im)^#EXT-X-(?:SESSION-)?KEY:(?![^\\r\\n]*METHOD=NONE)[^\\r\\n]*"
                    ).containsMatchIn(content)
                    if (encryptedKey || content.contains("skd://", true) ||
                        content.contains("com.apple.streamingkeydelivery", true) ||
                        content.contains("widevine", true) || content.contains("playready", true)
                    ) {
                        throw IOException("Nexa no descarga listas HLS que declaren claves o cifrado.")
                    }
                    val childUrls = extractHlsChildPlaylists(content, url)
                    childUrls.forEach { if (it !in visited && pending.size < MAX_HLS_CHILD_PLAYLISTS) pending.add(it) }
                }
                StreamManifestType.DASH -> {
                    if (!content.contains("<MPD", true)) {
                        throw IOException("El archivo no contiene un manifiesto DASH válido.")
                    }
                    if (content.contains("<ContentProtection", true) ||
                        content.contains("widevine", true) || content.contains("playready", true) ||
                        content.contains("urn:uuid:", true) || content.contains("skd://", true)
                    ) {
                        throw IOException("Nexa no descarga manifiestos DASH que declaren protección DRM.")
                    }
                }
            }
        }
        if (candidate.type == StreamManifestType.HLS && inspected >= MAX_HLS_CHILD_PLAYLISTS && pending.isNotEmpty()) {
            throw IOException("El manifiesto HLS contiene demasiadas listas enlazadas para verificarlas con seguridad.")
        }
    }

    private fun fetchManifest(url: String, userAgent: String, pageUrl: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/vnd.apple.mpegurl, application/dash+xml, text/plain, */*")
            .apply {
                pageUrl.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
                    ?.let { header("Referer", it) }
            }
            .build()
        validatorClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("El servidor del manifiesto respondió HTTP ${response.code}.")
            val stream = response.body?.byteStream() ?: throw IOException("El manifiesto llegó vacío.")
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            stream.use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (output.size() + read > MAX_MANIFEST_BYTES) {
                        throw IOException("El manifiesto supera el límite de lectura permitido.")
                    }
                    output.write(buffer, 0, read)
                }
            }
            return output.toString(Charsets.UTF_8.name())
        }
    }

    private fun extractHlsChildPlaylists(content: String, baseUrl: String): List<String> {
        val lines = content.lines()
        val result = LinkedHashSet<String>()
        for (index in lines.indices) {
            val line = lines[index].trim()
            if (line.startsWith("#EXT-X-STREAM-INF", true)) {
                val child = lines.drop(index + 1).firstOrNull { it.isNotBlank() && !it.trim().startsWith("#") }?.trim()
                child?.let { resolvePlaylist(it, baseUrl)?.let(result::add) }
            }
            if (line.startsWith("#EXT-X-MEDIA:", true) || line.startsWith("#EXT-X-I-FRAME-STREAM-INF:", true)) {
                Regex("URI=\"([^\"]+)\"", RegexOption.IGNORE_CASE).find(line)
                    ?.groupValues?.getOrNull(1)
                    ?.let { resolvePlaylist(it, baseUrl)?.let(result::add) }
            }
        }
        return result.take(MAX_HLS_CHILD_PLAYLISTS)
    }

    private fun resolvePlaylist(raw: String, baseUrl: String): String? {
        val uri = runCatching { URI(baseUrl).resolve(URI(raw)).normalize() }.getOrNull() ?: return null
        if (uri.scheme !in setOf("http", "https") || uri.host.isNullOrBlank()) return null
        return uri.toASCIIString().takeIf { uri.path.orEmpty().endsWith(".m3u8", true) }
    }

    private fun createHttpDataSourceFactory(metadata: JSONObject): DefaultHttpDataSource.Factory {
        val userAgent = metadata.optString("userAgent").ifBlank { DEFAULT_USER_AGENT }
        val headers = buildMap {
            metadata.optString("pageUrl").takeIf {
                it.startsWith("https://", true) || it.startsWith("http://", true)
            }?.let { put("Referer", it) }
        }
        return DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(headers)
    }

    private fun decodeMetadata(data: ByteArray?): JSONObject =
        if (data == null || data.isEmpty()) JSONObject() else runCatching {
            JSONObject(String(data, Charsets.UTF_8))
        }.getOrDefault(JSONObject())

    private fun stableId(url: String): String = MessageDigest.getInstance("SHA-256")
        .digest(url.toByteArray(Charsets.UTF_8))
        .take(16)
        .joinToString("") { "%02x".format(it) }

    private object ResourcesHolder {
        val ioExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    }
}

@UnstableApi
internal class NexaMediaDownloadService : DownloadService(
    NOTIFICATION_ID,
    1_000L,
    null,
    0,
    0
) {
    override fun onCreate() {
        super.onCreate()
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    android.app.NotificationChannel(
                        CHANNEL_ID,
                        "Descargas offline de Nexa",
                        android.app.NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Progreso de descargas HLS y DASH de Nexa"
                        setShowBadge(false)
                    }
                )
            }
        }
    }

    override fun getDownloadManager(): DownloadManager =
        NexaMedia3DownloadEngine.getDownloadManager(this)

    override fun getScheduler(): Scheduler? = PlatformScheduler(this, SCHEDULER_JOB_ID)

    /**
     * Android 15+ limits dataSync foreground services to six hours in a rolling
     * 24-hour period. Persist a stop reason for every Media3 download before
     * stopping this service, so progress remains available to resume in Nexa.
     */
    @androidx.annotation.RequiresApi(35)
    override fun onTimeout(startId: Int, fgsType: Int) {
        runCatching {
            getDownloadManager().setStopReason(null, STOP_REASON_SYSTEM_TIMEOUT)
        }
        stopSelf(startId)
    }

    override fun getForegroundNotification(downloads: List<Download>, notMetRequirements: Int): Notification {
        val active = downloads.filter { it.state == Download.STATE_DOWNLOADING }
        val percent = active.map { it.percentDownloaded }.filter { it >= 0f }
        val average = if (percent.isEmpty()) -1f else percent.average().toFloat()
        val message = when {
            notMetRequirements != 0 -> "Esperando conexión para continuar"
            active.isEmpty() -> "Preparando descargas offline"
            active.size == 1 -> "Descargando streaming · ${if (average >= 0f) "${average.toInt()}%" else "en curso"}"
            else -> "Descargando ${active.size} vídeos offline"
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 823, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Nexa · descargas offline")
            .setContentText(message)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, if (average >= 0f) average.toInt().coerceIn(0, 100) else 0, average < 0f)
            .build()
    }

    private companion object {
        const val CHANNEL_ID = "nexa_stream_downloads"
        const val NOTIFICATION_ID = 823
        const val SCHEDULER_JOB_ID = 824
        const val STOP_REASON_SYSTEM_TIMEOUT = 1_001
    }
}
