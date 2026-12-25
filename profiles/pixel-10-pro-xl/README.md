# Google Pixel 10 Pro XL profile

**Status:** target profile; device-specific runtime validation not yet performed.

## Known platform facts

| Property | Expected value |
|---|---|
| SoC | Google Tensor G5 |
| CPU architecture | ARM64 |
| RAM | 16 GB |
| GPU family | Imagination Technologies PowerVR |
| GPU model reported by independent device tests | PowerVR D-Series DXT-48-1536 |
| Display | 2992 × 1344 |
| Android | Read from the actual test device |

The GPU model is important: it is neither Adreno nor Mali. Do not choose Turnip or a Mali-only driver path by assumption.

## Capture exact device facts

Connect the phone with USB debugging enabled and capture:

```sh
adb devices
adb shell getprop ro.product.model
adb shell getprop ro.build.version.release
adb shell getprop ro.build.version.sdk
adb shell getprop ro.product.cpu.abilist
adb shell getprop ro.hardware
adb shell getprop ro.soc.model
adb shell dumpsys SurfaceFlinger
```

For Vulkan, use a trusted Vulkan capability utility or add an in-app Vulkan probe. Record:
- physical device name and vendor ID/device ID;
- Vulkan API version;
- driver name and driver version;
- supported instance/device extensions;
- queue families;
- surface formats and present modes;
- required texture/compression formats;
- memory heaps and budgets where exposed.

Also record the OS build fingerprint and GPU driver version. Do not infer these from the model name.

## Validation matrix

| Test | Result | Evidence |
|---|---|---|
| ABI reports arm64-v8a | Pending | adb output |
| Vulkan instance creation | Pending | app probe log |
| Physical device enumerated | Pending | app probe log |
| Surface creation + present | Pending | app probe log |
| Required format support | Pending | app probe log |
| Sustained graphics load / thermal | Pending | timestamped test |
| Runtime starts without root | Pending | logcat + runtime log |
| x86-64 Windows test app | Pending | app + runtime logs |
| Direct3D 11 test | Pending | renderer log + screenshot |

## Test hygiene

Run graphics and game tests at a recorded battery level, ambient condition, display refresh rate, resolution, and thermal state. Capture both initial performance and a sustained run; a short benchmark is not sufficient to validate a gaming profile.
