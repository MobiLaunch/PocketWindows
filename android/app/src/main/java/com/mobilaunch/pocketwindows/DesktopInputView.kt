package com.mobilaunch.pocketwindows

import android.content.Context
import android.graphics.Rect
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.content.Context.INPUT_METHOD_SERVICE
import android.text.InputType

/**
 * Android View adapter for the platform-independent guest input models.
 *
 * This view is intended to sit over a future guest display surface. It does
 * not render a desktop or launch a guest process by itself.
 */
internal class DesktopInputView(
    context: Context,
    private val input: GuestInputController,
    private val viewportProvider: (width: Int, height: Int) -> GuestViewport?,
    private val dispatch: (GuestInputEvent) -> Unit
) : View(context) {

    private var activePointerId: Int? = null
    private var touchMapper: TouchMouseMapper? = null
    private var suppressUntilAllPointersUp = false

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = "Windows desktop input surface"
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                suppressUntilAllPointersUp = false
                val pointerId = event.getPointerId(event.actionIndex)
                val viewport = currentViewport() ?: return true
                activePointerId = pointerId
                touchMapper = TouchMouseMapper(input, viewport)
                touchMapper?.onDown(pointerId, event.x, event.y)?.forEach(dispatch)
                requestFocus()
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                // Two-finger gestures belong to host controls, never the guest.
                cancelTouchGesture()
                suppressUntilAllPointersUp = true
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (suppressUntilAllPointersUp) return true
                val pointerId = activePointerId ?: return true
                val index = event.findPointerIndex(pointerId)
                if (index < 0) {
                    cancelTouchGesture()
                    return true
                }
                touchMapper?.onMove(pointerId, event.getX(index), event.getY(index))
                    ?.forEach(dispatch)
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (!suppressUntilAllPointersUp) {
                    val pointerId = activePointerId
                    val index = event.findPointerIndex(pointerId ?: -1)
                    if (pointerId != null && index >= 0) {
                        touchMapper?.onUp(pointerId, event.getX(index), event.getY(index))
                            ?.forEach(dispatch)
                    } else {
                        cancelTouchGesture()
                    }
                }
                clearTouchGesture()
                suppressUntilAllPointersUp = false
                return true
            }

            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_OUTSIDE -> {
                cancelAllInput()
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> return true
        }
        return true
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        val viewport = currentViewport() ?: return super.onGenericMotionEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.ACTION_BUTTON_RELEASE -> {
                input.pointerMove(viewport, event.x, event.y)?.let(dispatch)
                val pressed = event.actionMasked == MotionEvent.ACTION_BUTTON_PRESS
                val button = when (event.actionButton) {
                    MotionEvent.BUTTON_PRIMARY -> GuestPointerButton.PRIMARY
                    MotionEvent.BUTTON_SECONDARY -> GuestPointerButton.SECONDARY
                    MotionEvent.BUTTON_TERTIARY -> GuestPointerButton.MIDDLE
                    else -> null
                }
                if (button != null) input.button(button, pressed).forEach(dispatch)
                return button != null
            }
            MotionEvent.ACTION_SCROLL -> {
                input.wheel(
                    event.getAxisValue(MotionEvent.AXIS_HSCROLL),
                    event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                ).forEach(dispatch)
                return true
            }
            MotionEvent.ACTION_HOVER_MOVE -> {
                input.pointerMove(viewport, event.x, event.y)?.let(dispatch)
                return true
            }
        }
        return super.onGenericMotionEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_UNKNOWN) return super.onKeyDown(keyCode, event)
        input.key(keyCode, true).forEach(dispatch)
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_UNKNOWN) return super.onKeyUp(keyCode, event)
        input.key(keyCode, false).forEach(dispatch)
        return true
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
        return object : BaseInputConnection(this, false) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                if (!text.isNullOrEmpty()) input.text(text.toString()).forEach(dispatch)
                return true
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                if (beforeLength == 1 && afterLength == 0) {
                    input.key(KeyEvent.KEYCODE_DEL, true).forEach(dispatch)
                    input.key(KeyEvent.KEYCODE_DEL, false).forEach(dispatch)
                    return true
                }
                return false
            }
        }
    }

    /** Requests the Android soft keyboard after the host has attached this view. */
    fun showSoftKeyboard(): Boolean {
        requestFocus()
        val manager = context.getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
            ?: return false
        return manager.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        if (!gainFocus) cancelAllInput()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) cancelAllInput()
    }

    override fun onDetachedFromWindow() {
        cancelAllInput()
        super.onDetachedFromWindow()
    }

    private fun currentViewport(): GuestViewport? =
        if (width <= 0 || height <= 0) null else viewportProvider(width, height)

    private fun cancelTouchGesture() {
        touchMapper?.cancel()?.forEach(dispatch)
        clearTouchGesture()
    }

    private fun clearTouchGesture() {
        activePointerId = null
        touchMapper = null
    }

    private fun cancelAllInput() {
        cancelTouchGesture()
        input.cancelAll().forEach(dispatch)
        suppressUntilAllPointersUp = false
    }
}
