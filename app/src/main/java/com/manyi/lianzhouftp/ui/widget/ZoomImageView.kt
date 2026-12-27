package com.manyi.lianzhouftp.ui.widget

import android.content.Context
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.appcompat.widget.AppCompatImageView
import kotlin.math.max
import kotlin.math.min

/** 轻量的图片缩放控件：双指缩放、双击放大、拖动查看。 */
class ZoomImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : AppCompatImageView(context, attrs) {
    private val matrix = Matrix()
    private val baseMatrix = Matrix()
    private val displayRect = RectF()
    private var baseScale = 1f
    private var currentScale = 1f
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            dragging = false
            return true
        }

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val target = (currentScale * detector.scaleFactor).coerceIn(baseScale, baseScale * 5f)
            val factor = target / currentScale
            currentScale = target
            matrix.postScale(factor, factor, detector.focusX, detector.focusY)
            constrain()
            imageMatrix = matrix
            return true
        }
    })

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (currentScale > baseScale * 1.2f) {
                reset()
            } else {
                currentScale = (baseScale * 2.5f).coerceAtMost(baseScale * 5f)
                val factor = currentScale / max(0.0001f, baseScale)
                matrix.set(baseMatrix)
                matrix.postScale(factor, factor, e.x, e.y)
                constrain()
                imageMatrix = matrix
            }
            return true
        }
    })

    init {
        scaleType = ScaleType.MATRIX
        setOnTouchListener { _, event ->
            scaleDetector.onTouchEvent(event)
            gestureDetector.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastX = event.x
                    lastY = event.y
                    dragging = true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (dragging && !scaleDetector.isInProgress) {
                        val dx = event.x - lastX
                        val dy = event.y - lastY
                        matrix.postTranslate(dx, dy)
                        constrain()
                        imageMatrix = matrix
                        lastX = event.x
                        lastY = event.y
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragging = false
            }
            true
        }
    }

    override fun setImageDrawable(drawable: Drawable?) {
        super.setImageDrawable(drawable)
        post { reset() }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        reset()
    }

    fun reset() {
        val drawable = drawable ?: return
        val vw = width.toFloat()
        val vh = height.toFloat()
        if (vw <= 0f || vh <= 0f) return
        val dw = drawable.intrinsicWidth.toFloat().coerceAtLeast(1f)
        val dh = drawable.intrinsicHeight.toFloat().coerceAtLeast(1f)
        baseScale = min(vw / dw, vh / dh)
        currentScale = baseScale
        baseMatrix.reset()
        baseMatrix.postScale(baseScale, baseScale)
        baseMatrix.postTranslate((vw - dw * baseScale) / 2f, (vh - dh * baseScale) / 2f)
        matrix.set(baseMatrix)
        imageMatrix = matrix
        displayRect.set(0f, 0f, dw, dh)
        baseMatrix.mapRect(displayRect)
    }

    private fun constrain() {
        val drawable = drawable ?: return
        val vw = width.toFloat()
        val vh = height.toFloat()
        if (vw <= 0f || vh <= 0f) return
        val values = FloatArray(9)
        matrix.getValues(values)
        val left = values[Matrix.MTRANS_X]
        val top = values[Matrix.MTRANS_Y]
        val dw = values[Matrix.MSCALE_X] * drawable.intrinsicWidth
        val dh = values[Matrix.MSCALE_Y] * drawable.intrinsicHeight
        var dx = 0f
        var dy = 0f
        dx = if (dw <= vw) (vw - dw) / 2f - left else {
            when {
                left > 0f -> -left
                left + dw < vw -> vw - (left + dw)
                else -> 0f
            }
        }
        dy = if (dh <= vh) (vh - dh) / 2f - top else {
            when {
                top > 0f -> -top
                top + dh < vh -> vh - (top + dh)
                else -> 0f
            }
        }
        if (dx != 0f || dy != 0f) matrix.postTranslate(dx, dy)
    }
}