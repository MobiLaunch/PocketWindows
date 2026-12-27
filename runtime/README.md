# Runtime integration workspace

The Android application has a persistent EXE/MSI library, a PE header inspector, device diagnostics, and a verified Vulkan surface/presentation path on the Pixel 10 Pro XL development device. Windows execution is not integrated yet.

## Runtime architecture decision

The first execution target is a **64-bit x86 Windows GUI/console smoke-test application** running through a Linux userspace hosted by Android:

1. Android ARM64 app owns the UI, storage permissions, lifecycle, input, and Android surface.
2. A private ARM64 Linux userspace supplies glibc and the Linux filesystem layout expected by Linux runtime binaries.
3. PRoot provides an unprivileged userspace filesystem view; it does not provide a VM or kernel isolation.
4. An ARM64-hosted Box64 build translates x86-64 Linux/Wine instructions.
5. An x86-64 Wine build provides Windows API compatibility.
6. The first output path is a simple window/surface bridge; Direct3D translation is a later, separate milestone.

This is the architecture used as a reference by Winlator-style Android projects, which document Wine + Box64/Box86 + PRoot + a Linux root filesystem. It is not evidence that every upstream binary can be copied directly into PocketWindows.

### ABI constraint

Do not combine an Android-native Box64 executable with an arbitrary Linux x86-64 Wine build and assume it will work. Box64's maintainers explicitly distinguish the Android build from an x86-64 Linux userspace emulator; the Wine/runtime side must match the selected ABI and libc arrangement. The official Box64 Wine guide also distinguishes x86-64 Wine, WOW64, and the experimental Box32 path.

### Graphics constraint for the development phone

The Pixel 10 Pro XL reports an Imagination PowerVR D-Series DXT-48-1536 GPU. Its successful Vulkan surface test proves Android Vulkan surface creation, swapchain creation, acquisition, clear, and presentation. It does **not** prove that DXVK, VKD3D-Proton, WineD3D, or a particular guest-driver path works.

Winlator WB64 describes Vortek as experimental for processors incompatible with Turnip. Its published minimum requirements still name Adreno 610, so that README is not proof of PowerVR compatibility. The initial milestone therefore targets a CPU-rendered or basic 2D Windows smoke test before any Direct3D claim.

## Updated Wine / Box64 architecture evaluation

The initial x86-64 Wine + Box64 route remains a valid candidate, but it is no longer the only route to evaluate. Current upstream Box64 build documentation describes building **Box64EC and WOWBox64 Wine modules on ARM64 Linux**:

- `ARM64=ON`, `ARM_DYNAREC=ON`, `NOBOX64=ON`, `ARM64EC=ON`, and `WOW64=ON` configure the Wine modules.
- The `box64ec` target produces `box64ec.dll` for x64 Windows compatibility through ARM64EC.
- The `wowbox64` target produces `wowbox64.dll` for 32-bit x86 compatibility.
- Omitting `NOBOX64` also builds the regular Linux Box64 executable.

