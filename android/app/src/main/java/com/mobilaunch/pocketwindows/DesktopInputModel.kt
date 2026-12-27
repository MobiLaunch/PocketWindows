package com.mobilaunch.pocketwindows

/** Maps Android viewport-local physical pixels into guest desktop pixels. */
internal data class GuestViewport(
    val left: Float, val top: Float, val width: Float, val height: Float,
    val guestWidth: Int, val guestHeight: Int
) {
    init {
        require(width > 0f && height > 0f) { "Viewport dimensions must be positive." }
        require(guestWidth > 0 && guestHeight > 0) { "Guest dimensions must be positive." }
        require(left.isFinite() && top.isFinite() && width.isFinite() && height.isFinite())
    }

    fun toGuest(x: Float, y: Float): GuestPoint? {
        if (!x.isFinite() || !y.isFinite()) return null
        if (x < left || y < top || x >= left + width || y >= top + height) return null
        val gx = (((x - left) * guestWidth) / width).toInt().coerceIn(0, guestWidth - 1)
        val gy = (((y - top) * guestHeight) / height).toInt().coerceIn(0, guestHeight - 1)
        return GuestPoint(gx, gy)
    }
}

internal data class GuestPoint(val x: Int, val y: Int)

internal enum class DesktopSessionState {
    NOT_INSTALLED, READY, STARTING, RUNNING, PAUSED, STOPPING, EXITED, FAILED
}

internal data class DesktopSessionSnapshot(
    val state: DesktopSessionState = DesktopSessionState.NOT_INSTALLED,
    val processStarted: Boolean = false,
    val displayAttached: Boolean = false,
    val exitCode: Int? = null,
    val failure: String? = null
)

internal sealed interface DesktopSessionEvent {
    data object RuntimeVerified : DesktopSessionEvent
    data object LaunchRequested : DesktopSessionEvent
    data object ProcessStarted : DesktopSessionEvent
    data object DisplayAttached : DesktopSessionEvent
    data object DisplayDetached : DesktopSessionEvent
    data object PauseRequested : DesktopSessionEvent
    data object ResumeRequested : DesktopSessionEvent
    data object StopRequested : DesktopSessionEvent
    data class ProcessExited(val exitCode: Int) : DesktopSessionEvent
    data class LaunchFailed(val reason: String) : DesktopSessionEvent
}

/** A session is RUNNING only after both process startup and display attachment. */
internal object DesktopSessionReducer {
    fun reduce(current: DesktopSessionSnapshot, event: DesktopSessionEvent): DesktopSessionSnapshot =
        when (event) {
            DesktopSessionEvent.RuntimeVerified -> {
                require(current.state in setOf(DesktopSessionState.NOT_INSTALLED, DesktopSessionState.FAILED, DesktopSessionState.EXITED))
                DesktopSessionSnapshot(state = DesktopSessionState.READY)
            }
            DesktopSessionEvent.LaunchRequested -> {
                require(current.state in setOf(DesktopSessionState.READY, DesktopSessionState.EXITED, DesktopSessionState.FAILED))
                DesktopSessionSnapshot(state = DesktopSessionState.STARTING)
            }
            DesktopSessionEvent.ProcessStarted -> {
                require(current.state == DesktopSessionState.STARTING)
                val next = current.copy(processStarted = true)
                if (next.displayAttached) next.copy(state = DesktopSessionState.RUNNING) else next
            }
            DesktopSessionEvent.DisplayAttached -> {
                require(current.state in setOf(DesktopSessionState.STARTING, DesktopSessionState.RUNNING, DesktopSessionState.PAUSED))
                val next = current.copy(displayAttached = true)
                if (next.processStarted && current.state == DesktopSessionState.STARTING) next.copy(state = DesktopSessionState.RUNNING) else next
            }
            DesktopSessionEvent.DisplayDetached -> {
                require(current.state in setOf(DesktopSessionState.STARTING, DesktopSessionState.RUNNING, DesktopSessionState.PAUSED))
                current.copy(displayAttached = false, state = if (current.state == DesktopSessionState.RUNNING) DesktopSessionState.PAUSED else current.state)
            }
            DesktopSessionEvent.PauseRequested -> {
                require(current.state == DesktopSessionState.RUNNING)
                current.copy(state = DesktopSessionState.PAUSED)
            }
            DesktopSessionEvent.ResumeRequested -> {
                require(current.state == DesktopSessionState.PAUSED && current.processStarted && current.displayAttached)
                current.copy(state = DesktopSessionState.RUNNING)
            }
            DesktopSessionEvent.StopRequested -> {
                require(current.state in setOf(DesktopSessionState.STARTING, DesktopSessionState.RUNNING, DesktopSessionState.PAUSED))
                current.copy(state = DesktopSessionState.STOPPING, displayAttached = false)
            }
            is DesktopSessionEvent.ProcessExited -> {
                require(current.state in setOf(DesktopSessionState.STARTING, DesktopSessionState.RUNNING, DesktopSessionState.PAUSED, DesktopSessionState.STOPPING))
                current.copy(state = DesktopSessionState.EXITED, displayAttached = false, exitCode = event.exitCode, failure = null)
            }
            is DesktopSessionEvent.LaunchFailed -> {
                require(current.state in setOf(DesktopSessionState.STARTING, DesktopSessionState.STOPPING))
                current.copy(state = DesktopSessionState.FAILED, displayAttached = false, failure = event.reason.ifBlank { "Unspecified launch failure." })
            }
        }
}
