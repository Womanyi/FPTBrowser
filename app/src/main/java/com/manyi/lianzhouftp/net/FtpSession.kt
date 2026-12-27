package com.manyi.lianzhouftp.net

import com.manyi.lianzhouftp.data.model.Account
import com.manyi.lianzhouftp.data.model.RemoteEntry
import com.manyi.lianzhouftp.data.model.ServerAddress
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileInputStream
import java.io.IOException

/**
 * 浏览页使用的会话。命令串行执行，空闲断线后下一次操作自动重连。
 * 下载/上传任务各自使用独立 FtpConnection，避免互相阻塞。
 */
class FtpSession(
    private val account: Account,
    private val address: ServerAddress,
    private val timeoutMillis: Int,
) {
    private val mutex = Mutex()
    private var connection: FtpConnection? = null

    private fun ensureConnected(): FtpConnection {
        connection?.takeIf { it.isConnected }?.let { return it }
        val fresh = FtpConnection(account, address, account.password, timeoutMillis)
        fresh.connect()
        connection = fresh
        return fresh
    }

    suspend fun list(path: String): List<RemoteEntry> = mutex.withLock {
        try {
            ensureConnected().list(path)
        } catch (first: Throwable) {
            connection?.close()
            connection = null
            if (first is IOException) {
                ensureConnected().list(path)
            } else throw first
        }
    }

    suspend fun currentPath(): String = mutex.withLock {
        ensureConnected().currentDirectory()
    }

    suspend fun makeDirectory(path: String) = mutex.withLock {
        ensureConnected().makeDirectory(path)
    }

    suspend fun rename(from: String, to: String) = mutex.withLock {
        ensureConnected().rename(from, to)
    }

    suspend fun delete(path: String, isDirectory: Boolean, onProgress: ((String) -> Unit)? = null): List<String> =
        mutex.withLock {
            if (isDirectory) ensureConnected().deleteRecursive(path, onProgress)
            else {
                ensureConnected().deleteOne(path, false)
                emptyList()
            }
        }

    suspend fun updateActivePath(path: String) {
        // 路径记录由 AccountStore 负责，本方法只保留接口语义。
    }

    suspend fun remoteExists(path: String): Boolean = mutex.withLock {
        ensureConnected().remoteExists(path)
    }

    suspend fun upload(
        local: File,
        remotePath: String,
        onProgress: (Long, Long) -> Unit,
        isCancelled: () -> Boolean,
    ) = mutex.withLock {
        val conn = ensureConnected()
        FileInputStream(local).use { input ->
            conn.upload(remotePath, input, local.length(), onProgress, isCancelled)
        }
    }

    suspend fun test(): ConnectionInfo = mutex.withLock {
        val started = System.currentTimeMillis()
        val conn = ensureConnected()
        val pwd = conn.currentDirectory()
        ConnectionInfo(address.host, pwd, System.currentTimeMillis() - started)
    }

    fun close() {
        connection?.close()
        connection = null
    }

    companion object {
        suspend fun testConnection(account: Account, address: ServerAddress, timeoutMillis: Int): ConnectionInfo {
            val conn = FtpConnection(account, address, account.password, timeoutMillis)
            return try {
                conn.test()
            } finally {
                conn.close()
            }
        }
    }
}