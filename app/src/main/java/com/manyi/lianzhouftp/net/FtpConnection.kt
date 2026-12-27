package com.manyi.lianzhouftp.net

import com.manyi.lianzhouftp.data.model.Account
import com.manyi.lianzhouftp.data.model.FtpProtocol
import com.manyi.lianzhouftp.data.model.RemoteEntry
import com.manyi.lianzhouftp.data.model.ServerAddress
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPFile
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient
import org.apache.commons.net.util.TrustManagerUtils
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.SocketTimeoutException

data class ConnectionInfo(
    val server: String,
    val workingDirectory: String,
    val elapsedMs: Long,
)

/**
 * 一次 FTP 连接。所有耗时的网络操作都必须在 IO 线程执行。
 * 不持有密码的日志，不把服务器原始错误直接抛给 UI。
 */
class FtpConnection(
    private val account: Account,
    private val address: ServerAddress,
    private val password: String,
    private val timeoutMillis: Int,
) : Closeable {
    private var client: FTPClient? = null
    private var mlstSupported: Boolean? = null

    val isConnected: Boolean
        get() = client?.isConnected == true

    fun connect() {
        if (isConnected) return
        disconnect()
        val host = address.host.trim()
        if (host.isBlank()) throw FtpException("服务器地址为空")
        val port = address.port.coerceIn(1, 65535)
        val ftp: FTPClient = createClient()
        ftp.setConnectTimeout(timeoutMillis)
        ftp.setDefaultTimeout(timeoutMillis)
        ftp.setControlEncoding(if (address.encoding.equals("AUTO", true)) "UTF-8" else address.encoding)
        if (address.encoding.equals("AUTO", true)) {
            runCatching { ftp.setAutodetectUTF8(true) }
        }
        ftp.setListHiddenFiles(true)
        ftp.setBufferSize(64 * 1024)
        try {
            ftp.connect(host, port)
            if (!FTPReply.isPositiveCompletion(ftp.replyCode)) {
                throw FtpException(
                    FtpErrors.replyMessage(ftp.replyCode, ftp.replyString),
                    ftp.replyCode,
                )
            }
            val user = account.username.ifBlank { "anonymous" }
            val pass = if (account.username.isBlank() && password.isBlank()) "anonymous@" else password
            if (!ftp.login(user, pass)) {
                val code = ftp.replyCode
                throw FtpException(FtpErrors.replyMessage(code, ftp.replyString), code)
            }
            if (ftp is FTPSClient) {
                runCatching { ftp.execPBSZ(0L) }
                ftp.execPROT("P")
            }
            ftp.enterLocalPassiveMode()
            ftp.setFileType(FTP.BINARY_FILE_TYPE)
            client = ftp
        } catch (t: Throwable) {
            runCatching { ftp.disconnect() }
            client = null
            if (t is FtpException) throw t
            throw FtpException(FtpErrors.friendly(t, "连接"), cause = t)
        }
    }

    private fun createClient(): FTPClient {
        if (address.protocol == FtpProtocol.FTP) return FTPClient()
        val ftp = FTPSClient("TLS", address.protocol == FtpProtocol.FTPS)
        if (!address.strictTls) {
            ftp.setTrustManager(TrustManagerUtils.getAcceptAllTrustManager())
            ftp.setHostnameVerifier { _, _ -> true }
            ftp.setEndpointCheckingEnabled(false)
        } else {
            ftp.setEndpointCheckingEnabled(true)
        }
        return ftp
    }

    private fun requireClient(): FTPClient =
        client?.takeIf { it.isConnected } ?: throw FtpException("连接已断开，请重试")

    fun currentDirectory(): String = runCatching { requireClient().printWorkingDirectory() }
        .getOrNull()?.takeIf { it.isNotBlank() } ?: address.basePath

    fun test(): ConnectionInfo {
        val started = System.currentTimeMillis()
        connect()
        val pwd = currentDirectory()
        val elapsed = System.currentTimeMillis() - started
        val server = runCatching { requireClient().systemType }.getOrNull().orEmpty()
        return ConnectionInfo(server.ifBlank { address.host }, pwd, elapsed)
    }

    private fun ensureBasePath(): String {
        val base = RemotePath.normalize(address.basePath.ifBlank { "/" })
        val current = runCatching { requireClient().printWorkingDirectory() }.getOrNull()
        if (current.isNullOrBlank() || RemotePath.normalize(current) != base) {
            if (!requireClient().changeWorkingDirectory(base)) {
                // 某些服务器不支持 CWD /；保留根目录。
                if (base != "/") {
                    throw FtpException("无法进入根路径 $base", requireClient().replyCode)
                }
            }
        }
        return base
    }

    fun list(path: String): List<RemoteEntry> {
        val ftp = requireClient()
        val target = RemotePath.normalize(path)
        ensureBasePath()
        var files: Array<FTPFile>? = null
        var lastError: Throwable? = null
        if (mlstSupported != false) {
            try {
                val ml = ftp.mlistDir(target)
                // 部分 IIS 对 MLSD 返回 500，但 mlistDir 会返回空数组而不是抛异常。
                // 只有“确实成功”的 MLSD 才采用，否则回退到 LIST。
                if (ml != null && (ml.isNotEmpty() || FTPReply.isPositiveCompletion(ftp.replyCode))) {
                    files = ml
                    mlstSupported = true
                } else {
                    files = null
                    mlstSupported = false
                }
            } catch (t: Throwable) {
                lastError = t
                mlstSupported = false
            }
        }
        if (files == null || (files.isEmpty() && !FTPReply.isPositiveCompletion(ftp.replyCode))) {
            try {
                files = ftp.listFiles(target)
            } catch (t: Throwable) {
                throw FtpException(
                    FtpErrors.replyMessage(ftp.replyCode, ftp.replyString),
                    ftp.replyCode,
                    t,
                )
            }
        }
        if (files == null) {
            throw FtpException(
                lastError?.message ?: FtpErrors.replyMessage(ftp.replyCode, ftp.replyString),
                ftp.replyCode,
                lastError,
            )
        }
        val entries = files.asSequence()
            .filter { it.name != "." && it.name != ".." }
            .map { file ->
                val isDir = file.isDirectory && !file.isSymbolicLink
                RemoteEntry(
                    name = file.name,
                    path = RemotePath.child(target, file.name),
                    size = if (isDir) -1L else file.size,
                    modified = file.timestamp?.timeInMillis ?: 0L,
                    isDirectory = isDir,
                    isSymlink = file.isSymbolicLink,
                )
            }
            .sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
            .toList()
        return entries
    }

    fun makeDirectory(path: String) {
        val target = RemotePath.normalize(path)
        if (target == "/") throw FtpException("不能在根目录创建文件夹")
        if (!requireClient().makeDirectory(target)) {
            val parent = RemotePath.parent(target)
            val exists = runCatching { list(parent).any { it.name == RemotePath.name(target) && it.isDirectory } }
                .getOrDefault(false)
            if (!exists) {
                throw FtpException("创建文件夹失败：${FtpErrors.replyMessage(requireClient().replyCode, requireClient().replyString)}")
            }
        }
    }

    fun rename(from: String, to: String) {
        val source = RemotePath.normalize(from)
        val target = RemotePath.normalize(to)
        if (source == "/" || target == "/") throw FtpException("不能重命名根目录")
        if (!requireClient().rename(source, target)) {
            throw FtpException("重命名失败：${FtpErrors.replyMessage(requireClient().replyCode, requireClient().replyString)}")
        }
    }

    /** 递归删除；根目录 / 根路径绝不允许删除。 */
    fun deleteRecursive(path: String, onProgress: ((String) -> Unit)? = null): List<String> {
        val target = RemotePath.normalize(path)
        if (target == "/" || target == RemotePath.normalize(address.basePath)) {
            throw FtpException("根目录不能删除")
        }
        val failures = ArrayList<String>()
        deleteInternal(target, onProgress, failures, HashSet())
        return failures
    }

    private fun deleteInternal(
        path: String,
        onProgress: ((String) -> Unit)?,
        failures: MutableList<String>,
        visited: MutableSet<String>,
    ) {
        if (!visited.add(path)) return
        val children = runCatching { list(path) }.getOrElse { error ->
            failures.add("${RemotePath.name(path)}：${FtpErrors.friendly(error, "读取目录")}")
            return
        }
        if (children.isEmpty()) {
            // 空目录或空文件：交给 removeDirectory/deleteFile 判断
            tryDelete(path, true, failures)
            return
        }
        children.forEach { child ->
            if (child.isDirectory) {
                deleteInternal(child.path, onProgress, failures, visited)
            } else {
                try {
                    if (!requireClient().deleteFile(child.path)) {
                        failures.add("${child.name}：${FtpErrors.replyMessage(requireClient().replyCode, requireClient().replyString)}")
                    } else {
                        onProgress?.invoke(child.path)
                    }
                } catch (t: Throwable) {
                    failures.add("${child.name}：${FtpErrors.friendly(t, "删除")}")
                }
            }
        }
        if (!tryDelete(path, true, failures)) {
            // tryDelete 已经把失败原因写入列表
        }
    }

    private fun tryDelete(path: String, directory: Boolean, failures: MutableList<String>): Boolean {
        val ftp = requireClient()
        return runCatching {
            val ok = if (directory) ftp.removeDirectory(path) else ftp.deleteFile(path)
            if (!ok) {
                // 有些服务器不告诉类型；目录失败后再尝试文件。
                val fallback = if (directory) ftp.deleteFile(path) else ftp.removeDirectory(path)
                if (fallback) {
                    failures.add("${RemotePath.name(path)}：已按其它类型删除")
                    true
                } else {
                    val msg = FtpErrors.replyMessage(ftp.replyCode, ftp.replyString)
                    failures.add("${RemotePath.name(path)}：$msg")
                    false
                }
            } else true
        }.getOrElse {
            failures.add("${RemotePath.name(path)}：${FtpErrors.friendly(it, "删除")}")
            false
        }
    }

    fun deleteOne(path: String, isDirectory: Boolean): Boolean {
        val target = RemotePath.normalize(path)
        if (target == "/" || target == RemotePath.normalize(address.basePath)) {
            throw FtpException("根目录不能删除")
        }
        return if (isDirectory) {
            val failures = deleteRecursive(target)
            if (failures.isNotEmpty()) throw FtpException(failures.take(3).joinToString("；"))
            true
        } else {
            val ok = requireClient().deleteFile(target)
            if (!ok) throw FtpException(FtpErrors.replyMessage(requireClient().replyCode, requireClient().replyString))
            true
        }
    }

    fun download(
        remotePath: String,
        target: File,
        knownSize: Long,
        onProgress: (Long, Long) -> Unit,
        isCancelled: () -> Boolean,
    ) {
        val ftp = requireClient()
        val path = RemotePath.normalize(remotePath)
        var offset = if (target.exists()) target.length() else 0L
        if (knownSize in 1..offset) offset = 0L
        if (offset > 0) ftp.setRestartOffset(offset) else ftp.setRestartOffset(0L)
        val input = ftp.retrieveFileStream(path)
            ?: throw FtpException(FtpErrors.replyMessage(ftp.replyCode, ftp.replyString), ftp.replyCode)
        var total = if (knownSize > 0) knownSize else offset
        var written = offset
        try {
            FileOutputStream(target, offset > 0).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    if (isCancelled()) throw CanceledException()
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    written += read
                    if (total < written) total = written
                    onProgress(written, total)
                }
                output.flush()
            }
        } finally {
            runCatching { input.close() }
            runCatching { ftp.completePendingCommand() }
        }
    }

    fun upload(
        remotePath: String,
        input: InputStream,
        knownSize: Long,
        onProgress: (Long, Long) -> Unit,
        isCancelled: () -> Boolean,
    ) {
        val ftp = requireClient()
        val path = RemotePath.normalize(remotePath)
        val output = ftp.storeFileStream(path)
            ?: throw FtpException(FtpErrors.replyMessage(ftp.replyCode, ftp.replyString), ftp.replyCode)
        var written = 0L
        try {
            val buffer = ByteArray(64 * 1024)
            while (true) {
                if (isCancelled()) throw CanceledException()
                val read = input.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
                written += read
                onProgress(written, knownSize.coerceAtLeast(written))
            }
            output.flush()
        } finally {
            runCatching { output.close() }
            runCatching { ftp.completePendingCommand() }
        }
    }

    fun remoteExists(path: String): Boolean {
        val target = RemotePath.normalize(path)
        val parent = RemotePath.parent(target)
        return runCatching { list(parent).any { it.name == RemotePath.name(target) } }.getOrDefault(false)
    }

    fun changeTo(path: String): Boolean =
        runCatching { requireClient().changeWorkingDirectory(RemotePath.normalize(path)) }.getOrDefault(false)

    override fun close() {
        disconnect()
    }

    private fun disconnect() {
        val ftp = client ?: return
        client = null
        runCatching { if (ftp.isConnected) ftp.logout() }
        runCatching { if (ftp.isConnected) ftp.disconnect() }
    }

    class CanceledException : IOException("已取消")
}
