# Architecture and implementation boundaries

## Product model

PocketWindows is a native Android host for isolated Windows-compatibility environments. It is not a Windows VM and does not contain a Windows license or system image.

The Android app owns:
- library metadata and launch intents;
- runtime/container lifecycle;
- user-selected installer import;
- per-container configuration;
- input mapping and Android lifecycle integration;
- diagnostics, logs, and performance telemetry.

The runtime owns:
- a Linux-compatible userspace/root filesystem where required;
- Wine and its Windows API implementation;
- x86/x86-64 instruction translation or an alternative ARM64 Wine strategy;
- graphics translation and display integration;
- audio, input, and process supervision.

Keep this boundary behind interfaces. The UI must not depend directly on Wine, Box64, PRoot, or a specific graphics driver.

## Proposed Android modules

Initial app is deliberately a single module. Split only when the boundaries become real:
- `:app`: application entry point and navigation.
- `:core:model`: app, container, device, and runtime state models.
- `:core:runtime-api`: runtime provider interfaces and capability reporting.
- `:feature:library`: imported Windows app library.
- `:feature:containers`: container creation and configuration.
- `:feature:input`: touch/gamepad/mouse/keyboard mapping.
- `:feature:diagnostics`: logs, Vulkan facts, CPU ABI, thermal and memory status.

## Runtime investigation

The first candidate to study is Winlator, an Android project integrating Wine with Box86/Box64 and graphics components. Its upstream source and third-party components have separate licenses and build requirements. Do not copy binaries or source into this repository until the exact component versions, licenses, notices, build provenance, and Android compatibility have been reviewed.

Important distinction: a Box64 build targeting Android is not automatically interchangeable with a conventional Linux Box64 build. The Wine build, libc/userspace, loader, and translation layer must match. See the Box64 Wine documentation and Android-specific upstream project guidance before selecting a runtime.

## Pixel 10 Pro XL graphics risk

The Tensor G5 graphics device is reported as Imagination PowerVR D-Series DXT-48-1536, not Qualcomm Adreno and not Mali. Therefore:
- do not assume Turnip is usable;
- do not assume a Vortek build that documents Mali support also supports PowerVR;
- collect the actual device's Vulkan device name, API version, driver version, extensions, and format support;
- validate a basic Vulkan surface/present path before attempting DXVK;
- validate DXVK with a small Direct3D 9/11 test before attempting a large game.

The Android app must show "unsupported / unverified" rather than silently selecting an incompatible driver.

## Isolation and Android constraints

Use app-private storage for container data. Avoid broad storage permissions. Import installers through Android's Storage Access Framework and copy them into app-private storage after explicit user selection. Keep each container under a unique directory and validate paths before process launch. Never execute an installer automatically on import.

Runtime execution must respect Android process, SELinux, linker, executable-memory, and background-execution restrictions. Any requirement for root access or device modification is a product decision requiring separate review; the initial goal is non-root operation.

## Game target: The Sims 4

Treat the game as a sequence of gates, not a single launch test:
1. Start the runtime and Wine desktop.
2. Launch a small native Windows x64 test application.
3. Launch a Direct3D test application through the selected renderer.
4. Install and authenticate the supported game distribution.
5. Reach the game menu.
6. Load a saved household and enter live mode.
7. Validate audio, input, saves, heat, sustained frame pacing, and memory pressure.

EA App / Steam authentication, DRM, launchers, video playback, and game updates may be separate blockers from the game engine itself.

## Status vocabulary

- **Planned:** no implementation yet.
- **Implemented:** code exists, but has not passed validation.
- **Verified:** reproducible test passed on a named device/build.
- **Blocked:** a documented dependency or incompatibility prevents progress.

Never use "working" without recording the device, Android build, runtime version, graphics driver, test case, and result.
