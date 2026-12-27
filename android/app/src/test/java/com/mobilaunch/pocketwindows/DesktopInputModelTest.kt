package com.mobilaunch.pocketwindows

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class DesktopInputModelTest {
    @Test fun mapsIdentityCoordinates() {
        val viewport = GuestViewport(0f, 0f, 800f, 600f, 800, 600)
        assertEquals(GuestPoint(120, 240), viewport.toGuest(120f, 240f))
    }

    @Test fun mapsScaledCoordinatesAndOffsets() {
        val viewport = GuestViewport(20f, 30f, 400f, 300f, 1600, 1200)
        assertEquals(GuestPoint(800, 600), viewport.toGuest(220f, 180f))
    }

    @Test fun rejectsLetterboxOutsideViewport() {
        val viewport = GuestViewport(50f, 25f, 200f, 100f, 800, 400)
        assertNull(viewport.toGuest(49.9f, 50f))
        assertNull(viewport.toGuest(100f, 125f))
    }

    @Test fun clampsLastPixelInsideViewport() {
        val viewport = GuestViewport(10f, 10f, 100f, 100f, 640, 480)
        assertEquals(GuestPoint(639, 479), viewport.toGuest(109.99f, 109.99f))
    }

    @Test fun rejectsInvalidViewportDimensions() {
        assertThrows(IllegalArgumentException::class.java) {
            GuestViewport(0f, 0f, 0f, 100f, 640, 480)
        }
    }

    @Test fun processSpawnAloneDoesNotMarkSessionRunning() {
        var session = DesktopSessionReducer.reduce(
            DesktopSessionSnapshot(),
            DesktopSessionEvent.RuntimeVerified
        )
        session = DesktopSessionReducer.reduce(session, DesktopSessionEvent.LaunchRequested)
        session = DesktopSessionReducer.reduce(session, DesktopSessionEvent.ProcessStarted)
        assertEquals(DesktopSessionState.STARTING, session.state)
        session = DesktopSessionReducer.reduce(session, DesktopSessionEvent.DisplayAttached)
        assertEquals(DesktopSessionState.RUNNING, session.state)
    }

    @Test fun displayCanAttachBeforeProcessStart() {
        var session = DesktopSessionSnapshot(state = DesktopSessionState.STARTING)
        session = DesktopSessionReducer.reduce(session, DesktopSessionEvent.DisplayAttached)
        assertEquals(DesktopSessionState.STARTING, session.state)
        session = DesktopSessionReducer.reduce(session, DesktopSessionEvent.ProcessStarted)
        assertEquals(DesktopSessionState.RUNNING, session.state)
    }

    @Test fun displayLossPausesSessionAndResumeRequiresDisplay() {
        var session = DesktopSessionSnapshot(
            state = DesktopSessionState.RUNNING,
            processStarted = true,
            displayAttached = true
        )
        session = DesktopSessionReducer.reduce(session, DesktopSessionEvent.DisplayDetached)
        assertEquals(DesktopSessionState.PAUSED, session.state)
        assertThrows(IllegalArgumentException::class.java) {
            DesktopSessionReducer.reduce(session, DesktopSessionEvent.ResumeRequested)
        }
    }

    @Test fun recordsExitCodeAndClearsDisplay() {
        val session = DesktopSessionSnapshot(
            state = DesktopSessionState.RUNNING,
            processStarted = true,
            displayAttached = true
        )
        val exited = DesktopSessionReducer.reduce(session, DesktopSessionEvent.ProcessExited(7))
        assertEquals(DesktopSessionState.EXITED, exited.state)
        assertEquals(7, exited.exitCode)
        assertEquals(false, exited.displayAttached)
    }

    @Test fun rejectsInvalidTransitions() {
        assertThrows(IllegalArgumentException::class.java) {
            DesktopSessionReducer.reduce(DesktopSessionSnapshot(), DesktopSessionEvent.ProcessStarted)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DesktopSessionReducer.reduce(
                DesktopSessionSnapshot(state = DesktopSessionState.READY),
                DesktopSessionEvent.ResumeRequested
            )
        }
    }
}
