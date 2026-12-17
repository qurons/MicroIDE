package com.microide.feature.catalog.boards

/**
 * Offline board definition used by the on-device build engine (offline build spec, Task 2).
 *
 * Unlike the catalog [com.microide.feature.catalog.Board] (a thin mirror of the backend DTO), this carries
 * everything the local compiler and uploader need: MCU, clock, core/variant, the `ARDUINO_<BOARD>` define,
 * upload protocol/baud and memory limits. Values mirror the official `boards.txt` of Arduino AVR 1.8.x,
 * arduino-esp32 3.x and esp8266 3.x.
 */
data class BoardDefinition(
    /** Fully qualified board name, e.g. `arduino:avr:uno`. */
    val fqbn: String,
    val name: String,
    val platform: BoardPlatform,
    /** `build.board` from boards.txt, emitted as `-DARDUINO_<boardDefine>`. */
    val boardDefine: String,
    val build: BuildSpec,
    val upload: UploadSpec,
    val memory: MemorySpec,
    /** Configurable menu options (flash mode, PSRAM, ...), mapped to catalog [com.microide.feature.catalog.BoardOption]. */
    val options: List<BoardMenuOption> = emptyList(),
    /** USB VID/PID pairs the board (or its bootloader) enumerates with; used for auto-detection. */
    val usbIds: List<Pair<Int, Int>> = emptyList(),
) {
    val vendor: String get() = fqbn.substringBefore(':')
    val architecture: String get() = fqbn.split(':').getOrElse(1) { "" }
    val boardId: String get() = fqbn.substringAfterLast(':')
}

/** CPU family; selects the toolchain package and the build/packaging recipe. */
enum class BoardPlatform(val toolchainId: String, val displayName: String, val corePackage: String) {
    AVR("avr", "Arduino AVR", "arduino:avr"),
    ESP32("esp32", "ESP32 (Xtensa LX6)", "esp32:esp32"),
    ESP32S3("esp32s3", "ESP32-S3 (Xtensa LX7)", "esp32:esp32"),
    ESP32C3("esp32c3", "ESP32-C3 (RISC-V)", "esp32:esp32"),
    ESP8266("esp8266", "ESP8266 (Xtensa L106)", "esp8266:esp8266"),
    ;

    val isEspressif: Boolean get() = this != AVR
}

data class BuildSpec(
    /** `build.mcu` — `atmega328p`, `esp32s3`, ... */
    val mcu: String,
    /** `build.f_cpu` — `16000000L`. */
    val fCpu: String,
    val core: String,
    val variant: String,
    /** Extra `-D` flags (USB VID/PID for ATmega32U4 boards, etc.), one compiler argument per entry. */
    val extraFlags: List<String> = emptyList(),
)

enum class UploadMethod(val id: String) {
    /** STK500 v1 (`arduino` protocol, Optiboot / ATmegaBOOT). */
    STK500V1("arduino"),
    /** STK500 v2 (`wiring` protocol, Mega 2560 stk500v2 bootloader). */
    STK500V2("wiring"),
    /** AVR109 / Caterina (ATmega32U4) — needs the 1200 bps touch to enter the bootloader. */
    AVR109("avr109"),
    /** Espressif ROM serial bootloader (esptool protocol). */
    ESPTOOL("esptool"),
}

data class UploadSpec(
    val method: UploadMethod,
    /** `upload.maximum_size` — flash bytes available to the sketch. */
    val maximumSize: Long,
    /** `upload.speed` — bootloader baud rate. */
    val speed: Int,
    /** Open the port at 1200 bps and close it to reset into the bootloader (ATmega32U4, native USB). */
    val use1200bpsTouch: Boolean = false,
    /** After the touch, wait for the bootloader to re-enumerate as a new USB device. */
    val waitForUploadPort: Boolean = false,
)

data class MemorySpec(
    /** `upload.maximum_data_size` — RAM bytes (globals budget). */
    val ram: Int,
    /** Physical flash size in bytes. */
    val flash: Int,
    /** Flash taken by the bootloader. */
    val bootloader: Int = 0,
)

data class BoardMenuOption(
    val id: String,
    val label: String,
    val values: List<String>,
    val defaultValue: String,
)
