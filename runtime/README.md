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