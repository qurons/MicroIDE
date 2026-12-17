package com.microide.feature.usb

import com.microide.feature.usb.model.UsbDeviceDescriptor
import com.microide.feature.usb.model.UsbEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * App-wide single source of truth for USB devices (offline build spec, Task 3.3 "Sync USB device state").
 *
 * Previously every screen created its own [UsbDeviceSource] (registered/unregistered with the screen), so the
 * Devices screen, Serial Monitor and Build screen disagreed about what was attached and a detached board stayed
 * "selected". The hub wraps one application-scoped source, so all screens observe the same [devices] flow,
 * and it is itself a [UsbDeviceSource] that can be handed to the existing Devices UI.
 */
class UsbConnectionHub(private val scope: CoroutineScope) : UsbDeviceSource {

    private var source: UsbDeviceSource = UnsupportedUsbDeviceSource()
    private var jobs: List<Job> = emptyList()

    private val _devices = MutableStateFlow<List<UsbDeviceDescriptor>>(emptyList())
    override val devices: Flow<List<UsbDeviceDescriptor>> get() = _devices

    /** Same list as [devices], as a [StateFlow] for synchronous reads. */
    val currentDevices: StateFlow<List<UsbDeviceDescriptor>> = _devices.asStateFlow()

    private val _events = MutableSharedFlow<UsbEvent>(extraBufferCapacity = 64)
    override val events: Flow<UsbEvent> = _events.asSharedFlow()

    override val isHostSupported: Boolean get() = source.isHostSupported

    /** Binds the platform source (Android: an [AndroidUsbDeviceSource] started for the app lifetime). */
    fun bind(platformSource: UsbDeviceSource) {
        jobs.forEach { it.cancel() }
        source = platformSource
        jobs = listOf(
            scope.launch { platformSource.devices.collect { _devices.value = it } },
            scope.launch { platformSource.events.collect { _events.emit(it) } },
        )
    }

    override fun requestPermission(device: UsbDeviceDescriptor) = source.requestPermission(device)

    fun find(deviceName: String): UsbDeviceDescriptor? = _devices.value.firstOrNull { it.name == deviceName }
}
