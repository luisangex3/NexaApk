package com.nexa.browser

import org.jsoup.Jsoup
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.Locale

/**
 * A direct media resource that a page exposes without decoding an encrypted,
 * segmented or protected stream.
 */
internal data class ExtractedMediaResource(
    val url: String,
    val mimeType: String = "",
    val quality: String = "Original",
    val mediaType: String = "Vídeo",
    val extension: String = "",
    val source: String = "Página web",
    val displayName: String = "",
    val thumbnailUrl: String = ""
)

internal data class MediaExtractionContext(
    val pageUrl: String,
    val html: String,
    /**
     * Sources already surfaced by public browser/player APIs (HTML5, JW Player,
     * Video.js, DPlayer and Resource Timing). This is data from the page itself,
     * not a request to execute or deobfuscate arbitrary player scripts.
     */
    val runtimeCandidates: List<ExtractedMediaResource> = emptyList()
)

internal interface MediaExtractor {
    val id: String
    fun extract(context: MediaExtractionContext): List<ExtractedMediaResource>
}

/**
 * Shared validation and normalization rules used by every extractor.
 * Only normal HTTP(S) file URLs with a known media extension/MIME are returned.
 * HLS/DASH manifests, media fragments, blob URLs and data URLs are not direct files.
 */
internal object DirectMediaUrl {
    private val videoMimeToExtension = mapOf(
        "video/mp4" to "mp4",
        "video/webm" to "webm",
        "video/quicktime" to "mov",
        "video/x-matroska" to "mkv",
        "video/x-msvideo" to "avi",
        "video/x-flv" to "flv",
        "video/x-ms-wmv" to "wmv",
        "video/3gpp" to "3gp",
        "video/mpeg" to "mpeg",
        "video/ogg" to "ogv"
    )
    private val audioMimeToExtension = mapOf(
        "audio/mpeg" to "mp3",
        "audio/mp4" to "m4a",
        "audio/aac" to "aac",
        "audio/wav" to "wav",
        "audio/x-wav" to "wav",
        "audio/ogg" to "ogg",
        "audio/flac" to "flac",
        "audio/opus" to "opus",
        "audio/webm" to "weba"
    )
    private val videoExtensions = videoMimeToExtension.values.toSet() +
        setOf("m4v", "3g2", "mpg", "m2v")
    private val audioExtensions = audioMimeToExtension.values.toSet() +
        setOf("m4b", "oga", "wma", "aif", "aiff", "amr", "mid", "midi", "caf")
    private val blockedExtensions = setOf(
        "m3u8", "mpd", "ts", "m4s", "ism", "isml", "f4m", "key"
    )
    private val qualityRegex = Regex(
        """(?i)(?:^|[^0-9])(4320|2160|1440|1080|720|576|480|360|240)\s*p?(?:[^0-9]|$)"""
    )

    fun normalize(
        rawUrl: String,
        baseUrl: String,
        mimeType: String = "",
        quality: String = "",
        source: String = "Página web",
        displayName: String = "",
        thumbnailUrl: String = ""
    ): ExtractedMediaResource? {
        val input = rawUrl.trim()
        if (input.isBlank() || input.startsWith("blob:", true) || input.startsWith("data:", true)) return null
        val resolved = runCatching {
            val base = URI(baseUrl)
            base.resolve(URI(input)).normalize()
        }.getOrNull() ?: return null
        val scheme = resolved.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return null
        val host = resolved.host?.takeIf { it.isNotBlank() } ?: return null
        if (host.contains(' ')) return null

        val pathExtension = resolved.path.orEmpty()
            .substringAfterLast('/', "")
            .substringAfterLast('.', "")
            .lowercase(Locale.ROOT)
        if (pathExtension in blockedExtensions) return null

        val mime = mimeType.substringBefore(';').trim().lowercase(Locale.ROOT)
        val isVideoByExtension = pathExtension in videoExtensions
        val isAudioByExtension = pathExtension in audioExtensions
        val isVideoByMime = mime in videoMimeToExtension
        val isAudioByMime = mime in audioMimeToExtension
        val isVideo = when {
            isVideoByExtension -> true
            isAudioByExtension -> false
            else -> isVideoByMime
        }
        val isAudio = when {
            isAudioByExtension -> true
            isVideoByExtension -> false
            else -> isAudioByMime
        }
        if (!isVideo && !isAudio) return null

        val resolvedExtension = pathExtension.takeIf { it in videoExtensions || it in audioExtensions }
            ?: videoMimeToExtension[mime]
            ?: audioMimeToExtension[mime].orEmpty()
        val inferredMime = mime.ifBlank {
            (videoMimeToExtension.entries.firstOrNull { it.value == resolvedExtension }?.key
                ?: audioMimeToExtension.entries.firstOrNull { it.value == resolvedExtension }?.key).orEmpty()
        }
        val qualityLabel = normalizeQuality(quality, resolved.toString())
        return ExtractedMediaResource(
            url = resolved.toASCIIString(),
            mimeType = inferredMime,
            quality = qualityLabel,
            mediaType = if (isAudio) "Audio" else "Vídeo",
            extension = resolvedExtension,
            source = source.ifBlank { host },
            displayName = displayName.trim(),
            thumbnailUrl = resolveImageUrl(thumbnailUrl, resolved.toString())
        )
    }

