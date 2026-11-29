# Obamify for Android

This is an Android WebView shell around the repository's original Rust/WebAssembly application.

- The Rust/WebAssembly image-processing engine and shaders are built with Trunk.
- The Android app starts with an empty screen and asks the user to upload a photo; no built-in preset gallery is loaded or displayed.
- The compiled web files are bundled inside the APK; the app works without an internet connection.
- Hardware-accelerated Android WebView/WebGL is enabled.
- Image selection is connected to Android's document picker.
- GIF saving writes to `Downloads/Obamify`; sharing opens Android's share sheet.
- The APK is built by `.github/workflows/android-apk.yml` on pushes to the `android-apk` branch.

Minimum Android version: 6.0 (API 23).

## Build locally

1. Build the web app from the repository root with Rust's `wasm32-unknown-unknown` target and Trunk:
   ```bash
   trunk build --release --public-url ./
   ```
2. Copy the contents of `dist/` to `android-app/app/src/main/assets/www/`.
3. Copy `assets/android-chrome-192x192.png` to `android-app/app/src/main/res/drawable-nodpi/ic_launcher.png`.
4. Run `gradle -p android-app assembleDebug`.

The CI artifact is a debug-signed APK intended for direct installation/testing, not Google Play publication.
