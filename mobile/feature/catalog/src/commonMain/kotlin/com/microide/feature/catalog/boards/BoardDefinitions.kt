package com.microide.feature.catalog.boards

import com.microide.feature.catalog.Board
import com.microide.feature.catalog.BoardOption

/**
 * Built-in offline board list (offline build spec, Task 2): 13 AVR + 3 ESP32 family + 2 ESP8266 boards.
 *
 * Deviations from the draft spec, matching the real `boards.txt` so uploads actually work:
 * - CH340 Uno clones run Optiboot like a genuine Uno, so they use STK500 v1 (`arduino`) at 115200, not `wiring`.
 * - "Nano" is the current Optiboot Nano (115200, 32256 B); "Nano CH340 (old bootloader)" is the ATmegaBOOT
 *   variant most CH340 Nanos ship with (57600, 30720 B).
 * - Pro Mini and Diecimila/Duemilanove run at 57600 per boards.txt.
 */
object BoardDefinitions {

    private const val ARDUINO_VID = 0x2341
    private const val CH340_VID = 0x1A86
    private const val CH340_PID = 0x7523
    private const val CP210X_VID = 0x10C4
    private const val CP210X_PID = 0xEA60
    private const val ESPRESSIF_VID = 0x303A

    private fun usbFlags(pid: Int, product: String) = listOf(
        "-DUSB_VID=0x2341",
        "-DUSB_PID=0x${pid.toString(16)}",
        "-DUSB_MANUFACTURER=\"Unknown\"",
        "-DUSB_PRODUCT=\"$product\"",
    )

    private fun avr328(
        fqbn: String,
        name: String,
        boardDefine: String,
        variant: String,
        method: UploadMethod = UploadMethod.STK500V1,
        speed: Int,
        maxSize: Long,
        bootloader: Int,
        fCpu: String = "16000000L",
        usbIds: List<Pair<Int, Int>> = emptyList(),
    ) = BoardDefinition(
        fqbn = fqbn,
        name = name,
        platform = BoardPlatform.AVR,
        boardDefine = boardDefine,
        build = BuildSpec(mcu = "atmega328p", fCpu = fCpu, core = "arduino", variant = variant),
        upload = UploadSpec(method = method, maximumSize = maxSize, speed = speed),
        memory = MemorySpec(ram = 2048, flash = 32768, bootloader = bootloader),
        usbIds = usbIds,
    )

    private fun avr32u4(fqbn: String, name: String, boardDefine: String, variant: String, pid: Int, bootPid: Int) =
        BoardDefinition(
            fqbn = fqbn,
            name = name,
            platform = BoardPlatform.AVR,
            boardDefine = boardDefine,
            build = BuildSpec(
                mcu = "atmega32u4",
                fCpu = "16000000L",
                core = "arduino",
                variant = variant,
                extraFlags = usbFlags(pid, name),
            ),
            upload = UploadSpec(
                method = UploadMethod.AVR109,
                maximumSize = 28672,
                speed = 57600,
                use1200bpsTouch = true,
                waitForUploadPort = true,
            ),
            memory = MemorySpec(ram = 2560, flash = 32768, bootloader = 4096),
            usbIds = listOf(ARDUINO_VID to pid, ARDUINO_VID to bootPid),
        )

    private val espFlashOptions = listOf(
        BoardMenuOption("FlashMode", "Flash Mode", listOf("qio", "dio", "qout", "dout"), "qio"),
        BoardMenuOption("FlashFreq", "Flash Frequency", listOf("80m", "40m"), "80m"),
    )

