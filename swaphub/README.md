# Standalone Android replacement apps

This build produces separate apps you can install and use instead of common preinstalled phone apps. It does not include an app manager or app marketplace.

APK bundle:
- Swap Browser — web browsing, address/search bar, navigation and Android browser-role request.
- Swap Gallery — local photo gallery.
- Swap Music — local audio library and player.
- Swap Notes — notes saved privately on this device.
- Swap Calculator — everyday arithmetic.
- Swap Files — open and revisit files using Android's secure file picker.
- Swap Calendar — personal local event list with a shortcut to add an event to the phone calendar.
- Swap Clock — clock, stopwatch, countdown timer and alarm shortcut.
- Swap Camera — camera preview and photo capture.

## Build

JDK 17 and Android SDK platform 35 are required. From this directory:

    gradle :browser:assembleDebug :gallery:assembleDebug :music:assembleDebug :notes:assembleDebug :calculator:assembleDebug :files:assembleDebug :calendar:assembleDebug :clock:assembleDebug :camera:assembleDebug

APKs are emitted in each module's build/outputs/apk/debug directory. GitHub Actions collects them into one downloadable artifact.

## Android limitations

These are normal third-party APKs. Android may let you choose Swap Browser as the default browser and choose other apps through supported "Open with" or default-app settings. Android and your phone manufacturer control which categories can have defaults.

A regular APK cannot silently uninstall protected factory apps. You can uninstall or disable an old preinstalled app only when Android exposes that option in your phone's App info screen. Do not remove a stock app until the replacement has been installed and tested.

These are debug-signed test builds, not production Play Store releases. For production releases, create and securely store a dedicated signing key.

All app data is local unless an app explicitly opens another Android app or service. No SwapHub catalogue account is required.
