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

**Status: PASS — real-device execution reported by the PocketWindows tester on 2026-12-26.** A successful APK build or an emulator job skipped due to host virtualization limitations is not itself a runtime pass; the result below is from the installed app on the target device.

This gate uses a static Linux guest deliberately. It isolates path translation from glibc, dynamic linker, and PT_INTERP behavior. Those are later gates, followed by Box64, Wine, and Windows EXE execution.


## Real-device result: static Linux guest/rootfs path translation

**PASS — on-device run reported by the PocketWindows tester on 2026-12-26.**

Observed report (installation-specific paths shortened):

```text
Result: PASS
Stage 1 — Android-native tracer
PT_INTERP loader packaged: true
Tracer exit code: 0
Child success message observed: true
Stage 1 result: PASS

Stage 2 — Linux guest rootfs path translation
Rootfs: <app-private filesDir>/linux-rootfs-smoke-v1
Guest executable: <nativeLibraryDir>/libpw_rootfs_smoke.so
Guest executable packaged in nativeLibraryDir: true
Guest executable is static ARM64: verified by CI ELF checks
Tracer exit code: 0
Guest marker observed: true
Tracer observed guest exit 0: true
Stage 2 result: PASS

Tracer and guest output:
ROOTFS_PATH_TRANSLATION_PASS
info: child exited with 0
```

This confirms the static ARM64 Linux guest opened and validated the marker at its absolute guest path through zproot path translation on the target Android device. It is a real-device result, not inferred from CI.

### Scope boundary

The PASS establishes:
- Android-native tracer launch and child supervision.
- Launch of this static ARM64 Linux guest.
- Absolute-path translation into the app-private rootfs.
- Successful guest read of the expected marker and exit status 0.

It does **not** establish glibc compatibility, dynamic `PT_INTERP` handoff, a complete Linux distribution, Box64, Wine, Windows EXE execution, or general Linux compatibility.

### Next gate: dynamic interpreter handoff

The next isolated test will use a deliberately minimal ARM64 ELF with a `PT_INTERP` entry and a controlled interpreter staged inside the rootfs. The test should prove that zproot's packaged loader can load the guest interpreter from the rootfs and transfer control to it. This is an interpreter-mechanics test only; it must not be represented as a glibc test. A separate dynamically linked musl/glibc test will be required to validate a real C runtime and shared-library resolution before Box64 is introduced.


## Repeat real-device result: static Linux guest/rootfs path translation

**PASS — second on-device run reported by the PocketWindows tester on 2026-12-26.** The second report again passed both stages, with a different installation-specific `nativeLibraryDir` path and the same app-private rootfs fixture.

Observed Stage 2 assertions:

- Static ARM64 guest present and executable in `nativeLibraryDir`.
- Tracer exit code: 0.
- Guest marker observed: true.
- Tracer observed guest exit 0: true.
- Guest output: `ROOTFS_PATH_TRANSLATION_PASS`.

This is a repeat run of the same test, not a new capability gate. It increases confidence that the existing test is repeatable across app installations. It does not add evidence for dynamic interpreter handoff, glibc, Box64, Wine, or Windows EXE execution.



## PT_INTERP handoff design audit

The next test is intentionally **not** marked implemented yet. Inspection of the pinned zproot source shows that its ordinary dynamic-exec path writes a patched `.zproot` sibling next to the guest executable. PocketWindows must not assume Android will execute that patched file when it resides in the app-writable rootfs. The documented `--patched` alternative avoids that write, but requires a pre-patched executable whose PT_INTERP points at the installed loader; the app's `nativeLibraryDir` is installation-specific and cannot be safely hard-coded into a build artifact.

The upstream loader's source implements ARM64 `ET_DYN` interpreter mapping, `AT_BASE` update, and control transfer. This is source-level implementation evidence only, not an Android runtime result. Before adding the device fixture, PocketWindows needs a verified staging/launch strategy that satisfies Android executable-location restrictions and resolves the actual installed loader path. The static rootfs PASS above does not cover this behavior.
