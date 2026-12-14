package com.microide.backend.catalog;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Seed board catalog (MI-040) covering the MVP vertical-slice boards, with pinned platform versions and
 * versioned metadata. Backend API (MI-041) and mobile browser (MI-042) read from this domain.
 */
public final class BoardCatalog {

    private static final BoardDefinition ARDUINO_UNO_R3 = new BoardDefinition(
            "arduino:avr:uno", "Arduino Uno R3", "arduino:avr", "1.8.8",
            List.of(new BoardOption("variant", "Chip",
                    List.of(new OptionValue("ATmega328P", "uno"), new OptionValue("ATmega328P (Old Bootloader)", "uno9600")),
                    "uno", false)),
            UploadProtocol.ARDUINO_STK500, 115200, 0x0L,
            Set.of("serial", "gpio"), 1);

    private static final BoardDefinition ESP32_S3 = new BoardDefinition(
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
            UploadProtocol.ESPTOOL, 921600, 0x0L,
            Set.of("serial", "usb-cdc", "wifi", "ble"), 1);

    private static final Map<String, BoardDefinition> BY_FQBN = Map.of(
            ARDUINO_UNO_R3.fqbn(), ARDUINO_UNO_R3,
            ESP32_S3.fqbn(), ESP32_S3);

    private BoardCatalog() {
    }

    public static List<BoardDefinition> all() {
        return List.of(ARDUINO_UNO_R3, ESP32_S3);
    }

    public static Optional<BoardDefinition> findByFqbn(String fqbn) {
        return Optional.ofNullable(BY_FQBN.get(fqbn));
    }

    public static List<PlatformPackage> packages() {
        return List.of(
                new PlatformPackage("arduino:avr", "Arduino AVR Boards", "Arduino", "1.8.8", "https://www.arduino.cc"),
                new PlatformPackage("esp32:esp32", "esp32", "Espressif", "4.0.0", "https://espressif.com"));
    }
}
