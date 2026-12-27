package dev.pocketgba.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View

internal class GameCanvasView(context: Context) : View(context) {
    private val frame = Bitmap.createBitmap(240, 160, Bitmap.Config.ARGB_8888)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var active = true
    private var stretchToFill = false
    var onControllerKey: ((Int, Boolean) -> Unit)? = null
    private val hardwareKeys = mutableSetOf<Int>()
    private val analogKeys = mutableSetOf<Int>()

    init {
        setBackgroundColor(android.graphics.Color.BLACK)
        isFocusable = true
        isFocusableInTouchMode = true
    }

    private fun setControllerKey(key: Int, pressed: Boolean, source: MutableSet<Int>) {
        val wasPressed = key in hardwareKeys || key in analogKeys
        if (pressed) source.add(key) else source.remove(key)
        val isPressed = key in hardwareKeys || key in analogKeys
        if (wasPressed != isPressed) onControllerKey?.invoke(key, isPressed)
    }

    private fun mappedKey(keyCode: Int): Int? = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_RIGHT -> 4
        KeyEvent.KEYCODE_DPAD_LEFT -> 5
        KeyEvent.KEYCODE_DPAD_UP -> 6
        KeyEvent.KEYCODE_DPAD_DOWN -> 7
        KeyEvent.KEYCODE_BUTTON_A -> 0
        KeyEvent.KEYCODE_BUTTON_B -> 1
        KeyEvent.KEYCODE_BUTTON_SELECT -> 2
        KeyEvent.KEYCODE_BUTTON_START -> 3
        KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_R2 -> 8
        KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_L2 -> 9
        KeyEvent.KEYCODE_BUTTON_X -> 9
        KeyEvent.KEYCODE_BUTTON_Y -> 8
        else -> null
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val key = mappedKey(keyCode) ?: return super.onKeyDown(keyCode, event)
        setControllerKey(key, true, hardwareKeys)
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val key = mappedKey(keyCode) ?: return super.onKeyUp(keyCode, event)
        setControllerKey(key, false, hardwareKeys)
        return true
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        val isJoystick = event.isFromSource(android.view.InputDevice.SOURCE_JOYSTICK) ||
            event.isFromSource(android.view.InputDevice.SOURCE_GAMEPAD)
        if (!isJoystick || event.action != MotionEvent.ACTION_MOVE) return super.onGenericMotionEvent(event)

        val x = event.getAxisValue(MotionEvent.AXIS_X)
        val y = event.getAxisValue(MotionEvent.AXIS_Y)
        setControllerKey(5, x < -0.35f, analogKeys)
        setControllerKey(4, x > 0.35f, analogKeys)
        setControllerKey(6, y < -0.35f, analogKeys)
        setControllerKey(7, y > 0.35f, analogKeys)
        setControllerKey(9, event.getAxisValue(MotionEvent.AXIS_LTRIGGER) > 0.5f, analogKeys)
        setControllerKey(8, event.getAxisValue(MotionEvent.AXIS_RTRIGGER) > 0.5f, analogKeys)
        return true
    }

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
        (hardwareKeys + analogKeys).toSet().forEach { onControllerKey?.invoke(it, false) }
        hardwareKeys.clear()
        analogKeys.clear()
        super.onDetachedFromWindow()
    }
}
