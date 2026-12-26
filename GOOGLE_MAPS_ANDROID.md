# Google Maps SDK for Android

The Android client uses the official Google Maps SDK for Android in the explorer map, itinerary editor, and product detail. Place search and routing still use the existing GreenSteps backend; no backend API key is shipped in the APK. Esri remains explicitly labeled as a fallback if the Android SDK is not configured, Play services are unavailable, or tiles fail to load.

## Configure a development or release build

1. In the existing Google Cloud project, enable **Maps SDK for Android**. Check usage and billing settings in the Google Cloud Console before making any changes.
2. Create/use an Android-specific API key. Restrict it to Maps SDK for Android and to package `com.greensteps.mobile` with the SHA-1 certificate fingerprint of the actual signing certificate used for the build. Add debug/release fingerprints as appropriate. Do not use the JavaScript/browser key or the backend server-side key.
3. Set `MAPS_ANDROID_API_KEY` in the ignored root `local.properties` file, or set `GREENSTEPS_ANDROID_MAPS_KEY` in the build environment. Keep the value private and out of source control. Gradle passes it to `com.google.android.geo.API_KEY` in the Android manifest.
4. Build and install on an Android device/emulator with Google Play services. Open the map and verify Google tiles/attribution, search markers and a route. If an authorization error appears in logcat, check API restrictions, signing SHA-1, project and API enablement; never share the raw key in logs.

Use `gradlew signingReport` to find signing fingerprints, or `apksigner verify --print-certs app/build/outputs/apk/debug/app-debug.apk` for the actual APK. The key is a client credential in the APK, so restrictions are essential; keeping source private alone is not sufficient.

Official documentation: https://developers.google.com/maps/documentation/android-sdk/get-api-key and https://developers.google.com/maps/documentation/android-sdk/config