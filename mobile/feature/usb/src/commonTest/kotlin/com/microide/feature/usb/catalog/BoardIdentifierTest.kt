package com.microide.feature.usb.catalog

import com.microide.feature.usb.model.TestDevices
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BoardIdentifierTest {

    @Test
    fun identifiesEsp32S3NativeUsb() {
        val guess = BoardIdentifier.identify(TestDevices.descriptor(vendor = 0x303A, product = 0x1001))
        assertEquals("ESP32-S3 (native USB)", guess?.board)
    }

    @Test
    fun identifiesArduinoUnoR3() {
        val guess = BoardIdentifier.identify(TestDevices.descriptor(vendor = 0x2341, product = 0x0043))
        assertEquals("Arduino Uno R3", guess?.board)
    }

    @Test
    fun returnsNullForUnrecognisedBoard() {
        assertNull(BoardIdentifier.identify(TestDevices.descriptor(vendor = 0x1A86, product = 0x7523)))
        assertNull(BoardIdentifier.identify(TestDevices.descriptor(vendor = 0x303A, product = 0x9999)))
    }
}
