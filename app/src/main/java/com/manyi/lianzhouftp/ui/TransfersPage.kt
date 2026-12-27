package com.manyi.lianzhouftp.ui

import android.content.Intent
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.lifecycle.lifecycleScope
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.manyi.lianzhouftp.AppCore
import com.manyi.lianzhouftp.R
import com.manyi.lianzhouftp.data.model.FileKind
import com.manyi.lianzhouftp.data.model.TransferStatus
import com.manyi.lianzhouftp.data.model.TransferTask
import com.manyi.lianzhouftp.service.DownloadPublisher
import com.manyi.lianzhouftp.service.TransferService
import com.manyi.lianzhouftp.ui.design.WeilianDialogs
import com.manyi.lianzhouftp.ui.design.card
import com.manyi.lianzhouftp.ui.design.color
import com.manyi.lianzhouftp.ui.design.colorState
import com.manyi.lianzhouftp.ui.design.dp
import com.manyi.lianzhouftp.ui.design.gradientBg
import com.manyi.lianzhouftp.ui.design.image
import com.manyi.lianzhouftp.ui.design.primaryButton
import com.manyi.lianzhouftp.ui.design.roundedBg
import com.manyi.lianzhouftp.ui.design.tag
import com.manyi.lianzhouftp.ui.design.textButton
import com.manyi.lianzhouftp.ui.design.textView
import com.manyi.lianzhouftp.ui.widget.FileTypeIconView
import com.manyi.lianzhouftp.util.Formatters
import kotlinx.coroutines.launch
import java.util.Locale

class TransfersPage(private val owner: MainActivity) : FrameLayout(owner) {
    private val scroll = ScrollView(owner)
    private val content = LinearLayout(owner)
    private val taskList = LinearLayout(owner)
    private var summary: LinearLayout? = null
    private var emptyBox: View? = null

