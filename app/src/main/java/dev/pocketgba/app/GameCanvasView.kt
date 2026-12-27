package dev.pocketgba.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

internal class GameCanvasView(context: Context) : View(context) {
    private val frame = Bitmap.createBitmap(240, 160, Bitmap.Config.ARGB_8888)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var active = true
    private var stretchToFill = false

    init { setBackgroundColor(android.graphics.Color.BLACK) }

    fun setRenderSettings(aspectRatio: String, smoothPixels: Boolean) {
        stretchToFill = aspectRatio == "Stretch"
        paint.isFilterBitmap = smoothPixels
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!active) return
        NativeGba.drawFrame(frame)
        val target = if (stretchToFill) {
            RectF(0f, 0f, width.toFloat(), height.toFloat())
        } else {
            val scale = minOf(width / 240f, height / 160f)
            val drawWidth = 240f * scale
            val drawHeight = 160f * scale
            RectF((width - drawWidth) / 2, (height - drawHeight) / 2, (width + drawWidth) / 2, (height + drawHeight) / 2)
        }
        canvas.drawBitmap(frame, null, target, paint)
        postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        active = false
        super.onDetachedFromWindow()
    }
}
