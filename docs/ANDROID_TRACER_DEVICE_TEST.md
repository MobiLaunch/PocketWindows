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
