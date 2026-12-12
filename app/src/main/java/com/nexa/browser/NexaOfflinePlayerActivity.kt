package com.nexa.browser

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

@UnstableApi
internal class NexaOfflinePlayerActivity : ComponentActivity() {
    companion object {
        const val EXTRA_DOWNLOAD_ID = "nexa.stream.download_id"
    }

    private var player: ExoPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val downloadId = intent.getStringExtra(EXTRA_DOWNLOAD_ID)
        if (downloadId.isNullOrBlank()) {
            finishWithMessage("No se indicó qué vídeo reproducir.")
            return
        }

        val download = runCatching {
            NexaMedia3DownloadEngine.downloadById(this, downloadId)
        }.getOrElse {
            finishWithMessage(it.localizedMessage ?: "No se encontró la descarga.")
            return
        }
        if (download.state != androidx.media3.exoplayer.offline.Download.STATE_COMPLETED) {
            finishWithMessage("El vídeo todavía no está descargado.")
            return
        }

        try {
            val cacheFactory = NexaMedia3DownloadEngine.playerDataSourceFactory(this, downloadId)
            val mediaSourceFactory = DefaultMediaSourceFactory(cacheFactory)
            val exoPlayer = ExoPlayer.Builder(this)
                .setMediaSourceFactory(mediaSourceFactory)
                .build()
            player = exoPlayer

            val mediaItem = MediaItem.Builder()
                .setMediaId(download.request.id)
                .setUri(download.request.uri)
                .apply {
                    download.request.mimeType.orEmpty().takeIf { it.isNotBlank() }?.let { setMimeType(it) }
                }
                .build()

            val view = PlayerView(this).apply {
                player = exoPlayer
                useController = true
            }
            setContentView(view)
            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        } catch (error: Exception) {
            player?.release()
            player = null
            finishWithMessage(error.localizedMessage ?: "No se pudo abrir el vídeo offline.")
        }
    }

    override fun onStop() {
        player?.pause()
        super.onStop()
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }

    private fun finishWithMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }
}
