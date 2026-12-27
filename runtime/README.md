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

The Runtime screen's **Run Android tracer smoke test** action launches:

```text
<application.nativeLibraryDir>/libzproot.so /system/bin/true
```

It captures bounded output, enforces a 20-second timeout, checks the tracer exit code and its child-success message, and allows the report to be shared. This tests the actual Android-native tracer executable and its basic ptrace loop under PocketWindows' targetSdk 36 app process. It does not use a Linux rootfs, the PT_INTERP loader, Box64, Wine, or a Windows EXE. A PASS is therefore a host-tracer milestone only.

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

The Runtime screen now runs two stages using the packaged Android ARM64 zproot tracer:

1. The previously device-verified host tracer check against `/system/bin/true`.
2. A static AArch64 Linux/musl guest fixture, built from `samples/rootfs_smoke.c` with the pinned Zig 0.16.0 toolchain. CI verifies its ELF machine and confirms it has no `PT_INTERP` segment. The APK packages this binary in `nativeLibraryDir` and includes a marker file that is staged into a tiny app-private rootfs fixture.

The guest, launched with a relative executable path and `nativeLibraryDir` as its working directory (so its host executable path is not prefixed into the guest root), opens `/etc/pocketwindows-rootfs-marker`. The test passes only when the guest prints `ROOTFS_PATH_TRANSLATION_PASS`, the tracer reports child exit 0, and the tracer process exits 0. This isolates absolute-path rewriting into the selected rootfs from dynamic-loader behavior.

**Device verification:** the static Linux guest/rootfs test passed on two reported real-device runs on 2026-12-26. The guest printed `ROOTFS_PATH_TRANSLATION_PASS` and exited 0 after reading the marker through path rewriting. CI build success alone is not treated as runtime verification. This test is not a full chroot, does not validate dynamic glibc, and does not establish Box64/Wine compatibility.

### Remaining runtime gates

- Run the new static guest/rootfs test on the target Android device.
- Run a dynamically linked ARM64 Linux guest and validate its PT_INTERP loader handoff.
- Validate a minimal glibc rootfs and its required shared libraries.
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

The static fixture avoids this issue by running from `nativeLibraryDir`, but it has no `PT_INTERP` and therefore does not exercise the loader.

### Decision / next work

Do not add a nominal PT_INTERP smoke test until the executable-placement and loader-path strategy is demonstrated on Android. The next implementation task is a small, explicit staging/launch experiment that preserves Android's executable-location requirements and supplies the runtime loader path without patching a read-only file or relying on a guessed install path. If this cannot be achieved using the current zproot interfaces, evaluate a narrowly scoped upstream change with tests before integrating it.

A future interpreter-handoff PASS must be labelled only as loader mapping/control-transfer validation. A separate dynamically linked musl test is still required for a real C runtime and shared-library resolution; glibc, Box64, Wine, and Windows EXE execution remain later gates.

## Isolated PT_INTERP loader-mapping experiment (new, not yet device-verified)

The Android build now prepares a third Runtime-screen stage to test the loader path without hard-coding the app installation directory:

- CI builds a minimal dynamic AArch64 ELF whose original PT_INTERP names '/lib/ld-musl-aarch64.so.1'.
- A build-time fixture patcher creates a separate pre-patched copy whose PT_INTERP names '/proc/self/cwd/libzproot_loader.so'.
- The pre-patched executable is packaged under jniLibs, so Android installs it in nativeLibraryDir, the approved executable location already used by the tracer and loader.
- The original ELF and a tiny freestanding AArch64 ET_DYN interpreter stub are staged as data in the app-private rootfs.
- The app starts zproot with --patched ./libpw_pt_interp_guest_patched.so --loader <nativeLibraryDir>/libzproot_loader.so and sets the working directory to nativeLibraryDir.
- The zproot loader reads the original PT_INTERP from the rootfs copy, maps the freestanding interpreter stub from the rootfs into anonymous memory, and transfers control to its entry point. The stub prints PT_INTERP_LOADER_ENTRY_PASS and exits.

The /proc/self/cwd interpreter path is a deliberate runtime-resolution experiment: it should resolve to the child process's current working directory, avoiding an installation-specific absolute path. Android acceptance is not assumed. The device test must prove that the kernel resolves this path and that the loader's anonymous mapping and executable permission transition are allowed under the app's actual SELinux/seccomp policy.

A Stage 3 PASS is limited to:
- kernel resolution of the packaged loader through /proc/self/cwd;
- zproot's loader mapping a freestanding ET_DYN interpreter from app-private storage;
- control reaching that interpreter's entry point and a clean child exit.

It does not prove that the guest executable's own entry point runs, nor does it prove musl/glibc, shared-library loading, Box64, Wine, or Windows EXE execution. A real dynamically linked libc test remains a separate gate. The current implementation is an experiment awaiting Android device/emulator execution; CI fixture construction and ELF checks are not runtime proof.
