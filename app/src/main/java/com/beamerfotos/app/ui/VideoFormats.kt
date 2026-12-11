package com.beamerfotos.app.ui

import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File

/** Beschreibt, welche Bild- und Tonformate in einem Video stecken (für die Meldung „nicht abspielbar“). */
object VideoFormats {
    private val NAMES = mapOf(
        "video/avc" to "H.264", "video/hevc" to "H.265 (HEVC)", "video/mp4v-es" to "MPEG-4 Part 2 (DivX/Xvid)",
        "video/x-vnd.on2.vp8" to "VP8", "video/x-vnd.on2.vp9" to "VP9", "video/av01" to "AV1",
        "video/mpeg2" to "MPEG-2", "video/3gpp" to "H.263", "video/dolby-vision" to "Dolby Vision",
        "video/wvc1" to "VC-1", "video/x-ms-wmv" to "WMV",
        "audio/mp4a-latm" to "AAC", "audio/mpeg" to "MP3", "audio/ac3" to "AC3 (Dolby Digital)",
        "audio/eac3" to "E-AC3 (Dolby Digital Plus)", "audio/vnd.dts" to "DTS", "audio/opus" to "Opus",
        "audio/vorbis" to "Vorbis", "audio/flac" to "FLAC", "audio/raw" to "PCM",
    )

    fun describe(file: File, errorCode: String): String {
        val tracks = runCatching {
            val ex = MediaExtractor()
            try {
                ex.setDataSource(file.absolutePath)
                (0 until ex.trackCount).mapNotNull { i ->
                    val f = ex.getTrackFormat(i)
                    val mime = f.getString(MediaFormat.KEY_MIME) ?: return@mapNotNull null
                    val name = NAMES[mime] ?: mime
                    when {
                        mime.startsWith("video/") -> {
                            val size = if (f.containsKey(MediaFormat.KEY_WIDTH)) " ${f.getInteger(MediaFormat.KEY_WIDTH)}×${f.getInteger(MediaFormat.KEY_HEIGHT)}" else ""
                            "Bild: $name$size"
                        }
                        mime.startsWith("audio/") -> "Ton: $name"
                        else -> null
                    }
                }
            } finally {
                ex.release()
            }
        }.getOrNull().orEmpty()
        val ext = file.extension.uppercase()
        return if (tracks.isEmpty()) "$ext-Datei, Inhalt nicht lesbar ($errorCode)"
        else "$ext: " + tracks.joinToString(", ") + " ($errorCode)"
    }
}
