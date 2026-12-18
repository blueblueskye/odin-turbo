# Development

## Build

You need JDK 21 and the Android SDK. Then:

```
./gradlew assembleDebug
```

On Windows, `scripts\setup-sdk.ps1` installs the SDK packages this project uses and
`scripts\check-tools.ps1` checks the result.

## Scripts (Windows PowerShell)

| Script | What it does |
|---|---|
| `deploy.ps1` | Connect, build, install, grant overlay and accessibility, start Shizuku, launch. `-NoBuild` reinstalls the last build. |
| `connect.ps1` | Finds an Odin 3: USB first, then the last Wi-Fi address, then mDNS. |
| `start-shizuku.ps1` | Starts Shizuku over adb. `-Force` restarts it. |
| `create-keystore.ps1` | One-time: creates the release signing key outside the repo. |
| `build-release.ps1` | Builds the signed APK and its SHA-256 into `dist\`. |

## How it works

| Part | What it does |
|---|---|
| `TurboAccessibilityService` | Catches M1 (`KEYCODE_BUTTON_Z`) and M2 (`KEYCODE_BUTTON_C`) from the "Odin Controller". Other keys pass through. Switches profiles by the app in front. |
| `InputService` (Shizuku, shell uid) | Writes input events to the controller's own `/dev/input/eventN`, so games see the real controller. Reads the same node to record macros. |
| `ShortcutWatcher` (same process) | Watches for the volume shortcut (default R1 + D-pad up / down) and the screenshot shortcut (default Select + R1). It only listens. The app takes the screenshot through the accessibility service. |
| `Engine`, `TurboRunner`, `MacroRunner` | Timing and playback. |
| `ui/` | Jetpack Compose. The navigation rail is on the right. |

Why not normal Android injection? Android 13+ gives injected events device id -1, and some emulators
ignore those. Writing to the controller's node avoids that.

Hardware details: [odin3-input.md](odin3-input.md).

## Release a version

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts` and update `CHANGELOG.md`.
2. Run `scripts\build-release.ps1`.
3. Install the APK on an Odin 3 and try it.
4. Create a GitHub release with the tag `v<versionName>` and attach both files from `dist\`.

Always sign with the same key, or existing users cannot update.
