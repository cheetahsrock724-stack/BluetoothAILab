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

It was built with JDK 17 (Temurin 17.0.21), Gradle 8.9, Android Gradle Plugin 8.7.3, Android SDK Platform 35 and Build Tools 35.0.0. The APK was verified with `unzip -t`, `apksigner verify` and `aapt2 dump badging` (package, launcher activity, SDK levels and dex contents). Bluetooth behaviour and on-device launch were **not** hardware-tested — see the limitations below. The exact CSV and JSON exports are pinned by reviewed golden files under `app/src/test/resources/golden`, compared byte for byte by the JVM tests, so any change to an export shows up as a diff instead of passing because an assertion was relaxed.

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
- Parsed advertising payload on each scan row: flags with their meanings, Tx power, 16/32/128-bit service UUIDs, service data, and manufacturer data with its SIG company identifier (a curated list with corporate suffixes trimmed; unknown identifiers keep their number). Long manufacturer payloads are capped at 12 bytes with the full length shown. On Android 8+ the row also says whether the advertisement is connectable (`AdvData`, unit tested against hand-built AD structures).
- Separate Android Classic discovery using `BluetoothAdapter.startDiscovery()`, with bonded devices clearly separated from new discoveries. The start button becomes STOP DISCOVERY while a discovery is running, and a cancelled or finished discovery reports once.
- Scanner search and ordering: the BLE list has a name/address search field, SIGNAL / NAME / SEEN ordering, a HIDE UNNAMED switch, and pinned devices that stay on top and survive a restart. Long-pressing a card opens Copy details and Pin/Unpin. The filtering and ordering rules are plain Java (`ScanFilter`, unit tested).
- Setup guidance instead of a silent failure: when the adapter is missing, a required permission has not been granted, or Android 6–11 has Location turned off, the Dashboard says which one it is and offers the matching action. A failed scan is explained by `ScanError` (already running, registration failure, unsupported, internal error, and Android's "about 5 starts in 30 seconds" throttle, which asks the user to wait).
- Explicitly selected BLE device GATT connection, service and characteristic enumeration, property display, reads, confirmed writes, standard CCCD notification enabling (a payload larger than the negotiated MTU is sent as MTU-sized chunks, each waiting for the previous write to be confirmed), descriptor UUID display, and notifications with a per-characteristic history (capped at 200 values), unsubscribe, and notification rows in the CSV and JSON exports. The notification section and the JSON export's `notificationStats` block report how many values arrived, over what span, at what rate, and the smallest, median and largest interval between consecutive values, per characteristic as well; a single value reports no interval instead of a fake zero. CSV cells that begin with `=`, `+`, `-`, `@`, tab or carriage return get a leading apostrophe, so a device name broadcast by someone else cannot become a spreadsheet formula when the export is opened on a desktop; numeric columns such as RSSI are written as numbers and never touch that path. A connection attempt that never answers is abandoned after 15 s, and an unexpected drop is retried up to two times 2 s apart before the session gives up and says so; selecting a different device cancels a retry that is waiting or already in flight.
- ESP32-oriented generic workflow: use observed GATT data or enter documented service/characteristic UUIDs and a value yourself; existence and writability are validated against the connected peripheral. A confirmation prompt is required before any write.
- Offline, rule-based assistant that identifies observed data separately from general interpretation and warns where UUID meanings or security conclusions cannot be established from a scan. It is not a trained generative AI model. On a BLE selection, `RUN AUTHORIZED AI HACK` starts the same confirmation-gated pass as HACK DEVICE from the assistant page, returns the results there, and lets the assistant explain them; typing a request such as “hack this device” starts the confirmation too. The pass only connects, enumerates and reads.
- Session activity log, settings/permission guidance, dark cyber-lab UI, no analytics, ads, cloud calls, account, or API key.
- Visual system: a near-black cybersecurity-lab surface (#080B10), charcoal instrument panels, neon cyan and electric-blue accents, restrained 10dp corners, hairlines, monospace data, and custom-drawn icons instead of emoji. The shell is a two-row top bar (brand mark, connection state, scanner state, settings) over a fixed four-tab bottom navigation: Dashboard, Scanner, Devices and Settings. Dashboard leads with the animated live radar and scan counters; Scanner adds the BLE/Classic frequency selector, search, compact sort/filter controls and rich result cards (name, MAC, RSSI meter, radio type, bond, pin and connection badges); Devices opens the selected device's real identity and GATT surface; Settings groups system state, permissions and every advanced console (Inspector, Device Panel, ESP32, Assistant, Activity Log, diagnostics, self-check). Page changes slide, radar sweeps and found devices rise into place, while content never fades from zero so it stays visible when system animations are reduced. No text is below 10sp; the render harness lays out every screen at 360dp with 1.3x and 2.0x font scale, checks single-line clipping and card chips, and verifies the four 48dp+ navigation targets. Addresses, UUIDs and hex runs stay monospace; long-pressing a card still copies its text.
- Layouts are checked without a device: `UiRenderTest` runs the real Activity under Robolectric with native graphics and writes every screen - including a populated BLE scanner and a Dashboard with a remembered device - to `app/build/ui/*.png`. It proves the views measure, lay out and draw; it cannot prove BLE or audio behaviour. Sample renders live in `ui-preview/`.
- CI runs `testDebugUnitTest`, `lintDebug` and `assembleDebug` on every push and keeps the JUnit XML, HTML test report and lint report as build artifacts alongside the APK (`.github/workflows/android-apk.yml`).
- Localisation and TalkBack: all static screen copy is Android resources with Spanish translations - navigation, page titles, headings, notes, cards, buttons, hints, dialog text, permission guidance and state labels, error advice, audio-route summaries, the target brief, the assistant explanations and the notification/device cards. The selected language follows the device locale (see `values-es/`). Content descriptions for navigation, the status chip and device cards are resource-built. Operational output is deliberately left in English as technical data: activity-log lines, transient toasts, Diagnostics/self-check report bodies, exported CSV/JSON and raw SIG/protocol identifiers.
- Test tone for audio hardware: `PLAY TEST TONE` is the filled action at the top of the Inspector and on the Device Panel and AI Assistant, and the Dashboard offers it before anything is selected so the phone's current route can be heard first. Audio-class results in the BLE and Classic scan lists, and audio-class paired devices on the Classic screen (recognised by Bluetooth class or by the UUIDs Android cached for the pairing, so an earbud that reports no class still qualifies), carry their own PLAY TEST TONE button, so earbuds can be tested where they are found or paired without selecting them first, and both paths share one tone route and log line. The app renders a short arpeggio, tries A2DP, LE audio and hearing-aid media outputs, then call audio (SCO) via `setCommunicationDevice`/`startBluetoothSco`, and finally the phone speaker; it holds audio focus for the jingle, reads `AudioTrack.getRoutedDevice()` and names the output Android actually used, so it cannot claim earbuds played when the speaker did, and it appends `media volume is 0` when that is why nothing was heard, and a failed AudioTrack is shown as a failure under LAST TONE in the AUDIO ROUTES card rather than being reported as speaker playback. An `AUDIO ROUTES` card on the Dashboard and Inspector lists the A2DP and SCO routes Android currently reports and, when there are none, says to pair the earbuds in Android Settings › Bluetooth. GATT carries no audio, so a BLE-only link never makes sound on its own, and the HACK RESULTS card now says so too. Route naming and the summary are plain Java (`AudioRoute`, unit tested). Tones run one at a time through `ToneRun`, which releases its busy flag in a `finally` block, so a routing failure cannot leave every later tap answered with “a test tone is already playing” (unit tested).
- Security posture audit: the Security Audit console reviews the selected device's observed bond state, GATT services, characteristic properties and declared permissions without writing or exploiting anything. Each finding carries a severity, the exact UUID/property/permission evidence and a plain-language assessment, and the page reports an overall posture: EXPOSED, ATTENTION, REVIEW, CLEAR or INCOMPLETE. It is reachable from the Inspector, Device Panel and Settings → LAB TOOLS. Rules cover writable identity fields, writable clinical controls, unbonded or plain write surfaces, encryption without MITM, undeclared permissions, write-without-response, sensitive/vendor services, missing names and limited Classic/no-GATT coverage. Permission declarations are treated as evidence, not proof: the scope card states that pairing method, link encryption and active attacks are not tested. `SecurityAudit` is unit tested for severities, evidence, ordering and posture.
- Device fingerprint card, on request: `READ DEVICE INFO` in the Inspector or the Device Panel reads the standard identity characteristics the device exposes as readable (Device Name, Manufacturer Name, Model/Serial/Firmware/Hardware/Software Revision, Battery Level) and shows them in one card with their decoded values. The card names the device that owns the open link, so changing the selection cannot relabel values read from the previous device. Nothing is read on connect, and a HACK run keeps the link to itself.
- Descriptor rows can be read, not only listed: each descriptor gets a READ button whose value appears in its row (`value · 02 00 (2 B)`), with the read going through the same serialized queue (`readDescriptor`) as every other operation.
- Standard values are decoded into readings where they appear (Device Panel, Inspector read result, notification rows, HACK RESULTS): Battery Level as `87 %`, Heart Rate as `72 bpm` (both rate widths and RR intervals), Temperature as `23.45 °C`/`74.21 °F`, Humidity, Pressure, Date Time and Current Time, Weight (both unit flags), Tx Power, Alert Level, Body Sensor Location and the string characteristics. The hex is always kept beside a decoded reading, and anything unknown, short or impossible falls back to hex rather than being guessed (`GattValues`, unit tested per decoder).
- Generated device panel: after selecting a device, BUILD DEVICE PANEL opens a control panel built from that device's own services and characteristics by local rules (not a model): one row per characteristic with the operations its property bits allow (the tables carry the SIG's 16-bit assigned numbers for 481 characteristics, 76 services and 18 descriptors, so Battery Level, PLX Continuous Measurement, Fitness Machine and Time Trigger Setting are titled and anything unassigned keeps its hex), READ / WRITE / notification buttons, and a live value line per row while the page is open. The page re-renders on every session state change like the Inspector, so the link line and the ENABLE/DISABLE NOTIFICATIONS labels cannot go stale, and each row's last value is kept across those rebuilds. Nothing is invented and the panel is empty rather than populated when the device reports no services. Decoding and labels are plain Java (`DevicePanel`) and unit tested.
- Standard UUID names are used everywhere a characteristic is shown: Device Panel rows and buttons, Inspector characteristic cards and their READ / WRITE / notification buttons, notification rows, and the HACK RESULTS card all read "Battery Level" instead of 2a19. Unknown and vendor UUIDs keep their short hex, and the full UUID is still printed on the card. Activity-log lines (`read Battery Level complete`, `subscribe Battery Level …`) and descriptor rows (`Client Characteristic Configuration · 2902`) use the same names, so exports carry them too; an unnamed SIG UUID logs its short form (`2a5f`, not `00002a5f`). The write dialogs name the characteristic as well, the descriptor-write toast names the descriptor (`Client Characteristic Configuration · 2902`), and unmatched read/write results, subscription requests and restored subscriptions all use the same label.
- RUN DIAGNOSTICS (Settings) builds one shareable text report from what the app can actually observe: Android and device build, adapter state, every permission's state, Location services, scan and discovery state, session/MTU/subscriptions, selected and connected target, observed counts, recent devices and pins, audio routes and the last tone route. `Diagnostics` formats it and is unit tested; the report is shared through Android's chooser or copied, never uploaded.
- RUN SESSION SELF-CHECK (Settings) drives the real `GattSession` through connect, MTU, service discovery, read, subscribe, notification, a split write reassembled from its chunks, and disconnect, against a scripted peripheral. It is an engine test, not a fake device shown in the UI: no radio is involved and it proves nothing about the Bluetooth stack on a particular phone. Every step is listed PASS/FAIL with its detail and can be shared (`SessionSelfCheck`, unit tested).
- Debug-only scripted peripheral: in a **debug** build the Dashboard has VIRTUAL PERIPHERAL (DEBUG). It adds one clearly labelled row to the real BLE Scanner, selects it through the normal selection path and seeds 12 sample values into the real notification history, so the Scanner card, Inspector device card, notification trend and exports can be exercised without a phone radio. It does not construct a `BluetoothGatt`, show fake scan results in a release app, or claim observed hardware. The class lives only in `app/src/debug`, installed at startup by a debug-only `DebugApplication`; release code sees only a no-op `DebugHooks` registry and contains no class name or injection path (the release artifact was compiled and checked for its absence). `VirtualPeripheralTest` drives the same path under Robolectric.
- Offline signal reference (AI Assistant): search the same curated SIG tables by name or short UUID ("battery", "heart rate", "0x2a19", "2902") and get service/characteristic/descriptor entries with kind, UUID and name, with Copy for the result. `GattNames.search` is unit tested.
- Notification trend and stream export: while notifications are arriving the Inspector shows the newest characteristic's numeric values as a block-character sparkline with count, min, max and latest, and SAVE NOTIFICATION STREAM writes a stream-only CSV (one row per value with ISO time, device, characteristic, length, hex and the unsigned 1/2/4-byte reading). `NotificationStream` and `Sparkline` are plain Java and unit tested.
- Remembered devices: an opt-in, private recent list (name, address, source, last seen, bond) survives the app being closed, appears on the Dashboard, can be selected without rescanning, and is turned off or cleared from Settings. It is stored in this app's preferences, capped at 20, never uploaded, and the escaped format is unit tested (`RecentDevices`). Persisting a broadcaster-supplied name is why the list is opt-in.
- Link tuning and quality: a connected link requests high connection priority and, on Android 8+, the 2M PHY; failures are reported through the diagnostic facts rather than blocking the session. SAMPLE CONNECTED RSSI reads the live link and the Inspector shows latest/min/max/average samples (`LinkQuality`, unit tested).
- HACK DEVICE (BLE selections): after an "I am authorized to test this device" confirmation, it runs only what Android allows an app - connect, enumerate every service and characteristic, and read each characteristic that exposes READ - then reports the surface and how many values came back. The collected values appear as one HACK RESULTS card (short UUID · hex · byte count, with failures named) instead of a log line per characteristic, and the per-value log/toast is suppressed while a run is going. The targeted-device brief says the run is BLE-only when the selection came from Classic discovery or the paired list. It does not bypass pairing, guess credentials, or write anything, and it refuses to run without the confirmation. The themed wording lives in plain Java (`TargetBrief`) and is unit tested.
- GATT cache refresh: `REFRESH GATT CACHE` in the Inspector closes and reopens the link so Android re-reads the peripheral's attribute table, which it otherwise caches per device, and a discovery that reports success with no services at all refreshes automatically once per connection. The decision is plain Java (`GattCache`) and unit tested. This is the supported app-level path: Android exposes no in-place cache refresh to third-party apps, so a fresh link is how the stale table is dropped.
- Bond state handling: every device card and the Inspector show the bond state Android reports, bond transitions arrive from `ACTION_BOND_STATE_CHANGED` and are logged (for example `Bond state for A4:CF:…: BONDING… → BONDED`), and a failed connection is explained from its status code instead of only being printed. Codes 5, 15 and 137 are reported as "bond it and connect again" and, when that suggestion came from the app's BOND DEVICE button, the GATT link is opened automatically once the bond completes; 133 is described as the catch-all it is rather than blamed on bonding.
- An in-progress session survives configuration changes. Rotation, keyboard, density and night-mode changes are handled in place by the Activity, so the open GATT link, log, device list and notifications are not rebuilt at all. When Android does recreate the screen (font size, locale, or the process being killed in the background) an instance-state snapshot rebuilds the page, selection, log, device rows, notification history and the CCCD subscriptions, reopens the link and re-arms each subscription once services are reported. The snapshot is plain Java (`SessionSnapshot`), a small escaped line format, and is unit tested, including the case where a device name or log line contains tabs or newlines.
- Adaptive cyber-lab launcher icon: dark grid background, cyan Bluetooth rune, magenta targeting accents, legacy PNG mipmaps for Android 6–7 and a monochrome layer for Android 13+ themed icons.
- Android 12+ Nearby devices runtime permissions and Android 6–11 foreground location permission for scanning. Bluetooth enable prompt and permission-denial feedback.

## Optional ESP32 test peripheral

`esp32/BluetoothAILabEsp32/BluetoothAILabEsp32.ino` is a minimal Arduino sketch for the ESP32 Arduino core **4.0 or newer** (built-in BLE library, no extra dependencies) that gives the Device Inspector and ESP32 Controller screens a documented GATT contract to test against. It is example firmware for your own hardware and is not part of the APK. It compiles here with `arduino-cli` 1.6.0 and `esp32:esp32` 4.0.0, using 1,129,689 of the 1,310,720 bytes in the default application partition; it has **not** been flashed or exercised against the app, because no hardware is available in this workspace. Core 3.x and older are not supported: 4.0 replaced the `BLEDevice` API with the `BLE` API this sketch uses.

| Item | Value |
| --- | --- |
| Device name | `BluetoothAILab-ESP32` |
| Service UUID | `6b1d0001-9a4f-4d1c-8a3e-2f7c5d6e8b01` |
| Characteristic UUID | `6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01` |
| Properties | READ, WRITE, NOTIFY plus the standard CCCD `0x2902` |
| Payload | UTF-8 text; every write and reply is at most 20 bytes |

| Write (UTF-8 text) | Effect | Notification |
| --- | --- | --- |
| `LED ON` | on-board LED on (GPIO2) | `STATE LED=1` |
| `LED OFF` | on-board LED off | `STATE LED=0` |
| `PING` | none | `PONG` |
| anything else | ignored | `ERR UNKNOWN` |

A READ of the characteristic returns `STATE LED=<0|1> RX=<0..999>`, where `RX` counts writes since boot (saturating at 999).

Usage: flash the sketch with the Arduino IDE (board "ESP32 Dev Module"; change `LED_PIN` if your board's LED is not on GPIO2) or `arduino-cli`:

```sh
arduino-cli core install esp32:esp32
arduino-cli compile --fqbn esp32:esp32:esp32 esp32/BluetoothAILabEsp32
arduino-cli upload -p /dev/ttyUSB0 --fqbn esp32:esp32:esp32 esp32/BluetoothAILabEsp32
```

Then, in the app: open **BLE Scanner**, scan, select `BluetoothAILab-ESP32`, and tap **CONNECT AND DISCOVER GATT**. The characteristic then offers READ, WRITE VALUE and ENABLE NOTIFICATIONS: send `UTF-8:LED ON` (the app's UTF-8 prefix) and watch the value appear in the LATEST VALUE card under NOTIFICATIONS in the Device Inspector, with the same value in both exports. The card is the live part of that section: the list below it is a snapshot taken when the page opens, so nothing shifts while values arrive, and REFRESH NOTIFICATIONS re-snapshots it in place. The Controller screen's documented-shortcut form accepts the same service and characteristic UUIDs.

## Not implemented / limitations

- No physical Samsung or other Android handset was available in this build workspace. BLE/Classic radio discovery, GATT operations, permission flows, Android 12–16 behavior, and APK installation have **not** been physically tested here. Do not treat compilation or device testing as completed.
- The assistant is intentionally a small local rule-based explainer, not a general-purpose AI/LLM, and does not identify unknown vendors or certify security.
- Classic discovery is implemented; Classic profile/RFCOMM communication is not. GATT inspection and ESP32 control apply to BLE peripherals only.
- Notification activation uses the standard Client Characteristic Configuration Descriptor (CCCD). Vendor-specific subscription flows are not inferred.
- The app assumes no ESP32 UUIDs, payloads or commands and only offers what the connected peripheral actually exposes. The optional sketch under `esp32/` documents one example contract, but that firmware is yours to flash and is not part of the app.
- The activity log, transient toasts, Diagnostics and self-check report bodies, exported files and raw protocol/SIG names remain English technical output; they are data rather than translated screen copy. Spanish is the only added locale.
- The session self-check exercises the app's own GATT state machine with a scripted transport. It is not a virtual Bluetooth radio, cannot stand in for a phone's Bluetooth stack, and does not make the on-device limitations below go away.
- The debug virtual peripheral exercises the app's own scanner, selection and notification screens with scripted data. It is not a virtual Bluetooth radio, it exists only in debug builds, and it cannot stand in for a phone's Bluetooth stack.
- The remembered-device list stores what a broadcaster advertised (including its name) in app-private preferences when the user leaves it on; turning it off clears the list, and it is never uploaded.
- Scanner rows and the live activity log are held in memory for the current app process (a saved snapshot restores them when Android recreates the Activity); the log keeps the newest 300 lines and the notification history the newest 200 values, so a characteristic that streams data cannot grow either without limit; incoming values are not written to the activity log one line per value, so a stream cannot churn it. SAVE SESSION in the Activity Log stores a finished session (its CSV and JSON exports plus a one-line summary) in app-private storage; saved sessions are listed there for re-export and survive the app being closed, but nothing is uploaded and nothing is stored unless you save. At most 20 are kept and the oldest is deleted when a new one needs its slot, each can be deleted from the list after a confirmation, and a save interrupted before its marker file was written is never listed and is swept out of storage on the next launch.

## Safety

Use only with devices you own or have permission to inspect. Writes can affect physical hardware. The app does not implement jamming, denial of service, pairing bypass, credential attacks, spoofing, or unauthorized exploitation.
