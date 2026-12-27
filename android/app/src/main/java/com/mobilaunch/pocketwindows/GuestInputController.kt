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
 * Tracks pressed state so focus loss, surface teardown, or session stop can never
 * leave a guest key or mouse button logically held.
 *
 * The caller must dispatch returned events in order and call cancelAll() on every
 * focus-loss/surface-destroy/session-stop path.
 */
internal class GuestInputController {
    private val pressedKeys = linkedSetOf<Int>()
    private val pressedButtons = linkedSetOf<GuestPointerButton>()

    fun pointerMove(viewport: GuestViewport, x: Float, y: Float): GuestInputEvent.PointerMove? {
        val point = viewport.toGuest(x, y) ?: return null
        return GuestInputEvent.PointerMove(point.x, point.y)
    }

    fun button(button: GuestPointerButton, pressed: Boolean): List<GuestInputEvent> {
        if (pressed) {
            if (!pressedButtons.add(button)) return emptyList()
        } else {
            if (!pressedButtons.remove(button)) return emptyList()
        }
        return listOf(GuestInputEvent.PointerButton(button, pressed))
    }

    fun key(keyCode: Int, pressed: Boolean): List<GuestInputEvent> {
        require(keyCode >= 0) { "Key code must be non-negative." }
        if (pressed) {
            if (!pressedKeys.add(keyCode)) return emptyList()
        } else {
            if (!pressedKeys.remove(keyCode)) return emptyList()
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

    /** Emits release events in reverse press order, then clears all local state. */
    fun cancelAll(): List<GuestInputEvent> {
        val releases = buildList {
            pressedButtons.toList().asReversed().forEach {
                add(GuestInputEvent.PointerButton(it, false))
            }
            pressedKeys.toList().asReversed().forEach {
                add(GuestInputEvent.Key(it, false))
            }
        }
        pressedButtons.clear()
        pressedKeys.clear()
        return releases
    }

    fun pressedKeyCount(): Int = pressedKeys.size
    fun pressedButtonCount(): Int = pressedButtons.size
}
