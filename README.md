# PocketWindows

A native Android Windows-application compatibility platform, with gaming as the priority.

**Target:** Google Pixel 10 Pro XL (Tensor G5, ARM64).

> Early foundation only. The Android shell is a UI prototype; no Windows runtime is bundled or functional yet.

## Goals
- Run compatible Windows x86/x64 applications locally on Android.
- Prioritize PC games while supporting desktop applications.
- Manage isolated containers and per-app configurations.
- Provide touch, mouse, keyboard, and controller input.
- Expose graphics, resolution, performance, and diagnostics settings.

## Architecture
- `android/`: Kotlin + Jetpack Compose application.
- `runtime/`: Wine, CPU translation, graphics, and root filesystem integration.
- `profiles/`: device and application profiles.
- `docs/`: architecture and validation records.

## Technical constraints
Android is ARM64. Windows x86/x64 apps need CPU translation, a compatible Wine build, and a working graphics translation path. Tensor G5 is not an Adreno GPU; Qualcomm Turnip must not be assumed compatible. Driver selection requires device-level Vulkan and rendering tests.

PocketWindows does not install a licensed copy of Windows. Wine supplies Windows API compatibility. Users supply legally obtained installers and licenses.

## Build
Open `android/` in Android Studio, install the Android SDK required by the Gradle configuration, and run the `app` configuration.

The initial app is a UI foundation only; it does not launch EXE files.

## Milestones
1. Build and validate the native Android shell.
2. Inventory Pixel 10 Pro XL ABI, Vulkan capabilities, Android restrictions, and thermals.
3. Select and validate an Android-compatible Wine + x86-64 translation stack.
4. Launch a minimal Windows test executable.
5. Validate graphics translation and begin game testing, starting with The Sims 4.

## Engineering rules
- Verify compatibility against upstream documentation and reproducible tests.
- Pin third-party components and preserve license notices.
- Never mark a feature working before it passes a test.
- Keep UI independent of runtime implementation.
- Integrate incrementally.
