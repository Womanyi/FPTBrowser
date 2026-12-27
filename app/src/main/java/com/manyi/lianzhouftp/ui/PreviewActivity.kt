package com.manyi.lianzhouftp.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.manyi.lianzhouftp.AppCore
import com.manyi.lianzhouftp.R
import com.manyi.lianzhouftp.data.model.Account
import com.manyi.lianzhouftp.data.model.FileKind
import com.manyi.lianzhouftp.data.model.ServerAddress
import com.manyi.lianzhouftp.net.FtpConnection
import com.manyi.lianzhouftp.net.FtpErrors
import com.manyi.lianzhouftp.service.TransferService
import com.manyi.lianzhouftp.ui.design.BaseActivity
import com.manyi.lianzhouftp.ui.design.WeilianDialogs
import com.manyi.lianzhouftp.ui.design.card
import com.manyi.lianzhouftp.ui.design.color
import com.manyi.lianzhouftp.ui.design.dp
import com.manyi.lianzhouftp.ui.design.iconButton
import com.manyi.lianzhouftp.ui.design.outlineButton
import com.manyi.lianzhouftp.ui.design.primaryButton
import com.manyi.lianzhouftp.ui.design.roundedBg
import com.manyi.lianzhouftp.ui.design.textButton
import com.manyi.lianzhouftp.ui.design.textView
import com.manyi.lianzhouftp.ui.widget.AudioPreviewView
import com.manyi.lianzhouftp.ui.widget.FileTypeIconView
import com.manyi.lianzhouftp.ui.widget.PdfPreviewView
import com.manyi.lianzhouftp.ui.widget.ZoomImageView
import com.manyi.lianzhouftp.util.Formatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

class PreviewActivity : BaseActivity() {
    private lateinit var account: Account
    private lateinit var address: ServerAddress
    private var remotePath: String = ""
    private var displayName: String = ""
    private var remoteSize: Long = -1L
    private var cacheFile: File? = null
    private var job: Job? = null
    @Volatile private var cancelled = false
    private var keepCache = false
    private var loaded = false
    private var pendingDownload = false

    private lateinit var content: FrameLayout
    private lateinit var titleView: android.widget.TextView
    private lateinit var shareAction: com.google.android.material.button.MaterialButton
    private lateinit var openAction: com.google.android.material.button.MaterialButton
    private lateinit var downloadAction: com.google.android.material.button.MaterialButton
    private var audioView: AudioPreviewView? = null
    private var videoView: VideoView? = null
    private var progressBar: LinearProgressIndicator? = null
    private var progressLabel: android.widget.TextView? = null

