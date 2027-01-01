package com.microide.feature.usb.upload

/**
 * Firmware flashing protocol (MI-123). Each protocol has a dedicated [FirmwareUploader] implementation;
 * the abstraction keeps the UI and build pipeline independent of any concrete flashing library (TAD §10.3).
 * MVP targets ESP_SERIAL (MI-124) and AVR_STK500 (MI-125).
 */
enum class UploadProtocol(val id: String, val displayName: String) {
    ESP_SERIAL("esp-serial", "Espressif serial bootloader"),
    AVR_STK500("avr-stk500", "Arduino STK500 / AVR109 bootloader"),
    /** Arduino Mega 2560 / Mega ADK `wiring` bootloader (avrdude `-c wiring`). */
    AVR_STK500V2("avr-stk500v2", "Arduino STK500v2 bootloader (Mega)"),
    /** ATmega32U4 Caterina bootloader (avrdude `-c avr109`), entered with a 1200 bps touch. */
    AVR_AVR109("avr-avr109", "Arduino AVR109 bootloader (Leonardo / Micro)"),
    ;

    companion object {
        private val STK500V2_BOARDS = setOf("mega", "megaADK", "mega_ch340g")
        private val AVR109_BOARDS = setOf("leonardo", "leonardoeth", "micro", "yun", "esplora", "robotControl", "robotMotor", "LilyPadUSB", "circuitplay32u4cat")

        /** Best-effort protocol resolution from an Arduino FQBN (`vendor:arch:board`). */
        fun fromFqbn(fqbn: String): UploadProtocol? = when {
            fqbn.startsWith("esp32") || fqbn.startsWith("esp8266") -> ESP_SERIAL
            fqbn.startsWith("arduino:avr:") && fqbn.substringAfter("arduino:avr:").substringBefore(':') in STK500V2_BOARDS -> AVR_STK500V2
            fqbn.startsWith("arduino:avr:") && fqbn.substringAfter("arduino:avr:").substringBefore(':') in AVR109_BOARDS -> AVR_AVR109
            fqbn.startsWith("arduino:avr") -> AVR_STK500
            else -> null
        }
    }
}
