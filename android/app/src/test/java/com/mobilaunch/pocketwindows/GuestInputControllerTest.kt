package com.mobilaunch.pocketwindows

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuestInputControllerTest {
    @Test fun mapsPointerThroughGuestViewport() {
        val controller = GuestInputController()
        val viewport = GuestViewport(10f, 20f, 200f, 100f, 800, 400)
        assertEquals(GuestInputEvent.PointerMove(400, 200), controller.pointerMove(viewport, 110f, 70f))
        assertEquals(null, controller.pointerMove(viewport, 9f, 70f))
    }

    @Test fun suppressesDuplicateButtonTransitions() {
        val controller = GuestInputController()
        assertEquals(1, controller.button(GuestPointerButton.PRIMARY, true).size)
        assertTrue(controller.button(GuestPointerButton.PRIMARY, true).isEmpty())
        assertEquals(1, controller.button(GuestPointerButton.PRIMARY, false).size)
        assertTrue(controller.button(GuestPointerButton.PRIMARY, false).isEmpty())
    }

    @Test fun suppressesDuplicateKeyTransitions() {
        val controller = GuestInputController()
        assertEquals(1, controller.key(29, true).size)
        assertTrue(controller.key(29, true).isEmpty())
        assertEquals(1, controller.key(29, false).size)
        assertTrue(controller.key(29, false).isEmpty())
    }

    @Test fun cancellationReleasesEveryHeldControlInReverseOrder() {
        val controller = GuestInputController()
        controller.key(29, true)
        controller.key(42, true)
        controller.button(GuestPointerButton.PRIMARY, true)
        controller.button(GuestPointerButton.SECONDARY, true)

        assertEquals(
            listOf(
                GuestInputEvent.PointerButton(GuestPointerButton.SECONDARY, false),
                GuestInputEvent.PointerButton(GuestPointerButton.PRIMARY, false),
                GuestInputEvent.Key(42, false),
                GuestInputEvent.Key(29, false)
            ),
            controller.cancelAll()
        )
        assertEquals(0, controller.pressedKeyCount())
        assertEquals(0, controller.pressedButtonCount())
        assertTrue(controller.cancelAll().isEmpty())
    }

    @Test fun cancellationPreservesReverseOrderAcrossMixedControls() {
        val controller = GuestInputController()
        controller.key(29, true)
        controller.button(GuestPointerButton.PRIMARY, true)
        controller.key(42, true)
        controller.button(GuestPointerButton.SECONDARY, true)

        assertEquals(
            listOf(
                GuestInputEvent.PointerButton(GuestPointerButton.SECONDARY, false),
                GuestInputEvent.Key(42, false),
                GuestInputEvent.PointerButton(GuestPointerButton.PRIMARY, false),
                GuestInputEvent.Key(29, false)
            ),
            controller.cancelAll()
        )
    }

    @Test fun textIsNotConvertedIntoPhysicalKeyEvents() {
        val controller = GuestInputController()
        assertEquals(listOf(GuestInputEvent.Text("Hello 🌍")), controller.text("Hello 🌍"))
        assertTrue(controller.text("").isEmpty())
        assertEquals(0, controller.pressedKeyCount())
    }

    @Test fun ignoresZeroWheelAndPreservesDeltas() {
        val controller = GuestInputController()
        assertTrue(controller.wheel(0f, 0f).isEmpty())
        assertEquals(
            listOf(GuestInputEvent.Wheel(1.5f, -3f)),
            controller.wheel(1.5f, -3f)
        )
    }
}
