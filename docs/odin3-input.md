# Odin 3 input — measured 2026-12-14

Device: AYN Odin3, Android 15 (SDK 35), build `Odin3_V1.0.0.187_20260616_193307_user`.
Odin Settings → M1/M2 mapping set to **Default** (options: Default, None, Mode, App switch,
Home, Select, Start, Back, A/B/X/Y, R1, Up/Down, Left, ...).

## Built-in controller

| Field | Value |
|---|---|
| Kernel device | `/dev/input/event8`, name `Odin Controller` |
| USB ids | vendor `0x2020`, product `0x0111` (bus 0x0003) |
| Key layout | `/system/usr/keylayout/Vendor_2020_Product_0111.kl` |
| Android deviceId | **13** at the time of measuring. *Not stable across reboots*: look it up at runtime |
| Descriptor | Stable across reboots on one unit; not assumed to match on other units, so the app uses the name |
| Sources | `0x01000511` = KEYBOARD \| GAMEPAD \| JOYSTICK |
| Key event source | `0x00000501` (KEYBOARD \| GAMEPAD) |

Note: "ODIN Station Virtual Mouse" (id 9) has the same vendor/product ids, so match on
descriptor or name, not on vendor/product.

## Buttons

Measured with `getevent -lt` (kernel) and the KeyTest app (`tools/keytest`, what Android delivers to an app).

| Button | Kernel (EV_KEY) | Scan code | Android keycode |
|---|---|---|---|
| **M1** (Default mapping) | `BTN_Z` | 309 (0x135) | **`KEYCODE_BUTTON_Z`** (101) |
| **M2** (Default mapping) | `BTN_C` | 306 (0x132) | **`KEYCODE_BUTTON_C`** (98) |
| A | `BTN_GAMEPAD` / BTN_SOUTH | 304 (0x130) | `KEYCODE_BUTTON_A` (96) |
| B | `BTN_EAST` | 305 (0x131) | `KEYCODE_BUTTON_B` (97) |
| X | `BTN_NORTH` | 307 (0x133) | `KEYCODE_BUTTON_X` (99) |
| Y | `BTN_WEST` | 308 (0x134) | `KEYCODE_BUTTON_Y` (100) |
| L1 / R1 | `BTN_TL` / `BTN_TR` | 310 / 311 | `KEYCODE_BUTTON_L1` / `R1` |
| L2 / R2 (digital) | `BTN_TL2` / `BTN_TR2` | 312 / 313 | `KEYCODE_BUTTON_L2` / `R2` (+ analog `ABS_BRAKE` / `ABS_GAS`) |
| L3 / R3 | `BTN_THUMBL` / `BTN_THUMBR` | 317 / 318 | `KEYCODE_BUTTON_THUMBL` / `THUMBR` |
| Select / Start / Home(Mode) | `BTN_SELECT` / `BTN_START` / `BTN_MODE` | 314 / 315 / 316 | `BUTTON_SELECT` / `BUTTON_START` / `BUTTON_MODE` |
| **D-pad** | **`ABS_HAT0X` / `ABS_HAT0Y`** (axes, not keys) | — | **MotionEvent `AXIS_HAT_X` / `AXIS_HAT_Y`** (source JOYSTICK `0x01000010`) |

The (B, X, Y, L1, R1 ...) rows come from the getevent capture and the key layout file;
M1, M2, A and the D-pad were pressed one by one on request and confirmed in KeyTest.

## Conclusions for the app

- **M1/M2 can stay on "Default"**: they send their own keys (`BUTTON_Z`, `BUTTON_C`) that no other
  physical button uses, so the accessibility key filter can catch and consume them by keycode +
  controller descriptor. No need to set them to "None" (which would likely suppress them).
- The kernel exposes `BTN_DPAD_*` keys, but this unit sends the D-pad **only as HAT axes**.
  Android only turns HAT into `KEYCODE_DPAD_*` key events as a *fallback inside the app* when the
  MotionEvent is not handled, so:
  - **Injecting D-pad:** inject `KEYCODE_DPAD_*` key events (most games / emulators accept these);
    if a game ignores them, inject a joystick MotionEvent with `AXIS_HAT_X/Y` instead.
  - **Recording macros:** an AccessibilityService key filter sees **key events only**, so it will
    **not** see D-pad presses. Options: read `/dev/input/event8` (`getevent`) from the Shizuku
    shell-uid service while recording, or skip D-pad in recording and add it by hand in the editor.
    To decide in Phase 5.
- Look up the controller's deviceId at runtime (`InputDevice.getDeviceIds()` → descriptor or name
  `Odin Controller`), because the id (13 now) can change after a reboot.
- AYN's own accessibility service is already enabled:
  `com.odin.gameassistant/com.ro.gameassistant.service.ForegroundAppMonitorV4Service`.
  Ours must be *added* to `enabled_accessibility_services` (colon-separated), not replace it.
- AYN packages present: `com.odin.mapping`, `com.odin.settings`, `com.odin.gameassistant`.
  Per-game mappings in AYN's tools might remap M1/M2 in some games; check if a game behaves oddly.

## Tools

- `tools/keytest/` — tiny no-Gradle test app (`build.ps1`) that logs every key and HAT event
  (`adb logcat -s KeyTest`). Package `dev.ray.keytest`, installed on the Odin.