These are upstream build instructions, not proof that a complete ARM64 Wine + Box64EC package will run on Android. Treat this as a second architecture candidate and build/test it separately before choosing it. See [Box64 compile documentation](https://github.com/ptitSeb/box64/blob/main/docs/COMPILE.md#box64ec-and-wowbox64-for-wine-on-linux) and [Box64 Wine guide](https://github.com/ptitSeb/box64/blob/main/docs/WINE.md).

### Candidate A — x86-64 Wine WOW64 under Box64

- ARM64 Linux Box64 executes x86-64 Linux/Wine binaries inside the ARM64 glibc rootfs.
- Use an x86-64 Wine WOW64 build to cover both 32-bit and 64-bit Windows applications without depending on a separate 32-bit Linux userspace.
- This remains the simplest conceptual route for the current x64 smoke-test target, but it still requires a reproducible Wine build and on-device validation.

### Candidate B — ARM64 Wine with Box64EC / WOWBox64

- Build the ARM64 Wine userspace and the Box64EC/WOWBox64 modules using the upstream instructions.
- This may reduce the amount of x86-64 Linux userspace code that must be translated, but introduces ARM64EC/WOW64 integration and loader requirements.
- Verify the exact Wine fork/version, module loading, x64 PE execution, 32-bit PE execution, and license notices before selecting it.

### Host boundary and PRoot risk

PRoot is not an Android app sandbox or VM. Its upstream manual describes it as a ptrace-based userspace implementation of chroot/bind/binfmt behavior. Therefore, the intended split is:

1. **Android host executable:** PRoot must be built for Android's Bionic/arm64 ABI (or another specifically verified Android-compatible host build). A generic glibc Linux PRoot executable must not be assumed runnable directly by Android.
2. **Guest userspace:** Box64 and Wine components built for the selected Linux/glibc guest ABI execute inside the rootfs.
3. **Android policy gate:** PRoot's ptrace behavior must be tested on the unrooted Pixel app process under the actual Android 17 SELinux/seccomp policy. If the app cannot trace its child process, this design is blocked; do not imply that PRoot's upstream "unprivileged" description guarantees Android compatibility.

Reference: [PRoot manual](https://github.com/proot-me/proot/blob/master/doc/proot/manual.rst), especially its description of ptrace and host-kernel syscall mediation.

### Architecture selection gate

Do not select Candidate A or B based on build success alone. Keep both as research candidates until all of the following pass on the target device:

- Host launcher can execute the Android-native PRoot build from app-private storage.
- PRoot can trace and launch a child process without root or elevated permissions.
- The guest dynamic linker and glibc resolve all runtime dependencies.
- Box64 or the ARM64EC/WOW64 integration reports the expected version and architecture.
- The repository x64 GUI and console Windows smoke tests execute and return captured exit codes.
- Android can receive the guest window output and route touch/keyboard input.
- Repeated launch/stop, process cleanup, app background/foreground, and low-memory conditions are tested.

The first milestone remains a basic 2D/CPU-rendered x64 Windows smoke test. No Direct3D or general application-compatibility claim follows from these architecture experiments.


### Android seccomp and W^X are separate gates

A child-tracing PASS is necessary but not sufficient. Android app processes inherit seccomp policy and SELinux/W^X restrictions that can affect syscall interception and executing guest binaries from app-writable storage. The active clean-room [zproot](https://github.com/zproot/zproot) project documents a SIGSYS handler for blocked syscalls and a PT_INTERP loader staged in `nativeLibraryDir` to address Android's executable-file restrictions. Its inspected source is pinned at `1bec256b6a0f161139a5f62ae98181d9f66154c4` (2026-12-25), MIT-licensed. Its own README still marks end-to-end rootfs and dynamic guest execution as awaiting device verification, so it is a research candidate—not a proven drop-in runtime.

Before accepting any tracer, verify all of these on the Pixel:

- Can the app create and trace its own child process?
- Does the app receive a seccomp `SIGSYS` trap on relevant ptrace/syscalls, and can the tracer safely emulate the required behavior?
- Can the host launch the tracer from an Android-executable location?
- Can the tracer execute guest binaries from app-private rootfs storage despite W^X, using a verified loader path where needed?
- Can a minimal ARM64 guest program and dynamic linker complete before adding Box64 or Wine?

The scoped ptrace probe now reports a normal errno separately from a child-local `SIGSYS` observation. It deliberately does not try to disable or bypass Android security policy.

Reference implementation under evaluation: [zproot Android compatibility](https://github.com/zproot/zproot/blob/1bec256b6a0f161139a5f62ae98181d9f66154c4/docs/android/compatibility.md), [PT_INTERP loader design](https://github.com/zproot/zproot/blob/1bec256b6a0f161139a5f62ae98181d9f66154c4/docs/architecture/loader.md), and [SIGSYS handler](https://github.com/zproot/zproot/blob/1bec256b6a0f161139a5f62ae98181d9f66154c4/src/seccomp/sigsys.zig).


## First on-device tracer smoke test

The development APK now builds the pinned zproot source revision `1bec256b6a0f161139a5f62ae98181d9f66154c4` with Zig 0.16.0 for `aarch64-linux-android`, then packages the tracer and PT_INTERP loader in `jniLibs/arm64-v8a`. The zproot MIT license is copied into the APK assets. Native libraries are extracted so the tracer can be launched from Android's `nativeLibraryDir` as the upstream Android packaging design expects.

The Runtime screen's **Run Linux runtime tests** action runs four bounded stages:

1. Launch the Android-native tracer against `/system/bin/true`.
2. Run a static ARM64 Linux guest through app-private rootfs absolute-path rewriting.
3. Run a pre-patched dynamic ELF through the packaged zproot loader and verify that a freestanding interpreter transfers control to the guest's own entry point.
4. Run a real dynamically linked ARM64 musl C guest through the musl interpreter and shared `libc.so`, checking allocation, string, and stdio calls.

The app captures bounded output, enforces a 30-second timeout per process, checks exit codes and stage-specific markers, and allows the report to be shared. A full PASS is evidence for these exact ARM64 Linux stages under the app process; it is not evidence of glibc, Box64, Wine, or Windows EXE compatibility.

The separate native ptrace diagnostic isolates ptrace requests in a tracer child process and observes `SIGSYS`; it avoids issuing ptrace requests from the app's UI process. Both tests are diagnostic gates and neither disables Android security policy.

## Component evaluation

| Component | Role | Current decision |
|---|---|---|
| PRoot | Unprivileged Linux root filesystem view | Required; build/pin a compatible ARM64 binary |
| ARM64 glibc rootfs | Linux userspace for runtime components | Required; create a minimal, reproducible rootfs |
| Box64 | x86-64 Linux/Wine translation on ARM64 | Required; build and test against chosen rootfs |
| Wine x86-64 | Windows API compatibility | Required; pin a reproducible Linux build |
| Box32 / Box86 / WoW64 | 32-bit Windows compatibility | Out of first milestone; evaluate after x64 launch |
| WineD3D / DXVK | Direct3D translation | Not selected until PowerVR tests pass |
| VKD3D-Proton | Direct3D 12 translation | Later |
| Audio bridge | Runtime audio to Android output | Later |
| Display/input bridge | Windows desktop and Android touch/gamepad input | First-class integration work after process launch |

## Upstream references

- Winlator architecture and requirements: https://github.com/winebox64/winlator
- Winlator WB64 / PRoot + glibc variant: https://github.com/winebox64/winlator-wb64
- Box64 project and Linux userspace scope: https://github.com/ptitSeb/box64
- Box64 Wine guide: https://github.com/ptitSeb/box64/blob/main/docs/WINE.md
- Box64 Android/Wine ABI clarification: https://github.com/ptitSeb/box64/issues/2018
- PRoot: https://github.com/proot-me/proot
- Wine: https://gitlab.winehq.org/wine/wine
- DXVK: https://github.com/doitsujin/dxvk
- VKD3D-Proton: https://github.com/HansKristian-Work/vkd3d-proton

The Winlator WB64 repository's current source snapshot is useful as a design reference, but its public README and component layout are not a pinned, reproducible PocketWindows runtime distribution. Do not bundle its APK, prebuilt rootfs, Wine binaries, or GPU components as an opaque black box.

## Required implementation gates

1. Pin source URLs, immutable commits/tags, licenses, and build flags for PRoot, Box64, and Wine.
2. Build reproducible ARM64 host artifacts and an explicit rootfs manifest.
3. Verify dynamic linker, libc, syscall, executable permissions, and PRoot behavior inside app-private storage.
4. Run Box64's own Linux x86-64 test binary inside the rootfs.
5. Run wine --version inside the same rootfs.
6. Launch the repository's minimal x86-64 Windows GUI and console smoke tests; capture process exit code and logs.
7. Verify Android surface/window presentation and input routing.
8. Only then test WineD3D and DXVK separately on the PowerVR device.

Do not assume root access, app access to /dev/kvm, or Android Virtualization Framework privileges. Do not bundle proprietary game files, Windows system files, or unlicensed redistributables.

## Pixel 10 Pro XL target profile (app 0.2.54)

The current device report is recorded in `docs/DEVICE_PROFILE_PIXEL_10_PRO_XL.md`. Treat these as measured target facts, not generic assumptions:

- Android 17 / API 37; only `arm64-v8a` is supported.
- Tensor G5; 8 CPU cores; 64-bit AArch64 process.
- 16 GB physical RAM; this sample reported approximately 6.0 GiB available. Runtime allocations must remain adaptive and must not reserve all reported free memory.
- Approximately 152.6 GiB available internal storage in this sample. Rootfs installation should still check app-private quota and reserve space for updates.
- PowerVR D-Series DXT-48-1536 MC1, Vulkan 1.4.344, vendor ID `0x1010`, device ID `0x71061212`.
- One graphics/compute/transfer queue family with two queues.
- Vulkan surface/swapchain/presentation has passed on-device.
- Optimal-tiling BC1 sampling is supported, but BC1 color-attachment and blit-destination support are not; the queried `BC` core feature is false. Do not equate this with universal BC texture support.
- Android reports low-latency/pro audio features and OpenGL ES 3.2. These are capabilities, not proof of a working Wine audio or GL bridge.
- `/dev/kvm` exists but is neither readable nor writable by the app. AVF is advertised, but VM launchability remains unestablished.

### Runtime implications

1. Ship ARM64-only host components for the first target; do not bundle x86 Android host binaries.
2. Detect and log runtime CPU features at launch, but select Box64 builds by tested compatibility, not by assuming every advertised ARM extension is usable.
3. Keep rootfs and runtime downloads resumable, integrity-checked, versioned, and replaceable without deleting the user's imported Windows files.
4. Start with a modest memory budget and expose real measured process/RSS usage. Do not present the Vulkan heap size as available app RAM.
5. Make the first guest display path CPU/2D-oriented. Validate PowerVR Vulkan guest rendering independently before enabling DXVK/VKD3D or promising 3D acceleration.
6. Add a graphics capability probe for exact Vulkan extensions, image formats, external-memory/semaphore support, and memory-budget support before selecting any translation backend.
7. Keep VM/KVM/AVF out of the execution plan unless a separately verified, app-accessible API is demonstrated.


## Implemented: first static Linux guest rootfs gate

The Runtime screen now runs five stages using the packaged Android ARM64 zproot tracer:

1. The host tracer check against `/system/bin/true`.
2. A static AArch64 Linux guest that opens `/etc/pocketwindows-rootfs-marker` through absolute-path rewriting.
3. A pre-patched dynamic ELF with a freestanding `ET_DYN` interpreter. The interpreter scans the initial stack for `AT_ENTRY` and branches to the guest's own entry point. This isolates kernel PT_INTERP resolution and zproot interpreter mapping from libc behavior.
4. A dynamically linked C guest built against a pinned musl source revision. Its real `ld-musl-aarch64.so.1` and `libc.so` are staged as regular files in the app-private rootfs; the app runs the pre-patched guest through zproot and requires the `MUSL_DYNAMIC_LIBC_PASS` marker plus a clean child exit.
5. A dynamically linked AArch64 guest built against the cross-toolchain glibc sysroot. Its real `ld-linux-aarch64.so.1`, `libc.so.6`, and `libgcc_s.so.1` are staged in the rootfs. The guest also opens `/etc/pocketwindows-glibc-marker` when launched with `--check-rootfs-file`, proving that glibc's file APIs pass through zproot absolute-path rewriting.

The static guest still proves rootfs absolute-path translation separately. The Stage 3 interpreter stub deliberately does not perform relocations or load libraries. Stages 4 and 5 exercise real dynamic linkers and libc implementations; Stage 5 additionally checks an absolute guest-rootfs file open.

**Device verification:** the static Linux guest/rootfs test passed on two reported real-device runs on 2026-12-26. The guest printed `ROOTFS_PATH_TRANSLATION_PASS` and exited 0 after reading the marker through path rewriting. CI build success alone is not treated as runtime verification. This test is not a full chroot, does not validate dynamic glibc, and does not establish Box64/Wine compatibility.

### Remaining runtime gates

- Run the new static guest/rootfs test on the target Android device.
- Run the Stage 3 PT_INTERP handoff and Stages 4–5 musl/glibc dynamic-linker tests on the target Android device or ARM64 Android emulator.
- Build and validate Box64 against the glibc runtime, then integrate Wine and its x86-64 guest libraries.
- Build/test ARM64 Linux Box64 against that rootfs.
- Build/test Wine and run the repository's x86-64 Windows console and GUI fixtures.
- Add process lifecycle, storage recovery, and output/input integration tests before broader compatibility claims.


## PT_INTERP implementation audit (2026-12-26)

The pinned zproot source revision `1bec256b6a0f161139a5f62ae98181d9f66154c4` was inspected directly, including its CLI parser, execve interception, interpreter patcher, loader entry point, and Android compatibility notes.

### Verified source behavior

- For a dynamic guest executable, zproot locates its `PT_INTERP` segment.
- With `--loader` and no `--patched`, it copies the guest executable to a sibling `.zproot` file, patches the interpreter string to the supplied loader path, and rewrites the child's environment with `ZPROOT_REAL_INTERP=<rootfs><original PT_INTERP>`.
- The freestanding loader expects an ARM64 `ET_DYN` interpreter, maps its `PT_LOAD` segments, applies page permissions, updates `AT_BASE`, and transfers control to the interpreter entry point.
- With `--patched`, zproot executes the supplied pre-patched guest path instead of generating a sibling patched file. It still uses `--loader` to supply the loader path for the environment/exec path.
- The upstream documentation explicitly identifies app-writable executable files as an Android W^X concern and describes pre-patched binaries as a way to avoid runtime writes.

### Android integration blocker

The current PocketWindows rootfs is app-private writable storage, while the packaged tracer and loader are extracted into `nativeLibraryDir`. The normal zproot patch flow creates the `.zproot` sibling beside the guest executable; when that guest is in the writable rootfs, we must not assume Android will allow the kernel to execute it. Conversely, a pre-patched guest needs a valid PT_INTERP path to the installed loader. The concrete `nativeLibraryDir` contains installation-specific path components, so a build-time hard-coded absolute path is not a valid general solution.

The static Stage 2 fixture avoids this issue by running from `nativeLibraryDir`. Stages 3 and 4 use pre-patched guest copies in `nativeLibraryDir` and a runtime-resolved `/proc/self/cwd/libzproot_loader.so` interpreter path; Android acceptance is still a device/emulator gate.

### Decision / next work

The executable-placement and loader-path experiment is now implemented as Stages 3 and 4. Both use a pre-patched guest stored under `nativeLibraryDir`; the PT_INTERP path resolves the packaged loader through `/proc/self/cwd` at runtime rather than hard-coding an installation-specific directory. This is a testable strategy, not yet proof that Android's kernel/SELinux policy accepts the path.

Stage 3 is only interpreter mapping/control-transfer validation. Stage 4 adds a genuine musl loader and shared libc to validate dynamic linking and libc startup. A glibc rootfs, Box64, Wine, and Windows EXE execution remain later gates.

## Dynamic PT_INTERP guest-entry handoff experiment (CI-verified, Android pending)

The third Runtime-screen stage now exercises a complete freestanding interpreter-to-guest handoff rather than stopping at interpreter entry:

- CI builds a position-independent AArch64 guest ELF with a real PT_INTERP entry naming '/lib/ld-pw-interp-test.so'. Its own entry point writes 'DYNAMIC_GUEST_ENTRY_PASS' and exits with status 0.
- A separate freestanding AArch64 ET_DYN interpreter stub is built without libc and without its own PT_INTERP. It writes 'PT_INTERP_INTERPRETER_ENTRY_PASS', scans the original Linux initial stack for AT_ENTRY, and branches to that address.
- The patcher creates a separate guest copy whose PT_INTERP names '/proc/self/cwd/libzproot_loader.so'. The patched copy is packaged under jniLibs in nativeLibraryDir; the original guest and freestanding interpreter are staged as rootfs data.
- zproot's --patched path redirects the execve to the packaged copy and sets ZPROOT_REAL_INTERP to the original interpreter path under the rootfs. Its Android loader maps the freestanding ET_DYN interpreter, updates AT_BASE, and transfers to the interpreter entry point.
- The test succeeds only if both interpreter and guest markers appear and zproot reports child exit 0.

The candidate workflow now builds and inspects both ARM64 ELF fixtures, checks that the guest has the intended PT_INTERP, checks that the interpreter is ET_DYN and has no PT_INTERP of its own, runs the patcher regression tests, and verifies the patched interpreter path.

**Scope:** a Stage 3 PASS will prove Android kernel resolution of the packaged loader path, zproot mapping of an app-private freestanding interpreter, and transfer from that interpreter to the original dynamic guest entry point. It still does not prove libc initialization, dynamic symbol relocation, shared-library loading, glibc/musl compatibility, Box64, Wine, or Windows EXE execution. The guest intentionally uses direct Linux syscalls and needs no libc.

**Verification status:** CI built the ARM64 tracer/loader, QEMU-executed the freestanding PT_INTERP handoff, built the pinned musl 1.2.5 runtime, and QEMU-executed the dynamically linked musl C guest. Android/ARM64 Android emulator execution remains pending. The glibc dynamic guest and rootfs-path probe are the next candidate gate before Box64.

## Real musl dynamic-linker and libc smoke stage

The pinned musl source mirror is `ifduyue/musl` at commit `0784374d561435f7c787a555aeab8ede699ed298` (musl 1.2.5). CI builds it for AArch64 with the GNU AArch64 cross compiler, stages the musl headers/CRT/shared library, and materializes `ld-musl-aarch64.so.1` as a regular rootfs file. This is important because zproot is not a chroot: an absolute symlink such as `/lib/ld-musl-aarch64.so.1 -> /lib/libc.so` would otherwise resolve against the Android host root.

The C smoke guest is linked with musl's own `Scrt1.o`, `crti.o`, `crtn.o`, and shared `libc.so`. It calls `malloc`, `memcpy`, `strlen`, `strcmp`, and `puts`, then emits `MUSL_DYNAMIC_LIBC_PASS`. Its original PT_INTERP names `/lib/ld-musl-aarch64.so.1`; a separate copy is patched to use the packaged zproot loader through `/proc/self/cwd/libzproot_loader.so` and stored in `nativeLibraryDir`.

This is a musl runtime probe only. It is not a glibc rootfs and does not imply Box64, Wine, or Windows compatibility. The next Android-side test must confirm that zproot can map the real musl loader, that musl can resolve `libc.so` inside the app-private rootfs, and that the C guest exits cleanly.

## glibc dynamic runtime smoke stage

The next candidate stage uses the AArch64 glibc runtime shipped with the pinned Ubuntu cross-toolchain. CI stages the real `ld-linux-aarch64.so.1`, `libc.so.6`, and `libgcc_s.so.1` as regular files under the guest rootfs, then builds a small AArch64 PIE with the matching cross compiler. QEMU user mode must execute it and observe `GLIBC_DYNAMIC_LIBC_PASS` before the fixture is accepted.

The Android app receives the same loader, shared libraries, and guest as assets. A separate pre-patched guest copy in `nativeLibraryDir` points PT_INTERP at the zproot loader through `/proc/self/cwd/libzproot_loader.so`. The app launches it with `--check-rootfs-file`; the guest opens `/etc/pocketwindows-glibc-marker` and emits `GLIBC_ROOTFS_PATH_PASS`. This tests glibc startup and absolute rootfs path rewriting together.

This is a minimal glibc test root, not a complete Debian userspace. It is intended to establish the ARM64 glibc host runtime required by a normal Linux Box64 build. Box64 and Wine remain unintegrated; a successful Stage 5 is not Windows execution.
