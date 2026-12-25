# Pixel 10 Pro XL device validation

Device details were supplied by the PocketWindows runtime diagnostics and the on-device Vulkan presentation test.

## Device

- Model: Google Pixel 10 Pro XL
- SoC: Google Tensor G5
- GPU: Imagination PowerVR D-Series DXT-48-1536 MC1
- ABI: arm64-v8a
- Android: 17 / API 37
- Vulkan API reported by the driver: 1.4.344

## Vulkan Android surface smoke test

**Result: passed on the development device.**

Exact on-device result:

```text
Vulkan Android surface: created
Graphics + presentation queue: supported
Logical device: created
Swapchain: created (914 x 439, 6 images)
Image acquisition: passed
Queue presentation: passed
Frame clear: passed (transfer clear)
Format:37
```

The reported format value 37 corresponds to `VK_FORMAT_R8G8B8A8_UNORM`.

This verifies Android native-window surface creation, graphics/present queue support, logical-device creation, swapchain creation, image acquisition, a transfer clear, and queue presentation on this device.

## What this does not verify

- Wine or Box64 execution
- Windows EXE launch
- DXVK, VKD3D-Proton, or Direct3D rendering
- Vulkan memory-budget reporting
- Sustained rendering performance, thermals, or game compatibility

Keep these as separate gates. A passing Vulkan surface test must not be described as a working Windows graphics backend.
