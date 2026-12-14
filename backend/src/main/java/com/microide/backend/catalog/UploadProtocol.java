package com.microide.backend.catalog;

/**
 * Firmware upload protocol metadata (MI-040). Maps a board to the flashing method used by the uploader
 * (MI-123/MI-124/MI-125) — {@code esptool} for ESP32, {@code stk500v1} for the Arduino Uno.
 */
public enum UploadProtocol {
    ESPTOOL("esptool", "serial", true),
    ARDUINO_STK500("stk500v1", "serial", true),
    AVR109("avr109", "serial", true),
    DFU("dfu", "usb", false),
    ;

    private final String id;
    private final String transport;
    private final boolean needsBootloaderEntry;

    UploadProtocol(String id, String transport, boolean needsBootloaderEntry) {
        this.id = id;
        this.transport = transport;
        this.needsBootloaderEntry = needsBootloaderEntry;
    }

    public String id() {
        return id;
    }

    public String transport() {
        return transport;
    }

    public boolean needsBootloaderEntry() {
        return needsBootloaderEntry;
    }
}
