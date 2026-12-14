package com.microide.feature.usb.serial

import com.microide.core.common.result.AppResult
import com.microide.core.common.result.getOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SerialSettingsTest {

    @Test
    fun defaultIsValid() {
        val validated = SerialSettings.validate(SerialSettings.DEFAULT).getOrNull()
        assertEquals(SerialSettings.DEFAULT, validated)
    }

    @Test
    fun rejectsNonPositiveBaud() {
        val result = SerialSettings.validate(SerialSettings(0, 8, Parity.NONE, StopBits.ONE))
        assertTrue(result is AppResult.Failure)
        assertEquals("validation.serial.baud_rate", result.error.code)
    }

    @Test
    fun rejectsBadDataBits() {
        assertFalse(SerialSettings.validate(SerialSettings(9600, 4, Parity.NONE, StopBits.ONE)).isSuccess)
        assertFalse(SerialSettings.validate(SerialSettings(9600, 9, Parity.EVEN, StopBits.ONE)).isSuccess)
    }
}