    private val storageLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && pendingDownload) {
            pendingDownload = false
            enqueueDownload()
        } else {
            pendingDownload = false
            toast(getString(R.string.permission_storage))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppCore.init(this)
        val accountId = intent.getStringExtra("account_id").orEmpty()
        val addressId = intent.getStringExtra("address_id").orEmpty()
        remotePath = intent.getStringExtra("path").orEmpty()
        displayName = intent.getStringExtra("name").orEmpty().ifBlank { remotePath.substringAfterLast('/') }
        remoteSize = intent.getLongExtra("size", -1L)
        val acc = AppCore.accounts.get(accountId)
        if (acc == null) {
            toast("账号不存在")
            finish()
            return
        }
        val addr = acc.addresses.firstOrNull { it.id == addressId } ?: acc.activeAddress
        if (addr == null) {
            toast("地址不存在")
            finish()
            return
        }
        account = acc
        address = addr
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(R.color.weilian_background))
        }
        root.addView(buildTopBar())
        content = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        root.addView(content)
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = finish()
        })
        val kind = FileKind.of(displayName, false)
        val limit = previewLimit(kind)
        if (remoteSize > 0 && limit > 0 && remoteSize > limit) {
            showTooLarge()
        } else {
            startDownload()
        }
    }

    private fun buildTopBar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(6))
            setBackgroundColor(color(R.color.weilian_background))
        }
        val back = iconButton(R.drawable.ic_back, R.color.weilian_on_surface, background = false)
        back.setOnClickListener { finish() }
        bar.addView(back)
        titleView = textView(displayName, 14f, R.color.weilian_on_surface, true).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
            setPadding(dp(5), 0, dp(5), 0)
        }
        bar.addView(titleView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        downloadAction = iconButton(R.drawable.ic_download, R.color.weilian_on_surface_variant, background = false)
        downloadAction.setOnClickListener { saveToDownloads() }
        bar.addView(downloadAction)
        shareAction = iconButton(R.drawable.ic_share, R.color.weilian_on_surface_variant, background = false)
        shareAction.setOnClickListener { shareFile() }
        setActionEnabled(shareAction, false)
        bar.addView(shareAction)
        openAction = iconButton(R.drawable.ic_open_external, R.color.weilian_on_surface_variant, background = false)
        openAction.setOnClickListener { openExternal() }
        setActionEnabled(openAction, false)
        bar.addView(openAction)
        return bar
    }

    private fun setActionEnabled(view: View, enabled: Boolean) {
        view.isEnabled = enabled
        view.alpha = if (enabled) 1f else 0.35f
    }

    private fun previewLimit(kind: FileKind): Long = when (kind) {
        FileKind.IMAGE -> 40L * 1024 * 1024
        FileKind.TEXT -> 2L * 1024 * 1024
        FileKind.PDF -> 100L * 1024 * 1024
        FileKind.AUDIO, FileKind.VIDEO -> 300L * 1024 * 1024
        else -> 0L
    }

    private fun startDownload() {
        if (job?.isActive == true) return
        cancelled = false
        loaded = false
        cacheFile?.delete()
        cacheFile = AppCore.cache.newFile(displayName)
        showProgress(0, if (remoteSize > 0) remoteSize else 0)
        val target = cacheFile!!
        job = lifecycleScope.launch {
            val connection = FtpConnection(account, address, account.password, AppCore.settings.timeoutSeconds * 1000)
            var lastUpdate = 0L
            try {
                withContext(Dispatchers.IO) {
                    connection.connect()
                    connection.download(
                        remotePath = remotePath,
                        target = target,
                        knownSize = remoteSize,
                        onProgress = { done, total ->
                            val now = System.currentTimeMillis()
                            if (now - lastUpdate > 150 || done == total) {
                                lastUpdate = now
                                runOnUiThread { updateProgress(done, total) }
                            }
                        },
                        isCancelled = { cancelled },
                    )
                }
                if (cancelled) return@launch
                loaded = true
                setActionEnabled(shareAction, true)
                setActionEnabled(openAction, true)
                hideProgress()
                renderPreview(target)
            } catch (c: CancellationException) {
                // 用户取消或页面销毁
            } catch (t: Throwable) {
                if (!cancelled) showError(t)
            } finally {
                connection.close()
            }
        }
    }

    private suspend fun renderPreview(file: File) {
        val kind = FileKind.of(displayName, false)
        when (kind) {
            FileKind.IMAGE -> {
                val bitmap = withContext(Dispatchers.IO) { decodeImage(file) }
                if (bitmap == null) {
                    showFallback(file, "图片无法解码，可以尝试用其它应用打开。")
                    return
                }
                content.removeAllViews()
                content.setBackgroundColor(color(R.color.weilian_image_bg))
                val image = ZoomImageView(this).apply {
                    layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    setImageBitmap(bitmap)
                }
                content.addView(image)
                content.addView(
                    textView("双指缩放 · 双击放大", 10.5f, R.color.weilian_white).apply {
                        setPadding(dp(10), dp(5), dp(10), dp(5))
                        background = roundedBg(0x66000000, 10f)
                    },
                    FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                        bottomMargin = dp(20)
                    },
                )
            }
            FileKind.TEXT -> {
                val text = withContext(Dispatchers.IO) { readText(file) }
                content.removeAllViews()
                content.setBackgroundColor(color(R.color.weilian_background))
                val scroll = ScrollView(this).apply {
                    isFillViewport = true
                    clipToPadding = false
                    layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
                val body = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(16), dp(14), dp(16), dp(24))
                }
                if (text.truncated) {
                    body.addView(textView(getString(R.string.text_truncated), 11f, R.color.weilian_warning).apply {
                        setPadding(dp(10), dp(8), dp(10), dp(8))
                        background = roundedBg(color(R.color.weilian_surface), 10f, color(R.color.weilian_outline))
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(10)
                    })
                }
                body.addView(
                    textView(text.content, 13.5f, R.color.weilian_on_surface).apply {
                        typeface = android.graphics.Typeface.MONOSPACE
                        setTextIsSelectable(true)
                        setLineSpacing(dp(5).toFloat(), 1.06f)
                        background = roundedBg(color(R.color.weilian_surface), 18f, color(R.color.weilian_outline))
                        setPadding(dp(16), dp(16), dp(16), dp(16))
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
                )
                scroll.addView(body)
                content.addView(scroll)
            }
            FileKind.PDF -> {
                content.removeAllViews()
                content.setBackgroundColor(color(R.color.weilian_image_bg))
                content.addView(PdfPreviewView(this, file), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
            FileKind.AUDIO -> {
                content.removeAllViews()
                content.setBackgroundColor(color(R.color.weilian_background))
                val view = AudioPreviewView(this, file, displayName)
                audioView = view
                content.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
            FileKind.VIDEO -> {
                content.removeAllViews()
                content.setBackgroundColor(color(R.color.weilian_image_bg))
                buildVideo(file)
            }
            else -> showFallback(file, getString(R.string.no_preview_support))
        }
    }

    private fun buildVideo(file: File) {
        val frame = FrameLayout(this).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val video = VideoView(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                gravity = Gravity.CENTER
            }
            setVideoPath(file.absolutePath)
            val controller = MediaController(this@PreviewActivity)
            controller.setAnchorView(this)
            setMediaController(controller)
            setOnPreparedListener {
                it.isLooping = false
                start()
            }
        }
        videoView = video
        frame.addView(video)
        content.addView(frame)
    }

    private fun showFallback(file: File, reason: String) {
        content.removeAllViews()
        content.setBackgroundColor(color(R.color.weilian_background))
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(30), dp(24), dp(30))
        }
        box.addView(
            FileTypeIconView(this, FileKind.of(displayName, false)),
            LinearLayout.LayoutParams(dp(76), dp(76)),
        )
        box.addView(textView(displayName, 17f, R.color.weilian_on_surface, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, 0)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        box.addView(textView(reason, 12.5f, R.color.weilian_on_surface_variant).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(20))
            setLineSpacing(dp(4).toFloat(), 1f)
        })
        val open = primaryButton(getString(R.string.open_with), R.drawable.ic_open_external)
        open.setOnClickListener { openExternal() }
        box.addView(open, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val save = outlineButton(getString(R.string.save_to_downloads), R.drawable.ic_download)
        save.setOnClickListener { saveToDownloads() }
        box.addView(save, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
        content.addView(box, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER
        })
    }

    private fun showTooLarge() {
        val kind = FileKind.of(displayName, false)
        content.removeAllViews()
        content.setBackgroundColor(color(R.color.weilian_background))
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(30), dp(28), dp(30))
        }
        box.addView(textView("这个文件有点大", 18f, R.color.weilian_on_surface, true).apply { gravity = Gravity.CENTER })
        box.addView(textView(
            "${Formatters.size(remoteSize)} 的${kind.label}，预览会先下载到临时缓存。\n建议直接保存到下载目录，或用其它应用打开。",
            12.5f, R.color.weilian_on_surface_variant,
        ).apply {
            gravity = Gravity.CENTER
            setLineSpacing(dp(4).toFloat(), 1f)
            setPadding(0, dp(8), 0, dp(20))
        })
        val preview = primaryButton("仍然预览")
        preview.setOnClickListener { startDownload() }
        box.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val save = outlineButton(getString(R.string.save_to_downloads), R.drawable.ic_download)
        save.setOnClickListener { saveToDownloads() }
        box.addView(save, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
        content.addView(box, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER
        })
    }

    private fun showProgress(done: Long, total: Long) {
        content.removeAllViews()
        content.setBackgroundColor(color(R.color.weilian_background))
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(26), dp(24), dp(26), dp(22))
            background = roundedBg(color(R.color.weilian_surface), 20f, color(R.color.weilian_outline))
        }
        box.addView(CircularProgressIndicator(this).apply {
            isIndeterminate = true
            setIndicatorColor(color(R.color.weilian_primary))
            setTrackColor(color(R.color.weilian_primary_container))
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { gravity = Gravity.CENTER }
        })
        box.addView(textView(displayName, 13.5f, R.color.weilian_on_surface, true).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
            setPadding(0, dp(12), 0, 0)
        })
        progressBar = LinearProgressIndicator(this).apply {
            max = 100
            setTrackColor(color(R.color.weilian_primary_container))
            setIndicatorColor(color(R.color.weilian_primary))
            setTrackCornerRadius(dp(4))
            layoutParams = LinearLayout.LayoutParams(dp(190), dp(5)).apply {
                gravity = Gravity.CENTER
                topMargin = dp(14)
            }
            if (total > 0) setProgressCompat(((done * 100) / total).toInt(), false) else isIndeterminate = true
        }
        box.addView(progressBar)
        progressLabel = textView("正在准备预览…", 10.5f, R.color.weilian_on_surface_variant).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(10))
        }
        box.addView(progressLabel)
        val cancel = textButton("取消", R.color.weilian_on_surface_variant)
        cancel.setOnClickListener {
            cancelled = true
            job?.cancel()
            finish()
        }
        box.addView(cancel)
        content.addView(box, FrameLayout.LayoutParams((resources.displayMetrics.widthPixels - dp(48)).coerceAtMost(dp(380)), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER
        })
    }

    private fun updateProgress(done: Long, total: Long) {
        val bar = progressBar ?: return
        if (total > 0) {
            bar.isIndeterminate = false
            bar.setProgressCompat(((done * 100) / total).toInt().coerceIn(0, 100), false)
            progressLabel?.text = "${Formatters.size(done)} / ${Formatters.size(total)}"
        } else {
            bar.isIndeterminate = true
            progressLabel?.text = Formatters.size(done)
        }
    }

    private fun hideProgress() {
        progressBar = null
        progressLabel = null
    }

    private fun showError(error: Throwable) {
        content.removeAllViews()
        content.setBackgroundColor(color(R.color.weilian_background))
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(26), dp(26), dp(26), dp(26))
        }
        box.addView(textView(getString(R.string.preview_failed), 18f, R.color.weilian_on_surface, true).apply { gravity = Gravity.CENTER })
        box.addView(textView(FtpErrors.friendly(error, "预览"), 12.5f, R.color.weilian_on_surface_variant).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(18))
        })
        val retry = primaryButton(getString(R.string.retry), R.drawable.ic_refresh)
        retry.setOnClickListener { startDownload() }
        box.addView(retry, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.addView(box, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER
        })
    }

    private fun saveToDownloads() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownload = true
            storageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        enqueueDownload()
    }

    private fun enqueueDownload() {
        val task = AppCore.taskFor(account, address, remotePath, displayName, false, remoteSize)
        val added = AppCore.transfers.add(listOf(task))
        if (added.isEmpty()) {
            toast("这个文件已经在下载队列里了")
            return
        }
        TransferService.start(this)
        toast(getString(R.string.starting_download))
    }

    private fun shareFile() {
        val file = cacheFile ?: return
        if (!file.exists()) return
        keepCache = true
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = Formatters.mimeOf(displayName)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(Intent.createChooser(send, getString(R.string.share))) }
            .onFailure { toast(getString(R.string.cannot_open)) }
    }

    private fun openExternal() {
        val file = cacheFile ?: return
        if (!file.exists()) return
        keepCache = true
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, Formatters.mimeOf(displayName))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(intent) }
            .onFailure { toast(getString(R.string.cannot_open)) }
    }

    private fun decodeImage(file: File): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxSide / sample > 2400) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            var bitmap = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
            val orientation = runCatching {
                ExifInterface(file.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                else -> return@runCatching bitmap
            }
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            rotated
        }.getOrNull()
    }

    private data class TextPreview(val content: String, val truncated: Boolean)

    private fun readText(file: File): TextPreview {
        val max = 2 * 1024 * 1024
        val bytes = file.inputStream().use { input ->
            val buffer = ByteArray(max + 1)
            var total = 0
            while (total < buffer.size) {
                val read = input.read(buffer, total, buffer.size - total)
                if (read < 0) break
                total += read
            }
            buffer.copyOf(total)
        }
        val truncated = bytes.size > max
        val data = if (truncated) bytes.copyOf(max) else bytes
        return TextPreview(decodeText(data), truncated)
    }

    private fun decodeText(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
        }
        return try {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            String(bytes, charset("GBK"))
        }
    }

    override fun onDestroy() {
        cancelled = true
        job?.cancel()
        audioView = null
        runCatching { videoView?.stopPlayback() }
        videoView = null
        if (!keepCache) runCatching { cacheFile?.delete() }
        super.onDestroy()
    }
}
