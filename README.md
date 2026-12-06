# Sniper AutoFarm

Android companion prototype for Roblox gameplay on Android.

## Current prototype

- Kotlin Android application (minimum Android 8.0 / API 26).
- Accessibility service declaration with gesture capability.
- Initial status screen and shortcut to Android Accessibility settings.
- GitHub Actions workflow that builds a debug APK on pushes to `main`.

This first milestone is infrastructure only. It does **not** yet detect animals, aim, shoot, collect rewards, or run an unattended farming loop. Those features need in-game testing and explicit, user-controlled configuration.

## Build

Open the repository's **Actions** tab and select the latest **Android APK** workflow run. When the run completes, download the `Sniper-AutoFarm-debug` artifact.

## Device

Designed to be tested on Android phones, including the Samsung Galaxy S23 Ultra.

## Privacy and control

The app does not inject code into Roblox or access Roblox account credentials. Accessibility gestures, when implemented, will be user-triggered and controllable from the app.


## x2/x3 booster scan (prototype 0.4.0)

The app can request Android MediaProjection consent and use on-device ML Kit OCR to detect visible `x2` and `x3` labels. It taps the center of the matching label through the enabled Accessibility service. Exact `x50` labels are intentionally excluded. Screen capture runs only after the user explicitly approves Android's screen-sharing prompt. Detection depends on readable on-screen multiplier text and has not yet been validated against live gameplay screenshots.

The periodic training setting remains a timed tap at a manually configured coordinate. Automatic walking into the training zone is not yet implemented; the training-zone location and movement route need calibration in-game.
