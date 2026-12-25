# Runtime integration workspace

No Windows runtime binaries are currently included.

## Candidate stack to investigate

| Component | Purpose | Selection status |
|---|---|---|
| Wine | Windows API compatibility | Candidate; exact Android build TBD |
| Box64 | x86-64 instruction translation | Candidate; Android build/runtime pairing TBD |
| Box86 / Box32 / WoW64 | 32-bit compatibility path | Evaluate only against chosen Wine build |
| DXVK | Direct3D 9/10/11 to Vulkan | Requires working Vulkan device path |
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

Winlator is a useful reference implementation, not an automatic proof of Pixel compatibility. Its upstream release notes describe Vortek improvements and Mali support, but that does not establish support for the Pixel 10 Pro XL's PowerVR GPU.

## Required selection gates

1. Pin upstream repository URL, commit/tag, and license for every component.
2. Confirm ABI and libc/runtime compatibility.
3. Build or obtain reproducible Android-compatible artifacts.
4. Verify Vulkan device and required extensions on the target phone.
5. Run a minimal x86-64 Windows executable.
6. Run a small Direct3D test and capture logs.
7. Only then package the runtime into PocketWindows.

Do not bundle proprietary game files, Windows system files, or unlicensed redistributables.
