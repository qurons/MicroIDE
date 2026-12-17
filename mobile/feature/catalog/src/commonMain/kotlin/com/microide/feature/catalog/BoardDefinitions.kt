package com.microide.feature.catalog

/**
 * Hardware platform / cross-compiler family for a supported board.
 */
enum class BoardPlatform(val toolchainId: String, val displayName: String, val outputFormat: String) {
    AVR("avr", "Arduino AVR", "hex"),
    ESP32("esp32", "Espressif ESP32", "bin"),
    ESP32S3("esp32s3", "Espressif ESP32-S3", "bin"),
    ESP32C3("esp32c3", "Espressif ESP32-C3", "bin"),
    ESP8266("esp8266", "Espressif ESP8266", "bin"),
}

data class BoardBuildSpec(
    val fCpu: String,
    val core: String,
    val variant: String,
    val mcu: String,
    val extraFlags: String = "",
)

data class BoardUploadSpec(
    val protocol: String,
    val maximumSize: Long,
    val speed: Int,
    val tool: String,
    val resetTimeMs: Int = 0,
)

data class BoardMemorySpec(
    val ramBytes: Int,
    val flashBytes: Int,
    val bootloaderBytes: Int = 0,
)

/**
 * Complete offline & cloud hardware profile for a microcontroller board (18 boards: 13 AVR + 3 ESP32 + 2 ESP8266).
 */
data class BoardSpec(
    val id: String,
    val name: String,
    val platform: BoardPlatform,
    val boardId: String,
    val packageId: String,
    val packageVersion: String,
    val compileFqbn: String = id,
    val build: BoardBuildSpec,
    val upload: BoardUploadSpec,
    val memory: BoardMemorySpec,
    val options: List<BoardOption> = emptyList(),
) {
    val flashDisplay: String
        get() = if (memory.flashBytes >= 1024 * 1024) {
            "${memory.flashBytes / (1024 * 1024)}MB"
        } else {
            "${memory.flashBytes / 1024}KB"
        }

    fun toCatalogBoard(): Board = Board(
        fqbn = id,
        name = name,
        packageId = packageId,
        packageVersion = packageVersion,
        uploadProtocol = when (upload.protocol) {
            "esptool" -> "ESPTOOL"
            "avr109" -> "AVR109"
            else -> "ARDUINO_STK500"
        },
        options = options,
    )
}

/**
 * Curated 18-board offline & cloud catalog (13 Arduino AVR + 3 ESP32 variants + 2 ESP8266).
 */
object BoardDefinitions {

    private val ESP32_S3_OPTIONS = listOf(
        BoardOption("FlashMode", "Flash Mode", listOf("dio", "dout", "qio", "qout"), "dio"),
        BoardOption("FlashSize", "Flash Size", listOf("2MB", "4MB", "8MB", "16MB"), "8MB", required = true),
        BoardOption("PSRAM", "PSRAM", listOf("disabled", "enabled"), null, required = true),
    )

