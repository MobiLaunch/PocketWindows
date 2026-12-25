# Runtime integration workspace

The Android application now has a real imported-file library and a verified Vulkan surface/presentation path on the Pixel 10 Pro XL development device. No Windows runtime binaries are included yet, and imported EXE/MSI files are not executable from the app.

## Candidate stack to investigate

| Component | Purpose | Selection status |
|---|---|---|
| Wine | Windows API compatibility | Candidate; exact Android build TBD |
| Box64 | x86-64 instruction translation | Candidate; Android build/runtime pairing TBD |
| Box86 / Box32 / WoW64 | 32-bit compatibility path | Evaluate only against chosen Wine build |
| DXVK | Direct3D 9/10/11 to Vulkan | Requires renderer validation on PowerVR |
| VKD3D-Proton | Direct3D 12 to Vulkan | Later; not part of first milestone |
| Root filesystem / libc | Runtime userspace | TBD; must match binaries |
| Display bridge | Present runtime windows on Android | TBD |
| Audio bridge | Runtime audio to Android output | TBD |

## Upstream references

- Winlator: https://github.com/brunodev85/winlator
- Box64: https://github.com/ptitSeb/box64
- Box64 Wine guidance: https://github.com/ptitSeb/box64/blob/main/docs/WINE.md
- DXVK: https://github.com/doitsujin/dxvk
- Wine: https://gitlab.winehq.org/wine/wine

Winlator is a useful reference implementation, not proof of Pixel compatibility. The Pixel 10 Pro XL development device reports an Imagination PowerVR D-Series DXT-48-1536 GPU. Its successful Vulkan surface/present test proves basic Android Vulkan presentation, not DXVK or Direct3D compatibility.

## Required selection gates

1. Pin upstream repository URL, commit/tag, and license for every component.
2. Confirm ABI and libc/userspace compatibility.
3. Build reproducible Android-compatible artifacts.
4. Validate required Vulkan extensions, formats, memory budget, and sustained behavior on the target phone.
5. Launch the repository's minimal x86-64 Windows smoke-test executable.
6. Run a small Direct3D test and capture logs.
7. Only then package the runtime into PocketWindows.

Do not assume root access, app access to `/dev/kvm`, or Android Virtualization Framework privileges. Do not bundle proprietary game files, Windows system files, or unlicensed redistributables.
