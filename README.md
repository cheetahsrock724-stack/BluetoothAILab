# Bluetooth AI Lab (Android)

## Easiest build from a phone or computer (GitHub Actions)

This project now includes an automatic cloud APK build workflow. You do **not** need Android Studio or an Android SDK on your own device.

1. Create a GitHub repository (for example, `BluetoothAILab`).
2. Upload the **contents** of this project folder to the repository's `main` branch. Make sure the `.github/workflows/android-apk.yml` file is included.
3. Open the repository on GitHub and tap **Actions**.
4. Open **Build Android APK**. If it has not run automatically, tap **Run workflow**.
5. Wait for the run to finish with a green check.
6. Open the completed run, scroll to **Artifacts**, and download `BluetoothAILab-debug-apk`.
7. Extract the downloaded ZIP. Install `app-debug.apk` on your Android phone. If Android asks, allow installs from the app you used to open the APK.

The workflow builds a **debug APK** and attaches it as a downloadable artifact. It does not publish the APK publicly or sign it for Play Store distribution.

## Build locally on Windows

If JDK 17 and the Android SDK are installed, double-click `BUILD_APK.bat`. It builds through the Gradle wrapper included in this project, so Gradle does not need to be installed separately. The APK will be created at:
`app\\build\\outputs\\apk\\debug\\app-debug.apk`

# Bluetooth AI Lab (Android)

A native Android application written in Java. Device discovery is implemented with Android's `BluetoothLeScanner` and `BluetoothAdapter` Classic discovery APIs; there are no hardcoded or fabricated device records. The app performs foreground-only scans and connects to GATT only after an explicit device selection.

## Debug APK (already built)

A compiled, debug-signed APK is included with this project:

`BluetoothAILab-1.0.0-debug.apk`

| Property | Value |
| --- | --- |
| Package | `com.bluetoothailab` |
| Version | 1.0.0 (versionCode 1) |
| minSdk | 23 (Android 6.0) |
| targetSdk / compileSdk | 35 (Android 15) |
| Signing | Android debug key (APK Signature Scheme v1 + v2) |

It was built with JDK 17 (Temurin 17.0.21), Gradle 8.9, Android Gradle Plugin 8.7.3, Android SDK Platform 35 and Build Tools 35.0.0. The APK was verified with `unzip -t`, `apksigner verify` and `aapt2 dump badging` (package, launcher activity, SDK levels and dex contents). Bluetooth behaviour and on-device launch were **not** hardware-tested — see the limitations below.

Install it with:

```sh
adb install -r BluetoothAILab-1.0.0-debug.apk
```

or copy the APK to the phone and allow installs from unknown sources.

### Rebuild from source

Build on a machine with Android Studio (recommended), or with the Android SDK, Build Tools 35.0.0 and a JDK 17:

1. Install Android Studio with Android SDK Platform 35 and Build Tools, and use Android Studio's bundled JDK 17.
2. Open the `BluetoothAILab` directory as an existing Android project and allow Gradle sync.
3. Choose **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
4. The debug APK will be at `app/build/outputs/apk/debug/app-debug.apk`.

Alternatively, with `ANDROID_SDK_ROOT` configured, from this directory run the included Gradle wrapper:

```sh
./gradlew assembleDebug
```

Install the debug build with `adb install -r app/build/outputs/apk/debug/app-debug.apk`. For distribution, create a signed release build through Android Studio. `compileSdk` is 35, `targetSdk` is 35, and `minSdk` is 23; it is designed to run on Android 12–16, subject to device/OEM Bluetooth behavior and permissions.

## Implemented

- Live, deduplicated BLE scan results from `BluetoothLeScanner`: advertised name when present, address as reported by Android, RSSI, advertised service UUIDs, and last-seen time; start, stop, restart, and scan error feedback.
- Separate Android Classic discovery using `BluetoothAdapter.startDiscovery()`, with bonded devices clearly separated from new discoveries.
- Explicitly selected BLE device GATT connection, service and characteristic enumeration, property display, reads, confirmed writes, standard CCCD notification enabling, descriptor UUID display, and notifications.
- ESP32-oriented generic workflow: use observed GATT data or enter documented service/characteristic UUIDs and a value yourself; existence and writability are validated against the connected peripheral. A confirmation prompt is required before any write.
- Offline, rule-based assistant that identifies observed data separately from general interpretation and warns where UUID meanings or security conclusions cannot be established from a scan. It is not a trained generative AI model.
- Session activity log, settings/permission guidance, dark cyber-lab UI, no analytics, ads, cloud calls, account, or API key.
- Adaptive cyber-lab launcher icon: dark grid background, cyan Bluetooth rune, magenta targeting accents, legacy PNG mipmaps for Android 6–7 and a monochrome layer for Android 13+ themed icons.
- Android 12+ Nearby devices runtime permissions and Android 6–11 foreground location permission for scanning. Bluetooth enable prompt and permission-denial feedback.

## Not implemented / limitations

- No physical Samsung or other Android handset was available in this build workspace. BLE/Classic radio discovery, GATT operations, permission flows, Android 12–16 behavior, and APK installation have **not** been physically tested here. Do not treat compilation or device testing as completed.
- The assistant is intentionally a small local rule-based explainer, not a general-purpose AI/LLM, and does not identify unknown vendors or certify security.
- Classic discovery is implemented; Classic profile/RFCOMM communication is not. GATT inspection and ESP32 control apply to BLE peripherals only.
- Notification activation uses the standard Client Characteristic Configuration Descriptor (CCCD). Vendor-specific subscription flows are not inferred.
- The ESP32 firmware, UUIDs, payload encoding, and commands must be supplied by the user/device documentation. This project does not include or assume ESP32 firmware.
- Scanner rows and logs are held in memory for the current app process; they are not persisted.

## Safety

Use only with devices you own or have permission to inspect. Writes can affect physical hardware. The app does not implement jamming, denial of service, pairing bypass, credential attacks, spoofing, or unauthorized exploitation.
