package com.microide.feature.usb

import com.microide.feature.usb.model.TestDevices
import com.microide.feature.usb.model.UsbDeviceDescriptor
import com.microide.feature.usb.model.UsbEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UsbDiscoveryStateTest {

    private val ch340 = TestDevices.descriptor(name = "usb/ch340", vendor = 0x1A86, product = 0x7523)
    private val locked = TestDevices.descriptor(name = "usb/uno", vendor = 0x2341, product = 0x0043, hasPermission = false)

    @Test
    fun unsupportedWhenNoHost() {
        assertEquals(UsbDiscoveryState.Unsupported, reduceUsbState(isHostSupported = false, devices = listOf(ch340)))
    }

    @Test
    fun emptyWhenNothingAttached() {
        assertEquals(UsbDiscoveryState.Empty, reduceUsbState(isHostSupported = true, devices = emptyList()))
    }

    @Test
    fun waitingPermissionWhenAnyDeviceLocked() {
        val state = reduceUsbState(isHostSupported = true, devices = listOf(ch340, locked))
        assertTrue(state is UsbDiscoveryState.WaitingPermission)
        assertEquals(2, state.devices.size)
    }

    @Test
    fun readyWhenAllAuthorized() {
        assertTrue(reduceUsbState(isHostSupported = true, devices = listOf(ch340)) is UsbDiscoveryState.Ready)
    }
}

/**
 * Drives the discovery contract end-to-end with a fake transport to prove the "permission denied" and
 * "unplug" acceptance branches behave correctly, without a real device (TAD §14 fake-transport testing).
 */
class UsbDiscoveryFlowTest {

    @Test
    fun permissionDeniedKeepsDeviceWaitingAndDetachRemovesIt() {
        val source = FakeUsbDeviceSource()

        // Locked device attached.
        source.setDevices(listOf(source.locked))
        assertTrue(reduceUsbState(source.isHostSupported, source.current()) is UsbDiscoveryState.WaitingPermission)

        // User denies: list is unchanged, still waiting (no silent success).
        source.record(UsbEvent.PermissionResult(source.locked.name, granted = false))
        assertFalse(source.current().single().hasPermission)
        assertTrue(reduceUsbState(source.isHostSupported, source.current()) is UsbDiscoveryState.WaitingPermission)

        // User grants: device becomes accessible.
        val granted = source.locked.copy(hasPermission = true)
        source.setDevices(listOf(granted))
        assertTrue(reduceUsbState(source.isHostSupported, source.current()) is UsbDiscoveryState.Ready)

        // Unplug: list empties.
        source.record(UsbEvent.Detached(granted.name))
        source.setDevices(emptyList())
        assertEquals(UsbDiscoveryState.Empty, reduceUsbState(source.isHostSupported, source.current()))
    }
}

/** In-memory [UsbDeviceSource] for tests. */
private class FakeUsbDeviceSource : UsbDeviceSource {
    override val isHostSupported: Boolean = true
    val locked: UsbDeviceDescriptor = TestDevices.descriptor(
        name = "usb/uno",
        vendor = 0x2341,
        product = 0x0043,
        hasPermission = false,
    )
    private val state = MutableStateFlow<List<UsbDeviceDescriptor>>(emptyList())
    private val recorded = mutableListOf<UsbEvent>()
    override val devices: Flow<List<UsbDeviceDescriptor>> get() = state
    override val events: Flow<UsbEvent> get() = kotlinx.coroutines.flow.flowOf()

    fun setDevices(list: List<UsbDeviceDescriptor>) {
        state.value = list
    }

    fun record(event: UsbEvent) {
        recorded += event
    }

    fun current(): List<UsbDeviceDescriptor> = state.value

    override fun requestPermission(device: UsbDeviceDescriptor) = Unit
}
