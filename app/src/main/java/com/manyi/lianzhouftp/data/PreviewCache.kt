package com.manyi.lianzhouftp.data

import android.content.Context
import com.manyi.lianzhouftp.net.RemotePath
import java.io.File
import java.util.UUID

class PreviewCache(context: Context) {
    val dir: File = File(context.cacheDir, "preview").apply { mkdirs() }

    fun newFile(name: String): File {
        val safe = RemotePath.safeFileName(name, "preview")
        val ext = safe.substringAfterLast('.', "")
        val prefix = UUID.randomUUID().toString().take(16)
        return if (ext.isNotBlank()) File.createTempFile(prefix, ".$ext", dir)
        else File.createTempFile(prefix, ".bin", dir)
    }

    fun fileFor(taskId: String, name: String): File {
        val safe = RemotePath.safeFileName(name, "preview")
        return File(dir, "${taskId.take(24)}_$safe")
    }

    fun sizeBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L

    fun clear() {
        dir.listFiles()?.forEach { runCatching { it.delete() } }
        dir.mkdirs()
    }

    fun cleanupStartup() {
        val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        dir.listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) runCatching { file.delete() }
        }
    }
}