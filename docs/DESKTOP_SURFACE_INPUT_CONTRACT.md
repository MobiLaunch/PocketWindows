# Desktop surface and input contract

Status: design contract; no Windows process or desktop surface is currently connected.

This document defines the boundary between the Android Compose shell and a future Wine desktop session. It exists to prevent the UI from pretending that imported EXE files are running before the runtime and presentation bridge exist.

## Ownership

- Android owns the Activity lifecycle, permissions, display metrics, app-private files, audio focus, and system bars.
- The runtime session owns guest process creation, process exit status, guest display dimensions, and guest-side input injection.
- The presentation layer owns only the Android surface and conversion between Android pointer coordinates and guest desktop coordinates.
- Compose owns the library, settings, session controls, dock, task switcher, and accessibility semantics. It must not own or emulate a fake Windows process.

## Session state machine

A session must expose one of these explicit states:

1. `NotInstalled` — no validated runtime manifest is installed.
2. `Ready` — required runtime components passed integrity and executable probes.
3. `Starting` — launch request accepted; process handles are being created.
4. `Running` — guest process is alive and a display surface is attached.
5. `Paused` — guest is suspended or input is paused; distinguish these conditions in the implementation.
6. `Stopping` — termination requested; cleanup is in progress.
7. `Exited` — process ended with an exit code and captured diagnostics.
8. `Failed` — startup or runtime failure with a stable error category and diagnostic detail.

Never infer `Running` from a button press, downloaded artifact, or successful process spawn alone. Require a live process plus a registered display/session handshake. Every transition must be observable and testable.

## Window model

A guest window record must include:

- stable guest window ID (not list index);
- owning process/session ID;
- title and application identity, when available;
- guest pixel bounds and z-order;
- visibility/minimized state;
- focused state;
- resizable capability;
- last focus timestamp.

The initial milestone may expose a single full-screen guest desktop. Do not fabricate individual window records until Wine's windowing backend provides them. Multi-window support must be layered on a working single-window presentation path.

## Coordinate contract

Use integer guest pixels as the canonical guest coordinate space. Android input arrives in physical surface pixels after applying the Compose/window inset and display-density transforms.

For a guest surface of width `Gw` and height `Gh`, and a displayed content rectangle `R = (left, top, width, height)`, map an Android point `(x, y)` to guest coordinates:

```text
guestX = clamp(floor((x - left) * Gw / width), 0, Gw - 1)
guestY = clamp(floor((y - top) * Gh / height), 0, Gh - 1)
```

Reject pointer events outside the displayed content rectangle unless the UI explicitly implements letterbox-edge capture. Recompute the transform whenever the surface size, guest resolution, content scale, orientation, or insets change. Do not multiply by display density twice.

## Input event contract

The bridge must support, at minimum:

- pointer move with guest coordinates;
- primary/secondary button down and up;
- wheel delta;
- key down and key up using a documented key-code mapping;
- text input as Unicode text, separate from physical key events;
- pointer capture/release;
- focus gained/lost;
- touch gesture cancellation.

Every down event must have a corresponding up or an explicit cancellation on focus loss, surface destruction, session stop, or Activity teardown. Never leave a guest mouse button or key logically held after the Android surface disappears.

Touch behavior:

- single-finger tap: primary click;
- drag: pointer movement while primary button is held only when the selected input mode requests it;
- two-finger gesture: reserved for host zoom/pan controls, not silently forwarded as guest mouse input;
- long press: context-click only when enabled by the user's selected control scheme;
- on-screen mouse mode: visible pointer pad and explicit left/right click controls, each with at least 48dp touch targets;
- keyboard: dedicated show/hide action, with a clear focus indicator and a reliable way to release stuck modifiers.

Do not silently change the mapping between touch and mouse while a guest session is running. Display the active input mode and allow an explicit switch.

## Lifecycle and safety

- Surface destruction detaches presentation first, then pauses or safely continues the guest according to an explicit policy.
- Activity recreation must not create a duplicate guest process.
- Stop must terminate the process tree, close pipes/file descriptors, release input state, and remove temporary session files.
- Runtime artifacts must be verified before execution; imported EXE files remain inert until a validated runtime is ready.
- A failed launch must preserve bounded logs and an actionable failure category.
- Do not request root, broad storage access, or KVM access as a shortcut.

## Required tests before claiming a desktop session

1. Coordinate mapping unit tests: identity, scaling, letterboxing, non-zero offsets, and clamping.
2. Input lifecycle tests: balanced key/button down-up, cancellation on focus loss, and surface destruction.
3. Session state tests: invalid transitions rejected; process spawn alone never marks a session Running.
4. Instrumented Android surface test: attach, resize, detach, reattach, and Activity recreation without duplicate sessions.
5. Runtime integration test: launch the known x64 console fixture, capture exit code/stdout/stderr, then stop a long-running fixture.
6. Presentation test: render a known guest frame and verify orientation, scaling, and input round-trip.
7. Accessibility test: every visible touch control is reachable and at least 48dp where interactive.

## Implementation order

1. Add pure Kotlin coordinate-transform and session-state models with JVM unit tests.
2. Add a touch-input controller with balanced event lifecycle and JVM tests.
3. Add a single-surface presentation host with Android instrumentation tests.
4. Connect it to the runtime process/session API only after dynamic ARM64 guest execution, Box64, and Wine have passed their own gates.
5. Add dock/task-switcher window management only after the guest window backend exposes real window identities and focus events.

The current build has no Wine desktop session, no guest-window enumeration, and no functional EXE launch. This contract is not a feature-completion claim.


## Implemented pure input/session primitives (2026-12-27)

The Android source now contains `GuestViewport`, `DesktopSessionReducer`, `GuestInputController`, and `TouchMouseMapper` with JVM unit tests, plus an Android `DesktopInputView` adapter.

- `GuestViewport` maps viewport-local physical pixels to guest pixels and rejects points outside the content rectangle.
- `DesktopSessionReducer` rejects invalid lifecycle transitions. A session becomes Running only after both process startup and display attachment; display loss moves a running session to Paused.
- `GuestInputController` emits typed pointer, button, key, text, and wheel events. It suppresses duplicate down/up transitions and provides `cancelAll()`, which releases held mouse buttons and keys in reverse press order.
- Text input remains distinct from physical key events, so Unicode/IME input does not get incorrectly synthesized as key codes.
- `DesktopInputView` adapts Android touch, mouse buttons/wheel/hover, hardware key events, and IME text commits into the typed controller events. It cancels active gestures on multi-touch, focus loss, and view detachment. Its dispatch callback is supplied by the future guest-session owner.\n- Android key codes remain Android key codes at this boundary; a guest backend must translate them to the guest OS key representation rather than assuming numeric equivalence with Win32 virtual keys.\n- The view is not yet mounted over a guest display, and its dispatch callback is not connected to a guest process or Wine window backend. Android device-level input delivery still requires instrumentation on the target device.

CI must pass the JVM unit tests before these primitives are considered build-verified. Device instrumentation is still required before claiming correct Android event delivery.
