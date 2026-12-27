package com.manyi.lianzhouftp.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.manyi.lianzhouftp.R
import com.manyi.lianzhouftp.data.model.TransferStatus
import com.manyi.lianzhouftp.data.model.TransferTask
import com.manyi.lianzhouftp.ui.MainActivity
import com.manyi.lianzhouftp.util.Formatters

object TransferNotifications {
    const val CHANNEL_ID = "lianzhou_transfers"
    const val NOTIFICATION_ID = 2101

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.service_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.service_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun build(context: Context, tasks: List<TransferTask>): Notification {
        val active = tasks.filter { it.status == TransferStatus.RUNNING || it.status == TransferStatus.QUEUED }
        val running = active.filter { it.status == TransferStatus.RUNNING }
        val totalBytes = active.sumOf { it.totalBytes }
        val doneBytes = active.sumOf { it.bytesDone }
        val speed = running.sumOf { it.speed }
        val title = when {
            active.isNotEmpty() -> context.getString(R.string.notification_title)
            tasks.any { it.status == TransferStatus.FAILED } -> context.getString(R.string.notification_failed)
            else -> context.getString(R.string.notification_done)
        }
        val text = if (active.isNotEmpty()) {
            context.getString(
                R.string.notification_progress,
                active.size,
                if (speed > 0) Formatters.speed(speed) else context.getString(R.string.waiting),
            )
        } else {
            context.getString(R.string.notification_done)
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra("open_transfers", true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            21,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pending)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setOngoing(active.isNotEmpty())
            .setAutoCancel(false)
            .setShowWhen(false)
        if (active.isNotEmpty()) {
            if (totalBytes > 0) {
                builder.setProgress(100, ((doneBytes * 100) / totalBytes).toInt().coerceIn(0, 100), false)
            } else {
                builder.setProgress(0, 0, true)
            }
        }
        return builder.build()
    }
}