    init {
        setBackgroundColor(owner.color(R.color.weilian_background))
        scroll.isFillViewport = true
        scroll.clipToPadding = false
        addView(scroll, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(owner.dp(18), owner.dp(16), owner.dp(18), owner.dp(26))
        scroll.addView(content)
        content.addView(owner.textView("传输中心", 25f, R.color.weilian_on_background, true))
        content.addView(owner.textView("下载任务会安静地在后台继续", 12f, R.color.weilian_on_surface_variant).apply {
            setPadding(0, owner.dp(4), 0, owner.dp(14))
        })
        summary = buildSummary(AppCore.transfers.snapshot())
        content.addView(summary)
        val header = LinearLayout(owner).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, owner.dp(16), 0, owner.dp(6))
        }
        header.addView(owner.textView("任务", 17f, R.color.weilian_on_background, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val clear = textButton(owner.getString(R.string.clear_finished), R.color.weilian_on_surface_variant)
        clear.setOnClickListener {
            AppCore.transfers.clearFinished()
             refresh()
        }
        header.addView(clear)
        content.addView(header)
        taskList.orientation = LinearLayout.VERTICAL
        content.addView(taskList)
        refresh()
        owner.lifecycleScope.launch {
            AppCore.transfers.tasks.collect {
                if (isAttachedToWindow) refresh()
            }
        }
    }

    fun onShown() = refresh()

    fun refresh() {
        val tasks = AppCore.transfers.snapshot()
        summary?.let {
            content.removeView(it)
            val fresh = buildSummary(tasks)
            summary = fresh
            content.addView(fresh, 2)
        }
        taskList.removeAllViews()
        if (tasks.isEmpty()) {
            taskList.addView(buildEmpty())
            return
        }
        val sorted = tasks.sortedWith(
            compareBy<TransferTask> {
                when (it.status) {
                    TransferStatus.RUNNING -> 0
                    TransferStatus.QUEUED -> 1
                    TransferStatus.PAUSED -> 2
                    TransferStatus.FAILED -> 3
                    TransferStatus.DONE -> 4
                    TransferStatus.CANCELED -> 5
                }
            }.thenByDescending { it.createdAt }
        )
        sorted.forEach { task -> taskList.addView(buildTask(task)) }
    }

    private fun buildSummary(tasks: List<TransferTask>): LinearLayout {
        val active = tasks.count { it.status == TransferStatus.RUNNING || it.status == TransferStatus.QUEUED || it.status == TransferStatus.PAUSED }
        val running = tasks.count { it.status == TransferStatus.RUNNING }
        val speed = tasks.filter { it.status == TransferStatus.RUNNING }.sumOf { it.speed }
        val failed = tasks.count { it.status == TransferStatus.FAILED }
        val card = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            background = gradientBg(22f, owner.color(R.color.weilian_header_start), owner.color(R.color.weilian_header_end))
            setPadding(owner.dp(18), owner.dp(16), owner.dp(18), owner.dp(15))
        }
        card.addView(owner.textView(if (active > 0) "正在把文件带回来" else "所有任务都歇下来了", 13f, R.color.weilian_white, true).apply {
            alpha = 0.92f
        })
        val stats = LinearLayout(owner).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, owner.dp(12), 0, 0)
        }
        stats.addView(statBlock("$active", "队列中"), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        stats.addView(statBlock("$running", "下载中"), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        stats.addView(statBlock(if (speed > 0) Formatters.speed(speed) else "0 B/s", "总速度"), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f))
        stats.addView(statBlock("$failed", "失败"), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(stats)
        return card
    }

    private fun statBlock(value: String, label: String): View {
        val box = LinearLayout(owner).apply { orientation = LinearLayout.VERTICAL }
        box.addView(owner.textView(value, 20f, R.color.weilian_white, true).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        box.addView(owner.textView(label, 10f, R.color.weilian_white).apply {
            alpha = 0.72f
            setPadding(0, owner.dp(3), 0, 0)
        })
        return box
    }

    private fun buildTask(task: TransferTask): View {
        val card = card()
        val body = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(owner.dp(14), owner.dp(12), owner.dp(14), owner.dp(9))
        }
        val header = LinearLayout(owner).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val kind = FileKind.of(task.name, task.isDirectory)
        val icon = FileTypeIconView(owner, kind)
        header.addView(icon, LinearLayout.LayoutParams(owner.dp(34), owner.dp(34)))
        val titles = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(owner.dp(10), 0, owner.dp(6), 0)
        }
        titles.addView(owner.textView(task.name, 13.5f, R.color.weilian_on_surface, true).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        titles.addView(owner.textView("${task.accountName} · ${task.remotePath}", 10.5f, R.color.weilian_on_surface_variant).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, owner.dp(3), 0, 0)
        })
        header.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(statusTag(task.status))
        body.addView(header)
        if (task.status == TransferStatus.RUNNING || task.status == TransferStatus.QUEUED || task.status == TransferStatus.PAUSED) {
            val progress = LinearProgressIndicator(owner).apply {
                max = 100
                setProgressCompat(task.progress, false)
                setTrackColor(owner.color(R.color.weilian_primary_container))
                setIndicatorColor(owner.color(R.color.weilian_primary))
                setTrackCornerRadius(owner.dp(4))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, owner.dp(5)).apply {
                    topMargin = owner.dp(10)
                }
            }
            body.addView(progress)
        }
        val metaText = when {
            task.status == TransferStatus.RUNNING -> buildString {
                append(task.displaySize)
                if (task.speed > 0) append(" · ").append(Formatters.speed(task.speed))
            }
            task.status == TransferStatus.FAILED -> task.error.ifBlank { owner.getString(R.string.failed) }
            task.status == TransferStatus.DONE -> task.localPath.ifBlank { owner.getString(R.string.completed) }
            task.status == TransferStatus.PAUSED -> task.displaySize
            task.status == TransferStatus.QUEUED -> owner.getString(R.string.waiting)
            else -> ""
        }
        if (metaText.isNotBlank()) {
            body.addView(owner.textView(metaText, 10.5f, if (task.status == TransferStatus.FAILED) R.color.weilian_error else R.color.weilian_on_surface_variant).apply {
                setPadding(0, owner.dp(6), 0, 0)
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
        }
        val actions = LinearLayout(owner).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        when (task.status) {
            TransferStatus.RUNNING, TransferStatus.QUEUED -> {
                actions.addView(textButton(owner.getString(R.string.pause), R.color.weilian_on_surface_variant).apply {
                    setOnClickListener { AppCore.transfers.pause(task.id) }
                })
                actions.addView(textButton(owner.getString(R.string.cancel_task), R.color.weilian_error).apply {
                    setOnClickListener { confirmCancel(task) }
                })
            }
            TransferStatus.PAUSED -> {
                actions.addView(textButton(owner.getString(R.string.resume), R.color.weilian_primary).apply {
                    setOnClickListener {
                        AppCore.transfers.resume(task.id)
                        TransferService.start(owner)
                    }
                })
                actions.addView(textButton(owner.getString(R.string.cancel_task), R.color.weilian_error).apply {
                    setOnClickListener { confirmCancel(task) }
                })
            }
            TransferStatus.FAILED -> {
                actions.addView(textButton(owner.getString(R.string.retry_task), R.color.weilian_primary).apply {
                    setOnClickListener {
                        AppCore.transfers.retry(task.id)
                        TransferService.start(owner)
                    }
                })
                actions.addView(textButton("删除记录", R.color.weilian_on_surface_variant).apply {
                    setOnClickListener { AppCore.transfers.remove(task.id) }
                })
            }
            TransferStatus.DONE -> {
                if (!task.isDirectory) {
                    actions.addView(textButton(owner.getString(R.string.open_file), R.color.weilian_primary).apply {
                        setOnClickListener { openTask(task) }
                    })
                }
                actions.addView(textButton("删除记录", R.color.weilian_on_surface_variant).apply {
                    setOnClickListener { AppCore.transfers.remove(task.id) }
                })
            }
            TransferStatus.CANCELED -> {
                actions.addView(textButton(owner.getString(R.string.retry_task), R.color.weilian_primary).apply {
                    setOnClickListener {
                        AppCore.transfers.retry(task.id)
                        TransferService.start(owner)
                    }
                })
                actions.addView(textButton("删除记录", R.color.weilian_on_surface_variant).apply {
                    setOnClickListener { AppCore.transfers.remove(task.id) }
                })
            }
        }
        actions.addView(View(owner), LinearLayout.LayoutParams(0, 1, 1f))
        body.addView(actions)
        card.addView(body)
        return card.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = owner.dp(9)
            }
        }
    }

    private fun statusTag(status: TransferStatus): View {
        val (bg, fg, label) = when (status) {
            TransferStatus.RUNNING -> Triple(R.color.weilian_primary_container, R.color.weilian_on_primary_container, "下载中")
            TransferStatus.QUEUED -> Triple(R.color.weilian_surface_container_high, R.color.weilian_on_surface_variant, "等待中")
            TransferStatus.PAUSED -> Triple(R.color.weilian_surface_container_high, R.color.weilian_on_surface_variant, "已暂停")
            TransferStatus.DONE -> Triple(R.color.weilian_secondary_container, R.color.weilian_on_secondary_container, "已完成")
            TransferStatus.FAILED -> Triple(R.color.weilian_error_container, R.color.weilian_error, "失败")
            TransferStatus.CANCELED -> Triple(R.color.weilian_surface_container_high, R.color.weilian_on_surface_variant, "已取消")
        }
        return tag(label, bg, fg)
    }

    private fun confirmCancel(task: TransferTask) {
        WeilianDialogs.confirm(
            owner,
            "取消下载？",
            "取消后，本次未完成的临时进度会被清除；之后可以重新下载。",
            positive = "停止下载",
            negative = "继续下载",
            danger = true,
        ) {
            AppCore.transfers.cancel(task.id)
        }
    }

    private fun openTask(task: TransferTask) {
        val uri = DownloadPublisher(owner).openUri(task)
        if (uri == null) {
            owner.toast("找不到已下载的文件，可能已被移动或删除。")
            return
        }
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, Formatters.mimeOf(task.name))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            owner.startActivity(intent)
        }.onFailure {
            owner.toast(owner.getString(R.string.cannot_open))
        }
    }

    private fun buildEmpty(): View {
        val box = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(0, owner.dp(40), 0, owner.dp(30))
        }
        box.addView(image(R.drawable.ic_transfers, 38, R.color.weilian_icon_muted))
        box.addView(owner.textView(owner.getString(R.string.no_transfers), 16f, R.color.weilian_on_surface, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, owner.dp(12), 0, 0)
        })
        box.addView(owner.textView(owner.getString(R.string.no_transfers_hint), 12f, R.color.weilian_on_surface_variant).apply {
            gravity = Gravity.CENTER
            setPadding(0, owner.dp(6), 0, 0)
        })
        return box
    }
}