    fun normalizeQuality(label: String, url: String = ""): String {
        val value = label.trim()
        val match = qualityRegex.find(value.ifBlank { url })
            ?: qualityRegex.find(url)
        return match?.groupValues?.getOrNull(1)?.let { "${it}p" }
            ?: value.takeIf { it.isNotBlank() }?.take(48)
            ?: "Original"
    }

    fun isDirectMediaUrl(rawUrl: String, baseUrl: String, mimeType: String = ""): Boolean =
        normalize(rawUrl, baseUrl, mimeType) != null

    private fun resolveImageUrl(raw: String, baseUrl: String): String {
        if (raw.isBlank()) return ""
        val uri = runCatching { URI(baseUrl).resolve(URI(raw)).normalize() }.getOrNull() ?: return ""
        return uri.takeIf { it.scheme in setOf("http", "https") && !it.host.isNullOrBlank() }
            ?.toASCIIString().orEmpty()
    }
}

/** <video>, <audio>, <source>, and common direct media data attributes. */
internal class Html5MediaExtractor : MediaExtractor {
    override val id: String = "html5"

    override fun extract(context: MediaExtractionContext): List<ExtractedMediaResource> {
        if (context.html.isBlank()) return emptyList()
        val document = Jsoup.parse(context.html, context.pageUrl)
        val title = document.selectFirst("meta[property='og:title']")?.attr("content")
            ?.takeIf { it.isNotBlank() } ?: document.title().ifBlank { "Vídeo detectado" }
        val poster = document.selectFirst("meta[property='og:image'], meta[name='twitter:image']")
            ?.absUrl("content").orEmpty()
        val output = LinkedHashMap<String, ExtractedMediaResource>()

        fun add(raw: String?, mime: String, quality: String, label: String, name: String = title, thumbnail: String = poster) {
            val candidate = DirectMediaUrl.normalize(
                rawUrl = raw.orEmpty(),
                baseUrl = context.pageUrl,
                mimeType = mime,
                quality = quality,
                source = label,
                displayName = name,
                thumbnailUrl = thumbnail
            ) ?: return
            output.putIfAbsent(candidate.url, candidate)
        }

        document.select("video, audio").forEach { media ->
            val mediaLabel = media.attr("aria-label").ifBlank { media.attr("title") }.ifBlank { title }
            val mediaPoster = media.absUrl("poster").ifBlank { poster }
            listOf("src", "data-src", "data-video", "data-file", "data-video-url").forEach { attr ->
                add(
                    media.attr(attr),
                    media.attr("type"),
                    media.attr("data-quality").ifBlank { media.attr("data-res") },
                    "HTML5",
                    mediaLabel,
                    mediaPoster
                )
            }
            media.select("source[src], source[data-src]").forEach { source ->
                add(
                    source.attr("src").ifBlank { source.attr("data-src") },
                    source.attr("type").ifBlank { media.attr("type") },
                    source.attr("label").ifBlank { source.attr("data-quality") }.ifBlank { source.attr("data-res") },
                    "HTML5 · source",
                    mediaLabel,
                    mediaPoster
                )
            }
        }

        document.select("[data-video-url], [data-video], [data-file], [data-src], [data-mp4], [data-webm], [data-source]").forEach { element ->
            listOf("data-video-url", "data-video", "data-file", "data-src", "data-mp4", "data-webm", "data-source").forEach attrLoop@ { attr ->
                val raw = element.attr(attr)
                if (raw.isBlank()) return@attrLoop
                add(
                    raw,
                    element.attr("type"),
                    element.attr("data-quality").ifBlank { element.attr("data-res") },
                    "Atributo HTML",
                    element.attr("title").ifBlank { element.attr("aria-label") }.ifBlank { title },
                    element.attr("poster").ifBlank { poster }
                )
            }
        }
        return output.values.toList()
    }
}

