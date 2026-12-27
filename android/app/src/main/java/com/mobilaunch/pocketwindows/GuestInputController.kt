package com.mobilaunch.pocketwindows

/** Guest input events are deliberately independent of Android View classes. */
internal sealed interface GuestInputEvent {
    data class PointerMove(val x: Int, val y: Int) : GuestInputEvent
    data class PointerButton(val button: GuestPointerButton, val pressed: Boolean) : GuestInputEvent
    data class Key(val keyCode: Int, val pressed: Boolean) : GuestInputEvent
    data class Text(val value: String) : GuestInputEvent
    data class Wheel(val deltaX: Float, val deltaY: Float) : GuestInputEvent
}

internal enum class GuestPointerButton { PRIMARY, SECONDARY, MIDDLE }

/**
 * Tracks held controls and guarantees balanced releases during cancellation.
 * The caller dispatches returned events in order and invokes cancelAll() on
 * focus loss, surface teardown, and session stop.
 */
internal class GuestInputController {
    private val pressedKeys = linkedSetOf<Int>()
    private val pressedButtons = linkedSetOf<GuestPointerButton>()
    private val pressOrder = mutableListOf<GuestInputEvent>()

    fun pointerMove(viewport: GuestViewport, x: Float, y: Float): GuestInputEvent.PointerMove? {
        val point = viewport.toGuest(x, y) ?: return null
        return GuestInputEvent.PointerMove(point.x, point.y)
    }

    fun button(button: GuestPointerButton, pressed: Boolean): List<GuestInputEvent> {
        val down = GuestInputEvent.PointerButton(button, true)
        if (pressed) {
            if (!pressedButtons.add(button)) return emptyList()
            pressOrder.add(down)
        } else {
            if (!pressedButtons.remove(button)) return emptyList()
            pressOrder.remove(down)
        }
        return listOf(GuestInputEvent.PointerButton(button, pressed))
    }

    fun key(keyCode: Int, pressed: Boolean): List<GuestInputEvent> {
        require(keyCode >= 0) { "Key code must be non-negative." }
        val down = GuestInputEvent.Key(keyCode, true)
        if (pressed) {
            if (!pressedKeys.add(keyCode)) return emptyList()
            pressOrder.add(down)
        } else {
            if (!pressedKeys.remove(keyCode)) return emptyList()
            pressOrder.remove(down)
        }
        return listOf(GuestInputEvent.Key(keyCode, pressed))
    }

    fun text(value: String): List<GuestInputEvent> =
        if (value.isEmpty()) emptyList() else listOf(GuestInputEvent.Text(value))

    fun wheel(deltaX: Float, deltaY: Float): List<GuestInputEvent> {
        require(deltaX.isFinite() && deltaY.isFinite()) { "Wheel deltas must be finite." }
        if (deltaX == 0f && deltaY == 0f) return emptyList()
        return listOf(GuestInputEvent.Wheel(deltaX, deltaY))
    }

    /** Releases all held controls in exact reverse global press order. */
    fun cancelAll(): List<GuestInputEvent> {
        val releases = pressOrder.asReversed().map { down ->
            when (down) {
                is GuestInputEvent.PointerButton -> down.copy(pressed = false)
                is GuestInputEvent.Key -> down.copy(pressed = false)
                else -> error("Only held controls may be present in press order.")
            }
        }
        pressOrder.clear()
        pressedButtons.clear()
        pressedKeys.clear()
        return releases
    }

    fun pressedKeyCount(): Int = pressedKeys.size
    fun pressedButtonCount(): Int = pressedButtons.size
}
