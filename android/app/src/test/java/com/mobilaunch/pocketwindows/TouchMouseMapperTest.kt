package com.mobilaunch.pocketwindows

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchMouseMapperTest {
    private val viewport = GuestViewport(0f, 0f, 200f, 100f, 800, 400)

    @Test fun stationaryTouchProducesOneClickAtReleasePoint() {
        val input = GuestInputController()
        val mapper = TouchMouseMapper(input, viewport, touchSlopPx = 8f)

        assertTrue(mapper.onDown(1, 20f, 30f).isEmpty())
        assertEquals(
            listOf(
                GuestInputEvent.PointerMove(120, 120),
                GuestInputEvent.PointerButton(GuestPointerButton.PRIMARY, true),
                GuestInputEvent.PointerButton(GuestPointerButton.PRIMARY, false)
            ),
            mapper.onUp(1, 30f, 30f)
        )
        assertFalse(mapper.isGestureActive())
        assertEquals(0, input.pressedButtonCount())
    }

    @Test fun movementBeyondSlopStartsDragAndReleaseBalancesButton() {
        val input = GuestInputController()
        val mapper = TouchMouseMapper(input, viewport, touchSlopPx = 8f)

        mapper.onDown(4, 20f, 20f)
        assertEquals(
            listOf(
                GuestInputEvent.PointerMove(80, 80),
                GuestInputEvent.PointerButton(GuestPointerButton.PRIMARY, true),
                GuestInputEvent.PointerMove(120, 80)
            ),
            mapper.onMove(4, 30f, 20f)
        )
        assertTrue(mapper.isDragging())
        assertEquals(
            listOf(
                GuestInputEvent.PointerMove(160, 80),
                GuestInputEvent.PointerButton(GuestPointerButton.PRIMARY, false)
            ),
            mapper.onUp(4, 40f, 20f)
        )
        assertEquals(0, input.pressedButtonCount())
    }

    @Test fun upBeyondSlopStillProducesBalancedDrag() {
        val input = GuestInputController()
        val mapper = TouchMouseMapper(input, viewport, touchSlopPx = 5f)

        mapper.onDown(1, 10f, 10f)
        assertEquals(
            listOf(
                GuestInputEvent.PointerMove(40, 40),
                GuestInputEvent.PointerButton(GuestPointerButton.PRIMARY, true),
                GuestInputEvent.PointerMove(80, 40),
                GuestInputEvent.PointerButton(GuestPointerButton.PRIMARY, false)
            ),
            mapper.onUp(1, 20f, 10f)
        )
        assertEquals(0, input.pressedButtonCount())
    }

    @Test fun cancelDuringDragReleasesPrimaryButton() {
        val input = GuestInputController()
        val mapper = TouchMouseMapper(input, viewport, touchSlopPx = 1f)

        mapper.onDown(9, 10f, 10f)
        mapper.onMove(9, 20f, 10f)
        assertEquals(
            listOf(GuestInputEvent.PointerButton(GuestPointerButton.PRIMARY, false)),
            mapper.onCancel(9)
        )
        assertFalse(mapper.isGestureActive())
        assertEquals(0, input.pressedButtonCount())
    }

    @Test fun ignoresUnexpectedPointerAndSecondDown() {
        val mapper = TouchMouseMapper(GuestInputController(), viewport)
        mapper.onDown(1, 10f, 10f)

        assertTrue(mapper.onDown(2, 20f, 20f).isEmpty())
        assertTrue(mapper.onMove(2, 40f, 40f).isEmpty())
        assertTrue(mapper.onUp(2, 40f, 40f).isEmpty())
        assertTrue(mapper.isGestureActive())
        mapper.cancel()
        assertFalse(mapper.isGestureActive())
    }

    @Test fun ignoresTouchesOutsideViewportAndDoesNotClickOutsideOnRelease() {
        val mapper = TouchMouseMapper(GuestInputController(), viewport)
        assertTrue(mapper.onDown(1, -1f, 20f).isEmpty())
        assertFalse(mapper.isGestureActive())

        mapper.onDown(2, 20f, 20f)
        assertTrue(mapper.onUp(2, 300f, 20f).isEmpty())
    }

    @Test fun rejectsInvalidTouchSlop() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            TouchMouseMapper(GuestInputController(), viewport, Float.NaN)
        }
    }
}
