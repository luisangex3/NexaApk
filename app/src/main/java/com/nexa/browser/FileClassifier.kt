package com.nexa.browser

/** File types used by the transfer list and download filters. */
internal enum class FileKind(val label: String) {
    VIDEO("Vídeo"), AUDIO("Audio"), IMAGE("Imagen"), DOCUMENT("Documento"),
    ARCHIVE("Comprimido"), APK("Aplicación"), CODE("Código"), OTHER("Archivo")
}

internal data class FileClassification(val kind: FileKind, val extension: String)

/**
 * Classifies a file by its actual filename extension first, then falls back to
 * Content-Type. This keeps generic names such as "download.bin" useful.
 */
internal fun classifyFile(title: String, mimeType: String): FileClassification {
    val safeTitle = title.substringBefore('?').substringBefore('#')
    val titleExtension = safeTitle.substringAfterLast('.', "").lowercase()
        .takeIf { it.matches(Regex("[a-z0-9]{1,8}")) }.orEmpty()
    val mime = mimeType.substringBefore(';').trim().lowercase()

    val mimeExtension = when (mime) {
        "video/mp4" -> "mp4"
        "video/webm" -> "webm"
        "video/quicktime" -> "mov"
        "video/x-matroska" -> "mkv"
        "video/x-msvideo" -> "avi"
        "video/x-flv" -> "flv"
        "video/x-ms-wmv" -> "wmv"
        "video/3gpp" -> "3gp"
        "video/mpeg" -> "mpeg"
        "video/ogg" -> "ogv"
        "audio/mpeg" -> "mp3"
        "audio/mp4" -> "m4a"
        "audio/wav", "audio/x-wav" -> "wav"
        "audio/aac" -> "aac"
        "audio/ogg" -> "ogg"
        "audio/flac" -> "flac"
        "audio/opus" -> "opus"
        "audio/x-ms-wma" -> "wma"
        "image/jpeg" -> "jpg"
        "image/png" -> "png"
        "image/gif" -> "gif"
        "image/webp" -> "webp"
        "image/heic" -> "heic"
        "application/pdf" -> "pdf"
        "application/zip", "application/x-zip-compressed" -> "zip"
        "application/x-rar-compressed", "application/vnd.rar" -> "rar"
        "application/x-7z-compressed" -> "7z"
        "application/vnd.android.package-archive" -> "apk"
        "application/msword" -> "doc"
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "docx"
        "application/vnd.ms-excel" -> "xls"
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> "xlsx"
        "application/vnd.ms-powerpoint" -> "ppt"
        "application/vnd.openxmlformats-officedocument.presentationml.presentation" -> "pptx"
        "text/html" -> "html"
        "text/css" -> "css"
        "application/javascript", "text/javascript" -> "js"
        "application/json" -> "json"
        "application/xml", "text/xml" -> "xml"
        else -> ""
    }

    val video = setOf("mp4", "m4v", "mov", "mkv", "webm", "avi", "flv", "wmv", "3gp", "ogv", "mpeg", "mpg", "m2v", "3g2", "mts", "m2ts")
    val audio = setOf("mp3", "m4a", "m4b", "aac", "wav", "ogg", "oga", "flac", "opus", "wma", "aif", "aiff", "amr", "mid", "midi", "caf", "weba")
    val images = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "svg", "heic", "heif", "tif", "tiff", "avif")
    val documents = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "rtf", "odt", "ods", "odp", "epub")
    val archives = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz", "zst", "iso")
    val packages = setOf("apk", "xapk", "apks", "aab")
    val code = setOf("html", "htm", "css", "js", "mjs", "json", "xml", "kt", "java", "py", "sh", "c", "cpp", "h", "sql", "yml", "yaml", "toml", "gradle", "properties")

    val allKnown = video + audio + images + documents + archives + packages + code
    val extension = titleExtension.takeIf { it in allKnown }
        ?: mimeExtension.ifBlank { titleExtension }

    val kind = when {
        extension in video || mime.startsWith("video/") -> FileKind.VIDEO
        extension in audio || mime.startsWith("audio/") -> FileKind.AUDIO
        extension in images || mime.startsWith("image/") -> FileKind.IMAGE
        extension in documents || mime == "application/pdf" || mime.startsWith("text/") -> FileKind.DOCUMENT
        extension in archives || mime.contains("zip") || mime.contains("compressed") -> FileKind.ARCHIVE
        extension in packages || mime == "application/vnd.android.package-archive" -> FileKind.APK
        extension in code -> FileKind.CODE
        else -> FileKind.OTHER
    }
    return FileClassification(kind, extension.ifBlank { "FILE" })
}
