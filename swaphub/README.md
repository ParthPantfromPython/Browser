# SwapApps — Flagship Android replacements

This release intentionally focuses on three independent apps with finished everyday workflows instead of shipping a larger set of unfinished prototypes.

## Apps

- **Swap Notes** — multiple local notes, live search, pinned notes, colour-coded cards, auto-save, delete confirmation and private on-device storage.
- **Swap Calculator** — full keypad, live expression preview, decimal and percentage support, sign toggle, delete, safe expression parsing, recent calculations and copy-answer action.
- **Swap Browser** — custom start page, search/address field, quick access shortcuts, saved bookmarks, browser navigation, cache clearing and Android default-browser role request.

Each app is a separate APK and can be installed independently. User data is stored locally by the relevant app.

## Build

Requires JDK 17 and Android SDK platform 35:

    gradle :notes:assembleDebug :calculator:assembleDebug :browser:assembleDebug

GitHub Actions builds and collects these three APKs into the `swapapps-flagship-android` artifact.

## Android limitations

Android and the phone manufacturer control default-app roles and which factory apps may be disabled or uninstalled. A regular third-party APK cannot silently remove protected system apps. Install and test a replacement before changing or disabling an existing app.

These are debug-signed test builds, not production Play Store releases. Production distribution requires a securely stored signing key and device testing.
