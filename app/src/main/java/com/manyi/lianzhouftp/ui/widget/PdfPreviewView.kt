package com.manyi.lianzhouftp.ui.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import com.manyi.lianzhouftp.R
import com.manyi.lianzhouftp.ui.design.color
import com.manyi.lianzhouftp.ui.design.dp
import com.manyi.lianzhouftp.ui.design.roundedBg
import com.manyi.lianzhouftp.ui.design.textButton
import com.manyi.lianzhouftp.ui.design.textView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class PdfPreviewView(context: Context, private val file: File) : LinearLayout(context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var pfd: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    private var pageIndex = 0
    private var renderJob: Job? = null
    private var image: ImageView
    private var pageLabel: android.widget.TextView
    private var prev: com.google.android.material.button.MaterialButton
    private var next: com.google.android.material.button.MaterialButton
    private var scroll: ScrollView
    private var pageWidth = 0

    init {
        orientation = VERTICAL
        setBackgroundColor(color(R.color.weilian_image_bg))
        scroll = ScrollView(context).apply {
            isFillViewport = true
            layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        image = ImageView(context).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.WHITE)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val imageWrap = FrameLayout(context).apply {
            setPadding(context.dp(16), context.dp(16), context.dp(16), context.dp(16))
            addView(image, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        scroll.addView(imageWrap)
        addView(scroll)
        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(10), context.dp(8), context.dp(10), context.dp(8))
            background = roundedBg(color(R.color.weilian_surface), 0f)
        }
        prev = textButton("上一页", R.color.weilian_on_surface)
        next = textButton("下一页", R.color.weilian_on_surface)
        pageLabel = context.textView("", 11.5f, R.color.weilian_on_surface_variant).apply {
            gravity = Gravity.CENTER
        }
        prev.setOnClickListener { showPage(pageIndex - 1) }
        next.setOnClickListener { showPage(pageIndex + 1) }
        bar.addView(prev)
        bar.addView(pageLabel, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(next)
        addView(bar)
        open()
    }

    private fun open() {
        try {
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            pfd = descriptor
            renderer = PdfRenderer(descriptor)
            if (renderer?.pageCount == 0) {
                showUnavailable()
                return
            }
            showPage(0)
        } catch (t: Throwable) {
            showUnavailable()
        }
    }

    private fun showPage(index: Int) {
        val r = renderer ?: return
        if (index !in 0 until r.pageCount) return
        pageIndex = index
        pageLabel.text = "${index + 1} / ${r.pageCount}"
        prev.isEnabled = index > 0
        next.isEnabled = index < r.pageCount - 1
        renderJob?.cancel()
        renderJob = scope.launch {
            val targetWidth = (pageWidth.takeIf { it > 0 } ?: context.resources.displayMetrics.widthPixels - context.dp(32))
                .coerceIn(context.dp(240), context.dp(1800))
            val bitmap = withContext(Dispatchers.IO) {
                r.openPage(index).use { page ->
                    val height = (targetWidth.toFloat() / page.width * page.height).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(targetWidth, height, Bitmap.Config.ARGB_8888)
                    Canvas(bmp).drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
            image.setImageBitmap(bitmap)
            image.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            image.requestLayout()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        pageWidth = w - context.dp(32)
        if (renderer != null && w != oldw) showPage(pageIndex)
    }

    private fun showUnavailable() {
        removeAllViews()
        addView(
            context.textView("这份 PDF 暂时无法预览。\n可以尝试用其它应用打开。", 13f, R.color.weilian_on_surface_variant).apply {
                gravity = Gravity.CENTER
                setPadding(context.dp(24), context.dp(24), context.dp(24), context.dp(24))
            },
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
    }

    override fun onDetachedFromWindow() {
        renderJob?.cancel()
        scope.cancel()
        runCatching { renderer?.close() }
        runCatching { pfd?.close() }
        renderer = null
        pfd = null
        super.onDetachedFromWindow()
    }
}
