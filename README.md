# Inspire Panel BLE

App Android **open source** para controlar paneles LED **Inspire GDANSK** (Leroy Merlin / Enki) **solo por Bluetooth LE**.

No necesita cuenta Enki, Box Enki, Zigbee ni acceso a internet. El móvil habla directamente con el panel por GATT.

## Qué hace

- Escanea paneles cercanos que anuncian el servicio BLE `0xA100`
- Guarda paneles asociados con un nombre personalizado
- Al abrir, reconecta al **último panel usado**
- Control local:
  - Encendido / apagado
  - Rueda de color **HSV**
  - Brillo (dimmer)
  - Tres blancos tipo Enki: **2200 K**, **4000 K**, **6500 K**

## Cómo funciona (BLE)

El panel Inspire GDANSK usa un protocolo propietario (el mismo que usa la app Enki en modo Bluetooth). Esta app lo implementa así:

1. **Escaneo** filtrando por service UUID  
   `0000a100-0000-1000-8000-00805f9b34fb`
2. **Conexión GATT** al panel elegido
3. **Escritura** de comandos en  
   `0000A101-1115-1000-0001-617573746F6D`
4. **Notificaciones** (opcional) en  
   `0000A102-1115-1000-0001-617573746F6D`

### Formato de los comandos

Tras el prefijo `00 00`, va un opcode de 2 bytes (big-endian), la longitud del payload y el payload:

```text
00 00 | OP_HI OP_LO | LEN | PAYLOAD…
```

| Función              | Opcode   | Ejemplo / notas                                      |
|----------------------|----------|------------------------------------------------------|
| On / Off             | `0x1001` | `00 00 10 01 03 01 00 00` (on) / `… 00 00 00` (off) |
| Brillo 0–100 %       | `0x1101` | nivel = `round(pct * 255 / 100)`                     |
| Color H/S            | `0x1307` | hue = `H/360*255`, sat = `S*255`                     |
| Temperatura de blanco| `0x1201` | mireds = `1_000_000 / Kelvin` (2 bytes)              |

La lógica está en:

- [`GdanskUuids.kt`](app/src/main/java/com/inspirepanel/ble/ble/GdanskUuids.kt)
- [`GdanskProtocol.kt`](app/src/main/java/com/inspirepanel/ble/ble/GdanskProtocol.kt)
- [`BlePanelClient.kt`](app/src/main/java/com/inspirepanel/ble/ble/BlePanelClient.kt)

### Limitaciones

- Control **local por BLE** (alcance Bluetooth del teléfono).
- Escenarios, voz (Alexa/Google) y grupos requieren la Box Enki + Zigbee; **fuera de alcance** de esta app.
- Probado conceptualmente contra el protocolo documentado del GDANSK / app Enki; conviene validar con tu panel concreto.

## Requisitos

- Android Studio Ladybug+ **o** JDK **17/21** + Android SDK
- `minSdk` 26, `targetSdk` 35
- Teléfono con Bluetooth LE
- Panel Inspire GDANSK encendido y cerca

## Compilar el APK

### Con Gradle (CLI)

```bash
# JDK 17 o 21 (no uses Java 27 con este Gradle)
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk   # ajusta la ruta en tu sistema
export ANDROID_HOME=$HOME/Android/Sdk           # o donde tengas el SDK

cd inspirePanel-ble

# Primera vez: crea local.properties si no existe
echo "sdk.dir=$ANDROID_HOME" > local.properties

./gradlew :app:assembleDebug
```

APK generado:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Instalar en el móvil:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Con Android Studio

1. *File → Open* → carpeta del repo
2. Deja que sincronice Gradle
3. *Build → Build Bundle(s) / APK(s) → Build APK(s)*
4. O pulsa Run en un dispositivo/emulador con BLE

### Release (opcional)

```bash
./gradlew :app:assembleRelease
```

Necesitarás configurar firma (`signingConfigs`) si quieres publicar en Play Store. Para uso personal, el APK debug suele bastar.

## Uso

1. Concede permisos de Bluetooth (y ubicación en Android &lt; 12)
2. Si no hay paneles guardados, la app empieza a escanear
3. Elige tu GDANSK → se guarda y conecta
4. Usa la rueda HSV, el slider de brillo y los botones de blanco
5. Menú de dispositivos: cambiar de panel, renombrar o buscar otro

## Créditos / reverse engineering

Protocolo reconstruido a partir de:

- Análisis estático de la app Enki (Leroy Merlin)
- Documentación comunitaria del panel GDANSK (p. ej. frames de on/off, brillo y CCT)

Inspire, Enki y Leroy Merlin son marcas de sus respectivos propietarios. Este proyecto **no** está afiliado a Leroy Merlin.

## Licencia

MIT — ver [LICENSE](LICENSE).
