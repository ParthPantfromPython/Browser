# Android Apps

This project builds three independent Android apps with separate APKs and dedicated launcher icons.

## Apps

- **Camera** — front/rear camera, flash, video recording with optional audio, zoom slider and presets, pinch zoom, tap-to-focus, exposure adjustment, grid overlay, timer, and five-shot burst mode. Portrait, Night and Document are quality presets, not guaranteed hardware effects.
- **Calculator** — standard and scientific modes, live expression preview, brackets, powers, trigonometry and inverse trigonometry, roots, logarithms, factorial, percentage, persistent memory, recent calculations and copy-answer action.
- **Notes** — local notes with autosave, search, pinning, colored note cards, checklist and bullet insertion, and sharing.

Each app is a separate APK and stores its own data locally on the device. Browser is not included in the build or release artifact.

## Build

Requires JDK 17 and Android SDK platform 35:

    gradle :camera:assembleDebug :calculator:assembleDebug :notes:assembleDebug

GitHub Actions builds and collects Camera.apk, Calculator.apk and Notes.apk into the Android-Apps artifact.

## Android limitations

Camera capabilities vary by device. Digital zoom cannot exceed the camera hardware's supported maximum. Portrait blur, computational night processing, document edge detection, panorama stitching and manual ISO/shutter-speed controls are not claimed by the current app.

These are debug-signed test builds, not production Play Store releases. Production distribution requires a securely stored signing key and device testing.
