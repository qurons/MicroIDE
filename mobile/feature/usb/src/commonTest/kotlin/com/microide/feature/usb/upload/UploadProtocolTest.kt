package com.microide.feature.usb.upload

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UploadProtocolTest {

    @Test
    fun resolvesEsp32AndUno() {
        assertEquals(UploadProtocol.ESP_SERIAL, UploadProtocol.fromFqbn("esp32:esp32:esp32s3"))
        assertEquals(UploadProtocol.ESP_SERIAL, UploadProtocol.fromFqbn("esp8266:esp8266:generic"))
        assertEquals(UploadProtocol.AVR_STK500, UploadProtocol.fromFqbn("arduino:avr:uno"))
    }

    @Test
    fun unknownFqbnHasNoProtocol() {
        assertNull(UploadProtocol.fromFqbn("somevendor:arch:board"))
        assertNull(UploadProtocol.fromFqbn(""))
    }
}
