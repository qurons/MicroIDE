package com.microide.backend.catalog;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Curated 18-board hardware catalog (MI-040 / Task 2: 13 AVR + 3 ESP32 + 2 ESP8266), with pinned platform
 * versions and versioned metadata. Backend API (MI-041) and mobile browser (MI-042) stay in sync.
 */
public final class BoardCatalog {

    private static final List<BoardDefinition> ALL = List.of(
            // === Arduino AVR (13) ===
            new BoardDefinition(
                    "arduino:avr:uno", "Arduino Uno R3", "arduino:avr", "1.8.8",
                    List.of(new BoardOption("variant", "Chip",
                            List.of(new OptionValue("ATmega328P", "uno"), new OptionValue("ATmega328P (Old Bootloader)", "uno9600")),
                            "uno", false)),
                    UploadProtocol.ARDUINO_STK500, 115200, 0x0L, Set.of("serial", "gpio"), 1),
            new BoardDefinition(
                    "arduino:avr:unoch340g", "Arduino Uno CH340G", "arduino:avr", "1.8.8",
                    List.of(), UploadProtocol.ARDUINO_STK500, 115200, 0x0L, Set.of("serial", "gpio", "ch340"), 1),
            new BoardDefinition(
                    "arduino:avr:nano", "Arduino Nano (ATmega328)", "arduino:avr", "1.8.8",
                    List.of(), UploadProtocol.ARDUINO_STK500, 57600, 0x0L, Set.of("serial", "gpio"), 1),
            new BoardDefinition(
                    "arduino:avr:nano_ch340g", "Arduino Nano CH340G", "arduino:avr", "1.8.8",
                    List.of(), UploadProtocol.ARDUINO_STK500, 57600, 0x0L, Set.of("serial", "gpio", "ch340"), 1),
            new BoardDefinition(
                    "arduino:avr:mega", "Arduino Mega 2560", "arduino:avr", "1.8.8",
                    List.of(), UploadProtocol.ARDUINO_STK500, 115200, 0x0L, Set.of("serial", "gpio"), 1),
            new BoardDefinition(
                    "arduino:avr:mega_ch340g", "Arduino Mega 2560 CH340G", "arduino:avr", "1.8.8",
                    List.of(), UploadProtocol.ARDUINO_STK500, 115200, 0x0L, Set.of("serial", "gpio", "ch340"), 1),
            new BoardDefinition(
                    "arduino:avr:leonardo", "Arduino Leonardo", "arduino:avr", "1.8.8",
                    List.of(), UploadProtocol.AVR109, 57600, 0x0L, Set.of("serial", "usb-cdc", "gpio"), 1),
            new BoardDefinition(
                    "arduino:avr:micro", "Arduino Micro", "arduino:avr", "1.8.8",
                    List.of(), UploadProtocol.AVR109, 57600, 0x0L, Set.of("serial", "usb-cdc", "gpio"), 1),
            new BoardDefinition(
                    "arduino:avr:pro", "Arduino Pro Mini (5V 16MHz)", "arduino:avr", "1.8.8",
                    List.of(), UploadProtocol.ARDUINO_STK500, 57600, 0x0L, Set.of("serial", "gpio"), 1),
            new BoardDefinition(
                    "arduino:avr:pro3v3", "Arduino Pro Mini (3.3V 8MHz)", "arduino:avr", "1.8.8",
                    List.of(), UploadProtocol.ARDUINO_STK500, 57600, 0x0L, Set.of("serial", "gpio"), 1),
            new BoardDefinition(
                    "arduino:avr:yun", "Arduino Yun", "arduino:avr", "1.8.8",
                    List.of(), UploadProtocol.AVR109, 250000, 0x0L, Set.of("serial", "usb-cdc", "wifi"), 1),
            new BoardDefinition(
                    "arduino:avr:esplora", "Arduino Esplora", "arduino:avr", "1.8.8",
                    List.of(), UploadProtocol.AVR109, 57600, 0x0L, Set.of("serial", "usb-cdc", "sensors"), 1),
            new BoardDefinition(
                    "arduino:avr:diecimila", "Arduino Diecimila / Duemilanove", "arduino:avr", "1.8.8",
                    List.of(), UploadProtocol.ARDUINO_STK500, 19200, 0x0L, Set.of("serial", "gpio"), 1),

            // === Espressif ESP32 (3) ===
            new BoardDefinition(
                    "esp32:esp32:esp32", "ESP32 Dev Module", "esp32:esp32", "4.0.0",
                    List.of(), UploadProtocol.ESPTOOL, 921600, 0x10000L, Set.of("serial", "wifi", "ble"), 1),
            new BoardDefinition(
                    "esp32:esp32:esp32s3", "ESP32S3 Dev Module", "esp32:esp32", "4.0.0",
                    List.of(
                            new BoardOption("FlashSize", "Flash Size",
                                    List.of(new OptionValue("4MB (32Mb)", "dio"), new OptionValue("8MB (64Mb)", "qio"),
                                            new OptionValue("16MB (128Mb)", "qio")),
                                    "qio", true),
                            new BoardOption("PSRAM", "PSRAM",
                                    List.of(new OptionValue("Disabled", "disabled"), new OptionValue("Enabled", "enabled")),
                                    null, true),
                            new BoardOption("CDCOnBoot", "USB CDC On Boot",
                                    List.of(new OptionValue("Disabled", "0"), new OptionValue("Enabled", "1")),
                                    "1", false)),
                    UploadProtocol.ESPTOOL, 921600, 0x0L, Set.of("serial", "usb-cdc", "wifi", "ble"), 1),
            new BoardDefinition(
                    "esp32:esp32:esp32c3", "ESP32-C3 Dev Module", "esp32:esp32", "4.0.0",
                    List.of(), UploadProtocol.ESPTOOL, 921600, 0x0L, Set.of("serial", "usb-cdc", "wifi", "ble"), 1),

            // === Espressif ESP8266 (2) ===
            new BoardDefinition(
                    "esp8266:esp8266:nodemcuv2", "NodeMCU 1.0 (ESP-12E)", "esp8266:esp8266", "3.1.2",
                    List.of(), UploadProtocol.ESPTOOL, 115200, 0x0L, Set.of("serial", "wifi"), 1),
            new BoardDefinition(
                    "esp8266:esp8266:generic", "Generic ESP8266", "esp8266:esp8266", "3.1.2",
                    List.of(), UploadProtocol.ESPTOOL, 115200, 0x0L, Set.of("serial", "wifi"), 1)
    );

    private static final Map<String, BoardDefinition> BY_FQBN;

    static {
        Map<String, BoardDefinition> map = new LinkedHashMap<>();
        for (BoardDefinition def : ALL) {
            map.put(def.fqbn(), def);
        }
        BY_FQBN = Map.copyOf(map);
    }

    private BoardCatalog() {
    }

    public static List<BoardDefinition> all() {
        return ALL;
    }

    public static Optional<BoardDefinition> findByFqbn(String fqbn) {
        return Optional.ofNullable(BY_FQBN.get(fqbn));
    }

    public static List<PlatformPackage> packages() {
        return List.of(
                new PlatformPackage("arduino:avr", "Arduino AVR Boards", "Arduino", "1.8.8", "https://www.arduino.cc"),
                new PlatformPackage("esp32:esp32", "esp32", "Espressif", "4.0.0", "https://espressif.com"),
                new PlatformPackage("esp8266:esp8266", "esp8266", "ESP8266 Community", "3.1.2", "https://github.com/esp8266/Arduino"));
    }
}
