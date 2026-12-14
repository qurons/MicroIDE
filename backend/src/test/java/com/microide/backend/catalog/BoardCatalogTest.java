package com.microide.backend.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class BoardCatalogTest {

    @Test
    void seedBoardsArePresent() {
        assertTrue(BoardCatalog.findByFqbn("arduino:avr:uno").isPresent());
        assertTrue(BoardCatalog.findByFqbn("esp32:esp32:esp32s3").isPresent());
        assertEquals(Optional.empty(), BoardCatalog.findByFqbn("atmel:avr:leonardo"));
    }

    @Test
    void metadataIsVersioned() {
        BoardDefinition uno = BoardCatalog.findByFqbn("arduino:avr:uno").orElseThrow();
        assertEquals(1, uno.metadataVersion());
        assertEquals("1.8.8", uno.packageVersion());
        assertEquals("4.0.0", BoardCatalog.findByFqbn("esp32:esp32:esp32s3").orElseThrow().packageVersion());
    }

    @Test
    void uploadProtocolMetadata() {
        BoardDefinition uno = BoardCatalog.findByFqbn("arduino:avr:uno").orElseThrow();
        assertEquals(UploadProtocol.ARDUINO_STK500, uno.uploadProtocol());
        assertEquals("serial", uno.uploadProtocol().transport());

        BoardDefinition esp = BoardCatalog.findByFqbn("esp32:esp32:esp32s3").orElseThrow();
        assertEquals(UploadProtocol.ESPTOOL, esp.uploadProtocol());
        assertTrue(esp.uploadProtocol().needsBootloaderEntry());
        assertEquals(921600, esp.uploadBaud());
        assertTrue(esp.features().contains("usb-cdc"));
    }

    @Test
    void esp32OptionsSchema() {
        BoardDefinition esp = BoardCatalog.findByFqbn("esp32:esp32:esp32s3").orElseThrow();
        BoardOption flash = esp.option("FlashSize");
        assertTrue(flash.required());
        assertTrue(flash.allows("qio"));
        assertFalse(flash.allows("99MB"));
        assertTrue(BoardCatalog.packages().stream().anyMatch(p -> p.id().equals("esp32:esp32")));
    }
}
