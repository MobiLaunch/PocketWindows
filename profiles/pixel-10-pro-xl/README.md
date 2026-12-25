# Google Pixel 10 Pro XL profile

**Target:** Google Pixel 10 Pro XL (device codename: mustang).
**Status:** initial hardware report received; runtime compatibility remains unvalidated.

## Observed device report

| Property | Observed |
|---|---|
| Android | 17 / API 37 |
| ABI | arm64-v8a |
| CPU cores | 8 |
| RAM | 16 GB |
| GPU | PowerVR D-Series DXT-48-1536 MC1 |
| OpenGL ES | 3.2 |
| Vulkan | 1.4.344 |
| Vulkan vendor/device IDs | 0x1010 / 0x71061212 |
| Reported local heap | 15,552 MiB (driver-reported heap, not dedicated VRAM) |

The GPU is Imagination PowerVR, not Qualcomm Adreno or ARM Mali. Do not select Turnip or a Mali-specific driver based on assumptions.

## Probe coverage in 0.2.38

The Vulkan probe records instance extension availability, Android surface extension availability, physical-device properties, API and driver version, base feature flags, queue-family capabilities, memory heap/type counts, common color/depth/compressed-format support, and selected device extensions.

The report explicitly marks Android surface presentation and memory-budget querying as not tested. Instance creation and physical-device enumeration do not prove that an app can create a surface, present frames, or run a graphics translation layer.

The runtime probe records process bitness, ABI, OS architecture, SoC model, Android virtualization-framework feature advertisement, /dev/kvm visibility/access, and readable CPU feature tokens. These are discovery signals only; they do not prove VM launch authorization or emulator compatibility.

## Validation matrix

| Test | Status |
|---|---|
| ARM64 ABI reported | Passed by user report |
| Vulkan instance and physical device | Passed by user report |
| Queue-family capabilities | Added in 0.2.38; awaiting device run |
| Common format support | Added in 0.2.38; awaiting device run |
| Android surface creation and present | Not implemented |
| Vulkan memory budget | Not implemented |
| VM/KVM launch permission | Unknown |
| x86-64 Windows executable | Not integrated |
| Direct3D translation | Not integrated |

## Next gates

1. Run the expanded report on the Pixel 10 Pro XL.
2. Implement a native Android surface test and present a known-clear frame.
3. Add a Vulkan logical-device test for memory budget and required features.
4. Decide whether a non-root ARM64 Linux userspace + Wine + Box64 path is viable.
5. Only then integrate graphics translation and Windows application launch.

For sustained tests, record battery level, ambient conditions, refresh rate, resolution, and thermal status. A short benchmark is not sufficient to validate a gaming profile.