    val all: List<BoardDefinition> = listOf(
        // === AVR (ATmega328P) ===
        avr328(
            "arduino:avr:uno", "Arduino Uno R3", "AVR_UNO", "standard",
            speed = 115200, maxSize = 32256, bootloader = 512,
            usbIds = listOf(ARDUINO_VID to 0x0043, ARDUINO_VID to 0x0001, ARDUINO_VID to 0x0243),
        ),
        avr328(
            "arduino:avr:unoch340g", "Arduino Uno (CH340G clone)", "AVR_UNO", "standard",
            speed = 115200, maxSize = 32256, bootloader = 512, usbIds = listOf(CH340_VID to CH340_PID),
        ),
        avr328(
            "arduino:avr:nano", "Arduino Nano (ATmega328P)", "AVR_NANO", "eightanaloginputs",
            speed = 115200, maxSize = 32256, bootloader = 512,
        ),
        avr328(
            "arduino:avr:nano_ch340g", "Arduino Nano CH340 (old bootloader)", "AVR_NANO", "eightanaloginputs",
            speed = 57600, maxSize = 30720, bootloader = 2048, usbIds = listOf(CH340_VID to CH340_PID),
        ),
        BoardDefinition(
            fqbn = "arduino:avr:mega",
            name = "Arduino Mega 2560",
            platform = BoardPlatform.AVR,
            boardDefine = "AVR_MEGA2560",
            build = BuildSpec(mcu = "atmega2560", fCpu = "16000000L", core = "arduino", variant = "mega"),
            upload = UploadSpec(method = UploadMethod.STK500V2, maximumSize = 253952, speed = 115200),
            memory = MemorySpec(ram = 8192, flash = 262144, bootloader = 8192),
            usbIds = listOf(ARDUINO_VID to 0x0042, ARDUINO_VID to 0x0010, ARDUINO_VID to 0x0242),
        ),
        BoardDefinition(
            fqbn = "arduino:avr:mega_ch340g",
            name = "Arduino Mega 2560 (CH340G clone)",
            platform = BoardPlatform.AVR,
            boardDefine = "AVR_MEGA2560",
            build = BuildSpec(mcu = "atmega2560", fCpu = "16000000L", core = "arduino", variant = "mega"),
            upload = UploadSpec(method = UploadMethod.STK500V2, maximumSize = 253952, speed = 115200),
            memory = MemorySpec(ram = 8192, flash = 262144, bootloader = 8192),
            usbIds = listOf(CH340_VID to CH340_PID),
        ),
        avr32u4("arduino:avr:leonardo", "Arduino Leonardo", "AVR_LEONARDO", "leonardo", pid = 0x8036, bootPid = 0x0036),
        avr32u4("arduino:avr:micro", "Arduino Micro", "AVR_MICRO", "micro", pid = 0x8037, bootPid = 0x0037),
        avr328(
            "arduino:avr:pro", "Arduino Pro Mini (5V, 16 MHz)", "AVR_PRO", "eightanaloginputs",
            speed = 57600, maxSize = 30720, bootloader = 2048,
        ),
        avr328(
            "arduino:avr:pro3v3", "Arduino Pro Mini (3.3V, 8 MHz)", "AVR_PRO", "eightanaloginputs",
            speed = 57600, maxSize = 30720, bootloader = 2048, fCpu = "8000000L",
        ),
        avr32u4("arduino:avr:yun", "Arduino Yún", "AVR_YUN", "yun", pid = 0x8041, bootPid = 0x0041),
        avr32u4("arduino:avr:esplora", "Arduino Esplora", "AVR_ESPLORA", "leonardo", pid = 0x803C, bootPid = 0x003C),
        avr328(
            "arduino:avr:diecimila", "Arduino Duemilanove / Diecimila", "AVR_DUEMILANOVE", "standard",
            speed = 57600, maxSize = 30720, bootloader = 2048,
        ),

        // === ESP32 family (arduino-esp32 3.x) ===
        BoardDefinition(
            fqbn = "esp32:esp32:esp32",
            name = "ESP32 Dev Module",
            platform = BoardPlatform.ESP32,
            boardDefine = "ESP32_DEV",
            build = BuildSpec(mcu = "esp32", fCpu = "240000000L", core = "esp32", variant = "esp32"),
            upload = UploadSpec(method = UploadMethod.ESPTOOL, maximumSize = 1310720, speed = 921600),
            memory = MemorySpec(ram = 327680, flash = 4 * 1024 * 1024),
            options = espFlashOptions + BoardMenuOption("FlashSize", "Flash Size", listOf("4MB", "8MB", "16MB"), "4MB"),
            usbIds = listOf(CP210X_VID to CP210X_PID, CH340_VID to CH340_PID),
        ),
        BoardDefinition(
            fqbn = "esp32:esp32:esp32s3",
            name = "ESP32-S3 Dev Module",
            platform = BoardPlatform.ESP32S3,
            boardDefine = "ESP32S3_DEV",
            build = BuildSpec(mcu = "esp32s3", fCpu = "240000000L", core = "esp32", variant = "esp32s3"),
            upload = UploadSpec(method = UploadMethod.ESPTOOL, maximumSize = 1310720, speed = 921600),
            memory = MemorySpec(ram = 327680, flash = 8 * 1024 * 1024),
            options = espFlashOptions + listOf(
                BoardMenuOption("FlashSize", "Flash Size", listOf("4MB", "8MB", "16MB"), "8MB"),
                BoardMenuOption("PSRAM", "PSRAM", listOf("disabled", "enabled", "opi"), "disabled"),
                BoardMenuOption("CDCOnBoot", "USB CDC On Boot", listOf("default", "cdc"), "default"),
            ),
            usbIds = listOf(ESPRESSIF_VID to 0x1001, CH340_VID to 0x55D3, CP210X_VID to CP210X_PID),
        ),
        BoardDefinition(
            fqbn = "esp32:esp32:esp32c3",
            name = "ESP32-C3 Dev Module",
            platform = BoardPlatform.ESP32C3,
            boardDefine = "ESP32C3_DEV",
            build = BuildSpec(mcu = "esp32c3", fCpu = "160000000L", core = "esp32", variant = "esp32c3"),
            upload = UploadSpec(method = UploadMethod.ESPTOOL, maximumSize = 1310720, speed = 921600),
            memory = MemorySpec(ram = 327680, flash = 4 * 1024 * 1024),
            options = espFlashOptions + listOf(
                BoardMenuOption("FlashSize", "Flash Size", listOf("4MB", "8MB", "16MB"), "4MB"),
                BoardMenuOption("CDCOnBoot", "USB CDC On Boot", listOf("default", "cdc"), "default"),
            ),
            usbIds = listOf(ESPRESSIF_VID to 0x1001, CP210X_VID to CP210X_PID, CH340_VID to CH340_PID),
        ),

        // === ESP8266 (esp8266 core 3.x) ===
        BoardDefinition(
            fqbn = "esp8266:esp8266:nodemcuv2",
            name = "NodeMCU 1.0 (ESP-12E)",
            platform = BoardPlatform.ESP8266,
            boardDefine = "ESP8266_NODEMCU_ESP12E",
            build = BuildSpec(mcu = "esp8266", fCpu = "80000000L", core = "esp8266", variant = "nodemcu"),
            upload = UploadSpec(method = UploadMethod.ESPTOOL, maximumSize = 1044464, speed = 115200),
            memory = MemorySpec(ram = 81920, flash = 4 * 1024 * 1024),
            usbIds = listOf(CP210X_VID to CP210X_PID, CH340_VID to CH340_PID),
        ),
        BoardDefinition(
            fqbn = "esp8266:esp8266:generic",
            name = "Generic ESP8266 Module",
            platform = BoardPlatform.ESP8266,
            boardDefine = "ESP8266_GENERIC",
            build = BuildSpec(mcu = "esp8266", fCpu = "80000000L", core = "esp8266", variant = "generic"),
            // Default `eesz=1M64`: 1 MB flash with 64 KB filesystem.
            upload = UploadSpec(method = UploadMethod.ESPTOOL, maximumSize = 958448, speed = 115200),
            memory = MemorySpec(ram = 81920, flash = 1024 * 1024),
            usbIds = listOf(CP210X_VID to CP210X_PID, CH340_VID to CH340_PID),
        ),
    )