/** Open Graph and Twitter metadata that directly advertises a media file. */
internal class OpenGraphMediaExtractor : MediaExtractor {
    override val id: String = "open_graph"

    override fun extract(context: MediaExtractionContext): List<ExtractedMediaResource> {
        if (context.html.isBlank()) return emptyList()
        val document = Jsoup.parse(context.html, context.pageUrl)
        val title = document.selectFirst("meta[property='og:title']")?.attr("content")
            ?.ifBlank { document.title() } ?: document.title()
        val poster = document.selectFirst("meta[property='og:image']")?.attr("content").orEmpty()
        val output = LinkedHashMap<String, ExtractedMediaResource>()
        val selectors = listOf(
            "meta[property='og:video']",
            "meta[property='og:video:url']",
            "meta[property='og:video:secure_url']",
            "meta[name='twitter:player:stream']"
        )
        selectors.forEach { selector ->
            document.select(selector).forEach metaLoop@ { meta ->
                val value = meta.attr("content")
                val mime = when {
                    selector.contains("twitter:player:stream") -> meta.attr("type")
                    else -> document.selectFirst("meta[property='og:video:type']")?.attr("content").orEmpty()
                }
                val candidate = DirectMediaUrl.normalize(
                    rawUrl = value,
                    baseUrl = context.pageUrl,
                    mimeType = mime,
                    source = "Metadatos Open Graph",
                    displayName = title,
                    thumbnailUrl = poster
                ) ?: return@metaLoop
                output.putIfAbsent(candidate.url, candidate)
            }
        }
        return output.values.toList()
    }
}

/** JSON-LD contentUrl values. embedUrl is deliberately not treated as a file. */
internal class JsonLdMediaExtractor : MediaExtractor {
    override val id: String = "json_ld"

    override fun extract(context: MediaExtractionContext): List<ExtractedMediaResource> {
        if (context.html.isBlank()) return emptyList()
        val document = Jsoup.parse(context.html, context.pageUrl)
        val pageTitle = document.title()
        val pageImage = document.selectFirst("meta[property='og:image']")?.attr("content").orEmpty()
        val output = LinkedHashMap<String, ExtractedMediaResource>()

        fun walk(value: Any?, inheritedMime: String = "", inheritedName: String = "", depth: Int = 0) {
            if (depth > 24) return
            when (value) {
                is JSONObject -> {
                    val mime = value.optString("encodingFormat").ifBlank { inheritedMime }
                    val name = value.optString("name").ifBlank { inheritedName }.ifBlank { pageTitle }
                    val contentUrl = value.optString("contentUrl")
                    if (contentUrl.isNotBlank()) {
                        val candidate = DirectMediaUrl.normalize(
                            rawUrl = contentUrl,
                            baseUrl = context.pageUrl,
                            mimeType = mime,
                            source = "JSON-LD",
                            displayName = name,
                            thumbnailUrl = pageImage
                        )
                        if (candidate != null) output.putIfAbsent(candidate.url, candidate)
                    }
                    val graph = value.opt("@graph")
                    if (graph != null) walk(graph, mime, name, depth + 1)
                    val keys = value.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        if (key == "@graph" || key == "contentUrl" || key == "embedUrl") continue
                        val child = value.opt(key)
                        if (child is JSONObject || child is JSONArray) walk(child, mime, name, depth + 1)
                    }
                }
                is JSONArray -> for (index in 0 until value.length().coerceAtMost(200)) walk(value.opt(index), inheritedMime, inheritedName, depth + 1)
            }
        }

