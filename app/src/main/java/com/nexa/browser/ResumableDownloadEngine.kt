package com.nexa.browser

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

internal enum class TransferStatus {
    QUEUED, DOWNLOADING, WAITING, PAUSED, FAILED, COMPLETED
}

internal data class TransferRecord(
    val id: String,
    val url: String,
    val fileName: String,
    val mimeType: String,
    val description: String,
    val userAgent: String,
    val referer: String,
    val cookie: String,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val etag: String,
    val lastModified: String,
    val status: TransferStatus,
    val error: String,
    val fileUri: String,
    val createdAt: Long,
    val updatedAt: Long,
    val thumbnailUrl: String = ""
) {
    val progress: Float
        get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

internal object ResumableDownloadEngine {
    private const val PREFS = "nexa_resumable_downloads"
    private const val RECORDS_KEY = "records"
    private const val CHANNEL_ID = "nexa_download_progress"
    private const val CHANNEL_NAME = "Descargas de Nexa"
    private const val INPUT_ID = "transfer_id"
    private val lock = Any()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(55, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun list(context: Context): List<TransferRecord> = synchronized(lock) {
        readRecords(context).sortedByDescending { it.createdAt }
    }

    fun enqueue(
        context: Context,
        url: String,
        suggestedFileName: String,
        mimeType: String = "",
        description: String = "Descarga directa",
        userAgent: String = "",
        referer: String = "",
        cookie: String = "",
        thumbnailUrl: String = ""
    ): String {
        val parsed = Uri.parse(url)
        require(parsed.scheme in setOf("http", "https") && !parsed.host.isNullOrBlank()) {
            "El enlace no es una URL HTTP/HTTPS válida."
        }
        require(!parsed.encodedPath.orEmpty().matches(Regex("(?i).+\\.(m3u8|mpd|m4s|ts)(?:$|.*)"))) {
            "Este enlace es un manifiesto o segmento de streaming, no un archivo directo."
        }

        val name = uniqueFileName(context, ensureExtension(sanitizeFileName(suggestedFileName), mimeType, url))
        val now = System.currentTimeMillis()
        val record = TransferRecord(
            id = UUID.randomUUID().toString(),
            url = url,
            fileName = name,
            mimeType = mimeType.ifBlank { mimeFromName(name) },
            description = description,
            userAgent = userAgent,
            referer = referer,
            cookie = cookie,
            bytesDownloaded = 0L,
            totalBytes = -1L,
            etag = "",
            lastModified = "",
            status = TransferStatus.QUEUED,
            error = "",
            fileUri = "",
            createdAt = now,
            updatedAt = now,
            thumbnailUrl = normalizeThumbnailUrl(thumbnailUrl)
        )
        synchronized(lock) {
            val records = readRecords(context).toMutableList()
            records.add(record)
            writeRecords(context, records)
        }
        schedule(context, record.id, ExistingWorkPolicy.REPLACE)
        return name
    }

    fun pause(context: Context, id: String) {
        update(context, id) { it.copy(status = TransferStatus.PAUSED, error = "Pausada por ti.", updatedAt = System.currentTimeMillis()) }
        WorkManager.getInstance(context).cancelUniqueWork(workName(id))
        updateProgressNotification(context, id, "Descarga pausada", ongoing = false)
    }

    fun resume(context: Context, id: String) {
        val record = get(context, id) ?: return
        if (record.status == TransferStatus.COMPLETED) return
        update(context, id) {
            it.copy(status = TransferStatus.QUEUED, error = "", updatedAt = System.currentTimeMillis())
        }
        schedule(context, id, ExistingWorkPolicy.REPLACE)
    }

    fun retry(context: Context, id: String) = resume(context, id)

    fun delete(context: Context, id: String) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(id))
        val record = get(context, id)
        partFile(context, id).delete()
        record?.fileUri?.takeIf { it.isNotBlank() }?.let { uriText ->
            runCatching { context.contentResolver.delete(Uri.parse(uriText), null, null) }
        }
        synchronized(lock) {
            writeRecords(context, readRecords(context).filterNot { it.id == id })
        }
        notificationManager(context).cancel(notificationId(id))
        notificationManager(context).cancel(completionNotificationId(id))
    }

    /**
     * WorkManager persists requests across normal process death and device restarts.
     * When the user opens Nexa again, re-enqueue anything that was interrupted by a
     * force-stop or an OS shutdown. KEEP prevents duplicate active work.
     */
    fun recoverInterrupted(context: Context) {
        val recoverable = list(context).filter {
            it.status == TransferStatus.QUEUED ||
                it.status == TransferStatus.DOWNLOADING ||
                it.status == TransferStatus.WAITING
        }
        recoverable.forEach { record ->
            update(context, record.id) {
                it.copy(status = TransferStatus.QUEUED, updatedAt = System.currentTimeMillis())
            }
            schedule(context, record.id, ExistingWorkPolicy.KEEP)
        }
    }

    internal fun get(context: Context, id: String): TransferRecord? =
        synchronized(lock) { readRecords(context).firstOrNull { it.id == id } }

    internal fun update(context: Context, id: String, transform: (TransferRecord) -> TransferRecord) {
        synchronized(lock) {
            val records = readRecords(context).map { if (it.id == id) transform(it) else it }
            writeRecords(context, records)
        }
    }

    internal fun partFile(context: Context, id: String): File {
        val root = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val directory = File(root, "Nexa/.partial")
        if (!directory.exists() && !directory.mkdirs()) throw IOException("No se pudo preparar el almacenamiento temporal.")
        return File(directory, "$id.part")
    }

    internal fun schedule(context: Context, id: String, policy: ExistingWorkPolicy) {
        val wifiOnly = context.getSharedPreferences("nexa_downloads", Context.MODE_PRIVATE)
            .getBoolean("wifi_only", false)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<ResumableDownloadWorker>()
            .setInputData(Data.Builder().putString(INPUT_ID, id).build())
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .addTag("nexa_download")
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(workName(id), policy, request)
    }

    internal fun createForegroundInfo(context: Context, record: TransferRecord, percent: Int?): ForegroundInfo {
        ensureNotificationChannel(context)
        val text = when {
            percent != null -> "Descargando · $percent%"
            record.bytesDownloaded > 0 -> "Continuando · ${formatTransferBytes(record.bytesDownloaded)}"
            else -> "Preparando descarga…"
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(record.fileName)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$text\n${record.description}"))
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, percent ?: 0, percent == null)
            .setContentIntent(openAppPendingIntent(context, record.id.hashCode()))
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()
        val id = notificationId(record.id)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, notification)
        }
    }

    internal fun publishProgress(context: Context, record: TransferRecord, percent: Int?) {
        val text = if (percent != null) "Descargando · $percent%" else "Descargando…"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(record.fileName)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$text\n${formatTransferBytes(record.bytesDownloaded)} de ${formatTransferBytes(record.totalBytes)}"))
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, percent ?: 0, percent == null)
            .setContentIntent(openAppPendingIntent(context, record.id.hashCode()))
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()
        notificationManager(context).notify(notificationId(record.id), notification)
    }

    internal fun notifyCompleted(context: Context, record: TransferRecord) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Descarga completada")
            .setContentText(record.fileName)
            .setStyle(NotificationCompat.BigTextStyle().bigText("${record.fileName}\nGuardado en Descargas/Nexa."))
            .setAutoCancel(true)
            .setContentIntent(openAppPendingIntent(context, record.id.hashCode()))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
        notificationManager(context).notify(completionNotificationId(record.id), notification)
        notificationManager(context).cancel(notificationId(record.id))
    }

    private fun updateProgressNotification(context: Context, id: String, message: String, ongoing: Boolean) {
        val record = get(context, id) ?: return
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(record.fileName)
            .setContentText(message)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .setContentIntent(openAppPendingIntent(context, record.id.hashCode()))
            .build()
        notificationManager(context).notify(notificationId(id), notification)
    }

    internal fun notifyWaiting(context: Context, record: TransferRecord) {
        ensureNotificationChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle("Esperando conexión")
            .setContentText(record.fileName)
            .setStyle(NotificationCompat.BigTextStyle().bigText("${record.fileName}\n${record.error}"))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppPendingIntent(context, record.id.hashCode()))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
        notificationManager(context).notify(notificationId(record.id), notification)
    }

    internal fun notifyFailed(context: Context, record: TransferRecord) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Error de descarga")
            .setContentText(record.fileName)
            .setStyle(NotificationCompat.BigTextStyle().bigText("${record.fileName}\n${record.error}"))
            .setAutoCancel(true)
            .setContentIntent(openAppPendingIntent(context, record.id.hashCode()))
            .build()
        notificationManager(context).notify(completionNotificationId(record.id), notification)
        notificationManager(context).cancel(notificationId(record.id))
    }

    private fun openAppPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW).apply {
                description = "Progreso, pausa y finalización de descargas de Nexa."
                setShowBadge(true)
            }
            notificationManager(context).createNotificationChannel(channel)
        }
    }

    private fun notificationManager(context: Context): NotificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun notificationId(id: String): Int = (id.hashCode() and 0x3fffffff).coerceAtLeast(1)
    private fun completionNotificationId(id: String): Int = notificationId(id) xor 0x40000000
    private fun workName(id: String): String = "nexa_download_$id"

    private fun uniqueFileName(context: Context, desiredName: String): String {
        val existing = list(context).map { it.fileName.lowercase() }.toHashSet()
        if (desiredName.lowercase() !in existing) return desiredName
        val ext = desiredName.substringAfterLast('.', "").takeIf { it.isNotBlank() && it.length <= 8 }
        val stem = if (ext == null) desiredName else desiredName.removeSuffix(".$ext")
        for (n in 2..999) {
            val candidate = if (ext == null) "$stem ($n)" else "$stem ($n).$ext"
            if (candidate.lowercase() !in existing) return candidate
        }
        return "${System.currentTimeMillis()}_$desiredName"
    }

    private fun normalizeThumbnailUrl(raw: String): String {
        val value = raw.trim()
        if (value.isBlank()) return ""
        val uri = runCatching { Uri.parse(value) }.getOrNull() ?: return ""
        return if (uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
            uri.toString()
        } else {
            ""
        }
    }

    private fun readRecords(context: Context): List<TransferRecord> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(RECORDS_KEY, "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        return buildList {
            for (index in 0 until array.length()) {
                val o = array.optJSONObject(index) ?: continue
                val status = runCatching { TransferStatus.valueOf(o.optString("status", "QUEUED")) }
                    .getOrDefault(TransferStatus.QUEUED)
                add(
                    TransferRecord(
                        id = o.optString("id"),
                        url = o.optString("url"),
                        fileName = o.optString("fileName"),
                        mimeType = o.optString("mimeType"),
                        description = o.optString("description"),
                        userAgent = o.optString("userAgent"),
                        referer = o.optString("referer"),
                        cookie = o.optString("cookie"),
                        bytesDownloaded = o.optLong("bytesDownloaded"),
                        totalBytes = o.optLong("totalBytes", -1L),
                        etag = o.optString("etag"),
                        lastModified = o.optString("lastModified"),
                        status = status,
                        error = o.optString("error"),
                        fileUri = o.optString("fileUri"),
                        createdAt = o.optLong("createdAt"),
                        updatedAt = o.optLong("updatedAt"),
                        thumbnailUrl = normalizeThumbnailUrl(o.optString("thumbnailUrl"))
                    )
                )
            }
        }
    }

    private fun writeRecords(context: Context, records: List<TransferRecord>) {
        val array = JSONArray()
        records.forEach { record ->
            array.put(
                JSONObject()
                    .put("id", record.id)
                    .put("url", record.url)
                    .put("fileName", record.fileName)
                    .put("mimeType", record.mimeType)
                    .put("description", record.description)
                    .put("userAgent", record.userAgent)
                    .put("referer", record.referer)
                    .put("cookie", record.cookie)
                    .put("bytesDownloaded", record.bytesDownloaded)
                    .put("totalBytes", record.totalBytes)
                    .put("etag", record.etag)
                    .put("lastModified", record.lastModified)
                    .put("status", record.status.name)
                    .put("error", record.error)
                    .put("fileUri", record.fileUri)
                    .put("createdAt", record.createdAt)
                    .put("updatedAt", record.updatedAt)
                    .put("thumbnailUrl", record.thumbnailUrl)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(RECORDS_KEY, array.toString())
            .commit()
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim('.', ' ')
        return cleaned.take(170).ifBlank { "archivo_descargado" }
    }

    private fun ensureExtension(name: String, mime: String, url: String): String {
        if (name.substringAfterLast('.', "").length in 2..8) return name
        val extension = extensionForMime(mime)
            ?: Uri.parse(url).lastPathSegment?.substringAfterLast('.', "")?.takeIf { it.length in 2..8 }
        return if (extension.isNullOrBlank()) name else "$name.$extension"
    }

    private fun extensionForMime(mime: String): String? = when (mime.substringBefore(';').lowercase()) {
        "video/mp4" -> "mp4"
        "video/webm" -> "webm"
        "video/x-matroska" -> "mkv"
        "video/quicktime" -> "mov"
        "audio/mpeg" -> "mp3"
        "audio/mp4" -> "m4a"
        "audio/aac" -> "aac"
        "audio/ogg" -> "ogg"
        "audio/flac" -> "flac"
        "application/pdf" -> "pdf"
        "application/zip" -> "zip"
        else -> null
    }

    private fun mimeFromName(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mov" -> "video/quicktime"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "ogg", "oga" -> "audio/ogg"
        "flac" -> "audio/flac"
        "pdf" -> "application/pdf"
        "zip" -> "application/zip"
        else -> "application/octet-stream"
    }
}

internal class ResumableDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    @Volatile
    private var activeCall: okhttp3.Call? = null

    @OptIn(InternalCoroutinesApi::class)
    override suspend fun doWork(): Result {
        coroutineContext[Job]?.invokeOnCompletion(onCancelling = true, invokeImmediately = true) { cause ->
            if (cause is CancellationException) activeCall?.cancel()
        }
        val id = inputData.getString("transfer_id") ?: return Result.failure()
        var record = ResumableDownloadEngine.get(applicationContext, id) ?: return Result.failure()
        if (record.status == TransferStatus.PAUSED) return Result.failure()

        record = record.copy(status = TransferStatus.DOWNLOADING, error = "", updatedAt = System.currentTimeMillis())
        ResumableDownloadEngine.update(applicationContext, id) { record }
        setForeground(ResumableDownloadEngine.createForegroundInfo(applicationContext, record, null))

        return try {
            withContext(Dispatchers.IO) {
                performDownload(record)
            }
        } catch (cancelled: CancellationException) {
            val current = ResumableDownloadEngine.get(applicationContext, id)
            if (current?.status != TransferStatus.PAUSED) {
                ResumableDownloadEngine.update(applicationContext, id) {
                    it.copy(status = TransferStatus.QUEUED, error = "Se conservaron los datos parciales.", updatedAt = System.currentTimeMillis())
                }
            }
            throw cancelled
        } catch (error: PermanentDownloadException) {
            val current = ResumableDownloadEngine.get(applicationContext, id) ?: record
            val failed = current.copy(
                status = TransferStatus.FAILED,
                bytesDownloaded = ResumableDownloadEngine.partFile(applicationContext, id).length(),
                error = error.localizedMessage ?: "El servidor no permite esta descarga directa.",
                updatedAt = System.currentTimeMillis()
            )
            ResumableDownloadEngine.update(applicationContext, id) { failed }
            ResumableDownloadEngine.notifyFailed(applicationContext, failed)
            Result.failure()
        } catch (error: IOException) {
            coroutineContext.ensureActive()
            val current = ResumableDownloadEngine.get(applicationContext, id) ?: record
            val message = error.localizedMessage.orEmpty()
            if (message.contains("no space left", true) || message.contains("enospc", true) ||
                message.contains("insufficient storage", true) || message.contains("not enough space", true)) {
                val failed = current.copy(
                    status = TransferStatus.FAILED,
                    bytesDownloaded = ResumableDownloadEngine.partFile(applicationContext, id).length(),
                    error = "No hay espacio suficiente para continuar la descarga.",
                    updatedAt = System.currentTimeMillis()
                )
                ResumableDownloadEngine.update(applicationContext, id) { failed }
                ResumableDownloadEngine.notifyFailed(applicationContext, failed)
                return Result.failure()
            }
            val waiting = current.copy(
                status = TransferStatus.WAITING,
                bytesDownloaded = ResumableDownloadEngine.partFile(applicationContext, id).length(),
                error = "Conexión interrumpida. Nexa reintentará y continuará desde el último bloque guardado.",
                updatedAt = System.currentTimeMillis()
            )
            ResumableDownloadEngine.update(applicationContext, id) { waiting }
            ResumableDownloadEngine.notifyWaiting(applicationContext, waiting)
            Result.retry()
        } catch (error: Exception) {
            val current = ResumableDownloadEngine.get(applicationContext, id) ?: record
            val failed = current.copy(
                status = TransferStatus.FAILED,
                bytesDownloaded = ResumableDownloadEngine.partFile(applicationContext, id).length(),
                error = error.localizedMessage ?: "No se pudo completar la descarga.",
                updatedAt = System.currentTimeMillis()
            )
            ResumableDownloadEngine.update(applicationContext, id) { failed }
            ResumableDownloadEngine.notifyFailed(applicationContext, failed)
            Result.failure()
        }
    }

    private suspend fun performDownload(initialRecord: TransferRecord): Result {
        val id = initialRecord.id
        val part = ResumableDownloadEngine.partFile(applicationContext, id)
        var restarts = 0

        while (true) {
            coroutineContext.ensureActive()
            val current = ResumableDownloadEngine.get(applicationContext, id) ?: return Result.failure()
            if (current.status == TransferStatus.PAUSED) return Result.failure()
            val offset = part.length()
            val resumeValidator = current.etag.takeIf { it.isNotBlank() && !it.startsWith("W/", true) }
                ?: current.lastModified.takeIf { it.isNotBlank() }
            if (offset > 0L && resumeValidator.isNullOrBlank()) {
                if (part.exists() && !part.delete()) {
                    throw IOException("No se pudo reiniciar el archivo parcial de forma segura.")
                }
                ResumableDownloadEngine.update(applicationContext, id) {
                    it.copy(
                        bytesDownloaded = 0L,
                        totalBytes = -1L,
                        etag = "",
                        lastModified = "",
                        updatedAt = System.currentTimeMillis()
                    )
                }
                continue
            }

            val requestBuilder = Request.Builder()
                .url(current.url)
                .header("Accept", "*/*")
                .header("Accept-Encoding", "identity")
                .header("User-Agent", current.userAgent.ifBlank { "NexaAndroid/0.10.0" })
                .apply {
                    if (current.referer.isNotBlank()) header("Referer", current.referer)
                    if (current.cookie.isNotBlank()) header("Cookie", current.cookie)
                    if (offset > 0L) {
                        header("Range", "bytes=$offset-")
                        header("If-Range", resumeValidator!!)
                    }
                }

            val call = OkHttpClientHolder.client.newCall(requestBuilder.build())
            activeCall = call
            val response = try {
                call.execute()
            } catch (e: IOException) {
                activeCall = null
                throw e
            }

            var restartFromZero = false
            try {
                if (response.code == 416) {
                    val contentRange = response.header("Content-Range").orEmpty()
                    val total = Regex("(?i)bytes \\*/(\\d+)").find(contentRange)?.groupValues?.getOrNull(1)?.toLongOrNull()
                    if (offset > 0L && total != null && total == offset) {
                        val completed = finalizeDownload(current, part, total)
                        ResumableDownloadEngine.update(applicationContext, id) { completed }
                        ResumableDownloadEngine.notifyCompleted(applicationContext, completed)
                        return Result.success()
                    }
                    if (restarts++ == 0) {
                        part.delete()
                        ResumableDownloadEngine.update(applicationContext, id) {
                            it.copy(bytesDownloaded = 0L, totalBytes = -1L, etag = "", lastModified = "")
                        }
                        restartFromZero = true
                    } else {
                        throw IOException("El servidor rechazó la reanudación (HTTP 416).")
                    }
                } else if (response.code == 429 || response.code in 500..599) {
                    throw IOException("El servidor respondió HTTP ${response.code}; se volverá a intentar.")
                } else if (!response.isSuccessful) {
                    throw PermanentDownloadException("El servidor rechazó la descarga (HTTP ${response.code}).")
                } else {
                    val contentType = response.header("Content-Type").orEmpty().substringBefore(';').trim().lowercase()
                    if (contentType.contains("mpegurl") || contentType.contains("dash+xml")) {
                        throw PermanentDownloadException("La dirección es una lista de streaming, no un archivo directo compatible.")
                    }
                    val rangeHeader = response.header("Content-Range")
                    val isPartial = response.code == 206
                    var append = false
                    var writeOffset = 0L

                    if (isPartial) {
                        val match = Regex("(?i)bytes (\\d+)-(\\d+)/(\\d+|\\*)").find(rangeHeader.orEmpty())
                        val rangeStart = match?.groupValues?.getOrNull(1)?.toLongOrNull()
                        val total = match?.groupValues?.getOrNull(3)?.toLongOrNull() ?: -1L
                        val responseEtag = response.header("ETag").orEmpty()
                        val responseModified = response.header("Last-Modified").orEmpty()
                        val etagMatches = current.etag.isBlank() || current.etag == responseEtag
                        val modifiedMatches = current.lastModified.isBlank() || current.lastModified == responseModified
                        val hasSavedValidator = current.etag.isNotBlank() || current.lastModified.isNotBlank()
                        val hasMatchingValidator =
                            (current.etag.isNotBlank() && current.etag == responseEtag) ||
                            (current.lastModified.isNotBlank() && current.lastModified == responseModified)
                        val validatorsMatch = etagMatches && modifiedMatches && (!hasSavedValidator || hasMatchingValidator)
                        if (rangeStart != offset || !validatorsMatch) {
                            if (restarts++ == 0) {
                                part.delete()
                                ResumableDownloadEngine.update(applicationContext, id) {
                                    it.copy(bytesDownloaded = 0L, totalBytes = -1L, etag = "", lastModified = "")
                                }
                                restartFromZero = true
                            } else {
                                throw IOException("El servidor cambió el archivo durante la reanudación. Intenta de nuevo.")
                            }
                        } else {
                            append = true
                            writeOffset = offset
                            val totalBytes = total.takeIf { it >= 0L } ?: (offset + (response.body?.contentLength() ?: -1L))
                            ResumableDownloadEngine.update(applicationContext, id) {
                                it.copy(
                                    bytesDownloaded = offset,
                                    totalBytes = totalBytes,
                                    etag = responseEtag.ifBlank { it.etag },
                                    lastModified = responseModified.ifBlank { it.lastModified },
                                    updatedAt = System.currentTimeMillis()
                                )
                            }
                        }
                    } else if (response.code == 200) {
                        append = false
                        writeOffset = 0L
                        if (offset > 0L) part.delete()
                        val bodyLength = response.body?.contentLength() ?: -1L
                        ResumableDownloadEngine.update(applicationContext, id) {
                            it.copy(
                                bytesDownloaded = 0L,
                                totalBytes = bodyLength,
                                etag = response.header("ETag").orEmpty(),
                                lastModified = response.header("Last-Modified").orEmpty(),
                                updatedAt = System.currentTimeMillis()
                            )
                        }
                    } else {
                        throw PermanentDownloadException("Respuesta HTTP inesperada: ${response.code}.")
                    }

                    if (!restartFromZero) {
                        val body = response.body ?: throw IOException("El servidor no envió contenido.")
                        var written = writeOffset
                        var lastUpdate = SystemClock.elapsedRealtime()
                        body.byteStream().use { input ->
                            FileOutputStream(part, append).use { output ->
                                try {
                                    val buffer = ByteArray(64 * 1024)
                                while (true) {
                                    coroutineContext.ensureActive()
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    if (count == 0) continue
                                    output.write(buffer, 0, count)
                                    written += count
                                    val now = SystemClock.elapsedRealtime()
                                    if (now - lastUpdate >= 900L) {
                                        output.flush()
                                        output.fd.sync()
                                        val latest = ResumableDownloadEngine.get(applicationContext, id) ?: current
                                        val total = latest.totalBytes
                                        val pct = if (total > 0L) ((written * 100L) / total).toInt().coerceIn(0, 100) else null
                                        val progress = latest.copy(
                                            bytesDownloaded = written,
                                            updatedAt = System.currentTimeMillis()
                                        )
                                        ResumableDownloadEngine.update(applicationContext, id) { progress }
                                        setProgress(Data.Builder().putLong("bytes", written).putLong("total", total).build())
                                        ResumableDownloadEngine.publishProgress(applicationContext, progress, pct)
                                        lastUpdate = now
                                    }
                                    }
                                } finally {
                                    output.flush()
                                    output.fd.sync()
                                }
                            }
                        }

                        val expected = ResumableDownloadEngine.get(applicationContext, id)?.totalBytes ?: -1L
                        val actual = part.length()
                        if (expected > 0L && actual != expected) {
                            throw IOException("La descarga quedó incompleta ($actual de $expected bytes). Se reanudará.")
                        }
                        val completed = finalizeDownload(
                            ResumableDownloadEngine.get(applicationContext, id) ?: current,
                            part,
                            actual
                        )
                        ResumableDownloadEngine.update(applicationContext, id) { completed }
                        ResumableDownloadEngine.notifyCompleted(applicationContext, completed)
                        return Result.success()
                    }
                }
            } finally {
                response.close()
                if (activeCall === call) activeCall = null
            }

            if (!restartFromZero) throw IOException("No se pudo continuar la descarga.")
        }
    }

    private fun finalizeDownload(record: TransferRecord, part: File, actualBytes: Long): TransferRecord {
        if (!part.exists() || !part.isFile || actualBytes <= 0L || part.length() != actualBytes) {
            throw IOException("El archivo temporal no superó la comprobación de integridad.")
        }
        val mime = record.mimeType.ifBlank { guessMimeType(record.fileName) }
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            publishToMediaStore(record, part, mime)
        } else {
            publishToAppDownloads(record, part, mime)
        }
        part.delete()
        return record.copy(
            status = TransferStatus.COMPLETED,
            bytesDownloaded = actualBytes,
            totalBytes = actualBytes,
            fileUri = uri.toString(),
            error = "",
            updatedAt = System.currentTimeMillis()
        )
    }

    @android.annotation.TargetApi(Build.VERSION_CODES.Q)
    private fun publishToMediaStore(record: TransferRecord, part: File, mime: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, record.fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Nexa")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = applicationContext.contentResolver.insert(collection, values)
            ?: throw IOException("Android no pudo crear el archivo de destino.")
        try {
            applicationContext.contentResolver.openOutputStream(uri, "w")?.use { output ->
                part.inputStream().use { input -> input.copyTo(output, 128 * 1024) }
            } ?: throw IOException("No se pudo escribir el archivo final.")
            val publish = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            applicationContext.contentResolver.update(uri, publish, null, null)
            return uri
        } catch (error: Exception) {
            applicationContext.contentResolver.delete(uri, null, null)
            throw error
        }
    }

    private fun publishToAppDownloads(record: TransferRecord, part: File, mime: String): Uri {
        val root = applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: applicationContext.filesDir
        val directory = File(root, "Nexa")
        if (!directory.exists() && !directory.mkdirs()) throw IOException("No se pudo crear la carpeta de descargas.")
        val target = File(directory, record.fileName)
        val temporary = File(directory, record.fileName + ".pending")
        part.copyTo(temporary, overwrite = true)
        if (target.exists() && !target.delete()) throw IOException("No se pudo reemplazar el archivo anterior.")
        if (!temporary.renameTo(target)) throw IOException("No se pudo finalizar el archivo.")
        return FileProvider.getUriForFile(applicationContext, "${applicationContext.packageName}.fileprovider", target)
    }

    private class PermanentDownloadException(message: String) : IOException(message)

    private fun guessMimeType(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mov" -> "video/quicktime"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "ogg" -> "audio/ogg"
        "pdf" -> "application/pdf"
        "zip" -> "application/zip"
        else -> "application/octet-stream"
    }
}

private object OkHttpClientHolder {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(55, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
}

internal fun openResumableTransfer(context: Context, record: TransferRecord) {
    if (record.status != TransferStatus.COMPLETED || record.fileUri.isBlank()) return
    val mime = record.mimeType.ifBlank { "application/octet-stream" }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(Uri.parse(record.fileUri), mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(intent) }
        .onFailure {
            android.widget.Toast.makeText(context, it.localizedMessage ?: "No se pudo abrir el archivo.", android.widget.Toast.LENGTH_SHORT).show()
        }
}

internal fun formatTransferBytes(bytes: Long): String {
    if (bytes < 0L) return "Tamaño desconocido"
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(java.util.Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(java.util.Locale.US, "%.1f MB", mb)
    return String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
}
