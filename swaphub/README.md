# Android Apps

This release contains three independent Android apps with simple names and dedicated launcher icons.

## Apps

- **Camera** — live CameraX preview, rear/front camera switching, flash control, shutter feedback and photo saving to Pictures/Camera in the system gallery.
- **Calculator** — full keypad, live expression preview, decimal and percentage support, sign toggle, delete, safe expression parsing, recent calculations and copy-answer action.
- **Browser** — custom start page, search/address field, quick access shortcuts, saved bookmarks, browser navigation, cache clearing and Android default-browser role request.

Each app is a separate APK and can be installed independently. User data is stored locally by the relevant app.

## Build

Requires JDK 17 and Android SDK platform 35:

    gradle :camera:assembleDebug :calculator:assembleDebug :browser:assembleDebug

GitHub Actions builds and collects these three APKs into the `Android-Apps` artifact.

## Android limitations

Android and the phone manufacturer control default-app roles and which factory apps may be disabled or uninstalled. A regular third-party APK cannot silently remove protected system apps. Install and test a replacement before changing or disabling an existing app.

These are debug-signed test builds, not production Play Store releases. Production distribution requires a securely stored signing key and device testing.
