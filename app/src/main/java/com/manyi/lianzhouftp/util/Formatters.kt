package com.manyi.lianzhouftp.util

import android.content.Context
import android.webkit.MimeTypeMap
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object Formatters {
    private val lock = Any()

    fun size(bytes: Long): String {
        if (bytes < 0) return "—"
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble() / 1024.0
        var index = 0
        while (value >= 1024 && index < units.lastIndex) {
            value /= 1024.0
            index++
        }
        return if (value >= 100) String.format(Locale.US, "%.0f %s", value, units[index])
        else String.format(Locale.US, "%.1f %s", value, units[index])
    }

    fun date(millis: Long): String {
        if (millis <= 0) return "—"
        return synchronized(lock) {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(millis))
        }
    }

    fun shortDate(millis: Long): String {
        if (millis <= 0) return "—"
        return synchronized(lock) {
            SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(millis))
        }
    }

    fun duration(ms: Long): String {
        if (ms <= 0) return "00:00"
        val total = TimeUnit.MILLISECONDS.toSeconds(ms)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }

    fun speed(bytesPerSecond: Long): String = if (bytesPerSecond <= 0) "" else size(bytesPerSecond) + "/s"

    fun mimeOf(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: when (ext) {
                "mkv" -> "video/x-matroska"
                "flac" -> "audio/flac"
                "m4a" -> "audio/mp4"
                "epub" -> "application/epub+zip"
                "md" -> "text/markdown"
                else -> "application/octet-stream"
            }
    }

    fun humanError(context: Context, throwable: Throwable): String {
        val message = throwable.message?.takeIf { it.isNotBlank() }
        return message ?: throwable.javaClass.simpleName
    }
}

fun android.content.Context.dp(value: Number): Int =
    (value.toFloat() * resources.displayMetrics.density + 0.5f).toInt()