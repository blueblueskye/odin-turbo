<p align="center">
  <img src="docs/logo.svg" width="128" alt="Odin Turbo logo">
</p>

<h1 align="center">Odin Turbo</h1>

<p align="center">
  Turbo and macros for the <b>M1</b> and <b>M2</b> back buttons of the AYN Odin 3. No root.
</p>

<p align="center">
  <img src="docs/images/home.png" width="720" alt="Home screen: M1 set to turbo, M2 set to a macro">
</p>

## Features

- **Turbo:** repeats any button 5 to 30 times per second, while held or switched on with a tap.
- **Macros:** record them from the controller or build them by hand, with exact timing. Buttons, D-pad and sticks.
- **Profiles:** different settings per game, switched automatically.
- **Volume shortcut:** hold **R1**, then D-pad up or down. You can choose other buttons in Settings.
- **Screenshot shortcut:** hold **Select**, then press **R1**. Turn it on in Settings; you can choose other buttons there too.
- **Works with the gamepad:** you don't need the touch screen to use the app.

| Macro editor | Turbo setup |
|---|---|
| ![Macro editor](docs/images/macro.png) | ![Turbo setup](docs/images/turbo.png) |

## Requirements

- **AYN Odin 3.** Developed and tested on one unit with Android 15. Other devices are not supported, because
  the app looks for the Odin 3's own controller.
- **[Shizuku](https://github.com/RikkaApps/Shizuku/releases)**, which lets the app send button presses without root.

## Install

**1. Start Shizuku**

1. Install Shizuku from its [official releases](https://github.com/RikkaApps/Shizuku/releases).
2. Turn on Developer options: in Android Settings, open *About* and tap *Build number* seven times.
3. Connect to Wi-Fi, then turn on **Wireless debugging** in Developer options.
4. In Shizuku, choose **Pairing** and enter the 6-digit code that Android shows. You only do this once.
5. Tap **Start**.

**2. Install Odin Turbo**

1. Download the APK from this repository's **Releases** page and open it.
2. In Odin Settings, leave the M1 and M2 mapping on **Default**.
3. Open Odin Turbo. A red bar shows what is still missing, with a button to fix it:
   allow Shizuku, turn on the accessibility service, allow the overlay.

When the chip at the top says **Shizuku connected**, you are ready.

> **After every reboot**, open Shizuku and tap **Start** again. Android stops it when the device turns off.

## Use

On Home, choose **turbo** or **macro** for M1 and M2. For a separate setup per game, tap **+ Game profile**.

In a macro, each action is one of these:

| Action | What it does |
|---|---|
| **Down** | Presses a button and keeps it down |
| **Up** | Lets it go |
| **Tap** | Presses it, holds it for a set time, lets it go |

Example: hold right, flick the right stick, let go of right → `→ Down`, `R→ Tap`, `→ Up`.

| Gamepad | In the app |
|---|---|
| D-pad / left stick | Move |
| A / B | Select / back |
| M1 or M2 | Stop recording |
| Hold B | Leave the Test screen |

## Troubleshooting

| Problem | Try this |
|---|---|
| M1/M2 do nothing | Check that Home says *Shizuku connected* and that *Service* is on. |
| Nothing works after a reboot | Open Shizuku and tap **Start**. |
| M1/M2 still act as another button | Set them to **Default** in Odin Settings. |
| Android says the accessibility setting is restricted | *App info* of Odin Turbo → **⋮** → *Allow restricted settings*, then try again. |
| It works in the app but not in one game | Keep *Send as the real controller* on in Settings, and check which controller the emulator uses. |
| The volume or screenshot shortcut gets in the way | Choose other buttons or turn it off in Settings. The game still receives the buttons you press. |

The **Test** screen shows every button press that arrives, which helps to find the cause.

## Permissions and privacy

| Access | Why |
|---|---|
| Accessibility service | To catch M1/M2 and see which app is in front. It cannot read screen content. |
| Shizuku | To send button presses and read the controller. |
| Display over other apps | For the small turbo and macro notes on screen. |

The app has **no internet permission**. It collects nothing, and your settings stay on the device.

## Before you use it online

Some online games forbid turbo and macros and may ban accounts. Check the rules of your game.

## Build and contribute

See [docs/development.md](docs/development.md). Bug reports and pull requests are welcome. Please say which
firmware you use.

## License

[MIT](LICENSE). The bundled fonts, Inter and Space Grotesk, use the [SIL Open Font License](docs/licenses).

Not affiliated with or endorsed by AYN.