        document.select("script[type='application/ld+json']").forEach { script ->
            val raw = script.data().ifBlank { script.html() }.trim()
            val normalized = raw.removePrefix("<!--").removeSuffix("-->").trim()
            val json = runCatching { org.json.JSONTokener(normalized).nextValue() }.getOrNull()
            if (json is JSONObject || json is JSONArray) walk(json)
        }
        return output.values.toList()
    }
}

/**
 * Finds only explicit, readable direct media URLs inside JavaScript string literals.
 * It does not execute page scripts, decode packed payloads, or reverse obfuscation.
 */
internal class JsLiteralMediaExtractor : MediaExtractor {
    override val id: String = "js_literal"

    private val urlPattern = Regex(
        """(?i)https?://[^\s"'<>\\]+?\.(?:mp4|m4v|mov|webm|ogv|3gp|avi|mkv|mp3|m4a|aac|wav|ogg|opus|flac)(?:\?[^\s"'<>\\]*)?(?:#[^\s"'<>\\]*)?"""
    )

    override fun extract(context: MediaExtractionContext): List<ExtractedMediaResource> {
        if (context.html.isBlank()) return emptyList()
        val document = Jsoup.parse(context.html, context.pageUrl)
        val title = document.selectFirst("meta[property='og:title']")?.attr("content")
            ?.ifBlank { document.title() } ?: document.title()
        val poster = document.selectFirst("meta[property='og:image']")?.attr("content").orEmpty()
        val output = LinkedHashMap<String, ExtractedMediaResource>()
        document.select("script:not([src])").forEach scriptLoop@ { script ->
            val content = (script.data().ifBlank { script.html() })
                .replace("\\/", "/")
                .replace("\\u002F", "/", ignoreCase = true)
                .replace("&amp;", "&")
            urlPattern.findAll(content).take(80).forEach urlLoop@ { match ->
                val candidate = DirectMediaUrl.normalize(
                    rawUrl = match.value,
                    baseUrl = context.pageUrl,
                    source = "URL directa en JavaScript",
                    displayName = title,
                    thumbnailUrl = poster
                ) ?: return@urlLoop
                output.putIfAbsent(candidate.url, candidate)
            }
        }
        return output.values.toList()
    }
}

/** Explicit links with a download attribute or an obvious media file extension. */
internal class DownloadAttributeMediaExtractor : MediaExtractor {
    override val id: String = "download_attribute"

    override fun extract(context: MediaExtractionContext): List<ExtractedMediaResource> {
        if (context.html.isBlank()) return emptyList()
        val document = Jsoup.parse(context.html, context.pageUrl)
        val title = document.title()
        val output = LinkedHashMap<String, ExtractedMediaResource>()
        document.select("a[href], area[href]").forEach { anchor ->
            val href = anchor.attr("href")
            val candidate = DirectMediaUrl.normalize(
                rawUrl = href,
                baseUrl = context.pageUrl,
                mimeType = anchor.attr("type"),
                quality = anchor.attr("data-quality").ifBlank { anchor.text() },
                source = if (anchor.hasAttr("download")) "Enlace con descarga" else "Enlace multimedia",
                displayName = anchor.attr("download").ifBlank { anchor.text() }.ifBlank { title }
            ) ?: return@forEach
            output.putIfAbsent(candidate.url, candidate)
        }
        return output.values.toList()
    }
}

/**
 * Finds media files only when the page exposes an explicit download action.
 * It supports extensionless endpoints when the button provides a media MIME type.
 * It does not inspect playback configuration or hidden player state.
 */
internal class ExplicitDownloadActionExtractor : MediaExtractor {
    override val id: String = "explicit_download_action"

    private val downloadLabel = Regex("(?i)\\b(download|descargar|descarga|guardar archivo)\\b")
    private val downloadAttributes = listOf(
        "data-download-url",
        "data-download-href",
        "data-direct-download",
        "data-file-url"
    )
    private val urlAttributes = downloadAttributes + listOf("data-media-url", "data-url", "data-href", "href")

