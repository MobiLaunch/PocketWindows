# Android child-process ptrace probe

PocketWindows includes a narrowly scoped native probe for the Android host process boundary.

## What it does

When the user requests device diagnostics, the app:

1. Forks one child process from its own process.
2. Has that child call `ptrace(PTRACE_TRACEME)`.
3. Has the child stop itself with `SIGSTOP`.
4. Waits for that child and resumes it with `PTRACE_CONT`.
5. Confirms the child exits normally and returns the result in the shareable diagnostics report.

The probe never attaches to another app, system process, or unrelated PID. It does not request root, change SELinux policy, change seccomp filters, or access `/dev/kvm`.

## How to interpret it

- **PASS** means this exact child-tracing sequence worked in the current PocketWindows process on the current device/build.
- **BLOCKED** reports the errno returned by the child's `PTRACE_TRACEME` call.
- **FAIL** means another stage failed; inspect the stage and errno in the report.

An `EPERM` result is evidence that the current app process cannot use this PRoot prerequisite. It is not by itself proof of whether SELinux, Yama, kernel configuration, or another policy layer caused the denial.

AOSP's published SELinux policy explicitly permits `untrusted_app_all` to ptrace itself, and the base app-domain policy similarly allows app-domain self-ptrace while forbidding ptrace across app/system domains. AOSP's app seccomp policy also does not generally block `ptrace`. This makes tracing an app-owned child plausible on stock Android, but OEM policy, kernel behavior, and the exact Pixel build still make the on-device result authoritative. See [AOSP untrusted-app policy](https://android.googlesource.com/platform/system/sepolicy/+/refs/heads/master/private/untrusted_app_all.te), [AOSP app-domain policy](https://android.googlesource.com/platform/system/sepolicy/+/refs/heads/master/private/app.te), and [Android app sandbox](https://source.android.com/docs/security/app-sandbox).

## What it does not prove

This is a gate, not a PRoot certification. It does not test PRoot's complete syscall interception, exec handling, fork/clone tracing, signal forwarding, path translation, guest dynamic linker, glibc, Box64, or Wine. A PASS must be followed by a real Android-native PRoot smoke test on the Pixel before the architecture is accepted.

## Android-specific PRoot build lead

The Android-specific `green-green-avk/build-proot-android` scripts document an NDK-based ARM64 build and are MIT-licensed. The inspected build-script snapshot is commit `01f83b8841358450c78333d1b33ab30d4943bec4` (2023-06-23). Its configuration pins PRoot 0.15 and talloc 2.1.14 and hardcodes NDK 23.2.8568313. The PRoot `v0.15_release` annotated tag resolves to source commit `b40accf05dfddbaf44758aa666ade79c57255005`; the PRoot source is GPL-2.0. This is useful evidence that an Android/Bionic PRoot build route exists, but it is old and is not adopted as a PocketWindows runtime dependency. Refresh and audit its talloc source checksum, compiler compatibility, licenses, and device behavior before bundling anything.\n\nA separate current Termux-maintained PRoot fork was also inspected at commit `4f430417c2959969c2fe34cb808deea551fc39ce` (2026-12-25). Its README describes it as PRoot with Termux patches, and its `COPYING` file is GPL-2.0. It contains Android-relevant maintenance, but the repository README does not provide a standalone Android NDK packaging recipe. Treat it as a source candidate for a refreshed port, not a ready-to-use Android executable.

References:
- Build scripts: https://github.com/green-green-avk/build-proot-android/tree/01f83b8841358450c78333d1b33ab30d4943bec4
- Scripts' MIT license: https://github.com/green-green-avk/build-proot-android/blob/01f83b8841358450c78333d1b33ab30d4943bec4/LICENSE
- Android app sandbox: https://source.android.com/docs/security/app-sandbox
- Android SELinux: https://source.android.com/docs/security/features/selinux
