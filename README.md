# Inspire Panel BLE

Open-source Android app to control **Inspire GDANSK** LED panels (Leroy Merlin / Enki) over **Bluetooth LE only**.

No Enki account, Enki Box, Zigbee, or internet required. The phone talks to the panel directly over GATT.

## What it does

- Scans nearby panels advertising BLE service `0xA100`
- Saves associated panels with a custom name
- On launch, reconnects to the **last used panel**
- Local controls:
  - Power on / off
  - **HSV** color wheel
  - Brightness (dimmer)
  - Three Enki-style whites: **2200 K**, **4000 K**, **6500 K**

## How it works (BLE)

Inspire GDANSK panels use a proprietary protocol (the same one Enki uses in Bluetooth mode). This app implements it as follows:

1. **Scan** filtered by service UUID  
   `0000a100-0000-1000-8000-00805f9b34fb`
2. **GATT connect** to the selected panel
3. **Write** commands to  
   `0000A101-1115-1000-0001-617573746F6D`
4. **Notifications** (optional) on  
   `0000A102-1115-1000-0001-617573746F6D`

### Command frame format

After the `00 00` prefix comes a 2-byte opcode (big-endian), the payload length, then the payload:

```text
00 00 | OP_HI OP_LO | LEN | PAYLOAD…
```

| Function             | Opcode   | Example / notes                                      |
|----------------------|----------|------------------------------------------------------|
| On / Off             | `0x1001` | `00 00 10 01 03 01 00 00` (on) / `… 00 00 00` (off) |
| Brightness 0–100 %   | `0x1101` | level = `round(pct * 255 / 100)`                     |
| H/S color            | `0x1307` | hue = `H/360*255`, sat = `S*255`                     |
| White temperature    | `0x1201` | mireds = `1_000_000 / Kelvin` (2 bytes)              |

Implementation lives in:

- [`GdanskUuids.kt`](app/src/main/java/com/inspirepanel/ble/ble/GdanskUuids.kt)
- [`GdanskProtocol.kt`](app/src/main/java/com/inspirepanel/ble/ble/GdanskProtocol.kt)
- [`BlePanelClient.kt`](app/src/main/java/com/inspirepanel/ble/ble/BlePanelClient.kt)

### Limitations

- **Local BLE control only** (phone Bluetooth range).
- Scenes, voice assistants (Alexa/Google), and groups need an Enki Box + Zigbee — **out of scope**.
- Protocol matches Enki / community reverse-engineering of the GDANSK; validate against your own panel.

## Requirements

- Android Studio Ladybug+ **or** JDK **17/21** + Android SDK
- `minSdk` 26, `targetSdk` 35
- Phone with Bluetooth LE
- Inspire GDANSK panel powered on and nearby

## Build the APK

### With Gradle (CLI)

```bash
# JDK 17 or 21 (do not use Java 27 with this Gradle version)
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk   # adjust for your system
export ANDROID_HOME=$HOME/Android/Sdk           # or your SDK path

cd inspirePanel-ble

# First time: create local.properties if missing
echo "sdk.dir=$ANDROID_HOME" > local.properties

./gradlew :app:assembleDebug
```

Generated APK:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Install on a device:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### With Android Studio

1. *File → Open* → repo folder
2. Let Gradle sync
3. *Build → Build Bundle(s) / APK(s) → Build APK(s)*
4. Or Run on a BLE-capable device/emulator

### Release (optional)

```bash
./gradlew :app:assembleRelease
```

You will need `signingConfigs` to publish on Play Store. For personal use, the debug APK is usually enough.

## Usage

1. Grant Bluetooth permissions (and location on Android &lt; 12)
2. If no panels are saved, the app starts scanning
3. Pick your GDANSK → it is saved and connected
4. Use the HSV wheel, brightness slider, and white presets
5. Device menu: switch panels, rename, or scan for another

## Credits / reverse engineering

Protocol reconstructed from:

- Static analysis of the Enki app (Leroy Merlin)
- Community documentation of the GDANSK panel (e.g. on/off, brightness, and CCT frames)

Inspire, Enki, and Leroy Merlin are trademarks of their respective owners. This project is **not** affiliated with Leroy Merlin.

## License

MIT — see [LICENSE](LICENSE).
