# Pixel 10 Pro XL device profile

Source: user-provided PocketWindows device diagnostics, app version 0.2.54. Captured 2026-12-25. This is a development-device snapshot, not a claim about every Pixel 10 Pro XL.

## Android host

| Property | Reported value |
|---|---|
| Manufacturer / model | Google Pixel 10 Pro XL |
| Device / product / hardware / board | mustang / mustang_beta / mustang / mustang |
| SoC | Tensor G5 |
| Android | 17 (API 37) |
| Security patch | 2026-11-05 |
| Supported ABIs | arm64-v8a |
| Runtime process | 64-bit AArch64 |
| CPU cores | 8 |
| OpenGL ES | 3.2 |
| Display | 1080 × 2404 px at 390 dpi |
| Thermal status | 0 (normal in this snapshot) |

## Memory and storage snapshot

| Property | Bytes reported | Approximate |
|---|---:|---:|
| Total RAM | 16,307,740,672 | 15.19 GiB |
| Available RAM | 6,423,613,440 | 5.98 GiB |
| Total storage | 245,292,421,120 | 228.46 GiB |
| Available storage | 163,810,177,024 | 152.57 GiB |

Available RAM and storage vary over time. They are not guaranteed budgets. The Vulkan device-local heap report is a GPU-driver value and must not be added to system RAM.

## Vulkan / GPU

| Property | Reported value |
|---|---|
| GPU | PowerVR D-Series DXT-48-1536 MC1 |
| Vendor / device ID | 0x1010 / 0x71061212 |
| Device type | 1 |
| Vulkan API | 1.4.344 |
| Driver version | 7036548 |
| Reported device-local heap | 15,552 MiB |
| Memory heaps / types | 2 / 5 |
| Queue families | 1 |
| Queue family 0 | graphics, compute, transfer, sparse; count 2 |
| Device extensions | 166 |
| Core BC feature | false |

Selected reported device extensions include swapchain, timeline semaphore, buffer device address, synchronization2, dynamic rendering, descriptor indexing, robustness2, shader float controls, and 16-bit storage.

### Format support details

Optimal-tiling capabilities from the report:

| Format | Sampled | Color attachment | Depth/stencil | Blit source | Blit destination |
|---|---:|---:|---:|---:|---:|
| R8G8B8A8_UNORM | yes | yes | no | yes | yes |
| B8G8R8A8_UNORM | yes | yes | no | yes | yes |
| R16G16B16A16_SFLOAT | yes | yes | no | yes | yes |
| D32_SFLOAT | yes | no | yes | yes | yes |
| BC1_RGBA | yes | no | no | yes | no |
| ETC2_RGBA8 | yes | no | no | yes | no |
| ASTC_4x4 | yes | no | no | yes | no |

Do not infer support for a complete guest GPU API from these format rows. In particular, BC1 sampling being supported does not mean the core BC feature is enabled for every use.

### Native-window presentation validation

The device passed the following Vulkan surface test:

- Android surface created.
- Graphics + presentation queue supported.
- Logical device created.
- Swapchain created at 914 × 439 with 6 images.
- Image acquisition passed.
- Queue presentation passed.
- Transfer clear passed.
- Surface format reported as 37 (`VK_FORMAT_R8G8B8A8_UNORM`).

This validates a basic native Vulkan presentation path. It does not validate Wine, DXVK, VKD3D-Proton, guest GPU-driver translation, or a Windows desktop compositor.

## Virtualization and process access

| Check | Result |
|---|---|
| Android virtualization framework feature | Advertised |
| `/dev/kvm` node | Exists |
| App read access to KVM | No |
| App write access to KVM | No |
| VM launchability | Not established |

Do not treat the advertised AVF feature or existence of a KVM node as permission for an ordinary app to launch a VM.

## Runtime design decisions derived from this profile

1. First host target is ARM64 only.
2. First Windows guest target is x86-64 PE; Wine + Box64 in a private Linux/glibc userspace is the selected architecture to validate.
3. Keep runtime memory use adaptive; the sample available-RAM value is not a fixed budget.
4. Rootfs download and installation must be resumable, integrity-checked, and independently updateable from the user's imported files.
5. Start with CPU/2D display. PowerVR Direct3D translation remains unverified.
6. Probe Vulkan extensions, format capabilities, external memory/semaphore interop, and memory budget on the actual logical device before enabling a GPU translation backend.
7. Do not use KVM/AVF as a dependency without a separately verified accessible API.

## Privacy

This profile intentionally excludes serial numbers, account identifiers, precise location, and installed-app lists. The source report also contained a broad system-feature list; only capabilities relevant to runtime architecture are summarized here.
