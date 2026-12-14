# MI-121 — USB serial transport adapter (PoC notes)

**Sana:** 2026-12-14 · **Status:** PARTIAL (framework-only CDC-ACM + testlangan sof qatlam; vendor drayverlar va real-hardware keyinga)

## Vazifa

TAD §10.1 `DeviceTransport`'ni mobil tarafda realashiyalash: connect/disconnect, byte-stream read/write,
baud/parity/data bits/stop bits, driver mosligi. Qabul mezonlari: "ESP32-S3 serial port bilan ikki tomonlama
data exchange. Disconnect'da stream to'g'ri yakunlanadi."

## Serial kutubxona baholash

| Variant | Manzil | Litsenziya | Muammo |
|---|---|---|---|
| **Framework-only CDC-ACM** (tanlandi) | `android.hardware.usb` | platforma | Faqat CDC-ACM sinf qurilmalar (ESP32-S3 native USB, Uno R3). Vendor chip init yo'q |
| usb-serial-for-android | `com.github.mik3y:usb-serial-for-android:3.12.0` | Apache-2.0 | **JitPack** (`com.github.mik3y`), Maven Central'da yo'q. Repo siyosati faqat `google()+mavenCentral()` + reproducible build → JitPack repo qo'shish alohida qaror (ADR) talab qiladi |
| o'z vendor drayverlarimiz | kod bazamiz | — | CP210x/CH340/FTDI/PL2303 control-transfer ketma-ketliklarini qo'lda yozish; katta hajm |

**Qaror (PoC):** tashqi bog'liqliksiz, framework-only **CDC-ACM transporti** MVP vertical slice uchun yetadi —
ESP32-S3 native USB va Arduino Uno R3 ikkalasi ham CDC-ACM sifatida turadi. Vendor chip'lar uchun
`SerialDriverPlanner` VENDOR_DRIVER_REQUIRED deb belgilaydi va keyingi qadamga seam qoldiradi.

## Arxitektura (feature/usb .../serial)

- `SerialTransport` — contract: `open(settings)`, `write(bytes)`, `incoming: Flow<ByteArray>`, `close()`, `isOpen`.
- `SerialSettings` (+ `Parity`, `StopBits`) — `SET_LINE_CODING` maydonlariga mos, `validate()` AppResult bilan.
- `SerialFrameDecoder` — bayt oqimi → qatorlar (chunk'lar orasida UTF-8ni to'g'ri yig'adi, CR/LF, max-line guard).
- `LineEnding` / `ByteFormatter` — TX terminator, ASCII/HEX render + HEX parse (MI-122 negizi).
- `SerialDriverPlanner` — MI-120 `ChipsetMatch` → `SerialDriverPlan` (FRAMEWORK_CDC_ACM / VENDOR_DRIVER_REQUIRED / UNSUPPORTED).
- `EchoLoopbackTransport` — fake: write → incoming echo (two-way + clean close, USB-hostsiz muhitda contract testi).
- `CdcAcmSerialTransport` (androidMain) — `UsbManager.openDevice` + `claimInterface` + `SET_LINE_CODING`/`SET_CONTROL_LINE_STATE` control transfer + bulk IN/OUT; read loop `Dispatchers.IO`da; `close()` interface/connection'ni chiqaradi.

## Moslik matritsasi (discovery → transport)

| VID:PID | Chipset | Holat | Transport |
|---|---|---|---|
| 303A:1001/1002 | Espressif ESP32-S3 native | CDC-ACM | FRAMEWORK_CDC_ACM ✅ |
| 2341:0043 | Arduino Uno R3 (16U4) | CDC-ACM | FRAMEWORK_CDC_ACM ✅ |
| 10AC:xxxx | Silicon Labs CP210x | vendor | VENDOR_DRIVER_REQUIRED ⏳ |
| 1A86:7523/7522 | WCH CH340/CH341 | vendor | VENDOR_DRIVER_REQUIRED ⏳ |
| 0403:xxxx | FTDI FT232/... | vendor | VENDOR_DRIVER_REQUIRED ⏳ |
| 067B:2303 | Prolific PL2303 | vendor | VENDOR_DRIVER_REQUIRED ⏳ |
| boshqa + class 02/02 | generic CDC-ACM | inferred | FRAMEWORK_CDC_ACM ✅ |

## Testlangan (macOS, 2026-12-14)

`feature/usb` — 38 unit test, 0 fail (23 tasi MI-121: settings, line-ending, framer, byte formatter, driver
planner, EchoLoopback two-way + clean close). Umumiy mobil suite 84/84 yashil.

## Cheklovlar / keyingi qadamlar

- **Real hardware tasdiqlanmagan:** bu muhitda USB Host yo'q, shuning uchun `CdcAcmSerialTransport`ning jonli
  bulk/control almashinuvi qurilmada sinovdan o'tkazilmadi — MI-155 hardware matritsasiga o'tkazildi.
- Vendor chip'lar (CH340/CP210x/FTDI/PL2303) uchun drayver: JitPack repo qo'shish + ADR, yoki qo'lda
  control-transfer drayverlari. MI-121 follow-up.
- UI (Serial Monitor) MI-122; firmware upload MI-123/124 bo'lib, `SerialTransport` ustiga quriladi.
- `SET_LINE_CODING` wIndex ba'zi composite qurilmalarda comm interface'ga, endpointlar data interface'ga tegishli
  (bu yerda shunday ajratilgan); ayrim qurilmalarda bitta interface — fallback qilingan.
