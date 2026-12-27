package com.mobilaunch.pocketwindows

/**
 * Converts one-finger Android touch gestures into guest mouse events.
 *
 * A stationary touch becomes a click on release. Moving beyond touchSlopPx
 * becomes a primary-button drag. Only the pointer that began the gesture is
 * tracked; a second pointer must cancel the gesture at the Android adapter.
 *
 * This class deliberately has no Android dependencies so gesture semantics
 * can be verified with local JVM tests before wiring a real guest surface.
 */
internal class TouchMouseMapper(
    private val input: GuestInputController,
    private val viewport: GuestViewport,
    private val touchSlopPx: Float = 8f
) {
    private var activePointerId: Int? = null
    private var downX = 0f
    private var downY = 0f
    private var dragging = false

    init {
        require(touchSlopPx.isFinite() && touchSlopPx >= 0f) {
            "Touch slop must be finite and non-negative."
        }
    }

    fun onDown(pointerId: Int, x: Float, y: Float): List<GuestInputEvent> {
        if (activePointerId != null || viewport.toGuest(x, y) == null) return emptyList()
        activePointerId = pointerId
        downX = x
        downY = y
        dragging = false
        return emptyList()
    }

    fun onMove(pointerId: Int, x: Float, y: Float): List<GuestInputEvent> {
        if (activePointerId != pointerId || !x.isFinite() || !y.isFinite()) return emptyList()
        lastX = x
        lastY = y
        if (!dragging && exceedsTouchSlop(x, y)) {
            dragging = true
            val events = mutableListOf<GuestInputEvent>()
            input.pointerMove(viewport, downX, downY)?.let(events::add)
            events += input.button(GuestPointerButton.PRIMARY, true)
            input.pointerMove(viewport, x, y)?.let(events::add)
            return events
        }
        if (!dragging) return emptyList()
        return input.pointerMove(viewport, x, y)?.let(::listOf) ?: emptyList()
    }

    fun onUp(pointerId: Int, x: Float, y: Float): List<GuestInputEvent> {
        if (activePointerId != pointerId) return emptyList()
        val events = mutableListOf<GuestInputEvent>()
        if (!x.isFinite() || !y.isFinite()) {
            if (dragging) events += input.button(GuestPointerButton.PRIMARY, false)
            reset()
            return events
        }
        if (!dragging && viewport.toGuest(x, y) == null) {
            reset()
            return emptyList()
        }

        if (!dragging && exceedsTouchSlop(x, y)) {
            dragging = true
            input.pointerMove(viewport, downX, downY)?.let(events::add)
            events += input.button(GuestPointerButton.PRIMARY, true)
        }

        input.pointerMove(viewport, x, y)?.let(events::add)
        if (dragging) {
            events += input.button(GuestPointerButton.PRIMARY, false)
        } else if (viewport.toGuest(x, y) != null) {
            events += input.button(GuestPointerButton.PRIMARY, true)
            events += input.button(GuestPointerButton.PRIMARY, false)
        }
        reset()
        return events
    }

    /** Releases a drag if the Android gesture is cancelled or interrupted. */
    fun onCancel(pointerId: Int): List<GuestInputEvent> {
        if (activePointerId != pointerId) return emptyList()
        val events = if (dragging) {
            input.button(GuestPointerButton.PRIMARY, false)
        } else {
            emptyList()
        }
        reset()
        return events
    }

    /** Cancels whichever pointer is active, for focus loss/surface teardown. */
    fun cancel(): List<GuestInputEvent> {
        val pointerId = activePointerId ?: return emptyList()
        return onCancel(pointerId)
    }

    fun isGestureActive(): Boolean = activePointerId != null
    fun isDragging(): Boolean = dragging

    private fun exceedsTouchSlop(x: Float, y: Float): Boolean {
        val dx = x - downX
        val dy = y - downY
        return dx * dx + dy * dy > touchSlopPx * touchSlopPx
    }

    private fun reset() {
        activePointerId = null
        dragging = false
    }
}
