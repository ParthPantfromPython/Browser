# SwapHub Android ecosystem

Android-first app ecosystem with a replaceable app catalogue.

The project is built by GitHub Actions. Download the `swaphub-android-debug` APK artifact from the Actions run.

SwapHub Manager uses the SwapHub Supabase catalogue. Only the publishable key is included in the Android app. Catalogue tables have Row Level Security and public read-only policies.

A normal APK cannot silently remove protected system apps or force all Android default-app settings. Android must approve supported default-app changes and uninstall requests.
