# PocketWindows

A native Android host for Windows application compatibility, with PC gaming as a long-term goal.

## Current application features

- Import Windows `.exe` and `.msi` files through Android's document picker.
- Validate PE headers and show executable architecture, bitness, and subsystem in the library.
- Copy imported files into app-private storage; no broad storage permission is requested.
- Persist the library across app restarts and remove imported files from the library.
- Collect device, ABI, memory, storage, thermal, OpenGL ES, and Vulkan diagnostics.
- Run a real Android Vulkan surface / swapchain / acquire / clear / present smoke test.
- Check and install signed development APK updates through Android's package installer.
- Download pinned runtime artifacts with HTTPS enforcement, resumable HTTP ranges, exact-size limits, SHA-256 verification, and atomic publication.
- Validate runtime component manifests for immutable source revisions, license references, safe install paths, and dependency order.

**Important:** importing a Windows file does not execute it. Wine and x86-64 translation are not yet integrated, so Windows application launch is not available in this build. Runtime download and manifest validation are infrastructure only; no rootfs or execution runtime is advertised as installed.

## Architecture

- `android/`: Kotlin + Jetpack Compose application and native Vulkan probe.
- `runtime/`: Wine, CPU translation, graphics, and root filesystem integration work.
- `profiles/`: device and application profiles.
- `docs/`: architecture and device validation records.

## Device validation

The Pixel 10 Pro XL development device has passed the Vulkan Android surface test. The test created a swapchain, acquired an image, cleared a frame, and presented it successfully. See [device validation](docs/DEVICE_VALIDATION.md).

The device uses Tensor G5 and an Imagination PowerVR D-Series GPU. Qualcomm Turnip / Adreno assumptions must not be applied to this device.

## Desktop presentation and input

The desktop surface/input boundary and required validation gates are documented in [DESKTOP_SURFACE_INPUT_CONTRACT.md](docs/DESKTOP_SURFACE_INPUT_CONTRACT.md). This is an implementation contract, not a claim that guest windows or EXE launch are available.

## Runtime direction

The runtime investigation is focused on an Android-compatible ARM64 userspace, Wine, and x86-64 translation. Android's privileged virtualization APIs and inaccessible app-level `/dev/kvm` are not assumed to be available to ordinary app installs. See [runtime integration notes](runtime/README.md), [verified artifact downloads](docs/VERIFIED_RUNTIME_ARTIFACTS.md), and the [runtime manifest contract](docs/RUNTIME_MANIFEST.md).

## Build

Open `android/` in Android Studio, install the Android SDK required by the Gradle configuration, and run the `app` configuration. CI builds the arm64-v8a debug APK and a small x86-64 Windows smoke-test executable.

## Engineering rules

- Verify compatibility against upstream documentation and reproducible device tests.
- Pin third-party components and preserve license notices.
- Never represent an unimplemented feature as available.
- Keep the Android UI independent of Wine, Box64, and graphics-driver internals.
- Do not bundle proprietary game files, Windows system files, or unlicensed redistributables.
