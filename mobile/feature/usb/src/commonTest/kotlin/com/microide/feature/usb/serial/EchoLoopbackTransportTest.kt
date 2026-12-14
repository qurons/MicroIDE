package com.microide.feature.usb.serial

import com.microide.core.common.result.AppResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class EchoLoopbackTransportTest {

    @Test
    fun openRejectsInvalidSettings() = runTest {
        val transport = EchoLoopbackTransport()
        val result = transport.open(SerialSettings(0, 8, Parity.NONE, StopBits.ONE))
        assertTrue(result is AppResult.Failure)
        assertFalse(transport.isOpen)
    }

    @Test
    fun writeBeforeOpenFails() = runTest {
        val transport = EchoLoopbackTransport()
        val result = transport.write(byteArrayOf(1))
        assertTrue(result is AppResult.Failure)
    }

    @Test
    fun twoWayExchangeEchoesAndCloseIsClean() = runTest {
        val transport = EchoLoopbackTransport()
        assertTrue(transport.open(SerialSettings.DEFAULT).isSuccess)
        assertTrue(transport.isOpen)

        val received = mutableListOf<ByteArray>()
        val collector = launch { transport.incoming.collect { received.add(it) } }
        runCurrent() // ensure the subscriber is registered before emitting

        val payload = "ping".encodeToByteArray()
        assertTrue(transport.write(payload).isSuccess)
        runCurrent()
        assertEquals(1, received.size)
        assertContentEquals(payload, received[0])

        transport.close()
        assertFalse(transport.isOpen)
        // after close, writes are rejected again
        assertTrue(transport.write(payload) is AppResult.Failure)
        collector.cancel()
    }
}
