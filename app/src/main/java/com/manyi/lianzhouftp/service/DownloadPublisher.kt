package com.manyi.lianzhouftp.service

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.manyi.lianzhouftp.data.model.TransferTask
import com.manyi.lianzhouftp.data.model.ServerAddress
import com.manyi.lianzhouftp.net.RemotePath
import com.manyi.lianzhouftp.util.Formatters
import java.io.File
import java.io.FileOutputStream

data class PublishedFile(
    val uri: String,
    val path: String,
    val displayName: String,
)

class DownloadPublisher(private val context: Context) {
    fun publish(task: TransferTask, address: ServerAddress, staging: File, remotePath: String): PublishedFile {
        if (!staging.exists()) throw java.io.IOException("临时文件不存在")
        val relative = remotePathRelative(remotePath, address, task.name)
        val directorySegments = relative.dropLast(1)
        val fileName = relative.lastOrNull()?.takeIf { it.isNotBlank() } ?: "未命名文件"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            publishMediaStore(task.accountName, directorySegments, fileName, staging)
        } else {
            publishLegacy(task.accountName, directorySegments, fileName, staging)
        }
    }

    private fun remotePathRelative(remotePath: String, address: ServerAddress, fallbackName: String): List<String> {
        val segments = RemotePath.localSegments(remotePath, address.basePath)
        if (segments.isNotEmpty()) return segments
        return listOf(RemotePath.safeFileName(fallbackName, "未命名文件"))
    }

    private fun accountSegment(name: String): String = RemotePath.safeSegment(name.ifBlank { "未命名站点" })

    private fun safeDir(segments: List<String>): String =
        segments.joinToString("/") { RemotePath.safeSegment(it) }.trim('/')

    private fun publishMediaStore(
        accountName: String,
        dirs: List<String>,
        originalName: String,
        staging: File,
    ): PublishedFile {
        val resolver = context.contentResolver
        val relativeDir = buildString {
            append(Environment.DIRECTORY_DOWNLOADS)
            append("/涟舟FTP/")
            append(accountSegment(accountName))
            if (dirs.isNotEmpty()) {
                append("/")
                append(safeDir(dirs))
            }
            append("/")
        }
        val fileName = uniqueMediaName(relativeDir, originalName)
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, Formatters.mimeOf(fileName))
            put(MediaStore.Downloads.RELATIVE_PATH, relativeDir)
            put(MediaStore.Downloads.IS_PENDING, 1)
            put(MediaStore.Downloads.SIZE, staging.length())
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw java.io.IOException("无法创建下载文件")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                staging.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
                out.flush()
            } ?: throw java.io.IOException("无法写入下载文件")
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            return PublishedFile(
                uri = uri.toString(),
                path = "$relativeDir$fileName",
                displayName = fileName,
            )
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    private fun uniqueMediaName(relativeDir: String, originalName: String): String {
        val resolver = context.contentResolver
        val safe = RemotePath.safeFileName(originalName, "file")
        for (index in 0..999) {
            val candidate = RemotePath.withSuffix(safe, index)
            val cursor = resolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Downloads._ID),
                "${MediaStore.Downloads.RELATIVE_PATH}=? AND ${MediaStore.Downloads.DISPLAY_NAME}=?",
                arrayOf(relativeDir, candidate),
                null,
            )
            val exists = cursor?.use { it.moveToFirst() } ?: false
            if (!exists) return candidate
        }
        return "${RemotePath.withSuffix(safe, 1000)}"
    }

    @Suppress("DEPRECATION")
    private fun publishLegacy(
        accountName: String,
        dirs: List<String>,
        originalName: String,
        staging: File,
    ): PublishedFile {
        val root = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "涟舟FTP/${accountSegment(accountName)}" + if (dirs.isEmpty()) "" else "/${safeDir(dirs)}",
        )
        if (!root.exists() && !root.mkdirs()) throw java.io.IOException("无法创建下载目录")
        val safe = RemotePath.safeFileName(originalName, "file")
        var target = File(root, safe)
        var index = 1
        while (target.exists()) {
            target = File(root, RemotePath.withSuffix(safe, index))
            index++
        }
        FileOutputStream(target).use { out ->
            staging.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
            out.flush()
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            target,
        )
        return PublishedFile(
            uri = uri.toString(),
            path = target.absolutePath,
            displayName = target.name,
        )
    }

    fun openUri(task: TransferTask): Uri? {
        if (task.localUri.isNotBlank()) return Uri.parse(task.localUri)
        if (task.localPath.isNotBlank()) {
            val file = File(task.localPath)
            if (file.exists()) {
                return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
        }
        return null
    }
}