    override fun extract(context: MediaExtractionContext): List<ExtractedMediaResource> {
        if (context.html.isBlank()) return emptyList()
        val document = Jsoup.parse(context.html, context.pageUrl)
        val pageTitle = document.selectFirst("meta[property='og:title']")?.attr("content")
            ?.ifBlank { document.title() } ?: document.title()
        val pagePoster = document.selectFirst("meta[property='og:image'], meta[name='twitter:image']")
            ?.absUrl("content").orEmpty()
        val output = LinkedHashMap<String, ExtractedMediaResource>()

        document.select("a, button, [role='button'], input[type='button'], input[type='submit']").forEach { element ->
            val label = listOf(
                element.text(),
                element.attr("aria-label"),
                element.attr("title"),
                element.attr("value")
            ).firstOrNull { it.isNotBlank() }.orEmpty()
            val hasExplicitDownloadAttribute = element.hasAttr("download") ||
                downloadAttributes.any(element::hasAttr)
            val isDownloadAction = hasExplicitDownloadAttribute || downloadLabel.containsMatchIn(label)
            if (!isDownloadAction) return@forEach

            val rawUrl = urlAttributes.firstNotNullOfOrNull { attribute ->
                element.attr(attribute).takeIf { it.isNotBlank() }
            } ?: return@forEach
            val mime = listOf("type", "data-mime-type", "data-content-type")
                .firstNotNullOfOrNull { attribute ->
                    element.attr(attribute).takeIf { it.isNotBlank() }
                }.orEmpty()
            val quality = listOf("data-quality", "data-resolution", "data-height")
                .firstNotNullOfOrNull { attribute ->
                    element.attr(attribute).takeIf { it.isNotBlank() }
                }.orEmpty().ifBlank { label }
            val name = listOf(
                element.attr("download"),
                element.attr("data-filename"),
                element.attr("aria-label"),
                element.attr("title"),
                label,
                pageTitle
            ).firstOrNull { it.isNotBlank() }.orEmpty()
            val image = element.parent()?.selectFirst("img")?.absUrl("src")
                ?.takeIf { it.isNotBlank() } ?: pagePoster

            val candidate = DirectMediaUrl.normalize(
                rawUrl = rawUrl,
                baseUrl = context.pageUrl,
                mimeType = mime,
                quality = quality,
                source = "Acción de descarga explícita",
                displayName = name,
                thumbnailUrl = image
            ) ?: return@forEach
            output.putIfAbsent(candidate.url, candidate)
        }
        return output.values.toList()
    }
}

/** Sources exposed by public HTML5/JW Player/Video.js/DPlayer APIs in the WebView. */
internal class RuntimePlayerApiMediaExtractor : MediaExtractor {
    override val id: String = "runtime_player_api"

    override fun extract(context: MediaExtractionContext): List<ExtractedMediaResource> =
        context.runtimeCandidates.mapNotNull { item ->
            DirectMediaUrl.normalize(
                rawUrl = item.url,
                baseUrl = context.pageUrl,
                mimeType = item.mimeType,
                quality = item.quality,
                source = item.source,
                displayName = item.displayName,
                thumbnailUrl = item.thumbnailUrl
            )
        }
}

/**
 * Named adapters for popular social/video platforms. They only read normal,
 * publicly exposed HTML5/OG media file URLs from the already-open page.
 * No iframe recursion, private API calls, signed-token extraction or DRM bypass.
 */
internal class PublicSocialVideoExtractor : MediaExtractor {
    override val id: String = "public_social_video"

    private val platforms = listOf(
        "facebook.com" to "Facebook",
        "fb.watch" to "Facebook",
        "instagram.com" to "Instagram",
        "vimeo.com" to "Vimeo",
        "dailymotion.com" to "Dailymotion",
        "reddit.com" to "Reddit",
        "x.com" to "X",
        "twitter.com" to "X",
        "tiktok.com" to "TikTok",
        "vm.tiktok.com" to "TikTok"
    )

