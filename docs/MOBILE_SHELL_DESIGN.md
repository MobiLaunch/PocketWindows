# PocketWindows mobile shell design

## Goal

PocketWindows should feel like a native Android application that hosts Windows software, not a Windows desktop reduced to phone scale. The Android shell owns navigation, setup, library management, runtime status, and touch-oriented controls. The guest display remains a separate surface and can offer an optional desktop-oriented mode when a real Windows session is integrated.

## First implementation pass

- Use a restrained dark palette with distinct background, surface, and raised-surface levels. Accent colors indicate primary actions and selection rather than filling large areas.
- Use Material 3 rounded shapes consistently.
- Keep primary navigation persistent and thumb reachable.
- Set full-width actions to a 56 dp minimum height. Keep destructive icon actions at least 48 dp.
- Prefer readable 14 sp supporting copy for ordinary explanatory text; retain smaller monospaced output only for diagnostic logs where density is useful.
- Use comfortable 20 dp screen insets and 18–26 dp card radii.
- Preserve Android system installation confirmation and all existing runtime safety boundaries.

## Interaction model

1. **Library:** import and manage Windows files. A future launch action appears only when an executable runtime can actually start the selected program.
2. **Runtime:** clearly distinguish verified probes from unimplemented dynamic Linux, Box64, Wine, and Windows execution.
3. **Settings:** keep development updater configuration and verified installation controls accessible without crowding the main library.
4. **Workspace (future):** provide a dedicated focused application view, a thumb-reachable control dock, large keyboard/mouse toggles, window switching, zoom, and an explicit desktop mode. Do not imply these controls work before a Windows session and input bridge exist.

## Runtime architecture boundary

PocketNT's session/display separation is useful architectural research: the Windows display surface and its input mapping can be hosted independently from the Android navigation shell. PocketWindows should evaluate that pattern when its guest window manager exists, but this UI pass does not import PocketNT source or change the current ARM64 Linux / Wine / Box64 investigation.

Any direct reuse of third-party source requires a separate license and compatibility review before code is copied. Keep the Android shell independent of runtime implementation details.

## Acceptance checks

- Android debug APK assembles and JVM tests pass.
- Every full-width primary action has a minimum 56 dp height.
- Destructive icon actions have at least 48 dp touch bounds.
- Library, Runtime, and Settings navigation remain reachable through the bottom bar.
- Existing import, diagnostics, Vulkan probe, updater, and package-installer flows remain intact.
- No UI label claims that Windows EXEs can already be launched.
