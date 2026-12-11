package com.nexa.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class FileClassifierTest {
    @Test fun recognizesCommonMediaExtensions() {
        assertEquals(FileKind.VIDEO, classifyFile("episode.mp4", "").kind)
        assertEquals(FileKind.VIDEO, classifyFile("movie.mkv", "application/octet-stream").kind)
        assertEquals(FileKind.AUDIO, classifyFile("track.mp3", "").kind)
        assertEquals(FileKind.AUDIO, classifyFile("voice.opus", "").kind)
    }

    @Test fun fallsBackToMimeWhenFilenameIsGeneric() {
        assertEquals(FileKind.VIDEO, classifyFile("download.bin", "video/mp4").kind)
        assertEquals("mp3", classifyFile("download.bin", "audio/mpeg").extension)
        assertEquals(FileKind.DOCUMENT, classifyFile("download.bin", "application/pdf").kind)
    }

    @Test fun distinguishesArchivesPackagesAndCode() {
        assertEquals(FileKind.ARCHIVE, classifyFile("backup.7z", "").kind)
        assertEquals(FileKind.APK, classifyFile("app.apk", "").kind)
        assertEquals(FileKind.CODE, classifyFile("build.gradle", "").kind)
        assertEquals(FileKind.DOCUMENT, classifyFile("book.epub", "").kind)
    }

    @Test fun recognizesNewImageAndAudioMimeTypes() {
        assertEquals(FileKind.IMAGE, classifyFile("photo.avif", "").kind)
        assertEquals(FileKind.IMAGE, classifyFile("photo.bin", "image/heic").kind)
        assertEquals(FileKind.AUDIO, classifyFile("recording.aiff", "").kind)
        assertEquals(FileKind.VIDEO, classifyFile("movie.3gp", "").kind)
    }
}
