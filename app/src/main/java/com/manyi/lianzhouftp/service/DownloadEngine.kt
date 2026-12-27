package com.manyi.lianzhouftp.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.manyi.lianzhouftp.AppCore
import com.manyi.lianzhouftp.data.TransferStore
import com.manyi.lianzhouftp.data.model.RemoteEntry
import com.manyi.lianzhouftp.data.model.TransferStatus
import com.manyi.lianzhouftp.data.model.TransferTask
import com.manyi.lianzhouftp.net.FtpConnection
import com.manyi.lianzhouftp.net.FtpErrors
import com.manyi.lianzhouftp.net.RemotePath
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.security.MessageDigest

class DownloadEngine(
    private val context: Context,
    private val store: TransferStore,
) {
    private val publisher = DownloadPublisher(context)
    private val root: File = File(
        context.getExternalFilesDir(null) ?: context.filesDir,
        "lianzhou_staging",
    ).apply { mkdirs() }
    private val publishMutex = Mutex()

    suspend fun runTask(taskId: String) {
        val task = store.get(taskId) ?: return
        if (task.status != TransferStatus.QUEUED && task.status != TransferStatus.RUNNING) return
        val account = AppCore.accounts.get(task.accountId)
        if (account == null) {
            store.markFailed(taskId, "账号已被删除")
            return
        }
        val address = account.addresses.firstOrNull { it.id == task.addressId } ?: account.activeAddress
        if (address == null) {
            store.markFailed(taskId, "地址已被删除")
            return
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            store.markFailed(taskId, "没有存储权限，无法保存到系统下载目录")
            return
        }
        store.markRunning(taskId)
        val connection = FtpConnection(account, address, account.password, AppCore.settings.timeoutSeconds * 1000)
        val cancelled = { statusOf(taskId) == TransferStatus.PAUSED || statusOf(taskId) == TransferStatus.CANCELED }
        try {
            connection.connect()
            if (task.isDirectory) {
                downloadDirectory(task, address, connection, cancelled)
            } else {
                downloadSingle(task, address, connection, cancelled)
            }
        } catch (t: Throwable) {
            val status = statusOf(taskId)
            when {
                status == TransferStatus.PAUSED -> {
                    store.updateProgress(taskId, store.get(taskId)?.bytesDone ?: 0L, store.get(taskId)?.totalBytes ?: 0L, 0)
                }
                status == TransferStatus.CANCELED -> {
                    deleteStaging(taskId)
                    store.updateProgress(taskId, store.get(taskId)?.bytesDone ?: 0L, store.get(taskId)?.totalBytes ?: 0L, 0)
                }
                t is FtpConnection.CanceledException -> Unit
                else -> store.markFailed(taskId, FtpErrors.friendly(t, "下载"))
            }
        } finally {
            connection.close()
            if (statusOf(taskId) == TransferStatus.DONE) deleteStaging(taskId)
        }
    }

    private fun statusOf(taskId: String): TransferStatus? = store.get(taskId)?.status

    private suspend fun downloadSingle(
        task: TransferTask,
        address: com.manyi.lianzhouftp.data.model.ServerAddress,
        connection: FtpConnection,
        cancelled: () -> Boolean,
    ) {
        val staging = stagingFile(task.id, task.remotePath)
        var lastBytes = if (staging.exists()) staging.length() else 0L
        var lastTime = System.currentTimeMillis()
        var speed = 0L
        connection.download(
            remotePath = task.remotePath,
            target = staging,
            knownSize = task.size,
            onProgress = { written, total ->
                val now = System.currentTimeMillis()
                if (now - lastTime >= 180) {
                    speed = if (now > lastTime) ((written - lastBytes) * 1000L / (now - lastTime)).coerceAtLeast(0) else 0
                    lastBytes = written
                    lastTime = now
                }
                val realTotal = if (total > 0) total else task.size
                store.updateProgress(task.id, written, realTotal, speed)
            },
            isCancelled = cancelled,
        )
        if (cancelled()) throw FtpConnection.CanceledException()
        store.updateProgress(task.id, staging.length(), staging.length(), 0)
        val published = publishMutex.withLock {
            publisher.publish(task, address, staging, task.remotePath)
        }
        staging.delete()
        store.markCompletedFile(task.id, task.remotePath)
        store.markDone(task.id, published.uri, published.path)
    }

    private suspend fun downloadDirectory(
        task: TransferTask,
        address: com.manyi.lianzhouftp.data.model.ServerAddress,
        connection: FtpConnection,
        cancelled: () -> Boolean,
    ) {
        val files = ArrayList<RemoteEntry>()
        collectFiles(connection, task.remotePath, HashSet(), files, cancelled)
        if (cancelled()) throw FtpConnection.CanceledException()
        val completed = task.completedFiles.toMutableSet()
        val totalBytes = files.sumOf { if (it.size > 0) it.size else 0L }
        var baseBytes = files.filter { it.path in completed }.sumOf { if (it.size > 0) it.size else 0L }
        store.update(task.id, persist = true) {
            it.copy(totalBytes = totalBytes, bytesDone = baseBytes)
        }
        var lastPublished: PublishedFile? = null
        var lastSpeed = 0L
        for (file in files) {
            if (cancelled()) throw FtpConnection.CanceledException()
            if (file.path in completed) continue
            val staging = stagingFile(task.id, file.path)
            var fileLastBytes = if (staging.exists()) staging.length() else 0L
            var fileLastTime = System.currentTimeMillis()
            connection.download(
                remotePath = file.path,
                target = staging,
                knownSize = file.size,
                onProgress = { written, total ->
                    val now = System.currentTimeMillis()
                    if (now - fileLastTime >= 180) {
                        lastSpeed = if (now > fileLastTime) ((written - fileLastBytes) * 1000L / (now - fileLastTime)).coerceAtLeast(0) else 0
                        fileLastBytes = written
                        fileLastTime = now
                    }
                    val overallTotal = if (totalBytes > 0) totalBytes else baseBytes + total
                    store.updateProgress(task.id, baseBytes + written, overallTotal, lastSpeed)
                },
                isCancelled = cancelled,
            )
            if (cancelled()) throw FtpConnection.CanceledException()
            val fileSize = if (file.size > 0) file.size else staging.length()
            val published = publishMutex.withLock {
                publisher.publish(task, address, staging, file.path)
            }
            lastPublished = published
            staging.delete()
            completed.add(file.path)
            baseBytes += fileSize
            store.updateProgress(task.id, baseBytes, if (totalBytes > 0) totalBytes else baseBytes, 0)
            store.markCompletedFile(task.id, file.path)
        }
        if (cancelled()) throw FtpConnection.CanceledException()
        store.markDone(
            task.id,
            lastPublished?.uri.orEmpty(),
            lastPublished?.path.orEmpty(),
        )
    }

    private fun collectFiles(
        connection: FtpConnection,
        path: String,
        visited: MutableSet<String>,
        out: MutableList<RemoteEntry>,
        cancelled: () -> Boolean,
    ) {
        if (!visited.add(RemotePath.normalize(path))) return
        if (cancelled()) throw FtpConnection.CanceledException()
        val children = connection.list(path)
        for (child in children) {
            if (cancelled()) throw FtpConnection.CanceledException()
            if (child.isDirectory) {
                collectFiles(connection, child.path, visited, out, cancelled)
            } else {
                out.add(child)
            }
        }
    }

    private fun stagingDir(taskId: String): File =
        File(root, taskId).apply { mkdirs() }

    private fun stagingFile(taskId: String, remotePath: String): File {
        val safe = RemotePath.safeFileName(RemotePath.name(remotePath), "file")
        val hash = sha256(remotePath).take(20)
        return File(stagingDir(taskId), "${hash}_$safe")
    }

    private fun deleteStaging(taskId: String) {
        File(root, taskId).listFiles()?.forEach { runCatching { it.delete() } }
        runCatching { File(root, taskId).delete() }
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}