    val boards: List<BoardSpec> = listOf(
        // === AVR Boards (13) ===
        BoardSpec(
            id = "arduino:avr:uno",
            name = "Arduino Uno R3",
            platform = BoardPlatform.AVR,
            boardId = "uno",
            packageId = "arduino:avr",
            packageVersion = "1.8.8",
            build = BoardBuildSpec(fCpu = "16000000L", core = "arduino", variant = "standard", mcu = "atmega328p"),
            upload = BoardUploadSpec(protocol = "arduino", maximumSize = 32256, speed = 115200, tool = "avrdude"),
            memory = BoardMemorySpec(ramBytes = 2048, flashBytes = 32768, bootloaderBytes = 512),
        ),
        BoardSpec(
            id = "arduino:avr:unoch340g",
            name = "Arduino Uno CH340G",
            platform = BoardPlatform.AVR,
            boardId = "uno",
            packageId = "arduino:avr",
            packageVersion = "1.8.8",
            compileFqbn = "arduino:avr:uno",
            build = BoardBuildSpec(fCpu = "16000000L", core = "arduino", variant = "standard", mcu = "atmega328p"),
            upload = BoardUploadSpec(protocol = "wiring", maximumSize = 32256, speed = 115200, tool = "avrdude"),
            memory = BoardMemorySpec(ramBytes = 2048, flashBytes = 32768, bootloaderBytes = 512),
        ),
        BoardSpec(
            id = "arduino:avr:nano",
            name = "Arduino Nano (ATmega328)",
            platform = BoardPlatform.AVR,
            boardId = "nano",
            packageId = "arduino:avr",
            packageVersion = "1.8.8",
            build = BoardBuildSpec(fCpu = "16000000L", core = "arduino", variant = "eightanaloginputs", mcu = "atmega328p"),
            upload = BoardUploadSpec(protocol = "arduino", maximumSize = 30720, speed = 57600, tool = "avrdude"),
            memory = BoardMemorySpec(ramBytes = 2048, flashBytes = 32768, bootloaderBytes = 2048),
        ),
        BoardSpec(
            id = "arduino:avr:nano_ch340g",
            name = "Arduino Nano CH340G",
            platform = BoardPlatform.AVR,
            boardId = "nano",
            packageId = "arduino:avr",
            packageVersion = "1.8.8",
            compileFqbn = "arduino:avr:nano",
            build = BoardBuildSpec(fCpu = "16000000L", core = "arduino", variant = "eightanaloginputs", mcu = "atmega328p"),
            upload = BoardUploadSpec(protocol = "wiring", maximumSize = 30720, speed = 57600, tool = "avrdude"),
            memory = BoardMemorySpec(ramBytes = 2048, flashBytes = 32768, bootloaderBytes = 2048),
        ),
        BoardSpec(
            id = "arduino:avr:mega",
            name = "Arduino Mega 2560",
            platform = BoardPlatform.AVR,
            boardId = "mega",
            packageId = "arduino:avr",
            packageVersion = "1.8.8",
            build = BoardBuildSpec(fCpu = "16000000L", core = "arduino", variant = "mega", mcu = "atmega2560"),
            upload = BoardUploadSpec(protocol = "wiring", maximumSize = 253952, speed = 115200, tool = "avrdude"),
            memory = BoardMemorySpec(ramBytes = 8192, flashBytes = 258048, bootloaderBytes = 8192),
        ),
        BoardSpec(
            id = "arduino:avr:mega_ch340g",
            name = "Arduino Mega 2560 CH340G",
            platform = BoardPlatform.AVR,
            boardId = "mega",
            packageId = "arduino:avr",
            packageVersion = "1.8.8",
            compileFqbn = "arduino:avr:mega",
            build = BoardBuildSpec(fCpu = "16000000L", core = "arduino", variant = "mega", mcu = "atmega2560"),
            upload = BoardUploadSpec(protocol = "wiring", maximumSize = 253952, speed = 115200, tool = "avrdude"),
            memory = BoardMemorySpec(ramBytes = 8192, flashBytes = 258048, bootloaderBytes = 8192),
        ),
        BoardSpec(
            id = "arduino:avr:leonardo",
            name = "Arduino Leonardo",
            platform = BoardPlatform.AVR,
            boardId = "leonardo",
            packageId = "arduino:avr",
            packageVersion = "1.8.8",
            build = BoardBuildSpec(fCpu = "16000000L", core = "arduino", variant = "leonardo", mcu = "atmega32u4"),
            upload = BoardUploadSpec(protocol = "avr109", maximumSize = 28672, speed = 57600, tool = "avrdude", resetTimeMs = 5000),
            memory = BoardMemorySpec(ramBytes = 2560, flashBytes = 32768, bootloaderBytes = 4096),
        ),
        BoardSpec(
            id = "arduino:avr:micro",
            name = "Arduino Micro",
            platform = BoardPlatform.AVR,
            boardId = "micro",
            packageId = "arduino:avr",
            packageVersion = "1.8.8",
            build = BoardBuildSpec(fCpu = "16000000L", core = "arduino", variant = "micro", mcu = "atmega32u4"),
            upload = BoardUploadSpec(protocol = "avr109", maximumSize = 28672, speed = 57600, tool = "avrdude", resetTimeMs = 5000),
            memory = BoardMemorySpec(ramBytes = 2560, flashBytes = 32768, bootloaderBytes = 4096),
        ),
        BoardSpec(
            id = "arduino:avr:pro",
            name = "Arduino Pro Mini (5V 16MHz)",
            platform = BoardPlatform.AVR,
            boardId = "pro",
            packageId = "arduino:avr",
            packageVersion = "1.8.8",
            build = BoardBuildSpec(fCpu = "16000000L", core = "arduino", variant = "eightanaloginputs", mcu = "atmega328p"),
            upload = BoardUploadSpec(protocol = "arduino", maximumSize = 30720, speed = 57600, tool = "avrdude"),
            memory = BoardMemorySpec(ramBytes = 2048, flashBytes = 32768, bootloaderBytes = 2048),
        ),
        BoardSpec(
            id = "arduino:avr:pro3v3",
            name = "Arduino Pro Mini (3.3V 8MHz)",
            platform = BoardPlatform.AVR,
            boardId = "pro",
            packageId = "arduino:avr",
            packageVersion = "1.8.8",
            compileFqbn = "arduino:avr:pro",
            build = BoardBuildSpec(fCpu = "8000000L", core = "arduino", variant = "eightanaloginputs", mcu = "atmega328p"),
            upload = BoardUploadSpec(protocol = "arduino", maximumSize = 30720, speed = 57600, tool = "avrdude"),
            memory = BoardMemorySpec(ramBytes = 2048, flashBytes = 32768, bootloaderBytes = 2048),
        ),
        BoardSpec(
            id = "arduino:avr:yun",
            name = "Arduino Yun",
            platform = BoardPlatform.AVR,
            boardId = "yun",
            packageId = "arduino:avr",
            packageVersion = "1.8.8",
            build = BoardBuildSpec(fCpu = "16000000L", core = "arduino", variant = "yun", mcu = "atmega32u4"),
            upload = BoardUploadSpec(protocol = "avr109", maximumSize = 28672, speed = 250000, tool = "avrdude", resetTimeMs = 5000),
            memory = BoardMemorySpec(ramBytes = 2560, flashBytes = 32768, bootloaderBytes = 4096),
        ),
        BoardSpec(
            id = "arduino:avr:esplora",
            name = "Arduino Esplora",
            platform = BoardPlatform.AVR,
            boardId = "esplora",
            packageId = "arduino:avr",
            packageVersion = "1.8.8",
            build = BoardBuildSpec(fCpu = "16000000L", core = "arduino", variant = "leonardo", mcu = "atmega32u4"),
            upload = BoardUploadSpec(protocol = "avr109", maximumSize = 28672, speed = 57600, tool = "avrdude", resetTimeMs = 5000),
            memory = BoardMemorySpec(ramBytes = 2560, flashBytes = 32768, bootloaderBytes = 4096),
        ),
        BoardSpec(
            id = "arduino:avr:diecimila",
            name = "Arduino Diecimila / Duemilanove",
            platform = BoardPlatform.AVR,
            boardId = "diecimila",
            packageId = "arduino:avr",
            packageVersion = "1.8.8",
            build = BoardBuildSpec(fCpu = "16000000L", core = "arduino", variant = "standard", mcu = "atmega328p"),
            upload = BoardUploadSpec(protocol = "arduino", maximumSize = 30720, speed = 19200, tool = "avrdude"),
            memory = BoardMemorySpec(ramBytes = 2048, flashBytes = 32768, bootloaderBytes = 2048),
        ),

        // === ESP32 Boards (3) ===
        BoardSpec(
            id = "esp32:esp32:esp32",
            name = "ESP32 Dev Module",
            platform = BoardPlatform.ESP32,
            boardId = "esp32",
            packageId = "esp32:esp32",
            packageVersion = "4.0.0",
            build = BoardBuildSpec(fCpu = "240000000L", core = "esp32", variant = "esp32", mcu = "esp32"),
            upload = BoardUploadSpec(protocol = "esptool", maximumSize = 1310720, speed = 921600, tool = "esptool"),
            memory = BoardMemorySpec(ramBytes = 327680, flashBytes = 4194304),
        ),
        BoardSpec(
            id = "esp32:esp32:esp32s3",
            name = "ESP32-S3 Dev Module",
            platform = BoardPlatform.ESP32S3,
            boardId = "esp32s3",
            packageId = "esp32:esp32",
            packageVersion = "4.0.0",
            build = BoardBuildSpec(fCpu = "240000000L", core = "esp32", variant = "esp32s3", mcu = "esp32s3"),
            upload = BoardUploadSpec(protocol = "esptool", maximumSize = 1310720, speed = 921600, tool = "esptool"),
            memory = BoardMemorySpec(ramBytes = 512000, flashBytes = 8388608),
            options = ESP32_S3_OPTIONS,
        ),
        BoardSpec(
            id = "esp32:esp32:esp32c3",
            name = "ESP32-C3 Dev Module",
            platform = BoardPlatform.ESP32C3,
            boardId = "esp32c3",
            packageId = "esp32:esp32",
            packageVersion = "4.0.0",
            build = BoardBuildSpec(fCpu = "160000000L", core = "esp32", variant = "esp32c3", mcu = "esp32c3"),
            upload = BoardUploadSpec(protocol = "esptool", maximumSize = 1310720, speed = 921600, tool = "esptool"),
            memory = BoardMemorySpec(ramBytes = 409600, flashBytes = 4194304),
        ),

        // === ESP8266 Boards (2) ===
        BoardSpec(
            id = "esp8266:esp8266:nodemcuv2",
            name = "NodeMCU 1.0 (ESP-12E)",
            platform = BoardPlatform.ESP8266,
            boardId = "nodemcuv2",
            packageId = "esp8266:esp8266",
            packageVersion = "3.1.2",
            build = BoardBuildSpec(fCpu = "80000000L", core = "esp8266", variant = "nodemcu", mcu = "esp8266"),
            upload = BoardUploadSpec(protocol = "esptool", maximumSize = 1044464, speed = 115200, tool = "esptool"),
            memory = BoardMemorySpec(ramBytes = 81920, flashBytes = 4194304),
        ),
        BoardSpec(
            id = "esp8266:esp8266:generic",
            name = "Generic ESP8266",
            platform = BoardPlatform.ESP8266,
            boardId = "generic",
            packageId = "esp8266:esp8266",
            packageVersion = "3.1.2",
            build = BoardBuildSpec(fCpu = "80000000L", core = "esp8266", variant = "generic", mcu = "esp8266"),
            upload = BoardUploadSpec(protocol = "esptool", maximumSize = 1044464, speed = 115200, tool = "esptool"),
            memory = BoardMemorySpec(ramBytes = 81920, flashBytes = 4194304),
        ),
    )

    private val byId: Map<String, BoardSpec> = boards.associateBy { it.id }

    fun findById(id: String): BoardSpec? = byId[id]

    fun groupedByPlatform(): Map<BoardPlatform, List<BoardSpec>> = boards.groupBy { it.platform }
}
