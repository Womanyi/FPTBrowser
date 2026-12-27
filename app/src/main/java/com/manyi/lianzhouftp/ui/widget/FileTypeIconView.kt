package com.manyi.lianzhouftp.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import com.manyi.lianzhouftp.R
import com.manyi.lianzhouftp.data.model.FileKind
import com.manyi.lianzhouftp.ui.design.color
import kotlin.math.min

/**
 * 微涟 M3 的文件夹 / 文件类型图标。
 *
 * 全部由 Canvas 直接绘制，不使用 emoji、表情包或第三方图片素材：
 * 文件夹是双色纸夹，文档页有折角，Word / PPT / Excel / PDF 各有独立标记。
 */
class FileTypeIconView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()
    private var kind: FileKind = FileKind.OTHER
    private var showTile = true
    private val night: Boolean
        get() = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    constructor(context: Context, kind: FileKind, tile: Boolean = true) : this(context) {
        this.kind = kind
        this.showTile = tile
        contentDescription = kind.label
        invalidate()
    }

    init {
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = kind.label
    }

    fun setKind(value: FileKind) {
        if (kind == value) return
        kind = value
        contentDescription = value.label
        invalidate()
    }

    fun setTileEnabled(value: Boolean) {
        if (showTile == value) return
        showTile = value
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desired = (44 * resources.displayMetrics.density + 0.5f).toInt()
        setMeasuredDimension(resolveSize(desired, widthMeasureSpec), resolveSize(desired, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val side = min(width, height).toFloat()
        if (side <= 0f) return
        val scale = side / 48f
        canvas.save()
        canvas.translate((width - side) / 2f, (height - side) / 2f)
        canvas.scale(scale, scale)
        val accent = accentFor(kind)
        if (showTile) drawTile(canvas, accent)
        when (kind) {
            FileKind.FOLDER -> drawFolder(canvas, accent)
            FileKind.WORD -> drawWord(canvas, accent)
            FileKind.PPT -> drawPpt(canvas, accent)
            FileKind.EXCEL -> drawExcel(canvas, accent)
            FileKind.PDF -> drawPdf(canvas, accent)
            FileKind.IMAGE -> drawImage(canvas, accent)
            FileKind.TEXT -> drawText(canvas, accent)
            FileKind.AUDIO -> drawAudio(canvas, accent)
            FileKind.VIDEO -> drawVideo(canvas, accent)
            FileKind.ARCHIVE -> drawArchive(canvas, accent)
            FileKind.OTHER -> drawOther(canvas, accent)
        }
        canvas.restore()
    }

    private fun accentFor(kind: FileKind): Int {
        val base = when (kind) {
            FileKind.FOLDER -> 0xFFF0A94B.toInt()
            FileKind.WORD -> 0xFF4A82D8.toInt()
            FileKind.PPT -> 0xFFE56A45.toInt()
            FileKind.EXCEL -> 0xFF2FA36B.toInt()
            FileKind.PDF -> 0xFFE5536C.toInt()
            FileKind.IMAGE -> 0xFF7D69F6.toInt()
            FileKind.TEXT -> 0xFF5B86A8.toInt()
            FileKind.AUDIO -> 0xFFB47CC5.toInt()
            FileKind.VIDEO -> 0xFFE55B8B.toInt()
            FileKind.ARCHIVE -> 0xFFD39A45.toInt()
            FileKind.OTHER -> 0xFF88839A.toInt()
        }
        return if (night) ColorUtils.blendARGB(base, Color.WHITE, 0.30f) else base
    }

    private fun drawTile(canvas: Canvas, accent: Int) {
        val surface = context.color(R.color.weilian_surface)
        paint.style = Paint.Style.FILL
        paint.color = ColorUtils.blendARGB(surface, accent, if (night) 0.22f else 0.12f)
        canvas.drawRoundRect(1.5f, 1.5f, 46.5f, 46.5f, 13f, 13f, paint)
        paint.color = ColorUtils.setAlphaComponent(accent, if (night) 34 else 20)
        canvas.drawCircle(39.5f, 8.5f, 7.5f, paint)
    }

    private fun fill(color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
    }

    private fun stroke(color: Int, width: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = color
    }

    private fun drawFolder(canvas: Canvas, accent: Int) {
        val back = Path().apply {
            moveTo(7f, 16f)
            lineTo(19.5f, 16f)
            lineTo(22.5f, 20f)
            lineTo(41f, 20f)
            lineTo(41f, 38f)
            quadTo(41f, 41f, 38f, 41f)
            lineTo(10f, 41f)
            quadTo(7f, 41f, 7f, 38f)
            close()
        }
        fill(ColorUtils.blendARGB(accent, Color.BLACK, 0.22f))
        canvas.drawPath(back, paint)

        val front = Path().apply {
            moveTo(7.5f, 22f)
            lineTo(40.5f, 22f)
            lineTo(40.5f, 38f)
            quadTo(40.5f, 41f, 37.5f, 41f)
            lineTo(10.5f, 41f)
            quadTo(7.5f, 41f, 7.5f, 38f)
            close()
        }
        paint.shader = LinearGradient(
            8f, 22f, 40f, 41f,
            ColorUtils.blendARGB(accent, Color.WHITE, 0.18f),
            accent,
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(front, paint)
        paint.shader = null

        // 从文件夹里探出的一角白纸
        val paper = Path().apply {
            moveTo(25.5f, 18.5f)
            lineTo(34f, 18.5f)
            lineTo(34f, 27f)
            lineTo(25.5f, 27f)
            close()
        }
        fill(ColorUtils.setAlphaComponent(Color.WHITE, 220))
        canvas.drawPath(paper, paint)

        stroke(ColorUtils.setAlphaComponent(Color.WHITE, 125), 1.2f)
        canvas.drawLine(11.5f, 26f, 27f, 26f, paint)
        fill(ColorUtils.setAlphaComponent(accent, 70))
        canvas.drawCircle(36f, 36f, 1.5f, paint)
    }

    private fun drawPage(canvas: Canvas, accent: Int) {
        fill(ColorUtils.setAlphaComponent(accent, 26))
        rect.set(14.2f, 9.2f, 35.8f, 40.8f)
        canvas.drawRoundRect(rect, 3f, 3f, paint)

        val page = Path().apply {
            moveTo(13f, 8f)
            lineTo(28f, 8f)
            lineTo(35f, 15f)
            lineTo(35f, 40f)
            quadTo(35f, 41f, 34f, 41f)
            lineTo(13f, 41f)
            quadTo(12f, 41f, 12f, 40f)
            lineTo(12f, 9f)
            quadTo(12f, 8f, 13f, 8f)
            close()
        }
        fill(Color.WHITE)
        canvas.drawPath(page, paint)
        stroke(ColorUtils.setAlphaComponent(accent, 150), 0.8f)
        canvas.drawPath(page, paint)

        val fold = Path().apply {
            moveTo(28f, 8f)
            lineTo(28f, 15f)
            lineTo(35f, 15f)
            close()
        }
        fill(ColorUtils.blendARGB(accent, Color.WHITE, 0.72f))
        canvas.drawPath(fold, paint)
        stroke(ColorUtils.setAlphaComponent(accent, 125), 0.7f)
        canvas.drawLine(28f, 8f, 35f, 15f, paint)
    }

    private fun drawWord(canvas: Canvas, accent: Int) {
        drawPage(canvas, accent)
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        paint.textSize = 13f
        paint.color = accent
        canvas.drawText("W", 23.5f, 31.5f, paint)
        stroke(ColorUtils.setAlphaComponent(accent, 105), 1.2f)
        canvas.drawLine(16f, 35.5f, 31f, 35.5f, paint)
    }

    private fun drawPpt(canvas: Canvas, accent: Int) {
        drawPage(canvas, accent)
        fill(ColorUtils.blendARGB(accent, Color.WHITE, 0.72f))
        rect.set(16f, 17f, 32f, 30f)
        canvas.drawRoundRect(rect, 2.2f, 2.2f, paint)
        stroke(accent, 0.9f)
        canvas.drawRoundRect(rect, 2.2f, 2.2f, paint)
        val play = Path().apply {
            moveTo(22f, 20.5f)
            lineTo(22f, 26.5f)
            lineTo(27f, 23.5f)
            close()
        }
        fill(accent)
        canvas.drawPath(play, paint)
        stroke(ColorUtils.setAlphaComponent(accent, 110), 1.2f)
        canvas.drawLine(16f, 34.5f, 31f, 34.5f, paint)
    }

    private fun drawExcel(canvas: Canvas, accent: Int) {
        drawPage(canvas, accent)
        rect.set(16f, 17f, 32f, 34f)
        stroke(accent, 1.1f)
        canvas.drawRect(rect, paint)
        stroke(ColorUtils.setAlphaComponent(accent, 135), 0.65f)
        canvas.drawLine(16f, 22.7f, 32f, 22.7f, paint)
        canvas.drawLine(16f, 28.4f, 32f, 28.4f, paint)
        canvas.drawLine(21.3f, 17f, 21.3f, 34f, paint)
        canvas.drawLine(26.7f, 17f, 26.7f, 34f, paint)
    }

    private fun drawPdf(canvas: Canvas, accent: Int) {
        drawPage(canvas, accent)
        stroke(ColorUtils.setAlphaComponent(accent, 105), 1.1f)
        canvas.drawLine(16f, 19.5f, 30f, 19.5f, paint)
        canvas.drawLine(16f, 23.5f, 26f, 23.5f, paint)
        fill(accent)
        rect.set(12.5f, 28.5f, 35.5f, 37.2f)
        canvas.drawRoundRect(rect, 2.4f, 2.4f, paint)
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        paint.textSize = 5.5f
        paint.color = Color.WHITE
        canvas.drawText("PDF", 24f, 34.6f, paint)
    }

    private fun drawImage(canvas: Canvas, accent: Int) {
        drawPage(canvas, accent)
        rect.set(16f, 16f, 32f, 32f)
        fill(ColorUtils.blendARGB(accent, Color.WHITE, 0.82f))
        canvas.drawRoundRect(rect, 2f, 2f, paint)
        stroke(accent, 0.8f)
        canvas.drawRoundRect(rect, 2f, 2f, paint)
        fill(ColorUtils.blendARGB(accent, Color.WHITE, 0.15f))
        canvas.drawCircle(21.3f, 21.5f, 2f, paint)
        val hills = Path().apply {
            moveTo(17f, 30f)
            lineTo(22.5f, 24.5f)
            lineTo(26f, 28f)
            lineTo(29f, 25.5f)
            lineTo(31.5f, 30f)
            close()
        }
        fill(accent)
        canvas.drawPath(hills, paint)
        stroke(ColorUtils.setAlphaComponent(accent, 90), 1f)
        canvas.drawLine(16f, 35.5f, 29f, 35.5f, paint)
    }

    private fun drawText(canvas: Canvas, accent: Int) {
        drawPage(canvas, accent)
        stroke(ColorUtils.setAlphaComponent(accent, 150), 1.35f)
        canvas.drawLine(16f, 19f, 31f, 19f, paint)
        canvas.drawLine(16f, 24f, 31f, 24f, paint)
        canvas.drawLine(16f, 29f, 28f, 29f, paint)
        canvas.drawLine(16f, 34f, 25f, 34f, paint)
    }

    private fun drawAudio(canvas: Canvas, accent: Int) {
        drawPage(canvas, accent)
        fill(accent)
        canvas.drawCircle(18.5f, 31.5f, 3.2f, paint)
        canvas.drawCircle(28.5f, 29.5f, 3.2f, paint)
        stroke(accent, 2.2f)
        canvas.drawLine(21.5f, 31.5f, 21.5f, 19.5f, paint)
        canvas.drawLine(31.5f, 29.5f, 31.5f, 17.5f, paint)
        canvas.drawLine(21.5f, 19.5f, 31.5f, 17.5f, paint)
    }

    private fun drawVideo(canvas: Canvas, accent: Int) {
        drawPage(canvas, accent)
        fill(ColorUtils.blendARGB(accent, Color.WHITE, 0.76f))
        rect.set(15.5f, 17f, 32.5f, 31f)
        canvas.drawRoundRect(rect, 3f, 3f, paint)
        stroke(accent, 0.9f)
        canvas.drawRoundRect(rect, 3f, 3f, paint)
        val play = Path().apply {
            moveTo(22f, 20.5f)
            lineTo(22f, 27.5f)
            lineTo(28f, 24f)
            close()
        }
        fill(accent)
        canvas.drawPath(play, paint)
        stroke(ColorUtils.setAlphaComponent(accent, 100), 1.2f)
        canvas.drawLine(16f, 35f, 30f, 35f, paint)
    }

    private fun drawArchive(canvas: Canvas, accent: Int) {
        drawPage(canvas, accent)
        fill(ColorUtils.blendARGB(accent, Color.WHITE, 0.78f))
        rect.set(16f, 19f, 32f, 34f)
        canvas.drawRoundRect(rect, 2.5f, 2.5f, paint)
        stroke(accent, 0.9f)
        canvas.drawRoundRect(rect, 2.5f, 2.5f, paint)
        stroke(accent, 1.5f)
        canvas.drawLine(24f, 19f, 24f, 34f, paint)
        fill(accent)
        rect.set(22.7f, 22f, 25.3f, 25f)
        canvas.drawRect(rect, paint)
        rect.set(22.7f, 28f, 25.3f, 31f)
        canvas.drawRect(rect, paint)
    }

    private fun drawOther(canvas: Canvas, accent: Int) {
        drawPage(canvas, accent)
        stroke(ColorUtils.setAlphaComponent(accent, 120), 1.2f)
        canvas.drawLine(16f, 20f, 28f, 20f, paint)
        fill(accent)
        canvas.drawCircle(18f, 27f, 1.4f, paint)
        canvas.drawCircle(23f, 27f, 1.4f, paint)
        canvas.drawCircle(28f, 27f, 1.4f, paint)
        stroke(ColorUtils.setAlphaComponent(accent, 90), 1.1f)
        canvas.drawLine(16f, 34f, 30f, 34f, paint)
    }
}