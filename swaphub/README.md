# Logic Nest — Android Apps

This repository contains exactly three standalone Android apps:

- **Camera** — full-screen camera preview, photo/video capture, front/rear switching, flash, timer, tap-to-focus, pinch-to-zoom with a temporary zoom readout, filters, exposure adjustment, grid, burst capture, and in-app photo review.
- **Calculator** — standard and scientific calculations, graphing workspace, multiple equations, percentage tools, unit conversion, calculation history, and expression editing.
- **Notes** — local autosaving notes, search, pinning, checklists, templates, text sizing, import helpers, meeting audio recording, backup and restore.

Only these three modules are included in Gradle settings and CI builds. All retired app module source code has been removed from this repository.

## Build

Requires JDK 17 and Android SDK platform 35:

    gradle :camera:assembleDebug :calculator:assembleDebug :notes:assembleDebug

GitHub Actions publishes exactly Camera.apk, Calculator.apk and Notes.apk as the **Logic-Nest-Three-Apps** artifact and release assets.

## Android limitations

Camera features vary by device. Pinch zoom uses CameraX hardware zoom and a bounded digital crop fallback. Portrait, Night and Document are capture presets rather than guaranteed computational effects. Scanned image-only PDF OCR and reliable transcription of arbitrary imported audio/video depend on Android/device services and are not guaranteed.

These are debug-signed test builds. Production distribution requires a securely stored signing key and device testing.