    private val byFqbn: Map<String, BoardDefinition> = all.associateBy { it.fqbn }

    fun find(fqbn: String?): BoardDefinition? = fqbn?.let(byFqbn::get)

    /** Boards grouped by CPU family, in declaration order — drives the grouped [BoardSelector]. */
    fun grouped(): Map<BoardPlatform, List<BoardDefinition>> = all.groupBy { it.platform }

    /** Candidates whose USB VID/PID matches an attached device (first entry is the most likely board). */
    fun matchUsb(vendorId: Int, productId: Int): List<BoardDefinition> =
        all.filter { (vendorId to productId) in it.usbIds }

    /** Catalog projection used by the board browser and project drafts. */
    fun catalogBoards(): List<Board> = all.map { it.toCatalogBoard() }
}

/** Maps an offline definition to the catalog [Board] (same FQBN, options become catalog options). */
fun BoardDefinition.toCatalogBoard(): Board = Board(
    fqbn = fqbn,
    name = name,
    packageId = platform.corePackage,
    packageVersion = when (platform) {
        BoardPlatform.AVR -> "1.8.6"
        BoardPlatform.ESP8266 -> "3.1.2"
        else -> "3.0.7"
    },
    uploadProtocol = when (upload.method) {
        UploadMethod.STK500V1 -> "ARDUINO_STK500"
        UploadMethod.STK500V2 -> "STK500V2"
        UploadMethod.AVR109 -> "AVR109"
        UploadMethod.ESPTOOL -> "ESPTOOL"
    },
    options = options.map { BoardOption(it.id, it.label, it.values, it.defaultValue) },
)