    override fun extract(context: MediaExtractionContext): List<ExtractedMediaResource> {
        if (context.html.isBlank()) return emptyList()
        val host = runCatching { URI(context.pageUrl).host.orEmpty().lowercase(Locale.ROOT) }
            .getOrDefault("")
        val platform = platforms.firstOrNull { (domain, _) ->
            host == domain || host.endsWith(".$domain")
        }?.second ?: return emptyList()

        val document = Jsoup.parse(context.html, context.pageUrl)
        val title = document.selectFirst("meta[property='og:title']")?.attr("content")
            ?.takeIf { it.isNotBlank() } ?: document.title().ifBlank { "$platform video" }
        val thumbnail = document.selectFirst("meta[property='og:image'], meta[name='twitter:image']")
            ?.absUrl("content").orEmpty()
        val output = LinkedHashMap<String, ExtractedMediaResource>()

        fun add(rawUrl: String, mimeType: String, quality: String, name: String) {
            val candidate = DirectMediaUrl.normalize(
                rawUrl = rawUrl,
                baseUrl = context.pageUrl,
                mimeType = mimeType,
                quality = quality,
                source = "$platform · HTML5 público",
                displayName = name.ifBlank { title },
                thumbnailUrl = thumbnail
            ) ?: return
            output.putIfAbsent(candidate.url, candidate)
        }

        document.select("video[src], video source[src], video source[data-src]").forEach { element ->
            add(
                element.absUrl(if (element.hasAttr("src")) "src" else "data-src"),
                element.attr("type"),
                element.attr("data-quality").ifBlank { element.attr("label") },
                element.attr("title").ifBlank { title }
            )
        }
        document.select(
            "meta[property='og:video'], meta[property='og:video:url'], " +
                "meta[property='og:video:secure_url'], meta[name='twitter:player:stream']"
        ).forEach { meta ->
            add(
                meta.attr("content"),
                meta.attr("type").ifBlank {
                    document.selectFirst("meta[property='og:video:type']")?.attr("content").orEmpty()
                },
                "",
                title
            )
        }
        return output.values.toList()
    }
}

/** Ordered registry. Site-specific public extractors can be added without touching the browser. */
internal object MediaExtractorRegistry {
    private val builtInExtractors = listOf(
        PublicSocialVideoExtractor(),
        RuntimePlayerApiMediaExtractor(),
        Html5MediaExtractor(),
        OpenGraphMediaExtractor(),
        JsonLdMediaExtractor(),
        JsLiteralMediaExtractor(),
        DownloadAttributeMediaExtractor(),
        ExplicitDownloadActionExtractor()
    )
    private val lock = Any()
    private val extensions = mutableListOf<MediaExtractor>()

    /** Register an additional in-app extractor module. Duplicate ids are rejected. */
    fun register(extractor: MediaExtractor): Boolean = synchronized(lock) {
        if (extractor.id.isBlank() || builtInExtractors.any { it.id == extractor.id } ||
            extensions.any { it.id == extractor.id }) return@synchronized false
        extensions += extractor
        true
    }

    fun unregister(id: String): Boolean = synchronized(lock) {
        val existing = extensions.firstOrNull { it.id == id } ?: return@synchronized false
        extensions.remove(existing)
    }

    private fun currentExtractors(): List<MediaExtractor> = synchronized(lock) {
        builtInExtractors + extensions.toList()
    }

    fun extractorIds(): List<String> = currentExtractors().map { it.id }

    fun extract(context: MediaExtractionContext, limit: Int = 40): List<ExtractedMediaResource> {
        if (context.pageUrl.isBlank() || limit <= 0) return emptyList()
        val merged = LinkedHashMap<String, ExtractedMediaResource>()
        currentExtractors().forEach { extractor ->
            runCatching { extractor.extract(context) }.getOrDefault(emptyList()).forEach { candidate ->
                val previous = merged[candidate.url]
                if (previous == null || score(candidate) > score(previous)) {
                    merged[candidate.url] = candidate
                }
            }
        }
        return merged.values.take(limit)
    }

    private fun score(candidate: ExtractedMediaResource): Int {
        var value = 0
        if (candidate.mimeType.isNotBlank()) value += 2
        if (candidate.quality != "Original") value += 2
        if (candidate.displayName.isNotBlank()) value += 1
        if (candidate.thumbnailUrl.isNotBlank()) value += 1
        if (candidate.source.contains("JW Player") || candidate.source.contains("Video.js") ||
            candidate.source.contains("DPlayer") || candidate.source.contains("HTML5")) value += 2
        return value
    }
}
