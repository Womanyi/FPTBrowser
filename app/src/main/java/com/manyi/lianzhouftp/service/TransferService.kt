package com.manyi.lianzhouftp.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.manyi.lianzhouftp.AppCore
import com.manyi.lianzhouftp.data.model.TransferStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class TransferService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private lateinit var engine: DownloadEngine
    private var scheduler: Job? = null
    private var notificationJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var foregroundStarted = false

    override fun onCreate() {
        super.onCreate()
        AppCore.init(this)
        engine = DownloadEngine(this, AppCore.transfers)
        TransferNotifications.ensureChannel(this)
        notificationJob = scope.launch {
            var last = 0L
            AppCore.transfers.tasks.collect { tasks ->
                val now = System.currentTimeMillis()
                if (now - last < 500) return@collect
                last = now
                runCatching {
                    if (foregroundStarted) {
                        val manager = getSystemService(android.app.NotificationManager::class.java)
                        manager?.notify(
                            TransferNotifications.NOTIFICATION_ID,
                            TransferNotifications.build(this@TransferService, tasks),
                        )
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureForeground()
        startScheduler()
        return START_NOT_STICKY
    }

    private fun ensureForeground() {
        if (!foregroundStarted) {
            val notification = TransferNotifications.build(this, AppCore.transfers.snapshot())
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else 0
            ServiceCompat.startForeground(this, TransferNotifications.NOTIFICATION_ID, notification, type)
            foregroundStarted = true
        }
        acquireWakeLock()
    }

    private fun startScheduler() {
        if (scheduler?.isActive == true) return
        scheduler = scope.launch {
            while (isActive) {
                val tasks = AppCore.transfers.snapshot()
                val activeJobs = jobs.keys.toSet()
                val queued = tasks.filter { it.status == TransferStatus.QUEUED && it.id !in activeJobs }
                val available = (AppCore.settings.concurrency - jobs.size).coerceAtLeast(0)
                queued.take(available).forEach { task ->
                    val job = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                        try {
                            engine.runTask(task.id)
                        } finally {
                            jobs.remove(task.id)
                        }
                    }
                    jobs[task.id] = job
                    job.start()
                }
                val hasWork = tasks.any { it.status == TransferStatus.RUNNING || it.status == TransferStatus.QUEUED }
                if (hasWork) acquireWakeLock() else releaseWakeLock()
                if (!hasWork && jobs.isEmpty()) {
                    delay(350)
                    val latest = AppCore.transfers.snapshot()
                    if (latest.none { it.status == TransferStatus.RUNNING || it.status == TransferStatus.QUEUED } && jobs.isEmpty()) {
                        stopSelfSafely()
                        return@launch
                    }
                }
                delay(450)
            }
        }
    }

    private fun stopSelfSafely() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        foregroundStarted = false
        releaseWakeLock()
        stopSelf()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val manager = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = manager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LianzhouFtp:transfer").apply {
            setReferenceCounted(false)
            acquire(30 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        jobs.values.forEach { runCatching { it.cancel() } }
        jobs.clear()
        scheduler?.cancel()
        notificationJob?.cancel()
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, TransferService::class.java),
                )
            }
        }
    }
}