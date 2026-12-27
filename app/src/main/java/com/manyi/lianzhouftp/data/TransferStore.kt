package com.manyi.lianzhouftp.data

import android.content.Context
import com.manyi.lianzhouftp.data.model.TransferStatus
import com.manyi.lianzhouftp.data.model.TransferTask
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class TransferStore(context: Context) {
    private val file = File(context.filesDir, "transfers.json")
    private val lock = Any()
    private val _tasks = MutableStateFlow<List<TransferTask>>(emptyList())
    val tasks: StateFlow<List<TransferTask>> = _tasks.asStateFlow()
    private var lastPersist = 0L

    init {
        _tasks.value = readFromDisk()
    }

    fun snapshot(): List<TransferTask> = _tasks.value

    fun get(id: String): TransferTask? = _tasks.value.firstOrNull { it.id == id }

    fun add(newTasks: List<TransferTask>): List<TransferTask> {
        if (newTasks.isEmpty()) return emptyList()
        synchronized(lock) {
            val current = _tasks.value.toMutableList()
            val existing = current.filter { !it.status.isFinished }
                .map { it.accountId to it.remotePath }
                .toMutableSet()
            val added = ArrayList<TransferTask>()
            newTasks.forEach { task ->
                val key = task.accountId to task.remotePath
                if (existing.add(key)) {
                    current.add(task)
                    added.add(task)
                }
            }
            if (added.isNotEmpty()) {
                _tasks.value = current
                persistNowLocked()
            }
            return added
        }
    }

    fun update(
        id: String,
        persist: Boolean = false,
        transform: (TransferTask) -> TransferTask,
    ): TransferTask? {
        synchronized(lock) {
            val current = _tasks.value.toMutableList()
            val index = current.indexOfFirst { it.id == id }
            if (index < 0) return null
            val updated = transform(current[index]).copy(updatedAt = System.currentTimeMillis())
            current[index] = updated
            _tasks.value = current
            if (persist) persistNowLocked() else maybePersistLocked()
            return updated
        }
    }

    fun updateProgress(id: String, bytesDone: Long, totalBytes: Long, speed: Long) {
        update(id) {
            it.copy(
                bytesDone = bytesDone.coerceAtLeast(0),
                totalBytes = totalBytes.coerceAtLeast(0),
                speed = speed.coerceAtLeast(0),
            )
        }
    }

    fun markRunning(id: String) {
        update(id, persist = true) {
            it.copy(status = TransferStatus.RUNNING, speed = 0, error = "")
        }
    }

    fun markDone(id: String, localUri: String, localPath: String) {
        update(id, persist = true) {
            it.copy(
                status = TransferStatus.DONE,
                speed = 0,
                error = "",
                bytesDone = if (it.totalBytes > 0) it.totalBytes else it.bytesDone,
                localUri = localUri,
                localPath = localPath,
            )
        }
    }

    fun markFailed(id: String, message: String) {
        update(id, persist = true) {
            it.copy(status = TransferStatus.FAILED, speed = 0, error = message)
        }
    }

    fun markCompletedFile(id: String, remotePath: String) {
        update(id, persist = true) { it.markCompletedFile(remotePath) }
    }

    fun pause(id: String) {
        update(id, persist = true) {
            if (it.status == TransferStatus.RUNNING || it.status == TransferStatus.QUEUED)
                it.copy(status = TransferStatus.PAUSED, speed = 0)
            else it
        }
    }

    fun resume(id: String) {
        update(id, persist = true) {
            if (it.status == TransferStatus.PAUSED || it.status == TransferStatus.FAILED)
                it.copy(status = TransferStatus.QUEUED, speed = 0, error = "")
            else it
        }
    }

    fun cancel(id: String) {
        update(id, persist = true) {
            it.copy(status = TransferStatus.CANCELED, speed = 0)
        }
    }

    fun retry(id: String) {
        update(id, persist = true) {
            it.copy(status = TransferStatus.QUEUED, speed = 0, error = "")
        }
    }

    fun remove(id: String) {
        synchronized(lock) {
            _tasks.value = _tasks.value.filterNot { it.id == id }
            persistNowLocked()
        }
    }

    fun clearFinished() {
        synchronized(lock) {
            _tasks.value = _tasks.value.filterNot { it.status.isFinished }
            persistNowLocked()
        }
    }

    fun activeCount(): Int = _tasks.value.count { it.status == TransferStatus.RUNNING || it.status == TransferStatus.QUEUED }

    fun runningCount(): Int = _tasks.value.count { it.status == TransferStatus.RUNNING }

    fun totalSpeed(): Long = _tasks.value.sumOf { if (it.status == TransferStatus.RUNNING) it.speed else 0L }

    fun failedCount(): Int = _tasks.value.count { it.status == TransferStatus.FAILED }

    fun persistNow() {
        synchronized(lock) { persistNowLocked() }
    }

    private fun maybePersistLocked() {
        val now = System.currentTimeMillis()
        if (now - lastPersist >= 1500) persistNowLocked()
    }

    private fun persistNowLocked() {
        lastPersist = System.currentTimeMillis()
        runCatching { writeToDisk(_tasks.value) }
    }

    private fun readFromDisk(): List<TransferTask> {
        val root = JsonFiles.read(file) ?: return emptyList()
        val array = root.optJSONArray("tasks") ?: return emptyList()
        val result = ArrayList<TransferTask>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            runCatching { parse(obj) }.getOrNull()?.let(result::add)
        }
        return result.map { task ->
            if (task.status == TransferStatus.RUNNING || task.status == TransferStatus.QUEUED) {
                task.copy(status = TransferStatus.PAUSED, speed = 0, error = "上次退出时任务未完成，已暂停")
            } else task
        }
    }

    private fun parse(obj: JSONObject): TransferTask {
        val completed = ArrayList<String>()
        obj.optJSONArray("completedFiles")?.let { array ->
            for (i in 0 until array.length()) {
                array.optString(i).takeIf { it.isNotBlank() }?.let(completed::add)
            }
        }
        return TransferTask(
            id = obj.optString("id"),
            accountId = obj.optString("accountId"),
            accountName = obj.optString("accountName"),
            addressId = obj.optString("addressId"),
            remotePath = obj.optString("remotePath"),
            name = obj.optString("name"),
            isDirectory = obj.optBoolean("isDirectory"),
            size = obj.optLong("size", -1L),
            status = runCatching { TransferStatus.valueOf(obj.optString("status")) }
                .getOrDefault(TransferStatus.PAUSED),
            bytesDone = obj.optLong("bytesDone", 0L),
            totalBytes = obj.optLong("totalBytes", 0L),
            speed = 0,
            error = obj.optString("error"),
            localUri = obj.optString("localUri"),
            localPath = obj.optString("localPath"),
            completedFiles = completed,
            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
        )
    }

    private fun writeToDisk(list: List<TransferTask>) {
        val root = JSONObject().put("version", 1)
        val array = JSONArray()
        list.forEach { task ->
            array.put(
                JSONObject().apply {
                    put("id", task.id)
                    put("accountId", task.accountId)
                    put("accountName", task.accountName)
                    put("addressId", task.addressId)
                    put("remotePath", task.remotePath)
                    put("name", task.name)
                    put("isDirectory", task.isDirectory)
                    put("size", task.size)
                    put("status", task.status.name)
                    put("bytesDone", task.bytesDone)
                    put("totalBytes", task.totalBytes)
                    put("error", task.error)
                    put("localUri", task.localUri)
                    put("localPath", task.localPath)
                    put("completedFiles", JSONArray(task.completedFiles))
                    put("createdAt", task.createdAt)
                    put("updatedAt", task.updatedAt)
                }
            )
        }
        root.put("tasks", array)
        JsonFiles.write(file, root)
    }
}