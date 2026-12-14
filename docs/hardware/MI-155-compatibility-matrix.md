# Hardware Compatibility Matrix (MI-155)

> **Honesty Gate Notice:** Software-layer USB protocol framing, SLIP/STK500v1 packet codecs, VID/PID matching, serial backpressure, and Android emulator UI flows are verified automatically in CI/host tests. Physical USB OTG phone-to-board runs are explicitly marked `PENDING_PHYSICAL_HARDWARE` below and **MUST** pass on real hardware before claiming "Verified on Physical Hardware" in public store listings.

## 1. Supported Target Boards (Software Verified vs Hardware Gate)

| Board | FQBN | USB-to-Serial Bridge(s) | Upload Protocol | Software / Protocol Unit Tests | Physical USB OTG Bench Test |
|---|---|---|---|---|---|
| Arduino Uno R3 | `arduino:avr:uno` | ATmega16U2 (`2341:0043`), CH340 (`1A86:7523`) | STK500v1 (`115200` baud) | **PASS** (`Stk500v1UploaderTest`, `IntelHexParserTest`, `KnownUsbDevicesTest`) | `PENDING_PHYSICAL_HARDWARE` |
| ESP32-S3 DevKitC-1 | `esp32:esp32:esp32s3` | Native USB CDC/JTAG (`303A:1001`), CP2102 (`10C4:EA60`), CH340 (`1A86:7523`) | ESP SLIP / ROM Bootloader (`115200`–`460800` baud) | **PASS** (`EspSlipUploaderTest`, `SlipCodecTest`, `KnownUsbDevicesTest`) | `PENDING_PHYSICAL_HARDWARE` |
| Arduino Nano (Classic) | `arduino:avr:nano` | FT232RL (`0403:6001`), CH340 (`1A86:7523`) | STK500v1 (`57600`/`115200` baud) | **PASS** (VID/PID + STK500v1 codec) | `PENDING_PHYSICAL_HARDWARE` |

## 2. Android Host Devices & OTG Cables Matrix

| Device Category | Min Android API | USB Host (`android.hardware.usb.host`) | Test Environment | Status |
|---|---|---|---|---|
| Android Emulator (`Medium_Phone_API_37.0`) | API 26+ (tested on API 37) | Simulated UI / no physical OTG bus | Local macOS Emulator | **PASS** (App launch, navigation, storage, UI screens) |
| Google Pixel 7 / 8 / 9 series + USB-C to USB-C data cable | API 33–35 | Native USB-C OTG | Physical bench required | `PENDING_PHYSICAL_HARDWARE` |
| Samsung Galaxy S/A series + USB-C OTG adapter | API 31–35 | Native USB-C OTG (power negotiation varies) | Physical bench required | `PENDING_PHYSICAL_HARDWARE` |
| Xiaomi / Redmi / Poco + USB-C OTG adapter | API 30–34 | Requires OTG enabled in Settings on some MIUI/HyperOS builds | Physical bench required | `PENDING_PHYSICAL_HARDWARE` |

## 3. Known USB OTG Caveats (Documented for Users)

1. **Charge-only cables:** Many inexpensive USB-C / Micro-USB cables omit D+/D− data lines. MicroIDE displays an empty device state with a troubleshooting hint if no CDC/serial interface enumerates.
2. **Board power draw:** ESP32-S3 boards with external LEDs/peripherals can brown-out phone OTG power during Wi-Fi init or flash erase; recommend a powered USB hub when drawing > 300 mA.
3. **Auto-reset / BOOT button fallback:** Some ESP32-S3 clones lack DTR/RTS auto-reset wiring. MicroIDE's upload guidance instructs holding **BOOT**, tapping **RST**, and releasing **BOOT** if sync times out.
4. **iOS USB limitation:** Per `docs/notes/MI-162-ios-feasibility.md`, iOS does not expose generic USB-CDC serial ports to third-party apps; iOS builds target code editing, cloud build, project sync, and future OTA/BLE flashing.

## 4. Physical Hardware Sign-Off Procedure (Before Hardware Alpha Tag)

To move any row above from `PENDING_PHYSICAL_HARDWARE` to `VERIFIED`:
1. Install signed `release` or `debug` APK on a physical Android phone.
2. Plug in target board via verified data-capable USB-C OTG cable and grant Android USB permission dialog.
3. Compile Blink sketch via Cloud Build backend, download `.hex` / `.bin` artifact, verify SHA-256, and upload over USB.
4. Open Serial Monitor at `115200` baud, verify continuous RX output for 5 minutes and clean disconnect/reconnect recovery without app crash.
5. Record device model, Android version, cable type, board revision, and commit SHA in this file.
