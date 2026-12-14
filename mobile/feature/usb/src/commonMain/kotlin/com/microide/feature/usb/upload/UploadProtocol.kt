package com.microide.feature.usb.upload

/**
 * Firmware flashing protocol (MI-123). Each protocol has a dedicated [FirmwareUploader] implementation;
 * the abstraction keeps the UI and build pipeline independent of any concrete flashing library (TAD §10.3).
 * MVP targets ESP_SERIAL (MI-124) and AVR_STK500 (MI-125).
 */
enum class UploadProtocol(val id: String, val displayName: String) {
    ESP_SERIAL("esp-serial", "Espressif serial bootloader"),
    AVR_STK500("avr-stk500", "Arduino STK500 / AVR109 bootloader"),
    ;

    companion object {
        /** Best-effort protocol resolution from an Arduino FQBN (`vendor:arch:board`). */
        fun fromFqbn(fqbn: String): UploadProtocol? = when {
            fqbn.startsWith("esp32") || fqbn.startsWith("esp8266") -> ESP_SERIAL
            fqbn.startsWith("arduino:avr") -> AVR_STK500
            else -> null
        }
    }
}
