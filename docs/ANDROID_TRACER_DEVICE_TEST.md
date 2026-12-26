# Android-native tracer device test

## Result

**PASS — on-device run reported by the PocketWindows tester on 2026-12-26.**

The test launched the packaged ARM64 zproot tracer from the installed application's native library directory and ran Android's own `/system/bin/true` child program.

Observed report:

```text
Result: PASS
Tracer executable: <installed application's nativeLibraryDir>/libzproot.so
PT_INTERP loader packaged: true
Tracer exit code: 0
Child success message observed: true
Test program: /system/bin/true
Tracer output:
info: child exited with 0
```

The original report included the full app-private native-library path. It is intentionally abbreviated here because it is installation-specific and does not add reproducibility value.

## What this verifies

- The installed APK contains the ARM64 tracer and PT_INTERP loader.
- Android permits this installed app to start the tracer from `nativeLibraryDir`.
- The tracer creates and supervises its child process for this test.
- The child executes `/system/bin/true`, exits with status 0, and the tracer observes that successful exit.
- The app's smoke-test pass criteria are met on the tested device/build.

## What remains unverified

This test does **not** execute a Linux guest binary from a rootfs. It does not verify rootfs path rewriting, guest glibc or its dynamic linker, PT_INTERP loader handoff, Box64, Wine, or any Windows EXE. The PT_INTERP loader being packaged is not evidence that the loader has successfully loaded a guest interpreter.

## Next validation gates

1. Install a small, versioned ARM64 Linux rootfs in app-private storage with a manifest and SHA-256 verification.
2. Run a minimal guest command through `zproot --rootfs <rootfs> ...` and verify path rewriting without relying on Android's `/system/bin/true` passthrough.
3. Verify a dynamically linked guest binary and the PT_INTERP loader handoff.
4. Only after those pass, integrate and test ARM64 Linux Box64, then Wine, then the repository's x86-64 Windows smoke-test EXE.

No root access, security-policy changes, or unrelated-process tracing are part of these tests.

## Next gate: static Linux guest and rootfs path translation

Implemented after the original device report (commit `9b5c533` and follow-up runtime/CI commits):

- CI cross-compiles `samples/rootfs_smoke.c` as a static AArch64 Linux/musl executable using the pinned Zig toolchain.
- CI verifies the ELF machine is AArch64 and rejects a `PT_INTERP` segment, so this fixture cannot accidentally depend on Android's Bionic loader.
- The APK packages the static guest executable in `nativeLibraryDir` (the Android-approved native-code location) and a versioned marker that is staged under the app-private rootfs at `/etc/pocketwindows-rootfs-marker`.
- The Runtime action stages those assets into app-private storage and runs `libzproot.so --rootfs <private-rootfs> ./libpw_rootfs_smoke.so` with the process working directory set to `nativeLibraryDir`.
- The guest executable is deliberately run from `nativeLibraryDir` rather than copied into writable rootfs storage, avoiding an unverified executable-mapping assumption. The guest is invoked with a relative executable path from `nativeLibraryDir` so zproot does not mistakenly treat the host executable path as a guest-rootfs path. It opens the absolute guest path `/etc/pocketwindows-rootfs-marker`; success requires the tracer to rewrite that path into the app-private rootfs, the guest to read the exact marker, and the tracer to report child exit 0.
- The existing `/system/bin/true` test remains as Stage 1. The rootfs test is Stage 2.

**Status: implementation committed; device execution is pending.** A successful APK build or emulator job that is skipped due to host virtualization limitations must not be described as a rootfs runtime pass.

This gate uses a static Linux guest deliberately. It isolates path translation from glibc, dynamic linker, and PT_INTERP behavior. Those are later gates, followed by Box64, Wine, and Windows EXE execution.
