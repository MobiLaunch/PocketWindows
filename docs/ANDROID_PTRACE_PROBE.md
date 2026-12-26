# Android child-process ptrace probe

PocketWindows includes a narrowly scoped native probe for the Android host process boundary.

## What it does

When the user requests device diagnostics, the app:

1. Forks one child process from its own process.
2. Has that child call `ptrace(PTRACE_TRACEME)`.
3. Has the child stop itself with `SIGSTOP`.
4. Waits for that child and resumes it with `PTRACE_CONT`.
5. Confirms the child exits normally and returns the result in the shareable diagnostics report.

The probe never attaches to another app, system process, or unrelated PID. All ptrace calls run in the isolated tracer child, not the app's UI process. It does not request root, change SELinux policy, change seccomp filters, or access `/dev/kvm`.

## How to interpret it

- **PASS** means this exact child-tracing sequence worked in the current PocketWindows process on the current device/build.
- **BLOCKED** reports the errno returned by the child's `PTRACE_TRACEME` call, or identifies a `SIGSYS` seccomp-style trap/termination.
- **FAIL** means another stage failed; inspect the stage and errno in the report.

An `EPERM` result is evidence that the current app process cannot use this PRoot prerequisite. It is not by itself proof of whether SELinux, Yama, kernel configuration, or another policy layer caused the denial.

AOSP SELinux policy permits some same-domain app tracing, but that alone does not settle whether a tracer can operate inside an app process. Android's inherited seccomp filter is a separate boundary. The active clean-room `zproot` project documents `ptrace` among the syscalls that can be trapped for Android apps and implements a `SIGSYS` handler to emulate blocked calls. Its Android compatibility notes also identify W^X and SELinux path restrictions. These details vary by Android release, target SDK, and device policy; the Pixel result is authoritative. See [zproot Android compatibility](https://github.com/zproot/zproot/blob/1bec256b6a0f161139a5f62ae98181d9f66154c4/docs/android/compatibility.md) and [its SIGSYS handler](https://github.com/zproot/zproot/blob/1bec256b6a0f161139a5f62ae98181d9f66154c4/src/seccomp/sigsys.zig).

The probe now installs a child-local `SIGSYS` observer and reports a seccomp-style trap separately from a normal `ptrace` errno. If a policy uses a non-catchable action, it reports a child terminated by `SIGSYS`. This still tests only one `PTRACE_TRACEME` attempt, not the complete tracer syscall loop.

## What it does not prove

This is a gate, not a PRoot certification. It does not test PRoot's complete syscall interception, exec handling, fork/clone tracing, signal forwarding, path translation, Android seccomp emulation, executable-loader/W^X handling, guest dynamic linker, glibc, Box64, or Wine. A PASS must be followed by a real Android-native tracer smoke test on the Pixel before the architecture is accepted.

## Android-specific PRoot build lead

The Android-specific `green-green-avk/build-proot-android` scripts document an NDK-based ARM64 build and are MIT-licensed. The inspected build-script snapshot is commit `01f83b8841358450c78333d1b33ab30d4943bec4` (2023-06-23). Its configuration pins PRoot 0.15 and talloc 2.1.14 and hardcodes NDK 23.2.8568313. The PRoot `v0.15_release` annotated tag resolves to source commit `b40accf05dfddbaf44758aa666ade79c57255005`; the PRoot source is GPL-2.0. This is useful evidence that an Android/Bionic PRoot build route exists, but it is old and is not adopted as a PocketWindows runtime dependency. Refresh and audit its talloc source checksum, compiler compatibility, licenses, and device behavior before bundling anything.\n\nA separate current Termux-maintained PRoot fork was also inspected at commit `4f430417c2959969c2fe34cb808deea551fc39ce` (2026-12-25). Its README describes it as PRoot with Termux patches, and its `COPYING` file is GPL-2.0. It contains Android-relevant maintenance, but the repository README does not provide a standalone Android NDK packaging recipe. Treat it as a source candidate for a refreshed port, not a ready-to-use Android executable.


## Newer Android tracer candidate: zproot

A separate clean-room Android tracer project, [zproot](https://github.com/zproot/zproot), is worth evaluating instead of assuming upstream C PRoot can simply be dropped into the app. The inspected immutable source revision is `1bec256b6a0f161139a5f62ae98181d9f66154c4` (2026-12-25), licensed MIT. Its code includes an Android SIGSYS handler, an AArch64 `clone(SIGCHLD)` child path, and a PT_INTERP loader intended to stage in Android `nativeLibraryDir` to address app-data W^X restrictions.

Important limitation: zproot's own README says rootfs installation and dynamic guest execution still need end-to-end device verification. Its M9/M10 milestones are implemented but device verification is pending. We therefore treat it as a source candidate for a separately pinned prototype, not as a proven runtime or a bundled binary. Its design also demonstrates why a simple ptrace pass is insufficient: seccomp syscall emulation and an executable-loader path must be validated too.

References:
- [zproot source at pinned revision](https://github.com/zproot/zproot/tree/1bec256b6a0f161139a5f62ae98181d9f66154c4)
- [zproot MIT license at pinned revision](https://github.com/zproot/zproot/blob/1bec256b6a0f161139a5f62ae98181d9f66154c4/LICENSE)
- [zproot Android compatibility notes](https://github.com/zproot/zproot/blob/1bec256b6a0f161139a5f62ae98181d9f66154c4/docs/android/compatibility.md)
- [zproot PT_INTERP loader design](https://github.com/zproot/zproot/blob/1bec256b6a0f161139a5f62ae98181d9f66154c4/docs/architecture/loader.md)
- [Independent Android 16 PRoot restrictions and loader notes](https://github.com/oonid/pr/blob/main/docs/important-notes.md) (device-specific third-party evidence, not a Pixel 10 Pro XL result)

References:
- Build scripts: https://github.com/green-green-avk/build-proot-android/tree/01f83b8841358450c78333d1b33ab30d4943bec4
- Scripts' MIT license: https://github.com/green-green-avk/build-proot-android/blob/01f83b8841358450c78333d1b33ab30d4943bec4/LICENSE
- Android app sandbox: https://source.android.com/docs/security/app-sandbox
- Android SELinux: https://source.android.com/docs/security/features/selinux
