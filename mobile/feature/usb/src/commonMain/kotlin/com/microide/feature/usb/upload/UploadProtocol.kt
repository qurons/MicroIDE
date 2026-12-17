package com.microide.feature.usb.upload

/**
 * Firmware flashing protocol (MI-123). Each protocol has a dedicated [FirmwareUploader] implementation;
 * the abstraction keeps the UI and build pipeline independent of any concrete flashing library (TAD §10.3).
 */
enum class UploadProtocol(val id: String, val displayName: String) {
    ESP_SERIAL("esp-serial", "Espressif serial bootloader"),

    /** STK500 v1 (`arduino`): Optiboot / ATmegaBOOT on Uno, Nano, Pro Mini, Duemilanove. */
    AVR_STK500("avr-stk500", "Arduino STK500v1 bootloader"),

    /** STK500 v2 (`wiring`): Mega 2560 bootloader. */
    AVR_STK500V2("avr-stk500v2", "Arduino STK500v2 (wiring) bootloader"),

    /** AVR109 / Caterina: ATmega32U4 boards (Leonardo, Micro, Yún, Esplora). */
    AVR_AVR109("avr-avr109", "AVR109 (Caterina) bootloader"),
    ;

    companion object {
        private val avr109Boards = setOf("leonardo", "micro", "yun", "esplora", "leonardoeth", "robotControl", "robotMotor", "circuitplay32u4cat", "LilyPadUSB")
        private val stk500v2Boards = setOf("mega", "megaADK", "mega_ch340g")

        /** Best-effort protocol resolution from an Arduino FQBN (`vendor:arch:board`). */
        fun fromFqbn(fqbn: String): UploadProtocol? {
            val board = fqbn.substringAfterLast(':')
            return when {
                fqbn.startsWith("esp32") || fqbn.startsWith("esp8266") -> ESP_SERIAL
                fqbn.startsWith("arduino:avr") && board in avr109Boards -> AVR_AVR109
                fqbn.startsWith("arduino:avr") && board in stk500v2Boards -> AVR_STK500V2
                fqbn.startsWith("arduino:avr") -> AVR_STK500
                else -> null
            }
        }
    }
}
