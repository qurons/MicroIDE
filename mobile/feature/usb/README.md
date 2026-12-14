# feature/usb — USB discovery (MI-120 PoC)

Platforma-mustaqil USB qurilma aniqlash logikasi va Android USB Host adapteri. Bu **PoC** — enumeration,
VID/PID + interface tahlili, permission oqimi va detach boshqaruvini isbotlaydi; real qurilmada tekshirish
hardware bosqichiga qoldirilgan (MI-121 / MI-155). Firmware upload va Serial Monitor bu modulda emas.

## Qatlam

| Qism | Joylashuv | Testlangan |
|---|---|---|
| `UsbId`, `UsbInterfaceInfo`, `UsbDeviceDescriptor`, `UsbEvent` | commonMain | ha (sof model) |
| `UsbSerialChipsetCatalog` (CP210x/CH340/FTDI/PL2303/ESP/Arduino/CDC fallback) | commonMain | ha |
| `BoardIdentifier` (ESP32-S3, Uno R3 geyristikasi) | commonMain | ha |
| `reduceUsbState` + `UsbDiscoveryState` | commonMain | ha (barcha branch) |
| `AndroidUsbDeviceSource` (`UsbManager` + broadcast) | androidMain | yo'q (framework, qurilma kerak) |
| `UsbLabScreen` | commonMain | qisman (UI) |

## Dizayn

Domain/UI faqat `UsbDeviceSource` interfeysiga bog'liq (TAD §10.1, §14 "fake transport"). Android glue
(`AndroidUsbDeviceSource`) `android.hardware.usb`ga izolyatsiya qilingan: enumeration `UsbManager.deviceList`,
attach/detach/permission `BroadcastReceiver` orqali, receiver'lar Compose lifecycle bilan `start()/stop()`.
iOS `UnsupportedUsbDeviceSource` qaytaradi (ADR-0001, Android-first).

## Cheklovlar / keyingi qadamlar

- Real USB serial board bilan attach/permission-denied/detach oqimi qurilmada tasdiqlanmagan (bu muhitda USB
  Host yo'q) — MI-121 boshida hardware test matritsasi (MI-155).
- Bu modul faqat **aniqlaydi**; interfeysni ochish, endpoint/bulk transfer va serial driver tanlovi MI-121.
- Board geyristikasi konservativ; foydalanuvchi tanlovi (MI-042) authoritative hisoblanadi.
- Sora'dagi LGPL kabi litsenziya masalasi yo'q: faqat Android framework API, qo'shimcha dependency yo'q.

## MI-121 — serial transport qatlami (`.../serial`)

`SerialTransport` contract (TAD §10.1) + sof qatlam: `SerialSettings` (baud/parity/data/stop),
`SerialFrameDecoder` (byte-stream → lines), `LineEnding` / `ByteFormatter` (ASCII/HEX), `SerialDriverPlanner`
(chipset → framework/vendor), `EchoLoopbackTransport` (fake two-way). Android tomonda **framework-only
`CdcAcmSerialTransport`** (ESP32-S3 native USB + Uno R3, tashqi libsiz). Baholash va moslik matritsasi:
[docs/notes/MI-121-serial.md](../../../docs/notes/MI-121-serial.md). Vendor chip'lar (CH340/CP210x/FTDI/PL2303)
va real-hardware tasdig'i — follow-up.

## MI-122 — Serial Monitor (`.../monitor`)

`SerialMonitor` + `SerialLogBuffer` (bounded ring, drop-accounting/backpressure, pause, timestamp, ASCII/HEX,
export) va `SerialMonitorScreen` (live RX/TX, baud chips, pause/resume/clear/export, TX input + line-ending).
PoC `EchoLoopbackTransport` ustida ishlaydi — qurilmada to'liq sikl ko'rish mumkin; production real
`CdcAcmSerialTransport`ga ulanadi (MI-121 hardware bosqichi). UI qotib qolmasligi `LazyColumn(reverseLayout)`
va bounded buffer bilan ta'minlangan.

## MI-123/124 — Firmware upload (`.../upload`)

`FirmwareUploader` contract + `UploadProtocol`/`UploadOptions`/`UploadEvent`/`UploadResult` (progress/error/
cancel modeli) + `UploaderRegistry` (board/protocol matching; unsupported aniq ko'rsatiladi) + `SlipCodec`
(ESP SLIP framing). `ReferenceUploader` — protocol-neutral chunk-streaming reference; `EspSerialUploader` —
haqiqiy Espressif bootloader state machine (`sync→flash_begin→flash_write*→flash_end`, XOR checksum, status
check). UI faqat contract'ga bog'liq — konkret flashing kutubxonasiga emas. Testlar `FakeEspDevice`
(bootloader emulyatori) ustida yuritiladi; real ESP32-S3 board tasdig'i MI-155'ga qoldirilgan. MI-125:
`Stk500Uploader` — Arduino Uno (ATmega16U2) STK500 v1 state machine (`get_sync→load_address→load_page→
page_erase→page_write→leave_boot`, CRC16 page checksum) + `FakeArduinoBootloader` emulyatori.
