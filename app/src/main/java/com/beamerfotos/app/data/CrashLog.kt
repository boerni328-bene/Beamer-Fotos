package com.beamerfotos.app.data

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Merkt sich die Ursache eines Absturzes in einer Datei der App (nichts verlässt das Gerät).
 * Die Einstellungen zeigen den Bericht beim nächsten Start, bis er gelöscht wird.
 */
object CrashLog {
    private var file: File? = null

    fun install(context: Context) {
        if (file != null) return
        file = File(context.filesDir, "absturz.txt")
        val version = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "?"
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val time = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY).format(Date())
                val text = buildString {
                    append(time).append(" · Version ").append(version).append(" · Android ").append(Build.VERSION.RELEASE)
                    append(" · Speicher ").append(Runtime.getRuntime().maxMemory() / (1024 * 1024)).append(" MB\n")
                    append(error.stackTraceToString().take(3000))
                }
                file?.writeText(text)
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun read(): String? = file?.takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }

    fun clear() {
        file?.delete()
    }
}
